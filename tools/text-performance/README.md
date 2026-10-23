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
