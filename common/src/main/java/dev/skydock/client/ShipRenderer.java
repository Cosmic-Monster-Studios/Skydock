package dev.skydock.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.skydock.Skydock;
import dev.skydock.block.*;
import dev.skydock.ship.*;
import net.minecraft.Util;
import net.minecraft.client.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import java.util.*;
import java.util.concurrent.CompletableFuture;

public final class ShipRenderer {
    /** How a block entity takes the data the server sent for it. */
    public interface Loader { void load(BlockEntity entity, CompoundTag data, HolderLookup.Provider registries); }
    /** Set by the loader, whose way in lets a mod's block entity read what its own server side wrote. */
    public static Loader loader = BlockEntity::loadWithComponents;
    /** The block entity of a cell aboard as the client would have it had its chunk been sent, or null when the block has none or its mod cannot make it here. */
    @Nullable static BlockEntity standIn(Level level, BlockPos pos, BlockState state, @Nullable CompoundTag data) {
        return state.getBlock() instanceof EntityBlock block ? ModelGuard.make(state.getBlock(), () -> {
            BlockEntity entity = block.newBlockEntity(pos, state);
            if (entity == null) return null;
            entity.setLevel(level);
            if (data != null) loader.load(entity, data, level.registryAccess());
            return entity;
        }) : null;
    }
    /** How a block with a stand-in in {@code view} goes into the hull's mesh. */
    public interface Mesher { void mesh(ShipRenderView view, BlockState state, BlockPos pos, PoseStack poses, VertexConsumer buffer, RandomSource random); }
    /** Set by the loader, whose way in hands a mod's model what its block entity holds: the wood of a barrel, the item on its front. */
    public static Mesher mesher = ShipRenderer::plain;
    /** Meshes a block from its state alone. */
    private static void plain(ShipRenderView view, BlockState state, BlockPos pos, PoseStack poses, VertexConsumer buffer, RandomSource random) {
        var blocks = Minecraft.getInstance().getBlockRenderer();
        blocks.getModelRenderer().tesselateBlock(view, blocks.getBlockModel(state), state, pos, poses, buffer, true, random, state.getSeed(pos), OverlayTexture.NO_OVERLAY);
    }
    /** Uploaded geometry for one published hull; {@code ship} is the exact snapshot it was built from. */
    /** {@code enginesLit} is how the formed engines aboard lit the hull when it was meshed, null when it has none. */
    private record Mesh(Ship ship, List<Layer> layers, List<BlockPos> dynamic, Map<BlockPos, BlockEntity> entities, List<BlockPos> partCells, int[] partLight, double reach,
                        Boolean enginesLit) implements AutoCloseable {
        @Override public void close() { layers.forEach(layer -> layer.buffer.close()); }
    }
    private record Layer(RenderType type, VertexBuffer buffer) {}
    /** Tessellated off the render thread; uploaded, or discarded, on it. */
    private record Built(Ship ship, ShipRenderView view, List<BuiltLayer> layers, List<BlockPos> dynamic, List<BlockPos> partCells, int[] partLight, double reach, Boolean enginesLit) {
        void discard() { layers.forEach(BuiltLayer::close); }
    }
    private record BuiltLayer(RenderType type, ByteBufferBuilder bytes, MeshData data) {
        void close() { data.close(); bytes.close(); }
    }
    /** Part cells the hull pass draws per frame across all ships, nearest ship first and, within a ship, nearest cell first; the rest show only their static base. */
    static final int MAX_PART_DRAWS = 200;
    /** Part cells one mesh keeps; later ones keep only their static base. */
    static final int MAX_PART_CELLS = 512;
    /** How many of a ship's {@code cells} may still draw this frame, after {@code drawnSoFar} others. */
    static int partBudget(int drawnSoFar, int cells) { return Math.clamp(MAX_PART_DRAWS - drawnSoFar, 0, cells); }
    /**
     * Picks which of a mesh's first {@code count} part cells draw this frame: {@code distance[i]} is cell i's distance from the
     * camera, negative when it cannot draw (no renderer, or out of its range). When at most {@code budget} can draw, all of them
     * do, in mesh order, with no sorting; otherwise the {@code budget} nearest, nearest first. Writes the chosen indices to
     * {@code chosen} and returns how many; {@code keys} is scratch space of at least {@code count}.
     */
    static int choosePartCells(double[] distance, int count, int budget, long[] keys, int[] chosen) {
        int drawable = 0;
        for (int i = 0; i < count; i++) if (distance[i] >= 0) keys[drawable++] = i;
        if (drawable <= budget) {
            for (int k = 0; k < drawable; k++) chosen[k] = (int) keys[k];
            return drawable;
        }
        // A non-negative float's bits order as the float does, so the distance in the high half sorts the indices nearest first.
        for (int k = 0; k < drawable; k++) { int i = (int) keys[k]; keys[k] = (long) Float.floatToIntBits((float) distance[i]) << 32 | i; }
        Arrays.sort(keys, 0, drawable);
        for (int k = 0; k < budget; k++) chosen[k] = (int) keys[k];
        return budget;
    }
    /**
     * Part cell {@code cell}'s distance for {@link #choosePartCells}, or -1 when it draws nothing this frame: beyond its renderer's range,
     * or idle aboard {@code ship} (an unpowered conduit), so it spends no draw slot.
     */
    static double partDistance(ShipPartRenderer renderer, Ship ship, BlockPos cell, double distance) {
        return distance > renderer.range() || renderer.idleAboard(ship, cell) ? -1 : distance;
    }
    /** Render-thread scratch for the part pass, sized to the most part cells a mesh keeps. */
    private static final double[] partDistance = new double[MAX_PART_CELLS];
    private static final long[] partKeys = new long[MAX_PART_CELLS];
    private static final int[] partChosen = new int[MAX_PART_CELLS];
    /** What the distance pass found for each part cell, so the draw does not look it up again. */
    private static final BlockState[] partState = new BlockState[MAX_PART_CELLS];
    private static final ShipPartRenderer[] partRenderer = new ShipPartRenderer[MAX_PART_CELLS];
    private static final Map<UUID, Mesh> meshes = new HashMap<>();
    private static final Map<UUID, CompletableFuture<Built>> building = new HashMap<>();
    private static final Map<BlockPos, dev.skydock.data.DockFrame> docks = new HashMap<>();
    private static boolean workerFailed;

    public static void clear() {
        dev.skydock.client.part.PieceBuffers.clear();
        meshes.values().forEach(Mesh::close); meshes.clear(); docks.clear();
        building.values().forEach(ShipRenderer::abandon); building.clear(); previewFrame = null;
    }
    /** Hull snapshots replace the ship object, which is what triggers a rebuild; the old mesh draws until then. */
    public static void invalidate(UUID id) {}
    public static void retain(Set<UUID> ids) {
        for (UUID id : Set.copyOf(meshes.keySet())) if (!ids.contains(id)) meshes.remove(id).close();
        for (UUID id : Set.copyOf(building.keySet())) if (!ids.contains(id)) abandon(building.remove(id));
    }
    private static void abandon(CompletableFuture<Built> future) {
        future.thenAccept(built -> Minecraft.getInstance().execute(built::discard));
    }
    public static void findDocks(Minecraft mc) {
        docks.clear();
        int cx = mc.player.chunkPosition().x, cz = mc.player.chunkPosition().z;
        for (int x = cx - 6; x <= cx + 6; x++) for (int z = cz - 6; z <= cz + 6; z++) {
            var chunk = mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (chunk != null) chunk.getBlockEntities().forEach((p, entity) -> {
                if (entity instanceof DockBlockEntity dock) docks.put(p, dock.frame());
            });
        }
    }
    /**
     * Returns the mesh to draw this frame, starting or finishing a background rebuild when the hull changed, or when its formed engines
     * have since lit or gone out (their light is meshed from the ship's drive data).
     */
    private static Mesh mesh(Minecraft mc, Ship ship) {
        Mesh current = meshes.get(ship.id);
        CompletableFuture<Built> pending = building.get(ship.id);
        if (pending != null && pending.isDone()) {
            building.remove(ship.id);
            Built built = null;
            try { built = pending.join(); }
            catch (RuntimeException ex) {
                if (!workerFailed) Skydock.LOGGER.warn("Background hull meshing failed; building meshes on the render thread instead", ex);
                workerFailed = true;
            }
            if (built != null && built.ship() == ship) {
                if (current != null) current.close();
                current = upload(mc, built);
                meshes.put(ship.id, current);
            } else if (built != null) built.discard();
            pending = null;
        }
        boolean stale = current == null || current.ship() != ship
                || current.enginesLit() != null && current.enginesLit() != dev.skydock.client.part.EngineRenderer.litAboard(ship);
        if (stale && pending == null) {
            ShipRenderView view = new ShipRenderView(ship, mc.level);
            if (workerFailed || current == null && ship.blocks.size() < 512) {
                // Small first builds are cheap enough to show on the very frame the hull arrives.
                if (current != null) current.close();
                current = upload(mc, build(ship, view));
                meshes.put(ship.id, current);
            } else building.put(ship.id, CompletableFuture.supplyAsync(() -> build(ship, view), Util.backgroundExecutor()));
        }
        return current;
    }
    private static Built build(Ship ship, ShipRenderView view) {
        Map<RenderType, List<BlockPos>> byType = new LinkedHashMap<>();
        Set<BlockPos> dynamic = new LinkedHashSet<>();
        List<BlockPos> partCells = new ArrayList<>(), conduits = new ArrayList<>();
        double reach = 0;
        boolean aether = false;
        for (var entry : view.blocks().entrySet()) {
            BlockState state = entry.getValue(); if (state.isAir()) continue;
            ShipRenderLayers.Classified classified = ShipRenderLayers.classify(state);
            // A model that reads its block entity picks its own render types, which this mesh cannot split: cutout draws every one but see-through.
            if (classified.inStaticMesh()) byType.computeIfAbsent(view.getBlockEntity(entry.getKey()) == null ? classified.layer() : RenderType.cutout(), key -> new ArrayList<>()).add(entry.getKey());
            else if (state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED || classified.layer() == RenderType.translucent()) dynamic.add(entry.getKey());
            dev.skydock.engine.EngineDesign design = dev.skydock.engine.EngineControllerBlock.design(state);
            if (design != null && design.era() == Era.AETHER) aether = true;
            if (!classified.hasPartRenderer()) continue;
            // Conduit glass glows only on an aether engine's network, so conduits queue behind every other part.
            if (state.is(SkydockBlocks.AETHER_CONDUIT.get())) conduits.add(entry.getKey());
            else if (partCells.size() < MAX_PART_CELLS) {
                partCells.add(entry.getKey());
                reach = Math.max(reach, ShipPartRenderers.get(state).reach(state));
            }
        }
        // A hull with no formed aether engine keeps none of them.
        if (aether) for (BlockPos p : conduits) if (partCells.size() < MAX_PART_CELLS) partCells.add(p);
        List<BuiltLayer> layers = new ArrayList<>();
        RandomSource random = RandomSource.create();
        PoseStack poses = new PoseStack();
        double cx = ship.center().x, cz = ship.center().z;
        for (var entry : byType.entrySet()) {
            ByteBufferBuilder bytes = new ByteBufferBuilder(Math.clamp(entry.getValue().size() * 512L, 64 * 1024, 2 * 1024 * 1024));
            try {
                BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
                for (BlockPos p : entry.getValue()) {
                    BlockState state = view.getBlockState(p); poses.pushPose(); poses.translate(p.getX() - cx, p.getY(), p.getZ() - cz);
                    if (view.getBlockEntity(p) == null) plain(view, state, p, poses, buffer, random);
                    else ModelGuard.draw(state.getBlock(), () -> mesher.mesh(view, state, p, poses, buffer, random), () -> plain(view, state, p, poses, buffer, random));
                    poses.popPose();
                }
                MeshData data = buffer.build();
                if (data == null) bytes.close(); else layers.add(new BuiltLayer(entry.getKey(), bytes, data));
            } catch (RuntimeException ex) { bytes.close(); layers.forEach(BuiltLayer::close); throw ex; }
        }
        // A part's pieces take the light its cage was meshed with: full sky light and the hull's own block light at the cell.
        int[] partLight = new int[partCells.size()];
        for (int i = 0; i < partLight.length; i++) partLight[i] = LightTexture.pack(view.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, partCells.get(i)), 15);
        Boolean enginesLit = ShipRenderView.hasFormedEngine(view.blocks()) ? view.enginesLit() : null;
        return new Built(ship, view, layers, List.copyOf(dynamic), List.copyOf(partCells), partLight, reach, enginesLit);
    }
    private static Mesh upload(Minecraft mc, Built built) {
        List<Layer> layers = new ArrayList<>();
        for (BuiltLayer layer : built.layers()) {
            VertexBuffer vertex = new VertexBuffer(VertexBuffer.Usage.STATIC);
            try { vertex.bind(); vertex.upload(layer.data()); VertexBuffer.unbind(); }
            finally { layer.bytes().close(); }
            layers.add(new Layer(layer.type(), vertex));
        }
        // Only block entities with a renderer need an instance and a per-frame pass; the rest are in the static mesh. Part cells draw through their part renderer instead.
        Ship ship = built.ship();
        Set<BlockPos> dynamic = new LinkedHashSet<>(built.dynamic());
        Map<BlockPos, BlockEntity> entities = new HashMap<>();
        for (var entry : ship.blocks.entrySet()) if (entry.getValue().getBlock() instanceof EntityBlock && ShipPartRenderers.get(entry.getValue()) == null) {
            BlockEntity be = built.view().getBlockEntity(entry.getKey());
            if (be == null) be = standIn(mc.level, entry.getKey(), entry.getValue(), ship.blockEntities.get(entry.getKey()));
            if (be == null || mc.getBlockEntityRenderDispatcher().getRenderer(be) == null) continue;
            entities.put(entry.getKey(), be);
            dynamic.add(entry.getKey());
        }
        return new Mesh(ship, layers, List.copyOf(dynamic), entities, built.partCells(), built.partLight(), built.reach(), built.enginesLit());
    }
    public static void render(Matrix4f viewMatrix, Matrix4f projection, Camera camera, Frustum frustum, float partialTick) {
        Minecraft mc = Minecraft.getInstance(); if (mc.level == null || mc.player == null) return;
        Vec3 eye = camera.getPosition();
        List<Ship> ships = new ArrayList<>(SkydockClient.SHIPS.values());
        ships.sort(Comparator.comparingDouble(ship -> ship.bounds().distanceToSqr(eye)));
        float night = ShipPartRenderers.night(mc.level, partialTick);
        int drawn = 0;
        for (Ship ship : ships) {
            if (!ship.dimension.equals(mc.level.dimension()) || ship.bounds().distanceToSqr(eye) > 256 * 256) continue;
            Mesh shown = meshes.get(ship.id);
            if (frustum != null && !frustum.isVisible(ship.hullWorldBounds().inflate(Math.max(2, shown == null ? 0 : shown.reach) + TiltMath.cullSweep(ship.hullBounds())))) continue;
            Mesh mesh = mesh(mc, ship);
            if (mesh == null) continue;
            ShipPose a = ship.previousPose, b = ship.pose;
            double x = a.x() + (b.x() - a.x()) * partialTick, y = a.y() + (b.y() - a.y()) * partialTick, z = a.z() + (b.z() - a.z()) * partialTick;
            float yaw = (float) (a.yaw() + net.minecraft.util.Mth.wrapDegrees(b.yaw() - a.yaw()) * partialTick);
            Matrix4f model = ShipTilt.apply(new Matrix4f(viewMatrix).translate((float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z)).rotateY((float) Math.toRadians(-yaw)), ship, partialTick);
            for (Layer layer : mesh.layers) {
                layer.type.setupRenderState();
                var shader = RenderSystem.getShader(); if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0.0f, 0.0f, 0.0f);
                layer.buffer.bind(); layer.buffer.drawWithShader(model, projection, shader); VertexBuffer.unbind(); layer.type.clearRenderState();
            }
            if (mesh.dynamic.isEmpty() && mesh.partCells.isEmpty()) continue;
            // Buffered entity layers already receive the camera view matrix from Minecraft.
            PoseStack poses = new PoseStack(); poses.translate(x - eye.x, y - eye.y, z - eye.z); poses.mulPose(Axis.YP.rotationDegrees(-yaw));
            ShipTilt.apply(poses, ship, partialTick);
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            ShipPose.Transform transform = ship.transform();
            // The mesh may still be the previous snapshot's while a rebuild runs, so read states from it.
            Ship source = mesh.ship();
            double cx = source.center().x, cz = source.center().z;
            boolean nearEntities = ship.hullWorldBounds().distanceToSqr(eye) < 64 * 64;
            for (BlockPos p : mesh.dynamic) {
                var be = mesh.entities.get(p);
                if (be != null && !nearEntities) continue;
                poses.pushPose(); poses.translate(p.getX() - cx, p.getY(), p.getZ() - cz);
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(transform.toWorld(new Vec3(p.getX() + .5 - cx, p.getY() + .5, p.getZ() + .5 - cz))));
                if (be != null) mc.getBlockEntityRenderDispatcher().renderItem(be, poses, buffers, light, OverlayTexture.NO_OVERLAY);
                BlockState state = source.state(p);
                if (be == null && ShipPartRenderers.get(state) == null && (state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED || ItemBlockRenderTypes.getChunkRenderType(state) == RenderType.translucent()))
                    mc.getBlockRenderer().renderSingleBlock(state, poses, buffers, light, OverlayTexture.NO_OVERLAY);
                poses.popPose();
            }
            int cells = mesh.partCells.size(), budget = partBudget(drawn, cells);
            if (budget > 0) {
                // The hull's transform turns and moves without scaling, so distances measured in its frame are world distances.
                Vec3 local = ship.pose.toLocal(eye);
                double ex = local.x + cx - .5, ey = local.y - .5, ez = local.z + cz - .5;
                for (int i = 0; i < cells; i++) {
                    BlockPos p = mesh.partCells.get(i);
                    BlockState state = source.state(p);
                    ShipPartRenderer renderer = ShipPartRenderers.get(state);
                    partState[i] = state; partRenderer[i] = renderer;
                    if (renderer == null) { partDistance[i] = -1; continue; }
                    double dx = p.getX() - ex, dy = p.getY() - ey, dz = p.getZ() - ez;
                    partDistance[i] = partDistance(renderer, ship, p, Math.sqrt(dx * dx + dy * dy + dz * dz));
                }
            }
            int chosen = budget == 0 ? 0 : choosePartCells(partDistance, cells, budget, partKeys, partChosen);
            dev.skydock.client.part.PieceBuffers.begin();
            for (int k = 0; k < chosen; k++) {
                int i = partChosen[k];
                BlockPos p = mesh.partCells.get(i);
                BlockState state = partState[i];
                ShipPartRenderer renderer = partRenderer[i];
                poses.pushPose(); poses.translate(p.getX() - cx, p.getY(), p.getZ() - cz);
                renderer.render(PartContext.aboard(ship, p, state, partialTick, mc.level.getGameTime(), partialTick, night, mesh.partLight[i], partDistance[i]), poses, buffers);
                poses.popPose();
            }
            drawn += chosen;
            // Each ship's pieces go down before its translucent blocks, which write depth when the batch ends.
            dev.skydock.client.part.PieceBuffers.flush(viewMatrix, projection);
            buffers.endBatch();
        }
        PoseStack outlines = new PoseStack(); outlines.translate(-eye.x, -eye.y, -eye.z);
        var buffers = mc.renderBuffers().bufferSource();
        var nearest = docks.entrySet().stream().min(Comparator.comparingDouble(e -> e.getKey().distToCenterSqr(mc.player.position()))).orElse(null);
        if (nearest != null) LevelRenderer.renderLineBox(outlines, buffers.getBuffer(RenderType.lines()), nearest.getValue().envelope(), .35f, .9f, .76f, .8f);
        if (mc.player.getMainHandItem().getItem() instanceof net.minecraft.world.item.BlockItem item && item.getBlock() instanceof DockControllerBlock dock
                && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            var context = new net.minecraft.world.item.context.BlockPlaceContext(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, mc.player.getMainHandItem(), hit);
            var frame = new dev.skydock.data.DockFrame(context.getClickedPos(), context.getHorizontalDirection(), dock.tier);
            boolean clear = previewClear(mc.level, frame);
            LevelRenderer.renderLineBox(outlines, buffers.getBuffer(RenderType.lines()), frame.envelope(), clear ? .35f : 1, clear ? 1 : .3f, clear ? .45f : .3f, .9f);
        }
        ShipInteractions.Hit hit = ShipInteractions.pick(mc.player);
        if (hit != null) {
            Ship ship = hit.ship(); ShipPose pose = ship.previousPose.interpolate(ship.pose, partialTick); PoseStack selection = new PoseStack();
            selection.translate(pose.x() - eye.x, pose.y() - eye.y, pose.z() - eye.z); selection.mulPose(Axis.YP.rotationDegrees((float) -pose.yaw()));
            ShipTilt.apply(selection, ship, partialTick);
            selection.translate(-ship.center().x, 0, -ship.center().z);
            LevelRenderer.renderLineBox(selection, buffers.getBuffer(RenderType.lines()), new AABB(hit.localHit().getBlockPos()).inflate(.003), .9f, 1, 1, .9f);
        }
        buffers.endBatch(RenderType.lines());
        PoseStack glows = new PoseStack(); glows.translate(-eye.x, -eye.y, -eye.z);
        AetherShotRenderer.drawGlows(glows, buffers, camera, false);
    }
    /**
     * The translucent stage, after translucent terrain and particles: the docking ghost, then every {@link TranslucentPass} drawer.
     * Same arguments as {@link #render}.
     */
    public static void renderTranslucent(Matrix4f viewMatrix, Matrix4f projection, Camera camera, Frustum frustum, float partialTick) {
        Minecraft mc = Minecraft.getInstance(); if (mc.level == null || mc.player == null) return;
        Vec3 eye = camera.getPosition();
        DockingGhosts.drawHullGhost(viewMatrix, projection, eye, frustum, partialTick);
        PoseStack poses = new PoseStack(); poses.translate(-eye.x, -eye.y, -eye.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        TranslucentPass.drawAll(poses, buffers, camera, partialTick);
        buffers.endBatch();
    }
    /**
     * Draws {@code ship}'s static mesh at {@code pose}, tinted {@code rgb} at {@code alpha}, without writing depth: a ghost. Leans with
     * the live ship. Draws nothing until the ship has a mesh. Cutout-mipped layers draw with plain cutout's state (the same vertex
     * format), whose lower discard threshold keeps their texels at the ghost's alpha.
     */
    public static void drawGhost(Ship ship, ShipPose pose, float alpha, int rgb, Matrix4f viewMatrix, Matrix4f projection, Vec3 eye) {
        Mesh mesh = meshes.get(ship.id); if (mesh == null) return;
        Matrix4f model = new Matrix4f(viewMatrix).translate((float) (pose.x() - eye.x), (float) (pose.y() - eye.y), (float) (pose.z() - eye.z)).rotateY((float) Math.toRadians(-pose.yaw()));
        ShipTilt.apply(model, ship, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        for (Layer layer : mesh.layers) {
            RenderType type = layer.type == RenderType.cutoutMipped() ? RenderType.cutout() : layer.type;
            type.setupRenderState();
            // Solid and cutout setup turns blending off, so blend after it; the colour modulator reaches the vertex buffer draw.
            RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.depthMask(false); RenderSystem.setShaderColor(r, g, b, alpha);
            var shader = RenderSystem.getShader(); if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0.0f, 0.0f, 0.0f);
            layer.buffer.bind(); layer.buffer.drawWithShader(model, projection, shader); VertexBuffer.unbind();
            // No-transparency's clear does nothing, so restore what this changed before the type's own clear.
            RenderSystem.setShaderColor(1, 1, 1, 1); RenderSystem.depthMask(true); RenderSystem.disableBlend();
            type.clearRenderState();
        }
    }
    private static dev.skydock.data.DockFrame previewFrame;
    private static long previewTick;
    private static boolean previewClear;
    /** Placement scans the whole berth, so the preview rescans only when the frame moves or twice a second. */
    private static boolean previewClear(net.minecraft.world.level.Level level, dev.skydock.data.DockFrame frame) {
        long now = level.getGameTime();
        if (!frame.equals(previewFrame) || now - previewTick >= 10 || now < previewTick) {
            previewFrame = frame; previewTick = now; previewClear = DockControllerBlock.clearance(level, frame).clear();
        }
        return previewClear;
    }
}
