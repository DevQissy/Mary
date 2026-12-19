package com.devqissy.mary.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
    "تنظیمات را باز کن",
    "ماشین حساب را باز کن و 25 ضربدر 4 را حساب کن",
    "کروم را باز کن و آب و هوای تهران را جستجو کن"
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
        voiceFeedback = "در حال گوش دادن... صحبت کنید"
        isListening = true
        voiceManager.startListening(
            languageTag = "fa-IR",
            onReady = { voiceFeedback = "صحبت کنید..." },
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
            voiceFeedback = "برای دستور صوتی نیاز به دسترسی میکروفون است."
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
            voiceFeedback = "برای بیدارباش صوتی نیاز به دسترسی میکروفون است."
        }
    }

    fun handleWakeWordSwitch(enable: Boolean) {
        if (!enable) {
            onToggleWakeWord(false)
            return
        }
        if (config.picovoiceAccessKey.isBlank()) {
            onOpenApiSettings()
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StatusCard(
                isAccessibilityEnabled = isAccessibilityEnabled,
                hasApiKey = hasApiKey,
                modelName = config.model,
                showFloatingDock = config.showFloatingButton,
                wakeWordState = wakeWordState,
                hasPicovoiceKey = config.picovoiceAccessKey.isNotBlank(),
                wakeWordLabel = config.activeWakeWordLabel,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onOpenApiSettings = onOpenApiSettings,
                onToggleFloatingDock = onToggleFloatingDock,
                onToggleWakeWord = { handleWakeWordSwitch(it) }
            )
        }

        item {
            CommandCard(
                command = command,
                onCommandChange = {
                    command = it
                    if (voiceFeedback != null && !isListening) voiceFeedback = null
                },
                isRunning = agentState.isRunning,
                isListening = isListening,
                voiceFeedback = voiceFeedback,
                canRun = isAccessibilityEnabled && hasApiKey && command.isNotBlank(),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "گزارش اجرای ایجنت",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (agentState.logs.isNotEmpty() && !agentState.isRunning) {
                    TextButton(onClick = onClearLogs) {
                        Text("پاک کردن")
                    }
                }
            }
        }

        if (agentState.logs.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = "هنوز دستوری اجرا نشده است. روی موسواره شناور بزنید تا دستور متنی/صوتی بدهید، یا آن را نگه دارید تا مستقیم با صدا فرمان دهید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(agentState.logs.reversed(), key = { "${it.step}-${it.timestamp}" }) { log ->
                StepLogCard(log = log)
            }
        }
    }
}

@Composable
private fun StatusCard(
    isAccessibilityEnabled: Boolean,
    hasApiKey: Boolean,
    modelName: String,
    showFloatingDock: Boolean,
    wakeWordState: WakeWordState,
    hasPicovoiceKey: Boolean,
    wakeWordLabel: String,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onToggleFloatingDock: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "وضعیت آماده به کار",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            StatusRow(
                label = "سرویس دسترسی‌پذیری و موسواره",
                value = if (isAccessibilityEnabled) "فعال" else "غیرفعال",
                isOk = isAccessibilityEnabled,
                actionLabel = if (isAccessibilityEnabled) "تنظیمات" else "فعال‌سازی",
                onAction = onOpenAccessibilitySettings
            )

            HorizontalDivider()

            StatusRow(
                label = "اتصال مدل هوش مصنوعی",
                value = if (hasApiKey) modelName else "کلید API وارد نشده",
                isOk = hasApiKey,
                actionLabel = "تنظیم API",
                onAction = onOpenApiSettings
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "موسواره شناور روی برنامه‌ها",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "لمس: دستور متنی/صوتی • نگه‌داشتن: فرمان صوتی فوری",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = showFloatingDock,
                    onCheckedChange = onToggleFloatingDock
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "بیدارباش صوتی (Porcupine)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    val subtitle = when {
                        wakeWordState.isRunning -> "فعال — بگویید «${wakeWordState.activeKeyword}»"
                        !wakeWordState.errorMessage.isNullOrBlank() -> wakeWordState.errorMessage
                        hasPicovoiceKey -> "خاموش — کلمه انتخابی: $wakeWordLabel"
                        else -> "ابتدا Picovoice AccessKey را در تنظیمات وارد کنید"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!wakeWordState.errorMessage.isNullOrBlank() && !wakeWordState.isRunning) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Switch(
                    checked = wakeWordState.isRunning,
                    onCheckedChange = onToggleWakeWord
                )
            }
        }
    }
}

@Composable
private fun StatusRow(
    label: String,
    value: String,
    isOk: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isOk) Color(0xFF22C55E) else Color(0xFFEF4444))
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        FilledTonalButton(
            onClick = onAction,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun CommandCard(
    command: String,
    onCommandChange: (String) -> Unit,
    isRunning: Boolean,
    isListening: Boolean,
    voiceFeedback: String?,
    canRun: Boolean,
    statusText: String,
    onToggleVoice: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "دستور به ایجنت",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = command,
                    onValueChange = onCommandChange,
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f),
                    minLines = 2,
                    maxLines = 4,
                    placeholder = { Text("مثلاً: تنظیمات را باز کن یا دکمه میکروفون را بزنید") },
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )
                )

                FilledIconButton(
                    onClick = onToggleVoice,
                    enabled = !isRunning,
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mic),
                        contentDescription = if (isListening) "توقف ضبط صدا" else "دستور صوتی",
                        tint = Color.White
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
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        label = { Text(sample, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            if (isRunning) {
                Button(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("توقف ایجنت")
                }
            } else {
                Button(
                    onClick = onRun,
                    enabled = canRun,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("اجرا با موسواره")
                }
            }

            Text(
                text = "وضعیت: $statusText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StepLogCard(log: AgentStepLog) {
    val containerColor = if (log.isError) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "مرحله ${log.step} • ${log.actionSummary}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (log.isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
            if (log.thought.isNotBlank() && log.thought != log.actionSummary) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = log.thought,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
