package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** The piece bake cache, and piece vertices written as {@code putBulkData} writes them. */
class PieceQuadsTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void eachStateIsBakedOnceAndClearingBakesAgain() {
        PieceQuads.Cache<String> cache = new PieceQuads.Cache<>();
        AtomicInteger bakes = new AtomicInteger();
        BlockState north = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        BlockState east = north.setValue(StairBlock.FACING, Direction.EAST);
        for (int frame = 0; frame < 3; frame++) {
            assertEquals("north", cache.get(north, s -> { bakes.incrementAndGet(); return "north"; }));
            assertEquals("east", cache.get(east, s -> { bakes.incrementAndGet(); return "east"; }));
        }
        assertEquals(2, bakes.get(), "two states, two bakes, however many frames");
        assertEquals(2, cache.size());
        cache.clear();
        assertEquals(0, cache.size());
        cache.get(north, s -> { bakes.incrementAndGet(); return "north"; });
        assertEquals(3, bakes.get(), "a reload bakes the piece again");
    }

    @Test void verticesMatchPutBulkData() {
        Random random = new Random(7);
        PoseStack poses = new PoseStack();
        poses.translate(3.25, -1.5, 7.75); poses.mulPose(Axis.YP.rotationDegrees(37)); poses.translate(.5, 0, .5); poses.mulPose(Axis.YP.rotationDegrees(-21.5f)); poses.translate(-.5, 0, -.5);
        int light = LightTexture.pack(9, 13);
        for (Direction side : Direction.values()) for (int tintIndex : new int[] {-1, 0}) {
            int[] data = new int[32];
            for (int v = 0; v < 4; v++) {
                for (int i = 0; i < 3; i++) data[v * 8 + i] = Float.floatToRawIntBits(random.nextFloat());
                data[v * 8 + 3] = -1;
                data[v * 8 + 4] = Float.floatToRawIntBits(random.nextFloat());
                data[v * 8 + 5] = Float.floatToRawIntBits(random.nextFloat());
            }
            BakedQuad quad = new BakedQuad(data, tintIndex, side, null, true);
            float r = .25f, g = .5f, b = .75f;
            Recorder expected = new Recorder(), actual = new Recorder();
            expected.putBulkData(poses.last(), quad, quad.isTinted() ? r : 1, quad.isTinted() ? g : 1, quad.isTinted() ? b : 1, 1, light, OverlayTexture.NO_OVERLAY);
            int color = quad.isTinted() ? FastColor.ARGB32.color(255, (int) (r * 255), (int) (g * 255), (int) (b * 255)) : 0xFFFFFFFF;
            PieceQuads.emit(actual, poses.last(), quad, color, light, OverlayTexture.NO_OVERLAY);
            assertEquals(4, actual.values.size() / 16);
            assertEquals(expected.values, actual.values, side + " tint " + tintIndex);
        }
    }

    /** Every value a vertex is given, in order. */
    private static final class Recorder implements VertexConsumer {
        final List<Number> values = new ArrayList<>();
        @Override public VertexConsumer addVertex(float x, float y, float z) { values.add(x); values.add(y); values.add(z); return this; }
        @Override public VertexConsumer setColor(int red, int green, int blue, int alpha) { values.add(red); values.add(green); values.add(blue); values.add(alpha); return this; }
        @Override public VertexConsumer setUv(float u, float v) { values.add(u); values.add(v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { values.add(u); values.add(v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { values.add(u); values.add(v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { values.add(x); values.add(y); values.add(z); return this; }
    }
}
