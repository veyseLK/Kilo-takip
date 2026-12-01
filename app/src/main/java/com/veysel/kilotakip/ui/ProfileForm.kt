@file:OptIn(ExperimentalLayoutApi::class)

package com.veysel.kilotakip.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veysel.kilotakip.calc.Calc
import com.veysel.kilotakip.data.Goal
import com.veysel.kilotakip.data.Profile
import com.veysel.kilotakip.data.Repo
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Kurulum ve Ayarlar ekranlarının ortak profil + hedef formu. */
class ProfileFormState(p: Profile?, g: Goal?, private val currentWeight: Double?) {
    var startDate by mutableStateOf(p?.startDate ?: LocalDate.now().toString())
    var birthYear by mutableStateOf(p?.birthYear?.toString() ?: "")
    var male by mutableStateOf(p?.male ?: true)
    var height by mutableStateOf(Fmt.plain(p?.heightCm))
    var startWeight by mutableStateOf(Fmt.plain(p?.startWeightKg))
    var target by mutableStateOf(Fmt.plain(g?.targetWeightKg))
    var factor by mutableStateOf(p?.activityFactor ?: 1.2)
    var factorText by mutableStateOf(Fmt.dec(p?.activityFactor ?: 1.2, 3))
    var refSteps by mutableStateOf((p?.refSteps ?: 3000).toString())
    var stepLen by mutableStateOf(p?.stepLengthM?.let { Fmt.dec(it, 2) } ?: "")
    var rate by mutableStateOf(g?.weeklyRateKg ?: 0.4)
    var kcal by mutableStateOf(g?.dailyKcal?.toString() ?: "")
    var kcalEdited by mutableStateOf(g != null)
    var protein by mutableStateOf(g?.proteinG?.toString() ?: "130")
    var fiber by mutableStateOf(g?.fiberG?.toString() ?: "30")

    private fun weight(): Double? = currentWeight ?: Fmt.parse(startWeight)

    fun suggestion(): Calc.Suggestion? {
        val w = weight() ?: return null
        val h = Fmt.parse(height) ?: return null
        val by = birthYear.toIntOrNull() ?: return null
        if (w < 30 || h < 100 || by < 1900) return null
        val age = LocalDate.now().year - by
        return Calc.suggestGoal(w, h, age, male, factor, rate)
    }

    fun autoStepLength(): Double? = Fmt.parse(height)?.let { Calc.defaultStepLengthM(it) }

    /** Formu doğrular; hata varsa mesaj döner. */
    fun build(): Result<Pair<Profile, Goal>> {
        val h = Fmt.parse(height)
        val w = Fmt.parse(startWeight)
        val t = Fmt.parse(target)
        val by = birthYear.toIntOrNull()
        val k = Fmt.parseInt(kcal)
        val start = runCatching { LocalDate.parse(startDate) }.getOrNull()
        val err = when {
            start == null -> "Başlangıç tarihi yyyy-aa-gg biçiminde olmalı."
            by == null || by !in 1920..(LocalDate.now().year - 18) -> "Doğum yılını gir (otomatik hedef yetişkinler içindir)."
            h == null || h !in 120.0..230.0 -> "Boyu cm olarak gir."
            w == null || w !in 35.0..300.0 -> "Başlangıç kilosunu gir."
            t == null || t !in 35.0..300.0 -> "Hedef kiloyu gir."
            k == null || k !in 800..6000 -> "Günlük kalori hedefini gir."
            factor !in 1.1..2.0 -> "Aktivite katsayısı 1,1 ile 2,0 arasında olmalı."
            else -> null
        }
        if (err != null) return Result.failure(IllegalArgumentException(err))
        val stepL = Fmt.parse(stepLen)?.takeIf { it in 0.3..1.2 } ?: Calc.defaultStepLengthM(h!!)
        val profile = Profile(
            startDate = start.toString(), birthYear = by!!, male = male, heightCm = h!!, startWeightKg = w!!,
            activityFactor = factor, refSteps = Fmt.parseInt(refSteps)?.coerceIn(0, 40000) ?: 3000, stepLengthM = stepL,
        )
        val goal = Goal(
            effectiveFrom = start.toString(), targetWeightKg = t!!, dailyKcal = k!!,
            proteinG = Fmt.parseInt(protein), fiberG = Fmt.parseInt(fiber), weeklyRateKg = rate,
        )
        return Result.success(profile to goal)
    }
}

private val FACTORS = listOf(1.2 to "Masa başı", 1.375 to "Hafif hareketli", 1.55 to "Günün çoğu ayakta")
private val RATES = listOf(0.25, 0.4, 0.5, 0.75, 0.9)

@Composable
fun ProfileForm(state: ProfileFormState, repo: Repo?, editing: Boolean) {
    val scope = rememberCoroutineScope()

    Section("Kişisel bilgiler") {
        TextField1("Başlangıç tarihi (yyyy-aa-gg)", state.startDate, { state.startDate = it }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Doğum yılı", state.birthYear, { state.birthYear = it }, Modifier.weight(1f), decimal = false)
            NumField("Boy", state.height, { state.height = it }, Modifier.weight(1f), suffix = "cm")
        }
        Muted("Formülde kullanılacak cinsiyet")
        Choice(listOf(true to "Erkek", false to "Kadın"), state.male) { state.male = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Başlangıç kilosu", state.startWeight, { state.startWeight = it }, Modifier.weight(1f), suffix = "kg")
            NumField("Hedef kilo", state.target, { state.target = it }, Modifier.weight(1f), suffix = "kg")
        }
    }

    Section("Olağan aktivite") {
        Choice(FACTORS, FACTORS.firstOrNull { it.first == state.factor }?.first ?: -1.0) {
            state.factor = it; state.factorText = Fmt.dec(it, 3)
        }
        NumField(
            "Aktivite katsayısı", state.factorText,
            { state.factorText = it; Fmt.parse(it)?.let { v -> state.factor = v } },
            Modifier.fillMaxWidth(),
            supporting = "Dinlenme enerjisi × katsayı = olağan gün harcaması",
        )
        Muted("Planlı antrenmanları buraya katma; onları Egzersiz'den gireceksin. Günlük adımlar da ayrıca hesaplanır.")
        NumField(
            "Olağan günlük adım", state.refSteps, { state.refSteps = it }, Modifier.fillMaxWidth(), decimal = false,
            supporting = "Olağan gün harcamasının içinde sayılan adım. Bunun üstündeki adımlar ek açık yaratır.",
        )
        if (repo != null) {
            OutlinedButton(onClick = {
                scope.launch { repo.medianSteps14()?.let { state.refSteps = it.toString() } }
            }) { Text("Son 14 günün medyanını kullan") }
        }
        NumField(
            "Adım uzunluğu", state.stepLen, { state.stepLen = it }, Modifier.fillMaxWidth(), suffix = "m",
            supporting = "Boş bırakırsan boy × 0,415 = " + (state.autoStepLength()?.let { Fmt.dec(it, 2) + " m" } ?: "—"),
        )
    }

    Section("Günlük hedefler") {
        Muted("Hedef kayıp hızı (kg/hafta)")
        Choice(RATES.map { it to Fmt.dec(it, 2) }, state.rate) { state.rate = it }
        Muted("Genel yetişkin rehberi haftada yaklaşık 0,45–0,9 kg kademeli kaybı örnek verir. Daha yavaş bir hız da seçebilirsin.")

        val sug = state.suggestion()
        if (sug != null) {
            androidx.compose.runtime.SideEffect { if (!state.kcalEdited) state.kcal = sug.dailyKcal.toString() }
            KV("Olağan gün harcaması", "≈ ${Fmt.int(sug.usualDayKcal)} kcal")
            KV("Planlanan günlük açık", "≈ ${Fmt.int(sug.deficitKcal)} kcal")
            KV("Önerilen yemek hedefi", "${Fmt.int(sug.dailyKcal)} kcal", bold = true)
            if (sug.rateTooFast) {
                Text(
                    "Bu hız, haftada 0,9 kg veya kilonun %1'inden (hangisi düşükse) fazla. Daha yavaş bir hız önerilir.",
                    color = WarnColor, style = MaterialTheme.typography.bodySmall,
                )
            }
            if (sug.floorHit) {
                Text(
                    "Bu hız için hedef ${Fmt.int(Calc.kcalFloor(state.male))} kcal alt sınırına takılıyor. Hedefi düşürmek yerine daha yavaş bir hız seç.",
                    color = WarnColor, style = MaterialTheme.typography.bodySmall,
                )
            }
            if (state.kcalEdited && Fmt.parseInt(state.kcal) != sug.dailyKcal) {
                OutlinedButton(onClick = { state.kcal = sug.dailyKcal.toString(); state.kcalEdited = false }) {
                    Text("Öneriyi kullan (${Fmt.int(sug.dailyKcal)})")
                }
            }
        } else {
            Muted("Öneri için doğum yılı, boy ve kilo gir.")
        }
        NumField(
            "Günlük kalori hedefi", state.kcal, { state.kcal = it; state.kcalEdited = true },
            Modifier.fillMaxWidth(), suffix = "kcal", decimal = false,
        )
        val k = Fmt.parseInt(state.kcal)
        if (k != null && k < Calc.kcalFloor(state.male)) {
            Text(
                "Bu hedef ${Fmt.int(Calc.kcalFloor(state.male))} kcal genel alt sınırın altında. Bu sayılar kişisel güvenlik garantisi değildir; düşük kalorili planı bir hekimle konuşmak iyi olur.",
                color = WarnColor, style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField("Protein hedefi", state.protein, { state.protein = it }, Modifier.weight(1f), suffix = "g", decimal = false)
            NumField("Lif hedefi", state.fiber, { state.fiber = it }, Modifier.weight(1f), suffix = "g", decimal = false)
        }
        Muted("Protein ve lif hedefleri isteğe bağlı; boş bırakabilirsin.")
        if (editing) Muted("Hedef değişiklikleri bugünden itibaren geçerli olur; geçmiş günler eski hedefle kalır.")
    }
}

@Composable
fun SetupScreen(repo: Repo) {
    val state = androidx.compose.runtime.remember { ProfileFormState(null, null, null) }
    val scope = rememberCoroutineScope()
    var error by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    Page(title = "Kilo Takip · Kurulum", onBack = null) {
        Text(
            "Bilgilerini gir; kalori hedefini uygulama önersin, sen onayla ya da düzenle. Veriler yalnızca bu telefonda kalır.",
            style = MaterialTheme.typography.bodyMedium,
        )
        ProfileForm(state, repo = null, editing = false)
        error?.let { Text(it, color = WarnColor, fontWeight = FontWeight.SemiBold) }
        Button(
            onClick = {
                state.build().fold(
                    onSuccess = { (p, g) -> scope.launch { repo.saveSetup(p, g) } },
                    onFailure = { error = it.message },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Kaydet ve başla") }
        Muted("Adım bağlantısını (Health Connect) sonra Bugün ekranından kurabilirsin.")
    }
}
