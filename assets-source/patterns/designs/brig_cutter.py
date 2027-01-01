"""The Peregrine: a falcon in a stoop, a fast brig on the medium steam engine.

She has no balloon. Her lift lies in two half-folded wings: thick slate shoulders beside the head, swept hard aft to points level with
the tail. Her body is a deep cream breast barred with brown that draws up into a narrow tail, and the tail opens into a flat fan over
the two aft jets; the side jets blow from under its root.

The head is the bridge, glazed across the brow over a hooked yellow beak, and her eyes are black in amber rings that glow after dark.
Down a few steps behind the bridge lies the captain's cabin, with his bed in the neck. The open deck on her back is sheltered between the
shoulders, and every way through the ship meets there: forward to the bridge, to each side into a shoulder (the crew's bunks to port, the
workshop to starboard), and aft, past the funnel, down into a glasshouse garden along her spine. Below are the mess and galley in the
breast, a larder in the crop with a ladder up to the bridge, the engine in a hall two stories high, and the hold, with a boarding ramp
and a rope ladder down on each side. A gallery along the starboard side of the engine leads from the cabin to a landing, where the
stair from the hall comes up and the garden begins."""
from shipkit import *

SPAN, HIGH, LENGTH = 41, 18, 44
CX, MID = 20.5, 20                  # the real middle, and the middle column of cells

# Floors, by the height of their planks; the crew's feet stand one above.
LOWER, HOLD, CROP, UPPER, GLASS, BRIDGE, DECK = 3, 4, 5, 7, 8, 9, 11
# Rows: the wall behind the bridge's steps, the wall before the engine, the engine's controls, the glasshouse's front, the arch of the
# hold, and the wall before the tail.
NECK, WALL, CONTROLS, GABLE, ARCH, TAIL = 12, 17, 20, 25, 27, 34

# What her plumage is laid in: the hood, the mantle over the shoulders, the coverts, the pale edges of the feathers, and the two darks of the
# long flight feathers. The breast, the throat and the end of the tail are cream sandstone, and the cheeks white wool.
FAMILIES.update({
    "hood": ("deepslate_tiles", "deepslate_tile_stairs", "deepslate_tile_slab"),
    "mantle": ("polished_tuff", "polished_tuff_stairs", "polished_tuff_slab"),
    "covert": ("polished_deepslate", "polished_deepslate_stairs", "polished_deepslate_slab"),
    "pale": ("polished_andesite", "polished_andesite_stairs", "polished_andesite_slab"),
    "vane": ("deepslate_tiles", "deepslate_tile_stairs", "deepslate_tile_slab"),
})


def cached(f):
    """A function that remembers what it worked out: the shapes ask for the same rows over and over."""
    seen = {}

    def at(*t):
        if t not in seen:
            seen[t] = f(*t)
        return seen[t]
    return at


# ---- the shape -----------------------------------------------------------------------------------------------------------

# The body, by row: half its width, its back, its belly, and how square its section is below and above. The forehead rises steeply over the
# beak and rounds off to the crown.
half = cached(curve((3, 3.3), (3.9, 4.4), (5.4, 5.1), (7, 5.5), (9.4, 5.5), (11.4, 5.9), (14, 6.9), (18, 7.5), (23, 7.5), (27, 6.9), (31, 5.6),
                    (35, 4), (38, 2.8)))
back = cached(curve((3, 13.4), (4, 14.7), (5.4, 15.7), (7.3, 16.2), (9.4, 16.1), (11.4, 15.3), (12.4, 13.8), (13, 12), (38, 12)))
belly = cached(curve((3, 6.2), (4.4, 5.4), (6.4, 5), (8.4, 4.3), (10.4, 3.1), (12.4, 2.3), (15, 2), (22, 2), (26, 2.4), (29, 3.3), (32, 5),
                     (35, 7.3), (38, 9.6)))
square = cached(curve((3, 2.2), (9, 2.2), (13, 2.25), (24, 2.35), (30, 2.4)))
crown = cached(curve((3, 2.6), (5, 3), (9, 3), (13, 2.25), (24, 2.35), (30, 2.4)))


def body(x, y, z):
    if not 3 <= z <= 38:
        return False
    t, b = back(z), belly(z)
    n = crown(z) if 2 * y > t + b else square(z)
    return (abs(x - CX) / half(z)) ** n + abs((y - (t + b) / 2) / ((t - b) / 2)) ** n <= 1


# A wing by u, the way out from the middle: its leading and trailing edges and its underside. The tips rise to the height of the tail.
ROOT, TIP = 5, 20.5
lead = cached(curve((5, 14), (7, 12.2), (9.5, 10.4), (12, 9.6), (14, 10.6), (16, 13.8), (17.6, 19), (19, 27), (20.5, 38)))
trail = cached(curve((5, 27), (8, 25.6), (11, 25.6), (13, 27.2), (15.5, 30.8), (17.5, 34.8), (19.2, 38.8), (20.5, 42)))
under = cached(curve((5, 9.6), (9, 10), (13, 9.9), (17, 9.9), (20.5, 10.6)))
_out = [ROOT + (TIP - ROOT) * i / 30 for i in range(31)]
FORE, AFT = [(u, lead(u)) for u in _out], [(u, trail(u)) for u in _out]
# The last row of each flight feather, by its column out from the middle: the short secondaries, then the long primaries two and two.
QUILLS = dict(zip(range(5, 21), (26, 25, 26, 25, 26, 25, 26, 26, 27, 28, 31, 32, 35, 36, 39, 42)))


def off(edge, u, z):
    """How far (u, z) lies from an edge of the wing."""
    best = 1e9
    for (a, b), (c, d) in zip(edge, edge[1:]):
        t = max(0, min(1, ((u - a) * (c - a) + (z - b) * (d - b)) / ((c - a) ** 2 + (d - b) ** 2)))
        best = min(best, (u - a - t * (c - a)) ** 2 + (z - b - t * (d - b)) ** 2)
    return best ** .5


@cached
def pinion(u, z):
    """The underside and the top of the wing at u out and row z, and how far that is from its leading edge: thick where it is broad,
    round in front, thin behind."""
    ahead, behind = off(FORE, u, z), off(AFT, u, z) if z < trail(u) else 0
    broad = ahead + behind + .01
    s, t = ahead / broad, min(6.3, .5 * broad ** .95)
    f = (1 - ((.3 - s) / .3) ** 2) ** .5 if s < .3 else 1 - ((s - .3) / .7) ** 1.25
    low = under(u) + .8 * s + (1.7 * (1 - s / .3) ** 2 * min(1, t / 6) if s < .3 else 0)
    return low, low + 1.05 + max(0, t - 1.05) * f, ahead


def wings(x, y, z):
    u = abs(x - CX)
    if not ROOT <= u <= TIP or not lead(u) <= z < QUILLS[max(5, min(20, int(u + .5)))] + 1:
        return False
    low, high, _ = pinion(u, z)
    return low <= y <= high


# The tail: a fan one block thick, arched from side to side. How far it spreads at a row, and the last row of each of its columns.
spread = cached(curve((31, 3), (34, 3.7), (37, 5.8), (41, 9.9), (44, 10.5)))
FAN = (43, 43, 43, 43, 42, 42, 42, 41, 41, 40, 39)


def arch(u):
    return DECK + 2 - 1.9 * (u / 10) ** 2


def tail(x, y, z):
    u = abs(x - CX)
    return u <= spread(z) and TAIL + 1 <= z < FAN[min(10, int(u + .5))] + 1 and arch(u) - 1 <= y <= arch(u)


# ---- the plumage ---------------------------------------------------------------------------------------------------------

# The rows where the wing's small and great coverts end, by u.
small = cached(curve((5, 18.4), (9, 16.4), (12, 15.4), (14, 15.4), (16, 16.4), (17, 18)))
great = cached(curve((5, 22.6), (9, 20.6), (12, 20), (14, 20.6), (16, 22), (17, 23)))


def quills(c, z):
    """The top of a wing at column c out: the plain mantle, two rows of coverts with pale edges, and the flight feathers in long stripes."""
    if c < 18 and z <= great(c):
        if z == int(great(c)) or z == int(small(c)):
            return "pale"
        return "mantle" if z < small(c) else "covert"
    return "vane" if c % 2 else "covert"


def bars(x, y, z):
    """Cream, barred with brown at every third row: a short bar high on each flank of the breast, and whole hoops from there aft."""
    return "spruce" if z % 3 == 0 and (z > 17 or z == 15 and y > 4) else "sandstone"


# The side of the head from row 3 aft, a string for each height from the top: H the hood, W the white cheek, M the mustache, and C the cream
# of the breast, which runs on forward under the chin.
FACE = {9: "HHHHHHHHHH", 8: "WWMMMWWCCC", 7: "WWMMMWWCCC", 6: "WWWMMWWCCC"}


def face(x, y, z):
    u = abs(x - MID)
    if y > 9:
        return "hood"
    mark = FACE.get(y, "C" * 10)[z - 3]
    if u < 3 and z == 3:
        return "white_wool"
    return "hood" if mark in "HM" else "white_wool" if mark == "W" else "sandstone"


def plumage(x, y, z):
    """The body aft of the head, the wings and the tail: slate above, barred cream below, and a cream edge along the end of the tail."""
    if z < 12 and abs(x - MID) < 6:
        return face(x, y, z)
    c = abs(x - MID)
    u = min(TIP - .1, c)
    if u > ROOT and lead(u) - 1 <= z + .5 <= QUILLS[min(20, c)] + 1 and y > 7.4:
        low, high, ahead = pinion(u, z + .5)
        if y + .5 > low + .36 * (high - low) or y + .5 > low - .6 and (high - low < 1.7 or ahead < 1.2):
            feather = quills(c, z)
            return "covert" if feather == "mantle" and y <= DECK else feather      # a dark edge along the foot of the shoulders
        if y + .5 > low - .6:
            return "spruce" if z % 3 == 0 else "sandstone"
    if z > 36 and c < 3 and y <= DECK:      # the end of the body, round the jets
        return "sandstone"
    if z > 36 or y >= DECK and z > 30:
        k = FAN[min(10, c)] - z
        return "sandstone" if k == 0 else "vane" if k < 3 else "mantle" if k % 3 == 0 else "covert"
    return ("hood" if z < 13 else "vane") if y >= DECK - 1 else bars(x, y, z)


def both(ship, x, y, z, name, **props):
    """A cell to port and its reflection to starboard."""
    ship.set(x, y, z, name, **props)
    ship.set(SPAN - 1 - x, y, z, name, **{k: OPPOSITE[v] if v in ("east", "west") else v for k, v in props.items()})


# The beak, by height and row: how far it reaches either side of the middle.
BEAK = {(9, 3): 2, (8, 3): 2, (7, 3): 1, (6, 3): 1, (8, 2): 1, (7, 2): 1, (6, 2): 0, (8, 1): 0, (7, 1): 1, (6, 1): 0, (7, 0): 0}


def head(ship):
    """The falcon's face on the front of the body: the glazing of the bridge in her forehead, her eyes, her brows and her beak."""
    # the glazing, set flush in the forehead between dark posts
    for x in range(17, 24):
        for y in (10, 11):
            ship.set(x, y, 3, "canopy" if 17 < x < 23 else "hood")
        ship.set(x, 12, 3, "hood")
    # the eyes: black, in amber rings that glow after dark; the rings are jack-o'-lanterns, each with its face hidden against the block aft of it
    for z in (5, 6):
        for y in (11, 12):
            both(ship, 15, y, z, "black_concrete")
        both(ship, 15, 10, z, "jack_o_lantern", facing="south")
    for y in (11, 12):
        both(ship, 15, y, 7, "jack_o_lantern", facing="south")
    both(ship, 16, 11, 4, "jack_o_lantern", facing="south")
    for y in (10, 12):
        both(ship, 16, y, 4, "hood")
    # the brows: a lid over each eye that comes down lower toward the beak
    for z in (5, 6, 7, 8):
        both(ship, 15, 13, z, "hood")
    both(ship, 15, 12, 5, "deepslate_tile_slab", type="top")
    both(ship, 16, 12, 5, "black_concrete")
    # the mustache under each eye, drawn to a clean end
    for z in (6, 7):
        both(ship, 16, 6, z, "hood")
    # the beak: a yellow cere set into the white of the face, a ridge that curves over, and a black hook hanging clear of the lower bill
    for y in (5, 6, 7, 8):
        for x in (17, 23):
            ship.remove(x, y, 3)
            if y > 5:
                ship.set(x, y, 4, "white_wool")
    for (y, z), wide in BEAK.items():
        for x in range(MID - wide, MID + wide + 1):
            ship.set(x, y, z, "yellow")
    for y in (6, 7):
        both(ship, 18, y, 3, "white_wool")
    for a, y, z in ((1, 9, 2), (0, 9, 2), (0, 8, 0)):
        both(ship, MID - a, y, z, "bamboo_stairs", facing="south")
    both(ship, 19, 8, 1, "bamboo_stairs", facing="east")
    for z in (1, 2):
        both(ship, 19, 6, z, "bamboo_stairs", facing="east", half="top")
    ship.set(MID, 6, 0, "black")
    ship.set(MID, 5, 0, "deepslate_tile_stairs", facing="south", half="top")


def legs(ship, own):
    """Barred thighs on the flanks, drawing in to yellow feet on the ground: three toes forward and one back, clawed in black."""
    thick = curve((1, .8), (2, 1.2), (4, 2.2), (6, 2.9), (7, 2.6), (8.2, 1))

    def thigh(x, y, z):
        return 1 <= y <= 8 and ((abs(x - CX) - 6.5) / thick(y)) ** 2 + ((z - 16 - .25 * y) / (thick(y) * 1.35)) ** 2 <= 1
    form(ship, thigh, (0, 1, 10), (SPAN - 1, 8, 24), lambda x, y, z: "spruce" if y in (3, 5) else "sandstone", about=CX, hollow=False,
         keep=lambda x, y, z: (x, y, z) not in own)
    foot = {(13, z) for z in range(12, 19)} | {(x, z) for x in (11, 15) for z in (13, 14)} | {(x, z) for x in (12, 14) for z in (14, 15)}
    for x, z in sorted(foot):
        both(ship, x, 0, z, "yellow")
    for x, z in ((13, 11), (11, 12), (15, 12)):
        both(ship, x, 0, z, "deepslate_tile_stairs", facing="south")
    both(ship, 13, 0, 19, "deepslate_tile_stairs", facing="north")
    for z in (15, 16):
        both(ship, 13, 1, z, "yellow")


# ---- aboard --------------------------------------------------------------------------------------------------------------

def across(x):
    """The column that lies as far to starboard as x does to port."""
    return SPAN - 1 - x


def bulkhead(ship, trunk, z, y0, y1, name="spruce_planks", post="stripped_dark_oak_log", foot="dark_oak_planks", x0=0, x1=SPAN):
    """A wall across the body at a row: a darker course along its foot and a post at every fourth column."""
    for y in range(y0, y1 + 1):
        plan = {(x, r) for x, r in trunk.level(y) if r == z and x0 <= x <= x1}
        lay(ship, plan, y, lambda x, y, z: post if (x - MID) % 4 == 2 else foot if y == y0 else name)


def decks(ship, trunk):
    """The floors in the body, the stairs between them and the walls that part its rooms."""
    def part(y, z0, z1, where=lambda x, z: True):
        return {(x, z) for x, z in trunk.level(y) if z0 <= z <= z1 and where(x, z)}

    # the breast, the crop two steps up before it, and the hold one step up behind
    lay(ship, part(LOWER, 10, 26), LOWER, "birch_planks")
    lay(ship, part(CROP, 5, 9), CROP, "birch_planks")
    lay(ship, part(HOLD, ARCH, 32), HOLD, "spruce_planks")
    flight(ship, 19, LOWER + 1, 11, "north", 2, "birch_stairs", wide=3)
    # the story above: the captain's cabin, a gallery to starboard of the engine and a landing aft of it; to port the hall is open.
    # Over the steps to the crop the floor lies a block higher, for headroom
    lay(ship, part(UPPER, 10, 26, lambda x, z: x > 21 or not WALL < z < 24 and not (z < NECK and x > 18)), UPPER, "spruce_planks")
    lay(ship, {(x, 11) for x in (19, 20, 21)}, UPPER + 1, "spruce_planks")
    lay(ship, part(GLASS, ARCH, 34), GLASS, "spruce_planks")
    # the bridge, its steps down to the cabin and up to the deck
    lay(ship, part(BRIDGE, 4, 9) | {(x, 10) for x in (19, 20, 21)}, BRIDGE, "dark_oak_planks")
    lay(ship, plan_box(16, 24, 13, 25) | plan_box(19, 21, 12, 12), DECK,
        lambda x, y, z: "dark_oak_planks" if x in (16, 24) or z in (12, 13, 19, 25) else "spruce_planks", replace=True)
    lay(ship, plan_box(16, 18, 11, 12), DECK, "spruce_planks")
    flight(ship, 22, UPPER + 1, 11, "north", 2, "dark_oak_stairs", wide=2)
    flight(ship, 21, BRIDGE + 1, 10, "south", 2, "dark_oak_stairs", wide=3, under="soffit")
    for x in (19, 20, 21):
        ship.set(x, 14, 11, "hood")
    # from the hall up to the landing
    flight(ship, 24, LOWER + 1, 26, "west", 4, wide=2, under="soffit")

    bulkhead(ship, trunk, WALL, LOWER + 1, UPPER)
    bulkhead(ship, trunk, WALL, UPPER + 1, DECK - 1, "birch_planks")
    bulkhead(ship, trunk, ARCH, HOLD, GLASS)
    ship.clear((18, HOLD + 1, ARCH), (20, HOLD + 2, ARCH))
    flight(ship, 20, HOLD, ARCH, "south", 1, wide=3)
    bulkhead(ship, trunk, TAIL, GLASS, DECK - 1)
    bulkhead(ship, trunk, NECK, UPPER + 1, DECK - 1, "birch_planks", x0=19)
    # the after wall of the bridge: to port whole, to starboard the head of an arch over the steps down to the cabin
    bulkhead(ship, trunk, 10, UPPER + 1, DECK + 2, "birch_planks", x1=18)
    bulkhead(ship, trunk, 10, DECK + 1, DECK + 2, "birch_planks", x0=22)
    # an arch the full height of the wall at the foot of those steps, and shelves up both sides of them
    ship.clear((22, UPPER + 1, NECK), (23, DECK - 1, NECK))
    for x in (22, 23):
        ship.set(x, DECK, NECK, "stripped_dark_oak_log", axis="x")
    for y in (8, 9, 10):
        for x in (21, 24):
            ship.set(x, y, NECK, "stripped_dark_oak_log")
    for x in (22, 23, 24):
        ship.set(x, 8, 10, "spruce_planks")
    ship.set(24, BRIDGE, 10, "dark_oak_planks")
    for x, y in ((24, 8), (24, 9), (19, 9), (20, 9), (21, 9)):
        ship.set(x, y, 11, "bookshelf")
    for y in (10, 11):
        lay(ship, {(24, 10), (24, 11)}, y, "birch_planks")
    door(ship, 20, LOWER + 1, WALL, "south")
    door(ship, 24, UPPER + 1, WALL, "south", "dark_oak")


def nape(ship):
    """The back of the head, squared off to a wall two high over the deck, and the door from the bridge out through it."""
    for x in (16, 17, 18, 22, 23, 24):
        for y in (12, 13):
            if ship.at(x, y, NECK) is None or ship.at(x, y, NECK).endswith(("_stairs", "_slab")):
                ship.set(x, y, NECK, "hood")
    for x in (19, 21):
        for y in (12, 13):
            ship.set(x, y, NECK, "stripped_dark_oak_log")
    for x in (19, 20, 21):
        ship.set(x, 14, NECK, "hood")
    for x in (18, 22):
        ship.set(x, 14, NECK, "hull_lantern")
    # the wall's ends, closed up to the shoulders
    for x in (15, 16, 24, 25):
        for y in (12, 13):
            ship.set(x, y, NECK + 1, "hood")
        ship.set(x, 14, NECK + 1, "polished_tuff_stairs", facing="south")
    both(ship, 15, DECK, NECK + 1, "hood")
    # a locker on either hand at the head of the steps, for boots and oilskins
    both(ship, 18, DECK + 1, 11, "barrel", facing="east")
    both(ship, 17, DECK + 1, 11, "dark_oak_planks")
    door(ship, 20, DECK + 1, NECK, "south", "dark_oak")


def ports(ship):
    """Portholes at eye height, in the brown bars of the breast: a row under the wings for the cabin and the gallery, two lower down for the
    hall, and one before each thigh for the mess."""
    for x, y, z in ((14, 9, 15), (14, 9, 18), (14, 9, 21), (14, 9, 24), (13, 5, 21), (13, 5, 24), (14, 5, 13)):
        both(ship, x, y, z, "porthole")
    # the hull bulges in front of one of them, so it is cut back there, and filled out beside the last of the hall's to lie flush
    for x in (13, 27):
        ship.remove(x, 9, 21)
    both(ship, 13, 5, 25, "smooth_sandstone")


def glasshouse(ship):
    """The garden along her spine: a glass ridge over it, tall over the steps down from the deck and sinking toward the tail."""
    for x in range(16, 25):
        for z in range(GABLE + 1, TAIL):
            ship.remove(x, DECK, z)
    flight(ship, 19, GLASS + 1, 28, "north", 3, wide=3, under="soffit")
    flight(ship, 18, UPPER + 1, ARCH, "south", 1, wide=3)
    rise = curve((GABLE, 4.4), (27, 4.2), (29, 3.1), (31, 2.6), (TAIL + 1, 1.3))

    def ridge(x, y, z):
        return GABLE <= z <= TAIL + 1 and y >= 8 and (abs(x - CX) / 4.6) ** 2.3 + (max(0, y - DECK) / rise(z)) ** 2.3 <= 1
    form(ship, ridge, (16, DECK, GABLE), (24, HIGH, TAIL),
         lambda x, y, z: "dark_oak" if z == GABLE else "vane" if (z - GABLE) % 3 == 0 else "gray_stained_glass", about=CX)
    for x in (17, 23):
        ship.set(x, DECK, TAIL, "deepslate_tiles")
    for x, up in ((18, 1), (18, 2), (22, 1), (22, 2), (19, 3), (20, 3), (21, 3)):
        ship.set(x, DECK + up, GABLE, "gray_stained_glass")
    door(ship, 20, DECK + 1, GABLE, "south", "dark_oak")
    # a ledge and a rail on either side at the head of the steps
    both(ship, 18, DECK, GABLE + 1, "spruce_planks")
    both(ship, 18, DECK + 1, GABLE + 1, "railing")


def lofts(ship, pinions):
    """The rooms in the shoulders, ribbed under the wing and entered from the deck, each with a pair of panes ahead and a skylight let into the
    pale feather line. Returns the hollows of the wings aft of them, for the gas."""
    gas_rooms, rooms = [set(), set()], set()
    for x, y, z in pinions.room:
        side = min(x, across(x))
        if side == 5 and z <= 18 or z == 18 and 5 <= side <= 14:
            ship.set(x, y, z, "spruce_planks")
        elif side < 5 or z > 18:
            gas_rooms[x > MID].add((x, y, z))
        else:
            rooms.add((x, y, z))
    ribs(ship, rooms, (11, 14, 17))
    for flip in (False, True):
        at = across if flip else lambda x: x
        inward = "west" if flip else "east"
        for y in (12, 13, 14):
            for z in (14, 15, 16):
                ship.set(at(15), y, z, "stripped_dark_oak_log" if z != 15 else "dark_oak_planks")
        door(ship, at(15), DECK + 1, 15, inward, "dark_oak", "right" if flip else "left")
        ship.set(at(15), DECK, 15, "dark_oak_planks")
        ship.set(at(14), DECK, 15, "dark_oak_stairs", facing=inward)
        for z in (14, 15, 16):
            ship.set(at(16), DECK + 3, z, "stripped_dark_oak_log" if z != 15 else "dark_oak_planks", **({"axis": "x"} if z != 15 else {}))
            for x in (15, 16):
                ship.set(at(x), DECK + 4, z, "polished_tuff_slab", type="bottom")
        for x in (8, 11):
            ship.set(at(x), DECK - 1, 13, "porthole")
        for x in (8, 9):
            ship.set(at(x), DECK + 1, 10, "canopy")
        for x in (8, 9, 10):
            ship.remove(at(x), DECK + 5, 15)
            ship.set(at(x), DECK + 4, 15, "light_gray_stained_glass")
        ship.remove(at(10), DECK + 5, 16)
        ship.set(at(10), DECK + 4, 16, "polished_deepslate")
        # the wing's root, made whole under the floor and the after wall, and closed where it ends
        for z in (16, 17, 18):
            ship.set(at(14), DECK - 1, z, "spruce_planks")
        ship.set(at(14), DECK - 1, 25, "polished_deepslate")
        # a shelf across the fore end
        lay(ship, {(at(x), 11) for x in range(7, 11)}, DECK, "dark_oak_planks")
    return gas_rooms


def engine_hall(ship):
    """The engine with its controls forward, its bunker beside it, its ducts running aft under the garden, the jets and the funnel."""
    drive(ship, "steam_engine_medium", 19, LOWER + 1, CONTROLS)
    store(ship, "steam", 25, LOWER + 1, 21, "west")
    run = [(17, 5, 24)] + [(17, 6, z) for z in range(24, 28)] + [(17, 7, z) for z in range(27, 33)] + [(18, 7, 32)] \
        + [(x, 7, 33) for x in range(17, 24)] + [(20, 8, 33), (20, 8, 34), (20, 9, 34), (20, 9, 35), (20, 10, 35)] \
        + [(x, 10, 36) for x in range(18, 23)]
    duct(ship, "steam", run, replace=True)
    for x, side in ((16, "west"), (24, "east")):
        jet(ship, "steam", x, 7, 33, side, replace=True)
    both(ship, 17, 7, 34, "smooth_sandstone")                       # whole abaft them, for a stair would let the sky in beside each
    for x in (18, 22):
        jet(ship, "steam", x, 10, 37, "south", replace=True)
    funnel(ship, 20, DECK, 16, 22, wall="black", band="brass", lip="slim", collar="deepslate_tiles")


def ramps(ship):
    """A door out of the hold on each side, the boarding ramp below it, and a rope ladder beside that for when she lies in a dock."""
    for x, out in ((14, "west"), (26, "east")):
        d = DIRECTIONS[out][0]
        ship.set(x, HOLD, 28, "spruce_planks")
        door(ship, x, HOLD + 1, 28, OPPOSITE[out])
        ship.set(x, HOLD + 1, 29, "smooth_sandstone")               # the wall beside it, down to the sill, where the hull rounds in
        ship.set(x + d, HOLD, 28, "ramp", facing=out)
        ladder(ship, x + d, 0, HOLD + 1, 29, out)                   # from the step before the door down to the ground


# ---- the fittings ----------------------------------------------------------------------------------------------------------

def hang(ship, *cells):
    """Lamps that hang from whatever is above them."""
    for cell in cells:
        ship.put(*cell, "lamp", hanging="true")


def ribs(ship, room, rows):
    """Beams that follow the ceiling of a room at the given rows."""
    top = {}
    for x, y, z in room:
        if z in rows:
            top[(x, z)] = max(y, top.get((x, z), y))
    for (x, z), y in top.items():
        ship.set(x, y, z, "stripped_dark_oak_log", axis="x")


def bench(ship, cells, y, back, wood="dark_oak"):
    """A row of stairs to sit on, their backs toward `back`."""
    for x, z in cells:
        ship.put(x, y, z, f"{wood}_stairs", facing=back)


def rug(ship, x0, x1, z0, z1, y, edge="brown_carpet", middle="white_carpet"):
    """A carpet with a border, wherever its cells are free."""
    plan = plan_box(x0, x1, z0, z1)
    lay(ship, plan, y, lambda x, y, z: edge if x in (x0, x1) or z in (z0, z1) else middle)


def fit_bridge(ship, trunk):
    """The helm at the glazing with a seat on either side, the log books to port and lockers to starboard, all lined with wood inside the hood."""
    y = BRIDGE + 1
    ribs(ship, {cell for cell in trunk.room if cell[1] > y}, (7,))
    lay(ship, {(x, z) for x, z in trunk.level(14) if z < 11}, 14, "spruce_planks")
    lay(ship, {(x, z) for x, z in trunk.level(13) if z == 4 or z < 10 and x in (16, 24) or z == 5 and x in (17, 23)}, 13, "birch_planks")
    # wood over the backs of the eyes, and a beam above the glazing
    for up in (10, 11):
        both(ship, 16, up, 5, "stripped_dark_oak_log")
        both(ship, 17, up, 4, "dark_oak_trapdoor", facing="east", open="true")
    for z in (6, 7):
        for up in (10, 11):
            both(ship, 16, up, z, "dark_oak_trapdoor", facing="east", open="true")
    for z in (6, 7, 8, 9):
        both(ship, 16, 12, z, "stripped_dark_oak_log", axis="z")
    both(ship, 17, 12, 5, "dark_oak_trapdoor", facing="east", open="true")
    for x in range(17, 24):
        ship.set(x, 12, 4, "stripped_dark_oak_log", axis="x")
    bridge(ship, 20, y, 5, telegraph=1, chart=(18, y, 5), panel=(17, y + 1, 9, "north"))
    for x in (17, 23):
        ship.put(x, y, 7, "seat", facing="north")
    hang(ship, (18, 13, 7), (22, 13, 7))
    for z in (6, 7, 8, 9):
        ship.put(20, y, z, "yellow_carpet")
    ladder(ship, 22, CROP + 1, BRIDGE, 4, "south")
    ship.put(17, 12, 9, "bell", facing="north")
    for z in (8, 9):
        for up in (0, 1):
            ship.put(24, y + up, z, "barrel", facing="west")
            ship.put(16, y + up, z, "bookshelf")


def fit_mess(ship):
    """The crop: a larder. The breast: a long table to port, the galley to starboard."""
    for x, z, what in ((18, 5, "melon"), (18, 6, "hay"), (22, 6, "barrel")):
        ship.put(x, 6, z, what)
    for x, side in ((17, "east"), (23, "west")):
        for z in (7, 8, 9):
            ship.put(x, 6, z, "barrel", facing=side)
            if z > 7:
                ship.put(x, 7, z, "barrel", facing=side)
    hang(ship, (20, 8, 7), (17, 6, 14), (22, 6, 14))
    for x, side in ((16, "west"), (17, "east")):
        ship.put(x, 4, 13, "dark_oak_stairs", facing="south", half="top")
        ship.put(x, 4, 14, "dark_oak_slab", type="top")
        ship.put(x, 4, 15, "dark_oak_stairs", facing="north", half="top")
    for z in (13, 14, 15):
        ship.put(15, 4, z, "spruce_stairs", facing="west")
        ship.put(18, 4, z, "spruce_stairs", facing="east")
    ship.put(16, 5, 14, "candle", candles=3)
    for z, what in ((13, "barrel[facing=west]"), (14, "smoker[facing=west]"), (15, "furnace[facing=west]"), (16, "crafting_table")):
        ship.put(25, 4, z, what)
    # a copper hood over the stove
    for z in (14, 15):
        ship.put(25, 6, z, "waxed_cut_copper_stairs", facing="east", half="top")
    ship.put(24, 4, 12, "barrel", facing="up")
    ship.put(16, 4, 12, "barrel", facing="up")
    # beams under the ceiling, and a rug down the middle
    for z in (13, 16):
        for x in range(14, 27):
            if ship.at(x, 6, z) is None:
                ship.put(x, 6, z, "dark_oak_slab", type="top")
    rug(ship, 20, 23, 13, 16, 4)
    # a board to throw at, a long throw from the larder's steps
    ship.set(23, 5, WALL, "target")


def fit_cabin(ship):
    """The captain's cabin: his bed in the neck, a desk under a window into the engine hall, a couch by the starboard side."""
    y = UPPER + 1
    for x in (17, 18):
        bunk(ship, x, y, 12, "north", "yellow")
    ship.put(16, y, 11, "barrel", facing="up")
    ship.put(16, y + 1, 11, "candle", candles=2)
    for x in (18, 19, 20):
        ship.set(x, y + 1, WALL, "minecraft:glass")
        ship.put(x, y, 16, "dark_oak_slab", type="top")
    ship.put(19, y, 15, "dark_oak_stairs", facing="north")
    ship.put(17, y, 16, "lectern", facing="north")
    for x in (15, 16):
        for up in (0, 1, 2):
            if (x, y + up, 16) not in ship.cells:
                ship.put(x, y + up, 16, "bookshelf")
    ship.put(21, y, 16, "cartography_table")
    bench(ship, [(25, 14), (25, 15)], y, "east")
    ship.put(25, y, 13, "chest", facing="west")
    hang(ship, (20, 10, 14))
    rug(ship, 18, 22, 13, 15, y)


def fit_lofts(ship):
    """The port shoulder: four bunks round a rug, and a bench under the window. The starboard one: the workshop, its tables under the window, a
    stack of timber, and a clear run of the after wall for the crew's own machines."""
    y = DECK
    for z in (13, 15, 17):
        bunk(ship, 7, y, z, "west", "white")
    bunk(ship, 10, y, 17, "east", "white")
    for x, z in ((7, 12), (6, 14), (6, 16)):
        ship.put(x, y, z, "barrel", facing="up")
        ship.put(x, y + 1, z, "candle", candles=1)
    rug(ship, 9, 12, 14, 16, y)
    ship.put(13, y, 17, "chest", facing="north")
    ship.put(10, y, 12, "dark_oak_slab", type="top")
    bench(ship, [(8, 12), (9, 12)], y, "north")
    for x in (10, across(10)):
        ship.put(x, 15, 13, "chain")
        hang(ship, (x, 14, 13))
    for x, what in ((10, "crafting_table"), (9, "stonecutter[facing=south]"), (8, "smithing_table")):
        ship.put(across(x), y, 12, what)
    for x, what in ((13, "barrel[facing=north]"), (12, "barrel[facing=north]"), (11, "loom[facing=north]")):
        ship.put(across(x), y, 17, what)
    ship.put(28, y, 13, "grindstone", face="floor", facing="west")
    for x, up in ((33, 0), (34, 0), (34, 1)):
        for z in (15, 16, 17):
            ship.put(x, y + up, z, "stripped_spruce_log", axis="z")
    rug(ship, 29, 31, 14, 16, y, middle="brown_carpet")


def fit_hall(ship):
    """The engine hall: gauges and a furnace by the controls, stores under the landing, and over it the gallery with the engineer's desk."""
    for x in (17, 18, 23):
        ship.put(x, 5, WALL + 1, "panel", facing="south")
    ship.put(15, 4, WALL + 1, "barrel", facing="up")
    ship.put(16, 4, WALL + 1, "blast_furnace", facing="south")
    hang(ship, (23, 10, 20), (17, 10, 19), (17, 10, 25), (20, 6, 25), (23, 6, 19))
    rails(ship, [(22, z) for z in range(18, 24)] + [(21, 23)] + [(x, 24) for x in range(14, 20)], UPPER + 1)
    # stores and a workbench under the landing, and more stores where the stair comes down
    for x, y in ((15, 4), (16, 4), (15, 5)):
        ship.put(x, y, 26, "barrel", facing="north")
    ship.put(17, 4, 26, "crafting_table")
    ship.put(22, 4, 25, "barrel", facing="west")
    ship.put(22, 4, 26, "hay")
    # brass pipes along the walls, from the gauges aft
    for z in range(18, 27):
        ship.put(14, 6, z, "conduit")
        ship.put(24, 10, z, "conduit")
    # the engineer's desk on the gallery, under a gauge
    ship.put(25, 8, 20, "lectern", facing="west")
    ship.put(25, 8, 21, "barrel", facing="up")
    ship.put(25, 9, 21, "candle", candles=2)
    ship.put(25, 9, 19, "panel", facing="west")
    # a bush at the end of the gallery, where the garden begins
    ship.put(25, 8, 26, "clay")
    ship.put(25, 9, 26, "flowering_azalea")
    ship.put(25, 8, 25, "dark_oak_trapdoor", facing="north", half="bottom", open="true")
    # the landing: a bench and a rug
    bench(ship, [(15, 25), (15, 26)], UPPER + 1, "west")
    rug(ship, 16, 19, 25, 26, UPPER + 1, middle="brown_carpet")


def fit_hold(ship):
    """Cargo across the after end; the floor and the forward wall are left clear for the crew's own chests."""
    y = HOLD + 1
    for x, up in ((19, 0), (20, 0), (21, 0), (18, 1), (19, 1), (20, 1), (21, 1), (22, 1)):
        ship.put(x, y + up, 31, "barrel", facing="north")
    for up in (0, 1):
        ship.put(17, y + up, 30, "hay")
        ship.put(23, y + up, 30, "barrel", facing="north")
    hang(ship, (20, 7, 29))


def fit_garden(ship):
    """Sixteen beds under the glass, either side of the way, lamps and azalea hung over them, and a potting bench across the far end."""
    y = GLASS + 1
    for flip in (False, True):
        at = across if flip else lambda x: x
        ship.put(at(18), y, 33, "composter")
        ship.put(at(17), y, 33, "barrel", facing="up")
        ship.put(at(19), y, 33, "spruce_slab", type="top")
        plan = {(at(x), 29) for x in (16, 17)} | {(at(x), z) for x in (17, 18) for z in (30, 31, 32)}
        garden(ship, plan, y, rim="spruce_trapdoor", blooms=[(at(16), 29, "allium"), (at(17), 32, "cornflower" if flip else "oxeye_daisy")])
        ship.set(at(18), y, 29, "spruce_planks")                    # the corner where the bed widens, which a board would close on one side only
    ship.put(20, y, 33, "barrel", facing="up")
    for x in (18, 22):
        for z in (28, 31):
            hang(ship, (x, DECK + 1, z))
        ship.put(x, DECK + 1, 29, "flowering_azalea_leaves")


def fit_deck(ship):
    """A bench with its back to the warm funnel, bushes either side of the bridge door, and rails where the wings fall away."""
    y = DECK + 1
    bench(ship, [(19, 20), (20, 20), (21, 20)], y, "south", "spruce")
    for flip in (False, True):
        at = across if flip else lambda x: x
        ship.put(at(17), y, 13, "clay")
        ship.put(at(17), y + 1, 13, "flowering_azalea")
        ship.put(at(17), y, 14, "dark_oak_trapdoor", facing="south", half="bottom", open="true")
        ship.put(at(18), y, 13, "dark_oak_trapdoor", facing="west" if flip else "east", half="bottom", open="true")
        ship.put(at(18), y, 23, "clamp")
        # a lamp at either side of each loft's door, and a bench along the wall
        hang(ship, (at(16), y + 1, 14), (at(16), y + 1, 16))
        bench(ship, [(at(16), 17), (at(16), 18)], y, "east" if flip else "west", "spruce")
        ship.set(at(15), y, 24, "deepslate_tiles")
        ship.set(at(16), y, GABLE, "dark_oak_planks")
        for x, z, up in ((15, 21, 1), (15, 22, 1), (15, 23, 1), (15, 24, 1), (15, GABLE, 0), (16, GABLE, 1)):
            rails(ship, [(at(x), z)], y + up)
    # a skylight over the captain's desk
    for x in (19, 20, 21):
        ship.set(x, DECK, 15, "canopy")


def finery(ship):
    """What she wears: her name between the jets, running lights on her wing tips and tail, lamps in her claws and along her wings."""
    ship.put(20, 10, 38, "nameplate", facing="south")
    for x, colour in ((0, "red_light"), (SPAN - 1, "green_light")):
        ship.set(x, DECK + 1, LENGTH - 2, colour)
    ship.put(MID, DECK + 2, LENGTH - 1, "white_light")
    for x in (13, 27):
        ship.put(x, 1, 14, "hull_lantern")
    for x, z in ((8, 16), (5, 20), (2, 29), (12, 41), (16, 42)):
        for at in (x, across(x)):
            ship.put(at, 1 + max(b for a, b, c in ship.cells if (a, c) == (at, z)), z, "lantern")
    peak = max(b for a, b, c in ship.cells if (a, c) == (MID, GABLE))
    ship.set(MID, peak, GABLE, "dark_oak_planks")
    ship.put(MID, peak + 1, GABLE, "flag")


# ---- the ship ------------------------------------------------------------------------------------------------------------

def build(steam=False):
    ship = Ship("brig_cutter", "brig", (SPAN, HIGH, LENGTH))
    everything = (0, 0, 0), (SPAN - 1, HIGH, LENGTH - 1)
    trunk = form(ship, body, *everything, plumage, about=CX)
    own = trunk.skin | trunk.room
    pinions = form(ship, lambda x, y, z: body(x, y, z) or wings(x, y, z) or tail(x, y, z), *everything, plumage, about=CX,
                   keep=lambda x, y, z: (x, y, z) not in own)
    head(ship)
    legs(ship, own)

    decks(ship, trunk)
    nape(ship)
    ports(ship)
    glasshouse(ship)
    bags = lofts(ship, pinions)
    engine_hall(ship)
    ramps(ship)
    fit_bridge(ship, trunk)
    for fit in (fit_mess, fit_cabin, fit_lofts, fit_hall, fit_hold, fit_garden, fit_deck, finery):
        fit(ship)

    gas(ship, bags, 6.0)
    light(ship)
    return finish(ship)
