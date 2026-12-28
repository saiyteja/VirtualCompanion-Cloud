# M5 character in the Android app: test report

Written for the isolated test. Afterwards M5 was also made the active character of the normal app on this branch (`orange-creature-m5.glb`, `ACTIVE_MODEL` in `CompanionService.kt`); v12 stays in place. Nothing is merged into `main`.

## How it is isolated
- New build type `m5test` in `app/build.gradle.kts` (18 added lines). Own app id `com.example.virtualcompanion.m5test`, so it installs next to the normal app.
- `app/src/m5test/` holds the M5 model under the file name the app already loads, and a test screen ("M5 Test Lab"). No file in `app/src/main` was changed.
- Build: `./gradlew :app:assembleM5test`. APK 44.2 MB (v6 and v9 left out), sha256 `4aca27e710ea27d0bcc60ed095f2d6564f9d44c15a1e16dbe8ec99e4ffcd287a`.

## Where it was tested
Android 12 emulator, 720 x 1480, without hardware acceleration (about 4 pictures per second for both characters). The app's own unchanged code and Filament 1.56.0 did the drawing.
**Not tested on a real phone.** Real speed, graphics memory, battery and touch feel are unknown.

## Correction to the M5_fur_v1 report
Its export size of 4.0 MB does not hold for this app. That file stored the sliders in a compact ("sparse") form that Filament ignores: the model loads, but no expression shows.
Stored in full, the GLB is **15.6 MB** (3.5 MB compressed inside the APK). `scripts/m5_android_test_glb.py` does this. The Blender file is not affected.

## Results
| Test | Result |
|---|---|
| Load the 1K GLB | Works |
| Direction, left/right, turning | Works; faces the way it walks |
| Scale | Works, about 5% larger than v12; **ear tips are cut off at the top of the window**, feet touch the bottom edge |
| Transparent background | Works (corner opacity 0) |
| Fur and material | Works; **lighter and yellower than v12** under the app's lights |
| 26 sliders | All accepted; 24 change the picture, `Mouth_Close` and `Mouth_Seal_Corrective` are meant to do nothing |
| 54 bones | All found, all can be moved; all 13 walk bones and `spine` found by the app |
| Existing walk | Works |
| Position at the bottom, screen edges | Works, same positions as v12 |
| Existing climb code | Runs, does not look like climbing (M7) |
| Drag, drop and fall, tap, long-press menu, Hide | Works |
| Love, Play, Sleep, Feed tray | Works |
| Sizes 100, 220 and 360 dp | Works (set through the saved size) |
| Menu: Surprised, Sleepy, speech A E I U | Works |
| Menu: Blink, speech O | Command runs; too short to photograph here. Both sliders pass on their own |
| Menu: Happy, Sad, Angry | **Only the brows move** |
| Idle | **Stands still with arms spread** (no idle clip yet) |
| Attack | Not tried; M5 has no such clip, like v12 |
| Pinch to resize, double tap, dragging food | Not tested |

No crash in the final setup. (An older emulator graphics driver could not run the app's standard Filament material; see the note at the end.)

## Measurements (same emulator, same test screen)
| | v12 | M5 |
|---|---|---|
| Load time | 17.6 s | 9.6 s |
| Pictures per second (limited by the emulator) | 4.3 | 3.9 |
| Processor, one core | 73% | 75% |
| App memory after clean-up (without graphics memory) | 93 MB | 93 MB |
| Texture memory, calculated | 201 MB | 13 MB |
| GLB | 51.3 MB | 15.6 MB |

Only the comparison between the two columns means something; a phone is many times faster. v12 was loaded after M5 in the same run.
The emulator does not report graphics memory, so the texture figures are calculated from the picture sizes.

## Needed for M6 (GLB only, no Kotlin)
1. Store the sliders in full, never sparse. Then reduce the size: only about 1,600 of the vertices move with the face, so the head can be split from the body.
2. Fix the framing: the app frames the model's bounding box. The long tail also shifts the turning centre. Both can be solved in the GLB.
3. Match the colour under the app's lights (darker, redder base colour), then compare with v12 again.
4. Keep `Gentle_Idle` in every GLB. The climb code turns the spine further every frame and relies on this clip to reset it. The test GLB has a motionless one.

## Needed for M7
1. A real `Gentle_Idle` with relaxed arms and breathing.
2. Climbing made for this body.
3. Watch the 673 folded faces in the new clips.

## Kotlin changes to decide on (nothing implemented)
**No bone mapping change is needed.**
1. `FilamentRenderer.applyMorphWeights()` sets every slider it was not given to 0, which wipes the smile from the mouth clip while the brows move. Either keep the clip's values there, or have
   `CompanionService.cycleNextExpressionTest()` send the full expression (for example Happy = `Brow_Happy` + `Lid_Happy` + `Mouth_Happy`). The second is smaller and does not touch v12.
2. The final integration needs its own `ActiveModel` entry and file name instead of the test's file replacement.
3. If the M7 climb is a clip, `syncAnimationWithMovementState()` must play it, and the procedural climb must be off for this model.
4. Cosmetic: the expression messages say "v12:".

## Note on old devices
The first emulator driver offered only 256 shader constants and Filament's standard lit material stopped with an error. Not checked with v12, but v12 uses the same material. Phones with OpenGL ES 3.1 normally offer more.
