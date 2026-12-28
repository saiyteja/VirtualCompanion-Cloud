# Milestone 5, version 1: fur, colour and textures

The approved rig (`M4_rig_v1`) with a fur coat. Every stored position, slider, weight and bone is identical to Milestone 4 (difference 0).
No Android file was changed. Milestones 6 and 7 have not been started.

## Files
- `M5_fur_v1.blend`: the model with fur (2K textures packed inside)
- `sheet_1` ... `sheet_7`: review sheets; the single pictures are in the folders
- `textures/`: 2K source textures and the 1K set for the phone
- `report.json`: all measurements. `OPEN_ISSUES.md`: what is carried forward
- `source/`: the scripts, the UV layout and the region names

## How the fur is made
1. **Coat, in the textures.** 17,000 small tapered locks lie on the skin along a hair direction, each tip on the next roots. They are calculated in 3D and baked into
   a colour, a relief (normal map) and a shadow/roughness texture. A lock takes its colour at its root, which gives the pointed edges between orange and cream.
   Fur is shorter on the face and muzzle, and longer on the tail. Eyelids, lash lines, lips and inner ears stay calm, so blinking and speech do not stretch any fur.
2. **Outline, 236 small solid tufts** (4,720 triangles) on cheeks, ears, nape, chest, elbows, hips, legs and tail. They are a separate object, `Fur_Tufts`. Each tuft uses the skin weights
   and the texture of the spot where it grows, so it moves and looks like the skin there. The ear tufts follow the ear sliders.

Not used, on purpose: transparent hair cards and fur shells. They draw the same screen pixels several times, which is slow on phones, and transparent layers sort badly in the app's see-through window.

## Geometry
| | Milestone 4 | Milestone 5 |
|---|---|---|
| Approved parts | 29,588 triangles | 29,588, unchanged |
| Fur tufts | - | 4,720 |
| Total | 29,588 | 34,308 (budget 25,000 to 35,000) |
| Points in the exported file | 14,916 | 19,440 |
| Width, depth, height | 0.851 / 0.704 / 1.019 | the same |

## Textures and file size
| | App today (v12) | M5, 1K for the phone | M5, 2K source |
|---|---|---|---|
| Colour | 4096 | 1024 | 2048 |
| Relief | 4096 | 1024 | 2048 |
| Shadow and roughness | 2048 | 512 | 1024 |
| GLB size | 51.3 MB, with 8 clips | 4.0 MB, no clips yet | 7.2 MB, no clips yet |
| Texture memory on the phone | 201 MB | 13 MB | 50 MB |
| Geometry memory (estimate) | 6 MB | 13 MB | 13 MB |
| Draw calls | 1 | 5 | 5 |
| Triangles | 20,896 | 34,308 | 34,308 |

Recommendation: the 1K set. At the largest size the app allows (about 1080 pixels) it can hardly be told apart from 2K; see `sheet_6`.
Clips will add to the GLB size in Milestone 7. Draw calls went from 10 in Milestone 4 to 5, because all fur parts, nose, teeth and tongue now share one material.

## Checks
- **Fur against the body:** no tuft cuts into the skin in the 55 test poses (walking, climbing, sitting, curling and others), with the ear sliders, or in 48 small steps of the app's own walk and climb.
  The tufts were tuned on these poses and on in-between positions. In 192 other positions that were not used for tuning, 1 shows contact (2 tufts, end of curling up).
  "Cut" means the free two thirds of a tuft; the root sits in the skin on purpose. Tufts that failed were shortened or removed.
- **Face:** 41 face shapes in 55 poses, 2,255 combinations: the face stays solid, as in Milestone 4.
- **Export:** the test GLB was driven with a copy of the app's walk and climb code and 12 face shapes; largest error 0.00075 % of the height. All v12 bone names found, 26 sliders in order, at most 4 bones per point.
  The official glTF checker reports 0 errors and 6 notes: 5 about the node layout (v12 has the same) and 1 saying that the app calculates the relief directions itself, which its Filament version does.
- **Texture layout:** no overlaps, no flipped faces.

## Not verified
Nothing was tested on a phone or in Filament. Frame rate, and the look under the app's own lights, need the Milestone 6 test.

## Rebuild
From `glb-workspace`: `python scripts/m5_make.py milestones/M5_fur_v1`, then `scripts/m5_check.py milestones/M5_fur_v1 PART` for `baseline`, `fur`, `folds`,
`scripts/m5_glb_test.py milestones/M5_fur_v1 1024` and `2048`, `scripts/m5_check.py milestones/M5_fur_v1 merge`,
`scripts/m5_render.py milestones/M5_fur_v1 before,after,poses,faces,details,phone`, `scripts/m5_sheets.py milestones/M5_fur_v1`.
