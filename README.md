# Framed — AI-Guided Photography App

A native Android photography app built with **Kotlin**, **Jetpack Compose**, and **CameraX** that helps users compose better shots with real-time framing guidance and exports photos with aesthetic film presets and camera-spec borders.

---

## ✨ Features

### 🎯 Guided Camera Viewfinder (Screen 1)
- **Composition Overlay**: Toggleable 3×3 rule-of-thirds grid + horizon level indicator (accelerometer/gyroscope fusion)
- **Smart Subject Detection**: Tap to lock onto subjects — ML Kit Object Detection draws animated bounding boxes with labels
- **Real-Time Coaching**: Directional nudges (*"Move phone up"*, *"Tilt slightly left"*) → *"Framing your shot…"* with auto-zoom → *"Beautiful light, stay there"* when aligned
- **Zoom Presets**: Smooth animated pills (0.5×, 1×, 2×, 5×) mapped to camera's optical/digital zoom range
- **Minimalist HUD**: Dark-first camera UI with haptic shutter button

### 🎨 Post-Capture Styling Studio (Screen 2)
- **5 Color Presets** (live thumbnails):
  - `Original` — unprocessed
  - `Clean` — crisp contrast, balanced highlights
  - `Harbor` — cool coastal blues, soft shadows
  - `Dusk` — warm golden-hour tones, rich saturation
  - `Relic` — vintage film fade, subtle grain
- **5 Frame Styles**:
  - `None` — full-bleed
  - `White` — classic gallery border
  - `Paper` — textured archival matte
  - `Specs` — Polaroid-style bottom margin with EXIF (device, focal length, aperture, shutter, ISO)
  - `Date` — minimalist film timestamp
- **High-Res Export**: Renders preset + frame + EXIF at full resolution via `MediaStore`, no quality loss

---

## 🛠 Tech Stack

| Layer | Technology |
|-------|------------|
| Language | Kotlin 2.0 |
| UI | Jetpack Compose (Material 3), Compose BOM 2024.06 |
| Camera | CameraX 1.4 (Preview, ImageCapture, ImageAnalysis, VideoCapture) |
| ML/AI | Google ML Kit Object Detection (custom) + Image Labeling (custom) |
| Sensors | Accelerometer + Gyroscope fusion (complementary filter) |
| EXIF | AndroidX ExifInterface 1.3.6 |
| Image Processing | Android Canvas/Bitmap + ColorMatrix (LUTs), custom grain/vignette |
| Async | Kotlin Coroutines + Flow + Channels |
| DI/State | ViewModel + StateFlow |
| Image Loading | Coil 2.5 |
| Serialization | Kotlinx Serialization (for preset configs) |

---

## 📁 Project Structure

```
Framed/
├── app/
│   ├── src/main/
│   │   ├── java/com/framed/photography/
│   │   │   ├── FramedApplication.kt          # CameraX config
│   │   │   ├── MainActivity.kt               # Navigation (Camera ↔ Editor)
│   │   │   ├── model/
│   │   │   │   └── Presets.kt                # ColorPreset, FrameStyle, ZoomPreset, ExifData, CoachingPrompt
│   │   │   ├── camera/
│   │   │   │   ├── CameraViewModel.kt        # CameraX lifecycle, zoom, capture, focus
│   │   │   │   └── CameraScreen.kt           # Compose UI: preview, overlays, controls
│   │   │   ├── editor/
│   │   │   │   ├── EditorViewModel.kt        # Processing pipeline, preview, export
│   │   │   │   └── EditorScreen.kt           # Compose UI: carousels, intensity, actions
│   │   │   ├── analyzer/
│   │   │   │   └── FramingAnalyzer.kt        # ImageAnalysis.Analyzer: ML Kit + coaching logic
│   │   │   └── util/
│   │   │       ├── ExifExtractor.kt          # EXIF parsing from MediaStore Uri
│   │   │       ├── ImageProcessor.kt         # High-res preset/frame/EXIF rendering + MediaStore save
│   │   │       └── HorizonSensor.kt          # Sensor fusion for horizon level
│   │   ├── res/
│   │   │   ├── values/strings.xml, colors.xml, themes.xml
│   │   │   └── xml/file_paths.xml, backup_rules.xml
│   │   └── AndroidManifest.xml
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── README.md
```

---

## 🚀 Getting Started

### Prerequisites
- Android Studio **Ladybug | 2024.2.1** or later
- JDK 17+
- Android SDK **API 34** (compileSdk), **minSdk 24**
- Physical device recommended (CameraX + ML Kit need camera hardware)

### Build & Run

```bash
# Clone / open project
cd Framed

# Copy local.properties template and set your SDK path
cp local.properties.example local.properties
# Edit local.properties: sdk.dir=/path/to/Android/Sdk

# Build debug APK
./gradlew assembleDebug

# Install to connected device
./gradlew installDebug
```

### Permissions Required
On first launch, grant:
- **Camera** — for preview & capture
- **Photos/Media** — for saving to gallery (MediaStore)

---

## 🎮 Usage

1. **Launch** → Camera viewfinder opens (dark UI, full-bleed)
2. **Compose**:
   - Toggle **Grid** (rule of thirds) / **Level** (horizon) from top bar
   - Tap subject to **lock** — bounding box appears with label
   - Follow coaching pills: *"Move phone up"* → *"Tilt slightly left"* → *"Beautiful light, stay there"*
   - Adjust zoom via pills (0.5× / 1× / 2× / 5×) or pinch
3. **Capture** → Press shutter (haptic feedback)
4. **Style** → Editor opens instantly:
   - Swipe **Presets** carousel (live preview)
   - Swipe **Frames** carousel (live preview)
   - Adjust **Intensity** slider (for non-Original presets)
5. **Export** → **Save to Gallery** (Pictures/Framed/) or **Share**

---

## 🧠 Architecture Highlights

### CameraViewModel
- Encapsulates **CameraX binding lifecycle** (Preview, ImageCapture, VideoCapture)
- Manages **zoom state** via `CameraControl` + `CameraInfo.zoomState` Flow
- Maps **logical zoom presets** (0.5×, 1×, 2×, 5×) to physical zoom ratios dynamically
- Handles **tap-to-focus** via `MeteringPointFactory`

### FramingAnalyzer (`ImageAnalysis.Analyzer`)
- Runs on **background executor** (single-threaded)
- **ML Kit Object Detection** (STREAM_MODE, classification enabled) → subjects, objects
- **ML Kit Image Labeling** (custom) → scene context (sky, horizon, architecture)
- **Coaching State Machine**:
  - `IDLE` → tap to select subject
  - `FRAMING` → directional nudges toward rule-of-thirds intersections
  - `ALIGNED` → *"Beautiful light, stay there"*
  - Optional `autoZoomTarget` suggestion when subject too small/large
- Throttled prompt updates (every 5 frames) for stability

### ImageProcessor (High-Res Export)
- **Two-pass pipeline**: Color LUT → Frame/EXIF overlay
- **ColorMatrix** for LUTs (contrast, saturation, temperature, tint, highlights, shadows)
- **Procedural grain** (per-pixel noise) + **radial vignette**
- **Frame rendering**: border + optional paper texture + EXIF text (device + specs) or date stamp
- **MediaStore** insertion with `IS_PENDING` for Android 10+, EXIF preservation
- Thumbnail generation (512px) for instant editor preview

### HorizonSensor
- **Sensor fusion**: Accelerometer (gravity) + Gyroscope (integration) via complementary filter (α=0.98)
- Outputs `roll`, `pitch`, `isLevel` (±2°), `levelConfidence` (0–1)
- Lifecycle-aware (start/stop with ViewModel)

---

## 🎨 Customization

### Add New Color Preset
Edit `Presets.kt` → `ColorPreset.ALL` list:

```kotlin
val MY_PRESET = ColorPreset(
    id = "my_preset",
    name = "My Look",
    description = "Custom description",
    lutParams = LutParams(
        contrast = 1.1f,
        saturation = 1.0f,
        temperature = 0.1f,
        grain = 0.05f,
        // ...
    ),
    thumbnailAccent = 0xFFHEXCOLOR
)
```

### Add New Frame Style
Edit `Presets.kt` → `FrameStyle.ALL` list:

```kotlin
val MY_FRAME = FrameStyle(
    id = "my_frame",
    name = "My Frame",
    description = "Custom frame",
    borderRatio = 0.07f,
    bottomMarginRatio = 0.12f,
    showsExif = true,
    backgroundColor = 0xFFFFFFFF,
    textColor = 0xFF1A1A1A
)
```

---

## 📦 Dependencies (Key)

```kotlin
// CameraX
implementation("androidx.camera:camera-core:1.4.0-alpha02")
implementation("androidx.camera:camera-view:1.4.0-alpha02")

// ML Kit
implementation("com.google.mlkit:object-detection-custom:17.0.1")
implementation("com.google.mlkit:image-labeling-custom:17.0.0")

// EXIF
implementation("androidx.exifinterface:exifinterface:1.3.6")

// Compose BOM
val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
implementation(composeBom)
implementation("androidx.compose.material3:material3")

// Coil
implementation("io.coil-kt:coil-compose:2.5.0")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

// Serialization
implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
```

---

## 🔧 Known Limitations / TODOs

- [ ] **Custom TFLite model** for better horizon/subject detection (currently uses ML Kit base models)
- [ ] **RAW/DNG capture** support via CameraX Extensions
- [ ] **Video recording** with preset preview (currently photo-only)
- [ ] **Preset import/export** (.cube LUT files)
- [ ] **Batch export** multiple frames/presets at once
- [ ] **Cloud sync** for presets/frames across devices
- [ ] **Accessibility** improvements (TalkBack labels for coaching pills)

---

## 📄 License

MIT License — feel free to use, modify, distribute.

---

## 🙏 Credits

- **CameraX** team for excellent camera abstraction
- **Google ML Kit** for on-device vision
- **Jetpack Compose** team for modern UI toolkit
- **Coil** for image loading
- Inspiration: Halide, Spectre, VSCO, Darkroom

---

**Built with ❤️ for photographers who want AI guidance without the bloat.**