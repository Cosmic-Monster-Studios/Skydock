/**
 * Duct and jet nozzle geometry: the steam pipe, the exhaust trunk and the aether conduit (core, one arm, inventory), the aether
 * conduit's glow piece, and the three jets with their glow pieces. Units are model pixels (16 per block), every cube on the 0.5 px
 * grid inside 0..16.
 *
 * Ducts are multipart: <duct>_core is the joint, <duct>_side is one arm authored pointing north from the core (z 0 to the core's
 * north face), and the blockstate turns it to the other five faces (y 90 east, 180 south, 270 west, x 270 up, x 90 down).
 * Every arm meets the core flush on the core's own cross-section, and no two arms share space, so any of the 64 arm combinations
 * closes without a seam. Each arm ends in a flange on the cell face; two neighbouring flanges make one collar. The blockstate
 * should set uvlock on the arms so a turned arm keeps its texture lined up with the core. <duct>_inventory is the core with
 * the north and south arms.
 *
 * Jets are authored blowing north: the mouth is on the north face (z 0) and the mounting plate on the south face (z 16), where
 * the duct or hull is. Each fits its cell.
 *
 * Glow pieces are drawn by the renderer only while the network is live, over the base model, which shows the unlit look:
 * - <jet>_glow is the lit throat: a 1 px thick plate standing in front of the base model's dark throat face, inset half a pixel
 *   from the bore walls.
 * - aether_jet_glow and aether_conduit_glow are sleeves half a pixel proud of the dim glass (the base core is opaque, so the
 *   light has to sit outside it). No face of a glow piece lies in the plane of a same-facing face of its base model.
 *
 * A cube's material names a 16x16 engine tile (skydock:block/engine/<tile>); faces: {dir: 'tile'} overrides single faces.
 * glow: true marks a cube drawn full-bright. thinOk marks a recessed face (a throat) that may be thinner than 1 px because
 * only its front shows.
 */
const models = {};
let p = [], turnK = 0;
const NEXT_FACE = { north: 'east', east: 'south', south: 'west', west: 'north', up: 'up', down: 'down' };
// Quarter turns about the block's vertical centre line, north face to east face: (x, z) -> (16 - z, x).
const turnPoint = (k, [x, y, z]) => { for (let i = 0; i < k; i++) [x, z] = [16 - z, x]; return [x, y, z]; };
const turnFace = (k, d) => { for (let i = 0; i < k; i++) d = NEXT_FACE[d]; return d; };
const c = (name, material, from, to, extra = {}) => {
  const e = { ...extra };
  let f = from, t = to;
  if (turnK) {
    const a = turnPoint(turnK, from), b = turnPoint(turnK, to);
    f = [0, 1, 2].map(i => Math.min(a[i], b[i]));
    t = [0, 1, 2].map(i => Math.max(a[i], b[i]));
    if (e.faces) e.faces = Object.fromEntries(Object.entries(e.faces).map(([d, v]) => [turnFace(turnK, d), v]));
  }
  p.push({ name, material, from: f, to: t, ...e });
};
// sides(list, fn): fn draws on the north side; it is repeated turned to each listed side (0 north, 1 east, 2 south, 3 west).
const sides = (list, fn) => { for (const k of list) { const prev = turnK; turnK = k; fn(k); turnK = prev; } };
const build = (id, fn) => { p = []; turnK = 0; fn(); models[id] = p; };
const GLOW = { glow: true };

// A square tube along z: outer x0..x1, y0..y1, walls `wall` thick. inner: the tile on the bore faces; north: on the front ring.
function tubeZ(name, mat, x0, y0, x1, y1, z0, z1, wall, { inner, north } = {}) {
  const faces = innerDir => { const f = {}; if (inner) f[innerDir] = inner; if (north) f.north = north; return Object.keys(f).length ? { faces: f } : {}; };
  c(name + ' top', mat, [x0, y1 - wall, z0], [x1, y1, z1], faces('down'));
  c(name + ' bottom', mat, [x0, y0, z0], [x1, y0 + wall, z1], faces('up'));
  c(name + ' west', mat, [x0, y0 + wall, z0], [x0 + wall, y1 - wall, z1], faces('east'));
  c(name + ' east', mat, [x1 - wall, y0 + wall, z0], [x1, y1 - wall, z1], faces('west'));
}

// ---------------------------------------------------------------- steam pipe: 6 px cream-lagged pipe, brass bands, iron flanges

const steamCore = () => c('Lagged core', 'lagging_cream', [5, 5, 5], [11, 11, 11]);
const steamArm = () => {
  c('Lagged pipe', 'lagging_cream', [5, 5, 1], [11, 11, 5]);
  c('Brass band', 'brass', [4.5, 4.5, 2.5], [11.5, 11.5, 3.5]);
  c('Flange', 'iron', [4, 4, 0], [12, 12, 1]);
};
build('steam_pipe_core', steamCore);
build('steam_pipe_side', steamArm);
build('steam_pipe_inventory', () => { steamCore(); sides([0, 2], steamArm); });

// ---------------------------------------------------------------- exhaust trunk: 10 px gunmetal trunking, riveted 14 px flanges

// The trunk faces are plain plate; the rivets are only on the flanges, in the ring their tile shows round the trunk.
const trunkCore = () => c('Trunk core', 'gunmetal_plate', [3, 3, 3], [13, 13, 13]);
const trunkArm = () => {
  c('Trunk', 'gunmetal_plate', [3, 3, 1], [13, 13, 3]);
  c('Flange', 'gunmetal', [1, 1, 0], [15, 15, 1], { faces: { north: 'trunk_flange', south: 'trunk_flange' } });
};
build('exhaust_trunk_core', trunkCore);
build('exhaust_trunk_side', trunkArm);
build('exhaust_trunk_inventory', () => { trunkCore(); sides([0, 2], trunkArm); });

// ---------------------------------------------------------------- aether conduit: 6 px brass pipe, a violet glass core, brass collars

// The core is dim glass in the base model; aether_conduit_glow (a lit sleeve 4.5-11.5) covers it while the network is live.
// The 7 px collar stands 1 px off the core (z 3-4), so it never meets the sleeve's faces or a neighbouring arm's collar.
const conduitCore = () => c('Glass core', 'aether_glass_dim', [5, 5, 5], [11, 11, 11]);
const conduitArm = () => {
  c('Brass pipe', 'brass_plate', [5, 5, 1], [11, 11, 5]);
  c('Collar', 'brass', [4.5, 4.5, 3], [11.5, 11.5, 4]);
  c('Flange', 'brass', [4, 4, 0], [12, 12, 1]);
};
build('aether_conduit_core', conduitCore);
build('aether_conduit_side', conduitArm);
build('aether_conduit_inventory', () => { conduitCore(); sides([0, 2], conduitArm); });
build('aether_conduit_glow', () => c('Lit glass', 'violet_crystal', [4.5, 4.5, 4.5], [11.5, 11.5, 11.5], GLOW));

// ---------------------------------------------------------------- steam jet: riveted plate, brass collar, neck, four-step flared iron bell

build('steam_jet', () => {
  c('Base plate', 'iron_rivets', [2, 2, 15], [14, 14, 16]);
  c('Brass collar', 'brass', [4, 4, 12.5], [12, 12, 15]);
  c('Collar bead', 'brass', [3.5, 3.5, 13.5], [12.5, 12.5, 14.5]);
  // The neck's front is the cold throat, seen down the bore (5.5-10.5).
  c('Neck', 'iron_plate', [5, 5, 10], [11, 11, 12.5], { faces: { north: 'coal' } });
  tubeZ('Bell step 1', 'iron_plate', 4, 4, 12, 12, 7.5, 10, 1.5, { inner: 'gunmetal', north: 'gunmetal' });
  tubeZ('Bell step 2', 'iron_plate', 3, 3, 13, 13, 5, 7.5, 1.5, { inner: 'gunmetal', north: 'gunmetal' });
  tubeZ('Bell step 3', 'iron_plate', 2, 2, 14, 14, 2.5, 5, 1.5, { inner: 'gunmetal', north: 'gunmetal' });
  tubeZ('Bell rim', 'iron', 1, 1, 15, 15, 0, 2.5, 1.5, { inner: 'gunmetal' });
});
build('steam_jet_glow', () => c('Fire', 'fire', [6, 6, 9], [10, 10, 10], GLOW));

// ---------------------------------------------------------------- exhaust jet: riveted flange, trunk stub, converging cone, heat-blued lip

build('exhaust_jet', () => {
  c('Base flange', 'gunmetal', [1, 1, 15], [15, 15, 16], { faces: { north: 'trunk_flange', south: 'trunk_flange' } });
  c('Trunk stub', 'gunmetal_plate', [3, 3, 11], [13, 13, 15]);
  c('Stub band', 'gunmetal', [2.5, 2.5, 10], [13.5, 13.5, 11]);
  c('Cone body', 'gunmetal_plate', [3.5, 3.5, 7], [12.5, 12.5, 10]);
  tubeZ('Cone', 'gunmetal_plate', 4, 4, 12, 12, 4, 7, 1.5, { inner: 'gunmetal' });
  tubeZ('Blued lip', 'blued_lip', 4.5, 4.5, 11.5, 11.5, 0, 4, 1, { inner: 'gunmetal' });
  c('Throat', 'coal', [5.5, 5.5, 6.5], [10.5, 10.5, 7], { thinOk: true });
});
build('exhaust_jet_glow', () => c('Fire', 'fire', [6, 6, 5.5], [10, 10, 6.5], GLOW));

// ---------------------------------------------------------------- aether jet: brass base and stem, 14 px brass ring on four spokes, violet core

build('aether_jet', () => {
  c('Base plate', 'brass_plate', [2, 2, 14], [14, 14, 16]);
  c('Stem collar', 'brass', [4.5, 4.5, 12], [11.5, 11.5, 14]);
  c('Stem', 'gunmetal', [5.5, 5.5, 8], [10.5, 10.5, 12]);
  tubeZ('Ring', 'brass', 1, 1, 15, 15, 2, 6, 2);
  c('Spoke', 'brass', [7.5, 3, 3], [8.5, 6, 5]); c('Spoke', 'brass', [7.5, 10, 3], [8.5, 13, 5]);
  c('Spoke', 'brass', [3, 7.5, 3], [6, 8.5, 5]); c('Spoke', 'brass', [10, 7.5, 3], [13, 8.5, 5]);
  c('Core', 'aether_glass_dim', [6, 6, .5], [10, 10, 8.5]);
});
build('aether_jet_glow', () => c('Lit core', 'violet_crystal', [5.5, 5.5, 0], [10.5, 10.5, 8], GLOW));

// Ducts go to the importer as part sets, as brass_conduit does; jets are imported without a blockstate, glow pieces as pieces.
const ducts = ['steam_pipe', 'exhaust_trunk', 'aether_conduit'];
const jets = ['steam_jet', 'exhaust_jet', 'aether_jet'];
const pieces = ['aether_conduit_glow', ...jets.map(j => j + '_glow')];
// Every tile a model draws with, from materials and face overrides.
const tiles = [...new Set(Object.values(models).flatMap(cs => cs.flatMap(q => [q.material, ...Object.values(q.faces || {}).map(v => typeof v === 'string' ? v : v.tile)])))].sort();

export default models;
export { models, tiles, ducts, jets, pieces };
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify({ models, tiles, ducts, jets, pieces }));
