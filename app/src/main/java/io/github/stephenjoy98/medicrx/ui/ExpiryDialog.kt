package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.WideAlertDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.ui.fieldColor
import io.github.stephenjoy98.medicrx.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private enum class Step { YEAR, MONTH, DAY }

/** Empty places before the 1st, in weeks that start on [first]. */
fun blanksBefore(month: YearMonth, first: DayOfWeek): Int = (month.atDay(1).dayOfWeek.value - first.value + 7) % 7

/**
 * Picks an expiry date as it's printed on a box: the year, the month, then the day. Many boxes have only a month, and are
 * good to its last day: "No day on the box" selects that, and [onPick] gets true with it. Swiping the days sideways goes to another month. Nothing is chosen
 * beforehand, so OK can't save a date nobody picked.
 */
@Composable
fun ExpiryDialog(date: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate, Boolean) -> Unit) {
    val now = remember { LocalDate.now() }
    // Whole rows of three, so the list opens with this year in a corner and past ones just above it.
    val first = remember { generateSequence(now.year - 12) { it - 3 }.first { it <= (date?.year ?: now.year) } }
    val last = remember { maxOf(now.year + 17, date?.year ?: 0) }
    var step by rememberSaveable { mutableStateOf(if (date == null) Step.YEAR else Step.DAY) }
    var year by rememberSaveable { mutableStateOf(date?.year) }
    var month by rememberSaveable { mutableStateOf(date?.monthValue) }
    var picked by rememberSaveable { mutableStateOf(date) }
    var noDay by rememberSaveable { mutableStateOf(false) }

    fun toDays(y: Int, m: Int) { year = y; month = m; step = Step.DAY }

    val shown = year?.let { y -> month?.let { m -> YearMonth.of(y, m) } }
    val day = picked?.takeIf { YearMonth.from(it) == shown }
    WideAlertDialog(
        onDismiss, "Expiry date",
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Part("Year", year?.toString(), step == Step.YEAR, RoundedCornerShape(18.dp, 6.dp, 6.dp, 18.dp), true) { step = Step.YEAR }
                    Part("Month", month?.let(::monthName), step == Step.MONTH, RoundedCornerShape(6.dp), year != null) { step = Step.MONTH }
                    Part("Day", day?.dayOfMonth?.toString(), step == Step.DAY, RoundedCornerShape(6.dp, 18.dp, 18.dp, 6.dp), shown != null) {
                        shown?.let { toDays(it.year, it.monthValue) }
                    }
                }
                AnimatedContent(step, transitionSpec = { fadeIn(effectsSpring()) togetherWith fadeOut(effectsSpring()) }, label = "step") { s ->
                    when (s) {
                        Step.YEAR -> {
                            val top = maxOf(0, ((year ?: now.year) - first) / 3 * 3)
                            LazyVerticalGrid(
                                GridCells.Fixed(3), Modifier.fillMaxWidth().height(GRID), rememberLazyGridState(top),
                                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items((first..last).toList()) { y ->
                                    Choice("$y", y == year) { val m = month; year = y; if (m == null) step = Step.MONTH else toDays(y, m) }
                                }
                            }
                        }
                        Step.MONTH -> Column(Modifier.height(GRID), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..12).chunked(3).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    row.forEach { m -> Choice(monthName(m), m == month, Modifier.weight(1f)) { year?.let { toDays(it, m) } } }
                                }
                            }
                        }
                        Step.DAY -> Column {
                            // Made anew each time the days open, on the chosen month: a pager that isn't on screen can't be scrolled
                            // (scrollToPage waits for its first layout).
                            val pager = remember { PagerState(shown?.let { (it.year - first) * 12 + it.monthValue - 1 } ?: 0) { (last - first + 1) * 12 } }
                            // The parts at the top follow the days as they're swiped.
                            LaunchedEffect(pager) {
                                snapshotFlow { pager.currentPage }.collect { page -> if (step == Step.DAY) { year = first + page / 12; month = page % 12 + 1 } }
                            }
                            HorizontalPager(pager, Modifier.fillMaxWidth()) { page ->
                                Days(YearMonth.of(first + page / 12, page % 12 + 1), picked, now) { picked = it; noDay = false }
                            }
                            FilledTonalButton(
                                onClick = tapped(Haptic.SELECT) { shown?.let { picked = it.atEndOfMonth(); noDay = true } },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(50.dp),
                            ) {
                                MaterialIcon(R.drawable.ic_event_busy, null, Modifier.size(20.dp), LocalContentColor.current)
                                Text("No day on the box", Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        },
        confirm = { if (step == Step.DAY) TextButton(enabled = day != null, onClick = tapped { day?.let { onPick(it, noDay) } }) { Text("OK") } },
        dismiss = { TextButton(onClick = tapped { onDismiss() }) { Text("Cancel") } },
    )
}

/** Four rows of [Choice]s. */
private val GRID = 210.dp

private fun monthName(m: Int): String = Month.of(m).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())

/** One part of the date at the top of the dialog; a tap goes back to choosing it. */
@Composable
private fun RowScope.Part(label: String, value: String?, on: Boolean, shape: Shape, enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = tapped(Haptic.SELECT) { onClick() }, enabled = enabled, shape = shape, color = if (on) c.primary else fieldColor(),
        contentColor = if (on) c.onPrimary else if (value != null) c.onSurface else c.onSurfaceVariant,
        modifier = Modifier.weight(1f).semantics { selected = on },
    ) {
        Column(Modifier.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value ?: "–", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** A year or a month. */
@Composable
private fun Choice(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = tapped(Haptic.SELECT) { onClick() }, shape = RoundedCornerShape(16.dp), color = if (on) c.primary else fieldColor(),
        contentColor = if (on) c.onPrimary else c.onSurface, modifier = modifier.height(48.dp).semantics { selected = on },
    ) { Box(contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.bodyLarge) } }
}

/** One month's days. Always six weeks high, so the dialog doesn't jump while it's swiped. */
@Composable
private fun Days(month: YearMonth, picked: LocalDate?, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val c = MaterialTheme.colorScheme
    val firstDay = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    val blanks = blanksBefore(month, firstDay)
    Column(Modifier.fillMaxWidth()) {
        Row {
            for (i in 0L..6L) Text(
                firstDay.plus(i).getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault()), Modifier.weight(1f).height(26.dp),
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
        for (week in 0..5) Row(Modifier.height(40.dp)) {
            for (i in 0..6) {
                val d = week * 7 + i - blanks + 1
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    if (d in 1..month.lengthOfMonth()) {
                        val date = month.atDay(d)
                        val on = date == picked
                        Surface(
                            onClick = tapped(Haptic.SELECT) { onPick(date) }, shape = CircleShape, color = if (on) c.primary else Color.Transparent,
                            contentColor = if (on) c.onPrimary else c.onSurface,
                            border = if (date == today && !on) androidx.compose.foundation.BorderStroke(1.dp, c.outline) else null,
                            modifier = Modifier.size(40.dp).semantics { selected = on; contentDescription = showDate(date) },
                        ) { Box(contentAlignment = Alignment.Center) { Text("$d", style = MaterialTheme.typography.bodyLarge) } }
                    }
                }
            }
        }
    }
}
