package com.omni.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stonefist earth-sink / earth-travel passive (v3.0.0,
 * owner earthbender idea; travel v3.0.2): sneak + jump.
 * Aim DOWN at earth: a pit sinks open (radius ~2) - drop in.
 * Aim FORWARD underground: a 3-high, 3-wide tunnel sinks
 * open ahead (floor kept) - walk through it, repeat to
 * travel. Aim UP-FORWARD: the tunnel staircases up - jump
 * up the steps to emerge. Aim almost STRAIGHT UP: ceiling
 * sinks and the earth lifts you. NO drops. TEMPORARY
 * terrain: originals come back exactly (pit ~5s, tunnel
 * ~8s, sealing behind you). Restore waits while an entity
 * stands in a cell - nobody is pushed out or suffocated.
 *
 * Only NATURAL earth sinks (dirt/grass/stone/gravel/sand/
 * deepslate/...). Crafted/placed building blocks NEVER sink
 * (v3.0.1 owner fix: stone bricks, cobblestone, sandstone,
 * terracotta, farmland, dirt paths... stay - no base raiding
 * through crafted walls). Ores and minerals NEVER sink (all
 * ore blocks incl. deepslate ores, ancient debris), and
 * neither do bedrock, obsidian, containers, portals,
 * spawners or valuables - they are simply not on the list.
 * Small stamina cost + cooldown anti-spam, respects the
 * mobGriefing game rule.
 *
 * Sink animation: removed blocks with space below become
 * falling-block entities sliding down (no gravity, slow),
 * discarded after 8 ticks with dirt debris - they never
 * land, place, or drop.
 */
public final class EarthSink {
    private EarthSink() {}

    public static final float STAMINA_COST = 12f;
    public static final long COOLDOWN_TICKS = 40; // 2s
    public static final int RADIUS = 2;
    public static final int MAX_BLOCKS = 48;
    public static final double AIM_RANGE = 7.0;
    /** Sunk blocks restore after this long (owner: temporary). */
    public static final int RESTORE_TICKS = 100; // 5s
    /** Occupied-cell restore retries before pushing up. */
    public static final int MAX_RESTORE_DELAYS = 5;
    /** Tunnel mode (v3.0.2 earth travel). */
    public static final int TUNNEL_LENGTH = 5;
    public static final int TUNNEL_RESTORE_TICKS = 160; // 8s
    public static final long TUNNEL_COOLDOWN_TICKS = 20; // 1s
    public static final float TUNNEL_STAMINA_COST = 10f;

    /** Which shape sneak+jump makes, from look pitch.
     *  Minecraft pitch: +90 = looking straight down. */
    public enum Mode { PIT, TUNNEL, SHAFT_UP }

    /** Pure: pitch -> mode. Down = pit, up = ceiling shaft,
     *  everything between = forward tunnel (slope follows
     *  pitch, so up-forward staircases out). */
    public static Mode modeForPitch(float pitch) {
        if (pitch > 35f) return Mode.PIT;
        if (pitch < -60f) return Mode.SHAFT_UP;
        return Mode.TUNNEL;
    }

    /** Pure: tunnel rise per block, from pitch (-1..1). */
    public static double slopeForPitch(float pitch) {
        double slope = -Math.tan(Math.toRadians(pitch));
        return Math.max(-1.0, Math.min(1.0, slope));
    }

    /**
     * Pure: tunnel cell offsets from the player's feet block.
     * Length TUNNEL_LENGTH ahead in facing (dx,dz), 3 wide,
     * 3 high, floor block under each column NEVER included.
     * Column i sits round((i-1)*slope) above feet level, so an
     * up-forward aim makes climbable steps and a down-forward
     * aim descends.
     */
    public static List<int[]> tunnelOffsets(int dx, int dz,
                                            double slope) {
        List<int[]> out = new ArrayList<>();
        int px = dz, pz = dx; // perpendicular
        for (int i = 1; i <= TUNNEL_LENGTH; i++) {
            // First column at feet level (walk-in entry),
            // then steps rise/fall with the slope.
            int dy = (int) Math.round((i - 1) * slope);
            for (int w = -1; w <= 1; w++) {
                for (int h = 0; h <= 2; h++) { // 3 high: jump headroom on stairs
                    out.add(new int[]{dx * i + px * w,
                            dy + h, dz * i + pz * w});
                }
            }
        }
        return out;
    }

    /** Pure: ceiling-shaft offsets above the feet block. */
    public static List<int[]> shaftOffsets() {
        List<int[]> out = new ArrayList<>();
        for (int dy = 2; dy <= 5; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    out.add(new int[]{dx, dy, dz});
                }
            }
        }
        return out;
    }

    /**
     * NATURAL terrain earth only (v3.0.1). Crafted/placed
     * building blocks are deliberately absent: cobblestone,
     * cobbled deepslate, stone bricks, sandstone, terracotta
     * (incl. coloured), farmland, dirt paths etc. stay, so a
     * Stone player cannot sink through a crafted base wall.
     * Dirt/stone terrain still sinks (earthbender counters
     * earth); obsidian stays safe as before.
     */
    private static final Set<String> EARTH = Set.of(
            "minecraft:dirt", "minecraft:grass_block",
            "minecraft:coarse_dirt", "minecraft:rooted_dirt",
            "minecraft:podzol", "minecraft:mycelium",
            "minecraft:stone", "minecraft:gravel",
            "minecraft:sand", "minecraft:red_sand",
            "minecraft:deepslate", "minecraft:granite",
            "minecraft:diorite", "minecraft:andesite",
            "minecraft:tuff", "minecraft:calcite",
            "minecraft:dripstone_block", "minecraft:clay",
            "minecraft:mud", "minecraft:moss_block",
            "minecraft:snow_block");

    /** Pure: may this block id sink? Ores/valuables = no. */
    public static boolean isEarthName(String id) {
        return id != null && EARTH.contains(id);
    }

    public static boolean isEarth(BlockState state) {
        var key = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return key != null && isEarthName(key.toString());
    }

    /** Pure: sphere offsets for the sink radius. */
    public static List<int[]> offsets(int radius) {
        List<int[]> out = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz
                            <= radius * radius + 0.99) {
                        out.add(new int[]{dx, dy, dz});
                    }
                }
            }
        }
        return out;
    }

    private static final Map<UUID, Long> LAST_USE = new HashMap<>();

    /** Sneak+jump handler entry (ModEvents LivingJumpEvent). */
    public static void trySink(ServerPlayer player,
                               com.omni.capability.OmniData data) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (!level.getGameRules().getBoolean(
                GameRules.RULE_MOBGRIEFING)) return;
        // Spawn protection: no earth sinking near world spawn.
        var spawnPos = level.getSharedSpawnPos();
        if (com.omni.OmniConfig.inSpawnProtection(
                player.getX(), player.getZ(),
                spawnPos.getX(), spawnPos.getZ(),
                com.omni.OmniConfig.spawnProtection())) return;
        long now = level.getGameTime();
        Mode mode = modeForPitch(player.getXRot());
        long cooldown = mode == Mode.TUNNEL
                ? TUNNEL_COOLDOWN_TICKS : COOLDOWN_TICKS;
        Long last = LAST_USE.get(player.getUUID());
        if (last != null && now - last < cooldown) return;
        float cost = mode == Mode.TUNNEL
                ? TUNNEL_STAMINA_COST : STAMINA_COST;
        // Pick the shape's cells for this mode.
        List<BlockPos> cells = new ArrayList<>();
        if (mode == Mode.PIT) {
            BlockPos aim = AbilityUtil.targetBlock(
                    player, AIM_RANGE);
            if (!isEarth(level.getBlockState(aim))) return;
            for (int[] o : offsets(RADIUS)) {
                cells.add(aim.offset(o[0], o[1], o[2]));
            }
        } else if (mode == Mode.SHAFT_UP) {
            BlockPos feet = player.blockPosition();
            for (int[] o : shaftOffsets()) {
                cells.add(feet.offset(o[0], o[1], o[2]));
            }
        } else { // TUNNEL ahead in facing, slope from pitch
            var dir = player.getDirection();
            BlockPos feet = player.blockPosition();
            for (int[] o : tunnelOffsets(dir.getStepX(),
                    dir.getStepZ(),
                    slopeForPitch(player.getXRot()))) {
                cells.add(feet.offset(o[0], o[1], o[2]));
            }
        }
        // Collect the natural-earth blocks in the shape.
        List<BlockPos> targets = new ArrayList<>();
        Set<BlockPos> targetSet = new HashSet<>();
        for (BlockPos pos : cells) {
            BlockState state = level.getBlockState(pos);
            if (isEarth(state)
                    && level.getBlockEntity(pos) == null
                    // Per-cell spawn protection (dev12): a
                    // tunnel cannot sink into protected spawn.
                    && UltDestruction.allowedAt(level, pos)
                    && targets.size() < MAX_BLOCKS
                    && targetSet.add(pos.immutable())) {
                targets.add(pos.immutable());
            }
        }
        // Tunnel/shaft need real earth ahead/above, so sneak+
        // jump in open air does nothing.
        if (targets.isEmpty()
                || (mode != Mode.PIT && targets.size() < 4)) {
            return;
        }
        if (data.stamina < cost) {
            player.displayClientMessage(Component.literal(
                    "Not enough stamina to sink earth")
                    .withStyle(net.minecraft.ChatFormatting.RED),
                    true);
            return;
        }
        data.stamina -= cost;
        LAST_USE.put(player.getUUID(), now);
        com.omni.event.OmniLogic.sync(player);
        // Remember originals for the temporary restore.
        List<BlockPos> removedPos = new ArrayList<>();
        List<BlockState> removedState = new ArrayList<>();
        int topY = Integer.MIN_VALUE;
        for (BlockPos pos : targets) {
            removedPos.add(pos);
            removedState.add(level.getBlockState(pos));
            TempBlocks.register(level, pos,
                    level.getBlockState(pos));
            topY = Math.max(topY, pos.getY());
        }
        final int restoreTopY = topY;
        int restoreTicks = mode == Mode.TUNNEL
                ? TUNNEL_RESTORE_TICKS : RESTORE_TICKS;
        Fx.schedule(level, restoreTicks, () -> restore(
                level, removedPos, removedState, restoreTopY, 0));
        // Remove + sink animation + debris. No drops ever.
        for (BlockPos pos : targets) {
            BlockState state = level.getBlockState(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), 6, 0.35, 0.05);
            boolean spaceBelow = targetSet.contains(pos.below())
                    || level.getBlockState(pos.below()).isAir();
            if (spaceBelow) {
                FallingBlockEntity falling = FallingBlockEntity
                        .fall(level, pos, state);
                falling.disableDrop();
                falling.setNoGravity(true);
                falling.setDeltaMovement(0, -0.09, 0);
                Fx.schedule(level, 8, falling::discard);
            }
        }
        if (mode == Mode.SHAFT_UP) {
            // The earth lifts you into the opened shaft.
            player.setDeltaMovement(player.getDeltaMovement()
                    .x, 0.62, player.getDeltaMovement().z);
            player.hurtMarked = true;
            player.resetFallDistance();
        }
        AbilityUtil.sound(player, SoundEvents.STONE_BREAK,
                0.9f, 0.6f);
        AbilityUtil.sound(player,
                SoundEvents.GENERIC_EXPLODE, 0.35f, 0.5f);
        Fx.shake(player, 0.7f, 0.02f, 8);
    }

    /**
     * Put the original blocks back exactly. Cells someone
     * built in meanwhile are left alone. Occupied cells wait
     * (retry every second); after MAX_RESTORE_DELAYS the
     * entity is pushed up on top so nobody suffocates.
     */
    private static void restore(ServerLevel level,
                                List<BlockPos> positions,
                                List<BlockState> states,
                                int topY, int delay) {
        List<BlockPos> waitingPos = new ArrayList<>();
        List<BlockState> waitingState = new ArrayList<>();
        // Bottom-up so the terrain rebuilds sensibly.
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < positions.size(); i++) order.add(i);
        order.sort((a, b) -> Integer.compare(
                positions.get(a).getY(), positions.get(b).getY()));
        for (int i : order) {
            BlockPos pos = positions.get(i);
            if (!level.isLoaded(pos)) {
                waitingPos.add(pos);
                waitingState.add(states.get(i));
                continue;
            }
            BlockState current = level.getBlockState(pos);
            if (!current.isAir() && !current.canBeReplaced()) {
                TempBlocks.unregister(level, pos);
                continue; // someone built here - leave it
            }
            var occupants = level.getEntities(
                    (net.minecraft.world.entity.Entity) null,
                    new net.minecraft.world.phys.AABB(pos),
                    e -> e instanceof net.minecraft.world.entity
                            .LivingEntity && e.isAlive());
            if (!occupants.isEmpty()) {
                // Someone is in this cell (e.g. the Stonefist
                // player travelling through their own tunnel):
                // WAIT, never push/teleport them out and never
                // suffocate (v3.0.2 - the old push-up rescue
                // ejected earth-travellers to the surface).
                // The block seals ~1s after the cell empties;
                // if it stays occupied ~70s the hole is left.
                if (delay < 70) {
                    waitingPos.add(pos);
                    waitingState.add(states.get(i));
                }
                continue;
            }
            level.setBlock(pos, states.get(i), 3);
            TempBlocks.unregister(level, pos);
            com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), 4, 0.3, 0.04);
        }
        if (!waitingPos.isEmpty() && delay < 70) {
            Fx.schedule(level, 20, () -> restore(level,
                    waitingPos, waitingState, topY, delay + 1));
        }
    }
}
