"""The Horizon Surveyor: an explorer's ship built like a great fish, a teal spindle in brass frames, with a copper telescope on her back.

She has no envelope: gas cells in her nose, in her shoulders and along her hold carry her. A great round window looks out on either side
like an eye, each in a socket that swells from the hull; a chin of blue glass hangs under the ram at the bow; her belly is dark, a crest of
four brass teeth runs along her back, gill slits air the engines, and brass rays run in her fins. The jets blow out of a brass bell at the
stern, round a ring of lamps. The telescope leans out of the slit of a ribbed dome and over the wheelhouse roof.

A door under each shoulder fin leads into the lobby, with the galley to port, the laboratory to starboard, and a stair up and a stair down on
either side of the way aft. Forward of it lies the saloon, two decks high between the eyes, with a great globe hung in the middle of it, and
forward of that the bow room, with the chain locker in the nose and a stair down into the chin. Aft of the lobby lies the engine hall.
Above, from the bow aft, are the map room and a gallery, which both look down into the saloon, the winter garden under glass, and a gallery
over the engines; highest of all, the wheelhouse and the observatory, from which a door and a stair lead down into the garden. The hold lies
under the lobby and the engines, with the bones of a great beast standing in it, and forward of it, under the saloon, lie the berths.

The steam twin has two steam engines in line where the turbine stands, and two funnels on her back in place of the wire to the tail fin and
the last tooth of the crest."""
from shipkit import *

W, H, L = 29, 28, 61
CX, MID, AXIS = 14.5, 14, 9.5                    # the ship's middle, its column, and the height of her axis
HOLD, MAIN, UPPER, BACK = 2, 6, 10, 14           # the floors, four apart
FRAMES = (14, 33, 38, 45, 52)                    # the brass frames round the hull
WELL, LOBBY, ENGINES, TAIL = 16, 28, 38, 54      # the bulkheads ahead of the saloon, the lobby, the engine hall and the tail
EYE = 22                                         # the row of the great windows, the middle of the saloon and of the dome over it
LENS = "light_blue_stained_glass"                # the glass of the eyes, the chin and the telescope


def build(steam=False):
    id, twin_of = steam_variant("horizon_surveyor", steam)
    ship = Ship(id, "cruiser", (W, H + 1, L), steam_twin_of=twin_of)
    hull = lay_hull(ship)
    ram(ship, hull)
    fins_and_tail(ship)
    eyes(ship)
    chin(ship)
    decks(ship, hull)
    wheelhouse(ship)
    observatory(ship)
    crest(ship, steam)
    stairs(ship)
    engine_hall(ship, hull, steam)
    bridge_deck(ship)
    map_room(ship)
    saloon(ship)
    bow_room(ship)
    berths(ship)
    lobby(ship)
    winter_garden(ship, hull)
    great_hold(ship, hull)
    dress(ship, steam)
    # the gas, between the hulls: the nose round the chain locker, the closed corner under the engine hall and the nooks between the
    # observatory and the garden are filled, and then the shoulders on either side of the observatory, as far as she needs it
    for x, y, z in sorted(hull.room):
        nook = z == LOBBY - 1 and y > BACK and abs(x - MID) > 2
        if (z < 6 or z < 8 and y > 9 or z > 50 and y < MAIN or nook) and fits(ship, (x, y, z)):
            ship.put(x, y, z, "lift")
    shoulders = {p for p in hull.room if 17 <= p[2] < LOBBY and p[1] > BACK and math.hypot(p[0] - MID, p[2] - EYE) > 5.4 and abs(p[0] - MID) > 3}
    gas(ship, shoulders, 1.3)
    light(ship)
    feet(ship)
    return finish(ship)


def feet(ship):
    """Raises her a block and stands her on her landing gear, four feet of three skids on two brass legs, clear of her belly's glass and keel."""
    ship.cells = {(x, y + 1, z): cell for (x, y, z), cell in ship.cells.items()}
    for x in both(11):
        for z in (27, 28, 29, 37, 38, 39):
            ship.put(x, 0, z, "skid")
        for z in (27, 29, 37, 39):
            ship.put(x, 1, z, "brass")
            ship.set(x, 2, z, "deepslate_tiles")


def radius(z):
    """The hull's radius at a real row: full from row 25 to row 39, drawn to a point at both ends."""
    u = max(0, 25 - z, z - 39) / 23
    return 8.5 * max(0, 1 - u * u)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 28 - x


def half(y, z, grow=0.0):
    """Half the hull's width at a real height and row, `grow` larger all round: the spindle, and round each great window a socket that
    swells out of it to the window's ring, as a fish's eye stands out of its head."""
    up, r = y - AXIS, radius(z) + grow
    bare = math.sqrt(r * r - up * up) if abs(up) < r else -1
    out = math.hypot(up, z - EYE - .5)
    return max(bare, 8.9 + grow - max(0, out - 5.5) * 1.1) if out < 9 and abs(up) < r else bare


def spindle(grow=0.0):
    """The hull's shape, `grow` larger all round, cut off at the jets."""
    return lambda x, y, z: radius(z) > .3 and z < 57 and abs(x - CX) <= half(y, z, grow)


def lay_hull(ship):
    """The hull: a round spindle, teal plating on the flanks, warped wood on the back and dark tiles under the belly, with brass frames
    standing proud of it; the frame at the lobby's bulkhead is only a rib over the back, clear of the eyes."""
    def plating(x, y, z):
        return "deepslate" if y + .5 < AXIS - .55 * radius(z + .5) and z > 13 else "teal" if y + .5 < AXIS + .55 * radius(z + .5) else "warped"
    hull = form(ship, spindle(), (5, 0, 2), (23, 18, 56), plating, about=CX)
    for z in FRAMES + (LOBBY,):
        for grow in (.6,) if z == 33 else (0, .6):   # row 33 stands outside only, clear of the galley and the garden
            form(ship, spindle(grow), (4, 15 if z == LOBBY else 0, z), (24, 19, z), "brass+", about=CX, replace=True)
    return hull


def ram(ship, hull):
    """The four-bladed ram at the bow, and the brass seams that run aft from it: along both flanks and under the belly."""
    for z in range(0, 57):
        side = max([x for x, y, zz in hull.skin if (y, zz) == (9, z)], default=14) - MID
        if z < 8:                                    # the upright blades rise one block in two, with a half step between two whole ones
            for i in range(0, max((z + 1) // 2, side + 1 if side else 0) + 1):
                for dx, dy in ((0, 1), (0, -1), (1, 0), (-1, 0)):
                    if (dx or i <= (z + 1) // 2) and (MID + dx * i, 9 + dy * i, z) not in hull.room:
                        ship.set(MID + dx * i, 9 + dy * i, z, "brass")
            if z % 2:
                ship.set(MID, 9 + (z + 1) // 2, z, "oak_slab", type="bottom")
                ship.set(MID, 9 - (z + 1) // 2, z, "oak_slab", type="top")
        else:
            for x in both(MID - side - 1):
                ship.set(x, 9, z, "brass")
            if z == 8:                               # the last step, up to the wheelhouse's sill
                ship.set(MID, 13, z, "brass")
        if 20 <= z <= 52:
            belly = min(y for x, y, zz in hull.skin if (x, zz) == (MID, z))
            for y in range(max(0, belly - 1), belly + 1):
                ship.set(MID, y, z, "brass")


def fins_and_tail(ship):
    """The shoulder fins and the cross of fins at the tail, in warped wood edged with brass, with brass rays like a fish's running aft in
    them; and the jets' bell at the stern, dark in the throat, with a ring of lamps round the jets and a brass lip."""
    def web(lead, trail, u, z):
        return lead(u) <= z <= trail(u)

    def ray(k):
        return "brass" if k % 3 == 1 and k > 6 else "warped"
    lead, trail = curve((8.5, 28.5), (10, 30), (12, 34), (14.5, 41.5)), curve((8.5, 44.5), (10, 43), (12.5, 43), (14.5, 46))
    for z in range(28, 47):
        for k in range(9, 15):
            if web(lead, trail, k, z + .5):
                rim = k == 14 or not web(lead, trail, k, z - .5) or z + .5 < lead(k + 1)
                for x in both(MID - k):
                    ship.set(x, 9, z, "brass" if rim else ray(k))
    lead, trail = lines((3, 45.5), (7, 48), (12, 54.5), (16, 59.5)), curve((0, 58), (4, 58), (9, 59.3), (13, 60.9), (16, 61))
    low = lines((3, 46), (5, 50), (9, 55.5))
    for z in range(45, 61):
        for k in range(3, 17):
            for dx, dy, far, lead_at in ((0, 1, 16, lead), (0, -1, 9, low), (1, 0, 14, lead), (-1, 0, 14, lead)):
                if k <= far and web(lead_at, trail, k, z + .5) and k > radius(z + .5) - .5 and (z < 56 or k > 3):
                    rim = k == far or not web(lead_at, trail, k, z - .5) or k > 7 and z + .5 < lead_at(k + 1)
                    ship.set(MID + dx * k, 9 + dy * k, z, "brass" if rim else ray(k))
    for z in range(45, 60):                          # a stair on every step of the two upright fins' leading edges
        for dy, turned in ((1, "bottom"), (-1, "top")):
            tip, after = (max([k for k in range(3, 17) if (MID, 9 + dy * k, row) in ship.cells], default=0) for row in (z, z + 1))
            if 3 < tip < after:
                ship.set(MID, 9 + dy * (tip + 1), z, "oak_stairs", facing="south", half=turned)
    for x in range(9, 20):                           # the bell, rings about the axis, with a brass spike in the middle
        for y in range(4, 15):
            d = (x - MID) ** 2 + (y - 9) ** 2
            if d <= 12:
                ship.set(x, y, 56, "brass" if d == 0 else "deepslate_tiles")
            for z, inner, outer, name in ((57, 5, 20, "deepslate_tiles"), (58, 12, 20, "deepslate_tiles"), (59, 12, 20, "brass")):
                if inner < d <= outer:
                    ship.set(x, y, z, "shroomlight" if d in (8, 9) else name)
    for z in (57, 58, 59):
        ship.set(MID, 9, z, "brass")


def eyes(ship):
    """The great round windows of the saloon: a brass ring standing proud of the socket, a dark rim sunk inside it, and the glass bulging
    out of that like a lens."""
    for y in range(4, 15):
        for z in range(EYE - 5, EYE + 6):
            d = (y - 9) ** 2 + (z - EYE) ** 2
            if d > 30:
                continue
            for x in both(MID - 10) + both(MID - 9):
                ship.remove(x, y, z)
            deep = range(3, 11) if d <= 12 else (7, 8) if d <= 20 else (8, 9)
            for k in deep:
                for x in both(MID - k):
                    if d <= 12:
                        ship.remove(x, y, z)
                    else:
                        ship.set(x, y, z, "deepslate_tiles" if d <= 20 else "brass")
            if d <= 12:
                for k in ([8] if d >= 4 else []) + ([9] if d <= 5 else []):
                    for x in both(MID - k):
                        ship.set(x, y, z, LENS)


def chin(ship):
    """The glass chin under the bow, to look straight down from: it grows out of the ram's lower blade between a brass stem and a brass rib,
    and a solid heel fairs it into the belly."""
    whole = spindle()
    beam = curve((4, 1.4), (6, 2.6), (8, 3.6), (10.5, 4.5), (17, 4.5), (24, 3.4))
    keel = curve((4, 6.4), (5.5, 4.4), (7, 2.2), (9, 0), (18, 0), (24, .8))

    def bowl(x, y, z, k=0.0):
        deep = max(0, 6 - y) / (6 - k - keel(z)) if keel(z) + k < 6 else 2
        return 4 <= z <= 24 and y < 9 and (abs(x - CX) / (beam(z) - k + 1e-6)) ** 2.4 + deep ** 2.4 <= 1 and beam(z) > k

    def glazing(x, y, z):
        return "brass" if x == MID or z in (9, 13) or whole(x + .5, y + 1.5, z + .5) and z < 13 else LENS if z < 13 else "deepslate"
    for x in range(9, 20):
        for y in range(0, 6):
            for z in range(5, 17):
                if bowl(x + .5, y + .5, z + .5, 1):
                    ship.remove(x, y, z)
    form(ship, bowl, (9, 0, 4), (19, 8, 23), glazing, about=CX, smooth=False, keep=lambda x, y, z: not whole(x + .5, y + .5, z + .5))
    for x in range(9, 20):                           # whole blocks where the belly rests on the heel, so that no slit stays between them
        for y in range(1, 4):
            for z in range(14, 25):
                block = ship.cells.get((x, y, z), ("",))[0]
                if block.endswith(("tile_slab", "tile_stairs")) and (z < 17 or (x, y - 1, z) in ship.cells):
                    ship.set(x, y, z, "deepslate_tiles")


def panelling(x, y, z):
    """The bulkheads: pale panels between dark posts, over a dark skirting."""
    return "stripped_dark_oak_log" if abs(x - MID) in (3, 6) else "dark_oak_planks" if (y - HOLD) % 4 == 1 else "birch_planks"


def decks(ship, hull):
    """The floors and the bulkheads."""
    def floor(y, z0, z1, name):
        lay(ship, {p for p in hull.level(y) if z0 <= p[1] <= z1}, y, name)

    def bulkhead(z, y0, y1, name=panelling):
        for y in range(y0, y1 + 1):
            lay(ship, {p for p in hull.level(y) if p[1] == z}, y, name)
    floor(HOLD, 17, 47, "spruce_planks")
    floor(MAIN, 9, 53, lambda x, y, z: "dark_oak_planks" if WELL < z < LOBBY else "spruce_planks")
    floor(UPPER, 9, 18, "spruce_planks")
    floor(UPPER, 26, 40, lambda x, y, z: "stripped_dark_oak_log[axis=x]" if z in (29, 33, 37) else "spruce_planks")
    floor(BACK, 9, 27, "dark_oak_planks")
    bulkhead(8, MAIN, 13)
    bulkhead(WELL, HOLD + 1, MAIN + 3)
    bulkhead(LOBBY, HOLD + 1, 16)
    bulkhead(ENGINES, MAIN + 1, 16)
    bulkhead(TAIL, HOLD, 16)
    bulkhead(50, HOLD, MAIN - 1)


def wheelhouse(ship):
    """The wheelhouse on the bow: glass all round between brass posts, a brass brow over the windows, a rounded roof, and a narrow neck aft
    that leads to the observatory."""
    cells = {(x, z) for x in range(9, 20) for z in range(8, 19)
             if ((x - MID) / 4.5) ** 2 + (max(0, 12.5 - z) / 5) ** 2 <= 1 and (z < 16 or abs(x - MID) < 4)}
    rim = {p for p in edge_cells(cells) if p[1] < 18 or abs(p[0] - MID) == 3}
    for x, z in sorted(cells):
        for y in range(BACK, 21):
            ship.remove(x, y, z)
        ship.set(x, BACK, z, "brass" if (x, z) in rim else "dark_oak_planks")
    for x, z in sorted(rim):
        for y in range(BACK + 1, BACK + 4):
            ship.set(x, y, z, "teal" if z > 15 else "brass" if z in (13, 15) else "canopy")
        ship.set(x, BACK + 4, z, "brass")
    lay(ship, cells, BACK + 4, lambda x, y, z: "brass" if (x, z) in rim or x == MID else "teal", replace=True)
    brow = {(x + dx, z + dz) for x, z in cells if z < 16 for dx in (-1, 0, 1) for dz in (-1, 0, 1)} - cells
    lay(ship, brow, BACK + 4, "oak_slab", type="top")

    def cap(x, y, z):
        return 18.5 <= y and ((x - CX) / 5) ** 2 + ((13.2 - z) / 5.4 if z < 13.2 else (z - 13.2) / 3.4) ** 2 + ((y - 18) / 2.9) ** 2 <= 1
    form(ship, cap, (9, BACK + 5, 7), (19, 22, 18), lambda x, y, z: "brass+" if x == MID else "warped", about=CX, hollow=False)


def observatory(ship):
    """The observatory: a drum in teal under a dome of warped wood with brass ribs and a brass cornice, its slit open to the bow, and the
    telescope in it."""
    def dome(x, y, z):
        return (x - CX) ** 2 + (z - EYE - .5) ** 2 + max(0, y - 18) ** 2 <= 5.5 ** 2 and y >= BACK

    def shell(x, y, z):
        return "brass+" if abs(x - MID) == 2 or z == EYE or y == 18 else "teal" if y < 18 else "warped"

    def out(x, z):
        return (x - MID) ** 2 + (z - EYE) ** 2
    drum = {(x, z) for x in range(9, 20) for z in range(17, 28) if out(x, z) <= 20.5}
    for x, z in sorted(drum):
        for y in range(BACK, 24):
            ship.remove(x, y, z)
    form(ship, dome, (8, BACK + 1, 16), (20, 24, 28), shell, about=CX, replace=True)
    lay(ship, {(x, z) for x in range(7, 22) for z in range(18, 30) if 30 < out(x, z) <= 42 and x != MID}, 18, "oak_slab", type="top")
    # the floor, a round of glass over the saloon in a brass ring
    lay(ship, drum, BACK, lambda x, y, z: "canopy" if out(x, z) < 8 else "brass" if out(x, z) <= 10 else "dark_oak_planks")
    # the slit, with a brass frame round it
    for y in range(19, 25):
        for z in range(16, 24):
            for x in (13, 14, 15):
                ship.remove(x, y, z)
    for z in range(20, 25):
        for x in both(12):
            ship.set(x, 21, z, "brass")
    for x in range(12, 17):
        ship.set(x, 21, 24, "brass")
    for x in both(MID - 2):
        ship.set(x, 19, 17, "hull_lantern")
    telescope(ship)


def telescope(ship):
    """The great telescope: a slim tube on a brass pier, that rises one block in two from the round eyepiece before the observer's seat, out
    through the slit and over the wheelhouse, on whose roof it rests, to a wide brass mouth round the lens. Every other row is drawn with
    slabs, so that its lines run true."""
    for z in range(8, 24):
        axis = 20.5 + (17 - z) / 2
        full, _, slab = family("brass+" if z in (8, 9, 14) else "copper")
        for k, r in ((0, 1.5), (1, 1)) if z < 23 else ((0, .5),):
            for y in range(math.floor(axis - r), math.ceil(axis + r)):
                for x in {MID - k, MID + k}:
                    if y < axis - r:
                        ship.set(x, y, z, slab, type="top")
                    elif y + 1 > axis + r:
                        ship.set(x, y, z, slab, type="bottom")
                    else:
                        ship.set(x, y, z, full)
    for x in range(MID - 2, MID + 3):                # the mouth: a lamp in the tube's end, the lens in a ring before it, and a hood
        for y in range(23, 28):
            out = (x - MID) ** 2 + (y - 25) ** 2
            if out <= 2:
                ship.set(x, y, 8, "brass" if out else "sea_lantern")
                ship.set(x, y, 7, LENS)
            elif out <= 5:
                ship.set(x, y, 7, "brass")
                ship.set(x, y, 6, "brass")
                if y in (23, 27):
                    ship.set(x, y, 8, "oak_slab", type="top" if y < 25 else "bottom")
    ship.set(MID, 22, 7, "lamp", hanging="true")
    ship.set(MID, BACK + 3, 24, "porthole")          # the eyepiece, the pier under the tube, and the way forward to the wheelhouse
    for y in (BACK + 1, BACK + 2):
        ship.set(MID, y, EYE, "brass")
        ship.remove(MID, y, 17)


def crest(ship, steam):
    """The saw-toothed crest along the back, every tooth raked aft; the twin's funnels take the place of the last."""
    for z in range(28, 48):
        y = math.floor(AXIS + radius(z + .5) - .3)
        ship.set(MID, y, z, "brass")
        tooth = (z - 28) % 4
        if tooth and z < 44 and not (steam and z > 40):
            for up in range(1, tooth):
                ship.set(MID, y + up, z, "brass")
            ship.set(MID, y + tooth, z, "oak_stairs", facing="south")
    if steam:
        for z in (43, 49):
            funnel(ship, MID, 13, 22, z, wall="deepslate_tiles", band="brass", lip="slim", collar="brass")


def stairs(ship):
    """The stairs: from the bow room down into the chin, and up to the map room and on to the wheelhouse; from the lobby down to the hold and up
    to the garden; and from the garden up to the observatory."""
    for z in range(11, 17):
        for x in (13, 14, 15):
            ship.remove(x, MAIN, z)
    for x in range(12, 17):
        for y in range(MAIN + 1, MAIN + 4):
            ship.remove(x, y, WELL)
    flight(ship, 15, 1, 11, "south", 6, "dark_oak_stairs", wide=3, under="soffit")
    for y, z in ((MAIN + 1, 14), (UPPER + 1, 15)):
        flight(ship, 11, y, z, "north", 4, "dark_oak_stairs", wide=2, under="soffit")
    # in the lobby: up to the garden on the port side of the way aft, down to the hold on the starboard side
    flight(ship, 12, MAIN + 1, 31, "south", 4, "dark_oak_stairs", wide=2, under="soffit")
    flight(ship, 17, HOLD + 1, 34, "north", 4, "dark_oak_stairs", wide=2, under="soffit")
    # in the garden: along the fore wall to a landing, and through the bulkhead and the drum into the observatory
    flight(ship, 17, UPPER + 1, 29, "west", 4, "dark_oak_stairs", under="soffit")
    landing = {(x, z) for x in (11, 12, 13, 14) for z in (29, 30)} - {(14, 29)}
    lay(ship, landing, BACK, "dark_oak_planks")
    for y in (BACK + 1, BACK + 2):
        ship.remove(13, y, LOBBY - 1)
    door(ship, 13, BACK + 1, LOBBY, "south", "dark_oak")
    rails(ship, [(x, z) for x in both(12) for z in range(10, 15)] + [(x, 10) for x in (13, 14, 15)], MAIN + 1)
    rails(ship, [(13, 12), (13, 13), (11, 14), (12, 14)], UPPER + 1)
    rails(ship, [(13, 13), (13, 14), (11, 15), (12, 15)], BACK + 1)
    rails(ship, [(16, 32), (16, 33), (16, 34), (16, 35), (17, 35)], MAIN + 1)
    rails(ship, [(13, 31), (13, 32), (13, 33), (11, 30), (12, 30), (13, 30)], UPPER + 1)
    rails(ship, [(11, 29)] + [(x, 30) for x in (11, 12, 13, 14)], BACK + 1)
    for z in (31, 32, 33):                           # a board between the stair and the garden bed beside it
        ship.put(11, UPPER + 1, z, "dark_oak_trapdoor", facing="east", half="bottom", open="true")


def engine_hall(ship, hull, steam):
    """The engine hall, two decks high, with a gallery at its fore end; the jets blow out through the ring at the stern, and one from each
    quarter."""
    up = MAIN + 1
    if steam:
        outlets = drive(ship, "steam_engine_medium", MID - 1, up, 41) + drive(ship, "steam_engine_medium", MID - 1, up, 47)
        for y in (up, up + 2, up + 4):
            ship.set(MID + 5, y, 40, "skydock:fuel_bunker", facing="north")
            ship.set(MID + 5, y + 1, 40, "hopper", facing="down")
    else:
        outlets = drive(ship, "turbine_engine_large", MID, up, 41)
        for x in both(MID - 5):
            store(ship, "turbine", x, up, 40)
    jets = [(x, 11, 48, "west" if x < MID else "east") for x in both(MID - 6)]
    jets += [(13, 8, 57, "south"), (15, 8, 57, "south")] + ([(13, 10, 57, "south"), (15, 10, 57, "south")] if steam else [(MID, 11, 57, "south")])
    for x, y, z, blows in jets:
        if blows == "south":
            ship.remove(x, y, z - 1)
            continue
        for dx in (0, -1 if blows == "west" else 1):    # a brass collar round each side jet
            for dy in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    if (x + dx, y + dy, z + dz) in ship.cells:
                        ship.set(x + dx, y + dy, z + dz, "brass")
    # the ducts keep to the walls overhead and cross behind the after bulkhead, clear of the floor and of the people on it
    clear = {p for p in hull.room if p[2] < TAIL and abs(p[0] - MID) < 4}
    trodden = {(x, y, z) for x in range(5, 24) for y in range(MAIN, UPPER) for z in range(ENGINES, TAIL) if y == MAIN or x > 11 or not steam}
    plumb(ship, "steam" if steam else "turbine", outlets, jets, through=("dark_oak", "spruce", "birch"), avoid=trodden, inside=hull.room, dear=clear)
    door(ship, MID, MAIN + 1, ENGINES, "south", "dark_oak")
    door(ship, 11, UPPER + 1, ENGINES, "south", "dark_oak")
    rails(ship, [(x, 40) for x in range(6, 23)], UPPER + 1)
    for x in both(MID - 2):
        ship.put(x, MAIN + 2, 39, "panel", facing="south")
    for z, name in enumerate(("anvil", "crafting_table", "smithing_table", "blast_furnace", "grindstone"), 46):    # the workshop
        x = max(x for x, zz in hull.level(up) if zz == z)
        ship.put(x, up, z, name, **({} if name.endswith("_table") else {"facing": "west"}))
    ship.put(20, up + 1, 47, "hull_lantern")         # and a lamp to work by
    for z in (40, 42, 44):
        for x in both(MID - (8 if z < 43 else 7)):
            ship.set(x, MAIN + 2, z, "porthole")
    # gill slits for the engines' air, each behind a teal lip, and a skylight either side of the crest
    for z, top in ((40, 15), (42, 15), (44, 14)):
        for y in range(UPPER, top):
            x = min(x for x, yy, zz in hull.skin if (yy, zz) == (y, z))
            for at in both(x):
                ship.set(at, y, z, "deepslate_tiles")
            for at in both(x - 1):
                ship.set(at, y, z - 1, "teal")
    for x, y, z in sorted(hull.skin):
        if 40 <= z <= 43 and abs(x - MID) in (2, 3) and y > 15:
            ship.set(x, y, z, "canopy")
    # the fuel and gauge lines along both walls, and the gauge bench on the after bulkhead
    for x in both(MID - 6):
        for y, z in [(y, 40) for y in (up, up + 1, up + 2)] + [(up + 2, z) for z in range(41, 48)] + [(up + 3, 47), (up + 3, 48)]:
            ship.put(x, y, z, "conduit")
    for x in range(12, 17):
        if (x, up, 53) not in ship.cells:
            ship.put(x, up, 53, "spruce_slab", type="top")
    ship.put(MID, up + 1, 53, "hull_lantern")
    for x in both(MID - 1):
        if (x, up + 2, 53) not in ship.cells:
            ship.put(x, up + 2, 53, "panel", facing="north")
    for x, z in ((9, 50), (10, 51), (11, 52)):
        if (x, up, z) not in ship.cells:
            ship.put(x, up, z, "barrel", facing="east")
    for x, y, z in ((11, UPPER - 1, 39), (9, 13, 45)):
        for at in both(x):
            ship.put(at, y, z, "lamp", hanging="true")
    ship.put(18, UPPER + 1, 39, "lectern", facing="south")
    ship.put(19, UPPER + 1, 39, "barrel", facing="up")
    ship.put(19, UPPER + 2, 39, "hull_lantern")


def bridge_deck(ship):
    """The wheelhouse's fittings, and the observatory: the observer's seat under the eyepiece, a lectern, a chart table and shelves."""
    up = BACK + 1
    bridge(ship, MID, up, 10, telegraph=1, chart=(MID + 3, up, 12, "west"))
    for x, side in ((MID - 3, "east"), (MID + 3, "west")):
        ship.put(x, up + 1, 14, "panel", facing=side)
        ship.put(x, up + 2, 14, "bell" if x < MID else "conduit", **({"facing": side} if x < MID else {}))
    ship.put(MID + 3, up, 14, "seat", facing="north")
    for z in range(12, 19):
        ship.put(MID, up, z, "red_carpet")
    for x in both(MID - 2):
        ship.put(x, up + 2, 11, "lamp", hanging="true")
    ship.put(MID, up, 25, "seat", facing="north")
    ship.put(MID + 3, up, 20, "lectern", facing="west")
    ship.put(MID - 3, up, 20, "cartography_table")
    for x in both(MID - 2):
        ship.put(x, up, 25, "bookshelf")
        ship.put(x, up + 1, 25, "hull_lantern")


def map_room(ship):
    """The map room behind the bow, open to the saloon over a balustrade, with the great globe before it: a table laid with a map and a bench at
    it, instruments on the fore wall, books, and a lectern."""
    sea_and_land = ("cyan", "light_blue", "cyan"), ("light_blue", "green", "lime"), ("cyan", "lime", "yellow")
    for z, row in enumerate(sea_and_land, 13):
        for x, colour in enumerate(row, MID + 1):
            ship.put(x, UPPER + 1, z, "dark_oak_slab", type="top")
            ship.put(x, UPPER + 2, z, f"{colour}_carpet")
    for x in both(MID - 1):
        ship.put(x, UPPER + 2, 9, "panel", facing="south")
    for x, z in ((18, 12), (19, 14), (19, 15), (20, 16), (20, 17)):
        for y in (1, 2):
            if (x, UPPER + y, z) not in ship.cells:
                ship.put(x, UPPER + y, z, "bookshelf")
    ship.put(17, UPPER + 1, 10, "cartography_table")
    ship.put(16, UPPER + 1, 10, "chest", facing="south")
    ship.put(MID, UPPER + 1, 17, "lectern", facing="south")
    for x in (15, 16, 17):
        ship.put(x, UPPER + 1, 16, "dark_oak_stairs", facing="south")
    ship.put(16, BACK - 1, 14, "lamp", hanging="true")
    rails(ship, [(x, 18) for x in range(7, 22)], UPPER + 1)


def saloon(ship):
    """The great saloon, two decks high between the eyes: a sunken bay with sofas at each window, the great globe over a compass rose in the
    middle, the library under the gallery and the organ in the after corner."""
    for z in range(EYE - 2, EYE + 3):
        for x, side in ((MID - 4, "east"), (MID + 4, "west")):
            for k in (0, 1, 2):
                ship.set(x - k if x < MID else x + k, MAIN - 1, z, "dark_oak_planks")
                ship.remove(x - k if x < MID else x + k, MAIN, z)
            ship.set(x, MAIN, z, "dark_oak_stairs", facing=side)
    for x, side in ((MID - 6, "west"), (MID + 6, "east")):
        inner = x + 1 if x < MID else x - 1
        for z in (21, 23):
            ship.put(x, MAIN, z, "seat", facing=side)
        ship.put(x, MAIN, 22, "dark_oak_slab", type="top")
        ship.put(x, MAIN + 1, 22, "candle", candles=3)
        for at in (x, inner):
            ship.put(at, MAIN, 20, "spruce_stairs", facing="north")
            ship.put(at, MAIN, 24, "spruce_stairs", facing="south")
        for z in (21, 22, 23):
            ship.put(inner, MAIN, z, "red_carpet")
    # the great globe, hung in the well under the observatory's glass in a brass meridian: seas of blue wool, forests of moss, deserts of
    # sandstone and ice at the poles, with a lamp in the south one; the map reads from west to east, from the bow round by port
    world = ".ff.ff.f..ff", ".f...fdd..f.", "..f....d.f.."
    look = {".": "light_blue_wool", "f": "moss_block", "d": "smooth_sandstone"}
    round_it = [(-k, -2) for k in (-1, 0, 1)] + [(-2, k) for k in (-1, 0, 1)] + [(k, 2) for k in (-1, 0, 1)] + [(2, -k) for k in (-1, 0, 1)]
    for y, row in zip((12, 11, 10), world):
        for (dx, dz), kind in zip(round_it, row):
            ship.put(MID + dx, y, EYE + dz, look[kind])
        for x in both(MID - 3):
            ship.put(x, y, EYE, "brass")
    for y in range(9, 14):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                pole = "sea_lantern" if y == 9 and not (dx or dz) else "white_wool"
                ship.put(MID + dx, y, EYE + dz, pole if y in (9, 13) else "light_blue_wool")
        if y in (9, 13):
            for x in both(MID - 2):
                ship.put(x, y, EYE, "brass")
    # a compass rose on the floor under it, on the way from the lobby to the bow
    rose = "..rrr..", ".rrwrr.", "rrbwbrr", "rwwywwr", "rrbwbrr", ".rrwrr.", "..rrr.."
    for z, row in enumerate(rose, EYE - 3):
        for x, colour in enumerate(row, MID - 3):
            if colour != ".":
                ship.put(x, MAIN + 1, z, {"r": "red_carpet", "w": "white_carpet", "b": "black_carpet", "y": "yellow_carpet"}[colour])
    for z in (17, 18, 26, 27):
        ship.put(MID, MAIN + 1, z, "red_carpet")
    for x in both(7):                                # the corners behind the windows' sockets are boarded up
        for y in (7, 8, 9):
            if (x, y, 27) not in ship.cells:
                ship.put(x, y, 27, "dark_oak_planks")
    # the library
    for x in range(8, 13):
        for y in (7, 8, 9, 11, 12):
            if (x, y, 27) not in ship.cells:
                ship.put(x, y, 27, "bookshelf")
    # the organ, its pipes rising past the end of the gallery
    for x in range(17, 21):
        for z in (26, 27):
            ship.remove(x, UPPER, z)
    for k, top in ((3, 11), (4, 13), (5, 12), (6, 10)):
        for y in range(MAIN + 1, top + 1):
            if (MID + k, y, 27) not in ship.cells:
                ship.put(MID + k, y, 27, "stripped_bamboo_block")
        if (MID + k, MAIN + 1, 26) not in ship.cells:
            ship.put(MID + k, MAIN + 1, 26, "note_block", instrument="bass", note="0", powered="false")
    for k in (4, 5):
        ship.put(MID + k, MAIN + 1, 25, "dark_oak_stairs", facing="north")
    for x in range(8, 16):                           # the gallery's parapet, of boards, so that there is room to walk behind it
        ship.put(x, UPPER + 1, 26, "dark_oak_trapdoor", facing="south", half="bottom", open="true")
    rails(ship, [(16, 26), (16, 27)], UPPER + 1)
    door(ship, MID, MAIN + 1, LOBBY, "south", "dark_oak")
    door(ship, MID, UPPER + 1, LOBBY, "south", "dark_oak")
    for x in both(MID - 5):
        for z in (EYE - 2, EYE + 2):
            for y in (13, 12):
                ship.put(x, y, z, "chain")
            ship.put(x, 11, z, "lamp", hanging="true")
    for x in both(MID - 3):
        ship.put(x, UPPER - 1, 18, "lamp", hanging="true")


def bow_room(ship):
    """The bow room: galleries on both sides of the stair, the mooring clamp at their end with the chain locker behind it in the nose, the
    finds of the last landing along the starboard wall and a window seat to port. In the glass chin below are two seats between the
    searchlights, and under the stair a dry store."""
    up = MAIN + 1
    ship.put(MID, up, 9, "clamp")
    for x in (13, 14, 15):                           # the chain locker: the cable on its reel, and barrels under it
        for y in (up, up + 1, up + 2):
            ship.remove(x, y, 8)
        ship.put(x, up + 1, 6, "barrel" if x != MID else "hull_lantern", **({"facing": "south"} if x != MID else {}))
    for x in range(12, 17):
        ship.put(x, up + 2, 6, "chain", axis="x")
    for x in both(12):
        for y in (up + 1, up + 2):
            ship.put(x, y, 7, "chain")
    for z, find in ((12, "amethyst_block"), (13, "calcite"), (14, "raw_copper_block")):
        x = 18 if z == 12 else 19
        ship.put(x, up, z, "barrel", facing="west")
        ship.put(x, up + 1, z, find)
    ship.put(9, up, 14, "barrel", facing="east")
    ship.put(9, up + 1, 14, "hull_lantern")
    ship.put(9, up, 13, "dark_oak_stairs", facing="west")
    for x in both(11):
        ship.put(x, UPPER - 1, 9, "lamp", hanging="true")
    for x in both(MID - 2):
        ship.put(x, UPPER - 1, 9, "cyan_wall_banner", facing="south")
    for x in both(MID - 1):
        ship.put(x, 1, 9, "seat", facing="north")
    for x in (13, 14, 15):
        ship.put(x, 1, 17, "barrel", facing="north")
    for x in both(MID - 2):
        ship.put(x, 1, 17, "hull_lantern")
        ship.put(x, 2, 8, "searchlight", facing="north")
        ship.put(x, MAIN - 1, 8, "lamp", hanging="true")
    for x in both(11):
        ship.put(x, 3, 13, "hull_lantern")
    for x, y, z in ((9, 8, 11), (8, 8, 13), (10, 12, 11), (9, 12, 13)):
        for at in both(x):
            ship.set(at, y, z, "porthole")


def berths(ship):
    """The berths under the saloon: four cabins along a carpeted passage, red to port and cyan to starboard, each with its bunk, chest, books
    and a porthole; the bunks stand where the saloon's sunken bays bring the ceiling down."""
    y = HOLD + 1
    for z in range(17, 28):
        for x in both(MID - 2):
            for up in range(y, MAIN):
                ship.put(x, up, z, "stripped_dark_oak_log" if z in (17, 22, 27) else "dark_oak_planks" if up == y else "birch_planks")
        ship.put(MID, y, z, "red_carpet")
    for x in range(8, 21):
        for up in range(y, MAIN):
            if abs(x - MID) > 2 and (x, up, 22) not in ship.cells:
                ship.put(x, up, 22, "dark_oak_planks" if up == y else "birch_planks")
    for x in both(11):                               # the foot of the fore bulkhead, where the chin cuts into the hull's skin
        ship.put(x, y, WELL, "dark_oak_planks")
    for x, side in ((MID - 2, "west"), (MID + 2, "east")):
        for z in (19, 25):
            door(ship, x, y, z, side, "dark_oak")
    for x in both(MID - 4):
        out, into, colour, wall = (x - 1, x + 1, "red", "west") if x < MID else (x + 1, x - 1, "cyan", "east")
        # the fore cabin: a chair by the bunk's head and books along the bulkhead
        bunk(ship, x, y, 20, "south", colour)
        ship.put(x, y, 19, "barrel", facing="up")
        ship.put(x, y + 1, 19, "candle", candles=2)
        ship.put(into, y, 17, "chest", facing="south")
        for up in (0, 1):
            ship.put(x, y + up, 17, "bookshelf")
        ship.put(out - 1 if x < MID else out + 1, y, 19, "dark_oak_stairs", facing=wall)
        ship.put(into, y, 21, "dark_oak_slab", type="top")
        # the after cabin
        bunk(ship, out, y, 26, "north", colour)
        ship.put(out, y, 24, "barrel", facing="up")
        ship.put(out, y + 1, 24, "candle", candles=2)
        ship.put(out, y, 27, "chest", facing="north")
        for up in (0, 1):
            ship.put(x, y + up, 27, "bookshelf")
        for z in (18, 19, 20):
            ship.put(into, y, z, f"{colour}_carpet")
        for z in (24, 25, 26):
            ship.put(x, y, z, f"{colour}_carpet")
            ship.put(into, y, z, f"{colour}_carpet")
        for z in (20, 25):
            ship.put(into, MAIN - 1, z, "lamp", hanging="true")
    for x in both(MID - 7):
        for z in (17, 27):
            ship.set(x, MAIN - 1, z, "porthole")
    for x in both(MID - 1):
        ship.put(x, y, 17, "dark_oak_stairs", facing="north")
    ship.put(MID, y + 1, 17, "cyan_wall_banner", facing="south")
    for z in (20, 25):
        ship.put(MID, MAIN - 1, z, "lamp", hanging="true")
    door(ship, MID, y, LOBBY, "south", "dark_oak")


def lobby(ship):
    """The lobby, with a door, two steps down to a boarding ramp and a rope ladder under each shoulder fin, and the stairs on either side of the way aft.
    The galley lies to port on a brick floor, the laboratory to starboard on a slate one, its bench the parapet of the stairwell."""
    y = MAIN + 1
    for x, side in ((6, "west"), (22, "east")):
        out = x - 1 if side == "west" else x + 1
        ship.set(x, MAIN, 30, "brass")
        for k in (1, 2):
            step = x + k * (out - x)
            ship.set(step, MAIN + 1 - k, 30, "warped_stairs", facing=OPPOSITE[side])
            ship.set(step, MAIN - k, 30, "brass")
        ship.set(x + 3 * (out - x), MAIN - 2, 30, "ramp", facing=side)
        for z in (29, 31):
            for up in (y, y + 1):
                ship.set(x, up, z, "brass")
        door(ship, x, y, 30, side, "dark_oak")
        ladder(ship, out, -1, y, 31, side)                               # beside the steps, down past her keel to the ground
        for z in (29, 32):
            ship.put(out, MAIN + 2, z, "lamp", hanging="true")
        for z in (34, 36):
            ship.set(x, MAIN + 2, z, "porthole")
    for x in (9, 10, 11, 17, 18, 19):
        ship.put(x, y, 29, "dark_oak_stairs", facing="north")
    for x, z in [(x, 30) for x in range(7, 22)] + [(MID, z) for z in (29, 31, 32, 33, 34, 35, 36, 37)] + [(x, z) for x in both(7) for z in (29, 31)]:
        ship.put(x, y, z, "red_carpet")
    ship.put(MID, y + 2, 29, "nameplate", facing="south")
    for x in both(MID - 5):
        ship.put(x, UPPER - 1, 30, "lamp", hanging="true")
        ship.put(x, UPPER - 1, 36, "lamp", hanging="true")
    # the galley: the range under a brick hood, cupboards over it, a table by the after wall and the larder under the stairs
    lay(ship, {(x, z) for x in (8, 9, 10) for z in range(32, 38)}, MAIN, "bricks", replace=True)
    # boards under its bricks and under the laboratory's slate, for the hold's ceiling
    lay(ship, {(x, z) for x in (9, 10, 19) for z in range(32, 38)}, MAIN - 1, "spruce_trapdoor", facing="east", half="top")
    for z, name in ((32, "barrel"), (33, "smoker"), (34, "furnace"), (35, "crafting_table"), (36, "barrel"), (37, "barrel")):
        ship.put(7, y, z, name, **({"facing": "east"} if name != "crafting_table" else {}))
    for z in (32, 36):
        ship.put(7, y + 2, z, "barrel", facing="east")
    for z in (33, 34):
        ship.put(7, y + 2, z, "bricks")
    for x in (9, 10):
        ship.put(x, y, 37, "dark_oak_slab", type="top")
        ship.put(x, y, 36, "spruce_stairs", facing="north")
    ship.put(10, y + 1, 37, "candle", candles=3)
    ship.put(9, y + 1, 37, "minecraft:cake[bites=0]")
    for up, z in ((0, 33), (0, 34), (1, 34)):
        ship.put(11, y + up, z, "barrel", facing="west")
        ship.put(12, y + up, z, "dark_oak_planks")
    # the laboratory: brewing stands and specimens on the benches, and the enchanting table with its books two steps off, as it needs them
    lay(ship, {(x, z) for x in (19, 20) for z in range(32, 38)}, MAIN, "polished_deepslate", replace=True)
    for z in range(32, 37):
        ship.put(21, y, z, "dark_oak_planks" if z % 2 else "barrel", **({} if z % 2 else {"facing": "west"}))
        if z % 2:
            ship.put(21, y + 1, z, "brewing_stand")
    for z, top in ((32, "amethyst_cluster[facing=up,waterlogged=false]"), (33, "brewing_stand"), (34, "candle")):
        ship.put(19, y, z, "dark_oak_planks")
        ship.put(19, y + 1, z, top)
    ship.put(18, y, 35, "enchanting_table")
    for x in range(16, 21):
        for up in (0, 1):
            ship.put(x, y + up, 37, "bookshelf")
    ship.put(20, y, 36, "lectern", facing="north")
    ship.put(21, y, 37, "dark_oak_planks")
    ship.put(21, y + 1, 37, "candle", candles=4)


def winter_garden(ship, hull):
    """The winter garden: beds along both sides under the glazed upper half of the hull, with a flowering hedge behind them. The stair from the
    lobby comes up between them, the one to the observatory climbs the fore wall, and a climber covers the after wall."""
    for x, y, z in sorted(hull.skin):
        if LOBBY < z < ENGINES and y > UPPER and (x, y, z) in ship.cells and x != MID:
            ship.set(x, y, z, "brass" if z == 33 else "canopy")
    y = UPPER + 1
    corners = {(x, z) for x in both(MID - 6) for z in (29, 37)}
    beds = {(x, z) for k in (5, 6) for z in range(29, 38) for x in both(MID - k)} - corners
    lay(ship, {(x, z) for z in range(29, 38) for x in both(MID - 7)} | corners, y, "moss_block")
    garden(ship, beds, y, rim="spruce_trapdoor", blooms=[(8, 30, "cornflower"), (8, 33, "blue_orchid"), (8, 36, "oxeye_daisy"),
                                                         (20, 30, "poppy"), (20, 33, "allium"), (20, 36, "orange_tulip")])
    for x, z in corners:
        ship.put(x, y + 1, z, "flowering_azalea" if z > 30 else "azalea")
    # the potting bench under the climber, two hives, and a bench to sit on under the landing
    ship.put(13, y, 37, "composter")
    ship.put(MID, y, 37, "spruce_planks")
    ship.put(15, y, 37, "barrel", facing="up")
    for x, z in ((17, 37), (16, 37)):
        ship.put(x, y, z, "beehive[facing=north,honey_level=0]")
    ship.put(11, y, 29, "barrel", facing="east")
    ship.put(12, y, 29, "spruce_stairs", facing="north")
    for x in both(MID - 7):
        for z in range(LOBBY + 1, ENGINES):
            if (x, y + 1, z) not in ship.cells:
                ship.put(x, y + 1, z, "flowering_azalea_leaves" if z % 3 == 0 else "azalea_leaves")
    for x, up in [(x, up) for x in range(12, 17) for up in (13, 14, 15)]:
        if up < 15 or abs(x - MID) < 2:
            ship.put(x, up, 37, "flowering_azalea_leaves" if (x + up) % 3 == 0 else "azalea_leaves")
    for z in (33, 36):
        ship.put(MID, 16, z, "chain")
        ship.put(MID, 15, z, "lamp", hanging="true")
    ship.put(12, BACK - 1, 30, "lamp", hanging="true")


def great_hold(ship, hull):
    """The hold, under the lobby and the engines: a carpet from the foot of the stair to the berths, gas cells along both sides, clear floor
    along the port wall, and the bones of a great beast set up as they were found, so that the way aft leads down between its ribs, stores in
    the bays, to the skull at the end."""
    y = HOLD + 1
    for x, z in [(MID, z) for z in range(LOBBY + 1, 36)] + [(x, 35) for x in range(MID + 1, 19)]:
        ship.put(x, y, z, "red_carpet")
    for z in range(29, 47):
        for x in both(MID - 6):
            if (x, MAIN - 1, z) in hull.room:
                if z in (31, 35, 41):
                    ship.set(x - 1 if x < MID else x + 1, MAIN - 1, z, "porthole")
                else:
                    ship.put(x, MAIN - 1, z, "lift")
    for x, up, z in ((9, 0, 29), (10, 0, 29), (9, 1, 29), (9, 0, 30)):
        ship.put(x, y + up, z, "hay", axis="x" if up else "y")
    for z in (29, 30):
        ship.put(19, y, z, "chest", facing="west")
    for z in (31, 32, 33, 34):                       # spare timber, stowed between the stairs and the side
        for up in (0, 1):
            ship.put(19, y + up, z, "spruce_log", axis="z")
    # the beast: a spine under the beams, four pairs of ribs, and the skull at the after end, its snout on the floor
    for z in range(37, 47):
        ship.put(MID, MAIN - 1, z, "bone_block", axis="z")
    for z in (38, 40, 42, 44):
        for x, side in ((MID - 3, "east"), (MID + 3, "west")):
            into = 1 if x < MID else -1
            ship.put(x, y, z, "smooth_quartz_stairs", facing=side, half="top")
            ship.put(x, y + 1, z, "bone_block", axis="y")
            ship.put(x, y + 2, z, "smooth_quartz_stairs", facing=side)
            for k in (1, 2):
                ship.put(x + into * k, MAIN - 1, z, "smooth_quartz_slab", type="top")
    for x in (13, 14, 15):
        ship.put(x, y, 46, "smooth_quartz_stairs", facing="south")
        ship.put(x, y + 1, 47, "bone_block" if x == MID else "black_concrete")
        for at in ((x, y, 47), (x, y + 2, 47), (x, y, 48), (x, y + 1, 48), (x, y + 2, 48)):
            ship.put(*at, "bone_block", axis="z")
    # more barrels on the ledges either side of the skull, and in the bays between the ribs
    for z in (47, 48, 49):
        for x in both(max(x for x, zz in hull.level(y + 1) if zz == z)):
            ship.put(x, y + 1, z, "barrel", facing="west" if x > MID else "east")
    for z in (39, 41, 43):
        for x in both(max(x for x, zz in hull.level(y) if zz == z)):
            for up in (0, 1):
                if (x, y + up, z) not in ship.cells:
                    ship.put(x, y + up, z, "barrel", facing="west" if x > MID else "east")
    for z in (31, 36, 41, 45):
        for x in both(12):
            if (x, MAIN - 1, z) not in ship.cells:
                ship.put(x, MAIN - 1, z, "lamp", hanging="true")


def dress(ship, steam):
    """What she carries outside: lanterns on the ram's side blades, on and under her fins and on the jets' bell, running lights at the fins'
    tips, the wire from the dome's knob to the tail fin, her name and the pennant."""
    for x, colour, side in ((0, "red_light", "west"), (28, "green_light", "east")):
        for z in (42, 58):
            ship.put(x, 10, z, colour)
        ship.put(9 if x == 0 else 19, 16, 13, "nameplate", facing=side)
    for x, y, z in ((9, 10, 8), (3, 10, 41), (4, 10, 54), (10, 12, 58)):
        for at in both(x):
            ship.put(at, y, z, "lantern")
    for z in (35, 41, 54):
        for x in both(4):
            ship.put(x, 8, z, "lamp", hanging="true")
    ship.put(MID, 13, 60, "nameplate", facing="south")
    ship.put(MID, 20, 60, "white_light", facing="south")
    ship.put(MID, 26, 60, "pennant", facing="south")
    ship.put(MID, 23, 25, "brass")
    if not steam:                                    # the twin's funnels stand where the wire would run
        for z in range(26, 57):
            if (MID, 23, z) not in ship.cells:
                ship.put(MID, 23, z, "chain", axis="z")
