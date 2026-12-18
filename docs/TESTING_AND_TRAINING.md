# Testing & Model Retraining Guide

This guide covers running TomatoScan's automated test suite and retraining/updating the on-device YOLOv11 / TensorFlow Lite model.

---

## 1. Running Tests

> **Note**: Gradle 8.13 + KAPT requires **JDK 17**. Set `JAVA_HOME` to a JDK 17 installation if your system default is a newer JDK.

### Unit Tests (JVM)
Validates image preprocessing logic (`ImagePreprocessorTest`) and core utilities:
```bash
./gradlew :app:testDebugUnitTest
```

### Instrumented Integration Tests (Device / Emulator)
Runs the full integration suite (`IntegrationTestSuite`) covering `AnalysisPipelineIntegrationTest`, `ErrorScenarioIntegrationTest`, `PerformanceIntegrationTest`, and `ResultCacheIntegrationTest`:
```bash
./gradlew :app:connectedDebugAndroidTest
```

### Debug Build Verification
```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:assembleDebug
```

---

## 2. Retraining the On-Device Model

The repository includes Google Colab notebooks for training and exporting the 6-class tomato leaf disease model:
- `Tomato_Training_Enhanced_For_App.ipynb` *(recommended — 30 epochs, dual-layer augmentation)*
- `Tomato_Training_30_Epochs_Colab.ipynb`
- `Tomato_Training_20_Epochs_Colab.ipynb`

### Class Index Mapping (Must Stay Synchronized with `DiseaseClass.kt`)
```text
0: Bacterial Spot
1: Early Blight
2: Late Blight
3: Septoria Leaf Spot
4: Tomato Mosaic Virus
5: Healthy
```

### Updating the Model in the App
1. Export your trained model to float32 TensorFlow Lite (`best_float32.tflite`).
2. Replace `app/src/main/assets/best_float32.tflite`.
3. Update `MODEL_VERSION`, `YOLO_MODEL_VERSION`, or `TFLITE_MODEL_VERSION` in `app/build.gradle.kts` and `ModelConfig.kt`.
4. Run `ModelDiagnostics.logDiagnostics(context)` in debug builds to verify the asset loads cleanly and meets latency targets (<500ms total on-device pipeline).
