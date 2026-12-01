package com.veysel.kilotakip.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veysel.kilotakip.calc.Calc
import com.veysel.kilotakip.calc.Eta
import com.veysel.kilotakip.calc.Snapshot
import com.veysel.kilotakip.calc.StepSource
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun ProgressScreen(snap: Snapshot, today: LocalDate, onBack: () -> Unit) {
    val goal = remember(snap, today) { snap.goalOn(today) }
    val trend = remember(snap, today) { snap.trendWeight(today) }
    val eta = remember(snap, today) { snap.eta(today) }
    val cum = remember(snap, today) { snap.cumulative(today) }
    val comps = remember(snap) { snap.bodyComps() }
    val weekly = remember(snap) { snap.weeklyAverages() }
    val start = snap.profile.startWeightKg

    Page(title = "İlerleme", onBack = onBack) {
        Section("Kilo") {
            if (trend == null) {
                Muted("Henüz tartı yok. Bugün ekranından \"Tartı / ölçüm ekle\".")
            } else {
                KV("Güncel trend (son 7 gün ort.)", "${Fmt.kg(trend)} kg", bold = true)
                KV("Başlangıç", "${Fmt.kg(start)} kg")
                val lost = start - trend
                KV(if (lost >= 0) "Tartıda ölçülen kayıp" else "Tartıda ölçülen artış", "${Fmt.kg(abs(lost))} kg")
                KV("Hedef", "${Fmt.kg(goal.targetWeightKg)} kg")
                val rem = trend - goal.targetWeightKg
                KV("Hedefe kalan", if (rem > 0) "${Fmt.kg(rem)} kg" else "Ulaşıldı", bold = true)
            }
            Text(
                when (eta) {
                    is Eta.Range -> "Tahmini hedef tarihi: ${Fmt.date(eta.earliest)} – ${Fmt.date(eta.latest)}"
                    Eta.Reached -> "Hedef kiloya ulaştın."
                    Eta.NotLosing -> "Hedef tarihi: son 4 haftanın trendi düşüş göstermiyor."
                    Eta.NotEnoughData -> "Hedef tarihi için trend henüz yeterli değil (son 4 haftada en az 6 tartı, 14 günlük aralık)."
                },
                fontWeight = FontWeight.SemiBold,
            )
            if (snap.weighIns.size >= 2) WeightChart(snap, today)
        }

        if (weekly.isNotEmpty()) {
            Section("Haftalık ortalamalar") {
                weekly.takeLast(8).reversed().forEachIndexed { i, (week, avg) ->
                    val list = weekly.takeLast(8).reversed()
                    val prev = list.getOrNull(i + 1)?.second
                    val diff = prev?.let { avg - it }
                    KV(
                        "${Fmt.dateShort(week)} haftası",
                        "${Fmt.kg(avg)} kg" + (diff?.let { " (" + (if (it <= 0) "−" else "+") + Fmt.kg(abs(it)) + ")" } ?: ""),
                    )
                }
            }
        }

        Section("Kalori açığı") {
            KV(
                if (cum.deficitKcal >= 0) "Toplam tahmini açık" else "Toplam tahmini fazla",
                "≈ ${Fmt.int(abs(cum.deficitKcal))} kcal", bold = true,
            )
            KV("Kaba kilo karşılığı (÷ 7.700)", "≈ ${Fmt.kg(cum.deficitKcal / Calc.KCAL_PER_KG)} kg")
            Muted(
                "${cum.totalDays} günün ${cum.completeDays}'i tamamlandı" +
                    (if (cum.assumedStepDays > 0) " · ${cum.assumedStepDays} günde adım varsayıldı" else "") +
                    ". Yalnızca yeme kaydı tamamlanmış günler sayılır. Bu tahmin, tartıda ölçülen kayıptan ayrıdır.",
            )
        }

        Section("Vücut kompozisyonu (tahmini)") {
            if (comps.isEmpty()) {
                Muted("Tartıyla aynı gün ${if (snap.profile.male) "karın ve boyun" else "bel, kalça ve boyun"} ölçümü girersen burada yağ oranı tahmini görünür.")
            } else {
                val last = comps.last()
                KV("Son ölçüm (${Fmt.date(last.date)})", "%${Fmt.dec(last.bodyFatPct, 1)} yağ", bold = true)
                KV("Yağ kütlesi", "${Fmt.kg(last.fatKg)} kg")
                KV("Yağsız kütle", "${Fmt.kg(last.leanKg)} kg")
                if (comps.size >= 2) {
                    val first = comps.first()
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Muted("${Fmt.date(first.date)} → ${Fmt.date(last.date)}")
                    KV("Tahmini yağ değişimi", signed(last.fatKg - first.fatKg) + " kg")
                    KV("Tahmini yağsız kütle değişimi", signed(last.leanKg - first.leanKg) + " kg")
                    KV("Yağ oranı", "%${Fmt.dec(first.bodyFatPct, 1)} → %${Fmt.dec(last.bodyFatPct, 1)}")
                }
                Muted("US Navy çevre yöntemi ölçüm farklarına duyarlıdır. Yağsız kütle kasın yanında su ve diğer dokuları da içerir; buradan ne kadar kas kaybettiğin okunamaz.")
                if (comps.size >= 2) {
                    Text("Ölçüm geçmişi", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                    comps.takeLast(10).reversed().forEach { c ->
                        val w = snap.weighIns.lastOrNull { it.date == c.date }
                        KV(Fmt.date(c.date), "%${Fmt.dec(c.bodyFatPct, 1)}" + (w?.waistCm?.let { " · ${if (snap.profile.male) "karın" else "bel"} ${Fmt.plain(it)} cm" } ?: ""))
                    }
                }
            }
        }

        Section("Günlük geçmiş") {
            var d = today
            var n = 0
            while (!d.isBefore(snap.startDate) && n < 30) {
                val s = snap.summary(d)
                val st = snap.status[d.toString()]
                val deficit = if (st?.complete == true && st.deficitKcal != null) st.deficitKcal else s.deficitKcal
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "${Fmt.date(d)} · ${s.dayNumber}. gün" + if (s.complete) " ✓" else "",
                            modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                        )
                        Text("${Fmt.int(s.intakeKcal)} / ${Fmt.int(s.goal.dailyKcal)} kcal")
                    }
                    Muted(
                        "P ${Fmt.grams(s.proteinG)} g · L ${Fmt.grams(s.fiberG)} g · " +
                            (if (s.stepSource == StepSource.ASSUMED) "adım yok" else "${Fmt.int(s.steps)} adım") +
                            " · " + (if (deficit >= 0) "açık ≈${Fmt.int(deficit)}" else "fazla ≈${Fmt.int(-deficit)}"),
                    )
                }
                d = d.minusDays(1)
                n++
            }
        }
    }
}

private fun signed(v: Double): String = (if (v <= 0) "−" else "+") + Fmt.kg(abs(v))

@Composable
private fun WeightChart(snap: Snapshot, today: LocalDate) {
    val from = today.minusDays(89)
    val pts = snap.weighIns.filter { it.date >= from.toString() }.map { LocalDate.parse(it.date).toEpochDay() to it.weightKg }
    if (pts.size < 2) return
    val weekly = snap.weeklyAverages().filter { !it.first.isBefore(from.minusDays(6)) }
        .map { it.first.plusDays(3).toEpochDay() to it.second }
    val target = snap.goalOn(today).targetWeightKg
    val line = MaterialTheme.colorScheme.primary
    val dot = MaterialTheme.colorScheme.onSurfaceVariant
    val goalColor = Color(0xFFB0B0B0)
    val minX = pts.minOf { it.first }.toFloat()
    val maxX = maxOf(pts.maxOf { it.first }.toFloat(), minX + 1f)
    val all = pts.map { it.second } + weekly.map { it.second }
    var minY = all.min()
    var maxY = all.max()
    if (target in (minY - 3)..(maxY + 3)) { minY = minOf(minY, target); maxY = maxOf(maxY, target) }
    if (maxY - minY < 1) { maxY += 0.5; minY -= 0.5 }
    Column {
        Canvas(Modifier.fillMaxWidth().height(160.dp).padding(vertical = 8.dp)) {
            fun x(v: Float) = (v - minX) / (maxX - minX) * size.width
            fun y(v: Double) = size.height - ((v - minY) / (maxY - minY)).toFloat() * size.height
            if (target in minY..maxY) {
                drawLine(goalColor, Offset(0f, y(target)), Offset(size.width, y(target)), strokeWidth = 2f)
            }
            pts.forEach { (dx, w) -> drawCircle(dot, radius = 5f, center = Offset(x(dx.toFloat()), y(w))) }
            weekly.zipWithNext().forEach { (a, b) ->
                drawLine(line, Offset(x(a.first.toFloat()), y(a.second)), Offset(x(b.first.toFloat()), y(b.second)), strokeWidth = 6f)
            }
        }
        Muted("Noktalar: tartılar · çizgi: haftalık ortalama · gri: hedef (${Fmt.kg(target)} kg) · ${Fmt.kg(minY)}–${Fmt.kg(maxY)} kg")
    }
}
