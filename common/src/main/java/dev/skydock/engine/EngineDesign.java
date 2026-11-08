package dev.skydock.engine;

import dev.skydock.block.EngineKind;
import dev.skydock.block.Era;

import java.util.List;
import java.util.Optional;

/**
 * One of the five multiblock engines. {@code width}, {@code height} and {@code length} are the formed engine's extent in
 * blocks along x, y and z of the frame where the controller faces south; {@code cells} is the slicer's count of formed cells.
 * {@code formed} is the controller's {@code FORMED} value for this design.
 */
public record EngineDesign(String id, EngineKind kind, Era era, int formed, int width, int height, int length, int cells,
                           double thrust, double maxSpeed, double fuelEfficiency, double mass) {
    public static final List<EngineDesign> ALL = List.of(
            new EngineDesign("steam_engine_small", EngineKind.STEAM_SMALL, Era.STEAM, 1, 4, 4, 3, 47, 2.0, .48, 1.10, 2400),
            new EngineDesign("steam_engine_medium", EngineKind.STEAM_MEDIUM, Era.STEAM, 2, 7, 6, 4, 112, 3.5, .50, 1.20, 6000),
            new EngineDesign("turbine_engine_medium", EngineKind.OIL_TURBINE, Era.TURBINE, 1, 7, 5, 4, 112, 4.5, .552, 1.35, 5000),
            new EngineDesign("turbine_engine_large", EngineKind.OIL_TURBINE, Era.TURBINE, 2, 11, 6, 5, 241, 7.0, .58, 1.45, 11000),
            new EngineDesign("aether_engine_large", EngineKind.AETHER_DRIVE, Era.AETHER, 1, 9, 8, 7, 274, 11.0, .624, 1.60, 14000));

    public static Optional<EngineDesign> byId(String id) {
        return ALL.stream().filter(d -> d.id.equals(id)).findFirst();
    }

    /** The era's designs, smaller first. */
    public static List<EngineDesign> of(Era era) {
        return ALL.stream().filter(d -> d.era == era).toList();
    }

    /** The design a controller of this era forms at this {@code FORMED} value; null while unformed or for a value with no design. */
    public static EngineDesign forController(Era era, int formed) {
        if (formed == 0) return null;
        return ALL.stream().filter(d -> d.era == era && d.formed == formed).findFirst().orElse(null);
    }
}
