# Milestone 6: model fixes for the app

Same character as M5_fur_v1: same shape, 54 bones, 26 sliders and fur. Only the exported GLB changed. No Blender file was changed.

| | M5 in the app | M6 |
|---|---|---|
| Ear tips and hands in the window | cut off (up to 50 px outside) | always inside, at least 17 px free |
| Turning point | 0.31 behind the body, because of the tail | on the body axis |
| Orange under the app's lights (approved picture 214/117/27) | 222/137/42 | 216/117/29 |
| GLB | 15.6 MB | 4.8 MB |
| Load time, same slow emulator | 8.8 s | 6.0 s |

The character looks about 15% smaller than M5 at the same window size. The app's size setting makes up for that.

## How
- **Framing:** the app aims at the middle of the model's bounding box. An invisible mesh ("Framing", no visible area) now sets that box. No Kotlin change.
- **Size:** only the 5,405 triangles of the face carry slider tables; the rest is a second mesh ("Body"). No visible seam.
- **Colour:** orange, cream and pink were corrected in the texture. Brows, nose, mouth and eyes keep their colour.

## Checks
- Shape against the plain M5 export, all 26 sliders and 16 walk and climb poses: largest difference 0.0005% of the body height (`report.json`).
- glTF validator: 0 errors, 6 harmless warnings.
- Android 12 emulator with the app's own code: 54 of 54 bones, 24 of 26 sliders visible (2 do nothing on purpose), transparent background, walking, climbing code, drag, menu, Idle, Surprised, Sleep; no crash.
- **Not tested on a real phone.**

## Rebuild
`m6_export.py PLAIN.glb`, then `m6_glb.py PLAIN.glb OUT.glb source/colours.json`, then `m6_check.py`. The result is identical byte for byte.

## Left for M7
Real idle with relaxed arms, climbing for this body, the 673 folded faces in the new clips. The clips in this GLB stand still.
