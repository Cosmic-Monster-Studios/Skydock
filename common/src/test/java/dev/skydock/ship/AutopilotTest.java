package dev.skydock.ship;

import dev.skydock.chart.RouteController;
import dev.skydock.data.DockTier;
import dev.skydock.network.ShipState;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class AutopilotTest {
    private static HolderLookup.Provider registries;

    @BeforeAll static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.BLOCK.asLookup()));
    }

    private record Stub(Autopilot.Mode mode) implements Autopilot.Controller {
        @Override public void tick(MinecraftServer s, ServerLevel l, Ship ship) {}
    }

    /** A SCOUT plank deck with dock, yard and pose set. */
    private static Ship hull() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.dock = BlockPos.ZERO; ship.yard = new BlockPos(256, 64, 0);
        ship.pose = new ShipPose(10, 80, -4, 30); ship.previousPose = ship.pose;
        for (int x = 0; x < 12; x++) for (int z = 0; z < 20; z++) ship.blocks.put(new BlockPos(x, 0, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
        return ship;
    }

    @Test void eachModeAnswersEachInput() {
        for (Autopilot.Input input : Autopilot.Input.values()) {
            assertEquals(Autopilot.Response.END, Autopilot.respond(Autopilot.Mode.GLIDE, input), "every pilot input ends a glide: " + input);
            assertEquals(Autopilot.Response.IGNORE, Autopilot.respond(Autopilot.Mode.NPC, input), "NPC mode answers to nobody: " + input);
        }
        assertEquals(Autopilot.Response.END, Autopilot.respond(Autopilot.Mode.ROUTE, Autopilot.Input.STEER));
        assertEquals(Autopilot.Response.END, Autopilot.respond(Autopilot.Mode.ROUTE, Autopilot.Input.THRUST));
        assertEquals(Autopilot.Response.MOVE_ALTITUDE, Autopilot.respond(Autopilot.Mode.ROUTE, Autopilot.Input.CLIMB));
        assertEquals(Autopilot.Response.SET_SPEED, Autopilot.respond(Autopilot.Mode.ROUTE, Autopilot.Input.TELEGRAPH));
        assertEquals(Autopilot.Response.IGNORE, Autopilot.respond(Autopilot.Mode.ROUTE, Autopilot.Input.SLIDE));
        assertEquals(Autopilot.Response.END, Autopilot.respond(Autopilot.Mode.ROUTE, Autopilot.Input.GLIDE_KEY));
        assertEquals(Autopilot.Response.END, Autopilot.respond(Autopilot.Mode.ROUTE, Autopilot.Input.TOGGLE));
    }
    @Test void onlyNonZeroInputsCount() {
        assertEquals(List.of(), Autopilot.inputs(0, 0, 0), "the pilot's client sends zeros every 2 ticks");
        assertEquals(List.of(), Autopilot.inputs(.0005f, -.0005f, 0));
        assertEquals(List.of(Autopilot.Input.STEER), Autopilot.inputs(0, -1, 0));
        assertEquals(List.of(Autopilot.Input.THRUST, Autopilot.Input.CLIMB), Autopilot.inputs(1, 0, -.5f));
    }
    // eachModeAnswersEachInput already pins that NPC mode ignores every input
    @Test void aCollisionPausesNpcModeThenResumesOnce() {
        assertEquals(20, Autopilot.NPC_PAUSE);
        assertFalse(Autopilot.resumeDue(500, 0), "no pause pending");
        assertFalse(Autopilot.resumeDue(119, 120)); assertTrue(Autopilot.resumeDue(120, 120));
    }
    @Test void lapseRulesSpareNpc() {
        assertTrue(Autopilot.lapses(Autopilot.Mode.GLIDE)); assertTrue(Autopilot.lapses(Autopilot.Mode.ROUTE));
        assertFalse(Autopilot.lapses(Autopilot.Mode.NPC)); assertFalse(Autopilot.lapses(Autopilot.Mode.OFF));
        Ship pirate = new Ship(); Autopilot.attach(pirate, new Stub(Autopilot.Mode.NPC));
        Autopilot.lapse(null, pirate);
        assertEquals(3, pirate.autopilotMode, "an NPC autopilot survives every lapse");
    }
    @Test void anAttachedGlideRidesTheDriveByte() {
        Ship ship = new Ship(); ship.pose = new ShipPose(0, 64, 0, 0); ship.previousPose = ship.pose; ship.cruise = true; ship.autopilotPausedUntil = 99;
        Autopilot.attach(ship, new Stub(Autopilot.Mode.GLIDE));
        assertEquals(1, ship.autopilotMode); assertFalse(ship.cruise); assertEquals(0, ship.autopilotPausedUntil);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ShipState.CODEC.encode(buf, ShipState.of(ship, 7));
        Ship client = new Ship(); ShipState.CODEC.decode(buf).apply(client);
        assertEquals(1, client.autopilotMode);
    }
    @Test void anAutopilotIsNeverSaved() {
        Ship ship = hull();
        Autopilot.attach(ship, new Stub(Autopilot.Mode.GLIDE));
        Ship loaded = Ship.loadPersisted(ship.save(registries, true), registries);
        assertNull(loaded.autopilot); assertEquals(0, loaded.autopilotMode); assertFalse(loaded.cruise);
    }
    @Test void endingARouteForgetsItsTable() {
        Ship s = new Ship(); s.autopilot = new RouteController(new BlockPos(1, 2, 3)); s.autopilotMode = Autopilot.Mode.ROUTE.ordinal();
        s.routeTable = new BlockPos(1, 2, 3); s.routeLeg = 4;
        Autopilot.drop(s);
        assertNull(s.autopilot); assertEquals(0, s.autopilotMode); assertNull(s.routeTable); assertEquals(0, s.routeLeg);
    }
    @Test void endingAGlideLeavesAnyRouteFieldsAlone() {
        Ship s = new Ship(); s.autopilot = new Stub(Autopilot.Mode.GLIDE); s.autopilotMode = Autopilot.Mode.GLIDE.ordinal();
        s.routeTable = new BlockPos(1, 2, 3); s.routeLeg = 4;
        Autopilot.end(null, s, null);
        assertNull(s.autopilot); assertEquals(0, s.autopilotMode); assertEquals(new BlockPos(1, 2, 3), s.routeTable); assertEquals(4, s.routeLeg);
    }
    @Test void anAutopilotReplacingARouteForgetsItsTable() {
        Ship s = new Ship(); s.autopilot = new RouteController(new BlockPos(1, 2, 3)); s.autopilotMode = Autopilot.Mode.ROUTE.ordinal();
        s.routeTable = new BlockPos(1, 2, 3); s.routeLeg = 4;
        Autopilot.attach(s, new Stub(Autopilot.Mode.GLIDE));
        assertEquals(Autopilot.Mode.GLIDE.ordinal(), s.autopilotMode); assertNull(s.routeTable); assertEquals(0, s.routeLeg);
    }
}
