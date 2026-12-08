package dev.skydock.ship;

import dev.skydock.data.ExplosionRules;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ShipBlastTest {
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    private static final ExplosionRules RULES = ExplosionRules.DEFAULT;
    private static final BlockState PLANK = Blocks.OAK_PLANKS.defaultBlockState();

    @Test void aBlastWeakensInAStraightLineToItsReach() {
        assertEquals(1, ShipBlast.falloff(0, 8));
        assertEquals(.5, ShipBlast.falloff(4, 8), 1e-9);
        assertEquals(0, ShipBlast.falloff(8, 8));
        assertEquals(0, ShipBlast.falloff(20, 8), "never below nothing");
        assertEquals(1, ShipBlast.falloff(-1, 8), "nor above everything");
        assertEquals(0, ShipBlast.falloff(0, 0));
    }

    @Test void theGapIsToTheNearestFaceOfTheCell() {
        BlockPos cell = new BlockPos(0, 0, 0);
        assertEquals(0, ShipBlast.gap(cell, new Vec3(.5, .5, .5)), "inside");
        assertEquals(0, ShipBlast.gap(cell, new Vec3(1, .5, .5)), "on the face");
        assertEquals(2, ShipBlast.gap(cell, new Vec3(3, .5, .5)), 1e-9);
        assertEquals(Math.sqrt(2), ShipBlast.gap(cell, new Vec3(2, 2, .5)), 1e-9, "past an edge");
    }

    @Test void theBlastStrikesTheCellNearestIt() {
        Map<BlockPos, BlockState> hull = new HashMap<>();
        for (int x = 0; x < 5; x++) hull.put(new BlockPos(x, 0, 0), PLANK);
        hull.put(new BlockPos(9, 0, 0), Blocks.AIR.defaultBlockState());
        assertEquals(new BlockPos(4, 0, 0), ShipBlast.nearestCell(hull, new Vec3(12, .5, .5)), "air is not hull");
        assertEquals(new BlockPos(2, 0, 0), ShipBlast.nearestCell(hull, new Vec3(2.5, 3, .5)));
        assertEquals(new BlockPos(1, 0, 0), ShipBlast.nearestCell(hull, new Vec3(2, 3, .5)), "a tie goes the same way every time");
        assertNull(ShipBlast.nearestCell(Map.of(), Vec3.ZERO));
    }

    @Test void theSameBlastThrowsAScoutAndBarelyRocksADreadnought() {
        Vec3 east = new Vec3(1, 0, 0);
        double tnt = RULES.shovePerPower() * 4;
        assertEquals(2.4, ShipBlast.shove(tnt, 5_000, east).x * 20, 1e-9, "a five-tonne scout, in blocks a second");
        assertEquals(.24, ShipBlast.shove(tnt, 50_000, east).x * 20, 1e-9, "ten times the mass, a tenth the shove");
        assertEquals(Vec3.ZERO, ShipBlast.shove(tnt, 0, east));
        assertEquals(Vec3.ZERO, ShipBlast.shove(0, 5_000, east));
    }

    @Test void theHullIsDrivenAwayFromTheBlast() {
        assertEquals(new Vec3(1, 0, 0), ShipBlast.away(new Vec3(5, 0, 0), new Vec3(9, 0, 0), Vec3.ZERO));
        assertEquals(new Vec3(0, 0, 1), ShipBlast.away(Vec3.ZERO, new Vec3(0, 0, 3), Vec3.ZERO), "a blast inside the struck cell drives from the hull's middle");
        assertEquals(new Vec3(0, 1, 0), ShipBlast.away(Vec3.ZERO, Vec3.ZERO, Vec3.ZERO), "and at the very middle, up");
    }

    @Test void aBlastStrikesHardestAtItsHeartAndDentsArmourOnlyClose() {
        Ship ship = new Ship(); ship.kind = ShipKind.PLAYER;
        ShipDamage.StrikeRules close = ShipBlast.strikeRules(RULES, ship, 4, 1);
        assertEquals(16, close.damage(), 1e-9, "TNT point blank: eight planks");
        assertEquals(3, close.radius(), 1e-9);
        assertEquals(1, close.dents());
        assertTrue(close.drops() && close.ignoreGamerule());
        ShipDamage.StrikeRules far = ShipBlast.strikeRules(RULES, ship, 4, .25);
        assertEquals(4, far.damage(), 1e-9);
        assertEquals(0, far.dents(), "a distant blast only scorches armour");
        ship.kind = ShipKind.PIRATE;
        assertFalse(ShipBlast.strikeRules(RULES, ship, 4, 1).drops(), "a pirate hull drops nothing, as under a cannon");
        assertEquals(8, ShipBlast.strikeRules(new ExplosionRules(2, 4, 4, 24, 1, 0), ship, 10, 1).radius(), "the reach into a hull is held to eight");
    }

    @Test void whoseBlastMayBreakWhichHull() {
        assertTrue(ShipBlast.mayBreak(true, false, false, false, null, false), "a creeper breaks a hull under the collision rule");
        assertFalse(ShipBlast.mayBreak(false, true, true, false, null, false), "and not without it");
        assertFalse(ShipBlast.mayBreak(true, true, true, true, true, true), "a wreck never breaks");
        assertTrue(ShipBlast.mayBreak(false, false, false, true, false, false), "a player's TNT always breaks a pirate");
        assertTrue(ShipBlast.mayBreak(true, false, false, false, true, false), "and their own ship under the collision rule");
        assertFalse(ShipBlast.mayBreak(false, true, true, false, true, false));
        assertFalse(ShipBlast.mayBreak(true, true, false, false, false, false), "another player's only with ship PvP");
        assertFalse(ShipBlast.mayBreak(true, false, true, false, false, false), "and server PvP");
        assertTrue(ShipBlast.mayBreak(true, true, true, false, false, false));
    }
}
