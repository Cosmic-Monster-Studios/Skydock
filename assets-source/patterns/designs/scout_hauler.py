"""The Tinker Tender: a crooked little workshop on a round-bowed tub, held up by four patched balloons.

The tub is spruce on a dark bottom, with an oak rim over a dark band, copper patches on its sides and a straw bolster round its bow. At each
corner a beam reaches out over the rim, and on four ropes above it stands a balloon: moss green and mustard over the bow, cream and brick
red, a size larger, over the stern. The cottage fills the hull from side to side. Ahead of it lies the open cargo bay, its place for cargo
framed in the deck, with a crane over it; behind it lies a kitchen garden with two seats. A stair from the bay leads up to the balcony, where
the helm looks out over the bay, and a door leads from there into the loft with its bunk. Under the balcony is the porch, with a boarding
ramp on each side, a bench by the workshop's front door, and a stair down to the hold.

The hold runs the length of the ship: the mess in the bow, then the stores, then the small steam engine, right under the workshop's hearth,
so that its smoke goes up the workshop's own chimney, and behind it, up two steps, a second bunk and a seat at the stern windows."""
from shipkit import *

CX, MID = 10.5, 10                 # the ship's middle, and its middle column
HOLD, DECK, LOFT = 0, 4, 8         # the floors: the hold, the deck with the workshop on it, the loft and the balcony
PORCH, FRONT, BACK = 7, 10, 18     # the front edge of the porch and the balcony over it, and the cottage's front and back walls
FLUE = (11, 16)                    # the column (x, z) in which the engine's smoke rises
CRANE = (7, 6)                     # the column of the crane's mast, at the bay's after corner to port
MUSTARD, BRICK, MOSS, CREAM, GILT = "yellow_terracotta", "red_terracotta", "green_wool", "smooth_sandstone", "stripped_oak_wood"


def build(steam=False):
    ship = Ship("scout_hauler", "scout", (21, 20, 25))
    hull = lay_hull(ship)
    bags = balloons(ship, hull)
    cottage(ship)
    cottage_roof(ship)
    engine_room(ship)
    chimney(ship)
    workshop(ship)
    loft(ship)
    balcony(ship)
    porch(ship)
    bay(ship)
    hold(ship)
    kitchen_garden(ship)
    bow_and_stern(ship)
    trim(ship, hull)
    lift(ship, bags, 4.8)
    light(ship, avoid={(x, y, z) for x in range(6, 15) for y in range(DECK + 1, LOFT + 1) for z in range(1, PORCH)})
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 2 * MID - x


def stair(ship, x, y, z, toward, foot, wood):
    """A stair of four steps to the floor above, from (x, y, z) `toward` its top. The hull's side stands close before its foot, so the lowest step
    is a landing, and a step beside it, climbing toward `foot`, leads up to that."""
    flight(ship, x, y, z, toward, 4, name=f"{wood}_stairs", under="soffit")
    ship.set(x, y, z, f"{wood}_planks")
    dx, _, dz = DIRECTIONS[OPPOSITE[foot]]
    ship.put(x + dx, y, z + dz, f"{wood}_stairs", facing=foot)


def lay_hull(ship):
    """A tub: round at the bow, full in the waist, square at the stern, its bottom tarred dark, with a keel and two runners under it. The rim is
    a course of oak that dips to the deck along the cottage and rises to both ends by half blocks, with a dark band under it all the way
    round, and a rail beside the bay and the garden, where it is low. The cottage's posts run on down the hull's sides as frames."""
    hull = Hull(CX, 1, 24, beam=curve((1, 2.4), (2, 3.8), (3.5, 4.85), (6, 5.4), (8.5, 5.5), (19, 5.5), (22, 5.1), (24, 4.3)),
                keel=curve((1, 3.4), (2, 1.9), (3.5, .8), (6, .1), (8, 0), (18, 0), (21, .6), (24, 2.2)),
                sheer=curve((1, 6.7), (4, 6.0), (8, 5.05), (16, 5.0), (20, 5.6), (24, 6.6)),
                section=curve((1, 1.8), (6, 2.6), (17, 3.0), (24, 2.6)))
    # where the planking was mended: the side, the first and last row, the lowest and highest layer
    patches = {("port", 7, 9, 2, 2): "copper", ("starboard", 12, 13, 2, 3): "copper"}

    def planking(x, y, z):
        for (side, z0, z1, y0, y1), name in patches.items():
            if (x < MID) == (side == "port") and z0 <= z <= z1 and y0 <= y <= y1:
                return name
        rim = math.floor(hull.sheer(z + .5) - .3)
        if y >= rim:
            return "oak"
        return "dark_oak" if y in (HOLD, rim - 1) else "stripped_spruce_log" if z in (FRONT, 14, BACK) else "spruce"
    hull.draw(ship, planking, ribs=0)
    for (x, z), y in hull.rim().items():
        if hull.sheer(z + .5) - y < .75:
            ship.set(x, y, z, "oak_slab" if y > DECK + 1 else "railing")
    for x, wood in ((8, "stripped_dark_oak_log"), (MID, "spruce_log"), (12, "stripped_dark_oak_log")):
        length = [z for z in range(1, 24) if ship.at(x, HOLD, z) == "minecraft:dark_oak_planks"]
        for z in length[1:-1]:
            ship.set(x, HOLD, z, wood, axis="z")
    for x in both(5):     # whole blocks along the row of portholes
        ship.set(x, 2, 7, family(planking(x, 2, 7))[0])
    hull.floor(ship, DECK, "oak_planks")
    return hull


def balloons(ship, hull):
    """Four balloons, no two alike: over the bow a moss green one and a mustard one, over the stern, a size larger, a cream one and a brick red
    one. Those that stand corner to corner across the ship are a pair: two wear a cream hoop, two are striped from neck to crown, and all are
    patched. They stand two on each side, so that the sky over the chimney is open."""
    egg, pear = (1.2, 1.5, 2.5, 2.5, 2.5, 2.1, 1.2), (1.2, 1.5, 2.5, 3.5, 3.5, 3.5, 3.0, 2.1)
    bags = []
    for x, z, radii, ground, hoop, stripe, patches in (
            (3, 3, egg, MOSS, CREAM, None, [("west", 1, 2, 4, 5, MUSTARD), ("north", -1, 0, 2, 2, BRICK)]),
            (17, 3, egg, MUSTARD, None, CREAM, [("east", 1, 2, 3, 4, BRICK), ("north", -2, -1, 4, 5, MOSS)]),
            (3, 21, pear, CREAM, None, MOSS, [("west", -2, -1, 4, 5, MUSTARD), ("south", 1, 2, 3, 4, BRICK)]),
            (17, 21, pear, BRICK, CREAM, None, [("east", -1, 0, 5, 6, MUSTARD), ("south", -2, -1, 3, 3, MUSTARD)])):
        neck = 20 - len(radii)
        bags.append(bag(ship, x, z, neck, radii, ground, hoop, stripe, patches))
        rig(ship, hull, x, z, neck)
    return bags


def bag(ship, col, row, y0, radii, ground, hoop, stripe, patches):
    """A balloon over the column (col, row), one radius a layer from its gilt neck at y0 up, with a hoop round its middle or a stripe up each of
    its four sides. A patch is (side, from, to, from layer, to layer, color), counted across that side from its middle."""
    def canvas(x, y, z):
        dx, dz = x - col, z - row
        side, across = (("west" if dx < 0 else "east"), dz) if abs(dx) >= abs(dz) else (("north" if dz < 0 else "south"), dx)
        for where, a, b, low, high, colour in patches:
            if side == where and a <= across <= b and low <= y - y0 <= high:
                return colour
        return GILT if y == y0 else hoop if hoop and y == y0 + len(radii) // 2 else stripe if stripe and 0 in (dx, dz) else ground

    def inside(x, y, z):
        return y0 <= y <= y0 + len(radii) and math.hypot(x - col - .5, z - row - .5) <= radii[min(int(y - y0), len(radii) - 1)]
    out = math.ceil(max(radii))
    return form(ship, inside, (col - out, y0, row - out), (col + out, y0 + len(radii) - 1, row + out), canvas, smooth=False)


def lift(ship, bags, ratio):
    """Fills the balloons with gas, to `ratio` times the ship's mass. Where the canvas meets only edge to edge it is backed on the inside; the
    backing gives way to lift cells wherever they reach, for they hold the canvas together as well."""
    backing = {p: ship.cells.pop(p) for bag in bags for p in bag.ribs}
    gas(ship, [bag.room | bag.ribs for bag in bags], ratio)
    for p, canvas in backing.items():
        ship.cells.setdefault(p, canvas)


def rig(ship, hull, x, z, neck):
    """What holds a balloon to the ship: a beam out over the rim with a knee under it and a crosspiece near its end, four ropes from there up to
    the balloon's neck, and between them the burner's lamp, which lights the balloon from below."""
    out, toward = (1, "east") if x < MID else (-1, "west")
    rim = {a: y for (a, _), y in hull.rim(z, z).items()}
    side = min(rim, key=lambda a: (a - MID) * out)
    y = rim[side] + 1
    for a in range(x - 2 * out, side + out, out):
        ship.set(a, y, z, "stripped_spruce_log", axis="x")
    for c in (z - 1, z + 1):
        ship.set(x, y, c, "stripped_spruce_log", axis="z")
    ship.set(side - out, y - 1, z, "spruce_stairs", facing=toward, half="top")
    for a, c in ((x - 1, z), (x + 1, z), (x, z - 1), (x, z + 1)):
        mast(ship, a, y + 1, c, neck - 1, "oak_fence")
    ship.put(x, neck - 1, z, "lamp", trim=True, hanging="true")


def cottage(ship):
    """The cottage's walls: birch panels between dark oak posts, a wide window and a narrow one beside the front door, a small one beside the
    back door, and on each side two windows with shutters and flower boxes. The workshop's floor is spruce, and so is the loft's over it, which
    leaves the back of the workshop open to the rafters."""
    posts = {(x, z) for x in both(6) for z in (FRONT, 14, BACK)} | {(MID, FRONT), (MID, BACK)}
    cabin(ship, 6, 14, FRONT, BACK, DECK + 1, LOFT - 1, lambda x, y, z: "dark_oak_log" if (x, z) in posts else "birch_planks")
    for x, z in plan_box(7, 13, FRONT + 1, BACK - 1):
        ship.set(x, DECK, z, "spruce_planks")
    lay(ship, plan_box(7, 13, FRONT, 14) | {(7, 15), (8, 15), (13, 15)}, LOFT, "spruce_planks")
    for x in both(6):
        for z in range(FRONT, BACK + 1):
            ship.put(x, LOFT, z, "dark_oak_log", axis="z")
        out, side = (-1, "west") if x < MID else (1, "east")
        for z in (12, 16):
            ship.set(x, DECK + 2, z, "glass_pane")
            ship.set(x + out, DECK, z, "oak_planks")
            ship.set(x + out, DECK + 1, z, "flowering_azalea_leaves")
            for beside in (z - 1, z + 1):
                ship.set(x + out, DECK + 2, beside, "spruce_trapdoor", facing=side, open="true")
    for x in (7, 8, 9, 13):
        for y in (DECK + 2, DECK + 3):
            ship.set(x, y, FRONT, "glass_pane")
    ship.set(7, DECK + 2, BACK, "glass_pane")
    door(ship, 11, DECK + 1, FRONT, "south")
    door(ship, 8, DECK + 1, BACK, "south")


def cottage_roof(ship):
    """The steep dark oak roof over the loft, mended with odd shingles of spruce and of copper: gabled over the porch, sloping down long over
    the back, and with a dormer on each side. The door in the gable leads to the balcony."""
    mended = {"spruce": {(12, 11), (12, 14), (8, 12), (8, 17), (9, 17)}, "copper": plan_box(6, 7, 14, 15) | plan_box(14, 15, 15, 16)}

    def under(x, y, z):
        across, along = 1 - abs(x - CX) / 5.5, (BACK + 2 - z) / 7.4
        if across < 0 or along < 0:
            return False
        return y <= LOFT + ((7 - .2 * max(0, z - 9)) * across if across < along else 6.6 * min(along, 1))

    def shingles(x, y, z):
        return "spruce" if z == 9 else next((name for name, cells in mended.items() if (x, z) in cells), "dark_oak")
    roof = form(ship, under, (5, LOFT, 9), (15, LOFT + 8, BACK + 1), shingles, about=CX)
    for x, y, z in sorted(roof.room):
        if z == FRONT:
            ship.set(x, y, z, "birch_planks")
    for z in range(FRONT, BACK + 1):
        for x, side in ((5, "east"), (15, "west")):
            ship.set(x, LOFT, z, family(shingles(x, LOFT, z))[1], facing=side)
    for x in (9, 10, 11):
        ship.set(x, LOFT + 3, FRONT, "dark_oak_log", axis="x")
    ship.set(MID, LOFT + 4, FRONT, "porthole")
    ship.set(MID, LOFT + 5, FRONT, "dark_oak_log", axis="z")
    ship.set(MID, LOFT + 6, FRONT - 1, "spruce_planks")
    for x, side in ((9, "east"), (11, "west")):
        ship.set(x, LOFT + 5, FRONT, "dark_oak_stairs", facing=side)
    door(ship, MID, LOFT + 1, FRONT, "south")
    for x in both(8):
        for y in (LOFT + 1, LOFT + 2):
            ship.set(x, y, FRONT, "glass_pane")
    for x in both(6):
        dormer(ship, x, 12)


def dormer(ship, x, z):
    """A dormer in the roof's side: a tall window between two posts, under a little gable of its own, with the roof running on beside it."""
    inward, uphill = (1, "east") if x < MID else (-1, "west")
    for y in (LOFT + 1, LOFT + 2):
        ship.remove(x + inward, y, z)
        ship.set(x, y, z, "glass")
    ship.set(x + inward, LOFT + 2, z - 2, "dark_oak_planks")
    for side, facing in ((-1, "south"), (1, "north")):
        ship.set(x, LOFT + 1, z + side, "dark_oak_log")
        ship.set(x, LOFT + 2, z + side, "spruce_stairs", facing=facing)
        ship.set(x + inward, LOFT + 2, z + side, "dark_oak_stairs", facing=uphill)
    for k in range(2):
        ship.set(x + k * inward, LOFT + 3, z, "spruce_slab")


def engine_room(ship):
    """The engine, with a way all round it, its bunker beside the controls, and its pipes: one jet out through the stern, and one on each side
    of the hull, under a copper lid, that blows down."""
    drive(ship, "steam_engine_small", MID, HOLD + 1, 15)
    store(ship, "steam", 7, HOLD + 1, 14, "east")
    ship.put(7, HOLD + 2, 14, "barrel", facing="east")
    across, astern = [(x, 3, 18) for x in range(4, 17)], [(MID, 3, z) for z in range(19, 23)]
    duct(ship, "steam", [(MID, 1, 18), (MID, 2, 18), *across, *astern, (MID, 2, 22)], replace=True)
    for x, side in zip(both(4), ("east", "west")):
        jet(ship, "steam", x, 2, 18, "down")
        ship.set(x, DECK, 18, "waxed_cut_copper_stairs", facing=side)
    jet(ship, "steam", MID, 2, 23, "south", replace=True)


def chimney(ship):
    """The hearth at the back of the workshop, a furnace on each side of its grate, and over it the brick stack: it goes up through the loft and
    the roof, takes a step forward over them, strapped there with copper and with hatches at its back, and ends in a cap of gray stone."""
    x, z = FLUE
    for y in range(DECK + 1, 17):
        for a, c in plan_box(-1, 1, -2, 0) - {(0, -1)} if y > 13 else plan_box(-1, 1, -1, 1, 1 if y == 10 else 0):
            ship.set(x + a, y, z + c, "waxed_cut_copper" if y == 15 else "bricks")
    for a in (-1, 0, 1):
        ship.set(x + a, 13, z - 2, "brick_stairs", facing="south", half="top")
        ship.set(x + a, 14, z + 1, "brick_stairs", facing="north")
        ship.set(x + a, 17, z - 2, "stone_brick_stairs", facing="south", half="top")
    for c in (-1, 0):
        for a, side in ((-1, "east"), (1, "west")):
            ship.set(x + a, 17, z + c, "stone_brick_stairs", facing=side, half="top")
    for y in (15, 16, 17):
        ship.set(x, y, z + 1, "waxed_copper_trapdoor", facing="south", open="true")
    ship.set(x - 1, DECK + 1, z - 1, "furnace", facing="north")
    ship.set(x + 1, DECK + 1, z - 1, "blast_furnace", facing="north")
    ship.set(x, DECK + 1, z - 1, "bars")
    for a in (-1, 0, 1):
        ship.set(x + a, DECK + 3, z - 2, "brick_stairs", facing="south", half="top")
    for y in range(DECK + 1, 20):
        ship.remove(x, y, z)


def workshop(ship):
    """The workshop: the tools stand along both walls, driven from the engine by a brass conduit that runs under the ceiling, with a bench under
    the window, a shelf over the loom on which the balloons' patches are woven, and the hearth's firewood. At the back a ladder goes up to the
    loft, and beside it a hatch in the floor lies over the top of the engine."""
    up = DECK + 1
    for z, what in ((12, "crafting_table"), (13, "smithing_table")):
        ship.put(7, up, z, what)
    ship.put(7, up, 14, "stonecutter", facing="east")
    ship.put(7, up, 11, "barrel", facing="east")
    for x in (8, 9):
        ship.put(x, up, 11, "spruce_slab", type="top")
    ship.put(9, up + 1, 11, "candle", candles=2, lit="true")
    for z in (15, 16):
        ship.put(7, up, z, "barrel", facing="east")
    ship.put(7, up + 1, 15, "barrel", facing="east")
    ship.put(13, up, 11, "grindstone", face="floor", facing="west")
    ship.put(13, up, 12, "anvil", facing="north")
    ship.put(13, up, 13, "barrel", facing="west")
    ladder(ship, 9, up, LOFT, 15, "west", "minecraft:ladder")
    for z in (15, 16, 17):
        ship.put(13, up, z, "oak_log", axis="z")
    ship.put(13, up + 1, 15, "oak_log", axis="z")
    ship.put(13, up, 14, "loom", facing="west")
    for z in (13, 14):
        ship.put(13, up + 1, z, "spruce_trapdoor", facing="west", half="top")
    ship.put(13, up + 2, 13, "candle", candles=3, lit="true")
    ship.put(13, up + 2, 14, "flower_pot")
    ship.put(9, up, 16, "spruce_trapdoor", facing="west")
    for x, y, z in [(9, y, 17) for y in (up, up + 1, up + 2)] + [(8, up + 2, z) for z in range(17, 10, -1)] + [(7, up + 2, 13), (7, up + 1, 13)]:
        ship.put(x, y, z, "conduit")
    for x in both(7):
        ship.put(x, LOFT - 1, 12, "lamp", hanging="true")
        ship.put(x, up + 1, 16, "lamp")


def loft(ship):
    """The loft: the bunk under the port dormer between two bookshelves, a desk in the starboard one, and a rug between them. Behind the
    ladder, where the floor ends, two hatches stand up as a rail."""
    up = LOFT + 1
    bunk(ship, 8, up, 12, "west", "red")
    ship.put(13, up, 12, "dark_oak_slab", type="top")
    ship.put(13, up + 1, 12, "candle", candles=3, lit="true")
    ship.put(12, up, 12, "spruce_stairs", facing="west")
    ship.put(7, up, 14, "bookshelf")
    ship.put(7, up, 11, "bookshelf")
    ship.put(13, up, 14, "barrel", facing="west")
    ship.put(MID, 12, 12, "lamp", hanging="true")
    for x in (9, 10, 11):
        for z in (12, 13):
            ship.put(x, up, z, "green_carpet")
    for x in (8, 9):
        ship.put(x, up, 16, "spruce_trapdoor", facing="south", open="true")


def balcony(ship):
    """The balcony over the porch and the stair up to it from the bay: the helm at its front edge, looking down on the bay, to starboard of it
    the telegraph, and to port the chart table with the dials over it, on a post of their own."""
    lay(ship, plan_box(5, 13, PORCH, PORCH) | {(15, PORCH)}, LOFT, "dark_oak_log", axis="x")
    lay(ship, plan_box(5, 15, 8, 8) | plan_box(6, 14, 9, 9), LOFT, "oak_planks")
    stair(ship, 14, DECK + 1, 4, "south", "east", "oak")
    mast(ship, 7, LOFT + 1, PORCH, LOFT + 2, "stripped_oak_log")
    for x in both(5):
        mast(ship, x, DECK + 1, PORCH, name="spruce_fence")
    bridge(ship, MID, LOFT + 1, PORCH, telegraph=1, panel=(8, LOFT + 2, PORCH, "east"), chart=(8, LOFT + 1, PORCH))
    rails(ship, [(x, PORCH) for x in range(5, 16) if x != 14] + [(x, 8) for x in both(5)], LOFT + 1, "spruce_fence")


def porch(ship):
    """The porch under the balcony: a boarding ramp on each side with a barrel by it, and abaft it a rope ladder for the dock; lamps, a bench beside
    the door, and the stair down to the hold along the wide window, railed with hatches."""
    for x, side in zip(both(5), ("west", "east")):
        ship.set(x, DECK, 8, "ramp", facing=side)
        ladder(ship, x + DIRECTIONS[side][0], 0, DECK, 10, side)
        ship.put(x, DECK + 1, 9, "railing")
    stair(ship, 7, HOLD + 1, 9, "east", "north", "spruce")
    for x in (7, 8, 9):
        ship.put(x, DECK + 1, 9, "spruce_trapdoor", facing="south", open="true")
    for x in both(6):
        ship.put(x, DECK + 1, 9, "barrel", facing="up")
    for x in (12, 13):
        ship.put(x, DECK + 1, 9, "spruce_stairs", facing="south")
    for x in (9, 12):
        ship.put(x, LOFT - 1, 8, "lamp", hanging="true")


def bay(ship):
    """The cargo bay: open deck with the place for cargo framed in spruce, the mooring clamp at its head, and the crane, a mast at the bay's
    corner and a jib with a barrel on its chain. The bell hangs on the mast."""
    for x, z in plan_box(7, 13, 2, PORCH - 1) - plan_box(8, 12, 3, PORCH - 2):
        ship.set(x, DECK, z, "spruce_planks")
    x, z = CRANE
    mast(ship, x, DECK + 1, z, 11, "stripped_oak_log")
    for ahead in range(3, z):
        ship.set(x, 11, ahead, "stripped_oak_log", axis="z")
    ship.put(x, 10, z - 1, "oak_stairs", facing="south", half="top")
    for y in (8, 9, 10):
        ship.put(x, y, 3, "chain")
    ship.put(x, 7, 3, "barrel", facing="down")
    ship.put(MID, DECK + 1, 2, "clamp")
    ship.put(x, DECK + 2, z - 1, "bell", facing="north")


def hold(ship):
    """The hold. In the bow the mess: a table for five under the lamp, the cooker, and the pantry on the ledge behind the bench. Then the stores,
    barrels to port and the starboard side left clear for chests. Behind the engine two steps lead up to the stern windows: to port a bunk under
    one, to starboard a seat before the other."""
    up = HOLD + 1
    for x in (9, 10, 11):
        ship.put(x, up, 4, "spruce_stairs", facing="north")
        ship.put(x, up, 5, "birch_slab", type="top")
    for x in (9, 11):
        ship.put(x, up, 6, "spruce_stairs", facing="south")
    ship.put(MID, up + 1, 5, "candle", candles=2, lit="true")
    ship.put(12, up, 4, "smoker", facing="south")
    ship.put(8, up, 4, "barrel", facing="south")
    for x, what in ((8, "barrel"), (9, "melon"), (11, "pumpkin"), (12, "barrel")):
        ship.put(x, up + 1, 3, what, **({"facing": "south"} if what == "barrel" else {}))
    for z in (7, 8):
        for y in (up, up + 1):
            ship.put(7, y, z, "barrel", facing="east")
    for x in (9, 11):
        ship.put(x, up, 20, "spruce_stairs", facing="south")
    ship.put(MID, up, 20, "barrel", facing="up")
    ship.put(MID, up + 1, 20, "lamp")
    bunk(ship, 8, up + 1, 21, "south", "green")
    for z in (21, 22):
        ship.put(9, up + 1, z, "white_carpet")
    ship.put(12, up + 1, 22, "seat", facing="south")
    ship.put(12, up + 1, 21, "barrel", facing="up")
    for z in (5, 12):
        ship.put(MID, DECK - 1, z, "lamp", hanging="true")


def kitchen_garden(ship):
    """The kitchen garden on the stern: beds along the stern and the starboard side with the composter in the corner between them, two seats
    against the cottage's back wall, the woodpile, and a barrel by the back door."""
    up = DECK + 1
    for x in (11, 12, 13):
        ship.put(x, up, 19, "oak_log", axis="z")
    for x in (12, 13):
        ship.put(x, up + 1, 19, "oak_log", axis="z")
    ship.put(11, up, 21, "composter")
    garden(ship, plan_box(7, 13, 22, 22) | plan_box(12, 13, 20, 21), up, rim="spruce_trapdoor",
           blooms=[(7, 22, "poppy"), (10, 22, "cornflower"), (13, 20, "oxeye_daisy")])
    ship.put(6, up, 19, "barrel", facing="up")
    for x in (9, 10):
        ship.put(x, up, 19, "seat", facing="south")


def bow_and_stern(ship):
    """The straw bolster round the bow, with the figurehead on it between two portholes, and the stern: the nameplate on the dark band, and
    under the band two oriel windows with copper lids and a lamp in each, one each side of the jet. At bow and stern the rim ends in posts
    with lanterns."""
    for x, z in [(x, 0) for x in range(8, 13)] + [(at, z) for x, z in ((7, 1), (6, 2)) for at in both(x)]:
        ship.put(x, DECK, z, "hay")
    ship.put(MID, DECK + 1, 0, "figurehead", design="automaton")
    for x in both(8):
        ship.set(x, DECK + 1, 1, "porthole")
    ship.put(MID, DECK + 1, 24, "nameplate")
    for x in both(7) + both(8):
        ship.remove(x, 3, 23)
        ship.set(x, 2, 24, "spruce_stairs", facing="north", half="top")
        ship.set(x, 3, 24, "glass")
        ship.set(x, DECK, 24, "waxed_cut_copper_stairs", facing="north")
    for x in both(7):
        ship.put(x, 3, 23, "lamp")
    for x, z in ((7, 1), (6, 23)):
        for at in both(x):
            ship.set(at, 6, z, "stripped_spruce_log")
            ship.put(at, 7, z, "hull_lantern")


def trim(ship, hull):
    """Four portholes along each side of the hold, the flag on the gable and the pennant on the crane, the running lights on the fore beams'
    ends, and lamps: hung under the eaves, and stood on the balcony's rail."""
    hull.ports(ship, 2, (8, 12, 16))
    for x in both(6):
        ship.set(x, 2, 4, "porthole")
    ship.put(MID, 15, 9, "flag")
    ship.put(CRANE[0], 12, CRANE[1], "pennant")
    ship.put(1, 7, 3, "red_light")
    ship.put(19, 7, 3, "green_light")
    for x, y, z in ((5, 7, 14), (15, 7, 14), (MID, 7, 19)):
        ship.put(x, y, z, "lamp", trim=True, hanging="true")
    for at in both(5):
        ship.put(at, LOFT + 2, PORCH, "hull_lantern")
