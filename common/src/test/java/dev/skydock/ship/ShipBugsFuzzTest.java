package dev.skydock.ship;

import dev.skydock.data.CollisionRules;
import dev.skydock.data.DockTier;
import dev.skydock.fuzz.Fuzz;
import dev.skydock.fuzz.NbtFuzz;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Properties that once failed, each kept as a regression test for the bug its comment describes.
 */
class ShipBugsFuzzTest {
    static HolderLookup.Provider registries;

    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        registries = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.BLOCK.asLookup()));
        ShipPersistenceFuzzTest.boot();
    }

    static ShipSavedData load(CompoundTag tag) throws Throwable {
        Method load = ShipSavedData.class.getDeclaredMethod("load", CompoundTag.class, HolderLookup.Provider.class); load.setAccessible(true);
        try { return (ShipSavedData) load.invoke(null, tag, registries); } catch (InvocationTargetException e) { throw e.getCause(); }
    }

    /**
     * Vanilla's DimensionDataStorage logs a throwing loader and hands back a fresh, empty ShipSavedData, which the next ship
     * change saves over skydock_ships.dat: one unreadable ship costs every ship in the world, and their hulls stay stranded in
     * the shipyard. CargoSavedData already loads each entry on its own; ShipSavedData.load does not.
     *
     * Minimal reproducer: a valid save of two ships where the second has {@code Tier: "GALLEON"} (or no {@code Id}, or
     * {@code Dimension: "Bad Dim"}) throws IllegalArgumentException / NullPointerException / ResourceLocationException.
     */
    @Test void oneUnreadableShipCostsOnlyThatShip() {
        Fuzz.check("ShipSavedData isolates a damaged ship", 500, (r, log) -> {
            List<Ship> ships = new ArrayList<>(); for (int i = 2 + r.nextInt(3); i > 0; i--) { Ship s = ShipPersistenceFuzzTest.ship(r, true); s.kind = ShipKind.PLAYER; ships.add(s); }
            ListTag list = new ListTag(); for (Ship s : ships) list.add(s.save(registries, true));
            int victim = r.nextInt(ships.size());
            CompoundTag bad = list.getCompound(victim);
            switch (r.nextInt(4)) {
                case 0 -> { bad.putString("Tier", "GALLEON"); log.append("ship ").append(victim).append(" Tier=GALLEON"); }
                case 1 -> { bad.remove("Id"); log.append("ship ").append(victim).append(" without Id"); }
                case 2 -> { bad.putString("Dimension", "Bad Dim"); log.append("ship ").append(victim).append(" Dimension=Bad Dim"); }
                default -> list.set(victim, NbtFuzz.corrupt(r, bad, .2, log));
            }
            CompoundTag saved = new CompoundTag(); saved.putInt("NextRegion", 7); saved.put("Ships", list);
            ShipSavedData data = assertDoesNotThrow(() -> load(saved), "ShipSavedData.load threw for one damaged ship");
            for (int i = 0; i < ships.size(); i++) if (i != victim) assertTrue(data.ships.containsKey(ships.get(i).id), "undamaged ship " + i + " survives");
            // never below the saved counter, and (since the earlier fix) past every region a loaded or quarantined ship holds
            assertTrue(data.nextRegion >= 7, "nextRegion " + data.nextRegion);
            for (Ship s : data.ships.values()) assertTrue(data.nextRegion > ShipSavedData.regionOf(s.yard), "nextRegion above ship regions");
        });
    }

    /** The minimal case on its own, for a quick check of a fix. */
    @Test void anUnknownTierDropsTheWholeShipSave() throws Throwable {
        Random r = new Random(1);
        Ship good = ShipPersistenceFuzzTest.ship(r, true), other = ShipPersistenceFuzzTest.ship(r, true);
        good.kind = other.kind = ShipKind.PLAYER;   // a pirate record is discarded by design; this test is about one that fails to load
        CompoundTag bad = other.save(registries, true); bad.putString("Tier", "GALLEON");
        ListTag list = new ListTag(); list.add(good.save(registries, true)); list.add(bad);
        CompoundTag saved = new CompoundTag(); saved.put("Ships", list);
        assertTrue(load(saved).ships.containsKey(good.id));
    }

    /**
     * The old block budget wrapped negative for a fast, heavy hull. The energy that replaced it is a double: for every mass and rule the
     * loader accepts it stays finite and never negative, and the crush it pays for never breaks more than {@code max_blocks}.
     */
    @Test void impactEnergyNeverGoesNegativeOrBreaksMoreThanTheCap() {
        Map<BlockPos, BlockState> hull = new java.util.HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(5, 5, 5))) hull.put(p.immutable(), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
        Fuzz.check("ShipDamage.energy", 3000, (r, log) -> {
            CollisionRules rules = new CollisionRules(3, 1.5, Fuzz.pick(r, 1e-3, 1.0, 4000.0, 1e6), 1 + r.nextInt(300), 1, 4000, true, 2, 64);
            double speed = r.nextDouble() * 40, mass = Fuzz.pick(r, 1e4, 1e8, 1e10, r.nextDouble() * DockTier.DREADNOUGHT.defaultCap * 1e9);
            log.append("energy_per_toughness=").append(rules.energyPerToughness()).append(" max_blocks=").append(rules.maxBlocks()).append(" speed=").append(speed).append(" mass=").append(mass);
            double points = ShipDamage.points(rules, ShipDamage.energy(mass, speed));
            assertTrue(points >= 0 && !Double.isNaN(points), "points " + points);
            double share = ShipDamage.ramEnergy(mass, Fuzz.pick(r, 1.0, 1e4, 1e13), speed);
            assertTrue(share >= 0 && share <= ShipDamage.energy(mass, speed), "share " + share);
            int broken = ShipDamage.crumple(hull, List.of(new BlockPos(r.nextInt(6), r.nextInt(6), 5)), new net.minecraft.world.phys.Vec3(0, 0, 1), points, rules.maxBlocks(), s -> 2).size();
            assertTrue(broken <= rules.maxBlocks() && broken <= hull.size(), "broken " + broken);
        });
    }
}
