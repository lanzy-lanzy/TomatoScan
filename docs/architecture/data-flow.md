# Data Flow

This document traces the actual runtime data flow for image analysis, caching, persistence, and reactive UI rendering.

## 1. End-to-End Image Analysis Pipeline Flow

```mermaid
flowchart TD
    A["User captures via CameraX\nor picks image from Gallery"] --> B["AnalysisScreen decodes software Bitmap\n(ImageDecoder.ALLOCATOR_SOFTWARE)"]
    B --> C["TomatoScanViewModel.analyzeImage(bitmap, uri)"]
    C --> D["AnalysisPipelineImpl.analyze(bitmap)\n(Dispatchers.Default)"]

    D --> E{"ResultCacheImpl\nPerceptualHash lookup\n(Exact or >= 95% similar)"}
    E -- "Cache Hit" --> K["Map DiagnosticReport -> ScanResult\nUpdate _scanResult StateFlow"]
    E -- "Cache Miss" --> F["Stage 0: ImageQualityValidator\n(resolution, brightness, blur)"]

    F -- "Invalid" --> ErrQ["Return Failure:\nAnalysisError.PoorImageQuality"]
    F -- "Valid" --> G{"Stage 0.5: Gemini Pre-Validation\n(if enabled in user_prefs & online)"}

    G -- "Not a tomato leaf" --> ErrNL["Return Failure:\nAnalysisError.NoLeafDetected"]
    G -- "Leaf confirmed / Skipped" --> H["Stage 1 & 2: YoloLeafDetector.detectLeaves()\nSingle-pass 640x640 TFLite + NMS + Crop\nExtract 6-class probabilities"]

    H -- "No detection or conf < 0.6" --> ErrNL
    H -- "Detected" --> I{"Stage 2.5: Gemini Classification Check\n(if enabled & online)"}

    I --> J{"Confidence >= 0.5?"}
    J -- "No" --> ErrLC["Return Failure:\nAnalysisError.LowConfidence"]
    J -- "Yes" --> L{"Stage 3: Gemini Diagnostic Report\n(if online & API key valid)"}

    L -- "Online success" --> M["Formal DiagnosticReport\nfrom gemini-2.5-pro"]
    L -- "Offline / API error" --> N["Fallback DiagnosticReport\nfrom on-device YOLOv11 metadata"]

    M --> O["ResultCacheImpl.cacheResult()\n(Room result_cache, 7-day TTL)"]
    N --> O
    O --> K
    K --> P["HistoryRepository.saveToHistory()\n(Room analysis_results + internal JPEG)"]
    P --> Q["Room Flow emits updated scanHistory\nDashboard, History, Analytics update automatically"]
```

## 2. Unidirectional UI State Flow

1. **User Action -> ViewModel**: Screens invoke methods on `TomatoScanViewModel` (`analyzeImage`, `deleteFromHistory`, `clearHistory`, `clearAnalysisState`) or `UserViewModel` (`updateThemeMode`, `updateAppLanguage`, `updateGeminiPreValidation`).
2. **Background Execution**: Heavy work runs off the main thread:
   - `Dispatchers.Default`: Image quality validation, perceptual hashing, YOLOv11 TFLite inference.
   - `Dispatchers.IO`: Room database queries/writes, internal file I/O, and Gemini network requests.
3. **Reactive State Emission**:
   - `TomatoScanViewModel` updates `MutableStateFlow` properties (`_isLoading`, `_scanResult`, `_errorMessage`).
   - `HistoryRepository.getHistory()` exposes `Flow<List<ScanResult>>` backed by `AnalysisDao.getRecentAnalyses(100)`, converted to `StateFlow` in `TomatoScanViewModel` via `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())`.
4. **Compose Recomposition**: Screens collect state via `collectAsState()` and render updated cards, charts, and `TextToSpeech` announcements.

## 3. Image Loading Flow in History

To prevent Coil from mixing thumbnails across recycled history cards:
- `HistoryRepository.getHistory()` writes missing history blobs to deterministic files (`filesDir/analysis_images/history_image_<timestamp>.jpg`).
- `TomatoScanViewModel` configures a custom `ImageLoader` with `DatabaseImageFetcher.Factory(application)`.
- `HistoryScreen` attaches unique per-scan `memoryCacheKey` and `diskCacheKey` values based on `scanResult.timestamp`.
