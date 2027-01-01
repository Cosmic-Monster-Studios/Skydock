"""The Leviathan Freighter: a blue whale swimming through the clouds with a town's freight on her back.

She is blue above and white below, with a grooved throat, a dark blaze on her snout, dark edges to her flippers and flukes and a brass line from
her eye to her tail. Her skin is cut open along the back, and bone ribs carry its curve on over the cargo deck: a long level deck under the open
sky, with garden beds along both sides. The bridge looks out of the glass brow behind her blow-hole; under it lies the captain's cabin, with its
door on the cargo deck. Behind her eyes, which are round windows of amber glass, is the mess, with the crew's quarters before it in the snout and the
cellar below in the throat. The great hold fills her belly, two floors high with a gallery round it; gill doors on both sides let down ramps
to the ground, and a wide stair climbs from floor to gallery to cargo deck. Aft of it, behind glass, stands the aether engine; the workshop
lies over the root of the tail, a step below the deck, under a skylight. Lift jets blow down from the flippers and the main jets blow aft from the
flukes; lift cells fill the snout and the tail."""
from shipkit import *

W, H, L = 53, 24, 93
CX, MID = 26.5, 26                                    # the ship's middle, and its middle column
HOLD, ENGINE, TWEEN, SHOP, DECK, CROWN = 2, 4, 8, 13, 14, 18    # the floors
FORE, GLASS, AFT = 28, 52, 62                         # the bulkheads: the head, the engine room, the tail
RIBS = range(33, 58, 4)                               # the rows of the ribs over the cargo deck
CORNER, EYE = 23, 23                                  # the row where the mouth ends, and the row of the eyes
BERTHS, PORTS = (10, 14), (20, 26)                    # the rows of the crew's portholes and the captain's

# The whale's lines over real rows: her back, her belly, the height where she is widest, half her beam, the mouth, the edge of the white, the
# brass line from her eye to her tail, the edge of the dark on her tail, and half the width of the dark blaze on her snout.
BACK = curve((0, 12), (2, 12.9), (6, 14), (11, 15.1), (15, 16.4), (18, 18.4), (21, 20.8), (24, 22.1), (28, 22.7), (40, 22.8), (50, 22.1),
             (58, 20.7), (64, 19.2), (70, 17.6), (75, 16.9), (81, 17.6), (87, 19))
BELLY = curve((0, 9.9), (1.5, 7.9), (4, 5.2), (8, 2.6), (13, .9), (19, 0), (47, 0), (55, .7), (60, 2.3), (65, 5.2), (70, 8.6), (75, 11.4),
              (81, 13.8), (87, 15.8))
WAIST = curve((0, 11), (6, 11), (12, 10.8), (18, 9.8), (24, 9), (40, 8.8), (56, 9.6), (66, 11.6), (75, 14), (87, 17.4))
BEAM = curve((0, 3.4), (1, 5.4), (3, 7.6), (6, 9.3), (10, 10.7), (16, 11.7), (24, 12.2), (40, 12.3), (48, 12.1), (54, 11.4), (60, 10.1), (65, 8.1),
             (71, 5.3), (76, 3.6), (81, 2.6), (87, 1.8))
MOUTH = curve((0, 10.5), (5, 10.9), (9, 10.9), (13, 10.1), (16, 8.8), (19, 7), (21, 5.7), (23, 5.2))
WHITE = curve((23, 5.2), (27, 6), (33, 6.6), (44, 6.6), (52, 6.8), (59, 7.8), (66, 10), (74, 13.2), (80, 15.2), (87, 16.8))
WALE = curve((26, 12), (58, 12), (64, 12.7), (70, 14), (76, 15.6), (82, 17))
CAPE = curve((56, 15), (62, 15.2), (68, 15.4), (74, 16.2), (80, 17.8), (87, 20))
BLAZE = curve((1, .6), (6, 1.6), (12, 3.2), (17, 5), (18, 6))


def rim(z):
    """The top course of her sides along the cargo deck: level, and rising at both ends."""
    return {29: 17, 30: 17, 31: 16, 32: 16, 58: 16, 59: 16, 60: 17, 61: 17}.get(z, 15)


def mouth(z):
    """The heights of the mouth's groove at row z, lowest and highest: each row reaches down to the next one's, so the line never breaks."""
    here, on = math.floor(MOUTH(z + .5)), math.floor(MOUTH(z + 1.5))
    return min(here, on), here


class Whale:
    """Her body, a round section for every row."""

    def __init__(self):
        self.rows = {}

    def lines(self, z):
        if z not in self.rows:
            head = max(0, min(1, (24 - z) / 10))
            self.rows[z] = (BACK(z), BELLY(z), WAIST(z), BEAM(z), 1.95 + .9 * head, 2.3 - .2 * head, max(0, min(1, (19 - z) / 5)))
        return self.rows[z]

    def half(self, y, z):
        if not 0 <= z <= 87:
            return -1
        back, belly, waist, beam, up, down, lip = self.lines(z)
        if not belly <= y <= back:
            return -1
        if y >= waist:
            jaw = BEAM(max(0, z - 1.2)) - 1.1 * lip if lip and z > 1 else beam if not lip else -1
            half = jaw * (1 - ((y - waist) / (back - waist)) ** up) ** (1 / up) if jaw > 0 else -1
        else:
            half = beam * (1 - ((waist - y) / (waist - belly)) ** down) ** (1 / down)
        if z < CORNER:
            low, high = mouth(math.floor(z))
            if low <= y <= high + 1:
                half -= 1.2
        return half

    def inside(self, x, y, z):
        return abs(x - CX) <= self.half(y, z)


WHALE = Whale()


# ---- paint and small helpers ---------------------------------------------------------------------------------------------

def slate(x, y, z):
    """Her blue, the brass line down her side, and the dark that runs from the blaze on her snout round the bridge, along the gunwales and
    over the tail."""
    u = abs(x - MID)
    if z > EYE + 3 and y == math.floor(WALE(z + .5)):
        return "brass"
    if z < 18:
        dark = u <= BLAZE(z + .5) and y > MOUTH(z) + 1 and WHALE.half(y + 1.5, z + .5) < u + .5
    else:
        dark = y == CROWN if z <= FORE else y == rim(z) if z < AFT else y > CAPE(z + .5)
    return "black+" if dark else "blue"


def pale(x, y, z):
    """Her throat and belly: white, with grooves running aft, side by side where she is flat below and one over another up her sides."""
    _, belly, waist, beam, _, bend, _ = WHALE.lines(z + .5)
    out, down = min(1, abs(x - MID) / beam), max(0, min(1, (waist - y - .5) / (waist - belly)))
    flat = down ** (bend - 1) / (waist - belly) > out ** (bend - 1) / beam
    return "clay" if (abs(x - MID) % 2 == 1 if flat else y % 2 == 0) else "cloud"


def hide(x, y, z):
    """The whale's skin, and the windows of the bridge in her brow, in dark frames."""
    u = abs(x - MID)
    if 17 < z <= FORE and y > CROWN:
        return "black+" if z in (24, FORE) or z == 20 and u > 2 or u in (4, 8) else "minecraft:glass"
    if z < CORNER:
        low, high = mouth(z)
        return "polished_blackstone" if low <= y <= high else pale(x, y, z) if y < low else slate(x, y, z)
    return pale(x, y, z) if y < WHITE(z + .5) else slate(x, y, z)


def both(u):
    """The column u cells to port of the middle, and its fellow to starboard."""
    return MID - u, MID + u


def inward(x):
    return "east" if x < MID else "west"


def outward(x):
    return "west" if x < MID else "east"


def stand(ship, y, name, *spots, **props):
    """Stands one thing at height y on each of the (x, z) spots."""
    for x, z in spots:
        ship.put(x, y, z, name, **props)


def hang(ship, floor, *spots, low=H, name="lamp"):
    """Hangs a lamp from the ceiling over each of the (x, z) spots of a floor, on a chain when it is to hang as low as `low`."""
    for x, z in spots:
        top = next(y for y in range(floor + 1, H) if (x, y + 1, z) in ship.cells)
        for y in range(low + 1, top + 1):
            ship.put(x, y, z, "chain")
        ship.put(x, min(low, top), z, name, hanging="true")


def porthole(ship, y, z):
    """A porthole in each side at height y and row z, under a dark hood, with the lining behind it cut away."""
    for x, way in ((0, 1), (W - 1, -1)):
        while (x, y, z) not in ship.cells:
            x += way
        ship.set(x, y, z, "porthole")
        if (x, y + 1, z) not in ship.cells:
            ship.put(x, y + 1, z, "deepslate_tile_slab", type="bottom")
        while (x + way, y, z) in ship.cells:
            x += way
            ship.remove(x, y, z)


# ---- the ship --------------------------------------------------------------------------------------------------------------

def build(steam=False):
    ship = Ship("dreadnought_freighter", "dreadnought", (W, H, L), unlock="shop")
    body = form(ship, WHALE.inside, (12, 0, 0), (40, 23, 86), hide, about=CX, keep=lambda x, y, z: y <= rim(z) or not FORE < z < AFT)
    ribs(ship)
    half = {}
    for x, y, z in body.room:
        half[(y, z)] = max(half.get((y, z), 0), x - MID)
    flukes(ship)
    flippers(ship)
    fin(ship, body)
    decks(ship, body)
    bulkheads(ship, body)
    engine_room(ship, body, half)
    great_hold(ship, body, half)
    lining(ship, body, half)
    gill_doors(ship, body)
    cellar(ship, half)
    crew_quarters(ship, half)
    mess(ship, half)
    captains_cabin(ship, half)
    bridge_deck(ship, half)
    cargo_deck(ship, half)
    workshop(ship, body, half)
    eyes(ship, body)
    pearls(ship, body)
    finery(ship, body)
    snout = {p for p in body.room if p[2] < 15 and (p[1] < TWEEN or p[2] < 5) or p[2] < 17 and p[1] > DECK}
    tail = {p for p in body.room if p[2] > AFT and p[1] < SHOP or p[2] > 71}
    gas(ship, [snout, tail], 2.8)
    light(ship)
    return finish(ship)


def ribs(ship):
    """The bones over the cargo deck: they stand on her gunwales, bend in along the curve of her back, and thin out toward the tips."""
    for row in RIBS:
        foot, high = WHALE.half(rim(row) + .5, row + .5) - .6, BACK(row + .5) - rim(row) - 1.2
        bow = [(foot * math.cos(math.radians(i)) ** .8, rim(row) + .6 + high * math.sin(math.radians(i)) ** .8) for i in range(91)]
        bow = [(u, y) for u, y in bow if u > 4.6]

        def inside(x, y, z):
            i, away = min(enumerate(math.dist(p, (abs(x - CX), y)) for p in bow), key=lambda e: e[1])
            return away < .95 - .3 * i / len(bow)
        for x, y, z in form(ship, inside, (12, rim(row) + 1, row), (40, 23, row), "cloud", hollow=False, about=CX).skin:
            if ship.at(x, y, z) == "minecraft:white_wool":
                ship.set(x, y, z, "bone_block", axis="y" if abs(x - MID) > 8 else "x")
        for x in both(max(abs(x - MID) for x, y, z in ship.cells if (y, z) == (rim(row) + 1, row))):
            if (x, rim(row), row) not in ship.cells:
                ship.put(x, rim(row), row, "smooth_quartz_stairs", facing=inward(x), half="top")


def flukes(ship):
    """The flukes: two broad lobes swept back to a point, with a notch between them, dark along their edges and white below. The three aft jets
    blow out of round nozzles in their after edge."""
    lead = curve((0, 75), (2, 75.8), (6, 78.2), (11, 81.6), (16, 85.6), (20, 89.4), (23.4, 92.6))
    trail = curve((0, 87.6), (1.2, 88.6), (3, 90.4), (6, 91.6), (9, 91.4), (13, 90.2), (17, 90.4), (20, 91.6), (23.4, 93))
    mid = curve((0, 17.3), (6, 17.4), (12, 17.9), (18, 19), (23, 20.6))
    deep = curve((0, 3.6), (6, 3.1), (12, 2.1), (18, 1.4), (23, 1))

    def inside(x, y, z):
        u = abs(x - CX)
        if min(math.hypot(u, y - 17.5) + max(0, z - 88) * 9, math.hypot(u - 5, y - 17.5) + max(0, z - 91) * 9) < 1.6 and z > 84:
            return True
        if u > 23 or not lead(u) <= z <= trail(u):
            return False
        chord = (z - lead(u)) / max(.1, trail(u) - lead(u))
        return abs(y - mid(u)) <= max(.5, deep(u) / 2 * min(1, 4 * chord + .3, 1.7 * (1 - chord) + .25))

    def paint(x, y, z):
        u = abs(x + .5 - CX)
        over, under = inside(x + .5, y + 1.4, z + .5), inside(x + .5, y - .4, z + .5)
        if u > 19 or trail(u) - z < 1.6 or u > 8 and (z - lead(u) < 1.2 or not (over or under)):
            return "black+"
        return "cloud" if over and y + .5 < mid(u) - .2 else "blue"
    form(ship, inside, (2, 13, 74), (50, 23, 92), paint, hollow=False, about=CX)


def flippers(ship):
    """The flippers: long blades, swept back and bending down from the shoulders, dark along the fore edge and white below."""
    lead = curve((10, 25), (13, 26.2), (18, 29.8), (22, 34), (25, 38.2), (26.5, 41.4))
    trail = curve((10, 37), (13, 37), (18, 38.6), (22, 41), (25, 43), (26.5, 43.8))
    droop = curve((10, 8), (15, 7.6), (19, 6.6), (22, 5.2), (24.5, 3.6), (26.5, 2.2))
    thick = curve((10, 3.4), (15, 3.2), (19, 2.9), (22, 2), (26.5, 1))

    def depth(u, z):
        """Half her flipper's thickness: fullest a third of the way back, thin at both edges."""
        c = (z - lead(u)) / (trail(u) - lead(u))
        return max(.5, thick(u) / 2 * (1 - ((c - .35) / (.35 if c < .35 else .65)) ** 2 * .7))

    def inside(x, y, z):
        u = abs(x - CX)
        return max(10, WHALE.half(y, z) - .5) <= u <= 26.5 and lead(u) <= z <= trail(u) and abs(y - droop(u)) <= depth(u, z)

    def paint(x, y, z):
        u = abs(x + .5 - CX)
        if u > 13 and z - lead(u) < 1.4 or u > 23:
            return "black+"
        return "cloud" if y + .5 < droop(u) - .3 and inside(x + .5, y + 1.4, z + .5) else "blue"
    form(ship, inside, (0, 0, 24), (52, 11, 46), paint, hollow=False, about=CX)


def fin(ship, body):
    """The back fin, small and hooked."""
    blade = polygon((66.4, 17), (69, 19.6), (71.4, 21.6), (74.6, 23), (74, 21), (74.4, 19.2), (76, 17.4), (76, 17))
    form(ship, slab_of("x", CX - .5, CX + .5, blade), (MID, 17, 66), (MID, 24, 76), "black+", hollow=False)
    for z in range(67, 75):
        ship.set(MID, max(y for x, y, a in body.skin if (x, a) == (MID, z)), z, "black")


def decks(ship, body):
    """Every floor. Dark planks in the hold mark the ways from gill door to gill door and from the stair to the cellar. The gallery round the hold and
    the bridge across it, between the two flights of the stair, lie level with the mess; the cabin's floor is oak, and a birch ceiling goes on from
    it over the crew's quarters; the workshop lies a step lower than the cargo deck."""
    def gallery(x, z):
        return abs(x - MID) > 6 or z < FORE + 3 or 41 <= z <= 43 or z > GLASS - 3

    def aisles(x, y, z):
        return "dark_oak_planks" if z > FORE and (abs(x - MID) < 2 or 46 <= z <= 48) else "spruce_planks"
    for y, first, last, name in ((HOLD, 15, GLASS - 1, aisles), (ENGINE, GLASS, AFT - 1, "polished_deepslate"),
                                 (TWEEN, 5, FORE, "spruce_planks"), (CROWN, 18, FORE, "spruce_planks")):
        lay(ship, {(x, z) for x, z in body.level(y) if first <= z <= last}, y, name)
    lay(ship, {(x, z) for x, z in body.level(TWEEN) if FORE < z < GLASS and gallery(x, z)}, TWEEN, "spruce_planks")
    lay(ship, {(x, z) for x, z in body.level(DECK) if z <= AFT}, DECK,
        lambda x, y, z: "birch_planks" if z < 15 else "oak_planks" if z < FORE else "stripped_spruce_log[axis=x]" if z in RIBS else "spruce_planks")
    lay(ship, {(x, z) for x, z in body.level(SHOP) if AFT < z <= 71}, SHOP, "spruce_planks")
    lay(ship, {(x, z) for x, z in body.level(3) if z == GLASS}, 3, "dark_oak_planks")


def bulkheads(ship, body):
    """The walls across her: the face of the bridge over the captain's door, which looks down the cargo deck; the glass before the engine."""
    def wall(z, y0, y1, paint):
        for y in range(y0, y1 + 1):
            lay(ship, {(x, zz) for x, zz in body.level(y) if zz == z}, y, paint)

    def timber(x, y, z):
        if abs(x - MID) in (3, 7):
            return "stripped_oak_log"
        return "birch_planks" if z <= FORE and (TWEEN + 1 < y < DECK or y > DECK + 1) else "spruce_planks"

    def face(x, y, z):
        u = abs(x - MID)
        if u in (3, 7):
            return "stripped_oak_log"
        return "canopy" if y > CROWN + 1 else "glass_pane" if y == DECK + 2 and u in (5, 9, 1) else "birch_planks"

    def pane(x, y, z):
        return "stripped_oak_wood" if abs(x - MID) in (3, 6) or y in (TWEEN, DECK - 1) else "canopy"
    wall(FORE, HOLD + 1, DECK - 1, timber)
    wall(FORE, DECK + 1, 22, face)
    wall(GLASS, ENGINE + 1, DECK - 1, pane)
    wall(AFT, ENGINE + 1, DECK - 1, timber)
    wall(AFT, DECK + 1, 20, face)
    wall(15, TWEEN + 1, DECK - 1, timber)
    wall(14, HOLD + 1, TWEEN - 1, timber)
    wall(5, TWEEN + 1, DECK - 1, timber)
    wall(17, DECK + 1, CROWN - 1, timber)
    wall(71, SHOP + 1, CROWN, timber)


def engine_room(ship, body, half):
    """The aether engine on its iron floor behind glass, with room to walk all round it; the engineer's desk to port under the dials, crystals to
    starboard. Its conduits run aft through the tail to the jets in the flukes, and forward under the hold and up into the flippers to the lift
    jets."""
    up = ENGINE + 1
    outlets = drive(ship, "aether_engine_large", MID, up, 54)
    store(ship, "aether", MID + 5, up, 54)
    for x in both(4):
        flight(ship, x, HOLD + 1, GLASS - 2, "south", 2, under="spruce_planks")
        door(ship, x, up, GLASS, "south", "dark_oak")
    covered = {(x, y, z) for x, y, z in ship.cells if (abs(x - MID) > 11 and 28 < z < 40 or z > 74)
               and all((x + a, y + b, z + c) in ship.cells or (x + a, y + b, z + c) in body.room for a, b, c in DIRECTIONS.values())}
    root = {(x, y, z) for x, y, z in body.skin if 32 <= z <= 34 and y in (6, 7)}
    floor = {(x, HOLD, z) for x in range(W) for z in range(32, 35)} | {(x, y, z) for x in range(W) for y in (HOLD, ENGINE) for z in range(GLASS, AFT)}
    bulkhead = {(x, y, AFT) for x in range(20, 24) for y in (9, 10)}
    below = {p for p in body.room if p[1] == 1 or p[1] < ENGINE and p[2] >= GLASS}
    beside = {(MID - 5, y, AFT - 2) for y in range(up, 10)} | {(x, y, AFT - 1) for x in range(20, 24) for y in (9, 10)}
    tail = {p for p in body.room if p[2] > AFT and p[1] < SHOP or p[2] > 71}
    risers = {p for p in body.room if p[2] == 34 and p[1] < TWEEN and abs(p[0] - MID) > 6}
    jets = []
    for x in (MID, *both(5)):
        jets.append((x, 17, max(z for a, y, z in ship.cells if (a, y) == (x, 17)), "south"))
    for u, z in ((14, 31), (18, 33)):
        for x in both(u):
            jets.append((x, min(y for a, y, c in ship.cells if (a, c) == (x, z)), z, "down"))
    plumb(ship, "aether", outlets, jets,
          through=("blue", "black", "clay", "cloud", "spruce_planks", "polished_deepslate", "stripped_oak_log"),
          avoid={p for p in ship.cells if p not in covered | root | floor | bulkhead}, inside=below | beside | tail | risers)
    for z in (55, 59):
        for x in both(half[(TWEEN + 1, z)]):
            ship.put(x, TWEEN + 1, z, "sea_lantern")
    hang(ship, up, *((x, z) for x in both(8) for z in (55, 59)), low=TWEEN + 1)
    stand(ship, up, "dark_oak_slab", (17, 54), (17, 55), (17, 56), type="top")
    stand(ship, up, "spruce_stairs", (18, 55), facing="east")
    stand(ship, up + 1, "candle", (17, 54), candles=3, lit="true")
    ship.put(17, up + 1, 55, "panel", facing="east")
    stand(ship, up, "barrel", (18, 53), (34, 53), facing="up")
    for y, what in ((up, "amethyst_block"), (up + 1, "purple_stained_glass")):
        stand(ship, y, what, (35, 54), (35, 56))
    stand(ship, up, "barrel", (35, 55), facing="west")
    stand(ship, up + 1, "soul_lantern", (35, 55))


def great_hold(ship, body, half):
    """The hold in her belly: white ribs up both sides and in under the deck, the wide stair with its banisters, barrels in the bays, in two rows,
    under the stair and by the fore door, skylights in the deck above, and clear floor everywhere else. Round it runs the gallery, with a porthole in
    every bay: the clerk's desk in its port fore corner, benches along that side, hay aft, and the starboard side clear."""
    for z in (*RIBS, 29):
        for x, y, zz in sorted(body.room):
            if zz == z and HOLD < y < DECK and abs(x - MID) == half[(y, z)] and (x, y, z) not in ship.cells:
                ship.set(x, y, z, "bone_block")
        for x in both(half[(DECK - 2, z)] - 1):
            ship.put(x, DECK - 2, z, "bone_block", axis="x")
        for u in range(half[(DECK - 1, z)] + 1):
            for x in set(both(u)):
                if (x, DECK - 1, z) not in ship.cells:
                    ship.put(x, DECK - 1, z, "bone_block" if u > half[(DECK - 1, z)] - 5 else "stripped_spruce_log", axis="x")
    for z in (33, 37, 45, 49):
        for x in both(7):
            for y in (3, 4, 5, 6, 7, 9, 10, 11, 12):
                if (x, y, z) not in ship.cells:
                    ship.set(x, y, z, "stripped_spruce_log")
    flight(ship, MID - 1, HOLD + 1, 49, "north", 6, wide=3, under="soffit")
    flight(ship, MID - 1, TWEEN + 1, 40, "north", 6, wide=3, under="soffit")
    ship.clear((MID - 1, DECK, 39), (MID + 1, DECK, 40))
    for x in both(2):
        for foot, z, steps in ((HOLD + 1, 49, 6), (TWEEN + 1, 40, 4)):
            for i in range(steps):
                ship.put(x, foot + i, z - i, "dark_oak_stairs", facing="north")
                if i:
                    ship.put(x, foot + i - 1, z - i, "dark_oak_stairs", facing="south", half="top")
                if (x, foot + i + 1, z - i) not in ship.cells:
                    ship.put(x, foot + i + 1, z - i, "dark_oak_fence")
    for z, top in ((47, 3), (46, 4), (45, 5)):
        for y in range(HOLD + 1, top + 1):
            ship.put(MID, y, z, "spruce_planks")
            for x in both(1):
                ship.put(x, y, z, "barrel", facing=outward(x))
    up = TWEEN + 1
    rails(ship, [(x, z) for x in both(7) for z in (*range(31, 41), *range(44, 50))]
          + [(x, z) for u in range(7) for x in both(u) for z in (30, GLASS - 2)]
          + [(x, z) for u in range(2, 7) for x in both(u) for z in (41, 43)], up)
    door(ship, MID, up, FORE, "south", "dark_oak")
    door(ship, MID, HOLD + 1, FORE, "south", "dark_oak")
    for z in (38, 39, 40, 42, 43, 44):
        for y in (3, 4, 5):
            for x in both(half[(y, z)]):
                ship.put(x, y, z, "barrel", facing=inward(x))
    for z in range(34, 39):
        for u in (4, 5, 6) if z == 34 else (4, 5):
            for y in (3, 4) if z in (36, 37) else (3,):
                for x in both(u):
                    ship.put(x, y, z, "barrel", facing="up")
    for x in both(half[(3, 50)]):
        ship.put(x, HOLD + 1, 50, "chest", facing=inward(x))
    for u in (*range(1, 3), *range(4, 7)):
        for x in both(u):
            ship.set(x, TWEEN - 2, FORE, "stripped_oak_log", axis="x")
    for u in (4, 5, 6):
        for x in both(u):
            for y in (3, 4) if u > 4 else (3,):
                ship.put(x, y, FORE + 1, "barrel", facing="south" if u != 5 else "up")
            if u == 4:
                ship.put(x, HOLD + 2, FORE + 1, "lamp")
    for x in both(half[(up, 47)]):
        stand(ship, up, "hay_block", (x, 46), (x, 47), (x, 48))
        ship.put(x, up + 1, 46, "hay_block", axis="z")
    stand(ship, up, "dark_oak_slab", (15, 31), (15, 32), type="top")
    stand(ship, up, "spruce_stairs", (16, 31), facing="east")
    stand(ship, up + 1, "candle", (15, 32), candles=3, lit="true")
    stand(ship, up, "bookshelf", (15, 30))
    stand(ship, up + 1, "bookshelf", (15, 30))
    stand(ship, up, "lectern", (18, 30), facing="east")
    stand(ship, up, "spruce_stairs", (15, 35), (15, 39), (15, 43), facing="west")
    for z in (31, 35, 39, 43, 47, 51, 54, 58):
        for x in both(half[(TWEEN + 2, z)] + 1):
            ship.set(x, TWEEN + 2, z, "porthole")
    for z in (35, 39, 47):
        for x in both(half[(DECK - 2, z)]):
            ship.put(x, DECK - 1, z, "lamp", hanging="true")
    for z in (*range(46, 49), *range(54, 57)):
        for x in range(MID - 1, MID + 2):
            ship.set(x, DECK, z, "canopy")
    for z in (32, 37, 45):
        for x in both(4):
            if (x, DECK - 1, z) not in ship.cells:
                ship.put(x, DECK - 1, z, "stripped_spruce_log", axis="x")
            ship.put(x, DECK - 2, z, "chain")
            ship.put(x, DECK - 3, z, "lamp", hanging="true")
    for z in (31, 35, 39, 43, 47, 50):
        for x in both(8):
            ship.put(x, TWEEN - 1, z, "lamp", hanging="true")
    for z in (30, 42):
        for x in both(3):
            ship.put(x, TWEEN - 1, z, "lamp", hanging="true")


def lining(ship, body, half):
    """The living rooms are lined with timber, spruce below and birch above; the eyes stay open, and portholes go through it."""
    rooms = {p for p in body.room if TWEEN < p[1] < DECK and 5 < p[2] < FORE or DECK < p[1] < CROWN and 17 < p[2] < FORE}
    for x, y, z in sorted(rooms):
        eye = EYE - 3 < z < EYE + 2 and TWEEN < y < TWEEN + 4
        beside = ((x - 1, y, z), (x + 1, y, z), (x, y + 1, z), (x, y - 1, z), (x, y, z - 1))
        if not eye and (x, y, z) not in ship.cells and any(q in body.skin for q in beside):
            ship.set(x, y, z, "spruce_planks" if y in (TWEEN + 1, DECK + 1) else "birch_planks")
    for y, z in [(TWEEN + 3, z) for z in BERTHS] + [(DECK + 2, z) for z in PORTS]:
        porthole(ship, y, z)
    for y, z in {p[1:] for p in rooms}:
        half[(y, z)] = max([x - MID for x in range(MID, W) if (x, y, z) in body.room and (x, y, z) not in ship.cells], default=0)


def gill_doors(ship, body):
    """A wide door in each side at the hold's floor, in a dark frame that follows the curve of her belly, under a slim hood with a lantern at
    either end, with two ramps down to the ground and a rope ladder for the dock."""
    for z in range(45, 50):
        for y in range(HOLD + 1, 7):
            for x in {p[0] for p in body.skin if p[1:] == (y, z)}:
                ship.remove(x, y, z)
                if z in (45, 49) or y == 6:
                    ship.set(x, y, z, "polished_blackstone")
        for x in {p[0] for p in body.skin if p[1:] == (HOLD, z)}:
            ship.set(x, HOLD, z, "spruce_planks")
        for x in both(12):
            ship.put(x, 6, z, "polished_blackstone")
        for x in both(13):
            ship.put(x, 6, z, "deepslate_tile_slab", type="bottom")
    stand(ship, 5, "lamp", *((x, z) for x in both(13) for z in (45, 49)), hanging="true")
    for x in both(9):
        for z in (46, 47):
            ship.set(x, HOLD, z, "ramp", facing=outward(x))
        ladder(ship, x + DIRECTIONS[outward(x)][0], 0, HOLD, 48, outward(x))


def cellar(ship, half):
    """The cellar in her throat, between two of her ribs: beds of soul sand under blue lanterns, two great casks beside the way to the brewer's bench,
    barrels three high along the sides, a table to taste at, and clear floor to port."""
    up = HOLD + 1
    for z in (16, 22):
        for y in range(up, TWEEN):
            for x in both(half[(y, z)]):
                ship.put(x, y, z, "bone_block")
        for x in range(MID - half[(TWEEN - 1, z)] + 1, MID + half[(TWEEN - 1, z)]):
            ship.put(x, TWEEN - 1, z, "stripped_spruce_log", axis="x")
    beds = {(x, z) for z in range(17, 22) for u in (half[(up, z)], half[(up, z)] - 1) for x in both(u)}
    garden(ship, beds, up, soil="soul_sand", rim="dark_oak_trapdoor")
    for u in range(-4, 5):
        for y in (3, 4, 5) if abs(u) > 1 else (3,):
            ship.put(MID + u, y, 15, "barrel", facing="south")
    stand(ship, up + 1, "brewing_stand", (MID - 1, 15), (MID + 1, 15))
    stand(ship, up + 1, "candle", (MID, 15), candles=3, lit="true")
    stand(ship, up, "composter", (MID - 6, 15), (MID + 6, 15))
    stand(ship, up, "barrel", (MID - 5, 15), (MID + 5, 15), facing="up")
    for z in range(23, 28):
        for y in (up, up + 1, up + 2):
            for x in both(half[(y, z)]):
                ship.put(x, y, z, "barrel", facing=inward(x))
    for z in (18, 19, 20):
        for u in (2, 3):
            for x in both(u):
                ship.put(x, up, z, "barrel", facing="south" if z == 20 else "north")
                ship.put(x, up + 1, z, "barrel", facing="south" if z == 20 else "north")
                ship.put(x, up + 2, z, "dark_oak_slab")
    for x in (30, 31):
        for z in (24, 25):
            ship.put(x, up, z, "dark_oak_slab", type="top")
        ship.put(x, up, 23, "spruce_stairs", facing="north")
        ship.put(x, up, 26, "spruce_stairs", facing="south")
    stand(ship, up + 1, "candle", (30, 24), candles=3, lit="true")
    stand(ship, up + 1, "brewing_stand", (31, 25))
    stand(ship, up + 2, "blue_wall_banner", (MID - 3, 27), (MID + 3, 27), facing="north")
    hang(ship, up, *((x, 19) for x in both(6)), name="soul_lantern")
    hang(ship, up, (MID, 17), (MID, 21), *((x, z) for x in both(4) for z in (24, 27)))
    stand(ship, up + 1, "lamp", *((x, 15) for x in both(5)))


def crew_quarters(ship, half):
    """Berths for eight in the snout, built into her sides and her fore wall between lockers two high, with a stove, books and a card table."""
    up = TWEEN + 1
    for x in both(7):
        for z in (9, 11, 13):
            bunk(ship, x, up, z, outward(x), "blue")
            ship.put(x, up + 2, z, "stripped_oak_log", axis="z")
            pillow = x - 1 if x < MID else x + 1
            if ship.at(pillow, up + 1, z):                             # where her side leans in, an arch over the pillow leaves room to sleep
                ship.set(pillow, up + 1, z, "birch_stairs", facing=outward(x), half="top")
        for z in (8, 10, 12, 14):
            for y in (up, up + 1):
                ship.put(x, y, z, "barrel", facing=inward(x))
        ship.put(x, up + 2, 12, "lamp")
        for z in range(11, 15):
            ship.put(x, up + 3, z, "birch_planks")
    for x in both(5):
        bunk(ship, x, up, 7, "north", "blue")
        ship.put(x, up + 2, 7, "stripped_oak_log", axis="x")
        for a in (x - 1, x + 1):
            for y in (up, up + 1):
                ship.put(a, y, 7, "barrel", facing="south")
    for x in both(3):
        for y in (up, up + 1):
            ship.put(x, y, 6, "bookshelf")
    for x in (MID - 1, MID, MID + 1):
        ship.put(x, up, 6, "bricks")
    ship.set(MID, up, 6, "furnace", facing="south")
    for y in (up + 1, up + 2):
        ship.put(MID, y, 6, "smokestack")
    for z in (10, 11):
        stand(ship, up, "dark_oak_slab", (MID - 1, z), (MID, z), (MID + 1, z), type="top")
        for x in both(2):
            ship.put(x, up, z, "spruce_stairs", facing=outward(x))
    stand(ship, up + 1, "candle", (MID, 10), candles=3, lit="true")
    for x in range(MID - 3, MID + 4):
        for z in range(9, 13):
            if (x, up, z) not in ship.cells:
                ship.put(x, up, z, "blue_carpet")
    hang(ship, up, (MID, 9), (MID, 13), *((x, 13) for x in both(4)))
    stand(ship, up + 3, "blue_wall_banner", (MID - 3, 14), (MID + 3, 14), facing="north")
    stand(ship, up, "lectern", (MID, 14), facing="north")


def mess(ship, half):
    """The mess behind her eyes: a booth in the light of each, a long table between them, a library and a dart board aft, and the galley forward with
    its counter, whose flue is the blow-hole."""
    up = TWEEN + 1
    door(ship, MID + 4, up, 15, "south", "dark_oak")
    for u, what in ((-6, "crafting_table"), (-5, "composter"), (-4, "barrel"), (-3, "barrel"), (-2, "smoker"), (-1, "furnace"), (0, "bricks"),
                    (1, "furnace"), (2, "smoker"), (6, "melon"), (7, "barrel"), (8, "barrel")):
        ship.put(MID + u, up, 16, what, **({"facing": "south"} if what in ("barrel", "smoker", "furnace") else {}))
    for u in range(-2, 3):
        ship.put(MID + u, up + 1, 16, "bricks" if abs(u) < 2 else "brick_slab")
    for u in (-1, 1):
        ship.put(MID + u, up + 2, 16, "brick_stairs", facing="east" if u < 0 else "west")
    ship.put(MID, up + 2, 16, "bricks")
    for y in range(up + 3, 18):
        ship.set(MID, y, 16, "smokestack")
    for u in (-6, -5, -4, -3, 7, 8):
        ship.put(MID + u, up + 2, 16, "spruce_trapdoor", facing="south", half="bottom", open="false")
    for x in range(18, 25):
        ship.put(x, up, 18, "barrel" if x % 2 else "spruce_planks", **({"facing": "north"} if x % 2 else {}))
    for x in range(17, 36):
        ship.put(x, up + 3, 18, "stripped_spruce_log", axis="x")
    stand(ship, up + 1, "cake", (20, 18), bites=0)
    stand(ship, up + 1, "candle", (23, 18), candles=2, lit="true")
    for z in (20, 25):
        for x in range(MID - half[(DECK - 1, z)], MID + half[(DECK - 1, z)] + 1):
            ship.put(x, DECK - 1, z, "stripped_spruce_log", axis="x")
        for x in both(8):
            for y in range(up, DECK - 1):
                ship.put(x, y, z, "stripped_oak_log")
            for a in range(1, half[(up, z)] - 7):
                ship.put(x + a * (-1 if x < MID else 1), up, z, "spruce_planks")
                ship.put(x + a * (-1 if x < MID else 1), up + 1, z, "spruce_slab")
    for x in both(9):
        for a in (x - 1, x, x + 1):
            for z in (22, 23):
                ship.put(a, up, z, "dark_oak_slab", type="top")
            ship.put(a, up, 21, "spruce_stairs", facing="north")
            ship.put(a, up, 24, "spruce_stairs", facing="south")
        ship.put(x, up + 1, 22, "candle", candles=2, lit="true")
    for z in range(20, 26):
        stand(ship, up, "dark_oak_slab", (MID - 1, z), (MID, z), (MID + 1, z), type="top")
        for x in both(2):
            ship.put(x, up, z, "spruce_stairs", facing=outward(x))
        ship.put(MID, up + 1, z, "candle" if z in (21, 24) else "blue_carpet", **({"candles": 3, "lit": "true"} if z in (21, 24) else {}))
    for x in range(MID - 3, MID + 4):
        for z in range(19, 27):
            if (x, up, z) not in ship.cells:
                ship.put(x, up, z, "blue_carpet")
    stand(ship, up + 3, "blue_wall_banner", (MID - 3, 27), (MID + 3, 27), facing="north")
    hang(ship, up, (MID, 20), (MID, 25), *((x, z) for x in both(5) for z in (20, 25)))
    hang(ship, up, (20, 18), (23, 18), (MID + 6, 18))
    for u in (6, 7, 8, 9):
        ship.put(MID - u, up, 27, "barrel" if u % 2 else "bookshelf", **({"facing": "north"} if u % 2 else {}))
        ship.put(MID - u, up + 1, 27, "bookshelf")
        ship.put(MID - u, up + 2, 27, "spruce_slab")
    stand(ship, up, "spruce_stairs", (MID - 5, 27), facing="south")
    stand(ship, up, "jukebox", (MID + 5, 27))
    stand(ship, up, "spruce_stairs", (MID + 6, 27), (MID + 7, 27), (MID + 8, 27), facing="south")
    ship.set(MID + 11, up + 1, 26, "target")


def captains_cabin(ship, half):
    """The captain's cabin under the bridge: a hearth on the galley's flue with two chairs before it, a wide bed and a desk to port under the
    portholes, books, a window seat and the charts to starboard, a table for guests between, a ladder up."""
    up = DECK + 1
    door(ship, MID, up, FORE, "north", "dark_oak")
    for x in (MID - 1, MID, MID + 1):
        for y in (up, up + 1, up + 2):
            ship.set(x, y, 18, "bricks")
    ship.set(MID, up, 18, "furnace", facing="south")
    for x in both(2):
        for y in (up, up + 1):
            ship.put(x, y, 18, "stripped_oak_log")
        ship.put(x, up, 20, "spruce_stairs", facing=outward(x))
    for z in (20, 21):
        bunk(ship, 19, up, z, "west", "blue")
        ship.put(20, up + 2, z, "dark_oak_slab", type="top")
    for x, z, high in ((19, 19, 2), (18, 22, 3)):
        for y in range(up, up + high):
            ship.put(20, y, z, "dark_oak_fence")
        ship.put(x, up, z, "barrel", facing="up")
        ship.put(x, up + 1, z, "candle", candles=2, lit="true")
    stand(ship, up, "chest", (19, 23), facing="east")
    stand(ship, up, "dark_oak_slab", (18, 25), (18, 26), (18, 27), type="top")
    stand(ship, up, "spruce_stairs", (19, 26), facing="east")
    stand(ship, up + 1, "candle", (18, 27), candles=3, lit="true")
    stand(ship, up, "barrel", (18, 24), facing="east")
    for z in range(22, 26):
        for y in (up, up + 1, up + 2):
            ship.put(33, y, z, "bookshelf")
    stand(ship, up, "spruce_stairs", (34, 20), facing="east")
    stand(ship, up, "dark_oak_slab", (34, 21), (33, 19), type="top")
    stand(ship, up + 1, "candle", (33, 19), candles=2, lit="true")
    stand(ship, up, "chart_table", (34, 26), facing="west")
    stand(ship, up, "lectern", (32, 25), facing="west")
    for z in (23, 24):
        stand(ship, up, "dark_oak_slab", (MID - 1, z), (MID, z), (MID + 1, z), type="top")
        for x in both(2):
            ship.put(x, up, z, "spruce_stairs", facing=outward(x))
    stand(ship, up + 1, "candle", (MID, 23), candles=4, lit="true")
    for x in range(MID - 4, MID + 5):
        for z in range(21, 27):
            if (x, up, z) not in ship.cells and abs(x - MID) + abs(z - 23.5) < 6:
                ship.put(x, up, z, "blue_carpet")
    ladder(ship, MID + 4, up, CROWN, 27, "north")
    hang(ship, up, *((x, z) for x in both(5) for z in (21, 25)))


def bridge_deck(ship, half):
    """The bridge in the brow: the helm, the telegraph, the instruments and the charts, and seats behind; doors aft to a balcony over the
    captain's door, with searchlights at its corners and a stair down to the cargo deck on either hand."""
    up = CROWN + 1
    for x in (MID - 1, MID, MID + 1):
        ship.put(x, up, 22, "dark_oak_planks")
    bridge(ship, MID, up, 23, telegraph=1, panel=(MID - 1, up, 23), chart=(MID - 3, up, 24))
    for x in both(4):
        ship.put(x, up, 25, "seat", facing="north")
    for u in (-1, 0, 1):
        ship.put(MID + u, up, 27, "spruce_stairs", facing="south")
    for x in both(3):
        ship.put(x, up, 27, "barrel", facing="up")
        ship.put(x, up + 1, 27, "lamp")
    ship.put(MID + 3, up, 24, "lectern", facing="south")
    for x in range(MID - 2, MID + 3):
        for z in (25, 26):
            ship.put(x, up, z, "blue_carpet")
    lay(ship, {(MID + u, z) for u in range(-8, 9) for z in (29, 30)}, CROWN, "spruce_planks")
    for x in both(2):       # farther out the slope of the brow comes down to a player's head
        door(ship, x, up, FORE, "south", "dark_oak")
    flight(ship, MID - 6, DECK + 1, 34, "north", 4, wide=2, under="spruce_planks")
    flight(ship, MID + 5, DECK + 1, 34, "north", 4, wide=2, under="spruce_planks")
    rails(ship, [(MID + u, 30) for u in range(-4, 5)] + [(x, 30) for x in both(7)] + [(x, 29) for x in both(8)], up)
    rails(ship, [(x, FORE) for x in both(7)], up + 1)
    for x in both(8):
        ship.put(x, up, 30, "stripped_oak_log")
        ship.put(x, up + 1, 30, "searchlight", facing="south")
    ship.put(MID, up, 29, "bell", facing="south")


def cargo_deck(ship, half):
    """Garden beds along both sides, between the ribs, with a barrel or a composter at the ribs; the hatch over the stair; lamps on the ribs;
    benches and lamps on either hand of the captain's door."""
    up = DECK + 1
    beds = set()
    for z in range(35, AFT - 1):
        for x in both(half[(up, z)]):
            if z in RIBS:
                ship.put(x, up, z, "composter" if z in (41, 53) else "barrel", **({} if z in (41, 53) else {"facing": "up"}))
            else:
                beds.add((x, z))
    flowers = ("cornflower", "oxeye_daisy", "allium", "azure_bluet", "cornflower")
    garden(ship, beds, up, rim="spruce_trapdoor",
           blooms=[(x, z, name) for z, name in zip((38, 43, 48, 52, 58), flowers) for x in both(half[(up, z)])])
    rails(ship, [(x, z) for x in both(2) for z in range(35, 42)] + [(x, 41) for x in (MID - 1, MID, MID + 1)], up)
    for z in range(FORE + 1, AFT):
        if rim(z) < up + 2:
            rails(ship, [(x, z) for x in both(half[(rim(z), z)] + 1)], rim(z) + 1)
    ship.put(MID + 3, up, 60, "clamp")
    stand(ship, up, "spruce_stairs", (MID - 4, 29), (MID - 3, 29), (MID + 3, 29), (MID + 4, 29), facing="north")
    stand(ship, up + 2, "lamp", (MID - 2, 29), (MID + 2, 29), hanging="true")
    for z in RIBS:
        if z % 8 == 5:
            u, y = min((u, y) for u in range(4, 9) for y in range(up + 2, 23)
                       if ship.at(MID + u, y, z) == "minecraft:bone_block" and fits(ship, (MID + u, y - 1, z)))
            for x in both(u):
                ship.put(x, y - 1, z, "lamp", hanging="true")


def workshop(ship, body, half):
    """The workshop over the root of the tail, a step below the deck: a porch with lamps over its door, a skylight, benches and lockers along both
    sides under timber panels, a table in the middle, the anvil and the grindstone aft."""
    up = SHOP + 1
    for z in range(AFT + 1, AFT + 6):
        for u in range(-3, 4):
            pane = abs(u) < 3 and z < AFT + 5
            for y in range(CROWN - 1, 21):
                if (MID + u, y, z) in ship.cells and (pane or y > CROWN):
                    ship.remove(MID + u, y, z)
            if pane:
                ship.put(MID + u, CROWN, z, "canopy")
            elif (MID + u, CROWN, z) not in ship.cells:
                ship.put(MID + u, CROWN, z, "deepslate_tile_slab", type="bottom")
    door(ship, MID, DECK + 1, AFT, "south", "dark_oak")
    for u in range(-2, 3):
        ship.put(MID + u, DECK + 3, AFT - 1, "dark_oak_slab", type="bottom")
    for x in both(2):
        ship.put(x, DECK + 2, AFT - 1, "lamp", hanging="true")
    stand(ship, up, "spruce_stairs", (MID - 1, AFT + 1), (MID, AFT + 1), (MID + 1, AFT + 1), facing="north")
    for z, port, starboard in ((64, "smithing_table", "crafting_table"), (65, "blast_furnace", "stonecutter"), (66, "furnace", "loom"),
                               (67, "barrel", "barrel"), (68, "barrel", "barrel"), (63, "barrel", "barrel")):
        for x, what in zip(both(half[(up, z)]), (port, starboard)):
            ship.put(x, up, z, what, **({} if what.endswith("table") else {"facing": inward(x)}))
    for z, port, starboard in ((63, "barrel", "barrel"), (66, "bricks", "white_wool"), (68, "barrel", "barrel")):      # what stands on them
        for x, what in zip(both(half[(up + 1, z)]), (port, starboard)):
            ship.put(x, up + 1, z, what, **({"facing": inward(x)} if what == "barrel" else {}))
    for z in (64, 65, 67, 69, 70):                                      # and the panels on the walls between
        for x in both(half[(up + 1, z)]):
            ship.put(x, up + 1, z, "spruce_trapdoor", facing=inward(x), half="bottom", open="true")
    for x in (MID - 1, MID, MID + 1):
        for z in (66, 67):
            ship.put(x, up, z, "dark_oak_slab", type="top")
    stand(ship, up + 1, "candle", (MID - 1, 66), candles=2, lit="true")
    stand(ship, up, "grindstone", (MID - 2, 70))
    stand(ship, up, "anvil", (MID + 2, 70))
    stand(ship, up, "barrel", (MID - 1, 70), (MID, 70), (MID + 1, 70), facing="north")
    hang(ship, up, *((x, 65) for x in both(4)), (MID, 69))


def eyes(ship, body):
    """Her eyes: round windows of amber glass at the end of the booths in the mess, with a black pupil and a glint, between a heavy dark lid and a
    pale one. Two lamps hang behind each pupil and light the glass from within."""
    look = {"k": "black", "a": "orange_stained_glass", "p": "black_concrete", "w": "smooth_quartz", "c": "clay"}
    for dy, row in enumerate(("kkkkkk", "kawpak", "kappak", ".caac.", "..cc..")):
        y = TWEEN + 4 - dy
        for z, what in enumerate(row, EYE - 3):
            for x in both(MID - min(p[0] for p in body.skin if p[1:] == (y, z))):
                if what != ".":
                    ship.set(x, y, z, look[what])
                if dy == 0 and what != ".":
                    ship.set(x + (-1 if x < MID else 1), y, z, "deepslate_tile_stairs", facing=inward(x), half="top")
                    if z in (EYE - 1, EYE):
                        ship.put(x + (1 if x < MID else -1), y - 1, z, "lamp", hanging="true")


def pearls(ship, body):
    """The lights she shows at night: a row of them under her lip and along the edge of her white side, and a few beneath her flukes."""
    for z in (4, 9, 14, 41, 53, 58, 63, 68, 73):
        y = mouth(z)[0] - 1 if z < CORNER else math.ceil(WHITE(z + .5)) - 1
        for x in both(MID - min(a for a, b, c in body.skin if (b, c) == (y, z))):
            ship.set(x, y, z, "sea_lantern")
    for u, z in ((8, 84), (14, 87)):
        for x in both(u):
            ship.set(x, min(b for a, b, c in ship.cells if (a, c) == (x, z)), z, "sea_lantern")


def finery(ship, body):
    """The blow-hole behind its ridge, where the galley's flue comes out; the running lights on flippers and flukes; the pennant over the bridge;
    the nameplate over the middle jet."""
    ship.set(MID, 17, 16, "black")
    for y in (16, 17, 18):
        ship.set(MID, y, 17, "smokestack")
    for x, z, way in ((MID - 1, 17, "east"), (MID + 1, 17, "west"), (MID, 16, "south")):
        ship.set(x, 18, z, "deepslate_tile_stairs", facing=way)
    for x in both(26):
        z = max(c for a, y, c in ship.cells if a == x)
        y = max(b for a, b, c in ship.cells if (a, c) == (x, z))
        ship.put(x, y + 1, z, "red_light" if x < MID else "green_light")
    for x in both(22):
        y, z = max((b, c) for a, b, c in ship.cells if a == x and c > 80)
        ship.put(x, y + 1, z, "white_light")
    top = max(y for a, y, c in ship.cells if (a, c) == (MID, FORE))
    ship.put(MID, top + 1, FORE, "dark_oak_fence")
    ship.put(MID, top + 2, FORE, "pennant")
    ship.put(MID, 18, 1 + max(c for a, y, c in ship.cells if (a, y) == (MID, 18)), "nameplate")

