"""The Ironclad Monitor: a turtle in iron, the lowest, widest and meanest thing in the air.

A flat raft, pointed at both ends, has a brass knife edge all round it, a red strake above the edge, and a ram with a brass nose at the bow.
On it lies a long shell of armor: two upright courses, then gray courses that step in like tiles to a flat crown, with an armored strap up
each corner. Two round barbettes swell out of each side as far as the edge, hooped with brass under pale domes, an aether cannon in each
behind a brass port. Forward on the crown sits the conning tower, a helmet with open slits under its lid and a signal mast on top. The jets
blow from under the after end of the raft, and from below the lift cells show through a strip of glass along either side.

The crew lives in the raft, between those lift cells. The magazine lies forward behind an armored bulkhead. Next comes the crew's deck, with
the captain's cabin and six berths to port, and the galley, the mess table and a planter to starboard. Windows look aft from it into the
engine room, two floors high, with a workshop to port and the hold to starboard. A wide stair climbs from the crew's deck to the gun deck, a
gallery under timber frames round the well over the engines, with the ready racks forward, the officers' table and the sick bay aft, and the
four barbettes opening off it; the engineers have a stair of their own at the after end of the well. A third stair goes on up to the conning
tower.

Doors through the shell lead from the gun deck to the foredeck, where the clamps and the magazine's hatch are, to the after deck, and on each
side to the waist between the barbettes, where the rope ladders come up from the ground. The door in the tower opens on the crown, a step from
the domes and the two searchlights.

The steam twin has three steam engines in line under three funnels, where the turbines stand under a skylight and two ventilators."""
from shipkit import *

W, L = 31, 53
MID, FORE, AFT = 15, 12, 48                                  # the ship's middle column, and the first and last rows of the shell's foot
LOWER, WALK, GUNS, TOWER, CROWN = 0, 3, 4, 8, 9              # the floors: lower deck, outer walk, gun deck, conning tower, crown of the shell
MAGAZINE, MESS, WELL, TRANSOM = 15, 25, 27, 46               # the lower deck's two bulkheads, the first row of the engines, the last of the bottom
DRUM, DRUMS, SIDE_DOOR, PILOT = 6, (22, 38), 30, 20          # the port barbettes' column and rows, the rows of the side doors and the conning tower
FRAMES = (18, 26, 34, 42)                                    # the rows of the gun deck's timber frames
TIMBER = "stripped_dark_oak_log"                             # those frames, the posts of the lower deck and the door jambs

# Half the width of the knife edge, in cells from the middle column, for the rows where it draws in to a point.
BOW = dict(enumerate((0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 14), 3))
STERN = dict(enumerate((14, 14, 13, 12, 11, 10, 9, 8, 6, 4, 1), 42))
COURSES = {4: 0, 5: 0, 6: 1, 7: 2, 8: 4, 9: 6}               # the shell's courses: height -> how far it is set in from the foot
BARBETTES = {4: 5.4, 5: 5.4, 6: 5.4, 7: 5.4, 8: 4.5}         # the radius of a barbette at each course
STRAP = 4                                                    # the straps up the shell's corners stand this far from the middle column
RAIL, DECKING = "nether_brick_fence", "polished_deepslate"                                # the rails, and the walk they stand on
PLATE, TILE, SLATE = "polished_tuff", "polished_tuff_stairs", "polished_tuff_slab"          # the gray of the shell
PALE, PALE_TILE, PALE_SLAB = "polished_andesite", "polished_andesite_stairs", "polished_andesite_slab"      # the lighter gray of the domes


def build(steam=False):
    id, twin_of = steam_variant("ironclad_monitor", steam)
    ship = Ship(id, "cruiser", (W, 18, L), unlock="shop", steam_twin_of=twin_of)
    raft(ship)
    shell(ship)
    decks(ship)
    barbettes(ship)
    conning_tower(ship)
    engines(ship, steam)
    ways(ship)
    if steam:
        for z in (WELL + 2, WELL + 8, WELL + 14):
            uptake(ship, z)
    else:
        skylight(ship)
    timbers(ship)
    magazine(ship)
    quarters(ship)
    mess(ship)
    engine_room(ship)
    gun_deck(ship)
    on_deck(ship)
    gas(ship, tanks(ship), 1.27)
    light(ship)
    return finish(ship)


# ---- plans -----------------------------------------------------------------------------------------------------------------

def beside(x, z):
    """The four cells round a cell of a plan."""
    return {(x + dx, z + dz) for dx, _, dz in (DIRECTIONS[s] for s in HORIZONTAL)}


def seam(z):
    """Whether a row carries one of the black seams across the bottom."""
    return z % 6 == 2


def edge(z):
    return BOW.get(z, STERN.get(z, 15 if 18 < z < 42 else -1))


def rows(half, z0, z1):
    """The (x, z) cells that reach half(z) cells to either side of the middle column, row by row."""
    return {(x, z) for z in range(z0, z1 + 1) for x in range(MID - half(z), MID + half(z) + 1)}


# The beak: half its width along the bottom and the side, for the rows where it stands out ahead of the raft.
BEAK = {0: {0: 0, 1: 0, 2: 1, 3: 1, 4: 1, 5: 1, 6: 1, 7: 2, 8: 2}, 1: {0: 0, 1: 1, 2: 1, 3: 1, 4: 2, 5: 2, 6: 2, 7: 3}}
# The raft's plans from the bottom up: the belly, the side over it, the knife edge, and the outer walk.
KEEL = rows(lambda z: max(edge(z) - 4, BEAK[0].get(z, -1)), 0, TRANSOM)
SIDE = rows(lambda z: max(edge(z) - 2, BEAK[1].get(z, -1)), 0, TRANSOM)
RIM = rows(edge, 3, 52)
DECK = rows(lambda z: edge(z) - 1, 4, 51)


def skin(plan):
    """The cells of a plan with an open side."""
    return {(x, z) for x, z in plan if beside(x, z) - plan}


def inner(plan):
    return plan - edge_cells(plan)


ROOM = KEEL - skin(KEEL)          # the lower deck, from side to side


def disc(x, z, r):
    return {(a, c) for a in range(W) for c in range(L) if math.hypot(a - x, c - z) <= r}


def both(x):
    """A column to port and its fellow to starboard."""
    return x, W - 1 - x


def drums(y):
    r = BARBETTES.get(y, 0)
    return set().union(*(disc(x, z, r) for x in both(DRUM) for z in DRUMS)) if r else set()


def casemate(k):
    """The shell's plan set in by k cells: straight sides, a straight face fore and aft, and corners cut at 45 degrees between them."""
    return {(x, z) for z in range(FORE + k, AFT - k + 1) for x in range(W) if abs(x - MID) <= min(10, STRAP + min(z - FORE, AFT - z)) - k}


def course(y):
    return casemate(COURSES[y]) | drums(y)


def inward(plan, x, z):
    """The way a stair on the edge of a plan faces to climb inward, the same on both sides of the ship."""
    out = "west" if x <= MID else "east"
    bare = [s for s in HORIZONTAL if (x + DIRECTIONS[s][0], z + DIRECTIONS[s][2]) not in plan]
    if out in bare and x != MID:
        return OPPOSITE[out]
    if "north" in bare or "south" in bare:
        return "south" if "north" in bare else "north"
    if bare:
        return OPPOSITE[bare[0]]
    return "south" if (x + DIRECTIONS[out][0], z - 1) not in plan else "north"


# ---- the hull --------------------------------------------------------------------------------------------------------------

def raft(ship):
    """The raft: a belly in plates between black seams, a side of armor, the brass knife edge, the walk inside its red strake, and the beak."""
    def belly(x, z):
        return "armour" if abs(x - MID) == 1 else "black" if seam(z) or abs(x - MID) in (0, 7) else PALE
    for y, plan, below, ring, hide, under in ((0, KEEL, set(), skin(KEEL), "armour", belly), (1, SIDE, KEEL, skin(SIDE), "armour", "black"),
                                              (2, RIM, SIDE, skin(RIM), "brass", "deepslate_tiles")):
        for x, z in plan:
            if (x, z) in ring:
                ship.set(x, y, z, hide)
            elif (x, z) not in below or z < 7:               # the beak is solid
                ship.set(x, y, z, under(x, z) if callable(under) else under)
    for x, z in DECK - inner(course(GUNS)):
        ship.set(x, WALK, z, "red" if (x, z) in skin(DECK) else DECKING)
    for y, z in ((0, 0), (1, 0), (1, 1), (2, 2)):
        ship.set(MID, y, z, "brass")
    for z in range(20, 42):                                  # the glass under the edge, with lift cells behind it
        if not seam(z) and z != SIDE_DOOR:
            for x in both(3):
                ship.set(x, 1, z, "canopy")
                ship.set(x, 2, z, "lift")


def shell(ship):
    """The shell: two upright courses of armor, then courses of tiles up to the flat crown, with whole plates round its corners and an armored
    strap beside them. The barbettes stand out of it in armor, hooped with brass under their domes."""
    for y in COURSES:
        plan, above, turrets = course(y), course(y + 1) if y < CROWN else set(), drums(y)
        wall, ring = skin(plan), edge_cells(plan)
        straps = {(x, z) for x, z in plan - turrets if abs(x - MID) == STRAP}
        flats = {(x, z) for x, z in ring if abs(x - MID) < STRAP or FORE + 6 < z < AFT - 6}         # the straight faces and sides
        tiles = set() if y < 6 else flats - straps - (turrets if y < 8 else set())
        for x, z in plan:
            if (x, z) in (ring if y == GUNS else wall if y == 5 else wall & turrets if y == 6 else ()):
                ship.set(x, y, z, "armour")
            elif (x, z) in tiles:
                ship.set(x, y, z, PALE_TILE if (x, z) in turrets else TILE, facing=inward(plan, x, z))
            elif y == 7 and (x, z) in wall & turrets:
                ship.set(x, y, z, "brass")
            elif y > GUNS and ((x, z) not in above or (x, z) in ring and (y > 5 and (x, z) not in flats or beside(x, z) & tiles)):
                ship.set(x, y, z, "armour" if (x, z) in straps else PALE if (x, z) in turrets and y == CROWN - 1 else PLATE)


def decks(ship):
    """The gun deck with the well over the engines, and below it the bulkheads and the wainscot, with gratings before the lift cells."""
    for x, z in inner(course(GUNS)):
        if not (11 <= x <= 19 and WELL <= z <= 41):
            ship.set(x, GUNS, z, "spruce_planks")
    side = {(x, z) for x, z in KEEL - ROOM if 8 < z < TRANSOM}
    lay(ship, side, 1, "spruce_planks")
    lay(ship, side & RIM, 2, lambda x, y, z: "bars" if MESS - 8 < z < 42 and z != MESS else "spruce_planks")
    lay(ship, side & DECK, 3, "spruce_planks")
    for z in (MAGAZINE, MESS):
        for x, zz in ROOM:
            if zz == z:
                for y in (1, 2, 3):
                    if (x, y, z) not in ship.cells:
                        ship.put(x, y, z, "spruce_planks" if z == MESS else "armour" if y < 3 else "black")
        door(ship, MID, 1, z, "south", "dark_oak")


def tanks(ship):
    """The hollow of the raft beside the crew's deck and under the barbettes, port and starboard."""
    hollow = {(x, 2, z) for x, z in inner(RIM) & SIDE - KEEL if 5 < z < TRANSOM} | {(x, 3, z) for x, z in inner(DECK) & inner(course(GUNS)) - KEEL}
    return [{c for c in hollow if c[0] < MID and c not in ship.cells}, {c for c in hollow if c[0] > MID and c not in ship.cells}]


def cap(ship, x, y, z):
    """The round top of a barbette's dome or of the conning tower's lid."""
    for a, c in disc(x, z, 3.5):
        ship.set(a, y, c, PALE if (a, c) in disc(x, z, 2.5) else PALE_SLAB)


def barbettes(ship):
    """Four aether cannons, each in a port cased in brass between two lanterns. Forward of the gunner stands a rack of shot, aft of him a bench
    under the rammer, and over him the dome is open inside, with a beam across it for the lamp. A step leads from the crown to each dome."""
    for z in DRUMS:
        for x, side in ((DRUM - 5, "west"), (W - 1 - DRUM + 5, "east")):
            gun(ship, x, GUNS + 1, z, side)
            gun_port(ship, x, GUNS + 1, z, side)
            for a, b in [(s, dy) for s in (-1, 0, 1) for dy in (-1, 2)] + [(s, dy) for s in (-2, 2) for dy in (0, 1)]:
                ship.set(x, GUNS + 1 + b, z + a, "brass")
            for a in (-2, 2):
                ship.put(x + (1 if side == "west" else -1), GUNS + 1, z + a, "hull_lantern")
        for x in both(DRUM):
            for a, c in disc(x, z, 3.5) - disc(x, z, 2.5):
                if ship.at(a, GUNS, c) == "minecraft:spruce_planks":
                    ship.set(a, GUNS, c, "brass")
            for a in (x - 1, x, x + 1):
                ship.put(a, GUNS + 1, z - 4, "barrel", facing="south")
                ship.put(a, GUNS + 1, z + 4, "spruce_stairs", facing="south")
                ship.put(a, GUNS + 2, z + 4, "lightning_rod", facing="east" if x < MID else "west")
            ship.put(x, GUNS + 2, z - 4, "barrel", facing="south")
            cap(ship, x, CROWN, z)
            for a, c in disc(x, z, 2.5):
                ship.remove(a, CROWN - 1, c)
                if c == z:
                    ship.put(a, CROWN - 1, c, TIMBER, axis="x")
            ship.put(x, GUNS + 3, z, "lamp", hanging="true")
            ship.set(x + (4 if x < MID else -4), CROWN, z + 1, PALE_SLAB)      # the step from the crown


def conning_tower(ship):
    """The conning tower, a helmet: armor, open slits between its piers, a round lid, and two lamps under it that show through the slits from
    below at night. The stair comes up to port, and a door leads aft onto the crown between the ship's bell and the log."""
    plan, up = disc(MID, PILOT, 4.5), TOWER + 1
    ring, wall = edge_cells(plan), skin(plan)
    for x, z in plan:
        ship.set(x, TOWER, z, "armour" if (x, z) in wall and z < PILOT - 2 else DECKING if (x, z) in ring else "spruce_planks")
        ship.remove(x, up, z)
        if (x, z) in wall:
            ship.set(x, up, z, "armour")
            if min(abs(x - MID), abs(z - PILOT)) > 1 and max(abs(x - MID), abs(z - PILOT)) < 4 or abs(x - MID) == 4 and abs(z - PILOT) == 2:
                ship.set(x, up + 1, z, "armour")
        if (x, z) in ring:
            ship.set(x, up + 2, z, PALE_TILE, facing=inward(plan, x, z))
    cap(ship, MID, up + 3, PILOT)
    bridge(ship, MID, up, PILOT - 3, telegraph=1, panel=(MID - 1, up, PILOT - 3), chart=(MID + 3, up, PILOT + 1, "west"))
    ship.put(MID + 3, up, PILOT - 1, "seat", facing="west")
    flight(ship, 12, GUNS + 1, PILOT + 3, "north", 4, under="soffit")
    rails(ship, [(13, z) for z in (PILOT + 1, PILOT + 2, PILOT + 3)], up)
    ship.set(MID, up, PILOT + 3, "spruce_stairs", facing="south")
    for x in (MID - 1, MID, MID + 1):
        ship.set(x, up + 3, PILOT + 4, PALE_SLAB)
        if x != MID:
            ship.set(x, up + 1, PILOT + 4, "armour")
    door(ship, MID, CROWN + 1, PILOT + 4, "south", "dark_oak")
    for x in both(13):                                       # high under the lid, clear of the head of whoever reads the log
        ship.put(x, up + 2, PILOT + 2, "lamp", hanging="true")
    ship.put(MID - 1, up + 1, PILOT + 3, "bell", facing="north")
    ship.put(MID + 2, up, PILOT + 3, "lectern", facing="north")
    for z in range(PILOT - 1, PILOT + 3):
        ship.put(MID, up, z, "red_carpet")


def engines(ship, steam):
    """The engines in line on the lower deck, their ducts, four jets under the overhang of the stern (six on steam), and one on each quarter."""
    up = LOWER + 1
    if steam:
        outlets = [o for z in (WELL, WELL + 6, WELL + 12) for o in drive(ship, "steam_engine_medium", MID - 1, up, z)]
        for x, z in ((MID + 6, WELL - 1), (MID + 2, WELL + 5)):
            store(ship, "steam", x, up, z)
        nozzles = (10, 12, 14, 16, 18, 20)
    else:
        outlets = drive(ship, "turbine_engine_large", MID, up, WELL) + drive(ship, "turbine_engine_medium", MID, up, WELL + 9)
        store(ship, "turbine", MID + 2, up, WELL - 1)
        nozzles = (11, 13, 17, 19)
    for x in range(9, 22):                                   # the nozzles stand in brass on a sill
        ship.set(x, up, TRANSOM + 1, "brass" if x - 1 in nozzles or x + 1 in nozzles else "armour")
        ship.set(x, LOWER, TRANSOM + 1, "black" if 9 < x < 21 else "armour")
    # where people walk, which the ducts leave clear as far as they can: the lower deck, the gallery and the engineers' stair
    crew = {(x, y, z) for y in (1, 2) for x in range(5, 26) for z in range(26, 46 if abs(x - MID) < 7 else 44)}
    crew |= {(x, y, z) for y in (5, 6) for x, z in inner(course(GUNS)) if x < 10 or x > 20} | {(19, y, z) for y in range(1, 7) for z in range(36, 43)}
    quarter = TRANSOM - 3
    port = MID - edge(quarter) + 2
    jets = [(x, up, TRANSOM + 1, "south") for x in nozzles] + [(port, up, quarter, "west"), (W - 1 - port, up, quarter, "east")]
    # where no duct may go: through the side except to a jet, through the posts, or through the bottom
    pierced = {(x, up, TRANSOM) for x in range(7, 24)} | {(port + 1, up, quarter), (W - 2 - port, up, quarter)}
    plumb(ship, "steam" if steam else "turbine", outlets, jets, through=("armour", "red", "black", "spruce_planks", "bars"), dear=crew,
          avoid={(x, up, z) for x, z in edge_cells(SIDE)} - pierced | {(x, y, z) for x in both(10) for y in (1, 2) for z in FRAMES}
          | {(x, LOWER, z) for x in range(W) for z in range(L)})


def ways(ship):
    """The companion stair, the engineers' stair, the doors through the shell, the rope ladders and the rails."""
    flight(ship, MID + 1, LOWER + 1, 19, "south", 4, wide=3, under="soffit")
    for x, into in ((5, "east"), (25, "west")):
        doorway(ship, x, SIDE_DOOR, into)
    doorway(ship, MID, AFT, "north")
    doorway(ship, MID, FORE, "south")
    flight(ship, 19, LOWER + 1, 38, "south", 4, under="soffit")
    ship.put(18, GUNS, 41, "spruce_planks")                  # the landing at its head
    for x, d in ((1, 1), (29, -1)):
        ship.remove(x - d, 2, SIDE_DOOR)
        ship.remove(x - d, 3, SIDE_DOOR)
        ship.set(x + d, 2, SIDE_DOOR, "brass")
        ladder(ship, x, 0, WALK, SIDE_DOOR, "west" if d > 0 else "east")
        for z in (SIDE_DOOR - 1, SIDE_DOOR + 1):
            ship.set(x - d, WALK, z, RAIL)
    walk = {(x, z) for x, z in edge_cells(DECK) if z < 20 or 24 < z < 36 or z > 40}
    rails(ship, walk, WALK + 1, RAIL, gaps={(1, SIDE_DOOR), (29, SIDE_DOOR)})
    companion = {(x, z) for x, z in edge_cells(plan_box(13, 17, 18, 22)) if z < 22}
    casing = {(9, z) for z in range(WELL - 1, WELL + 6) if (10, GUNS + 1, WELL) in ship.cells}      # it steps out round the large turbine
    rails(ship, companion | casing | edge_cells(plan_box(10, 20, WELL - 1, 42)) | {(18, 41)}, GUNS + 1, gaps={(18, 42), (19, 42)})


def doorway(ship, x, z, into):
    """A door through the shell in a case two deep, armor outside and timber inside; `into` is the way in. A step stands before it."""
    d, r = DIRECTIONS[into], DIRECTIONS[CW[into]]
    for k in range(3):
        for s in (-1, 0, 1):
            a, c = x + d[0] * k + r[0] * s, z + d[2] * k + r[2] * s
            for y in (GUNS + 1, GUNS + 2):
                if s == 0:
                    ship.remove(a, y, c)
                elif k < 2:
                    ship.set(a, y, c, "armour" if k == 0 else TIMBER)
            if k < 2 or s == 0:
                ship.set(a, GUNS + 3, c, TILE if k == 0 else PLATE, **({"facing": into} if k == 0 else {}))
    door(ship, x, GUNS + 1, z, into, "dark_oak")
    ship.set(x - d[0], WALK + 1, z - d[2], TILE, facing=into)


def uptake(ship, z):
    """A funnel over an engine, and the casing that carries its smoke up to the crown."""
    for y in (7, 8):
        for a, c in edge_cells(plan_box(MID - 1, MID + 1, z - 1, z + 1)):
            if (a, y, c) not in ship.cells:
                ship.put(a, y, c, "black")
        ship.remove(MID, y, z)
    funnel(ship, MID, CROWN + 1, CROWN + 8, z, collar="brass")
    ship.remove(MID, CROWN, z)


def skylight(ship):
    """The skylight along the crown over the turbines, glass between black ribs with a lamp in every bay, and the engine room's two ventilators."""
    for z in range(WELL + 1, WELL + 14):
        rib = (z - WELL - 1) % 3 == 0
        for x in (MID - 1, MID, MID + 1):
            ship.set(x, CROWN + 1, z, "black" if rib else "glass")
            if not rib:
                ship.remove(x, CROWN, z)
        if (z - WELL - 1) % 3 == 1:
            ship.put(MID, CROWN, z, "lamp", hanging="true")
    for x in both(12):
        for y in (CROWN + 1, CROWN + 2, CROWN + 3):
            ship.put(x, y, WELL + 14, "smokestack")


# ---- aboard ----------------------------------------------------------------------------------------------------------------

def timbers(ship):
    """The gun deck's frames: a beam from side to side of the shell, higher over the engines, on posts at the well's corners and its middle and,
    at the fore end, beside the companion. The three round the well carry a pair of lamps each, and the after two stand on posts below."""
    for z in FRAMES:
        fore = z == FRAMES[0]
        for x in range(4, 27):
            y = GUNS + 3 if fore or not 10 < x < 20 else GUNS + 4
            if (x, y, z) not in ship.cells:
                ship.put(x, y, z, TIMBER, axis="x")
        for x in both(13 if fore else 10):
            for y in (*(range(1, 4) if z > WELL else ()), *range(GUNS + 1, GUNS + 4)):
                if ship.at(x, y, z) in (None, "skydock:timber_railing"):
                    ship.set(x, y, z, TIMBER)
        if not fore:
            for x in both(12):
                ship.put(x, GUNS + 3, z, "lamp", hanging="true")


def magazine(ship):
    """The magazine under the foredeck: powder and shot in barrels along both sides, the two stabilizers, and a ladder up to the hatch."""
    for x in both(13):
        ship.put(x, 1, 10, "stabiliser", facing="north")
    for z in (11, 12, 13, 14):
        x = min(a for a, c in ROOM if c == z)
        for a in both(x):
            ship.put(a, 1, z, "barrel", facing="up")
            if not z % 2:
                ship.put(a, 2, z, "barrel", facing="south")
            elif z == 11:
                ship.put(a, 2, z, "hull_lantern")
    ship.put(MID, 3, 13, "lamp", hanging="true")
    ladder(ship, MID, 1, WALK, 8, "south")
    for x, z in edge_cells(plan_box(14, 16, 7, 9)):
        ship.set(x, WALK + 1, z, SLATE)


def quarters(ship):
    """The port side of the crew's deck: the captain's cabin, paneled in dark oak, with his bunk, desk and sea chest, and aft of it the
    berths, three pairs of bunks one over the other with a locker for each man between them."""
    for y in (1, 2, 3):
        for x, z in [(11, z) for z in range(16, 21)] + [(x, 20) for x in range(5, 11)] + [(11, 23), (11, 24)]:
            if (x, y, z) not in ship.cells:
                ship.put(x, y, z, TIMBER if x == 11 and z in (20, 23) else "dark_oak_planks")
    door(ship, 11, 1, 18, "west", "dark_oak")
    bunk(ship, 6, 1, 19, "west", "red")
    ship.put(7, 1, 16, "chest", facing="south")
    for x in (8, 9):
        ship.put(x, 1, 16, "dark_oak_slab", type="top")
    ship.put(8, 2, 16, "candle", candles=3, lit="true")
    ship.put(9, 1, 17, "seat", facing="north")
    for y in (1, 2):
        ship.put(10, y, 16, "bookshelf")
        ship.put(10, y, 19, "barrel", facing="north")
    ship.put(8, 3, 18, "lamp", hanging="true")
    for x, z in plan_box(7, 10, 18, 19) - {(10, 19)}:
        ship.put(x, 1, z, "red_carpet")
    for x in (5, 7, 9):
        for y in (1, 2):
            bunk(ship, x, y, 23, "south", "gray")
            ship.put(x + 1, y, 23, "barrel", facing="north")
        ship.put(x + 1, 3, 23, "candle", candles=2, lit="true")
    ship.put(8, 3, 21, "lamp", hanging="true")


def mess(ship):
    """The foot of the companion stair, and to starboard of it the galley along the bulkhead, the crew's table, and a planter against the
    ship's side under two lamps, a composter and a barrel at its end. Windows in the after bulkhead look on the engines."""
    for x in (17, 21):
        ship.put(x, 1, 16, "barrel", facing="south")
    for x, what in ((18, "smoker"), (19, "furnace"), (20, "crafting_table"), (22, "hay")):
        ship.put(x, 1, 16, what, **({"facing": "south"} if what in ("smoker", "furnace") else {}))
    ship.put(17, 2, 16, "barrel", facing="south")
    for x in (18, 19, 20, 21):
        ship.put(x, 3, 16, "spruce_slab", type="bottom")
    for z in range(19, 23):
        ship.put(20, 1, z, "dark_oak_slab", type="top")
        ship.put(19, 1, z, "spruce_stairs", facing="west")
        ship.put(21, 1, z, "spruce_stairs", facing="east")
    ship.put(20, 2, 20, "candle", candles=3, lit="true")
    garden(ship, {(25, z) for z in range(19, 25)}, 1, rim="spruce_trapdoor", blooms=[(25, 24, "cornflower")])
    ship.put(24, 1, 18, "composter")
    ship.put(24, 1, 17, "barrel", facing="west")
    for x, z in ((20, 18), (24, 20), (24, 23), (12, 21)):
        ship.put(x, 3, z, "lamp", hanging="true")
    for y in (1, 2):
        for x in (12, 13):
            ship.put(x, y, 16, "bookshelf")
    for x in (14, 15, 16):
        ship.put(x, 1, 22, "barrel", facing="south")
    for x, z in [(MID, 16), (MID, 17), *((x, 18) for x in (13, 14, 15)), *((13, z) for z in range(19, 25)), (14, 24), (MID, 24)]:
        ship.put(x, 1, z, "red_carpet")
    for x in (14, 16, 20, 24):
        for y in (1, 2, 3):
            ship.set(x, y, MESS, TIMBER)
    for x in (12, 13, 17, 18, 19, 21, 22, 23):
        ship.set(x, 2, MESS, "glass")


def engine_room(ship):
    """The workshop along the port side of the engines, and the hold to starboard; aft of each, two bays framed in timber and left clear for
    the crew's own chests, and behind the engineers' stair the chief's desk."""
    for z, tool in ((28, "blast_furnace"), (29, "furnace"), (30, "crafting_table"), (31, "smithing_table"), (32, "anvil"), (33, "grindstone")):
        ship.put(5, 1, z, tool, **({} if tool.endswith("_table") else {"facing": "east"}))
    for z in range(28, 35):
        for y in (1, 2):
            ship.put(25, y, z, "barrel", facing="west")
    for x in both(5):
        for z in range(35, 42):
            ship.put(x, 3, z, TIMBER, axis="z")
            if z % 3 == 2:
                for y in (1, 2):
                    ship.put(x, y, z, TIMBER)
    for x in both(7):
        for z in (30, 39):
            ship.put(x, 3, z, "lamp", hanging="true")
    for x, z in ((8, 43), (MID, 44), (22, 43)):
        ship.put(x, 3, z, "lamp", hanging="true")
    for x in (20, 21):
        ship.put(x, 1, 45, "dark_oak_slab", type="top")
    ship.put(22, 1, 45, "barrel", facing="north")
    ship.put(21, 1, 44, "spruce_stairs", facing="north")
    ship.put(20, 2, 45, "candle", candles=2, lit="true")


def gun_deck(ship):
    """Forward, on both sides of the door to the foredeck, the ready racks, with the gunner's bench to port and the loom for his cartridge bags
    to starboard. Aft, on both sides of the door to the after deck, the officers' table in the corner of a settle, and the sick bay behind
    a white screen."""
    up = GUNS + 1
    for x in (11, 12, 13):
        for a in both(x):
            ship.put(a, up, 14, "barrel", facing="south")
            if x > 11:
                ship.put(a, up + 1, 14, "barrel", facing="south")
    ship.put(10, up, 16, "fletching_table")
    ship.put(9, up, 17, "grindstone", facing="east")
    ship.put(20, up, 16, "loom", facing="south")
    ship.put(21, up, 17, "barrel", facing="west")
    ship.put(MID, up + 2, 16, "lamp", hanging="true")
    for x in (12, 13):
        ship.put(x, up, 46, "spruce_stairs", facing="south")
        ship.put(x, up, 45, "dark_oak_slab", type="top")
    ship.put(11, up, 45, "spruce_stairs", facing="west")
    ship.put(12, up + 1, 45, "candle", candles=3, lit="true")
    for y in (up, up + 1):
        ship.put(10, y, 44, "bookshelf")
    bunk(ship, 18, up, 45, "east", "white")
    ship.put(18, up, 46, "barrel", facing="north")
    ship.put(18, up + 1, 46, "brewing_stand", has_bottle_0="true", has_bottle_2="true")
    ship.put(20, up, 44, "smooth_quartz")
    ship.put(20, up + 1, 44, "candle", candles=2, lit="true")
    for z in (44, 45, 46):
        for y in (up, up + 1, up + 2):
            if (17, y, z) not in ship.cells:
                ship.put(17, y, z, "white_stained_glass_pane")
    for x in both(12):
        ship.put(x, up + 2, 44, "lamp", hanging="true")


def on_deck(ship):
    """The signal mast, the searchlights and ventilators on the barbettes, the clamps with their cables, the ensign over the after door with a
    seat on each side below it, and the lights."""
    ship.set(MID, 13, PILOT, "black")
    for y in range(14, 18):
        ship.set(MID, y, PILOT, RAIL)
    for x in (13, 14, 16, 17):
        ship.set(x, 15, PILOT, RAIL)
    ship.put(MID, 18, PILOT, "pennant")
    for x in both(13):
        ship.put(x, 16, PILOT, "flag")
        for y in (13, 14):
            ship.put(x, y, PILOT, "chain")
    ship.put(MID, 3, 3, "figurehead", design="dragon", replace=True)
    for x in both(DRUM):
        ship.put(x, 10, DRUMS[0], "searchlight", facing="north")
        ship.put(x, 10, DRUMS[1], "smokestack")
    for x in both(13):
        ship.put(x, WALK + 1, 10, "clamp")
        for z in (8, 9):
            ship.put(x, WALK + 1, z, "chain", axis="z")
    ship.put(MID, WALK, 52, "nameplate", replace=True)
    for y in (8, 9, 10, 11):
        ship.put(MID, y, 46, RAIL)
    ship.put(MID, 12, 46, "flag", facing="east")
    for z in (20, 40):
        ship.set(0, WALK, z, "red_light")
        ship.set(W - 1, WALK, z, "green_light")
    for z in (26, 33, 40):
        for x in both(11):
            ship.put(x, CROWN + 1, z, "hull_lantern")
    for x in both(11):
        ship.put(x, CROWN, PILOT - 3, "hull_lantern")
    for x, z in ((13, FORE - 1), (4, SIDE_DOOR - 2), (4, SIDE_DOOR + 2)):
        for a in both(x):
            ship.put(a, WALK + 1, z, "hull_lantern")
    for x in both(13):
        ship.put(x, WALK + 1, AFT + 1, "dark_oak_stairs", facing="north")
        ship.put(x, GUNS + 2, AFT, "hull_lantern")
