package com.antonio.mimiplayer.data

import android.content.Context
import androidx.room.*

@Entity(tableName = "favorites")
data class FavoriteEntity(@PrimaryKey val songKey: String, val addedAt: Long)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val songKeysJson: String
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val songKey: String,
    val playCount: Int,
    val lastPlayedAt: Long
)

@Dao
interface MimiDao {
    @Query("SELECT * FROM favorites") suspend fun favorites(): List<FavoriteEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(favorite: FavoriteEntity)
    @Query("SELECT * FROM playlists") suspend fun playlists(): List<PlaylistEntity>
    @Insert suspend fun insertPlaylist(playlist: PlaylistEntity)
    @Query("SELECT * FROM history ORDER BY playCount DESC")
    suspend fun history(): List<HistoryEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entry: HistoryEntity)
    @Query("SELECT COUNT(*) FROM favorites") suspend fun favoriteCount(): Int
}

@Database(
    entities = [FavoriteEntity::class, PlaylistEntity::class, HistoryEntity::class],
    version = 1, exportSchema = false
)
abstract class MimiDatabase : RoomDatabase() {
    abstract fun dao(): MimiDao

    companion object {
        @Volatile private var instance: MimiDatabase? = null
        fun get(context: Context): MimiDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, MimiDatabase::class.java, "mimi.db"
            ).build().also { instance = it }
        }
    }
}
