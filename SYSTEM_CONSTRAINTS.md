# System Constraints

This document identifies the verified and anticipated technical, hardware, network, software, security, and performance constraints of **TomatoScan**. Unmeasured figures are explicitly labeled as **unverified estimates** rather than invented benchmarks.

---

## A. Hardware Constraints

| Constraint | Details & Verification Status |
| :--- | :--- |
| **RAM — Core App + On-Device YOLOv11s** | **Verified model size**: `tomato_yolo11s_best.tflite` is bundled in `app/src/main/assets/`. Runs on CPU (4 threads) via LiteRT `1.0.1`. Typical Android devices with ≥ 2 GB RAM can run the core YOLOv11s pipeline, though peak memory spikes can occur when decoding high-resolution CameraX images (mitigated by resizing and recycling intermediate bitmaps). |
| **RAM — Local Llama Offline Fallback** | **Unverified on-device benchmark (policy threshold)**: `DeviceHardwareProfile` recommends **≥ 4 GB total device RAM** (`3800 MB`) and **≥ 1.2 GB available RAM** (`1200 MB`) for quantized 1B–3B Q4_K_M Llama models. Devices flagged as `ActivityManager.isLowRamDevice` are warned that local LLM inference is not recommended; on-device YOLOv11 + `DiseaseKnowledgeBase` remains fully functional. |
| **Processor (CPU)** | On-device YOLOv11s runs on 4 CPU threads (`TFLite`/LiteRT). Local Llama inference speed is heavily CPU-bound on mobile ARM64 SoCs without dedicated NPU/GPU delegation. |
| **GPU Availability** | `litert-gpu:1.0.1` is included as a dependency, but mobile GPU delegates vary widely across Android chipsets (Qualcomm Adreno, ARM Mali, MediaTek) and may fall back to CPU execution. Local Llama GPU acceleration depends on the user's external local runtime (e.g., Vulkan/OpenCL support in llama.cpp/Ollama). |
| **Storage Requirements** | **Verified**: App APK includes the bundled YOLOv11s `.tflite` model and Room SQLite scan history/thumbnails. **Anticipated**: Optional local Llama GGUF models require **~0.8 GB – 2.5 GB** of free device storage per quantized 1B–3B model; TomatoScan **never** downloads these automatically without user consent. |

---

## B. Network Constraints

| Constraint | Details |
| :--- | :--- |
| **Internet Requirement for Google Gemini** | Google Gemini (`gemini-2.5-pro`) requires validated internet connectivity (`NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED`). When offline, `AiProviderRouter` skips Gemini immediately without issuing wasted network calls. |
| **Offline Inference Limitations** | Offline mode relies on on-device YOLOv11s (`tomato_yolo11s_best.tflite`) for leaf detection and 6-class disease classification, paired with either **Local Llama** (if installed and running on `127.0.0.1`) or the deterministic **`DiseaseKnowledgeBase`** fallback. Standard text-only local Llama models cannot perform visual tomato-leaf pre-validation; YOLOv11 handles visual detection offline. |
| **Connection & Timeout Handling** | `GeminiApi` enforces a **25-second per-request timeout** (`GeminiConfig.TIMEOUT_MS`) with at most **2 exponential-backoff retries** (`800 ms`, `1600 ms`) for transient connectivity/timeout/5xx errors only. `LlamaRuntimeDetector` uses a **1.5-second health-check timeout** and `LocalLlamaProvider` enforces a **3-second connect / 25-second read timeout** on `Dispatchers.IO`. |

---

## C. Software Constraints

| Constraint | Details |
| :--- | :--- |
| **Operating System Compatibility** | **Verified (`app/build.gradle.kts`)**: Android `minSdk = 24` (Android 7.0 Nougat), `compileSdk = 35`, `targetSdk = 35`. Note: Android Lint currently flags 3 pre-existing `[NewApi]` calls targeting API 26 (`AnalysisCache.kt`, `ImageQualityValidator.kt`) that should be guarded for strict API 24–25 compatibility. |
| **Build & Toolchain Dependencies** | **Verified**: Kotlin `2.0.21`, Android Gradle Plugin `8.13.0`, Gradle `8.13`, **JDK 17** required for builds (JDK 25 fails Gradle 8.13), JVM Target `11`. |
| **AI Runtime Compatibility** | **Verified**: Google Generative AI Android SDK (`com.google.ai.client.generativeai:generativeai:0.3.0` — legacy client SDK). Local Llama fallback expects a local loopback runtime exposing either Ollama (`/api/tags`, `/api/generate`) or OpenAI-compatible llama.cpp server (`/v1/models`, `/v1/chat/completions`) endpoints on `127.0.0.1` / `localhost`. |
| **Model Installation Requirements** | The YOLOv11s TFLite model is bundled inside `app/src/main/assets/`. Local Llama models are **not bundled** in the APK and must be installed and started separately by the user if offline LLM text generation is desired. |

---

## D. Security Constraints

| Constraint | Details |
| :--- | :--- |
| **API Credential Protection Limitations** | User-entered Gemini API keys are encrypted with AES-256-GCM using an OS-managed `AndroidKeyStore` key and excluded from cloud backups. However, on a **rooted or compromised Android device**, an attacker with root privileges inspecting process memory at the exact moment of an API call can still intercept the decrypted key in RAM. |
| **Local Application Trust Boundaries** | Client-side Android applications cannot securely protect a **developer-owned** API key embedded in the APK. For any future distribution using a developer-owned key, a backend proxy (or Firebase AI Logic + App Check) is mandatory. |
| **Data Privacy Considerations** | On-device YOLOv11s, Room history, and Local Llama (`127.0.0.1`) keep all leaf images and diagnostic records strictly local. When Google Gemini is configured and online, cropped leaf images and prompts are transmitted over HTTPS to Google's Gemini API subject to Google's terms and privacy policies. |
| **Third-Party Service Dependencies** | Cloud AI availability, rate limits, pricing, and model deprecation (`gemini-2.5-pro`) depend on Google's external API service. `app/google-services.json` is currently tracked in Git (low-to-medium hygiene finding documented in `docs/security/security-overview.md`). |
| **Release Build Hardening** | `app/build.gradle.kts` currently sets `isMinifyEnabled = false` for `release` builds and defines no release `signingConfig`. |

---

## E. Performance Constraints

| Constraint | Details & Verification Status |
| :--- | :--- |
| **AI Response Latency (Gemini)** | **Unverified (network-dependent)**: Cloud latency varies with mobile signal quality and Google API load, bounded by the 25-second timeout per attempt. Repeated scans of the same/near-identical image bypass inference entirely via `ResultCacheImpl` (8×8 DCT perceptual hash). |
| **Local Model Inference Speed** | **Unverified on-device benchmark**: Local Llama token generation speed varies significantly by device SoC, quantization level (e.g., Q4_K_M vs Q8_0), and thermal throttling. Output is capped at `220` tokens (`num_predict` / `max_tokens`) and executed off the main thread (`Dispatchers.IO`) to keep the UI responsive. |
| **Memory Consumption** | **Unverified live profiling**: High-resolution camera bitmaps + 640×640 float32 YOLOv11 tensor buffers + optional local Llama server memory footprint can trigger Android low-memory killer (LMK) on devices with < 4 GB RAM. |
| **Concurrent Processing Limitations** | `AnalysisPipelineImpl` processes one leaf scan at a time per `TomatoScanViewModel` invocation; running multiple simultaneous local LLM + TFLite inferences on mobile hardware is intentionally avoided to prevent OOM and thermal throttling. |
