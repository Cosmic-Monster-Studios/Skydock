"""The Magpie, a thief of a pirate scout, drawn as the bird she is named for, wings up and off with the loot: a black head with a hooked iron beak,
gold in its teeth and a stolen lamp hung from its tip; a red scarf round the neck; a white breast; wings of teal and white, edged in black, raised on
either side; and a long teal tail hung with rags, under a red pennant. A cradle of timbers on her deck carries her one patched black gasbag, roped and
hooped, with a skull for its nose and a lantern burning in each eye. Most of what she is made of was somebody else's first.

The deck lies open under the gasbag. The hoard is heaped in her head, under the crown, with the loot chest in the middle of it. Behind the neck stands
a gun in either shoulder with a gate beside each gunner, and aft of them, one step up, the helm behind its shield of armor. The stair goes down from
beside the hoard, aft under the neck, and lands in the crew's den: two berths in the swell of the hull, a dice table, a still on the stove, and at the
far end the small steam engine, under the rump and its funnel. The powder lies in the forepeak, behind the stair. The steam goes down the boom of the
tail to the jets."""
from shipkit import *

W, L = 15, 29
CX, MID = 7.5, 7                                                  # the ship's middle, and its middle column
HOLD, DECK, PERCH, RUMP = 0, 4, 5, 6                              # the floors: the hold, the deck, the helm's perch, the roof over the engine
NECK, GUNS, DAVITS, HELM, ENGINE = 8, 11, 13, 14, 17              # rows: the neck, the guns, the after posts, the helm, the engine's controls
HATCH = 8                                                         # the column of the hatch and its stair, a step off the middle
FRAMES = (10, 14)                                                 # the rows of the frames that show in the den
RUNNER = 8                                                        # the height of the timbers under the gasbag
LASHINGS = (5, 9, 13)                                             # the rows of the gasbag's hoops

FAMILIES.update({
    "ink": ("black", "polished_blackstone_stairs", "polished_blackstone_slab"),
    "iron": ("polished_andesite", "polished_andesite_stairs", "polished_andesite_slab"),
})

# The port wing by its rows from the root up, a feather to every other row: height -> the column it stands in, the column of the row over it, and
# its first and last rows.
WING = {5: (3, 3, 13, 20), 6: (3, 2, 13, 21), 7: (2, 2, 14, 21), 8: (2, 1, 15, 22), 9: (1, 1, 16, 22), 10: (1, 1, 17, 24), 11: (1, 0, 18, 23),
        12: (0, 0, 19, 25), 13: (0, 0, 20, 24)}
WINGTIP = max(WING)
# The tail from above, the bow at the top: t teal, k the black tips of its feathers.
TAIL = """
.ttttttt.
.ttttttt.
.ktttttk.
..ttttt..
..ttttt..
..ktttk..
...ttt...
...kkk...
....k....
"""
# The skull on the gasbag's nose, seen from ahead, from the crown down to the teeth: w white, k black, l a lantern in a black socket.
SKULL = """
wwwwwww
wwwwwww
wkkwkkw
wklwlkw
kwwkwwk
.wkwkw.
"""
# The pennant from its staff aft, torn along its lower edge.
PENNANT = """
rrrrrrr
rrrrrr.
rr.r...
"""
# The rug in the den, the bow at the top: r red, k black; a dot where the table and its stools stand.
RUG = """
kkkkk
krrrk
..rrk
..rrk
"""


def build(steam=False):
    ship = Ship("pirate_magpie", "scout", (W, 15, L), unlock="npc")
    hull = lay_hull(ship)
    head(ship)
    scarf(ship)
    wings(ship)
    tail(ship)
    decks(ship, hull)
    engine_room(ship, hull)
    bag = gasbag(ship)
    rigging(ship)
    guns(ship)
    helm(ship)
    hoard(ship)
    hatch(ship)
    forepeak(ship)
    den(ship, hull)
    lamps_and_pennant(ship)
    gas(ship, bag.room, 1.35)
    light(ship)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, W - 1 - x


class Bird(Hull):
    """A hull with a bird's lines: round under its widest height, upright over it, and closed over the brow by a crown."""
    waist = staticmethod(curve((4, 4.2), (7, 4.4), (11, 3.8), (17, 4.0), (25, 4.8)))
    crown = staticmethod(curve((4, 6.0), (4.6, 6.8), (5, 7)))

    def _width(self, y, z):
        if not self.z0 <= z <= self.z1 or y < self.keel(z):
            return -1
        beam, waist, power = self.beam(z), self.waist(z), self.section(z)
        if y < waist:
            return max(.5, beam * (1 - ((waist - y) / (waist - self.keel(z))) ** power) ** (1 / power))
        if z >= 5.1:
            return beam
        crown = self.crown(z)
        return -1 if y >= crown else max(.5, beam * (1 - ((y - waist) / (crown - waist)) ** 3) ** (1 / 3))


def lay_hull(ship):
    """The body: a round head, a pinched neck, broad shoulders for the guns, and a rump that draws out into the boom of the tail. Black plating,
    with the white breast and flanks of the bird, and a porthole on either side of the hold and of the engine."""
    hull = Bird(CX, 4, 25,
                beam=curve((4, 2.5), (5, 3.3), (6.5, 3.6), (8, 3.5), (9.4, 3.6), (11, 4.4), (13, 4.5), (15, 4.0), (17, 3.6), (20, 3.4), (21, 2.6),
                           (22, 1.6), (25, 1.5)),
                keel=curve((4, 2.1), (5, 1.5), (7, .8), (9, .2), (10, 0), (15, 0), (17, .4), (19, 1.0), (21, 2.0), (23, 3.0), (25, 3.4)),
                sheer=curve((4, 7), (8, 7), (9.4, 6.2), (10.5, 6), (12.5, 6), (14, 7), (20, 7), (21.5, 6), (25, 6)),
                section=curve((4, 2.4), (9, 2.2), (13, 2.8), (18, 3.2), (25, 2.6)))

    def plumage(x, y, z):
        if z in (NECK, NECK + 1):
            return "red_wool"
        return "cloud" if z > NECK and ((z - 12.7) / 5.4) ** 2 + ((y - 1.1) / 3.4) ** 2 < 1 else "ink"
    hull.draw(ship, plumage)
    for x in both(6):                                             # the corners under the rump, closed over the steam pipe
        ship.set(x, 2, 21, "polished_blackstone_stairs", facing="north", half="top")
    for x in both(4):
        for z in (ENGINE - 1, ENGINE + 2):
            ship.set(x, 3, z, "porthole")
    return hull


def head(ship):
    """The beak, an iron ram arched and hooked like the bird's, with gold in its teeth and a lamp on a chain from its tip; a porthole for either eye
    under a slanting brow of brass; and over the hoard a narrow cowl, for the crown of the head."""
    for x, y, z in ((6, 4, 3), (7, 4, 3), (8, 4, 3), (7, 5, 3), (7, 2, 3), (7, 4, 2), (7, 4, 1), (7, 3, 0)):
        ship.set(x, y, z, "iron")
    for x, y, z in ((6, 5, 3), (8, 5, 3), (7, 5, 2), (7, 4, 0)):
        ship.set(x, y, z, "polished_andesite_stairs", facing="south")
    for x, y, z in ((6, 2, 3), (8, 2, 3), (7, 2, 2)):
        ship.set(x, y, z, "polished_andesite_stairs", facing="south", half="top")
    ship.set(MID, 5, 1, "polished_andesite_slab", type="bottom")
    for x, inward in zip(both(6), ("east", "west")):
        ship.set(x, 4, 2, "polished_andesite_stairs", facing=inward)
        ship.set(x, 3, 2, "gold_block")
    for x, z in ((7, 2), (6, 3), (7, 3), (8, 3)):
        ship.set(x, 3, z, "black")
    ship.set(MID, 2, 0, "chain")
    ship.set(MID, 1, 0, "hull_lantern")
    for x, inward in zip(both(4), ("east", "west")):
        ship.set(x, 5, 6, "porthole")
        for y, z in ((5, 5), (6, 6), (6, 7)):
            ship.set(x, y, z, "brass")
        ship.set(x, 6, 5, "polished_blackstone_stairs", facing=inward)
    for x in range(6, 9):
        ship.set(x, 6, 4, "polished_blackstone_stairs", facing="south")
        for z in (5, 6):
            ship.set(x, 7, z, "polished_blackstone_slab", type="bottom")


def scarf(ship):
    """The scarf, wound thick round her neck, a block proud of the hull."""
    for z in (NECK, NECK + 1):
        for x, heights in ((3, range(2, 6)), (4, (1,)), (5, (0,))):
            for y in heights:
                for side in both(x):
                    ship.set(side, y, z, "red_wool")


def wings(ship):
    """The wings, raised beside the gasbag and swept back, clear of the guns: teal by the body, white beyond, every feather edged in black and
    tapered at its tip, the leading edge drawn in stairs as one raked line; and a running light on each wingtip."""
    feathers = {}
    for y, (column, above, first, last) in WING.items():
        for x in {column, above}:
            start = first if x == column else WING[y + 1][2]
            for z in range(start, last + 1):
                edge = z == start or z > last - (1 if y < 9 else 2) or y == WINGTIP
                feathers[x, y, z] = "polished_blackstone" if edge else "warped_planks" if y < 9 else "white_wool"
    for (x, y, z), block in feathers.items():
        slope = {}
        if (x, y, z - 1) not in feathers and (x, y + 1, z) not in feathers:
            block, slope = "polished_blackstone_stairs", {"facing": "south"}
        elif (x, y, z + 1) not in feathers and (x, y - 1, z) not in feathers:
            block, slope = "polished_blackstone_stairs", {"facing": "north", "half": "top"}
        for side in both(x):
            if (side, y, z) not in ship.cells:
                ship.set(side, y, z, block, **slope)
    for x, name in zip(both(0), ("red_light", "green_light")):
        ship.put(x, WINGTIP + 1, WING[WINGTIP][2] + 1, name)


def tail(ship):
    """The tail, feather by feather, rising toward its tip, over the boom that carries the steam pipe; rags of other ships' flags streaming from
    the ends of the feathers, a lantern on the tip, and her name at the end of the boom."""
    cloth = {"k": ("polished_blackstone", "polished_blackstone_slab"), "t": ("warped_planks", "warped_slab")}
    rise = lines((21.4, RUMP + 1), (28, RUMP + 2.4))
    for z, row in enumerate(TAIL.split(), ENGINE + 3):
        top, half = divmod(round(2 * rise(z)), 2)
        for x, c in enumerate(row, 3):
            if c != ".":
                ship.set(x, top - 1, z, cloth[c][0])
                if half:
                    ship.set(x, top, z, cloth[c][1], type="bottom")
    for column, y, z in ((4, 6, 23), (6, 7, 28)):
        for x in both(column):
            ship.set(x, y, z, "red_wall_banner", facing="south")
    ship.set(MID, 8, 28, "hull_lantern")
    ship.put(MID, 5, 25, "nameplate", facing="south")


def decks(ship, hull):
    """The floors, the deck mended here and there with a plank of another wood."""
    hull.floor(ship, DECK, "dark_oak_planks", lambda x, z: 5 <= z <= HELM)
    hull.floor(ship, PERCH, "dark_oak_planks", lambda x, z: HELM <= z < ENGINE)
    hull.floor(ship, RUMP, "black", lambda x, z: z >= ENGINE)
    hull.floor(ship, HOLD + 1, "dark_oak_planks", lambda x, z: z >= ENGINE - 1 or z <= NECK + 1)
    for x, z, wood in ((6, 7, "mangrove"), (6, 9, "spruce"), (4, 11, "mangrove"), (7, 11, "birch"), (5, 12, "spruce"), (9, 12, "mangrove"),
                       (7, 13, "spruce")):
        ship.set(x, DECK, z, wood + "_planks")


def engine_room(ship, hull):
    """The small steam engine with its bunker beside the controls, the pipe down the boom to the jets, the last of them in a brass collar, and
    the teal hump of the rump at the foot of the funnel. Before the engine, a step up from the den with a cask at either end, a smith's bench, and a
    lamp over the engineer; behind the bunker, his own share of the loot."""
    outlets = drive(ship, "steam_engine_small", 6, 2, ENGINE)
    store(ship, "steam", 9, 2, ENGINE)
    ship.remove(6, 2, ENGINE + 3)
    hull.body.room.add((6, 2, ENGINE + 3))
    plumb(ship, "steam", outlets, [(7, 4, 24, "south"), (6, 4, 22, "west"), (8, 4, 22, "east")], inside=hull.body.room)
    for x, y in ((6, 4), (8, 4), (7, 3)):
        ship.set(x, y, 24, "brass")
    for x in range(5, 10):
        for z in range(ENGINE, ENGINE + 4):
            if x in (5, 9) or z in (ENGINE, ENGINE + 3):
                side = "east" if x == 5 else "west" if x == 9 else "south" if z == ENGINE else "north"
                ship.set(x, RUMP + 1, z, "warped_stairs" if z > ENGINE else "polished_blackstone_stairs", facing=side)
            else:
                ship.set(x, RUMP + 1, z, "black")
    funnel(ship, MID, RUMP + 1, 10, ENGINE + 1, lip="slim")
    ship.remove(MID, RUMP, ENGINE + 1)
    for x in range(6, 9):
        ship.set(x, HOLD + 1, ENGINE - 2, "dark_oak_stairs", facing="south")
    for x in both(5):
        ship.put(x, HOLD + 1, ENGINE - 2, "barrel", facing="up")
    ship.put(5, 2, ENGINE - 1, "smithing_table")
    ship.put(8, 4, ENGINE - 1, "lamp", hanging="true")
    ship.put(9, 2, ENGINE + 2, "waxed_copper_block")
    ship.put(9, 3, ENGINE + 2, "candle")


def gasbag(ship):
    """The gasbag, nose up and sagging toward the stern: black cloth, torn here and there, with white patches to starboard and on top, a strip of
    somebody's carousel to port, and the skull on its nose."""
    axis = curve((2, 12.1), (9, 12.0), (16.5, 11.2))
    skull = {(x, y): c for y, row in zip(range(14, 8, -1), SKULL.split()) for x, c in enumerate(row, 4)}

    def inside(x, y, z):
        t = (z - 1.6) / 14.4
        if not 0 < t < 1:
            return False
        k = (1 - ((.42 - t) / .42) ** 3) ** .5 if t < .42 else (1 - ((t - .42) / .58) ** 2.2) ** .5
        return abs((x - CX) / (3.5 * k)) ** 2.2 + abs((y - axis(z)) / (3 * k)) ** 2.2 <= 1

    def cloth(x, y, z):
        if z in LASHINGS:
            return "stripped_spruce_wood"
        if z < LASHINGS[0]:
            return "black_wool" if skull.get((x, y), "w") in "kl" else "white_wool"
        if x > MID and z in (7, 8) and y > 12:
            return "white_wool"
        if x != MID and LASHINGS[1] < z < LASHINGS[2] and 10 <= y <= 12:
            return "red_wool" if x < MID and z % 2 == 0 else "white_wool"
        return "black_wool"
    bag = form(ship, inside, (3, 8, 0), (11, 15, 17), cloth, about=CX, smooth=False)
    tatter(ship, bag, 5, above=9, keep=(*range(LASHINGS[0]), *LASHINGS), rents=((10, 11, 11, 10, 11),))
    for (x, y), c in skull.items():
        if c in "kl" and y in (11, 12):                           # the sockets lie a block deep
            z = min(z for z in range(LASHINGS[0]) if (x, y, z) in ship.cells)
            ship.remove(x, y, z)
            ship.set(x, y, z + 1, "black_wool")
            bag.room.discard((x, y, z + 1))
            if c == "l":
                ship.set(x, y, z, "hull_lantern")
    for x, z in ((9, 10), (9, 11), (5, 11)):                      # the cells that hold her up show in the tears
        ship.put(x, 11, z, "lift")
    ship.put(6, 11, 11, "black_wool")                             # and cloth behind them, so that no sky shows through
    for x in both(5):                                             # the corners of the jaw rest on the ends of the timbers
        ship.set(x, RUNNER + 1, LASHINGS[0] - 1, "white_wool")
    return bag


def rigging(ship):
    """What carries the bag: a cradle of two long timbers on four stout posts, chains from its hoops to the gunwales, and a rope net over it."""
    for x in both(5):
        for z in range(4, DAVITS + 1):
            ship.put(x, RUNNER, z, "stripped_spruce_log", axis="z")
        for y in range(DECK + 1, RUNNER):
            ship.put(x, y, NECK, "stripped_spruce_log")
    for x in both(4):
        for y in range(DECK + 1, RUNNER + 1):
            ship.set(x, y, DAVITS, "stripped_dark_oak_log")
        mast(ship, x, 7, LASHINGS[0], name="chain")
        mast(ship, x, 6, LASHINGS[1], name="chain")
    for x, skin, facing in zip(both(3), both(4), ("west", "east")):
        for z in range(LASHINGS[0] + 1, LASHINGS[1]):
            for y in range(9, 14):
                if (skin, y, z) in ship.cells:
                    ship.put(x, y, z, "net", facing=facing)


def guns(ship):
    """A gun in each shoulder, its powder barrel within reach, and beside the gunner a gate in the side, to step across to a prize."""
    for x, crew, barrel, facing in zip(both(3), both(4), both(5), ("west", "east")):
        gun(ship, x, DECK + 1, GUNS, facing)
        gun_port(ship, x, DECK + 1, GUNS, facing)
        ship.put(barrel, DECK + 1, GUNS - 1, "barrel", facing="up")
        ship.put(crew, DECK + 1, GUNS + 1, "dark_oak_fence_gate", facing=facing)


def helm(ship):
    """The helm on its perch, behind a shield of stolen armor with a skull on it and a rail along its sides, the stair up to it, the captain's
    stolen chair with the chart table and the instruments at its elbow, a lamp, and a grindstone for cutlasses at the foot of the shield."""
    bridge(ship, MID, PERCH + 1, HELM, telegraph=1, chart=(5, PERCH + 1, HELM + 1, "east"))
    for x in both(4):
        for z in range(HELM, ENGINE):
            for y in (PERCH + 1, PERCH + 2):
                ship.set(x, y, z, "armour")
            ship.set(x, PERCH + 3, z, "dark_fence")
    for x, y in ((5, PERCH + 1), (6, PERCH + 1), (5, PERCH + 2)):
        ship.set(x, y, HELM, "armour")
    ship.set(5, PERCH + 2, HELM - 1, "skeleton_wall_skull", facing="north")
    ship.set(9, DECK + 1, HELM - 1, "dark_oak_stairs", facing="south")
    ship.set(MID, PERCH + 1, HELM + 2, "seat", facing="north")
    ship.put(5, PERCH + 2, HELM + 1, "panel", facing="east")
    ship.put(9, PERCH + 1, HELM + 2, "lamp")
    ship.put(5, DECK + 1, HELM - 1, "grindstone")


def hoard(ship):
    """The hoard, heaped in her head: the chest, with gold on either side of a pillar of amethyst behind it, a few candles, and a ship's bell on a
    lump of copper; a stolen brass lamp behind either eye; a searchlight on either side of the beak; and the clamp behind the neck."""
    ship.set(7, DECK + 1, 6, "chest", facing="south")
    for x, z, block in ((6, 5, "gold_block"), (7, 5, "amethyst_block"), (8, 5, "raw_gold_block"), (9, 7, "raw_copper_block")):
        ship.set(x, DECK + 1, z, block)
    ship.set(7, DECK + 2, 5, "amethyst_block")
    for x, candles in ((6, 3), (8, 2)):
        ship.set(x, DECK + 2, 5, "candle", candles=candles)
    ship.set(9, DECK + 2, 7, "bell", facing="west")
    for x in both(5):
        ship.set(x, DECK + 1, 6, "hull_lantern")
        ship.set(x, 6, 4, "searchlight", lit="true")
    ship.set(5, DECK + 1, 9, "clamp")


def hatch(ship):
    """The stair down to the den, from beside the hoard aft under the neck, and the leaves of its hatch standing open round it, each off another ship;
    casks stowed beside it, above and below, and a lamp to light the steps."""
    flight(ship, HATCH, HOLD + 1, GUNS - 1, "north", 4, "dark_oak_stairs", under="soffit")
    for z, wood in ((8, "cherry"), (9, "bamboo"), (10, "crimson")):
        ship.put(HATCH - 1, DECK + 1, z, wood + "_trapdoor", facing="west", open="true")
    ship.put(HATCH, DECK + 1, GUNS, "oak_trapdoor", facing="south", open="true")
    for y, z in ((2, 8), (2, 9), (DECK + 1, 9)):
        ship.put(HATCH + 1, y, z, "barrel", facing="west")
    ship.put(HATCH + 1, 3, 9, "lamp")


def forepeak(ship):
    """The powder, as far from the engine as it can lie, with a workbench beside it and a step up from the den."""
    for x, y, z in ((6, 2, 5), (7, 2, 5), (6, 3, 5), (5, 2, 7)):
        ship.put(x, y, z, "barrel", facing="south")
    ship.put(5, 3, 7, "lamp")
    ship.put(5, 2, 8, "crafting_table")
    for x in (6, 7):
        ship.set(x, HOLD + 1, 10, "dark_oak_stairs", facing="north")


def den(ship, hull):
    """The crew's den, her frames and a beam showing in the whitewash. A berth on either side under a porthole, with a locker and a candle at its
    head. To port the dice table, a plank on the grog cask, with a settle in the swell of the hull, two stools that never matched, and a figurehead
    over it off some better ship; to starboard a still on the stove, and two flags that were not given. A rug on the floor, and a lamp on either
    side."""
    for x, y, z in hull.body.ribs:
        if z in FRAMES and y <= DECK:
            ship.set(x, y, z, "stripped_dark_oak_log")
    for x in range(5, 10):
        ship.set(x, DECK, FRAMES[1], "stripped_dark_oak_log", axis="x")
    for x, side, colour, candles in zip(both(4), ("east", "west"), ("gray", "brown"), (1, 3)):
        inboard = 1 if x < MID else -1
        bunk(ship, x, HOLD + 2, 12, "north", colour)
        ship.put(x, HOLD + 1, 12, "barrel", facing=side)
        ship.set(x - inboard, 3, 12, "porthole")
        ship.set(x + inboard, HOLD + 1, 10, "barrel", facing="south")
        ship.put(x + inboard, HOLD + 2, 10, "candle", candles=candles)
    ship.put(4, HOLD + 1, 13, "dark_oak_stairs", facing="west")
    ship.put(5, HOLD + 1, 13, "barrel", facing="up")
    ship.put(5, HOLD + 1, 14, "spruce_slab", type="top")
    ship.put(5, HOLD + 2, 13, "stone_button", facing="east")
    ship.put(5, HOLD + 2, 14, "candle", candles=2)
    for z, stool in ((13, "birch"), (14, "mangrove")):
        ship.put(6, HOLD + 1, z, stool + "_slab")
    ship.put(5, HOLD + 3, 14, "figurehead", facing="east")
    ship.put(10, HOLD + 1, 13, "smoker", facing="west")
    ship.put(10, HOLD + 2, 13, "brewing_stand", has_bottle_0="true", has_bottle_1="true", has_bottle_2="true")
    for z, colour in ((14, "blue"), (15, "yellow")):
        ship.put(9, HOLD + 3, z, colour + "_wall_banner", facing="west")
    for x in (5, 10):
        ship.put(x, HOLD + 3, 13, "lamp", hanging="true")
    for z, row in enumerate(RUG.split(), 11):
        for x, c in enumerate(row, 5):
            if c != ".":
                ship.put(x, HOLD + 1, z, {"r": "red", "k": "black"}[c] + "_carpet")


def lamps_and_pennant(ship):
    """A lamp over the deck beside either gun, out of the pilot's view; a pair of lanterns at the root of the tail; and the pennant on its staff
    behind the funnel."""
    for x in both(5):
        ship.put(x, RUNNER - 1, GUNS, "lamp", hanging="true")
    for x in both(4):
        ship.put(x, RUMP + 1, 20, "hull_lantern")
    for y in range(RUMP + 1, 15):
        ship.set(MID, y, 21, "dark_fence")
    for y, row in zip((14, 13, 12), PENNANT.split()):
        for z, c in enumerate(row, 22):
            if c == "r":
                ship.set(MID, y, z, "red_wool")
