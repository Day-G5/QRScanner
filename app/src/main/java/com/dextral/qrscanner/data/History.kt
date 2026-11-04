package com.dextral.qrscanner.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** [kind] is "SCANNED" or "CREATED"; [type] is a [com.dextral.qrscanner.scan.CodeType] name; [format] a CodeFormat name. */
@Entity(tableName = "history", indices = [Index("timestampMs"), Index("favorite")])
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val format: String,
    val type: String,
    val content: String,
    val title: String,
    val favorite: Boolean = false,
    val timestampMs: Long,
) {
    companion object {
        const val SCANNED = "SCANNED"
        const val CREATED = "CREATED"
    }
}

@Dao
interface HistoryDao {
    /** [query] is matched (case-insensitively) against content and title; pass "" for everything. */
    @Query(
        "SELECT * FROM history WHERE (:favoritesOnly = 0 OR favorite = 1) AND " +
            "(:query = '' OR content LIKE '%' || :query || '%' ESCAPE '\\' OR title LIKE '%' || :query || '%' ESCAPE '\\') " +
            "ORDER BY timestampMs DESC, id DESC"
    )
    fun observe(query: String, favoritesOnly: Boolean): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY timestampMs DESC, id DESC")
    suspend fun getAll(): List<HistoryEntity>

    @Insert
    suspend fun insert(entity: HistoryEntity): Long

    @Query("UPDATE history SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM history WHERE favorite = 0")
    suspend fun deleteNonFavorites()

    @Query("DELETE FROM history")
    suspend fun deleteAll()
}

@Database(entities = [HistoryEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "qrscanner.db").build()
    }
}

class HistoryRepository(private val dao: HistoryDao) {
    fun observe(query: String, favoritesOnly: Boolean): Flow<List<HistoryEntity>> =
        dao.observe(escapeLike(query.trim()), favoritesOnly)

    suspend fun add(entity: HistoryEntity): Long = dao.insert(entity)
    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun clear(keepFavorites: Boolean) = if (keepFavorites) dao.deleteNonFavorites() else dao.deleteAll()
    suspend fun all(): List<HistoryEntity> = dao.getAll()

    companion object {
        /** Escapes LIKE wildcards so user input is matched literally (the query uses ESCAPE '\'). */
        fun escapeLike(s: String): String = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    }
}
