// Paints the flight-feel palette_v2 textures (conduit_brass, conduit_glass, conduit_glow, stack_iron, stack_mouth, pennant_cloth) as 64px PNGs (4 px per model unit, like the rest of palette_v2).
// Usage: node textures-feel.mjs <output-directory>   (writes <output-directory>/<name>.png)
import fs from 'node:fs';
import { N, outputDirectory, h2, vnoise, fbm, hex, mix, Tex } from './paint.mjs';
const OUT = outputDirectory('textures-feel.mjs');

// Polished pipe brass: a warm brushed grain with soft diagonal sheen bands (they read as polish whichever way a face runs),
// hammered dimples, tarnish clouds, fine scratches and a few hard glints.
{
  const brass = hex('#b8883f'), bright = hex('#f0cf86'), deep = hex('#6e4e22'), tarnish = hex('#5e4520'), verd = hex('#4f9a83');
  const t = new Tex((x, y) => {
    const sheen = Math.pow(Math.max(0, Math.sin((x + y) * Math.PI / 21)), 6);
    const grain = Math.sin(y * 1.9 + Math.sin(x * .37) * 2.1) * 4 + (h2(x >> 1, y, 141) - .5) * 9;
    let c = mix(deep, brass, .62 + fbm(x, y, 142) * .38);
    c = mix(c, bright, sheen * .55);
    return c.map(q => q + grain);
  });
  // Hammered dimples: a dark lower-right lip and a lit upper-left edge.
  for (let s2 = 0; s2 < 26; s2++) { const x = Math.floor(h2(s2, 1, 143) * N), y = Math.floor(h2(s2, 2, 143) * N);
    t.shade(x, y, -16); t.shade(x + 1, y, -10); t.shade(x, y + 1, -10); t.shade(x - 1, y - 1, 14); }
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y++) {
    const v = fbm(x * 2, y * 2, 144); if (v > .63) t.set(x, y, tarnish, Math.min(.55, (v - .63) * 2));
    const g = fbm(x * 3 + 11, y * 3, 145); if (g > .74) t.set(x, y, verd, Math.min(.45, (g - .74) * 2.4));
  }
  for (let s2 = 0; s2 < 14; s2++) { const x0 = Math.floor(h2(s2, 3, 146) * N), y0 = Math.floor(h2(s2, 4, 146) * N), len = 3 + Math.floor(h2(s2, 5, 146) * 6);
    for (let k = 0; k < len; k++) { t.shade(x0 + k, y0 + (k >> 1), 18); t.shade(x0 + k, y0 + (k >> 1) + 1, -8); } }
  for (let s2 = 0; s2 < 10; s2++) t.set(Math.floor(h2(s2, 6, 147) * N), Math.floor(h2(s2, 7, 147) * N), hex('#fff6da'));
  t.save('conduit_brass');
}

// Inspection glass: deep teal, opaque (the hull mesh ignores alpha), with a lit aether filament coiled behind it, a few trapped
// bubbles, a caustic shimmer and two glints. Centred where the joint's glass lands on every face: model 5.5-10.5 is texel 22-42.
{
  const deep = hex('#0d2f33'), mid = hex('#1b5a58'), coil = hex('#7fe0cf'), coilD = hex('#2f8d82');
  const c0 = 31.5;
  const t = new Tex((x, y) => { const d = Math.hypot(x - c0, y - c0) / 14;
    return mix(mid, deep, Math.min(1, d * .9 + vnoise(x, y, 8, 151) * .25)).map(q => q + (h2(x, y, 152) - .5) * 5); });
  // The filament: a flat spiral seen face-on, bright on its upper turns, dimmer below.
  for (let a = 0; a < Math.PI * 5; a += .02) { const r = 1 + a * .55; const x = Math.round(c0 + Math.cos(a) * r), y = Math.round(c0 + Math.sin(a) * r * .85);
    const lit = .55 + .45 * Math.max(0, -Math.sin(a)); t.set(x, y, mix(coilD, coil, lit), .9); }
  t.set(31, 31, hex('#e9fff9')); t.set(32, 31, coil); t.set(31, 32, coil);
  // Caustics: faint wavy light lines across the glass.
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y++) { const w = Math.sin(x * .55 + Math.sin(y * .4) * 2) * Math.sin(y * .5 + x * .1); if (w > .93) t.set(x, y, hex('#5fb3a6'), .25); }
  for (let s2 = 0; s2 < 9; s2++) { const x = 23 + Math.floor(h2(s2, 1, 153) * 18), y = 23 + Math.floor(h2(s2, 2, 153) * 18); t.set(x, y, hex('#a8eadf'), .7); t.shade(x + 1, y + 1, -10); }
  // Glints across the upper left of the window and a smaller one lower right.
  for (let k = 0; k < 7; k++) { t.set(24 + k, 30 - k, hex('#f2fffc'), .75); t.set(25 + k, 30 - k, hex('#f2fffc'), .35); }
  for (let k = 0; k < 3; k++) t.set(37 + k, 40 - k, hex('#f2fffc'), .5);
  t.save('conduit_glass');
}

// The glow sleeve: grey-to-white values only, so the renderer's tint carries the colour. The filament's spiral burns brightest,
// the glass round it glows softly, and the light falls off toward the frame. Centred like the glass (texel 21-43).
{
  const c0 = 31.5;
  const t = new Tex((x, y) => { const d = Math.hypot(x - c0, y - c0) / 12; const v = 250 - Math.min(1, d) * 40 - h2(x, y, 161) * 6; return [v, v, v]; });
  for (let a = 0; a < Math.PI * 5; a += .02) { const r = 1 + a * .55; const x = Math.round(c0 + Math.cos(a) * r), y = Math.round(c0 + Math.sin(a) * r * .85);
    t.set(x, y, [255, 255, 255]); t.set(x + 1, y, [246, 246, 246], .6); }
  t.save('conduit_glow');
}

// Pennant cloth: teal bunting in a fine twill, with brass-thread hems, a dark selvedge inside each, a row of brass chevrons pointing
// down the streamer, and soft folds. The streamer ribbon's height reads v 24-40, one chevron per 3.2-unit segment.
{
  const teal = hex('#2b7a73'), dark = hex('#174a46'), light = hex('#55ad9f'), gold = hex('#d8ad5e'), goldD = hex('#9a7134');
  const t = new Tex((x, y) => { const twill = ((x * 2 + y) % 4 < 2 ? 5 : -5) + (h2(x, y, 171) - .5) * 6;
    const fold = Math.sin(x * Math.PI / 6.4) * .5 + .5;
    let c = mix(dark, teal, .55 + fold * .4); c = mix(c, light, Math.max(0, fold - .8) * 1.5); return c.map(q => q + twill); });
  for (let x = 0; x < N; x++) {
    for (const y of [24, 25, 38, 39]) { t.set(x, y, mix(gold, goldD, ((x + y) % 3) / 3)); if ((x + y) % 4 === 0) t.shade(x, y, 22); }
    t.set(x, 26, hex('#123b38'), .8); t.set(x, 37, hex('#123b38'), .8);
  }
  // Chevrons every 12.8 texels (one segment's 3.2-unit length), centred on v 32.
  for (let k = 0; k < 6; k++) { const cx = Math.round(4 + k * 12.8);
    for (let d = 0; d <= 4; d++) for (const [dx, dy] of [[d, 32 - 4 + d], [d, 32 + 4 - d]]) { t.set((cx + dx) % 64, dy, gold); t.set((cx + dx + 1) % 64, dy, goldD); } }
  t.save('pennant_cloth');
}
// Stack iron: heat-blued steel plate for the funnel, with soot streaking up from the seams, straw-to-violet temper patches,
// a riveted plate seam every 8 texels of height (two model units), rust weeping under the rivets and grey ash dust.
{
  const steel = hex('#55606a'), blue = hex('#3d4a66'), violet = hex('#5b4a6a'), straw = hex('#8a7a56'), soot = hex('#1c1e21'), rust = hex('#86492a');
  const t = new Tex((x, y) => {
    let c = mix(steel, blue, fbm(x, y, 181) * .8);
    const temper = vnoise(x, y, 16, 182); c = temper > .6 ? mix(c, violet, (temper - .6) * 1.6) : temper < .25 ? mix(c, straw, (.25 - temper) * 1.4) : c;
    const streak = Math.pow(vnoise(x * 4, y * .5, 8, 183), 3); c = mix(c, soot, Math.min(.75, streak * 1.4));
    return c.map(q => q + (h2(x, y, 184) - .5) * 9);
  });
  for (let y = 7; y < N; y += 16) for (let x = 0; x < N; x++) { t.shade(x, y, -24); t.shade(x, y + 1, 12); }
  for (let y = 7; y < N; y += 16) for (let x = 2; x < N; x += 6) {
    if (h2(x, y, 185) > .55) for (let k = 3; k < 9; k++) t.set(x, y + k, rust, .7 * (1 - k / 9));
    t.rivet(x, y - 1, hex('#6f7a80'), hex('#b4bec2'), hex('#2e3438'));
  }
  for (let s2 = 0; s2 < 90; s2++) t.set(Math.floor(h2(s2, 1, 186) * N), Math.floor(h2(s2, 2, 186) * N), hex('#8d8f8c'), .5);
  t.save('stack_iron');
}

// The stack's mouth: velvety soot, darker toward the middle of the flue, with a few banked embers glowing in it.
{
  const t = new Tex((x, y) => { const d = Math.hypot(x - 31.5, y - 31.5) / 22; const v = 14 + Math.min(1, d) * 26 + fbm(x, y, 191) * 14; return [v, v * .97, v * .95]; });
  for (let s2 = 0; s2 < 14; s2++) { const x = 18 + Math.floor(h2(s2, 1, 192) * 28), y = 18 + Math.floor(h2(s2, 2, 192) * 28);
    t.set(x, y, hex('#e0632a')); t.set(x + 1, y, hex('#9c3818'), .8); t.set(x, y + 1, hex('#6e2410'), .8); if (s2 % 4 === 0) t.set(x, y, hex('#ffb35a')); }
  t.save('stack_mouth');
}
console.log(fs.readdirSync(OUT).join(' '));
