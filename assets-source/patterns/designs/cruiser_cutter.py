"""The Meridian Clipper: a long navy hull with a red bottom and gilt lines, under one ivory envelope drawn round with meridians, and a
striped spanker over the stern.

Her main deck runs flush from the forecastle to the stern. Forward of the waist stands the mess with its galley, aft of it the chart room,
with the bridge on its roof, looking forward under the envelope. The stern is glazed over from side to side: a glasshouse, out in the
sunlight behind the envelope. A wide stair in the waist leads down to the hold, two floors high with a gallery round it; ahead of the hold
lie the berths, over a root cellar, and behind it the engine room, with the engineer's cabin under the counter. Rope ladders on both sides
of the waist lead up from the ground.

The steam twin has two steam engines in line where the turbine and its workshop stand; one funnel rises through the chart room, the other
through the glasshouse."""
from shipkit import *

CX, MID = 12.5, 12                               # the ship's middle, and its middle column
HOLD, BERTH, DECK, BRIDGE = 1, 4, 8, 12          # the floors; the forecastle's lies two over the main deck
FORE, BERTHS, ENGINES, STERN = 14, 23, 37, 52    # the last row of the forecastle, and the three bulkheads


def build(steam=False):
    id, twin_of = steam_variant("cruiser_cutter", steam)
    ship = Ship(id, "cruiser", (25, 36, 60), steam_twin_of=twin_of)
    hull = lay_hull(ship)
    bag = envelope(ship)
    great_hold(ship, hull)
    berths(ship, hull)
    engine_room(ship, hull, steam)
    stern_cabin(ship, hull)
    mess(ship)
    chart_room(ship, steam)
    bridge_deck(ship)
    glasshouse(ship, hull, steam)
    if steam:
        for z in (43, 49):
            funnel(ship, MID, DECK, 20, z, lip="slim")
    on_deck(ship, hull)
    spanker(ship)
    gas(ship, bag.room, 6.0)
    light(ship)
    return finish(ship)


def lay_hull(ship):
    """A raked clipper bow, a low sheer, a full middle for the engines, and a round stern drawn up over the jets."""
    hull = Hull(CX, 7, 59, beam=curve((7, .5), (10, 1.8), (14, 3.8), (20, 6.4), (27, 8.1), (33, 8.5), (46, 8.5), (52, 7.7), (55, 6.8), (57.4, 5.2), (59, 2.9)),
                keel=curve((7, 10.2), (8, 8), (9.5, 5.8), (12, 3.3), (16, 1.1), (21, 0), (49, 0), (52, .8), (54.5, 2.8), (57, 5.4), (59, 7.6)),
                sheer=curve((7, 13), (13, 11.6), (20, 10.6), (29, 10), (46, 10), (52, 10.2), (59, 11.2)),
                section=curve((7, 1.3), (15, 1.8), (24, 3), (33, 4.6), (50, 4.6), (55, 3), (59, 2.4)))

    def planking(x, y, z):
        line = 3.6 + max(0, (16 - z) * .42) + max(0, (z - 51) * .45)
        return "stripped_oak" if y >= math.floor(hull.sheer(z + .5) - .3) or line <= y < line + 1 else "mangrove" if y < line else "blue"
    hull.draw(ship, planking)
    hull.floor(ship, HOLD, "spruce_planks", lambda x, z: 16 < z < STERN)
    hull.floor(ship, BERTH, "spruce_planks", lambda x, z: z < BERTHS or z > STERN)
    hull.floor(ship, DECK, "spruce_planks", lambda x, z: z > FORE)
    hull.floor(ship, DECK + 2, "spruce_planks", lambda x, z: z <= FORE)
    for z in (BERTHS, ENGINES, STERN):
        hull.bulkhead(ship, z, HOLD + 1, DECK - 1, "dark_oak_planks")
    hull.ports(ship, 6, (18, 21, 25, 28, 32, 35, 40, 43, 46, 49, 54, 56))
    return hull


def envelope(ship):
    """The envelope: ivory, with navy meridians running from nose to tail, gilt hoops, and fins."""
    def canvas(x, y, z):
        return "blue" if y == 25 or abs(x - MID) == 5 else "white_wool"
    bag = balloon(ship, CX, 25.5, 2, 40, 8.5, hoops((9, 17, 25, 33), "stripped_oak_wood", canvas), ry=7.5, blunt=2.4, nose=.42)
    for z in (13, 21, 29, 37):
        ship.put(MID, min(y for x, y, zz in bag.skin if (x, zz) == (MID, z)) - 1, z, "lamp", hanging="true")
    fins(ship, MID, 25, range(30, 41), curve((30, 8), (34, 11), (40, 12.4)), "blue", tip="stripped_oak_wood", sides=("port", "starboard"))
    fins(ship, MID, 25, range(30, 41), curve((30, 7), (35, 9), (40, 10)), "blue", tip="stripped_oak_wood", sides=("top",))
    return bag


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 24 - x


def inside(hull, y, z):
    """The first free column inside the hull's port side."""
    return min(x for x, zz in hull.level(y) if zz == z)


def great_hold(ship, hull):
    """The hold: the stair down from the waist, a gallery round it, stacks of barrels and open bays for the crew's own chests."""
    for z in range(BERTHS + 1, ENGINES):
        for x in range(5, 20):
            if (x in (5, 6, 7, 17, 18, 19) or z in (24, 25, 36) or z == 29) and (x, BERTH, z) not in ship.cells:
                ship.put(x, BERTH, z, "spruce_planks")
    flight(ship, 13, HOLD + 1, 27, "south", 7, wide=3, under="soffit")
    for z in (27, 30, 33):
        for x in both(7):
            for y in (2, 3, 5, 6, 7):
                ship.set(x, y, z, "stripped_oak_log")
    rails(ship, [(x, z) for x in both(7) for z in range(26, 36) if z != 29] + [(x, 25) for x in range(8, 17)] + [(x, 36) for x in range(8, 17)], BERTH + 1)
    for z in (25, 26, 31, 32, 35):
        for y in (2, 3):
            for x in both(inside(hull, 2, z)):
                ship.put(x, y, z, "barrel", facing="east" if x < MID else "west")
    for x in both(inside(hull, 2, 28)):
        ship.put(x, HOLD + 1, 28, "chest", facing="east" if x < MID else "west")
    for x in both(9):
        for z in (27, 33):
            ship.put(x, DECK - 1, z, "chain")
            ship.put(x, DECK - 2, z, "lamp", hanging="true")
    door(ship, MID, BERTH + 1, BERTHS, "south", "dark_oak")
    door(ship, MID, HOLD + 1, BERTHS, "south", "dark_oak")


def berths(ship, hull):
    """Six berths with a table between them, and the root cellar under their floor, with beds of soul sand for nether wart."""
    for z in (14, 17, 20):
        x = max(inside(hull, BERTH + 1, z), inside(hull, BERTH + 1, z + 1))
        for at in both(x):
            bunk(ship, at, BERTH + 1, z, "south", "blue")
    for z in (16, 19, 22):
        for at in both(inside(hull, BERTH + 1, z)):
            ship.put(at, BERTH + 1, z, "barrel", facing="up")
    for z in (17, 18):
        ship.put(MID, BERTH + 1, z, "dark_oak_slab", type="top")
        for x in both(MID - 1):
            ship.put(x, BERTH + 1, z, "spruce_stairs", facing="west" if x < MID else "east")
    ship.put(MID, BERTH + 2, 17, "candle", candles=3, lit="true")
    ship.put(MID, DECK - 1, 18, "lamp", hanging="true")
    for z in range(19, 23):
        ship.put(MID, BERTH + 1, z, "blue_carpet")
    garden(ship, {(x, z) for z in range(19, 22) for k in (0, 1) for x in both(inside(hull, HOLD + 1, z) + k)}, HOLD + 1, soil="soul_sand")


def engine_room(ship, hull, steam):
    """The turbine with a workshop behind it, or two steam engines in line; the jets blow out under the counter, and one from each quarter."""
    up = HOLD + 1
    if steam:
        outlets = drive(ship, "steam_engine_medium", MID - 1, up, 41) + drive(ship, "steam_engine_medium", MID - 1, up, 47)
        store(ship, "steam", 13, up, 40)
        store(ship, "steam", 13, up, 46)
    else:
        outlets = drive(ship, "turbine_engine_large", MID, up, 41)
        store(ship, "turbine", 15, up, 40)
        for x, tool in ((7, "blast_furnace"), (8, "furnace"), (9, "crafting_table"), (10, "smithing_table"), (13, "anvil"), (14, "grindstone")):
            ship.put(x, up, 51, tool, **({"facing": "north"} if tool not in ("crafting_table", "smithing_table") else {}))
        for y in (6, 7):
            ship.put(MID, y, 50, "chain")
        ship.put(MID, 5, 50, "lamp", hanging="true")
    for z in (40, 47):
        for x in both(7):
            ship.put(x, DECK - 1, z, "lamp", hanging="true")
    door(ship, MID, up, ENGINES, "south", "dark_oak")
    flight(ship, 18, up, 49, "south", 3, wide=2, under="spruce_planks")
    door(ship, 17, BERTH + 1, STERN, "south", "dark_oak")
    ways = {(x, y, z) for x in range(5, 20) for y in (2, 3) for z in range(38, 52)}
    clear = {(MID, 2, ENGINES), (MID, 3, ENGINES)} | {(x, y, z) for x in (16, 17, 18) for y in range(2, 8) for z in range(47, 52)}    # the door, and headroom up the stair
    era = "steam" if steam else "turbine"
    pipes = plumb(ship, era, outlets, [(x, 2, 54, "south") for x in ((8, 10, 14, 16) if steam else (9, 12, 15))] + [(4, 3, 48, "west")],
                  through=("dark_oak_planks", "mangrove"), dear=ways, avoid=clear)
    plumb(ship, era, pipes, [(20, 3, 48, "east")], dear=ways, avoid=clear)
    for x, toward in ((4, "east"), (20, "west")):                 # planks close in about each side jet, so that no daylight shows round it
        ship.put(x, 2, 48, "mangrove_stairs", facing=toward, half="top")
        ship.put(x, 3, 49, "mangrove_planks")
    for x in both(5):
        for y in (2, 3):
            ship.put(x, y, 47, "mangrove_planks")


def stern_cabin(ship, hull):
    """The engineer's cabin under the glasshouse, with a ladder up into it."""
    up = BERTH + 1
    for x in range(10, 15):
        ship.set(x, up + 1, 57, "glass")
        ship.set(x, up + 2, 58, "glass")
    bunk(ship, 8, up, 53, "south", "blue")
    ship.put(16, up, 54, "chest", facing="west")
    for x in (13, 14, 15):
        ship.put(x, up, 55, "dark_oak_slab", type="top")
    ship.put(15, up + 1, 55, "candle", candles=2, lit="true")
    ship.put(14, up, 54, "spruce_stairs", facing="north")
    ladder(ship, 10, up, DECK, 53, "south")


def mess(ship):
    """The galley along the fore wall, and a booth on each side of the way through."""
    up = DECK + 1
    cabin(ship, 8, 16, 19, 27, up, BRIDGE - 1, "birch_planks", post="stripped_oak_wood", window="glass_pane", sill=1, every=2, first=2)
    roof(ship, 8, 16, 19, 27, BRIDGE, 1.5, "dark_oak", kind="barrel", over=1, ends="birch_planks")
    door(ship, MID, up, 27, "north")
    door(ship, MID, up, 19, "south")
    for x, what in ((9, "barrel"), (10, "smoker"), (11, "furnace"), (13, "crafting_table"), (14, "barrel"), (15, "barrel")):
        ship.put(x, up, 20, what, **({} if what == "crafting_table" else {"facing": "south"}))
    ship.put(15, up + 1, 20, "barrel", facing="south")
    for x, back in ((9, "west"), (11, "east"), (13, "west"), (15, "east")):
        for z in (23, 24, 25):
            ship.put(x, up, z, "spruce_stairs", facing=back)
    for x in both(10):
        for z in (23, 24, 25):
            ship.put(x, up, z, "dark_oak_slab", type="top")
        ship.put(x, up + 1, 23 if x < MID else 25, "candle", candles=2, lit="true")
        ship.put(x, min(y for (a, y, c) in ship.cells if (a, c) == (x, 24) and y >= BRIDGE) - 1, 24, "lamp", hanging="true")


def chart_room(ship, steam):
    """The chart room and the captain's bunk; the bridge stands on its roof."""
    up = DECK + 1
    cabin(ship, 7, 17, 35, 46, up, BRIDGE - 1, "birch_planks", post="stripped_oak_wood", window="glass_pane", sill=1, every=2, first=2)
    lay(ship, plan_box(6, 18, 35, 46), BRIDGE, lambda x, y, z: "stripped_oak" if x in (6, 18) or z in (35, 46) else "spruce_planks")
    door(ship, MID, up, 35, "south")
    door(ship, MID, up, 46, "south")
    for z in range(37, 41):
        for y in (up, up + 2):
            ship.put(8, y, z, "bookshelf")
    ship.put(8, up + 1, 37, "bookshelf")
    ship.put(8, up + 1, 40, "bookshelf")
    ship.put(9, up, 42, "lectern", facing="east")
    for z in (37, 38, 39):
        ship.put(16, up, z, "spruce_stairs", facing="east")
    ship.put(15, up, 38, "dark_oak_slab", type="top")
    for x in range(11, 14):
        for z in (38, 39, 40):
            ship.put(x, up, z, "dark_oak_slab", type="top")
    ship.put(MID, up + 1, 39, "candle", candles=4, lit="true")
    ship.put(11, up + 1, 40, "flower_pot")
    for x, z in {(x, z) for x in range(10, 15) for z in range(37, 42)} - {(x, z) for x in range(11, 14) for z in range(38, 41)}:
        if (x, up, z) not in ship.cells:
            ship.put(x, up, z, "blue_carpet")
    bunk(ship, 8, up, 43, "south", "blue")
    ship.put(8, up, 45, "barrel", facing="up")
    ship.put(16, up, 43, "chest", facing="west")
    ship.put(16, up, 44, "dark_oak_slab", type="top")
    ship.put(16, up, 45, "dark_oak_slab", type="top")
    ship.put(15, up, 45, "spruce_stairs", facing="west")
    for x in both(10):
        ship.put(x, BRIDGE - 1, 39, "lamp", hanging="true")


def bridge_deck(ship):
    up = BRIDGE + 1
    for x in (11, 12, 13):
        ship.put(x, up, 35, "dark_oak_planks")
    bridge(ship, MID, up, 36, telegraph=1, panel=(11, up, 36), chart=(9, up, 37))
    for x in (8, 17):
        flight(ship, x, DECK + 1, 31, "south", 4, wide=2, under="birch_planks")
    for x in both(6):
        ship.put(x, up, 35, "searchlight", facing="north")
    for z in (36, 45):
        for x in both(7):
            ship.put(x, up, z, "lantern")
    rails(ship, [(x, 35) for x in (9, 10, 14, 15)] + [(x, z) for x in both(6) for z in range(36, 47)] + [(x, 46) for x in range(7, 18)], up)


def glasshouse(ship, hull, steam):
    """Glass from the gunwale up round the whole stern, vaulted over between gilt ribs: beds along both sides, a flowering tree, or the
    second funnel, in the middle, and seats under the stern window with a flower at either end."""
    up = DECK + 1

    def vault(x, y, z):
        u, v = abs(x - CX) / hull.beam(z), max(0, z - 51) / 8.2
        k = u ** 2.6 + v ** 2.6
        return z >= 47 and k < 1 and y <= 11.4 + 3.6 * (1 - k) ** .5
    form(ship, vault, (4, up, 47), (20, 15, 58), lambda x, y, z: None if z == 47 and 7 <= x <= 17 and y < BRIDGE else "stripped_oak_wood" if z in (47, 51, 55) else "glass", about=CX)
    for x in range(10, 15):
        ship.set(x, up + 1, 58, "glass")
    for x, z in ((5, 53), (5, 54), (6, 55)):         # whole blocks where the gunwale steps in under the glass
        for side in both(x):
            ship.set(side, up + 1, z, "stripped_oak_wood")
    for x in (5, 18):
        door(ship, x, up, 47, "south", "oak")
    beds = {(x, z) for z in range(49, 56) for k in (0, 1) for x in both(inside(hull, up, z) + k)}
    garden(ship, beds, up, rim="oak_trapdoor")
    for y in range(up, 32):
        ship.set(MID, y, 51, "dark_oak_log")
    planter = {(x, z) for x in (11, 12, 13) for z in ((51, 52) if steam else (50, 51, 52))} - {(MID, 51)}
    garden(ship, planter, up, soil="moss_block", rim="oak_trapdoor", blooms=[(x, z, ("azure_bluet", "flowering_azalea", "cornflower")[(x + z) % 3]) for x, z in planter])
    for x in (11, 12, 13):
        ship.put(x, up, 57, "seat", facing="south")
    for x in both(10):
        ship.set(x, up, 57, "moss_block")
        ship.put(x, up + 1, 57, "cornflower")
    ship.put(MID, up + 4, 55, "lamp", hanging="true")
    ship.put(9, up, 56, "composter")
    ship.put(15, up, 56, "barrel", facing="up")


def on_deck(ship, hull):
    """The bowsprit, the clamp and the bell, the rails, the shrouds that carry the hull, and the ways aboard."""
    up = DECK + 1
    for y, rows in ((12, range(5, 10)), (13, range(1, 7)), (14, range(0, 3))):
        for z in rows:
            ship.set(MID, y, z, "dark_oak_log", axis="z")
    ship.put(MID, 11, 6, "figurehead")
    ship.put(MID, 8, 59, "nameplate")
    ship.put(MID, up + 2, 11, "clamp")
    flight(ship, 11, up, 16, "north", 2, wide=3)
    ship.put(11, up + 1, 18, "bell", facing="north")
    rails(ship, [(x, z) for x in both(10) for z in range(29, 34)] + [(x, 29) for x in (11, 12, 13)], up)
    for z in (17, 21, 25, 29, 33):
        rim = hull.rim(z, z)
        for x in {min(a for a, _ in rim), max(a for a, _ in rim)}:
            mast(ship, x, rim[(x, z)] + 1, z, name="chain")
    hull.ladder(ship, 31)
    ship.put(4, up + 1, 34, "red_light")
    ship.put(20, up + 1, 34, "green_light")
    hull.rail(ship, z1=46)
    rails(ship, [(x, FORE) for x in (8, 9, 10, 14, 15, 16)], up + 2)


def spanker(ship):
    """The sail over the stern, on the mast that stands in the glasshouse: a boom, a gaff, and ivory canvas in navy stripes."""
    for z in range(52, 60):
        peak = round(27 + (z - 52) * .5)
        ship.set(MID, 17, z, "dark_oak_log", axis="z")
        ship.set(MID, peak + 1, z, "dark_oak_log", axis="z")
        for y in range(18, peak + 1):
            ship.set(MID, y, z, "blue" if y % 4 == 1 else "white_wool")
    ship.put(MID, 32, 51, "flag")
    ship.put(MID, 32, 59, "white_light")
