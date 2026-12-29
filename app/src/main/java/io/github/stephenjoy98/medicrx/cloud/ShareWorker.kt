package io.github.stephenjoy98.medicrx.cloud

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.work.*
import com.google.firebase.firestore.FirebaseFirestoreException
import io.github.stephenjoy98.medicrx.lookup.Fact
import io.github.stephenjoy98.medicrx.lookup.Facts
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Sends what's meant for the shared list once there's a connection. Each thing waits as a file of its own in the app's
 * folder until it's sent; a picture is too big for WorkManager's own data.
 */
class ShareWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!SharedList.canAdd(applicationContext)) return Result.success()
        var again = false
        for (f in outbox(applicationContext).listFiles().orEmpty().filter { it.extension == "json" }.sortedBy { it.name }) {
            try {
                send(JSONObject(f.readText()))
                f.delete()
            } catch (e: CancellationException) {
                // A time-out is one too; when the worker itself is stopped the next check throws again.
                if (isStopped) throw e
                again = true
            } catch (e: FirebaseFirestoreException) {
                Log.w(TAG, "Not sent: ${e.code}")
                // Refused also when the project's rules aren't published yet, so it's kept for a while.
                if (System.currentTimeMillis() - f.lastModified() > KEEP_MS) f.delete() else again = true
            } catch (e: Exception) {
                Log.w(TAG, "Can't be sent: ${e.javaClass.simpleName}")
                f.delete()
            }
        }
        return if (again && runAttemptCount < 8) Result.retry() else Result.success()
    }

    private suspend fun send(o: JSONObject) {
        val gtin = o.getString("gtin")
        o.optJSONObject("facts")?.let { j -> SharedList.check(gtin, Facts.of(Fact.entries.filter { j.has(it.key) }.associateWith { j.getString(it.key) })) }
        o.optJSONObject("ideas")?.let { j ->
            for (f in Fact.entries) if (j.has(f.key)) {
                if (f == Fact.PICTURE) SharedList.suggest(gtin, f, "", Base64.decode(j.getString(f.key), Base64.NO_WRAP)) else SharedList.suggest(gtin, f, j.getString(f.key))
            }
        }
    }

    companion object {
        private const val TAG = "ShareWorker"
        private const val KEEP_MS = 14 * 24 * 3_600_000L
        private fun outbox(context: Context) = File(context.filesDir, "share").apply { mkdirs() }

        /** Sends [facts] for the product [gtin], then suggests [ideas] and [picture] for it. */
        fun send(context: Context, gtin: String, facts: Facts? = null, ideas: Map<Fact, String> = emptyMap(), picture: ByteArray? = null) {
            if (!Facts.shareable(gtin) || !SharedList.canAdd(context)) return
            val o = JSONObject().put("gtin", gtin)
            if (facts != null) o.put("facts", JSONObject(facts.texts().mapKeys { it.key.key }))
            val i = JSONObject(ideas.mapKeys { it.key.key })
            if (picture != null) i.put(Fact.PICTURE.key, Base64.encodeToString(picture, Base64.NO_WRAP))
            if (i.length() > 0) o.put("ideas", i)
            // Finished under another name first, so a half-written one is never sent.
            val f = File(outbox(context), "${System.currentTimeMillis()}-${System.nanoTime()}.json")
            File(f.path + ".part").apply { writeText(o.toString()); renameTo(f) }
            runNow(context)
        }

        /** Also when the app opens, for what's still waiting. */
        fun runNow(context: Context) {
            if (outbox(context).list().isNullOrEmpty() || !SharedList.canAdd(context)) return
            val request = OneTimeWorkRequestBuilder<ShareWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            // Not in place of one that's running: that one may have looked in the folder already.
            WorkManager.getInstance(context).enqueueUniqueWork("share", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        /** What's waiting was this account's; the next one mustn't send it as theirs. */
        fun clear(context: Context) { outbox(context).listFiles()?.forEach { it.delete() } }
    }
}
