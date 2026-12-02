# FaceControl - Android Face Gesture Assistant 🚀

[中文版](./README_CN.md) | English

**FaceControl** is an open-source Android app that lets users control their device entirely through facial gestures — blinking, head tilting, and mouth movements — using computer vision.

It is designed for people with limited mobility, or for any situation where hands-free operation is useful (cooking, washing hands, etc.).

---

## ✨ Key Features

- **Real-time Face Tracking**: Powered by **Google MediaPipe Face Landmarker**, detecting 468 3D facial landmarks in real time.
- **Continuous Background Monitoring**: Combines **CameraX** with a **Foreground Service**, so the app can process gestures while another app is open.
- **Global Gesture Simulation**: Uses the **Accessibility Service API** to simulate swipe, click, and long-press gestures in any app — no Root required.
- **Pointer mode (custom click point)**: Enter a pointer mode with a double blink, move the cursor by tilting your head, and pick the exact spot for click and long-press actions. The app automatically detects interactive elements near the cursor and highlights them.
- **Smart Click Detection**: Click and long-press actions prefer the actual clickable element under the cursor, then fall back to raw coordinate gestures.
- **Anti-Mistouch Logic**: An EAR (Eye Aspect Ratio) state machine with an adaptive baseline distinguishes natural blinks from deliberate commands.

---

## 🛠️ Tech Stack

- **Language**: Kotlin
- **UI Framework**: Jetpack Compose
- **Vision**: [MediaPipe Tasks Vision](https://developers.google.com/mediapipe)
- **Camera**: CameraX (Camera2)
- **System Interface**: Android Accessibility Service API
- **Background Architecture**: Lifecycle-aware Foreground Service

---

## 📸 Gesture Mapping

### Portrait Mode (scrolling / browsing)

| Facial Gesture | Simulated Action | Typical Use |
| :--- | :--- | :--- |
| **Head Down** (look down) | Swipe down | Scroll down / refresh |
| **Head Up** (look up) | Swipe up | Scroll up / next page |
| **Shake Left** | Swipe left | Back / previous item |
| **Shake Right** | Swipe right | Forward / next item |
| **Long Blink** (~0.8s) | Click at the selected point | Confirm / select / pause |
| **Mouth Open** | Long-press at the selected point | Long-press menu / speed control |
| **Mouth Close** | Release | Release the long-press |
| **Double Blink** | Toggle pointer mode | Enter / exit pointer mode |

### Landscape Mode (video playback / fullscreen)

| Facial Gesture | Simulated Action | Typical Use |
| :--- | :--- | :--- |
| **Head Down** (look down) | Swipe down | Volume / brightness down |
| **Head Up** (look up) | Swipe up | Volume / brightness up |
| **Shake Left / Right** | Short horizontal swipe | Seek on compatible players |
| **Long Blink** (~0.8s) | Double-tap the screen center | Player shortcut where supported |
| **Mouth Open** | Long-press at the selected point | Player menu / speed control |
| **Mouth Close** | Release | Release the long-press |
| **Double Blink** | Toggle pointer mode | Enter / exit pointer mode |

---

## 🎯 Pointer mode

Double-blink or tap **Show pointer** after starting FaceControl. Move your head slightly in the direction you want the arrow to go, then return to neutral to stop. Hold your eyes closed for about 0.8 seconds, then reopen them to click at the arrow tip. The pointer stays visible. Double-blink again to exit and remember the position.

The overlay outlines a known clickable or long-pressable element when the pointer is over it. Facing the camera with your head centered as you enter pointer mode helps the app calibrate its neutral position.

---

## 🚀 Quick Start

### Requirements

- Android 8.0+ (API 26+)
- A physical device is recommended (emulators have limited camera support)

### 1. Build

Open the project in Android Studio, sync Gradle, and run.

The integrated build is available on both `master` (default) and `main`. Open the matching checkout in Android Studio. The debug build displays version `1.2.1-cursor` in Android App info.

Under **Settings**, open **灵敏度** to adjust each direction separately, plus blink timing, pointer speed and compound confirmation time. **实时诊断** shows recognition values while FaceControl is running. Under **手势映射 → 复合头势**, assign actions to alternating left/right or up/down sequences. The defaults are Back and Pause/Resume. A single movement waits for the compound confirmation window when sequences are enabled.

### 2. First-time Setup

Open FaceControl and follow the main button to grant camera access and enable **FaceControl Service** in Android Accessibility settings. The service sends clicks and swipes to other apps and displays the pointer. Return to FaceControl after enabling it.

### 3. Start Using

- Tap **Start control** when both permissions are ready. Tap **Stop control** to finish.
- A FaceControl notification indicates the service is running
- Tap **Show pointer** or double-blink. Move with your head and hold your eyes closed briefly, then reopen them to click.

---

## 📁 Project Structure

```
app/
└── src/main/
    ├── java/org/npu/face_control/
    │   ├── MainActivity.kt                     # Compose UI + permission management
    │   ├── FaceAnalyzer.kt                     # MediaPipe face analysis engine (core algorithm)
    │   ├── FaceMath.kt                         # Pure math utilities (EAR, distance)
    │   ├── FaceControlForegroundService.kt     # Foreground service + CameraX pipeline + gesture dispatch
    │   ├── FaceAccessibilityService.kt         # Gesture execution + interactive-element detection
    │   ├── CursorOverlayView.kt             # Crosshair overlay + target highlighting
    │   └── ui/theme/                           # Compose theme (Color, Theme, Typography)
    └── assets/
        └── face_landmarker.task                # MediaPipe face landmarker model
```

---

## ⚙️ Detection Algorithm

### Blink Detection

Uses EAR (Eye Aspect Ratio) computed from 6 landmarks per eye. The eye is considered closed when EAR drops below a fraction of an adaptive baseline. Blink duration determines the action:

- **< 300ms** → natural blink (participates in double-blink detection)
- **300–800ms** → ignored (anti-mistouch zone)
- **≥ 800ms** → deliberate long blink (click)

A double blink is two short blinks with a gap of roughly 80–700ms.

### Head Direction

Head direction is derived from the nose position relative to face width (horizontal) and face height (vertical). In pointer mode, a narrower dead zone is used so small head tilts are enough to move the cursor.

### Mouth Open / Close

Uses MAR (Mouth Aspect Ratio). The mouth is considered open when the ratio between lip distance and mouth width exceeds a threshold.

---

## 🤝 Contributing

Pull requests and suggestions are welcome! Feel free to open an issue to discuss new features or improvements.

---

## 📄 License

This project is open source and available for learning and research purposes.
