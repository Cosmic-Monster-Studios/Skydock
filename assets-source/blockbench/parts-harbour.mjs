/**
 * Sky-harbour geometry: the harbour master, Fuel Pump, Repair Gantry, Harbour Beacon and harbour balloon. Units are model pixels
 * (16 per block); axis-aligned boxes plus four 45 degree knee braces on the gantry; every UV inside 0..16.
 *
 * Look (spec Feature 3): "a brass-and-white enamel platform ... with lamp-lined arms, teal bunting and a violet beacon". White
 * enamel bodies, brass frames and caps, teal trim and teal bunting, a violet lamp on the beacon; gunmetal and iron underfoot.
 *
 * A material is a texture file under textures/block/: harbour/<tile> is one of the nine harbour tiles (enamel, enamel_trim,
 * enamel_sign, bunting, violet_lamp, balloon_quilt, chart_board, hose, girder; 16 x 16, opaque, from harbour.py); engine/<tile>,
 * palette_v2/<tile> and deck/<tile> reuse landed tiles. Each box carries its faces: the Minecraft default UV of its from/to (moved
 * or squeezed into 0..16 where needed), faces with no area or listed in drop left out, and a cullface on every face that lies on
 * the cell boundary. Every texel is opaque (the bunting pennants are stepped boxes), so all five render SOLID.
 *
 * The three horizontal blocks are authored facing north (the blockstate turns east 90, south 180, west 270); their working face
 * looks north, towards whoever stands in front of them.
 * - harbour_master, a full cube (CargoTerminalBlock keeps the full shape and occludes, so the model fills every face of the cell
 *   and its recesses are closed boxes): gunmetal plinth, brass corner pilasters, a brass cornice and rimmed roof with the harbour
 *   roundel inlaid on top; white enamel walls set 1 px in, the front set 3 px in round a brass-framed chart board, a counter with a
 *   ledger and a bell push, a teal name strip; teal bunting under the cornice on the front and both sides; roundels on the sides; a
 *   grille and a copper conduit at the back.
 * - fuel_pump, inside box(2, 0, 2, 14, 16, 14): a bolted gunmetal base, a white enamel column with teal girdles, a dial gauge and an
 *   amber oil sight glass (the Oil Tank's motif) on its front, a brass crown carrying a square enamel roundel globe with brass cheeks; a black hose from a
 *   brass outlet to a holstered brass nozzle on the east flank, a crank on the west flank, a copper feed pipe and teal valve wheel
 *   at the back going into the deck.
 * - repair_gantry, inside box(0.5, 0, 2, 15.5, 16, 14): a portal crane in one cell. Two teal-painted lattice legs on riveted skid feet carry
 *   a lattice beam across the top, braced at the knees; a trolley with a brass hoist drum, a chain and a teal pulley block with a
 *   brass hook; teal bunting along the beam's front, an amber work lamp, a control box with a lever on the west leg.
 * - harbour_beacon, inside box(2, 0, 2, 14, 16, 14), not turned: a gunmetal plinth and brass ring, a white enamel pedestal with a
 *   roundel on each side and a teal collar, a brass gallery with a rail, a lantern of violet Fresnel glass between brass posts and
 *   a brass band, and an open brass crown with four prongs round an amethyst tip. HarbourBeaconRenderer's beam rises from the
 *   crown (the top centre of the block).
 * - harbour_balloon, a full quilted cube like aether_envelope: one box, harbour/balloon_quilt on all six faces.
 */
const round = n => Math.round(n * 100000) / 100000;
const DIRS = ['north', 'south', 'east', 'west', 'up', 'down'];
const UV = (f, t) => ({
  north: [16 - t[0], 16 - t[1], 16 - f[0], 16 - f[1]], south: [f[0], 16 - t[1], t[0], 16 - f[1]],
  east: [16 - t[2], 16 - t[1], 16 - f[2], 16 - f[1]], west: [f[2], 16 - t[1], t[2], 16 - f[1]],
  up: [f[0], f[2], t[0], t[2]], down: [f[0], 16 - t[2], t[0], 16 - f[2]],
});
const AXIS = { north: 2, south: 2, east: 0, west: 0, up: 1, down: 1 };
/** Keep one UV axis inside 0..16: shift it in when it fits, squeeze it to the whole tile when it is longer than 16. */
const fit = (a, b) => {
  const lo = Math.min(a, b), hi = Math.max(a, b), flip = a > b;
  let n0 = lo, n1 = hi;
  if (hi - lo > 16) { n0 = 0; n1 = 16; } else if (lo < 0) { n0 = 0; n1 = hi - lo; } else if (hi > 16) { n0 = 16 - (hi - lo); n1 = 16; }
  return flip ? [n1, n0] : [n0, n1];
};
const fitUV = ([u0, v0, u1, v1]) => { const [a, b] = fit(u0, u1), [c, d] = fit(v0, v1); return [a, c, b, d]; };

const SHAPES = {
  harbour_master: [[0, 0, 0], [16, 16, 16]], fuel_pump: [[2, 0, 2], [14, 16, 14]], repair_gantry: [[0.5, 0, 2], [15.5, 16, 14]],
  harbour_beacon: [[2, 0, 2], [14, 16, 14]], harbour_balloon: [[0, 0, 0], [16, 16, 16]],
};
/** Models that occlude as full cubes: every face of the cell must be covered by the model's own boundary faces. */
const FULL = ['harbour_master', 'harbour_balloon'];
/** The beacon beam (HarbourBeaconRenderer, radius 0.2 block) rises from the top centre: nothing may stand above the lamp there. */
const BEAM = { centre: [8, 8], radius: 3.2, from: 16 };

const models = {};
let parts = [];
/** extra: uv {dir: [u0, v0, u1, v1]} overrides, mat {dir: material} overrides, drop [dirs], rot {axis, angle, origin}. */
const box = (name, material, from, to, extra = {}) => {
  const f = from.map(round), t = to.map(round), uv = UV(f, t), faces = {};
  for (const d of DIRS) {
    if (extra.drop?.includes(d)) continue;
    const a = AXIS[d], others = [0, 1, 2].filter(i => i !== a);
    if (others.some(i => t[i] - f[i] <= 0)) continue;   // a face with no area
    const face = { uv: fitUV(extra.uv?.[d] ?? uv[d]).map(round), texture: extra.mat?.[d] ?? material };
    const onBoundary = { north: f[2] === 0, south: t[2] === 16, west: f[0] === 0, east: t[0] === 16, down: f[1] === 0, up: t[1] === 16 }[d];
    if (onBoundary && !extra.rot) face.cullface = d;
    faces[d] = face;
  }
  parts.push({ name, material, from: f, to: t, ...(extra.rot ? { rotation: extra.rot } : {}), faces });
};
const model = (id, fn) => { parts = []; fn(); models[id] = parts; };

const E = t => `engine/${t}`, H = t => `harbour/${t}`, P = t => `palette_v2/${t}`, D = t => `deck/${t}`;
const BRASS = E('brass'), BAND = E('brass_band'), PLATE = E('brass_plate'), GM = E('gunmetal'), GMP = E('gunmetal_plate');
const IRON = E('iron_plate'), CRYSTAL = E('violet_crystal'), GAUGE = E('gauge'), SIGHT = E('sight_amber'), TEAL = E('teal_plate');
const GRILLE = E('gunmetal_grille'), CREAM = E('cream_plate');
const COPPER = P('post_copper'), SKID = P('skid_iron'), HATCH = P('ramp_hatch'), AMBER = P('amber'), CORD = D('lanyard');
const ENAMEL = H('enamel'), TRIM = H('enamel_trim'), SIGN = H('enamel_sign'), BUNTING = H('bunting'), LAMP = H('violet_lamp');
const QUILT = H('balloon_quilt'), BOARD = H('chart_board'), HOSE = H('hose'), GIRDER = H('girder');

/**
 * One teal pennant hanging from a cord, in stepped boxes (no cut-out texels): 2 px wide by 1, then 1.25 by 0.75, then a 0.5 tip.
 * plane 'z': the pennant lies in x-y at depth z0..z0+0.25 and c is its x centre; plane 'x': it lies in z-y at x0..x0+0.25.
 */
const pennant = (name, plane, c, top, d0) => {
  const steps = [[1, 1], [0.625, 0.75], [0.25, 0.5]];
  let y = top;
  steps.forEach(([half, h], i) => {
    const lo = [c - half, y - h], hi = [c + half, y];
    const hem = i === 0 ? { north: [0, 0, 2, 1], south: [0, 0, 2, 1], east: [0, 0, 2, 1], west: [0, 0, 2, 1] } : {};
    // The cloth's thin edges are left out; only the tip keeps its underside and only the top step its upper edge.
    const drop = [...(plane === 'z' ? ['east', 'west'] : ['north', 'south']), ...(i ? ['up'] : []), ...(i < 2 ? ['down'] : [])];
    if (plane === 'z') box(`${name} ${i}`, BUNTING, [lo[0], lo[1], d0], [hi[0], hi[1], d0 + .25], { uv: hem, drop });
    else box(`${name} ${i}`, BUNTING, [d0, lo[1], lo[0]], [d0 + .25, hi[1], hi[0]], { uv: hem, drop });
    y -= h;
  });
};

// ------------------------------------------------------------------------------------------------------------ harbour master
model('harbour_master', () => {
  box('plinth', GMP, [0, 0, 0], [16, 2, 16]);
  box('kick strip', BAND, [2.5, 2, 2.5], [13.5, 2.5, 3], { drop: ['down', 'up', 'south'] });
  // Brass corner pilasters to the cell boundary; the front pair runs 3 px deep, the depth of the front recess.
  for (const [x, z0, z1] of [[0, 0, 3], [13.5, 0, 3], [0, 13.5, 16], [13.5, 13.5, 16]]) box(`pilaster ${x} ${z0}`, PLATE, [x, 2, z0], [x + 2.5, 13.5, z1], { drop: ['down', 'up'] });
  // The enamel walls: 1 px in on the sides and back, 3 px in at the front.
  box('walls', ENAMEL, [1, 2, 3], [15, 13.5, 15], { drop: ['down', 'up'] });
  // The roof: a brass cornice, a rim round the top and the harbour roundel inlaid half a pixel down.
  box('cornice', BAND, [0, 13.5, 0], [16, 15.5, 16], { mat: { up: SIGN }, uv: { up: [0, 0, 16, 16] }, drop: ['down'] });
  box('cornice soffit', BAND, [1, 13.25, 1], [15, 13.5, 15], { drop: ['up'] });
  box('rim north', PLATE, [0, 15.5, 0], [16, 16, 1.5], { drop: ['down'] });
  box('rim south', PLATE, [0, 15.5, 14.5], [16, 16, 16], { drop: ['down'] });
  box('rim west', PLATE, [0, 15.5, 1.5], [1.5, 16, 14.5], { drop: ['down', 'north', 'south'] });
  box('rim east', PLATE, [14.5, 15.5, 1.5], [16, 16, 14.5], { drop: ['down', 'north', 'south'] });
  // Front: the counter apron and ledge, a ledger and a bell push on it, the chart board in its brass frame, a teal name strip.
  box('counter apron', TRIM, [2.5, 2.5, 2], [13.5, 5, 3], { drop: ['south', 'down'], uv: { north: [0, 1, 16, 15] } });
  box('counter ledge', PLATE, [2.5, 5, 0.75], [13.5, 5.75, 3], { drop: ['south'] });
  box('ledge bracket west', BRASS, [3.5, 3.5, 1.25], [4.25, 5, 2], { drop: ['up', 'south'] });
  box('ledge bracket east', BRASS, [11.75, 3.5, 1.25], [12.5, 5, 2], { drop: ['up', 'south'] });
  box('ledger', CREAM, [4.25, 5.75, 1.25], [7, 6.25, 2.75], { drop: ['down'] });
  box('ledger spine', TEAL, [4, 5.75, 1.25], [4.25, 6.35, 2.75], { drop: ['down'] });
  box('bell base', GM, [10.75, 5.75, 1.5], [12.25, 6, 2.5], { drop: ['down'] });
  box('bell push', BRASS, [11.1, 6, 1.75], [11.9, 6.6, 2.25], { drop: ['down'] });
  box('board frame', BAND, [3.25, 6.75, 2.5], [12.75, 12.5, 3], { drop: ['south'] });
  box('chart board', BOARD, [4, 7.5, 2.4], [12, 11.75, 2.5], { drop: ['south', 'up', 'down', 'east', 'west'], uv: { north: [0, 0, 16, 16] } });
  box('name strip', TEAL, [4.5, 12.75, 2.75], [11.5, 13.25, 3], { drop: ['south'] });
  // Side roundels and the back: a grille, a copper conduit and rivets.
  box('roundel east', SIGN, [15, 5.5, 5.25], [15.25, 11, 10.75], { drop: ['west'], uv: { east: [0, 0, 16, 16] } });
  box('roundel west', SIGN, [0.75, 5.5, 5.25], [1, 11, 10.75], { drop: ['east'], uv: { west: [0, 0, 16, 16] } });
  box('grille', GRILLE, [5, 7.5, 15], [10, 11.5, 15.5], { drop: ['north'] });
  box('conduit', COPPER, [11.25, 2, 15], [12.75, 13.25, 16], { drop: ['north', 'down', 'up'] });
  for (const y of [4, 10.5]) box(`conduit clamp ${y}`, BRASS, [11, y, 15], [13, y + 1, 16], { drop: ['north'] });
  for (const x of [3.5, 8.25]) box(`back rivet ${x}`, PLATE, [x, 4, 15], [x + .75, 4.75, 15.25], { drop: ['north'] });
  // Teal bunting under the cornice: a cord and five pennants across the front, four down each side.
  box('cord north', CORD, [2.5, 13, 0.5], [13.5, 13.25, 0.75], { drop: ['east', 'west'] });
  for (const x of [4, 6, 8, 10, 12]) pennant(`pennant north ${x}`, 'z', x, 13, 0.5);
  box('cord east', CORD, [15.25, 13, 2.5], [15.5, 13.25, 13.5], { drop: ['north', 'south'] });
  box('cord west', CORD, [0.5, 13, 2.5], [0.75, 13.25, 13.5], { drop: ['north', 'south'] });
  for (const z of [4, 6.5, 9.5, 12]) { pennant(`pennant east ${z}`, 'x', z, 13, 15.25); pennant(`pennant west ${z}`, 'x', z, 13, 0.5); }
});

// ----------------------------------------------------------------------------------------------------------------- fuel pump
model('fuel_pump', () => {
  box('base', GMP, [2, 0, 2], [14, 1.5, 14]);
  for (const [x, z] of [[2.5, 2.5], [12.5, 2.5], [2.5, 12.5], [12.5, 12.5]]) box(`base bolt ${x} ${z}`, IRON, [x, 1.5, z], [x + 1, 2, z + 1], { drop: ['down'] });
  box('step', BAND, [3.5, 1.5, 4], [12.5, 2.5, 12], { drop: ['down'] });
  // The column: white enamel with a teal girdle near its foot and its head (enamel_trim rows 3-4 and 12-13).
  const trimUV = { north: [0, 2.5, 16, 13.5], south: [0, 2.5, 16, 13.5], east: [2, 2.5, 14, 13.5], west: [2, 2.5, 14, 13.5] };
  box('column', TRIM, [4, 2.5, 5], [12, 10.5, 11], { drop: ['down', 'up'], uv: trimUV });
  box('crown', BAND, [3.5, 10.5, 4.5], [12.5, 11.5, 11.5]);
  box('crown lip', PLATE, [4.5, 11.5, 5.5], [11.5, 12, 10.5], { drop: ['down'] });
  // The globe: a square enamel roundel facing front and back, rounded off by brass cheeks.
  box('globe', SIGN, [6, 12, 7.25], [10, 16, 8.75], { mat: { east: BAND, west: BAND, up: BAND, down: BAND }, uv: { north: [0, 0, 16, 16], south: [0, 0, 16, 16] } });
  box('globe cheek west', BAND, [5.5, 12.5, 7.5], [6, 15.5, 8.5], { drop: ['east'] });
  box('globe cheek east', BAND, [10, 12.5, 7.5], [10.5, 15.5, 8.5], { drop: ['west'] });
  // Front: a dial gauge in a brass bezel over the amber oil sight glass in its frame.
  box('dial bezel', PLATE, [5.75, 6, 4.5], [10.25, 10.25, 5], { drop: ['south'] });
  box('dial', GAUGE, [6.25, 6.5, 4.4], [9.75, 9.75, 4.5], { drop: ['south', 'up', 'down', 'east', 'west'], uv: { north: [0, 0, 16, 16] } });
  box('sight frame', PLATE, [6.5, 2.75, 4.5], [9.5, 5.75, 5], { drop: ['south'] });
  box('sight glass', SIGHT, [7, 3.25, 4.4], [9, 5.25, 4.5], { drop: ['south', 'up', 'down', 'east', 'west'], uv: { north: [2, 0, 14, 16] } });
  // East flank: a brass outlet, the hose down and round to the back, a brass nozzle hanging in its holster.
  box('outlet', BAND, [12, 8, 6.75], [12.75, 9.5, 8.25]);
  box('hose drop', HOSE, [12.75, 3.25, 7], [13.75, 9.25, 8]);
  box('hose foot', HOSE, [12.75, 2.5, 7], [13.75, 3.25, 10.5], { drop: ['up'] });
  box('hose rise', HOSE, [12.75, 3.25, 9.5], [13.75, 5.5, 10.5], { drop: ['down'] });
  box('holster', GM, [12, 8.75, 9.25], [12.75, 9.75, 11]);
  box('nozzle grip', PLATE, [12.75, 6.75, 9.5], [13.75, 9.5, 10.5]);
  box('nozzle spout', BRASS, [13, 5.5, 9.75], [13.5, 6.75, 10.25], { drop: ['up'] });
  box('nozzle trigger', GM, [12.75, 6.25, 9.25], [13.75, 6.75, 9.5], { drop: ['up', 'down'] });
  // West flank: the crank.
  box('crank hub', PLATE, [3.25, 7, 7.25], [4, 8, 8.75], { drop: ['east'] });
  box('crank arm', BAND, [2.75, 7.25, 7.75], [3.25, 10, 8.25], { drop: ['east'] });
  box('crank knob', TEAL, [2.25, 9.5, 7.5], [2.75, 10.5, 8.5]);
  // Back: the copper feed pipe into the deck, its flange and a teal valve wheel.
  box('feed pipe', COPPER, [7, 0, 11], [9, 6, 12.75], { drop: ['north'] });
  box('feed flange', BAND, [6.5, 5, 11], [9.5, 6, 13], { drop: ['north'] });
  box('valve stem', BRASS, [7.75, 3.25, 12.75], [8.25, 3.75, 13.25], { drop: ['north'] });
  box('valve wheel', TEAL, [6.75, 2.5, 13.25], [9.25, 4.5, 13.75]);
});

// ------------------------------------------------------------------------------------------------------------- repair gantry
model('repair_gantry', () => {
  // Riveted skid feet and the lattice legs (harbour/girder's vertical strip, one texel a pixel).
  for (const [x0, x1, side] of [[0.5, 4.5, 'west'], [11.5, 15.5, 'east']]) {
    box(`foot ${side}`, SKID, [x0, 0, 3], [x1, 1.5, 13]);
    for (const z of [3.5, 11.5]) box(`foot bolt ${side} ${z}`, IRON, [x0 + 1.5, 1.5, z], [x0 + 2.5, 2, z + 1], { drop: ['down'] });
  }
  const strip = { north: [0, 0, 4, 10.5], south: [0, 0, 4, 10.5], east: [0, 0, 4, 10.5], west: [0, 0, 4, 10.5] };
  box('leg west', GIRDER, [0.5, 1.5, 6], [4.5, 12, 10], { uv: strip, mat: { up: GM, down: GM }, drop: ['up', 'down'] });
  box('leg east', GIRDER, [11.5, 1.5, 6], [15.5, 12, 10], { uv: strip, mat: { up: GM, down: GM }, drop: ['up', 'down'] });
  // The beam across the top (the girder's horizontal strip) with brass end caps.
  const beam = { north: [0.5, 12, 15.5, 16], south: [0.5, 12, 15.5, 16], up: [0.5, 12, 15.5, 16], down: [0.5, 12, 15.5, 16] };
  box('beam', GIRDER, [0.5, 12, 6], [15.5, 16, 10], { uv: beam, drop: ['east', 'west'] });
  box('beam cap west', PLATE, [0.5, 12, 6], [1, 16, 10], { drop: ['east'] });
  box('beam cap east', PLATE, [15, 12, 6], [15.5, 16, 10], { drop: ['west'] });
  // Knee braces, front and back, at 45 degrees.
  for (const z of [6.25, 9.25]) {
    box(`knee west ${z}`, GM, [3.6, 10.2, z], [6.4, 10.8, z + .5], { rot: { axis: 'z', angle: 45, origin: [5, 10.5, z] } });
    box(`knee east ${z}`, GM, [9.6, 10.2, z], [12.4, 10.8, z + .5], { rot: { axis: 'z', angle: -45, origin: [11, 10.5, z] } });
  }
  // The trolley under the beam, its brass hoist drum, the chain and the teal pulley block with its hook.
  box('trolley', GMP, [6.25, 11, 6.5], [9.75, 12, 9.5], { drop: ['up'] });
  for (const x of [6.5, 8.75]) box(`trolley wheel ${x}`, IRON, [x, 11.5, 6.25], [x + .75, 12, 9.75], { drop: ['up'] });
  box('hoist drum', BAND, [6.75, 9.5, 7], [9.25, 11, 9]);
  box('drum axle', BRASS, [6.5, 10, 7.75], [9.5, 10.5, 8.25]);
  for (let i = 0; i < 4; i++) {
    const y = 9.5 - (i + 1) * .875, wide = i % 2 === 0;
    box(`chain link ${i}`, IRON, wide ? [7.5, y, 7.875] : [7.875, y, 7.5], wide ? [8.5, y + .875, 8.125] : [8.125, y + .875, 8.5], { drop: ['up', 'down'] });
  }
  box('pulley block', TEAL, [6.75, 4.5, 7], [9.25, 6, 9]);
  box('pulley sheave', BRASS, [7.25, 4.75, 6.75], [8.75, 5.75, 9.25], { drop: ['up', 'down'] });
  box('hook shank', PLATE, [7.625, 3.25, 7.625], [8.375, 4.5, 8.375], { drop: ['up'] });
  box('hook bow', PLATE, [7.625, 2.5, 7.625], [9.25, 3.25, 8.375]);
  box('hook tip', PLATE, [8.5, 3.25, 7.625], [9.25, 4, 8.375], { drop: ['down'] });
  // An amber work lamp under the beam by the east leg; a control box with a lever on the west leg.
  box('lamp hood', GM, [10.5, 11.25, 7], [11.5, 12, 9], { drop: ['up'] });
  box('lamp glass', AMBER, [10.625, 10.5, 7.25], [11.375, 11.25, 8.75], { drop: ['up'] });
  box('control box', HATCH, [1, 5, 10], [4, 8.5, 11.5], { drop: ['north'] });
  box('control lever', BRASS, [2.25, 8.5, 10.5], [2.75, 10, 11], { drop: ['down'] });
  box('control knob', TEAL, [2, 10, 10.25], [3, 10.75, 11.25]);
  box('control button', AMBER, [3, 6, 11.5], [3.5, 6.5, 11.75], { drop: ['north'] });
  // Teal bunting on a cord along the beam's front.
  box('cord', CORD, [1, 11.75, 5.5], [15, 12, 5.75], { drop: ['east', 'west'] });
  for (const x of [3, 5.5, 8, 10.5, 13]) pennant(`pennant ${x}`, 'z', x, 11.75, 5.5);
});

// ------------------------------------------------------------------------------------------------------------ harbour beacon
model('harbour_beacon', () => {
  box('plinth', GMP, [2, 0, 2], [14, 1.5, 14]);
  box('ring', BAND, [2.5, 1.5, 2.5], [13.5, 2.5, 13.5], { drop: ['down'] });
  box('pedestal', ENAMEL, [4, 2.5, 4], [12, 7, 12], { drop: ['down', 'up'], uv: { north: [0, 4, 16, 13], south: [0, 4, 16, 13], east: [0, 4, 16, 13], west: [0, 4, 16, 13] } });
  box('roundel north', SIGN, [6, 2.75, 3.9], [10, 6.75, 4], { drop: ['south', 'up', 'down', 'east', 'west'], uv: { north: [0, 0, 16, 16] } });
  box('roundel south', SIGN, [6, 2.75, 12], [10, 6.75, 12.1], { drop: ['north', 'up', 'down', 'east', 'west'], uv: { south: [0, 0, 16, 16] } });
  box('roundel west', SIGN, [3.9, 2.75, 6], [4, 6.75, 10], { drop: ['east', 'up', 'down', 'north', 'south'], uv: { west: [0, 0, 16, 16] } });
  box('roundel east', SIGN, [12, 2.75, 6], [12.1, 6.75, 10], { drop: ['west', 'up', 'down', 'north', 'south'], uv: { east: [0, 0, 16, 16] } });
  box('collar', TEAL, [3.5, 7, 3.5], [12.5, 8, 12.5]);
  box('gallery', PLATE, [3, 8, 3], [13, 8.5, 13]);
  for (const [x, z] of [[3, 3], [12.5, 3], [3, 12.5], [12.5, 12.5]]) box(`rail post ${x} ${z}`, BRASS, [x, 8.5, z], [x + .5, 9.75, z + .5], { drop: ['down'] });
  box('rail north', BAND, [3, 9.75, 3], [13, 10.25, 3.5]);
  box('rail south', BAND, [3, 9.75, 12.5], [13, 10.25, 13]);
  box('rail west', BAND, [3, 9.75, 3.5], [3.5, 10.25, 12.5], { drop: ['north', 'south'] });
  box('rail east', BAND, [12.5, 9.75, 3.5], [13, 10.25, 12.5], { drop: ['north', 'south'] });
  // The lantern: violet Fresnel glass between brass posts, a brass band round its middle.
  box('lamp', LAMP, [5, 8.5, 5], [11, 14.5, 11], { drop: ['down'], uv: { north: [5, 1, 11, 7], south: [5, 1, 11, 7], east: [5, 1, 11, 7], west: [5, 1, 11, 7], up: [5, 5, 11, 11] } });
  for (const [x, z] of [[4.5, 4.5], [10.5, 4.5], [4.5, 10.5], [10.5, 10.5]]) box(`lamp post ${x} ${z}`, BRASS, [x, 8.5, z], [x + 1, 14.5, z + 1], { drop: ['down', 'up'] });
  box('lamp band', BAND, [4.75, 11.25, 4.75], [11.25, 11.75, 11.25], { drop: ['up', 'down'] });
  // The open crown round the lamp's top, four prongs and the amethyst tip the beam rises from.
  box('crown north', PLATE, [4.5, 14.5, 4.5], [11.5, 15.25, 5.5]);
  box('crown south', PLATE, [4.5, 14.5, 10.5], [11.5, 15.25, 11.5]);
  box('crown west', PLATE, [4.5, 14.5, 5.5], [5.5, 15.25, 10.5], { drop: ['north', 'south'] });
  box('crown east', PLATE, [10.5, 14.5, 5.5], [11.5, 15.25, 10.5], { drop: ['north', 'south'] });
  for (const [x, z] of [[4.5, 4.5], [10.5, 4.5], [4.5, 10.5], [10.5, 10.5]]) box(`crown prong ${x} ${z}`, BRASS, [x + .25, 15.25, z + .25], [x + .75, 16, z + .75], { drop: ['down'] });
  box('amethyst tip', CRYSTAL, [7, 14.5, 7], [9, 15.5, 9], { drop: ['down'] });
});

// ----------------------------------------------------------------------------------------------------------- harbour balloon
model('harbour_balloon', () => {
  box('balloon', QUILT, [0, 0, 0], [16, 16, 16]);
});

// ------------------------------------------------------------------------------------------------------------------- checks
const PIECES = [];
const HORIZONTAL = ['harbour_master', 'fuel_pump', 'repair_gantry'];
const PARTICLES = { harbour_master: ENAMEL, fuel_pump: ENAMEL, repair_gantry: GIRDER, harbour_beacon: PLATE, harbour_balloon: QUILT };
const GLOW = [LAMP, CRYSTAL, AMBER];   // lit in the night renders (the beacon gives light 15; the lamps are drawn as world blocks)
const texture = m => `skydock:block/${m}`;
const problems = [], CHECKS = {};
const corners = c => { const out = []; for (const x of [c.from[0], c.to[0]]) for (const y of [c.from[1], c.to[1]]) for (const z of [c.from[2], c.to[2]]) out.push([x, y, z]); return out; };
const turn = ([x, y, z], r) => {
  if (!r) return [x, y, z];
  const a = r.angle * Math.PI / 180, [ox, oy, oz] = r.origin, c = Math.cos(a), s = Math.sin(a);
  const [dx, dy, dz] = [x - ox, y - oy, z - oz];
  if (r.axis === 'z') return [ox + dx * c - dy * s, oy + dx * s + dy * c, z];
  if (r.axis === 'x') return [x, oy + dy * c - dz * s, oz + dy * s + dz * c];
  return [ox + dx * c + dz * s, y, oz - dx * s + dz * c];
};
for (const [id, cs] of Object.entries(models)) {
  const [lo, hi] = SHAPES[id];
  for (const c of cs) {
    for (const p of corners(c).map(q => turn(q, c.rotation))) if (p.some((v, i) => v < lo[i] - 1e-6 || v > hi[i] + 1e-6)) { problems.push(`${id} ${c.name} leaves its shape box at ${p.map(round)}`); break; }
    if ([...c.from, ...c.to].some(v => v < -16 || v > 32)) problems.push(`${id} ${c.name} leaves Minecraft's -16..32`);
    if (c.from.some((v, i) => v > c.to[i])) problems.push(`${id} ${c.name} is inverted`);
    if (c.rotation && ![-45, -22.5, 0, 22.5, 45].includes(c.rotation.angle)) problems.push(`${id} ${c.name} has an unsupported rotation`);
    for (const [d, f] of Object.entries(c.faces)) {
      if (f.uv.some(v => v < 0 || v > 16)) problems.push(`${id} ${c.name} ${d} UV outside 0..16`);
      if (f.tintindex !== undefined) problems.push(`${id} ${c.name} ${d} is tinted`);
    }
  }
}
// Full cubes: looking straight at each of the six cell faces, every point (sampled every 1/8 px) meets a face of the model
// turned that way, on the boundary or at the back of a closed recess, so the occluding block never shows a hole into a culled
// neighbour. The recesses' walls are the sides of the boxes round them.
for (const id of FULL) {
  const planes = { north: 2, south: 2, west: 0, east: 0, down: 1, up: 1 };
  for (const [d, axis] of Object.entries(planes)) {
    const [a, b] = [0, 1, 2].filter(i => i !== axis), quads = models[id].filter(c => c.faces[d] && !c.rotation);
    let holes = 0;
    for (let u = 1 / 16; u < 16; u += 1 / 8) for (let v = 1 / 16; v < 16; v += 1 / 8)
      if (!quads.some(c => c.from[a] <= u && u <= c.to[a] && c.from[b] <= v && v <= c.to[b])) holes++;
    if (holes) problems.push(`${id} leaves ${holes} samples of its ${d} face uncovered`);
  }
}
// The beacon: nothing above the lamp's crown inside the beam's footprint except the amethyst tip below the top.
for (const c of models.harbour_beacon) {
  const dx = Math.max(c.from[0] - BEAM.centre[0], 0, BEAM.centre[0] - c.to[0]), dz = Math.max(c.from[2] - BEAM.centre[1], 0, BEAM.centre[1] - c.to[2]);
  const inBeam = Math.hypot(dx, dz) < BEAM.radius;
  if (inBeam && c.to[1] > 15.5 && c.from[1] >= 8.5 && c.name !== 'lamp') problems.push(`harbour_beacon ${c.name} stands in the beam`);
}
// The working faces face north: the master's chart board, the pump's dial and sight glass have a north face and nothing in front.
for (const [id, name] of [['harbour_master', 'chart board'], ['fuel_pump', 'dial'], ['fuel_pump', 'sight glass']]) {
  const face = models[id].find(c => c.name === name);
  if (!face?.faces.north) problems.push(`${id} ${name} has no north face`);
  for (const c of models[id]) if (c !== face && c.from[2] < face.from[2] && c.from[0] < face.to[0] && c.to[0] > face.from[0] && c.from[1] < face.to[1] && c.to[1] > face.from[1]
      && !c.name.startsWith('pennant') && !c.name.startsWith('cord')) problems.push(`${id} ${c.name} covers the ${name}`);
}
CHECKS.faces = Object.fromEntries(Object.entries(models).map(([id, cs]) => [id, cs.reduce((n, c) => n + Object.keys(c.faces).length, 0)]));
CHECKS.boxes = Object.fromEntries(Object.entries(models).map(([id, cs]) => [id, cs.length]));
CHECKS.materials = [...new Set(Object.values(models).flatMap(cs => cs.flatMap(c => Object.values(c.faces).map(f => f.texture))))].sort();
CHECKS.clearTexels = [];   // harbour.py asserts every tile opaque; the reused tiles are opaque too (checked by the art run)
if (problems.length) throw new Error(problems.join('\n'));

export default models;
export { models, PIECES, HORIZONTAL, PARTICLES, GLOW, CHECKS, SHAPES, texture };
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify({ models, PIECES, HORIZONTAL, PARTICLES, GLOW, CHECKS, SHAPES }));
