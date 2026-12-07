package com.example.ace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ace.data.model.ScheduleFrequency
import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.VideoFormat
import com.example.ace.ui.state.AceViewModel
import com.example.ui.theme.SignalEmerald
import java.util.TimeZone

@Composable
fun OnboardingWizardScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val isBusy by viewModel.isBusy.collectAsState()
    val integrations by viewModel.integrations.collectAsState()

    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 6

    // A: Account & Identity
    var brandName by remember { mutableStateOf(workspace.brandName) }
    var brandDescription by remember { mutableStateOf(workspace.brandDescription) }
    var targetAudience by remember { mutableStateOf(workspace.targetAudience) }
    var country by remember { mutableStateOf(workspace.country) }
    var language by remember { mutableStateOf(workspace.language) }
    var timezone by remember { mutableStateOf(workspace.timezone.ifBlank { TimeZone.getDefault().id }) }

    // B: Content Configuration
    var primaryNiche by remember { mutableStateOf(workspace.primaryNiche) }
    var secondaryNiches by remember { mutableStateOf(workspace.secondaryNiches) }
    var format by remember { mutableStateOf(workspace.formatEnum()) }
    var durationSec by remember { mutableStateOf(workspace.targetDurationSec.toString()) }

    // C & D: Provider keys quick inline configure
    var aiProvider by remember { mutableStateOf(workspace.preferredAiProvider) }
    var voiceProvider by remember { mutableStateOf(workspace.preferredVoiceProvider) }
    var ytApiKeyInput by remember { mutableStateOf("") }
    var aiApiKeyInput by remember { mutableStateOf("") }

    // E: Production Prefs
    var voiceStyle by remember { mutableStateOf(workspace.voiceStyle) }
    var visualStyle by remember { mutableStateOf(workspace.visualStyle) }
    var subtitleStyle by remember { mutableStateOf(workspace.subtitleStyle) }

    // F: Schedule & Budget
    var scheduleTime by remember { mutableStateOf(workspace.scheduleTime) }
    var frequency by remember { mutableStateOf(workspace.frequencyEnum()) }
    var dailyVideoQuota by remember { mutableStateOf(workspace.dailyVideoQuota.toString()) }
    var dailyShortsQuota by remember { mutableStateOf(workspace.dailyShortsQuota.toString()) }
    var dailyBudgetUsd by remember { mutableStateOf(workspace.dailyBudgetUsd.toString()) }
    var requireScriptApproval by remember { mutableStateOf(workspace.requireScriptApproval) }
    var requirePublishApproval by remember { mutableStateOf(workspace.requirePublishApproval) }

    val stepTitles = listOf(
        "Step A • Account & Brand Identity",
        "Step B • Content & Niche Configuration",
        "Step C • Social Accounts & YouTube Data",
        "Step D • AI & Voice Providers (BYOK)",
        "Step E • Production Style Directives",
        "Step F • Schedule, Quotas & Cost Guardrails"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionHeader(
                eyebrow = "ACE SETUP WIZARD (${step + 1}/$totalSteps)",
                title = stepTitles[step],
                subtitle = "Configure how your autonomous studio researches, renders, and respects cost limits."
            )

            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / totalSteps },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = MaterialTheme.colorScheme.primary
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (step) {
                    0 -> AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Why we ask: Agents 04 & 10 tailor tone, audience hooks, and watermark attribution to your studio identity.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = brandName,
                                onValueChange = { brandName = it },
                                label = { Text("Channel / Brand Name *") },
                                modifier = Modifier.fillMaxWidth().testTag("onboarding_brand_input")
                            )
                            OutlinedTextField(
                                value = brandDescription,
                                onValueChange = { brandDescription = it },
                                label = { Text("Brand Mission & Style") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = targetAudience,
                                onValueChange = { targetAudience = it },
                                label = { Text("Target Audience *") },
                                placeholder = { Text("e.g., Indie founders, engineers, creators") },
                                modifier = Modifier.fillMaxWidth().testTag("onboarding_audience_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = country,
                                    onValueChange = { country = it },
                                    label = { Text("Country") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = language,
                                    onValueChange = { language = it },
                                    label = { Text("Language") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = timezone,
                                onValueChange = { timezone = it },
                                label = { Text("Timezone") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    1 -> AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Why we ask: Agent 02 & 03 anchor trend discovery to your niche and configure Media3 export dimensions.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = primaryNiche,
                                onValueChange = { primaryNiche = it },
                                label = { Text("Primary Niche *") },
                                placeholder = { Text("e.g., AI Engineering & Productivity") },
                                modifier = Modifier.fillMaxWidth().testTag("onboarding_niche_input")
                            )
                            OutlinedTextField(
                                value = secondaryNiches,
                                onValueChange = { secondaryNiches = it },
                                label = { Text("Secondary Niches (comma separated)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Target Video Format", style = MaterialTheme.typography.titleMedium)
                            VideoFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = format == fmt,
                                    onClick = { format = fmt },
                                    label = { Text("${fmt.label} • ${fmt.resolutionTag}") },
                                    modifier = Modifier.testTag("format_chip_${fmt.name}")
                                )
                            }
                            OutlinedTextField(
                                value = durationSec,
                                onValueChange = { durationSec = it.filter(Char::isDigit) },
                                label = { Text("Target Duration (seconds)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    2 -> AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Customer-Owned Social APIs: Connect a YouTube Data API v3 key for live niche analytics, or skip and use Android Share Sheet publishing after rendering.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = ytApiKeyInput,
                                onValueChange = { ytApiKeyInput = it },
                                label = { Text("YouTube Data API v3 Key (Optional)") },
                                placeholder = { Text("AIza...") },
                                modifier = Modifier.fillMaxWidth().testTag("onboarding_youtube_key_input")
                            )
                            val ytItem = viewModel.providerCatalog.first { it.providerId == "youtube" }
                            val ytStatus = integrations.firstOrNull { it.providerId == "youtube" }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.saveAndTestIntegration(ytItem, ytApiKeyInput, "", 0.0) },
                                    enabled = !isBusy && ytApiKeyInput.isNotBlank(),
                                    modifier = Modifier.testTag("onboarding_test_yt_button")
                                ) {
                                    Text("Encrypt & Verify YouTube Key")
                                }
                                if (ytStatus != null) {
                                    StatusBadge(
                                        text = ytStatus.status,
                                        color = if (ytStatus.status == "CONNECTED") SignalEmerald else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Text(
                                "OAuth tokens for automated YouTube Upload, Instagram Reels, and TikTok can also be added anytime inside Section 10 (Integrations).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    3 -> AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Select your preferred LLM and Voice synthesis engines. Firebase AI Logic & On-Device Android TTS work immediately with zero external keys.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("AI Script & Intelligence Provider", style = MaterialTheme.typography.titleMedium)
                            val aiChoices = listOf(
                                "FIREBASE_AI_LOGIC" to "Firebase AI Logic (Gemini)",
                                "GEMINI_BYOK" to "Gemini API (Customer BYOK)",
                                "OPENAI" to "OpenAI GPT-4o-mini (BYOK)",
                                "ANTHROPIC" to "Anthropic Claude (BYOK)"
                            )
                            aiChoices.forEach { (id, label) ->
                                FilterChip(
                                    selected = aiProvider == id,
                                    onClick = { aiProvider = id },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("ai_provider_chip_$id")
                                )
                            }
                            if (aiProvider != "FIREBASE_AI_LOGIC") {
                                OutlinedTextField(
                                    value = aiApiKeyInput,
                                    onValueChange = { aiApiKeyInput = it },
                                    label = { Text("Customer API Key for $aiProvider") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val catalogId = aiProvider.lowercase()
                                val item = viewModel.providerCatalog.firstOrNull { it.providerId == catalogId }
                                if (item != null) {
                                    Button(
                                        onClick = { viewModel.saveAndTestIntegration(item, aiApiKeyInput, "", 5.0) },
                                        enabled = !isBusy && aiApiKeyInput.isNotBlank(),
                                        modifier = Modifier.testTag("onboarding_test_ai_button")
                                    ) {
                                        Text("Save & Test $aiProvider Key")
                                    }
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SignalEmerald)
                                    Text("App Check verified Gemini ready — zero API key required.", color = SignalEmerald)
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text("Voiceover Synthesis Provider", style = MaterialTheme.typography.titleMedium)
                            val voiceChoices = listOf(
                                "ON_DEVICE_TTS" to "On-Device Android Speech Engine ($0)",
                                "ELEVENLABS" to "ElevenLabs Neural Voice (BYOK)",
                                "OPENAI_TTS" to "OpenAI TTS (BYOK)"
                            )
                            voiceChoices.forEach { (id, label) ->
                                FilterChip(
                                    selected = voiceProvider == id,
                                    onClick = { voiceProvider = id },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    4 -> AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Why we ask: Agents 06, 08 & 09 bake these aesthetic presets into every Media3 render.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = voiceStyle,
                                onValueChange = { voiceStyle = it },
                                label = { Text("Voice Delivery Style") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = visualStyle,
                                onValueChange = { visualStyle = it },
                                label = { Text("Visual & Art Direction Style") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = subtitleStyle,
                                onValueChange = { subtitleStyle = it },
                                label = { Text("Caption & Overlay Style") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    5 -> AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Schedule, Quotas & Cost Guardrails: Set daily spend caps and human approval gates before autonomous publishing.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("Wake-Up Frequency", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ScheduleFrequency.entries.forEach { freq ->
                                    FilterChip(
                                        selected = frequency == freq,
                                        onClick = { frequency = freq },
                                        label = { Text(freq.name) },
                                        modifier = Modifier.testTag("freq_chip_${freq.name}")
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = scheduleTime,
                                    onValueChange = { scheduleTime = it },
                                    label = { Text("Daily Trigger (HH:mm)") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = dailyBudgetUsd,
                                    onValueChange = { dailyBudgetUsd = it },
                                    label = { Text("Daily Cap (USD)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = dailyShortsQuota,
                                    onValueChange = { dailyShortsQuota = it.filter(Char::isDigit) },
                                    label = { Text("Daily Shorts Quota") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = dailyVideoQuota,
                                    onValueChange = { dailyVideoQuota = it.filter(Char::isDigit) },
                                    label = { Text("Daily Long Videos") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Require Script Approval Gate", style = MaterialTheme.typography.bodyLarge)
                                Switch(
                                    checked = requireScriptApproval,
                                    onCheckedChange = { requireScriptApproval = it },
                                    modifier = Modifier.testTag("switch_script_approval")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Require Publish Approval Gate", style = MaterialTheme.typography.bodyLarge)
                                Switch(
                                    checked = requirePublishApproval,
                                    onCheckedChange = { requirePublishApproval = it },
                                    modifier = Modifier.testTag("switch_publish_approval")
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.height(50.dp).testTag("onboarding_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("Back")
                    }
                } else {
                    Spacer(Modifier.size(1.dp))
                }

                if (step < totalSteps - 1) {
                    Button(
                        onClick = { step++ },
                        modifier = Modifier.height(50.dp).testTag("onboarding_next_button")
                    ) {
                        Text("Continue")
                        Spacer(Modifier.size(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                    }
                } else {
                    Button(
                        onClick = {
                            viewModel.completeOnboarding(
                                brandName = brandName,
                                brandDescription = brandDescription,
                                targetAudience = targetAudience,
                                country = country,
                                language = language,
                                timezone = timezone,
                                primaryNiche = primaryNiche.ifBlank { "AI & Creator Economy" },
                                secondaryNiches = secondaryNiches,
                                format = format,
                                targetDurationSec = durationSec.toLongOrNull() ?: 45L,
                                voiceStyle = voiceStyle,
                                visualStyle = visualStyle,
                                subtitleStyle = subtitleStyle,
                                aiProvider = aiProvider,
                                voiceProvider = voiceProvider,
                                scheduleTime = scheduleTime,
                                frequency = frequency,
                                dailyVideoQuota = dailyVideoQuota.toLongOrNull() ?: 0L,
                                dailyShortsQuota = dailyShortsQuota.toLongOrNull() ?: 1L,
                                dailyBudgetUsd = dailyBudgetUsd.toDoubleOrNull() ?: 5.0,
                                requireScriptApproval = requireScriptApproval,
                                requirePublishApproval = requirePublishApproval
                            )
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald),
                        modifier = Modifier.height(50.dp).testTag("onboarding_activate_button")
                    ) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Activate ACE Studio", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
