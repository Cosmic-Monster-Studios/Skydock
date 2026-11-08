/**
 * Flight-feel part geometry: the brass conduit (core, arm, inventory and the glow sleeve), the smokestack (segment and capped top)
 * and the speed pennant (mast mount and one streamer segment). Only axis-aligned boxes are used.
 *
 * Brass conduit: a slim square brass pipe on the cell's centre line. The core is the joint: a brass box frame round a glass inspection
 * cube. Each arm is authored pointing north (z 0-5) and the multipart blockstate turns it to the other five faces.
 * brass_conduit_glow is a cube 0.25 px proud of the glass's outer faces; every face is tinted, so the renderer colours it.
 *
 * Smokestack: a riveted iron funnel on the cell's centre line that runs the full height, so stacked segments read as one chimney.
 * smokestack_top is the same funnel with a flared cap and a sooty mouth.
 *
 * Speed pennant: a brass mast mount whose finial sits at (8, 15, 8), the point the streamer hangs from.
 * speed_pennant_segment is one plain streamer panel authored along +Z from its joint at (8, 8, 0) to the next joint at (8, 8, 3.2)
 * (0.2 block, 1/7 of the full 1.4-block streamer); the renderer turns +Z toward the next joint and stretches Z to the joint gap.
 * Panels meet end to end and never overlap. speed_pennant_tip is the same panel with a forked end, drawn as the last segment.
 */
const round = n => Math.round(n * 100000) / 100000;
const sets = {};
let parts = [];
const box = (name, material, from, to, extra) => parts.push({ name, material, from: from.map(round), to: to.map(round), ...extra });
const model = (id, fn) => { parts = []; fn(); sets[id] = parts; };
// Five contiguous strips make a stepped octagon without overlapping faces; octXZ runs along Y, octXY along Z.
const CUTS = [[-1, -.75, .6], [-.75, -.45, .85], [-.45, .45, 1], [.45, .75, .85], [.75, 1, .6]];
const octXZ = (name, material, r, y0, y1, extra) => CUTS.forEach(([a, b, w], i) => box(`${name} ${i + 1}`, material, [8 - r * w, y0, 8 + r * a], [8 + r * w, y1, 8 + r * b], extra));
const octXY = (name, material, r, z0, z1, extra) => CUTS.forEach(([a, b, w], i) => box(`${name} ${i + 1}`, material, [8 - r * w, 8 + r * a, z0], [8 + r * w, 8 + r * b, z1], extra));

// The core is the joint: a brass box frame round a glass inspection cube (5.5-10.5), so the glass shows on every face no arm covers.
const conduitCore = () => {
  box('inspection glass', 'conduit_glass', [5.5, 5.5, 5.5], [10.5, 10.5, 10.5]);
  for (const [a, b] of [[5, 6], [10, 11]]) for (const [c, d] of [[5, 6], [10, 11]]) {
    box(`frame x ${a} ${c}`, 'conduit_brass', [6, a, c], [10, b, d]);
    box(`frame y ${a} ${c}`, 'conduit_brass', [a, 6, c], [b, 10, d]);
    box(`frame z ${a} ${c}`, 'conduit_brass', [a, c, 6], [b, d, 10]);
    for (const [e, f] of [[5, 6], [10, 11]]) box(`frame corner ${a} ${c} ${e}`, 'edge', [a, c, e], [b, d, f]);
  }
};
// An arm is a square pipe from the core to the north face, with a bolted flange where it meets the neighbour and a collar halfway.
const conduitArm = (z0, z1, flangeAt) => {
  box(`pipe ${z0}`, 'conduit_brass', [6.5, 6.5, z0], [9.5, 9.5, z1]);
  box(`flange ${z0}`, 'edge', [5.5, 5.5, flangeAt], [10.5, 10.5, flangeAt + .8]);
  const collar = (z0 + z1) / 2 - .3;
  box(`collar ${z0}`, 'bunker_brass', [6.2, 6.2, collar], [9.8, 9.8, collar + .6]);
  for (const [x, y] of [[5.7, 5.7], [9.7, 5.7], [5.7, 9.7], [9.7, 9.7]]) box(`flange bolt ${z0} ${x} ${y}`, 'bunker_soot', [x, y, flangeAt === 0 ? .8 : flangeAt - .25], [x + .6, y + .6, flangeAt === 0 ? 1.05 : flangeAt]);
};
model('brass_conduit_core', conduitCore);
model('brass_conduit_arm', () => conduitArm(0, 5, 0));
model('brass_conduit_inventory', () => { conduitCore(); conduitArm(0, 5, 0); conduitArm(11, 16, 15.2); });
model('brass_conduit_glow', () => box('glow sleeve', 'conduit_glow', [5.25, 5.25, 5.25], [10.75, 10.75, 10.75], { tint: true }));

const funnel = () => {
  octXZ('iron funnel', 'stack_iron', 4.6, 0, 16);
  for (const y of [1, 11]) {
    octXZ(`brass band ${y}`, 'bunker_brass', 4.9, y, y + 1.2);
    for (const [x, z] of [[7.75, 3.0], [7.75, 12.6], [3.0, 7.75], [12.6, 7.75]]) box(`band rivet ${y} ${x} ${z}`, 'edge', [x, y + .35, z], [x + .5, y + .85, z + .5]);
  }
  box('seam strap', 'bunker_soot', [7.6, 0, 3.3], [8.4, 16, 3.5]);
  for (const y of [3.4, 5.8, 8.2]) box(`seam rivet ${y}`, 'edge', [7.75, y, 3.15], [8.25, y + .5, 3.3]);
};
model('smokestack_segment', funnel);
model('smokestack_top', () => {
  octXZ('iron funnel', 'stack_iron', 4.6, 0, 12);
  octXZ('brass band 1', 'bunker_brass', 4.9, 1, 2.2);
  for (const [x, z] of [[7.75, 3.0], [7.75, 12.6], [3.0, 7.75], [12.6, 7.75]]) box(`band rivet ${x} ${z}`, 'edge', [x, 1.35, z], [x + .5, 1.85, z + .5]);
  box('seam strap', 'bunker_soot', [7.6, 0, 3.3], [8.4, 12, 3.5]);
  for (const y of [3.4, 5.8, 8.2]) box(`seam rivet ${y}`, 'edge', [7.75, y, 3.15], [8.25, y + .5, 3.3]);
  // The flare steps out in three rings to a brass lip, open at the top round a sooty mouth.
  octXZ('flare ring 1', 'stack_iron', 5.2, 12, 13.2);
  octXZ('flare ring 2', 'stack_iron', 5.9, 13.2, 14.4);
  octXZ('flare ring 3', 'stack_iron', 6.6, 14.4, 15.3);
  octXZ('brass lip', 'bunker_brass', 7, 15.3, 15.9);
  octXZ('sooty mouth', 'stack_mouth', 5.4, 15.4, 16);
  for (const [x, z] of [[7.6, 1.2], [7.6, 14.1], [1.2, 7.6], [14.1, 7.6]]) box(`lip rivet ${x} ${z}`, 'edge', [x, 15.9, z], [x + .8, 16, z + .7]);
});

model('speed_pennant', () => {
  box('deck plate', 'bunker_soot', [5, 0, 5], [11, .8, 11]);
  for (const [x, z] of [[5.4, 5.4], [10, 5.4], [5.4, 10], [10, 10]]) box(`plate bolt ${x} ${z}`, 'edge', [x, .8, z], [x + .6, 1.05, z + .6]);
  octXZ('mast socket', 'bunker_brass', 1.8, .8, 3);
  octXZ('brass mast', 'conduit_brass', .9, 3, 14);
  octXZ('halyard collar', 'edge', 1.2, 9, 9.6);
  box('streamer swivel', 'bunker_soot', [7.4, 14, 7.4], [8.6, 14.6, 8.6]);
  octXZ('finial ball', 'bunker_brass', 1.1, 14.6, 16);
  box('finial spike', 'edge', [7.7, 15.6, 7.7], [8.3, 16, 8.3]);
});
model('speed_pennant_segment', () => box('cloth panel', 'pennant_cloth', [7.9, 6, 0], [8.1, 10, 3.2]));
model('speed_pennant_tip', () => {
  box('cloth body', 'pennant_cloth', [7.9, 6, 0], [8.1, 10, 2.4]);
  box('cloth fork upper', 'pennant_cloth', [7.9, 8.5, 2.4], [8.1, 10, 3.2]);
  box('cloth fork lower', 'pennant_cloth', [7.9, 6, 2.4], [8.1, 7.5, 3.2]);
});

export default sets;
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify(sets));
