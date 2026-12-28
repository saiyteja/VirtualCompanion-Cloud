# B2: blue monkey for the app

The monkey from B1 as a model file for the app, plus the app code it needs **as a proposal**.
The app's own Kotlin files are not changed by this milestone. All older characters and their files are untouched.

| File | What it is |
|---|---|
| `blue-monkey.glb` | the model: 5.3 MB, 96,560 triangles, 60 bones, 3 materials, no textures |
| `PROPOSED_KOTLIN_CHANGE.patch` | the app code, sounds and tests, relative to the committed app |
| `app_emulator_sheet.jpg` | pictures from the real app on an Android 12 emulator |
| `report.json` | measured values |

## Moves in the model
Walk, Jump, Climb_Up, Climb_Down, Cling, Rest, Bonk and Fall exist for the right (`_R`) and the left (`_L`) edge.
Idle, Land, Drop, Land_Soft, Held and Sleep exist once. Faces: Happy, Sad, Surprised, Angry, Blink, Sleepy, Eat, Dizzy.
Shadow, dust, stars and speed lines are part of the model, so they need no app code.

## What the proposed code does
| File | Change |
|---|---|
| `MonkeyMovementController.kt` (new) | decides what the monkey does and moves the window at the speed of its steps |
| `MonkeySounds.kt` (new), `assets/monkey_sounds/` (new) | seven short sounds made from formulas; quiet when the phone is silent or on vibrate, or when music or a video plays |
| `CompanionService.kt` | adds the monkey to the list of characters and selects it; screen edges, drag, menu and sleep for the monkey |
| `filamentRenderer.kt` | soft fade between two moves; the last frame of a one-time move is held |
| `MovementController.kt` | only the word `open` in four places, so that the monkey can have its own version |
| `MonkeyMovementControllerTest.kt` (new) | seven automatic tests of the movement |

The patch also holds the M7 change that was paused (fade, and walk and climb moves of the orange creature), because the fade is shared.

To go back to an older character, change `ACTIVE_MODEL` in `CompanionService.kt`.

## Apply
From the repository root, on the committed app: `git apply glb-workspace/milestones/B2_app_v1/PROPOSED_KOTLIN_CHANGE.patch`,
then copy `blue-monkey.glb` to `app/src/main/assets/`.

## Tested
- Unit tests of the movement, including one simulated hour at each of three speeds.
- In the real app on an Android 12 emulator: full round on the right, and on the left as far as the slip, drag and drop, menu, Expressions, Love, Play, Feed, Sleep, Hide. No crash.
- The orange creature with the new code: walks and climbs.

## Not tested
- A real phone. The emulator draws in software and is far too slow to judge smoothness, battery use or sound.
- Pinch to resize with the monkey.
- Drawing load: the monkey has about 2.8 times as many triangles as the orange creature M7. In the emulator it needs about 40 s until it is first visible (M7: 14 s). A phone draws with its graphics chip, so this should be far shorter there, but it has to be checked. If it is heavy, use fewer fur tufts (`density` in `b1_monkey.build`).

## Rebuild
From `glb-workspace`: `b2_glb.py OUT.glb scripts/b2_colours.json`, `b2_check.py OUT.json`, `b2_sounds.py OUT_DIR`.
The speeds in `MonkeyMovementController.kt` come from `b2_clips.py` and must change together with it.
