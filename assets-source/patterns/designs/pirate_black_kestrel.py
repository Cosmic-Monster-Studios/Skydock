"""The Black Kestrel: a pirate brig that hangs in the wind like a hawk before it drops.

A black hull with a hooked bill for a prow and two burning eyes, slung on masts and chains under a V of torn gasbags. From the bags spread
two ragged wings of black canvas on blood-red quills, their tips hanging as a hawk's do when she brakes; under her breast hang two
grapnels for talons, and behind the skull on her stern fans a barred tail.

Nets on both her sides climb from the ground to a gate in the parapet of the bridge, which is the roof of the castle, with benches behind
the funnel. Stairs on both sides go down from it to the gun deck in the waist, open under the wings: four cannons, two to a side. Forward
of the guns, behind the eyes, the crew sling their hammocks, and on the deck over them, up two more nets, are the searchlight, the mooring
clamp and the jolly boat. Aft of the guns a door leads into a hall round the top of the engine, with the armorer's bench and the stoker's
cot, and through it to the captain's den behind the skull. The hatch in the waist goes down to the mess and the powder store, with the brig
before them in the bow and the engine room behind them."""
from shipkit import *

W, H, L = 41, 20, 42
CX, MID = 20.5, 20                       # the ship's middle, and its middle column
HOLD, GUNS, TOP = 1, 5, 9                # the floors: the hold, the gun deck, and the deck over forecastle and castle
FORE, CASTLE, DEN = 13, 24, 30           # the bulkheads: aft of the forecastle, before the castle, before the captain's den
STERN = 36                               # the row of the transom
WAIST = plan_box(15, 25, 14, 14) | plan_box(15, 25, 23, 23) | plan_box(18, 22, 17, 21)      # the gun deck along the bulkheads and round the hatch


def build(steam=False):
    ship = Ship("pirate_black_kestrel", "brig", (W, H, L), unlock="npc")
    hull = lay_hull(ship)
    head(ship, hull)
    engine_room(ship, hull)
    hold(ship, hull)
    forecastle(ship, hull)
    gun_deck(ship)
    hall(ship)
    den(ship, hull)
    bridge_deck(ship)
    bags = gasbags(ship)
    tatter(ship, bags, 0, keep=HOOPS, rents=SLASHES)
    wings(ship, bags)
    tail(ship)
    boarding_nets(ship)
    rigging(ship)
    talons(ship)
    finery(ship)
    gas(ship, [{p for p in bags.room if p[0] < MID}, {p for p in bags.room if p[0] > MID}], 1.3)
    light(ship)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, W - 1 - x


def lay_hull(ship):
    """A deep breast under the forecastle, a low waist, and a castle that climbs to the skull, with a red line sweeping from bill to stern."""
    hull = Hull(CX, 4, STERN + 1, beam=curve((4, .6), (6, 2.2), (9, 4.3), (13, 5.9), (17, 6.4), (24, 6.4), (30, 6.0), (37, 5.4)),
                keel=curve((4, 8), (5, 6), (7.5, 3.7), (10.5, 1.9), (15, 1), (29, 1), (32, 1.6), (33.5, 3.6), (35, 4.4), (37, 4.8)),
                sheer=lines((4, 11.2), (8, 10.9), (12.4, 10.6), (13.4, 10.2), (14, 8), (23.4, 8), (24, 10.4), (30, 10.7), (37, 12.2)),
                section=curve((4, 1.3), (12, 2.2), (18, 4), (24, 6), (31, 6), (37, 3.4)))
    stripe = curve((4, 7.4), (9, 6.4), (14, 5.2), (20, 5), (26, 5.2), (33, 6.3), (37, 6.8))

    def planking(x, y, z):
        top = math.floor(hull.sheer(z + .5) - .3)
        if 14 <= z <= 23 and y in (4, 6, 7):
            return "armour"
        return "blackstone" if y >= top else "red+" if y == math.floor(stripe(z + .5)) and z < 14 else "deepslate" if y < 4 else "black+"
    hull.draw(ship, planking)
    lay(ship, hull.level(HOLD + 1), HOLD, lambda x, y, z: "dark_oak_log[axis=x]" if z % 4 == 2 else "dark_oak_planks", replace=True)

    # The decks: spruce in a margin of dark oak, which on the gun deck also runs along the bulkheads and round the hatch.
    for y, plan in ((GUNS, hull.level(GUNS)), (TOP, {p for p in hull.level(TOP) if p[1] <= FORE or p[1] >= CASTLE})):
        margin = edge_cells(plan) | (WAIST if y == GUNS else set())
        lay(ship, plan, y, lambda x, y, z: "dark_oak_planks" if (x, z) in margin else "spruce_planks")

    # A parapet a full block high along the bridge and at the forecastle's break, so that nobody strolls over the side.
    for x, z in [(x, z) for x in both(14) for z in range(CASTLE, DEN)] + [(x, FORE - 1) for x in both(15)]:
        ship.set(x, TOP + 1, z, "polished_blackstone")

    # The keel, from the breast to the skeg under the jets.
    for z in range(11, 33):
        ship.put(MID, 0, z, "stripped_mangrove_wood", axis="z")
    hull.ports(ship, 7, (26, 28, 32, 34))

    # The red wale stands a block proud from the waist aft; over it, on the castle, ribs carry a cornice under the bridge deck.
    for z in range(13, STERN):
        y = math.floor(stripe(z + .5))
        for x in both(hull.side(y, z) - 1):
            ship.set(x, y, z, "red")
    for z in range(CASTLE, STERN):
        for x, inward in zip(both(hull.side(TOP, z) - 1), ("east", "west")):
            ship.set(x, TOP, z, "polished_blackstone_stairs", facing=inward, half="top")
            if z in (24, 27, 30, 33, 35):
                for y in range(math.floor(stripe(z + .5)) + 1, TOP):
                    ship.set(x, y, z, "basalt")
    return hull


# Her bill, row by row from its tip: (lowest, highest, how far out from the middle). Steel to the hook, brass where it joins the head.
BILL = {0: ((7, 7, 0),), 1: ((6, 6, 0), (7, 8, 1)), 2: ((7, 9, 1),), 3: ((8, 9, 1),), 4: ((8, 9, 2), (10, 10, 1)), 5: ((8, 10, 2),)}
# Her port eye, the pupil in it and the brow over it, on the slant of the bow.
EYE, PUPIL = ((18, 8, 6), (17, 8, 7), (16, 8, 9), (16, 9, 9), (16, 9, 10)), ((17, 8, 8), (17, 9, 8))
BROW = ((18, 9, 6), (17, 9, 7), (17, 10, 8), (16, 10, 8), (16, 10, 9), (15, 10, 10), (15, 10, 11))


def head(ship, hull):
    """The hooked bill over the stem, open on a red gape; a black crown; the eyes, lit from the crew's quarters; and the brass brows that
    make her scowl."""
    for z, spans in BILL.items():
        for y0, y1, out in spans:
            for y in range(y0, y1 + 1):
                for x in range(MID - out, MID + out + 1):
                    ship.set(x, y, z, "polished_andesite" if z < 4 else "brass")
    for y, z, out, half in ((8, 0, 0, "bottom"), (9, 1, 0, "bottom"), (10, 3, 0, "bottom"), (6, 0, 0, "top"), (5, 1, 0, "top")):
        for x in range(MID - out, MID + out + 1):
            ship.set(x, y, z, "polished_andesite_stairs", facing="south", half=half)
    for y, z in ((8, 1), (9, 2), (9, 3)):
        for x, inward in zip(both(19), ("east", "west")):
            ship.set(x, y, z, "polished_andesite_stairs", facing=inward)
    for x in (19, 20, 21):
        ship.set(x, 7, 4, "red")
    ship.set(MID, 6, 4, "polished_andesite")
    ship.set(MID, 6, 3, "polished_andesite_stairs", facing="south", half="bottom")

    # Her crown closes the point of the forecastle deck.
    for z, out in ((5, 1), (6, 2), (7, 3), (8, 3)):
        for x in range(MID - out - (z > 7), MID + out + 1 + (z > 7)):
            ship.set(x, 10, z, "deepslate_tiles")
            if abs(x - MID) < out and z > 5:
                ship.set(x, 11, z, "deepslate_tiles")
        if z > 5:
            for x, inward in ((MID - out, "east"), (MID + out, "west")):
                ship.set(x, 11, z, "deepslate_tile_stairs", facing=inward)
    for x in (19, 20, 21):
        ship.set(x, 11, 5, "deepslate_tile_stairs", facing="south")
    for x in both(18):                                                            # two steps up to the searchlight, one each side of the clamp
        ship.set(x, 10, 9, "deepslate_tile_stairs", facing="north")
        ship.set(x, 11, 8, "deepslate_tile_stairs", facing="north")

    for cells, name in ((EYE, "shroomlight"), (PUPIL, "black_wool"), (BROW, "brass")):
        for x, y, z in cells:
            for at in both(x):
                ship.set(at, y, z, name)
                for d in DIRECTIONS.values():
                    if name == "shroomlight" and (at + d[0], y + d[1], z + d[2]) in hull.body.ribs:      # no rib stands before a lamp
                        ship.remove(at + d[0], y + d[1], z + d[2])


def engine_room(ship, hull):
    """The engine under the castle: its controls face a door to the hold, the way aft passes it to starboard by a workbench and its gauges,
    and its top stands up through the deck above."""
    up = HOLD + 1
    hull.bulkhead(ship, CASTLE, up, GUNS - 1, lambda x, y, z: "dark_oak_log" if x in (15, 18, 22, 25) else "spruce_planks")
    outlets = drive(ship, "steam_engine_medium", MID - 1, up, 26)
    store(ship, "steam", 16, up, 25)
    door(ship, MID, up, CASTLE, "south", "dark_oak")
    ship.put(24, up, 25, "crafting_table")
    ship.put(24, up, 26, "barrel", facing="west")
    ship.put(24, up + 1, 25, "candle", candles=2)
    ship.put(24, up + 1, 26, "panel", facing="west")
    for cell in [(x, up + 2, 27) for x in range(22, 26)] + [(25, up + 2, 26), (25, up + 2, 25), (25, up + 1, 25)]:
        ship.put(*cell, "conduit")
    ship.put(18, up + 2, 25, "lamp", hanging="true")
    ship.put(23, up + 2, 29, "lamp", hanging="true")
    jets = [(18, 2, 32, "south"), (22, 2, 32, "south"), (15, 3, 32, "west"), (25, 3, 32, "east")]
    ends = {(18, 2, 31), (22, 2, 31), (16, 3, 32), (24, 3, 32)}                 # the ducts' last cells, right behind the jets
    plumb(ship, "steam", outlets, jets, through=("deepslate", "black+"), avoid=hull.body.skin - ends, inside=hull.body.room | ends,
          dear={(x, y, z) for x in (23, 24) for y in (2, 3) for z in range(25, 31)})
    for x in both(16):                                                            # the corners astern of the side jets, closed over their ducts
        ship.set(x, 3, 33, "deepslate_tile_stairs", facing="north", half="top")


def hold(ship, hull):
    """The brig in the bow behind its bars, then the mess to port of the stair and the powder store to starboard."""
    up = HOLD + 1
    for y in range(up, GUNS):
        lay(ship, {p for p in hull.level(y) if p[1] == 16}, y, "bars")
    door(ship, MID, up, 16, "south", "dark_oak")
    flight(ship, 19, up, 20, "north", 4, name="dark_oak_stairs", wide=3, under="soffit")

    # The brig: straw, bones, a pot, cobwebs and irons.
    ship.put(MID, GUNS - 1, 14, "lamp", hanging="true")
    ship.put(18, up, 13, "hay", axis="z")
    ship.put(18, up, 14, "hay", axis="z")
    ship.put(22, up, 13, "skeleton_skull", rotation=2)
    ship.put(22, up, 14, "flower_pot")
    for x in both(17):
        ship.put(x, GUNS - 1, 12, "cobweb")
    for x in both(18):
        ship.put(x, GUNS - 1, 13, "chain")
        ship.put(x, GUNS - 2, 13, "chain")

    # The mess: a crooked table with its bench and a keg to sit on, and the galley against the bulkhead.
    for z, half in ((17, "top"), (18, "top"), (19, "bottom")):
        ship.put(16, up, z, "spruce_slab", type=half)
    for z in (17, 18):
        ship.put(17, up, z, "spruce_stairs", facing="east")
    ship.put(17, up, 19, "barrel", facing="up")
    ship.put(16, up + 1, 17, "candle", candles=3)
    ship.put(16, up + 1, 18, "cake", bites=0)
    for x, what in ((16, "smoker"), (17, "furnace"), (18, "barrel")):
        ship.put(x, up, 23, what, facing="north")
    ship.put(18, up + 1, 23, "barrel", facing="north")
    ship.put(17, up + 1, 23, "flower_pot")
    for x, z in ((17, 18), (17, 21), (23, 22), (23, 19)):                       # the last one in the powder store
        ship.put(x, GUNS - 1, z, "lamp", hanging="true")

    # The powder store: a closet of planks with kegs to its roof and, pirates being pirates, a naked lamp.
    for y in range(up, GUNS):
        lay(ship, plan_box(22, 22, 17, 21) | plan_box(23, 25, 21, 21), y,
            lambda x, y, z: "dark_oak_log" if (x, z) == (22, 21) else "mangrove_planks")
    ship.set(22, up + 1, 19, "glass")
    door(ship, 24, up, 21, "north", "dark_oak")
    for y in (up, up + 1):
        side = {z: x for x, z in sorted(hull.level(y))}
        for z in (18, 19):
            ship.put(side[z], y, z, "barrel", facing="west")
        ship.put(23, y, 17, "barrel", facing="south")
        ship.put(side[17], y, 17, "dark_oak_planks")

    # Plunder by the engine room's door.
    for x in (22, 23):
        ship.put(x, up, 23, "barrel", facing="north")
    ship.put(23, up + 1, 23, "barrel", facing="north")


def forecastle(ship, hull):
    """Behind the eyes: the crew's hammocks, slung on chains, in the glow of the lamps that make the eyes burn."""
    up = GUNS + 1
    hull.bulkhead(ship, FORE, up, TOP - 1, "dark_oak_planks")
    door(ship, MID, up, FORE, "north", "dark_oak")
    front(ship, FORE, FORE + 1, (16, 18, 19, 20, 21, 22, 24))
    ship.put(MID, up + 2, 14, "figurehead", design="dragon", facing="south")
    for x in both(18):
        for z in (9, 10, 11):
            ship.put(x, up, z, "spruce_trapdoor", facing="north", half="top")
            ship.put(x, up + 1, z, "white_carpet" if z == 9 else "red_carpet" if x < MID else "gray_carpet")
        for z in (8, 12):
            for y in (up + 1, up + 2):
                ship.put(x, y, z, "chain")
    for x in both(16):
        ship.put(x, up, 12, "barrel", facing="up")
    ship.put(MID, TOP - 1, 11, "lamp", hanging="true")
    lay(ship, plan_box(MID, MID, 9, 12), up, "red_carpet")
    ship.put(MID, up, 8, "dark_oak_slab", type="top")                             # a card table under a target with a knife in it
    for x, back in ((19, "west"), (21, "east")):
        ship.put(x, up, 8, "dark_oak_stairs", facing=back)
    ship.put(MID, up + 1, 8, "candle", candles=3)
    ship.put(MID, up, 7, "barrel", facing="south")
    ship.put(MID, up + 1, 6, "target")
    ship.put(MID, up + 1, 7, "lightning_rod", facing="south")


def front(ship, z, before, eaves):
    """Dresses a bulkhead that looks on the open deck: posts either side of its door, stolen brass over it, and eaves with two lamps."""
    for x in both(18):
        for y in range(GUNS + 1, TOP):
            ship.set(x, y, z, "dark_oak_log")
    for x in (19, 20, 21):
        ship.set(x, TOP - 1, z, "brass")
    for x in eaves:
        ship.put(x, TOP, before, "dark_oak_slab", type="bottom")
    for x in both(min(eaves, key=lambda x: abs(x - 18))):
        ship.put(x, TOP - 1, before, "lamp", hanging="true")


def gun_deck(ship):
    """The open waist: two cannons to a side between posts, the hatch down, nets up to the forecastle and stairs up to the bridge."""
    up = GUNS + 1
    for x in both(14):
        lay(ship, plan_box(x, x, 14, 23), up + 2, lambda a, y, z: "polished_blackstone" if z > 20 or z in (14, 18) else "polished_blackstone_slab")
        for y in (up + 3, up + 4):
            rails(ship, [(x, 21), (x, 22), (x, 23)], y, "dark_fence")
    for z in (16, 21):
        for x, facing in ((14, "west"), (26, "east")):
            gun(ship, x, up, z, facing)
            gun_port(ship, x, up, z, facing)
            for jamb in (z - 2, z + 2):
                for y in (up, up + 1):
                    ship.set(x, y, jamb, "brass" if y == up + 1 else "black")
    for x, z, toward in ((18, 23, "west"), (22, 22, "east")):
        flight(ship, x, up, z, toward, 4, name="dark_oak_stairs", wide=2, under="soffit")
    for x, y in ((15, up + 3), (15, up + 4), (16, up + 2), (16, up + 3)):          # a banister where the stairs stand high over the deck
        for at in both(x):
            ship.put(at, y, 21, "dark_fence")
    for x in both(17):
        ladder(ship, x, up, TOP, 14, "south", name="net")
    for x in both(16):
        ship.put(x, up + 2, 14, "red_wall_banner", facing="south")
    for x in both(15):                                                            # powder and shells between the guns
        for z in (18, 19):
            ship.put(x, up, z, "barrel", facing="up")
        ship.put(x, up + 1, 18, "black_candle", candles=4, lit="false")
        ship.put(x, up, 23, "barrel", facing="north")
    rails(ship, [(x, z) for x in both(15) for z in (15, 17, 20, 22)], up, "dark_fence")          # a bay to each gun, so nobody steps out past it
    for x in both(15):                                                            # a lamp over each gun, from the banister and from a chain
        for z in (16, 21):
            ship.put(x, up + 2, z, "lamp", hanging="true")
    rails(ship, [(x, z) for x in both(18) for z in (18, 19, 20)] + [(x, 21) for x in (19, 20, 21)], up, "dark_fence")


def hall(ship):
    """The hall round the engine's top, which stands in a railed well: to starboard the way aft, along a wall left clear for the chests of
    whoever takes the ship; to port the crew's corner."""
    up = GUNS + 1
    rails(ship, [(x, 26) for x in (19, 20, 21)] + [(21, z) for z in (27, 28, 29)], up, "dark_fence")
    for x in (15, 16):                                                            # the armorer's bench: a pike, the grindstone and the anvil
        ship.put(x, up, 25, "dark_oak_planks")
    ship.put(15, up + 1, 25, "lightning_rod", facing="up")
    ship.put(16, up + 1, 25, "grindstone", face="wall", facing="south")
    ship.put(17, up, 25, "anvil", facing="east")
    ship.put(23, TOP - 1, 29, "skeleton_wall_skull", facing="north", powered="false")
    ship.put(24, up + 2, 25, "red_wall_banner", facing="south")
    for x in (16, 17, 18):                                                        # the stoker's cot, behind the warm cylinders
        ship.put(x, up, 29, "spruce_trapdoor", facing="north", half="top")
        ship.put(x, up + 1, 29, "white_carpet" if x == 16 else "brown_carpet")
    ship.put(19, up, 29, "barrel", facing="up")
    ship.put(19, up + 1, 29, "candle", candles=2)
    ship.put(25, up, 29, "barrel", facing="up")
    for x, z in ((17, 26), (23, 27)):
        ship.put(x, TOP - 1, z, "lamp", hanging="true")


# The skull on her stern by height: bone, rounded off at < and >; in the sockets black and the red glass of the den's windows; black for its nose.
SKULL = {13: "..<#####>..", 12: ".<#######>.", 11: "<#########>", 10: "###########", 9: "#nnn###nnn#", 8: "#noo###oon#", 7: "#noo#n#oon#",
         6: ".####n####.", 5: "..#######..", 4: "..#.#.#.#.."}


def den(ship, hull):
    """The castle's front wall, and past the hall behind it the captain's den, with the skull's eyes for its windows."""
    up = GUNS + 1
    hull.bulkhead(ship, CASTLE, up, TOP - 1, "dark_oak_planks")
    door(ship, MID, up, CASTLE, "south", "dark_oak")
    front(ship, CASTLE, CASTLE - 1, (19, 20, 21))
    ship.put(MID, up + 2, CASTLE - 1, "nameplate", facing="north")
    hull.bulkhead(ship, DEN, up, TOP - 1, lambda x, y, z: "dark_oak_log" if x in (16, 22, 24) else "mangrove_planks")
    door(ship, 23, up, DEN, "south", "dark_oak")
    ship.put(MID, TOP - 1, DEN + 1, "figurehead", design="eagle", facing="south")
    for x in both(18):
        ship.put(x, TOP - 1, DEN + 1, "black_wall_banner", facing="south")
    for y, row in SKULL.items():
        for x, mark in enumerate(row, MID - 5):
            if mark in "<>":
                ship.set(x, y, STERN + 1, "smooth_quartz_stairs", facing="east" if mark == "<" else "west")
            elif mark == "#":
                walled = all(SKULL.get(y + up, "." * 11)[x - MID + 5] == "#" for up in (-1, 1))
                ship.set(x, y, STERN + 1, "bone_block", axis="y" if walled else "x")
            elif mark != ".":
                ship.set(x, y, STERN, {"o": "red_stained_glass", "n": "black_wool"}[mark])
    for y, z in [(y, STERN) for y in range(7, 12)] + [(y, STERN - 1) for y in (9, 10, 11)] + [(10, STERN - 2)]:      # its temples, round the corner
        for x in both(hull.side(y, z)):
            ship.set(x, y, z, "bone_block", axis="y")

    # The throne between the skull's eyes, a dead man's head on its back; the map on its table and a dagger stuck beside it; the hoard; the bunk.
    ship.put(MID, up, 34, "seat", facing="north")
    ship.put(MID, up, 35, "polished_blackstone")
    ship.put(MID, up + 1, 35, "polished_blackstone")
    ship.put(MID, up + 2, 35, "skeleton_skull", rotation=0)
    for x in both(18):
        ship.put(x, TOP - 1, 35, "lamp", hanging="true")
    for x in both(19):
        ship.put(x, up, 34, "polished_blackstone")
        ship.put(x, up + 1, 34, "red_candle", candles=3)
        ship.put(x, up, 32, "dark_oak_slab", type="top")
    ship.put(MID, up, 32, "chart_table", facing="south")
    ship.put(21, up + 1, 32, "lightning_rod", facing="up")
    ship.put(19, up + 1, 32, "candle", candles=2)
    ship.put(16, up, 33, "chest", facing="east")
    ship.put(16, up, 32, "raw_gold_block")
    ship.put(16, up, 34, "raw_gold_block")
    ship.put(16, up + 1, 34, "candle", candles=4)
    bunk(ship, 24, up, 33, "south", "red")
    lay(ship, plan_box(17, 23, 33, 33), up, "red_carpet")


def bridge_deck(ship):
    """The bridge on the castle's roof, the gauges on the funnel behind the pilot and benches round the den's skylight aft of it; and the
    forecastle's deck, with the searchlight on the hawk's crown."""
    up = TOP + 1
    bridge(ship, MID, up, CASTLE, telegraph=1, chart=(16, up, 26, "east"))
    funnel(ship, MID, TOP - 1, 17, 28, lip="slim")
    ship.put(MID, up + 1, 26, "panel", facing="north")
    rails(ship, [(x, CASTLE) for x in range(16, 25)], up, "dark_fence")
    ship.set(MID, 12, 6, "searchlight", facing="north", lit="true")
    ship.put(MID, up, 9, "clamp")
    rails(ship, [(x, FORE) for x in range(15, 26) if x not in both(17)], up, "dark_fence")
    for z, side in ((11, "north"), (12, "south")):                                # the jolly boat, stowed athwart the forecastle, raked at both ends
        ship.put(18, up, z, "mangrove_stairs", facing="east", half="top")
        for x in (19, 20, 21):
            ship.put(x, up, z, "mangrove_stairs", facing=side)
        ship.put(22, up, z, "mangrove_stairs", facing="west", half="top")
    lay(ship, plan_box(19, 21, 31, 33), TOP, "glass", replace=True)
    ship.put(MID, up, 35, "seat", facing="north")
    for x, back in zip(both(16), ("west", "east")):
        for z in (31, 32, 33):
            ship.put(x, up, z, "dark_oak_stairs", facing=back)
    for x in both(16):
        ship.put(x, up + 1, CASTLE, "hull_lantern")
        ship.put(x, up + 1, FORE, "hull_lantern")
    ship.put(18, up + 1, 28, "bell", facing="west")
    for x in both(17):
        ship.put(x, up, 35, "barrel", facing="up")
        ship.put(x, up + 1, 35, "hull_lantern")


def boarding_nets(ship):
    """The way aboard: a net thrown over each side of the bridge, from the ground to a gate in the parapet."""
    for x, outward in zip(both(12), ("west", "east")):
        for z, foot in ((29, 0), (30, 2)):
            for y in range(foot, TOP + 1):
                ship.put(x, y, z, "net", facing=outward)
    for x in both(14):
        ship.set(x, TOP + 1, 29, "dark_oak_fence_gate", facing="west" if x < MID else "east")


# ---- the gasbags and the wings --------------------------------------------------------------------------------------------

# On the gasbags: the rows of their brass hoops, and the slashes in their canvas as (x, y0, y1, z0, z1).
HOOPS = (5, 11, 17, 22)
SLASHES = ((12, 18, 19, 18, 18), (13, 18, 19, 19, 20), (14, 17, 18, 20, 21),                     # a crooked tear in the port bag, aft
           (15, 18, 19, 8, 9), (16, 18, 19, 7, 8),                                              # another in it, forward
           (27, 18, 19, 12, 13), (26, 18, 19, 14, 15), (25, 17, 18, 15, 16))                    # and one in the starboard bag


def gasbags(ship):
    """Two gasbags in a V: their noses side by side over the bill, their tails apart, with the funnel between them. Each is
    laid in straight lengths, stepped one cell outward at every hoop."""
    girth = {0: 0, 1: 1, 2: 2, 3: 2, 23: 2, 24: 2, 25: 2, 26: 1, 27: 1}

    def bag(x, y, z):
        x, y, z = math.floor(x), math.floor(y), math.floor(z)
        r = girth.get(z, 3 if 3 < z < 23 else -1)
        out, up = abs(abs(x - MID) - (5 + sum(z > hoop for hoop in HOOPS))), abs(y - 16)
        return out <= r and up <= r and out + up <= r + 1
    return form(ship, bag, (0, 12, 0), (W - 1, 19, 30), hoops(HOOPS, "brass", lambda x, y, z: "gray_wool"), smooth=False, about=CX)


# A wing seen from ahead, cell by cell outward from the gasbag, as (out from the middle column, height). Every cell is a strip of the wing
# that runs straight aft from the row LEAD gives it, in three overlapping courses, each a step lower than the one before it.
ARM = ((8, 17), (9, 17), (10, 18), (11, 18), (12, 19), (13, 19), (14, 19), (15, 19),
       (16, 18), (17, 17), (18, 16), (18, 15), (19, 14), (19, 13), (20, 12), (20, 11))
LEAD = curve((0, 8), (3, 6), (6, 4), (8, 5), (11, 8.5), (13, 12), (15, 15))
ENDS = (24, 25, 26, 27, 30, 29, 31, 33, 32, 29, 32, 30, 26, 27, 24, 21)                       # the row each strip ends on
QUILLS = (2, 5, 8, 11, 14)                                                                  # the strips that are quills
SLITS = {4: 4, 6: 6, 9: 8, 12: 7}                                                          # how far the gaps between her feathers are cut in
HOLES = ((3, 18, 20), (6, 17, 19), (7, 18, 22), (10, 16, 19), (13, 16, 17))                   # tears between the quills, by strip and rows


def wings(ship, bags):
    """The wings: a red arm along their leading edge, a course of black canvas behind it, one of a red so dark that it is nearly black, and
    long black feathers on red quills."""
    cells = {}
    for i, (out, y) in enumerate(ARM):
        lead, end = round(LEAD(i)), ENDS[i]
        first, second = lead + round((end - lead) * .24), lead + round((end - lead) * .5)
        stop = end - SLITS.get(i, 0)
        for z in range(lead, stop + 1):
            if any(i == strip and z0 <= z <= z1 for strip, z0, z1 in HOLES):
                continue
            for low in {(z > first) + (z > second), (z >= first) + (z >= second)}:
                bone = z == lead or i in QUILLS and second < z < end - 1
                cells[out, y - low, z] = "stripped_mangrove_wood" if bone else "nether_bricks" if first < z <= second else "black_wool"
        if i:                                                                     # the arm holds on from strip to strip by whole faces
            inner, below = ARM[i - 1]
            for z in range(min(lead, round(LEAD(i - 1))), max(lead, round(LEAD(i - 1))) + 1):
                cells.setdefault((out, y, z), "stripped_mangrove_wood")
                if inner != out and below != y:
                    cells.setdefault((out, below, z) if below < y else (inner, y, z), "stripped_mangrove_wood")
    for (out, y, z), name in cells.items():
        for x in both(MID - out):
            if (x, y, z) not in bags.room and (x, y, z) not in ship.cells:
                ship.put(x, y, z, name, **({"axis": "z"} if "mangrove" in name else {}))


def tail(ship):
    """The hawk's tail under the stern, spread as a brake: seven feathers of canvas, each on a red quill, with a gray bar before its black tip."""
    for i, end in enumerate((41, 41, 40, 39)):                                    # the middle feather, then three to each side of it
        for z in range(33, end + 1):
            step = 1.45 + .19 * (z - 33)                                          # from quill to quill
            quill = round(i * step)
            inner = round((i - 1) * step) + 1 if i and z < 37 else quill - (i > 0)       # the feathers close up under the stern
            for out in range(inner, quill + 1):
                name = "stripped_mangrove_wood" if out == quill and z < end - 1 else "gray_wool" if z == end - 1 else "black_wool"
                for y in {4 - (z > 36), 4 - (z >= 36)}:
                    for x in {MID - out, MID + out}:
                        if (x, y, z) not in ship.cells:
                            ship.put(x, y, z, name, **({"axis": "z"} if "mangrove" in name else {}))


def stay(ship, x, z, name):
    """A post or a chain on both sides, from what stands at (x, z) up to the gasbag over it."""
    for at in both(x):
        mast(ship, at, max(y for a, y, c in ship.cells if (a, c) == (at, z) and y < 13) + 1, z, name=name)


def rigging(ship):
    """What carries her: masts up to the bags with chains beside them, and from each shoulder of the hull a red bone to the wrist of the wing."""
    for x, z in ((15, 12), (14, 18), (13, 25)):
        stay(ship, x, z, "dark_oak_log")
    for x, z in ((14, 14), (14, 21), (17, 7), (15, 16)):
        stay(ship, x, z, "chain")
    for out, y in [(7, TOP)] + [(out, y) for out in range(8, 16) for y in (out, out + 1) if y >= TOP]:
        for x in both(MID - out):
            if (x, y, FORE) not in ship.cells:
                ship.put(x, y, FORE, "stripped_mangrove_wood", axis="x")


def talons(ship):
    """Her talons, thrust out under the breast: an iron foot to each side with three toes before and one behind, claws of bone, and the
    chain that lets it go."""
    for x in both(16):
        for dx, y, z in ((0, 2, 9), (0, 1, 9), (0, 1, 8), (0, 1, 7), (-1, 1, 7), (1, 1, 7), (-2, 1, 7), (2, 1, 7), (0, 1, 6)):
            ship.put(x + dx, y, z, "polished_blackstone")
        for y in range(3, 7):
            ship.put(x, y, 9, "chain")
        for dx, z, side in ((0, 5, "south"), (-2, 6, "south"), (2, 6, "south"), (0, 10, "north")):
            ship.put(x + dx, 1, z, "polished_blackstone_stairs", facing=side)
            ship.put(x + dx, 0, z, "smooth_quartz_stairs", facing=side, half="top")


def finery(ship):
    """Lanterns on chains under the wings, that redden the feathers at night; running lights in the wing tips, a pennant on each wing's wrist,
    and her name on both quarters."""
    for out, z in ((17, 14), (18, 18), (13, 25)):
        for x in both(MID - out):
            under = min(y for a, y, c in ship.cells if (a, c) == (x, z) and y > TOP) - 1
            ship.put(x, under, z, "chain")
            ship.put(x, under - 1, z, "lamp", hanging="true")
    for x, side in zip(both(0), ("red_light", "green_light")):
        ship.put(x, max(y for a, y, c in ship.cells if (a, c) == (x, 16)) + 1, 16, side)
    for x in both(6):
        ship.put(x, H, 5, "pennant")
    for x, outward in zip(both(13), ("west", "east")):
        ship.put(x, TOP - 1, 25, "nameplate", facing=outward)
