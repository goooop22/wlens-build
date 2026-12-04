package com.wannoous.wlens.data

import android.content.Context
import androidx.room.*
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ShotDao {
    @Query("SELECT * FROM screenshots WHERE trashed = 0 ORDER BY dateAdded DESC")
    fun allFlow(): Flow<List<Shot>>

    /** Cheap "something changed" signal: Room re-runs it after every write to the table; the value is not used. */
    @Query("SELECT COUNT(*) FROM screenshots")
    fun tickFlow(): Flow<Int>

    /** The grid list: every column except the OCR text (kept out of memory; read on demand with textFlow/textsFor). */
    @Query("SELECT id, uri, name, path, dateAdded, width, height, sizeBytes, '' AS text, ocrDone, langFlags, category, catManual, trashed, textSig, starred, phash, catRule, catRuleWords FROM screenshots WHERE trashed = 0 ORDER BY dateAdded DESC")
    suspend fun allLightOnce(): List<Shot>

    @Query("SELECT text FROM screenshots WHERE id = :id")
    fun textFlow(id: Long): Flow<String?>

    @Query("SELECT id, text FROM screenshots WHERE id IN (:ids)")
    suspend fun textsFor(ids: List<Long>): List<IdText>

    @Query("SELECT id, text FROM screenshots WHERE trashed = 0 AND text != ''")
    suspend fun textsOnce(): List<IdText>

    @Query("SELECT COUNT(*) FROM screenshots WHERE ocrDone = 0 AND trashed = 0 AND id IN (:ids)")
    suspend fun pendingAmong(ids: List<Long>): Int

    @Query("SELECT * FROM screenshots WHERE trashed = 1 ORDER BY dateAdded DESC")
    fun trashFlow(): Flow<List<Shot>>

    @Query("SELECT * FROM screenshots WHERE id = :id")
    suspend fun byId(id: Long): Shot?

    @Query("SELECT id, dateAdded, trashed FROM screenshots")
    suspend fun indexState(): List<ShotState>

    @Query("SELECT * FROM screenshots WHERE ocrDone = 0 AND trashed = 0 ORDER BY dateAdded DESC LIMIT :limit")
    suspend fun pendingOcr(limit: Int): List<Shot>

    /** Unread shots, those in [prefix] (a chosen folder) first, then newest first. */
    @Query("SELECT * FROM screenshots WHERE ocrDone = 0 AND trashed = 0 ORDER BY CASE WHEN path IN (:paths) THEN 0 ELSE 1 END, dateAdded DESC LIMIT :limit")
    suspend fun pendingOcrPrio(paths: List<String>, limit: Int): List<Shot>

    @Query("SELECT path, COUNT(*) AS c FROM screenshots WHERE trashed = 0 GROUP BY path ORDER BY c DESC")
    fun foldersFlow(): Flow<List<FolderCount>>

    @Query("SELECT COUNT(*) FROM screenshots WHERE ocrDone = 0 AND trashed = 0")
    fun pendingCountFlow(): Flow<Int>

    @Query("SELECT id FROM screenshots WHERE ocrDone = 0 AND trashed = 0")
    fun pendingIdsFlow(): Flow<List<Long>>

    /** An already-read shot with the same fingerprint, size and dimensions (an exact copy), if any. */
    @Query("SELECT * FROM screenshots WHERE phash = :ph AND sizeBytes = :sz AND width = :w AND height = :h AND ocrDone = 1 AND catManual = 0 AND id != :id AND trashed = 0 LIMIT 1")
    suspend fun exactCopyOf(ph: String, sz: Long, w: Int, h: Int, id: Long): Shot?

    @Query("UPDATE screenshots SET ocrDone = 0, text = '', textSig = '', phash = ''")
    suspend fun resetOcrAll(): Int

    @Query("UPDATE screenshots SET ocrDone = 0, text = '', textSig = '', phash = '' WHERE path = :path")
    suspend fun resetOcrPath(path: String): Int

    @Query("SELECT * FROM screenshots")
    suspend fun allOnce(): List<Shot>

    /** Restore merge: overwrite the index fields of a row the fresh scan already created. */
    @Query("UPDATE screenshots SET text = :text, ocrDone = :ocrDone, langFlags = :langFlags, category = :category, catManual = :catManual, textSig = :textSig, phash = :phash, starred = :starred, catRule = :catRule, catRuleWords = :catRuleWords WHERE id = :id")
    suspend fun restoreRow(id: Long, text: String, ocrDone: Boolean, langFlags: Int, category: String?, catManual: Boolean, textSig: String, phash: String, starred: Boolean, catRule: String?, catRuleWords: String): Int

    /** A rule filed this shot by keyword match. */
    @Query("UPDATE screenshots SET category = :cat, catRule = :rule, catRuleWords = :words WHERE id = :id")
    suspend fun fileByRule(id: Long, cat: String, rule: String, words: String): Int

    /** Undo a rule filing: out of the group, and manual so no rule files it again. */
    @Query("UPDATE screenshots SET category = NULL, catManual = 1, catRule = NULL, catRuleWords = '' WHERE id = :id")
    suspend fun undoRuleFiling(id: Long): Int

    /** Re-read only shots currently filed under a chat section (keeps their text until the new pass finishes). */
    @Query("UPDATE screenshots SET ocrDone = 0 WHERE category IN ('chats','whatsapp','telegram','messenger','fblite')")
    suspend fun resetChatShots(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(s: Shot)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(s: Shot): Long

    /** One transaction for a whole batch of new shots (the per-row version cost a transaction each). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(list: List<Shot>): List<Long>

    /** id and text length of every shot that has text: lets the data-type index reread only rows whose text changed. */
    @Query("SELECT id, length(text) AS n FROM screenshots WHERE trashed = 0 AND text != ''")
    suspend fun textLengths(): List<IdLen>

    @Query("DELETE FROM screenshots WHERE id = :id")
    suspend fun delete(id: Long)

    /** In-app trash no longer exists: a row still marked trashed is a delete that never finished (app closed during the undo window). */
    @Query("UPDATE screenshots SET trashed = 0 WHERE trashed = 1")
    suspend fun untrashAll()

    @Query("UPDATE screenshots SET trashed = :trashed WHERE id IN (:ids)")
    suspend fun setTrashed(ids: List<Long>, trashed: Boolean)

    @Query("UPDATE screenshots SET starred = :v WHERE id = :id")
    suspend fun setStarred(id: Long, v: Boolean)

    @Query("UPDATE screenshots SET category = 'qr', catRule = NULL, catRuleWords = '' WHERE id = :id AND catManual = 0 AND catRule IS NULL AND (category IS NULL OR category NOT IN ('chats','whatsapp','telegram','messenger','fblite'))")
    suspend fun fileQr(id: Long): Int

    @Query("UPDATE screenshots SET category = :cat, catManual = :manual WHERE id = :id")
    suspend fun setCategory(id: Long, cat: String?, manual: Boolean)

    /** Snapshot of the current filing, for undoing a bulk move. */
    @Query("SELECT id, category, catManual FROM screenshots WHERE id IN (:ids)")
    suspend fun catStates(ids: List<Long>): List<CatState>

    /** Bulk move: manual filing sticks (no rule re-files them); any old rule attribution is cleared. Null = no section. */
    @Query("UPDATE screenshots SET category = :cat, catManual = 1, catRule = NULL, catRuleWords = '' WHERE id IN (:ids)")
    suspend fun moveToSection(ids: List<Long>, cat: String?)

    /** id -> stored folder path, for healing rows whose path is empty or stale (the scanner never rewrites it otherwise). */
    @Query("SELECT id, path FROM screenshots")
    suspend fun pathMap(): List<ShotPath>
    @Query("SELECT id, path, ocrDone FROM screenshots WHERE trashed = 0")
    suspend fun pathOcr(): List<PathOcr>

    @Query("UPDATE screenshots SET path = :path WHERE id = :id")
    suspend fun setPath(id: Long, path: String)

    @Query("SELECT category, COUNT(*) AS c FROM screenshots WHERE trashed = 0 AND category IS NOT NULL GROUP BY category")
    fun categoryCountsFlow(): Flow<List<CatCount>>

    @RawQuery(observedEntities = [Shot::class])
    suspend fun rawSearch(q: androidx.sqlite.db.SupportSQLiteQuery): List<Shot>

    @Query("SELECT * FROM screenshots WHERE trashed = 0 AND dateAdded >= :since ORDER BY dateAdded DESC")
    suspend fun since(since: Long): List<Shot>

    @Query("SELECT * FROM screenshots WHERE trashed = 0 AND textSig != '' AND textSig IN (SELECT textSig FROM screenshots WHERE trashed = 0 AND textSig != '' GROUP BY textSig HAVING COUNT(*) > 1) ORDER BY dateAdded DESC")
    suspend fun duplicates(): List<Shot>

    @Query("SELECT COUNT(*) FROM screenshots WHERE trashed = 0")
    fun countFlow(): Flow<Int>
}

data class IdText(val id: Long, val text: String)
data class IdLen(val id: Long, val n: Int)

data class ShotState(val id: Long, val dateAdded: Long, val trashed: Boolean)
data class CatCount(val category: String?, val c: Int)
data class FolderCount(val path: String, val c: Int)
data class CatState(val id: Long, val category: String?, val catManual: Boolean)
data class ShotPath(val id: Long, val path: String)
data class PathOcr(val id: Long, val path: String, val ocrDone: Boolean)

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections")
    fun allFlow(): Flow<List<Collection>>

    @Query("SELECT * FROM collections")
    suspend fun allOnce(): List<Collection>

    @Query("UPDATE collections SET nameAr = :name, nameEn = :name, keywords = :keywords, matchAll = :matchAll, rulesOn = :rulesOn WHERE `key` = :key AND custom = 1")
    suspend fun updateCustom(key: String, name: String, keywords: String, matchAll: Boolean, rulesOn: Boolean): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(c: Collection)

    @Query("DELETE FROM collections WHERE `key` = :key AND custom = 1")
    suspend fun deleteCustom(key: String)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags WHERE shotId = :shotId")
    fun forShotFlow(shotId: Long): Flow<List<Tag>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(t: Tag)

    @Query("DELETE FROM tags WHERE shotId = :shotId AND tag = :tag")
    suspend fun remove(shotId: Long, tag: String)

    @Query("DELETE FROM tags WHERE shotId = :shotId")
    suspend fun clearShot(shotId: Long)

    @Query("SELECT * FROM tags")
    suspend fun allOnce(): List<Tag>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addAll(tags: List<Tag>)

    @Query("DELETE FROM tags")
    suspend fun clearAll()
}

@Database(entities = [Shot::class, Collection::class, Tag::class], version = 4, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun shots(): ShotDao
    abstract fun collections(): CollectionDao
    abstract fun tags(): TagDao

    companion object {
        @Volatile private var inst: AppDb? = null

        val DEFAULT_COLLECTIONS = listOf(
            Collection("receipts", "إيصالات وفواتير", "Receipts & bills"),
            Collection("chats", "محادثات", "Chats"),
            Collection("links", "روابط ومقالات", "Links & articles"),
            Collection("codes", "أكواد وكلمات سر", "Codes & passwords"),
            Collection("maps", "خرائط وعناوين", "Maps & addresses"),
            Collection("study", "دراسة ومحاضرات", "Study & lectures"),
            Collection("tickets", "تذاكر وحجوزات", "Tickets & bookings"),
            Collection("qr", "رموز QR", "QR codes")
        )

        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE screenshots ADD COLUMN starred INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE screenshots ADD COLUMN phash TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE collections ADD COLUMN keywords TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE collections ADD COLUMN matchAll INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE collections ADD COLUMN rulesOn INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE screenshots ADD COLUMN catRule TEXT")
                db.execSQL("ALTER TABLE screenshots ADD COLUMN catRuleWords TEXT NOT NULL DEFAULT ''")
            }
        }
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // in-app trash removed: purge rows already marked trashed (files stay in the system trash)
                db.execSQL("DELETE FROM screenshots WHERE trashed = 1")
            }
        }

        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "wlens.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS shots_fts USING fts4(name, text)")
                    }
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS shots_fts USING fts4(name, text)")
                    }
                })
                .build().also { inst = it }
        }

        fun ftsUpsert(db: AppDb, id: Long, name: String, text: String) {
            val w = db.openHelper.writableDatabase
            w.execSQL("DELETE FROM shots_fts WHERE rowid = ?", arrayOf<Any>(id))
            w.execSQL("INSERT INTO shots_fts(rowid, name, text) VALUES(?,?,?)", arrayOf(id, name, text))
        }

        fun ftsDelete(db: AppDb, id: Long) {
            db.openHelper.writableDatabase.execSQL("DELETE FROM shots_fts WHERE rowid = ?", arrayOf<Any>(id))
        }
    }
}
