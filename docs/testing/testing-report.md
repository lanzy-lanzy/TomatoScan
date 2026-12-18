# Testing Report

This report documents the **verified** build, compilation, unit test, and instrumented test status of TomatoScan.

## 1. Test Inventory

### JVM Unit Tests (`app/src/test/`)
- `com.ml.tomatoscan.ExampleUnitTest` (1 test): Basic JUnit sanity test.
- `com.ml.tomatoscan.utils.ImagePreprocessorTest` (7 tests, Robolectric API 26):
  - `testPreprocessForDetection_ResizesTo640x640`
  - `testPreprocessForDetection_UsesModelConfigSize`
  - `testPreprocessForDetection_MaintainsRGBColorSpace`
  - `testPreprocessForDetection_PixelValuesInValidRange`
  - `testPreprocessForDetection_VariousInputSizes`
  - `testPreprocessForDetection_HandlesSoftwareBitmaps`
  - `testPreprocessForDetection_MaintainsImageQuality`
- `PreprocessingLogicValidator.kt`: Standalone validation helper (not a `@Test` runner class).

### Instrumented Tests (`app/src/androidTest/`)
- `IntegrationTestSuite.kt` (JUnit 4 Suite aggregating):
  - `AnalysisPipelineIntegrationTest.kt`
  - `ErrorScenarioIntegrationTest.kt`
  - `ResultCacheIntegrationTest.kt`
  - `PerformanceIntegrationTest.kt`
- `ExampleInstrumentedTest.kt`

## 2. Executed Verification Results

All Gradle commands were executed with **Eclipse Temurin JDK 17.0.13** (`JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.13.11-hotspot`).

| Check | Gradle Task | Status | Notes |
| :--- | :--- | :---: | :--- |
| **Debug APK Assembly** | `:app:assembleDebug` | **PASS** | Compiles Kotlin, Java, Room KAPT, resources, and packages `app-debug.apk`. |
| **JVM Unit Tests** | `:app:testDebugUnitTest` | **PASS (8/8)** | `ExampleUnitTest`: 1/1 passed; `ImagePreprocessorTest`: 7/7 passed (0 failures, 0 errors, 0 skipped). |
| **Instrumented Test Compilation** | `:app:compileDebugAndroidTestKotlin` | **PASS** | Previously failed due to stale `DiseaseClass.LEAF_MOLD` and `DiseaseClass.BACTERIAL_SPECK` references in `AnalysisPipelineIntegrationTest` and `PerformanceIntegrationTest`; fixed to `TOMATO_MOSAIC_VIRUS` and `BACTERIAL_SPOT`. |
| **On-Device Instrumented Tests** | `:app:connectedDebugAndroidTest` | **NOT EXECUTED** | `adb devices` reported no attached Android device or running emulator in this environment. |
| **Android Lint** | `:app:lintDebug` | **FAIL (3 errors, 163 warnings)** | Found 3 pre-existing `[NewApi]` errors (minSdk `24` vs API `26` calls): `AnalysisCache.kt:26` (`preprocessForAnalysis`), `AnalysisCache.kt:27` (`generateImageHash`), and `ImageQualityValidator.kt:27` (`Bitmap.Config.HARDWARE` accessed without `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O` guard). |

## 3. Identified Test Coverage Gaps & Recommendations

1. **ViewModel Unit Tests**: No JVM unit tests currently cover `TomatoScanViewModel` or `UserViewModel` state transitions (loading, error mapping, history deletion).
2. **Repository & Cache Unit Tests**: `HistoryRepository` and `ResultCacheImpl` are only exercised in `androidTest`; adding Robolectric or fake-DAO JVM unit tests would speed up CI feedback.
3. **Compose UI Tests**: `androidx.compose.ui:ui-test-junit4` is included in `app/build.gradle.kts`, but no Compose UI tests have been authored yet.
4. **Synthetic Bitmaps in `AnalysisPipelineIntegrationTest`**: The integration tests currently generate solid-color bitmaps rather than loading real tomato leaf fixture images from `androidTest/assets/`.
