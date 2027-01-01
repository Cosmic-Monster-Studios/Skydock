"""The Prospector: a flying mine. She settles on her skids over an ore field, drops her ramps and goes to work.

A squat barge hung between four fat gas drums, one at each corner, striped yellow and black under domes of copper, with a bulldozer blade across her
bow. A slatted hood slopes up from the blade to the driver's cab, all glass. Amidships a lattice derrick stands over a round moon pool with the great
steel drill drawn up in it; a crane reaches out to port, a conveyor climbs to starboard, and aft stands the smelter, with two stacks and a black
sawtooth roof whose glass faces astern. Bright yellow is the color of her panels, yellow and black plating of the frames round them, and warning
stripes mark the edges that move or bite.

Decks, from the ground up (feet stand one higher than the floor's number):
  2, the hold     from the bow: bunkroom, ore hall round the moon pool, engine room; ramps down to port and astern, the garden house to starboard,
                  and a stair and a rope ladder from the ore hall up to the deck
  7, the deck     canteen under the hood, then the working deck round the derrick, with the crane, the conveyor and four pads for cargo pods
  9, the mill     the smelter, over the engine, with a balcony astern
  12, the cab     helm, chart table and instruments, a catwalk with a searchlight either side
Steam goes down from the engine to pipes under the hull (1): to a lift jet beneath each drum and to the two jets in the stern. Brass gas mains run
through the garden from drum to drum and across the hold to the engine."""
from shipkit import *

MID = 13                                          # the middle column: hull, drums, house, derrick and smelter are alike on both sides of it
BELLY, HOLD, DECK, MILL, CAB = 1, 2, 7, 9, 12     # the steam pipes under the hull, then the floors
FORE, AFT = 12, 26                                # the two bulkheads: under the fore house's after wall, and under the front of the smelter
WELL = 19                                         # the middle row of the moon pool, of the derrick over it and of the port ramp
DRUMS = (8, 30)                                   # the middle rows of the lift drums, fore and aft
STACK = 30                                        # the middle row of the stacks
STERN = 36                                        # the transom
COPPER = "waxed_cut_copper"
LATTICE = "waxed_copper_trapdoor"                 # stood open: a panel of crossed copper bars
PANEL = "yellow_concrete"                         # the bright faces; plating, yellow and black, frames them
TIMBER = "stripped_dark_oak_log"                  # the posts and beams of the canteen, the bunkroom and the garden wall
GLOW = "orange_stained_glass_pane"
AMBER = "jack_o_lantern"                          # the great lamps and the fire: a pumpkin ribbed like a lens, its carved face always covered


def build(steam=False):
    ship = Ship("prospector", "brig", (27, 24, 38))
    rooms = drums(ship)
    hull(ship)
    blade(ship)
    forehouse(ship)
    smelter(ship)
    skids(ship)
    mirror(ship)
    rooms += [{(2 * MID - x, y, z) for x, y, z in room} for room in rooms]
    stacks(ship)
    decks(ship)
    moon_pool(ship)
    derrick(ship)
    drill(ship)
    ramps(ship)
    drive_train(ship)
    stairs(ship)
    crane(ship)
    conveyor(ship)
    garden_house(ship)
    gas_main(ship)
    cab(ship)
    canteen(ship)
    bunkroom(ship)
    ore_hall(ship)
    engine_room(ship)
    furnaces(ship)
    working_deck(ship)
    trim(ship)
    gas(ship, rooms, 1.4)
    light(ship)
    return finish(ship)


def hazard(u, y):
    """Warning stripes, two cells wide and slanting, for the broad edges that move or bite; u runs along the edge."""
    return "yellow_concrete" if (u + y) % 4 < 2 else "black_concrete"


def dashes(k):
    """A single line of warning stripes, cell about, for frames and rims; k counts the cells along it."""
    return "yellow_concrete" if k % 2 else "black_concrete"


def disc(r):
    """The cells of a round plan, r from its middle to its edge, as steps from the middle."""
    n = int(r)
    return {(a, b) for a in range(-n, n + 1) for b in range(-n, n + 1) if math.hypot(a, b) <= r}


def inward(a, b):
    """The way to the middle from a cell on the edge of a round or square plan."""
    return ("east" if a < 0 else "west") if abs(a) > abs(b) else "south" if b < 0 else "north"


def turn(a, b, parts):
    """Which of so many equal parts of a circle a cell lies in, seen from the middle."""
    return round(math.atan2(b, a) / (2 * math.pi) * parts) % parts


def framed(ship, x, y, z, post, along):
    """A cell of the canteen's walls: bright panels between timber posts, under a beam that runs `along` the wall."""
    if post or y == CAB - 1:
        ship.set(x, y, z, TIMBER, axis="y" if post else along)
    else:
        ship.set(x, y, z, PANEL)


def in_drum(x, z):
    """Whether a column of the ship stands inside a lift drum."""
    return any(math.hypot(min(x, 2 * MID - x) - 3, z - cz) <= 3.5 for cz in DRUMS)


def in_well(x, z):
    """Whether a column is open to the moon pool."""
    return math.hypot(x - MID, z - WELL) <= 3.5


# ---- the outside: what is alike on both sides, drawn to port ---------------------------------------------------------------

def drums(ship):
    """The lift: a fat gas drum at each corner, yellow over a dark foot, with three black hoops, the middle one running on from the hull's wale, a
    copper dome and a valve on top. The fore drums are lined with wood where they bulge into the bunkroom."""
    rooms = []
    wide, middle, small = disc(3.5), disc(2.5), disc(1.5)
    for cz in DRUMS:
        def put(plan, y, name, **props):
            for a, b in sorted(plan):
                ship.set(3 + a, y, cz + b, name, **props)
        for a, b in sorted(middle):
            if (a, b) in small or a == 2:
                ship.set(3 + a, HOLD, cz + b, "deepslate_tiles")
            else:
                ship.set(3 + a, HOLD, cz + b, "deepslate_tile_stairs", facing=inward(a, b), half="top")
        for a, b in sorted(wide - middle):
            x, z = 3 + a, cz + b
            for y in range(3, 11):
                hold = x > 4 and y < DECK                                          # the part that bulges into the hold
                if (a, b) != (3, 0) or y <= DECK + 1:                              # above the deck a house wall stands against the drum there
                    ship.set(x, y, z, "spruce_planks" if hold and cz < WELL else "deepslate_tiles" if y == 3 else
                             ("black_concrete" if hold else "black") if y in (4, DECK, 10) else PANEL)
        put(wide - middle, 11, COPPER)
        put(wide - middle, 12, COPPER + "_slab")
        put(middle - small, 12, COPPER)
        put(middle - small, 13, COPPER + "_slab")
        put(small, 13, COPPER)
        ship.set(3, 14, cz, "black")
        rooms.append({(3 + a, y, cz + b) for a, b in middle for y in range(3, 12)} | {(3 + a, 12, cz + b) for a, b in small})
    return rooms


def hull(ship):
    """The hull: a flat-bottomed barge between the drums, yellow over a black bottom with a black wale, its dark chin raked back behind the blade."""
    def inside(x, y, z):
        u = abs(x - MID - .5)
        return 2 <= y <= 10 and u <= 8.5 - max(0, 3 - y) and 3 + .75 * max(0, 7 - y) <= z <= 37 - max(0, 3 - y) and u + z <= 44.6

    def paint(x, y, z):
        if in_drum(x, z) and (y > HOLD or not 5 <= x <= 21):       # the floor runs on under the bulge of a drum
            return None
        if y == DECK and x in (5, 21) and FORE < z < AFT:          # the wale runs on here as the ledge outside
            return "deepslate"
        if y == DECK or x in (5, 21) and z in (4, FORE, 16, 22, AFT, STERN):
            return "black"
        if y > HOLD and x in (5, 21) and in_drum(x - 1 if x == 5 else x + 1, z):   # behind a drum, seen from the rooms only
            return "spruce_planks" if z < WELL else PANEL
        return "deepslate" if y == HOLD or z < 7 and 5 < x < 21 else "yellow"
    form(ship, inside, (5, HOLD, 3), (21, DECK, STERN), paint, about=MID + .5)
    # the open side between the drums: a ledge on knees, and two lit windows with a sill
    for z in range(12, 27):
        ship.set(4, DECK, z, "deepslate_tile_slab", type="top")
    for z in (12, 16, 22, 26):
        ship.set(4, 6, z, "deepslate_tile_stairs", facing="east", half="top")
    for z in (13, 14, 15, 23, 24, 25):
        ship.set(4, 3, z, "deepslate_tile_stairs", facing="east", half="top")
        for y in (4, 5):
            ship.set(5, y, z, GLOW)
    # the transom: a window either side, and the nozzle of a jet standing out in copper from its black casing
    for y in (4, 5):
        for x in (6, 7, 19, 20):
            ship.set(x, y, STERN, GLOW)
    for x in (9, 17):
        for a in (-1, 0, 1):
            for b in (-1, 0, 1):
                ship.set(x + a, 4 + b, STERN, "black")
                if a and b:
                    ship.set(x + a, 4 + b, STERN + 1, COPPER + "_stairs", facing="east" if a < 0 else "west", half="bottom" if b > 0 else "top")
                elif a or b:
                    ship.set(x + a, 4 + b, STERN + 1, COPPER)


def blade(ship):
    """The bulldozer blade: a hollow-faced moldboard of bright panels between plated ribs, its ends turned forward, with a toothed edge, striped end
    plates, a work lamp in each wing and the arms that push it."""
    for y, z in {1: 1, 2: 2, 3: 3, 4: 3, 5: 2, 6: 1}.items():
        for x in range(3, MID + 1):
            ship.set(x, y, z - (x < 6), "polished_andesite" if y == 1 else "yellow" if y == 6 or x in (6, 10) else PANEL)
        ship.set(5, y, z, "polished_andesite" if y == 1 else "yellow")
        for z in range(4):
            ship.set(2, y, z, hazard(z, y))
    for x in (7, 9, 11, 13):
        ship.set(x, 1, 0, "polished_andesite_stairs", facing="south")
    for x in (5, 8, 13):
        for y, z in ((1, 2), (2, 3), (5, 3), (6, 2)):
            ship.set(x, y, z, "deepslate_tiles")
    for z in (4, 5):
        ship.set(8, 2, z, "deepslate_tiles")
    for x in range(6, MID + 1):
        ship.set(x, 5, 3, "deepslate_tiles")                                   # its back, closed up to the hull's chin
    ship.set(6, 5, 1, "lamp", hanging="true")


def forehouse(ship):
    """The fore house: a hood of black slats and glass sloping up from the bow between two upright yellow cheeks, a hooded headlamp outside each of
    them, walls of bright panels in a timber frame behind, and on top the all-glass cab, with a catwalk either side, three lamps over its windscreen
    and an aerial at each after corner."""
    for x in range(7, MID + 1):
        for k in range(4):
            if k % 2 == 0 and (x > 8 or k == 0):
                ship.set(x, DECK + 1 + k, 3 + k, "deepslate_tile_stairs", facing="south")
            elif k % 2 and x > 8:
                ship.set(x, DECK + 1 + k, 3 + k, "glass")
        for z in range(4, FORE + 1):
            for y in range(DECK + 1, CAB):
                if z < 7 and (x == 7 or x == 8 and y - z > (3 if z == 4 else 4)):
                    ship.set(x, y, z, PANEL if y in (9, 10) else "yellow")
                elif x == 7 and z == FORE:
                    ship.set(x, y, z, "black")
                elif x == 7 and z >= 7:
                    framed(ship, x, y, z, z in (7, 10), "z")
                elif z == FORE:
                    framed(ship, x, y, z, x in (9, 12), "x")
            if z >= 7:
                ship.set(x, CAB, z, "yellow" if x < 9 or z in (7, FORE) else "dark_oak_planks")
            elif x < 9:
                ship.set(x, CAB, z, "deepslate_tile_slab")
    for y in (9, 10):
        ship.set(7, y, 11, "glass_pane")
        for x in (10, 11):
            ship.set(x, y, FORE, "glass_pane")
    for x in (5, 6):
        ship.set(x, DECK + 1, 3, AMBER, facing="south")
        ship.set(x, DECK + 1, 4, "black")
        ship.set(x, DECK + 2, 3, "deepslate_tile_slab")
    for x in range(9, MID + 1):
        for z in range(7, FORE + 1):
            if x == 9 or z in (7, FORE):
                for y in range(CAB + 1, CAB + 4):
                    ship.set(x, y, z, "black" if x == 9 and z in (7, FORE) else "glass")
    for x in range(8, MID + 1):
        for z in range(6, FORE + 2):
            if x == 8 or z in (6, FORE + 1):
                ship.set(x, CAB + 4, z, AMBER + "[facing=south]" if z == 6 and x in (10, 13) else "deepslate_tile_slab")
            else:
                ship.set(x, CAB + 4, z, "yellow" if x == 9 or z in (7, FORE) else "glass")
    for x in (10, 13):
        ship.set(x, CAB + 5, 6, "orange_carpet")                    # over the tops of the lamps
    for y in (CAB + 5, CAB + 6):
        ship.set(9, y, FORE, "bars")


def smelter(ship):
    """The smelter house: yellow walls between black posts, orange windows, a balcony astern, and the sawtooth roof: three black teeth with copper
    ridges, each climbing aft and dropping sheer in glass."""
    for x in range(7, MID + 1):
        for z in range(AFT, STERN):
            if x == 7 or z in (AFT, STERN - 1):
                post = x in (7, 10) and z in (AFT, STERN - 1) or z in (29, 32)
                frame = "deepslate_tiles" if x == 7 and AFT < z < 34 else "black"          # plain where the drum hides it
                for y in range(DECK + 1, 14):
                    ship.set(x, y, z, "deepslate_tiles" if y == DECK + 1 and z < STERN - 1 else frame if post or y == 13 else GLOW if y in (11, 12)
                             else PANEL)
            else:
                ship.set(x, MILL, z, "dark_oak_planks")
    for x in range(6, MID + 1):
        ship.set(x, 14, AFT, "deepslate_tile_slab")
        for z in (29, 32, 35):
            ship.set(x, 16, z, COPPER + "_slab")
            for y in (14, 15):
                ship.set(x, y, z - 16 + y, "deepslate_tile_stairs", facing="south")
                if x > 6:
                    ship.set(x, y, z, "black" if x in (7, MID) else GLOW)
            if x == 7:
                ship.set(x, 14, z - 1, "black")
    # what closes the hull up to the walls: the end of the deck, with two barrels in the lee of the drum, and a sloping skirt abaft them
    for z in range(AFT, STERN):
        if z <= AFT + 1:
            ship.set(6, DECK, z, "dark_oak_planks")
        elif (6, DECK + 1, z) not in ship.cells:
            ship.set(6, DECK + 1, z, "deepslate_tile_stairs", facing="east")
    for y in (DECK + 1, DECK + 2):
        ship.set(6, y, AFT + 1, "barrel", facing="north")
    for x in range(9, MID + 1):
        ship.set(x, MILL, STERN, "dark_oak_planks")
        ship.set(x, MILL, STERN + 1, "deepslate_tile_slab", type="top")
        ship.set(x, MILL + 1, STERN + 1, "dark_fence")
    ship.set(9, MILL + 1, STERN, "dark_fence")
    ship.set(9, MILL + 2, STERN + 1, "lamp")
    for x in (9, 11):
        ship.set(x, MILL - 1, STERN, "deepslate_tile_stairs", facing="north", half="top")


def skids(ship):
    """The landing skids: three feet each side, on black legs."""
    for foot in (10, 18, 27):
        for z in (foot, foot + 1):
            ship.set(7, 0, z, "skid")
            ship.set(7, BELLY, z, "deepslate_tiles")


def stacks(ship):
    """The two stacks, black with a copper band and a flared lip: the engine smokes from the starboard one, and the port one is open right down to
    the great furnace, whose fire lights its throat."""
    for x in (9, 17):
        for y in range(MILL, 21):
            for a in range(-2, 3):
                for b in range(-2, 3):
                    ring = max(abs(a), abs(b))
                    if ring == 1:
                        ship.set(x + a, y, STACK + b, COPPER if y == 18 else "deepslate_tiles")
                    elif ring == 2 and y == 20 and abs(a) + abs(b) < 4:
                        side = ("east" if a < 0 else "west") if abs(a) == 2 else "south" if b < 0 else "north"
                        ship.set(x + a, y, STACK + b, "deepslate_tile_stairs", facing=side, half="top")
            ship.remove(x, y, STACK)


# ---- the mine --------------------------------------------------------------------------------------------------------------

def decks(ship):
    """The working deck, dark planks from the hood to the smelter, with four yellow pads to port for cargo pods."""
    for z in range(4, AFT):
        for x in range(6, 21):
            if not in_drum(x, z) and not in_well(x, z) and (x, DECK, z) not in ship.cells:
                ship.put(x, DECK, z, "yellow_concrete" if x == 7 and z in (17, 19, 21, 23) else "dark_oak_planks")


def moon_pool(ship):
    """The moon pool: a round well through both decks, railed square from leg to leg of the derrick on each, its lip and posts striped in the hold."""
    for a in range(-4, 5):
        for b in range(-4, 5):
            x, z = MID + a, WELL + b
            if in_well(x, z):
                ship.remove(x, HOLD, z)
            elif math.hypot(a, b) <= 4.6:
                ship.set(x, HOLD, z, dashes(turn(a, b, 24)))
                ship.set(x, DECK, z, "deepslate_tiles")
            if max(abs(a), abs(b)) == 4:
                for y in (HOLD + 1, DECK + 1):
                    ship.set(x, y, z, "dark_fence")
                if abs(a) == abs(b):
                    for y in range(HOLD + 1, DECK):
                        ship.set(x, y, z, hazard(y, 1))


def derrick(ship):
    """The derrick: four yellow legs drawing in at each black girt, copper lattice between them, and an open crown where the chain runs over its
    sheave, with a beacon on top."""
    for half, y0 in ((4, 8), (3, 12), (2, 16)):
        for y in range(y0, y0 + 4):
            for a in range(-half, half + 1):
                for b in range(-half, half + 1):
                    p = (MID + a, y, WELL + b)
                    along, up = b if abs(a) == half else a, y - y0
                    if max(abs(a), abs(b)) < half:
                        if up == 3 and half > 2 and abs(a) == abs(b) == half - 1:
                            ship.set(*p, "deepslate_tiles")                    # the feet of the legs above
                    elif abs(a) == abs(b):
                        ship.set(*p, "yellow")
                    elif up == 3:
                        ship.set(*p, "black")
                    elif half == 4:
                        if abs(along) == 3 and up == 2:
                            leg = ("south" if b > 0 else "north") if abs(a) == half else "east" if a > 0 else "west"
                            ship.set(*p, "deepslate_tile_stairs", facing=leg, half="top")
                    else:
                        ship.set(*p, LATTICE, facing=inward(a, b), open="true")
    for a in (-1, 0, 1):
        for b in (-1, 0, 1):
            if a or b:
                ship.set(MID + a, 19, WELL + b, "deepslate_tiles")
            if a and b:
                for y in (20, 21):
                    ship.set(MID + a, y, WELL + b, "dark_fence")
            ship.set(MID + a, 22, WELL + b, "black" if abs(a) + abs(b) < 2 else "yellow")
    ship.set(MID, 21, WELL, "waxed_chiseled_copper")
    ship.set(MID, 23, WELL, AMBER, facing="south")
    ship.set(MID, 23, WELL + 1, LATTICE, facing="south", open="true")          # a grille over the beacon's face


def drill(ship):
    """The great drill, drawn up into the pool: a steel screw winding round a dark core, two blocks to the turn, and narrowing to its point. It hangs
    from the crown by its stem, a striped block and chains."""
    for a, b in disc(3):
        quarter = int(math.atan2(b, a) / (2 * math.pi) % 1 * 4)
        for step in range(2 * BELLY, 17):                                      # half blocks up; each quarter of a turn lies one higher than the last
            if step % 4 == quarter and math.hypot(a, b) <= min(2.9, .28 + .21 * step):
                ship.set(MID + a, step // 2, WELL + b, "smooth_stone_slab", type="top" if step % 2 else "bottom")
    for y in range(BELLY, 15):
        for a, b in disc(1 if 3 < y < 9 else 0):
            ship.set(MID + a, y, WELL + b, "polished_deepslate")
    ship.set(MID, 15, WELL, "black_concrete")
    ship.set(MID, 16, WELL, "yellow_concrete")
    for y in range(17, 21):
        ship.set(MID, y, WELL, "chain")


# ---- ways aboard, drive, stairs ----------------------------------------------------------------------------------------------

def ramps(ship):
    """The two ways aboard, one in the port side opposite the moon pool and one in the stern: a striped door with a boarding ramp in its sill and a
    rope ladder beside it, for the dock."""
    for u in range(-2, 3):
        for y in range(HOLD, 7):
            for at in ((5, y, WELL + u), (MID + u, y, STERN)):
                if abs(u) == 2 or y in (HOLD, 6):
                    ship.set(*at, dashes(u + y))
                else:
                    ship.remove(*at)
    ship.set(5, HOLD, WELL, "ramp", facing="west")
    ship.set(MID, HOLD, STERN, "ramp", facing="south")
    ladder(ship, 4, 0, HOLD, WELL + 1, "west")
    ladder(ship, MID - 1, 0, HOLD, STERN + 1, "south")


def drive_train(ship):
    """The engine in the after hold, the pipes under the hull and the jets: one beneath each drum and two in the transom."""
    drive(ship, "steam_engine_medium", 16, HOLD + 1, 28)
    pipes = {(13, HOLD, 31), (13, BELLY, 31)} | {(x, BELLY, z) for z in DRUMS for x in range(4, 23)}
    for x in (9, 17):
        pipes |= {(x, BELLY, z) for z in range(8 if x == 9 else 30, 36)} | {(x, y, 35) for y in range(BELLY, 5)}
        jet(ship, "steam", x, 4, STERN, "south", replace=True)
    duct(ship, "steam", sorted(pipes), replace=True)
    for x in (3, 23):
        for z in DRUMS:
            jet(ship, "steam", x, BELLY, z, "down")


def stairs(ship):
    """The stairs: out of the ore hall through a hatch in the deck, beside the fore house; inside that house from the canteen up to the cab; and the
    steps into the smelter, with a rope ladder up to them from the hold, by the engine room's door."""
    flight(ship, 17, HOLD + 1, FORE + 1, "west", 5, "dark_oak_stairs", under="soffit")
    for x in range(14, 17):
        ship.set(x, DECK + 1, FORE + 1, "dark_oak_trapdoor", facing="north", open="true")          # the hatch's coaming
    ship.set(17, DECK + 1, FORE + 1, "dark_fence")
    flight(ship, 9, DECK + 1, FORE - 1, "east", 5, "dark_oak_stairs", under="soffit")
    for x in range(10, 13):
        ship.set(x, CAB + 1, FORE - 2, "dark_fence")
    for x in range(12, 15):
        ship.set(x, DECK + 1, AFT - 1, "deepslate_tile_stairs", facing="south")
        ship.set(x, MILL, AFT, "deepslate_tile_stairs", facing="south")
        for y in range(MILL + 1, 13):
            ship.remove(x, y, AFT)
    ladder(ship, 11, HOLD + 1, DECK, AFT - 1, "north")


# ---- deck machinery ----------------------------------------------------------------------------------------------------------

def crane(ship):
    """The crane to port: a mast at the deck's edge, a striped jib with a copper lattice along its back and a lamp at its tip, a counterweight
    inboard, a winch at its foot, and a round copper tub of ore on its chain."""
    z, jib = 14, 17
    for y in range(DECK + 1, jib):
        ship.set(6, y, z, "black" if y in (DECK + 1, jib - 1) else "yellow")
    for x in range(10):
        ship.set(x, jib, z, hazard(x, jib))
        if x not in (0, 6, 9):
            ship.set(x, jib + 1, z, LATTICE, facing="north", open="true")
    ship.set(6, jib + 1, z, "black")
    ship.set(6, jib + 2, z, "dark_fence")
    for x in (8, 9):
        ship.set(x, jib - 1, z, "black")
    for y in range(7, jib):
        ship.set(1, y, z, "chain")
    for a, b in sorted(disc(1.5)):
        middle, corner = not (a or b), a and b
        ship.set(1 + a, 5, z + b, "raw_iron_block" if middle else COPPER)
        ship.set(1 + a, 4, z + b, "black" if middle else "deepslate_tile_slab" if corner else "deepslate_tile_stairs",
                 **({} if middle else {"type": "top"} if corner else {"facing": inward(a, b), "half": "top"}))
    ship.set(1, 6, z, "raw_copper_block")
    ship.put(0, jib - 1, z, "lamp", hanging="true")
    ship.put(7, DECK + 1, z, "grindstone", facing="east")


def conveyor(ship):
    """The conveyor: a belt of black steps with ore on it behind a dark side board, climbing along the starboard edge of the deck to the smelter's
    striped hopper, heaped full."""
    for k, z in enumerate(range(13, 23)):
        y = DECK + 1 + k // 2
        if k % 2:
            ship.set(20, y, z, "deepslate_tiles")
            ship.set(20, y + 1, z, "raw_copper_block" if k % 4 == 3 else "raw_iron_block")
        else:
            ship.set(20, y, z, "deepslate_tile_slab", type="bottom")
            if k:
                ship.set(20, y - 1, z, "deepslate_tile_slab", type="top")
        if k > 1:
            ship.set(21, y, z, "dark_oak_trapdoor", facing="east", open="true")
    for z in (17, 21):
        for y in range(DECK + 1, DECK + (z - 13) // 2):
            ship.set(20, y, z, "dark_fence")
    for a in (-1, 0, 1):
        for b in (-1, 0, 1):
            if a or b:
                ship.set(20 + a, 12, 24 + b, dashes(a + b))
                ship.set(20 + a, 11, 24 + b, "deepslate_tile_stairs", facing=inward(a, b), half="top")
    ship.set(20, 11, 24, "raw_iron_block")
    ship.set(20, 12, 24, "raw_copper_block")
    for x, z in ((20, 24), (19, 24), (19, 25), (18, 25)):
        ship.set(x, 10, z, "black")


def gas_main(ship):
    """The brass gas mains: through the garden from the fore drum to the after one, from the after drums to the engine, and over each dome from its
    valve to the house beside it."""
    for z in DRUMS:
        for x in (4, 5) if z == STACK else (4, 5, 6, 7):
            ship.put(x, 14, z, "conduit")
            ship.put(2 * MID - x, 14, z, "conduit")
    for z in range(12, 27):
        ship.set(22, 6, z, "conduit")
    for x in (*range(7, 13), 19):
        ship.put(x, 6, STACK, "conduit")


# ---- the garden --------------------------------------------------------------------------------------------------------------

def garden_house(ship):
    """The miners' garden: a glasshouse on the starboard side between the drums, its roof climbing in steps between black ribs up to the deck, with a
    wall of windows to the ore hall and the way in amidships."""
    for z in range(12, 27):
        rib = z in (12, 16, 22, 26)
        for x in (22, 23, 24):
            ship.set(x, HOLD, z, "deepslate_tiles")
            for y in range(HOLD + 1, DECK):
                ship.remove(x, y, z)
                if z in (12, 26) and y < 29 - x:
                    ship.set(x, y, z, "glass" if y > 3 else "yellow_terracotta")
        ship.set(25, HOLD, z, "deepslate_tile_stairs", facing="west", half="top")
        ship.set(25, 3, z, "yellow")
        ship.set(25, 4, z, "black" if rib else "glass")
        for x, y in ((25, 5), (24, 6), (23, 7)):
            ship.set(x, y, z, "deepslate_tiles" if rib else "glass")
        ship.set(22, DECK, z, "deepslate_tiles" if rib else "glass")
        for y in range(HOLD + 1, DECK):
            if 18 <= z <= 20 and y < 6:
                ship.remove(21, y, z)
            elif 12 < z < 26:
                post = z in (16, 17, 21, 22)
                ship.set(21, y, z, TIMBER if post else "glass_pane" if y in (4, 5) else "spruce_planks")
    garden(ship, plan_box(24, 24, 13, 25), 3, rim="dark_oak_trapdoor", blooms=((24, 19, "cornflower"), (24, 15, "dandelion"), (24, 23, "poppy")))
    for z, bush in ((13, "flowering_azalea"), (25, "azalea")):
        ship.set(24, 3, z, "moss_block")
        ship.put(24, 4, z, bush)
    for z in (*range(13, 17), *range(22, 26)):
        ship.set(22, BELLY, z, "deepslate_tile_slab", type="top")                # the pans under the two beds in the floor
    garden(ship, plan_box(22, 22, 13, 16) | plan_box(22, 22, 22, 25), HOLD, blooms=((22, 13, "poppy"), (22, 25, "oxeye_daisy")))
    ship.put(22, 3, 17, "composter")
    ship.put(22, 3, 21, "barrel", facing="up")
    for z in (16, 22):
        ship.put(23, 6, z, "lamp", hanging="true")


# ---- the rooms ---------------------------------------------------------------------------------------------------------------

def cab(ship):
    """The driver's cab: the helm behind the front glass, instruments and chart table beside it, and doors to the catwalks and their searchlights."""
    y = CAB + 1
    bridge(ship, MID, y, 8, panel=(11, y, 8), chart=(16, y, 8))
    for x in (15, 16):
        ship.put(x, y, 11, "seat", facing="north")
    for x in (11, 15):
        ship.put(x, y + 2, 10, "lamp", hanging="true")
    for x, out, facing in ((9, -1, "west"), (17, 1, "east")):
        door(ship, x, y, 9, facing, "waxed_copper")
        ship.put(x + out, y, 7, "searchlight", facing="north")
        ship.put(x + out, y, FORE, "dark_fence")
        for z in range(7, FORE + 1):
            ship.put(x + 2 * out, y, z, "conduit" if z == DRUMS[0] else "dark_fence")


def canteen(ship):
    """The canteen under the hood: a long table and its benches; the galley to port with a shelf over it; a settle between bookcases to starboard; the
    pantry under the cab's stairs, a seat in the window beside them, a flower box under the glass, and a door to the deck either side."""
    y = DECK + 1
    for x in (8, 18):
        door(ship, x, y, FORE, "north", "dark_oak")
    for x in range(11, 16):
        ship.put(x, y, 7, "dark_oak_slab", type="top")
        ship.put(x, y, 6, "spruce_stairs", facing="north")
        ship.put(x, y, 8, "spruce_stairs", facing="south")
    ship.put(13, y + 1, 7, "cake", bites=0)
    for x in (11, 15):
        ship.put(x, y + 1, 7, "candle", candles=3)
        ship.put(x, CAB - 1, 7, "lamp", hanging="true")
    for z, what in ((5, "barrel[facing=east]"), (6, "crafting_table"), (7, "smoker[facing=east]"), (8, "barrel[facing=east]"), (9, "composter")):
        ship.put(8, y, z, what)
    for z, what in ((7, "candle[candles=2]"), (8, "flower_pot"), (9, "flower_pot")):
        ship.put(8, y + 2, z, "dark_oak_trapdoor", facing="east", half="top")
        ship.put(8, y + 3, z, what)
    for z in range(5, 10):
        for up in (0, 1):
            if z in (5, 9):
                ship.put(18, y + up, z, "bookshelf")
        if z not in (5, 9):
            ship.put(18, y, z, "spruce_stairs", facing="east")
        if z > 5:
            ship.put(18, y + 2, z, "dark_oak_trapdoor", facing="west", half="bottom")
    for x, up in ((11, 0), (12, 0), (12, 1), (13, 0), (13, 1)):
        ship.put(x, y + up, FORE - 1, "barrel", facing="north")
    for x in (15, 16):
        ship.put(x, y, FORE - 1, "spruce_stairs", facing="south")
    for x in range(9, 18):
        ship.set(x, DECK, 4, "dirt")
        ship.set(x, DECK - 1, 4, "dark_oak_trapdoor", half="top")
    for x, bloom in ((9, "poppy"), (11, "dandelion"), (13, "oxeye_daisy"), (15, "dandelion"), (17, "poppy")):
        ship.put(x, y, 4, bloom)


def bunkroom(ship):
    """The bunkroom in the fore hold, behind a timbered bulkhead with a double door and a window on the drill: four bunks in two tiers with the stove,
    books and lockers between them, a table with a bench under the window, and a rug over the whole floor."""
    y = HOLD + 1
    for x in range(6, 21):
        for up in range(y, DECK):
            post = x in (8, 12, 17, 20) or x > 16 and up == 5
            ship.put(x, up, FORE, TIMBER if post else "glass_pane" if 8 < x < 12 and up in (4, 5) else "spruce_planks")
    for x, hinge in ((18, "left"), (19, "right")):
        door(ship, x, y, FORE, "north", "dark_oak", hinge)
    for x, toward in ((8, "west"), (18, "east")):
        inner, outer = (x + 1, x - 1) if x == 8 else (x - 1, x + 1)
        ship.put(x, y + 1, 7, "dark_oak_slab", type="top")
        ship.put(inner, y + 1, 7, "dark_oak_slab", type="top")
        for up in (y, y + 2):
            bunk(ship, inner, up, 7, toward, "yellow")
        ship.put(outer, y, 7, "barrel", facing="south")
        ship.put(outer, y + 1, 7, "candle", candles=1)
    for x, what in ((10, "chest"), (11, "barrel"), (12, "bookshelf"), (13, "furnace"), (14, "bookshelf"), (15, "barrel"), (16, "chest")):
        ship.put(x, y, 7, what, **({} if what == "bookshelf" else {"facing": "south"}))
    for up in range(y + 1, DECK):
        ship.put(13, up, 7, "smokestack")
    for x in (12, 14):
        ship.put(x, y + 1, 7, "candle", candles=2)
    for x in (9, 10, 11):
        ship.put(x, y, 10, "dark_oak_slab", type="top")
        ship.put(x, y, 11, "spruce_stairs", facing="south")
    ship.put(10, y + 1, 10, "candle", candles=3)
    for x, colour in ((14, "yellow"), (15, "black")):
        ship.put(x, y + 2, 11, f"{colour}_wall_banner", facing="north")
    for x in (9, 17):
        ship.put(x, 6, 9, "lamp", hanging="true")
    for x in range(6, 21):
        for z in (8, 9, 10, 11):
            if (x, y, z) not in ship.cells and not in_drum(x, z):
                rug = "yellow_carpet" if z == 9 and 11 < x < 15 else "black_carpet" if 10 < x < 16 and z < 11 else "brown_carpet"
                ship.put(x, y, z, rug)


def ore_hall(ship):
    """The ore hall round the moon pool: lamps on the rail to light the drill, barrels and chests against the fore bulkhead, ore in heaps to
    starboard, and a track to them from the port ramp along the after side, with the wall behind it clear for more chests."""
    y = HOLD + 1
    for x, up in ((7, 0), (7, 1), (8, 0), (9, 0), (10, 0), (11, 0), (15, 0)):
        ship.put(x, y + up, 13, "barrel", facing="south")
    for x in (12, 13):
        ship.put(x, y, 13, "chest", facing="south")
    ship.put(14, y, 13, "crafting_table")
    for x, up, z, ore in ((20, 0, 13, "cobbled_deepslate_slab"), (20, 0, 14, "raw_iron_block"), (20, 0, 15, "raw_copper_block"),
                          (20, 0, 23, "raw_gold_block"), (20, 0, 24, "raw_iron_block"), (20, 0, 25, "coal_block"), (20, 1, 25, "coal_block"),
                          (19, 0, 25, "cobbled_deepslate_slab")):
        ship.put(x, y + up, z, ore)
    for z in range(18, 24):
        ship.put(7, y, z, "rail", shape="north_south", waterlogged="false")
    for x in range(7, 19):
        ship.put(x, y, 24, "rail", shape="north_east" if x == 7 else "east_west", waterlogged="false")
    ship.put(19, y, 24, "raw_iron_block")
    for x in (7, 19):
        for z in (16, 22):
            ship.put(x, 6, z, "lamp", hanging="true")
    for x in (11, 15):
        for z in (WELL - 4, WELL + 4):
            ship.put(x, y + 1, z, "lamp")


def engine_room(ship):
    """The engine room behind a glass screen: the engine to starboard with its bunker and a coal bin beside it and a painted line behind it; to port a
    workbench, a bay for stores marked out in yellow, with room for more chests, and the engineer's desk; spare rods in the starboard corner; and a
    clear way from the hall to the stern ramp."""
    for x in range(6, 21):
        for y in range(HOLD + 1, DECK + 1):
            if (x in (6, 7, 11, 16, 20) or y > 5) and (x, y, AFT) not in ship.cells:
                ship.put(x, y, AFT, "deepslate_tiles")
            elif x in range(12, 20):
                ship.put(x, y, AFT, "glass_pane")
    y = HOLD + 1
    store(ship, "steam", 12, y, 28, "west")
    for z in (29, 30):
        ship.put(12, y, z, "coal_block")
        ship.put(11, y, z, "dark_oak_trapdoor", facing="west", open="true")
    ship.put(12, y, 31, "dark_oak_trapdoor", facing="south", open="true")
    for x in range(12, 21):
        ship.put(x, y, 32, "yellow_carpet")
    ship.put(6, y, 27, "crafting_table")
    ship.put(6, y, 28, "barrel", facing="east")
    for x in range(6, 10):
        for z in range(28, 33):
            if (x == 9 or z in (28, 32)) and (x, y, z) not in ship.cells:
                ship.put(x, y, z, "yellow_carpet")
    for z in (29, 30):
        ship.put(7, y, z, "chest", facing="east")
    for z in (33, 34):
        ship.put(6, y, z, "dark_oak_slab", type="top")
        ship.put(6, y + 2, z, "panel", facing="east")
    ship.put(6, y + 1, 34, "candle", candles=2)
    ship.put(7, y, 33, "seat", facing="west")
    for z in (33, 34, 35):
        for up in (0, 1):
            ship.put(20, y + up, z, "lightning_rod")
    for x in (9, 13):
        for z in (28, 33):
            ship.put(x, 8, z, "chain")
            ship.put(x, 7, z, "lamp", hanging="true")


def furnaces(ship):
    """The smelter's floor: the great furnace glowing in the foot of the port stack with a blast furnace either side, furnaces in the other, molds
    under a hanging ladle between them, the forge and the ore bin by the door, stores astern, and lamps close behind the glass of the roof."""
    y = MILL + 1
    for z in (STACK - 1, STACK, STACK + 1):
        ship.set(9, y, z, "redstone_block")                         # a bed of red coals, and the flames over it
        ship.set(9, y + 1, z, AMBER, facing="west")
        for up in (y, y + 1):
            ship.set(10, up, z, "bars")
        ship.put(MID, y, z, "deepslate_tile_slab", type="top")
        ship.put(MID, y + 1, z, "light_weighted_pressure_plate" if z == STACK else "heavy_weighted_pressure_plate")
    for z in (STACK - 1, STACK + 1):
        ship.set(16, y, z, "furnace", facing="west")
    for z in (STACK - 2, STACK + 2):
        ship.put(10, y, z, "blast_furnace", facing="east")
    ship.put(MID, 12, STACK, "hopper")
    ship.put(MID, 13, STACK, "chain")
    ship.put(8, y, 27, "smithing_table")
    ship.put(9, y, 27, "anvil", facing="east")
    ship.put(11, y, 27, "grindstone", facing="south")
    for x, up, ore in ((18, 0, "raw_iron_block"), (18, 1, "raw_copper_block"), (17, 0, "raw_copper_block")):
        ship.put(x, y + up, 27, ore)
    for x in (8, 9):
        ship.put(x, y, 34, "barrel", facing="north")
    ship.put(18, y, 34, "chest", facing="north")
    ship.put(17, y, 34, "barrel", facing="north")
    door(ship, MID, y, STERN - 1, "south", "dark_oak")
    for x in (MID - 1, MID + 1):
        ship.set(x, y + 1, STERN - 1, "orange_stained_glass")       # whole beside the door, for a pane would stop short of it
        ship.remove(x, MILL, STERN - 1)                             # and, for the weight of it, a hollow under the wall there
    for x in (11, 15):
        for z in (28, 33):
            ship.put(x, 12, z, "lamp", hanging="true")
            for up in (13, 14):
                if (x, up, z) not in ship.cells:
                    ship.put(x, up, z, "chain")
    for z in (28, 31, 34):
        for x in (12, 14):
            ship.put(x, 14, z, "lamp", hanging="true")


def working_deck(ship):
    """What the crew works and rests with outside: the driller's gauge and lever on the leg of the derrick by the crane, barrels by the steps of the
    smelter, and a bench in the lee of the fore drum."""
    y = DECK + 1
    ship.put(8, y + 1, 15, "lever", face="wall", facing="west", powered="false")
    ship.put(8, y + 2, 15, "panel", facing="west")
    for x in (16, 17):
        ship.put(x, y, AFT - 1, "barrel", facing="up")
    for x in (5, 6):
        ship.put(x, y, FORE - 1, "spruce_stairs", facing="north")


def trim(ship):
    """The finish: rails round the deck with lamps on them, running lights on the valves of the drums, an automaton over the blade, name, bell and
    flag, and a clamp fore and aft."""
    for x in (5, 21):
        for z in range(12, 27):
            if (x, DECK + 1, z) not in ship.cells:
                ship.put(x, DECK + 1, z, "dark_fence")
        for z in (13, 19, 25):
            if (x, DECK + 2, z) not in ship.cells:
                ship.put(x, DECK + 2, z, "lamp")
    for z in DRUMS:
        ship.put(3, 15, z, "red_light", facing="up")
        ship.put(23, 15, z, "green_light", facing="up")
    ship.put(MID, DECK, 2, "figurehead", design="automaton", facing="north")
    ship.put(MID, DECK, STERN + 1, "nameplate", facing="south")
    ship.put(MID, 10, FORE + 1, "bell", facing="south")
    ship.put(MID, 24, WELL, "flag", facing="south")
    ship.put(20, DECK + 1, FORE, "clamp")
    ship.put(6, DECK + 1, AFT - 1, "clamp")
