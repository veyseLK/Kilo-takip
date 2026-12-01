package com.veysel.kilotakip.calc

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Şartnamedeki formüller. Saf fonksiyonlar; birim testleri bunları doğrular. */
object Calc {
    const val KCAL_PER_KG = 7700.0
    const val FORMULA_VERSION = 1

    /** Mifflin–St Jeor dinlenme enerjisi (kcal/gün). */
    fun bmr(weightKg: Double, heightCm: Double, age: Int, male: Boolean): Double =
        10.0 * weightKg + 6.25 * heightCm - 5.0 * age + if (male) 5.0 else -161.0

    /** Başlangıç adım uzunluğu tahmini: boy_m × 0,415. */
    fun defaultStepLengthM(heightCm: Double): Double = heightCm / 100.0 * 0.415

    fun distanceKm(steps: Long, stepLengthM: Double): Double = steps * stepLengthM / 1000.0

    /** Yürüyüşün net kalorisi ≈ 0,5 × kg × km (düz zemin, kaba tahmin). */
    fun walkKcal(weightKg: Double, steps: Long, stepLengthM: Double): Double =
        0.5 * weightKg * distanceKm(steps, stepLengthM)

    /** Net egzersiz kalorisi = max(0, MET − 1) × 3,5 × kg ÷ 200 × dakika. */
    fun exerciseNetKcal(met: Double, weightKg: Double, minutes: Int): Double =
        max(0.0, met - 1.0) * 3.5 * weightKg / 200.0 * minutes

    /**
     * US Navy çevre yöntemi. Girdiler cm; formül inç ile çalışır.
     * Erkek: karın (göbek hizası), boyun, boy. Kadın: bel, kalça, boyun, boy.
     * Geçersiz ölçümde null döner.
     */
    fun navyBodyFat(male: Boolean, heightCm: Double, waistCm: Double?, neckCm: Double?, hipCm: Double?): Double? {
        if (waistCm == null || neckCm == null || heightCm <= 0) return null
        val h = heightCm / 2.54
        val w = waistCm / 2.54
        val n = neckCm / 2.54
        val bf = if (male) {
            val d = w - n
            if (d <= 0) return null
            86.010 * log10(d) - 70.041 * log10(h) + 36.76
        } else {
            if (hipCm == null) return null
            val d = w + hipCm / 2.54 - n
            if (d <= 0) return null
            163.205 * log10(d) - 97.684 * log10(h) - 78.387
        }
        return if (bf in 2.0..60.0) bf else null
    }

    fun kcalFloor(male: Boolean): Int = if (male) 1500 else 1200

    /** Haftada 0,9 kg veya başlangıç kilosunun %1'inden (hangisi düşükse) hızlı hedefte uyarı. */
    fun maxSafeRate(weightKg: Double): Double = min(0.9, weightKg * 0.01)

    data class Suggestion(
        val usualDayKcal: Int,
        val deficitKcal: Int,
        val dailyKcal: Int,
        val floorHit: Boolean,
        val rateTooFast: Boolean,
    )

    /**
     * Önerilen yemek hedefi = olağan gün harcaması − planlanan açık.
     * Alt sınıra çarparsa hedef alt sınırda kalır ve floorHit = true (daha yavaş hız önerilir).
     */
    fun suggestGoal(
        weightKg: Double, heightCm: Double, age: Int, male: Boolean,
        activityFactor: Double, weeklyRateKg: Double,
    ): Suggestion {
        val usual = bmr(weightKg, heightCm, age, male) * activityFactor
        val deficit = weeklyRateKg * KCAL_PER_KG / 7.0
        var kcal = roundTo10(usual - deficit)
        val floor = kcalFloor(male)
        val floorHit = kcal < floor
        if (floorHit) kcal = floor
        return Suggestion(
            usualDayKcal = usual.roundToInt(),
            deficitKcal = deficit.roundToInt(),
            dailyKcal = kcal,
            floorHit = floorHit,
            rateTooFast = weeklyRateKg > maxSafeRate(weightKg) + 1e-9,
        )
    }

    fun roundTo10(x: Double): Int = (x / 10.0).roundToInt() * 10
}

/** Egzersiz türleri: hafif / orta / yoğun MET değerleri (Compendium of Physical Activities'e yakın). */
enum class ExType(val label: String, val mets: DoubleArray, val stepBased: Boolean) {
    WEIGHTS("Ağırlık antrenmanı", doubleArrayOf(3.5, 5.0, 6.0), false),
    CYCLING("Bisiklet", doubleArrayOf(4.0, 6.8, 8.0), false),
    RUNNING("Koşu", doubleArrayOf(7.0, 9.8, 11.5), true),
    TREADMILL("Yürüyüş bandı", doubleArrayOf(3.5, 4.3, 6.0), true),
    WALKING("Tempolu yürüyüş", doubleArrayOf(3.0, 4.3, 5.0), true),
    SWIMMING("Yüzme", doubleArrayOf(5.8, 8.3, 9.8), false),
    OTHER("Diğer", doubleArrayOf(3.0, 5.0, 7.0), false);

    companion object {
        val INTENSITY = listOf("Hafif", "Orta", "Yoğun")
        fun of(name: String): ExType = entries.firstOrNull { it.name == name } ?: OTHER
    }
}
