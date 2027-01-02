package io.github.stephenjoy98.medicrx.store

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import io.github.stephenjoy98.medicrx.scan.Codes
import io.github.stephenjoy98.medicrx.cloud.SyncWorker
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.remind.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.File

/** The questions asked of the database. */
@Dao
interface MedDao {
    @Query("SELECT * FROM packages WHERE gone = 0 ORDER BY expiry, name COLLATE NOCASE, created_at")
    fun all(): Flow<List<MedPackage>>

    /** With the discarded ones whose history is kept. */
    @Query("SELECT * FROM packages")
    fun everything(): Flow<List<MedPackage>>

    /** As [everything], once. */
    @Query("SELECT * FROM packages")
    suspend fun listAll(): List<MedPackage>

    @Query("SELECT * FROM uses ORDER BY at, id")
    fun allUses(): Flow<List<Use>>

    /** As [allUses], once. */
    @Query("SELECT * FROM uses ORDER BY at, id")
    suspend fun listUses(): List<Use>

    @Query("UPDATE packages SET apart_hours = :apart, most_in_day = :most, directions = :directions, updated_at = :now WHERE id IN (:ids)")
    suspend fun setApart(ids: List<String>, apart: Double, most: Double, directions: String, now: Long)

    @Query("UPDATE uses SET at = :at WHERE id = :id")
    suspend fun setUseAt(id: Long, at: Long)

    /** Corrects when something was used. */
    @Transaction
    suspend fun moveUse(id: Long, at: Long) {
        val p = get(getUse(id)?.packageId ?: return) ?: return
        setUseAt(id, at)
        update(p.copy(updatedAt = System.currentTimeMillis()))
    }

    @Query("SELECT * FROM packages WHERE gone = 0")
    suspend fun list(): List<MedPackage>

    @Query("SELECT * FROM packages WHERE id = :id")
    suspend fun get(id: String): MedPackage?

    /** Updates in place: replacing the row would take its uses with it (they're deleted along with their package). */
    @Upsert
    suspend fun save(p: MedPackage)

    @Update
    suspend fun update(p: MedPackage)

    /** Only the reminders' own columns: writing the whole row could undo a count that's changed at the same moment. */
    @Query("UPDATE packages SET quiet_soon = :soon, quiet_expired = :expired, quiet_low = :low WHERE id = :id")
    suspend fun setQuiet(id: String, soon: Long, expired: Long, low: Long)

    @Query("DELETE FROM packages WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM packages")
    suspend fun deleteAll()

    @Query("SELECT * FROM uses WHERE package_id = :id ORDER BY at DESC, id DESC")
    fun uses(id: String): Flow<List<Use>>

    @Query("SELECT * FROM uses WHERE package_id = :id ORDER BY at, id")
    suspend fun usesOf(id: String): List<Use>

    @Query("DELETE FROM uses WHERE package_id = :id")
    suspend fun deleteUses(id: String)

    /** Puts [p] in place of what's here of it, history included. */
    @Transaction
    suspend fun replace(p: MedPackage, uses: List<Use>) {
        save(p)
        deleteUses(p.id)
        uses.forEach { addUse(it.copy(id = 0)) }
    }

    @Insert
    suspend fun addUse(u: Use): Long

    @Query("DELETE FROM uses WHERE id = :id")
    suspend fun deleteUse(id: Long)

    @Query("SELECT * FROM uses WHERE id = :id")
    suspend fun getUse(id: Long): Use?

    /** Changes the count and notes why, together or not at all. Returns the note's id, or null when the package is gone. */
    @Transaction
    suspend fun change(id: String, newLeft: (MedPackage) -> Double, at: Long, kind: String): Long? {
        val p = get(id) ?: return null
        val left = newLeft(p).coerceAtLeast(0.0)
        if (left == p.left) return null
        // More than before: a later low may be told again.
        update(p.copy(left = left, updatedAt = System.currentTimeMillis(), quietLow = if (left <= p.lowAt) p.quietLow else 0))
        return addUse(Use(packageId = id, amount = p.left - left, at = at, kind = kind))
    }

    /** Takes back one [change]. */
    @Transaction
    suspend fun undo(useId: Long) {
        val u = getUse(useId) ?: return
        val p = get(u.packageId) ?: return
        val left = (p.left + u.amount).coerceAtLeast(0.0)
        update(p.copy(left = left, updatedAt = System.currentTimeMillis(), quietLow = if (left <= p.lowAt) p.quietLow else 0))
        deleteUse(useId)
    }
}

/** The database file. Raise the version with a migration, never with a fallback that empties it: this is people's own data. */
@Database(entities = [MedPackage::class, Use::class], version = 4, exportSchema = true, autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)])
@TypeConverters(IngredientConverter::class)
abstract class MedDatabase : RoomDatabase() {
    abstract fun dao(): MedDao
}

/** Every package on this phone. Call [init] once from the Application. */
object Meds {
    private lateinit var app: Context
    private lateinit var db: MedDatabase
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val dao: MedDao get() = db.dao()

    /** All packages, soonest expiry first; null until they're read. */
    lateinit var packages: StateFlow<List<MedPackage>?>
        private set

    fun init(context: Context) {
        app = context.applicationContext
        db = Room.databaseBuilder(app, MedDatabase::class.java, "medicrx.db").build()
        packages = dao.all().stateIn(scope, SharingStarted.Eagerly, null)
    }

    /** Where the packages' pictures are. */
    val pictures: File get() = File(app.filesDir, "pictures").apply { mkdirs() }

    fun picture(p: MedPackage): File? = p.image?.let { File(pictures, it) }

    /** Saves [p]; [newPicture], if any, becomes its picture. Tells about low stock right away. */
    suspend fun save(p: MedPackage, newPicture: File?) = withContext(Dispatchers.IO) {
        val old = dao.get(p.id)
        val saved = if (newPicture == null) p else {
            // A name of its own each time, so a picture still on screen isn't swapped under it.
            val name = "${p.id}-${System.currentTimeMillis()}.jpg"
            newPicture.copyTo(File(pictures, name), overwrite = true)
            p.copy(image = name)
        }
        dao.save(saved)
        // What's set about the time between two is the product's, so all its boxes have the same: a new one without takes it over from them.
        val others = Group.products(dao.list()).firstOrNull { l -> l.any { it.id == saved.id } }.orEmpty().filter { it.id != saved.id }
        val rule = if (old == null && saved.apart == 0.0 && saved.most == 0.0) others.firstOrNull { it.apart > 0 || it.most > 0 } ?: saved else saved
        (others + saved).filter { it.apart != rule.apart || it.most != rule.most }.ifEmpty { null }?.let { l -> dao.setApart(l.map { it.id }, rule.apart, rule.most, rule.directions, System.currentTimeMillis()) }
        old?.image?.takeIf { it != saved.image }?.let { File(pictures, it).delete() }
        changed(saved.id)
    }

    /** A package's count or details changed: tells about low stock right away, and backs it up soon. */
    private suspend fun changed(id: String) {
        Reminders.check(app, id)
        SyncWorker.runNow(app, changed = true)
    }

    /** [p] came back from the backup, with [picture] (a file in [pictures]) if that had one. Which reminders came here stays. */
    suspend fun restored(p: MedPackage, uses: List<Use>, picture: String?) = withContext(Dispatchers.IO) {
        val old = dao.get(p.id)
        dao.replace(p.copy(image = picture, quietSoon = old?.quietSoon ?: 0, quietExpired = old?.quietExpired ?: 0, quietLow = old?.quietLow ?: 0), uses)
        old?.image?.takeIf { it != picture }?.let { File(pictures, it).delete() }
    }

    /** What the database takes, with the changes SQLite hasn't merged into it yet. */
    fun databaseBytes(): Long = listOf("", "-wal", "-shm").sumOf { app.getDatabasePath("medicrx.db$it").length() }

    /** [amount] used at [at]. Returns what [undo] needs. */
    suspend fun use(id: String, amount: Double, at: Long): Long? = withContext(Dispatchers.IO) {
        dao.change(id, { it.left - amount }, at, Use.USED).also { changed(id) }
    }

    /** What to ask before [amount] of package [id] is noted as used at [at]: nothing, unless the person set a time between two. */
    suspend fun tooSoon(id: String, amount: Double, at: Long): List<TooSoon> = withContext(Dispatchers.IO) { Spacing(dao.listAll(), dao.listUses()).check(id, amount, at) }

    /** Sets the time between two for every box of a product; 0 turns it off. */
    suspend fun setApart(product: List<MedPackage>, apart: Double, most: Double, directions: String) = withContext(Dispatchers.IO) {
        dao.setApart(product.map { it.id }, apart, most, directions, System.currentTimeMillis())
        SyncWorker.runNow(app, changed = true)
    }

    /** The count was off: there are [left]. */
    suspend fun correct(id: String, left: Double): Long? = withContext(Dispatchers.IO) {
        dao.change(id, { left }, System.currentTimeMillis(), Use.CORRECTED).also { changed(id) }
    }

    /** Puts back [u], which was taken back. */
    suspend fun again(u: Use) = withContext(Dispatchers.IO) { dao.change(u.packageId, { it.left - u.amount }, u.at, u.kind); changed(u.packageId) }

    suspend fun undo(useId: Long) = withContext(Dispatchers.IO) { dao.undo(useId); SyncWorker.runNow(app, changed = true) }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val p = dao.get(id) ?: return@withContext
        Prefs.markDeleted(id)
        dao.delete(id)
        picture(p)?.delete()
        Reminders.cancel(app, id)
        SyncWorker.runNow(app, changed = true)
    }

    /** It leaves the list as if it were deleted, but what was used of it stays for My stats, with its lot. Its notes don't: they're about having it. */
    suspend fun discardKeepingHistory(id: String) = withContext(Dispatchers.IO) {
        val p = dao.get(id) ?: return@withContext
        val now = System.currentTimeMillis()
        dao.update(p.copy(gone = now, updatedAt = now, notes = ""))
        Reminders.cancel(app, id)
        SyncWorker.runNow(app, changed = true)
    }

    /** Deletes the history of everything that was discarded, here and, with the next one, in the backup. */
    suspend fun forgetDiscarded() = withContext(Dispatchers.IO) { dao.listAll().filter { it.gone > 0 }.forEach { delete(it.id) } }

    /** One was used at another time than it says. */
    suspend fun moveUse(useId: Long, at: Long) = withContext(Dispatchers.IO) { dao.moveUse(useId, at); SyncWorker.runNow(app, changed = true) }

    /** Empties this phone only: a backup keeps what it has until it's deleted on its own page. */
    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        dao.list().forEach { Reminders.cancel(app, it.id) }
        dao.deleteAll()
        pictures.listFiles()?.forEach { it.delete() }
    }

    /** The packages with this number, newest first; if there are none, those of the same product in another packing, such as the box a single pod came in. */
    fun known(upc: String): List<MedPackage> = packages.value.orEmpty().let { all -> all.filter { it.hasCode(upc) }.ifEmpty { all.filter { Codes.sameItem(it.upc, upc) } } }.sortedByDescending { it.updatedAt }

    /** [gtin] is the barcode number of [packages] too, from now on. */
    suspend fun addCode(packages: List<MedPackage>, gtin: String) = withContext(Dispatchers.IO) {
        for (old in packages) {
            val p = dao.get(old.id)?.takeIf { !it.hasCode(gtin) } ?: continue
            dao.update(if (p.upc.isEmpty()) p.copy(upc = gtin, updatedAt = System.currentTimeMillis()) else p.copy(codes = "${p.codes} $gtin".trim(), updatedAt = System.currentTimeMillis()))
        }
        SyncWorker.runNow(app, changed = true)
    }

    /** The newest package with this DIN: what was checked once needn't be looked up again. */
    fun knownDin(din: String): MedPackage? = packages.value.orEmpty().filter { it.din == din }.maxByOrNull { it.updatedAt }
}
