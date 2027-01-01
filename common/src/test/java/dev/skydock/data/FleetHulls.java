package dev.skydock.data;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The shipped ships as hulls of vanilla blocks, for tests outside this package that need their real size: a whole block of Skydock's is stone, any other a slab. */
public final class FleetHulls {
    private FleetHulls() {}

    public static List<String> ids() { return List.copyOf(FleetRules.ROSTER.keySet()); }
    public static DockTier tier(String id) { return PatternAudit.audit(id).tier(); }
    /** The palette's own text for every cell. */
    public static Map<BlockPos, String> cells(String id) { return PatternAudit.cells(id); }
    public static Map<BlockPos, BlockState> blocks(String id) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        cells(id).forEach((p, text) -> blocks.put(p, text.startsWith("minecraft:") ? PatternJson.state(text)
                : (FleetRules.CUBES.contains(FleetRules.name(text)) ? Blocks.STONE : Blocks.STONE_SLAB).defaultBlockState()));
        return blocks;
    }
}
