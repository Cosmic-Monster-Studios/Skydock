// Paints the landing-gear palette_v2 textures (skid_iron, skid_brass, ramp_timber, ramp_hatch, post_copper, post_iron) as 64px PNGs
// (4 px per model unit, like the rest of palette_v2). Faces take Minecraft's default UVs, so a texel sits where the model puts it.
// Usage: node textures-landing.mjs <output-directory>   (writes <output-directory>/<name>.png)
import fs from 'node:fs';
import { N, outputDirectory, h2, vnoise, fbm, hex, mix, Tex } from './paint.mjs';
const OUT = outputDirectory('textures-landing.mjs');

// Skid iron: blackened forged iron for the runners. Hammer facets, a dull oily sheen, orange rust blooming in the pits, and bright
// scrape streaks worn into it by the ground, running along u (the runner's length on its side faces) and along v (on its sole).
{
  const black = hex('#26282b'), iron = hex('#454a50'), sheen = hex('#6d747b'), rust = hex('#8f4b23'), rustL = hex('#b8692e'), scrape = hex('#a9b0b4');
  const t = new Tex((x, y) => {
    const facet = vnoise(x, y, 4, 201);
    let c = mix(black, iron, .35 + fbm(x, y, 202) * .5 + (facet - .5) * .3);
    c = mix(c, sheen, Math.pow(Math.max(0, Math.sin((x * .7 + y * .3) * Math.PI / 16)), 8) * .35);
    return c.map(q => q + (h2(x, y, 203) - .5) * 7);
  });
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y++) { const v = fbm(x * 2 + 5, y * 2, 204); if (v > .66) t.set(x, y, h2(x, y, 205) > .5 ? rust : rustL, Math.min(.7, (v - .66) * 2.6)); }
  // Scrapes: long thin bright lines with a dark gouge under them, along both axes.
  for (let s2 = 0; s2 < 16; s2++) { const along = s2 % 2 === 0, a0 = Math.floor(h2(s2, 1, 206) * N), b0 = Math.floor(h2(s2, 2, 206) * N), len = 10 + Math.floor(h2(s2, 3, 206) * 26);
    for (let k = 0; k < len; k++) { const fade = Math.sin(k / len * Math.PI); const [x, y] = along ? [(a0 + k) & 63, b0] : [b0, (a0 + k) & 63];
      t.set(x, y, scrape, .55 * fade); along ? t.shade(x, (y + 1) & 63, -14 * fade) : t.shade((x + 1) & 63, y, -14 * fade); } }
  for (let s2 = 0; s2 < 30; s2++) { const x = Math.floor(h2(s2, 4, 207) * N), y = Math.floor(h2(s2, 5, 207) * N); t.shade(x, y, -20); t.shade(x + 1, y + 1, 10); }
  t.save('skid_iron');
}

// Skid brass: cast struts and the mounting plate. Warm cast brass with a sand-cast pebble grain, darkened in recesses,
// bolt bosses every 16 texels with a lit upper-left rim, and road grime splashed up from below (heavier toward v = 63).
{
  const brass = hex('#a8803e'), bright = hex('#e6c27a'), deep = hex('#5d4320'), grime = hex('#3a3022');
  const t = new Tex((x, y) => {
    const pebble = (vnoise(x, y, 2, 211) - .5) * 26;
    let c = mix(deep, brass, .55 + fbm(x, y, 212) * .45);
    c = mix(c, bright, Math.pow(Math.max(0, Math.sin((x - y) * Math.PI / 24)), 6) * .45);
    c = mix(c, grime, Math.max(0, (y - 34) / 30) * (.35 + vnoise(x, y, 4, 213) * .5));
    return c.map(q => q + pebble);
  });
  for (let x = 6; x < N; x += 16) for (let y = 6; y < N; y += 16) {
    for (let dx = -2; dx <= 2; dx++) for (let dy = -2; dy <= 2; dy++) { const d = Math.hypot(dx, dy); if (d <= 2.3) t.set(x + dx, y + dy, mix(brass, bright, d < 1.2 ? .4 : 0)); }
    t.set(x - 2, y - 1, bright); t.set(x - 1, y - 2, bright); t.shade(x + 2, y + 1, -26); t.shade(x + 1, y + 2, -26); t.shade(x + 2, y + 2, -18);
    t.set(x, y, hex('#3b2c16')); t.set(x + 1, y, hex('#3b2c16'), .6);
  }
  t.save('skid_brass');
}

// Ramp timber: weathered oak deck boards running along v, four boards to the tile (16 texels each, 4 model units), each its own tone,
// with dark caulked seams, open grain, knots, iron nail pairs where the boards cross the battens, and pale wear down the walking line.
{
  const oak = hex('#8b6a43'), oakD = hex('#5d4329'), oakL = hex('#b59366'), seam = hex('#241a10'), nail = hex('#3a3d40'), nailL = hex('#8d959a');
  const tone = [0, .18, -.12, .08];
  const t = new Tex((x, y) => {
    const b = x >> 4, u = x & 15;
    const grain = Math.sin(u * 1.3 + Math.sin(y * .21 + b * 3) * 2.4 + b * 7) * 9 + (vnoise(x * 3, y * .4, 8, 221 + b) - .5) * 26;
    let c = mix(oakD, oak, .6 + tone[b] + (fbm(x, y, 225) - .5) * .5);
    const wear = Math.exp(-Math.pow((x - 31.5) / 13, 2)) * .35; c = mix(c, oakL, wear * (.5 + vnoise(x, y, 8, 226) * .5));
    return c.map(q => q + grain);
  });
  for (let y = 0; y < N; y++) for (const x of [0, 16, 32, 48]) { t.set(x, y, seam); t.set(x + 1, y, mix(seam, oakD, .5)); t.shade(x + 15, y, -12); }
  // Knots.
  for (let s2 = 0; s2 < 5; s2++) { const x = 4 + Math.floor(h2(s2, 1, 227) * 56), y = Math.floor(h2(s2, 2, 227) * N);
    for (let dx = -2; dx <= 2; dx++) for (let dy = -3; dy <= 3; dy++) { const d = Math.hypot(dx, dy * .7); if (d < 2.4) t.set(x + dx, (y + dy) & 63, mix(hex('#3e2a16'), oakD, d / 2.4), .85); } }
  // Nail pairs, where the battens (every 16 texels of v) cross each board.
  for (let y = 6; y < N; y += 16) for (let b = 0; b < 4; b++) for (const dx of [4, 11]) { const x = b * 16 + dx; t.set(x, y, nail); t.set(x, y - 1, nailL, .7); t.shade(x + 1, y + 1, -16); }
  t.save('ramp_timber');
}

// Ramp hatch: the folded gangway's iron-bound frame. Riveted black strap iron over a dark tarred timber ground,
// with rivets every 8 texels, a hinge-wear brighter strip at v 56-63 and soot-brown rust runs from each rivet.
{
  const strap = hex('#2c2f33'), strapL = hex('#5b6268'), tar = hex('#2a2018'), rust = hex('#7a3f1e');
  const t = new Tex((x, y) => {
    let c = mix(strap, strapL, fbm(x, y, 231) * .6);
    c = mix(c, tar, Math.max(0, vnoise(x, y, 8, 232) - .55) * 1.4);
    if (y >= 56) c = mix(c, hex('#7c858b'), .25 * Math.sin((y - 56) / 7 * Math.PI));
    return c.map(q => q + (h2(x, y, 233) - .5) * 8);
  });
  for (let x = 3; x < N; x += 8) for (let y = 3; y < N; y += 8) {
    if (h2(x, y, 234) > .6) for (let k = 2; k < 7; k++) t.set(x, y + k, rust, .55 * (1 - k / 7));
    t.rivet(x, y, hex('#4b5156'), hex('#a4adb2'), hex('#16181a'));
  }
  t.save('ramp_hatch');
}

// Post copper: a hammered copper bollard gone half to verdigris. Warm copper where hands and ropes polish it (the upper half of the
// tile), weathering down through brown patina into blue-green verdigris that runs in drips toward v = 63, with hammer dimples.
{
  const copper = hex('#b4643a'), bright = hex('#e9a173'), brown = hex('#6d3e25'), verd = hex('#4f9c86'), verdL = hex('#7cc4ad');
  const t = new Tex((x, y) => {
    let c = mix(brown, copper, .45 + fbm(x, y, 241) * .55);
    c = mix(c, bright, Math.pow(Math.max(0, Math.sin(x * Math.PI / 16)), 5) * .4 * (1 - y / 80));
    const drip = vnoise(x * 3, y * .35, 8, 242), v = (y / 63) * .8 + drip * .5 - .35;
    if (v > .2) c = mix(c, verd, Math.min(.85, (v - .2) * 1.6));
    if (v > .7) c = mix(c, verdL, Math.min(.5, (v - .7) * 1.5));
    return c.map(q => q + (h2(x, y, 243) - .5) * 8);
  });
  for (let s2 = 0; s2 < 34; s2++) { const x = Math.floor(h2(s2, 1, 244) * N), y = Math.floor(h2(s2, 2, 244) * N);
    t.shade(x, y, -18); t.shade(x + 1, y, -10); t.shade(x, y + 1, -10); t.shade(x - 1, y - 1, 16); }
  // Rope burnish: two bright horizontal wear bands where mooring lines rub.
  for (const y0 of [10, 22]) for (let x = 0; x < N; x++) for (let k = 0; k < 2; k++) t.set(x, y0 + k, bright, .35 + h2(x, y0 + k, 245) * .2);
  t.save('post_copper');
}

// Post iron: the bollard's foot and the chain. Heavy cast iron, rough and pitted, with harbour grime and salt bloom near v = 63,
// and a few bright worn edges.
{
  const iron = hex('#3c4146'), ironL = hex('#666e75'), grime = hex('#2a2a24'), salt = hex('#b9bdb4');
  const t = new Tex((x, y) => {
    let c = mix(iron, ironL, fbm(x, y, 251) * .7 + (vnoise(x, y, 2, 252) - .5) * .35);
    c = mix(c, grime, Math.max(0, (y - 30) / 34) * .6);
    return c.map(q => q + (h2(x, y, 253) - .5) * 10);
  });
  for (let s2 = 0; s2 < 60; s2++) { const x = Math.floor(h2(s2, 1, 254) * N), y = 34 + Math.floor(h2(s2, 2, 254) * 30); t.set(x, y, salt, .25 + h2(s2, 3, 254) * .35); }
  for (let s2 = 0; s2 < 40; s2++) { const x = Math.floor(h2(s2, 4, 255) * N), y = Math.floor(h2(s2, 5, 255) * N); t.shade(x, y, -22); }
  t.save('post_iron');
}
console.log(fs.readdirSync(OUT).join(' '));
