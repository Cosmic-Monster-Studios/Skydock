/**
 * Deck-gun geometry: the Aether Cannon (static mount and breech), its barrel piece and the barrel's glow piece, and the four
 * Armour Plate dent states. Units are model pixels (16 per block); only axis-aligned boxes, and every UV inside 0..16.
 *
 * A material is a texture file under textures/block/: engine/<tile> reuses the engine tiles, gun/<tile> is one of the six deck-gun
 * tiles (armour_plate_dent0 to _dent3, aether_barrel_glow, aether_barrel_glass_off), 16 x 16, ramp-indexed like the engine tiles.
 * Each box carries its faces: the Minecraft default UV of its from/to unless a face says otherwise, faces with no area or listed
 * in drop left out, and a cullface on every face that lies on the cell boundary (none on the pieces, which a renderer draws).
 *
 * Aether Cannon, authored facing north (the barrel points along -z; the blockstate turns east 90, south 180, west 270). The pivot
 * of the barrel is (8, 9, 8). Inside the block's shape box(1, 0, 1, 15, 12, 15).
 * - aether_cannon, the static mount: a gunmetal_plate sole with four bolts; a brass turntable (brass_band) with a bead and four
 *   index marks; an octagonal gunmetal pedestal with four gussets and a brass collar; a gunmetal saddle; two yoke cheeks, stepped
 *   at the top, with brass trunnion caps and pins on the pivot line; the brass ball mantlet the barrel leaves through, centred
 *   1 px behind the pivot, on a short foot; behind it the brass breech block with a brass band, a gunmetal back plate and a cross handle with
 *   a brass hub and knobs, on a gunmetal cradle; and the gunmetal charge box on the east (hopper) side with an iron lid, a brass
 *   latch and a grille chute into the breech.
 * - aether_cannon_barrel, the piece the renderer turns about the pivot by the aim (yaw, then pitch) and pulls back 3.2 px on firing:
 *   a 3 x 3 violet glass tube (gun/aether_barrel_glass_off, world-lit) from inside the mantlet to the muzzle, two brass hoops,
 *   a 4 x 4 brass muzzle ring round a recessed glass bore disc, and the charge sight on top of the mantlet (a brass socket and a
 *   violet glass bead). Envelope: every barrel vertex, at rest and pulled back by the 3.2 px recoil, lies within 7 px of the
 *   pivot (8, 9, 8) (checked below). Any aim in the arc (yaw +-45, pitch -20 to +35) then keeps the barrel within 1-15 px across
 *   and 2-16 px up, inside the cell (checked below), and no part of it outside the mantlet enters the mount (checked below).
 * - aether_cannon_barrel_glow, drawn full-bright with the barrel's transform only while the cannon holds charges: the tube's four
 *   long sides, the bore disc's face and the sight bead, each the barrel's box grown by 0.05 px, in gun/aether_barrel_glow. Every
 *   glow box lies inside the barrel's bounds grown by 0.05 px (checked below).
 *
 * Armour Plate: armour_plate_dent0 to _dent3 are full occluding cubes, one dent tile on all six faces (the dents are relief in the
 * texture, so the outer faces stay whole and culled neighbours never show through).
 */
const round = n => Math.round(n * 100000) / 100000;
const DIRS = ['north', 'south', 'east', 'west', 'up', 'down'];
const UV = (f, t) => ({
  north: [16 - t[0], 16 - t[1], 16 - f[0], 16 - f[1]], south: [f[0], 16 - t[1], t[0], 16 - f[1]],
  east: [16 - t[2], 16 - t[1], 16 - f[2], 16 - f[1]], west: [f[2], 16 - t[1], t[2], 16 - f[1]],
  up: [f[0], f[2], t[0], t[2]], down: [f[0], 16 - t[2], t[0], 16 - f[2]],
});
const AXIS = { north: 2, south: 2, east: 0, west: 0, up: 1, down: 1 };
const FULL = [0, 0, 16, 16];
const PIVOT = [8, 9, 8], REACH = 7, RECOIL = 3.2, GROW = .05;
const ARC = { yaw: 45, down: -20, up: 35 };
const MANTLET = { centre: [8, 9, 9], r: 2.5 };

const models = {};
let parts = [], piece = false;
/** extra: uv {dir: [u0, v0, u1, v1]} overrides, drop [dirs], tag (a check label: the barrel may pass inside 'mantlet' boxes, and
 * inside 'housing' boxes while it is pulled back by the recoil, where the breech block hides it). */
const box = (name, material, from, to, extra = {}) => {
  const f = from.map(round), t = to.map(round), uv = UV(f, t), faces = {};
  for (const d of DIRS) {
    if (extra.drop?.includes(d)) continue;
    const a = AXIS[d], others = [0, 1, 2].filter(i => i !== a);
    if (others.some(i => t[i] - f[i] <= 0)) continue;   // a face with no area
    const face = { uv: (extra.uv?.[d] ?? uv[d]).map(round), texture: material };
    const onBoundary = { north: f[2] === 0, south: t[2] === 16, west: f[0] === 0, east: t[0] === 16, down: f[1] === 0, up: t[1] === 16 }[d];
    if (!piece && onBoundary) face.cullface = d;
    faces[d] = face;
  }
  parts.push({ name, material, from: f, to: t, ...(extra.tag ? { tag: extra.tag } : {}), faces });
};
const model = (id, fn, isPiece = false) => { parts = []; piece = isPiece; fn(); models[id] = parts; };

// A stepped octagon of five strips across one axis (as parts-lights' oct). The local frame is (u, v, d): 'y' maps to (x, z, y).
const toXYZ = (axis, [u, v, d]) => axis === 'z' ? [u, v, d] : axis === 'y' ? [u, d, v] : [d, v, u];
const local = (name, material, axis, a, b, extra) => {
  const p = toXYZ(axis, a), r = toXYZ(axis, b);
  box(name, material, [0, 1, 2].map(i => Math.min(p[i], r[i])), [0, 1, 2].map(i => Math.max(p[i], r[i])), extra);
};
const CUTS = [[-1, -.75, .6], [-.75, -.45, .85], [-.45, .45, 1], [.45, .75, .85], [.75, 1, .6]];
const oct = (name, material, axis, [cu, cv], r, d0, d1, extra) =>
  CUTS.forEach(([a, b, w], i) => local(`${name} ${i + 1}`, material, axis, [cu - r * w, cv + r * a, d0], [cu + r * w, cv + r * b, d1], extra));

const E = t => `engine/${t}`, G = t => `gun/${t}`;
const BRASS = E('brass'), BAND = E('brass_band'), PLATE = E('brass_plate'), GM = E('gunmetal'), GMP = E('gunmetal_plate');
const IRON = E('iron_plate'), GRILLE = E('gunmetal_grille'), LIP = E('blued_lip');
const GLASS = G('aether_barrel_glass_off'), GLOW = G('aether_barrel_glow');

// ------------------------------------------------------------------------------------------------------------ the mount
model('aether_cannon', () => {
  // Sole and its four corner bolts.
  box('sole', GMP, [1, 0, 1], [15, 1.5, 15]);
  for (const [x, z] of [[1.75, 1.75], [13.25, 1.75], [1.75, 13.25], [13.25, 13.25]]) box(`sole bolt ${x} ${z}`, IRON, [x, 1.5, z], [x + 1, 2, z + 1], { drop: ['down'] });
  // Turntable, its bead and four index marks on the rim (the front one longer).
  oct('turntable', BAND, 'y', [8, 8], 5.5, 1.5, 2.5, { drop: ['down'] });
  oct('turntable bead', PLATE, 'y', [8, 8], 4.5, 2.5, 2.75, { drop: ['down'] });
  box('index mark front', GM, [7.75, 1.75, 2.35], [8.25, 2.6, 3.25], { drop: ['down'] });
  box('index mark rear', GM, [7.75, 1.75, 13], [8.25, 2.6, 13.65], { drop: ['down'] });
  box('index mark west', GM, [2.35, 1.75, 7.75], [3, 2.6, 8.25], { drop: ['down'] });
  box('index mark east', GM, [13, 1.75, 7.75], [13.65, 2.6, 8.25], { drop: ['down'] });
  // Pedestal, gussets and collar.
  oct('pedestal', GM, 'y', [8, 8], 2.75, 2.75, 5, { drop: ['down', 'up'] });
  box('gusset north', GMP, [7.5, 2.75, 4.25], [8.5, 4.25, 5.5], { drop: ['down'] });
  box('gusset south', GMP, [7.5, 2.75, 10.5], [8.5, 4.25, 11.75], { drop: ['down'] });
  box('gusset west', GMP, [4.25, 2.75, 7.5], [5.5, 4.25, 8.5], { drop: ['down'] });
  box('gusset east', GMP, [10.5, 2.75, 7.5], [11.75, 4.25, 8.5], { drop: ['down'] });
  oct('collar', BRASS, 'y', [8, 8], 3.25, 5, 5.5);
  // Saddle between the cheeks, under the mantlet.
  box('saddle', GMP, [3.75, 5.5, 8], [12.25, 6, 10.5]);
  // Yoke cheeks, stepped at the top, with trunnion caps and pins on the pivot line.
  for (const [x0, x1, side] of [[2.5, 3.75, 'west'], [12.25, 13.5, 'east']]) {
    box(`cheek ${side}`, GMP, [x0, 5.5, 6.5], [x1, 10.25, 10.5]);
    box(`cheek ${side} crown`, GMP, [x0, 10.25, 7], [x1, 11, 10], { drop: ['down'] });
    box(`cheek ${side} crown cap`, GM, [x0, 11, 7.5], [x1, 11.5, 9.5], { drop: ['down'] });
    const out = side === 'west' ? [1.5, 2.5] : [13.5, 14.5], pin = side === 'west' ? [3.75, 4.25] : [11.75, 12.25];
    oct(`trunnion cap ${side}`, BRASS, 'x', [8, 9], 1.5, out[0], out[1]);
    box(`trunnion boss ${side}`, LIP, [side === 'west' ? 1.25 : 14.5, 8.5, 7.5], [side === 'west' ? 1.5 : 14.75, 9.5, 8.5]);
    box(`trunnion pin ${side}`, PLATE, [pin[0], 8.25, 7.25], [pin[1], 9.75, 8.75], { drop: [side === 'west' ? 'east' : 'west'] });
  }
  // The ball mantlet: three stepped octagonal drums along z, wide and short to narrow and long, so it reads round from every side.
  const [mx, my, mz] = MANTLET.centre, r = MANTLET.r;
  for (const [k, rr, dd] of [[1, 1, .55], [2, .8, .82], [3, .5, 1]]) oct(`mantlet ${k}`, BRASS, 'z', [mx, my], r * rr, mz - r * dd, mz + r * dd, { tag: 'mantlet' });
  box('mantlet foot', GM, [7, 6, 8], [9, my - r, 10.5], { tag: 'mantlet', drop: ['down'] });
  // Breech block, band, back plate and cross handle, on a cradle.
  box('breech cradle', GM, [6.5, 5.5, 10.5], [9.5, 7, 13.25], { drop: ['down'], tag: 'housing' });
  box('breech block', BRASS, [6, 7, 10.5], [10, 11, 13.75], { drop: ['north'], tag: 'housing' });
  box('breech band', BAND, [5.5, 6.75, 11.25], [10.5, 11.25, 12.25], { tag: 'housing' });
  box('breech back plate', GM, [6.5, 7.5, 13.75], [9.5, 10.5, 14.25], { drop: ['north'] });
  box('handle upright', GM, [7.5, 6.5, 14.25], [8.5, 11.5, 14.75], { drop: ['north'] });
  box('handle bar', GM, [5.5, 8.5, 14.25], [10.5, 9.5, 14.75], { drop: ['north'] });
  box('handle hub', BRASS, [7, 8, 14.75], [9, 10, 15], { drop: ['north'] });
  for (const [x, y] of [[5.25, 8.25], [10.25, 8.25]]) box(`handle knob ${x}`, PLATE, [x, y, 14.15], [x + .5, y + 1.5, 14.85]);
  for (const y of [6.25, 11.25]) box(`handle knob ${y}`, PLATE, [7.25, y, 14.15], [8.75, y + .5, 14.85]);
  // Charge box on the east (hopper) side, its lid, latch and the chute into the breech.
  box('charge box', GMP, [11.25, 1.5, 11], [14.5, 5.5, 14.5], { drop: ['down'] });
  box('charge box lid', IRON, [11, 5.5, 10.75], [14.75, 6, 14.75]);
  box('charge box latch', BRASS, [14.5, 3.75, 12], [14.85, 4.75, 13.5], { drop: ['west'] });
  box('charge box band', BAND, [11.25, 2.25, 10.85], [14.5, 2.75, 11], { drop: ['south'] });
  box('charge chute', GRILLE, [10, 6, 11.75], [11.25, 7.25, 13.25]);
});

// ----------------------------------------------------------------------------------------------------------- the barrel
// Authored at rest along -z from the pivot; the tube's rear end sits inside the mantlet, so its back face goes.
const TUBE = [[6.5, 7.5, 2.5], [9.5, 10.5, 7.25]], BORE = [[7, 8, 2], [9, 10, 2.1]], BEAD = [[7.5, 12.25, 7.25], [8.5, 13, 8.75]];
model('aether_cannon_barrel', () => {
  box('tube', GLASS, ...TUBE, { drop: ['south', 'north'] });
  for (const [i, z] of [[1, 3.1], [2, 4.6]]) box(`hoop ${i}`, BAND, [6.2, 7.2, z], [9.8, 10.8, z + .6]);
  // The muzzle ring: four bars round the 2 x 2 bore, and the bore disc recessed 0.35 px.
  const z0 = 1.65, z1 = 2.5;
  box('muzzle top', BRASS, [6, 10, z0], [10, 11, z1]); box('muzzle bottom', BRASS, [6, 7, z0], [10, 8, z1]);
  box('muzzle west', BRASS, [6, 8, z0], [7, 10, z1], { drop: ['up', 'down'] }); box('muzzle east', BRASS, [9, 8, z0], [10, 10, z1], { drop: ['up', 'down'] });
  box('muzzle lip', LIP, [6.25, 7.25, 2.5], [9.75, 10.75, 2.6], { drop: ['north'] });
  box('bore', GLASS, ...BORE, { drop: ['south'], uv: { north: [4, 4, 12, 12] } });
  // The charge sight rides on top of the mantlet, over the pivot.
  box('sight socket', BRASS, [7.25, 11.4, 7.25], [8.75, 12.25, 8.75], { drop: ['down'] });
  box('sight bead', GLASS, ...BEAD, { drop: ['down'] });
}, true);
const grow = ([f, t]) => [f.map(v => v - GROW), t.map(v => v + GROW)];
model('aether_cannon_barrel_glow', () => {
  box('tube glow', GLOW, ...grow(TUBE), { drop: ['south', 'north'] });
  box('bore glow', GLOW, ...grow(BORE), { drop: ['south', 'east', 'west', 'up', 'down'], uv: { north: [4, 4, 12, 12] } });
  box('sight glow', GLOW, ...grow(BEAD), { drop: ['down'] });
}, true);

// ------------------------------------------------------------------------------------------------------------- armour plate
for (let n = 0; n <= 3; n++) model(`armour_plate_dent${n}`, () =>
  box('plate', G(`armour_plate_dent${n}`), [0, 0, 0], [16, 16, 16], { uv: Object.fromEntries(DIRS.map(d => [d, FULL])) }));

// ---------------------------------------------------------------------------------------------------------------- checks
const PIECES = ['aether_cannon_barrel', 'aether_cannon_barrel_glow'];
const PARTICLES = {
  aether_cannon: BRASS, aether_cannon_barrel: BRASS, aether_cannon_barrel_glow: GLOW,
  ...Object.fromEntries([0, 1, 2, 3].map(n => [`armour_plate_dent${n}`, G(`armour_plate_dent${n}`)])),
};
const texture = m => `skydock:block/${m}`;
const problems = [], CHECKS = {};
const corners = c => { const out = []; for (const x of [c.from[0], c.to[0]]) for (const y of [c.from[1], c.to[1]]) for (const z of [c.from[2], c.to[2]]) out.push([x, y, z]); return out; };
for (const [id, cs] of Object.entries(models)) for (const c of cs) {
  if ([...c.from, ...c.to].some(v => v < 0 || v > 16)) problems.push(`${id} ${c.name} leaves the cell`);
  for (const [d, f] of Object.entries(c.faces)) if (f.uv.some(v => v < 0 || v > 16)) problems.push(`${id} ${c.name} ${d} UV outside 0..16`);
}
for (const c of models.aether_cannon) if (c.from[0] < 1 || c.from[2] < 1 || c.to[0] > 15 || c.to[2] > 15 || c.to[1] > 12) problems.push(`aether_cannon ${c.name} leaves the shape box`);
// The envelope: every barrel and glow corner within 7 px of the pivot, at rest and pulled back by the recoil (+z).
let reach = 0;
for (const id of PIECES) for (const c of models[id]) for (const [x, y, z] of corners(c)) for (const back of [0, RECOIL]) {
  const d = Math.hypot(x - PIVOT[0], y - PIVOT[1], z + back - PIVOT[2]);
  reach = Math.max(reach, d);
  if (d > REACH + 1e-9) problems.push(`${id} ${c.name} corner ${[x, y, z + back]} is ${d.toFixed(2)} px from the pivot`);
}
CHECKS.barrelReach = round(reach);
// The glow piece lies inside the barrel's bounds grown by 0.05 px.
{
  const lo = [0, 1, 2].map(i => Math.min(...models.aether_cannon_barrel.map(c => c.from[i])) - GROW);
  const hi = [0, 1, 2].map(i => Math.max(...models.aether_cannon_barrel.map(c => c.to[i])) + GROW);
  for (const c of models.aether_cannon_barrel_glow) if ([0, 1, 2].some(i => c.from[i] < lo[i] - 1e-9 || c.to[i] > hi[i] + 1e-9)) problems.push(`aether_cannon_barrel_glow ${c.name} leaves the barrel's bounds`);
}
// Sweep: every 0.25 px through each barrel box, at every 5 degrees of the arc, at rest and recoiled. A point must stay inside the
// cell and, outside the mantlet sphere, must not enter a mount box (when recoiled, the breech housing excepted). Yaw turns -x towards -z for positive angles; pitch lifts the
// muzzle for positive angles; the barrel pitches first, then yaws (its own frame), after the recoil.
{
  const pts = [];
  for (const c of models.aether_cannon_barrel) {
    const n = [0, 1, 2].map(i => Math.max(1, Math.ceil((c.to[i] - c.from[i]) / .25)));
    for (let i = 0; i <= n[0]; i++) for (let j = 0; j <= n[1]; j++) for (let k = 0; k <= n[2]; k++)
      pts.push([c.from[0] + (c.to[0] - c.from[0]) * i / n[0], c.from[1] + (c.to[1] - c.from[1]) * j / n[1], c.from[2] + (c.to[2] - c.from[2]) * k / n[2], c.name]);
  }
  const eps = 1e-6, seen = new Set();
  const span = [[16, -16], [16, -16], [16, -16]];
  for (let yaw = -ARC.yaw; yaw <= ARC.yaw; yaw += 5) for (let pitch = ARC.down; pitch <= ARC.up; pitch += 5) for (const back of [0, RECOIL]) {
    const p = pitch * Math.PI / 180, w = yaw * Math.PI / 180;
    for (const [x0, y0, z0, name] of pts) {
      const dy = y0 - PIVOT[1], dz = z0 + back - PIVOT[2];
      const y = PIVOT[1] + dy * Math.cos(p) - dz * Math.sin(p), zp = dy * Math.sin(p) + dz * Math.cos(p), dx = x0 - PIVOT[0];
      const x = PIVOT[0] + dx * Math.cos(w) + zp * Math.sin(w), z = PIVOT[2] - dx * Math.sin(w) + zp * Math.cos(w);
      [x, y, z].forEach((v, i) => { span[i][0] = Math.min(span[i][0], v); span[i][1] = Math.max(span[i][1], v); });
      if (Math.hypot(x - MANTLET.centre[0], y - MANTLET.centre[1], z - MANTLET.centre[2]) < MANTLET.r) continue;
      const hit = models.aether_cannon.filter(b => b.tag !== 'mantlet' && !(back && b.tag === 'housing')).find(b => x > b.from[0] + eps && x < b.to[0] - eps && y > b.from[1] + eps && y < b.to[1] - eps && z > b.from[2] + eps && z < b.to[2] - eps);
      if (hit && !seen.has(name + hit.name)) { seen.add(name + hit.name); problems.push(`aether_cannon_barrel ${name} enters ${hit.name} at yaw ${yaw}, pitch ${pitch}${back ? ', recoiled' : ''}`); }
    }
  }
  CHECKS.sweep = { x: span[0].map(round), y: span[1].map(round), z: span[2].map(round) };
  if (span.some(([a, b]) => a < -eps || b > 16 + eps)) problems.push(`the barrel's sweep leaves the cell: ${JSON.stringify(CHECKS.sweep)}`);
}
CHECKS.faces = Object.fromEntries(Object.entries(models).map(([id, cs]) => [id, cs.reduce((n, c) => n + Object.keys(c.faces).length, 0)]));
if (problems.length) throw new Error(problems.join('\n'));

export default models;
export { models, PIECES, PARTICLES, CHECKS, PIVOT, texture };
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify({ models, PIECES, PARTICLES, CHECKS }));
