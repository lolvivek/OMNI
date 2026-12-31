package com.omni.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * TITANFIST double-sneak earthbender path (dev44):
 * stone/earth blocks in the 6-long corridor in front of
 * you (2 wide x 3 high, inside a 6x6 area) slide aside
 * with a falling-block animation, opening a path for 7s,
 * then restore exactly. No drops, no dupe, ores /
 * containers / bedrock / obsidian never move.
 */
public final class EarthPath {
    private EarthPath() {}

    public static final int DEPTH = 6;
    public static final int RESTORE_TICKS = 140; // 7s
    public static final int COOLDOWN_TICKS = 160; // 8s
    public static final float STAMINA_COST = 12f;

    private static final Map<UUID, Long> LAST = new HashMap<>();

    /** Pure: earth/stone blocks that may slide. */
    public static boolean isEarth(String descriptionId) {
        if (descriptionId == null) return false;
        String id = descriptionId;
        if (id.contains("_ore") || id.contains("bedrock")
                || id.contains("obsidian") || id.contains("chest")
                || id.contains("furnace") || id.contains("spawner")) {
            return false;
        }
        return id.contains("stone") || id.contains("dirt")
                || id.contains("grass_block") || id.contains("gravel")
                || id.contains("sand") || id.contains("deepslate")
                || id.contains("cobble") || id.contains("andesite")
                || id.contains("diorite") || id.contains("granite")
                || id.contains("tuff") || id.contains("calcite")
                || id.contains("mud") || id.contains("clay")
                || id.contains("podzol") || id.contains("mycelium")
                || id.contains("terracotta") || id.contains("basalt")
                || id.contains("blackstone") || id.contains("netherrack")
                || id.contains("end_stone");
    }

    public static void open(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        long last = LAST.getOrDefault(player.getUUID(), -9999L);
        if (now - last < COOLDOWN_TICKS) {
            player.displayClientMessage(Component.literal(
                    "Earth path cooldown "
                            + ((COOLDOWN_TICKS - (now - last) + 19) / 20)
                            + "s"), true);
            return;
        }
        boolean[] paid = {false};
        com.omni.capability.OmniCapability.get(player).ifPresent(d -> {
            if ("stonefist".equals(d.powerId)
                    && d.stamina >= STAMINA_COST) {
                d.stamina -= STAMINA_COST;
                paid[0] = true;
            }
        });
        if (!paid[0]) return;
        LAST.put(player.getUUID(), now);
        com.omni.event.OmniLogic.sync(player);

        Direction facing = player.getDirection();
        Direction side = facing.getClockWise();
        BlockPos feet = player.blockPosition();
        List<BlockPos> removedPos = new ArrayList<>();
        List<BlockState> removedState = new ArrayList<>();
        for (int depth = 1; depth <= DEPTH; depth++) {
            for (int w = 0; w <= 1; w++) {
                for (int h = 0; h < 3; h++) {
                    BlockPos pos = feet.relative(facing, depth)
                            .relative(side, w).above(h);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()
                            || level.getBlockEntity(pos) != null
                            || !isEarth(state.getBlock()
                                    .getDescriptionId())) {
                        continue;
                    }
                    removedPos.add(pos.immutable());
                    removedState.add(state);
                    TempBlocks.register(level, pos, state);
                }
            }
        }
        if (removedPos.isEmpty()) {
            player.displayClientMessage(Component.literal(
                    "No earth ahead to move"), true);
            return;
        }
        // Slide aside row by row (animation), no drops.
        for (int i = 0; i < removedPos.size(); i++) {
            BlockPos pos = removedPos.get(i);
            BlockState state = removedState.get(i);
            int delay = (i / 6) * 2;
            Direction slide = (i % 2 == 0) ? side : side.getOpposite();
            Fx.schedule(level, delay, () -> {
                if (!level.getBlockState(pos).is(state.getBlock())) {
                    return;
                }
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), 8, 0.35, 0.05);
                FallingBlockEntity falling = FallingBlockEntity
                        .fall(level, pos, state);
                falling.disableDrop();
                falling.setNoGravity(true);
                falling.setDeltaMovement(
                        slide.getStepX() * 0.22, 0,
                        slide.getStepZ() * 0.22);
                Fx.schedule(level, 10, falling::discard);
            });
        }
        // Restore exactly, only into air (never crush/replace).
        Fx.schedule(level, RESTORE_TICKS, () -> {
            for (int i = 0; i < removedPos.size(); i++) {
                BlockPos pos = removedPos.get(i);
                if (level.getBlockState(pos).isAir()) {
                    level.setBlock(pos, removedState.get(i), 3);
                    com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), 4, 0.3, 0.03);
                }
            }
            AbilityUtil.sound(player, SoundEvents.STONE_PLACE,
                    0.8f, 0.6f);
        });
        AbilityUtil.sound(player, SoundEvents.STONE_BREAK, 0.9f, 0.55f);
        AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE,
                0.3f, 0.5f);
        Fx.shake(player, 0.6f, 0.02f, 8);
        player.displayClientMessage(Component.literal(
                "⛰ Earth path opened - restores in 7s")
                .withStyle(net.minecraft.ChatFormatting.GOLD), true);
    }
}
