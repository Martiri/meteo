package it.franco.meteo.data.local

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

@Entity(tableName = "favorite_locations")
data class FavoriteLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val isCurrentGps: Boolean,
    val isDefault: Boolean,
    val sortOrder: Int
)

@Entity(tableName = "weather_cache")
data class WeatherCacheEntity(
    @PrimaryKey val locationKey: String,
    val bundleJson: String,
    val fetchedAtEpochMs: Long
)

@Dao
interface LocationDao {
    @Query("SELECT * FROM favorite_locations ORDER BY isCurrentGps DESC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<FavoriteLocationEntity>>

    @Query("SELECT * FROM favorite_locations ORDER BY isCurrentGps DESC, sortOrder ASC, id ASC")
    suspend fun getAll(): List<FavoriteLocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteLocationEntity): Long

    @Query("DELETE FROM favorite_locations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM favorite_locations WHERE isCurrentGps = 1")
    suspend fun clearGpsLocation()
}

@Dao
interface WeatherCacheDao {
    @Query("SELECT * FROM weather_cache WHERE locationKey = :key LIMIT 1")
    suspend fun getByKey(key: String): WeatherCacheEntity?

    @Query("SELECT * FROM weather_cache ORDER BY fetchedAtEpochMs DESC LIMIT 1")
    suspend fun getLatest(): WeatherCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WeatherCacheEntity)
}

@Database(
    entities = [FavoriteLocationEntity::class, WeatherCacheEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun locationDao(): LocationDao
    abstract fun weatherCacheDao(): WeatherCacheDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "meteo_db"
                ).build().also { instance = it }
            }
        }
    }
}
