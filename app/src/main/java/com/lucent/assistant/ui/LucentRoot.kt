package com.lucent.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lucent.assistant.AppContainer
import com.lucent.assistant.ui.assistant.AssistantScreen
import com.lucent.assistant.ui.chat.ChatScreen
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.LucentGradient
import com.lucent.assistant.ui.live.LiveScreen
import com.lucent.assistant.ui.onboarding.OnboardingScreen
import com.lucent.assistant.ui.privacy.PrivacyHubScreen
import com.lucent.assistant.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

@Composable
fun LucentRoot(
    container: AppContainer,
    assistantLaunch: Boolean = false
) {
    val loaded by container.settingsRepository.loaded.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LaunchedEffect(loaded) {
        if (loaded) {
            // Retention is a UI-driven maintenance pass; the daily worker runs
            // the same policy in the background.
            container.dataLifecycle.applyRetentionPolicy()
        }
    }

    when {
        !loaded -> SplashScreen()
        !settings.onboardingComplete -> OnboardingScreen(
            initialCloudEnabled = settings.cloudAssistantEnabled,
            initialHistoryEnabled = settings.historyEnabled,
            onFinish = { cloudEnabled, historyEnabled ->
                scope.launch {
                    container.settingsRepository.update {
                        it.copy(
                            onboardingComplete = true,
                            cloudAssistantEnabled = cloudEnabled,
                            cloudDisclosureAcknowledged = it.cloudDisclosureAcknowledged || cloudEnabled,
                            historyEnabled = historyEnabled
                        )
                    }
                }
            }
        )
        else -> MainShell(
            container = container,
            assistantLaunch = assistantLaunch
        )
    }
}

@Composable
private fun SplashScreen() {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(68.dp)
            Spacer(Modifier.height(16.dp))
            Text("Lucent", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Private by design.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MainShell(
    container: AppContainer,
    assistantLaunch: Boolean
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAssistant by rememberSaveable { mutableStateOf(assistantLaunch) }
    var handledAssistantRequest by rememberSaveable { mutableLongStateOf(0L) }
    var handledWakeRequest by rememberSaveable { mutableLongStateOf(0L) }
    var assistantWakeRequest by rememberSaveable { mutableLongStateOf(0L) }
    val assistantRequests by container.assistantInvocation.requests.collectAsStateWithLifecycle()
    val wakeRequests by container.assistantInvocation.wakeRequests.collectAsStateWithLifecycle()

    LaunchedEffect(assistantRequests, wakeRequests) {
        if (assistantRequests > handledAssistantRequest) {
            handledAssistantRequest = assistantRequests
            showAssistant = true
        }
        if (wakeRequests > handledWakeRequest) {
            handledWakeRequest = wakeRequests
            assistantWakeRequest = wakeRequests
            showAssistant = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null) },
                        label = { Text("Chat") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null) },
                        label = { Text("Live") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Outlined.Shield, contentDescription = null) },
                        label = { Text("Privacy") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (selectedTab) {
                    0 -> ChatScreen(
                        container = container,
                        onOpenPrivacy = { selectedTab = 2 },
                        onOpenAssistant = { container.assistantInvocation.request() }
                    )
                    1 -> LiveScreen(container = container, onOpenSettings = { selectedTab = 3 })
                    2 -> PrivacyHubScreen(container = container, onOpenSettings = { selectedTab = 3 })
                    else -> SettingsScreen(container = container, onOpenPrivacy = { selectedTab = 2 })
                }
            }
        }

        if (showAssistant) {
            AssistantScreen(
                container = container,
                onClose = {
                    showAssistant = false
                    assistantWakeRequest = 0L
                },
                wakeRequest = assistantWakeRequest
            )
        }
    }
}
