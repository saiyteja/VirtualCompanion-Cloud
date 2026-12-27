# Milestone 2 plan: body, hands, feet and tail

Status: waiting for approval. Production modelling has not started.
Input: `designs/AB_selected/` (settings key `AB`). Output: unrigged production body mesh, for review.

## Fixed measurements (share of total height, ears included)
Arm with hand 47% (+/-1), leg 38% (+/-1), raised fingertip at least 8% above the skull with at least 3% gap to
skull and ears. `scripts/reach_check.py` must pass after every shape change.

## Steps
| Step | Work | Pass check |
|---|---|---|
| 2.1 Neutral pose | Arms 45 degrees down, elbows and knees slightly bent, tail straight back, mouth closed, left/right symmetric | Measurements above unchanged |
| 2.2 Body forms | Chest, waist, pelvis, shoulder blades and shoulder caps; S-curved spine; clear knees, calves, heels, elbows | Silhouette matches the approved renders |
| 2.3 Hands | Palm, three fingers and thumb, two joints per digit, paw pads | No fused fingers; at least 8 faces around each finger |
| 2.4 Feet | Heel, arch, ball, three toes, pads; flat sole | Both soles on the ground plane |
| 2.5 Tail | Five even segments, narrow base, fuller cream tip | At least 4 edge rings per segment |
| 2.6 Clean mesh | Scale x100, voxel remesh, symmetric Quadriflow; hands and ears enlarged during remeshing, restored after | One closed piece, 100% quads, at least 90% regular vertices, symmetric within 0.05% |
| 2.7 Joint loops | At least 3 edge rings across shoulder, elbow, wrist, hip, knee, ankle; more at the shoulder | Temporary bend test, no pinching |
| 2.8 Review | Turnaround, mesh view, hand/foot close-ups, overhead and climbing pose | Your approval |

Triangle budget: body and head about 20-24k, leaving room for eyes, mouth and tufts (total 25-35k).

## Not in Milestone 2
Finished face and mouth (M3), final skeleton and weights (M4), fur and textures (M5), any GLB for the app (M6).
The head is only blocked in at the right size, so the neck joins correctly.

## Known risks
- Fingers and ear tips were too coarse in the first test: step 2.6 enlarges them; fallback is separately built hands.
- Shoulder tops pinched in the first test: step 2.7 adds rings there.
- Upper arm passes close to the cheek fur when raised: needs shoulder-bone lift of about 3.6% of height in Milestone 4.
