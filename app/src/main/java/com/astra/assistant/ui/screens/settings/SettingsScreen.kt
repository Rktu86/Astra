package com.astra.assistant.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.astra.assistant.data.preferences.SettingsRepository
import com.astra.assistant.domain.model.AssistantConfig
import com.astra.assistant.domain.model.AssistantLanguage
import com.astra.assistant.domain.model.Personality
import com.astra.assistant.ui.theme.AstraCyan
import com.astra.assistant.ui.theme.AstraEmerald
import com.astra.assistant.ui.theme.ObsidianBg
import com.astra.assistant.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    onBack: () -> Unit
) {
    val config by settingsRepository.configFlow.collectAsState(initial = AssistantConfig())
    val scope = rememberCoroutineScope()

    var apiKeyDraft by remember(config.apiKey) { mutableStateOf(config.apiKey) }
    var modelDraft by remember(config.modelName) { mutableStateOf(config.modelName) }
    var showKey by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBg),
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Gemini API Key (Android Keystore encrypted)", style = MaterialTheme.typography.titleSmall, color = AstraCyan)
            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = {
                    apiKeyDraft = it
                    savedBanner = false
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("API Key") },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle key visibility"
                        )
                    }
                }
            )

            Text("Model Name (editable)", style = MaterialTheme.typography.titleSmall, color = AstraCyan)
            OutlinedTextField(
                value = modelDraft,
                onValueChange = {
                    modelDraft = it
                    savedBanner = false
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Default: ${AssistantConfig.DEFAULT_MODEL}") }
            )

            Text("Voice Preset", style = MaterialTheme.typography.titleSmall, color = AstraCyan)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistantConfig.PRESET_VOICES.forEach { voice ->
                    FilterChip(
                        selected = config.voiceName == voice,
                        onClick = { scope.launch { settingsRepository.saveVoiceName(voice) } },
                        label = { Text(voice) }
                    )
                }
            }

            Text("Language", style = MaterialTheme.typography.titleSmall, color = AstraCyan)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistantLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = config.language == lang,
                        onClick = { scope.launch { settingsRepository.saveLanguage(lang) } },
                        label = { Text(lang.label) }
                    )
                }
            }

            Text("Personality", style = MaterialTheme.typography.titleSmall, color = AstraCyan)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Personality.entries.forEach { persona ->
                    FilterChip(
                        selected = config.personality == persona,
                        onClick = { scope.launch { settingsRepository.savePersonality(persona) } },
                        label = { Text(persona.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    scope.launch {
                        settingsRepository.saveApiKey(apiKeyDraft)
                        settingsRepository.saveModelName(modelDraft)
                        savedBanner = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = AstraCyan)
            ) {
                Text("Save Settings", fontWeight = FontWeight.Bold)
            }
            if (savedBanner) {
                Text("Saved securely with Android Keystore.", color = AstraEmerald, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = "Phase 2+ will add offline Vosk wake word sensitivity, Room memory & history controls, and app allowlists here.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
