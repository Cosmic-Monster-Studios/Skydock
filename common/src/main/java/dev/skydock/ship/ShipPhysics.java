package dev.skydock.ship;

import dev.skydock.block.*;
import dev.skydock.engine.Burner;
import dev.skydock.engine.FuelStores;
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
import java.util.function.IntSupplier;
import java.util.function.ToDoubleFunction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShipPhysics {
    public static void step(MinecraftServer server, ServerLevel world, Ship ship) {
        if (ship.moored) { idle(ship); return; }
        double buoyancy = ship.mass <= 0 ? 0 : (ship.lift - ship.mass) / ship.mass;
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), ship.pose.yaw());
        double inertia = FlightDynamics.inertia(ship.mass);
        Handling handling = ship.handling();
        double turnFactor = Handling.turnFactor(handling.fins(), Handling.airflow(ship.velocity.horizontalDistance()), 0);
        // Holds drive local copies of the pilot's inputs; the raw input fields stay the pilot's.
        double climbInput = ship.climb, steeringInput = ship.steering;
        if (!Double.isNaN(ship.holdAltitude)) {
            ship.holdAltitude = FlightDynamics.moveHoldTarget(ship.holdAltitude, ship.pose.y(), ship.climb);
            climbInput = FlightDynamics.holdClimb(ship.holdAltitude, ship.pose.y(), ship.velocity.y);
        }
        if (!Double.isNaN(ship.headingLock)) {
            ship.headingLock = Mth.positiveModulo(ship.headingLock + ship.steering * 1.5, 360);
            steeringInput = FlightDynamics.headingSteer(ship.headingLock, ship.pose.yaw(), ship.yawVelocity) / turnFactor;
        }
        double cruiseRequested = ship.cruise ? FlightDynamics.cruiseThrottle(ship.velocity.dot(forward), ship.cruiseSpeed) * inertia : 0;
        double demand = Telegraph.demand(ship.cruise, cruiseRequested, ship.throttle, ship.telegraph);
        boolean flank = Telegraph.flank(ship.cruise, ship.throttle, ship.telegraph);
        EngineKind poweredKind = null;
        double poweredSpeed = 0;
        double poweredThrust = 0;
        // A landed ship with no lift to spare cannot move, so its engines neither burn nor show output.
        boolean gate = burnGate(ship.cruise, ship.throttle, ship.appliedThrottle, steeringInput, demand) && Touchdown.thrustAllowed(ship.landed, buoyancy);
        if (gate) {
            ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
            double load = burnLoad(ship.appliedThrottle, steeringInput, demand, ship.cruise, flank);
            Map<BlockPos, Burner> burners = new LinkedHashMap<>();
            for (BlockPos p : ship.enginePositions()) if (yard.getBlockEntity(ship.yard.offset(p)) instanceof Burner burner) burners.put(p, burner);
            Burned burned = burnAll(burners, p -> load, FuelStores.of(yard, ship));
            poweredThrust = burned.direct() + burned.multiblock();
            poweredSpeed = burned.maxSpeed();
            poweredKind = burned.best();
        }
        if (settleDrive(ship, gate, poweredKind)) tellFlyer(server, ship, "message.skydock.telegraph_no_fuel");
        boolean powered = ship.powered;
        if (ship.cruise && !powered) {
            ship.cruise = false;
            tellFlyer(server, ship, Touchdown.thrustAllowed(ship.landed, buoyancy) ? "message.skydock.cruise_no_fuel" : "message.skydock.cruise_overweight");
        }
        double speedLimit = powered ? poweredSpeed * (flank ? Telegraph.FLANK_SPEED : 1) : FlightDynamics.MAX_SPEED;
        if (ship.cruise) ship.cruiseSpeed = Math.clamp(ship.cruiseSpeed + ship.throttle * .006, -speedLimit, speedLimit);
        // Re-read with the trimmed cruise speed, so cruise keeps its exact controller.
        double requested = Telegraph.demand(ship.cruise,
                ship.cruise ? FlightDynamics.cruiseThrottle(ship.velocity.dot(forward), ship.cruiseSpeed) * inertia : 0, ship.throttle, ship.telegraph);
        ship.appliedThrottle = FlightDynamics.approach(ship.appliedThrottle, Math.clamp(requested, -1, 1), .1);
        ship.appliedClimb = FlightDynamics.approach(ship.appliedClimb, climbInput, .12);
        double thrust = powered ? ship.appliedThrottle * FlightDynamics.ACCELERATION * poweredThrust * (flank ? Telegraph.FLANK_THRUST : 1) / inertia : 0;
        Vec3 lateral = new Vec3(ship.velocity.x, 0, ship.velocity.z).subtract(forward.scale(ship.velocity.dot(forward)));
        int liveSide = 0;
        double push = Handling.slidePush(powered, liveSide, ship.slide, inertia);
        Vec3 right = ShipPose.rotate(new Vec3(1, 0, 0), ship.pose.yaw());
        Vec3 velocity = ship.velocity.multiply(.97, .9, .97).subtract(lateral.scale(Handling.slideDamping(handling.authority(), push != 0)))
                .add(forward.scale(thrust)).add(right.scale(push));
        double vertical = buoyancy < 0 ? Handling.sink(buoyancy, 0, powered) : ship.appliedClimb * Handling.climbAuthority(buoyancy, 0, powered);
        velocity = new Vec3(velocity.x, velocity.y * .75 + vertical * .25, velocity.z);
        double horizontalLimit = Touchdown.speedLimit(speedLimit, ship.landed);
        if (velocity.horizontalDistance() > horizontalLimit) {
            double scale = horizontalLimit / velocity.horizontalDistance(); velocity = new Vec3(velocity.x * scale, velocity.y, velocity.z * scale);
        }
        double hullLength = Math.max(ship.hullBounds().getXsize(), ship.hullBounds().getZsize());
        ship.yawVelocity = turnStep(ship.yawVelocity, steeringInput, powered, FlightDynamics.turnRate(ship.mass, hullLength), turnFactor, handling.authority());
        double turn = ship.yawVelocity;
        if (Touchdown.probes(ship.landed, velocity, turn)) ship.landed = Touchdown.stillLanded(skidClearances(world, ship, ship.pose));
        ship.output = powered ? Math.clamp(ship.appliedThrottle, -1, 1) : 0;
        // A hovering hull cannot move into terrain, so skip the full-envelope collision scan.
        if (velocity.lengthSqr() < 1e-8 && Math.abs(turn) < 1e-6) { ship.velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.blocked = false; return; }
        AABB hull = ship.hullBounds();
        double arc = ShipDamage.turnArc(turn, ShipDamage.hullRadius(ship));
        // One box covers the whole tick: both end poses, widened by the arc any hull point sweeps while turning.
        ShipPose end = new ShipPose(ship.pose.x() + velocity.x, ship.pose.y() + velocity.y, ship.pose.z() + velocity.z, ship.pose.yaw() + turn);
        AABB swept = ship.hullWorldBounds().minmax(end.transform().toWorld(hull)).inflate(arc + .05);
        Terrain terrain = terrain(world, swept);
        if (terrain == Terrain.UNLOADED) {
            // Hold at the edge of loaded terrain instead of flying into chunks that could load around the hull.
            ship.velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.blocked = false;
            ShipManager.forceTickets(server, ship);
            return;
        }
        List<Ship> neighbors = ShipManager.ships(world).stream().filter(other -> other != ship && other.hullWorldBounds().intersects(swept)).toList();
        boolean inside = swept.minY >= world.getMinBuildHeight() && swept.maxY < world.getMaxBuildHeight() && world.getWorldBorder().isWithinBounds(swept);
        boolean clear = terrain == Terrain.EMPTY && neighbors.isEmpty() && inside;
        int steps = clear ? 1 : Math.max(1, (int) Math.ceil((velocity.length() + arc) / .2));
        ship.blocked = false;
        for (int i = 0; i < steps; i++) {
            ShipPose next = new ShipPose(ship.pose.x() + velocity.x / steps, ship.pose.y() + velocity.y / steps,
                    ship.pose.z() + velocity.z / steps, ship.pose.yaw() + turn / steps);
            if (!clear && collides(world, ship, next, terrain == Terrain.SOLID, neighbors, inside)) {
                Vec3 impact = velocity;
                // Classified before the resets; ship.pose is still the pose the ship comes to rest at.
                List<BlockPos> skids = skidContacts(world, ship, next, impact, arc, neighbors);
                ship.blocked = true; velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.cruise = false; ship.appliedThrottle = 0;
                ship.telegraph = Telegraph.STOP;
                ship.holdAltitude = ship.headingLock = Double.NaN;
                if (skids != null) { if (!ship.landed) settle(world, ship, ship.pose, skids); ship.landed = true; ship.blocked = false; Autopilot.touchedDown(server, ship); }
                else { Autopilot.collided(server, ship); ShipDamage.impact(server, world, ship, next, impact, turn, neighbors); }
                break;
            }
            ship.pose = next;
        }
        ship.velocity = velocity;
    }
    /**
     * The contact cells when the stop at {@code pose} is a touchdown on landing skids, else null. Only hulls with skids moving
     * within both landing limits pay for the contact scan; the turn counts as {@link ShipDamage} counts it, by the arc swept.
     */
    private static List<BlockPos> skidContacts(ServerLevel world, Ship ship, ShipPose pose, Vec3 impact, double arc, List<Ship> neighbors) {
        if (ship.skidSurfaces().isEmpty()) return null;
        double vertical = Math.abs(impact.y) * 20, horizontal = (impact.horizontalDistance() + arc) * 20;
        if (!(vertical <= Touchdown.MAX_VERTICAL_BPS && horizontal <= Touchdown.MAX_HORIZONTAL_BPS)) return null;
        Set<Ship> struck = new LinkedHashSet<>();
        List<BlockPos> contacts = ShipDamage.contacts(world, ship, pose, neighbors, struck);
        List<BlockState> states = contacts.stream().map(ship::state).toList();
        boolean touchdown = Touchdown.touchdown(states, state -> state.is(SkydockBlocks.SKIDS), vertical, horizontal, !struck.isEmpty());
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
        ship.appliedThrottle = ship.appliedClimb = ship.output = 0; ship.powered = false; ship.bestKind = null;
    }
    /**
     * What the engines burned this tick: the thrust of the old engines that burned ({@code direct}) and of the multiblock engines
     * ({@code multiblock}), the fastest limit and best kind among them (null when none burned), and each multiblock engine that
     * burned with its thrust.
     */
    record Burned(double direct, double multiblock, double maxSpeed, EngineKind best, Map<BlockPos, Double> burnedAt) {}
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
            EngineKind kind = burner.kind();
            if (best == null || kind.rank() > best.rank()) best = kind;
        }
        return new Burned(direct, multiblock, maxSpeed, best, Collections.unmodifiableMap(burnedAt));
    }
    /** The first non-zero draw, asking the bunkers in order and stopping there; 0 when all are empty. */
    public static int firstDraw(Iterable<IntSupplier> bunkers) {
        for (IntSupplier bunker : bunkers) { int ticks = bunker.getAsInt(); if (ticks > 0) return ticks; }
        return 0;
    }
    /** Whether the engines are asked to burn this tick: cruise, held input, residual throttle, steering or a telegraph demand. */
    static boolean burnGate(boolean cruise, float throttle, double appliedThrottle, double steeringInput, double demand) {
        return cruise || Math.abs(throttle) > .001 || Math.abs(appliedThrottle) > .001 || Math.abs(steeringInput) > .01 || Math.abs(demand) > .001;
    }
    /** Fuel load per engine for the tick; FLANK burns {@link Telegraph#FLANK_FUEL} times as much. */
    static double burnLoad(double appliedThrottle, double steeringInput, double demand, boolean cruise, boolean flank) {
        return FlightDynamics.effectiveLoad(appliedThrottle, steeringInput, demand, cruise) * (flank ? Telegraph.FLANK_FUEL : 1);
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
    /** Classifies the chunk sections under a box without touching individual blocks; open sky is the common case. */
    private static Terrain terrain(ServerLevel world, AABB box) {
        int minSection = Math.max(world.getMinSection(), SectionPos.blockToSectionCoord(Mth.floor(box.minY)));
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
        return collides(world, ship, new ShipPose(ship.pose.x(), ship.pose.y() - .25, ship.pose.z(), ship.pose.yaw()), true, List.of(), false);
    }
    static boolean collides(ServerLevel world, Ship ship, ShipPose pose, boolean terrain, List<Ship> neighbors, boolean inside) {
        ShipPose.Transform transform = pose.transform();
        AABB bounds = transform.toWorld(ship.hullBounds());
        if (!inside && (bounds.minY < world.getMinBuildHeight() || bounds.maxY >= world.getMaxBuildHeight() || !world.getWorldBorder().isWithinBounds(bounds))) return true;
        // Terrain is sampled around each surface cell rather than across the whole hull box.
        if (terrain) for (Ship.Surface surface : ship.surfaceCollisionBoxes())
            if (world.getBlockCollisions(null, transform.toWorld(surface.box()).deflate(1e-5)).iterator().hasNext()) return true;
        for (Ship other : neighbors) if (other.hullWorldBounds().intersects(bounds)) {
            AABB overlap = other.hullWorldBounds().intersect(bounds);
            for (VoxelShape box : ShipCollision.hullShapes(other, other.pose, overlap))
                if (!ShipCollision.hullShapes(ship, pose, box.bounds().deflate(1e-5)).isEmpty()) return true;
        }
        return false;
    }
}
