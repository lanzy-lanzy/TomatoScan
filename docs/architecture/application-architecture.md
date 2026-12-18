# Application Architecture

## 1. Architectural Pattern

TomatoScan implements a **Layered MVVM (Model-View-ViewModel) + Repository & Pipeline** architecture aligned with Google's recommended Android app architecture guidelines, without introducing unnecessary Clean Architecture boilerplate for a single-module application:

- **UI Layer (`ui/`, `Navigation.kt`, `MainActivity.kt`)**: Declarative Jetpack Compose screens and reusable components observing `StateFlow` streams from ViewModels.
- **State Management Layer (`viewmodels/`)**: `TomatoScanViewModel` (analysis execution, history stream, UI loading/error state) and `UserViewModel` (user name, theme, language, and Gemini pre-validation preferences).
- **Pipeline / Orchestration Layer (`analysis/`)**: `AnalysisPipeline` and `AnalysisPipelineImpl` orchestrate caching, image quality checks, optional Gemini pre-validation, YOLOv11 inference, optional Gemini validation/reporting, error logging, and performance telemetry.
- **Inference & Utility Layer (`ml/`, `utils/`, `config/`)**: On-device TFLite model wrapper (`YoloLeafDetector`), image validation/preprocessing (`ImageQualityValidator`, `ImagePreprocessor`), perceptual hashing (`PerceptualHash`), and telemetry (`ModelPerformanceMonitor`, `ModelDiagnostics`).
- **Data Layer (`data/`)**: Local Room SQLite database (`TomatoScanDatabase`), DAOs (`AnalysisDao`, `ResultCacheDao`), `HistoryRepository`, `ResultCacheImpl`, `ImageStorageHelper`, and remote `GeminiApi` client.

## 2. Layered Architecture Diagram

```mermaid
flowchart TB
    subgraph Presentation["Presentation Layer (Jetpack Compose)"]
        Main["MainActivity -> Navigation -> MainScreen"]
        Screens["DashboardScreen • AnalysisScreen • HistoryScreen • AnalyticsScreen • SettingsScreen"]
        Dock["LiquidGlassBottomBar"]
    end

    subgraph ViewModelLayer["ViewModel Layer (StateFlow + Coroutines)"]
        TSVM["TomatoScanViewModel\n(AndroidViewModel)"]
        UVM["UserViewModel\n(SharedPreferences)"]
    end

    subgraph Orchestration["Analysis Pipeline Layer"]
        Pipe["AnalysisPipelineImpl"]
        Err["AnalysisErrorHandler"]
        Qual["ImageQualityValidator & ImagePreprocessor"]
        Perf["ModelPerformanceMonitor"]
    end

    subgraph MLAndCloud["ML Inference & Remote AI"]
        YOLO["YoloLeafDetector\n(best_float32.tflite)"]
        Gem["GeminiApi\n(gemini-2.5-pro)"]
    end

    subgraph DataLayer["Data & Persistence Layer"]
        Repo["HistoryRepository"]
        Cache["ResultCacheImpl\n(PerceptualHash)"]
        ImgHelper["ImageStorageHelper"]
        Room[("TomatoScanDatabase v3\nanalysis_results • result_cache")]
        Prefs[("SharedPreferences\nuser_prefs")]
    end

    Main --> Screens
    Main --> Dock
    Screens --> TSVM
    Screens --> UVM
    TSVM --> Pipe
    TSVM --> Repo
    UVM --> Prefs
    Pipe --> Cache
    Pipe --> Qual
    Pipe --> YOLO
    Pipe --> Gem
    Pipe --> Err
    Pipe --> Perf
    Cache --> Room
    Repo --> Room
    Repo --> ImgHelper
```

## 3. Navigation Flow

TomatoScan uses two nested `NavHost` graphs in Jetpack Navigation Compose:

```mermaid
flowchart LR
    Start(["App Launch\nMainActivity"]) --> Splash["splash\n(SplashScreen)"]
    Splash -- "Auto-navigate after intro" --> DashHost["dashboard\n(MainScreen + BottomNavGraph)"]

    subgraph BottomNav["MainScreen BottomNavGraph"]
        Home["dashboard\n(DashboardScreen)"]
        History["history\n(HistoryScreen)"]
        Scan["analysis\n(AnalysisScreen)"]
        Analytics["analytics\n(AnalyticsScreen)"]
        Settings["settings\n(SettingsScreen)"]
    end

    DashHost --> Home
    Home <--> History
    Home <--> Scan
    Home <--> Analytics
    Home <--> Settings
```

- **Top-level `Navigation.kt`**: Routes from `splash` (`SplashScreen`) to `dashboard` (`MainScreen`).
- **Inner `MainScreen.kt` (`BottomNavGraph`)**: Manages 5 routes (`dashboard`, `analysis`, `history`, `analytics`, `settings`) with a floating `LiquidGlassBottomBar` whose central Scan Orb triggers `analysis` with `directCameraMode = true`.

## 4. State Management & Lifecycle

- **`TomatoScanViewModel`**:
  - Exposes immutable `StateFlow` properties (`scanResult`, `errorMessage`, `isLoading`, `isHistoryLoading`, `isRefreshing`, `analysisImageUri`, `directCameraMode`, `scanHistory`).
  - Converts Room `Flow<List<AnalysisEntity>>` into a hot `StateFlow<List<ScanResult>>` using `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())`.
  - Lazily initializes `YoloLeafDetector`, `TomatoScanDatabase`, `ResultCacheImpl`, and `AnalysisPipelineImpl` so startup is not blocked by TFLite model loading.
  - Releases native TFLite interpreter memory in `onCleared()`.
- **`UserViewModel`**:
  - Synchronizes user profile name, profile picture URI, theme mode (`system`, `light`, `dark`), app language (`system`, `en`, `tl`, `ceb`), and `gemini_pre_validation` toggle between `SharedPreferences("user_prefs")` and `StateFlow`.
- **Dependency Management**: Manual constructor injection via `TomatoScanViewModelFactory` and `UserViewModelFactory` (no Hilt/Dagger/Koin).

## 5. Honest Assessment of Legacy / Unused Code

To maintain transparency for technical evaluation, the codebase contains several early-prototype or superseded artifacts retained for compatibility or future expansion:

- `TFLiteDiseaseClassifier.kt`: Deprecated stub kept for `DiseaseClassifier` interface compatibility; classification is performed directly by `YoloLeafDetector` (`best_float32.tflite`) in a single pass.
- `FirebaseData.kt`, `ui/auth/LoginScreen.kt`, `ui/auth/RegisterScreen.kt`: Early cloud-sync/authentication prototypes not wired into the active `Navigation.kt` graph.
- `ui/screens/Profile.kt`, `UploadImage.kt`, `CaptureImageScreen.kt`, `RecentScansScreen.kt`, `AnimatedIcon.kt`, `ui/components/BottomBarCutoutShape.kt`: Superseded UI screens/components replaced by the consolidated `MainScreen` + `AnalysisScreen` + `LiquidGlassBottomBar` flow.
- `AnalysisCache.kt`: SharedPreferences-based cache used only by the legacy `GeminiApi.analyzeTomatoLeaf()` method; active pipeline caching uses Room-backed `ResultCacheImpl`.
