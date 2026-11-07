/**
 * Lift and fuel part geometry: the aether envelope, the fuel bunker and the needle its part renderer turns over the bunker's gauge.
 * Every model faces north (-Z). Only axis-aligned boxes are used.
 *
 * Aether envelope: one full cube in quilted silk. Its six faces cull against neighbours, so a wall of envelopes reads as one quilted bag.
 *
 * Fuel bunker: a riveted iron drum on a cast plinth with a brass filler hatch on top and a feed pipe out of the back.
 * It wears its own weathered textures (bunker_iron, bunker_soot, bunker_brass, bunker_dial, bunker_plate) rather than the flat palette.
 * The gauge sits on the drum's flat front face; its centre is (8, 9) and its face plane is z = 1. The needle piece is authored
 * pointing straight up (the half-full mark). Seen from the front, empty (red) is lower left (east, high x) and full (green) lower right and turns about the Z axis through (8, 9) in front of the face.
 */
const round = n => Math.round(n * 100000) / 100000;
const sets = {};
let parts = [];
const box = (name, material, from, to, extra) => parts.push({ name, material, from: from.map(round), to: to.map(round), ...extra });
const model = (id, fn) => { parts = []; fn(); sets[id] = parts; };
// Five contiguous strips make a stepped octagon in the XZ plane without overlapping faces.
const CUTS = [[-1, -.75, .6], [-.75, -.45, .85], [-.45, .45, 1], [.45, .75, .85], [.75, 1, .6]];
const octXZ = (name, material, r, y0, y1) => CUTS.forEach(([a, b, w], i) => box(`${name} ${i + 1}`, material, [8 - r * w, y0, 8 + r * a], [8 + r * w, y1, 8 + r * b]));

model('aether_envelope', () => box('quilted silk bag', 'silk', [0, 0, 0], [16, 16, 16], { cullface: true }));

model('fuel_bunker', () => {
  box('cast plinth', 'bunker_soot', [1, 0, 1], [15, 1, 15]);
  for (const x of [.6, 12.4]) for (const z of [.6, 12.4]) box(`plinth foot ${x} ${z}`, 'bunker_soot', [x, 0, z], [x + 3, 1.4, z + 3]);
  for (const x of [1.4, 14]) for (const z of [1.4, 14]) box(`foot bolt ${x} ${z}`, 'edge', [x, 1.4, z], [x + .6, 1.65, z + .6]);
  octXZ('iron drum', 'bunker_iron', 6.5, 1, 14.4);
  // Riveted seams where the drum's flat faces meet.
  for (const [x, z] of [[3.6, 2.4], [11.8, 2.4], [3.6, 13], [11.8, 13]]) {
    box(`seam strap ${x} ${z}`, 'bunker_soot', [x, 1, z], [x + .6, 14.4, z + .6]);
    for (const y of [5, 7.4, 9.8]) box(`seam rivet ${x} ${z} ${y}`, 'edge', [x - .05, y, z - .05], [x + .65, y + .4, z + .65]);
  }
  for (const y of [2.4, 12.8]) {
    octXZ(`drum hoop ${y}`, 'bunker_soot', 6.8, y, y + 1);
    for (const x of [4.6, 7.7, 10.8]) {
      box(`hoop rivet front ${y} ${x}`, 'edge', [x, y + .3, .95], [x + .5, y + .7, 1.2]);
      box(`hoop rivet back ${y} ${x}`, 'edge', [x, y + .3, 14.8], [x + .5, y + .7, 15.05]);
    }
    for (const z of [4.6, 7.7, 10.8]) box(`hoop rivet west ${y} ${z}`, 'edge', [.95, y + .3, z], [1.2, y + .7, z + .5]);
  }
  octXZ('drum shoulder', 'bunker_soot', 6.1, 14.4, 15);
  for (const x of [2.6, 12.6]) { box(`lifting lug ${x}`, 'edge', [x, 15, 7.4], [x + .8, 15.9, 8.6]); box(`lug eye ${x}`, 'bunker_soot', [x + .1, 15.25, 7.7], [x + .7, 15.65, 8.3]); }
  // Filler hatch: a brass lid ringed with bolts, a hand-wheel on a short stem, and a hinge at the back.
  octXZ('brass filler hatch', 'bunker_brass', 3.6, 15, 15.5);
  for (const [x, z] of [[5, 7.7], [10.4, 7.7], [7.7, 5], [7.7, 10.4]]) box(`hatch bolt ${x} ${z}`, 'bunker_soot', [x, 15.5, z], [x + .6, 15.75, z + .6]);
  box('wheel stem', 'bunker_soot', [7.7, 15.5, 7.7], [8.3, 15.9, 8.3]);
  box('wheel rim north', 'edge', [6.5, 15.9, 6.5], [9.5, 16, 6.9]);
  box('wheel rim south', 'edge', [6.5, 15.9, 9.1], [9.5, 16, 9.5]);
  box('wheel rim west', 'edge', [6.5, 15.9, 6.9], [6.9, 16, 9.1]);
  box('wheel rim east', 'edge', [9.1, 15.9, 6.9], [9.5, 16, 9.1]);
  box('wheel spoke', 'edge', [7.8, 15.9, 6.9], [8.2, 16, 9.1]);
  box('wheel spoke cross', 'edge', [6.9, 15.9, 7.8], [9.1, 16, 8.2]);
  box('hatch hinge', 'bunker_soot', [6.5, 15, 11.6], [9.5, 15.8, 12.4]);
  // Coal chute on the east face: a hooded mouth with a hinged brass flap.
  box('chute hood', 'bunker_soot', [14.3, 7.4, 5.6], [15.6, 11.8, 10.4]);
  box('chute mouth', 'bunker_brass', [15.6, 8, 6], [16, 11.2, 10]);
  box('chute flap hinge', 'edge', [15.5, 11.2, 6.2], [16, 11.6, 9.8]);
  box('chute flap handle', 'edge', [15.95, 8.6, 7.6], [16.2, 9, 8.4]);
  // Gauge: a brass bezel ring standing proud of the drum's front face, with an enamel dial recessed inside it; the scale, its red-amber-green bands and the glass glint are painted in bunker_dial.
  box('gauge bezel top', 'bunker_brass', [4.75, 11.25, .6], [11.25, 12.25, 1.5]);
  box('gauge bezel bottom', 'bunker_brass', [4.75, 5.75, .6], [11.25, 6.75, 1.5]);
  box('gauge bezel west', 'bunker_brass', [4.75, 6.75, .6], [5.75, 11.25, 1.5]);
  box('gauge bezel east', 'bunker_brass', [10.25, 6.75, .6], [11.25, 11.25, 1.5]);
  for (const [x, y] of [[4.95, 11.55], [10.65, 11.55], [4.95, 6.05], [10.65, 6.05]]) box(`bezel screw ${x} ${y}`, 'bunker_soot', [x, y, .5], [x + .4, y + .4, .6]);
  box('gauge dial', 'bunker_dial', [5.75, 6.75, 1], [10.25, 11.25, 1.5]);
  box('gauge sense tube', 'bunker_brass', [7.6, 12.25, .9], [8.4, 12.8, 1.4]);
  box('nameplate', 'bunker_plate', [5.6, 3.6, 1], [10.4, 5.4, 1.2]);
  // Feed pipe: out of the back, an elbow down to a stop valve at the plinth.
  box('feed pipe flange', 'bunker_soot', [6.6, 3.6, 14.2], [9.4, 6.4, 14.7]);
  box('feed pipe elbow', 'bunker_brass', [7, 1.4, 14.4], [9, 6, 16]);
  box('stop valve body', 'bunker_soot', [6.7, 2, 14.2], [9.3, 3.4, 16]);
  box('stop valve wheel', 'amber', [7.2, 3.4, 15.4], [8.8, 3.7, 16]);
});

model('fuel_bunker_needle', () => {
  box('needle hub', 'bunker_brass', [7.5, 8.5, .6], [8.5, 9.5, .95]);
  box('needle', 'teal', [7.8, 9.5, .7], [8.2, 10.7, .9]);
  box('needle tail', 'teal', [7.85, 8.1, .7], [8.15, 8.5, .9]);
});

export default sets;
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify(sets));
