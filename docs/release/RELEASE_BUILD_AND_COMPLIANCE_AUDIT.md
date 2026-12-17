# Captura Studio (v1.0.0) — Build, Release Config, Android 14–16 Compliance & QA Matrix

---

## 1. Build & Release Configuration Checklist

### App & SDK Targets
- **Application ID:** `com.brand.screenrec`
- **Namespace:** `com.brand.screenrec`
- **`compileSdk`:** 36 (Android 16)
- **`targetSdk`:** 36 (Android 16)
- **`minSdk`:** 29 (Android 10 — native `AudioPlaybackCapture` baseline)
- **Versioning Scheme:**
  - `versionCode`: Strictly monotonic integer (`1` for initial `1.0.0` release; increment by +1 per Play Store artifact upload, or reserve lane offsets if multiple tracks exist).
  - `versionName`: Semantic Versioning (`MAJOR.MINOR.PATCH`, e.g., `1.0.0`, `1.0.1`, `1.1.0`).

### R8 Minification, Resource Shrinking & Keep Rules
- Configured in `app/build.gradle.kts` (`buildTypes.release`):
  - `isMinifyEnabled = true`
  - `isShrinkResources = true`
  - `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")`
- Configured in `app/proguard-rules.pro`:
  - **Hilt / Dagger:** `@javax.inject.*`, `@dagger.hilt.*`, `dagger.hilt.**`
  - **Room:** `RoomDatabase` subclasses, `@Entity`, `@Dao`
  - **Kotlinx Serialization:** `$$serializer`, `Companion`, `@kotlinx.serialization.Serializable` fields (Settings JSON backup & Navigation routes)
  - **Media3:** `androidx.media3.**` (ExoPlayer, Transformer, Effect)
  - **CameraX:** `Camera2Config$DefaultProvider`, `androidx.camera.core.**`, `androidx.camera.lifecycle.**`
  - **MediaCodec / MediaFormat / EGL:** `MediaCodecInfo$VideoCapabilities`, `MediaCodecInfo$EncoderCapabilities`, `MediaFormat`, `com.brand.screenrec.recorder.engine.**`, `com.brand.screenrec.recorder.capabilities.**`
  - **Stack Trace De-obfuscation:** `-keepattributes SourceFile,LineNumberTable` + `-renamesourcefileattribute SourceFile` (upload `app/build/outputs/mapping/release/mapping.txt` to Google Play Console on every release).

### Signing Config (`keystore.properties` — Never Committed)
- `.gitignore` excludes `keystore.properties`, `*.jks`, and `*.keystore`.
- Copy `keystore.properties.example` to `keystore.properties` locally for manual release builds:
  ```properties
  storeFile=my-upload-key.jks
  storePassword=CHANGE_ME_STORE_PASSWORD
  keyAlias=upload
  keyPassword=CHANGE_ME_KEY_PASSWORD
  ```
- In CI / Google Play App Signing workflows, inject `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` via environment secrets and keep Google Play App Signing enabled.

### Building Play Store AAB & Universal Testing APK
1. **Generate Play Store Android App Bundle (`.aab`):**
   ```bash
   ./gradlew :app:bundleRelease
   # Output: app/build/outputs/bundle/release/app-release.aab
   ```
2. **Extract Signed Universal APK for Physical QA Devices (via `bundletool`):**
   ```bash
   bundletool build-apks \
     --bundle=app/build/outputs/bundle/release/app-release.aab \
     --output=captura-release.apks \
     --mode=universal \
     --ks=my-upload-key.jks \
     --ks-key-alias=upload
   unzip -p captura-release.apks universal.apk > captura-1.0.0-universal.apk
   ```

### Baseline Profile (Cold Startup Optimization)
- `app/src/main/baseline-prof.txt` pre-compiles ART hot paths for `CapturaApp`, `MainActivity`, `CapturaNavGraph`, `HomeScreen`, `SettingsRepository`, `DeviceCapabilityInspector`, `ScreenRecordService`, `VideoEncoderPipeline`, `AudioCapturePipeline`, and `MediaMuxerCoordinator`.
- AGP compiles `baseline-prof.txt` into `assets/dexopt/baseline.prof` inside the release `.aab` / `.apk`, improving cold startup and first-frame Compose rendering on Android 9–16.

### 16 KB Page-Size Compatibility Audit (Android 15/16)
- `app/build.gradle.kts` enforces `packaging { jniLibs { useLegacyPackaging = false } }` so any uncompressed native libraries packaged by AndroidX AARs are 16 KB ZIP-aligned.
- Captura uses pure Kotlin/Android framework APIs (`MediaCodec`, `MediaMuxer`, `MediaProjection`, `EGL14`, `GLES20`) with zero custom C/C++ `.so` binaries.
- **Pre-release Verification Commands:**
  ```bash
  # Check APK 16 KB alignment:
  zipalign -c -P 16 -v 4 captura-1.0.0-universal.apk
  # Verify on a 16 KB Pixel 8/9 or 16 KB Android 15/16 Emulator:
  adb shell getconf PAGE_SIZE   # Expect: 16384
  ```

---

## 2. Android 14–16 Compliance Audit

| Requirement | Status | Verification in Codebase |
|---|---|---|
| **Foreground Service Types (`AndroidManifest.xml`)** | PASS | `ScreenRecordService` declares `android:foregroundServiceType="mediaProjection|microphone|camera"`; `SystemForegroundService` declares `dataSync`. Matching `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_CAMERA`, `FOREGROUND_SERVICE_DATA_SYNC` permissions declared. |
| **FGS Start Order & Runtime Type Gating** | PASS | `ScreenRecordService.startCaptureSession` calls `ServiceCompat.startForeground(...)` **before** `mediaProjectionManager.getMediaProjection(...)`, and gates `MICROPHONE`/`CAMERA` FGS bits on live `checkSelfPermission()` grants. |
| **MediaProjection Per-Session Consent & Callback** | PASS | Fresh `createScreenCaptureIntent()` requested per session via `HomeScreen` or `ProjectionConsentActivity`; extras cleared immediately; `MediaProjection.Callback.onStop()` registered **before** `createVirtualDisplay()` and cleanly saves partial clips. |
| **Edge-to-Edge & Safe Insets** | PASS | `MainActivity.onCreate()` invokes `enableEdgeToEdge()`; `CapturaNavGraph` configures `Scaffold(contentWindowInsets = WindowInsets.safeDrawing)`. |
| **Predictive Back Gesture (Android 13–16)** | PASS | `AndroidManifest.xml` enables `android:enableOnBackInvokedCallback="true"`; all screens use Navigation Compose `NavHost` without trapping back navigation. |
| **Large-Screen, Foldable & Android 16 Resizability** | PASS | `MainActivity` imposes **no** `screenOrientation` or `resizeableActivity="false"` locks; `CapturaNavGraph` adapts dynamically via `BoxWithConstraints` (`NavigationBar` < 600dp, `NavigationRail` >= 600dp) and constrained max widths (`widthIn(max = 600.dp)`). |
| **`POST_NOTIFICATIONS` Flow (Android 13+)** | PASS | Requested via runtime `ActivityResultContracts.RequestPermission` with clear rationale in Onboarding Permissions Wizard and Settings. |
| **Scoped Storage Only (Zero Broad Storage)** | PASS | Recordings/screenshots save strictly via `MediaStore` (`Movies/Captura`, `Pictures/Captura`); watermark picking uses `ActivityResultContracts.PickVisualMedia`; JSON backup/restore uses `CreateDocument`/`OpenDocument`. Zero `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, or `MANAGE_EXTERNAL_STORAGE`. |
| **Restricted Permissions Minimized** | PASS | `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` removed from `AndroidManifest.xml` (`PermissionManager` opens system `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`). |
| **`SYSTEM_ALERT_WINDOW` Optional & No-Overlay Mode** | PASS | `PermissionStep.SYSTEM_ALERT_WINDOW.isOptional = true`; excluded from mandatory onboarding; `AndroidPermissionSystemChecker.isOverlayFeatureSupported()` detects low-RAM/Android Go or missing overlay settings screen and automatically enters **No-Overlay Mode** (hides Floating HUD, uses Standby/Recording notification Start/Pause/Stop/Close, Quick Tile, Shake-to-Stop, and recording-only EGL Facecam). |

---

## 3. QA Test Matrix (Pre-Release Verification)

### Device & OS Coverage Matrix
| Dimension | Required Targets |
|---|---|
| **Android Versions** | Android 10 (API 29), Android 12 (API 31), Android 13 (API 33), Android 14 (API 34), Android 15 (API 35, 16 KB mode), Android 16 (API 36, adaptive resizability) |
| **Hardware Tiers** | Budget/Mid-range (3–4 GB RAM, MediaTek Helio / Snapdragon 6xx, 60 Hz LCD) & Flagship (12+ GB RAM, Snapdragon 8 Gen 3/Elite or Tensor G4/G5, 120 Hz LTPO OLED) |
| **Display Refresh Rates** | Fixed 60 Hz, Dual 60/90 Hz, Variable 1–120 Hz LTPO (verify FPS UI shows encoder capabilities & screen refresh note cleanly) |
| **OEM Skins** | Samsung One UI, Xiaomi HyperOS/MIUI (background autostart / overlay restrictions), OnePlus OxygenOS, Google Pixel Stock |

### Critical Functional & Stress Test Cases
1. **Marathon Capture (60+ Minutes):** 1080p 60 FPS @ 16 Mbps + Internal & Mic audio; verify zero A/V drift, stable memory footprint, no thermal encoder crash, and valid playable `.mp4` index.
2. **Low Storage Auto-Stop:** Reduce device free space below configured threshold (e.g., 150 MB); confirm 5-second monitor safely finalizes `MediaMuxer` and saves partial clip with notification.
3. **Incoming Phone Call Interruption:** Receive a cellular/VoIP call mid-recording with *Pause on Incoming Call* enabled; verify `AudioManager.MODE_RINGTONE`/`MODE_IN_CALL` triggers gapless `PAUSE`, and call termination auto-resumes with valid monotonic timestamps.
4. **App Swiped From Recents (`onTaskRemoved`):** Swipe Captura away while recording is live; verify `ScreenRecordService.onTaskRemoved` triggers synchronous flush and saves partial clip to `Movies/Captura`.
5. **Mid-Recording Rotation (`Original` vs `Portrait` vs `Landscape`):** Rotate device 90° during recording; verify `DisplayListener` invokes `VirtualDisplay.resize` and keeps `Original` aspect ratio crisp or holds locked orientation.
6. **A/V Sync Verification:** Record a rhythm or frame-counter test app for 15 minutes at 60 FPS & 120 FPS; confirm audio-video offset < ±30 ms in Media3 Player.
7. **Internal Audio Blocked by Third-Party App:** Record a DRM/opt-out app (`ALLOW_CAPTURE_BY_NONE`); verify `AudioCapturePipeline` emits `isInternalAudioSilentWarning = true`, shows notice `"This app blocks internal audio capture."` on Home with Mic Mode switch, and avoids silence-crash.
8. **Permission Revoked Mid-Session / Background:** Revoke `RECORD_AUDIO`, `CAMERA`, or `SYSTEM_ALERT_WINDOW` in Android Settings; confirm `FloatingOverlayService` exits silently into No-Overlay Mode without nagging, and `ScreenRecordService` degrades gracefully without crashing.
9. **Battery Saver / Aggressive OEM Kill:** Enable system Battery Saver during 30-minute capture; confirm foreground notification remains pinned and `MediaProjection.Callback.onStop()` cleanly saves clip if OS reclaims session.
10. **No-Overlay Mode + Facecam Recording-Only Test:** Verify on Android Go / denied overlay device that Floating HUD UI is completely hidden, Standby Notification **Start / Close**, Quick Settings tile, Shake-to-Stop, and CameraX + EGL recording-only Facecam compose cleanly into final MP4.

### Crash-Free & Privacy Consistency Check
- **Zero Crashlytics / Telemetry SDKs:** No Firebase Crashlytics, Analytics, or third-party error-reporting libraries are compiled or initialized in `CapturaApp` or `app/build.gradle.kts`, keeping the app 100% consistent with the **Zero Data Collection / On-Device Only** Privacy Policy.
- Crash-free validation is performed via local `logcat`, `StrictMode` debug soak tests, Robolectric unit suites (`./gradlew :app:testDebugUnitTest`), and Play Console opt-in Android Vitals (OS-level crash/ANR diagnostics reported only by users who opted into Android OS usage & diagnostics).
