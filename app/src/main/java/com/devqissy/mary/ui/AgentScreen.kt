package com.devqissy.mary.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.devqissy.mary.R
import com.devqissy.mary.model.AgentState
import com.devqissy.mary.model.AgentStepLog
import com.devqissy.mary.model.ApiConfig
import com.devqissy.mary.voice.VoiceInputManager
import com.devqissy.mary.voice.WakeWordService
import com.devqissy.mary.voice.WakeWordState

private val sampleCommands = listOf(
    "تنظیمات دستگاه را باز کن",
    "ماشین‌حساب را باز کن و ۲۵ ضربدر ۴ را محاسبه کن",
    "در کروم وضعیت آب‌وهوای تهران را جستجو کن"
)

@Composable
fun AgentScreen(
    agentState: AgentState,
    wakeWordState: WakeWordState,
    config: ApiConfig,
    isAccessibilityEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onToggleFloatingDock: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onRunCommand: (String) -> Unit,
    onStop: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val voiceManager = remember(context) { VoiceInputManager(context) }

    var command by rememberSaveable { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var voiceFeedback by remember { mutableStateOf<String?>(null) }
    val hasApiKey = config.apiKey.isNotBlank()

    DisposableEffect(voiceManager) {
        onDispose {
            voiceManager.stop()
            WakeWordService.resumeIfRunning(context)
        }
    }

    fun startVoiceRecognition() {
        WakeWordService.pauseIfRunning(context)
        voiceFeedback = "در حال گوش دادن... فرمان خود را بیان کنید"
        isListening = true
        voiceManager.startListening(
            languageTag = "fa-IR",
            onReady = { voiceFeedback = "گوش می‌دهم..." },
            onPartial = { partial -> command = partial },
            onResult = { finalText ->
                isListening = false
                command = finalText
                voiceFeedback = null
                WakeWordService.resumeIfRunning(context)
            },
            onError = { err ->
                isListening = false
                voiceFeedback = err
                WakeWordService.resumeIfRunning(context)
            }
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecognition()
        } else {
            voiceFeedback = "برای ثبت فرمان صوتی، دسترسی میکروفون مورد نیاز است."
        }
    }

    val wakeWordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            onToggleWakeWord(true)
        } else {
            voiceFeedback = "برای فعال‌سازی بیدارباش صوتی، دسترسی میکروفون مورد نیاز است."
        }
    }

    fun handleWakeWordSwitch(enable: Boolean) {
        if (!enable) {
            onToggleWakeWord(false)
            return
        }
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isEmpty()) {
            onToggleWakeWord(true)
        } else {
            wakeWordPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    fun onToggleVoice() {
        if (isListening) {
            voiceManager.stop()
            isListening = false
            voiceFeedback = null
            WakeWordService.resumeIfRunning(context)
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startVoiceRecognition()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            QuickStatusRow(
                isAccessibilityEnabled = isAccessibilityEnabled,
                hasApiKey = hasApiKey,
                modelName = config.model,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onOpenApiSettings = onOpenApiSettings
            )
        }

        item {
            CommandComposerCard(
                command = command,
                onCommandChange = {
                    command = it
                    if (voiceFeedback != null && !isListening) voiceFeedback = null
                },
                isRunning = agentState.isRunning,
                isListening = isListening,
                voiceFeedback = voiceFeedback,
                canRun = isAccessibilityEnabled && hasApiKey && command.isNotBlank(),
                missingSetupHint = when {
                    !isAccessibilityEnabled -> "برای شروع اجرا، ابتدا سرویس دسترسی‌پذیری را فعال کنید."
                    !hasApiKey -> "برای شروع اجرا، کلید API را از بخش تنظیمات وارد کنید."
                    else -> null
                },
                statusText = agentState.statusText,
                onToggleVoice = { onToggleVoice() },
                onRun = {
                    if (isListening) {
                        voiceManager.stop()
                        isListening = false
                    }
                    onRunCommand(command)
                },
                onStop = onStop
            )
        }

        item {
            QuickControlsCard(
                showFloatingCursor = config.showFloatingButton,
                wakeWordState = wakeWordState,
                wakeWordLabel = config.activeWakeWordLabel,
                onToggleFloatingCursor = onToggleFloatingDock,
                onToggleWakeWord = { handleWakeWordSwitch(it) }
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "تاریخچه اجرا",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (agentState.logs.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "${agentState.logs.size} گام",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (agentState.logs.isNotEmpty() && !agentState.isRunning) {
                    TextButton(onClick = onClearLogs) {
                        Text("پاک‌سازی")
                    }
                }
            }
        }

        if (agentState.logs.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = "گزارش گام‌های اجرا‌شده در این بخش نمایش داده می‌شود. می‌توانید فرمان را از کادر بالا، از طریق موسواره شناور یا با گفتن عبارت بیدارباش اجرا کنید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(agentState.logs.reversed(), key = { "${it.step}-${it.timestamp}" }) { log ->
                StepTimelineCard(log = log)
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuickStatusRow(
    isAccessibilityEnabled: Boolean,
    hasApiKey: Boolean,
    modelName: String,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenApiSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatusTile(
            title = "سرویس کنترل صفحه",
            subtitle = if (isAccessibilityEnabled) "فعال و متصل" else "نیازمند فعال‌سازی",
            isOk = isAccessibilityEnabled,
            onClick = onOpenAccessibilitySettings,
            modifier = Modifier.weight(1f)
        )
        StatusTile(
            title = "مدل هوش مصنوعی",
            subtitle = if (hasApiKey) modelName else "تنظیم نشده",
            isOk = hasApiKey,
            onClick = onOpenApiSettings,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatusTile(
    title: String,
    subtitle: String,
    isOk: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isOk) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isOk) Color(0xFF22C55E) else MaterialTheme.colorScheme.error)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CommandComposerCard(
    command: String,
    onCommandChange: (String) -> Unit,
    isRunning: Boolean,
    isListening: Boolean,
    voiceFeedback: String?,
    canRun: Boolean,
    missingSetupHint: String?,
    statusText: String,
    onToggleVoice: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "فرمان جدید",
                    style = MaterialTheme.typography.titleMedium
                )
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (isRunning) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    }
                ) {
                    Text(
                        text = if (isRunning) "در حال اجرا" else "آماده",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isRunning) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextField(
                    value = command,
                    onValueChange = onCommandChange,
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f),
                    minLines = 2,
                    maxLines = 4,
                    placeholder = {
                        Text(
                            text = "فرمان خود را بنویسید یا از ورودی صوتی استفاده کنید...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )
                )

                FilledIconButton(
                    onClick = onToggleVoice,
                    enabled = !isRunning,
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (isListening) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mic),
                        contentDescription = if (isListening) "توقف دریافت صدا" else "فرمان صوتی",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (!voiceFeedback.isNullOrBlank()) {
                Text(
                    text = voiceFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isListening) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sampleCommands) { sample ->
                    SuggestionChip(
                        onClick = { if (!isRunning) onCommandChange(sample) },
                        border = null,
                        shape = RoundedCornerShape(99.dp),
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        label = {
                            Text(
                                text = sample,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }

            if (isRunning) {
                Button(
                    onClick = onStop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("توقف عملیات")
                }
            } else {
                Button(
                    onClick = onRun,
                    enabled = canRun,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("اجرای فرمان")
                }
            }

            Text(
                text = missingSetupHint ?: statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (missingSetupHint != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun QuickControlsCard(
    showFloatingCursor: Boolean,
    wakeWordState: WakeWordState,
    wakeWordLabel: String,
    onToggleFloatingCursor: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "کنترل‌های سریع",
                style = MaterialTheme.typography.titleMedium
            )

            ToggleRow(
                title = "موسواره شناور روی برنامه‌ها",
                subtitle = "لمس کوتاه برای فرمان متنی و نگه‌داشتن برای فرمان صوتی",
                checked = showFloatingCursor,
                onCheckedChange = onToggleFloatingCursor
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )

            val wakeSubtitle = when {
                wakeWordState.isLoading -> "در حال آماده‌سازی مدل آفلاین فارسی..."
                wakeWordState.isRunning -> "فعال — برای شروع بگویید «${wakeWordState.activeKeyword}»"
                !wakeWordState.errorMessage.isNullOrBlank() -> wakeWordState.errorMessage
                else -> "غیرفعال — تشخیص آفلاین عبارت «$wakeWordLabel» بدون اینترنت"
            }

            ToggleRow(
                title = "بیدارباش صوتی آفلاین",
                subtitle = wakeSubtitle,
                subtitleIsError = !wakeWordState.errorMessage.isNullOrBlank() && !wakeWordState.isRunning,
                checked = wakeWordState.isRunning || wakeWordState.isLoading,
                enabled = !wakeWordState.isLoading,
                onCheckedChange = onToggleWakeWord
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitleIsError: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (subtitleIsError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun StepTimelineCard(log: AgentStepLog) {
    val containerColor = if (log.isError) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    val badgeContainer = if (log.isError) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val badgeText = if (log.isError) {
        MaterialTheme.colorScheme.onError
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(badgeContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${log.step}",
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeText,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = log.actionSummary,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (log.isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (log.thought.isNotBlank() && log.thought != log.actionSummary) {
                    Text(
                        text = log.thought,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
