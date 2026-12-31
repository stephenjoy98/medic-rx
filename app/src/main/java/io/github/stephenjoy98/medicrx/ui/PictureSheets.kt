package io.github.stephenjoy98.medicrx.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import io.github.stephenjoy98.common.crop.CropWords
import io.github.stephenjoy98.common.pictures.FindPicturePage
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.medicrx.R
import java.io.File
import io.github.stephenjoy98.common.pictures.PictureSheet as SharedPictureSheet

/** A new file for a draft's picture; Meds copies it when the package is saved, and the folder is emptied at the next start. */
fun draftFile(context: Context, name: String): File = File(File(context.cacheDir, "drafts").apply { mkdirs() }, "$name-${System.nanoTime()}.jpg")

/** The words in the picker: a package's picture is a square. */
val SQUARE = CropWords(hint = "Pinch and drag to fit it in the square")

/** Keeps the picture that came out of app-common's picker: [save] writes it, on its background thread, and [used] hands the file on afterwards. */
class Fitted(private val context: Context) {
    @Volatile private var file: File? = null
    fun save(picture: Bitmap) {
        file = draftFile(context, "square").also { f -> f.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        picture.recycle()
    }
    fun used(take: (File) -> Unit) { file?.let(take); file = null }
}

@Composable
fun rememberFitted(): Fitted { val context = LocalContext.current; return remember { Fitted(context) } }

/** "Picture of …": the ways to give the draft a picture, or take it away. [open] goes to the pages for icons and Google Images. The sheet is app-common's. */
@Composable
fun PictureSheet(draft: Draft, onDismiss: () -> Unit, open: (Page) -> Unit) {
    val fitted = rememberFitted()
    SharedPictureSheet(
        title = if (draft.name.isBlank()) "Picture" else "Picture of ${draft.name.trim()}",
        onDismiss = onDismiss,
        onUse = fitted::save,
        onDone = { fitted.used { f -> Drafts.edit { copy(picture = f) } } },
        line = "Only for you to tell packages apart in the list",
        onSearch = { open(Page.FindPicture) },
        searchOff = if (draft.name.isBlank()) "Type its name first" else null,
        photoNote = "Of your own box",
        more = listOf { SettingRow(R.drawable.ic_palette, "Use an icon", "12 kinds, in any colour", chevron = true, onClick = { onDismiss(); open(Page.Icon) }) },
        onRemove = if (draft.picture == null) null else ({ Drafts.edit { copy(picture = null) } }),
        words = SQUARE,
    )
}

/** "Find on Google Images", app-common's page: Google gets the draft's name and size and nothing else, and only when this page is opened. */
@Composable
fun FindPictureScreen(onBack: () -> Unit) {
    val query = remember { Drafts.current.value?.let { d -> listOfNotNull(d.name.trim(), d.sizeValue?.let { "${d.size} ${d.unit}" }).joinToString(" ") } }
    if (query == null) { LaunchedEffect(Unit) { onBack() }; return }
    val fitted = rememberFitted()
    FindPicturePage(query, onBack, onUse = fitted::save, onDone = { fitted.used { f -> Drafts.edit { copy(picture = f) } } }, words = SQUARE)
}
