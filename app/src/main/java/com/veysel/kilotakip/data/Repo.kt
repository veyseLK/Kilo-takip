package com.veysel.kilotakip.data

import android.content.Context
import androidx.room.withTransaction
import com.veysel.kilotakip.calc.Calc
import com.veysel.kilotakip.calc.Snapshot
import com.veysel.kilotakip.calc.StepSource
import com.veysel.kilotakip.health.Health
import com.veysel.kilotakip.widget.KiloWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class Repo private constructor(context: Context) {
    private val ctx = context.applicationContext
    private val db = AppDatabase.get(ctx)
    val dao = db.dao()
    private val syncLock = Mutex()

    private val _version = MutableStateFlow(0)
    /** Her yazmada artar; ekranlar bunu izleyip yeniden hesaplar. */
    val version: StateFlow<Int> = _version

    private suspend fun changed() {
        _version.value = _version.value + 1
        KiloWidget.refresh(ctx)
    }

    suspend fun snapshot(): Snapshot? {
        val p = dao.profile() ?: return null
        return Snapshot(
            profile = p,
            goals = dao.goals(),
            weighIns = dao.weighIns(),
            foods = dao.foods(),
            exercises = dao.exercises(),
            activity = dao.activity().associateBy { it.date },
            status = dao.statuses().associateBy { it.date },
        )
    }

    // ---------- Profil ve hedef ----------

    suspend fun saveSetup(profile: Profile, goal: Goal) {
        db.withTransaction {
            dao.saveProfile(profile)
            dao.deleteGoalsOn(goal.effectiveFrom)
            dao.saveGoal(goal.copy(id = 0))
        }
        changed()
    }

    /** Hedef değişikliği bugünden itibaren geçerli; eski günler eski hedefi kullanmaya devam eder. */
    suspend fun saveProfileAndGoal(profile: Profile, goal: Goal) {
        val from = maxOf(LocalDate.now().toString(), profile.startDate)
        db.withTransaction {
            dao.saveProfile(profile)
            val current = dao.goals().lastOrNull { it.effectiveFrom <= from }
            val same = current != null && current.copy(id = 0, effectiveFrom = from) == goal.copy(id = 0, effectiveFrom = from)
            if (!same) {
                dao.deleteGoalsOn(from)
                dao.saveGoal(goal.copy(id = 0, effectiveFrom = from))
            }
        }
        changed()
    }

    // ---------- Gün durumu ----------

    suspend fun setComplete(date: LocalDate, complete: Boolean) {
        if (complete) {
            val s = snapshot() ?: return
            val sum = s.summary(date)
            dao.saveStatus(
                DayStatus(
                    date = date.toString(), complete = true,
                    intakeKcal = sum.intakeKcal, expenditureKcal = sum.expenditureKcal, deficitKcal = sum.deficitKcal,
                    stepsAssumed = sum.stepSource == StepSource.ASSUMED, formulaVersion = Calc.FORMULA_VERSION,
                ),
            )
        } else {
            dao.saveStatus(DayStatus(date.toString(), false))
        }
        changed()
    }

    /** Tamamlanmış günün yeme kaydı değişirse gün tekrar açılır. */
    private suspend fun reopen(date: String) {
        if (dao.statusOn(date)?.complete == true) dao.saveStatus(DayStatus(date, false))
    }

    /** Tamamlanmış günde hareket (adım/egzersiz) değişirse dondurulmuş hesap güncellenir; gün açık kalmaz. */
    private suspend fun refreeze(date: String) {
        val st = dao.statusOn(date) ?: return
        if (!st.complete) return
        val s = snapshot() ?: return
        val sum = s.summary(LocalDate.parse(date))
        dao.saveStatus(
            st.copy(
                intakeKcal = sum.intakeKcal, expenditureKcal = sum.expenditureKcal, deficitKcal = sum.deficitKcal,
                stepsAssumed = sum.stepSource == StepSource.ASSUMED, formulaVersion = Calc.FORMULA_VERSION,
            ),
        )
    }

    // ---------- Yemek ----------

    suspend fun saveFood(f: FoodEntry) {
        dao.saveFood(f)
        reopen(f.date)
        changed()
    }

    suspend fun deleteFood(f: FoodEntry) {
        dao.deleteFood(f)
        reopen(f.date)
        changed()
    }

    suspend fun copyFoods(entries: List<FoodEntry>, toDate: LocalDate) {
        val now = System.currentTimeMillis()
        dao.saveFoods(entries.mapIndexed { i, e -> e.copy(id = 0, date = toDate.toString(), time = now + i) })
        reopen(toDate.toString())
        changed()
    }

    suspend fun recentFoods(): List<FoodEntry> =
        dao.recentFoods(80).distinctBy { Triple(it.name.trim().lowercase(), it.kcal, it.proteinG) }
            .filter { it.name.isNotBlank() }
            .take(15)

    suspend fun favorites(): List<Favorite> = dao.favorites()

    suspend fun saveFavorite(f: Favorite): Long {
        val id = dao.saveFavorite(f)
        changed()
        return id
    }

    suspend fun deleteFavorite(f: Favorite) {
        dao.deleteFavorite(f)
        changed()
    }

    suspend fun addFromFavorite(fav: Favorite, multiplier: Double, meal: String, date: LocalDate) {
        val e = FoodEntry(
            date = date.toString(), time = System.currentTimeMillis(), meal = meal, name = fav.name,
            amount = fav.amount * multiplier, unit = fav.unit,
            kcal = Math.round(fav.kcal * multiplier).toInt(),
            proteinG = fav.proteinG?.let { it * multiplier }, fiberG = fav.fiberG?.let { it * multiplier },
            favoriteId = fav.id,
        )
        dao.saveFood(e)
        dao.saveFavorite(fav.copy(useCount = fav.useCount + 1, lastUsed = System.currentTimeMillis()))
        reopen(e.date)
        changed()
    }

    // ---------- Egzersiz, tartı, adım ----------

    suspend fun saveExercise(e: Exercise) {
        dao.saveExercise(e)
        refreeze(e.date)
        changed()
    }

    suspend fun deleteExercise(e: Exercise) {
        dao.deleteExercise(e)
        refreeze(e.date)
        changed()
    }

    suspend fun saveWeighIn(w: WeighIn) {
        dao.saveWeighIn(w)
        changed()
    }

    suspend fun deleteWeighIn(w: WeighIn) {
        dao.deleteWeighIn(w)
        changed()
    }

    suspend fun setManualSteps(date: LocalDate, steps: Long?) {
        val old = dao.activityOn(date.toString())
        dao.saveActivity(DailyActivity(date.toString(), old?.autoSteps, steps, old?.lastSync))
        refreeze(date.toString())
        changed()
    }

    /** Bugünün ve dünün adımlarını Health Connect'ten okur. İzin/bağlantı yoksa false. */
    suspend fun syncSteps(): Boolean = syncLock.withLock {
        if (!Health.hasSteps(ctx)) return@withLock false
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        var any = false
        for (d in listOf(today.minusDays(1), today)) {
            val start = d.atStartOfDay(zone).toInstant()
            val end = if (d == today) Instant.now() else d.plusDays(1).atStartOfDay(zone).toInstant()
            val steps = Health.steps(ctx, start, end) ?: continue
            val old = dao.activityOn(d.toString())
            dao.saveActivity(DailyActivity(d.toString(), steps, old?.manualSteps, System.currentTimeMillis()))
            refreeze(d.toString())
            any = true
        }
        if (any) changed()
        any
    }

    /** Son 14 günün kayıtlı adımlarının medyanı (olağan adım önerisi için). */
    suspend fun medianSteps14(): Long? {
        if (!Health.hasSteps(ctx)) return null
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val values = (1..14).mapNotNull { i ->
            val d = today.minusDays(i.toLong())
            Health.steps(ctx, d.atStartOfDay(zone).toInstant(), d.plusDays(1).atStartOfDay(zone).toInstant())
        }.filter { it > 0 }.sorted()
        if (values.size < 5) return null
        return values[values.size / 2]
    }

    // ---------- Yedek ----------

    suspend fun exportJson(): String = Backup.toJson(
        Backup.Data(
            profile = dao.profile(), goals = dao.goals(), weighIns = dao.weighIns(), foods = dao.foods(),
            favorites = dao.favorites(), exercises = dao.exercises(), activity = dao.activity(), statuses = dao.statuses(),
        ),
    )

    suspend fun restore(data: Backup.Data) {
        db.withTransaction {
            dao.clearProfile(); dao.clearGoals(); dao.clearWeighIns(); dao.clearFoods()
            dao.clearFavorites(); dao.clearExercises(); dao.clearActivity(); dao.clearStatuses()
            data.profile?.let { dao.saveProfile(it) }
            dao.insertGoals(data.goals)
            dao.insertWeighIns(data.weighIns)
            dao.insertFoods(data.foods)
            dao.insertFavorites(data.favorites)
            dao.insertExercises(data.exercises)
            dao.insertActivity(data.activity)
            dao.insertStatuses(data.statuses)
        }
        changed()
    }

    companion object {
        @Volatile
        private var instance: Repo? = null

        fun get(context: Context): Repo =
            instance ?: synchronized(this) { instance ?: Repo(context).also { instance = it } }
    }
}
