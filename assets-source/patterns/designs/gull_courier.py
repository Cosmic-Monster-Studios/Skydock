"""The Gull Courier: a little mail boat in the shape of a seagull, standing on two webbed feet of landing skids.

White wool with a stone-gray back and wings and black wing tips, over a pale stone belly, in the mail's teal along her flanks and across her tail. She
is many a crew's first ship, so she is small, and nothing in her comes from farther off than the Overworld. A crew on a floating island finds andesite
and diorite in plenty, but little sand and often no deepslate at all: that is why her belly is diorite and her tips are black plating. Her body is an
open boat: the deck lies low between the wing roots, under the sky, and her flanks are its bulwarks. A garden bed runs down its port side; to
starboard are a railed pen for one cargo pod and a seat in the sun. The deck is her hold as well: two rows of barrels are sunk in it, lids up, beside
a teal gangway. Forward of it, under her head, is the nook with the bunk, and a ladder up to the cockpit in the head itself: a curved windscreen like
a pair of goggles between two porthole eyes, over a hooked yellow beak. Aft of it a gray hump roofs the engine; a step leads up to the walk past the
engine and to the door in her stern, with the ramp and a rope ladder to the ground under the fan of her tail. She has no balloon: the lift cells hang
in the crown of her head, over the bunk and under the roof of the hump."""
from shipkit import *

MARKS = {"#": ("white_wool", {}), "c": ("polished_diorite", {}), "w": ("white", {}), "T": ("teal", {}), "K": ("black", {}), "G": ("andesite", {}),
         "Y": ("yellow_concrete", {}), "o": ("porthole", {}), "*": ("canopy", {}), "b": ("barrel", {"facing": "up"})}   # the marks in her pictures


def build(steam=False):
    ship = Ship("gull_courier", "scout", (23, 11, 19))
    mid = 11                                            # the column of blocks on her center line
    port, starboard = mid - 2, mid + 2                  # the columns inside her flanks, over her legs
    deck, walk, cockpit = 3, 4, 6                       # the floors: the deck, which is her belly, the walk past the engine, the cockpit
    helm, nape, well, hump, stern = 3, 6, 7, 12, 15     # the rows: helm, back of the head, fore end of the open deck, engine, stern wall

    def picture(y, fore, rows):
        """Draw a layer from a picture of it: one row of marks for each row of blocks, the first at z `fore`, all centered on her."""
        for z, row in enumerate(rows, fore):
            for x, mark in enumerate(row, mid - len(row) // 2):
                if mark not in " .":
                    name, props = MARKS[mark]
                    ship.set(x, y, z, name, **props)

    # Her body from the belly up, with a dot where the crew has room.
    picture(deck, 5, (" ### ",
                      "#bTb#",
                      "cbTbc",
                      "cbTbc",
                      "cbTbc",
                      "cbTbc",
                      "cwwwc",
                      "cwww "))
    picture(4, 4, ("  ###  ",
                   " #...# ",
                   "#.....#",
                   "c.....c",
                   "c.....c",
                   "c.....c",
                   "c.....c",
                   "c.....c",
                   "c....cc",
                   "c....cc",
                   "c....cc",
                   " c.cccc"))
    picture(5, 3, ("  TTT  ",
                   " T...T ",
                   "T.....T",
                   "o.....o",
                   "T.....T",
                   "o.....o",
                   "T.....T",
                   "o.....o",
                   "T.....T",
                   "T.....T",
                   "o.....o",
                   "T.....T",
                   " TTTT. "))
    picture(6, 2, ("  YYY  ",
                   " #TTT# ",
                   " #TTT# ",
                   "##TTT##",
                   "#cc.cc#",
                   "#.....#",
                   "#.....#",
                   "#.....#",
                   "#.....#",
                   "#.....#",
                   "#.....#",
                   "#.....#",
                   "#.....#",
                   " GKKG. "))

    # Her head: the goggles between the porthole eyes, and a teal strap from there to the nape, open to the deck; and the crown.
    picture(7, 2, (" *** ",
                   "*...*",
                   "#...#",
                   "#...#",
                   " #.# "))
    picture(8, 2, (" *** ",
                   "o...o",
                   "T...T",
                   "T...T",
                   " T.T "))
    picture(9, 2, (" ### ",
                   "#...#",
                   "#...#",
                   "#...#",
                   " ### "))
    picture(10, 3, ("###",
                    "###",
                    "###"))

    # The hump over the engine and, behind it, the fan of her tail: the gray of her back runs out to a point there, inside a teal crescent.
    picture(7, hump, (" G.....G ",
                      " G.....G ",
                      " G.....G ",
                      "  GGGGG  ",
                      " #T#G#T# ",
                      "##TTTTT##",
                      " ####### "))
    picture(8, hump, ("GGGGG",
                      "GG.GG",
                      "GGGGG"))

    # Her wings, each row of marks at its distance from the center line, its height and the row of its leading edge: they climb to the elbow and droop
    # to the tip, gray between white edges, swept back and black from the wrist. A single mark joins a column to the one before it.
    wing = ((4, 6, 7, "#"), (4, 7, 7, "#GGGG"), (5, 7, 7, "#"), (5, 8, 6, "#GGG#"), (6, 8, 6, "#"), (6, 9, 6, "#GGG#"), (7, 9, 6, "#"),
            (7, 10, 6, "#GGG#"), (8, 10, 6, "#####"),
            (9, 10, 8, "KKKKK"), (9, 9, 11, "KK"), (10, 9, 10, "KKKK"), (10, 8, 12, "KK"), (11, 8, 12, "KK"))
    for d, y, fore, marks in wing:
        for z, mark in enumerate(marks, fore):
            name, props = MARKS[mark]
            for x in (mid - d, mid + d):
                ship.set(x, y, z, name, **props)

    # Her beak, with its hooked tip, and her legs and toes.
    for y, z in ((6, 1), (5, 1), (5, 0)):
        ship.set(mid, y, z, "yellow_concrete")
    for x in (port, starboard):
        for y in (1, 2):
            ship.put(x, y, 9, "yellow_concrete")
        for toe, z in ((x - 1, 9), (x, 9), (x + 1, 9), (x, 8)):
            ship.put(toe, 0, z, "skid")

    # The engine with its bunker beside the stoker, and the funnel over it. The jets stand right on the engine's outlets: one in the stern wall and
    # one to each side under her rump.
    drive(ship, "steam_engine_small", mid - 1, walk, hump)
    store(ship, "steam", port, deck + 1, hump - 1, facing="east")
    jet(ship, "steam", mid - 1, walk, stern, "south")
    jet(ship, "steam", mid - 2, deck, stern - 1, "west")
    jet(ship, "steam", mid - 1, deck, stern - 1, "east")
    for y, name in ((9, "teal"), (10, "black")):
        for x, z in ((mid, 12), (mid - 1, 13), (mid + 1, 13), (mid, 14)):
            ship.set(x, y, z, name)

    # The ways through her: a ladder from the deck to the cockpit and a rung for a step up to the walk; the door in the stern, and outside it the
    # ramp, with the rope ladder to the ground beside it and a rail on the open side of the doorstep.
    ladder(ship, mid, deck + 1, cockpit, nape, "south")
    ship.put(starboard, walk, hump - 1, "ladder", facing="north")
    door(ship, starboard, walk + 1, stern, "south", "oak")
    ship.put(starboard, walk, stern + 1, "ramp", facing="south")
    ladder(ship, starboard - 1, 0, walk, stern + 1, "south")
    ship.put(starboard + 1, walk + 1, stern, "railing")

    # The cockpit, all windscreen before the helm, with the clamp at the pilot's left hand; and under it the bunk, with room to stand at its foot.
    ship.put(mid, cockpit + 1, helm, "helm")
    ship.put(mid - 1, cockpit + 1, helm, "clamp")
    bunk(ship, mid, deck + 1, nape - 1, "west", "white")

    # The open deck: the garden bed, with a flower in it, and clear floor from there to the bunker for a crafting table; the pod's pen, railed on two
    # sides, with a barrel before it; and a seat in the sun, looking across to the garden.
    garden(ship, plan_box(port, port, nape, well + 2), deck + 1, blooms=((port, well, "oxeye_daisy"),))
    ship.put(starboard, deck + 1, nape, "barrel", facing="west")
    for x, z in ((starboard - 1, well), (starboard, well + 1)):
        ship.put(x, deck + 1, z, "railing")
    ship.put(starboard, deck + 1, well + 2, "seat", facing="west")

    # A lamp on the shelf by the pillow, one over the helm, one over the walk, one on the bulwark by the bunker, one under the bend of each wing and
    # one by the stern door.
    ship.put(mid - 1, deck + 2, 4, "lamp")
    ship.put(port - 1, 7, hump - 1, "lamp")
    for x, y, z in ((mid, cockpit + 3, helm + 1), (starboard, walk + 3, hump + 1), (mid - 7, 9, 8), (mid + 7, 9, 8)):
        ship.put(x, y, z, "lamp", hanging="true")
    ship.put(mid, 6, stern + 1, "lamp", trim=True, hanging="true")

    # Her bell hangs by the ladder and her name under the tail, over the jet; red and green lights by the wing tips and a pennant on the tail.
    ship.put(mid - 1, cockpit, well, "bell", facing="south")
    ship.put(mid - 1, 6, stern + 1, "nameplate", facing="south")
    ship.put(mid - 10, 10, 11, "red_light")
    ship.put(mid + 10, 10, 11, "green_light")
    ship.put(mid, 8, stern + 3, "pennant", facing="south")

    # The lift cells: four in the crown of the head, one over the bunk, three under the roof of the hump.
    crown = [(x, cockpit + 3, z) for x in (mid - 1, mid + 1) for z in (helm, helm + 2)]
    for cell in crown + [(mid, deck + 2, 4), (port, walk + 3, 14), (starboard, walk + 3, 12), (starboard, walk + 3, 14)]:
        ship.put(*cell, "lift")
    return finish(ship)
