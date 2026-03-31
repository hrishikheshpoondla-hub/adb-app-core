// ============================================================
// antigravity/ai/AntiGravityAIPanel.kt
// ============================================================
package com.guardian.adbnavigator.antigravity.ai

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

// ── Colour palette ────────────────────────────────────────────
private val BgDark       = Color(0xFF0D0D1A)
private val Surface      = Color(0xFF1A1A2E)
private val Cyan         = Color(0xFF00E5FF)
private val CyanDim      = Color(0xFF00E5FF).copy(alpha = 0.15f)
private val UserBubble   = Color(0xFF1E3A5F)
private val AiBubble     = Color(0xFF1A2A1A)
private val CommandBubble= Color(0xFF0A2A1A)
private val TextPrimary  = Color(0xFFEEEEEE)
private val TextSecondary= Color(0xFF888888)

// ── Quick suggestion chips ────────────────────────────────────
private val SUGGESTIONS = listOf(
    "Scroll down",
    "Go back",
    "Go home",
    "Open notifications",
    "Scroll up fast",
    "Take screenshot",
    "Volume up",
    "Swipe left",
)

@Composable
fun AntiGravityAIPanel(
    vm: AntiGravityAIViewModel = viewModel()
) {
    val aiState    by vm.aiState.collectAsState()
    val history    by vm.history.collectAsState()
    val inputText  by vm.inputText.collectAsState()
    val execLog    by vm.executionLog.collectAsState()
    val listState  = rememberLazyListState()
    val scope      = rememberCoroutineScope()

    // Auto-scroll to bottom on new message
    LaunchedEffect(history.size) {
        if (history.isNotEmpty()) listState.animateScrollToItem(history.size - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {

        // ── Header ────────────────────────────────────────────
        AIHeader(aiState = aiState, onClear = vm::clearHistory)

        // ── Suggestion chips ──────────────────────────────────
        SuggestionChips { vm.quickCommand(it) }

        // ── Chat history ──────────────────────────────────────
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(history) { msg ->
                ChatBubble(msg)
            }

            // Execution log (inline while running)
            if (execLog.isNotEmpty()) {
                item {
                    ExecutionLogCard(execLog)
                }
            }

            // Thinking indicator
            if (aiState is AntiGravityAI.AIState.Thinking) {
                item { ThinkingIndicator() }
            }
        }

        // ── Input bar ─────────────────────────────────────────
        AIInputBar(
            text = inputText,
            isThinking = aiState is AntiGravityAI.AIState.Thinking,
            onTextChange = vm::onInputChange,
            onSubmit = vm::submit
        )
    }
}

// ── Header ────────────────────────────────────────────────────

@Composable
private fun AIHeader(
    aiState: AntiGravityAI.AIState,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Status dot
        val dotColor = when (aiState) {
            is AntiGravityAI.AIState.Thinking   -> Color(0xFFFFAA00)
            is AntiGravityAI.AIState.Executing  -> Cyan
            is AntiGravityAI.AIState.Done       -> Color(0xFF4CAF50)
            is AntiGravityAI.AIState.Error      -> Color(0xFFFF5252)
            else -> Color(0xFF444444)
        }
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("AntiGravity AI", color = Cyan, fontSize = 15.sp)
            Text(
                text = when (aiState) {
                    is AntiGravityAI.AIState.Idle      -> "Ready — describe what to do"
                    is AntiGravityAI.AIState.Thinking  -> "Thinking…"
                    is AntiGravityAI.AIState.Ready     -> aiState.plan.summary
                    is AntiGravityAI.AIState.Executing -> "Step ${aiState.currentStep}/${aiState.total}"
                    is AntiGravityAI.AIState.Done      -> aiState.summary
                    is AntiGravityAI.AIState.Error     -> aiState.message
                },
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        IconButton(onClick = onClear) {
            Icon(Icons.Default.DeleteOutline, contentDescription = "Clear", tint = TextSecondary)
        }
    }
}

// ── Suggestion chips ──────────────────────────────────────────

@Composable
private fun SuggestionChips(onClick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SUGGESTIONS.forEach { label ->
            SuggestionChip(
                onClick = { onClick(label) },
                label = { Text(label, fontSize = 12.sp, color = Cyan) },
                border = SuggestionChipDefaults.suggestionChipBorder(
                    enabled = true,
                    borderColor = CyanDim
                ),
                colors = SuggestionChipDefaults.suggestionChipColors(
                    containerColor = CyanDim
                )
            )
        }
    }
}

// ── Chat bubbles ──────────────────────────────────────────────

@Composable
private fun ChatBubble(msg: AntiGravityAI.ChatMessage) {
    val isUser = msg.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp, topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp
                    )
                )
                .background(
                    when {
                        isUser      -> UserBubble
                        msg.isCommand -> CommandBubble
                        else        -> AiBubble
                    }
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = msg.text,
                color = if (msg.isCommand) Color(0xFF80FF80) else TextPrimary,
                fontSize = 14.sp,
                fontFamily = if (msg.isCommand) FontFamily.Monospace else FontFamily.Default
            )
        }
    }
}

// ── Execution log card ────────────────────────────────────────

@Composable
private fun ExecutionLogCard(log: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("Executing", color = Cyan, fontSize = 11.sp)
        log.forEach { entry ->
            val color = when {
                entry.startsWith("✓") -> Color(0xFF4CAF50)
                entry.startsWith("✗") -> Color(0xFFFF5252)
                else -> TextSecondary
            }
            Text(entry, color = color, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

// ── Thinking indicator ────────────────────────────────────────

@Composable
private fun ThinkingIndicator() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(AiBubble)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { i ->
            val alpha by androidx.compose.animation.core.animateFloatAsState(
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    animation = androidx.compose.animation.core.tween(600, delayMillis = i * 200),
                    repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
                ),
                label = "dot_$i"
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Cyan.copy(alpha = alpha))
            )
        }
    }
}

// ── Input bar ─────────────────────────────────────────────────

@Composable
private fun AIInputBar(
    text: String,
    isThinking: Boolean,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .navigationBarsPadding(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Tell AI what to do…", color = TextSecondary, fontSize = 14.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSubmit() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Cyan,
                unfocusedBorderColor = Color(0xFF333355),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = Cyan
            ),
            shape = RoundedCornerShape(24.dp)
        )
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = onSubmit,
            enabled = !isThinking && text.isNotBlank(),
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (!isThinking && text.isNotBlank()) Cyan else Color(0xFF333355))
        ) {
            if (isThinking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = Cyan,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(Icons.Default.Send, contentDescription = "Send", tint = BgDark)
            }
        }
    }
}
