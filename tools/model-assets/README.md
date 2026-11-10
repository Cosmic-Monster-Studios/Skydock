# Blockbench export importer

`import-blockbench-exports.mjs` imports Java Block/Item JSON exported from Blockbench. It does not generate or modify any element geometry.

Place each exported `<id>.json` and `<id>.bbmodel` in one scratch export directory. Place texture files below `textures/<palette>/<name>.png`; they become `assets/skydock/textures/block/<palette>/<name>.png`. The importer converts every exported texture reference to `skydock:block/<palette>/<name>`. Only PNGs below `textures/` are imported, so rendered previews and other review artifacts may safely live elsewhere in the export directory.

Run it only after the complete approved export set exists:

```text
node tools/model-assets/import-blockbench-exports.mjs C:\\Users\\messe\\AppData\\Local\\Temp\\skydock-20260909\\blockbench\\exports
```

An optional `manifest.json` can set a global `palette`, limit `ids`, or override a model's raw JSON, `.bbmodel`, and palette paths:

```json
{
  "palette": "brass",
  "models": {
    "engine": { "raw": "engine.json", "bbmodel": "engine.bbmodel", "palette": "brass" }
  }
}
```

Lift-cell exports must be named `lift_cell_0.json` through `lift_cell_63.json`. The importer also archives either the matching `lift_cell_<mask>.bbmodel` source or a shared `lift_cell.bbmodel` source. The runtime blockstate has 64 variants with bit order east, west, up, down, south, north; `lift_cell_0` is the inventory model. A manifest can use `lift_cell_{mask}.json` and `lift_cell_{mask}.bbmodel` patterns explicitly, but these are the defaults.

## Connected part sets

The connected railing uses three explicitly authored exports, each with a matching Blockbench source: `timber_railing_post`, `timber_railing_side`, and `timber_railing_inventory`. Configure them under the registered `timber_railing` id:

```json
{
  "ids": ["timber_railing"],
  "models": {
    "timber_railing": {
      "parts": {
        "post": { "raw": "timber_railing_post.json", "bbmodel": "timber_railing_post.bbmodel" },
        "side": { "raw": "timber_railing_side.json", "bbmodel": "timber_railing_side.bbmodel" },
        "inventory": { "raw": "timber_railing_inventory.json", "bbmodel": "timber_railing_inventory.bbmodel" }
      }
    }
  }
}
```

`side` is authored facing north. The railing blockstate owns its multipart connections: an unconditional post plus `north`, `east`, `south`, and `west` branches using the side model at y rotations `0`, `90`, `180`, and `270`. The importer intentionally leaves `blockstates/timber_railing.json` unchanged for this form, and writes the item model with parent `skydock:block/timber_railing_inventory`.

The only accepted part names are `post`, `side`, and `inventory`; all three are required. This does not add a block registry id, and ordinary manifests may continue to use a single legacy `timber_railing.json`/`.bbmodel` pair.

The brass conduit is the same kind of part set: configure `core`, `arm` and `inventory` under `brass_conduit.parts`, exported as `brass_conduit_core`, `brass_conduit_arm` and `brass_conduit_inventory`. Each part is written as `models/block/brass_conduit_<part>.json`, and the item model's parent is `skydock:block/brass_conduit_inventory`. The arm is authored pointing north (z 0-5); the Java-owned multipart blockstate turns it to the other five faces and is never written by the importer. The conduit has no single-model form. Its `brass_conduit_glow` piece is a plain id marked `"piece": true`.

The smokestack is a part set too: `segment` and `top` under `smokestack.parts`, exported as `smokestack_segment` and `smokestack_top`, with the item model's parent `skydock:block/smokestack_top`. Its blockstate is hand-written (`up=true` is the segment, `up=false` the capped top) and never written by the importer.

The searchlight is a part set as well: `base` and `inventory` under `searchlight.parts`, exported as `searchlight_base` and `searchlight_inventory`, with the item model's parent `skydock:block/searchlight_inventory`. Its blockstate is hand-written (every facing, lit or not, on the base model) and never written by the importer. Its `searchlight_yoke`, `searchlight_head` and `searchlight_lens` pieces are plain ids marked `"piece": true`. These models mix `palette_v2` tiles with the `glass` set, so their entries carry no `palette`: each texture resolves by its own folder.

The ship's bell is a part set like the searchlight: `base` and `inventory` under `ships_bell.parts`, exported as `ships_bell_base` and `ships_bell_inventory`, with the item model's parent `skydock:block/ships_bell_inventory`. Its four-facing blockstate on the base model is hand-written and never written by the importer. Its `ships_bell_swing` piece is a plain id marked `"piece": true`. These entries carry no `palette` either: they mix `palette_v2` with the `deck` set.

The figurehead is a part set of three designs: `eagle`, `dragon` and `automaton` under `figurehead.parts`, exported as `figurehead_eagle`, `figurehead_dragon` and `figurehead_automaton`, with the item model's parent `skydock:block/figurehead_eagle`. Its 12-variant blockstate (every design and facing) is hand-written and never written by the importer. These entries carry no `palette` either: they mix `palette_v2` with the `deck` set, and the overhanging faces carry no `cullface`.

The rope net and rope ladder are plain horizontal ids, imported with the four-facing blockstate and their own item models. They carry no `palette` either: their textures resolve by folder (`deck/rope_net`, `deck/cable`, `deck/rung`, and the ladder's `palette_v2/edge` seizings), and each names `deck/cable` as its particle.

The running light is a part set with one part: `white` under `running_light.parts`, exported as `running_light_white`, which is also the item model's parent. Its 18-variant blockstate (every colour and facing) and the `running_light_red` and `running_light_green` child models are hand-written, and the importer never writes them. Its `running_light_glow` piece is a plain id marked `"piece": true`; the red and green glow pieces are hand-written child models with one-variant blockstates. Like the searchlight, these entries carry no `palette`.

The armour plate is a part set of its four dent states: `dent0`, `dent1`, `dent2` and `dent3` under `armour_plate.parts`, exported as `armour_plate_dent0` to `armour_plate_dent3`, with the item model's parent `skydock:block/armour_plate_dent0`. Its `dents` blockstate (one variant per dent count) is hand-written and never written by the importer. The plate's tiles resolve by folder (`textures/gun/armour_plate_dent<n>.png` becomes `skydock:block/gun/armour_plate_dent<n>`).

## Pieces

A piece is a hidden block that a part renderer draws; it has a blockstate and a block model but no item. Mark its entry `"piece": true` (for example `"models": { "brass_conduit_glow": { "piece": true } }`) and the importer writes no `models/item/<id>.json` for it. Without the flag every plain id gets an item model. Put any new shared material textures below `textures/palette/`, for example `textures/palette/amber.png` or `textures/palette/edge.png`; they import as `skydock:block/palette/amber` and `skydock:block/palette/edge`.

Do not run an import while another change owns the railing blockstate. The import overwrites models, item models, source archives, and imported palette textures; connected-railing imports protect only the multipart blockstate itself.

## Engine slicer

`slice-engines.mjs` turns the five formed engines of `assets-source/blockbench/engines-multiblock.mjs` into runtime resources. It never changes the geometry: each cube is clipped to the block cells it crosses (a rotated cube goes whole to a cell whose model bounds can hold it, or is halved along its longest side until each half fits).

```text
node tools/model-assets/slice-engines.mjs
node --test tools/model-assets/slice-engines.test.mjs
```

It first deletes each engine's old cell models and pieces, then writes, below `common/src/main/resources`:

- `skydock/engines/<id>.json`, the shape map read from the classpath by `EngineShape`: the size in blocks along x, y and z, and per cell its index, offset from the controller (in the frame where the controller faces south), role and collision boxes (in cell pixels). `skydock/engines/index.json` lists every engine's pieces.
- `assets/skydock/models/block/<id>/cell_<n>.json`, one model per cell, authored facing south, with only the cell's body cubes; and `assets/skydock/blockstates/<id>.json` with one variant per `cell` and `facing` (`y` 0, 90, 180 and 270 for south, west, north and east).
- One piece per moving rig (`<id>_<rig>`), one for a rig's glowing cubes (`<id>_<rig>_glow`) and one for the engine's other glowing cubes (`<id>_glow`), each as a block model and a blockstate. Glowing materials (`amber`, `glow`, `violet`) never reach a body cell; the renderer draws them at full brightness. A piece too large for model bounds is scaled down by the smallest whole `scale` that fits, which the renderer multiplies back.
- `assets/skydock/skydock_emitters/<id>.json`: the steam chuffs per crank turn, each rig's motion (`kind`, `axis`, `pivot`, `speed`, `distance`, `cycles`, and the slider-crank `crank`, `phase`, `throw` and `rod`), its `origin` and `scale`, the glow piece's frame and the particle emitters. Every pixel value is in the engine frame relative to the controller cell's lower north-west corner; a piece's model pixel `m` sits at `origin + scale × m`.
- The blockstates of the three controllers (`facing` × `formed` × `lit`): `formed=0`, and any value with no design, draws the controller's own model (authored facing north, as the importer turns it); `formed=n` draws the controller cell's slice of the era's design `n`. Do not let the importer write these files (`"blockstate": false` in its manifest).

Textures are the engine tiles, `skydock:block/engine/<tile>`, by material (`brass`, `edge` → `brass_plate`, `dark` → `gunmetal`, `iron` → `iron_plate`, `teal` → `teal_plate`, and so on) or by a cube's per-face `tile`. A fixed UV region on a face cut at a cell boundary keeps only its share of the region.

Roles: the controller is the cell at x = ⌊width ÷ 2⌋, y = 0 on the south face; a north-layer cell holding an `outlet` cube is an outlet; a cell with at least 40% of its volume in `working` cubes is working; every other cell is casing. Collision is the cell's body cubes voxelised at 2 px and merged, or their bounding box when that takes more than eight boxes, and nothing below 1 px³. The slicer stops with an error if a sliced size differs from the design or any element falls outside model bounds.

| Engine | Size (x × y × z) | Cubes | Cells | Casing | Working | Outlet | Controller | Pieces |
|---|---|---|---|---|---|---|---|---|
| `steam_engine_small` | 4 × 4 × 3 | 259 | 47 | 38 | 6 | 2 | 1 | 9 |
| `steam_engine_medium` | 7 × 6 × 4 | 405 | 112 | 91 | 16 | 4 | 1 | 12 |
| `turbine_engine_medium` | 7 × 5 × 4 | 394 | 112 | 97 | 10 | 4 | 1 | 3 |
| `turbine_engine_large` | 11 × 6 × 5 | 706 | 241 | 211 | 25 | 4 | 1 | 6 |
| `aether_engine_large` | 9 × 8 × 7 | 592 | 274 | 253 | 17 | 3 | 1 | 4 |
