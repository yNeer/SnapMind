# SnapMind — 100% Offline AI Screenshot Tool for Android

SnapMind is a native Android app (`minSdk 26`, `targetSdk 35`) built with **Kotlin, Jetpack Compose, Material 3, Hilt, Room FTS4, WorkManager, Google ML Kit OCR**, and **Mirage 22 MB Visual AI** (Cactus Compute) support.

## Core Features
- **System Screenshot Capture**: `AccessibilityService` (`canTakeScreenshot="true"` on API 30+) + `MediaProjection` foreground service fallback (API 26–29), Quick Settings `TileService`, and optional `FloatingBubbleService`.
- **Instant Post-Capture Editor**: Translucent `EditorActivity` with interactive **Crop** (corner handles, aspect presets `Free / 1:1 / 16:9 / 9:16`, pinch-to-zoom) and **Doodle** (Pen, Highlighter, Arrow, Rectangle, Eraser, Undo/Redo, color picker, brush slider), flattened at full resolution to `Pictures/SnapMind`.
- **100% Offline AI Indexing**: `AnalyzeScreenshotWorker` runs Google ML Kit on-device OCR + Mirage 22 MB VLM / local pixel+OCR classifier and merges Title, Description, Tags, and OCR text into Room.
- **Instant FTS4 Search & Masonry Gallery**: Search across AI title, description, tags, and OCR text with category filter chips (`All`, `Receipts`, `Chats`, `Notes`, `Social`, `Code`).

## Setup
1. Open in Android Studio (AGP 8.7.2, Kotlin 2.0.21, JDK 17+).
2. *(Optional)* To enable native Mirage 22 MB NPU/CPU inference, place `mirage.cact` in `app/src/main/assets/` and `libcactus.so` in `app/src/main/jniLibs/arm64-v8a/`.
3. Build and install on an Android device, then complete the in-app **Setup** screen to enable Accessibility, Overlay, and Media permissions.
