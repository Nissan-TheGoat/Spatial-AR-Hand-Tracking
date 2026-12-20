# AirScreens — Mixed-Reality Spatial Window Viewer

AirScreens is a native Android app (Kotlin, Jetpack Compose, Material 3, minSdk 26) that turns an ARCore-supported phone into a 6DoF mixed-reality viewer. It renders live floating **YouTube**, **Browser**, **Clock**, and **Notes** windows anchored in 3D space over the rear camera feed using **ARCore** and **SceneView / Filament**.

---

## Core Architecture

- **AR Tracking & Rendering (`com.example.ar`)**
  - Uses `io.github.sceneview:arsceneview` (Filament + ARCore, no deprecated Sceneform).
  - Configures `HORIZONTAL_AND_VERTICAL` plane finding, `ENVIRONMENTAL_HDR` light estimation, auto-focus, and automatic depth when supported.
  - Wraps each window in a `SpatialWindowNode` combining an ARCore `AnchorNode`, a live external `SurfaceTexture` `PlaneNode`, a dark glass shadow bezel, and a state-driven perimeter highlight (cyan = focused, indigo = aimed/hovered, amber = locked).
- **Extensible Window Engine (`com.example.windows`)**
  - Implements the generic `WindowType` plugin interface and `WindowRegistry`. Add a new floating app by implementing `WindowType` + `SpatialWindowRenderer` and registering it in `WindowRegistry.kt`.
  - **YouTube & Browser** (`WebViewTextureRenderer`): Renders real Android `WebView` instances into a Filament `SurfaceTexture` via `Canvas.lockHardwareCanvas()`, with JavaScript, DOM storage, autoplay, fullscreen-in-place (`onShowCustomView`), safe URL/search bar, per-window volume/mute JS bridge, and IME text input forwarding.
  - **Clock**: Live glassmorphic clock rendered at 1024×576 with sweeping seconds arc and interactive Stopwatch mode.
  - **Notes**: Locally saved editable notes rendered onto a rounded glass card and persisted via Room.
- **Persistence (`com.example.data`)**
  - **Room** stores all windows (type, title, URL/note content, width/height, distance, yaw, volume, mute, lock, pin state).
  - **DataStore Preferences** stores first-launch safety acceptance and plane mesh visibility.
- **Android XR Readiness (`XrCompatibilityHelper`)**
  - Performs safe runtime feature checks for `android.software.xr.api.spatial` and `android.software.xr.api.openxr` so future XR glasses modes can plug in without breaking standard phones.

---

## Requirements

- **Physical ARCore-supported Android phone** running Android 8.0+ (API 26+) with **Google Play Services for AR** installed.
- **Do NOT run ARCore features in a standard emulator** — ARCore requires real camera optics and calibrated IMU motion sensors (this app marks `com.google.ar.core` as `required` in `AndroidManifest.xml`).
- Android Studio Ladybug / Meerkat or newer with JDK 11+ / Gradle Kotlin DSL.

---

## Build & Run on a Real Phone

1. Open this project in Android Studio and wait for **Gradle Sync** to download ARCore (`com.google.ar:core`) and SceneView (`io.github.sceneview:arsceneview`).
2. Enable **Developer Options** and **USB Debugging** on your ARCore-certified Android phone.
3. Connect the phone via USB, select it as the run target in Android Studio, and click **Run**.
4. On first launch:
   - Read and confirm the safety notice (*"Watch your surroundings while using AR."*).
   - Grant **Camera** permission.
   - Install or update **Google Play Services for AR** if prompted.
5. Move the phone slowly across a textured wall or table until tracking locks (**6DoF Locked**), then tap **Place window 1.5 m ahead** or open **Add** to place more windows.

### Command-Line Debug Build

```bash
./gradlew :app:assembleDebug
```

---

## Generate a Signed Release APK

1. In Android Studio, open **Build → Generate Signed App Bundle / APK…**.
2. Choose **APK** and click **Create new…** (or select your existing `.jks` keystore).
3. Select the **release** build variant and complete the wizard.
4. Or via CLI using environment variables (never commit keystore passwords):

```bash
export KEYSTORE_PATH=/path/to/your-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password
./gradlew :app:assembleRelease
```

---

## Known Limitations

1. **YouTube Playback / DRM**: Some protected YouTube streams, ads, or restricted embeds may limit playback or volume control inside an offscreen WebView. The YouTube window supports both `m.youtube.com` and the YouTube IFrame Player API wrapper for watch links.
2. **WebView Frame Rate & Thermals**: Drawing live WebViews to Filament `SurfaceTexture` via `lockHardwareCanvas()` runs at ~24 fps per active window. Keeping 1–3 video/web windows open simultaneously is recommended to avoid battery drain or thermal throttling.
3. **Single-Session ARCore Anchors**: Saved layouts (types, URLs, notes, sizes, distances) persist locally between app launches via Room, and are re-anchored cleanly relative to your fresh tracking session via automatic arc restore or the **Recenter** button. World-locked room persistence across app restarts requires ARCore Cloud Anchors (not enabled here).
4. **Hidden WebView IME Behavior**: Virtual keyboards vary across OEMs; tapping a text field inside a WebView launches AirScreens' docked keyboard bridge bar so text reliably injects into focused DOM inputs.
5. **Android XR**: `XrCompatibilityHelper` prepares feature detection, but full Android XR Jetpack Compose Spatial Panels require dedicated XR SDK libraries and hardware.

---

## Actions Needed From You

- Run **Gradle Sync** in Android Studio after opening the project.
- Test on a **physical ARCore-certified Android phone** (not an emulator) with good room lighting.
- Provide your own release signing keystore when publishing or distributing a signed APK/AAB.
