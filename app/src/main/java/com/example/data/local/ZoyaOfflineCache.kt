package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_notes")
data class CachedNoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val category: String,
    val updatedAtMillis: Long
)

@Dao
interface CachedNoteDao {
    @Query("SELECT * FROM cached_notes ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<CachedNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedNoteEntity>)

    @Query("DELETE FROM cached_notes")
    suspend fun clearAll()
}

@Database(entities = [CachedNoteEntity::class], version = 1, exportSchema = false)
abstract class ZoyaLocalDatabase : RoomDatabase() {
    abstract fun cachedNoteDao(): CachedNoteDao

    companion object {
        @Volatile
        private var INSTANCE: ZoyaLocalDatabase? = null

        fun getInstance(context: Context): ZoyaLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZoyaLocalDatabase::class.java,
                    "zoya_offline_cache.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
