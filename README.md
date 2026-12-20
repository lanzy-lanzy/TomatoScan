# TomatoScan

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![TensorFlow Lite](https://img.shields.io/badge/TensorFlow%20Lite-2.14.0-FF6F00?logo=tensorflow&logoColor=white)](https://www.tensorflow.org/lite)
[![Min SDK](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Target SDK](https://img.shields.io/badge/Target%20SDK-35-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)

## Overview

**TomatoScan** is an offline-capable Kotlin Android application built with **Jetpack Compose** for detecting and classifying tomato leaf diseases directly from a smartphone camera or image gallery. It pairs on-device **YOLO11s leaf detection and EfficientNetV2B0 classification** with optional **Google Gemini AI** (`gemini-2.5-pro`) validation and structured diagnostic report generation, backed by local **Room SQLite** persistence and model-versioned exact-image result caching.

---

## Scanning a leaf

Use the camera or gallery, check the preview and tap a leaf to choose it when several are visible. Leave the photo unmarked for automatic selection. Check the outlined region before acting on the result. If the app cannot find the leaf, move closer, use diffuse daylight and keep the leaf in focus. Scores describe model confidence, not the amount of tissue affected.

See the [full run evaluation](docs/full-20261219-224050/README.md) for detection, classification and combined results, including missed leaves. The [training notebook](TomatoScan_YOLO11s_EfficientNetV2B0_Colab.ipynb) groups augmented classifier images by source for future splits.

## Problem Statement

Smallholder farmers and home growers often struggle to identify foliar tomato diseases early enough to prevent crop loss. Visual symptoms of fungal, bacterial, and viral infections (such as Early Blight, Late Blight, Septoria Leaf Spot, Bacterial Spot, and Tomato Mosaic Virus) can appear similar to untrained eyes, while field environments frequently lack reliable internet connectivity for cloud-only diagnostic tools.

---

## Objectives

1. Provide fast, offline-first tomato leaf detection and 10-class leaf classification on Android devices (API 24+).
2. Enrich on-device ML predictions with human-readable symptoms and management recommendations via optional Gemini AI integration, with automatic offline fallback.
3. Guarantee consistent results on repeated scans using decoded pixel equality and local TTL/LRU caching.
4. Track crop health over time through local scan history, visual analytics, and SQLite database export.
5. Support local accessibility through **English**, **Filipino (Tagalog)**, and **Cebuano** localization plus `TextToSpeech` audio readout.

---

## Technical Documentation (Evaluator Guide)

For a complete technical evaluation of TomatoScan's architecture, development process, testing evidence, and system constraints, see:

- **[System Architecture & Diagrams (`ARCHITECTURE.md`)](ARCHITECTURE.md)** — High-level system architecture, end-to-end data flow, AI provider fallback & recovery flow, security trust boundaries, and component matrix (Mermaid).
- **[Development Methodology (`DEVELOPMENT_METHODOLOGY.md`)](DEVELOPMENT_METHODOLOGY.md)** — Verified iterative/feature-driven engineering practices, Git history evidence, security practices, and recommended future improvements.
- **[Testing Strategy & Results (`TESTING_STRATEGY.md`)](TESTING_STRATEGY.md)** — Unit, integration, security, and fallback testing coverage with actual verified test execution results (28/28 JVM unit tests passing) and documented limitations.
- **[System Constraints (`SYSTEM_CONSTRAINTS.md`)](SYSTEM_CONSTRAINTS.md)** — Hardware, network, software, security, and performance constraints.
- **[Additional Portfolio Docs (`docs/`)](docs/TECHNICAL_EVALUATION.md)** — Detailed [security audit](docs/security/security-overview.md), [database design](docs/database/data-storage-design.md), [API integration](docs/api/api-integration.md), and [developer contributions](docs/DEVELOPER_CONTRIBUTIONS.md).

---

## Features

- **On-device detection and classification** use two Float32 TFLite models in `app/src/main/assets/`.
  - `tomatoscan_yolo11s_leaf_float32.tflite` detects leaves at 640×640. The detector uses a 60% threshold and adds 10% padding. Tap the leaf on the preview to select the highest-scoring box containing that point. Automatic scans use the highest-scoring box in the photo.
  - `tomatoscan_efficientnetv2b0_float32.tflite` classifies the crop at 320×320. Preserve aspect ratio, center with black padding, and pass RGB values in [0, 255]. EfficientNetV2B0 handles scaling internally.
  - The [exported label order](app/src/androidTest/assets/classifier_labels.txt) covers bacterial spot, early blight, healthy, late blight, leaf mold, Septoria leaf spot, two-spotted spider mites, target spot, tomato mosaic virus, and tomato yellow leaf curl virus.
  - The classifier returns ten scores. Scores below 40% prompt a retake. End-to-end performance on phone photos also depends on leaf detection and cropping.
- **Simplified Gemini AI + On-Device TFLite Offline Fallback**: Automatically enables **Google Gemini (`gemini-2.5-pro`)** when a valid, non-empty API key is saved in **Settings** (encrypted at rest via **Android Keystore AES-256-GCM** — no redundant "Enable Gemini" toggle and no API keys embedded in compiled APKs). Automatically falls back to on-device **EfficientNetV2B0 TFLite + `DiseaseKnowledgeBase`** when offline or transiently unreachable, and auto-recovers to Gemini when connectivity returns. Auth/security errors are surfaced transparently and never masked as connectivity failures.
- **Image Quality Gate & Exact-Image Caching**: Checks exposure, resolution, contrast and sharpness before inference (`ImageQualityValidator`) and caches reports in Room (`result_cache`) using SHA-256 of the upright pixels and both model versions. Targeted scans bypass this cache.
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
| **On-Device ML** | LiteRT `1.0.1`, TensorFlow Lite Support `0.4.4` (CPU 4-thread execution), YOLO11s and EfficientNetV2B0 |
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
    Pipe["AnalysisPipelineImpl\nQuality Gate -> Cache -> YOLO -> EfficientNetV2B0 -> Optional Gemini"]
    YOLO["YoloLeafDetector\n(YOLO11s, 640x640)"]
    Gem["GeminiApi\n(gemini-2.5-pro, optional)"]
    Repo["HistoryRepository & ResultCacheImpl"]
    Room[("Room SQLite DB v3\nanalysis_results • result_cache")]

    UI --> VM
    VM --> Pipe
    VM --> Repo
    Pipe --> YOLO
    YOLO --> Classifier["TFLiteDiseaseClassifier (EfficientNetV2B0, 320x320)"]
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
│       │   ├── assets/                      # YOLO11s detector and EfficientNetV2B0 classifier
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
   enable.caching=true
   ```
   > **Security Note**: Gemini API keys are **never** embedded in `BuildConfig` or compiled into APKs. To enable Google Gemini, open **Settings → AI Providers & Security → Gemini API Key** inside the app; keys are encrypted locally using **Android Keystore (AES-256-GCM)**. Removing the key automatically disables Gemini.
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

- **Room SQLite (`TomatoScanDatabase`, v3)**: Persists `analysis_results` (scan history, compressed JPEG blobs, serialized `DiagnosticReport`) and `result_cache` (model-versioned exact-image cache with 7-day TTL and 100-entry LRU eviction) with explicit `MIGRATION_1_2` and `MIGRATION_2_3`.
- **Internal Storage (`ImageStorageHelper`)**: Stores JPEG copies under `filesDir/analysis_images/` for consistent Coil thumbnail loading.
- **Preferences (`SharedPreferences`)**: Persists user name, theme mode, locale, and Gemini pre-validation toggle under `user_prefs`.

See [docs/database/data-storage-design.md](docs/database/data-storage-design.md) for the ER diagram and schema details.

---

## API Integration & Offline TFLite Fallback

TomatoScan uses `AiProviderRouter` to manage diagnostic report generation across online and offline modes:

1. **Primary — Google Gemini (`gemini-2.5-pro`)**: Automatically enabled when a user-configured API key is stored in `SecureCredentialManager` and internet connectivity is available. Uses deterministic sampling (`temperature = 0.0`, `topK = 1`, `topP = 0.1`), explicit 25-second timeouts, and bounded exponential-backoff retries on transient errors only.
2. **Offline Fallback — On-Device EfficientNetV2B0 TFLite + `DiseaseKnowledgeBase`**: When offline, unconfigured, or when Gemini encounters a transient connectivity/timeout/5xx error, TomatoScan uses its bundled on-device **EfficientNetV2B0 TFLite** model (`tomatoscan_efficientnetv2b0_float32.tflite`) and `DiseaseKnowledgeBase` directly with zero extra model downloads or local LLM server overhead. Connectivity restoration automatically recovers back to Gemini. Authentication/security errors from Gemini are surfaced explicitly rather than disguised as offline failures.

See [ARCHITECTURE.md](ARCHITECTURE.md) and [docs/api/api-integration.md](docs/api/api-integration.md) for full routing and sequence details.

---

## Testing

- **Debug Build (`:app:assembleDebug`)**: Verified **PASS**.
- **JVM Unit Tests (`:app:testDebugUnitTest`)**: Verified **28/28 PASS** (`CredentialSecurityTest`: 7, `AiErrorClassifierTest`: 7, `AiProviderRouterTest`: 6, `ImagePreprocessorTest`: 7, `ExampleUnitTest`: 1).
- **Instrumented Test Compilation (`:app:compileDebugAndroidTestKotlin`)**: Verified **PASS**.
- **On-Device Instrumented Tests (`:app:connectedDebugAndroidTest`)**: Not executed in this environment (no Android device or emulator connected).

See [TESTING_STRATEGY.md](TESTING_STRATEGY.md) and [docs/testing/testing-report.md](docs/testing/testing-report.md) for full details and coverage limitations.

---

## Security Considerations

- **No Hardcoded or Build-Embedded API Keys**: `GEMINI_API_KEY` and `ENABLE_GEMINI` have been removed from `BuildConfig`; compiled APKs contain zero plaintext Gemini credentials.
- **OS-Backed Authenticated Encryption**: User-supplied Gemini API keys are encrypted at rest using **AES-256-GCM** with keys generated and held exclusively inside **Android Keystore** (`SecureCredentialManager`), excluded from Android cloud backup and device transfer (`backup_rules.xml`, `data_extraction_rules.xml`).
- **Log & Error Sanitization**: `CredentialSanitizer` redacts API keys and bearer tokens from logs and exception messages.
- **Known Limitations**: If a future release ships a developer-owned Gemini API key rather than user-provided keys (BYOK), a backend proxy (or Firebase AI Logic + App Check) must be used. `app/google-services.json` remains tracked in Git, and release R8 minification/signing is not yet configured.

See [ARCHITECTURE.md](ARCHITECTURE.md#d-security-architecture--trust-boundaries), [SYSTEM_CONSTRAINTS.md](SYSTEM_CONSTRAINTS.md), and [docs/security/security-overview.md](docs/security/security-overview.md) for full details.

---

## Technical Challenges

1. **Android 9+ Hardware Bitmap Crash**: Solved `Bitmap.Config.HARDWARE` pixel-access `IllegalStateException` by enforcing `ImageDecoder.ALLOCATOR_SOFTWARE` and software `ARGB_8888` copies before TFLite tensor conversion.
2. **Double Inference Overhead**: Diagnosed and eliminated a duplicate `detectLeaves()` call in `AnalysisPipelineImpl`, halving on-device YOLOv11 inference time per scan.
3. **High-Resolution CameraX Memory Pressure**: Mitigated OOM risks by resizing images before compression/storage and releasing intermediate bitmaps and TFLite interpreters (`ViewModel.onCleared()`).
4. **History Thumbnail Image Mixing**: Prevented Coil cache collisions across scan history cards using deterministic per-scan `memoryCacheKey` / `diskCacheKey` values and a custom `DatabaseImageFetcher`.
5. **Non-Deterministic Repeated Diagnoses**: Addressed LLM phrasing variance using deterministic Gemini sampling combined with model-versioned exact-image caching in Room.

---

## Known Limitations

- **Single-Module & Manual DI**: Uses manual `ViewModelProvider.Factory` wiring rather than Hilt/Dagger.
- **Legacy Prototype Files**: Contains unused early screens (`ui/auth/`, `Profile.kt`, `UploadImage.kt`, `CaptureImageScreen.kt`) and deprecated stubs (`TFLiteDiseaseClassifier.kt`, `FirebaseData.kt`, `AnalysisCache.kt`) retained for compatibility.
- **Limited Automated Coverage**: No ViewModel or Compose UI unit tests yet; `connectedDebugAndroidTest` requires a connected device/emulator.
- **Legacy Gemini SDK**: Uses `com.google.ai.client.generativeai:generativeai:0.3.0`; `GeminiConfig` retry/timeout constants are not yet wired into explicit coroutine retry wrappers.

---

## Developer Contributions

Developed by the repository owner (`lanzy` / `lanzy-lanzy`) with AI-assisted development support for architecture iteration, debugging, and documentation. See [docs/DEVELOPER_CONTRIBUTIONS.md](docs/DEVELOPER_CONTRIBUTIONS.md) and [docs/TECHNICAL_EVALUATION.md](docs/TECHNICAL_EVALUATION.md) for a transparent breakdown of verified contributions and engineering assessment.
