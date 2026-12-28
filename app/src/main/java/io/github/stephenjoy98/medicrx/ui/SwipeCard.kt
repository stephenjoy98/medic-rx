package io.github.stephenjoy98.medicrx.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.theme.spatialSpring
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** How far a card stays open. */
private val HOLD = 104.dp

/**
 * A card that can be swiped a little to either side, where it stops and shows one button, the same on both sides. The swipe itself does nothing:
 * the button has to be tapped. [open] is whether this card is the one that's held open.
 */
@Composable
fun SwipeCard(
    label: String, @DrawableRes icon: Int, danger: Boolean, enabled: Boolean, open: Boolean, onOpen: (Boolean) -> Unit, onAct: () -> Unit, content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hold = with(LocalDensity.current) { HOLD.toPx() }
    val x = remember { Animatable(0f) }
    val spring = spatialSpring<Float>()
    // Not read while drawing the row itself, so dragging doesn't build the row anew at every step.
    val side by remember { derivedStateOf { x.value.sign } }
    LaunchedEffect(open, enabled) { if (!open || !enabled) x.animateTo(0f, spring) }
    val back = if (danger) Color(0xFFC62828) else MaterialTheme.colorScheme.primary
    val front = if (danger) Color.White else MaterialTheme.colorScheme.onPrimary
    val card = MaterialTheme.colorScheme.surfaceContainer

    Box(
        Modifier.fillMaxWidth()
            // Swiping isn't for everyone: a screen reader offers it as an action of the card.
            .semantics { if (enabled) customActions = listOf(CustomAccessibilityAction(label) { onAct(); true }) }
            .draggable(
                rememberDraggableState { d -> scope.launch { x.snapTo((x.value + d).coerceIn(-hold * 1.2f, hold * 1.2f)) } },
                Orientation.Horizontal, enabled = enabled,
                onDragStopped = { speed ->
                    val to = x.value + speed * 0.1f
                    val stay = abs(to) > hold / 2 && to.sign == x.value.sign
                    if (stay && !open) Haptics.play(context, Haptic.SELECT)
                    onOpen(stay)
                    scope.launch { x.animateTo(if (stay) hold * to.sign else 0f, spring, speed) }
                },
            ),
    ) {
        if (side != 0f) Box(Modifier.matchParentSize().background(back)) {
            Column(
                Modifier.align(if (side > 0) Alignment.CenterStart else Alignment.CenterEnd).width(HOLD).fillMaxHeight().clickable(onClick = tapped(if (danger) Haptic.WARNING else Haptic.TAP, onAct)),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            ) {
                MaterialIcon(icon, null, Modifier.size(26.dp), front)
                Text(label, style = MaterialTheme.typography.labelLarge, color = front)
            }
        }
        Box(Modifier.graphicsLayer {
            translationX = x.value
            // Its corners round as it comes loose from the list.
            shape = RoundedCornerShape((20.dp.toPx() * (abs(x.value) / hold).coerceAtMost(1f)))
            clip = x.value != 0f
        }.background(card)) { content() }
    }
}
