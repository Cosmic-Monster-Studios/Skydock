/**
 * Landing-gear part geometry: the landing skid, the boarding ramp (its folded hatch and one gangway tread) and the mooring post.
 * Only axis-aligned boxes are used.
 *
 * Landing skid: twin forged-iron runners laid along Z (axis=z), their soles at y = 0 so they are the hull's lowest contact, each on
 * two cast-brass struts that rise to a mounting plate under the hull. Runners run the full cell, so skids in a row join into one runner.
 *
 * Boarding ramp: the folded gangway stowed against the hull, authored with the gangway running out north (its hatch face is z = 0).
 * An iron-bound housing with the timber gangway folded flat against its face, brass handrails laid along it, a hinge barrel along
 * the bottom edge and a latch at the top.
 *
 * Boarding ramp tread: one gangway step in the bottom half of its cell (y 0-8), running north: timber deck boards with grip cleats on
 * two iron-strapped bearers, with a low brass kerb along each edge (1.4 px above the collision box, so nothing drawn is walked through).
 *
 * Mooring post: a hammered copper bollard on a cast-iron foot, with an overhanging cap, a collar ring round the neck and a chain ring on top.
 */
const round = n => Math.round(n * 100000) / 100000;
const sets = {};
let parts = [];
const box = (name, material, from, to, extra) => parts.push({ name, material, from: from.map(round), to: to.map(round), ...extra });
const model = (id, fn) => { parts = []; fn(); sets[id] = parts; };
// Five contiguous strips make a stepped octagon without overlapping faces, centred on (8, 8); octXZ runs along Y.
const CUTS = [[-1, -.75, .6], [-.75, -.45, .85], [-.45, .45, 1], [.45, .75, .85], [.75, 1, .6]];
const octXZ = (name, material, r, y0, y1, extra) => CUTS.forEach(([a, b, w], i) => box(`${name} ${i + 1}`, material, [8 - r * w, y0, 8 + r * a], [8 + r * w, y1, 8 + r * b], extra));

model('landing_skid', () => {
  box('mounting plate', 'skid_brass', [1, 14, 1], [15, 16, 15]);
  for (const [x, z] of [[2, 2], [13, 2], [2, 13], [13, 13]]) box(`plate bolt ${x} ${z}`, 'edge', [x, 13.6, z], [x + 1, 14, z + 1]);
  for (const cx of [4, 12]) {
    // The runner: a rounded bar, widest at its middle, with a polished wear strip on its sole.
    box(`runner core ${cx}`, 'skid_iron', [cx - 1.5, 0, 0], [cx + 1.5, 3, 16]);
    box(`runner flank ${cx}`, 'skid_iron', [cx - 2, .6, 0], [cx + 2, 2.4, 16]);
    box(`runner rail ${cx}`, 'bunker_iron', [cx - 1, 3, 0], [cx + 1, 3.5, 16]);
    for (const z of [3, 11]) {
      box(`strut ${cx} ${z}`, 'skid_brass', [cx - .75, 3.5, z], [cx + .75, 14, z + 2]);
      box(`strut foot ${cx} ${z}`, 'skid_brass', [cx - 2.3, .4, z - .3], [cx + 2.3, 3.8, z + 2.3]);
      box(`foot bolt ${cx} ${z}`, 'edge', [cx - 2.5, 1.6, z + .6], [cx + 2.5, 2.4, z + 1.4]);
      box(`strut knee ${cx} ${z}`, 'skid_brass', [cx - 1.1, 12.4, z - .4], [cx + 1.1, 14, z + 2.4]);
    }
  }
  // Iron tie bars brace the two runners' struts against each other.
  for (const z of [3.5, 11.5]) box(`tie bar ${z}`, 'bunker_iron', [4.75, 8, z], [11.25, 9, z + 1]);
});

model('boarding_ramp', () => {
  box('housing', 'ramp_hatch', [0, 0, 2], [16, 16, 16]);
  box('frame left', 'ramp_hatch', [0, 0, 0], [1.5, 16, 2]);
  box('frame right', 'ramp_hatch', [14.5, 0, 0], [16, 16, 2]);
  box('frame head', 'ramp_hatch', [1.5, 14.5, 0], [14.5, 16, 2]);
  box('folded gangway', 'ramp_timber', [1.5, 2, .8], [14.5, 14.5, 2]);
  // The hinge barrel along the bottom edge, with knuckles.
  box('hinge barrel', 'bunker_iron', [1.5, 0, .2], [14.5, 2, 2]);
  for (const x of [1.5, 5.5, 9.5, 13]) box(`hinge knuckle ${x}`, 'edge', [x, 0, 0], [x + 1.5, 2.1, 2]);
  // Grip cleats across the folded boards.
  for (const y of [4.5, 8, 11.5]) box(`cleat ${y}`, 'wood', [3.5, y, .4], [12.5, y + .7, .8]);
  // Brass handrails folded flat along the gangway, on stanchion feet.
  for (const x of [2, 13]) {
    box(`handrail ${x}`, 'conduit_brass', [x, 2.5, 0], [x + 1, 13.5, .6]);
    for (const y of [3, 12]) box(`stanchion ${x} ${y}`, 'bunker_brass', [x - .3, y, .2], [x + 1.3, y + 1, .8]);
  }
  box('latch', 'bunker_brass', [7, 12.5, .1], [9, 14.5, .8]);
  box('latch ring', 'edge', [7.4, 11.4, 0], [8.6, 12.5, .4]);
});

model('boarding_ramp_tread', () => {
  box('deck boards', 'ramp_timber', [0, 5, 0], [16, 8, 16]);
  // Two iron-strapped bearers carry the boards, set in from the edges so each step reads as a plank, not a crate.
  for (const x of [2.5, 11.5]) {
    box(`bearer ${x}`, 'ramp_hatch', [x, 1.5, 0], [x + 2, 5, 16]);
    box(`bearer strap ${x}`, 'bunker_iron', [x - .2, 3, 7], [x + 2.2, 5, 9]);
  }
  // A low brass kerb along each edge, on bolted feet.
  for (const x of [0, 15]) {
    box(`kerb ${x}`, 'conduit_brass', [x, 8, 0], [x + 1, 9, 16]);
    for (const z of [3, 12]) box(`kerb foot ${x} ${z}`, 'edge', [x ? x - .1 : 0, 6.5, z], [x ? 16 : 1.1, 8, z + 1]);
  }
  for (const z of [1.5, 9.5]) box(`cleat ${z}`, 'bunker_soot', [1, 8, z], [15, 8.6, z + 1]);
});

model('mooring_post', () => {
  box('foot plate', 'post_iron', [2, 0, 2], [14, 1.5, 14]);
  for (const [x, z] of [[2.6, 2.6], [12.4, 2.6], [2.6, 12.4], [12.4, 12.4]]) box(`foot bolt ${x} ${z}`, 'edge', [x, 1.5, z], [x + 1, 2, z + 1]);
  octXZ('base flare', 'post_iron', 4.6, 1.5, 3);
  octXZ('copper column', 'post_copper', 3.5, 3, 12);
  octXZ('neck collar', 'post_iron', 3.9, 9, 10);
  octXZ('cap', 'post_copper', 4.3, 12, 14);
  octXZ('dome', 'post_copper', 3.2, 14, 15.2);
  octXZ('crown knob', 'bunker_brass', 1.4, 15.2, 16);
  // A chain ring lying on top of the cap, round the knob.
  box('ring north', 'post_iron', [5.5, 15.2, 5.5], [10.5, 16, 6.3]);
  box('ring south', 'post_iron', [5.5, 15.2, 9.7], [10.5, 16, 10.5]);
  box('ring west', 'post_iron', [5.5, 15.2, 6.3], [6.3, 16, 9.7]);
  box('ring east', 'post_iron', [9.7, 15.2, 6.3], [10.5, 16, 9.7]);
  // A short length of chain hanging from the collar on the north side.
  for (const [i, y] of [[0, 7.6], [1, 6.2], [2, 4.8]]) box(`chain link ${i}`, 'post_iron', i % 2 ? [7.7, y, 4.2] : [7.4, y, 4.3], i % 2 ? [8.3, y + 1.6, 4.5] : [8.6, y + 1.6, 4.4]);
});

export default sets;
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify(sets));
