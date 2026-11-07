/**
 * Handling part geometry: the rudder fin and the stabiliser, each a static base and the moving piece its part renderer draws over it.
 * Every model faces north (-Z). Only axis-aligned boxes are used.
 *
 * Rudder fin: the static spar, hinge and short fixed leading section stay inside the collision plate box(6, 0, 0, 10, 16, 16).
 * The vane turns about the vertical hinge axis at (x 8, z 8) and is authored at rest, trailing straight aft from z = 8 to z = 16, full height.
 *
 * Stabiliser: a brass gimbal cage filling the cell, two crossed hoops hung from a plus-shaped top bar. The gyro spins about the vertical axis
 * through (8, 8) and stays inside box(2, 2, 2, 14, 14, 14); its axle ends meet the hoops' top and bottom bearings.
 */
const round = n => Math.round(n * 100000) / 100000;
const sets = {};
let parts = [];
const box = (name, material, from, to) => parts.push({ name, material, from: from.map(round), to: to.map(round) });
const model = (id, fn) => { parts = []; fn(); sets[id] = parts; };
// Five contiguous strips make a stepped octagon in the XZ plane without overlapping faces.
const CUTS = [[-1, -.75, .6], [-.75, -.45, .85], [-.45, .45, 1], [.45, .75, .85], [.75, 1, .6]];
const octXZ = (name, material, r, y0, y1) => CUTS.forEach(([a, b, w], i) => box(`${name} ${i + 1}`, material, [8 - r * w, y0, 8 + r * a], [8 + r * w, y1, 8 + r * b]));

model('rudder_fin', () => {
  box('cast heel shoe', 'dark', [6, 0, .5], [10, 1.2, 8]);
  for (const z of [1.2, 6.2]) for (const x of [6.3, 9.1]) box(`shoe bolt ${x} ${z}`, 'edge', [x, 1.2, z], [x + .6, 1.45, z + .6]);
  // The brass spar stands just ahead of the hinge axis; the vane's hinge tube sits behind it.
  box('brass spar', 'brass', [7, 1.2, 6.5], [9, 15.4, 8]);
  box('spar crown cap', 'edge', [6.8, 15.4, 6.3], [9.2, 16, 8]);
  for (const y of [1.6, 7.2, 12.8]) {
    box(`hinge strap ${y}`, 'dark', [6.5, y, 6], [9.5, y + 1.6, 8]);
    for (const x of [6.3, 9.5]) box(`hinge strap rivet ${x} ${y}`, 'edge', [x, y + .5, 6.7], [x + .2, y + 1.1, 7.3]);
  }
  // Swept leading section: teal canvas steps back as it rises, each step capped by a brass leading edge.
  const steps = [[1.2, 5, 1.5], [5, 9, 2.6], [9, 12.6, 3.7], [12.6, 15.4, 4.8]];
  for (const [y0, y1, z] of steps) {
    box(`leading canvas ${y0}`, 'teal', [7.4, y0, z + .6], [8.6, y1, 6.5]);
    box(`leading edge cap ${y0}`, 'brass', [7.15, y0, z], [8.85, y1, z + .6]);
  }
  for (const [y, z] of [[4.6, 2.1], [8.6, 3.2], [12.2, 4.3]]) box(`canvas rib ${y}`, 'brass', [7.25, y, z], [8.75, y + .4, 6.5]);
  box('leading canvas hem', 'canvas', [7.3, 1.2, 2.1], [8.7, 1.5, 6.5]);
});

model('rudder_fin_vane', () => {
  box('vane hinge tube', 'brass', [7.3, 0, 8], [8.7, 16, 9.2]);
  box('vane canvas', 'teal', [7.5, .7, 9.2], [8.5, 15.3, 15.4]);
  box('vane top bar', 'brass', [7.35, 15.3, 9.2], [8.65, 16, 15.4]);
  box('vane foot bar', 'brass', [7.35, 0, 9.2], [8.65, .7, 15.4]);
  box('vane trailing edge', 'edge', [7.35, 0, 15.4], [8.65, 16, 16]);
  for (const z of [11.3, 13.5]) box(`vane batten ${z}`, 'brass', [7.35, .7, z], [8.65, 15.3, z + .4]);
  for (const y of [5.2, 10.4]) box(`vane canvas seam ${y}`, 'canvas', [7.45, y, 9.2], [8.55, y + .25, 15.4]);
  for (const y of [.15, 15.45]) for (const z of [10, 14.6]) box(`vane frame rivet ${y} ${z}`, 'dark', [7.2, y, z], [8.8, y + .4, z + .4]);
});

/** A stepped octagonal hoop of outer half-size 7 and inner half-size 6 about (8, 8), in the XY plane (`plane` 'xy') or the ZY plane. */
const hoop = (name, plane) => {
  const put = (part, x0, y0, x1, y1) => plane === 'xy'
    ? box(`${name} ${part}`, 'brass', [x0, y0, 7.4], [x1, y1, 8.6])
    : box(`${name} ${part}`, 'brass', [7.4, y0, x0], [8.6, y1, x1]);
  put('top', 3.5, 14, 12.5, 15);
  put('bottom', 3.5, 1, 12.5, 2);
  put('side a', 1, 3.5, 2, 12.5);
  put('side b', 14, 3.5, 15, 12.5);
  for (const [x, y] of [[2, 2], [12.5, 2], [2, 12.5], [12.5, 12.5]]) put(`corner ${x} ${y}`, x, y, x + 1.5, y + 1.5);
  const boss = (x0, x1) => plane === 'xy'
    ? box(`${name} pivot boss ${x0}`, 'dark', [x0, 7.3, 7.3], [x1, 8.7, 8.7])
    : box(`${name} pivot boss ${x0}`, 'dark', [7.3, 7.3, x0], [8.7, 8.7, x1]);
  boss(.6, 1); boss(15, 15.4);
};

model('stabiliser', () => {
  box('cast plinth', 'dark', [0, 0, 0], [16, 1, 16]);
  for (const x of [0, 14.5]) for (const z of [0, 14.5]) {
    box(`corner post ${x} ${z}`, 'brass', [x || .15, 1, z || .15], [x ? 15.85 : 1.5, 15, z ? 15.85 : 1.5]);
    for (const y of [2.5, 12.5]) box(`corner post band ${x} ${z} ${y}`, 'dark', [x ? x - .15 : 0, y, z ? z - .15 : 0], [x ? 16 : 1.65, y + .6, z ? 16 : 1.65]);
    box(`plinth bolt ${x} ${z}`, 'edge', [x === 0 ? 1.7 : 13.7, 1, z === 0 ? 1.7 : 13.7], [x === 0 ? 2.3 : 14.3, 1.25, z === 0 ? 2.3 : 14.3]);
  }
  box('top rail north', 'brass', [0, 15, 0], [16, 16, 1.5]);
  box('top rail south', 'brass', [0, 15, 14.5], [16, 16, 16]);
  box('top rail west', 'brass', [0, 15, 1.5], [1.5, 16, 14.5]);
  box('top rail east', 'brass', [14.5, 15, 1.5], [16, 16, 14.5]);
  box('top cross bar east-west', 'brass', [1.5, 15.2, 7.4], [14.5, 15.8, 8.6]);
  box('top cross bar north-south', 'brass', [7.4, 15.2, 1.5], [8.6, 15.8, 7.4]);
  box('top cross bar north-south aft', 'brass', [7.4, 15.2, 8.6], [8.6, 15.8, 14.5]);
  box('top bearing housing', 'dark', [7, 15, 7], [9, 16, 9]);
  box('base bearing housing', 'dark', [6.5, 1, 6.5], [9.5, 1.8, 9.5]);
  hoop('fore-aft hoop', 'xy');
  hoop('athwart hoop', 'zy');
});

model('stabiliser_gyro', () => {
  box('gyro axle', 'brass', [7.3, 2, 7.3], [8.7, 14, 8.7]);
  box('lower axle collar', 'edge', [7, 2, 7], [9, 2.6, 9]);
  box('upper axle collar', 'edge', [7, 13.4, 7], [9, 14, 9]);
  octXZ('teal rotor', 'teal', 5.6, 6.6, 9.4);
  octXZ('brass rotor rim', 'brass', 5.8, 7.6, 8.4);
  octXZ('upper hub', 'dark', 1.8, 9.4, 10.6);
  octXZ('lower hub', 'dark', 1.8, 5.4, 6.6);
  // Two unlike marks on the rotor's top face make the spin readable.
  box('rotor spin mark', 'edge', [7.4, 9.4, 3.2], [8.6, 9.65, 5.4]);
  box('rotor counter mark', 'dark', [7.6, 9.4, 10.8], [8.4, 9.65, 12.6]);
});

export default sets;
