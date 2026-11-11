/**
 * Ring-gate race geometry: the Start Gate, the Ring Gate and the ring segment piece. Units are model pixels (16 per block);
 * axis-aligned boxes plus the two 22.5 degree crystal shards on the ring gate; every UV inside 0..16.
 *
 * A material is a texture file under textures/block/: engine/<tile> reuses the engine tiles, race/<tile> is one of the five race
 * tiles (chequer, ring_lamp, scoreboard, copper_coil, copper_plate; 16 x 16, ramp-indexed like the engine tiles). Each box carries
 * its faces: the Minecraft default UV of its from/to (moved or squeezed into 0..16 where the box is longer than a block), faces
 * with no area or listed in drop left out, and a cullface on every face that lies on the cell boundary (none on the piece).
 *
 * Both gates are authored facing north (the blockstate turns east 90, south 180, west 270). A gate's ring faces FACING: racers fly
 * through it towards -z, so they approach from +z, and everything a racer should read (the scoreboard face) looks south (+z).
 * - ring_gate, a slim pylon inside box(4, 0, 4, 12, 16, 12): a gunmetal foot plate with four bolts and a brass chevron on its front
 *   ledge pointing the way through; a stepped brass drum; a gunmetal column with brass collars and two copper coils; a brass
 *   cradle with four prongs holding an amethyst emitter crystal and two shards leaning out at 22.5 degrees. The ring itself floats
 *   above it (its lowest point is 1.5 blocks up) and is drawn by GateRenderer from ring_gate_segment pieces.
 * - start_gate, a plinth inside box(1, 0, 1, 15, 16, 15): a gunmetal skirt; a chequered plinth (race/chequer, 2 px checks) with a
 *   brass top rim and brass corner posts with copper caps; at its back a brass-framed scoreboard on two copper-wound stays, its
 *   race/scoreboard face looking south, a brass pediment and an amethyst crest on top. The BER writes the course name and the
 *   record on that face: SCOREBOARD_FACE below (the plane and rectangle in model pixels, authored facing north).
 * - ring_gate_segment, the piece GateRenderer draws round the ring: one hoop link in its own frame, +x along the ring (tangent),
 *   +y outward from the ring's centre (radial), +z along FACING. Its centre line is y 8, z 8 and it is 24 px (1.5 blocks) long,
 *   x -4..20 centred on x 8; the renderer scales x by (2 pi r / segments(r)) / 1.5 (0.97 to 1.05) so neighbouring copper collars
 *   meet. The north and south faces of the lamp (race/ring_lamp, greyscale) carry tintindex 0: the renderer passes the channel
 *   colour (GateRenderer.tint) as the tint, everything else is brass and copper and keeps its own colour.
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

export const SCOREBOARD_FACE = { plane: 'z', z: 6.55, from: [2.25, 8.75], to: [13.75, 14.75], faces: 'south' };
export const SEGMENT = { length: 24, centre: [8, 8, 8], tangent: 'x', radial: 'y', normal: 'z' };
const SHAPES = { ring_gate: [[4, 0, 4], [12, 16, 12]], start_gate: [[1, 0, 1], [15, 16, 15]], ring_gate_segment: [[-4, 4, 4], [20, 12, 12]] };

const models = {};
let parts = [], piece = false;
/** extra: uv {dir: [u0, v0, u1, v1]} overrides, drop [dirs], tint [dirs] (tintindex 0), rot {axis, angle, origin}. */
const box = (name, material, from, to, extra = {}) => {
  const f = from.map(round), t = to.map(round), uv = UV(f, t), faces = {};
  for (const d of DIRS) {
    if (extra.drop?.includes(d)) continue;
    const a = AXIS[d], others = [0, 1, 2].filter(i => i !== a);
    if (others.some(i => t[i] - f[i] <= 0)) continue;   // a face with no area
    const face = { uv: fitUV(extra.uv?.[d] ?? uv[d]).map(round), texture: material };
    if (extra.tint?.includes(d)) face.tintindex = 0;
    const onBoundary = { north: f[2] === 0, south: t[2] === 16, west: f[0] === 0, east: t[0] === 16, down: f[1] === 0, up: t[1] === 16 }[d];
    if (!piece && onBoundary && !extra.rot) face.cullface = d;
    faces[d] = face;
  }
  parts.push({ name, material, from: f, to: t, ...(extra.rot ? { rotation: extra.rot } : {}), faces });
};
const model = (id, fn, isPiece = false) => { parts = []; piece = isPiece; fn(); models[id] = parts; };

const E = t => `engine/${t}`, R = t => `race/${t}`;
const BRASS = E('brass'), BAND = E('brass_band'), PLATE = E('brass_plate'), GM = E('gunmetal'), GMP = E('gunmetal_plate');
const IRON = E('iron_plate'), CRYSTAL = E('violet_crystal');
const CHEQUER = R('chequer'), LAMP = R('ring_lamp'), BOARD = R('scoreboard'), COIL = R('copper_coil'), COPPER = R('copper_plate');

// ---------------------------------------------------------------------------------------------------------------- ring gate
model('ring_gate', () => {
  box('foot plate', GMP, [4, 0, 4], [12, 1.5, 12]);
  for (const [x, z] of [[4.5, 4.5], [10.5, 4.5], [4.5, 10.5], [10.5, 10.5]]) box(`foot bolt ${x} ${z}`, IRON, [x, 1.5, z], [x + 1, 2, z + 1], { drop: ['down'] });
  // The chevron on the front ledge points north, the way a racer flies through the ring.
  box('chevron tip', PLATE, [7.5, 1.5, 4.25], [8.5, 2, 5], { drop: ['down'] });
  box('chevron arm west', PLATE, [6.5, 1.5, 5], [7.5, 2, 5.5], { drop: ['down'] });
  box('chevron arm east', PLATE, [8.5, 1.5, 5], [9.5, 2, 5.5], { drop: ['down'] });
  box('drum', BAND, [5.5, 1.5, 5.5], [10.5, 3, 10.5], { drop: ['down'] });
  box('drum cap', PLATE, [6, 3, 6], [10, 3.5, 10], { drop: ['down'] });
  box('column', GM, [6.75, 3.5, 6.75], [9.25, 13, 9.25], { drop: ['down', 'up'] });
  box('collar low', BAND, [6.25, 3.5, 6.25], [9.75, 5, 9.75], { drop: ['down'] });
  box('coil low', COIL, [6.4, 6, 6.4], [9.6, 7.5, 9.6]);
  box('coil high', COIL, [6.4, 8.5, 6.4], [9.6, 10, 9.6]);
  box('collar high', BAND, [6.25, 11.25, 6.25], [9.75, 12.5, 9.75]);
  box('cradle plate', PLATE, [5.5, 12.5, 5.5], [10.5, 13.25, 10.5]);
  for (const [x, z] of [[5.5, 5.5], [9.5, 5.5], [5.5, 9.5], [9.5, 9.5]]) box(`cradle prong ${x} ${z}`, BRASS, [x, 13.25, z], [x + 1, 15, z + 1], { drop: ['down'] });
  box('copper seat', COPPER, [6.75, 13.25, 6.75], [9.25, 13.75, 9.25], { drop: ['down'] });
  box('emitter crystal', CRYSTAL, [7.1, 13.75, 7.1], [8.9, 16, 8.9], { drop: ['down'] });
  box('shard west', CRYSTAL, [6.25, 13.75, 7.5], [7.25, 15.25, 8.5], { drop: ['down'], rot: { axis: 'z', angle: 22.5, origin: [7, 13.75, 8] } });
  box('shard east', CRYSTAL, [8.75, 13.75, 7.5], [9.75, 15.25, 8.5], { drop: ['down'], rot: { axis: 'z', angle: -22.5, origin: [9, 13.75, 8] } });
});

// --------------------------------------------------------------------------------------------------------------- start gate
model('start_gate', () => {
  box('skirt', GMP, [1, 0, 1], [15, 1, 15]);
  box('plinth', CHEQUER, [1.5, 1, 1.5], [14.5, 5, 14.5], { drop: ['down'] });
  // Brass top rim round the chequer (the chequer shows inside it) and brass corner posts with copper caps.
  box('rim north', BAND, [1.25, 5, 1.25], [14.75, 5.5, 2]);
  box('rim south', BAND, [1.25, 5, 14], [14.75, 5.5, 14.75]);
  box('rim west', BAND, [1.25, 5, 2], [2, 5.5, 14], { drop: ['north', 'south'] });
  box('rim east', BAND, [14, 5, 2], [14.75, 5.5, 14], { drop: ['north', 'south'] });
  for (const [x, z] of [[1, 1], [13.5, 1], [1, 13.5], [13.5, 13.5]]) {
    box(`post ${x} ${z}`, PLATE, [x, 1, z], [x + 1.5, 5.75, z + 1.5], { drop: ['down'] });
    box(`post cap ${x} ${z}`, COPPER, [x + .25, 5.75, z + .25], [x + 1.25, 6.25, z + 1.25], { drop: ['down'] });
  }
  box('kick plate', COPPER, [5, 1.75, 14.5], [11, 3.75, 14.75], { drop: ['north'] });
  // Scoreboard stays (copper-wound) from the plinth top to the board.
  for (const x of [3.25, 11.75]) {
    box(`stay ${x}`, GM, [x, 5.5, 4.75], [x + 1, 8.25, 5.75], { drop: ['down', 'up'] });
    box(`stay coil ${x}`, COIL, [x - .2, 6, 4.55], [x + 1.2, 7.5, 5.95]);
  }
  // The board: a gunmetal body, a brass frame on its south face, the scoreboard face recessed inside the frame.
  box('board body', GMP, [1.5, 8, 4.25], [14.5, 15.5, 6.25]);
  box('frame top', BAND, [1.5, 14.75, 6.25], [14.5, 15.5, 6.75], { drop: ['north'] });
  box('frame bottom', BAND, [1.5, 8, 6.25], [14.5, 8.75, 6.75], { drop: ['north'] });
  box('frame west', BAND, [1.5, 8.75, 6.25], [2.25, 14.75, 6.75], { drop: ['north', 'up', 'down'] });
  box('frame east', BAND, [13.75, 8.75, 6.25], [14.5, 14.75, 6.75], { drop: ['north', 'up', 'down'] });
  box('board face', BOARD, [2.25, 8.75, 6.25], [13.75, 14.75, 6.5], { drop: ['north', 'up', 'down', 'east', 'west'], uv: { south: [0, 0, 16, 16] } });
  for (const x of [2, 13.5]) for (const y of [9.75, 13.25]) box(`back rivet ${x} ${y}`, PLATE, [x, y, 3.95], [x + .5, y + .5, 4.25], { drop: ['south'] });
  // Pediment and crest.
  box('pediment', PLATE, [5, 15.5, 4.5], [11, 16, 6.5], { drop: ['down'] });
  box('finial west', COPPER, [1.75, 15.5, 4.75], [2.75, 16, 5.75], { drop: ['down'] });
  box('finial east', COPPER, [13.25, 15.5, 4.75], [14.25, 16, 5.75], { drop: ['down'] });
  box('crest', CRYSTAL, [7.25, 15.5, 6.5], [8.75, 16, 7], { drop: ['north'] });
});

// ------------------------------------------------------------------------------------------------------------ ring segment
model('ring_gate_segment', () => {
  box('spine', BAND, [-2.5, 10.5, 5.75], [18.5, 11.5, 10.25], { drop: ['east', 'west'] });
  box('inner lip', PLATE, [-2.5, 4.75, 5.75], [18.5, 5.5, 10.25], { drop: ['east', 'west'] });
  box('lamp', LAMP, [-2.5, 5.5, 6.25], [18.5, 10.5, 9.75], { drop: ['east', 'west', 'up', 'down'], tint: ['north', 'south'] });
  for (const x of [4.25, 11.25]) box(`rib ${x}`, BRASS, [x, 5.5, 6], [x + 1, 10.5, 10], { drop: ['up', 'down'] });
  for (const [x0, x1, end] of [[-4, -2.5, 'west'], [18.5, 20, 'east']]) {
    box(`collar ${end}`, COIL, [x0, 4, 5.25], [x1, 12, 10.75]);
    box(`collar stud ${end} north`, PLATE, [x0 + .25, 7.5, 5], [x1 - .25, 8.5, 5.25], { drop: ['south'] });
    box(`collar stud ${end} south`, PLATE, [x0 + .25, 7.5, 10.75], [x1 - .25, 8.5, 11], { drop: ['north'] });
  }
  box('amethyst bead', CRYSTAL, [7.5, 11.5, 7.5], [8.5, 12, 8.5], { drop: ['down'] });
}, true);

// ------------------------------------------------------------------------------------------------------------------- checks
const PIECES = ['ring_gate_segment'];
const PARTICLES = { ring_gate: BAND, start_gate: CHEQUER, ring_gate_segment: BAND };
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
    if (c.rotation && ![-45, -22.5, 0, 22.5, 45].includes(c.rotation.angle)) problems.push(`${id} ${c.name} has an unsupported rotation`);
    for (const [d, f] of Object.entries(c.faces)) {
      if (f.uv.some(v => v < 0 || v > 16)) problems.push(`${id} ${c.name} ${d} UV outside 0..16`);
      if (f.tintindex !== undefined && f.texture !== LAMP) problems.push(`${id} ${c.name} ${d} is tinted but not lamp glass`);
    }
  }
}
// The segment: 24 px long and centred on the ring line, and its lamp lit (tinted) on both the north and south faces.
{
  const s = models.ring_gate_segment, x0 = Math.min(...s.map(c => c.from[0])), x1 = Math.max(...s.map(c => c.to[0]));
  if (x1 - x0 !== SEGMENT.length || (x0 + x1) / 2 !== 8) problems.push(`ring_gate_segment spans x ${x0}..${x1}, not 24 px centred on 8`);
  const tinted = s.flatMap(c => Object.entries(c.faces).filter(([, f]) => f.tintindex === 0).map(([d]) => d));
  if (!tinted.includes('north') || !tinted.includes('south')) problems.push('ring_gate_segment lamp is not tinted on both faces');
  CHECKS.segmentSpan = [x0, x1];
}
// The scoreboard face is the frontmost thing inside its rectangle (nothing of the gate covers the BER's text), and lies on the plane.
{
  const f = SCOREBOARD_FACE, face = models.start_gate.find(c => c.name === 'board face');
  if (Math.abs(face.to[2] - f.z) > .1 || face.from[0] !== f.from[0] || face.to[0] !== f.to[0] || face.from[1] !== f.from[1] || face.to[1] !== f.to[1]) problems.push('board face does not match SCOREBOARD_FACE');
  for (const c of models.start_gate) if (c !== face && c.to[2] > f.z && c.from[0] < f.to[0] && c.to[0] > f.from[0] && c.from[1] < f.to[1] && c.to[1] > f.from[1] && c.from[2] < f.z + 4)
    problems.push(`start_gate ${c.name} covers the scoreboard face`);
}
CHECKS.faces = Object.fromEntries(Object.entries(models).map(([id, cs]) => [id, cs.reduce((n, c) => n + Object.keys(c.faces).length, 0)]));
CHECKS.boxes = Object.fromEntries(Object.entries(models).map(([id, cs]) => [id, cs.length]));
if (problems.length) throw new Error(problems.join('\n'));

export default models;
export { models, PIECES, PARTICLES, CHECKS, SHAPES, texture };
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify({ models, PIECES, PARTICLES, CHECKS, SCOREBOARD_FACE, SEGMENT }));
