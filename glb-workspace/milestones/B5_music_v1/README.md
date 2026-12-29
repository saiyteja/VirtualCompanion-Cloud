# B5: headphones and dancing to music

While music plays, the blue monkey puts on rainbow headphones, dances, rests on its back and dances again. New moves plus
the app code for them **as a proposal**. The app's own files are not changed by this milestone. All older characters and
their files are untouched.

| File | What it is |
|---|---|
| `blue-monkey.glb` | the model: 6.6 MB (B4: 5.0 MB); same body and colours; the 58 moves of B4 are identical, 17 are new; new joints for the headphones and ten small stars |
| `PROPOSED_KOTLIN_CHANGE.patch` | app code and tests, relative to the committed app |
| `preview_film.mp4` | the new moves, drawn in a browser with the look of the app; dance and rest are shortened; the tune is only in the film |
| `app_emulator_sheet.jpg` | the app on an Android 12 emulator |
| `report.json` | measured values of every new clip |

## New moves
Phones_On, Music_Groove, Music_Step, Music_Arms, Music_Disco, Music_Hop, Music_Twist, Music_Spin, Music_End,
Music_Wait (loop), Chill_Down, Chill (loop), Chill_Peek, Chill_Wait (loop), Chill_Off, Chill_Up, Phones_Off.
The eight dance pieces last four seconds each and begin and end in the same groove, so they fit together in any order.

## How it behaves
- Music counts after 1.5 seconds, so a short sound starts nothing. Then the headphones come on.
- One dance lasts 48 or 52 seconds, in a new order each time, and ends with a pose.
- Then it lies on its back for 90 to 120 seconds; when tired or at night 40 seconds longer. Then it dances again.
- The user comes back (unlock, home screen) while music plays: the dance starts from the beginning at that moment.
- Music pauses: it stops and waits. Goes on within 3 seconds: so does the dance. After 3 seconds the headphones turn into
  stars. If it is lying down, the headphones go first and then it gets up.
- Tap, food, drag, sleep and menu work as always. Asked to sleep, it takes the headphones off first. Music does not wake it
  from a sleep the user asked for, but it ends a nap.
- New switch "Dance to music" on the settings page.

## What the proposed code does
| File | Change |
|---|---|
| `MonkeyMusic.kt` (new) | `MusicEar`: begun, paused, over; `MonkeyDance`: puts the pieces together; no Android code, so both can be tested |
| `MusicWatcher.kt` (new) | asks Android whether media is playing; no permission, no microphone; stops while the monkey is hidden |
| `MonkeyMovementController.kt` | the new moves and the turns of dance and rest |
| `MonkeyCompanion.kt` | shows and hides the headphones; bubble at the right height while it lies |
| `MonkeyCharacter.kt`, `MonkeyBrain.kt` | connect the watcher; dancing makes a little happy and a little tired |
| `CompanionSettings.kt`, `MainActivity.kt`, `SettingsScreen.kt`, `strings.xml` | the switch |
| tests | `MonkeyMusicTest` (14, new); music added to the simulated hour in `MonkeyMovementControllerTest` |

Android tells what kind of sound plays only if the playing app says so. Films and speech are left out where it does; a video
in an app that does not say so counts as music. The switch is there for that.
The dance has its own steady beat (120 a minute); it does not follow the beat of the song.

## Tested
- 56 unit tests, 14 of them new: short sounds, length of dance and rest, short and long pauses, coming back, sleep, food,
  "Stay here", bubble, dragging, and an hour of random wishes with music at four picture rates.
- All new clips stay inside the window and are never frozen; the dance pieces join without a gap.
- In the app on an Android 12 emulator with a test tone: headphones on, a whole dance, rest, music ends while it lies and
  while it dances, screen off and on (from the wall straight into the dance), menu, food, sleep, a film sound (no dance),
  the switch off (no dance) and on again. The app did not crash.

## Not tested
- A real phone and real music apps. The emulator is many times slower than the clips, so smoothness and battery use have to
  be judged on a phone, and also which video apps say that they play a film.
- In the emulator: coming back to the home screen from another app while music plays (same code as screen off and on),
  dragging while it dances, the double tap. The short pause under three seconds is covered by unit tests only.
- The moment when the headphones turn into stars was seen in the film; in the emulator only its log entry was.

## Apply
From the repository root: `git apply glb-workspace/milestones/B5_music_v1/PROPOSED_KOTLIN_CHANGE.patch`,
then copy `blue-monkey.glb` to `app/src/main/assets/`.

## Rebuild
From `glb-workspace/scripts`: `b5_glb.py OUT.glb b2_colours.json`, `b5_check.py OUT.json`.
