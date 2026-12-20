package com.dex.dw.ui.intervention

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.dex.dw.DexApplication
import com.dex.dw.core.designsystem.DexGroupedSurface
import com.dex.dw.core.designsystem.DexStatusChip
import com.dex.dw.core.designsystem.DexTheme
import com.dex.dw.core.designsystem.StatusTone
import com.dex.dw.data.local.DexUserPreferences
import kotlinx.coroutines.launch

class AppBlockedActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: run {
            finish()
            return
        }
        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: pkg
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "App blocked"
        val detail = intent.getStringExtra(EXTRA_DETAIL) ?: "Blocked by your Dex DW rules."
        val strictMode = intent.getBooleanExtra(EXTRA_STRICT, false)
        val emergencyAllowed = intent.getBooleanExtra(EXTRA_EMERGENCY_ALLOWED, false)

        val container = (application as DexApplication).container

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goHome()
                }
            }
        )

        setContent {
            val prefs by container.preferencesRepository.preferencesFlow
                .collectAsStateWithLifecycle(initialValue = DexUserPreferences())

            DexTheme(themeMode = prefs.themeMode) {
                var emergencyMessage by remember { mutableStateOf<String?>(null) }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(horizontal = DexTheme.spacing.lg, vertical = DexTheme.spacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Spacer(modifier = Modifier.height(DexTheme.spacing.md))

                        DexGroupedSurface {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(DexTheme.spacing.lg),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Block,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.height(DexTheme.spacing.sm))
                                Text(
                                    text = appName,
                                    style = MaterialTheme.typography.headlineLarge,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DexTheme.semantic.danger,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(DexTheme.spacing.xs))
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (strictMode) {
                                    Spacer(modifier = Modifier.height(DexTheme.spacing.sm))
                                    DexStatusChip(
                                        text = "Strict mode active",
                                        tone = StatusTone.WARNING
                                    )
                                }
                                emergencyMessage?.let { msg ->
                                    Spacer(modifier = Modifier.height(DexTheme.spacing.sm))
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = DexTheme.semantic.danger,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(DexTheme.spacing.xs)
                        ) {
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { goHome() }
                            ) {
                                Text("Return home")
                            }

                            if (emergencyAllowed && !strictMode) {
                                OutlinedButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        lifecycleScope.launch {
                                            val granted = container.rulesRepository.grantEmergencyPass(pkg)
                                            if (granted) {
                                                finish()
                                            } else {
                                                emergencyMessage = "Emergency pass is currently on cooldown."
                                            }
                                        }
                                    }
                                ) {
                                    Text("Use ${prefs.emergencyPassMinutes}m emergency pass")
                                }
                            }
                        }
                    }
                }
            }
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
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_DETAIL = "detail"
        private const val EXTRA_STRICT = "strict"
        private const val EXTRA_EMERGENCY_ALLOWED = "emergency_allowed"

        fun createIntent(
            context: Context,
            packageName: String,
            appName: String,
            title: String,
            detail: String,
            strictMode: Boolean,
            emergencyAllowed: Boolean
        ): Intent = Intent(context, AppBlockedActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_APP_NAME, appName)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_DETAIL, detail)
            putExtra(EXTRA_STRICT, strictMode)
            putExtra(EXTRA_EMERGENCY_ALLOWED, emergencyAllowed)
        }
    }
}
