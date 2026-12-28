# M5 test build

Adds the "M5 Test Lab" screen to the app, to check and measure the characters M6, M5 and v12 side by side.
It uses the app's own `FilamentRenderer` and the characters from `src/main/assets`; it holds no character of its own.

- Build: `./gradlew :app:assembleM5test`. It installs next to the normal app as "Companion M5 Test" (`com.example.virtualcompanion.m5test`).
- Remove the test: delete this folder and the two `m5test` blocks in `app/build.gradle.kts`.
