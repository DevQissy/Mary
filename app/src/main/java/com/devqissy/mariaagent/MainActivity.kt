package com.devqissy.mariaagent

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
import com.devqissy.mariaagent.agent.AgentController
import com.devqissy.mariaagent.data.SettingsStore
import com.devqissy.mariaagent.service.AgentAccessibilityService
import com.devqissy.mariaagent.ui.AgentScreen
import com.devqissy.mariaagent.ui.SettingsScreen
import com.devqissy.mariaagent.ui.theme.MariaAgentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settingsStore = SettingsStore(this)

        setContent {
            MariaAgentTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MariaApp(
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
private fun MariaApp(
    settingsStore: SettingsStore,
    onOpenAccessibilitySettings: () -> Unit,
    onStartAgentFromApp: (String) -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var config by remember { mutableStateOf(settingsStore.load()) }

    val agentState by AgentController.state.collectAsState()
    val isAccessibilityEnabled by AgentAccessibilityService.isConnected.collectAsState()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(if (selectedTab == 0) "ماریا ایجنت" else "تنظیمات API")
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
                },
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}
