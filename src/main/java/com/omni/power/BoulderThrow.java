package com.omni.power;

import com.omni.capability.OmniCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Boulder Throw rework (v2.2.0, server-side manager).
 *
 * Aim at a block and cast: Stonefist RIPS that actual block out of
 * the world (real block state/texture as a falling-block entity),
 * it floats beside/above your hand following you (hover bob +
 * aim-indicator dust line), LEFT CLICK (attack button) throws it
 * toward your crosshair - no extra stamina. Cast again while
 * floating = drop/cancel with HALF the stamina refunded.
 * Sneak = rip a 2x2 chunk (4 blocks), same float + left-click.
 * No valid block aimed = pull stone from the ground (cobble).
 *
 * Anti-grief: unbreakable blocks, anything with a block entity
 * (chests, spawners, furnaces...), a deny list, and blocks harder
 * than your mastery allows can NOT be ripped. The hole left behind
 * is real - that's the fun - so server owners should read
 * docs/SERVER.md. Block breaks on impact, no item drop (no duping).
 */
public final class BoulderThrow {
    private BoulderThrow() {}

    /** Blocks that can never be ripped, whatever their hardness. */
    private static final java.util.Set<Block> DENY = java.util.Set.of(
            Blocks.BEDROCK, Blocks.BARRIER, Blocks.COMMAND_BLOCK,
            Blocks.CHAIN_COMMAND_BLOCK, Blocks.REPEATING_COMMAND_BLOCK,
            Blocks.STRUCTURE_BLOCK, Blocks.JIGSAW, Blocks.END_PORTAL_FRAME,
            Blocks.END_PORTAL, Blocks.NETHER_PORTAL, Blocks.SPAWNER,
            Blocks.REINFORCED_DEEPSLATE, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN,
            Blocks.ANCIENT_DEBRIS, Blocks.NETHERITE_BLOCK, Blocks.BEACON,
            Blocks.CONDUIT, Blocks.ENCHANTING_TABLE, Blocks.ENDER_CHEST,
            Blocks.RESPAWN_ANCHOR, Blocks.LODESTONE);

    private static final class Held {
        final ServerPlayer caster;
        final List<FallingBlockEntity> blocks = new ArrayList<>();
        final boolean chunk;
        final float scale;
        final long expiryTick;
        boolean thrown = false;
        long thrownAt = 0;
        float paidCost = 0f;
        Held(ServerPlayer caster, boolean chunk, float scale, long now) {
            this.caster = caster;
            this.chunk = chunk;
            this.scale = scale;
            this.expiryTick = now + 120; // auto-throw after 6s
        }
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();

    public static boolean isHolding(ServerPlayer player) {
        Held h = HELD.get(player.getUUID());
        return h != null && !h.thrown;
    }

    /** Hardness you can rip grows with mastery (stone 1.5, deepslate 3, iron block 5). */
    public static float maxHardness(int mastery) {
        return com.omni.capability.OmniData.boulderMaxHardness(mastery);
    }

    private static boolean rippable(ServerLevel level, BlockPos pos, int mastery) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || DENY.contains(state.getBlock())) return false;
        if (level.getBlockEntity(pos) != null) return false; // containers etc.
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0 && hardness <= maxHardness(mastery);
    }

    /** Cast entry (stamina already paid; refunded if somehow nothing). */
    public static void cast(ServerPlayer player, float scale, int mastery) {
        if (!(player.level() instanceof ServerLevel level)) return;
        boolean chunk = player.isShiftKeyDown();
        // Raycast for the aimed block.
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(12));
        BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        List<BlockPos> positions = new ArrayList<>();
        List<BlockState> states = new ArrayList<>();
        if (hit.getType() == HitResult.Type.BLOCK
                && rippable(level, hit.getBlockPos(), mastery)) {
            BlockPos origin = hit.getBlockPos();
            positions.add(origin);
            if (chunk) {
                // 2x2 in the plane facing the player (right + up).
                Vec3 look = player.getLookAngle();
                BlockPos right = Math.abs(look.x) > Math.abs(look.z)
                        ? new BlockPos(0, 0, look.x > 0 ? -1 : 1)
                        : new BlockPos(look.z > 0 ? 1 : -1, 0, 0);
                for (BlockPos p : List.of(origin.offset(right),
                        origin.above(), origin.above().offset(right))) {
                    if (rippable(level, p, mastery)) positions.add(p);
                }
            }
        }
        boolean fallback = positions.isEmpty();
        if (fallback) {
            // Pull stone from the ground: cobblestone, no hole.
            states.add(Blocks.COBBLESTONE.defaultBlockState());
            if (chunk) {
                states.add(Blocks.STONE.defaultBlockState());
                states.add(Blocks.COBBLESTONE.defaultBlockState());
                states.add(Blocks.STONE.defaultBlockState());
            }
        } else {
            for (BlockPos pos : positions) {
                states.add(level.getBlockState(pos));
            }
            // Rip them out for real (hole stays). No drops.
            for (BlockPos pos : positions) {
                BlockState state = level.getBlockState(pos);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        40, 0.4, 0.4, 0.4, 0.12);
                level.removeBlock(pos, false);
            }
            AbilityUtil.sound(player, SoundEvents.STONE_BREAK, 1.2f, 0.6f);
            AbilityUtil.sound(player, SoundEvents.GRINDSTONE_USE, 0.8f, 0.7f);
        }
        // Strength = carry weight: boulder damage scales with it.
        float[] str = {1f};
        com.omni.capability.OmniCapability.get(player)
                .ifPresent(d -> str[0] = d.strengthMul());
        Held held = new Held(player, chunk, scale * str[0],
                level.getGameTime());
        Vec3 spawnBase = hoverBase(player);
        for (int i = 0; i < states.size(); i++) {
            FallingBlockEntity block = FallingBlockEntity.fall(level,
                    BlockPos.containing(spawnBase), states.get(i));
            block.setNoGravity(true);
            block.setDeltaMovement(Vec3.ZERO);
            block.dropItem = false;      // breaks on impact, no duping
            block.disableDrop();
            block.setHurtsEntities(0f, 0); // we do our own balanced damage
            block.time = 1;
            held.blocks.add(block);
        }
        held.paidCost = com.omni.event.OmniLogic.lastPaidCost;
        HELD.put(player.getUUID(), held);
        Fx.flash(level, spawnBase, 0xC98A3D, Fx.tier(mastery));
        Fx.burst(level, ParticleTypes.CLOUD, spawnBase, 16, 0.5, 0.05);
        player.displayClientMessage(Component.literal(fallback
                ? "🪨 Stone floating! LEFT CLICK to throw, cast again to drop"
                : "🪨 Ripped " + states.size() + " block(s) out! "
                        + "LEFT CLICK to throw, cast again to drop"
                        + (chunk ? "" : "  (sneak+cast = 2x2 chunk)"))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
    }

    /** Float beside/above the right hand, following the player. */
    private static Vec3 hoverBase(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        return player.getEyePosition()
                .add(look.scale(2.1))
                .add(side.scale(0.95))   // beside the hand
                .add(0, 0.55, 0);        // above the hand
    }

    /** Half the pickup cost back on cancel. Pure for tests. */
    public static float cancelRefund(float paidCost) {
        return com.omni.capability.OmniData.cancelRefund(paidCost);
    }

    /** LEFT CLICK while floating: throw toward crosshair.
     *  Free - stamina was paid once at pickup. */
    public static void throwHeld(ServerPlayer player) {
        Held held = HELD.get(player.getUUID());
        if (held == null || held.thrown) return;
        // Punch-throw body animation for everyone watching.
        com.omni.network.ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor
                        .TRACKING_ENTITY_AND_SELF.with(() -> player),
                new com.omni.network.CastAnimPacket(player.getId(),
                        com.omni.power.CastType.PUNCH, "Boulder Throw"));
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        doThrow(held, false);
    }

    /** Cast again while floating: drop it, half stamina back. */
    public static void cancelDrop(ServerPlayer player) {
        Held held = HELD.remove(player.getUUID());
        if (held == null || held.thrown) return;
        for (FallingBlockEntity block : held.blocks) {
            if (block.isRemoved()) continue;
            block.setNoGravity(false);
            block.setDeltaMovement(0, -0.15, 0);
            block.hurtMarked = true;
            block.dropItem = false;
            block.disableDrop();
            // Breaks harmlessly on landing (no damage, no drop).
            Fx.schedule((ServerLevel) player.level(), 40, () -> {
                if (!block.isRemoved()) block.discard();
            });
        }
        float refund = cancelRefund(held.paidCost);
        OmniCapability.get(player).ifPresent(d -> {
            d.stamina = com.omni.capability.OmniData.refundedStamina(
                    d.stamina, d.maxStamina(), refund);
            d.grabCooldownEnd = Math.max(d.grabCooldownEnd,
                    player.level().getGameTime() + 20); // 1s recast gate
            com.omni.event.OmniLogic.sync(player);
        });
        AbilityUtil.sound(player, SoundEvents.STONE_BREAK, 0.8f, 0.7f);
        player.displayClientMessage(Component.literal(
                "🪨 Boulder dropped (+" + (int) refund + " stamina back)")
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static void doThrow(Held held, boolean auto) {
        ServerPlayer player = held.caster;
        held.thrown = true;
        held.thrownAt = player.level().getGameTime();
        Vec3 look = player.getLookAngle();
        double speed = held.chunk ? 1.45 : 1.75;
        for (FallingBlockEntity block : held.blocks) {
            block.setNoGravity(false);
            block.setDeltaMovement(look.x * speed,
                    Math.max(0.3, look.y * speed + 0.4), look.z * speed);
            block.hurtMarked = true;
        }
        AbilityUtil.sound(player, SoundEvents.ENDER_DRAGON_FLAP, 1.0f, 0.6f);
        AbilityUtil.sound(player, SoundEvents.STONE_BREAK, 0.9f, 0.8f);
        if (player.level() instanceof ServerLevel level) {
            Fx.shake(player, 0.3f, 4f, 8);
        }
        player.displayClientMessage(Component.literal(auto
                ? "🪨 Boulder auto-thrown!" : "🪨 THROWN!")
                .withStyle(ChatFormatting.GOLD), true);
        OmniCapability.get(player).ifPresent(d ->
                d.grabCooldownEnd = Math.max(d.grabCooldownEnd,
                        player.level().getGameTime() + 60)); // 3s recast gate
    }

    private static void impact(Held held, FallingBlockEntity block) {
        ServerPlayer player = held.caster;
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 pos = block.position().add(0, 0.5, 0);
        BlockState state = block.getBlockState();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                pos.x, pos.y, pos.z, 55, 0.5, 0.5, 0.5, 0.18);
        Fx.burst(level, ParticleTypes.CLOUD, pos, 18, 0.6, 0.06);
        Fx.expandingRing(level, Fx.dust(0xC98A3D, 1.7f),
                pos.add(0, -0.3, 0), 0.3, held.chunk ? 3.2 : 2.4, 6, 1);
        Fx.soundAt(level, pos, SoundEvents.STONE_BREAK, 1.2f, 0.55f);
        Fx.shakeNearby(level, pos, 10, 0.7f, 3f, 8);
        // Direct + small AoE, balanced (docs/BALANCE.md).
        float base = held.chunk ? 4.5f : 8f;
        for (LivingEntity e : AbilityUtil.nearby(player, pos, held.chunk ? 2.6 : 2.2)) {
            double d = e.distanceToSqr(pos);
            float dmg = base * held.scale * (d < 2.25 ? 1f : 0.55f);
            AbilityUtil.hurt(player, e, dmg);
            Vec3 push = e.position().subtract(pos).normalize().scale(0.7);
            e.setDeltaMovement(push.x, 0.45, push.z);
            e.hurtMarked = true;
        }
    }

    /** Drop held blocks (death/logout/dimension/switch): they just break. */
    public static void release(ServerPlayer player) {
        Held held = HELD.remove(player.getUUID());
        if (held == null) return;
        for (FallingBlockEntity block : held.blocks) {
            if (!block.isRemoved()) block.discard();
        }
        held.blocks.clear();
    }

    /** Once per server tick; only active holders/thrown blocks cost. */
    public static void tick() {
        if (HELD.isEmpty()) return;
        List<UUID> finished = new ArrayList<>();
        for (Held held : HELD.values()) {
            ServerPlayer player = held.caster;
            if (!player.isAlive() || player.hasDisconnected()) {
                finished.add(player.getUUID());
                continue;
            }
            long now = player.level().getGameTime();
            if (!held.thrown) {
                if (now >= held.expiryTick) {
                    doThrow(held, true);
                } else {
                    // Hover cluster in front, following look, slight bob.
                    Vec3 base = hoverBase(player);
                    Vec3 look = player.getLookAngle();
                    Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
                    for (int i = 0; i < held.blocks.size(); i++) {
                        FallingBlockEntity block = held.blocks.get(i);
                        if (block.isRemoved()) continue;
                        Vec3 slot = base.add(side.scale((i % 2) * 1.1 - 0.55))
                                .add(0, (i / 2) * 1.1
                                        + Math.sin(now * 0.2 + i) * 0.06, 0);
                        Vec3 to = slot.subtract(block.position());
                        block.setDeltaMovement(block.getDeltaMovement().scale(0.5)
                                .add(to.scale(0.28))); // damped, smooth hover
                        block.hurtMarked = true;
                        block.time = 1; // never times out while held
                        if (now % 6 == 0
                                && player.level() instanceof ServerLevel level) {
                            level.sendParticles(ParticleTypes.CLOUD,
                                    block.getX(), block.getY() + 0.2, block.getZ(),
                                    1, 0.3, 0.1, 0.3, 0.01);
                        }
                        // Aim indicator: dust line from boulder
                        // toward the crosshair direction.
                        if (i == 0 && now % 4 == 0
                                && player.level() instanceof ServerLevel level) {
                            Vec3 from = block.position().add(0, 0.5, 0);
                            for (double t = 1.2; t <= 4.8; t += 1.2) {
                                Vec3 p = from.add(look.scale(t));
                                level.sendParticles(
                                        Fx.dust(0xFFC94D, 1.1f),
                                        p.x, p.y, p.z, 1, 0, 0, 0, 0);
                            }
                        }
                    }
                }
            }
            if (held.thrown) {
                // Impact when a block lands / stops / is removed by landing.
                held.blocks.removeIf(block -> {
                    boolean hit = block.isRemoved() || block.onGround()
                            || (now - held.thrownAt > 4
                                && block.getDeltaMovement().lengthSqr() < 0.02);
                    if (hit) {
                        if (!block.isRemoved()) {
                            impact(held, block);
                            block.discard(); // breaks, never places/drops
                        }
                    }
                    return hit;
                });
                if (held.blocks.isEmpty() || now - held.thrownAt > 100) {
                    for (FallingBlockEntity block : held.blocks) {
                        if (!block.isRemoved()) block.discard();
                    }
                    finished.add(player.getUUID());
                }
            }
        }
        for (UUID id : finished) {
            Held h = HELD.remove(id);
            if (h != null) {
                for (FallingBlockEntity block : h.blocks) {
                    if (!block.isRemoved()) block.discard();
                }
            }
        }
    }
}
