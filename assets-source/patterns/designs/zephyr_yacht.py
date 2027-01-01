"""The Zephyr Yacht: a motor yacht of the sky, long and white, with a teal bottom and one thin teal line under her oak rail.

She has no balloon. Two slim floats like a seaplane's carry her, on raked struts under her flanks; the bow lifts to a dragon's head, and at the
stern the rail and the line sweep down together to a swim step just over the jets. On the hull stand three tiers of white and glass, each
shorter than the one below, and a raked arch closes them aft, with a teal ribbon over it and the searchlights on top.

The way aboard is the ramp in the swim step. Behind it lies the mahogany tender under the beam that hoists her, with the workshop; a stair on each
side leads up to the main deck. Forward of the tender, on the lower deck, come the engine room, two steps down, the lobby with its window on the
engine, two guest cabins, and in the bow, by a ladder from the foredeck, the deckhand's berth. The main deck has the saloon with its window seat,
piano and bar, the galley behind the bar, and aft of them the owner's cabin to port and to starboard the hall, the way in from the aft deck. The
upper deck has the bridge, a tree under a skylight, the winter garden and a sun deck; a ladder leads on to the second sun deck, on the bridge's
roof. In the steam twin the funnel stands in the tree's place."""
from shipkit import *

CX, MID, LENGTH = 11.5, 11, 45                      # the ship's middle, its middle column, and her length
BILGE, LOW, DECK, UPPER, TOP = 3, 5, 9, 13, 17      # the floors: engine room, lower deck, main deck, upper deck, and the bridge's roof
PEAK, GUESTS, LOBBY, ENGINES = 11, 16, 22, 29       # the lower deck's bulkheads: the last row of each room
STRUTS = (14, 23)                                   # the first rows of the struts, where they stand on the floats


def build(steam=False):
    id, twin_of = steam_variant("zephyr_yacht", steam)
    ship = Ship(id, "brig", (23, 21, LENGTH), steam_twin_of=twin_of)
    hull = lay_hull(ship)
    bags = floats(ship)
    houses(ship)
    arch(ship)
    stern(ship)
    forepeak(ship)
    guest_deck(ship, hull)
    engine_room(ship, hull, steam)
    tender_bay(ship)
    saloon(ship)
    galley(ship, steam)
    owners_cabin(ship)
    outer_decks(ship)
    bridge_house(ship)
    winter_garden(ship, steam)
    sun_decks(ship)
    gas(ship, [b.room for b in bags], 1.3)
    light(ship)
    return finish(ship)


class Lines(Hull):
    """A yacht's hull: round in the bilge up to its turn, then topsides that flare out to the deck's edge and stand upright above it."""

    def __init__(self, bilge, turn, edge, **lines):
        super().__init__(CX, 0, LENGTH, **lines)
        self.bilge, self.turn, self.edge = bilge, turn, edge

    def _width(self, y, z):
        foot, turn, bilge = self.keel(z), self.turn(z), self.bilge(z)
        if not self.z0 <= z <= self.z1 or y < foot:
            return -1
        if y < turn:
            p = self.section(z)
            return max(.5, bilge * (1 - (1 - (y - foot) / (turn - foot)) ** p) ** (1 / p))
        return max(.5, bilge + (self.beam(z) - bilge) * min(1, (y - turn) / (self.edge(z) - turn)) ** 1.5)


def topside(z):
    """The height of the hull's top edge in row z, under the cap rail: raised a block and another at the bow, level along the waist, swept up
    aft into the upper deck, and from there down to the swim step a block a row."""
    return 13 if z < 3 else 12 if z < 7 else 11 if z < 31 else 12 if z < 33 else 13 if z < 37 else max(6, 49 - z)


def stripe(z):
    """The heights of the thin teal line in row z: a course under the topsides' last one, two deep where the sheer steps up so that it runs on
    unbroken, and aft running down beside the cap rail into the boot top."""
    if z > 36:
        return 46 - z, 45 - z
    line = min(9, topside(z) - 2) if z > 30 else topside(z) - 2
    return (line, line - 1) if z in (2, 6) else (line,)


def boot(z):
    """The height of the boot top in row z, the last course of the teal bottom: it rises toward the stem."""
    return 5 if z > 11 else 6 if z > 6 else 7


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 22 - x


def table(ship, y, z, top=None, **props):
    """A birch table across the middle, on a foot under its middle, with something standing on it."""
    for x in (10, 12):
        ship.put(x, y, z, "birch_slab", type="top")
    ship.put(MID, y, z, "birch_planks")
    if top:
        ship.put(MID, y + 1, z, top, **props)


def lay_hull(ship):
    """The hull with its floors, its rail and its portholes: teal below, white above, with the thin teal line under the rail."""
    hull = Lines(beam=curve((0, .3), (2, 1.1), (4, 2.2), (6, 3.3), (8, 4.4), (10, 5.45), (12, 6.4), (13, 7.1), (16, 7.5), (35, 7.5), (36.4, 7.2),
                            (37.5, 6.4), (38.5, 5.6), (45, 5)),
                 bilge=curve((0, .5), (3, 1.1), (6, 2.5), (10, 4.3), (14, 5.2), (20, 5.5), (41, 5.5), (43.6, 5.4), (45, 4)),
                 keel=curve((0, 12.6), (1.2, 11.2), (3, 9.1), (5.5, 7.0), (9, 5.2), (13, 4.1), (20, 3.2), (27, 3), (35, 3.0), (39, 3.6), (40.9, 4.3),
                            (41, 5), (45, 5)),
                 turn=curve((0, 13), (3, 10.4), (6, 8.7), (10, 7.4), (15, 6.7), (36, 6.7), (41, 6.2), (45, 6)),
                 edge=curve((0, 13.6), (3, 12.4), (6, 11.3), (10, 10.2), (15, 9.6), (45, 9.6)),
                 section=curve((0, 1.2), (8, 1.6), (18, 3.2), (32, 3.6), (40, 2.6), (45, 2.4)),
                 sheer=lambda z: topside(min(LENGTH - 1, int(z))))

    def paint(x, y, z):
        if y <= boot(z):
            return "teal" if y == boot(z) else "warped"
        if y in stripe(z):
            return "teal"
        return "cloud" if abs(x - MID) < 1 and z < 7 else "white_wool"
    hull.draw(ship, paint, ribs=0)
    hull.floor(ship, DECK, "birch_planks", lambda x, z: 7 < z < 39)
    hull.floor(ship, DECK + 1, "birch_planks", lambda x, z: 2 < z < 8)
    hull.floor(ship, LOW, "birch_planks", lambda x, z: z < LOBBY or z > ENGINES)
    lay(ship, {(x, z) for x in both(6) for z in (41, 42, 43)}, LOW, "teal", replace=True)
    cap_rail(ship, hull)
    hull.ports(ship, 7, (13, 21, 24, 31, 34, 37))
    hull.ports(ship, 11, (34,))
    return hull


def cap_rail(ship, hull):
    """The oak rail on the top edge of the hull: slabs on the level, a stair where the sheer steps, and stairs all the way down to the swim step.
    It stops where the side runs up into the edge of the upper deck."""
    for x, y, z in list(hull.body.skin) + [(x, LOW, 43) for x in both(6)]:
        under_deck = z > 30 and y == UPPER - 1 and 5 <= x <= 17
        if y != topside(z) - 1 or not 0 < z < 44 or under_deck or z >= 36 and abs(x - MID) < 5:
            continue
        if z >= 36 or topside(z - 1) > topside(z):
            ship.put(x, y + 1, z, "oak_stairs", facing="north")
        elif topside(z + 1) > topside(z):
            ship.put(x, y + 1, z, "oak_stairs", facing="south")
        else:
            ship.put(x, y + 1, z, "oak_planks" if z == 35 else "oak_slab")


def floats(ship):
    """Two slim floats, drawn out to a point at both ends, with a brass hoop under each strut and a rudder on the tail."""
    plan = curve((5, .5), (7, .9), (9, 1.6), (12, 2.5), (24, 2.5), (27, 1.5), (33, .5))
    crown, sole = lines((5, 3), (12, 5), (22, 5), (33, 3)), lines((5, 2), (13, 0), (19, 0), (33, 2))
    bags = []

    def paint(x, y, z):
        return "teal" if y == 2 else "brass+" if z - 2 in STRUTS else "cloud"
    for cx in (2.5, 20.5):
        def inside(x, y, z):
            low, high = sole(z), crown(z)
            return 5 <= z <= 33 and low <= y <= high and (abs(x - cx) / plan(z)) ** 3 + abs(2 * (y - low) / (high - low) - 1) ** 3 <= 1
        bags.append(form(ship, inside, (int(cx) - 2, 0, 5), (int(cx) + 2, 5, 32), paint, about=cx))
        ship.put(int(cx), 2, 33, "rudder")
    for foot in STRUTS:
        strut(ship, foot)
    return bags


def strut(ship, foot):
    """A pair of struts, one from each float up to the hull: a white blade five rows deep that leans aft a row a course and turns in at its head,
    with a lamp in the crook."""
    for y in range(5, 9):
        fore, aft = foot + y - 5, foot + y - 1
        for z in range(fore, aft + 1):
            for x in (2, 3, 4) if y == 8 else (2,):
                for at, home in zip(both(x), ("east", "west")):
                    if z in (fore, aft):
                        ship.put(at, y, z, "smooth_quartz_stairs", facing="south" if z == fore else "north", half="bottom" if z == fore else "top")
                    elif (x, y) == (2, 8):
                        ship.put(at, y, z, "smooth_quartz_stairs", facing=home)
                    else:
                        ship.put(at, y, z, "white_wool")
            if y == 7 and fore < z < aft:
                for at, out in zip(both(3), ("west", "east")):
                    ship.put(at, y, z, "white_wool")
    for x in both(4):
        ship.put(x, 7, foot + 5, "lamp", hanging="true")


def tier(z0, z1, half, cuts=(3, 1)):
    """The plan of a deck or a house: `half` cells out from the middle, narrower by `cuts` over its first rows."""
    return {(x, z) for z in range(z0, z1 + 1) for x in range(23) if abs(x - MID) <= half - (cuts[z - z0] if z - z0 < len(cuts) else 0)}


def house(ship, z0, z1, half, y, posts, open_aft=False):
    """A house of sills, posts and glass, three high; its rounded front steps back a row with every course."""
    for i in range(3):
        for x, z in edge_cells(tier(z0 + i, z1, half)):
            glazed = i and (abs(x - MID) in (0, 1, 3) if z == z1 else z < z0 + i + 3 or z not in posts)
            if z < z1 or not open_aft or abs(x - MID) == half:
                ship.set(x, y + i, z, "minecraft:glass" if glazed else "white_concrete")


def houses(ship):
    """The three tiers: the saloon and the owner's cabin on the main deck, the bridge and the winter garden on the upper deck, and the
    screened sun deck on the bridge's roof. Every deck has a thin white edge and a rail of glass."""
    house(ship, 12, 34, 5, DECK + 1, range(16, 34, 3))
    house(ship, 17, 29, 4, UPPER + 1, range(22, 29, 3), open_aft=True)
    for y, plan in ((UPPER, tier(13, 38, 6) - {(x, 38) for x in both(5)}), (TOP, tier(18, 29, 5))):
        rim = edge_cells(plan)
        lay(ship, rim, y, "smooth_quartz_slab", type="top")
        lay(ship, edge_cells(plan - rim), y, "white_concrete")
        lay(ship, plan - rim, y, "birch_planks")
        if y == UPPER:
            lay(ship, rim, y + 1, "glass_pane")


def arch(ship):
    """The raked arch over the after end of the bridge: it springs from the edges of the upper deck, leaning aft a row a course, with a teal
    ribbon up one leg, over the top and down the other."""
    def shape(x, y, z):
        u, rise = abs(x - CX), y - 13
        outer, inner = (u / 6.5) ** 3.4 + (rise / 7) ** 3.4 <= 1, (u / 5.4) ** 3.4 + (rise / 5.8) ** 3.4 <= 1
        return outer and not inner and 22 <= z - (y - 14) <= 26 and y >= 14
    for x in both(5):
        for z in range(22, 28):
            ship.remove(x, UPPER + 1, z)
    form(ship, shape, (0, 14, 20), (22, 20, 36), lambda x, y, z: "teal+" if z - y in (9, 10) else "cloud", about=CX, hollow=False)
    lay(ship, {(x, z) for x in both(5) for z in range(22, 28)}, UPPER + 1, "glass_pane")


def stern(ship):
    """The swim step with the boarding ramp in its lip and a swim ladder in each corner, teal runners into the tender's bay, and a stair up from the
    step to the main deck on each side of it. The counter under the step is open where the jets blow."""
    lay(ship, {(x, z) for z in (41, 42, 43) for x in range(7, 16)}, LOW, "birch_planks", replace=True)
    lay(ship, {(x, 44) for x in range(8, 15)} | {(x, 43) for x in both(7)}, LOW, "teal", replace=True)
    for x in both(7):
        ladder(ship, x, 0, LOW, 44, "south")
    lay(ship, {(x, z) for x in range(7, 16) for z in (42, 43) if x not in both(9)}, LOW - 1, "warped_slab", type="top")
    ship.set(MID, LOW, 44, "ramp", facing="south")
    lay(ship, {(x, z) for x in both(9) for z in range(34, 44)}, LOW, "warped_planks", replace=True)
    for x in (7, 14):
        flight(ship, x, 6, 42, "north", 4, "birch_stairs", wide=2, under="white_wool")
    for x in both(9):
        ship.set(x, DECK, 39, "white_wool")
        ship.put(x, DECK + 1, 39, "hull_lantern")
    ship.set(MID, DECK, 39, "nameplate", facing="south")


def forepeak(ship):
    """The deckhand's berth in the bow, under a butterfly skylight: a bunk on the shelf where the bow flares, the ship's stores, and before them the
    mooring chain coming down from the clamp. A ladder leads up to the foredeck."""
    up = LOW + 1
    for z in (9, 10):
        ship.set(10, DECK + 1, z, "glass_stairs", facing="east")
        ship.set(MID, DECK + 1, z, "glass_slab", type="top")
        ship.set(12, DECK + 1, z, "glass_stairs", facing="west")
        ship.remove(MID, DECK, z)
    ladder(ship, 8, up, DECK, 10, "east")
    bunk(ship, 13, up + 1, 9, "east", "white")
    for x in (10, MID, 12):
        ship.put(x, up, 9, "barrel", facing="south")
    ship.put(9, up + 1, 9, "hull_lantern")
    for y in range(up + 1, DECK + 1):
        ship.put(MID, y, 6, "chain")
    for x, y in ((10, up + 1), (MID, up), (12, up + 1)):
        ship.put(x, y, 8, "barrel", facing="up")
    lay(ship, plan_box(9, 14, 10, 10), up, "white_carpet")
    ship.put(10, DECK - 1, 10, "cyan_wall_banner", facing="north")
    ship.put(12, DECK - 1, 10, "lamp", hanging="true")


def panels(x, y, z):
    """The cabin walls of the lower deck: white over a birch dado, which is higher on the bulkhead under the foredeck."""
    return "birch_planks" if y == LOW + 1 or z == PEAK and y == LOW + 2 else "white_wool"


def guest_deck(ship, hull):
    """Two guest cabins side by side, each with a double berth under its porthole, a dressing table, a wardrobe and a chair by the door; and aft of
    them the lobby at the foot of the stair from the saloon, with books to port and a sofa between the cabin doors that looks through glass at the
    engine."""
    up = LOW + 1
    for z in (PEAK, GUESTS):
        hull.bulkhead(ship, z, up, DECK - 1, panels)
    for z in range(PEAK + 1, GUESTS):
        for y in range(up, DECK):
            ship.put(MID, y, z, panels(MID, y, z))
    for z in (LOBBY, ENGINES):
        hull.bulkhead(ship, z, up, DECK - 1, "white")
        hull.bulkhead(ship, z, LOW, LOW, "white")
    for x in both(8):
        for z in (13, 14):
            bunk(ship, x, up, z, "west" if x < MID else "east", "cyan")
        ship.put(x, up, 12, "barrel", facing="south")
        ship.put(x, up + 1, 12, "candle", candles=3)
    for x in both(7):
        ship.put(x, up + 1, 12, "hull_lantern")
        ship.put(x, up, 15, "barrel", facing="up")
        ship.put(x, up + 1, 15, "candle")
    for x in both(9):
        door(ship, x, up, GUESTS, "north", "birch", hinge="left" if x < MID else "right")
        ship.put(x, up, 12, "birch_slab", type="top")
        ship.put(x, DECK - 1, 14, "lamp", hanging="true")
    for x in both(10):
        for y in (up, up + 1):
            ship.put(x, y, 12, "barrel", facing="south")
        ship.put(x, up + 2, 12, "bookshelf")
        ship.put(x, up, 15, "warped_stairs", facing="east" if x < MID else "west")
        ship.put(x, DECK - 1, 14, "cyan_wall_banner", facing="west" if x < MID else "east")
    lay(ship, {(x, z) for a in (9, 10) for x in both(a) for z in (13, 14)}, up, "carpet")
    flight(ship, 15, up, 18, "south", 4, "birch_stairs", wide=2, under="soffit")
    rails(ship, [(13, z) for z in (17, 18, 19, 20)] + [(14, 17), (15, 17)], DECK + 1)
    for x in (14, 15):
        ship.put(x, up, 20, "barrel", facing="south")
    for x in range(8, 13):
        for y in (up, up + 1):
            ship.set(x, y, LOBBY, "canopy")
    for x in (10, MID, 12):
        ship.put(x, up, 17, "warped_stairs", facing="north")
    ship.put(MID, DECK - 1, 17, "cyan_wall_banner", facing="south")
    for y in range(up, DECK):
        ship.put(7, y, 17, "bookshelf")
    for z in (18, 19):
        for y in (up, up + 1):
            ship.put(7, y, z, "barrel", facing="east")
        ship.put(7, up + 2, z, "bookshelf")
    for z in (20, 21):
        ship.put(7, up, z, "warped_stairs", facing="west")
    lay(ship, plan_box(10, 12, 19, 19), up, "carpet")
    lay(ship, plan_box(9, 13, 18, 20), up, "white_carpet")
    ship.put(MID, DECK - 1, 19, "lamp", hanging="true")


def engine_room(ship, hull, steam):
    """The engine on the bilge's own plates, with a gangway before it and beside it; the fuel and the engineer's lockers at the foot of the stair to
    the bay, where fuel comes aboard; a brass-framed doorway fore and aft; and the ducts, under the floor to the jets below the counter and in each
    quarter."""
    era, up = "steam" if steam else "turbine", BILGE + 1
    outlets = drive(ship, "steam_engine_medium" if steam else "turbine_engine_medium", MID - steam, up, 24)
    store(ship, era, 12, up, 28)
    hidden = {(x, up, z) for x in range(7, 16) for z in range(28, 41)} | {(x, y, 28) for x in range(7, 11) for y in range(up, DECK)}
    plumb(ship, era, outlets, [(x, up, 41, "south") for x in both(9)] + [(6, up, 35, "west"), (16, up, 35, "east")],
          through=("teal", "warped", "birch_planks"), inside=hidden)
    for z in (LOBBY, ENGINES):
        hull.bulkhead(ship, z, up, up, "white")
    for x, z in ((13, LOBBY), (14, LOBBY), (15, LOBBY), (14, ENGINES), (15, ENGINES)):
        for y in range(LOW + 1, DECK):
            ship.set(x, y, z, "brass")
    flight(ship, 14, up, LOBBY, "north", 2, "birch_stairs", under="birch_planks")
    flight(ship, 15, up, 28, "south", 2, "birch_stairs", under="birch_planks")
    for x in (10, 11):
        ship.put(x, up, 28, "barrel", facing="up")
    ship.put(12, LOW + 1, 28, "panel", facing="north")
    ship.put(9, up, 28, "stabiliser")
    ship.put(7, LOW + 1, 23, "panel", facing="east")
    for z in (23, 24, 25, 26):
        if (7, DECK - 2, z) not in ship.cells:
            ship.put(7, DECK - 2, z, "conduit")
    for x, z in ((9, 23), (13, 23), (10, 28), (13, 28)):
        ship.put(x, DECK - 1, z, "lamp", hanging="true")


def tender_bay(ship):
    """The tender's bay: the tender under the beam that hoists her, a workshop to port, and to starboard a clear wall for the crew's own chests."""
    up = LOW + 1
    tender(ship, up)
    for z in range(31, 39):
        ship.put(MID, DECK - 1, z, "stripped_oak")
    for z in (34, 38):
        ship.put(MID, up + 1, z, "chain")
    for x in (9, 11, 13):
        ship.set(x, up + 1, ENGINES, "porthole")
    for z, what in ((30, "barrel"), (31, "crafting_table"), (32, "smithing_table"), (33, "anvil"), (34, "grindstone")):
        ship.put(7, up, z, what, **({} if what.endswith("table") else {"facing": "east"}))
    for z in (35, 36):
        for y in (up, up + 1):
            ship.put(7, y, z, "barrel", facing="east")
    for x in both(9):
        for z in (32, 37):
            ship.put(x, DECK - 1, z, "lamp", hanging="true")


def tender(ship, y):
    """The tender: a mahogany runabout with a raked stem, a pale plank down the middle of her decks, a windscreen, the helmsman's seat, a teal bench
    and a teal pad over her engine."""
    ship.put(MID, y, 33, "mangrove_stairs", facing="south", half="top")
    for x in (10, 12):
        inboard = "east" if x < MID else "west"
        for z in range(34, 39):
            cockpit = z in (36, 37)
            ship.put(x, y, z, "mangrove_stairs", facing=OPPOSITE[inboard] if cockpit else inboard, half="bottom" if cockpit else "top")
        ship.put(x, y + 1, 38, "carpet")
    for x in (10, MID, 12):
        ship.put(x, y + 1, 35, "glass_pane")
        ship.put(x, y, 39, "mangrove_stairs", facing="north", half="top")
        ship.put(x, y + 1, 39, "carpet")
    for z in (34, 35, 38):
        ship.put(MID, y, z, "birch_planks")
    ship.put(MID, y, 36, "seat", facing="north")
    ship.put(MID, y, 37, "warped_stairs", facing="south")


def saloon(ship):
    """The saloon: a window seat all along the raked glass of its front, a piano to port, the stair down to starboard, the bar, and beside the bar
    the stair to the bridge with lockers under it."""
    up = DECK + 1
    for x, z in ((10, 13), (11, 13), (12, 13), (8, 14), (9, 14), (13, 14), (14, 14)):
        ship.put(x, up, z, "warped_stairs", facing="north")
    for x in both(7):
        for z in (15, 16):
            ship.put(x, up, z, "warped_stairs", facing="west" if x < MID else "east")
    table(ship, up, 15, "candle", candles=3)
    for z in (18, 19, 20):
        ship.put(7, up, z, "polished_blackstone")
        ship.put(7, up + 1, z, "polished_blackstone_slab")
        ship.put(8, up, z, "smooth_quartz_slab", type="top")
    ship.put(9, up, 19, "dark_oak_stairs", facing="east")
    ship.put(7, up, 21, "jukebox")
    lay(ship, plan_box(10, 11, 17, 20), up, "carpet")
    lay(ship, plan_box(9, 12, 16, 21), up, "white_carpet")
    for x in (10, 11, 12):
        ship.put(x, up, 23, "chiseled_quartz_block")
    ship.put(12, up + 1, 23, "brewing_stand")
    ship.put(10, up + 1, 23, "candle", candles=2)
    for x in (10, 12):
        ship.put(x, up, 22, "warped_slab")
    for x in both(6):
        door(ship, x, up, 23, "east" if x < MID else "west", "birch")
    for x in both(9):
        for z in (17, 22):
            ship.put(x, UPPER - 1, z, "lamp", hanging="true")
    flight(ship, 14, up, 25, "south", 4, "birch_stairs", wide=2, under="soffit")
    for x in (13, 14):
        ship.put(x, up, 27, "barrel", facing="south")


def galley(ship, steam):
    """The galley to port: a range and a worktop along the walls. The block in the middle of the house has the bar's casks and books on its fore side
    and the pantry on this one; the twin's smoke rises through it."""
    up = DECK + 1
    for y in range(up, UPPER):
        for x in (10, 11, 12):
            for z in (25, 26, 27):
                if z == 25 and y == up:
                    ship.put(x, y, z, "barrel", facing="north")
                elif z == 25:
                    ship.put(x, y, z, "bookshelf")
                elif x == 10 and y < UPPER - 1:
                    ship.put(x, y, z, "barrel", facing="west")
                elif (x, z) != (MID, 26):
                    ship.put(x, y, z, "birch_planks")
    if steam:
        funnel(ship, MID, UPPER, 20, 26, wall="white_concrete", band="teal", lip=False)
    for z, what in ((25, "smoker"), (26, "furnace"), (27, "barrel"), (28, "barrel")):
        ship.put(7, up, z, what, facing="east")
    ship.put(8, up, 28, "birch_slab", type="top")
    ship.put(9, up, 28, "crafting_table")
    for x, what in ((8, "candle[candles=2]"), (9, "flower_pot")):
        ship.put(x, up + 1, 28, "birch_trapdoor", facing="north", half="top")
        ship.put(x, up + 2, 28, what)
    ship.put(7, UPPER - 1, 26, "lamp", hanging="true")          # over the range, clear of the heads in the passage
    if steam:
        lay(ship, {(x, z) for x in (8, 9) for z in (25, 26, 27)}, up, "birch_slab")


def owners_cabin(ship):
    """The owner's cabin, with a double bed under the port windows, a wall of books and lockers, a desk that looks out over the aft deck and a door on
    to it; and to starboard of it the hall, the way in from the aft deck to the stair and the saloon."""
    up = DECK + 1
    for y in range(up, UPPER):
        wall = "birch_planks" if y == up else "white_wool"
        for x in range(7, 14):
            ship.put(x, y, 29, wall)
        for z in range(30, 34):
            ship.put(13, y, z, wall)
    for x in (14, 15):
        ship.put(x, UPPER - 1, 29, "birch_planks")
    for x in both(8):
        door(ship, x, up, 34, "north", "birch", hinge="left" if x < MID else "right")
    door(ship, 13, up, 31, "west", "birch")
    for z in (31, 32):
        bunk(ship, 8, up, z, "west", "white")
    for z in (30, 33):
        ship.put(7, up, z, "barrel", facing="up")
        ship.put(7, up + 1, z, "hull_lantern")
    for y in (up, up + 1):
        for x in (8, 12):
            ship.put(x, y, 30, "barrel", facing="south")
        for x in (9, 11):
            ship.put(x, y, 30, "bookshelf")
    ship.put(10, up, 30, "barrel", facing="south")
    ship.put(10, up + 1, 30, "candle", candles=3)
    table(ship, up, 33, "candle", candles=2)
    ship.put(MID, up, 32, "warped_stairs", facing="north")
    lay(ship, plan_box(9, 12, 31, 32), up, "carpet")
    ship.put(10, UPPER - 1, 31, "lamp", hanging="true")
    for z in (32, 33):
        ship.put(15, up, z, "warped_stairs", facing="east")
    lay(ship, plan_box(14, 14, 29, 33), up, "carpet")
    ship.put(14, UPPER - 1, 31, "lamp", hanging="true")


def outer_decks(ship):
    """The foredeck with the clamp and the bell, the dragon's head and the pennant on the stem, a lamp under the flare of the bow on each side,
    and the aft deck with its table, open to the stairs."""
    up = DECK + 1
    ship.set(MID, 11, 1, "teal")
    ship.put(MID, 11, 0, "figurehead", design="dragon")
    ship.put(MID, up + 1, 6, "clamp")
    ship.set(MID, 12, 0, "oak_slab", type="top")
    ship.put(MID, 13, 0, "pennant")
    for x in both(8):
        ship.put(x, 10, 5, "lamp", hanging="true")
    for x in both(9):
        ship.put(x, up, 8, "birch_slab")
    ship.put(MID, up, 11, "bell", facing="north")
    for x in (7, 8, 14, 15):
        ship.put(x, up, 12, "warped_stairs", facing="south")
    for x in range(9, 14):
        ship.put(x, up, 38, "warped_stairs", facing="south")
    table(ship, up, 37, "cake[bites=0]")


def bridge_house(ship):
    """The bridge behind its raked screen, a chart table to port, and the ladder to the sun deck on its roof."""
    up = UPPER + 1
    for x in range(9, 14):
        ship.put(x, up, 19, "white_concrete")
    bridge(ship, MID, up, 20, telegraph=1, panel=(10, up, 20), chart=(8, up, 22, "east"))
    ship.put(13, up, 21, "seat", facing="north")
    ladder(ship, 8, up, TOP, 25, "east")
    for x in both(7):
        door(ship, x, up, 23, "east" if x < MID else "west", "birch")
    rails(ship, [(13, 24), (14, 24)], up)
    ship.put(MID, up, 24, "lectern", facing="north")
    for x in (8, 9, 13, 14):
        ship.put(x, up, 17, "warped_stairs", facing="south")
    for x in both(10):
        ship.put(x, TOP - 1, 23, "lamp", hanging="true")


def winter_garden(ship, steam):
    """The winter garden: beds down both sides under a glass roof that slopes away aft between two white edges, and in the middle of the way to it
    a tree under a skylight, where the twin has her funnel, cased in birch."""
    up = UPPER + 1
    for z, top in ((30, TOP), (31, TOP), (32, TOP - 1), (33, TOP - 1), (34, TOP - 2)):
        for x in range(7, 16):
            for y in range(up, top + 1):
                edge = x in (7, 15)
                if y == top and edge and z in (31, 33):
                    ship.put(x, y, z, "smooth_quartz_stairs", facing="north")
                elif edge or z == 34 or y == top:
                    white = y == up or edge and y == top or z == 34 and x in (7, 10, 12, 15)
                    ship.put(x, y, z, "white_concrete" if white else "minecraft:glass")
    door(ship, MID, up, 34, "north", "birch")
    ship.put(MID, TOP - 1, 31, "lamp", hanging="true")
    ship.put(8, up, 29, "composter")
    ship.put(14, up, 29, "barrel", facing="up")
    beds = {(x, z) for x in both(8) for z in range(30, 34)} | {(x, z) for x in both(9) for z in range(30, 34)}
    garden(ship, beds, up, rim="birch_trapdoor", blooms=[(8, 30, "white_tulip"), (14, 30, "oxeye_daisy"), (8, 33, "allium"), (14, 33, "cornflower")])
    if steam:
        for x, z in edge_cells(plan_box(10, 12, 25, 27)):
            for y in range(up, TOP):
                ship.set(x, y, z, "birch_planks")
        for x in range(9, 14):
            ship.put(x, TOP - 1, 28, "flowering_azalea_leaves" if x % 2 else "azalea_leaves")
        ship.put(MID, TOP - 1, 24, "cyan_wall_banner", facing="north")
    else:
        for x in (10, 11, 12):
            for z in (25, 26, 27):
                ship.set(x, TOP, z, "canopy")
        bed = {(x, z) for x in (10, 11, 12) for z in (25, 26, 27)}
        lay(ship, bed, UPPER, "moss_block", replace=True)
        for x, z in bed:
            if (x, z) == (MID, 26):
                ship.put(x, up, z, "birch_fence")
                ship.put(x, up + 1, z, "birch_fence")
            elif x == MID or z == 26:
                ship.put(x, up + 1, z, "azalea_leaves")
            else:
                ship.put(x, up, z, "lily_of_the_valley" if x < MID else "flowering_azalea_leaves")
            ship.put(x, up + 2, z, "flowering_azalea_leaves" if (x + z) % 2 else "azalea_leaves")


def sun_decks(ship):
    """The sun deck on the bridge's roof, behind a low rail of glass, and the one aft of the winter garden, with an awning on each side of the door
    and the ensign on its rail; the searchlights and the flag on the arch, and the running lights."""
    up = TOP + 1
    lay(ship, {(x, z) for x, z in edge_cells(tier(18, 29, 5)) if z < 28}, up, "glass_pane")
    for x, z in ((10, 19), (11, 19), (12, 19), (8, 20), (9, 20), (13, 20), (14, 20)):
        ship.put(x, up, z, "warped_stairs", facing="north")
    table(ship, up, 21, "candle", candles=3)
    for x in both(8):
        ship.put(x, up, 22, "warped_stairs", facing="north")
        ship.put(x, up, 23, "birch_slab")
        ship.put(x, UPPER + 1, 36, "hull_lantern")
    for x in both(7):
        ship.put(x, up, 24, "hull_lantern")
    for x in (7, 9, 13, 15):
        ship.put(x, UPPER + 1, 36, "warped_stairs", facing="north")
        ship.put(x, UPPER + 1, 37, "birch_slab")
    for x in (8, 9, 10, 12, 13, 14):
        ship.put(x, UPPER + 2, 35, "awning", facing="south")
    for x in both(9):
        ship.put(x, up + 2, 29, "searchlight", facing="north")
    ship.put(MID, up + 2, 30, "flag", facing="south")
    ship.set(MID, UPPER + 1, 38, "smooth_quartz")
    ship.put(MID, UPPER + 2, 38, "flag", facing="south")
    ship.put(4, UPPER + 3, 26, "red_light", facing="west")
    ship.put(18, UPPER + 3, 26, "green_light", facing="east")
    for x in both(10):
        ship.put(x, DECK, 39, "white_light", facing="south")
