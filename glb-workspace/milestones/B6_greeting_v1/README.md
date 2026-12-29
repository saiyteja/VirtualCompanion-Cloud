# B6: greeting, sleeping and waking

After an unlock the blue monkey greets the user, at night it sleeps with a cap and a blanket, and in the morning it wakes
up in front of the user. New moves plus the app code for them **as a proposal**. The app's own files are not changed by
this milestone. All older characters and their files are untouched.

| File | What it is |
|---|---|
| `blue-monkey.glb` | the model: 8.5 MB (B5: 6.6 MB); same body and colours; the 75 clips of B5 move the same as before, 18 are new; new joints for cap, blanket and the tuft of hair under the cap |
| `PROPOSED_KOTLIN_CHANGE.patch` | app code and tests, relative to the committed app |
| `preview_film.mp4` | the new moves, drawn in a browser with the look of the app |
| `app_emulator_sheet.jpg` | the app on an Android 12 emulator |
| `report.json` | measured values of every new clip |

## New moves
Hello, Hello_Hop; for both sides: Peek, Peek_Boo, Run (loop), Joy, Night_Down, Sleep_Eye, Sleep_Turn, Night_Rise.

## How it behaves
| Phone was locked for | Greeting |
|---|---|
| less than 2 minutes | none, it goes on with what it did |
| 2 to 30 minutes | a small hello where it stands (three versions) |
| 30 minutes to 4 hours | looks in from a side of the screen (two versions), comes in and waves or hops |
| more than 4 hours | runs in, jumps, arms out, hearts; sometimes a kiss or a flip after it |
| first unlock from 6:00 to 9:59, locked for an hour or more | is found asleep, wakes up, rubs its eyes, stretches, waves |
| from 22:00 to 5:59, more than 2 minutes | stays asleep, opens one eye, smiles, sleeps on; no sound |

- At night, left alone for a minute, it goes to bed by itself: silently, and the screen is not dimmed. It sleeps until
  6:00. From 21:00 it yawns more often.
- Sleeping, one tap: one eye, turns over. A second tap within 15 seconds: wakes up. At night it yawns and goes back to bed
  after a minute alone; by day it stretches and says hello.
- "Sleep" in the menu dims the screen as before; at night with cap and blanket, by day without.
- After "Sleep" or "Stay here" there is no greeting. With music the dance comes first.
- From an app back to the home screen is not an unlock. If the home screen is seen only a minute after the unlock or
  later, there is no greeting either.
- A tap, food or a drag ends the greeting. Only while it peeks from the edge it first comes in (4 seconds at most).
- New switch "Greet me" on the settings page. It only concerns the greeting; the night sleep stays.

Only the time of the last lock (in memory) and the day of the last good morning (on the phone) are remembered. No new
permission, no internet.

## What the proposed code does
| File | Change |
|---|---|
| `MonkeyGreeting.kt` (new) | which greeting after which time; `AwayTime` measures the time away; no Android code, so both can be tested |
| `CompanionPresence.kt`, `CompanionService.kt`, `CompanionCharacter.kt`, `ClassicCharacter.kt` | hand the time away to the character at the first sight after an unlock; the older characters ignore it |
| `MonkeyMovementController.kt` | the new moves, greeting, night, the two taps |
| `MonkeyCompanion.kt`, `filamentRenderer.kt` | show, hide and shrink cap and blanket; hearts |
| `MonkeyBrain.kt`, `MonkeyMemory.kt`, `MonkeyCharacter.kt` | bedtime, more yawns, the day of the last good morning |
| `CompanionSettings.kt`, `MainActivity.kt`, `SettingsScreen.kt`, `strings.xml` | the switch |
| tests | `MonkeyGreetingTest` (15, new); `MonkeyBrainTest` and `MonkeyMovementControllerTest` now expect a real sleep at night |

## Tested
- 71 unit tests, 15 of them new: which greeting after which time, once a morning, measuring the time away, every greeting
  and its place on the screen, the night without a sound, both taps, food and drag during every greeting, "Sleep", "Stay
  here" and music, and random unlocks at random moments with random wishes.
- All new clips are never frozen and stay inside the window; only the peeking ones reach over it, on the side that is
  behind the edge of the screen.
- In the app on an Android 12 emulator: hello, peek, joy with hearts, no greeting after a short lock, night unlock, first
  and second tap, good morning and joy at the next unlock of that morning, going to bed alone, dragging out of the joy,
  "Sleep" by the menu and an unlock after it, the switch off. The app did not crash. For this a test-only build stretched
  the measured seconds into hours; that line is not in the patch.

## Not tested
- A real phone. The emulator is several times slower than the clips, so smoothness, battery use and the moment right after
  the unlock have to be judged there.
- In the emulator: food and music during a greeting, and the place "Only on the home screen" with an app opened first
  (unit tests only). The sound was not heard, only that the right ones are asked for or not.

## Apply
From the repository root: `git apply glb-workspace/milestones/B6_greeting_v1/PROPOSED_KOTLIN_CHANGE.patch`,
then copy `blue-monkey.glb` to `app/src/main/assets/`.

## Rebuild
From `glb-workspace/scripts`: `b6_glb.py OUT.glb b2_colours.json`, `b6_check.py OUT.json`.
