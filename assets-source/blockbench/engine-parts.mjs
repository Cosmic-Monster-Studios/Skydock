/**
 * Engine part geometry: the nine part blocks, the three unformed controllers, the Oil Tank, the Crystal Rack, the three aether
 * crystal cluster stages and budding aether. Units are model pixels (16 per block), every cube on the 0.5 px grid inside 0..16.
 *
 * Every block with a facing (the three controllers, oil_tank, crystal_rack) is authored with its front on the NORTH face (z = 0):
 * the importer's horizontal blockstate leaves facing=north unrotated and turns east 90, south 180, west 270.
 * The part blocks are drawn the same way, with the detail that differs (an outlet's flange, a rotor's face) on the north face.
 *
 * A cube's material names a 16x16 engine tile (skydock:block/engine/<tile>); faces: {dir: 'tile'} or {dir: {tile, uv}} overrides
 * single faces. glow: true marks a cube whose faces are drawn full-bright (glow slots and crystals). thinOk marks a recessed
 * face (a bore) that may be thinner than 1 px because only its front shows.
 */
const models = {};
let p = [], turnK = 0;
const snap = v => Math.round(v * 2) / 2;
const NEXT_FACE = { north: 'east', east: 'south', south: 'west', west: 'north', up: 'up', down: 'down' };
// Quarter turns about the block's vertical centre line, north face to east face: (x, z) -> (16 - z, x).
const turnPoint = (k, [x, y, z]) => { for (let i = 0; i < k; i++) [x, z] = [16 - z, x]; return [x, y, z]; };
const turnFace = (k, d) => { for (let i = 0; i < k; i++) d = NEXT_FACE[d]; return d; };
const c = (name, material, from, to, extra = {}) => {
  const e = { ...extra };
  let f = from, t = to;
  if (turnK) {
    if (e.rotation) throw new Error('sides() turns only unrotated cubes: ' + name);
    const a = turnPoint(turnK, from), b = turnPoint(turnK, to);
    f = [0, 1, 2].map(i => Math.min(a[i], b[i]));
    t = [0, 1, 2].map(i => Math.max(a[i], b[i]));
    if (e.faces) e.faces = Object.fromEntries(Object.entries(e.faces).map(([d, v]) => [turnFace(turnK, d), v]));
  }
  p.push({ name, material, from: f, to: t, ...e });
};
// sides(list, fn): fn draws one side's detail on the north face; it is repeated on each listed side (0 north, 1 east, 2 south, 3 west).
const sides = (list, fn) => { for (const k of list) { const prev = turnK; turnK = k; fn(k); turnK = prev; } };
const build = (id, fn) => { p = []; turnK = 0; fn(); models[id] = p; };
const GLOW = { glow: true };

// Octagons on the 0.5 grid, built from overlapping unrotated boxes. a is the flat's half width, cc the corner square's half size.
const octA = R => snap(R * .414), octC = R => snap((R + octA(R)) / 2);
// A ring on a north (z) face, centre (cx, cy), outer radius R, hole radius r: four bars and four corner blocks.
function ringZ(name, mat, cx, cy, R, r, z0, z1, extra) {
  const a = octA(R), cc = octC(R), b = Math.min(a, r);
  c(name + ' top', mat, [cx - a, cy + r, z0], [cx + a, cy + R, z1], extra);
  c(name + ' bottom', mat, [cx - a, cy - R, z0], [cx + a, cy - r, z1], extra);
  c(name + ' west', mat, [cx - R, cy - a, z0], [cx - r, cy + a, z1], extra);
  c(name + ' east', mat, [cx + r, cy - a, z0], [cx + R, cy + a, z1], extra);
  for (const sx of [-1, 1]) for (const sy of [-1, 1])
    c(name + ' corner', mat, [sx < 0 ? cx - cc : cx + b, sy < 0 ? cy - cc : cy + b, z0], [sx < 0 ? cx - b : cx + cc, sy < 0 ? cy - b : cy + cc, z1], extra);
}
// A solid octagon on a north face, and an upright octagonal drum (along y) centred on (cx, cz).
function octZ(name, mat, cx, cy, R, z0, z1, extra) {
  const a = octA(R), cc = octC(R);
  c(name + ' core y', mat, [cx - a, cy - R, z0], [cx + a, cy + R, z1], extra);
  c(name + ' core x', mat, [cx - R, cy - a, z0], [cx + R, cy + a, z1], extra);
  c(name + ' corners', mat, [cx - cc, cy - cc, z0], [cx + cc, cy + cc, z1], extra);
}
function octY(name, mat, cx, cz, R, y0, y1, extra, a = octA(R)) {
  const cc = snap((R + a) / 2);
  c(name + ' core x', mat, [cx - R, y0, cz - a], [cx + R, y1, cz + a], extra);
  c(name + ' core z', mat, [cx - a, y0, cz - R], [cx + a, y1, cz + R], extra);
  c(name + ' corners', mat, [cx - cc, y0, cz - cc], [cx + cc, y1, cz + cc], extra);
}
// Eight bolt heads (1 px, half a pixel proud) on a flange round (8, 8): the four flats and the four corners.
function flangeBoltsZ(z0) {
  for (const [x, y] of [[12.5, 7.5], [2.5, 7.5], [7.5, 12.5], [7.5, 2.5], [11.5, 11.5], [3.5, 11.5], [11.5, 3.5], [3.5, 3.5]])
    c('Flange bolt', 'brass_plate', [x, y, z0], [x + 1, y + 1, z0 + .5]);
}

// ---------------------------------------------------------------- steam: riveted iron, teal enamel, brass

// Riveted boiler shell: plating recessed between iron corner angles, a riveted brass band round the middle of each listed side.
function steamShell({ bands = [0, 1, 2, 3], north = 'iron_rivets' } = {}) {
  const ex = north === 'iron_rivets' ? {} : { faces: { north } };
  c('Boiler plating', 'iron_rivets', [2, 0, 1.5], [14, 16, 14.5], ex); c('Boiler plating', 'iron_rivets', [1.5, 0, 2], [14.5, 16, 14], ex);
  for (const x of [.5, 14]) for (const z of [.5, 14]) c('Corner angle', 'iron_plate', [x, 0, z], [x + 1.5, 16, z + 1.5]);
  sides(bands, () => {
    c('Brass band', 'brass', [2, 6, .5], [14, 10, 1.5]);
    for (const x of [3.5, 7.5, 11.5]) c('Band rivet', 'brass_plate', [x, 7.5, 0], [x + 1, 8.5, .5]);
  });
}

build('boiler_plating', () => steamShell());

build('steam_cylinder', () => {
  c('Cylinder body', 'teal', [1.5, 2, 1.5], [14.5, 13, 14.5]);
  c('Foot ring', 'brass', [.5, 0, .5], [15.5, 2, 15.5]);
  c('Head ring', 'brass', [.5, 13, .5], [15.5, 15, 15.5]);
  for (const x of [.5, 14]) for (const z of [.5, 14]) c('Iron flange', 'iron_plate', [x, 2, z], [x + 1.5, 13, z + 1.5]);
  c('Middle strap', 'brass', [1, 7, 1], [15, 8.5, 15]);
  sides([0, 1, 2, 3], () => { for (const x of [3.5, 7.5, 11.5]) for (const y of [.5, 13.5]) c('Ring rivet', 'brass_plate', [x, y, 0], [x + 1, y + 1, .5]); });
  // Cylinder cover on top: an iron plate, a brass flange ring and the piston-rod boss
  c('Cylinder cover', 'iron_plate', [1.5, 15, 1.5], [14.5, 15.5, 14.5]);
  for (const [f, t] of ringXZ(8, 8, 6.5, 4.5)) c('Cover flange', 'brass', [f[0], 15.5, f[1]], [t[0], 16, t[1]]);
  c('Rod boss', 'iron_plate', [6.5, 15.5, 6.5], [9.5, 16, 9.5]);
});
// The ring rectangles of ringZ in a plane, for the top of a block: [[u0, v0], [u1, v1]] pairs.
function ringXZ(cu, cv, R, r) {
  const a = octA(R), cc = octC(R), b = Math.min(a, r), out = [[[cu - a, cv + r], [cu + a, cv + R]], [[cu - a, cv - R], [cu + a, cv - r]], [[cu - R, cv - a], [cu - r, cv + a]], [[cu + r, cv - a], [cu + R, cv + a]]];
  for (const su of [-1, 1]) for (const sv of [-1, 1]) out.push([[su < 0 ? cu - cc : cu + b, sv < 0 ? cv - cc : cv + b], [su < 0 ? cu - b : cu + cc, sv < 0 ? cv - b : cv + cc]]);
  return out;
}

build('steam_outlet', () => {
  steamShell({ bands: [1, 2, 3] });
  // Outlet flange on the north face, where the duct to the jet nozzles bolts on: wide flange, raised lip, dark bore
  ringZ('Outlet flange', 'brass', 8, 8, 6, 3.5, .5, 1.5);
  ringZ('Outlet lip', 'brass', 8, 8, 4.5, 3.5, 0, .5);
  flangeBoltsZ(0);
  c('Outlet bore', 'gunmetal', [4.5, 4.5, 1], [11.5, 11.5, 1.5], { thinOk: true });
});

build('steam_engine_controls', () => {
  steamShell({ bands: [1, 2, 3], north: 'iron_plate' });
  // Coal hatch: brass lip round a recess heaped with coal, a handle on the lid edge
  c('Hatch lip top', 'brass', [3, 14, .5], [13, 15, 1.5]); c('Hatch lip bottom', 'brass', [3, 10, .5], [13, 11, 1.5]);
  c('Hatch lip west', 'brass', [3, 11, .5], [4, 14, 1.5]); c('Hatch lip east', 'brass', [12, 11, .5], [13, 14, 1.5]);
  c('Coal', 'coal', [4, 11, 1], [12, 14, 1.5]);
  c('Hatch handle', 'brass_plate', [6, 14, 0], [10, 15, .5]);
  // Firebox door: an iron frame round a dark door with four ember slots, the embers dark (an unformed engine never burns)
  c('Door frame top', 'iron_plate', [2, 8, 0], [14, 9, 1.5]); c('Door frame bottom', 'iron_plate', [2, 1, 0], [14, 2, 1.5]);
  c('Door frame west', 'iron_plate', [2, 2, 0], [3, 8, 1.5]); c('Door frame east', 'iron_plate', [13, 2, 0], [14, 8, 1.5]);
  c('Door panel', 'gunmetal', [3, 2, .5], [13, 4, 1.5]); c('Door panel', 'gunmetal', [3, 7, .5], [13, 8, 1.5]);
  for (const [x0, x1] of [[3, 4], [5, 6], [7, 8], [9, 10], [11, 13]]) c('Door slot bar', 'gunmetal', [x0, 4, .5], [x1, 7, 1.5]);
  for (const x of [4, 6, 8, 10]) c('Embers', 'coal', [x, 4, 1], [x + 1, 7, 1.5]);
  c('Door hinge', 'brass', [3, 2.5, 0], [5, 3.5, .5]); c('Door hinge', 'brass', [3, 7, 0], [5, 8, .5]);
  c('Door latch', 'brass_plate', [11.5, 4.5, 0], [12.5, 6.5, .5]);
  c('Brass sill', 'brass', [2, 0, .5], [14, 1, 1.5]);
});

// ---------------------------------------------------------------- turbine: gunmetal, hazard bands, grilles

// Gunmetal casing: plate body, a dark plinth, a hazard band low down, a cap lip, rivets near the top of each listed side.
// front: depth of the body's north face; trim: where the plinth, band and cap start on the north side (0 wraps them round it).
function turbineShell({ rivets = [0, 1, 2, 3], north = 'gunmetal_plate', front = .5, trim = 0, band = true } = {}) {
  c('Casing', 'gunmetal_plate', [.5, 1, front], [15.5, 16, 15.5], north === 'gunmetal_plate' ? {} : { faces: { north } });
  c('Plinth', 'gunmetal', [0, 0, trim], [16, 1, 16]);
  if (band) c('Hazard band', 'hazard', [0, 1, trim], [16, 4, 16]);
  c('Cap lip', 'gunmetal_plate', [0, 15, trim], [16, 16, 16]);
  sides(rivets, () => { for (const x of [2, 13]) c('Casing rivet', 'iron_plate', [x, 13, 0], [x + 1, 14, .5]); });
}

build('turbine_casing', () => turbineShell());

build('turbine_rotor_housing', () => {
  c('Housing', 'gunmetal_plate', [1, 1, 2], [15, 16, 15], { faces: { east: 'gunmetal_grille', south: 'gunmetal_grille', west: 'gunmetal_grille' } });
  for (const x of [.5, 14]) for (const z of [.5, 14]) c('Corner post', 'gunmetal_plate', [x, 1, z], [x + 1.5, 15, z + 1.5]);
  c('Cap lip', 'gunmetal_plate', [.5, 15, .5], [15.5, 16, 15.5]);
  c('Foot', 'gunmetal', [.5, 0, .5], [15.5, 1, 15.5]);
  // Rotor face on the north: a heavy ring round a dark well, eight blades (four bars through the hub) and a brass hub
  ringZ('Rotor ring', 'gunmetal_plate', 8, 8, 7.5, 5, 0, 2);
  octZ('Rotor well', 'gunmetal', 8, 8, 5, 1.5, 2);
  for (const a of [22.5, -22.5]) {
    c('Rotor blade', 'gunmetal_plate', [7, 3.5, 1], [9, 12.5, 1.5], { rotation: [0, 0, a], origin: [8, 8, 1] });
    c('Rotor blade', 'gunmetal_plate', [3.5, 7, 1], [12.5, 9, 1.5], { rotation: [0, 0, a], origin: [8, 8, 1] });
  }
  c('Rotor hub', 'brass', [6.5, 6.5, .5], [9.5, 9.5, 1.5]);
  for (const [x, y] of [[1, 1], [14, 1], [1, 14], [14, 14]]) c('Corner bolt', 'brass_plate', [x, y, 0], [x + 1, y + 1, .5]);
});

build('exhaust_outlet', () => {
  turbineShell({ rivets: [1, 2, 3], north: 'gunmetal', front: 2, trim: 2.5 });
  // Exhaust mouth on the north face: a hazard-striped frame round angled louvres
  c('Mouth frame top', 'hazard', [0, 14, 0], [16, 16, 2]); c('Mouth frame bottom', 'hazard', [0, 0, 0], [16, 2, 2]);
  c('Mouth frame west', 'hazard', [0, 2, 0], [2, 14, 2]); c('Mouth frame east', 'hazard', [14, 2, 0], [16, 14, 2]);
  c('Louvre guide', 'gunmetal_plate', [2, 2, 1], [3, 14, 2]); c('Louvre guide', 'gunmetal_plate', [13, 2, 1], [14, 14, 2]);
  for (const y of [3, 6, 9, 12]) c('Louvre', 'gunmetal_plate', [3, y, 1], [13, y + 1.5, 2], { rotation: [-22.5, 0, 0], origin: [8, y + .5, 1.5] });
});

build('turbine_engine_controls', () => {
  turbineShell({ rivets: [1, 2, 3], front: 1.5, trim: 2 });
  // Oil sight glass on the left: brass caps, dark rails, an opaque amber glass, level ticks
  c('Sight cap top', 'brass', [1, 12, .5], [6, 14, 1.5]); c('Sight cap bottom', 'brass', [1, 2, .5], [6, 4, 1.5]);
  c('Sight rail', 'gunmetal', [1, 4, .5], [2, 12, 1.5]); c('Sight rail', 'gunmetal', [5, 4, .5], [6, 12, 1.5]);
  c('Sight glass', 'sight_amber', [2, 4, 1], [5, 12, 1.5]);
  for (const y of [6, 8, 10]) c('Level tick', 'brass_plate', [5, y, 0], [6, y + 1, .5]);
  // Burner port: a bolted brass ring round a dark bore with the pilot ember, dark while unlit
  ringZ('Burner ring', 'brass', 10.5, 6, 4.5, 2.5, .5, 1.5);
  for (const [x, y] of [[13.5, 5.5], [12, 8.5], [8, 8.5], [6.5, 5.5], [8, 2.5], [12, 2.5]]) c('Burner bolt', 'brass_plate', [x, y, 0], [x + 1, y + 1, .5]);
  c('Burner bore', 'gunmetal', [8, 3.5, 1], [13, 8.5, 1.5], { thinOk: true });
  c('Pilot ember', 'coal', [10, 5.5, .5], [11, 6.5, 1]);
  // Air register above the port: a brass frame round a dark slot
  c('Register frame', 'brass', [7, 12, .5], [9, 15, 1.5]); c('Register frame', 'brass', [13, 12, .5], [15, 15, 1.5]);
  c('Register frame', 'brass', [9, 14, .5], [13, 15, 1.5]); c('Register frame', 'brass', [9, 12, .5], [13, 13, 1.5]);
  c('Register slot', 'gunmetal', [9, 13, 1], [13, 14, 1.5]);
});

build('oil_tank', () => {
  c('Tank plinth', 'gunmetal_plate', [0, 0, 0], [16, 1.5, 16]);
  octY('Drum', 'gunmetal', 8, 8, 7, 1.5, 15);
  for (const y of [2, 12]) octY('Drum band', 'gunmetal_plate', 8, 8, 7.5, y, y + 2, {}, 3.5);
  octY('Drum lid', 'gunmetal_plate', 8, 8, 6, 15, 15.5);
  octY('Filler cap', 'brass', 8, 8, 2, 15.5, 16);
  c('Lid vent', 'iron_plate', [4, 15.5, 10.5], [5, 16, 11.5]);
  // Sight glass on the north flat, between the bands
  c('Sight cap top', 'brass', [5.5, 11, 0], [10.5, 12, 1]); c('Sight cap bottom', 'brass', [5.5, 4, 0], [10.5, 5, 1]);
  c('Sight rail', 'gunmetal', [6, 5, 0], [7, 11, 1]); c('Sight rail', 'gunmetal', [9, 5, 0], [10, 11, 1]);
  c('Sight glass', 'sight_amber', [7, 5, .5], [9, 11, 1]);
  for (const y of [6, 8, 10]) c('Level tick', 'brass_plate', [10, y, .5], [11, y + 1, 1]);
});

// ---------------------------------------------------------------- aether: brass, violet crystal, cyan glow slots

// Brass frame round a recessed gunmetal panel; on each listed side a cyan glow slot between proud lips, and four brass pips.
function aetherShell({ slots = [0, 1, 2, 3], north = 'gunmetal' } = {}) {
  c('Frame panel', 'gunmetal', [1.5, 2, 1.5], [14.5, 14, 14.5], north === 'gunmetal' ? {} : { faces: { north } });
  c('Bottom rim', 'brass', [0, 0, 0], [16, 2, 16]);
  c('Top rim', 'brass', [0, 14, 0], [16, 16, 16], { faces: { up: 'brass_plate' } });
  for (const x of [0, 14]) for (const z of [0, 14]) c('Frame post', 'brass', [x, 2, z], [x + 2, 14, z + 2]);
  sides(slots, () => {
    c('Slot lip', 'gunmetal', [3, 9, .5], [13, 10, 1.5]); c('Slot lip', 'gunmetal', [3, 6, .5], [13, 7, 1.5]);
    c('Glow slot', 'glow', [3, 7, 1], [13, 9, 1.5], GLOW);
    for (const [x, y] of [[3, 3], [12, 3], [3, 12], [12, 12]]) c('Panel pip', 'brass', [x, y, 1], [x + 1, y + 1, 1.5]);
  });
}

build('aether_frame', () => aetherShell());

build('aether_resonator', () => {
  c('Resonator body', 'brass_plate', [1.5, 0, 1], [14.5, 15, 15]); c('Resonator body', 'brass_plate', [1, 0, 1.5], [15, 15, 14.5]);
  for (const x of [0, 14.5]) for (const z of [0, 14.5]) c('Corner post', 'brass', [x, 0, z], [x + 1.5, 16, z + 1.5]);
  // Two glow conduits on each side and along the top
  sides([1, 2, 3], () => { for (const g of [4, 11]) { c('Conduit rail', 'brass', [g - 1, 2, 0], [g, 14, 1]); c('Conduit rail', 'brass', [g + 1, 2, 0], [g + 2, 14, 1]); c('Glow conduit', 'glow', [g, 2.5, .5], [g + 1, 13.5, 1], GLOW); } });
  for (const g of [4, 11]) { c('Conduit rail', 'brass', [g - 1, 15, 2], [g, 16, 14]); c('Conduit rail', 'brass', [g + 1, 15, 2], [g + 2, 16, 14]); c('Glow conduit', 'glow', [g, 15, 2.5], [g + 1, 15.5, 13.5], GLOW); }
  // Resonator crystal on the north face, standing proud of its brass ring, with glow notches at the four points
  ringZ('Crystal ring', 'brass', 8, 8, 7, 5, .5, 1);
  octZ('Resonator crystal', 'violet_crystal', 8, 8, 5, 0, 1, GLOW);
  for (const [f, t] of [[[7, 13.5], [9, 15]], [[7, 1], [9, 2.5]], [[1.5, 7], [3, 9]], [[13, 7], [14.5, 9]]]) c('Ring notch', 'glow', [...f, 0], [...t, .5], GLOW);
});

build('aether_outlet', () => {
  aetherShell({ slots: [1, 2, 3] });
  // North face: a brass plate, a bolted flange, a glowing throat ring and the dark bore (the panel behind)
  c('Outlet plate', 'brass_plate', [2, 2, 1], [3.5, 14, 1.5]); c('Outlet plate', 'brass_plate', [12.5, 2, 1], [14, 14, 1.5]);
  c('Outlet plate', 'brass_plate', [3.5, 12.5, 1], [12.5, 14, 1.5]); c('Outlet plate', 'brass_plate', [3.5, 2, 1], [12.5, 3.5, 1.5]);
  ringZ('Outlet throat', 'glow', 8, 8, 4.5, 3, 1, 1.5, GLOW);
  ringZ('Outlet flange', 'brass', 8, 8, 6, 4.5, .5, 1);
  flangeBoltsZ(0);
});

build('aether_engine_breech', () => {
  aetherShell({ slots: [1, 2, 3], north: 'gunmetal_plate' });
  // Breech lock: brass ring with four lugs round a dark bore and its cyan pip
  ringZ('Breech ring', 'brass', 8, 10.5, 3.5, 2, .5, 1.5);
  for (const [x, y] of [[3, 12.5], [11, 12.5], [3, 7.5], [11, 7.5]]) c('Breech lug', 'brass', [x, y, .5], [x + 2, y + 1, 1.5]);
  c('Breech bore', 'gunmetal', [6, 8.5, 1], [10, 12.5, 1.5], { thinOk: true });
  c('Breech pip', 'glow', [7, 9.5, .5], [9, 11.5, 1], GLOW);
  // Crystal rack: three crystals in a brass frame along the bottom
  c('Rack rail', 'brass', [2, 6, .5], [14, 7.5, 1.5]);
  for (const x of [5.5, 9.5]) c('Rack divider', 'brass', [x, 2, .5], [x + 1, 6, 1.5]);
  for (const [x0, x1] of [[2.5, 5], [7, 9], [11, 13.5]]) {
    c('Breech crystal', 'violet_crystal', [x0, 2, 1], [x1, 5, 1.5], GLOW);
    c('Crystal tip', 'violet_crystal', [x0 + .5, 5, 1], [x1 - .5, 6, 1.5], GLOW);
  }
});

build('crystal_rack', () => {
  c('Rack back', 'gunmetal', [1, 1, 1], [15, 15, 15]);
  c('Rack base', 'brass', [0, 0, 0], [16, 1, 16]);
  for (const x of [0, 15]) for (const z of [0, 15]) c('Rack post', 'brass', [x, 1, z], [x + 1, 15, z + 1]);
  // Each side: a brass grid of six cells, a crystal standing in each
  sides([0, 1, 2, 3], () => {
    c('Rack shelf', 'brass', [1, 7, 0], [15, 9, 1]);
    for (const x of [5, 10]) c('Rack divider', 'brass', [x, 1, 0], [x + 1, 15, 1]);
    for (const x of [1, 6, 11]) for (const y of [1, 9]) {
      c('Rack crystal', 'violet_crystal', [x + .5, y + .5, .5], [x + 3.5, y + 4.5, 1], GLOW);
      c('Crystal tip', 'violet_crystal', [x + 1, y + 4.5, .5], [x + 2.5, y + 5.5, 1], GLOW);
    }
  });
  // Top: a brass plate with three crystal rods let into it
  for (const [x0, x1] of [[0, 2], [4, 7], [9, 12], [14, 16]]) c('Top plate', 'brass_plate', [x0, 15, 0], [x1, 16, 16]);
  c('Top plate', 'brass_plate', [0, 15, 0], [16, 16, 3]); c('Top plate', 'brass_plate', [0, 15, 13], [16, 16, 16]);
  for (const x of [2, 7, 12]) c('Crystal rod', 'violet_crystal', [x, 15, 3], [x + 2, 15.5, 13], GLOW);
});

// ---------------------------------------------------------------- aether crystals

// Shards grow up from the floor (y = 0); the cluster's blockstate turns them to the face they grow from.
// up(): a shard turned 45 degrees about y; lean(): a shard tipped 22.5 degrees off upright.
const up = (name, f, t) => c(name, 'violet_crystal', f, t, { ...GLOW, rotation: [0, 45, 0], origin: [(f[0] + t[0]) / 2, 0, (f[2] + t[2]) / 2] });
// The lean pivots on the foot edge that stays down, so no corner dips below the floor.
const lean = (name, axis, angle, f, t) => c(name, 'violet_crystal', f, t, { ...GLOW, rotation: axis === 'x' ? [angle, 0, 0] : [0, 0, angle],
  origin: axis === 'x' ? [f[0], f[1], angle > 0 ? t[2] : f[2]] : [angle > 0 ? f[0] : t[0], f[1], f[2]] });

build('aether_crystal_cluster_0', () => {
  up('Bud', [6.5, 0, 6.5], [8.5, 3.5, 8.5]); up('Bud tip', [7, 3.5, 7], [8, 4.5, 8]);
  lean('Side bud', 'z', -22.5, [9, 0, 8.5], [10.5, 2.5, 10]);
});

build('aether_crystal_cluster_1', () => {
  up('Shard', [7, 0, 7], [9, 7, 9]); up('Shard tip', [7.5, 7, 7.5], [8.5, 8.5, 8.5]);
  lean('Side shard', 'z', 22.5, [4, 0, 7], [6, 5, 9]); lean('Side shard tip', 'z', 22.5, [4.5, 5, 7.5], [5.5, 6, 8.5]);
  lean('Side shard', 'z', -22.5, [10, 0, 7], [12, 5.5, 9]); lean('Side shard tip', 'z', -22.5, [10.5, 5.5, 7.5], [11.5, 6.5, 8.5]);
  lean('Front shard', 'x', 22.5, [7, 0, 10], [8.5, 4, 11.5]);
});

build('aether_crystal_cluster_2', () => {
  up('Crown shard', [6.5, 0, 6.5], [9.5, 12, 9.5]); up('Crown tip', [7, 12, 7], [9, 14, 9]);
  lean('Side shard', 'z', 22.5, [4, 0, 6.5], [6.5, 8, 9]); lean('Side shard tip', 'z', 22.5, [4.5, 8, 7], [6, 9.5, 8.5]);
  lean('Side shard', 'z', -22.5, [9.5, 0, 6.5], [12, 9, 9]); lean('Side shard tip', 'z', -22.5, [10, 9, 7], [11.5, 10.5, 8.5]);
  lean('Front shard', 'x', 22.5, [6.5, 0, 10], [8.5, 5, 12]);
  lean('Back shard', 'x', -22.5, [7.5, 0, 4], [9.5, 5.5, 6]);
});

// Budding aether: a full block of pale violet stone; the violet flecks are in its tile.
build('budding_aether', () => c('Budding aether', 'budding_aether', [0, 0, 0], [16, 16, 16]));

// Blocks the importer must give a horizontal facing (front north).
const horizontal = ['steam_engine_controls', 'turbine_engine_controls', 'aether_engine_breech', 'oil_tank', 'crystal_rack'];
// Every tile a model draws with, from materials and face overrides.
const tiles = [...new Set(Object.values(models).flatMap(cs => cs.flatMap(q => [q.material, ...Object.values(q.faces || {}).map(v => typeof v === 'string' ? v : v.tile)])))].sort();

export default models;
export { models, tiles, horizontal };
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify({ models, tiles, horizontal }));
