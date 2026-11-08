package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.ClientShipState;
import dev.skydock.client.EffectMath;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.part.BrassConduitBlock;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Runs a glow pulse along the conduits joined to an engine while the drive is POWERED: the best burning engine's colour, dimming and
 * brightening with the pulse and brighter with output, never below a floor. Dark in the world and while nothing burns.
 */
public final class BrassConduitRenderer implements ShipPartRenderer {
    /** A ship's conduit hops for one hull revision. */
    private static final class Hops { Ship ship; int revision; Map<BlockPos, Integer> hops; }
    private final Map<UUID, Hops> hops = ClientShipState.map();

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        Ship ship = context.ship();
        if (ship == null || !context.powered() || context.bestKind() == null) return;
        Integer hop = hops(ship).get(context.cell());
        if (hop == null) return;
        double glow = EffectMath.conduitGlow(true, context.output(), hop, context.time());
        int rgb = EffectMath.conduitTint(EffectMath.kindColour(context.bestKind()), glow);
        BlockState sleeve = SkydockBlocks.BRASS_CONDUIT_GLOW.get().defaultBlockState();
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        blocks.getModelRenderer().renderModel(poses.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), sleeve, blocks.getBlockModel(sleeve),
                (rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }
    /** The ship's hops, rebuilt only when the hull changes (a new revision or a newly installed copy). */
    private Map<BlockPos, Integer> hops(Ship ship) {
        Hops state = hops.computeIfAbsent(ship.id, id -> new Hops());
        if (state.hops == null || state.ship != ship || state.revision != ship.revision) {
            Set<BlockPos> conduits = new HashSet<>();
            ship.blocks.forEach((pos, block) -> { if (block.getBlock() instanceof BrassConduitBlock) conduits.add(pos); });
            state.ship = ship; state.revision = ship.revision;
            state.hops = Map.copyOf(EffectMath.hops(conduits, new HashSet<>(ship.enginePositions()), EffectMath.MAX_GLOWING));
        }
        return state.hops;
    }
    @Override public int range() { return RANGE_TEXT; }
}
