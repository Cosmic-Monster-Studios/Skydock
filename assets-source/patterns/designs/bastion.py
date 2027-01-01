"""The Bastion: a star fort, torn out of a mountain pass and taught to fly.

Seen from above she is a long star: at the bow, at each side and at the stern a bastion shaped like an arrow head, joined by curtain walls that
lean in as they rise. The walls are dark armor between brass lines; what stands on them is pale stone: the parapets, a sentry box under a pointed
red roof on every shoulder, and the keep. Behind each bastion's low parapet a battery of three guns fires over it from under a hipped roof, and
the rampart walk joins the four. In the middle rises the keep, eight-sided, in two steps: the great hall, the commander's hall, the watch room,
the bridge under the crown, and on top the signal mast with the fort's red streamer. Before the keep lies the garrison's court, with a well and
kitchen beds; behind it, between two more beds, the skylight of the after engine hall, or in the steam twin the casing with her two funnels. The
butts stand on the stern terrace.

Below the walls hangs the rock she came away with, plated in courses and bound with brass ribs, and ending in crags. The deepest, under the keep,
is cleft along the keel, and the aether crystal in it lights her from below.

The living deck lies under the courts: the barracks in the bow; the mess, with its kitchen to port and its hearth to starboard, and a sally port
and a rope ladder to the ground at each side; galleries round both engine halls; the surgeon to port and the armory to starboard; and the
workshop in the stern. Under it are the fore stores, the aether engine beneath the keep, a magazine at each side of it, the turbine, or the twin's
two steam engines, and aft of them a store with the lock-up. Deepest of all, in the rock, lies the cistern.

Heights count from the floor of the cistern. The crags hang below that, and the finished ship is raised by their depth."""
from shipkit import *

W, L = 45, 75
CX, MID, CZ = 22.5, 22, 37                                # the ship's middle, her middle column, and her middle row
LOWER, UPPER, COURT, WALK = 5, 10, 15, 17                 # the floors: engine halls and stores, living deck, courts and terraces, ramparts
HALL, ROOF, BRIDGE, CROWN = 20, 25, 29, 34                # and the keep's: its upper hall, the roof of its first step, the bridge, the crown
GUN, TOP = WALK + 1, 40                                   # the guns, and the head of the mast
FORE, HEART, AFTER, STERN = 15, 28, 46, 59                # the bulkheads: before the mess, before and behind the aether hall, and before the workshop
WEIR, SLUICE = 27, 47                                     # and the end walls of the cistern, in the wedge

MASONRY, TILES, PAVING, STEPS = "polished_blackstone_bricks", "deepslate_tiles", "polished_deepslate", "polished_blackstone_brick_stairs"
STONE, STONE_STEPS = "stone_bricks", "stone_brick_stairs"  # what stands above the walls, lighter than they are
ROCK = blend(("andesite", .3), ("cobblestone", .25), ("tuff", .2), "stone")


# ---- the plan ------------------------------------------------------------------------------------------------------------

class Outline:
    """A closed outline, alike to port and starboard, by the corners of its starboard half: (cells out from the middle, row). `at` holds, for each
    cell whose middle lies inside it, how deep inside that is, the number of the side nearest to it, and how far along that side."""

    def __init__(self, *corners):
        self.sides = list(zip(corners, corners[1:]))
        area = polygon(*corners, *[(-u, z) for u, z in reversed(corners)])
        self.at = {(x, z): min(self.beside(i, abs(x - MID), z + .5) for i in range(len(self.sides)))
                   for x in range(W) for z in range(L) if area(abs(x - MID) + 1e-6, z + .5)}

    def beside(self, i, u, z):
        (a, b), (c, d) = self.sides[i]
        long = math.hypot(c - a, d - b)
        t = max(0, min(1, ((u - a) * (c - a) + (z - b) * (d - b)) / long ** 2))
        return round(math.hypot(u - a - t * (c - a), z - b - t * (d - b)), 3), i, t * long

    def within(self, inset):
        """The cells deeper inside than `inset`."""
        return {p for p, (deep, _, _) in self.at.items() if deep > inset}

    def bay(self, p, pitch):
        """(number, share) of a cell in the bays its side is divided into, about `pitch` long: share 0 at a bay's start, 1 at its end."""
        _, i, along = self.at[p]
        long = math.dist(*self.sides[i])
        t = along / long * max(1, round(long / pitch))
        return int(t), t % 1, long / max(1, round(long / pitch))


# The star, bastions and curtain walls; and the body the bastions stand out from, which the ramparts run round.
STAR = Outline((0, 0), (.6, 0), (12, 11.4), (12, 13), (9.5, 16), (12.9, 24), (13, 26), (15.2, 26), (22.5, 37), (22.5, 38), (15.2, 49), (13, 49),
               (12.9, 51), (9.5, 59), (12, 62), (12, 67.4), (4.6, 75), (0, 75))
CURTAINS, TRANSOM = {4, 5, 11, 12}, 16
BODY = Outline((0, 13), (8.6, 13), (13, 24), (13, 51), (8.6, 62), (0, 62))

# How far the walls stand back from the star at each height: a wedge below, widest at the foot of the walls, then leaning in.
RAKE = {0: 11.4, 1: 10, 2: 8.8, 3: 6.6, 4: 6.6, 5: 4, 6: 4, 7: 1.6, 8: 1.6, 9: 1.6, 10: 0, 11: 1, 12: 1, 13: 1, 14: 1, 15: 0}
KEEL = lines((0, 8.6), (3, 6.6), (8, 4.6), (22.6, 4.6), (27.4, 0), (47.6, 0), (52.4, 4.6), (67, 4.6), (72, 6.6), (75, 8.6))

# The crags that came away with her, hanging below the wedge: each tip's distance from the middle, its row and its height, and how many cells
# a crag widens by, across and along, for every block it rises.
CRAGS = (0, 39, -4.4, 1.2, 1.9), (8.5, 34, -2.4, 1.1, 1.4), (0, 19, -.4, 1.1, 1.3), (0, 11.5, 2.6, 1.1, 1.1), \
        (0, 54, .6, 1.2, 1.3), (0, 63, 1.6, 1.3, 1.1)
DEPTH = 4
RIBS = 12, 27, 37, 47, 65                                 # the rows of the brass ribs that bind the rock


def out(p):
    """How far a cell lies from the middle column."""
    return abs(p[0] - MID)


def pier(p):
    """Whether a cell of the wall belongs to one of its piers, which stand upright where the wall leans in."""
    _, share, step = STAR.bay(p, 5.4)
    return min(share, 1 - share) * step < .8 or STAR.at[p][1] == TRANSOM


def in_crag(p, y, tip, row, foot, across, along):
    """Whether a cell of a layer belongs to a crag, which is eight-sided and comes to a point."""
    a, b = abs(out(p) - tip) / across, abs(p[1] + .5 - row) / along
    return max(a, b, .72 * (a + b)) <= min(y + .5 - foot, 5)


def layer(y):
    """The solid plan of the hull at a height."""
    plan = {p for p in STAR.within(RAKE[max(y, 0)]) if y + .5 >= KEEL(p[1] + .5)} if y >= 0 else set()
    if y < LOWER:
        plan |= {p for p in STAR.within(RAKE[y + 1] if y >= 0 else 9) if any(in_crag(p, y, *crag) for crag in CRAGS)}
    if 11 <= y <= 14:
        plan |= {p for p in STAR.within(0) if pier(p)}
    return plan - {p for p in STAR.within(0) - STAR.within(1) if STAR.at[p][1] in CURTAINS and not pier(p)} if y == 15 else plan


PLAN = {y: layer(y) for y in range(-DEPTH, 16)}


def octagon(r):
    """The keep's plan, r cells from its middle to its flat sides."""
    cut = {2: 3, 3: 4, 4: 6, 5: 7, 6: 8, 7: 9, 8: 11, 9: 13}[r]
    return {(x, z) for x in range(MID - r, MID + r + 1) for z in range(CZ - r, CZ + r + 1) if abs(x - MID) + abs(z - CZ) <= cut}


def ends(plan):
    """The outermost cells of every row of a plan."""
    rows = {}
    for x, z in plan:
        rows.setdefault(z, []).append(x)
    return {(f(xs), z) for z, xs in rows.items() for f in (min, max)}


def border(plan):
    """The cells of a plan that have a side open to the outside: a wall one block thick."""
    return {(x, z) for x, z in plan if not {(x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)} <= plan}


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 44 - x


def flags(x, y, z):
    """The paving of the courts and the terraces: large flags between lines of tile."""
    return TILES if (x - MID) % 4 == 2 or (z - CZ) % 4 == 2 else PAVING


# ---- the ship ------------------------------------------------------------------------------------------------------------

def build(steam=False):
    id, twin_of = steam_variant("bastion", steam)
    ship = Ship(id, "dreadnought", (W, TOP + DEPTH + 1, L), unlock="shop", steam_twin_of=twin_of)
    lay_hull(ship)
    decks(ship)
    ramparts(ship)
    for side in HORIZONTAL:
        battery(ship, side)
    sentries(ship)
    keep(ship)
    casing(ship, steam)
    engines(ship, steam)
    cistern(ship)
    stores(ship)
    aether_hall(ship)
    after_hall(ship, steam)
    barracks(ship)
    mess(ship)
    surgeon(ship)
    armoury(ship)
    workshop(ship)
    courts(ship)
    keep_rooms(ship)
    signal_mast(ship)
    colours(ship)
    transom(ship)
    tie(ship)
    wedge = {(x, y, z) for y in range(-DEPTH, LOWER) for x, z in PLAN[y] if y < 0 or z < WEIR or z > SLUICE}
    gas(ship, wedge, 1.26)
    for c in sorted(wedge):
        if c not in ship.cells:
            ship.put(*c, ROCK(*c))
    hollow(ship)
    light(ship)
    ship.cells = {(x, y + DEPTH, z): c for (x, y, z), c in ship.cells.items()}
    return finish(ship)


def lay_hull(ship):
    """The walls and the wedge under them: armor on the outside of every row, rock underneath, a brass line at the foot of the walls, brass ribs
    round the rock, and in the deepest crag, along the keel, a cleft where the aether crystal shows that she grew from."""
    for y, plan in PLAN.items():
        rim, wall = ends(plan), border(plan)
        for x, z in plan:
            under, over = (x, z) not in PLAN.get(y - 1, ()), y < 15 and (x, z) not in PLAN[y + 1]
            if (x, z) not in wall and not under and not over:
                continue
            if (x, z) in wall and (y == UPPER or y == 15 and STAR.at[(x, z)][1] not in CURTAINS) or y < UPPER and z in RIBS:
                name = "brass"
            elif y < 1 and under and (x, z) not in wall and out((x, z)) < 4 and WEIR + 2 < z < SLUICE - 1:
                name = "sea_lantern" if x == MID else "amethyst_block" if out((x, z)) < 3 or z % 2 else ROCK(x, y, z)
            elif y < UPPER and under and x == MID:
                name = "brass"
            elif (x, z) in rim or LOWER <= y < UPPER and (x, z) in wall:
                name = "armour"
            else:
                name = TILES if y >= LOWER else ROCK(x, y, z)
            ship.put(x, y, z, name)
    slits = {}
    for p in ends(PLAN[12]):
        n, share, step = STAR.bay(p, 5.4)
        if step > 3.5 and not pier(p):
            key = STAR.at[p][1], n, p[0] < CX
            slits[key] = min(slits.get(key, (9, None)), (round(abs(share - .5), 3), p))
    for _, (x, z) in slits.values():
        behind = x + (1 if x < CX else -1)
        for y in (12, 13):
            ship.remove(x, y, z)
            ship.set(behind, y, z, "armour")
            for c in (z - 1, z + 1):
                if (x, c) in PLAN[y] and (x, y, c) not in ship.cells:
                    ship.put(x, y, c, TILES)
        ship.put(x, 13, z, "lamp", hanging="true")
        for y in (11, 14):
            ship.set(x, y, z, "brass")


def inside(ship, y, z):
    """The first free column inside the port wall at a height and row."""
    return min(x for x, c in PLAN[y] if c == z and (x, y, z) not in ship.cells)


def lamp(ship, x, y, z):
    """A lantern hung from whatever is the ceiling over a cell."""
    while (x, y + 1, z) not in ship.cells:
        y += 1
    ship.put(x, y, z, "lamp", hanging="true")


def under_cover():
    """The cells of the living deck that reach up to the floors of the batteries and of the rampart walk."""
    walk = {p for p in BODY.within(2) if 18 <= p[1] <= 56 and out(p) > 8}
    return walk | {turned(side)(a, b) for side in HORIZONTAL for a in range(-WIDE + 1, WIDE) for b in range(1, DEEP)}


def decks(ship):
    """The floors and the bulkheads. The engine halls stand open to the courts' floor, with a gallery round them on the living deck."""
    lay(ship, PLAN[LOWER], LOWER, lambda x, y, z: TILES if HEART < z < STERN else "spruce_planks")
    for x, z in plan_box(19, 25, 33, 37) | plan_box(19, 23, 50, 51):
        ship.remove(x, LOWER, z)
    wells = {p for p in PLAN[UPPER] if 30 < p[1] < 42 and out(p) < 8 or 48 < p[1] < 57 and out(p) < 6}
    lay(ship, PLAN[UPPER] - wells, UPPER, "spruce_planks")
    lay(ship, PLAN[COURT] - under_cover(), COURT, flags)
    for z in (FORE, HEART, AFTER, STERN):
        for y in range((UPPER if z in (FORE, STERN) else LOWER) + 1, COURT):
            panel = MASONRY if y < UPPER else "dark_oak_planks" if y < COURT - 1 else "dark_fence"
            lay(ship, {p for p in PLAN[y] if p[1] == z}, y, lambda x, y, z: "stripped_dark_oak_log" if (x - MID) % 5 == 0 else panel)
    for z in range(HEART + 1, AFTER):
        for x in both(9):
            for y in range(UPPER + 1, WALK):
                if (x, z) in PLAN[min(y, COURT)] and (x, y, z) not in ship.cells:
                    ship.put(x, y, z, "stripped_dark_oak_log" if (z - CZ) % 4 == 0 else "dark_oak_planks" if y < COURT else "dark_fence")
        for x in both(12):
            for y in range(LOWER + 1, UPPER):
                if abs(z - CZ) < 7 and (y == UPPER - 1 or abs(z - CZ) % 4 == 2):
                    ship.put(x, y, z, MASONRY)
            if abs(z - CZ) in (1, 3, 5):
                ship.put(x, UPPER - 2, z, STEPS, half="top", facing="north" if abs(z - 1 - CZ) % 4 == 2 else "south")


def crenels(ship, outline, ring, y, name=STONE):
    """A parapet over a ring of cells: breast high, with merlons."""
    for p in ring:
        if (p[0], y, p[1]) not in ship.cells:
            ship.put(p[0], y, p[1], name)
            if abs(outline.bay(p, 3.6)[1] - .5) > .24:
                ship.put(p[0], y + 1, p[1], name)


def ramparts(ship):
    """The bastions' parapets, and the ramparts: the walk from battery to battery, two steps over the courts, behind a brass cordon and a parapet."""
    ways = {(x, z) for a, b in ((5, 30), (4, 31)) for x in both(a) for z in (b, 74 - b)}  # round the corners of the side batteries
    terraces = STAR.within(1) | ways
    crenels(ship, STAR, border(terraces) - BODY.within(0), COURT + 1)
    for a, b, high in ((12, 14, 1), (13, 15, 3)):          # its ends, rising with the steps to the batteries
        for x, z in ((x, z) for x in both(a) for z in (b, 74 - b)):
            for y in range(COURT + 1, COURT + 1 + high):
                ship.put(x, y, z, STONE)
    top = {p for p in BODY.within(1) if 16 <= p[1] <= 58 and (out(p) > 7 or p[1] < 18 or p[1] > 56)} - plan_box(MID - 4, MID + 4, 47, 58)
    rim = border(BODY.within(1)) & {p for p in top if out(p) > 7}
    lay(ship, rim, COURT + 1, TILES)
    lay(ship, {p for p in border(BODY.within(0)) if 15 < p[1] < 59}, WALK, "brass")
    lay(ship, top, WALK, PAVING)
    lay(ship, {p for p in top if any((p[0] + a, p[1] + b) not in top for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))}, COURT + 1, STONE)
    crenels(ship, BODY, rim, WALK + 1)
    for x in (15, 30):
        flight(ship, x, COURT + 1, 14, "south", 2, STONE_STEPS, wide=2, under=STONE)
        flight(ship, x - 1, COURT + 1, 60, "north", 2, STONE_STEPS, wide=2, under=STONE)
    for z in (30, 44):
        for x, way in ((8, "east"), (36, "west")):
            flight(ship, x, COURT + 1, z, way, 2, STONE_STEPS, under=STONE)
        for x in (10, 11, 33, 34):
            for y in (WALK + 1, WALK + 2):
                ship.remove(x, y, z)
        for x in both(10):                                  # the parapet turns out to the steps, and shuts off the cordon
            ship.put(x, WALK + 1, 29 if z == 30 else 45, STONE)


WIDE, DEEP = 6, 4                                         # a battery house: cells from its middle to its side walls, and from its front to its back


def turned(side):
    """How a battery's own plan lies on the ship: (along its front, in from its front) to (x, z)."""
    return {"north": lambda a, b: (MID + a, 11 + b), "south": lambda a, b: (MID - a, 63 - b),
            "west": lambda a, b: (7 + b, CZ - a), "east": lambda a, b: (37 - b, CZ + a)}[side]


def toward(p, q):
    """The direction from one cell to the next."""
    return next(k for k, d in DIRECTIONS.items() if (d[0], d[2]) == (q[0] - p[0], q[1] - p[1]) and k in HORIZONTAL)


def battery(ship, side):
    """A battery: an armored house on the gorge of its bastion, with three embrasures that fire over the parapet in front of it, under a hipped
    roof on open rafters."""
    at = turned(side)
    for a in range(-WIDE, WIDE + 1):
        for b in range(DEEP + 1):
            x, z = at(a, b)
            for y in range(COURT + 1, WALK + 8):
                ship.remove(x, y, z)
            end, face = abs(a) == WIDE, b in (0, DEEP)
            for y in range(COURT + 1, WALK + 4):
                if end or face:
                    ship.put(x, y, z, "armour" if b == 0 or y > WALK and a % 3 == 0 else TILES if y < WALK + 3 else MASONRY)
            if not (end or face):
                ship.put(x, WALK, z, "dark_oak_planks")
            up = min(b, DEEP - b, WIDE - abs(a))
            slope = (a - a // abs(a), b) if WIDE - abs(a) == up else (a, b + 1) if b == up else (a, b - 1)
            if up < 2:
                ship.put(x, WALK + 4 + up, z, "deepslate_tile_stairs", facing=toward((x, z), at(*slope)))
            else:
                ship.put(x, WALK + 6, z, "brass" if a in (-4, 0, 4) else TILES)
            if up == 2 or up and a in (-5, -4, 0, 4, 5):
                ship.put(x, WALK + 3 + up, z, TILES if up == 2 else "stripped_dark_oak_log")
    for a in (-4, 0, 4):
        x, z = at(a, 0)
        gun(ship, x, GUN, z, side)
        gun_port(ship, x, GUN, z, side)
        for k in (-1, 0, 1):
            x, z = at(a + k, 0)
            ship.set(x, GUN - 1, z, "brass")
            ship.set(x, GUN + 2, z, "brass")
    for a in (-5, 5):
        door(ship, at(a, DEEP)[0], GUN, at(a, DEEP)[1], side, "dark_oak", hinge="left" if a < 0 else "right")
    for a in (-2, -1, 1, 2):
        x, z = at(a, DEEP - 1)
        ship.put(x, GUN, z, "barrel", facing=side)
    for a in (-2, 2):
        x, z = at(a, 2)
        ship.put(x, WALK + 4, z, "lamp", hanging="true")
    for a in (-4, 4):
        x, z = at(a, 2)
        ship.put(x, WALK + 7, z, "pennant")


def sentries(ship):
    """A sentry box on the shoulder of every bastion, corbeled out over the corner with lanterns under it, open to the terrace, under a pointed
    red roof."""
    for x, z, way in ((MID - 11, 12, (1, 0)), (MID - 15, 27, (0, 1)), (MID - 15, 47, (0, -1)), (MID - 11, 65, (1, 0))):
        for cx in both(x):
            for a in (-1, 0, 1):
                for b in (-1, 0, 1):
                    corner = a and b
                    if not a and not b:
                        for y in range(COURT + 1, COURT + 5):
                            ship.remove(cx, y, z)
                        ship.set(cx, COURT, z, "brass")
                        ship.set(cx, COURT + 5, z, "lamp", hanging="true")
                        ship.set(cx, COURT + 6, z, "red_nether_bricks")
                        continue
                    if not corner:
                        ship.set(cx + a, COURT - 1, z + b, "armour")
                    ship.set(cx + a, COURT, z + b, "brass")
                    for y in range(COURT + 1, COURT + 5):
                        ship.set(cx + a, y, z + b, "bars" if y in (COURT + 2, COURT + 3) and not corner else STONE)
                    ship.set(cx + a, COURT + 5, z + b, "brass" if corner else "red_nether_bricks")
                    up = "south" if b < 0 else "north" if b > 0 else "east" if a < 0 else "west"
                    ship.set(cx + a, COURT + 6, z + b, "red_nether_brick_stairs", facing=up)
            ship.set(cx, COURT + 7, z, "red_nether_bricks")
            ship.set(cx, COURT + 8, z, "bars")
            for y in (COURT + 1, COURT + 2):
                ship.remove(cx + (way[0] if cx < MID else -way[0]), y, z + way[1])
            for a, _, b in (DIRECTIONS[d] for d in HORIZONTAL):
                if (cx + a, COURT - 2, z + b) not in ship.cells and (cx + a, z + b) not in PLAN[COURT - 2]:
                    ship.put(cx + a, COURT - 2, z + b, "lamp", hanging="true")


def keep(ship):
    """The keep: a great eight-sided tower in two steps, each with a corbeled battlement, and the bridge under its crown."""
    def shaft(r, y0, y1, course):
        corners = {8: ((8, 3), (3, 8)), 5: ((5, 2), (2, 5))}[r]
        for y in range(y0, y1 + 1):
            for x, z in edge_cells(octagon(r)):
                ship.set(x, y, z, MASONRY if (abs(x - MID), abs(z - CZ)) in corners and y > COURT + 1 else course(y))

    def battlement(r, y):
        """Corbels under a brass rim, the roof, and merlons over it."""
        for x, z in octagon(r) - octagon(r - 1):
            facing = "south" if z < CZ - abs(x - MID) else "north" if z > CZ + abs(x - MID) else "east" if x < MID else "west"
            ship.set(x, y - 1, z, "deepslate_tile_stairs", facing=facing, half="top")
        lay(ship, octagon(r), y, lambda x, y, z: TILES if (x, z) in octagon(r - 2) - octagon(r - 3) else PAVING)
        for x, z in edge_cells(octagon(r)):
            ship.set(x, y, z, "brass")
            ship.put(x, y + 1, z, STONE)
            if (min(abs(x - MID), abs(z - CZ)) + 1) // 2 % 2 == 0:
                ship.put(x, y + 2, z, STONE)
            elif min(abs(x - MID), abs(z - CZ)) == 1:
                ship.put(x, y + 2, z, "lamp")
    shaft(8, COURT + 1, ROOF - 1, lambda y: "armour" if y == COURT + 1 else TILES if y < COURT + 4 else STONE)
    lay(ship, octagon(8), HALL, "dark_oak_planks")
    battlement(9, ROOF)
    shaft(5, ROOF + 1, CROWN - 1, lambda y: "glass" if y in (BRIDGE + 2, BRIDGE + 3) else STONE)
    lay(ship, octagon(5), BRIDGE, "dark_oak_planks")
    battlement(6, CROWN)
    for x, z in {(MID, CZ - 8), (MID, CZ + 8)}:
        for k in (-1, 0, 1):
            for y in range(COURT + 1, COURT + 4):
                ship.remove(x + k, y, z)
            ship.set(x + k, COURT + 3, z, "bars")
        for k in (-2, 2):
            for y in range(COURT + 1, COURT + 4):
                ship.set(x + k, y, z, "armour")
        for k in range(-2, 3):
            ship.set(x + k, COURT + 4, z, "brass")
    for d in range(-2, 3):
        for facing, x, z in (("north", MID + d, CZ - 8), ("south", MID + d, CZ + 8), ("west", MID - 8, CZ + d), ("east", MID + 8, CZ + d)):
            if d % 2:
                a, _, b = DIRECTIONS[facing]
                ship.put(x + a, HALL + 3, z + b, "red_wall_banner", facing=facing)
            else:
                for y in (HALL + 1, HALL + 2, HALL + 3):
                    ship.set(x, y, z, "glass" if y > HALL + 1 else "brass")


def casing(ship, steam):
    """The casing over the after engine hall: a skylight with lamps under its bars, that glows by night, and in the twin also the foot of her
    funnels."""
    plan = plan_box(MID - 4, MID + 4, 48, 58)
    for x, z in plan - edge_cells(plan):
        ship.remove(x, COURT, z)
    posts = {(x, z) for x in (MID - 4, MID, MID + 4) for z in (48, 53, 58)}
    for y in range(COURT + 1, COURT + 4):
        lay(ship, edge_cells(plan), y, lambda x, y, z: "black" if (x, z) in posts else "glass" if y > COURT + 1 else TILES)
    lay(ship, plan, COURT + 4, lambda x, y, z: "black" if (x, z) in edge_cells(plan) or (z - 48) % 3 == 0 else "glass")
    for x in both(MID - 3):
        for z in (51, 54, 57):
            ship.put(x, COURT + 3, z, "lamp", hanging="true")
    if steam:
        for z in (50, 56):
            lay(ship, plan_box(MID - 2, MID + 2, z - 2, z + 2), COURT + 4, "black", replace=True)
            ship.remove(MID, COURT + 4, z)
            funnel(ship, MID, COURT + 5, COURT + 11, z, collar="brass")


def engines(ship, steam):
    """The aether engine under the keep, and the turbine, or the twin's two steam engines in line, aft of it. Their ducts run aft under the
    galleries' floor and the workshop's to the jets: two rows in the transom, and a pair in each of the stern bastion's flanks."""
    up = LOWER + 1
    aether = drive(ship, "aether_engine_large", MID, up, 32)
    store(ship, "aether", MID + 2, up, 31)
    if steam:
        outlets = drive(ship, "steam_engine_medium", MID - 1, up, 48) + drive(ship, "steam_engine_medium", MID - 1, up, 54)
        store(ship, "steam", MID + 1, up, 53)
    else:
        outlets = drive(ship, "turbine_engine_large", MID, up, 49)
    store(ship, "steam" if steam else "turbine", MID + 3, up, 48)
    planks = "spruce_planks", "dark_oak_planks", MASONRY, "stripped_dark_oak"
    flanks = {(x, z) for z in (64, 66) for x in (*range(12, 15), *range(30, 33))}
    sides = {(x, UPPER, z) for x, z in flanks}
    high = {(x, 9, z) for x, z in PLAN[9] if z < 60 and x in (16, 17, 18) or 59 < z < 66 or x == MID and 59 < z < 73}
    high |= {(MID, y, 72) for y in range(9, 14)} | {(x, 13, 72) for x in range(18, 27)}
    low = {(x, 8, z) for x, z in PLAN[8] if x in (16, 17, 18) or z > 59} | {(x, 9, z) for x, z in flanks if z == 66}
    low |= {(x, y, z) for x in (17, 18) for y in range(up + 1, 12) for z in (52, 53, 54, 58)}
    low |= {(20, y, z) for y in (9, 10, 11) for z in (71, 72)} | {(x, y, 73) for x in range(18, 27) for y in (10, 11)}
    ports = [(11, UPPER, 64, "west"), (33, UPPER, 64, "east")], [(11, UPPER, 66, "west"), (33, UPPER, 66, "east")]
    plumb(ship, "aether", aether, [(x, 13, 74, "south") for x in (19, 22, 25)] + ports[0], through=planks, inside=high | sides)
    aft = [(x, 11, 74, "south") for x in ((19, 21, 23, 25) if steam else (19, 22, 25))]
    plumb(ship, "steam" if steam else "turbine", outlets, aft + ports[1], through=planks, inside=low | sides)


# ---- below the courts ----------------------------------------------------------------------------------------------------

def cistern(ship):
    """The cistern in the wedge, under the aether engine: a causeway crosses it both ways between the pillars that carry the hall above."""
    for y in range(LOWER):
        lay(ship, {p for p in PLAN[y] if p[1] in (WEIR, SLUICE)}, y, MASONRY)
    plan = {p for p in PLAN[0] if WEIR < p[1] < SLUICE}
    lay(ship, plan, 0, lambda x, y, z: PAVING if abs(x - MID) < 2 or abs(z - CZ) < 2 else "blue_stained_glass")
    for a, z in (20, 33), (18, 35), (18, 39), (19, 43):
        for x in both(a):
            ship.set(x, 0, z, "sea_lantern")
    for x, z in [(x, z) for x in both(18) for z in (34, 40)]:
        for y in range(1, LOWER):
            if (x, y, z) not in ship.cells:
                ship.set(x, y, z, "polished_basalt" if 1 < y < LOWER - 1 else MASONRY)
    flight(ship, MID + 1, 1, 40, "south", 5, STEPS, wide=3, under="soffit")
    rails(ship, [(x, z) for x in (MID - 2, MID + 2) for z in range(39, 45)] + [(x, 39) for x in range(MID - 1, MID + 2)], LOWER + 1)


def stores(ship):
    """The fore stores: barrels along the walls and under nets, straw to starboard, and a clear wall forward for the garrison's own chests; the
    stair up to the mess."""
    up = LOWER + 1
    for z in range(23, 26):
        for x in (18, 19):
            for y in (up, up + 1):
                ship.put(x, y, z, "barrel", facing="north" if (x + z) % 2 else "up")
        for x in (24, 25):
            ship.put(x, up, z, "hay_block", axis="x" if z == 24 else "z")
    for z in (24, 25):
        ship.put(25, up + 1, z, "hay_block")
    for x in (18, 19):
        for y in (up, up + 1):
            ship.put(x, y, 22, "net", facing="north")
    for z in (17, 18, 19, 20):
        for x in both(inside(ship, up, z)):
            ship.put(x, up, z, "barrel", facing="east" if x < MID else "west")
    for z in (22, 24, 26):
        x = inside(ship, up, z)
        for y in (up, up + 1):
            ship.put(x, y, z, "barrel", facing="east")
    flight(ship, 28, up, 26, "north", 5, "dark_oak_stairs", under="soffit")
    door(ship, MID, up, HEART, "south", "dark_oak")
    for x, z in ((MID, 12), (MID, 17), (18, 20), (26, 20), (17, 26), (26, 26)):
        lamp(ship, x, up + 2, z)


def aether_hall(ship):
    """The hall of the aether engine: stabilizers in its four corners, a magazine behind an arcade at each side, and stairs to the gallery, where
    the surgeon's door is to port and the armory's to starboard."""
    up = LOWER + 1
    for x in both(14):
        for z in (30, 44):
            ship.put(x, up, z, "stabiliser")
        for z in (33, 37, 41):
            for y in range(up, UPPER):
                ship.put(x, y, z, "stripped_dark_oak_log")
    for x in both(13):
        flight(ship, x, up, 42, "north", 5, "dark_oak_stairs", under="soffit")
    for z in (33, 34, 40, 41):
        for x in both(inside(ship, up, z)):
            for y in (up, up + 1):
                ship.put(x, y, z, "barrel", facing="east" if x < MID else "west")
    for z in (32, 42):
        for x in both(11):
            ship.put(x, up, z, "barrel", facing="up")
    for x in both(inside(ship, up, CZ)):
        ship.put(x, up, CZ, "amethyst_block")
        ship.put(x, up + 1, CZ, "lamp")
    for z in (CZ - 1, CZ + 1):
        for x in both(inside(ship, up, z)):
            ship.put(x, up, z, "chest" if x < MID else "barrel", facing="east" if x < MID else "west")
    door(ship, MID, up, AFTER, "south", "dark_oak")
    # the aftermost lamp to port hangs beside the engine's fuel line, which runs under the ceiling there
    for x, z in [(16, 30), (28, 30), (17, 43), (28, 43)] + [(x, z) for x in both(10) for z in (34, 40)]:
        lamp(ship, x, up + 2, z)
    deck = UPPER + 1
    rails(ship, [(x, z) for x in both(14) for z in range(31, 42)] + [(x, z) for x in range(15, 30) for z in (30, 42)]
          + [(x, z) for x in both(12) for z in range(39, 42)] + [(x, 42) for x in both(13)], deck)
    flight(ship, 19, deck, 44, "north", 5, "dark_oak_stairs", under="soffit")
    door(ship, MID, deck, HEART, "south", "dark_oak")
    door(ship, MID, deck, AFTER, "south", "dark_oak")
    # the surgeon's door, with white carpet before it, and the armory's, with red, each between two lamps on brackets and two windows
    for x in both(9):
        door(ship, x, deck, CZ, "west" if x < MID else "east", "dark_oak")
        for k in (1, 2):
            ship.put(x + k if x < MID else x - k, deck, CZ, "white_carpet" if x < MID else "red_carpet")
        for z in (34, 35, 39, 40):
            for y in (deck + 1, deck + 2):
                ship.set(x, y, z, "glass_pane")
    for x in both(10):
        for z in (CZ - 1, CZ + 1):
            ship.put(x, deck + 3, z, "dark_fence")
            ship.put(x, deck + 2, z, "lamp", hanging="true")
    for x in both(12):
        for z in (33, 41):
            ship.put(x, WALK - 1, z, "chain")
            ship.put(x, WALK - 2, z, "lamp", hanging="true")


def after_hall(ship, steam):
    """The after engine hall under its skylight, with the gallery round it; and aft of the engines, under the workshop, a store and the lock-up."""
    up, deck = LOWER + 1, UPPER + 1
    door(ship, MID, deck, STERN, "south", "dark_oak")
    rails(ship, [(x, z) for x in both(16) for z in range(48, 58)] + [(x, z) for x in range(17, 28) for z in (48, 57)], deck)
    if not steam:
        for x, tool in ((19, "blast_furnace"), (20, "furnace"), (24, "smithing_table"), (25, "anvil")):
            ship.put(x, up, 58, tool, **({"facing": "north"} if tool != "smithing_table" else {}))
    for z in (49, 50, 54):
        for x in both(inside(ship, deck, z)):
            ship.put(x, deck, z, "barrel", facing="east" if x < MID else "west")
    for x in both(14):
        for z in (50, 55):
            lamp(ship, x, deck + 2, z)
    for z in (61, 62):
        for x in both(inside(ship, up, z)):
            ship.put(x, up, z, "barrel", facing="east" if x < MID else "west")
    for x in both(19):
        for z in (47, 60):
            lamp(ship, x, up + 1, z)
    # the lock-up, behind its grille
    for x in range(16, 29):
        for y in (up, up + 1):
            if x != MID:
                ship.put(x, y, 66, "dark_fence")
    door(ship, MID, up, 66, "south", "dark_oak")
    for x in both(18):
        ship.put(x, up, 68, "hay_block", axis="x")
        for y in (LOWER + 3, LOWER + 4):
            ship.put(x + (2 if x < MID else -2), y, 68, "chain")
        lamp(ship, x + (1 if x < MID else -1), up + 1, 67)


def barracks(ship):
    """The barracks in the bow: twelve bunks in two tiers against the bulkhead, a locker between each pair, a long table in the angle of the walls,
    and a small one for cards at each side."""
    up = UPPER + 1
    for x in (14, 16, 18, 26, 28, 30):
        for y in (up, up + 2):
            bunk(ship, x, y, 13, "south", "red")
        for z in (13, 14):
            ship.put(x, up + 1, z, "dark_oak_slab", type="top")
    for x in (15, 17, 27, 29):
        ship.put(x, up, 14, "barrel", facing="north")
        ship.put(x, up + 1, 14, "barrel", facing="north")
    door(ship, MID, up, FORE, "south", "dark_oak")
    for z in (6, 7, 8, 9):
        ship.put(MID, up, z, "dark_oak_slab", type="top")
        for x in both(MID - 1):
            ship.put(x, up, z, "dark_oak_stairs", facing="west" if x < MID else "east")
    ship.put(MID, up + 1, 7, "candle", candles=3, lit="true")
    for x, z in ((MID, 5), (MID, 9), (18, 10), (26, 10)):
        lamp(ship, x, up + 2, z)
    for x, z in plan_box(19, 25, 10, 12) | {(MID, 13), (MID, 14)}:
        ship.put(x, up, z, "black_carpet" if z in (10, 12) or x in (19, 25) else "red_carpet")
    for x in both(20):
        ship.put(x, up + 2, 14, "red_wall_banner", facing="north")
    for x in both(16):
        ship.put(x, up, 10, "dark_fence")
        ship.put(x, up + 1, 10, "red_carpet")
        for k, back in ((-1, "west"), (1, "east")):
            ship.put(x + k, up, 10, "dark_oak_stairs", facing=back)


def mess(ship):
    """The mess under the fore court: two long tables under racks with lamps; the kitchen and the tap to port; the stairs, the hearth and a table
    for cards to starboard; and a postern in the curtain wall each side, with a lamp beside it, over its ladder to the ground."""
    up = UPPER + 1
    # the tables, and the runners between them and to the posterns
    for x, back in ((19, "west"), (21, "east"), (23, "west"), (25, "east")):
        for z in range(18, 24):
            ship.put(x, up, z, "dark_oak_stairs", facing=back)
    for x in (20, 24):
        for z in range(18, 24):
            ship.put(x, up, z, "spruce_slab", type="top")
            ship.put(x, up + 3, z, "dark_fence")
        for z in (19, 22):
            ship.put(x, up + 1, z, "candle", candles=2 + z % 2, lit="true")
            lamp(ship, x, up + 2, z)
    for x, z in {(MID, z) for z in range(16, 28)} | {(x, 21) for x in (*range(13, 19), *range(26, 32))}:
        ship.put(x, up, z, "red_carpet")
    # the kitchen
    for x, what in ((11, "barrel"), (12, "smoker"), (13, "furnace"), (14, "smoker"), (15, "crafting_table"), (16, "barrel"), (17, "barrel")):
        ship.put(x, up, 27, what, **({} if what == "crafting_table" else {"facing": "north"}))
    for x in (12, 13, 14):
        for y in (up + 1, up + 2):
            ship.put(x, y, 27, MASONRY)
    for x in (16, 17):
        ship.put(x, up + 2, 27, "barrel", facing="north")
    for x, what in ((13, "barrel"), (14, "spruce_slab"), (15, "spruce_slab"), (16, "barrel")):
        ship.put(x, up, 24, what, **({"facing": "up"} if what == "barrel" else {"type": "top"}))
    for x, what in ((15, "candle"), (13, "flower_pot")):
        ship.put(x, up + 1, 24, what)
    # the tap
    for x in (15, 16, 17):
        for y in (up, up + 1):
            ship.put(x, y, 16, "barrel", facing="south")
        ship.put(x, up, 18, "dark_oak_slab", type="top")
    ship.put(15, up + 1, 18, "candle", candles=3, lit="true")
    ship.put(17, up + 1, 18, "flower_pot")
    # the stairs, the hearth and the table for cards
    flight(ship, 28, up, 26, "north", 5, "dark_oak_stairs", under="soffit")
    rails(ship, [(x, z) for x in (27, 29) for z in (23, 24, 25)], up)
    hearth(ship, 32, up, 27)
    ship.put(28, up, 17, "dark_fence")
    ship.put(28, up + 1, 17, "red_carpet")
    for x, back in ((27, "west"), (29, "east")):
        ship.put(x, up, 17, "dark_oak_stairs", facing=back)
    ship.put(30, up, 16, "jukebox")
    for x, z in ((13, 25), (16, 25), (16, 17), (28, 17), (31, 25)):
        lamp(ship, x, up + 2, z)
    # the posterns
    for x in both(12):
        out_by = -1 if x < MID else 1
        door(ship, x, up, 21, "east" if x < MID else "west", "dark_oak")
        ladder(ship, x + 2 * out_by, -DEPTH, up - 1, 21, "west" if x < MID else "east")
        ship.set(x + out_by, UPPER, 21, "brass")
        for k in (-1, 0, 1):
            ship.set(x + out_by, up + 2, 21 + k, "brass")
        ship.set(x + 2 * out_by, up + 2, 21, "brass")
        ship.put(x + out_by, up + 1, 22, "lamp", hanging="true")


def hearth(ship, x, y, z):
    """A hearth against the wall aft of it, banked down to its embers, with its flue up to the ceiling, and a bench in the warm."""
    for k in (-1, 1):
        for up in (y, y + 1):
            ship.put(x + k, up, z, MASONRY)
    ship.put(x, y, z, "magma_block")
    ship.put(x, y + 1, z, "bars")
    for k in (-1, 0, 1):
        ship.put(x + k, y + 2, z, "polished_blackstone_brick_stairs" if k else MASONRY, **({"facing": "east" if k < 0 else "west"} if k else {}))
    for up in range(y + 3, WALK):
        ship.put(x, up, z, MASONRY)
    for c in (z - 3, z - 2):
        ship.put(x + 1, y, c, "dark_oak_stairs", facing="east")
    for a, c in {(a, c) for a in (x - 1, x) for c in (z - 3, z - 2, z - 1)}:
        ship.put(a, y, c, "red_carpet")


def surgeon(ship):
    """The surgeon's room in the port bastion: two beds in the salient, cupboards of physic along the walls, and the desk beside the door."""
    up = UPPER + 1
    for z in (35, 38):
        bunk(ship, 5, up, z + (z > CZ), "west")
    for x, z in ((8, 40), (8, 41), (7, 41), (3, CZ)):
        ship.put(x, up, z, "barrel", facing="up")
    for z in (34, 35):
        ship.put(8, up, z, "dark_oak_slab", type="top")
    for y in (up, up + 1):
        ship.put(8, y, 33, "bookshelf")
    ship.put(8, up + 1, 34, "brewing_stand")
    ship.put(8, up + 1, 35, "candle", candles=3, lit="true")
    ship.put(7, up, 34, "seat", facing="east")
    ship.put(3, up + 1, CZ, "candle", candles=2, lit="true")
    for x in range(4, 9):
        ship.put(x, up, CZ, "white_carpet")
    for z in (33, 34, 40, 41):
        x = inside(ship, up, z)
        ship.put(x, up, z, "barrel", facing="east")
        if z in (34, 40):
            ship.put(x, up + 1, z, "bookshelf")
        else:
            ship.put(x, up + 1, z, "candle", candles=3, lit="true")
    for z in (33, CZ, 41):
        lamp(ship, 6, up + 2, z)


def armoury(ship):
    """The armory in the starboard bastion: pikes at both sides of the door between the armorer's tools, and shot in barrels by the target in
    the salient."""
    up = UPPER + 1
    for y in (up, up + 1):
        ship.put(42, y, CZ, "target")
    for z in (35, 36, 38, 39):
        ship.put(36, up, z, "dark_fence")
        ship.put(36, up + 1, z, "lightning_rod")
    for z, what in ((33, "smithing_table"), (34, "anvil"), (40, "grindstone"), (41, "chest")):
        ship.put(36, up, z, what, **({} if what == "smithing_table" else {"facing": "east"}))
    for z in (35, 36, 38, 39):
        ship.put(44 - inside(ship, up, z), up, z, "barrel", facing="up" if z in (36, 38) else "west")
    for x in range(36, 42):
        ship.put(x, up, CZ, "red_carpet")
    for z in (33, CZ, 41):
        lamp(ship, 38, up + 2, z)


def workshop(ship):
    """The workshop in the stern bastion, under the aether ducts: a long bench down the middle, timber to port, an airscrew on its
    stand to starboard, stores along the bulkhead and tools in the shoulders."""
    up = UPPER + 1
    for z in (63, 66, 68):
        ship.put(MID, up, z, "dark_oak_slab", type="top")
    for z, what in ((64, "crafting_table"), (65, "stonecutter"), (67, "smithing_table")):
        ship.put(MID, up, z, what, **({"facing": "west"} if what == "stonecutter" else {}))
    for z in (63, 66):
        ship.put(MID, up + 1, z, "candle", candles=3, lit="true")
    for x in (14, 15, 16, 28, 29, 30):
        ship.put(x, up, 60, "barrel", facing="south")
    for x in (14, 30):
        ship.put(x, up + 1, 60, "barrel", facing="south")
    for x, what in ((15, "anvil"), (16, "blast_furnace"), (17, "furnace"), (27, "loom"), (28, "cartography_table"), (29, "grindstone")):
        ship.put(x, up, 68, what, **({} if what == "cartography_table" else {"facing": "north"}))
    for x, y in ((13, up), (14, up), (15, up), (13, up + 1), (14, up + 1)):
        for z in (62, 63, 64):
            if (x, y, z) not in ship.cells:
                ship.put(x, y, z, "stripped_spruce_log" if (x + y) % 2 else "stripped_dark_oak_log", axis="z")
    for x, y, what in ((28, up, "stripped_dark_oak_log"), (28, up + 1, "brass")):
        ship.put(x, y, 64, what)
    for x, y in ((26, up + 1), (27, up + 1), (29, up + 1), (30, up + 1), (28, up + 2), (28, up + 3)):
        ship.put(x, y, 64, "dark_oak_trapdoor", facing="south", half="bottom", open="true")
    for x, z in ((MID, 63), (MID, 69), (16, 65), (28, 65)):
        lamp(ship, x, up + 2, z)


# ---- the courts and the keep's rooms -------------------------------------------------------------------------------------

def courts(ship):
    """What stands under the open sky: in the fore court the well, a bench, kitchen beds and the steps to the ramparts; along the casing aft a bed at
    each side; benches on the ramparts, straw butts on the stern terrace, planters on the keep's roof, and the lanterns."""
    up = COURT + 1
    # the well, under its little roof
    post = {"up": "true", "waterlogged": "false", **{d: "none" for d in HORIZONTAL}}
    for x, z in plan_box(21, 23, 22, 24):
        if x != 22 and z != 23:
            ship.put(x, up, z, STONE)
            for y in (up + 1, up + 2):
                ship.put(x, y, z, "stone_brick_wall", **post)
        elif (x, z) != (22, 23):
            ship.put(x, up, z, "stone_brick_slab", type="top")
        ship.put(x, up + 3, z, "red_nether_bricks" if (x, z) == (22, 23) else "red_nether_brick_slab")
    ship.set(22, COURT, 23, "blue_stained_glass")
    ship.put(22, up + 2, 23, "chain")
    ship.put(22, up + 1, 23, "lamp", hanging="true")
    # the fore court
    flight(ship, MID - 1, up, 19, "north", 2, STONE_STEPS, wide=3, under=STONE)
    rails(ship, [(x, z) for x in (27, 29) for z in range(22, 26)] + [(x, 26) for x in (27, 28, 29)], up)
    for z in (23, 24):
        ship.put(26, up, z, STONE_STEPS, facing="east")
    garden(ship, plan_box(15, 17, 20, 26), up, rim="dark_oak_trapdoor", blooms=[(15, 20, "poppy"), (17, 26, "azure_bluet"), (15, 26, "cornflower")])
    garden(ship, plan_box(26, 29, 18, 19), up, rim="dark_oak_trapdoor", blooms=[(26, 18, "azure_bluet"), (29, 18, "poppy")])
    for x, z in ((16, 28), (25, 20)):
        ship.put(x, up, z, "composter")
    ship.put(17, up, 28, "barrel", facing="up")
    # the court round the casing
    for x in both(15):
        ship.put(x, up, 47, "composter")
        ship.put(x, up, 54, "barrel", facing="up")
        garden(ship, {(x, z) for z in range(48, 54)}, up, rim="dark_oak_trapdoor", blooms=[(x, 48, "cornflower"), (x, 53, "poppy")])
    for x in (16, 28):
        flight(ship, x, up, 55, "south", 2, STONE_STEPS, under=STONE)
    # the ramparts, the terraces and the keep's roof
    for x in both(14):
        for z in (23, 24, 50, 51):
            ship.put(x, WALK + 1, z, STONE_STEPS, facing="east" if x < MID else "west")
        garden(ship, {(x, z) for z in range(35, 40)}, ROOF + 1, "moss_block", rim="dark_oak_trapdoor",
               blooms=[(x, z, ("azalea", "poppy", "flowering_azalea", "red_tulip", "azalea")[z - 35]) for z in range(35, 40)])
    for x in both(18):
        for y, z in ((up, 70), (up, 71), (up + 1, 71)):
            ship.put(x, y, z, "hay_block")
        ship.put(x, up + 1, 70, "target")
    ship.put(MID, up, 6, "clamp", facing="north")
    ship.put(MID, up, 69, "clamp", facing="south")
    for x, z in ((17, 8), (17, 66), (5, 34), (5, 40)):
        for at in both(x):
            ship.put(at, up, z, "barrel", facing="up")
            ship.put(at, up + 1, z, "hull_lantern")
    for x, y, z in ((18, up, 28), (18, up, 46), (14, WALK + 1, 33), (14, WALK + 1, 41), (14, WALK + 3, 16), (14, WALK + 3, 58),
                    (17, ROOF + 1, 32), (17, ROOF + 1, 42)):
        for at in both(x):
            ship.put(at, y, z, "hull_lantern")


def keep_rooms(ship):
    """In the keep, from the ground up: the great hall, with a glass floor over the aether engine; the commander's hall; the watch room, with a
    berth under the stairs and a flag locker, that opens on the roof of the first step; the bridge; and the crown, with a spyglass, the bell
    and two benches."""
    # the great hall
    up = COURT + 1
    lay(ship, plan_box(20, 24, 33, 37), COURT, "glass", replace=True)
    for x in (18, 26):
        for z in (33, 39):
            for y in range(up, HALL):
                ship.put(x, y, z, "polished_basalt" if up < y < HALL - 1 else MASONRY)
    for x, z in {(x, z) for x in range(19, 26) for z in range(30, 45)} - plan_box(20, 24, 33, 37):
        if x in (19, 25) and 32 < z < 38 or abs(x - MID) < 2 or z in (32, 38):
            if (x, up, z) not in ship.cells:
                ship.put(x, up, z, "red_carpet")
    for z in (35, 37, 39):
        ship.put(15, up, z, "dark_oak_stairs", facing="west")
    for z in (36, 38):
        ship.put(15, up, z, "dark_oak_slab", type="top")
        ship.put(15, up + 1, z, "candle", candles=2, lit="true")
    for x in both(18):
        for z in (33, 39):
            ship.put(x + (1 if x < MID else -1), up + 2, z, "red_wall_banner", facing="east" if x < MID else "west")
        lamp(ship, x, up + 2, 36)
        ship.put(x, up, 32, "dark_oak_stairs", facing="north")
    for x in both(19):
        ship.put(x, up, 31, "dark_oak_stairs", facing="north")
    for x in both(20):
        for z in (31, 43):
            lamp(ship, x, up + 2, z)
    flight(ship, 28, up, 39, "north", 5, "dark_oak_stairs", under="soffit")
    rails(ship, [(18, z) for z in range(41, 44)] + [(20, z) for z in range(41, 44)], up)
    # the commander's hall
    up = HALL + 1
    rails(ship, [(27, z) for z in range(35, 40)], up)
    flight(ship, 25, up, 41, "north", 5, "dark_oak_stairs", under="soffit")
    for z in range(34, 40):
        ship.put(MID, up, z, "chart_table" if z == 36 else "dark_oak_slab", **({"facing": "east"} if z == 36 else {"type": "top"}))
        for x in both(MID - 1):
            if z not in (34, 39):
                ship.put(x, up, z, "seat", facing="east" if x < MID else "west")
    ship.put(MID, up + 1, 38, "candle", candles=4, lit="true")
    bunk(ship, 16, up, 38, "south", "red")
    for z in (35, 36, 37):
        for y in (up, up + 1):
            ship.put(15, y, z, "bookshelf")
    for x, what in ((19, "chest"), (20, "barrel"), (24, "lectern")):
        ship.put(x, up, 31, what, facing="south")
    for x, z in plan_box(18, 24, 32, 42, 2):
        if (x, up, z) not in ship.cells:
            ship.put(x, up, z, "red_carpet")
    for x, z in ((18, CZ), (MID, 33), (MID, 41)):
        lamp(ship, x, up + 2, z)
    # the watch room
    up = ROOF + 1
    flight(ship, 19, up, 39, "north", 4, "dark_oak_stairs", under="soffit")
    ship.set(19, up, 39, "dark_oak_stairs", facing="west")      # its first step turned to the room, as the wall stands close behind it
    rails(ship, [(24, 38), (24, 39)], up)
    for z, facing in ((CZ - 5, "north"), (CZ + 5, "south")):
        door(ship, MID, up, z, facing, "dark_oak")
        for x in both(MID - 1):
            ship.set(x, up + 1, z, "glass")
    for z in (36, 38):
        for x in both(17):
            ship.set(x, up + 1, z, "glass")
    bunk(ship, 18, up, 37, "south", "red")
    ship.put(18, up, 36, "barrel", facing="up")
    ship.put(18, up + 1, 36, "candle", candles=2, lit="true")
    for z in (36, 37, 38):
        ship.put(26, up, z, "barrel", facing="west")
        ship.put(26, up + 1, z, "flag", facing="west")
    ship.put(MID, up, CZ, "spruce_slab", type="top")
    ship.put(MID, up + 1, CZ, "candle", candles=3, lit="true")
    for z in (CZ - 1, CZ + 1):
        ship.put(MID, up, z, "dark_oak_stairs", facing="north" if z < CZ else "south")
    ship.put(20, up, 34, "lectern", facing="south")
    for x in (21, 23):
        lamp(ship, x, up + 1, 34)
    # the bridge
    up = BRIDGE + 1
    bridge(ship, MID, up, CZ - 3, telegraph=1, panel=(MID - 1, up, CZ - 4), chart=(25, up, CZ, "west"))
    ship.put(MID + 1, up, CZ - 4, "panel", facing="south")
    for z in (CZ - 1, CZ + 1):
        ship.put(26, up, z, "seat", facing="west")
    for x, z in {(MID, z) for z in range(35, 41)} | {(x, 35) for x in range(19, MID)}:
        ship.put(x, up, z, "red_carpet")
    rails(ship, [(20, z) for z in range(36, 40)], up)
    ship.put(24, up, 40, "bookshelf")
    ship.put(24, up + 1, 40, "candle", candles=3, lit="true")
    ship.put(20, up, 40, "barrel", facing="north")
    ship.put(20, up + 1, 40, "flag", facing="north")
    ladder(ship, MID, up, CROWN, CZ + 4, "north")
    for x, z in ((MID, CZ), (MID - 3, CZ - 2), (MID + 3, CZ - 2), (MID - 3, CZ + 2), (MID + 3, CZ + 2)):
        lamp(ship, x, up + 1, z)
    # the crown
    ship.put(MID + 1, CROWN + 1, CZ, "bell", facing="east")
    ship.put(MID - 1, CROWN + 1, CZ - 1, "dark_fence")                  # the telescope, under the masthead's floor
    ship.put(MID - 1, CROWN + 2, CZ - 1, "lightning_rod", facing="north")
    for z in (CZ - 1, CZ):
        for x in both(MID - 5):
            ship.put(x, CROWN + 1, z, "dark_oak_stairs", facing="west" if x < MID else "east")


def signal_mast(ship):
    """The signal mast on the crown: a railed fighting top, the yard with its lights and signals, and the fort's red colors flying aft."""
    for y in range(CROWN + 1, TOP + 1):
        ship.put(MID, y, CZ, "dark_oak_log")
    for x, z in plan_box(MID - 1, MID + 1, CZ - 1, CZ + 1) - {(MID, CZ)}:
        ship.put(x, CROWN + 3, z, "dark_oak_stairs", half="top", facing="east" if x < MID else "west" if x > MID else "south" if z < CZ else "north")
        ship.put(x, CROWN + 4, z, "railing")
    for x in range(MID - 4, MID + 5):
        ship.set(x, TOP - 1, CZ, "dark_oak_log", axis="x")
    for x in both(MID - 4):
        ship.put(x, TOP, CZ, "red_light" if x < MID else "green_light")
        ship.put(x, TOP - 2, CZ, "lamp", hanging="true")
    for x in both(MID - 2):
        ship.put(x, TOP, CZ, "flag")
    for z in range(CZ + 1, CZ + 12):
        for y in range(TOP - 1 if z == CZ + 1 else TOP - 2 - (z > CZ + 5), TOP + 1 - (z > CZ + 5)):
            middle = y == TOP - 1 - (z > CZ + 5)
            if not (middle and z > CZ + 9):
                ship.put(MID, y, z, "black_wool" if middle else "red_wool")
    ship.put(MID, TOP + 1, CZ, "pennant")


def colours(ship):
    """Her figurehead, a dragon on a brass shelf at the bow; dark red banners along the walls; and a searchlight in every salient."""
    for y in (12, 13, 14):
        for x in range(MID - 1, MID + 2):
            ship.remove(x, y, 0)
    for x in range(MID - 1, MID + 2):
        ship.set(x, 11, 0, "brass")
    ship.put(MID, 13, 0, "figurehead", design="dragon")
    for x, z, facing in ((MID, 1, "north"), (MID, 73, "south"), (1, CZ, "west"), (43, CZ, "east")):
        ship.set(x, COURT + 1, z, "brass")
        ship.set(x, COURT + 2, z, "searchlight", facing=facing)
    for z in (3, 7, 31, 43, 71):
        x = min(a for a, c in PLAN[14] if c == z) - 1
        ship.put(x, 14, z, "red_wall_banner", facing="west")
        ship.put(44 - x, 14, z, "red_wall_banner", facing="east")


def transom(ship):
    """The stern: the jets in brass pilasters on black plating, aether over exhaust or steam; the rudder on its brass-bound skeg under
    them; and in the flanks the side jets, with the ship's name over them."""
    jets = {(x, y) for x in range(18, 27) for y in range(10, 15) if ship.at(x, y, 74).endswith("_jet")}
    for y in range(10, 15):
        for x in range(18, 27):
            if (x, y) not in jets:
                pilaster = x in (19, 22, 25) and (y > 11 or (22, 11) in jets)
                ship.set(x, y, 74, "brass" if pilaster else "armour" if x in (18, 26) else "black")
    for z in range(66, 74):
        for y in range(max(3, 6 - (z - 65) // 2), 9):
            if (MID, z) not in PLAN[y]:
                ship.put(MID, y, z, "brass" if z == 73 or (MID, y - 1, z) not in ship.cells and y == max(3, 6 - (z - 65) // 2) else "armour")
    for y in (4, 6):
        ship.put(MID, y, 74, "rudder")
    for x, facing in ((11, "west"), (33, "east")):
        ship.put(x, 12, 65, "nameplate", facing=facing)
        for z in (63, 65, 67):
            ship.set(x, 10, z, "brass")
    ship.put(MID, 15, 74, "brass")


def hollow(ship):
    """Leaves out the blocks that are walled in on every side, where nobody sees them, one high and only where the masonry close round them holds
    without them."""
    walling = {material(n)[0] for n in (MASONRY, TILES, PAVING, STONE, "spruce_planks", "dark_oak_planks", "stripped_dark_oak_log", "brass", "black",
                                        "andesite", "cobblestone", "tuff", "stone", "armour", "lift",
                                        "skydock:turbine_engine_large", "skydock:aether_engine_large")}
    core, gone = {b for b in walling if b.startswith("minecraft:") or b == material("brass")[0]}, set()

    def beside(p):
        return {(p[0] + a, p[1] + b, p[2] + c) for a, b, c in DIRECTIONS.values()}
    for p in sorted(p for p in ship.cells if ship.at(*p) in core):
        around = beside(p) - {q for q in gone if q[1] == p[1]}
        if any(ship.at(*q) not in walling for q in around):
            continue
        reached = {next(iter(around))}
        queue = list(reached)
        for q in queue:
            near = {n for n in beside(q) - reached - {p} if math.dist(n, p) < 4 and ship.at(*n) in walling}
            reached |= near
            queue += near
        if around <= reached:
            ship.remove(*p)
            gone.add(p)


def tie(ship):
    """Joins every piece of the shell that touches the rest along an edge only, with a block in the corner inside."""
    def pieces():
        left, found = {p for p, c in ship.cells.items() if not (c[2] or decorative(c[0]))}, []
        while left:
            piece = more = [left.pop()]
            for x, y, z in more:
                for d in DIRECTIONS.values():
                    n = (x + d[0], y + d[1], z + d[2])
                    if n in left:
                        left.remove(n)
                        more.append(n)
            found.append(set(piece))
        return sorted(found, key=len, reverse=True)

    def beside(p):
        return {(p[0] + d[0], p[1] + d[1], p[2] + d[2]) for d in DIRECTIONS.values()}
    main, *rest = pieces()
    for piece in rest:
        corners = [(x, y, z) for p in piece for x, y, z in beside(p)
                   if (x, y, z) not in ship.cells and -DEPTH <= y < COURT and (x, z) in PLAN[y] and beside((x, y, z)) & main]
        if corners:
            corner = min(corners, key=lambda c: (-STAR.at[(c[0], c[2])][0], c))
            ship.put(*corner, ROCK(*corner) if corner[1] < LOWER else TILES)
        main |= piece
