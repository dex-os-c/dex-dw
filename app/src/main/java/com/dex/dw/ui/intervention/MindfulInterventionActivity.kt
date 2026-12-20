package com.dex.dw.ui.intervention

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.dex.dw.DexApplication
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexMascot
import com.dex.dw.core.designsystem.DexPose
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.util.Formatters
import com.dex.dw.data.local.DexUserPreferences
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MindfulInterventionActivity : ComponentActivity() {

    private var outcomeLogged = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: run {
            finish()
            return
        }
        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: pkg
        val delaySeconds = intent.getIntExtra(EXTRA_DELAY_SECONDS, 5).coerceIn(1, 60)
        val graceMinutes = intent.getIntExtra(EXTRA_GRACE_MINUTES, 5).coerceIn(1, 60)
        val todayUsageMillis = intent.getLongExtra(EXTRA_TODAY_USAGE_MILLIS, 0L)

        val container = (application as DexApplication).container
        var currentIntention = "Quick check"

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    commitAndExit(
                        outcome = "RETURNED_HOME",
                        intention = currentIntention,
                        pkg = pkg,
                        appName = appName,
                        delaySeconds = delaySeconds,
                        graceMinutes = graceMinutes,
                        todayUsageMillis = todayUsageMillis
                    )
                }
            }
        )

        setContent {
            val prefs by container.preferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = DexUserPreferences())

            DexTheme(themeMode = prefs.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MindfulInterventionScreen(
                        appName = appName,
                        delaySeconds = delaySeconds,
                        graceMinutes = graceMinutes,
                        todayUsageMillis = todayUsageMillis,
                        onIntentionChanged = { currentIntention = it },
                        onReturnHome = { intention ->
                            commitAndExit(
                                outcome = "RETURNED_HOME",
                                intention = intention,
                                pkg = pkg,
                                appName = appName,
                                delaySeconds = delaySeconds,
                                graceMinutes = graceMinutes,
                                todayUsageMillis = todayUsageMillis
                            )
                        },
                        onContinue = { intention ->
                            commitAndExit(
                                outcome = "PROCEEDED",
                                intention = intention,
                                pkg = pkg,
                                appName = appName,
                                delaySeconds = delaySeconds,
                                graceMinutes = graceMinutes,
                                todayUsageMillis = todayUsageMillis
                            )
                        }
                    )
                }
            }
        }
    }

    private fun commitAndExit(
        outcome: String,
        intention: String,
        pkg: String,
        appName: String,
        delaySeconds: Int,
        graceMinutes: Int,
        todayUsageMillis: Long
    ) {
        if (outcomeLogged) return
        outcomeLogged = true
        val container = (application as DexApplication).container
        lifecycleScope.launch {
            withContext(NonCancellable) {
                container.rulesRepository.recordInterventionOutcome(
                    packageName = pkg,
                    appName = appName,
                    delaySeconds = delaySeconds,
                    intention = intention,
                    outcome = outcome,
                    usageAtInterventionMillis = todayUsageMillis,
                    graceMinutes = graceMinutes
                )
                if (outcome == "RETURNED_HOME") {
                    container.gamificationRepository.refreshAchievements()
                }
            }
            if (outcome == "RETURNED_HOME") goHome() else finish()
        }
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(home) }
        finish()
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "pkg"
        private const val EXTRA_APP_NAME = "app_name"
        private const val EXTRA_DELAY_SECONDS = "delay_sec"
        private const val EXTRA_GRACE_MINUTES = "grace_min"
        private const val EXTRA_TODAY_USAGE_MILLIS = "today_usage_ms"

        fun createIntent(
            context: Context,
            packageName: String,
            appName: String,
            delaySeconds: Int,
            graceMinutes: Int,
            todayUsageMillis: Long
        ): Intent = Intent(context, MindfulInterventionActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_APP_NAME, appName)
            putExtra(EXTRA_DELAY_SECONDS, delaySeconds)
            putExtra(EXTRA_GRACE_MINUTES, graceMinutes)
            putExtra(EXTRA_TODAY_USAGE_MILLIS, todayUsageMillis)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MindfulInterventionScreen(
    appName: String,
    delaySeconds: Int,
    graceMinutes: Int,
    todayUsageMillis: Long,
    onIntentionChanged: (String) -> Unit,
    onReturnHome: (intention: String) -> Unit,
    onContinue: (intention: String) -> Unit
) {
    var secondsLeft by remember { mutableIntStateOf(delaySeconds) }
    var breathingIn by remember { mutableStateOf(true) }
    var selectedIntention by remember { mutableStateOf("Quick check") }
    val intentions = listOf("Quick check", "Reply to message", "Work / Study", "Taking a break", "Habitual open")

    LaunchedEffect(delaySeconds) {
        while (secondsLeft > 0) {
            breathingIn = (secondsLeft % 2 == 0)
            delay(1_000L)
            secondsLeft--
        }
    }

    val ringFraction by animateFloatAsState(
        targetValue = if (secondsLeft <= 0) 0.55f else if (breathingIn) 0.88f else 0.45f,
        animationSpec = tween(durationMillis = 850),
        label = "breathRing"
    )
    val accent = DexTheme.semantic.chartPrimary
    val track = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = DexTheme.spacing.lg, vertical = DexTheme.spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DexMascot(pose = DexPose.THINKING, size = 110.dp, floating = true)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Pause before opening",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = appName,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Used ${Formatters.formatDuration(todayUsageMillis)} today",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(164.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseRadius = size.minDimension / 2f
                drawCircle(
                    color = track,
                    radius = baseRadius * 0.90f,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = accent.copy(alpha = 0.7f),
                    radius = baseRadius * ringFraction,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (secondsLeft > 0) "${secondsLeft}s" else "0s",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (secondsLeft > 0) {
                        if (breathingIn) "Breathe in" else "Breathe out"
                    } else {
                        "Choose intentionally"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        DexGroupedSurface {
            Column(modifier = Modifier.padding(DexTheme.spacing.md)) {
                Text(
                    text = "Intention",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    intentions.forEach { option ->
                        FilterChip(
                            selected = selectedIntention == option,
                            onClick = {
                                selectedIntention = option
                                onIntentionChanged(option)
                            },
                            label = { Text(option) }
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)
        ) {
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onReturnHome(selectedIntention) }
            ) {
                Text("Return home")
            }
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                enabled = secondsLeft <= 0,
                onClick = { onContinue(selectedIntention) }
            ) {
                Text(
                    if (secondsLeft > 0) "Wait ${secondsLeft}s to continue"
                    else "Continue for ${graceMinutes}m"
                )
            }
        }
    }
}
