# System Architecture

This document describes the verified architecture of **TomatoScan** as implemented in the codebase, including high-level structure, end-to-end data flow, AI provider fallback routing, security boundaries, and component responsibilities.

---

## A. High-Level System Architecture

```mermaid
flowchart TB
    subgraph UI["Presentation Layer (Jetpack Compose + Material 3)"]
        Dash["DashboardScreen"]
        Anal["AnalysisScreen\n(CameraX • Gallery • TTS • Active AI Badge)"]
        Hist["HistoryScreen"]
        Stat["AnalyticsScreen\n(MPAndroidChart)"]
        Sett["SettingsScreen\n(Gemini API Key • Local Llama • Status)"]
    end

    subgraph VM["State & ViewModel Layer (MVVM + StateFlow)"]
        TSVM["TomatoScanViewModel\n(scanResult • isLoading • aiProviderStatus)"]
        UVM["UserViewModel\n(profile • theme • locale • credential/Llama config)"]
    end

    subgraph Core["Application & Pipeline Layer"]
        Pipe["AnalysisPipelineImpl"]
        Qual["ImageQualityValidator\n& ImagePreprocessor"]
        ErrH["AnalysisErrorHandler\n& ModelPerformanceMonitor"]
    end

    subgraph ML["On-Device Vision ML (LiteRT / TFLite)"]
        YOLO["YoloLeafDetector\n(tomato_yolo11s_best.tflite, 640x640)"]
    end

    subgraph AI["AI Provider Abstraction & Routing"]
        Router["AiProviderRouter\n(Primary/Secondary Failover & Recovery)"]
        Conn["AndroidConnectivityChecker"]
        HW["AndroidHardwareChecker"]
        Gem["GeminiApi\n(DiagnosticAiProvider — Primary)"]
        Llama["LocalLlamaProvider\n& LlamaRuntimeDetector — Secondary"]
        KB["DiseaseKnowledgeBase\n(Offline Deterministic Fallback)"]
    end

    subgraph Sec["Security Components"]
        Cred["SecureCredentialManager\n(AES-256-GCM Encrypted Prefs)"]
        AKS[("Android Keystore\n(OS-Managed AES-256 Key)")]
        San["CredentialSanitizer\n& AiErrorClassifier"]
    end

    subgraph Data["Local Data Storage"]
        Cache["ResultCacheImpl\n(PerceptualHash 8x8 DCT)"]
        Repo["HistoryRepository\n& ImageStorageHelper"]
        Room[("Room SQLite DB v3\nanalysis_results • result_cache")]
        Prefs[("SharedPreferences\nuser_prefs • llama_runtime_prefs")]
    end

    UI --> VM
    TSVM --> Pipe
    TSVM --> Repo
    TSVM --> Router
    UVM --> Cred
    UVM --> Prefs

    Pipe --> Cache
    Pipe --> Qual
    Pipe --> YOLO
    Pipe --> Router
    Pipe --> ErrH

    Router --> Conn
    Router --> HW
    Router --> Cred
    Router --> Gem
    Router --> Llama
    Pipe --> KB

    Gem --> Cred
    Gem --> San
    Cred --> AKS

    Cache --> Room
    Repo --> Room
```

---

## B. End-to-End Data Flow Diagram

```mermaid
flowchart TD
    Input["User Input\n(CameraX Live Capture or Gallery Image)"]
    Decode["Software ARGB_8888 Bitmap Decoding\n(Avoids Android 9+ HARDWARE Bitmap crash)"]
    CacheCheck{"ResultCacheImpl\nPerceptual Hash Match?\n(7-day TTL, 100-entry LRU)"}
    QualityGate{"ImageQualityValidator\nResolution • Brightness • Blur OK?"}
    PreVal{"Gemini Configured & Online?\nAutomatic Leaf Pre-Validation"}
    YOLO["YoloLeafDetector\nSingle-Pass YOLOv11s TFLite (640x640)\nDetect Leaf + NMS + 6-Class Probabilities"]
    ConfGate{"Detection >= 0.60 &\nClassification >= 0.50?"}
    Router["AiProviderRouter\nSelect Active AI Provider"]
    Gemini["Google Gemini\n(gemini-2.5-pro, timeout + bounded retry)"]
    LocalLlama["Local Llama (Offline)\n(127.0.0.1 Ollama / llama.cpp)"]
    FallbackKB["On-Device YOLOv11 +\nDiseaseKnowledgeBase Report"]
    Parse["Response Processing & Output Validation\n(DiagnosticReport + aiProvider tag)"]
    Persist["Persist to Room DB (HistoryRepository)\n& Cache Report (ResultCacheImpl)"]
    Render["Jetpack Compose UI\n(DiagnosticReportCard + TTS Readout)"]
    ErrorUI["User-Friendly Error State\n(NoLeafDetected / PoorImageQuality / LowConfidence)"]

    Input --> Decode --> CacheCheck
    CacheCheck -- "Cache Hit" --> Render
    CacheCheck -- "Cache Miss" --> QualityGate
    QualityGate -- "Fail" --> ErrorUI
    QualityGate -- "Pass" --> PreVal
    PreVal -- "Rejected (Not Tomato Leaf)" --> ErrorUI
    PreVal -- "Confirmed / Skipped (Offline or Unconfigured)" --> YOLO
    YOLO --> ConfGate
    ConfGate -- "Below Threshold" --> ErrorUI
    ConfGate -- "Pass" --> Router
    Router -- "Online + Valid Key" --> Gemini
    Router -- "Offline / Transient Failure + Llama Ready" --> LocalLlama
    Router -- "No AI Provider Available / Auth Error Notice" --> FallbackKB
    Gemini --> Parse
    LocalLlama --> Parse
    FallbackKB --> Parse
    Parse --> Persist --> Render
```

---

## C. AI Provider Fallback & Recovery Diagram

```mermaid
flowchart TD
    Start["Diagnostic Report Request\n(attemptedProviders = empty)"]
    KeyCheck{"Valid Non-Empty Gemini API Key\nin SecureCredentialManager?"}
    AuthCache{"Unresolved Gemini\nAuth Error Cached?"}
    NetCheck{"Internet Connectivity\nAvailable?"}
    CallGemini["Invoke GeminiApi\n(On-demand decrypt, 25s timeout,\nmax 2 retries on transient errors only)"]
    GemResult{"Gemini Result"}
    Classify{"AiErrorClassifier\nAuth / Security Error?"}
    AuthFail["Cache Auth Error\nUpdate Status = NONE (Auth Error)\nNEVER mask as offline connectivity"]
    LlamaCheck{"Local Llama Runtime &\nModel Installed on 127.0.0.1?"}
    CallLlama["Invoke LocalLlamaProvider\n(Dispatchers.IO, bounded timeout)"]
    LlamaResult{"Local Llama Result"}
    SuccessGem["Return Success (Google Gemini)\nActive Provider = GEMINI"]
    SuccessLlama["Return Success (Local Llama)\nActive Provider = LOCAL_LLAMA"]
    NoProvider["Return Explicit Failure:\nNo AI Provider Available\nPipeline builds On-Device YOLOv11 +\nDiseaseKnowledgeBase Report with Notice"]
    Recover["Connectivity Restored OR\nUser Updates API Key in Settings\n-> onCredentialsUpdated() / refreshStatus()\n-> Automatic Recovery to Google Gemini"]

    Start --> KeyCheck
    KeyCheck -- "No (Auto-Disabled)" --> LlamaCheck
    KeyCheck -- "Yes (Auto-Enabled)" --> AuthCache
    AuthCache -- "Yes (Skip redundant API call)" --> AuthFail
    AuthCache -- "No" --> NetCheck
    NetCheck -- "Offline (Skip wasted call)" --> LlamaCheck
    NetCheck -- "Online" --> CallGemini
    CallGemini --> GemResult
    GemResult -- "Success" --> SuccessGem
    GemResult -- "Failure" --> Classify
    Classify -- "Yes (401/403/API_KEY_INVALID/SSL)" --> AuthFail
    Classify -- "No (Connectivity/Timeout/429/5xx)" --> LlamaCheck
    LlamaCheck -- "Yes (Attempt <= 1)" --> CallLlama
    LlamaCheck -- "No" --> NoProvider
    CallLlama --> LlamaResult
    LlamaResult -- "Success" --> SuccessLlama
    LlamaResult -- "Failure" --> NoProvider
    AuthFail -. "Key Updated" .-> Recover
    SuccessLlama -. "Network Restored" .-> Recover
```

---

## D. Security Architecture & Trust Boundaries

```mermaid
flowchart LR
    subgraph UserBoundary["User Input Boundary (SettingsScreen)"]
        KeyInput["Gemini API Key Input\n(PasswordVisualTransformation)"]
    end

    subgraph AppProcess["Android App Sandbox (Private Process)"]
        Sanitizer["CredentialSanitizer\nFormat Validation & Log Redaction"]
        CredMgr["SecureCredentialManager\nOn-Demand Decrypt Only\nNo BuildConfig / Static Plaintext"]
        Cipher["AesGcmCipher\nAES-256-GCM (96-bit Random IV +\n128-bit Auth Tag)"]
        EncPrefs[("tomatoscan_secure_credentials.xml\nMODE_PRIVATE\nExcluded from Cloud Backup & Device Transfer")]
        GeminiClient["GeminiApi\nAuthenticated HTTPS/TLS Request"]
        LlamaClient["LocalLlamaProvider\nStrict Loopback Guard\n(127.0.0.1 / localhost / ::1 only)"]
    end

    subgraph OSBoundary["Android OS Security Boundary"]
        Keystore[("Android Keystore\nHardware-Backed / TEE AES-256 Master Key\nNever Exported to App Storage")]
    end

    subgraph ExternalBoundary["External Cloud Boundary"]
        GoogleAPI["Google Gemini API\n(HTTPS / TLS)"]
    end

    KeyInput --> Sanitizer --> CredMgr
    CredMgr <--> Cipher
    Cipher <--> Keystore
    CredMgr <--> EncPrefs
    CredMgr -- "Decrypted only during request" --> GeminiClient
    GeminiClient -- "TLS + API Key" --> GoogleAPI
    GeminiClient -- "Errors scrubbed" --> Sanitizer
```

### Key Security Principles Implemented
- **Zero Build-Time Secrets**: `GEMINI_API_KEY` and `ENABLE_GEMINI` are completely removed from `app/build.gradle.kts` (`BuildConfig`), ensuring compiled APKs contain no plaintext API keys.
- **Separation of Key & Ciphertext**: The AES-256 master key is generated and retained inside the OS-managed `AndroidKeyStore` (`KeyGenParameterSpec`). Only `Base64(IV || ciphertext || GCM auth tag)` is written to `tomatoscan_secure_credentials.xml`.
- **Backup Exclusion**: `backup_rules.xml` and `data_extraction_rules.xml` explicitly exclude `tomatoscan_secure_credentials.xml` from Android Auto Backup and device-to-device transfers.
- **Log & Error Sanitization**: `CredentialSanitizer.sanitize()` scrubs `AIza...` keys, query-string `key=...` parameters, and `Bearer` tokens from all logged and displayed error messages.
- **Local Model Privacy Boundary**: `LlamaRuntimeDetector.isLocalEndpoint()` restricts local Llama HTTP calls strictly to loopback addresses (`127.0.0.1`, `localhost`, `::1`), preventing accidental transmission of diagnostic data to untrusted remote hosts.
- **Production Note for Developer-Owned Keys**: TomatoScan uses a Bring-Your-Own-Key (BYOK) model for optional Gemini access. If a future deployment distributes a developer-owned Gemini API key, a **backend proxy** (or Firebase AI Logic with App Check) must be introduced rather than shipping credentials inside client APKs.

---

## E. Component Architecture & Responsibilities

| Package / Component | Responsibility | Key Dependencies |
| :--- | :--- | :--- |
| `ui/screens/` (`SettingsScreen`, `AnalysisScreen`, `DashboardScreen`, `HistoryScreen`, `AnalyticsScreen`) | Jetpack Compose Material 3 UI, CameraX capture, TTS readout, live AI provider status display, masked API key entry | `TomatoScanViewModel`, `UserViewModel` |
| `ui/components/DiagnosticReportCard` | Renders structured diagnosis, symptoms, confidence, recommendations, and active `aiProvider` badge | `DiagnosticReport` |
| `viewmodels/TomatoScanViewModel` | Orchestrates scan execution, exposes `StateFlow` for scan results, loading, errors, and `aiProviderStatus`, manages TFLite cleanup in `onCleared()` | `AnalysisPipelineImpl`, `AiProviderRouter`, `HistoryRepository` |
| `viewmodels/UserViewModel` | Manages user profile, theme, language, encrypted Gemini API key status, and Local Llama endpoint/model preferences | `SecureCredentialManager`, `LlamaConfig`, `SharedPreferences` |
| `analysis/AnalysisPipelineImpl` | Executes 4-stage pipeline: cache check → quality gate → optional Gemini pre-validation → YOLOv11 detection/classification → routed AI report generation | `YoloLeafDetector`, `AiProviderRouter`, `ResultCacheImpl`, `DiseaseKnowledgeBase` |
| `ml/YoloLeafDetector` | On-device LiteRT/TFLite YOLOv11s 6-class tomato leaf detection, NMS (`IoU=0.45`), and leaf cropping | `com.google.ai.edge.litert`, `tomato_yolo11s_best.tflite` |
| `ai/AiProviderRouter` | Primary/secondary provider selection, connectivity recovery, auth-error caching, and single-attempt loop prevention | `CredentialStore`, `ConnectivityChecker`, `DiagnosticAiProvider` |
| `ai/AiErrorClassifier` | Maps exceptions and HTTP codes to `AiErrorCategory`, separating non-fallback authentication errors from transient connectivity/timeout failures | `CredentialSanitizer` |
| `ai/LocalLlamaProvider` & `LlamaRuntimeDetector` | Probes local Ollama / llama.cpp loopback runtimes and local `.gguf` directories, checks device RAM via `AndroidHardwareChecker`, and runs non-blocking offline report generation on `Dispatchers.IO` | `LlamaConfig`, `DeviceHardwareChecker`, `HttpURLConnection` |
| `data/GeminiApi` | Implements `DiagnosticAiProvider` for Google Gemini (`gemini-2.5-pro`) with on-demand key decryption, `withTimeout`, and bounded exponential-backoff retry | `CredentialStore`, `AiErrorClassifier`, `com.google.ai.client.generativeai` |
| `security/SecureCredentialManager` & `AesGcmCipher` | Hardware/OS-backed AES-256-GCM encryption and on-demand decryption of local API credentials | `AndroidKeyStore`, `SharedPreferences` |
| `data/database/` & `HistoryRepository` & `ResultCacheImpl` | Room SQLite v3 persistence (`analysis_results`, `result_cache`), perceptual-hash caching, and image storage | Room `2.6.1`, `PerceptualHash` |
