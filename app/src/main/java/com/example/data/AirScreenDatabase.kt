package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WindowDao {
    @Query("SELECT * FROM spatial_windows ORDER BY sortOrder ASC, updatedAtMillis ASC")
    fun observeWindows(): Flow<List<WindowConfig>>

    @Query("SELECT * FROM spatial_windows ORDER BY sortOrder ASC, updatedAtMillis ASC")
    suspend fun getAllWindows(): List<WindowConfig>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWindow(window: WindowConfig)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(windows: List<WindowConfig>)

    @Update
    suspend fun updateWindow(window: WindowConfig)

    @Query("DELETE FROM spatial_windows WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM spatial_windows")
    suspend fun clearAll()
}

@Database(entities = [WindowConfig::class], version = 1, exportSchema = false)
abstract class AirScreenDatabase : RoomDatabase() {
    abstract fun windowDao(): WindowDao

    companion object {
        @Volatile
        private var instance: AirScreenDatabase? = null

        fun getInstance(context: Context): AirScreenDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AirScreenDatabase::class.java,
                    "airscreens.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
