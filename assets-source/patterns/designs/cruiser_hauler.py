"""The Grand Caravan: a caravanserai that travels. A broad hull of brown clay, with a line of turquoise and a gilt gunwale all the way round
it, carries a small town of sandstone: a market hall under a vault of glass, and four round corner towers whose ribbed onion domes hold the
gas. Little domes of the same colors stand on the hall's ridge, the two minarets, the portal's turrets and the well.

The great portal at the bow leads into the hall: a street of six stalls under a gallery, with a palm in its middle, and gates to the terraces
on both sides, where the boarding ramps come up under striped canopies. The terraces are open to the sky, with garden beds round the towers'
feet; their after halves are the pod bays. A small garden lies on each side of the portal, behind a door. At the street's four corners short
passages lead to the rooms in the feet of the towers: the counting house and the gardener's store forward, the kitchen and the tea room aft.
Two stairs at the after end climb to the gallery, a third goes down to the hold, and a lamp maker works in the nook beside them.

Along the gallery lie garden beds under the glass, and at its after end the merchants' parlor, by the great window. The gallery's doors lead
to the merchants' rooms over the others in the towers, open into the domes, each with a latticed bay over the ship's side, and to the bridge,
on a balcony inside the portal's arch. Behind the hall lies the stern court with its garden, between the minarets. The hold is a warehouse
under sandstone arches: barrels to starboard, the port aisle clear for the crew's own chests, a tally desk at the stair's foot, a stable in
the bow, and a star laid in the floor that shows from the ground below. The engine hall lies abaft it behind a lattice, and the covered well
in the stern court is its way up.

The steam twin has two steam engines side by side where the turbine stands, and its minarets are their funnels."""
from shipkit import *

CX, MID = 17.5, 17                                   # the ship's middle, and its middle column
HOLD, DECK, GALLERY = 0, 7, 11                       # the floors; the bow platform and the stern court lie one over the main deck
GATE, FRONT, BACK = 6, 12, 40                        # the rows of the great portal's face, and of the hall's front and back walls
BULK, ENGINES = 36, 39                               # below: the rows of the lattice before the engine hall, and of the engines' controls
SIDE = 4                                             # the column of the ship's straight port side
FORE, AFT = (6, 14, 3.5, 15), (5, 38, 4.5, 16)       # the port towers: their middle column and row, radius, and the height of the cornice
NICHES = (13, 14, 15, 36, 37, 38, 39)                # the rows where the towers' own walls close the hall's side
SAND, CUT, CLAY, GILT = "smooth_sandstone", "cut_sandstone", "terracotta", "yellow_terracotta"
TILE, GLAZE, MOSAIC, STAINED = "cyan_concrete", "light_blue_glazed_terracotta", "cyan_glazed_terracotta", "light_blue_stained_glass_pane"
STAIR, SLAB, WOOD = "smooth_sandstone_stairs", "smooth_sandstone_slab", "stripped_dark_oak_log"
VAULT = {13: 7, 14: 7, 15: 6, 16: 6, 17: 5, 18: 4, 19: 2, 20: 0}                          # the hall's glass: height -> half its width
ARCH = {**{y: 4 for y in range(8, 15)}, 15: 3, 16: 3, 17: 2, 18: 1}                       # the portal's opening, likewise
FAMILIES["gilt"] = ("stripped_oak_wood", "oak_stairs", "oak_slab")


def build(steam=False):
    id, twin_of = steam_variant("cruiser_hauler", steam)
    ship = Ship(id, "cruiser", (35, 31, 50), steam_twin_of=twin_of)
    hull = lay_hull(ship)
    domes = [tower(ship, *FORE, (2.5, 3.6, 4.5, 4.5, 4.5, 3.6, 2.9, 2.3, 1.5, 1.0, .5, .5)),
             tower(ship, *AFT, (3.6, 4.5, 5.5, 5.5, 5.5, 5.0, 4.5, 3.6, 2.9, 2.3, 1.5, 1.0, .5, .5))]
    hall(ship)
    cupola(ship)
    gallery(ship)
    portal(ship)
    side_gate(ship)
    terrace(ship)
    minaret(ship, steam)
    forecourt(ship)
    stern_court(ship)
    bulwark(ship, hull)
    for x, y, z in list(ship.cells):                                     # starboard is the port half again, seen in a looking glass
        if x > MID:
            ship.remove(x, y, z)
    mirror(ship)
    engine_hall(ship, hull, steam)
    warehouse(ship)
    market(ship)
    ground_rooms(ship)
    passages(ship)
    lodgings(ship)
    parlour(ship)
    bridge_balcony(ship)
    lighten(ship)
    gas(ship, domes + [{(2 * MID - x, y, z) for x, y, z in dome} for dome in domes], 2.8)
    light(ship)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 2 * MID - x


def furnish(ship, y, plan, star=False):
    """Stands things on a floor, {(x, z): name}; star=True stands them to starboard instead, turned as in a looking glass."""
    for (x, z), name in plan.items():
        if star:
            x, name = 2 * MID - x, name.replace("=east", "=*").replace("=west", "=east").replace("=*", "=west")
        ship.put(x, y, z, name)


def flowers(plan, first=1, every=4):
    """Flowers for garden(), one in every so many cells of a bed; the rest is left to the crew's own crops."""
    kinds = ("poppy", "cornflower", "oxeye_daisy", "allium", "orange_tulip")
    return [(x, z, kinds[i % 5]) for i, (x, z) in enumerate(sorted(plan, key=lambda p: (p[1], p[0]))[first::every])]


# ---- the hull and the towers ---------------------------------------------------------------------------------------------

def lay_hull(ship):
    """Broad and low, round at both ends: a red bottom, a hull of brown clay, and over it a line of sand, one of turquoise and a gilt gunwale."""
    def round_end(z, tip, run, power):
        return 13.5 * (1 - min(1, max(0, (run - abs(z - tip)) / run)) ** power) ** (1 / power)
    hull = Hull(CX, 1, 50, beam=lambda z: max(2.6, min(round_end(z, .6, 21, 2), round_end(z, 50.4, 15, 2.2))),
                keel=curve((1, 5.4), (2, 3.6), (4, 1.7), (7, .5), (10, 0), (42, 0), (45, .7), (48, 2.6), (50, 4.6)),
                sheer=curve((1, 11), (3, 10.4), (6, 9.9), (9, 9), (41, 9), (44, 9.9), (50, 9.9)),
                section=curve((1, 2.2), (10, 3), (20, 3.9), (43, 3.9), (50, 2.4)))

    def planking(x, y, z):
        rim = math.floor(hull.sheer(z + .5) - .3)
        if y >= rim - 1:
            return "gilt" if y >= rim else TILE
        return "mangrove" if y < 2 else "red_terracotta" if y == 2 else CLAY if y < 6 else SAND
    hull.draw(ship, planking, ribs=0)
    for x, z in plan_box(10, 24, 10, 42):                                # the belly, which is the hold's floor: a great star, and a keel line
        d, s = abs(x - MID), star(x - MID, z - 26)
        small = min(d + abs(z - 14), d + abs(z - 38))
        if ship.at(x, 0, z) == "minecraft:mangrove_planks" and (s < 5 or small <= 2 or d == 0):
            ship.set(x, 0, z, GLAZE if s <= 1 or small == 0 else TILE if s < 3.5 or small == 1 else SAND)
    for (x, z), y in hull.rim().items():
        if ship.at(x, y, z).endswith("_slab"):
            ship.set(x, y, z, "stripped_oak_wood")
    hull.floor(ship, DECK, paving, lambda x, z: 4 <= z <= 44)
    hull.floor(ship, DECK + 1, "birch_planks", lambda x, z: z <= 4 or z >= 44)
    hull.ports(ship, 5, (19, 21, 31, 33))                                # portholes, three under the gunwale all the way round
    for x, y, z in ((14, 7, 1), (11, 7, 3), (9, 6, 5), (8, 6, 7), (13, 6, 49), (11, 6, 48), (9, 6, 47), (7, 6, 45)):
        ship.set(x, y, z, "porthole")
    for z in (1, 49):                                                    # her star again, on the stem and the sternpost
        for dx, dy in plan_box(-2, 0, -1, 1):
            if star(dx, dy) <= 2 and (dx, dy) not in ((-2, -1), (-2, 1)):
                ship.set(MID + dx, 6 + dy, z, GILT if dx == dy == 0 else GLAZE if abs(dx) + abs(dy) == 1 else TILE)
    for y in (4, 8):                                                     # on the stem it has its long points too
        ship.set(MID, y, 1, TILE)
    return hull


def star(dx, dz):
    """How far a cell lies from the middle of an eight-pointed star, counted in rings: a square and a diamond laid over each other."""
    return min(max(abs(dx), abs(dz)), (abs(dx) + abs(dz)) / 1.5)


def paving(x, z):
    """The main deck: the hall's street and the boards under its stalls, and the courts outside it, with a tiled star under the portal; the pod
    bays are marked out in clay."""
    d, e = abs(x - MID), abs(z - 8)
    if star(d, e) <= 2:
        return GLAZE if d + e == 0 else SAND if d + e == 1 else TILE
    if FRONT <= z <= BACK and d <= 7:
        return "spruce_planks" if d > 3 else CLAY if d == 3 else SAND
    if d > 7 and 28 <= z <= 31:
        return CLAY if 9 <= d <= 12 and (d in (9, 12) or z in (28, 31)) else "birch_planks"
    return "birch_planks"


def disc(r):
    """The cells of a round plan about its middle cell."""
    n = math.ceil(r)
    return {(x, z) for x in range(-n, n + 1) for z in range(-n, n + 1) if x * x + z * z <= r * r + 1e-9}


def ring(plan):
    """The cells of a plan with an open side."""
    return {(x, z) for x, z in plan if any((x + d[0], z + d[2]) not in plan for d in DIRECTIONS.values() if not d[1])}


def outward(x, z):
    """The side a cell of a round plan faces most."""
    return ("east" if x > 0 else "west") if abs(x) >= abs(z) else ("south" if z > 0 else "north")


def tower(ship, cx, cz, r, top, radii):
    """A round tower to port, carried out over the ship's side on corbels, with a latticed bay to look out of, and the onion dome that stands
    on it. The two lines of the gunwale run on round its foot. Returns the dome's hollow."""
    plan, n = disc(r), math.floor(r)
    for x, z in plan:
        for y in range(DECK, top):
            ship.set(cx + x, y, cz + z, "spruce_planks") if y in (DECK, GALLERY) else ship.remove(cx + x, y, cz + z)
    course = {DECK: TILE, DECK + 1: "gilt", GALLERY + 1: TILE, top - 1: GLAZE}
    for x, z in ring(plan):
        for y in range(DECK, top):
            ship.set(cx + x, y, cz + z, course.get(y, CUT if min(abs(x), abs(z)) == n // 2 else SAND))
    neck, brim = disc(radii[0]) - ring(disc(radii[0])), ring(disc(r + 1))
    for x, z in disc(r + 1) - neck:                                      # the brim, molded underneath
        ship.set(cx + x, top, cz + z, STAIR, facing=OPPOSITE[outward(x, z)], half="top") if (x, z) in brim else ship.set(cx + x, top, cz + z, SAND)
    for a, b in ((n + 1, 2), (2, n + 1)):                                # lamps on it, that light the dome from below
        for x, z in ((a, b), (-a, b), (a, -b), (-a, -b)):
            ship.set(cx + x, top + 1, cz + z, "lantern")
    for z in range(-n, n + 1):                                           # the corbels under what hangs over the side: sand, and red timber below it
        over = [x for x in range(-n, 0) if (x, z) in plan and all((cx + x, y, cz + z) not in ship.cells for y in (DECK - 1, DECK - 2))]
        for down, tip in enumerate(over[:1 if n < 4 else 3], 1):
            stair, block = (STAIR, SAND) if down == 1 else ("mangrove_stairs", "mangrove_planks")
            ship.set(cx + tip, DECK - down, cz + z, stair, facing="east", half="top")
            for x in over[down:]:
                ship.set(cx + x, DECK - down, cz + z, block)
    for z in (-n, n):                                                    # windows fore and aft on both floors, and to the side below
        for x in (-1, 0, 1):
            ship.set(cx + x, GALLERY + 2, cz + z, "glass_pane")
            if n > 3:
                ship.set(cx + x, GALLERY + 3, cz + z, GLAZE if x else "glass_pane")
        for y in (DECK + 2, DECK + 3):
            ship.set(cx, y, cz + z, "glass_pane")
    for y in (DECK + 2, DECK + 3):
        ship.set(cx - n, y, cz, "glass_pane")
    for z in (-1, 0, 1):                                                 # the latticed bay, with a window seat
        ship.set(cx - n - 1, GALLERY, cz + z, "mangrove_stairs", facing="east", half="top")
        for y in range(GALLERY + 1, top - 1):
            ship.remove(cx - n, y, cz + z)
            ship.set(cx - n - 1, y, cz + z, "mangrove_fence")
        ship.set(cx - n - 1, top - 1, cz + z, "mangrove_planks")
        ship.set(cx - n, GALLERY + 1, cz + z, "dark_oak_stairs", facing="west")
    room = onion(ship, cx, cz, top + 1, radii)
    for y in range(top, max(b for a, b, c in room if (a, c) == (cx, cz)) + 1):                 # a lamp on a long chain from the crown
        ship.set(cx, y, cz, "chain")
    ship.set(cx, top - 1, cz, "lamp", hanging="true")
    ship.set(cx, DECK + 3, cz, "lamp", hanging="true")
    ship.set(cx, top + len(radii) + 1, cz, "pennant")
    return room


def onion(ship, cx, cz, y0, radii):
    """A fluted onion dome, one layer for each of the radii, with a glazed collar, four gilt ribs and a gilt crown, open below. Returns its hollow."""
    plans = {y0 + i: disc(r) for i, r in enumerate((radii[0], *radii), -1)}
    far, top = math.floor(max(radii)), y0 + len(radii) - 1

    def tiles(x, y, z):
        a, b = sorted((abs(x - cx), abs(z - cz)))
        if a == 0 or radii[y - y0] < 1.6:
            return GILT
        if y == y0:
            return GLAZE
        return "stripped_warped_hyphae" if a == b or a >= 2 and b - a <= 1 else TILE if a == 1 else "cyan_wool"
    return form(ship, lambda x, y, z: (math.floor(x) - cx, math.floor(z) - cz) in plans.get(math.floor(y), ()),
                (cx - far, y0, cz - far), (cx + far, top, cz + far), tiles, smooth=False, about=cx + .5).room


def bulb(ship, cx, y0, cz, flue=False):
    """A small onion dome with gilt ribs, five across and six high, rounded with stairs; with flue=True its lower half, open round the middle,
    with a gilt point on each corner."""
    for y, r, slope in ((0, 1.5, "top"), (1, 2.3, None), (2, 1.5, "bottom"), (3, 1.5, None), (4, 1, None), (5, .5, None))[:3 if flue else 6]:
        for x, z in disc(2.3 if slope else r) - (disc(1) if y == 1 or flue else set()):
            if slope and (x, z) not in disc(r):
                ship.set(cx + x, y0 + y, cz + z, "warped_stairs", facing=OPPOSITE[outward(x, z)], half=slope)
            else:
                ship.set(cx + x, y0 + y, cz + z, GILT if y > 3 or x * z == 0 and (y == 1 or y == 3) else "stripped_warped_hyphae")
    if flue:
        for x, z in disc(1.5) - disc(1):
            ship.set(cx + x, y0 + 3, cz + z, GILT)


def merlon(ship, x, y, z, top="warped_slab"):
    """One merlon under a turquoise tile, or under a lantern; either way too high to climb onto and fall from."""
    ship.set(x, y, z, SAND)
    ship.set(x, y + 1, z, top)


def cap(ship, cx, y, cz):
    """A little pointed roof with a gilt knob, three across and three high, for a turret or a well."""
    for x, z in disc(1.5):
        ship.set(cx + x, y, cz + z, "warped_slab" if x * z else "stripped_warped_hyphae")
    for x, z in ring(disc(1)):
        ship.set(cx + x, y + 1, cz + z, "warped_stairs", facing=OPPOSITE[outward(x, z)])
    ship.set(cx, y + 1, cz, "stripped_warped_hyphae")
    ship.set(cx, y + 2, cz, GILT)


# ---- the hall, its portal and the courts, to port; mirror() lays the other half ---------------------------------------------

def hall(ship):
    """The market hall: sand walls, a pointed vault of glass on birch ribs, and a great window in each end."""
    for z in range(FRONT, BACK + 1):
        rib, end = z % 4 == 0, z in (FRONT, BACK)
        for y in range(DECK + 1, 13):
            for x in range(10, MID + 1) if end else (10,) if z not in NICHES else ():
                ship.set(x, y, z, TILE if y == 12 and x == 10 else CLAY if y == DECK + 1 else CUT if rib and not end else SAND)
        for y, w in VAULT.items():
            for d in range(0 if end else min(w, VAULT.get(y + 1, -1) + 1), w + 1):
                if y == 13 and z in NICHES:
                    continue
                name = "stripped_birch_wood" if rib or d == 0 else "glass_pane" if y in (13, 15) else "canopy"
                ship.set(MID - d, y, z, SAND if end or y < 15 and not 18 <= z <= 33 else GILT if d == 0 and rib else name)
        if z in NICHES:
            ship.set(10, GALLERY, z, "spruce_planks")
    for z in (FRONT, BACK):
        for x, y in ((MID, 8), (MID, 9), (MID, 10), (16, 8), (16, 9)):
            ship.remove(x, y, z)
        ship.set(16, 10, z, STAIR, facing="west", half="top")
        for y in range(8, 11 if z == FRONT else 13):                     # a tiled frame round each gate
            for d in (3,) if y < 12 else range(4):
                ship.set(MID - d, y, z, GLAZE)
    leaf(ship, 15, FRONT - 1, "west", "left")
    leaf(ship, 15, BACK + 1, "west", "right")
    for z in (25, 26, 27):
        for y in (8, 9, 10):
            ship.remove(10, y, z)
        if z != 26:
            ship.set(10, 10, z, STAIR, facing="north" if z < 26 else "south", half="top")
    leaf(ship, 9, 24, "north", "right")
    leaf(ship, 9, 28, "south", "left")
    for z, panes in ((FRONT, ((15, 2), (16, 2), (17, 1), (18, 0))), (BACK, ((13, 3), (14, 3), (15, 3), (16, 2), (17, 1), (18, 0)))):
        for y, w in panes:                                               # the great windows, edged in colored glass
            for d in range(w + 1):
                ship.set(MID - d, y, z, STAINED if d == w or y == panes[0][0] else "glass_pane")
    ship.set(MID - 3, 19, BACK, "lantern")                               # lights the after gable by night
    ship.set(13, 15, FRONT + 1, "red_wall_banner", facing="south")
    ship.set(MID, 11, BACK + 1, "nameplate", facing="south")


def cupola(ship):
    """The lantern on the ridge of the glass, over the palm: a glazed drum under a small dome of its own."""
    for z in (25, 26, 27):
        ship.remove(MID, 20, z)
    for y in (20, 21):
        for x, z in disc(1.5):
            if x < 1 and (x or z):
                ship.set(MID + x, y, 26 + z, "stripped_birch_wood" if x and z else "glass_pane")
    bulb(ship, MID, 22, 26)
    ship.remove(MID, 22, 26)
    ship.set(MID, 23, 26, "chain")
    ship.set(MID, 22, 26, "lamp", hanging="true")
    ship.set(MID, 28, 26, "pennant")


def gallery(ship):
    """The gallery round the hall, edged with tiles, on brackets and posts; beds under its glass."""
    for z in range(FRONT + 1, BACK):
        for x in range(11, MID + 1):
            edge = x == 14 and 15 <= z <= 32 or x == 13 and 32 <= z <= 36 or z == 15 and x > 14 or z == 36 and x > 15
            if x <= 14 or z <= 15 or z >= 37 or edge:
                ship.set(x, GALLERY, z, GLAZE if edge else "spruce_planks")
                if edge:
                    ship.set(x, GALLERY + 1, z, "railing")
    for z in range(16, 37, 4):
        for y in (8, 9, 10):
            ship.set(13, y, z, WOOD)
            for x in (11, 12):
                ship.set(x, y, z, "dark_oak_fence")
        ship.set(14, 10, z, "dark_oak_stairs", facing="west", half="top")
        if z < 32:
            ship.set(11, GALLERY + 1, z, "composter" if z == 20 else "barrel")
    ship.set(10, 10, 36, "dark_oak_fence")                               # the last lattice reaches out to the wall of the tower
    beds = {(11, z) for z in range(17, 32) if z % 4 and not 24 < z < 28}
    garden(ship, beds, GALLERY + 1, rim="dark_oak_trapdoor", blooms=flowers(beds, 2, 3))
    for z in (25, 26, 27):                                               # a window seat between the beds, facing the palm
        ship.set(11, GALLERY + 1, z, "dark_oak_stairs", facing="west")
    flight(ship, 15, DECK + 1, 33, "south", 4, STAIR, wide=2, under="soffit")


def portal(ship):
    """The great portal at the head of the hall: a tiled frame round one tall arch between two turrets, a ribbed vault behind it, and a balcony
    for the bridge inside."""
    for y in range(DECK + 1, 22):
        w = ARCH.get(y, -1)
        for d in range(w + 1, 8):
            if d == 7:
                ship.set(10, y, GATE - 1, CUT)
            if 0 < d == w + 1 and w < ARCH.get(y - 1, -1):
                ship.set(MID - d, y, GATE, STAIR, facing="west", half="top")
            else:
                line = d == w + 1 or d <= ARCH.get(y - 1, -1)
                ship.set(MID - d, y, GATE, CUT if d == 7 or y == 21 else GLAZE if d == 6 or y == 20 else SAND if line else MOSAIC)
        if w >= 0:
            for z in range(GATE + 1, FRONT):
                for d in range(w + 1, max(w + 1, ARCH.get(y - 1, 4)) + 1):
                    ship.set(MID - d, y, z, (GILT if z in (8, 10) else TILE) if y > 14 else TILE if y == 12 else CLAY if y == DECK + 1 else SAND)
    for z in range(GATE + 1, FRONT):
        for d in (0, 1):
            ship.set(MID - d, 19, z, GILT if z in (8, 10) else TILE)
    for d in range(8):
        ship.set(MID - d, 21, GATE - 1, STAIR, facing="south", half="top")
        if d in (3, 5):
            merlon(ship, MID - d, 22, GATE)
        elif d == 4:
            ship.set(MID - d, 22, GATE, "lantern")
    ship.set(9, 16, GATE, STAIR, facing="east", half="top")              # a little domed turret, carried out from each upper corner
    ship.set(10, 16, GATE + 1, STAIR, facing="north", half="top")
    for y in range(17, 23):
        for x, z in ((9, GATE), (10, GATE - 1), (10, GATE), (10, GATE + 1)):
            ship.set(x, y, z, TILE if y == 21 else CUT)
    ship.set(11, 22, GATE, CUT)
    cap(ship, 10, 23, GATE)
    ship.set(10, 26, GATE, "pennant")
    for d, y in ((0, 22), (1, 22), (0, 23)):                             # its crest, stepped and gilt like the crowns of the domes
        ship.set(MID - d, y, GATE, GILT)
    ship.set(MID, 24, GATE, "pennant")
    for z in range(9, FRONT):
        for x in range(13, MID + 1):
            ship.set(x, GALLERY, z, GLAZE if z == 9 else "spruce_planks")
            if z == 9 and x != MID:
                ship.set(x, GALLERY + 1, z, SAND)
    ship.set(14, GALLERY + 2, 9, "sandstone_wall", up="true")            # a lamp post at each end of the bridge's parapet
    ship.set(14, GALLERY + 3, 9, "lantern")
    door(ship, 12, DECK + 1, 8, "west", "dark_oak")
    ship.set(10, 18, GATE - 2, "red_wall_banner", facing="north")
    ship.set(MID, GALLERY, 8, "nameplate", facing="north")


def leaf(ship, x, z, facing, hinge):
    """A leaf of a gate, standing open, folded back against the wall beside its arch."""
    for half, up in (("lower", 1), ("upper", 2)):
        ship.set(x, DECK + up, z, "dark_oak_door", facing=facing, half=half, hinge=hinge, open="true")


def side_gate(ship):
    """The gate in the ship's side: the great portal's frame again, small, over two boarding ramps with steps down to them."""
    for z in range(23, 30):
        d = abs(z - 26)
        for y in range(DECK + 1, 14):
            if y == 11 and d == 1:
                ship.set(SIDE, y, z, STAIR, facing="north" if z < 26 else "south", half="top")
            elif d > 1 or y > 11:
                ship.set(SIDE, y, z, CUT if d == 3 or y == 13 else GLAZE)
            else:
                ship.remove(SIDE, y, z)
        if d == 3:
            for y in range(3, 14):
                ship.set(SIDE - 1, y, z, CUT if y > 3 else CLAY)
        else:
            ship.set(SIDE - 1, 13, z, STAIR, facing="east", half="top")
        if d % 2:
            merlon(ship, SIDE, 14, z, "red_light" if d == 3 else "warped_slab")
        if d < 2:
            for y in (4, 5, 6):                                          # a panel of tiles in the ship's side below
                ship.set(SIDE, y, z, MOSAIC)
            if d:
                ship.remove(SIDE, DECK, z)
                ship.set(SIDE + 1, DECK, z, STAIR, facing="east")
                ship.set(SIDE, DECK - 1, z, STAIR, facing="east")
                ship.set(SIDE - 1, DECK - 2, z, "ramp", facing="west")
            else:
                ship.set(SIDE, DECK, z, "dark_oak")
    ladder(ship, SIDE - 1, 0, DECK, 26, "west")                          # between the ramps, down to the ground
    for z in range(24, 29):                                              # a striped canopy over the ramps, with a lamp under it
        for x, y in ((3, 12), (2, 12), (1, 11)):
            ship.set(x, y, z, "white_wool" if z % 2 else "cyan_wool")
    ship.set(2, 11, 26, "lamp", hanging="true")
    for z in (23, 29):
        ship.set(SIDE - 2, 12, z, "red_wall_banner", facing="west")


def terrace(ship):
    """The terrace between the towers: striped awnings along the hall's wall, over a tea table forward and the pod bay's edge aft, and beds
    round the towers' feet, each with a barrel and a composter in its edge."""
    for z in range(18, 34):
        name = "red_wool" if z % 2 == 0 else "white_wool"
        if not 25 <= z <= 27:
            for x, y in ((9, 12), (8, 11), (7, 10)) if z < 25 else ((9, 11), (8, 10)):
                ship.set(x, y, z, name)
    for z, y in ((18, 11), (24, 11), (28, 10), (33, 10)):
        ship.set(9, y, z, "dark_oak_stairs", facing="east", half="top")
        if y == 11:
            ship.set(8, 10, z, "dark_oak_stairs", facing="east", half="top")
    for name, places in (("barrel[facing=up]", ((9, 9), (9, 19), (9, 32))), ("composter", ((10, 11), (8, 19), (8, 32)))):
        for x, z in places:
            ship.put(x, DECK + 1, z, name)
    for cx, cz, r, _ in (FORE, AFT):
        free = {(x, z) for x, z in plan_box(SIDE + 1, 9, 9, 41) if (x, DECK, z) in ship.cells and (x, DECK + 1, z) not in ship.cells}
        bed = {(cx + x, cz + z) for x, z in disc(r + 1.2) - disc(r)} & free
        for _ in range(2):                                               # filled out to straight edges
            bed |= {(x, z) for x, z in free if sum((x + d[0], z + d[2]) in bed for d in DIRECTIONS.values()) > 1}
        garden(ship, bed, DECK + 1, rim="warped_trapdoor", blooms=flowers(bed - {(7, 10), (8, 10), (9, 41)}))
    for x, z, bush in ((7, 10, "azure_bluet"), (8, 10, "azalea"), (9, 41, "flowering_azalea")):
        ship.set(x, DECK + 1, z, "moss_block")
        ship.set(x, DECK + 2, z, bush)
    for z in (20, 21, 22):
        ship.set(9, DECK + 1, z, "dark_oak_stairs", facing="east")
    ship.set(8, DECK + 1, 21, "dark_oak_slab", type="top")
    ship.set(8, DECK + 2, 21, "lantern")
    for z in range(19, 24):
        for x in (6, 7, 8):
            if (x, DECK + 1, z) not in ship.cells:
                ship.set(x, DECK + 1, z, "red_carpet")
    for x, y, z in ((8, 10, 19), (8, 10, 23), (9, 10, 30)):              # lamps under the awnings
        ship.set(x, y, z, "lamp", hanging="true")


def minaret(ship, steam):
    """The minaret at the hall's back corner, with a ladder up to its balcony; in the steam twin it is a funnel."""
    x0, z0 = 12, 41
    for y in range(DECK + 1, 25):
        for x, z in ring(disc(1)):
            ship.set(x0 + x, y, z0 + z, TILE if y in (12, 17) else CLAY if y == 8 else GLAZE if y == 20 else SAND)
    for x, z in disc(2.3) - disc(1):                                     # its balcony
        ship.set(x0 + x, 21, z0 + z, SAND)
    for x, z in ring(disc(2.3)):
        ship.set(x0 + x, 21, z0 + z, STAIR, facing=OPPOSITE[outward(x, z)], half="top")
        ship.set(x0 + x, 22, z0 + z, "railing")
    bulb(ship, x0, 25, z0, steam)
    ship.set(x0, 16, z0 + 2, "red_wall_banner", facing="south")
    for x, z in ((-1, -1), (1, -1), (-1, 1), (1, 1)):                    # lamps round it, under the cap
        ship.set(x0 + x, 24, z0 + z, "lamp", hanging="true")
    if steam:
        ship.remove(x0, DECK, z0)
        return
    ship.set(x0, 31, z0, "flag")
    ladder(ship, x0, DECK + 1, 21, z0, "south")
    door(ship, x0, DECK + 1, z0 + 1, "north", "dark_oak")
    for y in (22, 23):
        ship.remove(x0, y, z0 + 1)


def forecourt(ship):
    """Before the portal: the bow platform, with the clamp, the bell and the searchlights, and a small garden at each side behind a door."""
    for x in range(14, MID + 1):
        ship.set(x, DECK + 1, 4, STAIR, facing="north")
    ship.set(MID, 8, 0, STAIR, facing="south", half="top")
    ship.set(MID, 9, 0, "figurehead")
    ship.set(MID, 9, 2, "clamp")
    ship.set(12, 9, GATE - 1, "bell", facing="north")
    for x, z, bloom in ((12, 4, "flowering_azalea"), (11, 4, "azure_bluet"), (12, 3, "orange_tulip")):
        ship.set(x, DECK + 1, z, "moss_block")
        ship.set(x, DECK + 2, z, bloom)
    for x, z, back in ((10, 7, "north"), (11, 7, "north"), (13, 10, "west"), (13, 11, "west")):
        ship.set(x, DECK + 1, z, "dark_oak_stairs", facing=back)


def stern_court(ship):
    """Behind the hall: broad steps up to a garden along the stern, with a covered well in its middle."""
    up = DECK + 2
    floor = {(x, z) for x, y, z in ship.cells if y == DECK + 1 and z >= 44 and ship.at(x, y, z) == "minecraft:birch_planks"}
    beds = {(x, z) for x, z in floor if x <= 12 and (z == 44 or any((x + a, z + b) not in floor for a, b in ((-1, 0), (0, 1), (-1, 1))))}
    beds |= {(13, 48), (14, 48)}
    for x, z in floor:                                                   # the beds lie level with the boards, behind a line of tiles
        if (x, z) in beds:
            ship.set(x, DECK + 1, z, "dirt")
        elif x < 14 and any((x + a, z + b) in beds for a in (-1, 0, 1) for b in (-1, 0, 1)):
            ship.set(x, DECK + 1, z, TILE)
    for x, z, bloom in flowers(beds):
        ship.set(x, up, z, bloom)
    for x in range(14, MID + 1):
        ship.set(x, DECK + 1, 44, STAIR, facing="south")
    for x, z in ((16, 45), (16, 46), (16, 47), (MID, 47)):
        ship.set(x, up, z, CUT)
    for y in (up + 1, up + 2):
        for z in (45, 47):
            ship.set(16, y, z, "sandstone_wall", up="true")
    cap(ship, MID, up + 3, 46)
    ship.set(MID, up + 6, 46, "white_light")
    ship.set(MID, up + 2, 46, "lamp", hanging="true")
    for z in (45, 46):                                                   # a bench on each side of it, on a rug
        ship.set(13, up, z, "dark_oak_stairs", facing="west")
        for x in (14, 15):
            ship.set(x, up, z, "red_carpet")
    ship.set(9, DECK + 1, 43, "composter")
    ship.set(8, DECK + 1, 43, "barrel", facing="up")


def bulwark(ship, hull):
    """Merlons along the gunwale, every other block from the stem to the sternpost, with lanterns among them."""
    rim = {p: y for p, y in hull.rim().items() if p[0] <= MID}
    path, here = [], min(rim, key=lambda p: (p[1], -p[0]))
    left = set(rim)
    while here:                                                          # walk the rim cell by cell, straight steps before slanting ones
        path.append(here)
        left.discard(here)
        steps = [(abs(x - here[0]) + abs(z - here[1]), x, z) for x, z in left if max(abs(x - here[0]), abs(z - here[1])) == 1]
        here = min(steps)[1:] if steps else None
    for i, (x, z) in enumerate(path):
        y = rim[(x, z)] + 1
        if (x, y - 1, z) not in ship.cells or (x, y, z) in ship.cells:
            continue
        if i % 2 == 0 or (x, z) == (SIDE, 18):
            merlon(ship, x, y, z, "lantern" if (x, z) in ((SIDE, 18), (SIDE, 21), (SIDE, 31), (13, 49), (MID, 49)) else "warped_slab")
        elif (x, z) in ((12, 2), (10, 4), (6, 44), (10, 48), (12, 49)):
            ship.set(x, y, z, "lantern")
    ship.set(6, DECK + 2, 10, "railing")                                 # a rail by the forward garden, where a merlon would stand before a window
    ship.set(14, 11, 1, "searchlight", facing="north")


# ---- below ---------------------------------------------------------------------------------------------------------------

def engine_hall(ship, hull, steam):
    """The engines under the stern court, behind a lattice; a trunk along each side of the hold feeds a lift jet under every tower, and the
    other jets blow out astern. The ladder of the well leads up to the court."""
    up, era = HOLD + 1, "steam" if steam else "turbine"
    for y in range(4, 8):
        ship.set(MID, y, 47, WOOD)
    ladder(ship, MID, 3, DECK + 1, 46, "north")
    for y, z in ((1, 44), (2, 45)):
        ship.set(MID, y, z, "mangrove_stairs", facing="south")
    if steam:
        outlets = [o for x in (11, 21) for o in drive(ship, "steam_engine_medium", x, up, ENGINES)]
        for x in (13, 23):
            store(ship, era, x, up, ENGINES - 1)
    else:
        outlets = drive(ship, "turbine_engine_large", MID, up, ENGINES)
        store(ship, era, 20, up, ENGINES - 1)
    trunk = [(x, 6, 44) for x in range(7, 28)] + [(x, 6, z) for x in both(7) for z in range(14, 44)] \
        + [(at, 6, z) for a, b, z in ((5, 6, 14), (3, 6, 38)) for x in range(a, b + 1) for at in both(x)]
    duct(ship, era, trunk, replace=True)
    lifts = [(x, 6, z, "west" if x < MID else "east") for a, z in ((4, 14), (2, 38)) for x in both(a)]
    aft = lambda x: max(z for a, y, z in hull.body.skin if (a, y) == (x, 4))
    shaft = {(MID, y, z) for y in range(2, 8) for z in (45, 46, 47)}
    plumb(ship, era, outlets, [(x, 4, aft(x), "south") for x in ((11, 15, 19, 23) if steam else (12, 17, 22))] + lifts,
          through=("sandstone", CUT, CLAY), avoid=shaft, dear={(x, y, z) for x in range(4, 31) for y in (1, 2, 3) for z in range(4, 48)},
          inside=hull.body.room)
    for x, y, z in hull.body.skin:                                       # the jets blow out through a gilt band round the stern
        if y == 4 and z >= 43 and ship.at(x, y, z) == "minecraft:terracotta":
            ship.set(x, y, z, "stripped_oak_wood")
    for x, y, z, _ in lifts:
        ship.set(x, y, z, ERA_BLOCKS[era][2], facing="down")
        ship.remove(x, y - 1, z)
    for x in range(5, 30):                                               # the lattice
        for y in range(1, 7):
            if (x, y, BULK) not in ship.cells and not (abs(x - MID) < 2 and y < 4) and (x, z) in hull.level(y):
                ship.set(x, y, BULK, WOOD if x in both(13) or abs(x - MID) == 2 else "dark_oak_fence")
    for x, y, z in ((9, 6, 37), (15, 6, 37), (13, 7, 46)):
        for at in both(x):
            ship.put(at, y, z, "lamp", hanging="true")
    for x, z in ((7, 40), (13, 45)):                                     # lamps on the turn of the hull, beside the engines and behind them
        for at in both(x):
            ship.put(at, up + 1, z, "hull_lantern")
    if not steam:                                                        # the engineer's desk, where the twin has her second engine
        furnish(ship, up, {(8, 39): "barrel[facing=up]", (8, 40): "dark_oak_slab[type=top]", (8, 41): "dark_oak_slab[type=top]",
                           (9, 40): "seat[facing=west]"})
        furnish(ship, up + 1, {(8, 39): "lantern", (8, 41): "candle[candles=2]"})
    furnish(ship, up, {(26, 38): "crafting_table", (26, 39): "blast_furnace[facing=west]", (26, 40): "furnace[facing=west]",    # the workshop
                       (26, 41): "anvil[facing=north]", (25, 42): "barrel[facing=up]"})


def warehouse(ship):
    """The hold: a nave under sandstone arches, barrels in tiers up the starboard side, clear floor to port with a tally desk by the stair, and a
    stable in the bow."""
    up = HOLD + 1
    flight(ship, 12, up, 30, "south", 7, "dark_oak_stairs", wide=2, under="soffit")
    for y in (DECK + 1, DECK + 2):                                       # a lattice between the way down and the way up, and one below
        rails(ship, [(13, z) for z in (33, 34, 35)], y, "dark_oak_fence")
    for z in (32, 33, 34):
        for y in (5, 6):
            ship.put(10, y, z, "dark_oak_fence")
    for z in range(12, 33, 4):
        for x in both(13):
            for y in range(1, 7):
                ship.put(x, y, z, CLAY if y == 1 else CUT if y < 6 else SAND)
            ship.put(x + (1 if x < MID else -1), 6, z, STAIR, facing="west" if x < MID else "east", half="top")
            ship.put(x, 6, z + 1, STAIR, facing="north", half="top")
            ship.put(x, 6, z + 2, SLAB, type="top")
            ship.put(x, 6, z + 3, STAIR, facing="south", half="top")
        for x in range(15, 20):
            ship.put(x, 6, z, SLAB, type="top")
    for z in range(14, 35, 4):
        ship.put(MID, 6, z, "chain")
        ship.put(MID, 5, z, "lamp", hanging="true")
    for z in range(12, BULK):
        for x in (16, 17, 18):
            if star(x - MID, z - 26) >= 5:                               # the runner stops at the star in the floor
                ship.put(x, up, z, "cyan_carpet")
    for z in range(17, 32):
        if z % 4:
            ship.put(26, up, z, "barrel", facing="west")
            ship.put(27, up + 1, z, "barrel", facing="west")
    for z in (17, 18, 19, 25, 26, 27):
        for y in (up, up + 1) if z != 18 else (up,):
            ship.put(22, y, z, "barrel", facing="up" if y > up else "west")
    for z in (21, 22):
        ship.put(22, up, z, "hay_block")
    ship.put(22, up + 1, 21, "hay_block")
    for z in (15, 22, 29):                                               # lamps down both aisles
        for x in both(10):
            ship.put(x, 6, z, "lamp", hanging="true")
    for z in range(20, 33, 4):                                           # posts against the hull at every arch, with a lamp on each
        for x in both(6):
            for y in range(up + 1, up + 4):
                ship.put(x, y, z, "dark_oak_fence")
            ship.put(x, up + 4, z, "lantern")
    furnish(ship, up, {(8, 27): "chest[facing=east]", (8, 28): "lectern[facing=east]", (8, 29): "barrel[facing=up]", (8, 15): "chest[facing=east]"})
    ship.put(8, up + 1, 29, "lantern")                                   # the tally desk, at the foot of the stair
    furnish(ship, up, {(9, 13): "red_wool", (10, 13): "white_wool", (9, 14): "orange_wool", (10, 14): "cyan_carpet"})                # bales of cloth
    furnish(ship, up + 1, {(9, 13): "cyan_wool", (10, 13): "magenta_carpet", (9, 14): "yellow_carpet"})
    for x in range(14, 21):                                              # nether wart on the rising floor of the bow
        ship.set(x, up + 1, 5, "soul_sand")
    ship.put(MID, 6, 8, "lamp", hanging="true")
    for x in both(14):                                                   # the stable
        for z in range(7, 12):
            if z != 9:
                ship.put(x, up, z, "dark_oak_fence")
        ship.put(x, up, 9, "dark_oak_fence_gate", facing="east")
        ship.put(x, up + 1, 7, "lantern")
        ship.put(x, up + 1, 11, "lantern")
    for x in both(12):
        ship.put(x, up, 11, "dark_oak_fence")
        ship.put(x, up, 8, "hay_block")
        ship.put(x, up, 9, "composter")
        ship.put(x, 6, 9, "lamp", hanging="true")
        ship.put(x + (1 if x < MID else -1), up, 11, "dark_oak_fence")
        ship.put(x + (-1 if x < MID else 1), up, 11, "dark_oak_fence")
        for z in (7, 8, 9, 10):                                          # straw
            for k in (-1, 0, 1):
                if (x + k, up, z) not in ship.cells:
                    ship.put(x + k, up, z, "yellow_carpet")


# ---- the market and the rooms ----------------------------------------------------------------------------------------------

def market(ship):
    """The street of stalls, the palm in its middle, and the lamp maker's nook beside the starboard stair."""
    box, board, dark = "barrel[facing=out]", "spruce_slab[type=top]", "dark_oak_slab[type=top]"
    cloth = {(0, 0, 0): "red_wool", (0, 0, 1): "orange_wool", (0, 1, 0): "loom[facing=out]", (0, 1, 1): "lime_wool",
             (0, 2, 0): "blue_wool", (0, 2, 1): "purple_wool", (2, 0, 0): board, (2, 0, 1): "magenta_carpet",
             (2, 1, 0): board, (2, 1, 1): "light_blue_carpet"}
    spice = {(0, 0, 0): "barrel", (0, 0, 1): "orange_carpet", (0, 1, 0): "barrel", (0, 1, 1): "yellow_carpet",
             (0, 2, 0): "barrel", (0, 2, 1): "red_carpet", (2, 0, 0): "barrel[facing=up]", (2, 0, 1): "brown_carpet",
             (2, 1, 0): "barrel[facing=up]", (2, 1, 1): "green_carpet"}
    books = {**{(0, k, h): "bookshelf" for k in range(3) for h in (0, 1)},
             (2, 0, 0): "lectern[facing=out]", (2, 1, 0): board, (2, 1, 1): "lantern"}
    tools = {(0, 0, 0): "smithing_table", (0, 1, 0): "stonecutter[facing=out]", (0, 2, 0): box, (0, 2, 1): box,
             (2, 0, 0): "anvil[facing=north]", (2, 1, 0): "grindstone[facing=out]"}
    potions = {(0, 0, 0): "purple_stained_glass", (0, 0, 1): "magenta_stained_glass", (0, 1, 0): "bookshelf", (0, 1, 1): "brewing_stand",
               (0, 2, 0): "lime_stained_glass", (0, 2, 1): "light_blue_stained_glass", (2, 0, 0): dark, (2, 0, 1): "brewing_stand",
               (2, 1, 0): dark, (2, 1, 1): "purple_candle[candles=3]"}
    fish = {(0, 0, 0): box, (0, 0, 1): box, (0, 1, 0): "dried_kelp_block", (0, 2, 0): box,
            (2, 0, 0): "snow_block", (2, 0, 1): "sea_pickle[pickles=3,waterlogged=false]",
            (2, 1, 0): "snow_block", (2, 1, 1): "sea_pickle[pickles=2,waterlogged=false]"}
    for port, z, colour, goods in ((True, 17, "magenta", cloth), (True, 21, "orange", spice), (True, 29, "blue", books),
                                   (False, 17, "gray", tools), (False, 21, "purple", potions), (False, 29, "light_blue", fish)):
        stall(ship, port, z, colour, goods)
    furnish(ship, DECK + 1, {**{(x, 33): "barrel[facing=south]" for x in (21, 22, 23)}, (23, 34): dark, (23, 35): dark})            # the nook
    furnish(ship, DECK + 2, {(23, 33): "lamp", (22, 33): "soul_lantern", (21, 33): "lantern", (23, 34): "soul_lantern", (23, 35): "lamp"})
    ship.put(22, GALLERY - 1, 34, "lamp", hanging="true")
    ship.clear((22, DECK + 1, 36), (23, DECK + 2, 36))
    for x, z in plan_box(16, 18, 25, 27):                                # the palm in its bed, with a seat all round
        ship.set(x, DECK + 1, z, "moss_block")
    for k in (-1, 0, 1):
        for x, z, back in ((15, 26 + k, "east"), (19, 26 + k, "west"), (17 + k, 24, "south"), (17 + k, 28, "north")):
            ship.set(x, DECK + 1, z, STAIR, facing=back)
    for y in range(DECK + 1, 15):
        ship.set(MID, y, 26, "packed_mud")
    for dx, dz in plan_box(-3, 3, -3, 3):
        if (dx == 0 or dz == 0) or abs(dx) == abs(dz) == 1:
            ship.set(MID + dx, 15, 26 + dz, "jungle_leaves")
            if abs(dx) + abs(dz) > 2 or abs(dx) == abs(dz) == 1:
                ship.set(MID + dx, 14, 26 + dz, "jungle_leaves")
    ship.set(MID, 16, 26, "jungle_leaves")
    for z in (20, 32):                                                   # chandeliers under the ridge
        for y in range(16, 20):
            ship.set(MID, y, z, "chain")
        for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            ship.set(MID + dx, 15, z + dz, "dark_oak_fence")
            if dx or dz:
                ship.set(MID + dx, 14, z + dz, "lamp", hanging="true")
    for z in range(FRONT, BACK + 1):                                     # the runner down the street
        for x in (16, 17, 18):
            if (x, DECK + 1, z) not in ship.cells:
                ship.set(x, DECK + 1, z, "red_carpet")


def stall(ship, port, z0, colour, goods):
    """One stall under the gallery: its goods by (depth from the wall, place along it, height), a striped cloth over its front, and a lamp."""
    out = "east" if port else "west"
    column = lambda depth: 11 + depth if port else 23 - depth
    for (depth, k, h), name in goods.items():
        ship.put(column(depth), DECK + 1 + h, z0 + k, name.replace("=out", "=" + out))
    for k in range(3):
        ship.put(column(3), DECK + 3, z0 + k, "white_wool" if k == 1 else f"{colour}_wool")
    ship.put(column(1), DECK + 3, z0 + 1, "lamp", hanging="true")


def ground_rooms(ship):
    """The rooms in the feet of the towers: the counting house and the kitchen to port, the gardener's store and the tea room to starboard."""
    up, board, aft, fore = DECK + 1, "dark_oak_slab[type=top]", "barrel[facing=south]", "barrel[facing=north]"
    for z in (14, 38):
        for at in both(9):
            door(ship, at, up, z, "west" if at < MID else "east", "dark_oak")
    furnish(ship, up, {(4, 14): "seat[facing=east]", (5, 13): board, (5, 14): board, (5, 12): "cartography_table",              # the counting house
                       (6, 12): "chest[facing=south]", (7, 12): aft, (5, 16): "bookshelf", (6, 16): "bookshelf", (7, 16): "bookshelf"})
    furnish(ship, up + 1, {(5, 14): "candle[candles=2]", (5, 16): "bookshelf", (7, 16): "bookshelf", (6, 16): "lantern"})
    furnish(ship, up, {(x, z): "green_carpet" for x in (6, 7) for z in (13, 14, 15)})
    furnish(ship, up, {(5, 12): "composter", (6, 12): aft, (7, 12): aft, (4, 13): "hay_block", (4, 15): "barrel[facing=up]",    # the gardener's store
                       (5, 16): "crafting_table", (6, 16): fore, (7, 16): fore}, star=True)
    for z in (12, 16):                                                   # a shelf of pots over each row of barrels
        furnish(ship, up + 1, {(6, z): "spruce_trapdoor[half=top]", (7, z): "spruce_trapdoor[half=top]"}, star=True)
        furnish(ship, up + 2, {(6, z): "flower_pot", (7, z): "flower_pot" if z == 12 else "lantern"}, star=True)
    furnish(ship, up, {(2, 36): "barrel[facing=east]", (2, 37): "smoker[facing=east]", (2, 38): "crafting_table",               # the kitchen
                       (2, 39): "furnace[facing=east]", (2, 40): "barrel[facing=east]", (3, 35): aft, (4, 35): board, (5, 35): "composter",
                       (6, 35): board, (7, 35): aft, (5, 38): board, (6, 38): board, (5, 37): "dark_oak_stairs[facing=north]",
                       (6, 37): "dark_oak_stairs[facing=north]", (5, 39): "dark_oak_stairs[facing=south]",
                       (6, 39): "dark_oak_stairs[facing=south]", (3, 41): "hay_block", (4, 41): fore, (5, 41): "pumpkin", (6, 41): fore,
                       (7, 41): "melon"})
    furnish(ship, up + 1, {(5, 38): "candle[candles=3]", (6, 38): "cake", (4, 35): "flower_pot", (6, 35): "candle[candles=2]"})
    divan = {(2, z): "mangrove_stairs[facing=west]" for z in range(36, 41)}                                                     # the tea room
    for z, side in ((35, "north"), (41, "south")):
        divan.update({(x, z): f"mangrove_stairs[facing={side}]" for x in range(3, 7)})
    furnish(ship, up, {**divan, (7, 35): "barrel[facing=up]", (7, 41): "jukebox", (5, 38): board}, star=True)
    furnish(ship, up + 1, {(7, 35): "brewing_stand", (5, 38): "cake"}, star=True)
    for x in range(26, 32):
        for z in range(35, 42):
            if (x, up, z) not in ship.cells and (x, DECK, z) in ship.cells:
                ship.put(x, up, z, "red_carpet")


def passages(ship):
    """The four passages under the gallery, from the street to the doors in the towers' feet: a strip of carpet and a lamp in each, and by the wall
    what tells you which door it is: letters and books by the counting house, flowers by the gardener's store, fruit by the kitchen, and a
    bench with two chimes by the tea room."""
    up, chime = DECK + 1, "note_block[instrument=bass,note=0,powered=false]"
    for z in (14, 38):
        for at in both(12):
            ship.put(at, GALLERY - 1, z, "lamp", hanging="true")
        for x in range(10, 16):
            for at in both(x):
                ship.put(at, up, z, "red_carpet")
    for x in range(10, 15):                                              # and a strip from each side gate to the palm
        for at in both(x):
            ship.put(at, up, 26, "red_carpet")
    furnish(ship, up, {(10, 13): "barrel[facing=up]", (11, 13): "dark_oak_stairs[facing=north]", (12, 13): "dark_oak_stairs[facing=north]",
                       (10, 15): "bookshelf", (11, 15): "lectern[facing=north]", (12, 15): "bookshelf",
                       (10, 39): "barrel[facing=north]", (11, 39): "melon", (12, 39): "pumpkin", (13, 39): "hay_block"})
    furnish(ship, up + 1, {(10, 13): "lantern", (10, 39): "pumpkin"})
    furnish(ship, up, {**{(x, z): "moss_block" for x in (10, 11, 12) for z in (13, 15)}, (10, 39): chime, (13, 39): chime,
                       (11, 39): "mangrove_stairs[facing=south]", (12, 39): "mangrove_stairs[facing=south]"}, star=True)
    furnish(ship, up + 1, {(10, 13): "flowering_azalea", (11, 13): "pink_tulip", (12, 13): "cornflower",
                           (10, 15): "azalea", (11, 15): "orange_tulip", (12, 15): "allium"}, star=True)


def lodgings(ship):
    """The merchants' rooms in the towers' upper floors, two beds in each, open to the gas in the domes: the spice seller's and the potion seller's
    forward, the bookseller's and the clothier's aft, each with something of his trade by the bed."""
    up = GALLERY + 1
    for z in (14, 38):
        for at in both(9):
            door(ship, at, up, z, "west" if at < MID else "east", "dark_oak")
    spices = ({(8, 13): "barrel[facing=up]", (8, 15): "barrel[facing=up]"}, {(8, 13): "yellow_carpet", (8, 15): "red_carpet"})
    potions = ({(8, 13): "bookshelf", (8, 15): "purple_stained_glass"}, {(8, 13): "purple_candle[candles=2]", (8, 15): "magenta_stained_glass"})
    for star, colour, (low, high) in ((False, "orange", spices), (True, "purple", potions)):
        x, west = (28, "east") if star else (6, "west")
        for z in (12, 16):
            bunk(ship, x, up, z, west, colour)
        rug = {(a, c): f"{colour}_carpet" for a in (5, 6, 7) for c in (13, 14, 15)}
        furnish(ship, up, {**rug, **low, (7, 12): "chest[facing=south]", (7, 16): "barrel[facing=up]"}, star)
        furnish(ship, up + 1, {**high, (7, 16): "candle[candles=2]"}, star)
    books = ({(7, 35): "bookshelf", (7, 41): "bookshelf"}, {(7, 35): "bookshelf", (7, 41): "lantern"})
    cloth = ({(7, 35): "loom[facing=south]", (7, 41): "light_blue_wool"}, {(7, 35): "white_carpet", (7, 41): "blue_wool"})
    for star, colour, (low, high) in ((False, "red", books), (True, "blue", cloth)):
        x, west = (29, "east") if star else (5, "west")
        for z in (35, 41):
            bunk(ship, x, up, z, west, colour)
        rug = {(a, c): f"{colour}_carpet" for a in range(3, 8) for c in range(37, 40)}
        furnish(ship, up, {**rug, **low, (6, 35): "chest[facing=south]", (6, 41): "barrel[facing=up]",
                           (5, 38): "dark_oak_slab[type=top]", (4, 38): "dark_oak_stairs[facing=west]"}, star)
        furnish(ship, up + 1, {**high, (6, 41): "candle[candles=2]", (5, 38): "candle[candles=3]"}, star)


def parlour(ship):
    """The merchants' parlor, where the stairs come up at the gallery's after end: a divan the length of the great window, two armchairs, a rug, and
    books in the corners."""
    up, board = GALLERY + 1, "dark_oak_slab[type=top]"
    furnish(ship, up, {**{(x, 39): "mangrove_stairs[facing=south]" for x in range(14, 21)}, (16, 38): board, (18, 38): board})
    furnish(ship, up + 1, {(16, 38): "candle[candles=3]", (18, 38): "lantern"})
    for star in (False, True):
        furnish(ship, up, {(13, 39): board, (12, 39): "bookshelf", (11, 39): "bookshelf", (13, 38): "seat[facing=east]"}, star)
        furnish(ship, up + 1, {(13, 39): "lantern", (12, 39): "bookshelf", (11, 39): "bookshelf"}, star)
    for x in range(12, 23):
        for z in (37, 38):
            if (x, up, z) not in ship.cells:
                ship.put(x, up, z, "orange_carpet" if x in (12, 22) else "red_carpet")


def bridge_balcony(ship):
    """The bridge, on the balcony inside the great arch, looking out over the bow, and the end of the gallery before its door: a runner that also
    joins the doors of the two forward rooms, and a bench on each side."""
    up = GALLERY + 1
    for x, z in {(x, 14) for x in range(10, 25)} | {(MID, 13)}:
        ship.put(x, up, z, "red_carpet")
    for a in (13, 14):
        for x in both(a):
            ship.put(x, up, 13, "dark_oak_stairs", facing="north")
    door(ship, MID, up, FRONT, "north", "dark_oak")
    ship.remove(18, up, 9)
    bridge(ship, MID, up, 9, telegraph=1, panel=(16, up, 10), chart=(14, up, 10))
    for x in both(15):
        ship.set(x, up + 1, FRONT, "glass_pane")
    ship.put(20, up, 10, "seat", facing="north")
    for y in (16, 17, 18):
        ship.put(MID, y, 10, "chain")
    ship.put(MID, 15, 10, "lamp", hanging="true")
    for x in both(15):                                                   # lamps under it, that light the way in
        ship.put(x, GALLERY - 1, 10, "lamp", hanging="true")
    furnish(ship, up, {(13, 11): "bookshelf", (13, 10): "barrel[facing=up]", (21, 11): "bookshelf", (21, 10): "barrel[facing=up]"})
    furnish(ship, up + 1, {(13, 11): "bookshelf", (13, 10): "lantern", (21, 11): "bookshelf", (21, 10): "lantern"})
    for x in both(14):
        ship.put(x, up + 2, FRONT - 1, "red_wall_banner", facing="north")
    for x in range(15, 21):                                              # a rug behind the helm; beside the chart table it would be a step up
        ship.put(x, up, 11, "red_carpet")


def lighten(ship):
    """Takes out the blocks buried in the walls and the floors, shut in on all six sides by whole ones, wherever what is round the gap still holds
    together: nobody can see them, and they weigh as much as the rest."""
    whole = {material(n)[0] for n in (SAND, CUT, CLAY, GILT, TILE, GLAZE, MOSAIC, WOOD, "gilt", "spruce_planks", "birch_planks", "mangrove_planks",
                                      "red_terracotta", "stripped_warped_hyphae", "cyan_wool", "red_wool", "white_wool", "dirt", "moss_block",
                                      "packed_mud")}
    sides, cube = list(DIRECTIONS.values()), [(a, b, c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1)]
    for x, y, z in [(x, y, z) for x, y, z in ship.cells if all(ship.at(x + a, y + b, z + c) in whole for a, b, c in [(0, 0, 0)] + sides)]:
        near = {(a, b, c) for a, b, c in cube if (a or b or c) and (x + a, y + b, z + c) in ship.cells}
        beside = [d for d in sides if d in near]
        held = beside[:1]
        for a, b, c in held:
            held += [n for n in ((a + d[0], b + d[1], c + d[2]) for d in sides) if n in near and n not in held]
        if all(d in held for d in beside):
            ship.remove(x, y, z)
