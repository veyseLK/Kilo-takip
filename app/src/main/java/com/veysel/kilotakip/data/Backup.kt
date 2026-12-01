package com.veysel.kilotakip.data

import org.json.JSONArray
import org.json.JSONObject

/** Sürüm numaralı JSON yedek. Kullanıcı dosya seçiciyle dışa aktarır / geri yükler. */
object Backup {
    const val FORMAT = "kilo-takip-yedek"
    const val VERSION = 1

    data class Data(
        val profile: Profile?,
        val goals: List<Goal>,
        val weighIns: List<WeighIn>,
        val foods: List<FoodEntry>,
        val favorites: List<Favorite>,
        val exercises: List<Exercise>,
        val activity: List<DailyActivity>,
        val statuses: List<DayStatus>,
    )

    private fun JSONObject.optD(k: String): Double? = if (!has(k) || isNull(k)) null else getDouble(k)
    private fun JSONObject.optI(k: String): Int? = if (!has(k) || isNull(k)) null else getInt(k)
    private fun JSONObject.optL(k: String): Long? = if (!has(k) || isNull(k)) null else getLong(k)
    private fun JSONObject.optS(k: String): String? = if (!has(k) || isNull(k)) null else getString(k)
    private fun JSONObject.putN(k: String, v: Any?): JSONObject = put(k, v ?: JSONObject.NULL)

    private fun <T> JSONArray.mapObj(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }
    private fun <T> List<T>.toArr(f: (T) -> JSONObject): JSONArray = JSONArray().also { a -> forEach { a.put(f(it)) } }

    fun toJson(d: Data): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", System.currentTimeMillis())
        root.putN("profile", d.profile?.let { p ->
            JSONObject().put("startDate", p.startDate).put("birthYear", p.birthYear).put("male", p.male)
                .put("heightCm", p.heightCm).put("startWeightKg", p.startWeightKg).put("activityFactor", p.activityFactor)
                .put("refSteps", p.refSteps).put("stepLengthM", p.stepLengthM)
        })
        root.put("goals", d.goals.toArr { g ->
            JSONObject().put("id", g.id).put("effectiveFrom", g.effectiveFrom).put("targetWeightKg", g.targetWeightKg)
                .put("dailyKcal", g.dailyKcal).putN("proteinG", g.proteinG).putN("fiberG", g.fiberG)
                .put("weeklyRateKg", g.weeklyRateKg)
        })
        root.put("weighIns", d.weighIns.toArr { w ->
            JSONObject().put("id", w.id).put("date", w.date).put("time", w.time).put("weightKg", w.weightKg)
                .putN("waistCm", w.waistCm).putN("neckCm", w.neckCm).putN("hipCm", w.hipCm)
        })
        root.put("foods", d.foods.toArr { f ->
            JSONObject().put("id", f.id).put("date", f.date).put("time", f.time).put("meal", f.meal).put("name", f.name)
                .putN("amount", f.amount).putN("unit", f.unit).put("kcal", f.kcal).putN("proteinG", f.proteinG)
                .putN("fiberG", f.fiberG).putN("favoriteId", f.favoriteId)
        })
        root.put("favorites", d.favorites.toArr { f ->
            JSONObject().put("id", f.id).put("name", f.name).put("amount", f.amount).put("unit", f.unit).put("kcal", f.kcal)
                .putN("proteinG", f.proteinG).putN("fiberG", f.fiberG).put("useCount", f.useCount).put("lastUsed", f.lastUsed)
        })
        root.put("exercises", d.exercises.toArr { e ->
            JSONObject().put("id", e.id).put("date", e.date).put("startTime", e.startTime).put("type", e.type)
                .put("minutes", e.minutes).put("intensity", e.intensity).put("met", e.met).putN("manualKcal", e.manualKcal)
                .put("countedInSteps", e.countedInSteps)
        })
        root.put("activity", d.activity.toArr { a ->
            JSONObject().put("date", a.date).putN("autoSteps", a.autoSteps).putN("manualSteps", a.manualSteps)
                .putN("lastSync", a.lastSync)
        })
        root.put("statuses", d.statuses.toArr { s ->
            JSONObject().put("date", s.date).put("complete", s.complete).putN("intakeKcal", s.intakeKcal)
                .putN("expenditureKcal", s.expenditureKcal).putN("deficitKcal", s.deficitKcal)
                .put("stepsAssumed", s.stepsAssumed).put("formulaVersion", s.formulaVersion)
        })
        return root.toString(1)
    }

    /** Dosyayı doğrular ve okur. Geçersizse anlaşılır bir mesajla hata fırlatır. */
    fun parse(text: String): Data {
        val root = try { JSONObject(text) } catch (e: Exception) { throw IllegalArgumentException("Dosya okunamadı: JSON değil.") }
        require(root.optString("format") == FORMAT) { "Bu dosya bir Kilo Takip yedeği değil." }
        val v = root.optInt("version", -1)
        require(v in 1..VERSION) { "Yedek sürümü desteklenmiyor ($v)." }
        val p = if (root.isNull("profile")) null else root.getJSONObject("profile").let {
            Profile(
                startDate = it.getString("startDate"), birthYear = it.getInt("birthYear"), male = it.getBoolean("male"),
                heightCm = it.getDouble("heightCm"), startWeightKg = it.getDouble("startWeightKg"),
                activityFactor = it.getDouble("activityFactor"), refSteps = it.getInt("refSteps"),
                stepLengthM = it.getDouble("stepLengthM"),
            )
        }
        return Data(
            profile = p,
            goals = root.getJSONArray("goals").mapObj {
                Goal(it.getLong("id"), it.getString("effectiveFrom"), it.getDouble("targetWeightKg"), it.getInt("dailyKcal"),
                    it.optI("proteinG"), it.optI("fiberG"), it.getDouble("weeklyRateKg"))
            },
            weighIns = root.getJSONArray("weighIns").mapObj {
                WeighIn(it.getLong("id"), it.getString("date"), it.getLong("time"), it.getDouble("weightKg"),
                    it.optD("waistCm"), it.optD("neckCm"), it.optD("hipCm"))
            },
            foods = root.getJSONArray("foods").mapObj {
                FoodEntry(it.getLong("id"), it.getString("date"), it.getLong("time"), it.getString("meal"), it.getString("name"),
                    it.optD("amount"), it.optS("unit"), it.getInt("kcal"), it.optD("proteinG"), it.optD("fiberG"), it.optL("favoriteId"))
            },
            favorites = root.getJSONArray("favorites").mapObj {
                Favorite(it.getLong("id"), it.getString("name"), it.getDouble("amount"), it.getString("unit"), it.getInt("kcal"),
                    it.optD("proteinG"), it.optD("fiberG"), it.optInt("useCount", 0), it.optLong("lastUsed", 0))
            },
            exercises = root.getJSONArray("exercises").mapObj {
                Exercise(it.getLong("id"), it.getString("date"), it.getLong("startTime"), it.getString("type"), it.getInt("minutes"),
                    it.getInt("intensity"), it.getDouble("met"), it.optI("manualKcal"), it.getBoolean("countedInSteps"))
            },
            activity = root.getJSONArray("activity").mapObj {
                DailyActivity(it.getString("date"), it.optL("autoSteps"), it.optL("manualSteps"), it.optL("lastSync"))
            },
            statuses = root.getJSONArray("statuses").mapObj {
                DayStatus(it.getString("date"), it.getBoolean("complete"), it.optI("intakeKcal"), it.optI("expenditureKcal"),
                    it.optI("deficitKcal"), it.optBoolean("stepsAssumed", false), it.optInt("formulaVersion", 1))
            },
        )
    }
}
