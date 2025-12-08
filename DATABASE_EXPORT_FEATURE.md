# Database Export Feature Implementation

## Overview
Added a database export feature to the TomatoScan app that allows users to export the hidden Room SQLite database to their Downloads folder through the Settings screen.

## Changes Made

### 1. **SettingsScreen.kt** - UI Implementation
- **Added state variables**:
  - `showExportDialog`: Controls export result dialog visibility
  - `exportMessage`: Stores export status/error messages

- **Added imports**:
  - Coroutine utilities (Dispatchers, withContext)
  - File I/O utilities
  - Android environment APIs
  - Date formatting

- **Updated Data Section**:
  - Added new "Export Database" menu item with FileDownload icon
  - Positioned before Privacy Policy and Clear Data options
  - Calls `exportDatabase()` function on click

- **New Components**:
  - `ExportResultDialog()`: Displays export success/failure with file details
    - Shows green icon for success, red for errors
    - Displays filename, location, and file size
  
  - `exportDatabase()`: Async function that:
    - Locates the Room database file (tomato_scan_db)
    - Creates a timestamp-based filename
    - Copies the database to Downloads folder
    - Provides detailed feedback about the export operation

### 2. **AndroidManifest.xml** - Permission Updates
Added write permission for external storage:
```xml
<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE"
    android:maxSdkVersion="29" />
```
- Allows writing to public Downloads directory
- maxSdkVersion=29 because Android 10+ uses scoped storage

## Features

✅ **One-click database export**
- Located in Settings > Data & Privacy section
- Non-destructive operation (doesn't delete local data)

✅ **Timestamped exports**
- Filename format: `TomatoScan_DB_yyyy-MM-dd_HH-mm-ss.db`
- Allows multiple exports without overwriting

✅ **User feedback**
- Shows export location
- Displays file size in KB
- Clear error messages if export fails

✅ **Public Downloads location**
- Easy to access from file managers
- Accessible via USB/Android File Transfer
- Can be shared with other apps

## Technical Details

**Database Path**: 
- Internal storage: `/data/data/com.ml.tomatoscan/databases/tomato_scan_db`
- Export destination: `Environment.DIRECTORY_DOWNLOADS`

**File Operations**:
- Uses IO coroutine dispatcher (non-blocking)
- Safely copies database file using try-with-resources
- Validates file existence before and after copying

**Error Handling**:
- Catches and logs all exceptions
- Provides user-friendly error messages
- Gracefully handles missing database or permission issues

## Usage

1. Navigate to **Settings** screen
2. Scroll to **Data & Privacy** section
3. Tap **Export Database**
4. Wait for export to complete
5. Dialog shows:
   - Export filename
   - Full path to Downloads folder
   - File size
6. Access exported database from:
   - File manager (Downloads folder)
   - USB transfer (when device is connected)
   - Email/cloud sharing

## Compatibility

- **Minimum SDK**: Requires Android 5.0+ (existing app requirement)
- **Tested**: Android 10+ (scoped storage compatible)
- **Permissions**: Declared in manifest, granted at runtime if needed

## Database Information

The exported database contains:
- Scan history (AnalysisEntity records)
- Disease detections with confidence scores
- Timestamps, descriptions, recommendations
- Treatment and prevention measures
- Diagnostic reports
- Image data (stored as byte arrays in database)

## Future Enhancements

- [ ] Import previously exported database
- [ ] CSV export of scan history
- [ ] Scheduled automatic backups
- [ ] Cloud backup integration
- [ ] Database statistics in export
