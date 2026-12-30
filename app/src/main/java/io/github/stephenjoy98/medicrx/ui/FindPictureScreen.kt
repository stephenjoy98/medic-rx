package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.common.ui.BackButton
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.stephenjoy98.common.haptics.*
import io.github.stephenjoy98.medicrx.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max

/** Where pictures are searched. The smoke test points it at a page of its own. */
object ImageSearch {
    @Volatile var api = "https://www.google.com/search?tbm=isch&q="
    fun url(query: String) = api + Uri.encode(query)
}

private class WebPicture(val bitmap: Bitmap, val source: String)

private const val MAX_DOWNLOAD = 25 * 1024 * 1024
private const val MAX_SIDE = 1440

/**
 * "Find on Google Images": the search for the draft's name, in the app. Press and hold a picture to fit it in the square and make
 * it the draft's (as Mycopi's Find online). Google gets the product's name and nothing else, and only when this page is opened.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FindPictureScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val query = remember { Drafts.current.value?.let { d -> listOfNotNull(d.name.trim(), d.sizeValue?.let { "${d.size} ${d.unit}" }).joinToString(" ") } }
    if (query == null) { LaunchedEffect(Unit) { onBack() }; return }
    var web by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<WebPicture?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun use(src: String?, pageUrl: String?) {
        if (src.isNullOrBlank() || loading) return
        Haptics.play(context, Haptic.LONG_PRESS)
        loading = true
        error = null
        scope.launch {
            val got = withContext(Dispatchers.IO) { runCatching { download(context, src, pageUrl) } }
            loading = false
            got.onSuccess { picked = it }.onFailure { error = "Couldn't get that picture. Open it first, or try another one."; Haptics.play(context, Haptic.REJECT) }
        }
    }
    BackHandler(enabled = canGoBack) { web?.goBack() }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Find on Google Images") }, navigationIcon = { BackButton(onBack) }, actions = {
            TipIconButton(R.drawable.ic_open_in_new, "Open in your browser", { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web?.url ?: ImageSearch.url(query)))) } })
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 12.dp)) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (loading) { IndeterminateHaptics(); CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }
                    else MaterialIcon(R.drawable.ic_touch_app, null, Modifier.size(22.dp))
                    Text(if (loading) "Getting the picture…" else error ?: "Press and hold the picture you want", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
            // Always there, so the page doesn't jump when it goes.
            Box(Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.Center) {
                ProgressHaptics(if (progress in 1..99) progress / 100f else null)
                if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) { canGoBack = view.canGoBack() }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                        }
                        setOnLongClickListener {
                            val hit = hitTestResult
                            when (hit.type) {
                                WebView.HitTestResult.IMAGE_TYPE -> { use(hit.extra, url); true }
                                // An image inside a link: ask for the image itself, not the link.
                                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                                    requestImageRef(Handler(Looper.getMainLooper()) { m -> use(m.data.getString("src") ?: hit.extra, url); true }.obtainMessage())
                                    true
                                }
                                else -> false
                            }
                        }
                        loadUrl(ImageSearch.url(query))
                        web = this
                    }
                },
                onRelease = { web = null; it.destroy() },
            )
        }
    }
    picked?.let { p -> CropSheet(p.bitmap, p.source, onDismiss = { picked = null }) { picked = null; onBack() } }
}

/** Downloads [src] (an http(s) or data: address) and decodes it, at most about [MAX_SIDE] px. */
private fun download(context: Context, src: String, pageUrl: String?): WebPicture {
    val bytes: ByteArray
    val source: String
    if (src.startsWith("data:")) {
        val comma = src.indexOf(',')
        require(comma > 0) { "not a picture" }
        bytes = if (src.substring(5, comma).endsWith(";base64")) Base64.decode(src.substring(comma + 1), Base64.DEFAULT) else Uri.decode(src.substring(comma + 1)).toByteArray()
        source = host(pageUrl)
    } else {
        val c = URL(src).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        // The same as the page itself would send: some sites give their pictures to nobody else.
        c.setRequestProperty("User-Agent", WebSettings.getDefaultUserAgent(context))
        CookieManager.getInstance().getCookie(src)?.let { c.setRequestProperty("Cookie", it) }
        pageUrl?.let { c.setRequestProperty("Referer", it) }
        try {
            if (c.responseCode !in 200..299) error("the site answered ${c.responseCode}")
            val out = ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_DOWNLOAD) error("too large")
                }
            }
            bytes = out.toByteArray()
        } finally { c.disconnect() }
        source = host(src)
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "not a picture" }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("not a picture")
    return WebPicture(bmp, source)
}

private fun host(url: String?) = url?.let { Uri.parse(it).host }?.removePrefix("www.") ?: "the web"
