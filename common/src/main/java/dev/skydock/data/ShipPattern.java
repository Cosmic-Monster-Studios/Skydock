package dev.skydock.data;

import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.Handling;
import dev.skydock.ship.HullStats;
import dev.skydock.ship.NozzleJob;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** An immutable ship recipe in north-frame dock-local coordinates, built in or loaded from a datapack. {@code name} and {@code description} are translation keys or plain text;
 * a {@code shopOnly} pattern is hidden from players who have not unlocked it in the cargo shop. */
public record ShipPattern(ResourceLocation id, String name, String description, DockTier tier, List<Block> blocks, boolean shopOnly) {
    public ShipPattern(ResourceLocation id, String name, String description, DockTier tier, List<Block> blocks) { this(id, name, description, tier, blocks, false); }

    public ShipPattern {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(tier, "tier");
        Objects.requireNonNull(blocks, "blocks");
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
            if (Item.byBlock(cell.state().getBlock()) == Items.AIR)
                throw new IllegalArgumentException("Pattern block has no inventory item: " + cell.state().getBlock());
            if (!occupied.add(pos)) throw new IllegalArgumentException("Duplicate pattern cell: " + pos);
            checked.add(new Block(pos, cell.state(), cell.decoration()));
        }
        if (checked.isEmpty()) throw new IllegalArgumentException("Pattern cannot be empty");
        blocks = List.copyOf(checked);
    }

    public record Block(BlockPos pos, BlockState state, boolean decoration) {
        public Block {
            Objects.requireNonNull(pos, "pos");
            Objects.requireNonNull(state, "state");
            pos = pos.immutable();
        }
    }

    public record Stats(int blocks, int structuralBlocks, double mass, double lift, int cells, int engines,
                        double power, double maxSpeed, int width, int height, int length,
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
    public Map<Item, Integer> cost(boolean decorations) {
        Map<Item, Integer> cost = new LinkedHashMap<>();
        for (Block cell : included(decorations)) cost.merge(Item.byBlock(cell.state().getBlock()), 1, Integer::sum);
        return Collections.unmodifiableMap(cost);
    }

    public Stats stats(boolean decorations) {
        List<Block> included = included(decorations);
        HullStats hull = new HullStats(HullStats.Classifier.TAGS);
        for (Block cell : included) hull.add(cell.state(), cell.decoration());
        AABB bounds = bounds(decorations);
        return new Stats(included.size(), hull.structural(), hull.mass(), hull.lift(), hull.liftSources(), hull.engines(),
                hull.power(), hull.maxSpeed(), (int) bounds.getXsize(), (int) bounds.getYsize(), (int) bounds.getZsize(),
                turnRate(hull.mass(), (int) Math.max(bounds.getXsize(), bounds.getZsize()), hull.count(HullStats.Part.RUDDER), hull.nozzles(NozzleJob.SIDE)),
                climbRate(hull.mass(), hull.lift(), hull.nozzles(NozzleJob.LIFT), hull.engines() > 0),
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
