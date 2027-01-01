package dev.skydock.block;

import dev.architectury.registry.registries.*;
import dev.architectury.registry.menu.MenuRegistry;
import dev.architectury.registry.CreativeTabRegistry;
import dev.skydock.Skydock;
import dev.skydock.chart.ChartTableBlock;
import dev.skydock.chart.ChartTableBlockEntity;
import dev.skydock.data.DockTier;
import dev.skydock.engine.AetherClusterBlock;
import dev.skydock.engine.AetherOutcropFeature;
import dev.skydock.engine.BuddingAetherBlock;
import dev.skydock.engine.CrystalRackBlock;
import dev.skydock.engine.CrystalRackBlockEntity;
import dev.skydock.engine.CrystalRackMenu;
import dev.skydock.engine.DuctBlock;
import dev.skydock.engine.EngineBodyBlock;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EnginePartBlock;
import dev.skydock.engine.EnginePieces;
import dev.skydock.engine.EngineShape;
import dev.skydock.engine.FuelOilCondition;
import dev.skydock.engine.NozzleBlock;
import dev.skydock.engine.OilTankBlock;
import dev.skydock.engine.OilTankBlockEntity;
import dev.skydock.menu.DockMenu;
import dev.skydock.menu.DeviceMenu;
import dev.skydock.menu.EngineMenu;
import dev.skydock.part.BoardingRampBlock;
import dev.skydock.part.BrassConduitBlock;
import dev.skydock.part.CanopyGlass;
import dev.skydock.part.FigureheadBlock;
import dev.skydock.part.FuelBunkerBlock;
import dev.skydock.part.FuelBunkerBlockEntity;
import dev.skydock.part.LandingSkidBlock;
import dev.skydock.part.MooringPostBlock;
import dev.skydock.part.MooringPostBlockEntity;
import dev.skydock.part.NameplateBlock;
import dev.skydock.part.RivetedPlatingBlock;
import dev.skydock.part.RopeLadderBlock;
import dev.skydock.part.RopeNetBlock;
import dev.skydock.part.NameplateBlockEntity;
import dev.skydock.part.FuelBunkerMenu;
import dev.skydock.part.RudderFinBlock;
import dev.skydock.part.RunningLightBlock;
import dev.skydock.part.SearchlightBlock;
import dev.skydock.part.SmokestackBlock;
import dev.skydock.part.SpeedPennantBlock;
import dev.skydock.part.StabiliserBlock;
import dev.skydock.race.Courses;
import dev.skydock.race.GateBlock;
import dev.skydock.race.GateBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import java.util.*;
import java.util.function.Supplier;

public final class SkydockBlocks {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Skydock.ID, Registries.BLOCK);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Skydock.ID, Registries.ITEM);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Skydock.ID, Registries.BLOCK_ENTITY_TYPE);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Skydock.ID, Registries.MENU);
    private static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Skydock.ID, Registries.ENTITY_TYPE);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Skydock.ID, Registries.CREATIVE_MODE_TAB);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES = DeferredRegister.create(Skydock.ID, Registries.FEATURE);
    private static final DeferredRegister<net.minecraft.world.level.storage.loot.predicates.LootItemConditionType> LOOT_CONDITIONS =
            DeferredRegister.create(Skydock.ID, Registries.LOOT_CONDITION_TYPE);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Skydock.ID, Registries.STRUCTURE_TYPE);
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.structure.StructureType<dev.skydock.harbour.HarbourStructure>> SKY_HARBOUR =
            STRUCTURE_TYPES.register("sky_harbour", () -> () -> dev.skydock.harbour.HarbourStructure.CODEC);
    public static final TagKey<Block> NOT_SHIP = TagKey.create(Registries.BLOCK, Skydock.id("not_ship"));
    public static final TagKey<Block> FORBIDDEN = TagKey.create(Registries.BLOCK, Skydock.id("forbidden"));
    public static final TagKey<Block> ENGINES = TagKey.create(Registries.BLOCK, Skydock.id("engines"));
    public static final TagKey<Block> LIFT_CELLS = TagKey.create(Registries.BLOCK, Skydock.id("lift_cells"));
    public static final TagKey<Block> DECORATIONS = TagKey.create(Registries.BLOCK, Skydock.id("decorations"));
    public static final TagKey<Block> RUDDERS = TagKey.create(Registries.BLOCK, Skydock.id("rudders"));
    public static final TagKey<Block> STABILISERS = TagKey.create(Registries.BLOCK, Skydock.id("stabilisers"));
    public static final TagKey<Block> FUEL_BUNKERS = TagKey.create(Registries.BLOCK, Skydock.id("fuel_bunkers"));
    public static final TagKey<Block> ENVELOPES = TagKey.create(Registries.BLOCK, Skydock.id("envelopes"));
    public static final TagKey<Block> SKIDS = TagKey.create(Registries.BLOCK, Skydock.id("skids"));
    /** What may touch the ground when a ship lands: her skids, and rope hanging down beside them. */
    public static final TagKey<Block> LANDING_CONTACTS = TagKey.create(Registries.BLOCK, Skydock.id("landing_contacts"));
    public static final TagKey<Block> CANNONS = TagKey.create(Registries.BLOCK, Skydock.id("cannons"));
    public static final TagKey<Block> ARMOUR = TagKey.create(Registries.BLOCK, Skydock.id("armour"));
    public static final TagKey<Block> OIL_TANKS = TagKey.create(Registries.BLOCK, Skydock.id("oil_tanks"));
    public static final TagKey<Block> CRYSTAL_RACKS = TagKey.create(Registries.BLOCK, Skydock.id("crystal_racks"));
    public static final TagKey<Block> DUCTS = TagKey.create(Registries.BLOCK, Skydock.id("ducts"));
    public static final TagKey<Block> NOZZLES = TagKey.create(Registries.BLOCK, Skydock.id("nozzles"));
    public static final TagKey<Block> ENGINE_PARTS = TagKey.create(Registries.BLOCK, Skydock.id("engine_parts"));
    public static final TagKey<Block> ENGINE_CONTROLLERS = TagKey.create(Registries.BLOCK, Skydock.id("engine_controllers"));
    public static final TagKey<Block> ENGINE_BODIES = TagKey.create(Registries.BLOCK, Skydock.id("engine_bodies"));
    /** Chests, barrels and the like of any mod, whose items the dock and repairs may use. */
    public static final TagKey<Block> STORAGE = TagKey.create(Registries.BLOCK, Skydock.id("storage"));
    /** Storage that works only while the ship is docked. */
    public static final TagKey<Block> DOCKED_STORAGE = TagKey.create(Registries.BLOCK, Skydock.id("docked_storage"));
    /** Rigging that holds a cargo pod caught in it to the hull. */
    public static final TagKey<Block> POD_NETS = TagKey.create(Registries.BLOCK, Skydock.id("pod_nets"));
    /** Crops that grow in place aboard a flying ship. */
    public static final TagKey<Block> SHIP_GARDEN = TagKey.create(Registries.BLOCK, Skydock.id("ship_garden"));
    public static final Map<DockTier, RegistrySupplier<DockControllerBlock>> DOCKS = new EnumMap<>(DockTier.class);
    public static final List<RegistrySupplier<Item>> ALL_ITEMS = new ArrayList<>();
    /** The old engines: they still place, load, fly and drop themselves, but are no longer crafted or listed in the creative tab. */
    public static final Set<String> RETIRED = Set.of("engine", "engine_reinforced", "engine_turbine", "engine_aether");
    /** Every block whose moving pieces a part renderer draws; they share {@link #PART_ENTITY}. */
    public static final List<RegistrySupplier<? extends Block>> PART_BLOCKS = new ArrayList<>();
    static { for (DockTier tier : DockTier.values()) DOCKS.put(tier, register(tier.key() + "_dock_controller", () -> new DockControllerBlock(tier))); }
    public static final RegistrySupplier<DeviceBlock> HELM = register("helm", () -> new DeviceBlock(DeviceBlock.Kind.HELM, props().strength(3)));
    public static final RegistrySupplier<DeviceBlock> ENGINE_TELEGRAPH = part("engine_telegraph", () -> new PartDeviceBlock(DeviceBlock.Kind.TELEGRAPH, props().strength(3)));
    public static final RegistrySupplier<Block> ENGINE_TELEGRAPH_LEVER = piece("engine_telegraph_lever");
    public static final RegistrySupplier<Block> ENGINE_TELEGRAPH_POINTER = piece("engine_telegraph_pointer");
    public static final RegistrySupplier<InstrumentPanelBlock> INSTRUMENT_PANEL = part("instrument_panel", () -> new InstrumentPanelBlock(props().strength(2)));
    public static final RegistrySupplier<Block> INSTRUMENT_PANEL_NEEDLE = piece("instrument_panel_needle");
    public static final RegistrySupplier<RudderFinBlock> RUDDER_FIN = part("rudder_fin", () -> new RudderFinBlock(BlockBehaviour.Properties.of().strength(2).sound(SoundType.WOOD).noOcclusion()));
    public static final RegistrySupplier<Block> RUDDER_FIN_VANE = piece("rudder_fin_vane");
    public static final RegistrySupplier<StabiliserBlock> STABILISER = part("stabiliser", () -> new StabiliserBlock(props()));
    public static final RegistrySupplier<Block> STABILISER_GYRO = piece("stabiliser_gyro");
    public static final RegistrySupplier<LiftCellBlock> LIFT_CELL = register("lift_cell", () -> new LiftCellBlock(BlockBehaviour.Properties.of().strength(1).sound(SoundType.WOOL).noOcclusion()));
    public static final RegistrySupplier<Block> AETHER_ENVELOPE = register("aether_envelope", () -> new Block(BlockBehaviour.Properties.of().strength(.3f).sound(SoundType.WOOL)));
    public static final RegistrySupplier<FuelBunkerBlock> FUEL_BUNKER = register("fuel_bunker", () -> new FuelBunkerBlock(props()));
    public static final RegistrySupplier<Block> FUEL_BUNKER_NEEDLE = piece("fuel_bunker_needle");
    public static final RegistrySupplier<EngineBlock> ENGINE = register("engine", () -> new EngineBlock(EngineTier.BRASS));
    public static final RegistrySupplier<EngineBlock> ENGINE_REINFORCED = register("engine_reinforced", () -> new EngineBlock(EngineTier.COMPOUND));
    public static final RegistrySupplier<EngineBlock> ENGINE_TURBINE = register("engine_turbine", () -> new EngineBlock(EngineTier.TURBINE));
    public static final RegistrySupplier<EngineBlock> ENGINE_AETHER = register("engine_aether", () -> new EngineBlock(EngineTier.AETHER));
    public static final RegistrySupplier<EnginePartBlock> BOILER_PLATING = enginePart("boiler_plating", Era.STEAM, EngineShape.Role.CASING);
    public static final RegistrySupplier<EnginePartBlock> STEAM_CYLINDER = enginePart("steam_cylinder", Era.STEAM, EngineShape.Role.WORKING);
    public static final RegistrySupplier<EnginePartBlock> STEAM_OUTLET = enginePart("steam_outlet", Era.STEAM, EngineShape.Role.OUTLET);
    public static final RegistrySupplier<EnginePartBlock> TURBINE_CASING = enginePart("turbine_casing", Era.TURBINE, EngineShape.Role.CASING);
    public static final RegistrySupplier<EnginePartBlock> TURBINE_ROTOR_HOUSING = enginePart("turbine_rotor_housing", Era.TURBINE, EngineShape.Role.WORKING);
    public static final RegistrySupplier<EnginePartBlock> EXHAUST_OUTLET = enginePart("exhaust_outlet", Era.TURBINE, EngineShape.Role.OUTLET);
    public static final RegistrySupplier<EnginePartBlock> AETHER_FRAME = enginePart("aether_frame", Era.AETHER, EngineShape.Role.CASING);
    public static final RegistrySupplier<EnginePartBlock> AETHER_RESONATOR = enginePart("aether_resonator", Era.AETHER, EngineShape.Role.WORKING);
    public static final RegistrySupplier<EnginePartBlock> AETHER_OUTLET = enginePart("aether_outlet", Era.AETHER, EngineShape.Role.OUTLET);
    public static final RegistrySupplier<EngineControllerBlock> STEAM_ENGINE_CONTROLS = register("steam_engine_controls", () -> new EngineControllerBlock(Era.STEAM));
    public static final RegistrySupplier<EngineControllerBlock> TURBINE_ENGINE_CONTROLS = register("turbine_engine_controls", () -> new EngineControllerBlock(Era.TURBINE));
    public static final RegistrySupplier<EngineControllerBlock> AETHER_ENGINE_BREECH = register("aether_engine_breech", () -> new EngineControllerBlock(Era.AETHER));
    public static final RegistrySupplier<Block> STEAM_ENGINE_SMALL = engineBody("steam_engine_small");
    public static final RegistrySupplier<Block> STEAM_ENGINE_MEDIUM = engineBody("steam_engine_medium");
    public static final RegistrySupplier<Block> TURBINE_ENGINE_MEDIUM = engineBody("turbine_engine_medium");
    public static final RegistrySupplier<Block> TURBINE_ENGINE_LARGE = engineBody("turbine_engine_large");
    public static final RegistrySupplier<Block> AETHER_ENGINE_LARGE = engineBody("aether_engine_large");
    public static final RegistrySupplier<OilTankBlock> OIL_TANK = register("oil_tank", () -> new OilTankBlock(props().strength(4)));
    public static final RegistrySupplier<CrystalRackBlock> CRYSTAL_RACK = register("crystal_rack", () -> new CrystalRackBlock(props()));
    public static final RegistrySupplier<Block> STEAM_PIPE = register("steam_pipe", () -> new DuctBlock(Era.STEAM));
    public static final RegistrySupplier<Block> EXHAUST_TRUNK = register("exhaust_trunk", () -> new DuctBlock(Era.TURBINE));
    public static final RegistrySupplier<Block> AETHER_CONDUIT = register("aether_conduit", () -> new DuctBlock(Era.AETHER));
    /** The aether conduit's lit sleeve, drawn while its network runs. */
    public static final RegistrySupplier<Block> AETHER_CONDUIT_GLOW = piece("aether_conduit_glow");
    public static final RegistrySupplier<Block> STEAM_JET = part("steam_jet", () -> new NozzleBlock(Era.STEAM));
    public static final RegistrySupplier<Block> EXHAUST_JET = part("exhaust_jet", () -> new NozzleBlock(Era.TURBINE));
    public static final RegistrySupplier<Block> AETHER_JET = part("aether_jet", () -> new NozzleBlock(Era.AETHER));
    public static final RegistrySupplier<Block> STEAM_JET_GLOW = piece("steam_jet_glow");
    public static final RegistrySupplier<Block> EXHAUST_JET_GLOW = piece("exhaust_jet_glow");
    public static final RegistrySupplier<Block> AETHER_JET_GLOW = piece("aether_jet_glow");
    /** A full hull block with a round window on every side. */
    public static final RegistrySupplier<TransparentBlock> BRASS_PORTHOLE = register("brass_porthole", () -> new TransparentBlock(glass(3, SoundType.METAL)));
    public static final RegistrySupplier<CanopyGlass.Full> CANOPY_GLASS = register("canopy_glass", () -> new CanopyGlass.Full(glass(1.5f, SoundType.GLASS)));
    public static final RegistrySupplier<CanopyGlass.Slab> CANOPY_GLASS_SLAB = register("canopy_glass_slab", () -> new CanopyGlass.Slab(glass(1.5f, SoundType.GLASS)));
    public static final RegistrySupplier<CanopyGlass.Stairs> CANOPY_GLASS_STAIRS = register("canopy_glass_stairs", () -> new CanopyGlass.Stairs(CANOPY_GLASS.get().defaultBlockState(), glass(1.5f, SoundType.GLASS)));
    /** A lamp the pilot aims by looking; its yoke turns in yaw, its drum and lens in yaw and pitch. */
    public static final RegistrySupplier<SearchlightBlock> SEARCHLIGHT = part("searchlight", () -> new SearchlightBlock(props().strength(3)));
    public static final RegistrySupplier<Block> SEARCHLIGHT_YOKE = piece("searchlight_yoke");
    public static final RegistrySupplier<Block> SEARCHLIGHT_HEAD = piece("searchlight_head");
    public static final RegistrySupplier<Block> SEARCHLIGHT_LENS = piece("searchlight_lens");
    /** A decorative lamp in red, green or white that glows and blinks in the dark; its glow is a piece drawn in the lamp's colour. */
    public static final RegistrySupplier<RunningLightBlock> RUNNING_LIGHT = part("running_light", () -> new RunningLightBlock(props().strength(1)));
    public static final RegistrySupplier<Block> RUNNING_LIGHT_GLOW = piece("running_light_glow");
    public static final RegistrySupplier<Block> RUNNING_LIGHT_GLOW_RED = piece("running_light_glow_red");
    public static final RegistrySupplier<Block> RUNNING_LIGHT_GLOW_GREEN = piece("running_light_glow_green");
    /** A brass plate showing its ship's name: the ship's own aboard, the name it was given in the world. */
    public static final RegistrySupplier<NameplateBlock> NAMEPLATE = register("nameplate", () -> new NameplateBlock(props().strength(2)));
    public static final RegistrySupplier<BlockEntityType<NameplateBlockEntity>> NAMEPLATE_ENTITY = ENTITIES.register("nameplate", () ->
            BlockEntityType.Builder.of(NameplateBlockEntity::new, NAMEPLATE.get()).build(null));
    /** A brass bell on an iron bracket: rung by hand aboard or in the world, never by redstone; the bell that swings is a piece. */
    public static final RegistrySupplier<DeviceBlock> SHIPS_BELL = part("ships_bell", () -> new PartDeviceBlock(DeviceBlock.Kind.BELL, props().strength(3)));
    public static final RegistrySupplier<Block> SHIPS_BELL_SWING = piece("ships_bell_swing");
    /** A carved brass figure on the bow, an eagle, a dragon or an automaton; a use changes the design. */
    public static final RegistrySupplier<FigureheadBlock> FIGUREHEAD = register("figurehead", () -> new FigureheadBlock(props().strength(2)));
    /** Structural hull plate in brass or one of six enamels; dye paints it and a sponge strips it, aboard too. */
    public static final RegistrySupplier<RivetedPlatingBlock> RIVETED_PLATING = register("riveted_plating", () -> new RivetedPlatingBlock());
    /** Heavy gunmetal armour: cannon hits dent it, the fourth breaks it, and the hammer mends a dent for an iron ingot. */
    public static final RegistrySupplier<dev.skydock.part.ArmourPlateBlock> ARMOUR_PLATE = register("armour_plate", () ->
            new dev.skydock.part.ArmourPlateBlock(BlockBehaviour.Properties.of().strength(6).sound(SoundType.METAL)));
    /** A brass deck cannon: it fires Aether Charges along its facing, within its arc, only aboard a launched ship. */
    public static final RegistrySupplier<dev.skydock.gun.AetherCannonBlock> AETHER_CANNON = register("aether_cannon", () -> new dev.skydock.gun.AetherCannonBlock(props().strength(5)));
    public static final RegistrySupplier<BlockEntityType<dev.skydock.gun.CannonBlockEntity>> CANNON_ENTITY = ENTITIES.register("aether_cannon", () ->
            BlockEntityType.Builder.of(dev.skydock.gun.CannonBlockEntity::new, AETHER_CANNON.get()).build(null));
    /** The cannon's barrel, turned by the aim of its crew, and its violet glass drawn full-bright while the cannon holds a charge. */
    public static final RegistrySupplier<Block> AETHER_CANNON_BARREL = piece("aether_cannon_barrel");
    public static final RegistrySupplier<Block> AETHER_CANNON_BARREL_GLOW = piece("aether_cannon_barrel_glow");
    /** A cannon's shot: a copper cartridge with an amethyst point. */
    public static final RegistrySupplier<Item> AETHER_CHARGE = ITEMS.register("aether_charge", () -> new Item(new Item.Properties()));
    /** A climbable brass-wire net hung like a ladder; structural, and a pod caught in it rides with the hull. */
    public static final RegistrySupplier<RopeNetBlock> ROPE_NET = register("rope_net", () -> new RopeNetBlock(rigging()));
    /** A climbable brass-wire ladder that hangs from the ladder or block above it, or against a wall. */
    public static final RegistrySupplier<RopeLadderBlock> ROPE_LADDER = register("rope_ladder", () -> new RopeLadderBlock(rigging()));
    /** A slanted desk holding a ship's chart; the dropped table carries the chart, so a replaced table shows the same map. */
    public static final RegistrySupplier<ChartTableBlock> CHART_TABLE = register("chart_table", () -> new ChartTableBlock(BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD).noOcclusion()));
    public static final RegistrySupplier<BlockEntityType<ChartTableBlockEntity>> CHART_TABLE_ENTITY = ENTITIES.register("chart_table", () ->
            BlockEntityType.Builder.of(ChartTableBlockEntity::new, CHART_TABLE.get()).build(null));
    /** An aether crystal: the aether drive's fuel, 24,000 furnace ticks each; not furnace fuel. */
    public static final RegistrySupplier<Item> AETHER_CRYSTAL = ITEMS.register("aether_crystal", () -> new Item(new Item.Properties()));
    /** A cluster growing on budding aether: no item, never crafted; only a large one drops crystals. */
    public static final RegistrySupplier<AetherClusterBlock> AETHER_CRYSTAL_CLUSTER = BLOCKS.register("aether_crystal_cluster", () -> new AetherClusterBlock(
            BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE).noOcclusion().strength(1.5f)
                    .sound(SoundType.AMETHYST_CLUSTER).lightLevel(s -> AetherClusterBlock.light(s.getValue(AetherClusterBlock.STAGE)))
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)));
    /** World generation only: it drops nothing, never moves, and ship assembly refuses it; its item is for creative building. */
    public static final RegistrySupplier<BuddingAetherBlock> BUDDING_AETHER = register("budding_aether", () -> new BuddingAetherBlock(
            BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE).strength(1.5f).sound(SoundType.AMETHYST)
                    .requiresCorrectToolForDrops().randomTicks().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    public static final RegistrySupplier<DeviceBlock> BALLAST = register("ballast", () -> new DeviceBlock(DeviceBlock.Kind.BALLAST, props().strength(5)));
    public static final RegistrySupplier<DeviceBlock> CLAMP = register("mooring_clamp", () -> new DeviceBlock(DeviceBlock.Kind.CLAMP, props()));
    public static final RegistrySupplier<DeviceBlock> SEAT = register("seat", () -> new DeviceBlock(DeviceBlock.Kind.SEAT, props().strength(2)));
    public static final RegistrySupplier<DecorationBlock> BRASS_LANTERN = register("brass_lantern", () -> new DecorationBlock(props().strength(2).lightLevel(state -> 12).noOcclusion()));
    public static final RegistrySupplier<DirectionalDecorationBlock> CANVAS_AWNING = register("canvas_awning", () -> new DirectionalDecorationBlock(DirectionalDecorationBlock.Kind.AWNING, BlockBehaviour.Properties.of().strength(1).sound(SoundType.WOOL).noOcclusion()));
    public static final RegistrySupplier<FenceBlock> TIMBER_RAILING = register("timber_railing", () -> new FenceBlock(BlockBehaviour.Properties.of().strength(2).sound(SoundType.WOOD).noOcclusion()));
    public static final RegistrySupplier<DirectionalDecorationBlock> SIGNAL_FLAG = register("signal_flag", () -> new DirectionalDecorationBlock(DirectionalDecorationBlock.Kind.FLAG, BlockBehaviour.Properties.of().strength(1).sound(SoundType.WOOL).noOcclusion()));
    public static final RegistrySupplier<BrassConduitBlock> BRASS_CONDUIT = part("brass_conduit", () -> new BrassConduitBlock(props().strength(2)));
    public static final RegistrySupplier<Block> BRASS_CONDUIT_GLOW = piece("brass_conduit_glow");
    public static final RegistrySupplier<SmokestackBlock> SMOKESTACK = register("smokestack", () -> new SmokestackBlock(props().strength(3)));
    public static final RegistrySupplier<SpeedPennantBlock> SPEED_PENNANT = part("speed_pennant", () -> new SpeedPennantBlock(BlockBehaviour.Properties.of().strength(1).sound(SoundType.WOOL).noOcclusion()));
    public static final RegistrySupplier<LandingSkidBlock> LANDING_SKID = register("landing_skid", () -> new LandingSkidBlock(props()));
    public static final RegistrySupplier<BoardingRampBlock> BOARDING_RAMP = part("boarding_ramp", () -> new BoardingRampBlock(props().strength(3).sound(SoundType.WOOD)));
    public static final RegistrySupplier<Block> BOARDING_RAMP_TREAD = piece("boarding_ramp_tread");
    public static final RegistrySupplier<MooringPostBlock> MOORING_POST = register("mooring_post", () -> new MooringPostBlock(props()));
    /** A harbour's own post: it cannot be broken and drops nothing. */
    public static final RegistrySupplier<MooringPostBlock> HARBOUR_MOORING_POST = register("harbour_mooring_post", () -> new MooringPostBlock(props().strength(-1, 3600000)));
    public static final RegistrySupplier<BlockEntityType<DockBlockEntity>> DOCK_ENTITY = ENTITIES.register("dock_controller", () ->
            BlockEntityType.Builder.of(DockBlockEntity::new, DOCKS.values().stream().map(Supplier::get).toArray(Block[]::new)).build(null));
    public static final RegistrySupplier<BlockEntityType<EngineBlockEntity>> ENGINE_ENTITY = ENTITIES.register("engine", () ->
            BlockEntityType.Builder.of(EngineBlockEntity::new, ENGINE.get(), ENGINE_REINFORCED.get(), ENGINE_TURBINE.get(), ENGINE_AETHER.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<EngineControllerBlockEntity>> ENGINE_CONTROLLER_ENTITY = ENTITIES.register("engine_controller", () ->
            BlockEntityType.Builder.of(EngineControllerBlockEntity::new, STEAM_ENGINE_CONTROLS.get(), TURBINE_ENGINE_CONTROLS.get(), AETHER_ENGINE_BREECH.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<OilTankBlockEntity>> OIL_TANK_ENTITY = ENTITIES.register("oil_tank", () ->
            BlockEntityType.Builder.of(OilTankBlockEntity::new, OIL_TANK.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<CrystalRackBlockEntity>> CRYSTAL_RACK_ENTITY = ENTITIES.register("crystal_rack", () ->
            BlockEntityType.Builder.of(CrystalRackBlockEntity::new, CRYSTAL_RACK.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<FuelBunkerBlockEntity>> FUEL_BUNKER_ENTITY = ENTITIES.register("fuel_bunker", () ->
            BlockEntityType.Builder.of(FuelBunkerBlockEntity::new, FUEL_BUNKER.get()).build(null));
    public static final RegistrySupplier<BlockEntityType<PartBlockEntity>> PART_ENTITY = ENTITIES.register("part", () ->
            BlockEntityType.Builder.of(PartBlockEntity::new, PART_BLOCKS.stream().map(Supplier::get).toArray(Block[]::new)).build(null));
    public static final RegistrySupplier<BlockEntityType<MooringPostBlockEntity>> MOORING_POST_ENTITY = ENTITIES.register("mooring_post", () ->
            BlockEntityType.Builder.of(MooringPostBlockEntity::new, MOORING_POST.get(), HARBOUR_MOORING_POST.get()).build(null));
    public static final RegistrySupplier<MenuType<DockMenu>> DOCK_MENU = MENUS.register("dock", () -> MenuRegistry.ofExtended(DockMenu::new));
    public static final RegistrySupplier<MenuType<DeviceMenu>> DEVICE_MENU = MENUS.register("device", () -> MenuRegistry.ofExtended(DeviceMenu::new));
    public static final RegistrySupplier<MenuType<EngineMenu>> ENGINE_MENU = MENUS.register("engine", () -> new MenuType<>(EngineMenu::new, net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    public static final RegistrySupplier<MenuType<FuelBunkerMenu>> FUEL_BUNKER_MENU = MENUS.register("fuel_bunker", () -> new MenuType<>(FuelBunkerMenu::new, net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    public static final RegistrySupplier<MenuType<CrystalRackMenu>> CRYSTAL_RACK_MENU = MENUS.register("crystal_rack", () -> new MenuType<>(CrystalRackMenu::new, net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    public static final RegistrySupplier<MenuType<dev.skydock.engine.EngineControlsMenu>> ENGINE_CONTROLS_MENU = MENUS.register("engine_controls", () -> MenuRegistry.ofExtended(dev.skydock.engine.EngineControlsMenu::new));
    public static final RegistrySupplier<net.minecraft.world.level.levelgen.feature.Feature<?>> AETHER_OUTCROP = FEATURES.register("aether_outcrop", () ->
            new AetherOutcropFeature(net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.CODEC));
    public static final RegistrySupplier<MenuType<dev.skydock.cargo.TerminalMenu>> TERMINAL_MENU = MENUS.register("terminal", () -> MenuRegistry.ofExtended(dev.skydock.cargo.TerminalMenu::new));
    public static final RegistrySupplier<MenuType<dev.skydock.chart.ChartMenu>> CHART_MENU = MENUS.register("chart_table", () -> MenuRegistry.ofExtended(dev.skydock.chart.ChartMenu::new));
    public static final RegistrySupplier<Item> SHIPWRIGHT_HAMMER = ITEMS.register("shipwright_hammer", () -> new dev.skydock.item.ShipwrightHammerItem(new Item.Properties().durability(250).stacksTo(1)));
    public static final RegistrySupplier<Item> WARP_ANCHOR = ITEMS.register("warp_anchor", () -> new dev.skydock.item.WarpAnchorItem(new Item.Properties().durability(64)));
    /** The Warp Anchor's old id: hidden, it turns every old stack into an anchor. */
    public static final RegistrySupplier<Item> SUMMONING_HORN = ITEMS.register("summoning_horn", () -> new dev.skydock.item.LegacySummoningHornItem(new Item.Properties().durability(64)));
    public static final RegistrySupplier<dev.skydock.cargo.CargoPodBlock> CARGO_POD = BLOCKS.register("cargo_pod", () -> new dev.skydock.cargo.CargoPodBlock(BlockBehaviour.Properties.of().strength(3, 1200).sound(SoundType.METAL)));
    public static final RegistrySupplier<Item> CARGO_POD_ITEM = ITEMS.register("cargo_pod", () -> new dev.skydock.cargo.CargoPodItem(CARGO_POD.get(), new Item.Properties().stacksTo(1)));
    public static final RegistrySupplier<BlockEntityType<dev.skydock.cargo.CargoPodBlockEntity>> CARGO_POD_ENTITY = ENTITIES.register("cargo_pod", () ->
            BlockEntityType.Builder.of(dev.skydock.cargo.CargoPodBlockEntity::new, CARGO_POD.get()).build(null));
    public static final RegistrySupplier<dev.skydock.cargo.CargoTerminalBlock> CARGO_TERMINAL = register("cargo_terminal", () -> new dev.skydock.cargo.CargoTerminalBlock(BlockBehaviour.Properties.of().strength(3.5f).sound(SoundType.METAL)));
    /** A sky harbour's terminal: a cargo terminal that cannot be broken in survival and registers as a harbour. */
    public static final RegistrySupplier<dev.skydock.cargo.CargoTerminalBlock> HARBOUR_MASTER = register("harbour_master", () -> new dev.skydock.cargo.CargoTerminalBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.METAL)));
    public static final RegistrySupplier<BlockEntityType<dev.skydock.cargo.CargoTerminalBlockEntity>> CARGO_TERMINAL_ENTITY = ENTITIES.register("cargo_terminal", () ->
            BlockEntityType.Builder.of(dev.skydock.cargo.CargoTerminalBlockEntity::new, CARGO_TERMINAL.get(), HARBOUR_MASTER.get()).build(null));
    /** A harbour's fuel pump, repair gantry, beacon and balloon: furniture survival players cannot break, which drops nothing and has no recipe. */
    public static final RegistrySupplier<dev.skydock.harbour.FuelPumpBlock> FUEL_PUMP = register("fuel_pump", () ->
            new dev.skydock.harbour.FuelPumpBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.METAL).noOcclusion()));
    public static final RegistrySupplier<dev.skydock.harbour.RepairGantryBlock> REPAIR_GANTRY = register("repair_gantry", () ->
            new dev.skydock.harbour.RepairGantryBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.METAL).noOcclusion()));
    public static final RegistrySupplier<MenuType<dev.skydock.harbour.HarbourServiceMenu>> HARBOUR_MENU = MENUS.register("harbour_service", () -> MenuRegistry.ofExtended(dev.skydock.harbour.HarbourServiceMenu::new));
    public static final RegistrySupplier<dev.skydock.harbour.HarbourBeaconBlock> HARBOUR_BEACON = part("harbour_beacon", () ->
            new dev.skydock.harbour.HarbourBeaconBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).sound(SoundType.METAL).noOcclusion().lightLevel(s -> 15)));
    public static final RegistrySupplier<Block> HARBOUR_BALLOON = register("harbour_balloon", () -> new Block(dev.skydock.harbour.HarbourBalloons.properties()));
    public static final Map<dev.skydock.cargo.CrateRank, RegistrySupplier<dev.skydock.cargo.CrateBlock>> CRATES = new EnumMap<>(dev.skydock.cargo.CrateRank.class);
    static { for (dev.skydock.cargo.CrateRank rank : dev.skydock.cargo.CrateRank.values()) CRATES.put(rank, register(rank.name().toLowerCase(Locale.ROOT) + "_crate", () -> new dev.skydock.cargo.CrateBlock(rank))); }
    public static final RegistrySupplier<BlockEntityType<dev.skydock.cargo.CrateBlockEntity>> CRATE_ENTITY = ENTITIES.register("crate", () ->
            BlockEntityType.Builder.of(dev.skydock.cargo.CrateBlockEntity::new, CRATES.values().stream().map(Supplier::get).toArray(Block[]::new)).build(null));
    /** A race course's start: a chequered plinth with a scoreboard; it forms a course from its owner's ring gates on its channel. */
    public static final RegistrySupplier<GateBlock> START_GATE = register("start_gate", () -> new GateBlock(Courses.Role.START, props().strength(3)));
    /** A numbered ring on a race course: a slim pylon under a ring with no collision. */
    public static final RegistrySupplier<GateBlock> RING_GATE = register("ring_gate", () -> new GateBlock(Courses.Role.RING, props().strength(3)));
    public static final RegistrySupplier<BlockEntityType<GateBlockEntity>> GATE_ENTITY = ENTITIES.register("race_gate", () ->
            BlockEntityType.Builder.of(GateBlockEntity::new, START_GATE.get(), RING_GATE.get()).build(null));
    public static final RegistrySupplier<Block> RING_GATE_SEGMENT = piece("ring_gate_segment");
    public static final RegistrySupplier<MenuType<dev.skydock.race.GateMenu>> GATE_MENU = MENUS.register("race_gate", () -> MenuRegistry.ofExtended(dev.skydock.race.GateMenu::new));
    public static final RegistrySupplier<net.minecraft.world.entity.EntityType<dev.skydock.cargo.PodEntity>> POD =ENTITY_TYPES.register("pod", () ->
            net.minecraft.world.entity.EntityType.Builder.<dev.skydock.cargo.PodEntity>of(dev.skydock.cargo.PodEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(.9f, .9f).fireImmune().clientTrackingRange(16).updateInterval(2).build("pod"));
    public static final RegistrySupplier<net.minecraft.world.entity.EntityType<dev.skydock.gun.AetherShot>> AETHER_SHOT = ENTITY_TYPES.register("aether_shot", () ->
            net.minecraft.world.entity.EntityType.Builder.<dev.skydock.gun.AetherShot>of(dev.skydock.gun.AetherShot::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(.25f, .25f).fireImmune().noSave().clientTrackingRange(8).updateInterval(1).build("aether_shot"));
    public static final RegistrySupplier<CreativeModeTab> TAB = TABS.register("skydock", () -> CreativeTabRegistry.create(
            Component.translatable("itemGroup.skydock"), () -> new ItemStack(HELM.get())));
    private static BlockBehaviour.Properties rigging() { return BlockBehaviour.Properties.of().strength(.8f).sound(SoundType.CHAIN).noOcclusion(); }
    public static BlockBehaviour.Properties props() { return BlockBehaviour.Properties.of().strength(4).sound(SoundType.METAL).noOcclusion(); }
    /** Glass as vanilla's: no occlusion (a slab or stair would otherwise cull the face behind its pane), no spawns, never suffocating or view-blocking. */
    private static BlockBehaviour.Properties glass(float strength, SoundType sound) {
        return BlockBehaviour.Properties.of().strength(strength).sound(sound).noOcclusion().isValidSpawn((s, l, p, e) -> false)
                .isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false);
    }
    private static <T extends Block> RegistrySupplier<T> register(String id, Supplier<T> factory) {
        RegistrySupplier<T> block = BLOCKS.register(id, factory);
        ALL_ITEMS.add(ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties())));
        return block;
    }
    /** An animated part: a block with an item that a part renderer draws through {@link #PART_ENTITY}. */
    private static <T extends Block> RegistrySupplier<T> part(String id, Supplier<T> factory) {
        RegistrySupplier<T> block = register(id, factory);
        PART_BLOCKS.add(block);
        return block;
    }
    /** An engine part block: a full cube with an item. */
    private static RegistrySupplier<EnginePartBlock> enginePart(String id, Era era, EngineShape.Role role) {
        return register(id, () -> new EnginePartBlock(era, role, props()));
    }
    /** A formed engine's body block: no item, never pushed; a broken cell drops its part from code. */
    private static RegistrySupplier<Block> engineBody(String id) {
        EngineDesign design = EngineDesign.byId(id).orElseThrow();
        return BLOCKS.register(id, () -> EngineBodyBlock.create(design, props().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    }
    /** A hidden piece a part renderer draws: no item, no loot, no collision, never placed. */
    public static RegistrySupplier<Block> piece(String id) {
        return BLOCKS.register(id, () -> new Block(BlockBehaviour.Properties.of().noLootTable().noOcclusion().noCollission()));
    }
    /** Whether the block item with this id path goes in the creative tab: every one but the {@link #RETIRED} engines. */
    public static boolean inTab(String id) { return !RETIRED.contains(id); }
    public static void init() {
        SkydockSounds.init(); SkydockParticles.init(); EnginePieces.init();
        LOOT_CONDITIONS.register("fuel_oil_available", () -> FuelOilCondition.TYPE);
        BLOCKS.register(); ITEMS.register(); ENTITIES.register(); ENTITY_TYPES.register(); MENUS.register(); TABS.register(); LOOT_CONDITIONS.register(); FEATURES.register(); STRUCTURE_TYPES.register();
        CreativeTabRegistry.appendStack(TAB, ALL_ITEMS.stream().filter(i -> inTab(i.getId().getPath())).map(i -> (Supplier<ItemStack>) () -> new ItemStack(i.get())));
        CreativeTabRegistry.appendStack(TAB, () -> new ItemStack(SHIPWRIGHT_HAMMER.get()));
        CreativeTabRegistry.appendStack(TAB, () -> new ItemStack(WARP_ANCHOR.get()));
        CreativeTabRegistry.appendStack(TAB, () -> new ItemStack(AETHER_CRYSTAL.get()));
        CreativeTabRegistry.appendStack(TAB, () -> new ItemStack(AETHER_CHARGE.get()));
    }
}
