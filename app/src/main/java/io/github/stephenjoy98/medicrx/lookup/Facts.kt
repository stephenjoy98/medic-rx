package io.github.stephenjoy98.medicrx.lookup

import io.github.stephenjoy98.medicrx.scan.Codes
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Ingredient
import io.github.stephenjoy98.medicrx.store.IngredientConverter
import java.security.MessageDigest

/** The facts the shared product list keeps about a product, by the name they have there (firestore.rules checks each one's form). */
enum class Fact(val key: String, val words: String) {
    NAME("name", "name"), PARTS("parts", "ingredients"), SIZE("size", "size"), DIN("din", "DIN"),
    /** The barcode of the product that took its place. */
    NEXT("next", "new version"),
    /** A small JPEG. The only one that isn't text. */
    PICTURE("pic", "picture");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

/**
 * What a product is, as text for the shared list. Made only from these values: a package's expiry date, lot, count and notes
 * can't get into the list by mistake, as nothing here can hold them.
 */
data class Facts(val name: String, val parts: List<Ingredient> = emptyList(), val size: Double? = null, val unit: String = "", val din: String = "") {
    /** Only the facts that are known and that the list accepts. */
    fun texts(): Map<Fact, String> = buildMap {
        name.trim().takeIf { it.length in 2..120 }?.let { put(Fact.NAME, it) }
        if (parts.isNotEmpty()) IngredientConverter().write(parts).takeIf { it.length <= 3000 }?.let { put(Fact.PARTS, it) }
        // "size" alone would be the map's own.
        val many = this@Facts.size
        if (many != null && many > 0 && unit.isNotBlank()) put(Fact.SIZE, "${Amounts.show(many)} ${unit.trim().take(20)}")
        if (din.length == 8 && din.all { it in '0'..'9' }) put(Fact.DIN, din)
    }

    companion object {
        fun of(texts: Map<Fact, String>): Facts {
            val size = texts[Fact.SIZE].orEmpty()
            return Facts(
                texts[Fact.NAME].orEmpty(), texts[Fact.PARTS]?.let { runCatching { IngredientConverter().read(it) }.getOrNull() }.orEmpty(),
                Amounts.read(size.substringBefore(' ')), size.substringAfter(' ', ""), texts[Fact.DIN].orEmpty(),
            )
        }

        /** Whether [upc] is a number the list can be asked about: a real product's, never a pharmacy's or a shop's own. */
        fun shareable(upc: String) = Codes.checkDigitOk(upc) && !Codes.isShopLabel(upc)

        /** [value] without what doesn't matter: "PEPCID  AC" and "Pepcid AC" are one name, and ingredients have no order. */
        fun plain(fact: Fact, value: String): String = when (fact) {
            Fact.PARTS -> of(mapOf(Fact.PARTS to value)).parts.map { bare(it.name) + "=" + it.strength.lowercase().filterNot(Char::isWhitespace) }.sorted().joinToString("|")
            Fact.DIN, Fact.NEXT -> value.trim()
            Fact.NAME, Fact.SIZE, Fact.PICTURE -> bare(value)
        }

        private fun bare(s: String) = s.lowercase().filter { it.isLetterOrDigit() || it == '.' && s.firstOrNull()?.isDigit() == true }

        /** The name a suggestion has in the list: the same for the same value, so two people's suggestions meet. */
        fun ideaId(fact: Fact, value: String) = hash("${fact.key}|${plain(fact, value)}").take(32)
        fun ideaId(picture: ByteArray) = hash(byteArrayOf(0) + picture).take(32)

        /** SHA-256 in small hex digits, as firestore.rules works it out too. */
        fun hash(text: String) = hash(text.toByteArray())
        private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
