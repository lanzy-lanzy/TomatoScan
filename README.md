# TomatoScan

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![TensorFlow Lite](https://img.shields.io/badge/TensorFlow%20Lite-2.14.0-FF6F00?logo=tensorflow&logoColor=white)](https://www.tensorflow.org/lite)
[![Min SDK](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-35-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)

## Overview

**TomatoScan** is an offline-capable Kotlin Android application built with **Jetpack Compose** for detecting and classifying tomato leaf diseases directly from a smartphone camera or image gallery. It pairs a single-pass on-device **YOLOv11 TensorFlow Lite** model (`best_float32.tflite`) with optional **Google Gemini AI** (`gemini-2.5-pro`) validation and structured diagnostic report generation, backed by local **Room SQLite** persistence and perceptual-hash result caching.

---

## Problem Statement

Smallholder farmers and home growers often struggle to identify foliar tomato diseases early enough to prevent crop loss. Visual symptoms of fungal, bacterial, and viral infections (such as Early Blight, Late Blight, Septoria Leaf Spot, Bacterial Spot, and Tomato Mosaic Virus) can appear similar to untrained eyes, while field environments frequently lack reliable internet connectivity for cloud-only diagnostic tools.

---

## Objectives

1. Provide fast, offline-first tomato leaf detection and 6-class disease classification on Android devices (API 24+).
2. Enrich on-device ML predictions with human-readable symptoms and management recommendations via optional Gemini AI integration, with automatic offline fallback.
3. Guarantee consistent results on repeated scans using perceptual image hashing and local TTL/LRU caching.
4. Track crop health over time through local scan history, visual analytics, and SQLite database export.
5. Support local accessibility through **English**, **Filipino (Tagalog)**, and **Cebuano** localization plus `TextToSpeech` audio readout.

---

## Features

- **On-Device YOLOv11 Detection & 6-Class Classification**: Detects tomato leaves, applies Non-Maximum Suppression (`IoU = 0.45`), crops the leaf region, and classifies across 6 conditions in a single TFLite inference pass:
  - `0`: **Bacterial Spot** (*Xanthomonas*)
  - `1`: **Early Blight** (*Alternaria solani*)
  - `2`: **Late Blight** (*Phytophthora infestans*)
  - `3`: **Septoria Leaf Spot** (*Septoria lycopersici*)
  - `4`: **Tomato Mosaic Virus** (TMV)
  - `5`: **Healthy**
- **Optional Gemini AI Validation & Diagnostic Reports**: Pre-validates tomato foliage (user-toggleable in Settings), cross-checks YOLO predictions, and generates concise 3–5 sentence formal `DiagnosticReport` summaries with automatic offline fallback.
- **Image Quality Gate & Perceptual-Hash Caching**: Rejects blurry, dark, or low-resolution images before inference (`ImageQualityValidator`) and caches reports in Room (`result_cache`) using 8×8 DCT perceptual hashing (`PerceptualHash`).
- **Jetpack Compose UI**: Edge-to-edge Material 3 design with a custom floating `LiquidGlassBottomBar`, CameraX live capture, Gallery picker, Dashboard with Disease Field Guide, Scan History, Analytics charts (`MPAndroidChart`), and Settings.
- **Localization, Theming & Accessibility**: English, Filipino (`values-tl`), and Cebuano (`values-ceb`) strings; System/Light/Dark themes; and `TextToSpeech` readout on scan completion.
- **Database Export**: Exports the local `tomato_scan_database` SQLite file directly to the device's `Downloads` folder via `MediaStore`.

---

## Technology Stack

| Category | Verified Technologies |
| :--- | :--- |
| **Language & Build** | Kotlin `2.0.21`, Android Gradle Plugin `8.13.0`, Gradle `8.13` (JDK 17), JVM Target `11` |
| **UI & Navigation** | Jetpack Compose (BOM `2025.06.00`), Material 3 & Material Icons Extended, Navigation Compose `2.7.7` |
| **Architecture & Concurrency** | Layered MVVM, `AndroidViewModel`, `StateFlow`, Kotlin Coroutines `1.7.3` |
| **On-Device ML** | TensorFlow Lite `2.14.0`, TensorFlow Lite Support `0.4.4` (CPU 4-thread execution), YOLOv11 (`best_float32.tflite`, 640×640 float32) |
| **Cloud Generative AI** | Google Generative AI Android SDK (`com.google.ai.client.generativeai:generativeai:0.3.0`, `gemini-2.5-pro`) |
| **Camera, Media & Charts** | CameraX `1.3.4`, Coil Compose `2.6.0`, Android `TextToSpeech`, MPAndroidChart `v3.1.0` |
| **Local Persistence** | Room `2.6.1` (SQLite v3 with explicit migrations), `SharedPreferences`, Internal File Storage |
| **Testing** | JUnit `4.13.2`, Robolectric `4.11.1`, AndroidX JUnit `1.2.1`, Espresso `3.6.1`, Compose UI Test |

---

## Application Architecture

TomatoScan follows a single-module **Layered MVVM + Repository & Pipeline** architecture separating Jetpack Compose screens, ViewModels, the `AnalysisPipeline`, on-device TFLite inference, and local/remote data sources.

```mermaid
flowchart TB
    UI["Jetpack Compose UI\n(Dashboard • Analysis • History • Analytics • Settings)"]
    VM["ViewModels (StateFlow)\nTomatoScanViewModel • UserViewModel"]
    Pipe["AnalysisPipelineImpl\nQuality Gate -> Cache -> YOLO -> Optional Gemini"]
    YOLO["YoloLeafDetector\n(best_float32.tflite, 640x640)"]
    Gem["GeminiApi\n(gemini-2.5-pro, optional)"]
    Repo["HistoryRepository & ResultCacheImpl"]
    Room[("Room SQLite DB v3\nanalysis_results • result_cache")]

    UI --> VM
    VM --> Pipe
    VM --> Repo
    Pipe --> YOLO
    Pipe -. "Online & API key set" .-> Gem
    Pipe --> Repo
    Repo --> Room
```

For full architectural diagrams, data-flow sequences, and design trade-offs, see:
- [System Overview](docs/architecture/system-overview.md)
- [Application Architecture](docs/architecture/application-architecture.md)
- [Component Overview](docs/architecture/component-overview.md)
- [Data Flow](docs/architecture/data-flow.md)
- [Design Decisions](docs/architecture/design-decisions.md)

---

## Project Structure

```text
TomatoScan/
├── app/
│   ├── build.gradle.kts                     # Dependencies, SDK config, BuildConfig fields
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml          # Permissions, MainActivity, FileProvider
│       │   ├── assets/best_float32.tflite   # On-device YOLOv11 6-class model (640x640)
│       │   ├── java/com/ml/tomatoscan/
│       │   │   ├── analysis/                # AnalysisPipeline, AnalysisPipelineImpl, ErrorHandler
│       │   │   ├── config/                  # ModelConfig, GeminiConfig, CacheConfig
│       │   │   ├── data/                    # Room DB, DAOs, Entities, Converters, Repositories, GeminiApi
│       │   │   ├── ml/                      # YoloLeafDetector, DetectionResult, ClassificationResult
│       │   │   ├── models/                  # DiseaseClass, DiagnosticReport, ScanResult, AnalysisError
│       │   │   ├── ui/                      # Compose screens, LiquidGlassBottomBar, theme, navigation
│       │   │   ├── utils/                   # ImageQualityValidator, ImagePreprocessor, PerceptualHash, Monitors
│       │   │   └── viewmodels/              # TomatoScanViewModel, UserViewModel & Factories
│       │   └── res/                         # Drawables, XML configs, EN / TL / CEB string resources
│       ├── test/                            # JVM unit tests (JUnit 4 + Robolectric)
│       └── androidTest/                     # Instrumented IntegrationTestSuite
├── docs/
│   ├── architecture/                        # System, architecture, component, data-flow & decision docs
│   ├── api/                                 # Gemini API integration & fallback behavior
│   ├── database/                            # Room schema, ER diagram & migration docs
│   ├── development/                         # Installation & build instructions
│   ├── security/                            # Android security & credential audit
│   ├── testing/                             # Verified testing report
│   ├── screenshots/                         # Screenshot directory & guide
│   ├── TECHNICAL_EVALUATION.md              # Portfolio technical evaluation report
│   └── DEVELOPER_CONTRIBUTIONS.md           # Verified developer & AI-assisted contributions
└── *.ipynb                                  # Google Colab YOLOv11 training notebooks
```

---

## Screenshots

> Add device or emulator screenshots to [`docs/screenshots/`](docs/screenshots/README.md) using the paths below.

| Dashboard | Analysis & Diagnosis | Scan History | Crop Analytics |
| :---: | :---: | :---: | :---: |
| `docs/screenshots/dashboard.png` | `docs/screenshots/analysis.png` | `docs/screenshots/history.png` | `docs/screenshots/analytics.png` |

---

## Installation

1. Install **Android Studio** (Ladybug or newer), **JDK 17**, and **Android SDK 35**.
2. Clone the repository and open it in Android Studio.
3. Configure `local.properties` in the project root (ignored by Git):
   ```properties
   sdk.dir=YOUR_ANDROID_SDK_PATH
   gemini.api.key=YOUR_GEMINI_API_KEY
   enable.gemini=true
   enable.caching=true
   ```
4. Ensure Gradle JDK in Android Studio is set to **JDK 17** and sync the project.

See [docs/development/installation.md](docs/development/installation.md) for complete setup details.

---

## Build Instructions

Set `JAVA_HOME` to JDK 17, then build the debug APK:

```bash
# Windows (PowerShell / CMD)
.\gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

See [docs/development/build-instructions.md](docs/development/build-instructions.md) for release builds, Lint, and test commands.

---

## Data Management

- **Room SQLite (`TomatoScanDatabase`, v3)**: Persists `analysis_results` (scan history, compressed JPEG blobs, serialized `DiagnosticReport`) and `result_cache` (perceptual-hash cache with 7-day TTL and 100-entry LRU eviction) with explicit `MIGRATION_1_2` and `MIGRATION_2_3`.
- **Internal Storage (`ImageStorageHelper`)**: Stores JPEG copies under `filesDir/analysis_images/` for consistent Coil thumbnail loading.
- **Preferences (`SharedPreferences`)**: Persists user name, theme mode, locale, and Gemini pre-validation toggle under `user_prefs`.

See [docs/database/data-storage-design.md](docs/database/data-storage-design.md) for the ER diagram and schema details.

---

## API Integration

When online and configured with `gemini.api.key`, `GeminiApi` calls **Google Gemini (`gemini-2.5-pro`)** using deterministic parameters (`temperature = 0.0`, `topK = 1`, `topP = 0.1`) for optional tomato-leaf pre-validation, classification cross-checking, and structured diagnostic report generation. All Gemini calls degrade gracefully to on-device YOLOv11 results when offline or on error.

See [docs/api/api-integration.md](docs/api/api-integration.md) for the full request-response sequence.

---

## Testing

- **Debug Build (`:app:assembleDebug`)**: Verified **PASS**.
- **JVM Unit Tests (`:app:testDebugUnitTest`)**: Verified **8/8 PASS** (`ExampleUnitTest`: 1, `ImagePreprocessorTest` with Robolectric: 7).
- **Instrumented Test Compilation (`:app:compileDebugAndroidTestKotlin`)**: Verified **PASS**.
- **On-Device Instrumented Tests (`:app:connectedDebugAndroidTest`)**: Not executed in this environment (no Android device or emulator connected).

See [docs/testing/testing-report.md](docs/testing/testing-report.md) for full details and coverage gaps.

---

## Security Considerations

- No hardcoded Gemini API keys exist in Kotlin source files (`local.properties` is excluded by `.gitignore`).
- `FileProvider` is non-exported and restricted to `cache-path`; no WebViews are used.
- **Known Security Considerations**: `BuildConfig.GEMINI_API_KEY` is embedded in client APKs (a backend proxy or Firebase App Check is recommended for production), `app/google-services.json` is currently tracked in Git, and release R8 minification/signing is not yet configured.

See [docs/security/security-overview.md](docs/security/security-overview.md) for the complete security audit and remediation recommendations.

---

## Technical Challenges

1. **Android 9+ Hardware Bitmap Crash**: Solved `Bitmap.Config.HARDWARE` pixel-access `IllegalStateException` by enforcing `ImageDecoder.ALLOCATOR_SOFTWARE` and software `ARGB_8888` copies before TFLite tensor conversion.
2. **Double Inference Overhead**: Diagnosed and eliminated a duplicate `detectLeaves()` call in `AnalysisPipelineImpl`, halving on-device YOLOv11 inference time per scan.
3. **High-Resolution CameraX Memory Pressure**: Mitigated OOM risks by resizing images before compression/storage and releasing intermediate bitmaps and TFLite interpreters (`ViewModel.onCleared()`).
4. **History Thumbnail Image Mixing**: Prevented Coil cache collisions across scan history cards using deterministic per-scan `memoryCacheKey` / `diskCacheKey` values and a custom `DatabaseImageFetcher`.
5. **Non-Deterministic Repeated Diagnoses**: Addressed LLM phrasing variance using deterministic Gemini sampling combined with 8×8 DCT perceptual-hash caching in Room.

---

## Known Limitations

- **Single-Module & Manual DI**: Uses manual `ViewModelProvider.Factory` wiring rather than Hilt/Dagger.
- **Legacy Prototype Files**: Contains unused early screens (`ui/auth/`, `Profile.kt`, `UploadImage.kt`, `CaptureImageScreen.kt`) and deprecated stubs (`TFLiteDiseaseClassifier.kt`, `FirebaseData.kt`, `AnalysisCache.kt`) retained for compatibility.
- **Duplicate Model Asset**: `app/src/main/assets/models/best_float32v1.tflite` (~10.6 MB) duplicates `assets/best_float32.tflite`, increasing APK size.
- **Limited Automated Coverage**: No ViewModel or Compose UI unit tests yet; `connectedDebugAndroidTest` requires a connected device/emulator.
- **Legacy Gemini SDK**: Uses `com.google.ai.client.generativeai:generativeai:0.3.0`; `GeminiConfig` retry/timeout constants are not yet wired into explicit coroutine retry wrappers.

---

## Developer Contributions

Developed by the repository owner (`lanzy` / `lanzy-lanzy`) with AI-assisted development support for architecture iteration, debugging, and documentation. See [docs/DEVELOPER_CONTRIBUTIONS.md](docs/DEVELOPER_CONTRIBUTIONS.md) and [docs/TECHNICAL_EVALUATION.md](docs/TECHNICAL_EVALUATION.md) for a transparent breakdown of verified contributions and engineering assessment.
