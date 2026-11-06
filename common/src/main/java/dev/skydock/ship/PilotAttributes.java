package dev.skydock.ship;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import dev.skydock.Skydock;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import java.util.List;

/**
 * Player attributes that tune the ship a player pilots, so skill and gear mods can grant pilot bonuses. Each defaults to 1 and is
 * capped to {@link #MIN}..{@link #MAX}, so a stacked bonus cannot break the physics. The loader adds them to players.
 */
public final class PilotAttributes {
    public static final double MIN = .1, MAX = 4;
    private static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Skydock.ID, Registries.ATTRIBUTE);
    /** Multiplies the powered speed limit and the thrust. */
    public static final RegistrySupplier<Attribute> SHIP_SPEED = register("ship_speed");
    /** Multiplies the turn rate. */
    public static final RegistrySupplier<Attribute> SHIP_TURN_RATE = register("ship_turn_rate");
    /** Divides the fuel burned: 1.25 burns 20% less. */
    public static final RegistrySupplier<Attribute> SHIP_FUEL_EFFICIENCY = register("ship_fuel_efficiency");
    private PilotAttributes() {}
    private static RegistrySupplier<Attribute> register(String name) {
        return ATTRIBUTES.register(name, () -> new RangedAttribute("attribute.name.skydock." + name, 1, MIN, MAX).setSyncable(true));
    }
    public static void init() { ATTRIBUTES.register(); }
    public static List<Holder<Attribute>> all() { return List.of(holder(SHIP_SPEED), holder(SHIP_TURN_RATE), holder(SHIP_FUEL_EFFICIENCY)); }
    static Holder<Attribute> holder(RegistrySupplier<Attribute> attribute) { return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute.get()); }

    /** A pilot's multipliers; {@link #NONE} flies exactly as an unbonused ship. */
    public record Bonus(double speed, double turnRate, double fuelEfficiency) {
        public static final Bonus NONE = new Bonus(1, 1, 1);
        public Bonus {
            speed = cap(speed); turnRate = cap(turnRate); fuelEfficiency = cap(fuelEfficiency);
        }
        private static double cap(double value) { return Double.isNaN(value) ? 1 : Math.clamp(value, MIN, MAX); }
        /** The bonus of the ship's pilot, read on the server; {@link #NONE} with no pilot or an offline one. */
        public static Bonus of(MinecraftServer server, Ship ship) {
            ServerPlayer pilot = ship.pilot == null ? null : server.getPlayerList().getPlayer(ship.pilot);
            return pilot == null ? NONE : PilotAttributes.of(pilot);
        }
    }

    public static Bonus of(ServerPlayer player) {
        return new Bonus(value(player, SHIP_SPEED), value(player, SHIP_TURN_RATE), value(player, SHIP_FUEL_EFFICIENCY));
    }
    private static double value(ServerPlayer player, RegistrySupplier<Attribute> attribute) {
        AttributeInstance instance = player.getAttribute(holder(attribute));
        return instance == null ? 1 : instance.getValue();
    }
}
