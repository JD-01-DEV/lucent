package com.lucent.assistant.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.inference.ApiUrlPolicy
import com.lucent.assistant.core.inference.CloudProtocol
import com.lucent.assistant.core.inference.CloudProviders
import com.lucent.assistant.core.inference.OllamaAdmin
import com.lucent.assistant.core.inference.RelayAuthTokenPolicy
import com.lucent.assistant.core.inference.settingsAfterProviderSwitch
import com.lucent.assistant.core.inference.spec
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.model.Secret
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import com.lucent.assistant.ui.components.ClickableInfoRow
import com.lucent.assistant.ui.components.SectionCard
import com.lucent.assistant.ui.theme.PrivacyGreen
import kotlinx.coroutines.launch

/**
 * Provider selection plus the encrypted on-device key editor. Direct mode is
 * intentionally explicit: switching providers clears the previous key so a key
 * can never be silently sent to a different company.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudProviderCard(
    container: AppContainer,
    settings: PrivacySettings,
    onNotice: (String) -> Unit,
    onOpenPrivacy: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val spec = settings.cloudProvider.spec
    val direct = settings.cloudProvider != CloudProvider.RELAY

    var menuOpen by remember { mutableStateOf(false) }
    var relayInput by remember(settings.relayBaseUrl) { mutableStateOf(settings.relayBaseUrl) }
    var relayError by remember { mutableStateOf<String?>(null) }
    var relayTokenInput by remember { mutableStateOf("") }
    var showRelayToken by remember { mutableStateOf(false) }
    var relayTokenError by remember { mutableStateOf<String?>(null) }
    var apiKeyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var modelInput by remember(settings.cloudProvider, settings.apiModel) {
        mutableStateOf(settings.apiModel.ifBlank { settings.cloudProvider.spec.defaultModel })
    }
    var modelMenuOpen by remember { mutableStateOf(false) }
    var modelError by remember { mutableStateOf<String?>(null) }
    var installedModels by remember(settings.cloudProvider, settings.apiBaseUrl) {
        mutableStateOf<List<String>>(emptyList())
    }
    var installedMenuOpen by remember { mutableStateOf(false) }
    var modelsBusy by remember { mutableStateOf(false) }
    var modelsError by remember { mutableStateOf<String?>(null) }
    val modelChoices = remember(settings.cloudProvider, settings.apiModel) {
        CloudProviders.modelChoicesFor(settings.cloudProvider, settings.apiModel)
    }
    var baseUrlInput by remember(settings.cloudProvider, settings.apiBaseUrl) {
        mutableStateOf(
            settings.apiBaseUrl.ifBlank {
                if (settings.cloudProvider == CloudProvider.CUSTOM_ANTHROPIC) {
                    "https://api.anthropic.com/v1"
                } else if (settings.cloudProvider == CloudProvider.CUSTOM_OPENAI) {
                    "https://api.openai.com/v1"
                } else {
                    ""
                }
            }
        )
    }
    var fieldError by remember { mutableStateOf<String?>(null) }
    val normalizedBaseInput = remember(baseUrlInput, settings.allowInsecureHttp) {
        if (baseUrlInput.isBlank()) {
            null
        } else {
            ApiUrlPolicy.normalizeBase(baseUrlInput, settings.allowInsecureHttp).getOrNull()
        }
    }
    val canListInstalledModels = spec.custom &&
        spec.protocol == CloudProtocol.OPENAI &&
        normalizedBaseInput != null &&
        OllamaAdmin.isLocalOrigin(normalizedBaseInput)

    fun selectProvider(provider: CloudProvider) {
        menuOpen = false
        if (provider == settings.cloudProvider) return
        scope.launch {
            container.settingsRepository.update { current ->
                settingsAfterProviderSwitch(current, provider)
            }
            apiKeyInput = ""
            relayTokenInput = ""
            showRelayToken = false
            relayTokenError = null
            fieldError = null
            modelMenuOpen = false
            modelError = null
            onNotice(
                if (provider == CloudProvider.RELAY) {
                    "Relay mode selected. The relay keeps the model key server-side. Enter the relay access token to connect."
                } else {
                    "${provider.spec.label} selected. The previous key and relay token, if any, were cleared; add a key below."
                }
            )
        }
    }

    SectionCard(
        title = "Cloud AI",
        subtitle = "Choose a self-hosted relay or a direct provider. Direct keys are encrypted on this device."
    ) {
        Text(
            "Provider",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Box {
            OutlinedButton(
                onClick = { menuOpen = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.weight(1f)) {
                    Text(spec.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    if (spec.defaultModel.isNotBlank()) {
                        Text(
                            spec.defaultModel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(Icons.Outlined.ArrowDropDown, contentDescription = "Choose provider", modifier = Modifier.size(20.dp))
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false }
            ) {
                CloudProviders.all().forEach { item ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(item.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    when {
                                        item.provider == CloudProvider.RELAY -> "Server-side key · no key on this device"
                                        item.defaultModel.isNotBlank() -> "Default: ${item.defaultModel}"
                                        else -> "Custom endpoint · bring your own model ID"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        onClick = { selectProvider(item.provider) }
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (!direct || spec.requiresBaseUrl) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Allow insecure HTTP",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Only for a local model (for example Ollama) or a trusted self-hosted endpoint. Prompts and API keys would be sent unencrypted.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = settings.allowInsecureHttp,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            container.settingsRepository.update { current ->
                                current.copy(
                                    allowInsecureHttp = enabled,
                                    // Fail closed: an HTTP endpoint cannot outlive the opt-in.
                                    relayBaseUrl = if (!enabled && current.relayBaseUrl.startsWith("http://")) {
                                        ""
                                    } else {
                                        current.relayBaseUrl
                                    },
                                    relayAuthToken = if (!enabled && current.relayBaseUrl.startsWith("http://")) {
                                        Secret()
                                    } else {
                                        current.relayAuthToken
                                    },
                                    apiBaseUrl = if (!enabled && current.apiBaseUrl.startsWith("http://")) {
                                        ""
                                    } else {
                                        current.apiBaseUrl
                                    }
                                )
                            }
                            if (!enabled) {
                                if (relayInput.startsWith("http://")) {
                                    relayInput = ""
                                    relayTokenInput = ""
                                    showRelayToken = false
                                    relayTokenError = null
                                }
                                if (baseUrlInput.startsWith("http://")) baseUrlInput = ""
                                relayError = null
                                fieldError = null
                            }
                            onNotice(
                                if (enabled) {
                                    "Insecure HTTP allowed. Only use it with endpoints you trust; traffic is unencrypted."
                                } else {
                                    "Insecure HTTP disabled. Any saved HTTP endpoint and its relay token were cleared."
                                }
                            )
                        }
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        if (!direct) {
            OutlinedTextField(
                value = relayInput,
                onValueChange = {
                    relayInput = it
                    relayError = null
                },
                label = {
                    Text(if (settings.allowInsecureHttp) "Relay origin" else "HTTPS relay origin")
                },
                placeholder = {
                    Text(if (settings.allowInsecureHttp) "http://192.168.1.20:8787" else "https://relay.example.com")
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = relayError != null,
                supportingText = {
                    Text(
                        relayError ?: if (settings.allowInsecureHttp) {
                            "HTTP allowed because you enabled insecure HTTP. HTTPS is still recommended."
                        } else {
                            "TLS required. Loopback HTTP is allowed in debug builds; enable insecure HTTP for a local relay."
                        },
                        color = if (relayError != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = relayTokenInput,
                onValueChange = {
                    relayTokenInput = it
                    relayTokenError = null
                },
                label = { Text("Relay access token") },
                placeholder = {
                    Text(
                        if (!settings.relayAuthToken.isBlank()) {
                            "Saved token • enter a new token to replace"
                        } else {
                            "Paste relay token"
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = relayTokenError != null,
                visualTransformation = if (showRelayToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showRelayToken = !showRelayToken }) {
                        Icon(
                            if (showRelayToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showRelayToken) "Hide relay token" else "Show relay token"
                        )
                    }
                },
                supportingText = {
                    Text(
                        relayTokenError ?: if (settings.relayAuthToken.isBlank()) {
                            "32–512 characters. Stored AES-256-GCM encrypted on this device; sent only as an Authorization header to your relay, never in a URL or log."
                        } else {
                            "A relay token is saved. Enter a new value only to replace it."
                        },
                        color = if (relayTokenError != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (relayInput.isBlank()) {
                            relayError = "Enter the relay origin."
                            return@Button
                        }
                        val normalizedResult = RelayUrlPolicy.normalizeBase(
                            relayInput,
                            allowInsecureHttp = settings.allowInsecureHttp
                        )
                        val normalized = normalizedResult.getOrNull()
                        if (normalized == null) {
                            relayError = normalizedResult.exceptionOrNull()?.message ?: "Invalid relay URL."
                            return@Button
                        }
                        val tokenResult = if (relayTokenInput.isNotBlank()) {
                            RelayAuthTokenPolicy.validate(relayTokenInput)
                        } else if (!settings.relayAuthToken.isBlank()) {
                            RelayAuthTokenPolicy.validate(settings.relayAuthToken.value)
                        } else {
                            Result.failure(IllegalArgumentException("Enter the relay access token."))
                        }
                        val token = tokenResult.getOrNull()
                        if (token == null) {
                            relayTokenError = tokenResult.exceptionOrNull()?.message
                                ?: "Enter the relay access token."
                            return@Button
                        }
                        scope.launch {
                            container.settingsRepository.update {
                                it.copy(
                                    relayBaseUrl = normalized,
                                    relayAuthToken = Secret(token)
                                )
                            }
                            relayInput = normalized
                            relayTokenInput = ""
                            showRelayToken = false
                            relayError = null
                            relayTokenError = null
                            onNotice(
                                "Relay saved locally. The access token is encrypted on this device and sent only to the relay as an Authorization header."
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save relay")
                }
                OutlinedButton(
                    onClick = {
                        relayInput = ""
                        relayTokenInput = ""
                        showRelayToken = false
                        relayError = null
                        relayTokenError = null
                        scope.launch {
                            container.settingsRepository.update {
                                it.copy(relayBaseUrl = "", relayAuthToken = Secret())
                            }
                            onNotice("Relay removed. The saved access token was cleared.")
                        }
                    }
                ) {
                    Text("Clear")
                }
            }
            Spacer(Modifier.height(6.dp))
            ClickableInfoRow(
                title = "API keys stay server-side",
                detail = "Run /relay with a server environment secret. The app stores only this origin and an encrypted access token; the relay model key never reaches the device.",
                icon = Icons.Outlined.Cloud,
                onClick = null
            )
        } else {
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = {
                    apiKeyInput = it
                    fieldError = null
                },
                label = { Text(if (spec.custom) "API key (optional)" else "API key") },
                placeholder = {
                    Text(
                        when {
                            !settings.apiKey.isBlank() -> "Saved key • enter a new key to replace"
                            spec.custom -> "Leave blank for a local server"
                            else -> "Paste key"
                        }
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = fieldError != null,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (showKey) "Hide API key" else "Show API key"
                        )
                    }
                },
                supportingText = {
                    Text(
                        fieldError ?: if (settings.apiKey.isBlank()) {
                            if (spec.custom) {
                                "Optional for a local server such as Ollama. If set, it is encrypted with AES-256-GCM and never sent in a URL or log."
                            } else {
                                "Stored AES-256-GCM encrypted. Never sent in a URL or log."
                            }
                        } else {
                            "A key is saved for ${spec.label}. Enter a new value only to replace it."
                        },
                        color = if (fieldError != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            )
            Spacer(Modifier.height(10.dp))
            // Custom endpoints have no known model list, so keep the field
            // editable even after the first save; a saved value must never
            // turn into a read-only dropdown with only itself as an option.
            if (!spec.custom && modelChoices.isNotEmpty()) {
                val selectedModel = modelChoices.firstOrNull { it.id == modelInput }
                    ?: modelChoices.firstOrNull { it.id == spec.defaultModel }
                    ?: modelChoices.first()
                ExposedDropdownMenuBox(
                    expanded = modelMenuOpen,
                    onExpandedChange = { modelMenuOpen = !modelMenuOpen }
                ) {
                    OutlinedTextField(
                        value = selectedModel.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Model") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelMenuOpen)
                        },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth(),
                        isError = modelError != null,
                        supportingText = {
                            val detail = selectedModel.note?.let {
                                "${selectedModel.id} · $it"
                            } ?: selectedModel.id
                            Text(
                                modelError ?: detail,
                                color = if (modelError != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    )
                    ExposedDropdownMenu(
                        expanded = modelMenuOpen,
                        onDismissRequest = { modelMenuOpen = false }
                    ) {
                        modelChoices.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(option.label, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            option.id,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        option.note?.let {
                                            Text(
                                                it,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    modelInput = option.id
                                    modelError = null
                                    modelMenuOpen = false
                                }
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = {
                        modelInput = it
                        modelError = null
                    },
                    label = { Text("Model ID") },
                    placeholder = { Text("e.g. your-model-id") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = modelError != null,
                    supportingText = {
                        Text(
                            modelError ?: "Custom endpoints require the provider's exact model ID.",
                            color = if (modelError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                )
            }
            if (spec.requiresBaseUrl) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = baseUrlInput,
                    onValueChange = {
                        baseUrlInput = it
                        fieldError = null
                    },
                    label = { Text("API base URL") },
                    placeholder = { Text("https://api.example.com/v1") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = fieldError != null,
                    supportingText = {
                        Text(
                            if (settings.allowInsecureHttp) {
                                "HTTP is allowed (unencrypted). A bare origin is treated as /v1; the app appends /chat/completions or /messages."
                            } else {
                                "HTTPS required. A bare origin is treated as /v1; the app appends /chat/completions or /messages."
                            }
                        )
                    }
                )
            }
            if (canListInstalledModels) {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val base = normalizedBaseInput ?: return@OutlinedButton
                            scope.launch {
                                modelsBusy = true
                                modelsError = null
                                OllamaAdmin.listModels(base).fold(
                                    onSuccess = { models ->
                                        installedModels = models
                                        installedMenuOpen = models.isNotEmpty()
                                        onNotice(
                                            if (models.isEmpty()) {
                                                "The Ollama server reported no installed models."
                                            } else {
                                                "Found ${models.size} installed model(s) on the local server."
                                            }
                                        )
                                    },
                                    onFailure = { error ->
                                        installedModels = emptyList()
                                        modelsError = error.message ?: "Could not list installed models."
                                    }
                                )
                                modelsBusy = false
                            }
                        },
                        enabled = !modelsBusy
                    ) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (modelsBusy) "Loading models…" else "Load installed models")
                    }
                    if (installedModels.isNotEmpty()) {
                        Box {
                            OutlinedButton(
                                onClick = { installedMenuOpen = true },
                                enabled = !modelsBusy
                            ) {
                                Text("Pick model (${installedModels.size})")
                                Icon(
                                    Icons.Outlined.ArrowDropDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = installedMenuOpen,
                                onDismissRequest = { installedMenuOpen = false }
                            ) {
                                installedModels.forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(name, style = MaterialTheme.typography.bodyMedium) },
                                        onClick = {
                                            modelInput = name
                                            modelError = null
                                            installedMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                modelsError?.let { message ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "Reads installed model names from the local Ollama server (/api/tags). No prompt or key is sent.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (spec.custom && spec.protocol == CloudProtocol.OPENAI) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Disable model thinking",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Sends reasoning_effort=none so local reasoning models (qwen3 and similar) answer instead of spending the whole reply on hidden thought.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = settings.disableModelThinking,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.update {
                                    it.copy(disableModelThinking = enabled)
                                }
                                onNotice(
                                    if (enabled) {
                                        "Model thinking disabled. The next request asks for a direct answer."
                                    } else {
                                        "Model thinking allowed. Reasoning-capable models may think before answering."
                                    }
                                )
                            }
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Web search for this model",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Lets the model ask for a web search when it needs current facts. Queries go directly from this device to Wikipedia and Google News; prompts are still sent only to your local endpoint. Results are treated as untrusted data.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = settings.localWebSearch,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.update {
                                    it.copy(localWebSearch = enabled)
                                }
                                onNotice(
                                    if (enabled) {
                                        "Web search enabled for this local model. Searches use keyless public endpoints and never include your prompt."
                                    } else {
                                        "Web search disabled. The model will answer only from its own knowledge."
                                    }
                                )
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val key = apiKeyInput.trim()
                        if (key.isBlank() && settings.apiKey.isBlank() && !spec.custom) {
                            fieldError = "Enter an API key."
                            return@Button
                        }
                        val model = modelInput.trim().ifBlank { spec.defaultModel }
                        if (model.isBlank()) {
                            modelError = "Choose or enter a model ID."
                            return@Button
                        }
                        val normalizedBase = if (spec.requiresBaseUrl) {
                            val result = ApiUrlPolicy.normalizeBase(
                                baseUrlInput,
                                allowInsecureHttp = settings.allowInsecureHttp
                            )
                            val error = result.exceptionOrNull()
                            if (error != null) {
                                fieldError = error.message ?: "Invalid API base URL."
                                return@Button
                            }
                            result.getOrThrow()
                        } else {
                            ""
                        }
                        scope.launch {
                            val previousModel = settings.apiModel
                            val released = if (
                                spec.custom &&
                                spec.protocol == CloudProtocol.OPENAI &&
                                previousModel.isNotBlank() &&
                                model != previousModel &&
                                settings.apiBaseUrl.isNotBlank() &&
                                ApiUrlPolicy.normalizeBase(
                                    settings.apiBaseUrl,
                                    allowInsecureHttp = settings.allowInsecureHttp
                                ).isSuccess
                            ) {
                                // Best effort: Ollama keeps the old model in memory
                                // until asked to release it. Other local servers
                                // simply ignore this call.
                                OllamaAdmin.unloadModel(settings.apiBaseUrl, previousModel)
                            } else {
                                false
                            }
                            container.settingsRepository.update {
                                it.copy(
                                    apiKey = if (key.isNotBlank()) Secret(key) else it.apiKey,
                                    apiModel = model,
                                    apiBaseUrl = normalizedBase
                                )
                            }
                            apiKeyInput = ""
                            fieldError = null
                            modelError = null
                            val saved = if (key.isNotBlank() || !settings.apiKey.isBlank()) {
                                "Saved. The key is encrypted on this device and is sent only to ${spec.label}."
                            } else {
                                "Saved. No API key is used; requests go only to ${spec.label}."
                            }
                            onNotice(
                                if (released) {
                                    "$saved The previous model was released from memory."
                                } else {
                                    saved
                                }
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save API settings")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            container.settingsRepository.update { it.copy(apiKey = Secret()) }
                            apiKeyInput = ""
                            fieldError = null
                            onNotice(
                                if (spec.custom) {
                                    "API key removed. Requests continue without an authorization header."
                                } else {
                                    "API key removed. Direct cloud requests are disabled until you save a key."
                                }
                            )
                        }
                    }
                ) {
                    Text("Clear key")
                }
            }
            Spacer(Modifier.height(6.dp))
            when (settings.cloudProvider) {
                CloudProvider.OPENROUTER -> Text(
                    "OpenRouter tip: free models use a :free suffix. The default openrouter/free router selects free models.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                CloudProvider.GOOGLE_GEMINI -> Text(
                    "Create a Gemini API key in Google AI Studio. Free-tier limits depend on your account and model.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                else -> Unit
            }
            Spacer(Modifier.height(4.dp))
            ClickableInfoRow(
                title = "Direct key on this device",
                detail = "Encrypted at rest with Android Keystore. Requests go directly to ${spec.label}; the relay is bypassed.",
                icon = Icons.Outlined.Key,
                tint = PrivacyGreen,
                onClick = null
            )
        }

        ClickableInfoRow(
            title = "Cloud is a separate control",
            detail = if (settings.cloudAssistantEnabled) {
                "Enabled in Privacy Hub. Sensitive requests still ask each time."
            } else {
                "Disabled by default. Turn it on only in Privacy Hub."
            },
            icon = Icons.Outlined.Lock,
            tint = PrivacyGreen,
            onClick = onOpenPrivacy
        )
    }
}
