# GeoForge

**An ad-free GPS mocking tool for Android.**

Teleport your phone to any spot on Earth, or send it along a real route at the speed you choose. No ads, no tracking, no account. Just your location, wherever you want it.

## Features

- **Teleport**: tap the map, search for a place, or paste coordinates (`9.0192, 38.7525`), then mock that location.
- **Routes**: tap to set a start, stops and a destination. GeoForge follows real roads for walking, cycling or driving, or draws straight lines between the points.
  - Speed from 1 to 200 km/h, adjustable while moving
  - Pause, resume and loop
  - Live progress, remaining distance and arrival time
  - Stays at the destination when the route ends, until you stop it
- **Map providers**:
  - **OpenStreetMap** (default, free): Clean, Standard or Topographic map styles, OSRM routing and Nominatim search.
  - **Google Maps**: bring your own API key for map imagery, routing and search.
- **Light, dark or system theme**, switchable from the map screen (top-right) or Settings. The map turns dark along with the app.
- **Works in the background**: a foreground service with a progress notification and Pause/Stop actions.
- **Wide compatibility**: mocks the GPS, network and fused platform location providers, plus Google Play services' fused provider.

## Setup on the device

1. Enable Developer options: **Settings → About phone → tap Build number 7 times**.
2. **Developer options → Select mock location app → GeoForge**.
3. Allow the location permission (and notifications on Android 13+) when the app asks.

GeoForge checks whether it is the selected mock location app and walks you through these steps if it isn't.

## Using a Google Maps key

Open Settings → Map provider → Google Maps, paste your key, then tap **Save** and **Test key**. Enable these APIs for the key in Google Cloud Console:

| API | Used for |
|---|---|
| Map Tiles API | Map imagery (roadmap, satellite, hybrid, terrain, plus a dark roadmap style) |
| Routes API | Road-following routes |
| Geocoding API | Search and addresses for dropped pins |

The key is stored only on the device. If a Google request fails, GeoForge switches to the OpenStreetMap service for that request and shows a message.

> Google's map imagery is drawn with osmdroid through the Map Tiles API, because the Google Maps SDK can only read an API key that is built into the app.

## Building

Requires JDK 17.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

No API keys or secrets are needed to build.

## Stack

Kotlin, Jetpack Compose (Material 2), Navigation Compose, DataStore, Coroutines/Flow, osmdroid, OkHttp, kotlinx.serialization, and Play services location.
