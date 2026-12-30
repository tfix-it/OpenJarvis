package io.openjarvis.android.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.openjarvis.android.data.model.VoiceEngineMode
import io.openjarvis.android.ui.components.ConnectionPill
import io.openjarvis.android.ui.components.SectionHeader
import io.openjarvis.android.ui.theme.JarvisColors

private val QuickUrlPresets = listOf(
    "Emulator" to "http://10.0.2.2:8000",
    "USB / ADB" to "http://127.0.0.1:8000",
    "LAN Example" to "http://192.168.1.100:8000",
)

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val connection by viewModel.connectionStatus.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(JarvisColors.Background),
    ) {
        Surface(color = JarvisColors.Surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Server & Settings",
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp),
                    )
                    Text(
                        text = "Connection, auth key, inference & voice",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                ConnectionPill(status = connection, onClick = viewModel::saveAndTest)
            }
        }
        HorizontalDivider(color = JarvisColors.Border)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Connection section
            item { SectionHeader("OpenJarvis Server") }
            item {
                SettingsCard {
                    OutlinedTextField(
                        value = state.serverUrl,
                        onValueChange = viewModel::updateServerUrl,
                        label = { Text("Server URL") },
                        placeholder = { Text("http://10.0.2.2:8000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        colors = fieldColors(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickUrlPresets.forEach { (label, url) ->
                            FilterChip(
                                selected = state.serverUrl.trim() == url,
                                onClick = { viewModel.updateServerUrl(url) },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = chipColors(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.apiKey,
                        onValueChange = viewModel::updateApiKey,
                        label = { Text("API Key (optional for localhost)") },
                        placeholder = { Text("oj_sk_...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        visualTransformation = if (state.showApiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = viewModel::toggleApiKeyVisibility) {
                                Icon(
                                    imageVector = if (state.showApiKey) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = "Toggle key visibility",
                                    tint = JarvisColors.TextMuted,
                                )
                            }
                        },
                        colors = fieldColors(),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = viewModel::saveAndTest,
                        enabled = !state.isTesting,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisColors.Accent,
                            contentColor = JarvisColors.Background,
                        ),
                    ) {
                        if (state.isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = JarvisColors.Background,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Testing…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("Save & Test Connection", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    state.statusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(10.dp))
                        val color = if (state.statusIsError) JarvisColors.Red else JarvisColors.Green
                        Surface(
                            color = color.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.statusIsError) {
                                        Icons.Rounded.ErrorOutline
                                    } else {
                                        Icons.Rounded.CheckCircle
                                    },
                                    contentDescription = null,
                                    tint = color,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall.copy(color = JarvisColors.TextPrimary),
                                )
                            }
                        }
                    }
                }
            }

            // Inference defaults
            item { SectionHeader("Inference Defaults") }
            item {
                SettingsCard {
                    OutlinedTextField(
                        value = state.defaultModel,
                        onValueChange = viewModel::updateDefaultModel,
                        label = { Text("Default Model ID") },
                        placeholder = { Text("Auto-detect from server") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        colors = fieldColors(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.maxTokens,
                        onValueChange = viewModel::updateMaxTokens,
                        label = { Text("Max Tokens") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Temperature", style = MaterialTheme.typography.bodySmall)
                        Text(
                            String.format("%.2f", state.temperature),
                            style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.Accent),
                        )
                    }
                    Slider(
                        value = state.temperature,
                        onValueChange = viewModel::updateTemperature,
                        valueRange = 0f..1.5f,
                        colors = sliderColors(),
                    )
                    OutlinedTextField(
                        value = state.systemPrompt,
                        onValueChange = viewModel::updateSystemPrompt,
                        label = { Text("Custom System Prompt (optional)") },
                        placeholder = { Text("Leave blank to use OpenJarvis server persona") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors(),
                    )
                }
            }

            // Voice & TTS
            item { SectionHeader("Voice Input & Text-to-Speech") }
            item {
                SettingsCard {
                    Text("Speech-to-Text Engine", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VoiceEngineMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.sttMode == mode,
                                onClick = { viewModel.updateSttMode(mode) },
                                label = { Text(mode.label, fontSize = 11.sp) },
                                colors = chipColors(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Text-to-Speech Engine", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VoiceEngineMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.ttsMode == mode,
                                onClick = { viewModel.updateTtsMode(mode) },
                                label = { Text(mode.label, fontSize = 11.sp) },
                                colors = chipColors(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-speak responses", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Read new assistant messages aloud automatically",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = state.autoSpeakResponses,
                            onCheckedChange = viewModel::updateAutoSpeak,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = JarvisColors.Background,
                                checkedTrackColor = JarvisColors.Accent,
                                uncheckedThumbColor = JarvisColors.TextMuted,
                                uncheckedTrackColor = JarvisColors.SurfaceElevated,
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Speech Speed", style = MaterialTheme.typography.bodySmall)
                        Text(
                            String.format("%.2fx", state.ttsSpeed),
                            style = MaterialTheme.typography.labelSmall.copy(color = JarvisColors.Accent),
                        )
                    }
                    Slider(
                        value = state.ttsSpeed,
                        onValueChange = viewModel::updateTtsSpeed,
                        valueRange = 0.6f..1.8f,
                        colors = sliderColors(),
                    )
                }
            }

            item {
                Text(
                    text = "Tip: Run `jarvis serve` on your laptop/desktop. For USB debugging, forward the port with `adb reverse tcp:8000 tcp:8000` and select USB / ADB above.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = JarvisColors.Surface,
        border = BorderStroke(1.dp, JarvisColors.Border),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = JarvisColors.Accent,
    unfocusedBorderColor = JarvisColors.Border,
    focusedLabelColor = JarvisColors.Accent,
    unfocusedLabelColor = JarvisColors.TextMuted,
    focusedTextColor = JarvisColors.TextPrimary,
    unfocusedTextColor = JarvisColors.TextPrimary,
    focusedContainerColor = JarvisColors.Background,
    unfocusedContainerColor = JarvisColors.Background,
    cursorColor = JarvisColors.Accent,
)

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = JarvisColors.AccentDim,
    selectedLabelColor = JarvisColors.TextPrimary,
    containerColor = JarvisColors.SurfaceElevated,
    labelColor = JarvisColors.TextMuted,
)

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = JarvisColors.Accent,
    activeTrackColor = JarvisColors.Accent,
    inactiveTrackColor = JarvisColors.Border,
)
