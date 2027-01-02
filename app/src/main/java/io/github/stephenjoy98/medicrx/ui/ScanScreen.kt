package io.github.stephenjoy98.medicrx.ui

import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.rememberCoroutineScope
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.store.Group
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.common.ui.AppSheet
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.common.ui.WideAlertDialog
import io.github.stephenjoy98.common.ui.EmptyState
import io.github.stephenjoy98.common.ui.fieldColors
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.activity.compose.BackHandler
import kotlin.math.roundToInt
import kotlin.math.abs
import io.github.stephenjoy98.medicrx.scan.Stamp
import io.github.stephenjoy98.medicrx.scan.Grey
import com.google.mlkit.vision.text.Text as Words
import com.google.android.gms.tasks.Tasks
import android.util.Log
import android.graphics.Matrix
import android.graphics.Bitmap
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.stephenjoy98.common.ui.fieldColor
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.openAppSettings
import io.github.stephenjoy98.common.settings.rememberResumeTick
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.scan.Code
import io.github.stephenjoy98.medicrx.scan.Codes
import io.github.stephenjoy98.medicrx.scan.Layout
import io.github.stephenjoy98.medicrx.scan.Look
import io.github.stephenjoy98.medicrx.scan.Print
import io.github.stephenjoy98.medicrx.scan.ScanSession
import io.github.stephenjoy98.medicrx.scan.Shades
import io.github.stephenjoy98.medicrx.scan.StampNet
import io.github.stephenjoy98.medicrx.scan.StampRows
import io.github.stephenjoy98.medicrx.cloud.SharedList
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Spacing
import io.github.stephenjoy98.medicrx.scan.ScanState
import io.github.stephenjoy98.medicrx.scan.ScanStep
import io.github.stephenjoy98.medicrx.scan.Symbology
import java.time.LocalDate
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.theme.fastSpatialSpring
import io.github.stephenjoy98.medicrx.scan.InView
import io.github.stephenjoy98.medicrx.scan.Problem
import io.github.stephenjoy98.medicrx.scan.Sight
import io.github.stephenjoy98.medicrx.scan.Sighting
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** ML Kit's two readers, on the phone. Made for one visit to the scanner and closed after it. */
class Readers(private val withStamps: Boolean = true) {
    private val barcodes = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(KINDS.keys.first(), *KINDS.keys.drop(1).toIntArray()).build())
    private val words = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private var turns = 0

    /** How many pictures codes were looked for in. */
    private var looks = 0

    /** Preparing a stamp takes about a tenth of a second, too long for the screen to wait. */
    private val worker = Executors.newSingleThreadExecutor()

    /** Reads stamps with the app's own small network, one picture at a time and beside the rest, as that takes longer. */
    private val stamper = Executors.newSingleThreadExecutor()
    private var stamps: StampRows? = null

    /** A stamp is being read; pictures that come meanwhile are only read by the text reader. */
    @Volatile var stamping = false
        private set

    /** How long the last stamp took, in ms, for the smoke test. */
    @Volatile var stampTime = 0L
        private set

    /**
     * Reads [image] for the step the scan is at; [done] always comes, after which the image may go. [upright] gives the same
     * picture as a bitmap, only asked for when a stamp needs preparing. [onWords] and [place] are for the smoke test, which shows its pictures
     * on a taller one.
     */
    fun read(context: Context, image: InputImage, upright: () -> Bitmap, onWords: (String) -> Unit = {}, place: (InView) -> InView = { it }, done: () -> Unit) {
        val main = ContextCompat.getMainExecutor(context)
        if (ScanSession.state.value.step != ScanStep.DATE) {
            barcodes.process(image).addOnCompleteListener { t ->
                val seen = if (t.isSuccessful) codes(t.result) else emptyList()
                if (!wantsInverse(seen)) { ScanSession.onBarcodes(context, seen); done(); return@addOnCompleteListener }
                // Closed meanwhile, the worker takes nothing more.
                runCatching { worker.execute {
                    val more = runCatching { codes(Tasks.await(barcodes.process(InputImage.fromBitmap(inverse(upright()), 0)))) }.getOrDefault(emptyList())
                    main.execute { ScanSession.onBarcodes(context, (seen + more).distinct()); done() }
                } }.onFailure { done() }
            }
            return
        }
        ScanSession.hasStamps = withStamps
        val round = ScanSession.round
        worker.execute {
            // Closed in the middle of it, the reader throws.
            val text = runCatching { read(image, upright) { grey, all -> stamp(context, main, round, grey, all) } }.onFailure { Log.d("Readers", "Not read: $it") }.getOrNull()
            // A box can have several codes, and the date and lot may be in any of them.
            val more = runCatching {
                val seen = codes(Tasks.await(barcodes.process(image)))
                if (wantsInverse(seen)) (seen + codes(Tasks.await(barcodes.process(InputImage.fromBitmap(inverse(upright()), 0))))).distinct() else seen
            }.getOrDefault(emptyList())
            main.execute { ScanSession.onBarcodes(context, more); if (text != null) { onWords(text.first.joinToString(" || ")); ScanSession.onText(context, text.first); ScanSession.onView(context, place(text.second)) }; done() }
        }
    }

    /** Reads the stamps on [grey] in the background, unless one is still being read. */
    private fun stamp(context: Context, main: Executor, round: Int, grey: () -> Grey, all: List<StampRows.Word>) {
        if (stamping || !withStamps) return
        stamping = true
        val g = grey()
        stamper.execute {
            val start = System.nanoTime()
            val found = runCatching {
                val rows = stamps ?: StampRows(StampNet(context.assets.open("stamps.bin").use { it.readBytes() })).also { stamps = it }
                val s = ScanSession.state.value
                StampRows.found(rows.read(Shades(g.w, g.h, FloatArray(g.v.size) { g.v[it] / 255f }), all), all, setOfNotNull(s.din, s.gtin) + s.notLot)
            }.onFailure { Log.w("Readers", "No stamp read: $it") }.getOrDefault(StampRows.Found())
            stampTime = (System.nanoTime() - start) / 1_000_000
            // Only the time, never what was read: "adb logcat -s Readers" shows how fast a phone is.
            Log.i("Readers", "Stamp read in $stampTime ms")
            main.execute { ScanSession.onStamp(context, round, found); stamping = false }
        }
    }

    /** Whether to look for light codes on a dark box too: every other picture, while there's something a code could still say. */
    private fun wantsInverse(seen: List<Pair<Symbology, String>>): Boolean {
        val s = ScanSession.state.value
        return looks++ % 2 == 0 && (s.gtin == null || s.expiry == null || s.lot == null) && seen.none { (kind, raw) -> (Codes.read(kind, raw) as? Code.Product)?.expiry != null }
    }

    /**
     * [b] with light and dark swapped. Some boxes have their code in white on a colour, which the reader takes for no code. Of red, green and
     * blue only the darkest counts, so that any colour becomes as light as paper and white becomes black.
     */
    private fun inverse(b: Bitmap): Bitmap {
        val p = IntArray(b.width * b.height)
        b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        for (i in p.indices) { val v = 255 - minOf(p[i] shr 16 and 255, p[i] shr 8 and 255, p[i] and 255); p[i] = (255 shl 24) or v * 0x10101 }
        return Bitmap.createBitmap(p, b.width, b.height, Bitmap.Config.ARGB_8888)
    }

    private fun codes(found: List<com.google.mlkit.vision.barcode.common.Barcode>) = found.mapNotNull { b -> KINDS[b.format]?.let { kind -> b.rawValue?.let { kind to it } } }

    /**
     * The words in [image] as text for [ScanSession.onText], with where they are; and once more in another way, which changes from picture to picture: the
     * stamp beside "LOT" and "EXP" drawn anew, or the red of the picture. The reader takes one letter for another now and then, but
     * seldom the same in each.
     */
    private fun read(image: InputImage, upright: () -> Bitmap, stamp: (() -> Grey, List<StampRows.Word>) -> Unit): Pair<List<String>, InView> {
        val prints = mutableListOf<Print>()
        val texts = texts(image, upright, prints, stamp)
        val s = ScanSession.state.value
        val turned = image.rotationDegrees % 180 != 0
        val w = if (turned) image.height else image.width; val h = if (turned) image.width else image.height
        val open = s.missing.filter { it.step == s.at }
        val seen = Layout.seen(prints).filterKeys { it.step == s.at || it !in s.missing }.mapValues { (look, p) ->
            Sighting(p.left / w.toFloat(), p.top / h.toFloat(), p.right / w.toFloat(), p.bottom / h.toFloat(), if (look in open) problem(upright(), p) else null)
        }
        return texts to InView(w / h.toFloat(), seen)
    }

    /** What's wrong with the picture at [p], and as far to the right of it as a value would be. */
    private fun problem(b: Bitmap, p: Print): Problem? {
        val left = (p.left - p.height / 2).coerceIn(0, b.width - 1); val top = (p.top - p.height / 2).coerceIn(0, b.height - 1)
        val right = max(p.right + p.height / 2, p.left + 8 * p.height).coerceIn(left + 1, b.width); val bottom = (p.bottom + p.height / 2).coerceIn(top + 1, b.height)
        return Sight.problem(grey(Bitmap.createBitmap(b, left, top, right - left, bottom - top)), p.height)
    }

    /** [seen] gets the lines with their places, and [stamp] the picture with them when the lot or the date is still to be found. */
    private fun texts(image: InputImage, upright: () -> Bitmap, seen: MutableList<Print>, stamp: (() -> Grey, List<StampRows.Word>) -> Unit): List<String> {
        fun lines(i: InputImage) = Tasks.await(words.process(i)).textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
        // Lines with their places: a stamped date is often a line of its own, away from its "EXP".
        fun print(text: String, b: android.graphics.Rect, scale: Float) = Print(text, (b.left * scale).roundToInt(), (b.top * scale).roundToInt(), (b.right * scale).roundToInt(), (b.bottom * scale).roundToInt())
        fun Words.Line.print(scale: Float) = print(text, boundingBox!!, scale)
        /** "LOT: 497090" as two, so there's something to look beside. */
        fun Words.Line.parts(scale: Float): List<Print> {
            val n = Layout.heading(elements.map { it.text })
            if (n == 0 || elements.any { it.boundingBox == null }) return listOf(print(scale))
            return listOf(elements.take(n), elements.drop(n)).map { l -> print(l.joinToString(" ") { it.text }, android.graphics.Rect(l.first().boundingBox!!).apply { l.forEach { union(it.boundingBox!!) } }, scale) }
        }
        var found = lines(image); var scale = 1f
        seen += found.map { it.print(1f) }
        val s = ScanSession.state.value
        val whole by lazy(upright)
        // One more way of reading for each picture, in turn: all of them on every picture would make the camera lag.
        val turn = turns++
        /** The words as they are; every other time, while the count isn't known, also by the picture's red alone: pink on purple is as dark as the purple. */
        fun plain(red: Boolean = s.size == null && turn % 2 == 0) = listOfNotNull(Layout.text(found.map { it.print(scale) }), if (red) Layout.text(lines(InputImage.fromBitmap(red(whole), 0)).map { it.print(1f) }) else null)
        if ((s.expiry != null || s.expiryAsk != null) && (s.lot != null || s.lotAsk != null)) return plain()
        // Dots and shade can hide even the words. In a smaller picture they're often found.
        if (found.size < 3 && Layout.words(found.flatMap { it.parts(1f) }).isEmpty()) {
            val again = lines(InputImage.fromBitmap(Bitmap.createScaledBitmap(whole, whole.width * 3 / 4, whole.height * 3 / 4, true), 0))
            if (Layout.words(again.flatMap { it.parts(4 / 3f) }).isNotEmpty()) { found = again; scale = 4 / 3f; seen.clear(); seen += found.map { it.print(scale) } }
        }
        val grey by lazy { grey(whole) }
        stamp({ grey }, found.flatMap { l -> l.parts(scale).map { StampRows.Word(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat(), l.angle, it.text) } })
        val prints = found.flatMap { it.parts(scale) }
        val headings = Layout.words(prints)
        if (headings.isEmpty()) return plain()
        val lean = found.filter { l -> l.parts(scale).any { p -> headings.any { it.left == p.left && it.top == p.top } } }.map { it.angle }.average().toFloat()
        if (abs(lean) >= 30) return plain()
        fun picture(g: Grey) = InputImage.fromBitmap(Bitmap.createBitmap(IntArray(g.v.size) { g.v[it].let { v -> android.graphics.Color.rgb(v, v, v) } }, g.w, g.h, Bitmap.Config.ARGB_8888), 0)
        /** The box with what was [read] in place of what was made of the same letters before, often only some of them. */
        fun with(read: List<Print>) = prints.partition { p -> headings.any { it.left == p.left && it.top == p.top } }.let { (words, rest) -> Layout.text(words + Layout.without(rest, read) + read) }
        if (turn % 3 == 0) {
            // Letters pressed into the box, without ink.
            val r = Stamp.raised(grey, headings, lean) ?: return plain()
            return plain(false) + with(lines(picture(r.picture)).map { l -> l.boundingBox!!.let { b -> r.place(l.text, b.left, b.top, b.right, b.bottom) } })
        }
        val stamp = Stamp.ready(grey, headings, lean, PENS[turn % 3 - 1]) ?: return plain()
        return plain(false) + with(lines(picture(stamp.picture)).groupBy { stamp.place(it.boundingBox!!.centerY()) }
            .mapNotNull { (place, l) -> place?.copy(text = l.sortedBy { it.boundingBox!!.left }.joinToString(" ") { it.text }) })
    }

    /** Only the red of [b], as a grey picture. */
    private fun red(b: Bitmap): Bitmap = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { out ->
        val only = android.graphics.ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
        android.graphics.Canvas(out).drawBitmap(b, 0f, 0f, android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(only) })
    }

    private fun grey(b: Bitmap): Grey {
        val p = IntArray(b.width * b.height)
        b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        for (i in p.indices) p[i] = ((p[i] shr 16 and 255) * 3 + (p[i] shr 8 and 255) * 6 + (p[i] and 255)) / 10
        return Grey(b.width, b.height, p)
    }

    fun close() { barcodes.close(); words.close(); worker.shutdown(); stamper.shutdown() }

    private companion object {
        /** How a stamp is drawn to be read. */
        val PENS = listOf(Stamp.Pen.LINE, Stamp.Pen.WIDE)
        val KINDS = mapOf(
            Barcode.FORMAT_UPC_A to Symbology.UPC_A, Barcode.FORMAT_UPC_E to Symbology.UPC_E, Barcode.FORMAT_EAN_13 to Symbology.EAN_13,
            Barcode.FORMAT_EAN_8 to Symbology.EAN_8, Barcode.FORMAT_CODE_128 to Symbology.CODE_128, Barcode.FORMAT_DATA_MATRIX to Symbology.DATA_MATRIX,
            // Only used on the page for all the codes on a box (ScanSession says which when).
            Barcode.FORMAT_QR_CODE to Symbology.QR, Barcode.FORMAT_ITF to Symbology.ITF,
        )
    }
}

/** The camera, with what it found in a card below it. [onForm] goes on to the page where it's checked; [onOne] gets the number when only that was asked for; [onUsed] is after some was used. */
@Composable
fun ScanScreen(onClose: () -> Unit, onForm: () -> Unit, onOne: (String) -> Unit = {}, onUsed: () -> Unit = {}) {
    val context = LocalContext.current
    val state by ScanSession.state.collectAsStateWithLifecycle()
    val resumes = rememberResumeTick()
    var answered by remember { mutableIntStateOf(0) }
    val allowed = remember(resumes, answered) { ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED }
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> answered++; refused = !ok }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }
    var typeDin by rememberSaveable { mutableStateOf(false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var light by remember { mutableStateOf(false) }
    // The lot as it's being corrected, or null.
    var lotText by rememberSaveable { mutableStateOf<String?>(null) }

    // What's read is shown with its green box for a moment before the next thing is asked for.
    var at by remember { mutableStateOf(state.at) }
    LaunchedEffect(state.at, state.step) { if (state.step == ScanStep.DATE && at != null && state.at != at && at !in state.skipped) delay(GOT_IT); at = state.at }

    val one = if (state.step == ScanStep.ONE) state.gtin else null
    LaunchedEffect(one) { if (one != null) onOne(one) }

    // Of several boxes, this one is done: on to the next. Without a date it's up to the person.
    val done = at == null && state.at == null && state.step == ScanStep.DATE && state.several && !state.allRead && !state.aside && state.again == null && state.expiry != null
    LaunchedEffect(done) { if (done) ScanSession.nextBox(context) }

    val packages by Meds.packages.collectAsStateWithLifecycle()
    val today = rememberToday()
    val groups = remember(packages, today) { Group.of(packages.orEmpty(), today) }
    // What was picked from the list instead of scanned, by its package.
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val using = if (!state.using) null else groups.firstOrNull { g -> g.packages.any { it.id == chosen } } ?: state.gtin?.let { inList(groups, it) }

    /** Everything that's known goes on to the form. */
    fun check() { Drafts.current.value = ScanSession.draft(); onForm() }
    fun typeAll() { Drafts.current.value = if (state.gtin != null || state.din != null) ScanSession.draft() else Draft(); onForm() }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (allowed) CameraView { camera = it }
            else Surface(Modifier.fillMaxSize()) {
                EmptyState(R.drawable.ic_photo_camera, "The camera is off for MedicRx", "It reads barcodes and dates on your phone. Pictures aren't kept or sent.", Modifier.statusBarsPadding()) {
                    // After two refusals Android doesn't show its question any more; its settings always work.
                    Button(onClick = tapped { if (refused) openAppSettings(context) else ask.launch(Manifest.permission.CAMERA) }) { Text("Allow the camera") }
                }
            }
            if (allowed) Finder(state, at, quiet = lotText != null || chosen != null, found = using != null)
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides if (allowed) Color.White else MaterialTheme.colorScheme.onSurface) {
                    TipIconButton(R.drawable.ic_close, "Close", onClose)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (allowed) Text(if (state.using) "Use some" else if (state.several && state.step == ScanStep.DATE) "${state.boxes} boxes" else when (state.step) {
                            ScanStep.BARCODE -> "Barcode"; ScanStep.CODES -> "All the codes"; ScanStep.ONE -> "The new barcode"; ScanStep.DATE -> "The rest of the box"
                        }, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                    if (allowed && camera?.cameraInfo?.hasFlashUnit() == true) TipIconButton(
                        R.drawable.ic_flashlight_on, if (light) "Light off" else "Light on", { light = !light; camera?.cameraControl?.enableTorch(light) },
                        kind = if (light) Haptic.OFF else Haptic.ON,
                    ) else Spacer(Modifier.size(48.dp))
                }
            }
        }
        Surface(shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp)) {
                when {
                    state.step == ScanStep.ONE -> {
                        Title(if (state.privateLabel) "That isn't a product's barcode" else "Looking for a barcode")
                        Quiet(if (state.privateLabel) "It wasn't kept. Look for the one shops scan." else "The one on the new box, that shops scan.")
                        if (state.privateLabel) Button(onClick = tapped { ScanSession.rescan() }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text("Scan again") }
                        FilledTonalButton(onClick = tapped(onClick = onClose), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Type it instead") }
                    }
                    state.using && using != null && using.usable.isNotEmpty() -> UseCard(
                        using, using.usable, using.usable.firstOrNull { state.gtin != null && it.expiryDate == state.expiry && it.lot == state.lot }?.id, onCancel = onClose,
                        onSave = { p, amount, at ->
                            scope.launch {
                                val change = Meds.use(p.id, amount, at) ?: return@launch onUsed()
                                usedElsewhere.value = Used("${Amounts.show(amount, p.unit)} of ${p.name} used", change)
                                onUsed()
                            }
                        },
                    ) { InListHeader(using) }
                    state.using -> ToUseCard(state, using, onPick = { picking = true }, onAdd = { ScanSession.addInstead(context) })
                    state.privateLabel -> PrivateCard(onDin = { ScanSession.onDin(it); ScanSession.toDate() }, onRead = ScanSession::toDate, onType = { typeAll() })
                    state.step == ScanStep.CODES -> CodesCard(state, onType = { typeAll() })
                    state.step == ScanStep.DATE && state.expiryAsk != null && at != 1 -> ExpiryCard(state)
                    state.step == ScanStep.DATE && state.lotAsk != null && at != 1 -> LotCard(state, lotText) { lotText = it }
                    state.step == ScanStep.DATE && state.apartAsk != null && at != 1 -> ApartCard(state)
                    state.step == ScanStep.DATE && state.again != null -> AgainCard(state)
                    state.step == ScanStep.DATE && state.read.isNotEmpty() -> BoxesCard(state, onPick = { pickDate = true }, onCheck = { check() })
                    state.step == ScanStep.DATE -> BoxCard(state, at, onNext = { at = state.at }, onDin = { typeDin = true }, onPick = { pickDate = true }, onCheck = { check() })
                    else -> BarcodeCard(state, onNext = { if (state.expiry == null || state.gtin != null && Look.SIZE in state.missing) ScanSession.toDate() else if (state.several) ScanSession.nextBox(context) else check() }, onType = { typeAll() }, onDin = { typeDin = true })
                }
                // Only until there's a barcode: after that it would throw away what was read.
                if (state.step == ScanStep.BARCODE && state.gtin == null && chosen == null && (state.using || !state.privateLabel))
                    ConnectedButtonGroup(listOf("Add", "Use"), if (state.using) 1 else 0, { ScanSession.mode(it == 1) }, Modifier.fillMaxWidth().padding(top = 14.dp), height = 56.dp, icons = listOf(R.drawable.ic_add, R.drawable.ic_remove))
            }
        }
    }
    if (picking) PickSheet(groups.filter { it.usable.isNotEmpty() }, onDismiss = { picking = false }) { g ->
        picking = false
        chosen = g.packages.first().id
        // Found by this barcode from now on.
        state.gtin?.let { n -> scope.launch { Meds.addCode(g.packages, n) } }
    }
    if (typeDin) DinDialog(onDismiss = { typeDin = false }) { typeDin = false; ScanSession.onDin(it); ScanSession.toDate() }
    if (pickDate) ExpiryDialog(state.expiry, { pickDate = false }) { d, noDay ->
        pickDate = false
        ScanSession.onPicked(d, noDay)
    }
}

/** The camera's picture, each frame read as soon as the one before is done. */
@Composable
private fun CameraView(onCamera: (Camera?) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            // A TextureView: a SurfaceView would show through the card while the page moves.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner) {
        val readers = Readers()
        val executor = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        var gone = false
        var provider: ProcessCameraProvider? = null
        // The same shape as the pictures that are read, or the boxes would be drawn beside the words.
        val wide = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY).build()
        val preview = Preview.Builder().setResolutionSelector(wide).build().apply { surfaceProvider = view.surfaceProvider }
        // Small print needs more than the usual 640 x 480.
        val size = ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()
        val analysis = ImageAnalysis.Builder().setResolutionSelector(size).build()
        analysis.setAnalyzer(executor) { frame -> if (shownInstead.value != null) frame.close() else read(context, readers, frame) }
        ProcessCameraProvider.getInstance(context).also { future ->
            future.addListener({
                if (gone) return@addListener
                runCatching {
                    provider = future.get()
                    onCamera(provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis))
                }.onFailure { android.util.Log.w("Scan", "No camera", it); onCamera(null) }
            }, main)
        }
        onDispose {
            gone = true
            onCamera(null)
            provider?.unbind(preview, analysis)
            analysis.clearAnalyzer()
            executor.shutdown()
            readers.close()
        }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
    val instead by shownInstead.collectAsStateWithLifecycle()
    instead?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    DisposableEffect(Unit) { onDispose { shownInstead.value = null; ScanSession.onAway() } }
}

/** A picture in place of the camera's, for the smoke test (the debug build's DebugScan): an emulator has nothing to point a camera at. */
internal val shownInstead = MutableStateFlow<Bitmap?>(null)

/** How long something stays green before the next thing is asked for, in ms. */
private const val GOT_IT = 1300L

private val GREEN = Color(0xFF34C759)
private val YELLOW = Color(0xFFFFC233)
private val RED = Color(0xFFFF5A4F)

/** Boxes on the words for step [at] in the camera's picture: green when they're being read, yellow when something is in the way, red when it's no use. */
@Composable
private fun Boxes(s: ScanState, at: Int) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val view = s.view ?: return@BoxWithConstraints
    val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
    // The picture fills the room and is cut off on two sides, as PreviewView does it.
    val high = max(h, w / view.shape); val wide = high * view.shape
    val room = with(LocalDensity.current) { 7.dp.toPx() }
    for (look in Look.entries) if (look.step == at) key(look) {
        val seen = view.seen[look]
        val last = remember { mutableStateOf<Rect?>(null) }
        val now = seen?.let { Rect((w - wide) / 2 + it.left * wide - room, (h - high) / 2 + it.top * high - room, (w - wide) / 2 + it.right * wide + room, (h - high) / 2 + it.bottom * high + room) }
        SideEffect { if (now != null) last.value = now }
        val rect = now ?: last.value
        if (rect != null) {
            val place by animateRectAsState(rect, fastSpatialSpring(), label = "place")
            val tone by animateColorAsState(tone(s, look), effectsSpring(), label = "tone")
            val shown by animateFloatAsState(if (seen != null) 1f else 0f, effectsSpring(), label = "shown")
            Canvas(Modifier.fillMaxSize()) {
                val round = CornerRadius(9.dp.toPx())
                drawRoundRect(tone.copy(alpha = 0.27f * shown), place.topLeft, place.size, round, style = Stroke(9.dp.toPx()))
                drawRoundRect(tone.copy(alpha = shown), place.topLeft, place.size, round, style = Stroke(3.dp.toPx()))
            }
        }
    }
}

private fun tone(s: ScanState, look: Look) = when { look !in s.missing || look == Look.LOT && s.lotAsk != null || look == Look.EXPIRY && s.expiryAsk != null -> GREEN; look in s.failed -> RED; s.view?.seen?.get(look)?.problem != null -> YELLOW; else -> GREEN }

/** What the boxes say, in words and with an icon, as not everyone can tell the colours apart. */
@Composable
private fun Tag(s: ScanState, at: Int, modifier: Modifier) {
    val looks = Look.entries.filter { it.step == at }
    val problem = looks.filter { it in s.missing }.firstNotNullOfOrNull { s.view?.seen?.get(it)?.problem }
    val read = looks.filter { it !in s.missing }.mapNotNull {
        when (it) { Look.DIN -> "DIN ${s.din}"; Look.LOT -> "Lot ${s.lot}"; Look.EXPIRY -> s.expiry?.let { d -> showDate(d) }; Look.SIZE -> s.size?.let { (n, unit) -> Amounts.show(n, unit) } }
    }
    val (tone, icon, text) = when {
        looks.none { it in s.missing } && read.isNotEmpty() -> Triple(GREEN, R.drawable.ic_check_circle, read.joinToString(" · "))
        looks.any { it in s.failed } -> Triple(RED, R.drawable.ic_error, "Couldn't read it")
        problem != null -> Triple(YELLOW, R.drawable.ic_center_focus_weak, problem.help)
        else -> return
    }
    Pill(tone, icon, text, modifier)
}

@Composable
private fun Pill(tone: Color, icon: Int, text: String, modifier: Modifier = Modifier) {
    val colour by animateColorAsState(tone, effectsSpring(), label = "tag")
    Row(modifier.clip(RoundedCornerShape(18.dp)).background(colour).padding(horizontal = 14.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        MaterialIcon(icon, null, Modifier.size(18.dp), Color(0xFF111111))
        Text(text, color = Color(0xFF111111), style = MaterialTheme.typography.titleSmall)
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun read(context: Context, readers: Readers, frame: ImageProxy) {
    val image = frame.image
    if (image == null) { frame.close(); return }
    // The scanner may just have been closed with a frame on its way.
    runCatching { readers.read(context, InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees), { upright(frame) }) { frame.close() } }.onFailure { frame.close() }
}

/** [frame] as a bitmap, turned the way the phone is held. */
private fun upright(frame: ImageProxy): Bitmap {
    val b = frame.toBitmap(); val turn = frame.imageInfo.rotationDegrees
    return if (turn == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
}

/** Dims all but the middle, and says what to point at. */
@Composable
private fun Finder(s: ScanState, at: Int?, quiet: Boolean, found: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val step = s.step
    val w = minOf(maxWidth - 88.dp, 420.dp)
    // Below the page's title (8 + 48 dp under the status bar) and the words above the frame, also when a long card leaves the camera little room.
    val room = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 104.dp
    val h = minOf(if (step != ScanStep.DATE) w * 0.55f else w * 0.7f, maxHeight * 0.5f, maxHeight - room - 16.dp).coerceAtLeast(88.dp)
    val top = maxOf(maxHeight * 0.58f - h / 2, room)
    Canvas(Modifier.fillMaxSize()) {
        val box = Rect(Offset((size.width - w.toPx()) / 2, top.toPx()), androidx.compose.ui.geometry.Size(w.toPx(), h.toPx()))
        val path = Path().apply { addRoundRect(RoundRect(box, CornerRadius(26.dp.toPx()))) }
        clipPath(path, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.6f)) }
        // Only the corners of the frame: the middles of its sides are cut out.
        val gap = Path().apply {
            addRect(Rect(box.left + 44.dp.toPx(), 0f, box.right - 44.dp.toPx(), size.height))
            addRect(Rect(0f, box.top + 44.dp.toPx(), size.width, box.bottom - 44.dp.toPx()))
        }
        clipPath(gap, ClipOp.Difference) { drawPath(path, Color.White, style = Stroke(4.dp.toPx())) }
    }
    val last = s.read.lastOrNull()
    if (step == ScanStep.DATE && last != null && (s.aside || s.allRead)) Box(Modifier.fillMaxWidth().offset(y = top + h - 52.dp), contentAlignment = Alignment.TopCenter) { Pill(GREEN, R.drawable.ic_check_circle, "Box ${s.read.size}: ${last.expiry?.let(::showDate) ?: "no date"}") }
    else if (step == ScanStep.DATE && at != null) {
        Boxes(s, at)
        if (!quiet && !asking(s, at)) Box(Modifier.fillMaxWidth().offset(y = top + h - 52.dp), contentAlignment = Alignment.TopCenter) { Tag(s, at, Modifier) }
    }
    // While something is typed there's little room, and nothing to do for the camera.
    // On the same dark pill as the title: there can be print right behind it.
    if (!quiet) Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).offset(y = top - 50.dp), contentAlignment = Alignment.TopCenter) { Text(
        when {
            s.using && s.gtin != null -> if (found) "Found in your list" else "Not in your list"
            step == ScanStep.BARCODE || step == ScanStep.ONE -> "Point at the barcode on the box"
            step == ScanStep.CODES -> "Turn the box: show every side"
            asking(s, at) || s.again != null -> "Hold on, one question"
            s.allRead -> "That's all of them"
            s.aside -> "Put it aside, take the next one"
            at == null -> if (s.missing.isEmpty()) "That's everything" else "That's all there is to look for"
            at != s.at -> "Got it"
            else -> s.failed.firstOrNull()?.failed ?: when (at) {
                1 -> "First, the DIN"
                2 -> if (Look.EXPIRY !in s.missing) "Now the lot number" else if (Look.LOT !in s.missing) "Now the expiry date" else "Now the lot and expiry date"
                else -> "Last, how many are in it"
            }
        }, color = Color.White, textAlign = TextAlign.Center,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 14.dp, vertical = 6.dp),
    ) }
}

/** Whether a card with a question is open. What's seen for the lot and date is only asked about when it's their turn. */
private fun asking(s: ScanState, at: Int?) = at != 1 && (s.lotAsk != null || s.expiryAsk != null)

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 6.dp))

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

@Composable
private fun Two(first: String, firstIcon: Int?, onFirst: () -> Unit, second: String, secondIcon: Int?, strong: Boolean, onSecond: () -> Unit) =
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = tapped(onClick = onFirst), modifier = Modifier.weight(1f)) { Label(first, firstIcon) }
        if (strong) Button(onClick = tapped(onClick = onSecond), modifier = Modifier.weight(1f)) { Label(second, secondIcon) }
        else FilledTonalButton(onClick = tapped(onClick = onSecond), modifier = Modifier.weight(1f)) { Label(second, secondIcon) }
    }

@Composable
private fun Label(text: String, icon: Int?) {
    if (icon != null) MaterialIcon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
    Text(text, maxLines = 1)
}

@Composable
private fun BarcodeCard(s: ScanState, onNext: () -> Unit, onType: () -> Unit, onDin: () -> Unit) {
    if (s.gtin == null) {
        Title("Looking for a barcode")
        Quiet("It says which product this is. The expiry date and the rest come next.")
        Two("Type it in", R.drawable.ic_edit_note, onType, "Type a DIN", R.drawable.ic_tag, false, onDin)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MedImage(s.picture ?: s.known?.let(io.github.stephenjoy98.medicrx.store.Meds::picture), Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)), targetPx = 200)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(s.name ?: if (s.lookingUp) "Looking it up…" else "Barcode read", style = MaterialTheme.typography.titleMedium, maxLines = 3)
            val facts = s.listed?.facts?.let { f -> (f.parts.map { it.toString() }.joinToString(" + ").ifEmpty { null } to f.size?.let { Amounts.show(it, f.unit) }).toList().filterNotNull() }.orEmpty()
            Text((facts + "UPC ${s.gtin}").joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (s.lookingUp) { IndeterminateHaptics(); CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp) } else Tick()
    }
    HowManyBoxes(s.boxes)
    val first = s.first && s.known == null && !s.lookingUp
    if (first) {
        val context = LocalContext.current
        val share by Prefs.share.collectAsStateWithLifecycle()
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("You're the first to scan this one.", style = MaterialTheme.typography.titleSmall)
                Quiet("The other codes on the box can hold the expiry date, the lot and more. Scan them all and there's less to type" + (if (share && SharedList.canAdd(context)) ", for you and the next person." else "."))
                // Without a name there's something to say about that too.
                if (s.name == null && s.productNote != null) Quiet(s.productNote, Modifier.padding(top = 8.dp))
            }
        }
        Button(onClick = tapped { ScanSession.toCodes() }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Label("Scan the other codes", R.drawable.ic_qr_code_scanner) }
        Two("Type it in", R.drawable.ic_edit_note, onType, if (s.expiry != null) "Check it" else "Skip to the date", null, false, onNext)
        return
    }
    val note = when {
        s.known != null -> if (s.several) "You have one of these already. These are saved as more packages, each with its own expiry date." else "You have one of these already. This is saved as another package, with its own expiry date."
        else -> s.productNote
    }
    if (note != null) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Quiet(note, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    }
    // No need to wait for the name: it lands on the next pages when it comes. A code can have the date without the count, which is on the box.
    Button(onClick = tapped(onClick = onNext), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text(if (s.several) "Next: the first box" else if (s.expiry != null && Look.SIZE !in s.missing) "Check it" else "Next: the rest of the box") }
    Two("Type it in", R.drawable.ic_edit_note, onType, "Scan again", R.drawable.ic_refresh, false, ScanSession::rescan)
}

/** How many boxes with this barcode there are to add: one, unless the person says so. */
@Composable
private fun HowManyBoxes(n: Int) = Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
    Row(Modifier.padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("How many boxes?", style = MaterialTheme.typography.bodyLarge)
            Text("All with this barcode", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalIconButton(onClick = tapped(Haptic.STEP) { ScanSession.boxes(n - 1) }, enabled = n > 1, modifier = Modifier.size(48.dp)) { MaterialIcon(R.drawable.ic_remove, "One box fewer", Modifier.size(22.dp)) }
        Text("$n", Modifier.widthIn(min = 48.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        FilledTonalIconButton(onClick = tapped(Haptic.STEP) { ScanSession.boxes(n + 1) }, enabled = n < ScanSession.MOST, modifier = Modifier.size(48.dp)) { MaterialIcon(R.drawable.ic_add, "One box more", Modifier.size(22.dp)) }
    }
}

/** Several boxes of one product after each other: those that are read, the one that's looked at, and what's to come. */
@Composable
private fun BoxesCard(s: ScanState, onPick: () -> Unit, onCheck: () -> Unit) {
    val context = LocalContext.current
    val n = s.read.size
    Title(if (s.allRead) "$n boxes read" else "Box ${n + 1} of ${s.boxes}")
    BoxRows(s)
    Spacer(Modifier.height(6.dp))
    when {
        s.allRead -> Button(onClick = tapped { onCheck() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Check them") }
        s.expiry != null && s.lot == null -> Two("There's no lot", null, { ScanSession.nextBox(context) }, "Type it in", null, true) { onCheck() }
        s.failed.isNotEmpty() -> {
            Two("Try again", R.drawable.ic_refresh, { ScanSession.tryAgain() }, "Pick the date", R.drawable.ic_event, true) { onPick() }
            TextButton(onClick = tapped { ScanSession.nextBox(context, same = true) }, modifier = Modifier.fillMaxWidth()) { Text("Same as box $n") }
        }
        else -> Two("Same as box $n", null, { ScanSession.nextBox(context, same = true) }, "Type it in", null, true) { onCheck() }
    }
}

/** A row for each box, in a room of its own height when there are many. */
@Composable
private fun BoxRows(s: ScanState) {
    val scroll = rememberScrollState()
    // The one that's looked at stays in view.
    LaunchedEffect(s.read.size) { if (s.boxes > 4) scroll.animateScrollTo(scroll.maxValue * s.read.size / s.boxes) }
    Column((if (s.boxes > 4) Modifier.height(252.dp).clip(RoundedCornerShape(24.dp)).verticalScroll(scroll) else Modifier), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until s.boxes) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = tileShape(i, s.boxes, 24.dp), modifier = Modifier.fillMaxWidth()) {
            val box = s.read.getOrNull(i); val now = i == s.read.size
            Row(Modifier.alpha(if (box != null || now) 1f else 0.45f).heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                BoxNumber(i + 1, now)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (box != null) box.expiry?.let(::showDate) ?: "No date yet" else if (now) s.expiry?.let(::showDate) ?: "Show its lot and expiry date" else "Box ${i + 1}", style = MaterialTheme.typography.bodyLarge)
                        if (i == s.sooner) SoonerPill()
                    }
                    Quiet(if (box != null) box.lot.ifEmpty { null }?.let { "Lot $it" } ?: "No lot" else if (now) s.lot?.let { "Lot $it" } ?: if (s.expiry != null) "Now its lot" else "Or its square code, if it has one" else if (i == s.read.size + 1) "Next" else "Later")
                }
                if (box != null) { if (box.expiry != null) Tick() } else if (now) Ring()
            }
        }
    }
}

/** "Is this another box?" So that one box that's shown twice isn't counted as two. */
@Composable
private fun AgainCard(s: ScanState) {
    val context = LocalContext.current
    val before = (s.again ?: return) + 1; val n = s.read.size + 1
    Question("Is this another box?", "It has the same lot and expiry date as box $before. That can be right, or it's box $before again.")
    Two("It's box $before again", null, { ScanSession.sameBox() }, "Yes, it's box $n", null, true) { ScanSession.nextBox(context, surely = true) }
    Spacer(Modifier.height(14.dp))
    BoxRows(s)
}

@Composable
private fun Question(title: String, text: String) = Row(Modifier.padding(bottom = 6.dp)) {
    MaterialIcon(R.drawable.ic_help_outline, null, Modifier.padding(top = 2.dp).size(30.dp), Mark.SOON.color)
    Column(Modifier.padding(start = 14.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Quiet(text, Modifier.padding(top = 2.dp)) }
}

/** The product in the list with this barcode, with something in it if there's one, and before that one that hasn't expired. */
internal fun inList(groups: List<Group>, gtin: String): Group? =
    groups.filter { g -> g.packages.any { p -> p.hasCode(gtin) || (p.codes.split(' ') + p.upc).any { Codes.sameItem(gtin, it) } } }
        .maxByOrNull { g -> (if (g.usable.isNotEmpty()) 2 else 0) + if (g.first.isExpired(LocalDate.now())) 0 else 1 }

/** Which product was found, above how many were used. */
@Composable
private fun InListHeader(g: Group) = Row(verticalAlignment = Alignment.CenterVertically) {
    MedImage(Meds.picture(g.picture), Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)), targetPx = 200)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(g.face.name, style = MaterialTheme.typography.titleMedium, maxLines = 3)
        val one = g.usable.singleOrNull()
        Quiet(if (one != null) "${Amounts.show(one.left)} of ${Amounts.show(one.size, one.unit)} left · ${if (one.isExpired(LocalDate.now())) "expired" else "expires"} ${showDate(one.expiryDate)}" else "${Amounts.show(g.left)} left in ${g.usable.size} packages")
    }
    Tick()
}

/** Scanning to use some, before there's something to use: looking for it, a pharmacy's label, one that's empty, or one that isn't here. */
@Composable
private fun ToUseCard(s: ScanState, empty: Group?, onPick: () -> Unit, onAdd: () -> Unit) = when {
    s.privateLabel -> {
        Question("This is a pharmacy label", "Its barcode is private to you and your pharmacy, so it wasn't kept. Pick the medicine from your list.")
        Two("Scan again", R.drawable.ic_refresh, { ScanSession.rescan() }, "Pick from the list", null, true, onPick)
    }
    s.gtin == null -> {
        Title("Scan what you used")
        Quiet("The barcode finds it in your list. Then you say how many, and nothing changes until you tap Save.")
        FilledTonalButton(onClick = tapped(onClick = onPick), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Label("Pick it from the list", R.drawable.ic_medication) }
    }
    else -> {
        if (empty != null) Question("${empty.face.name} is empty", "There's none left to use. If you have a new box, add it first.")
        else Question("This one isn't in your list", "UPC ${s.gtin}. Add it first, then you can use some. If you typed yours in without a barcode, pick it from the list: it's remembered for next time.")
        Two("Pick from the list", null, onPick, "Add it", null, true, onAdd)
        TextButton(onClick = tapped { ScanSession.rescan() }, modifier = Modifier.fillMaxWidth()) { Text("Scan again") }
    }
}

/** The list to pick from what was used. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSheet(groups: List<Group>, onDismiss: () -> Unit, onPick: (Group) -> Unit) = AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
        Title("Which one did you use?")
        if (groups.isEmpty()) Quiet("There's nothing in your list with something left in it.")
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            groups.sortedBy { it.face.name.lowercase() }.forEachIndexed { i, g ->
                Surface(onClick = tapped(Haptic.SELECT) { onPick(g) }, color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = tileShape(i, groups.size, 24.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        MedImage(Meds.picture(g.picture), Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), targetPx = 160)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(g.face.name, style = MaterialTheme.typography.bodyLarge)
                            Quiet("${Amounts.show(g.left, g.unit)} left · ${if (g.first.isExpired(LocalDate.now())) "expired" else "expires"} ${showDate(g.first.expiryDate)}")
                        }
                    }
                }
            }
        }
    }
}

/** Every code found on the box, and what each held. */
@Composable
private fun CodesCard(s: ScanState, onType: () -> Unit) {
    Title(if (s.codes.size == 1) "1 code found" else "${s.codes.size} codes found")
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        s.codes.forEachIndexed { i, c ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = tileShape(i, s.codes.size, 24.dp), modifier = Modifier.fillMaxWidth()) {
                val icon = when { c.key.startsWith("site:") -> R.drawable.ic_language; c.title == "Carton barcode" -> R.drawable.ic_inventory_2; c.key.startsWith("private:") -> R.drawable.ic_lock; else -> R.drawable.ic_qr_code_scanner }
                if (c.ask != null) SettingRow(icon, c.title, c.held, checked = c.taken, onChecked = { ScanSession.onAnother(c, it) })
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SettingRow(icon, c.title, c.held) }
                    if (c.useful) { Tick(); Spacer(Modifier.width(14.dp)) }
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Two("Type it in", R.drawable.ic_edit_note, onType, "Done", null, true) { ScanSession.toDate() }
}

@Composable
private fun Tick() = MaterialIcon(R.drawable.ic_check_circle, "Read", Modifier.size(26.dp), if (Mark.SOON.color.red > 0.8f) Color(0xFF7FD18B) else Color(0xFF2E7D32))

/**
 * One step at a time: what the camera looks for now, what was read, and dimmed what's still to come. [at] is the step that's shown, which
 * stays a moment after it's done; [onNext] doesn't wait for that.
 */
@Composable
private fun BoxCard(s: ScanState, at: Int?, onNext: () -> Unit, onDin: () -> Unit, onPick: () -> Unit, onCheck: () -> Unit) {
    Title(if (s.several) "Box 1 of ${s.boxes}" + when (at) { 1 -> " · DIN"; 2 -> " · Lot and expiry"; 3 -> " · Quantity"; else -> "" }
        else when (at) { 1 -> "1 of 3 · DIN"; 2 -> "2 of 3 · Lot and expiry"; 3 -> "3 of 3 · Quantity"; else -> "Read from the box" })
    /** Not read yet: its turn, given up on, later, or left out. */
    @Composable
    fun Open(look: Look, icon: Int, title: String, where: String) = when {
        look in s.failed -> Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SettingRow(icon, title, "Couldn't read it") }
            MaterialIcon(R.drawable.ic_error, "Couldn't read it", Modifier.size(26.dp), MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(14.dp))
        }
        look.step == at -> Wanted(icon, title, where)
        look.step in s.skipped || at == null -> Box(Modifier.alpha(0.6f)) { SettingRow(icon, title, "Not read") }
        else -> Box(Modifier.alpha(0.45f)) { SettingRow(icon, title, if (look.step == (at ?: 0) + 1) "Next" else "Last") }
    }
    val rows = listOf<@Composable () -> Unit>(
        {
            if (s.din == null) Open(Look.DIN, R.drawable.ic_health_and_safety, "DIN", "8 digits, on the front")
            else Found(R.drawable.ic_health_and_safety, "DIN ${s.din}", when {
                s.lookingUpDin -> "Asking Health Canada…"
                s.drug != null -> (listOf(s.drug.brand) + s.drug.ingredients).joinToString(" · ")
                s.dinNote == null && s.din == s.listed?.facts?.din -> "From the MedicRx list"
                s.dinNote == null && s.known?.din == s.din -> "From your other package"
                else -> s.dinNote
            }, busy = s.lookingUpDin, ok = s.dinNote == null)
        },
        { if (s.lot == null) Open(Look.LOT, R.drawable.ic_tag, "Lot", "Next to LOT, L or BATCH") else Found(R.drawable.ic_tag, "Lot ${s.lot}", if (s.lotFromBarcode) "From the barcode" else if (s.lotTyped) "You typed it in" else "You said it's right") },
        {
            if (s.expiry == null) Open(Look.EXPIRY, R.drawable.ic_event, "Expiry date", "Next to EXP, often on the end flap")
            else Found(R.drawable.ic_event, showDate(s.expiry), s.expiryText?.let { "Printed as “$it”" } ?: if (s.picked != null) "You picked it" else "From the barcode", onAgain = ScanSession::forgetDate)
        },
        {
            val twin = s.twin
            val listed = s.listed?.facts
            val counted = s.count
            if (s.size == null && twin == null && listed?.size != null) Found(R.drawable.ic_inventory_2, Amounts.show(listed.size, listed.unit), "From the MedicRx list")
            else if (s.size == null && twin != null) Found(R.drawable.ic_inventory_2, Amounts.show(twin.size, twin.unit), "From your other package")
            else if (counted != null) Found(R.drawable.ic_inventory_2, Amounts.show(counted.first, counted.second), "From the barcode")
            else if (s.size == null) Open(Look.SIZE, R.drawable.ic_inventory_2, "Quantity", "On the front, like “80 tablets” or “5 x 3 mL pens”")
            else Found(R.drawable.ic_inventory_2, Amounts.show(s.size.first, s.size.second), s.each?.let { "$it each" } ?: "In the package")
        },
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, r -> Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = tileShape(i, rows.size, 24.dp), modifier = Modifier.fillMaxWidth()) { r() } }
    }
    Spacer(Modifier.height(6.dp))
    val wide = Modifier.fillMaxWidth().padding(top = 8.dp)
    when {
        at != null && at != s.at -> FilledTonalButton(onClick = tapped { onNext() }, modifier = wide) { Text(when (s.at) { 2 -> "Next: lot and expiry"; 3 -> "Next: quantity"; else -> "Done" }) }
        at == null && s.several -> if (s.expiry == null) { val context = LocalContext.current; Two("Pick the date", R.drawable.ic_event, { onPick() }, "Next: box 2", null, true) { ScanSession.nextBox(context) } }
        at == null -> if (s.expiry == null) Two("Pick the date", R.drawable.ic_event, { onPick() }, "Check it", null, true) { onCheck() } else Button(onClick = tapped { onCheck() }, modifier = wide) { Text("Check it") }
        s.failed.isNotEmpty() -> {
            if (Look.EXPIRY in s.failed) Two("Try again", R.drawable.ic_refresh, { ScanSession.tryAgain() }, "Pick the date", R.drawable.ic_event, true) { onPick() }
            else Two("Try again", R.drawable.ic_refresh, { ScanSession.tryAgain() }, "Type it in", null, true) { if (at == 1) onDin() else onCheck() }
            TextButton(onClick = tapped { ScanSession.skip() }, modifier = Modifier.fillMaxWidth()) { Text("Skip") }
        }
        at == 1 -> Two("There's no DIN", null, { ScanSession.skip() }, "Type it in", null, true) { onDin() }
        else -> Two("Skip", null, { ScanSession.skip() }, "Type it in", null, true) { onCheck() }
    }
}

/** "Is this the expiry date?" For a date that isn't next to its "EXP": never taken by itself. */
@Composable
private fun ExpiryCard(s: ScanState) {
    val (date, printed) = s.expiryAsk ?: return
    Title("Is this the expiry date?")
    Quiet(if (date < LocalDate.now()) "This date has passed. Check it against the box, as a stamped number is easily misread." else if (s.laterOfTwo) "It's the later of two dates. Check that an hourglass or EXP is beside it, not a factory." else "EXP is printed somewhere else on the label, so check that this date goes with it.")
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(printed, style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace))
            Text(showDate(date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Two("No, it isn't", null, { ScanSession.onExpiry(false) }, "Yes, that's it", R.drawable.ic_check, true) { ScanSession.onExpiry(true) }
}

/** "How far apart?", from the directions on the box: the person picks, and nothing is set unless they say so. */
@Composable
private fun ApartCard(s: ScanState) {
    val ask = s.apartAsk ?: return
    val hours = listOf(ask.from, ask.to).distinct()
    // The longer one at first: the one that asks sooner.
    var pick by rememberSaveable(ask.printed) { mutableIntStateOf(hours.lastIndex) }
    var typed by rememberSaveable { mutableStateOf("") }
    var most by rememberSaveable { mutableStateOf(true) }
    val other = pick == hours.size
    val value = if (other) readHours(typed)?.takeIf { it > 0 } else hours[pick].toDouble()
    Question("How far apart?", "The box says “${ask.printed}”. MedicRx asks you when one is sooner than the time you pick.")
    ConnectedButtonGroup(hours.map { hoursText(it.toDouble()) } + "Other", pick, { pick = it }, Modifier.fillMaxWidth().padding(top = 10.dp), height = 52.dp)
    if (other) Field("Hours apart, at least", typed, { typed = it.take(5) }, Modifier.fillMaxWidth().padding(top = 10.dp), number = true, problem = if (typed.isNotEmpty() && value == null) "1 to ${Spacing.MOST_HOURS} hours" else null)
    s.mostRead?.let { (n, unit) ->
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            SettingRow(R.drawable.ic_calendar_month, "At most ${Amounts.show(n, unit)} in 24 hours", "Also read from the box", checked = most, onChecked = { most = it })
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = tapped { ScanSession.onApart(0.0, false) }, modifier = Modifier.weight(1f)) { Text("Don't ask me") }
        Button(enabled = value != null, onClick = tapped { ScanSession.onApart(value!!, most) }, modifier = Modifier.weight(1f)) { Text("That's right") }
    }
}

/**
 * "Is this the lot number?" Never taken by itself, as a box has other numbers and an L can mean other things. Stamps are easily misread
 * (9 as S, 0 as O) and some lots do have those letters, so nothing is swapped here: a tap on the number lets the person correct it.
 * [typed] is what they've made of it, or null while it isn't being corrected.
 */
@Composable
private fun ColumnScope.LotCard(s: ScanState, typed: String?, onTyped: (String?) -> Unit) {
    val (value, printed) = s.lotAsk ?: return
    val big = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
    Title("Is this the lot number?")
    if (typed != null) {
        val focus = remember { FocusRequester() }
        fun use() { if (typed.isNotBlank()) { ScanSession.onLot(true, typed); onTyped(null) } }
        BackHandler { onTyped(null) }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Quiet("Type it as it is on the box.")
        // Not app-common's AppTextField: that has no cursor to set, and it would start before the first character.
        var cursor by remember { mutableStateOf(TextRange(typed.length)) }
        OutlinedTextField(
            TextFieldValue(typed, cursor), { if (it.text.length <= maxOf(24, typed.length)) { cursor = it.selection; onTyped(it.text) } }, Modifier.fillMaxWidth().padding(vertical = 14.dp).focusRequester(focus).semantics { contentDescription = "Lot" }, textStyle = big,
            colors = fieldColors(MaterialTheme.colorScheme.surfaceContainerHigh), shape = RoundedCornerShape(18.dp), singleLine = true,
            trailingIcon = { TipIconButton(R.drawable.ic_close, "Clear", { cursor = TextRange.Zero; onTyped("") }) },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { use() }),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = tapped { onTyped(null) }, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Button(enabled = typed.isNotBlank(), onClick = tapped { use() }, modifier = Modifier.weight(1f)) { Label("Use this", R.drawable.ic_check) }
        }
        return
    }
    // "LOT", "(L)" or "BATCH NO", whichever it's printed with.
    val word = printed.removeSuffix(value).trim(' ', '.', ':', '#').ifEmpty { "LOT" }
    Quiet("It goes with $word on the box. Letters and numbers can look alike: tap it to correct it.")
    Surface(onClick = tapped { onTyped(value) }, color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(22.dp))
            Text(value, Modifier.weight(1f), style = big)
            MaterialIcon(R.drawable.ic_edit, "Correct it", Modifier.size(22.dp))
        }
    }
    Two("No, it isn't", null, { ScanSession.onLot(false) }, "Yes, that's it", R.drawable.ic_check, true) { ScanSession.onLot(true) }
    val done = listOfNotNull("expiry date".takeIf { s.expiry != null }, "how many".takeIf { s.size != null }, "DIN".takeIf { s.din != null })
    if (done.isNotEmpty()) Quiet("Ticked off so far: ${done.joinToString(", ")}", Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp))
}

/** Something that isn't read yet, and where to find it. */
@Composable
private fun Wanted(icon: Int, title: String, where: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f).alpha(0.75f)) { SettingRow(icon, title, where) }
    Ring()
    Spacer(Modifier.width(17.dp))
}

/** In place of a tick: not read yet. */
@Composable
private fun Ring() {
    val ring = MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(20.dp).semantics { contentDescription = "Not read yet" }) {
        drawCircle(ring, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
    }
}

@Composable
private fun Found(icon: Int, title: String, sub: String?, busy: Boolean = false, ok: Boolean = true, onAgain: (() -> Unit)? = null) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) { SettingRow(icon, title, sub) }
    if (onAgain != null) TipIconButton(R.drawable.ic_refresh, "Read the date again", onAgain)
    if (busy) { IndeterminateHaptics(); CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) } else if (ok) Tick()
    Spacer(Modifier.width(14.dp))
}

/** For a barcode that isn't surely a product's: it was dropped as soon as it was read. */
@Composable
private fun PrivateCard(onDin: (String) -> Unit, onRead: () -> Unit, onType: () -> Unit) {
    var din by rememberSaveable { mutableStateOf("") }
    Title("This is a pharmacy label")
    Quiet("Its barcode is private to you and your pharmacy, so it wasn't looked up, saved or sent. The DIN on the same label says what the medicine is.")
    DinField(din, { din = it }, Modifier.padding(top = 10.dp).fillMaxWidth())
    if (din.length == 8) Two("Type it all in", null, onType, "Look it up", null, true) { onDin(din) }
    else Two("Type it all in", null, onType, "Read the DIN", R.drawable.ic_document_scanner, true, onRead)
    TextButton(onClick = tapped(onClick = ScanSession::rescan), modifier = Modifier.fillMaxWidth()) { Text("Scan another barcode") }
}

/** Always on a card or in a dialog here, so it takes the shade that shows on both. */
@Composable
private fun DinField(value: String, onChange: (String) -> Unit, modifier: Modifier) =
    Field("DIN, 8 digits", value, { v -> onChange(v.filter { it in '0'..'9' }.take(8)) }, modifier, icon = R.drawable.ic_tag, number = true, container = fieldColor(onCard = true))

@Composable
private fun DinDialog(onDismiss: () -> Unit, onDin: (String) -> Unit) {
    var din by rememberSaveable { mutableStateOf("") }
    WideAlertDialog(
        onDismiss, "Type the DIN",
        text = { Column { Quiet("Drug Identification Number: 8 digits on the box or the pharmacy's label. Health Canada says which medicine it is."); DinField(din, { din = it }, Modifier.padding(top = 10.dp).fillMaxWidth()) } },
        confirm = { TextButton(enabled = din.length == 8, onClick = tapped { onDin(din) }) { Text("Look it up") } },
        dismiss = { TextButton(onClick = tapped(onClick = onDismiss)) { Text("Cancel") } },
    )
}
