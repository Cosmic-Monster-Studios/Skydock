"""The Clipper Freighter: a gas carrier that carries herself. Three great round tanks stand half sunk in her deck, one behind the other,
and hold the lift gas; on either side of them the cargo decks lie open to the sky, with a gantry crane over all.

Her hull is deep green over a red bottom, with a flared, hollow bow over a bulb, and bulwarks that sweep down from the raised forecastle and
poop to the waist. The main deck runs from one to the other, with places for four cargo pods on each side. A catwalk crosses the tops of the
domes from the forecastle to the captain's deck, with ladders up to it between the tanks. The forecastle carries the foremast with its crow's
nest and the windlasses of the two anchors, and under its deck lies the bosun's store. Right aft stands the bridge house, with two funnels at
its back: berths and a day room with stern windows on the main deck, mess and galley on the poop with the kitchen garden along both sides,
chart and radio room and captain's cabin over them, the wheelhouse above those with a lookout on its roof, and a lifeboat under each of the
wings that reach out to the ship's sides. A long stair on each side of the house climbs from the poop past the sun deck behind the captain's
cabin to the bridge; indoors, ladders lead from the berths to the mess and from the chart room to the wheelhouse.

Under the main deck one long hold runs past the bellies of the tanks: the forepeak with the cable tier three steps up in the bow, stores along
both sides forward, bays marked in yellow amidships where the crew can stand chests of their own, and aft of that the engine hall, open
through three floors, with its workshop round the third tank. The lift jets blow down from four round columns on her sides, each of which
carries a railed bay of the cargo deck; the aft jets blow from the transom. An accommodation stair leads from the forward bay on each side to
the ground. Seen from below, her bottom carries a lit white moon under each tank.

The steam twin has two steam engines side by side where the turbine stands; her funnels carry their smoke, the turbine's only air."""
from shipkit import *

CX, MID, W = 14.5, 14, 29                                               # the ship's middle, its middle column, her width over the pods
GRATING, DECK, POOP, CABIN, BRIDGE, ROOF = 4, 8, 12, 16, 20, 24         # the floors over the ship's bottom; the forecastle is level with the poop
FORE, AFT, STERN = 9, 51, 59                                            # the forecastle's and the poop's bulkheads, and the transom
TANKS, GAPS = (16, 30, 44), (23, 37)                                    # the middle rows of the tanks, and the rows between them
ENGINES, STACKS = 52, 54                                                # the rows of the engine controls and of the two funnels
PADS = (15, 28, 34, 40)                                                 # the first rows of the places for cargo pods, one on each side
WHITE, YELLOW, PLANKS = "white_concrete", "yellow_terracotta", "spruce_planks"
FAMILIES["dome"] = ("white_wool", None, "smooth_quartz_slab")           # the tanks' skin: whole blocks and slabs, for smooth level courses
DIGITS = {1: (" # ", "## ", " # ", "###"), 2: ("## ", "  #", " # ", "###"), 3: ("###", " ##", "  #", "###")}


class Bulbous(Hull):
    """A hull with an egg-shaped bulb at its forefoot."""

    def _width(self, y, z):
        along = 1.06 * (3.4 - z) / 3.4 if z < 3.4 else (z - 3.4) / 7
        bulb = 1 - along ** 2 - ((y - 2.4) / 2.4) ** 2
        return max(super()._width(y, z), 2.4 * bulb ** .5 if bulb > 0 else -1)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, W - 1 - x


def inside(hull, y, z):
    """The first free column inside the hull's port side."""
    return min(x for x, zz in hull.level(y) if zz == z)


def build(steam=False):
    id, twin_of = steam_variant("cruiser_freighter", steam)
    ship = Ship(id, "cruiser", (W, 30, 61), unlock="shop", steam_twin_of=twin_of)
    hull = lay_hull(ship)
    moons(ship)
    bags = [tank(ship, z, n) for n, z in enumerate(TANKS, 1)]
    decks(ship, hull, bags)
    lift_pods(ship)
    engine_hall(ship, steam)
    workshop(ship)
    long_hold(ship, hull)
    forepeak(ship, hull)
    berths(ship)
    transom(ship)
    mess(ship)
    captains_deck(ship)
    wheelhouse(ship)
    funnels(ship)
    lookout(ship)
    lifeboats(ship)
    catwalk(ship)
    gantry(ship)
    cargo_decks(ship, hull)
    poop(ship)
    forecastle(ship, hull)
    gas(ship, [bag.room for bag in bags], 2.8)
    light(ship, avoid={(x, y + 1, z) for bag in bags for x, y, z in bag.skin})      # no lantern stands on a dome
    return finish(ship)


def lay_hull(ship):
    """Her lines: a hollow, flared bow over a bulb, a long level waist, and a transom stern drawn up over the jets. The bulwarks sweep down
    from the raised ends to the waist beside the stairs, and the white line follows them into the brass wale."""
    hull = Bulbous(CX, 0, 60, beam=curve((0, .5), (1, 3), (4, 7.4), (8, 10.8), (12.5, 12.5), (54, 12.5), (57, 12), (59, 11), (60, 10)),
                   keel=curve((0, 13.6), (1.2, 10.2), (2.6, 7.4), (4.4, 4.6), (7, 2), (9, .7), (11.5, 0), (55.5, 0), (57, .8), (58.5, 2.6), (60, 5)),
                   sheer=curve((0, 16.6), (3.4, 15.2), (9.5, 14), (11, 13), (14, 10.1), (15.8, 9), (44.6, 9), (46.4, 10.1), (49.4, 13), (50.9, 14),
                               (60, 14.2)),
                   section=curve((0, .9), (4, .9), (8, 1.2), (12, 2.1), (17, 3.8), (21, 5.4), (54, 5.4), (58, 4), (60, 3.2)))

    def planking(x, y, z):
        top = math.floor(hull.sheer(z + .5) - .3)
        if x == MID and z < 7 and y > 4:
            return "brass"
        if y < 3 or z < 10 and y < 5 and abs(x - MID) < 3:
            return "mangrove"
        if z == STERN and 3 < y < 13:
            return "black" if y < DECK else "brass" if y == DECK else WHITE
        return "brass" if y == DECK or y >= top else WHITE if y == 3 or y == top - 3 > DECK else "green"
    hull.draw(ship, planking, ribs=0, upright=1.2)
    within = hull.body.skin | hull.body.room
    for x, y, z in hull.body.skin:                                      # plating that nobody sees from outside
        if ship.at(x, y, z) == "skydock:riveted_plating" and y < POOP and all((x + a, y + b, z + c) in within for a, b, c in DIRECTIONS.values()):
            if z < FORE:
                ship.set(x, y, z, "spruce_planks")                      # in the bow it is lined with wood
            elif z > AFT:
                ship.set(x, y, z, "black")                              # in the engine hall's after corners it is black like the transom
    hull.ports(ship, 5, (17, 20, 27, 33, 42, 45, 48))
    return hull


def moons(ship):
    """The ship's bottom, seen from the ground: a dark keel and frames, and under each tank a white moon with a light in it that shines
    into the hold as well."""
    for x, z in [(x, z) for x, y, z in ship.cells if y == 0 and ship.at(x, y, z) == "minecraft:mangrove_planks"]:
        off = min(math.hypot(x - MID, z - middle) for middle in TANKS)
        if off < 4.6 or x == MID or z in (9, *GAPS, AFT):
            ship.set(x, 0, z, "glowstone" if off < 1.5 else WHITE if off < 3.6 else "dark_oak_planks")


def tank(ship, z, number):
    """A gas tank: a white ball half under the deck, its number on both sides and a sight glass in its belly. The lamps in its green girdle
    light it up at night like a moon."""
    lamps = {(6, 0), (5, 3), (3, 5), (0, 6)}

    def cover(x, y, zz):
        if y == DECK + 1:
            return "glowstone" if (abs(x - MID), abs(zz - z)) in lamps else "green"
        return "dome" if y > 11 else "white_wool"
    bag = balloon(ship, CX, 9.5, z - 6, z + 7, 6.5, cover, blunt=2, full=2)
    for row, line in enumerate(DIGITS[number]):
        for k, mark in enumerate(line):
            for side, zz in ((min, z - 1 + k), (max, z + 1 - k)):
                if mark == "#":
                    ship.set(side(x for x, y, c in bag.skin if (y, c) == (14 - row, zz)), 14 - row, zz, "green")
    ship.set(MID, 3, z, "canopy")
    return bag


def decks(ship, hull, bags):
    """The main deck round the tanks, with the crane's rails and the pod places let into it, the forecastle and poop decks, and the
    bulkheads that face the waist."""
    gas_room = set().union(*(bag.level(DECK) for bag in bags))
    shafts = {(x, STACKS) for x in both(10)}
    well = plan_box(12, 16, ENGINES, ENGINES + 3)

    def planks(x, z):
        out, along = min(x, W - 1 - x) - 4, min((z - first for first in PADS if z >= first), default=9)
        if not FORE <= z <= AFT:
            return "spruce_planks"
        if out == -1 and 13 < z < 47:
            return "polished_blackstone"
        return "oak_planks" if not 0 <= out < 4 or along > 3 else YELLOW if out in (0, 3) and along in (0, 3) else "spruce_planks"
    hull.floor(ship, DECK, planks, lambda x, z: z > 2 and (x, z) not in gas_room | shafts | well)
    hull.floor(ship, POOP, "spruce_planks", lambda x, z: (z <= FORE or z >= AFT) and (x, z) not in shafts)
    for z in (FORE, AFT):
        hull.bulkhead(ship, z, DECK + 1, POOP - 1, WHITE)
        lay(ship, {p for p in hull.level(POOP) if p[1] == z}, POOP, "brass", replace=True)
        for x in both(6 if z == AFT else 8):
            door(ship, x, DECK + 1, z, "south" if z == AFT else "north", "dark_oak")
        for x in both(10) + (both(8) if z == AFT else ()):
            ship.set(x, DECK + 2, z, "porthole")


def lift_pods(ship):
    """The four pods of the lift jets: half-round columns on her sides, hooped in brass, open to the hold behind the ducts; each carries a
    bay of the cargo deck, with an iron grating over the jet's shaft."""
    for z in GAPS:
        for out, near, side in ((0, 1, 2), (W - 1, W - 2, W - 3)):
            for y in range(3, DECK):
                for x, c in [(out, z + k) for k in (-1, 0, 1)] + [(near, z + k) for k in (-2, 2)]:
                    ship.put(x, y, c, "polished_blackstone" if y == 3 else "brass" if y == 4 else "green")
            lay(ship, plan_box(min(out, near), max(out, near), z - 2, z + 2), DECK, "brass")
            for k in (-1, 0, 1):
                ship.set(near, DECK, z + k, "iron_trapdoor", half="top")
                for y in (5, 6, 7):
                    ship.remove(side, y, z + k)
            for k in (-1, 1):
                ship.put(near, 3, z + k, "polished_blackstone")
                ship.put(out, DECK - 1, z + 2 * k, "oak_stairs", facing="south" if k < 0 else "north", half="top")


def engine_hall(ship, steam):
    """The turbine, with drums of oil beside its tank, or the two steam engines and their bunkers; the ducts to the jets; a stair up through
    all three floors, gratings at half height, and the control stand under the third tank's belly."""
    up = 1
    if steam:
        outlets = drive(ship, "steam_engine_medium", 9, up, ENGINES) + drive(ship, "steam_engine_medium", 17, up, ENGINES)
        for z in (ENGINES, ENGINES + 1):
            store(ship, "steam", 13, up, z)
    else:
        outlets = drive(ship, "turbine_engine_large", MID, up, ENGINES)
        store(ship, "turbine", 8, up, ENGINES + 1)
    mains = {(x, 6, z) for x in both(3) for z in range(GAPS[0], 56)} | {(x, 6, z) for x in both(4) for z in (55, 56, 57)} \
        | {(x, y, z) for x in both(3) for y in (4, 5) for z in GAPS}
    aft = {(x, y, 57) for x in range(4, 25) for y in (5, 6, 7)} | {(x, 5, 58) for x in range(7, 22)} \
        | {(x, y, 56) for x in (6, 7, 14, 15) for y in range(1, 8)}
    plumb(ship, "steam" if steam else "turbine", outlets,
          [(x, 5, 60, "south") for x in ((8, 12, 16, 20) if steam else (10, 14, 18))] + [(x, 3, z, "down") for z in GAPS for x in both(1)],
          through=("green", "spruce"), inside=mains | aft)
    flight(ship, 22, up, 49, "south", 8, wide=2, under="soffit")
    for k in (2, 3, 4):                                                 # a banister along its open side, up to the deck overhead
        ship.put(23, up + k, 49 + k, "spruce_stairs", facing="south")
        ship.put(23, up + k + 1, 49 + k, "railing")
    gallery = plan_box(3, 20, 50, 51) | plan_box(3, 5, 52, 56) | plan_box(6, 8, 52, 52) | plan_box(20, 20, 52, 56)
    lay(ship, gallery, GRATING, "oak_trapdoor", half="top")
    rails(ship, [(x, 50) for x in range(3, 21)] + [(x, 52) for x in (6, 7, 8)] + [(x, z) for x in (5, 20) for z in range(53, 57)], GRATING + 1)
    for x in both(10):                                                  # a lamp behind each funnel
        ship.put(x, DECK - 1, STACKS + 2, "lamp", hanging="true")
    ship.put(3, GRATING + 1, 52, "lectern", facing="east")
    ship.put(3, GRATING + 1, 54, "barrel", facing="east")
    ship.put(3, GRATING + 1, 55, "barrel", facing="east")
    if not steam:
        ship.put(5, up, 55, "spruce_planks")
        for x, y, z in ((5, up + 1, 55), (5, up, 54), (5, up + 1, 54), (5, up, 53), (6, up, 55)):
            ship.put(x, y, z, "barrel", facing="up")
    for x in range(12, 17):
        ship.put(x, up, 48, "polished_blackstone")
    for x in both(13):
        ship.put(x, up, 49, "panel", facing="south")
    ship.put(MID, up, 49, "telegraph", facing="south")


def workshop(ship):
    """The engineers' workshop, on both sides of the third tank."""
    up = 1
    for z, tool in ((40, "blast_furnace"), (41, "furnace"), (43, "smithing_table"), (44, "crafting_table"), (46, "grindstone"), (47, "stonecutter")):
        ship.put(23, up, z, tool, **({"facing": "west"} if tool not in ("crafting_table", "smithing_table") else {}))
    for z in (40, 41, 42, 46, 47):
        ship.put(5, up, z, "barrel", facing="east")
    for z in (40, 41):
        ship.put(5, up + 1, z, "barrel", facing="east")


def long_hold(ship, hull):
    """The hold under the cargo decks: cradles under the tanks, frames with the tanks' gauges between them, cargo stowed along both sides
    forward, bays marked in yellow along both sides amidships, clear for the crew's own chests, and along each side a gas main on posts with
    a branch into each tank."""
    up = 1
    for z in TANKS:
        for x in both(12):
            for c in (z - 2, z + 2):
                for y in (1, 2):
                    ship.put(x, y, c, "dark_oak_log")
                ship.put(x - 1 if x < MID else x + 1, 2, c, "dark_oak_stairs", facing="east" if x < MID else "west", half="top")
                ship.put(x, 2, c - 1 if c < z else c + 1, "dark_oak_stairs", facing="south" if c < z else "north", half="top")
    for z in GAPS:
        for x in both(5) + both(9):
            for y in range(1, 7):
                if (x, y, z) not in ship.cells:
                    ship.put(x, y, z, "dark_oak_log")
        for x in range(4, 25):
            ship.put(x, 7, z, "dark_oak_log", axis="x")
        for x in both(9):
            for c, side in ((z - 1, "north"), (z + 1, "south")):
                ship.put(x, up + 1, c, "panel", facing=side)
                ship.put(x, up, c, "lever", face="wall", facing=side, powered="false")
    stowage = ((14, "barrel", 2), (15, "barrel", 2), (16, "barrel", 1), (17, "barrel", 2),
               (18, "hay", 2), (19, "hay", 1), (20, "white_wool", 1), (21, "white_wool", 2))
    for z, what, high in stowage:
        for x in both(max(4, inside(hull, up, z))):
            for y in range(up, up + high):
                ship.put(x, y, z, what, **({"facing": "east" if x < MID else "west"} if what == "barrel" else {}))
    for x in both(6):
        for z in range(GAPS[0] + 1, GAPS[1]):
            ship.put(x, up, z, "yellow_carpet")
        for z in (GAPS[0] + 1, TANKS[1], GAPS[1] - 1):
            ship.put(x - 1 if x < MID else x + 1, up, z, "yellow_carpet")
    for z in TANKS[1:]:
        for x in both(4):
            for y in range(up, 7):
                ship.put(x, y, z, "dark_oak_fence")
    for x, side in zip(both(3), ("east", "west")):
        for z in (25, 26, 34, 35):
            for y in (3, 4):
                ship.put(x, y, z, "net", facing=side)
    for z in TANKS:
        for x in both(4):
            for c in range(max(12, z - 5), z + 6):
                ship.put(x, 7, c, "conduit")
        for x in both(5) + both(6) + both(7) + both(8):
            if (x, 7, z) not in ship.cells:
                ship.put(x, 7, z, "conduit")
        for x in both(7):
            for c in (z - 4, z + 4):
                ship.put(x, 7, c, "lamp", hanging="true")
    for x, z in sorted(hull.level(up)):
        if 13 < z < 50 and z not in GAPS and x in both(7) + both(8) and (x, up, z) not in ship.cells:
            ship.put(x, up, z, "gray_carpet")


def forepeak(ship, hull):
    """The forepeak, before the hold and three steps over it: a ladder to the bosun's store, and before that the cable tier in the bulb, where
    both anchor chains come down. Spare spars lie to port of the steps, paint and oil stand to starboard."""
    lay(ship, {(x, z) for x, z in hull.level(3) if 6 < z < 9}, 3, "spruce_planks")
    flight(ship, 13, 1, 11, "north", 3, wide=3, under="soffit")
    ladder(ship, 16, 4, DECK, 8, "south")
    for x in both(13):
        for y in range(1, DECK):
            if (x, y, 6) not in ship.cells:
                ship.put(x, y, 6, "chain")
    for x, z0, high in ((11, 11, 2), (10, 12, 1)):
        for y in range(1, 1 + high):
            for z in range(z0, 14):
                ship.put(x, y, z, "stripped_oak_log", axis="z")
    for x, z, high in ((17, 11, 1), (17, 12, 2), (18, 12, 1), (18, 13, 2)):
        for y in range(1, 1 + high):
            ship.put(x, y, z, "barrel", facing="up" if y > 1 else "west")


def berths(ship):
    """The crew's quarters on the main deck aft, round the engine well: bunks to port, lockers to starboard beside the stair from the engine
    hall, and a day room under the stern windows. A ladder on the port funnel leads up into the mess."""
    up = DECK + 1
    rails(ship, [(x, 56) for x in range(11, 18)] + [(x, z) for x in both(11) for z in (52, 53, 55)], up)
    rails(ship, [(x, z) for x in (20, 23) for z in range(53, 57)], up)
    for x in (21, 22):
        ship.put(x, up, 52, "iron_trapdoor", facing="north", open="true")     # a low iron gate at the stair's head: the door behind it stays free
    for z in (53, 55):
        for x in both(2):
            ship.set(x, up + 1, z, "porthole")
    for z in (52, 54, 56):
        for y in (up, up + 2):
            bunk(ship, 4, y, z, "west", "green")
        for x in (3, 4):
            ship.put(x, up + 1, z, "spruce_slab", type="top")
            ship.set(x, up + 3, z, "spruce_slab", type="top")          # room over the upper bunk: nobody sleeps right under a whole block
    for z in (53, 55):
        ship.put(3, up, z, "barrel", facing="up")
    ship.put(7, up, 54, "dark_oak_slab", type="top")
    ship.put(7, up + 1, 54, "candle", candles=2)
    for z, back in ((53, "north"), (55, "south")):
        ship.put(7, up, z, "spruce_stairs", facing=back)
    for z in range(52, 58):
        ship.put(5, up, z, "green_carpet")
    for x in range(10, 19):
        ship.put(x, up, 58, "spruce_stairs", facing="south")
    for x in both(9):
        ship.put(x, up, 58, "barrel", facing="up")
    ship.put(7, up, 58, "bookshelf")
    ship.put(6, up, 58, "bookshelf")
    ship.put(21, up, 58, "jukebox")
    ship.put(24, up, 58, "dark_oak_slab", type="top")
    ship.put(24, up + 1, 58, "candle", candles=1)
    ship.put(23, up, 58, "spruce_stairs", facing="west")
    for x, colour in ((13, "green"), (MID, "white"), (15, "green")):
        ship.put(x, up + 2, 52, f"{colour}_wall_banner", facing="south")
    ship.put(25, up, 54, "chest", facing="west")
    for z in (52, 53, 55, 56):
        ship.put(25, up, z, "barrel", facing="west")
    ship.put(18, up, 52, "barrel", facing="east")
    for x in both(9):
        ship.put(x, POOP - 1, 57, "lamp", hanging="true")
    ladder(ship, 9, up, POOP, 53, "north")
    dado(ship, up, 3, 17, 52, 52)
    dado(ship, up, 3, 25, 58, 58)


def transom(ship):
    """The transom: a gallery of stern windows between brass posts, the nameplate, a dark belt with a brass collar round each jet, and two
    rudders on their skegs."""
    for x in range(6, 23):
        ship.put(x, POOP, STERN + 1, "smooth_quartz_slab", type="top")
        ship.put(x, DECK + 1, STERN + 1, "smooth_quartz_slab", type="top")
        for y in (DECK + 2, DECK + 3):
            ship.set(x, y, STERN, "brass" if x in (10, 14, 18) else "glass")
    for x in (10, 14, 18):
        ship.put(x, DECK + 2, STERN + 1, "lantern")
    for x in range(W):
        if ship.at(x, 5, STERN + 1) in ("skydock:exhaust_jet", "skydock:steam_jet"):
            for a in (x - 1, x, x + 1):
                for y in (4, 5, 6):
                    z = STERN if ship.at(a, y, STERN) else STERN - 1        # her sides draw in below the belt
                    if (a, y) != (x, 5) and ship.at(a, y, z) == "skydock:riveted_plating":
                        ship.set(a, y, z, "brass")
    ship.put(MID, DECK, STERN + 1, "nameplate")
    ship.put(MID, POOP + 1, STERN + 1, "white_light", facing="south")
    for x in both(11):
        for y in range(1, 4):
            for z in (58, 59):
                if (x, y, z) not in ship.cells:
                    ship.put(x, y, z, "mangrove_planks")
            ship.put(x, y, 60, "rudder")


def storey(ship, z0, z1, up):
    """One story of the bridge house: white walls three high, with a band of dark windows in pairs between white posts all the way round."""
    for x, z in edge_cells(plan_box(8, 20, z0, z1)):
        post = abs(x - MID) % 3 == 0 if z in (z0, z1) else min(z - z0, z1 - z) == 0 or (z - z0) % 3 == 0
        for y in range(up, up + 3):
            if (x, y, z) not in ship.cells:
                ship.put(x, y, z, "gray_stained_glass_pane" if y == up + 1 and not post else WHITE)


def house_deck(ship, plan, y):
    """A deck of the house: planks inside a green edge."""
    edge = edge_cells(plan)
    lay(ship, plan, y, lambda x, yy, z: "green" if (x, z) in edge else PLANKS)


def curtains(ship, y, colour, *places):
    """Curtains on the white posts between the windows, each (x, z, the way it faces), hung from height y down past the windows."""
    for x, z, side in places:
        ship.put(x, y, z, f"{colour}_wall_banner", facing=side)


def dado(ship, y, x0, x1, z0, z1):
    """Dark panels along the foot of a room's white walls, x0..x1 by z0..z1 inside, wherever nothing stands before them."""
    for x, z in sorted(plan_box(x0, x1, z0, z1)):
        for side, a, c in (("south", x, z - 1), ("north", x, z + 1), ("east", x - 1, z), ("west", x + 1, z)):
            if (x, y, z) not in ship.cells and (a, c) not in plan_box(x0, x1, z0, z1) and ship.at(a, y, c) == "minecraft:white_concrete":
                ship.put(x, y, z, "dark_oak_trapdoor", facing=side, open="true")


def mess(ship):
    """The mess and galley on the poop, warmed by the funnels that pass through it: a table with benches under the forward windows, and aft
    of it, on both sides of the door, the range and the worktop, with cupboards over them and a tiled floor before them."""
    up = POOP + 1
    storey(ship, AFT, 57, up)
    house_deck(ship, plan_box(8, 20, 47, 57), CABIN)
    for x, side in ((8, "east"), (20, "west")):
        door(ship, x, up, 52, side, "dark_oak")
    door(ship, MID, up, 57, "north", "dark_oak")
    for z in range(52, 55):
        ship.put(MID, up, z, "dark_oak_slab", type="top")
        for x in both(13):
            ship.put(x, up, z, "spruce_stairs", facing="west" if x < MID else "east")
    ship.put(MID, up + 1, 52, "candle", candles=3)
    ship.put(MID, up + 1, 54, "candle", candles=2)
    ship.put(MID, CABIN - 1, 53, "lamp", hanging="true")
    for x, what in ((9, "barrel"), (10, "barrel"), (11, "furnace"), (12, "smoker"),
                    (16, "crafting_table"), (17, "barrel"), (18, "barrel"), (19, "barrel")):
        ship.put(x, up, 56, what, **({"facing": "north"} if what != "crafting_table" else {}))
    for x in both(10) + both(11) + both(12):
        ship.put(x, CABIN - 1, 56, "barrel", facing="north")
    for x, z in [(x, z) for x in range(11, 18) for z in (55, 56) if (x, up, z) not in ship.cells]:
        ship.put(x, up, z, "white_carpet" if (x + z) % 2 else "light_gray_carpet")
    for z in (53, 54):
        for x in both(12):
            ship.put(x, up, z, "green_carpet")
    curtains(ship, CABIN - 1, "green", (11, 52, "south"), (MID, 52, "south"), (17, 52, "south"))
    for x in both(9):
        ship.put(x, up, 52, "green_carpet")
    dado(ship, up, 9, 19, 52, 56)


def captains_deck(ship):
    """The chart and radio room, onto which the catwalk leads, and the captain's cabin beside it. Both open on the sun deck between the funnels,
    which the long stairs from the poop to the bridge pass on their way up."""
    up = CABIN + 1
    storey(ship, 47, 52, up)
    house_deck(ship, plan_box(8, 20, 46, 52) | {(x, z) for k in range(1, 8) for x in both(k) for z in range(46, 50)}, BRIDGE)
    for x in range(8, 21):
        ship.put(x, BRIDGE - 1, 46, "smooth_quartz_stairs", facing="south", half="top")
    for x, side in ((7, "east"), (21, "west")):
        for z in (47, 48):
            ship.put(x, BRIDGE - 1, z, "smooth_quartz_stairs", facing=side, half="top")
    for z in range(48, 52):
        for y in range(up, BRIDGE):
            ship.put(15, y, z, "stripped_oak_log")
    door(ship, MID, up, 47, "south", "dark_oak")
    for x in both(12):
        door(ship, x, up, 52, "north", "dark_oak")
    ship.put(9, up, 48, "bookshelf")
    ship.put(9, up + 1, 48, "candle", candles=2)
    ship.put(10, up, 48, "lectern", facing="south")
    ship.put(9, up, 49, "chart_table", facing="east")
    ship.put(9, up, 50, "cartography_table")
    ship.put(14, up, 50, "note_block", instrument="bass", note=0, powered="false")
    ship.put(14, up + 1, 50, "lightning_rod")
    ship.put(14, up + 2, 50, "chain")
    ship.put(14, up, 51, "dark_oak_slab", type="top")
    ship.put(14, up + 1, 51, "panel", facing="west")
    ship.put(13, up, 50, "seat", facing="east")
    for z in (49, 50):
        for x in (10, 11, 12):
            ship.put(x, up, z, "green_carpet")
    ship.put(12, BRIDGE - 1, 50, "lamp", hanging="true")
    curtains(ship, BRIDGE - 1, "green", (11, 48, "south"), (9, 50, "east"), (11, 51, "north"))
    bunk(ship, 19, up, 49, "north", "red")
    ship.put(16, up, 48, "chest", facing="south")
    for y in (up, up + 1):
        ship.put(16, y, 49, "bookshelf")
    for z in (50, 51):
        ship.put(19, up, z, "dark_oak_slab", type="top")
    ship.put(18, up, 51, "spruce_stairs", facing="west")
    ship.put(19, up + 1, 51, "candle", candles=3)
    for x, z in ((17, 49), (18, 49), (17, 50), (18, 50), (16, 50), (16, 51)):
        ship.put(x, up, z, "red_carpet")
    ship.put(17, BRIDGE - 1, 50, "lamp", hanging="true")
    curtains(ship, BRIDGE - 1, "red", (17, 48, "south"), (19, 50, "west"), (17, 51, "north"))
    for x, z in ((14, 48), (12, 51)):                                   # a mat inside each of the chart room's doors
        ship.put(x, up, z, "green_carpet")
    dado(ship, up, 9, 19, 48, 51)
    rails(ship, [(x, 57) for x in range(8, 21)] + [(x, 56) for x in both(8)], up)
    for x in (13, 15):
        ship.put(x, up, 56, "seat", facing="south")
    for x in both(9):
        ship.put(x, up, 53, "hull_lantern")


def wheelhouse(ship):
    """The wheelhouse, glazed to its floor in front and leaning out over the captain's deck, with a ladder in its corner down to the chart
    room, and its wings."""
    up = BRIDGE + 1
    for x, z in edge_cells(plan_box(8, 20, 46, 52)):
        for y in range(up, ROOF):
            post = x in both(8) and z in (46, 50, 52) or z == 46 and x in both(11) or z == 52 and x not in both(12) + both(13)
            ship.put(x, y, z, WHITE if post or y == up and z > 46 else "canopy")
    for x in both(8):
        door(ship, x, up, 49, "east" if x < MID else "west", "dark_oak")
    lay(ship, plan_box(8, 20, 46, 52), ROOF, WHITE)
    lay(ship, plan_box(7, 21, 45, 53), ROOF, "smooth_quartz_slab")
    bridge(ship, MID, up, 48, telegraph=1, panel=(16, up + 1, 51, "north"), chart=(11, up, 48))
    ship.put(17, up, 48, "seat", facing="north")
    ladder(ship, 9, CABIN + 1, BRIDGE, 51, "north")
    rails(ship, [(10, 51)], up)
    ship.put(11, up, 51, "lectern", facing="north")
    ship.put(18, up, 51, "barrel", facing="north")
    ship.put(19, up, 51, "bookshelf")
    curtains(ship, ROOF - 1, "green", (MID, 51, "north"))
    for x in range(9, 20):
        ship.put(x, up, 49, "green_carpet")
    dado(ship, up, 9, 19, 47, 51)
    for x in both(11):
        ship.put(x, ROOF - 1, 49, "lamp", hanging="true")
    for x in both(1):
        rails(ship, [(x, z) for z in range(47, 50)], up)
    for k in range(1, 8):
        for x in both(k):
            ship.put(x, up, 46, WHITE)
    rails(ship, [(x, 49) for k in range(2, 6) for x in both(k)], up)
    ship.put(1, up + 1, 46, "red_light")
    ship.put(W - 2, up + 1, 46, "green_light")
    for x in both(3):
        ship.put(x, up + 1, 46, "searchlight", facing="north")


def funnels(ship):
    """Two slim funnels from the engine hall up through the house, banded in brass and green under black mouths."""
    for x in both(10):
        funnel(ship, x, DECK - 1, 27, STACKS, wall=YELLOW, band="green", lip="slim")
        for a, c in ((x - 1, STACKS), (x + 1, STACKS), (x, STACKS - 1), (x, STACKS + 1)):
            for y, name in ((POOP + 1, "brass"), (24, "brass"), (25, "green"), (27, "polished_blackstone")):
                ship.set(a, y, c, name)


def lookout(ship):
    """The lookout on the wheelhouse roof, with a rail round it, a ladder up from the sun deck, two seats and a signal lamp, and the mast with
    its yard and radar."""
    up = ROOF + 1
    lay(ship, plan_box(9, 19, 47, 51), ROOF, PLANKS, replace=True)
    ladder(ship, MID, CABIN + 1, ROOF, 53, "south")
    rails(ship, edge_cells(plan_box(8, 20, 46, 52)), up, gaps={(MID, 52)})
    for y in range(up, 30):
        ship.put(MID, y, 49, YELLOW if y < 28 else "oak_fence")
    for x in (12, 13, 15, 16):
        ship.put(x, 28, 49, "oak_fence")
    for x in both(12):
        ship.put(x, 29, 49, "flag")
    for x in range(12, 17):
        ship.put(x, 27, 48, "smooth_quartz_slab", type="top")
    ship.put(MID, 30, 49, "white_light")
    ship.put(MID, up, 47, "stripped_oak_log")
    ship.put(MID, up + 1, 47, "searchlight", facing="north")
    for x in both(11):
        ship.put(x, up, 48, "seat", facing="north")


def lifeboats(ship):
    """A lifeboat under each wing of the bridge, slung on two chains, and a lamp under the wing beside it."""
    y = CABIN + 1
    for x in both(4):
        ship.put(x, BRIDGE - 1, 48, "lamp", hanging="true")
    for x in both(2):
        for z in range(45, 51):
            for a in (-1, 0, 1):
                end = z in (45, 50)
                if end and a:
                    continue
                side = {45: "south", 50: "north"}[z] if end else "east" if a < 0 else "west"
                if a or end:
                    ship.put(x + a, y, z, "acacia_stairs", facing=side, half="top")
                else:
                    ship.put(x, y, z, "acacia_planks")
        for z in (47, 48):
            ship.put(x, y + 1, z, "smooth_quartz_slab")
        for z in (46, 49):
            for up in (y + 1, y + 2):
                ship.put(x, up, z, "chain")


def catwalk(ship):
    """The catwalk over the domes: a grating between two lattice girders, on posts between the tanks, with ladders up from the hold and the
    deck, and a stair up to it from the forecastle."""
    for z in range(10, 47):
        ship.put(MID, CABIN, z, "oak_trapdoor", half="top")
        for x in both(13):
            ship.put(x, CABIN, z, "dark_oak_fence")
    flight(ship, 15, POOP + 1, 6, "south", 4, wide=3, under="soffit")
    for k in range(4):
        for x in both(13):
            ship.put(x, POOP + 2 + k, 6 + k, "railing")
    rails(ship, [(x, FORE) for k in range(5, 12) for x in both(k)], POOP + 1)
    for x in both(5) + both(11):
        ship.put(x, POOP + 2, FORE, "lantern")
    for z in GAPS:
        for y in range(1, CABIN + 1):
            ship.set(MID, y, z, "dark_oak_log")
        for x, side in ((13, "west"), (15, "east")):
            ladder(ship, x, 1, CABIN, z, side)
    rails(ship, [(x, z) for x in (13, 15) for z in range(10, 47) if z not in GAPS], CABIN + 1)
    for z in (10, 16, 30, 44):
        for x in (13, 15):
            ship.put(x, CABIN + 2, z, "lantern")


def gantry(ship):
    """The gantry crane, an arch from rail to rail on four wheeled legs, which stand on both sides of the way in from the forward bays: its
    girders with lamps under them, the trolley with chain and load, and the driver's cab with a ladder up the forward leg to a railed landing."""
    row = GAPS[0]
    for x in both(3):
        for z in (row - 3, row + 3):
            for c in (z - 1, z, z + 1):
                ship.put(x, DECK + 1, c, "polished_blackstone")
            for y in range(DECK + 2, 19):
                ship.put(x, y, z, "polished_blackstone" if y in (11, 13) else YELLOW)
        for y, reach in ((17, 2), (19, 3)):
            for z in range(row - reach, row + reach + 1):
                ship.put(x, y, z, YELLOW)
    for x in range(W):
        for z in (row - 1, row + 1):
            ship.put(x, 20, z, "polished_blackstone" if x in both(0) else YELLOW)
    for x in both(0):
        ship.put(x, 20, row, "polished_blackstone")
    for x in (20, 21, 22):
        for z in (row - 1, row, row + 1):
            if (x, z) != (21, row):
                ship.put(x, 21, z, "polished_blackstone")
    ship.put(21, 22, row, YELLOW)
    for y in range(14, 22):
        ship.put(21, y, row, "chain")
    for x in (20, 21, 22):
        ship.put(x, 13, row, "barrel", facing="up")
    ship.put(21, 12, row, "lamp", hanging="true")
    for x in both(10):
        for z in (row - 1, row + 1):
            ship.put(x, 19, z, "lamp", hanging="true")
    lay(ship, plan_box(4, 7, row - 1, row + 1) | {(4, row - 2), (5, row - 2)}, 17, YELLOW)
    rails(ship, [(5, row - 2), (4, row + 1)], 18)
    for x, z in ((5, row - 1), (7, row - 1), (5, row + 1), (7, row + 1)):
        for y in (18, 19):
            ship.put(x, y, z, YELLOW)
    for y in (18, 19):
        for x, z in ((6, row - 1), (6, row + 1), (7, row)):
            ship.put(x, y, z, "glass_pane")
    lay(ship, plan_box(5, 7, row, row), 20, YELLOW)
    ship.put(6, 18, row, "seat", facing="east")
    ladder(ship, 4, DECK + 1, 17, row - 3, "east")


def cargo_decks(ship, hull):
    """The cargo decks: rails with lanterns, out round the bays over the lift jets, the stairs to the forecastle and the poop, a bench on each
    side in the lee of the house, and on each side an accommodation stair from the forward bay to the ground, with a lamp at its foot and one
    halfway."""
    up = DECK + 1
    for x in (4, 25):
        flight(ship, x, up, 47, "south", 4, wide=2, under="soffit")
    for x in (3, 24):
        flight(ship, x, up, 13, "north", 4, wide=2, under="soffit")
    for x in both(5):
        for z in (FORE + 1, AFT - 1):
            ship.put(x, POOP, z, "brass")                               # a railed corner beside the head of each stair
            ship.put(x, POOP + 1, z, "railing")
    for x in both(8) + both(9):
        ship.put(x, up, AFT - 1, "spruce_stairs", facing="south")       # a bench in the lee of the house, under the porthole
    for x, out in ((1, 0), (W - 2, W - 1)):
        flight(ship, x, 0, 34, "north", 9, name="oak_stairs", under="soffit")
        ladder(ship, x, 0, 2, 35, "north")                              # for the last step, in a dock
        for k in range(9):
            ship.put(out, k, 34 - k, "oak_stairs", facing="north")
            ship.put(out, k + 1, 34 - k, "railing")
        for k in (0, 4):
            ship.put(out, k + 2, 34 - k, "lantern")
        for z in GAPS:
            rails(ship, [(out, z + k) for k in range(-2, 3)] + [(x, z - 2), (x, z + 2)], up, gaps={(x, GAPS[0] + 2)})
            for c in (z - 2, z + 2):
                ship.put(out, up + 1, c, "lantern")
    hull.rail(ship, z0=15, z1=44, gaps={(x, z + k) for x in both(2) for z in GAPS for k in (-1, 0, 1)})
    for x in both(2):
        for z in (14, 18, 30, 42, 46):
            ship.put(x, up + 1, z, "lantern")


def poop(ship):
    """The poop: the kitchen garden along both sides of the house, flowers along its outer row and the inner row free for crops, with a barrel
    and a composter on each side, the long stairs up to the bridge, and a bench against the house that looks out over the stern."""
    up = POOP + 1
    for x, out in ((6, 6), (21, 22)):
        flight(ship, x, up, 57, "north", 8, name="smooth_quartz_stairs", wide=2, under="soffit")
        for k in range(8):
            ship.put(out, up + k + 1, 57 - k, "railing")
    for x in both(3):
        beds = {(x, z) for z in range(53, 57)} | {(x + 1 if x < MID else x - 1, z) for z in range(53, 58)}
        hedge = zip(range(53, 57), ("oxeye_daisy", "allium", "cornflower", "red_tulip"))
        garden(ship, beds, up, rim="oak_trapdoor", blooms=[(x, z, bloom) for z, bloom in hedge])
    for x in both(7):
        ship.put(x, up, 53, "barrel", facing="up")
        ship.put(x, up, 54, "composter")
    rails(ship, [(x, AFT) for x in range(5, 24) if not 7 < x < 21], up)
    for x in range(11, 18):
        if x != MID:
            ship.put(x, up, 58, "spruce_stairs", facing="north")


def forecastle(ship, hull):
    """The forecastle: the bosun's store under it, with sailcloth, rope, barrels and nets; on it the clamp, the bell, the anchor windlasses,
    and the foremast with its crow's nest."""
    up = POOP + 1
    ship.put(MID, up, 2, "clamp")
    for y in range(up, 25):
        ship.put(MID, y, 4, YELLOW if y < 21 else "oak_fence")
    ship.put(MID, 25, 4, "white_light")
    ship.put(MID, up + 1, 3, "bell", facing="north")
    ladder(ship, MID, up, 19, 5, "south")
    lay(ship, plan_box(13, 15, 3, 5), 19, "spruce_trapdoor", half="top")
    rails(ship, plan_box(13, 15, 3, 5) - {(MID, 5)}, 20)
    for x in (11, 12, 13, 15, 16, 17):
        ship.put(x, 23, 4, "oak_fence")
    for x in both(11):
        ship.put(x, 24, 4, "flag")
    anchors(ship)
    for z in (5, 6):
        for x in both(inside(hull, DECK + 1, z)):
            ship.put(x, DECK + 1, z, "barrel", facing="south")
    for z in (4, 6, 8):
        for x in both(hull.side(DECK + 2, z)):
            ship.set(x, DECK + 2, z, "porthole")
    for x in (*both(9), *both(10)):
        ship.remove(x, DECK + 2, 6 if x in both(9) else 5)              # the lining is open behind the two forward portholes
    ship.put(11, DECK + 1, 6, "crafting_table")
    ship.put(17, DECK + 1, 6, "stonecutter", facing="south")
    ship.put(MID, DECK + 1, 3, "loom", facing="south")
    for x in both(13):
        for y in range(DECK, POOP):
            ship.set(x, y, 6, "chain")
    for x, what, high in ((9, "barrel", 3), (10, "white_wool", 1), (11, "green_wool", 2), (12, "white_wool", 1),
                          (17, "hay", 1), (18, "barrel", 1), (19, "barrel", 3)):
        for y in range(DECK + 1, DECK + 1 + high):
            ship.put(x, y, 8, what, **({"facing": "north"} if what == "barrel" else {"axis": "x"} if what == "hay" else {}))
    for x in (13, 14, 15):
        for y in (DECK + 2, DECK + 3):
            ship.put(x, y, 8, "net", facing="north")
    ship.put(MID, POOP - 1, 6, "lamp", hanging="true")


def anchors(ship):
    """An anchor on each bow, hung on its chain from a black hawse pipe, its windlass on the forecastle with the chain running forward, and lamps
    on both sides of the stem, inside the bulwark and out."""
    for x in both(2):
        ship.set(x, 10, 11, "black")
        for y in range(6, 10):
            ship.put(x, y, 11, "chain")
        ship.put(x, 5, 11, "polished_blackstone")
        for z, side in ((10, "north"), (12, "south")):
            ship.put(x, 5, z, "polished_blackstone_stairs", facing=side)
    for x in both(13):
        ship.put(x, 7, 3, "lamp", hanging="true")
    for x in both(12):
        ship.put(x, POOP + 1, 2, "lantern")
    for x in both(9) + both(10) + both(11):
        ship.put(x, POOP + 1, 6, "grindstone", face="floor", facing="south")
    for x in both(10):
        for z in (4, 5):
            if (x, POOP + 1, z) not in ship.cells:
                ship.put(x, POOP + 1, z, "chain", axis="z")
