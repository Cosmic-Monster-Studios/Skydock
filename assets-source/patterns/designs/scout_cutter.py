"""The Windward Cutter: a little sky-sloop under one striped cigar of a balloon.

Spruce over a dark oak bottom, with a pale oak gunwale that sweeps up to a quarterdeck, and teal and white overhead. Planter boxes run down both
sides of the waist, out in the light past the balloon, two lamps hang under it before the helm, and a rope ladder down each side of the bow leads
up from the ground. A hatch between the two short stairs leads down to the cabin in the hold, with a bunk, a bench, a teal rug and the stores,
and through a door to the small steam engine under the quarterdeck. Its funnel comes up behind the helm, clear of the balloon, with a kitchen
garden behind it at the stern, and the ship's name hangs on the transom over the rudder."""
from shipkit import *


def build(steam=False):
    ship = Ship("scout_cutter", "scout", (11, 19, 26))
    cx, hold, deck, quarter, aft = 5.5, 1, 5, 7, 15    # the floors: the hold, the main deck and, from row 15 aft, the quarterdeck

    # The hull: a raked stem, a sheer that sweeps up to the quarterdeck, a tucked-up stern with a flat transom.
    hull = Hull(cx, 2, 25, beam=curve((2, .5), (5, 3.0), (10, 5.0), (16, 5.5), (21, 4.9), (25, 3.9)),
                keel=curve((2, 5.6), (3.5, 3), (6, 1.1), (10, 0), (17, 0), (21, .9), (25, 3.0)),
                sheer=curve((2, 8), (6, 7), (13.5, 7), (15, 8.9), (25, 9)), section=curve((2, 1.4), (9, 2.4), (17, 2.8), (25, 2.2)))

    def planking(x, y, z):
        gunwale = math.floor(hull.sheer(z + .5) - .3)
        return "dark_oak" if y < 2 or y == gunwale - 2 else "stripped_oak" if y >= gunwale else "spruce"
    hull.draw(ship, planking)
    ship.set(5, 4, 2, "spruce_stairs", facing="south", half="top")      # the stem rakes back under its dark band by half steps
    hull.floor(ship, hold, "spruce_planks")
    hull.floor(ship, deck, "spruce_planks", lambda x, z: z <= aft)
    hull.floor(ship, quarter, "spruce_planks", lambda x, z: z >= aft)
    hull.bulkhead(ship, aft, hold + 1, quarter - 1, "dark_oak_planks")
    hull.ports(ship, 4, (9, 12))

    # The balloon, forward of the funnel, on four posts, with a tail of three fins.
    bag = balloon(ship, cx, 13.5, 0, 17, 3.5, hoops((4, 12), "stripped_oak_wood", gores(cx, 13.5, "white_wool", "cyan_wool", n=12)), blunt=2.5,
                  nose=.45)
    fins(ship, 5, 13, range(12, 17), curve((12, 4), (15, 5.4)), "cyan_wool", tip="stripped_oak_wood")
    for x in (2, 8):
        mast(ship, x, 7, 6)
        mast(ship, x, 6, 12)

    # The engine room under the quarterdeck: the engine behind its bulkhead door, the bunker beside its controls, a pipe to the stern jet and
    # to the jet in each quarter that swings her round.
    outlets = drive(ship, "steam_engine_small", 4, 2, 18)
    store(ship, "steam", 2, 2, 17)
    door(ship, 3, 2, aft, "south", "dark_oak")
    plumb(ship, "steam", outlets, [(5, 3, 24, "south"), (2, 3, 21, "west"), (8, 3, 21, "east")], inside=hull.body.room)
    funnel(ship, 5, quarter, 11, 19, lip="slim")

    # The cabin in the hold.
    ladder(ship, 5, 2, deck, 14, "north")
    bunk(ship, 2, 2, 12, "north", "cyan")
    ship.put(8, 2, 11, "crafting_table")
    ship.put(8, 2, 12, "furnace", facing="west")
    for x, y, z in ((8, 2, 13), (8, 3, 13), (4, 2, 7), (6, 2, 7), (5, 2, 7)):
        ship.put(x, y, z, "barrel", facing="west" if x == 8 else "south")
    ship.put(5, 4, 10, "lamp", hanging="true")
    lay(ship, plan_box(4, 6, 10, 12), 2, "cyan_carpet")

    # The waist: stairs up to the quarterdeck, planters along the gunwales, a lamp on either side under the balloon's after hoop, the clamp and
    # the bowsprit with its lamp.
    flight(ship, 2, 6, 13, "south", 2, wide=2, under="spruce_planks")
    flight(ship, 9, 6, 13, "south", 2, wide=2, under="spruce_planks")
    for side in (0, 1):
        bed = {(hull.side(6, z) + 1, z) for z in range(7, 13)}
        garden(ship, {(10 - x, z) for x, z in bed} if side else bed, 6, rim="spruce_trapdoor")
    for x in (3, 7):
        ship.put(x, 10, 12, "lamp", hanging="true")
    ship.put(5, 6, 5, "clamp")
    for z in range(0, 4):
        ship.put(5, 8, z, "log", axis="z")
    ship.put(5, 7, 0, "lamp", hanging="true")
    ship.put(5, 7, 1, "figurehead", design="eagle")

    # The quarterdeck: the helm at its fore edge, a kitchen garden aft of the funnel, rails and lights, and the nameplate and the rudder astern.
    bridge(ship, 5, 8, aft, telegraph=1)
    garden(ship, plan_box(4, 6, 21, 22), 8, rim="spruce_trapdoor")
    ship.put(2, 8, 22, "composter")
    ship.put(8, 8, 22, "barrel", facing="up")
    ship.put(0, 9, aft, "red_light")
    ship.put(10, 9, aft, "green_light")
    ship.put(5, 6, 25, "nameplate", facing="south")
    ship.put(5, 5, 25, "rudder")
    for x in (3, 7):
        ship.put(x, 9, 24, "hull_lantern")
    ship.put(5, 9, 24, "flag")
    hull.ladder(ship, 5)
    hull.rail(ship)
    rails(ship, [(x, aft) for x in (3, 4, 7)], 8)

    gas(ship, bag.room, 6.0)
    light(ship)
    return finish(ship)
