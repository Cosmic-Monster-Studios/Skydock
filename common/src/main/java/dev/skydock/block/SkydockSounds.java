package dev.skydock.block;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import dev.skydock.Skydock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;

import java.util.Optional;

/** Every sound event Skydock adds; each needs an entry and a subtitle in sounds.json and en_us.json. */
public final class SkydockSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Skydock.ID, Registries.SOUND_EVENT);
    private SkydockSounds() {}
    private static RegistrySupplier<SoundEvent> sound(String id) {
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(Skydock.id(id)));
    }

    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_CHUFF = sound("engine.steam.chuff");
    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_ROD_CLANK = sound("engine.steam.rod_clank");
    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_FIRE = sound("engine.steam.fire");
    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_GOVERNOR = sound("engine.steam.governor");
    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_WHISTLE = sound("engine.steam.whistle");
    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_WHISTLE_DEEP = sound("engine.steam.whistle_deep");
    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_SAFETY_VALVE = sound("engine.steam.safety_valve");
    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_COAL_SHOVEL = sound("engine.steam.coal_shovel");
    public static final RegistrySupplier<SoundEvent> ENGINE_STEAM_FURNACE_DOOR = sound("engine.steam.furnace_door");
    public static final RegistrySupplier<SoundEvent> ENGINE_TURBINE_RUN_MEDIUM = sound("engine.turbine.run_medium");
    public static final RegistrySupplier<SoundEvent> ENGINE_TURBINE_RUN_LARGE = sound("engine.turbine.run_large");
    public static final RegistrySupplier<SoundEvent> ENGINE_TURBINE_LP_WHINE = sound("engine.turbine.lp_whine");
    public static final RegistrySupplier<SoundEvent> ENGINE_TURBINE_OIL_BURNER = sound("engine.turbine.oil_burner");
    public static final RegistrySupplier<SoundEvent> ENGINE_TURBINE_SPOOL_UP = sound("engine.turbine.spool_up");
    public static final RegistrySupplier<SoundEvent> ENGINE_TURBINE_SPOOL_DOWN = sound("engine.turbine.spool_down");
    public static final RegistrySupplier<SoundEvent> ENGINE_TURBINE_VALVE_WHEEL = sound("engine.turbine.valve_wheel");
    public static final RegistrySupplier<SoundEvent> ENGINE_TURBINE_REFUEL = sound("engine.turbine.refuel");
    public static final RegistrySupplier<SoundEvent> ENGINE_AETHER_HUM = sound("engine.aether.hum");
    public static final RegistrySupplier<SoundEvent> ENGINE_AETHER_CHIME = sound("engine.aether.chime");
    public static final RegistrySupplier<SoundEvent> ENGINE_AETHER_BREECH_LOCK = sound("engine.aether.breech_lock");
    public static final RegistrySupplier<SoundEvent> ENGINE_AETHER_CARTRIDGE = sound("engine.aether.cartridge");
    public static final RegistrySupplier<SoundEvent> ENGINE_AETHER_CHARGE_UP = sound("engine.aether.charge_up");
    public static final RegistrySupplier<SoundEvent> ENGINE_AETHER_DISCHARGE = sound("engine.aether.discharge");
    public static final RegistrySupplier<SoundEvent> ENGINE_FORMED = sound("engine.formed");
    public static final RegistrySupplier<SoundEvent> ENGINE_OUT_OF_FUEL = sound("engine.out_of_fuel");
    public static final RegistrySupplier<SoundEvent> ENGINE_DUCT_LEAK = sound("engine.duct_leak");
    public static final RegistrySupplier<SoundEvent> ENGINE_TELEGRAPH_BELL = sound("engine.telegraph_bell");
    public static final RegistrySupplier<SoundEvent> WIND_LOOP = sound("wind_loop");
    public static final RegistrySupplier<SoundEvent> ENVELOPE_POP = sound("envelope_pop");
    public static final RegistrySupplier<SoundEvent> SKID_TOUCHDOWN = sound("skid_touchdown");
    public static final RegistrySupplier<SoundEvent> RAMP_CHIME = sound("ramp_chime");
    public static final RegistrySupplier<SoundEvent> COLLISION_CHIME = sound("collision_chime");
    public static final RegistrySupplier<SoundEvent> SHIPS_BELL = sound("ships_bell");
    public static final RegistrySupplier<SoundEvent> ARMOUR_DENT = sound("armour_dent");
    public static final RegistrySupplier<SoundEvent> SHOT_IMPACT = sound("shot_impact");
    public static final RegistrySupplier<SoundEvent> CANNON_FIRE = sound("cannon_fire");
    public static final RegistrySupplier<SoundEvent> RACE_GATE = sound("race_gate");
    public static final RegistrySupplier<SoundEvent> RACE_LAP = sound("race_lap");
    public static final RegistrySupplier<SoundEvent> RACE_FINISH = sound("race_finish");
    public static final RegistrySupplier<SoundEvent> PIRATE_KLAXON = sound("pirate_klaxon");
    public static final RegistrySupplier<SoundEvent> HARBOUR_PUMP = sound("harbour_pump");
    public static final RegistrySupplier<SoundEvent> HARBOUR_REPAIR = sound("harbour_repair");

    public static void init() { SOUNDS.register(); }

    /** The event registered as {@code skydock:<id>}, for callers that choose layers by id. */
    public static Optional<SoundEvent> byId(String id) {
        return BuiltInRegistries.SOUND_EVENT.getOptional(Skydock.id(id));
    }
}
