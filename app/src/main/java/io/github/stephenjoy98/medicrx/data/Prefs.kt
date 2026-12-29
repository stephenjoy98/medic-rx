package io.github.stephenjoy98.medicrx.data

import android.content.Context
import android.content.SharedPreferences
import io.github.stephenjoy98.medicrx.localization.DateFormat
import io.github.stephenjoy98.medicrx.localization.Dates
import io.github.stephenjoy98.medicrx.sharing.SharedSetting
import io.github.stephenjoy98.medicrx.sharing.SharedSettings
import io.github.stephenjoy98.medicrx.store.Order
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Which releases the updater offers: every build, stable ones, or stable ones with new features only. */
enum class UpdateFrequency { BETA, STABLE, STABLE_FEATURES }

/** App settings as StateFlows, saved in SharedPreferences. Call [init] once from the Application. */
object Prefs {
    private lateinit var prefs: SharedPreferences

    private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
    val theme: StateFlow<ThemeMode> = _theme
    private val _dynamicColor = MutableStateFlow(true)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor
    private val _expressive = MutableStateFlow(true)
    val expressive: StateFlow<Boolean> = _expressive

    // Updates (see update/Updater): off by default, as in heat-map; the sheet offers each new version instead.
    private val _autoUpdate = MutableStateFlow(false)
    val autoUpdate: StateFlow<Boolean> = _autoUpdate
    private val _updateWifiOnly = MutableStateFlow(true)
    val updateWifiOnly: StateFlow<Boolean> = _updateWifiOnly
    private val _updateFrequency = MutableStateFlow(UpdateFrequency.STABLE)
    val updateFrequency: StateFlow<UpdateFrequency> = _updateFrequency

    // Reminders (see remind/Reminders).
    private val _remindSoon = MutableStateFlow(true)
    val remindSoon: StateFlow<Boolean> = _remindSoon
    private val _soonDays = MutableStateFlow(60)
    /** How many days before its date a package counts as expiring soon, in the list and for the reminder. */
    val soonDays: StateFlow<Int> = _soonDays
    private val _remindExpired = MutableStateFlow(true)
    val remindExpired: StateFlow<Boolean> = _remindExpired
    private val _remindLow = MutableStateFlow(true)
    val remindLow: StateFlow<Boolean> = _remindLow
    private val _usualLow = MutableStateFlow("10")
    /** The low level a new package starts with, as typed. */
    val usualLow: StateFlow<String> = _usualLow
    private val _reminderTime = MutableStateFlow("09:00")
    val reminderTime: StateFlow<String> = _reminderTime
    private val _hideOnLock = MutableStateFlow(true)
    val hideOnLock: StateFlow<Boolean> = _hideOnLock

    private val _dateFormatTried = MutableStateFlow(false)
    /** Whether the date format's tile was opened: it's marked as new until then. The format itself is in [Dates]. */
    val dateFormatTried: StateFlow<Boolean> = _dateFormatTried

    private val _order = MutableStateFlow(Order())
    /** How the list of medicines is sorted. */
    val order: StateFlow<Order> = _order

    private val _swipeTried = MutableStateFlow(false)
    /** Whether a card of the list has been swiped, or the tip about it closed. */
    val swipeTried: StateFlow<Boolean> = _swipeTried

    private val _swipeShown = MutableStateFlow(false)
    /** Whether a card has shown once by itself that it can be swiped. */
    val swipeShown: StateFlow<Boolean> = _swipeShown

    private val _shareTried = MutableStateFlow(false)
    /** Whether "Same in all my apps" was ever switched: it's marked as new until then. The switch itself is in [SharedSettings]. */
    val shareTried: StateFlow<Boolean> = _shareTried

    private val _lookUp = MutableStateFlow(true)
    /** Whether barcodes and DINs may be looked up on the internet at all. */
    val lookUp: StateFlow<Boolean> = _lookUp

    private val _share = MutableStateFlow(true)
    /** Whether product details checked against the box go to the shared list; nothing does without signing in. */
    val share: StateFlow<Boolean> = _share

    // Backup (see cloud/Backup).
    private val _autoBackup = MutableStateFlow(true)
    val autoBackup: StateFlow<Boolean> = _autoBackup
    private val _backupEveryHours = MutableStateFlow(24)
    val backupEveryHours: StateFlow<Int> = _backupEveryHours
    private val _backupPictures = MutableStateFlow(true)
    val backupPictures: StateFlow<Boolean> = _backupPictures
    private val _backupWifiOnly = MutableStateFlow(true)
    val backupWifiOnly: StateFlow<Boolean> = _backupWifiOnly
    private val _lastBackup = MutableStateFlow(0L)
    val lastBackup: StateFlow<Long> = _lastBackup
    private val _backupCount = MutableStateFlow(0)
    /** Packages in the backup after the last backup. */
    val backupCount: StateFlow<Int> = _backupCount
    private val _cloudBytes = MutableStateFlow(0L)
    /** About how much the backup holds, counted as it's written (Firestore can't be asked). */
    val cloudBytes: StateFlow<Long> = _cloudBytes

    val SOON_CHOICES = listOf(30, 60, 90)

    fun init(context: Context) {
        prefs = context.getSharedPreferences("medicrx", Context.MODE_PRIVATE)
        _theme.value = enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM)
        _dynamicColor.value = prefs.getBoolean("dynamic_color", true)
        _expressive.value = prefs.getBoolean("expressive", true)
        _autoUpdate.value = prefs.getBoolean("auto_update", false)
        _updateWifiOnly.value = prefs.getBoolean("update_wifi_only", true)
        _updateFrequency.value = enumOr(prefs.getString("update_frequency", null), UpdateFrequency.STABLE)
        _remindSoon.value = prefs.getBoolean("remind_soon", true)
        _soonDays.value = prefs.getInt("soon_days", 60).takeIf { it in SOON_CHOICES } ?: 60
        _remindExpired.value = prefs.getBoolean("remind_expired", true)
        _remindLow.value = prefs.getBoolean("remind_low", true)
        _usualLow.value = prefs.getString("usual_low", null) ?: "10"
        _reminderTime.value = prefs.getString("reminder_time", null) ?: "09:00"
        _hideOnLock.value = prefs.getBoolean("hide_on_lock", true)
        Dates.format = DateFormat.of(prefs.getString("date_format", null)) ?: DateFormat.ISO
        SharedSettings.init(prefs, SharedSetting("date_format", { DateFormat.of(it) != null }) { Dates.format = DateFormat.of(it) ?: DateFormat.ISO })
        _shareTried.value = prefs.getBoolean("same_in_all_apps_tried", false)
        _order.value = Order.of(prefs.getString("order", null))
        _swipeTried.value = prefs.getBoolean("swipe_tried", false)
        _swipeShown.value = prefs.getBoolean("swipe_shown", false)
        _dateFormatTried.value = prefs.getBoolean("date_format_tried", false)
        _lookUp.value = prefs.getBoolean("look_up", true)
        _share.value = prefs.getBoolean("share", true)
        _autoBackup.value = prefs.getBoolean("auto_backup", true)
        _backupEveryHours.value = prefs.getInt("backup_every_hours", 24)
        _backupPictures.value = prefs.getBoolean("backup_pictures", true)
        _backupWifiOnly.value = prefs.getBoolean("backup_wifi_only", true)
        _lastBackup.value = prefs.getLong("last_backup", 0L)
        _backupCount.value = prefs.getInt("backup_count", 0)
        _cloudBytes.value = prefs.getLong("cloud_bytes", 0L)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    fun setTheme(v: ThemeMode) { _theme.value = v; prefs.edit().putString("theme", v.name).apply() }
    fun setDynamicColor(v: Boolean) { _dynamicColor.value = v; prefs.edit().putBoolean("dynamic_color", v).apply() }
    fun setExpressive(v: Boolean) { _expressive.value = v; prefs.edit().putBoolean("expressive", v).apply() }
    fun setAutoUpdate(v: Boolean) { _autoUpdate.value = v; prefs.edit().putBoolean("auto_update", v).apply() }
    fun setUpdateWifiOnly(v: Boolean) { _updateWifiOnly.value = v; prefs.edit().putBoolean("update_wifi_only", v).apply() }
    fun setUpdateFrequency(v: UpdateFrequency) { _updateFrequency.value = v; prefs.edit().putString("update_frequency", v.name).apply() }
    fun setRemindSoon(v: Boolean) { _remindSoon.value = v; prefs.edit().putBoolean("remind_soon", v).apply() }
    fun setSoonDays(v: Int) { _soonDays.value = v; prefs.edit().putInt("soon_days", v).apply() }
    fun setRemindExpired(v: Boolean) { _remindExpired.value = v; prefs.edit().putBoolean("remind_expired", v).apply() }
    fun setRemindLow(v: Boolean) { _remindLow.value = v; prefs.edit().putBoolean("remind_low", v).apply() }
    fun setUsualLow(v: String) { _usualLow.value = v; prefs.edit().putString("usual_low", v).apply() }
    fun setReminderTime(v: String) { _reminderTime.value = v; prefs.edit().putString("reminder_time", v).apply() }
    fun setHideOnLock(v: Boolean) { _hideOnLock.value = v; prefs.edit().putBoolean("hide_on_lock", v).apply() }
    fun setDateFormat(v: DateFormat) { Dates.format = v; SharedSettings.choose("date_format", v.pattern) }
    fun setOrder(v: Order) { _order.value = v; prefs.edit().putString("order", v.key).apply() }
    fun setSwipeTried() { if (!_swipeTried.value) { _swipeTried.value = true; prefs.edit().putBoolean("swipe_tried", true).apply() } }
    fun setSwipeShown() { if (!_swipeShown.value) { _swipeShown.value = true; prefs.edit().putBoolean("swipe_shown", true).apply() } }
    fun setShareTried() { _shareTried.value = true; prefs.edit().putBoolean("same_in_all_apps_tried", true).apply() }
    fun setDateFormatTried() { _dateFormatTried.value = true; prefs.edit().putBoolean("date_format_tried", true).apply() }
    fun setLookUp(v: Boolean) { _lookUp.value = v; prefs.edit().putBoolean("look_up", v).apply() }

    fun setShare(v: Boolean) { _share.value = v; prefs.edit().putBoolean("share", v).apply() }

    /** Changes in the shared list that were answered on this phone, so each is only shown until then. */
    fun isSettled(change: String) = change in prefs.getStringSet("settled", null).orEmpty()
    @Synchronized fun settle(change: String) { prefs.edit().putStringSet("settled", prefs.getStringSet("settled", null).orEmpty() + change).apply() }

    fun setAutoBackup(v: Boolean) { _autoBackup.value = v; prefs.edit().putBoolean("auto_backup", v).apply() }
    fun setBackupEveryHours(v: Int) { _backupEveryHours.value = v; prefs.edit().putInt("backup_every_hours", v).apply() }
    fun setBackupPictures(v: Boolean) { _backupPictures.value = v; prefs.edit().putBoolean("backup_pictures", v).apply() }
    fun setBackupWifiOnly(v: Boolean) { _backupWifiOnly.value = v; prefs.edit().putBoolean("backup_wifi_only", v).apply() }

    fun setBackupDone(time: Long, count: Int, bytes: Long) {
        _lastBackup.value = time; _backupCount.value = count; _cloudBytes.value = bytes
        prefs.edit().putLong("last_backup", time).putInt("backup_count", count).putLong("cloud_bytes", bytes).apply()
    }

    /** Packages deleted here that the backup may still have; the next backup deletes them there too. */
    val pendingDeletes: Set<String> get() = prefs.getStringSet("pending_deletes", null).orEmpty().toSet()

    @Synchronized fun markDeleted(id: String) { prefs.edit().putStringSet("pending_deletes", pendingDeletes + id).apply() }

    @Synchronized fun clearDeleted(ids: Set<String>) { prefs.edit().putStringSet("pending_deletes", pendingDeletes - ids).apply() }

    /** Android's question about notifications was shown once, after the first save. */
    var askedNotifications: Boolean
        get() = prefs.getBoolean("asked_notifications", false)
        set(v) { prefs.edit().putBoolean("asked_notifications", v).apply() }

    /** The day (ISO) the daily check last ran. */
    var lastReminderDay: String?
        get() = prefs.getString("last_reminder_day", null)
        set(v) { prefs.edit().putString("last_reminder_day", v).apply() }

    /** The release (label + build) last announced in a notification, so each is announced once. */
    var lastUpdateNotified: String?
        get() = prefs.getString("update_notified", null)
        set(v) { prefs.edit().putString("update_notified", v).apply() }

    // "What's new": the version the user last saw, and whether this is the first run.
    var lastSeenVersion: String?
        get() = prefs.getString("last_seen_version", null)
        set(v) { prefs.edit().putString("last_seen_version", v).apply() }
}
