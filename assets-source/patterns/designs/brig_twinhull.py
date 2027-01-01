"""The Brasswing Catamaran, a racing yacht made by an instrument maker: two bottle-green needle hulls side by side with an open channel
between them, a slim cigar of gas over each, and three brass arches binding the pair. From the posts of the first arch spread her wings: two
great folding fans half opened, brass ribs with cream canvas between. A fin of the same canvas stands on the tail of each cigar.

The deck that joins the hulls begins amidships. On it stands the pilot house, a round glass dome whose floor is the dial of a watch, and
behind that the engine in a glass case, with its funnel between the cigars and a door to the deck on either side. Ahead of the deck two nets
lie over the drop, and the gangway runs down between them, so that she is boarded between her own bows. A long garden bed fills the middle
of each foredeck, and flowers the four corners about the dome.

A stair beside the dome leads down into each hull. To port are the berths forward, the galley abaft the stair and a reading corner in the
stern; to starboard the workshop forward, with two garden beds under the lamps of its bow, and the hold abaft the stair."""
from shipkit import *

FAMILIES["gilt"] = "stripped_oak_wood", "oak_stairs", "oak_slab"      # her smooth golden trim; what carries a load is brass plating

W, L = 47, 45
CX, MID = 23.5, 23                     # the ship's middle, and its middle column
HX, HULL, SIDE = 15.5, 15, 12          # the port hull's middle, its middle column and its outermost column
HOLD, PIT, DECK = 0, 4, 5              # the floors: the hulls' rooms, the engine's and the deck
BRIDGE, DOME, CASE = 21, 28, 37        # the first row of the deck between the hulls, and the middle rows of the dome and the engine's case
ARCHES = (20, 28, 36)                  # the rows of the arches
PORTS = (14, 16, 18, 22, 24, 26, 30, 32, 34, 38)                     # and of the portholes, three to a bay between the arches
LIGHTS = (15, 18, 31, 34, 37)          # the rows of the round lights in the deck, a pair to each


def build(steam=False):
    ship = Ship("brig_twinhull", "brig", (W, 23, L))
    hull = lay_hull(ship)
    bag = cigar(ship)
    tail(ship)
    arches(ship, bag)
    fan(ship)
    foredeck(ship)
    side_deck(ship, hull)
    mirror(ship)
    bridge_deck(ship)
    pilot_house(ship)
    engine_case(ship)
    dome_beds(ship)
    between_the_bows(ship)
    port_rooms(ship)
    starboard_rooms(ship)
    gas(ship, [bag.room, {(W - 1 - x, y, z) for x, y, z in bag.room}], 6.0)
    light(ship)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, W - 1 - x


def top(ship, x, z, below=99):
    """The height of the topmost block of a column under a height."""
    return max(b for a, b, c in ship.cells if (a, c) == (x, z) and b < below)


def lay_hull(ship):
    """The port hull: a needle bow, a fine run to midships, and a stern drawn out to a brass nozzle; brass along the sheer, a dark bottom."""
    hull = Hull(HX, 0, L, beam=curve((0, .5), (3.5, .7), (9, 2.3), (14, 3.2), (19, 3.5), (34, 3.5), (39, 2.7), (42, 1.7), (45, 1.4)),
                keel=curve((0, 9.2), (2, 6.9), (5, 3.9), (9, 1.4), (14, 0), (33, 0), (37, .6), (41, 2.1), (45, 3.6)),
                sheer=curve((0, 10.1), (4, 8.3), (10, 6.8), (17, 6), (33, 6), (39, 6.3), (45, 7)),
                section=curve((0, 1.6), (8, 2.2), (17, 3), (34, 3), (43, 2.2)))

    def planking(x, y, z):
        if z > 42:
            return "brass+"
        if y >= math.floor(hull.sheer(z + .5) - .3) or z < 9 and x == HULL and y < hull.keel(z + .5) + .8:
            return "gilt"
        return "dark_oak" if y + .5 < hull.keel(z + .5) + 1.6 else "green"
    hull.draw(ship, planking, ribs=0)
    hull.floor(ship, DECK, "jungle_planks")
    hull.ports(ship, 3, PORTS)
    ship.set(HULL, 9, 0, "oak_stairs", facing="south", half="top")
    ship.remove(HULL, 8, 0)
    for z in (43, 44):
        for y, half in ((DECK - 1, "top"), (DECK + 1, "bottom")):
            ship.set(HULL - 1, y, z, "oak_stairs", facing="east", half=half)
            ship.set(HULL + 1, y, z, "oak_stairs", facing="west", half=half)
    return hull


def cigar(ship):
    """The gas over the port hull: cream canvas pointed at both ends, tipped in brass, hooped where the arches hold it and gilt along its waist;
    a chain runs from its nose to the head of the garden, and another from its tail to the sternpost."""
    def canvas(x, y, z):
        return "brass" if z < 14 or z > 42 or z in ARCHES else "gilt" if y == 14 or x == HULL and y > 14 else "sandstone"
    bag = balloon(ship, HX, 14.5, 12, 45, 3.5, canvas, profile=lambda t: 1 - abs(2 * t - 1) ** 2.8)
    for z in (24, 32):
        ship.put(HULL, 10, z, "lamp", hanging="true")
    for z in (15, 42):
        for y in range(top(ship, HULL, z, 10) + 1, min(b for a, b, c in ship.cells if (a, c) == (HULL, z) and b > 10)):
            ship.put(HULL, y, z, "chain")
    return bag


def tail(ship):
    """What steers her, to port: a fin of canvas with a brass leading edge, raked aft from the back of the cigar. A lantern hangs under each end
    of the cigar, so that both points show at night."""
    for z in range(39, L):
        for y in range(max(z - 28, top(ship, HULL, z)) + 1, z - 23):
            ship.put(HULL, y, z, "brass" if y == z - 24 else "smooth_sandstone")
    for z in (13, 43):
        ship.put(HULL, 13, z, "lamp", hanging="true")


def arches(ship, bag):
    """Three brass arches from hull to hull, each springing from a strap on the hull's side and passing close round both cigars, whole
    where one lies in a cigar's skin; a chain along their crowns holds the three together."""
    for z in ARCHES:
        y, path = 3, []
        for x in range(SIDE - 1, MID + 1):
            crown = max(12, DECK + int(17.3 * (1 - ((CX - x - .5) / (CX - SIDE + 1)) ** 2.6) ** (1 / 2.6)))
            path += [(x, up) for up in range(y, crown + 1)]
            y = crown
        for x, y in path:
            west, east, up, down = ((x - 1, y) in path, (x + 1, y) in path or x == MID, (x, y + 1) in path, (x, y - 1) in path)
            if x > SIDE - 1 and not west and not up:
                ship.set(x, y, z, "oak_stairs", facing="east")
            elif x > SIDE - 1 and not east and not down and (x, y, z) not in bag.skin:
                ship.set(x, y, z, "oak_stairs", facing="west", half="top")
            else:
                ship.set(x, y, z, "brass" if y < 13 or y == crown else "stripped_oak_wood")
        ship.put(SIDE - 1, 2, z, "oak_stairs", facing="east", half="top")
        ship.put(MID, y + 1, z, "pennant")
        for up in (y - 1, y - 2):
            ship.put(MID, up, z, "chain")
        ship.put(MID, y - 3, z, "lamp", hanging="true")
    for z in range(ARCHES[0] + 1, ARCHES[-1]):
        if z not in ARCHES:
            ship.put(MID, y, z, "chain", axis="z")


def fan(ship):
    """The port wing, a folding fan half opened: five brass ribs spread from a boss at the foot of the first arch, and between them four
    blades of canvas, each lying a row aft of the one below it. Lanterns hang from the ends of two of the ribs, and one stands on the tip of
    the topmost, so that the whole fan shows at night."""
    x0, y0, z0 = SIDE - 2, DECK + 3, ARCHES[0]
    slopes = ((1, 0), (5, 2), (1, 1), (1, 2), (1, 6))            # each rib's run, cells out to cells up
    turn = [math.atan2(up, out) for out, up in slopes]

    def reach(t):
        return 1 / math.hypot(math.cos(t) / 10.9, math.sin(t) / 13.6)

    def edge(u, v, n):
        t = math.atan2(v, u)
        k = (t - turn[n]) / (turn[n + 1] - turn[n])
        return reach(t) - .7 - 2.8 * k * (1 - k) if 0 < k < 1 else 0
    leaves = [{(u, v) for u in range(11) for v in range(1, 15) if math.hypot(u, v) <= edge(u, v, n)} for n in range(4)]
    ribs = []
    for (out, up), t in zip(slopes, turn):
        run = [(i, int(i * up / out + .5)) if out >= up else (int(i * out / up + .5), i) for i in range(16)]
        last = max(i for i, (u, v) in enumerate(run) if any({(u + 1, v), (u - 1, v), (u, v + 1), (u, v - 1)} & leaf for leaf in leaves))
        ribs.append([p for p in run[:last + (1 if out < up / 3 else 2)] if p[0] < 11])
    for n, leaf in enumerate(leaves):
        frame = set(ribs[n + 1] + ribs[0] * (n == 0)) | {(0, 0), (1, 0), (0, 1)}   # each blade hangs from the rib above it, the first on both
        leaf = leaf - set(ribs[n]) - frame
        for (a, b), (c, d) in zip(ribs[n + 1], ribs[n + 1][1:]):
            if a != c and b != d and not {(a, d), (c, b)} & (leaf | frame):
                frame.add((c, b))
        for u, v in leaf | frame:
            ship.set(x0 - u, y0 + v, z0 + n, "brass" if (u, v) in frame else "smooth_sandstone")
    for n in (1, 2):
        u, v = ribs[n][-1]
        while (x0 - u, y0 + v, z0 + n - 1) in ship.cells:
            v -= 1
        ship.put(x0 - u, y0 + v, z0 + n - 1, "lamp", hanging="true")
    u, v = ribs[4][-1]
    ship.put(x0 - u, y0 + v + 1, z0 + 3, "lantern")
    ship.put(x0, y0, z0 - 1, "white_light", facing="north")
    ship.put(x0 - 10, y0 + 1, z0, "red_light")


def foredeck(ship):
    """The foredeck in the sun: one long bed down its middle, with a composter and a barrel where the path round it ends."""
    up = DECK + 1
    garden(ship, plan_box(HULL, HULL, 5, 13), up, rim="dark_oak_trapdoor",
           blooms=[(HULL, 5, "azure_bluet"), (HULL, 9, "oxeye_daisy"), (HULL, 13, "cornflower")])
    ship.put(HULL, 8, 0, "figurehead")
    ship.put(HULL, 9, 2, "lantern")
    ship.put(13, up, 14, "composter")
    ship.put(17, up, 14, "barrel", facing="up")
    for x, side in ((13, "east"), (17, "west")):
        for z in (10, 11):
            ship.set(x, up, z, "oak_stairs", facing=side)


def side_deck(ship, hull):
    """The deck over the hull: the stair down, its rail, and the rope ladder over the side to climb aboard by. Round lights in pairs let the
    day into the rooms below; two chairs look out over the side, and a low table stands by the bench at the quarter. A rail runs from the
    garden to the quarter, and there the gunwale rises to the nozzle."""
    up = DECK + 1
    flight(ship, 14, HOLD + 1, 22, "south", 5, "jungle_stairs", wide=2, under="soffit")
    rails(ship, [(15, z) for z in range(22, 27)] + [(13, 21), (14, 21)], up)
    for z in LIGHTS:
        for x in (HULL - 1, HULL + 1):
            ship.set(x, DECK, z, "porthole")
    hull.ladder(ship, 31, sides=("port",))
    for x, z in ((18, 37), (17, 38), (17, 39), (17, 40), (16, 41)):
        ship.remove(x, up, z)
        ship.set(x, DECK, z, "jungle_planks")
    hull.rail(ship, z0=13, z1=38, gaps={(18, z) for z in range(15, L)})
    ahead = [(SIDE, 12), (SIDE, 13), (18, 12), (18, 13)]
    for x, z in ahead:
        ship.remove(x, up, z)
        ship.set(x, DECK, z, "stripped_oak_wood")
    rails(ship, ahead, up)
    for x, z in ((13, 38), (13, 39), (13, 40), (14, 41), (14, 42)):
        ship.set(x, up, z, "oak_stairs", facing="east")
    for z in (30, 32):
        ship.put(SIDE, up + 1, z, "lantern")                    # either side of the gap in the rail where the ladder comes up
    for z in (32, 33):
        ship.put(14, up, z, "seat", facing="west")
    for z in (38, 39):
        ship.put(16, up, z, "oak_slab", type="top")
    ship.put(16, up + 1, 38, "candle", candles=3)


def bridge_deck(ship):
    """The deck between the hulls, from amidships to the stern; a walk with a rail runs round behind the engine. On the tail of each hull, at
    either end of that walk, stand a lantern and a flag."""
    lay(ship, plan_box(17, 29, BRIDGE, 42), DECK, lambda x, y, z: "brass" if z == 42 else "jungle_planks")
    rails(ship, plan_box(17, 29, 42, 42), DECK + 1)
    for x in both(17):
        ship.put(x, PIT, 42, "oak_stairs", facing="west" if x < MID else "east", half="top")
    for x in range(18, 29):
        ship.put(x, PIT, 42, "oak_stairs", facing="north", half="top")
    for x in both(HULL):
        ship.put(x, top(ship, x, 43, 10) + 1, 43, "lantern")
        ship.put(x, DECK + 2, 44, "flag")


def pilot_house(ship):
    """The pilot house: a round glass dome with four brass ribs on a brass bezel; its floor is the dial of a watch at three o'clock, with the
    helm at twelve. The ship's bell hangs outside, where one comes aboard."""
    up = DECK + 1
    dome = form(ship, lambda x, y, z: math.hypot(x - CX, z - DOME - .5, max(0, y - 7.5)) <= 5.5, (18, up, DOME - 5), (28, 12, DOME + 5),
                lambda x, y, z: "brass" if y == up else "minecraft:glass", smooth=False, about=CX)
    for x, y, z in dome.ribs:
        if y == up:
            ship.remove(x, y, z)
    rib = {up + 1: (4, 3), up + 2: (4, 3), up + 3: (4, 3), up + 4: (3, 3), up + 5: (2, 2)}
    for x, y, z in dome.skin:
        a, b = abs(x - MID), abs(z - DOME)
        if (a, b) == rib.get(y) or y == 12 and a + b < 2:
            ship.set(x, y, z, "brass")
    for x in range(-4, 5):
        for z in range(-4, 5):
            if math.hypot(x, z) < 4.6:
                hour = (abs(x), abs(z)) in ((0, 4), (2, 3), (3, 2), (4, 0))
                hand = x == 0 and -4 < z < 0 or z == 0 and 0 < x < 3
                ship.set(MID + x, DECK, DOME + z, "gray_concrete" if hour or hand else "brass" if x == z == 0 else "smooth_sandstone")
    bridge(ship, MID, up, 24, telegraph=1, panel=(MID - 1, up, 24), chart=(26, up, 25), seat=True)
    ship.put(20, up, 25, "stabiliser")
    for x in both(21) + both(22):
        ship.put(x, up, 32, "jungle_stairs", facing="south")
    for x in both(18):
        door(ship, x, up, DOME, "east" if x < MID else "west", "jungle", hinge="left" if x < MID else "right")
    ship.put(21, up, DOME - 6, "bell", facing="north")
    ship.put(MID, 13, DOME, "lantern")
    ship.put(MID, 11, DOME, "chain")
    ship.put(MID, 10, DOME, "lamp", hanging="true")


def engine_case(ship):
    """The engine, shown off like the movement of a carriage clock: brass pillars, round-headed panes on every side, a round roof. It stands a
    step below the deck, and one can walk across before it from a door on either side; the bunker is by the starboard one, and its feed line
    crosses overhead to the boiler. The steam goes aft under the deck to a jet in the stern of each hull."""
    up = DECK + 1
    inside, sides = plan_box(19, 27, CASE - 2, CASE + 2), plan_box(18, 28, CASE - 3, CASE + 3)
    lay(ship, sides - inside, up, "brass")
    for y in range(up + 1, 10):
        for x, z in sides - inside:
            post = x in (21, 25) or z == CASE or x in (18, 28) and abs(z - CASE) == 3
            ship.put(x, y, z, "brass" if post else "minecraft:glass")
    for z in (CASE - 3, CASE + 3):
        for x, side in ((19, "west"), (20, "east"), (22, "west"), (24, "east"), (26, "west"), (27, "east")):
            ship.set(x, 9, z, "oak_stairs", facing=side, half="top")
    for x in both(18):
        for z, side in ((CASE - 2, "north"), (CASE - 1, "south"), (CASE + 1, "north"), (CASE + 2, "south")):
            ship.set(x, 9, z, "oak_stairs", facing=side, half="top")
    roof(ship, 18, 28, CASE - 3, CASE + 3, 10, 2.6, lambda x, y, z: "brass+" if abs(z - CASE) == 3 else "green", kind="barrel",
         ends="minecraft:glass")
    for x in both(17):
        for z in range(CASE - 1, CASE + 3):
            ship.put(x, up, z, "jungle_stairs", facing="east" if x < MID else "west")
    for x, z in inside:
        ship.remove(x, DECK, z)
        ship.set(x, PIT, z, "dark_oak_planks")
    door(ship, MID, up, DOME + 5, "south", "jungle")
    for x, side in zip(both(18), ("east", "west")):
        door(ship, x, up, CASE - 2, side, "jungle", hinge="right" if side == "east" else "left")
        ship.put(x + 1 if x < MID else x - 1, PIT + 1, CASE - 2, "jungle_stairs", facing=OPPOSITE[side])
    ship.clear((MID, up, CASE - 3), (MID, up + 1, CASE - 3))
    ship.set(MID, DECK, CASE - 3, "jungle_stairs", facing="north")
    outlets = drive(ship, "steam_engine_medium", MID - 1, PIT + 1, CASE - 1)
    store(ship, "steam", 27, PIT + 1, CASE - 1, "west")
    for z in (37, 38):
        ship.put(27, PIT + 1, z, "barrel", facing="west")
    heads = {(x, z) for x, z in inside if (x in (19, 27) or abs(z - CASE) == 2) and x not in (21, 23, 25) and z != CASE}
    lay(ship, heads, 9, "minecraft:glass")                                # a pane behind each round head keeps the wind out
    for x, y in ((27, 6), (27, 7), (27, 8), (26, 8), (25, 8)):              # the feed line, from the bunker over the aisle to the boiler
        ship.put(x, y, CASE - 1, "conduit")
    ship.put(26, 10, CASE, "lamp", hanging="true")
    funnel(ship, MID, 11, 22, CASE + 1, wall="green", lip="slim", collar="brass")
    for x, y, z in list(ship.cells):
        if abs(x - MID) + abs(z - CASE - 1) == 1 and y in (15, 22):
            ship.set(x, y, z, "brass" if y == 15 else "black")
    under = {(x, PIT, z) for x in range(13, 34) for z in (39, 40, 41)} | {(x, y, z) for x in both(HULL) for y in (PIT, DECK) for z in (42, 43)}
    plumb(ship, "steam", outlets, [(x, DECK, 44, "south") for x in both(HULL)], inside=under,
          through=("dark_oak", "green", "brass+", "jungle_planks"))
    for x, z in plan_box(19, 27, 22, 41):
        if (x, PIT, z) not in ship.cells:
            ship.put(x, PIT, z, "dark_oak_log" if z % 4 == 2 else "dark_oak_planks", **({"axis": "x"} if z % 4 == 2 else {}))
    ship.put(MID, DECK, 43, "nameplate")


def dome_beds(ship):
    """Flowers in the four corners that the round dome leaves of the square deck."""
    for x0, x1 in ((20, 19), (26, 27)):
        garden(ship, {(x0, 23), (x1, 23), (x1, 24)}, DECK + 1, rim="dark_oak_trapdoor",
               blooms=[(x0, 23, "azure_bluet"), (x1, 23, "oxeye_daisy"), (x1, 24, "azure_bluet")])
        garden(ship, {(x0, 33), (x1, 33), (x1, 32)}, DECK + 1, rim="dark_oak_trapdoor",
               blooms=[(x0, 33, "cornflower"), (x1, 33, "lily_of_the_valley"), (x1, 32, "oxeye_daisy")])


def between_the_bows(ship):
    """Forward of the deck: a brass spar with the searchlights and the clamp, two nets to lie in over the drop, and the gangway between."""
    up = DECK + 1
    for x in range(19, 28):
        ship.put(x, DECK, 14, "brass")
    for x in both(19) + both(20) + both(21):
        for z in range(15, BRIDGE):
            ship.put(x, DECK, z, "iron_trapdoor", half="top")
    rails(ship, [(x, z) for x in both(21) for z in range(14, BRIDGE)] + [(x, 14) for x in both(19)], up)
    for x in both(21):
        ship.put(x, up + 1, 14, "lantern")
    for x in both(20):
        ship.put(x, up, 14, "searchlight", facing="north")
    ship.put(MID, up, 14, "clamp")
    for x in (MID - 1, MID, MID + 1):
        ship.set(x, DECK, BRIDGE, "ramp", facing="north")


def port_rooms(ship):
    """The port hull: four berths forward on the turn of the bilge; abaft the stair the galley, its counter down one side and a long table down
    the other, and up a step in the stern the reading corner. One green runner leads through it all."""
    up = HOLD + 1
    bulkhead(ship, 20, 15)
    for x, side in ((13, "east"), (17, "west")):
        for z in (15, 18):
            bunk(ship, x, up + 1, z, "north", "white")
        for z in (17, 18):
            ship.put(x, up, z, "barrel", facing=side)
        ship.put(x, up + 1, 16, "bookshelf")
        ship.put(x, up, 19, "jungle_stairs", facing="south")
    for x, what in ((14, "bookshelf"), (15, "barrel[facing=south]"), (16, "bookshelf")):
        ship.put(x, up + 1, 10, what)
    for z in [*range(11, 20), *range(21, 36)]:
        ship.put(15, up, z, "green_carpet")
    for x, z in ((15, 10), (15, 13), (15, 18), (16, 24), (15, 31), (15, 34)):
        ship.put(x, DECK - 1, z, "lamp", hanging="true")
    for z, what in ((27, "barrel"), (28, "barrel"), (29, "smoker"), (30, "furnace"), (32, "barrel"), (33, "barrel")):
        ship.put(13, up, z, what, facing="east")
    ship.put(13, up, 31, "crafting_table")
    for z in range(28, 33):
        ship.put(13, up + 1, z, "dark_oak_trapdoor", facing="east", half="top")
        ship.put(17, up, z, "jungle_stairs", facing="east")
    for z, what in ((29, "flower_pot"), (31, "candle[candles=2]")):
        ship.put(13, up + 2, z, what)
    for z in (29, 30, 31):
        ship.put(16, up, z, "oak_slab", type="top")
    ship.put(16, up + 1, 30, "candle", candles=3)
    for x in (13, 14):
        ship.put(x, up, 24, "barrel", facing="south")
    beams(ship, 15, 16, 28)
    stern_step(ship, 15)
    for x in (14, 15, 16):
        ship.put(x, up + 1, 38, "jungle_stairs", facing="south")
        for y in (up + 2, up + 3):
            ship.put(x, y, 39, "bookshelf")
    ship.put(16, up + 1, 37, "lectern", facing="north")
    ship.put(15, up + 1, 37, "green_carpet")
    ship.put(14, up + 1, 37, "green_carpet")


def starboard_rooms(ship):
    """The starboard hull: the workshop forward, tools down both sides, and in its bow two lamplit garden beds either side of a path, with a
    composter and a barrel before them and more barrels where the path ends; abaft the stair the hold, barrels down one side and stacked in
    the stern, the other side clear for chests."""
    up = HOLD + 1
    bulkhead(ship, 20, 31)
    garden(ship, {(x, z) for x in (30, 32) for z in (12, 13, 14)}, up)
    ship.put(30, up, 15, "composter")
    ship.put(32, up, 15, "barrel", facing="up")
    for x in (30, 31, 32):
        ship.put(x, up + 1, 10, "barrel", facing="south")
    for z, what in ((17, "smithing_table"), (18, "cartography_table"), (19, "barrel[facing=west]")):
        ship.put(33, up, z, what)
    for z, what in ((17, "crafting_table"), (18, "loom[facing=east]"), (19, "barrel[facing=east]")):
        ship.put(29, up, z, what)
    for z, what in ((15, "stonecutter"), (16, "grindstone")):
        ship.put(33, up + 1, z, what, facing="west")
    for z, what in ((15, "candle[candles=2]"), (16, "barrel[facing=east]")):
        ship.put(29, up + 1, z, what)
    for x, z in ((31, 10), (31, 14), (31, 18), (30, 24), (31, 31), (31, 34)):          # the first two light the beds
        ship.put(x, DECK - 1, z, "lamp", hanging="true")
    for z in range(28, 34):
        for y in (up, up + 1):
            ship.put(33, y, z, "barrel", facing="west")
    for z in (28, 29):
        ship.put(29, up, z, "chest", facing="east")
    for x in (32, 33):
        ship.put(x, up, 24, "barrel", facing="south")
    beams(ship, 31, 16, 28)
    stern_step(ship, 31)
    for x in (30, 31, 32):
        for y, z in ((up + 1, 38), (up + 2, 39), (up + 3, 39)):
            ship.put(x, y, z, "barrel", facing="north")


def bulkhead(ship, z, x):
    """A wall across a hull at row z, from its floor to the deck: pale panels in a gilt frame, with a door in the middle column x."""
    for y in range(HOLD + 1, DECK):
        lay(ship, plan_box(x - 2, x + 2, z, z), y, lambda a, b, c: "stripped_oak_wood" if abs(a - x) == 1 else "jungle_planks")
    door(ship, x, HOLD + 1, z, "south", "jungle")


def beams(ship, x, *rows):
    """A slim gilt beam under the deck across a hull at each row, about its middle column x, with a knee at either end."""
    for z in rows:
        lay(ship, plan_box(x - 1, x + 1, z, z), DECK - 1, "oak_slab", type="top")
        for a, side in ((x - 2, "west"), (x + 2, "east")):
            ship.put(a, DECK - 1, z, "oak_stairs", facing=side, half="top")


def stern_step(ship, x):
    """The after end of a hull about its middle column x, where the bottom rises: a step up under the last arch, and a floor and lamps there."""
    beams(ship, x, 36)
    for a in (x - 1, x, x + 1):
        ship.put(a, HOLD + 1, 36, "jungle_stairs", facing="south")
    ship.put(x, HOLD + 1, 37, "dark_oak_planks")
    ship.put(x, HOLD + 2, 39, "dark_oak_planks")
    ship.put(x, DECK - 1, 37, "lamp", hanging="true")
    for a in (x - 2, x + 2):
        ship.put(a, HOLD + 3, 36, "lamp")
