package com.veysel.kilotakip

import com.veysel.kilotakip.calc.Calc
import com.veysel.kilotakip.calc.Eta
import com.veysel.kilotakip.calc.Snapshot
import com.veysel.kilotakip.calc.StepSource
import com.veysel.kilotakip.data.DailyActivity
import com.veysel.kilotakip.data.DayStatus
import com.veysel.kilotakip.data.Exercise
import com.veysel.kilotakip.data.FoodEntry
import com.veysel.kilotakip.data.Goal
import com.veysel.kilotakip.data.Profile
import com.veysel.kilotakip.data.WeighIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalcTest {
    private val start = LocalDate.of(2026, 12, 1)
    private val profile = Profile(
        startDate = start.toString(), birthYear = 1988, male = true, heightCm = 172.0, startWeightKg = 88.0,
        activityFactor = 1.2, refSteps = 3000, stepLengthM = 0.71,
    )
    private val goal = Goal(1, start.toString(), 78.0, 2000, 130, 30, 0.4)

    private fun snap(
        weighIns: List<WeighIn> = emptyList(), foods: List<FoodEntry> = emptyList(),
        ex: List<Exercise> = emptyList(), act: List<DailyActivity> = emptyList(), st: List<DayStatus> = emptyList(),
    ) = Snapshot(profile, listOf(goal), weighIns, foods, ex, act.associateBy { it.date }, st.associateBy { it.date })

    @Test fun mifflin() {
        // 10*88 + 6.25*172 - 5*38 + 5 = 880 + 1075 - 190 + 5 = 1770
        assertEquals(1770.0, Calc.bmr(88.0, 172.0, 38, true), 1e-9)
        assertEquals(1770.0 - 166.0, Calc.bmr(88.0, 172.0, 38, false), 1e-9)
    }

    @Test fun stepLength() = assertEquals(0.7138, Calc.defaultStepLengthM(172.0), 1e-4)

    @Test fun walkExampleFromSpec() {
        // 88 kg, 0,71 m, 6.000 adım ≈ 4,26 km ve ≈187 kcal; 3.000 adım ≈ 94 kcal
        assertEquals(4.26, Calc.distanceKm(6000, 0.71), 1e-9)
        assertEquals(187.44, Calc.walkKcal(88.0, 6000, 0.71), 0.01)
        assertEquals(93.72, Calc.walkKcal(88.0, 3000, 0.71), 0.01)
    }

    @Test fun exerciseMet() {
        // (6,8 − 1) × 3,5 × 88 / 200 × 45 = 401,94
        assertEquals(401.94, Calc.exerciseNetKcal(6.8, 88.0, 45), 0.01)
        assertEquals(0.0, Calc.exerciseNetKcal(0.8, 88.0, 45), 1e-9)
    }

    @Test fun navy() {
        val bf = Calc.navyBodyFat(true, 172.0, 100.0, 40.0, null)!!
        assertEquals(26.66, bf, 0.05)
        assertNull(Calc.navyBodyFat(true, 172.0, 38.0, 40.0, null))
        assertNull(Calc.navyBodyFat(false, 165.0, 80.0, 33.0, null))
        val f = Calc.navyBodyFat(false, 165.0, 80.0, 33.0, 100.0)!!
        assertTrue(f in 25.0..40.0)
    }

    @Test fun suggestionFloor() {
        val s = Calc.suggestGoal(60.0, 160.0, 40, false, 1.2, 0.9)
        assertTrue(s.floorHit)
        assertEquals(1200, s.dailyKcal)
        assertTrue(s.rateTooFast) // 60 kg'ın %1'i 0,6 < 0,9
    }

    @Test fun daySummaryWalkingAndExercise() {
        val d = start
        val s = snap(
            foods = listOf(
                FoodEntry(1, d.toString(), 1, "Kahvaltı", "yumurta", null, null, 500, 30.0, null, null),
                FoodEntry(2, d.toString(), 2, "Öğle", "", null, null, 700, null, 5.0, null),
            ),
            act = listOf(DailyActivity(d.toString(), 6000, null, 0)),
            ex = listOf(
                Exercise(1, d.toString(), 0, "CYCLING", 45, 1, 6.8, null, false),
                Exercise(2, d.toString(), 0, "TREADMILL", 30, 1, 4.3, null, true),
            ),
        ).summary(d)
        assertEquals(StepSource.AUTO, s.stepSource)
        assertEquals(1200, s.intakeKcal)
        assertEquals(800, s.remainingKcal)
        assertEquals(1, s.proteinMissing)
        assertEquals(1, s.fiberMissing)
        assertEquals(187, s.walkKcal)
        assertEquals(94, s.usualWalkKcal)
        assertEquals(402, s.exerciseKcal)   // bant adımlarda sayıldı, bisiklet eklendi
        assertEquals(1, s.exercisesInSteps)
        // usual = 1770*1.2 = 2124 ; base = 2124 - 93.72 ; + 187.44 + 402
        assertEquals((2124 - 94 + 187 + 402).toDouble(), s.expenditureKcal.toDouble(), 1.0)
        assertEquals(s.expenditureKcal - 1200, s.deficitKcal)
    }

    @Test fun assumedStepsCancelOut() {
        val s = snap().summary(start)
        assertEquals(StepSource.ASSUMED, s.stepSource)
        assertEquals(s.usualDayKcal.toDouble(), s.expenditureKcal.toDouble(), 1.0)
    }

    @Test fun cumulativeOnlyCompleteDays() {
        val d1 = start; val d2 = start.plusDays(1)
        val s = snap(
            foods = listOf(
                FoodEntry(1, d1.toString(), 1, "Öğle", "", null, null, 1500, null, null, null),
                FoodEntry(2, d2.toString(), 1, "Öğle", "", null, null, 1500, null, null, null),
            ),
            st = listOf(DayStatus(d1.toString(), true, 1500, 2000, 500, false)),
        )
        val c = s.cumulative(d2)
        assertEquals(500, c.deficitKcal)
        assertEquals(1, c.completeDays)
        assertEquals(2, c.totalDays)
    }

    @Test fun etaFromTrend() {
        val today = start.plusDays(27)
        val w = (0..27 step 3).map { i ->
            WeighIn(i.toLong() + 1, start.plusDays(i.toLong()).toString(), 0, 88.0 - i * 0.07, null, null, null)
        }
        val e = snap(weighIns = w).eta(today)
        assertTrue(e is Eta.Range)
        val r = e as Eta.Range
        assertTrue(!r.latest.isBefore(r.earliest))
        assertTrue(r.earliest.isAfter(today))
    }

    @Test fun etaNotEnough() {
        val w = listOf(WeighIn(1, start.toString(), 0, 88.0, null, null, null))
        assertEquals(Eta.NotEnoughData, snap(weighIns = w).eta(start.plusDays(3)))
    }
}
