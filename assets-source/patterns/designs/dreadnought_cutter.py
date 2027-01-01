"""The Sovereign: the royal palace, when the court travels. A ship of the line in red, ivory and gilt under three envelopes bound together,
a tall lancet between two petals that curl over the rails, so that from ahead she shows a fleur-de-lis against the sky. A great gold lily is
on each flank of the lancet, a gold crown on her tail, and long banners with crowns on them hang from the petals.

A gilded beak leads the way, with a crown on its tip under the bowsprit and an anchor on each bow. The guests come up the boarding ramps on
either side on to the gallery of the great hall, which lies under the waist: two floors high, with columns, a wide stair down and a red carpet
to the throne. Behind the throne, through a wall of glass, the aether engine stands on show in a hall of its own. The guard room is under the
forecastle deck, with the guards' bunks below it; and in the forefoot below them, through a door under the wide stair, is the treasury.

The stern castle climbs in steps, with an arcade along its main deck. From the waist a grand stair rises between garden terraces to the
bridge, on the forward edge of the quarterdeck. Behind the bridge is the chart room, and on top of it, on the poop, more garden and an
orangery. Inside the castle, the banqueting hall fills the main deck, with the kitchen under it, and the stores and the wine cellar under that.
The king lives in the stern: his saloon is open through two floors behind the great window, his bed stands on the upper floor and looks out
through it, and his library is below, over the jets. A turret on each quarter has a small room on both floors: one for breakfast, one for music,
a study and an observatory."""
from shipkit import *

CX, MID = 15.5, 15                                                  # the ship's middle, and its middle column
HOLD, GALLERY, DECK, QUARTER, POOP = 0, 5, 10, 14, 18               # the floors; the forecastle deck is level with the quarterdeck
FORE, HALL, THRONE, KITCHEN, ROYAL, STERN = 20, 21, 45, 58, 66, 76  # the walls across her: behind the forecastle, before the hall, behind the
                                                                    # throne, before the kitchen, before the royal rooms, and the stern
BREAK, HOUSE = 45, 56                                               # the forward edges of the quarterdeck and the poop
GILT, RED, IVORY, GOLD = "stripped_oak_wood", "red_concrete", "smooth_sandstone", "yellow_concrete"
BLOOMS = ("red_tulip", "white_tulip", "oxeye_daisy", "poppy", "lily_of_the_valley")
HIDES = {"minecraft:" + n for n in (GILT, RED, IVORY, GOLD, "red_wool", "white_wool", "spruce_planks", "dark_oak_planks", "birch_planks",
                                    "mangrove_planks")}             # what may be left out where nobody can see it
FAMILIES["gilt"] = (GILT, "oak_stairs", "oak_slab")
FAMILIES["tile"] = ("mangrove_planks", "mangrove_stairs", "mangrove_slab")


def build(steam=False):
    ship = Ship("dreadnought_cutter", "dreadnought", (31, 48, 80))
    hull = lay_hull(ship)
    decks(ship, hull)
    beak(ship, hull)
    turrets(ship)
    stern(ship, hull)
    windows(ship, hull)
    bags = envelopes(ship)
    tail(ship, bags)
    rigging(ship)

    entry_ports(ship)
    great_hall(ship)
    waist(ship)
    forecastle(ship)
    grand_stair(ship)
    poop_garden(ship)
    orangery(ship)
    rails_all_round(ship, hull)
    copy_to_starboard(ship)

    engine_hall(ship)
    guard_rooms(ship)
    stores(ship)
    kitchen(ship)
    library(ship)
    banqueting_hall(ship)
    saloon(ship)
    turret_rooms(ship)
    bedchamber(ship)
    chart_room(ship)
    bridge_deck(ship)
    lights_and_flags(ship)
    lighten(ship)
    gas(ship, bags.room, 5.92)
    for x, y, z in light(ship):
        if y > POOP + 2 and (2 * MID - x, y, z) not in ship.cells:  # the lanterns in the rigging come in pairs
            name, props, trim = ship.cells[x, y, z]
            ship.cells[2 * MID - x, y, z] = [name, dict(props), trim]
    return finish(ship)


def stand(ship, y, name, *places):
    """Stands the same thing on a floor at each (x, z)."""
    for x, z in places:
        ship.put(x, y, z, name)


def cover(ship, y, plan, name):
    """Lays a carpet over the free cells of a plan that have a floor under them."""
    for x, z in sorted(plan):
        if (x, y, z) not in ship.cells and (x, y - 1, z) in ship.cells:
            ship.put(x, y, z, name)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 2 * MID - x


def lighten(ship):
    """Leaves out the blocks that nobody can ever see, walled in on all six sides by others that hold together without them."""
    ways = list(DIRECTIONS.values())
    for x, y, z in sorted(ship.cells):
        beside = [(x + a, y + b, z + c) for a, b, c in ways]
        if not all(ship.at(*p) in HIDES for p in beside + [(x, y, z)]):
            continue
        near = {(x + a, y + b, z + c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1) if (a, b, c) != (0, 0, 0)} & set(ship.cells)
        seen, queue = {beside[0]}, [beside[0]]
        for p in queue:
            for n in {(p[0] + a, p[1] + b, p[2] + c) for a, b, c in ways} & near - seen:
                seen.add(n)
                queue.append(n)
        if seen.issuperset(beside):
            ship.remove(x, y, z)


def copy_to_starboard(ship):
    """Makes the starboard half the mirror of the port half, openings and all."""
    for cell in [c for c in ship.cells if c[0] > MID]:
        ship.remove(*cell)
    mirror(ship)


# ---- the hull and the stern castle -----------------------------------------------------------------------------------------

class Galleon(Hull):
    """The hull and the stern castle in one skin: round under the main deck and fine at the forefoot, the upper floors of the castle a block
    narrower each, and the walls of its main deck set in behind an arcade."""

    def _width(self, y, z):
        if not self.z0 <= z <= self.z1 or y < self.keel(z):
            return -1
        k, b, p = self.keel(z), self.beam(z), self.section(z)
        w = 6.5 + max(0, 24 - z) * .5
        if y < w:
            b *= (1 - (1 - (y - k) / max(.5, w - k)) ** p) ** (1 / p) * (1 - self.fine(z) * max(0, 1 - y / 6.5) ** 1.3)
        elif z > BREAK - 2:
            b -= (y > QUARTER + 1) + (y > POOP + 1) + (BREAK + 1 <= z < ROYAL and DECK + 1 <= y < QUARTER)
        return max(.5, b)

    fine = staticmethod(curve((10, .8), (16, .7), (24, .35), (31, 0)))


def lay_hull(ship):
    """A sharp raked bow, a sheer that climbs in steps from the waist to the poop, and a broad flat stern. Dark oak below a gilt wale, then
    bands of red and ivory between gilt lines; the lines run up toward the bow. A gilt stem runs down into a gilt keel."""
    hull = Galleon(CX, 8, 77, beam=curve((8, .5), (10, 1.5), (13, 3.6), (17, 6), (22, 8.1), (28, 9.3), (34, 9.5), (62, 9.5), (70, 9.2), (77, 8.5)),
                   keel=curve((8, 10.5), (9.2, 7), (11, 4), (13.5, 1.8), (18, .5), (22, 0), (61, 0), (66, .5), (71, 1.4), (77, 2.8)),
                   sheer=curve((8, 18.6), (12, 17), (17, 16.1), (20.6, 16), (23.4, 12), (41.6, 12), (45, 16), (52.6, 16), (56, 20), (77, 20)),
                   section=curve((8, 1.2), (14, 1.6), (20, 2.4), (28, 4.2), (62, 4.4), (70, 3.4), (77, 2.8)))

    def planking(x, y, z):
        bow, counter = max(0, 26 - z) ** 1.5 * .07, max(0, z - 62) ** 1.3 * .055
        if y >= math.floor(hull.sheer(z + .5) - .3): return "gilt"
        if x == MID and (hull.half(y + .5, z - .5) < 0 or hull.half(y - .5, z + .5) < 0): return GILT
        if y - bow - counter < 4: return "dark_oak"
        if y - bow - counter < 5: return GILT
        if y - bow < 9: return RED
        if y - bow < 10 or z > 44 and y in (QUARTER, POOP): return GILT
        return RED if QUARTER < y < POOP and 44 < z < ROYAL else IVORY
    hull.draw(ship, planking, ribs=0)
    return hull


BEAMS = (48, 52, 56, 60)                                            # the gilt beams over the banqueting hall, from column to column
DIADEM = ("#..#..#", "##.#.##", "#######")


def decks(ship, hull):
    """The floors and the bulkheads. The hull's own bottom is the floor of the hall, the engine hall and the stores. Gilt pilasters divide the
    longer walls. At the head of the banqueting hall a gold crown on red is let into the wall, and a screen of glass parts its foot from the
    saloon."""
    def posts(name, *out):
        return lambda x, y, z: GILT if abs(x - MID) in out else name

    def crown(x, y, z):
        return GILT if abs(x - MID) == 4 else IVORY if abs(x - MID) > 4 else GOLD if DIADEM[13 - y][x - 12] == "#" else "red_wool"

    def screen(x, y, z):
        return "birch_planks" if abs(x - MID) > 7 else GILT if abs(x - MID) in (1, 4, 7) else "glass_pane"
    hull.floor(ship, GALLERY, "spruce_planks", lambda x, z: z <= 25 or z >= KITCHEN or abs(x - MID) >= (5 if z < THRONE else 6))
    hull.floor(ship, DECK, "spruce_planks", lambda x, z: not (abs(x - MID) <= 2 and 28 <= z <= 37))
    hull.floor(ship, QUARTER, lambda x, z: GILT if z in BEAMS else "spruce_planks",
               lambda x, z: z <= FORE or z >= BREAK and (z < 68 or abs(x - MID) >= 6))
    hull.floor(ship, POOP, "spruce_planks", lambda x, z: z >= HOUSE)
    for z, y0, y1, name in ((HALL, 1, 5, IVORY), (HALL, 6, 9, posts(IVORY, 2, 6)), (THRONE, 1, 9, IVORY), (KITCHEN, 1, 4, "dark_oak_planks"),
                            (KITCHEN, 5, 9, posts(IVORY, 3, 6)), (ROYAL, 6, 9, posts("birch_planks", 2, 6)), (FORE, 11, 13, IVORY),
                            (BREAK, 11, 13, crown), (ROYAL, 11, 13, screen), (HOUSE, 15, 17, RED)):
        hull.bulkhead(ship, z, y0, y1, name)


def beak(ship, hull):
    """The gilded beak: a slender knee sweeping out from the stem, a railed grating on it, the crown on its tip and the bowsprit over it; and an
    anchor hanging from a gilt cathead on each bow."""
    low = curve((1, 11.2), (3, 10.6), (5, 9.6), (7, 8.2), (9, 6), (11, 3.2))
    for z in range(1, 12):
        for y in range(3, 12):
            if low(z + .5) <= y + .5 and (MID, y, z) not in ship.cells and hull.half(y + .5, z + .5) < 1:
                ship.put(MID, y, z, GILT if y == 11 or low(z + .5) > y - 1.2 else RED)
    half = curve((1, .8), (4, 1.4), (7, 2.6), (10, 4.2), (13, 6))
    edge = {z: 16 - round(half(z + .5)) for z in range(1, 13)}
    for z, out in edge.items():
        for x in range(out, MID + 1):
            for at in both(x):
                if (at, 12, z) not in ship.cells and (at, 12, z) not in hull.body.room:
                    ship.put(at, 12, z, GILT if x == out or z < 5 else "oak_slab[type=top]")
                if z > 5 and x <= edge[z - 1] and (at, 13, z) not in ship.cells:
                    ship.put(at, 13, z, "oak_fence")
        if z > 5 and (out + 1, 11, z) not in ship.cells and out < MID:
            for at, way in zip(both(out + 1), ("west", "east")):
                ship.set(at, 11, z, "oak_stairs", facing="east" if way == "west" else "west", half="top")
    for x, z in plan_box(13, 17, 1, 5, cut=1):
        far = max(abs(x - MID), abs(z - 3)) == 2
        ship.put(x, 13, z, "raw_gold_block" if far else "red_wool")
        if not far or x == MID or z == 3:
            ship.put(x, 14, z, GOLD if far else "red_wool")
    ship.put(MID, 15, 3, "raw_gold_block")
    ship.put(MID, 11, 0, "figurehead")
    for z in range(14):
        up = 32 + (13 - z) // 2
        for h in (up, up + 1):
            cell = (MID, h // 2, z)
            whole = up % 2 == 0
            if whole or cell not in ship.cells or ship.at(*cell).endswith("_slab"):
                ship.set(*cell, "stripped_dark_oak_log[axis=z]" if whole else f"dark_oak_slab[type={'top' if h % 2 else 'bottom'}]")
    ship.put(MID, 20, 0, "pennant", facing="south")
    anchors(ship)


def anchors(ship):
    """An anchor on each bow: a wooden stock, an iron shank and flukes, hanging by a chain from a gilt cathead."""
    for x, side in zip(both(7), (1, -1)):
        for k in range(1, 6):
            if (x + side * k, 14, 17) in ship.cells:
                break
            ship.put(x + side * k, 14, 17, GILT)
        ship.put(x, 14, 17, GILT)
        ship.put(x, 13, 17, "chain")
        for z in (16, 17, 18):
            ship.put(x, 12, z, "stripped_dark_oak_log[axis=z]")
        for y in (8, 9, 10, 11):
            ship.put(x, y, 17, "polished_blackstone")
        for z, out in ((16, "north"), (18, "south")):
            ship.put(x, 8, z, f"polished_blackstone_stairs[facing={OPPOSITE[out]},half=top]")
            ship.put(x, 8, 2 * z - 17, f"polished_blackstone_stairs[facing={out}]")
            ship.put(x, 9, 2 * z - 17, "polished_blackstone_slab")


def turrets(ship):
    """An eight-sided turret on each quarter, corbeled out from the hull, with gilt corners and a window in every face: a room on each of two
    floors, the upper one open into the tall red spire."""
    r = curve((6, .4), (7.5, 1.6), (9, 2.9), (10, 3.5), (18, 3.5), (18.2, 4.5), (19.2, 4.1), (20.6, 3.1), (22.4, 2.2), (24.4, 1.4), (26, .5),
              (29, .5))

    def across(x, z):
        return math.hypot(abs(x - CX) - 10, z - 71.5)

    def paint(x, y, z):
        out, along = abs(abs(x - MID) - 10), abs(z - 71)
        if y in (9, 10, 14, 18) or y > 26 or y < 9: return "gilt"
        if y > 18: return "tile"
        if out == along == 2: return GILT
        return "glass_pane" if y in (12, 13, 16, 17) and 0 in (out, along) else IVORY
    form(ship, lambda x, y, z: 6 <= y <= 29 and across(x, z) <= r(y), (1, 6, 67), (29, 29, 76), paint, about=CX)
    for x in range(2, 10):
        for z in range(68, 75):
            for at in both(x):
                for y in (11, 12, 13, 15, 16, 17):
                    if across(at + .5, z + .5) < 2.4 or x > 5 and 70 <= z <= 72:
                        ship.remove(at, y, z)
                for y in (DECK, QUARTER):
                    if x < 9 and across(at + .5, z + .5) < 3 and (at, y, z) not in ship.cells:
                        ship.put(at, y, z, "spruce_planks")
    for x in both(5):
        mast(ship, x, 20, 71, name="chain")
        ship.put(x, 19, 71, "lamp", hanging="true")


# The stern from side to side, x 7 to 23, from the top of the taffrail down: G gilt, R red, I ivory, Y gold, B brass, d dark oak, p a pane.
SHIELD = {23: "......GGGGG......", 22: "....GGRRYRRGG....", 21: "...GYRRRYRRRYG...", 20: "..GRYYRYYYRYYRG..", 19: "..GRYYYYYYYYYRG.."}
GALLERIES = {18: "GGGGGGGGGGGGGGGGG", 17: "GIIGppGpppGppGIIG", 16: "GppGppGpppGppGppG", 15: "GppGppGpppGppGppG", 14: "GIIGppGpppGppGIIG",
             13: "GppGppGpppGppGppG", 12: "GppGppGpppGppGppG", 11: "GppGppGpppGppGppG", 10: "GGGGGGGGGGGGGGGGG", 9: "GIIGIIGIIIGIIGIIG",
             8: "GppGppGpppGppGppG", 7: "GppGppGpppGppGppG", 6: "GRRGRRGRRRGRRGRRG", 5: "GGBBBGGBBBGGBBBGG", 4: "ddBBBddBBBddBBBdd",
             3: "ddBBBddBBBddBBBdd"}
PAINTS = {"G": GILT, "R": RED, "I": IVORY, "Y": GOLD, "B": "brass", "d": "dark_oak_planks", "p": "glass_pane"}


def stern(ship, hull):
    """The stern: five bays of leaded windows between gilt mullions, three rows high, over the jets; the balcony; the king's crown on the
    taffrail, three great lanterns over it, and the twin rudders between the jets."""
    for x, y, z in sorted(hull.body.skin):
        if z == STERN and y in GALLERIES:
            ship.set(x, y, z, PAINTS[GALLERIES[y][x - 7]])
    for y, row in SHIELD.items():
        for x, c in enumerate(row, 7):
            if c != ".":
                ship.set(x, y, STERN, PAINTS[c])
    for z, half in ((77, 6), (78, 5), (79, 3)):
        for x in range(MID - half, MID + half + 1):
            ship.put(x, DECK, z, IVORY if z < 79 and abs(x - MID) < half - 1 else GILT)
            if z == 77:
                ship.put(x, DECK - 1, z, "oak_stairs", facing="north", half="top")
    lantern(ship, MID, 24, STERN)
    for x in both(9):
        lantern(ship, x, 21, STERN)
    for x in both(12):
        for z, y0, y1 in ((77, 2, 7), (78, 2, 6), (79, 3, 5)):
            for y in range(y0, y1 + 1):
                ship.put(x, y, z, GILT if z == 79 or y in (y0, y1) else RED)


def lantern(ship, x, y, z):
    """A lantern as big as a sentry box, with a gilt finial."""
    for a in (-1, 0, 1):
        for c in (-1, 0, 1):
            out = "west" if a > 0 else "east" if a < 0 else "north" if c > 0 else "south"
            for h, half in ((0, "top"), (3, "bottom")):
                ship.set(x + a, y + h, z + c, f"oak_stairs[facing={out},half={half}]" if a or c else GILT)
            for h in (1, 2):
                ship.set(x + a, y + h, z + c, "stripped_oak_log" if a and c else "yellow_stained_glass_pane" if a or c else "shroomlight")
    ship.set(x, y + 4, z, "raw_gold_block")


# ---- the envelopes and the rigging -----------------------------------------------------------------------------------------

LANCET, PETALS = (4, 65), (15, 49)                                  # the rows the middle envelope and the two at its sides run between
HOOPS, BANDS = (12, 13, 25, 37, 49, 50), (25, 37)                   # the gilt hoops round the middle envelope, and the two that bind all three
LILY = (".....#.....", "....###....", "....###....", "....###....", ".##.###.##.", "####.#.####", "##.#.#.#.##", "#..#.#.#..#", "...#####...",
        "....###....", "...#.#.#...")
CROWN = ("...#...", "#.###.#", "##.#.##", "#######", "#######")


def petal_line():
    """The middle line of a side envelope's section, as (out from the ship's middle, height, half its thickness): it springs from the gilt band
    under the lancet, climbs beside it and curls over to a thin lip."""
    thick = curve((0, 1.5), (.3, 2.2), (.52, 2.4), (.72, 1.4), (1, .62))
    ends = (4.8, 5.6, 13, 14.8), (23.6, 32.9, 37, 26.4)              # its two ends and the two points that pull it round, out and up
    return [(*((1 - t) ** 3 * a + 3 * (1 - t) ** 2 * t * b + 3 * (1 - t) * t * t * c + t ** 3 * d for a, b, c, d in ends), thick(t))
            for t in (i / 60 for i in range(61))]


def envelopes(ship):
    """The three envelopes in one skin: a tall lancet, and a petal curling over on each side of it to a gilt lip; so from ahead they are a
    fleur-de-lis. Red above; ivory in the hollow of the petals and, between gilt beams and ribs, on the belly over the decks. Two of the gilt
    hoops bind all three. On the middle of each flank is a great gold lily, with a gilt festoon before and abaft it, and a row of lamps on
    each petal lights it at night."""
    line, known = petal_line(), {}

    def swell(z, ends):
        a, b = ends
        return 0 if not a < z < b else (1 - (abs(z - 31) / (31 - a if z < 31 else b - 31)) ** 2.3) ** .85

    def lancet(x, y, z):
        k = swell(z, LANCET)
        if k < .03:
            return False
        u, v = abs(x - CX) / k, (y - 32.8) / k
        return v <= 12.6 and u <= 6.5 * (1 - (v / 12.6) ** 2.6) if v >= 0 else (u / 6.5) ** 2 + (v / 9.6) ** 2 <= 1

    def petal(x, y, z):
        k = swell(z, PETALS)
        if k < .03:
            return False
        at = round(((abs(x - CX) - 9.6) / k + 9.6) * 8), round(((y - 28.5) / k + 28.5) * 8)
        if at not in known:
            u, v = at[0] / 8, at[1] / 8
            curl = any((u - a) ** 2 + (v - b) ** 2 <= r * r for a, b, r in line)
            under = line[0][0] < u < line[-1][0] and 23.6 + .28 * (u - 4.8) < v < max(b for a, b, r in line if abs(a - u) < 1)
            known[at] = curl, under                                 # in the petal itself; or under it, over the straight line between its ends
        return known[at][0] or known[at][1] and k < .56             # at its two points a petal is closed underneath

    def canvas(x, y, z):
        here = x + .5, y + .5, z + .5
        if not LANCET[0] + 3 <= z <= LANCET[1] - 4: return GILT
        if y < 25 and abs(z - 31) > 12: return GILT if x == MID else "red_wool"
        if y < 25: return "white_wool" if 0 < abs(x - MID) < 4 and (z - 31) % 6 else GILT
        if petal(*here) and not lancet(*here):
            return GILT if z in BANDS or not PETALS[0] + 2 <= z <= PETALS[1] - 3 else "red_wool"
        if z in HOOPS or (abs(x - MID), z) == (3, HOOPS[0] - 1) and y in (29, 36): return GILT      # with these, a whole ring from ahead
        if x == MID and y > 33: return GILT
        if abs(z - 31) < 6: return GOLD if 0 <= 44 - y < len(LILY) and LILY[44 - y][z - 26] == "#" else "red_wool"
        return GILT if HOOPS[1] < z < HOOPS[-2] and y == round(37 + 4 * (min(abs(z - 19), abs(z - 43)) / 6) ** 2) else "red_wool"
    body = form(ship, lambda x, y, z: lancet(x, y, z) or petal(x, y, z), (0, 20, 3), (30, 47, 66), canvas, about=CX, smooth=False)
    trim(ship, body)
    for x, y, ends in ((MID, 32, LANCET), (6, 28, PETALS), (24, 28, PETALS)):
        for z, out in ((ends[0], -1), (ends[1] - 1, 1)):
            while (x, y, z) not in ship.cells:
                z -= out
            for k in (1, 2):
                ship.put(x, y, z + out * k, GILT)
            ship.put(x, y - 1, z + out * 2, "lamp", hanging="true")
    for x in both(6):
        for z in (23, 27, 31, 35, 39):
            ship.put(x, 1 + max(y for a, y, c in body.skin if (a, c) == (x, z)), z, "lamp")
    return body


def trim(ship, body):
    """The trim of the petals: gilt along their lips, and ivory on every face that looks into the hollow under them, the walls that close it
    before and abaft too. And the ends of the after hoop that would show from astern as odd spots are red."""
    solid = set(body.skin) | set(body.room)
    for x, y, z in sorted(body.skin):
        side, out, inward = 1 if x > MID else -1, abs(x - MID), 1 if z < 31 else -1
        here, over, under = ([(MID + side * a, h, z) in solid for a in range(18)] for h in (y, y + 2, y - 1))
        if z in HOOPS[-2:] and x != MID and (x, y, z + 1) not in solid:
            ship.set(x, y, z, "red_wool")
        if ship.at(x, y, z) != "minecraft:red_wool" or out < 7 or abs(z - 31) > 13:
            continue
        if abs(z - 31) == 13:
            hollow = (x, y, z + inward) not in solid and (x, y, z - inward) in solid
        elif out > 11 and not under[out] and not here[out + 1]:
            ship.set(x, y, z, GILT)
            continue
        else:
            hollow = (not here[out + 1] and any(over[out + 2:]) or not under[out] and any(under[:out]) and any(under[out + 1:])
                      or out > 11 and not here[out - 1] and here[out + 1])
        if hollow:
            ship.set(x, y, z, "white_wool")


def tail(ship, bags):
    """The tail of the middle envelope: a tall swept fin with a gold crown on it and a smaller one on each side, all edged with gilt."""
    tall = polygon((49, 42.5), (54, 42.8), (58, 43.8), (62, 45.2), (65, 46), (72, 46), (71, 42.6), (69, 39), (66.6, 35), (65, 32), (60, 32))
    side = polygon((52, 3), (55, 4.6), (59, 7.4), (62.6, 10.2), (68.4, 10.2), (67, 7), (64.6, 4), (63, 2), (55, 2))
    for shape, at in ((tall, lambda a, b: (MID, b, a)), (side, lambda a, b: (MID - b, 32, a)), (side, lambda a, b: (MID + b, 32, a))):
        cells = {(a, b) for a in range(48, 74) for b in range(48) if shape(a + .5, b + .5)}
        for a, b in sorted(cells):
            if at(a, b) not in ship.cells and at(a, b) not in bags.room:
                edge = any((a + i, b + j) not in cells for i, j in ((1, 0), (-1, 0), (0, 1)))
                crown = shape is tall and 0 <= 42 - b < 5 and 0 <= a - 60 < 7 and CROWN[42 - b][a - 60] == "#"
                ship.put(*at(a, b), GILT if edge else GOLD if crown else "red_wool")
    for x in both(12):
        ship.put(x, 33, 63, "lamp")


CLOTH = ("GGGGG", "WWWWW", "YWYWY", "YYYYY", "WWWWW", "RRRRR", "RRRRR", "WRRRW", "WWRWW", "RWWWR", "GRWRG", ".GRG.", "..G..")


def rigging(ship):
    """The masts along the rails, the yards under the envelopes, the shrouds on their channels outside the rail, and the long banners that hang
    from the lips of the petals, a gold crown on each, with a lantern between them."""
    for z, x in ((20, 8), (31, 6), (44, 6)):
        foot = max(y for (a, y, c) in ship.cells if (a, c) == (x, z) and y < 20)
        for at in both(x):
            mast(ship, at, foot + 1, z, name=GILT)
        for a in range(x - 2, MID + 1):
            for at in both(a):
                ship.set(at, 22, z, GILT)
    for z in (31, 44):
        for c in (z - 1, z, z + 1):
            ship.put(5, DECK, c, "oak_slab[type=top]")
        for c in (z - 1, z + 1):
            mast(ship, 5, DECK + 1, c, name="chain")
    for x in both(0):
        ship.put(x, min(y for (a, y, c) in ship.cells if (a, c) == (x, 31) and y > 22) - 1, 31, "lamp", hanging="true")
    dye = {"G": GILT, "W": "white_wool", "R": "red_wool", "Y": GOLD}
    for x in both(1):
        for z in BANDS:
            under = {c: min(y for (a, y, b) in ship.cells if (a, b) == (x, c) and y > 22) for c in range(z - 2, z + 3)}
            top = min(under.values()) - 1
            for c, y in under.items():
                mast(ship, x, top + 1, c, y - 1, name=GILT)
            for row, line in enumerate(CLOTH):
                for c, dyed in enumerate(line, z - 2):
                    if dyed != ".":
                        ship.set(x, top - row, c, dye[dyed])


def windows(ship, hull):
    """The lit windows: a row the length of her sides, with lids over them; along the castle's main deck an arcade of gilt arches with a wide
    window and a lantern in each; two more windows in the story over it; and portholes along the hold, a blind one where the wall behind the
    throne stands."""
    for z in range(27, 66, 4):
        for k in (0, 1):
            for y in (7, 8):
                for at in both(hull.side(y, z + k)):
                    ship.set(at, y, z + k, "glass_pane")
            ship.put(hull.side(9, z + k) - 1, 9, z + k, "oak_trapdoor[facing=west,half=bottom]")
    for z in range(BREAK + 1, ROYAL + 1, 4):
        for y in (11, 12, 13):
            ship.set(6, y, z, GILT)
        if z == ROYAL:
            break
        for k in (1, 2, 3):
            for y in (12, 13):
                ship.set(7, y, z + k, "glass_pane")
        for c, way in ((z + 1, "north"), (z + 3, "south")):
            ship.put(6, 13, c, "oak_stairs", facing=way, half="top")
        ship.put(6, 13, z + 2, "lamp", hanging="true")
    for z in (57, 58, 59, 63, 64, 65):
        for y in (16, 17):
            ship.set(7, y, z, "glass_pane")
    hull.ports(ship, 3, range(25, 70, 4))
    for x in both(hull.side(3, THRONE)):
        ship.set(x, 3, THRONE, "porthole")
    hull.ports(ship, 8, (14, 17, 20))


# ---- on deck: the port half ------------------------------------------------------------------------------------------------

def entry_ports(ship):
    """The guests' way in: a boarding ramp, and beside it a rope ladder for the dock, under a gilt portal, on to the gallery of the hall."""
    for z in (22, 23, 24, 25):
        for y in range(5, 9):
            ship.set(7, y, z, GILT)
            ship.remove(6, y, z)
        ship.set(6, 8, z, "oak_stairs[facing=east,half=top]")
        for y in (6, 7, 8):
            ship.set(8, y, z, GILT)
    for z, hinge in ((23, "left"), (24, "right")):
        for y in (6, 7):
            ship.remove(7, y, z)
        door(ship, 8, GALLERY + 1, z, "east", "mangrove", hinge)
    ship.set(7, GALLERY, 23, "ramp", facing="west")
    ship.set(7, GALLERY, 24, GILT)
    ladder(ship, 6, 0, GALLERY, 24, "west")
    for z in (22, 25):
        ship.put(6, 7, z, "lantern")


def great_hall(ship):
    """The great hall: the wide stair down from the gallery, columns with banners on them, benches along the sides under lamps, the carpet to the
    throne, which stands on a dais under a canopy, and the wall of glass behind it. Red carpets lead round the gallery, and under the stair another
    goes to the door of the treasury."""
    flight(ship, 13, HOLD + 1, 30, "north", 5, "smooth_quartz_stairs", wide=5, under="soffit")
    for z in (26, 30, 34, 38, 42):
        for y in range(1, 10):
            if y != GALLERY:
                ship.set(10, y, z, GILT if y in (1, 4, 9) else "quartz_pillar")
        for y in (4, 9):
            ship.put(11, y, z, "oak_stairs[facing=west,half=top]")
        ship.put(11, 8, z, "red_wall_banner", facing="east")
    rails(ship, [(10, z) for z in range(26, THRONE)] + [(11, 25), (12, 25)], GALLERY + 1)
    for z in range(31, 40):
        stand(ship, 1, "red_carpet", (15, z), (14, z))
        stand(ship, 1, "yellow_carpet", (13, z))
    for x in range(12, 16):
        ship.put(x, 1, 40, "smooth_quartz_stairs", facing="south")
        for z in range(41, 45):
            ship.put(x, 1, z, "smooth_quartz")
    stand(ship, 2, "red_carpet", (14, 41), (15, 41), (14, 42), (15, 42))
    ship.put(MID, 2, 43, "seat", facing="north")
    for y in range(2, 6):
        ship.put(14, y, 44, GILT)
        ship.put(MID, y, 44, "red_wool" if y > 2 else GILT)
    for x in (14, 15):
        ship.put(x, 6, 42, GILT)
        for z in (43, 44):
            ship.put(x, 6, z, "mangrove_slab[type=top]")
    ship.put(MID, 7, 42, "raw_gold_block")
    for x in range(11, 16):
        for y in range(1, 9):
            ship.set(x, y, THRONE, GILT if x == 13 or y == 5 else "glass_pane")
    door(ship, 9, 1, THRONE, "south", "dark_oak")
    door(ship, 8, GALLERY + 1, THRONE, "south", "dark_oak")
    for z in (34, 40):
        chandelier(ship, MID, DECK - 1, z)
    stand(ship, 1, "dark_oak_stairs[facing=west]", (9, 27), (9, 28), *[(8, z) for z in (31, 32, 35, 36, 39, 40)])
    stand(ship, GALLERY - 1, "lamp[hanging=true]", *[(9, z) for z in (28, 32, 36, 40)])
    stand(ship, 1, "red_carpet", *[(x, z) for x in (14, 15) for z in range(HALL + 2, 29)])
    tiles = {(x, z) for x in range(7, 16) for z in range(HALL + 1, THRONE)} - {(MID, HALL + 1)}
    cover(ship, 1, {(x, z) for x, z in tiles if (x + z) % 2}, "white_carpet")
    cover(ship, 1, tiles, "light_gray_carpet")
    up = GALLERY + 1
    ship.put(12, up + 2, HALL + 1, "red_wall_banner", facing="south")
    stand(ship, DECK - 1, "lamp[hanging=true]", (11, 24), (8, 29), (8, 39))
    cover(ship, up, plan_box(8, MID, 23, 24) | {(14, 25), (15, 25)} | {(8 - (30 < z < 37), z) for z in range(25, THRONE)}, "red_carpet")
    cover(ship, up, {(13, 25)}, "yellow_carpet")


def chandelier(ship, x, y, z):
    """Two links of chain, a cross of gilt arms and a lantern under each."""
    for k in (0, 1):
        ship.put(x, y - k, z, "chain")
    ship.put(x, y - 2, z, "oak_fence")
    for a, c in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        ship.put(x + a, y - 2, z + c, "oak_fence")
        ship.put(x + a, y - 3, z + c, "lamp", hanging="true")


def topiary(ship, x, y, z, trunk=1):
    """A clipped tree in a tub."""
    garden(ship, {(x, z)}, y, soil="moss_block", rim="spruce_trapdoor")
    ship.put(x, y + 1, z, "oak_fence")
    for a in (-1, 0, 1):
        for c in (-1, 0, 1):
            for h in (1, 2, 3):
                cell = (x + a, y + trunk + h, z + c)
                if (h == 2 or not (a and c)) and (h != 3 or not (a or c)) and cell not in ship.cells:
                    ship.put(*cell, "flowering_azalea_leaves", persistent="true")


def waist(ship):
    """The waist: a skylight over the hall, let into the deck between gilt beams, with red carpets past it to the doors of the banqueting hall; a
    stair down to the gallery and one up to the forecastle on each side; clipped trees, and benches under the lamps along the rails; and a
    composter and a barrel for whoever works the garden terraces."""
    for z in range(27, 39):
        for x in range(12, 16):
            ship.set(x, DECK, z, GILT if x == 12 or z in (27, 31, 34, 38) else "glass_slab[type=top]")
    up = DECK + 1
    flight(ship, 9, GALLERY + 1, 32, "south", 5, wide=2, under="soffit")
    rails(ship, [(10, z) for z in range(32, 36)] + [(7, z) for z in range(32, 36)] + [(8, 31), (9, 31)], up)
    topiary(ship, 9, up, 26)
    for z in range(FORE + 1, 27):
        stand(ship, up, "red_carpet", (15, z), (14, z))
        stand(ship, up, "yellow_carpet", (13, z))
    stand(ship, up, "red_carpet", *[(11, z) for z in range(27, 39)], (10, 38), (9, 38), *[(8, z) for z in range(38, BREAK)])
    stand(ship, up, "dark_oak_stairs[facing=west]", (7, 28), (7, 29), (7, 37), (7, 38))
    for y, name in ((up, "oak_fence"), (up + 1, "lamp")):
        stand(ship, y, name, (7, 30), (7, 36))
    flight(ship, 9, up, 24, "north", 4, "smooth_sandstone_stairs", wide=2, under="soffit")
    stand(ship, up, "composter", (7, 39))
    stand(ship, up, "barrel[facing=up]", (7, 40))


def forecastle(ship):
    """The forecastle deck: a carpet up to the clamp in the bow, and a bench under a lamp against either bulwark, for the lookouts."""
    up = QUARTER + 1
    for z in range(15, FORE):
        stand(ship, up, "red_carpet", (15, z), (14, z))
        stand(ship, up, "yellow_carpet", (13, z))
    stand(ship, up, "dark_oak_stairs[facing=west]", (11, 15), (11, 16))
    stand(ship, up, "oak_fence", (10, 17))
    stand(ship, up + 1, "lamp", (10, 17))


def grand_stair(ship):
    """The grand stair from the waist up to the bridge, with a landing at every step, and the garden terraces that climb beside it, each with
    a hedge along its front and a lantern on its corner. The ways to the banqueting hall run between the terraces and the ship's sides."""
    for i, z in enumerate((39, 41, 43, 45)):
        y = DECK + 1 + i
        for x in (13, 14, 15):
            ship.set(x, y, z, "smooth_quartz_stairs", facing="south")
            for c in ((z + 1, z + 2), (z + 1, z + 2), (z + 1,), ())[i]:
                ship.put(x, y, c, "smooth_quartz")
    for i, z in enumerate((39, 41, 43)):
        y = DECK + 1 + i
        for c in (z, z + 1):
            for up in range(DECK + 1, y + 1):
                ship.put(9, up, c, IVORY)
        for x in (10, 11, 12):
            ship.put(x, y, z, IVORY)
            ship.put(x, y, z + 1, "dirt")
            ship.put(x, y + 1, z + 1, BLOOMS[(x + 2 * i) % 5])
        for x in (9, 10, 11):
            ship.put(x, y + 1, z, "flowering_azalea_leaves" if x + i & 1 else "cherry_leaves", persistent="true")
        ship.put(12, y + 1, z, "oak_fence")
        ship.put(12, y + 2, z, "lamp")
        ship.put(9, y + 1, z + 1, "hull_lantern")
    door(ship, 8, DECK + 1, BREAK, "south", "mangrove")
    rails(ship, [(x, BREAK) for x in range(8, 13)], QUARTER + 1)


def poop_garden(ship):
    """The garden on the poop, in the sun abaft the envelopes: beds along both sides, a bed of flowers down the middle with benches along it,
    and the stairs up from the bridge."""
    up = POOP + 1
    flight(ship, 10, QUARTER + 1, 52, "south", 4, "smooth_sandstone_stairs", wide=2, under="soffit")
    rails(ship, [(x, HOUSE) for x in range(11, 16)], up)
    stand(ship, up, "composter", (9, 65))
    stand(ship, up, "barrel[facing=up]", (9, 57))
    garden(ship, plan_box(9, 10, 58, 64), up, rim="oak_trapdoor")
    stand(ship, up, "dark_oak_stairs[facing=east]", (13, 59), (13, 60), (13, 62), (13, 63))
    stand(ship, up, IVORY, (MID, 58), (MID, 64), *[(14, z) for z in range(58, 65)])
    garden(ship, plan_box(MID, MID, 59, 63), up, blooms=[(MID, z, BLOOMS[z % 5]) for z in (59, 60, 62, 63)])
    stand(ship, up + 1, "hull_lantern", (14, 58), (14, 64))


def orangery(ship):
    """The orangery over the stern: a glass vault between gilt ribs, with beds along both sides and a bench before a clipped tree."""
    def vault(x, y, z):
        return abs(x - CX) <= 6.5 and y <= 20.4 + 3.4 * (1 - (abs(x - CX) / 6.5) ** 2.4) ** .5
    form(ship, vault, (9, POOP + 1, ROYAL), (21, 24, 75), lambda x, y, z: GILT if z in (66, 69, 72, 75) else "glass", about=CX)
    door(ship, MID, POOP + 1, ROYAL, "south", "oak")
    garden(ship, plan_box(10, 11, 67, 74), POOP + 1, rim="oak_trapdoor")
    topiary(ship, MID, POOP + 1, 73, trunk=0)
    stand(ship, POOP + 1, "dark_oak_stairs[facing=south]", (14, 71), (15, 71))


def rails_all_round(ship, hull):
    """The rails round the forecastle and the waist, along the two ledges of the castle and round the balcony, which has a lamp at each end; and the
    clamp in the bow."""
    up = QUARTER + 1
    ship.put(MID, up, 14, "clamp")
    rails(ship, [(x, FORE) for x in (8, 11, 12, 13, 14, 15)], up)
    hull.rail(ship, z0=17, z1=43)
    rails(ship, [(6, z) for z in range(BREAK, 68)], up, "oak_fence")
    rails(ship, [(7, z) for z in range(HOUSE, 68)], POOP + 1, "oak_fence")
    stand(ship, DECK + 1, "hull_lantern", (11, 77))
    rails(ship, [(9, 77), (10, 77), (10, 78), (11, 78), (12, 78), (12, 79), (13, 79), (14, 79), (15, 79)], DECK + 1, "oak_fence")


# ---- below and aboard: what is not the same on both sides ------------------------------------------------------------------

def engine_hall(ship):
    """The aether engine on show behind the throne, a brass lantern on either side of the carpet before it, between two catwalks with a ladder
    down from each; its rack of crystals and the engineers' bench stand along the starboard side, and brass pipes run along both. The ducts run
    aft under the kitchen floor to the jets."""
    outlets = drive(ship, "aether_engine_large", MID, HOLD + 1, 50)
    store(ship, "aether", 22, HOLD + 1, 49)
    stand(ship, HOLD + 1, "crafting_table", (22, 51))
    stand(ship, HOLD + 1, "blast_furnace[facing=west]", (22, 52))
    stand(ship, HOLD + 1, "barrel[facing=west]", (22, 53), (22, 54))
    rails(ship, [(x, z) for x in both(9) for z in range(46, 57)], GALLERY + 1)
    for x in both(10):
        ladder(ship, x, HOLD + 1, GALLERY, 57, "north")
    for x in both(7):
        for z in range(46, KITCHEN):
            ship.put(x, 2, z, "conduit")
    stand(ship, GALLERY - 1, "lamp[hanging=true]", *[(x, z) for x in both(8) for z in (48, 53, 57)])
    stand(ship, HOLD + 1, "hull_lantern", (13, 47), (17, 47))
    cover(ship, GALLERY + 1, {(x, z) for x in both(8) for z in range(46, KITCHEN)}, "red_carpet")
    cover(ship, HOLD + 1, plan_box(9, 21, 46, 46) | plan_box(14, 16, 47, 48), "red_carpet")
    for x in both(8):
        stand(ship, DECK - 1, "lamp[hanging=true]", (x, 48), (x, 52), (x, 56))
        door(ship, x, GALLERY + 1, KITCHEN, "south", "dark_oak")
    for x in both(11):
        door(ship, x, HOLD + 1, KITCHEN, "south", "dark_oak")
    ways = {(x, y, z) for x in range(7, 24) for y in (1, 2, 3) for z in range(46, 76)}
    plumb(ship, "aether", outlets, [(x, 4, STERN, "south") for x in (10, 15, 20)] + [(6, 4, 64, "west"), (24, 4, 64, "east")],
          through=("dark_oak_planks",), dear=ways)


def guard_rooms(ship):
    """The guard room under the forecastle deck, with a target in the bow; the guards' eight bunks under that; and in the forefoot, behind the hall
    stair, the treasury with a heap of gold."""
    up = DECK + 1
    door(ship, MID, up, FORE, "north", "dark_oak")
    for x in (12, 13, 17, 18):
        for y in (up + 1, up + 2):
            ship.set(x, y, FORE, "glass_pane")
    stand(ship, up, "dark_oak_slab[type=top]", (MID, 15), (MID, 16))
    stand(ship, up, "spruce_stairs[facing=west]", (14, 15), (14, 16))
    stand(ship, up, "spruce_stairs[facing=east]", (16, 15), (16, 16))
    stand(ship, up, "barrel[facing=up]", (11, 15), (19, 15), (20, 17))
    stand(ship, up + 1, "target", (MID, 10))
    stand(ship, up, "hay", (MID, 10))
    stand(ship, up, "smithing_table", (10, 17))
    stand(ship, up, "grindstone[facing=east]", (10, 18))
    stand(ship, up, "anvil[facing=north]", (20, 18))
    stand(ship, up + 1, "candle[candles=2]", (MID, 15))
    stand(ship, QUARTER - 1, "lamp[hanging=true]", (MID, 17))

    up = GALLERY + 1
    door(ship, MID, up, HALL, "north", "dark_oak")
    for x, z in ((9, 19), (11, 16), (19, 16), (21, 19)):
        bunk(ship, x, up, z, "south", "red")
        stand(ship, up + 1, "dark_oak_slab[type=top]", (x, z), (x, z + 1))
        bunk(ship, x, up + 2, z, "south", "red")
    stand(ship, up, "dark_oak_slab[type=top]", (MID, 16))
    stand(ship, up, "spruce_stairs[facing=west]", (14, 16))
    stand(ship, up, "spruce_stairs[facing=east]", (16, 16))
    stand(ship, up, "barrel[facing=up]", (13, 15), (17, 15))
    stand(ship, up, "chest[facing=east]", (11, 18))
    stand(ship, up, "chest[facing=west]", (19, 18))
    stand(ship, up + 1, "candle[candles=3]", (MID, 16))
    stand(ship, DECK - 1, "lamp[hanging=true]", (MID, 18))

    ship.set(MID, 1, HALL, IVORY)
    door(ship, MID, 2, HALL, "north", "dark_oak")
    stand(ship, 1, "smooth_quartz_stairs[facing=north]", (MID, HALL + 1))
    stand(ship, 2, "chest[facing=east]", (12, 20))
    stand(ship, 2, "chest[facing=west]", (18, 20))
    stand(ship, 2, "barrel[facing=south]", (13, 19), (17, 19))
    stand(ship, 1, "dark_oak_stairs[facing=south]", (MID, 20))
    stand(ship, 2, "raw_gold_block", (14, 17), (MID, 17), (16, 17), (MID, 16))
    stand(ship, 3, "raw_gold_block", (MID, 17))
    stand(ship, 3, "candle[candles=2]", (14, 17), (16, 17))
    stand(ship, GALLERY - 1, "lamp[hanging=true]", (MID, 19))


def stores(ship):
    """The stores: a workbench, two double rows of barrels to walk round, and clear floor along both sides for the crew's own chests. Up a step
    abaft them is the wine cellar, with a table for tasting before a rack of tuns."""
    stand(ship, 1, "crafting_table", (MID, 59))
    for x, side in ((11, "west"), (12, "east"), (18, "west"), (19, "east")):
        for y in (1, 2):
            stand(ship, y, f"barrel[facing={side}]", *[(x, z) for z in range(61, 65)])
    for x in (14, 15, 16):
        ship.set(x, 1, 67, "oak_stairs" if x == MID else "dark_oak_stairs", facing="south")
    for y in (2, 3):
        stand(ship, y, "barrel[facing=north]", *[(x, 72) for x in (12, 13, 14, 16, 17, 18)])
    stand(ship, 3, "candle[candles=3]", (MID, 72))
    stand(ship, 2, "barrel[facing=up]", (MID, 70))
    stand(ship, 3, "candle[candles=2]", (MID, 70))
    stand(ship, 2, "spruce_stairs[facing=west]", (14, 70))
    stand(ship, 2, "spruce_stairs[facing=east]", (16, 70))
    stand(ship, GALLERY - 1, "lamp[hanging=true]", (9, 61), (MID, 62), (21, 61), (9, 66), (21, 66), (12, 69), (18, 69))


def kitchen(ship):
    """The kitchen, over the stores and under the banqueting hall: a brick hearth, the cooks' table before it, a counter under the windows, the
    larder, the table where the crew eats, and the stair the dishes go up by."""
    up = GALLERY + 1
    stand(ship, up, "furnace[facing=south]", (11, 59), (14, 59))
    stand(ship, up, "smoker[facing=south]", (12, 59), (13, 59))
    stand(ship, up + 1, "bricks", (11, 59), (14, 59))
    stand(ship, up + 1, "brick_slab[type=top]", (12, 59), (13, 59))
    for y in (up + 2, up + 3):
        stand(ship, y, "bricks", (11, 59), (12, 59), (13, 59), (14, 59))
    stand(ship, up, "barrel[facing=south]", (10, 59), (16, 59), (17, 59), (18, 59))
    stand(ship, up + 1, "barrel[facing=south]", (16, 59), (17, 59), (18, 59))
    stand(ship, up, "crafting_table", (15, 59))
    stand(ship, up, "smooth_quartz_slab[type=top]", *[(x, z) for x in range(11, 15) for z in (62, 63)], (7, 61), (7, 63), (7, 64))
    stand(ship, up, "stonecutter[facing=east]", (7, 62))
    stand(ship, up, "barrel[facing=east]", (7, 60), (7, 65))
    stand(ship, up, "hay", (8, 65))
    stand(ship, up, "melon", (12, 65))
    stand(ship, up, "pumpkin", (13, 65))
    stand(ship, up, "barrel[facing=up]", (14, 65))
    stand(ship, up, "composter", (20, 65))
    stand(ship, up, "dark_oak_slab[type=top]", (17, 61), (17, 62), (17, 63))
    stand(ship, up, "spruce_stairs[facing=west]", (16, 61), (16, 63))
    stand(ship, up, "spruce_stairs[facing=east]", (18, 61), (18, 63))
    stand(ship, up + 1, "candle[candles=2]", (17, 62))
    stand(ship, up + 1, "cake", (11, 62))
    stand(ship, up + 1, "candle[candles=3]", (14, 63), (7, 64))
    flight(ship, 22, up, 61, "south", 5, wide=2, under="soffit")
    rails(ship, [(20, z) for z in range(61, 65)] + [(21, 60), (22, 60)], DECK + 1)
    stand(ship, DECK - 1, "lamp[hanging=true]", (11, 62), (17, 62))


def library(ship):
    """The library in the stern, over the jets: shelves along the wall, a reading table, a seat the length of its row of windows, and the king's own
    stair up to the saloon."""
    up = GALLERY + 1
    door(ship, MID, up, ROYAL, "south", "dark_oak")
    flight(ship, 11, up, 73, "north", 5, "dark_oak_stairs", under="soffit")
    for y in (up, up + 1, up + 2):
        stand(ship, y, "bookshelf", *[(x, 67) for x in (8, 9, 10, 11, 12, 18, 19, 20, 21, 22)])
    for y in (up, up + 1):
        stand(ship, y, "bookshelf", *[(x, z) for x in both(7) for z in (69, 70, 71)])
    stand(ship, up, "dark_oak_stairs[facing=south]", *[(x, 75) for x in range(9, 22) if abs(x - MID) > 1])
    stand(ship, up, "lectern[facing=north]", (MID, 74))
    stand(ship, up, "dark_oak_slab[type=top]", (14, 71), (15, 71), (16, 71))
    stand(ship, up, "dark_oak_stairs[facing=north]", (MID, 70))
    stand(ship, up, "dark_oak_stairs[facing=west]", (13, 71))
    stand(ship, up, "dark_oak_stairs[facing=east]", (17, 71))
    stand(ship, up + 1, "candle[candles=4]", (MID, 71))
    cover(ship, up, plan_box(11, 19, 68, 73), "red_carpet")
    stand(ship, DECK - 1, "lamp[hanging=true]", (9, 70), (13, 72), (17, 72), (21, 70))


def banqueting_hall(ship):
    """The banqueting hall: one long table with places for thirteen and the king's chair at its after end, between columns with banners on
    them, and sideboards under the windows."""
    up = DECK + 1
    for z in range(49, 61):
        stand(ship, up, "dark_oak_slab[type=top]", (14, z), (15, z), (16, z))
        stand(ship, up + 1, "candle[candles=3]" if z % 4 == 2 else "cake" if z == 55 else "red_carpet", (MID, z))
        if z % 2:
            stand(ship, up, "mangrove_stairs[facing=west]", (13, z))
            stand(ship, up, "mangrove_stairs[facing=east]", (17, z))
    stand(ship, up, "mangrove_stairs[facing=north]", (MID, 48))
    ship.put(MID, up, 61, "seat", facing="north")
    for z in (48, 52, 56, 60):
        for x, side in ((10, "east"), (20, "west")):
            for y, name in ((up, "quartz_pillar"), (up + 1, "quartz_pillar"), (up + 2, GILT)):
                ship.put(x, y, z, name)
            ship.put(x + DIRECTIONS[side][0], up + 1, z, "red_wall_banner", facing=side)
    for x, z in [(x, z) for x in both(8) for z in (49, 53, 57)] + [(8, 61)]:
        stand(ship, up, "barrel[facing=up]", (x, z))
        stand(ship, up, "dark_oak_slab[type=top]", (x, z + 1))
        stand(ship, up + 1, "candle[candles=2]", (x, z + 1))
    cover(ship, up, plan_box(12, 18, 47, 62), "red_carpet")
    stand(ship, QUARTER - 1, "lamp[hanging=true]", (MID, 51), (MID, 55), (MID, 59))
    door(ship, MID, up, ROYAL, "south", "mangrove")


def saloon(ship):
    """The royal saloon behind the great window, open up to the poop: a chandelier, a pair of armchairs at the window, a door on to the balcony, and
    two stairs, one up to the galleries that lead to the bedchamber and the upper rooms of the turrets, and one down to the library."""
    up, over = DECK + 1, QUARTER + 1
    flight(ship, 10, up, 72, "north", 4, "dark_oak_stairs", under="soffit")
    rails(ship, [(12, z) for z in range(69, 74)] + [(11, 73)], up)
    rails(ship, [(x, 67) for x in range(10, 21)] + [(x, z) for x in both(9) for z in range(68, 76) if (x, z) != (9, 69)], over)
    door(ship, MID, up, STERN, "south", "oak")
    stand(ship, up, "seat[facing=south]", (13, 74), (17, 74))
    stand(ship, up, "dark_oak_slab[type=top]", (18, 74))
    stand(ship, up + 1, "candle[candles=3]", (18, 74))
    stand(ship, up, "chest[facing=west]", (10, 69), (10, 70))
    cover(ship, up, plan_box(13, 19, 68, 74), "red_carpet")
    cover(ship, over, {(x, z) for a in both(7) for x in (a, a + (1 if a < MID else -1)) for z in range(68, 73)}, "red_carpet")
    chandelier(ship, MID, POOP - 1, 71)
    for x in both(9):
        garden(ship, {(x, 75)}, up, soil="moss_block")
        ship.put(x, up + 1, 75, "flowering_azalea")


def turret_rooms(ship):
    """The rooms in the turrets. Off the saloon, a nook for breakfast to port and the music corner to starboard; off the galleries, the king's study
    to port, and to starboard the observatory, with a telescope at its window."""
    up, over = DECK + 1, QUARTER + 1
    stand(ship, up, "dark_oak_stairs[facing=west]", (3, 70), (3, 71), (3, 72))
    stand(ship, up, "dark_oak_slab[type=top]", (4, 71))
    stand(ship, up + 1, "cake", (4, 71))
    stand(ship, up, "jukebox", (27, 71))
    stand(ship, up, "note_block[instrument=bass,note=0,powered=false]", (27, 70), (27, 72))
    stand(ship, up + 1, "candle[candles=2]", (27, 70), (27, 72))
    stand(ship, QUARTER - 1, "lamp[hanging=true]", (5, 71), (25, 71))
    stand(ship, over, "bookshelf", (3, 70), (3, 72))
    stand(ship, over, "lectern[facing=east]", (3, 71))
    stand(ship, over + 1, "candle[candles=3]", (3, 70))
    stand(ship, up, "dark_oak_stairs[facing=north]", (25, 69))
    stand(ship, up, "dark_oak_stairs[facing=south]", (25, 73))
    stand(ship, over, "dark_oak_stairs[facing=north]", (5, 69), (25, 69))
    stand(ship, over, "dark_oak_stairs[facing=south]", (5, 73))
    stand(ship, over, "cartography_table", (27, 70))
    stand(ship, over, "oak_fence", (26, 71))
    for x, name in ((25, "lightning_rod[facing=east]"), (26, "brass"), (27, "lightning_rod[facing=east]")):
        ship.put(x, over + 1, 71, name)                             # the telescope
    for y in (up, over):
        for x in both(5):
            cover(ship, y, {(a, z) for a in range(x - 2, x + 3) for z in range(69, 74)}, "red_carpet")


def bedchamber(ship):
    """The royal bedchamber: a great bed under a red canopy, which looks across the saloon to the great window, with the wardrobe and a window seat to
    port and the king's desk to starboard."""
    up = QUARTER + 1
    for x in range(8, 23):
        for y in range(up, POOP):
            ship.put(x, y, 61, "red_wool" if abs(x - MID) < 2 else GILT if abs(x - MID) in (2, 4, 6) else "birch_planks")
    door(ship, 20, up, 61, "south", "mangrove")
    for x in (14, 15, 16):
        bunk(ship, x, up, 63, "north", "red")
        for z in (62, 63, 64):
            ship.set(x, POOP, z, "red_wool")                        # the canopy; from above, the flower bed on the poop hides it
    for y in (up, up + 1):
        stand(ship, y, "oak_fence", (13, 64), (17, 64))
    stand(ship, up + 2, "oak_fence", *[(x, 64) for x in range(13, 18)], *[(x, z) for x in (13, 17) for z in (62, 63)])
    stand(ship, up, "barrel[facing=up]", (12, 62), (18, 62))
    stand(ship, up + 1, "candle[candles=3]", (12, 62), (18, 62))
    stand(ship, up, "chest[facing=south]", (9, 62), (10, 62))
    stand(ship, up, "dark_oak_stairs[facing=west]", (8, 64), (8, 65))
    stand(ship, up, "dark_oak_slab[type=top]", (22, 64), (22, 65))
    stand(ship, up, "dark_oak_stairs[facing=west]", (21, 64))
    stand(ship, up + 1, "candle[candles=2]", (22, 65))
    rug = plan_box(10, 20, 63, 66)
    cover(ship, up, edge_cells(rug), "yellow_carpet")
    cover(ship, up, rug, "red_carpet")
    stand(ship, POOP - 1, "lamp[hanging=true]", (10, 64), (20, 64))


def chart_room(ship):
    """The chart room behind the bridge, with the captain's books."""
    up = QUARTER + 1
    door(ship, MID, up, HOUSE, "south", "mangrove")
    for x in (12, 13, 17, 18):
        for y in (up + 1, up + 2):
            ship.set(x, y, HOUSE, "glass_pane")
    stand(ship, up, "bookshelf", (9, 59), (9, 60), (10, 60))
    for y in (up, up + 1):
        stand(ship, y, "bookshelf", *[(x, 60) for x in range(11, 17)])
    stand(ship, up, "chart_table[facing=south]", (13, 59))
    stand(ship, up, "lectern[facing=west]", (21, 58))
    stand(ship, up, "barrel[facing=west]", (21, 59), (21, 60))
    cover(ship, up, plan_box(11, 20, 57, 60), "red_carpet")
    stand(ship, POOP - 1, "lamp[hanging=true]", (MID, 58))


def bridge_deck(ship):
    """The bridge at the head of the grand stair: helm, telegraph and panel behind a console, a chart table, two seats, and a searchlight in
    each forward corner."""
    up = QUARTER + 1
    stand(ship, up, "dark_oak_planks", *[(x, 47) for x in range(13, 18)])
    bridge(ship, MID, up, 48, telegraph=1, panel=(14, up, 48), chart=(12, up, 49))
    for x in both(13):
        ship.put(x, up, 51, "seat", facing="north")
    for x in both(8):
        ship.put(x, up, 46, "searchlight", facing="north")
    cover(ship, up, plan_box(14, 16, 50, 55), "red_carpet")


def lights_and_flags(ship):
    """The running lights on the petals and over the stern lantern, the ship's bell and her name, and a flag on each turret."""
    ship.put(0, 1 + max(y for (x, y, z) in ship.cells if (x, z) == (0, 31)), 31, "red_light")
    ship.put(30, 1 + max(y for (x, y, z) in ship.cells if (x, z) == (30, 31)), 31, "green_light")
    ship.put(MID, 29, STERN, "white_light")
    ship.put(12, QUARTER + 1, 18, "bell", facing="south")
    ship.put(MID, 6, 77, "nameplate", facing="south")
    for x in both(5):
        ship.put(x, 1 + max(y for (a, y, c) in ship.cells if (a, c) == (x, 71)), 71, "flag", facing="south")
