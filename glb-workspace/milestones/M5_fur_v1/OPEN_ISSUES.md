# Open issues carried forward

| # | Issue | Planned for | State after Milestone 5 |
|---|---|---|---|
| 1 | 673 folded skin faces in the 39 test poses (inside of knees, hips, elbows). List per pose: `report.json`, `body_deformation_tracked` | Animation validation in M7: measure again on every clip | Unchanged: 673, same count in every pose as Milestone 4 |
| 2 | The app's own climb formulas look weak on long limbs. Proper climb clips are needed, and the app must stop overwriting those bones (small Kotlin change, your decision) | M7 | Not started, as agreed |
| 3 | The app turns the character around the middle of its box; the long tail moves that point behind the body, so it would swing sideways | M6 | Unchanged. The fur does not make it worse: width, depth and height are the same with and without tufts |
| 4 | When the app shows a brow expression by slider, it sets all other sliders to 0. The mouth bones are the fallback | M6 / integration | Unchanged |
| 5 | In the last part of curling up from a sitting position, 2 of 236 fur tufts touch the skin | M7: check on the real clip | New, hidden in the crease |
| 6 | Fur relief strength, colour and brightness under the app's own lights are not tested on a phone. The app has no reflections and very strong lights, so the orange may look lighter and flatter there | M6, first phone test | New |
| 7 | Seen exactly from the side, the tufts inside the ear show thin dark shadows underneath | Judge on the phone in M6; can be thinned out if it bothers | New, cosmetic |
