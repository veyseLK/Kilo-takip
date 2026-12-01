package com.veysel.kilotakip.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.veysel.kilotakip.calc.Snapshot
import com.veysel.kilotakip.data.Repo
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val route = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        route.value = intent?.getStringExtra("route")
        setContent {
            KiloTheme {
                Surface(Modifier.fillMaxSize()) { AppRoot(route) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route.value = intent.getStringExtra("route")
    }
}

/** Ekranlar arası gezinme: basit bir yığın. */
@Composable
fun AppRoot(route: MutableState<String?>) {
    val ctx = LocalContext.current
    val repo = remember { Repo.get(ctx) }
    val scope = rememberCoroutineScope()
    val version by repo.version.collectAsState()
    var snap by remember { mutableStateOf<Snapshot?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var today by remember { mutableStateOf(LocalDate.now()) }

    LaunchedEffect(version, today) {
        snap = repo.snapshot()
        loaded = true
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        today = LocalDate.now()
        scope.launch { repo.syncSteps() }
    }

    val stack = remember { mutableStateListOf("today") }
    LaunchedEffect(route.value) {
        val r = route.value ?: return@LaunchedEffect
        if (r == "today") {
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
        } else if (stack.last() != r) {
            stack.add(r)
        }
        route.value = null
    }
    fun go(r: String) { stack.add(r) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    val s = snap
    when {
        !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        s == null -> SetupScreen(repo)
        else -> {
            BackHandler(enabled = stack.size > 1) { back() }
            when (stack.last()) {
                "food" -> FoodScreen(repo, s, today, onBack = ::back)
                "exercise" -> ExerciseScreen(repo, s, today, onBack = ::back)
                "weigh" -> WeighScreen(repo, s, today, onBack = ::back)
                "progress" -> ProgressScreen(s, today, onBack = ::back)
                "settings" -> SettingsScreen(repo, s, today, onBack = ::back)
                else -> TodayScreen(repo, s, today, go = ::go)
            }
        }
    }
}

/** Health Connect'in "neden bu izin" ekranı. Uygulama gizlilik özeti. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KiloTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Kilo Takip ve gizlilik", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Kilo Takip, Health Connect'ten yalnızca adım sayını okur. Adımlar, yürüyüşle " +
                                "harcadığın tahmini kaloriyi ve günlük kalori açığını hesaplamak için kullanılır.",
                        )
                        Text(
                            "Bütün veriler yalnızca bu telefonda saklanır. Uygulamada hesap, sunucu, reklam ve " +
                                "analitik yoktur; veriler internete gönderilmez. Yedek dosyasını sadece sen dışa aktarırsın.",
                        )
                        Text("İzni istediğin zaman Health Connect ayarlarından geri alabilirsin.")
                    }
                }
            }
        }
    }
}
