package com.devqissy.mariaagent.voice

import android.Manifest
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.devqissy.mariaagent.R
import com.devqissy.mariaagent.agent.AgentController
import com.devqissy.mariaagent.ui.theme.MariaAgentTheme

class VoicePromptActivity : ComponentActivity() {

    private var voiceManager: VoiceInputManager? = null
    private var statusText by mutableStateOf("در حال آماده‌سازی میکروفون...")
    private var heardText by mutableStateOf("")
    private var isListening by mutableStateOf(false)
    private var errorText by mutableStateOf<String?>(null)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginListening()
        } else {
            errorText = "برای دستور صوتی نیاز به دسترسی میکروفون است."
            statusText = "دسترسی میکروفون رد شد"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voiceManager = VoiceInputManager(this)

        setContent {
            MariaAgentTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { finish() }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                ),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFF0F172A)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isListening) Color(0xFF2563EB) else Color(0xFF334155)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_mic),
                                        contentDescription = "میکروفون",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )

                                if (heardText.isNotBlank()) {
                                    Text(
                                        text = heardText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFF38BDF8)
                                    )
                                }

                                errorText?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFF87171)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(onClick = { finish() }) {
                                        Text("بستن", color = Color(0xFFCBD5E1))
                                    }

                                    if (!isListening) {
                                        Button(onClick = { ensurePermissionAndListen() }) {
                                            Text("تلاش مجدد")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        ensurePermissionAndListen()
    }

    override fun onDestroy() {
        voiceManager?.stop()
        super.onDestroy()
    }

    private fun ensurePermissionAndListen() {
        errorText = null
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
        heardText = ""
        errorText = null
        statusText = "در حال گوش دادن... صحبت کنید"
        isListening = true

        voiceManager?.startListening(
            languageTag = "fa-IR",
            onReady = {
                statusText = "صحبت کنید..."
            },
            onPartial = { partial ->
                heardText = partial
            },
            onResult = { finalText ->
                isListening = false
                heardText = finalText
                statusText = "در حال اجرای دستور..."
                AgentController.start(finalText, applicationContext, minimizeOwnApp = false)
                finish()
            },
            onError = { err ->
                isListening = false
                errorText = err
                statusText = "تشخیص گفتار ناموفق بود"
            }
        )
    }
}
