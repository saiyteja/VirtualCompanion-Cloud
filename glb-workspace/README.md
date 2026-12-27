# GLB workspace

Isolated character work. Nothing here is read by the Android build, and nothing here writes to `app/`.

| Path | Purpose | In git |
|---|---|---|
| `source/` | Read-only copies of the app GLBs + `SHA256SUMS` | checksums only |
| `scripts/` | Inspection and Blender scripts | yes |
| `blend/` | Working `.blend` files | yes |
| `exports/` | Candidate GLBs, always a new version name | yes (decide per file: ~50 MB each) |
| `previews/` | Stills and MP4s | no |
| `.venv/` | Python 3.13 + Blender 5.2.6 (`bpy`) | no |

## Setup (new container, from this folder)

    mkdir -p source blend exports previews
    uv venv --python 3.13 .venv
    uv pip install --python .venv/bin/python bpy==5.2.6 pygltflib trimesh pillow scikit-image scipy
    cp ../app/src/main/assets/*.glb source/ && (cd source && sha256sum -c SHA256SUMS)

## Scripts

    .venv/bin/python -I scripts/inspect_glb.py source/*.glb
    .venv/bin/python scripts/blender_probe.py source/X.glb exports/OUT.glb previews/PREFIX CYCLES
    xvfb-run -a .venv/bin/python scripts/deform_probe.py source/X.glb previews/deform

## Rules for new clips

- Set the scene to 30 fps *before* importing; Blender otherwise resamples the clips at 24 fps.
- Do not ship a plain Blender re-export of v12: it expands the mouth clips from 6 to 76 channels, so
  playing a viseme would reset the body, and it moves the mesh from node `Character` to `Mesh_0`.
  Export from Blender, then append only the new animations to an untouched copy of v12.
- Key all 20 body bones (the set `Gentle_Idle` uses), never the 5 `Mouth_*` bones.
- Animate in place. The app moves the overlay window.
- Keep the 25 bone names, rest pose, morph order and existing clip names unchanged.

## Rig suitability test

    xvfb-run -a .venv/bin/python scripts/rig_suitability.py source/X.glb previews/X

Runs 14 poses in memory (never writes a GLB), renders front / three-quarter / side sheets and writes
`report.json`. The v12 result to compare against is in `reports/v12-baseline/`. "In head/torso %" is an
approximate nearest-surface test: use it to compare models, and confirm with the renders.

## Milestone 1 designs

`designs/<variation>/` holds six renders and `parameters.json`; `designs/compare_*.jpg` are the side-by-side sheets.
Shapes and colours are set in `scripts/creature_variants.py`. The dense concept `.blend` files (~30 MB each) are not
in git; this rebuilds one with its renders (add `--draft` for a quick look):

    .venv/bin/python scripts/creature_design.py A designs/A_cute_athletic
