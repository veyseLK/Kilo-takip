package com.veysel.kilotakip.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Tek satırlık profil (id = 0). Tarihler "yyyy-MM-dd" metni olarak tutulur. */
@Entity(tableName = "profile")
data class Profile(
    @PrimaryKey val id: Int = 0,
    val startDate: String,
    val birthYear: Int,
    val male: Boolean,
    val heightCm: Double,
    val startWeightKg: Double,
    val activityFactor: Double,
    val refSteps: Int,
    val stepLengthM: Double,
)

/** Hedef geçmişi: her kayıt effectiveFrom tarihinden itibaren geçerli. Eski günler eski hedefi kullanır. */
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val effectiveFrom: String,
    val targetWeightKg: Double,
    val dailyKcal: Int,
    val proteinG: Int?,
    val fiberG: Int?,
    val weeklyRateKg: Double,
)

@Entity(tableName = "weighins", indices = [Index("date")])
data class WeighIn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val time: Long,
    val weightKg: Double,
    val waistCm: Double?,
    val neckCm: Double?,
    val hipCm: Double?,
)

@Entity(tableName = "foods", indices = [Index("date")])
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val time: Long,
    val meal: String,
    val name: String,
    val amount: Double?,
    val unit: String?,
    val kcal: Int,
    val proteinG: Double?,
    val fiberG: Double?,
    val favoriteId: Long?,
)

/** Favori: değerleri kayda kopyalanır; favori sonradan değişse de geçmiş kayıtlar değişmez. */
@Entity(tableName = "favorites")
data class Favorite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Double,
    val unit: String,
    val kcal: Int,
    val proteinG: Double?,
    val fiberG: Double?,
    val useCount: Int = 0,
    val lastUsed: Long = 0,
)

@Entity(tableName = "exercises", indices = [Index("date")])
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val startTime: Long,
    val type: String,
    val minutes: Int,
    val intensity: Int,
    val met: Double,
    val manualKcal: Int?,
    /** Adım üreten egzersizde telefon yanındaysa true: kalorisi adımlardan zaten sayılır, ayrıca eklenmez. */
    val countedInSteps: Boolean,
)

@Entity(tableName = "activity")
data class DailyActivity(
    @PrimaryKey val date: String,
    val autoSteps: Long?,
    val manualSteps: Long?,
    val lastSync: Long?,
)

/** Gün durumu. Gün tamamlanınca o günün hesabı dondurulur; profil/hedef değişse de toplam açık değişmez. */
@Entity(tableName = "daystatus")
data class DayStatus(
    @PrimaryKey val date: String,
    val complete: Boolean,
    val intakeKcal: Int? = null,
    val expenditureKcal: Int? = null,
    val deficitKcal: Int? = null,
    val stepsAssumed: Boolean = false,
    val formulaVersion: Int = 1,
)
