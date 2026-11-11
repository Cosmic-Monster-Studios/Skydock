package dev.skydock.pirate;

import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.PodCargo;
import dev.skydock.cargo.PodEntity;
import dev.skydock.cargo.Rewards;
import dev.skydock.cargo.Shop;
import dev.skydock.network.ShipNetwork;
import dev.skydock.ship.Autopilot;
import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.NpcShips;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipEdits;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipSavedData;
import dev.skydock.ship.ShipTransfer;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Sunk pirate ships. Their containers open to the crews credited with the sinking first, then to anyone, until the wreck is gone. */
public final class Wrecks {
    private Wrecks() {}
    /** How long, in ticks, a wreck's containers can be opened at all: ten minutes. */
    public static final int WINDOW = 12_000;
    /** How long, in ticks, only the credited crews may open them: two minutes. */
    public static final int CREDITED_ONLY = 2_400;
    /** Ticks with no player near after which a wreck breaks up early: a minute. */
    public static final int ALONE = 1_200;
    /** When players near a wreck are warned it will break up: a minute before. */
    public static final int WARN_AT = 10_800;
    /** Blocks beside the hull, and above its top, that released pods leave from. */
    static final double RELEASE_CLEAR = 2;
    /** When a ship was wrecked (overworld game time) and the players credited with sinking it. */
    public record Wreck(long wreckedAt, Set<UUID> credited) {}
    private static final Map<UUID, Wreck> WRECKS = new HashMap<>();

    public static void record(UUID ship, long wreckedAt, Set<UUID> credited) { WRECKS.put(ship, new Wreck(wreckedAt, Set.copyOf(credited))); }
    public static void forget(UUID ship) { WRECKS.remove(ship); }
    public static void clear() { WRECKS.clear(); }

    /** Whether {@code player} may open {@code ship}'s containers at {@code now}; false for a ship with no wreck on record. */
    public static boolean mayLoot(UUID player, UUID ship, long now) {
        Wreck wreck = WRECKS.get(ship);
        return wreck != null && mayLoot(now - wreck.wreckedAt(), wreck.credited().contains(player));
    }
    /** Whether {@code ship} is a wreck still in its credited-only window at {@code now}, so others are told to wait rather than refused outright. */
    public static boolean creditedOnly(UUID ship, long now) {
        Wreck wreck = WRECKS.get(ship);
        if (wreck == null) return false;
        long age = now - wreck.wreckedAt();
        return age >= 0 && age < CREDITED_ONLY;
    }
    /** The loot rule on its own: {@code age} ticks after the wreck, by a credited player or not. Time that ran backwards opens nothing. */
    public static boolean mayLoot(long age, boolean credited) {
        if (age < 0 || age >= WINDOW) return false;
        return credited || age >= CREDITED_ONLY;
    }

    /** A wreck breaks up when its time is out or after a minute with nobody near. */
    static boolean breaksUp(long age, int aloneTicks) { return age >= WINDOW || aloneTicks >= ALONE; }
    /** The breaking-up warning goes out once, in the last minute. */
    static boolean warns(long age, boolean warned) { return !warned && age >= WARN_AT && age < WINDOW; }
    /** Its stolen pods leave once: when it comes to rest, or as it breaks up. */
    static boolean releases(boolean released, boolean atRest, boolean breakingUp) { return !released && (atRest || breakingUp); }

    /**
     * Where released pods leave a wreck: on the edge of its footprint grown by {@link #RELEASE_CLEAR}, on the side facing {@code toward}
     * (the +x side for null, or for a point straight above or below the middle), {@link #RELEASE_CLEAR} above its top. Pods pass through
     * hulls, so one let go over the wreck would fall through it into the sea.
     */
    static Vec3 releasePoint(AABB hull, Vec3 toward) {
        AABB box = hull.inflate(RELEASE_CLEAR, 0, RELEASE_CLEAR);
        Vec3 c = box.getCenter();
        double dx = toward == null ? 0 : toward.x - c.x, dz = toward == null ? 0 : toward.z - c.z;
        if (dx * dx + dz * dz < 1e-6) { dx = 1; dz = 0; }
        double hx = box.getXsize() / 2, hz = box.getZsize() / 2, y = hull.maxY + RELEASE_CLEAR;
        double tx = dx == 0 ? Double.POSITIVE_INFINITY : hx / Math.abs(dx), tz = dz == 0 ? Double.POSITIVE_INFINITY : hz / Math.abs(dz);
        if (tx <= tz) return new Vec3(c.x + Math.signum(dx) * hx, y, c.z + dz * tx);
        return new Vec3(c.x + dx * tz, y, c.z + Math.signum(dz) * hz);
    }

    /**
     * The pirate is crippled: its brain lets go, it goes dark and sinks, the players near hear its core fail, every credited crew is paid,
     * and the wreck's loot window opens. The hunt ends here.
     */
    public static void wreck(MinecraftServer server, PirateEncounter e, Ship pirate) {
        long now = server.overworld().getGameTime();
        Autopilot.end(server, pirate, null);
        e.state = PirateBrain.State.CRIPPLED;
        pirate.wrecked = true;
        pirate.telegraph = Telegraph.STOP; pirate.cruise = false; pirate.appliedThrottle = 0;
        // its engines go dark at once: no fuel, no power and no output reach clients, so no glow, plume or smoke
        pirate.endurance = DriveTelemetry.reported(pirate.endurance, true); pirate.powered = false; pirate.output = 0;
        pirate.holdAltitude = pirate.headingLock = Double.NaN;
        Map<BlockPos, BlockState> doused = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, BlockState> cell : pirate.blocks.entrySet()) {
            BlockState state = cell.getValue();
            if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT)) doused.put(cell.getKey(), state.setValue(BlockStateProperties.LIT, false));
        }
        // Dousing bumps the revision and resends the hull; with nothing doused, the Wrecked header still has to reach clients.
        if (doused.isEmpty() || ShipEdits.setStates(server, pirate, doused) == 0) { pirate.revision++; ShipNetwork.syncPlayers(server); }
        Component name = Component.translatable(pirate.name);
        ServerLevel level = server.getLevel(pirate.dimension);
        if (level != null) for (ServerPlayer player : near(level, PirateDirector.centre(pirate))) ShipManager.tell(player, "message.skydock.pirate_core_failed", name);
        PirateFleet.Bounty bounty = PirateFleet.bounty();
        int reputation = bounty.reputation().getOrDefault(e.pattern.tier(), 0);
        Set<UUID> credited = e.credit.credited(now);
        CargoSavedData cargo = CargoSavedData.get(server);
        for (UUID player : credited) {
            Rewards.Grant grant = PirateCredit.grant(reputation, bounty.firstSinking(), cargo.peek(player).unlocked);
            if (grant.pattern() != null) Rewards.grant(server, player, grant, "message.skydock.pirate_sunk_first", name, reputation, Shop.patternName(grant.pattern()));
            else Rewards.grant(server, player, grant, "message.skydock.pirate_sunk", name, reputation);
        }
        record(pirate.id, now, credited);
        e.wreckedAt = now;
        e.phase = PirateEncounter.Phase.WRECK;
        PirateDirector.LAST.put(e.target, now);
    }

    /**
     * One second of a wreck: counts the time with nobody near, lets its stolen pods go once it is at rest, warns a minute before it breaks
     * up, and breaks it up. Called once a second only, since each call counts twenty ticks alone.
     */
    public static void tick(MinecraftServer server, PirateEncounter e, Ship pirate) {
        long now = server.overworld().getGameTime(), age = now - e.wreckedAt;
        ServerLevel level = server.getLevel(pirate.dimension);
        Vec3 at = PirateDirector.centre(pirate);
        ServerPlayer nearest = level == null ? null : PirateDirector.nearestPlayer(level, at);
        boolean alone = nearest == null || nearest.position().distanceTo(at) > PirateBrain.CONTACT_RANGE;
        e.aloneTicks = PirateBrain.count(alone, e.aloneTicks);
        boolean breaking = breaksUp(age, e.aloneTicks);
        if (releases(e.released, pirate.blocked, breaking)) {
            e.released = true;
            List<PodCargo> stolen = NpcShips.takeStolen(ShipSavedData.get(server), pirate.id);
            if (level != null && !stolen.isEmpty()) {
                Vec3 from = releasePoint(pirate.hullWorldBounds(), alone ? null : nearest.position());
                for (PodCargo pod : stolen) PodEntity.throwOut(level, pod, from, new Vec3(0, .2, 0));
            } else if (!stolen.isEmpty()) NpcShips.settleAndTell(server, stolen);
            ShipTransfer.flush(server);
        }
        if (warns(age, e.warned)) {
            e.warned = true;
            if (level != null) for (ServerPlayer player : near(level, at)) ShipManager.tell(player, "message.skydock.pirate_wreck_breaking", Component.translatable(pirate.name));
        }
        if (breaking) {
            NpcShips.remove(server, pirate);
            forget(pirate.id);
            PirateDirector.ENCOUNTERS.remove(e.id);
        }
    }

    /** Players in {@code level} within {@link PirateBrain#CONTACT_RANGE} of {@code at}. */
    static List<ServerPlayer> near(ServerLevel level, Vec3 at) {
        double r = PirateBrain.CONTACT_RANGE * PirateBrain.CONTACT_RANGE;
        return level.players().stream().filter(p -> p.position().distanceToSqr(at) <= r).toList();
    }
}
