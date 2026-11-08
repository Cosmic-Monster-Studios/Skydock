#!/usr/bin/env node
/**
 * Slices each formed multiblock engine of assets-source/blockbench/engines-multiblock.mjs into one block model per cell,
 * a shape map, moving and glowing piece models, and an emitter file. See the README beside this script.
 *
 * Usage: node tools/model-assets/slice-engines.mjs
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(HERE, '..', '..');
const RESOURCES = path.join(ROOT, 'common', 'src', 'main', 'resources');
const ASSETS = path.join(RESOURCES, 'assets', 'skydock');

/** Source material → engine tile under textures/block/engine/. */
export const TILE = {
  brass: 'brass', edge: 'brass_plate', dark: 'gunmetal', iron: 'iron_plate', teal: 'teal_plate', cream: 'cream',
  wood: 'spruce_planks', amber: 'fire', glow: 'glow', violet: 'violet_crystal', leather: 'spruce_beam', canvas: 'cream',
  blueprint: 'teal', coal: 'coal', hazard: 'hazard'
};
/** Materials drawn at full brightness: never part of a body cell, always a piece. */
export const GLOWING = new Set(['amber', 'glow', 'violet']);
/** Size (x, y, z in blocks), era and FORMED value of each engine. x is width, y height, z length (south face at z = length - 1). */
export const DESIGNS = {
  steam_engine_small: { size: [4, 4, 3], era: 'steam', formed: 1 },
  steam_engine_medium: { size: [7, 6, 4], era: 'steam', formed: 2 },
  turbine_engine_medium: { size: [7, 5, 4], era: 'turbine', formed: 1 },
  turbine_engine_large: { size: [11, 6, 5], era: 'turbine', formed: 2 },
  aether_engine_large: { size: [9, 8, 7], era: 'aether', formed: 1 }
};
/** Each era's controller block, which keeps its own model while unformed. */
export const CONTROLLERS = { steam: 'steam_engine_controls', turbine: 'turbine_engine_controls', aether: 'aether_engine_breech' };
const FORMED_MAX = 2;
/** Body slices are authored facing south; the controller block's own model is authored facing north (the importer's rule). */
const SLICE_Y = { south: 0, west: 90, north: 180, east: 270 };
const OWN_Y = { north: 0, east: 90, south: 180, west: 270 };
const WORKING_SHARE = 0.4;
const MAX_BOXES = 8;

const r4 = v => +v.toFixed(4);

/** A fixed UV region on a face that was cut at block boundaries keeps only its share of the region, so a dial split in two
 * shows half a dial on each side rather than a squeezed whole one. f/t are the cube's corners, pf/pt the piece's. */
export function subUv(dir, [u0, v0, u1, v1], f, t, pf, pt) {
  const fr = (a, v) => (t[a] - f[a] ? (v - f[a]) / (t[a] - f[a]) : 0);
  const [ua, uFlip, va, vFlip] = { south: [0, 0, 1, 1], north: [0, 1, 1, 1], east: [2, 1, 1, 1], west: [2, 0, 1, 1], up: [0, 0, 2, 0], down: [0, 0, 2, 1] }[dir];
  const span = (a, flip, lo, hi) => {
    let p = fr(a, pf[a]), q = fr(a, pt[a]);
    if (flip) [p, q] = [1 - q, 1 - p];
    return [lo + (hi - lo) * p, lo + (hi - lo) * q];
  };
  const [a, b] = span(ua, uFlip, u0, u1), [c, d] = span(va, vFlip, v0, v1);
  return [a, c, b, d].map(r4);
}

/** Face UVs from the cube's own position, so tiles line up across neighbouring cubes and blocks. */
export function uvs(f, t) {
  const fit = (a, b) => {
    if (b - a > 16) return [0, 16];
    const s = Math.floor(a / 16) * 16;
    a -= s; b -= s;
    if (b > 16) { a -= b - 16; b = 16; }
    return [a, b];
  };
  const r = (u0, u1, v0, v1) => { const [a, b] = fit(u0, u1), [c, d] = fit(v0, v1); return [a, c, b, d].map(r4); };
  const [x0, y0, z0] = f, [x1, y1, z1] = t;
  return {
    north: r(16 - x1, 16 - x0, 16 - y1, 16 - y0), south: r(x0, x1, 16 - y1, 16 - y0),
    east: r(16 - z1, 16 - z0, 16 - y1, 16 - y0), west: r(z0, z1, 16 - y1, 16 - y0),
    up: r(x0, x1, z0, z1), down: r(x0, x1, 16 - z1, 16 - z0)
  };
}

const lowCorner = c => [0, 1, 2].map(a => Math.min(c.from[a], c.to[a]));
const highCorner = c => [0, 1, 2].map(a => Math.max(c.from[a], c.to[a]));
const isPiece = c => c.group !== undefined || GLOWING.has(c.material);
const volume = (f, t) => (t[0] - f[0]) * (t[1] - f[1]) * (t[2] - f[2]);

/** Faces of one element: world-aligned UVs (from uvF/uvT), fixed regions cut to the piece's share, per-face tile overrides. */
function faces(c, uvF, uvT, pieceF, pieceT, textures) {
  const out = {};
  const f = lowCorner(c), t = highCorner(c);
  for (const [dir, u] of Object.entries(uvs(uvF, uvT))) {
    const o = c.faces?.[dir], tile = typeof o === 'string' ? o : o?.tile;
    const key = tile ? 't_' + tile : c.material;
    textures.add(key);
    out[dir] = { uv: o?.uv ? subUv(dir, o.uv, f, t, pieceF, pieceT) : u, texture: '#' + key };
  }
  return out;
}

function textureMap(keys) {
  const map = {};
  for (const key of [...keys].sort()) {
    const tile = key.startsWith('t_') ? key.slice(2) : TILE[key];
    if (!tile) throw new Error(`no engine tile for material ${key}`);
    map[key] = `skydock:block/engine/${tile}`;
  }
  return map;
}

/** Collision for one cell: its body elements voxelised at 2 px and greedily merged; the elements' bounding box if that takes
 * more than eight boxes; nothing if the elements fill less than 1 px³. Boxes are [x0, y0, z0, x1, y1, z1] in cell px. */
function boxes(elements) {
  const clipped = elements.map(e => [e.from.map(v => Math.min(16, Math.max(0, v))), e.to.map(v => Math.min(16, Math.max(0, v)))])
    .filter(([f, t]) => [0, 1, 2].every(a => t[a] > f[a]));
  if (clipped.reduce((s, [f, t]) => s + volume(f, t), 0) < 1) return [];
  const N = 8, grid = new Uint8Array(N * N * N), at = (x, y, z) => (x * N + y) * N + z;
  for (const [f, t] of clipped) {
    const lo = f.map(v => Math.floor(v / 2 + 1e-6)), hi = t.map(v => Math.ceil(v / 2 - 1e-6));
    for (let x = lo[0]; x < hi[0]; x++) for (let y = lo[1]; y < hi[1]; y++) for (let z = lo[2]; z < hi[2]; z++) grid[at(x, y, z)] = 1;
  }
  const out = [];
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y++) for (let z = 0; z < N; z++) {
    if (!grid[at(x, y, z)]) continue;
    let z1 = z; while (z1 + 1 < N && grid[at(x, y, z1 + 1)]) z1++;
    const row = (xx, yy) => { for (let zz = z; zz <= z1; zz++) if (!grid[at(xx, yy, zz)]) return false; return true; };
    let y1 = y; while (y1 + 1 < N && row(x, y1 + 1)) y1++;
    const slab = xx => { for (let yy = y; yy <= y1; yy++) if (!row(xx, yy)) return false; return true; };
    let x1 = x; while (x1 + 1 < N && slab(x1 + 1)) x1++;
    for (let xx = x; xx <= x1; xx++) for (let yy = y; yy <= y1; yy++) for (let zz = z; zz <= z1; zz++) grid[at(xx, yy, zz)] = 0;
    out.push([x * 2, y * 2, z * 2, (x1 + 1) * 2, (y1 + 1) * 2, (z1 + 1) * 2]);
  }
  if (out.length <= MAX_BOXES) return out;
  const lo = [0, 1, 2].map(a => Math.min(...clipped.map(([f]) => f[a]))), hi = [0, 1, 2].map(a => Math.max(...clipped.map(([, t]) => t[a])));
  return [[...lo, ...hi].map(r4)];
}

/**
 * Slices one engine. Returns the cells (index, model cell, controller-relative offset, role, body elements, collision boxes),
 * the moving and glowing pieces, the emitters and the count of elements that could not be placed inside model bounds.
 */
export function slice(cubes, rigs = {}, emitters = []) {
  const hi = [0, 1, 2].map(a => Math.max(...cubes.map(c => Math.max(c.from[a], c.to[a]))));
  const dims = [0, 1, 2].map(a => Math.max(1, Math.round(hi[a] / 16 - 1e-6 + 0.4999)));
  const cellRange = (a, x0, x1) => {
    const clamp = i => Math.min(dims[a] - 1, Math.max(0, i));
    if (x1 - x0 < 1e-6) return [clamp(Math.floor(x0 / 16))];
    const out = [];
    for (let i = clamp(Math.floor(x0 / 16)); i <= clamp(Math.ceil(x1 / 16) - 1); i++) out.push(i);
    return out;
  };

  /** Unrotated cubes are clipped to cell bounds; a rotated cube goes whole to a cell whose model bounds can hold it, or is
   * halved along its longest side (both halves turn about the same origin) until each half fits. */
  function place(c) {
    const f = lowCorner(c), t = highCorner(c), out = [];
    if (!c.rotation) {
      for (const i of cellRange(0, f[0], t[0])) for (const j of cellRange(1, f[1], t[1])) for (const k of cellRange(2, f[2], t[2])) {
        const cell = [i, j, k];
        const cf = f.map((v, a) => (cell[a] > 0 ? Math.max(v, cell[a] * 16) : v) - cell[a] * 16);
        const ct = t.map((v, a) => (cell[a] < dims[a] - 1 ? Math.min(v, cell[a] * 16 + 16) : v) - cell[a] * 16);
        out.push([cell, cf, ct, null]);
      }
      return out;
    }
    const clampCell = (v, a) => Math.min(dims[a] - 1, Math.max(0, Math.floor(v / 16)));
    const ax = c.rotation.findIndex(v => v);
    const half = (pf, pt) => {
      const fits = cell => [...pf, ...pt].every((v, n) => v - cell[n % 3] * 16 >= -16 && v - cell[n % 3] * 16 <= 32);
      const options = [[0, 1, 2].map(a => clampCell((pf[a] + pt[a]) / 2, a))];
      for (const i of cellRange(0, pf[0], pt[0])) for (const j of cellRange(1, pf[1], pt[1])) for (const k of cellRange(2, pf[2], pt[2])) options.push([i, j, k]);
      const cell = options.find(fits);
      if (cell) {
        const rot = { angle: c.rotation[ax], axis: 'xyz'[ax], origin: c.origin.map((v, a) => r4(v - cell[a] * 16)) };
        out.push([cell, pf.map((v, a) => v - cell[a] * 16), pt.map((v, a) => v - cell[a] * 16), rot]);
        return;
      }
      const long = [0, 1, 2].reduce((m, a) => (pt[a] - pf[a] > pt[m] - pf[m] ? a : m), 0), mid = (pf[long] + pt[long]) / 2;
      half(pf, pt.map((v, a) => (a === long ? mid : v)));
      half(pf.map((v, a) => (a === long ? mid : v)), pt);
    };
    half(f, t);
    return out;
  }

  const cells = new Map();
  const cellAt = cell => {
    const key = cell.join(',');
    if (!cells.has(key)) cells.set(key, { cell, elements: [], bodyCubes: [], textures: new Set(), total: 0, working: 0, outlet: false });
    return cells.get(key);
  };
  let dropped = 0;
  for (const c of cubes) {
    for (const [cell, cf, ct, rot] of place(c)) {
      const slot = cellAt(cell), v = volume(cf, ct);
      slot.total += v;
      if (c.role === 'working') slot.working += v;
      if (c.role === 'outlet') slot.outlet = true;
      if (isPiece(c)) continue;
      if ([...cf, ...ct].some(x => x < -16 || x > 32)) { dropped++; console.error('  dropped', c.name, JSON.stringify([cf, ct])); continue; }
      const abs = (p, n) => p + cell[n] * 16;
      const el = { name: c.name, from: cf.map(r4), to: ct.map(r4), faces: faces(c, cf, ct, cf.map(abs), ct.map(abs), slot.textures) };
      if (rot) el.rotation = rot;
      slot.elements.push(el);
      if (!slot.bodyCubes.includes(c)) slot.bodyCubes.push(c);
    }
  }

  const [w, , l] = dims, home = [Math.floor(w / 2), 0, l - 1];
  const ordered = [...cells.values()].sort((a, b) => a.cell[1] - b.cell[1] || a.cell[2] - b.cell[2] || a.cell[0] - b.cell[0]);
  if (!cells.has(home.join(','))) throw new Error(`no formed cell at the controller position ${home}`);
  const out = ordered.map((s, index) => {
    const isHome = s.cell.every((v, a) => v === home[a]);
    const role = isHome ? 'controller'
      : s.cell[2] === 0 && s.outlet ? 'outlet'
      : s.total > 0 && s.working / s.total >= WORKING_SHARE ? 'working' : 'casing';
    return {
      index, cell: s.cell, offset: [s.cell[0] - home[0], s.cell[1], s.cell[2] - home[2]], role,
      elements: s.elements, bodyCubes: s.bodyCubes, textures: s.textures, boxes: boxes(s.elements)
    };
  });

  // Pieces: one per rig (its non-glowing cubes), a `<rig>_glow` for a rig's glowing cubes, and `glow` for the static glowing cubes.
  const corner = home.map(v => v * 16);
  const pieceCubes = {}, pieceRig = {};
  for (const name of Object.keys(rigs)) {
    const mine = cubes.filter(c => c.group === name);
    if (!mine.length) throw new Error(`rig ${name} has no cubes`);
    const body = mine.filter(c => !GLOWING.has(c.material)), lit = mine.filter(c => GLOWING.has(c.material));
    if (body.length) { pieceCubes[name] = body; pieceRig[name] = name; }
    if (lit.length) { pieceCubes[name + '_glow'] = lit; pieceRig[name + '_glow'] = name; }
  }
  const stray = cubes.filter(c => c.group !== undefined && !rigs[c.group]);
  if (stray.length) throw new Error(`cubes in unknown rig ${stray[0].group}`);
  const staticGlow = cubes.filter(c => c.group === undefined && GLOWING.has(c.material));
  if (staticGlow.length) { pieceCubes.glow = staticGlow; pieceRig.glow = null; }

  // A rig and its glow share one frame, so the renderer draws both with the same transform.
  const frames = {};
  const frameOf = list => {
    const lo = [0, 1, 2].map(a => Math.min(...list.map(c => lowCorner(c)[a]))), up = [0, 1, 2].map(a => Math.max(...list.map(c => highCorner(c)[a])));
    const extent = Math.max(...[0, 1, 2].map(a => up[a] - lo[a]));
    const scale = Math.max(1, Math.ceil(extent / 48 - 1e-9));
    const centre = [0, 1, 2].map(a => (lo[a] + up[a]) / 2);
    return { scale, centre, origin: centre.map((v, a) => r4(v - 8 * scale - corner[a])) };
  };
  for (const name of Object.keys(rigs)) frames[name] = frameOf(cubes.filter(c => c.group === name));
  if (staticGlow.length) frames.glow = frameOf(staticGlow);

  const pieces = Object.entries(pieceCubes).map(([name, list]) => {
    const frame = frames[pieceRig[name] ?? 'glow'];
    const toModel = p => p.map((v, a) => r4((v - frame.centre[a]) / frame.scale + 8));
    const textures = new Set();
    const elements = list.map(c => {
      const f = lowCorner(c), t = highCorner(c);
      const el = { name: c.name, from: toModel(f), to: toModel(t), faces: faces(c, f, t, f, t, textures) };
      if (c.rotation) {
        const ax = c.rotation.findIndex(v => v);
        el.rotation = { angle: c.rotation[ax], axis: 'xyz'[ax], origin: toModel(c.origin) };
      }
      return el;
    });
    for (const el of elements) if ([...el.from, ...el.to].some(x => x < -16 - 1e-6 || x > 32 + 1e-6)) { dropped++; console.error('  dropped piece element', name, el.name); }
    return { name, rig: pieceRig[name], scale: frame.scale, origin: frame.origin, elements, textures };
  });

  return { dims, corner, cells: out, pieces, pieceCubes, frames, rigs, emitters, cubes: cubes.length, dropped };
}

function model(elements, textures) {
  const map = textureMap(textures);
  const counts = {};
  for (const el of elements) for (const face of Object.values(el.faces)) counts[face.texture] = (counts[face.texture] ?? 0) + 1;
  const top = Object.entries(counts).sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))[0];
  map.particle = top ? map[top[0].slice(1)] : 'skydock:block/engine/iron_plate';
  return { textures: map, elements };
}

/** One block model per cell, authored facing south, with the cell's body elements only. */
export function cellModels(s) {
  return s.cells.map(c => ({ index: c.index, model: model(c.elements, c.textures) }));
}

/** One model per moving or glowing piece, scaled down by `scale` about its frame so it fits model bounds. */
export function pieceModels(s) {
  return s.pieces.map(p => ({ name: p.name, scale: p.scale, origin: p.origin, model: model(p.elements, p.textures) }));
}

/** The classpath shape map: size, and per cell its controller-relative offset (controller facing south), role and boxes. */
export function shapeJson(id, s) {
  return { id, size: s.dims, cells: s.cells.map(c => ({ index: c.index, offset: c.offset, role: c.role, boxes: c.boxes })) };
}

/** The client emitter file: steam chuffs per crank turn, rig pieces with their motion, the static glow and particle points.
 * Every px value is in the engine frame relative to the controller cell's lower north-west corner. */
export function emitterJson(s) {
  const rel = p => p.map((v, a) => r4(v - s.corner[a]));
  const pieces = Object.entries(s.rigs).map(([name, rig]) => {
    const frame = s.frames[name];
    const axis = rig.axis ?? (rig.kind === 'piston' ? 'y' : rig.kind === 'conrod' ? s.rigs[rig.crank]?.axis : undefined);
    if (!axis) throw new Error(`rig ${name} has no axis`);
    const out = { id: name, kind: rig.kind, axis };
    if (rig.pivot) out.pivot = rel(rig.pivot);
    out.origin = frame.origin;
    out.speed = rig.speed ?? 1;
    if (rig.distance !== undefined) out.distance = rig.distance;
    if (rig.cycles !== undefined) out.cycles = rig.cycles;
    for (const key of ['crank', 'phase', 'throw', 'rod']) if (rig[key] !== undefined) out[key] = rig[key];
    out.scale = frame.scale;
    out.body = Boolean(s.pieceCubes[name]);
    out.glow = Boolean(s.pieceCubes[name + '_glow']);
    return out;
  });
  const chuffs = 2 * Object.values(s.rigs).filter(r => r.kind === 'piston').length;
  return {
    chuffs, pieces,
    glow: s.frames.glow ? { origin: s.frames.glow.origin, scale: s.frames.glow.scale } : null,
    emitters: s.emitters.map(e => ({ name: e.name, kind: e.kind, at: rel(e.at), dir: e.dir, rate: e.rate }))
  };
}

/** One variant per cell and facing; slices are authored facing south. */
export function bodyBlockstate(id, s) {
  const variants = {};
  for (const c of s.cells) for (const [facing, y] of Object.entries(SLICE_Y)) {
    variants[`cell=${c.index},facing=${facing}`] = { model: `skydock:block/${id}/cell_${c.index}`, ...(y ? { y } : {}) };
  }
  return { variants };
}

/** A controller draws its own model unformed (or at a FORMED value with no design), and the controller cell's slice of design n
 * at formed=n. `designs` maps a FORMED value to { id, controller } (the design id and its controller cell index). */
export function controllerBlockstate(block, designs) {
  const variants = {};
  for (const facing of ['north', 'east', 'south', 'west']) for (let formed = 0; formed <= FORMED_MAX; formed++) for (const lit of [false, true]) {
    const d = designs[formed];
    const y = d ? SLICE_Y[facing] : OWN_Y[facing];
    variants[`facing=${facing},formed=${formed},lit=${lit}`] = { model: d ? `skydock:block/${d.id}/cell_${d.controller}` : `skydock:block/${block}`, ...(y ? { y } : {}) };
  }
  return { variants };
}

/** Pretty JSON with arrays of numbers kept on one line. */
function format(value) {
  return JSON.stringify(value, null, 2).replace(/\[\s+(-?[\d.e+-]+(?:,\s+-?[\d.e+-]+)*)\s+\]/g, (_, body) => `[${body.split(/,\s+/).join(', ')}]`) + '\n';
}
function write(file, value) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, format(value));
}

async function main() {
  const { models, rigs, emitters, ids } = await import(pathToFileURL(path.join(ROOT, 'assets-source', 'blockbench', 'engines-multiblock.mjs')).href);
  const index = [], byEra = {};
  let failed = false;
  for (const [art, id] of Object.entries(ids)) {
    const design = DESIGNS[id];
    if (!design) throw new Error(`no design for ${id}`);
    const s = slice(models[art], rigs[art] ?? {}, emitters[art] ?? []);
    if (s.dims.join() !== design.size.join()) { console.error(`${id}: sliced size ${s.dims} differs from the design's ${design.size}`); failed = true; }
    if (s.dropped) failed = true;

    // Stale output first: the cell models of this engine and every piece of it.
    fs.rmSync(path.join(ASSETS, 'models', 'block', id), { recursive: true, force: true });
    for (const dir of ['blockstates', path.join('models', 'block')]) {
      const full = path.join(ASSETS, dir);
      for (const f of fs.existsSync(full) ? fs.readdirSync(full) : []) if (f.startsWith(id + '_') && f.endsWith('.json')) fs.rmSync(path.join(full, f));
    }

    for (const { index: n, model } of cellModels(s)) write(path.join(ASSETS, 'models', 'block', id, `cell_${n}.json`), model);
    for (const { name, model } of pieceModels(s)) {
      write(path.join(ASSETS, 'models', 'block', `${id}_${name}.json`), model);
      write(path.join(ASSETS, 'blockstates', `${id}_${name}.json`), { variants: { '': { model: `skydock:block/${id}_${name}` } } });
    }
    write(path.join(ASSETS, 'blockstates', `${id}.json`), bodyBlockstate(id, s));
    write(path.join(ASSETS, 'skydock_emitters', `${id}.json`), emitterJson(s));
    write(path.join(RESOURCES, 'skydock', 'engines', `${id}.json`), shapeJson(id, s));
    index.push({ id, pieces: s.pieces.map(p => p.name) });
    const controller = s.cells.find(c => c.role === 'controller').index;
    (byEra[design.era] ??= {})[design.formed] = { id, controller };

    const roles = { casing: 0, working: 0, outlet: 0, controller: 0 };
    for (const c of s.cells) roles[c.role]++;
    const elements = s.cells.reduce((n, c) => n + c.elements.length, 0);
    console.log(`${id}: ${s.cubes} cubes, size ${s.dims.join('x')}, ${s.cells.length} cells, ${elements} elements, ${s.pieces.length} pieces `
      + `(${s.pieces.map(p => p.scale > 1 ? `${p.name}/${p.scale}` : p.name).join(' ')}), roles casing ${roles.casing} working ${roles.working} `
      + `outlet ${roles.outlet} controller ${roles.controller}, dropped ${s.dropped}`);
  }
  write(path.join(RESOURCES, 'skydock', 'engines', 'index.json'), { engines: index });
  for (const [era, block] of Object.entries(CONTROLLERS)) write(path.join(ASSETS, 'blockstates', `${block}.json`), controllerBlockstate(block, byEra[era] ?? {}));
  if (failed) { console.error('Slicing failed.'); process.exitCode = 1; }
}

if (process.argv[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href) {
  main().catch(error => { console.error(`Slicing failed: ${error.message}`); process.exitCode = 1; });
}
