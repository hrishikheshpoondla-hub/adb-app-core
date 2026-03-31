# ╔══════════════════════════════════════════════════════════════╗
# ║      ANTIGRAVITY AI LAYER — IMPLEMENTATION SPEC             ║
# ║      Natural Language → ADB Command Engine                  ║
# ╚══════════════════════════════════════════════════════════════╝

## OVERVIEW

AntiGravity now has two modes on the same screen, toggled by a top tab bar:

| Tab   | Input              | How it works                                      |
|-------|--------------------|---------------------------------------------------|
| Pad   | Touch gestures     | Drag/tap on virtual trackpad → ADB commands       |
| AI    | Natural language   | Type/speak instruction → Claude → ADB commands    |

The AI tab uses the Anthropic Messages API (claude-sonnet-4-20250514) to
interpret free-form instructions and return a structured JSON plan of ADB
shell commands, which are then executed sequentially on the target device.

---

## ARCHITECTURE

```
antigravity/
├── AntiGravityScreen.kt          ← Host screen with PAD / AI tab switcher
├── AntiGravityViewModel.kt       ← Gesture pad logic (existing)
├── GesturePadEngine.kt           ← Gesture math (existing)
├── AntiGravityConfig.kt          ← Config (existing)
└── ai/
    ├── AntiGravityAI.kt          ← Claude API client + system prompt
    ├── AntiGravityAIViewModel.kt ← Execution orchestrator
    └── AntiGravityAIPanel.kt     ← Compose chat UI
```

---

## HOW THE AI CALL WORKS

### 1. User types: "scroll down three times slowly"

### 2. `AntiGravityAI.instruct()` sends to Claude:
```json
{
  "model": "claude-sonnet-4-20250514",
  "max_tokens": 1000,
  "system": "<SYSTEM_PROMPT>",
  "messages": [
    { "role": "user", "content": "scroll down three times slowly" }
  ]
}
```

### 3. Claude replies with pure JSON:
```json
{
  "summary": "Scroll down slowly three times",
  "steps": [
    { "command": "input swipe 540 800 540 1600 400", "description": "Scroll down (slow)", "delayAfterMs": 300 },
    { "command": "input swipe 540 800 540 1600 400", "description": "Scroll down (slow)", "delayAfterMs": 300 },
    { "command": "input swipe 540 800 540 1600 400", "description": "Scroll down (slow)", "delayAfterMs": 300 }
  ]
}
```

### 4. `AntiGravityAIViewModel` iterates steps:
```kotlin
plan.steps.forEachIndexed { i, step ->
    ai.setExecuting(i + 1, plan.steps.size)
    AdbConnectionManager.shell(step.command)
    delay(step.delayAfterMs)
}
ai.setDone(plan.summary)
```

---

## SYSTEM PROMPT (exact, do not modify order of sections)

The system prompt inside `AntiGravityAI.kt` teaches Claude to:
- Return only valid JSON, no markdown, no preamble
- Map natural language to the correct ADB shell commands
- Scale swipe distance based on "slowly" / "fast" / "quickly"
- Repeat steps when user says "N times"
- Infer intent for ambiguous phrases
- Cap at 10 steps per plan
- Use the exact coordinate system of the 1080x2400 target screen

Full prompt is in `AntiGravityAI.kt` → `SYSTEM_PROMPT` property.

---

## CONVERSATIONAL CONTEXT

The AI panel maintains a chat history (`_history: List<ChatMessage>`).
The last 6 messages (3 turns) are sent with every API call so Claude has
context. This enables follow-up instructions like:

```
User:      "scroll down"
Assistant: "Scrolled down"
User:      "do that again but faster"    ← Claude understands "that" = scroll down
Assistant: "Scrolled down fast"
```

To keep context coherent, `clearHistory()` resets the conversation.

---

## UI COMPONENTS

### AntiGravityAIPanel layout (top to bottom):

```
┌──────────────────────────────────────────┐
│  ● AntiGravity AI        [🗑 clear]      │  ← status dot + label
├──────────────────────────────────────────┤
│  [Scroll down] [Go back] [Screenshot]…  │  ← horizontal scrollable suggestion chips
├──────────────────────────────────────────┤
│                                          │
│  ┌──────────────────────────────────┐   │
│  │ scroll down three times slowly  │   │  ← user bubble (right-aligned, blue)
│  └──────────────────────────────────┘   │
│                                          │
│  ┌────────────────────────────────────┐ │
│  │ ● ● ●  (thinking indicator)       │ │  ← 3 cyan pulsing dots
│  └────────────────────────────────────┘ │
│                                          │
│  ┌────────────────────────────────────┐ │
│  │ Scroll down slowly three times    │ │  ← AI plan bubble (left, green mono)
│  └────────────────────────────────────┘ │
│                                          │
│  ┌─ Executing ───────────────────────┐  │
│  │ ▶ Scroll down (slow)              │  │  ← execution log card
│  │ ✓ Scroll down (slow)              │  │
│  │ ▶ Scroll down (slow)              │  │
│  └───────────────────────────────────┘  │
│                                          │
├──────────────────────────────────────────┤
│  [Tell AI what to do…          ] [➤]   │  ← input bar + send button
└──────────────────────────────────────────┘
```

### Status dot colours:
- Grey     → Idle
- Amber    → Thinking (calling Claude)
- Cyan     → Executing (running ADB steps)
- Green    → Done
- Red      → Error

---

## EXAMPLE INSTRUCTIONS CLAUDE HANDLES

| User says                            | Claude generates                                |
|--------------------------------------|-------------------------------------------------|
| "scroll down"                        | 1× slow scroll down swipe                      |
| "scroll down fast three times"       | 3× fast scroll down swipes                     |
| "go back"                            | `input keyevent 4`                              |
| "go home"                            | `input keyevent 3`                              |
| "open notification panel"            | swipe down from top                             |
| "open quick settings"                | two-finger swipe down from top                 |
| "tap the centre"                     | `input tap 540 1200`                            |
| "long press the centre"              | `input swipe 540 1200 540 1200 800`             |
| "swipe left twice"                   | 2× swipe left                                  |
| "increase brightness"                | `settings put system screen_brightness 220`     |
| "take a screenshot"                  | `screencap -p /sdcard/ag_snap.png`              |
| "volume up three times"              | 3× `input keyevent 24`                         |
| "go back then go home"               | keyevent 4, delay, keyevent 3                   |
| "scroll down slowly then swipe left" | slow scroll down + swipe left                   |

---

## INTEGRATION CHECKLIST

- [ ] Add `AntiGravityAI.kt` to `antigravity/ai/`
- [ ] Add `AntiGravityAIViewModel.kt` to `antigravity/ai/`
- [ ] Add `AntiGravityAIPanel.kt` to `antigravity/ai/`
- [ ] Replace `AntiGravityScreen.kt` with the tab-switcher version
- [ ] Add `AntiGravityAIViewModel` to the existing `AntiGravityScreen` call site in `MainActivity.kt`
- [ ] Ensure `INTERNET` permission is in `AndroidManifest.xml` (already present)
- [ ] Add `org.json` if not already available (included in Android SDK, no dependency needed)

---

## EXTENDING THE AI

### Add new ADB commands to Claude's knowledge:
Edit `SYSTEM_PROMPT` in `AntiGravityAI.kt` → `COMMON ADB COMMANDS` section.

### Add new suggestion chips:
Edit `SUGGESTIONS` list in `AntiGravityAIPanel.kt`.

### Multi-turn task chains (advanced):
The history is already maintained per session. For persistent memory across
app restarts, persist `_history` to DataStore and reload on init.

### Voice input:
Wire Android `SpeechRecognizer` → on result → call `vm.quickCommand(text)`.
Add a mic button next to the send button in `AIInputBar`.

---

## COPY-PASTE AI PROMPT PREFIX

```
You are implementing the AI layer of AntiGravity for ADB Navigator, an Android
Kotlin/Compose app that remotely controls another Android device over Wi-Fi ADB
using the `dadb` library. All ADB commands run via:

    AdbConnectionManager.shell("input ...")   // suspend fun, Dispatchers.IO

The AI layer uses the Anthropic Messages API (claude-sonnet-4-20250514).
The user types a free-form natural language instruction. The app sends it to
Claude with a system prompt that returns pure JSON: a "summary" string and a
"steps" array of { command, description, delayAfterMs }. The ViewModel then
iterates the steps and executes each via AdbConnectionManager.shell().

[PASTE THE SPECIFIC CLASS SPEC FROM THE DOCUMENT ABOVE]

Implement in idiomatic Kotlin. Use coroutines. Use Compose for UI.
Parse the JSON response using org.json (no Gson/Moshi needed).
```

---

*AntiGravity AI Layer v1.0*
*ADB Navigator — NL → ADB Command Engine*
