"""The Twinfin Skiff: two slim canoe hulls under one deck, and over them a balloon as flat as a surfboard, carried on two tall swept tail fins.

Birch hulls on a dark bottom, with an orange strake under a spruce gunwale, and a spruce keel that sweeps up into the stem and the sternpost;
pale decks on the hulls and a brown one between them. The balloon is white with a broad orange band that runs back into the orange fins, and
has a wooden rim, a wooden stringer down the middle and a notch in its tail for the funnel. The pilot stands at the front of the open deck,
behind a landing of pale boards slung between the bows, and a net leads up to it from the ground, with a lamp on either side and the ship's
bell at the top. Behind the helm are two benches with a planter outside each, then the engine, down in a pit between the hulls under a glazed
house, with its pipes running out to a jet in each stern. A way along either side of the house leads to a terrace with two seats behind it,
and outside each fin is a bench that looks out over the side. A stair beside each planter leads down into a hull: to port the cabin, with two
bunks, a galley and a table, and to starboard the hold, with the stores, a workshop across its after end and clear floor for the crew's own
chests. A garden grows in each bow, with a composter and a barrel beside it."""
from shipkit import *

CX, MID, HULL = 8.5, 8, 3                       # the ship's middle, its middle column, and that of the port hull
HOLD, PIT, DECK = 1, 3, 5                       # where the crew's feet stand: in the hulls, beside the engine, on deck
RIM = 12                                        # the height of the balloon's rim
FRAMES, PORTS = (6, 10, 14, 18), (8, 12, 16)    # the rows of the hulls' frames, and of the portholes between them


def build(steam=False):
    ship = Ship("scout_twinhull", "scout", (17, 20, 27))
    lay_hull(ship)
    fin(ship)
    strut(ship)
    prow_garden(ship)
    mirror(ship)
    deck(ship)
    engine_house(ship)
    bag = lens(ship)
    cabin(ship)
    hold(ship)
    helm_and_benches(ship)
    terrace(ship)
    railings(ship)
    rigging(ship, bag)
    gas(ship, bag.room, 6.0)
    light(ship)
    return finish(ship)


def both(x):
    """A column to port and its fellow to starboard."""
    return x, 16 - x


def lay_hull(ship):
    """The port hull: a slim canoe of birch on a dark bottom, with an orange strake under its spruce gunwale, a spruce keel that sweeps up into the
    stem and the sternpost, frames with a knee under the deck's edge, and the jet in a brass collar under its counter."""
    beam = curve((0, .5), (2.4, .6), (3.6, 1.4), (5.2, 2.1), (7, 2.5), (21, 2.5), (22, 2.3), (23, 1.6), (24.4, .9), (26, .5))      # half of it
    keel = curve((0, 6.8), (1, 4.8), (2.5, 2.6), (4.5, 1.0), (7, .1), (9, 0), (17, 0), (20, .3), (21.5, 1.0), (22.5, 2.3), (23.5, 4.0),
                 (24.6, 5.2), (26, 6.6))
    sheer = curve((0, 9), (1.5, 8.0), (2.5, 7.0), (3.5, 6.5), (4.5, 6.0), (5.4, 5.2), (6.5, 5.0), (22.4, 5.0), (24, 5.9), (26, 7.6))
    hull = Hull(HULL + .5, 0, 26, beam=beam, keel=keel, sheer=sheer, section=4)

    def planking(x, y, z):
        gunwale = math.floor(sheer(z + .5) - .3)
        strake = min(gunwale - 1, math.floor(sheer(z + (1.5 if z < 6 else -.5)) - .3))      # unbroken where the sheer rises
        timber = x == HULL and y + .5 <= max(keel(z + a) for a in (-.5, .5, 1.5)) + .5     # the keel: outside, and as a plank down the floor
        return "spruce" if y >= gunwale or z < 2 or z > 24 or timber else "dark_oak" if y + .5 < keel(z + .5) + 1.1 \
            else "stripped_oak_wood" if z in FRAMES else "orange_concrete" if y >= strake else "birch"
    hull.draw(ship, planking)
    for x, y, z in ((3, 7, 1), (3, 6, 2)):      # the back of the stem, eased by half steps
        ship.set(x, y, z, "spruce_stairs", facing="north")
    ship.set(HULL, 5, 0, "spruce_stairs", facing="south", half="top")
    ship.set(HULL, 8, 0, "brass")
    ship.set(2, 5, 23, "spruce_stairs", facing="east")
    ship.set(4, 5, 23, "spruce_stairs", facing="west")
    lay(ship, hull.level(DECK - 1), DECK - 1, "oak_planks")
    lay(ship, plan_box(0, 0, 6, 20), DECK - 1, "spruce_slab", type="top")
    for z in FRAMES:
        ship.put(0, 3, z, "spruce_stairs", facing="east", half="top")
    for x, z in [(1, z) for z in PORTS] + [(5, 8)]:
        ship.set(x, 2, z, "porthole")
    for x, y in ((2, 3), (4, 3), (3, 2)):
        ship.set(x, y, 22, "brass")
    jet(ship, "steam", HULL, 3, 23, "south", replace=True)
    ship.put(HULL, 2, 23, "rudder")


def fin(ship):
    """The tail fin on the port hull, swept aft right through the balloon's edge: orange cloth behind a wooden spar, with one batten halfway up and
    another where the balloon's rim runs into it, and over that a white stripe and a white tip."""
    lead = (15, 16, 17, 17, 18, 18, 19, 19, 20, 21, 21, 22, 22, 23, 24)       # its first and last row, from the deck up
    trail = (23, 23, 23, 23, 23, 24, 24, 24, 24, 25, 25, 25, 26, 26, 25)
    for i, (first, last) in enumerate(zip(lead, trail)):
        y, tip = DECK + i, i > 11
        for z in range(first, last + 1):
            ship.set(HULL, y, z, "white_wool" if tip else "stripped_oak_wood" if z == first else "stripped_oak_wood[axis=z]" if y in (RIM - 4, RIM)
                     else "white_wool" if y in (RIM + 1, RIM + 2) else "orange_wool")
        if i and not tip and first > lead[i - 1]:
            ship.set(HULL, y, first - 1, "oak_stairs", facing="south")


def strut(ship):
    """The slender raked strut on the port hull that carries the balloon forward, its foot a step back from the garden in the bow."""
    for i in range(6):
        ship.set(HULL, DECK + i, 7 + i, "oak_stairs", facing="south")
        if i:
            ship.set(HULL, DECK + i - 1, 7 + i, "oak_stairs", facing="north", half="top")


def prow_garden(ship):
    """A garden in the port bow, sunk behind the gunwale, out in the sun ahead of the balloon, on boards that are the ceiling of the room below."""
    garden(ship, {(3, 3), (3, 4), (2, 5), (3, 5), (4, 5)}, DECK - 1, blooms=[(3, 3, "orange_tulip"), (2, 5, "oxeye_daisy"), (4, 5, "dandelion")])
    lay(ship, plan_box(2, 4, 5, 5), DECK - 2, "spruce_slab[type=top]")


def deck(ship):
    """The deck between the hulls and the beams that tie them together, the landing of pale boards between the bows with a net beside it to climb
    aboard by, and a stair down into each hull."""
    floor = DECK - 1
    lay(ship, plan_box(6, 10, 6, 21), floor, "spruce_planks")
    for z in FRAMES[1:]:
        lay(ship, plan_box(6, 10, z, z), floor, "stripped_spruce_wood[axis=x]", replace=True)
    for z in (6, 21):
        lay(ship, plan_box(2, 14, z, z), floor, "dark_oak_log[axis=x]", replace=True)
    lay(ship, plan_box(5, 11, 3, 3), floor, "dark_oak_log[axis=x]")
    for x in (7, 8, 9):
        ladder(ship, x, 0, floor, 5, "north", "net")
    lay(ship, plan_box(5, 11, 4, 5), floor, "oak_slab[type=top]")
    for x in both(4):
        flight(ship, x, HOLD, 12, "north", 4, "oak_stairs", under="soffit")


def engine_house(ship):
    """The engine in its pit between the hulls, with steps down to its controls between two lamps and pipes out to both sterns, under a glazed
    house whose roof the funnel rises through, held by a brass hoop at the height of the balloon's rim."""
    ship.clear((6, DECK - 1, 14), (10, DECK - 1, 18))
    lay(ship, plan_box(6, 10, 15, 16) | plan_box(10, 10, 17, 18), PIT - 1, "dark_oak_slab[type=top]")      # the engine's iron bed closes the rest
    lay(ship, plan_box(6, 10, 13, 13), PIT, "dark_oak_planks")
    flight(ship, 7, PIT, 14, "north", 2, wide=3)
    drive(ship, "steam_engine_small", 7, PIT, 16)
    store(ship, "steam", 10, PIT, 16)
    duct(ship, "steam", [(x, 3, 19) for x in range(4, 13)], replace=True)
    for wall, mid, side in zip(both(4), both(HULL), both(2)):      # along the inner wall of each hull, then behind a beam into its stern
        duct(ship, "steam", [(wall, 3, 20), (wall, 3, 21), (mid, 3, 21), (mid, 3, 22)], replace=True)
        for x in (mid, side):
            ship.put(x, 3, 20, "stripped_oak_wood", axis="x")
    for x in both(6):
        ship.put(x, PIT, 14, "barrel", facing="up")
    ship.put(6, PIT + 1, 15, "panel", facing="east")
    for z in (16, 17, 18):
        ship.put(10, PIT + 1, z, "conduit")

    roof(ship, 5, 11, 14, 19, DECK + 2, 1.5, "birch", "hip")
    for y in (DECK, DECK + 1):
        for x in both(5):
            for z in range(14, 20):
                ship.put(x, y, z, "dark_oak_log" if z in (14, 19) else "glass_pane")
        for x in range(6, 11):
            ship.put(x, y, 19, "glass_pane")
    for x in both(6):
        ship.put(x, DECK + 1, 15, "lamp", hanging="true")
    funnel(ship, MID, DECK + 2, 15, 17, "white", "orange_concrete", lip="slim", collar="black")
    for x, z in ((7, 17), (9, 17), (8, 16), (8, 18)):
        ship.set(x, RIM, z, "brass")
        ship.set(x, 15, z, "black")


def lens(ship):
    """The balloon: a flat lens, rounded in front like a surfboard and swept back to the fins, its tail notched for the funnel. It rises by whole
    steps from a wooden rim, in rings that follow its outline: a white edge with a broad band of orange level inside it, and a white back, with a
    wooden stringer down the middle above and below."""
    wide = curve((2.2, .8), (3, 2.2), (4, 4.0), (5, 5.2), (7, 6.7), (10, 7.9), (12.5, 8.45), (17, 8.45), (19.5, 7.7), (22, 6.2), (23, 5.6))
    notch = curve((13.5, 0), (14.2, 1.6), (15.5, 2.55), (18.5, 2.9), (21, 3.7), (23, 4.5))      # half its width, and half the notch's, by the row
    rows = [z / 20 for z in range(44, 461)]
    edge = [(side * wide(z), z) for z in rows for side in (-1, 1)]
    cut = [(side * notch(z), z) for z in rows if z >= 13.5 for side in (-1, 1)]
    plan = {(x, z) for x in range(17) for z in range(2, 23) if notch(z + .5) <= abs(x + .5 - CX) <= wide(z + .5)}

    def layers(x, z):
        """What a column of the balloon is made of, by the height; None is gas."""
        at = (x + .5 - CX, z + .5)
        inward, clear = min(math.dist(at, p) for p in edge), min(math.dist(at, p) for p in cut)
        beside, along = {(x - 1, z), (x + 1, z)} <= plan, {(x, z - 1), (x, z + 1)} <= plan
        if not (beside and along):
            return {RIM: "stripped_oak_wood[axis=z]" if along else "stripped_oak_wood[axis=x]"}      # the rim's grain runs round it
        white, orange = ("white_wool", "orange_wool") if x != MID else ("stripped_oak_wood[axis=z]",) * 2      # the stringer runs through both
        if inward < 2:
            return {RIM: "white_wool", RIM + 1: white if inward < 1.75 else orange}      # above, the white edge is a single cell wide
        if inward < 4.3 or clear < 1.7:
            band = orange if inward < 4.3 else white
            return {RIM - 1: band, RIM: None, RIM + 1: band}
        return {RIM - 2: white, RIM - 1: None, RIM: None, RIM + 1: None, RIM + 2: white}
    skin, room = set(), set()
    for x, z in sorted(plan):
        for y, name in layers(x, z).items():
            if (x, y, z) not in ship.cells:
                (skin if name else room).add((x, y, z))
                if name:
                    ship.put(x, y, z, name)
    return Body(skin, room)


def cabin(ship):
    """The cabin in the port hull: two bunks in the bow with a lantern beyond them, barrels under the stair, a galley along the portholes, lockers
    let into the wall across from it, and a table between benches at the after end, with a shelf of books behind it."""
    bunk(ship, 2, HOLD, 8, "north", "orange")
    bunk(ship, 4, HOLD, 8, "north", "white")
    for x in (2, 4):
        ship.put(x, 2, 6, "candle", candles=2)
    ship.put(3, HOLD, 6, "chest", facing="south")
    ship.put(3, 2, 4, "hull_lantern")
    for x, y, z in ((4, 1, 9), (4, 2, 9), (4, 1, 10)):
        ship.put(x, y, z, "barrel", facing="west")
    ship.put(2, HOLD, 13, "barrel", facing="up")
    ship.put(2, HOLD, 14, "smoker", facing="east")
    ship.put(2, HOLD, 15, "crafting_table")
    for z in (15, 16, 17):
        ship.set(5, 2, z, "barrel", facing="west")
    for z in (18, 19):
        ship.put(2, HOLD, z, "birch_stairs", facing="west")
        ship.put(4, HOLD, z, "birch_stairs", facing="east")
    ship.put(3, HOLD, 19, "spruce_slab", type="top")
    ship.put(3, HOLD, 20, "spruce_planks")
    ship.put(3, 2, 19, "candle", candles=3)
    ship.put(3, 2, 21, "bookshelf")
    for x in (2, 4):
        ship.put(x, 2, 21, "barrel", facing="north")
    for z in range(10, 18):
        ship.put(3, HOLD, z, "orange_carpet")
    for z in (8, 15):
        ship.put(3, 3, z, "lamp", hanging="true")


def hold(ship):
    """The hold in the starboard hull: stores in the bow and under the stair, lockers let into the inner wall, a workshop across the after end,
    and clear floor along both walls in between."""
    for x, y, z in ((12, 1, 7), (12, 2, 7), (12, 1, 9), (12, 2, 9), (12, 1, 10)):
        ship.put(x, y, z, "barrel", facing="east")
    ship.put(13, HOLD, 6, "barrel", facing="south")
    ship.put(14, HOLD, 7, "hay")
    ship.put(14, 2, 7, "hay")
    ship.put(14, HOLD, 8, "hay", axis="z")
    for z in (15, 16, 17):
        ship.set(11, 2, z, "barrel", facing="east")
    ship.put(12, HOLD, 19, "furnace", facing="north")
    ship.put(13, HOLD, 20, "crafting_table")
    ship.put(14, HOLD, 19, "grindstone", facing="north")
    for x in (12, 13, 14):
        ship.put(x, 2, 21, "barrel", facing="north")
    for z in (8, 15):
        ship.put(13, 3, z, "lamp", hanging="true")


def helm_and_benches(ship):
    """The helm at the front of the deck with a chart table and a telegraph beside it, and behind it a carpet between two benches, with a
    planter outside each; a composter and a barrel by the garden in each bow, and the ship's bell where the net comes up."""
    bridge(ship, MID, DECK, 8, telegraph=1, chart=(7, DECK, 8))
    ship.put(MID, DECK, 7, "clamp")
    for x in both(1):
        ship.put(x, DECK, 6, "composter")
        ship.put(x, DECK, 5, "barrel", facing="up")
    for z in (10, 11, 12):
        ship.put(6, DECK, z, "birch_stairs", facing="west")
        ship.put(10, DECK, z, "birch_stairs", facing="east")
        for x in (7, 8, 9):
            ship.put(x, DECK, z, "white_carpet" if x == MID else "orange_carpet")
    for x in both(3):
        garden(ship, plan_box(x, x, 10, 12), DECK, rim="spruce_trapdoor", blooms=[(x, 10, "orange_tulip"), (x, 11, "oxeye_daisy")])
    ship.put(5, DECK, 4, "bell", facing="east")


def terrace(ship):
    """The terrace behind the engine house, two seats at a table looking out over the stern, with the ship's name and two banners below; and
    outside each fin a bench against its foot, looking out over the side, with a barrel at its end."""
    for x in (7, 9):
        ship.put(x, DECK, 20, "seat", facing="south")
        ship.put(x, DECK - 1, 22, "orange_wall_banner", facing="south")
    ship.put(MID, DECK, 20, "barrel", facing="up")
    ship.put(MID, DECK + 1, 20, "candle", candles=3)
    ship.put(MID, DECK - 1, 22, "nameplate", facing="south")
    for x, back in zip(both(2), ("east", "west")):
        for z in (17, 18, 19):
            ship.put(x, DECK, z, "birch_stairs", facing=back)
        ship.put(x, DECK, 20, "barrel", facing="up")
        ship.put(x, DECK + 1, 20, "candle", candles=2)


def railings(ship):
    """Rails round the deck from the barrel in one bow to the barrel in the other, across the front of the landing, and along the wells of the two
    stairs. A block of planks closes the after end of each well, level with the planter beside it, and leaves a way past it, from the benches to
    the side decks and the terrace."""
    around = [(x, z) for x in both(0) for z in range(6, 21)] + [(x, 20) for x in both(1)] + [(x, 21) for x in range(1, 16)]
    wells = [(x, z) for x in both(5) for z in range(10, 13)]
    rails(ship, around + [(x, 3) for x in range(5, 12)] + wells, DECK)
    for x in both(4):
        ship.set(x, DECK, 12, "spruce_planks")


def rigging(ship, bag):
    """The chains that stay the balloon to the frames, the lamps under it and by the net, and the ship's lanterns, running lights, pennants and
    figurehead."""
    under = {(x, z): y for x, y, z in sorted(bag.skin, reverse=True)}      # the balloon's lowest cell of each column
    for x in both(0):
        for z in FRAMES[1:]:
            for y in range(DECK + 1, under[(x, z)]):
                ship.put(x, y, z, "chain")
    for x, z in ((MID, 8), (MID, 12), (2, 14), (14, 14)):
        ship.put(x, under[(x, z)] - 1, z, "lamp", hanging="true")
    ship.put(MID, DECK - 1, 2, "figurehead", design="eagle", facing="north")
    for x in both(6):
        ship.put(x, DECK, 6, "lantern")
        ship.put(x, DECK - 2, 6, "lamp", hanging="true")
    for x, out, side, colour in ((HULL, -1, "west", "red_light"), (16 - HULL, 1, "east", "green_light")):
        ship.put(x, 9, 0, "lantern")
        ship.put(x, 7, 25, "hull_lantern")
        ship.put(x, 19, 26, "pennant")
        ship.put(x + 3 * out, RIM + 1, 13, colour)
        ship.put(x + 3 * out, DECK - 1, 5, colour, facing=side)
