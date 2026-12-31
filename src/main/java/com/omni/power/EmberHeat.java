package com.omni.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Emberheart furnace lighting (v3.0.0, owner idea), same
 * control pattern as the Storm redstone connection:
 *
 *   Sneak + right-click (empty hand) a furnace / blast
 *   furnace / smoker -> it burns and smelts WITHOUT fuel
 *   while the connection is active. Double-sneak stops it
 *   (the fire then dies out in a few seconds). One furnace
 *   per player; clicking another moves the connection.
 *
 *   Same sneak+right-click also lights a campfire, candle
 *   or candle cake instantly, and ignites TNT (like flint
 *   and steel - careful).
 *
 * How it works honestly: every second the furnace block
 * entity's saved "BurnTime" is topped up through its own NBT
 * (save -> set BurnTime -> load), so vanilla smelting runs
 * with an empty fuel slot. No fake coal is ever inserted,
 * so there is nothing to steal/exploit.
 */
public final class EmberHeat {
    private EmberHeat() {}

    /** BurnTime kept topped up while connected (ticks). */
    public static final int LIT_TICKS = 60;

    private static final class Connection {
        final ServerLevel level;
        final BlockPos furnace;
        Connection(ServerLevel level, BlockPos furnace) {
            this.level = level;
            this.furnace = furnace;
        }
    }

    private static final Map<UUID, Connection> CONNECTIONS =
            new HashMap<>();

    public static boolean isConnected(ServerPlayer player) {
        return CONNECTIONS.containsKey(player.getUUID());
    }

    public static boolean isFurnace(BlockState state) {
        return state.getBlock() instanceof AbstractFurnaceBlock;
    }

    /** Campfire / candle / candle cake that can be lit. */
    public static boolean isLightable(BlockState state) {
        Block b = state.getBlock();
        return b instanceof CampfireBlock
                || b instanceof CandleBlock
                || b instanceof CandleCakeBlock;
    }

    /** Sneak+right-click a furnace: start/move connection. */
    public static void connect(ServerPlayer player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level)) return;
        CONNECTIONS.put(player.getUUID(),
                new Connection(level, pos.immutable()));
        keepLit(level, pos);
        flame(level, pos, true);
        AbilityUtil.sound(player, SoundEvents.FIRECHARGE_USE,
                0.6f, 1.2f);
        player.displayClientMessage(Component.literal(
                "🔥 Furnace connection ON - burns without fuel, "
                        + "double-sneak to stop")
                .withStyle(net.minecraft.ChatFormatting.GOLD), true);
    }

    /** Double-sneak: stop feeding the furnace. */
    public static void disconnect(ServerPlayer player) {
        if (CONNECTIONS.remove(player.getUUID()) == null) return;
        AbilityUtil.sound(player, SoundEvents.FIRE_EXTINGUISH,
                0.5f, 1.3f);
        player.displayClientMessage(Component.literal(
                "🔥 Furnace connection OFF")
                .withStyle(net.minecraft.ChatFormatting.GRAY), true);
    }

    /** Silent cleanup (logout/death/power change). */
    public static void clear(ServerPlayer player) {
        CONNECTIONS.remove(player.getUUID());
    }

    /**
     * While connected: top the furnace up once a second.
     * If the furnace was broken/replaced, connection ends.
     * Called every 20 ticks from ModEvents, staggered.
     */
    public static void tick(ServerPlayer player) {
        Connection conn = CONNECTIONS.get(player.getUUID());
        if (conn == null) return;
        if (!isFurnace(conn.level.getBlockState(conn.furnace))) {
            CONNECTIONS.remove(player.getUUID());
            return;
        }
        keepLit(conn.level, conn.furnace);
        flame(conn.level, conn.furnace, false);
    }

    private static void keepLit(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof AbstractFurnaceBlockEntity furnace)) {
            return;
        }
        CompoundTag tag = furnace.saveWithFullMetadata();
        boolean dirty = false;
        if (tag.getShort("BurnTime") < LIT_TICKS / 2) {
            tag.putShort("BurnTime", (short) LIT_TICKS);
            dirty = true;
        }
        // Vanilla only sets CookTimeTotal when fuel is eaten;
        // without fuel it stays 0 and smelting never finishes.
        if (tag.getShort("CookTimeTotal") <= 0) {
            BlockState st = level.getBlockState(pos);
            int total = st.getBlock() instanceof
                    net.minecraft.world.level.block.BlastFurnaceBlock
                    || st.getBlock() instanceof
                    net.minecraft.world.level.block.SmokerBlock
                    ? 100 : 200;
            tag.putShort("CookTimeTotal", (short) total);
            dirty = true;
        }
        if (dirty) furnace.load(tag);
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(AbstractFurnaceBlock.LIT)
                && !state.getValue(AbstractFurnaceBlock.LIT)) {
            level.setBlock(pos, state.setValue(
                    AbstractFurnaceBlock.LIT, true), 3);
            // setBlock may swap the block entity; re-fetch.
            be = level.getBlockEntity(pos);
            if (be != null) be.setChanged();
        } else {
            furnace.setChanged();
        }
    }

    /** Sneak+right-click campfire/candle: light it. */
    public static boolean light(ServerPlayer player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        Block b = state.getBlock();
        BlockState lit = null;
        if (b instanceof CampfireBlock
                && !state.getValue(CampfireBlock.LIT)) {
            lit = state.setValue(CampfireBlock.LIT, true);
        } else if (b instanceof CandleBlock
                && !state.getValue(CandleBlock.LIT)) {
            lit = state.setValue(CandleBlock.LIT, true);
        } else if (b instanceof CandleCakeBlock
                && !state.getValue(CandleCakeBlock.LIT)) {
            lit = state.setValue(CandleCakeBlock.LIT, true);
        }
        if (lit == null) return false;
        level.setBlock(pos, lit, 3);
        flame(level, pos, true);
        AbilityUtil.sound(player, SoundEvents.FLINTANDSTEEL_USE,
                0.7f, 1.1f);
        return true;
    }

    /**
     * Sneak+right-click toggle (v3.3.0): lit campfire /
     * candle / candle cake -> extinguish; unlit -> light.
     * Returns true if handled.
     */
    public static boolean toggleLight(ServerPlayer player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        BlockState state = level.getBlockState(pos);
        Block b = state.getBlock();
        BlockState next = null;
        boolean wasLit = false;
        if (b instanceof CampfireBlock) {
            wasLit = state.getValue(CampfireBlock.LIT);
            next = state.setValue(CampfireBlock.LIT, !wasLit);
        } else if (b instanceof CandleBlock) {
            wasLit = state.getValue(CandleBlock.LIT);
            next = state.setValue(CandleBlock.LIT, !wasLit);
        } else if (b instanceof CandleCakeBlock) {
            wasLit = state.getValue(CandleCakeBlock.LIT);
            next = state.setValue(CandleCakeBlock.LIT, !wasLit);
        }
        if (next == null) return false;
        // Dev66: old extinguish way removed - sneak+
        // right-click only LIGHTS. Extinguish is aim+sneak.
        if (wasLit) return false;
        level.setBlock(pos, next, 3);
        if (wasLit) {
            com.omni.power.Fx.burst(level, ParticleTypes.LARGE_SMOKE, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5), 12, 0.3, 0.03);
            AbilityUtil.sound(player, SoundEvents.FIRE_EXTINGUISH,
                    0.8f, 1.0f);
            player.displayClientMessage(Component.literal(
                    "🔥 Extinguished").withStyle(
                    net.minecraft.ChatFormatting.GRAY), true);
        } else {
            flame(level, pos, true);
            AbilityUtil.sound(player, SoundEvents.FLINTANDSTEEL_USE,
                    0.7f, 1.1f);
            player.displayClientMessage(Component.literal(
                    "🔥 Lit").withStyle(
                    net.minecraft.ChatFormatting.GOLD), true);
        }
        return true;
    }

    /**
     * Sneak+right-click aimed FIRE block (within 6 blocks
     * along the look ray; fire has no collision so we step
     * the ray manually): extinguish it. Also handles a lit
     * furnace: stops its connection + puts it out.
     * Returns true if handled.
     */
    public static boolean extinguishAimed(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        net.minecraft.world.phys.Vec3 look = player.getLookAngle();
        for (double t = 0.5; t <= 6.0; t += 0.25) {
            BlockPos pos = BlockPos.containing(eye.add(look.scale(t)));
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof
                    net.minecraft.world.level.block.BaseFireBlock) {
                level.setBlock(pos,
                        net.minecraft.world.level.block.Blocks.AIR
                                .defaultBlockState(), 11);
                com.omni.power.Fx.burst(level, ParticleTypes.LARGE_SMOKE, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), 14, 0.35, 0.03);
                AbilityUtil.sound(player, SoundEvents.FIRE_EXTINGUISH,
                        0.9f, 0.9f);
                player.displayClientMessage(Component.literal(
                        "🔥 Fire extinguished").withStyle(
                        net.minecraft.ChatFormatting.GRAY), true);
                return true;
            }
        }
        return false;
    }

    /** Lit furnace sneak+right-click: stop + extinguish.
     *  Returns true if it was lit/connected (handled). */
    public static boolean extinguishFurnace(ServerPlayer player,
                                            BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        BlockState state = level.getBlockState(pos);
        if (!isFurnace(state)) return false;
        boolean lit = state.hasProperty(AbstractFurnaceBlock.LIT)
                && state.getValue(AbstractFurnaceBlock.LIT);
        Connection conn = CONNECTIONS.get(player.getUUID());
        boolean mine = conn != null && conn.furnace.equals(pos);
        if (!lit && !mine) return false;
        if (mine) CONNECTIONS.remove(player.getUUID());
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof AbstractFurnaceBlockEntity furnace) {
            CompoundTag tag = furnace.saveWithFullMetadata();
            tag.putShort("BurnTime", (short) 0);
            furnace.load(tag);
            furnace.setChanged();
        }
        if (lit) {
            level.setBlock(pos, state.setValue(
                    AbstractFurnaceBlock.LIT, false), 3);
        }
        com.omni.power.Fx.burst(level, ParticleTypes.LARGE_SMOKE, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5), 12, 0.3, 0.03);
        AbilityUtil.sound(player, SoundEvents.FIRE_EXTINGUISH, 0.8f, 1.0f);
        player.displayClientMessage(Component.literal(
                "🔥 Furnace extinguished").withStyle(
                net.minecraft.ChatFormatting.GRAY), true);
        return true;
    }

    /** Dev66 PYREHEART: aim + sneak extinguishes fire
     *  aimed at (entity on fire, fire block, lit
     *  campfire/candle/furnace) within 16 blocks. No
     *  click. Called every 4 ticks while sneaking. */
    public static boolean aimSneakExtinguish(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        // Entity aimed at, on fire.
        var target = AbilityUtil.targetEntity(player, 16);
        if (target != null && target.isOnFire()) {
            target.clearFire();
            com.omni.power.Fx.burst(level, ParticleTypes.LARGE_SMOKE, new net.minecraft.world.phys.Vec3(target.getX(), target.getY() + 1.0, target.getZ()), 14, 0.35, 0.03);
            AbilityUtil.sound(player,
                    SoundEvents.FIRE_EXTINGUISH, 0.9f, 0.9f);
            player.displayClientMessage(Component.literal(
                    "🔥 Fire extinguished").withStyle(
                    net.minecraft.ChatFormatting.GRAY), true);
            return true;
        }
        // Fire / lit block along the aim ray.
        net.minecraft.world.phys.Vec3 eye =
                player.getEyePosition();
        net.minecraft.world.phys.Vec3 look =
                player.getLookAngle();
        BlockPos last = null;
        for (double t = 0.5; t <= 16.0; t += 0.25) {
            BlockPos pos = BlockPos.containing(
                    eye.add(look.scale(t)));
            if (pos.equals(last)) continue;
            last = pos;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof
                    net.minecraft.world.level.block
                            .BaseFireBlock) {
                level.setBlock(pos, net.minecraft.world.level
                        .block.Blocks.AIR.defaultBlockState(), 11);
                smokeMsg(player, level, pos);
                return true;
            }
            if (isFurnace(state) && state.hasProperty(
                    AbstractFurnaceBlock.LIT)
                    && state.getValue(AbstractFurnaceBlock.LIT)) {
                return extinguishFurnace(player, pos);
            }
            Block b = state.getBlock();
            if ((b instanceof CampfireBlock
                    && state.getValue(CampfireBlock.LIT))
                    || (b instanceof CandleBlock
                    && state.getValue(CandleBlock.LIT))
                    || (b instanceof CandleCakeBlock
                    && state.getValue(CandleCakeBlock.LIT))) {
                BlockState off = b instanceof CampfireBlock
                        ? state.setValue(CampfireBlock.LIT, false)
                        : b instanceof CandleBlock
                        ? state.setValue(CandleBlock.LIT, false)
                        : state.setValue(CandleCakeBlock.LIT,
                                false);
                level.setBlock(pos, off, 3);
                smokeMsg(player, level, pos);
                return true;
            }
            // Solid block stops the ray (fire behind a wall
            // is not aimed at).
            if (!state.isAir() && !state.getCollisionShape(
                    level, pos).isEmpty()) {
                return false;
            }
        }
        return false;
    }

    private static void smokeMsg(ServerPlayer player,
                                 ServerLevel level, BlockPos pos) {
        com.omni.power.Fx.burst(level, ParticleTypes.LARGE_SMOKE, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5), 14, 0.35, 0.03);
        AbilityUtil.sound(player, SoundEvents.FIRE_EXTINGUISH,
                0.9f, 0.9f);
        player.displayClientMessage(Component.literal(
                "🔥 Fire extinguished").withStyle(
                net.minecraft.ChatFormatting.GRAY), true);
    }

    /** Sneak+right-click TNT: ignite it (flint-and-steel rules). */
    public static void igniteTnt(ServerPlayer player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level)) return;
        TntBlock.explode(level, pos);
        level.setBlock(pos,
                net.minecraft.world.level.block.Blocks.AIR
                        .defaultBlockState(), 11);
        flame(level, pos, true);
        AbilityUtil.sound(player, SoundEvents.FLINTANDSTEEL_USE,
                0.8f, 1.0f);
    }

    /** Small flame puff, no swarm. */
    private static void flame(ServerLevel level, BlockPos pos,
                              boolean burst) {
        com.omni.power.Fx.burst(level, ParticleTypes.FLAME, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5), burst ? 10 : 2, 0.3, 0.02);
        if (burst) {
            com.omni.power.Fx.burst(level, ParticleTypes.LAVA, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5), 3, 0.25, 0.0);
        }
    }
}
