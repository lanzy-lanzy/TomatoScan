# Installation & Environment Setup

## 1. Prerequisites

| Tool / Component | Required Version | Notes |
| :--- | :--- | :--- |
| **Android Studio** | Ladybug (2024.2) or newer | Recommended for AGP `8.13.0` |
| **JDK** | **JDK 17** (e.g., Eclipse Temurin 17) | Required for Gradle `8.13` + KAPT compatibility (newer JDKs such as JDK 25 cause Gradle build failures) |
| **Android SDK** | API `35` (`compileSdk = 35`, `targetSdk = 35`) | Minimum supported device API: `24` (Android 7.0) |
| **Gemini API Key** *(optional)* | Google AI Studio key | Enables Gemini pre-validation and formal reports; on-device YOLOv11 detection works offline without it |

## 2. Clone the Repository

```bash
git clone https://github.com/<your-username>/TomatoScan.git
cd TomatoScan
```

## 3. Configure `local.properties`

Create or update `local.properties` in the project root (this file is excluded by `.gitignore` and must never be committed):

```properties
sdk.dir=C\:\\Users\\<your-user>\\AppData\\Local\\Android\\Sdk
gemini.api.key=YOUR_GEMINI_API_KEY
enable.gemini=true
enable.caching=true
```

- Set `enable.gemini=false` or leave `gemini.api.key` blank to run exclusively in offline on-device YOLOv11 mode.

## 4. Firebase Configuration (`app/google-services.json`)

The project applies the `com.google.gms.google-services` Gradle plugin in `app/build.gradle.kts`. Ensure a valid `app/google-services.json` is present before syncing Gradle. For a fresh deployment or fork, generate your own `google-services.json` from the Firebase Console for package `com.ml.tomatoscan`.

## 5. Open in Android Studio

1. Open the `TomatoScan` folder in Android Studio.
2. Verify **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK** is set to **JDK 17**.
3. Wait for Gradle Sync to complete.
4. Connect an Android device (API 24+) or start an Android Emulator and click **Run (`app`)**.
