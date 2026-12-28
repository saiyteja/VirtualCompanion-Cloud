# B3: feeding, tricks and sleep

The moves from the feed-and-sleep video, animated from scratch, plus the app code for them **as a proposal**.
The app's own files are not changed by this milestone. All older characters and their files are untouched.

| File | What it is |
|---|---|
| `blue-monkey.glb` | the model: 4.4 MB (B2: 5.3 MB), 67,110 triangles (B2: 96,560), 81 joints, 4 materials, no textures |
| `PROPOSED_KOTLIN_CHANGE.patch` | the app code, food pictures, sounds and tests, relative to the committed app (B2) |
| `app_film.mp4` | film from the real app on an Android 12 emulator, taken picture by picture and played at 30 a second |
| `app_emulator_sheet.jpg` | single pictures from the same app |
| `report.json` | measured values of every clip |

## New moves
Curious, Hope, Eat, Love, Dance, Cheer, and for both directions Flip, Cartwheel, Handstand, Bedtime, Asleep, Wake.
`Sleep` from B2 is replaced by Bedtime, Asleep and Wake. All other B2 moves are kept, now with 60 steps a second instead of 30.

## What the proposed code does
| File | Change |
|---|---|
| `InertialPose.kt` (new) | a change of move never jumps: the old movement runs out softly under the new one, and can be interrupted at any time |
| `filamentRenderer.kt` | one clock for body and window, taken from the screen; uses `InertialPose`; a limit for pictures per second |
| `MonkeyMovementController.kt` | eating, tricks, love, sleep, waking; the window starts and stops softly; a move in the air is never cut off |
| `MonkeyCompanion.kt` (new) | brings movement, bubble, flying food, sky and sounds together |
| `MonkeyBubble.kt` (new) | the bubble with Food and Sleep, which grows into the four foods; light and dark |
| `MonkeyFoodFlight.kt` (new) | the food flies from the bubble into the hands |
| `MonkeySky.kt` (new) | evening light, Zs, hearts and confetti; lets touches through |
| `Spring.kt`, `MonkeyPaths.kt` (new) | spring for the bubble; travel of the window, written by `b3_paths.py` |
| `MonkeySounds.kt`, `assets/monkey_sounds/` | eleven more short sounds made from formulas |
| `assets/monkey_food/` (new) | four food pictures made from the models in the hands |
| `CompanionService.kt` | tap opens the bubble, double tap shows a trick, the menu gets the look of the bubble; nothing is drawn while the screen is off |
| tests | movement (13) and soft changes (4) |

Two switches: `ACTIVE_MODEL` in `CompanionService.kt` selects the character, `DIM_WHILE_SLEEPING` in `MonkeySky.kt` the evening light.

## Apply
From the repository root, on the committed app: `git apply glb-workspace/milestones/B3_feed_sleep_v1/PROPOSED_KOTLIN_CHANGE.patch`,
then copy `blue-monkey.glb` to `app/src/main/assets/`.

## Tested
- 18 unit tests: among others one simulated hour with random wishes at each of four picture rates, and soft starts and stops of the window.
- In the real app on an Android 12 emulator: bubble on the floor and on the wall, light and dark, tap outside; banana and melon; the whole act; sleep, waking by tap; double tap; drag and drop; menu with Love, Stay here and Hide; screen off (no processor time used). No crash.
- While the screen is dimmed for sleep, touches still reach the app below.
- The orange creature M7 with the new code: walks, climbs, opens its old menu.

## Not tested
- A real phone. The emulator draws about five pictures a second, so real smoothness, battery use and sound have to be judged on a phone. The film shows every picture that the app draws, at the right speed.
- Pinch to resize, turning the phone, the menu entries Feed, Sleep and Play of the monkey (the same code runs from the bubble or in unit tests).
- Android versions other than 12.
- In `Fall`, a few hair tips leave the window by 0.3 % of its height for a moment.

## Rebuild
From `glb-workspace`: `b3_glb.py OUT.glb scripts/b2_colours.json [FOOD_DIR]`, `b3_check.py OUT.json`, `b3_sounds.py OUT_DIR`,
`b3_paths.py OUT.kt`. After a change of the clips, model and `MonkeyPaths.kt` must be replaced together.
