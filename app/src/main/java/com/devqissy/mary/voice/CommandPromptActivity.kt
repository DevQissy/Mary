package com.devqissy.mary.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.devqissy.mary.R
import com.devqissy.mary.agent.AgentController
import com.devqissy.mary.ui.theme.MaryTheme

class CommandPromptActivity : ComponentActivity() {

    private var voiceManager: VoiceInputManager? = null
    private var autoRunOnVoice = false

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
            voiceStatus = "برای دستور صوتی نیاز به دسترسی میکروفون است."
            isErrorStatus = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voiceManager = VoiceInputManager(this)
        val startVoice = intent.getBooleanExtra(EXTRA_START_VOICE, false)
        autoRunOnVoice = startVoice

        setContent {
            MaryTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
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
                            .background(Color.Black.copy(alpha = 0.34f))
                            .imePadding()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    keyboardController?.hide()
                                    finish()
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
                                                "دستور را بنویسید یا دکمه صوتی را بزنید...",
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
                                                autoRunOnVoice = false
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
                                            contentDescription = "دستور صوتی",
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
                                            finish()
                                        }
                                    ) {
                                        Text("بستن", color = Color(0xFFCBD5E1))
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
                                        Text("اجرا")
                                    }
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
        WakeWordService.resumeIfRunning(applicationContext)
        super.onDestroy()
    }

    private fun submitAndClose() {
        val trimmed = commandText.trim()
        if (trimmed.isBlank()) return
        voiceManager?.stop()
        AgentController.start(trimmed, applicationContext, minimizeOwnApp = false)
        finish()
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
        voiceStatus = "در حال گوش دادن... صحبت کنید"
        isErrorStatus = false
        isListening = true

        voiceManager?.startListening(
            languageTag = "fa-IR",
            onReady = {
                voiceStatus = "صحبت کنید..."
                isErrorStatus = false
            },
            onPartial = { partial ->
                commandText = partial
            },
            onResult = { finalText ->
                isListening = false
                commandText = finalText
                voiceStatus = null
                if (autoRunOnVoice) {
                    submitAndClose()
                }
            },
            onError = { err ->
                isListening = false
                voiceStatus = err
                isErrorStatus = true
            }
        )
    }

    companion object {
        private const val EXTRA_START_VOICE = "start_voice"

        fun createIntent(context: Context, startVoice: Boolean): Intent {
            return Intent(context, CommandPromptActivity::class.java).apply {
                putExtra(EXTRA_START_VOICE, startVoice)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
    }
}
