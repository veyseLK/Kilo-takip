package com.veysel.kilotakip.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Dao
interface KiloDao {
    @Query("SELECT * FROM profile WHERE id = 0")
    suspend fun profile(): Profile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProfile(p: Profile)

    @Query("SELECT * FROM goals ORDER BY effectiveFrom, id")
    suspend fun goals(): List<Goal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveGoal(g: Goal): Long

    @Query("DELETE FROM goals WHERE effectiveFrom = :date")
    suspend fun deleteGoalsOn(date: String)

    @Query("SELECT * FROM weighins ORDER BY date, time")
    suspend fun weighIns(): List<WeighIn>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWeighIn(w: WeighIn): Long

    @Delete
    suspend fun deleteWeighIn(w: WeighIn)

    @Query("SELECT * FROM foods ORDER BY date, time")
    suspend fun foods(): List<FoodEntry>

    @Query("SELECT * FROM foods ORDER BY time DESC LIMIT :limit")
    suspend fun recentFoods(limit: Int): List<FoodEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveFood(f: FoodEntry): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveFoods(f: List<FoodEntry>)

    @Delete
    suspend fun deleteFood(f: FoodEntry)

    @Query("SELECT * FROM favorites ORDER BY useCount DESC, lastUsed DESC, name")
    suspend fun favorites(): List<Favorite>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveFavorite(f: Favorite): Long

    @Delete
    suspend fun deleteFavorite(f: Favorite)

    @Query("SELECT * FROM exercises ORDER BY date, startTime")
    suspend fun exercises(): List<Exercise>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveExercise(e: Exercise): Long

    @Delete
    suspend fun deleteExercise(e: Exercise)

    @Query("SELECT * FROM activity")
    suspend fun activity(): List<DailyActivity>

    @Query("SELECT * FROM activity WHERE date = :date")
    suspend fun activityOn(date: String): DailyActivity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveActivity(a: DailyActivity)

    @Query("SELECT * FROM daystatus")
    suspend fun statuses(): List<DayStatus>

    @Query("SELECT * FROM daystatus WHERE date = :date")
    suspend fun statusOn(date: String): DayStatus?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveStatus(s: DayStatus)

    // --- Yedekten geri yükleme için toplu işlemler ---
    @Query("DELETE FROM profile") suspend fun clearProfile()
    @Query("DELETE FROM goals") suspend fun clearGoals()
    @Query("DELETE FROM weighins") suspend fun clearWeighIns()
    @Query("DELETE FROM foods") suspend fun clearFoods()
    @Query("DELETE FROM favorites") suspend fun clearFavorites()
    @Query("DELETE FROM exercises") suspend fun clearExercises()
    @Query("DELETE FROM activity") suspend fun clearActivity()
    @Query("DELETE FROM daystatus") suspend fun clearStatuses()

    @Insert suspend fun insertGoals(l: List<Goal>)
    @Insert suspend fun insertWeighIns(l: List<WeighIn>)
    @Insert suspend fun insertFoods(l: List<FoodEntry>)
    @Insert suspend fun insertFavorites(l: List<Favorite>)
    @Insert suspend fun insertExercises(l: List<Exercise>)
    @Insert suspend fun insertActivity(l: List<DailyActivity>)
    @Insert suspend fun insertStatuses(l: List<DayStatus>)
}

@Database(
    entities = [
        Profile::class, Goal::class, WeighIn::class, FoodEntry::class, Favorite::class,
        Exercise::class, DailyActivity::class, DayStatus::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): KiloDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kilo.db",
                ).build().also { instance = it }
            }
    }
}
