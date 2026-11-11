package dev.skydock.harbour;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** The quilted balloons a sky harbour hangs from. */
public final class HarbourBalloons {
    private HarbourBalloons() {}

    /** Unbreakable wool on which no mob spawns: the corner balloons' tops are open sky beyond the deck lamps. */
    public static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.WOOL).isValidSpawn((s, l, p, e) -> false);
    }
}
