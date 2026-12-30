package io.github.stephenjoy98.medicrx.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.medicrx.R
import io.github.stephenjoy98.medicrx.store.Pictures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A picture from the phone, decoded in the background and cropped to fill; a quiet placeholder until then. */
@Composable
fun MedImage(
    file: File?,
    modifier: Modifier = Modifier,
    targetPx: Int = 600,
    contentScale: ContentScale = ContentScale.Crop,
    @DrawableRes placeholder: Int = R.drawable.ic_medication,
) {
    val bitmap by produceState<ImageBitmap?>(null, file?.path, file?.lastModified(), targetPx) {
        value = file?.let { f -> withContext(Dispatchers.IO) { Pictures.load(f, targetPx)?.asImageBitmap() } }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) {
            Image(b, null, Modifier.matchParentSize(), contentScale = contentScale)
        } else {
            MaterialIcon(placeholder, null, Modifier.size(32.dp), MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
        }
    }
}
