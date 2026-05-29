package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "pdf_history")
data class PDFHistory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val operationType: String, // VIEW, MERGE, SPLIT, COMPRESS, IMAGE, ROTATE, PROTECT, WATERMARK
    val fileName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val details: String,
    val filePath: String? = null
)

@Dao
interface PDFHistoryDao {
    @Query("SELECT * FROM pdf_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<PDFHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: PDFHistory)

    @Query("DELETE FROM pdf_history WHERE id = :id")
    suspend fun deleteHistory(id: Int)

    @Query("DELETE FROM pdf_history")
    suspend fun clearAllHistory()
}

@Database(entities = [PDFHistory::class], version = 1, exportSchema = false)
abstract class PDFDatabase : RoomDatabase() {
    abstract fun pdfHistoryDao(): PDFHistoryDao
}

class PDFRepository(private val dao: PDFHistoryDao) {
    val allHistory: Flow<List<PDFHistory>> = dao.getAllHistory()

    suspend fun insert(history: PDFHistory) {
        dao.insertHistory(history)
    }

    suspend fun delete(id: Int) {
        dao.deleteHistory(id)
    }

    suspend fun clearAll() {
        dao.clearAllHistory()
    }
}
