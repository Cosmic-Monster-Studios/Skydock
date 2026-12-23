# Shipyard guide

Skydock's NeoForge 1.21.1 build lets you create an airship from a dock controller or assemble one of the built-in patterns. Fabric support is planned for a future release and is not available yet.

## Start a custom ship

1. Place a dock controller facing the way the bow should point; the controller faces the direction you look, and its outline extends behind it, toward you. The outline must be clear first: no solid blocks or fluids, and no overlap with another berth or a launched ship. Plants are cleared for you. The preview outline turns red where a controller cannot go. Build within the outline. Keep the hull separate from terrain. Scaffolding may support construction because it is excluded from the ship.
2. Connect every included block face-to-face to one helm. A ship needs exactly one helm.
3. Add lift cells, envelopes and engines. A lift cell contributes lift and structural capacity; a connected cluster can grow in any direction without breaking its visual form. An Aether Envelope gives 1,500 kg of lift for 2 kg and supports structure as one lift cell does, but it never merges with lift cells and is fragile.
4. Open the controller's **Manual** tab, choose **Inspect ship**, correct any reported issue, then choose **Launch ship**.

The four dock tiers are Scout, Brig, Cruiser, and Dreadnought. Their envelopes and block caps are shown in the main [README](../README.md#build-your-first-airship).

## Engines and fuel

Engines are built from part blocks around an engine controller and form into one large engine. The part blocks are casing, working parts and outlets, one set for each of three eras: steam, turbine and aether.

| Engine | Controller | Size (x × y × z) | Thrust (Brass Engine = 1) | Fuel |
| --- | --- | --- | --- | --- |
| Small Steam Engine | Steam Engine Controls | 4 × 4 × 3 | 2.0 | Furnace fuel |
| Medium Steam Engine | Steam Engine Controls | 7 × 6 × 4 | 3.5 | Furnace fuel |
| Medium Turbine Engine | Turbine Engine Controls | 7 × 5 × 4 | 4.5 | Fuel oil |
| Large Turbine Engine | Turbine Engine Controls | 11 × 6 × 5 | 7.0 | Fuel oil |
| Large Aether Drive | Aether Engine Breech | 9 × 8 × 7 | 11.0 | Aether crystals |

Place the controller and right-click it to open the engine screen and show a ghost of the parts still to place; right-click again to hide the ghost. Sneak and use it, with both hands empty, to cycle through the era's sizes without opening the screen; the first cycle starts from the size that is not the nearest to what you have built. Holding an item, a right-click still opens the controller and toggles the ghost, as a chest opens. Placing the last missing part forms the engine; where two sizes fit the larger forms. The Shipwright's Hammer used on the controller checks the shape and says what it still lacks, and re-forms an engine aboard a ship. Breaking any block of a formed engine unforms it. For a formed engine the screen shows its name, the ship's output aboard, fuel time at full throttle, a nozzle line (zero until nozzle blocks exist), a fuel bar and the fuel slots or oil level; for an unformed controller, the nearest engine and the parts it still lacks.

Steam engines burn furnace fuel in five slots, and Fuel Bunkers feed them. Turbines burn fuel oil from other mods: each holds 8,000 mB in its own tank and draws from **Oil Tanks** (32,000 mB of one oil each) aboard the ship, whose sight glass shows the level and which read out their oil and amount when used with anything but a bucket; pipes fill an Oil Tank from any side, and a turbine or its formed body on any face but the engine's south face. Packs add oils with `#skydock:fuel_oil` and `skydock_fuel_oils`. A pack with no fuel oil never burns a turbine, and a design with turbine engine controls is hidden and replaced by its steam twin where a pattern names one. An aether drive burns aether crystals in six breech slots, and a **Crystal Rack** (18 slots) feeds it. Hoppers and item pipes feed a steam engine's or aether drive's slots through its controller or formed body on any face but the engine's south face, and a Crystal Rack from any side. Crystals grow on Budding Aether, found in outcrops on high ground, at Y 192 or above under open sky; the `skydockAetherGrowth` game rule sets the rate. Fuel is covered in more detail in the [README](../README.md#engines).

A sky harbour's Fuel Pump tops steam engines, turbines and Oil Tanks up for reputation, each to 20 minutes at full load. Pumped fuel goes into the ship's stores like any other, so an Oil Tank drains it as usual. The pump never sells aether crystals; they must be mined.

Aboard a ship an engine's glow follows the ship's fuel state, and its smoke rises up an open uptake or funnel and leaves from the mouth.

The four single-block engines (Brass Engine, Compound Engine, Turbine Engine and Aether Drive) are the old-style engines. They still fly, burn and save as before in existing ships and patterns, and `/give` still makes them, but they are no longer crafted, sold or found in crates, and they are hidden from the creative tab and recipe viewers; the dock screen marks a design that uses one. Crates and the cargo shop give the new engine controls in their place.

Engines burn fuel in proportion to their load, the larger of the throttle and 35 % of the steering input. Full throttle burns at the full rate; 10 % throttle makes the same fuel last ten times longer.

Use an engine controller, or an old-style engine, to open its fuel and instruments screen.

A **Fuel Bunker** holds nine slots of furnace fuel, filled by hand, hopper or other automation; nothing else goes in. Its screen shows the furnace burn time it holds, and the gauge on its face shows the ship's fuel time against 20 minutes. Steam engines and the old-style engines draw from the ship's bunkers when their own slots run dry, with their own efficiency, so one hopper line can feed them all; an old-style engine's screen shows how many bunkers feed it ("Fed by 3 bunkers", or "Fed by 1 bunker"), and the HUD fuel time and the bunker gauge count bunker fuel. A crash that breaks a bunker drops its contents, and redocking and launching carry them. The Shipwright's Hammer never takes repair materials from engines or bunkers.

## Ducts and jets

A multiblock engine pushes only through **jets**. Ducts carry its thrust from the engine's outlets to the jets, and each era has its own: a **Steam Pipe** and **Steam Jet** for steam engines, an **Exhaust Trunk** and **Exhaust Jet** for turbines, an **Aether Conduit** and **Aether Jet** for the Aether Drive. A duct or jet of another era does not connect. The four old-style engines still push directly and need none of this.

| Block | Recipe |
| --- | --- |
| Steam Pipe | Six iron ingots around two white wool and a copper ingot, makes 6 |
| Exhaust Trunk | Six iron ingots around two iron bars, makes 6 (only in packs with fuel oil) |
| Aether Conduit | Four copper ingots, four glass panes and an aether crystal, makes 6 |
| Steam Jet | Five iron ingots and a Steam Pipe |
| Exhaust Jet | Five iron ingots and an Exhaust Trunk (only in packs with fuel oil) |
| Aether Jet | Five copper ingots, an Aether Conduit and an aether crystal |

Lay ducts face to face from an outlet and end each run in a jet. A jet passes at most 2 thrust (steam), 3 (exhaust) or 4 (aether), so a ship wants several, and one network can serve more than one engine. A jet must blow into open air: a jet whose nozzle faces a hull block is blocked and does nothing. The Aether Conduit's glass glows while its network is live.

What a jet does depends on the way its nozzle points:

- **Aft** jets drive the ship ahead. **Fore** jets reverse it. With no fore jets, a ship backs up at half power through its aft jets.
- **Sideways** jets slide the ship (**Q** and **E**). A side jet off-centre, at least a quarter of the hull's length from its middle, also turns it.
- **Down** jets lift the ship. Four of them let a ship that is a little too heavy to float hover while it is held, and their plumes show while they do.
- **Up** jets speed the descent under **Shift**.

Jets glow and plume with the engine's output. The helm's dial draws a small hull with a mark for each job its jets do, and the engine screen's nozzle line counts the jets it reaches as main, reverse, side, lift and trim, warns of jets blowing into the hull and says when the engine reaches none.

## Handling parts

Handling parts are optional blocks that change how a ship turns and settles. A ship without them handles exactly as before.

| Block | Recipe | Effect |
| --- | --- | --- |
| Rudder Fin | Two planks, two wool and an iron ingot, makes 2 | Each adds 15 % to the turn rate, up to four. The full effect comes at 4 blocks/second and a quarter of it at rest. No ship turns faster than 3°/tick. |
| Stabiliser | Four iron bars, two gold ingots, two redstone and a compass, makes 1 | Authority is stabilisers × 25,000 kg ÷ mass, up to 1. At full authority sideways drift damping doubles (12 % to 24 % per tick), the bow settles faster and steering is a little quicker. |

A Rudder Fin weighs 15 kg and a Stabiliser 40 kg. Rudder Fins are mined with an axe and Stabilisers with a pickaxe. They sit in `#skydock:rudders` and `#skydock:stabilisers`.

## Patterns and resources

Each dock offers three patterns appropriate to its tier: a cutter, twin-hull ship, and hauler. Across the four dock tiers, the shipyard offers twelve built-in patterns, fitted with multiblock engines, ducts and jets. Packs without fuel oil also get steam twins: Meridian Clipper (Steam), Cloudsplitter (Steam) and Grand Caravan (Steam), the Clipper Freighter (Steam), the Zephyr Yacht (Steam), the Lifeline Tender (Steam), the Horizon Surveyor (Steam), the Ironclad Monitor (Steam), the Bastion (Steam) and the Dragonfly (Steam). In a pack with no fuel-oil mod, each turbine design is listed as its steam twin instead, with steam engines in place of the turbines. The mod also ships free designs, each listed after the three built-ins of its tier. Every design flies on one of the multiblock engines, with its ducts, jets and fuel store aboard. The shipped designs are:

- **Gull Courier** (Scout): a one-pod runner that lands and moors on its skids.
- **Lantern Moth** (Scout): a night explorer on envelope wings, with searchlights and running lights.
- **Zephyr Yacht** (Brig): a glass-roofed luxury cruiser.
- **Prospector** (Brig): a mining barge that lands at the dig on six skids.
- **Lifeline Tender** (Cruiser): a rescue ship whose side and stern nets catch drifting pods.
- **Horizon Surveyor** (Cruiser): a long-range explorer with two oil tanks; its steam twin feeds three bunkers from one hopper line.
- **Nomad Ark** (Dreadnought): a flying homestead; till and sow its dirt fields in the berth or in flight, and empty the pens before using a Warp Anchor.
- **Celestial Liner** (Dreadnought): a passenger liner with a canopy-glass promenade and a ballroom.
- **Ironclad Monitor** (Cruiser, shop: Commodore, 1,800): a low gunship in full armour with four cannons.
- **Bastion** (Dreadnought, shop: Admiral, 5,000): a flagship in full armour with twelve cannons in four batteries.
- **Dragonfly** (Scout, race prize): a slim turbine racer, the prize for a first gold race medal and never sold.
- **Corsair** (Brig, pirate prize): a sleek steam pirate hunter with a cannon on each beam, the prize for the first pirate you help sink and never sold.

The pirate hulls (the Magpie, Black Kestrel, Grim Albatross and Leviathan) are never buildable: no dock lists them, no crate or shop unlocks them, and only the server spawns them.

The Nomad Ark's crops grow in flight, and can be planted and tended there (see [Gardens](#gardens)). Its build takes over five minutes, and snow or a fire from lightning inside the berth stops it as any stray block would, so build it in clear weather, where it does not snow. A datapack change to `#skydock:ship_garden` reaches a flying ship's garden at its next hull change.

Beds and bunks aboard these designs work only while the ship stands in its berth.

Datapacks can add patterns or replace built-ins; the dock interface shows three at a time, and the ◀ ▶ buttons page through the rest.

Choose a pattern in the dock interface. Put its resources in storage touching the controller: chests, barrels, shulker boxes, or [other mods' storage](../README.md#storage-aboard). A double chest counts whole when either half touches. The dock removes the full cost only when that storage can supply every requirement; otherwise it takes nothing. A player in Creative mode assembles for free, with nothing taken from storage. Mobs do not spawn naturally inside an assembling ship. Wild monsters and bats in the footprint are removed, other wild mobs are set down just outside it, and loose items, experience and spent projectiles are ignored, so the build keeps going. Players, pets, villagers, vehicles and mobs that are named, leashed, ridden or otherwise kept still pause it until they move out. Built-in patterns light their covered floors with brass lanterns that are part of the hull, not decorations.

The decoration toggle controls the ten cosmetic blocks: brass lantern, canvas awning, timber railing, signal flag, brass conduit, speed pennant, running light, nameplate, ship's bell, and figurehead. When included, they add neither weight nor structural lift demand and they provide no lift. They still use a position in the dock's filled-block cap.

The pattern screen has a 3D preview: drag to orbit it, use the mouse wheel to zoom, and press **R** to reset the view. Its materials list shows both the available and required counts; scroll it to inspect the complete cost. Changing the decoration toggle refreshes the preview and material list. The figures give Lifters (the lift cells and envelopes aboard), turn rate (degrees per second at speed), climb rate (blocks per second at full climb, negative when the design would sink), guns and armour.

Before starting, clear the full pattern footprint. Assembly places the ship in stages with particles marking its progress. Cancelling an assembly returns materials owned by its build journal. Once it completes, use the **Launch ship** footer to launch the finished craft. If a datapack reload removes the pattern of an assembly in progress, the assembly is cancelled and its materials are returned.

Patterns build correctly in a dock facing any direction: they are stored facing north and turned with the dock.

### Save your own design

An operator can save a hull built in a dock as a pattern with `/skydock blueprint export <controller x y z> <name>`. The hull must pass **Inspect ship**. The name uses 1 to 32 lowercase letters, digits and underscores. The pattern is written to the world's `skydock_saved` datapack; the first time, run `/datapack enable "file/skydock_saved"`, then `/reload`. It then appears with the other patterns of the dock's tier and builds in any dock of that tier. Container contents, engine fuel and bunker fuel are not saved. The file format is described in the [README](../README.md#ship-patterns).

## Devices and controls

Use the helm, mooring clamp, and crew seat normally for their quick action. Sneak and use any of them to open its device screen. Sneak and use a lift cell to view its connected cluster and total lift. Any permitted crew member can use the engine telegraph's upper half to ring ahead and its lower half to ring astern, from anywhere aboard and with nobody at the helm; sneak and use it to read it. Use a ship's bell to ring it, aboard a flying ship or where it stands in the world; sneak and use it to open its screen, which aboard has a **Ring the bell** button. The ring is heard 64 blocks away, and a ship rings at most once a second however many bells it carries (a bell in the world, once a second on its own); every player who can see the bell sees it swing. Redstone does not ring it. A figurehead is a decoration for the bow with three designs, an eagle, a dragon and an automaton; use it to change the design, aboard too, and place it from the deck looking out over the bow, where its figure overhangs by up to a block. The instrument panel's four dials (speed, a rolling altitude counter, fuel endurance and a compass heading) read the ship for every crew member, need no use, and rest at zero when docked. Sneak and use an Aether Cannon to see its charges; use it with Aether Charges in hand to load it, aboard or in the world (a hopper loads it too). Use a cannon aboard with nothing else to do to man it like a seat: you stand one block behind it, and that cell and the one above it must be clear; your view aims the barrel within its arc, and **R** stands down. A gunner fires with the attack button or **G**. Each cannon reloads in 2 seconds, and a cannon with no charge loaded says so on the action bar. Its barrel glass glows while it holds a charge.

A **Chart Table** (a cartography table under a compass between two copper ingots; 30 kg) holds a ship's chart. Breaking it keeps the chart: the dropped table carries it, so a replaced table has the same map. Use it, in a berth or aboard, to open its chart; laying out and flying a route is described under **Routes** in [Build your first airship](../README.md#build-your-first-airship).

At the helm, **W/S** applies forward or reverse thrust, **A/D** turns, and **Space/Shift** climbs or descends. The mouse wheel and **Up**/**Down** ring the engine telegraph, **Sprint** (Ctrl) with the wheel or **=**/**-** zooms the ship view, seated crew zoom with the wheel in the ship view, and the number keys still pick hotbar slots. Press **C** for cruise and **R** to release the helm while remaining in first-person. **B** glides into the berth, up to a Mooring Post or onto landing skids, and at the berth a second **B** redocks (see Docking). **G** at the helm fires every loaded cannon nobody mans whose arc covers where you look, at the first creature, terrain or hull along your view within 128 blocks (or 64 blocks out). During cruise, **W/S** changes speed and **A/D** steers; press **C** anywhere aboard to stop cruising. **H** toggles altitude hold (Space/Shift then move the target height) and **J** toggles heading lock (the heading snaps to 15° and A/D move it); both persist after you release the helm and switch off on a collision. The HUD shows gauges at the right edge of the screen (at the left, under the text, while a scoreboard sidebar shows; on short screens the text drops lines to keep clear of the gauges): the telegraph dial, speed, altitude, climb, fuel left and a compass tape. The text keeps the distance, bearing, height difference and yaw error to your berth, the nearest cargo pad, the holds, an obstruction warning and the control hints. Seated crew see the gauges without control hints (a gunner sees the fire keys), and crew standing aboard see the speed and altitude gauges. A crew seat can be used to sit and **R** gets up.

The dock's Manual tab has a name field at the top. Type a name of up to 32 characters and press Enter or **Name ship** to send it, before or after launch; a launched ship from that dock takes the new name at once. Names are filtered like sign text, and a name the filter hides is refused. An empty field clears the name. The helm HUD title and `/skydock status` show it.

The mooring clamp secures a ship within five blocks of its reserved berth, resting on landing skids, or with a hull block within four blocks of a Mooring Post below 1.6 blocks/second, and releases it anywhere. Securing it stops movement, cruise and the telegraph.

Riveted plating is a structural 15 kg hull block. Use a dye of white, black, red, blue, green, yellow or cyan (teal) on it to paint it, one dye per plate (Creative spends none), and a sponge to strip it back to brass; a dye of the colour it already has does nothing and is not spent. This works in the world and aboard a launched ship, and the hammer restores lost plates in the colour they launched with.

Rope nets and rope ladders are structural 3 kg rigging, not decorations, and can be climbed aboard a ship in flight. A rope ladder hangs from the rope ladder or block above it or against the wall behind it, and falls away when it has none of them; a net needs no support.

### Glass and lights

The **Brass Porthole** is a full 10 kg hull block with a round window on every side. **Canopy Glass** comes as a block, slab and stairs; it is toughened, so it survives bumps that break vanilla glass, and lets you see in and out aboard a launched ship, in the dock preview and in the world, with touching canopy pieces hiding the faces between them. A **Searchlight** is a 30 kg lamp on a turning mount that faces the way you face when you place it; use it to switch it on or off. The pilot aims every searchlight on the ship by looking, within 35° of where each lamp faces, and with nobody at the helm it points 20° below its facing. Its lens glows while it is lit. A lit searchlight throws a beam up to 64 blocks to the first block or hull it meets, glass included, so mount searchlights outside a canopy; a pool of light shows where it lands. The beam is faint by day and bright at night or under cover, and only the 8 nearest lit searchlights draw theirs. The light is only drawn: it neither stops mobs spawning nor brightens the world. A **Running Light** is a small domed lamp that hangs on any face; use it to cycle red, green and white. At night, or wherever the sky light at it is 7 or less, every running light glows and blinks together, one second on and half a second off, the same for every player; by day it shows an unlit coloured lens. It is a decoration: it adds no mass, counts toward the block cap and follows the decoration toggle. Recipes: four portholes from four copper ingots round a glass pane; four Canopy Glass from four glass round an amethyst shard; six slabs from three Canopy Glass in a row; four stairs from six Canopy Glass in a stair shape; a searchlight from three copper ingots over glass, glowstone and glass, with redstone below; two running lights from a glass pane over copper, glowstone dust and copper.

### Gardens

Aboard a launched ship you may operate, moored or flying, use seeds on farmland to plant them, an empty hand or almost any item on a ripe crop to pick it, bone meal on a growing crop to feed it, and a hoe on dirt, grass or a dirt path to till it. A picked crop replants itself for one seed out of the harvest. This covers wheat, carrots, potatoes, beetroots, nether wart (on soul sand) and sweet berries (on dirt, grass or farmland).

Each crop you plant weighs 10 kg, counts as one structural block and one place in the dock's block cap, and must fit inside the dock's space. Beds keep the moisture they had at launch, so a garden needs no water aboard, but a bed tilled in flight stays dry and its crops take more than twice as long. For moist beds, water them in the berth, drain the water, because a ship with water in it will not launch, and launch within about 3 minutes. The `skydockShipGardens` gamerule turns growth and gardening off.

## Landing gear

Fit **Landing Skids** as the lowest blocks of the hull. Come down on them gently (at most 5 blocks/second down and 2 across, nothing but skids touching) and the ship lands without damage; it skims slowly when it has lift to spare and lifts off on climb. A landed ship can be clamped where it rests, as can one beside a Mooring Post or near its berth.

**Boarding Ramps** run a gangway of up to 12 treads out and down the way they face whenever the ship moors or is summoned. A gangway stops short of terrain, ships and creatures (not dropped items) and stays up if its end would rest on nothing. Taking the helm, releasing the clamp or redocking stows it; launching leaves it up. Someone standing on a ramp holds the unmooring for up to 3 seconds, with a chime and RAMP OCCUPIED at the helm; if the ramp clears in that time the ship casts off, otherwise the helm or clamp is refused and can be tried again. A creature on a ramp stops a redock.

## Repair

Use a **Shipwright's Hammer** (three iron ingots and two sticks, set diagonally: ingots at top middle, top right and middle right; sticks at middle and bottom left) aboard a ship you may operate, within 8 blocks of the hull. Each use restores up to 16 missing blocks, nearest first, to the hull recorded at launch. Every block costs as many of its item as it drops (a double slab costs two, four candles four), taken from storage aboard ([other mods' included](../README.md#storage-aboard)) and then from your inventory, and one point of the hammer's 250 durability. An item that holds something, such as a loaded shulker box, is never used. Blocks without an item form, places already filled, and places a creature stands in are skipped. Restored containers start empty, and crops, composters, hives and cauldrons come back unripe or empty. A popped aether envelope is restored like any other lost block, for one envelope. The hammer on a dented Armour Plate aboard mends one dent for one iron ingot from your inventory (free in Creative) instead of restoring blocks, and the fourth cannon hit breaks the plate. A sky harbour's Repair Gantry restores the whole hull at once on the hammer's terms, plus a labour fee of 1 reputation per block restored (at least 2).

## Damage

A crash faster than 3 blocks/second crushes the hull inward from the blocks that touched. The blow is half the ship's mass times the square of its speed over 3 blocks/second, and every 4,000 joules break one point of block hardness, so a slow bump breaks nothing and a heavy ship at full speed loses a whole bow section, up to 200 blocks. The energy alone decides what breaks, so a heavy ship grinds through iron at a speed where a scout only scuffs it. A block the energy left cannot pay for holds and shields what is behind it; armour plate costs four times its hardness. Two ships that meet share the blow equally. Creatures in a ship's path are hurt by its speed and, more gently, its mass. A weapon's shot spends its damage the same way on the cells nearest its hit: the deck cannon does 6 points to at most three cells, and puts one dent in an armour plate. Nothing is stored for a damaged block: it is either broken or whole, and a broken one is put back with the Shipwright's Hammer. The helm never breaks; a ship without enough lift sinks, and one without engines drifts. With `/gamerule skydockTerrainDamage true` a player's ship also breaks the soft terrain it crashes into (leaves, glass, wool, planks, dirt), and flies on, slower, if that clears its way. Explosions strike ships too: TNT or a creeper beside a hull breaks the cells nearest it, fewer the farther off it went, dents armour close by, and shoves a flying ship away, a scout hard and a dreadnought barely. The main README gives the datapack keys under "Datapacks".

## Summoning

Bind a **Warp Anchor** (ender pearl in a ring of four copper ingots, echo shard below) by using it on your dock controller or on a hull block of your launched ship (devices such as the helm still work with it in hand). Activate it anywhere in that dimension to warp the ship launched from that dock in beside you, stopped and moored. It needs open space near you, will not move a ship with anyone aboard, has 64 uses and a one-minute recharge. The ship keeps its berth and can redock there as usual. A summoned ship lowers its boarding ramps at the new spot, and a creature on a ramp counts as aboard.

## Docking

To redock, return within four blocks of the destination berth center, align within ten degrees of that dock's facing, and slow below 1.6 blocks per second. The HUD's berth line reads "Ready to redock" when all three hold. Stand near the controller and select **Redock ship**, or redock from the helm at the end of a glide. The berth must be clear and at least as large as the ship's current tier.

**B** at the helm glides the last blocks in. Within 12 blocks of your berth, within 45° of its heading, below 4 blocks/second and within 2 blocks of its centre line (any offset if side jets can slide it), the ship glides in at up to 1.5 blocks/second, then 0.3 blocks/second in the last block, and holds once the redock rules hold. **B** again redocks from the helm, but a press in the first half second of the hold is ignored, so a double tap cannot redock; you must be able to manage the dock. With the bow or stern pointing at a Mooring Post within 24 blocks (any direction if side jets can slide it) and within 3 blocks of its height, the ship glides up to it, stops with its nearest block 1.5 blocks from the post, and moors with its clamp. With landing skids within 24 blocks of dry ground, it descends at up to 1 block/second and moors on touchdown. Without a clamp aboard the ship holds at the post or rests on its skids unmoored. The glide ends on steering, thrust, climb or slide, a telegraph step, turning cruise, altitude hold or heading lock on or off, **B** (except during the berth hold, where it redocks), a collision, a touchdown on skids, arriving at the post and mooring there, any mooring or redock, running out of fuel during a berth or post glide, the post being broken, a summon, two minutes, or the pilot leaving the game; as with cruise, it also ends when crew leave the game with no one else aboard, or when no player has been aboard or within 64 blocks for 30 seconds. The dial reads GLIDE meanwhile.

A translucent ghost of the hull shows where a glide would leave the ship. When **B** would start a glide, the ghost shows where that glide goes. Otherwise, within 48 blocks of your berth (measured flat, so height does not count) it sits in the berth; failing that it stands beside the nearest Mooring Post within 24 blocks, or, with landing skids, on the ground below the ship while you are slower than 4 blocks/second. The ghost is cyan, and a berth ghost turns green when the redock rules hold. Only one ghost shows at a time, and a running glide shows the ghost of where it is going. Only the pilot and seated crew see it, and none shows while the ship is moored. Translucent blocks such as stained glass and ice, and animated blocks drawn by their own renderer (chests, for example), are left out of the ghost; plain glass, leaves, iron bars and other cutout blocks show in it. A dashed line with pulsing chevrons points the way in: from the helm to the same spot in the berth while you are within 48 blocks of it, and from the hull block nearest a Mooring Post within 24 blocks to the post. Both can show at once; the berth line is green when the redock rules hold, and the post line stays cyan. The helm hints show **B** to glide in whenever a glide would start, then to cancel it, and to redock once the ship holds in its berth.

When a ship launches, it starts at its dock's heading and the controller reserves the berth while the hull remains visible and usable. Redocking returns the real blocks and their inventories, allowing repair and expansion again.

## Cargo

Cargo terminals, pods, crates and the reputation shop are described in the [Cargo contracts](../README.md#cargo-contracts) section of the main README. Pods load onto a moored ship like any hull block, count toward the tier's block cap and weigh 40 kg each. The five shop patterns (the Brig, Cruiser and Dreadnought Freighters, the Ironclad Monitor and the Bastion) are shop-only and appear on a dock screen once its user has bought them; once sold, they join the patterns a Gold or Aether crate can unlock. Each freighter carries a mooring clamp beside its helm. The Cruiser has a second pattern, Clipper Freighter (Steam), for packs without fuel oil; it unlocks with the original, as do the Ironclad Monitor (Steam) and the Bastion (Steam).

Sky harbours, stations at y = 232 about 1,300 blocks apart, serve the cargo trade. Moor at one to refuel at its Fuel Pumps and repair at its Repair Gantry, paying in reputation; Mates and above find premium offers on its harbour master's board, and a harbour takes pods from your moored ships whose hull comes within 64 blocks of its pad. No pirate encounter starts near one. The [Sky harbours](../README.md#sky-harbours) section of the main README gives every rule.

## Pirates

Pirates hunt ships carrying Mate or higher cargo far from spawn; the [Sky pirates](../README.md#sky-pirates) section of the main README gives every rule. In short: a pirate flies like a player's ship and fires the same deck cannons, only while someone is aboard its target or near it. It flees once it has lost a quarter of its blocks and is crippled at 40%, or when its lift or all its engines are gone. Break at least 5% of what it lost in the last two minutes, by cannon or by ram, and you are credited with the sinking: 30, 80, 200 or 500 reputation by tier, and the Corsair pattern for your first. A wreck rests on the first water it meets. Its loot chest is yours and your crewmates' for two minutes, then anyone's. It lets stolen pods go beside it, and breaks up after ten minutes, or a minute with nobody near, with a warning first. Pirate hulls never drop blocks. No pirate encounter starts within 512 blocks of a known sky harbour, measured horizontally, and a pirate breaks off its hunt once its target comes within 192 blocks of one.

## Model provenance

The model source archive is [assets-source/blockbench](../assets-source/blockbench). It holds 172 custom block-model sources, 108 of them regular Blockbench models, including the connected railing’s post, side, and inventory parts, the engine telegraph with its lever and pointer pieces, the instrument panel with its needle piece, and the rudder fin and stabiliser with their vane and gyro pieces, and the aether envelope, the fuel bunker and its needle piece, the brass conduit with its glow piece, the smokestack and the speed pennant, the landing skid, the boarding ramp with its tread piece, the mooring post, and the steam pipe, exhaust trunk and aether conduit with their core, side and inventory parts, the three jets and the glow pieces of the aether conduit and the jets, and the brass porthole, the searchlight’s base and inventory parts with its yoke, head and lens pieces, the running light’s white model and its glow piece, the nameplate, and the ship's bell's base and inventory parts with its swing piece, and the eagle, dragon and automaton figureheads, and the rope net and rope ladder, and the chart table, and the Aether Cannon with its barrel and barrel glow pieces, and the four dent models of the armour plate (`armour_plate_dent0` to `_3`), and the Start Gate, the Ring Gate and its `ring_gate_segment` piece, and the harbour master, Fuel Pump, Repair Gantry, Harbour Beacon and harbour balloon, plus 64 six-axis lift-cell variants. The v2 runtime palette contains thirty-one painted material textures, and the formed engines draw thirty-four more tiles of their own, each with normal and specular maps, including silk, the five bunker textures, the conduit, smokestack and pennant textures (conduit_brass, conduit_glass, conduit_glow, stack_iron, stack_mouth and pennant_cloth), and the skid and ramp textures (skid_iron, skid_brass, ramp_timber, ramp_hatch, post_copper and post_iron). The new `glass` set holds the glass and lamp textures written by `assets-source/blocks/glass.py`, nine (canopy, porthole, the searchlight’s lens_white, and the running light’s lens_clear, lens_red, lens_green, glow_white, glow_red and glow_green); Canopy Glass and its slab and stairs use vanilla parent models on the canopy texture rather than Blockbench sources. The `deck` set holds the deck-fittings tiles written by `assets-source/blocks/deck.py`: the nameplate’s field and edge, the bell’s bell_brass, wrought_iron and lanyard, and the figureheads’ fig_polish, fig_brass, fig_rivet, fig_teal and fig_amber, the rigging’s cable, rung and rope_net (the net clear or opaque for the cutout layer), and the eight plating_<colour> tiles. Its `.mjs` files are the geometry specifications the Blockbench models were built from; Minecraft does not generate these models procedurally at runtime. The [visual reference prompts](../assets-source/design-references/prompts-v2.md) document the art direction used to author them.
