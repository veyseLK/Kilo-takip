package com.veysel.kilotakip.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.veysel.kilotakip.calc.DaySummary
import com.veysel.kilotakip.calc.StepSource
import com.veysel.kilotakip.data.Prefs
import com.veysel.kilotakip.data.Repo
import com.veysel.kilotakip.ui.Fmt
import com.veysel.kilotakip.ui.MainActivity
import java.time.LocalDate

val RouteKey = ActionParameters.Key<String>("route")

private val BG = Color(0xFF17211C)
private val ACCENT = Color(0xFF4CC38A)
private val WARN = Color(0xFFFF8A65)
private val TEXT = Color(0xFFF2F5F3)
private val MUTED = Color(0xFFA9B8AF)
private val TRACK = Color(0xFF2C3A33)

private data class WidgetData(
    val sum: DaySummary,
    val trendKg: Double?,
    val toGoalKg: Double?,
    val hideWeight: Boolean,
)

class KiloWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = load(context)
        provideContent { Body(data) }
    }

    private suspend fun load(context: Context): WidgetData? {
        val snap = Repo.get(context).snapshot() ?: return null
        val today = LocalDate.now()
        val sum = snap.summary(today)
        val trend = snap.trendWeight(today)
        return WidgetData(
            sum = sum,
            trendKg = trend,
            toGoalKg = trend?.let { it - sum.goal.targetWeightKg },
            hideWeight = Prefs.hideWidgetWeight(context),
        )
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val MEDIUM = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 220.dp)

        suspend fun refresh(context: Context) {
            try {
                KiloWidget().updateAll(context)
            } catch (_: Exception) {
            }
        }
    }
}

class KiloWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KiloWidget()
}

private fun style(size: Int, color: Color = TEXT, bold: Boolean = false) = TextStyle(
    color = ColorProvider(color),
    fontSize = size.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
)

private fun open(route: String) = actionStartActivity<MainActivity>(actionParametersOf(RouteKey to route))

@Composable
private fun Body(d: WidgetData?) {
    val size = LocalSize.current
    val large = size.width >= KiloWidget.LARGE.width && size.height >= KiloWidget.LARGE.height
    val medium = !large && size.width >= KiloWidget.MEDIUM.width

    Column(
        modifier = GlanceModifier.fillMaxSize().background(BG).cornerRadius(20.dp).padding(12.dp)
            .clickable(open("today")),
    ) {
        if (d == null) {
            Text("Kilo Takip", style = style(16, bold = true))
            Spacer(GlanceModifier.height(6.dp))
            Text("Kurulumu tamamlamak için dokun", style = style(13, MUTED))
        } else {
            val s = d.sum
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("${s.dayNumber}. Gün", style = style(if (medium || large) 16 else 15, bold = true))
                    Text(
                        "${Fmt.int(s.intakeKcal)} / ${Fmt.int(s.goal.dailyKcal)} kcal",
                        style = style(13, MUTED),
                    )
                }
                Box(
                    modifier = GlanceModifier.size(36.dp).background(ACCENT).cornerRadius(18.dp).clickable(open("food")),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", style = style(22, Color(0xFF0E1A14), bold = true))
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            val progress = if (s.goal.dailyKcal > 0) (s.intakeKcal.toFloat() / s.goal.dailyKcal).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(
                progress = progress,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = ColorProvider(if (s.remainingKcal < 0) WARN else ACCENT),
                backgroundColor = ColorProvider(TRACK),
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                if (s.remainingKcal >= 0) "${Fmt.int(s.remainingKcal)} kcal kaldı" else "${Fmt.int(-s.remainingKcal)} kcal aşıldı",
                style = style(if (medium || large) 15 else 14, if (s.remainingKcal < 0) WARN else TEXT, bold = true),
            )

            if (medium || large) {
                Spacer(GlanceModifier.height(6.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Text(
                        "Protein " + Fmt.grams(s.proteinG) + (s.goal.proteinG?.let { "/$it" } ?: "") + " g",
                        style = style(12, MUTED), modifier = GlanceModifier.defaultWeight(),
                    )
                    Text(
                        "Lif " + Fmt.grams(s.fiberG) + (s.goal.fiberG?.let { "/$it" } ?: "") + " g",
                        style = style(12, MUTED), modifier = GlanceModifier.defaultWeight(),
                    )
                }
                Spacer(GlanceModifier.height(2.dp))
                Text(
                    stepsLine(s),
                    style = style(12, MUTED),
                    modifier = GlanceModifier.clickable(open("today")),
                )
            }

            if (large) {
                Spacer(GlanceModifier.height(8.dp))
                Text(
                    "Egzersiz ${Fmt.int(s.exerciseKcal)} kcal · Gün sonu harcama ≈${Fmt.int(s.expenditureKcal)}",
                    style = style(12, MUTED),
                )
                Text(
                    if (s.deficitKcal >= 0) "Tahmini açık ≈${Fmt.int(s.deficitKcal)} kcal" else "Tahmini fazla ≈${Fmt.int(-s.deficitKcal)} kcal",
                    style = style(13, if (s.deficitKcal >= 0) ACCENT else WARN, bold = true),
                )
                Spacer(GlanceModifier.height(8.dp))
                val weightText = when {
                    d.hideWeight -> "Kilo trendi •••  ·  Hedefe •••"
                    d.trendKg == null -> "Henüz tartı yok"
                    else -> "Trend ${Fmt.kg(d.trendKg)} kg  ·  " +
                        (if ((d.toGoalKg ?: 0.0) > 0) "Hedefe ${Fmt.kg(d.toGoalKg!!)} kg" else "Hedefe ulaşıldı")
                }
                Text(weightText, style = style(13, TEXT), modifier = GlanceModifier.clickable(open("progress")))
            }
        }
    }
}

private fun stepsLine(s: DaySummary): String = when (s.stepSource) {
    StepSource.ASSUMED -> "Adım verisi yok"
    StepSource.MANUAL -> "${Fmt.int(s.steps)} adım (elle) · ≈${Fmt.int(s.walkKcal)} kcal"
    StepSource.AUTO -> "${Fmt.int(s.steps)} adım · ≈${Fmt.int(s.walkKcal)} kcal" +
        (s.lastSync?.let { " · ${Fmt.time(it)}" } ?: "")
}
