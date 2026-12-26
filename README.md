# GeoForge

**An ad-free GPS mocking tool for Android.**

Teleport your phone to any spot on Earth, or send it along a real route at the speed you choose. No ads, no tracking, no account. Just your location, wherever you want it.

<p align="center">
  <img src="docs/screenshots/teleport-dark.png" width="200" alt="Teleport, dark theme">
  <img src="docs/screenshots/route-light.png" width="200" alt="Route planning, light theme">
  <img src="docs/screenshots/trip-light.png" width="200" alt="Trip in progress">
</p>
<p align="center">
  <img src="docs/screenshots/floating-window.png" width="200" alt="Floating progress window over the home screen">
  <img src="docs/screenshots/settings-dark.png" width="200" alt="Settings, background section">
  <img src="docs/screenshots/about-dark.png" width="200" alt="About">
</p>

## Features

- **Teleport**: tap the map, search for a place, or paste coordinates (`48.8584, 2.2945`), then mock that location.
- **Place search**: results are biased to the area you are looking at, and route stops are named after the place you picked.
- **Routes**: tap to set a start, stops and a destination. GeoForge follows real roads for walking, cycling or driving, or draws straight lines between the points.
  - Speed from 1 to 200 km/h, adjustable while moving
  - Pause and resume
  - Use your real location as the starting point or the destination
  - At the destination: stop, reverse (drive back and forth), or restart from the beginning
  - Resolution: one fix per update interval, or a fix every ~5 m or ~1 m along the route (up to 10 a second)
  - Live progress, remaining distance and arrival time
  - Track position: keeps the moving position centred at a fixed zoom, gliding smoothly along the route
  - Stays at the destination when the route ends, until you stop it
- **Map providers**:
  - **OpenStreetMap** (default, free, no key):
    - **Clean** vector map (MapLibre with OpenFreeMap tiles), drawn only from its style's colours and labels, with no icon sprite to download.
    - Standard and Topographic raster styles.
    - OSRM routing and Nominatim search.
  - **Google Maps**: bring your own API key for map imagery, routing and search.
- **Light, dark or system theme**, switchable from the map screen (top-right) or Settings. The map turns dark along with the app.
- **Keeps forging in the background**, which is what you need to test tracking apps:
  - Foreground service with a progress notification and Pause/Stop actions.
  - Asks to be exempt from battery optimization, and holds a wake lock while a trip runs so mocking continues with the screen off.
  - On Xiaomi, Samsung and similar phones, also allow Autostart / "No restrictions" (Settings → Background → App battery settings).
- **Floating progress window**: while you are in another app, a small draggable card shows remaining distance, speed and ETA, with Pause and Stop buttons. Tap it to return to GeoForge. It needs "Display over other apps" and can be turned off in Settings.
- **Wide compatibility**: mocks the GPS, network and fused platform location providers, plus Google Play services' fused provider.

## Setup on the device

1. Enable Developer options: **Settings → About phone → tap Build number 7 times**.
2. **Developer options → Select mock location app → GeoForge**.
3. Allow the location permission (and notifications on Android 13+) when the app asks.
4. Optional: when you start your first trip, GeoForge offers to turn off battery optimization and enable the floating window.

GeoForge does not need the "Allow all the time" background location permission. It writes locations rather than reading them, and its foreground service keeps it running.

GeoForge checks whether it is the selected mock location app and walks you through these steps if it isn't.

## Using a Google Maps key

Open Settings → Map provider → Google Maps, paste your key, then tap **Save** and **Test key**. Enable these APIs for the key in Google Cloud Console:

| API | Used for |
|---|---|
| Map Tiles API | Map imagery (roadmap, satellite, hybrid, terrain, plus a dark roadmap style) |
| Routes API | Road-following routes |
| Geocoding API | Search and addresses for dropped pins |

The key is stored only on the device. If a Google request fails, GeoForge switches to the OpenStreetMap service for that request and shows a message.

> Google's map imagery is drawn with MapLibre through the Map Tiles API, because the Google Maps SDK can only read an API key that is built into the app.

## Building

Requires JDK 17.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

No API keys or secrets are needed to build.

### Release builds

Release builds are minified and include only `arm64-v8a` and `armeabi-v7a` native libraries. To sign them, create a git-ignored `keystore.properties` in the project root:

```properties
storeFile=/absolute/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without it, `./gradlew assembleRelease` produces an unsigned APK.

### Map style

`app/src/main/assets/styles/{light,dark}.json` are generated by `tools/make_styles.py` from `tools/gebeta_light_theme.json` (the [AfriGebeta](https://github.com/AfriGebeta/sprite) light theme, an OSM Bright derivative). The script points the style at OpenFreeMap tiles and glyphs, removes the sprite and icons, and derives the dark variant from the same colours.

## Updates and releases

On start, GeoForge asks GitHub for the latest release. If it is newer than the installed version, an update screen shows what's new and downloads the APK. The app checks that the file is GeoForge and newer, then opens Android's installer (Android also refuses any APK not signed with the same key). "Later" hides that version for a day.

To publish a release:

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Write the notes in `docs/releases/<version>.md` (Markdown bullets show in the app).
3. Commit and push `master`, then run `tools/release.sh`. It builds and verifies the signed APK and creates the `v<version>` GitHub release with it attached. `tools/release.sh --dry-run` only builds.

## Stack

Plain Java with hand-written Android Views (no Compose, no AppCompat), MapLibre Native, OkHttp, and Play services location. Settings live in SharedPreferences; work runs on a small thread pool. A few UI helpers (`AnimatedTextView`, `CubicBezierInterpolator`, parts of `AndroidUtilities`) come from [Telegram for Android](https://github.com/DrKLO/Telegram).

## Credits

Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors. Tiles: [OpenFreeMap](https://openfreemap.org), [OpenMapTiles](https://openmaptiles.org) schema. Routing: [OSRM](https://project-osrm.org). Search: [Nominatim](https://nominatim.org).

## License

GPL-2.0. See [LICENSE](LICENSE). GeoForge includes code from Telegram for Android, which is GPL-2.0.
