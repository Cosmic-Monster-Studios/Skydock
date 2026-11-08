package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** A formed engine's crank speed, coasting, chuffs, slider-crank gear, facing, reach and glow, free of any level. */
class EngineMotionTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void idlesSlowlyAndRunsWithOutput() {
        assertEquals(.3, EngineMotion.targetRevs(true, false, 0, false), 1e-9);
        assertEquals(2.0, EngineMotion.targetRevs(true, true, 1, false), 1e-9);
        assertEquals(2.4, EngineMotion.targetRevs(true, true, 1, true), 1e-9);
        assertEquals(-1.15, EngineMotion.targetRevs(true, true, -.5, false), 1e-9);
        assertEquals(0, EngineMotion.targetRevs(false, true, 1, false), 1e-9);
    }
    @Test void aFullEngineCoastsToRestInTwoSeconds() {
        double revs = 2.0;
        for (int i = 0; i < 40; i++) {
            revs = EngineMotion.approach(revs, 0, 1 / 20.0);
            assertTrue(revs >= 0, "never turns backwards while coasting, step " + i);
        }
        assertEquals(0, revs, 1e-12);
        assertEquals(.06, EngineMotion.approach(0, 2, 1 / 20.0), 1e-12, "spinning up is limited to 1.2 rev/s per second too");
    }
    @Test void crossingsCountChuffs() {
        assertEquals(1, EngineMotion.crossings(.9, 1.1, 4));
        assertEquals(4, EngineMotion.crossings(0, 1, 4));
        assertEquals(1, EngineMotion.crossings(1.1, .9, 4), "a reversed engine chuffs too");
        assertEquals(0, EngineMotion.crossings(.3, .45, 4));
        assertEquals(0, EngineMotion.crossings(.3, .9, 0), "a turbine never chuffs");
    }
    @Test void piecesTurnLikeTheBodyBlockstates() {
        for (Direction f : Direction.Plane.HORIZONTAL) {
            Vector3f south = EngineMotion.facingTurn(f).transform(new Vector3f(0, 0, 1));
            assertEquals(f.getStepX(), south.x, 1e-6, f + " x"); assertEquals(f.getStepZ(), south.z, 1e-6, f + " z");
            PoseStack poses = new PoseStack(); ShipPartRenderers.faceNorthFrame(poses, f.getOpposite());
            for (Vector3f v : List.of(new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), new Vector3f(.3f, .7f, -.4f))) {
                Vector3f a = EngineMotion.facingTurn(f).transform(new Vector3f(v)), b = poses.last().pose().transformDirection(new Vector3f(v));
                assertEquals(b.x, a.x, 1e-6, f + " " + v); assertEquals(b.y, a.y, 1e-6, f + " " + v); assertEquals(b.z, a.z, 1e-6, f + " " + v);
            }
        }
    }
    /** The rulings' slider-crank: each conrod's big end rides its crank pin, and each crosshead sits a rod's length above the big end. */
    @Test void theCrankPinAndTheBigEndStayTogetherThroughATurn() {
        for (String id : List.of("steam_engine_small", "steam_engine_medium")) {
            EngineMotion.Rig rig = EngineMotion.rig(id);
            EngineMotion.Piece crank = rig.piece("crank");
            int checked = 0;
            for (EngineMotion.Piece conrod : rig.pieces()) {
                if (!conrod.kind().equals("conrod")) continue;
                checked++;
                EngineMotion.Piece piston = rig.piece(conrod.id().replace("conrod", "piston"));
                double ph = Math.toRadians(conrod.phase());
                // As authored: the crank pin at the conrod's phase on the crank circle, the big end a rod's length below the small-end pivot.
                Vector3f pin = new Vector3f(conrod.pivot().x, crank.pivot().y + (float) (conrod.crankThrow() * Math.cos(ph)), crank.pivot().z + (float) (conrod.crankThrow() * Math.sin(ph)));
                Vector3f bigEnd = new Vector3f(conrod.pivot().x, conrod.pivot().y - (float) conrod.rod(), conrod.pivot().z);
                Vector3f crosshead = new Vector3f(conrod.pivot());
                for (int deg = 0; deg < 360; deg += 5) {
                    double turns = deg / 360.0;
                    Vector3f p = moved(crank, rig, turns, pin), b = moved(conrod, rig, turns, bigEnd), x = moved(piston, rig, turns, crosshead), s = moved(conrod, rig, turns, crosshead);
                    assertTrue(p.distance(b) < .1, id + " " + conrod.id() + " at " + deg + ": pin " + p + " big end " + b);
                    assertTrue(x.distance(s) < .1, id + " " + conrod.id() + " at " + deg + ": crosshead " + x + " small end " + s);
                }
            }
            assertTrue(checked >= 2, id + " has its conrods");
        }
        assertEquals(3, EngineMotion.slider(0, 3, 7.5), 1e-9, "at the top the crosshead stands a throw above mid-stroke");
        assertEquals(Math.sqrt(7.5 * 7.5 - 9) - 7.5, EngineMotion.slider(90, 3, 7.5), 1e-9);
        assertEquals(Math.toDegrees(Math.asin(3 / 7.5)), EngineMotion.conrodAngle(90, 3, 7.5), 1e-9);
        assertEquals(1.2, EngineMotion.slide(0, 90, 1.2), 1e-9, "a valve slides throw x sin(turn + phase)");
    }
    @Test void reachIsTheLargestExtentFromTheController() {
        int[] expected = {3, 5, 4, 5, 7};
        for (int i = 0; i < expected.length; i++) {
            EngineDesign d = EngineDesign.ALL.get(i);
            assertEquals(expected[i], EngineMotion.reach(EngineShape.of(d)), d.id());
        }
    }
    @Test void theGlowIsOffWhenDryDimAtStopAndFullAtFull() {
        assertEquals(0, EngineMotion.brightness(false, true, 1), 1e-9);
        assertEquals(.4, EngineMotion.brightness(true, false, 0), 1e-9);
        assertEquals(.4, EngineMotion.brightness(true, true, 0), 1e-9);
        assertEquals(1, EngineMotion.brightness(true, true, 1), 1e-9);
        assertEquals(1, EngineMotion.brightness(true, true, -1.2), 1e-9);
        for (double t = 0; t < 40; t += .37) {
            double n = EngineMotion.noise(t, 7);
            assertTrue(n >= 0 && n <= 1, "noise stays in 0..1 at " + t);
            assertEquals(n, EngineMotion.noise(t, 7), 0, "noise is a function of time");
        }
        assertEquals(EngineMotion.noise(3, 7), EngineMotion.noise(3.0001, 7), .01, "noise is smooth");
    }
    @Test void everyEngineHasItsRigAndEmitters() {
        for (EngineDesign d : EngineDesign.ALL) {
            EngineMotion.Rig rig = EngineMotion.rig(d.id());
            assertFalse(rig.emitters().isEmpty(), d.id());
            assertNotNull(rig.glow(), d.id());
            for (EngineMotion.Piece p : rig.pieces()) {
                assertTrue(List.of("spin", "piston", "conrod", "slide", "scroll").contains(p.kind()), d.id() + " " + p.id());
                if (p.crank() != null) assertNotNull(rig.piece(p.crank()), d.id() + " " + p.id() + " names a crank it has");
            }
        }
        assertEquals(4, EngineMotion.rig("steam_engine_small").chuffs());
        assertEquals(0, EngineMotion.rig("turbine_engine_large").chuffs());
    }

    @Test void everyRigPieceHasItsPieceBlock() {
        for (EngineDesign d : EngineDesign.ALL) {
            EngineMotion.Rig rig = EngineMotion.rig(d.id());
            for (EngineMotion.Piece p : rig.pieces()) {
                if (p.body()) assertTrue(dev.skydock.engine.EnginePieces.has(d.id(), p.id()), d.id() + "_" + p.id());
                if (p.glow()) assertTrue(dev.skydock.engine.EnginePieces.has(d.id(), p.id() + "_glow"), d.id() + "_" + p.id() + "_glow");
            }
            if (rig.glow() != null) assertTrue(dev.skydock.engine.EnginePieces.has(d.id(), "glow"), d.id() + "_glow");
        }
        assertFalse(dev.skydock.engine.EnginePieces.has("steam_engine_small", "no_such_piece"));
    }
    @Test void theNearestCuesOfATickPlayOnTheNext() {
        NearestCues<String> cues = new NearestCues<>(2);
        java.util.List<String> played = new java.util.ArrayList<>();
        cues.offer(10, "far chuff", 40, played::add);
        cues.offer(10, "near spool", 3, played::add);
        cues.offer(10, "mid chuff", 20, played::add);
        cues.offer(10, "farthest", 45, played::add);
        assertTrue(played.isEmpty(), "nothing plays within the tick it was offered");
        cues.roll(11, played::add);
        assertEquals(List.of("near spool", "mid chuff"), played, "the two nearest, nearest first");
        played.clear();
        cues.offer(11, "late", 1, played::add);
        cues.roll(13, played::add);
        assertTrue(played.isEmpty(), "cues from a tick that is not the one just before are dropped, never played late");
    }

    private static Vector3f moved(EngineMotion.Piece piece, EngineMotion.Rig rig, double turns, Vector3f at) {
        PoseStack poses = new PoseStack();
        EngineMotion.move(poses, piece, rig, turns);
        return poses.last().pose().transformPosition(new Vector3f(at));
    }
}
