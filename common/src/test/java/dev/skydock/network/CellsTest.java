package dev.skydock.network;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** The message that tells a client which cells aboard a screen is about to look up. */
class CellsTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static void roundTrips(ShipNetwork.Cells cells) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        ShipNetwork.Cells.CODEC.encode(buffer, cells);
        assertEquals(cells, ShipNetwork.Cells.CODEC.decode(buffer)); assertEquals(0, buffer.readableBytes());
    }
    @Test void everyStageOfAUseRoundTrips() {
        CompoundTag data = new CompoundTag(); data.putString("woodType", "oak");
        var left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT);
        roundTrips(new ShipNetwork.Cells(true, List.of(new ShipNetwork.Cells.Cell(new BlockPos(-3, 67, 9), left, data), new ShipNetwork.Cells.Cell(new BlockPos(-2, 67, 9), left, new CompoundTag()))));
        roundTrips(new ShipNetwork.Cells(true, List.of()));
        roundTrips(new ShipNetwork.Cells(false, List.of()));
    }
}
