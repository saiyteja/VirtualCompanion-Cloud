# B4: behaviour brain and everyday moves

The blue monkey decides by itself what it does next. New moves plus the app code for them **as a proposal**.
The app's own files are not changed by this milestone. All older characters and their files are untouched.

| File | What it is |
|---|---|
| `blue-monkey.glb` | the model: 5.0 MB (B3: 4.4 MB); same body, colours and joints; the 47 moves of B3 are identical, 11 are new |
| `PROPOSED_KOTLIN_CHANGE.patch` | app code, two sounds and tests, relative to the committed app |
| `preview_film.mp4` | the new moves, drawn in a browser with the look of the app |
| `app_emulator_sheet.jpg` | the app on an Android 12 emulator: sitting, bubble, foods, flying apple, jump |
| `report.json` | measured values of every clip |

## New moves
Stretch, Yawn, Scratch_Head, Scratch_Belly, Look_Around, Wave, Sit_Down, Sit (loop), Doze (loop), Tail_Play, Sit_Up.

## What the proposed code does
| File | Change |
|---|---|
| `MonkeyBrain.kt` (new) | chooses the next act from energy, mood, time of day, time alone and what it did lately; no Android code, so it can be tested |
| `MonkeyMemory.kt` (new) | keeps energy and mood on the phone; time while the monkey is hidden counts as rest |
| `MonkeyMovementController.kt` | asks the brain instead of the fixed round; sits, strolls, naps; gets up before it does what the user wishes |
| `MonkeyCompanion.kt` | bubble at the right height while it sits; a nap does not dim the screen; fewer pictures a second while it sits or dozes |
| `MonkeyCharacter.kt` | loads and saves the memory |
| `MonkeySounds.kt`, `assets/monkey_sounds/` | two quiet sounds: scratching, stretching |
| tests | `MonkeyBrainTest` (9, new), `MonkeyMovementControllerTest` (18, before 14) |

What the user asks for always comes first. No new permission, no notification, never angry: a low mood only makes it calmer.

## Tested
- 42 unit tests: among others never the same act twice in a row, four simulated hours at each of four times of the day, random wishes at four picture rates.
- One simulated hour alone: quiet (standing, sitting, dozing, napping) about 68 % of the time by day, 72 % in the evening, 93 % at night.
- In the app on an Android 12 emulator: own choices, sitting, nap with a tired monkey, energy and mood saved and restored, bubble and feeding while it sits, all menu entries, drag and drop, screen off and on. No crash.

## Not tested
- A real phone. The emulator is about eight times slower than the clips, so smoothness, sound and battery use have to be judged on a phone.
- The double tap in this run: the slow emulator read it as two single taps. Its code is unchanged except for the mood.
- In `Fall`, a few hair tips leave the window for a moment, as in B3.

## Apply
From the repository root: `git apply glb-workspace/milestones/B4_behaviour_v1/PROPOSED_KOTLIN_CHANGE.patch`,
then copy `blue-monkey.glb` to `app/src/main/assets/`.

## Rebuild
From `glb-workspace`: `b4_glb.py OUT.glb scripts/b2_colours.json`, `b4_check.py OUT.json`, `b4_sounds.py OUT_DIR`.
