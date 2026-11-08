// Shared texture painter for the palette_v2 tile scripts: a PNG writer, deterministic hash and tiling value noise, colour helpers and a 64px canvas.
// A script calls outputDirectory(<its file name>) once; Tex.save then writes <output-directory>/<name>.png.
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path';
export const N = 64;
let out = null;

/** Reads the output directory from the command line, creates it and returns it. */
export function outputDirectory(script) {
  out = process.argv[2];
  if (!out) { console.error(`usage: node ${script} <output-directory>`); process.exit(1); }
  fs.mkdirSync(out, { recursive: true });
  return out;
}

const crcT = Array.from({ length: 256 }, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = b => { let c = ~0; for (const x of b) c = crcT[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (t, d) => { const l = Buffer.alloc(4); l.writeUInt32BE(d.length); const td = Buffer.concat([Buffer.from(t), d]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); };
export const png = (px, w = N, h = N) => { const raw = Buffer.alloc((w * 4 + 1) * h); for (let y = 0; y < h; y++) { raw[y * (w * 4 + 1)] = 0; for (let x = 0; x < w * 4; x++) raw[y * (w * 4 + 1) + 1 + x] = px[y * w * 4 + x]; }
  const ih = Buffer.alloc(13); ih.writeUInt32BE(w, 0); ih.writeUInt32BE(h, 4); ih[8] = 8; ih[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ih), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]); };

// Deterministic hash noise and a tiling value noise.
export const h2 = (x, y, s = 0) => { let n = (x * 374761393 + y * 668265263 + s * 2147483647) | 0; n = (n ^ (n >>> 13)) * 1274126177 | 0; return ((n ^ (n >>> 16)) >>> 0) / 4294967295; };
export const vnoise = (x, y, cell, s) => { const p = N / cell, gx = x / cell, gy = y / cell, x0 = Math.floor(gx), y0 = Math.floor(gy), fx = gx - x0, fy = gy - y0;
  const g = (a, b) => h2(((a % p) + p) % p, ((b % p) + p) % p, s), sm = t => t * t * (3 - 2 * t);
  const a = g(x0, y0) + (g(x0 + 1, y0) - g(x0, y0)) * sm(fx), b = g(x0, y0 + 1) + (g(x0 + 1, y0 + 1) - g(x0, y0 + 1)) * sm(fx); return a + (b - a) * sm(fy); };
export const fbm = (x, y, s) => vnoise(x, y, 16, s) * .5 + vnoise(x, y, 8, s + 1) * .3 + vnoise(x, y, 4, s + 2) * .2;
export const hex = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
export const mix = (a, b, t) => a.map((q, i) => q + (b[i] - q) * t);

export class Tex {
  constructor(base) { this.px = Buffer.alloc(N * N * 4); if (base) this.fill((x, y) => base(x, y)); }
  get(x, y) { const i = ((y & 63) * N + (x & 63)) * 4; return [this.px[i], this.px[i + 1], this.px[i + 2], this.px[i + 3]]; }
  set(x, y, c, a = 1) { if (x < 0 || y < 0 || x >= N || y >= N) return; const i = (y * N + x) * 4, o = this.get(x, y);
    for (let k = 0; k < 3; k++) this.px[i + k] = Math.max(0, Math.min(255, Math.round(o[k] + (c[k] - o[k]) * a))); this.px[i + 3] = 255; }
  fill(f) { for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) { const c = f(x, y); const i = (y * N + x) * 4; for (let k = 0; k < 3; k++) this.px[i + k] = Math.max(0, Math.min(255, Math.round(c[k]))); this.px[i + 3] = 255; } }
  shade(x, y, d) { const c = this.get(x, y); this.set(x, y, c.slice(0, 3).map(q => q + d)); }
  rect(x, y, w, h, c, a = 1) { for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) this.set(i, j, c, a); }
  rivet(x, y, head, lit, dark) { this.set(x, y, lit); this.set(x + 1, y, head); this.set(x, y + 1, head); this.set(x + 1, y + 1, dark); this.shade(x + 2, y + 1, -18); this.shade(x + 1, y + 2, -18); this.shade(x + 2, y + 2, -12); }
  save(name) { if (!out) throw new Error('call outputDirectory() before saving'); fs.writeFileSync(path.join(out, name + '.png'), png(this.px)); }
}
