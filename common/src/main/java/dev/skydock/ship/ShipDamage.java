package dev.skydock.ship;

import dev.skydock.Skydock;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.block.SkydockSounds;
import dev.skydock.data.CollisionRules;
import dev.skydock.data.MassTable;
import dev.skydock.part.ArmourPlateBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Collision damage. A ship stopped by an impact above the safe speed loses hull blocks where it struck, and a
 * ship moving above that speed hurts creatures in its path. Terrain is never broken, and crew aboard are never
 * struck by their own ship. Tuning comes from the mass rules' {@code collision} object. A cannon strike breaks hull cells the
 * same way, without touching the ship's flight.
 */
public final class ShipDamage {
    public static final GameRules.Key<GameRules.BooleanValue> RULE =
            GameRules.register("skydockCollisionDamage", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
    public static final ResourceKey<DamageType> STRUCK = ResourceKey.create(Registries.DAMAGE_TYPE, Skydock.id("ship_collision"));
    /** Two ships stopping into each other in one tick must not be damaged twice. */
    private static final Map<Set<UUID>, Long> RECENT_PAIRS = new HashMap<>();
    /**
     * Ships a cannon struck this tick. Their cells and revision change at once, but the full hull refresh (mass, lift, fuel) and the
     * sync to players run once per ship in the next {@link ShipManager#tick}, before its physics, however many shots landed.
     */
    private static final Set<Ship> STRUCK_THIS_TICK = new LinkedHashSet<>();
    private ShipDamage() {}

    /** Loads the class during mod setup so the gamerule exists before any world does. */
    public static void init() {}
    static void clear() { RECENT_PAIRS.clear(); STRUCK_THIS_TICK.clear(); }
    /** Marks {@code ship} for the batched refresh. */
    static void struckThisTick(Ship ship) { STRUCK_THIS_TICK.add(ship); }
    /** The ships struck since the last call, each once, in the order they were first struck; the set is emptied. */
    static List<Ship> drainStruck() {
        if (STRUCK_THIS_TICK.isEmpty()) return List.of();
        List<Ship> out = List.copyOf(STRUCK_THIS_TICK); STRUCK_THIS_TICK.clear();
        return out;
    }

    /** Hull blocks an impact may break: grows with speed above the safe limit and, more gently, with mass. */
    static int budget(CollisionRules rules, double excessSpeed, double mass) {
        if (excessSpeed <= 0 || rules.maxBlocks() == 0) return 0;
        // Clamped before adding 1, so the hardest impacts saturate at the maximum instead of wrapping past Integer.MAX_VALUE.
        double scaled = Math.floor(excessSpeed * rules.blocksPerSpeed() * Math.sqrt(Math.max(1, mass / 10000)));
        return Math.min(rules.maxBlocks(), 1 + (int) Math.min(scaled, rules.maxBlocks()));
    }
    /** Harder blocks need a faster impact; unbreakable blocks (negative hardness) never break. */
    static boolean breaks(CollisionRules rules, double excessSpeed, float hardness) {
        return hardness >= 0 && excessSpeed > 0 && excessSpeed >= hardness * rules.speedPerHardness();
    }

    /** The horizontal reach of the hull's corners from the pivot: the lever arm a turn strikes with. */
    public static double hullRadius(Ship ship) {
        AABB hull = ship.hullBounds();
        return Math.hypot(Math.max(Math.abs(hull.minX), Math.abs(hull.maxX)), Math.max(Math.abs(hull.minZ), Math.abs(hull.maxZ)));
    }
    /** Blocks per second an impact is judged by: the speed plus the turn (degrees/tick) at {@code radius}, the same for every contact. */
    public static double impactSpeed(Vec3 velocity, double turn, double radius) {
        return (velocity.length() + turnArc(turn, radius)) * 20;
    }
    /** Blocks a point {@code radius} from the pivot sweeps in one tick of a {@code turn} degrees/tick turn. */
    public static double turnArc(double turn, double radius) {
        return Math.abs(Math.toRadians(turn)) * radius;
    }
    /** {@code pose} is the pose the ship could not move into; {@code velocity} and {@code turn} are what it carried into the hit. */
    static void impact(MinecraftServer server, ServerLevel world, Ship ship, ShipPose pose, Vec3 velocity, double turn, List<Ship> neighbors) {
        if (!world.getGameRules().getBoolean(RULE)) return;
        CollisionRules rules = MassTable.collision();
        AABB hull = ship.hullBounds();
        double radius = hullRadius(ship), speed = impactSpeed(velocity, turn, radius);
        if (speed <= rules.minSpeed()) return;
        Set<Ship> struck = new LinkedHashSet<>();
        List<BlockPos> contacts = contacts(world, ship, pose, breakableNeighbours(ship, neighbors, dev.skydock.race.Races::rivals), struck);
        if (contacts.isEmpty()) return;
        long now = world.getGameTime();
        struck.removeIf(other -> {
            Long last = RECENT_PAIRS.put(Set.of(ship.id, other.id), now);
            return last != null && now - last < 10;
        });
        RECENT_PAIRS.values().removeIf(tick -> now - tick > 200);
        Vec3 center = pose.toWorld(hull.getCenter());
        world.playSound(null, center.x, center.y, center.z, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS,
                (float) Math.min(2, .4 + (speed - rules.minSpeed()) * .15), .7f + world.random.nextFloat() * .2f);
        boolean[] ejected = {false};
        int broken = damageHull(server, world, ship, pose, contacts, speed - rules.minSpeed(), velocity, rules, ejected);
        if (damagesOthers(rules, ship)) for (Ship other : struck) {
            double relative = impactSpeed(velocity.subtract(other.velocity), turn, radius);
            ShipManager.wake(server, other);
            int rammed = damageHull(server, world, other, other.pose, cellsTouching(other, ship, pose), relative - rules.minSpeed(), velocity.reverse(), rules, ejected);
            // A crew that rams a pirate earns credit for what it broke, as a cannon crew does.
            if (rammed > 0 && ship.kind == ShipKind.PLAYER && ship.pilot != null && other.kind != ShipKind.PLAYER)
                dev.skydock.pirate.PirateDirector.credit(server, other, ship.pilot, rammed);
        }
        // An ejected pod's cell must stop colliding on clients now, not at the next periodic hull sync.
        if (ejected[0]) dev.skydock.network.ShipNetwork.syncPlayers(server);
        ServerPlayer flyer = ShipPhysics.flyerOnline(server, ship);
        if (flyer != null && broken > 0)
            flyer.displayClientMessage(broken == 1 ? Component.translatable("message.skydock.hull_breached_one") : Component.translatable("message.skydock.hull_breached", broken), true);
    }
    /** Whether {@code ship}'s impact breaks the ships it strikes: never a sinking wreck's, so one landing on a bystander's ship leaves it whole. */
    static boolean damagesOthers(CollisionRules rules, Ship ship) { return rules.damageOtherShips() && !ship.wrecked; }
    /** The neighbours a collision can break: not the ship's race rivals, so two ships mid-run cannot ram each other apart. */
    static List<Ship> breakableNeighbours(Ship ship, List<Ship> neighbors, java.util.function.BiPredicate<Ship, Ship> rivals) {
        return neighbors.stream().filter(other -> !rivals.test(ship, other)).toList();
    }
    /** The hull cells touching terrain or another ship at {@code pose}, in surface order; the ships touched are added to {@code struck}. */
    static List<BlockPos> contacts(ServerLevel world, Ship ship, ShipPose pose, List<Ship> neighbors, Set<Ship> struck) {
        ShipPose.Transform transform = pose.transform();
        List<BlockPos> contacts = new ArrayList<>();
        for (Ship.Surface surface : ship.surfaceCollisionBoxes()) {
            AABB box = transform.toWorld(surface.box()).deflate(1e-5);
            boolean hit = world.getBlockCollisions(null, box).iterator().hasNext();
            for (Ship other : neighbors) if (other.hullWorldBounds().intersects(box) && !ShipCollision.hullShapes(other, other.pose, box).isEmpty()) {
                hit = true;
                struck.add(other);
            }
            if (hit && !contacts.contains(surface.cell())) contacts.add(surface.cell());
        }
        return contacts;
    }

    /** Cells of {@code target} (at its current pose) that the striking ship's collision boxes overlap at {@code pose}. */
    private static List<BlockPos> cellsTouching(Ship target, Ship striker, ShipPose pose) {
        ShipPose.Transform transform = target.transform();
        List<BlockPos> cells = new ArrayList<>();
        for (Ship.Surface surface : target.surfaceCollisionBoxes()) {
            AABB box = transform.toWorld(surface.box()).deflate(1e-5);
            if (!cells.contains(surface.cell()) && !ShipCollision.hullShapes(striker, pose, box).isEmpty()) cells.add(surface.cell());
        }
        return cells;
    }

    private static int damageHull(MinecraftServer server, ServerLevel world, Ship ship, ShipPose pose, List<BlockPos> contacts,
                                  double excessSpeed, Vec3 direction, CollisionRules rules, boolean[] ejected) {
        int budget = budget(rules, excessSpeed, ship.mass);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        if (budget == 0 || yard == null || contacts.isEmpty()) return 0;
        // The cells furthest along the line of travel took the blow first.
        Vec3 local = ShipPose.rotate(direction, -pose.yaw());
        List<BlockPos> order = new ArrayList<>(contacts);
        order.sort(Comparator.<BlockPos>comparingDouble(cell -> -(cell.getX() * local.x + cell.getY() * local.y + cell.getZ() * local.z))
                .thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        int broken = 0;
        for (BlockPos cell : order) {
            if (broken >= budget) break;
            BlockState state = ship.state(cell);
            // The helm stays, so a damaged ship can always be flown home; an NPC hull's loot chest stays, so a hard landing keeps the loot.
            if (state.isAir() || spared(ship.kind).test(state)) continue;
            BlockPos at = ship.yard.offset(cell);
            if (!breaks(rules, excessSpeed, state.getDestroySpeed(yard, at))) continue;
            breakCell(server, world, yard, ship, pose, cell, state, direction, drops(ship), ejected);
            broken++;
        }
        if (broken > 0) ShipManager.refresh(server, ship);
        return broken;
    }

    /**
     * Breaks one hull cell, the same way for a crash and a cannon strike: a pod is thrown clear under its balloon instead, and a
     * broken envelope sets off the pop chain. Engines are broken apart as by any other break.
     */
    private static void breakCell(MinecraftServer server, ServerLevel world, ServerLevel yard, Ship ship, ShipPose pose, BlockPos cell,
                                  BlockState state, Vec3 direction, boolean drops, boolean[] ejected) {
        if (state.is(SkydockBlocks.CARGO_POD.get())) { dev.skydock.cargo.PodEntity.eject(world, yard, ship, pose, cell, direction); ejected[0] = true; return; }
        boolean envelope = state.is(SkydockBlocks.ENVELOPES);
        shatter(world, yard, ship, pose, cell, state, drops);
        if (envelope) dev.skydock.part.EnvelopePops.trigger(server, world, ship, cell);
    }

    /**
     * The cells no strike or crash breaks: the helm, and on an NPC hull its chest, the loot chest (every NPC hull has exactly one), so
     * the loot is never shot or crashed away before the crews who sank it can open it.
     */
    static Predicate<BlockState> spared(ShipKind kind) { return spared(kind, s -> s.is(SkydockBlocks.HELM.get())); }
    static Predicate<BlockState> spared(ShipKind kind, Predicate<BlockState> helm) {
        return kind == ShipKind.PLAYER ? helm : helm.or(s -> s.is(net.minecraft.world.level.block.Blocks.CHEST));
    }

    /** How hard a cannon strikes a ship: at most {@code maxCells} cells within {@code radius} of the hit, none harder than {@code maxHardness}. */
    public record StrikeRules(int maxCells, double radius, float maxHardness, boolean drops, boolean ignoreGamerule) {}

    /** Whether a broken cell of {@code ship} drops its block and contents: a player's hull does, an NPC hull never, so pirates cannot be farmed for blocks. */
    static boolean drops(Ship ship) { return ship.kind == ShipKind.PLAYER; }
    /** The strike rules for a shot at {@code ship}: a pirate hull drops nothing and is struck whatever the collision gamerule says. */
    public static StrikeRules strikeRules(Ship ship) {
        return ship.kind == ShipKind.PIRATE ? new StrikeRules(3, 1.5, 4, false, true) : new StrikeRules(3, 1.5, 4, true, false);
    }

    /**
     * The cells one shot takes, in order: within {@code radius} of {@code hit}, nearest first, then deeper along {@code direction}
     * (ship-local), then by y, x and z. A cell {@code absorbs} accepts ends the list (armour takes the shot); a negative hardness is
     * skipped without shielding anything; a cell harder than {@code maxHardness} ends the list without being taken.
     */
    static List<BlockPos> strikeCells(Map<BlockPos, BlockState> blocks, BlockPos hit, Vec3 direction, double radius, int budget,
                                      ToDoubleFunction<BlockState> hardness, float maxHardness, Predicate<BlockState> absorbs) {
        List<BlockPos> result = new ArrayList<>();
        if (budget <= 0) return result;
        int reach = (int) Math.floor(radius);
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos c : BlockPos.betweenClosed(hit.offset(-reach, -reach, -reach), hit.offset(reach, reach, reach))) {
            BlockState s = blocks.get(c);
            if (s != null && !s.isAir() && c.distSqr(hit) <= radius * radius) candidates.add(c.immutable());
        }
        candidates.sort(Comparator.<BlockPos>comparingDouble(c -> c.distSqr(hit))
                .thenComparingDouble(c -> -((c.getX() - hit.getX()) * direction.x + (c.getY() - hit.getY()) * direction.y + (c.getZ() - hit.getZ()) * direction.z))
                .thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        for (BlockPos c : candidates) {
            BlockState s = blocks.get(c);
            if (absorbs.test(s)) { result.add(c); break; }
            double h = hardness.applyAsDouble(s);
            if (h < 0) continue;
            if (h > maxHardness) break;
            result.add(c);
            if (result.size() == budget) break;
        }
        return result;
    }

    /**
     * How hard a cell is to a shot: the helm is -1, skipped without shielding anything; any other unbreakable block (bedrock, a
     * barrier, a datapack's) is the hardest there is, so the walk stops there; everything else is its destroy time.
     */
    static double strikeHardness(BlockState state, Predicate<BlockState> helm) {
        if (helm.test(state)) return -1;
        float destroyTime = state.getBlock().defaultDestroyTime();
        return destroyTime < 0 ? Float.MAX_VALUE : destroyTime;
    }

    /** An armour block that takes a shot as a dent; a datapack's armour without dents is struck by its hardness. */
    private static boolean dentable(BlockState state) { return state.is(SkydockBlocks.ARMOUR) && state.hasProperty(ArmourPlateBlock.DENTS); }

    /**
     * A cannon shot striking {@code cell} of {@code ship}, travelling along {@code direction} (world space). Breaks, ejects or dents
     * the cells {@link #strikeCells} picks and returns how many; the ship's flight is left as it is.
     */
    public static int strike(MinecraftServer server, ServerLevel world, Ship ship, BlockPos cell, Vec3 direction, StrikeRules rules) {
        // A ship moving between berth and shipyard, or whose shipyard is lost, is never broken or woken.
        if (!ShipEdits.editable(ship)) return 0;
        if (!rules.ignoreGamerule() && !world.getGameRules().getBoolean(RULE)) return 0;
        ShipManager.wake(server, ship);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        if (yard == null) return 0;
        ShipPose pose = ship.pose;
        List<BlockPos> cells = strikeCells(ship.blocks, cell, ShipPose.rotate(direction, -pose.yaw()), rules.radius(), rules.maxCells(),
                s -> strikeHardness(s, spared(ship.kind)), rules.maxHardness(),
                ShipDamage::dentable);
        int struck = 0;
        boolean[] ejected = {false};
        boolean cellsChanged = false;
        for (BlockPos c : cells) {
            BlockState state = ship.state(c);
            if (dentable(state)) {
                int dents = ArmourPlateBlock.afterHit(state.getValue(ArmourPlateBlock.DENTS));
                if (dents >= 0) {
                    if (ShipEdits.setStateLater(server, ship, c, state.setValue(ArmourPlateBlock.DENTS, dents))) {
                        Vec3 at = ship.blockToWorld(Vec3.atCenterOf(c));
                        world.playSound(null, at.x, at.y, at.z, SkydockSounds.ARMOUR_DENT.get(), SoundSource.BLOCKS, 1f, .9f + world.random.nextFloat() * .2f);
                        struck++;
                    }
                    continue;
                }
            }
            breakCell(server, world, yard, ship, pose, c, state, direction, rules.drops(), ejected);
            // The hull takes the broken cell at once, so a second shot this tick never strikes (or drops) it again.
            BlockState now = yard.getBlockState(ship.yard.offset(c));
            if (ship.blocks.containsKey(c) && !now.equals(ship.blocks.get(c))) { ship.blocks.put(c, now); cellsChanged = true; }
            struck++;
        }
        if (cellsChanged) ship.revision++;
        if (struck > 0) struckThisTick(ship);
        return struck;
    }

    /**
     * Breaks one hull block the vanilla way in the shipyard, so loot, container contents and popped attachments
     * behave as usual, then carries the dropped items out to where the block was in the world. Without {@code drops} the block
     * and its contents are simply gone, with the same particles and cues.
     */
    private static void shatter(ServerLevel world, ServerLevel yard, Ship ship, ShipPose pose, BlockPos cell, BlockState state, boolean drops) {
        BlockPos at = ship.yard.offset(cell);
        Vec3 center = pose.toWorld(Vec3.atCenterOf(cell).subtract(ship.center()));
        // A burst duct hisses where it stood.
        if (state.is(SkydockBlocks.DUCTS)) ShipCues.ductLeak(world, center);
        if (drops) yard.destroyBlock(at, true);
        else {
            // Nothing drops: the block entity goes first so its contents are not spilled, then the cell is cleared.
            yard.removeBlockEntity(at);
            yard.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), dev.skydock.cargo.PodLoading.FLAGS);
        }
        for (ItemEntity item : yard.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1.5))) {
            ItemEntity moved = new ItemEntity(world, center.x, center.y, center.z, item.getItem().copy());
            moved.setDefaultPickUpDelay();
            world.addFreshEntity(moved);
            item.discard();
        }
        world.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, BlockPos.containing(center), Block.getId(state));
    }

    /** Creatures caught by a moving hull are hurt in proportion to its speed and thrown clear. */
    static void ram(ServerLevel world, Ship ship) {
        CollisionRules rules = MassTable.collision();
        double excess = ship.velocity.length() * 20 - rules.minSpeed();
        if (excess <= 0 || rules.entityDamagePerSpeed() <= 0 || !world.getGameRules().getBoolean(RULE)) return;
        Holder<DamageType> type = world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(STRUCK).orElse(null);
        if (type == null) return;
        ServerPlayer pilot = ShipManager.pilotOnline(world.getServer(), ship);
        for (LivingEntity entity : world.getEntitiesOfClass(LivingEntity.class, ship.hullWorldBounds(), e -> e.isAlive() && !e.isSpectator())) {
            // Crew standing, seated or at the helm move with the hull and are never struck by it.
            if (((ShipAttachmentAccess) entity).skydock$attachment().is(ship.id) || entity.getUUID().equals(ship.pilot) || ship.seated.containsKey(entity.getUUID())) continue;
            if (ShipCollision.shapes(ship, ship.pose, entity.getBoundingBox().inflate(.05)).isEmpty()) continue;
            if (entity.hurt(new DamageSource(type, pilot), (float) (excess * rules.entityDamagePerSpeed()))) {
                Vec3 push = ship.velocity.scale(1.5).add(0, .35, 0);
                entity.push(push.x, push.y, push.z);
                entity.hurtMarked = true;
            }
        }
    }
}
