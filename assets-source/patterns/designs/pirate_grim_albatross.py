"""The Grim Albatross: the skeleton of a giant albatross that still flies, with a black pirate ship hung in its ribs like a heart.

The hooked skull is the captain's cabin, with a lit searchlight in each eye socket. Behind it a passage runs through the rings of the neck; the
bridge lies on top of the neck and looks out over the crown. From there two stairs go down to the battery, open to the wind between the ribs, with
three guns to a side. Aft of it is the mess, vaulted by the bone of the hips, with a gallery of windows at the stern under the tail. Below the
battery are the berths, and below those the hold, with the plunder and a cage for prisoners in the bow; the engine room lies aft of the bulkhead.
The gas is in the low bag under the backbone and in the black bags behind the arms of the wings; outside those the canvas is one torn sheet spread
on three fingers of bone. The steam twin differs in the engine room alone.
"""
from shipkit import *

W, H, L = 57, 25, 57
CX, MID = 28.5, 28                               # the ship's middle, and its middle column
HOLD, BERTH, GUN, BRIDGE = 4, 8, 12, 18          # the floors
RIBS = (23, 27, 31, 35, 39, 43)                  # the rows of the ribs where they pass the gun deck
GUNS = (25, 29, 33)                              # the rows of the guns, each between two ribs
BULKHEAD, MESS, STERN = 32, 35, 47               # the engine room's fore wall, the mess's fore wall, and the transom
VENTS = (36, 42)                                 # the rows of the two hollow vertebrae the smoke rises through
CELLS = 98                                       # the lift cells, in both ships

BACK = curve((24, 22), (32, 22.3), (38, 21.8), (44, 20.4), (50, 18.7))     # the height of the backbone
FAMILIES.update({f"bone_{a}": (f"bone_block[axis={a}]", "smooth_quartz_stairs", "smooth_quartz_slab") for a in "xyz"})    # bone, by its grain


def build(steam=False):
    id, twin_of = steam_variant("pirate_grim_albatross", steam)
    ship = Ship(id, "cruiser", (W, H, L), unlock="npc", steam_twin_of=twin_of)
    hull = lay_hull(ship)
    skull(ship)
    neck(ship)
    ribs(ship, hull)
    spine(ship)
    breastbone(ship, hull)
    mess_walls(ship, hull)
    bag = gasbag(ship)
    arms = wings(ship)
    tail(ship)
    pelvis(ship)
    legs(ship)
    battery(ship)
    stern(ship, hull)
    engine_room(ship, hull, steam)
    stairs(ship)
    vents(ship)
    bridge_deck(ship)
    cabin_in_the_skull(ship)
    gun_deck(ship, hull)
    mess(ship)
    berths(ship)
    prison(ship, hull)
    plunder(ship)
    workshop(ship, steam)
    cobwebs(ship)
    lanterns(ship)
    flags(ship)
    scraps(ship)
    lift(ship, bag.room, arms.room)
    marrow(ship)
    grain(ship)
    light(ship)
    return finish(ship)


def both(u):
    """The columns `u` out from the middle, to port and to starboard."""
    return {MID - u, MID + u}


def pair(ship, u, y, z, name, **props):
    """A block `u` out from the middle to port, and its reflection to starboard."""
    ship.set(MID - u, y, z, name, **props)
    if u:
        ship.set(MID + u, y, z, name, **{k: {"east": "west", "west": "east"}.get(v, v) for k, v in props.items()})


def canvas(x, y, z):
    """Black canvas, mended here and there with gray."""
    return "gray_wool" if (abs(x - MID) // 2 * 73856093 ^ z // 3 * 83492791) % 100 < 20 else "black_wool"


def bone(ship, name, *points, replace=True, smooth=True):
    """A bone through `points`, each (out from the middle, y, z, radius), on both sides of the ship."""
    def inside(x, y, z):
        u = abs(x - CX)
        for (u0, y0, z0, r0), (u1, y1, z1, r1) in zip(points, points[1:]):
            d = (u1 - u0, y1 - y0, z1 - z0)
            t = min(1, max(0, ((u - u0) * d[0] + (y - y0) * d[1] + (z - z0) * d[2]) / max(1e-6, sum(k * k for k in d))))
            r = r0 + (r1 - r0) * t
            if (u - u0 - t * d[0]) ** 2 + (y - y0 - t * d[1]) ** 2 + (z - z0 - t * d[2]) ** 2 <= r * r:
                return True
        return False
    r = max(p[3] for p in points)
    far = min(W - 1, math.ceil(CX + max(p[0] for p in points) + r))
    form(ship, inside, (max(0, W - 1 - far), *(max(0, math.floor(min(p[i] for p in points) - r)) for i in (1, 2))),
         (far, *(min((W, H, L)[i] - 1, math.ceil(max(p[i] for p in points) + r)) for i in (1, 2))),
         name, about=CX, hollow=False, replace=replace, smooth=smooth)


def touching(cells):
    """The cells in their order, with the ones between them that make each touch the next face to face."""
    out = [cells[0]]
    for cell in cells[1:]:
        at = list(out[-1])
        for i in (1, 0, 2):
            while at[i] != cell[i]:
                at[i] += 1 if cell[i] > at[i] else -1
                out.append(tuple(at))
    return out


def grain(ship):
    """Turns every block of bone so that none of its ring-marked ends shows on top or at a side; where one must, as at a joint, it is smooth
    quartz instead."""
    def shown(p):
        block = ship.cells[p][0] if p in ship.cells else "air"
        return block == "air" or block.endswith(("_slab", "_stairs", "_pane", "_fence", "_bars", "lantern", "carpet", "chain", "banner", "light"))
    for (x, y, z), (block, props, trim) in list(ship.cells.items()):
        if block == "minecraft:bone_block":
            rings = {"x": shown((x - 1, y, z)) + shown((x + 1, y, z)), "y": shown((x, y + 1, z)) + .4 * shown((x, y - 1, z)),
                     "z": shown((x, y, z - 1)) + shown((x, y, z + 1))}
            best = min("xyz", key=lambda a: (rings[a], a != props.get("axis", "y")))
            if rings[best] < 1:
                ship.set(x, y, z, "bone_block", axis=best)
            else:
                ship.set(x, y, z, "smooth_quartz")


def scraps(ship):
    """Takes away the scraps of canvas and bone that hang on nothing."""
    held, queue = {(MID, GUN, 30)}, [(MID, GUN, 30)]
    for x, y, z in queue:
        for n in ((x + 1, y, z), (x - 1, y, z), (x, y + 1, z), (x, y - 1, z), (x, y, z + 1), (x, y, z - 1)):
            if n in ship.cells and n not in held:
                held.add(n)
                queue.append(n)
    for p in [p for p, cell in ship.cells.items() if p not in held and any(k in cell[0] for k in ("wool", "bone", "quartz"))]:
        ship.remove(*p)


def marrow(ship):
    """Takes out the hearts of the thick walls and bones, shut in on all six sides where nobody can see them; never two cells one over the
    other, nor one that something else hangs on alone."""
    thick = ("bone_block", "smooth_quartz", "_wool", "_tiles", "_bricks", "_plating")
    whole = {p for p, cell in ship.cells.items() if cell[0].endswith((*thick, "_planks", "_log", "_plate", "_concrete"))}
    near = lambda p: [(p[0] + i, p[1] + j, p[2] + k) for i, j, k in DIRECTIONS.values()]
    taken = set()
    for p in sorted(whole):
        x, y, z = p
        if ship.at(*p).endswith(thick) and all(n in whole for n in near(p)) and not {(x, y - 1, z), (x, y + 1, z)} & taken \
                and all(sum(m in ship.cells for m in near(n)) > 1 for n in near(p) if n in ship.cells):
            ship.remove(*p)
            taken.add(p)


def lay_hull(ship):
    """The black hull: tiled below, a belt of armor over that, plating up to the gun deck, and its three floors."""
    hull = Hull(CX, 18, 48, beam=curve((18, 2.2), (20, 5), (23, 7.6), (27, 8.5), (40, 8.5), (44, 7.6), (48, 5.4)),
                keel=curve((18, 9), (20, 6.2), (22.5, 4.2), (26, 3), (42, 3), (45, 4.6), (48, 7.2)),
                sheer=13, section=curve((18, 1.6), (24, 2.6), (32, 3.2), (44, 3.2), (48, 2.6)))

    def plates(x, y, z):
        return "deepslate_tiles" if y < 6 else "armour" if y < 8 else "black"
    hull.draw(ship, plates, ribs=0)
    # The hold's floor has no boards under the bulkhead, but for the one in its doorway.
    hull.floor(ship, HOLD, "dark_oak_planks", lambda x, z: 20 < z < 45 and (z != BULKHEAD or x == MID))
    hull.floor(ship, BERTH, "dark_oak_planks", lambda x, z: z < BULKHEAD)
    hull.floor(ship, GUN, "dark_oak_planks")
    for (x, y, z), cell in list(ship.cells.items()):
        if y in (BERTH, GUN) and z in RIBS and cell[0] == "minecraft:dark_oak_planks":
            ship.set(x, y, z, "stripped_dark_oak_log", axis="x")
    hull.bulkhead(ship, BULKHEAD, HOLD + 1, GUN - 1, "polished_blackstone_bricks")
    return hull


def skull(ship):
    """The skull: a hooked bill, a round crown with the captain's cabin in it, and an eye socket on each side."""
    wide = curve((0, .5), (1, 1.3), (2, 1.6), (6, 1.7), (8.5, 2.4), (10, 3.2), (11.5, 4.3), (13, 5.4), (14.5, 5.8), (16.5, 5.4), (18.5, 4.2))
    crown = curve((0, 13.6), (1.2, 15), (2.8, 15.4), (5.5, 15.2), (8, 16), (9.5, 17), (11, 17.7), (13, 18.2), (16, 18.2), (18.5, 17.6))
    palate = curve((0, 12.4), (1, 11), (2.1, 12.9), (3, 13.9), (8, 13.8), (9.5, 12.4), (11, 11.5), (13, 11.2), (16, 11.4), (18.5, 12))

    def head(x, y, z):
        if not 0 <= z <= 18:
            return False
        w, t, b = wide(z), crown(z), palate(z)
        m, h = (t + b) / 2, (t - b) / 2
        p = 2.7 if z > 8 else 3.4
        return (abs(x - CX) / w) ** p + (abs(y - m) / h) ** p <= 1

    dome = form(ship, head, (22, 8, 0), (34, 19, 17), "smooth_quartz", about=CX)

    def jaw(x, y, z):
        return 2.6 <= z <= 13 and abs(x - CX) <= 1.5 + max(0, z - 7) * .5 and 11 + max(0, 4.5 - z) * .4 <= y <= 12.9
    form(ship, jaw, (22, 8, 2), (34, 13, 13), "bone_z", about=CX, hollow=False)
    for y, z in ((13, 1), (12, 1), (11, 1), (10, 1), (10, 2)):
        ship.set(MID, y, z, "smooth_quartz")
    ship.set(MID, 9, 2, "smooth_quartz_slab", type="top")
    for z in (6, 7):
        pair(ship, 1, 14, z, "black_concrete")
    lay(ship, dome.level(GUN), GUN, "dark_oak_planks")
    # The sockets: round black pits that look out and ahead, a small cold light deep in each, and the searchlight before it.
    for z, u0, y0, y1 in ((9, 3, 14, 15), (10, 3, 14, 15), (11, 3, 13, 16), (12, 4, 13, 16), (13, 4, 13, 16), (14, 5, 14, 15)):
        for y in range(y0, y1 + 1):
            for u in range(u0, 8):
                for x in both(u):
                    ship.remove(x, y, z)
        for y in range(13, 17) if z == 14 else range(y0, y1 + 1):
            pair(ship, u0 - 1, y, z, "sea_lantern" if (y, z) == (15, 12) else "black_concrete")
    for z, y in ((10, 13), (11, 12), (12, 12), (13, 12), (14, 13), (14, 16), (13, 17), (12, 17), (11, 17)):
        for u in range(3, 6):
            if (MID - u, y, z) in ship.cells and (MID - u - 1, y, z) not in ship.cells:
                pair(ship, u, y, z, "smooth_quartz")
    pair(ship, 2, 16, 10, "smooth_quartz")          # the brow over the fore corner of each socket
    pair(ship, 2, 14, 11, "tinted_glass")
    pair(ship, 3, 13, 11, "black_concrete")
    pair(ship, 4, 13, 11, "black_concrete")
    pair(ship, 4, 14, 11, "searchlight", facing="north", lit="true")
    # The grooves of a seabird's crown: one down the middle, and one curving over each eye.
    for u, z in [(0, z) for z in range(10, 17)] + [(2, 10), (2, 11), (3, 12), (3, 13), (3, 14), (2, 15), (2, 16)]:
        y = max(k for k in range(H) if (MID - u, k, z) in ship.cells)
        pair(ship, u, y, z, "smooth_quartz_slab", type="bottom")


def neck(ship):
    """The neck: rings of bone round the way into the skull, skulls on its walls and a black banner on each side of the captain's door, and the bend
    that carries the spine down to them."""
    for z in range(18, 24):
        ring = z in (18, 21)
        for y in range(GUN + 1, BRIDGE):
            pair(ship, 3, y, z, "bone_block" if ring else "black_wool")
            if ring:
                pair(ship, 4, y, z, "bone_block")
        for x in range(MID - 2, MID + 3):
            if ring:
                ship.set(x, BRIDGE - 1, z, "bone_block", axis="x")
            if (x, GUN, z) not in ship.cells:
                ship.put(x, GUN, z, "dark_oak_planks")
    for y in range(BRIDGE + 1, 23):
        ship.set(MID, y, 24, "bone_block")
    for z in (19, 22):
        pair(ship, 2, GUN + 3, z, "skeleton_wall_skull", facing="east", powered="false")
    pair(ship, 2, GUN + 3, 18, "black_wall_banner", facing="south")


def spine(ship):
    """The backbone along the top of the bag, with a thorn swept aft on every other vertebra."""
    for z in range(24, 48):
        y = round(BACK(z + .5))
        ship.set(MID, y, z, "bone_block", axis="z")
        if (MID, y, z - 1) not in ship.cells:
            ship.set(MID, y + 1, z, "bone_block", axis="z")
        if z in (27, 31, 35, 39):
            pair(ship, 1, y, z, "bone_block", axis="x")
            ship.set(MID, y + 1, z, "smooth_quartz_stairs", facing="south")
            ship.set(MID, y + 1, z + 1, "bone_block")
            ship.set(MID, y + 2, z + 1, "smooth_quartz_stairs", facing="south")


def ribs(ship, hull):
    """Six pairs of ribs, leaning aft as they go down: free of the hull above the gun deck, hugging it below."""
    lean = lambda y: -2 if y >= 20 else -1 if y >= 16 else 0 if y >= 11 else 1 if y >= 8 else 2 if y >= 5 else 3
    solid = hull.body.skin
    for z0 in RIBS:
        wide = MID - hull.side(GUN, z0) + 1
        top = round(BACK(z0 + lean(22) + .5))

        def out(y):
            if y >= GUN:
                return round(wide * max(0, 1 - ((y - GUN + .5) / (top - GUN + 1.2)) ** 2.6) ** (1 / 2.2))
            z = min(z0 + lean(y), 47)
            return MID - hull.side(y, z) + 1 if any((yy, zz) == (y, z) for _, yy, zz in solid) else 1
        y1 = 16 if z0 == RIBS[-1] else top          # the last one springs from the hips
        before, zb = out(y1) if y1 < top else 1, z0 + lean(y1)
        for y in range(y1, 2 if z0 == RIBS[-1] else 1, -1):
            u, z = out(y), min(z0 + lean(y), 47)
            lo, hi = sorted((before, u))
            for k in range(lo, hi + 1):
                pair(ship, k, y, z, "bone_block", axis="x" if hi > lo else "y")
            if HOLD < y < GUN and (MID - u + 1, y, z) in solid:
                pair(ship, u - 1, y, z, "bone_block")
            if z != zb:                             # a step aft, eased on both sides
                pair(ship, before, y, zb, "smooth_quartz_stairs", facing="south", half="top")
                if (MID - before, y + 1, z) not in ship.cells:
                    pair(ship, before, y + 1, z, "smooth_quartz_stairs", facing="north")
            before, zb = u, z


def breastbone(ship, hull):
    """The breastbone, a keel under the hull, deepest at the fore end, that runs on up the bow to the skull; and the wishbone from the shoulders
    down to it."""
    under = curve((18, 7), (20, 4), (22, 1), (24, 0), (30, 0), (38, 1), (46, 3.4))
    for z in range(19, 47):
        for y in range(round(under(z)), 12):
            if (MID, y, z) in ship.cells:
                break
            ship.set(MID, y, z, "bone_block", axis="z")
    for y in range(6, GUN):
        ship.set(MID, y, min(z for x, yy, z in hull.body.skin if (x, yy) == (MID, y)) - 1, "bone_block")
    before = None
    for y in range(17, 2, -1):
        u = round(8 * max(0, (y - 3) / 14) ** .8)
        z = max(17, next((z for z in range(18, 30) if hull.half(min(y, 12) + .5, z + .5) >= u - .5), 24) - 1)
        cells = [(u, y, z)]
        if before:
            a, b = before
            cells += [(k, y, b) for k in range(min(a, u), max(a, u) + 1)] + [(u, y, c) for c in range(min(b, z), max(b, z) + 1)]
        for k, yy, zz in cells:
            for x in both(k):
                if (x, yy, zz) not in ship.cells:
                    ship.set(x, yy, zz, "bone_block")
        before = u, z


def mess_walls(ship, hull):
    """The mess at the stern of the gun deck: black walls between the ribs, with windows, and a ceiling of tiles on both sides of the bag."""
    plan = {(x, z) for x, y, z in hull.body.skin | hull.body.room if y == GUN and MESS <= z <= STERN}
    edge = edge_cells(plan)
    for x, z in sorted(edge):
        u = abs(x - MID)
        for y in range(GUN + 1, GUN + 4):
            window = y > GUN + 1 and (z in (36, 37, 38, 40, 41, 42, 44, 45) and u > 5 or z == STERN and u in (0, 1, 3))
            ship.set(x, y, z, "glass_pane" if window else "polished_blackstone_bricks" if z == MESS else "bone_block" if z in RIBS else "black")
    lay(ship, plan, GUN + 4, "deepslate_tiles")
    for x in both(4):
        door(ship, x, GUN + 1, MESS, "south", "dark_oak")


def stern(ship, hull):
    """The stern: a gallery of windows in a frame of bone, the name under it, a lantern at each corner, and portholes along the sides."""
    for y in range(GUN + 1, GUN + 4):
        for u in range(0, 6):
            pair(ship, u, y, STERN, "bone_block" if u in (2, 5) else "glass_pane" if y > GUN + 1 else "black")
    for u in range(0, 6):
        pair(ship, u, GUN, STERN + 1, "smooth_quartz_stairs", facing="north", half="top")
    for u in range(0, 7):
        pair(ship, u, GUN + 4, STERN + 1, "smooth_quartz_stairs", facing="north")
    # The last rib closes round the transom; a band of brass across it, and round each quarter, for the jets.
    rim = [(MID - hull.side(y, STERN), y, STERN + 1) for y in range(GUN, 3, -1) if any((yy, zz) == (y, STERN) for _, yy, zz in hull.body.skin)]
    for u, y, z in touching([(6, GUN + 4, STERN + 1), (6, GUN + 1, STERN + 1)] + rim + [(0, rim[-1][1], STERN + 1)]):
        pair(ship, u, y, z, "bone_block")
    for u in range(0, 5):
        for y in (BERTH, BERTH + 1, BERTH + 2):
            pair(ship, u, y, STERN, "brass" if y == BERTH + 1 else "polished_blackstone_bricks")
    for z in (STERN - 1, STERN):
        pair(ship, MID - hull.side(BERTH + 1, z), BERTH + 1, z, "brass")
    ship.set(MID, GUN - 1, STERN + 1, "nameplate", facing="south")
    for u in (2, 5):
        pair(ship, u, GUN + 1, STERN + 1, "soul_lantern")
    hull.ports(ship, BERTH + 2, (25, 29, 33, 37, 41))


def gasbag(ship):
    """The low bag under the backbone, from the battery to the hips; its belly is the ceiling of the mess."""
    def inside(x, y, z):
        t = (z - 28) / 19.5
        if not 0 <= t <= 1:
            return False
        s = abs(t - .4) / (.4 if t < .4 else .6)
        k = max(0, 1 - s ** 2.6) ** .5
        return k > .1 and (abs(x - CX) / (5.5 * k)) ** 2.4 + (abs(y - BACK(z) + 2.4) / (2.6 * k)) ** 2.4 <= 1
    bag = form(ship, inside, (22, GUN + 5, 28), (34, 22, 40), canvas, about=CX)
    for x, y, z in bag.skin:
        if y == GUN + 5 and z > MESS and ship.at(x, y - 1, z) == "minecraft:deepslate_tiles":
            ship.remove(x, y - 1, z)
    tatter(ship, bag, 9, above=19)
    return bag


# The wings, by the distance out from the middle: the row of the leading edge, the height of the upper face, and the fingers that spread the
# canvas, each from its foot on the arm to its end at the hem.
LEAD = curve((5, 25), (12.5, 23.4), (19, 20), (22.5, 21.8), (26, 27.5), (28.5, 34))
RISE = curve((5, 21.4), (12, 22.8), (19, 23.8), (22.5, 22.2), (25.5, 19.8), (28.5, 17))
FINGERS = (((12.4, 24), (13.4, 34.6)), ((18.6, 21), (20.4, 36.4)), ((20, 21), (25, 37.4)))
CUSPS = ((5, 34), (13.5, 34.8), (20.5, 36.6), (25.2, 37.6), (29, 37))      # where the hem hangs from: the root, the fingers' ends and the tip
THIN = 16                                           # from here out the wing is a single layer of canvas
BATTENS = (8, 13)                                   # how far out the battens under the bag run
RENTS = {17: 28, 23: 32, 26: 31}                    # the long rents in it: how far out, and the row each begins at


def hem(u):
    """The torn hem of the canvas: it hangs in between the fingers, with a rent here and there."""
    (a, za), (b, zb) = next(pair for pair in zip(CUSPS, CUSPS[1:]) if u <= pair[1][0])
    t = min(1, max(0, (u - a) / (b - a)))
    return za + (zb - za) * t - .36 * (b - a) * math.sin(math.pi * t) ** .7 - (0, .8, 0, 1.4, .3, 0, 1)[int(u) % 7]


def wings(ship):
    """The wings: one long arm of bone, the gas in a thick black bag slung behind and under it, and three fingers spreading a torn sheet of
    canvas out to the tip, with rags hanging from its hem."""
    def inside(x, y, z):
        u = abs(x - CX)
        if not 5.5 <= u <= THIN + .5 or not LEAD(u) - .4 <= z <= hem(u):
            return False
        t = (z - LEAD(u) + .4) / (hem(u) - LEAD(u) + .4)
        top = RISE(u) - 1.2 * t - .6 * max(0, 1 - t / .12)
        deep = curve((5, 4.8), (12, 4.4), (THIN + .5, 3))(u)
        return top - deep * min(1, .55 + t * 3) * (1 - .72 * t ** 1.4) <= y <= top
    body = form(ship, inside, (MID - THIN, 15, 18), (MID + THIN, 24, 38), canvas, about=CX)

    def upper(u, z):
        """The height of the canvas."""
        if u > THIN:
            return math.floor(RISE(u + .5) - 1.01)
        return max((y for y in range(12, H) if (MID - u, y, z) in body.skin), default=math.floor(RISE(u) - 1.01))
    for u in range(THIN + 1, 29):
        for z in range(18, 40):
            if LEAD(u) <= z + .5 <= hem(u + .5) and z < RENTS.get(u, L):
                pair(ship, u, upper(u, z), z, canvas(MID + u, 0, z))
                if upper(u - 1, z) > upper(u, z) and (MID - u + 1, upper(u - 1, z), z) in ship.cells:
                    for y in range(upper(u, z), upper(u - 1, z)):
                        pair(ship, u - 1, y, z, canvas(MID + u, 0, z))
    for (u0, z0), (u1, z1) in FINGERS:
        rows = [z for z in range(18, L) if z0 <= z + .5 <= z1]
        line = [(round(u0 + (u1 - u0) * (z + .5 - z0) / (z1 - z0)), z) for z in rows]
        for u, y, z in touching([(u, upper(u, z), z) for u, z in line]):
            pair(ship, u, y, z, "bone_z")
    for u in BATTENS:                               # two battens of bone hold the bag up from below
        for z in range(18, L):
            low = min((y for y in range(12, H) if (MID - u, y, z) in body.skin), default=None)
            if low:
                pair(ship, u, low, z, "bone_z")
    # The arm: the upper arm, the forearm, the wrist and the long finger to the tip, thick at the joints.
    bone(ship, "smooth_quartz", (6, 21, 25, 1.3), (12.5, 22.6, 24, 1.1), (19, 23.8, 20.6, 1.1), smooth=False)
    bone(ship, "smooth_quartz", (19, 23.8, 20.6, 1.1), (22.5, 22, 22, .95), (26, 19.2, 28, .8), (28, 17, 34, .75), smooth=False)
    for u, y, z, r in ((12.5, 22.5, 24, 1.6), (19, 23.5, 20.8, 1.6)):
        bone(ship, "smooth_quartz", (u, y, z, r), (u, y, z + .01, r), smooth=False)
    # Rags hanging from the hem.
    for u in range(8, 29):
        z = max((z for z in range(18, 40) if (ship.at(MID - u, upper(u, z), z) or "").endswith("_wool")), default=None)
        drop = (0, 2, 1, 0, 3, 1, 0, 2, 0, 1, 3)[u % 11]
        low = min((y for y in range(12, H) if z and (MID - u, y, z) in ship.cells), default=0)
        for y in range(low - 1, max(14, low - 1 - drop), -1):
            pair(ship, u, y, z, canvas(MID + u, 0, z))
    body.skin = {p for p in body.skin if ship.at(*p).endswith("_wool")}
    fore = [p for p in body.skin if not {(p[0], p[1], z) for z in range(18, p[2])} & (body.skin | body.room)]    # hides the gas from ahead
    tatter(ship, body, 9)
    for p in fore:
        ship.set(*p, canvas(*p))
    return body


def tail(ship):
    """The tail: five quills with torn canvas between them, spreading like a fan from under the hips, and rags hanging from its hem."""
    height = curve((46, 18.4), (51, 17.9), (57, 16.4))
    wide = curve((46, 3), (57, 8.4))
    ends = (56, 54, 53, 54, 55, 53, 52, 53, 54)
    for z in range(46, L):
        for u in range(0, 9):
            if u <= wide(z + .5) and z <= ends[u]:
                for y in range(round(height(z)), round(height(z - 1)) + 1):
                    if (MID - u, y, z) not in ship.cells:
                        pair(ship, u, y, z, canvas(MID + u, 0, z))
    for share, end in ((0, 57), (.48, 56), (1, 55)):
        for u, y, z in touching([(round(share * wide(z + .5)), round(height(z)), z) for z in range(46, end)]):
            pair(ship, u, y, z, "bone_z")
    for u, z, low in ((1, 54, 15), (3, 54, 14), (5, 53, 15), (6, 52, 13)):
        for y in range(round(height(z)) - 1, low, -1):
            pair(ship, u, y, z, canvas(MID + u, 0, z))


def pelvis(ship):
    """The hips: a smooth shield of bone over the stern of the bag, with a dark hollow on each side."""
    wide = curve((39.4, 6.2), (41.5, 7.6), (44, 7), (47, 4.6), (49.5, 2.4))

    def inside(x, y, z):
        u = abs(x - CX) / wide(z)
        return 39.6 <= z <= 49.5 and u <= 1 and BACK(z) + .7 - (BACK(z) - 16.2) * u ** 2.6 >= y >= 14
    vault = form(ship, inside, (20, 17, 40), (36, 23, 49), "smooth_quartz", about=CX, replace=True, smooth=False)
    for x, z in vault.level(GUN + 5):
        ship.remove(x, GUN + 4, z)
    pair(ship, 5, GUN + 5, 39, "black_wool")        # fills the gap between the bag and the hips over the mess
    hollow = {(u, y, z) for z, u0, u1 in ((43, 4, 5), (44, 3, 5), (45, 3, 5), (46, 3, 4)) for u in range(u0, u1 + 1) for y in range(18, 23)
              if (MID - u, y, z) in vault.skin}
    for u, y, z in sorted(hollow):
        for x in both(u):
            ship.remove(x, y, z)
        for n in ((u - 1, y, z), (u, y - 1, z), (u, y, z - 1), (u, y, z + 1)):
            if n not in hollow and (MID - n[0], n[1], n[2]) in vault.room:
                pair(ship, *n, "black_concrete")


def battery(ship):
    """The guns, one between each pair of ribs, on a sill of brass."""
    for z in GUNS:
        for side, x in (("west", MID - 9), ("east", MID + 9)):
            for k in (-1, 0, 1):
                ship.set(x, GUN, z + k, "brass")
            gun(ship, x, GUN + 1, z, side)


def engine_room(ship, hull, steam):
    """The turbine, or two steam engines in line; the jets blow out through the transom, and one from each quarter."""
    up = HOLD + 1
    if steam:
        outlets = drive(ship, "steam_engine_medium", MID - 1, up, 34) + drive(ship, "steam_engine_medium", MID - 1, up, 40)
        store(ship, "steam", MID + 4, up, 33)
        store(ship, "steam", MID + 4, up, 39)
    else:
        outlets = drive(ship, "turbine_engine_large", MID, up, 35)
        store(ship, "turbine", MID + 4, up, 33)
    door(ship, MID, up, BULKHEAD, "south", "dark_oak")
    ways = {(x, y, z) for x in range(20, 37) for y in (5, 6) for z in range(33, 46)}
    side = hull.side(9, 45)
    plumb(ship, "steam" if steam else "turbine", outlets, [(MID + u, 9, STERN, "south") for u in ((-4, -2, 2, 4) if steam else (-3, 0, 3))]
          + [(side, 9, 45, "west"), (2 * MID - side, 9, 45, "east")], through=("dark_oak_planks",), inside=hull.body.room, dear=ways)


def stairs(ship):
    """The ways up and down: from the hold to the berths, beside it on to the gun deck, and a flight on each side up to the bridge."""
    flight(ship, MID - 3, HOLD + 1, 29, "north", 4, "dark_oak_stairs", wide=2, under="soffit")
    flight(ship, MID - 1, BERTH + 1, 29, "north", 4, "dark_oak_stairs", wide=3, under="soffit")
    for x in (MID - 4, MID + 3):
        flight(ship, x, GUN + 1, 30, "north", 6, "dark_oak_stairs", wide=2, under="soffit")


def vents(ship):
    """The two flues: a column of brick with bone at its corners through the mess, and a hollow vertebra where each comes out of the back."""
    for z in VENTS:
        for y in range(GUN, round(BACK(z)) + 1):
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    if dx or dz:
                        bony = y >= round(BACK(z)) - 1 or dx and dz and y > GUN
                        ship.set(MID + dx, y, z + dz, "bone_block" if bony else "polished_blackstone_bricks")
        for y in range(GUN - 1, H + 2):
            ship.remove(MID, y, z)


def lift(ship, bag, arms):
    """The lift cells, the same in both ships whatever their engines weigh: the inner wings full, the rest high in the bag."""
    def free(room):
        cells = (c for c in room if c not in ship.cells and not (c[0] == MID and c[2] in VENTS))
        return sorted(cells, key=lambda c: (-c[1], abs(c[2] - 34), abs(c[0] - MID)))
    for cell in (free(arms) + free(bag))[:CELLS]:
        ship.put(*cell, "lift")


def bridge_deck(ship):
    """The bridge in the crook of the neck, looking out over the crown, a stair coming up on each side of the backbone and a bench along each rail;
    the plates of the neck's bones stick out at its sides."""
    up = BRIDGE + 1
    for z in range(18, 25):
        for u in range(0, 5):
            pair(ship, u, BRIDGE, z, "bone_block" if u == 4 else "dark_oak_planks")
        if z % 2:
            pair(ship, 5, BRIDGE, z, "smooth_quartz_stairs", facing="east", half="top")
            pair(ship, 5, BRIDGE - 1, z, "smooth_quartz_stairs", facing="east", half="top")
        else:
            pair(ship, 4, BRIDGE - 1, z, "smooth_quartz_stairs", facing="east", half="top")
    pair(ship, 5, BRIDGE, 24, "smooth_quartz_stairs", facing="east", half="top")    # carries the end of the rail beside each stair
    for u in range(0, 5):
        pair(ship, u, BRIDGE, 17, "smooth_quartz_stairs", facing="south")
    ship.set(MID - 2, up, 18, "bone_block")         # the panel hangs on it
    bridge(ship, MID, up, 18, telegraph=1, panel=(MID - 2, up, 19), chart=(MID + 2, up, 19), seat=True)
    ship.put(MID, up + 1, 23, "bell", facing="north")
    for z in (20, 21):
        pair(ship, 3, up, z, "dark_oak_stairs", facing="west")
    ship.put(MID + 3, up, 19, "barrel", facing="up")
    ship.put(MID + 3, up + 1, 19, "candle", candles=2, lit="true")
    pair(ship, 4, up, 18, "bone_block")
    sides = [(x, z) for x in both(4) for z in range(19, 24)]
    rails(ship, sides + [(x, 24) for u in (1, 2, 5) for x in both(u)] + [(x, 18) for x in both(3)], up, "dark_fence")
    for u, z in ((4, 18), (2, 24)):
        pair(ship, u, up + 1, z, "soul_lantern")


def solid_under(ship, x, y, z):
    """Whether a lantern can hang from the block at (x, y, z)."""
    block, props = ship.cells[(x, y, z)][:2]
    return not block.endswith(("_slab", "_stairs")) or props.get("half", props.get("type")) == "bottom"


def hang(ship, u, z, y, name="lamp", drop=0):
    """A lantern to port and one to starboard, on `drop` links of chain from the first thing over (u, y, z)."""
    top = next(k for k in range(y, H + 1) if (MID - u, k, z) in ship.cells) - 1
    if not drop and not solid_under(ship, MID - u, top + 1, z):
        drop = 1
    for x in both(u):
        for k in range(drop):
            ship.put(x, top - k, z, "chain")
        ship.put(x, top - drop, z, name, hanging="true")


def legs(ship):
    """The legs: from the hips down past the hull and back astern, with their claws curled."""
    bone(ship, "smooth_quartz", (8, 17, 43, 1.2), (10, 14.4, 43.6, 1), (10.6, 10.5, 40, 1.1), (10, 7, 43.6, .95), (8.5, 3.5, 50, .95), smooth=False)
    for k in (-1, 0, 1):
        for u, y, z in touching([(8, 3, 50), (8 + k, 3, 51), (8 + k * 2, 3, 53)]):
            pair(ship, u, y, z, "bone_z")
        pair(ship, 8 + k * 2, 2, 53, "bone_z")
        pair(ship, 8 + k * 2, 2, 54, "polished_blackstone")


def cabin_in_the_skull(ship):
    """The captain's cabin: the chart table between the eyes with a skull enthroned over it, panels of dark oak on the black backs of the sockets,
    a bed under a tester to starboard, books and a lectern to port, and more trophies over the door."""
    up = GUN + 1
    door(ship, MID, up, 17, "north", "dark_oak")
    ship.put(MID, up, 11, "chart_table", facing="south")
    ship.put(MID, up + 1, 8, "raw_gold_block")
    ship.put(MID, up + 2, 8, "wither_skeleton_skull", rotation=0, powered="false")
    pair(ship, 1, up + 1, 8, "candle", candles=3, lit="true")
    for u, z in ((2, 12), (2, 13), (3, 14)):
        for y in (up, up + 1):
            pair(ship, u, y, z, "dark_oak_trapdoor", facing="east", open="true")
    # To starboard the bed, its tester on a post, and a cask to stand a candle on.
    bunk(ship, MID + 3, up, 16, "east", "black")
    for y in (up, up + 1, up + 2):
        ship.put(MID + 2, y, 16, "dark_fence")
    for x in (MID + 3, MID + 4):
        ship.put(x, up + 2, 16, "dark_oak_slab", type="top")
    ship.put(MID + 4, up, 15, "barrel", facing="up")
    ship.put(MID + 4, up + 1, 15, "candle", candles=3, lit="true")
    # To port the books, and the gold he sleeps beside.
    for y in (up, up + 1, up + 2):
        ship.put(MID - 4, y, 15, "bookshelf")
        ship.put(MID - 3, y, 16, "bookshelf")
    ship.put(MID - 4, up + 2, 16, "bookshelf")
    ship.put(MID - 3, up, 15, "lectern", facing="east")
    ship.put(MID - 2, up, 16, "raw_gold_block")
    ship.put(MID - 2, up + 1, 16, "skeleton_skull", rotation=1, powered="false")
    ship.put(MID, up + 3, 16, "wither_skeleton_wall_skull", facing="north", powered="false")
    pair(ship, 1, up + 3, 16, "skeleton_wall_skull", facing="north", powered="false")
    for x in range(MID - 1, MID + 2):
        for z in (13, 14, 15):
            ship.put(x, up, z, "black_carpet")
    ship.put(MID, up + 3, 13, "soul_lantern", hanging="true")


def gun_deck(ship, hull):
    """The battery: powder between the guns and a rail on each side of every gunner, a rail round the hatch, and a breakwater before the neck with
    the mooring clamp behind it to port, a grindstone and a cask of shot to starboard."""
    up = GUN + 1
    for (x, z), y in hull.rim(18, 23).items():
        if abs(x - MID) > 2 and (x, up, z) not in ship.cells:
            ship.put(x, up, z, "black")
    for z in (27, 31):
        pair(ship, 8, up, z, "barrel", facing="up")
    rails(ship, [(x, z) for x in both(2) for z in range(26, 31)] + [(x, 30) for x in (27, 28, 29)], up, "dark_fence")
    rails(ship, [(x, z + k) for x in both(8) for z in GUNS for k in (-1, 1)], up, "dark_fence")
    for z in range(18, 24):
        ship.put(MID, up, z, "black_carpet")
    ship.put(MID - 5, up, 21, "clamp")
    ship.put(MID + 5, up, 21, "grindstone", facing="south")
    ship.put(MID + 6, up, 22, "barrel", facing="up")
    # Against the mess: a bench to each side, and a lamp by each door.
    for u in (6, 7):
        pair(ship, u, up, 34, "dark_oak_stairs", facing="south")
    pair(ship, 2, up, 34, "barrel", facing="up")
    pair(ship, 2, up + 1, 34, "lamp")
    ship.put(MID, up + 2, 34, "skeleton_wall_skull", facing="north", powered="false")


def mess(ship):
    """The mess: two long tables between benches; the cook's place between the two flues, with an oven let into the foot of each; stores along the
    fore wall, where the port side is left clear for a crew's own chests; and a seat under the stern windows with a small table before it."""
    up = GUN + 1
    for z in range(39, 45):
        pair(ship, 4, up, z, "dark_oak_slab", type="top")
        pair(ship, 3, up, z, "dark_oak_stairs", facing="east")
        pair(ship, 5, up, z, "dark_oak_stairs", facing="west")
    for z in (39, 43):
        pair(ship, 4, up + 1, z, "candle", candles=3, lit="true")
        for x in range(MID - 7, MID + 8):           # a beam from rib to rib, which the lamps hang from
            if ship.at(x, GUN + 4, z) in (None, "minecraft:deepslate_tiles"):
                ship.set(x, GUN + 4, z, "stripped_dark_oak_log", axis="x")
        hang(ship, 2, z, up + 1)
    ship.set(MID, up, 37, "smoker", facing="south")
    ship.set(MID, up, 41, "furnace", facing="north")
    ship.put(MID + 2, up, 36, "barrel", facing="south")
    ship.put(MID + 3, up, 36, "crafting_table")
    for x in (MID + 2, MID + 3):
        ship.put(x, up + 1, 36, "barrel", facing="south")
    for u in (6, 7):
        pair(ship, u, up, 36, "barrel", facing="south")
    pair(ship, 7, up + 1, 36, "barrel", facing="south")
    for x in range(MID - 3, MID + 4):
        ship.put(x, up, 46, "dark_oak_stairs", facing="south")
    for x in range(MID - 1, MID + 2):
        ship.put(x, up, 45, "dark_oak_slab", type="top")
    ship.put(MID, up + 1, 45, "candle", candles=4, lit="true")
    ship.put(MID, up + 1, 40, "wither_skeleton_wall_skull", facing="north", powered="false")
    ship.put(MID, up + 1, 44, "skeleton_wall_skull", facing="south", powered="false")


def berths(ship):
    """The berths: hammocks slung along both sides, four beds, a rug, and by the bow a table for cards and a target for knives."""
    up = BERTH + 1
    for z0 in (23, 27):
        for z in (z0, z0 + 3):
            for y in (up, up + 1, up + 2):
                pair(ship, 5, y, z, "dark_fence")
        for z in (z0 + 1, z0 + 2):
            pair(ship, 5, up, z, "birch_trapdoor", facing="north", half="top")
            pair(ship, 5, up + 1, z, "light_gray_carpet" if z == z0 + 1 else "white_carpet")
    for x in (25, 31):
        bunk(ship, x, up, 23, "north", "gray")
    for x in (21, 35):
        bunk(ship, x, up, 30, "south", "gray")
    for x in (22, 34):
        ship.put(x, up, 31, "barrel", facing="up")
    ship.put(MID, up, 21, "dark_oak_slab", type="top")
    ship.put(MID, up + 1, 21, "candle", candles=2, lit="true")
    ship.put(MID - 1, up, 21, "dark_oak_stairs", facing="west")
    ship.put(MID + 1, up, 21, "dark_oak_stairs", facing="east")
    for x in range(MID - 1, MID + 2):
        for z in (22, 23, 24):
            ship.put(x, up, z, "gray_carpet")
    ship.put(MID, up + 1, 19, "target")
    rails(ship, [(24, z) for z in (27, 28, 29)] + [(x, 30) for x in (25, 26)], up, "dark_fence")
    for x in range(MID - 1, MID + 2):               # the crew's kit, stowed under the stairs
        ship.put(x, up, 27, "barrel", facing="north")
    hang(ship, 0, 23, up + 1)
    hang(ship, 6, 26, up + 1)
    hang(ship, 0, 31, up + 1)


def prison(ship, hull):
    """The prisoners' hold: a cage across the bow of the hold, with straw to lie on, chains, and the bones of an earlier guest."""
    up = HOLD + 1
    for x, y, z in sorted(hull.body.room):
        if z == 25 and up <= y <= up + 2 and (x, y, z) not in ship.cells:
            ship.put(x, y, z, "bars")
    door(ship, MID, up, 25, "south", "dark_oak")
    for x, z in ((25, 23), (25, 24), (31, 24)):
        ship.put(x, up, z, "hay")
    ship.put(MID + 2, up, 23, "skeleton_skull", rotation=6, powered="false")
    ship.put(MID + 1, up, 23, "composter")
    for x in (26, 30):
        for y in (up + 1, up + 2):
            ship.put(x, y, 23, "chain")
    hang(ship, 0, 23, up + 1, "soul_lantern")


def plunder(ship):
    """The plunder: the one chest among raw gold, with candles on it, and a score of barrels along both sides."""
    up = HOLD + 1
    for z in range(26, 32):
        for y in (up, up + 1):
            ship.put(MID - 5, y, z, "barrel", facing="east")
            if z in (30, 31) or (y, z) == (up + 1, 26):
                ship.put(MID + 5, y, z, "barrel", facing="west")
    ship.put(MID + 5, up, 26, "dark_oak_planks")
    ship.put(MID + 5, up, 28, "chest", facing="west")
    for x, z in ((MID + 5, 27), (MID + 5, 29), (MID + 4, 26)):
        ship.put(x, up, z, "raw_gold_block")
    ship.put(MID + 5, up + 1, 27, "candle", candles=4, lit="true")
    ship.put(MID + 5, up + 1, 29, "skeleton_skull", rotation=12, powered="false")
    ship.put(MID + 4, up, 31, "barrel", facing="up")
    for x in (25, 26):                              # stowed under the stairs
        ship.put(x, up, 27, "barrel", facing="north")
    # In the middle, a table made of two casks, with the takings counted on it by candlelight.
    for z in (27, 28):
        ship.put(MID + 1, up, z, "barrel", facing="up")
    ship.put(MID + 1, up + 1, 27, "candle", candles=3, lit="true")
    ship.put(MID + 2, up, 27, "dark_oak_stairs", facing="east")
    hang(ship, 2, 30, up + 1)


def workshop(ship, steam):
    """The engineers' tools and stores: dials by the door, a bench and an anvil at the sides, and aft of the turbine, where there is room, a row of
    them."""
    up = HOLD + 1
    ship.put(MID - 6, up, 41, "crafting_table")
    ship.put(MID + 6, up, 41, "anvil", facing="south")
    ship.put(MID + 2, up + 1, 33, "panel", facing="south")
    if not steam:
        for u, what in ((-3, "barrel"), (-2, "barrel"), (-1, "smithing_table"), (1, "blast_furnace"), (2, "barrel"), (3, "barrel")):
            ship.put(MID + u, up, 44, what, **({} if what == "smithing_table" else {"facing": "north"}))
        for u in (-3, 3):
            ship.put(MID + u, up + 1, 44, "barrel", facing="north")
    for z in (34, 40):
        hang(ship, 6, z, GUN - 3)
    hang(ship, 3, 44, GUN - 2, drop=1)


def cobwebs(ship):
    """Cobwebs in the high corners that nobody sweeps: in the hold and the cage, the berths, the mess, the neck and the cabin."""
    for cell in ((34, HOLD + 3, 31), (33, HOLD + 3, 22), (24, BERTH + 3, 20), (35, BERTH + 3, 31), (30, GUN + 4, 36), (30, GUN + 5, 19),
                 (32, GUN + 4, 16)):
        ship.put(*cell, "cobweb")


def flags(ship):
    """The black flag with its skull on a staff over the tail, one at each corner of the gallery; red and green lights on the wings, a white
    one on the tail."""
    foot = max(k for k in range(H) if (MID, k, 47) in ship.cells) + 1
    ship.put(MID, max(k for k in range(H) if (MID, k, 49) in ship.cells) + 1, 49, "soul_lantern")
    for y in range(foot, H):
        ship.put(MID, y, 47, "dark_fence")
    for u, z, low, high in ((0, 48, 22, 24), (0, 49, 22, 24), (1, 49, 22, 24), (1, 50, 22, 24), (1, 51, 22, 24), (0, 51, 22, 24), (0, 52, 22, 24),
                            (0, 53, 23, 24), (0, 54, 23, 23)):      # it billows a block to starboard
        for y in range(low, high + 1):
            ship.put(MID + u, y, z, "black_wool")
    for x, side in ((MID, "west"), (MID + 2, "east")):
        ship.put(x, 23, 50, "skeleton_wall_skull", facing=side, powered="false")
    pair(ship, 6, GUN + 3, STERN + 2, "black_wall_banner", facing="south")
    for x, colour in ((1, "red_light"), (W - 2, "green_light")):
        ship.put(x, max(k for k in range(H) if (x, k, 31) in ship.cells) + 1, 31, colour)
    ship.put(MID, max(k for k in range(H) if (MID, k, L - 1) in ship.cells) + 1, L - 1, "white_light")


def lanterns(ship):
    """Warm lamps over the guns; cold ones in the neck, under the wings, under the skull, in the open bill and in the claws."""
    for z in GUNS:
        hang(ship, 6, z, GUN + 4)
    for z in (20, 23):
        hang(ship, 0, z, GUN + 2, "soul_lantern", 1)
    ship.put(MID, GUN + 1, 4, "soul_lantern")
    hang(ship, 0, 16, 8, "soul_lantern", 1)
    for (_, _), (u, z) in FINGERS:
        hang(ship, round(u), math.floor(z - .5), 14, "soul_lantern")
    hang(ship, 11, 26, 14, "soul_lantern", 2)
    pair(ship, 8, 2, 52, "soul_lantern", hanging="true")
