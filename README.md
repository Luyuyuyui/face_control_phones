# FaceControl - Android Face Gesture Assistant 🚀

[中文版](./README_CN.md) | English

**FaceControl** is an open-source Android app for tapping, swiping and long-pressing with blinks, head movements and mouth movements.

It is designed for people with limited mobility, or for any situation where hands-free operation is useful (cooking, washing hands, etc.).

---

## ✨ Key Features

- **Portrait, landscape and pointer mappings.** Customize the three modes separately. Portrait and landscape each have their own pointer entry and exit gestures.
- **Pointer feedback.** Move the arrow with your head and click its tip. Interactive targets under the tip are highlighted, and a ring marks a completed click.
- **Custom gesture sequences.** Save two to six movements in order, either by selecting the steps or by recording them with the front camera.
- **On-device gesture detection.** MediaPipe Face Landmarker tracks 468 landmarks. CameraX and a foreground service keep detection active while other apps are open, and Android Accessibility performs taps and swipes.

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

These defaults apply with **Settings → Gestures → Custom mappings** turned off. The phone’s physical orientation selects its pointer entry and exit gestures. The Pointer tab controls movement and clicks while the pointer is open.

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

### Gesture sequences

| Sequence | Default action |
| :--- | :--- |
| Left → right → left → right, or the reverse | Android Back |
| Up → down → up → down, or the reverse | Pause or resume face control |

The built-in sequences run in portrait and landscape. To save your own, choose a mode under **Settings → Gestures**, then select **Add a sequence**. Arrange two to six gestures by hand or select **Record with camera** while FaceControl is running. Pick the action and save. A gesture that begins a saved sequence waits briefly for the next step. Adjust the step interval in **Sensitivity → Advanced thresholds → Sequence timing**.

When paused, repeat your assigned pause or resume sequence or tap **Resume control** on the home screen.

### Custom gestures and sensitivity

Enable **Custom mappings** under **Gestures**. **Portrait** and **Landscape** each have **Pointer entry and exit** settings. In either orientation, an exit gesture takes priority over any action mapped to the same gesture in **Pointer**. When a pointer click completes, the arrow changes expression and a ring appears at the click location.

Turn on **Custom sensitivity** to adjust blink detection, head movements and pointer speed in separate cards. Each group under **Advanced thresholds** expands on its own. **Live data** shows the latest detected gesture and threshold readings while FaceControl is running. The language button at the top of **Settings** switches the home screen and settings between English and Chinese.

---

## Quick start

1. Download the signed APK from [GitHub Releases](https://github.com/Luyuyuyui/face_control_phones/releases/latest) and install it on an ARM Android 8.0+ device. To build from source, open this project in Android Studio and sync Gradle.
2. Open FaceControl, grant camera access and enable **FaceControl Service** in Android Accessibility settings. Return to the app.
3. Tap **Start control**, then use facial gestures or **Show pointer**. Tap **Stop control** to finish.

You can install a newer official APK over an older official version and keep your settings. Android requires uninstalling a differently signed debug build before switching to the official APK. Uninstalling clears that build’s local gesture settings.

---

## 📁 Project Structure

```
app/
└── src/main/
    ├── java/org/npu/face_control/
    │   ├── MainActivity.kt                     # Compose UI + permission management
    │   ├── FaceAnalyzer.kt                     # MediaPipe face analysis engine (core algorithm)
    │   ├── FaceMath.kt                         # Pure math utilities (EAR, distance)
    │   ├── HeadTurnDetector.kt                 # Head-turn confirmation and repeat prevention
    │   ├── GestureSequenceMatcher.kt           # Matches ordered gesture sequences
    │   ├── FaceControlForegroundService.kt     # Foreground service + CameraX pipeline + gesture dispatch
    │   ├── FaceAccessibilityService.kt        # Gesture execution + interactive-element detection
    │   ├── CursorOverlayView.kt                # Pointer overlay and click feedback
    │   ├── config/                             # Saved gesture mappings and sensitivity
    │   └── ui/                                 # Compose home screen, settings and themes
    ├── res/                                   # English and Chinese strings, icons and Android XML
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

Head direction is derived from the nose position relative to face width and height. A horizontal turn must stay beyond its threshold for about 65 ms. To repeat a turn in the same direction, return near center for about 90 ms. This prevents repeated swipes when a reading wavers around the threshold. Pointer movement uses its own thresholds.

### Mouth Open / Close

Uses MAR (Mouth Aspect Ratio). The mouth is considered open when the ratio between lip distance and mouth width exceeds a threshold.

---

## 🤝 Contributing

Pull requests and suggestions are welcome! Feel free to open an issue to discuss new features or improvements.

---

## 📄 License

This project is open source and available for learning and research purposes.
