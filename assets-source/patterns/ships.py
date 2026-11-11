#!/usr/bin/env python3
"""Writes Skydock's ship pattern files; standard library only.
Run from the repository root: python3 assets-source/patterns/ships.py [id ...]

With no ids it writes every ship in SHIPS, in table order; an id that is not in SHIPS stops it before anything is written.
Each ship goes to common/src/main/resources/data/skydock/skydock_patterns/<id>.json, the file the game loads and the tests
read: the committed JSON is the artifact, and this script is how it is made.

Coordinates are box-relative: a ship's box is (W, H, L), and a cell (x, y, z) stands in the dock at
((tier width - W) // 2 + x, y, 3 + z). The bow faces low z, the dock's controller."""
import json
import math
import re
import sys
from collections.abc import Callable
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / "common/src/main/resources"
PATTERNS = RESOURCES / "data/skydock/skydock_patterns"
ENGINES = RESOURCES / "skydock/engines"
EMITTERS = RESOURCES / "assets/skydock/skydock_emitters"
TAGS = RESOURCES / "data/skydock/tags/block"

TIERS = {"scout": (32, 20, 32), "brig": (48, 28, 48), "cruiser": (64, 36, 64), "dreadnought": (96, 48, 96)}
FRONT_MARGIN = 3

# Material name -> (block id, default props, decoration flag, solid flag). Solid marks a full cube that fences and panes connect to; mark a
# vanilla material solid exactly when its faces are sturdy, as vanilla's own fence and pane test reads them. A raw block id passed to put
# is never solid. Plating, running lights and figureheads always author their colour or design (a default is matched by no audit).
Palette = {
    "plank": ("minecraft:spruce_planks", {}, False, True),
    "dark": ("minecraft:dark_oak_planks", {}, False, True),
    "log": ("minecraft:spruce_log", {"axis": "y"}, False, True),
    "keel": ("minecraft:spruce_log", {"axis": "z"}, False, True),
    "lift": ("skydock:lift_cell", {d: "false" for d in ("north", "east", "south", "west", "up", "down")}, False, True),
    "helm": ("skydock:helm", {"facing": "south"}, False, False),
    "clamp": ("skydock:mooring_clamp", {"facing": "south"}, False, False),
    "railing": ("skydock:timber_railing", {"north": "false", "east": "false", "south": "false", "west": "false", "waterlogged": "false"}, True, False),
    "lantern": ("skydock:brass_lantern", {}, True, False),
    "hull_lantern": ("skydock:brass_lantern", {}, False, False),
    "white": ("skydock:riveted_plating", {"color": "white"}, False, True),
    "teal": ("skydock:riveted_plating", {"color": "teal"}, False, True),
    "brass": ("skydock:riveted_plating", {"color": "brass"}, False, True),
    "blue": ("skydock:riveted_plating", {"color": "blue"}, False, True),
    "yellow": ("skydock:riveted_plating", {"color": "yellow"}, False, True),
    "black": ("skydock:riveted_plating", {"color": "black"}, False, True),
    "red": ("skydock:riveted_plating", {"color": "red"}, False, True),
    "porthole": ("skydock:brass_porthole", {}, False, True),
    "canopy": ("skydock:canopy_glass", {}, False, True),
    "skid": ("skydock:landing_skid", {"axis": "z"}, False, False),
    "envelope": ("skydock:aether_envelope", {}, False, False),
    "panel": ("skydock:instrument_panel", {"facing": "south"}, False, False),
    "ladder": ("skydock:rope_ladder", {"facing": "west"}, False, False),
    "fence": ("minecraft:spruce_fence", {"north": "false", "east": "false", "south": "false", "west": "false", "waterlogged": "false"}, False, False),
    "ramp": ("skydock:boarding_ramp", {"facing": "south"}, False, False),
    "searchlight": ("skydock:searchlight", {"facing": "north"}, False, False),
    "smokestack": ("skydock:smokestack", {"up": "false"}, False, False),
    "red_light": ("skydock:running_light", {"color": "red", "facing": "up"}, True, False),
    "green_light": ("skydock:running_light", {"color": "green", "facing": "up"}, True, False),
    "white_light": ("skydock:running_light", {"color": "white", "facing": "up"}, True, False),
    "figurehead": ("skydock:figurehead", {"design": "eagle", "facing": "north"}, True, False),
    "pennant": ("skydock:speed_pennant", {"facing": "south"}, True, False),
    "carpet": ("minecraft:cyan_carpet", {}, True, False),
    "blue_carpet": ("minecraft:blue_carpet", {}, True, False),
    "awning": ("skydock:canvas_awning", {"facing": "north"}, True, False),
    "bell": ("skydock:ships_bell", {"facing": "south"}, True, False),
    "nameplate": ("skydock:nameplate", {"facing": "south"}, True, False),
    "bookshelf": ("minecraft:bookshelf", {}, False, True),
    "bed": ("minecraft:cyan_bed", {"facing": "north", "occupied": "false", "part": "head"}, False, False),
    "glass_slab": ("skydock:canopy_glass_slab", {"type": "bottom"}, False, False),
    "glass_stairs": ("skydock:canopy_glass_stairs", {"facing": "east", "half": "bottom", "shape": "straight"}, False, False),
    "chart_table": ("skydock:chart_table", {"facing": "south"}, False, False),
    "barrel": ("minecraft:barrel", {"facing": "east", "open": "false"}, False, True),
    "chest": ("minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"}, False, False),
    "furnace": ("minecraft:furnace", {"facing": "west", "lit": "false"}, False, True),
    "blast_furnace": ("minecraft:blast_furnace", {"facing": "west", "lit": "false"}, False, True),
    "crafting_table": ("minecraft:crafting_table", {}, False, True),
    "chain": ("minecraft:chain", {"axis": "y", "waterlogged": "false"}, False, False),
    "net": ("skydock:rope_net", {"facing": "west"}, False, False),
    "white_bed": ("minecraft:white_bed", {"facing": "north", "occupied": "false", "part": "head"}, False, False),
    "white_carpet": ("minecraft:white_carpet", {}, True, False),
    "hay": ("minecraft:hay_block", {"axis": "y"}, False, True),
    "oak_fence": ("minecraft:oak_fence", {"north": "false", "east": "false", "south": "false", "west": "false", "waterlogged": "false"}, False, False),
    "gate": ("minecraft:oak_fence_gate", {"facing": "east", "in_wall": "false", "open": "false", "powered": "false"}, False, False),
    "conduit": ("skydock:brass_conduit", {d: "false" for d in ("north", "east", "south", "west", "up", "down")}, True, False),
    "stairs": ("minecraft:spruce_stairs", {"facing": "east", "half": "bottom", "shape": "straight", "waterlogged": "false"}, False, False),
    "flag": ("skydock:signal_flag", {"facing": "south"}, True, False),
    "birch": ("minecraft:birch_planks", {}, False, True),
    "wool": ("minecraft:white_wool", {}, False, True),
    "seat": ("skydock:seat", {"facing": "north"}, False, False),
    "lamp": ("minecraft:lantern", {"hanging": "false", "waterlogged": "false"}, False, False),
    "red_carpet": ("minecraft:red_carpet", {}, True, False),
    "telegraph": ("skydock:engine_telegraph", {"facing": "south"}, False, False),
    "armour": ("skydock:armour_plate", {"dents": "0"}, False, True),
    "cannon": ("skydock:aether_cannon", {"facing": "north"}, False, False),
    "stabiliser": ("skydock:stabiliser", {"facing": "north"}, False, False),
    "rudder": ("skydock:rudder_fin", {"facing": "south"}, False, False),
    "black_wool": ("minecraft:black_wool", {}, False, True),
    "black_carpet": ("minecraft:black_carpet", {}, True, False),
    "black_banner": ("minecraft:black_banner", {"rotation": "8"}, True, False),
    "skull": ("minecraft:wither_skeleton_wall_skull", {"facing": "north"}, False, False),
    "bars": ("minecraft:iron_bars", {"north": "false", "east": "false", "south": "false", "west": "false", "waterlogged": "false"}, False, False),
    "dark_fence": ("minecraft:dark_oak_fence", {"north": "false", "east": "false", "south": "false", "west": "false", "waterlogged": "false"}, False, False),
    "dark_stairs": ("minecraft:dark_oak_stairs", {"facing": "east", "half": "bottom", "shape": "straight", "waterlogged": "false"}, False, False),
    "dark_slab": ("minecraft:dark_oak_slab", {"type": "bottom", "waterlogged": "false"}, False, False),
    "dark_trapdoor": ("minecraft:dark_oak_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, False, False),
}

# Design id -> (era, the controller's formed value), as EngineDesign.ALL.
DESIGNS = {
    "steam_engine_small": ("steam", 1),
    "steam_engine_medium": ("steam", 2),
    "turbine_engine_medium": ("turbine", 1),
    "turbine_engine_large": ("turbine", 2),
    "aether_engine_large": ("aether", 1),
}
# Era -> (controller, duct, jet, fuel store) block ids.
ERA_BLOCKS = {
    "steam": ("skydock:steam_engine_controls", "skydock:steam_pipe", "skydock:steam_jet", "skydock:fuel_bunker"),
    "turbine": ("skydock:turbine_engine_controls", "skydock:exhaust_trunk", "skydock:exhaust_jet", "skydock:oil_tank"),
    "aether": ("skydock:aether_engine_breech", "skydock:aether_conduit", "skydock:aether_jet", "skydock:crystal_rack"),
}
OLD_ENGINES = {"skydock:engine", "skydock:engine_reinforced", "skydock:engine_turbine", "skydock:engine_aether"}

DIRECTIONS = {"north": (0, 0, -1), "east": (1, 0, 0), "south": (0, 0, 1), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "down", "down": "up"}
HORIZONTAL = ("north", "east", "south", "west")


def _tag(name):
    path = TAGS / f"{name}.json"
    return set(json.loads(path.read_text())["values"]) if path.exists() else set()


# What a brass conduit links to besides other conduits (BrassConduitBlock.JOINED_TAGS), read from the shipped tag files.
CONDUIT_JOINS = set().union(*(_tag(t) for t in ("engines", "fuel_bunkers", "oil_tanks", "crystal_racks", "engine_controllers", "engine_bodies")))
# Blocks a timber railing joins besides railings: full cubes. Engine bodies, ducts and stores are not, so a railing beside one stays open.
SOLID = {block for block, _, _, solid in Palette.values() if solid} | {jet for _, _, jet, _ in ERA_BLOCKS.values()} \
    | {controls for controls, _, _, _ in ERA_BLOCKS.values()}


def steam_variant(id, steam):
    """A turbine design's builder takes steam=False; with steam=True it builds its twin. Returns (pattern id, steam_twin_of) for Ship:
    the twin is "<id>_steam" and names its original by its namespaced id, as PatternJson reads it. The twin lays the same hull with a
    steam medium for each turbine medium, two side by side for each turbine large, Fuel Bunkers for Oil Tanks, and steam pipes and jets
    run from the outlets engine() returns for the engines it actually places. SHIPS lists "<id>": <id> and
    "<id>_steam": lambda: <id>(steam=True)."""
    return (f"{id}_steam", f"skydock:{id}") if steam else (id, None)


class Ship:
    """A pattern being built: cells keyed (x, y, z), each [block id, props, decoration]."""

    def __init__(self, id, tier, box, unlock=None, steam_twin_of=None):
        self.id, self.tier, self.box, self.unlock, self.steam_twin_of = id, tier, tuple(box), unlock, steam_twin_of
        self.cells = {}

    def put(self, x, y, z, material, replace=False, **props):
        """Writes a palette material (or a raw block id, as hull) at a cell; a different block already there raises unless replace."""
        if material in Palette:
            block, defaults, decoration, _ = Palette[material]
        else:
            block, defaults, decoration = material, {}, False
        state = dict(defaults)
        state.update({k: str(v).lower() for k, v in props.items()})
        key = (x, y, z)
        previous = self.cells.get(key)
        if previous is not None and not replace:
            if previous[0] != block or previous[2] != decoration:
                raise ValueError(f"{self.id}: conflicting blocks at {key}: {previous[0]} and {block}")
            return
        self.cells[key] = [block, state, decoration]

    def remove(self, x, y, z):
        self.cells.pop((x, y, z), None)

    def offset(self):
        width = TIERS[self.tier][0]
        return (width - self.box[0]) // 2, 0, FRONT_MARGIN


def fill(ship, lo, hi, material, **props):
    """Fills the solid box between two corners, inclusive."""
    for x in range(lo[0], hi[0] + 1):
        for y in range(lo[1], hi[1] + 1):
            for z in range(lo[2], hi[2] + 1):
                ship.put(x, y, z, material, **props)


def box(ship, lo, hi, material, **props):
    """Fills only the six faces of the box between two corners."""
    for x in range(lo[0], hi[0] + 1):
        for y in range(lo[1], hi[1] + 1):
            for z in range(lo[2], hi[2] + 1):
                if x in (lo[0], hi[0]) or y in (lo[1], hi[1]) or z in (lo[2], hi[2]):
                    ship.put(x, y, z, material, **props)


def _round(value):
    """Java's Math.round: halves round up."""
    return math.floor(value + .5)


def hull_curve(length, half_beam, bow_run, stern_run):
    """Half-width per row z = 0..length-1: a sine-curved bow, a straight waist and a gently drawn-in stern (ShipPatterns.cutterHalf)."""
    transom = length - 1
    halves = []
    for z in range(length):
        if z == 0:
            halves.append(0)
        elif z < bow_run:
            halves.append(max(1, _round(half_beam * math.sin(math.pi / 2 * z / bow_run))))
        elif z > transom - stern_run:
            t = (z - (transom - stern_run)) / stern_run
            halves.append(half_beam - _round(half_beam * .35 * t * t))
        else:
            halves.append(half_beam)
    return halves


_SHAPES = {}


def shape(design):
    """The design's shape map, as EngineShape reads it: (index, offset, role) per cell, offsets in the frame where the controller faces south."""
    if design not in _SHAPES:
        data = json.loads((ENGINES / f"{design}.json").read_text())
        _SHAPES[design] = [(c["index"], tuple(c["offset"]), c["role"].lower()) for c in data["cells"]]
    return _SHAPES[design]


def rotate(offset, facing):
    """Turns a shape offset from the controller-faces-south frame to a controller facing `facing` (EngineShape.rotation)."""
    x, y, z = offset
    return {"south": (x, y, z), "west": (-z, y, x), "north": (-x, y, -z), "east": (z, y, -x)}[facing]


def engine_cells(design, x, y, z, facing="north"):
    """Every cell of a formed engine as (pos, index, role)."""
    cells = []
    for index, offset, role in shape(design):
        dx, dy, dz = rotate(offset, facing)
        cells.append(((x + dx, y + dy, z + dz), index, role))
    return cells


def engine(ship, design, x, y, z, facing="north"):
    """Writes a formed engine, controller at (x, y, z), raising on any occupied cell; returns its outlet cells."""
    era, formed = DESIGNS[design]
    outlets = []
    for pos, index, role in engine_cells(design, x, y, z, facing):
        if pos in ship.cells:
            raise ValueError(f"{ship.id}: {design} cell {index} at {pos} is taken by {ship.cells[pos][0]}")
        if role == "controller":
            ship.put(*pos, ERA_BLOCKS[era][0], facing=facing, formed=formed, lit="false")
        else:
            ship.put(*pos, f"skydock:{design}", cell=index, facing=facing)
        if role == "outlet":
            outlets.append(pos)
    return outlets


def smoke_cells(design, x, y, z, facing="north"):
    """The cells a formed engine's smoke emitters puff from, controller at (x, y, z): each point, given in model pixels from the
    controller cell's corner in the controller-faces-south frame, turned to the facing about the cell's centre as EngineRenderer does.
    A builder keeps these cells and everything above them open, so the smoke shows."""
    data = json.loads((EMITTERS / f"{design}.json").read_text())
    cells = []
    for emitter in data["emitters"]:
        if emitter["kind"] != "smoke":
            continue
        px, py, pz = (v / 16 for v in emitter["at"])
        dx, dy, dz = rotate((px - .5, py, pz - .5), facing)
        cells.append((x + math.floor(dx + .5), y + math.floor(dy), z + math.floor(dz + .5)))
    return cells


def edge_cells(plan):
    """The edge of a layer's plan, a set of (x, z): the cells with an empty cell among their eight neighbours, so where the plan widens
    or narrows the edge steps along the wider row and no diagonal gap opens."""
    return {(x, z) for x, z in plan if any((x + dx, z + dz) not in plan for dx in (-1, 0, 1) for dz in (-1, 0, 1))}


def keel_outlet(outlets, cx):
    """The outlet a builder pipes from: the one nearest the centre line x == cx, then the lowest, then the furthest aft, then to port."""
    return min(outlets, key=lambda o: (abs(o[0] - cx), o[1], -o[2], o[0]))


def duct(ship, era, cells, replace=False):
    """Writes the era's duct along cells; resolve_neighbours sets its arms."""
    for cell in cells:
        ship.put(*cell, ERA_BLOCKS[era][1], replace=replace, **{d: "false" for d in DIRECTIONS})


def jet(ship, era, x, y, z, blows, replace=False):
    """Writes the era's jet blowing toward `blows`."""
    ship.put(x, y, z, ERA_BLOCKS[era][2], replace=replace, facing=blows)


def store(ship, era, x, y, z, facing="north"):
    """Writes the era's fuel store: a Fuel Bunker for steam, an Oil Tank for turbines, a Crystal Rack for aether."""
    ship.put(x, y, z, ERA_BLOCKS[era][3], facing=facing)


def _era_of(block, column):
    for era, blocks in ERA_BLOCKS.items():
        if blocks[column] == block:
            return era
    return None


def _outlet_era(cell):
    """The era of an engine body cell whose role is OUTLET, else None."""
    if cell is None or not cell[0].startswith("skydock:"):
        return None
    design = cell[0].split(":", 1)[1]
    if design not in DESIGNS or "cell" not in cell[1]:
        return None
    index = int(cell[1]["cell"])
    return DESIGNS[design][0] if shape(design)[index][2] == "outlet" else None


def _duct_joins(era, side, neighbour):
    """Whether a duct of `era` shows an arm toward `neighbour` on `side` (DriveNetworks.joins)."""
    if neighbour is None:
        return False
    if _era_of(neighbour[0], 1) == era:
        return True
    if _era_of(neighbour[0], 2) == era:
        return neighbour[1].get("facing") != OPPOSITE[side]
    return _outlet_era(neighbour) == era


def _fence_family(block):
    """Wooden fences and the timber railing (tagged #minecraft:wooden_fences) join each other; the nether brick fence only its own kind."""
    if block == "skydock:timber_railing" or block.startswith("minecraft:") and block.endswith("_fence") and block != "minecraft:nether_brick_fence":
        return "wooden"
    return "nether" if block == "minecraft:nether_brick_fence" else None


def _pane(block):
    return block in ("minecraft:glass_pane", "minecraft:iron_bars") or block.startswith("minecraft:") and block.endswith("_stained_glass_pane")


def _wall(block):
    return block.startswith("minecraft:") and block.endswith("_wall")


def resolve_neighbours(ship):
    """Sets the arms of lift cells, brass conduits, ducts, smokestacks, fences, timber railings and panes from the cells around them.
    Fences and railings join their own family and solid materials, panes join panes, walls and solid materials. A fence's arm toward a
    fence gate depends on the gate's facing: a builder sets it by hand after this."""
    def at(pos, side):
        d = DIRECTIONS[side]
        return ship.cells.get((pos[0] + d[0], pos[1] + d[1], pos[2] + d[2]))

    for pos, cell in ship.cells.items():
        block = cell[0]
        if block == "skydock:lift_cell":
            for side in DIRECTIONS:
                n = at(pos, side)
                cell[1][side] = "true" if n is not None and n[0] == "skydock:lift_cell" else "false"
        elif block == "skydock:brass_conduit":
            for side in DIRECTIONS:
                n = at(pos, side)
                cell[1][side] = "true" if n is not None and (n[0] == block or n[0] in CONDUIT_JOINS) else "false"
        elif _era_of(block, 1) is not None:
            era = _era_of(block, 1)
            for side in DIRECTIONS:
                cell[1][side] = "true" if _duct_joins(era, side, at(pos, side)) else "false"
        elif block == "skydock:smokestack":
            n = at(pos, "up")
            cell[1]["up"] = "true" if n is not None and n[0] == block else "false"
        elif _fence_family(block) is not None:
            family = _fence_family(block)
            for side in HORIZONTAL:
                n = at(pos, side)
                cell[1][side] = "true" if n is not None and (_fence_family(n[0]) == family or n[0] in SOLID) else "false"
            cell[1]["waterlogged"] = "false"
        elif _pane(block):
            for side in HORIZONTAL:
                n = at(pos, side)
                cell[1][side] = "true" if n is not None and (_pane(n[0]) or _wall(n[0]) or n[0] in SOLID) else "false"
            cell[1]["waterlogged"] = "false"


def _characters():
    text = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    return text + "".join(chr(c) for c in range(0xC0, 0x2000) if chr(c).isalpha())


CHARACTERS = _characters()


def state_text(block, props):
    return block + ("[" + ",".join(f"{k}={props[k]}" for k in sorted(props)) + "]" if props else "")


def write(ship):
    """The pattern file text: keys in the shipped order, palette characters in first-seen (y, z, x) order, rows trimmed of trailing air."""
    ox, _, oz = ship.offset()
    cells = {(x + ox, y, z + oz): c for (x, y, z), c in ship.cells.items()}
    if min(p[0] for p in cells) < 0:
        raise ValueError(f"{ship.id} does not fit its dock")
    max_y = max(p[1] for p in cells)
    max_z = max(p[2] for p in cells)
    max_x = max(p[0] for p in cells)
    keys, decorations, layers = {}, [], []
    for y in range(max_y + 1):
        rows = []
        for z in range(max_z + 1):
            row = []
            for x in range(max_x + 1):
                cell = cells.get((x, y, z))
                if cell is None:
                    row.append(".")
                    continue
                key = (state_text(cell[0], cell[1]), cell[2])
                if key not in keys:
                    keys[key] = CHARACTERS[len(keys)]
                    if cell[2]:
                        decorations.append(keys[key])
                row.append(keys[key])
            rows.append("".join(row).rstrip(".") or ".")
        layers.append(rows)
    q = lambda s: json.dumps(s, ensure_ascii=False)
    out = ["{", f'  "name": {q("pattern.skydock." + ship.id + ".name")},', f'  "description": {q("pattern.skydock." + ship.id + ".description")},',
           f'  "tier": {q(ship.tier)},']
    if ship.unlock:
        out.append(f'  "unlock": {q(ship.unlock)},')
    if ship.steam_twin_of:
        out.append(f'  "steam_twin_of": {q(ship.steam_twin_of)},')
    out.append('  "palette": {')
    entries = list(keys.items())
    for i, ((text, _), char) in enumerate(entries):
        out.append(f"    {q(char)}: {q(text)}" + ("," if i < len(entries) - 1 else ""))
    out.append("  },")
    if decorations:
        out.append('  "decorations": [' + ", ".join(q(c) for c in decorations) + "],")
    out.append('  "layers": [')
    for i, rows in enumerate(layers):
        out.append("    [")
        for j, row in enumerate(rows):
            out.append(f"      {q(row)}" + ("," if j < len(rows) - 1 else ""))
        out.append("    ]" + ("," if i < len(layers) - 1 else ""))
    out.append("  ]")
    out.append("}")
    return "\n".join(out) + "\n"


def parse_state(text):
    match = re.fullmatch(r"([a-z0-9_.-]+:[a-z0-9_/.-]+)(?:\[(.*)\])?", text)
    if not match:
        raise ValueError(f"bad block state {text!r}")
    props = dict(kv.split("=", 1) for kv in match.group(2).split(",")) if match.group(2) else {}
    return match.group(1), props


def load(id):
    """A shipped pattern file read back into a Ship, its box the bounds of its cells."""
    data = json.loads((PATTERNS / f"{id}.json").read_text(encoding="utf-8"))
    palette = {k: parse_state(v) for k, v in data["palette"].items()}
    decorations = set(data.get("decorations", []))
    raw = {}
    for y, rows in enumerate(data["layers"]):
        for z, row in enumerate(rows):
            for x, char in enumerate(row):
                if char not in ". ":
                    block, props = palette[char]
                    raw[(x, y, z)] = [block, dict(props), char in decorations]
    xs, ys, zs = [p[0] for p in raw], [p[1] for p in raw], [p[2] for p in raw]
    width = max(xs) - min(xs) + 1
    ship = Ship(id, data["tier"], (width, max(ys) + 1, max(zs) - min(zs) + 1), data.get("unlock"), data.get("steam_twin_of"))
    ox, _, oz = ship.offset()
    if ox != min(xs) or oz != min(zs):
        raise ValueError(f"{id} is not centred in its dock with a {FRONT_MARGIN}-block front margin")
    for (x, y, z), cell in raw.items():
        ship.cells[(x - ox, y, z - oz)] = cell
    return ship


# ---- the freighter refits ------------------------------------------------------------------------------------------------

def _machinery(block):
    if block in OLD_ENGINES:
        return True
    if block.startswith("skydock:") and block.split(":", 1)[1] in DESIGNS:
        return True
    return any(block in blocks for blocks in ERA_BLOCKS.values())


def _freighter_base(ship):
    """Strips any drive from a freighter and fills its open deck back in: the deck at y 1 (dark rim, spruce inside), the railing round it
    at y 2 and the keel log at y 0. Returns (x0, x1, z0, z1), the deck's corners. Run first, so a refit gives the same file every time."""
    for pos in [p for p, c in ship.cells.items() if _machinery(c[0])]:
        ship.remove(*pos)
    deck = [p for p, c in ship.cells.items() if p[1] == 1]
    x0, x1 = min(p[0] for p in deck), max(p[0] for p in deck)
    z0, z1 = min(p[2] for p in deck), max(p[2] for p in deck)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            rim = x in (x0, x1) or z in (z0, z1)
            ship.put(x, 1, z, "dark" if rim else "plank")
            if rim:
                ship.put(x, 2, z, "railing")
    for z in range(z0 + 1, z1):
        ship.put((x0 + x1) // 2, 0, z, "keel")
    return x0, x1, z0, z1


def _aft_jets(count, cx):
    return {1: [cx - 1], 2: [cx - 2, cx + 2], 3: [cx - 2, cx, cx + 2], 4: [cx - 6, cx - 2, cx + 2, cx + 6]}[count]


def freighter(base, id, mounts, aft, reach, steam_twin_of=None):
    """Refits a shop freighter around multiblock engines, as the built-in haulers: each engine on the after deck with its controls to
    the bow, a duct run along the transom to the aft jets on top of it, and a run down the stern and along the keel to four lift jets in
    the bottom. `mounts` lists (design, x offset from the keel). Engines wider than the deck stand on sponsons."""
    ship = load(base)
    ship.id, ship.steam_twin_of = id, steam_twin_of
    x0, x1, z0, z1 = _freighter_base(ship)
    cx, transom, deck = (x0 + x1) // 2, z1, 2
    era = DESIGNS[mounts[0][0]][0]
    length = max(-o[2] for _, o, _ in shape(mounts[0][0])) + 1
    zc = transom - length
    outlets = []
    for design, dx in mounts:
        cells = engine_cells(design, cx + dx, deck, zc)
        for pos, _, _ in cells:
            ship.remove(*pos)
        for (x, y, z), _, _ in cells:
            if y == deck:
                for zz in (z, transom) if x < x0 or x > x1 else ():
                    ship.put(x, 1, zz, "dark")
        outlets.append(engine(ship, design, cx + dx, deck, zc))
    for dx in ([-2, 2] if len(mounts) > 1 else [-2]):
        ship.remove(cx + dx, deck, zc - 1)
        store(ship, era, cx + dx, deck, zc - 1)

    # The transom: a riser from each engine's outlets to a duct run along the stern rail, and the aft jets on top of it.
    jets = _aft_jets(aft, cx)
    lo, hi = min(jets + [cx]), max(jets + [cx])
    for engine_outlets in outlets:
        ox, oy, _ = min((o for o in engine_outlets if o[2] == transom - 1), key=lambda o: (abs(o[0] - cx), o[1], o[0]))
        duct(ship, era, [(ox, y, transom) for y in range(deck + 1, oy + 1)], replace=True)
        lo, hi = min(lo, ox), max(hi, ox)
    duct(ship, era, [(x, deck, transom) for x in range(lo, hi + 1)], replace=True)
    for x in jets:
        jet(ship, era, x, deck + 1, transom, "south", replace=True)

    # The lift jets: down the stern to the keel, forward two rows, and a cross run to a jet either side, blowing down.
    rows = [transom - 1, transom - 3]
    duct(ship, era, [(cx, y, transom) for y in range(0, deck)], replace=True)
    duct(ship, era, [(cx, 0, z) for z in range(min(rows), transom)], replace=True)
    for z in rows:
        duct(ship, era, [(x, 0, z) for x in range(cx - reach + 1, cx + reach)], replace=True)
        for x in (cx - reach, cx + reach):
            jet(ship, era, x, 0, z, "down", replace=True)

    resolve_neighbours(ship)
    old = sorted({c[0] for c in ship.cells.values() if c[0] in OLD_ENGINES})
    if old:
        raise ValueError(f"{id} still holds old engines: {old}")
    return ship


def brig_freighter():
    return freighter("brig_freighter", "brig_freighter", [("steam_engine_medium", 0)], aft=2, reach=2)


def cruiser_freighter(steam=False):
    id, twin_of = steam_variant("cruiser_freighter", steam)
    if steam:
        return freighter("cruiser_freighter", id, [("steam_engine_medium", -4), ("steam_engine_medium", 4)], aft=4, reach=3, steam_twin_of=twin_of)
    return freighter("cruiser_freighter", id, [("turbine_engine_large", 0)], aft=3, reach=3)


def dreadnought_freighter():
    return freighter("dreadnought_freighter", "dreadnought_freighter", [("aether_engine_large", 0)], aft=3, reach=3)


# ---- the civil designs ---------------------------------------------------------------------------------------------------

def rails(ship, y):
    """Timber railings round the edge of the deck below y (edge_cells), on every edge cell still open."""
    deck = {(x, z) for (x, yy, z), c in ship.cells.items() if yy == y - 1 and not c[2]}
    edge = edge_cells(deck)
    for x, z in sorted(deck, key=lambda p: (p[1], p[0])):
        if (x, z) in edge and (x, y, z) not in ship.cells:
            ship.put(x, y, z, "railing")


def gull_courier():
    """A one-pod runner, 9 x 8 x 17: a stepped hull on four skids, a white wheelhouse forward with the helm, its clamp and a searchlight,
    a railed pod pen behind it, the small steam engine aft with its bunker beside it, and a stern ramp. The keel pipe feeds an aft jet
    through the transom and a port-and-starboard pair at the bow."""
    ship = Ship("gull_courier", "scout", (9, 8, 17))
    length, cx = 17, 4
    halves = hull_curve(length, 4, 5, 4)
    bottom, hold, deck, walk = 1, 2, 3, 4

    # The hull: a narrow bottom at y 1 (teal rim), the hold's sides at y 2 (teal), and the deck at y 3 (white rim, spruce inside).
    for z in range(length):
        h = halves[z]
        for dx in range(-h, h + 1):
            x, rim = cx + dx, abs(dx) == h or z in (0, length - 1)
            ship.put(x, deck, z, "white" if rim else "plank")
            if rim:
                ship.put(x, hold, z, "teal")
            if abs(dx) <= h - 1 and z > 0:
                ship.put(x, bottom, z, "teal" if abs(dx) == h - 1 or z == length - 1 else "dark")
    for z in (5, 8, 11):
        for x in (cx - halves[z], cx + halves[z]):
            ship.put(x, hold, z, "porthole", replace=True)
    for x, z in ((2, 4), (6, 4), (2, 13), (6, 13)):
        ship.put(x, 0, z, "skid")
    for z in range(6, 10):
        for x in (cx - 1, cx + 1):
            ship.put(x, bottom, z, "lift", replace=True)

    # The wheelhouse, x 2-6 and z 2-6: white walls with a band of canopy glass at eye height, doors either side, a teal roof, and a
    # searchlight set in the front wall over the windows, switched from the pilot's place behind the helm and shining out over the bow.
    x0, x1, z0, z1 = 2, 6, 2, 6
    for y in range(walk, walk + 3):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    corner = x in (x0, x1) and z in (z0, z1)
                    ship.put(x, y, z, "canopy" if y == walk + 1 and not corner else "white")
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            ship.put(x, walk + 3, z, "teal")
    for x, facing in ((x0, "east"), (x1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, z1 - 1, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    ship.put(cx, walk, z0 + 1, "helm")
    ship.put(cx - 1, walk, z0 + 1, "clamp")
    ship.put(cx + 1, walk, z0 + 1, "hull_lantern")
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            if (x, walk, z) not in ship.cells:
                ship.put(x, walk, z, "carpet")
    ship.put(cx, walk + 2, z0, "searchlight", replace=True)
    ship.put(x0, walk + 4, z0, "red_light")
    ship.put(x1, walk + 4, z0, "green_light")
    ship.put(cx, walk + 4, z1, "pennant")

    # The foredeck: the figurehead at the stem.
    ship.put(cx, walk, 0, "figurehead")

    # The pod pen behind the wheelhouse: one open deck cell, walled by the wheelhouse and railed on three sides.
    for x, z in ((cx - 1, z1 + 1), (cx - 1, z1 + 2), (cx, z1 + 2), (cx + 1, z1 + 2), (cx + 1, z1 + 1)):
        ship.put(x, walk, z, "railing")

    # The drive: a small steam engine on the after deck, controls to the bow with a clear cell in front, the bunker to port of it.
    outlets = engine(ship, "steam_engine_small", cx, walk, 10, facing="north")
    store(ship, "steam", cx - 2, walk, 11, facing="west")
    ox, oy, oz = keel_outlet(outlets, cx)
    keel = [(ox, y, oz) for y in range(bottom, oy)] + [(cx, bottom, z) for z in range(3, length - 1)]
    duct(ship, "steam", keel + [(cx - 1, bottom, 3), (cx + 1, bottom, 3)], replace=True)
    jet(ship, "steam", cx, bottom, length - 1, "south", replace=True)
    jet(ship, "steam", cx - 2, bottom, 3, "west", replace=True)
    jet(ship, "steam", cx + 2, bottom, 3, "east", replace=True)

    # The stern: the ramp in the middle of the transom rail, lowering aft.
    ship.put(cx, walk, length - 1, "ramp")
    rails(ship, walk)

    resolve_neighbours(ship)
    return ship


def lantern_moth():
    """A night explorer, 15 x 11 x 19: a broad, shallow hull in dusky blue with a glass-banded hold below the deck, an open bridge at the
    bow, the small steam engine amidships, and a mast behind it carrying two wings: a lobe of four aether envelopes each side, ten blocks
    apart so a pop in one never reaches the other, spread on canvas. A searchlight stands in the bow pulpit and another is set in the
    belly at the forefoot, reached from the hold; red and green lights mark the wingtips, a white one the masthead, and brass lanterns
    line the rails and hang under the wings. The keel pipe feeds an aft jet under the transom and a lift jet under each lobe."""
    ship = Ship("lantern_moth", "scout", (15, 11, 19))
    length, cx = 19, 7
    halves = hull_curve(length, 6, 6, 5)
    floor, hold, deck, walk, wing = 0, 1, 3, 4, 8
    plan = {(cx + dx, z) for z in range(length) for dx in range(-halves[z], halves[z] + 1)}
    edge = edge_cells(plan)

    # The hull: the deck at y 3 (blue rim, spruce inside), the hold's sides under its edge at y 1 (blue) and y 2 (a band of canopy glass,
    # brass portholes between), and the hold's floor at y 0 under the rest, dark oak, so the hold is a room two blocks high.
    for x, z in sorted(plan, key=lambda p: (p[1], p[0])):
        ship.put(x, deck, z, "blue" if (x, z) in edge else "plank")
        if (x, z) in edge:
            ship.put(x, hold, z, "blue")
            ship.put(x, hold + 1, z, "porthole" if z % 3 == 1 and z not in (0, length - 1) else "canopy")
        else:
            ship.put(x, floor, z, "dark")

    # The bridge: the helm with its clamp and its instrument panel, mounted on a blue binnacle before it, a canvas roof on four posts,
    # and the bow pulpit before it: a searchlight on the stem between two blue bulwarks, so it shines clear over the bow and is switched
    # from the pulpit.
    ship.put(cx, walk, 4, "helm")
    ship.put(cx - 1, walk, 3, "blue")
    ship.put(cx - 1, walk, 4, "panel")
    ship.put(cx + 1, walk, 4, "clamp")
    ship.put(cx, walk, 0, "searchlight")
    ship.put(cx - 1, walk, 1, "blue")
    ship.put(cx + 1, walk, 1, "blue")
    for x in (cx - 2, cx + 2):
        for z in (3, 5):
            for y in range(walk, walk + 3):
                ship.put(x, y, z, "fence")
    for x in range(cx - 2, cx + 3):
        for z in range(3, 6):
            ship.put(x, walk + 3, z, "awning")

    # The belly searchlight: set in the floor at the forefoot, its beam clear ahead under the bow, switched from inside the hold.
    ship.put(cx, floor, 2, "searchlight", replace=True)

    # The drive: the small steam engine amidships, controls to the bow with a clear cell in front, the bunker to port of it. The keel
    # outlet's pipe drops through the deck and hold into the floor, runs aft to a jet under the transom and across to a lift jet under
    # each lobe.
    outlets = engine(ship, "steam_engine_small", cx, walk, 10, facing="north")
    store(ship, "steam", cx - 2, walk, 11, facing="west")
    ox, oy, oz = keel_outlet(outlets, cx)
    duct(ship, "steam", [(ox, y, oz) for y in range(floor, oy)] + [(cx, floor, z) for z in range(oz, length - 2)]
         + [(x, floor, oz) for x in range(cx - 4, cx + 5)], replace=True)
    jet(ship, "steam", cx, floor, length - 2, "south", replace=True)
    for x in (cx - 5, cx + 5):
        jet(ship, "steam", x, floor, oz, "down", replace=True)

    # The hatch: a rope ladder down through the deck into the hold, lit by brass lanterns and carpeted in blue.
    for y in range(hold, deck + 1):
        ship.put(cx + 3, y, 8, "ladder", replace=True)
    for x, z in ((cx - 3, 5), (cx + 3, 5), (cx - 3, 15), (cx + 3, 15), (cx, 8)):
        ship.put(x, hold, z, "hull_lantern")
    for (x, y, z), cell in sorted(ship.cells.items()):
        if y == floor and cell[0] == "minecraft:dark_oak_planks" and (x, hold, z) not in ship.cells:
            ship.put(x, hold, z, "blue_carpet")

    # The mast behind the engine, its yard out to both wingtips, and the wings: a lobe of four envelopes each side on a spread of
    # canvas, lanterns hanging beneath, a running light at each tip and the white light at the masthead.
    for y in range(walk, 11):
        ship.put(cx, y, 14, "log")
    for x in list(range(0, cx)) + list(range(cx + 1, 15)):
        ship.put(x, wing, 14, "fence")
    # Beside the engine (z 10-12) the canvas stops a block short of it each side, clear of its vents and stack.
    spread = {9: (3, 5), 10: (1, 4), 11: (0, 4), 12: (0, 4), 13: (0, 5), 15: (0, 5), 16: (1, 5), 17: (3, 5)}
    for side, facing in ((1, "west"), (-1, "east")):
        mirror = (lambda x: x) if side == 1 else (lambda x: 14 - x)
        for x, z in ((1, 12), (2, 12), (1, 13), (2, 13)):
            ship.put(mirror(x), wing, z, "envelope")
        for z, (lo, hi) in spread.items():
            for x in range(lo, hi + 1):
                if (mirror(x), wing, z) not in ship.cells:
                    ship.put(mirror(x), wing, z, "awning", facing=facing)
        for z in (11, 16):
            ship.put(mirror(3), wing - 1, z, "lantern")
    ship.put(0, wing + 1, 14, "red_light")
    ship.put(14, wing + 1, 14, "green_light")
    ship.put(cx, 11, 14, "white_light")

    # The rails round the deck, with a lantern on a post every third row each side; the pulpit stays open for the searchlight.
    rails(ship, walk)
    ship.remove(cx, walk, 1)
    for z in (4, 7, 10, 13, 16):
        for x in (cx - halves[z], cx + halves[z]):
            ship.put(x, walk + 1, z, "lantern")

    resolve_neighbours(ship)
    return ship


def zephyr_yacht(steam=False):
    """A luxury cruiser, 15 x 13 x 31, in white with a teal boot stripe: a long foredeck with the dragon figurehead, the ship's bell and
    the mooring clamp, a glass-roofed saloon with the helm at its front, a cabin behind it with a bed, bookshelves and six portholes a
    side, and the engine house aft with its controls opening onto a lobby, doors either side. Brass rails run round the deck and the
    nameplate sits on the transom under the swim platform. One medium turbine drives it through two jets in the transom and a pair at
    the bow for turning, by trunks along the keel in the sealed lower hull. The steam twin lays the same hull and engine house, laid out
    7 wide, 6 high and 4 long so either engine fits, with a medium steam engine, steam pipes and jets, and a Fuel Bunker for the Oil Tank;
    its pipes leave from that engine's own outlets, low on its aft face where the turbine's are high."""
    id, twin_of = steam_variant("zephyr_yacht", steam)
    ship = Ship(id, "brig", (15, 13, 31), steam_twin_of=twin_of)
    design = "steam_engine_medium" if steam else "turbine_engine_medium"
    era = DESIGNS[design][0]
    length, cx = 31, 7
    halves = hull_curve(length, 7, 8, 7)
    keel, bottom, deck, walk = 0, 1, 4, 5

    def layer(y, inset, z0, z1):
        """The plan of hull layer y, `inset` cells inside the deck's half-width, rows z0-z1, and its edge (8-neighbour) cells."""
        plan = {(cx + dx, z) for z in range(z0, z1 + 1) for dx in range(-(halves[z] - inset), halves[z] - inset + 1)}
        return sorted(plan, key=lambda p: (p[1], p[0])), edge_cells(plan)

    # The hull: the keel at y 0 with a strip of lift cells along the middle, the bottom at y 1 (teal rim, dark oak inside), the sides at
    # y 2 (teal) and y 3 (white), sealed, and the deck at y 4 (white rim, spruce inside) running a row further aft as a swim platform.
    plan, edge = layer(keel, 5, 2, 28)
    for x, z in plan:
        ship.put(x, keel, z, "lift" if abs(x - cx) <= 1 and 9 <= z <= 18 else "teal" if (x, z) in edge else "dark")
    plan, edge = layer(bottom, 2, 1, 29)
    for x, z in plan:
        ship.put(x, bottom, z, "teal" if (x, z) in edge else "dark")
    for y, inset, colour in ((2, 1, "teal"), (3, 0, "white")):
        plan, edge = layer(y, inset, 1, 29)
        for x, z in plan:
            if (x, z) in edge:
                ship.put(x, y, z, colour)
    plan, edge = layer(deck, 0, 0, length - 1)
    for x, z in plan:
        ship.put(x, deck, z, "white" if (x, z) in edge else "plank")

    # The foredeck: the dragon at the stem, the bell and the clamp.
    ship.put(cx, walk, 0, "figurehead", design="dragon")
    ship.put(cx, walk, 4, "bell")
    ship.put(cx + 1, walk, 2, "clamp")

    # The saloon, x 3-11 and z 7-13: white below the windows, canopy glass above with white corner posts, doors either side, and a
    # glass roof pitched with stairs along both eaves and a ridge of slabs. The helm stands at its front, the instrument panel on the
    # front wall beside it.
    x0, x1, s0, s1, c1 = 3, 11, 7, 14, 21
    for y in range(walk, walk + 3):
        for x in range(x0, x1 + 1):
            for z in range(s0, s1 + 1):
                if x in (x0, x1) or z in (s0, s1):
                    corner = x in (x0, x1) and z in (s0, s1)
                    ship.put(x, y, z, "canopy" if y > walk and z < s1 and not corner else "white")
    for x in range(x0, x1 + 1):
        for z in range(s0, s1):
            if x in (x0, x1):
                ship.put(x, walk + 3, z, "glass_stairs", facing="east" if x == x0 else "west")
            else:
                ship.put(x, walk + 3, z, "canopy")
                if cx - 1 <= x <= cx + 1 and s0 < z < s1 - 1:
                    ship.put(x, walk + 4, z, "glass_slab")
    for x, facing in ((x0, "east"), (x1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, s1 - 2, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    ship.put(cx, walk, s0 + 1, "helm")
    ship.put(cx - 1, walk, s0 + 1, "panel")
    for x in (x0 + 1, x1 - 1):
        ship.put(x, walk, s0 + 1, "hull_lantern")

    # The cabin behind it, z 14-21: white walls with six brass portholes a side, a sun deck of spruce on its roof with a teal rim, a door
    # from the saloon, a bed, bookshelves on the after wall and a lantern; carpets cover both rooms' floors.
    for y in range(walk, walk + 3):
        for x in range(x0, x1 + 1):
            for z in range(s1, c1 + 1):
                if x in (x0, x1) or z in (s1, c1):
                    ship.put(x, y, z, "porthole" if y == walk + 1 and x in (x0, x1) and s1 < z < c1 else "white")
    for x in range(x0, x1 + 1):
        for z in range(s1, c1 + 1):
            ship.put(x, walk + 3, z, "teal" if x in (x0, x1) or z in (s1, c1) else "plank")
    for y, half in ((walk, "lower"), (walk + 1, "upper")):
        ship.put(cx, y, s1, "minecraft:spruce_door", replace=True, facing="south", half=half, hinge="left", open="false", powered="false")
    ship.put(x0 + 2, walk, s1 + 1, "bed", part="head")
    ship.put(x0 + 2, walk, s1 + 2, "bed", part="foot")
    for x in (x1 - 2, x1 - 1):
        for y in (walk, walk + 1):
            ship.put(x, y, c1 - 1, "bookshelf")
    ship.put(x1 - 1, walk, s1 + 1, "hull_lantern")
    for x in range(x0 + 1, x1):
        for z in list(range(s0 + 1, s1)) + list(range(s1 + 1, c1)):
            if (x, walk, z) not in ship.cells:
                ship.put(x, walk, z, "carpet")
    ship.put(x0, walk + 4, (s1 + c1) // 2, "red_light")
    ship.put(x1, walk + 4, (s1 + c1) // 2, "green_light")

    # The engine house, x 3-11 and z 21-26 (the cabin's after wall is its front, the engine's own after face its back): the engine room
    # is the engine's width, 6 high and 4 long, so either medium fits, with a lobby in front of the controls where the fuel store stands,
    # doors to both side decks, windows onto the engine down both sides, a teal roof and a mast with the white light. Every house is
    # 9 wide, so a walk two blocks wide runs down each side from the foredeck to the after deck.
    h0, h1, e0, e1 = x0, x1, c1, 26
    for y in range(walk, walk + 6):
        for x in range(h0, h1 + 1):
            for z in range(e0, e1 + 1):
                if x in (h0, h1) or z == e0:
                    window = x in (h0, h1) and e0 + 2 <= z <= e1 - 1 and y in (walk + 1, walk + 2)
                    ship.put(x, y, z, "canopy" if window else "white")
    for x in range(h0, h1 + 1):
        for z in range(e0, e1 + 1):
            ship.put(x, walk + 6, z, "teal")
    for x, facing in ((h0, "east"), (h1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, e0 + 1, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    ship.put(cx, walk + 7, 24, "log")
    ship.put(cx, walk + 8, 24, "white_light")

    # The drive: the engine with its controls to the bow, the fuel store beside them with a lantern on it, and a vent through the roof
    # over the steam engine's stack (the turbine has none), so its smoke shows. A riser leaves the keel outlet on the after deck and drops
    # into the lower hull; there a run feeds the two transom jets, and a run along the keel the bow pair.
    zc = e0 + 2
    outlets = engine(ship, design, cx, walk, zc, facing="north")
    for x, y, z in smoke_cells(design, cx, walk, zc):
        for yy in range(y, ship.box[1]):
            ship.remove(x, yy, z)
    store(ship, era, cx - 2, walk, zc - 1)
    ship.put(cx - 2, walk + 1, zc - 1, "hull_lantern")
    ox, oy, oz = keel_outlet(outlets, cx)
    low, bow = 2, 6
    reach = halves[bow] - 1
    duct(ship, era, [(ox, y, oz + 1) for y in range(low, oy + 1)] + [(x, low, oz + 1) for x in range(ox + 1, cx + 1)]
         + [(x, low, oz + 2) for x in range(cx - 2, cx + 3)] + [(cx, low, z) for z in range(bow, oz + 1)]
         + [(x, low, bow) for x in range(cx - reach + 1, cx + reach)], replace=True)
    for x in (cx - 2, cx + 2):
        jet(ship, era, x, low, oz + 3, "south", replace=True)
    jet(ship, era, cx - reach, low, bow, "west", replace=True)
    jet(ship, era, cx + reach, low, bow, "east", replace=True)

    # The stern: the nameplate on the transom under the swim platform, and the rails round the deck.
    ship.put(cx, deck - 1, length - 1, "nameplate")
    rails(ship, walk)

    resolve_neighbours(ship)
    return ship


def prospector():
    """A mining barge, 19 x 13 x 27, in yellow-and-black hazard plating: a flat-bottomed hull on six skids with a hold below the deck,
    a wheelhouse forward with the helm, its clamp and a chart table, a derrick amidships, and ramps to port and over the stern. In the
    hold stand the barrels and chests to port, a workshop to starboard (a crafting table, a furnace and a blast furnace under a
    smokestack that climbs through the deck), and the medium steam engine aft, its controls to the bow and its bunker beside it; the
    engine stands up through the after deck into a plated house with a vent over its stack. Steam pipes in the double bottom feed two
    jets through the transom and four lift jets under the barge, two fore and two aft of its middle, so it can hover over a dig while
    loaded."""
    ship = Ship("prospector", "brig", (19, 13, 27))
    length, cx = 27, 9
    halves = [7, 8] + [9] * (length - 2)
    skids, bottom, floor, hold, deck, walk = 0, 1, 2, 3, 5, 6
    plan = {(cx + dx, z) for z in range(length) for dx in range(-halves[z], halves[z] + 1)}
    edge = edge_cells(plan)

    # The hull: the double bottom at y 1 (black rim, dark oak inside, a block of 36 lift cells either side of the keel), the hold's floor
    # at y 2 (black rim, spruce inside), its sides at y 3-4 in diagonal hazard stripes, and the deck at y 5 (yellow rim, spruce inside).
    # Six skids stand under the bottom.
    for x, z in sorted(plan, key=lambda p: (p[1], p[0])):
        rim = (x, z) in edge
        lift = abs(x - cx) in (1, 2, 3) and 8 <= z <= 13
        ship.put(x, bottom, z, "black" if rim else "lift" if lift else "dark")
        ship.put(x, floor, z, "black" if rim else "plank")
        if rim:
            for y in (hold, hold + 1):
                ship.put(x, y, z, "yellow" if (x + y + z) % 4 < 2 else "black")
        ship.put(x, deck, z, "yellow" if rim else "plank")
    for x in (cx - 6, cx + 6):
        for z in (4, 13, 22):
            ship.put(x, skids, z, "skid")

    # The wheelhouse, x 6-12 and z 2-7: yellow walls with black corners, a band of canopy glass at eye height, doors either side and a
    # black roof with the running lights. The helm stands at its front with the clamp beside it and the chart table at the helmsman's
    # right hand.
    x0, x1, z0, z1 = cx - 3, cx + 3, 2, 7
    for y in range(walk, walk + 3):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    corner = x in (x0, x1) and z in (z0, z1)
                    ship.put(x, y, z, "black" if corner else "canopy" if y == walk + 1 else "yellow")
    fill(ship, (x0, walk + 3, z0), (x1, walk + 3, z1), "black")
    for x, facing in ((x0, "east"), (x1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, z1 - 1, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    ship.put(cx, walk, z0 + 1, "helm")
    ship.put(cx - 1, walk, z0 + 1, "clamp")
    ship.put(cx + 2, walk, z0 + 2, "chart_table", facing="west")
    ship.put(cx + 1, walk, z0 + 1, "hull_lantern")
    ship.put(x0, walk + 4, z0, "red_light")
    ship.put(x1, walk + 4, z0, "green_light")

    # The hold: barrels stacked two high and four chests along the port side, the workshop along the starboard side with a smokestack
    # over the blast furnace, climbing through the deck to the top of the ship, lanterns, and a rope ladder down from the deck.
    for z in range(9, 13):
        for y in (hold, hold + 1):
            ship.put(1, y, z, "barrel")
    for z in range(14, 18):
        ship.put(1, hold, z, "chest")
    ship.put(17, hold, 12, "crafting_table")
    ship.put(17, hold, 14, "furnace")
    ship.put(17, hold, 16, "blast_furnace")
    for y in range(hold + 1, 13):
        ship.put(17, y, 16, "smokestack", replace=True)
    for x, z in ((5, 8), (13, 8), (5, 17), (13, 17)):
        ship.put(x, hold, z, "hull_lantern")
    for y in range(hold, deck + 1):
        ship.put(4, y, 14, "ladder", replace=True)

    # The derrick amidships: a mast with its boom swung out over the starboard side, a chain hanging from its end, and the white light
    # at the masthead.
    for y in range(walk, walk + 6):
        ship.put(cx, y, 11, "log")
    for x in range(cx + 1, cx + 7):
        ship.put(x, walk + 5, 11, "fence")
    for y in range(walk + 2, walk + 5):
        ship.put(cx + 6, y, 11, "chain")
    ship.put(cx, walk + 6, 11, "white_light")

    # The drive: the medium steam engine in the after hold, controls to the bow with a clear cell in front, standing up through the after
    # deck; the bunker beside it. The keel outlet's riser drops into the double bottom; there a run across the stern feeds the two transom
    # jets and a run along the keel two cross runs, each with a lift jet at either end blowing down between the skids.
    zc = 20
    cells = engine_cells("steam_engine_medium", cx, hold, zc)
    for pos, _, _ in cells:
        ship.remove(*pos)
    outlets = engine(ship, "steam_engine_medium", cx, hold, zc, facing="north")
    store(ship, "steam", cx - 4, hold, zc)

    # The engine house over the deck, x 5-13 and z 19-24: hazard-plated walls round the engine's upper works with canopy windows down
    # both sides, and a black roof with a vent over the stack, so its smoke shows.
    for y in range(walk, walk + 4):
        for x in range(cx - 4, cx + 5):
            for z in range(zc - 1, zc + 5):
                if x in (cx - 4, cx + 4) or z in (zc - 1, zc + 4):
                    corner = x in (cx - 4, cx + 4) and z in (zc - 1, zc + 4)
                    window = x in (cx - 4, cx + 4) and not corner and y == walk + 1
                    ship.put(x, y, z, "black" if corner else "canopy" if window else "yellow" if (x + y + z) % 4 < 2 else "black")
    fill(ship, (cx - 4, walk + 4, zc - 1), (cx + 4, walk + 4, zc + 4), "black")
    for x, y, z in smoke_cells("steam_engine_medium", cx, hold, zc):
        for yy in range(y, ship.box[1]):
            ship.remove(x, yy, z)
    ox, oy, oz = keel_outlet(outlets, cx)
    duct(ship, "steam", [(ox, y, oz + 1) for y in range(bottom, oy + 1)] + [(x, bottom, oz + 2) for x in range(cx - 2, cx + 3)]
         + [(cx, bottom, z) for z in range(6, oz + 2)] + [(x, bottom, z) for z in (6, zc) for x in range(cx - 3, cx + 4)], replace=True)
    for x in (cx - 2, cx + 2):
        jet(ship, "steam", x, bottom, length - 1, "south", replace=True)
    for z in (6, zc):
        for x in (cx - 4, cx + 4):
            jet(ship, "steam", x, bottom, z, "down", replace=True)

    # The deck: the port ramp at the waist, the stern ramp in the middle of the transom, the after clamp, and the rails round the rest.
    ship.put(0, walk, 13, "ramp", facing="west")
    ship.put(cx, walk, length - 1, "ramp")
    ship.put(cx + 5, walk, length - 2, "clamp")
    rails(ship, walk)

    resolve_neighbours(ship)
    return ship


def lifeline_tender(steam=False):
    """A rescue ship, 21 x 15 x 37, in red with a white sheer strake and a white cross on red either side of the bow: a deep hull with a
    sick bay on the lower deck, reached by a rope-ladder well against the port side, a bridge forward with the helm, two searchlights on
    its roof and a third at the masthead, and the engine aft, its casing standing up through the after deck. Rope nets hang down both
    sides of the waist and across the transom, outboard of everything, so a drifting pod meets them first; a boarding ramp lowers from
    each side of the deck above the nets. One large turbine drives it through trunks in the double bottom: three jets in the transom
    below the stern net, a pair at the bow for turning, and four lift jets under the keel, two fore and two aft, so it can hover over a
    crash site while the nets work. The steam twin lays the same hull with two medium steam engines side by side where the turbine stood,
    a Fuel Bunker for the Oil Tank, and steam pipes from each engine's own outlets, low on its aft face, to four transom jets and the same
    side and lift jets."""
    id, twin_of = steam_variant("lifeline_tender", steam)
    ship = Ship(id, "cruiser", (21, 15, 37), steam_twin_of=twin_of)
    era = "steam" if steam else "turbine"
    length, cx = 36, 10
    halves = hull_curve(length, 9, 8, 5)
    bottom, double, floor, lower, deck, walk = 0, 1, 2, 3, 7, 8
    nets, stern, cross = range(12, 30), length, 9

    def layer(inset, z0, z1):
        plan = {(cx + dx, z) for z in range(z0, z1 + 1) for dx in range(-(halves[z] - inset), halves[z] - inset + 1)}
        return sorted(plan, key=lambda p: (p[1], p[0])), edge_cells(plan)

    # The hull: the bottom at y 0 (red rim, dark oak inside, 70 lift cells along the keel), the double bottom at y 1 where the ducts run,
    # the lower deck's floor at y 2, its sides at y 3-6 (red, a white sheer strake at the top, portholes along the waist), and the main
    # deck at y 7 (white rim, spruce inside).
    plan, edge = layer(2, 2, length - 2)
    for x, z in plan:
        ship.put(x, bottom, z, "red" if (x, z) in edge else "lift" if abs(x - cx) <= 3 and 10 <= z <= 19 else "dark")
    plan, edge = layer(1, 1, length - 1)
    for x, z in plan:
        ship.put(x, double, z, "red" if (x, z) in edge else "dark")
    plan, edge = layer(0, 0, length - 1)
    for x, z in plan:
        ship.put(x, floor, z, "red" if (x, z) in edge else "plank")
        ship.put(x, deck, z, "white" if (x, z) in edge else "plank")
        if (x, z) in edge:
            for y in range(lower, deck):
                ship.put(x, y, z, "white" if y == deck - 1 else "red")

    # The white cross on red, on both sides of the bow ahead of the nets: a plus of five white plates whose corner plates stay red.
    for x in (cx - halves[cross], cx + halves[cross]):
        for dy, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            ship.put(x, lower + 1 + dy, cross + dz, "white", replace=True)
    for z in range(nets.start + 1, nets.stop, 3):
        for x in (cx - halves[z], cx + halves[z]):
            ship.put(x, lower + 1, z, "porthole", replace=True)

    # The nets: hung outboard of the hull sides down the waist, and across the transom, four rows deep, below the deck's edge.
    for z in nets:
        for y in range(floor, deck - 1):
            ship.put(cx - halves[z] - 1, y, z, "net", facing="west")
            ship.put(cx + halves[z] + 1, y, z, "net", facing="east")
    for x in range(cx - halves[stern - 1], cx + halves[stern - 1] + 1):
        for y in range(floor, deck - 1):
            ship.put(x, y, stern, "net", facing="south")

    # The bridge, x 6-14 and z 6-11: white walls with a band of canopy glass at eye height, doors either side and a white roof. The helm
    # stands at its front with the instrument panel on the front wall beside it; two searchlights stand on the roof's front corners and
    # the running lights on its after corners, and a mast amidships carries the third searchlight at the masthead.
    x0, x1, z0, z1 = cx - 4, cx + 4, 6, 11
    for y in range(walk, walk + 3):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    corner = x in (x0, x1) and z in (z0, z1)
                    ship.put(x, y, z, "canopy" if y == walk + 1 and not corner else "white")
    fill(ship, (x0, walk + 3, z0), (x1, walk + 3, z1), "white")
    for x, facing in ((x0, "east"), (x1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, z1 - 1, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    ship.put(cx, walk, z0 + 1, "helm")
    ship.put(cx - 1, walk, z0 + 1, "panel")
    for x in (x0 + 1, x1 - 1):
        ship.put(x, walk, z1 - 2, "hull_lantern")
    ship.put(x0, walk + 4, z0, "searchlight")
    ship.put(x1, walk + 4, z0, "searchlight")
    ship.put(x0, walk + 4, z1, "red_light")
    ship.put(x1, walk + 4, z1, "green_light")
    for y in range(walk + 4, walk + 6):
        ship.put(cx, y, 9, "log")
    ship.put(cx, walk + 6, 9, "searchlight")

    # The foredeck: the mooring clamp at the bow.
    ship.put(cx + 1, walk, 3, "clamp")

    # The rescue cabin behind the bridge, x 6-14 and z 13-21: white walls with canopy windows, doors either side, a white roof, chests of
    # supplies along its walls, a lantern and white carpet.
    c0, c1 = 13, 21
    for y in range(walk, walk + 3):
        for x in range(x0, x1 + 1):
            for z in range(c0, c1 + 1):
                if x in (x0, x1) or z in (c0, c1):
                    corner = x in (x0, x1) and z in (c0, c1)
                    ship.put(x, y, z, "canopy" if y == walk + 1 and not corner else "white")
    fill(ship, (x0, walk + 3, c0), (x1, walk + 3, c1), "white")
    for x, facing in ((x0, "east"), (x1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, c0 + 2, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    for x in (x0 + 1, x1 - 1):
        for z in range(c0 + 4, c1):
            ship.put(x, walk, z, "chest", facing="east" if x == x0 + 1 else "west")
    ship.put(cx, walk, c0 + 1, "hull_lantern")
    for x in range(x0 + 1, x1):
        for z in range(c0 + 1, c1):
            if (x, walk, z) not in ship.cells:
                ship.put(x, walk, z, "white_carpet")

    # The ladder well: a rope ladder against the port side from the lower deck up through the main deck, its top rung against the deck's
    # rim. The sick bay below it: beds along both sides, lanterns, and white carpet over the floor ahead of the engine room.
    for y in range(lower, deck + 1):
        ship.put(cx - halves[14] + 1, y, 14, "ladder", replace=True, facing="east")
    for x in (cx - 6, cx + 6):
        for z in (16, 19, 22):
            ship.put(x, lower, z - 1, "white_bed", part="head")
            ship.put(x, lower, z, "white_bed", part="foot")
    for x, z in ((cx - 3, 13), (cx + 3, 13), (cx - 3, 20), (cx + 3, 20)):
        ship.put(x, lower, z, "hull_lantern")
    for (x, y, z), cell in sorted(ship.cells.items()):
        if y == floor and 3 <= z <= 21 and cell[0] == "minecraft:spruce_planks" and (x, lower, z) not in ship.cells:
            ship.put(x, lower, z, "white_carpet")

    # The drive: the engine (or the twin's two) on the lower deck aft, controls to the bow with a clear cell in front of each, casing up
    # through the after deck, and the fuel store beside them. A riser leaves each keel outlet aft of the engine and drops into the double
    # bottom; there a keel run feeds a cross run at the transom to the aft jets, a cross run at the bow to the side jets and a lift jet
    # either side under it, and a cross run under the engine room to the two after lift jets.
    zc = 24
    mounts = [("steam_engine_medium", cx - 4), ("steam_engine_medium", cx + 4)] if steam else [("turbine_engine_large", cx)]

    # The engine house over the casing, x 4-16 and z 23-30 (x 3-17 on the twin, whose two engines' casings span x 3-17, so they stand
    # in its walls): white walls with canopy windows down both sides, a door at its front and a white roof; over each steam engine's
    # stack the roof is cut away, so its smoke shows (the turbine has none).
    half = 7 if steam else 6
    h0, h1, e0, e1 = cx - half, cx + half, zc - 1, zc + 6
    for y in range(walk, walk + 3):
        for x in range(h0, h1 + 1):
            for z in range(e0, e1 + 1):
                if x in (h0, h1) or z in (e0, e1):
                    corner = x in (h0, h1) and z in (e0, e1)
                    ship.put(x, y, z, "canopy" if y == walk + 1 and x in (h0, h1) and not corner else "white")
    fill(ship, (h0, walk + 3, e0), (h1, walk + 3, e1), "white")
    for y, leaf in ((walk, "lower"), (walk + 1, "upper")):
        ship.put(cx, y, e0, "minecraft:spruce_door", replace=True, facing="north", half=leaf, hinge="left", open="false", powered="false")
    risers = []
    for design, x in mounts:
        for pos, _, _ in engine_cells(design, x, lower, zc):
            ship.remove(*pos)
        outlets = engine(ship, design, x, lower, zc, facing="north")
        for sx, sy, sz in smoke_cells(design, x, lower, zc):
            for yy in range(sy, ship.box[1]):
                ship.remove(sx, yy, sz)
        ox, oy, oz = keel_outlet(outlets, cx)
        risers.append((ox, oz + 1))
        duct(ship, era, [(ox, y, oz + 1) for y in range(double, oy + 1)], replace=True)
    store(ship, era, cx - 2, lower, zc - 1)
    bow, aft_lift, transom = 6, max(z for _, z in risers), length - 1
    reach = halves[bow] - 1
    jets = [cx - 3, cx - 1, cx + 1, cx + 3] if steam else [cx - 2, cx, cx + 2]
    runs = [(cx, double, z) for z in range(bow, transom)] + [(x, double, transom - 1) for x in range(min(jets), max(jets) + 1)]
    runs += [(x, double, bow) for x in range(cx - reach + 1, cx + reach)]
    runs += [(x, double, aft_lift) for x in range(min([cx - 4] + [x for x, _ in risers]), max([cx + 4] + [x for x, _ in risers]) + 1)]
    for x, z in risers:
        runs += [(xx, double, z) for xx in range(min(x, cx), max(x, cx) + 1)]
    duct(ship, era, runs, replace=True)
    for x in jets:
        jet(ship, era, x, double, transom, "south", replace=True)
    jet(ship, era, cx - reach, double, bow, "west", replace=True)
    jet(ship, era, cx + reach, double, bow, "east", replace=True)
    for z in (bow, aft_lift):
        for x in (cx - 4, cx + 4):
            jet(ship, era, x, bottom, z, "down", replace=True)

    # The deck: a boarding ramp at each side of the waist, lowering over the nets, and the rails round the rest.
    ship.put(cx - halves[18], walk, 18, "ramp", facing="west")
    ship.put(cx + halves[18], walk, 18, "ramp", facing="east")
    rails(ship, walk)

    resolve_neighbours(ship)
    return ship


def horizon_surveyor(steam=False):
    """A long-range explorer, 21 x 16 x 41, in teal with a brass sheer strake, deck rim and roofs: a deep hull with a survey room on the
    lower deck, reached by a rope-ladder well against the port side, a bridge forward under an observation canopy of glass with the helm,
    two instrument panels on its front wall and the chart table, a mast over it with the white light, a berth behind it with four bunks,
    and the engine aft, its casing standing up through the after deck into a plated house. One large turbine drives it through trunks
    in the double bottom to three jets in the transom and a pair at the bow for turning, and draws on two Oil Tanks beside its controls.
    The steam twin lays the same hull with two medium steam engines side by side where the turbine stood, steam pipes from each engine's
    own outlets, low on its aft face, to four transom jets and the same side pair, and three Fuel Bunkers fed from one hopper line where
    the Oil Tanks stood: an intake hopper on the engine-house floor passes fuel into the top bunker, and a hopper under each bunker
    passes it down into the next."""
    id, twin_of = steam_variant("horizon_surveyor", steam)
    ship = Ship(id, "cruiser", (21, 16, 41), steam_twin_of=twin_of)
    era = "steam" if steam else "turbine"
    length, cx = 41, 10
    halves = hull_curve(length, 10, 9, 6)
    bottom, double, floor, lower, deck, walk = 0, 1, 2, 3, 7, 8

    def layer(inset, z0, z1):
        plan = {(cx + dx, z) for z in range(z0, z1 + 1) for dx in range(-(halves[z] - inset), halves[z] - inset + 1)}
        return sorted(plan, key=lambda p: (p[1], p[0])), edge_cells(plan)

    # The hull: the bottom at y 0 (teal rim, dark oak inside, 80 lift cells along the keel), the double bottom at y 1 where the ducts run,
    # the lower deck's floor at y 2, its sides at y 3-6 (teal, a brass sheer strake at the top, portholes along the waist), and the main
    # deck at y 7 (brass rim, spruce inside).
    plan, edge = layer(2, 2, length - 2)
    for x, z in plan:
        ship.put(x, bottom, z, "teal" if (x, z) in edge else "lift" if abs(x - cx) <= 2 and 12 <= z <= 27 else "dark")
    plan, edge = layer(1, 1, length - 1)
    for x, z in plan:
        ship.put(x, double, z, "teal" if (x, z) in edge else "dark")
    plan, edge = layer(0, 0, length - 1)
    for x, z in plan:
        ship.put(x, floor, z, "teal" if (x, z) in edge else "plank")
        ship.put(x, deck, z, "brass" if (x, z) in edge else "plank")
        if (x, z) in edge:
            for y in range(lower, deck):
                ship.put(x, y, z, "brass" if y == deck - 1 else "teal")
    for z in range(10, 32, 3):
        for x in (cx - halves[z], cx + halves[z]):
            ship.put(x, lower + 1, z, "porthole", replace=True)

    # The bridge, x 5-15 and z 6-13: teal walls at the deck, an observation canopy of glass above them on brass corner posts, doors either
    # side, and a glass roof with a brass rim. The helm stands at its front with an instrument panel on the front wall either side of it,
    # the chart table at the helmsman's right hand; the running lights stand on the roof's after corners, and a mast over the middle of
    # the roof carries the white light.
    x0, x1, z0, z1 = cx - 5, cx + 5, 6, 13
    for y in range(walk, walk + 3):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    corner = x in (x0, x1) and z in (z0, z1)
                    ship.put(x, y, z, "brass" if corner else "canopy" if y > walk else "teal")
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            ship.put(x, walk + 3, z, "brass" if x in (x0, x1) or z in (z0, z1) else "canopy")
    for x, facing in ((x0, "east"), (x1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, z1 - 1, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    ship.put(cx, walk, z0 + 1, "helm")
    for x in (cx - 1, cx + 1):
        ship.put(x, walk, z0 + 1, "panel")
    ship.put(cx + 3, walk, z0 + 3, "chart_table", facing="west")
    for x in (x0 + 1, x1 - 1):
        ship.put(x, walk, z0 + 1, "hull_lantern")
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            if (x, walk, z) not in ship.cells:
                ship.put(x, walk, z, "carpet")
    ship.put(x0, walk + 4, z1, "red_light")
    ship.put(x1, walk + 4, z1, "green_light")
    for y in range(walk + 4, walk + 8):
        ship.put(cx, y, 10, "log")
    ship.put(cx, walk + 8, 10, "white_light")

    # The foredeck: the mooring clamp at the bow.
    ship.put(cx + 1, walk, 3, "clamp")

    # The berth behind the bridge, x 5-15 and z 15-22: teal walls with brass portholes, doors either side, a brass roof, four bunks along
    # its walls, chests at its after wall, a lantern and carpet.
    b0, b1 = 15, 22
    for y in range(walk, walk + 3):
        for x in range(x0, x1 + 1):
            for z in range(b0, b1 + 1):
                if x in (x0, x1) or z in (b0, b1):
                    corner = x in (x0, x1) and z in (b0, b1)
                    ship.put(x, y, z, "porthole" if y == walk + 1 and not corner else "teal")
    fill(ship, (x0, walk + 3, b0), (x1, walk + 3, b1), "brass")
    for x, facing in ((x0, "east"), (x1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, b0 + 1, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    for x in (x0 + 1, x1 - 1):
        for z in (b0 + 2, b0 + 5):
            ship.put(x, walk, z, "bed", part="head")
            ship.put(x, walk, z + 1, "bed", part="foot")
    for x in range(cx - 2, cx + 3):
        ship.put(x, walk, b1 - 1, "chest", facing="north")
    ship.put(cx, walk, b0 + 1, "hull_lantern")
    for x in range(x0 + 1, x1):
        for z in range(b0 + 1, b1):
            if (x, walk, z) not in ship.cells:
                ship.put(x, walk, z, "carpet")

    # The ladder well: a rope ladder against the port side from the lower deck up through the main deck, its top rung against the deck's
    # rim. The survey room below: bookshelves and chests along both sides, barrels of stores, lanterns and carpet over the floor ahead of
    # the engine room.
    for y in range(lower, deck + 1):
        ship.put(cx - halves[14] + 1, y, 14, "ladder", replace=True, facing="east")
    for x in (cx - 8, cx + 8):
        for z in range(17, 24):
            for y in (lower, lower + 1):
                ship.put(x, y, z, "bookshelf")
    for x, facing in ((cx - 7, "east"), (cx + 7, "west")):
        for z in (9, 11):
            ship.put(x, lower, z, "chest", facing=facing)
    for x in (cx - 3, cx + 3):
        for y in (lower, lower + 1):
            ship.put(x, y, 6, "barrel")
    for x, z in ((cx - 4, 12), (cx + 4, 12), (cx - 4, 22), (cx + 4, 22)):
        ship.put(x, lower, z, "hull_lantern")
    for (x, y, z), cell in sorted(ship.cells.items()):
        if y == floor and 3 <= z <= 24 and cell[0] == "minecraft:spruce_planks" and (x, lower, z) not in ship.cells:
            ship.put(x, lower, z, "carpet")

    # The drive: the engine (or the twin's two) on the lower deck aft, controls to the bow with a clear cell in front of each, casing up
    # through the after deck. A riser leaves each keel outlet aft of the engine and drops into the double bottom; there a keel run feeds
    # a cross run at the transom to the aft jets and a cross run at the bow to the side jets.
    zc = 29
    mounts = [("steam_engine_medium", cx - 4), ("steam_engine_medium", cx + 4)] if steam else [("turbine_engine_large", cx)]

    # The engine house over the casing, x 3-17 and z 26-35: teal walls with canopy windows down both sides, a door at its front and a brass
    # roof; over each steam engine's stack the roof is cut away, so its smoke shows (the turbine has none).
    h0, h1, e0, e1 = cx - 7, cx + 7, zc - 3, zc + 6
    for y in range(walk, walk + 3):
        for x in range(h0, h1 + 1):
            for z in range(e0, e1 + 1):
                if x in (h0, h1) or z in (e0, e1):
                    corner = x in (h0, h1) and z in (e0, e1)
                    ship.put(x, y, z, "canopy" if y == walk + 1 and x in (h0, h1) and not corner else "teal")
    fill(ship, (h0, walk + 3, e0), (h1, walk + 3, e1), "brass")
    for y, half in ((walk, "lower"), (walk + 1, "upper")):
        ship.put(cx, y, e0, "minecraft:spruce_door", replace=True, facing="north", half=half, hinge="left", open="false", powered="false")
    ship.put(cx + 3, walk, e0 + 1, "hull_lantern")
    risers = []
    for design, x in mounts:
        for pos, _, _ in engine_cells(design, x, lower, zc):
            ship.remove(*pos)
        outlets = engine(ship, design, x, lower, zc, facing="north")
        for sx, sy, sz in smoke_cells(design, x, lower, zc):
            for yy in range(sy, ship.box[1]):
                ship.remove(sx, yy, sz)
        ox, oy, oz = keel_outlet(outlets, cx)
        risers.append((ox, oz + 1))
        duct(ship, era, [(ox, y, oz + 1) for y in range(double, oy + 1)], replace=True)

    # The fuel: two Oil Tanks either side of the turbine's controls; on the twin, three Fuel Bunkers stacked where the port tank stood, an
    # intake hopper on the engine-house floor facing into the hopper over the top bunker, and a hopper under each bunker facing down into
    # the next, so fuel poured into the intake fills all three.
    if steam:
        fx = cx - 2
        for y in (lower, lower + 2, lower + 4):
            ship.put(fx, y, zc - 1, ERA_BLOCKS[era][3], replace=True, facing="north")
            ship.put(fx, y + 1, zc - 1, "minecraft:hopper", replace=True, enabled="true", facing="down")
        ship.put(fx + 1, lower + 5, zc - 1, "minecraft:hopper", enabled="true", facing="west")
    else:
        for x in (cx - 2, cx + 2):
            store(ship, era, x, lower, zc - 1)

    bow, transom = 6, length - 1
    reach = halves[bow] - 1
    jets = [cx - 3, cx - 1, cx + 1, cx + 3] if steam else [cx - 2, cx, cx + 2]
    runs = [(cx, double, z) for z in range(bow, transom)] + [(x, double, transom - 1) for x in range(min(jets), max(jets) + 1)]
    runs += [(x, double, bow) for x in range(cx - reach + 1, cx + reach)]
    for x, z in risers:
        runs += [(xx, double, z) for xx in range(min(x, cx), max(x, cx) + 1)]
    duct(ship, era, runs, replace=True)
    for x in jets:
        jet(ship, era, x, double, transom, "south", replace=True)
    jet(ship, era, cx - reach, double, bow, "west", replace=True)
    jet(ship, era, cx + reach, double, bow, "east", replace=True)

    rails(ship, walk)

    resolve_neighbours(ship)
    return ship


# ---- the civil dreadnoughts ----------------------------------------------------------------------------------------------

def arm_gates(ship):
    """Sets each fence's arm toward a fence gate beside it, after resolve_neighbours: true when the gate's facing axis is
    perpendicular to that side, so the gate stands in the fence line (FenceBlock.connectsTo, FenceGateBlock.connectsToDirection)."""
    for (x, y, z), cell in ship.cells.items():
        if _fence_family(cell[0]) is None:
            continue
        for side in HORIZONTAL:
            d = DIRECTIONS[side]
            n = ship.cells.get((x + d[0], y, z + d[2]))
            if n is not None and n[0].endswith("_fence_gate"):
                along = n[1]["facing"] in ("east", "west")
                cell[1][side] = "true" if along == (side in ("north", "south")) else "false"


def rail_round(ship, y, x0, x1, z0, z1, gaps=()):
    """Timber railings round the rectangle's perimeter at y, on every open cell over a hull cell, except the (x, z) in gaps."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x in (x0, x1) or z in (z0, z1)) and (x, z) not in gaps and (x, y, z) not in ship.cells and (x, y - 1, z) in ship.cells:
                ship.put(x, y, z, "railing")


def nomad_ark():
    """A flying homestead, 35 x 24 x 57: a broad round-bilged barge of spruce and dark oak, brass-sheathed below, with a brass sheer strake
    and deck rim and a dark oak bulwark railed along the top. Fields climb the deck in three terraces toward the centre line, bare dirt
    edged with dark oak and spruce headlands, open to the sky, in a fore field and an aft field either side of the forge house, whose roof
    joins the top terraces; spruce stairs climb the fore headland of each field. Aether Envelopes line both sides of the deck in a band
    under a canvas cover, outboard of the walks, and lift cells fill the bilge and a round balloon over the bow on a mast. Two pens of oak
    fence with gates and hay stand on the foredeck either side of the aisle under hay lofts, with the figurehead, the bell and the bow clamp
    ahead of them. The forge house carries two blast furnaces under smokestacks, a smithing table between them, a furnace and a crafting
    table along its fore wall, two anvils before them, barrels and chests of stores, doors to both walks and a boarding ramp beyond each
    door. Aft, the deckhouse stands over the aether drive: a cabin either side with three beds each, a vestibule before the engine casing
    with a rope ladder down to the controls, a stores room behind it, and on its roof the raised bridge, reached from the top terraces by a
    catwalk, with the wheelhouse, the helm, its instrument panel and chart table, and the main mast with its yard, flags, pennant and
    masthead light. The hold below, under spruce deck beams, keeps a lumber store faced with hay, log piles and barrels of stores, with a
    rope ladder up to the waist; a brass conduit runs from the drive's front face along under the deck. The drive stands in the after hold
    with its controls to the bow and its Crystal Rack beside them; aether conduits run from its port outlets down into the double bottom and
    along the keel to three jets in the transom, a side pair and a lift pair at the bow and another of each at the stern."""
    ship = Ship("nomad_ark", "dreadnought", (35, 24, 57))
    length, cx = 57, 17
    halves = hull_curve(length, 17, 14, 10)
    bottom, double, floor, hold, deck, walk = 0, 1, 2, 3, 6, 7
    design, era = "aether_engine_large", "aether"

    def layer(inset, z0, z1):
        plan = {(cx + dx, z) for z in range(z0, z1 + 1) if halves[z] >= inset for dx in range(-(halves[z] - inset), halves[z] - inset + 1)}
        return sorted(plan, key=lambda p: (p[1], p[0])), edge_cells(plan)

    # The hull, round in the bilge: the bottom at y 0 (brass sheathing, a spruce keel log down the middle, 96 lift cells either side of it),
    # the double bottom at y 1 where the conduits run (brass sheathing), the hold's floor at y 2 (dark oak rim, spruce inside), its
    # sides at y 3-5 (dark oak, portholes along the waist, a brass sheer strake at the top) and the main deck at y 6 (brass rim, spruce
    # inside), a row longer than the hull over the transom.
    plan, edge = layer(5, 2, 53)
    for x, z in plan:
        lift = abs(x - cx) in (1, 2) and 15 <= z <= 38
        ship.put(x, bottom, z, "keel" if x == cx and (x, z) not in edge else "lift" if lift else "brass")
    plan, edge = layer(2, 1, 54)
    for x, z in plan:
        ship.put(x, double, z, "brass")
    plan, edge = layer(1, 0, 55)
    for x, z in plan:
        ship.put(x, floor, z, "dark" if (x, z) in edge else "plank")
    plan, edge = layer(0, 0, 55)
    for x, z in plan:
        if (x, z) in edge:
            for y in range(hold, deck):
                porthole = y == hold + 1 and z % 4 == 2 and 10 <= z <= 50 and halves[z] == abs(x - cx)
                ship.put(x, y, z, "brass" if y == deck - 1 else "porthole" if porthole else "dark")
    deck_plan, deck_edge = layer(0, 0, length - 1)
    for x, z in deck_plan:
        ship.put(x, deck, z, "brass" if (x, z) in deck_edge else "plank")

    # The drive in the after hold: the aether drive with its controls to the bow on the hold floor, its casing up through the deck into
    # the deckhouse, the Crystal Rack to starboard of the controls, and a clear cell with headroom before them.
    zc = 44
    for pos, _, _ in engine_cells(design, cx, hold, zc):
        ship.remove(*pos)
    outlets = engine(ship, design, cx, hold, zc, facing="north")
    store(ship, era, cx + 2, hold, zc - 1)

    # The conduits: a riser behind the lowest port outlet down into the double bottom and across to the keel, a keel run from the bow
    # cross run to the stern cross run, three transom jets fed from the stern run, and at each end a side jet either side at the edge of
    # the double bottom and a lift jet either side under it, blowing down through the bottom.
    ox, oy, oz = min(outlets, key=lambda o: (o[1], o[0]))
    bow, stern = 6, 53
    bow_reach, stern_reach = halves[bow] - 2, halves[stern] - 2
    runs = [(ox, y, oz + 1) for y in range(double, oy + 1)] + [(x, double, oz + 1) for x in range(ox + 1, cx + 1)]
    runs += [(cx, double, z) for z in range(bow, stern + 1)]
    runs += [(x, double, bow) for x in range(cx - bow_reach + 1, cx + bow_reach)]
    runs += [(x, double, stern) for x in range(cx - stern_reach + 1, cx + stern_reach)]
    duct(ship, era, runs, replace=True)
    for x in (cx - 2, cx, cx + 2):
        jet(ship, era, x, double, stern + 1, "south", replace=True)
    for z, reach in ((bow, bow_reach), (stern, stern_reach)):
        jet(ship, era, cx - reach, double, z, "west", replace=True)
        jet(ship, era, cx + reach, double, z, "east", replace=True)
        for x in (cx - 4, cx + 4):
            jet(ship, era, x, bottom, z, "down", replace=True)

    # The fields: three terraces each side of the centre line, stepping up from the deck. Terrace 1 lies at y 7 (x 5-8 and 26-29) inside
    # a dark oak edge, terrace 2 at y 9 (x 10-13 and 21-24) on a dark oak wall, terrace 3 at y 11 across the middle (x 15-19) between two
    # walls, each filled with spruce beneath. The end row of each field is a spruce headland; the rest is bare dirt, open to the sky.
    terraces = [((4, 30), (5, 8), 7), ((9, 25), (10, 13), 9), ((14, 20), (15, 19), 11)]
    fields = [(14, 25), (33, 40)]
    for f0, f1 in fields:
        for z in range(f0, f1 + 1):
            headland = z in (f0, f1)
            for walls, (lo, hi), top in terraces:
                for x in walls:
                    for y in range(walk, top + 1):
                        ship.put(x, y, z, "dark")
                spans = [(lo, hi)] if lo == 15 else [(lo, hi), (2 * cx - hi, 2 * cx - lo)]
                for a, b in spans:
                    for x in range(a, b + 1):
                        for y in range(walk, top):
                            ship.put(x, y, z, "plank")
                        ship.put(x, top, z, "plank" if headland else "minecraft:dirt")
        # Stairs on the fore headland: two flights each side, from terrace 1 to terrace 2 and from terrace 2 to terrace 3.
        for side, facing in ((1, "east"), (-1, "west")):
            mirror = (lambda x: x) if side == 1 else (lambda x: 2 * cx - x)
            for x, y in ((7, 8), (8, 9), (12, 10), (13, 11)):
                ship.put(mirror(x), y, f0, "stairs", facing=facing)
            ship.put(mirror(8), 8, f0, "plank")
            ship.put(mirror(13), 10, f0, "plank")

    # The forge house between the fields, x 4-30 and z 26-32: dark oak walls on spruce corner posts with canopy windows onto the walks
    # and the low terraces, a brass roof level with the top terraces, and doors to both walks. Along the fore wall stand a furnace, two
    # blast furnaces under smokestacks that climb through the roof, the smithing table and a crafting table between them, and two anvils
    # before them on the deck; barrels and chests of stores fill the starboard end, with lanterns between.
    h0, h1, g0, g1 = 4, 30, 26, 32
    for y in range(walk, walk + 4):
        for x in range(h0, h1 + 1):
            for z in range(g0, g1 + 1):
                if x in (h0, h1) or z in (g0, g1):
                    corner = x in (h0, h1) and z in (g0, g1)
                    window = y == walk + 1 and (x in (h0, h1) or x in range(5, 9) or x in range(26, 30))
                    ship.put(x, y, z, "log" if corner else "canopy" if window else "dark")
    fill(ship, (h0, walk + 4, g0), (h1, walk + 4, g1), "brass")
    for x, facing in ((h0, "east"), (h1, "west")):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, 29, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    for x in (8, 11):
        ship.put(x, walk, g0 + 1, "blast_furnace", facing="south")
        for y in range(walk + 1, walk + 7):
            ship.put(x, y, g0 + 1, "smokestack", replace=True)
        ship.put(x, walk, g1 - 2, "minecraft:anvil", facing="east")
    ship.put(6, walk, g0 + 1, "furnace", facing="south")
    ship.put(9, walk, g0 + 1, "minecraft:smithing_table")
    ship.put(10, walk, g0 + 1, "crafting_table")
    for x in range(h1 - 5, h1):
        for y in (walk, walk + 1):
            ship.put(x, y, g0 + 1, "barrel", facing="up")
        ship.put(x, walk, g1 - 1, "chest", facing="north")
    for x, z in ((6, g1 - 1), (cx, g0 + 1), (cx, g1 - 1), (h1 - 6, g0 + 1)):
        ship.put(x, walk, z, "hull_lantern")

    # The deckhouse aft, x 5-29 and z 42-53, over the drive's casing: brass-cornered dark oak walls with portholes, a brass roof, a cabin
    # either side of the casing with three beds, barrels and carpet, doors from the deck into each cabin and the vestibule, a vestibule
    # before the casing with a rope ladder down to the controls, and a stores room behind it.
    d0, d1, e0, e1 = 5, 29, 42, 53
    for y in range(walk, walk + 4):
        for x in range(d0, d1 + 1):
            for z in range(e0, e1 + 1):
                outer = x in (d0, d1) or z in (e0, e1)
                partition = x in (cx - 5, cx + 5) and e0 < z < e1
                if outer or partition:
                    corner = x in (d0, d1) and z in (e0, e1)
                    window = outer and not corner and y == walk + 1 and (x in (d0, d1) and z % 3 == 0 or z in (e0, e1) and x % 3 == 0)
                    ship.put(x, y, z, "brass" if corner else "porthole" if window else "dark")
    for x in range(d0, d1 + 1):
        for z in range(e0, e1 + 1):
            if (x, walk + 4, z) not in ship.cells:
                ship.put(x, walk + 4, z, "brass" if x in (d0, d1) or z in (e0, e1) else "plank")
    for x in (8, cx, 26):
        for y, half in ((walk, "lower"), (walk + 1, "upper")):
            ship.put(x, y, e0, "minecraft:spruce_door", replace=True, facing="north", half=half, hinge="left", open="false", powered="false")
    beds = (("red", "yellow", "lime"), ("blue", "cyan", "orange"))
    for (foot, head, facing), colours in zip(((7, 6, "west"), (27, 28, "east")), beds):
        for z, colour in zip((44, 47, 50), colours):
            ship.put(foot, walk, z, f"minecraft:{colour}_bed", facing=facing, occupied="false", part="foot")
            ship.put(head, walk, z, f"minecraft:{colour}_bed", facing=facing, occupied="false", part="head")
    for x in (10, 11, 23, 24):
        ship.put(x, walk, e1 - 1, "barrel", facing="up")
    for x in (11, 23):
        ship.put(x, walk, e0 + 1, "hull_lantern")
    for x in range(cx - 4, cx + 5):
        if x != cx:
            ship.put(x, walk, e1 - 1, "barrel", facing="up")
    for x0, x1 in ((d0 + 1, cx - 6), (cx + 6, d1 - 1)):
        for x in range(x0, x1 + 1):
            for z in range(e0 + 1, e1):
                if (x, walk, z) not in ship.cells:
                    ship.put(x, walk, z, "blue_carpet")
    for y in range(hold, deck + 1):
        ship.put(cx - 3, y, e0 + 1, "ladder", replace=True, facing="south")

    # The bridge on the deckhouse roof: a catwalk across from the top terraces, the wheelhouse (x 12-22, z 45-51) with a band of canopy
    # glass, a brass roof and doors either side, the helm at its front with the instrument panel beside it and the chart table, railings
    # round the roof, and a rope ladder from the deck up the deckhouse's front wall.
    fill(ship, (15, walk + 4, e0 - 1), (19, walk + 4, e0 - 1), "plank")
    for y in range(walk, walk + 5):
        ship.put(11, y, e0 - 1, "ladder", replace=True, facing="north")
    bridge = walk + 5
    w0, w1, b0, b1 = cx - 5, cx + 5, 45, 51
    for y in range(bridge, bridge + 3):
        for x in range(w0, w1 + 1):
            for z in range(b0, b1 + 1):
                if x in (w0, w1) or z in (b0, b1):
                    corner = x in (w0, w1) and z in (b0, b1)
                    ship.put(x, y, z, "brass" if corner else "canopy" if y == bridge + 1 else "dark")
    fill(ship, (w0, bridge + 3, b0), (w1, bridge + 3, b1), "brass")
    for x, facing in ((w0, "east"), (w1, "west")):
        for y, half in ((bridge, "lower"), (bridge + 1, "upper")):
            ship.put(x, y, b1 - 2, "minecraft:spruce_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    ship.put(cx, bridge, b0 + 1, "helm")
    ship.put(cx - 1, bridge, b0 + 1, "panel")
    ship.put(cx + 3, bridge, b0 + 3, "chart_table", facing="west")
    for x in (w0 + 1, w1 - 1):
        ship.put(x, bridge, b0 + 1, "hull_lantern")
    for x in range(w0 + 1, w1):
        for z in range(b0 + 1, b1):
            if (x, bridge, z) not in ship.cells:
                ship.put(x, bridge, z, "carpet")
    ship.put(w0, bridge + 4, b0, "red_light")
    ship.put(w1, bridge + 4, b0, "green_light")
    rail_round(ship, bridge, d0, d1, e0, e1, gaps={(x, e0) for x in (11, 15, 16, 17, 18, 19)})

    # The main mast on the wheelhouse roof, up to the top of the ship: a yard of spruce fence near its head with a signal flag under each
    # end, the speed pennant at the masthead and the white light on top.
    mast = 48
    for y in range(bridge + 4, 24):
        ship.put(cx, y, mast, "log")
    for x in list(range(cx - 3, cx)) + list(range(cx + 1, cx + 4)):
        ship.put(x, 21, mast, "fence")
    for x in (cx - 3, cx + 3):
        ship.put(x, 20, mast, "flag")
    ship.put(cx, 23, mast + 1, "pennant")
    ship.put(cx, 24, mast, "white_light")

    # The foredeck: the figurehead at the stem, the bow clamp, the bell, and two pens of oak fence either side of an aisle, each with a
    # gate onto the aisle, hay bales in a corner and a hay loft over it on four posts. A mast at the bow carries a round balloon of lift
    # cells with the white light on top.
    ship.put(cx, walk, 0, "figurehead")
    ship.put(cx - 1, walk, 4, "clamp")
    ship.put(cx + 1, walk, 12, "bell")
    for p0, p1, gx, facing in ((7, 14, 14, "east"), (20, 27, 20, "west")):
        for x in range(p0, p1 + 1):
            for z in range(8, 13):
                if x in (p0, p1) or z in (8, 12):
                    if (x, z) == (gx, 10):
                        ship.put(x, walk, z, "gate", facing=facing)
                    else:
                        ship.put(x, walk, z, "oak_fence")
        hx = p0 + 1 if gx == p1 else p1 - 1
        step = 1 if gx == p1 else -1
        for x, z in ((hx, 9), (hx + step, 9), (hx, 10)):
            ship.put(x, walk, z, "hay")
        ship.put(hx, walk + 1, 9, "hay")
        for x in (p0, p1):
            for z in (8, 12):
                for y in (walk + 1, walk + 2):
                    ship.put(x, y, z, "log")
        fill(ship, (p0, walk + 3, 8), (p1, walk + 3, 12), "plank")
        for x in range(p0 + 1, p1):
            ship.put(x, walk + 4, 8, "hay")
    for y in range(walk, 15):
        ship.put(cx, y, 5, "log")
    balloon = {15: 1, 16: 2, 17: 2, 18: 1}
    for y, r in balloon.items():
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if r == 2 and abs(dx) == 2 and abs(dz) == 2:
                    continue
                ship.put(cx + dx, y, 5 + dz, "lift")
    ship.put(cx, 19, 5, "white_light")

    # The envelope band along both sides of the deck, x 1 and 33, two high, outboard of the walks, under a canvas cover, with a gap at
    # the waist for the ramps and the hold ladder.
    for z in list(range(14, 28)) + list(range(31, 41)):
        for x, facing in ((1, "west"), (2 * cx - 1, "east")):
            for y in (walk, walk + 1):
                ship.put(x, y, z, "envelope")
            ship.put(x, walk + 2, z, "awning", facing=facing)

    # The hold: spruce deck beams under every third row, a lumber store up to the beams either side of the fore hold (stacked spruce
    # logs ends-out, planks on top, faced with hay bales along the aisle), barrels of stores amidships, log piles abaft the forge house
    # and either side of the drive, lanterns down the aisle, and a rope ladder at the waist up to the deck, a row ahead of the port ramp.
    for z in range(3, length - 2, 3):
        for x in range(cx - halves[z] + 1, cx + halves[z]):
            if (x, deck - 1, z) not in ship.cells and not (x == cx and 27 <= z < zc):
                ship.put(x, deck - 1, z, "log", axis="x")
    for z in range(8, 23):
        for x in list(range(4, 13)) + list(range(22, 31)):
            if (x, floor, z) in ship.cells and (x, hold, z) not in ship.cells and abs(x - cx) < halves[z] - 1:
                for y in range(hold, deck):
                    if (x, y, z) in ship.cells:
                        continue
                    if x in (12, 22):
                        ship.put(x, y, z, "hay")
                    elif y == deck - 1:
                        ship.put(x, y, z, "plank")
                    else:
                        ship.put(x, y, z, "log", axis="x")
    for z in range(31, 41):
        for x in list(range(4, 12)) + list(range(23, 31)):
            for y in range(hold, deck):
                if (x, y, z) not in ship.cells:
                    ship.put(x, y, z, "keel")
    for z in range(24, 29):
        for x in (3, 2 * cx - 3):
            ship.put(x, hold, z, "barrel", facing="up")
        for x in list(range(5, 13)) + list(range(22, 30)):
            for y in (hold, hold + 1):
                ship.put(x, y, z, "barrel", facing="up")
    for z in range(zc, length - 1):
        for x in list(range(3, 12)) + list(range(23, 32)):
            for y in (hold, hold + 1):
                if (x, floor, z) in ship.cells and (x, y, z) not in ship.cells and abs(x - cx) < halves[z] - 1:
                    ship.put(x, y, z, "barrel" if z < zc + 4 else "keel", **({"facing": "up"} if z < zc + 4 else {}))
    for x, z in ((cx - 3, 12), (cx + 3, 12), (cx - 3, 26), (cx + 3, 26), (cx - 3, 38), (cx + 3, 38)):
        ship.put(x, hold, z, "hull_lantern")
    for y in range(hold, deck + 1):
        ship.put(1, y, 28, "ladder", replace=True, facing="east")

    # The brass conduit from the drive's front face, along under the deck to the forge house.
    for z in range(27, zc):
        ship.put(cx, deck - 1, z, "conduit")

    # The ramps at the waist, beyond the forge house doors; the stern clamp, the nameplate under the transom overhang, a dark oak
    # bulwark round the deck with railings on top, railings round the forge house roof, and lanterns on the rails along the waist.
    ship.put(0, walk, 29, "ramp", facing="west")
    ship.put(2 * cx, walk, 29, "ramp", facing="east")
    ship.put(cx, walk, 55, "clamp")
    ship.put(cx, deck - 1, length - 1, "nameplate")
    for x, z in deck_plan:
        if (x, z) in deck_edge and (x, walk, z) not in ship.cells:
            ship.put(x, walk, z, "dark")
            ship.put(x, walk + 1, z, "railing")
    rail_round(ship, walk + 5, h0, h1, g0, g1, gaps={(x, z) for x in range(14, 21) for z in (g0, g1)})
    for z in (16, 22, 34, 40):
        for x in (0, 2 * cx):
            ship.put(x, walk + 2, z, "lantern")

    resolve_neighbours(ship)
    arm_gates(ship)
    return ship


CCW = {"north": "west", "west": "south", "south": "east", "east": "north"}


def _stairs(cell):
    return cell is not None and cell[0].endswith("_stairs")


def stair_shapes(ship):
    """Sets each stair's shape from the stairs in front of and behind it, as vanilla resolves it (StairBlock.getStairsShape), so a
    neighbour update never reshapes it while the dock builds the ship. Run after the layout, beside resolve_neighbours."""
    for (x, y, z), cell in ship.cells.items():
        if not _stairs(cell):
            continue
        facing, half = cell[1]["facing"], cell[1]["half"]

        def at(side):
            d = DIRECTIONS[side]
            return ship.cells.get((x + d[0], y, z + d[2]))

        def can_take(side):
            n = at(side)
            return not _stairs(n) or n[1]["facing"] != facing or n[1]["half"] != half

        def across(other):
            return (other in ("east", "west")) != (facing in ("east", "west"))

        shape = "straight"
        front, back = at(facing), at(OPPOSITE[facing])
        if _stairs(front) and front[1]["half"] == half and across(front[1]["facing"]) and can_take(OPPOSITE[front[1]["facing"]]):
            shape = "outer_left" if front[1]["facing"] == CCW[facing] else "outer_right"
        elif _stairs(back) and back[1]["half"] == half and across(back[1]["facing"]) and can_take(back[1]["facing"]):
            shape = "inner_left" if back[1]["facing"] == CCW[facing] else "inner_right"
        cell[1]["shape"] = shape


def celestial_liner():
    """A passenger liner, 29 x 22 x 67: a long white hull with a raked stem and a cruiser stern, teal boot-topping below a white topside
    pierced by a row of brass portholes, and a teal sheer band at the main deck. Below, a double bottom carries 260 lift cells either
    side of the keel and the aether conduits; the lower deck holds stores in the forepeak, a reception hall, eight two-room staterooms
    either side of a corridor, the engine room with the aether drive, its controls to the bow and its Crystal Rack beside them, and
    stores aft. On the main deck the superstructure runs from x 3 to 25 over most of the length under a promenade deck carried on white
    columns over the side walks: a lobby with a grand staircase up and two flights down, the ballroom with thirty-two seats at eight
    tables down its sides, a parquet dance floor under a light well, chandeliers, a bandstand and walls of bookshelves, and aft a
    library and a bar either side of the drive's casing, which shows the drive through a window. Up on the promenade deck a canopy-glass
    gallery runs down each side under a glazed roof, with benches and lanterns, looking out over the sky and in through windows down
    into the ballroom; between them a stair landing forward and a card room aft, and over the well a raised glass dome. The top deck
    carries the wheelhouse forward with the helm, its instrument panel, telegraph and chart table, bridge wings with the red and green
    lights, the main mast with its yard, flags, pennant and white light, four lifeboats, and three funnels that never smoke on an aether
    ship. The foredeck has a foremast, a hatch, the bell and the bow clamp; the afterdeck benches, a stern light, the stern clamp and
    the nameplate under the overhang. Aether conduits run from the drive's lowest port outlet down to the keel and along it to three
    jets low in the transom and a side pair at the bow; boarding ramps lead from the lobby doors down both sides."""
    ship = Ship("celestial_liner", "dreadnought", (29, 22, 67))
    length, cx = 67, 14
    halves = hull_curve(length, 14, 18, 12)
    bottom, double, floor, lower, deck, main, prom, roof, top = 0, 1, 2, 3, 6, 7, 11, 15, 16
    design, era = "aether_engine_large", "aether"
    s0, s1 = 16, 57    # the superstructure's fore and aft walls
    well = (8, 20, 24, 42)    # the ballroom's light well through the promenade deck: x0, x1, z0, z1

    def layer(inset, z0, z1):
        plan = {(cx + dx, z) for z in range(z0, z1 + 1) if halves[z] >= inset for dx in range(-(halves[z] - inset), halves[z] - inset + 1)}
        return sorted(plan, key=lambda p: (p[1], p[0])), edge_cells(plan)

    def free(x, y, z):
        return (x, y, z) not in ship.cells

    def mirror(x):
        return 2 * cx - x

    def flip(facing):
        return {"east": "west", "west": "east"}.get(facing, facing)

    # The hull, round in the bilge and teal wherever it shows below: the bottom at y 0 (a spruce keel log, 260 lift cells either side of
    # it), the double bottom at y 1 where the conduits run and the lower deck's floor at y 2 (spruce inside), the white sides at y 3-5
    # with a porthole every third row at y 4, and the main deck at y 6 (a teal sheer band round the edge, spruce inside), a row longer
    # than the hull aft.
    plan, edge = layer(5, 7, 58)
    for x, z in plan:
        lift = 1 <= abs(x - cx) <= 5 and 14 <= z <= 39
        ship.put(x, bottom, z, "keel" if x == cx and (x, z) not in edge else "lift" if lift else "teal")
    for y, inset, z0, z1 in ((double, 3, 4, 61), (floor, 1, 2, 64)):
        plan, edge = layer(inset, z0, z1)
        for x, z in plan:
            ship.put(x, y, z, "teal" if (x, z) in edge or (x, y - 1, z) not in ship.cells else "plank")
    plan, edge = layer(0, 1, 65)
    for x, z in edge:
        for y in range(lower, deck):
            porthole = y == lower + 1 and z % 3 == 2 and 8 <= z <= 62 and halves[z] == abs(x - cx)
            ship.put(x, y, z, "porthole" if porthole else "white")
    deck_plan, deck_edge = layer(0, 0, length - 1)
    for x, z in deck_plan:
        ship.put(x, deck, z, "teal" if (x, z) in deck_edge else "plank")

    # The drive on the lower deck aft: the aether drive with its controls to the bow on the floor, its casing up through the main deck,
    # the Crystal Rack to starboard of the controls and a clear cell with headroom before them.
    zc = 50
    for pos, _, _ in engine_cells(design, cx, lower, zc):
        ship.remove(*pos)
    outlets = engine(ship, design, cx, lower, zc)
    store(ship, era, cx + 2, lower, zc - 1)

    # The conduits: a riser behind the lowest port outlet down to the double bottom and across to the keel, a keel run from the bow cross
    # run to the stern cross run, three transom jets fed from the stern run, and a side jet either side at the end of the bow run.
    ox, oy, oz = min(outlets, key=lambda o: (o[1], o[0]))
    bow, stern = 12, 60
    reach = halves[bow] - 3
    runs = [(ox, y, oz + 1) for y in range(double, oy + 1)] + [(x, double, oz + 1) for x in range(ox + 1, cx)]
    runs += [(cx, double, z) for z in range(bow, stern + 1)]
    runs += [(x, double, stern) for x in (cx - 2, cx - 1, cx + 1, cx + 2)]
    runs += [(x, double, bow) for x in range(cx - reach + 1, cx + reach) if x != cx]
    duct(ship, era, runs, replace=True)
    for x in (cx - 2, cx, cx + 2):
        jet(ship, era, x, double, stern + 1, "south", replace=True)
    jet(ship, era, cx - reach, double, bow, "west", replace=True)
    jet(ship, era, cx + reach, double, bow, "east", replace=True)

    # The lower deck, y 3-5: white bulkheads at z 13, 47 and 59 with a door on the centre line, a birch wall at z 23 before the
    # staterooms, a corridor down the middle between birch walls, and either side four staterooms, each a sitting room inboard (a table,
    # bookshelves, carpet) and a bedroom outboard (a wool berth under the porthole, a barrel wardrobe, carpet), lit by lanterns.
    def inside(x, z):
        return abs(x - cx) < halves[z]

    for z, material in ((13, "white"), (23, "birch"), (47, "white"), (59, "white")):
        for x in range(cx - halves[z] + 1, cx + halves[z]):
            for y in range(lower, deck):
                if abs(x - cx) > 1 or y == deck - 1:
                    ship.put(x, y, z, material)
    for z in range(24, 47):
        for x in (cx - 2, cx + 2):
            for y in range(lower, deck):
                ship.put(x, y, z, "birch")
    cabins = ((24, 28), (30, 34), (36, 40), (42, 46))
    for a, b in cabins:
        mid = (a + b) // 2
        for side in (1, -1):
            sx = (lambda x: x) if side == 1 else mirror
            if b + 1 != 47:
                for x in range(1, cx - 2):
                    for y in range(lower, deck):
                        ship.put(sx(x), y, b + 1, "birch")
            for z in range(a, b + 1):
                for y in range(lower, deck):
                    if not (z == mid and y < deck - 1):
                        ship.put(sx(6), y, z, "birch")
            for y in (lower, lower + 1):
                ship.remove(sx(cx - 2), y, mid)
            ship.put(sx(1), lower, a, "wool")
            ship.put(sx(1), lower, a + 1, "wool")
            ship.put(sx(1), lower, b, "barrel", facing=flip("east") if side == -1 else "east")
            ship.put(sx(7), lower, a, "bookshelf")
            ship.put(sx(7), lower + 1, a, "bookshelf")
            ship.put(sx(7), lower, b, "bookshelf")
            ship.put(sx(9), lower, mid, "fence")
            ship.put(sx(9), lower + 1, mid, "white_carpet")
            for x, z in ((3, mid), (9, a + 1)):
                ship.put(sx(x), deck - 1, z, "lamp", hanging="true")
            for x in list(range(1, 6)) + list(range(7, cx - 2)):
                for z in range(a, b + 1):
                    if free(sx(x), lower, z):
                        ship.put(sx(x), lower, z, "blue_carpet")
    for z in range(24, 47, 4):
        ship.put(cx, deck - 1, z, "lamp", hanging="true")
    for z in range(14, 59):
        if free(cx, lower, z) and (cx, floor, z) in ship.cells and z not in (zc - 1,):
            if not 47 <= z <= 49:
                ship.put(cx, lower, z, "red_carpet")

    # The forepeak, z 2-12: barrels and log piles either side of an aisle. The reception hall, z 14-22: two counters with lamps on them,
    # where the two flights from the lobby come down.
    for z in range(3, 13):
        for x in range(cx - halves[z] + 1, cx + halves[z]):
            if abs(x - cx) < 2:
                continue
            for y in range(lower, deck - 1 if z < 7 else deck):
                if free(x, y, z) and (x, floor, z) in ship.cells:
                    ship.put(x, y, z, "barrel" if z < 7 else "keel", **({"facing": "up"} if z < 7 else {}))
    for x0 in (8, 18):
        for x in range(x0, x0 + 3):
            ship.put(x, lower, 15, "dark")
        ship.put(x0, lower + 1, 15, "lamp")
    for x, z in ((cx, 16), (4, 15), (24, 15), (cx, 21)):
        ship.put(x, deck - 1, z, "lamp", hanging="true")

    # The engine room, z 48-58, and the stores behind it, z 60-64: barrels along the sides, brass lanterns, and the riser aft of the drive.
    for z in range(48, 59):
        for x in (1, 2, 26, 27):
            if inside(x, z) and free(x, lower, z):
                ship.put(x, lower, z, "barrel", facing="up")
    for x, z in ((6, 49), (22, 49), (6, 57), (22, 57)):
        ship.put(x, lower, z, "hull_lantern")
    for z in range(60, 65):
        for x in range(cx - halves[z] + 1, cx + halves[z]):
            if abs(x - cx) >= 2 and (x, floor, z) in ship.cells:
                for y in (lower, lower + 1):
                    if free(x, y, z):
                        ship.put(x, y, z, "barrel", facing="up")
    ship.put(cx, deck - 1, 62, "lamp", hanging="true")

    # The superstructure on the main deck, x 3-25 and z 16-57: white walls with canopy windows (tall ones down the ballroom), doors to
    # the side walks from the lobby, a door from the foredeck and two to the afterdeck, and white columns at the deck's edge every fourth
    # row carrying the promenade deck over the side walks.
    for y in range(main, prom):
        for x in range(3, 26):
            for z in range(s0, s1 + 1):
                if not (x in (3, 25) or z in (s0, s1)):
                    continue
                corner = x in (3, 25) and z in (s0, s1)
                if x in (3, 25):
                    window = y in (8, 9) and z % 4 != 0 if 23 <= z <= 44 else y == 8 and z % 3 == 1
                else:
                    window = y == 8 and x % 3 == 1
                ship.put(x, y, z, "white" if corner or not window else "canopy")
    for x, z in ((3, 19), (25, 19), (cx, s0), (6, s1), (22, s1)):
        for y in (main, main + 1):
            ship.remove(x, y, z)
    for z in range(s0, s1 + 1, 4):
        for x in (0, 28):
            for y in range(main, prom):
                ship.put(x, y, z, "white")

    # The lobby, z 17-21: the grand staircase up the middle to the promenade deck, a flight down to the lower deck either side with
    # railings round its well, red carpet and lamps; a wall of bookshelves at z 22 with a wide arch into the ballroom.
    for i, z in enumerate((21, 20, 19, 18)):
        for x in (13, 14, 15):
            ship.put(x, main + i, z, "stairs", facing="north")
            for y in range(main, main + i):
                ship.put(x, y, z, "dark")
    for x0 in (6, 21):
        for x in range(x0, x0 + 2):
            for z in (18, 19, 20):
                ship.remove(x, deck, z)
            for i, z in enumerate((21, 20, 19, 18)):
                ship.put(x, deck - i, z, "stairs", replace=True, facing="south")
                for y in range(lower, deck - i):
                    ship.put(x, y, z, "plank")
            ship.put(x, main, 17, "railing")
        for z in (18, 19, 20):
            ship.put(x0 - 1, main, z, "railing")
            ship.put(x0 + 2, main, z, "railing")
    for x in range(4, 25):
        for y in range(main, prom):
            if 10 <= x <= 18 and y < prom - 1:
                continue
            ship.put(x, y, 22, "white" if y == prom - 1 else "bookshelf")
    for x in range(4, 25):
        for z in range(17, 22):
            # No carpet on the top step of a flight down: it would leave half a block of step to climb.
            if free(x, main, z) and (x, deck, z) in ship.cells and not ship.cells[(x, deck, z)][0].endswith("_stairs"):
                ship.put(x, main, z, "red_carpet")
    for x in (9, 19):
        ship.put(x, prom - 1, 19, "lamp", hanging="true")

    # The ballroom, z 23-44: a parquet floor of dark oak and birch, white pillars under the well's rim, four tables down each side with
    # four seats round each, a carpet ring round the dance floor under the light well, four chandeliers hung from the dome, lamps under
    # the side ceilings, a bandstand at the aft end with a step before it, and a door aft either side of it.
    for x in range(4, 25):
        for z in range(23, 45):
            ship.put(x, deck, z, "dark" if (x // 2 + z // 2) % 2 else "birch", replace=True)
    for z in (23, 28, 33, 38, 43):
        for x in (7, 21):
            for y in range(main, prom):
                ship.put(x, y, z, "white")
    for z in (25, 30, 35, 40):
        for tx in (6, 22):
            ship.put(tx, main, z, "fence")
            ship.put(tx, main + 1, z, "white_carpet")
            for dx, dz, facing in ((-1, 0, "east"), (1, 0, "west"), (0, -1, "south"), (0, 1, "north")):
                ship.put(tx + dx, main, z + dz, "seat", facing=facing)
    for x in range(10, 19):
        for z in range(42, 45):
            ship.put(x, main, z, "dark")
    for x in range(11, 18):
        ship.put(x, main, 41, "stairs", facing="south")
    for x in (10, 18):
        ship.put(x, main + 1, 44, "lamp")
    for x in range(9, 20):
        for z in range(25, 41):
            if (x in (9, 19) or z in (25, 40)) and free(x, main, z):
                ship.put(x, main, z, "blue_carpet")
    for x in (11, 17):
        for z in (29, 37):
            for y in range(prom, roof):
                ship.put(x, y, z, "chain")
            ship.put(x, prom - 1, z, "lamp", hanging="true")
    for x in (5, 23):
        for z in (27, 32, 37, 42):
            ship.put(x, prom - 1, z, "lamp", hanging="true")
    for x in range(4, 25):
        for y in range(main, prom):
            if not (x in (8, 20) and y < main + 2):
                ship.put(x, y, 45, "white")

    # Aft of the ballroom, z 46-56: the drive's casing (white, with a window onto the drive), a library to port with bookshelves and a
    # reading table, and a bar to starboard with a counter, lamps on it and barrels behind it.
    for y in range(main, prom):
        for x in range(9, 20):
            for z in range(49, s1):
                if (x in (9, 19) or z == 49) and free(x, y, z):
                    ship.put(x, y, z, "canopy" if (x, y, z) == (cx, main + 1, 49) else "white")
    for z in range(49, 56):
        for y in range(main, prom - 1):
            ship.put(4, y, z, "bookshelf")
    ship.put(6, main, 52, "fence")
    ship.put(6, main + 1, 52, "white_carpet")
    for z in range(50, 56):
        ship.put(21, main, z, "dark")
        ship.put(24, main, z, "barrel", facing="west")
        ship.put(24, main + 1, z, "barrel", facing="west")
    for z in (50, 55):
        ship.put(21, main + 1, z, "lamp")
    for x, z in ((6, 47), (22, 47), (6, 51), (6, 54), (22, 52), (cx, 47)):
        ship.put(x, prom - 1, z, "lamp", hanging="true")
    for x in range(4, 25):
        for z in range(46, s1):
            if free(x, main, z) and (x, deck, z) in ship.cells and not (9 <= x <= 19 and z >= 49):
                ship.put(x, main, z, "carpet")

    # The promenade deck at y 11 over the whole superstructure and the side walks (teal at the edge, spruce inside), open over the light
    # well and the grand staircase.
    x0, x1, w0, w1 = well
    for x in range(0, 29):
        for z in range(s0, s1 + 1):
            if x0 <= x <= x1 and w0 <= z <= w1 or 13 <= x <= 15 and 18 <= z <= 21:
                continue
            ship.put(x, prom, z, "teal" if x in (0, 28) or z in (s0, s1) else "plank")

    # The galleries, x 1-6 and 22-27: canopy glass from the deck to the roof outboard and across both ends on white posts, white inner
    # walls with windows down into the ballroom and doors to the rooms between, a roof of canopy glass with glass stairs along the eaves,
    # benches facing the view, a carpet runner and lamps hung from the glass.
    for y in range(prom + 1, roof):
        for z in range(s0, s1 + 1):
            for x in (0, 28):
                ship.put(x, y, z, "white" if z % 6 == 0 or z in (s0, s1) else "canopy")
            for x in (7, 21):
                window = y == prom + 2 and w0 <= z <= w1
                door = z in (18, 19, 46, 47) and y < roof - 1
                if not door:
                    ship.put(x, y, z, "canopy" if window else "white")
        for x in list(range(1, 7)) + list(range(22, 28)):
            for z in (s0, s1):
                ship.put(x, y, z, "canopy")
    for z in range(s0, s1 + 1):
        ship.put(0, roof, z, "glass_stairs", facing="east", waterlogged="false")
        ship.put(28, roof, z, "glass_stairs", facing="west", waterlogged="false")
        for x in list(range(1, 7)) + list(range(22, 28)):
            ship.put(x, roof, z, "canopy")
        for x in (7, 21):
            ship.put(x, roof, z, "white")
    for z0 in (21, 27, 33, 39, 51):
        for z in (z0, z0 + 1):
            ship.put(6, prom + 1, z, "stairs", facing="east")
            ship.put(22, prom + 1, z, "stairs", facing="west")
    for z in range(s0 + 1, s1, 6):
        for x in (3, 25):
            ship.put(x, roof - 1, z + 2, "lamp", hanging="true")
    for z in range(s0 + 1, s1):
        for x in (3, 25):
            ship.put(x, prom + 1, z, "blue_carpet")

    # Between the galleries: the stair landing forward (railings round the stairwell, a ladder up to the top deck) and the card room aft
    # (tables, bookshelves along its back wall, a ladder up), each walled from the well with canopy windows looking down into it.
    for z in (s0, w0 - 1, w1 + 1, s1):
        for x in range(8, 21):
            for y in range(prom + 1, roof):
                window = y > prom + 1 if z in (w0 - 1, w1 + 1) else y == prom + 2 and x % 3 == 1
                ship.put(x, y, z, "canopy" if window else "white")
    for z in range(18, 22):
        ship.put(12, prom + 1, z, "railing")
        ship.put(16, prom + 1, z, "railing")
    for x in (13, 14, 15):
        ship.put(x, prom + 1, 22, "railing")
    for x, z in ((10, 20), (18, 20), (11, 46), (17, 46), (11, 53), (17, 53)):
        ship.put(x, roof - 1, z, "lamp", hanging="true")
    for x, z in ((11, 49), (17, 49), (11, 52), (17, 52)):
        ship.put(x, prom + 1, z, "fence")
        ship.put(x, prom + 2, z, "white_carpet")
    for x in range(9, 20):
        ship.put(x, prom + 1, s1 - 1, "bookshelf")
    for x, z in list((x, z) for x in range(8, 21) for z in list(range(s0 + 1, w0 - 1)) + list(range(w1 + 2, s1))):
        if free(x, prom + 1, z) and (x, prom, z) in ship.cells:
            ship.put(x, prom + 1, z, "blue_carpet")

    # The top deck at y 15 over the rooms between the galleries (white at the edge, spruce inside), and over the well a dome of canopy
    # glass with a raised glazed ridge down its middle.
    for z in list(range(s0, w0)) + list(range(w1 + 1, s1 + 1)):
        for x in range(8, 21):
            ship.put(x, roof, z, "white" if z in (s0, w0 - 1, w1 + 1, s1) else "plank")
    for x in range(x0, x1 + 1):
        for z in range(w0, w1 + 1):
            if not (13 <= x <= 15 and w0 + 2 <= z <= w1 - 2):
                ship.put(x, roof, z, "canopy")
    for z in range(w0 + 2, w1 - 1):
        ship.put(12, top, z, "glass_stairs", facing="east", waterlogged="false")
        ship.put(16, top, z, "glass_stairs", facing="west", waterlogged="false")
        for x in (13, 14, 15):
            ship.put(x, top, z, "canopy")
    for x, z, facing in ((8, 22, "east"), (20, 55, "west")):
        for y in range(prom + 1, roof + 1):
            ship.put(x, y, z, "ladder", replace=True, facing=facing)

    # The wheelhouse, x 9-19 and z 16-21: white walls with canopy glass at eye height, a door aft and onto each wing, a white roof; the
    # helm at its front with the instrument panel and the telegraph either side, the chart table and lanterns. The bridge wings reach the
    # sides over the gallery roofs, with the red light to port and the green to starboard.
    b0, b1 = 16, 21
    for y in range(top, top + 3):
        for x in range(9, 20):
            for z in range(b0, b1 + 1):
                if x in (9, 19) or z in (b0, b1):
                    corner = x in (9, 19) and z in (b0, b1)
                    ship.put(x, y, z, "canopy" if y == top + 1 and not corner else "white")
    fill(ship, (9, top + 3, b0), (19, top + 3, b1), "white")
    for x, z in ((cx, b1), (9, 19), (19, 19)):
        for y in (top, top + 1):
            ship.remove(x, y, z)
    ship.put(cx, top, b0 + 1, "helm")
    ship.put(cx - 1, top, b0 + 1, "panel")
    ship.put(cx + 1, top, b0 + 1, "telegraph")
    ship.put(17, top, 19, "chart_table", facing="west")
    for x in (10, 18):
        ship.put(x, top, b0 + 1, "hull_lantern")
    for x in range(10, 19):
        for z in range(b0 + 1, b1):
            if free(x, top, z):
                ship.put(x, top, z, "carpet")
    for x in list(range(0, 7)) + list(range(22, 29)):
        for z in (18, 19, 20):
            ship.put(x, roof, z, "white", replace=True)
    ship.put(0, top, 19, "red_light")
    ship.put(28, top, 19, "green_light")
    rail_round(ship, top, 0, 6, 18, 20, gaps={(6, z) for z in (18, 19, 20)})
    rail_round(ship, top, 22, 28, 18, 20, gaps={(22, z) for z in (18, 19, 20)})
    rail_round(ship, top, 7, 21, s0, w0 - 1, gaps={(x, z) for x in (7, 21) for z in (18, 19, 20)})

    # The main mast on the wheelhouse roof, up to the top of the ship: a yard of spruce fence near its head with a signal flag under each
    # end, the speed pennant and the white masthead light.
    mast = 19
    for y in range(top + 4, 22):
        ship.put(cx, y, mast, "log")
    for x in (cx - 2, cx - 1, cx + 1, cx + 2):
        ship.put(x, 21, mast, "fence")
    for x in (cx - 2, cx + 2):
        ship.put(x, 20, mast, "flag")
    ship.put(cx, 21, mast + 1, "pennant")
    ship.put(cx, 22, mast, "white_light")

    # Aft on the top deck: three funnels on the centre line, each a smokestack inside a white casing with a teal band at the top, its
    # mouth open to the sky (an aether drive makes no smoke); four lifeboats of dark oak under white covers; railings round the deck.
    for zf in (46, 50, 54):
        for y in range(top, top + 4):
            for x in (cx - 1, cx, cx + 1):
                for z in (zf - 1, zf, zf + 1):
                    if (x, z) != (cx, zf):
                        ship.put(x, y, z, "teal" if y == top + 3 else "white")
        for y in range(top, top + 5):
            ship.put(cx, y, zf, "smokestack")
    for bx in (9, 18):
        for z0 in (45, 51):
            for x in (bx, bx + 1):
                ship.put(x, top, z0, "minecraft:dark_oak_slab", type="bottom", waterlogged="false")
                ship.put(x, top, z0 + 4, "minecraft:dark_oak_slab", type="bottom", waterlogged="false")
                for z in range(z0 + 1, z0 + 4):
                    ship.put(x, top, z, "dark")
                    ship.put(x, top + 1, z, "white_carpet")
    rail_round(ship, top, 7, 21, w1 + 1, s1)

    # The foredeck: the bow clamp, the foremast with a yard, flags and a white light, a hatch, and the bell.
    ship.put(cx, main, 4, "clamp")
    for y in range(main, 16):
        ship.put(cx, y, 8, "log")
    for x in (cx - 2, cx - 1, cx + 1, cx + 2):
        ship.put(x, 14, 8, "fence")
    for x in (cx - 2, cx + 2):
        ship.put(x, 13, 8, "flag")
    ship.put(cx, 16, 8, "white_light")
    for x in range(11, 18):
        for z in (9, 10, 11):
            if x in (11, 17) or z in (9, 11):
                ship.put(x, main, z, "dark")
            else:
                ship.put(x, main, z, "minecraft:spruce_slab", type="bottom", waterlogged="false")
    ship.put(cx, main, 12, "bell")

    # The afterdeck: benches facing aft over the stern, the stern clamp, a flagstaff with the white stern light, the nameplate under the
    # overhang, and the boarding ramps from the lobby doors.
    for x in list(range(8, 12)) + list(range(17, 21)):
        ship.put(x, main, 61, "stairs", facing="north")
    ship.put(cx, main, 62, "clamp")
    for y in range(main, 10):
        ship.put(cx, y, 65, "log")
    ship.put(cx, 10, 65, "white_light")
    ship.put(cx, deck - 1, length - 1, "nameplate")
    ship.put(0, main, 19, "ramp", facing="west")
    ship.put(28, main, 19, "ramp", facing="east")

    # A white bulwark round the open deck's edge with railings on top, railings between the columns along the side walks, lamps hung
    # over the walks and brass lanterns on the rails fore and aft.
    for x, z in deck_plan:
        if (x, z) in deck_edge and free(x, main, z):
            ship.put(x, main, z, "white")
            if free(x, main + 1, z):
                ship.put(x, main + 1, z, "railing")
    for z in range(s0 + 2, s1, 8):
        for x in (1, 27):
            ship.put(x, prom - 1, z, "lamp", hanging="true")
    for z in (6, 11, 60, 64):
        for x in (cx - halves[z], cx + halves[z]):
            ship.put(x, main + 2, z, "lantern")

    resolve_neighbours(ship)
    stair_shapes(ship)
    return ship


# ---- the gunships ------------------------------------------------------------------------------------------------------

def armoured_hull(ship, halves, cx, insets, deck, inside, faces="armour"):
    """An armoured hull from the keel to the deck: each layer y's plan is the hull curve drawn in by insets.get(y, 0). The two ends of
    every row, its port and starboard side cells, are armour plate; the layer's other edge cells (edge_cells: where the bow and stern
    curves step, and the stern face) are `faces`, and inside(x, y, z) names the material of every other cell, or None to leave it open.
    Returns each layer's plan."""
    plans = {}
    for y in range(deck + 1):
        inset = insets.get(y, 0)
        plan = {(cx + dx, z) for z in range(len(halves)) for dx in range(-(halves[z] - inset), halves[z] - inset + 1)}
        edge = edge_cells(plan)
        for x, z in sorted(plan, key=lambda p: (p[1], p[0])):
            if abs(x - cx) == halves[z] - inset:
                material = "armour"
            elif (x, z) in edge:
                material = faces
            else:
                material = inside(x, y, z)
            if material is not None:
                ship.put(x, y, z, material)
        plans[y] = plan
    return plans


def gun(ship, x, y, z, facing):
    """An aether cannon facing outboard, its gun port and its crew cell behind the breech (with the cell above it) cleared."""
    dx, _, dz = DIRECTIONS[facing]
    ship.put(x, y, z, "cannon", replace=True, facing=facing)
    for cell in ((x + dx, y, z + dz), (x - dx, y, z - dz), (x - dx, y + 1, z - dz)):
        ship.remove(*cell)


def gun_port(ship, x, y, z, facing, trim=None):
    """Opens the gun port of the cannon at (x, y, z) in the wall it stands in: the cannon's cell and the cell either side of it along the
    wall, two high, so a gunner behind the breech sees out across the whole yaw arc at eye height. With `trim`, a frame of that material
    goes all round the opening in the wall's plane (the jambs either side, the lintel over it and the sill under it), so the port shows."""
    dx, _, dz = DIRECTIONS[facing]
    ax, az = abs(dz), abs(dx)
    for s in (-1, 0, 1):
        for dy in (0, 1):
            if s or dy:
                ship.remove(x + s * ax, y + dy, z + s * az)
    if trim:
        for s in range(-2, 3):
            for dy in (-1, 0, 1, 2):
                if abs(s) == 2 or dy in (-1, 2):
                    ship.put(x + s * ax, y + dy, z + s * az, trim, replace=True)


def funnels(ship, stacks, deck, courses=7):
    """Each steam engine's uptake: a smokestack of plating `courses` high round its opening in the deck, so nobody steps in and the stack
    shows: a brass mounting collar on the deck, a black stack with a brass band under the mouth, and a black cap whose lip flares out a
    cell along every side (its corners left open); then its smoke cell and everything above it open to the sky. The engine renderer lifts
    the smoke up the open shaft to the mouth (EffectMath.uptakeRise). A funnel never shares a cell with anything else on deck (put raises),
    and the builder keeps a clear cell all round it."""
    for sx, sy, sz in stacks:
        for k in range(1, courses + 1):
            colour = "brass" if k in (1, courses - 1) else "black"
            for dx in range(-2, 3):
                for dz in range(-2, 3):
                    ring = max(abs(dx), abs(dz))
                    if ring == 1 or (k == courses and ring == 2 and abs(dx) != abs(dz)):
                        ship.put(sx + dx, deck + k, sz + dz, colour)
    for sx, sy, sz in stacks:
        for y in range(sy, ship.box[1] + 1):
            ship.remove(sx, y, sz)


def stack(ship, stacks, deck, courses):
    """A pirate's smokestack over each steam engine's uptake: a plain black ring of plating `courses` high round its opening in the deck,
    banded in brass one course under its mouth, then its smoke cell and everything above it open to the sky."""
    for sx, sy, sz in stacks:
        for k in range(1, courses + 1):
            for dx in range(-1, 2):
                for dz in range(-1, 2):
                    if dx or dz:
                        ship.put(sx + dx, deck + k, sz + dz, "brass" if k == courses - 1 else "black")
    for sx, sy, sz in stacks:
        for y in range(sy, ship.box[1] + 1):
            ship.remove(sx, y, sz)


def ladder(ship, x, y0, y1, z, facing):
    """A rope ladder from y0 up to y1, cutting through any floor on the way; its back rests on the cell opposite its facing."""
    for y in range(y0, y1 + 1):
        ship.put(x, y, z, "ladder", replace=True, facing=facing)


def ironclad_monitor(steam=False):
    """A low armoured gunship, 23 x 16 x 43, gunmetal and black: a round-bilged hull with armour plate down both sides of every layer from
    the keel to the deck at y 7, black plating where the bow steps in and across the stern face, and a dark oak deck with a black margin
    and a black foredeck. Amidships a low casemate with chamfered corners, armoured along its sides and black at its ends under a black
    roof, holds four aether cannons, two in each side wall, each in a gun port two high and three wide framed in brass, with room behind
    the breech for its crew, and lanterns hung from the roof over every gun, in the corners and over the charge barrels. On the casemate roof stands the armoured conning tower with vision slits of canopy glass, the helm, two instrument panels and
    the chart table, two searchlights on its roof and a short mast with the running lights. A breakwater of armour shields the foredeck
    and the mooring clamp; the afterdeck has a skylight inside a black coaming, two ventilators, the ship's boat under canvas, a
    flagstaff with the pennant and railings. Below deck, two decks forward: crew bunks and a mess over the forepeak stores and the
    magazine, where the two stabilisers stand among the charge stores; 130 lift cells line the keel. Aft, the engine room: a large and a
    medium turbine side by side with their controls to the bow, one exhaust trunk network joining both outlets to four jets in the
    transom and a side jet each side, the Oil Tank by the controls, and a steering flat over the stern. The steam twin keeps the hull and
    puts three medium steam engines in the same room (two abreast, one ahead), steam pipes to six transom jets and the same side pair,
    two Fuel Bunkers where the Oil Tank stood, and a short funnel over each engine's stack, so its smoke shows; its skylight lies flush and
    its boat rides to port, clear of the funnels."""
    id, twin_of = steam_variant("ironclad_monitor", steam)
    ship = Ship(id, "cruiser", (23, 16, 43), unlock="shop", steam_twin_of=twin_of)
    era = "steam" if steam else "turbine"
    length, cx = 43, 11
    halves = hull_curve(length, 11, 12, 8)
    deck, lower, between, bulkhead, engine_room = 7, 1, 4, 12, 25

    # The hull: armour down both sides of every layer; inside, the bottom (y 0) is dark oak with 130 lift cells along the keel, the lower
    # deck floor (y 1) and the between-deck floor (y 4) run forward of the engine room bulkhead, and the deck (y 7) is dark oak with a black
    # margin and a black foredeck.
    def inside(x, y, z):
        if y == 0:
            return "lift" if abs(x - cx) <= 2 and 8 <= z <= 33 else "dark"
        if y in (lower, between) and z < engine_room:
            return "plank"
        if y == deck:
            return "black" if z <= bulkhead or abs(x - cx) >= halves[z] - 1 else "dark"
        return None
    armoured_hull(ship, halves, cx, {0: 2, 1: 1}, deck, inside, faces="black")

    # Bulkheads: dark oak walls across the hull at z 12 and z 25 from the lower deck to the deck, with archways.
    for z in (bulkhead, engine_room):
        for x in range(cx - halves[z] + 1, cx + halves[z]):
            for y in range(lower, deck):
                if (x, y, z) not in ship.cells:
                    ship.put(x, y, z, "dark")
    for y in (2, 3, 5, 6):
        ship.remove(8, y, bulkhead)
        ship.remove(14, y, bulkhead)
    for y in (2, 3):
        ship.remove(5, y, engine_room)

    # The forepeak (z 1-11): stores in barrels below, crew bunks above.
    for z in range(3, 11):
        w = halves[z] - 1
        if w < 2:
            continue
        for x in (cx - w, cx + w):
            if (x, 2, z) not in ship.cells:
                ship.put(x, 2, z, "barrel")
                if z % 2:
                    ship.put(x, 3, z, "barrel")
    for z in (7, 9):
        for x in (cx - halves[z] + 2, cx + halves[z] - 2):
            ship.put(x, 5, z, "bed", facing="north", part="head")
            ship.put(x, 5, z + 1, "bed", facing="north", part="foot")
    for z in (6, 10):
        ship.put(cx - 2, 5, z, "hull_lantern")
        ship.put(cx + 2, 2, z, "hull_lantern")

    # The magazine (z 13-24, lower deck): charge chests and barrels against the sides, the two stabilisers on the centre line.
    for z in range(14, 24):
        for x, facing in ((2, "east"), (20, "west")):
            ship.put(x, 2, z, "chest" if z % 3 == 0 else "barrel", facing=facing)
    ship.put(cx - 3, 2, 18, "stabiliser")
    ship.put(cx + 3, 2, 18, "stabiliser")
    for z in (13, 23):
        ship.put(cx, 2, z, "hull_lantern")
    for x in range(cx - 1, cx + 2):
        for z in list(range(14, 17)) + list(range(20, 23)):
            for y in (2, 3):
                ship.put(x, y, z, "barrel")

    # The mess (z 13-24, between deck): two long tables with seats, a lantern over each.
    for tx in (cx - 4, cx + 4):
        for z in range(16, 21):
            ship.put(tx, 5, z, "fence")
            ship.put(tx, 6, z, "white_carpet")
            ship.put(tx - 1, 5, z, "seat", facing="east")
            ship.put(tx + 1, 5, z, "seat", facing="west")
        ship.put(tx, 5, 22, "hull_lantern")
    for z in range(14, 24):
        for x in (2, 20):
            ship.put(x, 5, z, "barrel")

    # Ladders: from the forepeak to the foredeck hatch, from the magazine to the casemate, from the engine room to the afterdeck.
    ladder(ship, cx, 2, deck, bulkhead - 1, "north")
    ladder(ship, cx + 3, 2, deck, engine_room - 1, "north")
    ladder(ship, cx, 1, deck, length - 2, "north")

    # The casemate (x 2-20, z 13-25): walls y 8-10 with stepped chamfered corners, armour along the sides and black across the ends, a black
    # roof at y 11, two cannons in each side wall at z 16 and 22 in brass-framed ports, archways fore and aft, charge barrels along the end
    # walls and lanterns.
    c0, c1, k0, k1, top = 2, 20, 13, 25, deck + 4
    foot = {(x, z) for x in range(c0, c1 + 1) for z in range(k0, k1 + 1)} - {(c0, k0), (c1, k0), (c0, k1), (c1, k1)}
    walls = edge_cells(foot)
    for x, z in sorted(foot, key=lambda p: (p[1], p[0])):
        if (x, z) in walls:
            for y in range(deck + 1, top):
                ship.put(x, y, z, "armour" if x <= c0 + 1 or x >= c1 - 1 else "black")
        ship.put(x, top, z, "black")
    for y in (deck + 1, deck + 2):
        ship.remove(cx, y, k0)
        ship.remove(cx, y, k1)
    for z in (16, 22):
        for x, facing in ((c0, "west"), (c1, "east")):
            gun(ship, x, deck + 1, z, facing)
            gun_port(ship, x, deck + 1, z, facing, trim="brass")
    for x in list(range(c0 + 3, cx - 1)) + list(range(cx + 2, c1 - 2)):
        ship.put(x, deck + 1, k0 + 1, "barrel")
        if x != cx + 3:   # the magazine ladder comes up here
            ship.put(x, deck + 1, k1 - 1, "barrel")
    for x, z in ((c0 + 2, 19), (c1 - 2, 19)):
        ship.put(x, deck + 1, z, "hull_lantern")
    # Lanterns hung from the roof light the gun deck day and night: one over each gun crew's back, one in each corner and one over the
    # middle of each row of charge barrels, all clear of the crews and the ports.
    for x, z in ((c0 + 3, 16), (c0 + 3, 22), (c1 - 3, 16), (c1 - 3, 22),
                 (c0 + 2, k0 + 1), (c1 - 2, k0 + 1), (c0 + 2, k1 - 1), (c1 - 2, k1 - 1), (cx, k0 + 1), (cx, k1 - 1)):
        ship.put(x, top - 1, z, "lamp", hanging="true")

    # The conning tower on the casemate roof (x 7-15, z 14-21): armour walls y 12-13 with canopy-glass slits, a black roof at y 14, the helm
    # at its front between two panels, the chart table, a ladder up from the casemate; two searchlights and a mast on the roof.
    t0, t1, s0, s1 = cx - 4, cx + 4, 14, 21
    for x in range(t0, t1 + 1):
        for z in range(s0, s1 + 1):
            if x in (t0, t1) or z in (s0, s1):
                corner = x in (t0, t1) and z in (s0, s1)
                ship.put(x, top + 1, z, "armour")
                ship.put(x, top + 2, z, "armour" if corner or z == s1 else "canopy")
            ship.put(x, top + 3, z, "black")
    ship.remove(cx, top + 1, s1)
    ship.remove(cx, top + 2, s1)
    ship.put(cx, top + 1, s0 + 1, "helm")
    for x in (cx - 1, cx + 1):
        ship.put(x, top + 1, s0 + 1, "panel")
    ship.put(cx + 2, top + 1, s0 + 4, "chart_table", facing="west")
    ship.put(cx - 3, top + 1, s0 + 1, "hull_lantern")
    ladder(ship, cx - 2, deck + 1, top, s1 - 1, "north")
    for x in range(t0 + 1, t1):
        for z in range(s0 + 1, s1):
            if (x, top + 1, z) not in ship.cells and (x, top, z) in ship.cells and ship.cells[(x, top, z)][0] != "skydock:rope_ladder":
                ship.put(x, top + 1, z, "carpet")
    ship.put(t0 + 1, top + 4, s0 + 1, "searchlight")
    ship.put(t1 - 1, top + 4, s0 + 1, "searchlight")
    ship.put(cx, top + 4, s1 - 1, "log")
    ship.put(cx, top + 5, s1 - 1, "white_light")
    ship.put(t0, top + 4, s1, "red_light")
    ship.put(t1, top + 4, s1, "green_light")

    # The foredeck: a breakwater of armour, the mooring clamp ahead of it, the hatch over the forepeak ladder.
    for k in range(5):
        for x in {cx - k, cx + k}:
            ship.put(x, deck + 1, 6 + k, "armour")
    ship.put(cx, deck + 1, 3, "clamp")

    # The drive: the engines in the engine room (floor y 0), controls to the bow with a clear cell in front of each; trunks (or the twin's
    # pipes) join every outlet to one cross run at z 37, which feeds the side jets and runs aft to the transom jets.
    if steam:
        mounts = [("steam_engine_medium", cx, 27), ("steam_engine_medium", cx - 4, 32), ("steam_engine_medium", cx + 4, 32)]
    else:
        mounts = [("turbine_engine_large", cx - 4, 30), ("turbine_engine_medium", cx + 6, 30)]
    stacks = []
    for design, x, z in mounts:
        engine(ship, design, x, lower, z, facing="north")
        stacks += smoke_cells(design, x, lower, z)
    cross, duct_y = 37, 5
    if steam:
        runs = [(x, y, 36) for x in (cx - 6, cx + 2) for y in range(lower, duct_y + 1)]
        runs += [(cx - 2, lower, 31), (cx - 1, lower, 31)] + [(cx, lower, z) for z in range(31, 37)] + [(cx, y, 36) for y in range(lower + 1, duct_y + 1)]
        aft = [cx - 5, cx - 3, cx - 1, cx + 1, cx + 3, cx + 5]
        store(ship, era, cx + 4, lower, 29)
        store(ship, era, cx + 4, lower + 1, 29)
    else:
        runs = [(3, duct_y, 35), (3, duct_y, 36), (15, duct_y, 34), (15, duct_y, 35), (15, duct_y, 36)]
        aft = [cx - 4, cx - 2, cx + 2, cx + 4]
        store(ship, era, cx + 4, lower, 29)
    reach = halves[cross]
    runs += [(x, duct_y, cross) for x in range(cx - reach + 1, cx + reach)]
    runs += [(x, duct_y, z) for x in aft for z in range(cross + 1, length - 1)]
    duct(ship, era, runs, replace=True)
    for x in aft:
        jet(ship, era, x, duct_y, length - 1, "south", replace=True)
    jet(ship, era, cx - reach, duct_y, cross, "west", replace=True)
    jet(ship, era, cx + reach, duct_y, cross, "east", replace=True)
    for x, z in ((cx - 7, 27), (cx + 7, 27)):
        if (x, 1, z) not in ship.cells:
            ship.put(x, 1, z, "hull_lantern")

    # The steering flat over the stern (z 38-41): a floor at y 3 under the trunks, its lanterns; spares in barrels along the bulkhead.
    for z in range(cross + 1, length - 1):
        for x in range(cx - halves[z] + 1, cx + halves[z]):
            if (x, 3, z) not in ship.cells:
                ship.put(x, 3, z, "plank")
    for x in (cx - 5, cx + 5):
        ship.put(x, 4, 39, "hull_lantern")
    for x in list(range(cx - 9, cx - 6)) + list(range(cx + 7, cx + 10)):
        for y in (1, 2):
            if (x, y, engine_room + 1) not in ship.cells:
                ship.put(x, y, engine_room + 1, "barrel")

    # The afterdeck: a skylight over the engine room inside a black coaming, two ventilators, the ship's boat on chocks under canvas, a
    # flagstaff with the pennant at the stern, railings round both open decks.
    for x in range(cx - 1, cx + 4):
        for z in (31, 32):
            ship.put(x, deck, z, "canopy", replace=True)
    if not steam:   # the twin's funnels stand round the skylight, which lies flush in its deck
        for x in range(cx - 2, cx + 5):
            for z in range(30, 34):
                if x in (cx - 2, cx + 4) or z in (30, 33):
                    ship.put(x, deck + 1, z, "black")
    for x in (cx - 6, cx + 6):
        ship.put(x, deck + 1, 28, "log")
        ship.put(x, deck + 2, 28, "black")
    bx = cx - 7 if steam else cx + 6   # the twin's starboard funnel stands where the boat was, so its boat rides to port
    for z in range(34, 41):
        if z in (35, 39):
            ship.put(bx, deck + 1, z, "keel")
        for x in (bx - 1, bx, bx + 1):
            if z in (34, 40) and x != bx:
                continue
            ship.put(x, deck + 2, z, "dark")
        ship.put(bx, deck + 3, z, "awning", facing="east")
    for x, z in sorted(plan_xz for plan_xz in edge_cells({(x, z) for (x, y, z), c in ship.cells.items() if y == deck})):
        if (z <= 10 or z >= 27) and (x, deck + 1, z) not in ship.cells and (x, deck, z) in ship.cells:
            ship.put(x, deck + 1, z, "railing")
    for y in (deck + 1, deck + 2):
        ship.put(cx, y, length - 3, "log")
    ship.put(cx, deck + 3, length - 3, "pennant")

    funnels(ship, stacks, deck)

    resolve_neighbours(ship)
    return ship


def barbette_foot(x0, x1, z0, z1, facing):
    """A barbette's plan: the box x0..x1 by z0..z1 with its two inboard corners cut, square along the gun face."""
    back_x = {"west": x1, "east": x0}.get(facing)
    back_z = {"north": z1, "south": z0}.get(facing)
    inboard = {(back_x, z) for z in (z0, z1)} if back_x is not None else {(x, back_z) for x in (x0, x1)}
    return {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)} - inboard


def barbette(ship, foot, floor, guns, facing, climb):
    """A raised barbette on the deck at floor - 2: an armoured drum (y floor - 1) round a magazine, its platform at y floor in black plating
    rimmed in brass, an armour parapet two high all round the platform's edge, and the guns in the parapet along the outboard face, each in
    its own gun port two high (gun_port), an armour pier between every two; `foot` is the drum's plan of (x, z) cells and `guns` the (x, z)
    cells of its cannons, four apart. `climb` is (x, z, facing) of the rope ladder up the drum's inboard face from the deck; the parapet
    opens over it, two high."""
    edge = edge_cells(foot)
    for x, z in sorted(foot, key=lambda p: (p[1], p[0])):
        if (x, z) in edge:
            ship.put(x, floor - 1, z, "armour")
            ship.put(x, floor, z, "brass")
            ship.put(x, floor + 1, z, "armour")
            ship.put(x, floor + 2, z, "armour")
        else:
            ship.put(x, floor, z, "black")
    for x, z in guns:
        gun(ship, x, floor + 1, z, facing)
        gun_port(ship, x, floor + 1, z, facing)
    x, z, side = climb
    ladder(ship, x, floor - 1, floor, z, side)
    bx, _, bz = DIRECTIONS[OPPOSITE[side]]
    ship.remove(x + bx, floor + 1, z + bz)
    ship.remove(x + bx, floor + 2, z + bz)


def bastion(steam=False):
    """A dreadnought flagship, 31 x 22 x 63, in full armour: a round-bilged hull plated in armour on every edge from the keel to the deck
    at y 11, bow and stern faces too, under a dark oak deck with a black margin. Four raised barbettes, fore, aft, port and starboard,
    each an armoured drum round a magazine of charge barrels with a black platform rimmed in brass, an armour parapet two high and a rope
    ladder up its inboard face, carry three aether cannons in the parapet's outboard face, every one in a gun port two high with an armour
    pier between it and the next and room behind the breech for its crew. Between them stands
    the bridge tower: a black deckhouse with brass corners and portholes, the two nameplates on its flanks; the armoured bridge on it with
    canopy-glass windows, the helm, instrument panels, the engine telegraph and the chart table, two searchlights on its brass-rimmed roof
    and a mast with a yard, signal flags and the running lights; behind the bridge a railed flag deck with an armoured rangefinder. An
    after deckhouse carries the other two searchlights and the mainmast with the pennant, between two ship's boats under canvas. The
    dragon figurehead rides the stem, a mooring clamp stands at each end, two rudder fins sit in the stern face and railings run round
    the deck. Below, three decks forward of the engine room hold stores, cargo, the magazine and its four stabilisers (hold), crew berths
    (lower deck) and the wardroom, mess and cabins (upper deck), with 343 lift cells along the keel. The engine room aft, with a railed
    gallery along each side, holds the large aether drive across the centre line and the large turbine beside it, their controls to the
    bow: aether conduits to three transom jets and a side jet each side, exhaust trunks to three more transom jets and their own side
    pair, a Crystal Rack and an Oil Tank by the controls. The steam twin swaps the turbine for two medium steam engines in line on the
    port side, steam pipes to four transom jets and the side pair, and two Fuel Bunkers for the Oil Tank, with a short funnel standing
    clear on the deck over each stack and its boats a cell further out; the aether half is untouched."""
    id, twin_of = steam_variant("bastion", steam)
    ship = Ship(id, "dreadnought", (31, 22, 63), unlock="shop", steam_twin_of=twin_of)
    era = "steam" if steam else "turbine"
    length, cx = 63, 15
    halves = hull_curve(length, 15, 16, 10)
    deck, hold, lower, upper, engine_room = 11, 1, 5, 8, 39
    bulkheads = (14, 26, engine_room)

    # The hull: armour on every edge; the bottom (y 0) is dark oak with the lift cells along the keel, the hold (y 1), lower (y 5) and upper
    # (y 8) deck floors run forward of the engine room, and the deck (y 11) is dark oak with a black margin.
    def inside(x, y, z):
        if y == 0:
            return "lift" if abs(x - cx) <= 3 and 9 <= z <= 57 else "dark"
        if y in (hold, lower, upper) and z < engine_room:
            return "plank"
        if y == deck:
            return "black" if abs(x - cx) >= halves[z] - 1 or z <= 2 or z >= length - 3 else "dark"
        return None
    insets = {0: 3, 1: 2, 2: 1}
    armoured_hull(ship, halves, cx, insets, deck, inside)

    for z in bulkheads:
        for x in range(cx - halves[z] + 1, cx + halves[z]):
            for y in range(hold, deck):
                if (x, y, z) not in ship.cells and abs(x - cx) < halves[z] - insets.get(y, 0):
                    ship.put(x, y, z, "dark")
        for x in (cx - 6, cx + 6):
            for y in (2, 3, 6, 7, 9, 10):
                if z != engine_room or y in (2, 3):
                    ship.remove(x, y, z)

    # The hold (y 2-4): stores forward, the magazine with its four stabilisers amidships, provisions aft.
    for z in range(3, engine_room):
        if z in bulkheads:
            continue
        w = halves[z] - 2
        for x in (cx - w, cx + w):
            if w >= 3 and (x, 2, z) not in ship.cells:
                ship.put(x, 2, z, "chest" if 15 <= z < 26 and z % 2 else "barrel", facing="east" if x < cx else "west")
                if z % 3 == 0 and (x, 3, z) not in ship.cells:
                    ship.put(x, 3, z, "barrel")
    for x, z in ((cx - 4, 18), (cx + 4, 18), (cx - 4, 22), (cx + 4, 22)):
        ship.put(x, 2, z, "stabiliser")
    for z in (8, 20, 32):
        ship.put(cx, 2, z, "hull_lantern")

    # The lower deck (y 6-7): crew berths in both forward compartments, bunks along the sides.
    for z0 in (16, 19, 22, 28, 31, 34):
        for x in (cx - halves[z0] + 2, cx + halves[z0] - 2):
            ship.put(x, 6, z0, "bed", facing="north", part="head")
            ship.put(x, 6, z0 + 1, "bed", facing="north", part="foot")
    for z in (10, 20, 32):
        ship.put(cx, 6, z, "hull_lantern")
    for z in range(5, 13):
        for x in (cx - halves[z] + 2, cx + halves[z] - 2):
            if halves[z] >= 6 and (x, 6, z) not in ship.cells:
                ship.put(x, 6, z, "barrel")

    # The upper deck (y 9-10): the wardroom with a long table and seats, the mess aft of it.
    for z0, z1 in ((16, 24), (28, 36)):
        for z in range(z0, z1 + 1):
            ship.put(cx, 9, z, "fence")
            ship.put(cx, 10, z, "white_carpet")
            ship.put(cx - 1, 9, z, "seat", facing="east")
            ship.put(cx + 1, 9, z, "seat", facing="west")
        for x in (cx - 5, cx + 5):
            ship.put(x, 9, (z0 + z1) // 2, "hull_lantern")
    for z in range(16, 37):
        if z in bulkheads:
            continue
        for x in (2, 28):
            ship.put(x, 9, z, "bookshelf" if 16 <= z < 26 else "barrel")

    # Cabins along both sides of the upper deck: a dark oak wall four cells in from the side with a doorway into each cabin, and walls
    # between the cabins.
    for z0, z1 in ((15, 25), (27, 38)):
        for x, sx in ((cx - 9, -1), (cx + 9, 1)):
            for z in range(z0, z1 + 1):
                for y in (upper + 1, upper + 2):
                    if (z - z0) % 4 != 2:
                        ship.put(x, y, z, "dark", replace=True)
                if (z - z0) % 4 == 0:
                    for xx in range(x + sx, cx + sx * halves[z], sx):
                        for y in (upper + 1, upper + 2):
                            if (xx, y, z) not in ship.cells:
                                ship.put(xx, y, z, "dark")
        for z in range(z0 + 1, z1, 4):
            ship.put(cx - 12, upper + 1, z + 1, "hull_lantern", replace=True)
            ship.put(cx + 12, upper + 1, z + 1, "hull_lantern", replace=True)

    # Cargo stacked in the hold either side of the aisle, forward and aft.
    for x in list(range(cx - 4, cx - 1)) + list(range(cx + 1, cx + 3)):
        for z in list(range(5, 12)) + list(range(29, 37)):
            for y in (2, 3):
                if (x, y, z) not in ship.cells:
                    ship.put(x, y, z, "barrel")

    # Ladders through every deck, one in each forward compartment against the bulkhead behind it: up to the deck clear of the fore
    # barbette, into the bridge deckhouse, and up to the deck beside the after deckhouse.
    for x, z in ((cx + 7, bulkheads[0] - 1), (cx + 3, bulkheads[1] - 1), (cx + 7, bulkheads[2] - 1)):
        ladder(ship, x, 2, deck, z, "north")

    # The barbettes: fore (guns north), aft (guns south), port (guns west) and starboard (guns east); platforms at y 13, guns at y 14.
    floor = deck + 2
    barbette(ship, barbette_foot(cx - 5, cx + 5, 7, 14, "north"), floor, [(cx - 4, 7), (cx, 7), (cx + 4, 7)], "north", (cx + 2, 15, "south"))
    barbette(ship, barbette_foot(cx - 5, cx + 5, 46, 54, "south"), floor, [(cx - 4, 54), (cx, 54), (cx + 4, 54)], "south", (cx + 2, 45, "north"))
    barbette(ship, barbette_foot(0, 7, 27, 37, "west"), floor, [(0, 28), (0, 32), (0, 36)], "west", (8, 30, "east"))
    barbette(ship, barbette_foot(23, 30, 27, 37, "east"), floor, [(30, 28), (30, 32), (30, 36)], "east", (22, 30, "west"))
    # Each drum is a magazine: a doorway from the deck, an aisle in from it, charge barrels filling the rest and a lantern by the door.
    for x0, x1, z0, z1, door in ((cx - 5, cx + 5, 7, 14, (cx, 14)), (cx - 5, cx + 5, 46, 54, (cx, 46)), (0, 7, 27, 37, (7, 32)), (23, 30, 27, 37, (23, 32))):
        ship.remove(door[0], deck + 1, door[1])
        along_x = door[1] in (z0, z1)
        for x in range(x0 + 1, x1):
            for z in range(z0 + 1, z1):
                if (x, deck + 1, z) in ship.cells or (x == door[0] if along_x else z == door[1]):
                    continue
                ship.put(x, deck + 1, z, "barrel")
        inward = (door[0], door[1] + (1 if door[1] == z0 else -1)) if along_x else (door[0] + (1 if door[0] == x0 else -1), door[1])
        side = (inward[0] + 1, inward[1]) if along_x else (inward[0], inward[1] + 1)
        ship.put(*(side[0], deck + 1, side[1]), "hull_lantern", replace=True)

    # The bridge tower: a deckhouse (x 10-20, z 18-30, y 12-14) of black plating with brass corners and portholes under a black roof at
    # y 15, the nameplates on its flanks; the bridge on it (x 11-19, z 19-24, y 16-18), armoured, with canopy-glass windows, a black roof
    # at y 19 rimmed in brass, two searchlights and the mast.
    h0, h1, k0, k1 = cx - 5, cx + 5, 18, 30
    for x in range(h0, h1 + 1):
        for z in range(k0, k1 + 1):
            if x in (h0, h1) or z in (k0, k1):
                corner = x in (h0, h1) and z in (k0, k1)
                for y in range(deck + 1, deck + 4):
                    ship.put(x, y, z, "brass" if corner else "black")
            ship.put(x, deck + 4, z, "black")
    for x in (cx - 1, cx, cx + 1):
        for y in (deck + 1, deck + 2):
            ship.remove(x, y, k1)
    for z in range(k0 + 2, k1 - 1, 3):
        for x in (h0, h1):
            ship.put(x, deck + 2, z, "porthole", replace=True)
    ship.put(h0 - 1, deck + 2, 21, "nameplate", facing="west")
    ship.put(h1 + 1, deck + 2, 21, "nameplate", facing="east")
    ship.put(h0 + 1, deck + 1, k0 + 1, "hull_lantern")
    ship.put(h1 - 1, deck + 1, k0 + 1, "hull_lantern")
    b0, b1, j0, j1, bridge = cx - 4, cx + 4, 19, 24, deck + 5
    for x in range(b0, b1 + 1):
        for z in range(j0, j1 + 1):
            if x in (b0, b1) or z in (j0, j1):
                corner = x in (b0, b1) and z in (j0, j1)
                ship.put(x, bridge, z, "armour")
                ship.put(x, bridge + 1, z, "armour" if corner or z == j1 else "canopy")
                ship.put(x, bridge + 2, z, "armour")
            ship.put(x, bridge + 3, z, "brass" if x in (b0, b1) or z in (j0, j1) else "black")
    ladder(ship, cx + 2, deck + 1, bridge - 1, j1 - 1, "north")
    ship.put(cx, bridge, j0 + 1, "helm")
    ship.put(cx - 1, bridge, j0 + 1, "panel")
    ship.put(cx + 1, bridge, j0 + 1, "panel")
    ship.put(cx - 2, bridge, j0 + 1, "telegraph")
    ship.put(cx - 2, bridge, j0 + 3, "chart_table", facing="east")
    ship.put(cx + 3, bridge, j0 + 1, "hull_lantern")
    ship.put(b0 + 1, bridge + 4, j0 + 1, "searchlight")
    ship.put(b1 - 1, bridge + 4, j0 + 1, "searchlight")
    for y in range(bridge + 4, bridge + 6):
        ship.put(cx, y, j1 - 1, "log")
    ship.put(cx, bridge + 6, j1 - 1, "white_light")
    for x in (cx - 2, cx - 1, cx + 1, cx + 2):
        ship.put(x, bridge + 5, j1 - 1, "fence")
    for x in (cx - 2, cx + 2):
        ship.put(x, bridge + 6, j1 - 1, "flag", facing="south")
    ship.put(b0, bridge + 4, j1, "red_light")
    ship.put(b1, bridge + 4, j1, "green_light")
    for x in range(b0 + 1, b1):
        for z in range(j0 + 1, j1):
            if (x, bridge, z) not in ship.cells and ship.cells.get((x, bridge - 1, z), [""])[0] != "skydock:rope_ladder":
                ship.put(x, bridge, z, "carpet")

    # The flag deck behind the bridge, railed, with the armoured rangefinder tower: a 3 x 3 armour column under a black hood.
    for x in range(h0, h1 + 1):
        for z in range(j1 + 1, k1 + 1):
            if x in (h0, h1) or z == k1:
                ship.put(x, bridge, z, "railing")
    for x in range(cx - 1, cx + 2):
        for z in range(k1 - 3, k1):
            for y in range(bridge, bridge + 2):
                ship.put(x, y, z, "armour")
            ship.put(x, bridge + 2, z, "black")
    ship.put(cx, bridge, k1 - 4, "hull_lantern")

    # The after deckhouse (x 11-19, z 38-43): black walls with brass corners, a black roof with the other two searchlights, and the mainmast
    # with a yard, signal flags and the pennant at its head.
    a0, a1, e0, e1 = cx - 4, cx + 4, 38, 43
    for x in range(a0, a1 + 1):
        for z in range(e0, e1 + 1):
            if x in (a0, a1) or z in (e0, e1):
                corner = x in (a0, a1) and z in (e0, e1)
                for y in range(deck + 1, deck + 4):
                    ship.put(x, y, z, "brass" if corner else "black")
            ship.put(x, deck + 4, z, "black")
    for y in (deck + 1, deck + 2):
        ship.remove(cx, y, e0)
    ship.put(a0 + 1, deck + 5, e1 - 1, "searchlight", facing="west")
    ship.put(a1 - 1, deck + 5, e1 - 1, "searchlight", facing="east")
    for y in range(deck + 5, ship.box[1]):
        ship.put(cx, y, e0 + 2, "log")
    for x in (cx - 2, cx - 1, cx + 1, cx + 2):
        ship.put(x, ship.box[1] - 2, e0 + 2, "fence")
    ship.put(cx, ship.box[1], e0 + 2, "pennant")
    for x in (cx - 2, cx + 2):
        ship.put(x, ship.box[1] - 1, e0 + 2, "flag", facing="south")

    # The bow and stern: the dragon figurehead on the stem, a mooring clamp at each end.
    ship.put(cx, deck + 1, 0, "figurehead", design="dragon")
    ship.put(cx, deck + 1, 4, "clamp")
    ship.put(cx, deck + 1, length - 4, "clamp")

    # The drive. The aether drive's controls stand at x 18 (its casing x 14-22, across the centre line), the turbine's (or the twin's two
    # steam engines in line) to port, all facing the bow with clear cells in front. Aether conduits leave the drive's outlet, run aft at
    # y 3 to a cross run at z 57 for the aether side jets and three transom jets; exhaust trunks (or steam pipes) run at y 6 to a cross
    # run at z 56 for their side pair and the transom jets.
    zc, stacks = 44, []
    engine(ship, "aether_engine_large", cx + 3, hold, zc, facing="north")
    store(ship, "aether", cx + 5, hold, zc - 1)
    conduit = [(cx - 1, 3, z) for z in range(zc + 7, 58)]
    reach = halves[57]
    conduit += [(x, 3, 57) for x in range(cx - reach + 1, cx + reach)]
    aether_aft = [cx - 4, cx, cx + 4]
    conduit += [(x, 3, z) for x in aether_aft for z in range(58, length - 1)]
    duct(ship, "aether", conduit, replace=True)
    for x in aether_aft:
        jet(ship, "aether", x, 3, length - 1, "south", replace=True)
    jet(ship, "aether", cx - reach, 3, 57, "west", replace=True)
    jet(ship, "aether", cx + reach, 3, 57, "east", replace=True)

    if steam:
        mounts = [("steam_engine_medium", 6, 41), ("steam_engine_medium", 6, 47)]
        for design, x, z in mounts:
            engine(ship, design, x, hold, z, facing="north")
            stacks += smoke_cells(design, x, hold, z)
        runs = [(3, hold + 1, 45)] + [(2, hold + 1, z) for z in range(45, 51)] + [(4, hold, z) for z in range(51, 57)]
        runs += [(4, y, 56) for y in range(hold + 1, 7)]
        aft = [cx - 6, cx - 2, cx + 2, cx + 6]
        store(ship, era, 11, hold, 42)
        store(ship, era, 11, hold + 1, 42)
    else:
        engine(ship, "turbine_engine_large", 8, hold, zc, facing="north")
        runs = [(3, 6, z) for z in range(zc + 5, 56)]
        aft = [cx - 6, cx, cx + 6]
        store(ship, era, 11, hold, 42)
    reach = halves[56]
    runs += [(x, 6, 56) for x in range(cx - reach + 1, cx + reach)]
    runs += [(x, 6, z) for x in aft for z in range(57, length - 1)]
    duct(ship, era, runs, replace=True)
    for x in aft:
        jet(ship, era, x, 6, length - 1, "south", replace=True)
    jet(ship, era, cx - reach, 6, 56, "west", replace=True)
    jet(ship, era, cx + reach, 6, 56, "east", replace=True)
    ship.put(cx - 9, 9, length - 1, "rudder", replace=True)
    ship.put(cx + 9, 9, length - 1, "rudder", replace=True)
    for x, z in ((cx - 10, 41), (cx + 10, 41), (cx - 10, 53), (cx + 10, 53)):
        if (x, hold, z) not in ship.cells:
            ship.put(x, hold, z, "hull_lantern")
    ladder(ship, cx + 8, hold, deck, length - 3, "north")

    # Galleries along both sides of the engine room at the upper deck's level, railed on the inboard edge, through the bulkhead from the
    # after cabins.
    for z in range(engine_room + 1, 55):
        for x in (1, 2, 3, 27, 28, 29):
            ship.put(x, upper, z, "plank")
        for x in (3, 27):
            ship.put(x, upper + 1, z, "railing")
    for x in (2, 28):
        for y in (upper + 1, upper + 2):
            ship.remove(x, y, engine_room)

    # Two ship's boats on chocks either side of the after deckhouse, under canvas.
    for bx in ((3, 27) if steam else (4, 26)):   # the twin's boats stand a cell further out, clear of its funnels
        for z in range(39, 46):
            if z in (40, 44):
                ship.put(bx, deck + 1, z, "keel")
            for x in (bx - 1, bx, bx + 1):
                if z in (39, 45) and x != bx:
                    continue
                ship.put(x, deck + 2, z, "dark")
            ship.put(bx, deck + 3, z, "awning", facing="east")

    # Railings round the deck's edge wherever it is open.
    deck_plan = {(x, z) for (x, y, z), c in ship.cells.items() if y == deck}
    for x, z in sorted(edge_cells(deck_plan), key=lambda p: (p[1], p[0])):
        if (x, deck + 1, z) not in ship.cells:
            ship.put(x, deck + 1, z, "railing")

    funnels(ship, stacks, deck)

    resolve_neighbours(ship)
    return ship


def dragonfly(steam=False):
    """A turbine racer, 9 x 7 x 23, in red and white, whose top line climbs from a needle nose over a bubble canopy and a low dorsal
    roof to the engine and the twin fins. The fuselage is five wide forward and seven over the medium turbine, whose casing is bare down
    both flanks behind the side scoops. The pilot stands in the bubble over the bow with the instrument panel and the telegraph either
    side of the helm and the mooring clamp at their back; one step down, a lobby with a door each side opens onto the engine's
    controls, the Oil Tank beside them. Five aether envelopes ride in a keel pod under the cockpit and five lift cells run on aft under
    the lobby. Exhaust trunks from the turbine's outlets cross the tail to a side jet in each wingtip nacelle, far enough aft to turn the
    ship as well as slide it, and to two jets in the transom, between red cheeks. A red chine runs the length of the white flanks, and a
    red stripe down the spine ends in a chequered band before the engine; four speed pennants fly on railing masts at the tips of the
    swept canards and the wings, with red and green lights on the wingtips and a white one between the fins. The steam twin lays the
    same hull with a medium steam engine in the turbine's place, its casing a row higher and its smoke straight up, steam pipes from its
    low outlets to the same four jet cells, and a Fuel Bunker for the Oil Tank."""
    id, twin_of = steam_variant("dragonfly", steam)
    ship = Ship(id, "scout", (9, 7, 23), unlock="prize", steam_twin_of=twin_of)
    design = "steam_engine_medium" if steam else "turbine_engine_medium"
    era = DESIGNS[design][0]
    length, cx = 23, 4
    keel, floor, eye, roof = 0, 1, 2, 4
    c0, c1, ze = 4, 9, 14   # the cockpit z 4-9, the lobby z 10-13, the engine's controls at z 14 and its body z 14-17

    def skin(x, y, z):
        """The livery: a red nose cone, belly and chine (y 1), a red stripe along the spine, white elsewhere."""
        return "red" if z <= 2 or y <= floor or x == cx and y >= roof else "white"

    # The nose: a needle at y 1 that thickens, row by row, into the cockpit's front.
    ship.put(cx, floor, 0, "red")
    for x in range(cx - 1, cx + 2):
        ship.put(x, floor, 1, "red")
        for y in (floor, eye):
            ship.put(x, y, 2, "red")
        ship.put(x, keel, 3, "red")
        ship.put(x, eye, 3, skin(x, eye, 3))
    ship.put(cx, eye, 1, "red")
    ship.put(cx, keel, 2, "red")
    for x in range(cx - 2, cx + 3):
        ship.put(x, floor, 3, "red")
    for x in (cx - 2, cx + 2):
        ship.put(x, eye, 3, "white")

    # The fuselage, z 4-13: sides x 2 and 6 with the red chine at y 1 and white above, the belly x 3-5 under them with the keel pod of
    # five envelopes down its middle under the cockpit and five lift cells on aft, the last of them the floor before the controls.
    for z in range(c0, ze):
        for x in (cx - 2, cx + 2):
            for y in range(floor, eye + 1 if z <= c1 else roof):
                ship.put(x, y, z, skin(x, y, z))
        for x in range(cx - 1, cx + 2):
            ship.put(x, keel, z, "envelope" if x == cx and z < c1 else "lift" if x == cx else "red")
    for z in range(ze, ze + 4):   # the belly under the engine
        for x in range(cx - 2, cx + 3):
            ship.put(x, keel, z, "red")

    # The cockpit: a spruce floor behind a red dash, and the bubble over it: a raked windscreen of glass stairs, glass stairs curving in
    # along both sides from the shoulders and a ridge of glass slabs over the pilot's head. The helm stands at the front, the instrument
    # panel to port and the telegraph to starboard of it, the clamp and a lantern behind the pilot.
    for z in range(c0, c1 + 1):
        for x in range(cx - 1, cx + 2):
            ship.put(x, floor, z, "red" if z == c0 else "plank")
            if z == c0:
                ship.put(x, eye, z, "red")
                ship.put(x, eye + 1, z, "glass_stairs", facing="south")
        if z > c0:
            ship.put(cx - 1, eye + 1, z, "glass_stairs", facing="east")
            ship.put(cx + 1, eye + 1, z, "glass_stairs", facing="west")
            ship.put(cx, roof, z, "glass_slab")
    for x in range(cx - 1, cx + 2):
        ship.put(x, eye, c0 + 1, "white")
    for x in (cx - 2, cx + 2):   # the shoulders rise behind the bubble into the lobby's walls
        ship.put(x, eye + 1, c1, "white")
    ship.put(cx, eye, c0 + 2, "helm")
    ship.put(cx - 1, eye, c0 + 2, "panel")
    ship.put(cx + 1, eye, c0 + 2, "telegraph")
    ship.put(cx + 1, eye, c0 + 4, "clamp")
    ship.put(cx - 1, eye, c0 + 4, "hull_lantern")

    # The canards: swept planes at the chine either side of the cockpit's after end, red at the tips, each with a railing mast and a
    # speed pennant.
    for x, z in ((1, c1 - 2), (1, c1 - 1), (1, c1), (0, c1), (7, c1 - 2), (7, c1 - 1), (7, c1), (8, c1)):
        ship.put(x, floor, z, "red" if x in (0, 8) else "white")
    for x in (0, 8):
        ship.put(x, eye, c1, "railing")
        ship.put(x, eye + 1, c1, "railing")
        ship.put(x, roof, c1, "pennant")

    # The lobby, z 10-13: the fuselage's sides three high under a roof at y 4 that carries the canopy's line aft to the engine, a door
    # each side, a stair up into the cockpit, and side scoops of iron trapdoors before the engine's bare flanks.
    for z in range(c1 + 1, ze):
        for x in range(cx - 2, cx + 3):
            chequer = z == ze - 1 and x % 2 == 1   # a chequered band across the roof's after edge
            ship.put(x, roof, z, "red" if chequer else "white" if z == ze - 1 else skin(x, roof, z))
    for x, facing in ((cx - 2, "east"), (cx + 2, "west")):
        for y, half in ((floor, "lower"), (eye, "upper")):
            ship.put(x, y, 11, "minecraft:birch_door", replace=True, facing=facing, half=half, hinge="left", open="false", powered="false")
    ship.put(cx, floor, c1 + 1, "stairs", facing="north")
    ship.put(cx + 1, floor, 12, "hull_lantern")
    for x in (1, 7):
        ship.put(x, floor, ze - 1, "red")
        for y in (eye, eye + 1):
            ship.put(x, y, ze - 1, "minecraft:iron_trapdoor", facing="south", half="bottom", open="true", powered="false", waterlogged="false")
        ship.put(x, roof, ze - 1, "white")

    # The drive: the engine with its controls to the bow and a clear cell before them, the fuel store beside them with a lantern on it.
    # The turbine's outlets are high on its after face, the steam engine's low; each one's riser climbs or drops to y 3, where a run
    # across the tail feeds a side jet in each wingtip nacelle and a run down the middle the two transom jets.
    outlets = engine(ship, design, cx, floor, ze, facing="north")
    store(ship, era, cx - 1, floor, ze - 1)
    ship.put(cx - 1, eye, ze - 1, "hull_lantern")
    ox, oy, oz = keel_outlet(outlets, cx)
    jy, side_z = 3, oz + 2
    riser = [(ox, y, oz + 1) for y in range(min(oy, jy), max(oy, jy) + 1)]

    # The tail, z 18-22: a white shell x 2-6 over a red floor, tapering to the transom, the stub wings at y 3 out to the nacelles, and
    # the twin fins.
    for z in range(oz + 1, length):
        lo, hi = (cx - 2, cx + 2) if z < length - 1 else (cx - 1, cx + 1)
        top = 5 if z < oz + 3 else 4
        bottom = floor if z < length - 1 else eye
        for x in range(lo, hi + 1):
            for y in range(bottom, top + 1):
                if x in (lo, hi) or y in (bottom, top) or z == length - 1:
                    ship.put(x, y, z, skin(x, y, z))
    for z in range(oz, oz + 5):
        for x in (0, 1, 7, 8):
            if (x, jy, z) not in ship.cells and (z > oz or x in (0, 8)) and (z < oz + 4 or x in (1, 7)):
                ship.put(x, jy, z, "red" if x in (0, 8) else "white")
    for x in (0, 8):   # each side jet's nacelle, a pod round the jet's mouth on the wingtip
        for y in (jy - 1, jy + 1):
            ship.put(x, y, side_z, "red")
    for z in range(oz + 1, oz + 4):   # a red ventral strake under the tail
        ship.put(cx, keel, z, "red")
    duct(ship, era, riser + [(x, jy, side_z) for x in range(1, 8)] + [(cx, jy, z) for z in range(side_z, length - 1)]
         + [(cx - 1, jy, length - 2), (cx + 1, jy, length - 2)], replace=True)
    jet(ship, era, 0, jy, side_z, "west", replace=True)
    jet(ship, era, 8, jy, side_z, "east", replace=True)
    for x in (cx - 1, cx + 1):
        jet(ship, era, x, jy, length - 1, "south", replace=True)
    for x in (cx - 2, cx + 2):   # red cheeks either side of the transom jets
        ship.put(x, jy, length - 1, "red")
    for x in (cx - 2, cx + 2):
        ship.put(x, 5, length - 3, "white")
        ship.put(x, 5, length - 2, "red")
        ship.put(x, 6, length - 2, "red")
        ship.put(x, 6, length - 1, "red")
        ship.put(x, 5, length - 1, "rudder")

    # Masts, pennants and lights at the wingtips, the white light between the fins and the nameplate under the transom.
    for x in (0, 8):
        ship.put(x, jy + 1, oz + 3, "railing")
        ship.put(x, jy + 2, oz + 3, "railing")
        ship.put(x, jy + 3, oz + 3, "pennant")
    ship.put(0, jy + 1, oz + 1, "red_light")
    ship.put(8, jy + 1, oz + 1, "green_light")
    ship.put(cx, 5, length - 2, "white_light")
    ship.put(cx, floor, length - 1, "nameplate")

    resolve_neighbours(ship)
    return ship


# ---- the sky pirates -----------------------------------------------------------------------------------------------------

def torn(x, y, z, percent):
    """Whether a gasbag's skin is torn open at a cell: a fixed hash of the cell, so every run tears the same holes."""
    return (x * 73856093 ^ y * 19349663 ^ z * 83492791) % 100 < percent


def pirate_hull(ship, halves, cx, courses, inside):
    """A hull of courses from the keel up: `courses` maps y to (inset, first row, last row, side), the layer's plan being the hull curve
    drawn in by the inset over those rows. side(x, y, z) names the material of each of the plan's edge cells (edge_cells), and
    inside(x, y, z) that of every other cell, or None to leave it open. A cell already taken (by an engine placed first) is left as it
    is. Returns each layer's plan."""
    plans = {}
    for y, (inset, z0, z1, side) in sorted(courses.items()):
        plan = {(cx + dx, z) for z in range(z0, z1 + 1) if halves[z] >= inset for dx in range(-(halves[z] - inset), halves[z] - inset + 1)}
        edge = edge_cells(plan)
        for x, z in sorted(plan, key=lambda p: (p[1], p[0])):
            if (x, y, z) in ship.cells:
                continue
            material = side(x, y, z) if (x, z) in edge else inside(x, y, z)
            if material is not None:
                ship.put(x, y, z, material)
        plans[y] = plan
    return plans


def tear_open(cells, tears):
    """`cells` less each of `tears`, in order, unless taking it out would cut a patch loose: a torn skin stays one face-connected piece."""
    kept = set(cells)
    for p in tears:
        kept.discard(p)
        start = min(kept)
        seen, queue = {start}, [start]
        while queue:
            q = queue.pop()
            for d in DIRECTIONS.values():
                n = (q[0] + d[0], q[1] + d[1], q[2] + d[2])
                if n in kept and n not in seen:
                    seen.add(n)
                    queue.append(n)
        if len(seen) != len(kept):
            kept.add(p)
    return kept


def gasbag(ship, cx, yc, z0, z1, rx, ry, lift, hoops=(), tear=22, rents=()):
    """A torn black gasbag: a long envelope with blunt ends round the axis x = cx, y = yc, from row z0 to row z1, its half-width rx and
    half-height ry at the middle, tapering to a point at either end. Its skin is black wool, banded in brass at the rows in `hoops`. From a
    cell under the axis upward the skin is torn open where torn() says so, and each rent (x, y0, y1, z0, z1) slits it open over those heights and rows, so the hollow inside shows through.
    The first `lift` cells of the inside, lowest first and nearest the axis first, are lift cells lying on the skin's floor. Returns the
    skin's cells."""
    zm, half = (z0 + z1) / 2, (z1 - z0) / 2 + .5
    body = set()
    for z in range(z0, z1 + 1):
        k = (1 - abs((z - zm) / half) ** 2) ** .5
        for x in range(cx - rx - 1, cx + rx + 2):
            for y in range(math.floor(yc - ry) - 1, math.ceil(yc + ry) + 2):
                if ((x - cx) / (rx * k + .4)) ** 2 + ((y - yc) / (ry * k + .4)) ** 2 <= 1:
                    body.add((x, y, z))
    # the skin: every cell of the body with an empty cell among its eighteen face and edge neighbours, so it holds together face to face
    near = [(dx, dy, dz) for dx in (-1, 0, 1) for dy in (-1, 0, 1) for dz in (-1, 0, 1) if 0 < abs(dx) + abs(dy) + abs(dz) < 3]
    skin = {p for p in body if any((p[0] + dx, p[1] + dy, p[2] + dz) not in body for dx, dy, dz in near)}
    gas = sorted(body - skin, key=lambda p: (p[1], abs(p[0] - cx), p[2], p[0]))[:lift]
    slits = {(x, y, z) for x, y0, y1, r0, r1 in rents for y in range(y0, y1 + 1) for z in range(r0, r1 + 1)}
    tears = [p for p in sorted(skin, key=lambda p: (p[2], p[1], p[0])) if p[2] not in hoops
             and (p in slits or p[2] not in (z0, z1) and p[1] > yc - 1 and torn(*p, tear))]
    kept = tear_open(skin | set(gas), tears)
    for x, y, z in sorted(skin & kept, key=lambda p: (p[1], p[2], p[0])):
        ship.put(x, y, z, "brass" if z in hoops else "black_wool")
    for x, y, z in gas:
        ship.put(x, y, z, "lift")
    return skin & kept


def rig(ship, points, y0, y1=None):
    """Chains from y0 up at each (x, z) of `points`, the stays a gasbag hangs from: up to y1, or with no y1 up to the cell under the
    lowest block over the point."""
    for x, z in points:
        top = y1 if y1 is not None else min(y for (xx, y, zz) in ship.cells if xx == x and zz == z and y > y0) - 1
        for y in range(y0, top + 1):
            ship.put(x, y, z, "chain")


def corsair():
    """The Brig prize for sinking a first pirate, 15 x 13 x 33: a sleek, low pirate hunter in black riveted plating with a brass gunwale. Gunmetal armour plates the bow and the waterline band; the eagle figurehead leans from the stem under the bowsprit, the
    mooring clamp and a searchlight stand on the foredeck. A low black bulwark runs round the deck under the rail; amidships an aether
    cannon to port and another to starboard fire through brass-jambed ports in it, with the charge locker (an empty chest) between them. Forty lift cells line the keel under the hold, where the stabiliser
    stands, with the crew's bunks and mess on the lower deck over it. Aft, the deckhouse over the medium steam engine and the captain's
    cabin carries brass portholes and stern windows and a raised deck with its funnel, the helm, the telegraph and the instrument panel at
    its front; steam pipes along the keel feed two transom jets and a side jet each side of the
    stern, the Fuel Bunker by the engine's controls, and two rudder fins and the nameplate on the transom."""
    ship = Ship("corsair", "brig", (15, 13, 33), unlock="prize")
    length, cx = 33, 7
    halves = hull_curve(length, 7, 11, 8)
    floor, deck, walk, zc = 1, 5, 6, 22   # the hold y 1-4 under the main deck at y 5; the engine's controls at z 22, its body up to y 6

    outlets = engine(ship, "steam_engine_medium", cx, floor, zc)
    pirate_hull(ship, halves, cx, {
        0: (4, 3, 29, lambda x, y, z: "black"),
        1: (2, 1, 31, lambda x, y, z: "armour"),
        2: (1, 1, 32, lambda x, y, z: "armour"),
        3: (0, 1, 32, lambda x, y, z: "armour" if z <= 5 else "black"),
        4: (0, 1, 32, lambda x, y, z: "armour" if z <= 5 else "porthole" if z in (12, 16) and abs(x - cx) == halves[z] else "black"),
        5: (0, 0, 32, lambda x, y, z: "brass"),
    }, lambda x, y, z: ("lift" if abs(x - cx) <= 1 and 7 <= z <= 20 else "dark") if y == 0 else "dark" if y == deck or y == 3 and 4 <= z <= 20 else None)

    # The bow: the eagle under the bowsprit, the clamp and the searchlight on the foredeck.
    ship.put(cx, deck - 1, 0, "figurehead", design="eagle")
    ship.put(cx, walk, 1, "dark_fence")
    ship.put(cx, walk, 3, "searchlight")
    ship.put(cx + 1, walk, 5, "clamp")

    # Amidships: a low black bulwark round the deck under the brass rail, a cannon each side at z 14 in a port through both, the charge
    # locker between them, a ladder down into the hold.
    deck_plan = {(x, z) for (x, y, z) in ship.cells if y == deck}
    for x, z in sorted(edge_cells(deck_plan), key=lambda p: (p[1], p[0])):
        if (x, walk, z) not in ship.cells and z >= 2:
            ship.put(x, walk, z, "black")
            ship.put(x, walk + 1, z, "railing")
    for x, facing in ((0, "west"), (14, "east")):
        gun(ship, x, walk, 14, facing)
        gun_port(ship, x, walk, 14, facing)
        for z in (12, 16):
            ship.put(x, walk, z, "brass", replace=True)
    ship.put(cx, walk, 14, "chest", facing="south")
    ladder(ship, cx - 2, floor, deck, 18, "south")

    # Below: the stabiliser over the keel's lift cells in the hold; on the lower deck over it four bunks, a mess table with seats and
    # lanterns; a bulkhead before the engine with a doorway.
    ship.put(cx, floor, 12, "stabiliser")
    for z in (9, 17):
        ship.put(cx + 3, floor, z, "hull_lantern")
    for z in (8, 15):
        for x in (cx - 4, cx + 4):
            ship.put(x, 4, z, "bed", facing="north", part="head")
            ship.put(x, 4, z + 1, "bed", facing="north", part="foot")
    for z in (11, 12, 13):
        ship.put(cx + 1, 4, z, "dark_fence")
        ship.put(cx + 2, 4, z, "seat", facing="west")
    ship.put(cx - 1, 4, 12, "hull_lantern")
    for z in range(8, 21):
        for x in (cx - halves[z] + 3, cx + halves[z] - 3):
            if (x, floor, z) not in ship.cells:
                ship.put(x, floor, z, "barrel", facing="up")
                if z % 2 == 0:
                    ship.put(x, floor + 1, z, "barrel", facing="up")
    for x in range(cx - halves[21] + 3, cx + halves[21] - 2):
        for y in (floor, floor + 1, floor + 2, floor + 3):
            if (x, y, 21) not in ship.cells and abs(x - cx) > 1:
                ship.put(x, y, 21, "dark")

    # The deckhouse over the engine (x 3-11, z 21-26): black walls two high with brass portholes, a raised deck on it rimmed in brass and
    # railed, the funnel through it, and the helm, the telegraph and the instrument panel at its front edge.
    h0, h1, e0, e1 = cx - 4, cx + 4, zc - 1, length - 2
    for y in (walk, walk + 1):
        for x in range(h0, h1 + 1):
            for z in range(e0, e1 + 1):
                if (x in (h0, h1) or z in (e0, e1, zc + 4)) and (x, y, z) not in ship.cells:
                    window = y == walk + 1 and (x in (h0, h1) and z in (zc, zc + 2, zc + 6) or z == e1 and x in (cx - 2, cx, cx + 2))
                    ship.put(x, y, z, "porthole" if window else "black")
    for y in (walk, walk + 1):
        ship.remove(cx, y, zc + 4)
        ship.remove(h0, y, zc + 5)
    ship.put(cx + 2, walk, zc + 6, "bed", facing="north", part="head")
    ship.put(cx + 2, walk, zc + 7, "bed", facing="north", part="foot")
    ship.put(cx - 2, walk, zc + 7, "chart_table", facing="north")
    ship.put(cx - 2, walk, zc + 5, "hull_lantern")
    for x in range(h0 + 1, h1):
        for z in range(zc + 5, e1):
            if (x, walk, z) not in ship.cells:
                ship.put(x, walk, z, "red_carpet")
    for x in range(h0, h1 + 1):
        for z in range(e0, e1 + 1):
            ship.put(x, walk + 2, z, "brass" if x in (h0, h1) or z in (e0, e1) else "dark")
    funnels(ship, smoke_cells("steam_engine_medium", cx, floor, zc), walk + 2, courses=4)
    ship.put(cx - 2, walk + 3, e0 + 1, "helm")
    ship.put(cx - 3, walk + 3, e0 + 1, "telegraph")
    ship.put(cx - 1, walk + 3, e0, "panel", facing="south")
    house = {(x, z) for x in range(h0, h1 + 1) for z in range(e0, e1 + 1)}
    for x, z in sorted(edge_cells(house), key=lambda p: (p[1], p[0])):
        if (x, walk + 3, z) not in ship.cells:
            ship.put(x, walk + 3, z, "railing")
    ladder(ship, cx + 3, walk, walk + 2, e0 - 1, "north")
    ship.remove(cx + 3, walk + 3, e0)   # the way onto the raised deck from the ladder

    # The drive: the bunker by the controls; a pipe along the keel from the keel outlet to the two transom jets, and a cross pipe at z 28
    # to a side jet each side of the stern.
    store(ship, "steam", cx - 4, floor, zc)
    ox, oy, oz = keel_outlet(outlets, cx)
    side_row, reach = 28, halves[28] - 2
    aft = [cx - 2, cx + 2]
    duct(ship, "steam", [(ox, oy, z) for z in range(oz + 1, length - 1)] + [(x, oy, length - 2) for x in range(aft[0], aft[1] + 1)]
         + [(x, oy, side_row) for x in range(cx - reach + 1, cx + reach)], replace=True)
    for x in aft:
        jet(ship, "steam", x, oy, length - 1, "south", replace=True)
    jet(ship, "steam", cx - reach, oy, side_row, "west", replace=True)
    jet(ship, "steam", cx + reach, oy, side_row, "east", replace=True)

    # The stern: two rudder fins and the nameplate on the transom, a lantern at each after corner of the raised deck.
    for x in (cx - 3, cx + 3):
        ship.put(x, walk, length - 1, "rudder", replace=True)
    ship.put(cx, deck - 1, length - 1, "nameplate", replace=True)
    for x in (h0, h1):
        ship.put(x, walk + 3, e1, "lantern", replace=True)

    resolve_neighbours(ship)
    return ship


def pirate_magpie():
    """The Scout pirate, 11 x 10 x 23: a narrow black raider with a waterline ram under a wither skull, a hull of gunmetal armour at the
    waterline, black plating with brass portholes above it and a brass gunwale, and a black bulwark round the waist. One torn black
    gasbag rides on chains over the deck, banded in brass, with a white flash on each tail fin. An aether cannon in each side of the waist
    fires through a brass-jambed port; the lit searchlight and the mooring clamp stand on the foredeck, the helm under the gasbag's tail.
    Below deck the hold carries the loot chest, and the small steam engine aft stands up through the deck with its short funnel on top;
    a steam pipe along the keel feeds the transom jet and a side jet each side of the stern. A black flag flies over the stern rail."""
    ship = Ship("pirate_magpie", "scout", (11, 10, 23), unlock="npc")
    length, cx = 23, 5
    halves = hull_curve(length, 5, 9, 6)
    floor, deck, walk, zc = 1, 3, 4, 14   # the engine's controls at z 14, its body aft to z 16, standing from the hold up through the deck

    outlets = engine(ship, "steam_engine_small", cx, floor, zc)
    pirate_hull(ship, halves, cx, {
        0: (3, 2, 20, lambda x, y, z: "armour"),
        1: (1, 1, 21, lambda x, y, z: "armour"),
        2: (0, 1, 22, lambda x, y, z: "porthole" if z in (7, 11) and abs(x - cx) == halves[z] else "black"),
        3: (0, 0, 22, lambda x, y, z: "brass"),
    }, lambda x, y, z: "dark" if y in (0, deck) else None)

    # The bow: the ram at the waterline, the wither skull on the stem over it, the searchlight and the clamp on the foredeck.
    ship.put(cx, floor, 0, "armour")
    ship.put(cx, 2, 0, "skull")
    ship.put(cx, walk, 2, "searchlight", lit="true")
    ship.put(cx + 1, walk, 4, "clamp")

    # The waist: a black bulwark round the deck from the bow to the engine, an aether cannon in each side at z 10 in a port with brass jambs.
    deck_plan = {(x, z) for (x, y, z) in ship.cells if y == deck}
    for x, z in sorted(edge_cells(deck_plan), key=lambda p: (p[1], p[0])):
        if 3 <= z <= 16 and (x, walk, z) not in ship.cells:
            ship.put(x, walk, z, "black")
    for x, facing in ((0, "west"), (10, "east")):
        gun(ship, x, walk, 10, facing)
        gun_port(ship, x, walk, 10, facing)
        for z in (8, 12):
            ship.put(x, walk, z, "brass", replace=True)

    # The gasbag over the deck, on four chains, and its tail fins with the magpie's white flash.
    skin = gasbag(ship, cx, 7.5, 3, 12, 3, 2, lift=20, hoops=(8,), rents=((cx - 3, 7, 8, 6, 8), (cx + 3, 8, 8, 7, 9)))
    rig(ship, [(cx - 1, 5), (cx + 1, 5), (cx - 1, 10), (cx + 1, 10)], walk, 5)
    for z in (11, 12):
        for side in (-1, 1):
            edge = max(abs(x - cx) for x, y, zz in skin if y == 8 and zz == z)
            for k in (1, 2):
                ship.put(cx + side * (edge + k), 8, z, "black" if k == 2 and z == 12 else "white")

    # The helm under the gasbag's tail, a hatch and ladder down into the hold, the loot chest and a lantern there.
    ship.put(cx, walk, 11, "helm")
    ladder(ship, cx - 2, floor, deck, 12, "south")
    ship.put(cx + 2, floor, 8, "chest", facing="west")
    ship.put(cx - 2, floor, 6, "hull_lantern")

    # The drive: the bunker beside the controls, a pipe along the keel to the transom jet and a cross pipe to a side jet either side of the
    # stern, and the funnel on top of the engine with its smoke open to the sky.
    store(ship, "steam", cx - 2, floor, zc)
    ox, oy, oz = keel_outlet(outlets, cx)
    cross = 19
    reach = halves[cross] - 1
    duct(ship, "steam", [(ox, oy, z) for z in range(oz + 1, length - 1)] + [(x, floor, cross) for x in range(cx - reach + 1, cx + reach)], replace=True)
    jet(ship, "steam", ox, oy, length - 1, "south", replace=True)
    jet(ship, "steam", cx - reach, floor, cross, "west", replace=True)
    jet(ship, "steam", cx + reach, floor, cross, "east", replace=True)
    stack(ship, smoke_cells("steam_engine_small", cx, floor, zc), walk, courses=3)

    # The stern: railings round the after deck, a lantern, and the black flag on its staff.
    for x, z in sorted(edge_cells(deck_plan), key=lambda p: (p[1], p[0])):
        if z >= 17 and (x, walk, z) not in ship.cells:
            ship.put(x, walk, z, "railing")
    ship.put(cx, walk, 20, "dark_fence")
    ship.put(cx, walk + 1, 20, "dark_fence")
    ship.put(cx, walk + 2, 20, "black_banner")
    ship.put(cx - 2, walk, 18, "hull_lantern")

    resolve_neighbours(ship)
    return ship


def pirate_black_kestrel():
    """The Brig pirate, 15 x 13 x 31: a black brig with a brass hooked beak for a stem, a gunmetal armour band at the waterline, black
    plating with brass portholes and a brass gunwale. Two torn black gasbags ride either side of the centre line like half-folded wings,
    each slung from two masts by crossbars, the after mast flying the black flag. In the waist, four aether cannons, two a side, fire
    through ports in a black bulwark two high with brass jambs. The forecastle carries the lit searchlight and the mooring
    clamp over a crew space; aft, the poop deck roofs the engine house and the captain's cabin with its stern windows, where the loot chest
    stands. The medium steam engine stands in the house with its controls to the bow over the hold, its funnel rising through the poop
    beside the helm; steam pipes along the keel feed two transom jets and a side jet each side of the stern."""
    ship = Ship("pirate_black_kestrel", "brig", (15, 13, 31), unlock="npc")
    length, cx = 31, 7
    halves = hull_curve(length, 7, 10, 7)
    floor, deck, walk, poop, zc = 1, 4, 5, 7, 22   # the engine's controls at z 22, its body aft to z 25 and up to y 6, under the poop

    outlets = engine(ship, "steam_engine_medium", cx, floor, zc)
    pirate_hull(ship, halves, cx, {
        0: (4, 3, 27, lambda x, y, z: "armour"),
        1: (2, 1, 29, lambda x, y, z: "armour"),
        2: (1, 1, 30, lambda x, y, z: "armour"),
        3: (0, 0, 30, lambda x, y, z: "porthole" if z in (10, 14, 18) and abs(x - cx) == halves[z] else "black"),
        4: (0, 0, 30, lambda x, y, z: "brass"),
    }, lambda x, y, z: "dark" if y in (0, deck) else None)
    deck_plan = {(x, z) for (x, y, z) in ship.cells if y == deck}
    rim = edge_cells(deck_plan)

    # The forecastle (z 0-6) and the poop (z 21-30): black walls two high on the deck's edge, a crew space under the forecastle with an
    # archway aft, the poop's front wall with an archway each side, and their decks at y 7 in dark oak rimmed in brass.
    for x, z in sorted(deck_plan, key=lambda p: (p[1], p[0])):
        fore, aft = z <= 6, z >= 21
        if not (fore or aft):
            continue
        for y in (walk, walk + 1):
            if ((x, z) in rim or z in (7 if fore else 21,)) and (x, y, z) not in ship.cells:
                ship.put(x, y, z, "black")
        if (x, poop, z) not in ship.cells:
            ship.put(x, poop, z, "brass" if (x, z) in rim else "dark")
    for x in range(cx - halves[7], cx + halves[7] + 1):
        for y in (walk, walk + 1):
            ship.put(x, y, 7, "black")
        ship.put(x, poop, 7, "brass" if abs(x - cx) == halves[7] else "dark")
    for y in (walk, walk + 1):
        ship.remove(cx, y, 7)
        for x in (cx - 5, cx + 5):
            ship.remove(x, y, 21)

    # The beak: the stem in brass from the waterline up to the forecastle deck, its tip hooked under by a brass brow.
    for y in range(3, poop + 1):
        ship.put(cx, y, 0, "brass", replace=True)
    for x in (cx - 1, cx + 1):
        ship.put(x, poop, 1, "brass", replace=True)

    # The waist (z 8-20): a black bulwark two high, with two aether cannons a side at z 12 and z 18 in ports with brass jambs.
    for x, z in sorted(rim, key=lambda p: (p[1], p[0])):
        if 8 <= z <= 20:
            ship.put(x, walk, z, "black")
            ship.put(x, walk + 1, z, "black")
    for z in (12, 18):
        for x, facing in ((0, "west"), (14, "east")):
            gun(ship, x, walk, z, facing)
            gun_port(ship, x, walk, z, facing)
            for j in (z - 2, z + 2):
                ship.put(x, walk, j, "brass", replace=True)

    # The forecastle deck: the lit searchlight at the stem, the mooring clamp, railings round it.
    ship.put(cx, poop + 1, 2, "searchlight", lit="true")
    ship.put(cx - 1, poop + 1, 4, "clamp")

    # The gasbags: one each side of the centre line, slung from crossbars on two masts; the black flag on the after mast.
    for bx, rents in ((3, ((1, 10, 11, 9, 11), (2, 12, 12, 14, 16))), (11, ((13, 10, 10, 12, 15), (12, 11, 12, 7, 8)))):
        gasbag(ship, bx, 10.5, 4, 21, 2, 2, lift=22, hoops=(9, 16), rents=rents)
    for z in (9, 16):
        for y in range(walk, 13):
            ship.put(cx, y, z, "log")
        for y in (10, 11):
            for x in (cx - 1, cx + 1):
                ship.put(x, y, z, "dark_fence")
    ship.put(cx, 13, 16, "black_banner")

    # The hold: a hatch and ladder down from the waist, lanterns.
    ladder(ship, cx, floor, deck, 20, "south")
    for z in (10, 16):
        ship.put(cx - 3, floor, z, "hull_lantern")

    # The drive: the bunker by the controls; steam pipes from the keel outlet along the keel to the two transom jets, and a cross pipe at
    # z 27 to a side jet each side of the stern.
    store(ship, "steam", cx - 4, floor, zc)
    ox, oy, oz = keel_outlet(outlets, cx)
    side_row, reach = 27, halves[27] - 2
    aft = [cx - 2, cx + 2]
    duct(ship, "steam", [(ox, oy, z) for z in range(oz + 1, length - 1)] + [(x, oy, length - 2) for x in range(aft[0], aft[1] + 1)]
         + [(x, oy, side_row) for x in range(cx - reach + 1, cx + reach)], replace=True)
    for x in aft:
        jet(ship, "steam", x, oy, length - 1, "south", replace=True)
    jet(ship, "steam", cx - reach, oy, side_row, "west", replace=True)
    jet(ship, "steam", cx + reach, oy, side_row, "east", replace=True)

    # The engine house under the poop: walls round the engine's top courses; the captain's cabin behind it with the loot chest, a lantern
    # and brass stern windows.
    for y in (walk, walk + 1):
        for z in range(zc - 1, zc + 5):
            for x in (cx - 4, cx + 4):
                ship.put(x, y, z, "black")
        for x in range(cx - 3, cx + 4):
            if (x, y, zc + 4) not in ship.cells:
                ship.put(x, y, zc + 4, "black")
    ship.put(cx + 2, walk, 28, "chest", facing="north")
    ship.put(cx - 2, walk, 28, "hull_lantern")
    for x in (cx - 2, cx, cx + 2):
        ship.put(x, walk + 1, length - 1, "porthole", replace=True)

    # The poop deck: the funnel through it over the engine's stack, the helm beside it, railings and a lantern at the taffrail.
    stack(ship, smoke_cells("steam_engine_medium", cx, floor, zc), poop, courses=3)
    ship.put(cx - 4, poop + 1, 23, "helm")
    ship.put(cx - 4, poop + 1, 21, "telegraph")
    ship.put(cx - 3, poop + 1, 29, "hull_lantern")
    poop_plan = {(x, z) for (x, y, z), c in ship.cells.items() if y == poop and not c[2]}
    for plan, y in ((poop_plan, poop + 1),):
        for x, z in sorted(edge_cells(plan), key=lambda p: (p[1], p[0])):
            if (x, y, z) not in ship.cells and (x, y - 1, z) in ship.cells:
                ship.put(x, y, z, "railing")

    resolve_neighbours(ship)
    return ship


def wing(ship, root, y, z0, z1, sweep, span, side, tear=30):
    """A ragged gasbag wing at height y reaching `span` cells outboard from the root column x = root (side -1 to port, +1 to starboard):
    its k-th column out runs from row z0 + k * sweep // 2 to row z1 + k // 3. Its leading edge and its tip are brass spars, a rib of brass
    crosses it every third column, and the black wool between them is torn where torn() says so (tear_open keeps it one piece)."""
    cells, spars = set(), set()
    for k in range(1, span + 1):
        lo, hi = z0 + k * sweep // 2, z1 + k // 3
        for z in range(lo, hi + 1):
            cells.add((root + side * k, y, z))
            if z == lo or k == span or k % 3 == 0:
                spars.add((root + side * k, y, z))
    membrane = sorted(cells - spars, key=lambda p: (p[2], abs(p[0])))
    for x, y_, z in sorted(tear_open(cells, [p for p in membrane if torn(*p, tear)]), key=lambda p: (p[2], p[0])):
        ship.put(x, y_, z, "brass" if (x, y_, z) in spars else "black_wool")


def pirate_grim_albatross(steam=False):
    """The Cruiser pirate, 21 x 15 x 41: a long black galleon. Its hull is gunmetal armour at the waterline and black plating above, with
    a brass gunwale, and a lower gun deck inside it fires six aether cannons, three a side, through ports between brass jambs in the black side.
    One great torn gasbag rides high on chains over the main deck, banded in brass, and from its flanks spread two ragged wings on brass
    spars, swept back like an albatross's. An iron automaton leans from the stem under the lit searchlight and the mooring clamp; aft,
    the armoured bridge with canopy-glass slits holds the helm and the telegraph and flies the black flag. Below, the hold carries the
    loot chest and a ladder climbs through both decks. The large turbine stands in the engine room aft with its controls to the bow and
    the Oil Tank beside them; one exhaust trunk network runs from its high outlets to three jets in the transom and a side jet each side
    of the stern. The steam twin keeps every cell outside the engine room and puts two medium steam engines abreast there, steam pipes
    from their low outlets to four transom jets and the same side pair, two Fuel Bunkers for the Oil Tank, and a funnel over each
    engine's stack, through the main deck."""
    id, twin_of = steam_variant("pirate_grim_albatross", steam)
    ship = Ship(id, "cruiser", (21, 15, 41), unlock="npc", steam_twin_of=twin_of)
    era = "steam" if steam else "turbine"
    length, cx = 41, 10
    halves = hull_curve(length, 10, 13, 9)
    floor, gundeck, deck, zc = 1, 3, 7, 29   # the hold y 1-2, the gun deck's floor at y 3, the main deck at y 7; the engines' controls at z 29

    if steam:
        mounts = [("steam_engine_medium", cx - 4), ("steam_engine_medium", cx + 4)]
    else:
        mounts = [("turbine_engine_large", cx)]
    outlets = [engine(ship, design, x, floor, zc) for design, x in mounts]

    # The hull: armour at the waterline (y 1-2), black plating above with the gun deck's ports, a brass gunwale under the main deck.
    gun_rows = (13, 19, 25)
    pirate_hull(ship, halves, cx, {
        0: (3, 3, 37, lambda x, y, z: "armour"),
        1: (2, 1, 39, lambda x, y, z: "armour"),
        2: (1, 1, 40, lambda x, y, z: "armour"),
        3: (0, 1, 40, lambda x, y, z: "black"),
        4: (0, 1, 40, lambda x, y, z: "black"),
        5: (0, 1, 40, lambda x, y, z: "black"),
        6: (0, 1, 40, lambda x, y, z: "black"),
        7: (0, 0, 40, lambda x, y, z: "brass"),
    }, lambda x, y, z: "dark" if y in (0, deck) or y == gundeck and 6 <= z <= 27 else None)
    deck_plan = {(x, z) for (x, y, z) in ship.cells if y == deck}
    rim = edge_cells(deck_plan)

    # The gun deck: three cannons a side in ports between brass jambs, lanterns hung from the deck beams, a bulkhead aft of it with a doorway.
    for z in gun_rows:
        for x, facing in ((0, "west"), (20, "east")):
            gun(ship, x, gundeck + 1, z, facing)
            gun_port(ship, x, gundeck + 1, z, facing)
            for j in (z - 2, z + 2):
                for y in (gundeck + 1, gundeck + 2):
                    ship.put(x, y, j, "brass", replace=True)
        for x in (cx - 5, cx + 5):
            ship.put(x, deck - 1, z, "lamp", hanging="true")
    for x in range(cx - halves[27] + 1, cx + halves[27]):
        for y in range(gundeck + 1, deck):
            if abs(x - cx) > 1 or y == deck - 1:
                ship.put(x, y, 27, "dark")

    # The bow: the automaton figurehead under the deck's tip, the lit searchlight and the clamp behind a low breakwater of armour.
    ship.put(cx, deck - 1, 0, "figurehead", design="automaton")
    ship.put(cx, deck + 1, 2, "searchlight", lit="true")
    ship.put(cx + 1, deck + 1, 5, "clamp")
    for k in range(4):
        for x in {cx - k, cx + k}:
            ship.put(x, deck + 1, 7 + k, "armour")

    # The main deck: a black bulwark round it, open over the bow; the gasbag on chains, its wings, and the bridge aft.
    for x, z in sorted(rim, key=lambda p: (p[1], p[0])):
        if z >= 7 and (x, deck + 1, z) not in ship.cells:
            ship.put(x, deck + 1, z, "black")
    gasbag(ship, cx, 12, 4, 23, 5, 2.5, lift=84, hoops=(9, 18), rents=((cx - 3, 13, 14, 9, 12), (cx + 4, 13, 13, 15, 18), (cx, 14, 14, 16, 17)))
    for side in (-1, 1):
        wing(ship, cx + side * 5, 12, 9, 17, 1, 5, side, tear=18)
    rig(ship, [(x, z) for x in (cx - 2, cx + 2) for z in (7, 13, 19)], deck + 1)

    # The bridge (x 7-13, z 24-28): armour corners and black walls with canopy-glass slits, a black roof rimmed in brass, the helm and the
    # telegraph at its front, a door aft, and a short mast on the roof with the black flag.
    b0, b1, s0, s1 = cx - 3, cx + 3, 24, 28
    for x in range(b0, b1 + 1):
        for z in range(s0, s1 + 1):
            wall = x in (b0, b1) or z in (s0, s1)
            corner = x in (b0, b1) and z in (s0, s1)
            for y in (deck + 1, deck + 2, deck + 3):
                if wall:
                    ship.put(x, y, z, "armour" if corner else "canopy" if y == deck + 2 and not corner else "black")
            ship.put(x, deck + 4, z, "brass" if wall else "black")
    for y in (deck + 1, deck + 2):
        ship.remove(cx, y, s1)
    ship.put(cx, deck + 1, s0 + 1, "helm")
    ship.put(cx - 1, deck + 1, s0 + 1, "telegraph")
    ship.put(cx + 2, deck + 3, s0 + 2, "lamp", hanging="true")
    ship.put(cx, deck + 5, s1 - 1, "log")
    ship.put(cx, deck + 6, s1 - 1, "black_banner")

    # The hold: the loot chest, lanterns; a ladder from the hold through the gun deck, another up into the bridge.
    ship.put(cx + 3, floor, 12, "chest", facing="west")
    for z in (10, 20):
        ship.put(cx - 3, floor, z, "hull_lantern")
    ladder(ship, cx, floor, gundeck, 9, "south")
    ladder(ship, cx, gundeck + 1, deck, 26, "north")

    # The drive. The turbine: the Oil Tank by its controls, a trunk aft from its outlets to a cross run at z 36 feeding the side jets and
    # three runs aft to the transom jets. The twin: a Fuel Bunker by each engine's controls, a riser from each engine's keel outlet to the
    # same cross run, four runs aft, and a funnel over each engine's stack.
    run, cross = 5, 36
    if steam:
        store(ship, era, cx - 2, floor, zc - 1)
        store(ship, era, cx + 2, floor, zc - 1)
        risers = []
        for engine_outlets, (_, x) in zip(outlets, mounts):
            ox, oy, oz = keel_outlet(engine_outlets, x)
            risers += [(ox, y, oz + 1) for y in range(oy, run + 1)] + [(ox, run, z) for z in range(oz + 2, cross)]
        aft = _aft_jets(4, cx)
    else:
        store(ship, era, cx + 3, floor, zc - 1)
        ox, oy, oz = keel_outlet(outlets[0], cx)
        risers = [(ox, oy, z) for z in range(oz + 1, cross)]
        aft = _aft_jets(3, cx)
    reach = halves[cross]
    duct(ship, era, risers + [(x, run, cross) for x in range(cx - reach + 1, cx + reach)]
         + [(x, run, z) for x in aft for z in range(cross + 1, length - 1)], replace=True)
    for x in aft:
        jet(ship, era, x, run, length - 1, "south", replace=True)
    jet(ship, era, cx - reach, run, cross, "west", replace=True)
    jet(ship, era, cx + reach, run, cross, "east", replace=True)
    if steam:
        stack(ship, [c for design, x in mounts for c in smoke_cells(design, x, floor, zc)], deck, courses=4)

    # The after deck: railings, a lantern each side, the stern lantern.
    for x, z in sorted(rim, key=lambda p: (p[1], p[0])):
        if z >= 29 and (x, deck + 1, z) in ship.cells and ship.cells[(x, deck + 1, z)][0] == "skydock:riveted_plating":
            ship.put(x, deck + 2, z, "railing")
    ship.put(cx, deck + 1, length - 2, "hull_lantern")

    # Deck gear aft, clear of the twin's stacks: the cargo hatch in a black coaming, the capstan, and barrels lashed by the bulwarks.
    for x in range(cx - 2, cx + 3):
        for z in range(34, 38):
            if x in (cx - 2, cx + 2) or z in (34, 37):
                ship.put(x, deck + 1, z, "black")
            else:
                ship.put(x, deck + 1, z, "dark_trapdoor", half="bottom")
    ship.put(cx, deck + 1, 31, "log")
    ship.put(cx, deck + 2, 31, "dark_fence")
    for x in (2, 3, 17, 18):
        for z in range(30, 34):
            ship.put(x, deck + 1, z, "barrel", facing="up")
            if z in (31, 32) and x in (2, 18):
                ship.put(x, deck + 2, z, "barrel", facing="up")

    resolve_neighbours(ship)
    return ship


def pirate_leviathan():
    """The Dreadnought pirate and flagship, 29 x 20 x 59: a slab-sided black ironclad. Gunmetal armour runs the waterline and the whole
    citadel, black plating the rest of the hull under a brass gunwale; an armoured ram juts under the dragon figurehead, with a wither
    skull either side of the stem. The citadel stands on the main deck from z 15 to z 42, its sides flush with the hull's, and fires ten
    aether cannons, five a side, through dark ports in the armour, with charge barrels down its middle and lanterns hung over every crew. Two
    great torn gasbags ride in tandem over it on chains, banded in brass, and between them the armoured bridge tower rises from the
    citadel roof with the helm, the telegraph and canopy-glass slits. The raised forecastle carries the lit searchlight and the mooring
    clamp; aft, the sterncastle holds the captain's cabin with the loot chest behind brass stern windows, and the black flag flies over its
    rail. Below, the crew's bunks line the hold, and the aether drive stands in the engine room aft with its controls to the
    bow and the Crystal Rack beside them, its top course rising through the after deck; aether conduits run from its outlets to three
    jets in the transom and two side jets each side of the stern."""
    ship = Ship("pirate_leviathan", "dreadnought", (29, 20, 59), unlock="npc")
    length, cx = 59, 14
    halves = hull_curve(length, 14, 18, 12)
    floor, deck, zc = 1, 8, 44   # the crew's hold y 1-7 under the main deck at y 8; the drive's controls at z 44
    c0, c1, top = 15, 42, deck + 4          # the citadel's rows and its roof

    outlets = engine(ship, "aether_engine_large", cx, floor, zc)
    pirate_hull(ship, halves, cx, {
        0: (4, 4, 54, lambda x, y, z: "black"),
        1: (2, 2, 56, lambda x, y, z: "armour"),
        2: (1, 1, 57, lambda x, y, z: "armour"),
        3: (0, 1, 58, lambda x, y, z: "armour" if z <= 6 else "black"),
        4: (0, 1, 58, lambda x, y, z: "armour" if z <= 6 else "black"),
        5: (0, 1, 58, lambda x, y, z: "porthole" if z % 6 == 3 and 12 <= z <= 40 and abs(x - cx) == halves[z] else "black"),
        6: (0, 1, 58, lambda x, y, z: "black"),
        7: (0, 1, 58, lambda x, y, z: "black"),
        8: (0, 0, 58, lambda x, y, z: "brass"),
    }, lambda x, y, z: "dark" if y in (0, deck) else None)
    deck_plan = {(x, z) for (x, y, z) in ship.cells if y == deck}
    rim = edge_cells(deck_plan)

    # The ram and the stem: an armour ram at the waterline, the dragon under the deck's tip, a wither skull either side of the stem.
    for z in (0, 1):
        ship.put(cx, floor + 1, z, "armour", replace=True)
    ship.put(cx, floor, 1, "armour")
    ship.put(cx, deck - 1, 0, "figurehead", design="dragon")
    for x, facing in ((cx - 2, "west"), (cx + 2, "east")):
        ship.put(x, deck - 2, 1, "skull", facing=facing)

    # The citadel: armour walls three high on the hull's sides and across both ends, a black roof rimmed in brass, five cannons a side in
    # ports in the armour, archways fore and aft, charge barrels down the middle, lanterns hung over the crews.
    guns = (18, 23, 28, 33, 38)
    for z in range(c0, c1 + 1):
        for x in range(cx - halves[z], cx + halves[z] + 1):
            wall = abs(x - cx) == halves[z] or z in (c0, c1)
            for y in range(deck + 1, top):
                if wall:
                    ship.put(x, y, z, "armour")
            ship.put(x, top, z, "brass" if wall else "black")
    for z in guns:
        for x, facing in ((cx - halves[z], "west"), (cx + halves[z], "east")):
            gun(ship, x, deck + 1, z, facing)
            gun_port(ship, x, deck + 1, z, facing)
        for x in (cx - halves[z] + 3, cx + halves[z] - 3):
            ship.put(x, top - 1, z, "lamp", hanging="true")
    for z in (c0, c1):
        for x in (cx - 1, cx, cx + 1):
            for y in (deck + 1, deck + 2):
                ship.remove(x, y, z)
    for z in range(c0 + 3, c1 - 2):
        if z % 5 != 0:
            for x in (cx - 2, cx + 2):
                ship.put(x, deck + 1, z, "barrel")

    # The forecastle (z 1-10): black walls two high on the deck's edge with an archway aft, its deck at y 11 rimmed in brass with railings,
    # the lit searchlight and the clamp on it; a breakwater of armour before the citadel.
    fc = 10
    for x, z in sorted(deck_plan, key=lambda p: (p[1], p[0])):
        if z > fc:
            continue
        for y in (deck + 1, deck + 2):
            if ((x, z) in rim or z == fc) and (x, y, z) not in ship.cells:
                ship.put(x, y, z, "black")
        ship.put(x, deck + 3, z, "brass" if (x, z) in rim or z == fc else "dark")
    for y in (deck + 1, deck + 2):
        for x in (cx - 1, cx, cx + 1):
            ship.remove(x, y, fc)
    fore = {(x, z) for (x, y, z) in ship.cells if y == deck + 3 and z <= fc}
    for x, z in sorted(edge_cells(fore), key=lambda p: (p[1], p[0])):
        ship.put(x, deck + 4, z, "railing")
    ship.put(cx, deck + 4, 3, "searchlight", replace=True, lit="true")
    ship.put(cx + 2, deck + 4, 7, "clamp")
    for k in range(5):
        for x in {cx - 3 - k, cx + 3 + k}:
            ship.put(x, deck + 1, fc + 1 + k // 2, "armour")

    # The bridge tower on the citadel roof (x 10-18, z 26-31): armour corners, black walls with canopy-glass slits, a black roof rimmed in
    # brass with a lantern, the helm and the telegraph at its front, and a ladder up from the citadel.
    t0, t1, s0, s1 = cx - 4, cx + 4, 26, 31
    for x in range(t0, t1 + 1):
        for z in range(s0, s1 + 1):
            wall, corner = x in (t0, t1) or z in (s0, s1), x in (t0, t1) and z in (s0, s1)
            for y in (top + 1, top + 2, top + 3):
                if wall:
                    ship.put(x, y, z, "armour" if corner else "canopy" if y == top + 2 else "black")
            ship.put(x, top + 4, z, "brass" if wall else "black")
    ship.put(cx, top + 1, s0 + 1, "helm")
    ship.put(cx + 1, top + 1, s0 + 1, "telegraph")
    ship.put(cx - 2, top + 3, s0 + 3, "lamp", hanging="true")
    ladder(ship, cx - 3, deck + 1, top, s1 - 1, "north")
    ship.put(cx, top + 5, s0 + 2, "hull_lantern")

    # The two gasbags over the citadel, on chains from its roof and the decks.
    lift = 72
    gasbag(ship, cx, 16.5, 3, 25, 7, 3, lift, hoops=(10, 18), rents=((cx - 7, 17, 18, 9, 13), (cx + 6, 18, 19, 15, 19), (cx - 2, 19, 19, 11, 14)))
    gasbag(ship, cx, 16.5, 32, 51, 7, 3, lift, hoops=(38, 45), rents=((cx + 7, 17, 18, 38, 42), (cx - 6, 18, 19, 44, 47), (cx + 2, 19, 19, 34, 37)))
    rig(ship, [(x, z) for x in (cx - 4, cx + 4) for z in (16, 22, 35, 41)], top + 1)
    rig(ship, [(x, z) for x in (cx - 4, cx + 4) for z in (7,)], deck + 4)
    rig(ship, [(x, z) for x in (cx - 4, cx + 4) for z in (47,)], deck + 1)

    # Below: the crew's bunks and lanterns in the hold, and the ladder from the hold up into the citadel.
    for z in (14, 18, 22, 26):
        for x in (cx - 10, cx + 10):
            ship.put(x, floor, z, "bed", facing="north", part="head")
            ship.put(x, floor, z + 1, "bed", facing="north", part="foot")
    for z in (16, 24, 32):
        ship.put(cx - 6, floor, z, "hull_lantern")
        ship.put(cx + 6, floor, z, "hull_lantern")
    ladder(ship, cx, floor, deck, c0 + 2, "south")

    # The drive: the Crystal Rack by the controls; a conduit aft from the keel outlet to a cross run at z 53 and another at z 55 for the
    # side jets, and three runs on to the transom jets.
    store(ship, "aether", cx + 3, floor, zc - 1)
    ox, oy, oz = keel_outlet(outlets, cx)
    rows = (oz + 2, oz + 4)
    aft = [cx - 3, cx, cx + 3]
    runs = [(ox, oy, z) for z in range(oz + 1, length - 2)] + [(x, oy, length - 3) for x in range(min(aft + [ox]), max(aft) + 1)]
    runs += [(x, oy, z) for x in aft for z in (length - 2,)]
    for r in rows:
        runs += [(x, oy, r) for x in range(cx - halves[r] + 1, cx + halves[r])]
    duct(ship, "aether", runs, replace=True)
    for x in aft:
        jet(ship, "aether", x, oy, length - 1, "south", replace=True)
    for r in rows:
        jet(ship, "aether", cx - halves[r], oy, r, "west", replace=True)
        jet(ship, "aether", cx + halves[r], oy, r, "east", replace=True)

    # The sterncastle (z 52-58): black walls on the deck's edge round the captain's cabin, the loot chest, lanterns and brass stern
    # windows, a door forward, its deck at y 11 with railings, and the black flag on its staff.
    sc = 52
    for x, z in sorted(deck_plan, key=lambda p: (p[1], p[0])):
        if z < sc:
            continue
        for y in (deck + 1, deck + 2):
            if ((x, z) in rim or z == sc) and (x, y, z) not in ship.cells:
                ship.put(x, y, z, "black")
        ship.put(x, deck + 3, z, "brass" if (x, z) in rim or z == sc else "dark")
    for y in (deck + 1, deck + 2):
        ship.remove(cx, y, sc)
    for x in (cx - 4, cx - 2, cx, cx + 2, cx + 4):
        ship.put(x, deck + 2, length - 1, "porthole", replace=True)
    ship.put(cx + 3, deck + 1, 55, "chest", facing="north")
    ship.put(cx - 3, deck + 1, 55, "hull_lantern")
    stern = {(x, z) for (x, y, z) in ship.cells if y == deck + 3 and z >= sc}
    for x, z in sorted(edge_cells(stern), key=lambda p: (p[1], p[0])):
        ship.put(x, deck + 4, z, "railing")
    for y in (deck + 4, deck + 5):
        ship.put(cx, y, 56, "dark_fence", replace=True)
    ship.put(cx, deck + 6, 56, "black_banner")

    # The after deck: a black bulwark from the citadel to the sterncastle, lanterns.
    for x, z in sorted(rim, key=lambda p: (p[1], p[0])):
        if c1 < z < sc and (x, deck + 1, z) not in ship.cells:
            ship.put(x, deck + 1, z, "black")
    for x in (cx - 8, cx + 8):
        ship.put(x, deck + 1, 47, "hull_lantern")

    resolve_neighbours(ship)
    return ship


SHIPS: dict[str, Callable[[], Ship]] = {
    "brig_freighter": brig_freighter,
    "cruiser_freighter": cruiser_freighter,
    "cruiser_freighter_steam": lambda: cruiser_freighter(steam=True),
    "dreadnought_freighter": dreadnought_freighter,
    "gull_courier": gull_courier,
    "lantern_moth": lantern_moth,
    "zephyr_yacht": zephyr_yacht,
    "zephyr_yacht_steam": lambda: zephyr_yacht(steam=True),
    "prospector": prospector,
    "lifeline_tender": lifeline_tender,
    "lifeline_tender_steam": lambda: lifeline_tender(steam=True),
    "horizon_surveyor": horizon_surveyor,
    "horizon_surveyor_steam": lambda: horizon_surveyor(steam=True),
    "nomad_ark": nomad_ark,
    "celestial_liner": celestial_liner,
    "ironclad_monitor": ironclad_monitor,
    "ironclad_monitor_steam": lambda: ironclad_monitor(steam=True),
    "bastion": bastion,
    "bastion_steam": lambda: bastion(steam=True),
    "dragonfly": dragonfly,
    "dragonfly_steam": lambda: dragonfly(steam=True),
    "corsair": corsair,
    "pirate_magpie": pirate_magpie,
    "pirate_black_kestrel": pirate_black_kestrel,
    "pirate_grim_albatross": pirate_grim_albatross,
    "pirate_grim_albatross_steam": lambda: pirate_grim_albatross(steam=True),
    "pirate_leviathan": pirate_leviathan,
}


def main(ids):
    ids = ids or list(SHIPS)
    unknown = [i for i in ids if i not in SHIPS]
    if unknown:
        print("unknown ship: " + ", ".join(unknown))
        sys.exit(2)
    for id in ids:
        ship = SHIPS[id]()
        text = write(ship)
        (PATTERNS / f"{id}.json").write_text(text, encoding="utf-8")
        core = [p for p, c in ship.cells.items() if not c[2]]
        size = [max(p[i] for p in core) - min(p[i] for p in core) + 1 for i in range(3)]
        print(f"{id}: {len(ship.cells)} cells, core {size[0]} x {size[1]} x {size[2]}")


if __name__ == "__main__":
    main(sys.argv[1:])
