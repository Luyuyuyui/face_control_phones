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

## Default gesture mappings

These defaults apply with **Settings → 手势映射 (Gesture mappings) → 自定义手势 (Custom gestures)** turned off. The phone’s physical orientation selects the portrait or landscape mappings. An open pointer uses the pointer mappings in either orientation.

| Gesture | Portrait, pointer off | Landscape, pointer off | Pointer on |
| :--- | :--- | :--- | :--- |
| Two short blinks | Show the pointer | Show the pointer | Hide the pointer and remember its last position |
| Close both eyes for about 0.8 seconds | Tap the last selected position or the screen center | Double-tap the screen center | Hold the pointer still and tap its tip when you reopen your eyes |
| Tilt head down | Swipe down | Swipe down | Move the pointer down |
| Tilt head up | Swipe up | Swipe up | Move the pointer up |
| Turn head left | Swipe left | Short swipe left across the middle of the screen | Move the pointer left |
| Turn head right | Swipe right | Short swipe right across the middle of the screen | Move the pointer right |
| Open mouth | Long-press the last selected position or the screen center | Long-press the last selected position or the screen center | No action by default |
| Close mouth | Release any ongoing press | Release any ongoing press | No action by default |

Two short blinks count as a double blink when their ends are roughly **80–700 ms** apart. A normal short blink alone produces no action. To move the pointer, begin with your head centered, tilt slightly, then return to neutral to stop. You can also use **Show pointer** and **Hide pointer** on the home screen. Each player decides how to interpret swipes and double-taps.

### Compound head gestures

| Sequence | Default action |
| :--- | :--- |
| Left → right → left → right, or the reverse | Android Back |
| Up → down → up → down, or the reverse | Pause or resume face control |

Compound gestures run in ordinary control mode. When paused, use the assigned pause/resume sequence or tap **Resume control**. With compound gestures enabled, a single head gesture waits for the confirmation window, which is **650 ms** by default. Configure the two sequences under **Settings → 手势映射 (Gesture mappings) → 复合头势 (Compound head gestures)**.

### Custom gestures and sensitivity

Enable **自定义手势 (Custom gestures)** under **手势映射 (Gesture mappings)**. Pick a tab to edit **竖屏 (Portrait)**, **横屏 (Landscape)** or **光标模式 (Pointer)**. The **灵敏度 (Sensitivity)** tab adjusts blink thresholds and timing, individual head-direction thresholds, mouth sensitivity, pointer speed and the compound confirmation window. **实时诊断 (Live diagnostics)** displays the detected values while FaceControl is running.

---

## Quick start

1. Download the signed APK from [GitHub Releases](https://github.com/Luyuyuyui/face_control_phones/releases/latest) and install it on an ARM Android 8.0+ device. To build from source, open this project in Android Studio and sync Gradle.
2. Open FaceControl, grant camera access and enable **FaceControl Service** in Android Accessibility settings. Return to the app.
3. Tap **Start control**, then use facial gestures or **Show pointer**. Tap **Stop control** to finish.

The public APK uses a release signing key. Android requires uninstalling a differently signed debug build before installing the public APK over it. Uninstalling clears the local gesture settings.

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
    │   ├── CursorOverlayView.kt             # Pointer overlay + target highlighting
    │   └── ui/theme/                           # Compose theme (Color, Theme, Typography)
    └── assets/
        └── face_landmarker.task                # MediaPipe face landmarker model
```

---

## ⚙️ Detection Algorithm

### Blink Detection

Uses EAR (Eye Aspect Ratio) computed from 6 landmarks per eye. The eye is considered closed when EAR drops below a fraction of an adaptive baseline. Blink duration determines the action:

- **< 300ms** → natural blink (participates in double-blink detection)
- **300 to under 800 ms** → ignored at default settings
- **≥ 800 ms** → deliberate long blink (the mapping depends on the current mode)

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
