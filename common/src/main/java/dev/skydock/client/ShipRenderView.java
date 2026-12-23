package dev.skydock.client;

import dev.skydock.Skydock;
import dev.skydock.client.part.EngineRenderer;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.part.RunningLightBlock;
import dev.skydock.part.SearchlightBlock;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * A hull as seen by the mesh builder, safe to read off the render thread: the ship's own blocks, full sky
 * light, each block's own glow, and the biome under the ship when the view was taken. A published hull's
 * block map is never written again, so it is shared rather than copied.
 */
public final class ShipRenderView implements BlockAndTintGetter {
    private static final LevelLightEngine NO_LIGHT = new LevelLightEngine(new LightChunkGetter() {
        @Override public LightChunk getChunkForLighting(int x, int z) { return null; }
        @Override public BlockGetter getLevel() { return EmptyBlockGetter.INSTANCE; }
    }, false, false);
    private final Map<BlockPos, BlockState> blocks;
    private final int height;
    private final float[] shades = new float[12];
    private final Biome biome;
    private final ShipPose.Transform transform;
    private final Vec3 center;
    private Map<BlockPos, Integer> blockLight;
    /** Stand-ins for the block entities of other mods' blocks, which their models and tints may read. A vanilla or Skydock block draws from its state alone. */
    private final Map<BlockPos, BlockEntity> entities = new HashMap<>();
    /** The block light a running light and a lit searchlight spread over the hull aboard, and how much it drops per block: a pool round each lamp. */
    static final int RUNNING_LIGHT_GLOW = 13, SEARCHLIGHT_GLOW = 15, LAMP_FALLOFF = 2;
    /** Whether the formed engines aboard light the hull ({@link EngineRenderer#litAboard}), as of when the view was taken. */
    private final boolean enginesLit;

    /** Call on the render thread; the result can then be read from any thread. */
    public ShipRenderView(Ship ship, ClientLevel level) {
        blocks = ship.blocks; height = ship.tier.height; transform = ship.pose.transform(); center = ship.center();
        enginesLit = EngineRenderer.litAboard(ship);
        ship.blockEntities.forEach((pos, data) -> {
            BlockState state = blocks.get(pos);
            if (state == null || !Skydock.anotherMods(BuiltInRegistries.BLOCK.getKey(state.getBlock()))) return;
            BlockEntity entity = ShipRenderer.standIn(level, pos, state, data);
            if (entity != null) entities.put(pos, entity);
        });
        for (Direction direction : Direction.values()) {
            shades[direction.ordinal() * 2] = level.getShade(direction, false);
            shades[direction.ordinal() * 2 + 1] = level.getShade(direction, true);
        }
        biome = level.getBiome(BlockPos.containing(ship.pose.x(), ship.pose.y(), ship.pose.z())).value();
    }
    public Map<BlockPos, BlockState> blocks() { return blocks; }
    @Override public BlockState getBlockState(BlockPos p) { return blocks.getOrDefault(p, Blocks.AIR.defaultBlockState()); }
    @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
    @Override public BlockEntity getBlockEntity(BlockPos p) { return entities.get(p); }
    @Override public int getHeight() { return height; }
    @Override public int getMinBuildHeight() { return 0; }
    @Override public float getShade(Direction direction, boolean shade) { return shades[direction.ordinal() * 2 + (shade ? 1 : 0)]; }
    @Override public LevelLightEngine getLightEngine() { return NO_LIGHT; }
    @Override public int getBlockTint(BlockPos p, ColorResolver resolver) {
        Vec3 world = transform.toWorld(new Vec3(p.getX() + .5 - center.x, 0, p.getZ() + .5 - center.z));
        return resolver.getColor(biome, world.x, world.z);
    }
    @Override public int getBrightness(LightLayer layer, BlockPos p) { return layer == LightLayer.SKY ? 15 : blockLight().getOrDefault(p, 0); }

    /** Whether the view lit the formed engines aboard; the mesh is built again when the ship's drive data says otherwise. */
    public boolean enginesLit() { return enginesLit; }

    /**
     * The light {@code state} gives aboard: a formed engine controller's follows {@code enginesLit}, as the engine's own glow does,
     * not its {@code LIT}, which is never written aboard and so stays as it was launched. A running light and a lit searchlight
     * light the hull around them, though as blocks they give none; any other block's is its own.
     */
    public static int emission(BlockState state, boolean enginesLit) {
        if (state.getBlock() instanceof RunningLightBlock) return RUNNING_LIGHT_GLOW;
        if (state.getBlock() instanceof SearchlightBlock) return state.getValue(SearchlightBlock.LIT) ? SEARCHLIGHT_GLOW : 0;
        if (!(state.getBlock() instanceof EngineControllerBlock controller)) return state.getLightEmission();
        return EngineControllerBlock.design(state) != null && enginesLit ? EngineControllerBlock.light(controller.era()) : 0;
    }

    /** Whether {@code blocks} holds a formed engine controller, whose light follows the ship's drive data. */
    public static boolean hasFormedEngine(Map<BlockPos, BlockState> blocks) {
        for (BlockState state : blocks.values()) if (EngineControllerBlock.design(state) != null) return true;
        return false;
    }

    /** How much {@code state}'s light drops per block aboard: a lamp's glow falls off faster than a block light, so it stays a pool round the lamp. */
    static int falloff(BlockState state) {
        return state.getBlock() instanceof RunningLightBlock || state.getBlock() instanceof SearchlightBlock ? LAMP_FALLOFF : 1;
    }

    /** Block light spread from the hull's own light sources, so a lantern lights the hold around it; worked out on first use, off the render thread. */
    private Map<BlockPos, Integer> blockLight() {
        if (blockLight != null) return blockLight;
        Map<BlockPos, Integer> lights = new HashMap<>(), lamps = new HashMap<>();
        for (Map.Entry<BlockPos, BlockState> cell : blocks.entrySet()) {
            int glow = emission(cell.getValue(), enginesLit);
            if (glow > 0) (falloff(cell.getValue()) == 1 ? lights : lamps).put(cell.getKey(), glow);
        }
        ToIntFunction<BlockPos> opacity = pos -> getBlockState(pos).getLightBlock(this, pos);
        Map<BlockPos, Integer> light = spread(lights, 1, opacity);
        spread(lamps, LAMP_FALLOFF, opacity).forEach((pos, glow) -> light.merge(pos, glow, Math::max));
        return blockLight = light;
    }

    /** Light spread from {@code sources} through cells of the given {@code opacity}, dropping {@code falloff} (or the opacity, if more) per block; 15 stops it. */
    static Map<BlockPos, Integer> spread(Map<BlockPos, Integer> sources, int falloff, ToIntFunction<BlockPos> opacity) {
        Map<BlockPos, Integer> light = new HashMap<>(sources);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(sources.keySet());
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            int here = light.get(pos);
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                int dims = opacity.applyAsInt(next);
                int there = here - Math.max(falloff, dims);
                if (dims >= 15 || there <= light.getOrDefault(next, 0)) continue;
                light.put(next, there);
                queue.add(next);
            }
        }
        return light;
    }
}
