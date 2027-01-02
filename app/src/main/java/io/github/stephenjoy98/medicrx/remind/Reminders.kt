package io.github.stephenjoy98.medicrx.remind

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.common.localization.Dates
import io.github.stephenjoy98.common.sharing.SharedSettings
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Group
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.store.TOLD
import io.github.stephenjoy98.medicrx.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** What a reminder can be about. */
enum class About { SOON, EXPIRED, LOW }

/** The switches of Settings › Reminders, as [Reminders.due] needs them. */
data class ReminderRules(val soon: Boolean, val soonDays: Int, val expired: Boolean, val low: Boolean)

/**
 * Tells about packages that expire soon, have expired or run low, each once. Expiry is looked at once a day, low stock also
 * right after a count changes.
 */
object Reminders {
    const val CHANNEL_ID = "reminders"
    private const val GROUP = "medicines"
    private const val SUMMARY_ID = 1
    private const val WORK = "reminders"
    private const val WEEK_MS = 7 * 24 * 3_600_000L
    private val lock = Mutex()

    fun createChannel(context: Context) = context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL_ID, "Expiry and refills", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A medicine expires soon, has expired or is running low"
        },
    )

    /** What there is to tell about [p] today that wasn't told yet. Running low is about its whole [group], so only the first of them tells it. Pure, so it can be tested. */
    fun due(p: MedPackage, today: LocalDate, now: Long, rules: ReminderRules, group: Group = Group(listOf(p))): Set<About> = buildSet {
        // An empty package has nothing left to expire.
        if (rules.expired && p.left > 0 && p.isExpired(today) && now >= p.quietExpired) add(About.EXPIRED)
        if (rules.soon && p.left > 0 && p.isSoon(today, rules.soonDays) && now >= p.quietSoon) add(About.SOON)
        if (rules.low && group.isLow && group.first.id == p.id && now >= group.quietLow) add(About.LOW)
    }

    private fun rules() = ReminderRules(Prefs.remindSoon.value, Prefs.soonDays.value, Prefs.remindExpired.value, Prefs.remindLow.value)

    /** Low stock of one package's product, right after its count changed. */
    suspend fun check(context: Context, id: String) {
        val p = Meds.dao.get(id)?.takeIf { it.gone == 0L } ?: return
        // Refilled or put right: what the notification says is no longer so.
        val g = Group.with(p, Meds.dao.list(), LocalDate.now())
        for (o in g.packages) if (!g.isLow) {
            NotificationManagerCompat.from(context).cancel(tag(o.id, About.LOW), 0)
            // A later low may be told again.
            if (o.quietLow != 0L) Meds.dao.setQuiet(o.id, o.quietSoon, o.quietExpired, 0)
        }
        tell(context, listOf(g.first)) { it == About.LOW }
    }

    /** Everything, once a day. */
    suspend fun checkAll(context: Context) {
        tell(context, Meds.dao.list()) { true }
        Prefs.lastReminderDay = LocalDate.now().toString()
    }

    /** Opening the app catches up on a check the phone put off, but doesn't run ahead of the time that was chosen. */
    fun catchUp(context: Context) {
        val today = LocalDate.now().toString()
        if (Prefs.lastReminderDay == today || LocalTime.now() < LocalTime.parse(Prefs.reminderTime.value)) return
        CoroutineScope(Dispatchers.IO).launch { checkAll(context.applicationContext) }
    }

    // Without the permission, areNotificationsEnabled is false and nothing is marked as told.
    @SuppressLint("MissingPermission")
    private suspend fun tell(context: Context, packages: List<MedPackage>, wanted: (About) -> Boolean) = lock.withLock {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return@withLock
        var any = false
        for (stale in packages) {
            // Read again under the lock: another check may just have told it.
            val p = Meds.dao.get(stale.id) ?: continue
            val g = Group.with(p, Meds.dao.list(), LocalDate.now())
            val due = due(p, LocalDate.now(), System.currentTimeMillis(), rules(), g).filter(wanted)
            if (due.isEmpty()) continue
            for (about in due) manager.notify(tag(p.id, about), 0, build(context, p, about, g))
            if (About.EXPIRED in due) manager.cancel(tag(p.id, About.SOON), 0)
            Meds.dao.setQuiet(
                p.id, if (About.SOON in due) TOLD else p.quietSoon, if (About.EXPIRED in due) TOLD else p.quietExpired,
                if (About.LOW in due) TOLD else p.quietLow,
            )
            if (About.LOW in due) for (o in g.packages) if (o.id != p.id) Meds.dao.setQuiet(o.id, o.quietSoon, o.quietExpired, TOLD)
            any = true
        }
        if (any) summary(context)
    }

    private fun tag(id: String, about: About) = "${about.name}:$id"

    fun cancel(context: Context, id: String) {
        About.entries.forEach { NotificationManagerCompat.from(context).cancel(tag(id, it), 0) }
    }

    private fun day(d: LocalDate) = Dates.show(d)

    private fun build(context: Context, p: MedPackage, about: About, g: Group): Notification {
        val left = Amounts.show(p.left, p.unit)
        val days = p.daysLeft(LocalDate.now())
        val (title, text) = when (about) {
            About.LOW -> if (g.left == 0.0) "${p.name} is empty" to "Time to think about a refill."
            else "${p.name} is running low" to "${Amounts.show(g.left)} of ${Amounts.show(g.size, p.unit)} left. Time to think about a refill."
            About.SOON -> (if (days == 0L) "${p.name} expires today" else "${p.name} expires in $days day${if (days == 1L) "" else "s"}") to "${day(p.expiryDate)} · $left left"
            About.EXPIRED -> "${p.name} has expired" to "On ${day(p.expiryDate)} · $left left. Pharmacies take back old medicine."
        }
        val later = PendingIntent.getBroadcast(
            context, tag(p.id, about).hashCode(),
            Intent(context, LaterReceiver::class.java).setAction("later.${tag(p.id, about)}").putExtra("id", p.id).putExtra("about", about.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = MainActivity.openIntent(context, "package:${p.id}")
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_medication).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).setGroup(GROUP).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            // "Private" would leave it to the phone's settings, which show everything by default. "Secret" keeps the name off
            // the lock screen for sure; the summary says there's something.
            .setVisibility(if (Prefs.hideOnLock.value) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PUBLIC)
            .apply {
                when (about) {
                    About.LOW -> addAction(0, "I have more", MainActivity.openIntent(context, "scan"))
                    About.SOON -> addAction(0, "Open", open)
                    About.EXPIRED -> addAction(0, "It's gone", MainActivity.openIntent(context, "gone:${p.id}"))
                }
                addAction(0, "Remind me in a week", later)
            }.build()
    }

    /** One line for the lot, without names: what a locked phone shows. */
    @SuppressLint("MissingPermission")
    private fun summary(context: Context) {
        val active = context.getSystemService(NotificationManager::class.java).activeNotifications
        val n = active.filter { it.tag != null && it.notification.group == GROUP }.map { it.tag.substringAfter(':') }.distinct().size.coerceAtLeast(1)
        NotificationManagerCompat.from(context).notify(
            SUMMARY_ID,
            NotificationCompat.Builder(context, CHANNEL_ID).setSmallIcon(R.drawable.ic_medication)
                .setContentTitle(if (n == 1) "1 medicine needs a look" else "$n medicines need a look")
                .setContentIntent(MainActivity.openIntent(context, null)).setAutoCancel(true)
                .setGroup(GROUP).setGroupSummary(true).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).build(),
        )
    }

    /** Quiet about this one thing for a week, then told again if it's still so. */
    suspend fun later(context: Context, id: String, about: About) = lock.withLock {
        NotificationManagerCompat.from(context).cancel(tag(id, about), 0)
        val p = Meds.dao.get(id) ?: return@withLock
        val then = System.currentTimeMillis() + WEEK_MS
        Meds.dao.setQuiet(
            id, if (about == About.SOON) then else p.quietSoon, if (about == About.EXPIRED) then else p.quietExpired,
            if (about == About.LOW) then else p.quietLow,
        )
        // Told for all of the same product at once, so put off for all of them.
        if (about == About.LOW) for (o in Group.with(p, Meds.dao.list(), LocalDate.now()).packages) if (o.id != id) Meds.dao.setQuiet(o.id, o.quietSoon, o.quietExpired, then)
    }

    /** Sets the daily check to the next time it's [Prefs.reminderTime]; called again after each run, so a clock change doesn't shift it. */
    fun schedule(context: Context) {
        val time = LocalTime.parse(Prefs.reminderTime.value)
        val now = LocalDateTime.now()
        val next = now.toLocalDate().atTime(time).let { if (it.isAfter(now)) it else it.plusDays(1) }
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                .setNextScheduleTimeOverride(next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()).build(),
        )
    }
}

/** The daily check. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // A reminder writes a date, so in the format my other apps have by now.
        SharedSettings.pull(applicationContext)
        Reminders.checkAll(applicationContext)
        Reminders.schedule(applicationContext)
        return Result.success()
    }
}

/** "Remind me in a week" on a notification. */
class LaterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val about = About.entries.firstOrNull { it.name == intent.getStringExtra("about") } ?: return
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { Reminders.later(context.applicationContext, id, about) } finally { done.finish() }
        }
    }
}
