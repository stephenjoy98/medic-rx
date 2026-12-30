package io.github.stephenjoy98.medicrx.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.github.stephenjoy98.common.ui.AppSheet
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.common.crop.CropShape
import io.github.stephenjoy98.common.crop.CropWords
import io.github.stephenjoy98.common.crop.PictureCropSheet
import io.github.stephenjoy98.medicrx.store.Pictures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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

    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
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

/**
 * Shows [picture] in a square to pinch and drag; "Use it" makes the square the draft's picture (or whatever [take] does with it), then calls [onUsed]. It can be
 * made smaller than the square too, on white, so all of a long box fits. The sheet itself is [PictureCropSheet].
 */
@Composable
fun CropSheet(picture: Bitmap, source: String?, onDismiss: () -> Unit, take: (File) -> Unit = { f -> Drafts.edit { copy(picture = f) } }, onUsed: () -> Unit) {
    val context = LocalContext.current
    var file by remember(picture) { mutableStateOf<File?>(null) }
    PictureCropSheet(
        picture, onDismiss, source = source, shape = CropShape.Square, words = CropWords(hint = "Pinch and drag to fit it in the square"),
        onUse = { out -> file = draftFile(context, "square").also { f -> f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) } }; out.recycle() },
        onDone = { file?.let(take); onUsed() },
    )
}
