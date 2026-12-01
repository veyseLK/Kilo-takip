package com.veysel.kilotakip.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.veysel.kilotakip.calc.Snapshot
import com.veysel.kilotakip.data.Backup
import com.veysel.kilotakip.data.Prefs
import com.veysel.kilotakip.data.Repo
import com.veysel.kilotakip.widget.KiloWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SettingsScreen(repo: Repo, snap: Snapshot, today: LocalDate, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = rememberSnackbar()
    val state = remember(snap) { ProfileFormState(snap.profile, snap.goalOn(today), snap.trendWeight(today)) }
    var formError by remember { mutableStateOf<String?>(null) }
    val hideFlow = remember { Prefs.hideWidgetWeightFlow(ctx) }
    val hide by hideFlow.collectAsState(initial = false)
    var pending by remember { mutableStateOf<Backup.Data?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = runCatching {
                val json = repo.exportJson()
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Dosya açılamadı")
                }
            }
            snackbar.showSnackbar(if (ok.isSuccess) "Yedek kaydedildi" else "Yedek kaydedilemedi: ${ok.exceptionOrNull()?.message}")
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = runCatching {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Dosya açılamadı")
                }
                Backup.parse(text)
            }
            r.onSuccess { pending = it }.onFailure { snackbar.showSnackbar(it.message ?: "Dosya okunamadı") }
        }
    }

    Page(title = "Ayarlar", onBack = onBack, snackbar = snackbar) {
        ProfileForm(state, repo = repo, editing = true)
        formError?.let { Text(it, color = WarnColor, fontWeight = FontWeight.SemiBold) }
        Button(
            onClick = {
                state.build().fold(
                    onSuccess = { (p, g) ->
                        formError = null
                        scope.launch {
                            repo.saveProfileAndGoal(p, g)
                            snackbar.showSnackbar("Kaydedildi")
                        }
                    },
                    onFailure = { formError = it.message },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Profili ve hedefleri kaydet") }

        Section("Adımlar (Health Connect)") {
            HealthConnectBlock(repo, compact = false)
        }

        Section("Widget") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable {
                scope.launch { Prefs.setHideWidgetWeight(ctx, !hide); KiloWidget.refresh(ctx) }
            }) {
                Column(Modifier.weight(1f)) {
                    Text("Widget'ta kiloyu gizle")
                    Muted("Büyük widget'taki kilo trendi ve hedefe kalan kilo ••• olarak görünür.")
                }
                Switch(checked = hide, onCheckedChange = { v ->
                    scope.launch { Prefs.setHideWidgetWeight(ctx, v); KiloWidget.refresh(ctx) }
                })
            }
            Muted("Widget eklemek için ana ekranda boş bir yere uzun bas → Widget'lar → Kilo Takip. Boyutunu kenarlarından çekerek küçük, orta veya büyük yapabilirsin.")
        }

        Section("Yedekleme") {
            Muted("Yedek dosyası kilo, ölçüm ve beslenme gibi sağlık verilerini içerir. Güvendiğin bir yere kaydet. Uygulama verileri otomatik buluta yedeklenmez.")
            Row {
                OutlinedButton(onClick = { exportLauncher.launch("kilo-takip-yedek-$today.json") }) { Text("Dışa aktar") }
                TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                    Text("Geri yükle")
                }
            }
            Muted("Yeni telefonda geri yükledikten sonra Health Connect iznini yeniden vermen gerekir.")
        }

        Section("Gizlilik") {
            Muted("Bütün veriler yalnızca bu telefonda. Hesap, sunucu, reklam ve analitik yok.")
        }
    }

    pending?.let { data ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Yedeği geri yükle?") },
            text = {
                Text(
                    "Dosyada ${data.weighIns.size} tartı, ${data.foods.size} yemek kaydı, ${data.favorites.size} favori ve " +
                        "${data.exercises.size} egzersiz var.\n\nBu telefondaki mevcut verilerin tamamı silinip yedektekilerle değiştirilecek.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        runCatching { repo.restore(data) }
                            .onSuccess { snackbar.showSnackbar("Geri yüklendi") }
                            .onFailure { snackbar.showSnackbar("Geri yüklenemedi: ${it.message}") }
                    }
                }) { Text("Değiştir", color = WarnColor) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Vazgeç") } },
        )
    }
}
