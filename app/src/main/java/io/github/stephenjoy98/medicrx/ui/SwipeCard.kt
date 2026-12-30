package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import android.animation.ValueAnimator
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.theme.spatialSpring
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** How far a card stays open: the room for its button. */
private val HOLD = 104.dp

/**
 * A card of a list that can be swiped a little to either side, where it stops. It gets narrower and one button stands beside it, the same on both sides.
 * The swipe itself does nothing: the button has to be tapped.
 *
 * @param open whether this card is the one that's held open
 * @param top the radius of its top corners at rest, and [bottom] of the lower ones; all four become [loose] as it leaves the list
 * @param snow app-common's `snowCap` for the first card. It lies on the card at rest and fades as the card moves: snow on a card that keeps changing its width would start anew at every step
 * @param show opens and shuts the card once by itself, to show that it can be swiped; [onShown] follows, also when a finger cut it short
 */
@Composable
fun SwipeCard(
    label: String, @DrawableRes icon: Int, danger: Boolean, enabled: Boolean, open: Boolean, onOpen: (Boolean) -> Unit, onAct: () -> Unit,
    top: Dp, bottom: Dp, loose: Dp, snow: Modifier = Modifier, show: Boolean = false, onShown: () -> Unit = {}, content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hold = with(LocalDensity.current) { HOLD.toPx() }
    val x = remember { Animatable(0f) }
    val pull = remember { Pull() }
    val spring = spatialSpring<Float>()
    // Not read while drawing the row itself, so dragging doesn't build the row anew at every step.
    val side by remember { derivedStateOf { x.value.sign } }
    LaunchedEffect(open, enabled) { if (!open || !enabled) x.animateTo(0f, spring) }
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(show) {
        if (!show) return@LaunchedEffect
        // With Android's animations off it would jump open and shut; then only the words above the list say it.
        if (ValueAnimator.areAnimatorsEnabled()) try {
            delay(900)
            x.updateBounds(-hold, 0f)
            x.animateTo(-hold, spring)
            delay(700)
            x.animateTo(0f, spring)
        } finally { shown() }
    }

    Box(
        Modifier.fillMaxWidth()
            // Swiping isn't for everyone: a screen reader offers it as an action of the card.
            .semantics { if (enabled) customActions = listOf(CustomAccessibilityAction(label) { onAct(); true }) }
            .draggable(
                rememberDraggableState { d ->
                    val first = pull.side == 0f
                    val to = pull.by(d, hold)
                    // The spring can't carry a closing card past the middle either.
                    if (first) x.updateBounds(if (pull.side < 0) -hold * Pull.MOST else 0f, if (pull.side < 0) 0f else hold * Pull.MOST)
                    scope.launch { x.snapTo(to) }
                },
                Orientation.Horizontal, enabled = enabled,
                onDragStarted = { x.stop(); pull.start(x.value, hold) },
                onDragStopped = { speed ->
                    val to = x.value + speed * 0.1f
                    val stay = abs(to) > hold / 2 && to.sign == x.value.sign
                    if (stay && !open) Haptics.play(context, Haptic.SELECT)
                    onOpen(stay)
                    scope.launch { x.animateTo(if (stay) hold * to.sign else 0f, spring, speed) }
                },
            ),
    ) {
        if (side != 0f) Beside(label, icon, danger, onAct, Modifier.matchParentSize().wrapContentWidth(if (side > 0) Alignment.Start else Alignment.End).width(HOLD), side) { abs(x.value) / hold }
        Box(
            // As wide as the button leaves it; the row in it keeps its width and moves along.
            Modifier.layout { card, room ->
                val wide = room.maxWidth
                val placed = card.measure(room.copy(minWidth = 0, maxWidth = (wide - abs(x.value).roundToInt()).coerceAtLeast(0)))
                layout(wide, placed.height) { placed.place(x.value.roundToInt().coerceAtLeast(0), 0) }
            }.graphicsLayer {
                // Its corners round as it comes loose from the list.
                val by = (abs(x.value) / hold).coerceAtMost(1f)
                val up = lerp(top, loose, by)
                val down = lerp(bottom, loose, by)
                shape = RoundedCornerShape(up, up, down, down)
                clip = true
            }.background(MaterialTheme.colorScheme.surfaceContainer)
                .layout { row, room ->
                    val whole = row.measure(room.copy(minWidth = room.maxWidth + abs(x.value).roundToInt(), maxWidth = room.maxWidth + abs(x.value).roundToInt()))
                    layout(room.maxWidth, whole.height) { whole.place(x.value.roundToInt().coerceAtMost(0), 0) }
                },
        ) { content() }
        // Modulated, as a layer of its own would cut off what lies above the card.
        Box(Modifier.matchParentSize().graphicsLayer { alpha = (1 - 3 * abs(x.value) / hold).coerceAtLeast(0f); compositingStrategy = CompositingStrategy.ModulateAlpha }.then(snow))
    }
}

/** The button beside the card, in the middle of the room there is, growing with [share], how much of its room it has. */
@Composable
private fun Beside(label: String, @DrawableRes icon: Int, danger: Boolean, onAct: () -> Unit, modifier: Modifier, side: Float, share: () -> Float) {
    val back = if (danger) Color(0xFFC62828) else MaterialTheme.colorScheme.primary
    val front = if (danger) Color.White else MaterialTheme.colorScheme.onPrimary
    val touch = remember { MutableInteractionSource() }
    Column(
        // The words can be tapped too, but only the button shows it.
        modifier.fillMaxHeight().clickable(touch, null, onClick = tapped(if (danger) Haptic.WARNING else Haptic.TAP, onAct)).graphicsLayer {
            val by = share().coerceIn(0f, 1f)
            translationX = -side * size.width * (1 - by) / 2
            scaleX = by
            scaleY = by
            alpha = by
        },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(72.dp, 46.dp).clip(RoundedCornerShape(23.dp)).background(back).indication(touch, ripple(color = front)), contentAlignment = Alignment.Center) {
            MaterialIcon(icon, null, Modifier.size(25.dp), front)
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * How far a card moves with the finger: a little less than the finger, and much less once its button is in view. One drag only ever opens one side; pulled back past
 * the middle the card stays shut, and the other side needs a drag of its own.
 */
class Pull {
    private var finger = 0f

    /** The side of this drag: 1 right, -1 left, 0 while it hasn't moved. */
    var side = 0f
        private set

    /** A finger goes down on a card that is [at] now; [hold] is how far it stays open. */
    fun start(at: Float, hold: Float) {
        side = at.sign
        val far = abs(at)
        finger = side * if (far <= hold) far / EASY else hold / EASY + (far - hold) / HARD
    }

    /** The finger moves [d] on; gives where the card is then. */
    fun by(d: Float, hold: Float): Float {
        finger += d
        if (side == 0f) side = finger.sign
        // Past the middle nothing is kept: turning round there opens this drag's side at once.
        if (finger.sign != side) finger = 0f
        val far = abs(finger)
        val easy = hold / EASY
        return side * (if (far <= easy) far * EASY else hold + (far - easy) * HARD).coerceAtMost(hold * MOST)
    }

    companion object {
        /** The card's share of the finger's way until the button is in view, and [HARD] after it. */
        const val EASY = 0.8f
        const val HARD = 0.2f

        /** The furthest it goes, in parts of how far it stays open. */
        const val MOST = 1.15f
    }
}
