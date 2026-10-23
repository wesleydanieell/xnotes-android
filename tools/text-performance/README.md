# Text outline benchmark

An opt-in Android instrumentation runner compares the full layout → glyph contours →
mesh pipeline over eight widths on the same device. It uses a synthetic Portuguese
paragraph, checks curve conversion, warms both implementations, and reports the median
of three runs in milliseconds per layout. It does not read or modify notes.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest \
  --init-script tools/text-performance/benchmark.gradle \
  -Pandroid.injected.build.abi=arm64-v8a
adb install -r -t app/build/intermediates/apk/debug/app-debug.apk
adb install -r -t app/build/intermediates/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.xnotes.debug.test/com.xnotes.platform.GlyphOutlineBenchmark
```

The device may ask to allow installation of the test package. The benchmark is
meaningful on Android 14/API 34 or newer, where native path iteration is available.
Older Android versions retain the sampled implementation. The result measures the
text geometry pipeline, not end-to-end frame rate or input latency.

The runner also reports `cached_cold_ms` (first eight widths with the new prepared
layout and line mesh caches), `cached_warm_ms` (median of three repeated sweeps),
and `native_bitmap_ms` (StaticLayout layout plus software Canvas drawing). The
bitmap is allocated before timing. Clearing and drawing are included, while GL
upload and composition are excluded. These values compare CPU work in different
pipelines; they cannot establish a frame-rate advantage for a native overlay.
The prototype stays in the test runner and does not change the editor rendering.

## Redmi Pad 2 result

Measured on 2026-10-23 on Redmi Pad 2 (25040RP0AG), arm64 debug build,
2,085 Portuguese characters, eight widths (300–750 content px):

| Pipeline | Milliseconds per width |
| --- | ---: |
| Sampled outlines, uncached | 728.18 |
| Native path curves, uncached | 247.03 |
| Prepared layout + cached line geometry, first sweep | 52.06 |
| Prepared layout + cached line geometry, repeated sweeps | 14.80 |
| StaticLayout drawing to software bitmap | 7.52 |

Curve conversion checks passed. The cached implementation reduced CPU time by
about 4.7× on its first sweep and 16.7× on repeated widths compared with uncached
native curves in this workload. The first sweep also reuses lines across widths;
it is not eight isolated cold starts. Values exclude input handling, scene updates,
GPU uploads and presentation. They do not predict gesture latency or FPS. The
bitmap result motivates further renderer investigation, but is not evidence that
adding a second rendering surface would improve the production editor.
