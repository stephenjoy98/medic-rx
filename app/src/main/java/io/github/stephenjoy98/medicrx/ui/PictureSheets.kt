package io.github.stephenjoy98.medicrx.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.store.Pictures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A new file for a draft's picture; Meds copies it when the package is saved, and the folder is emptied at the next start. */
fun draftFile(context: Context, name: String): File = File(File(context.cacheDir, "drafts").apply { mkdirs() }, "$name-${System.nanoTime()}.jpg")

/** A photo from the camera or from the phone's own: [crop] is one that was taken or chosen, ready to be fitted with [CropSheet]. */
class Photos(val crop: Bitmap?, val problem: String?, val take: () -> Unit, val choose: () -> Unit, val forget: () -> Unit)

@Composable
fun rememberPhotos(): Photos {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var crop by remember { mutableStateOf<Bitmap?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    // Where the camera app puts its photo. Saved, as Android may restart the page while the camera is open.
    var photo by rememberSaveable { mutableStateOf<String?>(null) }

    /** Reads a picture upright and small enough to fit on the screen, then shows it to be fitted. */
    fun fit(uri: Uri, then: () -> Unit = {}) = scope.launch {
        crop = withContext(Dispatchers.IO) {
            val f = draftFile(context, "fit")
            runCatching { if (Pictures.saveJpeg({ context.contentResolver.openInputStream(uri) }, f, maxSide = 1440)) BitmapFactory.decodeFile(f.path) else null }.getOrNull().also { f.delete(); then() }
        }
        problem = if (crop == null) "Android can't read that picture" else null
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) fit(uri) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        photo?.let(::File)?.let { f -> if (ok) fit(Uri.fromFile(f)) { f.delete() } else f.delete() }
        photo = null
    }
    fun shoot() {
        val f = draftFile(context, "photo")
        photo = f.path
        try { camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", f)) }
        catch (_: ActivityNotFoundException) { photo = null; problem = "There's no camera app on this phone" }
    }
    // An app that names the camera permission needs it even to open the phone's own camera app.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) shoot() else problem = "The camera is off for MedicRx, in Android's settings" }
    return Photos(crop, problem, take = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) shoot() else ask.launch(Manifest.permission.CAMERA)
    }, choose = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, forget = { crop = null })
}

/** "Picture of …": the ways to give the draft a picture, or take it away. [open] goes to the pages for icons and Google Images. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PictureSheet(draft: Draft, onDismiss: () -> Unit, open: (Page) -> Unit) {
    val from = rememberPhotos()
    val problem = from.problem

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(if (draft.name.isBlank()) "Picture" else "Picture of ${draft.name.trim()}", style = MaterialTheme.typography.titleLarge)
            Text(problem ?: "Only for you to tell packages apart in the list", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
                color = if (problem == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
            val rows = buildList<@Composable () -> Unit> {
                add { SettingRow(R.drawable.ic_photo_camera, "Take a photo", "Of your own box", chevron = true, onClick = from.take) }
                add { SettingRow(R.drawable.ic_image_search, "Find on Google Images", if (draft.name.isBlank()) "Type its name first" else "Press and hold a picture to use it", enabled = draft.name.isNotBlank(),
                    chevron = true, onClick = if (draft.name.isBlank()) null else ({ onDismiss(); open(Page.FindPicture) })) }
                add { SettingRow(R.drawable.ic_photo_library, "Choose from your photos", chevron = true, onClick = from.choose) }
                add { SettingRow(R.drawable.ic_palette, "Use an icon", "12 kinds, in any colour", chevron = true, onClick = { onDismiss(); open(Page.Icon) }) }
                if (draft.picture != null) add { SettingRow(R.drawable.ic_delete, "Remove the picture", onClick = { Drafts.edit { copy(picture = null) }; onDismiss() }) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEachIndexed { i, r -> Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = tileShape(i, rows.size, 24.dp), modifier = Modifier.fillMaxWidth()) { r() } }
            }
        }
    }
    from.crop?.let { bmp -> CropSheet(bmp, null, onDismiss = from.forget) { from.forget(); onDismiss() } }
}

private const val SQUARE = 800

/** The lines through the middle of a centred picture: the same green in both themes, as it's on a picture. */
private val CENTRED = androidx.compose.ui.graphics.Color(0xFF2FBF4F)

/**
 * Shows [picture] in a square to pinch and drag; "Use it" makes the square the draft's picture (or whatever [take] does with it), then calls [onUsed]. It can be
 * made smaller than the square too, on white, so all of a long box fits. Close to the middle it's pulled there ([Centring]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropSheet(picture: Bitmap, source: String?, onDismiss: () -> Unit, take: (File) -> Unit = { f -> Drafts.edit { copy(picture = f) } }, onUsed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val image = remember(picture) { picture.asImageBitmap() }
    val w = picture.width.toFloat()
    val h = picture.height.toFloat()
    // 1 fills the square; smaller, down to the whole picture in view, leaves white at two sides.
    val whole = min(w, h) / max(w, h)
    var zoom by remember(picture) { mutableFloatStateOf(1f) }
    // In parts of the square's side, so it stays right whatever size the square has.
    var offset by remember(picture) { mutableStateOf(Offset.Zero) }
    // Where the finger has it, which isn't the same while the picture is pulled to the middle.
    var held by remember(picture) { mutableStateOf(Offset.Zero) }

    fun scale(box: Float) = max(box / w, box / h) * zoom
    /** The finger moved the picture to [to]; close to the middle it's pulled there: a tick when it's centred one way, a firmer click once it's centred both ways. */
    fun move(to: Offset) {
        held = Offset(Centring.held(to.x, w * scale(1f)), Centring.held(to.y, h * scale(1f)))
        val next = Offset(Centring.shown(held.x), Centring.shown(held.y))
        if ((next.x == 0f && offset.x != 0f) || (next.y == 0f && offset.y != 0f)) Haptics.play(context, if (next == Offset.Zero) Haptic.DROP else Haptic.SELECT)
        offset = next
    }
    fun left(box: Float) = box / 2 - w * scale(box) / 2 + offset.x * box
    fun top(box: Float) = box / 2 - h * scale(box) / 2 + offset.y * box

    // Dragging the picture down mustn't drag the sheet away.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), sheetGesturesEnabled = false) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text("Use this picture?", style = MaterialTheme.typography.titleLarge)
            Text("Pinch and drag to fit it in the square", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.Canvas(
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp).widthIn(max = 330.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp))
                    .pointerInput(picture) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); held = offset } }
                    .pointerInput(picture) {
                        detectTransformGestures { _, pan, by, _ ->
                            zoom = (zoom * by).coerceIn(whole, 6f)
                            move(held + pan / size.width.toFloat())
                        }
                    },
            ) {
                drawRect(androidx.compose.ui.graphics.Color.White)
                val k = scale(size.width)
                drawImage(image, dstOffset = IntOffset(left(size.width).roundToInt(), top(size.width).roundToInt()), dstSize = IntSize((w * k).roundToInt(), (h * k).roundToInt()))
                // Thirds, to line the package up by; only on the screen, not in the picture. A dark edge under each light line, so they show on white too.
                for ((colour, wide) in listOf(androidx.compose.ui.graphics.Color.Black.copy(alpha = .35f) to 2.5.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = .9f) to 1.dp)) for (i in 1..2) {
                    val at = size.width * i / 3
                    drawLine(colour, Offset(at, 0f), Offset(at, size.height), wide.toPx())
                    drawLine(colour, Offset(0f, at), Offset(size.width, at), wide.toPx())
                }
                // And dashes through the middle, each green once the picture is centred that way.
                val dashes = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 7.5.dp.toPx()))
                val middle = size.width / 2
                for ((centred, from, to) in listOf(Triple(offset.x == 0f, Offset(middle, 0f), Offset(middle, size.height)), Triple(offset.y == 0f, Offset(0f, middle), Offset(size.width, middle)))) {
                    val wide = if (centred) 3.dp else 1.5.dp
                    drawLine(androidx.compose.ui.graphics.Color.Black.copy(alpha = .35f), from, to, (wide + 1.5.dp).toPx(), pathEffect = dashes)
                    drawLine(if (centred) CENTRED else androidx.compose.ui.graphics.Color.White.copy(alpha = .9f), from, to, wide.toPx(), pathEffect = dashes)
                }
            }
            if (source != null) Text("From $source", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = tapped(onClick = onDismiss), modifier = Modifier.weight(1f)) { Text("Another one") }
                Button(modifier = Modifier.weight(1f), onClick = tapped {
                    val m = Matrix().apply { postScale(scale(SQUARE.toFloat()), scale(SQUARE.toFloat())); postTranslate(left(SQUARE.toFloat()), top(SQUARE.toFloat())) }
                    scope.launch {
                        val f = withContext(Dispatchers.IO) {
                            val out = Bitmap.createBitmap(SQUARE, SQUARE, Bitmap.Config.ARGB_8888)
                            // White behind it: a see-through picture would turn black in a JPEG.
                            Canvas(out).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(picture, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
                            draftFile(context, "square").also { f -> f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }; out.recycle() }
                        }
                        take(f)
                        Haptics.play(context, Haptic.CONFIRM)
                        onUsed()
                    }
                }) { Text("Use it") }
            }
        }
    }
}
