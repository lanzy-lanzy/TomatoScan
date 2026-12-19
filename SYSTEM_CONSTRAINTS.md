# System Constraints

This document identifies the verified and anticipated technical, hardware, network, software, security, and performance constraints of **TomatoScan**. Unmeasured figures are explicitly labeled as **unverified estimates** rather than invented benchmarks.

---

## A. Hardware Constraints

| Constraint | Details & Verification Status |
| :--- | :--- |
| **RAM — Core App + On-Device YOLOv11s TFLite** | **Verified model asset**: `tomato_yolo11s_best.tflite` is bundled in `app/src/main/assets/` and executes on CPU (4 threads) via LiteRT `1.0.1`. Typical Android devices with ≥ 2 GB RAM can run the on-device YOLOv11s pipeline, though peak memory spikes can occur when decoding high-resolution CameraX images (mitigated by resizing and recycling intermediate bitmaps). |
| **Processor (CPU)** | On-device YOLOv11s runs on 4 CPU threads via LiteRT/TFLite. Inference latency scales with mobile ARM64 CPU clock speed and thermal state. |
| **GPU Availability** | `litert-gpu:1.0.1` is included as a dependency, but mobile GPU delegates vary across Android chipsets (Qualcomm Adreno, ARM Mali, MediaTek) and may fall back to CPU execution. |
| **Storage Requirements** | **Verified**: App APK bundles `tomato_yolo11s_best.tflite` and stores scan history/thumbnails in Room SQLite and internal storage (`filesDir/analysis_images/`). No multi-GB external LLM model weights are required for offline operation because offline diagnosis is powered by on-device YOLOv11s TFLite + `DiseaseKnowledgeBase`. |

---

## B. Network Constraints

| Constraint | Details |
| :--- | :--- |
| **Internet Requirement for Google Gemini** | Google Gemini (`gemini-2.5-pro`) requires validated internet connectivity (`NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED`). When offline, `AiProviderRouter` skips Gemini immediately with zero wasted network calls. |
| **Offline Inference Limitations** | Offline mode relies on on-device YOLOv11s (`tomato_yolo11s_best.tflite`) for leaf detection and 6-class disease classification, paired with the deterministic **`DiseaseKnowledgeBase`** for symptoms, treatment options, and prevention advice. Cloud-only visual pre-validation (rejecting non-tomato objects via Gemini vision) is skipped offline; YOLOv11 detection confidence (`>= 0.60`) acts as the offline gate. |
| **Connection & Timeout Handling** | `GeminiApi` enforces a **25-second per-request timeout** (`GeminiConfig.TIMEOUT_MS`) with at most **2 exponential-backoff retries** (`800 ms`, `1600 ms`) for transient connectivity/timeout/5xx errors only. Authentication errors are never retried. |

---

## C. Software Constraints

| Constraint | Details |
| :--- | :--- |
| **Operating System Compatibility** | **Verified (`app/build.gradle.kts`)**: Android `minSdk = 24` (Android 7.0 Nougat), `compileSdk = 35`, `targetSdk = 35`. Note: Android Lint currently flags 3 pre-existing `[NewApi]` calls targeting API 26 (`AnalysisCache.kt`, `ImageQualityValidator.kt`) that should be guarded for strict API 24–25 compatibility. |
| **Build & Toolchain Dependencies** | **Verified**: Kotlin `2.0.21`, Android Gradle Plugin `8.13.0`, Gradle `8.13`, **JDK 17** required for builds (JDK 25 fails Gradle 8.13), JVM Target `11`. |
| **AI Runtime Compatibility** | **Verified**: LiteRT `1.0.1` (`com.google.ai.edge.litert`) + TensorFlow Lite Support `0.4.4` for on-device YOLOv11s inference; Google Generative AI Android SDK (`com.google.ai.client.generativeai:generativeai:0.3.0`) for optional cloud Gemini reports. |
| **Model Installation Requirements** | `tomato_yolo11s_best.tflite` is bundled inside `app/src/main/assets/` — offline inference works immediately after app installation with no additional downloads. |

---

## D. Security Constraints

| Constraint | Details |
| :--- | :--- |
| **API Credential Protection Limitations** | User-entered Gemini API keys are encrypted with AES-256-GCM using an OS-managed `AndroidKeyStore` key and excluded from cloud backups. However, on a **rooted or compromised Android device**, an attacker with root privileges inspecting process memory at the exact moment of an API call can still intercept the decrypted key in RAM. |
| **Local Application Trust Boundaries** | Client-side Android applications cannot securely protect a **developer-owned** API key embedded in the APK. For any future distribution using a developer-owned key, a backend proxy (or Firebase AI Logic + App Check) is mandatory. |
| **Data Privacy Considerations** | On-device YOLOv11s TFLite and Room history keep all leaf images and diagnostic records strictly local. When Google Gemini is configured and online, cropped leaf images and prompts are transmitted over HTTPS to Google's Gemini API subject to Google's terms and privacy policies. |
| **Third-Party Service Dependencies** | Cloud AI availability, rate limits, pricing, and model deprecation (`gemini-2.5-pro`) depend on Google's external API service. `app/google-services.json` is currently tracked in Git (low-to-medium hygiene finding documented in `docs/security/security-overview.md`). |
| **Release Build Hardening** | `app/build.gradle.kts` currently sets `isMinifyEnabled = false` for `release` builds and defines no release `signingConfig`. |

---

## E. Performance Constraints

| Constraint | Details & Verification Status |
| :--- | :--- |
| **AI Response Latency (Gemini)** | **Unverified (network-dependent)**: Cloud latency varies with mobile signal quality and Google API load, bounded by the 25-second timeout per attempt. Repeated scans of the same/near-identical image bypass inference entirely via `ResultCacheImpl` (8×8 DCT perceptual hash). |
| **On-Device TFLite Inference Speed** | **Unverified live benchmark in this headless environment**: Runs in a single pass (`YoloLeafDetector`) on `Dispatchers.Default` so the Compose UI thread stays responsive. Target budget in `AnalysisPipelineImpl` is `< 2 seconds` for TFLite inference and `< 5 seconds` end-to-end. |
| **Memory Consumption** | **Unverified live profiling**: High-resolution camera bitmaps + 640×640 float32 YOLOv11 tensor buffers require careful bitmap lifecycle management; intermediate bitmaps are recycled and interpreters are closed in `TomatoScanViewModel.onCleared()`. |
| **Concurrent Processing Limitations** | `AnalysisPipelineImpl` processes one leaf scan at a time per `TomatoScanViewModel` invocation to prevent OOM and thermal throttling on mobile devices. |
