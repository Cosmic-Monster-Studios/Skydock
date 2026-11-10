package dev.skydock.race;

import dev.skydock.race.GhostTrack.Sample;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class GhostTrackTest {
    @Test void samplesRoundTripToASixteenthOfABlock() {
        Random r = new Random(13); List<Sample> in = new ArrayList<>();
        for (int i = 0; i < 500; i++) in.add(new Sample(r.nextDouble(-2048, 2048), r.nextDouble(-300, 300), r.nextDouble(-2048, 2048), r.nextDouble(0, 360)));
        List<Sample> out = GhostTrack.unpack(GhostTrack.pack(in));
        for (int i = 0; i < in.size(); i++) {
            assertEquals(in.get(i).x(), out.get(i).x(), 1 / 32.0); assertEquals(in.get(i).y(), out.get(i).y(), 1 / 32.0); assertEquals(in.get(i).z(), out.get(i).z(), 1 / 32.0);
            assertEquals(0, Mth.wrapDegrees(in.get(i).yaw() - out.get(i).yaw()), 360 / 1024.0 + 1e-9);
        }
    }
    @Test void twoIntsPerSampleAndTenMinutesAtMost() {
        List<Sample> long_ = Collections.nCopies(1300, new Sample(1, 2, 3, 4));
        assertEquals(2400, GhostTrack.pack(long_).length); assertEquals(1200, GhostTrack.unpack(GhostTrack.pack(long_)).size());
    }
    @Test void farSamplesClampInsteadOfWrapping() {
        Sample far = GhostTrack.unpack(GhostTrack.pack(List.of(new Sample(40_000, 2_000, -40_000, 0)))).getFirst();
        assertEquals((524_288 - 1) / 16.0, far.x(), 1e-9); assertEquals((16_384 - 1) / 16.0, far.y(), 1e-9); assertEquals(-32_768, far.z(), 1e-9);
    }
    @Test void playbackPassesThroughEverySampleAndRunsStraightBetweenStraightOnes() {
        List<Sample> line = List.of(new Sample(0, 0, 0, 0), new Sample(5, 0, 0, 0), new Sample(10, 0, 0, 0), new Sample(15, 0, 0, 0));
        assertEquals(5, GhostTrack.at(line, .5).x(), 1e-9); assertEquals(7.5, GhostTrack.at(line, .75).x(), 1e-9);
        assertEquals(0, GhostTrack.at(line, -1).x(), 1e-9); assertEquals(15, GhostTrack.at(line, 99).x(), 1e-9); assertEquals(1.5, GhostTrack.duration(line), 1e-9);
    }
    @Test void yawTurnsTheShortWayRound() {
        double yaw = GhostTrack.at(List.of(new Sample(0, 0, 0, 350), new Sample(0, 0, 0, 10)), .25).yaw();
        assertEquals(0, Mth.wrapDegrees(yaw), 1e-6);
    }
}
