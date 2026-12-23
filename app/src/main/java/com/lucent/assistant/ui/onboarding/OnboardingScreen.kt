package com.lucent.assistant.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.LucentGradient
import com.lucent.assistant.ui.components.PrivacyPill
import com.lucent.assistant.ui.theme.PrivacyGreen
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val eyebrow: String,
    val title: String,
    val body: String
)

@Composable
fun OnboardingScreen(
    initialCloudEnabled: Boolean,
    initialHistoryEnabled: Boolean,
    onFinish: (cloudEnabled: Boolean, historyEnabled: Boolean) -> Unit
) {
    val pages = remember {
        listOf(
            OnboardingPage(
                eyebrow = "LUCENT",
                title = "A private place\nto think.",
                body = "Lucent is a Gemini-class assistant built around a stricter default: your screen, notes, images and voice stay on your device unless you deliberately choose otherwise."
            ),
            OnboardingPage(
                eyebrow = "TWO PATHS",
                title = "On-device by default.\nCloud on purpose.",
                body = "Screen text, attachments and sensitive summaries have a local-only path by default. General cloud answers are opt-in and sent only after an explicit first-cloud disclosure names the destination, what is sent and retention; a screenshot, camera frame or image is sent only after a separate one-time approval. Every reply says where it came from."
            ),
            OnboardingPage(
                eyebrow = "GRANULAR CONSENT",
                title = "No permission\nblank cheque.",
                body = "Permissions are requested only when a feature needs them. Choose Allow once, Allow for this chat, or Allow always. A second in-app layer enforces the scope, and revoking in Android Settings also fails closed."
            ),
            OnboardingPage(
                eyebrow = "YOUR CONTROLS",
                title = "Keep history.\nNever train the model.",
                body = "History and training are separate. History is encrypted on-device for continuity. Lucent has no training pipeline, no analytics SDKs, and no ad ID. Auto-delete and one-tap deletion live in Privacy Hub."
            )
        )
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    var cloudEnabled by remember { mutableStateOf(initialCloudEnabled) }
    var historyEnabled by remember { mutableStateOf(initialHistoryEnabled) }
    var finishing by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandMark(36.dp)
            Spacer(Modifier.width(10.dp))
            Text("Lucent", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            Text(
                "${pagerState.currentPage + 1} / ${pages.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { pageIndex ->
            val page = pages[pageIndex]
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 28.dp)
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(LucentGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (pageIndex) {
                            0 -> Icons.Outlined.Shield
                            1 -> Icons.Outlined.PhoneAndroid
                            2 -> Icons.Outlined.Lock
                            else -> Icons.Outlined.VisibilityOff
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    page.eyebrow,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(page.title, style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(12.dp))
                Text(
                    page.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (pageIndex == 1) {
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PathCard(
                            icon = Icons.Outlined.PhoneAndroid,
                            title = "On-device",
                            body = "Screen, images, notes, sensitive tasks",
                            tint = PrivacyGreen,
                            modifier = Modifier.weight(1f)
                        )
                        PathCard(
                            icon = Icons.Outlined.Cloud,
                            title = "Cloud",
                            body = "Opt-in general answers via your relay or a direct API provider",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (pageIndex == 2) {
                    Spacer(Modifier.height(20.dp))
                    ScopeHint("Once", "Ends after a single capture or dictation.")
                    ScopeHint("This chat", "Ends when you start a new chat or end the session.")
                    ScopeHint("Always", "Kept until revoked in Privacy Hub or Android Settings.")
                }

                if (pageIndex == 3) {
                    Spacer(Modifier.height(18.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            SettingToggle(
                                title = "Save chat history",
                                detail = "Encrypted on this device. Off stops new saves.",
                                checked = historyEnabled,
                                onCheckedChange = { historyEnabled = it }
                            )
                            Spacer(Modifier.height(12.dp))
                            SettingToggle(
                                title = "Cloud assistance",
                                detail = "Off by default. Your first cloud request shows a disclosure before anything leaves the device.",
                                checked = cloudEnabled,
                                onCheckedChange = { cloudEnabled = it }
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Model training", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "Locked off. No training pipeline exists.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                PrivacyPill("Never")
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "You can change everything later in Privacy Hub. No permission prompt is shown until a feature is used.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(30.dp))
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                pages.indices.forEach { index ->
                    Box(
                        Modifier
                            .size(if (index == pagerState.currentPage) 22.dp else 7.dp, 7.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == pagerState.currentPage) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }
            if (pagerState.currentPage > 0) {
                TextButton(onClick = {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                }) { Text("Back") }
            }
            Button(
                onClick = {
                    if (pagerState.currentPage < pages.lastIndex) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else if (!finishing) {
                        finishing = true
                        onFinish(cloudEnabled, historyEnabled)
                    }
                },
                enabled = !finishing
            ) {
                Text(if (pagerState.currentPage == pages.lastIndex) "Enter Lucent" else "Continue")
            }
        }
    }
}

@Composable
private fun PathCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(body, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ScopeHint(title: String, detail: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(76.dp)
        )
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingToggle(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
