/**
 * Helm part geometry: the engine telegraph and the instrument panel, each a static base and the moving pieces its part renderer draws over it.
 *
 * Engine telegraph: the static cabinet and dial, and the two moving pieces the part renderer draws over it.
 * North (-Z) is the operator-facing side, as for the helm. The cabinet stays inside box(3, 0, 3, 13, 16, 13).
 * Pivots, in block units, match EngineTelegraphRenderer: the pointer turns about (8, 11) on the dial face, the lever about (8, 9.5, 11.5).
 * Both pieces are authored at rest (STOP): the pointer straight up, the lever upright. Only axis-aligned boxes are used.
 */
const round = n => Math.round(n * 100000) / 100000;
const sets = {};
let parts = [];
const box = (name, material, from, to) => parts.push({ name, material, from: from.map(round), to: to.map(round) });
const model = (id, fn) => { parts = []; fn(); sets[id] = parts; };
const POINTER = [8, 11], DIAL_SECTORS = [-75, -45, -15, 15, 45, 75];
const SECTOR_MATERIAL = ['leather', 'iron', 'teal', 'brass', 'edge', 'amber'];
/** A point on the dial face, `angle` degrees clockwise from straight up as the operator sees it (ahead is toward -X). */
const onDial = (r, angle) => [POINTER[0] - r * Math.sin(angle * Math.PI / 180), POINTER[1] + r * Math.cos(angle * Math.PI / 180)];

model('engine_telegraph', () => {
  box('cast foot', 'dark', [3.5, 0, 3.5], [12.5, 1.4, 12.5]);
  box('foot iron lip', 'iron', [3.9, 1.4, 3.9], [12.1, 1.9, 12.1]);
  for (const x of [3.7, 11.7]) for (const z of [3.7, 11.7]) box(`foot brass stud ${x} ${z}`, 'brass', [x, 1.4, z], [x + .6, 1.7, z + .6]);
  box('enamel column', 'teal', [5, 1.9, 5], [11, 6.9, 10]);
  box('lower brass band', 'brass', [4.8, 2.6, 4.8], [11.2, 3.1, 10.2]);
  box('upper brass band', 'brass', [4.8, 6.2, 4.8], [11.2, 6.7, 10.2]);
  box('brass nameplate', 'brass', [6, 3.7, 4.8], [10, 5.6, 5]);
  box('nameplate engraved inset', 'dark', [6.4, 4.1, 4.75], [9.6, 5.2, 4.8]);
  // The dial housing is an octagon of two crossed boxes, with a cream face and a brass bezel in front.
  box('housing wide core', 'teal', [4, 8.2, 5.4], [12, 13.8, 7.5]);
  box('housing tall core', 'teal', [5.2, 7, 5.4], [10.8, 15, 7.5]);
  box('dial face wide', 'cream', [4.3, 8.5, 5], [11.7, 13.5, 5.4]);
  box('dial face tall', 'cream', [5.4, 7.3, 5], [10.6, 14.7, 5.4]);
  box('bezel top', 'brass', [5.2, 14.7, 4.9], [10.8, 15.1, 5.5]);
  box('bezel bottom', 'brass', [5.2, 6.9, 4.9], [10.8, 7.3, 5.5]);
  box('bezel left', 'brass', [4, 8.3, 4.9], [4.4, 13.7, 5.5]);
  box('bezel right', 'brass', [11.6, 8.3, 4.9], [12, 13.7, 5.5]);
  DIAL_SECTORS.forEach((angle, i) => {
    const [x, y] = onDial(3, angle);
    box(`sector ${i} label`, SECTOR_MATERIAL[i], [x - .45, y - .45, 4.8], [x + .45, y + .45, 5]);
  });
  for (let a = -90; a <= 90; a += 30) {
    const [x, y] = onDial(3.75, a);
    box(`sector tick ${a}`, 'dark', [x - .2, y - .2, 4.85], [x + .2, y + .2, 5]);
  }
  box('pilot lamp collar', 'brass', [7, 15.1, 5.5], [9, 15.3, 7]);
  box('pilot lamp', 'amber', [7.3, 15.3, 5.7], [8.7, 16, 6.8]);
  // Rear saddle and cheeks carry the lever pin at (8, 9.5, 11.5).
  box('lever saddle', 'dark', [6, 1.9, 10.4], [10, 3.4, 12.6]);
  box('lever cheek left', 'iron', [6.5, 3.4, 10.6], [7.1, 11, 12.4]);
  box('lever cheek right', 'iron', [8.9, 3.4, 10.6], [9.5, 11, 12.4]);
  box('lever pin', 'brass', [6.4, 9.2, 11.2], [9.6, 9.8, 11.8]);
});

model('engine_telegraph_lever', () => {
  box('lever rod', 'iron', [7.5, 6, 11], [8.5, 14.2, 12]);
  box('lever hub collar', 'brass', [7.2, 9, 11], [8.8, 10, 12]);
  box('ahead handle grip', 'leather', [7.25, 11.4, 10.75], [8.75, 14.6, 12.25]);
  box('ahead handle knob', 'brass', [7.1, 14.6, 10.6], [8.9, 15.3, 12.4]);
  box('astern handle grip', 'leather', [7.25, 6.8, 10.75], [8.75, 8.4, 12.25]);
  box('astern handle knob', 'brass', [7.1, 6, 10.6], [8.9, 6.8, 12.4]);
});

model('engine_telegraph_pointer', () => {
  box('needle shaft', 'dark', [7.6, 11, 4.45], [8.4, 13.2, 4.8]);
  box('needle point', 'dark', [7.75, 13.2, 4.45], [8.25, 14.2, 4.8]);
  box('needle amber tip', 'amber', [7.8, 14.2, 4.45], [8.2, 14.6, 4.8]);
  box('needle tail', 'dark', [7.7, 9.8, 4.45], [8.3, 11, 4.8]);
  box('needle hub', 'brass', [7.4, 10.4, 4.3], [8.6, 11.6, 4.9]);
});

/**
 * Instrument panel: a dark enamel panel in a brass frame, facing north (-Z) and standing against the block's south edge, inside
 * box(1, 1, 12, 15, 15, 16). Three cream dials sit in it, the speed and the fuel dial above the heading dial, with an amber altitude window beside
 * the heading dial; a glass pane (the cutout layer) covers them all. Dial centres, in block units, match InstrumentPanelRenderer:
 * speed (5, 10.6), fuel (11, 10.6), heading (5, 4.6); the counter's digits are written at z = 12.9 over the window centred at (11, 4.6).
 * The needle piece is authored at rest, pointing straight up from (8, 8), and the renderer turns it about each dial centre.
 */
const PANEL_DIALS = { speed: [5, 10.6], fuel: [11, 10.6], heading: [5, 4.6] };
const DIAL_R = 2.6;
/** A point on a dial of centre `c`, `angle` degrees clockwise from straight up as the operator sees it (ahead is toward -X). */
const onDialOf = (c, r, angle) => [c[0] - r * Math.sin(angle * Math.PI / 180), c[1] + r * Math.cos(angle * Math.PI / 180)];

model('instrument_panel', () => {
  box('enamel back plate', 'dark', [2, 2, 13], [14, 14, 16]);
  box('frame bottom', 'brass', [1, 1, 12.2], [15, 2, 16]);
  box('frame top', 'brass', [1, 14, 12.2], [15, 15, 16]);
  box('frame left', 'brass', [1, 2, 12.2], [2, 14, 16]);
  box('frame right', 'brass', [14, 2, 12.2], [15, 14, 16]);
  for (const x of [1.3, 13.4]) for (const y of [1.3, 13.4]) box(`frame stud ${x} ${y}`, 'edge', [x, y, 12], [x + 1.3, y + 1.3, 12.2]);
  for (const [name, [cx, cy]] of Object.entries(PANEL_DIALS)) {
    box(`${name} dial face wide`, 'cream', [cx - DIAL_R, cy - 1.6, 12.9], [cx + DIAL_R, cy + 1.6, 13.1]);
    box(`${name} dial face tall`, 'cream', [cx - 1.6, cy - DIAL_R, 12.9], [cx + 1.6, cy + DIAL_R, 13.1]);
    box(`${name} bezel top`, 'brass', [cx - 1.6, cy + DIAL_R, 12.75], [cx + 1.6, cy + DIAL_R + .25, 13.1]);
    box(`${name} bezel bottom`, 'brass', [cx - 1.6, cy - DIAL_R - .25, 12.75], [cx + 1.6, cy - DIAL_R, 13.1]);
    box(`${name} bezel left`, 'brass', [cx - DIAL_R - .25, cy - 1.6, 12.75], [cx - DIAL_R, cy + 1.6, 13.1]);
    box(`${name} bezel right`, 'brass', [cx + DIAL_R, cy - 1.6, 12.75], [cx + DIAL_R + .25, cy + 1.6, 13.1]);
  }
  // Speed and fuel: seven ticks over the needle's 270 degree sweep, the fuel dial's empty end in amber.
  for (const name of ['speed', 'fuel']) for (let i = 0; i < 7; i++) {
    const [x, y] = onDialOf(PANEL_DIALS[name], 2.1, -135 + 45 * i);
    box(`${name} tick ${i}`, name === 'fuel' && i === 0 ? 'amber' : 'dark', [x - .2, y - .2, 12.8], [x + .2, y + .2, 12.9]);
  }
  // Heading: eight compass points on a fixed card, north in amber.
  for (let i = 0; i < 8; i++) {
    const [x, y] = onDialOf(PANEL_DIALS.heading, 2.1, 45 * i), half = i % 2 ? .2 : .3;
    box(`heading mark ${i}`, i === 0 ? 'amber' : 'dark', [x - half, y - half, 12.8], [x + half, y + half, 12.9]);
  }
  // The altitude window: three amber digits are written over it at z = 12.9.
  box('counter window', 'dark', [8.2, 3.2, 12.95], [13.8, 6, 13.1]);
  box('counter rim top', 'brass', [8, 6, 12.75], [14, 6.2, 13.1]);
  box('counter rim bottom', 'brass', [8, 3, 12.75], [14, 3.2, 13.1]);
  box('counter rim left', 'brass', [8, 3.2, 12.75], [8.2, 6, 13.1]);
  box('counter rim right', 'brass', [13.8, 3.2, 12.75], [14, 6, 13.1]);
  box('glass pane', 'glass', [2, 2, 12.3], [14, 14, 12.4]);
});

model('instrument_panel_needle', () => {
  box('needle shaft', 'teal', [7.65, 8, 12.5], [8.35, 9.8, 12.85]);
  box('needle point', 'teal', [7.8, 9.8, 12.5], [8.2, 10.4, 12.85]);
  box('needle tail', 'dark', [7.75, 7, 12.5], [8.25, 8, 12.85]);
  box('needle hub', 'brass', [7.4, 7.4, 12.45], [8.6, 8.6, 12.9]);
});

export default sets;
