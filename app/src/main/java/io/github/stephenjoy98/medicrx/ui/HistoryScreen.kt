package io.github.stephenjoy98.medicrx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.theme.LocalExpressive
import io.github.stephenjoy98.common.ui.*
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.store.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")
private fun at(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()

/** "6 hours", "1 hour", "4.5 hours". */
internal fun hoursText(h: Double) = "${Amounts.show(h)} hour${if (h == 1.0) "" else "s"}"

/** How long ago or how much sooner: "4 hours", "3 h 40 min", "20 minutes". */
internal fun gapText(ms: Long): String {
    val m = ms / 60_000
    fun n(v: Long, unit: String) = "$v $unit${if (v == 1L) "" else "s"}"
    return when { m < 1 -> "less than a minute"; m < 60 -> n(m, "minute"); m % 60 == 0L -> n(m / 60, "hour"); else -> "${m / 60} h ${m % 60} min" }
}

/** What's written under something that was used in spite of the question. */
private fun TooSoon.mark(): String = when (this) {
    is TooSoon.Apart -> "${gapText((hours * Spacing.HOUR).toLong() - gap).replaceFirstChar(Char::titlecase)} sooner than ${hoursText(hours)}"
    is TooSoon.Most -> "${Amounts.show(total)} in 24 hours, over ${Amounts.show(most)}"
    is TooSoon.Same -> "${gapText(gap).replaceFirstChar(Char::titlecase)} after ${other.name}, which also has ${ingredient.lowercase()}"
}

/** Everything that was used, newest first, by day. [of] is a package whose product is picked at first. */
@Composable
fun HistoryScreen(of: String?, onBack: (() -> Unit)?, onMedicines: () -> Unit) {
    val packages = remember { Meds.dao.everything() }.collectAsStateWithLifecycle(null).value
    val uses = remember { Meds.dao.allUses() }.collectAsStateWithLifecycle(null).value
    // A package of the medicine that's picked, or null for all of them.
    var only by rememberSaveable { mutableStateOf(of) }
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val today = rememberToday()
    if (packages == null || uses == null) return
    val spacing = remember(packages, uses) { Spacing(packages, uses) }
    val byId = remember(packages) { packages.associateBy { it.id } }
    // The medicines that were used, the latest first.
    val products = remember(packages, uses) { uses.asReversed().filter { it.kind == Use.USED }.map { spacing.product(it.packageId) }.filter { it.isNotEmpty() }.distinctBy { it[0].id } }
    val days = remember(packages, uses, only) {
        val ids = only?.let { o -> spacing.product(o).map { it.id }.toSet() }
        // A count that was put right isn't something used: it only shows with one medicine picked.
        uses.asReversed().filter { u -> u.packageId in byId && if (ids == null) u.kind == Use.USED else u.packageId in ids }.groupBy { at(it.at).toLocalDate() }.toList()
    }
    val outer = if (LocalExpressive.current) 24.dp else 16.dp

    fun told(text: String, undo: suspend () -> Unit) {
        Haptics.play(Haptic.CONFIRM)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(text, "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) undo()
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp + LocalDockInset.current)) {
            item("title") {
                if (onBack != null) Box(Modifier.padding(4.dp)) { BackButton(onBack) }
                Text("History", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(start = 24.dp, top = if (onBack == null) 40.dp else 8.dp, bottom = 14.dp))
            }
            if (products.isEmpty()) item("empty") {
                EmptyState(R.drawable.ic_history, "Nothing used yet", "Swipe a medicine's card, or scan it, to note what you used. Everything you note is listed here.", Modifier.padding(top = 32.dp)) {
                    Button(onClick = tapped { onMedicines() }) { Text("To your medicines") }
                }
            } else item("chips") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("All", null, only == null) { only = null }
                    for (p in products) Chip(p.maxBy { it.updatedAt }.name, null, p.any { it.id == only }) { only = p[0].id }
                }
            }
            for ((day, list) in days) {
                item("day$day") {
                    val name = when (day) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> showDate(day) }
                    Text("$name · ${list.size}", Modifier.padding(start = 24.dp, top = 18.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                itemsIndexed(list, key = { _, u -> u.id }) { i, u ->
                    val p = byId.getValue(u.packageId)
                    val marks = remember(u, spacing) { if (u.kind == Use.USED) spacing.check(u) else emptyList() }
                    Surface(onClick = tapped { picked = u.id }, shape = tileShape(i, list.size, outer), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 2.dp).animateItem()) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            MedImage(Meds.picture(p), Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), targetPx = 160)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(p.name, style = MaterialTheme.typography.bodyLarge)
                                Text(what(u, p), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                for (m in marks) Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    MaterialIcon(R.drawable.ic_schedule, null, Modifier.size(15.dp), Mark.SOON.color)
                                    Text(m.mark(), Modifier.padding(start = 5.dp), style = MaterialTheme.typography.bodySmall, color = Mark.SOON.color)
                                }
                            }
                            Text(at(u.at).format(CLOCK), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
        SwipeSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalDockInset.current))
    }

    val u = uses.firstOrNull { it.id == picked }
    if (u != null) EntrySheet(u, byId.getValue(u.packageId), { picked = null }, onCorrect = { ms ->
        picked = null
        scope.launch { Meds.moveUse(u.id, ms); told("Time corrected") { Meds.moveUse(u.id, u.at) } }
    }) {
        picked = null
        scope.launch { Meds.undo(u.id); told("Taken back") { Meds.again(u) } }
    }
}

private fun what(u: Use, p: MedPackage) = if (u.kind == Use.USED) Amounts.show(u.amount, p.unit) else "Count corrected by ${if (u.amount > 0) "−" else "+"}${Amounts.show(abs(u.amount))}"

/** One thing that was used: put its time right, see which box it was from, or take it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntrySheet(u: Use, p: MedPackage, onDismiss: () -> Unit, onCorrect: (Long) -> Unit, onTakeBack: () -> Unit) {
    val today = rememberToday()
    var correcting by rememberSaveable { mutableStateOf(false) }
    val used = u.kind == Use.USED
    AppSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            Row(Modifier.padding(horizontal = 24.dp).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                MedImage(Meds.picture(p), Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)), targetPx = 200)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium)
                    Text(what(u, p) + if (used) " used" else "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SettingsGroup(null) {
                tile { if (used) SettingRow(R.drawable.ic_schedule, "Correct the time", moment(u.at, today), onClick = { correcting = true }) else SettingRow(R.drawable.ic_schedule, moment(u.at, today)) }
                tile { SettingRow(R.drawable.ic_inventory_2, "From the package that expires ${showDate(p.expiryDate)}", (if (p.lot.isBlank()) "No lot noted" else "Lot ${p.lot}") + if (p.gone > 0) " · discarded since" else "") }
                tile { SettingRow(R.drawable.ic_undo, "Take it back", if (used) "It wasn't used: ${Amounts.show(u.amount, p.unit)} ${if (u.amount == 1.0) "goes" else "go"} back to the count" else "The count goes back to what it was", onClick = onTakeBack) }
            }
        }
    }
    if (correcting) {
        val start = remember(u.id) { at(u.at) }
        var date by remember { mutableStateOf(start.toLocalDate()) }
        WhenDialogs(date, start.toLocalTime().withSecond(0).withNano(0), onDay = { date = it }, onTime = { onCorrect(LocalDateTime.of(date, it).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) }, past = true) { correcting = false }
    }
}

/**
 * The question before [amount] of [p] is noted although it's sooner than the person's own limits, or close to another medicine with the same
 * ingredient. It repeats what was noted and what they set; whether to go on is theirs.
 */
@Composable
fun TooSoonDialog(why: List<TooSoon>, p: MedPackage, amount: Double, time: Long, onCancel: () -> Unit, onUse: () -> Unit) {
    val today = remember { LocalDate.now() }
    LaunchedEffect(Unit) { Haptics.play(Haptic.WARNING) }
    /** Today only the time, otherwise with its day. */
    fun whenIt(ms: Long) = if (at(ms).toLocalDate() == today) at(ms).format(CLOCK) else if (at(ms).toLocalDate() == today.plusDays(1)) "tomorrow, ${at(ms).format(CLOCK)}" else moment(ms, today)
    val now = abs(System.currentTimeMillis() - time) < 120_000
    WideAlertDialog(
        onDismiss = onCancel, icon = { MaterialIcon(if (why[0] is TooSoon.Same) R.drawable.ic_error else R.drawable.ic_schedule, null, Modifier.size(30.dp), Mark.SOON.color) },
        title = when (val w = why[0]) {
            is TooSoon.Apart -> if (w.gap < 60_000) "Less than a minute since the last one" else "Only ${gapText(w.gap)} since the last one"
            is TooSoon.Most -> "That makes ${Amounts.show(w.total, p.unit)} in 24 hours"
            is TooSoon.Same -> "This also has ${w.ingredient.lowercase()}"
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (w in why) {
                    Text(when (w) {
                        is TooSoon.Apart -> if (p.directions.isNotEmpty()) "The box says “${p.directions}”, and you picked at least ${hoursText(w.hours)} apart." else "You set at least ${hoursText(w.hours)} apart."
                        is TooSoon.Most -> "At most ${Amounts.show(w.most, p.unit)} in 24 hours is what you set from the box."
                        is TooSoon.Same -> "You used another medicine with the same ingredient ${gapText(w.gap)} ${if (w.gap < 60_000) "before" else if (now) "ago" else "before"}. They can count towards the same limit: ask a pharmacist if you're not sure."
                    }, style = MaterialTheme.typography.bodyLarge)
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            when (w) {
                                is TooSoon.Apart -> { Fact("Last used", "${Amounts.show(w.last.amount, p.unit)}, ${whenIt(w.last.at)}"); Fact(if (now) "Now" else "This one", whenIt(time)); Fact("${hoursText(w.hours)} apart from", whenIt(w.until)) }
                                is TooSoon.Most -> { Fact("In the 24 hours before", Amounts.show(w.before, p.unit)); Fact(if (now) "Now" else "This one", Amounts.show(amount, p.unit)) }
                                is TooSoon.Same -> { Fact(w.other.name, "${Amounts.show(w.last.amount, w.other.unit)}, ${whenIt(w.last.at)}"); Fact(p.name, if (now) "now, ${whenIt(time)}" else whenIt(time)) }
                            }
                        }
                    }
                }
            }
        },
        confirm = { FilledTonalButton(onClick = tapped { onUse() }) { Text("Use anyway") } },
        dismiss = { Button(onClick = tapped { onCancel() }) { Text("Cancel") } },
    )
}

@Composable
private fun Fact(what: String, value: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.titleSmall)
}

/** Hours between two as typed: null when it can't be, 0 when left empty. */
internal fun readHours(s: String): Double? = if (s.isBlank()) 0.0 else Amounts.read(s)?.takeIf { it <= Spacing.MOST_HOURS }

/** Sets or changes the time between two and the most in 24 hours; an empty box turns its question off. */
@Composable
fun ApartDialog(apart: Double, most: Double, unit: String, onDismiss: () -> Unit, onSave: (Double, Double) -> Unit) {
    var hours by rememberSaveable { mutableStateOf(if (apart > 0) Amounts.show(apart) else "") }
    var many by rememberSaveable { mutableStateOf(if (most > 0) Amounts.show(most) else "") }
    val h = readHours(hours); val m = if (many.isBlank()) 0.0 else Amounts.read(many)
    WideAlertDialog(
        onDismiss = onDismiss, title = "When is it too soon?",
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Copy it from the box or your pharmacy's label. MedicRx asks before you note one sooner, or more. Leave a box empty for no question.", style = MaterialTheme.typography.bodyLarge)
                Field("Hours apart, at least", hours, { hours = it.take(5) }, Modifier.fillMaxWidth(), number = true, hint = "Not set", problem = "Up to ${Spacing.MOST_HOURS} hours".takeIf { h == null })
                Field("Most in 24 hours, in $unit", many, { many = it.take(7) }, Modifier.fillMaxWidth(), number = true, hint = "Not set", problem = "A number".takeIf { m == null })
            }
        },
        confirm = { Button(enabled = h != null && m != null, onClick = tapped { onSave(h!!, m!!) }) { Text("Save") } },
        dismiss = { FilledTonalButton(onClick = tapped { onDismiss() }) { Text("Cancel") } },
    )
}
