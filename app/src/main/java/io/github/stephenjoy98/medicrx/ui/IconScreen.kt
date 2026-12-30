package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.BackButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.theme.spatialSpring
import io.github.stephenjoy98.common.ui.fieldColor
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.store.Kind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** "Use an icon": one of 12 drawn kinds in one of 15 colours, or any colour of your own, as the draft's picture. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconScreen(onBack: () -> Unit) {
    val draft by Drafts.current.collectAsStateWithLifecycle()
    val d = draft
    if (d == null) { LaunchedEffect(Unit) { onBack() }; return }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(Kind.likely(d.unit)) }
    var colour by rememberSaveable { mutableIntStateOf(Kind.COLOURS.first { it.second == "Blue" }.first) }
    var own by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    // The colours open below the screen's edge: go down with them. The preview stays at the top.
    val spring = spatialSpring<Float>()
    LaunchedEffect(own, scroll.maxValue) { if (own) scroll.animateScrollTo(scroll.maxValue, spring) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Use an icon") }, navigationIcon = { BackButton(onBack) }, actions = {
            Button(modifier = Modifier.padding(end = 12.dp), onClick = tapped {
                scope.launch {
                    val f = withContext(Dispatchers.IO) { draftFile(context, "icon").also { kind.save(it, colour) } }
                    Drafts.edit { copy(picture = f) }
                    Haptics.play(context, Haptic.CONFIRM)
                    onBack()
                }
            }) { Text("Use it") }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 12.dp)) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    KindPicture(kind, colour, 76.dp, 18.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(d.name.ifBlank { "Your medicine" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${kind.label} · how it looks in your list", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(scroll).navigationBarsPadding().padding(bottom = 24.dp)) {
            Head("Kind")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (line in Kind.entries.chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (k in line) {
                        val on = k == kind
                        val shape = RoundedCornerShape(18.dp)
                        Surface(
                            shape = shape, color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            border = if (on) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.weight(1f).clip(shape).selectable(on, role = Role.RadioButton, onClick = tapped(Haptic.SELECT) { kind = k }),
                        ) {
                            Column(Modifier.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                KindPicture(k, colour, 58.dp, 14.dp)
                                Text(k.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Head("Colour")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (line in Kind.COLOURS.chunked(8)) Row {
                    for ((c, name) in line) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        val on = !own && c == colour
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).selectable(on, role = Role.RadioButton, onClick = tapped(Haptic.SELECT) { colour = c; own = false }).semantics { contentDescription = name }
                                .then(if (on) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(34.dp).background(Color(c), CircleShape), contentAlignment = Alignment.Center) {
                                if (on) MaterialIcon(R.drawable.ic_check, null, Modifier.size(20.dp), Color.White)
                            }
                        }
                    }
                    // The place after the last one is for any other colour.
                    if (line.size < 8) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).selectable(own, role = Role.RadioButton, onClick = tapped(Haptic.SELECT) { own = true }).semantics { contentDescription = "Your own colour" }
                                .then(if (own) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(34.dp).background(Brush.sweepGradient(RAINBOW), CircleShape), contentAlignment = Alignment.Center) {
                                MaterialIcon(if (own) R.drawable.ic_check else R.drawable.ic_add, null, Modifier.size(20.dp), Color.White)
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(own) { OwnColour(colour) { colour = it } }
            }
        }
    }
}

@Composable
private fun Head(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp))

@Composable
private fun KindPicture(kind: Kind, colour: Int, size: Dp, corner: Dp) = Canvas(Modifier.size(size).clip(RoundedCornerShape(corner))) {
    drawIntoCanvas { kind.draw(it.nativeCanvas, this.size.width, colour) }
}

private val RAINBOW = (0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }

private fun hex(colour: Int) = String.format(Locale.US, "#%06X", colour and 0xFFFFFF)

/** Any colour, by dragging or as a code; every change is passed on at once, so the icons above follow the finger. Starts at [start]. */
@Composable
private fun OwnColour(start: Int, onChange: (Int) -> Unit) {
    val first = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    // Kept apart from the colour itself: black and white have no hue to read back.
    var hue by rememberSaveable { mutableFloatStateOf(first[0]) }
    var sat by rememberSaveable { mutableFloatStateOf(first[1]) }
    var light by rememberSaveable { mutableFloatStateOf(first[2]) }
    var text by rememberSaveable { mutableStateOf(hex(start)) }
    val change by rememberUpdatedState(onChange)
    val context = LocalContext.current
    // Something to feel along the bar, and across and down the box: few enough that it stays ticks.
    val hues = rememberNotches(18)
    val across = rememberNotches(10)
    val down = rememberNotches(10)
    fun moved() { val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, light)); text = hex(c); change(c) }

    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            fun shade(p: Offset, w: Int, h: Int) { sat = (p.x / w).coerceIn(0f, 1f); light = 1f - (p.y / h).coerceIn(0f, 1f); across.at(sat); down.at(light); moved() }
            Canvas(
                Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).semantics { contentDescription = "Shade" }
                    .pointerInput(Unit) { detectTapGestures { across.reset(); down.reset(); shade(it, size.width, size.height); Haptics.play(context, Haptic.SELECT) } }
                    .pointerInput(Unit) { detectDragGestures(onDragStart = { across.reset(); down.reset() }) { c, _ -> c.consume(); shade(c.position, size.width, size.height) } },
            ) {
                drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val at = Offset(sat * size.width, (1f - light) * size.height)
                drawCircle(Color.White, 10.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.4f), 12.dp.toPx(), at, style = Stroke(1.dp.toPx()))
            }
            fun turn(x: Float, w: Int) { hue = (x / w).coerceIn(0f, 1f) * 360f; hues.at(hue / 360f); moved() }
            Canvas(
                Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(16.dp)).semantics { contentDescription = "Hue" }
                    .pointerInput(Unit) { detectTapGestures { hues.reset(); turn(it.x, size.width); Haptics.play(context, Haptic.SELECT) } }
                    .pointerInput(Unit) { detectDragGestures(onDragStart = { hues.reset() }) { c, _ -> c.consume(); turn(c.position.x, size.width) } },
            ) {
                drawRect(Brush.horizontalGradient(RAINBOW))
                val r = 12.dp.toPx()
                drawCircle(Color.White, r, Offset((hue / 360f * size.width).coerceIn(r + 4, size.width - r - 4), size.height / 2), style = Stroke(3.dp.toPx()))
            }
            val ok = text.length == 7 && text[0] == '#' && text.drop(1).all { it.digitToIntOrNull(16) != null }
            Field("Colour code", text, { typed ->
                text = "#" + typed.uppercase(Locale.US).filter { it in "0123456789ABCDEF" }.take(6)
                if (text.length == 7) {
                    val c = 0xFF000000.toInt() or text.drop(1).toInt(16)
                    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }
                    // Greys have no hue: the bar stays where it was.
                    if (hsv[1] > 0f) hue = hsv[0]
                    sat = hsv[1]; light = hsv[2]
                    change(c)
                }
            }, Modifier.fillMaxWidth(), problem = if (ok) null else "6 digits, like #1F62C4", icon = R.drawable.ic_palette, container = fieldColor(onCard = true))
        }
    }
}
