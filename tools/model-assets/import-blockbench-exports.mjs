#!/usr/bin/env node
/**
 * Imports Java Block/Item JSON and .bbmodel files exported from Blockbench.
 * This tool never creates geometry: exports are required inputs.
 *
 * Usage:
 *   node tools/model-assets/import-blockbench-exports.mjs <export-directory>
 *
 * Expected files are <id>.json and <id>.bbmodel. Texture PNGs may be placed in
 * <export-directory>/textures/<palette>/<name>.png. A manifest.json may supply
 * per-model palette values and alternate filenames; see the README beside this
 * script. The generated PNG path is assets/skydock/textures/block/<palette>/<name>.png.
 */
import { cp, mkdir, readFile, readdir, rm, stat, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, '..', '..');
const runtimeAssets = path.join(root, 'common', 'src', 'main', 'resources', 'assets', 'skydock');
const sourceArchive = path.join(root, 'assets-source', 'blockbench');
const ids = [
  'scout_dock_controller', 'brig_dock_controller', 'cruiser_dock_controller', 'dreadnought_dock_controller',
  'helm', 'seat', 'mooring_clamp', 'ballast',
  'engine', 'engine_reinforced', 'engine_turbine', 'engine_aether',
  'lift_cell', 'brass_lantern', 'canvas_awning', 'timber_railing', 'signal_flag',
  'engine_telegraph', 'engine_telegraph_lever', 'engine_telegraph_pointer',
  'instrument_panel', 'instrument_panel_needle',
  'rudder_fin', 'rudder_fin_vane', 'stabiliser', 'stabiliser_gyro',
  'aether_envelope', 'fuel_bunker', 'fuel_bunker_needle',
  'brass_conduit', 'brass_conduit_glow',
  'steam_pipe', 'exhaust_trunk', 'aether_conduit', 'aether_conduit_glow',
  'steam_jet', 'steam_jet_glow', 'exhaust_jet', 'exhaust_jet_glow', 'aether_jet', 'aether_jet_glow',
  'smokestack', 'speed_pennant', 'landing_skid',
  'boarding_ramp', 'boarding_ramp_tread', 'mooring_post',
  'boiler_plating', 'steam_cylinder', 'steam_outlet', 'steam_engine_controls',
  'turbine_casing', 'turbine_rotor_housing', 'exhaust_outlet', 'turbine_engine_controls',
  'oil_tank',
  'aether_frame', 'aether_resonator', 'aether_outlet', 'aether_engine_breech',
  'crystal_rack', 'budding_aether',
  'aether_crystal_cluster_0', 'aether_crystal_cluster_1', 'aether_crystal_cluster_2',
  'brass_porthole',
  'searchlight', 'searchlight_yoke', 'searchlight_head', 'searchlight_lens',
  'running_light', 'running_light_glow',
  'nameplate',
  'ships_bell', 'ships_bell_swing',
  'figurehead',
  'rope_net', 'rope_ladder',
  'chart_table',
  'armour_plate',
  'aether_cannon', 'aether_cannon_barrel', 'aether_cannon_barrel_glow',
  'start_gate', 'ring_gate', 'ring_gate_segment',
  'harbour_master', 'fuel_pump', 'repair_gantry', 'harbour_beacon', 'harbour_balloon'
];
const horizontalIds = new Set(['helm', 'seat', 'mooring_clamp', 'ballast', 'engine', 'engine_reinforced', 'engine_turbine', 'engine_aether', 'canvas_awning', 'timber_railing', 'signal_flag', 'engine_telegraph', 'instrument_panel', 'rudder_fin', 'stabiliser', 'fuel_bunker', 'speed_pennant', 'boarding_ramp', 'steam_engine_controls', 'turbine_engine_controls', 'aether_engine_breech', 'oil_tank', 'crystal_rack', 'nameplate', 'rope_net', 'rope_ladder', 'chart_table', 'aether_cannon', 'start_gate', 'ring_gate', 'harbour_master', 'fuel_pump', 'repair_gantry']);
// Blocks laid along a horizontal axis: the runners of a landing skid.
const axisIds = new Set(['landing_skid']);
// Blocks whose multipart blockstate is Java-owned: each is imported as named part models plus an item model that uses one of them.
// Only the railing may still be imported as a single legacy model.
const partSets = {
  timber_railing: { parts: ['post', 'side', 'inventory'], item: 'inventory', legacy: true },
  brass_conduit: { parts: ['core', 'arm', 'inventory'], item: 'inventory' },
  steam_pipe: { parts: ['core', 'side', 'inventory'], item: 'inventory' },
  exhaust_trunk: { parts: ['core', 'side', 'inventory'], item: 'inventory' },
  aether_conduit: { parts: ['core', 'side', 'inventory'], item: 'inventory' },
  smokestack: { parts: ['segment', 'top'], item: 'top' },
  searchlight: { parts: ['base', 'inventory'], item: 'inventory' },
  running_light: { parts: ['white'], item: 'white' },
  ships_bell: { parts: ['base', 'inventory'], item: 'inventory' },
  figurehead: { parts: ['eagle', 'dragon', 'automaton'], item: 'eagle' },
  armour_plate: { parts: ['dent0', 'dent1', 'dent2', 'dent3'], item: 'dent0' }
};
const liftBitOrder = ['east', 'west', 'up', 'down', 'south', 'north'];
const displayDefaults = {
  thirdperson_righthand: { rotation: [75, 45, 0], translation: [0, 2.5, 0], scale: [0.375, 0.375, 0.375] },
  thirdperson_lefthand: { rotation: [75, 45, 0], translation: [0, 2.5, 0], scale: [0.375, 0.375, 0.375] },
  firstperson_righthand: { rotation: [0, 45, 0], scale: [0.4, 0.4, 0.4] },
  firstperson_lefthand: { rotation: [0, 225, 0], scale: [0.4, 0.4, 0.4] },
  gui: { rotation: [30, 225, 0], scale: [0.625, 0.625, 0.625] },
  ground: { translation: [0, 3, 0], scale: [0.25, 0.25, 0.25] },
  fixed: { rotation: [0, 180, 0], scale: [0.5, 0.5, 0.5] }
};

function fail(message) { throw new Error(message); }
function basename(value) {
  return path.basename(String(value).replace(/\\\\/g, '/')).replace(/\.png$/i, '');
}
function paletteFor(texturePath, entry, manifest) {
  const configured = entry?.palette ?? manifest.palette;
  if (configured) return configured;
  const normalized = String(texturePath).replace(/\\\\/g, '/');
  const parts = normalized.split('/');
  if (parts.length > 1) return parts.at(-2);
  const named = basename(texturePath).match(/^([^_]+)__(.+)$/);
  return named ? named[1] : 'palette';
}
function textureLocation(texturePath, entry, manifest) {
  const palette = paletteFor(texturePath, entry, manifest);
  const name = basename(texturePath).replace(/^[^_]+__(.+)$/, '$1');
  return `skydock:block/${palette}/${name}`;
}
function validateElement(element, modelPath, index) {
  for (const key of ['from', 'to']) {
    if (!Array.isArray(element[key]) || element[key].length !== 3 || element[key].some(value => !Number.isFinite(value) || value < -16 || value > 32)) {
      fail(`${modelPath}: element ${index} has an invalid ${key}; Minecraft 1.21.1 permits coordinates only within -16..32.`);
    }
  }
  // A flat plane (no thickness along one axis, such as a pane of glass) is a valid Minecraft element; a line or point is not.
  if (element.from.some((value, axis) => value > element.to[axis]) || element.from.filter((value, axis) => value === element.to[axis]).length > 1) {
    fail(`${modelPath}: element ${index} has an empty or inverted bounds.`);
  }
  if (element.rotation) {
    const rotation = element.rotation;
    if (!['x', 'y', 'z'].includes(rotation.axis) || ![-45, -22.5, 0, 22.5, 45].includes(rotation.angle) ||
        !Array.isArray(rotation.origin) || rotation.origin.length !== 3 || rotation.origin.some(value => !Number.isFinite(value))) {
      fail(`${modelPath}: element ${index} has a rotation unsupported by Minecraft 1.21.1.`);
    }
  }
}
function defaultParticle(id) {
  if (id === 'lift_cell') return 'canvas';
  if (id === 'aether_envelope') return 'silk';
  if (id === 'fuel_bunker') return 'bunker_iron';
  if (id === 'fuel_bunker_needle') return 'bunker_brass';
  if (id.startsWith('timber_railing_')) return 'wood';
  if (id.startsWith('brass_conduit')) return 'conduit_brass';
  if (id.startsWith('steam_pipe')) return 'lagging_cream';
  if (id.startsWith('exhaust_trunk')) return 'trunk_flange';
  if (id.startsWith('exhaust_jet')) return 'blued_lip';
  if (id.startsWith('aether_conduit')) return 'brass_plate';
  if (id.startsWith('aether_jet')) return 'brass_plate';
  if (id.startsWith('smokestack')) return 'stack_iron';
  if (id === 'speed_pennant') return 'conduit_brass';
  if (id === 'landing_skid') return 'skid_iron';
  if (id === 'boarding_ramp' || id === 'boarding_ramp_tread') return 'ramp_timber';
  if (id === 'mooring_post' || id === 'harbour_mooring_post') return 'post_copper';
  if (new Set(['helm', 'seat', 'mooring_clamp', 'canvas_awning', 'timber_railing', 'signal_flag']).has(id)) return 'wood';
  if (id === 'steam_engine_controls' || id.startsWith('steam_') || id === 'boiler_plating') return 'iron_plate';
  if (id === 'oil_tank' || id.startsWith('turbine_') || id === 'exhaust_outlet') return 'gunmetal';
  if (id === 'budding_aether') return 'budding_aether';
  if (id.startsWith('aether_crystal_cluster_')) return 'violet_crystal';
  if (id.startsWith('aether_') || id === 'crystal_rack') return 'brass';
  if (new Set(['scout_dock_controller', 'brig_dock_controller', 'cruiser_dock_controller', 'dreadnought_dock_controller']).has(id)) return 'teal';
  return 'brass';
}
function normalizeModel(raw, modelPath, entry, manifest, id) {
  if (!raw || typeof raw !== 'object' || !Array.isArray(raw.elements)) fail(`${modelPath}: expected a Java Block/Item model with an elements array.`);
  raw.elements.forEach((element, index) => validateElement(element, modelPath, index));
  const textures = raw.textures && typeof raw.textures === 'object' ? raw.textures : {};
  for (const [key, value] of Object.entries(textures)) {
    if (typeof value === 'string' && !value.startsWith('#')) textures[key] = textureLocation(value, entry, manifest);
  }
  if (!textures.particle) textures.particle = textureLocation(`${defaultParticle(id)}.png`, entry, manifest);
  raw.parent = 'block/block';
  // Blockbench's current Java exporter emits this metadata, but Minecraft 1.21.1
  // model JSON does not consume it.
  delete raw.format_version;
  raw.gui_light = 'front';
  raw.display = { ...displayDefaults, ...(raw.display ?? {}) };
  return raw;
}
async function json(file) {
  try { return JSON.parse((await readFile(file, 'utf8')).replace(/^\uFEFF/, '')); }
  catch (error) { fail(`${file}: invalid JSON (${error.message}).`); }
}
async function findPngs(directory) {
  const found = [];
  async function visit(current) {
    for (const item of await readdir(current, { withFileTypes: true })) {
      const child = path.join(current, item.name);
      if (item.isDirectory()) await visit(child);
      else if (item.isFile() && item.name.toLowerCase().endsWith('.png')) found.push(child);
    }
  }
  await visit(directory);
  return found;
}
function liftStates() {
  const variants = {};
  for (let mask = 0; mask < 64; mask += 1) {
    const state = liftBitOrder.map((name, bit) => `${name}=${Boolean(mask & (1 << bit))}`).join(',');
    variants[state] = { model: `skydock:block/lift_cell_${mask}` };
  }
  return { variants };
}
function blockState(id) {
  if (id === 'lift_cell') return liftStates();
  if (axisIds.has(id)) return { variants: { 'axis=z': { model: `skydock:block/${id}` }, 'axis=x': { model: `skydock:block/${id}`, y: 90 } } };
  if (!horizontalIds.has(id)) return { variants: { '': { model: `skydock:block/${id}` } } };
  return { variants: {
    'facing=north': { model: `skydock:block/${id}` },
    'facing=east': { model: `skydock:block/${id}`, y: 90 },
    'facing=south': { model: `skydock:block/${id}`, y: 180 },
    'facing=west': { model: `skydock:block/${id}`, y: 270 }
  } };
}
async function ensure(file) { await mkdir(path.dirname(file), { recursive: true }); }
async function writeJson(file, value) { await ensure(file); await writeFile(file, `${JSON.stringify(value, null, 2)}\n`); }
function liftFileName(pattern, mask, extension) {
  if (Array.isArray(pattern)) return pattern[mask];
  return String(pattern ?? `lift_cell_{mask}.${extension}`).replace('{mask}', String(mask));
}
async function exists(file) { return stat(file).then(() => true).catch(() => false); }
async function importLiftCell(input, entry, manifest) {
  for (let mask = 0; mask < 64; mask += 1) {
    const rawName = liftFileName(entry.raw, mask, 'json');
    if (!rawName) fail('manifest.json: lift_cell raw model list must contain all 64 variants.');
    const rawPath = path.join(input, rawName);
    const model = normalizeModel(await json(rawPath), rawPath, entry, manifest, 'lift_cell');
    await writeJson(path.join(runtimeAssets, 'models', 'block', `lift_cell_${mask}.json`), model);

    const bbName = liftFileName(entry.bbmodel, mask, 'bbmodel');
    const variantSource = path.join(input, bbName);
    const sharedSource = path.join(input, 'lift_cell.bbmodel');
    const source = await exists(variantSource) ? variantSource : sharedSource;
    if (!(await exists(source))) fail(`Missing Blockbench source for lift_cell_${mask}: expected ${bbName} or lift_cell.bbmodel.`);
    await ensure(path.join(sourceArchive, `lift_cell_${mask}.bbmodel`));
    await cp(source, path.join(sourceArchive, `lift_cell_${mask}.bbmodel`));
  }
  // The original scaffold used a single cube_all lift_cell model. The runtime
  // now resolves only the authored mask models, beginning at lift_cell_0.
  await rm(path.join(runtimeAssets, 'models', 'block', 'lift_cell.json'), { force: true });
  await writeJson(path.join(runtimeAssets, 'models', 'item', 'lift_cell.json'), { parent: 'skydock:block/lift_cell_0' });
  await writeJson(path.join(runtimeAssets, 'blockstates', 'lift_cell.json'), blockState('lift_cell'));
}
async function importModel(input, runtimeId, entry, manifest) {
  const rawName = entry.raw ?? `${runtimeId}.json`;
  const bbName = entry.bbmodel ?? `${runtimeId}.bbmodel`;
  const rawPath = path.join(input, rawName);
  const bbPath = path.join(input, bbName);
  const model = normalizeModel(await json(rawPath), rawPath, entry, manifest, runtimeId);
  await writeJson(path.join(runtimeAssets, 'models', 'block', `${runtimeId}.json`), model);
  await ensure(path.join(sourceArchive, `${runtimeId}.bbmodel`));
  await cp(bbPath, path.join(sourceArchive, `${runtimeId}.bbmodel`));
}
async function importPartSet(input, id, entry, manifest) {
  const set = partSets[id];
  if (!entry.parts || typeof entry.parts !== 'object') fail(`manifest.json: ${id}.parts must define ${set.parts.join(', ')} exports.`);
  const names = Object.keys(entry.parts);
  if (names.length !== set.parts.length || names.some(name => !set.parts.includes(name))) {
    fail(`manifest.json: ${id}.parts accepts exactly ${set.parts.join(', ')}.`);
  }
  for (const name of set.parts) {
    const part = entry.parts[name];
    if (!part || typeof part !== 'object') fail(`manifest.json: ${id}.parts.${name} must be an object.`);
    await importModel(input, `${id}_${name}`, part, manifest);
  }
  // The connected multipart blockstate is Java/blockstate-owned. Deliberately do
  // not write it here: importing geometry must not replace its connections.
  await writeJson(path.join(runtimeAssets, 'models', 'item', `${id}.json`), { parent: `skydock:block/${id}_${set.item}` });
}
async function main() {
  const exportDirectory = process.argv[2];
  if (!exportDirectory) fail('Usage: node tools/model-assets/import-blockbench-exports.mjs <export-directory>');
  const input = path.resolve(exportDirectory);
  if (!(await stat(input)).isDirectory()) fail(`${input} is not a directory.`);
  const manifestPath = path.join(input, 'manifest.json');
  const manifest = await stat(manifestPath).then(() => json(manifestPath)).catch(() => ({}));
  const configuredIds = manifest.ids ?? ids;
  if (!Array.isArray(configuredIds)) fail(`${manifestPath}: ids must be an array when provided.`);
  const acceptedIds = new Set(ids);
  for (const id of configuredIds) if (!acceptedIds.has(id)) fail(`${manifestPath}: unsupported model id ${id}.`);
  const models = manifest.models ?? {};
  for (const id of configuredIds) {
    const entry = models[id] ?? {};
    if (id === 'lift_cell') {
      await importLiftCell(input, entry, manifest);
      continue;
    }
    if (partSets[id] && (entry.parts || !partSets[id].legacy)) {
      await importPartSet(input, id, entry, manifest);
      continue;
    }
    await importModel(input, id, entry, manifest);
    // A piece is a hidden block a part renderer draws: it has a blockstate but no item, so it gets no item model.
    if (entry.piece !== true) await writeJson(path.join(runtimeAssets, 'models', 'item', `${id}.json`), { parent: `skydock:block/${id}` });
    // "blockstate": false leaves the blockstate to the Java-side writer that owns it (the engine controllers' slicer, the crystal cluster stages).
    if (entry.blockstate !== false) await writeJson(path.join(runtimeAssets, 'blockstates', `${id}.json`), blockState(id));
  }
  // Only declared texture inputs are importable. Renders and other review
  // artifacts may live beside exports without becoming Minecraft textures.
  const textureDirectory = path.join(input, 'textures');
  const importedTextures = await exists(textureDirectory) ? await findPngs(textureDirectory) : [];
  for (const texture of importedTextures) {
    const output = textureLocation(path.relative(input, texture), {}, manifest).replace('skydock:block/', '');
    const target = path.join(runtimeAssets, 'textures', 'block', `${output}.png`);
    await ensure(target);
    await cp(texture, target);
  }
  console.log(`Imported ${configuredIds.length} Blockbench models from ${input}.`);
}

main().catch(error => { console.error(`Import failed: ${error.message}`); process.exitCode = 1; });
