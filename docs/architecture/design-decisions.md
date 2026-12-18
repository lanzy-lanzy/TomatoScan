# Architectural & Design Decisions

This document records the concrete engineering decisions evident in the TomatoScan codebase, along with trade-offs and rationale.

## 1. Single-Pass YOLOv11 Detection + Classification (On-Device)

- **Decision**: Use a single multi-class YOLOv11 TFLite model (`best_float32.tflite`, `640x640`, float32) to perform both tomato leaf localization and 6-class disease classification in one forward pass, rather than running a separate second TFLite classifier (`TFLiteDiseaseClassifier` is retained only as a deprecated stub).
- **Rationale**: Eliminates the latency, APK size overhead, and memory footprint of loading two separate TFLite models while keeping bounding-box cropping available for downstream Gemini visual inspection.
- **Optimization Applied**: Eliminated a redundant second `detectLeaves()` invocation in `AnalysisPipelineImpl` (previously called via `cropLeaf()` and then `detectLeaves()`), halving on-device inference time and intermediate buffer allocations.

## 2. Hybrid On-Device + Optional Cloud AI Design

- **Decision**: Perform core disease detection/classification on-device with TFLite and treat Google Gemini (`gemini-2.5-pro`) as an optional enrichment and validation layer with automatic fallback.
- **Rationale**: Agricultural field environments frequently have weak or absent mobile connectivity. Keeping detection and fallback reporting 100% offline guarantees core utility in the field, while Gemini provides richer symptom explanations and management recommendations when online.

## 3. Perceptual-Hash Deterministic Caching (`ResultCacheImpl`)

- **Decision**: Cache `DiagnosticReport` outputs in Room (`result_cache`) keyed by an 8x8 DCT perceptual hash (`PerceptualHash.kt`) with 95% Hamming similarity matching, 7-day TTL, and 100-entry LRU eviction.
- **Rationale**: Generative AI outputs can vary slightly across repeated requests, and repeated scans of the same leaf waste network latency and API quota. Perceptual hashing tolerates minor re-encoding or scaling differences while returning consistent reports immediately.

## 4. Pragmatic MVVM Over Strict Multi-Module Clean Architecture

- **Decision**: Organize the app as a single Gradle module (`:app`) using MVVM + Repository + AnalysisPipeline with manual ViewModelFactory injection rather than introducing Hilt/Dagger and separate `:domain`/`:data`/`:feature` modules.
- **Rationale**: For a focused single-app portfolio project (~65 Kotlin source files), single-module MVVM keeps build times manageable, avoids over-abstraction, and maintains clear separation between UI, ViewModels, ML inference, and persistence.

## 5. Software Bitmap Enforcement for Pixel Processing

- **Decision**: Decode selected images with `ImageDecoder.ALLOCATOR_SOFTWARE` on API 28+ and enforce `ARGB_8888` software copies in `ImagePreprocessor`.
- **Rationale**: Android 9+ defaults `ImageDecoder` to `Bitmap.Config.HARDWARE`, which throws `IllegalStateException` when CPU-side preprocessing or `Bitmap.getPixels()` accesses pixel buffers for TFLite tensor conversion.

## 6. Local-First Persistence with Explicit Room Migrations

- **Decision**: Store scan history and cached reports in Room SQLite (`TomatoScanDatabase` v3) with explicit `MIGRATION_1_2` and `MIGRATION_2_3` definitions, plus a `MediaStore` database export option in Settings.
- **Rationale**: Preserves user scan history offline without requiring user accounts or cloud backend infrastructure, while allowing agricultural researchers or growers to export raw SQLite records to `Downloads`.

## 7. CPU Execution for TFLite (`setUseNNAPI(false)`, 4 Threads)

- **Decision**: Run `YoloLeafDetector` on CPU with 4 threads and NNAPI disabled rather than enabling NNAPI or the GPU delegate.
- **Rationale**: Improves cross-device stability across heterogeneous Android chipsets where NNAPI/GPU delegate support for YOLOv11 float32 ops can fail or produce inconsistent outputs.
