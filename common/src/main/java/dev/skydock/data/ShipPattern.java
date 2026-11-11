package dev.skydock.data;

import dev.skydock.Skydock;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.EngineBodyBlock;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EnginePartBlock;
import dev.skydock.engine.EngineShape;
import dev.skydock.engine.NozzleState;
import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.Handling;
import dev.skydock.ship.HullStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** An immutable ship recipe in north-frame dock-local coordinates, built in or loaded from a datapack. {@code name} and {@code description} are translation keys or plain text;
 * the {@code unlock} kind says who may see and build it: {@code NONE} is free for everyone, {@code SHOP} is hidden until the player bought it in the cargo shop,
 * {@code PRIZE} until the player won or was awarded it, and {@code NPC} is never shown or built, because it describes a hull the server spawns. A {@code steamTwinOf} pattern (null for
 * any other) is the steam-engined twin of that pattern, shown in its place when the pack has no fuel oil and unlocked with it.
 * A formed engine is stored formed: its controller with its {@code formed} value and every other cell as the engine's body state,
 * each body cell charged as the part of its role. Controllers are kept unlit, whatever state they were captured in.
 */
public record ShipPattern(ResourceLocation id, String name, String description, DockTier tier, List<Block> blocks, Unlock unlock,
                          ResourceLocation steamTwinOf) {
    /** Who may see and build a pattern. */
    public enum Unlock {
        NONE, SHOP, PRIZE, NPC;

        /** The file value: the lower-case name. */
        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }

        /** The kind whose {@link #key()} is exactly {@code value}. */
        public static Unlock parse(String value) {
            for (Unlock kind : values()) if (kind.key().equals(value)) return kind;
            throw new IllegalArgumentException("Unknown unlock '" + value + "'; the values are 'none', 'shop', 'prize' and 'npc'");
        }
    }

    public ShipPattern(ResourceLocation id, String name, String description, DockTier tier, List<Block> blocks) { this(id, name, description, tier, blocks, Unlock.NONE); }
    public ShipPattern(ResourceLocation id, String name, String description, DockTier tier, List<Block> blocks, boolean shopOnly) {
        this(id, name, description, tier, blocks, shopOnly ? Unlock.SHOP : Unlock.NONE);
    }
    public ShipPattern(ResourceLocation id, String name, String description, DockTier tier, List<Block> blocks, Unlock unlock) {
        this(id, name, description, tier, blocks, unlock, null);
    }
    public ShipPattern(ResourceLocation id, String name, String description, DockTier tier, List<Block> blocks, boolean shopOnly, ResourceLocation steamTwinOf) {
        this(id, name, description, tier, blocks, shopOnly ? Unlock.SHOP : Unlock.NONE, steamTwinOf);
    }

    /** Whether the pattern is hidden from players until they unlock it (any kind but {@code NONE}). */
    public boolean shopOnly() { return unlock != Unlock.NONE; }

    public ShipPattern {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(tier, "tier");
        Objects.requireNonNull(blocks, "blocks");
        Objects.requireNonNull(unlock, "unlock");
        if (name.isBlank()) throw new IllegalArgumentException("Pattern name cannot be blank");
        Set<BlockPos> occupied = new LinkedHashSet<>();
        List<Block> checked = new ArrayList<>(blocks.size());
        for (Block cell : blocks) {
            Objects.requireNonNull(cell, "pattern block");
            BlockPos pos = cell.pos().immutable();
            if (pos.getX() < 0 || pos.getX() >= tier.width || pos.getY() < 0 || pos.getY() >= tier.height
                    || pos.getZ() < 0 || pos.getZ() >= tier.length)
                throw new IllegalArgumentException("Pattern block outside " + tier.key() + " dock: " + pos);
            if (cell.state().isAir()) throw new IllegalArgumentException("Patterns cannot contain air cells: " + pos);
            if (itemFor(cell.state()) == Items.AIR)
                throw new IllegalArgumentException("Pattern block has no inventory item: " + cell.state().getBlock());
            if (!occupied.add(pos)) throw new IllegalArgumentException("Duplicate pattern cell: " + pos);
            // A controller exported lit would never match the unlit one its empty block entity turns into while the engine is placed.
            // A crop, cauldron, composter, hive or anchor is held at its base so a dock never builds it grown or full for the price of one item.
            checked.add(new Block(pos, restoredState(dev.skydock.engine.EngineControllerBlock.unlit(cell.state())), cell.decoration()));
        }
        if (checked.isEmpty()) throw new IllegalArgumentException("Pattern cannot be empty");
        blocks = List.copyOf(checked);
    }

    /** The id a twin unlocks under: its original's, so buying the original in the cargo shop unlocks both; any other pattern's own. */
    public ResourceLocation unlockId() { return steamTwinOf != null ? steamTwinOf : id; }

    /**
     * The item a cell is built from and charged as: an engine body cell's is the part of its role in the engine's era (the
     * {@code instanceof} check works before tags are bound, as pattern files load); any other block's is its own item, air for none.
     */
    public static Item itemFor(BlockState state) {
        if (state.getBlock() instanceof EngineBodyBlock body) {
            String id = itemIdFor(BuiltInRegistries.BLOCK.getKey(body).toString(), body.cellOf(state).index(), ignored -> Optional.of(body.design()));
            return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        }
        return Item.byBlock(state.getBlock());
    }

    /**
     * {@link #itemFor} by id, free of the registries: when {@code designs} names {@code blockId} an engine body, the id of the part of
     * {@code cell}'s role in that engine's era; otherwise {@code blockId} itself. {@code cell} is read only for an engine body.
     */
    public static String itemIdFor(String blockId, int cell, Function<String, Optional<EngineDesign>> designs) {
        return designs.apply(blockId)
                .map(design -> Skydock.id(EnginePartBlock.idOf(design.era(), EngineShape.of(design).cells().get(cell).role())).toString())
                .orElse(blockId);
    }

    public record Block(BlockPos pos, BlockState state, boolean decoration) {
        public Block {
            Objects.requireNonNull(pos, "pos");
            Objects.requireNonNull(state, "state");
            pos = pos.immutable();
        }
    }

    public record Stats(int blocks, int structuralBlocks, double mass, double lift, int cells, int engines,
                        double power, double topSpeed, int width, int height, int length,
                        double turnRate, double climbRate, int guns, int armour) {}

    /** Steady climb per tick as a share of the vertical authority: the .25 blend over 1 - .9 x .75 that ShipPhysics settles to. */
    private static final double STEADY_CLIMB = .25 / (1 - .9 * .75);

    /** Degrees per second at full airflow with the given fitted fins and side nozzles. */
    public static double turnRate(double mass, int hullLength, int fins, int sideNozzles) {
        double perTick = FlightDynamics.turnRate(mass, hullLength) * Handling.turnFactor(fins, 1, sideNozzles);
        return Math.min(Handling.MAX_TURN, perTick) * 20;
    }

    /** Blocks per second at full climb, negative when the design sinks. */
    public static double climbRate(double mass, double lift, int liftNozzles, boolean powered) {
        double buoyancy = mass <= 0 ? 0 : (lift - mass) / mass;
        double vertical = buoyancy < 0 ? Handling.sink(buoyancy, liftNozzles, powered) : Handling.climbAuthority(buoyancy, liftNozzles, powered);
        return vertical * STEADY_CLIMB * 20;
    }

    public List<Block> included(boolean decorations) {
        if (decorations) return blocks;
        return blocks.stream().filter(cell -> !cell.decoration()).toList();
    }

    /** Cost and preview are deliberately derived from the same cell list. */
    public Map<Item, Integer> cost(boolean decorations) { return tally(included(decorations), ShipPattern::itemFor); }

    /** {@link #cost} keyed by whatever {@code item} names each cell's item with: the seam that lets tests charge stand-in cells. */
    static Map<String, Integer> costIds(List<Block> cells, Function<BlockState, String> item) { return tally(cells, item); }

    /** The count properties whose value is how many items a block took to place and drops: candles, sea pickles, turtle eggs, petals, snow layers. */
    private static final List<IntegerProperty> COUNTS = List.of(BlockStateProperties.CANDLES, BlockStateProperties.PICKLES, BlockStateProperties.EGGS,
            BlockStateProperties.FLOWER_AMOUNT, BlockStateProperties.LAYERS);

    /**
     * How many of its item a cell costs: what the block took to place and drops. Two for a double slab, the count of a block of several
     * (four candles cost four, eight snow layers eight), one per face of glow lichen or a sculk vein, else one. The dock, the hammer and the
     * gantry all charge this.
     */
    public static int itemCount(BlockState state) {
        if (state.hasProperty(SlabBlock.TYPE) && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) return 2;
        for (IntegerProperty count : COUNTS) if (state.hasProperty(count)) return Math.max(1, state.getValue(count));
        if (state.getBlock() instanceof MultifaceBlock) {
            int faces = 0;
            for (Direction direction : Direction.values()) if (MultifaceBlock.hasFace(state, direction)) faces++;
            return Math.max(1, faces);
        }
        return 1;
    }

    /** Growth and fill states a restore puts back at their lowest: crops and other ageing plants, hatching eggs, honey, compost and anchor charge. */
    private static final List<IntegerProperty> GROWTH = List.of(BlockStateProperties.AGE_1, BlockStateProperties.AGE_2, BlockStateProperties.AGE_3,
            BlockStateProperties.AGE_4, BlockStateProperties.AGE_5, BlockStateProperties.AGE_7, BlockStateProperties.AGE_15, BlockStateProperties.AGE_25,
            BlockStateProperties.STAGE, BlockStateProperties.HATCH, BlockStateProperties.LEVEL_HONEY, BlockStateProperties.LEVEL_COMPOSTER,
            BlockStateProperties.RESPAWN_ANCHOR_CHARGES);
    /** Flags a restore clears: what a block holds (berries, a book, a record, bottles, shelved books), which it never comes back with. */
    private static final List<BooleanProperty> HOLDS = List.of(BlockStateProperties.BERRIES, BlockStateProperties.HAS_BOOK, BlockStateProperties.HAS_RECORD,
            BlockStateProperties.HAS_BOTTLE_0, BlockStateProperties.HAS_BOTTLE_1, BlockStateProperties.HAS_BOTTLE_2,
            BlockStateProperties.CHISELED_BOOKSHELF_SLOT_0_OCCUPIED, BlockStateProperties.CHISELED_BOOKSHELF_SLOT_1_OCCUPIED,
            BlockStateProperties.CHISELED_BOOKSHELF_SLOT_2_OCCUPIED, BlockStateProperties.CHISELED_BOOKSHELF_SLOT_3_OCCUPIED,
            BlockStateProperties.CHISELED_BOOKSHELF_SLOT_4_OCCUPIED, BlockStateProperties.CHISELED_BOOKSHELF_SLOT_5_OCCUPIED);

    /**
     * The state a lost cell comes back as when restored for {@link #itemCount} of {@link #itemFor}: what that item places, so a restore
     * never makes anything. Growth, fill and contents go back to their base (ripe wheat at age 0, an empty composter, a hive with no honey,
     * an uncharged anchor, a lectern with no book); any filled cauldron is a plain empty cauldron. Shape, facing and counts stay as recorded.
     * A block entity is never restored either: the placed block makes a fresh, empty one.
     */
    public static BlockState restoredState(BlockState state) {
        if (state.getBlock() instanceof AbstractCauldronBlock) return Blocks.CAULDRON.defaultBlockState();
        for (IntegerProperty growth : GROWTH)
            if (state.hasProperty(growth)) state = state.setValue(growth, Collections.min(growth.getPossibleValues()));
        for (BooleanProperty holds : HOLDS) if (state.hasProperty(holds)) state = state.setValue(holds, false);
        return state;
    }

    private static <K> Map<K, Integer> tally(List<Block> cells, Function<BlockState, K> item) {
        Map<K, Integer> cost = new LinkedHashMap<>();
        for (Block cell : cells) cost.merge(item.apply(cell.state()), itemCount(cell.state()), Integer::sum);
        return Collections.unmodifiableMap(cost);
    }

    public Stats stats(boolean decorations) { return stats(decorations, HullStats.Classifier.TAGS, DriveNetworks.Kinds.TAGS); }

    /**
     * The design figures, with {@code classifier} and {@code kinds} reading the cells (tests pass stand-ins). Power is the old engines'
     * thrust plus each duct network's engines capped by the aft jets it reaches. Top speed is what that power holds at FULL against drag,
     * up to the best engine's limit, as {@link dev.skydock.engine.Vectoring#topSpeed} reckons it in blocks per tick. Turn and climb
     * count only reachable jets: off-centre side jets and lift jets on a network with an engine, not buried in the hull.
     */
    Stats stats(boolean decorations, HullStats.Classifier classifier, DriveNetworks.Kinds kinds) {
        List<Block> included = included(decorations);
        HullStats hull = new HullStats(classifier);
        Map<BlockPos, BlockState> cells = new HashMap<>();
        double direct = 0;
        for (Block cell : included) {
            hull.add(cell.state(), cell.decoration());
            cells.put(cell.pos(), cell.state());
            if (classifier.engine(cell.state()) && kinds.engine(cell.pos(), cell.state()) == null) direct += classifier.thrust(cell.state());
        }
        AABB bounds = bounds(decorations);
        BlockState air = Blocks.AIR.defaultBlockState();
        DriveNetworks networks = DriveNetworks.build(cells, p -> cells.getOrDefault(p, air), bounds, kinds);
        NozzleState fitted = NozzleState.fitted(networks);
        double power = direct + networks.forwardThrust(p -> classifier.thrust(cells.get(p)));
        return new Stats(included.size(), hull.structural(), hull.mass(), hull.lift(), hull.liftSources(), hull.engines(),
                power, dev.skydock.engine.Vectoring.topSpeed(direct, power - direct, hull.maxSpeed(), hull.mass()), (int) bounds.getXsize(), (int) bounds.getYsize(), (int) bounds.getZsize(),
                turnRate(hull.mass(), (int) Math.max(bounds.getXsize(), bounds.getZsize()), hull.count(HullStats.Part.RUDDER), fitted.turnSide()),
                climbRate(hull.mass(), hull.lift(), fitted.lift(), hull.engines() > 0),
                hull.count(HullStats.Part.CANNON), hull.count(HullStats.Part.ARMOUR));
    }

    public AABB bounds(boolean decorations) {
        List<Block> cells = included(decorations);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Block cell : cells) {
            BlockPos pos = cell.pos();
            minX = Math.min(minX, pos.getX()); minY = Math.min(minY, pos.getY()); minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX()); maxY = Math.max(maxY, pos.getY()); maxZ = Math.max(maxZ, pos.getZ());
        }
        return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }
}
