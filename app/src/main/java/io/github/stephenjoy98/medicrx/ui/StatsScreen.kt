package io.github.stephenjoy98.medicrx.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.localization.DateFormat
import io.github.stephenjoy98.common.localization.Dates
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.TiledCard
import io.github.stephenjoy98.common.ui.AppSheet
import io.github.stephenjoy98.common.ui.EmptyState
import io.github.stephenjoy98.common.ui.LocalDockInset
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.SwipeSnackbarHost
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.store.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class StatsTab(val label: String) { OVERVIEW("Overview"), TIMELINE("Timeline"), HOW_LONG("How long"), LOTS("Lots") }

/** How much of the timeline fits on a screen: [perDay] is a day's height, [every] how many days there are between two dates at its side. */
private enum class Scale(val label: String, val perDay: Dp, val every: Int) {
    WEEK("Week", 66.dp, 1), MONTH("Month", 15.5.dp, 7), QUARTER("3 months", 5.2.dp, 14), YEAR("Year", 1.4.dp, 30)
}

/** Each kind keeps its colour on every tab and however many there are. Checked for people who can't tell some colours apart; there's always a name beside it. */
@Composable
private fun colourOf(unit: String): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (unit) {
        "pods" -> if (dark) Color(0xFF3987E5) else Color(0xFF2A78D6)
        "sensors" -> if (dark) Color(0xFF199E70) else Color(0xFF14805A)
        "vials" -> if (dark) Color(0xFFC98500) else Color(0xFFB87700)
        else -> if (dark) Color(0xFFD55181) else Color(0xFFC93F73)
    }
}

private fun String.capital() = replaceFirstChar { it.titlecase() }
private fun one(v: Double) = "%.1f".format(Locale.ROOT, v)
private fun at(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()

/** "12-27", "Dec 27" or "27 Dec": a date without its year, in the order of the format that's chosen. */
private fun shortDate(d: LocalDate): String = when (Dates.format) {
    DateFormat.ISO -> d.toString().drop(5)
    DateFormat.DAY_MONTH_YEAR, DateFormat.DAY_MON_YEAR -> d.format(DateTimeFormatter.ofPattern("d MMM"))
    else -> d.format(DateTimeFormatter.ofPattern("MMM d"))
}

/** My stats: what was used, when, how long each lasted and of which lot. Everything on it comes from what was noted on this phone; nothing is sent. */
@Composable
fun StatsScreen(onMedicines: () -> Unit) {
    val packages = remember { Meds.dao.everything() }.collectAsStateWithLifecycle(null).value
    val uses = remember { Meds.dao.allUses() }.collectAsStateWithLifecycle(null).value
    var tab by rememberSaveable { mutableStateOf(StatsTab.OVERVIEW) }
    var scale by rememberSaveable { mutableStateOf(Scale.MONTH) }
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val today = rememberToday()
    if (packages == null || uses == null) return
    val now = remember(packages, uses, today) { System.currentTimeMillis() }
    val stats = remember(packages, uses, now) { Stats(packages, uses, now) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 24.dp + LocalDockInset.current)) {
            Text("My stats", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(start = 24.dp, top = 40.dp, bottom = 14.dp))
            if (stats.lasting.isEmpty() && stats.counted.isEmpty()) {
                EmptyState(
                    R.drawable.ic_insights, "Nothing used yet", "Note what you use, by swiping its card or scanning it. Here you then see how much, how often and how long each one lasts.",
                    Modifier.padding(top = 32.dp),
                ) { Button(onClick = tapped(onClick = onMedicines)) { Text("To your medicines") } }
                return@Column
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in StatsTab.entries) Chip(t.label, null, tab == t) { tab = t }
            }
            Spacer(Modifier.height(8.dp))
            when (tab) {
                StatsTab.OVERVIEW -> Overview(stats, now)
                StatsTab.TIMELINE -> if (stats.lasting.isEmpty()) NothingLasts() else Timeline(stats, now, scale, { scale = it }, picked) { picked = it.use.id }
                StatsTab.HOW_LONG -> if (stats.lasting.isEmpty()) NothingLasts() else HowLong(stats)
                StatsTab.LOTS -> if (stats.lasting.isEmpty()) NothingLasts() else Lots(stats)
            }
        }
        SwipeSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalDockInset.current))
    }

    stats.lasting.firstNotNullOfOrNull { l -> l.spans.firstOrNull { it.use.id == picked } }?.let { span ->
        SpanSheet(span, now, onDismiss = { picked = null }) { time ->
            picked = null
            scope.launch {
                Meds.moveUse(span.use.id, time)
                Haptics.play(Haptic.CONFIRM)
                snackbar.currentSnackbarData?.dismiss()
                if (snackbar.showSnackbar("Time corrected", "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) Meds.moveUse(span.use.id, span.start)
            }
        }
    }
}

/** For someone who only has things that are counted, such as tablets. */
@Composable
private fun NothingLasts() = Text(
    "This is for things you use one at a time, each until the next: pods, sensors, vials and pens. Use one and it shows here.",
    Modifier.padding(horizontal = 28.dp, vertical = 20.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** What tells two products of one kind apart: "Pods" when there's one, else their names. */
private fun Stats.nameOf(l: Lasting) = if (lasting.count { it.unit == l.unit } == 1) l.unit.capital() else l.face.name

@Composable
private fun Dot(c: Color) = Box(Modifier.size(10.dp).background(c, CircleShape))

@Composable
private fun Small(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Overview(stats: Stats, now: Long) {
    TiledCard(Modifier.padding(horizontal = 12.dp).padding(top = 6.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Small("You've counted with MedicRx for")
            Text(Stats.howLong(stats.since!!, now, ZoneId.systemDefault()), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Small("Since ${showDate(at(stats.since).toLocalDate())}")
        }
    }
    val cells = buildList<@Composable () -> Unit> {
        for (l in stats.lasting) add {
            val often = l.average?.let { "1 every ${one(it)} days" } ?: if (l.spans.size == 1) "The first one" else "No average yet"
            StatTile(Amounts.show(l.used), "${Amounts.unit(l.used, l.unit)} used", if (stats.nameOf(l) == l.face.name) "${l.face.name} · ${often.replaceFirstChar { it.lowercase() }}" else often, colourOf(l.unit))
        }
        for (c in stats.counted) add { StatTile(Amounts.show(c.used), "${Amounts.unit(c.used, c.unit)} used", "From ${c.products} product${if (c.products == 1) "" else "s"}") }
        add { StatTile("${stats.packagesAdded}", if (stats.packagesAdded == 1) "package added" else "packages added", if (stats.lots == 0) "No lots noted" else "From ${stats.lots} lot${if (stats.lots == 1) "" else "s"}") }
    }
    Column(Modifier.padding(horizontal = 12.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (pair in cells.chunked(2)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (cell in pair) Box(Modifier.weight(1f).fillMaxHeight()) { cell() }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatTile(number: String, what: String, more: String, colour: Color? = null) =
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(number, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (colour != null) Dot(colour)
                Text(what, style = MaterialTheme.typography.bodyLarge)
            }
            Small(more)
        }
    }

private val AXIS = 52.dp
private val HEAD = 34.dp

/** A page this tall is as much as a phone draws smoothly; further back is under a longer span. */
private val TALLEST = 20_000.dp

@Composable
private fun Timeline(stats: Stats, now: Long, scale: Scale, onScale: (Scale) -> Unit, picked: Long?, onPick: (Span) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Small("A block is one that you used", Modifier.weight(1f))
        Box {
            FilledTonalButton(onClick = tapped { menu = true }, contentPadding = PaddingValues(start = 16.dp, end = 10.dp)) {
                Text(scale.label)
                MaterialIcon(R.drawable.ic_expand_more, null, Modifier.padding(start = 4.dp).size(20.dp), LocalContentColor.current)
            }
            DropdownMenu(menu, { menu = false }) {
                for (s in Scale.entries) DropdownMenuItem(
                    { Text(s.label) }, onClick = tapped(Haptic.SELECT) { menu = false; onScale(s) },
                    trailingIcon = if (s == scale) { { MaterialIcon(R.drawable.ic_check, "Chosen") } } else null,
                )
            }
        }
    }
    val first = stats.lasting.minOf { it.spans.first().start }
    val days = ((now - first) / DAY_MS).toFloat()
    val whole = scale.perDay * days + 24.dp
    val high = min(maxOf(whole, 240.dp), TALLEST)
    fun y(ms: Long): Dp = scale.perDay * ((now - ms) / DAY_MS).toFloat()
    val line = MaterialTheme.colorScheme.outlineVariant
    TiledCard(Modifier.padding(horizontal = 12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(end = 8.dp)) {
            // Four fit beside each other; more of them scroll sideways.
            val wide = maxOf((maxWidth - AXIS) / maxOf(stats.lasting.size, 2).coerceAtMost(4), 76.dp)
            Canvas(Modifier.fillMaxWidth().height(HEAD + high)) { drawLine(line, Offset(0f, HEAD.toPx()), Offset(size.width, HEAD.toPx())) }
            val nowDay = at(now).toLocalDate()
            var d = 0
            Small("Now", Modifier.padding(start = 10.dp, top = HEAD + 4.dp))
            while (true) {
                // Each date stands at the start of its day.
                val date = nowDay.minusDays(d.toLong())
                val top = y(date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
                if (top > high - 20.dp) break
                if (top > 20.dp) {
                    HorizontalDivider(Modifier.offset(y = HEAD + top), color = line)
                    Small(shortDate(date), Modifier.offset(x = 10.dp, y = HEAD + top + 2.dp).width(AXIS - 10.dp))
                }
                d += scale.every
            }
            Row(Modifier.padding(start = AXIS).horizontalScroll(rememberScrollState())) {
                for (l in stats.lasting) Box(Modifier.width(wide).height(HEAD + high)) {
                    val colour = colourOf(l.unit)
                    Row(Modifier.height(HEAD).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Dot(colour)
                        Text(stats.nameOf(l), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    for (s in l.spans) {
                        val drawn = s.drawnTo(now)
                        val end = s.end ?: now
                        if (y(drawn) < high) Block(s, now, colour, y(drawn), y(s.start) - y(drawn), high, s.use.id == picked) { onPick(s) }
                        if (drawn < end && y(end) < high) Nothing(y(end), y(drawn) - y(end), high)
                    }
                }
            }
        }
    }
    Small(if (whole > TALLEST) "Further back is under a longer span." else "Start of your history", Modifier.align().padding(top = 12.dp))
}

private fun Modifier.align() = fillMaxWidth().padding(horizontal = 24.dp)

@Composable
private fun Block(s: Span, now: Long, colour: Color, top: Dp, tall: Dp, room: Dp, picked: Boolean, onClick: () -> Unit) {
    val using = s.end == null && !s.unsure
    val h = (minOf(tall, room - top) - 2.dp).coerceAtLeast(2.dp)
    val shape = RoundedCornerShape(minOf(7.dp, h / 2))
    val label = if (using) "Day ${((now - s.start) / DAY_MS).toInt() + 1}" else if (s.use.amount != 1.0) "${Amounts.show(s.use.amount)} used" else s.days?.let { "${one(it)} d" }
    Column(
        Modifier.offset(y = HEAD + top + 1.dp).padding(end = 4.dp).fillMaxWidth().height(h).clip(shape).background(colour)
            .then(if (picked) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, shape) else Modifier)
            .clickable(onClick = tapped(onClick = onClick))
            .semantics { contentDescription = "${s.pack.name}, ${label ?: "used"}, started ${showDate(at(s.start).toLocalDate())}" }
            .padding(horizontal = 7.dp),
    ) {
        if (label != null && h >= 20.dp) Text(label, Modifier.padding(top = if (h < 26.dp) 0.dp else 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
        if (using && h >= 44.dp) Text("in use", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
    }
}

/** A stretch in which one or more most likely weren't noted. */
@Composable
private fun Nothing(top: Dp, tall: Dp, room: Dp) {
    val h = minOf(tall, room - top) - 2.dp
    if (h < 2.dp) return
    val stripe = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.offset(y = HEAD + top + 1.dp).padding(end = 4.dp).fillMaxWidth().height(h).clip(RoundedCornerShape(minOf(7.dp, h / 2)))) {
        Canvas(Modifier.matchParentSize()) {
            val step = 10.dp.toPx()
            var x = -size.height
            while (x < size.width) { drawLine(stripe, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = step / 2); x += step }
        }
        if (h >= 40.dp) Small("Nothing noted", Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SpanSheet(s: Span, now: Long, onDismiss: () -> Unit, onCorrect: (Long) -> Unit) {
    val today = rememberToday()
    var correcting by rememberSaveable { mutableStateOf(false) }
    AppSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            Row(Modifier.padding(horizontal = 24.dp).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                MedImage(Meds.picture(s.pack), Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)), targetPx = 200)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(s.pack.name, style = MaterialTheme.typography.titleMedium)
                    Text("${Amounts.show(s.use.amount, s.pack.unit)} used", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SettingsGroup(null) {
                val from = moment(s.start, today)
                tile {
                    when {
                        s.days != null -> SettingRow(R.drawable.ic_schedule, "${one(s.days)} days", "$from to ${moment(s.end!!, today)}")
                        s.end == null && !s.unsure -> SettingRow(R.drawable.ic_schedule, "In use for ${one((now - s.start) / DAY_MS)} days", "Since $from")
                        s.unsure -> SettingRow(R.drawable.ic_schedule, "Started $from", "Far longer than usual until the next, so one in between probably wasn't noted. It isn't counted in the averages.")
                        else -> SettingRow(R.drawable.ic_schedule, from, "Several at once: how long each lasted isn't known")
                    }
                }
                tile { SettingRow(R.drawable.ic_tag, if (s.pack.lot.isBlank()) "No lot noted" else "Lot ${s.pack.lot}", "From the package that expires ${showDate(s.pack.expiryDate)}${if (s.pack.gone > 0) ", discarded since" else ""}") }
                tile { SettingRow(R.drawable.ic_edit, "Correct the time", "When you started it", onClick = { correcting = true }) }
            }
        }
    }
    if (correcting) {
        val start = remember(s.use.id) { at(s.start) }
        var date by remember { mutableStateOf(start.toLocalDate()) }
        WhenDialogs(date, start.toLocalTime().withSecond(0).withNano(0), onDay = { date = it }, onTime = { onCorrect(LocalDateTime.of(date, it).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) }, past = true) { correcting = false }
    }
}

/** The latest that fit beside each other. */
private const val BARS = 40

@Composable
private fun HowLong(stats: Stats) {
    Small("From starting one to starting the next. The one in use isn't counted yet.", Modifier.align().padding(bottom = 10.dp))
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (l in stats.lasting) TiledCard {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedImage(Meds.picture(l.picture), Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), targetPx = 160)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(stats.nameOf(l), style = MaterialTheme.typography.titleMedium)
                        Small(if (l.days.isEmpty()) "Shown once you've started a second one" else if (l.days.size == 1) "One so far" else "Shortest ${one(l.days.min())}, longest ${one(l.days.max())} days")
                    }
                    l.average?.let { Average(it) }
                }
                if (l.days.isNotEmpty()) {
                    val bars = l.days.takeLast(BARS)
                    val top = l.days.max()
                    val colour = colourOf(l.unit)
                    val base = MaterialTheme.colorScheme.outlineVariant
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp).height(64.dp).semantics { contentDescription = "Each one's days, from the first to the latest: ${bars.joinToString(", ") { one(it) }}" },
                        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom,
                    ) {
                        for (b in bars) Box(Modifier.weight(1f, fill = false).widthIn(max = 34.dp).fillMaxWidth().fillMaxHeight((b / top).toFloat().coerceAtLeast(0.03f)).background(colour, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                    }
                    HorizontalDivider(color = base)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) { Small(if (l.days.size > BARS) "$BARS ago" else "First"); Small("Latest") }
                }
            }
        }
    }
}

@Composable
private fun Average(days: Double) = Column(horizontalAlignment = Alignment.End) {
    Text(one(days), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Small("days each")
}

@Composable
private fun Lots(stats: Stats) {
    Small("How long one lasted, by the lot it came from.", Modifier.align().padding(bottom = 2.dp))
    SettingsGroup(null) {
        for (l in stats.lasting) for (lot in l.lots) tile {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                MedImage(Meds.picture(lot.pack) ?: Meds.picture(l.picture), Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), targetPx = 160)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(if (lot.lot.isEmpty()) "No lot noted" else "Lot ${lot.lot}", style = MaterialTheme.typography.bodyLarge)
                    Small("${stats.nameOf(l)} · ${Amounts.show(lot.used)} used")
                }
                val avg = lot.average
                if (avg != null) Average(avg) else Small("Not known yet")
            }
        }
    }
}
