package dev.skydock.network;

import dev.skydock.Skydock;
import dev.skydock.block.EngineKind;
import dev.skydock.ship.Ship;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/**
 * The per-tick pose of a launched ship as a binary {@code skydock:pose} payload. Positions and yaw are doubles; everything the
 * client only extrapolates or displays is a float. {@code holdAltitude} and {@code headingLock} are NaN when the hold is off.
 * {@code pilotAnchor} is the pilot's local standing point (null unless piloted), which the client needs to carry the pilot.
 * After the flag byte come three drive bytes: the drive byte (bits 0-2 telegraph + 1, bits 3-4 the low two bits of the best burning kind, bits 5-6 autopilot mode, bit 7 the kind's third bit),
 * the signed engine output in 1/127ths, and the fuel endurance in seconds as an unsigned short. {@code loaded} (the cannon cells
 * holding a charge, whose barrels glow) follows the seated crew.
 */
public record ShipState(UUID id, long tick, double x, double y, double z, double yaw, Vec3 velocity, double yawVelocity,
                        boolean cruise, double cruiseSpeed, boolean moored, boolean blocked, UUID pilot, Vec3 pilotAnchor,
                        Map<UUID, BlockPos> seated, double mass, double lift, double holdAltitude, double headingLock, Drive drive, Set<BlockPos> loaded)
        implements CustomPacketPayload {
    public static final Type<ShipState> TYPE = new Type<>(Skydock.id("pose"));
    private static final int CRUISE = 1, MOORED = 2, BLOCKED = 4, PILOT = 8, ANCHOR = 16, POWERED = 32, LANDED = 64;
    public static final StreamCodec<FriendlyByteBuf, ShipState> CODEC = StreamCodec.of(ShipState::write, ShipState::read);

    /** A pose with no loaded cannons. */
    public ShipState(UUID id, long tick, double x, double y, double z, double yaw, Vec3 velocity, double yawVelocity, boolean cruise, double cruiseSpeed,
                     boolean moored, boolean blocked, UUID pilot, Vec3 pilotAnchor, Map<UUID, BlockPos> seated, double mass, double lift,
                     double holdAltitude, double headingLock, Drive drive) {
        this(id, tick, x, y, z, yaw, velocity, yawVelocity, cruise, cruiseSpeed, moored, blocked, pilot, pilotAnchor, seated, mass, lift, holdAltitude, headingLock, drive, Set.of());
    }
    public static ShipState of(Ship ship, long tick) {
        return new ShipState(ship.id, tick, ship.pose.x(), ship.pose.y(), ship.pose.z(), ship.pose.yaw(), ship.velocity, ship.yawVelocity,
                ship.cruise, ship.cruiseSpeed, ship.moored, ship.blocked, ship.pilot, ship.pilot == null ? null : ship.pilotAnchor,
                new LinkedHashMap<>(ship.seated), ship.mass, ship.lift, ship.holdAltitude, ship.headingLock, Drive.of(ship), ship.loadedCannons);
    }
    /** Copies the motion and crew fields onto the client's ship; the timeline sample is fed by the caller. */
    public void apply(Ship ship) {
        ship.velocity = velocity; ship.yawVelocity = yawVelocity; ship.cruise = cruise; ship.cruiseSpeed = cruiseSpeed;
        ship.pilot = pilot; ship.pilotAnchor = pilotAnchor;
        ship.lift = lift; ship.mass = mass; ship.blocked = blocked; ship.moored = moored;
        ship.holdAltitude = holdAltitude; ship.headingLock = headingLock;
        drive.apply(ship);
        ship.seated.clear(); ship.seated.putAll(seated);
        ship.loadedCannons = loaded;
    }
    /** Every field except the tick; an unchanged ship only sends a heartbeat. */
    public boolean sameMotion(ShipState o) {
        return new ShipState(id, 0, x, y, z, yaw, velocity, yawVelocity, cruise, cruiseSpeed, moored, blocked, pilot, pilotAnchor, seated, mass, lift, holdAltitude, headingLock, drive, loaded)
                .equals(new ShipState(o.id, 0, o.x, o.y, o.z, o.yaw, o.velocity, o.yawVelocity, o.cruise, o.cruiseSpeed, o.moored, o.blocked, o.pilot, o.pilotAnchor, o.seated, o.mass, o.lift, o.holdAltitude, o.headingLock, o.drive, o.loaded));
    }
    private static void write(FriendlyByteBuf b, ShipState s) {
        b.writeUUID(s.id); b.writeVarLong(s.tick);
        b.writeDouble(s.x); b.writeDouble(s.y); b.writeDouble(s.z); b.writeDouble(s.yaw);
        b.writeFloat((float) s.velocity.x); b.writeFloat((float) s.velocity.y); b.writeFloat((float) s.velocity.z); b.writeFloat((float) s.yawVelocity);
        b.writeFloat((float) s.cruiseSpeed); b.writeFloat((float) s.mass); b.writeFloat((float) s.lift);
        b.writeFloat((float) s.holdAltitude); b.writeFloat((float) s.headingLock);
        boolean anchored = s.pilot != null && s.pilotAnchor != null;
        b.writeByte((s.cruise ? CRUISE : 0) | (s.moored ? MOORED : 0) | (s.blocked ? BLOCKED : 0) | (s.pilot != null ? PILOT : 0) | (anchored ? ANCHOR : 0) | (s.drive.powered ? POWERED : 0) | (s.drive.landed ? LANDED : 0));
        b.writeByte(s.drive.driveByte()); b.writeByte((int) Math.round(s.drive.output * 127)); b.writeShort(s.drive.endurance);
        if (s.pilot != null) b.writeUUID(s.pilot);
        if (anchored) { b.writeFloat((float) s.pilotAnchor.x); b.writeFloat((float) s.pilotAnchor.y); b.writeFloat((float) s.pilotAnchor.z); }
        b.writeVarInt(s.seated.size());
        s.seated.forEach((player, pos) -> { b.writeUUID(player); b.writeBlockPos(pos); });
        b.writeVarInt(s.loaded.size());
        for (BlockPos pos : s.loaded) b.writeBlockPos(pos);
    }
    private static ShipState read(FriendlyByteBuf b) {
        UUID id = b.readUUID(); long tick = b.readVarLong();
        double x = b.readDouble(), y = b.readDouble(), z = b.readDouble(), yaw = b.readDouble();
        Vec3 velocity = new Vec3(b.readFloat(), b.readFloat(), b.readFloat());
        double yawVelocity = b.readFloat(), cruiseSpeed = b.readFloat(), mass = b.readFloat(), lift = b.readFloat();
        double holdAltitude = b.readFloat(), headingLock = b.readFloat();
        int flags = b.readUnsignedByte();
        int driveByte = b.readUnsignedByte(), outputByte = b.readByte(), endurance = b.readUnsignedShort();
        UUID pilot = (flags & PILOT) != 0 ? b.readUUID() : null;
        Vec3 anchor = (flags & ANCHOR) != 0 ? new Vec3(b.readFloat(), b.readFloat(), b.readFloat()) : null;
        int count = b.readVarInt(); Map<UUID, BlockPos> seated = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) seated.put(b.readUUID(), b.readBlockPos());
        int loadedCount = b.readVarInt(); Set<BlockPos> loaded = new HashSet<>();
        for (int i = 0; i < loadedCount; i++) loaded.add(b.readBlockPos());
        return new ShipState(id, tick, x, y, z, yaw, velocity, yawVelocity, (flags & CRUISE) != 0, cruiseSpeed, (flags & MOORED) != 0,
                (flags & BLOCKED) != 0, pilot, anchor, seated, mass, lift, holdAltitude, headingLock,
                Drive.read(flags, driveByte, outputByte, endurance), Set.copyOf(loaded));
    }
    /** The drive state every player's gauges and parts need; the output is quantised to 1/127 so it round-trips exactly. */
    public record Drive(int telegraph, boolean powered, int bestKind, int autopilot, double output, int endurance, boolean landed) {
        public static final Drive NONE = new Drive(0, false, -1, 0, 0, 65535, false);
        public Drive(int telegraph, boolean powered, int bestKind, int autopilot, double output, int endurance) { this(telegraph, powered, bestKind, autopilot, output, endurance, false); }
        static Drive of(Ship ship) {
            return new Drive(ship.telegraph, ship.powered, ship.powered && ship.bestKind != null ? ship.bestKind.ordinal() : -1, ship.autopilotMode,
                    Math.round(ship.output * 127) / 127.0, ship.endurance, ship.landed);
        }
        void apply(Ship ship) {
            ship.telegraph = telegraph; ship.output = output; ship.powered = powered; ship.endurance = endurance; ship.autopilotMode = autopilot; ship.landed = landed;
            ship.bestKind = bestKind >= 0 ? EngineKind.byId(bestKind) : null;
        }
        // The kind's low two bits sit where plan 1 put the tier, so the four old kinds write plan 1's byte; its third bit takes bit 7.
        int driveByte() {
            int kind = Math.clamp(bestKind, 0, 7);
            return (Math.clamp(telegraph, -1, 4) + 1) | ((kind & 3) << 3) | (Math.clamp(autopilot, 0, 3) << 5) | ((kind >> 2) << 7);
        }
        static Drive read(int flags, int driveByte, int outputByte, int endurance) {
            boolean powered = (flags & POWERED) != 0;
            return new Drive(Math.min(driveByte & 7, 5) - 1, powered, powered ? ((driveByte >> 3) & 3) | (((driveByte >> 7) & 1) << 2) : -1, (driveByte >> 5) & 3,
                    Math.max(outputByte, -127) / 127.0, endurance, (flags & LANDED) != 0);
        }
    }
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
