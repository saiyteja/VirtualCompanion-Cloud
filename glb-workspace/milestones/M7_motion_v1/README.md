# Milestone 7: movements

Same character as Milestone 6 (mesh, sliders, bones and textures are identical). New are the movements inside `orange-creature-m7.glb` (5.1 MB).
See `movement_preview.gif`.

| Clip | Length | What it does | Used by the app today |
|---|---|---|---|
| `Gentle_Idle` | 8 s | arms down, breathing, weight shift, looking around, ear flicks, tail | yes, except the blinking |
| `Walk` | 0.96 s | steps that match the app's speed | no, needs the Kotlin change |
| `Climb_Up`, `Climb_Down` | 0.8 s | hands and feet hold the screen edge | no, needs the Kotlin change |
| `Mouth_Smile`, `Mouth_CornersDown` | still | now made with the mouth bones, so the app no longer wipes them | yes |
| `Viseme_A` to `Viseme_U` | still | as before | yes |

The bones also rest in a relaxed stance now. The app's own walk starts from it, so the arms swing beside the body without a code change.

## Checks
| | Idle | Walk | Climb |
|---|---|---|---|
| Folded skin faces, worst moment | 0 | 0 | 77 (53 on average), inside the hip and knee creases |
| Head, cheek or arm through the body | 0 | 0 | 0 |
| Fur tufts touching skin, of 236 | 0 | 9 (0.14% of height) | 16 (0.34%) |
| Slipping of standing feet or holding hands | 0% | 6.7% of the way, while the foot rolls | 0.4% |

- Whole character inside its window in all clips, at least 22 px free (660 x 607 window).
- glTF validator: 0 errors. Rebuild identical byte for byte.
- Android 12 emulator: loads, 54 of 54 bones, no crash. **Not tested on a real phone.**

## Proposed Kotlin change (NOT applied)
`PROPOSED_KOTLIN_CHANGE.patch`, 2 files. It was tried in a separate copy: builds, unit tests pass, seen working on the emulator (`sheet_2_trial_with_kotlin_change.jpg`).
Everything is switched on for the M7 character only; v12, M5, M6 and the dog keep their present behaviour.

1. `CompanionService.syncAnimationWithMovementState()`: play `Walk`, `Climb_Up`, `Climb_Down` instead of the calculated walk and climb.
2. `FilamentRenderer`: fade between two clips in 0.25 s (`applyCrossFade`), so changes do not jump.
3. Climbing: turn 80 degrees toward the wall and no tilt, also after a touch during the climb.
4. Happy, Sad and Angry: move eyelids and mouth together with the brows.
5. Stop forcing the mouth sliders every frame. This lets the blinking in the idle clip show. (Blinking was seen in the web preview, not yet photographed on Android.)

## Limits
- Steps match the app's speed at the normal size (220 dp). At other sizes the feet slip a little, because the app moves at the same speed at every size.
- While asleep the character stands with open eyes. An attack clip does not exist.

## Rebuild
`m7_glb.py M6.glb OUT.glb` (movements in `m7_motion.py`), then `m7_check.py CLIP OUT.json` for each clip.
