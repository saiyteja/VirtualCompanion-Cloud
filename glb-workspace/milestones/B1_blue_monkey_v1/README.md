# B1: blue monkey, first look and movement preview

A new, original character in the style of the reference video the user supplied. The orange creature and all older characters are untouched.
**Not in the app yet:** this step holds a preview film, a design sheet and the scripts. No GLB and no Kotlin change.

| Moment in the film | Seconds | What happens |
|---|---|---|
| Walk | 0 to 4.8 | a foot lands every 0.4 s; body drops and squashes at each step, the head nods a moment later, arms swing, tail follows |
| Look up, crouch, jump | 4.8 to 6.85 | looks up the edge, winds up, springs |
| Climb | 6.85 to 14.85 | one pull every 0.3 s, opposite hand and foot together, head looks to the reaching hand, tail trails behind |
| Rest | 11.1 to 12.25 | hangs on one arm, giggles and waves |
| Bonk and slip | 14.85 to 15.75 | head hits the top edge, eyes squeeze, loses its grip, arms wind |
| Fall | 15.75 to 16.75 | one full turn backwards, speeding up like a real fall |
| Thud | 16.75 to 18.65 | deep squash, small bounce, dust, spinning eyes, stars |
| Shake off, stand, wave | 18.65 to 22 | shakes its head, pushes up, waves |

Tail, hair and ears are not hand-animated: they are springs that lag behind the body.
Hands and feet are solved onto fixed spots. Measured values are in `report.json`.

## Limits
- The film is drawn by Blender. Light and soft shadows in the app (Filament) will look simpler.
- Dust, stars, speed lines and sounds are added to the film. In the app each needs its own small piece of code.
- The film is one fixed performance. The app needs it cut into separate clips, because the user can touch and move the character at any time.

## Rebuild
From `glb-workspace`: `b1_moves.py` prints the reach, `b1_check.py OUT.json` the checks, `b1_film.py OUT_DIR 30 180 8 PART 4` (PART 0 to 3) the pictures, `b1_sound.py OUT.wav` the sound.
