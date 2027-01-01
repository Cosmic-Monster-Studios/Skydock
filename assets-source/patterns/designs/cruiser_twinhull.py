"""The Cloudsplitter: a catamaran of two long, narrow hulls with a tall fin of a gasbag on each, leaning outward, and between the fins, high over
the channel, a street in the sky.

The street is her bridge deck, carried on arches from hull to hull: in front the wheelhouse, with the chart room behind the helm, then the
conservatory with the garden beds, an open court with a tree, and the saloon, with a balcony over the jets. Under it the engine hall hangs between
the hulls, open to both through a colonnade; from its porch steps lead down to the ground. The port hull holds the berths, the mess, the galley and
the captain's cabin, the starboard hull the hold, the workshop and the root cellar, and there is a locker in each bow. Stairs fore and aft lead up
from both hulls to the walks along the foot of the fins, a gallery inboard and a promenade outboard with a gate through the fin between them, and on
up to the street.

The steam twin has two steam engines in line where the turbine stands, and four jets, two in each hull, in place of one in each and one between
them. Her two funnels rise through the conservatory and the court where the trees stand."""
from shipkit import *

FAMILIES["hull"] = ("smooth_stone", "polished_diorite_stairs", "smooth_stone_slab")

CX, MID, HULL = 18.5, 18, 6      # the ship's middle, its middle column, and that of the port hull
LONG = 57
WALK, STREET = 5, 9              # the hulls' decks and the bridge deck; the lowest floor is the hulls' own bottom, at 0
PEAK, BERTHS = 13, 24            # the forward bulkheads of the hulls
HALL, STERN = 28, 47             # the end walls of the engine hall; the hulls' after bulkheads stand in line with the second
TRANSOM = 54                     # the hulls' end wall, with the jets in it; their nozzles reach two rows further
WHEEL, GLASS, SALOON = (10, 18), (22, 38), (46, 53)      # the three cars of the street, first row and last
FRAME, DARK = "stripped_spruce_wood", "spruce_wood"


def build(steam=False):
    id, twin_of = steam_variant("cruiser_twinhull", steam)
    ship = Ship(id, "cruiser", (37, 28, LONG), steam_twin_of=twin_of)
    hull = lay_hull(ship)
    stairs(ship)
    bag = blade(ship)
    gate(ship, bag)
    walks(ship)
    bulkheads(ship, hull)
    beams(ship)
    mirror(ship)
    street(ship)
    engine_hall(ship)
    engines(ship, steam)
    port_hull(ship)
    starboard_hull(ship)
    wheelhouse(ship)
    conservatory(ship, steam)
    court(ship, steam)
    saloon(ship)
    finery(ship)
    rooms = [bag.room, {(36 - x, y, z) for x, y, z in bag.room}]
    gas(ship, rooms, 5.9)
    light(ship)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 36 - x


def spline(points, n=8):
    """The points of a smooth line through `points`."""
    ends, out = [points[0]] + points + [points[-1]], []
    for a, b, c, d in zip(ends, ends[1:], ends[2:], ends[3:]):
        for i in range(n):
            t = i / n
            out.append(tuple(.5 * (2 * q + (r - p) * t + (2 * p - 5 * q + 4 * r - s) * t * t + (3 * q - p - 3 * r + s) * t ** 3)
                             for p, q, r, s in zip(a, b, c, d)))
    return out + [points[-1]]


# The cutting edge, from the head of the stem over the foredeck and up the blade to its tip, and the edge that falls from there to the stern:
# (row, height)
EDGE = spline([(-.2, 3.1), (4.5, 4.3), (9, 5.4), (13, 7.0), (18, 9.8), (23.5, 13.3), (29, 17.1), (34.5, 20.9), (40, 24.2), (45, 26.7), (50.5, 28)])
TAIL = spline([(50.5, 28), (48.8, 24.6), (46.9, 20.6), (45.7, 16.6), (45.8, 13), (47.2, 10.2), (49.6, 8.2), (52, 6.8), (53.8, 5.6)])


def near(line, z, y):
    """How far (z, y) lies from a line in the ship's side view."""
    return min(math.hypot(z - a - t * (c - a), y - b - t * (d - b)) for (a, b), (c, d) in zip(line, line[1:])
               for t in [max(0, min(1, ((z - a) * (c - a) + (y - b) * (d - b)) / ((c - a) ** 2 + (d - b) ** 2 + 1e-9)))])


# The port hull's lines over real z: half its width, and the heights of its bottom and of its deck
BEAM = curve((0, .5), (2.5, .6), (5, 1.5), (9, 2.6), (14, 3.7), (18.5, 4.5), (48, 4.5), (51, 4.3), (55, 3.1))
KEEL = curve((0, .8), (1.5, .4), (4, 0), (48, 0), (51.5, .3), (55, 1.4))
TOP = curve((0, 3), (5, 3.6), (9, 4.5), (13, 5.6), (15, 6), (57, 6))


def lay_hull(ship):
    """The port hull: a plumb, wave-piercing bow with a copper spine down its foredeck, straight sides on a turned bilge, and a stern drawn in round
    its nozzle. A dark rim edges the foredeck and runs out into the edge of the deck."""
    def inside(x, y, z):
        u, b, k = abs(x - HULL - .5), BEAM(z), KEEL(z)
        if not (k <= y <= TOP(z) and 0 <= z <= TRANSOM + 1):
            return False
        bilge = min(1.6, b)
        return u <= max(.5, b if y > k + bilge else b - bilge + math.sqrt(max(0, bilge ** 2 - (k + bilge - y) ** 2)))

    def paint(x, y, z):
        if y + .5 < 2 + max(0, 8 - z) * .4 or z < 3:
            # the floor of the rooms is the bottom itself: dark planks between a red keel band and red bilges, and copper only above them, at the stem
            return "dark_oak" if y == 0 and z > PEAK and 0 < abs(x - HULL) < 3 else "acacia" if y < 2 else "copper"
        if y + 1.5 > TOP(z + .5) and y >= int(TOP(z + .5) - .3):
            return "dark_oak" if abs(x - HULL) + 1 > BEAM(z + .5) - .3 or z == TRANSOM else "spruce"
        return "hull"
    hull = form(ship, inside, (HULL - 5, 0, 0), (HULL + 5, 6, TRANSOM), paint, about=HULL + .5)
    for z in range(16, TRANSOM):     # the deck stands out past the sides on a molding, inboard as far as the gallery
        for x in [HULL - (5 if z < 52 else 4)] + ([HULL + 5] if z < 20 else []):
            ship.set(x, WALK, z, "dark_oak_planks")
            ship.set(x, WALK - 1, z, "polished_diorite_stairs", facing="east" if x < HULL else "west", half="top")
    for z in range(18, 51, 4):
        ship.set(2, 3, z, "porthole")
    for z in (18, 22):
        ship.set(10, 3, z, "porthole")
    nozzle(ship, HULL, 3, TRANSOM + 1)
    for z in (52, 53, 54):           # the skeg, and the rudder on it
        ship.set(HULL, 0, z, "acacia_planks")
    ship.put(HULL, 0, 55, "rudder", facing="south")
    return hull


def nozzle(ship, x, y, z):
    """A round nozzle about column x and height y, five across and two rows deep from row z on: a teal ring with a copper lip."""
    for a in range(-2, 3):
        for b in range(-2, 3):
            if max(abs(a), abs(b)) == 2 and abs(a) + abs(b) < 4:
                ship.set(x + a, y + b, z, "teal")
                ship.set(x + a, y + b, z + 1, "waxed_cut_copper")


def stairs(ship):
    """The stairs of the port hull, fore and aft: from the bridge deck down to the walk along the blade, and on down into the hull."""
    for z in range(20, 54):      # the inner walk reaches out over the channel and the hall's side aisle
        for x in (10, 11):
            ship.set(x, WALK, z, "spruce_planks")
        ship.put(12, WALK, z, "dark_oak_planks")
    for z in (28, 51):
        flight(ship, 8, 1, z, "north", 5, wide=2, under="soffit")
        flight(ship, 9, WALK + 1, z - 6, "north", 4, wide=2, under="soffit")
    for x, z in ((8, 19), (8, 42), (9, 41), (10, 41)):       # a guard round the head of each
        ship.put(x, STREET, z, "spruce_planks")
        ship.put(x, STREET + 1, z, "railing")


RIBS = range(21, 45, 6)     # the rows of the blade's ribs


def canvas(y, z):
    """The colors of the blade: a sky blue band between its copper edge and one long copper line that rises astern from the foot of the edge, and
    under that white canvas on dark ribs that stand on the deck."""
    up = y - 6 - (z - 20) * .5
    if 0 <= up < 2 or z < 17:
        return "copper"
    return "light_blue_wool" if up > 0 else FRAME if z in RIBS else "white_wool"


def blade(ship):
    """The port gasbag: a fin as thin as a blade, sharp before and behind, that leans a cell further outboard with every fourth course; its inner
    face takes those steps two courses above the outer one. Astern it runs out into a thin teal heel along the deck."""
    area = polygon(*EDGE, *TAIL, (53.8, -1), (-.2, -1))
    known = {}

    def depth(y, z):
        """How thick the blade is out from its middle column, outboard and inboard; None outside its outline."""
        if (y, z) not in known:
            e, t = near(EDGE, z, y), near(TAIL, z, y)
            swell = 0 if z > 47 and y < 12 else min(sum(e >= s for s in (1.3, 3.4)), sum(t >= s for s in (1, 3.4)))
            known[(y, z)] = (min(swell, 1) + .5, min(swell, 1 if y < 8 else 2 - int(y) // 2 % 2) + .5) if area(z, y) else None
        return known[(y, z)]

    def middle(y):
        return HULL - max(0, int(y - 4) // 4)

    def inside(x, y, z):
        d = depth(y, z)
        return d is not None and (y >= 6 or near(EDGE, z, y) < 1.2) and -d[0] <= x - middle(y) - .5 <= d[1]

    def paint(x, y, z):
        if x == middle(y) and any((depth(y + k, z + k) or (0,))[0] < 1 for k in (.25, .5)):
            return "copper" if near(EDGE, z + .5, y + .5) < near(TAIL, z + .5, y + .5) + 2 else "warped"
        return canvas(y, z)
    bag = form(ship, inside, (0, 3, 0), (HULL + 4, 27, LONG - 1), paint)
    for z in range(16):              # over the foredeck its edge stands on whole blocks
        for y in range(2, 6):
            if (HULL, y + 1, z) in ship.cells and (ship.at(HULL, y, z) or "").endswith(("_slab", "_stairs")):
                ship.set(HULL, y, z, "waxed_cut_copper")
    for cell in ((HULL - 1, 8, 20), (HULL, 7, 38)):              # work lamps in the hollow of its foot, ahead of the gate and abaft it
        ship.put(*cell, "lamp")
    return bag


def gate(ship, bag):
    """A way through the foot of the blade, opposite the forward stairs, so that the walks on either side of it make a round: an arch between two
    dark posts, where the copper line springs from the deck, with a lamp under its crown."""
    a, b = 21, 25
    for x in (5, 6, 7):
        for z in range(a, b + 1):
            for y in range(6, 10):
                bag.room.discard((x, y, z))
                if y == 9:
                    ship.set(x, y, z, "waxed_cut_copper")
                elif z in (a, b):
                    ship.set(x, y, z, FRAME)
                else:
                    ship.remove(x, y, z)
        for z, side in ((a + 1, "north"), (b - 1, "south")):
            ship.set(x, 8, z, "waxed_cut_copper_stairs", facing=side, half="top")
    ship.put(6, 8, 23, "lamp", hanging="true")


def walks(ship):
    """The lookout's walks along the foot of the blade: outboard an open promenade under the lean of the canvas, with lamps and benches along it, and
    inboard a gallery over the channel."""
    rails(ship, [(x, 16) for x in (1, 2, 3, 4, 8, 9, 10, 11)] + [(11, z) for z in (17, 18, 19)] + [(x, TRANSOM - 1) for x in (10, 11)]
        + [(1, z) for z in range(17, 52)] + [(2, z) for z in (51, 52, 53)], 6, gaps={(1, 28)})
    ladder(ship, 0, 0, 5, 28, "west")                            # from the gap in the rail down to the ground
    for z in RIBS:
        ship.put(4, 7, z, "lamp", hanging="true")
        if z > RIBS[0]:
            bench(ship, [(4, c) for c in (z + 2, z + 3, z + 4)], 6, "east")
    ship.put(4, 7, 45, "lamp", hanging="true")
    bench(ship, [(8, c) for c in (33, 34, 35)], 6, "west")       # opposite the hall's windows, to look down on the engine from
    ship.put(4, 6, 52, "seat", facing="south")                   # the after lookout's chair
    for z in list(range(20, 28)) + list(range(48, 54)):
        ship.put(12, 6, z, "railing")
    rails(ship, [(x, z) for x in (8, 9) for z in (28, 51)] + [(10, z) for z in (25, 26, 27, 48, 49, 50)] + [(x, TRANSOM) for x in range(3, 12)], 6)


def bulkheads(ship, hull):
    """The walls across the hull, with their doors."""
    for z in (PEAK, BERTHS, STERN):
        for x, y, zz in sorted(hull.room):
            if zz == z and (x, y, z) not in ship.cells and y > 0:
                ship.put(x, y, z, "spruce_planks")
    door(ship, 6, 1, PEAK, "north")
    door(ship, 5, 1, BERTHS, "north")
    door(ship, 7, 1, STERN, "north")


def beams(ship):
    """The deck beams of the hull, each on a knee at either side: in the hall's stretch they rest on the posts of its colonnade."""
    for z in (16, 20, 32, 36, 40, 44):
        for x in range(3, 10):
            ship.put(x, 4, z, DARK, axis="x")
        ship.put(3, 3, z, "dark_oak_stairs", facing="west", half="top")
        ship.put(9, 3, z, "dark_oak_stairs", facing="east", half="top")


def rounded(z0, z1, nose, tail):
    """The plan of a deck fifteen wide from row z0 to z1, its ends drawn round over `nose` and `tail` rows."""
    def v(z):
        return max(0, (z0 + nose - z) / nose if nose else 0, (z - z1 - 1 + tail) / tail if tail else 0)
    return {(x, z) for x in range(11, 26) for z in range(z0, z1 + 1) if (abs(x + .5 - CX) / 7.6) ** 2 + v(z + .5) ** 2 <= 1}


def paving(x, z):
    """What the bridge deck is laid with: planks in the cars at its ends, and stone where it is a street."""
    if not WHEEL[1] < z < SALOON[0]:
        return "spruce_planks"
    return "smooth_stone" if x in (13, 23) or z in GLASS or z in (19, 21, 39, 45) else "polished_andesite" if 13 < x < 23 else "spruce_planks"


def street(ship):
    """The bridge deck, framed in dark logs, on arches from hull to hull, with a wing on each side of the wheelhouse."""
    plan = rounded(WHEEL[0], 56, 5.5, 5)
    edge = edge_cells(plan)
    lay(ship, plan, STREET, lambda x, y, z: DARK + "[axis=z]" if (x, z) in edge else paving(x, z))
    for port in (True, False):
        wing_plan = {(x if port else 36 - x, z) for x in (8, 9, 10) for z in range(13, 19)}
        rim = {p for p in wing_plan if p[1] == 13 or p[0] in (8, 28)}
        lay(ship, wing_plan, STREET, lambda x, y, z: DARK + ("[axis=x]" if z == 13 else "[axis=z]") if (x, z) in rim else "spruce_planks")
        rails(ship, rim, STREET + 1)
    for z, name in ((13, "copper"), (20, "copper"), (52, "warped")):
        arch(ship, z, name)
    for x in both(11):               # lamps under its edge, over the inner walks
        for z in (32, 40):
            ship.put(x, STREET - 1, z, "lamp", hanging="true")


def arch(ship, z, name):
    """An arch from hull to hull under the bridge deck."""
    def area(x, y):
        u = abs(x - CX)
        return 2.4 < y < 9 and (u / 8.2) ** 2 + ((y - 2.4) / 5.6) ** 2 >= 1 and (u / 10) ** 2 + ((y - 2.4) / 6.9) ** 2 <= 1
    side = max(x for (x, y, c) in ship.cells if c == z and y < WALK and x < MID)
    form(ship, slab_of("z", z, z + 1, area), (side + 1, 2, z), (35 - side, 8, z), name, hollow=False, about=CX)


def engine_hall(ship):
    """The engine hall: a nave between the hulls, open to both through a colonnade, with windows over it that look out on the walks."""
    a, b = HALL, STERN
    lay(ship, plan_box(11, 25, a, b), 0, lambda x, y, z: "acacia_planks" if z % 4 == 0 or x in (11, 25) else "dark_oak_planks")
    for z in range(a + 1, b):
        for x in both(10):
            for y in range(1, 5):
                if z % 4 == 0:
                    ship.set(x, y, z, FRAME)
                else:
                    ship.remove(x, y, z)
            if z % 4 in (1, 3):
                ship.put(x, 4, z, "spruce_stairs", facing="north" if z % 4 == 1 else "south", half="top")
    for z in range(a, b + 1):
        for x in both(12):
            for y in range(6, 9):
                ship.put(x, y, z, FRAME if z % 4 == 0 or z == b else "glass_pane")
        if z % 4 == 0 and z not in (a, b):
            for x in range(13, 24):
                ship.put(x, 8, z, FRAME, axis="x")
    for z in (a, b):
        for x in range(11, 26):
            for y in range(1, 9 if 12 <= x <= 24 else 5):
                if (x, y, z) not in ship.cells:
                    ship.put(x, y, z, FRAME if x in (12, 15, 21, 24) else "spruce_planks" if y in (1, 5, 8) else "glass_pane")
    for x in (17, 19):
        for y in (1, 2):
            ship.set(x, y, a, "glass_pane")
    door(ship, MID, 1, a, "south")
    ship.put(MID, 1, 30, "clamp")
    for x in both(15):
        ship.put(x, 2, a + 1, "panel", facing="south")
    ship.put(14, 1, a + 1, "lectern", facing="south")
    for x in (22, 23):
        ship.put(x, 1, a + 1, "barrel", facing="up")
    for z in (32, 36, 40, 44):
        for x in both(14):
            ship.put(x, 7, z, "lamp", hanging="true")
    for z in (30, 34, 38):
        for x in both(11):
            ship.put(x, 4, z, "lamp", hanging="true")
    # under the after windows: a bench for the watch, drums of oil, and a table to strip parts on
    bench(ship, [(x, b - 1) for x in (17, 18, 19)], 1, "south")
    for x in (12, 13, 14):
        ship.put(x, 1, b - 1, "barrel", facing="up")
    for x in (21, 22, 23):
        ship.put(x, 1, b - 1, "dark_oak_slab", type="top")
    ship.put(24, 1, b - 1, "grindstone", face="floor", facing="north")
    ship.put(21, 2, b - 1, "lamp")
    # the porch: a stage with a step down to the ground
    lay(ship, plan_box(15, 21, 25, 27), 0, "spruce_planks")
    for x in (17, 18, 19):
        ship.put(x, 0, 24, "spruce_stairs", facing="south")
    rails(ship, [(x, z) for x in (15, 21) for z in (25, 26, 27)] + [(16, 25), (20, 25)], 1)
    for x in (16, 20):
        ship.put(x, 8, 26, "lamp", hanging="true")


def run(*corners):
    """The cells of a pipe from corner to corner."""
    cells = [corners[0]]
    for a, b in zip(corners, corners[1:]):
        d = [(q > p) - (q < p) for p, q in zip(a, b)]
        while cells[-1] != b:
            cells.append(tuple(c + s for c, s in zip(cells[-1], d)))
    return cells


def engines(ship, steam):
    """The turbine, or the two steam engines in line, and their ducts: one main across the ship overhead, a branch down each hull to its jet."""
    era = "steam" if steam else "turbine"
    if steam:
        for z in (32, 40):
            drive(ship, "steam_engine_medium", MID - 1, 1, z)
            store(ship, era, 22, 1, z)
        jets, cross = [(x, 3, TRANSOM) for x in (5, 7, 29, 31)], 45
        pipes = [run((14, 2, 44), (14, 4, 44), (14, 4, 45)), run((14, 2, 36), (14, 4, 36), (13, 4, 36), (13, 4, 45))]
    else:
        drive(ship, "turbine_engine_large", MID, 1, 34)
        store(ship, era, 24, 1, 33)
        for cell in run((24, 1, 34), (24, 1, 35)) + run((24, 2, 33), (24, 4, 33)):
            ship.put(*cell, "conduit")
        for i in range(5):           # a spare shaft with its three rotors, on the floor behind the engine
            ship.put(14, 1, 40 + i, "waxed_copper_grate" if i % 2 == 0 else "polished_basalt", **({"axis": "z"} if i % 2 else {}))
        jets, cross = [(6, 3, TRANSOM), (30, 3, TRANSOM), (MID, 4, STERN)], 42
        pipes = [run((13, 5, 39), (13, 5, 42), (13, 4, 42)), run((MID, 4, 42), (MID, 4, 46))]
    pipes += [run((4, 4, cross), (32, 4, cross))]
    for x, toward in ((4, 1), (32, -1)):
        pipes += [run((x, 4, cross), (x, 4, TRANSOM - 1), (x + 3 * toward if steam else x + 2 * toward, 4, TRANSOM - 1))]
    for cx, cy, z in ((6, 3, TRANSOM), (30, 3, TRANSOM), (MID, 4, STERN)):
        for a in (cx - 1, cx, cx + 1):
            for b in (cy - 1, cy, cy + 1):
                ship.set(a, b, z, "canopy" if steam and cx == MID else "deepslate_tiles")
    nozzle(ship, MID, 4, STERN + 1)
    for x, y, z in jets:
        jet(ship, era, x, y, z, "south", replace=True)
        if z == TRANSOM:
            pipes += [run((x, 4, z - 1), (x, 3, z - 1))]
    for x, y, z in {c for p in pipes for c in p}:
        ship.remove(x, y, z)
    for p in pipes:
        duct(ship, era, p, replace=True)


def hang(ship, x, y, z):
    """A lamp on a chain from whatever is over it."""
    top = min(b for (a, b, c) in ship.cells if (a, c) == (x, z) and b > y)
    for b in range(y + 1, top):
        ship.put(x, b, z, "chain")
    ship.put(x, y, z, "lamp", hanging="true")


def row(ship, x, y, z, *things):
    """Things side by side along the ship from row z on; None leaves a place empty."""
    for i, thing in enumerate(things):
        if thing:
            ship.put(x, y, z + i, thing)


def cupboard(ship, x, z, facing):
    """Two barrels, one on the other, at the open side of the space under a flight of steps, where both can be reached, with planks behind them."""
    for y in (1, 2):
        ship.put(x, y, z, "barrel", facing=facing)
    ship.put(x + (1 if facing == "west" else -1), 1, z, "spruce_planks")


def bench(ship, cells, y, back, name="spruce_stairs"):
    """A bench over a row of (x, z) cells, its back toward `back`."""
    for x, z in cells:
        ship.put(x, y, z, name, facing=back)


def panels(ship, x, rows, y=2):
    """Wooden paneling on a hull's side wall, at the height of the eyes of someone sitting."""
    for z in rows:
        if (x, y, z) not in ship.cells:
            ship.put(x, y, z, "spruce_trapdoor", facing="east" if x in (3, 27) else "west", half="bottom", open="true")


def port_hull(ship):
    """The port hull: a rope locker in the bow, six berths, the lobby of the forward stairs, the mess and the galley open to the engine hall, and
    astern the captain's cabin beside the lobby of the after stairs."""
    # the rope locker, with the anchor's chain in the point of the bow
    ship.put(6, 3, 10, "lamp", hanging="true")
    for z in (7, 8):
        for y in (1, 2):
            ship.put(6, y, z, "chain")
    for x in (5, 7):
        row(ship, x, 1, 9, "barrel[facing=up]", "hay_block")
    # the berths: a rug between the bunks, a locker at every bed's foot, a desk by the door
    for x, z in ((4, 14), (8, 14), (3, 17), (9, 17), (3, 20), (9, 20)):
        bunk(ship, x, 1, z, "south", "light_blue")
    for x in (3, 9):
        for z in (16, 19, 22):
            ship.put(x, 1, z, "barrel", facing="up")
    for x, z in plan_box(5, 7, 16, 22):
        ship.put(x, 1, z, "light_blue_carpet" if x == 6 and 16 < z < 22 else "white_carpet")
    row(ship, 9, 1, 23, "bookshelf")
    row(ship, 9, 2, 22, "candle[candles=2]", "bookshelf")
    row(ship, 3, 2, 16, "candle[candles=3]", None, None, "candle[candles=2]")
    panels(ship, 3, range(16, 24))
    panels(ship, 9, range(16, 24))
    # the lobby at the foot of the forward stairs: a bench under coat hooks, and barrels in the cupboard under the steps
    bench(ship, [(3, z) for z in (25, 26, 27)], 1, "west")
    for z in (25, 27):
        ship.put(3, 3, z, "tripwire_hook[attached=false,facing=east,powered=false]")
    cupboard(ship, 8, 25, "west")
    # the mess: two tables with their benches
    for z in (30, 34):
        for x in (3, 4, 5):
            row(ship, x, 1, z, "spruce_stairs[facing=north]", "dark_oak_slab[type=top]", "spruce_stairs[facing=south]")
        ship.put(4, 2, z + 1, "candle", candles=3)
    panels(ship, 3, range(29, 38))
    # the galley: its stores and stoves along the side, and a table to work at
    row(ship, 3, 1, 38, "barrel[facing=up]", "crafting_table", "smoker[facing=east]", "furnace[facing=east]", "smoker[facing=east]", "composter",
        *["barrel[facing=up]"] * 3)
    row(ship, 3, 2, 44, "barrel[facing=east]", "barrel[facing=east]", "barrel[facing=east]")
    for x, z in plan_box(6, 7, 39, 41):
        ship.put(x, 1, z, "smooth_stone_slab", type="top")
    ship.put(6, 2, 39, "candle", candles=2)
    ship.put(7, 2, 41, "cake[bites=0]")
    # the captain's cabin behind its own wall: bed, desk and books
    for z in range(48, 54):
        for y in range(1, 5):
            if (6, y, z) not in ship.cells:
                ship.put(6, y, z, FRAME if z in (49, 52) else "glass_pane" if z in (50, 51) and y in (2, 3) else "spruce_planks")
    door(ship, 6, 1, 48, "west")
    bunk(ship, 3, 1, 50, "north", "blue")
    for y in (1, 2):
        ship.put(3, y, 48, "bookshelf")
    ship.put(3, 1, 51, "barrel", facing="up")
    ship.put(3, 2, 51, "candle", candles=3)
    ship.put(4, 1, 52, "cartography_table")
    ship.put(5, 1, 52, "spruce_stairs", facing="east")
    ship.put(4, 2, 53, "bookshelf")
    panels(ship, 3, (49, 50))
    for x, z in plan_box(4, 5, 48, 51):
        ship.put(x, 1, z, "blue_carpet")
    # the lobby of the after stairs, with a cupboard under the steps
    cupboard(ship, 8, 48, "west")
    for x, z in ((6, 17), (6, 21), (6, 26), (6, 31), (6, 35), (6, 39), (5, 50), (7, 51)):
        ship.put(x, 4, z, "lamp", hanging="true")


def starboard_hull(ship):
    """The starboard hull: spare canvas and spars in the bow, the hold, the lobby of the forward stairs, the workshop open to the engine hall, and
    astern the root cellar round the foot of the after stairs."""
    # the canvas locker, with spare spars in the point of the bow
    ship.put(30, 3, 10, "lamp", hanging="true")
    row(ship, 30, 1, 5, *["stripped_spruce_log[axis=z]"] * 3)
    for x, cloth in ((29, "white_wool"), (31, "light_blue_wool")):
        row(ship, x, 1, 9, cloth, cloth)
    # the hold: barrels under nets along the outer side, hay, and inboard a double chest with the rest of its wall clear for more
    for z in (16, 17, 18, 20, 21, 22):
        ship.put(33, 1, z, "barrel", facing="west")
        ship.put(33, 2, z, "barrel", facing="up" if z % 4 == 2 else "west")
        if z % 4:                    # a knee of the deck beams stands in every fourth row
            ship.put(33, 3, z, "net", facing="west")
    for z, half in ((16, "left"), (17, "right")):
        ship.put(27, 1, z, "chest", facing="east", type=half)
    panels(ship, 27, range(16, 24))
    for z in (14, 15):
        ship.put(32, 1, z, "hay_block")
    row(ship, 33, 1, 23, "hay_block")
    # the lobby at the foot of the forward stairs
    cupboard(ship, 28, 25, "east")
    row(ship, 33, 1, 25, "hay_block", "hay_block")
    row(ship, 33, 2, 25, "hay_block")
    # the workshop: forges and tools along the side, a bench to work at, and timber for repairs
    row(ship, 33, 1, 30, "barrel[facing=up]", "blast_furnace[facing=west]", "blast_furnace[facing=west]", "smithing_table",
        "anvil[facing=north]", "grindstone[face=floor,facing=west]", "stonecutter[facing=west]", "crafting_table",
        "fletching_table", "loom[facing=west]", "barrel[facing=up]")
    for x, z in plan_box(29, 30, 33, 36):
        ship.put(x, 1, z, "dark_oak_slab", type="top")
    ship.put(29, 2, 34, "candle", candles=2)
    ship.put(30, 2, 36, "lamp")
    panels(ship, 33, range(30, 41))
    for x, y in ((33, 1), (32, 1), (33, 2)):
        row(ship, x, y, 43, *["stripped_spruce_log[axis=z]"] * 3)
    # the root cellar
    row(ship, 33, 1, 48, "barrel[facing=west]", "barrel[facing=west]", "barrel[facing=west]", "pumpkin")
    row(ship, 33, 2, 48, "barrel[facing=west]", "barrel[facing=west]", "barrel[facing=west]", "pumpkin")
    ship.put(32, 1, 52, "melon")
    ship.put(32, 2, 53, "melon")
    ship.put(30, 2, 53, "pumpkin")
    ship.put(28, 2, 53, "hay_block")
    cupboard(ship, 28, 48, "east")
    for z in (17, 21, 26, 31, 35, 39, 50):
        ship.put(30, 4, z, "lamp", hanging="true")


def car(ship, rows, paint, nose=0, tail=0):
    """A car of the street: its rows between upright walls four high under one round vault, fifteen wide, its fore or after end drawn round over
    `nose` or `tail` rows, or else flat and glazed between two posts. Returns its Body."""
    z0, z1 = rows

    def inside(x, y, z):
        v = max(0, (z0 + nose - z) / nose if nose else 0, (z - z1 - 1 + tail) / tail if tail else 0)
        k = (max(1.6, abs(x - CX)) / 7.5) ** 2 + v * v
        return k <= 1 and y <= 13.2 + 4.6 * math.sqrt(1 - k)
    body = form(ship, inside, (11, 10, z0), (25, 18, z1), paint, about=CX)
    for x, y, z in sorted(body.room):
        if z == z0 and not nose or z == z1 and not tail:
            ship.put(x, y, z, "smooth_stone" if y == 10 else FRAME if x in (15, 21) else "waxed_cut_copper" if y == 13 else "canopy")
    return body


def coach(ribs, sill=lambda z: True):
    """The paint of a domed car: glass over a stone sill, posts at its ribs, a teal roof with copper hoops."""
    def paint(x, y, z):
        if y == 10 and sill(z):
            return "smooth_stone"
        if y < 13:
            return FRAME if z in ribs else "glass"
        return "copper" if y == 13 or z in ribs else "warped"
    return paint


def wheelhouse(ship):
    """The wheelhouse, its bow glass down to the deck and a pane in its floor over the channel, and behind the helm the chart room."""
    car(ship, WHEEL, coach((14, 18), lambda z: z > 13), nose=5.5)
    for x in both(16):               # the brow of its roof is one low step from end to end
        ship.set(x, 14, WHEEL[0], "warped_stairs", facing="south")
    for x in both(11):
        door(ship, x, 10, 16, "east" if x < MID else "west")
    door(ship, MID, 10, 18, "south")
    for x in range(16, 21):
        ship.set(x, STREET, 11, "canopy")
    for x in (16, 20):
        ship.put(x, 10, 11, "waxed_cut_copper")
        ship.put(x, 10, 12, "panel", facing="south")
    bridge(ship, MID, 10, 12, telegraph=1, chart=(14, 10, 17))
    for x in (15, 21):
        ship.put(x, 10, 13, "seat", facing="north")
    for x in (12, 13, 14, 22, 23, 24):
        for y in (10, 11):
            ship.put(x, y, 15, "bookshelf")
    ship.put(13, 10, 17, "chart_table", facing="south")
    ship.put(22, 10, 17, "cartography_table")
    ship.put(23, 10, 17, "lectern", facing="north")
    rug = "  W  ", " LBL ", "WBWBW", " LBL ", "  W  "          # a compass rose
    for dz, cells in enumerate(rug):
        for dx, c in enumerate(cells):
            if c != " ":
                ship.put(16 + dx, 10, 13 + dz, {"W": "white", "L": "light_blue", "B": "blue"}[c] + "_carpet")
    ship.put(14, 11, 14, "bell", facing="north")
    for x in (15, 21):
        hang(ship, x, 13, 14)
    for x in (13, 23):               # lamps over the charts
        hang(ship, x, 12, 17)


def conservatory(ship, steam):
    """The conservatory: a glass vault over the garden beds, with a composter and barrels beside them and benches along the panes, and abaft the beds
    a tree, or a funnel, between two windows in the deck."""
    a, b = GLASS

    def paint(x, y, z):
        if y == 10:
            return "smooth_stone"
        return "copper" if y == 13 or z in (a, b) else "dark_oak_planks" if (z - a) % 4 == 0 else "canopy"
    car(ship, GLASS, paint)
    for z in (a, b):
        door(ship, MID, 10, z, "south")
    garden(ship, plan_box(17, 19, 24, 30) - {(MID, 24)}, 10, rim="spruce_trapdoor",      # a notch inside the door, to reach the middle from
        blooms=[(17, 24, "cornflower"), (19, 24, "oxeye_daisy"), (17, 30, "oxeye_daisy"), (19, 30, "cornflower")])
    for x, back in ((12, "west"), (24, "east")):
        for z in (26, 30, 34):
            ship.put(x, 10, z, "moss_block")
            ship.put(x, 11, z, "flowering_azalea" if z == 30 else "azalea")
        bench(ship, [(x, z) for z in (27, 28, 29, 31, 32, 33, 35, 36, 37)], 10, back)
        row(ship, x, 10, 23, "barrel[facing=up]", "composter", "barrel[facing=up]")
    for x in (14, 22):
        for z in (26, 30, 34):
            hang(ship, x, 14, z)
    for x in (14, 15, 21, 22):
        for z in (34, 35, 36):
            ship.set(x, STREET, z, "canopy")
    if steam:
        funnel(ship, MID, 7, 21, 34, wall="teal", band="waxed_cut_copper", lip="slim")
    else:
        garden(ship, plan_box(17, 19, 33, 35) - {(MID, 34)}, 10, soil="moss_block", rim="spruce_trapdoor")
        for x, z, bloom in ((17, 33, "azalea"), (19, 35, "azalea"), (19, 33, "fern"), (17, 35, "fern")):
            ship.put(x, 11, z, bloom)
        tree(ship, MID, 10, 34, 15, 2.6)


def tree(ship, x, y, z, top, r):
    """A tree of azalea leaves: its trunk from y to top, its crown r round."""
    for b in range(y, top + 1):
        ship.set(x, b, z, "packed_mud")
    for a in range(-3, 4):
        for b in range(-2, 3):
            for c in range(-3, 4):
                d = math.sqrt(a * a + (b * 1.4) ** 2 + c * c)
                if d <= r and (x + a, top + b, z + c) not in ship.cells:
                    ship.put(x + a, top + b, z + c, "flowering_azalea_leaves" if (a * 7 + b * 5 + c * 3) % 4 == 0 else "azalea_leaves")


def court(ship, steam):
    """The court between the conservatory and the saloon, open to the sky, with benches round a tree, or round the twin's after funnel."""
    rails(ship, [(x, z) for x in both(11) for z in range(39, 46) if z not in (41, 42)] + [(x, z) for x in both(11) for z in (20, 21)], 10)
    if steam:
        funnel(ship, MID, 7, 21, 42, wall="teal", band="waxed_cut_copper", lip="slim")
    else:
        garden(ship, plan_box(17, 19, 41, 43), 10, soil="moss_block")
        tree(ship, MID, 10, 42, 14, 3.0)
    bench(ship, [(x, 40) for x in (17, 18, 19)], 10, "south")
    bench(ship, [(x, 44) for x in (17, 18, 19)], 10, "north")
    bench(ship, [(16, z) for z in (41, 42, 43)], 10, "east")
    bench(ship, [(20, z) for z in (41, 42, 43)], 10, "west")
    for x in (13, 23):
        for z in (39, 45):
            for y in (10, 11):
                ship.put(x, y, z, "fence")
            ship.put(x, 12, z, "lamp")


def saloon(ship):
    """The saloon in the stern, with windows all round over the jets: to port a table in a corner of window seats, to starboard a copper-topped bar,
    a ring of lamps over the rug between them, and outside a balcony with a bench on each side of its door."""
    car(ship, SALOON, coach((46, 50)), tail=5)
    door(ship, MID, 10, SALOON[0], "south")
    door(ship, MID, 10, SALOON[1], "south")
    rails(ship, {(x, z) for x, z in edge_cells(rounded(WHEEL[0], 56, 5.5, 5)) if z > 50}, 10)            # the balcony's
    for x, z in plan_box(17, 19, 47, 52):
        ship.put(x, 10, z, "blue_carpet" if x == MID else "light_blue_carpet")
    # the table, its window seats and chairs, and a corner of books and music by the door
    bench(ship, [(12, 49), (12, 50)], 10, "west")
    bench(ship, [(13, 51), (14, 51)], 10, "south")
    for x, z in plan_box(13, 14, 49, 50):
        ship.put(x, 10, z, "dark_oak_slab", type="top")
    for z in (49, 50):
        ship.put(15, 10, z, "seat", facing="west")
    ship.put(13, 11, 49, "candle", candles=3)
    ship.put(14, 11, 50, "cake", bites=0)
    row(ship, 12, 10, 47, "bookshelf")
    row(ship, 13, 10, 47, "bookshelf")
    ship.put(14, 10, 47, "jukebox")
    ship.put(15, 10, 47, "note_block[instrument=bass,note=0,powered=false]")
    ship.put(12, 11, 47, "lamp")
    # the bar: its stools, its counter, and the bottles on the barrels behind it
    for z in (48, 49, 50):
        ship.put(21, 10, z, "seat", facing="east")
    for z in (48, 49, 50, 51):
        ship.put(22, 10, z, "waxed_cut_copper_slab", type="top")
    row(ship, 24, 10, 47, *["barrel[facing=west]"] * 4)
    row(ship, 24, 11, 47, "lamp", "brewing_stand", "decorated_pot", "brewing_stand")
    ship.put(22, 11, 51, "candle", candles=2)
    # the ring of lamps
    hang(ship, MID, 15, 49)
    ship.set(MID, 15, 49, "chain")
    for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
        ship.put(MID + dx, 14, 49 + dz, "fence")
        if dx or dz:
            ship.put(MID + dx, 13, 49 + dz, "lamp", hanging="true")
    bench(ship, [(x, 54) for x in (16, 17, 19, 20)], 10, "north")


def finery(ship):
    """Stays from the street to the blades, a pennant on each tip and a lantern under it, lanterns under both ends of the street, the running lights
    and searchlights, the nameplates, a spire on the domes, the ensign on the balcony and the figurehead under the wheelhouse."""
    for z in (26, 34):
        for x in range(7, 11):
            for at in both(x):
                if ship.at(at, 13, z) is None:
                    ship.put(at, 13, z, "chain", axis="x")
    for side, color in (("west", "red_light"), ("east", "green_light")):
        tip, spine, wing, *corners = [x if side == "west" else 36 - x for x in (1, 6, 8, 3, 9)]
        ship.put(tip, 28, 49, "pennant", facing="south")
        hang(ship, tip, 18, 49)
        ship.put(tip, 3, 16, "nameplate", facing=side)
        ship.put(spine, 5, 6, color)
        ship.put(wing, 11, 13, color)
        for x in corners:
            ship.put(x, 7, TRANSOM, "white_light")
    for x in both(9):
        ship.set(x, 10, 13, "searchlight", facing="north")
    for column, z in ((9, 15), (12, 12), (15, 10), (12, 54), (15, 56)):
        for x in both(column):
            ship.put(x, STREET - 1, z, "lamp", hanging="true")
    for z in (14, 50):
        ship.set(MID, 17, z, "waxed_cut_copper")
        ship.put(MID, 18, z, "bars")
    ship.put(MID, STREET, 9, "figurehead", facing="north")
    ship.put(MID, 13, 54, "nameplate", facing="south")
    ship.set(MID, 10, 56, "fence")
    ship.put(MID, 11, 56, "flag", facing="south")
