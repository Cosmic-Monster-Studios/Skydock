package dev.skydock.engine;

import dev.skydock.block.Era;
import dev.skydock.engine.EngineShape.Role;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An empty-hand use on a controller drives the client's build guide as deviation 14 says, and a broken body cell drops its role's part. */
class ControllerUseTest {
    private static final BlockPos AT = new BlockPos(3, 70, -9);
    /** The hook as it stood, read after bootstrapping: reading it initialises the block class, which needs the registries. */
    private static BiConsumer<BlockPos, Boolean> none;
    private final List<String> calls = new ArrayList<>();

    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        none = EngineControllerBlock.clientGhost;
    }

    private void record() {
        EngineControllerBlock.clientGhost = (pos, sneaking) -> calls.add(pos.toShortString() + " " + sneaking);
    }

    @AfterEach void restore() { EngineControllerBlock.clientGhost = none; }

    @Test void aUseOnAnUnformedControllerTogglesTheGhost() {
        record();
        assertEquals(InteractionResult.SUCCESS, EngineControllerBlock.useResult(AT, false, false, true));
        assertEquals(List.of(AT.toShortString() + " false"), calls);
    }

    @Test void aSneakUseOnAnUnformedControllerCyclesTheGhost() {
        record();
        assertEquals(InteractionResult.SUCCESS, EngineControllerBlock.useResult(AT, false, true, true));
        assertEquals(List.of(AT.toShortString() + " true"), calls);
    }

    @Test void aFormedControllerShowsNoGhost() {
        record();
        assertEquals(InteractionResult.SUCCESS, EngineControllerBlock.useResult(AT, true, false, true));
        assertEquals(InteractionResult.SUCCESS, EngineControllerBlock.useResult(AT, true, true, true));
        assertTrue(calls.isEmpty(), calls.toString());
    }

    @Test void theServerNeverCallsTheGhost() {
        record();
        for (boolean formed : new boolean[]{false, true}) for (boolean sneaking : new boolean[]{false, true}) {
            InteractionResult result = EngineControllerBlock.useResult(AT, formed, sneaking, false);
            assertTrue(result.consumesAction(), formed + " " + sneaking);
            assertNotEquals(InteractionResult.SUCCESS, result, "only the client swings");
        }
        assertTrue(calls.isEmpty(), calls.toString());
    }

    private static final Map<Era, Map<Role, String>> PARTS = Map.of(
            Era.STEAM, Map.of(Role.CASING, "skydock:boiler_plating", Role.WORKING, "skydock:steam_cylinder", Role.OUTLET, "skydock:steam_outlet"),
            Era.TURBINE, Map.of(Role.CASING, "skydock:turbine_casing", Role.WORKING, "skydock:turbine_rotor_housing", Role.OUTLET, "skydock:exhaust_outlet"),
            Era.AETHER, Map.of(Role.CASING, "skydock:aether_frame", Role.WORKING, "skydock:aether_resonator", Role.OUTLET, "skydock:aether_outlet"));

    @Test void theBrokenCellDropsItsRolesPart() {
        for (EngineDesign design : EngineDesign.ALL) {
            EngineShape shape = EngineShape.of(design);
            for (Role role : List.of(Role.CASING, Role.WORKING, Role.OUTLET)) {
                EngineShape.Cell cell = shape.cells().stream().filter(c -> c.role() == role).findFirst().orElseThrow();
                assertEquals(PARTS.get(design.era()).get(role), EngineBodyBlock.drop(design, cell.index()), design.id() + " " + role);
                EngineShape.Cell last = shape.cells().stream().filter(c -> c.role() == role).reduce((a, b) -> b).orElseThrow();
                assertEquals(PARTS.get(design.era()).get(role), EngineBodyBlock.drop(design, last.index()), design.id() + " " + role);
            }
        }
    }
    @Test void theServerOpensTheScreenUnlessASneakUseCyclesTheGhost() {
        assertTrue(EngineControllerBlock.opensMenu(false, false), "an unformed controller opens and shows the ghost");
        assertFalse(EngineControllerBlock.opensMenu(false, true), "a sneak-use on an unformed controller only cycles the ghost");
        assertTrue(EngineControllerBlock.opensMenu(true, false));
        assertTrue(EngineControllerBlock.opensMenu(true, true), "a formed controller opens whether sneaking or not");
    }
}
