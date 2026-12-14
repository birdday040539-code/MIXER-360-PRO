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

@Entity(tableName = "presets")
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val category: String = "Console",
    val payloadJson: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "scenes")
data class SceneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sceneNumber: Int,
    val name: String,
    val payloadJson: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface MixerDao {
    @Query("SELECT * FROM presets ORDER BY updatedAtMs DESC")
    fun observePresets(): Flow<List<PresetEntity>>

    @Query("SELECT COUNT(*) FROM presets")
    suspend fun getPresetCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: PresetEntity): Long

    @Query("UPDATE presets SET name = :newName, updatedAtMs = :updatedAt WHERE id = :id")
    suspend fun renamePreset(id: Long, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM presets WHERE id = :id")
    suspend fun deletePreset(id: Long)

    @Query("SELECT * FROM scenes ORDER BY sceneNumber ASC, updatedAtMs DESC")
    fun observeScenes(): Flow<List<SceneEntity>>

    @Query("SELECT COUNT(*) FROM scenes")
    suspend fun getSceneCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScene(scene: SceneEntity): Long

    @Query("UPDATE scenes SET name = :newName, updatedAtMs = :updatedAt WHERE id = :id")
    suspend fun renameScene(id: Long, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM scenes WHERE id = :id")
    suspend fun deleteScene(id: Long)
}

@Database(
    entities = [PresetEntity::class, SceneEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MixerDatabase : RoomDatabase() {
    abstract fun mixerDao(): MixerDao

    companion object {
        @Volatile
        private var INSTANCE: MixerDatabase? = null

        fun getInstance(context: Context): MixerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MixerDatabase::class.java,
                    "mixer_360_pro.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
