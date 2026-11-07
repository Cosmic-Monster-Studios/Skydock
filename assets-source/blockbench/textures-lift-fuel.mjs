// Paints the silk and fuel-bunker palette_v2 textures (silk, bunker_iron, bunker_soot, bunker_brass, bunker_dial, bunker_plate) as 64px PNGs (4 px per model unit, like the rest of palette_v2).
// Usage: node textures-lift-fuel.mjs <output-directory>   (writes <output-directory>/<name>.png)
// Faces use Blockbench auto-UV, so a texel's (u, v) is the model position it lands on: u = 4 * (16 - x) on a north face, v = 4 * (16 - y).
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path';
const OUT = process.argv[2];
if (!OUT) { console.error('usage: node textures-lift-fuel.mjs <output-directory>'); process.exit(1); }
fs.mkdirSync(OUT, { recursive: true });
const N = 64;
const crcT = Array.from({ length: 256 }, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = crcT[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (t, d) => { const l = Buffer.alloc(4); l.writeUInt32BE(d.length); const td = Buffer.concat([Buffer.from(t), d]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); };
const png = (px, w = N, h = N) => { const raw = Buffer.alloc((w * 4 + 1) * h); for (let y = 0; y < h; y++) { raw[y * (w * 4 + 1)] = 0; for (let x = 0; x < w * 4; x++) raw[y * (w * 4 + 1) + 1 + x] = px[y * w * 4 + x]; }
  const ih = Buffer.alloc(13); ih.writeUInt32BE(w, 0); ih.writeUInt32BE(h, 4); ih[8] = 8; ih[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ih), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]); };

// Deterministic hash noise and a tiling value noise.
const h2 = (x, y, s = 0) => { let n = (x * 374761393 + y * 668265263 + s * 2147483647) | 0; n = (n ^ (n >>> 13)) * 1274126177 | 0; return ((n ^ (n >>> 16)) >>> 0) / 4294967295; };
const vnoise = (x, y, cell, s) => { const p = N / cell, gx = x / cell, gy = y / cell, x0 = Math.floor(gx), y0 = Math.floor(gy), fx = gx - x0, fy = gy - y0;
  const g = (a, b) => h2(((a % p) + p) % p, ((b % p) + p) % p, s), sm = t => t * t * (3 - 2 * t);
  const a = g(x0, y0) + (g(x0 + 1, y0) - g(x0, y0)) * sm(fx), b = g(x0, y0 + 1) + (g(x0 + 1, y0 + 1) - g(x0, y0 + 1)) * sm(fx); return a + (b - a) * sm(fy); };
const fbm = (x, y, s) => vnoise(x, y, 16, s) * .5 + vnoise(x, y, 8, s + 1) * .3 + vnoise(x, y, 4, s + 2) * .2;
const hex = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
const mix = (a, b, t) => a.map((q, i) => q + (b[i] - q) * t);

class Tex {
  constructor(base) { this.px = Buffer.alloc(N * N * 4); if (base) this.fill((x, y) => base(x, y)); }
  get(x, y) { const i = ((y & 63) * N + (x & 63)) * 4; return [this.px[i], this.px[i + 1], this.px[i + 2], this.px[i + 3]]; }
  set(x, y, c, a = 1) { if (x < 0 || y < 0 || x >= N || y >= N) return; const i = (y * N + x) * 4, o = this.get(x, y);
    for (let k = 0; k < 3; k++) this.px[i + k] = Math.max(0, Math.min(255, Math.round(o[k] + (c[k] - o[k]) * a))); this.px[i + 3] = 255; }
  fill(f) { for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) { const c = f(x, y); const i = (y * N + x) * 4; for (let k = 0; k < 3; k++) this.px[i + k] = Math.max(0, Math.min(255, Math.round(c[k]))); this.px[i + 3] = 255; } }
  shade(x, y, d) { const c = this.get(x, y); this.set(x, y, c.slice(0, 3).map(q => q + d)); }
  rect(x, y, w, h, c, a = 1) { for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) this.set(i, j, c, a); }
  rivet(x, y, head, lit, dark) { this.set(x, y, lit); this.set(x + 1, y, head); this.set(x, y + 1, head); this.set(x + 1, y + 1, dark); this.shade(x + 2, y + 1, -18); this.shade(x + 1, y + 2, -18); this.shade(x + 2, y + 2, -12); }
  save(name) { fs.writeFileSync(path.join(OUT, name + '.png'), png(this.px)); }
}

// Weathered iron plate for the drum: mottled steel, a riveted horizontal plate seam, rust weeping from the rivets, scratches, pitting, and coal soot rising from the base and spilled round the filler.
{
  const steel = hex('#6a7577'), cool = hex('#54606a'), warm = hex('#7a7468'), rust = hex('#8c4f2c'), rustD = hex('#5e3420'), soot = hex('#26292b');
  const t = new Tex((x, y) => {
    const m = fbm(x, y, 3); let c = mix(cool, mix(steel, warm, vnoise(x, y, 32, 9)), m);
    c = c.map(q => q + (h2(x, y, 4) - .5) * 10 + (h2(x >> 1, y, 5) - .5) * 4);
    const sootT = Math.max(0, (y - 44) / 20) ** 1.6 * (.55 + fbm(x, y, 7) * .6) + Math.max(0, (10 - y) / 10) ** 2 * .45 * fbm(x, y, 8);
    return mix(c, soot, Math.min(.85, sootT));
  });
  // Plate seams: a lapped joint at v 32 and the ends of the plates at u 0/63 (where faces tile), with rivets every 6 texels.
  for (let x = 0; x < N; x++) { t.shade(x, 31, -26); t.shade(x, 32, -14); t.shade(x, 33, 14); t.shade(x, 34, 6); }
  for (const sx of [1, 33]) for (let y = 0; y < N; y++) { if (y > 30 && y < 35) continue; t.shade(sx, y, -20); t.shade(sx + 1, y, 10); }
  const rivets = [];
  for (let x = 2; x < N; x += 6) rivets.push([x, 35]); for (let x = 5; x < N; x += 6) rivets.push([x, 28]);
  for (const sx of [3, 35]) for (let y = 4; y < 60; y += 7) if (y < 26 || y > 37) rivets.push([sx, y]);
  for (const [x, y] of rivets) {
    // Rust weeps down from roughly half the rivets, widest at the head and fading out.
    if (h2(x, y, 11) > .5) { const len = 6 + Math.floor(h2(x, y, 12) * 16);
      for (let k = 2; k < len; k++) { const a = .9 * (1 - k / len) ** .7; t.set(x + (k > len * .6 && h2(x, y, 13) > .5 ? 1 : 0), y + k, rust, a); if (k < len * .5) t.set(x + 1, y + k, rustD, a * .6); } }
    t.rivet(x, y, hex('#7b8486'), hex('#b9c3c1'), hex('#3b4245'));
  }
  // Scratches: short bright diagonals with a dark lip.
  for (let s = 0; s < 22; s++) { const x0 = Math.floor(h2(s, 1, 21) * N), y0 = Math.floor(h2(s, 2, 21) * 56) + 2, len = 3 + Math.floor(h2(s, 3, 21) * 7), dir = h2(s, 4, 21) > .5 ? 1 : -1;
    for (let k = 0; k < len; k++) { t.shade(x0 + k, y0 + Math.round(k * dir * .4), 22); t.shade(x0 + k, y0 + Math.round(k * dir * .4) + 1, -9); } }
  // Pitting and rust freckles.
  for (let s = 0; s < 120; s++) { const x = Math.floor(h2(s, 5, 22) * N), y = Math.floor(h2(s, 6, 22) * N); h2(s, 7, 22) > .7 ? t.set(x, y, rust, .7) : t.shade(x, y, -20); }
  // Rust blooms along the bottom where coal damp sits.
  for (let x = 0; x < N; x++) for (let y = 50; y < N; y++) { const r = fbm(x * 2, y * 2, 30); if (r > .62) t.set(x, y, mix(rust, rustD, h2(x, y, 31)), (r - .62) * 2.6); }
  t.save('bunker_iron');
}

// Blackened iron for the hoops, straps, shoulder and plinth: sooty, scuffed bright on high spots, flecked with coal and rust.
{
  const base = hex('#30383c'), deep = hex('#1d2124'), hi = hex('#5f6a6d'), rust = hex('#6e3d24');
  const t = new Tex((x, y) => { const m = fbm(x, y, 41); let c = mix(deep, base, .45 + m * .8); return c.map(q => q + (h2(x, y, 42) - .5) * 9); });
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y++) {
    const scuff = fbm(x * 2 + 7, y * 4, 43); if (scuff > .66) t.set(x, y, hi, (scuff - .66) * 2.2);
    if (h2(x, y, 44) > .985) t.set(x, y, hex('#0e0f10'));
    if (h2(x, y, 45) > .997) t.set(x, y, hex('#8f9a98'));
    const r = vnoise(x, y, 8, 46); if (r > .78) t.set(x, y, rust, (r - .78) * 3);
  }
  // A worn bright lip along every 4-texel band (one model unit), so thin hoops and straps read as rounded edges.
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y += 4) { t.shade(x, y, 8); t.shade(x, y + 3, -6); }
  t.save('bunker_soot');
}

// Tarnished brass: brushed horizontal grain, polished where hands touch, dark tarnish clouds and verdigris in the low corners.
{
  const brass = hex('#b58b4a'), bright = hex('#e8c47a'), tarn = hex('#6d5128'), verd = hex('#4f9a83');
  const t = new Tex((x, y) => {
    const grain = Math.sin(y * 2.3 + Math.sin(x * .21) * 1.4) * 3 + (h2(x >> 2, y, 51) - .5) * 10;
    let c = brass.map(q => q + grain); const tn = fbm(x, y, 52); c = mix(c, tarn, Math.max(0, tn - .45) * 1.5);
    const pol = Math.max(0, 1 - Math.hypot(x - 22, y - 20) / 26); return mix(c, bright, pol * .45);
  });
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y += 8) { t.set(x, y, bright, .2); t.shade(x, y + 7, -6); }
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y++) { const v = fbm(x * 2, y * 2, 53) * (y / N + .3); if (v > .62) t.set(x, y, verd, Math.min(.8, (v - .62) * 3)); if (h2(x, y, 54) > .996) t.set(x, y, hex('#fff1c4')); }
  t.save('bunker_brass');
}

// The gauge dial, centred where the dial cube's north face lands: model (8, 9) is texel (32, 28); the face spans u 23-41, v 19-37.
// Cream enamel, a 270-degree scale from empty (lower left as seen, red) through amber to full (lower right, teal-green), read by colour alone at this size.
{
  const enamel = hex('#e9dfc4'), edgeC = hex('#9c8f6e'), ink = hex('#2a2620');
  const cx = 31.5, cy = 27.5, R = 8.6;
  const t = new Tex((x, y) => { const d = Math.hypot(x - cx, y - cy); const c = enamel.map(q => q - d * 1.6 + (h2(x, y, 61) - .5) * 6); return d > R + .4 ? mix(c, edgeC, .8) : c; });
  // Angle measured from straight up, clockwise as seen; -135 is empty (viewer's left), +135 is full.
  const at = (deg, r) => { const a = deg * Math.PI / 180; return [Math.round(cx + Math.sin(a) * r), Math.round(cy - Math.cos(a) * r)]; };
  const band = (d0, d1, col) => { for (let d = d0; d <= d1; d += 2) for (const r of [7.2, 7.8]) { const [x, y] = at(d, r); t.set(x, y, col); } };
  band(-135, -95, hex('#b8322a')); band(-94, -40, hex('#d98a28')); band(60, 135, hex('#2f8f6e'));
  for (let d = -135; d <= 135; d += 27) { const major = (d + 135) % 54 === 0; for (let r = major ? 4.9 : 5.7; r <= 6.6; r += .5) { const [x, y] = at(d, r); t.set(x, y, ink); } }
  // A glass glint across the upper left.
  for (let k = 0; k < 6; k++) { t.set(25 + k, 24 - k, hex('#ffffff'), .55); t.set(26 + k, 24 - k, hex('#ffffff'), .3); }
  // Dark ring where the bezel meets the face.
  for (let a = 0; a < 360; a += 3) { const [x, y] = at(a, R + .2); t.shade(x, y, -40); }
  t.save('bunker_dial');
}

// The nameplate, where its north face lands: model x 5.6-10.4, y 3.6-5.4 is texel u 22-41, v 42-49. Raised brass letters FUEL on dark enamel, a screw at each end.
{
  const t = new Tex((x, y) => hex('#2c2a26').map(q => q + (h2(x, y, 71) - .5) * 8));
  t.rect(22, 42, 20, 8, hex('#b58b4a')); for (let x = 22; x < 42; x++) { t.shade(x, 42, 40); t.shade(x, 49, -40); } for (let y = 42; y < 50; y++) { t.shade(22, y, 25); t.shade(41, y, -30); }
  t.rect(24, 43, 16, 6, hex('#2b3438'));
  const glyph = (rows, x0, y0) => rows.forEach((row, j) => [...row].forEach((ch, i) => { if (ch !== '#') return; t.set(x0 + i, y0 + j, hex('#e3bd6d')); if (j === rows.length - 1 || rows[j + 1][i] !== '#') t.shade(x0 + i, y0 + j + 1, -8); }));
  const F = ['###', '#..', '##.', '#..'], U = ['#.#', '#.#', '#.#', '###'], E = ['###', '#..', '##.', '###'], L = ['#..', '#..', '#..', '###'];
  [F, U, E, L].forEach((g, i) => glyph(g, 25 + i * 4, 44));
  for (const x of [22, 40]) { t.set(x, 45, hex('#6b5530')); t.set(x + 1, 45, hex('#f2d792')); t.set(x, 46, hex('#f2d792')); t.set(x + 1, 46, hex('#6b5530')); }
  t.save('bunker_plate');
}

// Quilted aether silk: twill-woven, each diamond pillow puffed and lit from the upper left with its own faint aether sheen,
// seams sunk and saddle-stitched, a tuft at each pillow's heart and a brass grommet where the seams cross.
{
  const base = hex('#e2dbec'), seam = hex('#8a7cad'), thread = hex('#6f5f98'), sheenA = hex('#cfe9ec'), sheenB = hex('#e9d6ee');
  const t = new Tex((x, y) => {
    const u = (x + y) % 16, v = (x - y + 64) % 16, d = Math.min(u, 16 - u, v, 16 - v);
    const pu = Math.floor((x + y) / 16), pv = Math.floor((x - y + 64) / 16), pid = (pu * 3 + pv * 5) % 4;
    const lu = (u - 8) / 8, lv = (v - 8) / 8;
    const puff = Math.min(d, 7) / 7; let shade = (puff ** .55) * 34 - 24 - lu * 18 + lv * 8;
    // Twill: a diagonal over-two under-two weave, faint at the pillow's crown where the fabric is stretched.
    shade += ((x * 2 + y) % 4 < 2 ? 3 : -3) * (1.2 - puff * .6) + (h2(x, y, 81) - .5) * 4;
    let c = mix(base, pid % 2 ? sheenA : sheenB, .25 + .15 * Math.sin(u * .4 + pid));
    if (d <= 1) c = mix(c, seam, d === 0 ? .6 : .28);
    return c.map(q => q + shade);
  });
  // Saddle stitches either side of each seam: violet thread dashes catching light on one side.
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
    const u = (x + y) % 16, v = (x - y + 64) % 16;
    if ((u === 2 || v === 2) && (x + y * 3) % 4 < 2) { t.set(x, y, thread, .75); t.shade(x + 1, y, 12); }
    if ((u === 14 || v === 14) && (x + y * 3) % 4 < 2) t.set(x, y, thread, .55);
  }
  // A tuft dimple at each pillow's centre: a tiny pinched cross.
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) if ((x + y) % 16 === 8 && (x - y + 64) % 16 === 8) {
    t.set(x, y, thread, .9); t.shade(x - 1, y, -18); t.shade(x + 1, y, -22); t.shade(x, y - 1, -14); t.shade(x, y + 1, -26); t.shade(x - 1, y - 1, 16); t.shade(x + 1, y + 1, -16); }
  // Brass grommets at the seam crossings, with a dark eye and a lit rim.
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) if ((x + y) % 16 === 0 && (x - y + 64) % 16 === 0) {
    const px = (x + 63) % 64, py = (y + 63) % 64;
    for (const [i, j, c] of [[0, 0, '#f3d995'], [1, 0, '#d8b066'], [2, 0, '#b58b4a'], [0, 1, '#d8b066'], [1, 1, '#3d2c16'], [2, 1, '#8a6534'], [0, 2, '#b58b4a'], [1, 2, '#8a6534'], [2, 2, '#5e4422']])
      t.set((px + i) % 64, (py + j) % 64, hex(c));
    t.shade((px + 3) % 64, (py + 2) % 64, -16); t.shade((px + 2) % 64, (py + 3) % 64, -16);
  }
  t.save('silk');
}
console.log(fs.readdirSync(OUT).join(' '));
