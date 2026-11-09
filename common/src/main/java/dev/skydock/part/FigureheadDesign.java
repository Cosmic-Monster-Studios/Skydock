package dev.skydock.part;

import net.minecraft.util.StringRepresentable;

/** The three figures a figurehead can carry; a use changes to the next. */
public enum FigureheadDesign implements StringRepresentable {
    EAGLE("eagle"), DRAGON("dragon"), AUTOMATON("automaton");

    private final String name;

    FigureheadDesign(String name) { this.name = name; }
    @Override public String getSerializedName() { return name; }
    public FigureheadDesign next() { return values()[(ordinal() + 1) % values().length]; }
}
