# Startup profile

The release build uses two profiles, so that Android prepares in advance the code that runs when the app opens
([baseline profiles](https://developer.android.com/topic/performance/baselineprofiles/overview)):

- [`app/src/main/baselineProfiles/baseline-prof.txt`](../app/src/main/baselineProfiles/baseline-prof.txt): opening the
  app and the main screens;
- [`app/src/main/baselineProfiles/startup-prof.txt`](../app/src/main/baselineProfiles/startup-prof.txt): only opening
  the app. R8 uses it to keep that code together in the APK.

> Record them again when the launch or the Home change a lot, and when Compose changes version.

## Recording

`BaselineProfileGenerator` drives the app. It needs an emulator with Android 13 or later, in English, and the internet
(the seasonal titles on the Home).

```
./gradlew :app:assembleBenchmark :macrobenchmark:assembleBenchmark -Pandroid.injected.build.abi=x86_64
adb install -r -t app/build/intermediates/apk/benchmark/app-x86_64-benchmark.apk
adb install -r macrobenchmark/build/intermediates/apk/benchmark/macrobenchmark-benchmark.apk
adb shell am instrument -w -e class tachiyomi.macrobenchmark.BaselineProfileGenerator \
    -e androidx.benchmark.enabledRules BaselineProfile -e androidx.benchmark.suppressErrors EMULATOR \
    tachiyomi.macrobenchmark/androidx.test.runner.AndroidJUnitRunner
```

The results are in `/sdcard/Android/media/tachiyomi.macrobenchmark/` on the emulator. The startup profile is the one of
the `startup` test; the baseline profile is the one of both tests together, sorted and without duplicates.
