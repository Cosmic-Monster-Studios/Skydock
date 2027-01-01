"""The Packet Freighter: a little tramp steamer of the sky, black over a white line and a red bottom, with two hooped gas tanks strapped
along her sides.

Under the raised forecastle deck lie the crew's berths, with the stair to the hold. The cargo deck amidships is level and clear: eight brass
plates mark where a full load of cargo pods stands, two glass hatches light the hold below, and two booms reach over it from the mast. Aft
of it rises the white bridge house: the mess on the level of the cargo deck, the wheelhouse on top of it and a lookout on the roof. Behind
the mess lies the engine room, two floors high, and the captain's cabin fills the round of the stern on both sides of the uptake. The deck
over them carries the funnel, the two lifeboats and the crew's garden.

The hold runs from the bow to the engine room, and every room can be reached under cover: a ladder climbs from the hold through the mess to
the wheelhouse, a stair from the engine room to its gallery between the mess and the cabin, and another ladder from the cabin to the garden.
One comes aboard over the tanks, amidships on either side."""
from shipkit import *

CX, MID = 10.5, 10                                          # the ship's middle, and her middle column
HOLD, BERTH, DECK, FOC, BRIDGE, ROOF = 1, 6, 7, 10, 11, 15  # the floors: hold, berths, cargo deck, forecastle deck, bridge deck, wheelhouse roof
FORE, HOUSE, CASING, CABIN, STERN = 9, 25, 30, 35, 37       # the bulkheads: forecastle, house front, engine room, cabin; the first row of the poop
HOOPS = (9, 15, 21, 27, 33)                                 # the rows of the tanks' hoops
LINE = 6                                                    # the height of the white line round her, just over the tanks
GANGWAY = 17                                                # the row where the crew comes aboard


class Coaster(Hull):
    """A steamer's hull in three tiers: a bottom turned in to the keel; over the white line the topsides, upright and a block wider; and from
    the deck line up the forecastle and the poop, which stand out a row further at both ends."""

    def _width(self, y, z):
        if not self.z0 <= z <= self.z1 or y < self.keel(z):
            return -1
        low = max(0, LINE - y)
        if z < 20:
            out = self.beam(z - (0 if y >= DECK + 2 else 1 if y >= LINE else 1.3 + low // 2 * 1.5))
        else:
            out = self.beam(z + (.4 if y >= DECK + 2 else 1.5 + low * .25))
        if y >= LINE or out < .3:
            return out
        t, p = (y - self.keel(z)) / max(.01, LINE - self.keel(z)), self.section(z)
        return max(.5, (out - 1) * (1 - (1 - t) ** p) ** (1 / p))


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 20 - x


def outboard(x):
    """The side a column lies on: port faces west, starboard east."""
    return "west" if x < MID else "east"


def inboard(x):
    """The other side, toward the ship's middle."""
    return OPPOSITE[outboard(x)]


def build(steam=False):
    ship = Ship("brig_freighter", "brig", (21, 23, 43), unlock="shop")
    hull = lay_hull(ship)
    bags = tanks(ship)
    decks(ship, hull)
    engine_room(ship, hull, bags)
    forecastle(ship, hull)
    hold(ship)
    house(ship)
    wheelhouse(ship)
    funnel_stack(ship)
    captains_cabin(ship)
    herb_garden(ship)
    derrick(ship)
    gangways(ship)
    lifeboats(ship)
    foredeck(ship)
    railings(ship, hull)
    lights_and_names(ship)
    cap_rail(ship, hull)
    gas(ship, [bag.room for bag in bags], 2.8)
    light(ship)
    return finish(ship)


def bulwark(z):
    """The height of the top of her side at a row: the forecastle, the sweep down to the waist and up again to the bridge, the open side
    deck and the poop."""
    for row, top in ((3, 13), (10, 12), (11, 11), (13, 10), (22, 9), (24, 10), (28, 11), (STERN, 9)):
        if z < row:
            return top
    return 12


def lay_hull(ship):
    """The hull: a bluff bow, a round counter stern, a keel and sternpost of dark oak, and brass portholes to the berths and the hold."""
    hull = Coaster(CX, 0, 43,
                   beam=curve((-3, -2), (-.6, -.5), (0, .9), (.6, 2), (1.5, 3.8), (3, 5.2), (5, 6.5), (7.5, 7.4), (10, 7.5),
                              (36, 7.5), (38.4, 7.1), (40.3, 6.2), (41.8, 4.8), (42.6, 3.4), (43, 2.4), (43.8, -.5), (45, -2)),
                   keel=curve((0, 6), (1, 4.2), (2, 2.6), (3.4, 1.5), (5.5, 1), (37.6, 1), (38.6, 1.9), (39.5, 3.6), (40.5, 5.3), (42, 6), (43, 6)),
                   sheer=bulwark, section=curve((0, 3), (6, 4), (12, 4.5), (36, 4.5), (38.4, 3), (43, 1.6)))

    def planking(x, y, z):
        if y < LINE:
            if x == MID:
                return "dark_oak"
            if y == HOLD and abs(x - MID) <= 2 and FORE - 3 < z < STERN - 1:
                return "spruce"
            return "dark_oak" if y == HOLD and z in HOOPS else "mangrove"
        if y == LINE:
            return "white"
        if z >= STERN and y > DECK + 1:
            return "white" if y < BRIDGE else "dark_oak_planks"
        if x == MID and z < 2:
            return "brass"
        return "white" if y > FOC and z <= FORE else "black+"
    hull.draw(ship, planking, ribs=0, smooth=True)
    for z in range(4, 41):                                    # flush with her bottom, so that the skids alone touch the ground
        ship.set(MID, 1, z, "stripped_dark_oak_log", axis="z")
    for y in range(1, LINE):
        ship.set(MID, y, 40, "stripped_dark_oak_log")
    for y in (2, 3, 4):
        ship.put(MID, y, 41, "rudder", facing="south")
    for z in (4, 6, 8):
        for x in both(hull.side(8, z)):
            ship.set(x, 8, z, "porthole")
    for z in (12, 24, 30):
        for x in both(3):
            ship.set(x, LINE, z, "porthole")
    return hull


def cap_rail(ship, hull):
    """A pale rail on the bulwarks from the stem to the bridge, which climbs with the sheer."""
    tops = hull.rim(0, HOUSE - 1)
    height = {z: y for (x, z), y in tops.items()}
    for (x, z), y in sorted(tops.items()):
        if (x, y + 1, z) in ship.cells or z == GANGWAY:
            continue
        if height.get(z - 1, y) > y:
            ship.put(x, y + 1, z, "birch_stairs", facing="north")
        elif height.get(z + 1, y) > y or z == HOUSE - 1:
            ship.put(x, y + 1, z, "birch_stairs", facing="south")
        else:
            ship.put(x, y + 1, z, "birch_slab")


def tanks(ship):
    """The two gas tanks that carry her, with rounded shoulders, brass hoops and a manhole in each end. At every hoop a knee and a strap up
    her side hold the tank to the hull; four skids bear her on the ground."""
    def ends(t):
        z = min(t, 1 - t) * 33
        return 1 if z >= 3 else math.sqrt(max(0, 1 - ((3.2 - z) / 3.2) ** 2.2))
    paint = hoops(HOOPS, "brass", lambda x, y, z: "red+" if HOOPS[0] < z < HOOPS[-1] and 1 < y < 5 else "mangrove")
    bags = [balloon(ship, cx, 3.5, 5, 38, 2.5, paint, profile=ends) for cx in (2.5, 18.5)]
    for x in both(1):
        for z in range(HOOPS[0], HOOPS[-1]):
            if z not in HOOPS:
                ship.set(x, 5, z, "mangrove_stairs", facing=inboard(x))
                ship.set(x, 1, z, "mangrove_stairs", facing=inboard(x), half="top")
    for x, behind in ((0, 1), (20, 19)):
        for z, inward in ((6, "south"), (36, "north")):
            ship.set(x, 4, z, "mangrove_stairs", facing=inward)
            ship.set(x, 2, z, "mangrove_stairs", facing=inward, half="top")
            ship.set(behind, 4, z, "mangrove_planks")
    for x in both(4):
        for z in range(HOOPS[0] + 1, 36):
            ship.set(x, 2, z, "mangrove_planks")            # the seam between tank and hull, shut from below
    for z in HOOPS:
        for x in both(2):
            ship.put(x, LINE, z, "oak_stairs", facing=inboard(x))
        for x in both(3):
            for y in range(LINE, LINE + 3):
                ship.set(x, y, z, "brass")
    for x in both(2):
        for z in (5, 37):
            ship.set(x, 3, z, "porthole")
        for z in (*range(13, 18), *range(25, 30)):
            ship.put(x, 0, z, "skid")
    return bags


def boards(plan):
    """A deck's paint: planks laid fore and aft, with a dark border."""
    edge = edge_cells(plan)
    return lambda x, y, z: "dark_oak_planks" if (x, z) in edge else "stripped_spruce_log[axis=z]"


def decks(ship, hull):
    """The floors. The hatches of canopy glass that light the hold lie level with the cargo deck; eight brass plates mark where a full load
    of pods may stand."""
    for y, where in ((BERTH, lambda z: z < FORE), (DECK, lambda z: z >= FORE), (FOC, lambda z: z <= FORE)):
        plan = {p for p in hull.level(y) if where(p[1])}
        lay(ship, plan, y, boards(plan))
    plan = {p for p in hull.level(BRIDGE) if p[1] >= STERN} | plan_box(3, 17, HOUSE, STERN) | plan_box(0, 20, HOUSE, HOUSE + 2)
    lay(ship, plan, BRIDGE, boards(plan))
    for z in (11, 18):
        lay(ship, plan_box(7, 13, z, z + 5), DECK, "dark_oak_planks", replace=True)
        lay(ship, plan_box(8, 12, z + 1, z + 4), DECK, "canopy", replace=True)
    for x in both(5):
        for z in (12, 14, 20, 22):
            ship.set(x, DECK, z, "brass")


def engine_room(ship, hull, bags):
    """The engine room under the bridge house, open two floors high. A stair leads down from the gallery along the fore bulkhead, and under
    it a door opens to the hold."""
    up = HOLD + 1
    hull.bulkhead(ship, CASING, up, DECK - 1, "spruce_planks")
    for x in (5, 9, 11, 15):
        for y in range(up, DECK):
            ship.set(x, y, CASING, "spruce_log")
    lay(ship, plan_box(5, 15, CASING, CASING), DECK, "dark_oak_planks", replace=True)
    lay(ship, plan_box(6, 8, CABIN + 1, CABIN + 1), DECK, "dark_oak_planks", replace=True)
    door(ship, MID, up, CASING, "south", "dark_oak")
    for x in (7, 13):
        ship.set(x, up + 2, CASING, "porthole")
    ship.clear((6, DECK, CASING + 1), (11, DECK, CABIN))
    outlets = drive(ship, "steam_engine_medium", MID - 1, up, 33)
    store(ship, "steam", 14, up, 34, "west")
    flight(ship, 7, up, 31, "east", 6, "dark_oak_stairs", under="soffit")
    rails(ship, [(12, z) for z in range(32, CABIN)], DECK + 1)
    for x in (11, 12):
        ship.put(x, up, 31, "stabiliser")
    for y, z in ((2, 32), (2, 33), (3, 33), (2, 34), (3, 34)):
        ship.put(15, y, z, "coal_block")
    ship.put(14, up, 31, "smithing_table")
    ship.put(15, up, 31, "barrel", facing="south")
    ship.put(13, DECK + 1, CABIN - 1, "barrel", facing="north")
    ship.put(13, DECK + 2, CABIN - 1, "panel", facing="north")
    # the steam pipes: aft round the engine, through the hull and along both tanks
    ways = {p for p in hull.body.room if p[2] >= STERN and 6 < p[0] < 14 and 2 < p[1] < 6}
    ways |= {(5, y, z) for y in (2, 3) for z in (35, 36)} | {(13, 3, 36), (13, 4, 36)} | {(x, 4, 35) for x in (13, 14, 15)}
    for bag in bags:
        ways |= {p for p in bag.room if p[2] < STERN - 1}
    corners = {(x, y, z) for x in range(6) for y in range(6) for z in (35, 36) if y < 3 or x < 5 and z == 36}
    plumb(ship, "steam", outlets, [(x, 1, z, "down") for x in both(2) for z in (12, 30)] + [(x, 3, 39, "south") for x in both(8)],
          through=("mangrove", "red+"), inside=ways, avoid=corners)
    for x in (5, 14):
        ship.put(x, DECK - 1, 32, "lamp", hanging="true")
    ship.put(MID, DECK - 1, 38, "lamp", hanging="true")
    for x in both(1):
        for z in (13, 29):
            ship.put(x, up, z, "hull_lantern")


def forecastle(ship, hull):
    """The crew's berths under the forecastle deck, a step down from the cargo deck: four bunks under stowage nets, their lockers, a table on a
    red rug, and to starboard, behind a rail, the stair to the hold."""
    for y in (DECK + 1, DECK + 2):
        lay(ship, {(x, FORE) for x in range(4, 17)}, y, "white")
    flight(ship, 14, HOLD + 1, FORE, "north", 5, "dark_oak_stairs", under="soffit")
    for x in both(8):
        door(ship, x, DECK + 1, FORE, "north", "dark_oak")
        ship.put(x, BERTH + 1, FORE - 1, "dark_oak_slab")
    for x, toward in ((6, "west"), (14, "east")):
        flight(ship, x, DECK + 1, FORE + 1, toward, 3, "birch_stairs", under="soffit")
    up = BERTH + 1
    for x, z in ((4, 8), (5, 6), (8, 4), (12, 4)):
        bunk(ship, x, up, z, "north", "red")
    for x, z, facing in ((6, 4, "south"), (7, 3, "south"), (MID, 3, "south"), (13, 3, "south"), (14, 4, "west"), (15, 5, "west"), (15, 6, "west"),
                         (15, 7, "west"), (15, 8, "west")):
        ship.put(x, up, z, "barrel", facing=facing)
    for z in (7, 8):
        ship.put(15, up + 1, z, "barrel", facing="west")
    for z in (6, 7, 8):
        ship.put(13, up, z, "railing")
    for x in (9, 10, 11):
        ship.put(x, up, 8, "spruce_stairs", facing="south")
    for z in (5, 6):
        ship.put(MID, up, z, "dark_oak_slab", type="top")
        ship.put(9, up, z, "spruce_stairs", facing="west")
        ship.put(11, up, z, "spruce_stairs", facing="east")
    ship.put(MID, up + 1, 6, "candle", candles=2, lit="true")
    for x, z in {(x, 7) for x in range(6, 13)} | {(x, z) for x in (7, 8, 12) for z in (5, 6)}:
        ship.put(x, up, z, "red_carpet")
    ship.put(MID, up + 1, 3, "lamp")
    for x, z, facing in ((4, 7, "east"), (4, 8, "east"), (5, 5, "east"), (5, 6, "east"), (8, 3, "south"), (12, 3, "south")):
        ship.put(x, FOC - 1, z, "net", facing=facing)
    for x in both(6):
        ship.put(x, FOC - 1, 6, "lamp", hanging="true")


def hold(ship):
    """The hold in three bays between its frames: the cargo forward, under nets; the middle left clear on both sides for the players' own
    chests; the carpenter's bench aft, by the door to the engine room. Before them, in the peak, lies the bosun's store with the mooring chain."""
    up = HOLD + 1
    for z in (11, 17, 23):
        for x in both(5):
            for y in range(up, DECK - 1):
                ship.put(x, y, z, "spruce_log")
        for x in range(5, 16):
            ship.put(x, DECK - 1, z, "spruce_log", axis="x")
        for x in both(8):
            ship.put(x, DECK - 2, z, "lamp", hanging="true")
    for x in both(5):
        for z in (12, 13, 15, 16):
            for y in (up, up + 1):
                ship.put(x, y, z, "barrel", facing=inboard(x))
        ship.put(x, up, 14, "hay", axis="x")
        for z in range(12, 17):
            for y in range(up + (1 if z == 14 else 2), DECK - 1):
                ship.put(x, y, z, "net", facing=inboard(x))
    for z in (25, 26, 28, 29):
        ship.put(5, up, z, "barrel", facing="east")
    for z in (25, 28, 29):
        ship.put(5, up + 1, z, "barrel", facing="east")
    for z, what in ((25, "crafting_table"), (26, "stonecutter"), (27, "grindstone"), (28, "barrel"), (29, "barrel")):
        ship.put(15, up, z, what, **({} if what == "crafting_table" else {"facing": "west"}))
    for x, y, z, what in ((9, up, 13, "barrel[facing=south]"), (MID, up, 13, "hay_block[axis=z]"), (11, up, 13, "barrel[facing=up]"),
                          (9, up, 14, "hay_block"), (MID, up, 14, "barrel[facing=up]"), (11, up, 14, "barrel[facing=south]"),
                          (MID, up + 1, 13, "barrel[facing=south]"), (11, up + 1, 14, "hay_block[axis=x]")):
        ship.put(x, y, z, what)
    ship.put(MID, DECK - 1, CASING - 1, "lamp", hanging="true")
    for x in (9, 11):
        for y in (3, 4, 5):
            ship.put(x, y, 5, "chain")
        ship.put(x, up, 5, "chain", axis="x")
        ship.put(x, up, 6, "chain", axis="z")
    ship.put(MID, up, 5, "chain", axis="x")
    ship.put(MID, DECK - 2, 7, "lamp", hanging="true")
    for y, z, what in ((up, 8, "white_wool"), (up + 1, 8, "white_wool"), (up, 9, "loom[facing=east]"), (up, 10, "barrel[facing=east]")):
        ship.put(6, y, z, what)


def house(ship):
    """The bridge house. Forward the mess, with a door to the cargo deck and one to the port side deck: the galley along its after wall, a table
    for four, a settle in the corner and a jukebox by the ladder, which leads from the hold through the mess to the wheelhouse. Behind it the
    casing over the engine room, with a gallery along its side. Each side deck ends in a bench."""
    up = DECK + 1
    cabin(ship, 5, 15, HOUSE, STERN, up, BRIDGE - 1, "white", window="glass_pane", sill=1, every=2, first=2)
    for x in both(5):                                       # the window the cabin's wall would meet lies a row further aft
        ship.set(x, up + 1, CABIN, "white")
        ship.set(x, up + 1, CABIN + 1, "glass_pane")
    for z in (CASING, CABIN):
        for y in range(up, BRIDGE):
            lay(ship, {(x, z) for x in range(6, 15)}, y, "birch_planks")
        door(ship, 14, up, z, "south", "dark_oak")
    door(ship, MID, up, HOUSE, "south", "dark_oak")
    door(ship, 5, up, 28, "west", "dark_oak")
    door(ship, 15, up, 34, "west", "dark_oak")
    for x, toward in ((7, "west"), (13, "east")):
        flight(ship, x, up, HOUSE - 1, toward, 4, "birch_stairs", under="soffit")
    for z in (26, 27):
        ship.put(7, up, z, "dark_oak_slab", type="top")
        ship.put(6, up, z, "spruce_stairs", facing="west")
        ship.put(8, up, z, "spruce_stairs", facing="east")
    ship.put(7, up + 1, 26, "candle", candles=3, lit="true")
    ship.put(7, up + 1, 27, "cake")
    for x, z, toward in ((12, 26, "north"), (13, 26, "north"), (14, 26, "north"), (14, 27, "east")):
        ship.put(x, up, z, "spruce_stairs", facing=toward)
    ship.put(13, up, 27, "dark_oak_slab", type="top")
    ship.put(13, up + 1, 27, "candle", candles=2, lit="true")
    for x, what in ((6, "barrel"), (7, "smoker"), (8, "furnace"), (9, "crafting_table"), (10, "barrel"), (11, "barrel")):
        ship.put(x, up, 29, what, **({} if what == "crafting_table" else {"facing": "north"}))
    for x in (6, 9, 10, 11):
        ship.put(x, up + 2, 29, "barrel", facing="north")
    ship.put(13, up, 29, "jukebox")
    for x, z in {(x, 28) for x in range(6, 15)} | {(x, z) for x in (9, 10, 11) for z in (26, 27)}:
        ship.put(x, up, z, "red_carpet")
    ladder(ship, 12, HOLD + 1, BRIDGE, 29, "north")
    ship.put(MID, BRIDGE - 1, 27, "lamp", hanging="true")
    for x in both(4):
        ship.put(x, up, STERN - 1, "spruce_stairs", facing="south")


def wheelhouse(ship):
    """The wheelhouse on the bridge deck, with a lookout on its roof: the helm at the front windows, which reach down to the deck so that the
    pilot sees the fore half of the cargo deck and both gangways, the lookout's chair to port of it, the log book to starboard, the charts
    behind."""
    up = BRIDGE + 1
    cabin(ship, 6, 14, HOUSE + 1, CASING, up, ROOF - 1, "white", window="glass_pane", sill=1, tall=2, every=1, first=1)
    for x in range(7, 14):
        ship.set(x, up, HOUSE + 1, "minecraft:glass")       # whole blocks: the instrument panel hangs on one
    lay(ship, plan_box(6, 14, HOUSE + 1, CASING), ROOF, "birch_planks")
    lay(ship, plan_box(5, 15, HOUSE, CASING + 1), ROOF, "dark_oak_slab", type="bottom")
    bridge(ship, MID, up, 27, telegraph=1, panel=(9, up, 27), chart=(8, up, 29, "north"))
    ship.put(7, up, 27, "seat", facing="north")
    ship.put(7, up, 29, "barrel", facing="north")
    ship.put(13, up, 27, "lectern", facing="south")
    ship.put(13, up, 29, "barrel", facing="north")
    door(ship, MID, up, CASING, "north", "dark_oak")
    for x in both(6):
        door(ship, x, up, 28, outboard(x), "dark_oak")
    ship.put(MID, ROOF - 1, 28, "lamp", hanging="true")
    ladder(ship, 7, up, ROOF, CASING + 1, "south")
    rails(ship, [p for p in edge_cells(plan_box(6, 14, HOUSE + 1, CASING)) if p != (7, CASING)], ROOF + 1)


def captains_cabin(ship):
    """The captain's cabin in the round of the stern, on both sides of the uptake: two bunks in a warm alcove to port, the books along the way
    in to starboard, a stove set in the brick between them, the desk under the stern windows, and a ladder to the poop."""
    up = DECK + 1
    ship.clear((6, up, STERN), (14, BRIDGE - 1, STERN))
    for y in range(up, BRIDGE):
        for x, z in ((9, STERN), (MID, STERN), (11, STERN), (9, STERN - 1), (11, STERN - 1)):
            ship.set(x, y, z, "bricks")
    ship.set(MID, up, STERN, "furnace", facing="south")
    ship.put(MID, up + 1, STERN + 1, "panel", facing="south")
    for y in (up + 1, up + 2):
        for x, z in [(x, 42) for x in (8, 10, 12)] + [(x, 41) for x in both(6)] + [(x, 38) for x in both(4)]:
            ship.set(x, y, z, "canopy")
    for x, z in [(x, 41) for x in both(8)] + [(x, 40) for x in both(6)]:
        ship.remove(x, up + 1, z)                           # a deep sill before each window, where the poop stands out over the side
    for x in (6, 7):
        bunk(ship, x, up, STERN, "north", "blue")
    for y in (up, up + 1):
        ship.put(8, y, CABIN + 1, "bookshelf")
        for z in (CABIN + 1, STERN):
            ship.put(12, y, z, "bookshelf")
    ship.put(8, up, 40, "barrel", facing="north")
    ship.put(12, up, 40, "barrel", facing="north")
    for x in (9, 10, 11):
        ship.put(x, up, 40, "dark_oak_slab", type="top")
    ship.put(9, up + 1, 40, "candle", candles=2, lit="true")
    ship.put(MID, up, 39, "seat", facing="south")
    ship.put(14, up, 39, "chest", facing="west")
    ship.put(5, up, 38, "spruce_stairs", facing="west")
    ship.put(6, up, 39, "spruce_stairs", facing="west")
    for x, z in {(x, 38) for x in range(7, 14)} | {(x, 39) for x in range(7, 14) if x != MID}:
        ship.put(x, up, z, "blue_carpet")
    ladder(ship, 15, up, BRIDGE, 38, "south")
    ship.put(MID, BRIDGE - 1, 40, "lamp", hanging="true")


def funnel_stack(ship):
    """The funnel: buff, with a black top and a red band that bears a white mark on every side, eight-sided, round the uptake that rises
    through the casing. A steam pipe runs up its fore side."""
    x0, z0 = MID, 35
    for y in range(DECK + 1, BRIDGE + 1):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if dx or dz:
                    ship.set(x0 + dx, y, z0 + dz, "black" if y < BRIDGE else "dark_oak_planks")
    for y in range(BRIDGE + 1, 20):
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                if max(abs(dx), abs(dz)) == 2 and abs(dx) + abs(dz) <= 3:
                    band = "red" if dx and dz else "white"
                    ship.set(x0 + dx, y, z0 + dz, "black" if y >= 18 else band if y in (15, 16) else "brass")
        ship.put(x0, y, z0 - 3, "conduit")
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            ship.set(x0 + dx, 18, z0 + dz, "black")
    for y in range(DECK + 1, 22):
        ship.cells.pop((x0, y, z0), None)


def herb_garden(ship):
    """The crew's greens on the poop, in a planter in the warm lee of the funnel, with benches and a barrel beside it."""
    up = BRIDGE + 1
    ship.put(MID, up, 38, "composter")
    garden(ship, plan_box(8, 12, 38, 40) - {(MID, 38)}, up, rim="spruce_trapdoor",
           blooms=[(8, 38, "allium"), (12, 38, "allium"), (8, 40, "poppy"), (12, 40, "poppy"), (9, 40, "oxeye_daisy"), (11, 40, "oxeye_daisy"),
                   (MID, 40, "cornflower")])
    ship.put(5, up, 38, "barrel", facing="up")
    for x in both(4):
        for z in (36, 37):
            ship.put(x, up, z, "spruce_stairs", facing=outboard(x))


def derrick(ship):
    """The mast at the break of the forecastle, with a lookout's tub, and two booms topped up over the cargo deck: each hangs from the
    crosstree by a chain, and its hook hangs over the hatch."""
    for y in range(HOLD + 1, 22):
        ship.set(MID, y, FORE, "stripped_birch_log")
    ship.put(MID, 22, FORE, "birch_fence")
    ship.put(MID, 23, FORE, "pennant", facing="south")
    for y in (12, 20):
        for x in range(8, 13):
            ship.set(x, y, FORE, "stripped_birch_log", axis="x")
    for x in both(8):
        for k in range(8):
            ship.put(x, 12 + k, FORE + 1 + k, "birch_stairs", facing="south")
            ship.put(x, 12 + k, FORE + 2 + k, "birch_stairs", facing="north", half="top")
            ship.put(x, 20, FORE + 1 + k, "chain", axis="z")
        ship.put(x, 20, FORE + 9, "birch_planks")
        for y in range(14, 19):
            ship.put(x, y, FORE + 9, "chain")
        ship.put(x, 13, FORE + 9, "lamp", hanging="true")
        ship.put(x, 19, FORE, "lamp", hanging="true")
    for x in range(9, 12):
        for z in range(FORE - 1, FORE + 2):
            if (x, z) != (MID, FORE):
                ship.put(x, 16, z, "birch_slab", type="top")
                inward = "east" if x < MID else "west" if x > MID else "south" if z < FORE else "north"
                ship.put(x, 17, z, "spruce_trapdoor", facing=inward, half="bottom", open="true")
    ladder(ship, MID, FOC + 1, 16, FORE - 1, "north")


def gangways(ship):
    """A light landing over each tank, with a step up to the deck and a step down to the boarding ramp at its outer edge. Beside the ramp a rope
    ladder hangs down the tank's side to the ground, and a lamp stands on each corner of the rail."""
    ends = GANGWAY - 1, GANGWAY + 2
    for z in range(ends[0], ends[1] + 1):
        for k in range(3):
            for x in both(k):
                ship.put(x, LINE, z, "dark_oak_slab", type="top")
                if z in ends:
                    ship.put(x, LINE + 1, z, "railing")
    for x, beyond, step in zip(both(0), both(-1), both(1)):
        ship.remove(x, LINE, GANGWAY)
        ship.set(x, LINE - 1, GANGWAY, "ramp", facing=outboard(x))
        ship.set(step, LINE, GANGWAY, "dark_oak_stairs", facing=inboard(x))
        ship.set(x, LINE, GANGWAY + 1, "dark_oak")
        ladder(ship, beyond, 0, LINE, GANGWAY + 1, outboard(x))
        for z in ends:
            ship.put(x, LINE - 1, z, "dark_oak_fence")
            ship.put(x, LINE + 2, z, "lantern")
    for x in both(2):
        ship.put(x, LINE + 1, GANGWAY, "dark_oak_stairs", facing=inboard(x))
    for x in both(3):
        ship.remove(x, DECK + 1, GANGWAY)


def lifeboats(ship):
    """A boat on each side of the funnel, birch over a red bottom, slung from its davits outboard of the rail."""
    up = BRIDGE + 1
    keel = {31: "mangrove_slab[type=top]", 32: "mangrove_stairs[facing=south,half=top]", 33: "mangrove_planks",
            34: "mangrove_stairs[facing=north,half=top]", 35: "mangrove_slab[type=top]"}
    for x, out, home, rail in ((1, 0, 2, 3), (19, 20, 18, 17)):
        for z, plank in keel.items():
            ship.put(x, up - 1, z, plank)
            ship.put(out, up, z, "birch_stairs", half="top", facing=inboard(x))
            ship.put(home, up, z, "birch_stairs", half="top", facing=outboard(x))
        for z, side in ((30, "south"), (36, "north")):
            ship.put(x, up, z, "birch_stairs", half="top", facing=side)
        for z in (31, 35):
            ship.put(x, up, z, "spruce_slab", type="top")
            ship.put(x, up + 1, z, "chain")
            for post in (x, home, rail):
                ship.put(post, up + 2, z, "birch_fence")
            for y in (up, up + 1):
                ship.put(rail, y, z, "birch_fence")
        ship.put(x, up, 33, "spruce_slab", type="bottom")


def foredeck(ship):
    """The forecastle deck: the windlass with its chains to the mooring clamp, a searchlight on its post in the bow with a step on either side
    to look out from, and a pair of ventilators. The ship's bell hangs on the mast, over the cargo deck."""
    up = FOC + 1
    ship.put(MID, up, 3, "clamp", facing="north")
    for y in (up, up + 1):
        ship.put(MID, y, 1, "stripped_spruce_wood")
    ship.put(MID, up + 2, 1, "searchlight")
    for x in (*both(8), *both(9)):
        ship.put(x, up, 2, "dark_oak_stairs", facing="north")
    for x in (9, 10, 11):
        ship.put(x, up, 5, "stripped_dark_oak_log", axis="x")
    for x in both(8):
        ship.put(x, up, 5, "grindstone", face="floor", facing="east")
    for x in both(9):
        for z in (3, 4):
            ship.put(x, up, z, "chain", axis="z")
    for x in both(6):
        for y in (up, up + 1):
            ship.put(x, y, 7, "smokestack")
    ship.put(MID, DECK + 2, FORE + 1, "bell", facing="south")


def railings(ship, hull):
    """The rails of the open decks, the posts of the side decks, and the white plating on both wings of the bridge."""
    up = BRIDGE + 1
    for x in both(3):
        for z in range(28, STERN, 2):
            for y in (9, 10):
                ship.put(x, y, z, "birch_fence")
    for x in both(1):
        ship.put(x, BRIDGE - 1, HOUSE + 1, "dark_oak_slab", type="top")
    for x in both(2):
        ship.put(x, BRIDGE - 1, HOUSE + 1, "dark_oak_stairs", half="top", facing=inboard(x))
    lay(ship, {(x, HOUSE) for k in (0, 1, 2, 3, 5, 6) for x in both(k)} | {(x, z) for x in both(0) for z in (26, 27)}, up, "white")
    rails(ship, [(x, FORE) for x in range(5, 16)], FOC + 1)
    rails(ship, [(x, z) for x in both(3) for z in range(28, STERN + 1)] + [(x, 27) for k in (1, 2) for x in both(k)], up)
    poop = {(x, z) for x, y, z in hull.body.skin if y == BRIDGE and z >= STERN} | {p for p in hull.level(BRIDGE) if p[1] >= STERN}
    rails(ship, {p for p in edge_cells(poop) if p[1] > STERN}, up)
    for x in both(6):
        for y in (up, up + 1):
            ship.put(x, y, 32, "smokestack")


def lights_and_names(ship):
    """Her running lights, the lamps that show her sides at night, her name on both bows and the stern, and the ensign."""
    for x, colour in ((0, "red_light"), (20, "green_light")):
        ship.put(x, BRIDGE + 2, 26, colour)
    ship.put(MID, 19, FORE - 1, "white_light", facing="north")
    for x in both(6):
        ship.put(x, 8, 2, "lamp", hanging="true")
        ship.put(x, BRIDGE + 2, 41, "lantern")
    for x in both(3):
        for z in (29, 35):
            ship.put(x, BRIDGE - 1, z, "lamp", hanging="true")
    for x in both(2):
        ship.put(x, FOC, 7, "nameplate", facing=outboard(x))
    ship.put(MID, 8, 42, "nameplate", facing="south")
    ship.put(MID, BRIDGE + 2, 42, "flag", facing="south")
