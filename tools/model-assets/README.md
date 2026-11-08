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

## Pieces

A piece is a hidden block that a part renderer draws; it has a blockstate and a block model but no item. Mark its entry `"piece": true` (for example `"models": { "brass_conduit_glow": { "piece": true } }`) and the importer writes no `models/item/<id>.json` for it. Without the flag every plain id gets an item model. Put any new shared material textures below `textures/palette/`, for example `textures/palette/amber.png` or `textures/palette/edge.png`; they import as `skydock:block/palette/amber` and `skydock:block/palette/edge`.

Do not run an import while another change owns the railing blockstate. The import overwrites models, item models, source archives, and imported palette textures; connected-railing imports protect only the multipart blockstate itself.
