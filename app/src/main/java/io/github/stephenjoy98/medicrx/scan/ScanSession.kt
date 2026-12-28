package io.github.stephenjoy98.medicrx.scan

import android.content.Context
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.Haptics
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.lookup.Answer
import io.github.stephenjoy98.medicrx.lookup.DrugInfo
import io.github.stephenjoy98.medicrx.lookup.HealthCanada
import io.github.stephenjoy98.medicrx.lookup.Lookups
import io.github.stephenjoy98.medicrx.lookup.ProductInfo
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.store.Pictures
import io.github.stephenjoy98.medicrx.ui.Draft
import io.github.stephenjoy98.medicrx.ui.From
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Which side of the package the camera looks for. */
enum class ScanStep { BARCODE, DATE }

/** What the camera looks for once the barcode is read, and what to point it at. */
enum class Look(val hint: String) {
    EXPIRY("Now the side with the expiry date"), SIZE("Now the side that says how many"), DIN("Now the side with the DIN"), LOT("Now the lot number")
}

/** All that's known so far about the package in front of the camera. */
data class ScanState(
    val step: ScanStep = ScanStep.BARCODE,
    val gtin: String? = null,
    /** A pharmacy's or shop's own label: nothing of it is kept. */
    val privateLabel: Boolean = false,
    /** The newest package here with the same number; its checked details are used before asking anyone. */
    val known: MedPackage? = null,
    val product: ProductInfo? = null,
    val picture: File? = null,
    val lookingUp: Boolean = false,
    /** Why the barcode's name isn't here: not known, no connection, or looking up is off. */
    val productNote: String? = null,
    val din: String? = null,
    val drug: DrugInfo? = null,
    val lookingUpDin: Boolean = false,
    val dinNote: String? = null,
    val expiry: LocalDate? = null,
    val expiryText: String? = null,
    val lot: String? = null,
    /** [lot] came in the barcode, so nobody had to be asked. */
    val lotFromBarcode: Boolean = false,
    /** What may be the lot, with how it's printed; it's only [lot] once the person says so. */
    val lotAsk: Pair<String, String>? = null,
    /** What the person said isn't the lot: not asked about again. */
    val notLot: Set<String> = emptySet(),
    /** How many the box says there are, with their unit. */
    val size: Pair<Double, String>? = null,
) {
    /** The earlier package, if it has the same barcode: then it's the same size too. A DIN is the medicine, not the package. */
    val twin: MedPackage? get() = known?.takeIf { gtin != null && it.upc == gtin }

    /** What's still to be read off the box, in the order it's asked for. */
    val missing: List<Look> get() = Look.entries.filter {
        when (it) { Look.EXPIRY -> expiry == null; Look.SIZE -> size == null && twin == null; Look.DIN -> din == null; Look.LOT -> lot == null }
    }
    val name: String? get() = known?.name ?: product?.title ?: drug?.brand
}

/** One go at scanning a package, from its barcode to the draft that's checked. */
object ScanSession {
    val state = MutableStateFlow(ScanState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var dinJob: Job? = null

    /** The last reading of the label: only what's read the same twice in a row counts, as a single frame can be blurred. */
    private var lastLabel = Label()

    fun reset() {
        scope.coroutineContext.cancelChildren()
        lastLabel = Label()
        state.value = ScanState()
    }

    /** A barcode the camera sees. The first good one is taken; the rest are ignored until [reset] or [rescan]. */
    fun onBarcode(context: Context, kind: Symbology, raw: String) {
        val s = state.value
        if (s.step != ScanStep.BARCODE || s.gtin != null || s.privateLabel) return
        when (val code = Codes.read(kind, raw)) {
            null -> {}
            Code.Private -> { state.update { it.copy(privateLabel = true) }; Haptics.play(context, Haptic.WARNING) }
            is Code.Product -> {
                Haptics.play(context, Haptic.CONFIRM)
                val known = Meds.known(code.gtin).firstOrNull()
                state.update { it.copy(gtin = code.gtin, known = known, expiry = code.expiry, expiryText = null, lot = code.lot, lotFromBarcode = code.lot != null, din = it.din ?: known?.din?.ifEmpty { null }) }
                if (known == null) lookUp(context.applicationContext, code.gtin)
            }
        }
    }

    /** Back to looking for a barcode. */
    fun rescan() = reset()

    private fun lookUp(context: Context, gtin: String) {
        if (!Prefs.lookUp.value) { state.update { it.copy(productNote = "Looking up is off in Settings. Type its name on the next page.") }; return }
        state.update { it.copy(lookingUp = true) }
        scope.launch {
            val answer = Lookups.products.byGtin(gtin)
            state.update {
                when (answer) {
                    is Answer.Found -> it.copy(lookingUp = false, product = answer.value)
                    Answer.Unknown -> it.copy(lookingUp = false, productNote = "${Lookups.products.name} doesn't know this one. The DIN on the box says what it is.")
                    is Answer.Failed -> it.copy(lookingUp = false, productNote = "${Lookups.products.name}: ${answer.why.replaceFirstChar(Char::lowercase)}. You can go on without it.")
                }
            }
            if (answer is Answer.Found) fetchPicture(context, answer.value.images)?.let { f -> state.update { it.copy(picture = f) } }
        }
    }

    /** The first of the product's pictures that can be had; they're on shops' sites, where some are gone. */
    private suspend fun fetchPicture(context: Context, urls: List<String>): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "drafts").apply { mkdirs() }
        urls.take(4).firstNotNullOfOrNull { url ->
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 5_000
                c.readTimeout = 8_000
                val bytes = try {
                    if (c.responseCode != 200 || c.contentLengthLong > MAX_PICTURE) null else c.inputStream.use { it.readNBytesCompat(MAX_PICTURE) }
                } finally { c.disconnect() }
                val f = File(dir, "picture-${System.nanoTime()}.jpg")
                if (bytes != null && Pictures.saveJpeg({ ByteArrayInputStream(bytes) }, f, maxSide = 800)) f else null
            }.getOrNull()
        }
    }

    /** Words the camera read. */
    fun onText(context: Context, text: String) {
        val s = state.value
        if (s.step != ScanStep.DATE) return
        val now = LabelText.read(text)
        val before = lastLabel
        lastLabel = now
        val expiry = now.expiry?.takeIf { it == before.expiry && s.expiry == null }
        val ask = now.lot?.takeIf { it == before.lot && s.lot == null && s.lotAsk == null && it !in s.notLot }?.let { it to now.lotText.orEmpty() }
        val din = now.din?.takeIf { it == before.din && s.din == null }
        val size = now.size?.takeIf { it == before.size && s.size == null }
        if (expiry == null && ask == null && din == null && size == null) return
        state.update { it.copy(expiry = expiry ?: it.expiry, expiryText = if (expiry != null) now.expiryText else it.expiryText, lotAsk = ask ?: it.lotAsk, size = size ?: it.size) }
        Haptics.play(context, if (expiry != null || ask != null) Haptic.CONFIRM else Haptic.TAP)
        if (din != null) onDin(din)
    }

    /** The answer to "Is this the lot number?" */
    fun onLot(yes: Boolean) = state.update { s ->
        val (value, _) = s.lotAsk ?: return@update s
        if (yes) s.copy(lot = value, lotAsk = null) else s.copy(lotAsk = null, notLot = s.notLot + value)
    }

    /** A DIN, read or typed: asks Health Canada, unless a package here has it already. */
    fun onDin(din: String) {
        dinJob?.cancel()
        val known = Meds.knownDin(din)
        state.update { it.copy(din = din, drug = null, dinNote = null, known = it.known ?: known) }
        if (!Prefs.lookUp.value) { state.update { it.copy(dinNote = "Looking up is off in Settings") }; return }
        state.update { it.copy(lookingUpDin = true) }
        dinJob = scope.launch {
            val answer = HealthCanada.byDin(din)
            state.update {
                when (answer) {
                    is Answer.Found -> it.copy(lookingUpDin = false, drug = answer.value)
                    Answer.Unknown -> it.copy(lookingUpDin = false, dinNote = "Health Canada doesn't know this DIN")
                    is Answer.Failed -> it.copy(lookingUpDin = false, dinNote = "Health Canada: ${answer.why.replaceFirstChar(Char::lowercase)}")
                }
            }
        }
    }

    /** Takes another look for the date. */
    fun forgetDate() { lastLabel = Label(); state.update { it.copy(expiry = null, expiryText = null) } }

    fun toDate() { lastLabel = Label(); state.update { it.copy(step = ScanStep.DATE, privateLabel = false) } }

    /** What was found, ready to be checked, each value with where it's from. */
    fun draft(): Draft {
        val s = state.value
        val k = s.known
        val from = mutableMapOf<From, String>()
        fun <T> pick(field: From, vararg options: Pair<T?, String>): T? = options.firstOrNull { it.first != null }?.also { from[field] = it.second }?.first
        fun String?.some() = this?.ifBlank { null }
        val name = pick(From.NAME, k?.name to EARLIER, s.product?.title to BARCODE, s.drug?.brand.some() to CANADA)
        val ingredients = pick(From.INGREDIENTS, s.drug?.ingredients?.ifEmpty { null } to CANADA, k?.ingredients?.ifEmpty { null } to EARLIER)
        val twin = s.twin
        val size = pick(From.SIZE, s.size?.first to BOX, twin?.size to EARLIER, s.product?.size to BARCODE)
        if (s.expiry != null) from[From.EXPIRY] = s.expiryText?.let { "Read from the box: $it" } ?: BARCODE
        val shown = size?.let(Amounts::show).orEmpty()
        return Draft(
            scanned = true, name = name.orEmpty(), ingredients = ingredients.orEmpty(), din = s.din.orEmpty(),
            upc = s.gtin.orEmpty(), lot = s.lot ?: s.lotAsk?.first.orEmpty(), lotAsk = s.lotAsk?.second, expiry = s.expiry, size = shown, left = shown,
            unit = s.size?.second ?: twin?.unit ?: s.product?.unit ?: k?.unit ?: Amounts.UNITS.first(),
            lowAt = twin?.let { Amounts.show(it.lowAt) } ?: Prefs.usualLow.value,
            picture = s.picture ?: k?.let(Meds::picture),
            askDin = s.din != null && s.drug == null && ingredients == null && Prefs.lookUp.value, from = from,
        )
    }

    private const val BOX = "Read from the box"
    private const val BARCODE = "From the barcode"
    private const val CANADA = "Health Canada"
    private const val EARLIER = "From your other package"
    private const val MAX_PICTURE = 6_000_000
}

/** Up to [max] bytes; InputStream.readNBytes needs Android 13. */
private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(16_384)
    while (true) {
        val n = read(buf)
        if (n < 0) return out.toByteArray()
        out.write(buf, 0, n)
        if (out.size() > max) return null
    }
}
