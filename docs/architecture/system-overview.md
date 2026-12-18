# System Overview

## 1. Purpose

**TomatoScan** is an offline-capable Kotlin Android application built with Jetpack Compose that detects and classifies tomato leaf diseases from camera captures or gallery images. It combines an on-device **YOLOv11 TensorFlow Lite** model (`best_float32.tflite`) for leaf detection and 6-class disease classification with optional **Google Gemini AI** (`gemini-2.5-pro`) validation and formal diagnostic report generation.

## 2. High-Level System Context

```mermaid
flowchart LR
    User["Farmer / Grower"] --> App["TomatoScan Android App\n(Kotlin + Jetpack Compose)"]

    subgraph OnDevice["On-Device Processing"]
        Cam["CameraX / Gallery Picker"]
        Qual["ImageQualityValidator &\nImagePreprocessor"]
        YOLO["YoloLeafDetector\n(YOLOv11 TFLite, 640x640, CPU 4 threads)"]
        Room[("Room SQLite DB v3\nanalysis_results & result_cache")]
        Files["Internal File Storage\n(analysis_images/)"]
        TTS["Android TextToSpeech"]
    end

    subgraph Cloud["Optional Cloud Services"]
        Gemini["Google Gemini API\n(gemini-2.5-pro)"]
    end

    App --> Cam --> Qual --> YOLO
    YOLO --> Room
    App --> Files
    App --> TTS
    App -. "When online & API key configured" .-> Gemini
```

## 3. Verified Platform & Build Baseline

| Specification | Value (Verified in `app/build.gradle.kts` & `gradle/libs.versions.toml`) |
| :--- | :--- |
| **Application ID / Namespace** | `com.ml.tomatoscan` |
| **Kotlin Version** | `2.0.21` (KAPT falls back to language version 1.9) |
| **Android Gradle Plugin (AGP)** | `8.13.0` |
| **Gradle Wrapper** | `8.13` (requires JDK 17) |
| **Compile / Target SDK** | `35` (Android 15) |
| **Minimum SDK** | `24` (Android 7.0) |
| **JVM Target** | Java `11` |
| **UI Framework** | 100% Jetpack Compose (`compose-bom:2025.06.00`, Material 3 + Material 2) |
| **Localization** | English (`values`), Filipino/Tagalog (`values-tl`), Cebuano (`values-ceb`) |

## 4. Core Capabilities

1. **On-Device Leaf Detection & 6-Class Disease Classification**: Runs `best_float32.tflite` (YOLO11n, `640x640` float32 input) on-device to detect tomato leaves, apply Non-Maximum Suppression (NMS), crop the highest-confidence region, and extract class probabilities across 6 classes (`Bacterial Spot`, `Early Blight`, `Late Blight`, `Septoria Leaf Spot`, `Tomato Mosaic Virus`, `Healthy`).
2. **Optional Cloud AI Validation & Report Generation**: When internet connectivity and `GEMINI_API_KEY` are available, `GeminiApi` can pre-validate whether an image contains a tomato leaf (user-toggleable in Settings), cross-check the YOLO classification, and generate a formal 3–5 sentence `DiagnosticReport`. When offline or unconfigured, the pipeline falls back to on-device diagnostic reports.
3. **Perceptual-Hash Result Caching**: `PerceptualHash` (8x8 DCT-based pHash) + `ResultCacheImpl` backed by Room's `result_cache` table caches diagnostic reports for 7 days (up to 100 entries with LRU eviction) to ensure consistent responses on repeated scans.
4. **Offline Scan History, Analytics & Export**: Stores scan history and compressed JPEG blobs/files locally in `TomatoScanDatabase` (Room v3), displays trends and severity breakdowns via `MPAndroidChart` and Compose Canvas rings, and supports one-tap SQLite export to the device's `Downloads` folder via `MediaStore`.
5. **Accessibility & Multi-Language UX**: Supports English, Filipino (Tagalog), and Cebuano, Light/Dark/System themes, and `TextToSpeech` audio readout on scan completion.
