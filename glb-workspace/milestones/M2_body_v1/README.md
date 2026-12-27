# Milestone 2: production body, version 1

Status: waiting for review. Based on the approved `designs/AB_selected/`, which is not modified.

- `M2_body_v1.blend`: collection `M2_Body` holds the model (object `Character`, neutral pose, no skeleton).
  `Standins_NOT_FINAL` holds eyes, nose, brows and tufts copied from the concept. `Pose_tests` holds hidden, frozen test poses.
- `sheet_1` to `sheet_4`: model views, comparison with the concept, pose tests, topology. Full-size images are in the folders.
- `report.json`: mesh checks and pose measurements. `source/`: exact copies of the scripts used.

Rebuild from `glb-workspace/` (setup in `docs/RECOVERY.md`), into a new folder:

    .venv/bin/python scripts/m2_make.py milestones/NEW_FOLDER
    .venv/bin/python scripts/m2_sheets.py milestones/NEW_FOLDER

Not final: head and face are a blocked-in shape (Milestone 3), the test rig and weights are temporary (Milestone 4),
colours are flat preview colours without fur (Milestone 5).
