# API & Network Architecture

## 1. Verified External API Integrations

TomatoScan communicates with **Google Gemini AI** via the official Android client SDK:

- **Dependency**: `com.google.ai.client.generativeai:generativeai:0.3.0`
- **Wrapper Class**: `com.ml.tomatoscan.data.GeminiApi`
- **Configuration**: `com.ml.tomatoscan.config.GeminiConfig` + `BuildConfig`
- **Model**: `gemini-2.5-pro` (`BuildConfig.GEMINI_MODEL_NAME`)
- **Authentication**: API key loaded at build time from `local.properties` (`gemini.api.key` → `BuildConfig.GEMINI_API_KEY`).

> *Note on Firebase*: Firebase dependencies (`firebase-analytics`, `firebase-auth`, `firebase-firestore`, `firebase-storage`) and `FirebaseData.kt` are present in the project, but active runtime analysis and history storage do not invoke Firestore or Firebase Storage.

## 2. Deterministic Generation Configuration

To minimize non-deterministic phrasing across repeated diagnoses, `GeminiApi` initializes `GenerativeModel` with:
- `temperature = 0.0f`
- `topK = 1`
- `topP = 0.1f`

## 3. Request-Response Sequence

```mermaid
sequenceDiagram
    participant Pipe as AnalysisPipelineImpl
    participant Gem as GeminiApi
    participant Net as ConnectivityManager
    participant API as Google Gemini API (gemini-2.5-pro)

    Pipe->>Gem: isAvailable()
    Gem->>Net: Check NET_CAPABILITY_INTERNET & VALIDATED
    alt Online & API Key Configured
        opt Gemini Pre-Validation Enabled (user_prefs)
            Pipe->>Gem: validateIsTomatoLeaf(bitmap)
            Gem->>API: 512x512 image + YES/NO botanist prompt
            API-->>Gem: "YES" or "NO"
            Gem-->>Pipe: Pair(isTomatoLeaf, reason)
        end

        Note over Pipe: Run on-device YoloLeafDetector.detectLeaves()

        opt Gemini Pre-Validation Enabled
            Pipe->>Gem: validateClassification(croppedLeaf, yoloResult)
            Gem->>API: 512x512 cropped leaf + YOLO prediction prompt
            API-->>Gem: CORRECT / ACTUAL_CLASS / REASON
            Gem-->>Pipe: Triple(isCorrect, correctedClass, reason)
        end

        Pipe->>Gem: generateDiagnosticReport(croppedLeaf, finalClassification)
        Gem->>API: Cropped leaf + structured pathology report prompt
        API-->>Gem: 3-5 sentence formal report
        Gem-->>Pipe: Parsed DiagnosticReport
    else Offline, Unconfigured, or Exception
        Pipe->>Pipe: createFallbackReport(finalClassification)
        Note over Pipe: Returns offline YOLOv11-based DiagnosticReport
    end
```

## 4. Error Handling, Connectivity & Resilience

- **Pre-Flight Availability Check (`GeminiApi.isAvailable()`)**: Verifies that `BuildConfig.GEMINI_API_KEY` is non-blank and not a placeholder, `generativeModel` initialized successfully, and `ConnectivityManager` reports validated internet access.
- **Fail-Open Validation**: Both `validateIsTomatoLeaf()` and `validateClassification()` catch exceptions and return fail-open defaults (`Pair(true, ...)` / `Triple(true, null, ...)`) so transient network errors do not block on-device YOLOv11 analysis.
- **Automatic Offline Fallback**: If `generateDiagnosticReport()` fails or Gemini is unavailable, `AnalysisPipelineImpl` logs `AnalysisError.GeminiUnavailable` via `AnalysisErrorHandler` and generates an offline `DiagnosticReport` using `ModelInfoProvider.getDiseaseClassInfo()`.
- **Known Limitations**:
  - `GeminiConfig.MAX_RETRIES` (`3`) and `GeminiConfig.TIMEOUT_SECONDS` (`30L`) are defined as configuration constants but are not yet wired into an explicit coroutine `withTimeout` / exponential-backoff wrapper in `GeminiApi`.
  - The project uses `com.google.ai.client.generativeai:generativeai:0.3.0`, which Google has since superseded with newer Gemini SDKs (`firebase-ai` / `google-genai` via backend proxy).
