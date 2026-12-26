# Performance

Measured on a Xiaomi (serial 22ab7278), release build, with `am start -S -W`, `dumpsys gfxinfo` and `dumpsys meminfo`.
The map draws on its own OpenGL surface, so `gfxinfo` frames are the app's own UI (panels, buttons, sheet), not map tiles.

## Baseline: 2.3.1 (Jetpack Compose), 2026-12-26

| Measure | Result |
|---|---|
| APK | 21,211,932 bytes |
| Cold start, 5 runs | 170, 192, 179, 186, 180 ms |
| Memory at idle | 163 MB PSS, 290 MB RSS |
| Memory during a trip | 178 MB PSS |
| Teleport/Route switch ×6 | 348 frames, 1.7% janky, p50 7 ms, p99 13 ms |
| Route sheet scroll ×8 | 698 frames, 0% janky, p50 5 ms, p99 9 ms |
| Running trip, 10 s | 669 frames, 82% janky, p50 19 ms, p99 25 ms |
| Running trip with tracking, 10 s | 789 frames, 55% janky, p50 24 ms, p99 32 ms |

## Java rewrite (plain Views), 2026-12-26

Same device and method. Frame counts differ because the Views only redraw what changes.

| Measure | 2.3.1 Compose | Java Views |
|---|---|---|
| APK | 21,211,932 bytes | 20,023,442 bytes |
| Cold start, 5 runs | 170, 192, 179, 186, 180 ms | 200, 184, 181, 186, 179 ms |
| Memory at idle | 163 MB PSS | 141 MB PSS (Java heap 2.8 MB) |
| Memory during a trip | 178 MB PSS | 172 MB PSS |
| Teleport/Route switch ×6 | 1.7% janky, p50 7 ms, p99 13 ms | 0% janky, p50 5 ms, p99 6 ms |
| Route sheet scroll ×8 | 0% janky, p50 5 ms, p99 9 ms | 0% janky, p50 5 ms, p99 6 ms |
| Running trip, 10 s | 82% janky, p99 25 ms | 0.25% janky, p99 32 ms |
| Running trip with tracking, 10 s | 55% janky, p99 32 ms | 0% janky, p99 23 ms |

Each trip tick now updates only the position and line sources and the panel's changed text. Compose recomposed the
whole screen and re-uploaded every GeoJSON source each tick.
