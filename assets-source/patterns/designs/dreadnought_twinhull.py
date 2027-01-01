"""The Tempest Ark: a gray castle with green spires, riding on two storm-dark airships side by side. A bolt of lightning runs down both flanks of
each hull, its steep strokes lit from within; each nose is a dome of glass in a brass ring, and at each tail stand four swept green fins edged
with gilt. Between the hulls the channel lies open from the bows to amidships.

The gatehouse spans the channel on a pale pointed arch: the helm stands in the oriel over the arch, the war room and the captain's corner behind
it, and a terrace with a beacon on its roof. In the round tower at either corner of it a stair winds up from a garden shed, past a window
bench, to the signal loft in the port tower and the storm chapel in the starboard one. A stone footbridge leads aft over the chasm to the
great hall, with its hearth, its long tables and the galley. Behind the hall rises the keep: the high table, the library over it, the storm
room over that, and a lantern room on the roof.

The aether engine fills a vault under the hall, between the hulls, with two arcs of conduit over it and the engineer's bench at the stern
windows. Boarding ramps lead up to its gate from the channel, and steps lead down from it into the hulls: to port the stores, with the
kitchen and a cellar abreast of the engine, to starboard the barracks, the armory and the smithy. Behind the after screens, before the
jets, lie a cask cellar to port and a sail loft to starboard. Each hull ends forward in a lookout behind the glass of its nose, and carries
its gas under its back.

The hulls' backs are walled gardens: a cherry tree in the port bastion, a well in the starboard one, beds and turf along the walls, and a lawn with
a cherry tree and a cloister walk aft. Winding stairs climb to them through the two open-topped towers, which hold a bell to port and a
searchlight to starboard."""
from shipkit import *

FAMILIES["masonry"] = ("stone_bricks", "stone_brick_stairs", "stone_brick_slab")
FAMILIES["slate"] = ("deepslate_bricks", "deepslate_brick_stairs", "deepslate_brick_slab")
FAMILIES["pale"] = ("polished_diorite", "polished_diorite_stairs", "polished_diorite_slab")

LONG = 70
CX, MID, HULL = 25.5, 25, 9                      # the ship's middle, its middle column, and that of the port hull
VAULT, DECK, BRIDGE = 3, 12, 15                  # the floors: the vault's, that of the gardens and the hall, and the gatehouse's
LIBRARY, STORM, BELLS = 19, 25, 18               # those of the keep's upper rooms, and of the open tops of the stair towers
WALLED = 16, 55                                  # the walled backs: a round bastion ahead of the first row, a round apse behind the second
GATE, HALL, KEEP, VAULTED = (20, 27), (36, 46), (47, 55), (36, 56)      # the first and the last row of each building
PORTS = 5, 7, 9, 20, 22, 24, 39, 41, 43          # the rows of the portholes, three under each falling stroke of the bolt
RIBS = range(2, LONG, 8)                         # the rows of the hulls' frames; the castle's buttresses stand on them
FORE, AFT = 35, 55                               # the timber screens across the galleries, which walk on the hulls' own bottom

STONE = blend(("cracked_stone_bricks", .07), ("mossy_stone_bricks", .04), ("andesite", .05), "stone_bricks")
PALE = "polished_andesite"
GILT, GILT_ACROSS = "stripped_oak_wood[axis=z]", "stripped_oak_wood[axis=x]"
FLAGS = blend(("andesite", .12), ("stone_bricks", .10), PALE)


def build(steam=False):
    ship = Ship("dreadnought_twinhull", "dreadnought", (51, 40, LONG))
    hull = lay_hull(ship)
    tail(ship, hull)
    curtain(ship)
    belfry(ship)
    drum(ship, hull)
    galleries(ship, hull)
    gardens(ship)
    mirror(ship)
    vault(ship, hull)
    bartizans(ship)
    gatehouse(ship)
    footbridge(ship)
    hall(ship)
    keep(ship)
    engine_and_jets(ship)
    stairs(ship)
    bridge_and_war_room(ship)
    great_hall(ship)
    keep_rooms(ship)
    engine_vault(ship)
    stores_and_kitchen(ship)
    barracks_and_workshops(ship)
    aft_holds(ship, hull)
    frames(ship)
    tower_rooms(ship)
    aloft(ship)
    garths(ship)
    banners(ship)
    lights_and_name(ship)
    gas(ship, gasbags(hull), 5.87)
    light(ship)
    return finish(ship)


LEANING = {(1, 0): "west", (-1, 0): "east", (0, 1): "north", (0, -1): "south"}      # the way a stair beside a middle cell leans on it


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 50 - x


# The bolt down a hull's flank, from the nose aft: three long falling strokes, each thrown up again by a short steep one that burns with lamps, and
# forks running on from the feet of the first two. A stroke goes from one (row, height) to another and has a breadth at either end.
STROKES = [((2, 9.2), (16, 4.2), 2.4, 1.6), ((17.4, 10.2), (35, 3.6), 2.5, 1.6), ((36.6, 10.2), (52, 4.4), 2.5, 1.6),
           ((53.2, 9.6), (64, 7.2), 2.2, 1.2), ((16, 4.2), (22, 2.0), 1.2, .9), ((35, 3.6), (42, 1.3), 1.2, .9)]
KICKS = [((15, 4.0), (18.4, 10.9), 2.6, 1.2), ((34, 3.4), (37.6, 10.9), 2.6, 1.2), ((51, 4.2), (54.2, 10.4), 2.6, 1.2)]


def flash(y, z):
    """Whether the bolt crosses a point of the flank: 2 along the hot middle of its steep strokes, 1 elsewhere on it, else 0."""
    for (a, b), (c, d), s, t in KICKS:
        k = (y - b) / (d - b)
        if 0 <= k <= 1 and abs(z - a - (c - a) * k) <= (s + (t - s) * k) / 2:
            return 2 if abs(z - a - (c - a) * k) <= .5 and .08 < k < .88 else 1
    for (a, b), (c, d), s, t in STROKES:
        k = (z - a) / (c - a)
        if 0 <= k <= 1 and abs(y - b - (d - b) * k) <= (s + (t - s) * k) / 2:
            return 1
    return 0


def walled(x, z):
    """Whether a point of the port hull's back lies in its walled garden."""
    a, b = WALLED
    return (z >= a or (x - 9.5) ** 2 + (z - a) ** 2 <= 5.7 ** 2) and (z <= b or (x - 9.5) ** 2 + (z - b) ** 2 <= 5.7 ** 2)


def lay_hull(ship):
    """The port hull: a round-nosed airship fifteen across, cut flat along its back, with the bolt and a few brass portholes down either flank and
    a dome of glass in a brass ring for its nose."""
    swell = curve((2, .56), (3, .63), (5, .78), (8, .92), (11.5, 1), (46, 1), (54, .95), (60, .79), (65, .59), (68, .44))
    axis = curve((2, 7.5), (9, 7), (56, 7), (66, 7.5))

    def inside(x, y, z):
        k = swell(z)
        a, b, n = 7.5 * k, 7 * k, 2.5 if y > 7 else 2.15
        return 3 <= z <= LONG - 3 and y >= 0 and (abs(x - 9.5) / a) ** n + (abs(y - axis(z)) / b) ** n <= 1 and not (y > 13 and walled(x, z))

    def paint(x, y, z):
        if x < 8 or x > 11 and z < VAULTED[0]:
            hot = flash(y + .5, z + .5)
            if hot:
                return "sea_lantern" if hot > 1 and x < 8 else "white_wool"
            if flash(y + 1.5, z + .5):
                return "sandstone"
        if z in RIBS:
            return "black_wool"
        return "deepslate_tiles" if y < 3 else "gray_wool"

    def dome(x, y, z):
        return z >= 0 and math.hypot(x - 9.5, y - 7.5) <= (1.6, 2.5, 3.3)[min(2, int(z))]
    hull = form(ship, inside, (1, 0, 3), (17, 14, LONG - 4), paint, about=9.5, smooth=False)
    for z in PORTS:
        row = [x for x, y, c in ship.cells if (y, c) == (4, z)]
        ship.set(min(row), 4, z, "porthole")
        if z < VAULTED[0]:
            ship.set(max(row), 4, z, "porthole")
    form(ship, dome, (5, 3, 0), (13, 11, 2), lambda x, y, z: "brass" if z == 2 else "canopy", about=9.5, smooth=False)
    return hull


def tail(ship, hull):
    """The cross of swept fins at the tail, and the bell its jet blows through."""
    e = LONG
    shapes = [("x", 9, polygon((e - 16, 12), (e - 10, 15.5), (e - 6, 20), (e - 3.5, 25), (e, 25), (e - 1, 20), (e - 2.2, 16), (e - 2, 8))),
              ("x", 9, polygon((e - 12, 3), (e - 6, 0), (e, 0), (e - 1.4, 2.4), (e - 2, 6))),
              ("y", 7, polygon((e - 15, 4), (e - 9, 1.6), (e - 5, 0), (e, 0), (e - 1.2, 2.4), (e - 2, 8))),
              ("y", 7, polygon((e - 15, 15), (e - 9, 17.4), (e - 5, 19), (e, 19), (e - 1.2, 16.6), (e - 2, 11)))]
    for axis, at, area in shapes:
        for z in range(e - 18, e):
            for v in range(0, 27):
                if area(z + .5, v + .5):
                    cell = (at, v, z) if axis == "x" else (v, at, z)
                    lead = not area(z - .5, v + .5) or not area(z + .5, v + 1.5) and v > 9 or not area(z + .5, v - .5) and v < 7
                    if cell not in ship.cells and cell not in hull.room and not (axis == "x" and v > DECK and z < 61):
                        ship.put(*cell, GILT if lead else "deepslate_tiles" if z % 3 == 0 else "warped")
    for a in range(-3, 4):
        for b in range(-3, 4):
            if 1.5 < math.hypot(a, b) < 2.7:
                ship.set(HULL + a, 7 + b, e - 3, "black_wool")
    bell(ship, HULL, e - 2)


def bell(ship, x, z):
    """The bell round a jet at (x, 7, z): a dark throat and a brass lip."""
    for a in range(-3, 4):
        for b in range(-3, 4):
            if 1.5 < math.hypot(a, b) < 3.3:
                ship.set(x + a, 7 + b, z, "deepslate_bricks")
                if math.hypot(a, b) > 2.6:
                    ship.set(x + a, 7 + b, z + 1, "brass")
                else:
                    ship.remove(x + a, 7 + b, z + 1)


def rim(plan):
    """The cells of a plan with a side open: a wall one block thick round it."""
    return {(x, z) for x, z in plan if any((x + a, z + b) not in plan for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))}


def disc(cx, cz, r):
    """The plan of a round tower: the cells whose middles lie within r of (cx, cz)."""
    return {(x, z) for x in range(int(cx - r) - 1, int(cx + r) + 2) for z in range(int(cz - r) - 1, int(cz + r) + 2)
            if math.hypot(x + .5 - cx, z + .5 - cz) <= r}


def grown(plan):
    """A plan and the cells that touch its sides."""
    return {(x + a, z + b) for x, z in plan for a in (-1, 0, 1) for b in (-1, 0, 1) if abs(a) + abs(b) < 2}


def corbels(ship, plan, y, name="slate"):
    """A course of corbels round a wall: stairs upside down, their backs to it."""
    for x, z in grown(plan) - plan:
        side = next(s for s in HORIZONTAL if (x + DIRECTIONS[s][0], z + DIRECTIONS[s][2]) in plan)
        ship.set(x, y, z, family(name)[1], facing=side, half="top")


def bevel(ship, ring, inner, y, name):
    """A ring of stairs that lean on the plan inside it."""
    for x, z in ring:
        side = next((s for s in HORIZONTAL if (x + DIRECTIONS[s][0], z + DIRECTIONS[s][2]) in inner), None)
        ship.set(x, y, z, family(name)[1] if side else name, **({"facing": side} if side else {}))


def drawn_in(plan):
    """A plan less a cell all round; three by three first loses its corners."""
    if len(plan) == 9:
        a, c = min(plan)
        return plan - {(a, c), (a + 2, c), (a, c + 2), (a + 2, c + 2)}
    return plan - rim(plan)


def spire(ship, plan, y, stages, name="warped"):
    """A pointed roof over the plan of a tower, open underneath: flared eaves on row y, then a plan that draws in by a cell all round after each of
    `stages` rows, every step finished with a ring of stairs, and an iron spike on a finial."""
    bevel(ship, grown(plan) - plan, plan, y, name)
    lay(ship, rim(plan), y, name, replace=True)
    for high in stages:
        y, inner = y + high, drawn_in(plan)
        for row in range(y - high + 1, y + 1):
            lay(ship, rim(plan), row, name, replace=True)
        if inner:
            bevel(ship, plan - inner, inner, y, name)
            lay(ship, rim(inner), y, name, replace=True)
            plan = inner
    x, z = min(plan, key=lambda p: abs(p[0] - sum(a for a, c in plan) / len(plan)) + abs(p[1] - sum(c for a, c in plan) / len(plan)))
    ship.set(x, y + 1, z, "warped_fence")
    ship.set(x, y + 2, z, "bars")


STONES = {"minecraft:" + s for s in ("stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks", "andesite", "polished_andesite")}


def lancet(ship, plane, at, u, y, wide, high, glass="glass_pane"):
    """A window in the wall z == at ("z") or x == at ("x"), its first light at u along the wall and its sill on row y. In one three lights
    wide the middle light is the tallest, so that it comes to a point."""
    def cell(i, j):
        return (u + i, y + j, at) if plane == "z" else (at, y + j, u + i)
    lights = {(i, j) for i in range(wide) for j in range(high if wide < 3 or i == 1 else high - 1)}
    for i, j in lights | grown(lights):
        if (i, j) in lights:
            ship.set(*cell(i, j), glass)
        elif ship.at(*cell(i, j)) in STONES:
            ship.set(*cell(i, j), PALE)


def pointed(half, spring, apex):
    """A test inside(u, y) for the opening of a pointed arch, u out from its middle."""
    h = apex - spring
    r = (h * h + half * half) / (2 * half)
    return lambda u, y: u < half if y < spring else (u + r - half) ** 2 + (y - spring) ** 2 < r * r


def back(ship):
    """The plan of the port hull's walled back."""
    return {(x, z) for (x, y, z) in ship.cells if y == DECK and walled(x + .5, z + .5) and x < 16}


def curtain(ship):
    """The curtain wall round the hull's back, with a buttress over every frame; abreast of the castle the back is open to the court."""
    plan = back(ship)
    wall = edge_cells(plan)
    for x, z in plan:
        ship.remove(x, DECK + 1, z)
        ship.set(x, DECK, z, GILT if (x, z) in wall else FLAGS(x, 0, z))
    for x, z in wall:
        if x > HULL and VAULTED[0] <= z < VAULTED[1]:
            continue
        ship.set(x, 13, z, STONE(x, 13, z))
        merlon = z % 3 or x not in (min(a for a, c in wall if c == z), max(a for a, c in wall if c == z))
        ship.set(x, 14, z, "stone_bricks" if merlon else f"chain[axis={'z' if {(x, z - 1), (x, z + 1)} <= wall else 'x'}]")
    for z in RIBS:
        for x in {min([a for a, c in wall if c == z], default=0), max([a for a, c in wall if c == z], default=0)}:
            if WALLED[0] <= z <= WALLED[1] and (x < HULL or z < GATE[0] or GATE[1] < z < VAULTED[0]):
                out = x - 1 if x < HULL else x + 1
                for y in (12, 13):
                    ship.set(out, y, z, "deepslate_bricks")
                ship.set(out, 14, z, "deepslate_brick_stairs", facing="east" if x < HULL else "west")
                ship.set(x, 14, z, "stone_bricks")
                ship.set(x, 15, z, "lantern")


def belfry(ship):
    """The stair tower on the hull's back, open at the top under a pointed roof."""
    plan = disc(9.5, 40.5, 3.6)
    for y in range(DECK + 1, 23):
        for x, z in rim(plan):
            if y < 19 or y == 22:
                ship.set(x, y, z, PALE if y in (13, 18, 22) else STONE(x, y, z))
            elif abs(x - 9) != 3 and abs(z - 40) != 3 or y == 19:
                ship.set(x, y, z, "stone_bricks")
    for x, z in rim(plan):
        if x == 9 or z == 40:
            for y in (15, 16):
                ship.set(x, y, z, "glass_pane")
        elif abs(x - 9) == 3 or abs(z - 40) == 3:
            side = ("north" if z < 40 else "south") if abs(x - 9) == 3 else "west" if x < 9 else "east"
            ship.set(x, 21, z, "stone_brick_stairs", half="top", facing=side)
    corbels(ship, plan, 22)
    spire(ship, plan, 23, (2, 2, 1, 1, 2))
    lay(ship, plan - rim(plan), BELLS, "spruce_planks")
    for x in range(7, 12):
        ship.put(x, 22, 40, "dark_oak_log", axis="x")
    ladder(ship, 10, DECK + 1, BELLS, 38, "south")
    for z, facing in ((37, "south"), (43, "north")):
        door(ship, 9, DECK + 1, z, facing, "dark_oak")


def drum(ship, hull):
    """The round tower at the gatehouse's port corner, under a tall pointed roof."""
    plan = disc(14.5, 22.5, 3.6)
    for x, z in plan - rim(plan):                                       # the curtain wall stops at the tower
        ship.remove(x, DECK + 1, z)
        ship.remove(x, DECK + 2, z)
    for y in range(6, 25):
        for x, z in rim(plan):
            if y > DECK or 14 < x <= y + 8 and (x, y, z) not in ship.cells and (x, y, z) not in hull.room:      # its foot leans out from the hull
                ship.set(x, y, z, PALE if y in (13, 15, 21) else STONE(x, y, z))
    corbels(ship, plan, 24)
    for x, z, out in ((11, 22, (10, 22)), (14, 19, (14, 18)), (14, 25, (14, 26))):      # windows for the landing and the top room, clear of corbels
        for y in (17, 18, 23, 24):
            ship.set(x, y, z, "glass_pane")
        ship.remove(out[0], 24, out[1])
    for z in (21, 22, 23):                                              # nor any over the door to the gatehouse's roof
        ship.remove(18, 24, z)
    spire(ship, plan, 25, (2, 3, 2, 2, 2))
    for y in (DECK, BRIDGE, 22):                                        # its landings: the garden's, the helm's, the gatehouse roof's
        lay(ship, plan - rim(plan), y, "spruce_planks", replace=True)
    door(ship, 11, DECK + 1, 22, "east", "dark_oak")


def galleries(ship, hull):
    """The hull inside: timber screens across it, the arches that open it to the vault, and the lookout behind the glass in its nose."""
    for z in (FORE, AFT):
        for x, y, zz in sorted(hull.room):
            if zz == z and (x, y, z) not in ship.cells and y < 4:
                ship.put(x, y, z, "dark_oak_log[axis=x]" if y == 3 else "stripped_spruce_wood" if x in (7, 11) else "spruce_planks")
        door(ship, HULL, 1, z, "south", "spruce")
    ship.remove(HULL, 3, AFT)                                           # headroom over the after door: the floor behind it is a block higher
    for x in (8, 9, 10):
        ship.set(x, 4, AFT, "dark_oak_fence")
    for z in range(VAULTED[0] + 2, VAULTED[1] - 1):
        if z not in RIBS:
            for y in range(4, 11):
                for x in range(13, 17):
                    if (x, y, z) in ship.cells and y < DECK:
                        ship.remove(x, y, z)
    for x in range(6, 13):                                              # through the hull's end into the glass
        for y in range(5, 11):
            if math.hypot(x - HULL, y - 7) < 2.5:
                ship.remove(x, y, 3)
    lay(ship, {(x, z) for x, y, z in hull.room if y == 4 and z < 7}, 4, "spruce_planks")
    flight(ship, 8, 1, 10, "north", 4, wide=3, under="soffit")
    ship.put(HULL, 1, 8, "spruce_planks")
    ship.put(HULL, 5, 2, "seat", facing="north")
    ship.put(HULL, 9, 2, "lamp", hanging="true")
    for x in (7, 11):
        ship.put(x, 5, 4, "lamp")
    for x in (6, 12):                                                   # casks and a lamp in the nook on either side of the steps
        for z in (7, 8):
            ship.put(x, 2, z, "barrel", facing="south")
        ship.put(x, 3, 7, "lamp")


def paving(out, z):
    """The vault's floor, `out` from its middle: a pale way in from the gate and round the engine, between gilt edges, on dark tiles."""
    if out < 6 and 41 < z < 49:
        return "polished_deepslate"
    if out == 8 and 38 < z < 54 or z in (38, 54) and 2 < out < 9 or out == 3 and z < 38:
        return GILT_ACROSS if z in (38, 54) else GILT
    return PALE if out < 8 and 38 < z < 54 or out < 3 else "deepslate_tiles"


def vault(ship, hull):
    """The engine vault between the hulls: its floor, its walls and the deck over it."""
    a, b = VAULTED
    for z in range(a, b + 1):
        for x in range(14, 37):
            if (x, DECK, z) not in ship.cells:
                ship.put(x, DECK, z, FLAGS(x, 0, z))
            if (x, VAULT, z) not in ship.cells and 15 < x < 35:
                ship.put(x, VAULT, z, paving(abs(x - MID), z))
    for z in (a, b):
        for x in range(14, 37):
            for y in range(VAULT + 1, DECK):
                if (x, y, z) not in ship.cells and (min(x, 50 - x), y, z) not in hull.room:
                    ship.put(x, y, z, "deepslate_bricks" if z == a else STONE(x, y, z))
    for z in range(a + 2, b - 1):
        for x in both(16):
            if z in RIBS:
                for y in range(4, DECK):
                    ship.set(x, y, z, "polished_deepslate")
            elif z - 1 in RIBS or z + 1 in RIBS:
                ship.set(x, DECK - 1, z, "stone_brick_stairs", facing="north" if z - 1 in RIBS else "south", half="top")
    for x in range(15, 36):
        for z in (a, b):
            ship.set(x, DECK, z, GILT_ACROSS)
    for x in range(15, 36):                                             # the parapet of the terrace over the stern
        ship.set(x, DECK + 1, b, STONE(x, 0, b))
        ship.set(x, DECK + 2, b, "stone_bricks" if x % 3 != 1 else "chain[axis=x]")
    for x in (14, 15, 16, 34, 35, 36):                                  # and those of the court over the chasm
        ship.set(x, DECK + 1, a, STONE(x, 0, a))
        ship.set(x, DECK + 2, a, "stone_bricks" if x not in (15, 35) else "chain[axis=x]")
    gate = pointed(2.6, 7, 11)
    for x in range(21, 30):
        for y in range(4, 12):
            u = abs(x + .5 - CX)
            if gate(u, y + .5):
                ship.remove(x, y, a)
                if y > 8:
                    ship.set(x, y, a, "iron_bars")
            elif gate(u - 1, y + .2):
                ship.set(x, y, a, PALE)
    for x in (17, 31):
        lancet(ship, "z", a, x, 5, 3, 6)
    for x in (18, 30):
        lancet(ship, "z", b, x, 5, 3, 6)
    for x in range(23, 28):
        ship.put(x, VAULT, a - 1, "ramp", facing="north")
    for x in (22, 28):                                                   # and a rope ladder on either side of them, for the dock
        ladder(ship, x, 0, VAULT, a - 1, "north")


def bartizans(ship):
    """A sentry's turret on either corner of the stern terrace, corbeled out over the hull's shoulder, with a seat at its windows."""
    b = VAULTED[1]
    for x in both(16):
        ring = plan_box(x - 1, x + 1, b, b + 2)
        for y in range(DECK - 1, 17):
            for a, c in ring - {(x, b + 1)}:
                ship.set(a, y, c, GILT_ACROSS if y == DECK else PALE if y == 16 else STONE(a, y, c))
        ship.set(x, DECK, b + 1, PALE)
        for y in (DECK + 1, DECK + 2):
            ship.remove(x, y, b)
            ship.remove(x, y, b + 1)
        for a, c in ((x, b + 2), (x - 1 if x < MID else x + 1, b + 1), (x + 1 if x < MID else x - 1, b + 1)):
            ship.set(a, DECK + 2, c, "glass_pane")
        corbels(ship, {(a, c) for a, c in ring if c > b}, DECK - 2)
        spire(ship, ring, 17, (1, 1, 2))
        ship.put(x, 17, b + 1, "stripped_spruce_wood")
        ship.put(x, 16, b + 1, "lamp", hanging="true")
        ship.put(x, DECK + 1, b + 1, "seat", facing="south")


def gatehouse(ship):
    """The gatehouse over the channel, on an arch from hull to hull, with the helm in the oriel over the arch."""
    a, b = GATE
    arch, outer = pointed(8.6, 3, 12.7), pointed(10.2, 2.4, 14.4)

    def span(x, y, z):
        u = abs(x - CX)
        return not arch(u, y) and (outer(u, y) if z < a else u < 9 + max(0, y - 8))

    def ring(x, y, z):
        return "pale" if z < a or z == b and outer(abs(x + .5 - CX), y + .5) else "masonry"
    for lo, hi in ((a - 1, a), (b, b)):
        form(ship, span, (16, 7, lo), (34, BRIDGE - 1, hi), ring, hollow=False, about=CX)
    plan = plan_box(17, 33, a, b)
    lay(ship, plan, BRIDGE, lambda x, y, z: PALE if (x, z) in rim(plan) else "spruce_planks", replace=True)
    for y in range(BRIDGE + 1, 22):
        for x, z in rim(plan):
            if (x, y, z) not in ship.cells:
                ship.set(x, y, z, PALE if y == 21 else STONE(x, y, z))
    border = rim(plan_box(18, 32, a + 1, b - 1))
    lay(ship, plan, 22, lambda x, y, z: "deepslate_tiles" if (x, z) in border else FLAGS(x, y, z))
    for z, out, side in ((a, a - 1, "south"), (b, b + 1, "north")):
        for x in range(18, 33):
            ship.set(x, 21, out, "deepslate_brick_stairs", facing=side, half="top")
            ship.set(x, 22, out, PALE)
            ship.set(x, 23, out, "stone_bricks")
            ship.set(x, 24, out, "stone_bricks" if x % 3 != 1 else "chain[axis=x]")
    for x in both(17):
        for z in (b - 1, b):
            ship.set(x, 23, z, "stone_bricks")
            ship.set(x, 24, z, "stone_bricks")
    for z in (a, b):
        for x in (18, 30):
            lancet(ship, "z", z, x, 17, 3, 4)
    door(ship, MID, BRIDGE + 1, b, "south", "dark_oak")
    for x in both(17):
        for y in (BRIDGE + 1, 23):
            door(ship, x, y, 22, "west" if x < MID else "east", "dark_oak")
    for x in both(21):
        ship.put(x, 19, a - 1, "blue_wall_banner", facing="north")
    oriel(ship)


def oriel(ship):
    """The helm's oriel, standing out from the gatehouse's front over the head of the arch."""
    a = GATE[0]
    plan = {(x, z) for x in range(22, 29) for z in (a - 1, a - 2)} | {(x, a - 3) for x in range(23, 28)}
    for x in range(23, 28):
        ship.set(x, BRIDGE - 1, a - 2, "deepslate_brick_stairs", facing="south", half="top")
    for x in range(22, 29):
        for y in range(BRIDGE + 1, 21):
            ship.remove(x, y, a)
    lay(ship, plan, BRIDGE, PALE, replace=True)
    for y in range(BRIDGE + 1, 21):
        for x, z in plan:
            if z == a - 3 or x in (22, 28):
                post = (x, z) in ((22, a - 1), (28, a - 1), (23, a - 3), (27, a - 3))
                ship.set(x, y, z, "polished_deepslate" if post else "glass")
                ship.set(x, 21, z, "polished_deepslate")
    y, over = 22, plan | {(x, a) for x in range(21, 30)}
    bevel(ship, {(x, z) for x, z in grown(over) - over if z < a and z >= a - 4}, over, y - 1, "warped")
    while any(z < a for x, z in over):
        ends = min(over)[0], max(over)[0]
        inner = {(x, z) for x, z in over if (x not in ends if z == a else {(x - 1, z), (x + 1, z), (x, z - 1)} <= over)}
        bevel(ship, {(x, z) for x, z in over - inner if z < a}, inner, y, "warped")
        lay(ship, {(x, z) for x, z in inner if z < a}, y, "warped", replace=True)
        y, over = y + 1, inner
    for x, side in ((MID - 1, "east"), (MID + 1, "west")):
        ship.set(x, y, a - 1, "warped_stairs", facing=side)
    ship.set(MID, y, a - 1, "warped")
    ship.set(MID, y + 1, a - 1, "warped_fence")
    ship.set(MID, y + 2, a - 1, "bars")


def footbridge(ship):
    """The stone bridge over the chasm, from the hall's door up to the gatehouse's, with a rail between lantern posts."""
    for z, y in ((35, 12), (34, 13), (33, 13), (32, 14), (31, 14), (30, 15), (29, 15), (28, 15)):
        step = z in (30, 32, 34)
        for x in (24, 25, 26):
            if step:
                ship.set(x, y, z, "stone_brick_stairs", facing="north")
                ship.set(x, y - 1, z, PALE)
            else:
                ship.set(x, y, z, PALE)
        for x in (23, 27):
            ship.set(x, y, z, "stone_bricks")
            ship.set(x, y + 1, z, "dark_oak_fence" if z % 3 else "stone_bricks")
            if z % 3 == 0:
                ship.set(x, y + 2, z, "lantern")


def hall(ship):
    """The great hall over the vault: buttressed walls, a steep roof, and a rose window in the gable over the chasm."""
    a, b = HALL
    for y in range(DECK + 1, 19):
        for x, z in rim(plan_box(17, 33, a, b)):
            if z < b or not 21 <= x <= 29:
                ship.set(x, y, z, PALE if y == 18 else STONE(x, y, z))
    for x in range(16, 35):
        out = abs(x - MID)
        eave = 28 - out                                                 # the roof's height over this column
        for z in range(a - 1, b + 2 if out > 4 else b + 1):
            if out:
                ship.set(x, eave, z, family("andesite" if z == a - 1 else "warped")[1], facing="east" if x < MID else "west")
            else:
                ship.set(x, 27, z, PALE if z == a - 1 else "warped")
                ship.set(x, 28, z, family("andesite" if z == a - 1 else "warped")[2])
        for z in (a, b) if out > 4 else (a,):
            for y in range(19, min(eave, 27)):
                ship.set(x, y, z, STONE(x, y, z))
    for z in range(a, b):
        ship.set(MID, 28, z, "warped_fence")
    for z in (37, 43):
        dormer(ship, z)
    for x in both(17):
        for z in (40, 43):
            lancet(ship, "x", x, z, 14, 2, 4)
        door(ship, x, DECK + 1, 38, "east" if x < MID else "west", "dark_oak")
        ship.set(x, 16, 38, "glass_pane")
        for z in (39, 42, 45):
            out = x - 1 if x < MID else x + 1
            for y in (13, 14, 15, 16):
                ship.set(out, y, z, "deepslate_bricks")
            ship.set(out, 17, z, "deepslate_brick_stairs", facing="east" if x < MID else "west")
    for x in range(22, 29):
        for y in range(19, 26):
            d = math.hypot(x + .5 - CX, y + .5 - 22.5)
            if d < 3.4:
                ship.set(x, y, a, PALE if d > 2.4 else "light_blue_stained_glass" if d > 1.3 else "yellow_stained_glass")
    for x in (18, 30):
        lancet(ship, "z", a, x, 14, 3, 5)
    door(ship, MID, DECK + 1, a, "south", "dark_oak")
    for x in both(22):
        ship.put(x, 16, a - 1, "blue_wall_banner", facing="north")


def dormer(ship, z):
    """A pair of dormers in the slopes of the hall's roof, three rows from z, each with a tall light under a gable of its own."""
    for x, inward in ((18, 1), (32, -1)):
        toward = "east" if inward > 0 else "west"
        for y in (22, 23):
            for c in (z, z + 2):
                ship.set(x, y, c, "stone_bricks")
            ship.set(x, y, z + 1, "glass_pane")
        ship.set(x, 24, z + 1, "stone_bricks")
        for k in (1, 2, 3):
            ship.remove(x + k * inward, 21 + k, z + 1)
        for c in (z, z + 2):
            ship.set(x + inward, 23, c, "stone_bricks")
        for k in range(4):
            ship.set(x + k * inward, 25, z + 1, "warped")
            for c, side in ((z, "south"), (z + 2, "north")):
                if k < 3:
                    ship.set(x + k * inward, 24, c, "warped_stairs", facing=side)
            for c, side in ((z - 1, "south"), (z + 3, "north")):
                if k < 2:
                    ship.set(x + k * inward, 23, c, "warped_stairs", facing=side)
        ship.set(x, 21, z + 1, "warped_stairs", facing=toward)


def keep(ship):
    """The great tower over the stern of the vault: the high table under it, the library, the storm room, and the lantern room on its roof."""
    a, b = KEEP
    top = STORM + 6
    plan = plan_box(21, 29, a, b)
    for y in range(DECK + 1, top):
        for x, z in rim(plan):
            corner = x in (21, 29) and z in (a, b)
            ship.set(x, y, z, "deepslate_bricks" if corner else PALE if y in (LIBRARY, STORM) else STONE(x, y, z))
    for y in (LIBRARY, STORM):
        lay(ship, plan - rim(plan), y, "spruce_planks")
    for y, high in ((14, 5), (20, 5), (26, 4)):
        for z in (a, b):
            if y > 19 or z == b:
                lancet(ship, "z", z, 24, y, 3, high)
        for x in (21, 29):
            lancet(ship, "x", x, 50, y, 3, high)
    arch = pointed(2.6, 15, 18.6)
    for x in range(22, 29):
        for y in range(DECK + 1, LIBRARY):
            if arch(abs(x + .5 - CX), y + .5):
                ship.remove(x, y, a)
    corbels(ship, plan, top - 1)
    out = grown(plan)
    lay(ship, out, top, PALE, replace=True)
    for x, z in rim(out):
        ship.set(x, top + 1, z, "stone_bricks")
        ship.set(x, top + 2, z, "stone_bricks" if (x + z) % 2 == 0 else f"chain[axis={'z' if x in (20, 30) else 'x'}]")
    for x in (20, 30):
        for z in (a - 1, b + 1):
            for y in range(top + 1, top + 5):
                ship.set(x, y, z, "deepslate_bricks")
            ship.set(x, top + 5, z, "bars")
    for x, z in rim(plan_box(23, 27, 49, 53)):
        for y in (top + 1, top + 2):
            ship.set(x, y, z, "stone_bricks" if x in (23, 27) and z in (49, 53) else "glass_pane")
    door(ship, MID, top + 1, 53, "north", "dark_oak")
    for y in (top + 1, top + 2):                                        # the storm light
        ship.set(MID, y, 51, "sea_lantern")
    form(ship, lambda x, y, z: max(abs(x - CX), abs(z - 51.5)) <= 3.6 * (1 - (y - top - 3) / 5.4),
         (21, top + 3, 47), (29, top + 9, 55), "warped", about=CX)
    ship.put(MID, max(y for x, y, z in ship.cells if (x, z) == (MID, 51)) + 1, 51, "bars")


def run(*corners):
    """The cells of a pipe from corner to corner."""
    cells = [corners[0]]
    for a, b in zip(corners, corners[1:]):
        d = [(q > p) - (q < p) for p, q in zip(a, b)]
        while cells[-1] != b:
            cells.append(tuple(c + s for c, s in zip(cells[-1], d)))
    return cells


def engine_and_jets(ship):
    """The aether engine in the middle of the vault, and its ducts: up behind it, across the ship under the deck, and aft down each hull to
    its jet, with a third jet between them in the vault's stern wall."""
    drive(ship, "aether_engine_large", MID, VAULT + 1, 42)
    store(ship, "aether", 31, VAULT + 1, 43, facing="west")
    bell(ship, MID, VAULTED[1])
    for x, z in ((HULL, LONG - 2), (50 - HULL, LONG - 2), (MID, 56)):
        for a in (x - 1, x, x + 1):
            for b in (6, 7, 8):
                ship.set(a, b, z, "deepslate_bricks")
                ship.remove(a, b, z + 1)
        jet(ship, "aether", x, 7, z, "south", replace=True)
    pipes = [run((21, 8, 49), (21, 8, 51), (21, 10, 51)), run((HULL, 10, 51), (50 - HULL, 10, 51)),
             run((MID, 10, 51), (MID, 10, 54), (MID, 7, 54), (MID, 7, 55))]
    for x in (HULL, 50 - HULL):
        pipes += [run((x, 10, 51), (x, 10, 58), (x, 7, 58), (x, 7, LONG - 3))]
    for p in pipes:
        for cell in p:
            ship.remove(*cell)
        duct(ship, "aether", p, replace=True)


def stairs(ship):
    """The ways up: from the vault to the hall, round and round in the two stair towers from the galleries, in the drums, and up the keep."""
    flight(ship, 18, VAULT + 1, 51, "north", 9, "stone_brick_stairs", wide=2, under="soffit")
    for i in range(3, 9):
        for x in (17, 20):
            banister(ship, x, VAULT + 1 + i, 51 - i)
    for x in both(HULL):
        spiral(ship, x, 40, 1, DECK, "south")
    for x in both(14):
        spiral(ship, x, 22, DECK + 1, 22, "west" if x < MID else "east")
    ship.put(25, DECK + 1, 54, "barrel", facing="up")                   # a cask in the crook of the keep's stair
    spiral(ship, 23, 53, DECK + 1, STORM, "north")
    for x, y, z in ((16, BRIDGE + 1, 21), (34, BRIDGE + 1, 23), (22, LIBRARY + 1, 51)):     # half a step up to the stair from the floor beside it
        ship.put(x, y, z, "spruce_slab")
    ladder(ship, 26, STORM + 1, STORM + 6, 50, "south")


ROUND = [(0, -1), (1, -1), (1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1)]      # the eight cells round a newel, clockwise from the bow


def banister(ship, x, y, z):
    """Balusters beside a step on row y, where nothing else stands."""
    if (x, y, z) not in ship.cells:
        for up in (y, y + 1):
            if (x, up, z) not in ship.cells:
                ship.put(x, up, z, "dark_oak_fence")


def spiral(ship, x, z, y0, y1, first, post="stripped_spruce_wood", name="spruce_stairs"):
    """A winding stair round a newel at (x, z), from a floor at y0 - 1 to one at y1: its first step lies on the side `first`, and it climbs clockwise,
    each step low where the climber comes in, with balusters wherever a step off it would be a fall."""
    start = {"north": 0, "east": 2, "south": 4, "west": 6}[first]
    for y in range(y0, y1 + 1):
        ship.set(x, y, z, post)
    for i in range(y1 - y0 + 1):
        a, b = ROUND[(start + i) % 8]
        c, d = ROUND[(start + i - 1) % 8]
        way = next(s for s, v in DIRECTIONS.items() if (v[0], v[2]) == (a - c, b - d) and v[1] == 0)
        for up in range(1, 4):
            if y0 + i + up <= y1 + 1:
                ship.cells.pop((x + a, y0 + i + up, z + b), None)
        ship.set(x + a, y0 + i, z + b, name, facing=way)
        if i and (x + a, y0 + i - 1, z + b) not in ship.cells:
            ship.set(x + a, y0 + i - 1, z + b, name, facing=OPPOSITE[way], half="top")
    for i in range(3, y1 - y0 + 1):
        a, b = ROUND[(start + i) % 8]
        for u, v in ((a * 2, b), (a, b * 2)):
            if max(abs(u), abs(v)) == 2 and all((x + u, y0 + i - k, z + v) not in ship.cells for k in range(1, 4)):
                banister(ship, x + u, y0 + i, z + v)
                for y in range(y0, y0 + 3) if i == 3 else ():           # the first post stands on the floor
                    ship.put(x + u, y, z + v, "dark_oak_fence")


def gasbags(hull):
    """The room for gas under each hull's back: ahead of the stair tower and abaft it, wherever the gardens have soil."""
    port = {(x, y, z) for x, y, z in hull.room if 9 <= y < DECK and (12 <= z < 36 or 45 <= z < 60)}
    return [port, {(50 - x, y, z) for x, y, z in port}]


# ---- the backs of the hulls ----------------------------------------------------------------------------------------------

def gardens(ship):
    """The walled garden along the port hull's back: a horseshoe of beds in the bastion at the bow, a kitchen garden abaft the drum, and past
    the stair tower a lawn with a cloister walk along the curtain."""
    y = DECK
    horseshoe = [(HULL, 11), (6, 13), (12, 13)] + [(x, 12) for x in (7, 8, 10, 11)] + [(x, z) for x in (5, 13) for z in range(14, 18)]
    horseshoe += [(5, z) for z in range(18, 26)]
    borders = [(x, z) for x in (5, 6, 12, 13) for z in range(28, 34)]
    garden(ship, horseshoe + borders, y, blooms=[(7, 12, "cornflower"), (5, 16, "azure_bluet"), (13, 14, "oxeye_daisy"), (6, 28, "cornflower"),
                                                 (12, 33, "allium"), (5, 33, "azure_bluet")])
    for x in (5, 6, 12, 13):
        for z in (27, 34):
            ship.set(x, y, z, "stripped_spruce_wood[axis=x]")
    for x in range(8, 11):
        for z in range(29, 33):
            ship.set(x, y, z, "moss_block")
    paved = {"minecraft:" + s for s in ("polished_andesite", "andesite", "stone_bricks")}
    for x in range(5, 14):                                              # turf round the bastion's tree and along the walls, with a paved way between
        for z in range(12, 36):
            way = 8 <= x <= 10 and z > 17 or x in (7, 11) and 27 < z < 35 or x > 7 and z == 35 or z in (27, 34)
            if not way and ship.at(x, y, z) in paved and ship.at(x, y + 1, z) not in STONES:
                ship.set(x, y, z, "moss_block")
    for x, z in ((8, 29), (10, 32)):
        ship.put(x, y + 1, z, "flowering_azalea")
    for x, z, what in ((12, 19, "composter"), (11, 20, "barrel"), (12, 27, "composter"), (12, 34, "barrel"), (6, 34, "barrel")):
        ship.put(x, y + 1, z, what)
    for z in range(45, 60):                                             # the lawn
        for x in range(8, 14):
            if ship.at(x, y, z) and (x, y + 1, z) not in ship.cells and math.hypot(max(0, z - 54) * 1.1, x - 9) < 5.2:
                ship.set(x, y, z, "moss_block")
    for z in range(44, 53):                                             # the cloister: a roof leaning on the curtain, on posts
        for up in (1, 2, 3):
            ship.set(4, y + up, z, STONE(4, up, z))
        ship.set(5, y + 4, z, "warped_stairs", facing="west")
        ship.set(6, y + 4, z, "warped_slab")
        if z % 4 == 0:
            for up in (1, 2, 3):
                ship.set(6, y + up, z, "dark_oak_fence")
    for z in (46, 47, 49, 50):
        ship.put(5, y + 1, z, "spruce_stairs", facing="west")
    for z in (45, 48, 51):
        ship.put(5, y + 3, z, "lamp", hanging="true")


def tree(ship, x, y, z, high=4, turn=1):
    """A cherry tree with its foot on row y: a broad crown in lobes, a smaller one on it, and sprays of blossom hanging from the edge."""
    for k in range(high):
        ship.set(x, y + k, z, "cherry_log")
    for a, c in ((-turn, 0), (turn, 1)):
        ship.set(x + a, y + high - 1, z + c, "cherry_log[axis=x]")
    crowns = ((0, .9, 0, 3.7, 1.7), (.6 * turn, 2.5, -.5, 2.7, 1.5), (-2.2 * turn, .4, 1.6, 2.3, 1.3), (2.2 * turn, .5, -1.7, 2.2, 1.3))

    def leafy(a, b, c):
        for u, v, w, r, s in crowns:
            lobes = 1 + .13 * math.sin(3 * math.atan2(c - w, a - u) + 1.3 * turn + v)
            if ((a - u) ** 2 + (c - w) ** 2) / (r * lobes) ** 2 + ((b - v) / s) ** 2 < 1:
                return True
        return False
    crown = {(a, b, c) for a in range(-6, 7) for b in range(0, 6) for c in range(-6, 7) if leafy(a, b, c)}
    foot = {(a, c): min(b for u, b, w in crown if (u, w) == (a, c)) for a, b, c in crown}
    for (a, c), b in foot.items():                                      # the sprays, one or two leaves long
        if math.hypot(a, c) > 2.6 and (a * 5 + c * 3 + turn) % 4 == 0:
            crown |= {(a, b - 1, c)} | ({(a, b - 2, c)} if (a + c) % 3 == 0 and b > 0 else set())
    for a, b, c in crown:
        if (x + a, y + high + b, z + c) not in ship.cells:
            ship.put(x + a, y + high + b, z + c, "cherry_leaves")


def garths(ship):
    """What stands in the gardens: a tree in the port bastion, the well in the starboard one, a tree on either lawn, and raised beds and
    lamp posts by the keep."""
    y = DECK + 1
    tree(ship, HULL, y, 15)
    ship.set(HULL, DECK, 15, "dirt")
    for x in both(11):
        tree(ship, x, y, 51, high=5, turn=1 if x < MID else -1)
    for x, z in ((HULL, 15), (11, 51), (39, 51)):
        ship.put(x + 1, y, z, "hull_lantern")
        ship.put(x - 1, y, z, "hull_lantern")
    for cx, cz in ((HULL, 15), (11, 51), (39, 51)):                     # fallen petals
        for x in range(cx - 4, cx + 5):
            for z in range(cz - 4, cz + 5):
                if ship.at(x, DECK, z) == "minecraft:moss_block" and (x, y, z) not in ship.cells and (x * 7 + z * 11 + x * z) % 5 < 2:
                    ship.put(x, y, z, "pink_petals", facing=HORIZONTAL[(x + z) % 4])
    for x in both(20):                                                  # raised beds at the foot of the keep
        garden(ship, [(x, z) for z in range(49, 54)], y, rim="dark_oak_trapdoor",
               blooms=[(x, 49, "cornflower"), (x, 51, "azure_bluet"), (x, 53, "allium")])
    for x, what in ((18, "composter"), (19, "barrel"), (31, "barrel"), (32, "composter")):      # and what their gardener needs
        ship.put(x, y, 47, what)
    for x in both(14):
        for z in (46, 55):
            ship.put(x, y, z, "dark_oak_fence")
            ship.put(x, y + 1, z, "dark_oak_fence")
            ship.put(x, y + 2, z, "lantern")
    x, z = 41, 15                                                       # the well
    for a in (-1, 0, 1):
        for c in (-1, 0, 1):
            side = LEANING.get((a, c))
            if side:
                ship.set(x + a, y, z + c, "stone_brick_slab")
                ship.set(x + a, y + 3, z + c, "warped_stairs", facing=side)
            elif a or c:
                ship.set(x + a, y, z + c, "stone_bricks")
                ship.set(x + a, y + 1, z + c, "dark_oak_fence")
                ship.set(x + a, y + 2, z + c, "dark_oak_fence")
                ship.set(x + a, y + 3, z + c, "warped_slab")
    ship.set(x, DECK, z, "blue_stained_glass")
    ship.set(x, y + 3, z, "warped")
    ship.set(x, y + 2, z, "chain")
    ship.set(x, y + 1, z, "lamp", hanging="true")


# ---- the rooms -----------------------------------------------------------------------------------------------------------

def hung(ship, x, y, z, top=None):
    """A lantern at y on a chain from the ceiling at `top`."""
    ship.set(x, y, z, "lamp", hanging="true")
    for k in range(y + 1, top or y + 1):
        ship.set(x, k, z, "chain")


def board(ship, cells, y, wood="spruce"):
    """A table top over (x, z) cells."""
    for x, z in cells:
        ship.put(x, y, z, f"{wood}_slab", type="top")


def bridge_and_war_room(ship):
    """In the gatehouse: the helm in the oriel, looking down the channel between the noses, and behind it the war room with its chart table, its
    shelves and the captain's corner."""
    y, a = BRIDGE + 1, GATE[0]
    bridge(ship, MID, y, a - 2, telegraph=1, panel=(23, y + 1, a - 2))
    ship.put(23, y, a - 2, "dark_oak_slab", type="top")
    ship.put(27, y, a - 2, "lectern", facing="south")
    ship.put(27, y + 2, a - 2, "bell", facing="south")
    board(ship, [(x, z) for x in range(23, 28) for z in (23, 24) if (x, z) != (MID, 24)], y, "dark_oak")
    ship.put(MID, y, 24, "chart_table", facing="south")
    for x, z, n in ((23, 23, 3), (27, 24, 2), (26, 23, 1)):
        ship.put(x, y + 1, z, "candle", candles=n)
    for x, z, facing in ((22, 23, "east"), (28, 23, "west"), (24, 25, "north"), (26, 25, "north")):
        ship.put(x, y, z, "seat", facing=facing)
    for z in (24, 25, 26):
        for up in (0, 1, 2):
            ship.put(18, y + up, z, "bookshelf")
    ship.put(19, y, 26, "barrel", facing="up")
    ship.put(20, y, 26, "cartography_table")
    bunk(ship, 32, y, 25, "south", "blue")
    for up in (0, 1):
        for z in (25, 26):
            ship.put(29, y + up, z, "bookshelf")
    ship.put(30, y, 26, "chest", facing="north")
    board(ship, [(30, 21), (31, 21)], y, "dark_oak")
    ship.put(31, y + 1, 21, "candle", candles=2)
    ship.put(30, y, 22, "seat", facing="north")
    for x in range(20, 31):
        for z in range(21, 27):
            if (x, y, z) not in ship.cells and (x, z) != (MID, 26):
                ship.put(x, y, z, "blue_carpet" if x in (20, 30) or z in (21, 26) else "light_blue_carpet")
    for z in (23, 24, 25):                                              # the captain's rug
        for x in (31, 32) if z < 25 else (31,):
            ship.put(x, y, z, "white_carpet")
    for x in both(22):
        ship.put(x, y + 3, 26, "blue_wall_banner", facing="north")
    for x in (20, MID, 30):
        hung(ship, x, 20, 23, 22)


def great_hall(ship):
    """In the hall: the open hearth under its copper hood, a long table on either side, the galley corner, and lamps on the collar beams."""
    y = DECK + 1
    for z in (39, 43):
        for x in range(22, 29):
            ship.set(x, 24, z, "dark_oak_log", axis="x")
        for x in both(21):
            hung(ship, x, 18, z, 24)
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            side = LEANING.get((dx, dz))
            if side:
                ship.set(MID + dx, y, 41 + dz, "spruce_log", axis="x" if dx else "z")
                ship.set(MID + dx, 18, 41 + dz, "waxed_cut_copper_stairs", facing=side)
            elif dx:
                ship.set(MID + dx, y, 41 + dz, "polished_blackstone_slab")
            if dx or dz:
                ship.set(MID + dx, 17, 41 + dz, "waxed_cut_copper_stairs", facing=side or ("east" if dx < 0 else "west"))
    ship.set(MID, 18, 41, "waxed_cut_copper")
    ship.set(MID, y, 41, "shroomlight")
    for up in range(19, 27):
        ship.set(MID, up, 41, "chain")
    for x, near, far in ((20, 19, 22), (29, 28, 31)):
        board(ship, [(u, z) for u in (x, x + 1) for z in range(37, 42)], y)
        for z in range(37, 42):
            ship.put(near, y, z, "spruce_stairs", facing="west")
            ship.put(far, y, z, "spruce_stairs", facing="east")
        for z, n in ((37, 3), (39, 2), (41, 4)):
            ship.put(x + z % 4 // 2, y + 1, z, "candle", candles=n)
    for z, what in ((43, "barrel"), (44, "smoker"), (45, "furnace")):
        ship.put(32, y, z, what, facing="west")
    ship.put(31, y, 45, "crafting_table")
    ship.put(30, y, 45, "barrel", facing="up")
    ship.put(32, y + 1, 43, "barrel", facing="west")
    for z in list(range(37, 40)) + list(range(43, 50)):                 # a runner from the door to the hearth, and on to the high table
        for x in (24, 25, 26):
            if (x, y, z) not in ship.cells:
                ship.put(x, y, z, "blue_carpet")
    for z in (44, 45):                                                  # a rail along the stairwell
        ship.put(20, y, z, "dark_oak_fence")
    for x, z in ((18, 42), (32, 42), (18, 45)):
        ship.put(x, 16, z, "blue_wall_banner", facing="east" if x < MID else "west")
    for x in both(22):
        ship.put(x, 17, 37, "blue_wall_banner", facing="south")


def keep_rooms(ship):
    """In the keep: the high table, the library over it, and the storm room with the jar its lightning is kept in."""
    y = DECK + 1
    board(ship, [(x, 50) for x in range(23, 28)], y, "dark_oak")
    for x in (24, 25, 26):
        ship.put(x, y, 51, "seat", facing="north")
    for x, n in ((23, 4), (27, 4), (25, 2)):
        ship.put(x, y + 1, 50, "candle", candles=n)
    hung(ship, MID, 17, 50, LIBRARY)
    y = LIBRARY + 1
    for x, z in ((22, 48), (23, 48), (27, 48), (28, 48), (28, 49), (28, 53), (28, 54), (27, 54)):
        for up in range(3):
            ship.put(x, y + up, z, "bookshelf")
    ship.put(25, y, 54, "dark_oak_fence")
    board(ship, [(x, 48) for x in (24, 25, 26)], y, "dark_oak")          # a desk under the forward window, a bench under the starboard one
    ship.put(24, y + 1, 48, "candle", candles=3)
    ship.put(25, y, 49, "seat", facing="north")
    for z in (50, 51, 52):
        ship.put(28, y, z, "spruce_stairs", facing="east")
    ship.put(26, y, 52, "lectern", facing="north")
    for x in range(23, 28):
        for z in range(49, 54):
            if (x, y, z) not in ship.cells and (x, y - 1, z) in ship.cells and (x > 24 or z < 52):
                ship.put(x, y, z, "blue_carpet")
    hung(ship, 26, 23, 50, STORM)
    y = STORM + 1
    ship.put(MID, y, 51, "polished_deepslate")
    ship.put(MID, y + 1, 51, "sea_lantern")
    ship.put(MID, y + 2, 51, "sea_lantern")
    for (dx, dz), side in LEANING.items():
        for up in (1, 2):
            ship.put(MID + dx, y + up, 51 + dz, "light_blue_stained_glass")
        ship.put(MID + dx, y, 51 + dz, "warped_stairs", facing=side)
        ship.put(MID + dx, y + 3, 51 + dz, "warped_slab")
    ship.put(MID, y + 3, 51, "warped")
    ship.put(MID, y + 4, 51, "conduit")
    for z in (49, 50, 52, 53):
        ship.put(28, y, z, "spruce_slab", type="top")
    ship.put(28, y, 51, "lectern", facing="west")
    ship.put(28, y + 1, 50, "candle", candles=3)
    ship.put(27, y, 49, "seat", facing="east")
    ship.put(28, y, 48, "barrel", facing="up")


def engine_vault(ship):
    """In the vault: the arcs of conduit over the engine, the mooring clamps inside the gate and the lamps outside it, the engineer's bench and a row
    of casks under the stern windows, and the steps down into the galleries."""
    y = VAULT + 1
    for z in (44, 47):                                                  # the arcs
        for x in both(20):
            for up in range(y, y + 7):
                ship.set(x, up, z, "conduit")
        for x in range(20, 31):
            ship.set(x, y + 7, z, "conduit")
    for x, what in ((27, "barrel"), (32, "stonecutter"), (33, "barrel")):      # the engineer's bench
        ship.put(x, y, 55, what, facing="north")
    ship.put(28, y, 55, "crafting_table")
    board(ship, [(x, 55) for x in (29, 30, 31)], y, "dark_oak")
    ship.put(29, y + 1, 55, "candle", candles=3)
    ship.put(31, y + 1, 55, "lightning_rod")
    ship.put(30, y, 54, "seat", facing="south")
    for x in (17, 18, 19):                                              # the casks
        ship.put(x, y, 55, "barrel", facing="north")
    for x in both(22):                                                  # a lamp on a bracket on either side of the gate
        ship.put(x, 8, VAULTED[0] - 1, "dark_oak_fence")
        ship.put(x, 7, VAULTED[0] - 1, "lamp", hanging="true")
    for x, z in ((17, 37), (18, 37), (33, 37)):
        ship.put(x, y, z, "barrel", facing="south")
    ship.put(32, y, 37, "crafting_table")
    for x in both(21):
        ship.put(x, y, 37, "clamp", facing="south")
    ship.put(22, y, 40, "telegraph", facing="south")
    ship.put(28, y, 40, "lectern", facing="south")
    for x in both(14):
        side = "east" if x < MID else "west"
        step = 1 if x < MID else -1
        for z in range(44, 49):
            for k in range(3):
                ship.set(x - 2 * step + k * step, 1 + k, z, "stone_brick_stairs", facing=side)
        for z in list(range(38, 42)) + [43, 49] + list(range(51, 55)):
            ship.put(x + 2 * step, y, z, "railing")
    for x, z in ((19, 39), (31, 39), (20, 53), (30, 53)):
        hung(ship, x, 7, z, DECK)
    for x in both(17):                                                  # lamps on the posts by the steps and the foot of the stair
        for z in (42, 50):
            ship.put(x, 8, z, "dark_oak_fence")
            ship.put(x, 7, z, "lamp", hanging="true")


def stores_and_kitchen(ship):
    """In the port hull: the stores before the vault, barrels in bays along the outer side and clear floor along the inner; abreast of the
    vault the kitchen and a cellar with beds of soul sand."""
    for bay in (12, 20, 28):
        for z in (bay, bay + 1, bay + 3, bay + 4):
            ship.put(6, 1, z, "barrel", facing="east")
            ship.put(5, 2, z, "barrel", facing="up")
    for z in range(12, 35):                                             # a runner; the floor to starboard of it is for the crew's own chests
        for x in (8, 9, 10):
            if (x, 1, z) not in ship.cells:
                ship.put(x, 1, z, "light_gray_carpet" if x == HULL else "cyan_carpet")
    board(ship, [(x, z) for x in (9, 10) for z in (45, 46, 47)], 1)
    for x, z, facing in ((9, 44, "north"), (11, 45, "east"), (11, 47, "east"), (9, 48, "south")):
        ship.put(x, 1, z, "spruce_stairs", facing=facing)
    ship.put(9, 2, 46, "candle", candles=3)
    ship.put(10, 2, 47, "cake")
    for z, what in ((43, "smoker"), (44, "furnace"), (45, "barrel"), (46, "smoker"), (47, "crafting_table")):
        ship.put(6, 1, z, what, **({} if what == "crafting_table" else {"facing": "east"}))
    for z in (44, 45, 46):
        ship.put(5, 2, z, "barrel", facing="up")
    for x in (6, 7, 11, 12):
        for z in (52, 53, 54):
            if (x, 1, z) not in ship.cells:
                ship.put(x, 1, z, "soul_sand")
    ship.put(7, 1, 51, "brewing_stand")
    for x in range(8, 12):                                              # the kitchen's rug
        for z in range(44, 49):
            if (x, 1, z) not in ship.cells:
                ship.put(x, 1, z, "brown_carpet")


def barracks_and_workshops(ship):
    """In the starboard hull: the barracks for ten, the armory, and abreast of the vault the smithy."""
    for z in (12, 14, 16, 19, 21):
        bunk(ship, 39, 1, z, "west", "cyan")
        bunk(ship, 43, 1, z, "east", "cyan")
    for z in (13, 15, 20):
        for x in (38, 44):
            ship.put(x, 1, z, "barrel", facing="up")
            ship.put(x, 2, z, "candle", candles=2)
    for z in range(12, 35):
        for x in (40, 41, 42):
            if (x, 1, z) not in ship.cells:
                ship.put(x, 1, z, "blue_carpet" if x != 41 else "light_gray_carpet")
    for z in (27, 28, 31, 32):
        ship.put(38, 1, z, "barrel", facing="east")
        ship.put(44, 1, z, "lightning_rod")
    for z in (29, 30):
        ship.put(44, 1, z, "target")
    for z in (28, 31):
        ship.put(47, 5, z, "blue_wall_banner", facing="west")
    ship.put(38, 1, 29, "fletching_table")
    ship.put(38, 1, 30, "grindstone")
    for z, what in ((43, "blast_furnace"), (44, "blast_furnace"), (45, "smithing_table"), (47, "stonecutter"), (48, "loom"), (49, "crafting_table")):
        ship.put(44 if z < 48 else 43, 1, z, what, **({} if what in ("smithing_table", "crafting_table") else {"facing": "west"}))
    ship.put(42, 1, 45, "anvil", facing="north")
    for z in (43, 44):                                                  # the forge's glow
        ship.put(45, 2, z, "shroomlight")
    ship.put(44, 1, 46, "grindstone", facing="west")
    for z in (51, 52, 53):
        ship.put(43, 1, z, "barrel", facing="west")


def aft_holds(ship, hull):
    """Abaft the after screens, where the duct runs down to the jet: a cask cellar to port and a sail loft to starboard, stepped up with the hull's
    bottom to a little stage before the copper casing of the jet."""
    for z in range(57, 62):
        low = min(y for x, y, c in hull.room if c == z) + 1
        for y in (low, low + 1):
            row = [x for x, v, c in hull.room if (v, c) == (y, z)]
            for x in (min(row), max(row)):
                ship.put(x, y, z, "barrel", facing="east" if x < HULL else "west")
                ship.put(50 - x, y, z, "white_wool" if (y + z) % 2 else "hay")
    for x in both(HULL):
        ship.set(x, 1, AFT + 1, "deepslate_tile_stairs", facing="south")          # the step up through the door
        for y, z in ((2, 59), (3, 62)):
            for side in (-1, 0, 1):
                ship.put(x + side, y, z, "spruce_stairs", facing="south")
        for side in (-2, 2):
            for z in (58, 62):
                hung(ship, x + side, 5, z, 11)
        for a in range(-2, 3):
            for b in range(-2, 3):
                if (a or b) and math.hypot(a, b) < 2.7:
                    ship.set(x + a, 7 + b, LONG - 4, "waxed_cut_copper")
        for y, z in ((2, 57), (2, 58), (3, 60), (3, 61), (4, 63)):
            for side in (-1, 0, 1):
                ship.put(x + side, y, z, "brown_carpet" if x == HULL else "light_blue_carpet")
    board(ship, [(8, 64), (9, 64), (10, 64)], 4, "dark_oak")
    ship.put(8, 5, 64, "candle", candles=3)
    ship.put(40, 4, 64, "loom", facing="north")
    ship.put(41, 4, 64, "barrel", facing="up")
    ship.put(42, 4, 64, "loom", facing="north")


def frames(ship):
    """Timber frames across the galleries on the hull's own ribs, with a pair of lanterns under each beam and two pairs on chains round the foot of
    the winding stair, and a lattice between the barracks and the armory."""
    for x in both(HULL):
        for z in (10, 18, 26, 34, 50):
            for side in (-4, 4):
                for y in range(2, 7):
                    if (x + side, y, z) not in ship.cells:
                        ship.put(x + side, y, z, "spruce_fence")
            for side in range(-3, 4):
                ship.put(x + side, 6, z, "spruce_fence")
            for side in (-2, 2):
                ship.put(x + side, 5, z, "lamp", hanging="true")
        for z in (37, 43):
            for side in (-2, 2):
                hung(ship, x + side, 5, z, DECK)
    for x in (37, 38, 39, 43, 44, 45):
        for y in (1, 2, 3):
            if (x, y, 25) not in ship.cells:
                ship.put(x, y, 25, "spruce_fence")


def tower_rooms(ship):
    """In the gatehouse's round towers: a garden shed at the foot of each, a bench under the window of its landing, and at the top the signal loft
    to port and the storm chapel to starboard. In the stair towers a lamp over the stair and barrels for the harvest."""
    y = DECK + 1
    for x in both(16):
        for z in (21, 23):
            ship.put(x, y, z, "barrel", facing="up")
        ship.put(x, y + 1, 21, "flower_pot")
        ship.put(x, y, 22, "composter")
    for x in both(15):
        ship.put(x, y, 24, "hay")
        ship.put(x, y + 1, 24, "lamp")
    y = BRIDGE + 1
    for x in both(12):
        for z in (21, 22, 23):
            ship.put(x, y, z, "spruce_stairs", facing="west" if x < MID else "east")
    for x in both(15):
        ship.put(x, y, 24, "barrel", facing="up")
        ship.put(x, y + 1, 24, "candle", candles=3)
    for x in both(14):
        hung(ship, x, 19, 20, 22)
        hung(ship, x, 26, 22, min(v for a, v, c in ship.cells if (a, c) == (x, 22) and v > 26))
    y = 23
    ship.put(14, y, 20, "lectern", facing="south")                      # the signal loft
    for x, z in ((13, 20), (15, 20), (15, 24)):
        ship.put(x, y, z, "barrel", facing="up")
        ship.put(x, y + 1, z, "flag", facing="south")
    ship.put(14, y, 24, "loom", facing="north")
    ship.put(36, y, 20, "chiseled_stone_bricks")                        # the storm chapel
    ship.put(36, y + 1, 20, "lightning_rod")
    for x, n in ((35, 4), (37, 3)):
        ship.put(x, y, 20, "polished_blackstone_slab", type="top")
        ship.put(x, y + 1, 20, "candle", candles=n)
    for x in (34, 35):
        ship.put(x, y, 23, "spruce_stairs", facing="south")
    for x, z in ((36, 19), (36, 25), (39, 22)):
        ship.set(x, y, z, "light_blue_stained_glass_pane")
        ship.set(x, y + 1, z, "yellow_stained_glass_pane")
    for x in both(HULL):
        hung(ship, x, 16, 40, BELLS)
        for z in (39, 40, 41):
            ship.put(x - 2 if x < MID else x + 2, DECK + 1, z, "barrel", facing="east" if x < MID else "west")


def aloft(ship):
    """The bell in the open top of the port tower and a searchlight in the starboard one; on the gatehouse roof two more, the beacon between its
    benches and the flags; and a bench on the roof of the keep."""
    ship.put(HULL, 21, 40, "minecraft:bell[attachment=ceiling]")
    ship.put(41, BELLS + 1, 40, "polished_deepslate")
    ship.put(41, BELLS + 2, 40, "searchlight", facing="north")
    for x in both(20):
        ship.put(x, 25, GATE[0] - 1, "searchlight", facing="north")
    for dx in (-1, 0, 1):                                               # the beacon on the gatehouse
        for dz in (-1, 0, 1):
            side = LEANING.get((dx, dz))
            if side:
                ship.put(MID + dx, 23, 24 + dz, "deepslate_brick_stairs", facing=side)
            elif dx:
                ship.put(MID + dx, 23, 24 + dz, "deepslate_bricks")
    ship.put(MID, 23, 24, "shroomlight")
    for x in both(22):                                                  # and a bench on either side of it
        for z in (23, 24):
            ship.put(x, 23, z, "spruce_stairs", facing="west" if x < MID else "east")
    for x in both(21):
        for y in range(23, 28):
            ship.put(x, y, 26, "dark_oak_fence")
        ship.put(x, 28, 26, "flag", facing="south")
        ship.put(x + (1 if x < MID else -1), 23, 26, "barrel", facing="up")
    for x in both(23):
        hung(ship, x, 12, 24, BRIDGE)
    for x in (24, 25, 26):                                              # a bench on the keep's roof, looking out over the bows
        ship.put(x, STORM + 7, 48, "spruce_stairs", facing="south")


def banners(ship):
    """Long blue banners on the towers."""
    for x, side in ((14, "west"), (36, "east")):
        out = -1 if side == "west" else 1
        ship.put(x, 20, 18, "blue_wall_banner", facing="north")
        ship.put(x + 4 * out, 20, 22, "blue_wall_banner", facing=side)
    for x, side in ((5, "west"), (45, "east")):
        ship.put(x, 18, 40, "blue_wall_banner", facing=side)
    for x in both(22):
        for y in (18, 24):
            ship.put(x, y, KEEP[1] + 1, "blue_wall_banner", facing="south")


def lights_and_name(ship):
    """Lanterns under the eaves of the round towers, running lights on the tips of the fins, the figurehead under the oriel, and the name over the
    middle jet."""
    for tower, z, y in ((14, 22, 24), (HULL, 40, 22)):                  # y is the row of its corbels
        for x in both(tower):
            for a, c in ((-3, -2), (3, -2), (3, 2), (-3, 2)):
                if ship.at(x + a, y, z + c) and not {(x + a, y - 1, z + c), (x + a, y - 2, z + c)} & set(ship.cells):
                    ship.put(x + a, y - 1, z + c, "chain")
                    ship.put(x + a, y - 2, z + c, "lamp", hanging="true")
    ship.put(0, 8, LONG - 3, "red_light")
    ship.put(50, 8, LONG - 3, "green_light")
    ship.put(MID, 11, VAULTED[1] + 1, "nameplate", facing="south")
    ship.set(MID, 14, GATE[0] - 3, "deepslate_bricks")
    ship.put(MID, 14, GATE[0] - 4, "figurehead", facing="north")
