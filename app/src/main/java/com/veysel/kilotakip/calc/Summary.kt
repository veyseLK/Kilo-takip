package com.veysel.kilotakip.calc

import com.veysel.kilotakip.data.DailyActivity
import com.veysel.kilotakip.data.DayStatus
import com.veysel.kilotakip.data.Exercise
import com.veysel.kilotakip.data.FoodEntry
import com.veysel.kilotakip.data.Goal
import com.veysel.kilotakip.data.Profile
import com.veysel.kilotakip.data.WeighIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class StepSource { AUTO, MANUAL, ASSUMED }

data class DaySummary(
    val date: LocalDate,
    val dayNumber: Int,
    val goal: Goal,
    val intakeKcal: Int,
    val remainingKcal: Int,
    val proteinG: Double,
    val proteinMissing: Int,
    val fiberG: Double,
    val fiberMissing: Int,
    val foodCount: Int,
    val steps: Long,
    val stepSource: StepSource,
    val distanceKm: Double,
    val walkKcal: Int,
    val usualWalkKcal: Int,
    val exerciseKcal: Int,
    val exercisesInSteps: Int,
    val usualDayKcal: Int,
    val baseKcal: Int,
    val expenditureKcal: Int,
    val deficitKcal: Int,
    val complete: Boolean,
    val lastSync: Long?,
    val weightKg: Double,
)

data class Cumulative(
    val deficitKcal: Int,
    val completeDays: Int,
    val totalDays: Int,
    val assumedStepDays: Int,
)

sealed interface Eta {
    data class Range(val earliest: LocalDate, val latest: LocalDate) : Eta
    data object Reached : Eta
    data object NotEnoughData : Eta
    data object NotLosing : Eta
}

data class BodyComp(val date: String, val weightKg: Double, val bodyFatPct: Double, val fatKg: Double, val leanKg: Double)

/** Bütün verinin bellekteki kopyası; tüm hesaplar buradan yapılır (kişisel kullanım, veri küçük). */
class Snapshot(
    val profile: Profile,
    goals: List<Goal>,
    val weighIns: List<WeighIn>,
    val foods: List<FoodEntry>,
    val exercises: List<Exercise>,
    val activity: Map<String, DailyActivity>,
    val status: Map<String, DayStatus>,
) {
    val goals: List<Goal> = goals.sortedWith(compareBy({ it.effectiveFrom }, { it.id }))
    private val foodsByDate = foods.groupBy { it.date }
    private val exByDate = exercises.groupBy { it.date }
    val startDate: LocalDate = LocalDate.parse(profile.startDate)

    fun foodsOn(date: LocalDate): List<FoodEntry> = foodsByDate[date.toString()].orEmpty().sortedBy { it.time }
    fun exercisesOn(date: LocalDate): List<Exercise> = exByDate[date.toString()].orEmpty().sortedBy { it.startTime }

    fun goalOn(date: LocalDate): Goal {
        val d = date.toString()
        return goals.lastOrNull { it.effectiveFrom <= d } ?: goals.firstOrNull() ?: Goal(
            effectiveFrom = profile.startDate, targetWeightKg = profile.startWeightKg,
            dailyKcal = 2000, proteinG = null, fiberG = null, weeklyRateKg = 0.4,
        )
    }

    /** O güne kadarki son tartı; yoksa başlangıç kilosu. */
    fun weightOn(date: LocalDate): Double {
        val d = date.toString()
        return weighIns.lastOrNull { it.date <= d }?.weightKg ?: profile.startWeightKg
    }

    fun ageOn(date: LocalDate): Int = date.year - profile.birthYear

    fun dayNumber(date: LocalDate): Int = ChronoUnit.DAYS.between(startDate, date).toInt() + 1

    fun exerciseKcal(e: Exercise, weightKg: Double): Int =
        if (e.countedInSteps) 0 else (e.manualKcal ?: Calc.exerciseNetKcal(e.met, weightKg, e.minutes).roundToInt())

    fun summary(date: LocalDate): DaySummary {
        val p = profile
        val goal = goalOn(date)
        val weight = weightOn(date)
        val foods = foodsOn(date)
        val intake = foods.sumOf { it.kcal }

        val act = activity[date.toString()]
        val manual: Long? = act?.manualSteps
        val auto: Long? = act?.autoSteps
        val steps: Long
        val source: StepSource
        if (manual != null) {
            steps = manual; source = StepSource.MANUAL
        } else if (auto != null) {
            steps = auto; source = StepSource.AUTO
        } else {
            steps = p.refSteps.toLong(); source = StepSource.ASSUMED
        }

        val usualDay = Calc.bmr(weight, p.heightCm, ageOn(date), p.male) * p.activityFactor
        val usualWalk = Calc.walkKcal(weight, p.refSteps.toLong(), p.stepLengthM)
        val base = usualDay - usualWalk
        val walk = Calc.walkKcal(weight, steps, p.stepLengthM)
        val ex = exercisesOn(date)
        val exKcal = ex.sumOf { exerciseKcal(it, weight) }
        val expenditure = base + walk + exKcal

        return DaySummary(
            date = date,
            dayNumber = dayNumber(date),
            goal = goal,
            intakeKcal = intake,
            remainingKcal = goal.dailyKcal - intake,
            proteinG = foods.sumOf { it.proteinG ?: 0.0 },
            proteinMissing = foods.count { it.proteinG == null },
            fiberG = foods.sumOf { it.fiberG ?: 0.0 },
            fiberMissing = foods.count { it.fiberG == null },
            foodCount = foods.size,
            steps = steps,
            stepSource = source,
            distanceKm = Calc.distanceKm(steps, p.stepLengthM),
            walkKcal = walk.roundToInt(),
            usualWalkKcal = usualWalk.roundToInt(),
            exerciseKcal = exKcal,
            exercisesInSteps = ex.count { it.countedInSteps },
            usualDayKcal = usualDay.roundToInt(),
            baseKcal = base.roundToInt(),
            expenditureKcal = expenditure.roundToInt(),
            deficitKcal = (expenditure - intake).roundToInt(),
            complete = status[date.toString()]?.complete == true,
            lastSync = act?.lastSync,
            weightKg = weight,
        )
    }

    /** Yalnızca yeme kaydı tamamlanmış günlerin toplam açığı. Tamamlanan günün dondurulmuş değeri kullanılır. */
    fun cumulative(today: LocalDate): Cumulative {
        var sum = 0
        var complete = 0
        var assumed = 0
        var total = 0
        var d = startDate
        while (!d.isAfter(today)) {
            total++
            val st = status[d.toString()]
            if (st?.complete == true) {
                complete++
                sum += st.deficitKcal ?: summary(d).deficitKcal
                val wasAssumed = if (st.deficitKcal != null) st.stepsAssumed else summary(d).stepSource == StepSource.ASSUMED
                if (wasAssumed) assumed++
            }
            d = d.plusDays(1)
        }
        return Cumulative(sum, complete, total, assumed)
    }

    /** Güncel trend kilosu: son 7 günün tartı ortalaması; yoksa son tartı. */
    fun trendWeight(today: LocalDate): Double? {
        val from = today.minusDays(6).toString()
        val t = today.toString()
        val recent = weighIns.filter { it.date in from..t }
        if (recent.isNotEmpty()) return recent.map { it.weightKg }.average()
        return weighIns.lastOrNull { it.date <= t }?.weightKg
    }

    /**
     * Hedef tarihi: son 28 günün tartılarına doğrusal trend uydurulur.
     * En az 6 tartı ve 14 günlük aralık gerekir. Eğimin ± standart hatası tarih aralığını verir.
     */
    fun eta(today: LocalDate): Eta {
        val goal = goalOn(today)
        val trend = trendWeight(today) ?: return Eta.NotEnoughData
        val remaining = trend - goal.targetWeightKg
        if (remaining <= 0) return Eta.Reached
        val from = today.minusDays(27).toString()
        val pts = weighIns.filter { it.date in from..today.toString() }
            .map { LocalDate.parse(it.date).toEpochDay().toDouble() to it.weightKg }
        if (pts.size < 6) return Eta.NotEnoughData
        val span = pts.maxOf { it.first } - pts.minOf { it.first }
        if (span < 14) return Eta.NotEnoughData
        val reg = linearRegression(pts) ?: return Eta.NotEnoughData
        val (slope, se) = reg
        if (slope >= -0.005) return Eta.NotLosing          // haftada ~35 g'dan yavaş: durağan
        val fast = slope - se
        val slow = slope + se
        if (slow >= -0.002) return Eta.NotEnoughData        // tutarsız: aralık sonsuza uzanıyor
        val earliest = today.plusDays((remaining / -fast).roundToInt().toLong())
        val latest = today.plusDays((remaining / -slow).roundToInt().toLong())
        return Eta.Range(earliest, latest)
    }

    /** Haftalık (pazartesi başlangıçlı) tartı ortalamaları, eskiden yeniye. */
    fun weeklyAverages(): List<Pair<LocalDate, Double>> =
        weighIns.groupBy { LocalDate.parse(it.date).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .map { (week, l) -> week to l.map { it.weightKg }.average() }
            .sortedBy { it.first }

    fun bodyComps(): List<BodyComp> = weighIns.mapNotNull { w ->
        val bf = Calc.navyBodyFat(profile.male, profile.heightCm, w.waistCm, w.neckCm, w.hipCm) ?: return@mapNotNull null
        val fat = w.weightKg * bf / 100.0
        BodyComp(w.date, w.weightKg, bf, fat, w.weightKg - fat)
    }

    companion object {
        /** En küçük kareler: (eğim, eğimin standart hatası). */
        fun linearRegression(pts: List<Pair<Double, Double>>): Pair<Double, Double>? {
            val n = pts.size
            if (n < 3) return null
            val mx = pts.sumOf { it.first } / n
            val my = pts.sumOf { it.second } / n
            val sxx = pts.sumOf { (it.first - mx) * (it.first - mx) }
            if (sxx <= 0) return null
            val sxy = pts.sumOf { (it.first - mx) * (it.second - my) }
            val b = sxy / sxx
            val a = my - b * mx
            val sse = pts.sumOf { val r = it.second - (a + b * it.first); r * r }
            val se = sqrt(sse / (n - 2)) / sqrt(sxx)
            return b to se
        }
    }
}
