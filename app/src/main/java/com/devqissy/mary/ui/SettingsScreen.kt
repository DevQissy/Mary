package com.devqissy.mary.ui

import android.os.Build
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.devqissy.mary.R
import com.devqissy.mary.llm.LlmClient
import com.devqissy.mary.model.AgentState
import com.devqissy.mary.model.AgentStepLog
import com.devqissy.mary.model.ApiConfig
import com.devqissy.mary.model.ApiProvider
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    config: ApiConfig,
    agentState: AgentState,
    onConfigChange: (ApiConfig) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showKey by remember { mutableStateOf(false) }
    var showApiGuideDialog by remember { mutableStateOf(false) }

    var testing by remember { mutableStateOf(false) }
    var testFeedback by remember { mutableStateOf<String?>(null) }
    var testFeedbackIsError by remember { mutableStateOf(false) }

    val context = LocalContext.current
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

    if (showApiGuideDialog) {
        val guideItems = listOf(
            R.string.api_guide_gemini to ("aistudio.google.com" to "https://aistudio.google.com/"),
            R.string.api_guide_groq to ("console.groq.com" to "https://console.groq.com/"),
            R.string.api_guide_openrouter to ("openrouter.ai" to "https://openrouter.ai/"),
            R.string.api_guide_deepseek to ("platform.deepseek.com" to "https://platform.deepseek.com/"),
            R.string.api_guide_grok to ("console.x.ai" to "https://console.x.ai/"),
            R.string.api_guide_claude to ("console.anthropic.com" to "https://console.anthropic.com/")
        )
        val linkColor = MaterialTheme.colorScheme.primary

        AlertDialog(
            onDismissRequest = { showApiGuideDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.api_guide_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    guideItems.forEach { (descRes, site) ->
                        val (label, url) = site
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(descRes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = buildAnnotatedString {
                                    withLink(
                                        LinkAnnotation.Url(
                                            url = url,
                                            styles = TextLinkStyles(
                                                style = SpanStyle(
                                                    color = linkColor,
                                                    textDecoration = TextDecoration.Underline,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            )
                                        )
                                    ) {
                                        append(label)
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showApiGuideDialog = false }) {
                    Text(stringResource(R.string.btn_got_it))
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SettingsSection(
                title = stringResource(R.string.settings_ai_title),
                subtitle = stringResource(R.string.settings_ai_subtitle),
                trailingAction = {
                    IconButton(
                        onClick = { showApiGuideDialog = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_help),
                            contentDescription = stringResource(R.string.cd_api_guide),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ApiConfig.presets) { preset ->
                        val selected = config.provider == preset.provider &&
                            config.model.trim() == preset.model &&
                            (preset.baseUrl.isBlank() || config.baseUrl.trim() == preset.baseUrl)
                        FilterChip(
                            selected = selected,
                            border = null,
                            shape = RoundedCornerShape(99.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            onClick = {
                                onConfigChange(
                                    config.copy(
                                        provider = preset.provider,
                                        model = preset.model,
                                        baseUrl = if (preset.baseUrl.isNotBlank()) preset.baseUrl else config.baseUrl
                                    )
                                )
                                testFeedback = null
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ApiProvider.entries) { item ->
                        FilterChip(
                            selected = config.provider == item,
                            border = null,
                            shape = RoundedCornerShape(99.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            onClick = {
                                onConfigChange(config.copy(provider = item))
                                testFeedback = null
                            },
                            label = {
                                Text(
                                    stringResource(
                                        when (item) {
                                            ApiProvider.GEMINI -> R.string.provider_gemini
                                            ApiProvider.CLAUDE -> R.string.provider_claude
                                            ApiProvider.OPENAI_COMPATIBLE -> R.string.provider_openai
                                        }
                                    )
                                )
                            }
                        )
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    TextField(
                        value = config.apiKey,
                        onValueChange = { onConfigChange(config.copy(apiKey = it)) },
                        label = { Text(stringResource(R.string.label_api_key)) },
                        singleLine = true,
                        visualTransformation = if (showKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            TextButton(onClick = { showKey = !showKey }) {
                                Text(stringResource(if (showKey) R.string.btn_hide else R.string.btn_show))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = borderlessFieldColors
                    )

                    TextField(
                        value = config.model,
                        onValueChange = { onConfigChange(config.copy(model = it)) },
                        label = { Text(stringResource(R.string.label_model_name)) },
                        singleLine = true,
                        placeholder = { Text("gemini-2.5-flash") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = borderlessFieldColors
                    )

                    if (config.provider == ApiProvider.OPENAI_COMPATIBLE) {
                        TextField(
                            value = config.baseUrl,
                            onValueChange = { onConfigChange(config.copy(baseUrl = it)) },
                            label = { Text(stringResource(R.string.label_base_url)) },
                            singleLine = true,
                            placeholder = { Text("https://api.groq.com/openai/v1") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = borderlessFieldColors
                        )
                    }
                }

                FilledTonalButton(
                    onClick = {
                        testing = true
                        testFeedback = context.getString(R.string.msg_testing_connection)
                        testFeedbackIsError = false
                        scope.launch {
                            val result = llmClient.testConnection(config)
                            testing = false
                            result.onSuccess { msg ->
                                testFeedback = msg
                                testFeedbackIsError = false
                            }.onFailure { err ->
                                testFeedback = err.message ?: context.getString(R.string.msg_connection_failed)
                                testFeedbackIsError = true
                            }
                        }
                    },
                    enabled = !testing && config.apiKey.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        stringResource(
                            if (testing) R.string.btn_testing_connection else R.string.btn_test_connection
                        )
                    )
                }

                if (!testFeedback.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = if (testFeedbackIsError) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = testFeedback.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (testFeedbackIsError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        item {
            SettingsSection(
                title = stringResource(R.string.settings_behavior_title),
                subtitle = stringResource(R.string.settings_behavior_subtitle)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.label_max_steps),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.value_steps_count, config.maxSteps),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Slider(
                        value = config.maxSteps.toFloat(),
                        onValueChange = { onConfigChange(config.copy(maxSteps = it.roundToInt())) },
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
                            text = stringResource(R.string.label_vision_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    R.string.label_vision_subtitle
                                } else {
                                    R.string.label_vision_requires_r
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.sendScreenshot && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                        onCheckedChange = { onConfigChange(config.copy(sendScreenshot = it)) }
                    )
                }
            }
        }

        item {
            SettingsSection(
                title = stringResource(R.string.settings_wake_title),
                subtitle = stringResource(R.string.settings_wake_subtitle)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ApiConfig.wakeWordSuggestions) { phrase ->
                        FilterChip(
                            selected = config.wakeWordPhrase.trim() == phrase,
                            border = null,
                            shape = RoundedCornerShape(99.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            onClick = { onConfigChange(config.copy(wakeWordPhrase = phrase)) },
                            label = { Text(phrase) }
                        )
                    }
                }

                TextField(
                    value = config.wakeWordPhrase,
                    onValueChange = { onConfigChange(config.copy(wakeWordPhrase = it)) },
                    label = { Text(stringResource(R.string.label_wake_phrase)) },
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
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (agentState.logs.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.history_steps_count, agentState.logs.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (agentState.logs.isNotEmpty() && !agentState.isRunning) {
                    TextButton(onClick = onClearLogs) {
                        Text(stringResource(R.string.btn_clear))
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
                        text = stringResource(R.string.history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(agentState.logs.reversed(), key = { "${it.step}-${it.timestamp}" }) { log ->
                SettingsStepLogCard(log = log)
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    subtitle: String,
    trailingAction: (@Composable () -> Unit)? = null,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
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
                trailingAction?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun SettingsStepLogCard(log: AgentStepLog) {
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
