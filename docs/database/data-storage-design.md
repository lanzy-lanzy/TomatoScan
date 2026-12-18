# Data Storage & Database Design

## 1. Verified Persistence Technologies

TomatoScan uses three local persistence mechanisms (and no active cloud database sync in the current navigation flow):

| Technology | Usage |
| :--- | :--- |
| **Room SQLite (`androidx.room` `2.6.1`)** | Primary structured storage (`tomato_scan_database`, schema version `3`) for scan history (`analysis_results`) and perceptual-hash report cache (`result_cache`). |
| **Internal File Storage (`filesDir/analysis_images/`)** | Stores JPEG copies of analyzed leaf images (`ImageStorageHelper`) for reliable thumbnail loading via Coil and `DatabaseImageFetcher`. |
| **SharedPreferences (`user_prefs`)** | Stores user display name, optional profile picture URI, theme mode (`system`/`light`/`dark`), app language (`system`/`en`/`tl`/`ceb`), and `gemini_pre_validation` boolean toggle. |

> *Note*: `AnalysisCache.kt` also uses `SharedPreferences("analysis_cache")` for the legacy `GeminiApi.analyzeTomatoLeaf()` method, which is not invoked by the active `AnalysisPipelineImpl`. `FirebaseData.kt` defines Firestore/Storage helpers, but it is not wired into the active UI flow.

## 2. Entity-Relationship Diagram

```mermaid
erDiagram
    ANALYSIS_RESULTS {
        INTEGER id PK "autoGenerate"
        BLOB imageData "Compressed JPEG (<=800x600, q85)"
        TEXT imagePath "Optional internal file path"
        TEXT diseaseDetected "Detected class display name"
        TEXT severity "Healthy / Mild / Moderate / Severe / Unknown"
        REAL confidence "0.0 - 1.0"
        TEXT description "Full diagnostic text"
        TEXT recommendations "JSON List via StringListConverter"
        TEXT treatmentOptions "JSON List via StringListConverter"
        TEXT preventionMeasures "JSON List via StringListConverter"
        INTEGER timestamp "Epoch millis via DateConverter"
        TEXT quality "Excellent / Good / Fair / Poor / Uncertain / Error"
        TEXT diagnosticReport "JSON DiagnosticReport via DiagnosticReportConverter (v3)"
    }

    RESULT_CACHE {
        TEXT imageHash PK "8x8 DCT perceptual hash bitstring"
        TEXT diagnosticReport "JSON DiagnosticReport via DiagnosticReportConverter"
        INTEGER cachedAt "Epoch millis"
        INTEGER expiresAt "cachedAt + 7 days"
        INTEGER accessCount "Hit counter"
        INTEGER lastAccessedAt "Epoch millis for LRU eviction"
    }
```

> `analysis_results` and `result_cache` are independent tables without foreign-key constraints: `analysis_results` represents user-facing scan history, while `result_cache` is an ephemeral deterministic lookup table keyed by perceptual image hash.

## 3. Type Converters

Registered on `TomatoScanDatabase`:
- `DateConverter`: Converts `java.util.Date` ↔ `Long` (epoch milliseconds).
- `StringListConverter`: Serializes `List<String>` ↔ JSON string for `recommendations`, `treatmentOptions`, and `preventionMeasures`.
- `DiagnosticReportConverter`: Serializes `DiagnosticReport?` ↔ JSON string.

## 4. Schema Migration Strategy

`TomatoScanDatabase` defines explicit non-destructive migrations:
- **`MIGRATION_1_2`**: Creates `result_cache` table (`imageHash` primary key, `diagnosticReport`, `cachedAt`, `expiresAt`, `accessCount`, `lastAccessedAt`).
- **`MIGRATION_2_3`**: Alters `analysis_results` to add nullable `diagnosticReport TEXT DEFAULT NULL`.
- **Current Caveat**: `.fallbackToDestructiveMigration()` is still chained in `TomatoScanDatabase.getDatabase()` (commented `// For development only`), and `exportSchema = false`. For production releases, `exportSchema = true` with versioned schema JSON files and removal of `fallbackToDestructiveMigration()` is recommended.

## 5. Storage Maintenance & Export

- **Automatic Pruning**: `HistoryRepository.saveToHistory()` triggers `cleanupOldAnalyses()` when total rows exceed `100` (deleting entries older than 30 days) and prunes old `analysis_images/` files and `temp_analysis_*.jpg` cache files.
- **LRU Cache Eviction**: `ResultCacheImpl` enforces `MAX_CACHE_SIZE = 100` via `ResultCacheDao.evictLRU(100)` and `CACHE_TTL_DAYS = 7`.
- **Database Export**: `SettingsScreen` exports `tomato_scan_database` to the device's `Downloads` directory using `MediaStore.Downloads` (API 29+) or `Environment.DIRECTORY_DOWNLOADS` (API 24–28).

## 6. Offline Behavior

All scan history reads/writes, image storage, analytics calculations, and perceptual-hash cache lookups operate 100% offline. Only optional Gemini API validation and report generation require network access.
