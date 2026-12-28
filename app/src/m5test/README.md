# M5 test build

Adds the M5 Test Lab screen to the app. The normal app itself now shows M5 too (`orange-creature-m5.glb`, chosen by `ACTIVE_MODEL` in `CompanionService.kt`).

- `assets/orange-creature-mobile-preview-v12.glb` **is the M5 character**, not v12. It has v12's file name on purpose: the app loads
  that name, and a file in a build type's own folder replaces the one from `src/main` in that build only. The real v12 stays in `src/main/assets`.
  Never copy this file to `src/main/assets`.
- `java/.../M5LabActivity.kt` is a test screen that exists only in this build. It uses the app's own `FilamentRenderer`.
- Build: `./gradlew :app:assembleM5test`. It installs next to the normal app as "Companion M5 Test" (`com.example.virtualcompanion.m5test`).
- Make the character file again: `glb-workspace/scripts/m5_glb_test.py milestones/M5_fur_v1 1024 --keep X.glb`, then `glb-workspace/scripts/m5_android_test_glb.py X.glb <the file above>`.
- Remove the test: delete this folder and the two `m5test` blocks in `app/build.gradle.kts`.
