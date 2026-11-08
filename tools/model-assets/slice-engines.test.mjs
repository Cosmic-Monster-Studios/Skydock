import { test } from 'node:test';
import assert from 'node:assert/strict';
import { models, rigs, emitters, ids } from '../../assets-source/blockbench/engines-multiblock.mjs';
import { slice, cellModels, pieceModels, emitterJson, GLOWING } from './slice-engines.mjs';

const CELLS = { steam_engine_small: 47, steam_engine_medium: 112, turbine_engine_medium: 112, turbine_engine_large: 241, aether_engine_large: 274 };
const sliced = Object.entries(ids).map(([art, id]) => [id, slice(models[art], rigs[art], emitters[art])]);

test('cellCountsMatchTheDesign', () => {
  assert.equal(sliced.length, 5);
  for (const [id, s] of sliced) assert.equal(s.cells.length, CELLS[id], id);
});

test('everyElementStaysInsideModelBounds', () => {
  for (const [id, s] of sliced) {
    const all = [...cellModels(s).map(m => m.model), ...pieceModels(s).map(m => m.model)];
    assert.ok(all.length > s.cells.length, id);
    for (const model of all) for (const el of model.elements)
      for (const v of [...el.from, ...el.to]) assert.ok(v >= -16 && v <= 32, `${id} ${el.name} ${v}`);
    assert.equal(s.dropped, 0, id);
  }
});

test('rigAndGlowCubesNeverReachTheBody', () => {
  for (const [id, s] of sliced) {
    for (const cell of s.cells) for (const cube of cell.bodyCubes) {
      assert.equal(cube.group, undefined, `${id} ${cube.name}`);
      assert.ok(!GLOWING.has(cube.material), `${id} ${cube.name}`);
    }
    for (const { model } of cellModels(s)) for (const el of model.elements)
      for (const face of Object.values(el.faces)) assert.ok(!['#amber', '#glow', '#violet'].includes(face.texture), `${id} ${el.name}`);
  }
});

test('exactlyOneControllerOnTheSouthFaceAndOutletsOnTheNorth', () => {
  for (const [id, s] of sliced) {
    const [w, , l] = s.dims;
    const controllers = s.cells.filter(c => c.role === 'controller');
    assert.equal(controllers.length, 1, id);
    assert.deepEqual(controllers[0].cell, [Math.floor(w / 2), 0, l - 1], id);
    assert.deepEqual(controllers[0].offset, [0, 0, 0], id);
    const outlets = s.cells.filter(c => c.role === 'outlet');
    assert.ok(outlets.length >= 1, id);
    for (const c of outlets) assert.equal(c.cell[2], 0, id);
    assert.ok(s.cells.some(c => c.role === 'working'), id);
  }
});

test('aSplitFixedUvKeepsItsShare', () => {
  const cube = { name: 'Dial', material: 'brass', from: [0, 0, 0], to: [32, 16, 16], faces: { south: { tile: 'gauge', uv: [0, 0, 8, 8] } } };
  const s = slice([cube]);
  const south = x => cellModels(s).find(m => s.cells[m.index].cell[0] === x).model.elements[0].faces.south;
  assert.deepEqual(south(0).uv, [0, 0, 4, 8]);
  assert.deepEqual(south(1).uv, [4, 0, 8, 8]);
  assert.equal(south(0).texture, '#t_gauge');
});

test('boxesAreAtMostEightPerCell', () => {
  for (const [id, s] of sliced) for (const c of s.cells) {
    assert.ok(c.boxes.length <= 8, `${id} ${c.index}`);
    for (const b of c.boxes) for (const v of b) assert.ok(v >= 0 && v <= 16, `${id} ${c.index}`);
  }
});

test('slidingPiecesCarryTheirCrank', () => {
  const [, small] = sliced[0];
  const pieces = emitterJson(small).pieces;
  const piston = pieces.find(p => p.id === 'piston_1');
  assert.deepEqual([piston.kind, piston.crank, piston.phase, piston.throw, piston.rod], ['piston', 'crank', 0, 3, 7.5]);
  const conrod = pieces.find(p => p.id === 'conrod_2');
  assert.deepEqual([conrod.crank, conrod.phase, conrod.throw, conrod.rod, conrod.axis], ['crank', 90, 3, 7.5, 'x']);
  assert.equal(pieces.find(p => p.id === 'valve_1').throw, 1.2);
  assert.equal(emitterJson(small).chuffs, 4);
});

test('aPieceScaledToFitRebuildsItsCubes', () => {
  for (const [id, s] of sliced) for (const { name, model, scale, origin } of pieceModels(s)) {
    assert.ok(Number.isInteger(scale) && scale >= 1, `${id} ${name}`);
    // origin + scale × model px gives back the engine px relative to the controller cell's corner.
    const el = model.elements[0], src = s.pieceCubes[name][0], corner = s.corner;
    const lo = [0, 1, 2].map(a => Math.min(src.from[a], src.to[a]) - corner[a]);
    for (let a = 0; a < 3; a++) assert.ok(Math.abs(origin[a] + scale * el.from[a] - lo[a]) < 1e-3, `${id} ${name}`);
  }
});
