package dev.skydock.race;

import dev.skydock.race.RaceSavedData.Course;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static dev.skydock.race.Courses.Role.RING;
import static dev.skydock.race.Courses.Role.START;
import static org.junit.jupiter.api.Assertions.*;

class GateBlockEntityTest {
    static final UUID PILOT = new UUID(7, 7);

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    // A wall sign, not a standing one: WallSignBlock.FACING is HorizontalDirectionalBlock.FACING, so gate(dimension) finds a facing;
    // an oak sign has only ROTATION.
    static GateBlockEntity gate(Courses.Role role) { return new GateBlockEntity(BlockEntityType.SIGN, BlockPos.ZERO, Blocks.OAK_WALL_SIGN.defaultBlockState(), role); }

    @Test void newGatesAreGateOneOnWhiteAtRadiusSix() { var g = gate(START); assertEquals(List.of(1, 0, 6, 1), List.of(g.number, g.channel, g.radius, g.laps)); }

    @Test void gateSettingsRoundTripAndClamp() {
        var g = gate(START); g.owner = PILOT; g.team = "blue"; g.number = 7; g.channel = 3; g.radius = 9; g.courseName = "Loop"; g.laps = 3;
        var back = gate(START); back.loadAdditional(g.saveWithoutMetadata(RegistryAccess.EMPTY), RegistryAccess.EMPTY);
        assertEquals(List.of(7, 3, 9, 3), List.of(back.number, back.channel, back.radius, back.laps)); assertEquals("Loop", back.courseName); assertEquals(PILOT, back.owner);
        CompoundTag wild = new CompoundTag(); wild.putInt("Number", 99); wild.putInt("Channel", -4); wild.putInt("Radius", 1); wild.putInt("Laps", 12); wild.putString("CourseName", "§aAbcdefghijklmnopqrstuvwxyz");
        var clamped = gate(START); clamped.loadAdditional(wild, RegistryAccess.EMPTY);
        assertEquals(List.of(32, 0, 3, 5), List.of(clamped.number, clamped.channel, clamped.radius, clamped.laps)); assertEquals("Abcdefghijklmnopqrstuvwx", clamped.courseName);
    }

    @Test void aRingGateSavesNoCourseKeys() { var tag = gate(RING).saveWithoutMetadata(RegistryAccess.EMPTY); assertFalse(tag.contains("CourseName")); assertFalse(tag.contains("Laps")); }

    @Test void clientsGetSettingsButNeverTheOwner() {
        var g = gate(RING); g.owner = PILOT; g.team = "blue"; var tag = g.getUpdateTag(RegistryAccess.EMPTY);
        assertFalse(tag.contains("Owner")); assertFalse(tag.contains("Team")); assertTrue(tag.contains("Radius"));
    }

    @Test void aGateReadsItsFacingFromItsBlock() { assertEquals(Direction.NORTH, gate(RING).gate(Level.OVERWORLD).facing()); }

    @Test void aStartGatePutBackTakesItsCourseSettings() {
        Course course = new RaceSavedData().openCourse(GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), PILOT, "").course();
        course.channel = 5; course.laps = 3; course.name = "Red Loop";
        var start = gate(START); Races.restore(start, course);
        assertEquals(List.of(5, 3), List.of(start.channel, start.laps)); assertEquals("Red Loop", start.courseName);
        assertEquals(5, start.gate(Level.OVERWORLD).channel(), "the registry entry written from it carries the channel");
    }
}
