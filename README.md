# ADB Navigator — Android Remote Controller

A full-featured Android app that controls another Android device over Wi-Fi ADB.
Evolved from your `AdbPinUnlocker.java` + `voice_adb.py` scripts.

---

## Architecture

```
AdbNavigatorApp
├── core/
│   ├── AdbConnectionManager.kt     ← Singleton Dadb TCP connection
│   ├── RalphLoopController.kt     ← Autonomous Agent (Mission Engine)
│   └── PhantomHidController.kt    ← Blind input macro engine
├── antigravity/
│   ├── AntiGravityScreen.kt       ← Gesture Pad + AI Panel Host
│   └── ai/
│       └── AntiGravityAIPanel.kt  ← NIM-powered chat interface
├── mirror/
│   ├── ScreenMirrorViewModel.kt    ← Screenshot polling + touch forwarding
│   └── ScreenMirrorScreen.kt       ← Compose UI with gesture overlay
├── apps/
│   └── AppManagerViewModel.kt      ← pm list + launch/stop/uninstall
├── files/
│   └── FileBrowserViewModel.kt     ← ls / pull / push / delete
├── voice/
│   └── VoiceCommandEngine.kt       ← SpeechRecognizer + TTS dispatcher
├── unlock/
│   └── PinUnlockManager.kt         ← Kotlin port of AdbPinUnlocker.java
└── MainActivity.kt                 ← Navigation host + Connect screen
```

---

## High-Level Modules

### 1. AntiGravity (Gesture Pad)
- Full-screen high-fidelity gesture surface.
- Supports taps, long-presses, and continuous scrolling via velocity classification.
- Multi-finger mapping (2-finger swipe for Back/Home, 3-finger tap for Screenshot).
- Integrated **NVIDIA NIM AI Panel** for natural language instruction.

### 2. Ralph Loop (Autonomous Agent)
- Goal-oriented recursive mission engine.
- Uses **NIM Llama-3.3-70b** for reasoning and **UiScout** for screen perception.
- Can autonomously navigate through complex UIs to achieve a specified goal.

### 3. Nitro Shadow Pivot
- Hybrid mDNS discovery for Wireless ADB (Android 11+).
- Automatically pivots TLS-connected devices to Port 5555 for stable link.
- Self-healing connection monitor ensures the "Shadow Pulse" stays active.

---

## Setup

### 1. Add JitPack to `settings.gradle.kts`
```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

### 2. Enable Wi-Fi ADB on the target device
```bash
# One-time via USB:
adb tcpip 5555
# Then wireless:
adb connect 192.168.0.113:5555
```

### 3. Build & install the app on the **controller** device
- The controller can be any Android phone/tablet on the same Wi-Fi network
- Enter the target device's IP in the Connect screen

---

## Feature Details

### Screen Mirror
- Polls `screencap -p` over ADB TCP (~10 fps, adjustable)
- Tap, long-press, and swipe gestures are mapped from view space → device screen space
- Hardware button row: Back / Home / Recents / Power / Vol±

### App Browser
- Lists all 3rd-party apps via `pm list packages -3`
- Long-press menu: Launch / Force Stop / Clear Data / Uninstall

### File Browser
- Navigates `/sdcard` with `ls -la`
- Pull files to device storage, push local files to remote path
- Create directories, delete files/folders

### Voice Commands
Supported phrases (always listening in Voice tab):
| Phrase | Action |
|---|---|
| "unlock" | Runs PIN unlock sequence |
| "open youtube" | Launches the app |
| "battery" | Reads battery % aloud |
| "mute" / "unmute" | Adjusts media volume |
| "screenshot" | Saves to /sdcard |
| "go back" / "home" / "recents" | Navigation keys |
| "reboot" | Reboots device |
| "wifi ip" | Reads current IP aloud |

### PIN Unlock
- Kotlin port of your `AdbPinUnlocker.java`
- Calibration screen lets you tap each digit on the mirrored screen to record coordinates
- Wake → portrait lock → swipe to PIN pad → tap sequence

---

## Extending Voice Commands

Add to the `when` block in `VoiceCommandEngine.kt`:
```kotlin
"brightness" in text -> {
    AdbConnectionManager.shell("settings put system screen_brightness 128")
    speak("Brightness set to 50%.")
}
```

## Adding Apps to Voice Table

In `VoiceCommandEngine.kt`, edit `appTable`:
```kotlin
"netflix" to "com.netflix.mediaclient",
"telegram" to "org.telegram.messenger",
```

---

## Mirror FPS Tuning

In `ScreenMirrorViewModel.kt`, adjust:
```kotlin
vm.startStream(targetFps = 10)   // higher = smoother, more battery/CPU
```
Practical range: 5–15 fps over Wi-Fi.

---

## Folder Structure in Android Studio

```
app/src/main/
  java/com/guardian/adbnavigator/
    core/AdbConnectionManager.kt
    mirror/ScreenMirrorViewModel.kt
    mirror/ScreenMirrorScreen.kt
    apps/AppBrowserViewModel.kt
    files/FileBrowserViewModel.kt
    voice/VoiceCommandEngine.kt
    unlock/PinUnlockManager.kt
    MainActivity.kt
  AndroidManifest.xml
```
