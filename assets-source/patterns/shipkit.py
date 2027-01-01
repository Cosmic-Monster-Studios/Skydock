"""The shipwright's kit: what every design in designs/ is drawn with; standard library only.

Coordinates are box-relative: a ship's box is (W, H, L), and a cell (x, y, z) stands in the dock at
((tier width - W) // 2 + x, y, 3 + z). The bow faces low z, the dock's controller; port is low x, starboard high x.

A design is a file designs/<id>.py with one function, build(steam=False), that returns the finished Ship; a turbine design's build(steam=True)
returns its steam twin. The kit has these parts, in order: materials, cells and engines (material, Ship, engine, store, write), shapes
(curve, form, Hull, balloon), rooms and fittings (lay, cabin, roof, door, flight, ladder, garden, rails, funnel, bridge), guns and
pirate wear (gun, gun_port, tatter), symmetry and drive (mirror, drive, plumb), and the finish (gas, light, finish) that every
design ends with."""
import json
import math
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / "common/src/main/resources"
PATTERNS = RESOURCES / "data/skydock/skydock_patterns"
ENGINES = RESOURCES / "skydock/engines"
TAGS = RESOURCES / "data/skydock/tags/block"

TIERS = {"scout": (32, 20, 32), "brig": (48, 28, 48), "cruiser": (64, 36, 64), "dreadnought": (96, 48, 96)}
FRONT_MARGIN = 3

# Material name -> (block id, default props, decoration flag, solid flag). Solid marks a full cube that fences and panes connect to; mark a
# vanilla material solid exactly when its faces are sturdy, as vanilla's own fence and pane test reads them. A raw block id passed to put
# is never solid. Plating, running lights and figureheads always author their color or design (a default is matched by no audit).
Palette = {
    "log": ("minecraft:spruce_log", {"axis": "y"}, False, True),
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
    "green": ("skydock:riveted_plating", {"color": "green"}, False, True),
    "porthole": ("skydock:brass_porthole", {}, False, True),
    "canopy": ("skydock:canopy_glass", {}, False, True),
    "skid": ("skydock:landing_skid", {"axis": "z"}, False, False),
    "envelope": ("skydock:aether_envelope", {}, False, True),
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
    "conduit": ("skydock:brass_conduit", {d: "false" for d in ("north", "east", "south", "west", "up", "down")}, True, False),
    "stairs": ("minecraft:spruce_stairs", {"facing": "east", "half": "bottom", "shape": "straight", "waterlogged": "false"}, False, False),
    "flag": ("skydock:signal_flag", {"facing": "south"}, True, False),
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
    "bars": ("minecraft:iron_bars", {"north": "false", "east": "false", "south": "false", "west": "false", "waterlogged": "false"}, False, False),
    "dark_fence": ("minecraft:dark_oak_fence", {"north": "false", "east": "false", "south": "false", "west": "false", "waterlogged": "false"}, False, False),
    "dark_trapdoor": ("minecraft:dark_oak_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false", "waterlogged": "false"}, False, False),
}

WOODS = ("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "bamboo", "crimson", "warped")
_ARMS = {"north": "false", "east": "false", "south": "false", "west": "false", "waterlogged": "false"}
_SMALL = {"dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy", "cornflower",
          "lily_of_the_valley", "torchflower", "azalea", "flowering_azalea", "pink_petals", "fern", "short_grass", "dead_bush"}
_EXACT = {
    "barrel": {"facing": "up", "open": "false"}, "chest": {"facing": "north", "type": "single", "waterlogged": "false"},
    "lantern": {"hanging": "false", "waterlogged": "false"}, "soul_lantern": {"hanging": "false", "waterlogged": "false"},
    "chain": {"axis": "y", "waterlogged": "false"}, "ladder": {"facing": "north", "waterlogged": "false"}, "hopper": {"enabled": "true", "facing": "down"},
    "furnace": {"facing": "north", "lit": "false"}, "blast_furnace": {"facing": "north", "lit": "false"}, "smoker": {"facing": "north", "lit": "false"},
    "composter": {"level": "0"}, "lectern": {"facing": "north", "has_book": "false", "powered": "false"}, "jukebox": {"has_record": "false"},
    "bell": {"attachment": "floor", "facing": "north", "powered": "false"}, "anvil": {"facing": "north"}, "grindstone": {"face": "floor", "facing": "north"},
    "stonecutter": {"facing": "north"}, "loom": {"facing": "north"}, "hay_block": {"axis": "y"}, "bone_block": {"axis": "y"}, "basalt": {"axis": "y"},
    "quartz_pillar": {"axis": "y"}, "purpur_pillar": {"axis": "y"}, "polished_basalt": {"axis": "y"}, "deepslate": {"axis": "y"},
    "lightning_rod": {"facing": "up", "powered": "false", "waterlogged": "false"}, "end_rod": {"facing": "up"}, "jack_o_lantern": {"facing": "north"}, "carved_pumpkin": {"facing": "north"},
    "iron_bars": dict(_ARMS), "glass_pane": dict(_ARMS), "wall_torch": {"facing": "north"}, "flower_pot": {}, "torch": {}, "pink_petals": {"facing": "north", "flower_amount": "4"},
    "brewing_stand": {"has_bottle_0": "false", "has_bottle_1": "false", "has_bottle_2": "false"}, "verdant_froglight": {"axis": "y"}, "ochre_froglight": {"axis": "y"}, "pearlescent_froglight": {"axis": "y"},
    "wither_skeleton_wall_skull": {"facing": "north", "powered": "false"},
}
# Shaped blocks, with no sturdy side for a fence or a pane to join.
_THIN = re.compile("(slab|fence|fence_gate|trapdoor|door|carpet|bed|banner|sign|candle|pane|bars|lantern|button|pressure_plate|rail|torch|skull|head|anvil|_rod|pot|leaves)$")
_THIN_EXACT = {"chain", "cobweb", "ladder", "chest", "ender_chest", "hopper", "lectern", "bell", "grindstone", "stonecutter", "brewing_stand", "enchanting_table", "cake", "lever", "carved_pumpkin", "jack_o_lantern", "melon",
               "pumpkin", "decorated_pot", "vine", "scaffolding", "dirt_path"} | _SMALL


_BLOOMS = {"dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy", "cornflower", "lily_of_the_valley",
           "wither_rose", "torchflower", "sunflower", "lilac", "peony", "rose_bush", "pitcher_plant", "flowering_azalea_leaves", "flowering_azalea", "azalea", "cherry_leaves", "pink_petals", "spore_blossom"}


def decorative(block):
    """Whether a block is in #skydock:decorations: it weighs nothing and never counts as structure, flagged or not."""
    if block.startswith("skydock:"):
        return _path(block) in ("brass_lantern", "canvas_awning", "timber_railing", "signal_flag", "brass_conduit", "speed_pennant", "running_light", "nameplate", "ships_bell", "figurehead")
    path = _path(block)
    return path.endswith(("_banner", "_candle", "_sign", "_pane", "_sapling")) or path in ("candle", "chain", "lantern", "soul_lantern", "flower_pot") or path in _BLOOMS \
        or path.endswith("_carpet") and path != "moss_carpet" or path.endswith("_fence") and path != "nether_brick_fence"


def _path(block):
    return block.split(":", 1)[1]


def _vanilla(path):
    """A vanilla block's (id, default state, whether it is trim a player may leave out)."""
    props = _EXACT.get(path)
    if props is None:
        if path.endswith("_stairs"): props = {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}
        elif path.endswith("_slab"): props = {"type": "bottom", "waterlogged": "false"}
        elif path.endswith("_fence_gate"): props = {"facing": "north", "in_wall": "false", "open": "false", "powered": "false"}
        elif path.endswith("_fence") or path.endswith("_pane"): props = _ARMS
        elif path.endswith("_trapdoor"): props = {"facing": "north", "half": "bottom", "open": "false", "powered": "false", "waterlogged": "false"}
        elif path.endswith("_door"): props = {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}
        elif path.endswith(("_log", "_wood", "_stem", "_hyphae")) or path == "bamboo_block" or path == "stripped_bamboo_block": props = {"axis": "y"}
        elif path.endswith("_leaves"): props = {"distance": "7", "persistent": "true", "waterlogged": "false"}
        elif path.endswith("_bed"): props = {"facing": "north", "occupied": "false", "part": "head"}
        elif path.endswith("_wall_banner"): props = {"facing": "north"}
        elif path.endswith("_banner"): props = {"rotation": "0"}
        elif path.endswith("_wall_hanging_sign") or path.endswith("_wall_sign"): props = {"facing": "north", "waterlogged": "false"}
        elif path.endswith("_hanging_sign"): props = {"attached": "false", "rotation": "0", "waterlogged": "false"}
        elif path.endswith("_sign"): props = {"rotation": "0", "waterlogged": "false"}
        elif path == "candle" or path.endswith("_candle"): props = {"candles": "1", "lit": "true", "waterlogged": "false"}
        elif path.endswith("_button"): props = {"face": "floor", "facing": "north", "powered": "false"}
        elif path.endswith("_pressure_plate"): props = {"powered": "false"} if not path.startswith(("light", "heavy")) else {"power": "0"}
        elif path.endswith("_glazed_terracotta"): props = {"facing": "north"}
        elif path.endswith("_wall"): props = {"up": "true", "north": "none", "east": "none", "south": "none", "west": "none", "waterlogged": "false"}
        else: props = {}
    trim = decorative("minecraft:" + path) and not path.endswith("_fence") and path not in ("chain", "lantern", "soul_lantern") and not path.endswith("_pane") and not path.endswith("_leaves")
    return "minecraft:" + path, dict(props), trim


def material(name):
    """(block id, default state, trim flag) of a palette name, a family's name ("oak", "stripped_oak"; its whole block), a vanilla
    block's plain name ("spruce_stairs") or a full id, with any "[key=value,...]" after it taken over the defaults."""
    given = {}
    if "[" in name:
        name, rest = name.rstrip("]").split("[", 1)
        given = dict(kv.split("=", 1) for kv in rest.split(","))
    if name in FAMILIES and name not in Palette and name not in _STONES:
        whole, _, more = FAMILIES[name][0].rstrip("]").partition("[")
        name, given = whole, {**dict(kv.split("=", 1) for kv in more.split(",") if more), **given}
    if name in Palette:
        block, defaults, trim, _ = Palette[name]
    elif name.startswith("skydock:"):
        block, defaults, trim = name, {}, False
    else:
        block, defaults, trim = _vanilla(name.removeprefix("minecraft:"))
    return block, {**defaults, **given}, trim


# Family -> (full block, stairs, slab): what a curved shape is drawn in. A family without stairs is drawn in whole blocks. The "+"
# families are plating, whole, with the stairs and slabs of the vanilla block nearest its color.
FAMILIES = {w: (f"{w}_planks", f"{w}_stairs", f"{w}_slab") for w in WOODS}
FAMILIES.update({f"stripped_{w}": (f"stripped_{w}_log[axis=z]", f"{w}_stairs", f"{w}_slab") for w in WOODS if w not in ("bamboo", "crimson", "warped")})
FAMILIES.update({
    "glass": ("canopy", "glass_stairs", "glass_slab"),
    "teal+": ("teal", "warped_stairs", "warped_slab"), "black+": ("black", "deepslate_tile_stairs", "deepslate_tile_slab"), "red+": ("red", "mangrove_stairs", "mangrove_slab"),
    "brass+": ("brass", "oak_stairs", "oak_slab"), "yellow+": ("yellow", "bamboo_stairs", "bamboo_slab"), "green+": ("green", "dark_prismarine_stairs", "dark_prismarine_slab"),
    "white+": ("white", "smooth_quartz_stairs", "smooth_quartz_slab"), "armour+": ("armour", "deepslate_tile_stairs", "deepslate_tile_slab"),
    "canvas+": ("white_wool", "quartz_stairs", "quartz_slab"),
    "quartz": ("quartz_block", "quartz_stairs", "quartz_slab"), "smooth_quartz": ("smooth_quartz", "smooth_quartz_stairs", "smooth_quartz_slab"),
    "sandstone": ("smooth_sandstone", "smooth_sandstone_stairs", "smooth_sandstone_slab"), "blackstone": ("polished_blackstone", "polished_blackstone_stairs", "polished_blackstone_slab"),
    "deepslate": ("deepslate_tiles", "deepslate_tile_stairs", "deepslate_tile_slab"), "prismarine": ("dark_prismarine", "dark_prismarine_stairs", "dark_prismarine_slab"),
    "copper": ("waxed_cut_copper", "waxed_cut_copper_stairs", "waxed_cut_copper_slab"),
    "cloud": ("white_wool", "smooth_quartz_stairs", "smooth_quartz_slab"), "andesite": ("polished_andesite", "polished_andesite_stairs", "polished_andesite_slab"),
    "chalk": ("white_concrete", "smooth_quartz_stairs", "smooth_quartz_slab"), "granite": ("polished_granite", "polished_granite_stairs", "polished_granite_slab"),
    "brick": ("bricks", "brick_stairs", "brick_slab"), "tuff": ("polished_tuff", "polished_tuff_stairs", "polished_tuff_slab"),
})


# Families that share their name with another vanilla block: as a material, the name is that block.
_STONES = {"glass", "sandstone", "blackstone", "deepslate", "prismarine", "tuff", "andesite", "granite"}


def family(name):
    """A family's (full, stairs, slab); any other material is itself in whole blocks."""
    return FAMILIES.get(name, (name, None, None))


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
# What no ship may hold: it burns, flows, dries out or changes while a dock builds it, or its fluid cannot leave the ground.
NEVER = {"minecraft:" + n for n in ("water", "lava", "fire", "soul_fire", "campfire", "soul_campfire", "farmland", "cauldron", "water_cauldron", "lava_cauldron",
                                    "powder_snow_cauldron")}

DIRECTIONS = {"north": (0, 0, -1), "east": (1, 0, 0), "south": (0, 0, 1), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "down", "down": "up"}
HORIZONTAL = ("north", "east", "south", "west")
CCW = {"north": "west", "west": "south", "south": "east", "east": "north"}
CW = {b: a for a, b in CCW.items()}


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
    steam medium for each turbine medium, two for each turbine large, Fuel Bunkers for Oil Tanks, and steam pipes and jets run from the
    outlets engine() returns for the engines it actually places. ships.py builds the twin of every design that holds a turbine."""
    return (f"{id}_steam", f"skydock:{id}") if steam else (id, None)


class Ship:
    """A pattern being built: cells keyed (x, y, z), each [block id, props, decoration]."""

    def __init__(self, id, tier, box, unlock=None, steam_twin_of=None):
        self.id, self.tier, self.box, self.unlock, self.steam_twin_of = id, tier, tuple(box), unlock, steam_twin_of
        self.cells = {}

    def put(self, x, y, z, name, replace=False, trim=None, **props):
        """Writes a material (see material()) at a cell; a different block already there raises unless replace. trim=True marks it as
        a decoration the player may leave out (only blocks in #skydock:decorations may be), trim=False as part of the hull."""
        block, state, flagged = material(name)
        if block in NEVER:
            raise ValueError(f"{self.id}: no ship may hold {block}, wanted at {(x, y, z)}")
        flagged = flagged if trim is None else trim
        state.update({k: str(v).lower() for k, v in props.items()})
        key = (x, y, z)
        previous = self.cells.get(key)
        if previous is not None and not replace:
            if previous[0] != block or previous[2] != flagged:
                raise ValueError(f"{self.id}: conflicting blocks at {key}: {previous[0]} and {block}")
            return
        self.cells[key] = [block, state, flagged]

    def set(self, x, y, z, name, trim=None, **props):
        """put() over whatever is there."""
        self.put(x, y, z, name, replace=True, trim=trim, **props)

    def at(self, x, y, z):
        """The block id at a cell, or None."""
        cell = self.cells.get((x, y, z))
        return None if cell is None else cell[0]

    def clear(self, lo, hi):
        """Empties the box between two corners, inclusive."""
        for x in range(lo[0], hi[0] + 1):
            for y in range(lo[1], hi[1] + 1):
                for z in range(lo[2], hi[2] + 1):
                    self.cells.pop((x, y, z), None)

    def remove(self, x, y, z):
        self.cells.pop((x, y, z), None)

    def offset(self):
        width = TIERS[self.tier][0]
        return (width - self.box[0]) // 2, 0, FRONT_MARGIN


def fill(ship, lo, hi, name, replace=False, **props):
    """Fills the solid box between two corners, inclusive."""
    for x in range(lo[0], hi[0] + 1):
        for y in range(lo[1], hi[1] + 1):
            for z in range(lo[2], hi[2] + 1):
                ship.put(x, y, z, name, replace=replace, **props)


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


def edge_cells(plan):
    """The edge of a layer's plan, a set of (x, z): the cells with an empty cell among their eight neighbors, so where the plan widens
    or narrows the edge steps along the wider row and no diagonal gap opens."""
    return {(x, z) for x, z in plan if any((x + dx, z + dz) not in plan for dx in (-1, 0, 1) for dz in (-1, 0, 1))}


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


def _joins(cell, side):
    """Whether a cell's face toward its own `side` is sturdy, so a fence or a pane there joins it."""
    block, props = cell[0], cell[1]
    if block.startswith("skydock:"):
        return block in SOLID or block == "skydock:aether_envelope"
    path = _path(block)
    if path.endswith("_stairs"):
        faces = {props["facing"]} if not props["shape"].startswith("outer") else set()
        if props["shape"] == "inner_left": faces.add(CCW[props["facing"]])
        if props["shape"] == "inner_right": faces.add(CW[props["facing"]])
        return side in faces
    if path.endswith("_slab"):
        return props["type"] == "double"
    return not _THIN.search(path) and path not in _THIN_EXACT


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
                cell[1][side] = "true" if n is not None and (_fence_family(n[0]) == family or _joins(n, OPPOSITE[side])) else "false"
            cell[1]["waterlogged"] = "false"
        elif _pane(block):
            for side in HORIZONTAL:
                n = at(pos, side)
                cell[1][side] = "true" if n is not None and (_pane(n[0]) or _wall(n[0]) or _joins(n, OPPOSITE[side])) else "false"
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


# ---- shapes: smooth outlines drawn in whole blocks, stairs and slabs -----------------------------------------------------
#
# A shape is a test inside(x, y, z) in real coordinates: cell (i, j, k) spans i..i+1, j..j+1, k..k+1, so the middle of a ship W wide is
# x == W / 2. form() draws any such shape with the block, stair or slab that covers each cell best.

def curve(*points):
    """A smooth line through (at, value) points, given in order: it never overshoots a point and runs flat past both ends."""
    xs, ys = [p[0] for p in points], [p[1] for p in points]
    if len(xs) == 1:
        return lambda t: ys[0]
    h = [b - a for a, b in zip(xs, xs[1:])]
    d = [(b - a) / w for a, b, w in zip(ys, ys[1:], h)]
    m = [d[0]]
    for i in range(1, len(d)):
        a, b = d[i - 1], d[i]
        m.append(0 if a * b <= 0 else 3 * (h[i - 1] + h[i]) / ((2 * h[i] + h[i - 1]) / a + (h[i] + 2 * h[i - 1]) / b))
    m.append(d[-1])

    def at(t):
        if t <= xs[0]:
            return ys[0]
        if t >= xs[-1]:
            return ys[-1]
        i = max(j for j in range(len(h)) if xs[j] <= t)
        s = (t - xs[i]) / h[i]
        return ys[i] * (1 + 2 * s) * (1 - s) ** 2 + m[i] * h[i] * s * (1 - s) ** 2 + ys[i + 1] * s * s * (3 - 2 * s) + m[i + 1] * h[i] * s * s * (s - 1)
    return at


def lines(*points):
    """As curve(), in straight lines from point to point."""
    def at(t):
        if t <= points[0][0]:
            return points[0][1]
        for (a, u), (b, v) in zip(points, points[1:]):
            if t <= b:
                return u + (v - u) * (t - a) / (b - a)
        return points[-1][1]
    return at


def _fn(value):
    return value if callable(value) else lambda *_: value


def polygon(*points):
    """A test inside(u, v) for the area bounded by the points, for fins, wings and gables."""
    def inside(u, v):
        odd = False
        for (a, b), (c, d) in zip(points, points[1:] + points[:1]):
            if (b > v) != (d > v) and u < (c - a) * (v - b) / (d - b) + a:
                odd = not odd
        return odd
    return inside


def slab_of(axis, lo, hi, area):
    """The solid lo..hi thick along an axis whose outline across it is area(u, v): x -> area(z, y), y -> area(x, z), z -> area(x, y)."""
    if axis == "x":
        return lambda x, y, z: lo <= x <= hi and area(z, y)
    if axis == "y":
        return lambda x, y, z: lo <= y <= hi and area(x, z)
    return lambda x, y, z: lo <= z <= hi and area(x, y)


_OCTS = [(x, y, z) for y in (0, 1) for z in (0, 1) for x in (0, 1)]
_ON = {"north": lambda x, z: z == 0, "south": lambda x, z: z == 1, "west": lambda x, z: x == 0, "east": lambda x, z: x == 1}


def _stair_mask(facing, half, shape):
    mask = 0
    for i, (x, y, z) in enumerate(_OCTS):
        a, left, right = _ON[facing](x, z), _ON[CCW[facing]](x, z), _ON[CW[facing]](x, z)
        column = {"straight": a, "outer_left": a and left, "outer_right": a and right, "inner_left": a or left, "inner_right": a or right}[shape]
        if (y == 0) == (half == "bottom") or column:
            mask |= 1 << i
    return mask


_STAIR_SHAPES = ("straight", "outer_left", "outer_right", "inner_left", "inner_right")
_STAIR_MASKS = {(f, h, s): _stair_mask(f, h, s) for f in HORIZONTAL for h in ("bottom", "top") for s in _STAIR_SHAPES}
_MASKS = {"full": 255, "bottom": 15, "top": 240, None: 0}
_COVER = 1.15    # leaving part of a shape uncovered counts a little more than covering a little too much


def _resolved(facing, half, at):
    """A stair's shape from the stairs on its sides, as vanilla resolves it (StairBlock.getStairsShape); at(side) gives (facing, half)
    of the stairs there, or None."""
    def can(side):
        return at(side) != (facing, half)

    front, back = at(facing), at(OPPOSITE[facing])
    if front and front[1] == half and front[0] not in (facing, OPPOSITE[facing]) and can(OPPOSITE[front[0]]):
        return "outer_left" if front[0] == CCW[facing] else "outer_right"
    if back and back[1] == half and back[0] not in (facing, OPPOSITE[facing]) and can(back[0]):
        return "inner_left" if back[0] == CCW[facing] else "inner_right"
    return "straight"


class Body:
    """What form() drew: `skin`, the cells of the shape's surface; `ribs`, those of them that only back it on the inside; and `room`, the
    hollow cells inside it."""

    def __init__(self, skin, room, ribs=()):
        self.skin, self.room, self.ribs = skin, room, set(ribs)

    def level(self, y):
        """The (x, z) of the hollow cells at a height."""
        return {(x, z) for x, yy, z in self.room if yy == y}

    def tops(self):
        """The height of the topmost surface cell of each (x, z)."""
        tops = {}
        for x, y, z in self.skin - self.ribs:
            tops[(x, z)] = max(y, tops.get((x, z), y))
        return tops


def _mirrored(choice):
    """A cell's choice in form() as a looking glass shows it: stairs facing east face west."""
    return (OPPOSITE[choice[0]], choice[1]) if isinstance(choice, tuple) and choice[0] in ("east", "west") else choice


def form(ship, inside, lo, hi, paint, hollow=True, keep=None, replace=False, smooth=True, upright=1.0, ribs=0, about=None):
    """Draws the shape inside(x, y, z) within the cells lo..hi, inclusive. `paint` is a family (FAMILIES) or a material, or
    paint(x, y, z) naming one for a cell (None leaves it out); each cell takes the whole block, stairs or slab that fits the shape best.
    hollow leaves the inside empty, closed all round by the surface: whatever lies outside lo..hi, or where keep(x, y, z) is false, is
    worked out as if it were there but not written, so a hull cut at its sheer has no lid and a roof has no ceiling. Cells already taken
    stay as they are unless replace. smooth=False draws in whole blocks only. The surface is one block thick; with ribs=n every n-th row
    is backed on the inside, like a ship's frames. A shape that is alike on both sides of the real middle `about` is drawn alike, block
    for block. Returns the Body."""
    paint_at = paint if callable(paint) else lambda x, y, z: paint
    twin = (lambda p: (round(2 * about) - 1 - p[0], p[1], p[2])) if about is not None else lambda p: p
    frac, chosen = {}, {}
    span = [range(a - 1, b + 2) for a, b in zip(lo, hi)]
    quarter, eighth = (.25, .75), ((.125, .375), (.625, .875))
    for x in span[0]:
        for y in span[1]:
            for z in span[2]:
                hits = [inside(x + quarter[a], y + quarter[b], z + quarter[c]) for a, b, c in _OCTS]
                if not any(hits):
                    continue
                if all(hits):
                    chosen[(x, y, z)] = "full"
                    continue
                frac[(x, y, z)] = [sum(inside(x + u, y + v, z + w) for u in eighth[a] for v in eighth[b] for w in eighth[c]) / 8 for a, b, c in _OCTS]
    names, costs = {}, {}
    for p, f in frac.items():
        name = paint_at(*p)
        names[p] = family(name) if name else (None, None, None)
        costs[p] = lambda mask, f=f: sum((1 - v) if mask >> i & 1 else _COVER * v for i, v in enumerate(f))
        _, stairs, slab = names[p]
        # a side that stands upright is drawn in whole blocks: a stair there only roughens it
        if not smooth or abs(sum(f[4:]) - sum(f[:4])) < upright:
            names[p] = (names[p][0], None, None)
            stairs = slab = None
        options = [(costs[p](255), 0, "full"), (costs[p](0), 1, None)]
        if slab:
            options += [(costs[p](15), 2, "bottom"), (costs[p](240), 2, "top")]
        if stairs:
            options += [(min(costs[p](_STAIR_MASKS[(d, half, s)]) for s in _STAIR_SHAPES), 3 + i, (d, half)) for i, (d, half) in enumerate((d, half) for d in HORIZONTAL for half in ("bottom", "top"))]
        chosen[p] = min(options, key=lambda o: o[:2])[2]

    if about is not None:
        chosen.update({p: _mirrored(chosen[twin(p)]) for p in frac if p[0] > twin(p)[0] and twin(p) in frac})

    def look(p):
        def at(side):
            d = DIRECTIONS[side]
            n = chosen.get((p[0] + d[0], p[1], p[2] + d[2]))
            return n if isinstance(n, tuple) else None
        return at

    def cost(p):
        c = chosen.get(p)
        if p not in frac:
            return 0
        return costs[p](_STAIR_MASKS[(*c, _resolved(*c, look(p)))] if isinstance(c, tuple) else _MASKS[c])

    if smooth:
        edge = sorted((p for p in frac if names[p][1] and (about is None or p[0] <= twin(p)[0])), key=lambda p: (p[1], p[2], p[0]))
        for _ in range(3):
            changed = False
            for p in edge:
                x, y, z = p
                near = [p, (x + 1, y, z), (x - 1, y, z), (x, y, z + 1), (x, y, z - 1)]
                before, best = chosen[p], None
                sides = ("north", "south") if about is not None and twin(p) == p else HORIZONTAL
                for option in [before if before not in (("east", "bottom"), ("east", "top"), ("west", "bottom"), ("west", "top")) or len(sides) == 4 else "full"] \
                        + ["full", None, "bottom", "top"] + [(d, h) for d in sides for h in ("bottom", "top")]:
                    chosen[p] = option
                    if about is not None and twin(p) != p and twin(p) in frac:
                        chosen[twin(p)] = _mirrored(option)
                    total = sum(cost(n) for n in near)
                    if best is None or total < best[0] - 1e-9:
                        best = (total, option)
                chosen[p] = best[1]
                if about is not None and twin(p) != p and twin(p) in frac:
                    chosen[twin(p)] = _mirrored(best[1])
                changed |= best[1] != before
            if not changed:
                break
    chosen = {p: c for p, c in chosen.items() if c is not None}

    def closed(p, side):
        c = chosen.get(p)
        if c is None or c == "full":
            return c is not None
        if not isinstance(c, tuple):
            return side == ("down" if c == "bottom" else "up")
        facing, half = c
        s = _resolved(facing, half, look(p))
        return side == ("down" if half == "bottom" else "up") or side == facing and not s.startswith("outer") or s == "inner_left" and side == CCW[facing] or s == "inner_right" and side == CW[facing]

    def sealed(p):
        """Closed off on every face, so it may be hollow."""
        x, y, z = p
        return chosen[p] == "full" and all(closed((x + d[0], y + d[1], z + d[2]), OPPOSITE[side]) for side, d in DIRECTIONS.items())

    def within(p):
        return all(a <= v <= b for v, a, b in zip(p, lo, hi)) and (keep is None or keep(*p))

    skin, room, backing, frames = set(), set(), [], set()
    for p in sorted(chosen, key=lambda p: (p[1], p[2], p[0])):
        if not within(p):
            continue
        if not hollow or not sealed(p):
            skin.add(p)
        elif any((p[0] + a, p[1] + b, p[2] + c) not in chosen for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1) if abs(a) + abs(b) + abs(c) == 2):
            backing.append(p)
        else:
            room.add(p)
    # Where the surface steps diagonally its blocks meet only edge to edge: back enough of them to hold it together face to face.
    piece = {}

    def root(p):
        while piece[p] != p:
            piece[p] = piece[piece[p]]
            p = piece[p]
        return p

    def join(p):
        piece[p] = p
        for d in DIRECTIONS.values():
            n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if n in piece:
                piece[root(n)] = root(p)

    for p in skin:
        join(p)
    def bridges(p):
        return len({root(n) for n in ((p[0] + d[0], p[1] + d[1], p[2] + d[2]) for d in DIRECTIONS.values()) if n in piece}) > 1

    spare = set(backing)
    for p in sorted(backing, key=lambda p: (not ribs or p[2] % ribs != ribs // 2, p[1], p[2], p[0])):
        pair = {q for q in (p, twin(p)) if q in spare}
        if p in spare and (ribs and p[2] % ribs == ribs // 2 or any(bridges(q) for q in pair)):
            for q in pair:
                join(q)
            skin |= pair
            frames |= pair
            spare -= pair
    room |= spare
    for p in sorted(skin, key=lambda p: (p[1], p[2], p[0])):
        name = paint_at(*p)
        if name is None:
            skin.discard(p)
            continue
        if p in ship.cells and not replace:
            continue
        full, stairs, slab = family(name)
        c = chosen[p]
        if c == "full":
            ship.set(*p, full)
        elif isinstance(c, tuple):
            ship.set(*p, stairs, facing=c[0], half=c[1])
        else:
            ship.set(*p, slab, type=c)
    return Body(skin, room, frames)


class Hull:
    """A boat's hull by its lines, each a number or a curve over real z: beam (half the width at the sheer), keel (the height of its
    bottom, rising toward a raked stem or a drawn-up stern), sheer (the height of its top edge) and section (how round it is: 1 a V, 2
    round, 4 nearly a box). flare widens it above the sheer's height by that share of the beam per hull depth. cx is the real middle,
    W / 2; z0..z1 are the real ends."""

    def __init__(self, cx, z0, z1, beam, keel, sheer, section=2.4, flare=0.0):
        self.cx, self.z0, self.z1 = cx, z0, z1
        self.beam, self.keel, self.sheer, self.section, self.flare = map(_fn, (beam, keel, sheer, section, flare))
        self._half = {}
        self.body = None
        self.ways = set()

    def half(self, y, z):
        """Half the hull's width at a real height and row; under its keel and past its ends, below zero."""
        key = (y, z)
        if key not in self._half:
            self._half[key] = self._width(y, z)
        return self._half[key]

    def _width(self, y, z):
        if not self.z0 <= z <= self.z1:
            return -1
        k, s, b = self.keel(z), self.sheer(z), self.beam(z)
        if y < k:
            return -1
        t = (y - k) / (s - k) if s - k > .01 else 1
        if t >= 1:
            return max(.5, b * (1 + self.flare(z) * (t - 1)))
        p = self.section(z)
        return max(.5, b * (1 - (1 - t) ** p) ** (1 / p))

    def inside(self, x, y, z):
        return abs(x - self.cx) <= self.half(y, z)

    def draw(self, ship, paint, ribs=4, **options):
        """Lays the hull's skin, open at the top, following the sheer to half a block, with a frame inside every `ribs` rows. `paint` as in
        form(). Its Body stays in self.body."""
        top = max(self.sheer(self.z0 + i / 4) for i in range(int((self.z1 - self.z0) * 4) + 1))
        beam = max(self.half(y / 2, self.z0 + i / 2) for i in range(int((self.z1 - self.z0) * 2) + 1) for y in range(int(top * 2) + 6))
        lo = (math.floor(self.cx - beam), 0, math.floor(self.z0))
        hi = (math.ceil(self.cx + beam) - 1, math.ceil(top) + 1, math.ceil(self.z1) - 1)
        self.body = form(ship, self.inside, lo, hi, paint, keep=lambda x, y, z: self.sheer(z + .5) - y >= .25, ribs=ribs, about=self.cx, **options)
        for x, y, z in self.body.skin:
            if self.sheer(z + .5) - y < .75:
                cell = ship.cells.get((x, y, z))
                full, stairs, slab = family(paint(x, y, z) if callable(paint) else paint)
                if cell is not None and slab:
                    ship.set(x, y, z, slab, type="bottom")
        return self.body

    def level(self, y):
        return self.body.level(y)

    def side(self, y, z):
        """The x of the hull's outermost port cell at a height and row; to starboard it is W - 1 - x."""
        return min(x for x, yy, zz in self.body.skin if (yy, zz) == (y, z))

    def rim(self, z0=None, z1=None):
        """The top course of the hull, {(x, z): y}, from row z0 to z1: where a rail, a cap or a lamp stands, at y + 1."""
        tops = self.body.tops()
        return {(x, z): y for (x, z), y in tops.items() if y >= self.sheer(z + .5) - 1.3 and (z0 is None or z >= z0) and (z1 is None or z <= z1)}

    def rail(self, ship, name="railing", z0=None, z1=None, gaps=()):
        """A railing along the hull's top course, on whole blocks only and never a post by itself."""
        free = {(x, y + 1, z) for (x, z), y in self.rim(z0, z1).items()
                if (x, z) not in gaps and (x, z) not in self.ways and (x, y + 1, z) not in ship.cells and not (ship.at(x, y, z) or "_slab").endswith(("_slab", "_stairs"))}
        for x, y, z in sorted(free):
            beside = [(x + 1, y, z), (x - 1, y, z), (x, y, z + 1), (x, y, z - 1)]
            if any(n in free or n in ship.cells and (_fence_family(ship.at(*n)) or _joins(ship.cells[n], "north")) for n in beside):
                ship.put(x, y, z, _name(name, x, y, z))

    def ports(self, ship, y, rows, name="porthole"):
        """Windows in both sides of the hull at height y, in each of `rows` where the side runs straight in whole blocks with open room
        behind it."""
        for z in rows:
            x = self.side(y, z) if any((yy, zz) == (y, z) for _, yy, zz in self.body.skin) else None
            if x is None or (x + 1, y, z) in ship.cells or any((x, y, z + k) not in ship.cells or not _joins(ship.cells[(x, y, z + k)], "west") for k in (-1, 0, 1)):
                continue
            for at in (x, round(2 * self.cx) - 1 - x):
                ship.set(at, y, z, _name(name, at, y, z))

    def ladder(self, ship, z, sides=("port", "starboard"), y0=0):
        """The way aboard from the ground: a rope ladder down the outside of the hull at row z, from its rim to y0, on each of `sides`. The
        row must be one where the hull is narrower than the ship's box by a cell; the rail leaves a gap over it."""
        for side in sides:
            for x, y in [(x, y) for (x, zz), y in self.rim(z, z).items()]:
                port = x < self.cx - .5
                out = x - 1 if port else x + 1
                if (side == "port") != port or (out, z) in self.rim(z, z):
                    continue
                if not 0 <= out < ship.box[0]:
                    raise ValueError(f"{ship.id}: no room for a ladder outside the hull at row {z}; take a row where the hull is narrower")
                if not _joins(ship.cells[(x, y, z)], "west"):
                    ship.set(x, y, z, "stripped_oak_wood")
                for at in range(y0, y + 1):
                    ship.set(out, at, z, "ladder", facing="west" if port else "east")
                self.ways.add((x, z))

    def bulkhead(self, ship, z, y0, y1, name):
        """A wall across the inside of the hull at row z, from y0 to y1."""
        for y in range(y0, y1 + 1):
            lay(ship, {p for p in self.level(y) if p[1] == z}, y, name)

    def floor(self, ship, y, name, where=None):
        """Lays a deck across the inside of the hull at a height, returning its (x, z) cells; where(x, z) keeps part of it open."""
        plan = {p for p in self.level(y) if where is None or where(*p)}
        for x, z in sorted(plan, key=lambda p: (p[1], p[0])):
            if (x, y, z) not in ship.cells:
                ship.put(x, y, z, name(x, z) if callable(name) else name)
        return plan


def blend(*shares):
    """A weathered paint: each (name, share) takes that share of the cells, scattered, the same way every time; the last takes the rest."""
    def paint(x, y, z):
        roll = (x * 73856093 ^ y * 19349663 ^ z * 83492791) % 997 / 997
        for name, share in shares[:-1]:
            if roll < share:
                return name
            roll -= share
        return shares[-1] if isinstance(shares[-1], str) else shares[-1][0]
    return paint


def balloon(ship, cx, cy, z0, z1, r, paint, ry=None, blunt=2.4, nose=.5, full=2.3, hollow=True, profile=None, **options):
    """A gasbag along z about the real axis (cx, cy), from z0 to z1, r wide and ry high at its fattest row, which lies `nose` of the way
    aft. blunt sets its ends: 2 an egg, 3 a sausage; full its cross-section: 2 a circle, 3 nearer a square. profile(t), t from 0 to 1,
    replaces the outline. Returns its Body; gas() puts lift cells in its room."""
    ry = ry or r

    def share(z):
        t = (z - z0) / (z1 - z0)
        if not 0 <= t <= 1:
            return 0
        if profile:
            return profile(t)
        u = (nose - t) / nose if t < nose else (t - nose) / (1 - nose)
        return (1 - u ** blunt) ** (1 / 2)

    seen = {}

    def inside(x, y, z):
        if z not in seen:
            seen[z] = share(z)
        k = seen[z]
        return k > .02 and abs((x - cx) / (r * k)) ** full + abs((y - cy) / (ry * k)) ** full <= 1
    lo = (math.floor(cx - r), max(0, math.floor(cy - ry)), math.floor(z0))
    hi = (math.ceil(cx + r) - 1, math.ceil(cy + ry) - 1, math.ceil(z1) - 1)
    return form(ship, inside, lo, hi, paint, hollow=hollow, about=cx, **options)


def gores(cx, cy, *colours, n=8, turn=0.0):
    """A balloon's paint in lengthwise panels: n round the bag, taking the colors in turn, alike to port and starboard."""
    def paint(x, y, z):
        a = (math.atan2(y + .5 - cy, abs(x + .5 - cx)) / (2 * math.pi) + turn) % 1
        return colours[int(a * n + .5) % n % len(colours)]
    return paint


def hoops(rows, name, paint):
    """A paint with rings of another color at some rows."""
    under = _fn(paint)
    return lambda x, y, z: name if z in rows else under(x, y, z)


# ---- rooms and fittings --------------------------------------------------------------------------------------------------
#
# Wherever a helper takes `name`, a paint name(x, y, z) works too. Fittings raise when a cell is taken, so nothing overlaps unseen.

def _name(name, x, y, z):
    return name(x, y, z) if callable(name) else name


def plan_box(x0, x1, z0, z1, cut=0):
    """The (x, z) cells of a rectangle, its corners cut off by `cut` cells."""
    return {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if min(x - x0, x1 - x) + min(z - z0, z1 - z) >= cut}


def lay(ship, plan, y, name, replace=False, **props):
    """Lays one layer of a material over a plan of (x, z) cells; cells already taken stay unless replace."""
    for x, z in sorted(plan, key=lambda p: (p[1], p[0])):
        if replace or (x, y, z) not in ship.cells:
            what = _name(name, x, y, z)
            if what:
                ship.set(x, y, z, what, **props)


def cabin(ship, x0, x1, z0, z1, y0, y1, wall, post=None, window=None, sill=1, tall=1, every=2, first=2, cut=0):
    """A cabin's walls, x0..x1 by z0..z1 outside, from y0 to y1: `post` at the corners, and `window` from `sill` cells above y0, `tall`
    high, every `every`-th cell along each wall starting `first` cells from its corner. Returns the plan of cells inside."""
    plan = plan_box(x0, x1, z0, z1, cut)
    edge = edge_cells(plan)
    for x, z in sorted(edge, key=lambda p: (p[1], p[0])):
        along = min(z - z0, z1 - z) if x in (x0, x1) else min(x - x0, x1 - x)
        corner = (x in (x0, x1)) + (z in (z0, z1)) != 1
        for y in range(y0, y1 + 1):
            name = post if corner and post else window if window and not corner and along >= first and (along - first) % every == 0 and sill <= y - y0 < sill + tall else wall
            if (x, y, z) not in ship.cells:
                ship.set(x, y, z, _name(name, x, y, z))
    return plan - edge


def roof(ship, x0, x1, z0, z1, y, rise, name, kind="hip", over=0, axis="z", ends=None, hollow=True, **options):
    """A roof whose eaves stand on row y over the walls x0..x1 by z0..z1, `rise` high and `over` cells past them: "gable" (its ridge along
    axis, its end walls filled with `ends`), "hip", "barrel" (round, along axis), "dome" or "flat". Open underneath. Returns the Body."""
    cx, cz, hx, hz = (x0 + x1 + 1) / 2, (z0 + z1 + 1) / 2, (x1 - x0 + 1) / 2 + over, (z1 - z0 + 1) / 2 + over
    level = kind in ("gable", "barrel")

    def height(x, z):
        u, v = abs(x - cx) / hx, abs(z - cz) / hz
        if level:
            u, v = (u, v) if axis == "z" else (v, u)
            return -9 if u > 1 else rise * (1 - u) if kind == "gable" else rise * math.sqrt(1 - u * u)
        if u > 1 or v > 1:
            return -9
        if kind == "hip":
            return min(rise, (1 - u) * hx * rise / min(hx, hz), (1 - v) * hz * rise / min(hx, hz))
        if kind == "dome":
            return -9 if u * u + v * v > 1 else rise * math.sqrt(1 - u * u - v * v)
        return rise
    lo = [math.floor(cx - hx), y, math.floor(cz - hz)]
    hi = [math.ceil(cx + hx) - 1, y + math.ceil(rise), math.ceil(cz + hz) - 1]
    drawn = form(ship, lambda a, b, c: b <= y + height(a, c), lo, hi, name, hollow=hollow, about=(x0 + x1 + 1) / 2, **options)
    if level and ends:
        for a, b, c in sorted(drawn.room):
            if c in (z0, z1) if axis == "z" else a in (x0, x1):
                if (a, b, c) not in ship.cells:
                    ship.set(a, b, c, _name(ends, a, b, c))
    return drawn


def fits(ship, *cells):
    """Whether every cell is empty."""
    return all(c not in ship.cells for c in cells)


def door(ship, x, y, z, facing, wood="spruce", hinge="left", replace=True):
    """A door two high in a wall, cutting it open: facing is the way it was placed, so the panel stands on the side facing away from it."""
    for half, dy in (("lower", 0), ("upper", 1)):
        ship.put(x, y + dy, z, f"{wood}_door", replace=replace, facing=facing, half=half, hinge=hinge)


def bunk(ship, x, y, z, toward, colour="white"):
    """A bed: its foot at (x, y, z), its pillow one cell `toward`."""
    d = DIRECTIONS[toward]
    ship.put(x, y, z, f"{colour}_bed", facing=toward, part="foot")
    ship.put(x + d[0], y, z + d[2], f"{colour}_bed", facing=toward, part="head")


def flight(ship, x, y, z, toward, steps, name="spruce_stairs", wide=1, under=None):
    """A straight stair climbing `toward`: its first step in cell (x, y, z), each next one cell on and one up, `wide` cells to the right
    of the climb. It cuts its own way through any floor, with headroom. `under` fills beneath the steps down to y, or under="soffit" lines
    them with the same stairs upside down, so that the flight hangs free. The top step is level with a floor laid at y + steps - 1, so the
    feet end on y + steps."""
    d, r = DIRECTIONS[toward], DIRECTIONS[CW[toward]]
    for i in range(steps):
        for w in range(wide):
            a, b, c = x + d[0] * i + r[0] * w, y + i, z + d[2] * i + r[2] * w
            for up in range(1, 4):
                if b + up < y + steps + 2:
                    ship.cells.pop((a, b + up, c), None)
            ship.set(a, b, c, name, facing=toward, half="bottom")
            if under == "soffit":
                if i and (a, b - 1, c) not in ship.cells:
                    ship.set(a, b - 1, c, name, facing=OPPOSITE[toward], half="top")
            elif under:
                for down in range(y, b):
                    if (a, down, c) not in ship.cells:
                        ship.set(a, down, c, under)


def ladder(ship, x, y0, y1, z, facing, name="ladder"):
    """A rope ladder from y0 up to y1, cutting through any floor on the way; it hangs on the cells opposite its facing. Its top rung lies
    in the floor it climbs to, so y1 is that floor's height."""
    for y in range(y0, y1 + 1):
        ship.set(x, y, z, name, facing=facing)


def rails(ship, cells, y, name="railing", gaps=()):
    """A railing at height y over each (x, z) that has a deck or a hull cell under it and is free, except the gaps."""
    for x, z in sorted(cells, key=lambda p: (p[1], p[0])):
        if (x, z) not in gaps and (x, y, z) not in ship.cells and (x, y - 1, z) in ship.cells:
            ship.put(x, y, z, _name(name, x, y, z))


def mast(ship, x, y0, z, y1=None, name="fence"):
    """A post from y0 up to y1, or up to whatever hangs over it. Fences, logs, bars and chains all hold a gasbag to its hull."""
    top = y1 if y1 is not None else min([y for (a, y, c) in ship.cells if (a, c) == (x, z) and y > y0], default=y0 + 1) - 1
    for y in range(y0, top + 1):
        ship.put(x, y, z, name)


def garden(ship, plan, y, soil="dirt", rim=None, blooms=()):
    """A garden bed: soil at height y over a plan of (x, z) cells (plan_box(x0, x1, z0, z1), or any set), for the player to till and
    plant, open to the sky or under canopy glass. `rim` edges it where the cells beside it are free: a whole block or a slab, or
    "<wood>_trapdoor", which stands up against the soil's sides. `blooms` are flowers, (x, z, name), growing in some of its cells."""
    plan = set(plan)
    for x, z in sorted(plan, key=lambda p: (p[1], p[0])):
        ship.set(x, y, z, soil)
    for x, z, bloom in blooms:
        ship.put(x, y + 1, z, bloom)
    if not rim:
        return
    for x, z in sorted(plan, key=lambda p: (p[1], p[0])):
        for side in HORIZONTAL:
            d = DIRECTIONS[side]
            a, c = x + d[0], z + d[2]
            if (a, c) not in plan and (a, y, c) not in ship.cells:
                if rim.endswith("_trapdoor"):
                    ship.put(a, y, c, rim, facing=side, half="bottom", open="true")
                else:
                    ship.put(a, y, c, rim)


def fins(ship, cx, cy, rows, reach, name, sides=("top", "port", "starboard"), tip=None):
    """Tail fins on a gasbag whose axis is cell (cx, cy): over the rows of `rows`, each fin runs from the bag out to reach(z) cells from
    the axis. `tip` is the material of its outermost cells."""
    for z in rows:
        far = round(_fn(reach)(z))
        for side in sides:
            dx, dy = {"top": (0, 1), "bottom": (0, -1), "port": (-1, 0), "starboard": (1, 0)}[side]
            for k in range(far, 0, -1):
                cell = (cx + dx * k, cy + dy * k, z)
                if cell in ship.cells:
                    break
                ship.put(*cell, tip if tip and k == far else name)


def funnel(ship, x, y0, y1, z, wall="black", band="brass", lip=True, collar=None):
    """A chimney round one open cell from y0 to y1, banded under its mouth and flared at the top, for an engine's smoke to
    rise through; the shaft and the sky over it are cleared. lip=False leaves its mouth unflared, lip="slim" cuts its corners off too,
    and `collar` is the material of its lowest course. Name `wall` where black plating is not in the ship's livery."""
    for y in range(y0, y1 + 1):
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                ring = max(abs(dx), abs(dz))
                if ring == 1 and abs(dx) + abs(dz) == 1 or ring == 1 and lip != "slim" or lip is True and y == y1 and ring == 2 and abs(dx) + abs(dz) <= 3 and abs(dx) != abs(dz):
                    ship.set(x + dx, y, z + dz, band if y == y1 - 1 else collar if collar and y == y0 else wall)
    for y in range(y0, max(p[1] for p in ship.cells) + 1):
        ship.cells.pop((x, y, z), None)


def bridge(ship, x, y, z, telegraph=1, panel=None, chart=None, seat=False):
    """The helm at (x, y, z) facing aft to its pilot at (x, y, z + 1), who looks to the bow over it; the telegraph `telegraph` cells to its
    side; an instrument panel at `panel` and a chart table at `chart`, each (x, y, z) or (x, y, z, facing)."""
    ship.put(x, y, z, "helm", facing="south")
    if telegraph:
        ship.put(x + telegraph, y, z, "telegraph", facing="south")
    for what, at in (("panel", panel), ("chart_table", chart)):
        if at:
            ship.put(*at[:3], what, facing=at[3] if len(at) > 3 else "south")
    if seat:
        ship.put(x, y, z + 2, "seat", facing="north")


# ---- guns and pirate wear --------------------------------------------------------------------------------------------------

def gun(ship, x, y, z, facing):
    """An aether cannon facing outboard, its gun port and its crew cell behind the breech (with the cell above it) cleared."""
    dx, _, dz = DIRECTIONS[facing]
    ship.set(x, y, z, "cannon", facing=facing)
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
                    ship.set(x + s * ax, y + dy, z + s * az, trim)


def tatter(ship, body, percent=22, above=0, keep=(), rents=()):
    """Tears holes in a drawn skin (a balloon's or a sail's Body, before gas() fills it), the same ones every time: `percent` of its cells
    from height `above` up, and every cell of each rent (x, y0, y1, z0, z1), except on the rows of `keep` (its hoops). A hole that would
    cut a patch loose from the rest is left closed."""
    kept = {p for p in body.skin if p in ship.cells}
    slits = {(x, y, z) for x, y0, y1, r0, r1 in rents for y in range(y0, y1 + 1) for z in range(r0, r1 + 1)}
    torn = [p for p in sorted(kept, key=lambda p: (p[2], p[1], p[0]))
            if p[2] not in keep and (p in slits or p[1] >= above and (p[0] * 73856093 ^ p[1] * 19349663 ^ p[2] * 83492791) % 100 < percent)]
    for p in torn:
        near = [n for n in ((p[0] + d[0], p[1] + d[1], p[2] + d[2]) for d in DIRECTIONS.values()) if n in kept]
        kept.discard(p)
        if len(near) > 1:
            seen, queue = {near[0]}, [near[0]]
            while queue and not all(n in seen for n in near):
                q = queue.pop()
                for d in DIRECTIONS.values():
                    n = (q[0] + d[0], q[1] + d[1], q[2] + d[2])
                    if n in kept and n not in seen:
                        seen.add(n)
                        queue.append(n)
            if not all(n in seen for n in near):
                kept.add(p)
                continue
        ship.remove(*p)
    body.skin = kept


# ---- symmetry and drive ------------------------------------------------------------------------------------------------------

def mirror(ship, keep=True):
    """Copies the port half (low x) to starboard, turning what faces east or west and red running lights to green. Cells already taken to
    starboard stay, unless keep=False. Lay the hull, cabins and fittings first, mirror, then set in what is not the same on both sides."""
    width = ship.box[0]
    swap = {"east": "west", "west": "east"}
    for (x, y, z), (block, props, trim) in list(ship.cells.items()):
        if x * 2 >= width - 1 or "engine" in block and "cell" in props:
            continue
        to = (width - 1 - x, y, z)
        if keep and to in ship.cells:
            continue
        p = dict(props)
        if p.get("facing") in swap:
            p["facing"] = swap[p["facing"]]
        if p.get("hinge") in ("left", "right"):
            p["hinge"] = "right" if p["hinge"] == "left" else "left"
        if block.endswith("chest") and p.get("type") in ("left", "right"):
            p["type"] = "right" if p["type"] == "left" else "left"
        if "rotation" in p:
            p["rotation"] = str((16 - int(p["rotation"])) % 16)
        if block == "skydock:running_light" and p["color"] == "red":
            p["color"] = "green"
        if "east" in p and "west" in p:
            p["east"], p["west"] = p["west"], p["east"]
        ship.cells[to] = [block, p, trim]


def drive(ship, design, x, y, z):
    """engine(), clearing whatever hull or floor stands in its box first; returns its outlets."""
    for pos, _, _ in engine_cells(design, x, y, z):
        ship.cells.pop(pos, None)
    return engine(ship, design, x, y, z)


def plumb(ship, era, outlets, jets, through=(), avoid=(), inside=None, dear=()):
    """Runs the era's ducts from the outlets to every jet, by the cheapest way: `jets` are (x, y, z, blows) already placed or not (they are
    placed here). A duct takes empty cells, and cells of the materials and families in `through` (a floor, a hull's "mangrove"), never those in `avoid`;
    `inside` limits it to a set of cells (a Hull's room), and cells in `dear` cost six times as much, for the ways the crew walks.
    Returns the duct's cells."""
    import heapq
    through = {material(n)[0] for t in through for n in family(t) if n}
    avoid, dear = set(avoid), set(dear)
    goals = []
    for x, y, z, blows in jets:
        ship.set(x, y, z, ERA_BLOCKS[era][2], facing=blows)
        d = DIRECTIONS[OPPOSITE[blows]]
        goals.append((x + d[0], y + d[1], z + d[2]))
    duct_id = ERA_BLOCKS[era][1]
    box = [(min(p[i] for p in ship.cells), max(p[i] for p in ship.cells)) for i in range(3)]

    def price(p):
        if p in avoid or any(not a <= v <= b for v, (a, b) in zip(p, box)):
            return None
        block = ship.at(*p)
        if block == duct_id:
            return 0
        if block is not None:
            return 1.5 if block in through else None
        if inside is not None and p not in inside and p not in goals:
            return None
        return 6 if p in dear else 1

    laid = set()

    def way(starts, ends):
        """The cells of the cheapest way from a start to the first of the ends it reaches."""
        dist, back, heap = {o: 0 for o in starts}, {}, [(0, o, None) for o in starts]
        heapq.heapify(heap)
        while heap:
            c, p, came = heapq.heappop(heap)
            if c > dist.get(p, 1e9):
                continue
            if p in ends and p not in starts and (p in laid or ship.at(*p) in (None, duct_id) or ship.at(*p) in through) or p in ends and p in laid:
                path = [p]
                while p in back:
                    p = back[p]
                    path.append(p)
                return path
            for side, d in DIRECTIONS.items():
                n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
                step = price(n)
                if step is None:
                    continue
                turn = .05 if came is not None and came != side else 0
                if c + step + turn < dist.get(n, 1e9):
                    dist[n], back[n] = c + step + turn, p
                    heapq.heappush(heap, (c + step + turn, n, side))
        raise ValueError(f"{ship.id}: no way for the {era} ducts from {sorted(starts)[:4]} to {sorted(ends)[:6]}")

    pending = list(goals)
    while pending:
        laid |= set(way(list(outlets) + sorted(laid), set(pending)))
        pending = [g for g in pending if g not in laid]
    # an engine that no jet's way began from joins the ducts too, so that all its thrust reaches the jets
    left = set(outlets)
    while left:
        group, more = set(), [left.pop()]
        while more:
            p = more.pop()
            group.add(p)
            near = {(p[0] + d[0], p[1] + d[1], p[2] + d[2]) for d in DIRECTIONS.values()} & left
            left -= near
            more += near
        if not any((p[0] + d[0], p[1] + d[1], p[2] + d[2]) in laid - set(outlets) for p in group for d in DIRECTIONS.values()):
            laid |= set(way(sorted(group), laid - set(outlets)))
    laid -= set(outlets)
    for p in laid:
        ship.set(*p, duct_id, **{d: "false" for d in DIRECTIONS})
    return laid


# ---- the finish ----------------------------------------------------------------------------------------------------------

_MASS = json.loads((RESOURCES / "data/skydock/skydock_mass/default.json").read_text())


def stats(ship):
    """The ship's mass and lift in kg, its structural blocks and its lift sources, as the dock counts them."""
    mass = lift = structural = sources = 0
    for block, props, trim in ship.cells.values():
        if trim or decorative(block):
            continue
        mass += _MASS["blocks"].get(block, _MASS["default_mass"])
        up = _MASS["lift"].get(block, _MASS["lift_per_cell"] if block == "skydock:lift_cell" else 0)
        lift += up
        sources += up > 0
        if not ("engine" in block and "cell" in props or block in {c for c, _, _, _ in ERA_BLOCKS.values()}):
            structural += 1
    return {"mass": mass, "lift": lift, "structural": structural, "sources": sources}


def gas(ship, room, ratio=3.0, name="lift", spare=0):
    """Puts lift cells in the hollow of a gasbag or a bilge, `room` a set of cells or a list of them (one share each, evenly), from its top
    down, each against its skin or the next, until the ship lifts `ratio` times its mass plus `spare` kg, and at least what the dock asks
    for its size. Returns how many."""
    rooms = [set(r) for r in room] if isinstance(room, (list, tuple)) else [set(room)]
    order = []
    for cells in rooms:
        free = [c for c in cells if c not in ship.cells]
        if not free:
            raise ValueError(f"{ship.id}: no room for gas")
        mid = [sum(c[i] for c in free) / len(free) for i in range(3)]
        width = [max(c[i] for c in free) - min(c[i] for c in free) + 1 for i in range(3)]
        order.append(sorted(free, key=lambda c: (-c[1], round(max(abs(c[i] - mid[i]) / width[i] for i in (0, 2)), 3), c)))
    placed, s = 0, stats(ship)
    block = material(name)[0]
    weight, up = _MASS["blocks"].get(block, _MASS["default_mass"]), _MASS["lift"].get(block, _MASS["lift_per_cell"])
    for i in range(max(map(len, order))):
        for cells in order:
            if i >= len(cells):
                continue
            if s["lift"] >= ratio * s["mass"] + spare and s["sources"] * 128 >= s["structural"] + 40:
                return placed
            ship.put(*cells[i], name)
            placed += 1
            s = {"mass": s["mass"] + weight, "lift": s["lift"] + up, "structural": s["structural"] + 1, "sources": s["sources"] + 1}
    if s["lift"] < ratio * s["mass"] + spare:
        print(f"{ship.id}: the gasbags are full at {s['lift'] / s['mass']:.1f} times the mass")
    return placed


# What lamplight does not pass, and what a monster could stand on.
def _opaque(cell):
    block = cell[0]
    if block.startswith("skydock:"):
        return _path(block) in ("riveted_plating", "aether_envelope", "armour_plate", "ballast")
    path = _path(block)
    return _joins(cell, "north") and not path.endswith(("_stairs", "_slab", "glass", "_leaves", "_wall")) and "glass" not in path


def _sturdy(cell):
    """Whether a cell's top is a floor."""
    block, props = cell[0], cell[1]
    if _path(block).endswith("_stairs"):
        return props["half"] == "top"
    if _path(block).endswith("_slab"):
        return props["type"] != "bottom"
    if block.startswith("skydock:"):
        return _path(block) in ("riveted_plating", "lift_cell", "aether_envelope", "armour_plate", "brass_porthole", "canopy_glass", "fuel_bunker", "ballast")
    return _joins(cell, "up")


_GLOW = {"skydock:brass_lantern": 12, "minecraft:lantern": 15, "minecraft:glowstone": 15, "minecraft:sea_lantern": 15, "minecraft:shroomlight": 15, "minecraft:jack_o_lantern": 15,
         "minecraft:soul_lantern": 10, "minecraft:end_rod": 14, "minecraft:torch": 14, "minecraft:wall_torch": 14, "minecraft:ochre_froglight": 15, "minecraft:verdant_froglight": 15, "minecraft:pearlescent_froglight": 15}


def _seals(cell, side):
    """Whether a stair's or a slab's face toward `side` is whole, so no light passes it."""
    if cell is None or "glass" in cell[0]:
        return False
    props = cell[1]
    if cell[0].endswith("_slab"):
        return props["type"] == "double" or side == {"bottom": "down", "top": "up"}[props["type"]]
    if cell[0].endswith("_stairs"):
        shape = props.get("shape", "straight")
        return side == {"bottom": "down", "top": "up"}[props["half"]] or side == props["facing"] and not shape.startswith("outer") \
            or side == CCW[props["facing"]] and shape == "inner_left" or side == CW[props["facing"]] and shape == "inner_right"
    return False


def _reach(ship, source, level):
    """The cells a lamp of `level` at `source` lights."""
    best, queue = {source: level}, [source]
    for p in queue:
        here = best[p] - 1
        if here <= 0:
            continue
        own = ship.cells.get(p)
        for side, d in DIRECTIONS.items():
            n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            if best.get(n, 0) >= here:
                continue
            cell = ship.cells.get(n)
            if cell is not None and _opaque(cell) or _seals(own, side) or _seals(cell, OPPOSITE[side]):
                continue
            best[n] = here
            queue.append(n)
    return set(best)


def _lit(ship):
    """The cells the hull's own lamps (not its decorations) light."""
    lit = set()
    for p, (block, props, trim) in ship.cells.items():
        if not trim and block in _GLOW:
            lit |= _reach(ship, p, _GLOW[block])
    return lit


def _covered(ship):
    """The feet cells of every floor under cover."""
    roofs = {}
    for (x, y, z), cell in ship.cells.items():
        path = _path(cell[0])
        if _opaque(cell) or path.endswith(("_stairs", "_slab")) and "glass" not in path or path == "lift_cell":
            roofs[(x, z)] = max(y, roofs.get((x, z), y))
    return [(x, y + 1, z) for (x, y, z), cell in ship.cells.items()
            if _sturdy(cell) and (x, y + 1, z) not in ship.cells and (x, y + 2, z) not in ship.cells and roofs.get((x, z), -1) > y + 2]


def dark_floors(ship):
    """The floors under cover that no lamp of the hull itself (not a decoration) reaches."""
    lit = _lit(ship)
    return sorted((p for p in _covered(ship) if p not in lit), key=lambda p: (p[1], p[2], p[0]))


def light(ship, avoid=(), hang="lamp", stand="hull_lantern"):
    """Lights every floor under cover that is still dark: a lantern hung from a ceiling three or more over the floor, else one standing
    in a corner, out of the way. Set the lamps you want seen first; this fills in the rest. Returns the cells it used."""
    avoid, used = set(avoid), []
    dark = dark_floors(ship)
    while dark:
        want = set(dark)
        x, y, z = dark[0]
        near, best = _reach(ship, (x, y, z), 8), None
        for c in near:
            if c in ship.cells or c in avoid or max(abs(c[0] - x), abs(c[2] - z)) > 6:
                continue
            up, down = ship.cells.get((c[0], c[1] + 1, c[2])), ship.cells.get((c[0], c[1] - 1, c[2]))
            solid = [ship.cells.get((c[0] + d[0], c[1], c[2] + d[2])) for d in (DIRECTIONS[s] for s in HORIZONTAL)]
            closed = [s is not None and _opaque(s) for s in solid]
            corner = (closed[0] or closed[2]) and (closed[1] or closed[3])
            strait = closed[0] and closed[2] or closed[1] and closed[3]
            floor = any(not ship.cells.get((c[0], c[1] - k, c[2]), (0, 0, True))[2] for k in range(3, 10))
            if up is not None and (_opaque(up) or up[0] == "skydock:lift_cell") and down is None and floor and all((c[0], c[1] - k, c[2]) not in ship.cells for k in (1, 2)):
                kind, rank = hang, 0
            elif down is not None and _sturdy(down) and (c[0], c[1] + 1, c[2]) not in ship.cells:
                kind, rank = stand, 1 if corner and not strait else 3 if strait else 2
            else:
                continue
            gain = len(_reach(ship, c, 12) & want)
            score = (gain == 0, rank - min(gain, 60) / 40, c)
            if best is None or score < best[0]:
                best = (score, c, kind)
        if best is None:
            best = (None, dark[0], stand)
        c, kind = best[1], best[2]
        ship.put(*c, kind, **({"hanging": "true"} if kind == hang else {}))
        used.append(c)
        lit = _reach(ship, c, _GLOW.get(ship.at(*c), 12)) | {c}
        dark = [p for p in dark if p not in lit]
    return used


def leaf_distances(ship):
    """Sets each leaf's distance from the nearest log, as vanilla would, so none changes on a neighbor update."""
    logs = [p for p, c in ship.cells.items() if _path(c[0]).endswith(("_log", "_wood", "_stem", "_hyphae"))]
    best = {p: 0 for p in logs}
    queue = list(logs)
    for p in queue:
        if best[p] >= 6:
            continue
        for d in DIRECTIONS.values():
            n = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            cell = ship.cells.get(n)
            if cell is not None and _path(cell[0]).endswith("_leaves") and n not in best:
                best[n] = best[p] + 1
                queue.append(n)
    for p, cell in ship.cells.items():
        if _path(cell[0]).endswith("_leaves"):
            cell[1]["distance"] = str(best.get(p, 7))


def arm_gates(ship):
    """Sets each fence's arm toward a fence gate beside it, after resolve_neighbours: true when the gate stands in the fence line."""
    for (x, y, z), cell in ship.cells.items():
        if _fence_family(cell[0]) is None:
            continue
        for side in HORIZONTAL:
            d = DIRECTIONS[side]
            n = ship.cells.get((x + d[0], y, z + d[2]))
            if n is not None and n[0].endswith("_fence_gate"):
                along = n[1]["facing"] in ("east", "west")
                cell[1][side] = "true" if along == (side in ("north", "south")) else "false"


def _stairs(cell):
    return cell is not None and cell[0].endswith("_stairs")


def stair_shapes(ship):
    """Sets each stair's shape from the stairs in front of and behind it, as vanilla resolves it, so a neighbor update never reshapes it
    while the dock builds the ship."""
    for (x, y, z), cell in ship.cells.items():
        if not _stairs(cell):
            continue

        def at(side):
            d = DIRECTIONS[side]
            n = ship.cells.get((x + d[0], y, z + d[2]))
            return (n[1]["facing"], n[1]["half"]) if _stairs(n) else None
        cell[1]["shape"] = _resolved(cell[1]["facing"], cell[1]["half"], at)


def finish(ship):
    """The last call of every design: shapes the stairs, sets the leaves and joins fences, panes, ducts and conduits. Returns the ship."""
    stair_shapes(ship)
    leaf_distances(ship)
    resolve_neighbours(ship)
    arm_gates(ship)
    return ship
