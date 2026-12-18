# Technical Evaluation Report — TomatoScan

**Project**: TomatoScan (`com.ml.tomatoscan`)  
**Platform**: Android (Kotlin + Jetpack Compose)  
**Evaluation Purpose**: Software Development Portfolio Technical Assessment (Project Technical Officer II)

---

## 1. Executive Summary

TomatoScan is a functional, offline-capable Kotlin Android application that detects and classifies six tomato leaf health conditions using an on-device **YOLOv11 TensorFlow Lite** model (`best_float32.tflite`), optionally augmented by **Google Gemini AI** (`gemini-2.5-pro`) for pre-validation and formal diagnostic reporting. The codebase demonstrates practical mobile software engineering across modern Android UI (Jetpack Compose + Material 3), reactive state management (`StateFlow` + Coroutines), local persistence (Room v3 with explicit migrations), on-device ML inference, and real-world Android debugging (hardware bitmap handling, memory management, and Coil cache isolation).

---

## 2. Application Purpose

TomatoScan helps farmers, agricultural workers, and home growers diagnose common tomato foliar diseases rapidly using a mobile device camera or gallery photos. It is designed to remain usable in low-connectivity agricultural areas via on-device ML inference, local Room history, analytics charts, and multi-language support (English, Filipino/Tagalog, Cebuano).

---

## 3. Kotlin and Android Technologies

All technologies listed below were directly verified in `app/build.gradle.kts`, `gradle/libs.versions.toml`, and `app/src/main/`:

- **Language & Toolchain**: Kotlin `2.0.21`, AGP `8.13.0`, Gradle `8.13` (JDK 17), `minSdk = 24`, `compileSdk = 35`, `targetSdk = 35`, Java `11` bytecode target.
- **UI**: 100% Jetpack Compose (`compose-bom:2025.06.00`), Material 3, Navigation Compose `2.7.7`, custom Canvas/Surface `LiquidGlassBottomBar`, MPAndroidChart `v3.1.0`.
- **State & Concurrency**: `AndroidViewModel`, `StateFlow`, `Flow.stateIn`, Kotlin Coroutines (`Dispatchers.Default` for ML/image processing, `Dispatchers.IO` for Room/network/file I/O).
- **On-Device ML**: TensorFlow Lite `2.14.0` + `tensorflow-lite-support:0.4.4` running a `640×640` float32 YOLOv11 model on 4 CPU threads.
- **Cloud AI**: `com.google.ai.client.generativeai:generativeai:0.3.0` (`gemini-2.5-pro`).
- **Persistence**: Room `2.6.1` (`tomato_scan_database`, v3), `SharedPreferences` (`user_prefs`), internal file storage (`ImageStorageHelper`).
- **Media & Accessibility**: CameraX `1.3.4`, Coil `2.6.0` with custom `DatabaseImageFetcher`, Android `TextToSpeech`.

---

## 4. Architecture Overview

TomatoScan uses a **Layered MVVM + Repository & Pipeline** architecture within a single `:app` module:

1. **Presentation Layer (`ui/`)**: Stateless/state-collecting Compose screens (`DashboardScreen`, `AnalysisScreen`, `HistoryScreen`, `AnalyticsScreen`, `SettingsScreen`) hosted inside `MainActivity` → `Navigation` → `MainScreen`.
2. **ViewModel Layer (`viewmodels/`)**: `TomatoScanViewModel` and `UserViewModel` manage screen state via `StateFlow` and isolate coroutines in `viewModelScope`.
3. **Analysis Pipeline Layer (`analysis/`)**: `AnalysisPipelineImpl` coordinates cache lookup, image quality checks, optional Gemini pre-validation, single-pass YOLOv11 inference, optional Gemini classification verification & reporting, error handling (`AnalysisErrorHandler`), and performance telemetry (`ModelPerformanceMonitor`).
4. **ML & Data Layers (`ml/`, `data/`)**: `YoloLeafDetector` encapsulates TFLite tensor conversion and NMS; `HistoryRepository` and `ResultCacheImpl` encapsulate Room DAOs and internal file storage; `GeminiApi` encapsulates remote AI calls.

*Assessment*: This single-module MVVM architecture is appropriately sized for the application's scope (~65 Kotlin source files). Forcing multi-module Clean Architecture with Hilt would add build and boilerplate overhead without clear near-term benefit.

---

## 5. Major Application Components

- **`AnalysisPipelineImpl`**: Core orchestrator enforcing deterministic caching, quality validation, single-pass YOLOv11 detection+classification, and fail-safe Gemini fallback.
- **`YoloLeafDetector`**: Maps `assets/best_float32.tflite`, runs float32 `640×640` inference, parses `[1, 10, 8400]` transposed tensors, performs IoU NMS, and crops leaves with 10% padding.
- **`TomatoScanViewModel`**: Lazily initializes heavy ML/DB components to keep app startup fast, streams reactive history from Room, and closes TFLite interpreters in `onCleared()`.
- **`HistoryRepository` & `TomatoScanDatabase`**: Manages scan persistence, JPEG compression, history cleanup, and schema migrations (`v1 → v2 → v3`).
- **`ResultCacheImpl` & `PerceptualHash`**: Implements 8×8 DCT perceptual hashing with ≥95% Hamming similarity matching, 7-day TTL, and 100-entry LRU eviction.
- **`SettingsScreen` & `UserViewModel`**: Manages localization (`en`, `tl`, `ceb`), Light/Dark/System themes, Gemini pre-validation toggle, data clearing, and `MediaStore` SQLite export.

---

## 6. Data Management

- **Structured Storage**: Room SQLite (`analysis_results` and `result_cache` tables) with `DateConverter`, `StringListConverter`, and `DiagnosticReportConverter`.
- **Image Storage**: Compressed JPEGs (`≤ 800×600`, quality 85) stored in Room blobs and mirrored to `filesDir/analysis_images/` for stable Coil rendering.
- **Offline Resilience**: Full detection, fallback diagnostic reporting, history browsing, analytics, and database export work offline.

---

## 7. Technical Design Decisions

1. **Single-Pass YOLOv11 Model**: Combined localization and 6-class classification in one model instead of two sequential models, reducing memory footprint and latency.
2. **Hybrid Edge + Cloud AI**: Kept core inference on-device for offline field usability while using Gemini as an optional explanation/validation layer.
3. **Perceptual-Hash Caching**: Mitigated LLM phrasing variance and repeated network calls via Room-backed pHash caching.
4. **CPU 4-Thread TFLite Execution (`setUseNNAPI(false)`)**: Prioritized cross-device stability over hardware delegate acceleration.
5. **Manual ViewModelFactory Injection**: Avoided DI framework complexity while preserving testable constructor dependencies in `AnalysisPipelineImpl` and `ResultCacheImpl`.

---

## 8. Development Challenges

Evidence from Git history and source code shows several real-world Android challenges resolved during development:

- **Android 9+ Hardware Bitmap Pixel Access**: Fixed crashes caused by `ImageDecoder` producing `Bitmap.Config.HARDWARE` bitmaps incompatible with `getPixels()`.
- **High-Resolution CameraX OOM**: Handled large camera images via downsampling, software decoding, and bitmap recycling.
- **Coil History Thumbnail Mixing**: Resolved recycled-item image mismatches using per-scan `memoryCacheKey` / `diskCacheKey` and `DatabaseImageFetcher`.
- **Duplicate YOLOv11 Inference & Native Cleanup (Resolved During Audit)**: Fixed `AnalysisPipelineImpl` calling `detectLeaves()` twice per scan and added `ViewModel.onCleared()` cleanup for TFLite interpreters.
- **Stale Instrumented Test Enums (Resolved During Audit)**: Fixed `AnalysisPipelineIntegrationTest` and `PerformanceIntegrationTest` referencing removed `DiseaseClass` enum values (`LEAF_MOLD`, `BACTERIAL_SPECK`).

---

## 9. Security Considerations

- **Strengths**: No hardcoded Gemini API keys in source code (`local.properties` excluded via `.gitignore`); non-exported `FileProvider` restricted to `cache-path`; runtime `CAMERA` permission checks; no WebView usage.
- **Findings Requiring Attention Before Production**:
  1. `BuildConfig.GEMINI_API_KEY` is compiled into client APKs; production deployments should proxy Gemini calls through a backend or Firebase AI Logic with App Check.
  2. `app/google-services.json` is currently tracked in Git; restrict the Firebase API key by package/SHA-1 or replace with a template file.
  3. Release build currently has `isMinifyEnabled = false` and no release `signingConfig`.
  4. `TomatoScanDatabase` still chains `.fallbackToDestructiveMigration()` alongside explicit migrations.

---

## 10. Testing Results

- **Verified Passing**:
  - `:app:assembleDebug` — **PASS**
  - `:app:testDebugUnitTest` — **8/8 PASS** (`ExampleUnitTest`: 1, `ImagePreprocessorTest`: 7)
  - `:app:compileDebugAndroidTestKotlin` — **PASS**
- **Not Executed**:
  - `:app:connectedDebugAndroidTest` — Not executed because no physical Android device or emulator was connected in the evaluation environment.
- **Static Analysis (`:app:lintDebug`)**: **3 pre-existing `[NewApi]` errors, 163 warnings** (`AnalysisCache.kt:26–27` calling `@RequiresApi(26)` methods on `minSdk 24`; `ImageQualityValidator.kt:27` accessing `Bitmap.Config.HARDWARE` without an `SDK_INT >= Build.VERSION_CODES.O` guard). Full details in [docs/testing/testing-report.md](testing/testing-report.md).

---

## 11. Known Limitations

- Unused/legacy prototype files remain in the repository (`ui/auth/`, `Profile.kt`, `UploadImage.kt`, `CaptureImageScreen.kt`, `TFLiteDiseaseClassifier.kt`, `FirebaseData.kt`, `AnalysisCache.kt`).
- Duplicate 10.6 MB model asset (`assets/models/best_float32v1.tflite`) inflates APK size.
- `GeminiApi` uses an older client SDK (`generativeai:0.3.0`) and does not yet enforce `GeminiConfig.TIMEOUT_SECONDS` / `MAX_RETRIES`.
- Automated unit test coverage does not yet include ViewModels, `HistoryRepository`, or Compose UI tests.
- `MainActivity.applyLocale()` uses deprecated `resources.updateConfiguration()` rather than `AppCompatDelegate.setApplicationLocales()`.

---

## 12. Recommendations (Future Work)

*Clearly distinguished from currently implemented features:*

1. **Remove Unused Legacy Code & Duplicate Model Asset**: Delete `assets/models/best_float32v1.tflite` (~10.6 MB savings) and archive or remove unused prototype screens and `TFLiteDiseaseClassifier` once confirmed unneeded.
2. **Harden Release & API Security**: Enable R8 minification, configure externalized release signing, move Gemini API calls behind a backend proxy or Firebase AI Logic + App Check, and remove `fallbackToDestructiveMigration()` with `exportSchema = true`.
3. **Expand Automated Testing**: Add JVM unit tests for `TomatoScanViewModel`, `UserViewModel`, `AnalysisPipelineImpl` (with fakes), and `ResultCacheImpl`, plus Compose UI tests for `AnalysisScreen` and `HistoryScreen`.
4. **Migrate KAPT to KSP**: Upgrade Room annotation processing from `kotlin-kapt` to KSP to unlock full Kotlin 2.0+ compiler support without 1.9 fallback warnings.
5. **Modernize Per-App Language API**: Migrate `MainActivity` locale switching to AndroidX `AppCompatDelegate.setApplicationLocales()`.
