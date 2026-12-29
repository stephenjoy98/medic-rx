package io.github.stephenjoy98.medicrx.cloud

import android.content.Context
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.lookup.Answer
import io.github.stephenjoy98.medicrx.lookup.Fact
import io.github.stephenjoy98.medicrx.lookup.Facts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

/** A product as the shared list has it. */
class Listed(
    val gtin: String, val facts: Facts, val texts: Map<Fact, String>, val picture: ByteArray?,
    /** How many people checked it against their box. */
    val people: Int,
    /** For each fact that was changed since it was added, how many people had agreed by then. */
    val agreed: Map<Fact, Int>,
) {
    val next: String? get() = texts[Fact.NEXT]

    /** "4 people checked it". */
    val checkedBy get() = "$people ${if (people == 1) "person" else "people"}"
}

/** A suggested change that [people] say is right. Its value is [text], or [picture] for a picture. */
class Idea(val id: String, val fact: Fact, val text: String, val picture: ByteArray?, val people: Int, val mine: Boolean)

/**
 * The shared product list in Firestore, products/{barcode number}: what people checked against their box, so the next one who
 * scans it needn't type it. Facts about products only. What it looks like, and that one person can't change it for everybody,
 * is in firestore.rules.
 *
 * Asking needs no account. Adding does, so each person counts once: by/{mark} is an empty document named by a hash of the
 * account and the barcode. Nobody can list those, and no document says who added or has a product.
 */
object SharedList {
    private const val ASK_MS = 6_000L
    private const val WRITE_MS = 60_000L
    /** Only a debug build in the emulator test changes this (see DebugScan): what people add must not change its results. */
    @Volatile var off = false
    private val seen = ConcurrentHashMap<String, Listed>()

    private fun product(gtin: String): DocumentReference = FirebaseGate.store.collection("products").document(gtin)
    private fun DocumentReference.by(uid: String, gtin: String) = collection("by").document(Facts.hash("$uid|$gtin"))

    /** Whether the list can be asked: this build has Firebase, and looking things up is on. */
    fun canAsk(context: Context) = !off && FirebaseGate.isConfigured(context) && Prefs.lookUp.value

    /** Whether this phone may add to it now. */
    fun canAdd(context: Context) = FirebaseGate.isConfigured(context) && Account.user.value != null

    /** What the list knows about [gtin]. It's asked first, so it doesn't get long: without an answer the others are asked. */
    suspend fun ask(gtin: String, again: Boolean = false): Answer<Listed> {
        require(Facts.shareable(gtin)) { "Not a product's number" }
        if (!again) seen[gtin]?.let { return Answer.Found(it) }
        return try {
            val d = withTimeout(ASK_MS) { product(gtin).get(Source.SERVER).await() }
            if (!d.exists()) return Answer.Unknown
            val texts = Fact.entries.filter { it != Fact.PICTURE }.mapNotNull { f -> (d.get(f.key) as? String)?.let { f to it } }.toMap()
            val agreed = (d.get("s") as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> Fact.of(k as? String)?.let { f -> (v as? Number)?.let { f to it.toInt() } } }.toMap()
            Answer.Found(Listed(gtin, Facts.of(texts), texts, d.getBlob(Fact.PICTURE.key)?.toBytes(), d.getLong("n")?.toInt() ?: 1, agreed).also { seen[gtin] = it })
        } catch (e: TimeoutCancellationException) {
            Answer.Failed("No answer")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("SharedList", "Couldn't ask: ${(e as? FirebaseFirestoreException)?.code ?: e.javaClass.simpleName}")
            Answer.Failed("Couldn't be reached")
        }
    }

    /** What people suggest for [gtin] that the list doesn't have yet, most agreed on first. Empty when it can't be asked. */
    suspend fun ideas(gtin: String, now: Listed): List<Idea> = try {
        val uid = Account.user.value?.uid
        withTimeout(ASK_MS * 2) {
            product(gtin).collection("ideas").limit(30).get(Source.SERVER).await().documents.mapNotNull { d ->
                val fact = Fact.of(d.getString("f")) ?: return@mapNotNull null
                val picture = if (fact == Fact.PICTURE) d.getBlob("v")?.toBytes() ?: return@mapNotNull null else null
                val text = if (picture == null) d.get("v") as? String ?: return@mapNotNull null else ""
                val has = if (picture != null) now.picture?.contentEquals(picture) == true else now.texts[fact]?.let { Facts.plain(fact, it) == Facts.plain(fact, text) } == true
                if (has) return@mapNotNull null
                val mine = uid != null && runCatching { d.reference.by(uid, gtin).get(Source.SERVER).await().exists() }.getOrDefault(false)
                Idea(d.id, fact, text, picture, d.getLong("n")?.toInt() ?: 1, mine)
            }.sortedByDescending { it.people }
        }
    } catch (e: TimeoutCancellationException) {
        emptyList()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * Adds what someone checked against their box: a new product, or one more person who found it right. A fact that's
     * different becomes a suggestion instead. Doing it again changes nothing, so it's safe to try again after an error. True when this
     * person counts as having checked it, so their name may stand there too.
     */
    suspend fun check(gtin: String, facts: Facts): Boolean {
        require(Facts.shareable(gtin)) { "Not a product's number" }
        val uid = checkNotNull(Account.user.value).uid
        val texts = facts.texts()
        if (Fact.NAME !in texts) return false
        val ref = product(gtin)
        val by = ref.by(uid, gtin)
        val different = withTimeout(WRITE_MS) {
            FirebaseGate.store.runTransaction { t ->
                val now = t.get(ref)
                val counted = t.get(by).exists()
                if (!now.exists()) {
                    t.set(ref, texts.mapKeys { it.key.key } + mapOf("n" to 1L, "s" to emptyMap<String, Long>()))
                    t.set(by, emptyMap<String, Any>())
                    return@runTransaction emptyMap<Fact, String>()
                }
                val other = texts.filter { (f, v) -> now.getString(f.key)?.let { Facts.plain(f, it) == Facts.plain(f, v) } != true }
                // Only someone who found all of it right counts as having checked it.
                if (other.isEmpty() && !counted) {
                    t.update(ref, "n", (now.getLong("n") ?: 1L) + 1)
                    t.set(by, emptyMap<String, Any>())
                }
                other
            }.await()
        }
        for ((f, v) in different) suggest(gtin, f, v)
        seen.remove(gtin)
        return different.isEmpty()
    }

    /** Suggests [text] (or [picture]) for [fact], or agrees with whoever did. The list takes it once enough people have. */
    suspend fun suggest(gtin: String, fact: Fact, text: String, picture: ByteArray? = null) {
        val uid = checkNotNull(Account.user.value).uid
        val ref = product(gtin)
        val id = picture?.let(Facts::ideaId) ?: Facts.ideaId(fact, text)
        val idea = ref.collection("ideas").document(id)
        val by = idea.by(uid, gtin)
        withTimeout(WRITE_MS) {
            FirebaseGate.store.runTransaction { t ->
                val now = t.get(ref)
                val had = t.get(idea)
                if (!now.exists() || t.get(by).exists()) return@runTransaction null
                // As the first one wrote it, not as this one did: the rules want exactly that.
                val value: Any = if (had.exists()) had.get("v")!! else picture?.let(Blob::fromBytes) ?: text
                val people = (had.getLong("n") ?: 0L) + 1
                if (had.exists()) t.update(idea, "n", people) else t.set(idea, mapOf("f" to fact.key, "v" to value, "n" to people))
                t.set(by, emptyMap<String, Any>())
                val agreed = (now.get("s") as? Map<*, *>).orEmpty()
                val before = (agreed[fact.key] as? Number)?.toLong() ?: 1L
                if (people >= 2 && people > before && now.get(fact.key) != value) t.update(ref, mapOf(fact.key to value, "s" to agreed + (fact.key to people), "idea" to id))
                null
            }.await()
        }
        seen.remove(gtin)
    }
}
