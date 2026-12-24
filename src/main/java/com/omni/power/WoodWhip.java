package com.omni.power;

import com.omni.capability.OmniCapability;
import com.omni.entity.WoodModelEntity;
import com.omni.event.OmniLogic;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Wood Whip hold controls (v3.3.0, intentional hold
 * exception to the cast edge-trigger rule):
 *  - Press+hold cast aiming at a target: vine grabs it,
 *    while held you carry/lift it following your aim.
 *    Release = throw it in the aim direction (low damage
 *    + small poison). Player targets break free in 2.5s,
 *    bosses resist (slow + damage, no grab). Miss = full
 *    stamina refund.
 *  - Sneak+hold cast aiming at a block: Spider-Man grapple.
 *    Range 24 -> 40 by mastery (32 mid). Real pendulum:
 *    rope constraint keeps tangential momentum, gravity
 *    swings you. A/D steer, W zip (rope shortens, faster
 *    pull), S lengthen rope, jump or release = launch with
 *    momentum boost. Chain grapples freely (slot 1, no
 *    cooldown). Thin vine from alternating free hand, leaf
 *    burst at attach point.
 *  - Stamina drains while holding (grab 3/s, grapple 2/s);
 *    empty stamina, death, logout, timeout or blocked line
 *    releases safely. Server-authoritative.
 */
public final class WoodWhip {
    private WoodWhip() {}

    public static final double GRAB_RANGE = 20;
    /** Grapple range by mastery: 24 (M0) -> 32 (M50) -> 40. */
    public static double grappleRange(int mastery) {
        return 24 + 16 * Math.max(0, Math.min(100, mastery)) / 100.0;
    }
    public static final float GRAB_DRAIN_PER_SEC = 3f;
    public static final float GRAPPLE_DRAIN_PER_SEC = 2f;
    public static final int PLAYER_BREAK_FREE_TICKS = 50;
    public static final int MAX_HOLD_TICKS = 160; // grab 8s
    public static final int MAX_GRAPPLE_TICKS = 400; // swing 20s

    private static final class Hold {
        LivingEntity target;      // grab mode
        Vec3 anchor;              // grapple mode
        WoodModelEntity vine;
        float scale;
        long startTick;
        boolean grapple;
        boolean rightHand;        // ONE hand per use (v3.5.0)
        double ropeLength;        // pendulum rope (W/S adjust)
        double range;             // mastery grapple range
    }

    private static final Map<UUID, Hold> HOLDS = new HashMap<>();
    private static final Map<UUID, Boolean> LAST_RIGHT = new HashMap<>();

    /**
     * Which hand the vine comes from (v3.5.0): alternate
     * hands every use; if the chosen hand holds an item use
     * the other free hand; both occupied = left hand.
     * Pure, unit-tested. Returns true = right hand.
     */
    public static boolean chooseRightHand(boolean mainEmpty,
            boolean offEmpty, boolean lastWasRight) {
        boolean wantRight = !lastWasRight;
        if (wantRight && mainEmpty) return true;
        if (!wantRight && offEmpty) return false;
        if (mainEmpty && !offEmpty) return true;
        if (offEmpty && !mainEmpty) return false;
        return false; // both occupied (or both free but alt
                      // hand busy logic above) -> left
    }

    private static boolean pickHand(ServerPlayer player) {
        boolean right = chooseRightHand(
                player.getMainHandItem().isEmpty(),
                player.getOffhandItem().isEmpty(),
                LAST_RIGHT.getOrDefault(player.getUUID(), false));
        LAST_RIGHT.put(player.getUUID(), right);
        return right;
    }

    /** Vine origin at the chosen hand, offset to screen edge
     *  in first person (never centre-screen). */
    private static Vec3 handOrigin(ServerPlayer player, boolean right) {
        Vec3 look = player.getLookAngle();
        Vec3 side = new Vec3(-look.z, 0, look.x);
        if (side.lengthSqr() < 0.001) side = new Vec3(1, 0, 0);
        side = side.normalize();
        return player.getEyePosition()
                .add(look.scale(0.45))
                .add(side.scale(right ? 0.42 : -0.42))
                .add(0, -0.38, 0);
    }

    public static boolean isHolding(ServerPlayer player) {
        return HOLDS.containsKey(player.getUUID());
    }

    private static boolean isBoss(LivingEntity e) {
        return e.getType() == EntityType.WARDEN
                || e.getType() == EntityType.ENDER_DRAGON
                || e.getType() == EntityType.WITHER
                || e.getBbWidth() > 2.2f || e.getMaxHealth() > 150f;
    }

    private static void refund(ServerPlayer player) {
        float paid = OmniLogic.lastPaidCost;
        OmniCapability.get(player).ifPresent(d ->
                d.stamina = Math.min(d.maxStamina(), d.stamina + paid));
    }

    /** Cast press (stamina paid; refunded on miss). */
    public static void cast(ServerPlayer player, float scale, int mastery) {
        if (!(player.level() instanceof ServerLevel level)) return;
        release(player, false); // never stack holds
        boolean rightHand = pickHand(player);
        Vec3 from = handOrigin(player, rightHand);
        if (player.isShiftKeyDown()) {
            // Grapple: attach to aimed block.
            double range = grappleRange(mastery);
            Vec3 end = player.getEyePosition()
                    .add(player.getLookAngle().scale(range));
            BlockHitResult hit = level.clip(new ClipContext(
                    player.getEyePosition(), end, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.MISS) {
                refund(player);
                player.displayClientMessage(Component.literal(
                        "🌿 Grapple missed - no stamina spent")
                        .withStyle(ChatFormatting.GREEN), true);
                return;
            }
            Hold hold = new Hold();
            hold.rightHand = rightHand;
            hold.grapple = true;
            hold.anchor = hit.getLocation();
            hold.range = range;
            hold.ropeLength = Math.max(3.0, hold.anchor.distanceTo(
                    player.position().add(0, 1.1, 0)));
            hold.scale = scale;
            hold.startTick = level.getGameTime();
            Vec3 dir = hold.anchor.subtract(from);
            hold.vine = WoodModelEntity.vine(level, from,
                    dir.normalize(), MAX_GRAPPLE_TICKS + 20);
            hold.vine.setSize((float) dir.length());
            HOLDS.put(player.getUUID(), hold);
            // Leaf burst at attach point.
            Fx.burst(level, Fx.dust(0x7ED957, 1.3f), hold.anchor,
                    14, 0.45, 0.1);
            Fx.burst(level, new net.minecraft.core.particles
                    .BlockParticleOption(
                    net.minecraft.core.particles.ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.OAK_LEAVES
                            .defaultBlockState()),
                    hold.anchor, 8, 0.4, 0.08);
            player.swing(rightHand
                    ? net.minecraft.world.InteractionHand.MAIN_HAND
                    : net.minecraft.world.InteractionHand.OFF_HAND, true);
            AbilityUtil.sound(player, SoundEvents.VINE_PLACE, 1.0f, 0.9f);
            player.displayClientMessage(Component.literal(
                    "Grappled! A/D steer, W zip, S lengthen,"
                    + " jump/release = launch")
                    .withStyle(ChatFormatting.GREEN), true);
            return;
        }
        LivingEntity target = AbilityUtil.targetEntity(player, GRAB_RANGE);
        if (target == null || !target.isAlive()) {
            refund(player);
            player.displayClientMessage(Component.literal(
                    "🌿 Wood Whip missed - no stamina spent")
                    .withStyle(ChatFormatting.GREEN), true);
            AbilityUtil.sound(player, SoundEvents.VINE_PLACE, 0.8f, 0.7f);
            return;
        }
        if (isBoss(target)) {
            // Boss resist: damage + slow, no grab, half refund.
            AbilityUtil.hurt(player, target, 4f * scale);
            target.addEffect(new MobEffectInstance(
                    MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            float paid = OmniLogic.lastPaidCost;
            OmniCapability.get(player).ifPresent(d -> d.stamina =
                    Math.min(d.maxStamina(), d.stamina + paid * 0.5f));
            player.displayClientMessage(Component.literal(
                    "🌿 Too heavy to grab - slowed instead")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        Hold hold = new Hold();
        hold.rightHand = rightHand;
        hold.target = target;
        hold.scale = scale;
        hold.startTick = level.getGameTime();
        Vec3 aim = target.position().add(0, target.getBbHeight() * 0.6, 0);
        Vec3 dir = aim.subtract(from);
        hold.vine = WoodModelEntity.vine(level, from, dir.normalize(),
                MAX_HOLD_TICKS + 20);
        hold.vine.setSize((float) dir.length());
        HOLDS.put(player.getUUID(), hold);
        target.setNoGravity(true);
        player.swing(rightHand
                ? net.minecraft.world.InteractionHand.MAIN_HAND
                : net.minecraft.world.InteractionHand.OFF_HAND, true);
        AbilityUtil.sound(player, SoundEvents.VINE_PLACE, 1.0f, 0.85f);
        player.displayClientMessage(Component.literal(
                target instanceof Player
                        ? "🌿 Grabbed! They break free in 2.5s - release to throw"
                        : "🌿 Grabbed! Aim + release cast to throw")
                .withStyle(ChatFormatting.GREEN), true);
    }

    /** Per-tick hold physics + stamina drain (ModEvents). */
    public static void tick(ServerPlayer player) {
        Hold hold = HOLDS.get(player.getUUID());
        if (hold == null) return;
        if (!player.isAlive()
                || !(player.level() instanceof ServerLevel level)) {
            release(player, false);
            return;
        }
        long age = level.getGameTime() - hold.startTick;
        // Stamina drain while holding.
        float drain = (hold.grapple ? GRAPPLE_DRAIN_PER_SEC
                : GRAB_DRAIN_PER_SEC) / 20f;
        boolean[] empty = {false};
        OmniCapability.get(player).ifPresent(d -> {
            d.stamina -= drain;
            if (d.stamina <= 0) { d.stamina = 0; empty[0] = true; }
            if (player.tickCount % 10 == 0) OmniLogic.sync(player);
        });
        if (empty[0] || age > (hold.grapple ? MAX_GRAPPLE_TICKS
                : MAX_HOLD_TICKS)) {
            release(player, false);
            return;
        }
        Vec3 from = handOrigin(player, hold.rightHand);
        if (hold.grapple) {
            Vec3 body = player.position().add(0, 1.1, 0);
            Vec3 to = hold.anchor.subtract(body);
            double dist = to.length();
            if (dist > hold.range + 8) {
                release(player, false);
                return;
            }
            // Line blocked? Raycast player -> anchor.
            BlockHitResult hit = level.clip(new ClipContext(
                    player.getEyePosition(), hold.anchor,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    player));
            if (hit.getType() != HitResult.Type.MISS
                    && hit.getLocation().distanceTo(hold.anchor) > 1.2) {
                release(player, false);
                return;
            }
            // --- Spider-Man pendulum ---
            // W zip: shorten rope + pull faster. S: lengthen.
            // Server reads client movement input (xxa/zza).
            boolean zip = player.zza > 0.1f;
            if (zip) {
                hold.ropeLength = Math.max(3.0, hold.ropeLength - 0.45);
            } else if (player.zza < -0.1f) {
                hold.ropeLength = Math.min(hold.range,
                        hold.ropeLength + 0.35);
            }
            Vec3 dir = to.normalize();
            Vec3 vel = player.getDeltaMovement();
            if (dist > hold.ropeLength) {
                // Rope taut: cancel outward radial velocity
                // (tangential momentum kept = swing), pull
                // back onto the sphere. Gravity does the arc.
                double radial = vel.dot(dir);
                if (radial < 0) vel = vel.subtract(dir.scale(radial));
                double excess = dist - hold.ropeLength;
                vel = vel.add(dir.scale(Math.min(0.55,
                        excess * 0.32 + 0.03)));
            }
            if (zip) vel = vel.add(dir.scale(0.14));
            // A/D steer: tangential push (xxa + = left/A).
            if (Math.abs(player.xxa) > 0.1f) {
                Vec3 look = player.getLookAngle();
                Vec3 right = new Vec3(-look.z, 0, look.x);
                if (right.lengthSqr() > 0.001) {
                    vel = vel.add(right.normalize()
                            .scale(-player.xxa * 0.05));
                }
            }
            double speed = vel.length();
            double cap = zip ? 2.1 : 1.85;
            if (speed > cap) vel = vel.scale(cap / speed);
            player.setDeltaMovement(vel);
            player.hurtMarked = true;
            player.fallDistance = 0;
            if (age % 12 == 0) {
                Fx.burst(level, Fx.dust(0x7ED957, 1.0f),
                        hold.anchor, 2, 0.3, 0.04);
            }
            updateVine(hold, from, hold.anchor);
        } else {
            LivingEntity target = hold.target;
            if (target == null || !target.isAlive()
                    || target.level() != level) {
                release(player, false);
                return;
            }
            if (target instanceof Player && age > PLAYER_BREAK_FREE_TICKS) {
                player.displayClientMessage(Component.literal(
                        "🌿 They broke free!")
                        .withStyle(ChatFormatting.YELLOW), true);
                release(player, false);
                return;
            }
            // Carry point follows aim, capped distance.
            Vec3 carry = player.getEyePosition()
                    .add(player.getLookAngle().scale(5.0))
                    .add(0, -target.getBbHeight() * 0.5, 0);
            Vec3 to = carry.subtract(target.position());
            target.setDeltaMovement(target.getDeltaMovement().scale(0.4)
                    .add(to.scale(0.34)));
            target.hurtMarked = true;
            target.fallDistance = 0;
            updateVine(hold, from, target.position()
                    .add(0, target.getBbHeight() * 0.6, 0));
            if (age % 10 == 0) {
                Fx.burst(level, Fx.dust(0x7ED957, 1.2f),
                        target.position().add(0, target.getBbHeight() * 0.7, 0),
                        3, 0.35, 0.05);
            }
        }
    }

    private static void updateVine(Hold hold, Vec3 from, Vec3 to) {
        if (hold.vine == null || !hold.vine.isAlive()) return;
        Vec3 dir = to.subtract(from);
        hold.vine.setPos(from.x, from.y, from.z);
        hold.vine.setYRot((float) Math.toDegrees(
                Math.atan2(-dir.x, dir.z)));
        hold.vine.setXRot((float) Math.toDegrees(Math.asin(
                Math.max(-1, Math.min(1,
                        dir.y / Math.max(0.001, dir.length()))))));
        hold.vine.setSize((float) dir.length());
    }

    /** Key release: throw grabbed target / detach grapple
     *  keeping momentum. throwIt=false = safe drop. */
    public static void release(ServerPlayer player, boolean throwIt) {
        release(player, throwIt, false);
    }

    public static void release(ServerPlayer player, boolean throwIt,
                               boolean jumpLaunch) {
        Hold hold = HOLDS.remove(player.getUUID());
        if (hold == null) return;
        if (hold.vine != null && hold.vine.isAlive()) hold.vine.discard();
        if (hold.grapple) {
            if (throwIt) {
                // Launch: keep swing momentum x1.2 + forward
                // boost; jump release pops higher.
                Vec3 look = player.getLookAngle();
                Vec3 flat = new Vec3(look.x, 0, look.z);
                if (flat.lengthSqr() > 0.001) flat = flat.normalize();
                Vec3 vel = player.getDeltaMovement().scale(1.2)
                        .add(flat.scale(0.32))
                        .add(0, jumpLaunch ? 0.5 : 0.16, 0);
                player.setDeltaMovement(vel);
                player.hurtMarked = true;
                player.fallDistance = 0;
            }
            AbilityUtil.sound(player, SoundEvents.VINE_PLACE, 0.8f, 1.2f);
            return;
        }
        LivingEntity target = hold.target;
        if (target == null || !target.isAlive()) return;
        target.setNoGravity(false);
        target.fallDistance = 0;
        if (throwIt) {
            Vec3 look = player.getLookAngle();
            target.setDeltaMovement(look.x * 1.7,
                    Math.max(0.35, look.y * 1.7 + 0.45), look.z * 1.7);
            target.hurtMarked = true;
            AbilityUtil.hurt(player, target, 3f * hold.scale);
            target.addEffect(new MobEffectInstance(
                    MobEffects.POISON, 50, 0));
            AbilityUtil.sound(player, SoundEvents.WOOD_BREAK, 1.0f, 1.1f);
            if (player.level() instanceof ServerLevel level) {
                Fx.burst(level, Fx.dust(0x7ED957, 1.4f),
                        target.position().add(0, 1, 0), 12, 0.45, 0.12);
            }
        } else {
            target.setDeltaMovement(0, -0.1, 0);
            target.hurtMarked = true;
        }
    }

    /** Death/logout: safe release, no stuck targets. */
    public static void cleanup(ServerPlayer player) {
        release(player, false);
    }
}
