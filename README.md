# Telefy Cloud (Clean-room Clone)

A modern, high-performance Android cloud storage & file management client powered by Telegram's TDLib and Jetpack Compose.

## Key Features

1. **Telegram Unlimited Cloud Drive**:
   - Uses Telegram channels and conversations as personal cloud folders.
   - Upload and download files up to 2GB (or 4GB with Telegram Premium).
   - Fast background sync powered by Android WorkManager.

2. **On-the-Fly Media Streaming**:
   - Stream videos and audio files directly from Telegram without needing to download the full file first.
   - Integrated with AndroidX Media3 / ExoPlayer using a custom chunked streaming DataSource.

3. **Smart Media & AI Face Recognition**:
   - Automatic local face detection & clustering powered by Google ML Kit and MobileFaceNet TensorFlow Lite embeddings.
   - People albums and smart media search.

4. **Storage & Cleanup Utilities**:
   - Duplicate file scanner.
   - Storage usage visualizer.
   - Large files cleaner.
   - App manager & hidden files explorer.
   - Recycle bin.

## Architecture & Technology Stack

- **Framework**: Kotlin & Jetpack Compose (Material 3)
- **UI Architecture**: Single Activity, Declarative UI, Edge-to-Edge
- **Background Work**: AndroidX WorkManager
- **Local Database**: Room DB / DataStore
- **Media Engine**: AndroidX Media3 (ExoPlayer)
- **Telegram Backend**: TDLib (Telegram Database Library) C++ JNI (`libtdjni.so`)

## Project Structure

```
app/
 ├── src/main/
 │    ├── AndroidManifest.xml
 │    ├── java/cloud/telefy/app/
 │    │    ├── MainActivity.kt
 │    │    ├── model/
 │    │    │    ├── FileItem.kt
 │    │    │    ├── TelegramFolder.kt
 │    │    │    └── NavDestination.kt
 │    │    ├── ui/
 │    │    │    ├── theme/
 │    │    │    │    ├── Color.kt
 │    │    │    │    └── Theme.kt
 │    │    │    ├── components/
 │    │    │    │    └── CommonUI.kt
 │    │    │    └── screens/
 │    │    │         ├── CloudDriveScreen.kt
 │    │    │         ├── LocalFilesScreen.kt
 │    │    │         ├── MediaGalleryScreen.kt
 │    │    │         ├── ToolsScreen.kt
 │    │    │         └── SettingsScreen.kt
 │    └── res/
 └── build.gradle.kts
```

## Building the Project

To build on device using AntiGem's `adev`:
```bash
cd ~/projects/telefy-cloud
adev ./gradlew assembleDebug
```
The resulting debug APK will be placed at:
`app/build/outputs/apk/debug/app-debug.apk`
