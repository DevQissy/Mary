package com.devqissy.mary.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.devqissy.mary.llm.LlmClient
import com.devqissy.mary.model.ApiConfig
import com.devqissy.mary.model.ApiProvider
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    config: ApiConfig,
    onSave: (ApiConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    var provider by remember(config) { mutableStateOf(config.provider) }
    var apiKey by remember(config) { mutableStateOf(config.apiKey) }
    var model by remember(config) { mutableStateOf(config.model) }
    var baseUrl by remember(config) { mutableStateOf(config.baseUrl) }
    var sendScreenshot by remember(config) { mutableStateOf(config.sendScreenshot) }
    var maxSteps by remember(config) { mutableFloatStateOf(config.maxSteps.toFloat()) }
    var showKey by remember { mutableStateOf(false) }

    var picovoiceKey by remember(config) { mutableStateOf(config.picovoiceAccessKey) }
    var showPicovoiceKey by remember { mutableStateOf(false) }
    var wakeWordBuiltIn by remember(config) { mutableStateOf(config.wakeWordBuiltIn) }
    var wakeWordCustomPath by remember(config) { mutableStateOf(config.wakeWordCustomPath) }
    var wakeWordCustomName by remember(config) { mutableStateOf(config.wakeWordCustomName) }
    var wakeWordSensitivity by remember(config) { mutableFloatStateOf(config.wakeWordSensitivity) }

    var testing by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val llmClient = remember { LlmClient() }

    val ppnPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val imported = importPpnFile(context, uri)
        if (imported != null) {
            wakeWordCustomPath = imported.first
            wakeWordCustomName = imported.second
            feedback = "فایل بیدارباش «${imported.second}» بارگذاری شد. برای اعمال، ذخیره تنظیمات را بزنید."
            feedbackIsError = false
        } else {
            feedback = "خواندن فایل .ppn ناموفق بود."
            feedbackIsError = true
        }
    }

    fun currentDraft() = config.copy(
        provider = provider,
        apiKey = apiKey.trim(),
        model = model.trim(),
        baseUrl = baseUrl.trim(),
        sendScreenshot = sendScreenshot,
        maxSteps = maxSteps.roundToInt(),
        picovoiceAccessKey = picovoiceKey.trim(),
        wakeWordBuiltIn = wakeWordBuiltIn,
        wakeWordCustomPath = wakeWordCustomPath,
        wakeWordCustomName = wakeWordCustomName,
        wakeWordSensitivity = wakeWordSensitivity
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "پیشنهاد مدل‌های رایگان",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "برای انتخاب سریع یکی از مدل‌های رایگان زیر را لمس کنید:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ApiConfig.presets) { preset ->
                            val selected = provider == preset.provider && model.trim() == preset.model
                            FilterChip(
                                selected = selected,
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                onClick = {
                                    provider = preset.provider
                                    model = preset.model
                                    if (preset.baseUrl.isNotBlank()) {
                                        baseUrl = preset.baseUrl
                                    }
                                    feedback = null
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "تنظیمات اتصال API",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApiProvider.entries.forEach { item ->
                            FilterChip(
                                selected = provider == item,
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                onClick = { provider = item },
                                label = {
                                    Text(
                                        if (item == ApiProvider.GEMINI) "Gemini" else "OpenAI-Compatible"
                                    )
                                }
                            )
                        }
                    }

                    val borderlessColors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        TextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API Key") },
                            singleLine = true,
                            visualTransformation = if (showKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                TextButton(onClick = { showKey = !showKey }) {
                                    Text(if (showKey) "مخفی" else "نمایش")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = borderlessColors
                        )

                        TextField(
                            value = model,
                            onValueChange = { model = it },
                            label = { Text("Model Name") },
                            singleLine = true,
                            placeholder = { Text("gemini-2.5-flash") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = borderlessColors
                        )

                        if (provider == ApiProvider.OPENAI_COMPATIBLE) {
                            TextField(
                                value = baseUrl,
                                onValueChange = { baseUrl = it },
                                label = { Text("Base URL") },
                                singleLine = true,
                                placeholder = { Text("https://api.groq.com/openai/v1") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = borderlessColors
                            )
                        }
                    }

                    Text(
                        text = if (provider == ApiProvider.GEMINI) {
                            "کلید رایگان Gemini را می‌توانید از Google AI Studio (aistudio.google.com) دریافت کنید."
                        } else {
                            "از هر سرویس سازگار با OpenAI مثل Groq یا OpenRouter با مدل‌های رایگان پشتیبانی می‌کند."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "رفتار ایجنت",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Column {
                        Text(
                            text = "حداکثر مراحل در هر دستور: ${maxSteps.roundToInt()} مرحله",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = maxSteps,
                            onValueChange = { maxSteps = it },
                            valueRange = 5f..30f,
                            steps = 24
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ارسال اسکرین‌شات به مدل (Vision)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    "برای صفحات گرافیکی مفید است؛ خاموش بودن آن سریع‌تر و کم‌مصرف‌تر است."
                                } else {
                                    "نیازمند اندروید ۱۱ به بالا"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = sendScreenshot && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                            onCheckedChange = { sendScreenshot = it }
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "بیدارباش صوتی (Picovoice Porcupine)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    val wakeFieldColors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        TextField(
                            value = picovoiceKey,
                            onValueChange = { picovoiceKey = it },
                            label = { Text("Picovoice AccessKey") },
                            singleLine = true,
                            visualTransformation = if (showPicovoiceKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                TextButton(onClick = { showPicovoiceKey = !showPicovoiceKey }) {
                                    Text(if (showPicovoiceKey) "مخفی" else "نمایش")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = wakeFieldColors
                        )
                    }

                    Text(
                        text = "کلید رایگان و فایل سفارشی «Hey Mary» (.ppn برای Android) را از console.picovoice.ai بگیرید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "کلمه بیدارباش آماده:",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ApiConfig.builtInWakeWords) { (enumName, label) ->
                            FilterChip(
                                selected = wakeWordCustomPath.isBlank() && wakeWordBuiltIn == enumName,
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                onClick = {
                                    wakeWordBuiltIn = enumName
                                    wakeWordCustomPath = ""
                                    wakeWordCustomName = ""
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = { ppnPickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (wakeWordCustomName.isNotBlank()) {
                                    "فایل: $wakeWordCustomName"
                                } else {
                                    "انتخاب فایل سفارشی (.ppn) مثل Hey Mary"
                                }
                            )
                        }
                        if (wakeWordCustomPath.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    wakeWordCustomPath = ""
                                    wakeWordCustomName = ""
                                }
                            ) {
                                Text("حذف")
                            }
                        }
                    }

                    Column {
                        Text(
                            text = "حساسیت تشخیص کلمه بیدارباش: ${(wakeWordSensitivity * 100).roundToInt()}٪",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = wakeWordSensitivity,
                            onValueChange = { wakeWordSensitivity = it },
                            valueRange = 0.3f..0.95f
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val draft = currentDraft()
                        onSave(draft)
                        feedback = "تنظیمات ذخیره شد."
                        feedbackIsError = false
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("ذخیره تنظیمات")
                }

                FilledTonalButton(
                    onClick = {
                        val draft = currentDraft()
                        onSave(draft)
                        testing = true
                        feedback = "در حال تست اتصال..."
                        feedbackIsError = false
                        scope.launch {
                            val result = llmClient.testConnection(draft)
                            testing = false
                            result.onSuccess { msg ->
                                feedback = msg
                                feedbackIsError = false
                            }.onFailure { err ->
                                feedback = err.message ?: "خطا در برقراری اتصال"
                                feedbackIsError = true
                            }
                        }
                    },
                    enabled = !testing && apiKey.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (testing) "در حال تست..." else "تست اتصال")
                }
            }
        }

        if (!feedback.isNullOrBlank()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (feedbackIsError) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    )
                ) {
                    Text(
                        text = feedback.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}

private fun importPpnFile(context: Context, uri: Uri): Pair<String, String>? {
    return runCatching {
        val displayName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        } ?: "custom_wake_word.ppn"

        val target = File(context.filesDir, "wake_word_custom.ppn")
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return null

        target.absolutePath to displayName
    }.getOrNull()
}
