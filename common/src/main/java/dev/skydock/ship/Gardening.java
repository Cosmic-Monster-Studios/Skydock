package dev.skydock.ship;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.cargo.PodLoading;
import dev.skydock.data.DockTier;
import dev.skydock.data.MassTable;
import dev.skydock.network.ShipNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.function.Predicate;

/**
 * Tending a garden by hand aboard a launched ship: sowing, picking ripe crops, bone meal and tilling. {@link Gardens} does the growing,
 * and its tag and gamerule cover this too. A sown crop is the only block besides a cargo pod that a player adds to a flying hull. The
 * blueprint is never touched, so a repair still restores the hull as launched.
 */
final class Gardening {
    private Gardening() {}

    /** What an item in hand does to a hull block once the block has no use for it. */
    enum Act { SOW, FEED, TILL, NONE }

    /**
     * Bone meal is only ever let onto a crop that grows in place: on a sapling, grass or moss it would grow blocks in cells the hull
     * does not own, which are never drawn and are left behind in the shipyard on redock.
     */
    static Act act(Item item, BlockState clicked, Predicate<BlockState> gardenTag, Predicate<BlockState> soil) {
        if (item == Items.BONE_MEAL) return Gardens.eligible(clicked, gardenTag) ? Act.FEED : Act.NONE;
        if (item instanceof HoeItem) return soil.test(clicked) ? Act.TILL : Act.NONE;
        return sown(item, gardenTag) != null ? Act.SOW : Act.NONE;
    }
    /** The crop {@code item} sows, if it is one that {@link Gardens} grows, else null. */
    static BlockState sown(Item item, Predicate<BlockState> gardenTag) {
        BlockState crop = item instanceof BlockItem seed ? seed.getBlock().defaultBlockState() : null;
        return crop != null && Gardens.eligible(crop, gardenTag) ? crop : null;
    }
    /** The sprout a ripe garden crop starts again from, or null for anything else. A sweet berry bush has a picking of its own. */
    static BlockState replanted(BlockState state, Predicate<BlockState> gardenTag) {
        if (!gardenTag.test(state)) return null;
        if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state) ? crop.getStateForAge(0) : null;
        return state.getBlock() instanceof NetherWartBlock && state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE ? state.setValue(NetherWartBlock.AGE, 0) : null;
    }
    /** Takes the seed a replanted crop costs out of its harvest; one that dropped no seed is replanted all the same. */
    static void takeSeed(List<ItemStack> drops, Item seed) {
        for (ItemStack drop : drops) if (drop.is(seed)) { drop.shrink(1); return; }
    }
    /**
     * Empty when one more crop leaves the hull as its dock would still launch it, else the lang key saying why not: outside the dock's
     * space, over its block cap, or more than the ship {@code lifts}.
     */
    static String refusal(DockTier tier, BlockPos cell, int filled, int cap, boolean lifts) {
        if (!PodLoading.inside(tier, cell)) return "message.skydock.crop_outside";
        if (filled >= cap) return "message.skydock.pod_cap";
        return lifts ? "" : "message.skydock.crop_overweight";
    }
    /** Puts a sown crop into the live hull, as its own cell. */
    static void join(Ship ship, BlockPos cell, BlockState crop) { ship.blocks.put(cell.immutable(), crop); ship.revision++; }

    /** Whether {@code player} may garden aboard now: on a player's ship whose hull may be edited, with ship gardens on, and not in Adventure mode. */
    static boolean open(ServerPlayer player, Ship ship) {
        return ship.kind == ShipKind.PLAYER && ShipEdits.editable(ship) && player.mayBuild() && player.getServer().getGameRules().getBoolean(Gardens.RULE);
    }
    /** Picks the crop at {@code cell} if it is ripe: the harvest, less the seed it is replanted with, goes to the player. The caller resyncs the changed cell. */
    static boolean pick(ServerPlayer player, Ship ship, ServerLevel yard, BlockPos cell) {
        BlockPos at = ship.yard.offset(cell); BlockState ripe = yard.getBlockState(at), sprout = replanted(ripe, Gardens.TAG);
        if (sprout == null) return false;
        List<ItemStack> drops = Block.getDrops(ripe, yard, at, null, player, player.getMainHandItem());
        takeSeed(drops, ripe.getBlock().getCloneItemStack(yard, at, ripe).getItem());
        if (!yard.setBlock(at, sprout, PodLoading.FLAGS)) return false;
        drops.forEach(player.getInventory()::placeItemBackInInventory);
        sound(player, ship, cell, ripe.getSoundType().getBreakSound());
        return true;
    }
    /** Gardens with the item in {@code hand} on the block at {@code hit}, in shipyard coordinates. True when that spent the use. */
    static boolean use(ServerPlayer player, Ship ship, ServerLevel yard, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand); BlockPos at = hit.getBlockPos(), cell = at.subtract(ship.yard); BlockState clicked = yard.getBlockState(at);
        return switch (act(held.getItem(), clicked, Gardens.TAG, s -> s.is(BlockTags.DIRT) || s.is(Blocks.DIRT_PATH))) {
            case SOW -> sow(player, ship, yard, held, cell.relative(hit.getDirection()));
            case FEED -> {
                int count = held.getCount();
                if (!BoneMealItem.growCrop(held, yard, at)) yield false;
                if (player.hasInfiniteMaterials()) held.setCount(count);
                Vec3 center = sound(player, ship, cell, SoundEvents.BONE_MEAL_USE);
                player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, center.x, center.y, center.z, 15, .3, .3, .3, 0);
                yield true;
            }
            case TILL -> {
                // The item's own use rather than the stack's: a tilled bed is no block placed.
                held.getItem().useOn(new YardUse(yard, player, hand, held, hit));
                if (yard.getBlockState(at) == clicked) yield false;
                sound(player, ship, cell, SoundEvents.HOE_TILL);
                yield true;
            }
            case NONE -> false;
        };
    }
    /** Sows in {@code cell} if a crop can live there. A cell that is taken, or has the wrong soil or too little light, stays silent, as in the world. */
    private static boolean sow(ServerPlayer player, Ship ship, ServerLevel yard, ItemStack held, BlockPos cell) {
        BlockPos at = ship.yard.offset(cell); BlockState crop = sown(held.getItem(), Gardens.TAG);
        if (!yard.getBlockState(at).isAir() || !crop.canSurvive(yard, at)) return false;
        HullStats stats = HullStats.of(ship.blocks.values(), HullStats.Classifier.TAGS);
        String refusal = refusal(ship.tier, cell, ship.solidBlocks(), MassTable.cap(ship.tier),
                PodLoading.liftable(ship.mass, ship.lift, stats.structural(), stats.liftSources(), MassTable.mass(crop), !crop.is(SkydockBlocks.DECORATIONS)).isEmpty());
        // Creatures are no obstacle, unlike to a pod: whoever sows a bed is often standing in it.
        if (refusal.isEmpty() && ShipManager.groundAt(player.serverLevel(), ship, ship.pose, cell)) refusal = "message.skydock.pod_obstructed";
        // On the action bar, not in chat: a held use repeats several times a second.
        if (!refusal.isEmpty()) { player.displayClientMessage(Component.translatable(refusal), true); return true; }
        if (!yard.setBlock(at, crop, PodLoading.FLAGS)) return false;
        join(ship, cell, crop);
        yard.updateNeighborsAt(at, crop.getBlock());
        held.consume(1, player);
        sound(player, ship, cell, crop.getSoundType().getPlaceSound());
        ShipManager.refresh(player.getServer(), ship); ShipNetwork.syncPlayers(player.getServer());
        return true;
    }
    /** Plays {@code sound} where the cell is in the world, and returns that place. */
    private static Vec3 sound(ServerPlayer player, Ship ship, BlockPos cell, SoundEvent sound) {
        Vec3 at = ship.blockToWorld(Vec3.atCenterOf(cell));
        player.level().playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1f, 1f);
        return at;
    }
    /** A use on a shipyard block by a player who stands in another dimension; vanilla's own constructor for that is protected. */
    private static final class YardUse extends UseOnContext {
        YardUse(Level yard, Player player, InteractionHand hand, ItemStack held, BlockHitResult hit) { super(yard, player, hand, held, hit); }
    }
}
