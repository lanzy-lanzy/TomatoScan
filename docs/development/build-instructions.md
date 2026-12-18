# Build Instructions

> **Important (JDK 17 Requirement)**: Gradle `8.13` with KAPT requires **JDK 17**. If your system `JAVA_HOME` points to a newer JDK (for example, Android Studio's bundled JBR 21/25), set `JAVA_HOME` to a JDK 17 installation before running Gradle commands.

## 1. Setting `JAVA_HOME` (Windows PowerShell)

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.13.11-hotspot"
```

## 2. Building the Debug APK

```bash
# Windows (PowerShell / CMD)
.\gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

**Output artifact**: `app/build/outputs/apk/debug/app-debug.apk`

## 3. Building the Release APK

```bash
.\gradlew.bat :app:assembleRelease
```

> **Note**: In the current `app/build.gradle.kts`, `release` has `isMinifyEnabled = false` and no `signingConfig` configured. To produce a signed production APK/AAB, configure a release `signingConfig` using externalized keystore properties (never commit `.jks`/`.keystore` files or passwords) and review `app/proguard-rules.pro` before enabling `isMinifyEnabled = true`.

## 4. Running Automated Verification Tasks

| Task | Command | Purpose |
| :--- | :--- | :--- |
| **JVM Unit Tests** | `.\gradlew.bat :app:testDebugUnitTest` | Runs JUnit 4 + Robolectric unit tests (`ExampleUnitTest`, `ImagePreprocessorTest`) |
| **Compile Instrumented Tests** | `.\gradlew.bat :app:compileDebugAndroidTestKotlin` | Verifies instrumented test sources compile cleanly |
| **Instrumented Tests** | `.\gradlew.bat :app:connectedDebugAndroidTest` | Executes `IntegrationTestSuite` on a connected device or emulator |
| **Android Lint** | `.\gradlew.bat :app:lintDebug` | Runs static Android Lint checks |
| **Clean Build** | `.\gradlew.bat clean :app:assembleDebug` | Clears build caches and rebuilds from scratch |

## 5. BuildConfig Flags

`app/build.gradle.kts` injects the following fields into `com.ml.tomatoscan.BuildConfig` from `local.properties`:

- `GEMINI_API_KEY` (`String`)
- `ENABLE_GEMINI` (`Boolean`, default `true`)
- `ENABLE_CACHING` (`Boolean`, default `true`)
- `MODEL_VERSION`, `MODEL_TRAINING_EPOCHS`, `YOLO_MODEL_VERSION`, `TFLITE_MODEL_VERSION`, `GEMINI_MODEL_NAME`
