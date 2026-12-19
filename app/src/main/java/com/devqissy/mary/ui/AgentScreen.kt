package com.devqissy.mary.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.devqissy.mary.R
import com.devqissy.mary.model.AgentState
import com.devqissy.mary.model.ApiConfig
import com.devqissy.mary.voice.VoiceInputManager
import com.devqissy.mary.voice.WakeWordService
import com.devqissy.mary.voice.WakeWordState
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val voiceManager = remember(context) { VoiceInputManager(context) }

    var command by rememberSaveable { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var voiceFeedback by remember { mutableStateOf<String?>(null) }
    val hasApiKey = config.apiKey.isNotBlank()

    val sampleCommands = listOf(
        stringResource(R.string.sample_cmd_settings),
        stringResource(R.string.sample_cmd_calculator),
        stringResource(R.string.sample_cmd_weather)
    )

    DisposableEffect(voiceManager) {
        onDispose {
            voiceManager.stop()
            WakeWordService.resumeIfRunning(context)
        }
    }

    fun startVoiceRecognition() {
        WakeWordService.pauseIfRunning(context)
        voiceFeedback = context.getString(R.string.voice_listening_prompt)
        isListening = true
        val langTag = if (Locale.getDefault().language == "fa") "fa-IR" else Locale.getDefault().toLanguageTag()
        voiceManager.startListening(
            languageTag = langTag,
            onReady = { voiceFeedback = context.getString(R.string.voice_ready) },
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
            voiceFeedback = context.getString(R.string.voice_mic_permission_required)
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
            voiceFeedback = context.getString(R.string.voice_wake_mic_permission_required)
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
                sampleCommands = sampleCommands,
                isRunning = agentState.isRunning,
                isListening = isListening,
                voiceFeedback = voiceFeedback,
                canRun = isAccessibilityEnabled && hasApiKey && command.isNotBlank(),
                missingSetupHint = when {
                    !isAccessibilityEnabled -> stringResource(R.string.hint_enable_accessibility)
                    !hasApiKey -> stringResource(R.string.hint_set_api_key)
                    else -> null
                },
                statusText = agentState.statusText.ifBlank { stringResource(R.string.agent_status_ready) },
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
            title = stringResource(R.string.status_accessibility_title),
            subtitle = stringResource(
                if (isAccessibilityEnabled) {
                    R.string.status_accessibility_active
                } else {
                    R.string.status_accessibility_inactive
                }
            ),
            iconRes = R.drawable.ic_access,
            isOk = isAccessibilityEnabled,
            onClick = onOpenAccessibilitySettings,
            modifier = Modifier.weight(1f)
        )
        StatusTile(
            title = stringResource(R.string.status_model_title),
            subtitle = if (hasApiKey) modelName else stringResource(R.string.status_model_unconfigured),
            iconRes = R.drawable.ai_model,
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
    iconRes: Int,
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
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    tint = if (isOk) Color(0xFF22C55E) else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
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
    sampleCommands: List<String>,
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
            Text(
                text = stringResource(R.string.composer_title),
                style = MaterialTheme.typography.titleMedium
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                AnimatedContent(
                    targetState = isListening,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "composer_input_mode"
                ) { listening ->
                    if (listening) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error)
                                )

                                VoiceWaveformBar(
                                    barColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                )

                                FilledIconButton(
                                    onClick = onToggleVoice,
                                    modifier = Modifier.size(40.dp),
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_mic),
                                        contentDescription = stringResource(R.string.cd_stop_voice),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (command.isNotBlank()) {
                                Text(
                                    text = command,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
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
                                        text = stringResource(R.string.composer_placeholder),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    disabledContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    disabledIndicatorColor = Color.Transparent
                                )
                            )

                            AnimatedVisibility(
                                visible = command.isEmpty() && !isRunning,
                                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                                exit = fadeOut() + scaleOut(targetScale = 0.8f)
                            ) {
                                FilledIconButton(
                                    onClick = onToggleVoice,
                                    modifier = Modifier.size(40.dp),
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_mic),
                                        contentDescription = stringResource(R.string.cd_voice_command),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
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
                    Text(stringResource(R.string.btn_stop_operation))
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
                    Text(stringResource(R.string.btn_run_command))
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
private fun VoiceWaveformBar(
    barColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 22
) {
    val transition = rememberInfiniteTransition(label = "voice_waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "waveform_phase"
    )

    Canvas(modifier = modifier) {
        val totalWidth = size.width
        val totalHeight = size.height
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.48f).coerceAtLeast(3.dp.toPx())
        val radius = barWidth / 2f

        for (i in 0 until barCount) {
            val pos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = sin(pos * PI).toFloat().coerceAtLeast(0.28f)
            val wave1 = sin(phase + i * 0.65f).toFloat()
            val wave2 = sin(phase * 1.7f - i * 0.42f).toFloat()
            val amplitude = ((wave1 * 0.6f + wave2 * 0.4f) + 1f) / 2f
            val barHeight = (totalHeight * (0.2f + 0.78f * amplitude * envelope))
                .coerceIn(barWidth, totalHeight)

            val x = i * slotWidth + (slotWidth - barWidth) / 2f
            val y = (totalHeight - barHeight) / 2f

            drawRoundRect(
                color = barColor.copy(alpha = 0.55f + 0.45f * amplitude),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(radius, radius)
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
                text = stringResource(R.string.controls_title),
                style = MaterialTheme.typography.titleMedium
            )

            ToggleRow(
                title = stringResource(R.string.control_cursor_title),
                subtitle = stringResource(R.string.control_cursor_subtitle),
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
                wakeWordState.isLoading -> stringResource(R.string.control_wake_word_loading)
                wakeWordState.isRunning -> stringResource(
                    R.string.control_wake_word_active,
                    wakeWordState.activeKeyword
                )
                !wakeWordState.errorMessage.isNullOrBlank() -> wakeWordState.errorMessage
                else -> stringResource(R.string.control_wake_word_inactive, wakeWordLabel)
            }

            ToggleRow(
                title = stringResource(R.string.control_wake_word_title),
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
