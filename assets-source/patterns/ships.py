#!/usr/bin/env python3
"""Writes Skydock's ship pattern files; standard library only.
Run from the repository root: python3 assets-source/patterns/ships.py [id ...]

With no ids it writes every ship in SHIPS, in table order; an id that is not in SHIPS stops it before anything is written.
Each ship goes to common/src/main/resources/data/skydock/skydock_patterns/<id>.json, the file the game loads and the tests
read: the committed JSON is the artifact, and this script is how it is made.

Coordinates are box-relative: a ship's box is (W, H, L), and a cell (x, y, z) stands in the dock at
((tier width - W) // 2 + x, y, 3 + z). The bow faces low z, the dock's controller."""
import json
import re
import sys
from collections.abc import Callable
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / "common/src/main/resources"
PATTERNS = RESOURCES / "data/skydock/skydock_patterns"
ENGINES = RESOURCES / "skydock/engines"
TAGS = RESOURCES / "data/skydock/tags/block"

TIERS = {"scout": (32, 20, 32), "brig": (48, 28, 48), "cruiser": (64, 36, 64), "dreadnought": (96, 48, 96)}
FRONT_MARGIN = 3

# Material name -> (block id, default props, decoration flag, solid flag). Solid marks a full cube that fences connect to.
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


def resolve_neighbours(ship):
    """Sets lift cell, brass conduit, duct and timber railing arms from the cells around them."""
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
        elif block == "skydock:timber_railing":
            for side in HORIZONTAL:
                n = at(pos, side)
                cell[1][side] = "true" if n is not None and (n[0] == block or n[0] in SOLID) else "false"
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
    if steam:
        return freighter("cruiser_freighter", "cruiser_freighter_steam", [("steam_engine_medium", -4), ("steam_engine_medium", 4)],
                         aft=4, reach=3, steam_twin_of="skydock:cruiser_freighter")
    return freighter("cruiser_freighter", "cruiser_freighter", [("turbine_engine_large", 0)], aft=3, reach=3)


def dreadnought_freighter():
    return freighter("dreadnought_freighter", "dreadnought_freighter", [("aether_engine_large", 0)], aft=3, reach=3)


SHIPS: dict[str, Callable[[], Ship]] = {
    "brig_freighter": brig_freighter,
    "cruiser_freighter": cruiser_freighter,
    "cruiser_freighter_steam": lambda: cruiser_freighter(steam=True),
    "dreadnought_freighter": dreadnought_freighter,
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
