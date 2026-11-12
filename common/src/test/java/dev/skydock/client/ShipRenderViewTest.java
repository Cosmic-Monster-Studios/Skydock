package dev.skydock.client;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** Light spread over a hull: a block light drops one a block, a lamp's glow two, and neither passes a solid cell. */
class ShipRenderViewTest {
    private static final BlockPos LAMP = new BlockPos(0, 0, 0);

    @Test void aBlockLightDropsOneABlock() {
        Map<BlockPos, Integer> light = ShipRenderView.spread(Map.of(LAMP, 5), 1, pos -> 0);
        assertEquals(5, light.get(LAMP));
        assertEquals(3, light.get(LAMP.east(2)));
        assertEquals(1, light.get(LAMP.east(2).above().north()));
        assertNull(light.get(LAMP.east(5)), "nothing is recorded where the light has run out");
    }
    @Test void aLampsGlowStaysAPoolRoundIt() {
        Map<BlockPos, Integer> glow = ShipRenderView.spread(Map.of(LAMP, ShipRenderView.RUNNING_LIGHT_GLOW), ShipRenderView.LAMP_FALLOFF, pos -> 0);
        assertEquals(ShipRenderView.RUNNING_LIGHT_GLOW - 2, glow.get(LAMP.south()));
        assertEquals(1, glow.get(LAMP.south(6)));
        assertNull(glow.get(LAMP.south(7)), "a running light reaches six blocks, not the whole deck");
    }
    @Test void lightStopsAtASolidCellAndGoesRound() {
        BlockPos wall = LAMP.east();
        Map<BlockPos, Integer> light = ShipRenderView.spread(Map.of(LAMP, 10), 1, pos -> pos.equals(wall) ? 15 : 0);
        assertNull(light.get(wall));
        assertEquals(6, light.get(LAMP.east(2)), "four steps round the wall, not two through it");
    }
    @Test void theBrighterOfTwoSourcesWins() {
        Map<BlockPos, Integer> light = ShipRenderView.spread(Map.of(LAMP, 4, LAMP.east(3), 12), 1, pos -> 0);
        assertEquals(9, light.get(LAMP), "a dim source is lit by a bright neighbour");
        assertEquals(11, light.get(LAMP.east(2)));
    }
}
