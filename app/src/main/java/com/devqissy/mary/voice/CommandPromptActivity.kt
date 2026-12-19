package com.devqissy.mary.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.devqissy.mary.R
import com.devqissy.mary.agent.AgentController
import com.devqissy.mary.service.AgentAccessibilityService
import com.devqissy.mary.ui.theme.MaryTheme
import java.util.Locale

class CommandPromptActivity : ComponentActivity() {

    private var voiceManager: VoiceInputManager? = null
    private var voiceCapsuleOnlyMode = false
    private var launchedAgentOnExit = false

    private var commandText by mutableStateOf("")
    private var isListening by mutableStateOf(false)
    private var voiceStatus by mutableStateOf<String?>(null)
    private var isErrorStatus by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginListening()
        } else {
            isListening = false
            voiceStatus = getString(R.string.voice_mic_permission_required)
            isErrorStatus = true
            if (voiceCapsuleOnlyMode) {
                finishSilently()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        disableTransitions()
        voiceManager = VoiceInputManager(this)

        val startVoice = intent.getBooleanExtra(EXTRA_START_VOICE, false)
        val hasCursorOverlay = AgentAccessibilityService.instance?.overlayController != null
        voiceCapsuleOnlyMode = startVoice && hasCursorOverlay

        if (voiceCapsuleOnlyMode) {
            setContent {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { finishSilently() }
                        )
                )
            }
            ensurePermissionAndListen()
            return
        }

        setContent {
            MaryTheme {
                val focusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current

                LaunchedEffect(startVoice) {
                    if (!startVoice) {
                        runCatching { focusRequester.requestFocus() }
                        keyboardController?.show()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                        .imePadding()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                keyboardController?.hide()
                                finishSilently()
                            }
                        )
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            ),
                        shape = RoundedCornerShape(22.dp),
                        border = null,
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF0F172A)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TextField(
                                    value = commandText,
                                    onValueChange = {
                                        commandText = it
                                        if (!isListening) voiceStatus = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(focusRequester),
                                    placeholder = {
                                        Text(
                                            text = stringResource(R.string.prompt_placeholder),
                                            color = Color(0xFF94A3B8)
                                        )
                                    },
                                    maxLines = 3,
                                    shape = RoundedCornerShape(16.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            keyboardController?.hide()
                                            submitAndClose()
                                        }
                                    ),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color(0xFF1E293B),
                                        unfocusedContainerColor = Color(0xFF1E293B),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        cursorColor = Color(0xFF38BDF8),
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        disabledIndicatorColor = Color.Transparent
                                    )
                                )

                                FilledIconButton(
                                    onClick = {
                                        if (isListening) {
                                            voiceManager?.stop()
                                            isListening = false
                                            voiceStatus = null
                                        } else {
                                            keyboardController?.hide()
                                            ensurePermissionAndListen()
                                        }
                                    },
                                    modifier = Modifier.size(46.dp),
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = if (isListening) {
                                            Color(0xFFDC2626)
                                        } else {
                                            Color(0xFF2563EB)
                                        }
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_mic),
                                        contentDescription = stringResource(R.string.cd_voice_command),
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            voiceStatus?.let { status ->
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isErrorStatus) Color(0xFFF87171) else Color(0xFF38BDF8)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        keyboardController?.hide()
                                        finishSilently()
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.btn_close),
                                        color = Color(0xFFCBD5E1)
                                    )
                                }

                                Button(
                                    onClick = {
                                        keyboardController?.hide()
                                        submitAndClose()
                                    },
                                    enabled = commandText.isNotBlank(),
                                    shape = RoundedCornerShape(99.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF2563EB),
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text(stringResource(R.string.btn_run))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (startVoice) {
            ensurePermissionAndListen()
        }
    }

    override fun onDestroy() {
        voiceManager?.stop()
        if (voiceCapsuleOnlyMode) {
            AgentAccessibilityService.instance?.overlayController
                ?.hideVoiceListening(keepActiveForAgent = launchedAgentOnExit)
        }
        WakeWordService.resumeIfRunning(applicationContext)
        super.onDestroy()
    }

    private fun submitAndClose() {
        val trimmed = commandText.trim()
        if (trimmed.isBlank()) return
        voiceManager?.stop()
        launchedAgentOnExit = true
        if (voiceCapsuleOnlyMode) {
            AgentAccessibilityService.instance?.overlayController
                ?.hideVoiceListening(keepActiveForAgent = true)
        }
        AgentController.start(trimmed, applicationContext, minimizeOwnApp = false)
        finishSilently()
    }

    private fun finishSilently() {
        finish()
        disableTransitions()
    }

    @Suppress("DEPRECATION")
    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }

    private fun ensurePermissionAndListen() {
        voiceStatus = null
        isErrorStatus = false
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            beginListening()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun beginListening() {
        WakeWordService.pauseIfRunning(applicationContext)
        voiceStatus = getString(R.string.voice_listening_prompt)
        isErrorStatus = false
        isListening = true

        val overlay = if (voiceCapsuleOnlyMode) {
            AgentAccessibilityService.instance?.overlayController
        } else {
            null
        }
        overlay?.showVoiceListening {
            voiceManager?.stop()
            finishSilently()
        }

        val langTag = if (Locale.getDefault().language == "fa") "fa-IR" else Locale.getDefault().toLanguageTag()
        voiceManager?.startListening(
            languageTag = langTag,
            onReady = {
                voiceStatus = getString(R.string.voice_ready)
                isErrorStatus = false
            },
            onRmsChanged = { rms ->
                overlay?.updateVoiceRms(rms)
            },
            onPartial = { partial ->
                commandText = partial
            },
            onResult = { finalText ->
                isListening = false
                commandText = finalText
                voiceStatus = null
                if (voiceCapsuleOnlyMode) {
                    submitAndClose()
                }
            },
            onError = { err ->
                isListening = false
                voiceStatus = err
                isErrorStatus = true
                if (voiceCapsuleOnlyMode) {
                    finishSilently()
                }
            }
        )
    }

    companion object {
        private const val EXTRA_START_VOICE = "start_voice"

        fun createIntent(context: Context, startVoice: Boolean): Intent {
            return Intent(context, CommandPromptActivity::class.java).apply {
                putExtra(EXTRA_START_VOICE, startVoice)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
        }
    }
}
