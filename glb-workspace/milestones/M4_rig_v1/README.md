# Milestone 4, version 1: skeleton and skin weights

The approved face and body (`M3_face_v2`) with a skeleton. The model itself is unchanged: every stored position of every
part and slider is identical to `M3_face_v2` (difference 0). No Android file was changed.

Not included, by design: fur and textures (M5), a GLB for the app (M6), animation clips (M7), Android work.

## Files
- `M4_rig_v1.blend`: the rigged model. Select `CreatureRig`, switch to Pose Mode and turn bones. Face sliders are on `Character` as before.
- `sheet_1_skeleton.jpg` ... `sheet_7_mouth_bones.jpg`: review sheets. Single pictures are in the folders next to them.
- `report.json`: all measurements. "before" is the temporary Milestone 2 test rig in the same poses.
- `source/`: the scripts that made this, and `skin_weights.npz` (the solved weights).

## Skeleton: 54 bones
- Body: `root > hips > spine > chest > neck > head`, and `tail_01` to `tail_05`
- Arm: `shoulder > upper_arm > forearm > paw_hand`, plus `forearm_twist`; index, middle, little finger and thumb with 2 bones each
- Leg: `thigh > shin > paw_foot > toe`
- Head: `eye.L/R`, `ear.L/R`, `Mouth_Jaw > Mouth_LowerLip`, `Mouth_UpperLip`, `Mouth_Corner_L/R`

All 25 bones of the app's present character (v12) are there, with the same names and the same order from root to tip.
`forearm_twist` turns by itself with half of the hand's roll. In exported clips it must be baked.

## Decisions that matter for the app
1. **Names.** The app finds bones by name, so v12's names are kept and new bones only sit between or beside them.
2. **Directions.** The app turns bones around their own axes. Hips, spine, thighs, feet and upper arms turn the same way as on v12.
   Knees and elbows are turned around on purpose: with the app's angles, v12 bends them backwards (hidden by its very short legs);
   here the same angles bend them the natural way.
3. **Mouth bones.** When the app shows an expression by sliders, it sets all other sliders to 0 (`applyMorphWeights` in
   `filamentRenderer.kt`). "Happy" (brow slider plus smile clip) would then lose the smile if the smile were a slider.
   The five v12 mouth bones are therefore kept with their own weights, so mouth clips can work without a Kotlin change.
   When these bones are not moved, they have no effect on the approved face.
4. **Size.** The app moves the hips by fixed distances in v12 units. Exports must be scaled to v12's height (x 1.871). The .blend keeps height 1.02.

## How the weights were made
They start from the Milestone 2 weights. A solver then looked for the weights that stretch, squash and bend the skin least over
27 poses at once. Fixed rules: everything a face slider moves is solid with the head, left mirrors right, at most 4 bones per point.

## Results
| | Temporary rig (before) | Milestone 4 |
|---|---|---|
| Worst skin stretch, 39 poses | 3.34 x | 2.23 x |
| Skin edges stretched more than 1.8 x | 2387 | 267 |
| Folded faces, all 39 poses together | 918 | 673 |
| Head or cheek touching arm, neck or chest | 100 faces | 0 |
| Climbing: cheek on raised arm (M3 issue) | 4 faces | 0, gap 1.2 % of height |
| Landing: skull on neck (M3 issue) | 6 faces | 0 |

- Face on the moving body: 41 face shapes x 55 poses = 2255 combinations. The face moves as one solid piece in all of them. No open mouth reaches the chest.
- Export test: a throw-away GLB was read back and driven with the app's own walk and climb formulas. It matches Blender within 0.0000004
  of the height. 26 sliders in the same order, 29,588 triangles, 10 draw calls. The official glTF checker reports 0 errors and 5 notes about skinned
  meshes under the rig node.

## Limits for the animation clips (Milestone 7)
- Upper arm: at most 30 degrees above horizontal, not in front of the cheek, with the shoulder bone raised as well (about 1 degree per degree, up to 34).
- Head tilt: at most 5 degrees toward a raised arm. At 10 degrees, cheek and arm touch.
- Head and neck: turn 60, forward 34, back 36. Fingers 72 per joint. Eyes 12. Ears 15.
- From Milestone 3: fade a mood's `Lid_*` slider out while blinking.

## Known limits and open points
1. Very deep bends (crouch, landing, curling up, closed elbows) still fold skin on the inside of the crease, where thigh meets belly or calf.
   It is hidden inside the crease and hardly less than before. This is normal for the simple skinning the app uses.
   Sitting has more hidden folds than before (24 instead of 4), a bent knee slightly more (27 instead of 22).
2. In a full fist the thumb and index finger press into each other, and 22 small folds remain inside the fist (74 before).
3. The gap between cheek and arm is small in one pose: hanging by one arm, 0.26 % of height.
4. The app's own climb formulas work, but look weak on long limbs: the arms only reach forward to shoulder height and the legs kick back
   instead of stepping up. The walk looks right. Proper climb clips are planned for Milestone 7; the app must then switch its own formulas off,
   because they overwrite the clip's bones. That is a small Kotlin change for you to decide on.
5. The app turns the character around the middle of its bounding box. The long tail moves that point about 15 % of the height behind the body, so the character would
   swing sideways when it turns. To be solved in Milestone 6 or with a small Kotlin change.
6. Not tested on a phone or in Filament yet.

## Rebuild
From `glb-workspace` (needs the packages in `requirements.txt`):
`python scripts/m4_make.py milestones/M4_rig_v1`, then `scripts/m4_glb_test.py milestones/M4_rig_v1`,
then `scripts/m4_make.py milestones/M4_rig_v1 --render before,after,poses,app,face,mouth,rig`, then `scripts/m4_sheets.py milestones/M4_rig_v1`.
Add `--weights` to the first command to reuse the saved weights.
