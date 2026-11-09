package dev.skydock.cargo;

import dev.skydock.data.DockTier;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class NettedPodTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static Ship ship(double yaw) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.yard = new BlockPos(512, 64, 256);
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) ship.blocks.put(new BlockPos(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
        ship.blocks.put(new BlockPos(2, 3, 1), Blocks.COBWEB.defaultBlockState());
        ship.pose = new ShipPose(100.5, 80, -40.5, yaw);
        return ship;
    }

    @Test void theNetSurvivesSaveAndLoad() {
        CompoundTag tag = new CompoundTag(); PodEntity.Net net = new PodEntity.Net(new UUID(5, 6), new BlockPos(3, 1, -2)); net.write(tag);
        assertEquals(net, PodEntity.Net.read(tag).orElseThrow());
        assertTrue(PodEntity.Net.read(new CompoundTag()).isEmpty(), "a free pod saves no net");
    }
    @Test void aHalfWrittenNetLoadsAsFree() {
        CompoundTag noCell = new CompoundTag(); noCell.putUUID("NetShip", new UUID(5, 6)); assertTrue(PodEntity.Net.read(noCell).isEmpty());
        CompoundTag badShip = new CompoundTag(); badShip.putString("NetShip", "x"); badShip.putLong("NetCell", 7); assertTrue(PodEntity.Net.read(badShip).isEmpty());
    }
    @Test void aNettedPodHangsAtItsNetCellWhereverTheShipTurns() {
        Ship ship = ship(90); BlockPos cell = new BlockPos(2, 3, 1);
        Vec3 expected = ship.blockToWorld(Vec3.atCenterOf(cell)).subtract(0, .45, 0);
        assertTrue(expected.distanceTo(PodEntity.hangPoint(ship, ship.pose, cell, .9)) < 1e-9);
    }

    static final Predicate<BlockState> NET = st -> st.is(Blocks.COBWEB);
    static final ShipPose FAR = new ShipPose(5000.5, 90, 3000.5, 180);

    @Test void aSummonWhileThePodIsUnloadedFreesItOnItsNextTickWhereItHangs() {
        Ship ship = ship(0); BlockPos cell = new BlockPos(2, 3, 1);
        PodEntity.Net net = PodEntity.Net.caught(ship, cell);
        assertEquals(Optional.of(PodEntity.hangPoint(ship, ship.pose, cell, .9)), PodEntity.hold(ship, net, .9, NET), "hangs while the ship flies");
        // What summon does to the ship; the pod's chunk is unloaded, so nothing frees the pod itself.
        ship.relocate(FAR);
        assertEquals(FAR, ship.pose); assertEquals(FAR, ship.previousPose);
        assertTrue(PodEntity.hold(ship, net, .9, NET).isEmpty(), "on its next tick it lets go where it hangs, never teleported to the ship");
        assertTrue(PodEntity.hold(ship, PodEntity.Net.caught(ship, cell), .9, NET).isPresent(), "a pod caught after the summon hangs again");
    }
    @Test void theRelocationCountSurvivesTheShipSave() {
        HolderLookup.Provider registries = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.BLOCK.asLookup()));
        Ship ship = ship(0); ship.dock = BlockPos.ZERO; ship.previousPose = ship.pose;
        PodEntity.Net net = PodEntity.Net.caught(ship, new BlockPos(2, 3, 1));
        ship.relocate(FAR); ship.relocate(FAR);
        Ship loaded = Ship.load(ship.save(registries, true), registries);
        assertEquals(2, loaded.relocations);
        assertTrue(PodEntity.hold(loaded, net, .9, NET).isEmpty(), "a pod netted before a summon lets go after a restart too");
    }
    @Test void theNetGenerationSurvivesSaveAndLoad() {
        CompoundTag tag = new CompoundTag(); PodEntity.Net net = new PodEntity.Net(new UUID(5, 6), new BlockPos(3, 1, -2), 7); net.write(tag);
        assertEquals(net, PodEntity.Net.read(tag).orElseThrow());
        tag.remove("NetGeneration"); assertEquals(0, PodEntity.Net.read(tag).orElseThrow().generation(), "a net saved before generations is generation 0");
    }
    @Test void anEjectedPodIsNotCaughtBackByItsOwnShip() {
        UUID own = new UUID(1, 1), other = new UUID(2, 2);
        assertFalse(PodEntity.mayCatch(own, own, 0), "the crashing ship's own net");
        assertFalse(PodEntity.mayCatch(own, own, PodEntity.EJECT_GRACE - 1));
        assertTrue(PodEntity.mayCatch(own, own, PodEntity.EJECT_GRACE), "after the grace its own net may catch it");
        assertTrue(PodEntity.mayCatch(other, own, 0), "any other ship's net catches it at once");
        assertTrue(PodEntity.mayCatch(own, null, 0), "a pod with no source ship");
    }
}
