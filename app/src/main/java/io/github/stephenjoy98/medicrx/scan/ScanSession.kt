package io.github.stephenjoy98.medicrx.scan

import android.content.Context
import io.github.stephenjoy98.common.localization.Dates
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.Haptics
import io.github.stephenjoy98.medicrx.cloud.Listed
import io.github.stephenjoy98.medicrx.cloud.SharedList
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.lookup.Answer
import io.github.stephenjoy98.medicrx.lookup.DrugInfo
import io.github.stephenjoy98.medicrx.lookup.Facts
import io.github.stephenjoy98.medicrx.lookup.HealthCanada
import io.github.stephenjoy98.medicrx.lookup.Lookups
import io.github.stephenjoy98.medicrx.lookup.ProductInfo
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.store.Pictures
import io.github.stephenjoy98.medicrx.ui.Draft
import io.github.stephenjoy98.medicrx.ui.EachBox
import io.github.stephenjoy98.medicrx.ui.From
import io.github.stephenjoy98.medicrx.ui.NO_DAY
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
enum class ScanStep {
    BARCODE,
    /** Every other code on the box, for a product the shared list doesn't have yet. */
    CODES,
    DATE,
    /** Only a barcode number, for a page that wants one: nothing is looked up. */
    ONE,
}

/** A code found on the box and what it held. [ask] is a product number that may be this product's: only [taken] if the person says so. */
data class BoxCode(val key: String, val title: String, val held: String, val useful: Boolean, val ask: String? = null, val taken: Boolean = false)

/** What the camera looks for once the barcode is read, in this order; [step] 1, 2 or 3 is when, as a lot and date are printed together. */
enum class Look(val step: Int, val failed: String) {
    DIN(1, "The DIN can't be read"), LOT(2, "The lot can't be read"), EXPIRY(2, "The expiry date can't be read"), SIZE(3, "The quantity can't be read")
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
    val listed: Listed? = null,
    /** The shared list was asked and doesn't have it. */
    val first: Boolean = false,
    val codes: List<BoxCode> = emptyList(),
    /** Other numbers this product has. */
    val otherGtins: Set<String> = emptySet(),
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
    /** The person corrected what the camera read. */
    val lotTyped: Boolean = false,
    /** What may be the lot, with how it's printed; it's only [lot] once the person says so. */
    val lotAsk: Pair<String, String>? = null,
    /** The only date in view, printed away from its "EXP": it's only [expiry] once the person says so. */
    val expiryAsk: Pair<LocalDate, String>? = null,
    /** [expiryAsk] is the later of two dates that have pictures beside them in place of words. */
    val laterOfTwo: Boolean = false,
    /** What the person said isn't the expiry date. */
    val notExpiry: Set<LocalDate> = emptySet(),
    /** What the person said isn't the lot: not asked about again. */
    val notLot: Set<String> = emptySet(),
    /** How many the box says there are, with their unit. */
    val size: Pair<Double, String>? = null,
    /** What each of them holds, when the box says so: "3 mL". */
    val each: String? = null,
    /** How many the barcode says there are. Medical devices do; for a medicine it can mean how many bottles, so it's not used with a DIN. */
    val counted: Int? = null,
    /** How far apart the directions say two are, and the most in 24 hours: nothing until the person says so. */
    val apartAsk: Apart? = null,
    val mostRead: Pair<Double, String>? = null,
    /** The person answered [apartAsk]: with [apart] hours and [most], or with neither. */
    val apartDone: Boolean = false,
    val apart: Double = 0.0,
    val most: Pair<Double, String>? = null,
    val directions: String = "",
    /** The person picked [expiry] in the calendar; true when the box has no day. */
    val picked: Boolean? = null,
    /** What the last picture showed. */
    val view: InView? = null,
    /** In view for [ScanSession.PATIENCE] and still not read. */
    val failed: Set<Look> = emptySet(),
    /** The steps the person left out: no DIN on the box, or nothing that can be read. */
    val skipped: Set<Int> = emptySet(),
    /** Scanning to use some of a package that's here, not to add one. */
    val using: Boolean = false,
    /** How many boxes with this barcode are being added, and those that are done. The date and lot above are the next one's. */
    val boxes: Int = 1,
    val read: List<EachBox> = emptyList(),
    /** The box that's done is still in view: nothing is read until it's gone, or it would count as the next one. */
    val aside: Boolean = false,
    /** The box (from 0) with the same lot and date as this one: maybe it is that one again. */
    val again: Int? = null,
) {
    val several get() = boxes > 1
    val allRead get() = several && read.size >= boxes

    /** The box in [read] that expires before all the others, or null. */
    val sooner: Int? get() = read.mapNotNull { it.expiry }.minOrNull()?.let { first -> read.indices.filter { read[it].expiry == first }.singleOrNull() }?.takeIf { read.size > 1 }

    /** The earlier package, if it has the same barcode: then it's the same size too. A DIN is the medicine, not the package. */
    val twin: MedPackage? get() = known?.takeIf { gtin != null && it.hasCode(gtin) }

    /** [counted] with its unit, unless there's something better. */
    val count: Pair<Double, String>? get() = counted?.takeIf { din == null && size == null && listed?.facts?.size == null && product?.size == null && twin == null }?.let { it.toDouble() to Amounts.unitOf(name.orEmpty()) }

    /** What's still to be read off the box, in the order it's asked for. */
    val missing: List<Look> get() = Look.entries.filter {
        when (it) { Look.EXPIRY -> expiry == null; Look.SIZE -> size == null && count == null && twin == null && listed?.facts?.size == null; Look.DIN -> din == null; Look.LOT -> lot == null }
    }
    /** The step the scan is at: 1 to 3, or null when there's nothing left to look for. */
    val at: Int? get() = if (read.isNotEmpty()) 2.takeIf { !allRead && (expiry == null || lot == null) } else missing.map { it.step }.filter { it !in skipped }.minOrNull()

    /** Every box for the page where they're checked: also what's read of the one in front of the camera, and the ones that weren't read at all. */
    fun forCheck(): List<EachBox> {
        if (!several) return emptyList()
        val now = EachBox(expiry, (lot ?: lotAsk?.first).orEmpty(), expiryText).takeIf { !allRead && (it.expiry != null || it.lot.isNotEmpty()) }
        return (read + listOfNotNull(now)).let { l -> l + List(boxes - l.size) { EachBox() } }
    }

    val name: String? get() = known?.name ?: listed?.facts?.name ?: product?.title ?: drug?.brand
}

/** One go at scanning a package, from its barcode to the draft that's checked. */
object ScanSession {
    val state = MutableStateFlow(ScanState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var dinJob: Job? = null

    /** The last reading of the label: only what's read the same twice in a row counts, as a single frame can be blurred. */
    private var lastLabel = Label()

    /** How often each lot was read. A picture counts for 1, shared by the ways it was read. */
    private val lots = LotVote()

    /** What [StampRows] found in the last picture it read, how many it has read, and every date it or the text reader saw. */
    private var stamp = StampRows.Found()
    private var stamps = 0
    private val stampDates = mutableSetOf<LocalDate>()
    private val textDates = mutableMapOf<LocalDate, String>()
    /** The lots the text reader saw, for the one thing it knows better: an O from a zero. */
    private val textLots = mutableSetOf<String>()

    /** Goes up when what was read is forgotten: a stamp still being read then is of no use any more. */
    var round = 0
        private set

    /** Whether there's a [StampRows] to wait for. */
    var hasStamps = false

    /** For how long each thing has been in view without being read, in ms, and when the last picture came. */
    private val tried = mutableMapOf<Look, Long>()
    private var last = 0L

    /** How long to try before saying that something can't be read, in ms. */
    const val PATIENCE = 6000L

    /** For how long a box that's done has to be out of view, in ms. */
    private const val GONE = 600L

    /** As many boxes as can be added in one go. */
    const val MOST = 20

    fun reset() {
        scope.coroutineContext.cancelChildren()
        forgetLabel()
        state.value = ScanState()
    }

    /** For how long the last box has been out of view, and how long it's been waited for, in ms. */
    private var gone = 0L
    private var waited = 0L

    /** In how many pictures there was a Data Matrix without a product number, and nothing better. */
    private var unknown = 0

    /**
     * Every barcode in one picture. A box can have several, Data Matrix codes too: one that isn't a product's never ends the search, and
     * after the product's own, the others are still looked at for a date and lot.
     */
    fun onBarcodes(context: Context, found: List<Pair<Symbology, String>>) {
        val last = state.value.read.lastOrNull()
        if (state.value.allRead) return
        if (state.value.aside && last != null) {
            val dated = found.mapNotNull { (kind, raw) -> Codes.read(kind, raw) as? Code.Product }.filter { it.expiry != null || it.lot != null }
            // The code of the last box keeps it in view; one with another date or lot is the next box.
            if (dated.any { it.expiry == last.expiry && it.lot.orEmpty() == last.lot }) gone = 0
            if (dated.none { it.expiry != null && it.expiry != last.expiry || it.lot != null && it.lot != last.lot }) return
            state.update { it.copy(aside = false) }
        }
        for ((kind, raw) in found.sortedBy { (kind, raw) -> Codes.read(kind, raw) !is Code.Product }) onBarcode(context, kind, raw)
    }

    private fun onBarcode(context: Context, kind: Symbology, raw: String) {
        val s = state.value
        if (s.step == ScanStep.CODES) return onCode(context, kind, raw)
        if (s.gtin != null && (s.step == ScanStep.BARCODE || s.step == ScanStep.DATE)) return onMore(context, kind, raw)
        if (s.step != ScanStep.BARCODE && s.step != ScanStep.ONE) return
        // On most boxes a QR code is a website, and a carton's code isn't the one to look up.
        if (kind == Symbology.QR || kind == Symbology.ITF || s.gtin != null) return
        when (val code = Codes.read(kind, raw)) {
            null -> {}
            Code.Private -> {
                // Makers print a Data Matrix of their own beside the barcode, so that one is given a second or so to be found.
                // Devices have long barcodes too, for the maker's own number and the lot, so those get a few pictures.
                unknown += if (kind == Symbology.DATA_MATRIX) 1 else 4
                if (s.privateLabel || unknown < 12) return
                state.update { it.copy(privateLabel = true) }
                Haptics.play(context, Haptic.WARNING)
            }
            is Code.Product -> {
                Haptics.play(context, Haptic.CONFIRM)
                if (s.step == ScanStep.ONE) { state.update { it.copy(gtin = code.gtin) }; return }
                if (s.using) { state.update { it.copy(gtin = code.gtin, privateLabel = false, expiry = code.expiry, lot = code.lot) }; return }
                val known = Meds.known(code.gtin).firstOrNull()
                state.update { it.copy(gtin = code.gtin, privateLabel = false, known = known, counted = code.count, notExpiry = setOfNotNull(code.made), expiry = code.expiry, expiryText = null, lot = code.lot, lotFromBarcode = code.lot != null, din = it.din ?: known?.din?.ifEmpty { null }) }
                if (known == null) lookUp(context.applicationContext, code.gtin)
            }
        }
    }

    /** One more code, seen in passing: only the same product's date and lot are taken from it, and nothing is said about the rest. */
    private fun onMore(context: Context, kind: Symbology, raw: String) {
        val s = state.value
        val code = Codes.read(kind, raw) as? Code.Product ?: return
        if (code.gtin != s.gtin && !Codes.sameItem(s.gtin.orEmpty(), code.gtin)) return
        val expiry = code.expiry.takeIf { s.expiry == null }
        val lot = code.lot.takeIf { s.lot == null }
        if (code.count != null && s.counted == null || code.made != null && code.made !in s.notExpiry) state.update { it.copy(counted = it.counted ?: code.count, notExpiry = it.notExpiry + setOfNotNull(code.made), expiryAsk = it.expiryAsk?.takeIf { (d) -> d != code.made }) }
        if (expiry == null && lot == null) return
        state.update { it.copy(expiry = expiry ?: it.expiry, expiryAsk = if (expiry != null) null else it.expiryAsk, lot = lot ?: it.lot, lotAsk = if (lot != null) null else it.lotAsk, lotFromBarcode = it.lotFromBarcode || lot != null) }
        Haptics.play(context, Haptic.CONFIRM)
    }

    /** Another code on the same box: its date and lot are used if it's for this product, and it's said what it held. */
    private fun onCode(context: Context, kind: Symbology, raw: String) {
        val s = state.value
        val gtin = s.gtin ?: return
        val label = when (kind) { Symbology.DATA_MATRIX -> "Data Matrix"; Symbology.QR -> "QR code"; Symbology.CODE_128 -> "Long barcode"; Symbology.ITF -> "Carton barcode"; else -> "Barcode" }
        val found = when (val code = Codes.read(kind, raw)) {
            null -> return
            // A private code's content isn't kept, not even to know it again, so there's one line for each kind.
            Code.Private -> Codes.site(raw).takeIf { kind == Symbology.QR }?.let { BoxCode("site:$it", "QR code: a website", "$it · not opened, nothing to use in it", false) }
                ?: BoxCode("private:$kind", label, "Not a product's number, so it isn't kept", false)
            is Code.Product -> {
                val dated = listOfNotNull(code.expiry?.let { "Expiry " + Dates.show(it) }, code.lot?.let { "Lot $it" }).joinToString(" · ")
                when {
                    code.gtin == gtin && dated.isEmpty() -> return
                    code.gtin == gtin || Codes.sameItem(gtin, code.gtin) -> {
                        state.update {
                            it.copy(
                                counted = it.counted ?: code.count, notExpiry = it.notExpiry + setOfNotNull(code.made), expiry = it.expiry ?: code.expiry, lot = it.lot ?: code.lot, lotFromBarcode = it.lotFromBarcode || (it.lot == null && code.lot != null),
                                otherGtins = if (code.gtin == gtin) it.otherGtins else it.otherGtins + code.gtin,
                            )
                        }
                        BoxCode(code.gtin + kind + dated, if (code.gtin == gtin) label else "Carton barcode", dated.ifEmpty { "The same product, so it's found by this one too" }, true)
                    }
                    // Another product's box may be in the picture, so its date isn't used either.
                    else -> BoxCode(code.gtin, "$label ${code.gtin}", "Another number. Switch it on if it's on this same box.", false, ask = code.gtin)
                }
            }
        }
        if (s.codes.any { it.key == found.key }) return
        state.update { it.copy(codes = it.codes + found) }
        Haptics.play(context, if (found.useful) Haptic.CONFIRM else Haptic.TAP)
    }

    /** The person says a code with another number is ([on]) or isn't on this box. */
    fun onAnother(code: BoxCode, on: Boolean) = state.update { s ->
        val n = code.ask ?: return@update s
        s.copy(codes = s.codes.map { if (it.key == code.key) it.copy(taken = on) else it }, otherGtins = if (on) s.otherGtins + n else s.otherGtins - n)
    }

    /** On to every other code on the box. */
    fun toCodes() = state.update {
        val main = BoxCode("main", "Barcode ${it.gtin}", listOfNotNull("Which product it is", it.expiry?.let { d -> "Expiry " + Dates.show(d) }, it.lot?.let { l -> "Lot $l" }).joinToString(" · "), true)
        it.copy(step = ScanStep.CODES, codes = it.codes.ifEmpty { listOf(main) })
    }

    /** For a page that only wants a barcode's number. */
    fun one() { reset(); state.update { it.copy(step = ScanStep.ONE) } }

    /** Back to looking for a barcode. */
    fun rescan() { val using = state.value.using; if (state.value.step == ScanStep.ONE) one() else { reset(); state.update { it.copy(using = using) } } }

    /** From here on the scanner looks for what was used ([using]), or for something to add. */
    fun mode(using: Boolean) { reset(); state.update { it.copy(using = using) } }

    /** What was scanned to use isn't here yet, so it's added instead: as if it had been scanned for that. */
    fun addInstead(context: Context) {
        val gtin = state.value.gtin ?: return
        state.update { it.copy(using = false) }
        lookUp(context.applicationContext, gtin)
    }

    /** How many boxes with this barcode there are to add. */
    fun boxes(n: Int) = state.update { it.copy(boxes = n.coerceIn(1, MOST)) }

    /**
     * On to the next box, with what was read of this one. When it's just like one before it, that's asked about first, unless the person [surely]
     * has another. [same] takes the last one's date and lot without reading them.
     */
    fun nextBox(context: Context, same: Boolean = false, surely: Boolean = false) {
        val s = state.value
        if (s.allRead) return
        val box = if (same) s.read.last() else EachBox(s.expiry, s.lot.orEmpty(), s.expiryText)
        val before = if (same || surely || box.expiry == null) -1 else s.read.indexOfFirst { it.expiry == box.expiry && it.lot == box.lot }
        if (before >= 0) { state.update { it.copy(again = before) }; Haptics.play(context, Haptic.WARNING); return }
        state.update { it.unread().copy(step = ScanStep.DATE, read = it.read + box, skipped = it.skipped - 2) }
        Haptics.play(context, if (state.value.allRead) Haptic.DONE else Haptic.CONFIRM)
    }

    /** It was the last box again, or one before it: on to another. */
    fun sameBox() = state.update { it.unread() }

    /** Without this box's date and lot, waiting for the next one to come into view. */
    private fun ScanState.unread(): ScanState {
        forgetLabel(); gone = 0; waited = 0
        return copy(expiry = null, expiryText = null, expiryAsk = null, laterOfTwo = false, picked = null, lot = null, lotAsk = null, lotFromBarcode = false, lotTyped = false, view = null, failed = emptySet(), again = null, aside = true)
    }

    private fun lookUp(context: Context, gtin: String) {
        if (!Prefs.lookUp.value) { state.update { it.copy(productNote = "Looking up is off in Settings. Type its name on the next page.") }; return }
        state.update { it.copy(lookingUp = true) }
        scope.launch {
            if (Facts.shareable(gtin) && SharedList.canAsk(context)) when (val a = SharedList.ask(gtin)) {
                is Answer.Found -> {
                    val l = a.value
                    state.update { it.copy(lookingUp = false, listed = l, din = it.din ?: l.facts.din.ifEmpty { null }, productNote = "From the MedicRx list. ${l.checkedBy} checked it against their box.") }
                    l.picture?.let { p -> keep(context, p)?.let { f -> state.update { it.copy(picture = f) } } }
                    return@launch
                }
                Answer.Unknown -> state.update { it.copy(first = true) }
                is Answer.Failed -> {}
            }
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

    /** The list's picture as a file for the draft. */
    private suspend fun keep(context: Context, jpeg: ByteArray): File? = withContext(Dispatchers.IO) {
        val f = File(File(context.cacheDir, "drafts").apply { mkdirs() }, "listed-${System.nanoTime()}.jpg")
        runCatching { if (Pictures.saveJpeg({ ByteArrayInputStream(jpeg) }, f, maxSide = 800)) f else null }.getOrNull()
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

    private fun forgetLabel() { lastLabel = Label(); lots.clear(); tried.clear(); unknown = 0; stamp = StampRows.Found(); stamps = 0; stampDates.clear(); textDates.clear(); textLots.clear(); round++ }

    /** The lot to ask about and how it's printed, once enough pictures agree ([LotVote]). */
    private fun vote(read: List<Label>): Pair<String, String>? =
        lots.add(read.map { it.lot })?.let { lot -> read.firstOrNull { it.lot == lot }?.let { lot to it.lotText.orEmpty() } }

    /** Words the camera read in one picture, in each way it was read: as it is, then with a stamp drawn anew. */
    fun onText(context: Context, texts: List<String>) {
        val s = state.value
        if (s.step != ScanStep.DATE || s.allRead) return
        val read = texts.map { LabelText.read(it) }
        if (s.aside) {
            // Another date is another box; a lot is misread too easily to tell by.
            if (read.none { it.expiry != null && it.expiry != s.read.lastOrNull()?.expiry }) return
            state.update { it.copy(aside = false) }
        }
        /** What all that found it agree on. */
        fun <T> same(of: (Label) -> T?): Label? = read.filter { of(it) != null }.let { l -> l.firstOrNull()?.takeIf { l.all { o -> of(o) == of(it) } } }
        val dated = same { it.expiry }
        val now = Label(dated?.expiry, dated?.expiryText, din = same { it.din }?.din, size = same { it.size }?.size, maybe = if (read.all { it.expiry == null }) same { it.maybe }?.maybe else null, later = read.any { it.later }, each = same { it.size }?.size?.let { n -> read.filter { it.size == n }.mapNotNull { it.each }.distinct().singleOrNull() }, apart = same { it.apart }?.apart, most = same { it.most }?.most)
        val before = lastLabel
        // Read twice the same is enough, also with a picture in between that showed nothing; not when the ways of reading it disagree.
        fun <T> kept(of: (Label) -> T?): T? = of(now) ?: if (read.any { of(it) != null }) null else of(before)
        lastLabel = Label(kept { it.expiry }, din = kept { it.din }, size = kept { it.size }, maybe = kept { it.maybe }, apart = kept { it.apart }, most = kept { it.most })
        read.forEach { l -> l.expiry?.let { textDates.putIfAbsent(it, l.expiryText.orEmpty()) }; l.maybe?.let { textDates.putIfAbsent(it.first, it.second) } }; read.mapNotNullTo(textLots) { it.lot }
        // A stamp is read by another reader too, which is slower. A date counts once that one has had a look and saw no other.
        val looked = !hasStamps || stamps > 0
        val twice = now.expiry?.takeIf { it == before.expiry && s.expiry == null && it !in s.notExpiry && looked && (stampDates - it).isEmpty() }
        // A date that has passed is asked about: a stamped 2028 is read as 2020 now and then.
        val passed = twice?.takeIf { it < LocalDate.now() }
        val expiry = twice.takeIf { passed == null }
        val ask = if (s.lot == null && s.lotAsk == null) vote(read.map { if (it.lot in s.notLot) it.copy(lot = null) else it })?.takeIf { looked && (stamp.lot == null || stamps > 4) } else null
        val maybe = (passed?.let { it to now.expiryText.orEmpty() } ?: now.maybe?.takeIf { it.first == before.maybe?.first })?.takeIf { s.expiry == null && s.expiryAsk == null && it.first !in s.notExpiry }
        val din = now.din?.takeIf { it == before.din && s.din == null }
        val size = now.size?.takeIf { it == before.size && s.size == null }
        // Directions are only asked about once, and not when it's known already from another box of the same.
        val apart = now.apart?.takeIf { it == before.apart && s.apartAsk == null && !s.apartDone && s.known.let { k -> k == null || k.apart == 0.0 && k.most == 0.0 } }
        val most = now.most?.takeIf { it == before.most && s.mostRead == null && !s.apartDone }
        if (apart != null || most != null) { state.update { it.copy(apartAsk = apart ?: it.apartAsk, mostRead = most ?: it.mostRead) }; if (apart != null) Haptics.play(context, Haptic.CONFIRM) }
        if (expiry == null && ask == null && maybe == null && din == null && size == null) return
        state.update { it.copy(expiry = expiry ?: it.expiry, expiryText = if (expiry != null) now.expiryText else it.expiryText, lot = ask?.first?.takeIf { l -> s.before(l) } ?: it.lot, lotAsk = ask?.takeIf { (l) -> !s.before(l) } ?: it.lotAsk, expiryAsk = if (expiry != null) null else maybe ?: it.expiryAsk, laterOfTwo = if (maybe != null) passed == null && now.later else it.laterOfTwo, size = size ?: it.size, each = if (size != null) now.each else it.each) }
        Haptics.play(context, if (expiry != null || ask != null || maybe != null) Haptic.CONFIRM else Haptic.TAP)
        if (din != null) onDin(din)
    }

    /**
     * What [StampRows] found in a picture of this [round]. It's right more often than the text reader about stamps, but a wrong year is the worst
     * mistake there is: a date counts when it's found twice in a row and nothing in view was ever read as another date. When the two
     * don't agree, neither counts, and the date is left for the person to pick.
     */
    fun onStamp(context: Context, round: Int, found: StampRows.Found) {
        val s = state.value
        if (s.step != ScanStep.DATE || round != this.round || s.aside || s.allRead) return
        val before = stamp
        stamp = found; stamps++
        found.date?.let { stampDates += it.first }
        val date = found.date?.takeIf { it.first == before.date?.first && s.expiry == null && s.expiryAsk == null && it.first !in s.notExpiry && (textDates.keys + stampDates - it.first).isEmpty() }?.let { it.first to (textDates[it.first] ?: it.second) }
        val sure = date != null && found.certain && date.first >= LocalDate.now()
        val lot = found.lot?.takeIf { it == before.lot && s.lot == null && s.lotAsk == null && it !in s.notLot }?.let { LotVote.withLetterO(it, textLots) }?.takeIf { it !in s.notLot }
        if (date == null && lot == null) return
        state.update { it.copy(
            expiry = if (sure) date?.first else it.expiry, expiryText = if (sure) date?.second else it.expiryText,
            expiryAsk = if (date != null && !sure) date else it.expiryAsk, laterOfTwo = if (date != null && !sure) false else it.laterOfTwo, lot = lot?.takeIf { l -> s.before(l) } ?: it.lot, lotAsk = lot?.takeIf { l -> !s.before(l) }?.let { l -> l to "LOT $l" } ?: it.lotAsk,
        ) }
        Haptics.play(context, Haptic.CONFIRM)
    }

    /**
     * What one picture showed, after [onText] had its words. Something of this step that stays in view without being read is given up on
     * after a while; if it's read later after all, that counts.
     */
    fun onView(context: Context, view: InView) {
        val s = state.value
        if (s.step != ScanStep.DATE) return
        val now = System.nanoTime() / 1_000_000
        // A slow picture isn't a long try.
        val since = (now - last).coerceIn(0, 1000); last = now
        if (s.allRead) return
        if (s.aside) {
            gone = if (view.seen.keys.any { it.step == 2 }) 0 else gone + since
            waited += since
            // A box that's the same and took its place at once is never out of view, so it isn't waited for forever: then it's asked about.
            if (gone >= GONE || waited >= 2 * PATIENCE) state.update { it.copy(aside = false) }
            return
        }
        val open = s.missing.filter { it.step == s.at && !(it == Look.LOT && s.lotAsk != null) && !(it == Look.EXPIRY && s.expiryAsk != null) }
        for (l in open) if (l in view.seen) tried.merge(l, since, Long::plus)
        val failed = open.filter { (tried[it] ?: 0) >= PATIENCE }.toSet()
        if ((failed - s.failed).isNotEmpty()) Haptics.play(context, Haptic.REJECT)
        state.update { it.copy(view = view, failed = failed) }
    }

    /** The camera is closed, as another page is open: what it saw last isn't in view any more when the person comes back. */
    fun onAway() = state.update { it.copy(view = null) }

    /** Another go at what couldn't be read. */
    fun tryAgain() { forgetLabel(); state.update { it.copy(failed = emptySet()) } }

    /** Leaves out the step the scan is at. */
    fun skip() { tried.clear(); state.update { s -> s.copy(skipped = s.skipped + listOfNotNull(s.at), failed = emptySet()) } }

    /** The date as the person picked it in the calendar. */
    fun onPicked(date: LocalDate, noDay: Boolean) = state.update { it.copy(expiry = date, expiryText = null, expiryAsk = null, picked = noDay, failed = it.failed - Look.EXPIRY) }

    /** The answer to "Is this the expiry date?" */
    fun onExpiry(yes: Boolean) = state.update { s ->
        val (date, printed) = s.expiryAsk ?: return@update s
        if (yes) s.copy(expiry = date, expiryText = printed, expiryAsk = null) else s.copy(expiryAsk = null, notExpiry = s.notExpiry + date)
    }

    /** The answer to "Is this the lot number?", with what the person made of it if they corrected it. */
    fun onLot(yes: Boolean, typed: String? = null) = state.update { s ->
        val (value, _) = s.lotAsk ?: return@update s
        val lot = typed?.trim()?.ifEmpty { null } ?: value
        if (!yes) lots.clear()
        if (yes) s.copy(lot = lot, lotTyped = lot != value, lotAsk = null) else s.copy(lotAsk = null, notLot = s.notLot + value)
    }

    /** The answer to "How far apart?": [hours], and [most] in 24 hours if that's wanted too. 0 and false for no questions. */
    fun onApart(hours: Double, most: Boolean) = state.update { s ->
        s.copy(apartAsk = null, apartDone = true, apart = hours, most = s.mostRead.takeIf { most }, directions = s.apartAsk?.takeIf { hours > 0 && (hours == it.from.toDouble() || hours == it.to.toDouble()) }?.printed.orEmpty())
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
    fun forgetDate() { forgetLabel(); state.update { it.copy(expiry = null, expiryText = null, picked = null, notExpiry = emptySet()) } }

    fun toDate() { forgetLabel(); state.update { it.copy(step = ScanStep.DATE, privateLabel = false) } }

    /** Whether a box before this one has lot [l], which the person has said is right: then it isn't asked about again. */
    private fun ScanState.before(l: String) = read.any { it.lot == l }

    /** What was found, ready to be checked, each value with where it's from. */
    fun draft(): Draft {
        val s = state.value
        val k = s.known
        val from = mutableMapOf<From, String>()
        fun <T> pick(field: From, vararg options: Pair<T?, String>): T? = options.firstOrNull { it.first != null }?.also { from[field] = it.second }?.first
        fun String?.some() = this?.ifBlank { null }
        val name = pick(From.NAME, k?.name to EARLIER, s.listed?.facts?.name to LIST, s.product?.title to BARCODE, s.drug?.brand.some() to CANADA)
        val ingredients = pick(From.INGREDIENTS, s.drug?.ingredients?.ifEmpty { null } to CANADA, k?.ingredients?.ifEmpty { null } to EARLIER, s.listed?.facts?.parts?.ifEmpty { null } to LIST)
        val twin = s.twin
        val size = pick(From.SIZE, s.size?.first to (s.each?.let { "$BOX: $it each" } ?: BOX), twin?.size to EARLIER, s.listed?.facts?.size to LIST, s.product?.size to BARCODE, s.count?.first to BARCODE)
        if (s.din != null && s.din == s.listed?.facts?.din) from[From.DIN] = LIST
        if (s.expiry != null && s.picked != false) from[From.EXPIRY] = if (s.picked == true) NO_DAY else s.expiryText?.let { "Read from the box: $it" } ?: BARCODE
        val shown = size?.let(Amounts::show).orEmpty()
        val unit = s.size?.second ?: twin?.unit ?: s.listed?.facts?.unit?.ifEmpty { null } ?: s.product?.unit ?: s.count?.second ?: k?.unit ?: Amounts.UNITS.first()
        return Draft(
            // A limit in tablets means nothing for something counted in mL.
            apart = if (s.apartDone) s.apart else twin?.apart ?: 0.0, most = if (s.apartDone) s.most?.takeIf { it.second == unit }?.first ?: 0.0 else twin?.most ?: 0.0,
            directions = if (s.apartDone) s.directions else twin?.directions.orEmpty(),
            boxes = s.forCheck(), scanned = true, name = name.orEmpty(), ingredients = ingredients.orEmpty(), din = s.din.orEmpty(),
            upc = s.gtin.orEmpty(), lot = s.lot ?: s.lotAsk?.first.orEmpty(), lotAsk = s.lotAsk?.second, notes = s.each?.let { "$it each" }.orEmpty(), expiry = s.expiry, size = shown, left = shown,
            unit = unit,
            lowAt = twin?.let { Amounts.show(it.lowAt) } ?: Prefs.usualLow.value,
            picture = s.picture ?: k?.let(Meds::picture),
            askDin = s.din != null && s.drug == null && ingredients == null && Prefs.lookUp.value, from = from, listed = s.listed, codes = s.otherGtins.toList(),
        )
    }

    private const val BOX = "Read from the box"
    private const val BARCODE = "From the barcode"
    private const val LIST = "MedicRx list"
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
