package io.github.stephenjoy98.medicrx.cloud

import android.content.Context
import android.net.ConnectivityManager
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Meds
import io.github.stephenjoy98.medicrx.store.PackageJson
import io.github.stephenjoy98.medicrx.store.Use
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * The backup in Firestore, under users/{uid}, which only its owner can read or write (firestore.rules):
 *  - packages/{id}: j = the package with its history ([PackageJson]), u = when it last changed, p = the picture the backup
 *    has for it (a file name, or null), b = that picture's size, g = true when it's discarded and only its history is kept;
 *  - files/{picture}__{n}: r = package id, f = picture, n = part, of = parts, d = up to [CHUNK] bytes.
 *
 * Pictures are in Firestore too because Cloud Storage for Firebase needs the paid plan. Only what changed is sent. What the
 * backup has is always read from the backup itself, so another account or a new phone can't leave holes in it.
 */
object Backup {
    private const val CHUNK = 900_000 // Firestore documents can be at most 1 MiB
    private const val TIMEOUT_MS = 60_000L
    private val mutex = Mutex()

    private fun userDoc() = FirebaseGate.store.collection("users").document((FirebaseGate.auth.currentUser ?: error("Not signed in")).uid)
    private fun packagesRef(): CollectionReference = userDoc().collection("packages")
    private fun filesRef(): CollectionReference = userDoc().collection("files")
    private fun filesOf(id: String) = filesRef().whereEqualTo("r", id)

    /** Waits for [this], but not forever: without a connection Firestore's writes never finish. */
    private suspend fun <T> Task<T>.done(): T = withTimeout(TIMEOUT_MS) { await() }

    // Only ever what the server has: without a connection Firestore would answer from its cache, which may well be empty.
    private suspend fun Query.read(): List<DocumentSnapshot> = get(Source.SERVER).done().documents

    /** What the backup has of one package. */
    private class Held(val updatedAt: Long, val picture: String?, val pictureBytes: Long, jsonLength: Int, val gone: Boolean) {
        /** About what it takes in the cloud. */
        val bytes = jsonLength + 100L + pictureBytes
    }

    private fun held(d: DocumentSnapshot) = Held(d.getLong("u") ?: 0L, d.getString("p"), d.getLong("b") ?: 0L, d.getString("j")?.length ?: 0, d.getBoolean("g") == true)

    class Summary(val packages: Int, val pictures: Int, val deleted: Int, val picturesWait: Boolean) {
        val nothing get() = packages == 0 && pictures == 0 && deleted == 0
    }

    /** Whether pictures may be sent now (the "Only on Wi-Fi" setting). */
    private fun picturesAllowed(context: Context): Boolean =
        Prefs.backupPictures.value && !(Prefs.backupWifiOnly.value && context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered)

    /** Sends what changed since the last time, and removes what was deleted here. */
    suspend fun backUp(context: Context): Summary = run {
        val remote = packagesRef().read().associate { it.id to held(it) }.toMutableMap()
        val allowed = picturesAllowed(context)
        var packages = 0
        var pictures = 0
        var wait = false
        for (p in Meds.dao.listAll()) {
            val had = remote[p.id]
            // Newer from another phone: restoring brings that here, this mustn't undo it.
            if (had != null && had.updatedAt > p.updatedAt) continue
            val file = Meds.picture(p)?.takeIf { it.exists() }
            val missing = file != null && had?.picture != p.image
            if (missing && !allowed && Prefs.backupPictures.value) wait = true
            val send = missing && allowed
            val changed = had == null || had.updatedAt < p.updatedAt
            if (!changed && !send) continue
            // The picture first, and an old one removed last, so the backup never points at a picture it doesn't have.
            if (send) { upload(p.id, p.image!!, file!!); pictures++ }
            val picture = if (send) p.image else had?.picture.takeIf { p.image != null }
            val pictureBytes = if (send) file!!.length() else if (picture != null) had?.pictureBytes ?: 0L else 0L
            val json = PackageJson.write(p, Meds.dao.usesOf(p.id))
            packagesRef().document(p.id).set(mapOf("j" to json, "u" to p.updatedAt, "p" to picture, "b" to pictureBytes) + (if (p.gone > 0) mapOf("g" to true) else emptyMap())).done()
            if (had?.picture != null && had.picture != picture) filesOf(p.id).read().filter { it.getString("f") != picture }.forEach { it.reference.delete().done() }
            remote[p.id] = Held(p.updatedAt, picture, pictureBytes, json.length, p.gone > 0)
            if (changed) packages++
        }

        var deleted = 0
        val gone = Prefs.pendingDeletes
        for (id in gone) if (remote.remove(id) != null) { deletePackage(id); deleted++ }
        Prefs.clearDeleted(gone)
        Prefs.setBackupDone(System.currentTimeMillis(), remote.values.count { !it.gone }, remote.values.sumOf { it.bytes })
        Summary(packages, pictures, deleted, wait)
    }

    private suspend fun upload(id: String, name: String, file: File) {
        val bytes = file.readBytes()
        val parts = maxOf(1, (bytes.size + CHUNK - 1) / CHUNK)
        for (n in 0 until parts) {
            val part = bytes.copyOfRange(n * CHUNK, minOf(bytes.size, (n + 1) * CHUNK))
            filesRef().document("${name}__$n").set(mapOf("r" to id, "f" to name, "n" to n, "of" to parts, "d" to Blob.fromBytes(part))).done()
        }
    }

    /** Its pictures first: stopped halfway, the package is still there to be deleted next time. */
    private suspend fun deletePackage(id: String) {
        filesOf(id).read().forEach { it.reference.delete().done() }
        packagesRef().document(id).delete().done()
    }

    /** A package in the backup: [picture] is the one the backup has for it. */
    class Kept(val pack: MedPackage, val uses: List<Use>, val picture: String?)

    /** What a restore would bring back: [toRestore] aren't on this phone, or are newer in the backup. [total] leaves out the discarded ones, which are only history. */
    class Preview(val total: Int, val toRestore: List<Kept>)

    suspend fun preview(): Preview = run {
        val docs = packagesRef().read()
        val local = Meds.dao.listAll().associateBy { it.id }
        val gone = Prefs.pendingDeletes
        val kept = docs.mapNotNull { d -> d.getString("j")?.let(PackageJson::read)?.let { (p, uses) -> Kept(p, uses, d.getString("p")) } }
        check(kept.size == docs.size) { "It was made by a newer version of MedicRx. Update the app first." }
        Preview(kept.count { it.pack.id !in gone && it.pack.gone == 0L }, kept.filter { it.pack.id !in gone && (local[it.pack.id]?.updatedAt ?: -1L) < it.pack.updatedAt })
    }

    /** Brings [preview]'s packages back with their history and pictures; returns how many. */
    suspend fun restore(preview: Preview, onProgress: (Int) -> Unit = {}): Int = run {
        preview.toRestore.forEachIndexed { i, k ->
            Meds.restored(k.pack, k.uses, k.picture?.takeIf { k.pack.image != null }?.let { fetch(k.pack.id, it) })
            onProgress(i + 1)
        }
        preview.toRestore.count { it.pack.gone == 0L }
    }

    /** The picture [name] from the backup as a file in [Meds.pictures], or null when not all of it is there. */
    private suspend fun fetch(id: String, name: String): String? {
        val file = File(Meds.pictures, File(name).name)
        if (file.exists()) return file.name
        val parts = filesOf(id).read().filter { it.getString("f") == name }.sortedBy { it.getLong("n") ?: 0 }
        if (parts.isEmpty() || parts.size.toLong() != parts[0].getLong("of")) return null
        val out = ByteArrayOutputStream()
        parts.forEach { p -> p.getBlob("d")?.let { out.write(it.toBytes()) } }
        file.writeBytes(out.toByteArray())
        return file.name
    }

    /** Deletes the whole backup and turns automatic backup off, or it would be back within the day. */
    suspend fun deleteAll() = run {
        Prefs.setAutoBackup(false)
        for (d in packagesRef().read()) deletePackage(d.id)
        // Pictures whose package never made it. A few at a time, as they come with their contents.
        while (true) {
            val some = filesRef().limit(20).read().ifEmpty { break }
            some.forEach { it.reference.delete().done() }
        }
        Prefs.setBackupDone(0, 0, 0)
    }

    /** One at a time, off the main thread, with errors in words. */
    private suspend fun <T> run(block: suspend () -> T): T = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                block()
            } catch (e: TimeoutCancellationException) {
                throw IllegalStateException("No answer. Are you online?", e)
            } catch (e: FirebaseFirestoreException) {
                throw IllegalStateException(
                    when (e.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "The Firebase project doesn't allow it yet. Its rules (firestore.rules) have to be published."
                        FirebaseFirestoreException.Code.UNAVAILABLE -> "Couldn't reach the backup. Are you online?"
                        FirebaseFirestoreException.Code.NOT_FOUND -> "The Firebase project has no Firestore database yet."
                        else -> e.message ?: e.code.name
                    },
                    e,
                )
            }
        }
    }
}
