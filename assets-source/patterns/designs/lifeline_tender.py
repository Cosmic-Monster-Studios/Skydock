"""The Lifeline Tender: a lighthouse inside a lifebuoy.

A fat ring of gas, white with red bands, runs round a stout red hull, its crest level with her main deck, open to the sky between the two.
Rope nets on its flanks, its bow and its stern catch what drifts by, with a grab-rope of chain below them, and brass lamps along its crest
make it a ring of lights by night. Amidships stands the lighthouse. Its foot is the stair of the whole ship; at its top a glazed lantern room
and a gallery with four searchlights look out over everything. She carries the white cross on both flanks, on the roof of her bridge, and
under her keel for those who look up at her.

Forward of the tower lies the wireless room, with the bridge on its roof, and before it the high forecastle. Aft of the tower lies the mess,
where the rescued are warmed and fed, with the apothecary's garden on its roof; two stairs lead from the garden down to the open working
deck, where the gantry over the stern swings the pods in. A gangway on each side crosses the ring to a rope ladder.

Below, the crew's berths, the stores and a gallery over the engines take the upper of two floors. On the lower one a ramp on each side comes
up into the receiving hall, next to the ward, and the engine room lies behind it. The steam twin has two steam engines in line where the
turbine stands; their funnels rise through the mess, the after one as the chimney of its range, the fore one, with a stove in it, in place
of its long table."""
from shipkit import *

W, H, L = 35, 36, 53
CX, MID, MZ = 17.5, 17, 26                                    # the ship's middle, its middle column, and the lighthouse's middle row
HOLD, LOWER, DECK, FORECASTLE, UPPER, LANTERN = 2, 6, 11, 14, 15, 27     # the floors
BERTHS, WARD, ENGINES, HOUSE, BAY = 16, 22, 31, 33, 44        # the bulkheads below decks, and the front and the after wall of the mess
ENGINE_WELL = plan_box(12, 22, 34, 43) | {(21, 44), (22, 44)}  # the opening in the lower deck over the engines, with the head of their stair
ELBOWS = {(10, 13), (24, 13), (9, 16), (25, 16)}              # the corners outside the bulwark where the hull widens, filled so its rail runs on


def build(steam=False):
    id, twin_of = steam_variant("lifeline_tender", steam)
    ship = Ship(id, "cruiser", (W, H, L), steam_twin_of=twin_of)
    hull = lay_hull(ship)
    ring = lifebuoy(ship, hull)
    decks(ship)
    lighthouse(ship)
    fore_house(ship)
    after_house(ship)
    stair(ship)
    lobbies(ship)
    engine_room(ship, hull, steam)
    ramps(ship)
    ward(ship, hull)
    receiving_hall(ship, hull)
    berths(ship, hull)
    stores(ship, hull)
    wireless_room(ship)
    bridge_room(ship)
    mess(ship, steam)
    physic_garden(ship, steam)
    working_deck(ship)
    foredeck(ship)
    side_decks(ship)
    nets(ship)
    necklace(ship, ring)
    gangways(ship)
    lights(ship)
    hull.rail(ship, z0=13, z1=45)
    rails(ship, ELBOWS, DECK + 2)
    gas(ship, ring.room, 1.4)
    light(ship)
    return finish(ship)


# ---- the ship ------------------------------------------------------------------------------------------------------------

def both(x):
    """A column to port and its fellow to starboard."""
    return x, W - 1 - x


def octagon(r, cut):
    """The lighthouse's plan: a square of r cells each way about its middle, its corners cut off where the steps out add up to more than `cut`."""
    return {(MID + a, MZ + b) for a in range(-r, r + 1) for b in range(-r, r + 1) if abs(a) + abs(b) <= cut}


def inside(hull, y, z):
    """The first free column inside the hull's port side."""
    return min(x for x, zz in hull.level(y) if zz == z)


def furnish(ship, y, things):
    """Puts one thing in each cell of a floor: {(x, z): name}."""
    for (x, z), name in things.items():
        ship.put(x, y, z, name)


def lay_hull(ship):
    """A stout tug's hull: a high forecastle over a raked bow, a full middle, and a counter that hangs out over the jets. The sheer runs level
    and steps up to the bow and to the stern, each step eased by a stair. Her flat bottom bears a white cross on a red field."""
    hull = Hull(CX, 3, 51, beam=curve((3, .5), (5.5, 2.7), (9, 4.8), (13, 6.8), (17, 8), (21, 8.5), (39, 8.5), (46, 8.1), (51, 7)),
                keel=curve((3, 14.2), (4.6, 12.7), (6.6, 11.2), (7.6, 9), (9, 5.4), (11, 2.8), (13.5, 1), (17, 0), (41, 0), (44.5, .9), (46.6, 2.2),
                           (47.6, 4.5), (47.9, 11), (51, 11)),
                sheer=lambda z: 16 if z < 10 else 15 if z < 11 else 14 if z < 12 or z > 47 else 13,
                section=curve((3, 1.6), (9.5, 2.2), (14, 3.1), (20, 4.4), (46, 4.6), (51, 4)))

    def planking(x, y, z):
        if y == hull.sheer(z + .5) - 1:
            return "white_concrete"
        return "deepslate_tiles" if y < 2 else "chalk" if y == 2 else "red_concrete"
    hull.draw(ship, planking)
    bottom = {(x, z) for x, y, z in hull.body.skin if y == 0}
    for x, z in bottom - edge_cells(bottom):
        across, along = abs(x - MID), abs(z - 29)             # from the middle of the bottom
        cross = across <= 1 and along <= 5 or along <= 1 and across <= 5
        ship.set(x, 0, z, "white_concrete" if cross else "red_concrete")
    hull.floor(ship, HOLD, lambda x, z: "white_concrete" if z < WARD else "spruce_planks" if z < ENGINES else "deepslate_tiles")
    hull.floor(ship, LOWER, "spruce_planks", lambda x, z: (x, z) not in ENGINE_WELL)
    hull.floor(ship, DECK, "spruce_planks", lambda x, z: z > 7)
    lay(ship, plan_box(12, 22, 48, 49), DECK, "spruce_planks", True)
    hull.floor(ship, FORECASTLE, "spruce_planks", lambda x, z: z <= 8)
    for y in (DECK + 1, DECK + 2):
        hull.bulkhead(ship, 8, y, y, "white_concrete")
    hull.bulkhead(ship, WARD, HOLD + 1, LOWER - 1, "white_concrete")
    hull.bulkhead(ship, BERTHS, LOWER + 1, DECK - 1, "white_concrete")
    hull.bulkhead(ship, ENGINES, HOLD + 1, DECK - 1, "white_concrete")
    hull.ports(ship, HOLD + 2, (16, 20, 24, 28, 33, 36, 39))
    for x in both(10):
        ship.set(x, HOLD + 2, 18, "porthole")
    hull.ports(ship, LOWER + 2, (25, 28, 36, 40, 44))
    for row, side in ((10, "north"), (11, "north"), (12, "north"), (46, "south")):
        for (x, z), y in hull.rim(row, row).items():
            ship.set(x, y + 1, z, "smooth_quartz_stairs", facing=side)
    for x in both(10):                                        # the bulwark is two wide there; this keeps the crew from climbing over it
        ship.set(x, DECK + 2, 46, "smooth_quartz_stairs", facing="south")
    lay(ship, ELBOWS, DECK + 1, "white_concrete")
    return hull


def track(a, b, r):
    """How far a point lies outside the middle line of the ring, below zero inside it: a box a by b either way, its corners rounded to r."""
    def off(x, z):
        u, v = abs(x - CX) - (a - r), abs(z - MZ - .5) - (b - r)
        return math.hypot(max(u, 0), max(v, 0)) + min(max(u, v), 0) - r
    return off


def lifebuoy(ship, hull):
    """The ring of gas, six across and seven high and round as a tire: white, with a broad red band round each corner and one on each flank
    that bears a white cross. Quartz steps ease its shoulders where it is white, and dark beams hold it off the hull's sides."""
    off = track(13.5, 22.5, 11)
    half = {5: 1.1, 6: 2, 7: 3, 8: 3, 9: 3, 10: 2, 11: 1.1}   # half the ring's width by height; the tenths keep its crest straight up to the red

    def red(x, z):
        return abs(z - MZ) <= 4 or min(z, L - 1 - z) <= 10 and min(x, W - 1 - x) <= 10
    taken = set(hull.body.room) | set(hull.body.skin)
    ring = form(ship, lambda x, y, z: abs(off(x, z)) <= half.get(math.floor(y), -1), (1, 5, 1), (W - 2, 11, L - 2),
                lambda x, y, z: "red_wool" if red(x, z) else "white_wool", about=CX, keep=lambda x, y, z: (x, y, z) not in taken, smooth=False)
    for y in (10, 11):
        for x, z in sorted((x, z) for x, yy, z in ring.skin if yy == y - 1):
            across = ("east", "west") if 11 <= z < L - 11 else ("north", "south")
            inward = [side for side in across if (x + DIRECTIONS[side][0], y, z + DIRECTIONS[side][2]) in ring.skin
                      and off(x + DIRECTIONS[side][0] + .5, z + DIRECTIONS[side][2] + .5) < off(x + .5, z + .5)]
            if inward and not red(x, z) and off(x + .5, z + .5) > 0 and (x, y, z) not in ship.cells:
                ship.put(x, y, z, "smooth_quartz_stairs", facing=inward[0])
    for x in both(1):
        for y in (7, 8, 9):
            for z in range(MZ - 4, MZ + 5):
                ship.set(x, y, z, "white" if abs(y - 8) + abs(z - MZ) <= 1 else "red")
    for z in (10, 14, 18, 22, 30, 34, 38, 42):
        for x in range(1, MID):
            if all((x, 8, z) not in cells for cells in (ship.cells, ring.room, hull.body.room)) and any((q, 8, z) in ring.skin for q in range(x)):
                for q in both(x):
                    ship.put(q, 8, z, "dark_oak_log", axis="x")
                    if (x + 1, 8, z) in hull.body.skin:
                        for y in range(9, DECK + 2):
                            ship.put(q, y, z, "chain")
    return ring


def terrace():
    """The plan of the garden deck over the mess, fitted round the back of the tower."""
    return plan_box(11, 23, 29, BAY) - octagon(4, 6)


def bridge_deck():
    """The plan of the bridge deck, with a wing on each side."""
    return plan_box(11, 23, 12, 22, 3) | plan_box(9, 25, 17, 20)


def decks(ship):
    """The two upper decks, and the rail round the garden."""
    for plan, rim in ((bridge_deck(), "white_concrete"), (terrace(), "red_concrete")):
        lay(ship, plan, UPPER, lambda x, y, z: rim if (x, z) in edge_cells(plan) else "spruce_planks")
    open_edge = {(x, BAY) for x in (12, 13, 21, 22)} | {(x, z) for x, z in terrace() if 13 <= x <= 21 and z < 32}
    rails(ship, edge_cells(terrace()) - open_edge, UPPER + 1)


def lighthouse(ship):
    """The tower: two drums, the upper one narrower, banded red and white, with a window on each side over a stone course, a gallery, and the
    glazed lantern room with its great lamp under a stepped red cap."""
    for y in range(DECK + 1, LANTERN):
        wall = octagon(4, 6) - octagon(3, 5) if y < 18 else octagon(3, 4) - octagon(2, 3)
        lay(ship, wall, y, "red_concrete" if (y - DECK - 1) // 3 % 2 else "white_concrete", True)
    for y in (DECK, UPPER):
        lay(ship, octagon(4, 6), y, "spruce_planks")
    for x, z in octagon(4, 6) - octagon(3, 4):
        side = ("west" if x > MID else "east") if abs(x - MID) >= abs(z - MZ) else ("north" if z > MZ else "south")
        ship.set(x, 18, z, "smooth_quartz_stairs", facing=side)
        ship.set(x, LANTERN - 1, z, "smooth_quartz_stairs", facing=side, half="top")
    gallery = octagon(5, 8)
    lay(ship, gallery, LANTERN, lambda x, y, z: "white_concrete" if (x, z) in edge_cells(gallery) else "spruce_planks", True)
    rails(ship, edge_cells(gallery) - {(MID - 5, MZ), (MID + 5, MZ), (MID, MZ - 5), (MID, MZ + 5)}, LANTERN + 1)
    for x, z, side in ((MID - 5, MZ, "west"), (MID + 5, MZ, "east"), (MID, MZ - 5, "north"), (MID, MZ + 5, "south")):
        ship.put(x, LANTERN + 1, z, "searchlight", facing=side)
    for y in range(LANTERN + 1, LANTERN + 4):
        lay(ship, octagon(3, 4) - octagon(2, 3), y, "glass")
    ship.put(MID, LANTERN + 1, MZ, "brass")
    for y in (LANTERN + 2, LANTERN + 3):
        lay(ship, octagon(1, 1), y, "glowstone")
    for y, plan in ((31, octagon(4, 6)), (32, octagon(3, 4) - octagon(1, 2)), (33, octagon(2, 3)), (34, octagon(1, 1))):
        lay(ship, plan, y, "red_concrete")
    ship.set(MID, 34, MZ, "brass")
    ship.put(MID, 35, MZ, "bars")
    door(ship, MID, LANTERN + 1, MZ + 3, "south", "mangrove")
    for side in HORIZONTAL:
        a, _, c = DIRECTIONS[side]
        for y in (21, 22):
            ship.set(MID + 3 * a, y, MZ + 3 * c, "glass")
    lay(ship, octagon(4, 5) - octagon(3, 4), 20, "smooth_quartz_slab", type="top")


def stair(ship):
    """The stair: half a turn from floor to floor, up along the port wall going forward and up along the starboard wall going aft; above the
    bridge deck it winds up to the lantern round a shaft of light."""
    flight(ship, 15, HOLD + 1, 28, "north", 4, under="soffit")
    flight(ship, 20, LOWER + 1, 24, "south", 5, under="soffit")
    flight(ship, 14, DECK + 1, 27, "north", 4, under="soffit")
    way = ((18, 25, "south"), (19, 25, "east"), (19, 26, "south"), (19, 27, "south"), (18, 27, "west"), (18, 28, "south"),
           (17, 28, "west"), (16, 28, "west"), (16, 27, "north"), (15, 27, "west"), (15, 26, "north"), (15, 25, "north"))
    turns = [((x, z), UPPER + 1 + i, toward) for i, (x, z, toward) in enumerate(way)]
    for (x, z), y, toward in turns:
        for up in (1, 2, 3):
            ship.remove(x, y + up, z)
    for (x, z), y, toward in turns:
        ship.set(x, y, z, "spruce_stairs", facing=toward)
    ship.put(MID, 19, MZ, "brass")
    for y in range(20, LANTERN):
        ship.put(MID, y, MZ, "glowstone")
        for x, z in ((16, 26), (18, 26), (17, 25), (17, 27)):
            ship.put(x, y, z, "glass")
    rails(ship, [(14, 26), (14, 27), (14, 28), (16, 26), (16, 27), (16, 28), (15, 29)], LOWER + 1)
    rails(ship, [(19, 25), (19, 26), (19, 27), (20, 24)], DECK + 1)
    rails(ship, [(15, 25), (15, 26), (15, 27), (14, 28)], UPPER + 1)
    rails(ship, [(16, 26), (17, 27), (16, 28)], LANTERN + 1)
    for y in (DECK + 1, UPPER + 1):
        door(ship, MID, y, 22, "north", "mangrove")
        door(ship, MID, y, 30, "south", "mangrove")


def lobbies(ship):
    """The foot of the tower on two decks, where all ways meet. On the main deck: lockers under the stair, hand lamps ready on a shelf, the log
    of rescues on its lectern, the barometer, and benches. On the bridge deck: the lamp keeper's desk below his stair."""
    up, high = DECK + 1, UPPER + 1
    for y in (up, high):
        for z in range(23, 30):
            ship.put(MID, y, z, "red_carpet")
    for z in (24, 28):
        ship.put(MID, UPPER - 1, z, "lamp", hanging="true")
    furnish(ship, up, {(14, 24): "barrel[facing=east]", (14, 25): "barrel[facing=east]", (15, 23): "barrel[facing=south]",
                       (16, 23): "lectern[facing=south]", (18, 23): "spruce_slab[type=top]", (19, 23): "spruce_slab[type=top]"})
    furnish(ship, up + 1, {(14, 24): "barrel[facing=east]", (15, 23): "candle[candles=3]", (18, 23): "lantern", (19, 23): "lantern",
                           (15, 29): "panel[facing=north]"})
    for x in (15, 16, 18, 19):
        ship.put(x, up, 29, "spruce_stairs", facing="south")
    furnish(ship, high, {(19, 25): "barrel[facing=north]", (20, 25): "barrel[facing=west]", (20, 26): "dark_oak_slab[type=top]",
                         (20, 27): "dark_oak_slab[type=top]", (19, 27): "seat[facing=east]", (20, 28): "bookshelf",
                         (15, 29): "spruce_stairs[facing=south]", (16, 29): "spruce_stairs[facing=south]"})
    furnish(ship, high + 1, {(20, 26): "lantern", (20, 27): "candle[candles=2]", (15, 23): "lamp[hanging=true]", (19, 23): "lamp[hanging=true]"})


def fore_house(ship):
    """The wireless room's walls and the bridge's, eight-sided, under a red roof with a white cross on it, and the rail round the bridge deck."""
    plan = plan_box(12, 22, 13, 22, 2)
    ports = {(15, 13), (19, 13), (13, 14), (21, 14), (12, 15), (22, 15), (12, 17), (22, 17)}
    posts = {(14, 13), (20, 13), (12, 15), (22, 15)}
    for y in range(DECK + 1, UPPER):
        lay(ship, edge_cells(plan), y, lambda x, y, z: "porthole" if y == DECK + 2 and (x, z) in ports else "white_concrete")
    for y in range(UPPER + 1, UPPER + 4):
        lay(ship, edge_cells(plan), y, lambda x, y, z: "glass" if y > UPPER + 1 and z < 20 and (x, z) not in posts else "white_concrete")
    cross = plan_box(16, 18, 14, 20) | plan_box(14, 20, 16, 18)
    lay(ship, plan, UPPER + 4, lambda x, y, z: "white_concrete" if (x, z) in cross else "red_concrete")
    lay(ship, plan_box(11, 23, 12, 22, 2), UPPER + 4, "smooth_quartz_slab", type="top")
    door(ship, MID, DECK + 1, 13, "north", "mangrove")
    for x, side in ((12, "west"), (22, "east")):
        door(ship, x, DECK + 1, 19, side, "mangrove")
        door(ship, x, UPPER + 1, 19, side, "mangrove")
    rails(ship, edge_cells(bridge_deck()) - octagon(4, 6), UPPER + 1)


def after_house(ship):
    """The walls of the mess, between arcades that carry the garden deck, with a red cross round the porthole in the after one."""
    up = DECK + 1

    windows = {(x, z) for x in (12, 22) for z in (36, 38, 39, 41, 42)} | {(x, HOUSE) for x in (14, 15, 19, 20)} | {(x, BAY) for x in (13, 21)}

    def wall(x, y, z):
        return "glass" if y == up + 1 and (x, z) in windows else "white_concrete"
    for y in range(up, UPPER):
        lay(ship, edge_cells(plan_box(12, 22, HOUSE, BAY)), y, wall)
    for x, y in ((MID, up), (MID - 1, up + 1), (MID + 1, up + 1), (MID, up + 2)):
        ship.set(x, y, BAY, "red_wool")
    ship.set(MID, up + 1, BAY, "porthole")
    for x in both(11):
        for z in (31, 34, 37, 40, 43):
            for y in range(up, UPPER):
                ship.set(x, y, z, "quartz_pillar")
            for k, face in ((1, "north"), (-1, "south")):
                if z + k in range(32, BAY):
                    ship.put(x, UPPER - 1, z + k, "smooth_quartz_stairs", facing=face, half="top")
    door(ship, MID, up, HOUSE, "north", "mangrove")
    for x in both(15):
        door(ship, x, up, BAY, "south", "mangrove")
    for x, side in ((12, "west"), (22, "east")):
        door(ship, x, up, 35, side, "mangrove")


def ramps(ship):
    """A door in a deep white frame under the ring on each side, below the cross, with a boarding ramp for its sill."""
    for x, side in ((10, "west"), (24, "east")):
        out = x - 1 if x < MID else x + 1
        for y in (3, 4):
            ship.remove(out, y, MZ)
        ship.set(out, HOLD, MZ, "ramp", facing=side)
        ship.set(x, HOLD, MZ, "white_concrete")
        door(ship, x, HOLD + 1, MZ, side, "mangrove")
        for y in range(HOLD + 1, LOWER):
            for z in (MZ - 1, MZ, MZ + 1):
                if y == LOWER - 1 or z != MZ:
                    for at in (x, out):
                        if at == x or ship.at(at, y, z) is not None:
                            ship.set(at, y, z, "white_concrete")


# ---- below decks ---------------------------------------------------------------------------------------------------------

def ward(ship, hull):
    """The sick bay, lined in white: six beds behind curtains, each under a porthole, the dispensary in the bow and the doctor's desk before it."""
    up = HOLD + 1
    for y in (up, up + 1, up + 2):
        for x, z in sorted(hull.level(y)):
            port = min(x, W - 1 - x)
            wall = z <= 12 or z in (13, 14) and port <= 13 or z == 15 and port <= 12 or 15 < z < WARD and port <= 11
            if wall and not (y == up + 1 and (z in (16, 18, 20) or z == 11 and port >= 15 or z == 12 and port >= 15)):
                ship.put(x, y, z, "white_concrete")
    for x in both(13):
        s = 1 if x < MID else -1
        for z in (16, 18, 20):
            bunk(ship, x, up, z, "west" if x < MID else "east", "white")
        for z in (17, 19):
            for y in (up, up + 1, up + 2):
                for a in (x, x - s):
                    ship.put(a, y, z, "white_stained_glass_pane")
        for a in (x, x - s):
            ship.put(a, up, 21, "barrel", facing="north")
        ship.put(x, up + 1, 21, "candle", candles=2, lit="true")
        ship.put(x + s, up, 13, "barrel", facing="south")
        ship.put(x + s, up + 1, 13, "candle", candles=2, lit="true")
    for x in (15, 17, 19):
        ship.set(x, up, 12, "barrel", facing="south")
    furnish(ship, up + 1, {(15, 11): "lime_stained_glass", (16, 11): "bookshelf", (17, 11): "light_blue_stained_glass",
                           (18, 11): "bookshelf", (19, 11): "magenta_stained_glass", (16, 12): "brewing_stand", (18, 12): "brewing_stand",
                           (17, 15): "candle[candles=3]"})
    furnish(ship, up, {(x, 15): "birch_slab[type=top]" for x in (16, 17, 18)})
    ship.put(MID, up, 14, "seat", facing="south")
    for x, z in {(x, 18) for x in range(15, 20)} | {(MID, z) for z in range(16, 21)}:
        ship.put(x, up, z, "red_carpet")
    for x, z in ((MID, 13), (15, 18), (19, 18)):
        ship.put(x, up + 2, z, "lamp", hanging="true")
    door(ship, MID, up, WARD, "south", "birch")
    for x in both(13):
        for a, y in ((x, up), (x, up + 1), (x, up + 2), (x - 1, up + 1), (x + 1, up + 1)):
            ship.set(a, y, WARD, "red_concrete")


def receiving_hall(ship, hull):
    """Where the ramps come up: a red line on the floor leads from both doors to the ward, past benches, shelves of blankets, and a table on
    each side of the engine room's door to look the rescued over."""
    up = HOLD + 1
    for x in both(13):
        s = 1 if x < MID else -1
        for a, z in ((x - 2 * s, 26), (x - s, 26), (x, 26), (x, 25), (x, 24), (x + s, 24), (x + 2 * s, 24), (x + 3 * s, 24)):
            ship.put(a, up, z, "red_carpet")
        for a in (x - 2 * s, x - s):
            ship.put(a, up, 23, "spruce_stairs", facing="north")
        for a, name in ((x - 2 * s, "barrel"), (x - s, "barrel"), (x, "barrel")):
            ship.put(a, up, 30, name, facing="north")
        for a, name in ((x - 2 * s, "red_wool"), (x - s, "white_wool"), (x, "red_wool")):
            ship.put(a, up + 1, 30, name)
    for x in (14, 15, 19, 20):
        ship.put(x, up, 30, "birch_slab", type="top")
        ship.put(x, up + 1, 30, "white_carpet")
    ship.put(MID, up, 24, "red_carpet")
    ship.put(MID, up, 23, "red_carpet")
    for x in both(12):
        ship.put(x, up + 2, 25, "lamp", hanging="true")
    ship.put(MID, up + 2, 28, "lamp", hanging="true")
    for y, z in ((up, 25), (up + 1, 25), (up, 26)):           # under the stair
        ship.put(15, y, z, "barrel", facing="east")
    ship.set(15, up + 1, 26, "spruce_planks")
    mats(ship, hull, range(WARD + 1, ENGINES), "brown_carpet")


def mats(ship, hull, rows, name):
    """Mats along the hull's sides on the lower floor, where her white plating would show in it."""
    for x, z in sorted(hull.level(HOLD + 1)):
        if z in rows and ship.at(x, HOLD, z) == "minecraft:white_concrete" and ship.at(x, HOLD + 1, z) is None:
            ship.put(x, HOLD + 1, z, name)


def engine_room(ship, hull, steam):
    """The turbine, or two steam engines in line, under a gallery with the workshop; the jets blow out beneath the counter, one from each
    quarter, and four through the bottom."""
    up = HOLD + 1
    if steam:
        outlets = drive(ship, "steam_engine_medium", MID - 1, up, 34) + drive(ship, "steam_engine_medium", MID - 1, up, 40)
        store(ship, "steam", 18, up, 33)
        store(ship, "steam", 18, up, 39)
    else:
        outlets = drive(ship, "turbine_engine_large", MID, up, 36)
        store(ship, "turbine", 20, up, 35)
    door(ship, MID, up, ENGINES, "south", "mangrove")
    door(ship, MID, LOWER + 1, ENGINES, "south", "mangrove")
    door(ship, MID, LOWER + 1, BERTHS, "south", "mangrove")
    flight(ship, 22, up, 42, "south", 4, wide=2, under="soffit")
    climb = {(x, y, z) for x in (21, 22) for z in range(41, 46) for y in range(max(up, z - 39), LOWER + 3)}    # no pipe over the stair
    last = max(z for x, y, z in hull.body.skin if (x, y) == (MID, 3))
    aft = [(x, 3, last, "south") for x in ((13, 15, 19, 21) if steam else (14, 17, 20))] + [(9, 4, 42, "west"), (25, 4, 42, "east")]
    lift = [(x, 0, z, "down") for x in both(13) for z in (19, 39)]
    ways = {(x, y, z) for x in range(9, 26) for y in (3, 4, 7, 8) for z in range(ENGINES + 1, 47)}
    era = "steam" if steam else "turbine"
    how = dict(through=("deepslate_tiles", "chalk", "red_concrete"), inside=hull.body.room, dear=ways, avoid=climb)
    laid = plumb(ship, era, outlets, aft, **how)
    plumb(ship, era, outlets + sorted(laid), lift, **how)
    for x, y, z in [(x, up, last - 1) for x in range(13, 22)] + [(x, 4, z) for x in both(10) for z in (41, 43)]:
        if ship.at(x, y, z) is None:                          # the hull is built in round the pipes where they pass out through it
            ship.set(x, y, z, "red_concrete")
    rails(ship, [(x, 33) for x in range(12, 23)] + [(x, z) for x in both(11) for z in range(34, 45)] + [(x, 44) for x in range(12, 21)], LOWER + 1)
    beams(ship, hull, (34, 38, 42, 46))
    for x in both(10):
        for z in (34, 38, 42):
            ship.put(x, DECK - 2, z, "oak_stairs", facing="west" if x < MID else "east", half="top")
    for x in both(13):
        for z in (34, 38, 42, 46):
            ship.put(x, DECK - 2, z, "lamp", hanging="true")
    for x in both(10):                                        # below the gallery: frames along the hull's sides, and lamps
        for z in (34, 38):
            for y in range(up, LOWER):
                ship.set(x, y, z, "stripped_oak_wood")
    for x in both(11):
        ship.put(x, LOWER - 1, 36, "lamp", hanging="true")
    for x in both(14):
        ship.put(x, LOWER - 1, 32, "lamp", hanging="true")
    mats(ship, hull, range(ENGINES + 1, L), "gray_carpet")
    tools = ("barrel", "crafting_table", "smithing_table", "anvil", "grindstone", "stonecutter", "blast_furnace", "furnace")
    for x, name in enumerate(tools, 12):
        ship.put(x, LOWER + 1, 46, name, **({} if name.endswith("_table") else {"facing": "north"}))
        ship.set(x, LOWER + 2, 47, "spruce_planks")           # a board behind the bench, and two gauges over it
    for x in (15, 16):
        ship.put(x, LOWER + 3, 46, "panel", facing="north")


def berths(ship, hull):
    """The crew's berths: eight bunks, one over another, a table between them, a red banner on either side of the door, and in the bow a case of
    books built round two sea chests, with a port over each."""
    up = LOWER + 1
    for x in both(12):
        for z in (13, 15):
            bunk(ship, x, up, z, "north", "red")
            for a in (z, z - 1):
                ship.put(x, up + 1, a, "spruce_slab", type="top")
            bunk(ship, x, up + 2, z, "north", "red")
    beams(ship, hull, (11, 14))
    for x in both(12):                                      # the beam rests on a bracket there, which leaves room over the upper bunk's pillow
        ship.set(x, DECK - 1, 14, "oak_stairs", facing="west" if x < MID else "east", half="top")
    for z in (12, 13):
        ship.put(MID, up, z, "dark_oak_slab", type="top")
        for x in both(MID - 1):
            ship.put(x, up, z, "spruce_stairs", facing="west" if x < MID else "east")
    ship.put(MID, up + 1, 12, "candle", candles=3, lit="true")
    ship.put(MID, DECK - 1, 13, "lamp", hanging="true")
    for x in both(15):
        ship.put(x, up + 2, BERTHS - 1, "red_wall_banner", facing="north")
    for x in both(16):
        ship.put(x, up, 9, "chest", facing="south")
    for y in (up, up + 1):
        furnish(ship, y, {(x, 9): "bookshelf" for x in (15, 17, 19)})
    furnish(ship, up + 2, {(x, 9): "bookshelf" for x in range(15, 20)})
    for x in both(16):
        ship.set(x, up + 1, 8, "porthole")
    for x in both(14):
        ship.put(x, DECK - 2, 11, "lamp", hanging="true")
    for z in (10, 11, 14, 15):
        ship.put(MID, up, z, "red_carpet")
    for x in both(15):
        for y in (up, up + 1):
            ship.put(x, y, 10, "barrel", facing="south")


def beams(ship, hull, rows, posts=False):
    """Deck beams under the main deck, from side to side, on posts along the hull's sides where `posts` asks for them."""
    for z in rows:
        first = inside(hull, DECK - 1, z)
        for x in range(first, W - first):
            if ship.at(x, DECK - 1, z) is None:
                ship.put(x, DECK - 1, z, "stripped_oak_wood", axis="x")
        for x in both(inside(hull, LOWER + 1, z)) if posts else ():
            for y in range(LOWER + 1, DECK - 1):
                ship.put(x, y, z, "stripped_oak_wood")


def stores(ship, hull):
    """The stores round the stairwell: barrels to port, blankets and hay to starboard, more of both along the forward wall, a folding table
    between them, and clear floor further aft for the crew's own chests."""
    up = LOWER + 1
    beams(ship, hull, (17, 20, 23, 30), posts=True)
    for z in (18, 19, 21, 22):
        for y in (up, up + 1):
            ship.put(10, y, z, "barrel", facing="east")
            ship.put(24, y, z, "red_wool" if (y + z) % 2 else "white_wool")
        ship.put(10, up + 2, z, "spruce_slab")
        ship.put(24, up + 2, z, "spruce_slab")
    for z in (21, 22):
        ship.put(23, up, z, "hay")
    for x in (16, 17, 18):
        ship.put(x, up, 20, "dark_oak_slab", type="top")
    furnish(ship, up, {(15, 20): "loom[facing=south]", (19, 20): "crafting_table"})
    furnish(ship, up + 1, {(16, 20): "red_carpet", (17, 20): "white_carpet", (18, 20): "candle[candles=3]"})
    for x, z in [(15, 24)] + [(x, 23) for x in range(15, 21)]:
        ship.put(x, up, z, "red_carpet")
    ship.put(20, up, 26, "hay")                               # under the stair
    ship.set(20, up + 1, 26, "spruce_planks")
    for y, wool in ((up, "red_wool"), (up + 1, "white_wool")):
        ship.put(20, y, 27, "barrel", facing="west")
        ship.put(20, y, 28, wool)
    for x in (12, 13, 14, 20, 21, 22):
        ship.put(x, up, 17, "barrel", facing="south")
        ship.put(x, up + 1, 17, "white_wool" if x % 2 else "red_wool")
    for x in both(13):
        ship.put(x, DECK - 1, 18, "lamp", hanging="true")
        ship.put(x, DECK - 1, 26, "lamp", hanging="true")
        ship.put(x, up, 30, "barrel", facing="north")
        ship.put(x + 1 if x < MID else x - 1, up, 30, "barrel", facing="north")
        ship.put(x, up + 1, 30, "barrel", facing="north")


# ---- on deck -------------------------------------------------------------------------------------------------------------

def wireless_room(ship):
    """The wireless set to port, the captain's bunk to starboard, and the chart on its table between them."""
    up = DECK + 1
    for x in (16, 17, 18):
        for z in (17, 18):
            ship.put(x, up, z, "dark_oak_slab", type="top")
    furnish(ship, up + 1, {(16, 17): "white_carpet", (17, 17): "white_carpet", (18, 18): "candle[candles=3]"})
    furnish(ship, up, {(13, 16): "jukebox", (13, 17): "note_block[instrument=bass,note=0,powered=false]", (14, 17): "seat[facing=west]",
                       (13, 18): "barrel[facing=east]", (14, 15): "bookshelf", (20, 15): "bookshelf", (14, 20): "lectern[facing=north]",
                       (20, 20): "barrel[facing=north]"})
    furnish(ship, up + 1, {(14, 15): "bookshelf", (20, 15): "bookshelf", (13, 18): "candle[candles=2]", (13, 16): "panel[facing=east]",
                           (13, 17): "panel[facing=east]"})
    bunk(ship, 21, up, 17, "north", "red")
    ship.put(21, up, 18, "chest", facing="west")
    for x in both(15):
        ship.put(x, UPPER - 1, 18, "lamp", hanging="true")


def bridge_room(ship):
    """The helm behind the forward windows, with a seat for the lookout; at the after wall the flag locker, and a bench for the watch below."""
    up = UPPER + 1
    bridge(ship, MID, up, 15, telegraph=1, panel=(16, up, 14), chart=(14, up, 16))
    furnish(ship, up, {(20, 16): "seat[facing=north]", (14, 20): "bookshelf", (20, 20): "barrel[facing=north]", (15, 21): "barrel[facing=north]",
                       (16, 21): "barrel[facing=north]", (18, 21): "spruce_stairs[facing=south]", (19, 21): "spruce_stairs[facing=south]"})
    furnish(ship, up + 1, {(15, 21): "red_wool", (16, 21): "white_wool"})
    for z in range(16, 22):
        ship.put(MID, up, z, "red_carpet")
    for x in both(15):
        ship.put(x, UPPER + 3, 18, "lamp", hanging="true")


def mess(ship, steam):
    """Benches under the windows, the galley's range built into its chimney, and a long table; in the steam twin the forward engine's uptake,
    with a stove and a sight glass in it, stands in place of the table."""
    up = DECK + 1
    for x in both(13):
        s = 1 if x < MID else -1
        for z in range(37, 41):
            ship.put(x, up, z, "spruce_stairs", facing="west" if x < MID else "east")
            ship.put(x + s, up, z, "dark_oak_slab", type="top")
        for z in (38, 40):
            ship.put(x + s, up + 1, z, "candle", candles=2, lit="true")
        ship.put(x + 2 * s, UPPER - 1, 39, "lamp", hanging="true")
    for z in (36, 42) if steam else (42,):
        funnel(ship, MID, 9 if steam else up, UPPER, z, wall="bricks", band="bricks", lip=False)
        stack(ship, z)
    for x, what in ((16, "furnace"), (17, "smoker"), (18, "furnace")):
        ship.set(x, up, 41, what, facing="north")
    if steam:
        ship.set(MID, up, 35, "blast_furnace", facing="north")
        ship.set(MID, up + 1, 35, "porthole")
    else:
        for x in (16, 17, 18):
            for z in (36, 37):
                ship.put(x, up, z, "dark_oak_slab", type="top")
        for x in (16, 18):
            ship.put(x, up, 35, "spruce_stairs", facing="north")
            ship.put(x, up, 38, "spruce_stairs", facing="south")
        ship.put(MID, up + 1, 36, "candle", candles=4, lit="true")
        ship.put(MID, UPPER - 1, 36, "lamp", hanging="true")
    furnish(ship, up, {(13, 41): "crafting_table", (21, 41): "barrel[facing=west]"})
    for x, side in ((13, "east"), (21, "west")):
        ship.put(x, up, 42, "barrel", facing=side)
        ship.put(x, up, 43, "barrel", facing="up")
        ship.put(x + 1 if x < MID else x - 1, up, 43, "barrel", facing="north")


def stack(ship, z):
    """A tug's funnel on the garden deck: red with a white band, under a black mouth that flares."""
    funnel(ship, MID, UPPER + 1, 22, z, wall="red_concrete", band="red_concrete", collar="white_concrete", lip=False)
    for x, zz in plan_box(MID - 1, MID + 1, z - 1, z + 1) - {(MID, z)}:
        ship.set(x, 20, zz, "white_concrete")
        ship.set(x, 22, zz, "deepslate_tiles")
        ship.set(x, 23, zz, "deepslate_tile_slab")
    for x, zz in plan_box(MID - 2, MID + 2, z - 2, z + 2, 1) - plan_box(MID - 1, MID + 1, z - 1, z + 1):
        side = ("west" if x > MID else "east") if abs(x - MID) == 2 else "north" if zz > z else "south"
        ship.set(x, 22, zz, "deepslate_tile_stairs", facing=side, half="top")


def physic_garden(ship, steam):
    """The apothecary's garden over the mess: two long beds in the sun, a potting bench beside the tower, a pair of lamps at the head of the
    path, and a flowering bush in the middle, where the twin has her forward funnel."""
    up = UPPER + 1
    herbs = ("poppy", "oxeye_daisy", "azure_bluet", "red_tulip", "lily_of_the_valley")
    for x in (13, 20):
        bed = plan_box(x, x + 1, 33, 42)
        outer = 13 if x == 13 else 21
        garden(ship, bed, up, rim="spruce_trapdoor", blooms=[(outer, z, herbs[z // 3 % 5]) for z in range(33, 43, 3)])
    if not steam:
        plot = plan_box(16, 18, 35, 37) - {(MID, 36)}
        wild = ("flowering_azalea", "azure_bluet", "poppy")
        garden(ship, plot, up, soil="moss_block", rim=None, blooms=[(x, z, wild[(x + z) % 3]) for x, z in sorted(plot)])
        for y in (up, up + 1):
            ship.put(MID, y, 36, "dark_oak_fence")
        for x, z in plan_box(16, 18, 35, 37):
            if (x, up + 2, z) not in ship.cells:
                ship.put(x, up + 2, z, "flowering_azalea_leaves" if (x + z) % 2 else "azalea_leaves")
        ship.put(MID, up + 3, 36, "azalea_leaves")
    furnish(ship, up, {(12, 31): "composter", (13, 31): "crafting_table", (21, 31): "spruce_slab[type=top]",
                       (22, 31): "barrel[facing=up]"})
    for x in both(12):
        ship.put(x, up, 30, "barrel", facing="up")
    for x in both(15):
        ship.put(x, up, 32, "hull_lantern")
    ship.put(21, up + 1, 31, "flower_pot")
    for x in (16, 17, 18):
        ship.put(x, up, 40, "spruce_stairs", facing="south")


def working_deck(ship):
    """The open deck at the stern: two stairs up to the garden with lockers built into them, a lamp on a bracket beside each, the windlass at the
    transom, and the gantry with a pod on its hook, just swung in over the stern."""
    up = DECK + 1
    for x in (12, 21):
        flight(ship, x, up, 48, "north", 4, wide=2, under="white_concrete")
    for x, side in ((11, "west"), (23, "east")):
        for k in range(4):
            ship.put(x, up + k, 48 - k, "spruce_trapdoor", facing=side, half="bottom", open="true")
    for x, side in ((13, "east"), (21, "west")):
        for y, z in ((up, 45), (up + 1, 45), (up, 46), (up + 1, 46)):
            ship.set(x, y, z, "barrel", facing=side)
        ship.set(x, up, 47, "crafting_table" if x == 13 else "smithing_table")
    for x in both(14):
        ship.put(x, UPPER, 45, "spruce_fence")
        ship.put(x, UPPER - 1, 45, "lamp", hanging="true")
    gantry(ship)
    ship.put(MID, up, 49, "stripped_oak_log", axis="x")
    for x in both(16):
        ship.put(x, up, 49, "grindstone", facing="north")


def gantry(ship):
    """The gantry: two white legs on the transom that lean out over the stern, a red beam between their heads, and a pod on its hook."""
    for x in both(13):
        for y, z in ((14, 50), (15, 50), (16, 51), (17, 51), (18, 51), (19, 51)):
            ship.set(x, y, z, "smooth_quartz")
        ship.set(x, 15, 51, "smooth_quartz_stairs", facing="north", half="top")
        ship.set(x, 16, 50, "smooth_quartz_stairs", facing="south")
        ship.set(x + 1 if x < MID else x - 1, 19, 51, "smooth_quartz_stairs", facing="west" if x < MID else "east", half="top")
    for x in range(13, 22):
        ship.set(x, 20, 51, "brass" if x == MID else "red_concrete")
    for y in (18, 19):
        ship.put(MID, y, 51, "chain")
    ship.put(MID, 21, 51, "pennant", facing="south")
    pod(ship, MID, 16, 51)


def pod(ship, x, y, z):
    """A rescued pod, three across and round at its edges: white with a red band and a window in each side."""
    for a, c in plan_box(-1, 1, -1, 1):
        toward = "west" if a > 0 else "east" if a < 0 else "north" if c > 0 else "south"
        for b, half in ((1, "bottom"), (-1, "top")):
            if a or c:
                ship.set(x + a, y + b, z + c, "smooth_quartz_stairs", facing=toward, half=half)
            else:
                ship.set(x, y + b, z, "white_concrete")
        ship.set(x + a, y, z + c, "porthole" if abs(a) + abs(c) == 1 else "red_concrete")
    ship.remove(x, y, z)


def foredeck(ship):
    """The forecastle, three steps up, with the clamp on it; the ship's bell and two benches wait at the door behind it. At the stem the
    automaton holds out its arms between two ports, lit from the locker under the deck, whose door is beside the steps."""
    flight(ship, 16, DECK + 1, 11, "north", 3, wide=3, under="spruce_planks")
    ship.set(MID, FORECASTLE, 4, "spruce_planks")
    ship.put(MID, FORECASTLE + 1, 7, "clamp")
    ship.put(MID, 14, 2, "figurehead", design="automaton")
    for x in both(15):
        ship.set(x, 13, 6, "porthole")
    door(ship, 15, DECK + 1, 8, "north", "mangrove")
    furnish(ship, DECK + 1, {(18, 7): "barrel[facing=up]", (19, 7): "hay"})
    ship.put(18, DECK + 2, 7, "lamp", hanging="true")
    ship.put(MID, DECK + 3, 12, "bell", facing="north")
    for x in (14, 15, 19, 20):
        ship.put(x, DECK + 1, 12, "spruce_stairs", facing="south")


def side_decks(ship):
    """A bench on each side in the lee of the tower, between two barrels."""
    for x in both(12):
        for z in (25, 26, 27):
            ship.put(x, DECK + 1, z, "spruce_stairs", facing="east" if x < MID else "west")
        for z in (24, 28):
            ship.put(x, DECK + 1, z, "barrel", facing="up")


def nets(ship):
    """Rope nets on dark boards let into the ring's white parts, two on each side, one across the bow and one across the stern, and below them
    a grab-rope of chain that runs along each side and each end from one red corner to the next."""
    drop = (2, 3, 3, 3, 3, 3, 3, 3, 2)
    for k, depth in enumerate(drop):
        for y in range(9, 9 - depth, -1):
            for z in (12 + k, 32 + k):
                for x, out, side in ((1, 0, "west"), (W - 2, W - 1, "east")):
                    ship.set(x, y, z, "dark_oak_planks")
                    ship.put(out, y, z, "net", facing=side)
            for z, out, side in ((1, 0, "north"), (L - 2, L - 1, "south")):
                ship.set(13 + k, y, z, "dark_oak_planks")
                ship.put(13 + k, y, out, "net", facing=side)
    for z in range(11, L - 11):
        for x in both(1):
            ship.put(x, 6, z, "chain", axis="z")
    for x in range(11, W - 11):
        for z in (1, L - 2):
            ship.put(x, 6, z, "chain", axis="x")


def necklace(ship, ring):
    """Brass lamps on the crest of the ring, one on each side of every white part, so that it shows as a ring of lights by night."""
    crest = {(x, z) for x, y, z in ring.skin if y == 11}
    for z in (10, 22, 30, 42):
        for x in both(min(x for x, zz in crest if zz == z)):
            ship.put(x, 12, z, "hull_lantern")
    for x in both(9):
        for z in (min(z for xx, z in crest if xx == x), max(z for xx, z in crest if xx == x)):
            ship.put(x, 12, z, "hull_lantern")


def gangways(ship):
    """A gangway over the ring on each side, with a rope ladder down from its end."""
    for x in range(1, 9):
        for q in both(x):
            for z in (34, 35, 36):
                ship.set(q, DECK, z, "spruce_planks" if z == 35 else "white_concrete")
                if z != 35:
                    ship.set(q, DECK + 1, z, "railing")
    for q in both(9):
        ship.set(q, DECK, 35, "spruce_planks")
        ship.remove(q, DECK + 1, 35)
    for y in range(0, DECK + 1):
        ship.set(0, y, 35, "ladder", facing="west")
        ship.set(W - 1, y, 35, "ladder", facing="east")


def lights(ship):
    """Red to port and green to starboard on the wings of the bridge, two searchlights over the bow and two over the stern, and a pair of
    lamps each under the gantry's beam and at the fore end of the arcades."""
    up = UPPER + 1
    for x, name in ((9, "red_light"), (25, "green_light")):
        ship.set(x, up, 18, name)
    for x in both(9):
        ship.set(x, up, 17, "searchlight", facing="north")
    for x in both(14):
        ship.set(x, up, BAY, "searchlight", facing="south")
    for port, y, z in ((15, 19, 51), (11, 14, 29)):
        for x in both(port):
            ship.put(x, y, z, "lamp", hanging="true")
    ship.put(MID, DECK + 1, 51, "nameplate")
