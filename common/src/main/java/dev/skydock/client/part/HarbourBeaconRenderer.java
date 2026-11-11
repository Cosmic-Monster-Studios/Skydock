package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A harbour beacon's violet beam, drawn as vanilla's beacon beam from the top of the lantern block {@link #BEAM_HEIGHT} blocks up. Its
 * reach keeps the part drawn while the beacon's own chunk section is culled or hidden, so the beam shows from far off and from below the deck.
 */
public final class HarbourBeaconRenderer implements ShipPartRenderer {
    public static final int BEAM_HEIGHT = 96;
    public static final int VIOLET = 0xFF9B5CFF;

    @Override public int range() { return RANGE_LIGHT; }
    @Override public double reach(BlockState state) { return BEAM_HEIGHT; }
    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        BeaconRenderer.renderBeaconBeam(poses, buffers, BeaconRenderer.BEAM_LOCATION, context.timePartial(), 1f, context.gameTime(), 1, BEAM_HEIGHT, VIOLET, .2f, .25f);
    }
}
