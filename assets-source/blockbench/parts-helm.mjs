/**
 * Engine telegraph geometry: the static cabinet and dial, and the two moving pieces the part renderer draws over it.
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

export default sets;
