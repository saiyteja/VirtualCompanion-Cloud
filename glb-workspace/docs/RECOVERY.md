# Recovering the character sources

Everything needed is in Git under `glb-workspace/`. Nothing depends on the cloud session.

| What | Where |
|---|---|
| Original designs A, B, C: Blender projects, renders, settings | `designs/A_*`, `designs/B_*`, `designs/C_*` |
| Selected A+B design | `designs/AB_selected/` |
| Exact scripts used for the selected design | `designs/AB_selected/source/` |
| Working scripts | `scripts/` |
| Exact library versions | `requirements.txt` (Python 3.13) |
| Checksums of every design file | `designs/SHA256SUMS` |

Open a `.blend` directly in Blender 5.2 or newer. Each holds the character plus hidden reach-pose collections.
They are dense concept shapes: no skeleton, animation or production mesh.

## Check the files are intact (Git Bash, macOS or Linux)

    cd glb-workspace/designs && sha256sum -c SHA256SUMS

## Rebuild from the scripts

    cd glb-workspace
    uv venv --python 3.13 .venv
    uv pip install --python .venv -r requirements.txt
    .venv/bin/python scripts/creature_design.py AB rebuilt/AB        # Windows: .venv\Scripts\python

Keys are `A`, `B`, `C` and `AB`. Add `--draft` for a quick preview (a draft does not save a `.blend`).

## Rules
Do not overwrite `A_*`, `B_*`, `C_*` or `AB_selected`. New work goes in a new folder.
