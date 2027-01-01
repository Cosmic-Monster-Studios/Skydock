"""The Atlas Freighter: a broad brown and cream hull that carries the heavens. Amidships four pylons rise from her sides like the fingers of a
hand and close round a celestial globe, midnight blue, the constellations drawn on it in gold and in stars that burn at night. It is her
gasbag. Three gilt rings stand round it: the horizon, which is a gallery to walk on, the meridian, and the tilted path of the sun, with the
sun itself high over the bow and the moon low over the after deck. Atlas stands on her stem in white marble, with a small globe on his neck.
Across the stern the captain's windows look out on a balcony, under a band of night sky and a stepped crest with her name.

The main deck lies open to the sky before and behind the globe: the cargo decks, each with a derrick, and flower beds at the pylons' feet.
Under the globe a round well goes down through the ship, a compass rose on its floor and a pendulum over the rose; wide stairs lead from both
cargo decks to the gallery round it, and two more from there to the floor. Round it lies the warehouse, a hold and a gallery with barrels
along the sides, a gate with boarding ramps on either side, and the workshop aft. The crew sleep forward on the gallery's level; their mess
and galley are over them in the forecastle, and the wheelhouse on top. Aft are the engine hall, the captain's cabin in the stern, and the
terraced gardens that climb over it to the poop. A winding stair in the after starboard pylon leads up to the horizon gallery. From there a
door opens into the globe itself, on a platform among the stars, and a way through each pylon leads out to a lookout with a flagstaff."""
from shipkit import *

W, H, L = 35, 46, 72                                  # the box; the hull's own length, from her stem at row 0
AHEAD, ABAFT = 5, 2                                   # how far Atlas stands before the stem, and the balcony abaft the stern
CX, MID = 17.5, 17                                    # the ship's middle, and its middle column
CY, CZ, R = 28, 36, 12.5                              # the globe: its middle cell's height and row, and its radius
HOLD, TWEEN, DECK, CASTLE, BRIDGE = 0, 5, 10, 14, 16  # the floors
LAMPS = (15, 24)                                      # the heights of the lamps inside the pylons
SPAN = 12                                             # how far the pylons stand from the globe's axis, abeam and along
BREAK, BERTHS, ENGINES = 13, 20, 50                   # the forecastle's after wall, and the two bulkheads below
STEPS, POOP = 58, 64                                  # the first row of the terraces, and of the poop deck over them
WELL = 6.4                                            # the radius of the rotunda's well
CREAM, WOOD, DARK, GILT = "smooth_sandstone", "spruce_planks", "dark_oak_planks", "stripped_oak_wood"
LINE, BRIGHT, WARM = "yellow_wool", "sea_lantern", "glowstone"             # a constellation's lines, its bright stars and its others
RING, TILT, STARS = 16.4, 24, 90                      # the rings' radius, the lean of the sun's path, and how many places single stars may take

# The hull's lines over its rows: the top of its sides at the forecastle, the waist and the stern; the gilt rail; the gilt line over the dark bottom.
FORE, WAIST = curve((0, 15.9), (14, 15.9)), curve((14, 12.4), (22, 11.9), (50, 11.9), (57, 12.2))
AFT = curve((57, 12.2), (61, 13.7), (64, 15.9), (72, 15.9))
RAIL = curve((0, 13.4), (7, 12.4), (15, 11.4), (56, 11.4), (64, 12.4), (72, 14.2))
BOOT = 1
FRAMES = (14, 19, 30, 42, 53, 58)                     # the rows of the timbers in her sides


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 2 * MID - x


def off(x, z):
    """How far a column stands from the globe's axis."""
    return math.hypot(x - MID, z - CZ)


def whole(value):
    """The nearest whole number, halves up."""
    return math.floor(value + .5)


def shell():
    """A hollow ball five cells across, by cells from its middle; three cells inside it hold its six sides together."""
    ball = [(a, b, c) for a in range(-2, 3) for b in range(-2, 3) for c in range(-2, 3)]
    return [p for p in ball if 4 <= sum(q * q for q in p) <= 6] + [(1, 1, 1), (1, 1, -1), (-1, -1, -1)]


def corners(ship, part):
    """Sets a part drawn for the forward port corner at all four corners of the globe."""
    swap = ({"east": "west", "west": "east"}, {"north": "south", "south": "north"})
    for (x, y, z), (block, props, trim) in part.cells.items():
        for across in (False, True):
            for along in (False, True):
                p = dict(props)
                for turn, names in zip((across, along), swap):
                    if turn and p.get("facing") in names:
                        p["facing"] = names[p["facing"]]
                ship.cells[(2 * MID - x if across else x, y, 2 * CZ - z if along else z)] = [block, p, trim]


def guard(ship, y):
    """A railing on the floor at height y wherever it ends at an open drop; the pylons' brackets outside the hull are left out."""
    floor = [(x, z) for (x, b, z) in ship.cells if b == y and 4 < x < W - 5
             and (x, y + 1, z) not in ship.cells and ship.at(x, y, z).endswith(("planks", "log"))]
    drop = {(x, z) for x in range(W) for z in range(L) if all((x, b, z) not in ship.cells for b in (y - 1, y, y + 1, y + 2))}
    for x, z in floor:
        if any(p in drop for p in ((x - 1, z), (x + 1, z), (x, z - 1), (x, z + 1))):
            ship.put(x, y + 1, z, "railing")


def telescope(ship, x, y, z, facing):
    """A telescope on its stand."""
    ship.put(x, y, z, "dark_oak_fence")
    ship.put(x, y + 1, z, "lightning_rod", facing=facing)


def lay_out(ship, y, z, x0, names, facing="south"):
    """A row of things on a floor from column x0 to starboard, all facing one way; an empty name leaves a gap."""
    turned = {"barrel", "chest", "furnace", "blast_furnace", "smoker", "stonecutter", "grindstone", "loom", "anvil"}
    for x, name in enumerate(names.split(","), x0):
        if name:
            ship.put(x, y, z, name, **({"facing": facing} if name in turned else {}))


def next_to(p):
    """The six cells that share a face with one, by side."""
    return {side: (p[0] + a, p[1] + b, p[2] + c) for side, (a, b, c) in DIRECTIONS.items()}


def unload(ship, spare):
    """Leaves out what nobody would ever see or miss: of the blocks `spare`, all that the ship holds together without, and the timber and plating
    shut in on all six sides."""
    for p in spare:
        ship.remove(*p)
    piece = {}                                        # each block's piece, named by one of its blocks
    for start in ship.cells:
        if start not in piece:
            piece[start], group = start, [start]
            for p in group:
                for n in next_to(p).values():
                    if n in ship.cells and n not in piece:
                        piece[n] = start
                        group.append(n)
    for most in (3, 2):                               # the blocks that join three pieces come back first, then those that join two
        for p in sorted(spare):
            joined = {piece[n] for n in next_to(p).values() if n in piece}
            if p not in ship.cells and len(joined) >= most:
                ship.set(*p, "blue")
                piece[p] = p
                piece.update({n: p for n, old in piece.items() if old in joined})
    solid = ("_planks", "_wood", "_log", "_sandstone", "_plating")

    def covers(p, side):
        """Whether the block at p hides what lies on that side of it."""
        if p not in ship.cells:
            return False
        name, props = ship.at(*p), ship.cells[p][1]
        if name.endswith((*solid, "dirt", "moss_block", "bookshelf", "barrel")):
            return True
        flat = {"bottom": "down", "top": "up"}.get(props.get("half") or props.get("type"))
        return side == flat or name.endswith("_stairs") and side == props["facing"]
    for p in sorted(ship.cells):
        if ship.at(*p).endswith(solid) and all(covers(n, OPPOSITE[side]) for side, n in next_to(p).items()):
            ship.remove(*p)


def build(steam=False):
    ship = Ship("dreadnought_hauler", "dreadnought", (W, H, AHEAD + L + ABAFT))
    hull = lay_hull(ship)
    body = globe(ship)
    rings(ship)
    pylons(ship)
    rotunda(ship, hull)
    forecastle(ship, hull)
    wheelhouse(ship)
    stern(ship, hull)
    captains_cabin(ship, hull)
    rudders(ship, hull)
    terraces(ship, hull)
    engine_hall(ship, hull)
    warehouse(ship, hull)
    berths(ship, hull)
    gates(ship, hull)
    cargo_decks(ship, hull)
    planetarium(ship)
    winding_stair(ship)
    lookouts(ship)
    pylon_gardens(ship)
    sun_and_moon(ship)
    atlas(ship, hull)
    for y in (TWEEN, DECK, DECK + 1, DECK + 2, DECK + 3, CASTLE):
        guard(ship, y)
    finery(ship, hull)
    for x, y, z in body.room | body.ribs:             # the gas, in the crown of the globe
        if y > CY + 8 or y == CY + 8 and off(x, z) < 3.7:
            ship.set(x, y, z, "lift")
    unload(ship, [p for p in body.ribs if p[1] <= CY + 8])
    light(ship)
    ship.cells = {(x, y, z + AHEAD): cell for (x, y, z), cell in ship.cells.items()}     # drawn from her stem, set back to make room for Atlas
    return finish(ship)


# ---- the outside ---------------------------------------------------------------------------------------------------------------------

def sheer(z):
    return FORE(z) if z < BREAK + 1 else WAIST(z) if z < 57 else AFT(z)


def lay_hull(ship):
    """A round, full-bodied hull with a flat floor, which is the floor of the hold, a raised forecastle and a stern that climbs."""
    hull = Hull(CX, 0, L, sheer=sheer,
                beam=curve((0, .9), (1.5, 3.4), (4, 6.2), (8, 9), (13, 11.4), (19, 13), (24, 13.5),
                           (50, 13.5), (58, 13.1), (64, 11.9), (69, 10), (72, 8.2)),
                keel=curve((0, 11), (1.5, 8), (4, 4.8), (8, 1.9), (12, .5), (16, 0), (60, 0), (64, 1.5), (68, 4.4), (70, 6.4), (72, 9)),
                section=curve((0, 2), (8, 2.5), (16, 3.2), (24, 4.2), (52, 4.2), (62, 3), (72, 2.3)))

    def planking(x, y, z):
        top, rail, out = math.floor(sheer(z + .5) - .5), math.floor(RAIL(z + .5)), abs(x - MID)
        if z < 14 and out < 5 and y < top:            # the stem: a dark band between gilt edges, from the keel to the rail
            return "stripped_oak" if out == 4 else "dark_oak"
        if y >= top or y == rail:
            return "stripped_oak"
        if y > rail:
            return "spruce"
        if y > rail - 5:
            return "dark_oak_log" if z in FRAMES else CREAM
        if y == rail - 5 or y < BOOT or z in FRAMES and y > BOOT:
            return "dark_oak"
        return "stripped_oak" if y == BOOT else "spruce"
    hull.draw(ship, planking, ribs=0, upright=1.7)
    for p in hull.body.skin:
        if ship.at(*p) == "minecraft:stripped_oak_log":
            ship.set(*p, GILT)

    def gallery(x, z):
        """The floor over the hold: whole under the berths and round the well, and along both sides of the hatches before and behind it, with a
        cell on either side of the wide stairs' feet."""
        a, b = abs(x - MID), abs(z - CZ)
        return 4 < z <= BERTHS or BERTHS < z < ENGINES and off(x, z) > WELL and (b < 10 or a > 8 or (a, b) == (2, 10))
    hull.floor(ship, DECK, WOOD, lambda x, z: off(x, z) > WELL)
    hull.floor(ship, TWEEN, WOOD, gallery)
    hull.floor(ship, CASTLE, WOOD, lambda x, z: z <= BREAK or z >= POOP)
    hull.ports(ship, TWEEN + 2, (7, 11, 16, 28, 32, 40, 44, 55, 59))
    hull.ports(ship, HOLD + 3, (15, 18, 21, 28, 31, 34, 38, 41, 44, 51, 54, 57))
    return hull


# The constellations, each on one side of the globe, by its stars and the lines between them. A star is (cells to the right of that side's middle,
# cells over the horizon, whether it is a bright one), as one sees it from outside.
SKY = [
    # the Big Dipper
    ("starboard", [(-8, 6, 1), (-5, 8, 0), (-2, 7, 0), (1, 7, 0), (2, 4, 0), (7, 5, 1), (7, 9, 1)],
     [(0, 1), (1, 2), (2, 3), (3, 4), (4, 5), (5, 6), (6, 3)]),
    # the Scorpion
    ("starboard", [(7, -3, 0), (8, -5, 0), (7, -8, 0), (4, -5, 1), (3, -7, 0), (0, -9, 0), (-3, -9, 0), (-6, -8, 0), (-6, -5, 1)],
     [(0, 3), (1, 3), (2, 3), (3, 4), (4, 5), (5, 6), (6, 7), (7, 8)]),
    # the Queen
    ("port", [(-8, 9, 0), (-4, 5, 1), (0, 8, 0), (4, 4, 1), (8, 7, 0)], [(0, 1), (1, 2), (2, 3), (3, 4)]),
    # the Swan
    ("port", [(0, -2, 1), (0, -5, 0), (0, -10, 1), (-6, -6, 0), (-3, -5, 0), (3, -5, 0), (6, -6, 0)],
     [(0, 1), (1, 2), (3, 4), (4, 1), (1, 5), (5, 6)]),
    # the Southern Cross and the Dog; over them, behind the sun, the sky is plain
    ("ahead", [(-5, -2, 1), (-5, -8, 1), (-7, -4, 0), (-3, -4, 0)], [(0, 1), (2, 3)]),
    ("ahead", [(3, -3, 1), (5, -5, 0), (7, -8, 0), (4, -9, 0), (8, -5, 0)], [(0, 1), (1, 2), (2, 3), (1, 4)]),
    # the Kite and the Crown
    ("astern", [(-5, 9, 0), (-8, 6, 0), (-2, 6, 0), (-5, 2, 1)], [(0, 1), (0, 2), (1, 3), (2, 3)]),
    ("astern", [(3, 8, 0), (3, 5, 0), (5, 3, 1), (7, 3, 0), (9, 5, 0), (8, 8, 0)], [(0, 1), (1, 2), (2, 3), (3, 4), (4, 5)]),
    # the Sickle and the Triangle
    ("astern", [(-4, -2, 0), (-7, -2, 0), (-8, -4, 0), (-6, -6, 0), (-6, -9, 1)], [(0, 1), (1, 2), (2, 3), (3, 4)]),
    ("astern", [(4, -3, 1), (8, -5, 0), (5, -8, 0)], [(0, 1), (1, 2), (2, 0)]),
]


def globe(ship):
    """The globe, midnight blue, with the constellations and single stars between them set in the skin."""
    def ball(x, y, z):
        return (x - CX) ** 2 + (y - CY - .5) ** 2 + (z - CZ - .5) ** 2 <= R * R
    body = form(ship, ball, (MID - 12, CY - 12, CZ - 12), (MID + 12, CY + 12, CZ + 12), "blue", about=CX)
    sides = {"ahead": lambda u, v, d: (MID - u, CY + v, CZ - d), "astern": lambda u, v, d: (MID + u, CY + v, CZ + d),
             "starboard": lambda u, v, d: (MID + d, CY + v, CZ - u), "port": lambda u, v, d: (MID - d, CY + v, CZ + u)}
    for p in body.skin:                               # the row behind the horizon ring, a gilt line round the sky as one sees it from inside
        if p[1] == CY:
            ship.set(*p, GILT)
    drawn = set()

    def mark(side, u, v, name):
        cell = next(p for p in (sides[side](u, v, d) for d in range(13, -1, -1)) if p in body.skin)
        ship.set(*cell, name)
        drawn.add(cell)

    for side, stars, links in SKY:
        for a, b in links:
            (u, v), (du, dv) = stars[a][:2], (stars[b][0] - stars[a][0], stars[b][1] - stars[a][1])
            steps = max(abs(du), abs(dv))
            for k in range(1, steps):
                mark(side, u + whole(du * k / steps), v + whole(dv * k / steps), LINE)
        for u, v, bright in stars:
            mark(side, u, v, BRIGHT if bright else WARM)
    # the lodestars at the poles, each with its rays
    for x, y, z in body.skin:
        a, b = sorted((abs(x - MID), abs(z - CZ)))
        if abs(y - CY) == 12 and (a == 0 or a == b < 2):
            ship.set(x, y, z, LINE if a == 0 < b else WARM if b else BRIGHT)
            drawn.add((x, y, z))
    # single stars, spread evenly wherever no figure stands near
    for k in range(STARS):
        up, turn = 1 - (2 * k + 1) / STARS, k * math.pi * (3 - math.sqrt(5))
        flat = math.sqrt(1 - up * up)
        spot = (MID + R * flat * math.cos(turn), CY + R * up, CZ + R * flat * math.sin(turn))
        cell = min(body.skin, key=lambda p: (math.dist(p, spot), p))
        if all(math.dist(cell, p) > 2.5 for p in drawn):
            ship.set(*cell, BRIGHT if k % 5 < 2 else WARM)
            drawn.add(cell)
    return body


def meridian(ship):
    """The great gilt ring that stands upright round the globe, fore and aft."""
    def inside(x, y, z):
        return abs(x - CX) <= .5 and abs(math.hypot(y - CY - .5, z - CZ - .5) - RING) <= .5
    form(ship, inside, (MID, 11, CZ - 18), (MID, 45, CZ + 18), "stripped_oak", hollow=False, about=CX)


def path_of_the_sun(ship):
    """The slanting gilt ring, high over the bow and low astern, in half steps: its port half from the bow aft, and the like to starboard."""
    slope, last = math.tan(math.radians(TILT)), None
    for k in range(2001):
        turn = math.pi * (k / 2000 + .5)
        x, z = math.floor(CX + RING * math.cos(turn)), math.floor(CZ + .5 - RING * math.cos(math.radians(TILT)) * math.sin(turn))
        corner = [] if last is None or x == last[0] or z == last[1] else [(x, last[1])]
        for a, c in corner + [(x, z)]:
            top = whole(2 * (CY + .75 - (c - CZ) * slope))                  # in half blocks
            for half in (top - 1, top - 2) if top % 2 else (top - 1,):      # where the ring steps down a whole block it is a slab thicker
                for at in both(a):
                    if (at, half // 2, c) not in ship.cells:
                        ship.put(at, half // 2, c, "oak_slab", type="top" if half % 2 else "bottom")
        last = x, z


def rings(ship):
    """The horizon ring with a round lookout and a flagstaff at each pylon, the meridian, and the sun's path."""
    plan = {(x, z) for x in range(W) for z in range(L) if off(x, z) < 15.6 or min(math.hypot(abs(x - MID) - SPAN, abs(z - CZ) - SPAN), 9) < 4.3}
    rim = edge_cells(plan)
    for x, z in plan:
        if (x, CY, z) not in ship.cells and off(x, z) > 12:
            ship.put(x, CY, z, GILT if (x, z) in rim else DARK)
    for x, z in rim:
        near = min(abs(x - MID), abs(z - CZ))
        if off(x, z) > 14.5 and near == 4 or near == 15:
            ship.put(x, CY + 1, z, "hull_lantern")
    for x in both(MID - SPAN - 2):
        for z, facing in ((CZ - SPAN - 3, "north"), (CZ + SPAN + 3, "south")):
            ship.put(x, CY + 1, z, "dark_oak_fence")
            ship.put(x, CY + 2, z, "flag", facing=facing)
            ship.put(x + (1 if x < MID else -1), CY + 1, z, "seat", facing=facing)
    rails(ship, rim, CY + 1)
    meridian(ship)
    path_of_the_sun(ship)


def pylons(ship):
    """Four pylons: a bracket on the ship's side with a lift jet under it, a hollow shaft with slit windows and gilt bands, and above the horizon
    ring a finger that bends over the globe and rests its gilt tip on it. Cream gussets with a gilt edge sweep from the shafts down to the rail."""
    part = Ship("part", "dreadnought", (W, H, L))
    x0, z0 = MID - SPAN, CZ - SPAN
    out = curve((3.4, 1.4), (4.6, 3.8), (6, 5), (7.5, 5.4), (9, 5.1), (11, 4.1), (13.5, 3.2), (17, 2.6), (20, 2.5))

    def shaft(x, y, z):
        a = out(y) if x < x0 + .5 else 2.5
        return y >= 3.5 and (abs(x - x0 - .5) / a) ** 2.8 + (abs(z - z0 - .5) / 2.5) ** 2.8 <= 1

    def wood(x, y, z):
        if y in (7, DECK + 1, 19):                    # the bands
            return GILT
        if x != x0 and z != z0:
            return "dark_oak"
        slit = 13 <= y <= 17 or 21 <= y <= 26
        return "glass_pane" if slit and max(abs(x - x0), abs(z - z0)) == 2 and not (x == x0 and y in LAMPS) else GILT
    upright = form(part, shaft, (0, 3, z0 - 3), (x0 + 3, CY, z0 + 3), wood, keep=lambda x, y, z: y > DECK or x < 5)
    way = curve((0, math.hypot(SPAN, SPAN)), (3, 16.8), (6, 15.5), (8.5, 12.8), (10.6, 9))
    thick = curve((0, 2.4), (5, 1.9), (10.6, 1.1))

    def finger(x, y, z):
        h = y - CY - .5
        if not 0 <= h <= 10.7:
            return False
        a, b, s = CX - x, CZ + .5 - z, math.sqrt(.5)
        slope = (way(h + .1) - way(h - .1)) / .2
        return (((a + b) * s - way(h)) / math.sqrt(1 + slope * slope)) ** 2 + ((a - b) * s) ** 2 <= thick(h) ** 2
    bent = form(part, finger, (0, CY + 1, CZ - 18), (MID, CY + 11, CZ),
                lambda x, y, z: "stripped_oak" if y > CY + 8 else GILT if abs((x - x0) - (z - z0)) < 2 else "dark_oak")
    for start, sign in ((z0 - 2, -1), (z0 + 3, 1)):
        def web(x, y, z):
            u = (z - start) * sign
            return 0 <= u <= 8 and y <= 12.2 + 9 * (1 - u / 8) ** 2.2

        def canvas(x, y, z):
            edge = not web(x + .5, y + 1.6, z + .5) or not web(x + .5, y + .5, z + .5 + 1.1 * sign)
            return "stripped_oak" if edge else CREAM
        form(part, web, (4, DECK + 2, min(start, start + 8 * sign)), (4, 22, max(start, start + 8 * sign) - 1), canvas, hollow=False)
    corners(ship, part)
    for x in both(x0):                                # each shaft and its finger are one hollow
        for z in (z0, 2 * CZ - z0):
            ship.clear((x - 1, CY, z - 1), (x + 1, CY + 1, z + 1))
    for x, y, z in [*upright.room, *bent.room]:       # and the sun's path does not run through them
        for at in both(x) if y > DECK else ():
            for c in (z, 2 * CZ - z):
                ship.remove(at, y, c)


# ---- the rooms -----------------------------------------------------------------------------------------------------------------------

def rose(x, z):
    """The compass rose on the rotunda's floor."""
    a, b, d = x - MID, z - CZ, off(x, z)
    u, v = min(abs(a), abs(b)), max(abs(a), abs(b))
    if d > 5.5:
        return GILT
    if v == 0:
        return BRIGHT
    if u * 3 <= 5.6 - v:
        return "smooth_quartz" if a * b >= 0 else "blue"
    if v - u < 1 and d < 5:
        return LINE
    return DARK


def rotunda(ship, hull):
    """The well under the globe: the rose on the hold's floor, a gallery, eight posts, and the wide stairs down from the cargo decks."""
    for x in range(MID - 6, MID + 7):
        for z in range(CZ - 6, CZ + 7):
            if off(x, z) <= WELL:
                ship.set(x, HOLD, z, rose(x, z))
    for a, b in ((3, 6), (6, 3)):
        for x in both(MID - a):
            for z in (CZ - b, CZ + b):
                for y in range(HOLD + 1, DECK):
                    if y != TWEEN:
                        ship.set(x, y, z, "stripped_dark_oak_log")
    flight(ship, MID - 1, TWEEN + 1, 27, "north", 5, wide=3, under="soffit")
    flight(ship, MID + 1, TWEEN + 1, 45, "south", 5, wide=3, under="soffit")
    for a, b in ((0, 8), (6, 6), (8, 0)):
        for x in both(MID - a):
            for z in {CZ - b, CZ + b}:
                for y in (TWEEN - 1, DECK - 1):
                    if (x, y, z) not in ship.cells and (x, y + 1, z) in ship.cells:
                        ship.put(x, y, z, "lamp", hanging="true")
    for x in both(12):
        for z in (23, 47):
            for y in range(TWEEN + 1, DECK):
                ship.put(x, y, z, "chain" if y > TWEEN + 1 else "lamp", **({} if y > TWEEN + 1 else {"hanging": "true"}))
    low = min(y for x, y, z in ship.cells if (x, z) == (MID, CZ) and y > DECK)
    for y in range(4, low):
        ship.set(MID, y, CZ, "chain")
    ship.set(MID, 3, CZ, "brass")
    ship.set(MID, 2, CZ, "lightning_rod", facing="down")


def inside(hull, y, z):
    """The first free column inside the hull's port side."""
    return min(x for x, zz in hull.level(y) if zz == z)


def forecastle(ship, hull):
    """The mess under the forecastle deck, with the galley in the bow, and along its after wall the stair down to the berths."""
    up = DECK + 1
    hull.bulkhead(ship, BREAK, up, CASTLE - 1, lambda x, y, z: "stripped_oak_log" if abs(x - MID) in (3, 7, 11) else CREAM if y > up else WOOD)
    for x in both(MID - 5):
        for k in (-1, 0, 1):
            ship.set(x + k, up + 1, BREAK, "glass_pane")
    door(ship, MID, up, BREAK, "north", "dark_oak")
    for x in both(7):
        flight(ship, x if x < MID else x - 1, up, BREAK + 4, "north", 4, wide=2, under=WOOD)
    # the galley: the range under its hood at the very back of the bow, a counter and the stores on either hand
    lay_out(ship, up, 2, 15, "smoker,furnace,crafting_table,furnace,smoker", "south")
    for x in range(14, 21):
        ship.put(x, CASTLE - 1, 2, "dark_oak_stairs", facing="north", half="top")
    for x, side in ((12, "east"), (22, "west")):
        inner = 1 if x < MID else -1
        for y in (up, up + 1):
            ship.put(x, y, 4, "barrel", facing=side)
        ship.put(x + inner, up, 3, "barrel", facing="south")
        ship.put(x + 2 * inner, up, 3, "dark_oak_slab", type="top")
        ship.put(x + 2 * inner, CASTLE - 1, 4, "lamp", hanging="true")
    ship.put(14, up + 1, 3, "candle", candles=2)
    ship.put(20, up + 1, 3, "flower_pot")
    # two long tables with benches, and between them a rug from the galley to the door
    for at in both(12):
        for z in range(6, 10):
            ship.put(at, up, z, "dark_oak_slab", type="top")
            ship.put(at - 1, up, z, "spruce_stairs", facing="west")
            ship.put(at + 1, up, z, "spruce_stairs", facing="east")
        ship.put(at, up + 1, 7, "candle", candles=3)
        ship.put(at, up + 1, 9, "flower_pot")
        for z in (8, 11):
            ship.put(at, CASTLE - 1, z, "lamp", hanging="true")
    # the stair to the berths behind its railing, and over against it a settle under the window with a bookcase beside it
    flight(ship, 20, TWEEN + 1, 12, "east", 5, under="soffit")
    rails(ship, [(20, 12), (20, 11), (21, 11), (22, 11), (23, 11)], up)
    for x in range(10, 14):
        ship.put(x, up, 12, "spruce_stairs", facing="south")
    for y in (up, up + 1):
        ship.put(9, y, 12, "bookshelf")
    for x in range(MID - 2, MID + 3):
        for z in range(5, 13):
            ship.put(x, up, z, "yellow_carpet" if abs(x - MID) == 2 or z == 5 else "blue_carpet")


def wheelhouse(ship):
    """The wheelhouse on the forecastle, glazed all round between gilt posts, a navy band under the windows, two steps over the deck. Its floor is
    the ceiling of the mess, where a wheel of lamps hangs from it."""
    up = BRIDGE + 1
    plan = plan_box(12, 22, 4, 10, cut=2)
    edge = edge_cells(plan)
    for y in (CASTLE + 1, BRIDGE):
        lay(ship, plan if y == BRIDGE else edge, y, WOOD if y == BRIDGE else CREAM)
    for x, z in plan - edge:                          # the mess is open up to this floor, and the wheel hangs in the opening
        ship.remove(x, CASTLE, z)
    for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
        ship.put(MID + dx, CASTLE + 1, 7 + dz, "dark_oak_fence")
        if dx or dz:
            ship.put(MID + dx, CASTLE, 7 + dz, "lamp", hanging="true")
    for x, z in edge:
        ship.set(x, BRIDGE, z, "blue")
        post = (x, z) in {(a, b) for a in both(14) for b in (4, 10)} | {(a, b) for a in both(12) for b in (6, 8)}
        for y in range(up, up + 3):
            ship.put(x, y, z, "stripped_oak_log" if post else "glass_pane" if y < up + 2 or z < 6 else GILT)

    def crown(x, y, z):
        return (abs(x - CX) / 6.4) ** 2.4 + (abs(z - 7.5) / 4.5) ** 2.4 + (max(0, y - up - 3) / 3.2) ** 2 <= 1
    form(ship, crown, (10, up + 3, 2), (24, up + 6, 13), lambda x, y, z: "oak" if y == up + 3 else "dark_oak", about=CX)
    ship.put(MID, min(y for y in range(up + 3, up + 8) if (MID, y, 8) in ship.cells) - 1, 8, "lamp", hanging="true")
    door(ship, MID, up, 10, "north", "dark_oak")
    flight(ship, MID - 1, CASTLE + 1, 12, "north", 2, wide=3, under=WOOD)
    bridge(ship, MID, up, 6, telegraph=1)
    for x in (15, 16):
        ship.put(x, up, 5, DARK)
        ship.put(x, up, 6, "panel")
    ship.put(20, up, 6, "chart_table", facing="west")
    ship.put(20, up, 8, "seat", facing="west")
    ship.put(14, up, 8, "seat", facing="north")
    # the log on its stand, the locker for the signal flags, a runner from the door to the helm
    ship.put(15, up, 9, "lectern", facing="south")
    ship.put(19, up, 9, "barrel", facing="up")
    ship.put(19, up + 1, 9, "candle", candles=3)
    for x in range(16, 19):
        for z in (8, 9):
            ship.put(x, up, z, "blue_carpet")


def stern(ship, hull):
    """The stern: the captain's windows, a balcony with a telescope at each end, a band of night sky, and a crest with her name."""
    up = DECK + 1
    for x in range(MID - 8, MID + 9):
        out = abs(x - MID)
        post = out in (2, 5, 8)
        for y in (up, up + 1):
            ship.set(x, y, 71, "stripped_oak_log" if post else "glass")
        if post or out < 2:
            ship.set(x, up + 2, 71, "stripped_oak_log" if post else "brass")
        else:
            ship.set(x, up + 2, 71, "dark_oak_stairs", facing="north", half="top")
        # a frieze of night sky over the windows, a cornice, and the crest with her name
        ship.set(x, up + 3, 71, WARM if post and out > 2 else "blue")
        ship.set(x, up + 4, 72, "oak_slab", type="top")
        for y, wide in ((up + 5, 5), (up + 6, 3), (up + 7, 1)):
            if out <= wide:
                ship.set(x, y, 71, "blue" if out < wide else GILT)
        # the balcony on its brackets
        ship.set(x, DECK, 71, GILT)
        ship.set(x, DECK, 72, DARK)
        if out < 8:
            ship.set(x, DECK, 73, GILT)
            ship.set(x, DECK - 1, 72, "dark_oak_stairs", facing="north", half="top")
        ship.put(x, up, 73 if out < 8 else 72, "railing")
    door(ship, MID, up, 71, "south", "dark_oak")
    for x in both(MID - 7):
        telescope(ship, x, up, 72, "south")
        ship.put(x + (1 if x < MID else -1), up, 72, "seat", facing="south")
    for x in both(MID - 8):                           # the stern lanterns
        ship.set(x, up + 5, 71, "brass")
        ship.set(x, up + 6, 71, WARM)
        ship.set(x, up + 7, 71, "oak_slab")


def captains_cabin(ship, hull):
    """The captain's cabin under the poop, a skylight in its ceiling: a bed to port, a table for six to starboard, and at the stern windows a desk
    and a globe on its stand. Between them a carpet runs from the garden's door to the balcony's. Among the books on either side is the door to a
    closet under the terraces."""
    up = DECK + 1
    hull.bulkhead(ship, POOP - 2, up, CASTLE - 2, lambda x, y, z: None if 6 <= abs(x - MID) <= 10 else CREAM)      # the bookcases close the gaps
    door(ship, MID, up, POOP - 2, "south", "dark_oak")
    for x in range(MID - 3, MID + 4):
        for z in range(65, 70):
            ship.set(x, CASTLE, z, GILT if abs(x - MID) == 3 or z in (65, 69) else "glass")
    # a wall of books and cupboards, and over it a cornice before the earth of the upper terrace
    for y in (up, up + 1):
        lay_out(ship, y, POOP - 1, 7, "barrel,bookshelf,bookshelf,,bookshelf")
        lay_out(ship, y, POOP - 1, 23, "bookshelf,,bookshelf,bookshelf,barrel")
    for x in both(12):
        ship.put(x, up, POOP - 1, "chest", facing="south")
    # the closets behind it, each with a row of barrels, and panels before the earth over them, hinged at the ceiling
    for x in both(10):
        door(ship, x, up, POOP - 1, "south", "spruce")
    for x in range(7, 12):
        for at in both(x):
            ship.put(at, up, POOP - 3, "barrel", facing="south")
            if x == 7:
                ship.put(at, up + 1, POOP - 2, "lamp", hanging="true")
            else:
                ship.put(at, up + 1, POOP - 2, "dark_trapdoor", facing="south", half="top", open="true")
    for k in range(7, 13):
        for x in both(k):
            ship.put(x, up + 2, POOP, "dark_oak_stairs", facing="north", half="top")
    # the bed between its night tables, and the table with its benches
    for z in (66, 67):
        bunk(ship, 9, up, z, "west", "blue")
        ship.put(8, up + 1, z, "blue_wall_banner", facing="east")
    for x, z in ((8, 65), (9, 68)):
        ship.put(x, up, z, "barrel", facing="up")
        ship.put(x, up + 1, z, "lamp")
    for x in (22, 23, 24):
        ship.put(x, up, 65, "spruce_stairs", facing="north")
        ship.put(x, up, 68, "spruce_stairs", facing="south")
        for z in (66, 67):
            ship.put(x, up, z, "dark_oak_slab", type="top")
    ship.put(23, up + 1, 66, "candle", candles=3)
    ship.put(24, up + 1, 67, "flower_pot")
    # the desk, the log beside it, the globe, the carpet, and lamps in pairs
    ship.put(13, up, 70, "chart_table", facing="north")
    ship.put(13, up, 69, "seat", facing="south")
    ship.put(14, up, 70, "lectern", facing="north")
    ship.put(21, up, 70, "dark_oak_fence")
    ship.put(21, up + 1, 70, "lapis_block")
    for x in range(MID - 2, MID + 3):
        for z in range(POOP, 71):
            ship.put(x, up, z, "yellow_carpet" if abs(x - MID) == 2 else "blue_carpet")
    for x in both(14):
        for z in (65, 69):
            ship.put(x, CASTLE - 1, z, "lamp", hanging="true")
    for x in both(11):
        ship.put(x, CASTLE - 1, 67, "lamp", hanging="true")


def rudders(ship, hull):
    """Two broad rudders under the stern, between the jets, with brass edges."""
    for x in both(MID - 2):
        for y, edge in zip(range(1, 9), (69, 71, 72, 73, 73, 73, 72, 72)):
            last = max(c for a, b, c in hull.body.skin if (a, b) == (x, y))
            for z in range(last + 1, edge + 1):
                ship.put(x, y, z, "brass" if z == edge else DARK)


def terraces(ship, hull):
    """Three terraces of beds from the after cargo deck up to the poop, stairs through them on either side, and a sunk path between them to the
    cabin's door. Composters stand by the lowest and the highest, a barrel and a lantern on either side where the path begins."""
    for k in range(3):
        y, z = DECK + 1 + k, STEPS + 2 * k
        for x in range(inside(hull, y, z), MID - 1):
            for at in both(x):
                lane = x in (13, 14)
                ship.put(at, y, z, "stairs", facing="south") if lane else ship.put(at, y, z, GILT)
                if (at, y, z + 1) not in ship.cells:
                    ship.put(at, y, z + 1, WOOD if lane or x == 15 or (x, k) in ((12, 0), (12, 2), (10, 2)) else "dirt")
                for low in range(DECK + 1, y):
                    if x == 15:
                        ship.put(at, low, z, CREAM)
                        ship.put(at, low, z + 1, CREAM)
        for at, flower in zip(both(6), (("cornflower", "azure_bluet"), ("allium", "blue_orchid"), ("oxeye_daisy", "dandelion"))[k]):
            ship.put(at, y + 1, z + 1, flower)
    for x in both(12):
        for k in (0, 2):
            ship.put(x, DECK + 2 + k, STEPS + 1 + 2 * k, "composter")
    for x in both(10):
        ship.put(x, DECK + 4, STEPS + 5, "hull_lantern")
    for x in both(15):
        ship.put(x, DECK + 2, STEPS + 1, "barrel", facing="up")
        ship.put(x, DECK + 2, STEPS, "hull_lantern")
    for x in range(MID - 1, MID + 2):
        for z in (POOP - 2, POOP - 1):
            ship.put(x, DECK + 3, z, WOOD)
    for x in (13, 14):
        for at in both(x):
            ship.set(at, CASTLE, POOP, "stairs", facing="south")


def engine_hall(ship, hull):
    """The great engine with a walk all round it, its rack of crystals, the engineer's bench, and the ducts: a main across the hall behind it, a
    branch to each jet."""
    up, z = HOLD + 1, 55
    hull.bulkhead(ship, ENGINES, up, DECK - 1,
                  lambda x, y, z: "stripped_dark_oak_log" if abs(x - MID) in (2, 6, 10) or y == TWEEN else
                  WOOD if y == up or y == TWEEN - 1 and abs(x - MID) > 10 else "glass_pane")      # the ducts pass through the timber at the sides
    outlets = drive(ship, "aether_engine_large", MID, up, z)
    store(ship, "aether", MID + 5, up, z - 1)
    door(ship, MID, up, ENGINES, "south", "dark_oak")
    # behind the engine the hull's rising floor is made level, with a step up to it at either side
    for x in range(MID - 2, MID + 3):
        ship.put(x, up, z + 7, DARK)
    for x in both(12):
        ship.put(x, up, z + 6, "dark_oak_stairs", facing="south")
    # orders from the bridge by the controls, gauges on the posts beside the door and a lamp at the foot of each, the engineer's bench at
    # the ship's side
    ship.put(MID - 2, up, z - 1, "telegraph", facing="north")
    for x in both(MID - 2):
        ship.put(x, up + 1, ENGINES + 1, "panel")
        ship.put(x, up, ENGINES + 1, "hull_lantern")
    for k, name in enumerate(("barrel", "dark_oak_slab", "dark_oak_slab", "barrel"), 51):
        ship.put(8, up, k, name, **({"facing": "east"} if name == "barrel" else {"type": "top"}))
    ship.put(8, up + 1, 52, "candle", candles=3)
    ship.put(9, up, 52, "seat", facing="west")
    for zz in (51, 52):
        ship.put(26, up, zz, "barrel", facing="west")
    for x in both(10):
        for zz in (53, 58, 62):
            for y in range(6, DECK):
                ship.put(x, y, zz, "chain" if y > 6 else "lamp", **({} if y > 6 else {"hanging": "true"}))
    for x in both(14):
        ship.put(x, DECK - 1, 66, "lamp", hanging="true")
    # where the ducts may run: across the hall abaft the engine, forward along both sides of the hull, and out into the pylons' brackets
    room = {(x, y, zz) for x, y, zz in hull.body.room if zz > z + 6 and y in (4, 5)}
    for x, y, zz in hull.body.room:
        if y == 4 and min(x, 2 * MID - x) <= inside(hull, 4, zz) + 1:
            room.add((x, y, zz))
    room |= {(at, 4, zz) for x in range(1, 5) for at in both(x) for zz in (CZ - SPAN, CZ + SPAN)}
    last = {x: max(zz for a, y, zz in hull.body.skin if (a, y) == (x, 5)) for x in (13, 17, 21)}
    jets = [(x, 5, last[x], "south") for x in (13, 17, 21)] + [(x, 3, zz, "down") for x in both(1) for zz in (CZ - SPAN, CZ + SPAN)]
    plumb(ship, "aether", outlets, jets, through=("spruce", "dark_oak", GILT, "sandstone"), inside=room)


def warehouse(ship, hull):
    """The hold and its gallery: racks of barrels along the sides, open floor between and before them, stairs from one to the other, a desk by
    each gate for whoever counts the cargo, and the workshop aft."""
    flight(ship, 13, HOLD + 1, 26, "west", 5, wide=2, under="soffit")
    flight(ship, 21, HOLD + 1, 25, "east", 5, wide=2, under="soffit")
    hull.bulkhead(ship, BERTHS, TWEEN + 1, DECK - 1, lambda x, y, z: "stripped_dark_oak_log" if abs(x - MID) in (4, 10) else WOOD)
    for x in both(7):
        door(ship, x, TWEEN + 1, BERTHS, "south", "dark_oak")
    for x in both(8):
        for z in range(29, 44):
            if (z - 29) % 7 == 0:
                for y in range(HOLD + 1, TWEEN):
                    ship.put(x, y, z, "stripped_dark_oak_log")
            else:
                for y in range(HOLD + 1, TWEEN - 1):
                    ship.put(x, y, z, "barrel", facing="east" if x < MID else "west")
    for x in both(5):
        for z in (30, 31, 32, 40, 41, 42):
            ship.put(x, TWEEN + 1, z, "barrel", facing="east" if x < MID else "west")
        for z in (33, 39):                            # a lamp on either side of the gate
            ship.put(x, TWEEN + 1, z, "barrel", facing="up")
            ship.put(x, TWEEN + 2, z, "lamp")
    for x, turn in ((5, "east"), (29, "west")):       # the desks
        ship.put(x, TWEEN + 1, 24, "chest", facing=turn)
        ship.put(x, TWEEN + 1, 25, "barrel", facing="up")
        ship.put(x, TWEEN + 2, 25, "candle", candles=3)
        ship.put(x, TWEEN + 1, 26, "lectern", facing=turn)
        ship.put(x + (1 if x < MID else -1), TWEEN + 1, 26, "seat", facing=OPPOSITE[turn])
    for x in (5, 6, 7):                               # benches that look through the glass wall at the engine
        for at in both(x):
            ship.put(at, TWEEN + 1, 48, "spruce_stairs", facing="north")
    for z in (14, 17):
        for x in range(12, 16):
            for at in both(x):
                for y in (HOLD + 1, HOLD + 2) if x == 14 else (HOLD + 1,):
                    ship.put(at, y, z, "barrel", facing="south")
    # hay in the fore end, and lamps
    for x, y, z in ((14, 1, 12), (15, 1, 12), (16, 1, 12), (18, 1, 12), (19, 1, 12), (20, 1, 12), (14, 2, 12), (20, 2, 12), (16, 1, 11), (18, 1, 11)):
        ship.put(x, y, z, "hay")
    for x, z in ((17, 13), (17, 19), *((at, z) for at in both(11) for z in (15, 19)), *((at, z) for at in both(10) for z in (32, 40))):
        ship.put(x, TWEEN - 1, z, "lamp", hanging="true")
    # the workshop, against the glass wall of the engine hall
    lay_out(ship, HOLD + 1, 49, 9, "barrel,smithing_table,crafting_table,stonecutter,grindstone,loom", "north")
    lay_out(ship, HOLD + 1, 49, 20, "anvil,blast_furnace,blast_furnace,furnace,barrel,barrel", "north")


def berths(ship, hull):
    """Ten bunks on the gallery's level, under the mess: eight along the sides between slatted screens and two at the after wall, a long table
    down the middle, and books and armchairs in the bow."""
    up = TWEEN + 1
    for z in (8, 11, 14, 17):
        x = max(inside(hull, up, z), inside(hull, up, z + 1))
        for at in both(x):
            bunk(ship, at, up, z, "south", "blue")
            ship.put(at + (1 if at < MID else -1), up, z + 1, "barrel", facing="up")
            ship.put(at + (1 if at < MID else -1), up + 1, z + 1, "lamp")
    for z in (10, 13, 16):
        for y in range(up, DECK):
            for x in range(inside(hull, y, z), inside(hull, up, z) + 2):
                for at in both(x):
                    ship.put(at, y, z, WOOD if y == up else "dark_oak_fence")
    for x, head in ((13, "west"), (21, "east")):
        bunk(ship, x, up, 19, head, "blue")
        side = -2 if head == "west" else 2
        ship.put(x + side, up, 19, "barrel", facing="up")
        ship.put(x + side, up + 1, 19, "lamp")
    lay_out(ship, up, 19, 15, "chest,bookshelf,bookshelf,bookshelf,chest", "north")
    lay_out(ship, up + 1, 19, 16, "bookshelf,bookshelf,bookshelf")
    # the table and its benches, and the corner in the bow
    for z in range(13, 17):
        ship.put(MID, up, z, "dark_oak_slab", type="top")
        ship.put(MID - 1, up, z, "spruce_stairs", facing="west")
        ship.put(MID + 1, up, z, "spruce_stairs", facing="east")
    ship.put(MID, up + 1, 14, "candle", candles=3)
    ship.put(MID, up + 1, 16, "flower_pot")
    lay_out(ship, up, 5, 15, "chest,bookshelf,bookshelf,bookshelf,chest", "south")
    lay_out(ship, up + 1, 5, 16, "bookshelf,bookshelf,bookshelf")
    for x, facing in ((15, "east"), (19, "west")):
        ship.put(x, up, 8, "seat", facing=facing)
    for x in range(15, 20):
        for z in range(6, 11):
            if (x, up, z) not in ship.cells:
                ship.put(x, up, z, "blue_carpet")
    for x, z in ((15, 7), (19, 7), (MID, 11), (15, 17), (19, 17)):
        ship.put(x, DECK - 1, z, "lamp", hanging="true")
    ship.put(MID, DECK - 1, 15, "chain")
    ship.put(MID, DECK - 2, 15, "lamp", hanging="true")


def gates(ship, hull):
    """A cargo gate in each side amidships, with two boarding ramps on its sill and a rope ladder for the dock."""
    for x in both(4):
        for z in range(CZ - 2, CZ + 3):
            for y in range(TWEEN + 1, TWEEN + 5):
                frame = abs(z - CZ) == 2 or y == TWEEN + 4
                if frame:
                    ship.set(x, y, z, "dark_oak_log")
                else:
                    ship.remove(x, y, z)
            if abs(z - CZ) < 2:
                side = "west" if x < MID else "east"
                if z <= CZ:
                    ship.set(x, TWEEN, z, "ramp", facing=side)
                else:
                    ladder(ship, x + DIRECTIONS[side][0], 0, TWEEN, z, side)
                ship.put(x, TWEEN + 1, z, "oak_fence_gate", facing=side)


def cargo_decks(ship, hull):
    """The open decks: cargo bays framed in dark wood with brass corners, and a derrick to serve them, before the globe and behind it.
    Each derrick has a barrel on one hook and a lamp on the other."""
    up = DECK + 1
    for x0, x1, z0, z1 in ((9, 14, 15, 21), (7, 14, 50, 56)):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                sides = (x in (x0, x1)) + (z in (z0, z1))
                if sides:
                    for at in both(x):
                        ship.set(at, DECK, z, "brass" if sides == 2 else DARK)
    for z, reach in ((18, 7), (54, 8)):
        for y in range(up, up + 7):
            ship.put(MID, y, z, "stripped_dark_oak_log" if y < up + 6 else "brass")
        for x in both(MID - 1):
            ship.put(x, up, z, "dark_oak_stairs", facing="east" if x < MID else "west")
            ship.put(x, up + 5, z, "dark_oak_stairs", facing="east" if x < MID else "west", half="top")
        for k in range(1, reach + 1):
            for x in both(MID - k):
                ship.put(x, up + 6, z, "brass" if k == reach else "stripped_dark_oak_log", **({} if k == reach else {"axis": "x"}))
        for x in both(MID - reach + 1):
            for y in range(up + 3, up + 6):
                ship.put(x, y, z, "chain")
            if (x < MID) == (z < CZ):
                ship.put(x, up + 2, z, "barrel", facing="up")
            else:
                ship.put(x, up + 2, z, "lamp", hanging="true")
    ship.put(MID, CASTLE + 1, 2, "clamp")


def planetarium(ship):
    """A round platform in the middle of the globe, with stars on every side of it and under it, and a gangway from the gallery."""
    plan = {(x, z) for x in range(W) for z in range(L) if off(x, z) < 5.6}
    walk = {(x, z) for x in range(MID, MID + 12) for z in (CZ - 1, CZ, CZ + 1)}
    for x, z in plan | walk:
        if (x, CY, z) not in ship.cells:
            ship.put(x, CY, z, GILT if off(x, z) > 4.6 and (x, z) not in walk else DARK)
    rails(ship, {(x, z) for x, z in edge_cells(plan | walk) if x < MID or z != CZ}, CY + 1)
    door(ship, MID + 12, CY + 1, CZ, "west", "dark_oak")
    # an orrery in the middle: the sun on its stand, and four planets on their arms
    ship.put(MID, CY + 1, CZ, "stripped_dark_oak_log")
    ship.put(MID, CY + 2, CZ, "glowstone")
    planets = (1, 0, 2, "white_terracotta"), (0, 1, 3, "lapis_block"), (-1, 0, 4, "red_terracotta"), (0, -1, 5, "honeycomb_block")
    for dx, dz, reach, planet in planets:
        for k in range(1, reach + 1):
            ship.put(MID + dx * k, CY + 2, CZ + dz * k, planet if k == reach else "dark_oak_fence")
    for z, facing in ((CZ - 3, "south"), (CZ + 3, "north")):
        ship.put(MID + 2, CY + 1, z, "seat", facing=facing)


def winding_stair(ship):
    """The stair inside the after starboard pylon, round a post with lamps in it, from the deck to the gallery."""
    cx, cz, y0 = MID + SPAN, CZ + SPAN, DECK + 1
    sides = (((1, 0), "south", (1, 1)), ((0, 1), "west", (-1, 1)), ((-1, 0), "north", (-1, -1)), ((0, -1), "east", (1, -1)))
    ship.clear((cx - 1, y0, cz - 1), (cx + 1, CY + 2, cz + 1))
    for q, y in enumerate(range(y0, CY + 1)):
        (a, b), toward, (c, d) = sides[q % 4]
        ship.set(cx, y, cz, "shroomlight" if q % 4 == 1 else "stripped_dark_oak_log")
        ship.set(cx + a, y, cz + b, "dark_oak_stairs", facing=toward)
        ship.set(cx + c, y, cz + d, DARK)
    ship.set(cx - 1, CY, cz, DARK)
    ship.set(cx + 2, CY + 3, cz + 1, DARK)            # over the stair's head, it ties the finger's inner side to the outer
    for y in (y0, CY + 1):
        door(ship, cx - 2, y, cz, "east", "dark_oak")


def lookouts(ship):
    """The ways to the lookouts, which lie on the far side of the pylons: a doorway from the gallery into each pylon, a glass floor over the lamps in
    its shaft, and a door out to the flagstaff. In the fourth, where the stair comes up, there is only the door to add."""
    for cx in both(MID - SPAN):
        for cz in (CZ - SPAN, CZ + SPAN):
            inward, outward = 1 if cx < MID else -1, -1 if cz < CZ else 1
            if cx < MID or cz < CZ:
                for x in range(cx - 1, cx + 2):
                    for z in range(cz - 1, cz + 2):
                        ship.put(x, CY, z, "glass_slab", type="top")
                for y in (CY + 1, CY + 2):
                    ship.remove(cx + 2 * inward, y, cz)
            door(ship, cx, CY + 1, cz + 2 * outward, "south" if cz < CZ else "north", "dark_oak")


def pylon_gardens(ship):
    """Beds round the pylons' feet, planted with flowers, and lamps inside the three pylons that have no stair."""
    up = DECK + 1
    flowers = ("cornflower", None, "allium", None, "azure_bluet", None, "blue_orchid", None, "oxeye_daisy", None, "dandelion")
    for cx in both(MID - SPAN):
        for cz in (CZ - SPAN, CZ + SPAN):
            stair = cx > MID and cz > CZ
            foot = {(x, z) for (x, y, z) in ship.cells if y == up and abs(x - cx) <= 3 and abs(z - cz) <= 3 and "railing" not in ship.at(x, y, z)}
            bed = {(x + a, z + b) for x, z in foot for a in (-1, 0, 1) for b in (-1, 0, 1)}
            bed = {(x, z) for x, z in bed if max(abs(x - cx), abs(z - cz)) > 2 and 5 <= x <= W - 6 and abs(z - CZ) >= SPAN - 1
                   and (x, DECK, z) in ship.cells and (x, up, z) not in ship.cells and (x, up + 1, z) not in ship.cells}
            if stair:
                bed = {(x, z) for x, z in bed if x > cx - 3 or abs(z - cz) > 1}
            for k, (x, z) in enumerate(sorted(bed)):
                hedge = abs(x - MID) >= SPAN
                ship.put(x, up, z, "moss_block" if hedge else "dirt")
                flower = ("azalea", "flowering_azalea")[k % 2] if hedge else flowers[(k + cz) % 11]
                if flower:
                    ship.put(x, up + 1, z, flower)
            if cz < CZ:                               # a composter and a barrel by the beds nearest the galley
                ship.put(cx + (2 if cx < MID else -2), up, cz + 2, "composter")
                ship.put(cx + (3 if cx < MID else -3), up, cz + 2, "barrel", facing="up")
            for y in LAMPS if not stair else ():
                for k in (-1, 0, 1):
                    ship.put(cx, y, cz + k, "shroomlight" if k == 0 else DARK)


def atlas(ship, hull):
    """The figurehead: Atlas in white marble on the stem, a navy kilt about him, a small globe of the heavens in his arms and on his neck."""
    marble = "smooth_quartz"
    legs = [(16, 3, 4), (16, 4, 3), (16, 5, 2), (18, 3, 3), (18, 4, 3), (18, 4, 2), (18, 5, 2), (18, 5, 1)]
    trunk = [(x, 8, z) for x in (16, 17, 18) for z in (-1, 0)] + [(x, 9, z) for x in range(15, 20) for z in (-2, -1)]
    arms = [(x, y, -2) for x in both(14) for y in range(9, 14)]
    for x, y, z in legs + trunk + arms + [(17, 10, -2), (17, 11, -2), (17, 11, -3), (17, 10, -3)]:
        ship.set(x, y, z, marble)
    for x, inward in ((14, "east"), (20, "west")):
        side = 1 if x < MID else -1
        ship.set(x, 9, -2, "smooth_quartz_stairs", facing=inward, half="top")                # the elbows, the ribs, the neck and the hands
        ship.set(x + side, 8, -1, "smooth_quartz_stairs", facing=inward, half="top")
        ship.set(x + 2 * side, 10, -2, "smooth_quartz_stairs", facing=inward)
        ship.set(x, 13, -2, "smooth_quartz_stairs", facing=inward)
    for x in (16, 17, 18):
        for z in (0, 1):
            ship.set(x, 6, z, "blue")
            ship.set(x, 7, z, "brass")
    for a, b, c in shell():
        if c < 2:
            ship.set(MID + a, 14 + b, c - 3, BRIGHT if (a, b, c) == (0, 0, -2) else "brass" if b == 0 else "blue")


# the moon's face, by cells from its middle: a dark sea on the port side, a crater to starboard, and the bright places that light her at night
SEAS = {(-1, 1, 2), (0, 1, 2), (-1, 0, 2), (-2, 1, 1), (-2, 0, 1), (-2, 1, 0), (-1, 2, 1), (2, 0, 0), (2, 1, 0), (2, -1, -1)}
SHINE = {(0, -1, 2), (0, -2, 0), (0, 0, -2), (2, -1, 1), (-2, -1, 0)}


def sun_and_moon(ship):
    """The sun and the moon where their path crosses the meridian: the sun high over the bow in a wheel of rays, the moon low astern."""
    high, along = whole(RING * math.sin(math.radians(TILT))), whole(RING * math.cos(math.radians(TILT)))
    for a in (-1, 0, 1):                              # the rings end at the balls, which are hollow
        for b in (-1, 0, 1):
            for c in (-1, 0, 1):
                ship.remove(MID + a, CY + high + b, CZ - along + c)
                ship.remove(MID + a, CY - high + b, CZ + along + c)
    for a, b, c in shell():
        far, spot = a * a + b * b + c * c, (a, b, c)
        ship.set(MID + a, CY + high + b, CZ - along + c, LINE if far > 5 else WARM)
        ship.set(MID + a, CY - high + b, CZ + along + c, BRIGHT if spot in SHINE else "light_gray_concrete" if spot in SEAS else "smooth_quartz")
    for a in range(-5, 6):
        for b in range(-5, 6):
            u, v = abs(a), abs(b)
            if min(u, v) == 0 and max(u, v) > 2 or (u, v) in ((2, 2), (3, 2), (3, 3)):
                ship.set(MID + a, CY + high + b, CZ - along, "brass")


def finery(ship, hull):
    """Rails, lamps, lights and flags."""
    skin, up = hull.body.skin, CASTLE + 1
    # lamps on the hull's rim, and the rail between them; where her side ends in a slab it is made whole, to carry the rail
    for (x, z), y in hull.rim(BREAK + 1, POOP - 1).items():
        if (ship.at(x, y, z) or "").endswith("_slab"):
            ship.set(x, y, z, GILT)
    for (x, z), y in hull.rim().items():
        if z in (3, 10, 17, 29, 43, 55, 63, 70) and (x, y + 1, z) not in ship.cells:
            ship.put(x, y + 1, z, "hull_lantern")
    for x in both(4):                                 # amidships the lamps stand on the gussets' feet, at the ends of the rail
        for z in (CZ - 4, CZ + 4):
            ship.put(x, DECK + 3, z, "hull_lantern")
    hull.rail(ship, z0=BREAK + 1, z1=POOP - 1, gaps={(x, z) for x, z in hull.rim() if abs(z - CZ - SPAN) < 2})
    for z0, z1 in ((0, BREAK), (POOP, L - 1)):        # fore and aft the rim steps slantwise: a block in each step's corner carries the railing round
        rim = {(x, z) for x, z in hull.rim(z0, z1) if ship.at(x, up, z)}
        for x, z in sorted(rim):
            for dx in (-1, 1):
                for dz in (-1, 1):
                    if (x + dx, z + dz) in rim and (x + dx, z) not in rim and (x, z + dz) not in rim:
                        corner = (x + dx, z) if abs(x + dx - MID) > abs(x - MID) else (x, z + dz)
                        rim.add(corner)
                        ship.set(corner[0], up, corner[1], GILT)
        rails(ship, rim, up + 1)
    # searchlights on the rim of the bow, clear of the way to the mooring clamp, the bell by the wheelhouse door, her name on the crest
    for x in both(13):
        ship.set(x, up + 1, 2, "searchlight")
    ship.put(MID - 2, BRIDGE + 3, 11, "bell", facing="south")
    ship.put(MID, up + 2, 72, "nameplate")
    # running lights on the pylons
    for z in (CZ - SPAN, CZ + SPAN):
        x = min(a for a, y, c in ship.cells if (y, c) == (16, z)) - 1
        ship.put(x, 16, z, "red_light", facing="west")
        ship.put(2 * MID - x, 16, z, "green_light", facing="east")
    # the ensign and two benches on the poop, a pennant on the wheelhouse, a spike on the crown of the meridian
    mast(ship, MID, up, 69, up + 7, "spruce_fence")
    ship.put(MID, up + 8, 69, "brass")
    for z in range(70, 74):
        for y in (up + 5, up + 6, up + 7):
            if (y, z) != (up + 6, 73):
                ship.put(MID, y, z, "white_wool" if y == up + 6 else "yellow_wool")
    for x in both(9):
        ship.put(x, up, 69, "spruce_stairs", facing="west" if x < MID else "east")
        ship.put(x, up, 68, "spruce_stairs", facing="west" if x < MID else "east")
    top = max(y for x, y, z in ship.cells if (x, z) == (MID, 7) and y < 26)
    ship.put(MID, top + 1, 7, "brass")
    ship.put(MID, top + 2, 7, "pennant")
    top = max(y for x, y, z in ship.cells)
    ship.set(MID, top, CZ, "oak_planks")
    ship.put(MID, top + 1, CZ, "bars")
