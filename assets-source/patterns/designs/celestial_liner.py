"""The Celestial Liner: a great white ocean liner of the skies, with a knife of a bow, a teal bottom and band, a gold line from stem to stern, and
three raked teal funnels with a golden star alight on each side, which hold her gas.

The hold's deck has, from the bow, the chain locker, with a ladder to the main deck, the hold, the crew's mess, the galley, and the engine
hall, two decks high. The cabin deck over it has six staterooms along a corridor; the reception, with a side port and a ramp in each side of
the ship; the dining saloon, from which a window and two doors open on the galleries of the engine hall; and the engineers' cabin under the
counter, with windows over the jets.

The main deck has an open promenade all round: within it lie the smoking room, the library, the stair hall, the ballroom, the palm court and
the winter garden, before it the forecastle and behind it the terrace. The promenade deck has a glazed walk along both sides, two suites
with a veranda over the bow, and the gallery of the ballroom. On the boat deck stand the bridge with its wings, the captain's cabin, the
chart room, and the cafe under the aft dome, between the lifeboats. The sun deck lies open round the funnels.

The grand staircase climbs from the reception to the boat deck under the fore dome; beneath it the crew's stair goes down to the mess, and
another leads from the galley to the dining saloon. Outside, stairs in pairs climb over the stern from the terrace to the sun deck."""
from shipkit import *
from shipkit import _opaque, _sturdy

W, H, L = 25, 40, 87
CX, MID = 12.5, 12                                                   # the ship's middle, and its middle column
HOLD, CABINS, MAIN, PROM, BOAT, SUN = 0, 5, 9, 13, 17, 21            # the floors, from the bottom up
FORE = 11                                                            # the forecastle's deck, over rows 0 to 13
FUNNELS = 27, 42, 57                                                 # the middle rows of the three funnels, at their feet
DOMES = 35, 50                                                       # the real middles of the two domes between them
HALL, SALON, COURT = 30, 41, 60                                      # the walls ahead of the stair hall, of the ballroom and of the palm court
ENGINES, COUNTER = 54, 71                                            # the bulkheads ahead of the engine hall and of the counter
BOAT_WOOD, BOAT_STEP = "oak_planks", "oak_stairs"                    # the lifeboats, whole and stepped
PAINT = "white_concrete"                                             # the paint of the hull and the houses; columns and trim are quartz
BAND = "warped_planks"                                               # the teal band along the hull, and the funnels
GILT, RAIL = "stripped_oak_wood", "oak_fence"                        # the gold: the line, the stem, the masts, and every outer rail
PANEL, POST = "dark_oak_planks", "stripped_dark_oak_wood"            # the paneling


def build(steam=False):
    ship = Ship("celestial_liner", "dreadnought", (W, H, L))
    hull = lay_hull(ship)
    decks(ship, hull)
    gasholders = funnels(ship)
    engine_hall(ship, hull)
    hold(ship, hull)
    mess(ship, hull)
    galley(ship, hull)
    reception(ship, hull)
    grand_staircase(ship)
    staterooms(ship, hull)
    dining_saloon(ship, hull)
    engineers_cabin(ship, hull)
    library(ship)
    ballroom(ship)
    winter_garden(ship)
    suites(ship)
    bridge_deck(ship)
    cafe(ship)
    stairs_aft(ship)
    promenades(ship, hull)
    lifeboats(ship)
    foredeck(ship, hull)
    terrace(ship)
    bulwark_lamps(ship, hull)
    sun_deck(ship)
    railings(ship)
    rigging(ship)
    lighten(ship)
    gas(ship, gasholders, 1.75)
    # soot over the gas, in the mouths of the funnels
    for x, y, z in set().union(*gasholders):
        if y == SUN + 10 and fits(ship, (x, y + 1, z)):
            ship.put(x, y + 1, z, "black_carpet")
    light(ship)
    return finish(ship)


def lighten(ship):
    """Leaves out every block that six whole ones hide: nobody can see it gone, and the ship is the lighter for it."""
    whole = {p for p, cell in ship.cells.items() if _opaque(cell)}

    def hidden(x, y, z):
        # what stands on a block by itself keeps it
        return all((x + d[0], y + d[1], z + d[2]) in whole for d in DIRECTIONS.values()) \
            and any((x + a, y + 1, z + b) in whole for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
    plain = ["minecraft:" + name for name in ("birch_planks", "spruce_planks", "quartz_pillar", PAINT, PANEL, POST)]
    for p in [p for p in ship.cells if ship.at(*p) in plain and hidden(*p)]:
        ship.remove(*p)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 24 - x


def outer(x):
    """The side of the ship a column lies on, and the way back in."""
    return ("west", "east") if x < MID else ("east", "west")


def inward(x):
    """The step across the ship from a column toward the middle."""
    return 1 if x < MID else -1


def inner(hull, y, *rows):
    """The first free column inside the hull's port side at a height, over all of `rows`."""
    return max(min(x for x, zz in hull.level(y) if zz == z) for z in rows)


def oval(half, z0, z1, fore=6, aft=6, p=2.3, within=None):
    """The plan of a deck or a house: `half` to each side of the middle from row z0 to z1, rounded over `fore` and `aft` rows at its ends,
    and nowhere wider than within(z)."""
    def wide(z):
        v = max(0, (z0 + fore - z) / fore, (z - (z1 + 1 - aft)) / aft)
        w = half * (1 - v ** p) ** (1 / p) if v < 1 else -1
        return min(w, within(z)) if within else w
    return {(x, z) for x in range(W) for z in range(z0, z1 + 1) if abs(x + .5 - CX) <= wide(z + .5)}


def screen(ship, xs, y, z, gaps=(), arch=3, name=PANEL, post=POST):
    """A wall across the ship at row z, three high from y, with posts at its ends and beside its `gaps`, which are `arch` high."""
    xs = sorted(xs)
    for x in xs:
        for up in range(3):
            if x in gaps and up < arch:
                ship.remove(x, y + up, z)
            elif (x, y + up, z) not in ship.cells:
                ship.set(x, y + up, z, post if x in (xs[0], xs[-1]) or x not in gaps and (x - 1 in gaps or x + 1 in gaps) else name)


def bulkhead(ship, hull, z, floor, name=PANEL, gaps=(), post=POST):
    """A wall across the hull at row z on a floor, up to the next one, with doorways two high at `gaps`."""
    top = CABINS if floor == HOLD else MAIN
    for y in range(floor + 1, top):
        for x in sorted(x for x, zz in hull.level(y) if zz == z):
            if x in gaps and y < floor + 3:
                ship.remove(x, y, z)
            elif (x, y, z) not in ship.cells:
                ship.set(x, y, z, post if x not in gaps and (x - 1 in gaps or x + 1 in gaps) else name)


def banisters(ship, x0, x1, y, z, steps, name="birch_fence", sides=(0, 1)):
    """Posts and rail beside a flight that climbs north from row z between columns x0 and x1, rising with its steps."""
    for i in range(steps):
        for x in [(x0 - 1, x1 + 1)[k] for k in sides]:
            for up in (0, 1):
                if (i or up) and fits(ship, (x, y + i + up, z - i)):
                    ship.put(x, y + i + up, z - i, name)


def outer_rail(ship, cells, y, gaps=()):
    """A gilt railing at height y over each free (x, z) that has a deck under it, except the gaps."""
    for x, z in sorted(cells, key=lambda p: (p[1], p[0])):
        if (x, z) not in gaps and fits(ship, (x, y, z)) and (x, y - 1, z) in ship.cells:
            ship.put(x, y, z, RAIL)


def guard(ship, y, where):
    """A railing along every edge of the deck under height y, in the rows of `where`, that a step would lead over; it turns its corners."""
    def floored(x, z):
        return (x, y - 1, z) in ship.cells and _sturdy(ship.cells[x, y - 1, z])

    def safe(x, z):
        return (x, y, z) in ship.cells or (x, y + 1, z) in ship.cells or any((x, y - k, z) in ship.cells for k in range(1, 5))
    edge = [(x, z) for x in range(W) for z in where if floored(x, z) and fits(ship, (x, y, z), (x, y + 1, z))
            and not all(safe(x + dx, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
    for x, z in edge:
        ship.put(x, y, z, RAIL)
    # where the edge steps aside, a post in the corner joins the two lengths of rail
    railed = {(x, z) for x, yy, z in ship.cells if yy == y and ship.at(x, y, z) == "minecraft:" + RAIL}
    for x, z in sorted(railed, key=lambda p: (p[1], p[0])):
        for near in (x - 1, x + 1):
            corners = sorted(((near, z), (x, z + 1)), key=lambda p: abs(p[0] - MID))
            if (near, z + 1) in railed and not any((a, y, b) in ship.cells for a, b in corners):
                for a, b in [(a, b) for a, b in corners if floored(a, b) and fits(ship, (a, y, b))][:1]:
                    ship.put(a, y, b, RAIL)


def furnish(ship, y, z, facing, things):
    """Furniture along a wall at row z, by column; what has a front turns it to `facing`."""
    for x, name in things.items():
        plain = name in ("crafting_table", "smithing_table", "bookshelf")
        ship.put(x, y, z, name, **({} if plain else {"facing": facing}))


def rug(ship, cells, y, name="carpet"):
    """Carpet on each (x, z) that is free at height y and has a whole floor under it; `name` may be a paint."""
    lay(ship, {(x, z) for x, z in cells if (x, y - 1, z) in ship.cells and _sturdy(ship.cells[x, y - 1, z])}, y, name)


def shrub(ship, x, y, z):
    """A flowering azalea in a tub of moss."""
    ship.put(x, y, z, "moss_block")
    ship.put(x, y + 1, z, "flowering_azalea")


def table(ship, x, y, z, cloth="white_carpet"):
    """A small table: a cloth on a post."""
    ship.put(x, y, z, "dark_oak_fence")
    ship.put(x, y + 1, z, cloth)


def chairs(ship, cells, y, name="dark_oak_stairs"):
    """Chairs, (x, z, the side their back is on)."""
    for x, z, back in cells:
        ship.put(x, y, z, name, facing=back)


def hang(ship, x, y, z, drop=0, lamp="lamp"):
    """A lamp under the ceiling over (x, y, z), `drop` links of chain down from it."""
    for k in range(drop):
        ship.put(x, y - k, z, "chain")
    ship.put(x, y - drop, z, lamp, hanging="true")


def chandelier(ship, x, y0, y1, z):
    """A brass ring of four lamps on a chain, hanging from the cell over y1 down to y0."""
    for y in range(y0 + 1, y1 + 1):
        ship.put(x, y, z, "chain")
    ship.put(x, y0, z, "brass")
    for side in HORIZONTAL:
        d = DIRECTIONS[side]
        ship.put(x + d[0], y0, z + d[2], "dark_oak_fence")
        ship.put(x + d[0], y0 - 1, z + d[2], "lamp", hanging="true")


# ---- the hull and the decks ------------------------------------------------------------------------------------------------

def lay_hull(ship):
    """A long hull with a raked knife of a stem, a sheer that rises high to the bow and a step to the stern, and a counter that overhangs the
    jets."""
    hull = Hull(CX, 0, L,
                beam=curve((0, .5), (3, 1.4), (8, 3.6), (14, 6.6), (20, 9.2), (27, 11.4), (35, 12.5), (67, 12.5), (74, 11.8), (79, 10.2), (83, 7.8),
                           (85.5, 5), (87, 2.6)),
                keel=curve((0, 13.4), (1.5, 9.4), (4, 4.8), (7, 1.8), (11, .3), (13, 0), (69, 0), (72, 1), (74.5, 3.4), (78, 5.4), (83, 7.4),
                           (87, 9.6)),
                sheer=curve((0, 15.4), (8, 13.8), (18, 12.1), (28, 11.2), (38, 11.1), (66, 11.1), (72, 11.6), (87, 11.7)),
                section=curve((0, 2.2), (6, 2.9), (14, 3.4), (24, 3.6), (34, 3.7), (65, 3.7), (73, 2.8), (87, 2.2)))

    def planking(x, y, z):
        # the gold line stands under the bulwark's cap, and where the sheer steps it joins the next length of itself; the band runs between the
        # two rows of portholes; round the terrace the cap is half a block, so that one looks out over it
        tops = [math.floor(hull.sheer(row + .5) - .25) for row in (z - 1, z, z + 1) if 0 <= row < L]
        top = math.floor(hull.sheer(z + .5) - .25)
        return GILT if min(tops) - 1 <= y < top else "warped" if y < 3 else BAND if y == 5 else "chalk" if y >= top and z > 66 else PAINT
    hull.draw(ship, planking, ribs=0, upright=2.2)
    hull.floor(ship, CABINS, "birch_planks", lambda x, z: 14 < z < 59 or z > 69)
    hull.floor(ship, MAIN, "birch_planks", lambda x, z: z > 13)
    hull.floor(ship, FORE, "birch_planks", lambda x, z: z <= 13)
    # the gold line also runs down the stem, along the keel and up under the counter
    middle = {(y, z) for x, y, z in ship.cells if x == MID}
    for y, z in middle:
        if y < FORE + 3 and (not any((low, z) in middle for low in range(y)) or not any((y, fore) in middle for fore in range(z))):
            ship.set(MID, y, z, GILT, axis="z")
    # the portholes, in pairs on the cabin deck and singly along the hold, wherever the hull beside and above does not hide them
    side = {}
    for x, y, z in hull.body.skin:
        side[y, z] = min(x, side.get((y, z), W))

    def clear(y, z):
        x = side.get((y, z), W)
        return (ship.at(x, y, z) == "minecraft:" + PAINT and (x + 1, y, z) not in ship.cells and side.get((y + 1, z), 0) >= x
                and max(side.get((y, z - 1), W), side.get((y, z + 1), W)) <= x)
    for y, first, pair in ((CABINS + 2, 7, True), (HOLD + 3, 20, False)):
        for z0 in range(first, 82, 5):
            seen = [z for z in (z0, z0 + 1, z0 - 1, z0 + 2) if clear(y, z)]
            for z in seen[:2] if pair and seen[:2] == [z0, z0 + 1] else seen[:1]:
                for at in both(side[y, z]):
                    ship.set(at, y, z, "porthole")
    return hull


def shell(plan):
    """The outline of a plan, one cell thick: the cells with an empty one beside them."""
    return {(x, z) for x, z in plan if not {(x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)} <= plan}


def facade(ship, plan, y0, post="quartz_pillar", tall=2, front=3, glazed=0, skip=lambda x, z: False):
    """A house's wall round the outline of its plan, three high from y0: a sill, windows `tall` high between posts, and a head over them. The
    posts stand at its corners, every five rows along its sides, and every `front` columns from the middle across its ends; ahead of row
    `glazed` only every third row, so that its round fore end is nearly all glass."""
    edge = shell(plan)
    for x, z in sorted(edge, key=lambda p: (p[1], p[0])):
        if skip(x, z):
            continue
        along, across = len({(x, z - 1), (x, z + 1)} & edge), len({(x - 1, z), (x + 1, z)} & edge)
        if z < glazed:
            pier = z % 3 == 1 if across < 2 else abs(x - MID) == 2
        elif along < 2 and across < 2:
            pier = True
        else:
            pier = z % 5 == 0 if along == 2 else abs(x - MID) % front == front - 1
        for y in range(y0, y0 + 3):
            name = post if pier else "canopy" if y0 < y <= y0 + tall else PAINT
            if (x, y, z) not in ship.cells:
                ship.set(x, y, z, name)


def deck(ship, plan, y):
    """A deck: pale planks within a white edge."""
    lay(ship, edge_cells(plan), y, PAINT)
    lay(ship, plan, y, "birch_planks")


def prom_plan(within=None):
    """The plan of the promenade deck: round over the bow and square over the stern, where the outer stairs land on its corners."""
    return oval(12.4, 15, 67, 9, 3, within=within) | {(x, 67) for x in range(1, W - 1)}


def dome_plan(z0, inset=0):
    """The plan of a dome about the real row z0, or of the well under it, `inset` cells in from its edge."""
    wide = {.5: 4, 1.5: 3, 2.5: 2}
    return {(x, z) for x in range(W) for z in range(z0 - 3 + inset, z0 + 3 - inset) if abs(x - MID) <= wide[abs(z + .5 - z0)] - inset}


def dome(ship, z0):
    """A glass dome on a white drum, with a gilded crown."""
    y = SUN + 1
    lay(ship, edge_cells(dome_plan(z0)), y, PAINT)
    lay(ship, edge_cells(dome_plan(z0)), y + 1, "canopy")
    lay(ship, edge_cells(dome_plan(z0, 1)), y + 2, "canopy")
    lay(ship, dome_plan(z0, 2), y + 3, lambda x, y, z: GILT if abs(x - MID) < 2 else "oak_slab")


def decks(ship, hull):
    """Four decks of houses and promenades, each shorter and narrower than the one below it, and the wells through them."""
    beam = lambda gap: lambda z: hull.beam(z) - gap
    # the main deck: a house with an open colonnade all round it
    facade(ship, oval(8.5, 17, COURT + 7, 7, 1, within=beam(3.6)), MAIN + 1, skip=lambda x, z: z == COURT + 7)
    deck(ship, prom_plan(within=beam(-.1)), PROM)
    for z in range(20, 70, 5):
        x = min(x for (x, zz), y in hull.rim(z, z).items())
        for at in both(x):
            for y in range(MAIN + 1, PROM):
                if (at, y, z) not in ship.cells or ship.at(at, y, z).endswith("_slab"):
                    ship.set(at, y, z, "quartz_pillar")
    # the promenade deck: glazed all round; within it the front of the suites, and aft of them the pillars and the after wall of the house
    facade(ship, oval(7.5, 20, 63, 6, 1), PROM + 1, tall=1, skip=lambda x, z: 24 < z < 63 and z not in (40, 60))
    facade(ship, oval(10.4, 15, 63, 9, 1, within=beam(1.9)), PROM + 1, PAINT, glazed=24, skip=lambda x, z: z == 63 and x not in (2, 5, 19, 22))
    # the boat deck, wide enough beside the bridge to walk on to its wings: the bridge across its fore end, and a house behind it
    deck(ship, oval(10.5, 15, 66, 9, 4, within=beam(1.9)) | {(x, z) for x in both(3) for z in (22, 23)}, BOAT)
    deck(ship, plan_box(0, 24, 18, 21), BOAT)
    facade(ship, oval(7.5, 16, 23, 5, 1), BOAT + 1, front=4)
    facade(ship, oval(6.5, 23, 61, 1, 1), BOAT + 1, tall=1)
    deck(ship, oval(7.5, 16, 64, 6, 4), SUN)
    # the wells: under the fore dome for the stairs, under the aft one for the ballroom
    for y in (MAIN, PROM, BOAT):
        ship.clear((10, y, 33), (14, y, 37))
    ship.clear((8, PROM, 44), (16, PROM, 59))
    for x, z in dome_plan(DOMES[0], 1):
        ship.remove(x, SUN, z)
    for x, z in dome_plan(DOMES[1], 1):
        for y in (BOAT, SUN):
            ship.remove(x, y, z)
    for z in DOMES:
        dome(ship, z)


def funnels(ship):
    """Three oval funnels, raked aft by a block every three courses and smoothed with stairs at each step, with the line's star alight on both
    sides: hollow, and full of gas. Returns the hollow of each."""
    def oval_at(z0):
        return {(x, z0 + k) for k in range(-4, 5) for x in range(W) if abs(x - MID) <= {4: 1, 3: 2}.get(abs(k), 3)}

    def coat(i):
        """A course's whole block and its stairs."""
        if i > 8:
            return "polished_blackstone_bricks", "polished_blackstone_brick_stairs"
        return (PAINT, "smooth_quartz_stairs") if i in (6, 7) else ("teal" if i == 0 else BAND, "warped_stairs")
    rooms = []
    for middle in FUNNELS:
        room = set()
        for i in range(12):
            y, cz = SUN + 1 + i, middle + i // 3
            plan = oval_at(cz)
            inside = {(x, z) for x, z in plan if all(n in plan for n in ((x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)))}
            whole, step = coat(i)
            lay(ship, plan - inside, y, whole)
            if i < 10:
                room |= {(x, y, z) for x, z in inside}
            for x, z in oval_at(cz - 1) - plan if i and i % 3 == 0 else ():
                ship.set(x, y, z, step, facing="south", half="bottom")
            for x, z in oval_at(cz + 1) - plan if i % 3 == 2 else ():
                ship.set(x, y, z, step, facing="north", half="top")
        rooms.append(room)
        for x in both(9):
            for up in range(-2, 3):
                for along in range(abs(up) - 2, 3 - abs(up)):
                    ship.set(x, SUN + 4 + up, middle + 1 + along, "brass" if up or along else "shroomlight")
        for z in (middle + 2, middle + 6):
            for y in range(SUN + 11, SUN + 14):
                ship.put(MID, y, z, "smokestack")
    return rooms


# ---- below: the engine hall, the hold, the crew, and the passengers' cabin deck -------------------------------------------

def engine_hall(ship, hull):
    """The aether engine, eight high, between two galleries with a stair down from each, and its conduits aft along the floor to three jets
    under the counter and one in each side. The workshop stands under the fore gallery; along the ship's sides the galleries have the engine's dials,
    the engineers' lockers, and room for chests."""
    up = CABINS + 1
    bulkhead(ship, hull, ENGINES, HOLD, gaps=(MID,))
    drive(ship, "aether_engine_large", MID, 1, 61)
    store(ship, "aether", 15, 1, 60)
    duct(ship, "aether", [(8, 3, 68)] + [(x, 3, 69) for x in range(1, 24)] + [(x, 3, z) for x in (9, 12, 15) for z in range(70, 74)], replace=True)
    for x in (9, 12, 15):
        jet(ship, "aether", x, 3, 74, "south", replace=True)
        for z in range(75, L):
            ship.remove(x, 3, z)
    jet(ship, "aether", 0, 3, 69, "west", replace=True)
    jet(ship, "aether", 24, 3, 69, "east", replace=True)
    lay(ship, {(x, z) for x, z in hull.level(CABINS) if 59 <= z <= 69 and (x <= 3 or x >= 21)}, CABINS, "birch_planks")
    for x in (5, 18):
        flight(ship, x, 1, 63, "north", 5, "spruce_stairs", wide=2, under="soffit")
        banisters(ship, x, x + 1, 1, 63, 5, "dark_oak_fence")
    rails(ship, [(x, 58) for x in range(4, 21) if x not in (5, 6, 18, 19)] + [(x, 70) for x in range(4, 21)], up)
    rails(ship, [(x, z) for x in both(3) for z in range(59, 70)], up)
    for x, z in ((4, 57), (20, 57), (4, 66), (20, 66)):
        hang(ship, x, CABINS - 1 if z < 59 else MAIN - 1, z, 0 if z < 59 else 1)
    for x in both(7):
        hang(ship, x, MAIN - 1, 60, 1)
    for x in both(10):
        hang(ship, x, CABINS - 1, 70)
    # the workshop, under the fore gallery
    furnish(ship, 1, 55, "south", {5: "crafting_table", 6: "smithing_table", 7: "blast_furnace", 8: "furnace", 16: "stonecutter", 17: "grindstone",
                                   18: "anvil", 19: "barrel"})
    ship.put(8, 1, 60, "lectern", facing="north")
    for x in (8, 9, 10, 14, 15, 16):
        ship.put(x, up, 55, "dark_oak_stairs", facing="north")
    for x in both(1):
        for z in range(55, 71):
            ship.put(x, MAIN - 1, z, "conduit")
    # matting on the whole floor but for the cell before the engine's controls, which has to stay free
    rug(ship, {(x, z) for x in range(5, 20) for z in (59, 60)} - {(MID, 60)}, 1, "gray_carpet")
    rug(ship, {(x, z) for x, z in hull.level(1) if ENGINES < z < COUNTER} - {(MID, 60)}, 1, "light_gray_carpet")
    for x in both(3):
        for z in (56, 61, 66):
            ship.put(x, 2, z, "hull_lantern")
    # the galleries
    for x in both(1):
        for z in (60, 65):
            ship.put(x, up + 1, z, "panel", facing=outer(x)[1])
            ship.put(x, up, z, "barrel", facing="up")
    rug(ship, {(x, z) for x in both(2) for z in range(56, 71)} | {(x, 56) for x in range(3, 22)}, up, "gray_carpet")


def hold(ship, hull):
    """The hold: barrels in racks against the ship's sides, and matting between two rows of posts for the passengers' trunks; before it the chain
    locker, open up to the forecastle, with a ladder to the main deck."""
    bulkhead(ship, hull, HALL + 1, HOLD, "spruce_planks", post="stripped_spruce_wood", gaps=(MID,))
    door(ship, MID, 1, HALL + 1, "north", "spruce")
    for z, wide in ((20, 1), (21, 1), (25, 2), (26, 2)):
        for y in (1, 2):
            x0 = inner(hull, y, z)
            for k in range(z == 25 and y == 1, wide + (y == 1)):         # none in the corner that the others would wall in
                for x in both(x0 + k):
                    ship.put(x, y, z, "barrel", facing=outer(x)[1])
    for x in both(inner(hull, 1, 29)):
        ship.put(x, 1, 29, "chest", facing=outer(x)[1])
        ship.put(x - inward(x), 2, 29, "hull_lantern")
    for x in both(9):
        ship.put(x, 1, 14, "hay")
        ship.put(x, 1, 15, "barrel", facing="up")
    for z in (18, 23, 28):
        hang(ship, MID, CABINS - 1, z)
        for x in both(9):
            for y in range(1, CABINS):
                ship.set(x, y, z, "stripped_spruce_wood" if y in (1, CABINS - 1) else "spruce_fence")
    for x in range(10, 15):
        for z in range(18, 29):
            ship.put(x, 1, z, "brown_carpet")
    # the chain locker: the cables come down from the windlass and lie in heaps
    for x in both(11):
        for y in range(1, FORE):
            ship.put(x, y, 11, "chain")
        ship.put(x - inward(x), 1, 11, "chain", axis="x")
        for z in (10, 12):
            ship.put(x, 1, z, "chain", axis="z")
    hang(ship, MID, FORE - 1, 12, 2)
    for x in both(9):
        ship.put(x, 2, 12, "hull_lantern")
    for y in range(1, CABINS):
        ship.put(MID, y, 15, "stripped_spruce_wood")
    ladder(ship, MID, 1, MAIN, 14, "north")
    # a rail before its hatch, for those who come out of the smoking room and walk straight on
    for x in (11, 12, 13):
        ship.put(x, MAIN + 1, 15, RAIL)
    rug(ship, {(x, z) for x in (11, 12, 13) for z in range(12, 18)}, 1, "brown_carpet")


def mess(ship, hull):
    """The crew's mess round the foot of their stair: two long tables, a stove, a hatch through which the galley serves, and aft of the tables eight
    berths in two tiers with lockers between them."""
    bulkhead(ship, hull, 44, HOLD, "spruce_planks", post="stripped_spruce_wood", gaps=(MID,))
    door(ship, MID, 1, 44, "south", "spruce")
    flight(ship, 13, 1, 34, "south", 5, "spruce_stairs", wide=3, under="soffit")
    for x in (11, 12, 13):
        ship.put(x, 1, 36, "barrel", facing="south")
    for x in both(6):
        for z in range(33, 38):
            ship.put(x, 1, z, "spruce_slab", type="top")
            chairs(ship, [(x - 1, z, "west"), (x + 1, z, "east")], 1, "spruce_stairs")
        ship.put(x, 2, 34, "candle", candles=3, lit="true")
        ship.put(x, 2, 36, "cake" if x < MID else "flower_pot")
        hang(ship, x, CABINS - 1, 35)
        hang(ship, x + 3 * inward(x), CABINS - 1, 40)
    # the berths, a locker's width between two of them, and a lattice toward the gangway
    for x in both(4):
        locker, near, end = (x + inward(x) * k for k in (1, 2, 3))
        for berth in (x, near):
            for y in (1, 3):
                bunk(ship, berth, y, 42, "south", "red" if y == 1 else "cyan")
            for z in (42, 43):
                ship.put(berth, 2, z, "spruce_trapdoor", facing="north", half="top")
        for y in (1, 2):
            ship.put(locker, y, 43, "barrel", facing="north")
        hang(ship, locker, CABINS - 1, 43)
        for y in range(1, CABINS):
            for z in (42, 43):
                ship.put(end, y, z, "spruce_fence")
    # the hatch, its sill at the height of the counters on both sides of it, and a dresser across the gangway from it
    for x in (8, 9, 10):
        ship.remove(x, 2, 44)
        ship.put(x, 1, 43, "spruce_stairs", facing="north", half="top")
        ship.put(x, 3, 43, "spruce_trapdoor", facing="north", half="bottom")
    ship.put(10, 2, 44, "cake")
    for x, name in ((14, "barrel"), (15, "bookshelf"), (16, "barrel")):
        ship.put(x, 1, 43, name, **({"facing": "north"} if name == "barrel" else {}))
        ship.put(x, 3, 43, "spruce_trapdoor", facing="north", half="bottom")
    ship.put(14, 2, 43, "candle", candles=2, lit="true")
    ship.put(16, 2, 43, "flower_pot")
    # the stove
    furnish(ship, 1, 32, "south", {4: "barrel", 5: "smoker", 6: "barrel"})
    ship.put(6, 2, 32, "flower_pot")
    rug(ship, {(MID, z) for z in range(32, 44)}, 1, "red_carpet")
    rug(ship, {(x, z) for x, z in hull.level(1) if 31 < z < 44}, 1, "brown_carpet")


def galley(ship, hull):
    """The galley: a range of eight fires under a copper hood with room all round it, sinks and worktops along the port side, the cooks' table, the
    larder, and a stair up to the dining saloon."""
    door(ship, MID, 1, ENGINES, "south", "dark_oak")
    flight(ship, 19, 1, 51, "north", 5, "spruce_stairs", wide=2, under="soffit")
    for z in range(47, 51):
        ship.put(8, 1, z, "smoker" if z % 2 else "furnace", facing="west")
        ship.put(9, 1, z, "furnace" if z % 2 else "smoker", facing="east")
        ship.put(8, 3, z, "waxed_cut_copper_stairs", facing="east")
        ship.put(9, 3, z, "waxed_cut_copper_stairs", facing="west")
        for x in (8, 9) if z in (48, 49) else ():
            ship.put(x, 4, z, "waxed_cut_copper")
    ship.put(9, 2, 48, "flower_pot")
    ship.put(8, 2, 50, "flower_pot")
    # two sinks sunk between worktops under the portholes, and the worktop at the hatch
    furnish(ship, 1, 46, "east", {4: "barrel"})
    furnish(ship, 1, 52, "east", {4: "crafting_table"})
    for z in range(47, 52):
        if z % 2:
            ship.put(4, 1, z, "smooth_quartz_stairs", facing="west", half="top")
        else:
            ship.put(4, 1, z, "smooth_quartz_slab")
    for x in (8, 9, 10):
        ship.put(x, 1, 45, "smooth_quartz_stairs", facing="north", half="top")
    ship.put(4, 2, 47, "flower_pot")
    ship.put(4, 2, 51, "candle", candles=2, lit="true")
    # the cooks' table, and the larder
    for z in range(47, 51):
        ship.put(15, 1, z, "dark_oak_slab", type="top")
        ship.put(16, 1, z, "spruce_stairs", facing="east")
    ship.put(15, 2, 47, "cake")
    ship.put(15, 2, 49, "candle", candles=2, lit="true")
    for z in (45, 46):
        for y in (1, 2):
            for x in (19, 20):
                ship.put(x, y, z, "barrel", facing="west" if x == 19 else "up")
    ship.set(20, 1, 45, "spruce_planks")                                 # where the other barrels would wall one in
    furnish(ship, 1, 53, "north", {7: "barrel", 8: "crafting_table", 9: "barrel", 14: "bookshelf", 15: "barrel"})
    for x in (7, 8, 9, 14, 15):
        ship.put(x, 2, 53, "spruce_trapdoor", facing="north", half="top")
    ship.put(16, 1, 53, "composter")
    rug(ship, {(x, z) for x, z in hull.level(1) if 44 < z < ENGINES}, 1, lambda x, y, z: "white_carpet" if (x + z) % 2 else "black_carpet")
    for x, z in ((12, 47), (12, 51), (6, 48), (17, 46), (18, 52)):
        hang(ship, x, CABINS - 1, z)


def reception(ship, hull):
    """Where the passengers come aboard: a side port in each side, abaft it a pilot's ladder up to the promenade, a tiled floor, the purser's desk,
    and the foot of the grand staircase."""
    up = CABINS + 1
    bulkhead(ship, hull, HALL, CABINS, gaps=(MID,))
    bulkhead(ship, hull, SALON, CABINS, gaps=(11, 12, 13))
    lay(ship, {(x, z) for x, z in hull.level(CABINS) if HALL < z < SALON and not (11 <= x <= 13 and 35 <= z <= 38)}, CABINS,
        lambda x, y, z: "polished_blackstone" if x % 2 == 0 and z % 2 == 1 else PAINT, replace=True)
    for x in both(0):
        out, back = outer(x)
        sign = inward(x)
        ship.set(x, CABINS, 35, "ramp", facing=out)
        ladder(ship, x - sign, 0, MAIN + 1, 39, out)
        for y in (up, up + 1):
            ship.remove(x, y, 35)
        for z in (34, 36):
            for y in range(CABINS, MAIN):
                ship.set(x, y, z, GILT)
                ship.set(x + sign, y, z, PANEL if y > CABINS else PAINT)
        ship.set(x, up + 2, 35, GILT)
        ship.set(x + sign, up + 2, 35, PANEL)
        door(ship, x + sign, up, 35, back, "dark_oak")
        for z in (34, 36):
            hang(ship, x + 2 * sign, MAIN - 1, z)
    for x in list(range(2, 9)) + list(range(16, 23)):
        ship.put(x, up, 35, "red_carpet")
    for x in range(9, 16):
        for z in (33, 34):
            ship.put(x, up, z, "red_carpet")
    # the purser, to port, and a corner to wait in, to starboard
    for x in range(4, 8):
        ship.put(x, up, 33, "dark_oak_slab", type="top")
        ship.put(x, up, 31, "bookshelf")
    ship.put(3, up, 33, "barrel", facing="up")
    ship.put(4, up + 1, 31, "bookshelf")
    ship.put(7, up + 1, 31, "bookshelf")
    ship.put(5, up + 1, 33, "candle", candles=2, lit="true")
    ship.put(7, up + 1, 33, "lamp")
    for z in (32, 33):
        ship.put(21, up, z, "seat", facing="west")
    ship.put(18, up, 31, "seat", facing="south")
    ship.put(19, up, 31, "seat", facing="south")
    table(ship, 19, up, 33)
    for x in both(3):
        shrub(ship, x, up, 38)
        for z in (37, 39):
            ship.put(x, up, z, "seat", facing=outer(x)[1])
    for x in both(8):
        for z in (32, 39):
            hang(ship, x, MAIN - 1, z)
    # luggage waiting behind the stairs
    for x in (5, 6, 18, 19):
        ship.put(x, up, 40, "barrel", facing="north")
    ship.put(18, up + 1, 40, "barrel", facing="up")
    rug(ship, {(x, z) for x in range(8, 17) for z in (39, 40)}, up, "red_carpet")


def grand_staircase(ship):
    """The grand staircase, three decks high round an open well under the fore dome: one broad flight up from the reception to the main deck,
    then a pair along the sides from deck to deck, a chandelier between them, and beneath it all the crew's stair."""
    ship.clear((11, CABINS, 35), (13, CABINS, 37))
    for i in range(4):
        for x in range(10, 15):
            ship.set(x, CABINS + 1 + i, 35 + i, "smooth_quartz_stairs" if x in (10, 14) else "mangrove_stairs", facing="south", half="bottom")
        for y in range(CABINS + 1, CABINS + 1 + i):
            for x in both(10):
                ship.set(x, y, 35 + i, PANEL)
    for x in both(9):
        ship.put(x, CABINS + 1, 35, POST)
        ship.put(x, CABINS + 2, 35, "lamp")
    for floor in (MAIN, PROM):
        for x, side in ((7, 9), (16, 15)):
            flight(ship, x, floor + 1, 38, "north", 4, "mangrove_stairs", wide=2)
            for i in range(4):
                for y in (floor + i, floor + 1 + i):
                    ship.set(side, y, 38 - i, "smooth_quartz")
                if i < 2:
                    ship.set(side, floor + 2 + i, 38 - i, "dark_oak_fence")
    for floor in (MAIN, PROM, BOAT):
        ring = [(x, z) for x in both(9) for z in range(32, 39)] + [(x, 32) for x in range(10, 15)]
        if floor > MAIN:
            ring += [(x, 38) for x in range(10, 15)]
        rails(ship, ring, floor + 1, "dark_oak_fence")
        for x in both(6):
            if floor == PROM:
                ship.put(x, floor + 2, 38, "dark_oak_fence")
        if floor > MAIN:
            rails(ship, [(x, z) for x in both(6) for z in (36, 37, 38)], floor + 1, "dark_oak_fence")
        if floor == BOAT:
            rails(ship, [(x, 39) for x in (7, 8, 16, 17)], floor + 1, "dark_oak_fence")
        # shrubs in the corners, seats along the windows, and a red carpet all round
        for x in both(5 if floor < BOAT else 7):
            for z in (HALL + 1, SALON - 1):
                if fits(ship, (x, floor + 1, z), (x, floor + 2, z)):
                    shrub(ship, x, floor + 1, z)
            for z in (35, 36, 37):
                if floor < BOAT and fits(ship, (x, floor + 1, z)):
                    ship.put(x, floor + 1, z, "seat", facing=outer(x)[1])
        for x in range(6, 19):
            for z in range(HALL + 1, SALON):
                if (z in (HALL + 1, SALON - 1) or x in both(6)) and fits(ship, (x, floor + 1, z)):
                    ship.put(x, floor + 1, z, "red_carpet")
    chandelier(ship, MID, PROM + 2, SUN + 3, 35)


def staterooms(ship, hull):
    """Six staterooms, three on each side of a corridor, each with a bed, a desk under the portholes, a wardrobe and a lamp; the four longer ones
    have an armchair and a bookshelf as well. The corridor ends at a side table under the ship's colors."""
    up = CABINS + 1
    bulkhead(ship, hull, 15, CABINS)
    for z in (20, 25):
        bulkhead(ship, hull, z, CABINS, "birch_planks", gaps=(11, 12, 13), post="birch_planks")
        for x in (11, 12, 13):
            ship.remove(x, up + 2, z)
    for x in both(10):
        for z in range(16, HALL):
            for y in range(up, MAIN):
                if (x, y, z) not in ship.cells or z in (20, 25):
                    ship.set(x, y, z, POST if z in (17, 19, 20, 22, 24, 25, 27, 29) and y < MAIN - 1 else PANEL)
        for z in (18, 23, 28):
            door(ship, x, up, z, outer(x)[0], "dark_oak", hinge="left" if x < MID else "right")
    ship.put(MID, up, 16, "dark_oak_slab", type="top")
    ship.put(MID, up + 1, 16, "candle", candles=3, lit="true")
    ship.put(MID, up + 2, 16, "cyan_wall_banner", facing="south")
    for z in range(17, HALL):
        ship.put(MID, up, z, "red_carpet")
        if z in (18, 23, 28):
            for x in both(11):
                ship.put(x, up, z, "red_carpet")
    for z in (18, 22, 27):
        hang(ship, MID, MAIN - 1, z)
    for z0, colour in ((16, "white"), (21, "cyan"), (26, "red")):
        for x in both(0):
            sign = inward(x)
            a = inner(hull, up, z0, z0 + 1)
            at = lambda k: x + sign * k
            bunk(ship, at(a), up, z0 + 1, "north", colour)
            if z0 == 26:
                bunk(ship, at(a + 3), up, z0 + 1, "north", colour)
                ship.put(at(a + 1), up, z0, "barrel", facing="up")
                ship.put(at(a + 1), up + 1, z0, "lamp")
            b = inner(hull, up, z0 + 3)
            ship.put(at(b), up, z0 + 3, "barrel", facing="up")
            ship.put(at(b + 1), up, z0 + 3, "dark_oak_slab", type="top")
            ship.put(at(b + 1), up + 1, z0 + 3, "candle", candles=2, lit="true")
            ship.put(at(b + 1), up, z0 + 2, "birch_stairs", facing="north")
            hang(ship, at(min(8, a + 2)), MAIN - 1, z0 + 1)
            for y in (up, up + 1):
                ship.put(at(9), y, z0, "barrel", facing="south")
            if z0 > 16:
                ship.put(at(8), up, z0 + 3, "seat", facing="north")
                ship.put(at(9), up, z0 + 3, "bookshelf")
                ship.put(at(9), up + 1, z0 + 3, "flower_pot")
            for k in range(a + 1, 10):
                for z in (z0 + 1, z0 + 2):
                    if fits(ship, (at(k), up, z)):
                        ship.put(at(k), up, z, "carpet")


def dining_saloon(ship, hull):
    """The dining saloon, the whole width of the ship: red chairs round tables under white cloths, the captain's table, and behind it the sideboard
    and a window through which the engine is seen at work."""
    up = CABINS + 1
    bulkhead(ship, hull, ENGINES, CABINS, gaps=(5, 19))
    for x in range(8, 17):
        ship.set(x, up + 1, ENGINES, "canopy")
    for x in both(5):
        door(ship, x, up, ENGINES, "south", "dark_oak", hinge="left" if x < MID else "right")
    for z in range(42, 50):
        for x in (11, 12, 13):
            ship.put(x, up, z, "red_carpet")
    for x, z in ((3, 43), (7, 43), (17, 43), (21, 43), (3, 47), (7, 47), (16, 47), (3, 51), (7, 51)):
        table(ship, x, up, z)
        chairs(ship, [(x - 1, z, "west"), (x + 1, z, "east")] + ([(x, z - 1, "north"), (x, z + 1, "south")] if x in (7, 16, 17) else []), up,
               "mangrove_stairs")
    # the captain's table, and the sideboard with room to walk between them
    for x in range(10, 15):
        ship.put(x, up, 50, "dark_oak_slab", type="top")
        ship.put(x, up, 51, "mangrove_stairs", facing="south")
        ship.put(x, up, 53, "dark_oak_slab", type="top")
    ship.put(MID, up + 1, 50, "cake")
    for x in both(10):
        ship.put(x, up + 1, 50, "candle", candles=3, lit="true")
        ship.put(x, up + 1, 53, "flower_pot")
    # round the head of the stair from the galley
    rails(ship, [(x, 51) for x in (18, 19, 20, 21)] + [(x, z) for x in (18, 21) for z in range(48, 51)], up, "dark_oak_fence")
    for x in both(7):
        for z in (44, 48, 52):
            hang(ship, x, MAIN - 1, z)
    for x in both(1):
        for z in (42, 53):
            shrub(ship, x, up, z)
        for z in (45, 50):
            ship.put(x, up + 2, z, "red_wall_banner", facing=outer(x)[1])
    rug(ship, {(x, z) for x in range(2, 23) for z in range(43, 53)}, up)


def engineers_cabin(ship, hull):
    """The engineers' cabin under the counter, reached along the galleries of the engine hall: their table before a window seat that looks out over
    the jets, two berths a side, and the engine's dials once more on the wall."""
    up = CABINS + 1
    bulkhead(ship, hull, COUNTER, CABINS, gaps=(3, 21))
    # the stern windows, on both sides of the gilded keel, and the cushions on the ledge before them
    for y in (up + 1, up + 2):
        for x, yy, z in sorted(hull.body.skin):
            if yy == y and z > 80 and 0 < abs(x - MID) < 3:
                ship.set(x, y, z, "canopy")
    rug(ship, {(x, z) for x, z in hull.level(up + 1) if z > 77 and abs(x - MID) < 5}, up + 1, "red_carpet")
    for x in both(3):
        door(ship, x, up, COUNTER, "south", "dark_oak", hinge="left" if x < MID else "right")
    for x in both(4):
        locker, near, lamp = (x + inward(x) * k for k in (1, 2, 4))
        for berth in (x, near):
            bunk(ship, berth, up, 73, "south", "red")
        ship.put(locker, up, 74, "barrel", facing="up")
        ship.put(locker, up + 1, 74, "lamp")
        hang(ship, lamp, MAIN - 1, 74)
    furnish(ship, up, 72, "south", {8: "barrel", 9: "bookshelf", 15: "crafting_table", 16: "barrel"})
    ship.put(8, up + 1, 72, "flower_pot")
    for x in (10, 12, 14):
        ship.put(x, up + 1, 72, "panel", facing="south")
    for x in (11, 12, 13):
        ship.put(x, up, 75, "dark_oak_slab", type="top")
    for x in (11, 13):
        ship.put(x, up, 74, "seat", facing="south")
        ship.put(x, up, 76, "seat", facing="north")
    ship.put(MID, up + 1, 75, "candle", candles=3, lit="true")
    hang(ship, MID, MAIN - 1, 77)
    rug(ship, {(x, z) for x, z in hull.level(up) if z > COUNTER}, up)


# ---- the houses ------------------------------------------------------------------------------------------------------------

def library(ship):
    """The smoking room behind the round front of the house, with a hearth and armchairs, and the library between it and the stair hall."""
    up = MAIN + 1
    screen(ship, range(5, 20), up, 24, gaps=(11, 12, 13))
    screen(ship, range(5, 20), up, HALL, gaps=(11, 12, 13))
    door(ship, MID, up, 17, "south", "dark_oak")
    for z in range(18, HALL):
        ship.put(MID, up, z, "red_carpet")
    for x in both(5):
        for k in range(5):
            for y in range(up, up + 3 if k != 2 else up + 1):
                ship.put(x + (k if x < MID else -k), y, 29, "bookshelf")
        ship.put(x + (2 if x < MID else -2), up + 1, 29, "lamp")
    for x in both(7):
        for z in (26, 27):
            ship.put(x, up, z, "dark_oak_slab", type="top")
            ship.put(x - 1, up, z, "seat", facing="east")
            ship.put(x + 1, up, z, "seat", facing="west")
        ship.put(x, up + 1, 26, "candle", candles=3, lit="true")
        hang(ship, x, PROM - 1, 27)
    ship.put(10, up, 25, "lectern", facing="south")
    ship.put(14, up, 25, "cartography_table")
    # the smoking room: a hearth to port, a cabinet to starboard
    for x in (7, 9):
        for y in (up, up + 1, up + 2):
            ship.put(x, y, 23, "bricks")
    ship.put(8, up + 2, 23, "bricks")
    ship.put(8, up, 23, "shroomlight")
    ship.put(8, up + 1, 23, "iron_bars")
    furnish(ship, up, 23, "north", {15: "barrel", 16: "bookshelf", 17: "barrel"})
    ship.put(16, up + 1, 23, "brewing_stand")
    for x in both(8):
        table(ship, x, up, 20, "red_carpet")
        ship.put(x, up, 21, "seat", facing="north")
        ship.put(x + inward(x), up, 20, "seat", facing=outer(x)[0])
        hang(ship, x, PROM - 1, 21)
    for x in both(7):
        ship.put(x, up, 22, "seat", facing=outer(x)[1])
    rug(ship, {(x, z) for k in range(6, 11) for x in both(k) for z in (25, 26, 27, 28)}, up)
    rug(ship, {(x, z) for k in range(7, 11) for x in both(k) for z in (19, 20, 21, 22)}, up, "green_carpet")


def ballroom(ship):
    """The ballroom, two decks high under the aft dome: a star in the floor, a stage before red curtains, seats along both sides, and the
    gallery round it on the promenade deck."""
    up = MAIN + 1
    screen(ship, range(5, 20), up, SALON, gaps=(11, 12, 13))
    screen(ship, range(5, 20), up, COURT, gaps=(6, 18), arch=2)
    screen(ship, range(8, 17), PROM + 1, COURT)
    ship.clear((8, PROM, COURT), (16, PROM, COURT))
    lay(ship, plan_box(8, 16, COURT, COURT), PROM, PANEL)

    def star(x, z):
        a, b = abs(x - MID), abs(z - 50)
        if a == 4 or b == 6:
            return "stripped_dark_oak_wood"
        if a + b <= 1 or min(a, b) == 0 and max(a, b) <= 5:
            return "brass"
        if a == b or a + b <= 2:
            return "warped_planks"
        return "smooth_quartz"
    lay(ship, plan_box(8, 16, 44, 56), MAIN, lambda x, y, z: star(x, z), replace=True)
    for x in range(5, 20):
        for z in range(42, 60):
            if (x < 8 or x > 16 or z < 44) and fits(ship, (x, up, z)):
                if x in (5, 19) and z % 5 and 42 <= z < 56:
                    ship.put(x, up, z, "seat", facing=outer(x)[1])
                elif x in (5, 19) and z % 5 == 0:
                    table(ship, x, up, z)
                elif x not in (5, 19):
                    ship.put(x, up, z, "red_carpet")
    for x in both(7):
        for z in (45, 50, 55):
            for y in (up, up + 1, up + 2, PROM + 1, PROM + 2, PROM + 3):
                ship.set(x, y, z, "quartz_pillar")
        for z in (47, 53):
            ship.put(x, PROM - 1, z, "lamp", hanging="true")
    # the stage
    for x in range(8, 17):
        for z in (57, 58, 59):
            ship.put(x, up, z, PANEL if z > 57 else POST)
        for y in range(up + 1, BOAT):
            if x in (8, 9, 15, 16):
                ship.put(x, y, 59, "red_wool")
    ship.put(MID, up + 1, 58, "jukebox")
    ship.put(10, up + 1, 58, "note_block", instrument="bass", note=0, powered="false")
    ship.put(14, up + 1, 58, "note_block", instrument="bass", note=0, powered="false")
    for x in both(8):
        ship.put(x, up + 1, 57, "lamp")
    for x in both(10):
        ship.put(x, up, 56, "dark_oak_stairs", facing="south")
    # the gallery
    rails(ship, [(x, z) for x in both(7) for z in range(43, 60)] + [(x, 43) for x in range(8, 17)], PROM + 1, "dark_oak_fence")
    for x in both(6):
        for z in (44, 47, 48, 52, 53, 56):
            ship.put(x, PROM + 1, z, "seat", facing=outer(x)[1])
    chandelier(ship, MID, BOAT - 1, SUN + 3, 50)
    for z in (45, 55):
        hang(ship, 10, BOAT - 1, z, 1)
        hang(ship, 14, BOAT - 1, z, 1)


def palm(ship, x, y, z):
    """A palm three high in a clay tub."""
    ship.put(x, y, z, "terracotta")
    ship.put(x, y + 1, z, "jungle_fence")
    for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
        if fits(ship, (x + dx, y + 2, z + dz)):
            ship.put(x + dx, y + 2, z + dz, "jungle_leaves")


def winter_garden(ship):
    """The palm court with its bar, open to the winter garden: a vault of canopy glass between white ribs, beds along both sides, and a cherry
    tree in blossom in the middle."""
    up = MAIN + 1

    def vault(x, y, z):
        u, v = abs(x - CX) / 8.5, max(0, z - 72.5) / 8.5
        k = u ** 2.4 + v ** 2.4
        return z >= 68 and k < 1 and y <= 12.4 + 4.4 * (1 - k) ** .5
    def glazing(x, y, z):
        """White at the sill, the eaves and the ribs, which run down the round end too; glass between them."""
        return PAINT if y in (up, up + 3) or z in (68, 71, 74, 77) or z > 77 and x in (8, 12, 16) else "glass"
    house = form(ship, vault, (4, up, 68), (20, 17, 81), glazing, about=CX, smooth=False)
    room = house.room
    for x, y, z in list(ship.cells):
        if z == 68 and up <= y and (x, y, 69) in room:
            if y < PROM:
                ship.remove(x, y, z)
            else:
                ship.set(x, y, z, "canopy")
    # posts in the corners of the beds, and on those of the middle one a lamp
    for x, z in [(x, z) for x in both(10) for z in (71, 76)] + [(x, 75) for x in both(7)] + [(x, 76) for x in both(8)]:
        ship.put(x, up, z, "stripped_birch_wood")
        if x in both(10):
            ship.put(x, up + 1, z, "hull_lantern")
    beds = set()
    for z in range(69, 78):
        side = sorted(x for x, y, zz in room if (y, zz) == (up, z))[:2]
        beds |= {(at, z) for x in side for at in both(x)}
    garden(ship, beds, up, rim="birch_trapdoor")
    island = plan_box(10, 14, 71, 76, 1)
    moss = {(x, z) for x in (11, 12, 13) for z in (72, 73, 74, 75)}
    garden(ship, island - moss, up, rim="birch_trapdoor")
    garden(ship, moss - {(MID, 73)}, up, soil="moss_block", blooms=[
        (11, 72, "pink_tulip"), (12, 72, "azure_bluet"), (13, 72, "oxeye_daisy"), (11, 73, "cornflower"), (13, 73, "allium"), (11, 74, "allium"),
        (12, 74, "oxeye_daisy"), (13, 74, "cornflower"), (11, 75, "oxeye_daisy"), (12, 75, "azure_bluet"), (13, 75, "pink_tulip")])
    for y in range(up, up + 5):
        ship.set(MID, y, 73, "packed_mud")
    for dx in range(-3, 4):
        for dz in range(-2, 3):
            for y in (up + 4, up + 5):
                at = (MID + dx, y, 73 + dz)
                if abs(dx) + abs(dz) <= (3 if y == up + 4 else 2) and at in room and fits(ship, at):
                    ship.put(*at, "cherry_leaves")
    door(ship, MID, up, 80, "south", "birch")
    for x in both(8):
        for z in (72, 76):
            top = max(y for a, y, b in room if (a, b) == (x, z))
            ship.put(x, top, z, "lamp", hanging="true")
    ship.put(8, up, 69, "composter")
    ship.put(16, up, 69, "barrel", facing="up")
    for x in both(9):
        ship.put(x, up, 78, "birch_stairs", facing="south")
    # the palm court
    for x in range(9, 16):
        ship.put(x, up, 63, "dark_oak_slab", type="top")
    furnish(ship, up, 61, "south", {x: "barrel" if x % 2 else "bookshelf" for x in range(9, 16)})
    # a shelf on the wall behind it
    for x in range(10, 15):
        ship.put(x, up + 1, 61, "dark_oak_trapdoor", facing="south", half="top")
    ship.put(MID, up + 2, 61, "lamp")
    for x in both(11):
        ship.put(x, up + 2, 61, "candle", candles=2, lit="true")
    for x in both(10):
        ship.put(x, up + 2, 61, "flower_pot")
    ship.put(10, up + 1, 63, "candle", candles=3, lit="true")
    ship.put(14, up + 1, 63, "brewing_stand")
    for x in (10, 12, 14):
        ship.put(x, up, 64, "birch_fence")
        ship.put(x, up + 1, 64, "red_carpet")
    for x in both(6):
        table(ship, x, up, 65)
        chairs(ship, [(x, 64, "north"), (x, 66, "south")], up, "birch_stairs")
        hang(ship, x, PROM - 1, 63)
        hang(ship, x + 3 * inward(x), PROM - 1, 65)
    for x in both(10):
        table(ship, x, up, 66)
        chairs(ship, [(x - 1, 66, "west"), (x + 1, 66, "east")], up, "birch_stairs")
    for x in both(8):
        for z in (61, 67):
            palm(ship, x, up, z)
    rug(ship, {(x, z) for x in range(8, 17) for z in (65, 66, 67)}, up)


def suites(ship):
    """Two suites at the fore end of the promenade deck, each with a double bed under the windows, a sofa, a desk, and a free wall for chests, and
    before them the veranda they share, in the round of the glazing over the bow."""
    up = PROM + 1
    screen(ship, range(3, 22), up, HALL, gaps=(9, 15), arch=2)
    for z in range(21, HALL):
        for y in range(up, up + 3):
            if (MID, y, z) not in ship.cells:
                ship.set(MID, y, z, PANEL)
    for x in both(9):
        side, back = outer(x)
        sign = inward(x)
        at = lambda k: 12 - sign * k
        door(ship, x, up, HALL, "north", "dark_oak", hinge="left" if x < MID else "right")
        for z in (26, 27):
            bunk(ship, at(7), up, z, side, "red")
        for z in (25, 28):
            ship.put(at(8), up, z, "barrel", facing="up")
            ship.put(at(8), up + 1, z, "lamp")
        # the desk
        ship.put(at(1), up, 27, "dark_oak_slab", type="top")
        ship.put(at(1), up, 26, "bookshelf")
        ship.put(at(1), up, 28, "bookshelf")
        ship.put(at(1), up + 1, 27, "candle", candles=3, lit="true")
        ship.put(at(2), up, 27, "seat", facing=back)
        # the sofa, its table and an armchair
        for k in (2, 3, 4):
            ship.put(at(k), up, 22, "mangrove_stairs", facing="north")
        table(ship, at(3), up, 24)
        ship.put(at(5), up, 24, "seat", facing=back)
        # a shelf over the free wall
        for k in (5, 6):
            ship.put(at(k), up + 1, 29, "dark_oak_trapdoor", facing="north", half="top")
        ship.put(at(5), up + 2, 29, "candle", candles=2, lit="true")
        ship.put(at(6), up + 2, 29, "flower_pot")
        rug(ship, {(at(k), z) for k in range(2, 7) for z in range(23, 29)}, up)
        hang(ship, at(4), BOAT - 1, 25)
        door(ship, at(1), up, 20, "north", "dark_oak", hinge="right" if x < MID else "left")
        for k in (2, 3):
            ship.put(at(k), up, 17, "seat", facing="north")
        shrub(ship, at(6), up, 21)
        hang(ship, at(3), BOAT - 1, 18)
    table(ship, MID, up, 17, "red_carpet")
    rug(ship, {(x, z) for x in range(8, 17) for z in (18, 19)}, up, "red_carpet")


def bridge_deck(ship):
    """The bridge, forward and right across the ship, with a wing on each side that ends in a glazed cab under a teal roof; behind it the captain's
    cabin and the chart room."""
    up = BOAT + 1
    for x in range(10, 15):
        ship.put(x, up, 18, PANEL)
    bridge(ship, MID, up, 19, telegraph=1, panel=(11, up, 19), chart=(8, up, 20))
    ship.put(10, up, 19, "panel", facing="south")
    ship.put(14, up, 19, "panel", facing="south")
    ship.put(16, up, 20, "lectern", facing="south")
    for x in both(10):
        ship.put(x, up, 22, "seat", facing="north")
    # the flag lockers in the fore corners, and the log books behind
    for x in both(7):
        ship.put(x, up, 18, "barrel", facing="south")
        ship.put(x, up + 1, 18, "hull_lantern")
        ship.put(x, up, 22, "bookshelf")
        ship.put(x + inward(x), up, 22, "barrel", facing="north")
        ship.put(x, up + 1, 22, "flower_pot")
    rug(ship, {(x, z) for x in range(9, 16) for z in (20, 21, 22)}, up)
    door(ship, MID, up, 23, "south", "dark_oak")
    for x in both(5):
        door(ship, x, up, 20, outer(x)[1], "dark_oak", hinge="left" if x < MID else "right")
    for x in both(8):
        hang(ship, x, SUN - 1, 20)
    for x in both(0):
        sign = inward(x)
        for k, z in [(0, 18), (0, 19), (0, 20), (0, 21), (1, 18), (2, 18), (3, 18), (4, 18), (1, 21), (2, 21)]:
            ship.put(x + sign * k, up, z, "white" if k == 0 or z == 18 else PAINT)
            if k < 3 and (k, z) != (0, 18):
                ship.put(x + sign * k, up + 1, z, "canopy")
        for k in range(3):
            for z in range(18, 22):
                ship.put(x + sign * k, up + 2, z, "warped_slab")
        ship.put(x + sign * 3, up + 1, 18, "searchlight", facing="north")
        ship.put(x, up + 1, 18, "red_light" if x < MID else "green_light")
    # the captain to port, the charts to starboard
    screen(ship, range(7, 18), up, HALL, gaps=(11, 12, 13))
    for x in both(10):
        for z in range(24, HALL):
            for y in range(up, up + 3):
                if (x, y, z) not in ship.cells:
                    ship.set(x, y, z, POST if z in (25, 27) and y < up + 2 else PANEL)
        door(ship, x, up, 26, outer(x)[0], "dark_oak", hinge="left" if x < MID else "right")
        hang(ship, x - 2 * inward(x), SUN - 1, 27)
    for z in range(24, HALL):
        ship.put(MID, up, z, "red_carpet")
    hang(ship, MID, SUN - 1, 27)
    bunk(ship, 7, up, 28, "south", "cyan")
    ship.put(9, up, 29, "chest", facing="north")
    ship.put(8, up, 29, "barrel", facing="up")
    ship.put(7, up, 25, "dark_oak_slab", type="top")
    ship.put(7, up, 26, "dark_oak_slab", type="top")
    ship.put(8, up, 25, "seat", facing="west")
    ship.put(7, up + 1, 26, "candle", candles=2, lit="true")
    rug(ship, {(x, z) for x in (7, 8, 9) for z in range(24, 29)}, up, "red_carpet")
    ship.put(17, up, 29, "bookshelf")
    ship.put(16, up, 29, "bookshelf")
    ship.put(17, up + 1, 29, "bookshelf")
    ship.put(17, up, 25, "cartography_table")
    ship.put(16, up, 27, "chart_table", facing="west")
    ship.put(17, up, 28, "barrel", facing="west")
    rug(ship, {(x, z) for x in (15, 16, 17) for z in range(24, 30)}, up)


def cafe(ship):
    """The cafe on the boat deck, round the well of the ballroom, with a counter at its aft end."""
    up = BOAT + 1
    screen(ship, range(7, 18), up, SALON, gaps=(11, 12, 13))
    well = dome_plan(DOMES[1], 1)
    rails(ship, {(x + dx, z + dz) for x, z in well for dx in (-1, 0, 1) for dz in (-1, 0, 1)} - well, up, "dark_oak_fence")
    for x in both(7):
        for z in (43, 46, 54, 57):
            table(ship, x, up, z)
            # one chair only where the way round the well is narrow
            chairs(ship, [(x, z - 1, "north")] + [(x, z + 1, "south")] * (z != 46), up, "birch_stairs")
        for z in (45, 55):
            hang(ship, x + 3 * inward(x), SUN - 1, z)
    # doors to the boats, from the head of the grand staircase and from the cafe
    for x in both(6):
        for z in (33, 50):
            door(ship, x, up, z, outer(x)[1], "dark_oak", hinge="left" if x < MID else "right")
    for x in both(10):
        table(ship, x, up, 44)
        chairs(ship, [(x - 1, 44, "west"), (x + 1, 44, "east")], up, "birch_stairs")
    for x in both(9):
        for z in (46, 54):
            shrub(ship, x, up, z)
    rug(ship, {(MID, z) for z in range(42, 47)}, up, "red_carpet")
    rug(ship, {(x, z) for x in range(8, 17) for z in range(43, 58)}, up)
    for x in range(9, 16):
        if x != MID:
            ship.put(x, up, 58, "dark_oak_slab", type="top")
    furnish(ship, up, 60, "north", {8: "barrel", 9: "smoker", 10: "barrel", 14: "barrel", 15: "bookshelf", 16: "barrel"})
    ship.put(10, up + 1, 58, "cake")
    ship.put(14, up + 1, 58, "candle", candles=3, lit="true")
    door(ship, MID, up, 61, "south", "dark_oak")
    hang(ship, MID, SUN - 1, 62)


# ---- on deck ---------------------------------------------------------------------------------------------------------------

def stairs_aft(ship):
    """Stairs in pairs over the stern, from the main deck up to the sun deck."""
    for x in (2, 21):
        flight(ship, x, MAIN + 1, 71, "north", 4, "birch_stairs", wide=2, under="soffit")
        flight(ship, x, PROM + 1, 66, "north", 4, "birch_stairs", wide=2, under="soffit")
        for y, z in ((MAIN + 1, 71), (PROM + 1, 66)):
            banisters(ship, x, x + 1, y + 1, z - 1, 3, RAIL)
        for side in (x - 1, x + 2):                                      # the handrails of the upper flight stand on the promenade deck
            for y in (PROM + 1, PROM + 2):
                ship.put(side, y, 65, RAIL)
    for x in (6, 17):
        flight(ship, x, BOAT + 1, 64, "north", 4, "birch_stairs", wide=2, under="soffit")
        banisters(ship, x, x + 1, BOAT + 2, 63, 3, RAIL)


def promenades(ship, hull):
    """The open walk round the main deck and the glazed one above it: lamps between the pillars, benches, and tables by the windows."""
    # doors to the open walk, from the stair hall and from the ballroom
    for x in both(4):
        for z in (33, 52):
            door(ship, x, MAIN + 1, z, outer(x)[1], "dark_oak", hinge="left" if x < MID else "right")
    for z in range(22, 66, 5):
        for x in both(max(2, inner(hull, MAIN + 1, z))):
            if fits(ship, (x, PROM - 1, z)):
                ship.put(x, PROM - 1, z, "lamp", hanging="true")
        if 25 < z < 63:
            for x in both(3):
                if fits(ship, (x, BOAT - 1, z)):
                    ship.put(x, BOAT - 1, z, "lamp", hanging="true")
    for z in (27, 28, 47, 48, 57, 58):
        for x in both(3):
            ship.put(x, MAIN + 1, z, "birch_stairs", facing=outer(x)[1])
    for z in (46, 51, 56):
        for x in both(3):
            table(ship, x, PROM + 1, z)
            chairs(ship, [(x, z - 1, "north"), (x, z + 1, "south")], PROM + 1, "birch_stairs")
    rug(ship, {(x, z) for x in both(4) for z in range(HALL + 1, 63)} | {(x, z) for x in both(5) for z in range(SALON + 1, 63)}, PROM + 1)
    outer_rail(ship, [(x, 63) for x in (0, 1, 23, 24)], PROM + 1)


def lifeboats(ship):
    """Four boats a side under teal covers with a ridge down the middle, slung over the edge of the boat deck between their davits."""
    up = BOAT + 1
    for first in range(24, 52, 9):
        last = first + 6
        for x0 in both(0):
            out, back = outer(x0)
            keel, inboard, davit = (x0 + inward(x0) * k for k in (1, 2, 3))
            for z in range(first, last + 1):
                turn = "south" if z < first + 2 else "north" if z > last - 2 else None
                if first < z < last:
                    ship.put(keel, up, z, BOAT_WOOD)
                    ship.put(x0, up, z, BOAT_STEP, facing=turn or back, half="top")
                    ship.put(inboard, up, z, BOAT_STEP, facing=turn or out, half="top")
                    ship.put(keel, up + 1, z, "warped_slab")
                    ship.put(x0, up + 1, z, "carpet")
                    ship.put(inboard, up + 1, z, "carpet")
                else:
                    ship.put(keel, up, z, BOAT_STEP, facing=turn, half="top")
            for z in (first, last):
                for y in range(up, up + 3):
                    ship.put(davit, y, z, RAIL)
                for x in (inboard, keel):
                    ship.put(x, up + 2, z, RAIL)
                ship.put(keel, up + 1, z, "chain")


def foredeck(ship, hull):
    """The forecastle with the clamp, the windlass, the hatch and the ship's bell, and steps down to the main deck."""
    up = FORE + 1
    ship.put(MID, up, 5, "clamp")
    for x in range(8, 17):
        if (x, MAIN + 1, 13) not in ship.cells:
            ship.put(x, MAIN + 1, 13, PAINT)
    for x in (8, 15):
        flight(ship, x, MAIN + 1, 14, "north", 2, "birch_stairs", wide=2, under="soffit")
    ship.put(MID, min(y for x, y, z in ship.cells if (x, z) == (MID, 0)) - 1, 0, "figurehead")
    outer_rail(ship, [(x, 13) for x in (10, 11, 13, 14)], up)
    for y, name in ((up, GILT), (up + 1, GILT), (up + 2, "oak_slab")):
        ship.put(MID, y, 13, name)
    ship.put(MID, up + 1, 12, "bell", facing="north")
    for x in both(11):
        ship.put(x, up, 7, "grindstone", facing="north")
        ship.put(x, up, 6, "chain", axis="z")
        for z in (9, 10, 11):
            ship.put(x, up, z, "dark_oak_trapdoor", facing=outer(x)[0], half="bottom")
    for z in (9, 10, 11):
        ship.put(MID, up, z, "dark_oak_trapdoor", facing="north", half="bottom")
    for x in both(inner(hull, up, 11) + 1):
        ship.put(x, up, 11, "quartz_pillar")
        ship.put(x, up + 1, 11, "smooth_quartz_stairs", facing="south", half="top")
    top = max(y for x, y, z in ship.cells if (x, z) == (MID, 1))
    for y in range(top + 1, top + 3):
        ship.set(MID, y, 1, RAIL)
    ship.put(MID, top + 3, 1, "flag")


def terrace(ship):
    """The round terrace over the stern: the aft clamp, benches and the flagstaff, and shrubs beside the door of the winter garden."""
    up = MAIN + 1
    for x in both(10):
        shrub(ship, x, up, 81)
    ship.put(MID, up, 83, "clamp")
    ship.put(MID, 8, 85, "nameplate")
    for x in both(8):
        ship.put(x, up, 83, "birch_stairs", facing="south")
        ship.put(x + inward(x), up, 83, "birch_stairs", facing="south")
    for y in range(up, up + 5):
        ship.set(MID, y, 85, RAIL)
    ship.put(MID, up + 5, 85, "flag")


def bulwark_lamps(ship, hull):
    """Lamps in pairs along the bulwark, at the bow and round the stern, each on a whole block."""
    rim = hull.rim()
    for z in (4, 8, 12, 74, 78, 82):
        x = min(a for a, b in rim if b == z)
        y = max(b for a, b, c in ship.cells if (a, c) == (x, z) and b < rim[(x, z)] + 2)
        for at in both(x):
            ship.set(at, y, z, PAINT)
            ship.put(at, y + 1, z, "lantern")


def sun_deck(ship):
    """The sun deck round the funnels: long chairs over the bridge, ventilators in pairs where the round of a funnel leaves a corner, and lamps at
    the funnels' feet; and seats in the lee of the promenade deck's house, over the stern, with a lamp over each row."""
    up = SUN + 1
    for x in (8, 10, 14, 16):
        ship.put(x, up, 20, "birch_stairs", facing="south")
        ship.put(x, up, 19, "birch_slab")
    for x in both(9):
        table(ship, x, up, 20)
    for column, z in ((7, 24), (8, 31), (8, 38), (8, 46), (8, 53), (8, 62)):
        for x in both(column):
            ship.put(x, up, z, "quartz_pillar")
            ship.put(x, up + 1, z, "smooth_quartz_stairs", facing="south", half="top")
    for middle in FUNNELS:
        for x in both(8):
            for z in (middle - 2, middle + 2):
                ship.put(x, up, z, "hull_lantern")
    for x in (8, 9, 10, 14, 15, 16):
        ship.put(x, PROM + 1, 64, "birch_stairs", facing="north")
    for x in both(9):
        hang(ship, x, BOAT - 1, 64)


def railings(ship):
    """The rails of the three upper decks, open where the outer stairs come up."""
    for y, plan, first, columns, rows in ((SUN, oval(7.5, 16, 64, 6, 4), 16, (6, 7, 17, 18), range(59, 66)),
                                          (BOAT, oval(10.5, 15, 66, 9, 4), 22, (2, 3, 21, 22), range(62, 68)),
                                          (PROM, prom_plan(), 64, (2, 3, 4, 20, 21, 22), (66, 67))):
        outer_rail(ship, [(x, z) for x, z in edge_cells(plan) if z >= first], y + 1, gaps=[(x, z) for x in columns for z in rows])
    for y, rows in ((SUN, range(16, 66)), (BOAT, range(15, 68)), (PROM, range(64, 69))):
        guard(ship, y + 1, rows)


def rigging(ship):
    """Two masts, the fore one on the roof of the bridge, clear of the pilot's view, the main one abaft the houses: stout at the foot and slender
    above, each with cross-trees, a yard and its lamps, and between their brass heads the stay with its string of lamps."""
    for z, foot, stout in ((18, SUN + 1, SUN + 7), (67, PROM + 1, SUN + 5)):
        for y in range(foot, H):
            ship.set(MID, y, z, GILT if y < stout else "brass" if y == H - 2 else RAIL)
        for x in (10, 11, 13, 14):
            ship.put(x, H - 5, z, RAIL)
            ship.put(x, stout, z, RAIL)
        for x in both(10):
            ship.put(x, H - 6, z, "lamp", hanging="true")
            for y in range(foot, stout):
                if fits(ship, (x, y, z)):
                    ship.put(x, y, z, "chain")
    for z in range(19, 67):
        if (z - 18) % 7 == 0:
            ship.put(MID, H - 2, z, "hull_lantern")
        else:
            ship.put(MID, H - 2, z, "chain", axis="z")
    ship.put(MID, H, 18, "white_light")
    ship.put(MID, H, 67, "flag")
