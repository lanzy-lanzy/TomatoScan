# TomatoScan — System Architecture & Engineering Reference

This document consolidates TomatoScan's technical architecture, 3-stage ML analysis pipeline, local persistence layer, and key Android engineering solutions.

---

## 1. Layered Application Architecture

TomatoScan uses a unidirectional **MVVM** architecture with clean separation between UI, domain/pipeline orchestration, on-device ML inference, and local/cloud storage.

```mermaid
flowchart TB
    subgraph UI["Presentation Layer (Jetpack Compose)"]
        Screens["Dashboard • Analysis • History • Analytics • Settings"]
        Dock["LiquidGlassBottomBar (Floating Capsule + Scan Orb)"]
    end

    subgraph State["State Layer (ViewModels)"]
        TSVM["TomatoScanViewModel"]
        UVM["UserViewModel"]
    end

    subgraph Domain["Analysis Pipeline Layer"]
        Pipe["AnalysisPipelineImpl"]
        Qual["ImageQualityValidator & ImagePreprocessor"]
        Err["AnalysisErrorHandler"]
        Perf["ModelPerformanceMonitor"]
    end

    subgraph ML["Inference & AI Layer"]
        YOLO["YoloLeafDetector (YOLOv11 TFLite)"]
        CLS["TFLiteDiseaseClassifier"]
        GEM["GeminiApi (gemini-2.5-pro)"]
    end

    subgraph Data["Persistence & Caching Layer"]
        Cache["ResultCacheImpl (PerceptualHash)"]
        Repo["HistoryRepository"]
        Room[("TomatoScanDatabase v3\nanalysis_results • result_cache")]
        ImgStore["ImageStorageHelper (Internal Files)"]
    end

    UI --> State
    TSVM --> Pipe
    TSVM --> Repo
    Pipe --> Cache
    Pipe --> Qual
    Pipe --> YOLO
    Pipe --> CLS
    Pipe --> GEM
    Pipe --> Err
    Pipe --> Perf
    Cache --> Room
    Repo --> Room
    Repo --> ImgStore
```

---

## 2. Three-Stage Hybrid Analysis Pipeline

Implemented in `com.ml.tomatoscan.analysis.AnalysisPipelineImpl`:

| Stage | Component | Responsibility |
| :--- | :--- | :--- |
| **Cache Check** | `ResultCacheImpl` + `PerceptualHash` | Computes perceptual hash of the input image and returns a cached `DiagnosticReport` immediately if a match exists within TTL. |
| **Stage 0: Pre-check** | `ImageQualityValidator` & `ImagePreprocessor` | Converts `HARDWARE` bitmaps to `ARGB_8888`, resizes safely to avoid OOM, validates brightness/blur/resolution, and normalizes colors. |
| **Stage 1: Detection** | `YoloLeafDetector` (`best_float32.tflite`) | Detects tomato leaf bounding boxes on-device and crops the region of interest for cleaner downstream classification. |
| **Stage 2: Classification** | `TFLiteDiseaseClassifier` | Classifies the cropped leaf into one of 6 validated `DiseaseClass` categories (`Bacterial Spot`, `Early Blight`, `Late Blight`, `Septoria Leaf Spot`, `Tomato Mosaic Virus`, `Healthy`) with confidence score. |
| **Stage 3: Diagnostic Report** | `GeminiApi` (`gemini-2.5-pro`) | Optionally pre-validates tomato foliage and generates a structured `DiagnosticReport` (observed symptoms, severity, treatment options, prevention measures). Falls back gracefully to on-device results when offline. |

### Model Metadata (`ModelConfig.kt` & `build.gradle.kts`)
- **Model Asset**: `app/src/main/assets/best_float32.tflite`
- **Model Version**: `v2.0-30epochs` (trained with dual-layer augmentation across 30 epochs)
- **Performance Telemetry**: `ModelPerformanceMonitor` automatically tracks detection latency, classification latency, average confidence, and success rate.

---

## 3. Database & Storage Design

Local persistence is powered by **Room (`TomatoScanDatabase`, version 3)** with explicit SQLite migrations:

- **`analysis_results` (`AnalysisEntity`)**: Stores scan timestamp, detected disease, confidence, severity, quality rating, local image path, recommendations, and serialized `DiagnosticReport`.
- **`result_cache` (`ResultCacheEntity`)**: Added in `MIGRATION_1_2`. Stores `imageHash` (primary key), serialized `diagnosticReport`, `cachedAt`, `expiresAt`, `accessCount`, and `lastAccessedAt`.
- **Schema Evolution**:
  - `v1 → v2`: Added `result_cache` table for perceptual-hash deterministic caching.
  - `v2 → v3`: Added `diagnosticReport` JSON column to `analysis_results` via `DiagnosticReportConverter`.
- **Database Export**: Users can export the SQLite database directly from **Settings → Export Database** using Android `MediaStore` into the device's `Downloads` folder for offline backup or research inspection.

---

## 4. Key Engineering Challenges & Resolutions

Several real-world Android ML issues were diagnosed and fixed during development:

1. **Android 9+ `Bitmap.Config.HARDWARE` Crash**
   - *Cause*: `ImageDecoder.decodeBitmap()` defaults to hardware-backed bitmaps, causing `IllegalStateException` when accessing pixels during preprocessing or TFLite tensor conversion.
   - *Fix*: Enforced `ImageDecoder.ALLOCATOR_SOFTWARE` in `AnalysisScreen` and added a defensive `ARGB_8888` software copy guard in `ImagePreprocessor`.
2. **Out-of-Memory (OOM) on High-Resolution CameraX Captures**
   - *Cause*: Raw 12MP–48MP camera captures allocated large uncompressed bitmaps before inference.
   - *Fix*: Downsampled images to target dimensions prior to color normalization and recycled intermediate bitmaps cleanly.
3. **CameraX Lifecycle & Capture Stability**
   - *Cause*: Unbinding or capturing before preview surface initialization caused intermittent crashes on mid-range devices.
   - *Fix*: Scoped CameraX binding to Compose `LifecycleOwner` with guarded capture callbacks and explicit permission checks.
4. **History Thumbnail Image Mixing**
   - *Cause*: Coil reused cached bitmaps across history rows when image URIs or keys collided.
   - *Fix*: Assigned deterministic per-scan `memoryCacheKey("history_${scanResult.timestamp}")` and `diskCacheKey(...)` in `HistoryItem` along with dedicated `DatabaseImageFetcher`.
5. **Inconsistent Predictions on Identical Leaves**
   - *Cause*: Non-deterministic LLM phrasing and slight lighting variance caused fluctuating reports on repeated scans.
   - *Fix*: Implemented perceptual hashing (`PerceptualHash.kt`) backed by `ResultCacheImpl` and Room `result_cache` to serve consistent diagnostic reports.
