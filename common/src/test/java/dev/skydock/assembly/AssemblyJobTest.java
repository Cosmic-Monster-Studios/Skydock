package dev.skydock.assembly;

import dev.skydock.data.ShipPattern;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssemblyJobTest {
    @BeforeAll static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void journalRoundTripPreservesExactPlanProgressAndUnspentEscrow() {
        var state = Blocks.IRON_BLOCK.defaultBlockState();
        List<ShipPattern.Block> cells = List.of(
                new ShipPattern.Block(new BlockPos(2, 1, 3), state, false),
                new ShipPattern.Block(new BlockPos(3, 1, 3), state, true));
        ItemStack oversized = new ItemStack(Blocks.IRON_BLOCK);
        oversized.setCount(1024);
        oversized.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved hull plate"));
        java.util.ArrayList<ItemStack> escrow = new java.util.ArrayList<>();
        AssemblyInventory.merge(escrow, oversized);
        assertEquals(16, escrow.size());
        assertTrue(escrow.stream().allMatch(stack -> stack.getCount() <= stack.getMaxStackSize()));
        AssemblyJob job = new AssemblyJob(net.minecraft.resources.ResourceLocation.parse("skydock:test"), true,
                cells, escrow);
        assertTrue(job.spend(Blocks.IRON_BLOCK.asItem()));
        job.placed = 1;
        job.lastStep = 42;

        HolderLookup.Provider registries = HolderLookup.Provider.create(Stream.of(
                BuiltInRegistries.BLOCK.asLookup(), BuiltInRegistries.ITEM.asLookup()));
        AssemblyJob restored = AssemblyJob.load(job.save(registries), registries);

        assertEquals(job.id, restored.id);
        assertEquals(job.pattern, restored.pattern);
        assertEquals(1, restored.placed);
        assertEquals(42, restored.lastStep);
        assertEquals(cells.get(0).pos(), restored.cells.get(0).pos());
        assertEquals(cells.get(1).state(), restored.cells.get(1).state());
        assertTrue(restored.cells.get(1).decoration());
        assertEquals(1023, restored.escrow.stream().mapToInt(ItemStack::getCount).sum());
        assertEquals(1, restored.spent.size());
        assertEquals(Component.literal("Reserved hull plate"), restored.spent.getFirst().get(DataComponents.CUSTOM_NAME));
        assertTrue(restored.escrow.stream().allMatch(stack -> stack.getCount() <= stack.getMaxStackSize()));
        assertEquals(Component.literal("Reserved hull plate"), restored.escrow.getFirst().get(DataComponents.CUSTOM_NAME));
        assertTrue(restored.spend(Blocks.IRON_BLOCK.asItem()));
        assertEquals(1022, restored.escrow.stream().mapToInt(ItemStack::getCount).sum());
    }

    /** A canceled build gives each chest its own back, however long ago it paid. One begun before that was written down says nothing. */
    @Test void whatEachStoragePaidIsKeptThroughASave() {
        List<ShipPattern.Block> cells = List.of(new ShipPattern.Block(new BlockPos(0, 1, 0), Blocks.IRON_BLOCK.defaultBlockState(), false));
        List<AssemblyJob.Source> sources = List.of(new AssemblyJob.Source(new BlockPos(5, -60, 9), Direction.UP, Map.of(Items.IRON_BLOCK, 900, Items.OAK_PLANKS, 3)),
                new AssemblyJob.Source(new BlockPos(-4, 70, 9), Direction.WEST, Map.of()), new AssemblyJob.Source(new BlockPos(1, 2, 3), Direction.NORTH, Map.of(Items.IRON_BLOCK, 1)));
        AssemblyJob job = new AssemblyJob(net.minecraft.resources.ResourceLocation.parse("skydock:test"), false, cells, List.of(new ItemStack(Items.IRON_BLOCK)), sources, false);
        HolderLookup.Provider registries = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.BLOCK.asLookup(), BuiltInRegistries.ITEM.asLookup()));
        CompoundTag saved = job.save(registries);
        assertEquals(sources, AssemblyJob.load(saved, registries).sources);
        saved.remove("Sources");
        assertEquals(List.of(), AssemblyJob.load(saved, registries).sources);
    }

    /** A Creative player's build places every block without escrow, keeps that through a save, and leaves nothing to refund. */
    @Test void freeJobSpendsNothingAndSurvivesTheJournal() {
        List<ShipPattern.Block> cells = List.of(new ShipPattern.Block(new BlockPos(0, 1, 0), Blocks.OAK_PLANKS.defaultBlockState(), false));
        AssemblyJob job = new AssemblyJob(net.minecraft.resources.ResourceLocation.parse("skydock:test"), false, cells, List.of(), List.of(), true);
        assertTrue(job.spend(Blocks.OAK_PLANKS.asItem()));
        assertTrue(job.spent.isEmpty(), "a free build has nothing to refund on cancel");

        HolderLookup.Provider registries = HolderLookup.Provider.create(Stream.of(
                BuiltInRegistries.BLOCK.asLookup(), BuiltInRegistries.ITEM.asLookup()));
        AssemblyJob restored = AssemblyJob.load(job.save(registries), registries);
        assertTrue(restored.free);
        assertTrue(restored.spend(Blocks.IRON_BLOCK.asItem()));
        org.junit.jupiter.api.Assertions.assertFalse(new AssemblyJob(job.pattern, false, cells, List.of()).spend(Blocks.OAK_PLANKS.asItem()),
                "a paid build with no escrow still cannot place a block");
    }

    /** Wild animals and other mods' creatures are moved out of a build's way; a pet, a villager or a kept, named or ridden mob still pauses it. */
    @Test void onlyWildUnkeptMobsAreMovedOutOfTheFootprint() {
        assertTrue(AssemblyManager.stray(net.minecraft.world.entity.animal.Cow.class, false, false, false, false));
        assertTrue(AssemblyManager.stray(net.minecraft.world.entity.animal.Bee.class, false, false, false, false));
        assertTrue(AssemblyManager.stray(net.minecraft.world.entity.animal.Wolf.class, false, false, false, false), "an untamed wolf");
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.stray(net.minecraft.world.entity.animal.Wolf.class, false, false, true, false), "a tamed wolf");
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.stray(net.minecraft.world.entity.animal.Cow.class, true, false, false, false), "a fed cow");
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.stray(net.minecraft.world.entity.animal.Cow.class, false, true, false, false), "a named cow");
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.stray(net.minecraft.world.entity.animal.Cow.class, false, false, false, true), "a leashed cow");
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.stray(net.minecraft.world.entity.npc.Villager.class, false, false, false, false));
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.stray(net.minecraft.world.entity.player.Player.class, false, false, false, false));
    }

    /** Wild monsters and bats that spawn in a half-built hull are cleared; anyone's pet, villager or named mob still pauses the build. */
    @Test void onlyWildMonstersAndBatsAreClearedFromTheFootprint() {
        assertTrue(AssemblyManager.clearable(net.minecraft.world.entity.monster.Zombie.class, false, false));
        assertTrue(AssemblyManager.clearable(net.minecraft.world.entity.monster.Spider.class, false, false));
        assertTrue(AssemblyManager.clearable(net.minecraft.world.entity.ambient.Bat.class, false, false));
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.clearable(net.minecraft.world.entity.monster.Zombie.class, true, false), "a persistent zombie");
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.clearable(net.minecraft.world.entity.monster.Zombie.class, false, true), "a named zombie");
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.clearable(net.minecraft.world.entity.animal.Wolf.class, false, false));
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.clearable(net.minecraft.world.entity.npc.Villager.class, false, false));
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.clearable(net.minecraft.world.entity.player.Player.class, false, false));
    }

    @Test void playerDrivenSpawnsAreNeverRefused() {
        for (var type : net.minecraft.world.entity.MobSpawnType.values())
            assertEquals(java.util.Set.of("SPAWN_EGG", "COMMAND", "BUCKET", "DISPENSER", "BREEDING", "CONVERSION").contains(type.name()),
                    AssemblyManager.playerDriven(type), type.name());
    }

    /**
     * A server that was killed may have saved the hull after the dock. What was laid in between stands, its material is still in escrow, and
     * it need not be the very next blocks. The dock takes it down once, before it goes on, so nothing is paid twice and nothing is in its way.
     */
    @Test void aJobJustLoadedNamesTheBlocksItHasNotPaidFor() {
        var state = Blocks.IRON_BLOCK.defaultBlockState();
        AssemblyJob job = new AssemblyJob(net.minecraft.resources.ResourceLocation.parse("skydock:test"), true,
                java.util.stream.IntStream.range(0, 6).mapToObj(x -> new ShipPattern.Block(new BlockPos(x, 1, 3), state, false)).toList(), List.of());
        job.placed = 2;
        java.util.Set<Integer> standing = java.util.Set.of(0, 1, 3, 5);
        assertEquals(List.of(3, 5), job.unpaid(cell -> standing.contains(cell.pos().getX())).stream().map(cell -> cell.pos().getX()).toList());
        assertEquals(List.of(), job.unpaid(cell -> standing.contains(cell.pos().getX())), "asked once after a load, not at every step");
    }

    /** A world whose game was killed opens with its clock up to five minutes back, before the last step on record. The build goes on at once. */
    @Test void aClockSetBackDoesNotHoldABuildUp() {
        assertTrue(AssemblyManager.due(20_000, 26_000));
        assertTrue(AssemblyManager.due(26_002, 26_000));
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.due(26_001, 26_000));
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.due(26_000, 26_000));
    }

    /** A job whose pattern vanished in a reload is cancelled (and refunded) rather than built from a stale plan. */
    @Test void missingPatternCancelsAssembly() {
        var kept = net.minecraft.resources.ResourceLocation.parse("skydock:scout_cutter");
        var deleted = net.minecraft.resources.ResourceLocation.parse("skydock:saved_skiff");
        java.util.Set<net.minecraft.resources.ResourceLocation> loaded = java.util.Set.of(kept);
        assertTrue(AssemblyManager.stillValid(kept, loaded::contains));
        org.junit.jupiter.api.Assertions.assertFalse(AssemblyManager.stillValid(deleted, loaded::contains));
    }
}
