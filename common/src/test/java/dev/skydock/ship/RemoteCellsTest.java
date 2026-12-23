package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import static org.junit.jupiter.api.Assertions.*;

/** Which lookups find the ship's blocks while a mod's screen is in use, and which never do. */
class RemoteCellsTest {
    private static final Object PLAYER = "player", LEVEL = "level", CLIENT = "client level";
    private static final BlockPos CELL = new BlockPos(11, 67, 9);
    private static BlockEntity CHEST;
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); CHEST = new ChestBlockEntity(CELL, Blocks.CHEST.defaultBlockState()); }
    @AfterEach void nothingLeftOpen() { RemoteCells.clear(); assertTrue(RemoteCells.idle()); }

    private static RemoteCells.Scope scope() { return new RemoteCells.Scope(PLAYER, LEVEL, Set.of(CELL), pos -> CHEST, pos -> CHEST.getBlockState(), pos -> false); }

    @Test void onlyACellInUseOnThePlayersLevelIsFound() {
        RemoteCells.run(scope(), () -> {
            assertSame(CHEST, RemoteCells.entity(LEVEL, CELL)); assertEquals(CHEST.getBlockState(), RemoteCells.state(LEVEL, CELL));
            assertNull(RemoteCells.entity(LEVEL, CELL.above())); assertNull(RemoteCells.entity(new Object(), CELL));
            assertNull(RemoteCells.state(LEVEL, CELL.above())); assertNull(RemoteCells.state(new Object(), CELL));
        });
    }
    @Test void nothingIsFoundOnceTheUseEndsEvenByAThrow() {
        assertThrows(IllegalStateException.class, () -> RemoteCells.run(scope(), () -> { throw new IllegalStateException(); }));
        assertNull(RemoteCells.entity(LEVEL, CELL)); assertTrue(RemoteCells.idle()); assertFalse(RemoteCells.running(PLAYER));
    }
    @Test void aUseInsideAUseReturnsToTheOuterOne() {
        RemoteCells.run(scope(), () -> { RemoteCells.run(scope(), () -> {}); assertSame(CHEST, RemoteCells.entity(LEVEL, CELL)); assertTrue(RemoteCells.running(PLAYER)); });
    }
    @Test void onlyThePlayerWhosePacketRunsIsMidUse() {
        RemoteCells.run(scope(), () -> assertFalse(RemoteCells.running("another player"), "a screen this packet closes for someone else is over"));
    }
    @Test void aUseTellsWhetherItLookedTheBlockUp() {
        assertTrue(RemoteCells.run(scope(), () -> RemoteCells.entity(LEVEL, CELL)));
        assertFalse(RemoteCells.run(scope(), () -> RemoteCells.entity(LEVEL, CELL.above())), "another cell");
        assertFalse(RemoteCells.run(scope(), () -> RemoteCells.run(scope(), () -> RemoteCells.entity(LEVEL, CELL))), "a screen closing inside a use looks up for itself");
    }
    @Test void anotherThreadFindsNothing() {
        RemoteCells.run(scope(), () -> assertNull(CompletableFuture.supplyAsync(() -> RemoteCells.entity(LEVEL, CELL)).join()));
    }
    @Test void reachIsTheShipsForThatPlayerAndCellOnly() {
        RemoteCells.run(scope(), () -> {
            assertEquals(false, RemoteCells.reach(PLAYER, CELL), "the scope's own answer");
            assertNull(RemoteCells.reach("another player", CELL)); assertNull(RemoteCells.reach(PLAYER, CELL.above()));
        });
        assertNull(RemoteCells.reach(PLAYER, CELL));
    }
    /** A chest shot away while its screen is open: its mod must hear that the block is gone, not what the real level holds there. */
    @Test void aCellWhoseBlockIsGoneIsStillACell() {
        RemoteCells.run(new RemoteCells.Scope(PLAYER, LEVEL, Set.of(CELL), pos -> null, pos -> Blocks.AIR.defaultBlockState(), pos -> false), () -> {
            assertNull(RemoteCells.entity(LEVEL, CELL)); assertEquals(Blocks.AIR.defaultBlockState(), RemoteCells.state(LEVEL, CELL));
            assertNull(RemoteCells.state(LEVEL, CELL.above()), "not a cell in use");
        });
    }
    /** Mekanism and Supplementaries ask whether the place is loaded before they look the block up, and at the shipyard's coordinates the crew's own level mostly is not. */
    @Test void theChunkOfACellInUseCountsAsLoaded() {
        BlockPos far = new BlockPos(1040, 67, 11);
        RemoteCells.run(new RemoteCells.Scope(PLAYER, LEVEL, Set.of(far), pos -> CHEST, pos -> CHEST.getBlockState(), pos -> false), () -> {
            assertTrue(RemoteCells.covers(LEVEL, 65, 0));
            assertFalse(RemoteCells.covers(LEVEL, 64, 0)); assertFalse(RemoteCells.covers(LEVEL, 65, 1)); assertFalse(RemoteCells.covers(new Object(), 65, 0), "another level");
            assertFalse(CompletableFuture.supplyAsync(() -> RemoteCells.covers(LEVEL, 65, 0)).join(), "another thread");
        });
        assertFalse(RemoteCells.covers(LEVEL, 65, 0), "the use is over");
    }
    @Test void theChunkOfAStandInCountsAsLoadedOnTheClientOnly() {
        RemoteCells.show(CLIENT, Map.of(CELL, CHEST), Map.of(CELL, CHEST.getBlockState()));
        assertTrue(RemoteCells.covers(CLIENT, 0, 0)); assertFalse(RemoteCells.covers(CLIENT, 1, 0)); assertFalse(RemoteCells.covers(LEVEL, 0, 0));
        RemoteCells.clear();
        assertFalse(RemoteCells.covers(CLIENT, 0, 0));
    }
    @Test void aServerUseEndingLeavesTheClientsStandIns() {
        RemoteCells.show(CLIENT, Map.of(CELL, CHEST), Map.of(CELL, CHEST.getBlockState()));
        RemoteCells.run(scope(), () -> {});
        assertSame(CHEST, RemoteCells.entity(CLIENT, CELL)); assertEquals(CHEST.getBlockState(), RemoteCells.state(CLIENT, CELL)); assertTrue(RemoteCells.aboard());
        RemoteCells.clear();
        assertNull(RemoteCells.entity(CLIENT, CELL)); assertFalse(RemoteCells.aboard()); assertTrue(RemoteCells.idle());
    }
    @Test void theNextWorldNeverSeesTheStandIns() {
        RemoteCells.show(CLIENT, Map.of(CELL, CHEST), Map.of(CELL, CHEST.getBlockState()));
        assertNull(RemoteCells.entity("the next world", CELL)); assertNull(RemoteCells.state("the next world", CELL));
    }
    @Test void aBlockThatIsNotStorageIsAboardWithNothingToFind() {
        RemoteCells.show(CLIENT, Map.of(), Map.of());
        assertTrue(RemoteCells.aboard()); assertTrue(RemoteCells.idle(), "so no lookup is slowed by it");
    }
}
