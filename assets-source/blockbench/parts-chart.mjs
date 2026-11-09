/**
 * Chart table geometry (plan 9): one plain horizontal block, chart_table. Units are model pixels (16 per block); only axis-aligned
 * boxes, every UV inside 0..16, and everything inside the block's shape box(0, 0, 0, 16, 14, 16).
 *
 * Materials are v2 palette tiles only (skydock:block/palette_v2/<name>): wood for the desk, brass and edge for the trim, cream for the
 * parchment, iron for the dividers, with dark for the plinth and the ink, teal for the chart ribbons and amber for the route pins.
 * No new texture. The import sets textures.particle to palette_v2/wood (PARTICLES; preflight F6).
 *
 * Facing (preflight F15): authored facing north. The low presentation front is the north side (z = 0) and the top rises toward
 * z = 16, so a table placed facing the player slopes up away from them.
 *
 * - The desk, 0-12 px, closed: four corner posts on cast iron shoes over a dark toe-kick plinth, a timber base rail and a top apron
 *   with a brass band, and recessed timber panels between them. The front carries two shallow chart drawers over a wide plan drawer
 *   (brass frames, brass pulls, keyhole escutcheons); the west and back sides a fielded panel with brass corner brackets; the east side
 *   a pigeonhole rack of four cubbies holding three rolled charts tied with teal ribbon.
 * - The top, four full-width strips 4 px deep, stepping up from the front with tops at 12.5, 13, 13.5 and 14 px (no element
 *   rotation: the slant is about 7 degrees and the importer takes only 22.5 and 45). Each strip has a brass rim on both sides, an
 *   edge frame inside it (the glass's frame), and the parchment chart sunk 0.2 px below the frame; an edge glazing bar covers each
 *   step, so the chart reads as lying under four stepped panes. The front strip has a brass pencil ledge with a pencil; the back
 *   strip a brass back rim.
 * - On the chart: a coastline and an island inked in dark, a compass rose in brass and edge, a dotted route in dark with amber pins,
 *   soundings, a scale bar, the land and island washed in brass, and a pair of iron dividers with a brass
 *   hinge lying open on the glass of the second strip.
 *
 * Each box carries its faces: the Minecraft default UV of its from/to, faces with no area dropped, a cullface on every face that lies
 * on the cell boundary, and every face that is wholly covered by other boxes dropped (all the tiles are opaque), checked exactly
 * against every box edge.
 */
const round = n => Math.round(n * 100000) / 100000;
const DIRS = ['north', 'south', 'east', 'west', 'up', 'down'];
const UV = (f, t) => ({
  north: [16 - t[0], 16 - t[1], 16 - f[0], 16 - f[1]], south: [f[0], 16 - t[1], t[0], 16 - f[1]],
  east: [16 - t[2], 16 - t[1], 16 - f[2], 16 - f[1]], west: [f[2], 16 - t[1], t[2], 16 - f[1]],
  up: [f[0], f[2], t[0], t[2]], down: [f[0], 16 - t[2], t[0], 16 - f[2]],
});
const AXIS = { north: 2, south: 2, east: 0, west: 0, up: 1, down: 1 };
const OUTWARD = { north: -1, south: 1, east: 1, west: -1, up: 1, down: -1 };

const models = {};
let parts = [];
const box = (name, material, from, to, extra = {}) => parts.push({ name, material, from: from.map(round), to: to.map(round), drop: extra.drop || [] });
const model = (id, fn) => { parts = []; fn(); models[id] = finish(parts); };

/** Faces: drop zero-area, drop wholly covered (sampled at the midpoint of every sub-interval between box edges), cull on the boundary. */
function finish(ps) {
  const eps = 1e-6;
  const inside = (p, self) => ps.some(b => b !== self && [0, 1, 2].every(i => p[i] > b.from[i] + eps && p[i] < b.to[i] - eps));
  return ps.map(c => {
    const f = c.from, t = c.to, uv = UV(f, t), faces = {};
    for (const d of DIRS) {
      if (c.drop.includes(d)) continue;
      const a = AXIS[d], others = [0, 1, 2].filter(i => i !== a);
      if (others.some(i => t[i] - f[i] <= 0)) continue;
      const plane = OUTWARD[d] > 0 ? t[a] : f[a];
      const cuts = others.map(i => {
        const xs = new Set([f[i], t[i]]);
        for (const b of ps) for (const v of [b.from[i], b.to[i]]) if (v > f[i] && v < t[i]) xs.add(v);
        const s = [...xs].sort((p, q) => p - q);
        return s.slice(1).map((v, k) => (v + s[k]) / 2);
      });
      let covered = true;
      for (const u of cuts[0]) { for (const v of cuts[1]) {
        const p = [0, 0, 0]; p[a] = plane + OUTWARD[d] * 1e-4; p[others[0]] = u; p[others[1]] = v;
        if (!inside(p, c)) { covered = false; break; }
      } if (!covered) break; }
      if (covered) continue;
      const face = { uv: uv[d].map(round), texture: c.material };
      if ({ north: f[2] === 0, south: t[2] === 16, west: f[0] === 0, east: t[0] === 16, down: f[1] === 0, up: t[1] === 16 }[d]) face.cullface = d;
      faces[d] = face;
    }
    return { name: c.name, material: c.material, from: f, to: t, faces };
  }).filter(c => Object.keys(c.faces).length);
}

/** A box given in a side's own frame: u across the side as seen from outside (left to right), v up, d inward from the side's face. */
const SIDE = {
  north: (u, v, d) => [16 - u, v, d], south: (u, v, d) => [u, v, 16 - d],
  east: (u, v, d) => [16 - d, v, 16 - u], west: (u, v, d) => [d, v, u],
};
const sbox = (side, name, material, [u0, v0, d0], [u1, v1, d1]) => {
  const a = SIDE[side](u0, v0, d0), b = SIDE[side](u1, v1, d1);
  box(`${side} ${name}`, material, [0, 1, 2].map(i => Math.min(a[i], b[i])), [0, 1, 2].map(i => Math.max(a[i], b[i])));
};
/** A fielded panel on a side between u0..u1, v0..v1: the recessed board at depth .75, a raised field and a bevel frame. */
const fielded = (side, name, u0, v0, u1, v1) => {
  sbox(side, `${name} board`, 'wood', [u0, v0, .75], [u1, v1, 1]);
  sbox(side, `${name} raised field`, 'wood', [u0 + 1, v0 + 1, .5], [u1 - 1, v1 - 1, .75]);
  sbox(side, `${name} field bead`, 'edge', [u0 + 1.5, v0 + 1.5, .4], [u1 - 1.5, v1 - 1.5, .5]);
  sbox(side, `${name} field inlay`, 'wood', [u0 + 1.75, v0 + 1.75, .3], [u1 - 1.75, v1 - 1.75, .4]);
};

// ---------------------------------------------------------------------------------------------------------------- the desk
const STRIP_TOPS = [12.5, 13, 13.5, 14];
const PAPER = [1.75, 14.25];   // the parchment's x and z extent inside the frame
const stripAt = z => Math.min(3, Math.floor(z / 4));
const paperTop = i => STRIP_TOPS[i] - .2;

const desk = () => {
  // Plinth and posts.
  box('toe-kick plinth', 'dark', [1, 0, 1], [15, 1, 15]);
  for (const x of [0, 13.75]) for (const z of [0, 13.75]) {
    box(`post shoe ${x} ${z}`, 'dark', [x, 0, z], [x + 2.25, 1, z + 2.25]);
    box(`post shoe band ${x} ${z}`, 'brass', [x, 1, z], [x + 2.25, 1.4, z + 2.25]);
    box(`post ${x} ${z}`, 'wood', [x, 1.4, z], [x + 2.25, 10.5, z + 2.25]);
  }
  // Carcass core, held back from the sides so the panels sit in it; the east side is hollowed for the pigeonholes.
  box('carcass core', 'wood', [1, 2.5, 1], [12.5, 10.5, 15]);
  box('pigeonhole floor', 'wood', [12.5, 2.5, 1], [15.75, 3.25, 15]);
  box('pigeonhole roof', 'wood', [12.5, 9.75, 1], [15.75, 10.5, 15]);
  // Base rail and apron, the full footprint, with an edge bead over the rail and a brass band in the apron.
  box('base rail', 'wood', [0, 1, 0], [16, 2.5, 16]);
  box('base rail bead', 'edge', [.15, 2.5, .15], [15.85, 2.75, 15.85]);
  box('apron lower', 'wood', [0, 10.5, 0], [16, 11, 16]);
  box('apron brass band', 'brass', [0, 11, 0], [16, 11.75, 16]);
  box('apron upper', 'wood', [0, 11.75, 0], [16, 12, 16]);

  // Front (north): two shallow chart drawers over one wide plan drawer, a rail and a muntin between them, a board behind.
  sbox('north', 'drawer back board', 'wood', [2.25, 2.5, .75], [13.75, 10.5, 1]);
  sbox('north', 'drawer rail', 'wood', [2.25, 6.25, .5], [13.75, 6.75, .75]);
  sbox('north', 'drawer muntin', 'wood', [7.75, 6.75, .5], [8.25, 10.5, .75]);
  const drawer = (k, u0, v0, u1, v1, pulls) => {
    sbox('north', `drawer ${k} front`, 'wood', [u0 + .25, v0 + .25, .35], [u1 - .25, v1 - .25, .75]);
    sbox('north', `drawer ${k} frame top`, 'brass', [u0 + .25, v1 - .65, .2], [u1 - .25, v1 - .25, .35]);
    sbox('north', `drawer ${k} frame bottom`, 'brass', [u0 + .25, v0 + .25, .2], [u1 - .25, v0 + .65, .35]);
    sbox('north', `drawer ${k} frame left`, 'brass', [u0 + .25, v0 + .65, .2], [u0 + .65, v1 - .65, .35]);
    sbox('north', `drawer ${k} frame right`, 'brass', [u1 - .65, v0 + .65, .2], [u1 - .25, v1 - .65, .35]);
    const pv = (v0 + v1) / 2 - .35;
    for (const c of pulls) {
      sbox('north', `drawer ${k} pull plate ${c}`, 'brass', [c - 1.25, pv - .15, .25], [c + 1.25, pv + .55, .35]);
      sbox('north', `drawer ${k} pull bar ${c}`, 'edge', [c - 1, pv, 0], [c + 1, pv + .4, .25]);
    }
    const c = (u0 + u1) / 2;
    sbox('north', `drawer ${k} escutcheon`, 'edge', [c - .3, pv + .75, .25], [c + .3, pv + 1.35, .35]);
    sbox('north', `drawer ${k} keyhole`, 'dark', [c - .1, pv + .85, .2], [c + .1, pv + 1.2, .25]);
  };
  drawer('west', 2.25, 6.75, 7.75, 10.5, [5]);
  drawer('east', 8.25, 6.75, 13.75, 10.5, [11]);
  drawer('plan', 2.25, 2.5, 13.75, 6.25, [4.75, 11.25]);
  // West and back: one fielded panel each, with brass corner plates.
  for (const side of ['west', 'south']) {
    fielded(side, 'panel', 2.25, 2.5, 13.75, 10.5);
    for (const [u, v] of [[2.25, 2.5], [12.25, 2.5], [2.25, 9], [12.25, 9]]) {
      sbox(side, `corner plate ${u} ${v}`, 'brass', [u, v, .5], [u + 1.5, v + 1.5, .75]);
      sbox(side, `corner rivet ${u} ${v}`, 'edge', [u + .5, v + .5, .35], [u + 1, v + 1, .5]);
    }
  }
  // East: the pigeonhole rack, four cubbies (two rows of two) with a back board, a shelf, a divider and three rolled charts.
  box('pigeonhole shelf', 'wood', [12.5, 6.25, 2.25], [15.75, 6.75, 13.75]);
  box('pigeonhole shelf lip', 'brass', [15.75, 6.2, 2.25], [16, 6.8, 13.75]);
  box('pigeonhole divider', 'wood', [12.5, 3.25, 7.75], [15.75, 9.75, 8.25]);
  box('pigeonhole divider lip', 'brass', [15.75, 3.25, 7.7], [16, 9.75, 8.3]);
  box('pigeonhole floor lip', 'brass', [15.75, 2.75, 2.25], [16, 3.25, 13.75]);
  box('pigeonhole roof lip', 'brass', [15.75, 9.75, 2.25], [16, 10.25, 13.75]);
  for (const z of [2.25, 13.75]) box(`pigeonhole cheek ${z}`, 'wood', [12.5, 3.25, z === 2.25 ? 1 : 13.75], [16, 9.75, z === 2.25 ? 2.25 : 15]);
  // A rolled chart: a stepped octagon round an x axis, the roll's end a little proud, a teal tie.
  const roll = (name, cy, cz, r, x0, x1) => {
    for (const [a, b, w] of [[-1, -.75, .6], [-.75, -.45, .85], [-.45, .45, 1], [.45, .75, .85], [.75, 1, .6]]) {
      box(`${name} roll ${a}`, 'cream', [x0, cy + r * a, cz - r * w], [x1, cy + r * b, cz + r * w]);
    }
    box(`${name} roller`, 'wood', [x1, cy - r * .3, cz - r * .3], [x1 + .2, cy + r * .3, cz + r * .3]);
    box(`${name} ribbon`, 'teal', [x0 + 1, cy - r - .05, cz - r * .6], [x0 + 1.6, cy + r + .05, cz + r * .6]);
  };
  roll('lower south chart', 4.7, 11, 1.4, 12.5, 15.4);
  roll('lower north chart', 4.6, 5, 1.3, 12.5, 15.1);
  roll('upper south chart', 8.05, 10.9, 1.25, 12.5, 15.5);

  // ------------------------------------------------------------------------------------------------------------------ the top
  for (let i = 0; i < 4; i++) {
    const h = STRIP_TOPS[i], z0 = 4 * i, z1 = z0 + 4;
    const pz0 = Math.max(z0, PAPER[0]), pz1 = Math.min(z1, PAPER[1]);
    box(`strip ${i} bed`, 'wood', [PAPER[0], 12, pz0], [PAPER[1], h - .35, pz1], i ? { drop: ['north'] } : {});
    for (const [x0, x1, s] of [[0, 1, 'west'], [15, 16, 'east']]) box(`strip ${i} ${s} brass rim`, 'brass', [x0, 12, z0], [x1, h, z1]);
    for (const [x0, x1, s] of [[1, PAPER[0], 'west'], [PAPER[1], 15, 'east']]) box(`strip ${i} ${s} glass frame`, 'edge', [x0, 12, z0], [x1, h - .1, z1]);
    box(`strip ${i} chart`, 'cream', [PAPER[0], h - .35, pz0], [PAPER[1], paperTop(i), pz1]);
    if (i > 0) box(`strip ${i} glazing bar`, 'edge', [PAPER[0], paperTop(i - 1), z0], [PAPER[1], h - .1, z0 + .3]);
  }
  // Front: brass front rim, the glass frame's front bar, the pencil ledge and its pencil.
  box('front brass rim', 'brass', [1, 12, 0], [15, 12.5, 1]);
  box('front glass frame', 'edge', [1, 12, 1], [15, 12.4, PAPER[0]]);
  box('pencil ledge lip', 'brass', [1, 12.5, 0], [15, 13, .4]);
  for (const x of [1.5, 14]) box(`ledge lip stop ${x}`, 'edge', [x, 12.5, .4], [x + .5, 12.8, 1]);
  box('pencil', 'wood', [4, 12.5, .5], [9.5, 12.9, .9]);
  box('pencil ferrule', 'brass', [9.5, 12.5, .5], [10, 12.9, .9]);
  box('pencil eraser', 'leather', [10, 12.55, .55], [10.4, 12.85, .85]);
  box('pencil point', 'cream', [3.4, 12.55, .55], [4, 12.85, .85]);
  box('pencil lead', 'dark', [3.1, 12.62, .62], [3.4, 12.78, .78]);
  // Back: brass back rim and the frame's back bar.
  box('back brass rim', 'brass', [1, 12, 15], [15, 14, 16]);
  box('back glass frame', 'edge', [1, 12, PAPER[1]], [15, 13.9, 15]);
  // Corner caps where the side rims meet the front and back rims.
  for (const x of [0, 15]) box(`ledge corner cap ${x}`, 'edge', [x, 12.5, 0], [x + 1, 12.75, 1]);

  // --------------------------------------------------------------------------------------------------------- on the chart
  // Ink lies 0.05 px proud of the parchment of whichever strip it is on; a mark that crosses a step is split there. Flat ink (0.08 px
  // or less) keeps only its top face: its edges are thinner than a texel.
  const ink = (name, material, x0, z0, x1, z1, t = .05) => {
    for (let i = 0; i < 4; i++) {
      const a = Math.max(z0, i ? 4 * i + .3 : 0), b = Math.min(z1, 4 * i + 4);
      if (b <= a) continue;
      box(`${name} ${i}`, material, [x0, paperTop(i), a], [x1, paperTop(i) + t, b], t <= .08 ? { drop: ['north', 'south', 'east', 'west', 'down'] } : {});
    }
  };
  // Coastline: the land in the west half, a bay, and an island to the east (each stretch a run of short strokes).
  const coast = [[2.1, 2, 3.6, 2.3], [3.4, 2.3, 3.7, 4.4], [3.7, 4.2, 5.2, 4.5], [5, 4.5, 5.3, 6.6], [4.1, 6.4, 5, 6.7], [3.8, 6.7, 4.1, 8.8],
    [3.8, 8.6, 6.1, 8.9], [5.9, 8.9, 6.2, 11.2], [6.2, 10.9, 7.6, 11.2], [7.3, 11.2, 7.6, 13.9]];
  coast.forEach(([a, b, c, d], k) => ink(`coastline ${k}`, 'dark', a, b, c, d));
  // The land washed in brass, a cream neatline left inside the frame, under the ink, and the island filled the same.
  [[2.1, 3.4, 2.3, 4.5], [2.1, 5, 4.5, 6.4], [2.1, 4.1, 6.4, 6.7], [2.1, 3.8, 6.7, 8.9], [2.1, 5.9, 8.9, 10.9], [2.1, 6.2, 10.9, 11.2],
    [2.1, 7.3, 11.2, 13.9]].forEach(([x0, x1, z0, z1], k) => ink(`land wash ${k}`, 'brass', x0, z0, x1, z1, .02));
  ink('island wash a', 'brass', 10.4, 9.9, 12.2, 11.2, .02); ink('island wash b', 'brass', 10.4, 11.2, 11.6, 11.6, .02);
  for (const [a, b, c, d, k] of [[10.4, 9.6, 12.2, 9.9, 'n'], [10.1, 9.9, 10.4, 11.6, 'w'], [12.2, 9.9, 12.5, 11.2, 'e'], [10.4, 11.6, 11.6, 11.9, 's'], [11.6, 11.2, 12.2, 11.6, 'se']])
    ink(`island ${k}`, 'dark', a, b, c, d);
  // Compass rose on the third strip: a brass star, its cardinal points and a north tick.
  ink('rose east-west', 'brass', 10.2, 13.15, 13.8, 13.45, .08);
  ink('rose north-south', 'brass', 11.85, 11.5, 12.15, 14.2, .08);
  ink('rose hub', 'edge', 11.65, 12.95, 12.35, 13.65, .12);
  ink('rose north tick', 'dark', 11.9, 14.2, 12.1, 14.25, .06);
  // The route: a dotted line out of the bay across to the island, with amber pins at the waypoints.
  const route = [[5.8, 6.5], [6.8, 6.9], [7.8, 7.3], [8.8, 7.7], [9.6, 8.3], [10.2, 9]];
  route.forEach(([x, z], k) => ink(`route dash ${k}`, 'dark', x - .3, z - .1, x + .3, z + .1));
  for (const [x, z, k] of [[5.4, 5.9, 'start'], [11.2, 10.7, 'island']]) {
    ink(`pin ${k} head`, 'amber', x - .35, z - .35, x + .35, z + .35, .4);
    ink(`pin ${k} cap`, 'edge', x - .15, z - .15, x + .15, z + .15, .5);
  }
  // Soundings dotted over the sea, and a scale bar of alternating ink and gilt on the front strip.
  for (const [x, z] of [[7.6, 9.8], [8.2, 12.6], [9.6, 13.3], [13.2, 11.8], [13, 8.9], [8.6, 3], [6.4, 2.6]]) ink(`sounding ${x} ${z}`, 'dark', x - .12, z - .12, x + .12, z + .12);
  for (let k = 0; k < 4; k++) ink(`scale bar ${k}`, k % 2 ? 'edge' : 'dark', 9.5 + k, 2.5, 10.5 + k, 2.85, .05);
  for (const x of [9.5, 13.5]) ink(`scale tick ${x}`, 'dark', x - .08, 2.3, x + .08, 3.05);
  // Dividers lying open on the second strip's glass (y from 12.9), over the open sea: a brass hinge and two iron legs in short steps.
  const g = STRIP_TOPS[1] - .1, hx = 13.6, hz = 5.4, step = .18, seg = .9;
  box('dividers hinge', 'brass', [hx - .8, g, hz - .4], [hx, g + .45, hz + .4]);
  box('dividers hinge pin', 'edge', [hx - .55, g + .45, hz - .15], [hx - .25, g + .55, hz + .15]);
  for (let k = 0; k < 4; k++) {
    const x1 = hx - .8 - k * seg, x0 = x1 - seg;
    box(`dividers leg north ${k}`, 'iron', [x0, g, hz - .35 - step * (k + 1)], [x1, g + .3, hz - step * (k + 1)]);
    box(`dividers leg south ${k}`, 'iron', [x0, g, hz + step * k], [x1, g + .3, hz + .35 + step * k]);
  }
  const tip = hx - .8 - 4 * seg;
  box('dividers point north', 'dark', [tip - .5, g, hz - .35 - step * 4], [tip, g + .2, hz - step * 4]);
  box('dividers point south', 'dark', [tip - .5, g, hz + step * 3], [tip, g + .2, hz + .35 + step * 3]);
};
model('chart_table', desk);

// ---------------------------------------------------------------------------------------------------------------- checks
const PARTICLES = { chart_table: 'wood' };
const texture = m => `skydock:block/palette_v2/${m}`;
const ALLOWED = ['wood', 'brass', 'edge', 'cream', 'iron', 'dark', 'teal', 'amber', 'canvas', 'leather'];
const SHAPE = [[0, 0, 0], [16, 14, 16]];
const problems = [], CHECKS = { faces: {} };
for (const [id, cs] of Object.entries(models)) {
  CHECKS.faces[id] = cs.reduce((n, c) => n + Object.keys(c.faces).length, 0);
  if (!PARTICLES[id]) problems.push(`${id} has no particle texture`);
  for (const c of cs) {
    if (!ALLOWED.includes(c.material)) problems.push(`${id} ${c.name} uses ${c.material}, not a chart palette tile`);
    if ([0, 1, 2].some(i => c.from[i] < SHAPE[0][i] - 1e-9 || c.to[i] > SHAPE[1][i] + 1e-9)) problems.push(`${id} ${c.name} leaves the shape box`);
    if ([0, 1, 2].some(i => c.to[i] < c.from[i])) problems.push(`${id} ${c.name} is inverted`);
    for (const [d, f] of Object.entries(c.faces)) if (f.uv.some(v => v < 0 || v > 16)) problems.push(`${id} ${c.name} ${d} UV outside 0..16`);
  }
}
// The top: each strip's highest point is its step height, and the front of the table is its low side (F15).
{
  const cs = models.chart_table;
  STRIP_TOPS.forEach((h, i) => {
    const top = Math.max(...cs.filter(c => c.from[2] >= 4 * i - 1e-9 && c.to[2] <= 4 * i + 4 + 1e-9 && !/pencil|ledge|dividers|pin|rose hub/.test(c.name)).map(c => c.to[1]));
    if (Math.abs(top - h) > 1e-9) problems.push(`strip ${i} tops out at ${top}, not ${h}`);
  });
  CHECKS.height = Math.max(...cs.map(c => c.to[1]));
  if (CHECKS.height > 14) problems.push(`chart_table rises to ${CHECKS.height}`);
}
if (problems.length) throw new Error(problems.join('\n'));

export default models;
export { models, PARTICLES, CHECKS, STRIP_TOPS, texture };
if (process.argv[2]) (await import('node:fs')).writeFileSync(process.argv[2], JSON.stringify({ models, PARTICLES, CHECKS }));
