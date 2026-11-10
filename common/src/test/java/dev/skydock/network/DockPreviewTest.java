package dev.skydock.network;

import dev.skydock.client.DockView;
import dev.skydock.data.ShipPattern;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DockPreviewTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @AfterEach void clear() { DockView.clear(); }

    @Test void aDreadnoughtCapPreviewSurvivesTheClientsNbtLimit() {
        List<ShipPattern.Block> cells = new ArrayList<>();
        for (int i = 0; i < 24_576; i++) cells.add(new ShipPattern.Block(new BlockPos(i % 96, i / 9_216, i / 96 % 96), Blocks.OAK_PLANKS.defaultBlockState(), false));
        CompoundTag root = new CompoundTag(); root.putInt("Container", 7); root.putLong("Dock", BlockPos.ZERO.asLong());
        DockNetwork.putPreview(root, cells);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer()); buffer.writeNbt(root);
        assertTrue(buffer.writerIndex() < 1_048_576, "under the custom payload limit");
        CompoundTag read = assertDoesNotThrow(() -> buffer.readNbt(), "FriendlyByteBuf.readNbt allows 2,097,152 accounted bytes");
        DockView.receive(read);
        assertEquals(cells.stream().map(c -> new DockView.PreviewBlock(c.pos(), c.state())).toList(), DockView.get(7, BlockPos.ZERO).preview());
    }

    /** An aether drive's body block has over a thousand states; the arrays must carry any id, not just a few low ones. */
    @Test void everyStateIdSurvivesThePreview() {
        List<BlockState> states = BuiltInRegistries.BLOCK.stream().flatMap(b -> b.getStateDefinition().getPossibleStates().stream()).filter(st -> !st.isAir()).toList();
        List<ShipPattern.Block> cells = new ArrayList<>();
        for (int i = 0; i < 4_096; i++) cells.add(new ShipPattern.Block(new BlockPos(i % 96, i / 9_216, i / 96 % 96), states.get(states.size() - 1 - i * 7 % states.size()), false));
        CompoundTag root = new CompoundTag(); root.putInt("Container", 7); root.putLong("Dock", BlockPos.ZERO.asLong());
        DockNetwork.putPreview(root, cells);
        DockView.receive(root);
        assertEquals(cells.stream().map(c -> new DockView.PreviewBlock(c.pos(), c.state())).toList(), DockView.get(7, BlockPos.ZERO).preview());
    }
}
