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
 *    stamina refund. Grab range 24 -> 32 by tier
 *    (was flat 20; dev9 owner: increase range).
 *  - Sneak+hold cast aiming at a block OR a mob/player:
 *    the vine latches and actively PULLS YOU with speed
 *    toward the anchor (dev9 owner correction - not just
 *    hooking/latching on a pendulum rope). Range 32 -> 48
 *    by tier (was 24 -> 40). CONTROLLED pull (owner
 *    2026-12-26 "moves too much"): lower cruise/accel/
 *    lateral steer, tangential swing damped every tick,
 *    early strong taper + arrival braking, so the ride is
 *    fast but stable and camera-friendly - no swing,
 *    jitter or overshoot orbit. Smooth capped acceleration
 *    toward a desired velocity (no position snapping, no
 *    rubber-band), speed tapers near the anchor, arrival
 *    auto-detaches keeping tangential momentum; releasing
 *    early keeps your momentum exactly, jump adds a pop.
 *    W = boost pull, S = brake, A/D steer. Chain pulls
 *    freely (slot 1, no cooldown - stamina is the limiter).
 *    Taut straight vine from alternating free hand, leaf
 *    burst at attach point.
 *  - Stamina drains while holding (grab 3/s, pull 5/s,
 *    boost pull 8/s); empty stamina, death, logout,
 *    timeout, stuck or blocked line releases safely with
 *    momentum kept. Server-authoritative: anchor, range,
 *    line-of-sight, speed and acceleration are all decided
 *    and capped here, never from client values.
 */
public final class WoodWhip {
    private WoodWhip() {}

    private static int clampTier(int tier) {
        return Math.max(0, Math.min(100, tier));
    }

    /** Grab range by tier: 24 (M0) -> 28 (M50) -> 32. */
    public static double grabRange(int tier) {
        return 24 + 8 * clampTier(tier) / 100.0;
    }
    /** Pull range by tier: 32 (M0) -> 40 (M50) -> 48. */
    public static double grappleRange(int tier) {
        return 32 + 16 * clampTier(tier) / 100.0;
    }
    public static final float GRAB_DRAIN_PER_SEC = 3f;
    public static final float GRAPPLE_DRAIN_PER_SEC = 5f;
    public static final float GRAPPLE_BOOST_DRAIN_PER_SEC = 8f;
    public static final int PLAYER_BREAK_FREE_TICKS = 50;
    public static final int MAX_HOLD_TICKS = 160; // grab 8s
    public static final int MAX_GRAPPLE_TICKS = 200; // pull 10s
    /** Pulling toward a PLAYER anchor ends sooner (PvP). */
    public static final int PLAYER_ANCHOR_MAX_TICKS = 80;
    /** Anti-cheat hard cap on pull velocity (blocks/tick),
     *  boost and incoming momentum included: 40 blocks/s
     *  (was 2.6 = 52/s, owner: moves too much). */
    public static final double PULL_HARD_CAP = 2.0;
    /** A/D desired sideways speed (was 0.35 - too swingy). */
    public static final double STEER_SPEED = 0.22;
    /** Tangential (swing/orbit) velocity kept per tick;
     *  the rest is damped out so the pull line straightens
     *  instead of pendulum-swinging around the anchor.
     *  Intentional A/D steer is exempt (damped toward the
     *  steer target, not toward zero). */
    public static final double TANGENTIAL_DAMP = 0.80;
    /** Deceleration cap when overspeeding / braking toward
     *  the taper: firmer than spool-up so arrival braking
     *  actually bites instead of overshooting the anchor. */
    public static final double PULL_DECEL_CAP = 0.34;
    /** Into-anchor speed kept on arrival detach (was 0.5). */
    public static final double ARRIVAL_RADIAL_CAP = 0.35;

    /**
     * Cruise pull speed (blocks/tick): 1.35 at M0 (27/s)
     * -> 1.70 at M100 (34/s) - still ~4-6x sprint, but
     * controlled (was 1.75 -> 2.20). Anchored on a player
     * it is scaled by the PvP scale (default 0.60, clamped
     * 0.50..1.0 so config can never boost it past PvE):
     * 0.81 -> 1.02 by default. Pure, unit-tested.
     */
    public static double pullMaxSpeed(int tier,
            boolean playerAnchor, double pvpScale) {
        double base = 1.35 + 0.35 * clampTier(tier) / 100.0;
        if (!playerAnchor) return base;
        return base * Math.max(0.5, Math.min(1.0, pvpScale));
    }

    /**
     * Desired speed toward the anchor: full cruise only
     * beyond ~7-9 blocks, then a strong early taper
     * (0.30 + 0.16/block: 6 blocks out = 1.26, 4 = 0.94,
     * 3 = 0.78, arrival 2.3 = 0.67) so arrival is a
     * glide, not a wall slam / orbit. Was 0.45 + 0.22/
     * block (still 1.11 at 3 blocks = overshoot). W boost
     * x1.15 (hard-capped), S brake x0.40. Pure, tested.
     */
    public static double pullDesiredSpeed(double dist,
            double maxSpeed, boolean boost, boolean brake) {
        double speed = Math.min(maxSpeed, 0.30 + dist * 0.16);
        if (boost) speed = Math.min(PULL_HARD_CAP, speed * 1.15);
        if (brake) speed *= 0.40;
        return speed;
    }

    /** Per-tick acceleration cap toward desired velocity:
     *  gentle spool-up (~8-10 ticks to cruise, was ~7 at
     *  higher cruise), firmer held brake. Overspeed
     *  deceleration uses PULL_DECEL_CAP inside
     *  pullVelocity regardless. */
    public static double pullAccelCap(boolean boost, boolean brake) {
        return brake ? 0.34 : boost ? 0.22 : 0.18;
    }

    /** Detach distance from the anchor (body centre):
     *  blocks 2.3, entities stand off by their width. */
    public static double arrivalDist(double targetWidth) {
        return targetWidth <= 0 ? 2.3 : 2.4 + targetWidth * 0.5;
    }

    /**
     * One tick of pull physics: first damp the tangential
     * (swing/orbit) part of velocity toward the A/D steer
     * target (TANGENTIAL_DAMP kept per tick), then steer
     * toward (dir * desiredSpeed + steer) with the change
     * capped per tick - spool-up gentle, deceleration
     * (overspeed vs the taper, or S brake) firmer at
     * PULL_DECEL_CAP so arrival braking bites. Velocity-
     * only (never teleports the player), no rubber-band,
     * total speed hard-capped. Pure, unit-tested.
     */
    public static Vec3 pullVelocity(Vec3 vel, Vec3 dir,
            double desiredSpeed, double accelCap, Vec3 steer) {
        double radial = vel.dot(dir);
        Vec3 tangential = vel.subtract(dir.scale(radial));
        Vec3 damped = dir.scale(radial).add(steer)
                .add(tangential.subtract(steer)
                        .scale(TANGENTIAL_DAMP));
        Vec3 want = dir.scale(desiredSpeed).add(steer);
        Vec3 delta = want.subtract(damped);
        double cap = delta.dot(damped) < 0
                ? Math.max(accelCap, PULL_DECEL_CAP) : accelCap;
        double len = delta.length();
        Vec3 next = len <= cap ? want
                : damped.add(delta.scale(cap / len));
        double speed = next.length();
        return speed > PULL_HARD_CAP
                ? next.scale(PULL_HARD_CAP / speed) : next;
    }

    /**
     * Arrival velocity: radial (into-anchor) speed capped
     * at ARRIVAL_RADIAL_CAP (0.35) so you glide past /
     * land instead of slamming past the anchor, tangential
     * momentum preserved exactly. Pure, tested.
     */
    public static Vec3 arrivalVelocity(Vec3 vel, Vec3 dir) {
        double radial = vel.dot(dir);
        if (radial <= ARRIVAL_RADIAL_CAP) return vel;
        return vel.subtract(dir.scale(radial - ARRIVAL_RADIAL_CAP));
    }

    private static final class Hold {
        LivingEntity target;      // grab mode
        LivingEntity anchorTarget; // pull mode: mob/player
        Vec3 anchor;              // pull mode: block point
        WoodModelEntity vine;
        float scale;
        int powerTier;
        long startTick;
        boolean grapple;
        boolean rightHand;        // ONE hand per use (v3.5.0)
        double range;             // tier pull range
        int stuckTicks;           // blocked-pull watchdog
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
    public static void cast(ServerPlayer player, float scale, int powerTier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        release(player, false); // never stack holds
        boolean rightHand = pickHand(player);
        Vec3 from = handOrigin(player, rightHand);
        if (player.isShiftKeyDown()) {
            // Pull grapple: latch the aimed block OR mob/
            // player, whichever the crosshair reaches first
            // (a wall in front of a mob wins - no pulling
            // through blocks), then tick() pulls YOU to it.
            double range = grappleRange(powerTier);
            Vec3 eye = player.getEyePosition();
            Vec3 end = eye.add(player.getLookAngle().scale(range));
            BlockHitResult hit = level.clip(new ClipContext(
                    eye, end, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            LivingEntity mob = AbilityUtil.targetEntity(player, range);
            Vec3 mobAt = mob == null ? null : mob.position()
                    .add(0, mob.getBbHeight() * 0.6, 0);
            boolean mobFirst = mob != null && mob.isAlive()
                    && (hit.getType() == HitResult.Type.MISS
                        || eye.distanceTo(mobAt)
                                < eye.distanceTo(hit.getLocation()));
            if (!mobFirst && hit.getType() == HitResult.Type.MISS) {
                refund(player);
                player.displayClientMessage(Component.literal(
                        "🌿 Grapple missed - no stamina spent")
                        .withStyle(ChatFormatting.GREEN), true);
                return;
            }
            Vec3 anchor = mobFirst ? mobAt : hit.getLocation();
            double dist = anchor.distanceTo(
                    player.position().add(0, 1.1, 0));
            if (dist <= arrivalDist(mobFirst ? mob.getBbWidth() : 0)
                    + 0.3) {
                refund(player);
                player.displayClientMessage(Component.literal(
                        "🌿 Too close to pull - no stamina spent")
                        .withStyle(ChatFormatting.GREEN), true);
                return;
            }
            Hold hold = new Hold();
            hold.rightHand = rightHand;
            hold.grapple = true;
            hold.anchor = anchor;
            hold.anchorTarget = mobFirst ? mob : null;
            hold.range = range;
            hold.powerTier = powerTier;
            hold.scale = scale;
            hold.startTick = level.getGameTime();
            Vec3 dir = hold.anchor.subtract(from);
            // TAUT vine variant: straight under tension.
            hold.vine = WoodModelEntity.vineTaut(level, from,
                    dir.normalize(), MAX_GRAPPLE_TICKS + 20);
            hold.vine.setSize((float) dir.length());
            HOLDS.put(player.getUUID(), hold);
            // Hold pose: arms locked on the taut vine until
            // release/arrival/timeout replaces it (dev12).
            sendPose(player, com.omni.power.CastType.GRAPPLE,
                    "Wood Whip Grapple", -1);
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
                    mobFirst
                            ? "🌿 Latched - pulling you to them!"
                                    + " Release = keep momentum"
                            : "🌿 Latched - pulling you in!"
                                    + " W boost, S brake, A/D steer,"
                                    + " release = keep momentum")
                    .withStyle(ChatFormatting.GREEN), true);
            return;
        }
        LivingEntity target = AbilityUtil.targetEntity(
                player, grabRange(powerTier));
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
        // Hold pose: grip frame frozen while carrying the
        // grabbed target; release throw replaces it.
        sendPose(player, com.omni.power.CastType.PULL,
                "Wood Whip", -1);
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
        // Server reads client movement input (xxa/zza) only
        // as intent: W boost / S brake / A-D steer. Speeds,
        // caps and the anchor itself are server-decided.
        boolean boost = hold.grapple && player.zza > 0.1f;
        boolean brake = hold.grapple && player.zza < -0.1f;
        // Stamina drain while holding.
        float drain = (hold.grapple
                ? (boost ? GRAPPLE_BOOST_DRAIN_PER_SEC
                        : GRAPPLE_DRAIN_PER_SEC)
                : GRAB_DRAIN_PER_SEC) / 20f;
        boolean[] empty = {false};
        OmniCapability.get(player).ifPresent(d -> {
            d.stamina -= drain;
            if (d.stamina <= 0) { d.stamina = 0; empty[0] = true; }
            if (player.tickCount % 10 == 0) OmniLogic.sync(player);
        });
        int maxTicks = !hold.grapple ? MAX_HOLD_TICKS
                : hold.anchorTarget instanceof Player
                        ? PLAYER_ANCHOR_MAX_TICKS : MAX_GRAPPLE_TICKS;
        if (empty[0] || age > maxTicks) {
            release(player, false); // momentum kept, no stop
            return;
        }
        Vec3 from = handOrigin(player, hold.rightHand);
        if (hold.grapple) {
            // Mob/player anchor tracks its target; a dead or
            // dimension-hopped anchor detaches cleanly.
            if (hold.anchorTarget != null) {
                if (!hold.anchorTarget.isAlive()
                        || hold.anchorTarget.level() != level) {
                    release(player, false);
                    return;
                }
                hold.anchor = hold.anchorTarget.position().add(
                        0, hold.anchorTarget.getBbHeight() * 0.6, 0);
            }
            Vec3 body = player.position().add(0, 1.1, 0);
            Vec3 to = hold.anchor.subtract(body);
            double dist = to.length();
            if (dist > hold.range + 10) {
                release(player, false); // anchor fled/teleported
                return;
            }
            // Line blocked? Raycast player -> anchor. Pulling
            // around a corner / through a wall detaches.
            BlockHitResult hit = level.clip(new ClipContext(
                    player.getEyePosition(), hold.anchor,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    player));
            if (hit.getType() != HitResult.Type.MISS
                    && hit.getLocation().distanceTo(hold.anchor) > 1.5) {
                release(player, false);
                return;
            }
            Vec3 dir = dist < 0.001 ? player.getLookAngle()
                    : to.scale(1.0 / dist);
            double arrive = arrivalDist(hold.anchorTarget == null
                    ? 0 : hold.anchorTarget.getBbWidth());
            if (dist <= arrive) {
                // Arrival: glide detach, momentum preserved
                // (only the into-anchor slam is capped).
                player.setDeltaMovement(arrivalVelocity(
                        player.getDeltaMovement(), dir));
                player.hurtMarked = true;
                player.fallDistance = 0;
                Fx.burst(level, Fx.dust(0x7ED957, 1.2f),
                        hold.anchor, 6, 0.4, 0.06);
                release(player, false);
                return;
            }
            // --- Active pull (dev9) ---
            // Desired velocity straight at the anchor, speed
            // by tier (PvP-scaled vs a player anchor),
            // tapering early near arrival; current velocity
            // steers toward it with a capped per-tick change
            // and tangential swing is damped, so the ride is
            // fast but straight and stable, never snapped.
            double maxSpeed = pullMaxSpeed(hold.powerTier,
                    hold.anchorTarget instanceof Player,
                    com.omni.OmniConfig.pvpScale());
            double desired = pullDesiredSpeed(dist, maxSpeed,
                    boost, brake);
            // A/D steer: desired sideways component (xxa + =
            // left/A), inside the same accel/speed caps.
            Vec3 steer = Vec3.ZERO;
            if (Math.abs(player.xxa) > 0.1f) {
                Vec3 look = player.getLookAngle();
                Vec3 right = new Vec3(-look.z, 0, look.x);
                if (right.lengthSqr() > 0.001) {
                    steer = right.normalize()
                            .scale(-player.xxa * STEER_SPEED);
                }
            }
            Vec3 vel = pullVelocity(player.getDeltaMovement(),
                    dir, desired, pullAccelCap(boost, brake), steer);
            player.setDeltaMovement(vel);
            player.hurtMarked = true;
            player.fallDistance = 0;
            // Stuck watchdog: pressed against geometry and not
            // closing for 1.25s -> detach instead of grinding
            // stamina / jittering against the wall.
            if (age > 15 && vel.length() < 0.12
                    && dist > arrive + 1.0) {
                if (++hold.stuckTicks > 25) {
                    release(player, false);
                    return;
                }
            } else {
                hold.stuckTicks = 0;
            }
            if (age % 12 == 0) {
                Fx.burst(level, Fx.dust(0x7ED957, 1.0f),
                        hold.anchor, 2, 0.3, 0.04);
            }
            if (age % 6 == 0 && vel.length() > 0.9) {
                // Leaves streaming past at pull speed.
                Fx.burst(level, Fx.dust(0x7ED957, 0.9f),
                        body, 2, 0.5, 0.03);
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
        // End the hold pose for everyone watching: throw =
        // forward thrust, detach/drop = small recover.
        if (!hold.grapple && throwIt) {
            sendPose(player, com.omni.power.CastType.PUSH,
                    "Wood Whip Throw", 0);
        } else {
            sendPose(player, com.omni.power.CastType.RAISE,
                    "Wood Whip", 0);
        }
        if (hold.vine != null && hold.vine.isAlive()) hold.vine.discard();
        if (hold.grapple) {
            // Detach NEVER rewrites velocity (dev9): release,
            // arrival, timeout and stamina-empty all keep the
            // pull momentum exactly - no boost, no sudden
            // stop, no rubber-band. Jump-release only adds
            // an upward pop on top of that momentum.
            if (throwIt && jumpLaunch) {
                Vec3 vel = player.getDeltaMovement();
                player.setDeltaMovement(vel.x,
                        Math.max(vel.y, 0) + 0.42, vel.z);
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
            target.setDeltaMovement(look.x * 2.6,
                    Math.max(0.5, look.y * 2.6 + 0.45), look.z * 2.6);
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

    private static void sendPose(ServerPlayer player,
            com.omni.power.CastType type, String label,
            int holdTicks) {
        com.omni.network.ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor
                        .TRACKING_ENTITY_AND_SELF.with(() -> player),
                new com.omni.network.CastAnimPacket(player.getId(),
                        type, label, holdTicks));
    }

    /** Death/logout: safe release, no stuck targets. */
    public static void cleanup(ServerPlayer player) {
        release(player, false);
    }
}
