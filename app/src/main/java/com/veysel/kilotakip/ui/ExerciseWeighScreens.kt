@file:OptIn(ExperimentalMaterial3Api::class)

package com.veysel.kilotakip.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veysel.kilotakip.calc.Calc
import com.veysel.kilotakip.calc.ExType
import com.veysel.kilotakip.calc.Snapshot
import com.veysel.kilotakip.data.Exercise
import com.veysel.kilotakip.data.Repo
import com.veysel.kilotakip.data.WeighIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt

@Composable
fun ExerciseScreen(repo: Repo, snap: Snapshot, today: LocalDate, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = rememberSnackbar()
    var type by remember { mutableStateOf(ExType.WEIGHTS) }
    var intensity by remember { mutableStateOf(1) }
    var minutes by remember { mutableStateOf("45") }
    var manual by remember { mutableStateOf("") }
    var inSteps by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val weight = snap.weightOn(today)
    val list = remember(snap, today) { snap.exercisesOn(today) }

    val met = type.mets[intensity]
    val mins = Fmt.parseInt(minutes) ?: 0
    val estimate = Calc.exerciseNetKcal(met, weight, mins).roundToInt()

    Page(title = "Egzersiz ekle", onBack = onBack, snackbar = snackbar) {
        Section("Tür") {
            Choice(ExType.entries.map { it to it.label }, type) { type = it }
        }
        Section("Süre ve yoğunluk") {
            Choice(ExType.INTENSITY.indices.map { it to ExType.INTENSITY[it] }, intensity) { intensity = it }
            NumField("Süre", minutes, { minutes = it; error = null }, Modifier.fillMaxWidth(), suffix = "dk", decimal = false)
            Text("Tahmini net: ≈ ${Fmt.int(estimate)} kcal", fontWeight = FontWeight.SemiBold)
            Muted("MET ${Fmt.dec(met, 1)} · (MET − 1) × 3,5 × ${Fmt.kg(weight)} kg ÷ 200 × dakika")
            NumField(
                "Cihazda gördüğün aktif kcal (isteğe bağlı)", manual, { manual = it }, Modifier.fillMaxWidth(),
                suffix = "kcal", decimal = false,
                supporting = "Girersen tahmin yerine bu değer kullanılır.",
            )
        }
        if (type.stepBased) {
            Section("Adımlarla çakışma") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { inSteps = !inSteps }) {
                    Column(Modifier.weight(1f)) {
                        Text("Telefon (veya saat) yanımdaydı")
                    }
                    Switch(checked = inSteps, onCheckedChange = { inSteps = it })
                }
                Muted(
                    if (inSteps) "Bu seansın adımları zaten sayıldı; kalorisi yürüyüşten hesaplanır, ayrıca eklenmez (iki kez sayılmaz)."
                    else "Adımlara dahil değil: seansın net kalorisi harcamaya ayrıca eklenir.",
                )
            }
        }
        error?.let { Text(it, color = WarnColor) }
        Button(
            onClick = {
                if (mins !in 1..600) { error = "Süreyi dakika olarak gir."; return@Button }
                val now = System.currentTimeMillis()
                scope.launch {
                    repo.saveExercise(
                        Exercise(
                            date = today.toString(), startTime = now - mins * 60_000L, type = type.name, minutes = mins,
                            intensity = intensity, met = met, manualKcal = Fmt.parseInt(manual),
                            countedInSteps = type.stepBased && inSteps,
                        ),
                    )
                    manual = ""
                    snackbar.showSnackbar("${type.label} kaydedildi")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Kaydet") }

        Section("Bugünkü egzersizler") {
            if (list.isEmpty()) Muted("Bugün egzersiz kaydı yok.")
            list.forEach { e ->
                val t = ExType.of(e.type)
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${t.label} · ${e.minutes} dk · ${ExType.INTENSITY.getOrElse(e.intensity) { "" }}")
                        Muted(
                            when {
                                e.countedInSteps -> "Adımlarda sayıldı"
                                e.manualKcal != null -> "Cihaz değeri: ${e.manualKcal} kcal"
                                else -> "≈ ${Fmt.int(snap.exerciseKcal(e, weight))} kcal"
                            },
                        )
                    }
                    TextButton(onClick = { scope.launch { repo.deleteExercise(e) } }) { Text("Sil", color = WarnColor) }
                }
            }
        }
    }
}

@Composable
fun WeighScreen(repo: Repo, snap: Snapshot, today: LocalDate, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = rememberSnackbar()
    val male = snap.profile.male
    val last = snap.weighIns.lastOrNull()
    var editingId by remember { mutableStateOf(0L) }
    var date by remember { mutableStateOf(today) }
    var kg by remember { mutableStateOf("") }
    var waist by remember { mutableStateOf("") }
    var neck by remember { mutableStateOf("") }
    var hip by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun reset() { editingId = 0; date = today; kg = ""; waist = ""; neck = ""; hip = "" }

    val bfPreview = Calc.navyBodyFat(male, snap.profile.heightCm, Fmt.parse(waist), Fmt.parse(neck), Fmt.parse(hip))

    Page(title = if (editingId == 0L) "Tartı ve ölçüm" else "Kaydı düzenle", onBack = onBack, snackbar = snackbar) {
        Section {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tarih: ${Fmt.date(date)}", modifier = Modifier.weight(1f))
                TextButton(onClick = { picker = true }) { Text("Değiştir") }
            }
            NumField("Kilo", kg, { kg = it; error = null }, Modifier.fillMaxWidth(), suffix = "kg")
            last?.let { Muted("Son tartı: ${Fmt.kg(it.weightKg)} kg (${Fmt.date(it.date)})") }
            Muted("Her seferinde aynı koşulda tartıl: sabah, tuvaletten sonra, kahvaltıdan önce.")
        }
        Section("Çevre ölçümleri (isteğe bağlı)") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField(if (male) "Karın" else "Bel", waist, { waist = it }, Modifier.weight(1f), suffix = "cm")
                NumField("Boyun", neck, { neck = it }, Modifier.weight(1f), suffix = "cm")
            }
            if (!male) NumField("Kalça", hip, { hip = it }, Modifier.fillMaxWidth(), suffix = "cm")
            Muted(
                if (male) "Karın: göbek hizasından, nefes verdikten sonra. Boyun: gırtlağın hemen altından. Mezura gergin ama deriyi sıkmadan."
                else "Bel: doğal bel hizasından (en dar yer). Kalça: en geniş noktadan. Boyun: gırtlağın hemen altından.",
            )
            if (bfPreview != null) Text("Tahmini yağ oranı (US Navy): %${Fmt.dec(bfPreview, 1)}", fontWeight = FontWeight.SemiBold)
        }
        error?.let { Text(it, color = WarnColor) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val w = Fmt.parse(kg)
                if (w == null || w !in 30.0..300.0) { error = "Kiloyu gir."; return@Button }
                scope.launch {
                    repo.saveWeighIn(
                        WeighIn(
                            id = editingId, date = date.toString(), time = System.currentTimeMillis(), weightKg = w,
                            waistCm = Fmt.parse(waist), neckCm = Fmt.parse(neck), hipCm = if (male) null else Fmt.parse(hip),
                        ),
                    )
                    reset()
                    snackbar.showSnackbar("Kaydedildi")
                }
            }) { Text("Kaydet") }
            if (editingId != 0L) OutlinedButton(onClick = { reset() }) { Text("Vazgeç") }
        }

        Section("Geçmiş") {
            val list = snap.weighIns.reversed().take(60)
            if (list.isEmpty()) Muted("Henüz tartı yok.")
            list.forEach { w ->
                val bf = Calc.navyBodyFat(male, snap.profile.heightCm, w.waistCm, w.neckCm, w.hipCm)
                Row(
                    Modifier.fillMaxWidth().clickable {
                        editingId = w.id; date = LocalDate.parse(w.date); kg = Fmt.plain(w.weightKg)
                        waist = Fmt.plain(w.waistCm); neck = Fmt.plain(w.neckCm); hip = Fmt.plain(w.hipCm)
                    }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${Fmt.date(w.date)} · ${Fmt.kg(w.weightKg)} kg")
                        val extra = listOfNotNull(
                            w.waistCm?.let { (if (male) "Karın " else "Bel ") + Fmt.plain(it) },
                            w.neckCm?.let { "Boyun " + Fmt.plain(it) },
                            w.hipCm?.let { "Kalça " + Fmt.plain(it) },
                            bf?.let { "Yağ %" + Fmt.dec(it, 1) },
                        )
                        if (extra.isNotEmpty()) Muted(extra.joinToString(" · "))
                    }
                    TextButton(onClick = { scope.launch { repo.deleteWeighIn(w) } }) { Text("Sil", color = WarnColor) }
                }
            }
            Muted("Düzenlemek için bir kayda dokun.")
        }
    }

    if (picker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        if (!d.isAfter(today)) date = d
                    }
                    picker = false
                }) { Text("Tamam") }
            },
            dismissButton = { TextButton(onClick = { picker = false }) { Text("Vazgeç") } },
        ) { DatePicker(state = state) }
    }
}

