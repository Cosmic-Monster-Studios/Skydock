"""The Corsair, a pirate hunter: a long black hull with a brass ram for a bow, two crimson fins of sail on a boom above the deck, a third under
the stern, and the lift cells in a red float along each side.

The hold lies in the bottom forward of the engine, with a barred cell in the bow; over it are the crew's quarters and, abaft them, the gun deck with a
cannon in a round sponson on either side. The engine room takes the whole height of the hull behind the guns, with a gallery along it that opens off
the gun deck. The great cabin is sunk into the stern under the poop, which carries the herb garden. The bridge stands on the main deck under the main
fin, forward of the funnel, and a ladder runs down from it to the guns."""
from shipkit import *

W, L = 19, 45
CX, MID = 9.5, 9                                                  # the ship's middle, and its middle column
HOLD, TWEEN, CABIN, DECK, BRIDGE, POOP = 0, 4, 6, 8, 9, 10        # the floors, from the hold up
CREW, STAIRS, GUNS, ENGINES, STERN = 13, 18, 22, 26, 36           # rows: the crew's bulkhead, stairs, guns, the engine room's, the great cabin's


def build(steam=False):
    ship = Ship("corsair", "brig", (W, 26, L), unlock="prize")
    hull = lay_hull(ship)
    pods = floats(ship, hull)
    sponsons(ship)
    decks(ship, hull)
    engine_room(ship, hull)
    gallery(ship)
    hold(ship, hull)
    crew_quarters(ship)
    gun_deck(ship, hull)
    great_cabin(ship)
    sails(ship)
    skeg(ship, hull)
    conning_tower(ship)
    smoke(ship)
    main_deck(ship)
    poop(ship)
    forepeak = {(x, y, z) for x, y, z in hull.body.room if y < TWEEN and z < 9}      # lift cells ahead of the barred cell, and under the great cabin
    raft = {(x, CABIN - 1, z) for x in (8, 9, 10) for z in (38, 39, 40)}
    gas(ship, [*pods, forepeak, raft], 1.35)
    light(ship)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, W - 1 - x


def inboard(x):
    """The side of a cell that faces the middle of the ship."""
    return "east" if x < MID else "west"


STEM = curve((3.0, 0), (3.4, 1.4), (3.9, 2.9), (4.7, 3.9), (6, 4.5), (8.5, 5.0), (11, 5.6), (13, 6.3))      # the real row of the stem at a height


class Lines(Hull):
    """The hull's lines: straight sides over a turned bilge, whatever the height of the sheer, leaning in a little toward it."""

    def _width(self, y, z):
        if not self.z0 <= z <= self.z1 or y < self.keel(z):
            return -1
        up, beam, round_ = y - self.keel(z), self.beam(z), self.section(z)
        bilge = max(1.0, min(3.6, (self.sheer(z) - self.keel(z)) * .55))
        if up >= bilge:
            return max(.5, beam - .35 * min(1, (up - bilge) / 5) ** 1.5 * min(1, beam / 5))
        return max(.5, beam * (1 - (1 - up / bilge) ** round_) ** (1 / round_))


def lay_hull(ship):
    """The knife: a ram that runs out under the stem, a sheer like a drawn bow, and a round stern drawn up over the jets."""
    beam = curve((4, .5), (5, .9), (6, 1.8), (7.5, 2.8), (9, 3.6), (12, 4.75), (15, 5.55), (19, 6.2), (23, 6.4), (34, 6.4), (38, 5.9), (40, 5.5),
                 (41.5, 5.0), (42.5, 4.5), (43.5, 3.8), (44.5, 2.9), (45, 2.4))
    keel = curve((4, 1.4), (7, .5), (10, 0), (33, 0), (36, .8), (39, 2.4), (42, 4.7), (45, 7.2))
    sheer = curve((4, 11.4), (5, 11.3), (7, 10.9), (9, 10.4), (11, 9.95), (13, 9.55), (15, 9.25), (17.5, 9), (29, 9), (31, 9.3), (33, 9.9),
                  (35, 10.7), (37, 11.5), (39, 11.9), (45, 12))
    hull = Lines(CX, 4, 45, beam=beam, keel=keel, sheer=sheer, section=curve((4, 1.5), (10, 1.7), (18, 2.4), (33, 2.8), (45, 2.4)))

    def planking(x, y, z):
        wale = math.floor(hull.sheer(z + .5) - .75)
        if y >= wale:
            return "brass+"
        if z > STERN and CABIN < y < POOP:
            return "brass+" if y == CABIN + 1 else "canopy" if z in (38, 39, 41, 42, 43) or z == 44 and x in (8, 9, 10) else "dark_oak"
        if y == wale - 1:
            return "red+"
        if z < 12 and y == (5 if z < 8 else 4):                   # a strake from the stem down into the shoulder of each float
            return "red+"
        foot = math.ceil(hull.keel(z + .5) + 1.5)
        return "dark_oak" if y < foot else "brass+" if y == foot and z < 10 else "black+"
    hull.draw(ship, planking)
    stem(ship)
    for z in range(4, 36):                                        # the ram's brass runs on under her as a keel strip
        y = min(y for x, y, row in hull.body.skin if (x, row) == (MID, z))
        block, props, _ = ship.cells[MID, y, z]
        ship.set(MID, y, z, {"minecraft:dark_oak_stairs": "oak_stairs", "minecraft:dark_oak_slab": "oak_slab"}.get(block, "brass"), **props)
    hull.ports(ship, 6, range(12, 36, 3))
    for x in both(hull.side(7, 7)):                               # one more in each bow, like an eye
        ship.set(x, 7, 7, "porthole")
    return hull


def stem(ship):
    """The ram and the stem over it, a blade of brass one block thick, drawn from the port side with the bow to the left: # whole, / a step up
    going aft, 7 a step up under it, - and = the lower and the upper half of a cell."""
    blade = """
.....#
....7#
.....#
..../#
....#
.../#
../##
-####
=7##
...7
""".strip("\n").split("\n")
    for y, row in zip(range(10, 0, -1), blade):
        for z, mark in enumerate(row.ljust(6, ".")):
            if mark == ".":
                if z + .5 < STEM(y + .5):
                    ship.remove(MID, y, z)
                continue
            name, props = {"#": ("brass", {}), "/": ("oak_stairs", {"facing": "south"}), "7": ("oak_stairs", {"facing": "south", "half": "top"}),
                           "-": ("oak_slab", {}), "=": ("oak_slab", {"type": "top"})}[mark]
            ship.set(MID, y, z, name, **props)


def floats(ship, hull):
    """A long float along each side at the waterline, plated red, hooped in brass and tapered at both ends to a brass point: the lift cells in them
    carry the ship. Returns their two hollows."""
    rooms = [set(), set()]
    for side in (0, 1):
        def lay_on(x, y, z, name, **props):
            at = both(x)[side]
            if (at, y, z) not in ship.cells and hull.half(y + .5, z + .5) <= abs(at + .5 - CX):
                ship.set(at, y, z, name, **props)

        for tip, step, aft in ((8, 1, "south"), (35, -1, "north")):
            for x in (2, 3):                                      # the points: a wedge of brass, a block, a wedge above and below it, a hoop
                lay_on(x, 3, tip, "oak_stairs", facing=aft)
                lay_on(x, 2, tip, "oak_stairs", facing=aft, half="top")
                for z in (tip + step, tip + 2 * step):
                    lay_on(x, 2, z, "red")
                    lay_on(x, 3, z, "red")
                lay_on(x, 4, tip + 2 * step, "mangrove_stairs", facing=aft)
                lay_on(x, 1, tip + 2 * step, "mangrove_stairs", facing=aft, half="top")
            for x in range(1, 5):
                for y in range(1, 5):
                    if x in (2, 3) or y in (2, 3):
                        lay_on(x, y, tip + 3 * step, "brass")
        for z in range(12, 32):
            hoop = z in (14, 18, 26, 30)
            for x in range(1, 5):
                for y in range(1, 5):
                    if x in (2, 3) and y in (2, 3):
                        if y == 2:
                            lay_on(x, y, z, "mangrove_planks")
                        elif hull.half(y + .5, z + .5) <= abs(both(x)[side] + .5 - CX) and (both(x)[side], y, z) not in ship.cells:
                            rooms[side].add((both(x)[side], y, z))
                    elif x in (2, 3) or y in (2, 3):
                        lay_on(x, y, z, "brass" if hoop else "red")
                    else:
                        lay_on(x, y, z, "oak_slab" if hoop else "mangrove_slab", type="top" if y == 1 else "bottom")
    return rooms


def sponsons(ship):
    """A gun in a round drum of armor on each side, standing on the float, the deck swelling out over it into a bay."""
    face = (0, 0, 1, 2)                                           # the drum's outer column, by rows from the gun
    for dz in range(-3, 4):
        z, out = GUNS + dz, face[abs(dz)]
        back = face[abs(dz) + 1] if abs(dz) < 3 else 3
        for side in (0, 1):
            for x in range(out, 4):
                at, wall = both(x)[side], x < max(out + 1, back)
                ship.set(at, DECK, z, "brass" if wall else "dark_oak_planks")
                ship.set(at, TWEEN, z, "armour" if wall else "spruce_planks")
                for y in range(TWEEN + 1, DECK):
                    if wall:
                        ship.set(at, y, z, "red" if y == DECK - 1 else "armour")
                    else:
                        ship.remove(at, y, z)
                if wall and (at, TWEEN - 1, z) not in ship.cells:
                    ship.set(at, TWEEN - 1, z, "deepslate_tile_stairs", facing=inboard(at), half="top")
    for x in both(0):
        facing = "west" if x == 0 else "east"
        gun(ship, x, TWEEN + 1, GUNS, facing)
        gun_port(ship, x, TWEEN + 1, GUNS, facing)
        ship.set(x, TWEEN - 1, GUNS, "lamp", hanging="true")       # it lights the float at night
    for x in both(1):
        for z in (GUNS - 2, GUNS + 2):
            for y in (TWEEN + 1, TWEEN + 2):
                ship.set(x, y, z, "brass")
    for x in both(3):                                             # the hull leans in ahead of the drum: this closes the corner between them
        ship.set(x, DECK - 1, GUNS - 4, "red")


def decks(ship, hull):
    """The floors, the bulkheads, and the stairs: down from the main deck to the guns, on from there to the hold, and aft to the great cabin."""
    planks = "dark_oak_planks"
    hull.floor(ship, TWEEN, "spruce_planks", lambda x, z: z <= ENGINES)
    hull.floor(ship, DECK, planks, lambda x, z: z < STERN)
    hull.floor(ship, CABIN, "spruce_planks", lambda x, z: z >= STERN)
    hull.floor(ship, POOP, planks, lambda x, z: z >= STERN)
    hull.bulkhead(ship, 9, HOLD + 1, TWEEN - 1, planks)
    hull.bulkhead(ship, CREW, TWEEN + 1, DECK - 1, planks)
    hull.bulkhead(ship, ENGINES, HOLD + 1, DECK - 1, planks)
    hull.bulkhead(ship, STERN, CABIN + 1, POOP - 1, planks)
    flight(ship, MID - 1, HOLD + 1, STAIRS, "north", 4, "spruce_stairs", wide=3, under="soffit")
    flight(ship, MID - 1, TWEEN + 1, STAIRS + 1, "north", 4, "spruce_stairs", wide=3, under="soffit")
    for z in range(33, STERN):
        for x in range(MID - 2, MID + 3):
            ship.set(x, CABIN, z, planks)
            ship.set(x, CABIN + 1, z, planks)
            if MID - 2 < x < MID + 2:
                ship.remove(x, CABIN + 1, z)
                ship.remove(x, DECK, z)
    flight(ship, MID - 1, CABIN + 1, 34, "north", 2, "dark_oak_stairs", wide=3, under="soffit")
    door(ship, MID, CABIN + 1, STERN, "south", "dark_oak")
    for x in (6, 13):
        flight(ship, x, DECK + 1, STERN - 1, "south", 2, "dark_oak_stairs", wide=2)


def engine_room(ship, hull):
    """The engine between the hull's bottom and the main deck, the bunker beside its controls, and the pipes running aft under the great cabin
    to the two jets in the counter and the one in each quarter. The stabilizer turns between the pipes."""
    outlets = drive(ship, "steam_engine_medium", MID - 1, HOLD + 1, 29)
    store(ship, "steam", 5, HOLD + 1, 28)
    door(ship, MID, HOLD + 1, ENGINES, "south", "dark_oak")
    for x in both(6):
        ship.remove(x, 4, 40)
    aisle = {(x, y, z) for x in range(7, 14) for y in (1, 2, 3) for z in range(27, 38)}
    jets = [(6, 4, 41, "south"), (12, 4, 41, "south"), (3, 3, 36, "west"), (15, 3, 36, "east")]
    plumb(ship, "steam", outlets, jets, inside=hull.body.room, dear=aisle)
    for x in both(6):                                             # the counter closed round each jet, and under its pipe
        for at, y in ((x - 1, 4), (x + 1, 4), (x, 5), (x, 3)):
            ship.set(at, y, 41, "dark_oak_planks")
        ship.set(x, 3, 40, "dark_oak_planks")
        ship.set(x + (1 if x > MID else -1), 4, 40, "dark_oak_planks")
        for at, toward in ((x - 1, "east"), (x + 1, "west")):
            ship.set(at, 3, 41, "dark_oak_stairs", facing=toward, half="top")
            if (at, 3, 40) not in ship.cells:
                ship.set(at, 3, 40, "dark_oak_stairs", facing=toward, half="top")
    ship.put(MID, HOLD + 2, 37, "stabiliser")
    for x in both(7):
        ship.put(x, HOLD + 2, 37, "hull_lantern")
    ship.put(MID + 2, HOLD + 2, 27, "panel")
    for x in both(4):                                             # a loop of brass conduit on each wall, round the middle porthole
        for z in range(28, 33):
            ship.put(x, 4, z, "conduit")
        for y in (5, 6, 7):
            ship.put(x, y, 28, "conduit")
            ship.put(x, y, 32, "conduit")
    ship.put(13, HOLD + 1, 27, "barrel", facing="north")
    ship.put(13, HOLD + 1, 28, "crafting_table")
    for y in (DECK - 1, DECK - 2):
        ship.put(MID, y, 27, "chain")
    ship.put(MID, DECK - 3, 27, "lamp", hanging="true")
    for x in both(4):
        ship.put(x, DECK - 1, 30, "lamp", hanging="true")


def gallery(ship):
    """The engine gallery, level with the gun deck: a door beside the galley, a walk along the starboard side of the engine, and a ladder down."""
    door(ship, 12, TWEEN + 1, ENGINES, "south", "dark_oak")
    for y in (HOLD + 2, HOLD + 3, TWEEN):                         # the post the ladder hangs on
        ship.put(14, y, 33, "stripped_dark_oak_log")
    for z in range(ENGINES + 1, 35):
        for x in range(11, 15):
            if (x, TWEEN, z) in ship.cells:
                continue
            if z in (30, 34):
                ship.put(x, TWEEN, z, "stripped_dark_oak_log", axis="x")
            else:
                ship.put(x, TWEEN, z, "dark_oak_slab", type="top")
    ladder(ship, 13, HOLD + 1, TWEEN, 33, "west")
    rails(ship, [(11, z) for z in range(ENGINES + 1, 35)] + [(x, 34) for x in (12, 13, 14)], TWEEN + 1)
    ship.put(12, TWEEN - 1, 30, "lamp", hanging="true")


def framed(ship, z, y0, y1, infill="dark_oak_planks"):
    """Dresses a bulkhead as framing: a post either side of the middle bay and every third column beyond, and panels of `infill` between."""
    for (x, y, row), cell in list(ship.cells.items()):
        if row == z and y0 <= y <= y1 and cell[0] == "minecraft:dark_oak_planks":
            ship.set(x, y, z, "stripped_dark_oak_log" if abs(x - MID) % 3 == 2 else infill)


def beams(ship, hull, y, rows, name):
    """Deck beams: a half block deep under the ceiling, from side to side of the hull at each of `rows`."""
    for x, z in sorted(hull.level(y)):
        if z in rows and (x, y, z) not in ship.cells and (x, y + 1, z) in ship.cells:
            ship.put(x, y, z, name, type="top")


def hold(ship, hull):
    """The hold, parted into bays by posts along the sides: barrels stacked to port, the bays to starboard left clear for the crew's own chests, the
    sailmaker's corner by the bars, and beyond them the cell for prisoners in the bow."""
    for z in (15, 16, 20, 21, 23, 24):
        for y in (1, 2):
            ship.put(min(x for x, row in hull.level(y) if row == z and (x, y, z) not in ship.cells), y, z, "barrel", facing="east")
    for z in (20, 24):
        ship.put(5, 2, z, "barrel", facing="up")
    for y in (1, 2, 3):
        for x, z in sorted(hull.level(y)):
            if z == CREW and (x, y, z) not in ship.cells:
                ship.put(x, y, z, "iron_bars")
    door(ship, MID, HOLD + 1, CREW, "south", "dark_oak")
    for z in (11, 12):
        ship.put(7, HOLD + 1, z, "dark_oak_slab")
    for z in (11, 12):
        ship.put(11, HOLD + 1, z, "hay")
    for x in both(8):
        ship.put(x, TWEEN - 1, 10, "chain")
    for x in both(5):                                             # the posts of the bays
        for z in (18, 22):
            for y in (2, 3):
                ship.put(x, y, z, "stripped_dark_oak_log")
    for z in (20, 24):
        ship.put(14, 2, z, "hull_lantern")
    ship.put(12, HOLD + 1, 15, "loom", facing="west")             # the sailmaker's corner, with the wool for her fins
    for x, y, z, wool in ((13, 2, 15, "red_wool"), (13, 2, 16, "black_wool"), (12, 1, 16, "red_wool")):
        ship.put(x, y, z, wool)
    for x, z in ((MID, 11), (MID, 14), (MID, 20), (MID, 24)):
        ship.put(x, TWEEN - 1, z, "lamp", hanging="true")
    beams(ship, hull, TWEEN - 1, (14, 18, 22), "dark_oak_slab")
    framed(ship, ENGINES, HOLD + 1, TWEEN - 1, "spruce_planks")


def crew_quarters(ship):
    """The crew's quarters in the bow, under the glass of the fore hatch: four bunks, a locker between each two, and a runner down the middle."""
    feet = TWEEN + 1
    for x in both(7):
        bunk(ship, x, feet, 9, "north", "red")
        ship.put(x, feet, 10, "barrel", facing="up")
        ship.put(x, feet + 1, 10, "candle", candles=2)
        ship.put(x + (1 if x < MID else -1), feet, 7, "barrel", facing="south")
    for x in both(6):
        bunk(ship, x, feet, 12, "north", "red")
    ship.put(MID, feet, 7, "bookshelf")
    ship.put(MID, feet + 1, 7, "hull_lantern")
    for z in range(8, CREW):
        ship.put(MID, feet, z, "red_carpet")
    door(ship, MID, feet, CREW, "south", "dark_oak")
    ship.put(MID, DECK - 1, 12, "lamp", hanging="true")


def gun_deck(ship, hull):
    """The gun deck, open from side to side: a brass race in the floor behind each gun, its powder barrels to hand, and the mess table between
    the two under a window on the engine. Along the bulkhead are the armory to port, the galley to starboard, and between them the ladder to the
    bridge and the door of the engine gallery."""
    feet = TWEEN + 1
    for x in both(1):
        for z in (GUNS - 1, GUNS, GUNS + 1):
            ship.set(x, TWEEN, z, "brass")
        for z in (GUNS - 1, GUNS + 1):                            # the gunner's rails: the port is open to the floor on both sides of the gun
            ship.put(x, feet, z, "railing")
    for x in both(2):
        ship.put(x, DECK - 1, GUNS, "lamp", hanging="true")
    for x in both(3):
        for z in (GUNS - 3, GUNS + 3):
            ship.put(x, feet, z, "barrel", facing="up")
    for x in both(5):
        for z in (14, 16):
            ship.put(x, feet, z, "barrel", facing=inboard(x))
    for x in both(7):
        for z in (15, 16, 17):
            ship.put(x, feet, z, "railing")
    for z in (22, 23, 24):
        ship.put(8, feet, z, "dark_oak_stairs", facing="west")
        ship.put(9, feet, z, "dark_oak_slab", type="top")
        ship.put(10, feet, z, "dark_oak_stairs", facing="east")
    ship.put(9, feet + 1, 23, "candle", candles=3)
    for x, what in ((4, "smithing_table"), (5, "grindstone"), (6, "fletching_table"), (7, "crafting_table"), (13, "smoker"), (14, "furnace")):
        ship.put(x, feet, 25, what, **({} if what.endswith("table") else {"facing": "north"}))
    for x in (4, 5, 13, 14):
        ship.put(x, DECK - 1, 25, "barrel", facing="north")
    for x in both(6):
        ship.put(x, DECK - 1, 23, "lamp", hanging="true")
    for z in (CREW, ENGINES):
        framed(ship, z, feet, DECK - 1)
    for x in (8, 9, 10):
        ship.set(x, feet + 1, ENGINES, "canopy")
    ship.set(12, feet + 1, CREW, "target")
    beams(ship, hull, DECK - 1, (14, 21), "spruce_slab")


def great_cabin(ship):
    """The great cabin, sunk into the stern between the main deck and the poop: the map table under the skylight, the captain's bunk to port, books
    and log to starboard, the trophies of her hunts on the fore wall, and the plunder on show in the stern window."""
    feet = CABIN + 1
    for x in range(7, 12):
        for z in (38, 39, 40, 41):
            if (x, z) not in ((MID, 39), (MID, 40)):
                ship.put(x, feet, z, "red_carpet" if 7 < x < 11 and z != 41 or x == MID else "black_carpet")
    ship.put(MID, feet, 39, "chart_table")
    ship.set(MID, feet, 40, "seat", facing="north")
    ship.set(MID, feet, 43, "brass")
    ship.put(MID, feet + 1, 43, "chest", facing="north")
    for x in both(8):
        ship.put(x, feet, 43, "hull_lantern")
    bunk(ship, 5, feet, 39, "north", "red")
    ship.put(5, feet, 40, "barrel", facing="up")
    ship.put(5, feet + 1, 40, "candle", candles=3)
    for z in (38, 39, 40):
        ship.put(13, feet, z, "bookshelf")
    ship.put(13, feet, 37, "barrel", facing="west")
    ship.put(13, feet, 41, "lectern", facing="west")
    ship.put(MID, POOP - 1, 37, "lamp", hanging="true")
    framed(ship, STERN, feet, POOP - 1, "mangrove_planks")
    for x, design in ((6, "dragon"), (12, "automaton")):
        ship.put(x, feet + 1, 37, "figurehead", design=design, facing="south")
    for x in both(7):
        ship.put(x, POOP - 1, 37, "black_wall_banner", facing="south")


def fin(ship, y0, y1, lead, trail, ribs):
    """A fin of sail one block thick on the center line, from y0 up to y1. `lead` and `trail` give the real row of its edges at a height: a raked
    mast of dark oak runs up the leading edge and brass down the trailing one. `ribs` are the rows of the battens that stand between foot and mast."""
    def paint(x, y, z):
        a, b = lead(y + .5), trail(y + .5)
        if z + .5 < a + 1:
            return "dark_oak"
        if z + 1.5 > b:
            return "brass+"
        return "dark_oak_wood" if z in ribs else "red_wool"

    def sail(x, y, z):
        return MID <= x <= MID + 1 and y0 <= y <= y1 and lead(y) <= z <= trail(y)
    rows = [f(y / 4) for f in (lead, trail) for y in range(int(y0 * 4), int(y1 * 4) + 1)]
    form(ship, sail, (MID, math.floor(y0), math.floor(min(rows))), (MID, math.ceil(y1) - 1, math.ceil(max(rows))), paint, hollow=False, upright=.6)


def sails(ship):
    """The two fins on their boom: the fore one on a mast that carries on the line of the stem, the main one on a gallows over the stairs."""
    for z in (*range(7, 21), 28, 29):
        ship.set(MID, 13, z, "dark_oak_slab", type="top")
    for y, z, name, props in ((11, 5, "brass", {}), (12, 5, "dark_oak_stairs", dict(facing="south")), (12, 6, "dark_oak_planks", {}),
                              (13, 6, "dark_oak_planks", {}), (13, 7, "dark_oak_stairs", dict(facing="north", half="top"))):
        ship.set(MID, y, z, name, **props)
    for x in both(7):                                             # the gallows: a post either side of the stairs' head, a beam, a knee in each corner
        for y in range(DECK + 1, 13):
            ship.set(x, y, 14, "stripped_dark_oak_log")
        ship.set(8 if x < MID else 10, 12, 14, "dark_oak_stairs", facing="west" if x < MID else "east", half="top")
    for x in range(7, 12):
        ship.set(x, 13, 14, "stripped_dark_oak_log", axis="x")
    for z in (10, 14, 18):
        ship.set(MID, 13, z, "stripped_dark_oak_log", axis="z")
        ship.put(MID, 12, z, "lamp", hanging="true")
    fin(ship, 14, 22.6, curve((14, 6.4), (15, 7.0), (17, 8.5), (19, 10.5), (21, 13.2), (22.6, 16.4)),
        curve((14, 15.4), (15, 14.5), (16.5, 14.0), (18, 14.1), (20, 14.8), (21.5, 15.8), (22.6, 16.8)), (11,))
    fin(ship, 14, 26, curve((14, 15.6), (16, 16.7), (18, 18.1), (20, 19.9), (22, 22.2), (24, 25.2), (26, 29.4)),
        curve((14, 30), (15, 28.8), (16, 27.9), (17.5, 27.1), (19, 26.8), (21, 26.9), (23, 27.7), (24.5, 28.8), (26, 30.4)), (19, 23))
    for y, z in ((25, 29), (21, 15), (9, 4)):                     # a lantern swinging from the tip of each fin, and one under the eagle
        ship.set(MID, y, z, "brass")
        ship.put(MID, y - 1, z, "lamp", hanging="true")
    ship.put(MID, 26, 29, "pennant")


def skeg(ship, hull):
    """The third fin, small, under the counter: its foot runs aft from the keel to a point, and the rudders hang on its trailing edge."""
    for x, y, z in list(hull.body.skin):                          # the hull meets it in whole blocks
        if x == MID and 36 < z < 43 and y < 6:
            ship.set(x, y, z, "dark_oak_planks")
    for y in range(5):
        for z in range(36, 43):
            if (MID, y, z) not in ship.cells and y + .5 < hull.keel(z + .5) + .5:
                ship.set(MID, y, z, "brass" if z == 42 else "dark_oak_planks" if y == 0 else "red_wool")
    for z in (34, 35):                                            # the keel strip runs into its foot
        ship.set(MID, 0, z, "brass")
    ship.set(MID, 0, 43, "oak_stairs", facing="north")
    for y in (2, 3):
        ship.set(MID, y, 43, "rudder")


def conning_tower(ship):
    """The bridge: a low lens of armor with slits at the height of the eye. The boom runs into its roof from ahead and out of it to the funnel."""
    wide = {21: 1, 22: 2, 23: 3, 24: 3, 25: 3, 26: 3, 27: 2}
    plan = {(x, z) for z, half in wide.items() for x in range(MID - half, MID + half + 1)}
    edge = {(x, z) for x, z in plan if any((x + dx, z + dz) not in plan for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))}
    lay(ship, plan, BRIDGE, "dark_oak_planks")
    for x, z in edge:
        for y, name in ((9, "armour"), (10, "armour"), (12, "brass")):
            ship.set(x, y, z, name)
        if z in (22, 27):
            ship.set(x, 11, z, "armour")
    lay(ship, plan - edge, 13, "black")
    for x, z in edge:
        if (x, 13, z) not in ship.cells:
            ship.set(x, 13, z, "deepslate_tile_stairs", facing="south" if z == 21 else "north" if z == 27 else inboard(x))
    crown = {(x, z) for x, z in plan - edge if x != MID and 22 < z < 26}
    for x, z in crown:                                            # a second tier, along the foot of the fin
        ship.set(x, 14, z, "deepslate_tile_slab")
    bridge(ship, MID, BRIDGE + 1, 22, telegraph=1, panel=(MID - 1, BRIDGE + 1, 22), chart=(7, BRIDGE + 1, 25, "east"))
    ship.put(11, BRIDGE + 1, 24, "seat", facing="west")
    ladder(ship, 11, TWEEN + 1, BRIDGE, 25, "north")              # down to the gun deck, by the door of the engine gallery
    ship.put(11, BRIDGE + 1, 26, "lectern", facing="west")        # the log, and the signal locker across from it
    ship.put(7, BRIDGE + 1, 26, "barrel", facing="up")
    ship.put(7, BRIDGE + 2, 26, "candle", candles=2)
    for z in (24, 25, 26):
        for x in (8, MID, 10):
            ship.put(x, BRIDGE + 1, z, "red_carpet" if x == MID else "black_carpet")
    ship.put(MID, 12, 25, "lamp", hanging="true")
    ship.put(MID, BRIDGE + 1, 20, "bell", facing="north")
    ship.put(5, 12, 24, "red_light", facing="west")
    ship.put(13, 12, 24, "green_light", facing="east")
    door(ship, MID, BRIDGE + 1, 27, "north", "dark_oak")
    ship.set(MID, DECK + 1, 28, "dark_oak_stairs", facing="north")


def smoke(ship):
    """The funnel over the engine: black, with a crimson band between two brass collars, a rounded cap and a blow-off pipe up each corner."""
    funnel(ship, MID, DECK - 1, 18, 31, lip="slim")
    for x in (MID - 1, MID, MID + 1):
        for z in (30, 31, 32):
            if (x, z) == (MID, 31):
                continue
            corner = x != MID and z != 31
            for y in (15, 17):
                ship.set(x, y, z, "brass")
            ship.set(x, 18, z, "deepslate_tile_stairs", facing="south" if z == 30 else "north" if z == 32 else inboard(x))
            if corner:
                for y in range(DECK + 1, 15):
                    ship.put(x, y, z, "smokestack")
            ship.set(x, 16, z, "red")


def margin(ship, y, rows):
    """Lays a border of paler planks round a deck of dark oak, one cell wide, wherever it meets the ship's side."""
    deck = {(x, z) for (x, level, z), cell in ship.cells.items() if level == y and z in rows and cell[0] == "minecraft:dark_oak_planks"}
    for x, z in deck:
        if any(ship.at(x + dx, y, z + dz) == "skydock:riveted_plating" for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            ship.set(x, y, z, "spruce_planks")


def main_deck(ship):
    """The clamp and the glass hatch in the bows, the stair hatch under the boom, a searchlight in each bay, benches beside the bridge, a skylight
    over the engine to either side of the funnel, rails, and a net down each side abaft the gun."""
    feet = DECK + 1
    ship.put(MID, feet, 8, "clamp")
    for x, z in ((8, 7), (MID, 7), (10, 7), (MID, 6)):            # the lookout's place in the eyes of the ship, a step up on either side of the clamp
        ship.put(x, feet, z, "dark_oak_planks")
    for x in both(8):
        ship.put(x, feet, 8, "dark_oak_stairs", facing="north")
    for x in both(7):                                             # the deck stores, in the corners either side of the bridge's front
        ship.put(x, feet, 21, "barrel", facing="up")
    for x in both(5):                                             # the watch's benches, in the lee of the bridge
        for z in (23, 24, 25):
            ship.put(x, feet, z, "dark_oak_stairs", facing=inboard(x))
    for x in (8, 9, 10):
        for z in (10, 11, 12):
            ship.set(x, DECK, z, "canopy")
    for x in (*both(5), *both(6)):
        for z in (29, 30, 31):
            ship.set(x, DECK, z, "canopy")
    margin(ship, DECK, range(7, 33))
    rails(ship, [(x, z) for x in both(7) for z in (17, 18, 19, 20)] + [(x, 20) for x in (8, 9, 10)], feet)
    for x in both(2):
        ship.put(x, feet, GUNS, "searchlight", facing="west" if x < MID else "east")
    for x in both(0):
        for y in range(0, DECK + 1):
            ship.set(x, y, GUNS + 2, "net", facing="west" if x == 0 else "east")
    for (x, y, z), cell in list(ship.cells.items()):              # the half steps of the sheer give way to the rail
        if y == feet and 10 < z < STERN and cell[0] == "minecraft:oak_slab":
            ship.remove(x, y, z)
    deck = {(x, z) for (x, y, z), cell in ship.cells.items() if y == DECK and 7 < z < 36 and cell[0] != "skydock:rope_net"}
    deck |= {(x, z) for x in range(MID - 2, MID + 3) for z in (*range(STAIRS - 2, STAIRS + 2), 31, 33, 34, 35)}      # the stairs, funnel and well too
    ways = {(at, GUNS + 2) for at in (*both(1), *both(2))}        # the head of each net stays open
    rails(ship, {(x, z) for x, z in edge_cells(deck) if 8 < z < 34}, feet, gaps=ways)


def poop(ship):
    """The poop: a herb garden round the taffrail, the great cabin's skylight in the middle, and a bench under the rail over the well."""
    feet = POOP + 1
    ship.put(5, feet, 38, "composter")
    ship.put(13, feet, 38, "barrel", facing="up")
    beds = {(x, z) for a, z in ((5, 39), (6, 39), (5, 40), (6, 40), (6, 41), (7, 41), (7, 42), (7, 43)) for x in both(a)}
    beds |= {(x, z) for x in (8, 9, 10) for z in (42, 43)}
    for x, z in ((7, 40), (11, 40), (8, 41), (10, 41)):           # a post in each inner corner of the beds, panels between
        ship.put(x, feet, z, "stripped_dark_oak_log")
    garden(ship, beds, feet, rim="dark_oak_trapdoor",
           blooms=[(x, z, name) for a, z, name in ((5, 39, "poppy"), (6, 41, "oxeye_daisy"), (7, 43, "red_tulip")) for x in both(a)])
    for x in (8, 9, 10):
        for z in (38, 39):
            ship.set(x, POOP, z, "canopy")
    rails(ship, [(x, STERN) for x in range(7, 12)], feet)
    for x in (8, 9, 10):                                          # the bench, looking aft over the beds
        ship.put(x, feet, STERN + 1, "dark_oak_stairs", facing="north")
    for x in both(7):                                             # a newel with a lantern on it, either side of the well
        ship.put(x, DECK + 1, 35, "stripped_dark_oak_log")
        ship.put(x, DECK + 2, 35, "hull_lantern")
    rails(ship, [(x, 34) for x in both(7)], DECK + 1)
    for x in both(8):
        ship.put(x, feet + 1, 44, "hull_lantern")
    ship.put(MID, feet + 1, 44, "red_banner", rotation="0")
    ship.put(MID, CABIN, 44, "nameplate")
    ship.put(MID, 10, 4, "figurehead")
