package com.example.shieldguard.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit

@Entity(tableName = "scan_records")
data class ScanRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val kind: String,        // QUICK_SCAN, APP, FILE
    val target: String,
    val score: Int,
    val verdict: String,     // SAFE, WARNING, CRITICAL
    val detail: String,
)

@Dao
interface ScanDao {
    @Insert
    suspend fun insert(record: ScanRecord): Long

    @Query("SELECT * FROM scan_records ORDER BY timestamp DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<ScanRecord>>

    @Query("SELECT MAX(timestamp) FROM scan_records WHERE kind = 'QUICK_SCAN'")
    suspend fun lastQuickScanAt(): Long?

    @Query("DELETE FROM scan_records")
    suspend fun clear()
}

// TODO: encrypt at rest (SQLCipher or a Keystore-wrapped key) before storing anything sensitive.
@Database(entities = [ScanRecord::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scanDao(): ScanDao
}

class ScanHistoryRepository(private val dao: ScanDao) {

    fun recent(limit: Int = 50): Flow<List<ScanRecord>> = dao.recent(limit)

    suspend fun daysSinceLastQuickScan(now: Long = System.currentTimeMillis()): Int? =
        dao.lastQuickScanAt()?.let { TimeUnit.MILLISECONDS.toDays(now - it).toInt() }

    suspend fun record(kind: String, target: String, score: Int, verdict: String, detail: String) {
        dao.insert(
            ScanRecord(
                timestamp = System.currentTimeMillis(),
                kind = kind,
                target = target,
                score = score,
                verdict = verdict,
                detail = detail,
            ),
        )
    }

    suspend fun clear() = dao.clear()
}
