"""The Dragonfly: a racer built like one, in red and white plating with black lines.

Her head is two great balls of green glass with the cockpit between them: the pilot stands in the middle behind a clear windscreen, and a red
carpet runs from there to an observer's seat in each eye and aft to the cabin. Everything aboard is on one deck. The way aft goes through a narrow
neck, with portholes on both sides and glass overhead. The cabin takes up the front of her thorax: a black and white floor, a way in on each side,
the trophy over the way forward, the lockers under the medals to port and the workbenches under the tools to starboard. The engine fills the back
of the thorax, its controls facing the cabin, and blows aft through a nozzle on each side of the tail. The tail is long and thin, ringed red and
white, and ends in two raked fins with a lamp between them. Four thin glass wings stand straight out from her shoulders, and a strip of glass runs
along her back.

The steam twin has a steam engine and a coal bunker in the same thorax, two vents over the engine and two slim funnels behind them."""
from shipkit import *

CX, MID = 15.5, 15                          # the ship's middle, and its middle column
DECK, FEET, BACK = 2, 3, 8                  # her one floor, which is her belly too; where the crew stands; the glass along her back
EYE = (4, 4, 3)                             # the middle of an eye: so far out from the middle column, its height, its row
NECK, THORAX, ENGINE = 7, 9, 14             # the first row of the neck, of the thorax (the cabin starts one row on) and of the engine
SIDE, END = 22, 28                          # the row of the side jets; the last row
RINGS = {20: (6, False), 21: (6, False), 22: (6, True), 23: (6, True),      # the rising tail: the height of each row's ring,
         24: (7, False), 25: (7, False), 26: (7, True), 27: (7, True)}      # and whether it stands half a block higher
BLACK, BLACK_STAIRS, BLACK_SLAB = "polished_blackstone", "polished_blackstone_stairs", "polished_blackstone_slab"
LENS = "lime_stained_glass"                 # the glass of her eyes

FAMILIES["black line"] = (BLACK, BLACK_STAIRS, BLACK_SLAB)


def build(steam=False):
    id, twin_of = steam_variant("dragonfly", steam)
    ship = Ship(id, "scout", (31, 11, 29), unlock="prize", steam_twin_of=twin_of)
    body = thorax(ship)
    eyes(ship)
    face(ship)
    neck(ship)
    cockpit(ship)
    cabin_fittings(ship)
    rings = tail(ship)
    wings(ship)
    legs(ship)
    engine_room(ship, body, rings, steam)
    finery(ship)
    light(ship)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 30 - x


def side_of(x, port, starboard):
    return port if x < MID else starboard


def livery(x, y, z):
    """The thorax's colors: red, a white band between two black hoops round the cabin, a black line along the engine's sides, glass on the back."""
    if z in (THORAX + 1, ENGINE) or y == 6 and z > ENGINE and abs(x - MID) > 3:
        return "black line"
    if y >= BACK and abs(x - MID) <= 1 and 11 < z < 18:
        return "canopy"
    return "white+" if 10 < z < 14 else "red+"


def thorax(ship):
    """The thorax: broad shoulders, a round belly, and a back that slopes to the neck and the tail."""
    beam = {9: 3.5, 19: 3.5}
    low = curve((9, 2.4), (10, 2), (17.4, 2), (18.4, 3), (19.4, 4), (20, 4.5))
    top = curve((9, 7.2), (10.5, 8.5), (12, 9), (13.9, 9), (14.4, 10), (17.6, 10), (18.4, 9), (20, 8.2))

    def inside(x, y, z):
        middle = (low(z) + top(z)) / 2
        v = abs(y - middle) / (top(z) - middle)
        return 9 <= z <= 20 and v < 1 and (abs(x - CX) / beam.get(math.floor(z), 4.5)) ** 2.6 + v ** 2.6 <= 1
    body = form(ship, inside, (10, 0, 9), (20, 11, 19), livery, about=CX)
    for x in range(13, 18):
        ship.set(x, BACK + 1, ENGINE, BLACK_STAIRS, facing="south")
    for x in both(12):      # closed towards the bow: a locker and a workbench stand right behind these two
        ship.set(x, FEET, THORAX, "mangrove_stairs", facing="south", half="top")
    return body


def eyes(ship):
    """The two eyes: balls of green glass seven across, hollow, with a black floor, a black pad below and a black socket behind."""
    out, up, aft = EYE
    joint = (0, 2, 1)       # holds the topmost glass to the ball; what the observer has before, beside and behind him holds the other sides
    reach = range(-3, 4)
    for side in (-1, 1):
        ball = {(MID + side * (out + a), up + b, aft + c) for a in reach for b in reach for c in reach if a * a + b * b + c * c <= 12.25}
        for x, y, z in sorted(ball):
            across, along = abs(x - MID) - out, z - aft
            core = all((x + d[0], y + d[1], z + d[2]) in ball for d in DIRECTIONS.values())
            if core and y > DECK and (across, y - up, along) != joint:
                continue
            if y < DECK and (across or along):
                inward = side_of(x, "east", "west") if across > 0 else side_of(x, "west", "east")
                if along:
                    inward = "south" if along < 0 else "north"
                ship.set(x, y, z, BLACK_STAIRS, facing=inward, half="top")
            else:
                ship.set(x, y, z, BLACK if y < DECK or along > 2 or core and y == DECK else LENS)


def face(ship):
    """The face between the eyes: a black chin, white cheeks, a searchlight behind a porthole, the windscreen, the feelers and the striped crown."""
    for x in range(14, 17):
        cheek = "red" if x == MID else "white"
        ship.set(x, DECK - 1, 0, BLACK_STAIRS, facing="south", half="top")
        for z in range(1, 6):
            ship.set(x, DECK - 1, z, BLACK)
        ship.set(x, DECK, 0, cheek)
        ship.set(x, FEET, 0, "smooth_quartz_stairs", facing="south")
        ship.set(x, FEET, 1, cheek)
        for y in (FEET + 1, FEET + 2):
            ship.set(x, y, 1, "canopy")
        ship.set(x, FEET + 3, 1, "smooth_quartz_stairs" if x == MID else "mangrove_stairs", facing="south")
        for z in range(2, 6):
            ship.set(x, FEET + 3, z, "white" if x == MID else "red")
        ship.set(x, FEET + 3, NECK - 1, "smooth_quartz_stairs" if x == MID else "mangrove_stairs", facing="north")
    ship.set(MID, FEET, 0, "porthole")
    ship.set(MID, FEET, 1, "searchlight", facing="north")
    for x in both(14):
        ship.set(x, FEET + 3, 0, "chain", axis="z")


def neck(ship):
    """The cockpit's floor and back wall, a lamp over the way aft, and the neck: a passage to the cabin, portholes on both sides, glass overhead."""
    for x in range(14, 17):
        for z in range(1, THORAX + 1):
            ship.set(x, DECK, z, BLACK)
        for z in range(2, NECK - 1):
            for y in range(FEET, FEET + 3):
                ship.remove(x, y, z)
        for y in range(DECK, FEET + 3):
            ship.set(x, y, NECK - 1, "red" if y > DECK else BLACK)
    for z in range(NECK, THORAX):
        ship.set(MID, FEET + 2, z, "canopy")
        for x in both(14):
            ship.set(x, FEET, z, BLACK)
            ship.set(x, FEET + 1, z, "porthole")
            ship.set(x, FEET + 2, z, BLACK_STAIRS, facing=side_of(x, "east", "west"))
    for z in range(NECK - 1, THORAX + 1):
        for y in (FEET, FEET + 1):
            ship.remove(MID, y, z)
    ship.set(MID, FEET + 2, NECK - 1, "lamp", hanging="true")


def cockpit(ship):
    """The helm between the telegraph and the instruments, the clamp and the bell behind the pilot, and in each eye an observer's seat with the chart
    table or a lectern before it, gauges at the elbow, two lamps overhead and a locker with a signal flag behind."""
    bridge(ship, MID, FEET, 2, telegraph=1)
    ship.put(14, FEET, 2, "panel", facing="south")
    ship.put(14, FEET, 5, "clamp", facing="south")
    ship.put(16, FEET + 1, 5, "bell", facing="north")
    for x in both(MID - EYE[0]):
        ship.put(x, FEET, 3, "seat", facing="north")
        ship.put(side_of(x, x - 2, x + 2), FEET, 3, "panel", facing=side_of(x, "east", "west"))
        ship.put(x, FEET, 5, "barrel", facing="north")
        ship.put(x, FEET + 1, 5, "flag", facing="north")
        for beside in (x - 1, x + 1):
            ship.put(beside, FEET + 3, 3, "lamp", hanging="true")
    ship.put(11, FEET, 1, "chart_table", facing="south")
    ship.put(19, FEET, 1, "lectern", facing="south")
    for x in (12, 13, 14, 16, 17, 18):      # from the pilot to each seat
        ship.put(x, FEET, 3, "red_carpet")
    for z in range(4, THORAX + 2):          # and aft to the cabin
        ship.put(MID, FEET, z, "red_carpet")


def cabin_fittings(ship):
    """The cabin: its two doors on brass steps, a checkered floor, and on the front wall the trophy and her nameplate over the way forward, the medals
    above the lockers to port and the tools above the workbenches to starboard. A seat stands by the port door and a grindstone by the engine; the
    corners across from them are free for the player's own chests. Pipes from the engine run over the doors, under the lift, the port one to a board
    of gauges over the seat."""
    for x in both(11):
        for step in (x, side_of(x, 12, 18)):
            ship.set(step, DECK, 12, "brass")
        for z in (11, 13):
            ship.set(x, FEET, z, "smooth_quartz")
            ship.set(x, FEET + 1, z, "porthole")
        door(ship, x, FEET, 12, side_of(x, "east", "west"), "mangrove")
        for y in range(0, DECK + 1):
            ship.put(side_of(x, x - 1, x + 1), y, 12, "ladder", facing=side_of(x, "west", "east"))
    for x in range(13, 18):
        for z in range(11, ENGINE):
            ship.set(x, DECK, z, "black_concrete" if (x + z) % 2 else "white_concrete")
    ship.put(MID, FEET + 3, 10, "figurehead", facing="south")
    ship.put(MID, FEET + 2, 10, "nameplate", facing="south")
    for x, up, cloth, medal in ((12, 2, "light_gray", "heavy_weighted"), (13, 3, "yellow", "light_weighted"), (14, 2, "orange", "acacia")):
        ship.set(x, FEET, 10, "barrel", facing="south")
        ship.put(x, FEET + 1, 10, medal + "_pressure_plate")
        ship.put(x, FEET + up, 10, cloth + "_wall_banner", facing="south")
    for x, bench in ((16, "furnace[facing=south]"), (17, "crafting_table"), (18, "smithing_table")):
        ship.set(x, FEET, 10, bench)
        ship.put(x, FEET + 2, 10, "tripwire_hook", facing="south")
    ship.put(12, FEET, 11, "seat", facing="east")
    ship.put(18, FEET, 13, "grindstone", facing="west")
    for x in both(12):
        for z in range(11, ENGINE):
            if (x, z) == (12, 11):      # the port pipe stops short of the seat's head room, at a board of gauges
                ship.put(x, FEET + 2, z, "panel", facing="east")
            else:
                ship.put(x, FEET + 2, z, "conduit")
            for y in (FEET + 3, FEET + 4):
                ship.set(x, y, z, "envelope")
    for x in both(13):
        ship.put(x, FEET + 4, 13, "lamp", hanging="true")


def ring(ship, z, y, up, name):
    """One ring of the tail round the cell (MID, y, z), or half a block higher; its core is filled, for the ducts to run through."""
    full, stairs, slab = family(name)
    for core in (y, y + 1) if up else (y,):
        ship.set(MID, core, z, BLACK)
        for x in both(MID - 1):
            ship.set(x, core, z, full)
    if up:
        ship.set(MID, y - 1, z, slab, type="top")
        ship.set(MID, y + 2, z, slab, type="bottom")
        return
    for dy, half in ((-1, "top"), (1, "bottom")):
        ship.set(MID, y + dy, z, full)
        for x in both(MID - 1):
            ship.set(x, y + dy, z, stairs, facing=side_of(x, "east", "west"), half=half)


def tail(ship):
    """The tail: red and white rings in a gentle rise, a lit window in the second white one, and at its end a lamp between two raked fins."""
    for z, (y, up) in RINGS.items():
        ring(ship, z, y, up, "white+" if z % 3 == 1 else "red+")
    y = RINGS[27][0]
    ship.set(MID, y + 1, END, "porthole")
    rake, heel = dict(facing="south"), dict(facing="north", half="top")
    fin = ((0, 26, "mangrove_stairs", dict(facing="south", half="top")), (1, 26, "mangrove_stairs", rake),
           (0, 27, "mangrove_stairs", heel), (1, 27, "red", {}), (2, 27, "mangrove_stairs", rake),
           (1, END, "mangrove_stairs", heel), (2, END, "smooth_quartz_stairs", rake), (3, END, "rudder", {}))
    for x in both(13):
        for up, z, name, props in fin:
            ship.set(x, y + up, z, name, **props)
    for z, up in ((25, 0), (27, 1)):
        ship.set(MID, y + up, z, "lamp", hanging="true")
    for x in both(14):
        ship.set(x, y, 25, "porthole")
    return {(MID, y + dy, z) for z, (y, up) in RINGS.items() if z <= SIDE for dy in range(1 + up)}


def wings(ship):
    """The wings: thin as a pane, a red leading edge with a black spot near the tip, and glass behind it. The first pair sweeps a little forward."""
    fore = [(11, 13)] * 3 + [(10, 13)] * 5 + [(9, 12), (9, 11), (9, 10)]
    hind = [(15, 18)] + [(15, 19)] * 3 + [(16, 20)] * 3 + [(16, 19), (17, 19), (17, 18)]
    for y, plan in ((BACK - 1, fore), (BACK, hind)):
        last = len(plan) - 1
        for i, (lead, trail) in enumerate(plan):
            edge = BLACK_SLAB if last - 3 <= i <= last - 2 else "mangrove_slab"
            for x in both(MID - 5 - i) + (both(MID - 4) + both(MID - 3) if i == 0 else ()):    # the first strip runs on in to her side
                for z in range(lead, trail + 1):
                    if (x, y, z) not in ship.cells:
                        ship.put(x, y, z, "glass_slab" if z > lead and i < last else edge, type="top")


def legs(ship):
    """The black keel under her belly, and six legs from its edges, splayed fore and aft: a short thigh, a knee and a thin shin."""
    for z in range(10, 18):
        for x in range(13, 18):
            if abs(x - MID) < 2 and 10 < z < 17:
                ship.set(x, DECK - 1, z, BLACK)
            else:
                ship.set(x, DECK - 1, z, BLACK_SLAB, type="top")
    for hip, foot in ((10, 9), (14, 14), (16, 17)):
        for x in both(11):
            out = side_of(x, x - 1, x + 1)
            for thigh in (x, out):
                ship.set(thigh, DECK, hip, BLACK_SLAB, type="top")
            ship.set(out, DECK, foot, BLACK_STAIRS, facing=side_of(x, "west", "east"), half="top")
            for y in range(DECK):
                ship.set(out, y, foot, "nether_brick_fence")


def engine_room(ship, body, rings, steam):
    """The engine with its store on its front step, the ducts from it to the nozzles beside the tail and the side jets in it, and more lift."""
    era = "steam" if steam else "turbine"
    outlets = drive(ship, f"{era}_engine_medium", MID, FEET, ENGINE)
    store(ship, era, 14, FEET + (2 if steam else 3), ENGINE)
    y = RINGS[SIDE][0]
    ship.remove(MID, y, 19)
    for x in both(12):
        ship.set(x, FEET, 18, "mangrove_stairs", facing="north", half="top")    # these two hide the engine's bed at the corners
        ship.set(side_of(x, 11, 19), FEET, 17, "mangrove_stairs", facing=side_of(x, "east", "west"), half="top")
        ship.set(x, 4, 19, BLACK_STAIRS, facing="north", half="top")
        ship.set(x, 6, 19, BLACK)
        ship.set(side_of(x, 13, 17), 5, 19, BLACK)
        ship.set(side_of(x, 11, 19), FEET + 1, 16, "porthole")
    if steam:    # the pipe that comes down on the engine's low side, the vents, open to the sky, and the funnels
        ship.put(18, FEET + 2, ENGINE, "conduit")
        ship.set(MID, BACK + 1, 16, BLACK)
        ship.set(MID, BACK, 18, BLACK)
        for x in both(14):
            ship.remove(x, BACK + 1, 16)
            ship.set(x, BACK, 18, BLACK)
            for up in (1, 2):
                ship.set(x, BACK + up, 18, "smokestack")
    ship.put(MID, BACK - 1, 18, "lamp", hanging="true")
    way = {p for p in body.room if p[2] > 17} | rings | {(MID, y, 19)}
    jets = [(12, 5, 19, "south"), (18, 5, 19, "south"), (14, y, SIDE, "west"), (16, y, SIDE, "east")]
    plumb(ship, era, outlets, jets, through=(BLACK,), inside=way)
    gas(ship, {p for p in body.room if p[2] > ENGINE}, 1.3)


def finery(ship):
    """The pennants and lights at the wingtips, and the nameplate and the light at the end of the tail."""
    for x in both(0):
        ship.put(x, BACK, 10, "pennant")
        ship.put(x, BACK, 9, "red_light" if x < MID else "green_light")
    for x in both(1):
        ship.put(x, BACK + 1, 18, "pennant")
    y = RINGS[27][0]
    ship.put(MID, y, END, "nameplate")
    ship.put(MID, y + 2, END, "white_light")
