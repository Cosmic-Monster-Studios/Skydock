"""The Lantern Moth: a night explorer's scout in the shape of a giant moth.

She flies on four broad wings, navy at the edge and lavender within, with dark veins and a glowing eyespot on each; the envelopes that lift her lie in
the furry roots of the front pair. Her rooms stand on one floor, one behind the other:
- the cockpit in her head, glass between two searchlight eyes under a pair of feathered antennae, with lockers in the wall behind each eye;
- the map room in her thorax: a chart table under the glass in the deck, books and a bunk, a door and a rope ladder on each side, and the stair up;
- the engine room: a small steam engine with a way round it, its funnel between the hind wings, a clear wall to starboard for the player's own chests,
  and a workbench and a galley aft;
- the lantern room in her tail, amber glass over a glowing underside: a supper table under a lamp and a telescope at the last window.
The garden lies on her back, sunk between the wing roots: two planter beds, a bench behind a windscreen, and banks of flowers beyond the rails."""
from shipkit import *

MID, CX = 15, 15.5                                  # the ship's middle column, and the real middle
FLOOR, DECK = 4, 8                                  # the floor of every room, and the open deck on her back
NECK, WAIST, RING = 5, 13, 20                       # rows: the arch into the head, the bulkhead before the engine, the first hoop of the lantern room
SIDES = (-1, 1)                                     # port and starboard
RUG = "purple_carpet"

# Her body, row by row from the bow: half her width, and the height of her back and the depth of her belly from her axis.
AXIS = 6.5
BODY = {0: (1.7, 2.5, 2.8), 1: (2.6, 3.4, 3.2), 2: (3.5, 3.5, 3.5), 3: (3.5, 3.5, 3.5), 4: (3.5, 3.5, 3.5), 5: (2.6, 2.6, 3.2),
        6: (4.5, 4.5, 4.3), 7: (5.2, 5.0, 4.6), **{z: (4.5, 4.5, 4.5) for z in range(8, 19)}, 19: (4.4, 4.4, 4.4),
        20: (4.4, 4.2, 4.2), 21: (4.3, 4.1, 2.5), 22: (4.2, 3.8, 2.5), 23: (3.8, 3.6, 2.5), 24: (3.7, 3.5, 2.5), 25: (3.6, 3.2, 2.5),
        26: (3.1, 2.8, 2.5), 27: (2.6, 2.3, 2.4), 28: (1.5, 1.2, 1.4)}
BANDS = 11, 15, 19                                  # rows banded in cream fur: a stripe across her back and a rib under her belly

# The wings from above, a letter a block: each line is a row of the ship from bow to stern, each column one block further out from her side. B is the
# navy edge, W and A the fur at the root, L the wing itself with P for its veins, and K and G the eyespot: jack o'lanterns in a ring of black, each
# with its face to the block before it.
INK = {"B": "blue", "b": "blue", "r": "blue", "L": "light_blue_terracotta", "P": "blue_terracotta", "A": "clay", "W": "white_wool", "K": "black_wool",
       "G": "jack_o_lantern"}
FORE = 3, (9, 10, 11, 11, 12, 12, 11, 11, 10, 10, 9, 8), """
...BbBBb....
.bBPPPPPBb..
BAALLLLLPPB.
WWAALKKKLPB.
WWWAKGGGKPAr
WWWAKGKGKPB.
WWWAKGGGKB..
WWWALKKKPAb.
WWWPPPPPPB..
WWWALLLPB...
WWAPPPPPAb..
WWAALLLPB...
WAPPPPPB....
BAALLPAb....
.BBBbB......
"""
HIND = 16, (8, 8, 9, 9, 9, 9, 8, 8, 7, 7, 6), """
.BBBBBBb...
BAALLLLPB..
BWALKKLLPB.
BWAKGGKLPAr
.BAKGGKLPB.
..BLKKLPB..
..BPPPPPAb.
...BLLLPB..
....BPPB...
.....BLAb..
.....BPB...
......BPB..
......BBb..
"""


def flesh(x, y, z):
    """Whether a point lies in her body."""
    row = math.floor(z)
    if row not in BODY:
        return False
    wide, up, down = BODY[row]
    return (abs(x - CX) / wide) ** 2.3 + (abs(y - AXIS) / (up if y > AXIS else down)) ** 2.3 <= 1


def hide(x, y, z):
    """The colors of her body: a navy head, back and sides, a cream throat and collar, cream stripes across her back, a lavender belly, and a tail
    like a firefly's, amber glass over glowing jack o'lanterns between navy hoops, their faces to the bow."""
    if z >= RING:
        return "blue" if z % 2 == 0 and z < 28 else "jack_o_lantern" if y <= 5 else "orange_stained_glass"
    if z < NECK:
        return "canopy" if abs(x - MID) <= 1 and y >= 6 else "blue" if y >= 5 else "white_wool"
    if z in (6, 7) or z == NECK and y <= FLOOR or z in BANDS and y > DECK:
        return "white_wool"
    return "blue" if y >= 5 else "light_blue_terracotta"


def band(ship, z):
    """A rib of cream fur under her at row z, a block proud of her belly, its ends clasping her sides."""
    wide, _, down = BODY[z]
    for x in range(MID - 6, MID + 7):
        for y in range(FLOOR + 2):
            hoop = (abs(x - MID) / (wide + 1)) ** 2.3 + ((AXIS - y - .5) / (down + .9)) ** 2.3 <= 1
            if hoop and (x, y, z) not in ship.cells and not flesh(x + .5, y + .5, z):
                ship.set(x, y, z, "white_wool")


def spread(ship, wings, root=()):
    """Lays a pair of wings from its drawing, a block thick: where it steps down the leading edge is doubled to carry the step, and at the rows of
    `root` it swells against her body, hollow for the gas. A small b carries a lantern, an r a running light, and a G a gold carpet for the
    jack o'lantern under it to shine through. Returns the hollow to port."""
    z0, tops, drawing = wings
    rows = dict(enumerate(drawing.split(), z0))
    drawn = lambda i, z: 0 <= i < len(tops) and z in rows and rows[z][i] != "."
    ends, hollow = (*root[:1], *root[-1:]), []
    for z, row in rows.items():
        for i, mark in enumerate(row):
            if mark == ".":
                continue
            thick = z in root and 1 <= i <= 4
            steps = [tops[j] for j in (i - 1, i + 1) if drawn(j, z) and not (drawn(i, z - 1) and drawn(j, z - 1))]
            low = min(9 + (i == 4) + (z in ends), tops[i]) if thick else min(steps + [tops[i]])
            for side in SIDES:
                carries = {"b": "lantern", "r": "red_light" if side < 0 else "green_light", "G": "yellow_carpet"}
                x = MID + side * (4 + i)
                for y in range(low, tops[i] + 1):
                    if thick and i in (2, 3) and y == 10 and z not in ends:
                        hollow += [(x, y, z)] if side < 0 else []
                    else:
                        ship.set(x, y, z, INK[mark] if y == tops[i] else "blue" if not thick else "white_wool" if i < 4 else "clay")
                if mark in carries:
                    ship.set(x, tops[i] + 1, z, carries[mark])
    return hollow


def lift(ship, hollow, ratio):
    """Fills her wing roots with aether envelopes from the middle out, as many to port as to starboard, until they lift `ratio` times her weight."""
    for x, y, z in sorted(hollow, key=lambda c: (abs(c[2] - 10), c[2], -c[0])):
        s = stats(ship)
        if s["lift"] >= ratio * s["mass"]:
            break
        ship.put(x, y, z, "envelope")
        ship.put(2 * MID - x, y, z, "envelope")


def eye(ship, side):
    """One of her eyes: a searchlight in a bulging lens of light, rimmed in black. The lens is jack o'lanterns, their faces turned to the wood and
    wool behind them, and a plain pumpkin on each side of the lamp, where a face would show, with orange carpets over their tops. Behind the eye lies
    the cockpit's side: dark wood, a pair of lockers in the wall, and the hollow of the eye to look into."""
    at = lambda u: MID + side * u
    for u in (2, 3):
        for y in (6, 7, 8):
            for z in (2, 3, 4):
                if u == 2 or y == 7 and z < 4:
                    ship.remove(at(u), y, z)
    lens = [(3, 6, 1), (3, 8, 1), (4, 6, 2), (4, 8, 2), (5, 7, 2)]
    rim = [(u, y, z) for u in (3, 4) for y in (5, 9) for z in (2, 3)] + [(4, y, 3) for y in (6, 8)] + [(3, y, z) for y in (6, 8) for z in (2, 3)] \
        + [(5, 7, 3), (4, 7, 3), (4, 7, 4)]
    for u, y, z in rim:
        ship.set(at(u), y, z, "black_wool")
    for u, y, z in lens:
        ship.set(at(u), y, z, "jack_o_lantern", facing="south")
    for u in (2, 4):
        ship.set(at(u), 7, 1, "pumpkin")
    for u, y, z in ((3, 9, 1), (4, 8, 1), (5, 8, 2), (4, 7, 2)):
        ship.put(at(u), y, z, "orange_carpet")
    for u, y, z in ((2, 6, 1), (2, 8, 1), (2, 8, NECK)):
        ship.set(at(u), y, z, "blue")
    for y, z in ((6, 2), (8, 2), (8, 3)):
        ship.set(at(3), y, z, "dark_oak_planks")
    inboard = "east" if side < 0 else "west"
    for y in (5, 6):
        ship.set(at(3), y, 3, "barrel", facing=inboard)
    ship.set(at(2), 5, 2, "dark_oak_trapdoor", facing=inboard, open="true", half="bottom")
    ship.set(at(3), 7, 1, "searchlight", facing="north", lit="true")


def antenna(ship, side):
    """A feathered antenna, all in one plane: a dark spine that curls up, out and over to a lantern at its tip, a stair at each turn to round it, and
    a vane of cream barbs along both edges."""
    spine = (2, 10), (2, 11), (3, 11), (3, 12), (4, 12), (4, 13), (5, 13), (5, 14), (6, 14), (7, 14), (8, 14), (8, 13), (9, 13), (9, 12)
    barbs = (2, 12), (3, 13), (4, 14), (5, 15), (6, 15), (7, 15), (4, 11), (5, 12), (6, 13), (7, 13), (8, 12)
    for u, y in spine:
        beside = [side * step for step in SIDES if (u + step, y) in spine]
        above, below = (u, y + 1) in spine, (u, y - 1) in spine
        if len(beside) == 1 and above != below:
            ship.set(MID + side * u, y, 2, "deepslate_tile_stairs", facing="west" if beside[0] < 0 else "east", half="top" if above else "bottom")
        else:
            ship.set(MID + side * u, y, 2, "deepslate_tiles")
    for u, y in barbs:
        ship.set(MID + side * u, y, 2, "birch_trapdoor", facing="north", half="bottom", open="true")
    ship.set(MID + side * 9, 11, 2, "hull_lantern")


def build(steam=False):
    ship = Ship("lantern_moth", "scout", (31, 16, 29))
    body = form(ship, flesh, (9, 0, 0), (21, 12, 28), hide, about=CX, smooth=False)

    # floors: one from the cockpit to the tail, and the deck sunk between the roots of her wings, with a windscreen in the collar before it
    ship.clear((12, DECK, 8), (18, 12, WAIST))
    lay(ship, plan_box(12, 18, 8, WAIST), DECK, "birch_planks")
    lay(ship, {(x, z) for x, y, z in body.room if y == FLOOR}, FLOOR, "spruce_planks")
    corners = {(x, z) for x in (13, 17) for z in (2, 4)}
    lay(ship, plan_box(14, 16, 1, 1) | plan_box(14, 16, NECK, NECK) | corners, FLOOR, "spruce_planks", replace=True)
    for y in (DECK, 9, 10):
        lay(ship, plan_box(12, 18, 7, 7), y, "white_wool")
    ship.clear((14, 10, 6), (16, 11, 7))
    for y in (10, 11):
        lay(ship, plan_box(14, 16, 7, 7), y, "canopy")

    spread(ship, HIND)
    roots = spread(ship, FORE, range(6, 14))
    for z in BANDS:
        band(ship, z)
    for side in SIDES:
        eye(ship, side)
        antenna(ship, side)
        for z in BANDS:
            ship.set(MID + side * 2, 0, z, "skid")

    # the engine in her abdomen, its funnel between the hind wings, her pipes in the bilge
    lay(ship, plan_box(12, 18, 14, 14), 9, "blue")
    drive(ship, "steam_engine_small", MID - 1, FLOOR + 1, 15)
    store(ship, "steam", 18, FLOOR + 1, 14)
    funnel(ship, MID, 10, 13, 16, wall="deepslate_tiles", band="brass", lip="slim")
    ship.set(MID, 14, 15, "white_light")
    for x in (14, 16):
        for z in (15, 17):
            ship.set(x, 11, z, "conduit")
    branch = [(x, 3, 18) for x in range(10, 21) if x not in (14, 15)]
    duct(ship, "steam", [(14, 4, 17), (14, 3, 17), (14, 3, 18), (15, 3, 18), (15, 3, 19)] + branch, replace=True)
    for x, y, z, blows in ((MID, 3, RING, "south"), (10, 2, 18, "down"), (20, 2, 18, "down")):
        ship.remove(x, y, z)
        jet(ship, "steam", x, y, z, blows)

    # the cockpit in her head
    bridge(ship, MID, FLOOR + 1, 2, telegraph=1, panel=(14, 5, 1))
    ship.put(16, 5, 1, "panel", facing="south")
    for x in (13, 17):
        ship.put(x, 5, 4, "seat", facing="north")
    ship.put(MID, 8, 4, "lamp", hanging="true")
    ship.put(13, 7, 6, "bell", facing="south")
    ship.put(17, 7, 6, "lamp", hanging="true")

    # the map room in her thorax: a chart table under the glass in the deck, a bunk, books, the stair to the deck with barrels under it; on each side
    # a door to a rope ladder, a locker beside it and a row of portholes
    lay(ship, plan_box(14, 16, 9, 11), DECK, "canopy", replace=True)
    for y in range(5, 8):
        lay(ship, plan_box(12, 18, WAIST, WAIST), y, lambda x, y, z: "bookshelf" if abs(x - MID) == 2 and y < 7 else "dark_oak_planks")
    door(ship, MID, 5, WAIST, "south", "dark_oak")
    flight(ship, 18, 5, 9, "south", 4, "birch_stairs", under="soffit")
    for x, y, z in ((18, 5, 11), (18, 5, 12), (18, 6, 12)):
        ship.put(x, y, z, "barrel", facing="west")
    ship.put(MID, 5, 10, "chart_table", facing="south")
    bunk(ship, 12, 5, 12, "north", "purple")
    ship.put(14, 5, 12, "lectern", facing="north")
    ship.put(16, 5, 12, "birch_stairs", facing="south")
    ship.put(17, 5, 12, "birch_stairs", facing="south")
    ship.put(18, 5, 7, "clamp", facing="west")
    for x, z in ((13, 8), (17, 8), (13, 12)):
        ship.put(x, 7, z, "lamp", hanging="true")
    lay(ship, plan_box(MID, MID, 4, 8) | plan_box(14, 16, 9, 11) - {(MID, 10)} | {(MID, 12)}, 5, RUG)
    for side, x in ((-1, 11), (1, 19)):
        inboard = "east" if side < 0 else "west"
        for y in (6,) if side > 0 else (5, 6):
            ship.set(x, y, 7, "barrel", facing=inboard)
        ship.put(x, 7, 7, "candle", candles=3)
        door(ship, x, 5, 8, inboard, "dark_oak")
        ladder(ship, x + side, 0, 4, 8, "west" if side < 0 else "east")
        ship.set(x + side, 8, 8, "hull_lantern")
        for z in (9, 10, 12, 14, 16, 18):
            ship.set(x, 6, z, "porthole")

    # the deck: a bench under the windscreen in her collar, planter beds either side of the glass, banks of night flowers on her shoulders and a seat
    # for the stars aft
    ship.put(18, 9, 8, "barrel")
    ship.put(18, 10, 8, "lantern")
    ship.put(12, 9, 13, "composter")
    garden(ship, plan_box(12, 13, 9, 12), 9, rim="birch_trapdoor", blooms=[(12, 9, "cornflower"), (12, 12, "lily_of_the_valley")])
    garden(ship, plan_box(17, 17, 9, 12), 9, rim="birch_trapdoor", blooms=[(17, 9, "allium")])
    for x in (14, 15, 16):
        ship.put(x, 9, 8, "birch_stairs", facing="north")
    ship.put(MID, 9, WAIST, "seat", facing="north")
    ship.put(MID, 10, WAIST, "nameplate", facing="north")
    for side in SIDES:
        for z in range(8, WAIST + 1):
            ship.put(MID + side * 4, 10, z, "lantern" if z in (8, WAIST) else "railing")
        for z, bloom in zip(range(8, WAIST), ("azalea", "white_tulip", "flowering_azalea", "allium", "azalea")):
            ship.set(MID + side * 5, 10, z, "moss_block")
            ship.put(MID + side * 5, 11, z, bloom)
    for x in (13, 17):
        ship.set(x, 9, 14, "porthole")
    for x in (12, 18):
        ship.put(x, 10, 14, "lantern")

    # the engine room: the bunker by the door with its pipe to the boiler, a clear wall to starboard for the player's own chests, and aft of the
    # engine a workbench to port and the galley to starboard
    for x, y, z in ((12, 8, 14), (13, 9, 19), (17, 9, 19)):
        ship.put(x, y, z, "lamp", hanging="true")
    for x, y, z in ((18, 6, 14), (18, 7, 14), (18, 7, 15), (17, 7, 15)):
        ship.put(x, y, z, "conduit")
    lay(ship, plan_box(18, 18, 15, 18), FLOOR, "birch_planks", replace=True)
    ship.set(12, 5, 19, "crafting_table")
    ship.set(12, 5, RING, "cartography_table")
    ship.set(18, 5, 19, "smoker", facing="west")
    ship.set(18, 5, RING, "barrel", facing="west")

    # the lantern room: a supper table under a lamp, and a telescope and a seat at the window in the tip of her tail, where the jack o'lanterns under
    # the glass turn their faces to their neighbors; the rug and small carpets cover the tops of those in the room
    for z, name, more in ((22, "dark_oak_stairs", dict(facing="south", half="top")), (23, "dark_oak_slab", dict(type="top")),
                          (24, "dark_oak_stairs", dict(facing="north", half="top"))):
        ship.set(MID, 5, z, name, **more)
    ship.put(MID, 6, 24, "candle", candles=2)
    ship.put(MID, 8, 23, "lamp", hanging="true")
    for x, facing in ((14, "east"), (16, "west")):
        ship.put(x, 5, 23, "seat", facing=facing)
    ship.put(MID, 5, 25, "seat", facing="south")
    for y, z in ((5, 27), (6, 27), (6, 26)):
        ship.put(MID, y, z, "conduit")
    for x, z, facing in ((14, 27, "west"), (16, 27, "east"), (MID, 28, "east")):
        ship.set(x, 5, z, "jack_o_lantern", facing=facing)
    for x, z in ((14, 27), (16, 27), (12, 21), (18, 21)):
        ship.put(x, 6, z, "orange_carpet")
    lay(ship, plan_box(13, 17, 21, 25), 5, RUG)
    ship.put(MID, 8, 28, "white_light")
    ship.put(MID, 9, 26, "pennant")
    for x, facing in ((10, "west"), (20, "east")):
        ship.put(x, 7, 18, "nameplate", facing=facing)

    lift(ship, roots, 1.6)
    light(ship)
    return finish(ship)
