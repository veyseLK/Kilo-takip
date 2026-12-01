package com.veysel.kilotakip.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import com.veysel.kilotakip.calc.DaySummary
import com.veysel.kilotakip.calc.Snapshot
import com.veysel.kilotakip.calc.StepSource
import com.veysel.kilotakip.data.FoodEntry
import com.veysel.kilotakip.data.Repo
import com.veysel.kilotakip.health.Health
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun TodayScreen(repo: Repo, snap: Snapshot, today: LocalDate, go: (String) -> Unit) {
    val s = remember(snap, today) { snap.summary(today) }
    val foods = remember(snap, today) { snap.foodsOn(today) }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<FoodEntry?>(null) }
    var stepsDialog by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf(false) }

    Page(
        title = "${s.dayNumber}. Gün",
        onBack = null,
        actions = {
            TextButton(onClick = { go("progress") }) { Text("İlerleme") }
            IconButton(onClick = { go("settings") }) { Icon(Icons.Filled.Settings, contentDescription = "Ayarlar") }
        },
        fab = {
            ExtendedFloatingActionButton(
                onClick = { go("food") },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Yemek ekle") },
            )
        },
    ) {
        Muted(Fmt.dateLong(today))

        // ---- Kalori (yemek bütçesi) ----
        Section("Kalori") {
            Text(
                "${Fmt.int(s.intakeKcal)} / ${Fmt.int(s.goal.dailyKcal)} kcal",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            )
            LinearProgressIndicator(
                progress = { if (s.goal.dailyKcal > 0) (s.intakeKcal.toFloat() / s.goal.dailyKcal).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth(),
                color = if (s.remainingKcal < 0) WarnColor else MaterialTheme.colorScheme.primary,
            )
            if (s.remainingKcal >= 0) {
                Text("${Fmt.int(s.remainingKcal)} kcal kaldı", fontWeight = FontWeight.SemiBold)
            } else {
                Text("${Fmt.int(-s.remainingKcal)} kcal aşıldı", fontWeight = FontWeight.SemiBold, color = WarnColor)
            }
            Muted("Kalan kalori, yemek bütçeni gösterir. Adım ve egzersiz bu bütçeyi büyütmez; açığı büyütür.")
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            KV("Protein", nutrient(s.proteinG, s.goal.proteinG, s.proteinMissing))
            KV("Lif", nutrient(s.fiberG, s.goal.fiberG, s.fiberMissing))
        }

        // ---- Hareket ----
        Section("Hareket") {
            when (s.stepSource) {
                StepSource.AUTO -> KV("Adım", Fmt.int(s.steps), bold = true)
                StepSource.MANUAL -> KV("Adım (elle girildi)", Fmt.int(s.steps), bold = true)
                StepSource.ASSUMED -> {
                    KV("Adım", "veri yok", bold = true)
                    Muted("Harcama tahmininde olağan adım varsayımı (${Fmt.int(s.steps)}) kullanılıyor.")
                }
            }
            if (s.stepSource != StepSource.ASSUMED) {
                KV("Yürüyüş", "${Fmt.dec(s.distanceKm, 1)} km · ≈${Fmt.int(s.walkKcal)} kcal")
            }
            KV("Egzersiz", "${Fmt.int(s.exerciseKcal)} kcal")
            if (s.exercisesInSteps > 0) Muted("${s.exercisesInSteps} egzersiz adımlarda sayıldı, ayrıca eklenmedi.")
            s.lastSync?.let { Muted("Son eşitleme: ${Fmt.time(it)}") }
            HealthConnectBlock(repo, compact = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { go("exercise") }) { Text("Egzersiz ekle") }
                TextButton(onClick = { stepsDialog = true }) { Text("Adımı elle gir") }
            }
        }

        // ---- Enerji dengesi ----
        Section("Enerji dengesi") {
            KV("Tahmini gün sonu harcaması", "≈ ${Fmt.int(s.expenditureKcal)} kcal")
            KV("Alınan", "${Fmt.int(s.intakeKcal)} kcal")
            if (s.deficitKcal >= 0) {
                KV("Tahmini açık", "≈ ${Fmt.int(s.deficitKcal)} kcal", bold = true, color = MaterialTheme.colorScheme.primary)
            } else {
                KV("Tahmini fazla", "≈ ${Fmt.int(-s.deficitKcal)} kcal", bold = true, color = WarnColor)
            }
            Muted("Şu ana kadar kaydedilen yemek ve hareketle. Harcama, günün tamamı için tahmindir.")
            TextButton(onClick = { detail = !detail }) { Text(if (detail) "Ayrıntıyı gizle" else "Hesap ayrıntısı") }
            if (detail) EnergyDetail(s, snap)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { go("weigh") }) { Text("Tartı / ölçüm ekle") }
        }

        // ---- Öğünler ----
        Section("Öğünler") {
            if (foods.isEmpty()) Muted("Henüz kayıt yok. Sağ alttaki düğmeyle ekle.")
            MEALS.forEach { meal ->
                val list = foods.filter { it.meal == meal }
                if (list.isNotEmpty()) {
                    Text(
                        "$meal · ${Fmt.int(list.sumOf { it.kcal })} kcal",
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    list.forEach { f -> FoodRow(f) { editing = f } }
                }
            }
            foods.filter { it.meal !in MEALS }.forEach { f -> FoodRow(f) { editing = f } }
        }

        if (s.complete) {
            Section {
                Text("Yeme kaydı tamamlandı ✓", fontWeight = FontWeight.SemiBold)
                Muted("Bu günün açığı toplam açığa eklendi. Yemek düzenlersen gün tekrar açılır.")
                TextButton(onClick = { scope.launch { repo.setComplete(today, false) } }) { Text("Günü tekrar aç") }
            }
        } else {
            Button(onClick = { scope.launch { repo.setComplete(today, true) } }, modifier = Modifier.fillMaxWidth()) {
                Text("Yeme kaydını tamamla")
            }
            Muted("Toplam açığa yalnızca tamamlanmış günler girer.")
        }
        Spacer(Modifier.height(72.dp))
    }

    editing?.let { f ->
        FoodEditDialog(
            entry = f,
            onDismiss = { editing = null },
            onSave = { scope.launch { repo.saveFood(it) }; editing = null },
            onDelete = { scope.launch { repo.deleteFood(f) }; editing = null },
        )
    }
    if (stepsDialog) {
        ManualStepsDialog(
            current = if (s.stepSource == StepSource.MANUAL) s.steps else null,
            onDismiss = { stepsDialog = false },
            onSave = { v -> scope.launch { repo.setManualSteps(today, v) }; stepsDialog = false },
        )
    }
}

private fun nutrient(value: Double, goal: Int?, missing: Int): String {
    val base = Fmt.grams(value) + (goal?.let { " / $it" } ?: "") + " g"
    return if (missing > 0) "$base · $missing kayıtta eksik" else base
}

@Composable
private fun EnergyDetail(s: DaySummary, snap: Snapshot) {
    val p = snap.profile
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        KV("Olağan gün (dinlenme × ${Fmt.dec(p.activityFactor, 3)})", "≈ ${Fmt.int(s.usualDayKcal)} kcal")
        KV("− olağan ${Fmt.int(p.refSteps)} adımın yürüyüşü", "≈ ${Fmt.int(s.usualWalkKcal)} kcal")
        KV("= Temel harcama", "≈ ${Fmt.int(s.baseKcal)} kcal")
        KV("+ Bugünkü yürüyüş (${Fmt.int(s.steps)} adım)", "≈ ${Fmt.int(s.walkKcal)} kcal")
        KV("+ Egzersiz (net)", "${Fmt.int(s.exerciseKcal)} kcal")
        KV("= Gün sonu harcaması", "≈ ${Fmt.int(s.expenditureKcal)} kcal", bold = true)
        val extra = s.walkKcal - s.usualWalkKcal
        Muted(
            "Yürüyüşün ≈${Fmt.int(s.usualWalkKcal)} kcal'ı zaten olağan gün varsayımında vardı; " +
                "olağana göre ${if (extra >= 0) "ilave" else "eksik"} ≈${Fmt.int(kotlin.math.abs(extra))} kcal. " +
                "Yürüyüş: 0,5 × ${Fmt.kg(s.weightKg)} kg × ${Fmt.dec(s.distanceKm, 2)} km (adım uzunluğu ${Fmt.dec(p.stepLengthM, 2)} m).",
        )
    }
}

@Composable
fun FoodRow(f: FoodEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(f.name.ifBlank { "Hızlı giriş" })
            val parts = buildList {
                if (f.amount != null && !f.unit.isNullOrBlank()) add("${Fmt.plain(f.amount)} ${f.unit}")
                add("P " + (f.proteinG?.let { Fmt.grams(it) + " g" } ?: "—"))
                add("L " + (f.fiberG?.let { Fmt.grams(it) + " g" } ?: "—"))
            }
            Muted(parts.joinToString(" · "))
        }
        Text("${Fmt.int(f.kcal)} kcal", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun FoodEditDialog(entry: FoodEntry, onDismiss: () -> Unit, onSave: (FoodEntry) -> Unit, onDelete: () -> Unit) {
    var name by remember { mutableStateOf(entry.name) }
    var kcal by remember { mutableStateOf(entry.kcal.toString()) }
    var protein by remember { mutableStateOf(Fmt.plain(entry.proteinG)) }
    var fiber by remember { mutableStateOf(Fmt.plain(entry.fiberG)) }
    var meal by remember { mutableStateOf(entry.meal) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kaydı düzenle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(MEALS.map { it to it }, meal) { meal = it }
                TextField1("Ad", name, { name = it }, Modifier.fillMaxWidth())
                NumField("Kalori", kcal, { kcal = it }, Modifier.fillMaxWidth(), suffix = "kcal", decimal = false)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Protein", protein, { protein = it }, Modifier.weight(1f), suffix = "g")
                    NumField("Lif", fiber, { fiber = it }, Modifier.weight(1f), suffix = "g")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val k = Fmt.parseInt(kcal) ?: return@TextButton
                onSave(entry.copy(name = name.trim(), kcal = k, proteinG = Fmt.parse(protein), fiberG = Fmt.parse(fiber), meal = meal))
            }) { Text("Kaydet") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Sil", color = WarnColor) }
                TextButton(onClick = onDismiss) { Text("Vazgeç") }
            }
        },
    )
}

@Composable
private fun ManualStepsDialog(current: Long?, onDismiss: () -> Unit, onSave: (Long?) -> Unit) {
    var text by remember { mutableStateOf(current?.toString() ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adımı elle gir") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Bugünkü adım", text, { text = it }, Modifier.fillMaxWidth(), decimal = false)
                Muted("Elle girilen adım, bu gün için otomatik adımın yerine geçer. Boş bırakıp kaydedersen otomatik adıma dönülür.")
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(Fmt.parse(text)?.toLong()) }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/** Health Connect bağlantı durumu ve izin isteği. */
@Composable
fun HealthConnectBlock(repo: Repo, compact: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<Int?>(null) }
    var granted by remember { mutableStateOf<Set<String>>(emptySet()) }
    var tick by remember { mutableStateOf(0) }
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { g ->
        granted = g
        scope.launch { repo.syncSteps(); tick++ }
    }
    LaunchedEffect(tick) {
        status = Health.sdkStatus(ctx)
        granted = Health.granted(ctx)
    }
    val st = status ?: return
    when {
        st != HealthConnectClient.SDK_AVAILABLE -> {
            Muted(
                if (st == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) "Health Connect'in güncellenmesi gerekiyor. Şimdilik adımı elle girebilirsin."
                else "Health Connect bu telefonda kullanılamıyor. Adımı elle girebilirsin.",
            )
        }
        Health.STEPS !in granted -> {
            Button(onClick = { launcher.launch(Health.PERMISSIONS) }) { Text("Adımları bağla (Health Connect)") }
            if (!compact) Muted("Yalnızca adım okuma izni istenir. İstersen bu adımı atlayıp adımı elle girebilirsin.")
        }
        else -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted(
                    "Health Connect bağlı" +
                        if (Health.BACKGROUND in granted) " · arka planda güncellenir" else " · uygulama açıkken güncellenir",
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { scope.launch { repo.syncSteps(); tick++ } }) { Text("Yenile") }
            }
            if (!compact) {
                TextButton(onClick = {
                    try { ctx.startActivity(Health.settingsIntent()) } catch (_: ActivityNotFoundException) {}
                }) { Text("Health Connect ayarlarını aç") }
            }
        }
    }
}
