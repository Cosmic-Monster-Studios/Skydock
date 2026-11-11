#!/usr/bin/env python3
"""Regenerates the sky harbour structure template (harbour.nbt); standard library only.
Run from the repository root: python3 assets-source/structures/sky_harbour.py

An aether-age air station: a brass-and-white enamel platform hanging under quilted balloons, with
lamp-lined arms, teal bunting and a violet beacon. Template frame (+Z is south; the deck is layer 6,
which a harbour places at y = 232):
  y 0..5           quilted balloon pontoons under a gunmetal plate with brass ribs, lanterns between
  y 6, x z 4..44   the 41 x 41 deck: white enamel (smooth quartz) on a brass (waxed cut copper) grid,
                   sea lanterns at the grid crossings, a brass rim hung with teal and white bunting
  x 16..32 z 4..20 the 17 x 17 landing pad: a teal border ring, an anchor roundel, landing lights;
                   nothing above it to the top of the template
  x 21..27 z 22..28 the tower, walls y 7..22, roof 23; the harbour master stands at its north wall
                   facing the pad, the Repair Gantry inside on the ground floor, the beacon on the roof
  four 3-wide arms off the deck edges, each ending in a harbour Mooring Post, lamps along them
  two Fuel Pumps, a four-bed bunkhouse, and four balloon clusters on tethers at the deck corners
Cells not listed are structure void. The script checks the harbour's rules before it writes."""
import gzip, math, os, struct, sys
from collections import deque

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from cargo_outpost import IntArray, payload  # noqa: E402

OUT = "common/src/main/resources/data/skydock/structure/sky_harbour/harbour.nbt"
SIZE = (49, 32, 49)            # FOOTPRINT 48 = the largest index
UNDERSIDE = 6                  # balloons at y 0..5, deck at y 6 = world 232
DECK = range(4, 45)            # x and z, 41 x 41
PAD_X, PAD_Z = range(16, 33), range(4, 21)      # 17 x 17; its outer ring one block the interior never uses
TOWER_X, TOWER_Z = range(21, 28), range(22, 29)  # walls y 7..22, roof 23, door on the east face
MASTER = (24, 7, 21)           # facing north; PadOffset (0, 0, -9) to the pad top centre (24, 7, 12)
PAD_TOP_CENTRE = (24, 7, 12)
GANTRY = (24, 7, 25)
BEACON = (24, 24, 25)
PUMPS = [(9, 7, 9), (39, 7, 39)]
POSTS = [(24, 7, 0), (24, 7, 48), (0, 7, 24), (48, 7, 24)]
BUNKHOUSE_X, BUNKHOUSE_Z = range(6, 15), range(30, 39)
CLUSTERS = [(7, 7), (41, 7), (7, 41), (41, 41)]   # balloon clusters on tethers, clear of the pad and the beam
# Balloon radius per layer: the top layer is narrower, and only layers at y 30 and up may show a top (no spawning spot).
BALLOON_PROFILE = {23: 1.5, 24: 2.5, 25: 3.5, 26: 3.5, 27: 3.5, 28: 3.5, 29: 3.5, 30: 3.5, 31: 2.5}
PONTOONS = [range(6, 13), range(16, 23), range(26, 33), range(36, 43)]  # z bands, each running x 6..42

DECK_Y, TOP = UNDERSIDE, SIZE[1] - 1
BRASS, ENAMEL, GUNMETAL = "minecraft:waxed_cut_copper", "minecraft:smooth_quartz", "minecraft:polished_deepslate"
TEAL, LAMP, BALLOON = "minecraft:waxed_oxidized_cut_copper", "skydock:brass_lantern", "skydock:harbour_balloon"
FENCE, GLASS = "minecraft:birch_fence", "minecraft:cyan_stained_glass"

# The anchor roundel painted on the pad, north up; rows are dz -5..5, columns dx -4..4.
ANCHOR = [
    "...###...",
    "...#.#...",
    "...###...",
    ".#######.",
    "....#....",
    "....#....",
    "....#....",
    "#...#...#",
    "##..#..##",
    ".##.#.##.",
    "..#####..",
]


def layout():
    """Maps (x, y, z) to (block name, properties dict)."""
    cells = {}

    def put(x, y, z, name, **props):
        cells[(x, y, z)] = (name, props)

    def lamp_post(x, z, y=7):
        put(x, y, z, FENCE)
        put(x, y + 1, z, LAMP)

    # --- Underside: a gunmetal plate with brass ribs, quilted pontoons below it, lanterns between them.
    for x in DECK:
        for z in DECK:
            rim = x in (4, 44) or z in (4, 44)
            rib = x % 8 == 4 or z % 8 == 4
            put(x, 5, z, BRASS if rim or rib else GUNMETAL)
    for band in PONTOONS:
        mid = (band[0] + band[-1]) // 2
        for x in range(6, 43):
            end = min(x - 6, 42 - x)
            for z in band:
                bottom = {0: 0, 1: 0, 2: 1, 3: 3}[abs(z - mid)] + {0: 3, 1: 1}.get(end, 0)
                for y in range(min(bottom, 4), 5):
                    banded = (x - 6) % 6 == 3 and end >= 2
                    keel = z == mid and y == bottom and end >= 1
                    put(x, y, z, BRASS if banded or keel else BALLOON)
    for z in (14, 24, 34):
        for x in range(9, 42, 6):
            put(x, 4, z, "minecraft:lantern", hanging="true", waterlogged="false")
    for x in range(9, 42, 8):
        for z in (5, 43):
            put(x, 4, z, "minecraft:lantern", hanging="true", waterlogged="false")

    # --- Deck: white enamel on a brass grid, sea lanterns at the crossings, a brass rim.
    for x in DECK:
        for z in DECK:
            rim = x in (4, 44) or z in (4, 44)
            if rim:
                name = BRASS
            elif x % 8 == 4 and z % 8 == 4:
                name = "minecraft:sea_lantern"
            elif x % 8 == 4 or z % 8 == 4:
                name = BRASS
            elif (x - 8) % 8 == 0 and (z - 8) % 8 == 0:
                name = TEAL                       # a teal stud at the heart of each enamel panel
            elif abs((x - 8 + 4) % 8 - 4) + abs((z - 8 + 4) % 8 - 4) <= 2:
                name = "minecraft:quartz_bricks"  # a tiled diamond round it
            else:
                name = ENAMEL
            put(x, DECK_Y, z, name)

    # --- The landing pad: teal border ring, white field, teal anchor roundel, landing lights.
    cx, cz = PAD_TOP_CENTRE[0], PAD_TOP_CENTRE[2]
    for x in PAD_X:
        for z in PAD_Z:
            dx, dz = x - cx, z - cz
            if abs(dx) == 8 or abs(dz) == 8:
                name = TEAL
            elif (abs(dx), abs(dz)) in ((0, 7), (7, 0), (5, 5)):
                name = "minecraft:sea_lantern"
            elif abs(dx) <= 4 and abs(dz) <= 5 and ANCHOR[dz + 5][dx + 4] == "#":
                name = "minecraft:cyan_concrete"
            elif 6 <= math.hypot(dx, dz) < 7:
                name = "minecraft:cyan_concrete"
            else:
                name = "minecraft:white_concrete"
            put(x, DECK_Y, z, name)

    # --- Arms: three wide, brass edges, a brass slab truss beneath, lamps, bunting, a post at the tip.
    arms = {
        "north": [(x, z) for x in (23, 24, 25) for z in range(0, 4)],
        "south": [(x, z) for x in (23, 24, 25) for z in range(45, 49)],
        "west": [(x, z) for z in (23, 24, 25) for x in range(0, 4)],
        "east": [(x, z) for z in (23, 24, 25) for x in range(45, 49)],
    }
    for name, xz in arms.items():
        for (x, z) in xz:
            centre = (x == 24) if name in ("north", "south") else (z == 24)
            put(x, DECK_Y, z, ENAMEL if centre else BRASS)
            put(x, 5, z, "minecraft:waxed_cut_copper_slab", type="top", waterlogged="false")
    for (px, _, pz) in POSTS:
        put(px, 7, pz, "skydock:harbour_mooring_post")
    for t in (0, 2):
        for s in (23, 25):
            lamp_post(s, t)            # north arm
            lamp_post(s, 48 - t)       # south arm
            lamp_post(t, s)            # west arm
            lamp_post(48 - t, s)       # east arm

    # --- Bunting: teal and white banners hung from the deck rim and the arm sides.
    def banner(x, z, facing, i):
        colour = "cyan" if i % 2 == 0 else "white"
        put(x, DECK_Y, z, "minecraft:%s_wall_banner" % colour, facing=facing)
    for i, z in enumerate(range(5, 44)):
        if z not in (23, 24, 25):
            banner(3, z, "west", i)
            banner(45, z, "east", i)
    for i, x in enumerate(range(5, 44)):
        if x not in (23, 24, 25):
            banner(x, 3, "north", i)
            banner(x, 45, "south", i)
    for i, t in enumerate(range(0, 4)):
        banner(22, t, "west", i); banner(26, t, "east", i)
        banner(22, 48 - t, "west", i); banner(26, 48 - t, "east", i)
        banner(t, 22, "north", i); banner(t, 26, "south", i)
        banner(48 - t, 22, "north", i); banner(48 - t, 26, "south", i)

    # --- Deck railing: birch rails on the rim with lamp posts, open at the arms and along the pad.
    def opening(x, z):
        if z in (4, 44) and x in (23, 24, 25):
            return True
        if x in (4, 44) and z in (23, 24, 25):
            return True
        return z == 4 and x in PAD_X
    rim = [(x, z) for x in DECK for z in DECK if x in (4, 44) or z in (4, 44)]
    for (x, z) in rim:
        if opening(x, z):
            continue
        along = z if x in (4, 44) else x
        corner = x in (4, 44) and z in (4, 44)
        beside = any(opening(x + dx, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)) if (x + dx, z + dz) in set(rim))
        if corner or beside or along % 6 == 4:
            lamp_post(x, z)
        else:
            put(x, 7, z, FENCE)

    # --- Balloon clusters on brass-chain tethers at the deck corners: the platform hangs under balloons.
    for (bx, bz) in CLUSTERS:
        for (dx, dz) in ((2, 0), (-2, 0), (0, 2), (0, -2)):
            for y in range(7, 24):
                put(bx + dx, y, bz + dz, "minecraft:chain", axis="y", waterlogged="false")
        # A quilted balloon seven wide: rounded beneath, widest from y 25 to the top, a brass band round its waist.
        for y, radius in BALLOON_PROFILE.items():
            for dx in range(-3, 4):
                for dz in range(-3, 4):
                    r = math.hypot(dx, dz)
                    if r > radius:
                        continue
                    put(bx + dx, y, bz + dz, BRASS if y == 27 and r > 2.5 else BALLOON)
        put(bx, 23, bz, BRASS)   # the brass hoop the tethers meet

    # --- Tower: white enamel walls between brass pilasters and bands, teal windows, glowing bulbs.
    for x in TOWER_X:
        for z in TOWER_Z:
            edge = x in (TOWER_X[0], TOWER_X[-1]) or z in (TOWER_Z[0], TOWER_Z[-1])
            corner = x in (TOWER_X[0], TOWER_X[-1]) and z in (TOWER_Z[0], TOWER_Z[-1])
            for y in range(7, 23):
                if not edge:
                    if y in (12, 17):
                        put(x, y, z, "minecraft:birch_planks")
                    continue
                along = x if z in (TOWER_Z[0], TOWER_Z[-1]) else z
                mid = 24 if z in (TOWER_Z[0], TOWER_Z[-1]) else 25
                if corner or y in (12, 17, 22):
                    name = BRASS if corner or y == 22 else "minecraft:chiseled_quartz_block"
                    if not corner and y in (12, 17) and along == mid:
                        put(x, y, z, "minecraft:waxed_copper_bulb", lit="true", powered="false")
                        continue
                elif abs(along - mid) <= 1 and y in (9, 10, 14, 15, 19, 20):
                    name = GLASS
                else:
                    name = ENAMEL
                put(x, y, z, name)
            put(x, 23, z, TEAL if edge else ENAMEL)
            if edge:
                if corner:
                    lamp_post(x, z, y=24)
                else:
                    put(x, 24, z, FENCE)
    # The east door, a brass lintel over it, a planter either side.
    put(27, 7, 25, "minecraft:air"); put(27, 8, 25, "minecraft:air")
    for z in (24, 25, 26):
        put(27, 9, z, BRASS)
    for z in (23, 27):
        put(28, 7, z, "minecraft:potted_flowering_azalea_bush")
    # The ladder up the west wall, through both floors and a roof hatch.
    for y in range(7, 24):
        put(22, y, 25, "minecraft:ladder", facing="east", waterlogged="false")
    put(BEACON[0], BEACON[1], BEACON[2], "skydock:harbour_beacon")
    # Inside: the gantry on the ground floor, a chart room and a lookout above, lamps on every floor.
    put(*GANTRY, "skydock:repair_gantry", facing="east")
    for y in (7, 13, 18):
        for (x, z) in ((23, 23), (26, 23), (23, 27), (26, 27)):
            put(x, y, z, LAMP)
    put(25, 13, 24, "minecraft:cartography_table")
    put(24, 13, 27, "minecraft:barrel", facing="up", open="false")
    put(25, 18, 25, "minecraft:smithing_table")
    # The harbour master at the tower's north wall, facing the pad, under a brass awning between lamps.
    put(*MASTER, "skydock:harbour_master", facing="north")
    lamp_post(22, 21); lamp_post(26, 21)
    for x in (23, 24, 25):
        put(x, 10, 21, "minecraft:waxed_cut_copper_slab", type="bottom", waterlogged="false")
    put(22, 11, 21, "minecraft:cyan_wall_banner", facing="north")
    put(26, 11, 21, "minecraft:cyan_wall_banner", facing="north")

    # --- Fuel Pumps on brass grate islands, an oil drum and a lamp beside each.
    for (px, py, pz), facing, (ox, oz) in zip(PUMPS, ("east", "west"), ((-1, 1), (1, -1))):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                put(px + dx, DECK_Y, pz + dz, "minecraft:waxed_copper_grate")
        put(px, py, pz, "skydock:fuel_pump", facing=facing)
        put(px + ox, py, pz + oz, "minecraft:barrel", facing="up", open="false")
        put(px - ox, py, pz - oz, FENCE)
        put(px - ox, py + 1, pz - oz, LAMP)

    # --- Bunkhouse: white walls, brass corners, a teal copper gable roof, four beds.
    for x in BUNKHOUSE_X:
        for z in BUNKHOUSE_Z:
            edge = x in (BUNKHOUSE_X[0], BUNKHOUSE_X[-1]) or z in (BUNKHOUSE_Z[0], BUNKHOUSE_Z[-1])
            corner = x in (BUNKHOUSE_X[0], BUNKHOUSE_X[-1]) and z in (BUNKHOUSE_Z[0], BUNKHOUSE_Z[-1])
            if not edge:
                put(x, DECK_Y, z, "minecraft:spruce_planks")
                continue
            for y in range(7, 11):
                if corner or y == 10:
                    name = BRASS
                elif y in (8, 9) and ((z in (30, 38) and x in (8, 12)) or (x in (6, 14) and z in (33, 35))):
                    name = GLASS
                else:
                    name = ENAMEL
                put(x, y, z, name)
    put(10, 7, 30, "minecraft:air"); put(10, 8, 30, "minecraft:air")
    for k in range(4):
        y = 11 + k
        for x in range(5, 16):
            put(x, y, 30 + k, TEAL + "_stairs", facing="south", half="bottom", shape="straight", waterlogged="false")
            put(x, y, 38 - k, TEAL + "_stairs", facing="north", half="bottom", shape="straight", waterlogged="false")
        for x in (6, 14):
            for z in range(31 + k, 38 - k):
                put(x, y, z, ENAMEL)
    for x in range(5, 16):
        put(x, 15, 34, TEAL)
    for x in (5, 10, 15):
        put(x, 16, 34, LAMP)
    put(10, 14, 34, "minecraft:lantern", hanging="true", waterlogged="false")
    for z in (32, 35):
        put(7, 7, z, "minecraft:cyan_bed", facing="west", part="head", occupied="false")
        put(8, 7, z, "minecraft:cyan_bed", facing="west", part="foot", occupied="false")
        put(13, 7, z, "minecraft:cyan_bed", facing="east", part="head", occupied="false")
        put(12, 7, z, "minecraft:cyan_bed", facing="east", part="foot", occupied="false")
    put(9, 7, 37, "minecraft:chest", facing="north", type="single", waterlogged="false")
    put(11, 7, 37, "minecraft:crafting_table")
    for (x, z) in ((7, 31), (13, 31), (7, 37), (13, 37)):
        put(x, 7, z, LAMP)

    # --- Cargo stacks and benches round the deck.
    for (x, y, z) in ((34, 7, 22), (35, 7, 22), (34, 7, 23), (34, 8, 22), (14, 7, 22), (14, 7, 23), (14, 8, 22)):
        put(x, y, z, "minecraft:barrel", facing="up", open="false")
    for x in (19, 20):
        put(x, 7, 27, "minecraft:birch_stairs", facing="south", half="bottom", shape="straight", waterlogged="false")
    for x in (28, 29):
        put(x, 7, 21, "minecraft:birch_stairs", facing="north", half="bottom", shape="straight", waterlogged="false")
    connect_fences(cells)
    return cells


def connect_fences(cells):
    """Joins each fence to the fences beside it, as the game would."""
    sides = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
    for (x, y, z), (name, props) in list(cells.items()):
        if name != FENCE:
            continue
        joined = {side: "true" if cells.get((x + dx, y, z + dz), ("",))[0] == FENCE else "false" for side, (dx, dz) in sides.items()}
        cells[(x, y, z)] = (name, dict(joined, waterlogged="false"))


SOURCES = {LAMP: 12, "minecraft:lantern": 15, "minecraft:sea_lantern": 15, "minecraft:glowstone": 15, "skydock:harbour_beacon": 15}


def check(cells):
    """The harbour's rules, as HarbourTemplateTest checks them; returns a list of problems."""
    problems = []
    name = lambda p: cells.get(p, ("minecraft:air",))[0]
    count = lambda n: sum(1 for v in cells.values() if v[0] == n)
    for n, want in (("skydock:harbour_master", 1), ("skydock:harbour_mooring_post", 4), ("skydock:fuel_pump", 2),
                    ("skydock:repair_gantry", 1), ("skydock:harbour_beacon", 1)):
        if count(n) != want:
            problems.append("%s x%d, want %d" % (n, count(n), want))
    heads = sum(1 for n, p in cells.values() if n.endswith("_bed") and p.get("part") == "head")
    if heads != 4:
        problems.append("beds %d" % heads)
    cx, cy, cz = PAD_TOP_CENTRE
    border = name((cx + 8, cy - 1, cz + 8))
    for dx in range(-8, 9):
        for dz in range(-8, 9):
            floor = name((cx + dx, cy - 1, cz + dz))
            ring = abs(dx) == 8 or abs(dz) == 8
            if floor == "minecraft:air" or (ring and floor != border) or (not ring and floor == border):
                problems.append("pad floor %d %d" % (dx, dz))
            for y in range(cy, SIZE[1]):
                if name((cx + dx, y, cz + dz)) != "minecraft:air":
                    problems.append("sky over the pad %d %d %d" % (dx, y, dz))
    light, queue = {}, deque()
    for p, (n, _) in cells.items():
        if n in SOURCES:
            light[p] = SOURCES[n]; queue.append(p)
    while queue:
        p = queue.popleft(); nxt = light[p] - 1
        if nxt <= 0:
            continue
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            q = (p[0] + d[0], p[1] + d[1], p[2] + d[2])
            # The sky above the template is open air in the world, so light spreads up out of it too.
            if not (0 <= q[0] < SIZE[0] and 0 <= q[1] < SIZE[1] + 2 and 0 <= q[2] < SIZE[2]):
                continue
            if not (name(q) == "minecraft:air" or name(q) in SOURCES) or light.get(q, 0) >= nxt:
                continue
            light[q] = nxt; queue.append(q)
    for (x, y, z), (n, _) in cells.items():
        # Cells above the template count as air; no mob spawns on a balloon (HarbourBalloons).
        if n == "minecraft:air" or n in SOURCES or n == "skydock:harbour_balloon":
            continue
        if name((x, y + 1, z)) != "minecraft:air" or name((x, y + 2, z)) != "minecraft:air":
            continue
        if light.get((x, y + 1, z), 0) < 1:
            problems.append("dark spot above %s (%s)" % ((x, y, z), n))
    return problems


def template(cells):
    palette, index, blocks = [], {}, []
    for pos in sorted(cells, key=lambda p: (p[1], p[2], p[0])):
        name, props = cells[pos]
        key = (name, tuple(sorted(props.items())))
        if key not in index:
            index[key] = len(palette)
            entry = {"Name": name}
            if props:
                entry["Properties"] = dict(sorted(props.items()))
            palette.append(entry)
        block = {"pos": list(pos), "state": index[key]}
        if pos == MASTER:
            offset = [PAD_TOP_CENTRE[i] - MASTER[i] for i in range(3)]
            block["nbt"] = {"id": "skydock:cargo_terminal", "PadOffset": IntArray(offset), "Harbour": 1}
        blocks.append(block)
    return {"size": list(SIZE), "entities": [], "blocks": blocks, "palette": palette, "DataVersion": 3955}


if __name__ == "__main__":
    cells = layout()
    problems = check(cells)
    if problems:
        sys.exit("harbour layout breaks its rules:\n  " + "\n  ".join(problems[:40]))
    data = b"\x0a" + struct.pack(">H", 0) + payload(template(cells))[1]
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "wb") as f:
        f.write(gzip.compress(data, mtime=0))
