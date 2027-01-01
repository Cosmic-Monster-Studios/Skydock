package dev.skydock.engine;

import dev.skydock.data.ShipPattern;
import dev.skydock.engine.EngineShape.Role;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a pattern charges for an engine cell, and what hammer repair puts back in a lost one. */
class PatternCellsTest {
    /** Block ids to designs, as the registry would give them: only Skydock's engine bodies are designs. */
    private static final Function<String, Optional<EngineDesign>> DESIGNS = id -> {
        ResourceLocation key = ResourceLocation.parse(id);
        return key.getNamespace().equals("skydock") ? EngineDesign.byId(key.getPath()) : Optional.empty();
    };
    /** The part each role is built from, per era, written out here rather than read from the code under test. */
    private static final Map<String, Map<Role, String>> PARTS = Map.of(
            "STEAM", Map.of(Role.CASING, "skydock:boiler_plating", Role.WORKING, "skydock:steam_cylinder", Role.OUTLET, "skydock:steam_outlet"),
            "TURBINE", Map.of(Role.CASING, "skydock:turbine_casing", Role.WORKING, "skydock:turbine_rotor_housing", Role.OUTLET, "skydock:exhaust_outlet"),
            "AETHER", Map.of(Role.CASING, "skydock:aether_frame", Role.WORKING, "skydock:aether_resonator", Role.OUTLET, "skydock:aether_outlet"));

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void aBodyCellCostsItsRolesPart() {
        assertEquals("skydock:steam_cylinder", ShipPattern.itemIdFor("skydock:steam_engine_small", first(EngineDesign.ALL.getFirst(), Role.WORKING), DESIGNS));
        assertEquals("skydock:steam_outlet", ShipPattern.itemIdFor("skydock:steam_engine_small", first(EngineDesign.ALL.getFirst(), Role.OUTLET), DESIGNS));
        assertEquals("skydock:boiler_plating", ShipPattern.itemIdFor("skydock:steam_engine_small", first(EngineDesign.ALL.getFirst(), Role.CASING), DESIGNS));
        for (EngineDesign design : EngineDesign.ALL) for (Role role : new Role[] {Role.CASING, Role.WORKING, Role.OUTLET}) {
            assertEquals(PARTS.get(design.era().name()).get(role), ShipPattern.itemIdFor("skydock:" + design.id(), first(design, role), DESIGNS),
                    design.id() + " " + role);
        }
    }

    @Test void anyOtherBlockCostsItsOwnItem() {
        assertEquals("minecraft:oak_planks", ShipPattern.itemIdFor("minecraft:oak_planks", 0, DESIGNS));
        assertEquals("skydock:boiler_plating", ShipPattern.itemIdFor("skydock:boiler_plating", 0, DESIGNS), "a loose part is itself");
    }

    private static int first(EngineDesign design, Role role) {
        for (EngineShape.Cell c : EngineShape.of(design).cells()) if (c.role() == role) return c.index();
        throw new AssertionError(design.id() + " has no " + role);
    }

    // Hammer repair: a stand-in body (bedrock), stand-in formed and unformed controllers (lit and unlit furnaces).
    private static final BlockPos AT = new BlockPos(20, 64, 20);
    private static final EngineDesign SMALL = EngineDesign.ALL.getFirst();
    private static final BlockState BODY = Blocks.BEDROCK.defaultBlockState(), PART = Blocks.IRON_BLOCK.defaultBlockState();
    private static final BlockState FORMED = Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.LIT, true);
    private static final BlockState UNFORMED = Blocks.FURNACE.defaultBlockState();
    private static final Predicate<BlockState> IS_FORMED = s -> s == FORMED;
    private static final BiPredicate<BlockState, EngineShape.Cell> HOLDS = (s, c) -> s == BODY;

    private static Map<BlockPos, BlockState> whole(Direction facing) {
        Map<BlockPos, BlockState> world = new HashMap<>();
        EngineShape shape = EngineShape.of(SMALL);
        for (EngineShape.Cell c : shape.cells()) world.put(shape.world(AT, facing, c), c.role() == Role.CONTROLLER ? FORMED : BODY);
        return world;
    }

    private static Function<BlockPos, BlockState> at(Map<BlockPos, BlockState> world) {
        return p -> world.getOrDefault(p, Blocks.AIR.defaultBlockState());
    }

    private static EngineShape.Cell cell(Role role) { return EngineShape.of(SMALL).cells().get(first(SMALL, role)); }

    @Test void aLostBodyCellComesBackAsABodyWhileItsControllerStandsFormed() {
        for (Direction facing : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            Map<BlockPos, BlockState> world = whole(facing);
            EngineShape.Cell lost = cell(Role.WORKING);
            world.remove(EngineShape.of(SMALL).world(AT, facing, lost));
            assertTrue(Forming.restoresFormed(at(world), AT, facing, SMALL, lost, IS_FORMED, HOLDS), facing + ": the formed engine gets its body back");
        }
    }

    @Test void aLostBodyCellComesBackAsAPartOnceTheEngineHasUnformed() {
        Map<BlockPos, BlockState> world = whole(Direction.EAST);
        EngineShape.Cell lost = cell(Role.OUTLET);
        world.remove(EngineShape.of(SMALL).world(AT, Direction.EAST, lost));
        world.replaceAll((p, s) -> s == FORMED ? UNFORMED : PART);
        assertFalse(Forming.restoresFormed(at(world), AT, Direction.EAST, SMALL, lost, IS_FORMED, HOLDS), "an unformed controller");
        world.remove(AT);
        assertFalse(Forming.restoresFormed(at(world), AT, Direction.EAST, SMALL, lost, IS_FORMED, HOLDS), "no controller at all");
        assertFalse(Forming.restoresFormed(p -> null, AT, Direction.EAST, SMALL, lost, IS_FORMED, HOLDS), "an unloaded controller");
    }

    @Test void aLostControllerComesBackFormedOnlyOverAWholeBody() {
        EngineShape.Cell controller = EngineShape.of(SMALL).controller();
        Map<BlockPos, BlockState> world = whole(Direction.WEST);
        world.remove(AT);
        assertTrue(Forming.restoresFormed(at(world), AT, Direction.WEST, SMALL, controller, IS_FORMED, HOLDS), "every body still stands");
        world.put(EngineShape.of(SMALL).world(AT, Direction.WEST, cell(Role.CASING)), PART);
        assertFalse(Forming.restoresFormed(at(world), AT, Direction.WEST, SMALL, controller, IS_FORMED, HOLDS), "one cell is a part");
        world.remove(EngineShape.of(SMALL).world(AT, Direction.WEST, cell(Role.CASING)));
        assertFalse(Forming.restoresFormed(at(world), AT, Direction.WEST, SMALL, controller, IS_FORMED, HOLDS), "one cell is empty");
    }

    // A pattern's controller is kept unlit, and the assembly's checks do not compare a controller's lit flag; a lit furnace stands in.
    private static final Predicate<BlockState> IS_CONTROLLER = s -> s.is(Blocks.FURNACE);
    private static final BlockState LIT_CONTROLLER = Blocks.FURNACE.defaultBlockState().setValue(EngineControllerBlock.LIT, true);

    @Test void aCapturedControllerIsWrittenUnlit() {
        assertEquals(UNFORMED, EngineControllerBlock.unlit(LIT_CONTROLLER, IS_CONTROLLER), "an exported lit controller is kept unlit");
        BlockState litSmoker = Blocks.SMOKER.defaultBlockState().setValue(EngineControllerBlock.LIT, true);
        assertEquals(litSmoker, EngineControllerBlock.unlit(litSmoker, IS_CONTROLLER), "any other block keeps its state");
        assertEquals(Blocks.OAK_PLANKS.defaultBlockState(), EngineControllerBlock.unlit(Blocks.OAK_PLANKS.defaultBlockState(), IS_CONTROLLER));
        BlockState litWorldFurnace = Blocks.FURNACE.defaultBlockState().setValue(EngineControllerBlock.LIT, true);
        assertEquals(litWorldFurnace, EngineControllerBlock.unlit(litWorldFurnace), "only real engine controllers are unlit in a pattern");
    }

    @Test void anAssemblyCheckIgnoresAControllersLitFlag() {
        assertTrue(EngineControllerBlock.sameCell(UNFORMED, LIT_CONTROLLER, IS_CONTROLLER), "placed lit, gone out while the engine was placed");
        assertTrue(EngineControllerBlock.sameCell(LIT_CONTROLLER, UNFORMED, IS_CONTROLLER), "placed unlit, lit since");
        BlockState turned = UNFORMED.setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.EAST);
        assertFalse(EngineControllerBlock.sameCell(turned, LIT_CONTROLLER, IS_CONTROLLER), "any other property still counts");
        BlockState smoker = Blocks.SMOKER.defaultBlockState(), litSmoker = smoker.setValue(EngineControllerBlock.LIT, true);
        assertFalse(EngineControllerBlock.sameCell(smoker, litSmoker, IS_CONTROLLER), "another block's lit flag still counts");
        assertFalse(EngineControllerBlock.sameCell(smoker, UNFORMED, IS_CONTROLLER), "another block never stands for a controller");
        assertTrue(EngineControllerBlock.sameCell(smoker, smoker, IS_CONTROLLER));
    }

    /** A rail turns toward the rails beside it when it is placed and when they are, so while a dock lays a bend it may lie straight. */
    @Test void anAssemblyCheckTakesARailWhicheverWayItLies() {
        BlockState straight = Blocks.RAIL.defaultBlockState(), bend = straight.setValue(RailBlock.SHAPE, RailShape.NORTH_EAST);
        assertTrue(EngineControllerBlock.sameCell(straight, bend));
        assertTrue(EngineControllerBlock.sameCell(bend, straight));
        assertFalse(EngineControllerBlock.sameCell(Blocks.POWERED_RAIL.defaultBlockState(), bend), "another kind of rail");
        assertFalse(EngineControllerBlock.sameCell(Blocks.AIR.defaultBlockState(), bend), "gone");
        assertFalse(EngineControllerBlock.sameCell(bend, Blocks.STONE.defaultBlockState()), "a rail in place of a wall");
    }
}
