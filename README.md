# AI Privacy Shield — Android Prototype

Protects private photos from screenshots, screen recording, and (as a best-effort
deterrent) from being re-photographed by a second phone pointed at the screen.

---

## 1. Technical feasibility — what Android can and cannot guarantee

| Threat | Can Android reliably stop it? | How |
|---|---|---|
| Screenshot inside this app | **Yes, guaranteed by the OS** | `WindowManager.LayoutParams.FLAG_SECURE` blacks out the window in any screenshot and in the recent-apps thumbnail |
| Screen recording / screen mirroring / casting inside this app | **Yes, guaranteed by the OS** | Same `FLAG_SECURE` flag also blocks `MediaProjection`-based recording and wireless casting of that window |
| Another physical phone photographing the screen | **No — impossible to guarantee** | There is no API on Android (or any mobile OS) that can detect or block a *separate, independent device's* camera. This is a physical-world limitation, not a software gap. |

Because of that last row, this prototype does **not** claim to prevent a second
phone from taking a photo. Instead it does the only thing that's actually
possible: **watch the environment with the device's own camera, try to spot a
phone/camera pointed at the screen using on-device computer vision, and hide
the content within a fraction of a second of detecting it.** This reduces the
exposure window; it does not eliminate the risk. That tradeoff is stated
explicitly in the Settings screen and should be stated explicitly in your
pitch too — judges will trust the project more for being upfront about it,
not less.

---

## 2. Architecture

```
AIPrivacyShield/
├── app/
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── assets/
│   │   │   ├── labels.txt              # COCO class names (includes "cell phone")
│   │   │   └── model.tflite            # YOU ADD THIS — see section 3
│   │   ├── java/com/aiprivacyshield/app/
│   │   │   ├── MainActivity.kt          # Nav host + camera permission gate
│   │   │   ├── viewmodel/
│   │   │   │   └── PrivacyViewModel.kt  # Single source of truth for app state
│   │   │   ├── camera/
│   │   │   │   ├── CameraThreatDetector.kt  # CameraX analyzer + TFLite inference
│   │   │   │   └── DetectionResult.kt       # Detection / ThreatState data classes
│   │   │   └── ui/
│   │   │       ├── HomeScreen.kt
│   │   │       ├── ProtectedViewerScreen.kt # FLAG_SECURE + live monitoring
│   │   │       ├── SettingsScreen.kt
│   │   │       ├── DemoScreen.kt
│   │   │       └── components/ThreatOverlay.kt
│   │   └── res/values/strings.xml
│   └── build.gradle.kts
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

**Data flow:** `HomeScreen` (pick photo) → `PrivacyViewModel` (holds the
`content://` Uri, never a copy of the bytes) → `ProtectedViewerScreen`, which
sets `FLAG_SECURE` on the window and binds a `CameraX` `ImageAnalysis` use
case to `CameraThreatDetector`. Each frame is converted to a `Bitmap` in
memory, run through a local TFLite interpreter, and immediately discarded.
When a `cell phone` detection crosses the confidence threshold for 2
consecutive frames, `ThreatState.isThreatDetected = true` propagates back
into the ViewModel and `ThreatOverlay` blacks out the image + shows the
warning + triggers a vibration. Everything happens on-device; there is no
network client anywhere in this code.

---

## 3. Getting the on-device model

The detector is written for a **YOLOv8n (or YOLOv5n) model trained on COCO**,
exported to TFLite. COCO already includes a `cell phone` class (index 67 in
the standard 80-class list bundled in `assets/labels.txt`), so **no custom
training is required** — you just need the exported weights file.

Fastest path (on your own machine, not inside this repo):

```bash
pip install ultralytics
python3 -c "
from ultralytics import YOLO
model = YOLO('yolov8n.pt')
model.export(format='tflite', imgsz=320)
"
# produces yolov8n_saved_model/yolov8n_float32.tflite
```

Rename the exported file to `model.tflite` and copy it into
`app/src/main/assets/model.tflite`.

**Until you add this file, the app is not broken** — `CameraThreatDetector`
detects the missing model at startup and automatically runs in `DEMO_MODE`,
where the Demo screen's "Simulate Camera Threat" / "Clear Threat" buttons
drive the exact same overlay/warning/vibration pipeline. This means you can
fully build, run, and demo the app before wiring up a real model, then drop
the model in later without touching any UI code.

---

## 4. Build & run

Prerequisites: Android Studio (Koala or newer), a device or emulator running
API 26+, JDK 17.

```bash
# From the project root:
./gradlew assembleDebug          # build only
./gradlew installDebug           # build + install on connected device/emulator
```

Or just open the `AIPrivacyShield/` folder in Android Studio and press Run.
On first launch, grant the camera permission when prompted — it's required
for the threat-detection feature (explained on-screen and in Settings).

---

## 5. Demo script (for a pitch / evaluation)

1. Launch the app, grant camera permission.
2. Tap **Select Photo**, choose any image from the gallery.
3. Tap **Protect Photo** — you're now in the protected viewer. Try taking a
   screenshot: it will come out black (or the OS will block it entirely,
   depending on Android version) because of `FLAG_SECURE`.
4. Go back, tap **Open Demo Mode** instead of the real viewer if you want a
   guaranteed-reliable demo independent of lighting/model accuracy.
5. Tap **Simulate Camera Threat** → content blacks out instantly, "Privacy
   Threat Detected" appears, phone vibrates.
6. Tap **Clear Threat** → content is restored immediately.
7. If you've wired up a real `model.tflite`, you can instead do this live in
   the real **Protected Photo Viewer**: have a second phone approach the
   screen — the front camera should detect it and trigger the same overlay
   without you touching a button.

---

## 6. Privacy-first design choices

- Camera frames are decoded to an in-memory `Bitmap`, run through the local
  TFLite interpreter, and never written to disk.
- No network permission is requested anywhere in the manifest that would let
  the app send data off-device even if the code changed.
- Only `READ_MEDIA_IMAGES` is requested for photo selection — no broad
  filesystem access.
- The Settings screen states in plain language exactly what each permission
  is for and what does *not* happen with your data.

---

## 7. Limitations (be upfront about these)

- **Cannot physically stop a second, independent phone from taking a photo.**
  No mobile OS can. This app detects and reacts, it does not prevent.
- Detection accuracy depends on the bundled model, lighting, distance, and
  camera angle. A fast "snap and pull back" can still capture a frame before
  the overlay engages — this is an inherent limitation of a reactive system,
  not a bug.
- `FLAG_SECURE` blocks the OS's own screenshot/recording APIs, but cannot
  stop content from being visible to anyone standing near the screen (this
  is a hardware/display problem, not a software one).
- Front-camera monitoring drains battery faster and requires the screen
  (and therefore the camera) to be actively facing outward — it is designed
  for "someone is looking over your shoulder" scenarios, not for a locked
  or backgrounded phone.

## 8. Future improvements

- Fine-tune a small detector specifically on "phone pointed at a screen"
  imagery for higher precision than a generic COCO model.
- Add a brief on-screen countdown/blur transition instead of an instant hard
  cut, to reduce false-positive jarring while keeping the black-out fast.
- Support burst-detection heuristics (e.g., combine object detection with a
  brightness/flash spike) to catch camera flashes too.
- Add an audit log (local-only) of protection sessions and threat events for
  the user's own review.
- Extend `FLAG_SECURE` protection to a full "Private Gallery" of multiple
  photos rather than one photo at a time.
