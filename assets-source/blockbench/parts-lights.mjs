/**
 * Glass-and-lights part geometry: the brass porthole, the searchlight (base, inventory, yoke, head and lens) and the running light (the
 * white model and its glow piece). Units are model pixels (16 per block); only axis-aligned boxes, and every UV inside 0..16.
 *
 * A material is a texture: a bare name is a v2 palette tile (skydock:block/palette_v2/<name>), a name with a folder is that file
 * (glass/porthole is skydock:block/glass/porthole). The porthole, searchlight and running light mix the two, so their import
 * entries carry no palette (each texture resolves by its folder) and every model names its particle texture (PARTICLES).
 * Each box carries its faces: the Minecraft default UV of its from/to unless a face says otherwise, faces with no area dropped,
 * and a cullface on every face that lies on the cell boundary (none on the pieces, which a part renderer draws by hand).
 *
 * Brass porthole: a full 10 kg hull block with a round window on every side. A dark iron frame of twelve edge bars, and on each
 * face a recessed iron plate (1 px in) with a thick brass ring proud of it (eight boxes: four bars and four corner steps, so the
 * window reads as an octagon), four rivets on the corner steps and a pane of glass/porthole set 1.5 px in. One face is authored
 * (north, depth along +z) and turned to the other five. Faces that touch another box or never show are dropped (a rivet keeps its
 * front and its two outward sides), which holds the block under 400 faces in the static hull mesh.
 *
 * Searchlight, authored facing north (the lamp looks along -z):
 * - searchlight_base, the static base: an octagonal iron foot and step with four bolts, a round iron column with four gussets
 *   and a brass turntable with an index mark at the front, 3 px high (the drum's pivot is the cell centre, so the yoke needs
 *   the rest), inside the block's shape box(1, 0, 1, 15, 15, 15).
 * - searchlight_yoke, the piece the renderer turns about the vertical line through the cell centre only (the aim's yaw): a thin
 *   brass crossbar resting on the turntable, two arms up to the trunnion bosses, and the trunnion pins on the axis x through
 *   (8, 8, 8).
 * - searchlight_head, the drum alone, which the renderer turns by the yaw and then pitches about that trunnion axis: the riveted
 *   brass drum, two hoops, a bright bezel, the silvered reflector and bulb behind the lens, iron cooling fins, a rear cap and cable
 *   gland, and the louvre (two slats across the bezel). It is short and fat so that no pitch from 55 degrees down to 35 degrees up
 *   sweeps it into the crossbar, the arms or the base (checked below, with the lens). No transparent texels.
 * - searchlight_lens, the drum's front disc in glass/lens_white (cutout; its rings stand over the reflector); it follows the drum.
 *   Every corner of the yoke, head and lens is within 7 px of (8, 8, 8), so no aim leaves the cell (checked below).
 * - searchlight_inventory, base, yoke, head and lens together at the idle aim for the item. A Java block element turns only by
 *   multiples of 22.5 degrees, so the item's drum dips 22.5 degrees where the idle beam dips 20.
 *
 * Running light, authored facing up on the cell floor (the blockstate turns it to the other five faces, as end_rod):
 * - running_light_white: a brass cup 6 x 5 x 6 (foot, body with four ribs, lip, four foot screws) and a domed lens 4 px across in
 *   glass/lens_clear on top (y 5-7): three octagons that step in as they rise. The lens tile is round with clear corners, so it is
 *   projected through the dome, not stretched over each face: straight down onto the tops, and its top half straight onto each
 *   side. No face reaches a clear texel, or the lens would show as loose discs. running_light_red and _green are
 *   child models that swap the lens texture for glass/lens_red and glass/lens_green.
 * - running_light_glow: the same dome, each box inflated by 0.1 px, in glass/glow_white (opaque, SOLID); _glow_red and _glow_green
 *   are child models on glass/glow_red and glass/glow_green.
 */
const round = n => Math.round(n * 100000) / 100000;
const q4 = n => Math.round(n * 4) / 4;
const q2 = n => Math.round(n * 2) / 2;
const DIRS = ['north', 'south', 'east', 'west', 'up', 'down'];
const UV = (f, t) => ({
  north: [16 - t[0], 16 - t[1], 16 - f[0], 16 - f[1]], south: [f[0], 16 - t[1], t[0], 16 - f[1]],
  east: [16 - t[2], 16 - t[1], 16 - f[2], 16 - f[1]], west: [f[2], 16 - t[1], t[2], 16 - f[1]],
  up: [f[0], f[2], t[0], t[2]], down: [f[0], 16 - t[2], t[0], 16 - f[2]],
});
const AXIS = { north: 2, south: 2, east: 0, west: 0, up: 1, down: 1 };
const FULL = [0, 0, 16, 16];

const models = {};
let parts = [], piece = false;
/** extra: uv {dir: [u0, v0, u1, v1]} overrides, drop [dirs], rotation {angle, axis, origin}. */
const box = (name, material, from, to, extra = {}) => {
  const f = from.map(round), t = to.map(round), uv = UV(f, t), faces = {};
  for (const d of DIRS) {
    if (extra.drop?.includes(d)) continue;
    const a = AXIS[d], others = [0, 1, 2].filter(i => i !== a);
    if (others.some(i => t[i] - f[i] <= 0)) continue;   // a face with no area
    const face = { uv: (extra.uv?.[d] ?? uv[d]).map(round), texture: material };
    const onBoundary = { north: f[2] === 0, south: t[2] === 16, west: f[0] === 0, east: t[0] === 16, down: f[1] === 0, up: t[1] === 16 }[d];
    if (!piece && !extra.rotation && onBoundary) face.cullface = d;
    faces[d] = face;
  }
  parts.push({ name, material, from: f, to: t, ...(extra.rotation ? { rotation: extra.rotation } : {}), faces });
};
const model = (id, fn, isPiece = false) => { parts = []; piece = isPiece; fn(); models[id] = parts; };

// A disc or ring across one axis, as 1 px bands whose half widths follow the circle (to 0.5 px); equal neighbours merge.
// The local frame is (u, v, d): 'z' maps to (x, y, z), 'y' to (x, z, y) and 'x' to (z, y, x).
const toXYZ = (axis, [u, v, d]) => axis === 'z' ? [u, v, d] : axis === 'y' ? [u, d, v] : [d, v, u];
const local = (name, material, axis, a, b, extra) => {
  const p = toXYZ(axis, a), r = toXYZ(axis, b);
  box(name, material, [0, 1, 2].map(i => Math.min(p[i], r[i])), [0, 1, 2].map(i => Math.max(p[i], r[i])), extra);
};
const bands = (r, inner = 0) => {
  const out = [];
  for (let v0 = -r; v0 < r - 1e-9; v0 += 1) {
    const v1 = Math.min(r, v0 + 1), m = Math.max(Math.abs(v0), Math.abs(v1)) - .5 * (v1 - v0);   // the band's middle, away from 0
    const w = q2(Math.sqrt(Math.max(0, r * r - m * m))), wi = Math.abs(m) < inner ? q2(Math.sqrt(inner * inner - m * m)) : 0;
    const last = out[out.length - 1];
    if (last && last.w === w && last.wi === wi) last.v1 = v1; else out.push({ v0, v1, w, wi });
  }
  return out;
};
const disc = (name, material, axis, [cu, cv], r, d0, d1, extra) =>
  bands(r).forEach(({ v0, v1, w }, i) => local(`${name} ${i + 1}`, material, axis, [cu - w, cv + v0, d0], [cu + w, cv + v1, d1], extra));
// A stepped octagon of five strips (as parts-landing's octXZ), for the drum: smoother than 1 px bands at small radii.
const CUTS = [[-1, -.75, .6], [-.75, -.45, .85], [-.45, .45, 1], [.45, .75, .85], [.75, 1, .6]];
const oct = (name, material, axis, [cu, cv], r, d0, d1, extra) =>
  CUTS.forEach(([a, b, w], i) => local(`${name} ${i + 1}`, material, axis, [cu - r * w, cv + r * a, d0], [cu + r * w, cv + r * b, d1], extra));
const ring = (name, material, axis, [cu, cv], ro, ri, d0, d1, extra) => bands(ro, ri).forEach(({ v0, v1, w, wi }, i) => {
  if (!wi) return local(`${name} ${i + 1}`, material, axis, [cu - w, cv + v0, d0], [cu + w, cv + v1, d1], extra);
  local(`${name} ${i + 1}a`, material, axis, [cu - w, cv + v0, d0], [cu - wi, cv + v1, d1], extra);
  local(`${name} ${i + 1}b`, material, axis, [cu + wi, cv + v0, d0], [cu + w, cv + v1, d1], extra);
});

// ------------------------------------------------------------------------------------------------------------- porthole
// Each window face is authored as north (the face at z = 0, depth along +z) and turned onto the others.
const FACES = {
  north: ([x, y, z]) => [x, y, z], south: ([x, y, z]) => [16 - x, y, 16 - z],
  west: ([x, y, z]) => [z, y, 16 - x], east: ([x, y, z]) => [16 - z, y, x],
  down: ([x, y, z]) => [x, z, 16 - y], up: ([x, y, z]) => [x, 16 - z, y],
};
// Where each face of the authored north frame ends up on each turned face, so a dropped face follows its box.
const TURNED = {
  north: { north: 'north', south: 'south', east: 'east', west: 'west', up: 'up', down: 'down' },
  south: { north: 'south', south: 'north', east: 'west', west: 'east', up: 'up', down: 'down' },
  west: { north: 'west', south: 'east', east: 'north', west: 'south', up: 'up', down: 'down' },
  east: { north: 'east', south: 'west', east: 'south', west: 'north', up: 'up', down: 'down' },
  down: { north: 'down', south: 'up', east: 'east', west: 'west', up: 'north', down: 'south' },
  up: { north: 'up', south: 'down', east: 'east', west: 'west', up: 'south', down: 'north' },
};
const windowFace = side => {
  const T = FACES[side];
  // put takes the box in the face's centred frame (u = x - 8, v = y - 8, d = depth) and the authored faces to drop.
  const put = (name, material, [u0, v0, d0], [u1, v1, d1], drop, extra = {}) => {
    const a = T([8 + u0, 8 + v0, d0]), b = T([8 + u1, 8 + v1, d1]);
    box(`${side} ${name}`, material, [0, 1, 2].map(i => Math.min(a[i], b[i])), [0, 1, 2].map(i => Math.max(a[i], b[i])),
      { ...extra, drop: drop.map(d => TURNED[side][d]) });
  };
  // The recessed plate round a square opening (±4); its outer edges lie on the frame and the next face's plate, so they go.
  put('plate top', 'post_iron', [-6, 4, 1], [6, 6, 2], ['east', 'west', 'up']);
  put('plate bottom', 'post_iron', [-6, -6, 1], [6, -4, 2], ['east', 'west', 'down']);
  put('plate left', 'post_iron', [-6, -4, 1], [-4, 4, 2], ['west', 'up', 'down']);
  put('plate right', 'post_iron', [4, -4, 1], [6, 4, 2], ['east', 'up', 'down']);
  // The brass ring, 0.75 px proud of the plate: four bars and four corner steps (an octagon round an octagonal window). Its back
  // lies on the plate; a bar's ends are mostly covered by the corner steps.
  put('ring top', 'brass', [-2.5, 4, .25], [2.5, 5.75, 1], ['south', 'east', 'west']);
  put('ring bottom', 'brass', [-2.5, -5.75, .25], [2.5, -4, 1], ['south', 'east', 'west']);
  put('ring left', 'brass', [-5.75, -2.5, .25], [-4, 2.5, 1], ['south', 'up', 'down']);
  put('ring right', 'brass', [4, -2.5, .25], [5.75, 2.5, 1], ['south', 'up', 'down']);
  for (const [su, sv] of [[-1, 1], [1, 1], [-1, -1], [1, -1]]) {
    const u = [su * 2.5, su * 4.75].sort((p, q) => p - q), v = [sv * 2.5, sv * 4.75].sort((p, q) => p - q);
    const k = `${sv > 0 ? 'top' : 'bottom'} ${su > 0 ? 'right' : 'left'}`;
    put(`ring ${k}`, 'brass', [u[0], v[0], .25], [u[1], v[1], 1], ['south']);
    // A rivet on each corner step: its front and its two sides that face away from the window.
    const cu = su * 3.625, cv = sv * 3.625;
    put(`rivet ${k}`, 'edge', [cu - .3, cv - .3, 0], [cu + .3, cv + .3, .25],
      ['south', su > 0 ? 'west' : 'east', sv > 0 ? 'down' : 'up']);
  }
  // The pane: one sheet with no thickness 1.5 px in, the whole porthole tile on its outer face (its rim tint lies just inside the
  // ring). Only the outer face is drawn: from inside the block the glass reads clear.
  put('pane', 'glass/porthole', [-4, -4, 1.5], [4, 4, 1.5], ['south'], { uv: Object.fromEntries(DIRS.map(d => [d, FULL])) });
};

model('brass_porthole', () => {
  // Twelve 2 px edge bars, flush with the cell, so every face of a wall of portholes keeps a frame.
  // The x bars run the full length; the y and z bars end against them, so their ends go.
  for (const a of [0, 14]) for (const b of [0, 14]) {
    box(`edge x ${a} ${b}`, 'bunker_soot', [0, a, b], [16, a + 2, b + 2]);
    box(`edge y ${a} ${b}`, 'bunker_soot', [a, 2, b], [a + 2, 14, b + 2], { drop: ['up', 'down'] });
    box(`edge z ${a} ${b}`, 'bunker_soot', [a, b, 2], [a + 2, b + 2, 14], { drop: ['north', 'south'] });
  }
  for (const side of Object.keys(FACES)) windowFace(side);
});

// ---------------------------------------------------------------------------------------------------------- searchlight
const searchlightBase = () => {
  disc('foot', 'bunker_soot', 'y', [8, 8], 6.5, 0, .75);
  disc('foot step', 'post_iron', 'y', [8, 8], 5.25, .75, 1.5);
  for (const [x, z] of [[3.75, 3.75], [11.75, 3.75], [3.75, 11.75], [11.75, 11.75]]) box(`foot bolt ${x} ${z}`, 'edge', [x, .75, z], [x + .5, 1.1, z + .5]);
  disc('column', 'post_iron', 'y', [8, 8], 3, 1.5, 2.25);
  // Four gussets from the step up the column, along the cardinal lines.
  box('gusset north', 'bunker_iron', [7.5, 1.5, 3.25], [8.5, 2.25, 5]); box('gusset south', 'bunker_iron', [7.5, 1.5, 11], [8.5, 2.25, 12.75]);
  box('gusset west', 'bunker_iron', [3.25, 1.5, 7.5], [5, 2.25, 8.5]); box('gusset east', 'bunker_iron', [11, 1.5, 7.5], [12.75, 2.25, 8.5]);
  disc('turntable', 'conduit_brass', 'y', [8, 8], 4.5, 2.25, 2.75);
  disc('turntable bead', 'edge', 'y', [8, 8], 3.75, 2.75, 3);
  box('index mark', 'dark', [7.75, 2.25, 3.4], [8.25, 2.8, 3.6]);
};
// Yoke: turns with the aim's yaw only. A thin crossbar on the turntable bead (y 3), arms outside the drum up to the trunnions.
const searchlightYoke = extra => {
  box('yoke crossbar', 'brass', [3.5, 3, 6.75], [12.5, 3.5, 9.25], extra);
  box('yoke arm west', 'brass', [3.5, 3.5, 7], [4.25, 9.25, 9], extra);
  box('yoke arm east', 'brass', [11.75, 3.5, 7], [12.5, 9.25, 9], extra);
  box('trunnion boss west', 'edge', [3, 7.25, 7.25], [3.5, 8.75, 8.75], extra);
  box('trunnion boss east', 'edge', [12.5, 7.25, 7.25], [13, 8.75, 8.75], extra);
  box('trunnion pin west', 'dark', [4.25, 7.5, 7.5], [4.75, 8.5, 8.5], extra);
  box('trunnion pin east', 'dark', [11.25, 7.5, 7.5], [11.75, 8.5, 8.5], extra);
};
// Drum: pitches about x through (8, 8, 8). Every point stays within 4.5 px of that axis (in y and z), so its sweep clears the
// crossbar (whose top is 4.5 px below the axis) and the base; the arms lie outside its width.
const searchlightHead = extra => {
  oct('drum', 'skid_brass', 'z', [8, 8], 3.25, 6.25, 10.75, extra);
  oct('hoop front', 'conduit_brass', 'z', [8, 8], 3.5, 6.5, 7, extra);
  oct('hoop rear', 'conduit_brass', 'z', [8, 8], 3.5, 10, 10.75, extra);
  ring('bezel', 'edge', 'z', [8, 8], 3.5, 2.75, 5.25, 6.25, extra);
  box('reflector', 'cream', [5.25, 5.25, 6.2], [10.75, 10.75, 6.25], { ...extra, uv: { north: FULL } });
  box('bulb', 'edge', [7.5, 7.5, 5.8], [8.5, 8.5, 6.2], extra);
  for (const z of [6.75, 7.75, 8.75]) box(`cooling fin ${z}`, 'post_iron', [6.5, 11.25, z], [9.5, 12, z + .5], extra);
  oct('rear cap', 'bunker_soot', 'z', [8, 8], 2.5, 10.75, 11.5, extra);
  box('cable gland', 'brass', [7.25, 7.25, 11.5], [8.75, 8.75, 12.25], extra);
  // Louvre: two slats across the bezel's face, with gaps between them.
  for (const y of [6.75, 8.9]) box(`louvre slat ${y}`, 'dark', [4.75, y, 4.75], [11.25, y + .35, 5.25], extra);
};
// The lens: a sheet with no thickness inside the bezel, the whole lens tile on its face (its clear corners are cut out).
const searchlightLens = extra => box('lens', 'glass/lens_white', [5, 5, 5.5], [11, 11, 5.5], { ...extra, uv: { north: FULL }, drop: ['south'] });

model('searchlight_base', searchlightBase);
model('searchlight_yoke', () => searchlightYoke({}), true);
model('searchlight_head', () => searchlightHead({}), true);
model('searchlight_lens', () => searchlightLens({}), true);
model('searchlight_inventory', () => {
  searchlightBase();
  searchlightYoke({});
  const idle = { rotation: { angle: -22.5, axis: 'x', origin: [8, 8, 8] } };   // a negative turn about x dips the north-facing front (22.5 is the nearest Java step to 20)
  searchlightHead(idle);
  searchlightLens(idle);
});

// -------------------------------------------------------------------------------------------------------- running light
// The dome's octagons: radius, bottom and top. Each is five strips across z, as oct's.
const DOME = [[2, 5, 5.9], [1.6, 5.9, 6.6], [1, 6.6, 7]];
/**
 * The lens dome in a round tile, shown at {@code scale} texels a pixel about the tile's middle, each box grown by {@code grow} on
 * every side. A face between two strips of one octagon never shows, so it goes.
 */
const dome = (name, material, scale, grow = 0) => DOME.forEach(([r, y0, y1], step) => CUTS.forEach(([a, b, w], i) => {
  const x0 = 8 - r * w, x1 = 8 + r * w, z0 = 8 + r * a, z1 = 8 + r * b;
  const u = n => 8 + (n - 8) * scale, v = y => 8 - (y - 5) * scale;   // the tile projected straight down, and its top half straight onto each side
  const across = { north: [u(16 - x1), u(16 - x0)], south: [u(x0), u(x1)], east: [u(16 - z1), u(16 - z0)], west: [u(z0), u(z1)] };
  const uv = { up: [u(x0), u(z0), u(x1), u(z1)] };
  for (const [d, [u0, u1]] of Object.entries(across)) uv[d] = [u0, v(y1), u1, v(y0)];
  box(`${name} ${step + 1}.${i + 1}`, material, [x0 - grow, y0 - grow, z0 - grow], [x1 + grow, y1 + grow, z1 + grow],
    { uv, drop: ['down', ...(i < 2 ? ['south'] : i > 2 ? ['north'] : [])] });
}));
model('running_light_white', () => {
  box('cup foot', 'brass', [5, 0, 5], [11, 1, 11]);
  for (const [x, z] of [[5.1, 5.1], [10.4, 5.1], [5.1, 10.4], [10.4, 10.4]]) box(`foot screw ${x} ${z}`, 'dark', [x, 1, z], [x + .5, 1.4, z + .5]);
  box('cup body', 'conduit_brass', [5.5, 1, 5.5], [10.5, 4, 10.5]);
  box('rib north', 'edge', [7.75, 1, 5.25], [8.25, 4, 5.5]); box('rib south', 'edge', [7.75, 1, 10.5], [8.25, 4, 10.75]);
  box('rib west', 'edge', [5.25, 1, 7.75], [5.5, 4, 8.25]); box('rib east', 'edge', [10.5, 1, 7.75], [10.75, 4, 8.25]);
  box('cup lip', 'edge', [5, 4, 5], [11, 5, 11]);
  dome('dome', 'glass/lens_clear', 2.25);   // inside the tile's dark rim, so the steps read as one piece of glass
});
model('running_light_glow', () => dome('glow', 'glass/glow_white', 3.5, .1), true);

// ---------------------------------------------------------------------------------------------------------------- checks
const PIECES = ['searchlight_yoke', 'searchlight_head', 'searchlight_lens', 'running_light_glow'];
const PARTICLES = {
  brass_porthole: 'brass', searchlight_base: 'post_iron', searchlight_inventory: 'skid_brass', searchlight_yoke: 'brass', searchlight_head: 'skid_brass',
  searchlight_lens: 'glass/lens_white', running_light_white: 'conduit_brass', running_light_glow: 'glass/glow_white',
};
/** Texture id for a material: bare names are palette_v2 tiles, foldered names are files under textures/block/. */
const texture = m => `skydock:block/${m.includes('/') ? m : 'palette_v2/' + m}`;
/** Colour variants are child models that swap one texture. */
const VARIANTS = {
  running_light_red: { parent: 'running_light_white', swap: { 'glass/lens_clear': 'glass/lens_red' } },
  running_light_green: { parent: 'running_light_white', swap: { 'glass/lens_clear': 'glass/lens_green' } },
  running_light_glow_red: { parent: 'running_light_glow', swap: { 'glass/glow_white': 'glass/glow_red' } },
  running_light_glow_green: { parent: 'running_light_glow', swap: { 'glass/glow_white': 'glass/glow_green' } },
};
const problems = [], CHECKS = {};
for (const [id, cs] of Object.entries(models)) for (const c of cs) {
  if ([...c.from, ...c.to].some(v => v < 0 || v > 16)) problems.push(`${id} ${c.name} leaves the cell`);
  for (const [d, f] of Object.entries(c.faces)) if (f.uv.some(v => v < 0 || v > 16)) problems.push(`${id} ${c.name} ${d} UV outside 0..16`);
}
// The yoke, head and lens turn about the cell centre to any aim: every box corner stays within 7 px of it.
for (const id of ['searchlight_yoke', 'searchlight_head', 'searchlight_lens']) for (const c of models[id]) for (const x of [c.from[0], c.to[0]]) for (const y of [c.from[1], c.to[1]]) for (const z of [c.from[2], c.to[2]])
  if (Math.hypot(x - 8, y - 8, z - 8) > 7 + 1e-9) problems.push(`${id} ${c.name} corner ${[x, y, z]} is ${Math.hypot(x - 8, y - 8, z - 8).toFixed(2)} px from the centre`);
// The drum and lens pitch about x through (8, 8, 8), from 55 degrees down to 35 degrees up (a 70 degree cone about a horizontal
// facing, with margin), turning with the yoke: no point of them may enter a yoke box or drop below the base's top (y 3).
// Sampled every 0.25 px through each box and every degree of pitch; the yaw turns drum, yoke and lens together, and the base is
// round under the drum, so the yaw does not matter. A positive turn about x lifts the north-facing front.
{
  const yoke = models.searchlight_yoke, eps = 1e-6, pts = [];
  for (const c of [...models.searchlight_head, ...models.searchlight_lens]) {
    const n = [0, 1, 2].map(i => Math.max(1, Math.ceil((c.to[i] - c.from[i]) / .25)));
    for (let i = 0; i <= n[0]; i++) for (let j = 0; j <= n[1]; j++) for (let k = 0; k <= n[2]; k++)
      pts.push([c.from[0] + (c.to[0] - c.from[0]) * i / n[0], c.from[1] + (c.to[1] - c.from[1]) * j / n[1], c.from[2] + (c.to[2] - c.from[2]) * k / n[2], c.name]);
  }
  let worst = Infinity;
  for (let deg = -55; deg <= 35; deg++) {
    const r = deg * Math.PI / 180, cs = Math.cos(r), sn = Math.sin(r);
    for (const [x, y0, z0, name] of pts) {
      const y = 8 + (y0 - 8) * cs - (z0 - 8) * sn, z = 8 + (y0 - 8) * sn + (z0 - 8) * cs;
      worst = Math.min(worst, y);
      if (y < 3 - eps) { problems.push(`searchlight_head ${name} reaches y ${y.toFixed(2)} below the base at pitch ${deg}`); break; }
      const hit = yoke.find(b => x > b.from[0] + eps && x < b.to[0] - eps && y > b.from[1] + eps && y < b.to[1] - eps && z > b.from[2] + eps && z < b.to[2] - eps);
      if (hit) { problems.push(`searchlight_head ${name} enters ${hit.name} at pitch ${deg}`); break; }
    }
  }
  CHECKS.lowestDrumPoint = round(worst);
}
if (problems.length) throw new Error(problems.join('\n'));

export default models;
export { models, PIECES, PARTICLES, VARIANTS, CHECKS, texture };
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify({ models, PIECES, PARTICLES, VARIANTS, CHECKS }));
