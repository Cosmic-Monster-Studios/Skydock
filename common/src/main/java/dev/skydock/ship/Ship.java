package dev.skydock.ship;

import dev.skydock.data.DockFrame;
import dev.skydock.data.DockTier;
import dev.skydock.block.FenceConnections;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.NozzleState;
import dev.skydock.part.BoardingRampBlock;
import dev.skydock.part.RampGeometry;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import java.util.*;
import java.util.function.Predicate;

public final class Ship {
    public UUID id = UUID.randomUUID(), owner;
    public String team = "";
    /** The ship's name; empty when unnamed. */
    public String name = "";
    public DockTier tier;
    public ResourceKey<Level> dimension = Level.OVERWORLD;
    public BlockPos dock, yard;
    /** The launch dock's facing; hull cells stay in the north frame, this only places the berth. */
    public Direction dockFacing = Direction.NORTH;
    public ShipPose pose, previousPose;
    public Vec3 velocity = Vec3.ZERO;
    public final ShipMotion history = new ShipMotion();
    public final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    /** The hull as launched (non-air states, north frame): what the Shipwright's Hammer restores. Legacy ships get their hull at load. */
    public final Map<BlockPos, BlockState> blueprint = new LinkedHashMap<>();
    public final Map<BlockPos, CompoundTag> blockEntities = new HashMap<>();
    /** What each storage block aboard showed when {@link HullWatch} last sent it, by hull cell. Never saved. */
    public final Map<BlockPos, CompoundTag> looks = new HashMap<>();
    /** The cells that show something new in the same state, for the next hull change to carry. Never saved. */
    public final Set<BlockPos> touched = new HashSet<>();
    /**
     * Gives up {@link #touched} to the hull change that is about to go out, whose cells {@code sent} go out whole because their state
     * changed: what those last showed is forgotten, so their look is sent again when next asked for.
     */
    public Set<BlockPos> carry(Set<BlockPos> sent) {
        looks.keySet().removeAll(sent);
        Set<BlockPos> carried = new HashSet<>(touched); touched.clear(); return carried;
    }
    public double mass, lift;
    public int cells, engines, revision;
    /** Times the hull was moved other than by flying (a summon or a redock): a pod netted before such a move lets go. Saved. */
    public int relocations;
    public UUID pilot;
    public BlockPos pilotHelm;
    public float throttle, steering, climb, slide;
    /** Transient: whatever flies the ship in place of its pilot, null when nothing does. Never saved. */
    public Autopilot.Controller autopilot;
    /** Transient: the overworld game time an NPC autopilot's collision pause ends; 0 when it is not paused. */
    public long autopilotPausedUntil;
    /** The local cell of the chart table flying this ship's route, null when none does. Saved in the hull header. */
    public BlockPos routeTable;
    /** The index of the route leg being flown; meaningful only with {@link #routeTable}. */
    public int routeLeg;
    public double appliedThrottle, appliedClimb, yawVelocity;
    public boolean cruise;
    public double cruiseSpeed;
    /** The telegraph step (saved): written by the helm packet; physics returns it to STOP on a collision, at a mooring and when the engines run dry. */
    public int telegraph;
    /** Transient: the engine output fraction, written by physics. */
    public double output;
    /** Transient: whether any engine is burning, written by physics. */
    public boolean powered;
    /** Transient: the best kind among the engines that burned this tick, null when none did; written by physics. */
    public dev.skydock.block.EngineKind bestKind;
    /** Transient: the jets of the duct networks whose engines burned this tick, {@link NozzleState#NONE} unpowered; written by physics. */
    public NozzleState nozzles = NozzleState.NONE;
    /** Transient: full-load fuel seconds, written by {@code ShipManager.refresh}. */
    public int endurance = DriveTelemetry.NO_ENGINES;
    /** Transient: the autopilot mode, written by {@link Autopilot} on the server and by the pose packet on the client. */
    public int autopilotMode;
    /** Transient: the tick of the last telegraph change, written by the helm packet. */
    public long telegraphTick = Long.MIN_VALUE / 2;
    /** Altitude and heading targets of the navigation holds; NaN when off. */
    public double holdAltitude = Double.NaN, headingLock = Double.NaN;
    public Vec3 pilotAnchor;
    private Vec3 pivot;
    private AABB cachedHullBounds;
    private int hullRevision = -1;
    // Derived views keyed on the pose instance or the block revision; poses are immutable records.
    private ShipPose transformPose, envelopePose, hullWorldPose;
    private ShipPose.Transform cachedTransform;
    private AABB cachedEnvelope, cachedHullWorld, hullWorldSource;
    private final TagCells engineCells = new TagCells(HullStats.Classifier.TAGS::engine), envelopeCells = new TagCells(SkydockBlocks.ENVELOPES),
            bunkerCells = new TagCells(SkydockBlocks.FUEL_BUNKERS), oilTankCells = new TagCells(SkydockBlocks.OIL_TANKS),
            crystalRackCells = new TagCells(SkydockBlocks.CRYSTAL_RACKS);
    private final TagCells cannonCells = new TagCells(s -> s.getBlock() instanceof dev.skydock.gun.AetherCannonBlock);
    private final TagCells podCells = new TagCells(s -> s.getBlock() instanceof dev.skydock.cargo.CargoPodBlock);
    private final GardenCells gardenCells = new GardenCells();
    private DriveNetworks cachedDriveNetworks;
    private int driveNetworksRevision = -1;
    // Each network's unblocked jets and their sum, rebuilt with the networks.
    private List<NozzleState> cachedNetworkNozzles = List.of();
    private NozzleState cachedFittedNozzles = NozzleState.NONE;
    private List<Surface> cachedSurface;
    private AABB cachedSurfaceBounds;
    private int surfaceRevision = -1;
    private List<Surface> cachedSkids;
    private int skidRevision = -1;
    // Deployed boarding-ramp treads and the hull box grown to hold them, keyed on the revision (and the hull box they grew from).
    private List<AABB> cachedRampBoxes;
    private int rampRevision = -1;
    private AABB cachedCollision, collisionSource, cachedCollisionWorld, collisionWorldSource;
    private int collisionRevision = -1;
    private ShipPose collisionWorldPose;
    // Handling is keyed on the revision, the mass and the classifier; a null record always recomputes, since a loaded revision can be any int.
    private Handling cachedHandling;
    private int handlingRevision;
    private double handlingMass;
    private HullStats.Classifier handlingClassifier;
    public long lastInputTick;
    /** Transient: when the last slide packet arrived; the slide lapses on its own clock. */
    long slideTick;
    public boolean moored = true, blocked;
    /** Whose ship this is. Saved (in the hull header too) only when not {@link ShipKind#PLAYER}. */
    public ShipKind kind = ShipKind.PLAYER;
    /** A wreck: an NPC hull that was sunk and is going down. Saved (in the hull header too) only when true. */
    public boolean wrecked;
    /** Resting on its skids, with the engines held off. Saved (in the hull header too) only when true. */
    public boolean landed;
    /** Transient: a dormant ship skips ticking and holds no chunk tickets. Never saved; every ship starts awake. */
    public boolean dormant;
    public long idleTicks;
    /** A visible, moored hull can release just its idle shipyard. Neither field is persisted. */
    boolean yardParked;
    int yardIdleTicks;
    public boolean yardParked() { return yardParked; }
    /** Transient: ticks with no player aboard or within {@link ShipSleep#ATTEND_RANGE} of the hull; cruise lapses at {@link ShipSleep#CRUISE_LAPSE}. */
    public long unattendedTicks;
    /** Transient: the overworld game time the ship last woke from dormancy; {@link Long#MIN_VALUE} for a ship awake since it loaded. */
    public long wokeAt = Long.MIN_VALUE;
    /** Transient: every hull block vanished from the shipyard (its chunks were deleted), so the ship is held dormant until {@code /skydock repair-yard}. */
    public boolean yardLost;
    /**
     * Transient, client only: ticks left in which collision may set an entity that sank into this hull back on top of it
     * ({@link ShipCollision#LANDING_TICKS} from when the hull first reached the client). Always 0 on the server.
     */
    public int landingTicks;
    /** Transient: state as of the last tick, to mark saved data dirty only on change. */
    Object savedState;
    public String phase = "active";
    public ResourceKey<Level> transferDimension;
    public BlockPos transferOrigin, transferDock;
    /** The berth side of a transfer puts local cell {@code p} at {@code DockFrame.toWorld(transferOrigin, rotation(transferFacing), p)}. */
    public Direction transferFacing = Direction.NORTH;
    /** The record key marking a transfer that was quarantined mid-way; see {@link #transferHeld}. */
    static final String HELD = "TransferHeld";
    /**
     * Persisted: this transfer is never replayed automatically, because its record was quarantined mid-way or its retries kept failing
     * (see {@link ShipManager#GIVE_UP}); {@code /skydock resume-transfer} releases it.
     */
    public boolean transferHeld;
    /** The record key of {@link #transferQuarantined}. A held record without it is from before the key, when only a quarantine held. */
    static final String QUARANTINED = "TransferQuarantined";
    /** Persisted until the transfer finishes, released or not: this record was quarantined mid-way, so its live block entities may be defaults standing in for data that failed to load. */
    public boolean transferQuarantined;
    /** Transient: failed retries of the current transfer in a row; see {@link ShipManager#failedRetry}. */
    public int transferFailures;
    /**
     * How far the current transfer phase got. {@code PASTING} and {@code CLEARING} are set in memory as each step begins and reach the
     * journal with its next write, so a step cut short is known to have begun; {@code PASTED} and {@code CLEARED} are written once that
     * side is saved.
     */
    public enum Step { STARTED, PASTING, PASTED, CLEARING, CLEARED }
    /** Persisted with the transfer; a done marker is written only once the step it names is on disk. */
    public Step transferStep = Step.STARTED;
    public final Map<UUID, BlockPos> seated = new HashMap<>();
    /** Transient: the cannon cells holding at least one charge, written by the server tick and sent to clients only when a cannon is loaded or emptied; their barrels glow. */
    public Set<BlockPos> loadedCannons = Set.of();

    public DockFrame berthFrame() { return new DockFrame(dock, dockFacing, tier); }
    /** The pose of a hull whose local {@code (0,0,0)} sits at local cell {@code offset} of a berth: pivot in place, yaw of the dock. */
    public static ShipPose berthPose(DockFrame frame, BlockPos offset, Vec3 pivot) {
        Vec3 at = frame.toWorld(Vec3.atLowerCornerOf(offset).add(pivot));
        return new ShipPose(at.x, at.y, at.z, frame.yaw());
    }
    /** The pose this hull takes when centred in its own reserved berth, as redock places it. */
    public ShipPose homePose() {
        DockFrame frame = berthFrame();
        return berthPose(frame, new BlockPos((frame.tier().width - tier.width) / 2, 0, (frame.tier().length - tier.length) / 2), center());
    }
    /** Moves the hull to {@code to} without flying there, as a summon does; pods netted before the move let go where they hang. */
    public void relocate(ShipPose to) { pose = to; previousPose = to; relocations++; }
    public Vec3 center() { return pivot == null ? legacyCenter() : pivot; }
    private Vec3 legacyCenter() { return new Vec3(tier.width / 2.0, 0, tier.length / 2.0); }
    void initializePivot() {
        if (pivot != null) return;
        Vec3 old = legacyCenter(), next = occupiedCenter();
        pivot = next; cachedHullBounds = null; hullRevision = -1; cachedDriveNetworks = null; cachedSurface = null; cachedSkids = null; cachedRampBoxes = null; cachedCollision = null;
        if (pose != null) pose = rebase(pose, old, next);
        if (previousPose != null) previousPose = rebase(previousPose, old, next);
    }
    private Vec3 occupiedCenter() {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (var entry : blocks.entrySet()) if (!entry.getValue().isAir() && !entry.getValue().is(SkydockBlocks.DECORATIONS)) {
            minX = Math.min(minX, entry.getKey().getX()); maxX = Math.max(maxX, entry.getKey().getX());
            minZ = Math.min(minZ, entry.getKey().getZ()); maxZ = Math.max(maxZ, entry.getKey().getZ());
        }
        return minX == Integer.MAX_VALUE ? legacyCenter() : new Vec3((minX + maxX + 1) / 2.0, 0, (minZ + maxZ + 1) / 2.0);
    }
    static ShipPose rebase(ShipPose pose, Vec3 oldCenter, Vec3 newCenter) {
        Vec3 position = ShipPose.rotate(newCenter.subtract(oldCenter), pose.yaw()).add(pose.x(), pose.y(), pose.z());
        return new ShipPose(position.x, pose.y(), position.z, pose.yaw());
    }
    public Vec3 blockToWorld(Vec3 block) { return pose.toWorld(block.subtract(center())); }
    public Vec3 worldToBlock(Vec3 world) { return pose.toLocal(world).add(center()); }
    public AABB localBounds() { return new AABB(0, 0, 0, tier.width, tier.height, tier.length).move(center().scale(-1)); }
    public AABB bounds() {
        if (envelopePose != pose) { cachedEnvelope = transform().toWorld(localBounds()); envelopePose = pose; }
        return cachedEnvelope;
    }
    public ShipPose.Transform transform() {
        if (transformPose != pose) { cachedTransform = pose.transform(); transformPose = pose; }
        return cachedTransform;
    }
    /** World box of the occupied hull at the current pose; most hulls are far smaller than their dock envelope. */
    public AABB hullWorldBounds() {
        AABB hull = hullBounds();
        if (hullWorldPose != pose || hullWorldSource != hull) { cachedHullWorld = transform().toWorld(hull); hullWorldPose = pose; hullWorldSource = hull; }
        return cachedHullWorld;
    }
    /** World box of the hull and its deployed boarding-ramp treads at the current pose: {@link #hullWorldBounds()} itself with no ramp down. */
    AABB collisionWorldBounds() {
        AABB local = collisionBounds();
        if (local == hullBounds()) return hullWorldBounds();
        if (collisionWorldPose != pose || collisionWorldSource != local) { cachedCollisionWorld = transform().toWorld(local); collisionWorldPose = pose; collisionWorldSource = local; }
        return cachedCollisionWorld;
    }
    /** Cells holding an engine: an old engine block or a formed engine's controller, recomputed only when the hull changes. */
    public List<BlockPos> enginePositions() { return engineCells.of(blocks, revision); }
    /** The duct networks joining the formed engines to their jets, in the block frame, rebuilt only when the hull changes. */
    public DriveNetworks driveNetworks() {
        if (cachedDriveNetworks == null || driveNetworksRevision != revision) {
            DriveNetworks nets = DriveNetworks.build(blocks, this::state, hullBounds().move(center()));
            List<NozzleState> each = new ArrayList<>(nets.networks().size());
            NozzleState fitted = NozzleState.NONE;
            for (DriveNetworks.Network n : nets.networks()) { NozzleState jets = NozzleState.of(n); each.add(jets); fitted = fitted.plus(jets); }
            cachedDriveNetworks = nets; cachedNetworkNozzles = List.copyOf(each); cachedFittedNozzles = fitted;
            driveNetworksRevision = revision;
        }
        return cachedDriveNetworks;
    }
    /** {@link NozzleState#of} each of {@link #driveNetworks()}, in its order. */
    public List<NozzleState> networkNozzles() { driveNetworks(); return cachedNetworkNozzles; }
    /** Every jet the engines reach ({@link NozzleState#fitted}): what the ship can use once its engines burn. */
    public NozzleState fittedNozzles() { driveNetworks(); return cachedFittedNozzles; }
    /** Cells holding an aether envelope, recomputed only when the hull changes. */
    public List<BlockPos> envelopePositions() { return envelopeCells.of(blocks, revision); }
    /** Cells holding a fuel bunker, recomputed only when the hull changes. */
    public List<BlockPos> bunkerPositions() { return bunkerCells.of(blocks, revision); }
    /** Cells holding an Oil Tank, recomputed only when the hull changes. */
    public List<BlockPos> oilTankPositions() { return oilTankCells.of(blocks, revision); }
    /** Cells holding a Crystal Rack, recomputed only when the hull changes. */
    public List<BlockPos> crystalRackPositions() { return crystalRackCells.of(blocks, revision); }
    /** Cells holding an Aether Cannon, recomputed only when the hull changes. */
    public List<BlockPos> cannonPositions() { return cannonCells.of(blocks, revision); }
    /** Cells holding a cargo pod, recomputed only when the hull changes. */
    public List<BlockPos> podPositions() { return podCells.of(blocks, revision); }
    /** The cells {@link Gardens} grows, recomputed only when the hull changes. */
    public List<BlockPos> gardenCells() { return gardenCells(Gardens.TAG); }
    List<BlockPos> gardenCells(Predicate<BlockState> gardenTag) { return gardenCells.of(blocks, revision, gardenTag); }
    /** The garden cells, cached on the block revision and on the tag predicate they were found with. */
    private static final class GardenCells {
        private Predicate<BlockState> tag; private List<BlockPos> cells; private int revision;
        List<BlockPos> of(Map<BlockPos, BlockState> blocks, int revision, Predicate<BlockState> tag) {
            if (cells == null || this.tag != tag || this.revision != revision) {
                cells = Gardens.cells(blocks, tag); this.tag = tag; this.revision = revision;
            }
            return cells;
        }
    }
    /** The hull cells whose state passes one test (usually a block tag), cached on the block revision. */
    private static final class TagCells {
        private final Predicate<BlockState> test; private List<BlockPos> cells; private int revision;
        TagCells(TagKey<Block> tag) { this(state -> state.is(tag)); }
        TagCells(Predicate<BlockState> test) { this.test = test; }
        List<BlockPos> of(Map<BlockPos, BlockState> blocks, int revision) {
            if (cells == null || this.revision != revision) {
                List<BlockPos> found = new ArrayList<>();
                for (var entry : blocks.entrySet()) if (test.test(entry.getValue())) found.add(entry.getKey());
                cells = List.copyOf(found); this.revision = revision;
            }
            return cells;
        }
    }
    /** Fitted handling parts, the side and lift jets the engines reach, and stabiliser authority, recomputed only when the hull or the mass changes. */
    public Handling handling() { return handling(HullStats.Classifier.TAGS); }
    Handling handling(HullStats.Classifier classifier) {
        if (cachedHandling == null || handlingRevision != revision || Double.compare(handlingMass, mass) != 0 || handlingClassifier != classifier) {
            cachedHandling = Handling.of(HullStats.of(blocks.values(), classifier), mass).reaching(fittedNozzles());
            handlingRevision = revision; handlingMass = mass; handlingClassifier = classifier;
        }
        return cachedHandling;
    }
    /** A collision box of a surface cell, pivot-relative, with the cell it belongs to. */
    public record Surface(BlockPos cell, AABB box) {}
    /**
     * Collision boxes of every cell with a face not covered by a full neighbouring collision block.
     * Moving in steps under a block, a hull can only first touch terrain through one of these.
     */
    public List<Surface> surfaceCollisionBoxes() {
        if (cachedSurface == null || surfaceRevision != revision) {
            ShipBlockView view = new ShipBlockView(this);
            Vec3 center = center();
            List<Surface> boxes = new ArrayList<>();
            for (var entry : blocks.entrySet()) {
                BlockState state = entry.getValue(); BlockPos p = entry.getKey();
                if (state.isAir()) continue;
                var shape = state.getCollisionShape(view, p);
                if (shape.isEmpty()) continue;
                boolean exposed = false;
                for (Direction direction : Direction.values()) {
                    BlockPos neighbor = p.relative(direction);
                    if (!state(neighbor).isCollisionShapeFullBlock(view, neighbor)) { exposed = true; break; }
                }
                if (exposed) for (AABB box : shape.toAabbs()) boxes.add(new Surface(p, box.move(p.getX() - center.x, p.getY(), p.getZ() - center.z)));
            }
            // Use the actual shapes here. Fences, for example, extend above their block cells.
            cachedSurfaceBounds = null;
            for (Surface surface : boxes)
                cachedSurfaceBounds = cachedSurfaceBounds == null ? surface.box() : cachedSurfaceBounds.minmax(surface.box());
            cachedSurface = List.copyOf(boxes); surfaceRevision = revision;
        }
        return cachedSurface;
    }
    /** The surface collision boxes of landing-skid cells, cached on the block revision like the surface boxes. */
    List<Surface> skidSurfaces() {
        if (cachedSkids == null || skidRevision != revision) {
            List<Surface> skids = new ArrayList<>();
            for (Surface surface : surfaceCollisionBoxes()) if (state(surface.cell()).is(SkydockBlocks.SKIDS)) skids.add(surface);
            cachedSkids = List.copyOf(skids); skidRevision = revision;
        }
        return cachedSkids;
    }
    /** The union of the surface collision boxes in hull space, null for a hull with none; cached with them. */
    public AABB surfaceBounds() {
        surfaceCollisionBoxes();
        return cachedSurfaceBounds;
    }
    /** The hull's bounds with what stands out of its cells: a fence on top reaches half a block over them. */
    public AABB reach() { return surfaceBounds() == null ? hullBounds() : hullBounds().minmax(surfaceBounds()); }
    public AABB hullBounds() {
        if (cachedHullBounds == null || hullRevision != revision) {
            AABB box = null;
            for (var entry : blocks.entrySet()) if (!entry.getValue().isAir()) {
                AABB cell = new AABB(entry.getKey()).move(center().scale(-1));
                box = box == null ? cell : box.minmax(cell);
            }
            cachedHullBounds = box == null ? localBounds() : box;
            hullRevision = revision;
        }
        return cachedHullBounds;
    }
    /** Every tread of the boarding ramps that are down, pivot-relative as {@link #hullBounds()} is; hull states are north-frame, so each ramp's facing is used as stored. */
    public List<AABB> rampBoxes() {
        if (cachedRampBoxes == null || rampRevision != revision) {
            List<RampGeometry.Ramp> ramps = new ArrayList<>();
            for (var entry : blocks.entrySet()) {
                BlockState state = entry.getValue();
                if (state.getBlock() instanceof BoardingRampBlock && state.getValue(BoardingRampBlock.EXTENSION) > 0)
                    ramps.add(new RampGeometry.Ramp(entry.getKey(), state.getValue(BoardingRampBlock.FACING), state.getValue(BoardingRampBlock.EXTENSION)));
            }
            cachedRampBoxes = ramps.isEmpty() ? List.of() : List.copyOf(RampGeometry.boxes(ramps, center()));
            rampRevision = revision;
        }
        return cachedRampBoxes;
    }
    /** The hull box grown to hold every deployed tread, pivot-relative: {@link #hullBounds()} itself when no ramp is down. */
    public AABB collisionBounds() {
        AABB hull = hullBounds();
        if (cachedCollision == null || collisionRevision != revision || collisionSource != hull) {
            cachedCollision = RampGeometry.bounds(hull, rampBoxes()); collisionSource = hull; collisionRevision = revision;
        }
        return cachedCollision;
    }
    public BlockState state(BlockPos p) { return blocks.getOrDefault(p, Blocks.AIR.defaultBlockState()); }
    /** Hull cells that still hold a block; a broken or removed block stays in {@link #blocks} as air, so the map's size is the hull as launched. */
    public int solidBlocks() { int n = 0; for (BlockState state : blocks.values()) if (!state.isAir()) n++; return n; }

    boolean refreshRailingConnections() {
        var railing = SkydockBlocks.TIMBER_RAILING.getOrNull();
        if (railing == null) return false;
        boolean changed = false;
        Map<BlockPos, BlockState> resolved = new LinkedHashMap<>();
        for (var entry : blocks.entrySet()) {
            BlockState state = entry.getValue();
            if (state.is(railing))
                state = FenceConnections.resolve(state, entry.getKey(), this::state, net.minecraft.world.level.EmptyBlockGetter.INSTANCE);
            resolved.put(entry.getKey(), state);
            changed |= state != entry.getValue();
        }
        if (changed) {
            blocks.clear();
            blocks.putAll(resolved);
            revision++;
        }
        return changed;
    }

    public CompoundTag save(HolderLookup.Provider registries, boolean includeBlocks) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id); if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("Team", team); tag.putString("Tier", tier.name()); tag.putString("Dimension", dimension.location().toString());
        tag.putLong("Dock", dock.asLong()); tag.putLong("Yard", yard.asLong()); tag.putString("DockFacing", dockFacing.getSerializedName());
        tag.putDouble("X", pose.x()); tag.putDouble("Y", pose.y()); tag.putDouble("Z", pose.z()); tag.putDouble("Yaw", pose.yaw());
        Vec3 center = center(); tag.putDouble("PivotX", center.x); tag.putDouble("PivotZ", center.z);
        tag.putDouble("Vx", velocity.x); tag.putDouble("Vy", velocity.y); tag.putDouble("Vz", velocity.z);
        tag.putDouble("YawVelocity", yawVelocity); tag.putBoolean("Cruise", cruise); tag.putDouble("CruiseSpeed", cruiseSpeed);
        if (telegraph != Telegraph.STOP) tag.putInt("Telegraph", telegraph);
        ShipNames.write(tag, "Name", name);
        if (!Double.isNaN(holdAltitude)) tag.putDouble("HoldAltitude", holdAltitude);
        if (!Double.isNaN(headingLock)) tag.putDouble("HeadingLock", headingLock);
        tag.putDouble("Mass", mass); tag.putDouble("Lift", lift); tag.putBoolean("Moored", moored);
        tag.putBoolean("Blocked", blocked); tag.putInt("Revision", revision); if (relocations != 0) tag.putInt("Relocations", relocations); tag.putInt("Cells", cells); tag.putInt("Engines", engines);
        tag.putString("Phase", phase);
        if (transferOrigin != null) {
            tag.putLong("TransferOrigin", transferOrigin.asLong()); tag.putLong("TransferDock", transferDock.asLong());
            tag.putString("TransferDimension", transferDimension.location().toString()); tag.putString("TransferFacing", transferFacing.getSerializedName());
            if (transferStep != Step.STARTED) tag.putString("TransferStep", transferStep.name().toLowerCase(Locale.ROOT));
        }
        if (transferHeld) tag.putBoolean(HELD, true);
        if (transferHeld || transferQuarantined) tag.putBoolean(QUARANTINED, transferQuarantined);
        if (pilot != null) tag.putUUID("Pilot", pilot);
        if (pilot != null && pilotAnchor != null) {
            tag.putDouble("AnchorX", pilotAnchor.x); tag.putDouble("AnchorY", pilotAnchor.y); tag.putDouble("AnchorZ", pilotAnchor.z);
        }
        if (landed) tag.putBoolean("Landed", true);
        if (kind != ShipKind.PLAYER) tag.putString("ShipKind", kind.key());
        if (wrecked) tag.putBoolean("Wrecked", true);
        if (routeTable != null) { tag.putLong("RouteTable", routeTable.asLong()); if (routeLeg != 0) tag.putInt("RouteLeg", routeLeg); }
        if (includeBlocks) {
            writeStates(tag, "Palette", "BlockPositions", "BlockStates", blocks);
            writeStates(tag, "BlueprintPalette", "BlueprintPositions", "BlueprintStates", blueprint);
            ListTag data = new ListTag();
            blockEntities.forEach((p, entity) -> { CompoundTag e = new CompoundTag(); e.putLong("Pos", p.asLong()); e.put("Data", entity.copy()); data.add(e); });
            tag.put("BlockData", data);
        }
        return tag;
    }
    /** The record this ship will have once {@link #finishLaunch} runs, built without changing the ship, so the journal can be written first. */
    CompoundTag saveLaunched(HolderLookup.Provider registries) {
        CompoundTag tag = save(registries, true);
        tag.putString("Phase", "active"); tag.put("BlockData", new ListTag());
        for (String key : new String[] {"TransferOrigin", "TransferDock", "TransferDimension", "TransferFacing", "TransferStep", HELD, QUARANTINED}) tag.remove(key);
        return tag;
    }
    /** Ends a launch in memory. The yard now holds the real block entities; keeping the journal copy would bloat every save. */
    void finishLaunch() { phase = "active"; transferOrigin = null; transferStep = Step.STARTED; transferHeld = transferQuarantined = false; transferFailures = 0; blockEntities.clear(); }

    /** One state compound per distinct state instead of per block keeps saves of large hulls small. */
    private static void writeStates(CompoundTag tag, String paletteKey, String positionKey, String stateKey, Map<BlockPos, BlockState> map) {
        Map<BlockState, Integer> palette = new HashMap<>();
        ListTag paletteTag = new ListTag();
        long[] positions = new long[map.size()];
        int[] states = new int[map.size()];
        int i = 0;
        for (var entry : map.entrySet()) {
            positions[i] = entry.getKey().asLong();
            states[i++] = palette.computeIfAbsent(entry.getValue(), state -> { paletteTag.add(NbtUtils.writeBlockState(state)); return paletteTag.size() - 1; });
        }
        tag.put(paletteKey, paletteTag); tag.putLongArray(positionKey, positions); tag.putIntArray(stateKey, states);
    }
    private static void readStates(CompoundTag tag, HolderLookup<net.minecraft.world.level.block.Block> lookup, String paletteKey, String positionKey, String stateKey, Map<BlockPos, BlockState> into) {
        ListTag paletteTag = tag.getList(paletteKey, Tag.TAG_COMPOUND);
        BlockState[] palette = new BlockState[paletteTag.size()];
        for (int i = 0; i < palette.length; i++) palette[i] = NbtUtils.readBlockState(lookup, paletteTag.getCompound(i));
        long[] positions = tag.getLongArray(positionKey);
        int[] states = tag.getIntArray(stateKey);
        for (int i = 0; i < Math.min(positions.length, states.length); i++)
            if (states[i] >= 0 && states[i] < palette.length) into.put(BlockPos.of(positions[i]), palette[states[i]]);
    }

    /** Saves from before facing docks have none: north, the original layout. */
    private static Direction facing(String name) {
        Direction facing = Direction.byName(name);
        return facing == null || facing.getAxis().isVertical() ? Direction.NORTH : facing;
    }
    /** A record with no marker, or one this version does not know, is taken as not yet pasted, the least advanced reading. */
    static Step step(String name) {
        for (Step step : Step.values()) if (step.name().equalsIgnoreCase(name)) return step;
        return Step.STARTED;
    }
    public static Ship load(CompoundTag tag, HolderLookup.Provider registries) { return load(tag, registries, false); }
    static Ship loadPersisted(CompoundTag tag, HolderLookup.Provider registries) { return load(tag, registries, true); }
    private static Ship load(CompoundTag tag, HolderLookup.Provider registries, boolean migrateLegacy) {
        Ship ship = new Ship();
        ship.id = tag.getUUID("Id"); ship.owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ship.team = tag.getString("Team"); ship.tier = DockTier.valueOf(tag.getString("Tier"));
        ship.dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("Dimension")));
        ship.dock = BlockPos.of(tag.getLong("Dock")); ship.yard = BlockPos.of(tag.getLong("Yard")); ship.dockFacing = facing(tag.getString("DockFacing"));
        ship.pose = new ShipPose(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"), tag.getDouble("Yaw")); ship.previousPose = ship.pose;
        if (tag.contains("PivotX", Tag.TAG_DOUBLE) && tag.contains("PivotZ", Tag.TAG_DOUBLE))
            ship.pivot = new Vec3(tag.getDouble("PivotX"), 0, tag.getDouble("PivotZ"));
        ship.velocity = new Vec3(tag.getDouble("Vx"), tag.getDouble("Vy"), tag.getDouble("Vz"));
        ship.yawVelocity = tag.getDouble("YawVelocity"); ship.cruise = tag.getBoolean("Cruise");
        ship.cruiseSpeed = Math.clamp(tag.getDouble("CruiseSpeed"), -FlightDynamics.MAX_TIER_SPEED, FlightDynamics.MAX_TIER_SPEED);
        ship.telegraph = Telegraph.clamp(tag.getInt("Telegraph"));
        ship.name = ShipNames.read(tag, "Name");
        ship.holdAltitude = tag.contains("HoldAltitude") ? tag.getDouble("HoldAltitude") : Double.NaN;
        ship.headingLock = tag.contains("HeadingLock") ? tag.getDouble("HeadingLock") : Double.NaN;
        ship.mass = tag.getDouble("Mass"); ship.lift = tag.getDouble("Lift"); ship.moored = tag.getBoolean("Moored"); ship.landed = tag.getBoolean("Landed");
        ship.kind = ShipKind.parse(tag.getString("ShipKind")); ship.wrecked = tag.getBoolean("Wrecked");
        ship.blocked = tag.getBoolean("Blocked"); ship.revision = tag.getInt("Revision"); ship.relocations = tag.getInt("Relocations"); ship.cells = tag.getInt("Cells"); ship.engines = tag.getInt("Engines");
        ship.phase = tag.getString("Phase");
        if (tag.contains("TransferOrigin")) {
            ship.transferOrigin = BlockPos.of(tag.getLong("TransferOrigin")); ship.transferDock = BlockPos.of(tag.getLong("TransferDock"));
            ship.transferDimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("TransferDimension")));
            ship.transferFacing = facing(tag.getString("TransferFacing"));
            ship.transferStep = step(tag.getString("TransferStep"));
        }
        ship.transferHeld = tag.getBoolean(HELD) && !ship.phase.equals("active");
        ship.transferQuarantined = (tag.contains(QUARANTINED) ? tag.getBoolean(QUARANTINED) : tag.getBoolean(HELD)) && !ship.phase.equals("active");
        if (tag.hasUUID("Pilot")) ship.pilot = tag.getUUID("Pilot");
        if (tag.contains("AnchorX")) ship.pilotAnchor = new Vec3(tag.getDouble("AnchorX"), tag.getDouble("AnchorY"), tag.getDouble("AnchorZ"));
        if (tag.contains("RouteTable", Tag.TAG_LONG)) { ship.routeTable = BlockPos.of(tag.getLong("RouteTable")); ship.routeLeg = Math.max(0, tag.getInt("RouteLeg")); }
        var lookup = registries.lookupOrThrow(Registries.BLOCK);
        if (tag.contains("Palette", Tag.TAG_LIST)) {
            readStates(tag, lookup, "Palette", "BlockPositions", "BlockStates", ship.blocks);
            for (Tag e : tag.getList("BlockData", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) e;
                ship.blockEntities.put(BlockPos.of(entry.getLong("Pos")), entry.getCompound("Data"));
            }
        } else for (Tag e : tag.getList("Blocks", Tag.TAG_COMPOUND)) {          // saves from before the palette format
            CompoundTag entry = (CompoundTag) e; BlockPos p = BlockPos.of(entry.getLong("Pos"));
            ship.blocks.put(p, NbtUtils.readBlockState(lookup, entry.getCompound("State")));
            if (entry.contains("Data")) ship.blockEntities.put(p, entry.getCompound("Data"));
        }
        if (tag.contains("BlueprintPalette", Tag.TAG_LIST)) readStates(tag, lookup, "BlueprintPalette", "BlueprintPositions", "BlueprintStates", ship.blueprint);
        else ship.blocks.forEach((p, state) -> { if (!state.isAir()) ship.blueprint.put(p, state); });
        if (migrateLegacy) ship.refreshRailingConnections();
        if (migrateLegacy && ship.pivot == null) ship.initializePivot();
        return ship;
    }
}
