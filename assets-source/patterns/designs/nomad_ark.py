"""The Nomad Ark: a whole village that packed up and left, on a round-bellied wooden hull as broad as a hill, with painted eyes at the bow.

Three terraces climb from the bow and from the stern to a green in the middle: the low fields inside the gunwale, the high fields, and the
green, where a windmill turns over a red barn, a forge with a tall chimney, three crooked cottages and a well. Stone walls hold the terraces,
stairs join them, and a boarded lane runs right round the ship behind the gunwale. The bridge is the upper floor of the high house at the
front, over the pilot's room, and looks out over the bow.

The hill is hollow. The hall, the village's common room, lies under the green, its windows and doors on the lanes, with the bakery along one
side. A stair goes down from it into the hold, a gangway climbs forward to the pilot's room, and aft it opens on a balcony over the engine,
with a ladder down. The hold runs between two glazed bulkheads, from the root cellar in the bow to the engine under the stern terraces.
Behind the engine, up a stair of its own and down a ladder from the after lane, lies the stern cabin, with a glazed gallery above the jets.

Three long gasbags in patched canvas hang from davits along each flank, and in the gaps between them stand pods of aether envelope under
timber landings: the rope ladders climb to the after pair, and under the forward pair the boarding ramps let down from ports in the hold. A lamp
burns over each eye, the stem ends in a curl with a lantern in it, and a patchwork ensign flies over the stern.

The hull fills its own box, 47 wide, in which every column is measured; the bags hang two cells farther out, and widen() makes room for them."""
from shipkit import *

CX, MID, LENGTH = 23.5, 23, 77                          # the ship's middle, its middle column, and its length
LANE, FIELD, GREEN, BRIDGE = 10, 13, 16, 18             # the floors: the lane and the low fields, the high fields, the green, the bridge
CELLAR, HALL, YARD, SHAFT, CABIN = 19, 31, 45, 49, 64   # rows: the cellar's bulkhead, the hall fore and aft, the engine's bulkhead, the stern cabin
BAGS, GAPS, AXIS = (12, 32, 52), (30, 50), 2.5          # the first row of each gasbag, 17 long; the gaps between them; their middle, to port
CREAM, TIMBER, OCHRE, RED = "smooth_sandstone", "dark_oak_log", "yellow_terracotta", "red_terracotta"
GILT, MUD = "stripped_birch_wood", "packed_mud"         # the gunwale; trodden paths
EYE = (12.9, 7.5)                                       # the middle of the eye: how far off the stem on the slant of the bow, and how high
STONE = blend(("mossy_cobblestone", .45), ("cobblestone", .3), "mossy_stone_bricks")
BUSH = "flowering_azalea_leaves"
WILD = ("poppy", "fern", "oxeye_daisy", "cornflower", "fern", "dandelion", "allium", "azure_bluet")

# Half the width of the high fields and of the green, over the ship's length.
UPPER = curve((17, 0), (17.4, 4.5), (19, 7.6), (22, 10.4), (26, 12.2), (29, 12.5), (54, 12.5), (58, 12), (62, 9.8), (64, 7.4), (65.6, 4.5), (66, 0))
TOP = curve((25, 0), (25.4, 5), (26.5, 8.5), (28.5, 11), (31, 12.3), (33, 12.5), (50, 12.5), (53, 11.6), (55.5, 8.8), (56.6, 5), (57, 0))


def build(steam=False):
    ship = Ship("nomad_ark", "dreadnought", (47, 41, LENGTH))
    hull = lay_hull(ship)
    hill(ship, hull)
    bags = gasbags(ship, hull)
    mirror(ship)
    ways(ship)
    hall(ship)
    hold(ship, hull)
    side_ports(ship)
    cellar(ship, hull)
    stern_cabin(ship, hull)
    engine_hall(ship, hull)
    glaze(ship, hull)
    panel(ship, hull)
    high_house(ship)
    windmill(ship, MID, GREEN + 1, 47)
    barn(ship)
    cottages(ship)
    forge(ship)
    green(ship)
    fields(ship, hull)
    ceilings(ship, hull)
    stern(ship, hull)
    trim(ship, hull)
    gas(ship, bags + [{(46 - x, y, z) for x, y, z in room} for room in bags], 1.72)
    light(ship)
    hollow(ship)
    widen(ship, 2)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 46 - x


def stock(ship, y, *things):
    """Stands things on row y: each (x, z, name) or (x, z, name, facing)."""
    for x, z, name, *facing in things:
        ship.put(x, y, z, name, **({"facing": facing[0]} if facing else {}))


def hang(ship, y, *places):
    """Hangs a lantern at height y over each (x, z), on a chain from whatever is over it."""
    for x, z in places:
        ship.put(x, y, z, "lamp", hanging="true")
        for up in range(y + 1, min(b for a, b, c in ship.cells if (a, c) == (x, z) and b > y)):
            ship.put(x, up, z, "chain")


def banisters(ship, x, y, z, toward, steps, wide):
    """Rails up both sides of a hanging flight (see flight()): two fences to a step, one over the other, beside it."""
    d, r = DIRECTIONS[toward], DIRECTIONS[CW[toward]]
    for i in range(steps):
        for w in (-1, wide):
            for up in (0, 1):
                at = (x + d[0] * i + r[0] * w, y + i + up, z + d[2] * i + r[2] * w)
                if at not in ship.cells:
                    ship.put(*at, "dark_oak_fence")


def lay_hull(ship):
    """Bluff at the bow and rounded astern, with a belly like a barrel's and a sheer that rises to both ends. A wale stands proud all round under
    the pale gunwale, a stem post runs up the bow to a curled head with a lantern, and an eye is painted on each side of it."""
    hull = Hull(CX, 4, 76, beam=curve((4, 4.6), (5.5, 7.6), (8, 10.8), (12, 13.8), (17, 15.7), (24, 16.5), (55, 16.5), (62, 15.6), (67, 13.8),
                                      (71, 11.4), (74, 8.6), (76, 5.6)),
                keel=curve((4, 8.8), (5, 6.4), (7, 3.9), (10, 1.9), (14, .5), (19, 0), (59, 0), (64, .7), (68, 2), (72, 4.2), (75, 7), (76, 8.6)),
                sheer=curve((4, 15.4), (9, 13.9), (16, 12.5), (24, 12), (55, 12), (64, 12.6), (71, 13.8), (76, 15)),
                section=curve((4, 2.1), (14, 2.3), (24, 2.7), (58, 2.7), (67, 2.3), (76, 2.1)))

    def course(y, z):
        """How many courses a plank lies below the gunwale."""
        return math.floor(hull.sheer(z + .5) - .25) - y

    def planking(x, y, z):
        d = course(y, z)
        if d <= 0:
            return GILT
        if y == 0 and abs(x - MID) < 2:
            return "stripped_spruce"
        if y - hull.keel(z + .5) < 3.2 and 17 <= z < 62:
            planks, frame = ("spruce", "oak") if y == 0 else ("dark_oak", "spruce")      # the flat of the bottom is the floor of the hold
            return frame if z % 7 == 3 else planks
        return "dark_oak" if d == 2 or y - hull.keel(z + .5) < 2.2 else "oak" if d == 5 and z > 19 else "spruce"
    hull.draw(ship, planking, upright=2.0, ribs=0)

    # the wale, a cell proud of the planks
    wale = set()
    for y in range(LANE - 1, 14):
        skin = {(x, z) for x, b, z in hull.body.skin if b == y}
        for x, z in sorted(skin):
            for a, c in ((x + i, z + j) for i in (-1, 0, 1) for j in (-1, 0, 1)) if course(y, z) == 2 else ():
                if (a, y, c) not in ship.cells and abs(a + .5 - CX) > hull.half(y + .5, c + .5):
                    ship.set(a, y, c, "stripped_dark_oak_wood")
                    wale.add((a, y, c))

    # the stem post, three wide, from the keel to a row above the planks
    fore = {y: min(z for x, b, z in hull.body.skin if (x, b) == (MID, y)) for y in range(16) if any((x, b) == (MID, y) for x, b, z in hull.body.skin)}
    fore[max(fore) + 1] = fore[max(fore)]
    for y, z in fore.items():
        for c in range(z - 1, fore.get(y - 1, z)):
            for x in (MID - 1, MID, MID + 1):
                ship.set(x, y, c, TIMBER if x == MID else "stripped_dark_oak_wood")
    eyes(ship, hull)
    # a lamp under the wale over each eye
    x, y, z = min((p for p in wale if p[0] < MID and p[2] < 18), key=lambda p: (abs(_slant(p[0], p[2]) - EYE[0]), p))
    for a in both(x):
        ship.put(a, y - 1, z, "lamp", hanging="true")
    return hull


def _slant(x, z):
    """How far off the stem a cell of the port bow lies, seen from off the bow."""
    return (CX - x - .5 + z + .5) * .7071


def eyes(ship, hull):
    """A round eye on each bow, dark rimmed, its pupil looking ahead: round as it is seen from off the bow, whatever the steps of the planks."""
    for x, y, z in sorted(hull.body.skin):
        if x < MID and z < 18:
            along = _slant(x, z)
            r = math.hypot(along - EYE[0], y + .5 - EYE[1])
            if r < 3.5:
                for a in both(x):
                    ship.set(a, y, z, "black_concrete" if math.hypot(along - EYE[0] + .5, y + .5 - EYE[1]) < 1.15 else CREAM if r < 2.55 else TIMBER)


# ---- the hill -----------------------------------------------------------------------------------------------------------

def contour(half):
    """The cells within a curve of half widths."""
    return {(x, z) for x in range(47) for z in range(LENGTH) if abs(x + .5 - CX) < half(z + .5)}


def face(plan):
    """The cells of a plan that show a side: a wall on them is one stone thick and has no filling behind its corners."""
    return {(x, z) for x, z in plan if any((x + a, z + b) not in plan for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))}


def rings(plan, core):
    """How far each cell of a plan lies from the core it goes round, in whole cells."""
    edge = edge_cells(core)
    return {(x, z): round(min(math.hypot(x - a, z - b) for a, b in edge)) for x, z in plan}


def hill(ship, hull):
    """Three terraces with stone walls between them: beds of soil that bend with the walls, moss paths between them, and the green on top."""
    deck, upper, top = hull.level(LANE), contour(UPPER), contour(TOP)
    rim, low, high = edge_cells(deck), rings(deck - upper, upper), rings(upper - top, top)

    def low_ground(x, y, z):
        k = low[(x, z)]
        if 20 <= z <= 62 or abs(x - MID) < 2 or k < 3:
            return "spruce_planks"
        return "moss_block" if (x, z) in rim or k % 4 == 2 else "dirt"

    def high_ground(x, y, z):
        k, a = high[(x, z)], min(x, 46 - x)
        if abs(x - MID) <= 1 or 16 <= a <= 18 and 20 <= z <= 23 or a == 19 and z == 21:
            return MUD
        return "moss_block" if k < 2 or k % 4 == 1 else "dirt"
    lay(ship, deck - upper, LANE, low_ground)
    for y in range(LANE, FIELD):
        lay(ship, face(upper), y, STONE)
    lay(ship, edge_cells(upper) - top, FIELD, "stone_bricks")
    lay(ship, upper - top, FIELD, high_ground)
    for y in range(FIELD, GREEN):
        lay(ship, face(top), y, STONE)
    lay(ship, edge_cells(top), GREEN, "stone_bricks")
    lay(ship, top, GREEN, "moss_block")


# ---- the gasbags --------------------------------------------------------------------------------------------------------

def sewn(base, *patches):
    """Canvas of one color with patches sewn on: each (first row, last row, lowest, highest, color), rows counted from the bag's nose."""
    def cloth(z0):
        return lambda x, y, z: next((name for a, b, lo, hi, name in patches if a <= z - z0 <= b and lo <= y <= hi), base)
    return cloth


CANVAS = (sewn("sandstone", (5, 8, 6, 9, OCHRE), (11, 14, 3, 5, RED), (1, 3, 4, 6, OCHRE)),
          sewn("sandstone", (7, 9, 3, 5, CREAM), (9, 11, 7, 9, OCHRE), (5, 11, 0, 11, RED), (1, 3, 5, 7, OCHRE)),
          sewn("sandstone", (8, 11, 6, 9, RED), (2, 4, 3, 5, OCHRE), (13, 15, 4, 6, OCHRE)))


def gasbags(ship, hull):
    """Three long bags on each flank, slung like life-boats from davits on the gunwale, and in the gaps between them pods of aether envelope
    under timber landings: the ladders climb to the after pair, and the ramps let down under the forward pair."""
    rooms = []
    for z0, cloth in zip(BAGS, CANVAS):
        cx, r, belts = AXIS, 4.5, (z0 + 4, z0 + 12)
        capsule = lambda t: math.sqrt(max(0, 1 - max(0, (abs(2 * t - 1) - .42) / .58) ** 2.2))
        paint = hoops(belts, "stripped_spruce_wood", cloth(z0))
        bag = balloon(ship, cx, 6.5, z0, z0 + 17, r, paint, profile=capsule, full=2.1, upright=2.0)
        for x, y, z in bag.ribs:                        # the backing behind the seams, out of sight, lifts as well
            ship.set(x, y, z, "lift")
        rooms.append(bag.room)
        # a davit over each belt, its chain hooked to the canvas
        for z in belts:
            (x, _), y = min(hull.rim(z, z).items())
            over = math.floor(cx)
            for up in range(y + 1, 15):
                ship.set(x, up, z, TIMBER)
            for a in range(over, x + 2):
                ship.set(a, 15, z, TIMBER, axis="x")
            ship.set(x - 1, 14, z, "dark_oak_stairs", facing="east", half="top")
            ship.put(x + 1, 14, z, "lamp", hanging="true")
            for down in range(11, 15):
                ship.put(over, down, z, "chain")
    # the pods, each with its landing and its brackets
    for z in GAPS:
        for y in range(3, LANE - 1):
            for c in (z - 1, z, z + 1):
                ship.set(6, y, c, "envelope")
            if 3 < y < LANE - 2:
                ship.set(5, y, z, "envelope")
        for x, c in ((5, z - 1), (5, z), (5, z + 1), (6, z - 1), (6, z), (6, z + 1)):
            ship.set(x, LANE - 1, c, "stripped_dark_oak_log", axis="z")
            if x == 6 or c == z:
                ship.set(x, 2 if x == 6 else 3, c, "dark_oak_stairs", facing="east", half="top")
            if c != z:
                ship.put(x, LANE, c, "railing")
    return rooms


# ---- the ways -----------------------------------------------------------------------------------------------------------

def ways(ship):
    """The stairs from terrace to terrace: a pair either side of the high house, a broad railed flight down the middle astern, and a cut
    through the hill from the lane on each side of the waist."""
    step, under = "stone_brick_stairs", "mossy_cobblestone"
    for x, y, z, toward, wide in ((16, LANE, 17, "south", 3), (32, LANE, 17, "south", 3), (18, FIELD, 24, "south", 3), (30, FIELD, 24, "south", 3),
                                  (21, FIELD, 59, "north", 5), (21, LANE, 68, "north", 5)):
        flight(ship, x, y + 1, z, toward, 3, step, wide=wide, under=under)
        side, on = (-1, 1) if toward == "south" else (1, -1)
        for k in (1, 2):                                # stone under the outer steps only: between them it is out of sight
            for w in range(1, wide - 1):
                for b in range(y + 1, y + 1 + k):
                    ship.remove(x + side * w, b, z + on * k)
    for y, z in ((FIELD + 2, 59), (LANE + 2, 68)):
        for k in range(3):
            stock(ship, y + k, (21, z - k, "oak_fence"), (25, z - k, "oak_fence"))
    for x0, x1, toward in ((11, 16, "east"), (30, 35, "west")):
        ship.clear((x0, LANE + 1, 46), (x1, GREEN, 48))
        flight(ship, x0 if toward == "east" else x1, LANE + 1, 46 if toward == "east" else 48, toward, 6, step, wide=3, under="soffit")
        for k in range(6):
            for z in (45, 49):
                for y in range(LANE + 1 + k, GREEN):
                    ship.set(x0 + k if toward == "east" else x1 - k, y, z, STONE((x0 + k), y, z))


# ---- roofs and trees ------------------------------------------------------------------------------------------------------

def gabled(ship, x0, x1, z0, z1, y, slope, name, ends, axis="z", over=1, gable=1):
    """A roof over the walls x0..x1 by z0..z1 with its eaves on row y and its gables open under the barge boards. slope(t, w) is its height
    over the eaves at t across (-1 at one eave, 1 at the other) and w along it (-1..1)."""
    flip = axis == "x"
    a0, a1, b0, b1 = (z0, z1, x0, x1) if flip else (x0, x1, z0, z1)
    mid, reach, half, centre = (a0 + a1 + 1) / 2, (a1 - a0 + 1) / 2 + over, (b1 - b0 + 1) / 2 + gable, (b0 + b1 + 1) / 2

    def inside(a, b, c):
        u, v = (c, a) if flip else (a, c)
        t, w = (u - mid) / reach, (v - centre) / half
        return abs(t) <= 1 and abs(w) <= 1 and b <= y + slope(t, w)
    top = math.ceil(max(slope(t / 20, w / 4) for t in range(-20, 21) for w in range(-4, 5)))
    dx, dz = (gable, over) if flip else (over, gable)
    drawn = form(ship, inside, [x0 - dx, y, z0 - dz], [x1 + dx, y + top, z1 + dz], name)

    def along(p):
        return p[0] if flip else p[2]

    def shift(p, d):
        return (p[0] + d, p[1], p[2]) if flip else (p[0], p[1], p[2] + d)
    for p in sorted(drawn.skin):
        for edge, d in ((b0 - gable, 1), (b1 + gable, -1)):
            if along(p) == edge and gable:
                q = shift(p, d)
                while (along(q) - (b0 if d > 0 else b1)) * d < 0:
                    q = shift(q, d)
                if q not in drawn.skin:
                    ship.remove(*p)
    for p in sorted(drawn.room):
        if along(p) in (b0, b1) and p not in ship.cells:
            ship.set(*p, ends(*p) if callable(ends) else ends)
    return drawn


def crooked(rise, lean=0.0, sag=.6, hollow=1.25, tilt=0.0):
    """A steep roof with a hat's hollow slopes: its ridge stands `lean` of the way to one eave, sags between its ends and climbs by `tilt`."""
    return lambda t, w: (rise - sag * (1 - w * w) + tilt * w) * (1 - (abs(t - lean) / (1 + lean if t < lean else 1 - lean))) ** hollow


def hat(ship, x0, x1, z0, z1, y, rise, name, over=1, hollow=1.35):
    """A pointed roof with hollow slopes on four sides, like a witch's hat."""
    cx, cz, hx, hz = (x0 + x1 + 1) / 2, (z0 + z1 + 1) / 2, (x1 - x0 + 1) / 2 + over, (z1 - z0 + 1) / 2 + over

    def inside(a, b, c):
        m = max(abs(a - cx) / hx, abs(c - cz) / hz)
        return m <= 1 and b <= y + rise * (1 - m) ** hollow
    return form(ship, inside, (x0 - over, y, z0 - over), (x1 + over, y + math.ceil(rise), z1 + over), name, about=cx)


LOBES = ((0, 0, 0, 2.75), (1.7, -.8, 1.2, 1.8), (-1.6, -.5, -1.3, 1.9))


def tree(ship, x, y, z, high=4, leaves=BUSH, log="oak_log", lobes=LOBES, turn=1):
    """A tree standing on (x, y - 1, z), its crown of round lobes, each (x, y, z, radius) from the top of the trunk; turn=-1 swings them about."""
    for k in range(high):
        ship.set(x, y + k, z, log)
    for a in range(-5, 6):
        for b in range(-3, 4):
            for c in range(-5, 6):
                at = (x + a, y + high + b, z + c)
                if at not in ship.cells and any(math.hypot(a - u * turn, (b - v) / .8, c - w) <= r for u, v, w, r in lobes):
                    ship.set(*at, leaves)


# ---- under the green ------------------------------------------------------------------------------------------------------

def hall(ship):
    """The hall under the green, the village's common room: the bakery to port, its flue in the chimney of the cottage overhead, long tables to
    starboard, the school in the after corner, and timbered fronts with doors and windows on both lanes. A glazed screen closes each end. Through
    the forward one a gangway leads over the hold and up to the pilot's room; the after one opens on a balcony over the engine."""
    up = LANE + 1
    lay(ship, plan_box(12, 34, HALL, YARD) | plan_box(17, 29, YARD + 1, SHAFT), LANE, "spruce_planks")
    for x, out in ((11, -1), (35, 1)):
        for z in range(HALL, YARD + 1):
            for y in range(up, GREEN):
                post = z in (31, 35, 38, 42, 45)
                pane = "glass_pane" if y in (LANE + 2, LANE + 3) else CREAM
                ship.set(x, y, z, TIMBER if post else "stripped_dark_oak_wood" if y == GREEN - 1 else pane)
            ship.set(x + out, GREEN - 1, z, "dark_oak_stairs", facing="east" if out < 0 else "west")
        door(ship, x, up, 40, "east" if out < 0 else "west", "spruce")
        for z in (39, 41):
            for y in (LANE + 2, LANE + 3):
                ship.set(x, y, z, CREAM)
    for x in both(18):
        for z in (HALL, 38, YARD):
            for y in range(up, GREEN - 1):
                ship.set(x, y, z, "stripped_spruce_log")
    for z in (HALL, 38, YARD):
        for x in range(12, 35):
            if (x, GREEN - 1, z) not in ship.cells:
                ship.set(x, GREEN - 1, z, "stripped_spruce_log", axis="x")

    # the screens: shelves, barrels and a loom below, panes above, and a doorway three wide in the middle
    low = {(x, HALL): ("barrel", "south") for x in (13, 14, 16, 17, 20)} | {(x, YARD): ("barrel", "north") for x in (26, 27, 29, 30)}
    low[(19, HALL)] = ("loom", "south")
    for z in (HALL, YARD):
        for x in range(12, 35):
            for y in range(up, GREEN - 1):
                if (x, y, z) in ship.cells or x in (22, 23, 24):
                    continue
                name, *face = low.get((x, z), ("bookshelf",))
                if x in (15, 21, 25, 31) or z == YARD and not 15 < x < 31:
                    ship.set(x, y, z, "stripped_spruce_log" if x in (21, 25) or z == HALL else "spruce_planks")
                elif y == up:
                    stock(ship, y, (x, z, name, *face))
                else:
                    ship.set(x, y, z, "glass_pane")
        for x, face in ((22, "west"), (24, "east")):
            ship.set(x, GREEN - 2, z, "spruce_stairs", facing=face, half="top")

    # the stair up from the hold, the gangway forward under the doorstep of the high house, and the rails of the balcony, open at its ladder
    flight(ship, 24, 1, 33, "south", 10, wide=3, under="soffit")
    rails(ship, plan_box(21, 25, 38, 42) - plan_box(22, 24, 39, 42), up, "dark_oak_fence")
    banisters(ship, 24, 1, 33, "south", 10, 3)
    flight(ship, 22, up, HALL - 1, "north", 3, wide=3, under="soffit")
    banisters(ship, 22, up, HALL - 1, "north", 3, 3)
    lay(ship, plan_box(22, 24, 26, 27) | {(MID, 25)}, FIELD, "spruce_planks", replace=True)
    lay(ship, plan_box(21, 25, 25, 30), GREEN, "spruce_planks", replace=True)
    ship.clear((MID, FIELD + 1, 25), (MID, FIELD + 2, 25))
    for x in (21, 25):
        for z in (26, 27):
            for y in (FIELD, FIELD + 1):
                ship.put(x, y, z, "dark_oak_fence")
    rails(ship, edge_cells(plan_box(17, 29, YARD, SHAFT)) - plan_box(17, 29, YARD, YARD), up, "dark_oak_fence", gaps={(28, SHAFT)})

    # the bakery: the ovens under a hood of brick, and the flue
    stock(ship, up, (12, 32, "smoker", "east"), (12, 33, "furnace", "east"), (12, 34, "smoker", "east"))
    stock(ship, up, (12, 36, "crafting_table"), (12, 37, "barrel", "east"))
    for z in (32, 33, 34):
        ship.put(12, up + 1, z, "bricks")
    for y in (up + 2, up + 3, up + 4):
        ship.put(12, y, 32, "bricks")
    ship.put(12, up + 2, 33, "bricks")
    stock(ship, up + 2, (12, 34, "brick_stairs", "north")), stock(ship, up + 3, (12, 33, "brick_stairs", "north"))
    for z in (33, 34, 35, 36):
        ship.put(15, up, z, "spruce_slab", type="top")
    ship.put(15, up + 1, 34, "candle", candles=3)
    for y in (up, up + 1):
        stock(ship, y, *((12, z, "barrel", "east") for z in (42, 43, 44)))
    # canvas for the sailmaker at the loom
    stock(ship, up, (18, 32, "white_wool")), stock(ship, up + 1, (18, 32, "orange_wool"))
    # the long tables
    for x0, z0 in ((31, 33), (27, 33), (31, 41)):
        for z in range(z0, z0 + 4):
            ship.put(x0, up, z, "dark_oak_slab", type="top")
            for x, back in ((x0 - 1, "west"), (x0 + 1, "east")):
                ship.put(x, up, z, "spruce_stairs", facing=back)
        ship.put(x0, up + 1, z0 + 1, "candle", candles=4)
    # the school
    stock(ship, up, (17, 44, "lectern", "north"), *((x, 42, "spruce_stairs", "north") for x in (15, 16, 18, 19)))
    stock(ship, up, *((x, 40, "red_carpet") for x in (*range(12, 21), *range(26, 35))))
    for z0, z1 in ((33, 36), (46, 48)):                 # a rug before the gangway, and another on the balcony
        stock(ship, up, *((x, z, "red_carpet" if x in (21, 25) or z in (z0, z1) else "yellow_carpet") for x, z in plan_box(21, 25, z0, z1)))
    lamps = [(x, z) for x in both(15) for z in (34, 42)] + [(MID, 35), (27, 42), (MID, 47)]
    lay(ship, lamps, GREEN - 1, "stripped_spruce_log")                  # each hangs from a boss in the ceiling
    hang(ship, GREEN - 2, *lamps), hang(ship, GREEN - 1, (21, 29), (25, 29))
    hang(ship, LANE + 1, *((x, z) for x in both(17) for z in (27, 54)))


def glazed(ship, hull, z, y0, sill):
    """A bulkhead across the hull at row z, from y0 up: planks to its sill, and over that a timber frame, which glaze() fills with panes, so that
    the lamps of one room light the next."""
    for y in range(y0, LANE):
        for x in sorted(x for x, c in hull.level(y) if c == z):
            if y in (sill, LANE - 1):
                ship.set(x, y, z, "stripped_spruce_log", axis="x")
            elif y < sill or abs(x - MID) in (2, 5, 9, 13):
                ship.set(x, y, z, "spruce_planks" if y < sill else "stripped_spruce_log")


def glaze(ship, hull):
    """The panes of the two bulkheads, laid round the ducts."""
    for z, sill in ((CELLAR, 5), (SHAFT, 3)):
        for y in range(sill + 1, LANE - 1):
            lay(ship, {(x, c) for x, c in hull.level(y) if c == z}, y, "glass_pane")


def hold(ship, hull):
    """The hold, from the root cellar to the engine: barrels in aisles forward, a carpenter's corner to port of the stair, and to starboard clear
    floor along the whole side. A red runner leads from the foot of the stair to the engine's door."""
    glazed(ship, hull, CELLAR, 1, 5)
    glazed(ship, hull, SHAFT, 1, 3)
    door(ship, MID, 3, CELLAR, "south", "dark_oak")
    door(ship, MID, 1, SHAFT, "south", "dark_oak")
    flight(ship, 22, 1, 21, "north", 2, wide=3, under="spruce_planks")
    hull.ports(ship, 8, [z + k for z in GAPS for k in (-2, 2)])
    for x in both(18):
        for z in (HALL, 38, YARD):
            for y in range(1, LANE):
                ship.set(x, y, z, "stripped_spruce_log")
    for x, face in ((18, "east"), (28, "west")):
        stock(ship, 1, *((x, z, "barrel", face) for z in (21, 22, 23, 25, 26, 27, 29, 30)))
        stock(ship, 2, *((x, z, "barrel", face) for z in (21, 23, 25, 27, 29)))
    for x in both(16):
        stock(ship, 1, (x, 21, "hay_block"), (x, 22, "hay_block"), *((x, z, "barrel", "up") for z in (24, 25, 28, 29)))
    # the carpenter's bench against the bulkhead, and his timber
    stock(ship, 1, (15, 48, "barrel", "north"), (16, 48, "crafting_table"), (17, 48, "stonecutter", "north"), (20, 48, "barrel", "north"))
    for x in (18, 19):
        ship.put(x, 1, 48, "spruce_slab", type="top")
    for x, y, name in ((15, 1, "oak_log"), (16, 1, "spruce_log"), (15, 2, "spruce_log")):
        for z in range(40, 44):
            ship.put(x, y, z, name, axis="z")
    stock(ship, 1, *((x, z, "red_carpet") for x, z in plan_box(26, 26, 32, 47) | plan_box(22, 25, 32, 32) | plan_box(22, 25, 46, 47)))
    # what the last harvest left, on the ledge of the starboard side, and cargo nets on both
    stock(ship, 2, *((33, z, name) for z, name in ((34, "pumpkin"), (35, "hay_block"), (36, "melon"), (42, "hay_block"), (43, "pumpkin"))))
    for z in (24, 25, 26, 34, 35, 36, 41, 42, 43):
        for x, face in ((9, "east"), (37, "west")):
            for y in (5, 6):
                ship.put(x, y, z, "net", facing=face)
    # lamps on the barrels, the bench and the ledge, and on chains over the open floor
    stock(ship, 3, *((x, z, "lamp") for x in both(18) for z in (23, 27))), stock(ship, 2, (18, 48, "lamp"), (33, 44, "lamp"))
    hang(ship, 5, *((x, z) for x in both(15) for z in (33, 40)), *((x, z) for x in both(20) for z in (36, 43)), (MID, 28), (MID, 46))


def side_ports(ship):
    """A port in each side of the hold, under the forward pod: steps up from the floor to a door, and behind it a porch cut through the belly,
    with a boarding ramp for its sill that lets down to the ground between the gasbags."""
    z = GAPS[0]
    for x, side in zip(both(11), ("west", "east")):
        def at(k):
            """The column k cells inboard of the ramp."""
            return x - k * DIRECTIONS[side][0]
        for c in (z - 1, z + 1):
            for k, y in ((-1, 4), (0, 3), (0, 4), (1, 2), (1, 3), (1, 4)):
                ship.put(at(k), y, c, "spruce_planks" if k < 1 else "stripped_spruce_log")
            ship.put(at(3), 2, c, "lantern")
        for k in range(-2, 2):
            ship.put(at(k), 5, z, "spruce_planks")
        for k, y in ((-1, 3), (-2, 4)):
            ship.remove(at(k), y, z)
        ship.remove(at(-5), 2, z)                       # the pod's bracket, where heads pass
        ship.set(at(0), 2, z, "ramp", facing=side)
        ship.put(at(1), 2, z, "spruce_planks")
        door(ship, at(1), 3, z, side)
        ship.put(at(2), 2, z, "spruce_stairs", facing=side)
        ship.put(at(4), 1, z, "spruce_stairs", facing=side)


def cellar(ship, hull):
    """The root cellar in the bow, with beds of soul sand for nether wart, and the harvest heaped along its sides."""
    hull.floor(ship, 2, "spruce_planks", lambda x, z: 9 < z < CELLAR)
    garden(ship, {(x, z) for x, z in plan_box(17, 29, 12, 17) & hull.level(2) if abs(x - MID) > 1 and z != 15}, 2, soil="soul_sand")
    stock(ship, 3, (16, 14, "composter"), (16, 15, "barrel", "east"), (14, 17, "pumpkin"), (14, 18, "pumpkin"), (15, 18, "melon"))
    stock(ship, 3, (30, 14, "composter"), (30, 15, "barrel", "west"), (32, 17, "melon"), (32, 18, "pumpkin"), (31, 18, "hay_block"))
    stock(ship, 4, (14, 18, "melon"), (32, 18, "pumpkin"))
    for y in (3, 4):
        stock(ship, y, *((x, 18, "barrel", "north") for x in (18, 19, 27, 28)), *((x, 10, "barrel", "south") for x in (21, 22, 24, 25)))
    ship.put(MID, 3, 10, "crafting_table")
    hang(ship, 7, (18, 15), (28, 15), (MID, 13), (MID, 17))


def panel(ship, hull):
    """Planks behind the painted eyes, laid round the ducts, so that the cellar's walls are plain wood."""
    for x, y, z in sorted(hull.body.skin):
        if 2 < y < LANE - 1 and z < CELLAR and ship.at(x, y, z) in ("minecraft:black_concrete", "minecraft:" + CREAM):
            for at in ((x + 1 if x < MID else x - 1, y, z), (x, y, z + 1), (x, y + 1, z)):
                if at not in ship.cells:
                    ship.set(*at, "spruce_planks")


def stern_cabin(ship, hull):
    """The cabin in the stern behind the engine: four bunks along the hull, books, a long table before the windows of the gallery, a row of
    panes in the bulkhead that look on the engine, and a ladder to the after lane, with a fence and a lantern at its head."""
    up = 7
    hull.floor(ship, up - 1, "spruce_planks", lambda x, z: z >= CABIN - 1 or z >= 60 and x >= 28)
    hull.bulkhead(ship, CABIN - 1, up, LANE - 1, "spruce_planks")
    door(ship, 29, up, CABIN - 1, "south", "dark_oak")
    for x in (24, 25, 26, 27, 31, 32, 33):
        ship.set(x, up + 1, CABIN - 1, "glass_pane")
    ladder(ship, 30, up, LANE, CABIN, "south")
    ship.put(31, LANE + 1, CABIN, "spruce_fence"), ship.put(31, LANE + 2, CABIN, "lantern")
    for z, x, colour in ((65, 13, "red"), (67, 14, "orange")):
        bunk(ship, x, up, z, "west", colour), bunk(ship, 46 - x, up, z, "east", colour)
    for y in (up, up + 1):
        stock(ship, y, *((x, CABIN, "bookshelf") for x in (16, 17, 18, 19, 21, 22)))
    stock(ship, up, (24, CABIN, "cartography_table"), (25, CABIN, "loom", "south"), (26, CABIN, "barrel", "south"))
    stock(ship, up, (13, 66, "chest", "east"), (33, 66, "chest", "west"))
    for x in range(21, 26):
        ship.put(x, up, 71, "dark_oak_slab", type="top")
        for z, back in ((70, "north"), (72, "south")) if x % 2 else ():
            ship.put(x, up, z, "spruce_stairs", facing=back)
    ship.put(22, up + 1, 71, "candle", candles=3), ship.put(24, up + 1, 71, "candle", candles=2)
    stock(ship, up, *((x, z, "yellow_carpet" if 20 < x < 26 and z == 67 else "red_carpet") for x, z in plan_box(20, 26, 66, 68)))
    lay(ship, {(x, z) for x, z in hull.level(LANE) if CABIN - 1 <= z < CABIN + 3}, LANE, "spruce_planks")
    hang(ship, LANE - 1, *((x, 67) for x in both(19)), *((x, 64) for x in both(14)), (MID, 71))


def engine_hall(ship, hull):
    """The aether engine under the stern terraces, the crystal rack beside its controls, brass pipes over its port side, the stair past it
    to the stern cabin, the ladder to the hall's balcony, and the ducts to the eleven jets."""
    outlets = drive(ship, "aether_engine_large", MID, 1, 53)
    store(ship, "aether", 25, 1, 51)
    flight(ship, 30, 1, 54, "south", 6, wide=2, under="soffit")
    banisters(ship, 30, 1, 54, "south", 6, 2)
    ladder(ship, 28, 1, LANE, SHAFT + 1, "south")
    rails(ship, [(28, 60), (28, 61), (28, 62)] + [(x, 60) for x in range(31, 37)], 7, "dark_oak_fence")
    pipe = [(18, y, 56) for y in range(2, 9)] + [(18, 8, z) for z in range(55, 49, -1)] + [(x, 8, 50) for x in range(17, 11, -1)]
    for at in pipe:
        ship.put(*at, "conduit")
    stock(ship, 1, (20, 50, "crafting_table"), (19, 50, "grindstone", "south"), *((x, 50, "barrel", "south") for x in (16, 17, 26, 27)))
    stock(ship, 2, (16, 50, "lamp"), (27, 50, "lamp")), hang(ship, 5, (16, 59), (21, 51), (25, 51), (32, 61))
    skin = hull.body.skin

    def aftmost(x, y):
        return max(z for a, b, z in skin if (a, b) == (x, y))
    jets = [(x, 4, aftmost(x, 4), "south") for x in (19, 23, 27)]
    for y, z in ((8, 11), (5, 71)):
        jets += [(hull.side(y, z), y, z, "west"), (46 - hull.side(y, z), y, z, "east")]
    jets += [(x, 0, z, "down") for x in (20, 26) for z in (20, 60)]
    ways = {(x, y, z) for x in range(17, 30) for y in (1, 2, 3) for z in range(20, 60)}
    # no duct crosses the two doors, the cabin's stair, the rooms over the hold, the cellar's beds or the planks behind the painted eyes
    shut = {(MID, y, SHAFT) for y in (1, 2)} | {(x, y, z) for x in (22, 23, 24) for y in range(1, 6) for z in (18, 19, 20, 21)}
    shut |= {(x, z - 53 + k, z) for x in (29, 30) for z in range(53, 61) for k in (1, 2, 3)}
    shut |= {(x, y, z) for x in range(47) for y in range(LANE, 20) for z in range(LENGTH)}
    shut |= {(x, y, z) for x, z in plan_box(16, 30, 12, 18) for y in (3, 4, 5)}
    shut |= {(x, y, z) for x in both(13) for y in (6, 7) for z in (11, 12, 13)}
    plumb(ship, "aether", outlets, jets, through=("spruce_planks", "dark_oak_planks", "oak_planks"), dear=ways, avoid=shut)


# ---- the village ----------------------------------------------------------------------------------------------------------

def high_house(ship):
    """The high house at the front: the pilot's room against the hill, a door in its back wall to the gangway from the hall, and over it the
    bridge under a pointed roof, glazed to the bow."""
    lay(ship, plan_box(20, 26, 18, 24), FIELD, "spruce_planks", replace=True)
    cabin(ship, 20, 26, 18, 24, FIELD + 1, BRIDGE - 1, CREAM, post=TIMBER, window="glass_pane", sill=1, tall=2, every=2, first=1)
    floor = plan_box(19, 27, 17, 25)
    lay(ship, floor, BRIDGE, "spruce_planks", replace=True)
    for x, z in edge_cells(floor):
        ship.set(x, BRIDGE, z, "stripped_dark_oak_log", axis="z" if x in (19, 27) else "x")
    for x in both(19):
        for z in range(18, 25, 2):
            ship.set(x, BRIDGE - 1, z, "dark_oak_stairs", facing="east" if x < MID else "west", half="top")
    for x in range(19, 28):
        ship.set(x, BRIDGE - 1, 25, "spruce_planks")
    up = BRIDGE + 1
    cabin(ship, 19, 27, 17, 25, up, up + 2, CREAM, post=TIMBER, window="glass_pane", sill=1, tall=2, every=2, first=2)
    for y in (up + 1, up + 2):
        for x in range(20, 27):
            ship.set(x, y, 17, "glass_pane")
        for z in range(18, 25):
            for x in both(19):
                ship.set(x, y, z, TIMBER if z == 21 else "glass_pane")
    door(ship, MID, up, 25, "north", "dark_oak")
    flight(ship, 22, GREEN + 1, 27, "north", 2, "spruce_stairs", wide=3, under="spruce_planks")
    door(ship, 20, FIELD + 1, 21, "east", "spruce")
    door(ship, 26, FIELD + 1, 21, "west", "spruce")
    door(ship, MID, FIELD + 1, 24, "north", "spruce")
    hat(ship, 19, 27, 17, 25, up + 3, 9, "warped")
    for x in range(20, 27):
        ship.put(x, up + 3, 21, "stripped_dark_oak_log", axis="x")
    for x in both(21):
        ship.put(x, up + 2, 21, "lamp", hanging="true")
    bridge(ship, MID, up, 18, telegraph=1, panel=(22, up, 18), chart=(20, up, 20, "east"), seat=True)
    ladder(ship, 25, FIELD + 1, BRIDGE, 23, "west", name="ladder")
    bunk(ship, 22, FIELD + 1, 19, "west", "blue"), bunk(ship, 24, FIELD + 1, 19, "east", "blue")
    stock(ship, FIELD + 1, (21, 23, "chest", "north"), (22, 23, "barrel", "north"), (MID, 19, "bookshelf"))
    stock(ship, FIELD + 1, *((x, z, "blue_carpet") for x, z in plan_box(22, 24, 20, 22)))
    ship.put(MID, FIELD + 2, 19, "candle", candles=3)
    hang(ship, FIELD + 4, (MID, 21))
    stock(ship, up, (20, 22, "barrel", "east"), (20, 23, "bookshelf"), (20, 24, "bookshelf"))
    stock(ship, up, (26, 20, "cartography_table"), (26, 21, "barrel", "west"))


def windmill(ship, x, y, z, tall=13, reach=10):
    """The windmill: a round tower on a stone foot with a gallery round it, a pointed cap, and four sails of patched canvas facing
    the bow. Inside, the millstones turn on a shaft from the cap, with the barrels of flour round them and a ladder to the bin loft."""
    cx, cz, r = x + .5, z + .5, curve((0, 3.7), (4, 3.2), (9, 2.75), (tall, 2.6))
    cap, face, loft = y + tall, z - 5, y + 4

    def body(a, b, c):
        return y - 2 <= b <= cap + 2 and math.hypot(a - cx, c - cz) <= r(b - y)

    def wall(a, b, c):
        return STONE(a, b, c) if b < y + 3 else "stripped_dark_oak_wood" if b in (y + 3, cap - 1) else CREAM
    room = form(ship, body, (x - 4, y, z - 4), (x + 4, cap - 1, z + 4), wall, smooth=False, about=cx, keep=lambda a, b, c: True)

    def peak(a, b, c):
        h = (b - cap) / 4.4
        return 0 <= h <= 1 and math.hypot(a - cx, (c - cz) * .92) <= 3.6 * (1 - h ** 1.6) ** .75
    form(ship, peak, (x - 4, cap, z - 4), (x + 4, cap + 4, z + 4), "dark_oak", about=cx)
    for c in (z - 4, z - 3):
        ship.set(x, cap, c, "stripped_oak_log", axis="z")
    patches = {(4, 2): OCHRE, (4, 3): OCHRE, (5, 2): OCHRE, (5, 3): OCHRE, (8, 1): RED, (8, 2): RED, (9, 1): RED, (9, 2): RED}
    for turn, (dx, dy) in enumerate(((1, 0), (0, 1), (-1, 0), (0, -1))):
        for k in range(1, reach + 1):
            ship.set(x + dx * k, cap + dy * k, face, "stripped_spruce_log", axis="x" if dx else "y")
            for s in range(1, 1 + (0 if k < 2 else 2 if k in (2, reach) else 3)):
                mark = patches.get((k, s), CREAM) if turn % 2 else patches.get((13 - k, s), CREAM)
                ship.set(x + dx * k - dy * s, cap + dy * k + dx * s, face, mark)
    ship.set(x, cap, face, TIMBER, axis="z")

    lay(ship, room.level(y) | {(x, z - 3)}, y - 1, "spruce_planks", replace=True)
    lay(ship, room.level(loft), loft, "spruce_planks")
    ring = {(a, c) for a in range(x - 5, x + 6) for c in range(z - 3, z + 6) if math.hypot(a - x, c - z) < 5.45}
    lay(ship, ring, loft, "spruce_slab", type="top")
    for a, c in ring:
        if (a, loft + 1, c) not in ship.cells and any((a + i, c + j) not in ring for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            ship.put(a, loft + 1, c, "spruce_fence")
    for a, c, face in ((x - 4, z, "east"), (x + 4, z, "west"), (x, z + 4, "north")):
        ship.set(a, loft - 1, c, "spruce_stairs", facing=face, half="top")
    door(ship, x, y, z - 3, "south", "spruce")
    for a in both(x + 3):
        door(ship, a, loft + 1, z, "west" if a > x else "east", "spruce")
    for h in (8, 10):
        for a, c in ((-1, 0), (1, 0), (0, 1)):
            far = max(k for k in range(5) if ship.at(x + a * k, y + h, z + c * k))
            ship.set(x + a * far, y + h, z + c * far, "glass_pane")
    for b in range(y + 1, cap):
        ship.set(x, b, z, "stripped_oak_log")
    ship.put(x, y, z, "chiseled_stone_bricks")
    for a, c in ((x - 1, z), (x + 1, z), (x, z - 1)):
        ship.set(a, y, c, "smooth_stone_slab")
    stock(ship, y, (x - 1, z + 2, "barrel", "north"), (x + 1, z + 2, "barrel", "north"), (x + 2, z - 1, "barrel", "up"))
    stock(ship, loft + 1, (x + 1, z + 1, "barrel", "up"), (x - 1, z + 1, "barrel", "up"), (x + 1, z - 1, "hay_block"))
    ladder(ship, x, y, loft, z + 1, "south", name="ladder")


def barn(ship):
    """The red barn on the starboard side of the green: three stalls behind gates, feed along the other wall, and a hay loft under the bent
    roof, with a hoist over the front."""
    x0, x1, z0, z1, y = 26, 34, 29, 40, GREEN + 1
    lay(ship, plan_box(x0, x1, z0, z1), GREEN, "spruce_planks", replace=True)
    for x, z in edge_cells(plan_box(x0, x1, z0, z1)):
        post = x in (x0, x1) and z in (z0, 33, 36, z1)
        for b in range(y, y + 4):
            ship.set(x, b, z, "stripped_birch_wood" if post or b == y + 3 else "mangrove_planks")
    bend = lines((0, 5.6), (.62, 3.8), (1, 0))
    gabled(ship, x0, x1, z0, z1, y + 4, lambda t, w: bend(abs(t)), lambda a, b, c: "spruce" if z0 <= c <= z1 else "dark_oak", "mangrove_planks")
    for z in (34, 35):
        door(ship, x0, y, z, "east", "dark_oak", hinge="left" if z == 35 else "right")
    for x in (29, 30, 31):
        for b in (y, y + 1, y + 2):
            ship.set(x, b, z0, "stripped_birch_wood" if x != 30 or b == y + 2 else "mangrove_planks")
    door(ship, 30, y, z0, "south", "dark_oak")
    for z in (31, 38):
        ship.set(x1, y + 1, z, "glass_pane")
        ship.set(x0, y + 1, z, "glass_pane")
    loft = y + 4
    lay(ship, plan_box(x0 + 1, x1 - 1, 34, z1 - 1) | plan_box(29, 31, z0 + 1, z0 + 1), loft, "spruce_planks")
    for b in (loft + 1, loft + 2):
        ship.remove(30, b, z0)
        for x in (29, 31):
            ship.set(x, b, z0, "stripped_birch_wood")
    ship.set(30, loft + 3, z0 - 1, TIMBER, axis="z")
    ship.set(30, loft + 3, z0, TIMBER, axis="z")
    stock(ship, loft + 1, *((x, z, "hay_block") for x, z in ((28, 38), (29, 38), (32, 38), (32, 37), (31, 38), (28, 37), (30, z0 + 1))))
    stock(ship, loft + 2, (28, 38, "hay_block"), (32, 38, "hay_block"))
    rails(ship, [(x, 34) for x in range(27, 34)], loft + 1, "spruce_fence")
    hang(ship, loft + 4, (30, 37))
    ladder(ship, 27, y, loft, 39, "north", name="ladder")
    stock(ship, y, *((30, z, "oak_fence_gate", "east") if z in (31, 34, 38) else (30, z, "oak_fence") for z in range(30, 40)))
    stock(ship, y, *((x, z, "oak_fence") for x in (31, 32, 33) for z in (33, 36)), *((33, z, "hay_block") for z in (30, 35, 39)))
    stock(ship, y, (27, 31, "barrel", "up"), (27, 32, "composter"), (27, 37, "barrel", "up"), (27, 38, "barrel", "up"))
    ridge = max(b for a, b, c in ship.cells if (a, c) == (30, 35))
    for x in (29, 30, 31):
        for z in (34, 35, 36):
            for b in (ridge, ridge + 1):
                if (x, z) != (30, 35) and (x, b, z) not in ship.cells:
                    ship.set(x, b, z, "stripped_birch_wood" if x != 30 and z != 35 else "mangrove_planks")
    ship.set(30, ridge, 35, "spruce_planks")
    roof(ship, 29, 31, 34, 36, ridge + 2, 2, "warped")


def cottage(ship, x0, x1, z0, z1, name, slope, chimney, way, axis="z"):
    """A cottage: cream walls in a dark frame under a crooked roof, flowers under its windows, a brick chimney at (x, z), and its door to
    the green on row `way`."""
    y = GREEN + 1
    lay(ship, plan_box(x0, x1, z0, z1), GREEN, "spruce_planks", replace=True)
    cabin(ship, x0, x1, z0, z1, y, y + 2, CREAM, post=TIMBER, window="glass_pane", sill=1, every=2, first=2)
    gabled(ship, x0, x1, z0, z1, y + 3, slope, name, lambda a, b, c: "stripped_dark_oak_wood" if b == y + 3 else CREAM, axis=axis)
    for x, z in edge_cells(plan_box(x0, x1, z0, z1)):
        if (ship.at(x, y + 1, z) or "").endswith("_pane"):
            a, c = x + (x == x1) - (x == x0), z + (z == z1) - (z == z0)
            if (a, y, c) not in ship.cells and (a, y - 1, c) in ship.cells and (x, z) != (x1, way):
                ship.put(a, y, c, "flowering_azalea_leaves")
    door(ship, x1, y, way, "west", "dark_oak")
    middle = [((x0 + x1) // 2, z) for z in (z0, z1)] if axis == "z" else [(x, (z0 + z1) // 2) for x in (x0, x1)]
    for x, z in middle:
        if ship.at(x, y + 5, z) == f"minecraft:{CREAM}":
            ship.set(x, y + 4, z, "glass_pane")
    x, z = chimney
    for b in range(y, max(c[1] for c in ship.cells if (c[0], c[2]) == (x, z)) + 3):
        ship.set(x, b, z, "bricks")
    ship.put(x, b + 1, z, "flower_pot")


def cottages(ship):
    """Three cottages: the baker's and the miller's to port, with a kitchen garden between them, and the smith's astern."""
    y = GREEN + 1
    cottage(ship, 12, 18, 28, 33, "mangrove", crooked(6, .15), (12, 32), 31)
    bunk(ship, 14, y, 29, "west", "red"), bunk(ship, 14, y, 30, "west", "orange")
    stock(ship, y, (13, 32, "furnace", "east"), (14, 32, "barrel", "north"), (15, 32, "crafting_table"), (13, 31, "barrel", "up"))
    stock(ship, y, (17, 29, "spruce_stairs", "east"))
    ship.put(16, y, 29, "dark_oak_slab", type="top"), ship.put(16, y + 1, 29, "candle", candles=2)
    stock(ship, y, *((x, z, "yellow_carpet") for x, z in plan_box(15, 17, 30, 31)))

    cottage(ship, 12, 18, 37, 42, "bamboo", crooked(6, -.1, tilt=.5), (12, 41), 39, axis="x")
    bunk(ship, 14, y, 38, "west", "green"), bunk(ship, 16, y, 41, "east", "green")
    stock(ship, y, (13, 41, "furnace", "east"), (13, 39, "barrel", "up"), (14, 41, "barrel", "north"), (15, 38, "spruce_stairs", "west"))
    ship.put(16, y, 38, "dark_oak_slab", type="top"), ship.put(16, y + 1, 38, "candle", candles=3)
    stock(ship, y, *((x, z, "orange_carpet") for x, z in plan_box(14, 17, 39, 40)))

    cottage(ship, 13, 18, 50, 54, "dark_oak", crooked(6, .1, hollow=1.5), (13, 52), 52)
    bunk(ship, 15, y, 51, "west", "blue"), bunk(ship, 15, y, 53, "west", "blue")
    stock(ship, y, (14, 52, "barrel", "up"), (17, 53, "chest", "north"), (17, 51, "bookshelf"))
    stock(ship, y, *((x, z, "cyan_carpet") for x, z in plan_box(15, 17, 51, 53) if (x, y, z) not in ship.cells))
    hang(ship, y + 3, (15, 31), (15, 40), (16, 52))


def forge(ship):
    """The forge at the aft end of the green, open to the lane, with its tall chimney."""
    x0, x1, z0, z1, y = 28, 33, 50, 54, GREEN + 1
    lay(ship, plan_box(x0, x1, z0, z1), GREEN, "polished_andesite", replace=True)
    for x, z in edge_cells(plan_box(x0, x1, z0, z1)):
        for b in range(y, y + 3):
            if (x, z) in ((x0, z0), (x0, z1)):
                ship.set(x, b, z, TIMBER)
            elif x != x0:
                ship.set(x, b, z, STONE(x, b, z))
    gabled(ship, x0, x1, z0, z1, y + 3, lambda t, w: 3.4 * (1 - abs(t)), "deepslate", "cobblestone", axis="z")
    for b in range(y, y + 15):
        for x in (32, 33):
            for z in (53, 54):
                ship.set(x, b, z, "bricks" if b != y + 12 else "stone_bricks")
    ship.put(32, y + 15, 53, "smokestack"), ship.put(33, y + 15, 54, "smokestack")
    ship.set(31, y + 1, z0, "glass_pane")
    stock(ship, y, (29, 51, "smithing_table"), (30, 51, "blast_furnace", "south"), (31, 51, "blast_furnace", "south"), (32, 51, "furnace", "south"))
    stock(ship, y, (28, 53, "anvil", "east"), (30, 53, "anvil", "west"), (31, 53, "grindstone", "north"), (32, 52, "barrel", "west"))


def green(ship):
    """The well in the middle of the green, trodden paths from door to door, the kitchen garden, and the bell in its gate over the stern stairs."""
    y = GREEN + 1
    for x, z in plan_box(22, 24, 33, 35) - {(MID, 34)}:
        ship.put(x, y, z, "stone_bricks" if (x, z) in ((22, 34), (24, 34)) else "stone_brick_slab")
    ship.set(MID, GREEN, 34, "light_blue_stained_glass")
    for x in (22, 24):
        for b in (y + 1, y + 2):
            ship.put(x, b, 34, "spruce_fence")
    roof(ship, 22, 24, 33, 35, y + 3, 1.8, "spruce", over=1)
    ship.put(MID, y + 2, 34, "chain")

    path = set()
    for points in (((17, 27), (20, 30), (20, 36), (22, 40), (22, 42)), ((29, 27), (23, 28), (23, 31), (24, 33), (24, 36), (23, 40)),
                   ((20, 39), (19, 43), (19, 52), (21, 55)), ((24, 42), (27, 44), (27, 49), (26, 53), (24, 55)),
                   ((17, 47), (19, 47)), ((29, 47), (28, 47))):
        for (a, b), (c, d) in zip(points, points[1:]):
            n = 2 * max(abs(c - a), abs(d - b))
            path |= {(round(a + (c - a) * i / n), round(b + (d - b) * i / n)) for i in range(n + 1)}
    path |= {(x + 1, z) for x, z in path}
    for x, z in path:
        if ship.at(x, GREEN, z) == "minecraft:moss_block":
            ship.set(x, GREEN, z, MUD)
    garden(ship, {(x, z) for x, z in plan_box(12, 17, 34, 36) if (x, y, z) not in ship.cells}, GREEN)
    ship.put(18, y, 34, "composter"), ship.put(18, y, 36, "barrel", facing="up")

    for x in (20, 26):
        for b in range(y, y + 4):
            ship.put(x, b, 56, TIMBER)
    for x in range(20, 27):
        ship.put(x, y + 4, 56, "stripped_dark_oak_log", axis="x")
    gabled(ship, 20, 26, 56, 56, y + 5, lambda t, w: 2.6 * (1 - abs(t)), "spruce", CREAM, axis="z")
    ship.put(MID, y + 3, 56, "minecraft:bell", attachment="ceiling", facing="north")

    stock(ship, y, (29, 43, "oak_fence_gate", "east"), *((29, z, "oak_fence") for z in (41, 42, 44)), *((x, 45, "oak_fence") for x in range(29, 35)))
    stock(ship, y, (34, 41, "hay_block"), (33, 41, "composter"), (25, 30, "spruce_stairs", "east"), (25, 31, "spruce_stairs", "east"))
    for x in (22, 23, 24):
        ship.put(x, y, 52, "spruce_slab", type="top")
    stock(ship, y + 1, (22, 52, "barrel", "up"), (23, 52, "hay_block"), (24, 52, "hay_block"))
    for x in (22, 24):
        for z, face in ((51, "north"), (53, "south")):
            ship.put(x, y, z, "dark_oak_trapdoor", facing=face, half="bottom", open="true")
    for x, z in ((25, 29), (22, 42), (18, 45), (22, 54), (28, 50)):
        if (x, y, z) not in ship.cells:
            ship.put(x, y, z, "spruce_fence"), ship.put(x, y + 1, z, "spruce_fence"), ship.put(x, y + 2, z, "lantern")


def fields(ship, hull):
    """What stands in the fields: hedges on the walls, fruit trees, scarecrows, and a composter and a barrel at every field."""
    upper, top = contour(UPPER), contour(TOP)
    stairs = {(x, z) for x in range(14, 19) for z in range(17, 27)}
    stairs |= {(46 - x, z) for x, z in stairs} | {(x, z) for x in range(21, 26) for z in range(55, 69)}
    for x, z in sorted(edge_cells(upper) - top - stairs):
        if (x, FIELD + 1, z) not in ship.cells:
            ship.put(x, FIELD + 1, z, BUSH)
    rails(ship, (edge_cells(top) - stairs) | {(a, z) for x in range(11, 17) for a in both(x) for z in (45, 49)}, GREEN + 1, "oak_fence")
    for x, z in sorted(edge_cells(hull.level(LANE))):
        if not 19 <= z <= 62 and abs(x - MID) > 2 and (x, LANE + 1, z) not in ship.cells:
            ship.put(x, LANE + 1, z, BUSH)
    for x in both(15):
        out = 1 if x < MID else -1
        tree(ship, x, LANE + 1, 11, 4, "cherry_leaves", "cherry_log", turn=out)
        tree(ship, x, LANE + 1, 69, 4, "cherry_leaves", "cherry_log", turn=-out)
        tree(ship, x - 2 * out, FIELD + 1, 60, 4, turn=out)
        tree(ship, x - out, FIELD + 1, 23, 4, turn=-out)
    tree(ship, 21, GREEN + 1, 38, 6, "oak_leaves", lobes=((0, 0, 0, 2.75), (-1.5, -1, .8, 1.7)))
    for x, by, y, z in ((20, 21, LANE + 1, 7), (20, 21, LANE + 1, 71), (19, 18, FIELD + 1, 19), (20, 19, FIELD + 1, 60)):
        for a in (*both(x), *both(by)):
            if ship.at(a, y - 1, z) == "minecraft:dirt":
                ship.set(a, y - 1, z, "moss_block")
        stock(ship, y, *((a, z, "composter") for a in both(x)), *((a, z, "barrel", "up") for a in both(by)))
    for x, y, z, face in ((29, LANE + 1, 9, "north"), (18, LANE + 1, 14, "north"), (28, LANE + 1, 69, "south"), (29, FIELD + 1, 62, "south")):
        ship.set(x, y - 1, z, "moss_block")
        ship.put(x, y, z, "oak_fence"), ship.put(x, y + 1, z, "hay_block"), ship.put(x, y + 2, z, "carved_pumpkin", facing=face)
        for a in (x - 1, x + 1):
            ship.put(a, y + 1, z, "oak_fence")
    for y in (LANE, FIELD, GREEN):
        for x, z in sorted({(a, c) for a, b, c in ship.cells if b == y}):
            if ship.at(x, y, z) == "minecraft:moss_block" and (x, y + 1, z) not in ship.cells and (x, y + 2, z) not in ship.cells:
                pick = (x * 29 + z * 47 + x * z * 7) % 27
                if pick < len(WILD):
                    ship.put(x, y + 1, z, WILD[pick])


def ceilings(ship, hull):
    """Panels of trapdoors under the soil and the moss, over the hall and its balcony and over the stern cabin."""
    for plan, y in ((plan_box(12, 34, HALL, SHAFT), GREEN - 1), ({(x, z) for x, z in hull.level(LANE - 1) if z >= CABIN}, LANE - 1)):
        for x, z in sorted(plan):
            if (x, y, z) not in ship.cells and not (ship.at(x, y + 1, z) or "_planks").endswith("_planks"):
                ship.put(x, y, z, "spruce_trapdoor", half="top")


def stern(ship, hull):
    """The stern gallery, a broad glazed bay on brackets over the jets, its middle standing out a block farther under a narrow roof; the rudder
    below it, hung on the stern post; a pair of lanterns on the rail, and in the low field before it a patchwork ensign on its staff."""
    skin, reach = hull.body.skin, 8
    for x in range(MID - reach, MID + reach + 1):
        off = abs(x - MID)
        out = 76 if off <= 4 else 75
        for y in range(6, 10):
            aft = max(z for a, b, z in skin if (a, b) == (x, y))
            if off < reach and y in (7, 8):
                for z in range(68, aft + 1):
                    if (x, y, z) in skin:
                        ship.remove(x, y, z)
            for z in range(aft + 1, out + 1):
                end, side = z == out, off == reach or off == 4 and z > 75
                if y in (6, 9):
                    ship.set(x, y, z, "stripped_dark_oak_log", axis="x" if end else "z") if end or side else ship.set(x, y, z, "spruce_planks")
                elif end or side:
                    ship.set(x, y, z, TIMBER if off in (4, reach) and end else "glass_pane")
        ship.set(x, 10, max(out, 1 + max(z for a, b, z in skin if (a, b) == (x, 10))), "warped_stairs", facing="north")
        if off in (0, 4, reach):
            ship.set(x, 5, out, "dark_oak_stairs", facing="north", half="top")
        if off in (2, 6):
            ship.put(x, 8, out - 1, "lamp", hanging="true")
    for y, z0, z1 in ((3, 70, 76), (2, 69, 76), (1, 66, 76), (0, 65, 75)):
        for z in range(z0, z1 + 1):
            if (ship.at(MID, y, z) or "slab").endswith(("slab", "stairs")):
                ship.set(MID, y, z, "stripped_dark_oak_wood" if z == z1 or y in (0, 3) else "oak_planks")
    for x in (MID - 5, MID + 5):
        ship.put(x, 1 + max(y for a, y, z in skin if (a, z) == (x, 75)), 75, "lamp")
    for y in range(LANE + 1, 23):
        ship.put(MID, y, 71, "dark_oak_fence")
    ship.put(MID, 23, 71, "flag")
    for y, row in ((22, "rrco"), (21, "rrcco"), (20, "ccccc"), (19, "oocr")):
        for z, c in enumerate(row, 72):
            ship.set(MID, y, z, {"r": RED, "o": OCHRE, "c": CREAM}[c])


CREEPERS = ((6, 2.5, 3), (15, 4, 4), (20, 2, 3), (33, 2.5, 2), (48, 2.5, 2), (61, 3, 4), (66, 3, 3), (72, 3, 4))     # each its row, spread and length


def trim(ship, hull):
    """The curled head of the stem, the ways aboard, creepers over the gunwale, rails and lights."""
    for y, rows in ((16, (0, 1, 3)), (17, (0, 3)), (18, (0, 1, 2, 3))):
        for z in rows:
            ship.set(MID, y, z, GILT if (y, z) == (16, 1) else "stripped_dark_oak_wood")
    ship.set(MID, 18, 0, "dark_oak_stairs", facing="south"), ship.set(MID, 18, 3, "dark_oak_stairs", facing="north")
    for x in (MID - 1, MID + 1):
        ship.set(x, 16, 3, "dark_oak_stairs", facing="east" if x < MID else "west")
    ship.put(MID, 15, 0, "lamp", hanging="true")
    ship.put(MID, 13, 2, "figurehead")
    for x, side in ((7, "west"), (39, "east")):
        ship.remove(x, 11, GAPS[1])
        out = 4 if side == "west" else 42
        ladder(ship, out, 0, LANE - 1, GAPS[1], side)
        hull.ways.add((x, GAPS[1]))
        for z in (GAPS[1] - 1, GAPS[1] + 1):
            ship.put(x, 12, z, "lantern")
    ship.put(MID, LANE + 1, 7, "clamp")
    ship.put(MID, LANE + 1, 72, "clamp")
    for (x, z), y in sorted(hull.rim().items()):
        long = max(round(n * (1 - abs(z + .5 - at) / reach)) for at, reach, n in CREEPERS)
        if long < 1 or abs(x - MID) < 4:
            continue
        for d in ("north", "south", "west", "east"):
            a, c = x + DIRECTIONS[d][0], z + DIRECTIONS[d][2]
            if abs(a + .5 - CX) > hull.half(y, c + .5) and 0 <= c < LENGTH:
                for k in range(long - (a * 5 + c * 3) % 2):
                    if (a, y - k, c) in ship.cells or (x, y - k, z) not in ship.cells:
                        break
                    ship.put(a, y - k, c, BUSH)
    ship.put(2, 16, 36, "red_light")
    ship.put(44, 16, 36, "green_light")
    ship.put(MID, 13, 76, "nameplate")
    ship.put(MID, max(y for x, y, z in ship.cells if (x, z) == (MID, 47)) + 1, 47, "pennant")
    top = max(y for x, y, z in ship.cells if (x, z) == (MID, 21))
    ship.set(MID, top, 21, "warped_planks")
    ship.put(MID, top + 1, 21, "bars")
    hull.rail(ship)


WHOLE = ("_planks", "_log", "_wood", "_bricks", "cobblestone", "andesite", "sandstone", "terracotta", "moss_block", "dirt", "packed_mud")


def hollow(ship):
    """Saves weight in the hill: leaves out the blocks shut in by whole blocks on all six sides, never two on top of each other, nor one that a
    lamp's boss hangs from."""
    whole = {at for at, cell in ship.cells.items() if cell[0].endswith(WHOLE)}
    for x, y, z in sorted(whole):
        if all((x + a, y + b, z + c) in whole for a, b, c in DIRECTIONS.values()):
            if (x, y - 1, z) in ship.cells and ship.at(x, y - 2, z) != "minecraft:lantern":
                ship.remove(x, y, z)


def widen(ship, by):
    """Moves the ship over in a box `by` cells wider on each side: the bags hang outside the hull's own, in which everything above is measured."""
    ship.cells = {(x + by, y, z): cell for (x, y, z), cell in ship.cells.items()}
    ship.box = (ship.box[0] + 2 * by, *ship.box[1:])
