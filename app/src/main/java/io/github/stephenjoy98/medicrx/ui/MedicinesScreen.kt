package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.AppSheet
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.common.ui.EmptyState
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.ui.SearchField
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.rememberResumeTick
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.theme.LocalExpressive
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.theme.fastSpatialSpring
import io.github.stephenjoy98.common.theme.spatialSpring
import io.github.stephenjoy98.common.ui.LocalDockInset
import io.github.stephenjoy98.common.ui.SwipeSnackbarHost
import io.github.stephenjoy98.common.winter.snowCap
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Group
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.store.Order
import io.github.stephenjoy98.medicrx.store.SortBy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** What a package needs attention for: its icon, and its colours in the dark and the light theme. Always shown with words. */
enum class Mark(@DrawableRes val icon: Int, val label: String, private val dark: Long, private val darkBack: Long, private val light: Long, private val lightBack: Long) {
    EXPIRED(R.drawable.ic_error, "Expired", 0xFFFF8A80, 0xFF4A2320, 0xFFB3261E, 0xFFFBE3E1),
    SOON(R.drawable.ic_event_busy, "Soon", 0xFFFFC46B, 0xFF43331A, 0xFF8A5300, 0xFFFCEBCF),
    LOW(R.drawable.ic_inventory_2, "Low", 0xFF8AB8FF, 0xFF20344F, 0xFF1F5FBF, 0xFFE0EBFB);

    val color @Composable get() = Color(if (isDark()) dark else light)
    val back @Composable get() = Color(if (isDark()) darkBack else lightBack)

    companion object {
        @Composable
        private fun isDark() = MaterialTheme.colorScheme.background.luminance() < 0.5f

        /** Every mark [p] has today; expired and soon never go together. */
        fun of(p: MedPackage, today: LocalDate, soonDays: Int): Set<Mark> = buildSet {
            if (p.isExpired(today)) add(EXPIRED) else if (p.isSoon(today, soonDays)) add(SOON)
            if (p.isLow) add(LOW)
        }

        /** Every mark [g]'s card has: from any of its packages that isn't empty, and low for all of them together. */
        fun of(g: Group, today: LocalDate, soonDays: Int): Set<Mark> =
            g.usable.ifEmpty { g.packages }.flatMap { of(it, today, soonDays) }.toSet() - LOW + (if (g.isLow) setOf(LOW) else emptySet())
    }
}

/** Some was used on another page that has closed since: the list says so and offers to undo it. */
class Used(val text: String, val change: Long)

val usedElsewhere = MutableStateFlow<Used?>(null)

/** Whether every word of [query] is somewhere in [p]'s name, ingredient, numbers or notes. */
fun matches(p: MedPackage, query: String): Boolean {
    val hay = listOf(p.name, p.otherNames, p.din, p.upc, p.codes, p.lot, p.notes, *p.ingredients.toTypedArray()).joinToString("\n").lowercase()
    return query.lowercase().split(Regex("\\s+")).all { it in hay }
}

/** Today, read again whenever the app comes back: it may have been open overnight. */
@Composable
fun rememberToday(): LocalDate {
    val tick = rememberResumeTick()
    return remember(tick) { LocalDate.now() }
}

/** The first page: a card for every product with its packages, soonest expiry first unless another order is chosen. */
@Composable
fun MedicinesScreen(open: (Page) -> Unit) {
    val packages by Meds.packages.collectAsStateWithLifecycle()
    val soonDays by Prefs.soonDays.collectAsStateWithLifecycle()
    val today = rememberToday()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<Mark?>(null) }
    val all = packages ?: return
    val groups = remember(all, today) { Group.of(all, today) }
    val marks = remember(groups, today, soonDays) { groups.associate { it.key to Mark.of(it, today, soonDays) } }
    // The last one of its kind is gone: back to All rather than an empty list.
    LaunchedEffect(marks) { if (filter != null && marks.values.none { filter in it }) filter = null }
    val order by Prefs.order.collectAsStateWithLifecycle()
    val sorted = remember(groups, order) { order.sortGroups(groups) }
    val shown = remember(sorted, query, filter, marks) { sorted.filter { g -> g.packages.any { matches(it, query.trim()) } && (filter == null || filter in marks.getValue(g.key)) } }
    val outer = if (LocalExpressive.current) 24.dp else 16.dp
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    // The one card that's held open; opening another closes it.
    var held by remember { mutableStateOf<String?>(null) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    var using by rememberSaveable { mutableStateOf<String?>(null) }
    var discarding by rememberSaveable { mutableStateOf<String?>(null) }
    // The cards that show their packages.
    var unfolded by rememberSaveable { mutableStateOf(listOf<String>()) }

    val swipeTried by Prefs.swipeTried.collectAsStateWithLifecycle()
    val swipeShown by Prefs.swipeShown.collectAsStateWithLifecycle()
    // The card that opens and shuts once by itself: one with something to use, before one to discard.
    val showing = if (swipeTried || swipeShown) null else (shown.firstOrNull { it.left > 0 && !it.first.isExpired(today) } ?: shown.firstOrNull { it.first.isExpired(today) })?.key
    // The tip goes once the swiped card is shut again: before that the list would move under the finger.
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(held) { if (held != null) opened = true else if (opened) Prefs.setSwipeTried() }

    suspend fun told(text: String, change: Long) {
        snackbar.currentSnackbarData?.dismiss()
        if (snackbar.showSnackbar(text, "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) Meds.undo(change)
    }
    LaunchedEffect(Unit) { usedElsewhere.collect { u -> if (u != null) { usedElsewhere.value = null; scope.launch { told(u.text, u.change) } } } }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp + LocalDockInset.current),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "header") {
            Column(Modifier.statusBarsPadding().padding(bottom = 6.dp)) {
                Text("Medicines", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(start = 12.dp, top = 40.dp, bottom = 18.dp))
                if (all.isNotEmpty()) {
                    SearchField(query, { query = it }, "Search name, ingredient or DIN")
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("All · ${all.size}", null, filter == null) { filter = null }
                        for (m in Mark.entries) {
                            val n = marks.values.count { m in it }
                            if (n > 0) Chip("${m.label} · $n", m, filter == m) { filter = if (filter == m) null else m }
                        }
                    }
                    AnimatedVisibility(!swipeTried, exit = shrinkVertically(spatialSpring()) + fadeOut(effectsSpring())) { SwipeTip() }
                    // Room below for the snow on the first card.
                    Row(
                        Modifier.padding(top = 6.dp, bottom = 4.dp).clip(CircleShape).clickable(onClickLabel = "Sort by", role = Role.Button, onClick = tapped { sorting = true })
                            .heightIn(min = 40.dp).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MaterialIcon(R.drawable.ic_sort, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurface)
                        Text(order.line, style = MaterialTheme.typography.labelLarge)
                        MaterialIcon(R.drawable.ic_expand_more, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (all.isEmpty()) item(key = "empty") {
            EmptyState(R.drawable.ic_medication, "No medicines yet",
                "Scan the barcode on a box to add it. MedicRx counts what's left and tells you before it expires or runs low.",
                Modifier.padding(top = 48.dp)) {
                Button(onClick = tapped { open(Page.Scan) }) {
                    MaterialIcon(R.drawable.ic_qr_code_scanner, null, Modifier.size(20.dp))
                    Text("Scan a package", Modifier.padding(start = 8.dp))
                }
                TextButton(onClick = tapped { Drafts.current.value = Draft(); open(Page.Form) }) { Text("Type it in") }
            }
        } else if (shown.isEmpty()) item(key = "none") {
            Text("No medicines match \"${query.trim()}\"", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 32.dp))
        }
        itemsIndexed(shown, key = { _, g -> g.key }) { i, g ->
            val expired = g.first.isExpired(today)
            val several = g.packages.size > 1
            val open = several && g.key in unfolded
            Box(Modifier.fillMaxWidth().animateItem()) {
                SwipeCard(
                    if (expired) "Discard" else "Use", if (expired) R.drawable.ic_delete else R.drawable.ic_medication, danger = expired,
                    // Nothing left to use, and not expired: there's nothing to swipe for.
                    enabled = expired || g.left > 0, open = held == g.key, onOpen = { held = if (it) g.key else held.takeIf { h -> h != g.key } },
                    onAct = { held = null; if (expired) discarding = g.key else using = g.key },
                    // As app-common's tileShape.
                    top = if (i == 0) outer else 4.dp, bottom = if (i == shown.lastIndex) outer else 4.dp, loose = outer,
                    snow = if (i == 0) Modifier.snowCap(outer) else Modifier, show = g.key == showing, onShown = { Prefs.setSwipeShown() },
                ) {
                    Column {
                        GroupRow(g, marks.getValue(g.key), today, open) {
                            if (held != null) held = null else if (several) unfolded = if (open) unfolded - g.key else unfolded + g.key else open(Page.Package(g.packages[0].id))
                        }
                        AnimatedVisibility(open, enter = expandVertically(spatialSpring()) + fadeIn(effectsSpring()), exit = shrinkVertically(spatialSpring()) + fadeOut(effectsSpring())) {
                            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                g.packages.forEachIndexed { n, p ->
                                    OneRow(p, n, g.packages.size, firstToExpire(p, g.packages), onClick = { if (held != null) held = null else open(Page.Package(p.id)) }) {
                                        MaterialIcon(R.drawable.ic_chevron_right, null, Modifier.size(22.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    SwipeSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalDockInset.current))
    }

    groups.firstOrNull { it.key == using && it.usable.isNotEmpty() }?.let { g ->
        UseSheet(g, g.usable, onDismiss = { using = null }) { p, amount, at ->
            using = null
            scope.launch {
                val change = Meds.use(p.id, amount, at) ?: return@launch
                Haptics.play(Haptic.CONFIRM)
                told("${Amounts.show(amount, p.unit)} of ${p.name} used", change)
            }
        }
    }
    if (sorting) SortSheet(order, { sorting = false }) { Prefs.setOrder(order.tapped(it)) }
    groups.firstOrNull { it.key == discarding }?.let { g -> DiscardDialog(g.packages) { discarding = null } }
}

/** What to sort the list by. It stays open, so that a second tap on the picked one can reverse it; the list changes behind it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(order: Order, onDismiss: () -> Unit, onTap: (SortBy) -> Unit) =
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text("Sort by", style = MaterialTheme.typography.titleLarge)
            Text("Tap the selected one again to reverse it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (by in SortBy.entries) {
                    val on = by == order.by
                    val back by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, effectsSpring(), label = "row")
                    val front = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    // The picked one is a pill, as in app-common's ConnectedButtonGroup.
                    val top by animateDpAsState(if (on) 29.dp else if (by.ordinal == 0) 20.dp else 6.dp, fastSpatialSpring(), label = "top")
                    val bottom by animateDpAsState(if (on) 29.dp else if (by == SortBy.entries.last()) 20.dp else 6.dp, fastSpatialSpring(), label = "bottom")
                    Row(
                        // A spring can dip below 0, which a corner can't be.
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(top.coerceAtLeast(0.dp), top.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp), bottom.coerceAtLeast(0.dp))).background(back)
                            .semantics { selected = on }.clickable(onClickLabel = if (on) "Reverse" else null, role = Role.Button, onClick = tapped(Haptic.SELECT) { onTap(by) })
                            .heightIn(min = 58.dp).padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MaterialIcon(by.icon, null, Modifier.size(24.dp), if (on) front else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(by.label, Modifier.weight(1f).padding(horizontal = 14.dp), style = MaterialTheme.typography.bodyLarge, color = front)
                        if (on) {
                            Text(order.way, style = MaterialTheme.typography.labelLarge, color = front, modifier = Modifier.padding(end = 12.dp))
                            MaterialIcon(if (order.reversed) R.drawable.ic_arrow_upward else R.drawable.ic_arrow_downward, null, Modifier.size(22.dp), front)
                        }
                    }
                }
            }
        }
    }

private val SortBy.icon @DrawableRes get() = when (this) {
    SortBy.EXPIRY -> R.drawable.ic_event
    SortBy.NAME -> R.drawable.ic_sort_by_alpha
    SortBy.ADDED -> R.drawable.ic_history
}

/** Says that cards can be swiped, until the first swipe or until it's closed. */
@Composable
private fun SwipeTip() = Surface(shape = RoundedCornerShape(if (LocalExpressive.current) 24.dp else 16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        MaterialIcon(R.drawable.ic_swipe, null, Modifier.size(24.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Swipe a card to use some", style = MaterialTheme.typography.bodyLarge)
            Text("To the left or the right", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TipIconButton(R.drawable.ic_close, "Close the tip", { Prefs.setSwipeTried() })
    }
}

@Composable
internal fun Chip(label: String, mark: Mark?, selected: Boolean, onClick: () -> Unit) = FilterChip(
    selected, onClick = tapped(Haptic.SELECT, onClick), label = { Text(label) }, border = null,
    leadingIcon = mark?.let { { MaterialIcon(it.icon, null, Modifier.size(18.dp), it.color) } },
    colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
)

/** "Famotidine 20 mg"; several are joined with " + ". Empty when there are none. */
fun substance(p: MedPackage) = p.ingredients.joinToString(" + ")

/** Whether [p] is the one of [all] to say "Expires first" of: not when they all go on the same day. */
internal fun firstToExpire(p: MedPackage, all: List<MedPackage>): Boolean = all.filter { it.left > 0 }.let { l -> l.firstOrNull()?.id == p.id && l.any { it.expiry != p.expiry } }

/** One package of several, in a card of its product's: the [i]th of [n], with [end] at its right. */
@Composable
internal fun OneRow(p: MedPackage, i: Int, n: Int, first: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit, end: @Composable () -> Unit) =
    Surface(shape = tileShape(i, n, 16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.clickable(onClick = tapped(onClick = onClick)).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${Amounts.show(p.left)} of ${Amounts.show(p.size, p.unit)}", style = MaterialTheme.typography.bodyMedium)
                    if (first) Pill("Expires first")
                }
                Text(listOfNotNull("${if (p.isExpired(rememberToday())) "Expired" else "Expires"} ${showDate(p.expiryDate)}", p.lot.ifEmpty { null }?.let { "Lot $it" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            end()
        }
    }

/** A small label beside some text. */
@Composable
internal fun Pill(text: String, back: Color = MaterialTheme.colorScheme.secondaryContainer, front: Color = MaterialTheme.colorScheme.onSecondaryContainer) =
    Text(text, Modifier.clip(RoundedCornerShape(8.dp)).background(back).padding(horizontal = 7.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = front, maxLines = 1)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupRow(g: Group, marks: Set<Mark>, today: LocalDate, open: Boolean, onClick: () -> Unit) {
    val p = g.face
    val n = g.packages.size
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.clickable(onClickLabel = if (n == 1) null else if (open) "Hide the packages" else "Show the packages", onClick = tapped(onClick = onClick)).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        MedImage(Meds.picture(g.picture), Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)), targetPx = 160)
        Column(Modifier.padding(start = 14.dp)) {
            Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val what = substance(p)
            if (what.isNotEmpty() || n > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(what, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (n > 1) Row(Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(start = 10.dp, end = 5.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    val turn by animateFloatAsState(if (open) 180f else 0f, fastSpatialSpring(), label = "arrow")
                    Text("$n packages", style = MaterialTheme.typography.labelMedium)
                    MaterialIcon(R.drawable.ic_expand_more, null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn }, MaterialTheme.colorScheme.onSurface)
                }
            }
            Meter(g.left / g.size, if (Mark.LOW in marks) Mark.LOW.color else quiet, Modifier.padding(top = 8.dp, bottom = 4.dp))
            // The expiry goes to a line of its own when it doesn't fit beside the count: some formats are long, and so is large print.
            FlowRow(Modifier.fillMaxWidth().heightIn(min = 26.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)) { append(Amounts.show(g.left)) }
                        append(" of ${Amounts.show(g.size, g.unit)}")
                    },
                    style = MaterialTheme.typography.bodySmall, color = quiet, modifier = Modifier.padding(end = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val days = g.first.daysLeft(today)
                    val date = (if (n > 1) "from " else "") + showDate(g.first.expiryDate)
                    when {
                        Mark.EXPIRED in marks -> Tag(Mark.EXPIRED, "Expired " + showDate(g.first.expiryDate))
                        Mark.SOON in marks -> Tag(Mark.SOON, if (days == 0L) "Today" else "$date · $days day${if (days == 1L) "" else "s"}")
                        else -> Text(date, style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1)
                    }
                    // Beside an expiry mark there's only room for the icon; its meaning is read out.
                    if (Mark.LOW in marks) Tag(Mark.LOW, if (marks.size > 1) null else if (g.left == 0.0) "Empty" else "Low")
                }
            }
        }
    }
}

/** How much of the package is left. */
@Composable
private fun Meter(share: Double, color: Color, modifier: Modifier) =
    Box(modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        if (share > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(share.toFloat().coerceIn(0.03f, 1f)).clip(RoundedCornerShape(3.dp)).background(color))
    }

/** A coloured mark with its icon and [text]. */
@Composable
fun Tag(mark: Mark, text: String?) = Row(
    Modifier.clip(RoundedCornerShape(9.dp)).background(mark.back).padding(start = 7.dp, end = if (text == null) 7.dp else 9.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    MaterialIcon(mark.icon, if (text == null) mark.label else null, Modifier.size(16.dp), mark.color)
    if (text != null) Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = mark.color, maxLines = 1, modifier = Modifier.padding(start = 5.dp))
}
