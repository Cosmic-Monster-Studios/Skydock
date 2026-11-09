package dev.skydock.part;

import dev.skydock.block.SkydockSounds;
import dev.skydock.network.PartNetwork;
import dev.skydock.ship.Ship;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The ship's bell: heard 64 blocks away, at most once a second per ship however many bells it carries (once a second per bell in the
 * world), and seen to swing by every player who can see it. It ignores redstone.
 */
public final class ShipsBell {
    /** Volume 4 widens a variable-range sound's 16 blocks to 64. */
    public static final float RANGE_VOLUME = 4;
    public static final int SWING_TICKS = 30, PER_SHIP = 20, PER_BELL = 20;
    private static final Map<UUID, Long> SHIPS = new HashMap<>();
    private static final Map<GlobalPos, Long> BELLS = new HashMap<>();
    private ShipsBell() {}

    /** Whether a bell last rung at {@code last} may ring at {@code now}: a second later, or at once if the clock went back (another world). */
    static boolean mayRing(long now, long last) { return now < last || now - last >= PER_SHIP; }
    /** Forgets the rings {@link #mayRing} would pass, then rings and records {@code now} only if {@code key} has none left. */
    static <K> boolean tryRing(Map<K, Long> last, K key, long now) {
        last.values().removeIf(at -> mayRing(now, at));
        if (last.containsKey(key)) return false;
        last.put(key, now);
        return true;
    }
    public static void ring(ServerLevel world, Vec3 at) {
        world.playSound(null, at.x, at.y, at.z, SkydockSounds.SHIPS_BELL.get(), SoundSource.BLOCKS, RANGE_VOLUME, 1);
    }
    /** A bell at {@code local} aboard {@code ship}: rings unless the ship rang within the second, and shows every tracking player its swing. */
    public static void ringAboard(MinecraftServer server, Ship ship, BlockPos local) {
        ServerLevel world = server.getLevel(ship.dimension);
        if (world == null || !tryRing(SHIPS, ship.id, server.overworld().getGameTime())) return;
        ring(world, ship.blockToWorld(Vec3.atCenterOf(local)));
        PartNetwork.send(server, ship, local, PartNetwork.BELL, 0);
    }
    /** A bell standing in the world at {@code pos}: rings unless it rang within the second; the block event swings it for nearby players. */
    public static void ringInWorld(ServerLevel level, BlockPos pos, Block block) {
        if (!tryRing(BELLS, GlobalPos.of(level.dimension(), pos.immutable()), level.getGameTime())) return;
        ring(level, Vec3.atCenterOf(pos));
        level.blockEvent(pos, block, PartNetwork.BELL, 0);
    }
    /** The bell's swing in degrees, {@code ticksSinceRing} after it rang: a damped 2 Hz rock of up to 25°, at rest outside the 1.5 s swing. */
    public static double swing(double ticksSinceRing) {
        if (ticksSinceRing < 0 || ticksSinceRing >= SWING_TICKS) return 0;
        return 25 * Math.sin(2 * Math.PI * ticksSinceRing / 10) * (1 - ticksSinceRing / SWING_TICKS);
    }
}
