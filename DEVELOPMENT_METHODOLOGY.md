# Development Methodology

This document describes the **actual development methodology** observed in the **TomatoScan** repository (verified via Git history, `.kiro/specs/`, and source artifacts) and clearly distinguishes **verified historical practices** from **recommended future practices**.

---

## 1. Identified Development Methodology

Based on repository evidence (35+ Git commits across `main` and feature branches such as `feature/polish-history-and-storage` and `feature/theme-and-language-support`, plus specification documents in `.kiro/specs/`):

- **Primary Methodology Used**: **Iterative, Feature-Driven & Specification-Assisted Agile Development**
  - Features were delivered incrementally in vertical slices: core CameraX/gallery capture → TFLite/YOLOv11 model integration → Room database persistence & migrations (`v1 → v2 → v3`) → Gemini AI integration → localization (EN/TL/CEB) & theming → database export → YOLO11s model upgrade → security & offline fallback hardening.
  - Major architectural milestones (such as the 3-stage leaf analysis pipeline and YOLOv11 model upgrade) were planned using structured requirements, design, and task specifications under `.kiro/specs/`.
- **Was Test-Driven Development (TDD) Used?**
  - **No.** Git history confirms that **TDD was not followed** during initial development. Automated tests (`ImagePreprocessorTest`, `IntegrationTestSuite`, and the new `CredentialSecurityTest`, `AiErrorClassifierTest`, and `AiProviderRouterTest`) were authored **after or alongside** implementation to validate behavior and prevent regressions, rather than strictly test-first ("red-green-refactor").

---

## 2. Verified Development Lifecycle Practices

### 2.1 Requirement Identification
- **Verified**: Problem framing focused on smallholder farmers and home growers needing offline-capable foliar tomato disease identification across 6 conditions (Bacterial Spot, Early Blight, Late Blight, Septoria Leaf Spot, Tomato Mosaic Virus, and Healthy).
- **Verified**: Functional and non-functional requirements were captured in `.kiro/specs/tomato-leaf-analysis-agent/requirements.md` and `.kiro/specs/yolov11-model-upgrade/requirements.md`.

### 2.2 System Planning & Architecture
- **Verified**: Layered single-module Android MVVM architecture with explicit separation between Jetpack Compose UI, ViewModels (`StateFlow`), `AnalysisPipeline`, on-device ML (`YoloLeafDetector`), AI provider routing (`AiProviderRouter`), security (`SecureCredentialManager`), and Room SQLite persistence.
- **Verified**: On-device ML models were trained iteratively in Google Colab notebooks (`Tomato_Training_20_Epochs_Colab.ipynb`, `Tomato_Training_30_Epochs_Colab.ipynb`, `Tomato_Training_Enhanced_For_App.ipynb`, `TomatoScan_YOLO11s_Best_Accuracy_Colab.ipynb`) and exported to TensorFlow Lite / LiteRT (`tomato_yolo11s_best.tflite`).

### 2.3 Implementation Process
- **Verified**: Kotlin (`2.0.21`) + Jetpack Compose (Material 3) with Kotlin Coroutines (`Dispatchers.Default` for ML/pipeline orchestration, `Dispatchers.IO` for Room, file I/O, and network/local-LLM requests).
- **Verified**: Manual dependency injection via `ViewModelProvider.Factory` and constructor injection with default implementations so core components (`CredentialStore`, `ConnectivityChecker`, `DiagnosticAiProvider`) remain unit-testable without requiring a full DI framework rewrite.
- **Verified**: Transparent AI-assisted engineering support (documented in `docs/DEVELOPER_CONTRIBUTIONS.md`), with the repository owner retaining decision-making authority over requirements, model training, device verification, and acceptance.

### 2.4 Testing Procedures
- **Verified**:
  - **JVM Unit Tests (`:app:testDebugUnitTest`)** using JUnit 4 + Robolectric for fast, deterministic verification of image preprocessing, AES-256-GCM encryption/tamper detection, credential sanitization, AI error classification, and AI provider fallback/recovery routing.
  - **Instrumented Integration Tests (`app/src/androidTest/`)** compiled via `:app:compileDebugAndroidTestKotlin` and designed for execution on physical devices or emulators (`:app:connectedDebugAndroidTest`).
  - **Manual On-Device Testing**: Live device verification of all 5 tomato diseases using the YOLO11s model (evidenced by live screenshots in `docs/screenshots/test_*.png`).

### 2.5 Debugging and Validation
- **Verified**: Systematic root-cause debugging evidenced in Git history:
  - Resolving Android 9+ `Bitmap.Config.HARDWARE` pixel-access crashes by enforcing software `ARGB_8888` bitmaps before TFLite tensor conversion.
  - Eliminating duplicate `detectLeaves()` invocations in `AnalysisPipelineImpl` to halve on-device inference latency.
  - Fixing Coil thumbnail cache collisions in `HistoryScreen` via custom `DatabaseImageFetcher` and deterministic cache keys.
  - Adding `ModelPerformanceMonitor` and `AnalysisErrorHandler` for structured runtime diagnostics.

### 2.6 Code Review Practices
- **Verified**: Single-developer repository with feature-branch merges and AI-assisted static audits (`docs/TECHNICAL_EVALUATION.md`, `docs/security/security-overview.md`). No formal multi-reviewer GitHub Pull Request gate or automated CI pipeline is currently enforced in the repository.

### 2.7 Security Considerations
- **Verified (Implemented)**:
  - Removed build-time `BuildConfig.GEMINI_API_KEY` embedding so no plaintext API key is compiled into APK binaries.
  - Added `SecureCredentialManager` using OS-managed **Android Keystore** AES-256-GCM authenticated encryption, with on-demand decryption and zero static plaintext caching.
  - Excluded `tomatoscan_secure_credentials.xml` from Android cloud backup and device transfer (`backup_rules.xml`, `data_extraction_rules.xml`).
  - Added `CredentialSanitizer` to scrub API keys and bearer tokens from logs and exception messages.
  - Restricted local Llama runtime probing to loopback (`127.0.0.1` / `localhost` / `::1`) to prevent accidental data exfiltration.

### 2.8 Maintenance and Improvement Processes
- **Verified**: Explicit Room database migrations (`MIGRATION_1_2`, `MIGRATION_2_3`) to preserve user scan history across schema updates; backward-compatible JSON serialization in `DiagnosticReportConverter`.

---

## 3. Recommended Future Practices (Not Yet Implemented)

To mature the engineering process for production release, the following practices are recommended:

1. **Automated CI/CD Pipeline (GitHub Actions)**: Run `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:compileDebugAndroidTestKotlin`, and Android Lint on every push and pull request.
2. **Pull Request & Peer Review Policy**: Require branch protection on `main` with mandatory review and passing CI checks.
3. **Secret Scanning Pre-Commit Hooks**: Add `gitleaks` or `trufflehog` in CI and local pre-commit hooks to prevent accidental credential commits (and remove tracked `app/google-services.json` in favor of a template).
4. **Release Hardening**: Enable R8 minification (`isMinifyEnabled = true`, `isShrinkResources = true`), configure externalized release signing, and resolve the 3 pre-existing Android Lint `[NewApi]` warnings.
5. **Backend Proxy for Developer-Owned Keys**: If TomatoScan ever distributes a developer-owned Gemini API key rather than user-provided keys (BYOK), route all cloud AI requests through a backend proxy (or Firebase AI Logic + App Check) rather than shipping credentials to client devices.
