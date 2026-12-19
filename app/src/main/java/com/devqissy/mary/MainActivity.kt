package com.devqissy.mary

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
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
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var config by remember { mutableStateOf(settingsStore.load()) }

    val agentState by AgentController.state.collectAsState()
    val isAccessibilityEnabled by AgentAccessibilityService.isConnected.collectAsState()
    val wakeWordState by WakeWordService.state.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(if (selectedTab == 0) "Mary" else "تنظیمات API")
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_agent_cursor),
                            contentDescription = "ایجنت"
                        )
                    },
                    label = { Text("ایجنت") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = "تنظیمات API"
                        )
                    },
                    label = { Text("تنظیمات API") }
                )
            }
        }
    ) { innerPadding ->
        if (selectedTab == 0) {
            AgentScreen(
                agentState = agentState,
                wakeWordState = wakeWordState,
                config = config,
                isAccessibilityEnabled = isAccessibilityEnabled,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onOpenApiSettings = { selectedTab = 1 },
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
                onClearLogs = { AgentController.clearLogs() },
                modifier = Modifier.padding(innerPadding)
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
                },
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}
