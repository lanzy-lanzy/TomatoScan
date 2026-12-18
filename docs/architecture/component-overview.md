# Component Overview

This document maps each active package and key class in `com.ml.tomatoscan` to its verified runtime responsibility.

## 1. Application Entry Points (`com.ml.tomatoscan`)

| Component | Responsibility |
| :--- | :--- |
| `TomatoScanApplication.kt` | Initializes global `CrashHandler` and provides `CameraXConfig` using `Camera2Config` with `Log.WARN` minimum logging. |
| `MainActivity.kt` | Single-activity Compose host (`ComponentActivity`). Applies saved locale before `super.onCreate()`, enables edge-to-edge display, resolves saved theme mode, and renders `TomatoScanTheme { Navigation() }`. |
| `Navigation.kt` | Root Navigation Compose host transitioning from `splash` to `dashboard` (`MainScreen`). |

## 2. Analysis Pipeline (`com.ml.tomatoscan.analysis`)

| Component | Responsibility |
| :--- | :--- |
| `AnalysisPipeline.kt` | Contract (`analyze`, `analyzeFallback`) and `AnalysisResult` result wrapper. |
| `AnalysisPipelineImpl.kt` | Orchestrates cache lookup, image quality validation, optional Gemini pre-validation, single-pass YOLOv11 detection + classification, optional Gemini classification verification & diagnostic report generation, fallback report creation, cache writes, and `ModelPerformanceMonitor` telemetry. |
| `AnalysisErrorHandler.kt` | Categorizes `AnalysisError` instances (`RECOVERABLE`, `WARNING`, `CRITICAL`), logs structured diagnostics, and generates actionable user guidance. |

## 3. Machine Learning (`com.ml.tomatoscan.ml`)

| Component | Responsibility |
| :--- | :--- |
| `LeafDetector.kt` / `YoloLeafDetector.kt` | Loads `assets/best_float32.tflite` via `FileUtil.loadMappedFile`, runs 640x640 float32 TFLite inference on 4 CPU threads (`setUseNNAPI(false)`), parses transposed `[1, 10, 8400]` YOLOv11 outputs (4 box coords + 6 class probabilities), applies Non-Maximum Suppression (`IoU = 0.45`), and crops the highest-confidence leaf with 10% padding. |
| `DetectionResult.kt` / `ClassificationResult.kt` | Immutable models carrying bounding boxes, confidence scores, cropped bitmaps, and per-class probability maps. |
| `DiseaseClassifier.kt` / `TFLiteDiseaseClassifier.kt` | Legacy interface/stub retained for compatibility; active classification comes directly from `YoloLeafDetector`'s class probabilities. |

## 4. Data & Persistence (`com.ml.tomatoscan.data`)

| Component | Responsibility |
| :--- | :--- |
| `database/TomatoScanDatabase.kt` | Room database (`tomato_scan_database`, v3) with `MIGRATION_1_2` and `MIGRATION_2_3`. |
| `database/entities/AnalysisEntity.kt` | Room entity for `analysis_results` storing compressed JPEG `ByteArray`, optional file path, disease metadata, and serialized `DiagnosticReport`. |
| `database/entities/ResultCacheEntity.kt` | Room entity for `result_cache` storing perceptual `imageHash`, `DiagnosticReport`, TTL timestamps, and LRU access counters. |
| `database/dao/AnalysisDao.kt` & `ResultCacheDao.kt` | Coroutine/Flow SQLite accessors for history CRUD, aggregate statistics, cache lookup, TTL cleanup, and LRU eviction. |
| `HistoryRepository.kt` | Coordinates saving scans to Room + internal files, streaming `Flow<List<ScanResult>>` to the UI, deleting entries/files, and cleaning up stale temporary files. |
| `ResultCache.kt` / `ResultCacheImpl.kt` | Implements perceptual-hash cache lookup (exact + Hamming similarity >= 0.95), 7-day TTL expiration, and 100-entry LRU eviction. |
| `GeminiApi.kt` | Integrates Google Generative AI SDK (`com.google.ai.client.generativeai:generativeai:0.3.0`) for tomato-leaf pre-validation, classification cross-checking, and formal diagnostic report generation with deterministic sampling (`temperature = 0.0`, `topK = 1`, `topP = 0.1`). |
| `ImageStorageHelper.kt` | Resizes and JPEG-compresses URIs/Bitmaps (max `800x600`, quality 85) and manages `filesDir/analysis_images/`. |

## 5. Configuration & Models (`com.ml.tomatoscan.config`, `com.ml.tomatoscan.models`)

| Component | Responsibility |
| :--- | :--- |
| `ModelConfig.kt` | Model paths, input dimensions (`640`), detection threshold (`0.6f`), classification threshold (`0.5f`), NMS IoU (`0.45f`), crop padding (`0.1f`), and disease class list. |
| `GeminiConfig.kt` | Exposes `BuildConfig.GEMINI_API_KEY`, `BuildConfig.GEMINI_MODEL_NAME`, `BuildConfig.ENABLE_GEMINI`, and deterministic decoding parameters. |
| `CacheConfig.kt` | Configures cache size (`100`), TTL (`7` days), pHash size (`8`), and similarity threshold (`0.95f`). |
| `DiseaseClass.kt`, `DiagnosticReport.kt`, `ScanResult.kt`, `AnalysisError.kt` | Strongly typed domain/UI models (`@Parcelize` data classes, enum with model-index mapping, and sealed error hierarchy). |

## 6. Presentation & Utilities (`com.ml.tomatoscan.ui`, `viewmodels`, `utils`)

| Component | Responsibility |
| :--- | :--- |
| `TomatoScanViewModel.kt` & `UserViewModel.kt` | Lifecycle-aware state holders exposing `StateFlow` streams and coordinating background coroutines. |
| `ui/screens/*` | Active screens: `SplashScreen`, `MainScreen`, `DashboardScreen`, `AnalysisScreen` (plus `ui/screens/analysis/*`), `HistoryScreen`, `AnalyticsScreen`, `SettingsScreen`. |
| `ui/components/*` | `LiquidGlassBottomBar`, `DiagnosticReportCard`, `ImageCaptureGuidelines`. |
| `utils/*` | `ImageQualityValidator`, `ImagePreprocessor`, `PerceptualHash`, `DatabaseImageLoader`, `ModelPerformanceMonitor`, `ModelDiagnostics`, `ModelInfoProvider`, `AugmentationInfo`, `CrashHandler`. |
