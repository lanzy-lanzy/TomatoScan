# Android Security Overview

This security review is based on static inspection of `AndroidManifest.xml`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `res/xml/*`, `.gitignore`, Git history, and all Kotlin source files.

## 1. Permissions Audit (`AndroidManifest.xml`)

| Permission | Purpose | Assessment |
| :--- | :--- | :--- |
| `CAMERA` | Live tomato leaf capture via CameraX | Requested at runtime in `AnalysisScreen` via `ActivityResultContracts.RequestPermission()`. Hardware feature marked `android:required="false"`. |
| `INTERNET` & `ACCESS_NETWORK_STATE` | Optional Gemini API calls and connectivity checks | Appropriate for cloud AI validation. |
| `READ_MEDIA_IMAGES` | Gallery image selection on Android 13+ | Declared; gallery picker uses `ActivityResultContracts.GetContent()`. |
| `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`) | Legacy gallery access on Android ≤ 12 | Properly scoped with `maxSdkVersion`. |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`) | Database export to `Downloads` on Android ≤ 10 | Properly scoped; Android 10+ uses `MediaStore.Downloads`. |

## 2. Exported Components & File Sharing

- **`MainActivity`**: `android:exported="true"` with `MAIN` / `LAUNCHER` intent filter (expected for the launcher activity). No custom deep-link intent filters or exported services/receivers.
- **`androidx.core.content.FileProvider`**: Properly configured with `android:exported="false"`, `android:grantUriPermissions="true"`, and `res/xml/file_paths.xml` scoped strictly to `<cache-path name="my_images" path="." />`.
- **WebView**: Not used in the application (zero WebView attack surface).

## 3. Credential, API Key & Repository Findings

| Finding | Severity | Status & Remediation |
| :--- | :---: | :--- |
| **No hardcoded Gemini API keys in Kotlin sources** | Good | `GEMINI_API_KEY` is loaded from `local.properties` (excluded by `.gitignore`) into `BuildConfig`. |
| **`GEMINI_API_KEY` embedded in APK via `BuildConfig`** | Medium | Client-side API keys compiled into an Android APK can be extracted via reverse engineering. **Recommendation**: For production distribution, route Gemini requests through a lightweight backend proxy (or Firebase AI Logic with App Check) and restrict the key by Android package name + SHA-1 in Google Cloud Console. |
| **`app/google-services.json` is tracked in Git** | Low–Medium | Contains the Firebase project ID, App ID, and Firebase Web/Android API key. While Firebase client API keys are designed to identify a project rather than grant privileged admin access, committing `google-services.json` to a public portfolio repo is discouraged. **Recommendation**: Restrict the API key in Google Cloud Console (Android package + SHA-1), enforce strict Firestore/Storage Security Rules, or remove `app/google-services.json` from Git tracking and provide an `app/google-services.json.template` instead. *(Left untouched per non-destructive audit policy.)* |
| **Release minification & signing not configured** | Medium | `app/build.gradle.kts` sets `isMinifyEnabled = false` in `release` and defines no release `signingConfig`. No `.jks`/`.keystore` files exist in the repo, and `.gitignore` now excludes `*.jks` and `*.keystore`. **Recommendation**: Enable R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) and configure externalized signing credentials before Play Store release. |
| **Default backup rules enabled (`android:allowBackup="true"`)** | Low | `backup_rules.xml` and `data_extraction_rules.xml` contain template comments only. Since TomatoScan stores non-sensitive crop scan history and UI preferences (no passwords or auth tokens), risk is low; however, explicitly excluding `result_cache` and `analysis_images` from cloud backup is recommended to save user backup quota. |
| **Verbose debug logging in `AnalysisPipelineImpl` & `GeminiApi`** | Low | `Log.d` statements log full Gemini responses and class probabilities. No user credentials or PII are logged, but guarding verbose logs with `BuildConfig.DEBUG` is recommended for release builds. |
| **Tracked crash artifacts in root (`bash.exe.stackdump`, `crash_log.txt`)** | Low | Previously committed to Git; `.gitignore` has been updated to ignore future `*.stackdump` and `crash_log.txt` files. Consider removing the existing tracked files from Git before final portfolio publication. |
