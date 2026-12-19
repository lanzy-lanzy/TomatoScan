# Testing Strategy & Verification Report

This document defines the testing strategy for **TomatoScan**, documents the **actual automated test results executed in this environment**, and clearly distinguishes verified coverage from remaining limitations requiring on-device or manual verification.

> **Reliability Statement**: No software system or client-side security mechanism is foolproof. Reliability and security in TomatoScan are demonstrated through automated test evidence, explicit failure-mode handling, and documented trust boundaries rather than absolute claims.

---

## 1. Testing Pyramid & Scope

| Layer | Framework / Runner | Scope | Execution Status |
| :--- | :--- | :--- | :--- |
| **JVM Unit Tests** (`app/src/test/`) | JUnit `4.13.2`, Robolectric `4.11.1` (API 26) | AES-256-GCM encryption & tamper detection, credential sanitization, Gemini auto-enable/disable logic, AI error classification, primary/secondary AI provider fallback & recovery routing, hardware profile thresholds, image preprocessing | **EXECUTED & PASSED (30/30)** |
| **Instrumented Compilation** (`app/src/androidTest/`) | Kotlin compiler (`:app:compileDebugAndroidTestKotlin`) | Verifies `IntegrationTestSuite`, `AnalysisPipelineIntegrationTest`, `ErrorScenarioIntegrationTest`, `ResultCacheIntegrationTest`, `PerformanceIntegrationTest` compile cleanly against current APIs | **EXECUTED & PASSED** |
| **On-Device Instrumented Tests** (`:app:connectedDebugAndroidTest`) | AndroidX JUnit `1.2.1`, Espresso `3.6.1`, Compose UI Test | End-to-end TFLite inference, Room DB persistence, real Android Keystore TEE/StrongBox operations, live CameraX | **NOT EXECUTED** (no Android device/emulator attached in this environment) |
| **Manual / Field Validation** | Physical Android device | Live camera disease detection (evidenced in `docs/screenshots/test_*.png`), real Google Gemini API key validation, live Local Llama runtime (`127.0.0.1`) inference | **REQUIRES MANUAL VERIFICATION** for new Settings/Llama flows |

---

## 2. Test Coverage by Requirement Area

### 2.1 Unit Testing
- `ExampleUnitTest` (1 test): JUnit baseline check.
- `ImagePreprocessorTest` (7 tests, Robolectric): Resizing to `640×640`, RGB color-space preservation, valid pixel ranges, software bitmap handling, quality retention.

### 2.2 API Key Security (`CredentialSecurityTest` — 7 tests)
- **AES-256-GCM Round-Trip**: Verifies plaintext API keys encrypt to non-plaintext ciphertext and decrypt accurately.
- **Random IV Uniqueness**: Verifies encrypting the same key twice yields distinct ciphertexts.
- **Tamper Detection**: Verifies flipping a bit in ciphertext/tag raises `GeneralSecurityException` (`AEADBadTagException`).
- **Wrong Key Rejection**: Verifies decryption with a different AES-256 key fails.
- **Log & Error Sanitization**: Verifies `CredentialSanitizer.sanitize()` redacts `AIza...` keys, `?key=...` query parameters, and `Bearer` tokens.
- **Input Validation**: Verifies empty, whitespace, short, and placeholder strings (`YOUR_API_KEY_HERE`, `PLACEHOLDER`) are rejected.
- **Encrypted Storage & Auto-Enable**: Verifies `SecureCredentialManager` never stores plaintext in `SharedPreferences`, never leaks key material in masked UI status, and automatically toggles `GeminiConfig.isEnabled(store)` based solely on key presence.

### 2.3 Error Handling & Classification (`AiErrorClassifierTest` — 7 tests)
- **Authentication / Security Failures**: `401`, `403`, `API_KEY_INVALID`, and `SSLHandshakeException` are classified as `AiErrorCategory.AUTHENTICATION` with `isFallbackEligible = false` and `isRetryable = false` (never silently masked as ordinary connectivity failures).
- **Connectivity & Timeout Failures**: `UnknownHostException`, `ConnectException`, and `SocketTimeoutException` are classified as `CONNECTIVITY` / `TIMEOUT` with `isFallbackEligible = true` and `isRetryable = true`.
- **Rate Limits & Server Errors**: `429` / `RESOURCE_EXHAUSTED` and `503` are classified as `RATE_LIMIT` / `SERVER_ERROR` with `isFallbackEligible = true`.
- **Secret Scrubbing**: Verifies API keys embedded inside thrown exception messages are redacted in `sanitizedDetail`.

### 2.4 AI Provider Switching, Offline Functionality & Recovery (`AiProviderRouterTest` — 8 tests)
- **Online + Valid Gemini Key**: Routes to `AiProviderType.GEMINI` primary (0 calls to Local Llama).
- **Offline + Local Llama Available**: Routes directly to `AiProviderType.LOCAL_LLAMA` with **0 wasted calls** to Gemini.
- **Gemini Transient Failure + Local Llama Available**: Automatically falls back to `LOCAL_LLAMA` on timeout/connectivity/5xx errors.
- **Gemini Auth Failure**: Surfaces `AUTHENTICATION` error transparently (0 silent fallbacks to Llama), caches the auth failure to avoid repeated failing API calls, and recovers once `onCredentialsUpdated()` is called after key replacement.
- **Connectivity Restoration Recovery**: Switches from `LOCAL_LLAMA` back to `GEMINI` automatically when connectivity returns and `refreshStatus()` / next analysis executes.
- **No Gemini + No Local Llama**: Returns an explicit `Failure` with a meaningful user-facing message.
- **Infinite Fallback Loop Prevention**: When both Gemini and Local Llama fail, verifies each provider is attempted **at most once** (`gemini.callCount == 1`, `llama.callCount == 1`).
- **Hardware Suitability Check**: Verifies `DeviceHardwareProfile` correctly distinguishes RAM-capable devices (`>= 4 GB` total / `>= 1.2 GB` available) from low-RAM devices.

### 2.5 Integration, Functional, Performance & Regression Testing
- **Integration & Functional (`app/src/androidTest/`)**: `AnalysisPipelineIntegrationTest`, `ErrorScenarioIntegrationTest`, and `ResultCacheIntegrationTest` cover end-to-end 6-class pipeline execution, non-leaf rejection, poor image quality handling, and perceptual-hash caching (compiled; requires Android device/emulator to execute).
- **Performance & Reliability**: `PerformanceIntegrationTest` verifies pipeline latency budgets on-device; `ModelPerformanceMonitor` tracks runtime inference statistics.
- **Regression Testing**: All 8 pre-existing JVM unit tests (`ExampleUnitTest` + `ImagePreprocessorTest`) and `androidTest` compilation were re-run after refactoring to confirm backward compatibility.

---

## 3. Verified Automated Test Results

Executed with **Eclipse Temurin JDK 17.0.13** (`JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.13.11-hotspot`):

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin --no-daemon
```

| Test Suite | Tests | Passed | Failed | Errors | Skipped | Duration |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `com.ml.tomatoscan.security.CredentialSecurityTest` | 7 | 7 | 0 | 0 | 0 | 0.413s |
| `com.ml.tomatoscan.ai.AiErrorClassifierTest` | 7 | 7 | 0 | 0 | 0 | 0.144s |
| `com.ml.tomatoscan.ai.AiProviderRouterTest` | 8 | 8 | 0 | 0 | 0 | 3.198s |
| `com.ml.tomatoscan.utils.ImagePreprocessorTest` | 7 | 7 | 0 | 0 | 0 | 1.498s |
| `com.ml.tomatoscan.ExampleUnitTest` | 1 | 1 | 0 | 0 | 0 | 0.003s |
| **Total JVM Unit Tests** | **30** | **30** | **0** | **0** | **0** | **5.256s** |

Additional build & security verification checks:
- **`:app:compileDebugAndroidTestKotlin`**: **PASS** (0 errors).
- **Generated `BuildConfig.java` Audit**: Verified `GEMINI_API_KEY` and `ENABLE_GEMINI` are completely absent from compiled build configuration.
- **Static Secret Scan (`git grep`)**: 0 exposed Google API keys (`AIza...`) in production source files.

---

## 4. Documented Testing Limitations & Manual Verification Checklist

1. **Android Keystore Hardware Backing**: JVM Robolectric tests substitute a deterministic AES-256 `KeyProvider`; real `AndroidKeyStore` TEE/StrongBox key generation and persistence must be verified on a physical Android device or emulator.
2. **Live Google Gemini API Integration**: End-to-end HTTP calls with a real valid key and a real revoked/invalid key require manual testing with live credentials (intentionally excluded from automated unit tests to avoid leaking keys or incurring quota).
3. **Live Local Llama Runtime**: End-to-end HTTP inference against a running Ollama (`127.0.0.1:11434`) or llama.cpp (`127.0.0.1:8080`) instance on an Android device requires manual verification with a user-installed GGUF model.
4. **Instrumented & Compose UI Tests**: `:app:connectedDebugAndroidTest` could not be executed in this headless Windows environment without a connected Android device/emulator.
