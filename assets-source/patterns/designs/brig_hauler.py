"""The Wayfarer Hauler: a traveling family's home, shop and fair on a broad, round-bowed barge, under one great hot-air balloon in plum and cream.

Three wagon houses stand on her deck. The yellow one, forward, is the pilot's: his cabin inside, a double stair behind it, the helm on its roof
under a striped tilt, and before it a look-out over the bow. Aft, side by side under bowed roofs, stand the red one, the family's, with bunks for
four, a stove and a table, and the teal one, the shop, whose counter opens on the lane between them. The market square lies in the middle under
the mouth of the balloon: a stall on each side, benches, a bell, and an open level bay for cargo. Behind the wagons the stern is raised over the
engine: a bake-oven is built into the funnel's brick foot, and the kitchen garden runs all round it. More beds lie along both rails of the bow.

On both sides a stair cut into the barge's side leads up to the square from the ground. A stair along the starboard side goes down to the taproom, in
the bow; behind it come the hold, with room for the crew's own chests to starboard, and the engine room, with a smithy to port and a bathroom to
starboard. A second stair comes down from the lane to the engine's controls."""
from shipkit import *

W, L = 23, 41
CX, MID = 11.5, 11                                  # the ship's middle, and its middle column
HOLD, DECK, HOUSE, POOP, BRIDGE = 0, 5, 6, 7, 10    # the floors: below, the deck, inside the wagons, the raised stern, the helm's
PILOT, SQUARE, HOMES, STERN = 4, 12, 23, 31         # the first rows of the yellow wagon, the square, the two wagons aft and the raised stern
TAP, STAR, ENGINES = 12, 18, 24                     # below: the taproom's bulkhead, the middle of the hold, the engine room's bulkhead
BEAM = 27                                           # the row of the posts and beams that part the engine room's sides from its middle
WAGONS = ((8, 14, PILOT, PILOT + 6), (1, 7, HOMES, STERN - 1), (15, 21, HOMES, STERN - 1))      # x0, x1, z0, z1: yellow, red, teal
MOUTH, GIRDLE = 19, 18                              # the middle row of the balloon, and the height of the gold ring that carries the ropes
RADII = dict(enumerate((2.5, 2.5, 3.5, 4.5, 5.5, 6.5, 7.5, 8.5, 9.5, 9.5, 9.5, 9.25, 8.62, 8.25, 7.5, 6.5, 5.12, 3.5), 10))  # the balloon, by height
PLUM, CREAM, GOLD, RED = "purple_wool", "white_wool", "stripped_oak_wood", "red_concrete"
FLOWERS = ("cornflower", "poppy", "oxeye_daisy", "allium", "azure_bluet")


def build(steam=False):
    ship = Ship("brig_hauler", "brig", (W, 28, L))
    hull = lay_hull(ship)
    rim = wale(ship, hull)
    engine_room(ship, hull)
    hold(ship, hull)
    taproom(ship, hull)
    bag = great_balloon(ship)
    pilots_wagon(ship)
    familys_wagon(ship)
    shop(ship)
    square(ship)
    ropes(ship)
    poop(ship, rim)
    on_deck(ship, rim)
    lighten(ship, hull)
    gas(ship, bag.room, 2.8)
    light(ship)
    return finish(ship)


def both(x):
    """A column and its fellow on the other side."""
    return x, W - 1 - x


def panels(ship, y, cells, facing):
    """White paneling: a trapdoor folded back against the wall in each (x, z), its face toward `facing`."""
    for x, z in cells:
        ship.put(x, y, z, "birch_trapdoor", facing=facing, open="true")


# ---- the barge ---------------------------------------------------------------------------------------------------------------

def side(z):
    """The height of the barge's sides at a row."""
    return POOP if z >= STERN else 7 if z < 3 else 6 if z < 7 else DECK


def belly(x, z):
    """The barge's bottom, seen from the ground: dark planks with a red keel, and in the middle a painted star, which is the floor of the hold."""
    a, b = sorted((abs(x - MID), abs(z - STAR)))
    return "birch" if b <= 5 and a * a * 1.6 + b <= 5 and (a, b) != (0, 0) or a == b < 4 else "mangrove" if x == MID else "dark_oak"


def lay_hull(ship):
    """The barge: a flat dark bottom with a turned bilge, a bluff round bow and stern, planking that lightens from strake to strake, dark oak,
    spruce, oak and a gilded top one, with shuttered windows in it; and her two decks, open under the wagons, whose own floors lie over the gaps.
    In the bow the deck is a step higher, for a look-out over the rail."""
    hull = Hull(CX, 1, 38,
                beam=curve((1, 4.6), (2, 6.4), (3.5, 8.1), (5.5, 9.5), (8, 10.3), (10.5, 10.5),
                           (33, 10.5), (34.6, 10.1), (36, 9.3), (37, 8.4), (38, 7.2)),
                keel=curve((1, 3.6), (2.2, 2.2), (4, 1.0), (6.5, .2), (9, 0), (32.5, 0), (34.8, .5), (36.3, 1.8), (38, 3.8)),
                sheer=lambda z: side(math.floor(z)) + .95, section=curve((1, 2.2), (6, 3.4), (12, 4.4), (32, 4.4), (38, 2.8)))

    def planking(x, y, z):
        if y < 1:
            return belly(x, z)
        return GOLD if y >= side(z) or y == 5 else "dark_oak" if y == 1 else "spruce" if y < 4 else "oak"
    hull.draw(ship, planking, ribs=0)
    housed = {p for x0, x1, z0, z1 in WAGONS for p in plan_box(x0 + 1, x1 - 1, z0 + 1, z1 - 1)}
    lookout = plan_box(6, 16, 2, 2) | plan_box(8, 14, 3, 3)
    hull.floor(ship, DECK, "oak_planks", lambda x, z: z < STERN and (x, z) not in housed and (x, z) not in lookout)
    lay(ship, lookout, DECK + 1, "oak_planks")
    hull.floor(ship, POOP, "oak_planks", lambda x, z: z >= STERN)
    for x in both(8):
        ship.put(x, DECK + 1, STERN, "spruce_planks")
    hull.ports(ship, 2, (18,))
    for z in (9, 21, 25, 29):
        shuttered(ship, 1, 2, z, "west")
        shuttered(ship, 21, 2, z, "east")
    for x, z in ((1, 32), (2, 6)):
        for c in both(x):
            ship.set(c, 3, z, "porthole")
    for x in both(9):
        for z, out in ((1, "north"), (37, "south")):
            shuttered(ship, x, 3, z, out)
            for beside in (x - 1, x + 1):
                ship.set(beside, 3, z, "spruce_planks")             # whole where the hull rounds in, for the glass to join
    return hull


def shuttered(ship, x, y, z, out):
    """A window two high in a wall looking `out`, between white shutters folded back on the wall, over a box of flowers; a lamp stands on its sill."""
    dx, _, dz = DIRECTIONS[out]
    ship.set(x, y - 1, z, "flowering_azalea_leaves")
    ship.put(x - dx, y, z - dz, "lamp")
    for up in (y, y + 1):
        ship.set(x, up, z, "glass_pane")
        for k in (-1, 1):
            at = (x + dx + k * abs(dz), up, z + dz + k * abs(dx))
            if at not in ship.cells:
                ship.put(*at, "birch_trapdoor", facing=out, open="true")


def wale(ship, hull):
    """The red rim round the barge, a block out from her planking, on a cornice and brackets of mangrove, with lanterns hung under it
    round the bow and the stern. Returns its cells, {(x, z): height}."""
    rows = {}
    for x, z in hull.rim():
        a, b = rows.get(z, (x, x))
        rows[z] = min(a, x), max(b, x)
    deck = {(x, z) for z, (a, b) in rows.items() for x in range(a, b + 1)}
    rim = {(x + a, z + c): side(min(max(z + c, 1), 37)) for x, z in deck for a in (-1, 0, 1) for c in (-1, 0, 1) if (x + a, z + c) not in deck}
    for (x, z), y in sorted(rim.items()):
        ship.put(x, y, z, RED)
        for way in ("east", "west", "north", "south"):
            d = DIRECTIONS[way]
            if (x + d[0], y - 1, z + d[2]) in hull.body.skin and (x, y - 1, z) not in ship.cells:
                ship.put(x, y - 1, z, "mangrove_stairs", facing=way, half="top")
            if rim.get((x + d[0], z + d[2])) == y + 1:
                ship.set(x, y + 1, z, "mangrove_stairs", facing=way)
    for z in (7, 19, 23, 31):
        for x, way in ((0, "east"), (22, "west")):
            ship.set(x, DECK - 1, z, "mangrove_planks")
            ship.put(x, DECK - 2, z, "mangrove_stairs", half="top", facing=way)
    for x, z in ((6, 0), (2, 2), (2, 36), (6, 38)):
        for c in both(x):
            ship.set(c, rim[(c, z)] - 1, z, "mangrove_planks")
            ship.put(c, rim[(c, z)] - 2, z, "lamp", hanging="true")
    return rim


# ---- the balloon -------------------------------------------------------------------------------------------------------------

def gore(x, z):
    """Which of the balloon's twelve panels a column belongs to, counted from the bow or the stern to the beam, and how far off its middle it lies."""
    turn = math.degrees(math.atan2(abs(x - MID), abs(z - MOUTH))) / 30
    return int(turn + .5), abs(turn - int(turn + .5))


def great_balloon(ship):
    """The balloon: half a globe over a cone, in twelve upright panels, plum and cream, that run from the gold collar at its mouth to the gold
    button on its crown, where a light burns. Round its widest part a gold girdle, hung with red and yellow pennants, a lantern at every point; in
    its open mouth the burner, copper bars under and before its fire, on three chains, and a wreath of lanterns."""
    def canvas(x, y, z):
        return GOLD if y == 11 or y == 27 and max(abs(x - MID), abs(z - MOUTH)) < 2 else CREAM if y > 11 and gore(x, z)[0] % 2 else PLUM
    bag = form(ship, lambda x, y, z: math.hypot(x - CX, z - MOUTH - .5) <= RADII.get(math.floor(y), -1), (1, 10, 9), (21, 27, 29), canvas,
               smooth=False, about=CX)
    disc = {(x, z) for x, y, z in bag.skin | bag.room if y == GIRDLE}
    tips = {}
    for x, z in sorted({(x + a, z + c) for x, z in disc for a, c in ((1, 0), (-1, 0), (0, 1), (0, -1))} - disc):
        ship.put(x, GIRDLE, z, GOLD)
        panel, off = gore(x, z)
        for down, reach in ((1, .42), (2, .25), (3, .1)):
            if off < reach:
                ship.put(x, GIRDLE - down, z, "yellow_wool" if panel % 2 else "red_wool")
        if off < .17:
            tips.setdefault((panel, x < MID, z < MOUTH), []).append((off, abs(x - MID), x, z))
    for _, _, x, z in map(min, tips.values()):
        ship.put(x, GIRDLE - 4, z, "lamp", hanging="true")
    ship.clear((MID - 1, 10, MOUTH - 1), (MID + 1, 10, MOUTH + 1))
    ship.put(MID, 11, MOUTH, "jack_o_lantern")
    ship.put(MID, 10, MOUTH, "waxed_copper_grate")
    ship.put(MID, 11, MOUTH - 1, "waxed_copper_trapdoor", facing="north", half="bottom", open="true")
    for a, c in ((1, 0), (-1, 0), (0, 1)):
        ship.put(MID + a, 11, MOUTH + c, "chain", axis="x" if a else "z")
    for a, c in ((2, 1), (1, 2)):
        for x in (MID - a, MID + a):
            for z in (MOUTH - c, MOUTH + c):
                ship.put(x, 9, z, "lamp", hanging="true")
    ship.set(MID, 27, MOUTH, "jack_o_lantern")
    return bag


def ropes(ship):
    """Four thick ropes, each twisted of a light and a dark strand, from gold eyes on the girdle to the corners of the barge, where it is made fast to
    a bitt on the rim; a flag over each eye."""
    for x, eye, way, back in ((3, 13, -1, "south"), (3, 25, 1, "north")):
        for c in both(x):
            ship.put(c, GIRDLE, eye, GOLD)
            ship.put(c, GIRDLE + 1, eye, "flag")
            ship.put(c, GIRDLE - 10, eye + way * 12, "stripped_spruce_log")
            for i in range(11):
                strand, z = "birch_stairs" if i % 2 else "oak_stairs", eye + way * (i + 1)
                ship.put(c, GIRDLE - i, z, strand, facing=back)
                if (c, GIRDLE - i - 1, z) not in ship.cells:
                    ship.put(c, GIRDLE - i - 1, z, strand, facing=OPPOSITE[back], half="top")


# ---- the wagons --------------------------------------------------------------------------------------------------------------

def wheel(ship, x, z, wood):
    """A wheel on the deck in the plane x, three across from row z: a ring of `wood` round the end of its axle."""
    y = DECK + 1
    for b, half in ((y, "top"), (y + 2, "bottom")):
        for c, way in ((z, "south"), (z + 2, "north")):
            ship.set(x, b, c, f"{wood}_stairs", facing=way, half=half)
    ship.set(x, y, z + 1, f"{wood}_slab", type="bottom")
    ship.set(x, y + 2, z + 1, f"{wood}_slab", type="top")
    ship.set(x, y + 1, z, f"{wood}_stairs", facing="north")
    ship.set(x, y + 1, z + 2, f"{wood}_stairs", facing="south")
    ship.set(x, y + 1, z + 1, "stripped_oak_log", axis="x")


def wagon(ship, plan, wall, wood):
    """A wagon's body, seven wide: its floor a step over the deck, painted walls between birch corner posts, four wheels of `wood`."""
    x0, x1, z0, z1 = plan
    fill(ship, (x0 + 1, HOUSE, z0 + 1), (x1 - 1, HOUSE, z1 - 1), "dark_oak_slab", type="top")
    for x, z in edge_cells(plan_box(*plan)):
        ship.put(x, HOUSE, z, "dark_oak_planks")
        for y in range(HOUSE + 1, HOUSE + 4):
            ship.set(x, y, z, "stripped_birch_wood" if x in (x0, x1) and z in (z0, z1) else wall)
    for x in (x0 - 1, x1 + 1):
        wheel(ship, x, z0 - 1, wood)
        wheel(ship, x, z1 - 2, wood)


def window(ship, x, z, out, wide=1, shutters=True):
    """A window in a wagon's side wall x, looking `out`: over a box of flowers, between white shutters."""
    ox = x + DIRECTIONS[out][0]
    for c in range(z, z + wide):
        for y in (HOUSE + 2, HOUSE + 3):
            ship.set(x, y, c, "glass_pane")
        ship.set(ox, HOUSE + 1, c, "flowering_azalea_leaves")
    for y in (HOUSE + 2, HOUSE + 3):
        for c in (z - 1, z + wide):
            if shutters and (ox, y, c) not in ship.cells:
                ship.set(ox, y, c, "birch_trapdoor", facing=out, open="true")


def bow_top(ship, plan, rib):
    """The bowed roof of a wagon aft, cream canvas between three painted ribs, reaching out over its porch, with a flag at its front; and the porch,
    with its step, its door and two boxes of flowers. In its aft wall a shuttered window looks out on the garden."""
    x0, x1, z0, z1 = plan
    mid = x0 + 3
    shell = roof(ship, x0, x1, z0 - 2, z1, HOUSE + 4, 2.9, kind="barrel", over=1,
                 name=lambda x, y, z: None if not z0 - 2 <= z <= z1 else rib if z in (z0 - 2, z0 + 2, z1) else CREAM)
    for x, y, z in shell.room:
        if z in (z0, z1):
            ship.set(x, y, z, CREAM)
    ship.put(mid, shell.tops()[(mid, z0 - 2)] + 1, z0 - 2, "flag")
    fill(ship, (x0, HOUSE, z0 - 1), (x1, HOUSE, z0 - 1), "dark_oak_slab", type="top")
    ship.put(mid, HOUSE, z0 - 2, "spruce_stairs", facing="south")
    door(ship, mid, HOUSE + 1, z0, "south")
    ship.set(mid, HOUSE + 5, z0, "porthole")
    ship.set(mid, HOUSE + 4, z1, "porthole")
    for y in (HOUSE + 2, HOUSE + 3):
        ship.set(mid, y, z1, "glass_pane")
        for x in (mid - 1, mid + 1):
            ship.put(x, y, z1 + 1, "birch_trapdoor", facing="south", open="true")
    for x in (x0, x1):
        mast(ship, x, HOUSE + 1, z0 - 1, HOUSE + 3, "birch_fence")
    for x in (x0 + 1, x1 - 1):
        ship.set(x, HOUSE + 2, z0, "glass_pane")
        ship.put(x, HOUSE + 1, z0 - 1, "flowering_azalea_leaves")
    ship.put(mid, HOUSE + 5, z0 - 1, "lamp", hanging="true")


def tilt(ship, x0, x1, z0, z1, y, stripe):
    """A tilt of wool, striped row by row in `stripe` and cream: its eaves, a cell wide on each side, on row y, and the rest a step higher. Its four
    birch posts run up to the cloth inside the eaves, a row in from its ends; the tilt brings the top of each."""
    top = plan_box(x0 + 1, x1 - 1, z0, z1)
    for plan, at in ((plan_box(x0, x1, z0, z1) - top, y), (top, y + 1)):
        lay(ship, plan, at, lambda x, _, z: CREAM if (z - z0) % 2 else stripe)
    lay(ship, {(x, z) for x in (x0 + 1, x1 - 1) for z in (z0 + 1, z1 - 1)}, y, "birch_fence")


def pilots_wagon(ship):
    """The yellow wagon: the pilot's cabin, white panels and plum hangings on its yellow walls; the double stair and its balcony; and the helm on the
    roof under a striped tilt."""
    x0, x1, z0, z1 = WAGONS[0]
    wagon(ship, WAGONS[0], "yellow_concrete", "mangrove")
    window(ship, x0, z0 + 2, "west", 2, False)
    window(ship, x1, z0 + 2, "east", 2, False)
    for x in (9, 10, 12, 13):
        for y in (HOUSE + 2, HOUSE + 3):
            ship.set(x, y, z0, "glass_pane")
        ship.put(x, HOUSE + 1, z0 - 1, "flowering_azalea_leaves")
    door(ship, MID, HOUSE + 1, z1, "north")
    fill(ship, (x0, BRIDGE, z0), (x1, BRIDGE, z1), "oak_planks")
    for x, z in plan_box(x0 - 1, x1 + 1, z0 - 1, z1) - plan_box(*WAGONS[0]):
        ship.put(x, BRIDGE, z, "bamboo_stairs", half="top", facing="east" if x < x0 else "west" if x > x1 else "south")
    # inside: his bunk, a chart desk with a chair, a chest and a barrel by the door
    bunk(ship, 9, HOUSE + 1, 6, "north", "yellow")
    ship.put(12, HOUSE + 1, 5, "cartography_table")
    ship.put(13, HOUSE + 1, 5, "bookshelf")
    ship.put(13, HOUSE + 1, 6, "lectern", facing="west")
    ship.put(9, HOUSE + 1, 9, "chest", facing="east")
    ship.put(13, HOUSE + 1, 9, "barrel")
    ship.put(13, HOUSE + 2, 9, "candle", candles=3)
    ship.put(MID, HOUSE + 3, 7, "lamp", hanging="true")
    ship.put(12, HOUSE + 1, 6, "spruce_stairs", facing="south")
    for z in (6, 7, 8):
        ship.put(MID, HOUSE + 1, z, "purple_carpet")
    panels(ship, HOUSE + 1, [(10, 5), (11, 5)], "south")
    panels(ship, HOUSE + 1, [(9, 7), (9, 8)], "east")
    panels(ship, HOUSE + 1, [(13, 7), (13, 8)], "west")
    panels(ship, HOUSE + 1, [(10, 9), (12, 9)], "north")
    for x in (10, 12):
        ship.put(x, HOUSE + 3, 9, "purple_wall_banner", facing="north")
    # the double stair to the helm, meeting on a balcony over the door, and the doorstep between its feet
    for x, toward in ((6, "east"), (16, "west")):
        flight(ship, x, DECK + 1, z1 + 1, toward, 5, "spruce_stairs", under="soffit")
    ship.put(MID, HOUSE, z1 + 1, "spruce_stairs", facing="north")
    ship.put(MID, BRIDGE, z1 + 1, "oak_planks")
    for x in range(9, 14):
        ship.put(x, BRIDGE, z1 + 2, "oak_planks")
    for x in (9, 13):
        mast(ship, x, DECK + 1, z1 + 2, BRIDGE - 1, "birch_fence")
    ship.put(MID, BRIDGE - 1, z1 + 2, "lamp", hanging="true")
    ship.put(12, HOUSE + 2, z1 + 1, "bell", facing="south")
    # the helm behind a gilt console, under its tilt; the speed pennant on top, a searchlight at each corner of the roof
    for x in (10, 11, 12):
        ship.put(x, BRIDGE + 1, z0, GOLD)
    bridge(ship, MID, BRIDGE + 1, z0 + 1, telegraph=1, panel=(10, BRIDGE + 1, z0 + 1), chart=(9, BRIDGE + 1, z0 + 3, "east"))
    ship.put(13, BRIDGE + 1, z0 + 3, "seat", facing="north")
    tilt(ship, x0 - 1, x1 + 1, z0 - 1, z0 + 5, BRIDGE + 4, "yellow_wool")
    ship.put(MID, BRIDGE + 6, z0, "pennant")
    for x in (x0, x1):
        ship.put(x, BRIDGE + 1, z0 - 1, "searchlight", facing="north")
        for z in (z0, z0 + 4):
            mast(ship, x, BRIDGE + 1, z, name="birch_fence")
    rails(ship, [(x, z1 + 2) for x in range(9, 14)] + [(x, z1) for x in (8, 9, 13, 14)] + [(x, z0 - 1) for x in range(x0, x1 + 1)]
          + [(x, z) for x in (x0 - 1, x1 + 1) for z in range(z0 - 1, z1 + 1)], BRIDGE + 1)


def familys_wagon(ship):
    """The red wagon: two bunks one over the other on each side of the window, a ladder up to them, a stove with its pipe, and a table with a cake
    on it under the lane's window."""
    up = HOUSE + 1
    wagon(ship, WAGONS[1], RED, "bamboo")
    bow_top(ship, WAGONS[1], "red_wool")
    window(ship, 1, 26, "west")
    window(ship, 7, 26, "east")
    for foot, way in ((25, "north"), (28, "south")):
        for z in (foot, foot + DIRECTIONS[way][2]):
            ship.put(2, up + 1, z, "birch_slab", type="top")
        bunk(ship, 2, up, foot, way, "red")
        bunk(ship, 2, up + 2, foot, way, "white")
    ship.put(2, up, 26, "spruce_slab", type="top")
    ship.put(2, up + 1, 26, "candle", candles=2)
    ladder(ship, 2, up, up + 1, 27, "east")
    ship.put(6, up, 25, "spruce_stairs", facing="north")
    ship.put(6, up, 26, "spruce_slab", type="top")
    ship.put(6, up, 27, "spruce_stairs", facing="south")
    ship.put(6, up, 29, "smoker", facing="west")
    for y in range(up + 1, HOUSE + 9):
        ship.set(6, y, 29, "smokestack")
    ship.set(6, HOUSE + 6, 29, CREAM)                               # the roof, closed round the pipe
    ship.put(5, up, 29, "barrel", facing="north")
    ship.put(4, up, 29, "chest", facing="north")
    ship.put(3, up, 29, "bookshelf")
    ship.put(6, up + 1, 26, "cake")
    for z in (25, 26, 27):
        ship.put(4, up, z, "white_carpet")
    panels(ship, up, [(3, 24), (5, 24)], "south")
    panels(ship, up, [(6, 24), (6, 28)], "west")
    for x in (3, 5):
        ship.put(x, up + 2, 24, "yellow_wall_banner", facing="south")
    ship.put(4, up + 4, 26, "lamp", hanging="true")


def shop(ship):
    """The teal wagon: the shop, its counter open to the lane under a striped awning, the stores along the wall, the workbenches at the back."""
    up = HOUSE + 1
    wagon(ship, WAGONS[2], "cyan_concrete", "bamboo")
    bow_top(ship, WAGONS[2], "cyan_wool")
    window(ship, 21, 26, "east")
    for z in (25, 26, 27):
        ship.set(15, up, z, "spruce_slab", type="top")
        for y in (up + 1, up + 2):
            ship.remove(15, y, z)
        ship.put(14, DECK + 1, z, "spruce_slab")
        ship.put(14, up + 2, z, "mangrove_slab" if z != 26 else "bamboo_slab", type="top")
        ship.put(13, up + 2, z, "mangrove_slab" if z != 26 else "bamboo_slab")
    ship.put(15, up + 1, 25, "lamp")
    ship.put(15, up + 1, 27, "candle", candles=3)
    for z in (24, 25, 28):
        for y in (up, up + 1):
            ship.put(20, y, z, "barrel", facing="west")
    ship.put(20, up, 29, "spruce_planks")
    ship.put(20, up + 1, 29, "red_wool")
    ship.put(20, up, 26, "crafting_table")
    ship.put(19, up, 29, "loom", facing="north")
    ship.put(18, up, 29, "cartography_table")
    ship.put(17, up, 29, "fletching_table")
    for x, y, wool in ((16, up, "orange"), (16, up + 1, "magenta"), (17, up + 1, "light_blue"), (19, up + 1, "yellow")):
        ship.put(x, y, 29, f"{wool}_wool")
    ship.put(16, up, 24, "chest", facing="south")
    ship.put(18, up + 4, 26, "lamp", hanging="true")
    for z in (25, 26, 27):
        ship.put(18, up, z, "green_carpet")


# ---- the square and the stern -------------------------------------------------------------------------------------------------

def stall(ship, x0, stripe):
    """A stall under a striped tilt, five wide from x0, its shelf on the ship's side and its counter toward the square."""
    port = x0 < MID
    for z in (13, 17):
        for x in (x0 + 1, x0 + 3):
            mast(ship, x, DECK + 1, z, DECK + 3, "birch_fence")
    tilt(ship, x0, x0 + 4, 12, 18, DECK + 4, stripe)
    shelf, counter = (x0, x0 + 3) if port else (x0 + 4, x0 + 1)
    for z in (14, 15, 16):
        ship.put(shelf, DECK + 1, z, "barrel", facing="east" if port else "west")
        ship.put(counter, DECK + 1, z, "spruce_slab", type="top")
    return shelf, counter


def square(ship):
    """The market square: a rose laid in its deck under the balloon's mouth, a target range and a greengrocer's, benches, strings of lanterns."""
    for x, z in plan_box(6, 16, 14, 24):
        far = math.hypot(x - MID, z - MOUTH)
        if 2.6 < far <= 3.7 or far < 1.2:
            ship.set(x, DECK, z, "dark_oak_planks" if far > 1.2 else GOLD)
        elif far <= 2.6:
            ship.set(x, DECK, z, "birch_planks")
    shelf, counter = stall(ship, 2, "pink_wool")
    for z in (14, 15, 16):
        ship.put(shelf, DECK + 2, z, "target")
    ship.put(counter, DECK + 2, 14, "candle", candles=3)
    shelf, counter = stall(ship, 16, "orange_wool")
    for z, fruit in ((14, "melon"), (16, "pumpkin")):
        ship.put(counter, DECK + 2, z, fruit)
    ship.put(shelf, DECK + 2, 15, "jack_o_lantern", facing="west")
    for x in (7, 8, 14, 15):
        ship.put(x, DECK + 1, SQUARE, "spruce_stairs", facing="north")
    for x in both(7):
        for z in range(11, 21):
            drop = z in (13, 16, 19)
            ship.put(x, 10, z, "chain", axis="y" if drop else "z")
            if drop:
                ship.put(x, 9, z, "lamp", hanging="true")


def whiten(ship, rim):
    """Paints the outer sides of the flower beds along the rim white, like the shutters."""
    for (x, z), y in rim.items():
        if ship.at(x, y + 1, z) == "minecraft:spruce_trapdoor":
            ship.set(x, y + 1, z, "birch_trapdoor", **ship.cells[(x, y + 1, z)][1])


def poop(ship, rim):
    """The raised stern: a stair up from the lane, beside the one that goes down; the funnel on its brick foot, with a bake-oven toward the stair and
    the seed barrels behind; and the kitchen garden: a long bed round the rail, a square one on each side of the funnel, azalea bushes at their
    corners, and a path between them with a bench at its end."""
    up = POOP + 1
    flight(ship, 13, DECK + 1, STERN - 2, "south", 2, "spruce_stairs", wide=5, under="spruce_planks")
    funnel(ship, MID, POOP, 15, 33, wall=RED, lip="slim")
    for x, z in edge_cells(plan_box(MID - 1, MID + 1, 32, 34)):
        ship.set(x, POOP, z, "oak_planks")
        ship.set(x, 15, z, "black")
        if abs(x - MID) + abs(z - 33) == 1:
            fill(ship, (x, up, z), (x, up + 1, z), "bricks", replace=True)
    ship.set(MID, up, 32, "smoker", facing="north")
    for x in both(10):
        ship.put(x, up, 32, "lamp")
        ship.put(x, up, 34, "barrel", facing="up")
        ship.put(x, up + 1, 34, "lamp")
    rows = {32: (1, 2), 33: (1, 2), 34: (1, 2), 35: (2, 3), 36: range(3, 9), 37: range(4, 9)}
    beds = {(c, z) for z, xs in rows.items() for x in xs for c in both(x) if (c, up, z) not in ship.cells}
    beds |= {(c, z) for x in (6, 7, 8) for z in (32, 33) for c in both(x)}
    bushes = {(c, z) for x, z in ((1, 32), (4, 37), (8, 33)) for c in both(x)}
    blooms = [(x, z, FLOWERS[(x * 3 + z) % 5]) for x, z in beds - bushes if (x * 5 + z * 3) % 4 == 0]
    for x in (10, 11, 12):
        ship.put(x, up, 37, "spruce_stairs", facing="south")
    ship.put(9, up, 37, "composter")
    ship.put(13, up, 37, "barrel", facing="up")
    garden(ship, beds, up, rim="spruce_trapdoor", blooms=blooms)
    whiten(ship, rim)
    for x in both(1):
        ship.set(x, up, 35, "stripped_birch_wood")
    lay(ship, bushes, up, "moss_block", replace=True)
    lay(ship, bushes, up + 1, "flowering_azalea")


# ---- below deck --------------------------------------------------------------------------------------------------------------

def engine_room(ship, hull):
    """The engine under the raised stern, with its bunker, and the stair from the lane beside its controls; a smithy to port and a bathroom to
    starboard, under the wagons, and a step up behind the engine to the stern windows. The steam mains run out under the deck's edges to the lift jets
    beneath the rim, and through the stern to the two jets that drive her."""
    outlets = drive(ship, "steam_engine_medium", 10, 1, STERN)
    store(ship, "steam", 12, 1, STERN - 1)
    hull.bulkhead(ship, ENGINES, 1, DECK - 1, "spruce_planks")
    for y in (1, 2, 3):
        for x in (10, 11, 12):
            ship.remove(x, y, ENGINES)
        for x in (4, 5, 6, 8):
            for c in both(x):
                if y > 1:
                    ship.set(c, y, ENGINES, "spruce_fence")
    main = [(8, y, 35) for y in (2, 3, 4, 5)] + [(x, 5, 35) for x in range(3, 20)]
    for x, toward in ((2, 1), (20, -1)):
        main += [(x + toward, 5, z) for z in (34, 33, 32)] + [(x, 5, 32), (x, 4, 32)]
        # along the side, and a step further in where the boarding stair is cut into it
        main += [(x, 4, z) for z in (*range(11, 14), *range(18, 32))] + [(x + toward, 4, z) for z in range(13, 19)]
        for z in (11, 27):
            main.append((x - toward, 4, z))
            jet(ship, "steam", x - 2 * toward, 4, z, "down", replace=True)
    duct(ship, "steam", main, replace=True)
    plumb(ship, "steam", outlets, [(7, 3, 37, "south"), (15, 3, 37, "south")], through=("spruce", "stripped_spruce"))
    for x in both(7):
        ship.put(x, 2, 37, "spruce_stairs", facing="north", half="top")     # a corbel under each of these two, where the stern rounds in
    # a post and a beam on each side, under the wagons, and two lamps between the posts
    for x, k, way in ((7, -1, "east"), (15, 1, "west")):
        for y in range(1, DECK):
            ship.put(x, y, BEAM, "stripped_spruce_log")
        for i, knee in ((k, way), (-k, OPPOSITE[way])):
            ship.put(x + i, DECK - 1, BEAM, "spruce_stairs", facing=knee, half="top")
        for i in range(1, 6):
            ship.put(x + k * i, DECK, BEAM, "stripped_spruce_log", axis="x")
    for x in both(8):
        ship.put(x, DECK - 1, 28, "lamp", hanging="true")
    # the smithy, and the coal behind it
    for x, z, tool, way in ((3, 25, "blast_furnace", "south"), (4, 25, "furnace", "south"), (5, 25, "crafting_table", None),
                            (3, 27, "smithing_table", None), (3, 28, "anvil", "north"), (3, 29, "grindstone", "east")):
        ship.put(x, 1, z, tool, **({"facing": way} if way else {}))
    for x, z in ((3, 26), (4, 26), (5, 26), (4, 27), (4, 28), (4, 29)):
        ship.put(x, 1, z, "gray_carpet")
    for z in (30, 31):
        for y in (1, 2):
            ship.put(3, y, z, "barrel", facing="east")
    for x, z in ((4, 33), (5, 33), (5, 34)):
        ship.put(x, 1, z, "coal_block")
    ship.put(4, DECK - 1, BEAM, "lamp", hanging="true")
    # hot water: a furnace between two barrels before the bathroom, the water butts behind it
    for x, what in ((17, "barrel"), (18, "furnace"), (19, "barrel")):
        ship.put(x, 1, ENGINES + 1, what, facing="south")
        ship.put(x, 1, ENGINES + 2, "light_blue_carpet")
    for x, y, z in ((18, 1, 33), (17, 1, 34), (17, 2, 34)):
        ship.put(x, y, z, "barrel", facing="north")
    bathroom(ship)
    # behind the engine, a step up to the stern windows
    ship.put(14, 1, 34, "spruce_stairs", facing="south")
    for x in range(9, 14):
        ship.put(x, 2, 35, "red_carpet")
    # the stair from the lane, firewood stacked under it, a lamp post and a rail beside its head
    flight(ship, 9, 1, 29, "north", 5, "spruce_stairs", under="soffit")
    ship.put(10, DECK + 1, 26, "birch_fence")
    ship.put(10, DECK + 2, 26, "lamp")
    rails(ship, [(10, z) for z in (27, 28)], DECK + 1)
    for x, y, z in ((9, 1, 25), (9, 2, 25), (9, 1, 26)):
        ship.put(x, y, z, "spruce_log", axis="x")


def bathroom(ship):
    """The bathroom, warm beside the boiler behind screens of frosted glass: a copper tub in white panels under the window, a washstand, and towels
    hung up on the beam to dry."""
    for y in range(1, DECK + 1):
        ship.put(15, y, 32, "stripped_spruce_log")
    screen = {(x, z) for z in (BEAM, 32) for x in range(16, 21)} | {(15, z) for z in range(28, 32)}
    lay(ship, screen, 1, "birch_planks")
    for y in range(2, DECK):
        lay(ship, screen, y, "white_stained_glass_pane")
    door(ship, 15, 1, 29, "east", "birch")
    for z in (28, 30):
        ship.set(15, 2, z, "birch_planks")                          # the door's frame, for glass would stop short of it
    for z, way in ((28, "north"), (30, "south")):
        ship.put(19, 1, z, "waxed_cut_copper_stairs", facing=way)
    ship.put(19, 1, 29, "waxed_cut_copper_slab")
    panels(ship, 1, [(18, z) for z in (28, 29, 30)], "west")
    ship.put(19, 1, 31, "waxed_cut_copper_slab", type="top")
    ship.put(19, 2, 31, "candle", candles=2)
    for x, colour in ((17, "white"), (18, "light_blue"), (19, "white")):
        ship.put(x, DECK, BEAM + 1, f"{colour}_wall_banner", facing="south")
    ship.put(17, DECK - 1, 30, "lamp", hanging="true")
    for z in (28, 29, 30):
        ship.put(17, 1, z, "light_blue_carpet")


def hold(ship, hull):
    """The hold: the painted star, lamps alight under the gold carpet on its heart, below two rows of posts, panes of colored glass in the bulkhead to the
    taproom; barrels, hay and the harvest along the port side; to starboard cargo nets on the wall, the shop's cloth and hay at the ends, and between
    them a clear floor for the crew's own chests."""
    hull.bulkhead(ship, TAP, 1, DECK - 1, "spruce_planks")
    for x, pane in ((4, "red"), (5, "yellow"), (6, "lime"), (7, "yellow"), (8, "red")):
        for c in both(x):
            for y in (2, 3):
                ship.set(c, y, TAP, f"{pane}_stained_glass_pane")
    door(ship, MID, 1, TAP, "south")
    for z in (15, 19, 23):
        for x in both(7):
            for y in range(1, DECK):
                ship.put(x, y, z, "stripped_spruce_log")
            for k, way in ((-1, "east"), (1, "west")):
                ship.put(x + k, DECK - 1, z, "spruce_stairs", facing=way, half="top")
    for z in range(14, 23):
        if z % 4 != 3:
            for y in (1, 2):
                ship.put(3, y, z, "barrel", facing="east")
    for x, y, z, what in ((3, 1, 13, "hay"), (3, 2, 13, "hay"), (4, 1, 13, "hay"), (3, 1, 15, "pumpkin"), (3, 1, 19, "melon"),
                          (3, 1, 23, "hay"), (4, 1, 23, "pumpkin")):
        ship.put(x, y, z, what)
    for x, y, z, what in ((19, 1, 13, "hay"), (19, 2, 13, "hay"), (18, 1, 13, "hay"),
                          (19, 1, 23, "orange_wool"), (18, 1, 23, "light_blue_wool"), (19, 2, 23, "magenta_wool")):
        ship.put(x, y, z, what)
    for z in (19, 20, 22, 23):
        for y in (2, 3):
            ship.put(20, y, z, "net", facing="west")
    for z in (17, 21):
        for x in both(9):
            ship.put(x, DECK - 1, z, "lamp", hanging="true")
    ship.set(MID, HOLD, STAR, "jack_o_lantern")
    ship.put(MID, HOLD + 1, STAR, "yellow_carpet")
    for way in HORIZONTAL:                                          # the rest of the star's heart, the faces turned into the planks round it
        ship.set(MID + DIRECTIONS[way][0], HOLD, STAR + DIRECTIONS[way][2], "jack_o_lantern", facing=way)
        ship.put(MID + DIRECTIONS[way][0], HOLD + 1, STAR + DIRECTIONS[way][2], "yellow_carpet")


def taproom(ship, hull):
    """The taproom in the bow: seats at the bar, the kegs stepped up behind it under the bow windows, a smoker at one end of them, a furnace and a
    workbench at the other; a booth at the port window, a settle with a table under the colored panes, a target for darts by the door; and along the
    starboard side the stair from the deck, past a window, over a rack of kegs."""
    flight(ship, 19, 1, 8, "south", 5, "spruce_stairs", under="soffit")
    ship.set(19, 1, 8, "spruce_stairs", facing="east", half="bottom")   # the first step faces the bar, for the way onto it is from there
    rails(ship, [(18, z) for z in (9, 10, 11)], DECK + 1)
    for x, y, z in ((19, 1, 10), (19, 1, 11), (19, 2, 11), (20, 2, 10), (20, 3, 11)):
        ship.put(x, y, z, "barrel", facing="west")
    ship.put(20, 2, 11, "spruce_planks")
    for x in range(8, 15):
        ship.put(x, 1, 5, "barrel", facing="south")
        ship.put(x, 2, 4, "barrel", facing="south")
        ship.put(x, 1, 7, "dark_oak_slab", type="top")
    ship.put(7, 1, 5, "smoker", facing="south")
    ship.put(15, 1, 5, "furnace", facing="south")
    ship.put(16, 1, 6, "crafting_table")
    ship.put(17, 1, 6, "barrel", facing="up")
    ship.put(17, 2, 6, "lamp")
    for x in both(8):
        ship.put(x, 2, 5, "lamp")
        ship.put(x, DECK - 1, 7, "lamp", hanging="true")
    for x, candles in ((10, 3), (12, 4)):
        ship.put(x, 2, 5, "candle", candles=candles)
    for x in (9, 11, 13):
        ship.put(x, 1, 8, "seat", facing="north")
    for x in range(8, 15):
        ship.put(x, 1, 9, "red_carpet")
    for x in (3, 4):
        ship.put(x, 1, 8, "spruce_stairs", facing="north")
        ship.put(x, 1, 9, "dark_oak_slab", type="top")
        ship.put(x, 1, 10, "spruce_stairs", facing="south")
    ship.put(3, 2, 9, "candle", candles=3)
    ship.put(4, DECK - 1, 9, "lamp", hanging="true")
    ship.put(8, 1, 11, "jukebox")
    ship.put(7, 1, 11, "bookshelf")
    for x in range(14, 18):
        ship.put(x, 1, 11, "spruce_stairs", facing="south")
    for x in (15, 16):
        ship.put(x, 1, 10, "dark_oak_slab", type="top")
    ship.put(15, 2, 10, "candle", candles=3)
    ship.put(16, DECK - 1, 9, "lamp", hanging="true")
    ship.set(13, 2, TAP, "target")


# ---- the finish --------------------------------------------------------------------------------------------------------------

def stem_and_rudder(ship):
    """The gilded stem, with the eagle before its head and a lantern on it; and under the stern a great red rudder on a gilded post, with the
    nameplate over it."""
    for y, z in ((1, 2), (2, 1)):
        ship.set(MID, y, z, "oak_stairs", facing="south", half="top")
    for y in range(3, 8):
        ship.set(MID, y, 0, GOLD)
    ship.put(MID, 8, 1, GOLD)
    ship.put(MID, 9, 1, "lamp")
    ship.put(MID, 8, 0, "figurehead", design="eagle")
    for y in range(1, 6):
        for z in range(36 if y == 1 else 37 if y == 2 else 38, 39):
            ship.put(MID, y, z, GOLD)
    fill(ship, (MID, 1, 39), (MID, 4, 40), RED)
    for y, z, half in ((1, 40, "top"), (4, 40, "bottom"), (5, 39, "bottom")):
        ship.set(MID, y, z, "mangrove_stairs", facing="north", half=half)
    ship.put(MID, 7, 39, "nameplate")


def way_aboard(ship):
    """On each side a stair from the ground to the square, cut into the barge's planking, behind a red string that runs down from the rim with a post
    on every step. The steam main passes behind its wall."""
    for x, inboard in ((1, 1), (W - 2, -1)):
        flight(ship, x, 0, 13, "south", 6, "spruce_stairs", under="soffit")
        for i in range(5):
            z = 13 + i
            # the planking behind the stair
            for y in range(max(2, i), DECK):
                if (x + inboard, y, z) not in ship.cells:
                    ship.put(x + inboard, y, z, "spruce")
            # the string, which takes the place of the rim
            if z > 14:
                ship.remove(x - inboard, DECK - 1, z)
                ship.remove(x - inboard, DECK, z)
            if i:
                ship.set(x - inboard, i, z, RED)
                ship.put(x - inboard, i + 1, z, "railing")
                ship.put(x - inboard, i - 1, z, "mangrove_stairs", facing="north", half="top")
        ladder(ship, x - inboard, 0, 1, 13, "north")                    # at the string's foot, for the last step in a dock
        ship.put(x, DECK + 1, 14, "railing")


def on_deck(ship, rim):
    """The stairs from the ground, the stem and the rudder; beds along the bow's rails, a composter and a barrel by each; the look-out's steps, with a
    bench beside them, and its clamp; the lamp posts, the rails and the running lights."""
    way_aboard(ship)
    for x0 in (1, 20):
        garden(ship, plan_box(x0, x0 + 1, 7, 10), DECK + 1, rim="spruce_trapdoor",
               blooms=[(both(1 + k)[x0 > MID], 7 + 3 * k, FLOWERS[k + x0 % 3]) for k in (0, 1)])
    whiten(ship, rim)
    for x in both(3):
        ship.put(x, DECK + 1, 6, "composter")
        ship.put(x, DECK + 1, 5, "barrel", facing="up")
    for x in (4, 5, 6, 16, 17, 18):
        ship.put(x, DECK + 1, 3, "spruce_stairs", facing="north")
    ship.put(MID, HOUSE + 1, 3, "clamp", facing="north")
    for x in both(8):
        ship.put(x, HOUSE + 1, 3, "lamp")
    stem_and_rudder(ship)
    for x, z in ((5, 0), (1, 4), (0, 11), (0, 20), (0, 31), (3, 38)):
        for c in both(x):
            ship.put(c, rim[(c, z)] + 1, z, "birch_fence")
            ship.put(c, rim[(c, z)] + 2, z, "lamp")
    rail = {(x, y + 1, z) for (x, z), y in rim.items() if (x, y + 1, z) not in ship.cells and not (x in both(0) and 15 <= z <= 17)}
    for x, y, z in sorted(rail):
        if any(n in rail or (ship.at(*n) or "").endswith(("fence", "stairs")) for n in ((x, y, z - 1), (x, y, z + 1), (x - 1, y, z), (x + 1, y, z))):
            ship.put(x, y, z, "railing")
    ship.set(2, 8, 3, "red_light")
    ship.set(20, 8, 3, "green_light")


def lighten(ship, hull):
    """Leaves out the blocks of the top strake that a flower bed, the rim, the deck and the strake below hide from every side: she carries nearly all
    that her engine drives at full speed."""
    whole = ("_planks", "_wood", "_concrete")
    hidden = [(x, y, z) for x, y, z in hull.body.skin if ship.at(x, y + 1, z) in ("minecraft:dirt", "minecraft:moss_block")
              and all((ship.at(x + a, y + b, z + c) or "").endswith(whole)
                      for a, b, c in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)))]
    for p in hidden:
        ship.remove(*p)
