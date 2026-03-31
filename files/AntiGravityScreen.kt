// ============================================================
// antigravity/AntiGravityScreen.kt  (updated — AI integrated)
// ============================================================
package com.guardian.adbnavigator.antigravity

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.guardian.adbnavigator.antigravity.ai.AntiGravityAIPanel
import com.guardian.adbnavigator.antigravity.ai.AntiGravityAIViewModel

private val BgDark  = Color(0xFF0D0D1A)
private val Cyan    = Color(0xFF00E5FF)
private val Surface = Color(0xFF1A1A2E)

/**
 * Host screen: renders either the GesturePad or the AI Panel,
 * switchable via a tab bar at the top.
 */
@Composable
fun AntiGravityScreen(
    padVm: AntiGravityViewModel = viewModel(),
    aiVm: AntiGravityAIViewModel = viewModel()
) {
    var activeTab by remember { mutableStateOf(AntiGravityTab.PAD) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        // ── Tab bar ───────────────────────────────────────────
        AntiGravityTabBar(
            activeTab = activeTab,
            onTabChange = { activeTab = it }
        )

        // ── Content ───────────────────────────────────────────
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                if (targetState == AntiGravityTab.AI) {
                    slideInHorizontally { it } + fadeIn() togetherWith
                    slideOutHorizontally { -it } + fadeOut()
                } else {
                    slideInHorizontally { -it } + fadeIn() togetherWith
                    slideOutHorizontally { it } + fadeOut()
                }
            },
            label = "tab_content"
        ) { tab ->
            when (tab) {
                AntiGravityTab.PAD -> GesturePadContent(vm = padVm)
                AntiGravityTab.AI  -> AntiGravityAIPanel(vm = aiVm)
            }
        }
    }
}

// ── Tab bar ───────────────────────────────────────────────────

enum class AntiGravityTab { PAD, AI }

@Composable
private fun AntiGravityTabBar(
    activeTab: AntiGravityTab,
    onTabChange: (AntiGravityTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "AntiGravity",
            color = Cyan,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f)
        )

        TabButton(
            label = "Pad",
            icon = Icons.Default.Gamepad,
            selected = activeTab == AntiGravityTab.PAD,
            onClick = { onTabChange(AntiGravityTab.PAD) }
        )
        TabButton(
            label = "AI",
            icon = Icons.Default.AutoAwesome,
            selected = activeTab == AntiGravityTab.AI,
            onClick = { onTabChange(AntiGravityTab.AI) }
        )
    }
}

@Composable
private fun TabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg     = if (selected) Cyan.copy(alpha = 0.15f) else Color.Transparent
    val border = if (selected) Cyan else Color(0xFF444466)
    val text   = if (selected) Cyan else Color(0xFF888888)

    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = bg)
    ) {
        Icon(icon, contentDescription = label, tint = text, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = text, fontSize = 13.sp)
    }
}

// ── Gesture pad placeholder (wire in your GesturePadContent) ──

@Composable
private fun GesturePadContent(vm: AntiGravityViewModel) {
    // Your existing full-screen gesture pad from AntiGravityScreen spec
    // The pad surface + quick keys row lives here
    // Reference: AntiGravityScreen.kt from the GesturePad spec
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "Gesture Pad — wire in GesturePadSurface() here",
            color = Color(0xFF444466),
            fontSize = 13.sp
        )
    }
}
