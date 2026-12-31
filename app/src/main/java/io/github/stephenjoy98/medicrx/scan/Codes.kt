package io.github.stephenjoy98.medicrx.scan

import java.time.LocalDate
import java.time.YearMonth

/** What a barcode turned out to be. Only a [Product] may ever be looked up. */
sealed interface Code {
    /** A product anyone can buy: its [gtin] (as printed: 8, 12, 13 or 14 digits) and what a GS1 code says besides. */
    data class Product(
        val gtin: String, val expiry: LocalDate? = null, val lot: String? = null,
        /** When it was made: only known so that it's never taken for the expiry date. */
        val made: LocalDate? = null,
        /** How many are in it, as medical devices say. */
        val count: Int? = null,
    ) : Code

    /**
     * Anything that isn't surely a product number: a pharmacy's prescription label, a shop's own label. It can point to a
     * person, so its content isn't kept in here at all: it can't be saved, shown or sent by mistake.
     */
    data object Private : Code
}

/** The kinds of barcode the camera looks for. */
enum class Symbology { UPC_A, UPC_E, EAN_13, EAN_8, CODE_128, DATA_MATRIX, QR, ITF }

/** Tells product barcodes from private ones, and reads what they hold. Pure Kotlin, no Android. */
object Codes {
    /** Reads one barcode, or null when it's damaged (a wrong check digit), which is worth another look by the camera. */
    fun read(kind: Symbology, raw: String): Code? = when (kind) {
        Symbology.UPC_A, Symbology.EAN_13, Symbology.EAN_8 -> product(raw.trim())
        Symbology.UPC_E -> expandUpcE(raw.trim())?.let(::product)
        // The wide-barred code on cartons. Other things use it too, so only 14 digits that check out count.
        Symbology.ITF -> raw.trim().let { if (it.length == 14 && checkDigitOk(it) && !isShopLabel(it)) Code.Product(shorten(it)) else Code.Private }
        // Pharmacies print Code 128 and Data Matrix with numbers of their own. Only one that follows GS1 and has a valid
        // product number in it is a product; everything else is taken to be private.
        Symbology.CODE_128, Symbology.DATA_MATRIX -> Gs1.parse(raw)?.let { g ->
            val gtin = g.gtin ?: return@let null
            if (checkDigitOk(gtin) && !isShopLabel(gtin)) Code.Product(shorten(gtin), g.expiry, g.lot, g.made, g.count) else null
        } ?: Code.Private
        // A QR code is mostly a web address, which may be a person's own page: only a GS1 one says which product it is.
        Symbology.QR -> (Gs1.parseLink(raw) ?: Gs1.parse(raw))?.let { g ->
            g.gtin?.takeIf { checkDigitOk(it) && !isShopLabel(it) }?.let { Code.Product(shorten(it), g.expiry, g.lot, g.made, g.count) }
        } ?: Code.Private
    }

    private fun product(digits: String): Code? = when {
        !checkDigitOk(digits) -> null
        isShopLabel(digits) -> Code.Private
        else -> Code.Product(shorten(digits))
    }

    /**
     * Whether [other] is [gtin]'s number for a carton: the same digits, but for the first of 14, which says what kind of
     * packing it is, and the check digit.
     */
    fun sameItem(gtin: String, other: String): Boolean {
        fun body(s: String) = s.padStart(14, '0').drop(1).dropLast(1)
        return gtin.length >= 12 && other.length >= 12 && body(gtin) == body(other)
    }

    /** The site a web address in a QR code is on, only to say so: it's never opened. Null when it isn't one. */
    fun site(raw: String): String? = Regex("""(?i)^https?://([a-z0-9.-]+\.[a-z]{2,})(?::\d+)?(?:[/?#]|$)""").find(raw.trim())?.groupValues?.get(1)?.lowercase()?.removePrefix("www.")

    /** Whether [digits] is 8, 12, 13 or 14 digits long and its last one is the right check digit. */
    fun checkDigitOk(digits: String): Boolean {
        if (digits.length !in setOf(8, 12, 13, 14) || !digits.all { it in '0'..'9' }) return false
        // From the right, without the check digit: weights 3, 1, 3, 1…
        val sum = digits.dropLast(1).reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 3 else 1 }.sum()
        return (10 - sum % 10) % 10 == digits.last() - '0'
    }

    /**
     * Numbers GS1 leaves to shops for their own labels (UPC starting with 2 or 4, EAN with 02, 04 or 2): they mean
     * something only in that shop, a pharmacy counter included.
     */
    fun isShopLabel(digits: String): Boolean {
        if (digits.length == 8) return digits[0] == '0' || digits[0] == '2'
        val d13 = digits.padStart(14, '0').drop(1)
        return d13[0] == '2' || d13.startsWith("02") || d13.startsWith("04")
    }

    /** One way to write each number: a UPC as 12 digits, even when it came as an EAN-13 or a GTIN-14 with zeros in front. */
    fun shorten(digits: String): String {
        if (digits.length == 8) return digits
        val bare = digits.trimStart('0')
        return when {
            bare.length <= 12 -> digits.takeLast(12)
            bare.length == 13 -> bare
            else -> digits
        }
    }

    /** The 12-digit UPC-A that a short UPC-E stands for, or null when it isn't one. */
    fun expandUpcE(raw: String): String? {
        if (raw.length == 12) return raw
        if (raw.length != 8 || !raw.all { it in '0'..'9' } || raw[0] !in "01") return null
        val d = raw.substring(1, 7)
        val body = when (d[5]) {
            '0', '1', '2' -> d.substring(0, 2) + d[5] + "0000" + d.substring(2, 5)
            '3' -> d.substring(0, 3) + "00000" + d.substring(3, 5)
            '4' -> d.substring(0, 4) + "00000" + d[4]
            else -> d.substring(0, 5) + "0000" + d[5]
        }
        return "${raw[0]}$body${raw[7]}"
    }
}

/** The parts of a GS1 code this app reads: (01) product number, (17) expiry, (10) lot, (11) when it was made and (30) how many. */
data class Gs1(val gtin: String?, val expiry: LocalDate?, val lot: String?, val made: LocalDate? = null, val count: Int? = null) {
    companion object {
        /** Separates fields of no fixed length (FNC1 in the barcode). */
        private const val GS = '\u001D'

        /** How long the value is for the fields that have a fixed length, by the first two digits of their number. */
        private val FIXED = mapOf(
            "00" to 18, "01" to 14, "02" to 14, "03" to 14, "11" to 6, "12" to 6, "13" to 6, "15" to 6, "16" to 6, "17" to 6, "20" to 2,
        )

        /** Reads [raw] as a GS1 code, or null when it doesn't follow the rules all the way to its end. */
        fun parse(raw: String): Gs1? {
            // Scanners may put the symbology's name (]d2, ]C1) in front.
            var s = raw.trim(' ').removePrefix("]d2").removePrefix("]C1").trimStart(GS)
            // The way it's printed for people: (01)…(17)…
            if (s.startsWith("(")) s = s.replace(Regex("""\((\d{2,4})\)"""), "$GS$1").trimStart(GS)
            var gtin: String? = null
            var expiry: LocalDate? = null
            var lot: String? = null
            var made: LocalDate? = null
            var count: Int? = null
            var i = 0
            while (i < s.length) {
                if (s[i] == GS) { i++; continue }
                if (i + 2 > s.length) return null
                val ai = s.substring(i, i + 2)
                if (!ai.all { it in '0'..'9' }) return null
                val fixed = FIXED[ai]
                if (fixed != null) {
                    if (i + 2 + fixed > s.length) return null
                    val v = s.substring(i + 2, i + 2 + fixed)
                    if (!v.all { it in '0'..'9' }) return null
                    if (ai == "01") gtin = v
                    if (ai == "17") expiry = date(v)
                    if (ai == "11") made = date(v)
                    i += 2 + fixed
                } else {
                    val end = s.indexOf(GS, i).let { if (it < 0) s.length else it }
                    if (ai == "10") lot = s.substring(i + 2, end).ifBlank { null }
                    if (ai == "30") count = s.substring(i + 2, end).takeIf { v -> v.length <= 4 && v.all { it in '0'..'9' } }?.toIntOrNull()?.takeIf { it > 0 }
                    i = end
                }
            }
            return Gs1(gtin, expiry, lot, made, count)
        }

        /**
         * Reads a GS1 Digital Link, the web address newer packages have in their QR code:
         * `https://id.example.com/01/00062600388926/10/AB12?17=280930`. It's only taken apart, never opened. Null for other links.
         */
        fun parseLink(raw: String): Gs1? {
            val link = raw.trim()
            if (!link.startsWith("https://", ignoreCase = true) && !link.startsWith("http://", ignoreCase = true)) return null
            val rest = link.substringAfter("://").substringBefore('#')
            val path = rest.substringBefore('?').split('/').drop(1)
            // "01" and the number after it; a shop's address may have folders of its own before them.
            val at = path.indexOf("01").takeIf { it >= 0 } ?: return null
            val gtin = path.getOrNull(at + 1)?.takeIf { it.length in setOf(8, 12, 13, 14) && it.all { c -> c in '0'..'9' } } ?: return null
            val fields = path.drop(at + 2).chunked(2).filter { it.size == 2 }.associate { it[0] to it[1] } +
                rest.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
            fun text(v: String) = runCatching { java.net.URLDecoder.decode(v, "UTF-8") }.getOrNull()?.ifBlank { null }
            return Gs1(gtin.padStart(14, '0'), fields["17"]?.takeIf { it.length == 6 }?.let(::date), fields["10"]?.let(::text))
        }

        /** YYMMDD; day 00 is the last day of the month. Null when there's no such day. */
        fun date(yymmdd: String): LocalDate? = runCatching {
            val month = YearMonth.of(2000 + yymmdd.substring(0, 2).toInt(), yymmdd.substring(2, 4).toInt())
            val day = yymmdd.substring(4, 6).toInt()
            if (day == 0) month.atEndOfMonth() else month.atDay(day)
        }.getOrNull()
    }
}
