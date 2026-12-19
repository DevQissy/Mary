package com.devqissy.mary

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.devqissy.mary.agent.AgentController
import com.devqissy.mary.data.SettingsStore
import com.devqissy.mary.service.AgentAccessibilityService
import com.devqissy.mary.ui.AgentScreen
import com.devqissy.mary.ui.SettingsScreen
import com.devqissy.mary.ui.theme.MaryTheme
import com.devqissy.mary.voice.WakeWordService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settingsStore = SettingsStore(this)

        setContent {
            MaryTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MaryApp(
                        settingsStore = settingsStore,
                        onOpenAccessibilitySettings = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onStartAgentFromApp = { goal ->
                            AgentController.start(
                                goal = goal,
                                context = applicationContext,
                                minimizeOwnApp = true
                            )
                            moveTaskToBack(true)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaryApp(
    settingsStore: SettingsStore,
    onOpenAccessibilitySettings: () -> Unit,
    onStartAgentFromApp: (String) -> Unit
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var config by remember { mutableStateOf(settingsStore.load()) }

    val agentState by AgentController.state.collectAsState()
    val isAccessibilityEnabled by AgentAccessibilityService.isConnected.collectAsState()
    val wakeWordState by WakeWordService.state.collectAsState()
    val context = LocalContext.current

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = { showSettings = false }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_back),
                                contentDescription = "بازگشت"
                            )
                        }
                    }
                },
                title = {
                    if (showSettings) {
                        Text(
                            text = "تنظیمات",
                            style = MaterialTheme.typography.titleLarge
                        )
                    } else {
                        Column {
                            Text(
                                text = "Mary",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "دستیار هوشمند خودکار",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (!showSettings) {
                        FilledTonalIconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(42.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = "تنظیمات",
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = showSettings,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "screen_transition",
            modifier = Modifier.padding(innerPadding)
        ) { isSettings ->
            if (!isSettings) {
                AgentScreen(
                    agentState = agentState,
                    wakeWordState = wakeWordState,
                    config = config,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenApiSettings = { showSettings = true },
                    onToggleFloatingDock = { enabled ->
                        val updated = config.copy(showFloatingButton = enabled)
                        config = updated
                        settingsStore.save(updated)
                        AgentAccessibilityService.instance?.updateFloatingDockPreference(enabled)
                    },
                    onToggleWakeWord = { enabled ->
                        val updated = config.copy(wakeWordEnabled = enabled)
                        config = updated
                        settingsStore.save(updated)
                        if (enabled) {
                            WakeWordService.start(context)
                        } else {
                            WakeWordService.stop(context)
                        }
                    },
                    onRunCommand = onStartAgentFromApp,
                    onStop = { AgentController.stop() },
                    onClearLogs = { AgentController.clearLogs() }
                )
            } else {
                SettingsScreen(
                    config = config,
                    onSave = { updated ->
                        config = updated
                        settingsStore.save(updated)
                        if (wakeWordState.isRunning) {
                            WakeWordService.start(context)
                        }
                    }
                )
            }
        }
    }
}
