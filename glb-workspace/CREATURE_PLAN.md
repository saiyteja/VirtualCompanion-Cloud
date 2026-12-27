# New creature: modelling plan

Status: proposal. `scripts/spike_sdf_pipeline.py` is a throwaway experiment, not the character.

## Approach
Shape formulas (signed distance fields, SDF) -> clean quad mesh -> automatic weights -> baked textures -> GLB.
One parameter file holds every proportion, so any change rebuilds the whole character.

## Pipeline
1. SDF: rounded capsules/ellipsoids blended smoothly, each tagged with its bone.
2. Marching cubes, scaled x100, one voxel remesh, then symmetric Quadriflow. Both extra steps are
   required: without them Quadriflow cancels because of very short edges.
3. Project vertices back to the exact SDF surface.
4. Weights from distance to each bone's own shapes, smoothed, max 4 per vertex.
5. High-detail SDF version (muscle, fur clumps, creases) baked to normal, AO and colour maps.
6. Eyes, lids, teeth, tongue, claws and fur tufts built as separate parametric parts.
7. Rig, face morphs, export, automated checks.

## Target proportions (H = height including ears)
| | v12 | Spike | Target |
|---|---|---|---|
| Arm incl. hand | 0.31 | 0.45 | 0.46-0.48 |
| Shoulder to top | 0.59 | 0.43 | 0.42 or less |
| Leg | 0.17 | 0.31 | 0.29-0.31 |
| Head width | 0.65 | 0.38 | 0.38-0.42 |

## Skeleton (v12 names kept where they exist)
root, hips, spine, chest*, neck, head; shoulder*, upper_arm, forearm, paw_hand (.L/.R); fingers* (2 per digit);
thigh, shin, paw_foot, toe* (.L/.R); tail_01..03, tail_04..05*; Mouth_Jaw, Mouth_LowerLip, Mouth_UpperLip,
Mouth_Corner_L/R; eye* (.L/.R); ear* (.L/.R).   * = new

## Filament / app contract
- Morphing mesh node is named `Character`; all morphing parts are in that one mesh.
- Morphs 0-12 keep v12's order and names; new ones are appended.
- Max 4 weights per vertex, triangles, tangents exported, +Y up, facing +Z, no Draco.
- Metallic-roughness materials; sheen only if a device test shows a benefit.
- Budget: 25-35k triangles, 2048 px textures (1024 for ORM), under 10 MB.
- 30 fps in-place clips; body clips never key mouth bones, mouth clips never key body bones.

## Known problems to solve
- Uniform mesh density leaves fingers and ear tips too coarse: enlarge those regions before remeshing,
  shrink them back after; fall back to separately built hands joined at the wrist.
- Small pinches at the top of the shoulders and one stray mesh island in the spike.
- Forearms overlap the sides of the head when reaching straight up.
- v12-style procedural walk/climb code assumes v12 bone axes; baked clips need it switched off later.
