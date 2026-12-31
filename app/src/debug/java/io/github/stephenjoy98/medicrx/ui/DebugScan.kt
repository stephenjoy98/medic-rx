package io.github.stephenjoy98.medicrx.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import io.github.stephenjoy98.medicrx.cloud.SharedList
import io.github.stephenjoy98.medicrx.cloud.TestFirebase
import io.github.stephenjoy98.medicrx.lookup.HealthCanada
import io.github.stephenjoy98.medicrx.remind.Reminders
import io.github.stephenjoy98.medicrx.scan.InView
import io.github.stephenjoy98.medicrx.scan.ScanSession
import io.github.stephenjoy98.medicrx.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * Debug builds only, for tools/emulator-smoke.sh, as an emulator has nothing to point a camera at: `--es scan_image <name>`
 * reads a picture in the app's files with the same readers as the camera's frames, a few times (`--ei scan_times <n>`), as several frames must agree.
 * `--ez remind true` runs the daily check now, and `--es drug_api <url>` asks tools/fake_health_canada.py instead of Health Canada;
 * `--es image_search <url>` searches pictures there instead of on Google, and
 * `--es releases <url>` looks for updates there instead of on GitHub, and
 * `--ez no_list true` leaves the shared product list out, and
 * `--ez sign_in true` signs in to the test's own Firebase (see [TestFirebase]).
 */
object DebugScan {
    fun handle(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (intent.getBooleanExtra("remind", false)) CoroutineScope(Dispatchers.IO).launch { Reminders.checkAll(app) }
        if (intent.getBooleanExtra("sign_in", false)) CoroutineScope(Dispatchers.IO).launch { runCatching { TestFirebase.signIn() }.onFailure { Log.w("DebugScan", "sign-in: $it") } }
        if (intent.getBooleanExtra("no_list", false)) SharedList.off = true
        intent.getStringExtra("drug_api")?.let { HealthCanada.api = it }
        intent.getStringExtra("image_search")?.let { ImageSearch.api = it }
        intent.getStringExtra("releases")?.let { Updater.releases = it }
        val name = intent.getStringExtra("scan_image") ?: return
        val read = BitmapFactory.decodeFile(File(app.filesDir, name).path)
        if (read == null) { Log.w("DebugScan", "No picture $name"); return }
        // Shown on one as tall as a phone's picture, so all of it is in view with the boxes on it. It's read as it is.
        val tall = maxOf(read.height, read.width * 5 / 4)
        val top = (tall - read.height) * 0.58f
        shownInstead.value = Bitmap.createBitmap(read.width, tall, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).apply { drawColor(Color.rgb(58, 52, 46)); drawBitmap(read, 0f, top, null) }
        }
        fun onTall(y: Float) = (y * read.height + top) / tall
        fun place(v: InView) = InView(read.width / tall.toFloat(), v.seen.mapValues { (_, p) -> p.copy(top = onTall(p.top), bottom = onTall(p.bottom)) })
        val readers = Readers()
        fun again(n: Int) {
            // A lot takes more pictures than the rest. With that and the date found there's no need for more, and an emulator takes 5 seconds for each.
            val got = ScanSession.state.value.let { (it.lot != null || it.lotAsk != null) && (it.expiry != null || it.expiryAsk != null) }
            if (n == 0 || n <= 3 && got) { Log.i("DebugScan", "$name: ${ScanSession.state.value}"); readers.close() }
            else readers.read(app, InputImage.fromBitmap(read, 0), { read }, { Log.i("DebugScan", "$name reads: ${it.replace("\n", " | ")}") }, ::place) { again(n - 1) }
        }
        // Something that can't be read is given up on at the sixth picture; fewer show what comes before that.
        again(intent.getIntExtra("scan_times", 6))
    }
}
