package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RampHoldTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @Test void looseItemsAndOrbsDoNotStopAGangway() {
        assertFalse(Ramps.blocksTread(ItemEntity.class, false));
        assertFalse(Ramps.blocksTread(ExperienceOrb.class, false));
        assertTrue(Ramps.blocksTread(Zombie.class, false));
        assertTrue(Ramps.blocksTread(Player.class, false));
        assertFalse(Ramps.blocksTread(Player.class, true), "spectators pass through");
    }
}
