# Multiblock engine model source

`engines-multiblock.mjs` is the geometry source for the five formed multiblock engines. A slicer cuts each engine into one block model per cell, plus the shape map, the moving and glowing piece models and the emitter list the game reads. Nothing in this file is loaded at runtime.

## Running the slicer

From the repository root:

```text
node tools/model-assets/slice-engines.mjs
```

It reads `assets-source/blockbench/engines-multiblock.mjs` and writes the generated files under `common/src/main/resources`: the shape maps in `skydock/engines/`, the body blockstates, the cell models in `assets/skydock/models/block/<engine id>/`, the piece models and the emitter files in `assets/skydock/skydock_emitters/`. It deletes stale cell models first. For each engine it prints the cube, cell, element and piece counts, the role counts and any dropped pieces. It exits non-zero if a piece was dropped, so fix the geometry and run it again rather than committing a partial set.

Run it after every change to the source, and commit the source together with the files it writes.

## What the file exports

| Export | Contents |
| --- | --- |
| `models` | Engine id to its cube list. Each cube has `name`, `material`, `from` and `to`, and optionally `rotation` with `origin`, `group` (the moving piece it belongs to), `role`, `faces` (per-face tile overrides) and `thinOk`. |
| `rigs` | Engine id to its moving pieces: `{kind, axis, pivot, speed?, distance?, cycles?}`. The steam pistons, connecting rods and valve rods also carry `crank`, `phase`, `throw` and `rod`, which drive them from the crankshaft. |
| `emitters` | Engine id to its particle points: `{name, kind, at, dir, rate}`. `kind` is `smoke`, `steam`, `spark`, `drip`, `mote` or `draw`; `rate` is the chance per tick at full output. |
| `ids` | Engine id to the body block it forms into, for example `engine_steam_small` to `steam_engine_small`. |

Units are model pixels, 16 to a block, in the engine frame: x runs along the engine, y up, z across it, and south (+z) is the working face. Outlets sit on the north face (z 0); the controller is the cell at the centre of the south face, bottom row.

## Roles

Cubes drawn inside `role('working', ...)` or `role('outlet', ...)` carry that role. The slicer uses them to choose each cell's part:

- **Working:** a cell is a working part when at least 40% of its element volume is working cubes. The working cubes are the steam cylinders with their valve chests and crossheads, the turbine casings with their inspection windows, and the aether drive's resonator rings and cooling fins.
- **Outlet:** a cell in the north layer that holds any outlet cube. The outlet cubes are the flanges and bores where ducts connect.
- **Controller:** fixed by position, not by role.
- Every other formed cell is casing.

## Rules for editing the geometry

- Unrotated cubes sit on the 0.5 px grid and are at least 1 px thick. A recessed face (a bore or a window) may be thinner when it is marked with `inset()`, because only its front shows.
- A rotated cube turns about one axis only, by at most 45 degrees in 22.5 degree steps.
- Every cube stays inside the engine's footprint. A cube that pokes into a neighbouring block adds a cell to the engine.
- Fine detail such as rivets, seams, tread and dial faces belongs in the 16×16 textures, not in the geometry.
- Materials map to the engine tiles; `skin()` overrides the tile on single faces.
