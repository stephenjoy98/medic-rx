package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.AppSheet
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.common.ui.WideAlertDialog
import io.github.stephenjoy98.common.ui.BackButton
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.ui.AppTextField
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.TiledCard
import io.github.stephenjoy98.common.theme.spatialSpring
import io.github.stephenjoy98.common.ui.SwipeSnackbarHost
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.cloud.SharedList
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.lookup.Facts
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.store.Group
import io.github.stephenjoy98.medicrx.store.Spacing
import io.github.stephenjoy98.medicrx.store.TooSoon
import io.github.stephenjoy98.medicrx.store.Use
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** What isn't taken by the hour. */
private val UNTIMED = setOf("pods", "sensors", "needles", "vials", "pens", "pieces")

private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE")

private fun day(ms: Long, today: LocalDate): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().let {
    when {
        it == today -> "Today"
        it.year == today.year -> it.format(WEEKDAY) + " · " + showDate(it)
        else -> showDate(it)
    }
}

/** The same with the time of day. */
internal fun moment(ms: Long, today: LocalDate) = day(ms, today) + ", " + Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(CLOCK)

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

/** "In 15 months", "In 34 days", "28 days ago". */
fun whenExpires(date: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, date)
    val months = ChronoUnit.MONTHS.between(today, date)
    fun n(v: Long, unit: String) = "$v $unit${if (v == 1L) "" else "s"}"
    return when {
        days == 0L -> "Today is its last day"
        days < -60 -> n(-months, "month") + " ago"
        days < 0 -> n(-days, "day") + " ago"
        days <= 60 -> "In " + n(days, "day")
        months < 24 -> "In " + n(months, "month")
        else -> "In " + n(months / 12, "year")
    }
}

/** One package: what's left, what was used and when it expires. [askGone] opens the question to delete it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackageScreen(id: String, askGone: Boolean, onBack: () -> Unit, open: (Page) -> Unit) {
    val all = Meds.packages.collectAsStateWithLifecycle().value ?: return
    val p = all.firstOrNull { it.id == id }
    if (p == null) { LaunchedEffect(Unit) { onBack() }; return }
    val uses by remember(id) { Meds.dao.uses(id) }.collectAsStateWithLifecycle(emptyList())
    // Of every box of the product, the discarded ones too.
    val everything by remember { Meds.dao.everything() }.collectAsStateWithLifecycle(emptyList())
    val everyUse by remember { Meds.dao.allUses() }.collectAsStateWithLifecycle(emptyList())
    val spacing = remember(everything, everyUse) { Spacing(everything, everyUse) }
    val product = spacing.product(id).ifEmpty { listOf(p) }
    val apart = Spacing.hours(product); val most = Spacing.most(product)
    var setting by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val lookUp by Prefs.lookUp.collectAsStateWithLifecycle()
    val listOn = remember(lookUp) { SharedList.canAsk(context) }
    val soonDays by Prefs.soonDays.collectAsStateWithLifecycle()
    val today = rememberToday()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var using by rememberSaveable { mutableStateOf(false) }
    var correcting by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(askGone) }
    var menu by remember { mutableStateOf(false) }
    val group = remember(all, p, today) { Group.with(p, all, today) }
    // Low is about all its packages together, as on its card.
    val marks = Mark.of(p, today, soonDays) - Mark.LOW + (if (group.isLow) setOf(Mark.LOW) else emptySet())
    val expired = Mark.EXPIRED in marks

    fun told(message: String, change: Long?) {
        if (change == null) return
        Haptics.play(Haptic.CONFIRM)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(message, "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) Meds.undo(change)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {}, navigationIcon = { BackButton(onBack) },
                actions = {
                    TipIconButton(R.drawable.ic_edit, "Edit", { Drafts.current.value = Draft.of(p); open(Page.Form) })
                    // An expired one has its own button for this, at the bottom.
                    if (!expired) Box {
                        TipIconButton(R.drawable.ic_more_vert, "More", { menu = true })
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Delete") }, leadingIcon = { MaterialIcon(R.drawable.ic_delete, null) }, onClick = tapped(Haptic.WARNING) { menu = false; deleting = true })
                        }
                    }
                },
            )
        },
        snackbarHost = { SwipeSnackbarHost(snackbar) },
        bottomBar = {
            if (expired) Button(
                onClick = tapped(Haptic.WARNING) { deleting = true }, colors = discardColours(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp).height(54.dp),
            ) { MaterialIcon(R.drawable.ic_delete, null, Modifier.size(20.dp)); Text("Discard medication", Modifier.padding(start = 8.dp)) }
        },
    ) { padding ->
        // The bar at the bottom has room for the phone's own; without it the page leaves that room.
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                MedImage(Meds.picture(p), Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)), targetPx = 240)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(p.name, style = MaterialTheme.typography.titleLarge)
                    p.otherNames.lines().filter { it.isNotBlank() }.joinToString(", ").ifEmpty { null }?.let { Text("Also called $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    substance(p).ifEmpty { null }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            if (expired) Surface(color = Mark.EXPIRED.back, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    MaterialIcon(R.drawable.ic_error, null, tint = Mark.EXPIRED.color)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Expired ${showDate(p.expiryDate)}", style = MaterialTheme.typography.bodyLarge)
                        Text(whenExpires(p.expiryDate, today), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            ChangedCard(p)
            TiledCard(Modifier.padding(horizontal = 12.dp)) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ring(p, Mark.LOW in marks)
                    Column(Modifier.padding(start = 20.dp)) {
                        val used = uses.filter { it.kind == Use.USED }.sumOf { it.amount }
                        Text(if (used > 0) "${Amounts.show(used, p.unit)} used" else "None used yet", style = MaterialTheme.typography.bodyLarge)
                        Text("Since ${day(p.createdAt, today).substringAfter(" · ").replace("Today", "today")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 10.dp))
                        if (!expired) Button(onClick = tapped { using = true }, enabled = p.left > 0, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) { Text("I used some", maxLines = 1) }
                        FilledTonalButton(onClick = tapped { correcting = true }, modifier = Modifier.fillMaxWidth()) { Text("Correct count", maxLines = 1) }
                    }
                }
            }
            SettingsGroup(null, Modifier.padding(top = 12.dp)) {
                if (!expired) tile { SettingRow(if (Mark.SOON in marks) Mark.SOON.icon else R.drawable.ic_event, "Expires " + showDate(p.expiryDate), whenExpires(p.expiryDate, today)) }
                if (!expired) tile { SettingRow(R.drawable.ic_inventory_2, "Low at ${Amounts.show(group.lowAt, p.unit)}", if (group.isLow) "It's there now" else if (group.packages.size > 1) "All of them together: ${Amounts.show(group.left)} now" else "Tells you once, when it gets there") }
                // Needles and sensors have no time between two, but whoever set one can change it.
                if (apart > 0 || most > 0 || p.unit !in UNTIMED) tile {
                    SettingRow(R.drawable.ic_timer, if (apart > 0) "At least ${hoursText(apart)} apart" else "Ask when it's too soon", if (apart == 0.0) "Set the hours between two, as your box says" else if (p.directions.isNotEmpty()) "The box says “${p.directions}”, checked by you" else "Set by you", onClick = { setting = true })
                }
                if (most > 0) tile { SettingRow(R.drawable.ic_calendar_month, "At most ${Amounts.show(most, p.unit)} in 24 hours", "${Amounts.show(spacing.inDay(id, System.currentTimeMillis()))} in the last 24 hours", onClick = { setting = true }) }
                val numbers = listOf("DIN" to p.din, "Lot" to p.lot).filter { it.second.isNotEmpty() }.joinToString(" · ") { "${it.first} ${it.second}" }
                val upc = p.upc.takeIf { it.isNotEmpty() }?.let { "UPC $it" }
                if (numbers.isNotEmpty() || upc != null) tile { SettingRow(R.drawable.ic_tag, numbers.ifEmpty { upc!! }, upc.takeIf { numbers.isNotEmpty() }) }
                if (Facts.shareable(p.upc) && listOn) tile {
                    SettingRow(R.drawable.ic_edit_note, "Suggest a change", "New name, picture or version", onClick = { open(Page.Suggest(p.id)) }, chevron = true)
                }
                if (p.notes.isNotEmpty()) tile { SettingRow(R.drawable.ic_notes, "Notes", p.notes) }
            }
            val others = all.filter { it.sameProduct(p) }
            if (others.isNotEmpty()) SettingsGroup(if (others.size == 1) "Your other package" else "Your other packages") {
                for (o in others) tile {
                    SettingRow(R.drawable.ic_medication, "${Amounts.show(o.left)} of ${Amounts.show(o.size, o.unit)}", "Expires ${showDate(o.expiryDate)}", onClick = { open(Page.Package(o.id)) }, chevron = true)
                }
            }
            if (uses.isNotEmpty()) SettingsGroup("History") {
                for (u in uses.take(5)) tile {
                    if (u.kind == Use.USED) SettingRow(R.drawable.ic_remove_circle, "Used ${Amounts.show(u.amount)}", moment(u.at, today))
                    else SettingRow(R.drawable.ic_edit, "Count corrected by ${if (u.amount > 0) "−" else "+"}${Amounts.show(kotlin.math.abs(u.amount))}", moment(u.at, today))
                }
                val ids = product.map { it.id }.toSet()
                val times = everyUse.count { it.packageId in ids && it.kind == Use.USED }
                if (times > 0) tile { SettingRow(R.drawable.ic_history, "Show all in History", if (times == 1) "Used once" else "Used $times times", onClick = { open(Page.History(id)) }, chevron = true) }
            }
        }
    }

    if (using && p.left > 0) UseSheet(group, listOf(p), onDismiss = { using = false }) { _, amount, at ->
        using = false
        scope.launch { told("${Amounts.show(amount, p.unit)} used", Meds.use(p.id, amount, at)) }
    }
    if (setting) ApartDialog(apart, most, p.unit, { setting = false }) { h, m ->
        setting = false
        scope.launch { Meds.setApart(product, h, m, if (h == apart) p.directions else ""); Haptics.play(if (h == 0.0 && m == 0.0) Haptic.OFF else Haptic.CONFIRM) }
    }
    if (correcting) CorrectDialog(p, onDismiss = { correcting = false }) { left ->
        correcting = false
        scope.launch { told("Now ${Amounts.show(left)} left", Meds.correct(p.id, left)) }
    }
    if (deleting && expired) DiscardDialog(listOf(p)) { deleting = false }
    else if (deleting) {
        // One that's used up is deleted this way too. Without a use there's no history to ask about.
        val used = uses.any { it.kind == Use.USED }
        var keep by rememberSaveable { mutableStateOf(true) }
        WideAlertDialog(
            onDismiss = { deleting = false }, title = "Delete this package?",
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("${p.name}, ${Amounts.show(p.left, p.unit)} left${if (used && keep) "" else ", and its history"}. This can't be undone.", style = MaterialTheme.typography.bodyLarge)
                    if (used) KeepInStats(keep) { keep = it }
                }
            },
            confirm = { Button(colors = discardColours(), onClick = tapped { deleting = false; scope.launch { deleteFelt(p.id, used && keep) } }) { Text("Delete") } },
            dismiss = { FilledTonalButton(onClick = tapped { deleting = false }) { Text("Cancel") } },
        )
    }
}

/** What's left, as a ring round the number. */
@Composable
private fun Ring(p: MedPackage, low: Boolean) {
    val share by animateFloatAsState((p.left / p.size).toFloat().coerceIn(0f, 1f), spatialSpring(), label = "left")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val fill = if (low) Mark.LOW.color else MaterialTheme.colorScheme.primary
    Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = 12.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            if (share > 0.005f) drawArc(fill, -90f, 360f * share.coerceAtMost(1f), false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Amounts.show(p.left), style = if (Amounts.show(p.left).length > 4) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge)
            Text("of ${Amounts.show(p.size)} left", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

private val DISCARD = Color(0xFFC62828)

@Composable
fun discardColours() = ButtonDefaults.buttonColors(containerColor = DISCARD, contentColor = Color.White)

/** Deletes a package and buzzes once it's gone, also when the page it was asked on has closed by then. */
private suspend fun deleteFelt(id: String, keep: Boolean) = withContext(NonCancellable) { if (keep) Meds.discardKeepingHistory(id) else Meds.delete(id); Haptics.play(Haptic.REJECT) }

/** Whether what was used of something that's going stays in My stats. */
@Composable
private fun KeepInStats(keep: Boolean, onChange: (Boolean) -> Unit) = Surface(
    checked = keep, onCheckedChange = switched(onChange), color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        MaterialIcon(R.drawable.ic_insights, null)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Keep it in My stats", style = MaterialTheme.typography.bodyLarge)
            Text("What you used, with its lot. On this phone and in your backup.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(keep, onCheckedChange = null)
    }
}

/** Asked before expired [packages] of one product go; the page or card it was opened from goes with it. */
@Composable
fun DiscardDialog(packages: List<MedPackage>, onDone: () -> Unit) {
    val p = packages.first()
    val n = packages.size
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var keep by rememberSaveable { mutableStateOf(true) }
    WideAlertDialog(
        onDismiss = onDone, title = if (n > 1) "Discard all $n packages?" else "Discard this medication?", icon = { MaterialIcon(R.drawable.ic_delete, null, tint = Mark.EXPIRED.color) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${p.name}, ${Amounts.show(packages.sumOf { it.left }, p.unit)} left, expired ${showDate(p.expiryDate)}${if (packages.any { it.expiry != p.expiry }) " to " + showDate(packages.last().expiryDate) else ""}. ${if (n > 1) "They leave your list, and you get no more reminders about them." else "It leaves your list, and you get no more reminders about it."}", style = MaterialTheme.typography.bodyLarge)
                Text("Pharmacies take back old medicine.", style = MaterialTheme.typography.bodyLarge)
                KeepInStats(keep) { keep = it }
            }
        },
        // Closed only once it's gone: closing first would end the deleting along with the dialog.
        confirm = { Button(enabled = !busy, colors = discardColours(), onClick = tapped { busy = true; scope.launch { packages.forEach { deleteFelt(it.id, keep) }; onDone() } }) { Text("Discard") } },
        dismiss = { FilledTonalButton(onClick = tapped(onClick = onDone)) { Text("Cancel") } },
    )
}

/** [UseCard] as a sheet over the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UseSheet(group: Group, packages: List<MedPackage>, onDismiss: () -> Unit, onSave: (MedPackage, Double, Long) -> Unit) =
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) { UseCard(group, packages, null, onDismiss, onSave) }
    }

/**
 * "How much did you use?" It only counts: nothing here says how many to take. [packages] are those of [group] to choose from, the one that expires
 * first picked unless [likely] says another, as its lot was read. [header] takes the place of the words at the top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UseCard(group: Group, packages: List<MedPackage>, likely: String?, onCancel: () -> Unit, onSave: (MedPackage, Double, Long) -> Unit, header: (@Composable () -> Unit)? = null) {
    val today = remember { LocalDate.now() }
    var time by remember { mutableStateOf(LocalTime.now()) }
    var date by remember { mutableStateOf(today) }
    var picking by remember { mutableStateOf(false) }
    val ahead = LocalDateTime.of(date, time).isAfter(LocalDateTime.now())
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val p = packages.firstOrNull { it.id == chosen } ?: packages.firstOrNull { it.id == likely } ?: packages.first()
    // Liquids go by five; things that are counted go by one.
    val step = if (p.unit == "mL" || p.unit == "g") 5.0 else 1.0
    var text by rememberSaveable { mutableStateOf(Amounts.show(minOf(step, p.left))) }
    val amount = Amounts.read(text)
    val ok = amount != null && amount > 0 && amount <= p.left
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // The question, with the moment it was asked about.
    var ask by remember { mutableStateOf<Pair<List<TooSoon>, Long>?>(null) }
    fun by(d: Double) { text = Amounts.show(((amount ?: 0.0) + d).coerceIn(minOf(step, p.left), p.left)) }

    Column {
            if (header != null) header() else {
                Text(if (p.unit == "mL" || p.unit == "g") "How much did you use?" else "How many did you use?", style = MaterialTheme.typography.titleLarge)
                Text("${p.name} · ${Amounts.show(packages.sumOf { it.left })} left" + if (packages.size > 1) " in ${packages.size} packages" else "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (packages.size > 1) {
                Text("From which one?", Modifier.padding(start = 2.dp, top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    packages.forEachIndexed { i, o ->
                        OneRow(o, i, packages.size, firstToExpire(o, packages), Modifier.semantics { selected = o.id == p.id }, onClick = { chosen = o.id; if ((amount ?: 0.0) > o.left) text = Amounts.show(minOf(step, o.left)) }) { RadioButton(o.id == p.id, onClick = null) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                StepButton(R.drawable.ic_remove, "Fewer", (amount ?: 0.0) > minOf(step, p.left)) { by(-step) }
                // The unit goes under the row: in the box's own note it can't be centred.
                AppTextField(
                    text, { text = it.take(7) }, Modifier.weight(1f).padding(horizontal = 12.dp), isError = !ok,
                    textStyle = MaterialTheme.typography.displayMedium.copy(textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                StepButton(R.drawable.ic_add, "More", (amount ?: 0.0) < p.left) { by(step) }
            }
            Text(
                if (amount != null && amount > p.left) "Only ${Amounts.show(p.left)} left" else Amounts.unit(amount ?: 0.0, p.unit),
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
            PressField("When", (if (date == today) "Today" else date.format(WEEKDAY) + " · " + showDate(date)) + ", " + time.format(CLOCK), Modifier.fillMaxWidth(), R.drawable.ic_schedule, R.drawable.ic_expand_more, problem = "That's still to come".takeIf { ahead }) { picking = true }
            if (ok) Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = RoundedCornerShape(20.dp), modifier = Modifier.padding(top = 14.dp).fillMaxWidth()) {
                val after = p.left - amount!!
                // Together with its other packages, as on the card.
                val whole = group.left - amount
                val low = whole <= group.lowAt
                Row(Modifier.padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    MaterialIcon(R.drawable.ic_inventory_2, null, tint = if (low) Mark.LOW.color else null)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(if (group.packages.size > 1) "${Amounts.show(after)} left in it after this, ${Amounts.show(whole)} in all" else "${Amounts.show(after)} left after this", style = MaterialTheme.typography.bodyLarge)
                        Text(if (low) "At or under your level of ${Amounts.show(group.lowAt)}, so it's marked Low" else "Low at ${Amounts.show(group.lowAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = tapped(onClick = onCancel), modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(enabled = ok && !ahead && !busy, modifier = Modifier.weight(1f), onClick = tapped {
                    busy = true
                    val at = LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    scope.launch {
                        val why = Meds.tooSoon(p.id, amount!!, at)
                        busy = false
                        if (why.isEmpty()) onSave(p, amount, at) else ask = why to at
                    }
                }) { Text("Save") }
            }
    }
    ask?.let { (why, at) -> TooSoonDialog(why, p, amount ?: 0.0, at, onCancel = { ask = null; onCancel() }) { ask = null; onSave(p, amount!!, at) } }
    if (picking) WhenDialogs(date, time, { date = it }, { time = it }) { picking = false }
}

/** The calendar, then the clock. [onDay] and [onTime] get what's picked; with [past], a moment still to come can't be. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhenDialogs(date: LocalDate, time: LocalTime, onDay: (LocalDate) -> Unit, onTime: (LocalTime) -> Unit, past: Boolean = false, onClose: () -> Unit) {
    var clock by rememberSaveable { mutableStateOf(false) }
    if (!clock) {
        val today = remember { LocalDate.now() }
        val end = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= end },
        )
        DatePickerDialog(
            onDismissRequest = onClose, dismissButton = { FilledTonalButton(onClick = tapped(onClick = onClose)) { Text("Cancel") } },
            confirmButton = { Button(onClick = tapped {
                state.selectedDateMillis?.let { onDay(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; clock = true
            }) { Text("Next: the time") } },
        ) { DatePicker(state) }
    } else {
        val state = rememberTimePickerState(time.hour, time.minute)
        val ahead = past && LocalDateTime.of(date, LocalTime.of(state.hour, state.minute)).isAfter(LocalDateTime.now())
        WideAlertDialog(
            onClose, "At what time?", text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state)
                    if (ahead) Text("That's still to come", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirm = { Button(enabled = !ahead, onClick = tapped { onTime(LocalTime.of(state.hour, state.minute)); onClose() }) { Text("OK") } },
            dismiss = { FilledTonalButton(onClick = tapped(onClick = onClose)) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StepButton(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) =
    FilledTonalIconButton(onClick = tapped(Haptic.SELECT, onClick), enabled = enabled, modifier = Modifier.size(64.dp), shape = RoundedCornerShape(24.dp)) { MaterialIcon(icon, label, Modifier.size(28.dp)) }

@Composable
private fun CorrectDialog(p: MedPackage, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf(Amounts.show(p.left)) }
    val left = Amounts.read(text)
    val ok = left != null && left <= p.size
    WideAlertDialog(
        onDismiss = onDismiss, title = "How many are left?",
        text = { Field("Left now", text, { text = it }, Modifier.fillMaxWidth(), number = true, note = "Doesn't count as used", problem = if (ok) null else "0 to ${Amounts.show(p.size)}") },
        confirm = { TextButton(enabled = ok, onClick = tapped { onSave(left!!) }) { Text("Save") } },
        dismiss = { TextButton(onClick = tapped(onClick = onDismiss)) { Text("Cancel") } },
    )
}
