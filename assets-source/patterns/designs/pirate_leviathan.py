"""The Leviathan: the pirate flagship, an angler-fish as big as a street, with a lamp on a rod over her open jaws.

She is black stone and gunmetal below, with bars of teal across a dark back, and her ribs stand out in bone between the guns. Her gums are
raw red, the fangs of each jaw close on the gaps of the other, and her eyes burn on either side of the bridge windows. A torn purple sail on
tall spines runs down her back, and her tail and flukes are webbed alike, with a green light on every ray where the black turns to bone; a
black flipper lies along each side. Two torn gasbags are lashed along her flanks in hoops that go round her back, with the skull sewn on and
a net over the next length, and three pairs of ribs reach up to grip them. Her trophies hang under the bags: the bows of two clippers, and
the cages. The mast of another ship still stands where it went in.

Boarders come in by the mouth: her tongue is a gangway between the teeth, with two guns at its tip, and leads through the gullet to the gun
deck. There the broadside stands, four guns a side, round an open well with a bar and the crew's bunks aft of it. The well looks down into
the fighting pit in the hold, between the cells behind her teeth and the powder and stores. From the ground a rope ladder climbs her jaw to
port, past the great fang and down into the maw under the tongue, where a crimson door leads in between the cells.

Over the gun deck, under the ribs of her back, lies the pirate king's hall, with the long table, and his throne on the hoard; his cabin is
behind it. Three steps lead up from the hall to the bridge in her brow, between the eyes, with the heads of his enemies in a case of glass
under its floor; there a ladder climbs through a hatch to the top of her head and the lure. Her heart is the aether engine, bound in chains
in a room two decks high, with a gallery round it; the armorer works in the tail behind it, over the ducts that run to the jets. Each deck
has a floor of its own, her ribs show on the walls, and the doors between her rooms stand in frames of bone."""
from shipkit import *

CX, MID = 19.5, 19                               # the ship's middle, and its middle column
WIDE = 9.0                                       # the height at which she is broadest
HOLD, GUNS, HALL, BROW = 2, 8, 14, 17            # the floors, from the hold up to the bridge
MAW, CELLS, STORES = 17, 22, 33                  # the door to her mouth, the bars of the cells, and the first row of the stores
ENGINES, DEN = 41, 53                            # the bulkheads of the engine room and of the armorer's den
THRONE = 38                                      # the bulkhead behind the throne
BATTERY, RIBS = (24, 30, 36, 42), (21, 27, 33, 39, 45, 51)    # the rows of the broadside guns, and of the ribs between them
HOOPS = (27, 39, 51, 60)                         # the rows of the hoops round the gasbags; the first three stand over a rib, which grips the bag
SKULL = (".XXXXX.", "XXXXXXX", "X..X..X", "X..X..X", "XXX.XXX", ".XXXXX.", ".X.X.X.")    # her mark, from the crown down, bow to stern
RAIL = "birch_fence"                             # every rail aboard, as pale as bone
LOOT = ("ochre_froglight", .14), ("raw_gold_block", .34), ("gilded_blackstone", .5), ("brass", .8), ("yellow", 1)    # the hoard

# Her lines over real z: the back, the belly, half the width below and above WIDE, the lower lip and the upper lip.
BACK = curve((3.5, 18.4), (4.6, 20.4), (7, 22.3), (11, 23.7), (16, 24), (24, 22.9), (34, 21), (44, 19), (52, 17), (60, 14.6), (66, 13.2), (72, 12.6))
BELLY = curve((0, 3.4), (1, 2.2), (3, 1), (6, .3), (11, 0), (28, 0), (42, .4), (50, 1.5), (56, 3.7), (62, 6.1), (68, 7.5), (72, 8))
AFT = (22, 13.7), (30, 13.5), (40, 12.7), (48, 11.1), (54, 8.9), (60, 6.4), (66, 4.6), (72, 3.6)
LOW = curve((0, 4.6), (1, 6.7), (3, 9.2), (6, 11.4), (10, 13), (15, 13.6), *AFT)
HIGH = curve((3.5, 1.5), (4.5, 5.6), (6.5, 9), (9.5, 11.6), (14, 13.1), (18, 13.6), *AFT)
JAW = curve((0, 5.2), (3, 5.1), (12, 5.1), (16, 5.6), (19, 7))
LIP = curve((3.5, 17), (8, 16.7), (13, 16), (17, 14.4), (20, 12.4))
EYE = CX - 8.9, 19, 8.3                          # the middle of her port eye
GUM = "nether_wart_block", "red_nether_brick_stairs", "red_nether_brick_slab"    # her gums, whole, stair and slab
# her fangs, on each jaw from the middle of the bow to the hinge: the step along the rim, the row of the point, the rows of the shorter
# columns before it and after it, nearest first, and of the one behind it
FANGS_BELOW = (2, 8, (2,), (1,), 0), (6, 9, (1,), (2,), 0), (10, 14, (6, 2), (4, 1), 3), (16, 11, (4, 1), (2,), 0), (20, 11, (3, 1), (), 0)
FANGS_ABOVE = (0, 13, (), (2,), 0), (4, 12, (1,), (2,), 0), (8, 7, (3, 1), (5, 2), 3), (12, 11, (1,), (2,), 0), (16, 9, (3, 1), (2,), 0)
WHOLE = ("_planks", "blackstone", "andesite", "_bricks", "_tiles", "_block", "shroomlight", "froglight", "plating", "armour_plate", "terracotta",
         "sculk", "prismarine", "_wood", "_log", "_wool")    # what the names of her whole blocks end in
_rows = {}


def build(steam=False):
    ship = Ship("pirate_leviathan", "dreadnought", (39, 34, 82), unlock="npc")
    body = form(ship, fish, (4, 0, 0), (34, 24, 72), hide, about=CX)
    jaws(ship, body)
    eyes(ship, body)
    battery(ship, body)
    ribs(ship, body)
    marks(ship, body)
    side_fin(ship)
    fluke(ship)
    prow(ship)
    both_sides(ship)
    other_prow(ship)
    tongue(ship)
    way_up(ship)
    lure(ship)
    spines(ship, body)
    tail(ship)
    bags = [bag(ship, side) for side in (-1, 1)]
    hangings(ship)
    broken_mast(ship, body)
    hull = set(ship.cells)                       # all of her but the rooms
    decks(ship, body)
    engine_room(ship, body)
    hold(ship, body)
    gun_deck(ship, body)
    great_hall(ship, body)
    kings_cabin(ship, body)
    bridge_in_the_brow(ship, body)
    den(ship, body)
    lighten(ship, hull)
    gas(ship, [b.room for b in bags], 1.26)
    light(ship)
    return finish(ship)


# ---- her body --------------------------------------------------------------------------------------------------------------

def row(z):
    if z not in _rows:
        _rows[z] = BACK(z), BELLY(z), LOW(z), HIGH(z), JAW(z), LIP(z), LOW(z - 1.4) - 2.1 if z > 1.9 else 0
    return _rows[z]


def flesh(x, y, z):
    """Whether a point is inside her, mouth and all: the long body, and the two mounds her eyes stand in."""
    if (abs(x - CX) - 7.9) ** 2 + (y - 18) ** 2 + (z - 10.8) ** 2 <= 17.6:
        return True
    if not 0 <= z <= 72 or y >= WIDE and z < 3.5:
        return False
    back, belly, low, high = row(z)[:4]
    u, v, p = (abs(x - CX) / high, (y - WIDE) / (back - WIDE), 2.3) if y >= WIDE else (abs(x - CX) / low, (WIDE - y) / (WIDE - belly), 2.7)
    return u ** p + v ** p <= 1


def mouth(x, y, z):
    """Whether a point is in her open mouth: the gape between the lips, and the bowl of the lower jaw."""
    d = abs(x - CX)
    if z > 21 or z > 20.5 - 4 * (d / 13) ** 2 - 3.5 * abs((y - 10) / 5) ** 2.5:
        return False
    jaw, lip, bowl = row(z)[4:]
    return jaw < y < lip - 1.2 * (d / 13) ** 2 or 3 < y <= jaw and d < bowl


def fish(x, y, z):
    return flesh(x, y, z) and not mouth(x, y, z)


def scatter(x, y, z):
    """A number from 0 to 1 for a cell, the same every time."""
    return (x * 73856093 ^ y * 19349663 ^ z * 83492791) % 997 / 997


def hide(x, y, z):
    """Her colors: raw red in the mouth, teal bars on a dark back that fade down her sides, gunmetal flanks, a belly of black stone, pleated
    under the throat."""
    c = (x + .5, y + .5, z + .5)
    side = min(x, 38 - x)                        # alike to port and starboard
    if z < 22:
        near = [(c[0] + a, c[1] + b, c[2] + d) for a in (-1, 0, 1) for b in (-1, 0, 1) for d in (-1, 0, 1)]
        if any(mouth(*n) for n in near) and all(flesh(*n) for n in near):
            roll = scatter(side, y, z)
            hot = z > 8 and roll < .2 and not mouth(c[0], c[1] + 1, c[2])    # magma burns, so there is none where somebody may tread
            return "shroomlight" if z > 5 and roll < .035 else "magma_block" if hot else "nether_wart_block"
    up = (c[1] - WIDE) / (BACK(c[2]) - WIDE)
    bar = (z - (MID - side) // 2) % 5 < 2        # mackerel bars, swept aft down her sides
    if z in HOOPS and y > 14:
        return "stripped_dark_oak_wood"
    if up > .62:
        return "dark_prismarine" if bar else "sculk"
    if up > .36:
        return "sculk" if bar else "polished_blackstone_bricks"
    if y < 4:
        return "polished_basalt[axis=z]" if 4 < z < RIBS[0] and side > 8 and side % 3 == 1 else "blackstone"
    return "polished_blackstone_bricks" if y == 6 else "deepslate_tiles"


def whole(ship, x, y, z):
    """Whether a cell holds a whole block."""
    return (ship.at(x, y, z) or "").endswith(WHOLE)


def bag(ship, side):
    """One of the two gasbags lashed along her flanks: a long torn sausage of black wool in wooden hoops, netted, and gripped from below by the
    ribs that stand under its hoops."""
    out = curve((21, 12.6), (32, 13.7), (46, 13), (65, 8.2))
    high = curve((21, 17), (32, 17.5), (46, 17.3), (65, 15.6))

    def share(z):
        t = (z - 21) / 44
        u = (.36 - t) / .36 if t < .36 else (t - .36) / .64
        return (1 - u ** 2.4) ** .5 if 0 <= t <= 1 else 0

    def inside(x, y, z):
        k = share(z)
        return k > .05 and (abs((x - CX) * side - out(z)) / (4.7 * k)) ** 2.2 + (abs(y - high(z)) / (4.9 * k)) ** 2.2 <= 1

    def canvas(x, y, z):
        return "stripped_dark_oak_wood" if z in HOOPS else "gray_wool" if y == 17 else "black_wool"
    lo, hi = (0, 17) if side < 0 else (21, 38)
    body = form(ship, inside, (lo, 11, 20), (hi, 24, 68), canvas, keep=lambda x, y, z: not flesh(x + .5, y + .5, z + .5))
    face = {(y, z): x for x, y, z in sorted(body.skin, reverse=side < 0)}    # her outer side, before it is torn
    edge = range(0, 7) if side < 0 else range(32, 39)
    slits = [(x, top - k, top - k, z + k // 2, z + k // 2) for x in edge for z, top, long in ((54, 20, 6), (57, 19, 4)) for k in range(long)]
    tatter(ship, body, percent=2, above=13, keep=HOOPS, rents=slits)
    for z, long in ((23, 1), (24, 2), (32, 1), (35, 2), (36, 1), (42, 1), (47, 2), (53, 3), (55, 5), (56, 2), (58, 3), (61, 4), (62, 2)):
        x = round(CX - .5 + side * (out(z) + 1.2))
        low = min((y for a, y, c in body.skin if (a, c) == (x, z)), default=None)
        for y in range(low - 1, max(low - 1 - long, 10), -1) if low else ():
            ship.put(x, y, z, "black_wool")

    # sewn into the side: patches of whatever cloth there was, and her mark in white between the first two hoops
    def sew(y, z, what):
        if (y, z) in face:
            ship.set(face[(y, z)], y, z, what)
    for z, y, what in ((55, 13, "brown_wool"), (30, 20, "brown_wool")):
        for a in range(3):
            for b in range(3 - (a == 2)):
                sew(y + b, z + a, what)
    for down, line in enumerate(SKULL):
        for k, mark in enumerate(line):
            sew(20 - down, HOOPS[0] + 3 + k, "white_wool" if mark == "X" else "black_wool")
    # the net between the next two hoops, and the ribs that reach up round the bag at three of its hoops
    for (y, z), x in face.items():
        if HOOPS[1] < z < HOOPS[2] and 13 < y < 21 and (x + side, y, z) not in ship.cells and whole(ship, x, y, z):
            ship.put(x + side, y, z, "net", facing="west" if side < 0 else "east")
    for z in HOOPS[:3]:
        at = next(x for x in (range(0, 19) if side < 0 else range(38, 19, -1)) if (x, 12, z) in ship.cells)
        for y in range(13, 19):
            to = face.get((y, z), at - side) + side
            for x in range(min(at, to), max(at, to) + 1) if (at - to) * side <= 0 else (to,):
                if (x, y, z) not in ship.cells and 0 <= x <= 38:
                    ship.set(x, y, z, "bone_block")
            at = to
        ship.set(at, 19, z, "quartz_stairs", facing="east" if side < 0 else "west", half="bottom")
    return body


def decks(ship, body):
    """Her floors, laid on the hull's own inside, each deck in its own: worn flagstones in the hold, smooth stone round the engine, spruce on the
    gun deck, brick in the den, crimson in the hall, dark oak in the cabin and on the bridge. Her ribs cross the hall and the gun deck as bands of
    bone."""
    def flags(x, y, z):
        roll = scatter(x, y, z)
        return "mossy_stone_bricks" if roll < .12 else "cracked_stone_bricks" if roll < .24 else "stone_bricks"

    def planks(name):
        return lambda x, y, z: "bone_block[axis=x]" if z in RIBS else name
    for y, z0, z1, what in ((HOLD, 14, ENGINES, flags), (HOLD, ENGINES + 1, 52, "polished_andesite"),
                            (GUNS, 17, DEN - 1, planks("spruce_planks")), (GUNS, DEN, 61, "polished_blackstone_bricks"),
                            (HALL, 17, THRONE, planks("crimson_planks")), (HALL, THRONE + 1, 47, "dark_oak_planks"),
                            (BROW, 5, 17, "dark_oak_planks")):
        lay(ship, {(x, z) for x, z in body.level(y) if z0 <= z <= z1}, y, what)


def first(body, y, z):
    """The first free column inside her port side."""
    return min(x for x, yy, zz in body.room if (yy, zz) == (y, z))


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 38 - x


def hang(ship, x, y, z, drop=0):
    """A lamp hung from the first ceiling over a cell, `drop` links of chain below it."""
    while (x, y + 1, z) not in ship.cells:
        y += 1
    for k in range(drop):
        ship.put(x, y - k, z, "chain")
    ship.put(x, y - drop, z, "lamp", hanging="true")


def bulkhead(ship, body, z, y0, y1, name="dark_oak_planks", post="stripped_spruce_wood"):
    """A wall across her inside, with posts."""
    for y in range(y0, y1 + 1):
        for x, zz in body.level(y):
            if zz == z and (x, y, z) not in ship.cells:
                ship.put(x, y, z, post if (x - MID) % 4 == 2 else name)


def doorway(ship, x, y, z, facing, wood="dark_oak"):
    """A door in a wall, framed in bone so that it shows in the dark."""
    for a in (x - 1, x, x + 1):
        for b in (y, y + 1, y + 2):
            ship.set(a, b, z, "bone_block", axis="x" if b == y + 2 else "y")
    door(ship, x, y, z, facing, wood)


def thread(points, steps=40):
    """The cells of a smooth line through points, joined face to face."""
    along = [curve(*[(i, p[k]) for i, p in enumerate(points)]) for k in range(3)]
    out = []
    for i in range((len(points) - 1) * steps + 1):
        cell = tuple(math.floor(f(i / steps)) for f in along)
        while out and sum(abs(b - a) for a, b in zip(out[-1], cell)) > 1:
            last = list(out[-1])
            k = max(range(3), key=lambda k: abs(cell[k] - last[k]))
            last[k] += 1 if cell[k] > last[k] else -1
            out.append(tuple(last))
        out.append(cell)
    return list(dict.fromkeys(out))


# ---- her head --------------------------------------------------------------------------------------------------------------

def recolour(ship, p, name):
    """Another material for a cell, in the shape it has."""
    block, props, _ = ship.cells[p]
    full, stairs, slab = name if isinstance(name, tuple) else family(name)
    if block.endswith("_stairs"):
        ship.set(*p, stairs, facing=props["facing"], half=props["half"])
    elif block.endswith("_slab"):
        ship.set(*p, slab, type=props["type"])
    else:
        ship.set(*p, full)


def fang(ship, rim, gum, at, tip, before, after, inward=0):
    """A fang on the rim of a jaw: one tall column at step `at` of the rim, from the gum to row `tip`, with shorter ones beside it along the rim,
    so that it narrows to its point. `before` and `after` are the rows of those columns, nearest first; `inward` is one behind it."""
    x, z = rim[at]
    step = 1 if tip > gum[x, z] else -1
    half = "bottom" if step > 0 else "top"

    def column(cell, root, rows, facing):
        for k in range(1, rows + 1):
            p = cell[0], root + k * step, cell[1]
            if p not in ship.cells:
                ship.set(*p, *(("quartz_stairs",) if k == rows else ("bone_block",)), **({"facing": facing, "half": half} if k == rows else {}))
    column((x, z), gum[x, z], abs(tip - gum[x, z]), "south" if z > 4 else "west")
    for way, rows in ((-1, before), (1, after)):
        for k, long in enumerate(rows, 1):
            if 0 <= at + way * k < len(rim):
                a, b = rim[at + way * k]
                aft = "south" if b < z else "north"
                column((a, b), gum[a, b], long, aft if b != z and (z > 4 or a == x) else "west" if a > x else "east")
    column((x + 1, z), gum[x, z], inward, "west")


def jaws(ship, body):
    """Two rows of fangs in raw gums, each closing on the gap between two of the other row: two great ones at the corners of each jaw, and
    short ones before the guns on the tongue, which fire between them."""
    lower, upper = {}, {}
    for x, y, z in body.skin:
        if z < 17 and y < 8:
            lower[x, z] = max(y, lower.get((x, z), 0))
        if z < 16 and 13 < y < 18:
            upper[x, z] = min(y, upper.get((x, z), 99))

    def rim(plan, last):
        """The outer edge of a jaw, from the middle of the bow round to the hinge on her port side."""
        front = {min((p for p in plan if p[0] == x), key=lambda p: p[1]) for x in range(MID + 1) if any(p[0] == x for p in plan)}
        flank = {min(p for p in plan if p[1] == z) for z in range(last) if any(p[1] == z for p in plan)}
        return sorted((p for p in front | flank if p[0] <= MID and p[1] < last), key=lambda p: math.atan2(MID - p[0], 14 - p[1]))
    for plan, last, fangs in ((lower, 17, FANGS_BELOW), (upper, 16, FANGS_ABOVE)):
        edge = rim(plan, last)
        for x, z in edge:
            recolour(ship, (x, plan[x, z], z), GUM)
        for one in fangs:
            fang(ship, edge, plan, *one)


def tongue(ship):
    """The gangway: her tongue, from the gullet out between the teeth, with a gun at either side of its tip."""
    half = curve((4.4, 1.4), (5, 3.2), (6.5, 4.5), (10, 5), (15, 4.4), (20.6, 3.6))
    top = curve((4.4, 9.6), (6, 10), (12, 10), (15, 9), (20.6, 9))
    for x in range(16, 23):
        for y in range(9, 14):
            for z in range(17, 21):
                if (x, y, z) in ship.cells:
                    ship.set(x, y, z, "bone_block")
    for x in range(17, 22):
        for y in range(9, 13 if 17 < x < 21 else 12):
            for z in range(17, 21):
                ship.remove(x, y, z)

    def inside(x, y, z):
        d = abs(x - CX) / half(z)
        return 4.4 <= z <= 20.6 and d <= 1 and top(z) - 2.3 * (1 - d * d) ** .5 <= y <= top(z)
    form(ship, inside, (13, 6, 4), (25, 10, 20), lambda x, y, z: "nether_wart_block" if x == MID else "crimson", hollow=False, about=CX)
    for x in range(17, 22):
        ship.set(x, GUNS, 20, "nether_wart_block" if x == MID else "crimson_planks")
    for x in (16, 22):
        ship.set(x, 9, 6, "crimson_planks")
        ship.set(x, 9, 7, "crimson_planks")
        gun(ship, x, 10, 6, "north")
    ship.put(MID, 10, 5, "clamp")


def way_up(ship):
    """The way aboard from the ground: a rope ladder to port, up her jaw to the gap behind the great fang, and steps down into her maw."""
    ladder(ship, 7, 0, 4, 8, "west")
    ship.set(10, 3, 8, "nether_wart_block")
    for x, y in ((10, 4), (11, 3)):
        ship.set(x, y, 8, "red_nether_brick_stairs", facing="west", half="bottom")


def horn(points, radii):
    """The inside test of a round horn through the points, its radius running through `radii` from root to tip, and the box it lies in."""
    line = [curve(*[(i, p[k]) for i, p in enumerate(points)]) for k in range(3)]
    thick = curve(*[(i * (len(points) - 1) / (len(radii) - 1), r) for i, r in enumerate(radii)])
    n = (len(points) - 1) * 12
    beads = [(*(f(i * (len(points) - 1) / n) for f in line), thick(i * (len(points) - 1) / n)) for i in range(n + 1)]

    def inside(x, y, z):
        return any((x - a) ** 2 + (y - b) ** 2 + (z - c) ** 2 <= r * r for a, b, c, r in beads)
    lo = [math.floor(min(b[k] - b[3] for b in beads)) for k in range(3)]
    hi = [math.ceil(max(b[k] + b[3] for b in beads)) for k in range(3)]
    return inside, lo, hi


def eyes(ship, body):
    """Two burning eyes with slit pupils, each deep in a black socket between her gums and a heavy brow."""
    ex, ey, ez = EYE

    def ball(x, y, z):
        return (x - ex) ** 2 + (y - ey) ** 2 + (z - ez) ** 2 <= 3.05 ** 2

    def iris(x, y, z):
        a, b, c = x + .5 - ex, y + .5 - ey, z + .5 - ez
        ahead, aside = -a * .2 - c * .98, a * .98 - c * .2
        if (ship.at(x, y, z) or "").endswith(("wart_block", "bone_block", "_stairs", "_slab")):
            return None
        if b > 2.2 or a > 1.6 and b > 1.2:       # behind the brow the socket closes over the ball
            return "blackstone"
        if ahead > 1.2 and abs(aside) < .6 and abs(b) < 2.4:
            return "black_concrete"
        return "ochre_froglight" if math.hypot(aside, b) < 2.1 and ahead > 0 else "shroomlight"
    for x, y, z in body.skin:
        near = (x + .5 - ex) ** 2 + (y + .5 - ey) ** 2 + (z + .5 - ez) ** 2 < 4.8 ** 2
        if near and x < MID and y > 16 and (x, y, z) in ship.cells and "wart" not in ship.at(x, y, z):
            recolour(ship, (x, y, z), "blackstone")
    form(ship, ball, (6, 14, 4), (15, 23, 13), iris, smooth=False, replace=True)
    ridge = (16.4, 20.6, 4.6), (13.6, 21.4, 4.9), (10.8, 22.6, 6.2), (8.2, 22.9, 8.6), (7, 21.4, 11.6), (7.4, 18.8, 14.2)
    brow, lo, hi = horn(ridge, (1, 1.45, 1.6, 1.45, 1.2, .8))
    form(ship, brow, lo, hi, lambda x, y, z: None if (x, y, z) in body.room or x > MID else "blackstone", hollow=False)


def bridge_in_the_brow(ship, body):
    """The bridge between her eyes, behind a visor of glass: the helm, and the king's chair on a rug behind it; to port the maps, to starboard the
    signal locker and the bell. A ladder goes up through a hatch to the top of her head, and a rail keeps the crew from falling into the hall."""
    up = BROW + 1
    for x, y, z in sorted(body.skin):
        if up <= y <= up + 2 and z < 7 and 14 <= x <= 24 and (x, y, z) in ship.cells and "bone" not in ship.at(x, y, z):
            ship.set(x, y, z, "canopy")
    for x in (16, 17, 21, 22):
        ship.set(x, up, 6, "polished_blackstone")
    bridge(ship, MID, up, 8, telegraph=2, panel=(17, up, 7), chart=(14, up, 12, "east"))
    ship.put(21, up, 7, "panel", facing="south")
    ship.put(MID, up, 11, "seat", facing="north")
    for x in range(16, 23):
        for z in (10, 11, 12):
            if (x, z) != (MID, 11):
                ship.put(x, up, z, "red_carpet" if 16 < x < 22 and z == 11 else "black_carpet")
    for z in range(13, 18):
        ship.put(MID, up, z, "red_carpet")
    ship.put(14, up, 13, "cartography_table")
    ship.put(12, up, 12, "dark_oak_stairs", facing="west")
    ship.put(11, up, 15, "lectern", facing="east")
    for x, y, z in ((10, up, 13), (10, up, 14), (10, up + 1, 14)):
        ship.put(x, y, z, "bookshelf")
    ship.put(10, up, 15, "barrel", facing="up")
    ship.put(10, up + 1, 15, "candle", candles=3, lit="true")
    for x, y, z in ((28, up, 13), (28, up, 14), (28, up + 1, 14), (28, up, 15), (28, up, 16)):
        ship.put(x, y, z, "barrel", facing="west")
    ship.put(28, up + 1, 15, "flag", facing="south")
    ship.put(28, up + 1, 16, "pennant", facing="south")
    flight(ship, 18, HALL + 1, 20, "north", 3, "polished_blackstone_stairs", wide=3, under="polished_blackstone")
    rails(ship, {(x, 17) for x in range(9, 30) if not 18 <= x <= 20}, up, RAIL)
    for x in (*both(12), *both(16)):
        hang(ship, x, up + 1, 14 if x in both(12) else 13)
    top = max(y for a, y, c in body.skin if (a, c) == (23, 14))
    for y in range(up, top):
        ship.set(23, y, 15, "dark_oak_log")
    ladder(ship, 23, up, top, 14, "north")
    ship.set(23, top + 1, 14, "warped_trapdoor", facing="south", half="bottom", open="false")
    ship.set(24, top, 14, "dark_prismarine_stairs", facing="west", half="bottom")
    ship.put(22, up + 1, 15, "bell", facing="west")


def lure(ship):
    """The lure on its long rod: a round green lamp over the brow, under a black cap, with the searchlight hung below it."""
    rod = thread([(19.5, 23.5, 19.5), (19.5, 28, 17.5), (19.5, 31.6, 13), (19.5, 33.2, 8.5), (19.5, 32.8, 4.5), (19.5, 31, 2.5)])
    for i, p in enumerate(rod):
        ship.set(*p, "polished_blackstone" if i < len(rod) * .4 else "bone_block")
    for side in (-1, 1):
        ship.set(MID + side, rod[0][1], 19, "polished_blackstone_stairs", facing="east" if side < 0 else "west", half="bottom")
    ship.put(MID, 30, 2, "chain")
    ship.put(MID, 29, 2, "polished_blackstone")
    for x in range(17, 22):
        for y in range(24, 29):
            for z in range(0, 5):
                far = (x - 19) ** 2 + (y - 26) ** 2 + (z - 2) ** 2
                if 1 < far <= 5:
                    ship.set(x, y, z, "polished_blackstone" if y == 28 else "verdant_froglight")
    ship.set(MID, 23, 2, "searchlight", facing="north", lit="true")


# ---- her flanks, back and tail -----------------------------------------------------------------------------------------------

def outer(ship, y, z):
    """The outermost column of her port side at a height and row."""
    return min(x for x in range(4, 20) if (x, y, z) in ship.cells and flesh(x + 1, y + .5, z + .5))


def marks(ship, body):
    """Gill slits that glow behind her jaw, portholes under the guns, and a line of green lights down her side to the tail."""
    def side(y, z):
        return min(a for a, b, c in body.skin if (b, c) == (y, z))
    for z, y0, y1 in ((18, 7, 13), (20, 6, 14)):
        for y in range(y0, y1 + 1):
            end = min(y - y0, y1 - y)
            ship.set(side(y, z - (end < 2)), y, z - (end < 2), "shroomlight" if end else "magma_block")
    for z in (*BATTERY, 48):
        if (side(6, z) + 1, 6, z) not in ship.cells:
            ship.set(side(6, z), 6, z, "porthole")
    line = curve((44, 9), (56, 9.6), (70, 10.4))
    for z in range(46, 71, 3):
        ship.set(side(round(line(z)), z), round(line(z)), z, "verdant_froglight")
    ship.put(side(12, RIBS[0]) - 1, 13, RIBS[0], "red_light")


def battery(ship, body):
    """The broadside: an armor belt over a black wale, with four round gun ports a side in brass rims, and armor in the wale beside each."""
    for z in range(BATTERY[0] - 2, BATTERY[-1] + 3):
        for y in range(7, 12):
            what = "armour" if y > 7 or z - 1 in BATTERY or z + 1 in BATTERY else "polished_blackstone"
            ship.set(min(a for a, b, c in body.skin if (b, c) == (y, z)), y, z, what)
    for z in BATTERY:
        x = min(a for a, y, c in body.skin if (y, c) == (GUNS + 1, z))
        for a in (x + 1, x + 2):
            ship.remove(a, GUNS + 1, z)
        gun(ship, x, GUNS + 1, z, "west")
        gun_port(ship, x, GUNS + 1, z, "west", trim="brass")
        for a in (-2, 2):
            for y in (GUNS, GUNS + 3):
                ship.set(x, y, z + a, "black")


def ribs(ship, body):
    """Her ribs, standing out in bone between the guns and showing through on the inside, and running on under the belly from side to side."""
    for z in RIBS:
        for y in range(2, 13):
            x = min(a for a, b, c in body.skin if (b, c) == (y, z)) - 1
            if y == 2:
                ship.set(x, y, z, "quartz_stairs", facing="east", half="top")
            else:
                ship.set(x, y, z, "bone_block")
                if whole(ship, x + 1, y, z):
                    ship.set(x + 1, y, z, "bone_block")
        for x in range(x + 1, MID + 1):
            low = min((b for a, b, c in body.skin if (a, c) == (x, z)), default=9)
            if low < 3:
                ship.set(x, low, z, "bone_block[axis=x]")


def prow(ship):
    """A trophy on her flank: the bow of a clipper she has eaten, navy and gilt over a red bottom."""
    def inside(x, y, z):
        u = 10 - x
        if not 0 <= u <= 8:
            return False
        keel = 3 + 4.4 * (u / 8) ** 2
        return keel <= y <= 8.6 and abs(z - 48.5) <= 2.6 * (1 - (u / 8.4) ** 2.2) * (1 - ((8.6 - y) / (8.8 - keel)) ** 2.4) ** .5
    form(ship, inside, (2, 3, 45), (9, 8, 51), lambda x, y, z: "stripped_oak" if y in (5, 8) else "blue" if y > 5 else "mangrove")
    for x in (1, 2):
        ship.set(x, 8, 48, "dark_oak_log", axis="x")
    ship.put(1, 7, 48, "figurehead", facing="west", design="eagle")


def other_prow(ship):
    """The bow that hangs to starboard came off another ship: green, with a dragon at the stem."""
    for p in [p for p, c in ship.cells.items() if p[0] > MID and c[1].get("color") == "blue"]:
        ship.set(*p, "green")
    ship.set(37, 7, 48, "figurehead", facing="east", design="dragon")


def cage(ship, x, z, y):
    """An iron cage on a chain under whatever hangs over it, with what is left of somebody in it."""
    for a in (x - 1, x, x + 1):
        for b in (z - 1, z, z + 1):
            ship.put(a, y, b, "polished_blackstone_slab", type="top")
            ship.put(a, y + 3, b, "polished_blackstone_slab", type="bottom")
            for up in (y + 1, y + 2):
                if (a, b) != (x, z):
                    ship.put(a, up, b, "iron_bars")
    ship.put(x, y + 1, z, "skeleton_skull[rotation=6,powered=false]")
    mast(ship, x, y + 4, z, name="chain")


def hangings(ship):
    """What hangs from the gasbags: chains to hold the trophies, and the cages; and her name over the jets."""
    for x in both(5):
        for z in (47, 50):
            mast(ship, x, 9, z, name="chain")
    for x in both(9):
        cage(ship, x, 56, 5)
    for x in range(15, 24):
        for y in (9, 10, 11):
            stern = max((z for z in range(66, 73) if (x, y, z) in ship.cells), default=0)
            if stern >= 70:
                ship.set(x, y, stern, "brass" if y == 10 else "black")
    ship.put(MID, 8, 74, "nameplate")


def broken_mast(ship, body):
    """A trophy in her back: the mast of a ship that rammed her, still where it went in, with the rags of a sail on its yard."""
    foot = body.tops()[(25, 50)] + 1
    pole = [p for p in thread([(25.5, foot, 50.5), (26.4, foot + 5, 51.4), (28.5, foot + 11, 53.5)]) if p not in ship.cells]
    for p in pole:
        ship.set(*p, "stripped_spruce_wood")
    x, y, z = pole[-1]
    ship.set(x, y + 1, z, "spruce_fence")
    x, y, z = next(p for p in pole if p[1] == foot + 9)
    for k, long in zip(range(-5, 6), (3, 5, 4, 6, 7, 5, 6, 4, 2, 4, 1)):
        ship.set(x + k, y, z, "spruce_log", axis="x")
        for down in range(1, long + 1):
            if (x + k, y - down, z - 1) not in ship.cells:
                ship.set(x + k, y - down, z - 1, "gray_wool" if down == long else "light_gray_wool")
        ship.set(x + k, y, z - 1, "light_gray_wool")


def spines(ship, body):
    """The tall spines down her back, black at the root and bone at the point, a green light where the two meet, and a torn web between them."""
    tops, tall = body.tops(), []
    for z, h in ((23, 8), (29, 11), (35, 12.4), (41, 12), (47, 10.5), (53, 8.4), (59, 6)):
        y0 = tops[(MID, z)] + 1
        top = min(33, y0 + round(h))
        back = {y: z + round(3.2 * ((y - y0) / h) ** 1.25) for y in range(y0, top + 1)}
        back[top] = back[top - 1]
        glow = y0 + round((top - y0) * .6)
        for y, at in back.items():
            what = "polished_blackstone" if y < glow else "verdant_froglight" if y == glow else "bone_block"
            if y == top:
                ship.set(MID, y, at, "quartz_stairs", facing="south", half="bottom")
                continue
            ship.set(MID, y, at, what)
            if y > y0 and back[y - 1] != at:
                ship.set(MID, y - 1, at, "bone_block" if y > glow else "polished_blackstone")
            if y - y0 < h * .45:
                ship.set(MID, y, at + 1, "polished_blackstone")
        for side in (-1, 1):
            ship.set(MID + side, y0, z, "polished_blackstone_stairs", facing="east" if side < 0 else "west", half="bottom")
        tall.append((back, y0, top))
    for i, ((a, a0, a1), (b, b0, b1)) in enumerate(zip(tall, tall[1:])):
        for z in range(min(a.values()), max(b.values()) + 1):
            for y in range(tops.get((MID, z), 0) + 1, max(a1, b1)):
                za, zb = a.get(y, a[a1] if y > a1 else a[a0]), b.get(y, b[b1] if y > b1 else b[b0])
                if not za < z < zb or (MID, y, z) in ship.cells:
                    continue
                f = (z - za) / (zb - za)
                edge = (a0 + (a1 - a0) * .84) * (1 - f) + (b0 + (b1 - b0) * .84) * f - (.26 + .2 * (i % 3 == 1)) * (a1 - a0) * 4 * f * (1 - f)
                if y <= edge:
                    ship.set(MID, y, z, "purple_wool" if y > edge - 1.5 else "blue_terracotta" if y > edge - 5 else "sculk")


def fan(ship, rays, plane, sag=.21, thin=None, points=True):
    """A torn fin: rays spread from a root, black there and bone at the point, a green light where the two meet, with a web slung between them,
    purple at its edge. `rays` are angles in degrees with the length of each, in order; plane(u, v) gives the cell at u along the fin's axis and
    v across it, or None. `thin` is the half of a cell that the very ends keep, in a fin that lies flat; without `points` the rays are black to
    the end, with no lights."""
    reach = math.ceil(max(long for _, long in rays))
    lit = {}
    for u in range(-1, reach + 1):
        for v in range(-reach, reach + 1):
            r, a = math.hypot(u, v), math.degrees(math.atan2(v, u))
            if not r or not rays[0][0] - 3 <= a <= rays[-1][0] + 3:
                continue
            gap, long, ray = min((abs(math.radians(a - ray)) * r, long, ray) for ray, long in rays)
            cell = plane(u, v)
            if not cell or cell in ship.cells or flesh(cell[0] + .5, cell[1] + .5, cell[2] + .5):
                continue
            if gap <= .62 and r <= long - 3 * gap:
                bone = points and r >= long * .74
                if thin and r > long * .88:
                    ship.set(*cell, "quartz_slab" if bone else "polished_blackstone_slab", type=thin)
                else:
                    ship.set(*cell, "bone_block" if bone else "polished_blackstone")
                if points:
                    lit[ray] = min(lit.get(ray, (9, None)), (abs(r - long * .74) + gap, cell))
                continue
            for (a0, l0), (a1, l1) in zip(rays, rays[1:]):
                if a0 <= a <= a1:
                    f = (a - a0) / (a1 - a0)
                    edge = (l0 + (l1 - l0) * f) * .95 - sag * (l0 + l1) / 2 * 4 * f * (1 - f)
                    if r <= edge:
                        ship.set(*cell, "purple_wool" if r > edge - 1.6 else "blue_terracotta" if r > edge * .5 else "sculk")
    for _, cell in lit.values():
        ship.set(*cell, "verdant_froglight")


def side_fin(ship):
    """A black flipper low on her side, swept aft from behind the gills and drooping, with a torn purple edge and a lamp at its root."""
    fan(ship, ((1, 15.5), (11, 17.5), (21.5, 15.6)), thin="top", points=False,
        plane=lambda u, v: (5 - v, 5 - max(0, v) // 3, 22 + u) if 0 <= v <= 5 else None)
    ship.put(5, 6, 26, "hull_lantern")


def fluke(ship):
    """One of the two flukes that spread from the root of her tail, over the jets."""
    fan(ship, ((10, 15), (32, 16), (54, 14), (76, 9)), thin="bottom",
        plane=lambda u, v: (17 - v, 12 + max(0, v) // 4, 63 + u) if 0 <= v <= 16 and 63 + u <= 80 else None)


def tie(ship, last):
    """Joins whatever touches her only edge to edge, face to face, from port as far as column `last`; what is too far off is dropped."""
    near = {p for p in ship.cells if p[0] <= last}
    whole, queue = {(MID, 0, 20)}, [(MID, 0, 20)]

    def beside(p):
        return [(p[0] + a, p[1] + b, p[2] + c) for a, b, c in DIRECTIONS.values()]
    while queue:
        while queue:
            for n in beside(queue.pop()):
                if n in near and n not in whole:
                    whole.add(n)
                    queue.append(n)
        for loose, gap in ((p, g) for p in sorted(near - whole) for g in beside(p)):
            if gap[0] <= last and any(n in whole for n in beside(gap)):
                ship.set(*gap, "bone_block" if "wall" in ship.at(*loose) else ship.at(*loose))
                near.add(gap)
                whole.add(gap)
                queue.append(gap)
                break
    for p in near - whole:
        ship.remove(*p)


def both_sides(ship):
    """Copies her port side to starboard."""
    tie(ship, MID)
    for p in [p for p in ship.cells if p[0] > MID]:
        ship.remove(*p)
    mirror(ship)


def tail(ship):
    """The tail fan, parted in the middle for the jets, and the black cowl they blow through."""
    fan(ship, ((25, 20), (43, 22), (61, 22), (79, 19)), lambda u, v: (MID, 10 + v, 62 + u) if 62 + u <= 81 else None)
    fan(ship, ((-74, 10), (-52, 13), (-29, 18.5)), lambda u, v: (MID, 10 + v, 62 + u) if 62 + u <= 81 and 10 + v >= 0 else None)
    for x in range(15, 24):
        for y in range(8, 13):
            if x in (15, 23) or y in (8, 12):
                end = max(z for z in range(64, 73) if (x, y, z) in ship.cells or z == 64)
                for z in range(end + 1, 73):
                    ship.set(x, y, z, "polished_blackstone")
                if 9 <= y <= 11:
                    ship.set(x, y, 73, "polished_blackstone_stairs", facing="north", half="bottom")
                elif 16 <= x <= 22:
                    ship.set(x, y, 73, "polished_blackstone_stairs", facing="north", half="bottom" if y == 12 else "top")
    tie(ship, 38)


# ---- the engine --------------------------------------------------------------------------------------------------------------

def lighten(ship, hull):
    """Takes out of the hull what is walled in on every side, in her brows, eyes and tongue and behind her ribs, where nobody sees it: she is
    at the limit of what her engine drives. Floors, stores and the hoard stay whole."""
    sides, gone = list(DIRECTIONS.values()), set()    # `gone` are those taken out so far, which still count as walls

    def backs(p, side):
        """Whether a stair or a slab beside a block shows it a whole face."""
        block, props, _ = ship.cells.get(p, ("", {}, False))
        return block.endswith("_slab") and side == {"top": "down", "bottom": "up"}.get(props["type"]) \
            or block.endswith("_stairs") and side in ({"top": "down", "bottom": "up"}[props["half"]], OPPOSITE[props["facing"]])
    for p in sorted(p for p in hull if whole(ship, *p)):
        near = {side: (p[0] + a, p[1] + b, p[2] + c) for side, (a, b, c) in DIRECTIONS.items()}
        if not all(n in gone or whole(ship, *n) or backs(n, side) for side, n in near.items()):
            continue
        about = {(p[0] + a, p[1] + b, p[2] + c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1)} - {p}
        near = [n for n in near.values() if n not in gone]
        seen, queue = {near[0]}, [near[0]]
        while queue:
            q = queue.pop()
            for a, b, c in sides:
                n = (q[0] + a, q[1] + b, q[2] + c)
                if n in about and n in ship.cells and n not in seen:
                    seen.add(n)
                    queue.append(n)
        if all(n in seen for n in near):         # what stands round it still holds together without it
            ship.remove(*p)
            gone.add(p)


def engine_room(ship, body):
    """Her heart: the aether engine in a room two decks high, bound in chains, with a gallery round it; its ducts run aft under the den to
    three jets at the root of the tail and two on each side of it. The engineer's bench stands to port of the door, his gauges to starboard."""
    up = HOLD + 1
    bulkhead(ship, body, ENGINES, up, GUNS - 1)
    doorway(ship, MID, up, ENGINES, "south")
    well = plan_box(14, 24, 43, 50)
    for x, z in well:
        ship.remove(x, GUNS, z)
    outlets = drive(ship, "aether_engine_large", MID, up, 44)
    ship.clear((16, HOLD, 45), (22, HOLD, 49))
    store(ship, "aether", 23, up, 42)
    side = {z: outer(ship, GUNS + 1, z) for z in (62, 66)}
    den_air = {(x, y, z) for x, y, z in body.room if y > GUNS and z < 62}
    walk = {(x, y, z) for x, y, z in body.room if z < 53 and y < GUNS and not 14 <= x <= 16}
    jets = [(x, 10, 71, "south") for x in (17, 19, 21)]
    jets += [(at, GUNS + 1, z, way) for z in side for at, way in zip(both(side[z]), ("west", "east"))]
    plumb(ship, "aether", outlets, jets,
          through=("polished_blackstone_bricks", "spruce_planks"), avoid=den_air | walk, inside=body.room)
    for z in (45, 48):
        for x in both(14):
            for y in range(up, 11):
                if (x, y, z) not in ship.cells:
                    ship.put(x, y, z, "chain")
        for x in range(14, 25):
            ship.put(x, 11, z, "chain", axis="x")
    rails(ship, {(x, z) for x in range(13, 26) for z in range(42, 52)} - well, GUNS + 1, RAIL)
    for x in both(12):
        hang(ship, x, GUNS + 3, 47)
        for z in (43, 46, 50):
            hang(ship, x, up + 2, z)
    for x in both(17):
        for z in (ENGINES - 1, ENGINES + 1, 52):
            hang(ship, x, up + 2, z)
    # the engineer's corners: a bench with his tools, and a board of gauges by the rack of crystals
    for x, what in ((10, "crafting_table"), (11, "smithing_table"), (12, "stonecutter")):
        ship.put(x, up, 42, what, **({"facing": "south"} if what == "stonecutter" else {}))
    ship.put(10, up, 43, "barrel", facing="up")
    ship.put(10, up, 44, "barrel", facing="east")
    ship.put(11, up + 1, 42, "candle", candles=2, lit="true")
    for x, y in ((21, up + 1), (22, up + 1), (25, up + 1), (26, up + 1), (25, up + 2), (26, up + 2)):
        ship.put(x, y, 42, "panel", facing="south")
    ship.put(26, up, 42, "telegraph", facing="south")


# ---- the rooms ---------------------------------------------------------------------------------------------------------------

def hold(ship, body):
    """The cells and the door to the maw, the fighting pit, and the powder and stores."""
    up = HOLD + 1
    # the cells to port and starboard, and between them the way to a door in the back of her mouth
    for y in range(up, GUNS):
        for x, z in sorted(body.level(y)):
            if (z == CELLS and not 17 <= x <= 21 or x in (16, 22) and z < CELLS) and (x, y, z) not in ship.cells:
                ship.put(x, y, z, "dark_oak_log" if x in (16, 22) and z == CELLS else "iron_bars")
    ship.clear((18, up, MAW - 3), (20, up + 1, MAW))
    for x in (17, 21):
        for z in (MAW - 1, MAW):
            ship.set(x, up, z, "nether_wart_block")
    for x in (18, 19, 20):
        for z in range(MAW - 3, MAW):
            ship.set(x, HOLD, z, "nether_wart_block")
    doorway(ship, MID, up, MAW, "north", "crimson")
    # what is left of her last meals, on the floor of the maw
    for x, z, axis in ((14, 5, "x"), (15, 5, "x"), (24, 10, "z")):
        ship.put(x, up, z, "bone_block", axis=axis)
    for x, z, turn in ((16, 6, 3), (23, 9, 11)):
        ship.put(x, up, z, f"skeleton_skull[rotation={turn},powered=false]")
    ship.put(24, up, 5, "barrel", facing="up")
    ship.put(25, up, 6, "barrel", facing="west")
    for x in both(11):      # clear of the posts of the pit
        door(ship, x, up, CELLS, "north", "dark_oak")
    for x in both(13):
        hang(ship, x, up + 2, 19)
    for x, z in ((10, 20), (11, 20), (28, 19)):
        ship.put(x, up, z, "hay")
    for x, z in ((9, 18), (9, 21), (15, 20), (29, 21), (23, 18)):
        for y in range(up + 2, GUNS):
            if (x, y, z) not in ship.cells:
                ship.put(x, y, z, "chain")
    ship.put(8, up, 19, "skeleton_skull[rotation=11,powered=false]")
    ship.put(26, up, 18, "skeleton_skull[rotation=3,powered=false]")
    # the pit: sand to bleed on, bars round it, open to the gun deck over it
    pit = plan_box(14, 24, 24, 31)
    lay(ship, pit, HOLD, lambda x, y, z: "smooth_red_sandstone" if scatter(x, y, z) < .12 else "smooth_sandstone", replace=True)
    for x, z in pit:
        ship.remove(x, GUNS, z)
    for x, z in edge_cells(plan_box(13, 25, 23, 32)):
        for y in range(up, up + 3):
            ship.put(x, y, z, "dark_oak_log" if x in (13, 19, 25) and z in (23, 32) or x in (13, 25) and z == 27 else "crimson_fence")
    for x, z in ((13, 29), (25, 29), (17, 32), (21, 23)):
        door(ship, x, up, z, "east" if x in (13, 25) else "south", "dark_oak")
    for x in both(13):
        for z in (23, 32):
            ship.put(x, up + 3, z, "lamp")
        for z in (25, 26, 28, 30):
            ship.put(x - 2 if x < MID else x + 2, up, z, "spruce_stairs", facing="west" if x < MID else "east")
    for x, z, turn in ((15, 25, 6), (23, 30, 13), (18, 30, 2)):
        ship.put(x, up, z, f"skeleton_skull[rotation={turn},powered=false]")
    ship.put(16, up, 25, "bone_block", axis="x")
    # stores: barrels in aisles, clear floor along the after wall, and the stair up to the gun deck with the charges for her guns behind bars
    # in the space under it
    for x0 in (10, 14):
        for x in (x0, x0 + 1):
            for z in range(STORES + 1, ENGINES - 1):
                for y in range(up, up + 2 + (scatter(x, 0, z) < .3)):
                    if (x, y, z) in body.room and (x, y, z) not in ship.cells:
                        ship.put(x, y, z, "barrel", facing="west" if x == x0 else "east")
    for z in range(STORES + 1, ENGINES - 1):
        for y in range(up, up + 2 + (scatter(23, 1, z) < .3)):
            ship.put(23, y, z, "barrel", facing="west")
    for x in both(9):
        hang(ship, x, up + 2, 37)
    flight(ship, 27, up, 34, "south", 6, "spruce_stairs", wide=2, under="soffit")
    for x, y, z in ((26, up, 38), (27, up, 38), (26, up, 39), (27, up, 39), (27, up + 1, 39)):
        ship.put(x, y, z, "crying_obsidian" if (x + z) % 2 else "amethyst_block")
    for x, z in ((25, 37), (25, 38), (25, 39), (26, 40), (27, 40)):
        for y in (up, up + 1):
            ship.put(x, y, z, "crimson_fence")


def gun_deck(ship, body):
    """The broadside round the well over the pit; aft of it the bar, and the bunks and lockers behind the bar's back wall."""
    up = GUNS + 1
    well = plan_box(14, 24, 24, 31)
    rails(ship, plan_box(13, 25, 23, 32) - well, up, RAIL)
    for x in both(MID - 2):
        hang(ship, x, up + 2, 28, 2)
    for z in BATTERY:
        for x in both(10):
            hang(ship, x, up + 2, z)
        for x in both(first(body, up, z + 2)):
            if (x, up, z + 2) not in ship.cells:
                ship.put(x, up, z + 2, "barrel", facing="up")
    # the bar, with the eagle and the flags of ships she took over the casks
    for x in range(14, 25):
        ship.put(x, up, 34, "dark_oak_slab" if x % 3 != 1 else "barrel", **({"type": "top"} if x % 3 != 1 else {"facing": "north"}))
    for x in range(13, 26):
        for y in range(up, HALL):
            if (x, y, 37) not in ship.cells:
                ship.put(x, y, 37, "stripped_spruce_wood" if (x - MID) % 6 == 0 else "dark_oak_planks")
    for x in range(14, 25):
        for y in (up, up + 1):
            what = {(16, up): "smoker", (17, up): "furnace", (22, up): "jukebox"}.get((x, y), "barrel")
            ship.put(x, y, 36, what, **({} if what == "jukebox" else {"facing": "north"}))
    for x in range(15, 24, 2):
        ship.put(x, up, 33, "crimson_stairs", facing="north")
    for x in (15, 23):
        ship.put(x, up + 1, 34, "candle", candles=3, lit="true")
    ship.put(18, up + 1, 34, "brewing_stand")
    ship.put(MID, up + 3, 36, "figurehead", facing="north", design="eagle")
    for x, colour in ((15, "white"), (17, "blue"), (21, "green"), (23, "yellow")):
        ship.put(x, up + 3, 36, f"{colour}_wall_banner", facing="north")
    for x in both(16):
        hang(ship, x, up + 2, 35)
    ship.put(11, up, 34, "barrel", facing="up")
    ship.put(11, up + 1, 34, "candle", candles=3, lit="true")
    for x, z, back in ((10, 34, "west"), (12, 34, "east"), (11, 33, "north"), (11, 35, "south")):
        ship.put(x, up, z, "crimson_stairs", facing=back)
    # the bunks, two high, a black flag between them, and the crew's lockers under it
    for x in (13, 15, 23, 25):
        for y in (up, up + 2):
            bunk(ship, x, y, 39, "north", "red" if x in (13, 25) else "black")
        for z in (38, 39):
            ship.put(x, up + 1, z, "spruce_slab", type="top")
    for x in (14, 24):
        ship.put(x, up, 38, "barrel", facing="up")
        ship.put(x, up + 1, 38, "candle", candles=2, lit="true")
    for x in (17, 18, 20, 21):
        ship.put(x, up, 38, "barrel", facing="south")
    ship.put(MID, up + 3, 38, "black_wall_banner", facing="south")
    for x in (17, 21):
        hang(ship, x, up + 2, 40)
    for x in range(16, 23):
        ship.put(x, up, 40, "red_carpet")
    rails(ship, {(x, z) for x in (25, 28) for z in range(35, 40) if (x, up, z) not in ship.cells} | {(26, 35), (27, 35)}, up, RAIL)
    # the stair up to the hall
    flight(ship, 12, up, 21, "south", 6, "crimson_stairs", wide=2, under="soffit")


def trophy_case(ship):
    """The forward wall of the hall, under the bridge: a case of glass, lit red from her throat, with the heads of captains the king has beaten."""
    for x in range(8, 31):
        ship.set(x, HALL, 17, "crimson_planks")
        ship.set(x, HALL + 1, 16, "shroomlight" if (x - MID) % 4 == 2 else "polished_blackstone_bricks")
        ship.put(x, HALL + 2, 16, "glass_pane")
        if (x - MID) % 4 == 2 and abs(x - MID) > 2:
            ship.put(x, HALL + 2, 15, "skeleton_skull[rotation=8,powered=false]")


def great_hall(ship, body):
    """The pirate king's hall under her ribs: the long table, and at its head the throne on the hoard, with the chest at its foot."""
    up = HALL + 1
    bulkhead(ship, body, THRONE, up, 20)
    trophy_case(ship)
    for z in range(23, 32):
        for x in (18, 19, 20):
            ship.put(x, up, z, "dark_oak_slab", type="top")
        for x, back in ((17, "west"), (21, "east")):
            if z % 4 != 3:
                ship.put(x, up, z, "dark_oak_stairs", facing=back)
        if z % 2:
            ship.put(18, up + 1, z, "light_weighted_pressure_plate")
            ship.put(20, up + 1, z, "light_weighted_pressure_plate")
    for z in (24, 28, 30):
        ship.put(MID, up + 1, z, "candle", candles=4, lit="true")
    ship.put(MID, up + 1, 26, "cake")
    for z in range(22, 33):
        for x in both(16):
            ship.put(x, up, z, "black_carpet")
    # small tables for his captains, the figureheads of ships he took, and their colors along the walls
    for x, z in ((26, 24), (26, 30), (12, 30)):
        ship.put(x, up, z, "barrel", facing="up")
        ship.put(x, up + 1, z, "candle", candles=3, lit="true")
        for a, b, back in ((x - 1, z, "west"), (x + 1, z, "east"), (x, z - 1, "north"), (x, z + 1, "south")):
            ship.put(a, up, b, "dark_oak_stairs", facing=back)
    for x, look, design in ((8, 1, "dragon"), (30, -1, "automaton")):
        for y in (up, up + 1):
            if (x, y, 30) not in ship.cells:
                ship.put(x, y, 30, "dark_oak_log")
        ship.put(x + look, up + 1, 30, "figurehead", facing="east" if look > 0 else "west", design=design)
    for z, port, starboard in ((19, "blue", "white"), (24, "yellow", "green"), (28, "light_blue", "orange")):
        ship.put(8, up, z, f"{port}_banner[rotation=12]")
        ship.put(30, up, z, f"{starboard}_banner[rotation=4]")
    rails(ship, {(x, z) for x in (10, 13) for z in range(22, 27)} | {(11, 22), (12, 22)}, up, RAIL)
    for z in (24, 30):
        for x in both(MID - 3):
            hang(ship, x, up + 2, z)
    for z in RIBS[:3]:
        for x, y, zz in sorted(body.room):
            if zz == z and y > HALL and any((x + a, y + b, z) in body.skin for a, b in ((1, 0), (-1, 0), (0, 1))) and (x, y, z) not in ship.cells:
                ship.set(x, y, z, "bone_block")
    # the dais, the throne with her name over it, and the chest
    for x in range(16, 23):
        for z in range(34, THRONE):
            if x in (16, 22) or z < 36:              # hollow under the throne, where nobody sees it
                ship.put(x, up, z, "polished_blackstone")
        for z in range(36, THRONE if abs(x - MID) > 1 else 37):
            ship.put(x, up + 1, z, "gilded_blackstone" if x in (16, 22) and z == 36 else "polished_blackstone")
        ship.put(x, up, 33, "polished_blackstone_stairs", facing="south")
    for x in (17, 21):
        ship.put(x, up + 1, 35, "polished_blackstone_stairs", facing="south")
    ship.put(MID, up + 1, 35, "chest", facing="north")
    ship.put(MID, up + 2, 36, "seat", facing="north")
    for x in (18, 19, 20):
        for y in (up + 2, up + 3):
            ship.set(x, y, 37, "crying_obsidian" if x == MID else "polished_blackstone")
    for x in (16, 22):
        ship.put(x, up + 2, 36, "black_banner[rotation=8]")
    ship.put(MID, up + 3, 36, "nameplate", facing="north")
    for x in both(14):
        hang(ship, x, up + 2, 34)
    # the hoard, heaped up on either side
    for x in (13, 14, 15, *range(23, 30)):
        for z in range(33, THRONE):
            d = abs(x - MID)
            high = round(3.2 - (d - 4) * .55 - (37 - z) * .55 + scatter(x, 7, z) * 1.2)
            for y in range(up, up + high):
                if (x, y, z) in body.room and (x, y, z) not in ship.cells:
                    roll = scatter(x, y, z + 3)
                    ship.put(x, y, z, next(what for what, share in LOOT if roll < share))


def kings_cabin(ship, body):
    """His cabin behind the hall: a great bed under a purple canopy, before windows on the space over the engine; to port two chairs and a table, to
    starboard his desk and his books."""
    up = HALL + 1
    doorway(ship, 11, up, THRONE, "south")
    for x, z in sorted(p for p in body.level(up) if p[1] == 47):
        ship.put(x, up, z, "stripped_spruce_wood" if (x - MID) % 4 == 2 else "dark_oak_planks")
    for x, z in sorted(p for p in body.level(up + 1) if p[1] == 47):
        ship.put(x, up + 1, z, "stripped_spruce_wood" if (x - MID) % 4 == 2 else "glass_pane")
    for x in (19, 20):
        bunk(ship, x, up, 45, "south", "purple")
    for x in (18, 21):
        for y in (up, up + 1):
            ship.put(x, y, 44, "dark_oak_fence")
        ship.put(x, up, 46, "barrel", facing="up")
        ship.put(x, up + 1, 46, "candle", candles=3, lit="true")
    for x in range(18, 22):
        for z in (44, 45, 46):
            if (x, up + 2, z) not in ship.cells:
                ship.put(x, up + 2, z, "purple_wool")
    for x in range(15, 25):
        for z in (40, 41, 42):
            ship.put(x, up, z, "purple_carpet" if 15 < x < 24 and z == 41 else "black_carpet")
    # two chairs and a table, and his colors on the wall
    for z, back in ((42, "north"), (44, "south")):
        ship.put(13, up, z, "dark_oak_stairs", facing=back)
    ship.put(13, up, 43, "barrel", facing="up")
    ship.put(13, up + 1, 43, "candle", candles=2, lit="true")
    for x in (15, 23):
        ship.put(x, up + 2, 39, "purple_wall_banner", facing="south")
    # the desk, the books and his own stores
    for x in (25, 26):
        for y in (up, up + 1):
            ship.put(x, y, 39, "bookshelf")
    ship.put(26, up, 43, "cartography_table")
    ship.put(26, up, 42, "lectern", facing="west")
    ship.put(25, up, 43, "dark_oak_stairs", facing="west")
    ship.put(26, up, 44, "barrel", facing="west")
    ship.put(26, up + 2, 39, "wither_skeleton_skull[rotation=8,powered=false]")
    for x in (13, MID, 25):
        hang(ship, x, up + 1, 41)


def den(ship, body):
    """The armorer's den in the root of her tail: the forge under its hood to starboard with the anvil before it, his benches to port, and by
    the clamp a figurehead he is mending, on a post under a chain."""
    up = GUNS + 1
    bulkhead(ship, body, DEN, up, 14)
    doorway(ship, MID, up, DEN, "south")
    # over the gallery outside: her colors above the door, and two lamps before the king's windows
    for x in (15, MID, 23):
        ship.put(x, up + 4, DEN - 1, "purple_wall_banner", facing="north")
    for x in both(15):
        hang(ship, x, HALL + 1, 50)
    for z in (55, 56, 57):
        ship.put(25, up, z, "magma_block" if z == 56 else "blast_furnace", **({} if z == 56 else {"facing": "west"}))
        ship.put(25, up + 1, z, "iron_bars" if z == 56 else "polished_blackstone_bricks")
        ship.put(25, up + 2, z, "polished_blackstone_bricks")
        ship.put(24, up + 2, z, "polished_blackstone_stairs", facing="east", half="top")
    ship.put(22, up, 56, "anvil", facing="north")
    ship.put(13, up, 57, "grindstone", facing="east")
    ship.put(13, up, 56, "smithing_table")
    ship.put(13, up, 58, "crafting_table")
    for x, y, z in ((12, up, 54), (12, up + 1, 54), (12, up, 55)):
        ship.put(x, y, z, "barrel", facing="east")
    for x, y, z, what in ((26, up, 54, "waxed_copper_block"), (25, up, 54, "raw_iron_block"), (26, up, 55, "raw_iron_block")):
        ship.put(x, y, z, what)
    for y in (up, up + 1):
        ship.put(15, y, 60, "dark_oak_log")
    ship.put(16, up + 1, 60, "figurehead", facing="east", design="automaton")
    for y in range(up + 2, HALL):
        if (16, y, 60) not in ship.cells:
            ship.put(16, y, 60, "chain")
    for x in both(16):
        hang(ship, x, up + 1, 56, 1)
        hang(ship, x, up + 1, 59)
    ship.put(MID, up, 60, "clamp")
