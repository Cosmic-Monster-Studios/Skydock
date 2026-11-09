/**
 * Deck-fittings part geometry (plan 8): the nameplate, the ship's bell (base, swing piece and inventory), the three figureheads and
 * the rope net and rope ladder. Units are model pixels (16 per block); only axis-aligned boxes, and every UV inside 0..16.
 *
 * A material is a texture: a bare name is a v2 palette tile (skydock:block/palette_v2/<name>), a name with a folder is that file
 * (deck/bell_brass is skydock:block/deck/bell_brass). Every model here mixes the two, so the import entries carry no palette (each
 * texture resolves by its folder) and every model names its particle texture (PARTICLES). Each box carries its faces: the Minecraft
 * default UV of its from/to (wrapped into 0..16 for the figurehead overhang) unless a face says otherwise, faces with no area
 * dropped, and a cullface on every face that lies on the cell boundary (none on the piece, which the part renderer draws by hand;
 * a figurehead culls only against the hull behind it and the floor, never on an overhanging side).
 *
 * Nameplate, facing north, inside its shape box(1, 4, 15, 15, 12, 16): a brass backing plate against the hull (z 15.5-16), a plain
 * bevelled rim 0.5 px proud of it, a recessed brushed field (its front face at z 15.25 is where NameplateRenderer draws the
 * lettering, centred on x 8, y 8; 12.5 x 6.5 px between the rim) and four corner screws on the field.
 *
 * Ship's bell, facing north. The bell swings about the x axis through the pivot (8, 14, 8):
 * - ships_bell_base, the static base inside box(2, 0, 2, 14, 16, 14): a cast foot and a curled wrought-iron bracket (a post up the
 *   west side, an arm across the top to a scroll curl over the east side, a scroll brace under the arm), a brass shackle and the
 *   hanger pin on the pivot, and the braided lanyard hanging from the curl with a knot and a tassel.
 * - ships_bell_swing, the piece: the polished brass bell (crown loop, head, shoulder, waist, flare and sound-bow lip as stepped
 *   octagons, UV-fitted to deck/bell_brass so the highlight runs down each face) and the iron clapper below the lip. It swings
 *   ±25 degrees without entering the bracket, the foot or the lanyard and without leaving the cell (checked below).
 * - ships_bell_inventory: base and bell at rest, for the item.
 *
 * Figureheads, facing north (the bow is -z). Each fills its cell and overhangs by at most one block toward the bow (z down to -16);
 * nothing leaves the cell in x or y. Polished brass with teal enamel inlay and amber eyes (the eagle and dragon in large framed panels):
 * - figurehead_eagle: an eagle on a perch over a brass plinth, wings swept back and up along the hull, head and hooked beak forward.
 * - figurehead_dragon: a coiled dragon, two tiers of coil on the plinth, the neck rising forward to a horned head with an open jaw.
 * - figurehead_automaton: a riveted automaton bust on a plinth, arms reaching forward, a dial in its teal chest plate and amber
 *   goggle eyes.
 *
 * Rope net and rope ladder, facing north inside the ladder plate box(0, 0, 13, 16, 16, 16), drawn CUTOUT:
 * - rope_net: the deck/rope_net diamond mesh on a two-sided sheet at z 14.5, and a quarter of a brass thimble ring at each corner,
 *   so four nets that meet close a full ring round their shared corner.
 * - rope_ladder: two braided brass-wire side cables, two spruce rungs (every 8 px across a stack) and wire seizings where each rung
 *   meets a cable. The cables run the full height, so ladders in a column join.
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
// One UV axis wrapped into 0..16, keeping its span and direction: shifted by whole blocks, or from 0 when it straddles a block edge.
const wrap1 = (a, b) => {
  const lo = Math.min(a, b), hi = Math.max(a, b);
  let s = Math.floor(lo / 16) * 16;
  if (hi - s > 16) s = lo;
  const span = Math.min(16, hi - lo), l = lo - s, h = l + span;
  return a <= b ? [l, h] : [h, l];
};
const wrap = uv => { const [u0, u1] = wrap1(uv[0], uv[2]), [v0, v1] = wrap1(uv[1], uv[3]); return [u0, v0, u1, v1]; };

const models = {};
let parts = [], mode = 'block';
/** extra: uv {dir: [u0, v0, u1, v1]} overrides, drop [dirs], twoSided (a sheet: north and south only). */
const box = (name, material, from, to, extra = {}) => {
  const f = from.map(round), t = to.map(round), uv = UV(f, t), faces = {};
  for (const d of DIRS) {
    if (extra.drop?.includes(d)) continue;
    const a = AXIS[d], others = [0, 1, 2].filter(i => i !== a);
    if (others.some(i => t[i] - f[i] <= 0)) continue;
    const face = { uv: wrap(extra.uv?.[d] ?? uv[d]).map(round), texture: material };
    const onBoundary = { north: f[2] === 0, south: t[2] === 16, west: f[0] === 0, east: t[0] === 16, down: f[1] === 0, up: t[1] === 16 }[d];
    const culls = mode === 'block' ? onBoundary : mode === 'figurehead' ? onBoundary && (d === 'south' || d === 'down') : false;
    if (culls) face.cullface = d;
    faces[d] = face;
  }
  parts.push({ name, material, from: f, to: t, faces });
};
const model = (id, fn, m = 'block') => { parts = []; mode = m; fn(); models[id] = parts; };
const mirror = (name, material, from, to, extra) => {   // a box and its mirror across x = 8
  box(`${name} west`, material, from, to, extra);
  box(`${name} east`, material, [16 - to[0], from[1], from[2]], [16 - from[0], to[1], to[2]], extra);
};
// A stepped octagon of five strips round a vertical axis through (cx, cz), from y0 to y1 (parts-landing's octXZ).
const CUTS = [[-1, -.75, .6], [-.75, -.45, .85], [-.45, .45, 1], [.45, .75, .85], [.75, 1, .6]];
const octY = (name, material, [cx, cz], r, y0, y1, uvFor) => CUTS.forEach(([a, b, w], i) => {
  const f = [cx - r * w, y0, cz + r * a], t = [cx + r * w, y1, cz + r * b];
  box(`${name} ${i + 1}`, material, f, t, uvFor ? { uv: uvFor(f, t) } : {});
});

// ------------------------------------------------------------------------------------------------------------ nameplate
model('nameplate', () => {
  box('backing plate', 'deck/nameplate_edge', [1, 4, 15.5], [15, 12, 16]);
  box('rim top', 'deck/nameplate_edge', [1, 11.25, 15], [15, 12, 15.5], { drop: ['south'] });
  box('rim bottom', 'deck/nameplate_edge', [1, 4, 15], [15, 4.75, 15.5], { drop: ['south'] });
  box('rim west', 'deck/nameplate_edge', [1, 4.75, 15], [1.75, 11.25, 15.5], { drop: ['south', 'up', 'down'] });
  box('rim east', 'deck/nameplate_edge', [14.25, 4.75, 15], [15, 11.25, 15.5], { drop: ['south', 'up', 'down'] });
  box('field', 'deck/nameplate', [1.75, 4.75, 15.25], [14.25, 11.25, 15.5], { drop: ['south', 'east', 'west', 'up', 'down'] });
  for (const [x, y] of [[2.25, 10.25], [13.25, 10.25], [2.25, 5.25], [13.25, 5.25]])
    box(`screw ${x} ${y}`, 'edge', [x, y, 15], [x + .5, y + .5, 15.25], { drop: ['south'] });
});

// ----------------------------------------------------------------------------------------------------------- ship's bell
const PIVOT = [8, 14, 8];
const bellBase = () => {
  // Cast foot under the post, with a bevelled top and four bolts.
  box('foot', 'deck/wrought_iron', [2, 0, 4.5], [6, 1, 11.5]);
  box('foot bevel', 'dark', [2.25, 1, 4.75], [5.75, 1.5, 11.25]);
  for (const z of [5.25, 10.25]) for (const x of [2.5, 4.75]) box(`foot bolt ${x} ${z}`, 'edge', [x, 1.5, z], [x + .5, 1.85, z + .5]);
  // The post up the west side, with a brass collar at its foot and a twist band halfway.
  box('post', 'deck/wrought_iron', [2, 1.5, 7], [3.5, 15, 9]);
  box('post collar', 'brass', [2, 1.5, 6.75], [3.75, 2.5, 9.25]);
  box('post twist band', 'deck/wrought_iron', [2, 8, 6.85], [3.65, 8.75, 9.15]);
  // The arm across the top to the pivot and past it, ending in a scroll curl over the east side.
  box('arm', 'deck/wrought_iron', [2, 15, 7.25], [12, 16, 8.75]);
  box('arm drop', 'deck/wrought_iron', [11.5, 13.5, 7.25], [12.75, 15, 8.75]);
  box('curl outer', 'deck/wrought_iron', [12, 12.25, 7.25], [13.25, 13.5, 8.75]);
  box('curl under', 'deck/wrought_iron', [10.75, 12, 7.25], [12, 12.75, 8.75]);
  box('curl return', 'deck/wrought_iron', [10.5, 12.75, 7.25], [11.25, 14, 8.75]);
  box('curl finial', 'brass', [12.75, 15, 7.5], [13.75, 16, 8.5]);
  // Scroll brace in the corner under the arm: a quarter curl from the post to the arm.
  box('brace low', 'deck/wrought_iron', [3.5, 12, 7.5], [4.5, 13, 8.5]);
  box('brace mid', 'deck/wrought_iron', [4.5, 13, 7.5], [5.25, 14, 8.5]);
  box('brace high', 'deck/wrought_iron', [5.25, 14, 7.5], [6.5, 15, 8.5]);
  box('brace eye', 'deck/wrought_iron', [3.5, 13.75, 7.5], [4.25, 14.5, 8.5]);
  // Brass shackle cheeks under the arm and the hanger pin on the pivot line.
  box('shackle west', 'brass', [6.75, 13.25, 7.5], [7.25, 15, 8.5]);
  box('shackle east', 'brass', [8.75, 13.25, 7.5], [9.25, 15, 8.5]);
  box('hanger pin', 'edge', [6.5, 13.75, 7.75], [9.5, 14.25, 8.25]);
  // The lanyard from the curl: a braided cord, a knot, and a tassel.
  box('lanyard', 'deck/lanyard', [12.25, 5.5, 7.6], [12.95, 12.25, 8.4]);
  box('lanyard knot', 'deck/lanyard', [12, 5, 7.4], [13.2, 6.25, 8.6]);
  box('lanyard tassel', 'deck/lanyard', [12.1, 2.75, 7.5], [13.1, 5, 8.5]);
  box('tassel whipping', 'teal', [12.05, 4.5, 7.45], [13.15, 5, 8.55]);
};
// The bell's side faces carry the bell tile across their width, top (y 14) to bottom (y 3.5), so its highlight runs down each face.
const BELL_TOP = 14, BELL_BOTTOM = 3.5, BELL_R = 4;
const bv = y => Math.min(16, Math.max(0, (BELL_TOP - y) / (BELL_TOP - BELL_BOTTOM) * 16));
const bu = p => Math.min(16, Math.max(0, (p - (8 - BELL_R)) / (2 * BELL_R) * 16));
const bellUV = (f, t) => ({
  north: [16 - bu(t[0]), bv(t[1]), 16 - bu(f[0]), bv(f[1])], south: [bu(f[0]), bv(t[1]), bu(t[0]), bv(f[1])],
  east: [16 - bu(t[2]), bv(t[1]), 16 - bu(f[2]), bv(f[1])], west: [bu(f[2]), bv(t[1]), bu(t[2]), bv(f[1])],
});
const bellSwing = () => {
  box('crown loop', 'deck/bell_brass', [7.25, 12.75, 7.5], [8.75, 14, 8.5], { uv: bellUV([7.25, 12.75, 7.5], [8.75, 14, 8.5]) });
  octY('head', 'deck/bell_brass', [8, 8], 2.25, 12, 12.75, bellUV);
  octY('shoulder', 'deck/bell_brass', [8, 8], 2.75, 11, 12, bellUV);
  octY('waist', 'deck/bell_brass', [8, 8], 3, 8, 11, bellUV);
  octY('waist band', 'conduit_brass', [8, 8], 3.15, 9.25, 9.75);
  octY('skirt', 'deck/bell_brass', [8, 8], 3.25, 6.5, 8, bellUV);
  octY('flare', 'deck/bell_brass', [8, 8], 3.65, 5.25, 6.5, bellUV);
  octY('sound bow', 'edge', [8, 8], BELL_R, 4.5, 5.25);
  octY('mouth', 'dark', [8, 8], 3.25, 4.45, 4.5);
  box('clapper shank', 'dark', [7.75, 4.45, 7.75], [8.25, 4.75, 8.25]);
  box('clapper ball', 'post_iron', [7.25, 3.5, 7.25], [8.75, 4.5, 8.75]);
};
model('ships_bell_base', bellBase);
model('ships_bell_swing', bellSwing, 'piece');
model('ships_bell_inventory', () => { bellBase(); bellSwing(); });

// ----------------------------------------------------------------------------------------------------------- figureheads
// The eagle and dragon are smooth polished brass (deck/fig_polish) with a few large teal enamel panels, each face of a panel showing
// the whole deck/fig_teal tile (enamel inside a brass rim), so the shapes read from a distance.
const POLISH = 'deck/fig_polish';
const ALL_FULL = Object.fromEntries(DIRS.map(d => [d, FULL]));
const panel = (name, from, to) => box(name, 'deck/fig_teal', from, to, { uv: ALL_FULL });
const mirrorPanel = (name, from, to) => { panel(`${name} west`, from, to); panel(`${name} east`, [16 - to[0], from[1], from[2]], [16 - from[0], to[1], to[2]]); };

model('figurehead_eagle', () => {
  // Plinth and perch.
  box('plinth', POLISH, [3, 0, 1], [13, 2, 16]);
  box('plinth band', 'deck/fig_teal', [2.75, .5, .75], [13.25, 1.25, 16]);
  box('mount plate', 'deck/fig_rivet', [3, 2, 15], [13, 9, 16]);
  box('perch', POLISH, [2, 2, -.5], [14, 3.25, 1.25]);
  mirror('perch knob', 'edge', [1.5, 1.85, -.75], [2, 3.4, 1.5]);
  mirror('leg', POLISH, [5, 3.25, .5], [6.5, 5.5, 3]);
  mirror('talon', 'edge', [4.75, 2.5, -1.25], [6.75, 3.75, -.5]);
  // Body: breast, keel, back panel and tail.
  box('breast', POLISH, [4.5, 4.5, 1], [11.5, 11, 12]);
  box('breast plate', POLISH, [5, 4.75, -2], [11, 10.5, 1]);
  box('keel', POLISH, [6, 3.75, -1], [10, 4.75, 7]);
  panel('back panel', [5.5, 11, 1.5], [10.5, 11.75, 11]);
  panel('tail', [5, 5.5, 12], [11, 8, 15]);
  box('tail fan', POLISH, [4, 6, 14], [12, 7.25, 15]);
  // Neck, a teal collar, and the head.
  box('neck', POLISH, [5.75, 7, -6], [10.25, 11, -2]);
  panel('collar', [5.25, 9.5, -4.5], [10.75, 11.75, -1]);
  box('head', POLISH, [5.5, 8.5, -10.5], [10.5, 13, -6]);
  box('crown stripe', 'deck/fig_teal', [6.75, 13, -9.5], [9.25, 13.4, -5.5]);
  box('nape', POLISH, [6, 9.5, -6.25], [10, 12.5, -5]);
  mirror('eye', 'deck/fig_amber', [5.25, 10.25, -9.5], [5.5, 11.25, -8.5]);
  mirror('brow', 'edge', [5.1, 11.25, -10], [5.5, 11.75, -8]);
  box('beak', 'edge', [6.75, 9, -13.5], [9.25, 11.25, -10.5]);
  box('beak hook', 'edge', [7.25, 8, -14.5], [8.75, 10, -13.5]);
  box('lower beak', 'brass', [7, 8.25, -12.5], [9, 9, -10.5]);
  box('cere', 'deck/fig_amber', [6.6, 10.5, -11], [9.4, 11.4, -10.5]);
  // Wings swept back and up along the hull: a brass shoulder and coverts, then two large teal panels to the tip.
  mirror('wing shoulder', POLISH, [1.5, 7, -1], [4.5, 12, 5]);
  mirrorPanel('wing mid', [.5, 8.5, 4], [3.5, 14, 11]);
  mirrorPanel('wing tip', [0, 10.5, 10], [2.5, 16, 16]);
  mirror('coverts', POLISH, [1.25, 6, 0], [4, 7, 8]);
  for (let i = 0; i < 2; i++) mirror(`primary quill ${i + 1}`, POLISH, [2.5, 11.5 + i * 2, 11.5 + i * 1.5], [3, 12.5 + i * 2, 16]);
}, 'figurehead');

model('figurehead_dragon', () => {
  box('plinth', 'deck/fig_teal', [2, 0, 1], [14, 1.5, 16]);
  box('plinth lip', POLISH, [1.5, 0, .5], [14.5, .5, 16]);
  // Lower coil round the plinth in polished brass, the upper coil as teal panels, and a sawtooth dorsal ridge along the front.
  box('coil front', POLISH, [2, 1.5, 1], [14, 6, 5]);
  box('coil east', POLISH, [10, 1.5, 5], [14, 6, 15]);
  box('coil back', POLISH, [2, 1.5, 11], [10, 6, 15]);
  box('coil west', POLISH, [2, 1.5, 5], [6, 5.25, 11]);
  box('belly front', 'edge', [2.25, 1.5, .75], [13.75, 2.25, 1]);
  panel('upper coil east', [9, 6, 7], [13, 9.5, 14]);
  panel('upper coil back', [4, 6, 10], [9, 9.5, 14]);
  panel('upper coil turn', [4, 5.25, 6.5], [7, 8, 10]);
  for (let i = 0; i < 5; i++) box(`ridge spike front ${i + 1}`, 'edge', [2.75 + i * 2.25, 6, 2.5], [3.75 + i * 2.25, 7 + (i % 2) * .5, 3.5]);
  // Tail rising off the east coil.
  box('tail', POLISH, [13, 6, 12], [15, 8.5, 15]);
  panel('tail tip', [14, 8.5, 13], [15.5, 11, 14.5]);
  box('tail spike', 'edge', [14.4, 11, 13.4], [15.1, 12.5, 14.1]);
  // Forelegs gripping the plinth's front edge.
  mirror('foreleg', POLISH, [3, 1.5, -1], [5, 4.5, 1.5]);
  mirror('claw', 'edge', [2.75, 1.5, -1.75], [5.25, 2.25, -1]);
  // Neck rising forward out of the front coil: teal panels with a brass throat and fins.
  panel('neck low', [5.5, 5, -2], [10.5, 10, 3]);
  panel('neck high', [6, 8, -5], [10, 12.5, -1]);
  box('throat', POLISH, [6.5, 6.5, -3], [9.5, 8.5, 0]);
  box('neck fin low', 'edge', [7.5, 10, -1], [8.5, 11.25, 2.5]);
  box('neck fin high', 'edge', [7.5, 12.5, -4.5], [8.5, 13.5, -1.5]);
  // Head: skull, brows, snout and nose, open jaw with teeth, eyes, horns, frills and whiskers.
  box('skull', POLISH, [5, 10, -10], [11, 14.25, -4.5]);
  mirror('brow', 'deck/fig_teal', [4.75, 13.25, -9.25], [6.5, 14.5, -6]);
  box('snout', POLISH, [6, 10, -14.5], [10, 13, -10]);
  box('nose', 'edge', [6.5, 11.75, -15], [9.5, 13.25, -14.5]);
  mirror('nostril', 'dark', [6.75, 12.25, -15.1], [7.5, 12.75, -15]);
  box('mouth', 'dark', [6.4, 9.75, -14], [9.6, 10, -6.5]);
  box('lower jaw', POLISH, [6.25, 8.25, -13.75], [9.75, 9.75, -6]);
  for (const z of [-13.25, -11.5, -9.75]) mirror(`tooth ${z}`, 'cream', [6.5, 9.25, z], [7, 10.25, z + .5]);
  mirror('eye', 'deck/fig_amber', [4.75, 12, -8.5], [5, 13, -7]);
  mirror('horn base', 'edge', [5.5, 14.25, -8.5], [6.75, 15, -4.5]);
  mirror('horn tip', 'edge', [5.6, 15, -5.5], [6.4, 16, -2]);
  mirrorPanel('frill', [3.5, 11.5, -5.5], [5, 14, -3.5]);
  mirror('whisker root', 'edge', [4.25, 10.25, -13], [6, 10.75, -12.5]);
  mirror('whisker', 'edge', [3.5, 9.25, -12.75], [4.25, 10.25, -8.5]);
}, 'figurehead');

model('figurehead_automaton', () => {
  box('plinth', 'deck/fig_rivet', [1, 0, 1], [15, 2, 16]);
  box('plinth band', 'deck/fig_teal', [.75, .5, .75], [15.25, 1.25, 16]);
  // Torso, teal chest plate and the dial.
  box('torso', 'deck/fig_rivet', [2.5, 2, 1], [13.5, 10, 15]);
  box('chest plate', 'deck/fig_teal', [4, 3, .5], [12, 9, 1]);
  box('dial bezel', 'edge', [6.5, 4.5, .25], [9.5, 7.5, .5]);
  box('dial', 'deck/fig_amber', [7, 5, 0], [9, 7, .25]);
  box('belt', 'deck/fig_brass', [2.25, 2, .75], [13.75, 3, 15.25]);
  for (const x of [4.5, 11]) box(`chest rivet ${x}`, 'edge', [x, 8, .25], [x + .5, 8.5, .5]);
  // Shoulders, arms reaching forward, elbows and fists.
  mirror('shoulder', 'deck/fig_brass', [.5, 6.5, 2], [3, 10.5, 10]);
  mirror('shoulder ridge', 'deck/fig_teal', [.25, 9.5, 2.5], [3.25, 10.25, 9.5]);
  for (const z of [3, 5.75, 8.5]) mirror(`shoulder rivet ${z}`, 'edge', [1.5, 10.5, z], [2, 10.75, z + .5]);
  mirror('upper arm', 'deck/fig_rivet', [.75, 3, 3], [2.75, 6.5, 7]);
  mirror('elbow', 'dark', [.5, 3, 2], [3, 4.75, 3.5]);
  mirror('forearm', 'deck/fig_brass', [.75, 2.5, -5], [2.75, 4.5, 2]);
  mirror('cuff', 'deck/fig_teal', [.5, 2.25, -5.5], [3, 4.75, -4.5]);
  mirror('fist', 'deck/fig_brass', [.5, 2, -8], [3, 5, -5.5]);
  mirror('knuckles', 'dark', [.75, 4.75, -7.75], [2.75, 5, -6]);
  // Collar, neck and head.
  box('collar', 'dark', [5, 10, 2.5], [11, 11, 11]);
  box('neck', 'post_iron', [6.5, 10.5, 3.5], [9.5, 11.5, 8]);
  box('head', 'deck/fig_rivet', [4.5, 11, -2], [11.5, 16, 6]);
  box('face plate', 'deck/fig_brass', [5, 11.5, -2.5], [11, 15.5, -2]);
  mirror('goggle socket', 'dark', [5.5, 13, -2.75], [7.75, 15, -2.5]);
  mirror('goggle', 'deck/fig_amber', [5.75, 13.25, -3], [7.5, 14.75, -2.75]);
  box('goggle bridge', 'edge', [7.75, 13.75, -2.75], [8.25, 14.25, -2.5]);
  for (let i = 0; i < 3; i++) box(`mouth slat ${i + 1}`, 'dark', [6.5, 11.75 + i * .6, -2.6], [9.5, 12.05 + i * .6, -2.5]);
  mirror('ear disc', 'edge', [4, 12.5, 0], [4.5, 14.5, 3]);
  mirror('ear bolt', 'dark', [3.75, 13.25, 1.25], [4, 13.75, 1.75]);
  box('crest', 'deck/fig_teal', [7.5, 15.5, -1.5], [8.5, 16, 5.5]);
  // Two exhaust stacks on the back.
  for (const x of [4, 10.5]) {
    box(`stack ${x}`, 'post_iron', [x, 10, 12], [x + 1.5, 14, 13.5]);
    box(`stack cap ${x}`, 'edge', [x - .25, 14, 11.75], [x + 1.75, 14.5, 13.75]);
  }
}, 'figurehead');

// ------------------------------------------------------------------------------------------------------------- rigging
model('rope_net', () => {
  box('net', 'deck/rope_net', [0, 0, 14.5], [16, 16, 14.5], { uv: { north: FULL, south: FULL } });
  // A quarter thimble at each corner: outer 1.75 px, inner 0.75 px round the corner point, so four nets close the ring.
  for (const [cx, cy] of [[0, 0], [16, 0], [0, 16], [16, 16]]) {
    const sx = cx ? -1 : 1, sy = cy ? -1 : 1, k = `${cy ? 'top' : 'bottom'} ${cx ? 'east' : 'west'}`;
    const span = (c, s, a, b) => [c + s * a, c + s * b].sort((p, q) => p - q);
    const [ax0, ax1] = span(cx, sx, .75, 1.75), [ay0, ay1] = span(cy, sy, 0, 1.75);
    const [bx0, bx1] = span(cx, sx, 0, .75), [by0, by1] = span(cy, sy, .75, 1.75);
    box(`thimble ${k} a`, 'deck/cable', [ax0, ay0, 14], [ax1, ay1, 15]);
    box(`thimble ${k} b`, 'deck/cable', [bx0, by0, 14], [bx1, by1, 15]);
  }
});

model('rope_ladder', () => {
  for (const x of [1, 13.5]) box(`side cable ${x}`, 'deck/cable', [x, 0, 14], [x + 1.5, 16, 15.5]);
  for (const y of [3, 11]) {
    box(`rung ${y}`, 'deck/rung', [2.5, y, 14.25], [13.5, y + 1.25, 15.25]);
    for (const x of [1, 13.5]) box(`seizing ${x} ${y}`, 'edge', [x - .25, y - .5, 13.75], [x + 1.75, y + 1.75, 15.75]);
  }
});

// ---------------------------------------------------------------------------------------------------------------- checks
const PIECES = ['ships_bell_swing'];
const PARTICLES = {
  nameplate: 'deck/nameplate_edge', ships_bell_base: 'deck/wrought_iron', ships_bell_swing: 'deck/bell_brass', ships_bell_inventory: 'deck/bell_brass',
  figurehead_eagle: 'deck/fig_polish', figurehead_dragon: 'deck/fig_polish', figurehead_automaton: 'deck/fig_brass',
  rope_net: 'deck/cable', rope_ladder: 'deck/cable',
};
/** Texture id for a material: bare names are palette_v2 tiles, foldered names are files under textures/block/. */
const texture = m => `skydock:block/${m.includes('/') ? m : 'palette_v2/' + m}`;
const FIGUREHEADS = ['figurehead_eagle', 'figurehead_dragon', 'figurehead_automaton'];
const SHAPES = { nameplate: [[1, 4, 15], [15, 12, 16]], rope_net: [[0, 0, 13], [16, 16, 16]], rope_ladder: [[0, 0, 13], [16, 16, 16]], ships_bell_base: [[2, 0, 2], [14, 16, 14]] };
const problems = [], CHECKS = { faces: {} };
for (const [id, cs] of Object.entries(models)) {
  CHECKS.faces[id] = cs.reduce((n, c) => n + Object.keys(c.faces).length, 0);
  if (!PARTICLES[id]) problems.push(`${id} has no particle texture`);
  for (const c of cs) {
    const lo = FIGUREHEADS.includes(id) ? [0, 0, -16] : [0, 0, 0];
    if ([0, 1, 2].some(i => c.from[i] < lo[i] || c.to[i] > 16)) problems.push(`${id} ${c.name} leaves its bounds`);
    for (const [d, f] of Object.entries(c.faces)) if (f.uv.some(v => v < 0 || v > 16)) problems.push(`${id} ${c.name} ${d} UV outside 0..16`);
    const s = SHAPES[id];
    if (s && [0, 1, 2].some(i => c.from[i] < s[0][i] - 1e-9 || c.to[i] > s[1][i] + 1e-9)) problems.push(`${id} ${c.name} leaves the shape box`);
  }
}
// The figureheads overhang only toward the bow, by at most a block, and the cell itself is filled (its bulk spans the cell).
for (const id of FIGUREHEADS) {
  const cs = models[id], minZ = Math.min(...cs.map(c => c.from[2]));
  CHECKS[`${id}Overhang`] = -minZ;
  const span = [0, 1, 2].map(i => [Math.min(...cs.map(c => Math.max(0, c.from[i]))), Math.max(...cs.map(c => c.to[i]))]);
  if (span.some(([a, b]) => b - a < 14)) problems.push(`${id} does not fill its cell: ${JSON.stringify(span)}`);
}
// The bell swings ±25 degrees about x through the pivot: sampled every 0.25 px through each bell box and every degree, no point
// may leave the cell or enter a base box (the shackle and pin, which hold the crown loop, excepted).
{
  const base = models.ships_bell_base.filter(b => !/shackle|hanger pin/.test(b.name)), eps = 1e-6, pts = [];
  for (const c of models.ships_bell_swing) {
    const n = [0, 1, 2].map(i => Math.max(1, Math.ceil((c.to[i] - c.from[i]) / .25)));
    for (let i = 0; i <= n[0]; i++) for (let j = 0; j <= n[1]; j++) for (let k = 0; k <= n[2]; k++)
      pts.push([c.from[0] + (c.to[0] - c.from[0]) * i / n[0], c.from[1] + (c.to[1] - c.from[1]) * j / n[1], c.from[2] + (c.to[2] - c.from[2]) * k / n[2], c.name]);
  }
  let reach = 0;
  for (let deg = -25; deg <= 25; deg++) {
    const r = deg * Math.PI / 180, cs = Math.cos(r), sn = Math.sin(r);
    for (const [x, y0, z0, name] of pts) {
      const y = PIVOT[1] + (y0 - PIVOT[1]) * cs - (z0 - PIVOT[2]) * sn, z = PIVOT[2] + (y0 - PIVOT[1]) * sn + (z0 - PIVOT[2]) * cs;
      reach = Math.max(reach, Math.abs(z - 8));
      if (y < 0 || y > 16 || z < 0 || z > 16) { problems.push(`ships_bell_swing ${name} leaves the cell at ${deg}`); break; }
      const hit = base.find(b => x > b.from[0] + eps && x < b.to[0] - eps && y > b.from[1] + eps && y < b.to[1] - eps && z > b.from[2] + eps && z < b.to[2] - eps);
      if (hit) { problems.push(`ships_bell_swing ${name} enters ${hit.name} at ${deg}`); break; }
    }
  }
  CHECKS.bellSwingReach = round(reach);   // the farthest any bell point gets from the cell's centre line in z
}
if (problems.length) throw new Error(problems.join('\n'));

export default models;
export { models, PIECES, PARTICLES, CHECKS, PIVOT, texture };
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify({ models, PIECES, PARTICLES, CHECKS }));
