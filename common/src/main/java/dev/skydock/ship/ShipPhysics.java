package dev.skydock.ship;

import dev.skydock.block.*;
import dev.skydock.engine.Burner;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.FuelStores;
import dev.skydock.engine.NozzleState;
import dev.skydock.engine.Vectoring;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShipPhysics {
    /** The furthest any part of a hull moves between two looks at what is in its way, in blocks: she is stopped at the first look that finds something. */
    public static final double STEP = .2;

    public static void step(MinecraftServer server, ServerLevel world, Ship ship) {
        if (ship.moored) { idle(ship); return; }
        double buoyancy = ship.mass <= 0 ? 0 : (buoyantLift(ship) - ship.mass) / ship.mass;
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), ship.pose.yaw());
        double inertia = FlightDynamics.inertia(ship.mass);
        Handling handling = ship.handling();
        double airflow = Handling.airflow(ship.velocity.horizontalDistance());
        // The heading lock sizes its steering by last tick's live turn jets; the turn itself uses this tick's (below).
        double lockTurnFactor = Handling.turnFactor(handling.fins(), airflow, ship.nozzles.turnSide());
        PilotAttributes.Bonus bonus = PilotAttributes.Bonus.of(server, ship);
        // Holds drive local copies of the pilot's inputs; the raw input fields stay the pilot's.
        double climbInput = ship.climb, steeringInput = ship.steering;
        if (!Double.isNaN(ship.holdAltitude)) {
            ship.holdAltitude = FlightDynamics.moveHoldTarget(ship.holdAltitude, ship.pose.y(), ship.climb);
            climbInput = FlightDynamics.holdClimb(ship.holdAltitude, ship.pose.y(), ship.velocity.y);
        }
        if (!Double.isNaN(ship.headingLock)) {
            ship.headingLock = Mth.positiveModulo(ship.headingLock + ship.steering * 1.5, 360);
            steeringInput = FlightDynamics.headingSteer(ship.headingLock, ship.pose.yaw(), ship.yawVelocity) / (lockTurnFactor * bonus.turnRate());
        }
        double cruiseRequested = ship.cruise ? FlightDynamics.cruiseThrottle(ship.velocity.dot(forward), ship.cruiseSpeed) * inertia : 0;
        double demand = Telegraph.demand(ship.cruise, cruiseRequested, ship.throttle, ship.telegraph);
        boolean flank = Telegraph.flank(ship.cruise, ship.throttle, ship.telegraph);
        EngineKind poweredKind = null;
        double poweredSpeed = 0;
        double poweredThrust = 0;
        // The jets the engines reach open the gate (the live ones are empty at rest); a held ship that its lift jets can hover burns them at
        // full climb, but on the ground only while asked to climb.
        DriveNetworks nets = ship.driveNetworks();
        List<NozzleState> networkNozzles = ship.networkNozzles();
        boolean hoverWanted = hoverWanted(buoyancy, ship.fittedNozzles().lift(), held(ship), ship.landed, climbInput);
        double nozzleClimb = nozzleClimb(hoverWanted || sinkSlowed(buoyancy, ship.fittedNozzles().lift(), held(ship), ship.landed), climbInput);
        // A landed ship with no lift to spare cannot move, so its engines neither burn nor show output, unless it can hover off.
        // A wreck's engines are dead.
        boolean gate = !ship.wrecked && gate(burnGate(ship.cruise, ship.throttle, ship.appliedThrottle, steeringInput, demand, ship.slide), ship.fittedNozzles(),
                nozzleClimb, ship.slide, ship.landed, buoyancy, hoverWanted);
        NozzleState liveNozzles = NozzleState.NONE;
        if (gate) {
            ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
            double load = burnLoad(ship.appliedThrottle, steeringInput, demand, ship.cruise, flank);
            double[] networkLoads = networkLoads(networkNozzles, ship.appliedThrottle, steeringInput, demand, ship.cruise, flank, nozzleClimb, ship.slide);
            Map<BlockPos, Burner> burners = new LinkedHashMap<>();
            for (BlockPos p : ship.enginePositions()) if (yard.getBlockEntity(ship.yard.offset(p)) instanceof Burner burner) burners.put(p, burner);
            // Old engines and engines on no network burn the plain load; the rest their network's. Either is eased by the pilot's fuel efficiency.
            ToDoubleFunction<BlockPos> loads = p -> { int i = nets.networkOf(p); return pilotLoad(i < 0 ? load : networkLoads[i], bonus); };
            // A landed ship too heavy to fly opened the gate only to hover off: nothing but its lift networks burns unless they can.
            Burned burned = Touchdown.thrustAllowed(ship.landed, buoyancy) ? burnAll(burners, loads, FuelStores.of(yard, ship))
                    : burnFromGround(burners, loads, FuelStores.of(yard, ship), p -> { int i = nets.networkOf(p); return i >= 0 && networkNozzles.get(i).lift() > 0; },
                            first -> Handling.hovers(buoyancy, liveLift(nets, networkNozzles, first.burnedAt()), true));
            NozzleState[] live = liveNetworks(nets, networkNozzles, burned.burnedAt());
            for (NozzleState jets : live) liveNozzles = liveNozzles.plus(jets);
            // Old engines push directly; a multiblock engine pushes only through the jets its network reaches.
            poweredThrust = Vectoring.drive(burned.direct(), networkThrust(nets, burned.burnedAt()), live, ship.appliedThrottle < 0);
            poweredSpeed = burned.maxSpeed();
            poweredKind = burned.best();
        }
        if (settleDrive(ship, gate, poweredKind)) tellFlyer(server, ship, "message.skydock.telegraph_no_fuel");
        boolean powered = ship.powered;
        ship.nozzles = powered ? liveNozzles : NozzleState.NONE;
        if (ship.cruise && !powered) {
            ship.cruise = false;
            tellFlyer(server, ship, Touchdown.thrustAllowed(ship.landed, buoyancy) ? "message.skydock.cruise_no_fuel" : "message.skydock.cruise_overweight");
        }
        double speedLimit = powered ? speedLimit(poweredSpeed, flank, bonus) : FlightDynamics.MAX_SPEED;
        if (ship.cruise) ship.cruiseSpeed = Math.clamp(ship.cruiseSpeed + ship.throttle * .006, -speedLimit, speedLimit);
        // Re-read with the trimmed cruise speed, so cruise keeps its exact controller.
        double requested = Telegraph.demand(ship.cruise,
                ship.cruise ? FlightDynamics.cruiseThrottle(ship.velocity.dot(forward), ship.cruiseSpeed) * inertia : 0, ship.throttle, ship.telegraph);
        ship.appliedThrottle = FlightDynamics.approach(ship.appliedThrottle, Math.clamp(requested, -1, 1), FlightDynamics.THROTTLE_RAMP);
        ship.appliedClimb = FlightDynamics.approach(ship.appliedClimb, climbInput, .12);
        // The gate let a landed heavy ship burn to hover off; if its live lift jets cannot hover it this tick, it still may not move.
        boolean stayPut = landedHold(ship.landed, buoyancy, ship.nozzles.lift(), powered);
        double thrust = powered && !stayPut ? ship.appliedThrottle * FlightDynamics.ACCELERATION * poweredThrust * (flank ? Telegraph.FLANK_THRUST : 1) * bonus.speed() / inertia : 0;
        Vec3 lateral = new Vec3(ship.velocity.x, 0, ship.velocity.z).subtract(forward.scale(ship.velocity.dot(forward)));
        double push = stayPut ? 0 : Handling.slidePush(powered, ship.nozzles.slideSide(), ship.slide, inertia);
        Vec3 right = ShipPose.rotate(new Vec3(1, 0, 0), ship.pose.yaw());
        Vec3 velocity = ship.velocity.multiply(FlightDynamics.DRAG, .9, FlightDynamics.DRAG).subtract(lateral.scale(Handling.slideDamping(handling.authority(), push != 0)))
                .add(forward.scale(thrust)).add(right.scale(push));
        double vertical = Vectoring.vertical(buoyancy, ship.appliedClimb, ship.nozzles, powered);
        velocity = new Vec3(velocity.x, velocity.y * .75 + vertical * .25, velocity.z);
        double horizontalLimit = Touchdown.speedLimit(speedLimit, ship.landed);
        if (velocity.horizontalDistance() > horizontalLimit) {
            double scale = horizontalLimit / velocity.horizontalDistance(); velocity = new Vec3(velocity.x * scale, velocity.y, velocity.z * scale);
        }
        double hullLength = Math.max(ship.hullBounds().getXsize(), ship.hullBounds().getZsize());
        double turnFactor = Handling.turnFactor(handling.fins(), airflow, ship.nozzles.turnSide());
        ship.yawVelocity = turnStep(ship.yawVelocity, steeringInput, powered, FlightDynamics.turnRate(ship.mass, hullLength, bonus.turnRate()), turnFactor, handling.authority());
        double turn = ship.yawVelocity;
        if (Touchdown.probes(ship.landed, velocity, turn)) ship.landed = Touchdown.stillLanded(skidClearances(world, ship, ship.pose));
        ship.output = powered ? Math.clamp(ship.appliedThrottle, -1, 1) : 0;
        // A hovering hull cannot move into terrain, so skip the full-envelope collision scan.
        if (velocity.lengthSqr() < 1e-8 && Math.abs(turn) < 1e-6) { ship.velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.blocked = false; return; }
        AABB hull = ship.reach();
        double arc = ShipDamage.turnArc(turn, ShipDamage.hullRadius(ship));
        // One box covers the whole tick: both end poses, widened by the arc any hull point sweeps while turning.
        ShipPose end = new ShipPose(ship.pose.x() + velocity.x, ship.pose.y() + velocity.y, ship.pose.z() + velocity.z, ship.pose.yaw() + turn);
        AABB swept = ship.transform().toWorld(hull).minmax(end.transform().toWorld(hull)).inflate(arc + .05);
        Terrain terrain = terrain(world, swept);
        if (terrain == Terrain.UNLOADED) {
            // Hold at the edge of loaded terrain instead of flying into chunks that could load around the hull.
            ship.velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.blocked = false;
            ShipManager.forceTickets(server, ship);
            return;
        }
        List<Ship> neighbors = ShipManager.ships(world).stream().filter(other -> other != ship && other.hullWorldBounds().intersects(swept)).toList();
        boolean inside = swept.minY >= world.getMinBuildHeight() && swept.maxY < world.getMaxBuildHeight() && world.getWorldBorder().isWithinBounds(swept);
        // One look at the blocks serves every step of the tick: one she plows away meanwhile only costs a test too many.
        TerrainScan ground = terrain == Terrain.SOLID ? ground(world, ship, swept) : TerrainScan.NONE;
        boolean clear = ground.isEmpty() && neighbors.isEmpty() && inside;
        int steps = clear ? 1 : Math.max(1, (int) Math.ceil((velocity.length() + arc) / STEP));
        ship.blocked = false;
        for (int i = 0; i < steps; i++) {
            ShipPose next = new ShipPose(ship.pose.x() + velocity.x / steps, ship.pose.y() + velocity.y / steps,
                    ship.pose.z() + velocity.z / steps, ship.pose.yaw() + turn / steps);
            if (!clear && collides(world, ship, next, ground, neighbors, inside)) {
                if (i == 0 && slipOff(world, ship, ground, neighbors)) break;
                // With terrain damage on, a fast hull breaks the soft blocks it meets; if that clears the way it flies on, slower.
                double ploughed = ground.isEmpty() ? 0 : ShipDamage.plough(world, ship, next, velocity, turn);
                if (ploughed > 0 && !collides(world, ship, next, ground, neighbors, inside)) {
                    velocity = ShipDamage.ploughed(ship, velocity, turn, ploughed);
                    ship.pose = next;
                    continue;
                }
                Vec3 impact = velocity;
                // Classified before the resets; ship.pose is still the pose the ship comes to rest at.
                List<BlockPos> skids = skidContacts(world, ship, next, impact, arc, ground, neighbors);
                ship.blocked = true; velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.cruise = false; ship.appliedThrottle = 0;
                ship.telegraph = Telegraph.STOP;
                ship.holdAltitude = ship.headingLock = Double.NaN;
                if (skids != null) { if (!ship.landed) settle(world, ship, ship.pose, skids); ship.landed = true; ship.blocked = false; Autopilot.touchedDown(server, ship); }
                else { Autopilot.collided(server, ship); ShipDamage.impact(server, world, ship, next, impact, turn, neighbors, ploughed); }
                break;
            }
            ship.pose = next;
        }
        ship.velocity = velocity;
    }
    /**
     * Lifts or lowers a hull that stands in something by half a block, if that frees her. Older versions noticed the fences she came down on, or the
     * roof her own ran into, only once they stood almost half a block deep, and left her there.
     */
    private static boolean slipOff(ServerLevel world, Ship ship, TerrainScan ground, List<Ship> neighbors) {
        if (!collides(world, ship, ship.pose, ground, neighbors, false)) return false;
        for (double up : new double[] {.5, -.5}) {
            ShipPose off = new ShipPose(ship.pose.x(), ship.pose.y() + up, ship.pose.z(), ship.pose.yaw());
            if (!collides(world, ship, off, ground, neighbors, false)) { ship.pose = off; return true; }
        }
        return false;
    }
    /**
     * The contact cells when the stop at {@code pose} is a touchdown on landing skids, else null. Only hulls with skids moving
     * within both landing limits pay for the contact scan; the turn counts as {@link ShipDamage} counts it, by the arc swept.
     */
    private static List<BlockPos> skidContacts(ServerLevel world, Ship ship, ShipPose pose, Vec3 impact, double arc, TerrainScan ground, List<Ship> neighbors) {
        if (ship.skidSurfaces().isEmpty()) return null;
        double vertical = Math.abs(impact.y) * 20, horizontal = (impact.horizontalDistance() + arc) * 20;
        if (!(vertical <= Touchdown.MAX_VERTICAL_BPS && horizontal <= Touchdown.MAX_HORIZONTAL_BPS)) return null;
        Set<Ship> struck = new LinkedHashSet<>();
        List<BlockPos> contacts = ShipDamage.contacts(world, ship, pose, ground, neighbors, struck, new boolean[1]);
        List<BlockState> states = contacts.stream().map(ship::state).toList();
        boolean touchdown = Touchdown.touchdown(states, state -> state.is(SkydockBlocks.LANDING_CONTACTS), vertical, horizontal, !struck.isEmpty());
        return Touchdown.landsOn(touchdown, skidClearances(world, ship, ship.pose)) ? contacts : null;
    }
    /** A thud at the bottom centre of the hull, and dust from the ground under up to eight of the touching skids. */
    private static void settle(ServerLevel world, Ship ship, ShipPose pose, List<BlockPos> contacts) {
        AABB hull = ship.hullBounds();
        Vec3 bottom = pose.toWorld(new Vec3(hull.getCenter().x, hull.minY, hull.getCenter().z));
        world.playSound(null, bottom.x, bottom.y, bottom.z, SkydockSounds.SKID_TOUCHDOWN.get(), SoundSource.BLOCKS, 1, .9f);
        for (BlockPos cell : contacts.subList(0, Math.min(8, contacts.size()))) {
            Vec3 at = pose.toWorld(Vec3.atBottomCenterOf(cell).subtract(ship.center()));
            BlockState ground = world.getBlockState(BlockPos.containing(at.x, at.y - .05, at.z));
            if (ground.isAir()) continue;
            world.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y, at.z, 6, .25, .05, .25, 0);
        }
    }
    /**
     * The gap below each landing-skid box at {@code pose} to the highest collision box within {@link Touchdown#PROBE} under its footprint.
     * A block's whole shape comes back once any part meets the probe, so only the boxes that themselves reach into it count as ground.
     */
    static List<Double> skidClearances(ServerLevel world, Ship ship, ShipPose pose) {
        ShipPose.Transform transform = pose.transform();
        List<Double> clearances = new ArrayList<>();
        for (Ship.Surface skid : ship.skidSurfaces()) {
            AABB box = transform.toWorld(skid.box());
            AABB probe = new AABB(box.minX, box.minY - Touchdown.PROBE - 1e-3, box.minZ, box.maxX, box.minY, box.maxZ);
            List<AABB> below = new ArrayList<>();
            for (VoxelShape shape : world.getBlockCollisions(null, probe)) for (AABB part : shape.toAabbs()) if (part.intersects(probe)) below.add(part);
            clearances.add(Touchdown.clearance(box, below));
        }
        return clearances;
    }
    /** One tick of yaw velocity: steering scaled by the turn factor up to {@link Handling#MAX_TURN}, ramped or settled at the stabilisers' steps. */
    static double turnStep(double yawVelocity, double steering, boolean powered, double turnRate, double turnFactor, double authority) {
        double desired = powered ? steering * Math.min(Handling.MAX_TURN, turnRate * turnFactor) : 0;
        return FlightDynamics.approach(yawVelocity, desired, desired == 0 ? Handling.settleStep(authority) : Handling.rampStep(authority));
    }
    /** A moored ship rests: no motion, no cruise, the telegraph at STOP and the engines idle. */
    static void idle(Ship ship) {
        ship.velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.cruise = false; ship.telegraph = Telegraph.STOP;
        ship.appliedThrottle = ship.appliedClimb = ship.output = 0; ship.powered = false; ship.bestKind = null; ship.nozzles = NozzleState.NONE;
    }
    /**
     * What the engines burned this tick: the thrust of the old engines that burned ({@code direct}) and of the multiblock engines
     * ({@code multiblock}), the fastest limit and best kind among them (null when none burned), and each multiblock engine that
     * burned with its thrust.
     */
    record Burned(double direct, double multiblock, double maxSpeed, EngineKind best, Map<BlockPos, Double> burnedAt) {
        /** Both burns together. */
        Burned plus(Burned o) {
            Map<BlockPos, Double> at = new LinkedHashMap<>(burnedAt);
            at.putAll(o.burnedAt);
            EngineKind kind = best == null || o.best != null && o.best.rank() > best.rank() ? o.best : best;
            return new Burned(direct + o.direct, multiblock + o.multiblock, Math.max(maxSpeed, o.maxSpeed), kind, Collections.unmodifiableMap(at));
        }
    }
    /**
     * Burns a landed ship's {@code lifting} engines (those on a network with lift jets) first, and the rest only when what burned
     * {@code hovers} the ship, so no other engine burns while the ship stays put on its skids.
     */
    static Burned burnFromGround(Map<BlockPos, Burner> burners, ToDoubleFunction<BlockPos> load, FuelStores stores, Predicate<BlockPos> lifting, Predicate<Burned> hovers) {
        Map<BlockPos, Burner> lift = new LinkedHashMap<>(), rest = new LinkedHashMap<>();
        burners.forEach((p, b) -> (lifting.test(p) ? lift : rest).put(p, b));
        Burned first = burnAll(lift, load, stores);
        return hovers.test(first) ? first.plus(burnAll(rest, load, stores)) : first;
    }
    /** The lift jets of the networks with an engine that burned. */
    static int liveLift(DriveNetworks nets, List<NozzleState> networkNozzles, Map<BlockPos, Double> burned) {
        int lift = 0;
        for (NozzleState jets : liveNetworks(nets, networkNozzles, burned)) lift += jets.lift();
        return lift;
    }
    /** Burns every engine once, each at its own {@code load}, in the map's order (the first to run short draws the stores first). */
    static Burned burnAll(Map<BlockPos, Burner> burners, ToDoubleFunction<BlockPos> load, FuelStores stores) {
        double direct = 0, multiblock = 0, maxSpeed = 0;
        EngineKind best = null;
        Map<BlockPos, Double> burnedAt = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, Burner> entry : burners.entrySet()) {
            Burner burner = entry.getValue();
            if (!burner.burn(load.applyAsDouble(entry.getKey()), stores)) continue;
            double thrust = burner.thrust();
            if (burner.direct()) direct += thrust;
            else { multiblock += thrust; burnedAt.put(entry.getKey(), thrust); }
            maxSpeed = Math.max(maxSpeed, burner.maxSpeed());
            // A Burner that burned has a kind: an unformed controller, whose kind is null, never burns.
            EngineKind kind = burner.kind();
            assert kind != null : "a burning engine without a kind at " + entry.getKey();
            if (best == null || kind.rank() > best.rank()) best = kind;
        }
        return new Burned(direct, multiblock, maxSpeed, best, Collections.unmodifiableMap(burnedAt));
    }
    /** Whether the engines are asked to burn this tick: cruise, held input, residual throttle, steering or a telegraph demand. */
    static boolean burnGate(boolean cruise, float throttle, double appliedThrottle, double steeringInput, double demand) {
        return cruise || Math.abs(throttle) > .001 || Math.abs(appliedThrottle) > .001 || Math.abs(steeringInput) > .01 || Math.abs(demand) > .001;
    }
    /** Whether the engines are asked to burn, as {@link #burnGate(boolean, float, double, double, double)}, or a slide is held. */
    static boolean burnGate(boolean cruise, float throttle, double appliedThrottle, double steeringInput, double demand, float slide) {
        return burnGate(cruise, throttle, appliedThrottle, steeringInput, demand) || Math.abs(slide) > .01;
    }
    /**
     * The tick's gate: the engines are {@code asked} or a jet they reach is in use, and the ship is airborne, buoyant or about to hover
     * off ({@code hoverWanted}): a landed ship too heavy to fly still lifts off on four lift jets while held.
     */
    static boolean gate(boolean asked, NozzleState fitted, double nozzleClimb, double slide, boolean landed, double buoyancy, boolean hoverWanted) {
        return (asked || Vectoring.burns(fitted, nozzleClimb, slide)) && (Touchdown.thrustAllowed(landed, buoyancy) || hoverWanted);
    }
    /** Whether a landed ship stays put this tick: it has no lift to spare and its live lift jets ({@code liveLift}) cannot hover it. */
    static boolean landedHold(boolean landed, double buoyancy, int liveLift, boolean powered) {
        return !Touchdown.thrustAllowed(landed, buoyancy) && !Handling.hovers(buoyancy, liveLift, powered);
    }
    /**
     * Whether the lift jets hover the ship this tick ({@link Vectoring#hoverWanted}); on the ground only while asked to climb (by the pilot,
     * a hold or a glide), so a seated pilot doing nothing burns nothing.
     */
    static boolean hoverWanted(double buoyancy, int fittedLift, boolean held, boolean landed, double climbInput) {
        return Vectoring.hoverWanted(buoyancy, fittedLift, held) && (!landed || climbInput > .01);
    }
    /**
     * Whether a held, airborne ship too heavy to hover ({@code buoyancy} at or below -.25) with four or more fitted lift jets burns them
     * as at full climb to slow its sink to half rate, with no input; a landed ship burns nothing.
     */
    static boolean sinkSlowed(double buoyancy, int fittedLift, boolean held, boolean landed) {
        return held && !landed && fittedLift >= 4 && buoyancy <= -.25;
    }
    /** The climb the jets answer to: full while the ship hovers, so its lift jets burn and open the gate, else the climb input. */
    static double nozzleClimb(boolean hoverWanted, double climbInput) { return hoverWanted ? 1 : climbInput; }
    /** Whether anyone or anything holds the ship: a pilot, an autopilot, cruise or a driven telegraph. */
    static boolean held(Ship ship) { return ship.pilot != null || ship.autopilot != null || ship.cruise || ship.telegraph != Telegraph.STOP; }
    /** Fuel load per engine for the tick; FLANK burns {@link Telegraph#FLANK_FUEL} times as much. */
    static double burnLoad(double appliedThrottle, double steeringInput, double demand, boolean cruise, boolean flank) {
        return FlightDynamics.effectiveLoad(appliedThrottle, steeringInput, demand, cruise) * (flank ? Telegraph.FLANK_FUEL : 1);
    }
    /** An engine's fuel load divided by the pilot's fuel efficiency. */
    static double pilotLoad(double load, PilotAttributes.Bonus bonus) { return load / bonus.fuelEfficiency(); }
    /** The powered speed limit: the best burning engine's top speed, raised at FLANK and scaled by the pilot's speed bonus. */
    static double speedLimit(double poweredSpeed, boolean flank, PilotAttributes.Bonus bonus) {
        return poweredSpeed * (flank ? Telegraph.FLANK_SPEED : 1) * bonus.speed();
    }
    /** As the five-argument load, raised to the jets' load while the engine's jets are {@code vectored} (in use). */
    static double burnLoad(double appliedThrottle, double steeringInput, double demand, boolean cruise, boolean flank, boolean vectored, double climb, double slide) {
        return Handling.nozzleLoad(FlightDynamics.effectiveLoad(appliedThrottle, steeringInput, demand, cruise), vectored, climb, slide) * (flank ? Telegraph.FLANK_FUEL : 1);
    }
    /** The load each network's engines burn: vectored when that network's own jets are in use. */
    static double[] networkLoads(List<NozzleState> networkNozzles, double appliedThrottle, double steeringInput, double demand, boolean cruise, boolean flank,
                                 double climb, double slide) {
        double[] loads = new double[networkNozzles.size()];
        for (int i = 0; i < loads.length; i++)
            loads[i] = burnLoad(appliedThrottle, steeringInput, demand, cruise, flank, Vectoring.burns(networkNozzles.get(i), climb, slide), climb, slide);
        return loads;
    }
    /** Each network's thrust: the summed thrust of its engines that burned ({@code burnedThrust}); an unburned engine adds nothing. */
    static double[] networkThrust(DriveNetworks nets, Map<BlockPos, Double> burnedThrust) {
        double[] thrust = new double[nets.networks().size()];
        for (int i = 0; i < thrust.length; i++) for (BlockPos e : nets.networks().get(i).engines()) thrust[i] += burnedThrust.getOrDefault(e, 0.0);
        return thrust;
    }
    /** Each network's jets ({@code networkNozzles}) when one of its engines burned, else {@link NozzleState#NONE}. */
    static NozzleState[] liveNetworks(DriveNetworks nets, List<NozzleState> networkNozzles, Map<BlockPos, Double> burned) {
        NozzleState[] live = new NozzleState[networkNozzles.size()];
        for (int i = 0; i < live.length; i++) {
            live[i] = NozzleState.NONE;
            for (BlockPos e : nets.networks().get(i).engines()) if (burned.containsKey(e)) { live[i] = networkNozzles.get(i); break; }
        }
        return live;
    }
    /** Records which engines burned, and rings a driven telegraph back to STOP when they ran dry; true when the flyer must be told. */
    static boolean settleDrive(Ship ship, boolean gate, EngineKind poweredKind) {
        ship.powered = poweredKind != null;
        ship.bestKind = poweredKind;
        if (!Telegraph.runsDry(gate, ship.engines, ship.telegraph, ship.powered)) return false;
        ship.telegraph = Telegraph.STOP;
        return true;
    }
    /** Tells whoever is flying, the pilot (who may be a teammate) or else the owner. */
    private static void tellFlyer(MinecraftServer server, Ship ship, String key) {
        var flyer = flyerOnline(server, ship);
        if (flyer != null) ShipManager.tell(flyer, key);
    }
    /** Whoever answers for the ship's flight: the pilot, or the owner when nobody holds the helm (a released helm leaves the telegraph rung). */
    static UUID flyer(Ship ship) { return ship.pilot != null ? ship.pilot : ship.owner; }
    static ServerPlayer flyerOnline(MinecraftServer server, Ship ship) { UUID id = flyer(ship); return id == null ? null : server.getPlayerList().getPlayer(id); }
    private enum Terrain { EMPTY, SOLID, UNLOADED }
    /** Classifies the chunk sections under a box without touching individual blocks; open sky is the common case. The block below counts too: a fence stands half a block out of its cell. */
    private static Terrain terrain(ServerLevel world, AABB box) {
        int minSection = Math.max(world.getMinSection(), SectionPos.blockToSectionCoord(Mth.floor(box.minY) - 1));
        int maxSection = Math.min(world.getMaxSection() - 1, SectionPos.blockToSectionCoord(Mth.floor(box.maxY)));
        boolean solid = false;
        for (int x = SectionPos.blockToSectionCoord(Mth.floor(box.minX)); x <= SectionPos.blockToSectionCoord(Mth.floor(box.maxX)); x++)
            for (int z = SectionPos.blockToSectionCoord(Mth.floor(box.minZ)); z <= SectionPos.blockToSectionCoord(Mth.floor(box.maxZ)); z++) {
                LevelChunk chunk = world.getChunkSource().getChunkNow(x, z);
                if (chunk == null) return Terrain.UNLOADED;
                for (int y = minSection; y <= maxSection && !solid; y++)
                    if (!chunk.getSection(chunk.getSectionIndexFromSectionY(y)).hasOnlyAir()) solid = true;
            }
        return solid ? Terrain.SOLID : Terrain.EMPTY;
    }
    public static double installedMaxSpeed(Ship ship) {
        double result = FlightDynamics.MAX_SPEED;
        for (BlockPos p : ship.enginePositions()) result = Math.max(result, HullStats.Classifier.TAGS.maxSpeed(ship.state(p)));
        return result;
    }
    /** Whether terrain, or the bottom of the world, stops the hull a quarter block below its pose: a sunk ship lying on the ground. */
    static boolean grounded(ServerLevel world, Ship ship) {
        ShipPose below = new ShipPose(ship.pose.x(), ship.pose.y() - .25, ship.pose.z(), ship.pose.yaw());
        return collides(world, ship, below, ground(world, ship, below), List.of(), false);
    }
    /** Whether water and lava stop the hull as terrain does: an NPC ship never flies into the sea, and its wreck comes to rest on it. */
    static boolean fluidIsTerrain(Ship ship) { return ship.kind != ShipKind.PLAYER; }
    /** The lift that holds the ship up: none for a wreck, which sinks whatever its envelopes would carry. */
    static double buoyantLift(Ship ship) { return ship.wrecked ? 0 : ship.lift; }
    /** The cells one scan may read for each surface it can save a test. One test takes as long as reading some 170 cells, and a ship under way tests hers several times a tick. */
    private static final double SCAN_PER_SURFACE = 256;

    /** The blocks in {@code area} that may stop the ship. A few surfaces far apart are cheaper to test one by one than all the space between them is to read. */
    static TerrainScan ground(ServerLevel world, Ship ship, AABB area) {
        double cells = area.getXsize() * area.getYsize() * area.getZsize();
        return cells > SCAN_PER_SURFACE * ship.surfaceCollisionBoxes().size() ? TerrainScan.UNREAD : TerrainScan.of(world, area, fluidIsTerrain(ship), true);
    }
    /** The blocks that may stop the ship at {@code pose} alone. */
    static TerrainScan ground(ServerLevel world, Ship ship, ShipPose pose) { return ground(world, ship, pose.transform().toWorld(ship.reach())); }

    /** Whether the ship cannot be at {@code pose}: a block of {@code ground}, another ship or, unless it is known to be {@code inside}, the edge of the world is in the way. */
    static boolean collides(ServerLevel world, Ship ship, ShipPose pose, TerrainScan ground, List<Ship> neighbors, boolean inside) {
        ShipPose.Transform transform = pose.transform();
        AABB bounds = transform.toWorld(ship.hullBounds());
        if (!inside && (bounds.minY < world.getMinBuildHeight() || bounds.maxY >= world.getMaxBuildHeight() || !world.getWorldBorder().isWithinBounds(bounds))) return true;
        if (!ground.isEmpty()) {
            boolean fluid = fluidIsTerrain(ship);
            for (Ship.Surface surface : ship.surfaceCollisionBoxes()) {
                AABB box = transform.toWorld(surface.box()).deflate(1e-5);
                if (ground.meets(box) && (world.getBlockCollisions(null, box).iterator().hasNext() || fluid && world.containsAnyLiquid(box))) return true;
            }
        }
        for (Ship other : neighbors) if (other.hullWorldBounds().intersects(bounds) && near(ship.hullBounds(), pose, other.hullBounds(), other.pose)) {
            AABB overlap = other.hullWorldBounds().intersect(bounds);
            for (VoxelShape box : ShipCollision.hullShapes(other, other.pose, overlap))
                if (!ShipCollision.hullShapes(ship, pose, box.bounds().deflate(1e-5)).isEmpty()) return true;
        }
        return false;
    }

    /**
     * Whether two hulls come within a block of each other in plan, seen along the sides of either one: the box round a turned cell reaches
     * half a block past it on each hull. Ships side by side at an angle overlap in their boxes along the world's axes without coming near,
     * and testing them cell by cell is slow.
     */
    static boolean near(AABB hull, ShipPose pose, AABB other, ShipPose otherPose) {
        return beside(hull, pose, other, otherPose) && beside(other, otherPose, hull, pose);
    }
    private static boolean beside(AABB hull, ShipPose pose, AABB other, ShipPose otherPose) {
        Vec3 at = pose.toLocal(new Vec3(otherPose.x(), otherPose.y(), otherPose.z()));
        AABB seen = new ShipPose(at.x, at.y, at.z, otherPose.yaw() - pose.yaw()).transform().toWorld(other);
        return seen.minX < hull.maxX + 1 && seen.maxX > hull.minX - 1 && seen.minZ < hull.maxZ + 1 && seen.maxZ > hull.minZ - 1;
    }
}
