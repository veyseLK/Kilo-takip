package com.veysel.kilotakip.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veysel.kilotakip.calc.Snapshot
import com.veysel.kilotakip.data.Favorite
import com.veysel.kilotakip.data.FoodEntry
import com.veysel.kilotakip.data.Repo
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun FoodScreen(repo: Repo, snap: Snapshot, today: LocalDate, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = rememberSnackbar()
    val s = remember(snap, today) { snap.summary(today) }

    var meal by remember { mutableStateOf(defaultMeal()) }
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var fiber by remember { mutableStateOf("") }
    var saveFav by remember { mutableStateOf(false) }
    var favAmount by remember { mutableStateOf("1") }
    var favUnit by remember { mutableStateOf("porsiyon") }
    var error by remember { mutableStateOf<String?>(null) }

    var favorites by remember { mutableStateOf<List<Favorite>>(emptyList()) }
    var recent by remember { mutableStateOf<List<FoodEntry>>(emptyList()) }
    var portionFor by remember { mutableStateOf<Favorite?>(null) }
    LaunchedEffect(snap) {
        favorites = repo.favorites()
        recent = repo.recentFoods()
    }

    fun toast(msg: String) { scope.launch { snackbar.showSnackbar(msg) } }

    Page(title = "Yemek ekle", onBack = onBack, snackbar = snackbar) {
        Text(
            "Bugün ${Fmt.int(s.intakeKcal)} / ${Fmt.int(s.goal.dailyKcal)} kcal · " +
                if (s.remainingKcal >= 0) "${Fmt.int(s.remainingKcal)} kaldı" else "${Fmt.int(-s.remainingKcal)} aşıldı",
            fontWeight = FontWeight.SemiBold,
        )
        Choice(MEALS.map { it to it }, meal) { meal = it }

        Section("Hızlı giriş") {
            NumField("Kalori", kcal, { kcal = it; error = null }, Modifier.fillMaxWidth(), suffix = "kcal", decimal = false)
            TextField1("Ad (isteğe bağlı)", name, { name = it }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Protein", protein, { protein = it }, Modifier.weight(1f), suffix = "g")
                NumField("Lif", fiber, { fiber = it }, Modifier.weight(1f), suffix = "g")
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { saveFav = !saveFav }) {
                Checkbox(checked = saveFav, onCheckedChange = { saveFav = it })
                Text("Favorilere de kaydet")
            }
            if (saveFav) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Miktar", favAmount, { favAmount = it }, Modifier.weight(1f))
                    TextField1("Birim (adet, porsiyon, g)", favUnit, { favUnit = it }, Modifier.weight(1.4f))
                }
                Muted("Değerler bu miktar için kaydedilir; sonra farklı miktar girince oranlanır.")
            }
            error?.let { Text(it, color = WarnColor) }
            Button(
                onClick = {
                    val k = Fmt.parseInt(kcal)
                    if (k == null || k < 0 || k > 5000) { error = "Kaloriyi gir."; return@Button }
                    if (saveFav && name.isBlank()) { error = "Favori için bir ad gir."; return@Button }
                    val amount = Fmt.parse(favAmount)?.takeIf { it > 0 } ?: 1.0
                    val unit = favUnit.trim().ifBlank { "porsiyon" }
                    val p = Fmt.parse(protein)
                    val f = Fmt.parse(fiber)
                    scope.launch {
                        val favId = if (saveFav) repo.saveFavorite(Favorite(name = name.trim(), amount = amount, unit = unit, kcal = k, proteinG = p, fiberG = f, useCount = 1, lastUsed = System.currentTimeMillis())) else null
                        repo.saveFood(
                            FoodEntry(
                                date = today.toString(), time = System.currentTimeMillis(), meal = meal, name = name.trim(),
                                amount = if (saveFav) amount else null, unit = if (saveFav) unit else null,
                                kcal = k, proteinG = p, fiberG = f, favoriteId = favId,
                            ),
                        )
                        name = ""; kcal = ""; protein = ""; fiber = ""; saveFav = false; favAmount = "1"; favUnit = "porsiyon"
                        snackbar.showSnackbar("Eklendi: $k kcal ($meal)")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Ekle") }
        }

        Section("Favoriler") {
            if (favorites.isEmpty()) Muted("Henüz favori yok. Hızlı girişte \"Favorilere de kaydet\"i işaretle.")
            favorites.forEach { fav ->
                PickRow(
                    title = fav.name,
                    subtitle = "${Fmt.plain(fav.amount)} ${fav.unit} · P ${fav.proteinG?.let { Fmt.grams(it) } ?: "—"} · L ${fav.fiberG?.let { Fmt.grams(it) } ?: "—"}",
                    kcal = fav.kcal,
                ) { portionFor = fav }
            }
        }

        Section("Son yenenler") {
            if (recent.isEmpty()) Muted("Adı girilmiş kayıtlar burada görünür.")
            recent.forEach { r ->
                PickRow(
                    title = r.name,
                    subtitle = listOfNotNull(
                        if (r.amount != null && !r.unit.isNullOrBlank()) "${Fmt.plain(r.amount)} ${r.unit}" else null,
                        "P ${r.proteinG?.let { Fmt.grams(it) } ?: "—"} · L ${r.fiberG?.let { Fmt.grams(it) } ?: "—"}",
                    ).joinToString(" · "),
                    kcal = r.kcal,
                ) {
                    scope.launch {
                        repo.saveFood(r.copy(id = 0, date = today.toString(), time = System.currentTimeMillis(), meal = meal))
                        snackbar.showSnackbar("Eklendi: ${r.name} ($meal)")
                    }
                }
            }
        }

        Section("Öğün kopyala") {
            val groups = remember(snap, today) {
                (1L..7L).flatMap { back ->
                    val d = today.minusDays(back)
                    snap.foodsOn(d).groupBy { it.meal }.map { (m, list) -> Triple(d, m, list) }
                }
            }
            if (groups.isEmpty()) Muted("Son 7 günde kopyalanacak öğün yok.")
            groups.forEach { (d, m, list) ->
                PickRow(
                    title = "${Fmt.date(d)} · $m",
                    subtitle = list.joinToString(", ") { it.name.ifBlank { "hızlı giriş" } },
                    kcal = list.sumOf { it.kcal },
                ) {
                    scope.launch {
                        repo.copyFoods(list, today)
                        snackbar.showSnackbar("$m bugüne kopyalandı (${list.size} kayıt). Porsiyonu Bugün ekranından düzenleyebilirsin.")
                    }
                }
            }
        }
    }

    portionFor?.let { fav ->
        FavoriteDialog(
            fav = fav,
            meal = meal,
            onDismiss = { portionFor = null },
            onAdd = { mult ->
                scope.launch {
                    repo.addFromFavorite(fav, mult, meal, today)
                    snackbar.showSnackbar("Eklendi: ${fav.name} ($meal)")
                }
                portionFor = null
            },
            onUpdate = { updated -> scope.launch { repo.saveFavorite(updated) }; portionFor = null; toast("Favori güncellendi") },
            onDelete = { scope.launch { repo.deleteFavorite(fav) }; portionFor = null; toast("Favori silindi") },
        )
    }
}

@Composable
private fun PickRow(title: String, subtitle: String, kcal: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (subtitle.isNotBlank()) Muted(subtitle)
        }
        Text("${Fmt.int(kcal)} kcal", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FavoriteDialog(
    fav: Favorite,
    meal: String,
    onDismiss: () -> Unit,
    onAdd: (Double) -> Unit,
    onUpdate: (Favorite) -> Unit,
    onDelete: () -> Unit,
) {
    var editMode by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf(Fmt.plain(fav.amount)) }
    // düzenleme alanları
    var eName by remember { mutableStateOf(fav.name) }
    var eAmount by remember { mutableStateOf(Fmt.plain(fav.amount)) }
    var eUnit by remember { mutableStateOf(fav.unit) }
    var eKcal by remember { mutableStateOf(fav.kcal.toString()) }
    var eP by remember { mutableStateOf(Fmt.plain(fav.proteinG)) }
    var eF by remember { mutableStateOf(Fmt.plain(fav.fiberG)) }

    val mult = (Fmt.parse(amount) ?: fav.amount) / fav.amount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editMode) "Favoriyi düzenle" else fav.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!editMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.5, 1.0, 1.5, 2.0).forEach { m ->
                            FilterChip(
                                selected = kotlin.math.abs(mult - m) < 1e-6,
                                onClick = { amount = Fmt.plain(fav.amount * m) },
                                label = { Text("×" + Fmt.plain(m)) },
                            )
                        }
                    }
                    NumField("Miktar", amount, { amount = it }, Modifier.fillMaxWidth(), suffix = fav.unit)
                    Text(
                        "${Fmt.int(Math.round(fav.kcal * mult).toInt())} kcal · P ${fav.proteinG?.let { Fmt.grams(it * mult) } ?: "—"} g · L ${fav.fiberG?.let { Fmt.grams(it * mult) } ?: "—"} g",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Muted("Öğün: $meal")
                    TextButton(onClick = { editMode = true }) { Text("Favoriyi düzenle / sil") }
                } else {
                    TextField1("Ad", eName, { eName = it }, Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Miktar", eAmount, { eAmount = it }, Modifier.weight(1f))
                        TextField1("Birim", eUnit, { eUnit = it }, Modifier.weight(1f))
                    }
                    NumField("Kalori", eKcal, { eKcal = it }, Modifier.fillMaxWidth(), suffix = "kcal", decimal = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Protein", eP, { eP = it }, Modifier.weight(1f), suffix = "g")
                        NumField("Lif", eF, { eF = it }, Modifier.weight(1f), suffix = "g")
                    }
                    Muted("Değişiklik geçmiş kayıtları etkilemez.")
                    TextButton(onClick = onDelete) { Text("Favoriyi sil", color = WarnColor) }
                }
            }
        },
        confirmButton = {
            if (!editMode) {
                TextButton(onClick = { if (mult > 0) onAdd(mult) }) { Text("Ekle") }
            } else {
                TextButton(onClick = {
                    val k = Fmt.parseInt(eKcal) ?: return@TextButton
                    val a = Fmt.parse(eAmount)?.takeIf { it > 0 } ?: return@TextButton
                    onUpdate(fav.copy(name = eName.trim().ifBlank { fav.name }, amount = a, unit = eUnit.trim().ifBlank { fav.unit }, kcal = k, proteinG = Fmt.parse(eP), fiberG = Fmt.parse(eF)))
                }) { Text("Kaydet") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
