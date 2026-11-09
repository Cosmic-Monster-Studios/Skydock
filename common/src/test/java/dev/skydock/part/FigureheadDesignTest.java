package dev.skydock.part;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FigureheadDesignTest {
    @Test void aUseCyclesTheThreeDesigns() {
        assertEquals(FigureheadDesign.DRAGON, FigureheadDesign.EAGLE.next()); assertEquals(FigureheadDesign.AUTOMATON, FigureheadDesign.DRAGON.next());
        assertEquals(FigureheadDesign.EAGLE, FigureheadDesign.AUTOMATON.next());
    }
    @Test void designsNameTheirBlockStates() {
        assertEquals(List.of("eagle", "dragon", "automaton"), Arrays.stream(FigureheadDesign.values()).map(FigureheadDesign::getSerializedName).toList());
    }
}
