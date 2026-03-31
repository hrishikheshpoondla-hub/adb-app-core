# ╔══════════════════════════════════════════════════════════════╗
# ║         ANTIGRAVITY MODULE — ADB NAVIGATOR                  ║
# ║         Touch Gesture Pad → Remote Navigation               ║
# ║         Full Implementation Specification Prompt            ║
# ╚══════════════════════════════════════════════════════════════╝

## SYSTEM CONTEXT

You are an expert Android developer working on **ADB Navigator** — a Kotlin/Compose
Android app that remotely controls another Android device over Wi-Fi ADB using the
`dadb` library. The core connection layer is `AdbConnectionManager`, a singleton
that exposes a suspend fun:

    AdbConnectionManager.shell(cmd: String): String   // runs on Dispatchers.IO

You are now implementing the **AntiGravity** module.

---

## WHAT IS ANTIGRAVITY?

AntiGravity is a **full-screen touch gesture pad** on the controller phone. The user
touches and moves their finger on this pad, and the motion is translated into ADB
scroll / swipe / navigation commands fired at the target device in real time.

No sensors. No mirror. Pure touch → remote gesture.

Think of it like a giant trackpad for the remote phone.

---

## FILE STRUCTURE

```
antigravity/
├── AntiGravityViewModel.kt       ← gesture recognition + ADB dispatch + state
├── AntiGravityScreen.kt          ← full-screen gesture pad UI in Compose
├── GesturePadEngine.kt           ← pure gesture math (velocity, direction, zones)
└── AntiGravityConfig.kt          ← thresholds, swipe distance, speed, persistence
```

---

## GESTURE → ADB MAPPING TABLE

| Gesture on Pad                        | ADB Command on Target                              |
|---------------------------------------|-----------------------------------------------------|
| Slow drag UP                          | `input swipe` scroll up (slow)                     |
| Slow drag DOWN                        | `input swipe` scroll down (slow)                   |
| Fast fling UP                         | `input swipe` scroll up (fast, long distance)      |
| Fast fling DOWN                       | `input swipe` scroll down (fast, long distance)    |
| Drag LEFT                             | `input swipe` swipe left (next page / back)        |
| Drag RIGHT                            | `input swipe` swipe right (prev page / forward)    |
| Single tap                            | `input tap` at centre of target screen             |
| Double tap                            | `input tap` twice at centre                        |
| Long press (hold 600ms+)              | `input swipe` same point (long press emulation)    |
| Two-finger swipe UP                   | `input keyevent 4` (BACK)                          |
| Two-finger swipe DOWN                 | `input keyevent 3` (HOME)                          |
| Two-finger tap                        | `input keyevent 187` (RECENTS)                     |
| Swipe from LEFT EDGE (zone ≤ 40px)    | `input keyevent 4` (BACK — edge swipe)             |
| Swipe from BOTTOM EDGE (zone ≤ 60px)  | `input keyevent 3` (HOME — edge swipe)             |
| Three-finger tap                      | `screencap -p /sdcard/ag_snap.png` (screenshot)    |

---

## DETAILED CLASS SPECIFICATIONS

---

### 1. `AntiGravityConfig.kt`

```kotlin
data class AntiGravityConfig(
    // Scroll
    val slowScrollSwipePx: Int = 400,        // ADB swipe distance for slow drag
    val fastScrollSwipePx: Int = 900,        // ADB swipe distance for fast fling
    val scrollSwipeDurationMs: Int = 180,    // ADB swipe duration
    val flingVelocityThresholdDp: Float = 600f, // dp/s above which = fast fling

    // Gesture detection
    val tapMaxMovementDp: Float = 8f,        // max finger travel to count as tap
    val tapMaxDurationMs: Long = 200L,       // max ms for tap (vs long press)
    val longPressThresholdMs: Long = 600L,   // ms to trigger long press
    val doubleTapIntervalMs: Long = 300L,    // max ms between two taps = double tap
    val edgeSwipeZoneLeftDp: Float = 40f,    // left edge back-swipe zone width
    val edgeSwipeZoneBottomDp: Float = 60f,  // bottom edge home-swipe zone height
    val twoFingerTapMaxMs: Long = 250L,      // max duration for two-finger tap

    // Throttle
    val continuousScrollIntervalMs: Long = 80L, // ms between scroll ADB calls while dragging

    // Target screen dimensions (used to map tap positions)
    val targetScreenWidth: Int = 1080,
    val targetScreenHeight: Int = 2400,

    // Pad appearance
    val showRippleOnGesture: Boolean = true,
    val showGestureLabel: Boolean = true,
    val padOpacity: Float = 1.0f
)

companion object {
    fun load(context: Context): AntiGravityConfig   // from DataStore / SharedPreferences
    fun AntiGravityConfig.save(context: Context)
}
```

---

### 2. `GesturePadEngine.kt`

Pure gesture math. No Android UI or ADB dependencies. Fully unit-testable.

```kotlin
class GesturePadEngine(private val config: AntiGravityConfig, private val density: Float) {

    // ── Converts dp threshold to pixels using screen density ───
    fun dpToPx(dp: Float): Float

    // ── Direction from a drag delta ────────────────────────────
    // Returns SwipeDirection.UP / DOWN / LEFT / RIGHT / NONE
    // Uses the dominant axis (whichever of dx/dy is larger in magnitude)
    fun detectDirection(dx: Float, dy: Float): SwipeDirection

    // ── Velocity classification ────────────────────────────────
    // Returns SwipeSpeed.SLOW / FAST based on flingVelocityThresholdDp
    fun classifyVelocity(velocityDpPerSec: Float): SwipeSpeed

    // ── Tap vs long press vs drag classification ───────────────
    // Pass total movement and duration since finger down
    // Returns GestureClass.TAP / LONG_PRESS / DRAG
    fun classifyGesture(totalMovementPx: Float, durationMs: Long): GestureClass

    // ── Edge zone detection ────────────────────────────────────
    // Returns EdgeZone.LEFT / BOTTOM / NONE based on finger-down position
    fun detectEdgeZone(downX: Float, downY: Float, viewW: Float, viewH: Float): EdgeZone

    // ── ADB swipe command builder ──────────────────────────────
    // Builds the exact shell string for a scroll swipe on the target
    // Centre-to-edge swipe for UP/DOWN, side-to-side for LEFT/RIGHT
    fun buildScrollCommand(
        direction: SwipeDirection,
        speed: SwipeSpeed,
        targetW: Int = config.targetScreenWidth,
        targetH: Int = config.targetScreenHeight
    ): String

    // ── ADB long press command ─────────────────────────────────
    // Emulated via zero-movement swipe with long duration
    fun buildLongPressCommand(targetX: Int, targetY: Int): String
}

enum class SwipeDirection { UP, DOWN, LEFT, RIGHT, NONE }
enum class SwipeSpeed     { SLOW, FAST }
enum class GestureClass   { TAP, LONG_PRESS, DRAG }
enum class EdgeZone       { LEFT, BOTTOM, NONE }
```

---

### 3. `AntiGravityViewModel.kt`

Owns config, engine, and all ADB dispatch logic.

```kotlin
class AntiGravityViewModel(application: Application) : AndroidViewModel(application) {

    data class State(
        val isActive: Boolean = true,
        val lastGesture: String = "Ready",
        val lastGestureIcon: String = "👆",
        val config: AntiGravityConfig = AntiGravityConfig(),
        val isConnected: Boolean = false,
        val errorMessage: String? = null
    )

    val state: StateFlow<State>
    val engine: GesturePadEngine   // exposed so Screen can call buildScrollCommand

    fun updateConfig(config: AntiGravityConfig)
    fun setActive(active: Boolean)

    // ── Called by the UI on gesture events ────────────────────
    // All functions launch on Dispatchers.IO internally

    fun onSingleTap()
    fun onDoubleTap()
    fun onLongPress()

    fun onDragScroll(direction: SwipeDirection, speed: SwipeSpeed)
    // Called continuously while finger is dragging (throttled internally)

    fun onTwoFingerSwipe(direction: SwipeDirection)
    fun onTwoFingerTap()
    fun onThreeFingerTap()

    fun onEdgeSwipe(edge: EdgeZone)

    // ── ADB helpers (private) ─────────────────────────────────
    private suspend fun dispatch(cmd: String, gestureName: String, icon: String)
    // dispatch() wraps AdbConnectionManager.shell(), catches exceptions,
    // updates state.lastGesture, and guards against !isConnected

    private fun throttled(key: String, intervalMs: Long, block: suspend () -> Unit)
    // Per-key throttle: "scroll_up", "scroll_down" etc. — prevents flooding ADB
    // Uses a ConcurrentHashMap<String, Long> of last-fire timestamps
}
```

---

### 4. `AntiGravityScreen.kt`

Full-screen Compose gesture pad. The entire screen surface is the pad.

#### Layout

```
┌─────────────────────────────────────────┐
│  AntiGravity      [●LIVE] [⚙ Settings] │  ← thin top bar (48dp)
├─────────────────────────────────────────┤
│                                         │
│                                         │
│                                         │
│           GESTURE PAD SURFACE           │  ← takes all remaining space
│         (touch anywhere here)           │
│                                         │
│  ╔═══════════════════════════════════╗  │
│  ║  ↑ Scroll Up  •  Fast            ║  │  ← gesture label (bottom overlay)
│  ╚═══════════════════════════════════╝  │
│                                         │
├─────────────────────────────────────────┤
│  [◀ Back]   [⌂ Home]   [⊞ Recents]   │  ← always-visible quick keys row
└─────────────────────────────────────────┘
```

#### Gesture Detection Implementation

Use a single `pointerInput` with `awaitEachGesture` + `awaitFirstDown` +
`awaitPointerEvent` loop for full multi-touch control.

```kotlin
// Pseudocode structure
Modifier.pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val downTime = System.currentTimeMillis()
        val downPos = down.position
        val downEdge = engine.detectEdgeZone(downPos.x, downPos.y, size.width.toFloat(), size.height.toFloat())

        var latestPos = downPos
        var totalMovement = 0f
        var pointerCount = currentEvent.changes.size

        // Track pointer events until all fingers lift
        do {
            val event = awaitPointerEvent()
            pointerCount = maxOf(pointerCount, event.changes.size)
            val delta = event.changes.last().position - latestPos
            totalMovement += sqrt(delta.x.pow(2) + delta.y.pow(2))
            latestPos = event.changes.last().position
        } while (event.changes.any { it.pressed })

        val duration = System.currentTimeMillis() - downTime
        val dx = latestPos.x - downPos.x
        val dy = latestPos.y - downPos.y

        // Dispatch based on pointer count + gesture class
        when (pointerCount) {
            1 -> handleSinglePointerGesture(dx, dy, totalMovement, duration, downEdge, vm)
            2 -> handleTwoPointerGesture(dx, dy, duration, vm)
            3 -> vm.onThreeFingerTap()
        }
    }
}
```

#### Continuous scroll while dragging

For ongoing scroll (finger held and moving), use a separate `detectDragGestures`
that fires `vm.onDragScroll()` on each `onDrag` callback. The ViewModel throttles
ADB calls internally via `throttled("scroll_${direction}", config.continuousScrollIntervalMs)`.

#### Visual feedback

- **Ripple effect**: Use `Indication` or a custom canvas ripple at the touch point.
  Draw an expanding circle on `Canvas` using `animateFloatAsState` triggered on
  each gesture dispatch.
- **Gesture label**: `AnimatedContent(state.lastGesture)` sliding up from bottom.
  Show for 1.5 seconds then fade out using `LaunchedEffect` + `delay`.
- **Pad texture**: Semi-transparent grid of dots (drawn on `Canvas`) to hint the
  surface is interactive. Use `Color(0xFF1A1A2E)` background with
  `Color(0xFF00E5FF).copy(alpha = 0.06f)` dots every 32dp.
- **Edge zones**: Draw subtle glowing lines at left (40dp wide) and bottom (60dp tall)
  edges in cyan to show the edge-swipe zones.

#### Quick keys row (bottom bar)

Always-visible row below the pad for instant hardware key access:
```kotlin
Row {
    QuickKey(icon = Icons.Default.ArrowBack,     label = "Back")    { vm.onTwoFingerSwipe(SwipeDirection.UP) }
    QuickKey(icon = Icons.Default.Home,          label = "Home")    { /* keyevent 3 */ }
    QuickKey(icon = Icons.Default.ViewCarousel,  label = "Recents") { vm.onTwoFingerTap() }
    QuickKey(icon = Icons.Default.VolumeUp,      label = "Vol+")    { /* keyevent 24 */ }
    QuickKey(icon = Icons.Default.VolumeDown,    label = "Vol-")    { /* keyevent 25 */ }
    QuickKey(icon = Icons.Default.Screenshot,    label = "Snap")    { vm.onThreeFingerTap() }
}
```

---

## ADB COMMANDS REFERENCE

```bash
# Scroll UP slow
input swipe 540 1400 540 1000 180

# Scroll UP fast
input swipe 540 1800 540 900 180

# Scroll DOWN slow
input swipe 540 1000 540 1400 180

# Scroll DOWN fast
input swipe 540 900 540 1800 180

# Swipe LEFT (next page)
input swipe 900 1200 200 1200 180

# Swipe RIGHT (prev page)
input swipe 200 1200 900 1200 180

# Tap centre
input tap 540 1200

# Long press centre (600ms via zero-movement swipe)
input swipe 540 1200 540 1200 800

# Back
input keyevent 4

# Home
input keyevent 3

# Recents
input keyevent 187

# Volume Up / Down
input keyevent 24
input keyevent 25

# Screenshot
screencap -p /sdcard/ag_snap.png
```

Scale swipe endpoints dynamically:
```kotlin
val centerX = config.targetScreenWidth / 2
val centerY = config.targetScreenHeight / 2
val distance = if (speed == SwipeSpeed.FAST) config.fastScrollSwipePx else config.slowScrollSwipePx

// UP:   (centerX, centerY + distance/2) → (centerX, centerY - distance/2)
// DOWN: reverse of UP
// LEFT: (centerX + distance/2, centerY) → (centerX - distance/2, centerY)
```

---

## INTEGRATION INTO EXISTING APP

### `MainActivity.kt`

```kotlin
// In Routes object:
const val ANTIGRAVITY = "antigravity"

// In navItems list:
NavItem(Routes.ANTIGRAVITY, "Pad", Icons.Default.Gamepad)

// In NavHost:
composable(Routes.ANTIGRAVITY) {
    val vm: AntiGravityViewModel = viewModel()
    AntiGravityScreen(vm)
}
```

---

## CONSTRAINTS & EDGE CASES

- **Connection guard**: Every `dispatch()` call must check `AdbConnectionManager.isConnected`.
  If false, update `state.errorMessage = "Not connected"` and skip the shell call.

- **Gesture conflict**: The `awaitEachGesture` loop must consume all pointer events
  before returning. Never let partial gesture state leak between gestures.

- **Tap vs drag disambiguation**: A finger that moves less than `config.tapMaxMovementDp`
  in dp AND lifts within `config.tapMaxDurationMs` ms is always a tap, never a scroll.
  Enforce this strictly — accidental micro-movement is common on a trackpad surface.

- **Double tap timing**: Track `lastTapMs`. If a second tap arrives within
  `config.doubleTapIntervalMs`, cancel the pending single-tap action and fire double-tap instead.
  Implement with a `Job` that delays the single-tap dispatch by `doubleTapIntervalMs`.

- **ADB flooding**: The continuous drag-scroll path must always go through `throttled()`.
  Never call `AdbConnectionManager.shell()` more than once per `continuousScrollIntervalMs`
  for scroll commands, even if `onDrag` fires faster.

- **Two-finger vs one-finger**: Pointer count check must happen at gesture *end*, not
  during (fingers may lift at slightly different times). Use `maxOf(pointerCount, ...)` 
  running max as shown in the pseudocode above.

- **Edge swipe priority**: If `downEdge != EdgeZone.NONE`, the gesture is always
  treated as an edge swipe regardless of movement distance. Do not re-classify as
  a scroll or tap.

---

## IMPLEMENTATION ORDER

1. `AntiGravityConfig.kt` — data class + DataStore persistence (20 min)
2. `GesturePadEngine.kt` — pure math, write unit tests for each method (45 min)
3. `AntiGravityViewModel.kt` — ADB dispatch + throttle map + state (1 hr)
4. `AntiGravityScreen.kt` — pad surface + gesture detection loop (1.5 hr)
5. Visual polish — ripple, label animation, dot grid, edge glow (30 min)
6. Wire into `MainActivity.kt` (10 min)

Total estimated: ~4 hours for a fully working module.

---

## COPY-PASTE AI PROMPT PREFIX

Use this when asking any AI assistant to implement a specific file:

```
You are implementing the AntiGravity module for ADB Navigator, an Android
Kotlin/Compose app that remotely controls another Android device over Wi-Fi
ADB using the `dadb` library.

All ADB commands are sent via:
    AdbConnectionManager.shell("input ...")   // suspend fun, Dispatchers.IO

AntiGravity is a full-screen virtual gesture pad. The user touches and drags
on the controller phone's screen, and those gestures are translated into ADB
scroll/swipe/navigation commands on the target device. No sensors are used.

[PASTE THE SPECIFIC CLASS SPEC FROM THE DOCUMENT ABOVE]

Implement in idiomatic Kotlin. Use Compose for UI. Use coroutines for all ADB
calls. Follow the gesture classification and ADB command specs exactly.
```

---

*AntiGravity v2.0 — Touch Gesture Pad Spec*
*ADB Navigator Module / No-Sensor Edition*
