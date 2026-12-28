# Milestone 3 - face, eyes and mouth (v1)

Built on the approved `M2_body_v1`. Milestone 2 is not modified: this folder is a separate version.
Not included yet, by design: skeleton and skin weights, fur, textures, animation clips, Android work.

## Files
- `M3_face_v1.blend` - the model. All expressions are sliders (shape keys) on the mesh `Character`; teeth, tongue and eyebrows follow those sliders automatically.
- `sheet_1` ... `sheet_7` - review sheets. `views/`, `expressions/`, `poses/`, `topology/` - the single renders behind them.
- `report.json` - every measured number. `SHA256SUMS` - checksums. `source/` - copies of the scripts that made this version.

## Parts
| Part | Object |
|---|---|
| Head and body skin, eyelids, lips, mouth cavity | `Character` (one mesh) |
| Eyeballs with iris and pupil | `Eye_L`, `Eye_R` |
| Eye highlights | `Eye_Highlight_L`, `Eye_Highlight_R` |
| Mouth | `Teeth_Upper`, `Teeth_Lower`, `Tongue` |
| Other | `Nose`, `Brows`, `Cheek_Tufts`, `Hair_Tuft` |

## Face sliders, in order
The first 13 have the same names and order as the sliders of the v12 character the app uses now.

`Eye_Wide, Brow_Happy, Brow_Sad, Brow_Angry, Ear_Twitch_L, Ear_Twitch_R, Blink_Left_Mid, Blink_Right_Mid, Blink_Left_Full, Blink_Right_Full, Mouth_Close, Mouth_Seal_Corrective, Mouth_Open_Original,`
`Lid_Happy, Lid_Sad, Lid_Angry, Mouth_Smile, Mouth_Happy, Mouth_Sad, Mouth_Angry, Mouth_Surprised, Viseme_A, Viseme_E, Viseme_I, Viseme_O, Viseme_U`

- Blink: raise `Mid` to 1 at the halfway point and back to 0 while `Full` goes to 1. The lid then slides around the eyeball.
- `Mouth_Close` and `Mouth_Seal_Corrective` do nothing here, because this mouth already rests closed. They only keep the order the app expects.
- The recipe of each full expression is `FULL` in `source/m3_face.py`.

## Rebuild
From `glb-workspace`:

    .venv/bin/python scripts/m3_make.py OUTPUT_FOLDER
    .venv/bin/python scripts/m3_glb_probe.py OUTPUT_FOLDER
    .venv/bin/python scripts/m3_sheets.py OUTPUT_FOLDER

## Measured
- Milestone 2 preserved: 0 of 9,591 body vertices below the head moved. On the head, 440 ear vertices (finer tips, smoother inside) and 350 face vertices changed, and 125 made way for the eye and mouth openings.
- Head width 32.0 % of height (Milestone 2: 32.1 %, approved concept: 32.4 %).
- 29,588 triangles in total. Skin is 100 % four-sided faces and exactly symmetric.
- All 15 expressions and speech shapes, and all 26 single sliders: no folded faces, no teeth or tongue through the lips, no eyeball through the lids.
- Blink: the lid stays clear of the eyeball at all 11 measured steps; closed eyes show none of the eyeball.
- Arms overhead: cheek tufts clear the arms by 3.7 % of body height. The concept's tufts collided there in 80 places.
- Head turned 45 degrees each way, nodding 24 degrees each way and tilted 18 degrees: no contact.

## Remaining issues
1. In the climbing test pose the cheek skin touches the raised upper arm (4 faces), and in the landing test pose the back of the skull touches the neck (6 faces). Both are already in Milestone 2 and come from the temporary test skeleton. To be solved with real joint weights and joint limits in Milestone 4.
2. The falling pose has the smallest tuft gap, 1.3 % of body height. Fur in Milestone 5 must stay short there.
3. The app's "Sleepy" look uses `Blink_*_Full` at 65 % without `Blink_*_Mid`. The eyeball then touches the lid surface (0.02 % of body height). Adding a little `Mid` avoids it; decide during Android integration.
4. The app's v12 clips move the mouth with bones. This model uses sliders, so mouth clips are made anew in Milestone 7.
5. For the app, teeth, tongue, brows, nose and tufts must be joined into `Character`. The dry run did this successfully; it needs 10 material slots, to be reduced in Milestone 5.
6. Geometry and face sliders alone take 5.2 MB as a GLB with sparse storage (9.3 MB without), out of the 10 MB budget. Textures and clips must fit in the rest.
7. Eye sockets are open at the back, hidden behind the eyeballs.
8. Colours are flat previews. Not yet tested on a phone or in Filament.
