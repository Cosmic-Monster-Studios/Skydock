package dev.skydock.data;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.List;
import java.util.Set;

/** The rudder fin and stabiliser ship every resource a block needs, and their moving pieces ship only a model and a name. */
class HandlingPartFilesTest {
    private static final List<String> PIECES = List.of("rudder_fin_vane", "stabiliser_gyro");

    @Test void eachPartShipsItsResources() throws IOException {
        Set<String> facings = Set.of("facing=north", "facing=east", "facing=south", "facing=west");
        PartFiles.assertPart("rudder_fin", facings, "axe", "rudders", 15, 2);
        PartFiles.assertPart("stabiliser", facings, "pickaxe", "stabilisers", 40, 1);
    }

    @Test void piecesHaveAModelAndNameButNoLootOrRecipe() throws IOException {
        for (String id : PIECES) PartFiles.assertPiece(id);
    }

    @Test void modelsUseTheV2Palette() throws IOException {
        for (String id : List.of("rudder_fin", "rudder_fin_vane", "stabiliser", "stabiliser_gyro")) PartFiles.assertV2Palette(id);
    }
}
