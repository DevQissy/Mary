package com.devqissy.mary.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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

    var wakeWordPhrase by remember(config) { mutableStateOf(config.wakeWordPhrase) }

    var testing by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val llmClient = remember { LlmClient() }

    val borderlessFieldColors = TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent
    )

    fun currentDraft() = config.copy(
        provider = provider,
        apiKey = apiKey.trim(),
        model = model.trim(),
        baseUrl = baseUrl.trim(),
        sendScreenshot = sendScreenshot,
        maxSteps = maxSteps.roundToInt(),
        wakeWordPhrase = wakeWordPhrase.trim().ifBlank { "هی مری" }
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SettingsSection(
                title = "پیکربندی مدل هوش مصنوعی",
                subtitle = "انتخاب سریع مدل‌های رایگان یا وارد کردن مشخصات دلخواه API"
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ApiConfig.presets) { preset ->
                        val selected = provider == preset.provider && model.trim() == preset.model
                        FilterChip(
                            selected = selected,
                            border = null,
                            shape = RoundedCornerShape(99.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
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

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApiProvider.entries.forEach { item ->
                        FilterChip(
                            selected = provider == item,
                            border = null,
                            shape = RoundedCornerShape(99.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            onClick = { provider = item },
                            label = {
                                Text(
                                    if (item == ApiProvider.GEMINI) "Google Gemini" else "OpenAI-Compatible"
                                )
                            }
                        )
                    }
                }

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
                                Text(if (showKey) "پنهان" else "نمایش")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = borderlessFieldColors
                    )

                    TextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model Name") },
                        singleLine = true,
                        placeholder = { Text("gemini-2.5-flash") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = borderlessFieldColors
                    )

                    if (provider == ApiProvider.OPENAI_COMPATIBLE) {
                        TextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Base URL") },
                            singleLine = true,
                            placeholder = { Text("https://api.groq.com/openai/v1") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = borderlessFieldColors
                        )
                    }
                }

                Text(
                    text = if (provider == ApiProvider.GEMINI) {
                        "کلید رایگان Google Gemini از طریق Google AI Studio (aistudio.google.com) قابل دریافت است."
                    } else {
                        "سازگار با ارائه‌دهندگان OpenAI-Compatible از جمله Groq و OpenRouter."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SettingsSection(
                title = "رفتار و محدودیت‌های اجرا",
                subtitle = "تنظیم سقف مراحل خودکار و نحوه تحلیل صفحه"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حداکثر گام در هر فرمان",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${maxSteps.roundToInt()} گام",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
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
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "تحلیل تصویری صفحه (Vision)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                "ارسال اسکرین‌شات همراه با ساختار صفحه؛ غیرفعال بودن آن سریع‌تر و کم‌مصرف‌تر است."
                            } else {
                                "این قابلیت نیازمند اندروید ۱۱ یا بالاتر است."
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

        item {
            SettingsSection(
                title = "بیدارباش صوتی آفلاین (Vosk)",
                subtitle = "پردازش کاملاً درون‌دستگاهی و بدون نیاز به اینترنت یا کلید"
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ApiConfig.wakeWordSuggestions) { phrase ->
                        FilterChip(
                            selected = wakeWordPhrase.trim() == phrase,
                            border = null,
                            shape = RoundedCornerShape(99.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            onClick = { wakeWordPhrase = phrase },
                            label = { Text(phrase) }
                        )
                    }
                }

                TextField(
                    value = wakeWordPhrase,
                    onValueChange = { wakeWordPhrase = it },
                    label = { Text("عبارت بیدارباش فارسی") },
                    singleLine = true,
                    placeholder = { Text("هی مری") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = borderlessFieldColors
                )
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
                        feedback = "تنظیمات با موفقیت ذخیره شد."
                        feedbackIsError = false
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("ذخیره تنظیمات")
                }

                FilledTonalButton(
                    onClick = {
                        val draft = currentDraft()
                        onSave(draft)
                        testing = true
                        feedback = "در حال بررسی ارتباط با سرور..."
                        feedbackIsError = false
                        scope.launch {
                            val result = llmClient.testConnection(draft)
                            testing = false
                            result.onSuccess { msg ->
                                feedback = msg
                                feedbackIsError = false
                            }.onFailure { err ->
                                feedback = err.message ?: "برقراری ارتباط با سرویس ناموفق بود."
                                feedbackIsError = true
                            }
                        }
                    },
                    enabled = !testing && apiKey.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(if (testing) "در حال بررسی..." else "بررسی اتصال")
                }
            }
        }

        if (!feedback.isNullOrBlank()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = if (feedbackIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = feedback.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (feedbackIsError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}
