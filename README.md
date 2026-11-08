# Skydock

Skydock is a from-scratch Minecraft **1.21.1** airship mod, built with **Architectury API** and **Java 21**. **NeoForge 21.1.248+** is the current target. Install the NeoForge build of **Architectury API 13.0.11+** alongside it. There is no Valkyrien Skies dependency.

This is an early alpha. Gameplay, persistence, networking, and client implementation are in `common`; the NeoForge entry point and world-render event adapter are in `neoforge`. NeoForge is the only supported platform today. A Fabric release is planned but has not been built or tested.

## Build and run

Set `JAVA_HOME` to a Java 21 JDK for the invocation, then run:

```text
./gradlew build
./gradlew :neoforge:runClient
./gradlew :neoforge:runServer
```

The installable mod is `neoforge/build/libs/skydock-neoforge-0.4.0-alpha.4.jar`. Do not install the `dev-shadow` or `sources` jars. Both client and server need Skydock and Architectury API. The development runs use `run/client` and `run/server`.

## Build your first airship

1. Craft a Scout Dock Controller or take one from the Skydock creative tab. Place it just in front of the future hull, facing the way the bow should point: the controller faces the direction you are looking, and the outline extends behind it, toward you, one block above the controller. Looking north gives a north-facing dock whose outline extends **south (+Z)**, as every dock did before 0.2. Preview it while holding a controller: the outline is green when the controller can go there and red when it cannot. The berth must be clear before the controller goes down: no solid blocks or fluids inside it, inside the build height and world border, loaded, and not overlapping another dock's berth or a launched ship. Grass, flowers and other plants do not count; they are broken, with drops, when the controller is placed. If placement is refused, chat says why and where the first block in the way is.
2. Build entirely inside the outline. Leave the hull separated from terrain; Minecraft scaffolding can support it and is excluded from assembly. Every counted block must connect face-to-face to exactly one helm.
3. Add lift cells. Each supplies 1,000 kg of lift and supports 128 structural blocks. Ordinary blocks weigh 10 kg by default. Adjacent lift cells merge visually on all six faces, so 2 × 2 × 2 envelopes and larger clusters remain intact as you expand them. An Aether Envelope gives 1,500 kg of lift for its own 2 kg and supports 128 structural blocks as a lift cell does, but it never merges with lift cells and is fragile. Craft it from white wool (top and bottom middle), phantom membranes (either side) and an amethyst shard (centre).
4. Add an engine and put furnace fuel in its five fuel slots. Engines progress from Brass Engine to Compound Engine, Turbine Engine, and Aether Drive; later tiers provide more thrust, better fuel efficiency, and a higher top speed. A **Fuel Bunker** (iron ingots down both sides, copper ingots top and bottom middle, a barrel in the centre) holds nine more slots of furnace fuel, and its gauge shows the ship's fuel time against 20 minutes. Solid-fuel engines (every engine) draw from the ship's bunkers when their own slots run dry, at their own efficiency, so one hopper line can feed every engine; the engine screen shows how many bunkers feed it ("Fed by 3 bunkers", or "Fed by 1 bunker"), and the HUD fuel time and the bunker gauge count bunker fuel.

   Handling parts are optional; a ship flies without them. **Rudder Fin**: each adds 15 % to the turn rate, up to four. The full effect comes at 4 blocks/second, and a quarter of it applies at rest. Four fins let a light hull at speed turn up to 2.88°/tick (57.6°/s, against 1.8°/tick or 36°/s without fins); no ship turns faster than 3°/tick, and heading lock settles the same. **Stabiliser**: its authority is stabilisers × 25,000 kg ÷ mass, up to 1. At full authority, sideways drift damping doubles (12 % to 24 % per tick), the bow settles faster and steering is a little quicker. A Rudder Fin is crafted from planks, wool and an iron ingot (two fins per craft), and a Stabiliser from iron bars, gold ingots, redstone and a compass.
5. Right-click the controller or a docked helm, open the **Manual** tab, choose **Inspect ship**, correct any errors, then choose **Launch ship**. If dock outlines overlap, use the intended controller. The controller stays behind and reserves the berth. The hull remains visible and walkable, but its real blocks now live in the hidden shipyard.
6. Use the helm on the launched hull. **W/S** thrust forward/reverse, **A/D** turn, and **Space/Shift** climb/descend. **C** engages cruise; if stopped, it starts at 3.6 blocks/second. **R** releases the helm so you can move about the ship while staying in first-person. Acceleration and steering ease in and out, and your view follows the deck through turns. Press **F5** at the helm or in a crew seat for a third-person ship view sized to the hull; at the helm the mouse wheel and **Up**/**Down** ring the engine telegraph, while **Sprint** (Ctrl) with the wheel or **=**/**-** zooms from over your shoulder out to the whole ship; seated crew zoom with the wheel in the ship view, and the number keys still pick hotbar slots. Engines burn fuel in proportion to their load: full throttle burns at the full rate, 10 % throttle makes the same fuel last ten times longer, and turning in place costs 35 % of full burn. The engine telegraph has six steps: ASTERN (50 % reverse power), STOP, SLOW (25 %), HALF (50 %), FULL (100 %) and FLANK (100 % with an overdrive of +10 % top speed, +25 % thrust and double fuel burn). The step you set stays when you let go of the helm and walk the deck. Held **W** drives at full power and held **S** drives full astern, but only while held. Light ships accelerate faster than heavy ones. Adequate lift permits unpowered hover; lost lift causes sinking. The hull leans into turns and lifts or dips its bow as it climbs or descends. The lean is drawn only, never more than 2.1°, and never moves the deck under your feet; turn it down with Distortion Effects or off with View Bobbing. Engines puff smoke from their rear face, or from the top when something sits behind them, more as power rises: coal smoke from steam engines, white steam from turbines, violet sparks from aether engines. Smokestacks smoke for steam engines and vent steam for turbines. A fuelled ship at STOP idles with a puff a second. Effects follow the Particles setting. Each engine plays its own sound, louder and, for turbines and aether drives, higher with power: a steam engine's fire, a turbine's whine, an aether drive's hum. The six nearest burning engines are heard. Wind rises with speed. Turn ship sounds down with the Friendly Creatures volume.

   **H** toggles altitude hold: the ship holds its current height, and **Space/Shift** move the target at 3 blocks/second. **J** toggles heading lock: the heading snaps to the nearest 15°, **A/D** move it at 30°/second, and the ship steers itself to it. Both stay on after you release the helm, work with cruise, are saved with the ship, and switch off on a collision. The helm HUD puts gauges at the right edge of the screen (at the left, under the text, while a scoreboard sidebar shows; on short screens the text drops lines to keep clear of the gauges): the telegraph dial with the set step and a needle for the engine output, speed, altitude with a climb arrow, climb rate, a fuel bar with the time left at the current power, and a compass tape. The text beside them keeps the berth line with the distance, bearing, height difference and yaw error to your reserved berth, ending in "Ready to redock" when every redock condition holds, plus the nearest cargo pad, the holds, an obstruction warning and the control hints. Seated crew see the gauges without control hints, and crew standing aboard see the speed and altitude gauges.
7. Cruise holds horizontal speed and heading. **W/S** adjusts cruise speed at the helm, while **A/D** steers. Press **C** anywhere aboard to disengage and coast to a stop. Cruise disengages on collision, mooring, or fuel exhaustion; it does not plan routes or avoid obstacles. The telegraph returns to STOP on a collision, mooring, a summon, engaging cruise, dry engines, and by cruise's unattended and leave-the-game rules below. A notch of the telegraph while cruising turns cruise off and starts from the step nearest the cruise speed. An unattended ship does not cruise on: cruise also disengages, and the ship coasts to a stop, when the pilot, or crew seated or standing on deck, leaves the game with no other crew aboard, or when no player has been aboard or within 64 blocks of the hull for 30 seconds. Use a crew seat to sit and **R** to stand; leaving the ship by teleport or ender pearl also frees the seat. A mooring clamp can secure the ship within five blocks of its reserved berth.

   Crashes do damage. Hitting terrain or another ship faster than 3 blocks/second breaks hull blocks where the ship struck: faster and heavier ships break more, and harder blocks hold longer, so canvas lift cells give way before planks and planks before engines. Broken blocks drop their items, and container contents, where they were. The helm is never broken, docking speeds are always safe, and terrain is never damaged. A ship moving faster than 3 blocks/second also hurts creatures in its path; crew aboard it are safe. Turn it all off with `/gamerule skydockCollisionDamage false`. Envelopes break in any damaging impact they take part in. A broken envelope pops every envelope within two blocks, and so on outward, a ring a tick, up to 64 envelopes from each broken envelope over at most a second, even through plating between them. Popped envelopes drop nothing and their lift is gone at once, so a ship may sink. With crash damage on, an envelope of a flying ship pops when it flies through fire or lava, or has fire or a lit campfire beside it aboard; a moored ship's envelopes never catch, and `skydockCollisionDamage false` stops envelope fire too. The hammer restores popped envelopes for one envelope each.

   Repair a launched ship in the field with the **Shipwright's Hammer** (crafted from three iron ingots and two sticks set diagonally: ingots at top middle, top right and middle right, sticks at middle and bottom left; 250 durability). Use it aboard a ship you may operate, within 8 blocks of the hull: each use restores up to 16 missing blocks of the hull as it was launched, nearest to you first. Each block costs one of its item, taken from containers aboard first and then from your inventory, and one point of durability; Creative mode still pays materials. A block is skipped if it has no item form, if its place is taken, or if it would overlap a creature. Restored containers start empty. Ships launched before 0.2 remember the blocks they had when first loaded, so blocks lost earlier cannot be restored.

   Call a launched ship to you with the **Warp Anchor** (an ender pearl ringed by four copper ingots above an echo shard; 64 uses). Bind it first by using it on your dock controller or on the hull of a ship launched from that dock (any block but the helm, seats and other devices, which work as usual with the anchor in hand); the tooltip shows the dock it is bound to, and the binding lasts through redocks and relaunches. Activate it anywhere in the same dimension and the ship launched from that dock warps in beside you, stopped and moored, bow pointing the way you look and stern three blocks ahead. If that spot is blocked, it tries spots up to 24 blocks out and 16 blocks up; with no room it tells you to find open sky. The anchor will not warp a ship while anyone is aboard: a player, mob, pet or villager standing on the hull's blocks (the deck or a cabin floor) or caught inside one, whether or not it is riding along, and anyone piloting, seated or boarding. A creature inside the hull that touches no block also counts when its block, or the block just below or above it, is part of the hull: a fish in a tank aboard, a bat under a cabin ceiling, or a mob mid-hop over the deck. A bat or squid in the air beside the hull does not count, and neither do loose items, experience orbs, boats or minecarts resting on the hull's blocks: they are carried along, turned and moved with the hull and left at rest (item frames, paintings and leash knots are not). A ship that has gone dormant far away is woken by the first use, which tells you it is stirring and costs no use or cooldown. It keeps stirring for at least a second, until everything aboard it has loaded; use the anchor again a moment later. The anchor has a one-minute cooldown while it recharges. The berth stays reserved, so the ship can still redock there. A Summoning Horn from a 0.2.0-alpha.2 world turns into a Warp Anchor, keeping its binding and wear, as soon as it is in a player's inventory or used.
8. To redock, return within four blocks of the destination berth center, align yaw within ten degrees of that dock's facing (heading lock makes this easy), and slow below 1.6 blocks/second. Stand near the controller and choose **Redock ship**. The berth must be clear and the same tier or larger, with no creature or other player standing where the hull's blocks will go; crew riding the ship come in with it. The real blocks and current inventories return; repair and expansion are available again.

| Tier | Interior | Filled-block cap |
| --- | --- | ---: |
| Scout | 32 × 20 × 32 | 2,048 |
| Brig | 48 × 28 × 48 | 6,144 |
| Cruiser | 64 × 36 × 64 | 12,288 |
| Dreadnought | 96 × 48 × 96 | 24,576 |

The controller is the center of the front edge. For a north-facing dock its interior starts at `controller + (-width/2, 1, 1)`; other facings turn the envelope about the controller. A launched ship starts at its dock's yaw (north 0°, east 90°, south 180°, west 270°). Hulls and patterns are stored facing north and turned with the dock, so any pattern builds in a dock facing any way. Block-entity NBT is not rotated, as with vanilla structures. Existing controllers from 0.1 read as north-facing. Larger docks center smaller ships inside their envelope. Upgrading the ship's tier happens on its next launch from the larger dock.

Controllers and ships are owned by the player who places/first claims the controller. Members of the owner's current Minecraft scoreboard team share device and berth permissions: a player who leaves that team, or whose team the owner leaves, loses access at once, and an owner with no team shares with no one. One player may drive each helm at a time.

### Cargo contracts

Cargo contracts give a ship somewhere to go. Small **cargo outposts** generate in village biomes (plains, sunflower plains, meadow, savanna, desert, taiga and snowy plains), separately from villages, so one can overlap a village: a landing pad, a terminal building, a lamp post and two villagers. Use the **cargo terminal** block inside to open its screen, which has three tabs: Contracts, Shop and Reputation. Each player sees their own three offers at each terminal, refreshed once per day; taking an offer leaves the others in place and fills only its slot. Destinations in other outposts are found the way `/locate` finds structures, so a contract can send you somewhere nobody has explored yet. Where the world generates no outposts (a Superflat world, "Generate structures" off, or a generator without the outpost structure set) only terminals that already exist are offered, and an outpost whose terminal was destroyed is never offered again.

Accepting a contract gives you its **cargo pods**, each tagged with its destination. Load a pod onto your ship while it is moored: place it against the hull, inside the tier's interior. A pod weighs 40 kg, counts toward the tier's block cap and the structural allowance of the lift cells and envelopes, and cannot be opened. A pod is refused when the ship could not lift it, when the cell would need another lift cell's or envelope's allowance, or when terrain, water, another ship or any entity is in the cell. Only the contract holder can take a pod back off the hull, except that anyone may take back an ejected pod or a pod whose contract is gone. The same holds for a pod in a redocked hull, which stands as an ordinary block in the berth: only the holder can break it, or anyone once its contract is gone, and an operator (permission level 2) in creative mode always can. Explosions, withers and the Ender Dragon never break a pod. A pod loaded into a cell the hull lost in a crash leaves the lost block in the hull's blueprint, so the Shipwright's Hammer can restore it once the pod is gone. Deckhand contracts carry one pod, and the count grows with rank, up to four. Fly to the destination and use its terminal to deliver; while you fly or sit aboard, the HUD shows the way to the nearest destination pad of your contracts in the ship's dimension. The terminal takes the pods in your inventory and the pods on a moored ship you may operate whose hull centre is within 32 blocks of the destination pad. You can hold three contracts at a time and abandon one from the Contracts tab, which makes its pods worthless.

Reputation is paid per pod, and a late or ejected pod pays half. One **cargo crate** is paid per contract when its last pod arrives; a late, ejected or lost pod lowers that crate by one rank. If you deliver someone else's pod you get half reputation for each such pod and no crate. The pod counts as lost to the holder, who still earns their lowered completion crate if they delivered at least one pod (it waits for their next terminal visit). If the destination terminal is destroyed the contract fails, and its pods pay half of Deckhand reputation at any terminal. A contract still open two in-game days after its deadline expires: its undelivered pods count as lost (so a holder who delivered at least one pod gets the lowered crate), its pods become worthless, and you are told at your next terminal visit. Deadlines count game time actually played, so sleeping through the night or changing the time with `/time` does not use one up.

A crash that would break a pod ejects it instead. It floats down under a balloon at about 1 block/second at most, drifts with the world wind (0 to 2 blocks/second, changing every five minutes) and lands only on terrain; pods pass through ships. A landed pod never despawns and anyone can pick it up and deliver it. A pod that drifts below the bottom of the world is lost.

| Rank | Reputation | Distance (blocks) | Base deadline | Crate | Per pod |
| --- | ---: | --- | --- | --- | ---: |
| Deckhand | 0 | 300 to 800 | 2 days | Tin | 10 |
| Mate | 100 | 600 to 1,500 | 2 days | Copper | 25 |
| Captain | 400 | 1,200 to 3,000 | 3 days | Brass | 60 |
| Commodore | 1,200 | 2,500 to 6,000 | 4 days | Gold | 150 |
| Admiral | 3,000 | 5,000 and up | 5 days | Aether | 400 |

A contract gets one extra day of deadline per 2,000 blocks of distance. Reputation per pod grows with the distance over the rank's minimum. Rank is the highest reputation you have reached; spending in the shop never lowers it. Each terminal shows you three offers: one at your rank, one at the rank above (shown locked, so you can see the next step; at Admiral, the top rank, this is another Admiral offer and is not locked) and one at a random rank at or below yours. A destination is always at least 300 blocks away, the Deckhand minimum, so a terminal never offers its own outpost. If no terminal lies in a rank's distance band, the offer goes to the nearest terminal beyond the band, or failing that the farthest one short of it. It still needs only its own rank to accept, so a Deckhand always has something to take, but its reputation, crate and deadline are those of the rank the distance earns, and delivery pays what the offer showed. With no terminal 300 blocks or more away, the board stays empty until the next day's search.

The **Shop** tab spends reputation on rank-locked goods: the Warp Anchor and Shipwright's Hammer (Deckhand), lift cells and Compound Engines (Mate), Turbine Engines and the **Brig Freighter** pattern (Captain), Aether Drives and the **Cruiser Freighter** pattern (Commodore), and the **Dreadnought Freighter** pattern plus decorative blocks in bulk (Admiral). The three freighter patterns are shop-only: they stay hidden on dock screens, and cannot be assembled, until the player using the dock has bought them. Crates are opened by placing and using them, with a longer show at each rank. A crate cannot go aboard a ship: a hull with one in it will not launch until the crate is removed. A ship launched before this rule that already carries a crate can still open it in flight until it redocks, but the loot then lands out of reach, so redock first and open it in the berth. Gold crates have a 20% chance, and Aether crates always, to unlock a random shop pattern you do not own, or give 200 reputation if you own them all.

## Shipyard and devices

The Skydock creative tab contains 33 custom blocks, the Shipwright's Hammer and the Warp Anchor. The blocks are four dock controllers, a helm, lift cell, four engine tiers, ballast, a mooring clamp, a crew seat, an engine telegraph, an instrument panel, a rudder fin, a stabiliser, an aether envelope and a fuel bunker, a smokestack, a landing skid, six decorative blocks (brass lantern, canvas awning, timber railing, signal flag, speed pennant and brass conduit), the cargo terminal and five cargo crates. The instrument panel mounts on any wall and shows four dials to every crew member without being used: ship speed, a rolling altitude counter, fuel endurance and a compass heading; they rest at zero while the ship is docked. The rudder fin's vane swings with the ship's turn, and the stabiliser's gyro spins while the ship has fuel, coasts to a stop without it, and rests in the world. Brass conduits join each other and the engines, fuel bunkers, oil tanks and crystal racks they touch; they are cosmetic and carry nothing. A glow pulse runs along conduits joined to a running engine, brighter with power and coloured by the engine. Smokestacks stack into a chimney whose top segment has a flared cap; it smokes for steam engines and vents white steam for turbines. A speed pennant is a mast-top streamer and is cosmetic; the pennant streams back and stretches out with speed and hangs at rest. The cargo pod is only obtained from contracts. The decorative blocks can be included or excluded with the dock's decoration toggle. Included decorations are cosmetic: they add no mass, consume no structural-lift allowance, and do not add lift. They still count toward the dock tier's overall filled-block cap.

Each dock tier offers three built-in construction patterns, for a catalog of twelve ships; datapacks can add more (see [Datapacks](#datapacks)), and the dock screen pages through them three at a time with the ◀ ▶ buttons. Select a pattern and decoration option in the dock interface, then assemble it with the required resources in one or more vanilla chests touching the controller. Touching double chests are supported. The full material cost is required in Survival and Adventure; a player in Creative mode assembles for free. Monsters do not spawn inside a ship while it assembles, and a wild monster or bat that wanders in is removed rather than pausing the build; a player, pet, villager or named mob in the way still pauses it. Every built-in pattern places brass lanterns, kept even without decorations, so no covered floor of the finished ship is dark enough for monsters.

Normal use remains quick: use the helm, clamp, or seat normally to operate it. Sneak and use any of those devices to open its information screen; sneak and use a lift cell to inspect its connected cluster. Any permitted crew member can use the engine telegraph's upper half to ring ahead and its lower half to ring astern, from anywhere aboard and with nobody at the helm; sneak and use it to read it. Use an engine to open its five-slot fuel and instruments screen; hoppers and other automation can feed it furnace fuel and nothing else. Use a Fuel Bunker to open its nine slots, which likewise take furnace fuel only, from hand, hoppers or other automation, and which any engine aboard draws from once its own slots are empty; its screen shows the furnace burn time it holds, and the gauge on its face shows the ship's fuel time against 20 minutes, empty at the red end and full from 20 minutes up. A crash that breaks a bunker drops its contents; redocking and launching carry them. The Shipwright's Hammer never takes repair materials from engines or bunkers. Items and experience that blocks aboard a launched ship give off (a jukebox's disc, a composter's bone meal, a dispenser's shot, a torch popped off a broken block) appear where that block is in the world, beside the hull and moving with it. Dropped items wait two seconds first, so hoppers aboard can collect them; an item in or resting on a hopper aboard waits up to ten seconds for it. Items on chests, furnaces and other containers that do not collect go out after the two seconds. Experience appears within half a second.

See [the shipyard guide](docs/shipyard.md) for the complete construction and device reference.

## Commands

These use the same validation and permissions as the controls and do not bypass launch rules:

```text
/skydock inspect <controller x y z>
/skydock launch <controller x y z>
/skydock redock <controller x y z>
/skydock summon <controller x y z>
/skydock use
/skydock target
/skydock release
/skydock cruise
/skydock telegraph <astern|stop|slow|half|full|flank>
/skydock control <thrust -1..1> <yaw -1..1> <climb -1..1>
/skydock status
/skydock blueprint export <controller x y z> <name>
/skydock repair-yard <ship id>
/skydock resume-transfer <ship id>
/skydock cargo reputation <player> [set <n>]
/skydock cargo terminal list
/skydock cargo terminal place
/skydock cargo offer <x y z> refresh
/skydock cargo crate <tin|copper|brass|gold|aether>
```

`summon` (permission level 2) calls the ship launched from that dock as the Warp Anchor does, without the item, its uses or its cooldown. `telegraph` sets the telegraph of the ship you pilot. `use` operates the ship block under your crosshair; `target` identifies it for diagnostics. Control commands expire after ten ticks without fresh input. The diagnostic `status` output includes ship IDs, pose, velocity, mass/lift, and shipyard coordinates, the telegraph step, engine output, whether an engine burned, fuel endurance, and the fitted rudder fins and stabilisers with the stabilisers' authority over the ship's mass. Operators see every ship; other players see only ships they own or share by team. `blueprint export` (permission level 2) saves the hull in a dock as a ship pattern; see [Datapacks](#datapacks). `repair-yard` (permission level 2) is for a ship whose shipyard chunks were deleted, for example by world trimming: such a ship keeps its last known hull, is held dormant, and logs an error naming the ship and its dock. The command pastes the stored hull back into the ship's shipyard region and wakes it; block states return, but block-entity contents (chest items, engine fuel, bunker fuel) are lost. It refuses any ship whose shipyard hull has not vanished, since pasting over a live hull would wipe its contents. `resume-transfer` (permission level 2) releases a held transfer, one quarantined mid-way or one whose retries kept failing (see [Architecture and compatibility](#architecture-and-compatibility)), and runs it at once; if it pauses again, it then retries on its own, up to 30 more times.

The `cargo` commands need permission level 2. `reputation` prints a player's reputation, or sets it (up to 1,000,000,000) and syncs them. `terminal list` prints how many terminals are known, then the 20 nearest you (nearest 0, 0 from the console) with their pads and whether they have generated. `terminal place` registers the terminal block you are looking at: outpost terminals join the cargo network by themselves (and check again each time their chunk loads, so one a crash dropped from the network rejoins), but a terminal placed by hand (from the creative tab) joins only this way; until then its screen offers nothing. A broken terminal drops nothing. `offer refresh` clears your own offers at that terminal so they regenerate when you next open it. `crate` gives you a crate of that rank.

## Datapacks

Override `data/skydock/skydock_mass/default.json` to change default block mass, individual block masses (including other mods), lift per cell, per-block lift, blocks supported per cell, dock caps, or collision damage. The `collision` object takes `min_speed` (blocks/second below which impacts are harmless), `speed_per_hardness` (extra speed needed per point of block hardness), `blocks_per_speed` and `max_blocks` (how many hull blocks one impact can break), `entity_damage_per_speed` (health per block/second of excess speed), and `damage_other_ships` (whether a ship that is hit is damaged too). The optional `lift` object maps block ids to kilograms of lift; the shipped file lists `"lift": {"skydock:aether_envelope": 1500}`. A listed block lifts that much and, like one lift cell, supports `blocks_per_cell` structural blocks. Unlisted lift cells lift `lift_per_cell`. An unknown id, or a value that is not finite, positive and at most 1,000,000,000, rejects the file. Values must be finite and positive; caps are bounded at 24,576. The tags `#skydock:rudders` and `#skydock:stabilisers` make other blocks count as rudder fins and stabilisers; decorations never count, and a tag change reaches a flying ship at its next hull change. Rules reload with `/reload` and active ships recalculate once a second. An invalid rule file is rejected as a whole; it cannot partially change the flight settings.

### Ship patterns

Ship patterns load from `data/<namespace>/skydock_patterns/<name>.json` with the id `<namespace>:<name>` and join the twelve built-in patterns. A data pattern with a built-in's id (for example `skydock:scout_cutter`) replaces it, but must keep its tier. The format:

```json
{
  "name": "My Skiff",
  "description": "A small ship for one pilot.",
  "tier": "scout",
  "palette": {
    "p": "minecraft:oak_planks",
    "h": "skydock:helm[facing=south]",
    "c": "skydock:lift_cell",
    "e": "skydock:engine",
    "l": "skydock:brass_lantern"
  },
  "decorations": ["l"],
  "layers": [
    ["...", ".p.", ".p.", "ppp", ".e."],
    ["...", ".h.", ".c.", ".l.", "..."]
  ]
}
```

- `name` and `description` are translation keys or plain text. `tier` is `scout`, `brig`, `cruiser` or `dreadnought`.
- `"unlock": "shop"` (optional; no other value is accepted) hides the pattern from dock screens until the player using the dock has unlocked it in the cargo shop or won it from a crate, and only that player's unlocks let them assemble it. Exported blueprints keep the flag.
- `palette` maps one character to a block state in `/setblock` syntax (without NBT); `.` and space are air and cannot be keys. `decorations` optionally lists the palette characters that the dock's decoration toggle includes or leaves out.
- `layers` has one list of rows per y level, bottom-up; each row is a string with one character per x, and rows run from low z (the bow, nearest a north-facing controller) to high z. Coordinates are dock-local, in the north-facing frame, starting at the interior's corner on the controller's left (x = 0), so pad rows with leading dots to center a hull. Being north-framed, a pattern builds in a dock facing any way.
- A file is rejected whole, logged with its name, and ignored when it fails any check: unknown characters or blocks, cells outside the tier's interior, a block with no item form, or not exactly one helm. The other patterns still load. Assembly applies its usual checks (engines, lift, mass) when a pattern is built.
- Patterns reload with `/reload`. An assembly whose pattern a reload removed is cancelled and its materials are returned to the chests.

`/skydock blueprint export <controller x y z> <name>` (permission level 2) saves the hull in a dock as a pattern. The dock must pass **Inspect ship**; blocks in `skydock:decorations` become decorations. The name is 1 to 32 characters of `a-z`, `0-9` and `_`, and must not already be a pattern or file. A hull may use up to about 4,000 distinct block states (palette characters beyond `a-zA-Z0-9` are accented letters); beyond that the export is refused with a readable message. The file is written to `<world>/datapacks/skydock_saved/data/skydock/skydock_patterns/<name>.json`, creating the pack's `pack.mcmeta` (`pack_format` 48) if needed. The first time, run `/datapack enable "file/skydock_saved"`; after that, `/reload` adds each new blueprint to the dock screens of its tier. Block-entity contents (chest items, engine fuel, bunker fuel) are not saved.

### Cargo

Cargo tuning loads from `data/skydock/cargo/` and reloads with `/reload`.

`ranks.json` lists the ladder. `key` is a translation key, `crate` is the crate rank paid, and the top rank omits `max_distance`:

```json
{"ranks": [{"level": 1, "key": "rank.skydock.deckhand", "threshold": 0, "min_distance": 300, "max_distance": 800, "deadline_days": 2, "crate": "tin", "base_per_pod": 10}]}
```

Levels run 1, 2, 3 in order, and thresholds and minimum distances rise with them. Values are bounded: `base_per_pod` 0 to 1,000,000, `threshold` 0 to 1,000,000,000, `min_distance` and `max_distance` 1 to 30,000,000, and `deadline_days` 1 to 365. A file breaking any rule is rejected as a whole and the default ladder kept. Rewards saturate rather than wrap for very long trips.

`shop.json` lists the stock. An entry has a `rank` and a `price` in reputation, and either an `item` (with an optional `count`) or a `pattern`:

```json
{"entries": [{"rank": 2, "price": 120, "item": "skydock:lift_cell", "count": 16}, {"rank": 3, "price": 500, "pattern": "skydock:brig_freighter"}]}
```

`cargo_names.json` lists the translation keys that name the flavour cargo on offers:

```json
{"names": ["cargo.skydock.name.silk", "cargo.skydock.name.mail"]}
```

The crate contents are ordinary loot tables at `data/skydock/loot_table/crate/<rank>.json` (`tin`, `copper`, `brass`, `gold`, `aether`):

```json
{"type": "minecraft:chest", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "skydock:lift_cell"}]}]}
```

A ship pattern with `"unlock": "shop"` is hidden and cannot be assembled until the dock's user has bought it from the shop or won it from a crate; patterns listed in `shop.json` should carry it:

```json
{"name": "My Freighter", "tier": "brig", "unlock": "shop", "palette": {}, "layers": []}
```

### Portability

This portable JSON reload system replaces the plan's direct NeoForge data-map dependency, keeping the mass interface usable by a future Fabric adapter. The block tags `skydock:not_ship` and `skydock:forbidden` control exclusion and immovable content; the five cargo crates are forbidden, and a launch refused for a forbidden block names it. Blocks in `skydock:skids` are landing skids. Waterlogged blocks and fluids must be drained before launch.

## Architecture and compatibility

Each launched ship owns a separated, chunk-ticketed region in `skydock:shipyard`. Real block entities tick there. Transfer snapshots preserve block states and block-entity components/NBT, and a saved transfer journal is flushed before moving blocks. A saved ship record retains its home berth, owner, pose, and velocity across restarts. A ship record that cannot be read is logged and kept out of the world, but saved back unchanged, so it never costs the other ships, its shipyard region is never reused, and its dock's berth stays reserved: no new ship launches from that dock and no other ship redocks there. Interrupted launches and redocks are replayed on startup. A transfer saves only the chunks it edited, rather than the whole world: each phase saves the side it pasted, then the side it cleared, and writes the ship journal last, so the journal never runs ahead of the world on disk. A transfer that fails partway tells the player "Transfer paused; it will resume automatically." Any menu open on a container in the hull, at the berth or in the shipyard, is closed. Until the transfer finishes, its berth is protected like an assembly in progress (no breaking, placing or using blocks there), no ship may launch, assemble or redock in that berth or any berth overlapping it, and the server retries it every 10 seconds, logging each failure. The journal also records each step: that the paste or the clear has begun, and that it is on disk. A retry, and a replay on startup, picks up from the last recorded step, runs a step that was cut short again from the start, and re-reads the block contents it moves from whichever copy of the hull is live, as they are then: the berth while it holds the hull (a launch until its berth clear begins, a redock once its paste there is saved), otherwise the shipyard. A redock cut short while pasting into its berth reads each block from the berth where the hull block already stands there, and from the shipyard elsewhere; each block is pasted together with its contents, so a block standing in the berth always has them. So items that hoppers, droppers or the outside half of a double chest moved during the pause are neither lost nor duplicated, a cleared berth is never read or cleared again, and a block placed into it during the pause stays where it is rather than joining the hull. Contents always come from the live copy, even when it saved nothing but its position (as an emptied shulker box does), except in a transfer whose record was quarantined: there a block entity whose saved data failed to load keeps the contents in the journal instead of moving empty. A transfer whose retries fail 30 times in a row (about five minutes) is held rather than retried forever: the server logs an error and tells every online operator, and it waits, berth still protected and reserved, until an operator fixes the cause and runs `/skydock resume-transfer`. The journal is written before memory changes, so a journal write that fails leaves the transfer paused rather than finished in memory only. Every chunk a phase edited is saved before the journal advances, loading the chunk again if it unloaded; a chunk that cannot be loaded or saved pauses the transfer. A ship record quarantined in the middle of a transfer keeps its berth protected and reserved. If it loads again later, it is held rather than replayed, because the world may have moved on while it was out; the server logs an error each startup until an operator checks the berth and runs `/skydock resume-transfer`.

A parked ship goes dormant after 30 seconds with no pilot, crew or boarding players, cruise off, telegraph at STOP, no movement, moored, with enough lift or sunk to rest on terrain, and no player within 288 blocks. A dormant ship skips physics and releases its chunk tickets until a player comes near or a command, launch, redock or boarding needs it. Dormancy is not saved; every ship starts awake.

The client receives chunked hull snapshots and interpolated poses. Poses travel as a compact binary payload that also carries the telegraph, engine output, the best burning tier and fuel endurance, so every player sees the same gauges and parts, and a hull update keeps them; after damage or repair a client that is one revision behind receives only the changed cells. Ordinary block faces are baked into reusable meshes; block-entity renderers and translucent blocks use a separate pass. Player/entity collision uses transformed voxel collision boxes near each entity, with step-up and sneak-edge handling. Yaw collision is conservative: rotated voxel shapes become enclosing axis-aligned boxes. Terrain collision stops a ship and, above the safe speed, breaks the hull blocks that struck; terrain itself is never destroyed.

Ship uses are raycast and permission-checked on the server, remapped to shipyard coordinates, and dispatched to the actual block. Menu validity is checked against the moving ship, with ordinary container packets preserved. Players remain in the overworld. Building/breaking the flying hull is disabled.

Vanilla storage and furnace-style block entities are the first compatibility target. Machines with ordinary block-entity ticks and menus can retain that behavior in the shipyard. This does not guarantee compatibility with every mod: cached world coordinates, custom menu checks, custom rendering data, world-position-dependent networks, and contraptions can need adapters. Create kinematics, general ship joints, water buoyancy, physical pitch and roll (the lean is drawn on each client only), and perfect ship collision are outside v1.

## Runtime testing

Use Marionette's **own Minecraft 1.21.1 NeoForge client** and stage the built Skydock jar plus its Architectury API dependency in an external scratch folder. Point Marionette's extra-mods option at that folder. Run a namespace sweep first, then independent scratch worlds for launch, movement, menus, fuel, persistence, and redock scenarios. Keep the harness, scenarios, reports, screenshots, and runtime state outside this repository.

The shared transform tests run with `./gradlew :common:test`; they also check that every player-facing string is a key in `assets/skydock/lang/en_us.json`. GitHub Actions runs `./gradlew build` on every push and pull request. A successful build alone does not validate the Minecraft runtime paths.

See [the implementation design](docs/DESIGN.md) for the platform boundaries and extension path.

## Credits

Some sound layers generated with AudioGen (Meta, CC-BY-NC 4.0).

## Model sources

The 102 custom block-model sources are kept in [assets-source/blockbench](assets-source/blockbench): 38 regular models, including the connected railing’s post, side, and inventory parts, the engine telegraph with its lever and pointer pieces, the instrument panel with its needle piece, and the rudder fin and stabiliser with their vane and gyro pieces, and the aether envelope, the fuel bunker and its needle piece, the brass conduit with its glow piece, the smokestack and the speed pennant, and the landing skid, plus 64 lift-cell connection variants. The v2 runtime palette contains thirty-one painted material textures, including silk, the five bunker textures, the conduit, smokestack and pennant textures (conduit_brass, conduit_glass, conduit_glow, stack_iron, stack_mouth and pennant_cloth), and the skid and ramp textures (skid_iron, skid_brass, ramp_timber, ramp_hatch, post_copper and post_iron). The `.mjs` files are geometry specifications the Blockbench models were built from; Minecraft has no runtime procedural model generator. See the [visual reference prompts](assets-source/design-references/prompts-v2.md) that guided the authored assets. Blockbench files are source archives, not Minecraft resource paths.
