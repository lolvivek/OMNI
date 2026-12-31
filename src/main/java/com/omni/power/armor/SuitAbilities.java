package com.omni.power.armor;

import com.omni.registry.ModSounds;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.OmniLogic;
import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative universal suit abilities (dev22,
 * old style): slots 1-3 are always Repulsor / Back
 * Missiles / Twin Repulsor on every suit; slot 4 + slot 5
 * ult are per-suit exclusives (dev28, SuitExclusive).
 * No features to install or assign, no
 * passives, no combos. Suit Power pays, cooldowns are
 * per ability. Damage is modest and magic-typed so PvP
 * scaling in ModEvents applies; block destruction only
 * via the gated UltDestruction path (Back Missiles), no
 * impact flash, particle budgets capped (Fx.beam).
 */
public final class SuitAbilities {
    private SuitAbilities() {}

    public enum Result {
        CAST, CHARGING, EMPTY_SLOT, NOT_WORN,
        ON_COOLDOWN, NOT_ENOUGH_POWER, BAD_SLOT
    }

    /** Cast the universal ability in a slot. Server decides everything. */
    public static Result cast(ServerPlayer player, int slot) {
        if (slot < 0 || slot > 4) return Result.BAD_SLOT;
        if (!player.isAlive() || player.isSpectator()) {
            return Result.NOT_WORN;
        }
        Result[] result = {Result.NOT_WORN};
        OmniCapability.get(player).ifPresent(data -> {
            // THE cast gate: worn + live locked suit, not
            // destroyed/unlocked/stowed/Normal. Every entry
            // (R, /omni suit cast, power shells) lands here.
            if (!data.canUseSuitAbilities()) return;
            SuitDesign design = SuitLogic.wornDesign(data);
            if (design == null) return;
            if (data.isSuitDead()) {
                result[0] = Result.NOT_ENOUGH_POWER;
                return;
            }
            SuitAbility ability = SuitAbility.forSlot(slot);
            if (ability == null) {
                result[0] = Result.EMPTY_SLOT; // slots 4-5
                return;
            }
            SuitExclusive exclusive =
                    SuitExclusive.forDesign(design, slot);
            String cdId = exclusive != null
                    ? exclusive.id : ability.id;
            int cdTicks = exclusive != null
                    ? exclusive.cooldownTicks
                    : ability.cooldownTicks;
            long now = player.level().getGameTime();
            long ready = ability == SuitAbility.REPULSOR
                    || !com.omni.event.AdminSettings
                            .cooldownsOn(player)
                    ? 0L // drain only / admin cooldowns off
                    : data.suitAbilityCooldownEnd
                            .getOrDefault(cdId, 0L);
            if (now < ready) {
                result[0] = Result.ON_COOLDOWN;
                return;
            }
            // Critical condition (<5%): ability cost +50%.
            float cost = (exclusive != null
                    ? exclusive.powerCost : ability.powerCost)
                    * SuitWorkshop.abilityCostMul(
                            SuitDesign.conditionFraction(
                                    data.suitHp, data.suitMaxHp));
            if (data.totalSuitPower() < cost) {
                result[0] = Result.NOT_ENOUGH_POWER;
                return;
            }
            if (ability == SuitAbility.TWIN_REPULSOR) {
                // Hold-charge (dev21): press only STARTS
                // the charge. Cost + cooldown are charged
                // once on release-fire (fireTwin); tap /
                // cancel is free. See TwinCharge rules.
                TwinCharge.begin(player, slot);
                result[0] = Result.CHARGING;
                return;
            }
            data.spendSuitPower(cost); // charge buffer first
            SuitWorkshop.storeWorn(data); // built suit dust true
            data.suitAbilityCooldownEnd.put(cdId,
                    now + cdTicks);
            execute(player, data, design, ability, exclusive,
                    sharingFactor(player, data));
            if (ability == SuitAbility.REPULSOR) {
                // Click blast fired above; holding turns
                // continuous (RepulsorHold alternating palms).
                RepulsorHold.begin(player);
            }
            com.omni.network.ModNetwork.CHANNEL.send(
                    net.minecraftforge.network.PacketDistributor
                            .TRACKING_ENTITY_AND_SELF.with(() -> player),
                    new com.omni.network.SuitCastAnimPacket(
                            player.getId(),
                            ability.animCategory.ordinal(),
                            // Thunder Stream pose = Twin brace
                            // (both arms forward splayed, palm
                            // anchors match), not Core half-raise.
                            exclusive == SuitExclusive
                                    .TEMPEST_OVERCHARGE
                                    ? SuitAbility.TWIN_REPULSOR
                                            .ordinal()
                                    : ability.ordinal(),
                            exclusive == SuitExclusive
                                    .TEMPEST_OVERCHARGE
                                    ? ThunderStream
                                            .DURATION_TICKS
                                    : ability.holdTicks));
            OmniLogic.sync(player);
            result[0] = Result.CAST;
        });
        return result[0];
    }

    private static void execute(ServerPlayer player, OmniData data,
                                SuitDesign design,
                                SuitAbility ability,
                                SuitExclusive exclusive, float mul) {
        if (exclusive != null) {
            exclusiveCast(player, design, exclusive, mul);
            return;
        }
        switch (ability) {
            case REPULSOR -> pulse(player, design, mul);
            case BACK_MISSILES -> missiles(player, design, mul, data);
            case TWIN_REPULSOR -> twinRepulsor(player, design, mul, 1f);
            case SHIELD_PULSE -> shieldPulse(player, design, mul);
            case CORE_OVERDRIVE -> coreOverdrive(player, design, mul);
        }
    }

    /** Sharing scale: builder full, shared wearer reduced. */
    private static float sharingFactor(ServerPlayer player,
                                       OmniData data) {
        return SuitPowerMath.sharingFactor(
                data.isSuitBuilder(player.getUUID()));
    }

    /** Damage scale: sharing factor only (dev15,
     *  no per-design damage bonus). PvP 0.60 still applies
     *  downstream. */
    private static float dmg(SuitDesign design, float base,
                             float mul) {
        return base * mul;
    }

    // ---- Universal iron ability geometry (dev16) ----

    /** Player's right vector from yaw (stable even when
     *  aiming straight up/down, unlike look x up).
     *  yaw 0 = facing south, right = west (-1,0,0). */
    private static Vec3 rightVec(ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        return new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
    }

    /** Palm origin: shoulder (pos+1.42, +/-0.40 side) plus
     *  arm thrust 0.78 along look, so the beam visibly
     *  leaves the raised gauntlet at any pitch. sign +1 =
     *  right palm, -1 = left. (Dev15 pulse used -0.32 on
     *  the right vector: it fired from the LEFT palm.) */
    static Vec3 palm(ServerPlayer player, double sign) {
        return palm(player, sign, 0.40, 0.78);
    }

    /** Palm origin with explicit side/forward offsets.
     *  Twin uses TWIN_PALM_SIDE/FORWARD (0.62/0.80,
     *  dev21 QA loop2): matches the yaw-splayed brace
     *  pose (SuitPoseMath.twinHandLateral) so charge
     *  motes and side beams sit ON the gauntlets,
     *  OUTSIDE the torso/pauldron silhouette. */
    static Vec3 palm(ServerPlayer player, double sign,
                     double side, double forward) {
        return player.position().add(0, 1.42, 0)
                .add(rightVec(player).scale(side * sign))
                .add(player.getLookAngle().scale(forward));
    }

    /** Back-pod origin: behind the shoulders, +/-0.44 side
     *  (0 = spine pod, slightly higher). */
    private static Vec3 backPod(ServerPlayer player, double side) {
        double yaw = Math.toRadians(player.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        return player.position()
                .add(0, side == 0 ? 1.72 : 1.58, 0)
                .add(forward.scale(-0.40))
                .add(rightVec(player).scale(side));
    }

    /** Aimed endpoint: entity eye if it is nearer than the
     *  first block on the crosshair ray, else that block's
     *  hit point, else max range. Beams/trails stop at
     *  walls instead of passing through them. */
    private static Vec3 aimPoint(ServerPlayer player, double range,
                                 LivingEntity target) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        var hit = player.pick(range, 0f, false);
        if (hit.getType() == HitResult.Type.BLOCK) {
            end = hit.getLocation();
        }
        if (target != null && eye.distanceToSqr(
                target.getEyePosition())
                < eye.distanceToSqr(end)) {
            return target.getEyePosition();
        }
        return end;
    }

    /** True when the crosshair ray reaches the target
     *  before any block (no hurting through walls). */
    private static boolean targetIsAim(ServerPlayer player,
                                       double range,
                                       LivingEntity target) {
        if (target == null) return false;
        Vec3 eye = player.getEyePosition();
        var hit = player.pick(range, 0f, false);
        return hit.getType() != HitResult.Type.BLOCK
                || eye.distanceToSqr(target.getEyePosition())
                        < eye.distanceToSqr(hit.getLocation());
    }

    /** EXACT crosshair point (dev26 owner): first entity
     *  bounding box or block face the centre-screen ray
     *  actually touches, else max-range end. No snap to a
     *  nearby entity's eye - Repulsor/Twin hit exactly
     *  what the crosshair is on. */
    static Vec3 crosshairPoint(ServerPlayer player,
                               double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        Vec3 best = end;
        double bestSq = eye.distanceToSqr(end);
        var blockHit = player.pick(range, 0f, false);
        if (blockHit.getType() == HitResult.Type.BLOCK) {
            best = blockHit.getLocation();
            bestSq = eye.distanceToSqr(best);
        }
        var box = player.getBoundingBox()
                .expandTowards(player.getLookAngle().scale(range))
                .inflate(1.0);
        for (LivingEntity e : player.level()
                .getEntitiesOfClass(LivingEntity.class, box,
                        e -> e != player && e.isAlive()
                                && !e.isSpectator())) {
            var hit = e.getBoundingBox().inflate(0.3)
                    .clip(eye, end);
            if (hit.isPresent()) {
                double sq = eye.distanceToSqr(hit.get());
                if (sq < bestSq) {
                    bestSq = sq;
                    best = hit.get();
                }
            }
        }
        return best;
    }

    /** Entity exactly under the crosshair, or null. */
    static LivingEntity crosshairTarget(ServerPlayer player,
                                        double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        var blockHit = player.pick(range, 0f, false);
        if (blockHit.getType() == HitResult.Type.BLOCK) {
            bestSq = eye.distanceToSqr(blockHit.getLocation());
        }
        var box = player.getBoundingBox()
                .expandTowards(player.getLookAngle().scale(range))
                .inflate(1.0);
        for (LivingEntity e : player.level()
                .getEntitiesOfClass(LivingEntity.class, box,
                        e -> e != player && e.isAlive()
                                && !e.isSpectator())) {
            var hit = e.getBoundingBox().inflate(0.3)
                    .clip(eye, end);
            if (hit.isPresent()) {
                double sq = eye.distanceToSqr(hit.get());
                if (sq < bestSq) {
                    bestSq = sq;
                    best = e;
                }
            }
        }
        return best;
    }

    /** Universal Repulsor: one (right) hand, coherent blue
     *  beam with white particles along it, palm to aim. */
    private static void pulse(ServerPlayer player, SuitDesign design,
                              float mul) {
        Vec3 from = palm(player, 1);
        Vec3 to = crosshairPoint(player, 56);
        if (player.level() instanceof ServerLevel level) {
            // Dense glow tube (Fx.beam), budget 270; small
            // spread at palm + impact only, no impact flash.
            Fx.beam(level, from, to, 1.0, 270);
            pierce(player, from, to, 0.7, 6f, design, mul, 3);
            // Small motes only (loop3): the old glow-dust
            // bursts (size ~0.14 quad, 28t, upward bias)
            // at a palm ~0.9 from the eye were the huge
            // white bubbles in FP sky shots. Same caps
            // as Twin charge/release motes.
            // dev25: no palm motes/ball - beam straight from hand.
            Fx.smallMotes(level, to, 10, 0.32f, 0.055f, 10,
                    0xBFEFFF, 0x0A7DFF);
            // dev24: palm discharge ring + impact spread ring
            // (small particle spread only, no impact flash).
            Fx.expandingRing(level, Fx.dust(0x2EA8FF, 1.5f),
                    to, 0.15, 0.9, 5, 1);
            // Repulsor heat ignites flammables at impact
            // (gated: mobGriefing/config/spawn, capped).
            com.omni.power.EmberFire.igniteAround(
                    level, player, to, 0.9);
        }
        AbilityUtil.sound(player, ModSounds.SUIT_PULSE.get(),
                0.55f, 1.0f);
        // Logical block destruction: beam bites the aimed
        // block (small crater, no bedrock/protected).
        if (player.level() instanceof ServerLevel lvl
                && player.pick(56, 0f, false).getType()
                        == HitResult.Type.BLOCK) {
            com.omni.power.UltDestruction.destroyEllipsoid(
                    lvl, to, new com.omni.power.UltDestruction
                            .Shape(0.75, 0.65, 8, 0),
                    0x2EA8FF, false);
        }
    }

    /** Continuous repulsion pulse (hold): alternating
     *  palm beam, Power drain per pulse, knockback push.
     *  Caller (RepulsorHold) validated state/Power. */
    static void continuousPulse(ServerPlayer player,
                                double sign) {
        OmniCapability.get(player).ifPresent(data -> {
            SuitDesign design = SuitLogic.wornDesign(data);
            if (design == null) return;
            data.spendSuitPower(RepulsorHold.PULSE_DRAIN);
            SuitWorkshop.storeWorn(data);
            float mul = sharingFactor(player, data);
            LivingEntity target = crosshairTarget(player, 56);
            Vec3 from = palm(player, sign);
            Vec3 to = crosshairPoint(player, 56);
            if (player.level() instanceof ServerLevel level) {
                Fx.beam(level, from, to, 0.85, 170);
                pierce(player, from, to, 0.6, 2.5f, design, mul, 2);
                Fx.smallMotes(level, to, 7, 0.28f, 0.05f, 9,
                        0xBFEFFF, 0x0A7DFF);
                Fx.expandingRing(level, Fx.dust(0x2EA8FF, 1.4f),
                        to, 0.12, 0.75, 4, 1);
                com.omni.power.EmberFire.igniteAround(
                        level, player, to, 0.7);
            }
            AbilityUtil.sound(player, ModSounds.SUIT_PULSE.get(),
                    0.38f, sign > 0 ? 1.05f : 0.95f);
            if (player.level() instanceof ServerLevel lvl
                    && player.pick(56, 0f, false).getType()
                            == HitResult.Type.BLOCK) {
                com.omni.power.UltDestruction.destroyEllipsoid(
                        lvl, to, new com.omni.power
                                .UltDestruction.Shape(
                                        0.5, 0.45, 4, 0),
                        0x2EA8FF, false);
            }
            if (target != null
                    && !AbilityUtil.isOwnPet(player, target)) {
                AbilityUtil.hurt(player, target,
                        dmg(design, 2.5f, mul));
                Vec3 push = player.getLookAngle()
                        .multiply(0.55, 0.18, 0.55);
                target.setDeltaMovement(
                        target.getDeltaMovement().add(push));
                target.hurtMarked = true;
            }
            OmniLogic.sync(player);
        });
    }

    /** Release-fire for a charged Twin (TwinCharge):
     *  re-validates everything at release time (suit may
     *  have died / Power drained / slot changed
     *  during the hold), then charges cost + cooldown
     *  ONCE and fires scaled by charge fraction.
     *  Returns false = fizzle, nothing spent. */
    static boolean fireTwin(ServerPlayer player, int slot,
                            float fraction) {
        boolean[] fired = {false};
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.canUseSuitAbilities()
                    || data.isSuitDead()) return;
            SuitDesign design = SuitLogic.wornDesign(data);
            if (design == null) return;
            if (slot != 2) return;
            SuitAbility ability = SuitAbility.TWIN_REPULSOR;
            long now = player.level().getGameTime();
            if (com.omni.event.AdminSettings.cooldownsOn(player)
                    && now < data.suitAbilityCooldownEnd
                            .getOrDefault(ability.id, 0L)) return;
            float cost = ability.powerCost
                    * SuitWorkshop.abilityCostMul(
                            SuitDesign.conditionFraction(
                                    data.suitHp, data.suitMaxHp));
            if (data.totalSuitPower() < cost) return;
            data.spendSuitPower(cost);
            SuitWorkshop.storeWorn(data);
            data.suitAbilityCooldownEnd.put(ability.id,
                    now + ability.cooldownTicks);
            // dev58: release-fire bypassed cast lockout.
            data.castLockoutEnd = Math.max(data.castLockoutEnd,
                    now + 8);
            data.lastAbilityTick = now;
            float mul = sharingFactor(player, data);
            twinRepulsor(player, design, mul, fraction);
            // Beam follows crosshair for its whole life.
            TwinCharge.startFollow(player, fraction, mul);
            // Dev22: no feat signature / laser pew layer.
            // Release brace/recoil replaces the charge pose.
            com.omni.network.ModNetwork.CHANNEL.send(
                    net.minecraftforge.network.PacketDistributor
                            .TRACKING_ENTITY_AND_SELF
                            .with(() -> player),
                    new com.omni.network.SuitCastAnimPacket(
                            player.getId(),
                            ability.animCategory.ordinal(),
                            ability.ordinal(),
                            ability.holdTicks));
            OmniLogic.sync(player);
            fired[0] = true;
        });
        return fired[0];
    }

    /** Universal Twin Repulsor (charged release): both
     *  palms fire beams that merge 32% of the way to the
     *  aim into one huge spiral-wrapped beam. Everything
     *  scales with charge fraction: merged thickness
     *  2.1 x thicknessScale (full = 2.52, sheath diameter
     *  ~0.54), damage 16 x damageScale, AoE/knockback/
     *  sound/shake grow to full. Geometry ribbons +
     *  sparse motes (Fx.beam), no impact flash. */
    private static void twinRepulsor(ServerPlayer player,
                                     SuitDesign design, float mul,
                                     float fraction) {
        Vec3 look = player.getLookAngle();
        Vec3 to = crosshairPoint(player, 64);
        Vec3 left = palm(player, -1,
                SuitPoseMath.TWIN_PALM_SIDE,
                SuitPoseMath.TWIN_PALM_FORWARD);
        Vec3 right = palm(player, 1,
                SuitPoseMath.TWIN_PALM_SIDE,
                SuitPoseMath.TWIN_PALM_FORWARD);
        Vec3 centre = left.add(right).scale(0.5);
        Vec3 merge = centre.lerp(to,
                TwinCharge.MERGE_FRACTION);
        if (player.level() instanceof ServerLevel level) {
            double sideThick = 1.35 * (0.85 + 0.3 * fraction);
            // Side beams live as long as the merged beam
            // (were 16t plain-plan: gone/faded in side
            // captures taken ticks after release).
            Fx.beam(level, left, merge, sideThick, 150,
                    false, 6);
            Fx.beam(level, right, merge, sideThick, 150,
                    false, 6);
            pierce(player, centre, to, 1.1,
                    16f * TwinCharge.damageScale(fraction), design, mul);
            Fx.beam(level, merge, to,
                    2.1 * TwinCharge.thicknessScale(fraction),
                    200, true, 6);
            // Dev22 owner: thunder-strike particle style,
            // not blue motes. Palms crackle electric; the
            // impact spreads branches/rings over ground.
            Fx.thunderSpread(level, to,
                    0.55f + 0.65f * fraction);
            // Twin beam carves where it lands (scaled,
            // no bedrock/protected via UltDestruction).
            com.omni.power.UltDestruction.destroyEllipsoid(
                    level, to, new com.omni.power
                            .UltDestruction.Shape(
                                    1.1 + 0.8 * fraction,
                                    0.9 + 0.6 * fraction,
                                    (int) (24 + 36 * fraction), 0),
                    0x2EA8FF, false);
            float dmgMul = TwinCharge.damageScale(fraction);
            for (LivingEntity e : level.getEntitiesOfClass(
                    LivingEntity.class,
                    new net.minecraft.world.phys.AABB(to, to)
                            .inflate(2.2 + 0.8 * fraction))) {
                if (e == player || AbilityUtil.isOwnPet(player, e)) continue;
                AbilityUtil.hurt(player, e,
                        dmg(design, 16f * dmgMul, mul));
                double kb = 1.0 + 0.7 * fraction;
                e.push(look.x * kb, 0.45, look.z * kb);
            }
            if (fraction >= 0.99f) {
                Fx.shake(player, 0.45f, 0.3f, 6);
            }
        }
        // Dev22 deep release only: sub boom + low rumble,
        // NO laser/pew (suit_pulse removed from Twin).
        AbilityUtil.sound(player,
                ModSounds.SUIT_TWIN_RELEASE.get(),
                0.65f + 0.35f * fraction,
                0.92f - 0.14f * fraction);
    }

    /** Twin follow tick (dev26 owner): during release
     *  the beam re-aims at the CURRENT crosshair every
     *  2 ticks, so sweeping the mouse sweeps the beam.
     *  Short-life ribbons (6t) redrawn = smooth follow,
     *  no static beam left behind. Light tick damage +
     *  throttled carving along the swept path. */
    static void twinFollowTick(ServerPlayer player,
                               float fraction, float mul,
                               long age) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 to = crosshairPoint(player, 64);
        Vec3 left = palm(player, -1,
                SuitPoseMath.TWIN_PALM_SIDE,
                SuitPoseMath.TWIN_PALM_FORWARD);
        Vec3 right = palm(player, 1,
                SuitPoseMath.TWIN_PALM_SIDE,
                SuitPoseMath.TWIN_PALM_FORWARD);
        Vec3 centre = left.add(right).scale(0.5);
        Vec3 merge = centre.lerp(to,
                TwinCharge.MERGE_FRACTION);
        double sideThick = 1.35 * (0.85 + 0.3 * fraction);
        Fx.beam(level, left, merge, sideThick, 90, false, 6);
        Fx.beam(level, right, merge, sideThick, 90, false, 6);
        Fx.beam(level, merge, to,
                2.1 * TwinCharge.thicknessScale(fraction),
                140, true, 6);
        if (age % 4 == 0) {
            SuitDesign[] design = {null};
            OmniCapability.get(player).ifPresent(data ->
                    design[0] = SuitLogic.wornDesign(data));
            pierce(player, centre, to, 1.1,
                    3f * TwinCharge.damageScale(fraction),
                    design[0], mul);
            Fx.thunderSpread(level, to,
                    0.35f + 0.4f * fraction);
        }
        if (age % 8 == 0
                && player.pick(64, 0f, false).getType()
                        == HitResult.Type.BLOCK) {
            com.omni.power.UltDestruction.destroyEllipsoid(
                    level, to,
                    new com.omni.power.UltDestruction.Shape(
                            0.8 + 0.5 * fraction,
                            0.7 + 0.4 * fraction, 16, 0),
                    0x2EA8FF, false);
        }
    }

    /** One back-pod missile: arcing smoke+glow trail from
     *  the pod to the aim point, launch puff at the pod.
     *  Returns the tick delay at which it impacts. */
    private static int launchMissile(ServerPlayer player,
                                     ServerLevel level, double podSide,
                                     Vec3 aim, int delay, int flight) {
        Vec3 from = backPod(player, podSide);
        double dist = from.distanceTo(aim);
        // Control point 35% along, lifted by distance so
        // long shots lob high and short shots still arc
        // clear of the shoulders; fanned out to its side.
        Vec3 control = from.lerp(aim, 0.35)
                .add(0, 2.2 + dist * 0.12, 0)
                .add(rightVec(player).scale(podSide * 1.6));
        Fx.trailArc(level, from, control, aim, delay, flight,
                0xFF9A3D, 150);
        Fx.schedule(level, delay, () -> {
            // dev24: each pod launch gets its own whoosh +
            // smoke puff, staggered with the body jolt.
            AbilityUtil.sound(player, ModSounds.SUIT_MISSILES.get(),
                    0.35f, 1.15f);
            Fx.burst(level,
                    net.minecraft.core.particles
                            .ParticleTypes.LARGE_SMOKE,
                    from, 8, 0.26, 0.03);
            Fx.burst(level, Fx.dust(0xFFD873, 1.1f),
                    from, 6, 0.14, 0.04);
        });
        return delay + flight;
    }

    /** Universal Back Missiles: three missiles arc from the
     *  back pods to the aimed point (entity, block, or max
     *  range) and impact when the trail head arrives.
     *  Aimed blocks are destroyed logically via
     *  UltDestruction (mobGriefing + config + spawn
     *  protection gates, bedrock/protected/block-entity
     *  safe, hardness falloff, repair-tracked, no drops) -
     *  dev15 used raw destroyBlock 3x3x3 with none of that. */
    private static void missiles(ServerPlayer player,
                                 SuitDesign design, float mul,
                                 OmniData data) {
        LivingEntity found = AbilityUtil.targetEntity(player, 48);
        LivingEntity target = found != null
                && !AbilityUtil.isOwnPet(player, found)
                ? found : null;
        AbilityUtil.sound(player, ModSounds.SUIT_MISSILES.get(),
                0.65f, 1.0f);
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 aim = aimPoint(player, 64, target);
        boolean aimIsBlock = !targetIsAim(player, 64, target)
                && player.pick(64, 0f, false).getType()
                        == HitResult.Type.BLOCK;
        double[] pods = {-0.46, 0.46, 0};
        for (int i = 0; i < 3; i++) {
            int impact = launchMissile(player, level, pods[i],
                    aim, i * 3, 11 + i);
            // Each missile bites its own small crater /
            // share of the hit, slightly offset, on impact.
            Vec3 bite = aim.add(rightVec(player)
                    .scale((i - 1) * 0.7))
                    .add(0, i == 1 ? 0.4 : 0, 0);
            Fx.schedule(level, impact, () -> {
                if (player.level() != level) return;
                // dev25: bigger AoE + deep explosion/debris.
                Fx.burst(level, Fx.dust(0xFF8A3D, 1.4f),
                        bite, 22, 0.8, 0.16);
                Fx.burst(level, net.minecraft.core.particles
                        .ParticleTypes.LARGE_SMOKE,
                        bite, 12, 0.7, 0.08);
                Fx.burst(level, net.minecraft.core.particles
                        .ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        bite, 8, 0.5, 0.05);
                level.playSound(null, bite.x, bite.y, bite.z,
                        net.minecraft.sounds.SoundEvents
                                .GENERIC_EXPLODE,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        1.2f, 0.55f);
                for (LivingEntity e : level.getEntitiesOfClass(
                        LivingEntity.class,
                        new net.minecraft.world.phys.AABB(bite, bite)
                                .inflate(3.5))) {
                    if (e == player
                            || AbilityUtil.isOwnPet(player, e)) {
                        continue;
                    }
                    double d = e.position().distanceTo(bite);
                    float fall = (float) Math.max(0.35,
                            1.0 - d / 5.0);
                    AbilityUtil.hurt(player, e,
                            dmg(design, 7f * fall, mul));
                    if (!e.fireImmune()) {
                        e.setSecondsOnFire(5);
                    }
                    e.push((e.getX() - bite.x) * 0.12, 0.35,
                            (e.getZ() - bite.z) * 0.12);
                }
                // Missile fire ignites flammables around
                // the crater (gated + capped, vanilla
                // spread takes over).
                com.omni.power.EmberFire.igniteAround(
                        level, player, bite, 1.6);
                com.omni.power.UltDestruction
                        .destroyEllipsoid(level, bite,
                                new com.omni.power
                                        .UltDestruction.Shape(
                                        2.0, 1.7, 70, 0),
                                0xFF8A3D, false);
            });
        }
        // Entity hit lands with the first missile, if the
        // target is still near the aimed point.
        if (target != null && targetIsAim(player, 64, target)) {
            Fx.schedule(level, 11, () -> {
                if (!player.isAlive() || !target.isAlive()
                        || player.level() != level
                        || AbilityUtil.isOwnPet(player, target)
                        || target.getEyePosition()
                                .distanceTo(aim) > 3.5) {
                    return;
                }
                // Dent + scorch the ground under the target
                // (gated + repair-tracked, as before).
                com.omni.power.UltDestruction.crackSurface(level,
                        target.position(), 1.5, 10, 1.6f, 0,
                        0xFF8A3D);
                com.omni.power.UltDestruction.scorchSurface(level,
                        target.position(), 1.8, 6,
                        net.minecraft.world.level.block.Blocks
                                .BLACKSTONE);
                AbilityUtil.hurt(player, target,
                        dmg(design, 9f, mul));
                if (!target.fireImmune()) {
                    target.setSecondsOnFire(5);
                }
            });
        }
    }



    /** Pierce: damage every entity near beam segment, falloff. */
    private static void pierce(ServerPlayer player, Vec3 from, Vec3 to,
                               double radius, float baseDmg,
                               SuitDesign design, float mul) {
        pierce(player, from, to, radius, baseDmg, design, mul, 0);
    }

    /** Pierce + optional burn (dev26 owner: Repulsor sets
     *  fire - entities burn burnSeconds, logical). */
    private static void pierce(ServerPlayer player, Vec3 from, Vec3 to,
                               double radius, float baseDmg,
                               SuitDesign design, float mul,
                               int burnSeconds) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 seg = to.subtract(from);
        double lenSq = Math.max(0.01, seg.lengthSqr());
        var box = new net.minecraft.world.phys.AABB(from, to).inflate(radius + 1);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (e == player || AbilityUtil.isOwnPet(player, e)) continue;
            Vec3 c = e.position().add(0, e.getBbHeight() / 2, 0);
            double t = Math.max(0, Math.min(1,
                    c.subtract(from).dot(seg) / lenSq));
            double d = c.distanceTo(from.add(seg.scale(t)));
            if (d > radius + e.getBbWidth() / 2) continue;
            float fall = (float) Math.max(0.4, 1.0 - t * 0.45 - d * 0.12);
            AbilityUtil.hurt(player, e, dmg(design, baseDmg * fall, mul));
            if (burnSeconds > 0 && !e.fireImmune()) {
                e.setSecondsOnFire(burnSeconds);
            }
        }
    }


    // ---- Dev28 per-suit exclusives (slot 4 + ult) ----

    private static java.util.List<LivingEntity> enemies(
            ServerPlayer player, ServerLevel level,
            Vec3 center, double radius) {
        java.util.List<LivingEntity> out =
                new java.util.ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class,
                new net.minecraft.world.phys.AABB(center, center)
                        .inflate(radius))) {
            if (e != player && e.isAlive() && !e.isSpectator()
                    && !AbilityUtil.isOwnPet(player, e)
                    && e.position().distanceTo(center) <= radius) {
                out.add(e);
            }
        }
        return out;
    }

    private static void effect(LivingEntity e,
            net.minecraft.world.effect.MobEffect type,
            int ticks, int amp) {
        e.addEffect(new net.minecraft.world.effect
                .MobEffectInstance(type, ticks, amp,
                false, true, true));
    }

    private static void exclusiveCast(ServerPlayer player,
            SuitDesign design, SuitExclusive ex, float mul) {
        if (!(player.level() instanceof ServerLevel level)) return;
        switch (ex) {
            case CRYO_SNARE -> cryoSnare(player, level, design, ex, mul);
            case GLACIAL_CATACLYSM -> glacial(player, level, design, ex, mul);
            case GRAVITY_WELL -> gravityWell(player, level, design, ex, mul, false);
            case EVENT_HORIZON -> gravityWell(player, level, design, ex, mul, true);
            case SOLAR_FLARE -> solarFlare(player, level, design, ex, mul);
            case SUNFALL_BARRAGE -> sunfall(player, level, design, ex, mul);
            case ARC_CHAIN -> arcChain(player, level, design, ex, mul);
            case TEMPEST_OVERCHARGE -> twinThunderStream(player, level, design, ex, mul);
        }
    }


    // ---- Dev31 visible 3D reads (owner: "if its freeze
    // make it freeze so a 3d player can see he is
    // freezing"). Real geometry/blocks/entities, not
    // particles alone: ice cages + crystal spikes,
    // orbiting debris + black core, fire pillars/bolts,
    // jagged arcs + real visual lightning. ----

    /** Encase one enemy in a real translucent ICE cage
     *  (3x3 ring + cap, TempBlocks-registered, melts),
     *  crystal spikes at its feet, vanilla frost overlay
     *  maxed, movement stopped. Bosses / gated terrain:
     *  spikes + deep freeze only, no cage. Returns true
     *  if a cage was placed. */
    private static boolean encaseIce(ServerPlayer player,
            ServerLevel level, LivingEntity e, int ticks) {
        // WINTERFALL cannot freeze at all.
        if (com.omni.power.impl.FrostPower.cannotFreeze(e))
            return false;
        e.setTicksFrozen(Math.max(e.getTicksFrozen(),
                e.getTicksRequiredToFreeze() + 60));
        effect(e, net.minecraft.world.effect.MobEffects
                .MOVEMENT_SLOWDOWN, ticks, 4);
        e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
        e.hurtMarked = true;
        // Crystal spikes erupting around the body.
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + 0.4;
            Vec3 at = e.position().add(Math.cos(a) * 0.95, 0,
                    Math.sin(a) * 0.95);
            com.omni.entity.IceCrystalEntity.spike(level, at,
                    1.7f + (i % 2) * 0.5f, i % 2 == 0 ? 12f : -10f,
                    (float) Math.toDegrees(a), ticks + 12);
        }
        boolean boss = e.getType() == net.minecraft.world.entity
                        .EntityType.WARDEN
                || e.getType() == net.minecraft.world.entity
                        .EntityType.ENDER_DRAGON
                || e.getType() == net.minecraft.world.entity
                        .EntityType.WITHER;
        if (boss || !com.omni.power.UltDestruction
                .terrainAllowed(level, e.position())) return false;
        var base = e.blockPosition();
        int rows = Math.max(2, Math.min(3,
                (int) Math.ceil(e.getBbHeight())));
        java.util.List<net.minecraft.core.BlockPos> placed =
                new java.util.ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                for (int dy = 0; dy < rows; dy++) {
                    placeIceBlock(level, base.offset(dx, dy, dz), placed);
                }
            }
        }
        placeIceBlock(level, base.above(rows), placed);
        if (placed.isEmpty()) return false;
        Fx.soundAt(level, e.position(),
                net.minecraft.sounds.SoundEvents.GLASS_PLACE,
                1.0f, 0.75f);
        Fx.schedule(level, ticks, () -> {
            for (var pos : placed) {
                if (level.getBlockState(pos).is(
                        net.minecraft.world.level.block.Blocks.ICE)) {
                    level.setBlock(pos, net.minecraft.world.level
                            .block.Blocks.AIR.defaultBlockState(), 3);
                    Fx.burst(level, net.minecraft.core.particles
                            .ParticleTypes.SNOWFLAKE,
                            pos.getCenter(), 5, 0.35, 0.06);
                }
                com.omni.power.TempBlocks.unregister(level, pos);
            }
            Fx.soundAt(level, e.position(),
                    net.minecraft.sounds.SoundEvents.GLASS_BREAK,
                    0.8f, 1.35f);
        });
        return true;
    }

    private static void placeIceBlock(ServerLevel level,
            net.minecraft.core.BlockPos pos,
            java.util.List<net.minecraft.core.BlockPos> placed) {
        var state = level.getBlockState(pos);
        if (!state.isAir() && !state.canBeReplaced()) return;
        if (!com.omni.power.UltDestruction.allowedAt(level, pos)) return;
        com.omni.power.TempBlocks.register(level, pos, state);
        level.setBlock(pos, net.minecraft.world.level.block
                .Blocks.ICE.defaultBlockState(), 3);
        placed.add(pos.immutable());
    }

    /** Ring of real erupting ice-crystal spike models. */
    private static void spikeRing(ServerLevel level, Vec3 c,
            double radius, int count, float height, int life) {
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            double x = c.x + Math.cos(a) * radius;
            double z = c.z + Math.sin(a) * radius;
            int gy = level.getHeight(net.minecraft.world.level
                    .levelgen.Heightmap.Types
                    .MOTION_BLOCKING_NO_LEAVES,
                    (int) Math.floor(x), (int) Math.floor(z));
            double y = Math.abs(gy - c.y) <= 3 ? gy : c.y;
            com.omni.entity.IceCrystalEntity.spike(level,
                    new Vec3(x, y, z),
                    height * (0.8f + (i % 3) * 0.22f),
                    i % 2 == 0 ? 14f : -11f,
                    (float) Math.toDegrees(a), life);
        }
    }

    /** Jagged lightning arc: white core segments with
     *  blue sheath offsets, never a straight line. */
    private static void jaggedArc(ServerLevel level, Vec3 from,
            Vec3 to, int rgb) {
        jaggedArc(level, from, to, rgb, 30);
    }

    private static void jaggedArc(ServerLevel level, Vec3 from,
            Vec3 to, int rgb, int lifetimeTicks) {
        int segs = 7;
        Vec3 dir = to.subtract(from);
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 0.001) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = dir.cross(side).normalize();
        Vec3 prev = from;
        java.util.Random rng = new java.util.Random(
                level.getGameTime() * 31 + from.hashCode());
        for (int i = 1; i <= segs; i++) {
            double t = (double) i / segs;
            double amp = Math.sin(t * Math.PI) * 0.38;
            Vec3 p = (i == segs) ? to : from.lerp(to, t)
                    .add(side.scale((rng.nextDouble() - 0.5) * 2 * amp))
                    .add(up.scale((rng.nextDouble() - 0.5) * 2 * amp));
            Fx.line(level, Fx.dust(0xFFFFFF, 1.9f), prev, p,
                    0.16, lifetimeTicks);
            Fx.line(level, Fx.dust(rgb, 1.6f), prev, p,
                    0.22, lifetimeTicks);
            prev = p;
        }
        Fx.burst(level, net.minecraft.core.particles
                .ParticleTypes.ELECTRIC_SPARK, to, 18, 0.4, 0.12);
    }

    /** Real vanilla lightning bolt model, visual-only
     *  (our damage numbers land separately, no double
     *  vanilla damage/fire). */
    private static void lightningVisual(ServerPlayer player,
            ServerLevel level, Vec3 pos) {
        var bolt = net.minecraft.world.entity.EntityType
                .LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(pos.x, pos.y, pos.z);
        bolt.setCause(player);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
    }

    /** Gravity read: black core block + real debris
     *  blocks orbiting and spiralling into the centre,
     *  so anyone sees matter being pulled in. */
    private static void gravityDebris(ServerLevel level, Vec3 c,
            double radius, int ticks, boolean ult) {
        var states = new net.minecraft.world.level.block
                .state.BlockState[] {
            net.minecraft.world.level.block.Blocks.STONE_SLAB
                    .defaultBlockState(),
            net.minecraft.world.level.block.Blocks.COBBLESTONE_SLAB
                    .defaultBlockState(),
            net.minecraft.world.level.block.Blocks.OBSIDIAN
                    .defaultBlockState(),
            net.minecraft.world.level.block.Blocks.DEEPSLATE_TILE_SLAB
                    .defaultBlockState() };
        java.util.List<net.minecraft.world.entity.item
                .FallingBlockEntity> debris =
                new java.util.ArrayList<>();
        int count = ult ? 14 : 9;
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            var b = net.minecraft.world.entity.item
                    .FallingBlockEntity.fall(level,
                    net.minecraft.core.BlockPos.containing(
                            c.add(Math.cos(a) * radius, 0,
                                    Math.sin(a) * radius)),
                    states[i % states.length]);
            b.setNoGravity(true);
            b.setDeltaMovement(Vec3.ZERO);
            b.dropItem = false;
            b.disableDrop();
            b.setHurtsEntities(0f, 0);
            b.time = 1;
            debris.add(b);
        }
        var core = net.minecraft.world.entity.item
                .FallingBlockEntity.fall(level,
                net.minecraft.core.BlockPos.containing(c),
                net.minecraft.world.level.block.Blocks
                        .BLACK_CONCRETE.defaultBlockState());
        core.setNoGravity(true);
        core.setDeltaMovement(Vec3.ZERO);
        core.dropItem = false;
        core.disableDrop();
        core.setHurtsEntities(0f, 0);
        core.time = 1;
        int steps = Math.max(2, ticks / 2);
        Fx.repeat(level, 2, steps, step -> {
            double t = (double) step / steps;
            double r = radius * (1.0 - 0.72 * t);
            for (int i = 0; i < debris.size(); i++) {
                var b = debris.get(i);
                if (!b.isAlive()) continue;
                double a = i * Math.PI * 2 / debris.size()
                        + t * Math.PI * (ult ? 5 : 4);
                b.setPos(c.x + Math.cos(a) * r - 0.5,
                        c.y + 0.9 + Math.sin(t * Math.PI * 2 + i) * 0.55,
                        c.z + Math.sin(a) * r - 0.5);
                b.setDeltaMovement(Vec3.ZERO);
                b.hurtMarked = true;
            }
            if (core.isAlive()) {
                core.setPos(c.x - 0.5,
                        c.y + 0.9 + Math.sin(t * Math.PI * 4) * 0.12,
                        c.z - 0.5);
                core.setDeltaMovement(Vec3.ZERO);
                core.hurtMarked = true;
            }
        });
        Fx.schedule(level, ticks + 2, () -> {
            for (var b : debris) if (b.isAlive()) b.discard();
            if (core.isAlive()) core.discard();
        });
    }

    /** Solar read: a standing pillar of real flame
     *  around the impact, ground ignited in a disc. */
    private static void firePillar(ServerPlayer player,
            ServerLevel level, Vec3 c, double radius,
            int ticks) {
        com.omni.power.EmberFire.igniteAround(level, player, c,
                radius);
        Fx.spiral(level, net.minecraft.core.particles
                .ParticleTypes.FLAME, c, radius * 0.7, 3.4,
                12, 1);
        Fx.spiral(level, Fx.dust(0xFFC84D, 1.8f), c,
                radius * 0.45, 3.8, 26, 1);
        Fx.line(level, Fx.dust(0xFFF3B0, 2.0f),
                c.add(0, 0.2, 0), c.add(0, 3.6, 0), 0.22);
        Fx.repeat(level, 4, Math.max(2, ticks / 4), step -> {
            for (int i = 0; i < 7; i++) {
                double a = Math.random() * Math.PI * 2;
                double r = Math.sqrt(Math.random()) * radius;
                Fx.burst(level, net.minecraft.core.particles
                        .ParticleTypes.FLAME,
                        c.add(Math.cos(a) * r,
                                Math.random() * 2.6,
                                Math.sin(a) * r),
                        2, 0.18, 0.04);
            }
            Fx.burst(level, net.minecraft.core.particles
                    .ParticleTypes.LAVA, c.add(0, 0.4, 0),
                    3, radius * 0.5, 0.06);
        });
    }

    /** Solar bolt: gold-white flame column from sky to
     *  ground (never the blue repulsor beam). */
    private static void solarBolt(ServerLevel level, Vec3 from,
            Vec3 hit, int rgb) {
        Fx.line(level, Fx.dust(0xFFF3B0, 2.0f), from, hit, 0.18);
        Fx.line(level, Fx.dust(rgb, 1.8f), from, hit, 0.26);
        Fx.burst(level, net.minecraft.core.particles
                .ParticleTypes.FLAME, hit.add(0, 0.5, 0),
                7, 0.6, 0.08);
        Fx.burst(level, net.minecraft.core.particles
                .ParticleTypes.LAVA, hit.add(0, 0.3, 0),
                6, 0.6, 0.09);
    }

    /** MODEL22 slot4: aimed freeze zone; enemies are
     *  visibly encased in real ice (dev31). */
    private static void cryoSnare(ServerPlayer player,
            ServerLevel level, SuitDesign design,
            SuitExclusive ex, float mul) {
        Vec3 c = crosshairPoint(player, 56);
        Fx.expandingRing(level, Fx.dust(ex.rgb, 1.7f), c,
                0.4, 5.0, 9, 1);
        Fx.spiral(level, Fx.dust(0xE8FBFF, 1.3f), c,
                2.6, 2.6, 18, 1);
        Fx.burst(level, net.minecraft.core.particles
                .ParticleTypes.SNOWFLAKE, c.add(0, 0.5, 0),
                42, 1.8, 0.05);
        com.omni.power.UltDestruction.freezeSurface(
                level, c, 5.0, 48);
        spikeRing(level, c, 4.4, 10, 2.3f, 70);
        int encased = 0;
        for (LivingEntity e : enemies(player, level, c, 5.0)) {
            AbilityUtil.hurt(player, e, dmg(design, ex.damage, mul));
            if (encased < 6) {
                encaseIce(player, level, e, 64);
                encased++;
            } else {
                effect(e, net.minecraft.world.effect.MobEffects
                        .MOVEMENT_SLOWDOWN, 90, 2);
                e.setTicksFrozen(Math.max(e.getTicksFrozen(),
                        e.getTicksRequiredToFreeze() + 40));
            }
        }
        AbilityUtil.sound(player, ModSounds.SUIT_SHIELD.get(),
                0.75f, 1.45f);
    }

    /** MODEL22 ult: 3 expanding ice waves around suit. */
    private static void glacial(ServerPlayer player,
            ServerLevel level, SuitDesign design,
            SuitExclusive ex, float mul) {
        Vec3 c = player.position().add(0, 0.25, 0);
        float[] waveDmg = {8f, 7f, 7f}; // total = ex.damage
        for (int wave = 0; wave < 3; wave++) {
            int w = wave;
            double radius = 4.0 + wave * 3.0;
            Fx.schedule(level, wave * 10, () -> {
                if (!player.isAlive() || player.level() != level) return;
                Fx.expandingRing(level, Fx.dust(ex.rgb, 1.9f),
                        c, Math.max(0.5, radius - 3), radius, 10, 1);
                Fx.spokes(level, Fx.dust(0x7FE7FF, 1.5f),
                        c, radius, 14);
                Fx.burst(level, net.minecraft.core.particles
                        .ParticleTypes.SNOWFLAKE,
                        c.add(0, 0.7, 0), 36, radius * 0.45, 0.06);
                spikeRing(level, c, radius, 12 + w * 4,
                        2.6f + w * 0.5f, 76);
                com.omni.power.UltDestruction.freezeSurface(
                        level, c, radius, 64);
                for (LivingEntity e : enemies(player, level, c, radius)) {
                    if (e.position().distanceTo(c) < radius - 3.4
                            && w > 0) continue;
                    AbilityUtil.hurt(player, e,
                            dmg(design, waveDmg[w], mul));
                    // Visibly frozen solid in ice, not
                    // just slowed (dev31 owner read).
                    encaseIce(player, level, e, 56);
                }
                com.omni.power.UltDestruction.crackSurface(
                        level, c, radius, 18, 2.2f, 0, ex.rgb);
                AbilityUtil.sound(player,
                        ModSounds.SUIT_ULT_FIRE.get(),
                        0.8f, 1.25f - w * 0.12f);
            });
        }
        Fx.shake(player, 0.55f, 0.3f, 8);
    }

    /** MODEL23 slot4 pull well; ult = bigger pull + crush. */
    private static void gravityWell(ServerPlayer player,
            ServerLevel level, SuitDesign design,
            SuitExclusive ex, float mul, boolean ult) {
        Vec3 c = ult ? player.position().add(0, 1.4, 0)
                .add(player.getLookAngle().scale(7.0))
                : crosshairPoint(player, 56).add(0, 0.8, 0);
        double radius = ult ? 12.0 : 7.0;
        int pulses = ult ? 18 : 12;
        Fx.vortex(level, net.minecraft.core.particles
                        .ParticleTypes.PORTAL,
                Fx.dust(ex.rgb, 1.7f), c.add(0, -1, 0),
                ult ? 4.5 : 3.0, 3.2, 4, 28);
        Fx.expandingRing(level, Fx.dust(ex.rgb, 1.6f), c,
                radius, 0.6, 12, 2);
        gravityDebris(level, c, ult ? 5.5 : 3.8,
                pulses * 4, ult);
        if (!ult) {
            for (LivingEntity e : enemies(player, level, c, radius)) {
                AbilityUtil.hurt(player, e,
                        dmg(design, ex.damage, mul));
            }
        }
        Fx.repeat(level, 4, pulses, step -> {
            if (!player.isAlive() || player.level() != level) return;
            for (var e : level.getEntities(player,
                    new net.minecraft.world.phys.AABB(c, c)
                            .inflate(radius))) {
                if (e instanceof LivingEntity le
                        && AbilityUtil.isOwnPet(player, le)) continue;
                Vec3 to = c.subtract(e.position()
                        .add(0, e.getBbHeight() / 2, 0));
                double d = Math.max(0.6, to.length());
                if (d > radius) continue;
                Vec3 pull = to.normalize()
                        .scale((ult ? 0.34 : 0.24)
                                * Math.min(1.6, radius / d));
                // Tangential orbit + lift: bodies visibly
                // circle the well instead of sliding.
                Vec3 tangent = new Vec3(-to.z, 0, to.x);
                if (tangent.lengthSqr() > 0.001) {
                    tangent = tangent.normalize()
                            .scale(ult ? 0.16 : 0.11);
                }
                e.setDeltaMovement(e.getDeltaMovement()
                        .scale(0.72).add(pull).add(tangent)
                        .add(0, 0.055, 0));
                e.hurtMarked = true;
                if (e instanceof LivingEntity le) {
                    le.setYRot(le.getYRot() + (ult ? 14f : 9f));
                    if (step % 2 == 0) {
                        Fx.line(level, Fx.dust(ex.rgb, 1.4f),
                                le.position().add(0,
                                        le.getBbHeight() * 0.6, 0),
                                c, 0.45);
                    }
                }
                if (e instanceof LivingEntity le && ult) {
                    effect(le, net.minecraft.world.effect.MobEffects
                            .MOVEMENT_SLOWDOWN, 30, 1);
                }
            }
        });
        AbilityUtil.sound(player, ModSounds.SUIT_ULT_CHARGE.get(),
                ult ? 1.0f : 0.65f, ult ? 0.55f : 0.8f);
        if (ult) {
            Fx.schedule(level, pulses * 4 + 4, () -> {
                if (!player.isAlive() || player.level() != level) return;
                Fx.expandingRing(level, Fx.dust(ex.rgb, 2.0f),
                        c, 0.5, 7.0, 10, 1);
                Fx.burst(level, net.minecraft.core.particles
                        .ParticleTypes.REVERSE_PORTAL, c,
                        70, 1.2, 0.22);
                for (LivingEntity e : enemies(player, level, c, 8.0)) {
                    AbilityUtil.hurt(player, e,
                            dmg(design, ex.damage, mul));
                    effect(e, net.minecraft.world.effect.MobEffects
                            .BLINDNESS, 70, 0);
                    effect(e, net.minecraft.world.effect.MobEffects
                            .WEAKNESS, 120, 1);
                    Vec3 away = e.position().subtract(c);
                    if (away.lengthSqr() > 0.01) {
                        away = away.normalize().scale(1.5);
                        e.push(away.x, 0.75, away.z);
                    }
                }
                com.omni.power.UltDestruction.destroyEllipsoid(
                        level, c, new com.omni.power.UltDestruction
                                .Shape(3.0, 2.4, 150, 0),
                        ex.rgb, false);
                level.playSound(null, c.x, c.y, c.z,
                        net.minecraft.sounds.SoundEvents
                                .GENERIC_EXPLODE,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        1.5f, 0.45f);
                Fx.shake(player, 0.7f, 0.4f, 10);
            });
        }
    }

    /** MODEL24 slot4: aimed burn/blind/knockback flare. */
    private static void solarFlare(ServerPlayer player,
            ServerLevel level, SuitDesign design,
            SuitExclusive ex, float mul) {
        Vec3 c = crosshairPoint(player, 56);
        Fx.expandingRing(level, Fx.dust(ex.rgb, 1.8f), c,
                0.3, 5.5, 8, 1);
        Fx.burst(level, net.minecraft.core.particles
                .ParticleTypes.FLAME, c, 46, 1.1, 0.13);
        Fx.burst(level, Fx.dust(0xFFF3B0, 1.5f), c,
                30, 0.8, 0.10);
        for (LivingEntity e : enemies(player, level, c, 5.5)) {
            AbilityUtil.hurt(player, e, dmg(design, ex.damage, mul));
            if (!e.fireImmune()) e.setSecondsOnFire(8);
            effect(e, net.minecraft.world.effect.MobEffects
                    .BLINDNESS, 65, 0);
            Vec3 away = e.position().subtract(c);
            if (away.lengthSqr() > 0.01) {
                away = away.normalize().scale(0.95);
                e.push(away.x, 0.42, away.z);
            }
        }
        firePillar(player, level, c, 3.2, 44);
        AbilityUtil.sound(player, ModSounds.SUIT_PULSE.get(),
                0.85f, 0.72f);
    }

    /** MODEL24 ult: 12 solar bolts rain over 2 seconds. */
    private static void sunfall(ServerPlayer player,
            ServerLevel level, SuitDesign design,
            SuitExclusive ex, float mul) {
        Vec3 c = crosshairPoint(player, 64);
        java.util.Random rng = new java.util.Random(
                player.getUUID().hashCode()
                        ^ level.getGameTime());
        for (int i = 0; i < 12; i++) {
            double a = rng.nextDouble() * Math.PI * 2;
            double r = Math.sqrt(rng.nextDouble()) * 6.5;
            Vec3 hit = c.add(Math.cos(a) * r, 0,
                    Math.sin(a) * r);
            Vec3 from = hit.add(0, 18, 0);
            Fx.schedule(level, i * 4, () -> {
                if (!player.isAlive() || player.level() != level) return;
                solarBolt(level, from, hit, ex.rgb);
                firePillar(player, level, hit, 1.7, 28);
                Fx.expandingRing(level, Fx.dust(ex.rgb, 1.5f),
                        hit, 0.2, 2.6, 6, 1);
                for (LivingEntity e : enemies(player, level, hit, 2.8)) {
                    AbilityUtil.hurt(player, e,
                            dmg(design, ex.damage, mul));
                    if (!e.fireImmune()) e.setSecondsOnFire(5);
                }
                com.omni.power.EmberFire.igniteAround(
                        level, player, hit, 1.3);
                com.omni.power.UltDestruction.destroyEllipsoid(
                        level, hit, new com.omni.power.UltDestruction
                                .Shape(1.15, 0.9, 22, 0),
                        ex.rgb, false);
                level.playSound(null, hit.x, hit.y, hit.z,
                        net.minecraft.sounds.SoundEvents
                                .GENERIC_EXPLODE,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        0.75f, 0.85f);
            });
        }
        Fx.shake(player, 0.45f, 0.25f, 8);
        AbilityUtil.sound(player, ModSounds.SUIT_ULT_FIRE.get(),
                0.9f, 0.85f);
    }

    /** MODEL25 slot4: chain jumps to nearest unhit enemy. */
    private static void arcChain(ServerPlayer player,
            ServerLevel level, SuitDesign design,
            SuitExclusive ex, float mul) {
        LivingEntity first = crosshairTarget(player, 56);
        if (first == null || AbilityUtil.isOwnPet(player, first)) {
            Vec3 c = crosshairPoint(player, 56);
            jaggedArc(level, palm(player, 1),
                    c.add(0, 0.4, 0), ex.rgb);
            Fx.thunderSpread(level, c, 0.75f);
            AbilityUtil.sound(player, ModSounds.SUIT_PULSE.get(),
                    0.7f, 1.5f);
            return;
        }
        java.util.Set<java.util.UUID> hit =
                new java.util.HashSet<>();
        // Staggered jumps (dev31): each arc visibly leaps
        // enemy to enemy instead of all flashing at once.
        arcJump(player, level, design, ex, mul, first,
                palm(player, 1), ex.damage, hit, 0);
        AbilityUtil.sound(player, ModSounds.SUIT_PULSE.get(),
                0.8f, 1.55f);
    }


    private static void arcJump(ServerPlayer player,
            ServerLevel level, SuitDesign design,
            SuitExclusive ex, float mul, LivingEntity current,
            Vec3 from, float dmgNow,
            java.util.Set<java.util.UUID> hit, int jump) {
        if (current == null || jump >= 6 || !current.isAlive()) return;
        Vec3 to = current.position()
                .add(0, current.getBbHeight() * 0.75, 0);
        jaggedArc(level, from, to, ex.rgb);
        Fx.thunderSpread(level,
                current.position().add(0, 0.15, 0), 0.55f);
        boolean wasGlowing = current.isCurrentlyGlowing();
        current.setGlowingTag(true);
        LivingEntity struck = current;
        Fx.schedule(level, 24, () -> {
            if (struck.isAlive() && !wasGlowing) {
                struck.setGlowingTag(false);
            }
        });
        AbilityUtil.hurt(player, current,
                dmg(design, dmgNow, mul));
        effect(current, net.minecraft.world.effect.MobEffects
                .MOVEMENT_SLOWDOWN, 35, 1);
        hit.add(current.getUUID());
        LivingEntity next = null;
        double best = 9.0;
        for (LivingEntity e : enemies(player, level,
                current.position(), 9.0)) {
            if (hit.contains(e.getUUID())) continue;
            double d = e.position().distanceTo(current.position());
            if (d < best) { best = d; next = e; }
        }
        LivingEntity nextF = next;
        float nextDmg = dmgNow * 0.78f;
        Fx.schedule(level, 3, () -> arcJump(player, level,
                design, ex, mul, nextF, to, nextDmg, hit,
                jump + 1));
    }

    /** MODEL25 ult (dev32): Twin Thunder Stream.
     *  Continuous thunder from BOTH palms to the exact
     *  crosshair for 5.5s, re-aimed every pulse - sweep
     *  the mouse, both streams sweep. Distinct from the
     *  TEMPEST power: no sky strikes, no chain jumps, no
     *  storm field; this is a held two-hand channel with
     *  jagged arcs, tick damage and block carving. */
    private static void twinThunderStream(ServerPlayer player,
            ServerLevel level, SuitDesign design,
            SuitExclusive ex, float mul) {
        ThunderStream.begin(player, mul);
        AbilityUtil.sound(player, ModSounds.SUIT_ULT_FIRE.get(),
                0.95f, 1.25f);
        Fx.shake(player, 0.35f, 0.22f, 7);
    }

    /** One Thunder Stream pulse (ThunderStream tick):
     *  both palms -> crosshair jagged arcs every 2t,
     *  pierce damage every 4t, gated carving every 8t. */
    static void thunderStreamTick(ServerPlayer player,
                                  float mul, long age) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        SuitExclusive ex = SuitExclusive.TEMPEST_OVERCHARGE;
        Vec3 to = crosshairPoint(player, ThunderStream.RANGE);
        Vec3 left = palm(player, -1,
                SuitPoseMath.TWIN_PALM_SIDE,
                SuitPoseMath.TWIN_PALM_FORWARD);
        Vec3 right = palm(player, 1,
                SuitPoseMath.TWIN_PALM_SIDE,
                SuitPoseMath.TWIN_PALM_FORWARD);
        Vec3 centre = left.add(right).scale(0.5);
        // Both hands shoot thunder, straight from the
        // palms (no balls), converging on the crosshair.
        // Geometry ribbons carry the continuous stream
        // read; jagged arcs crackle over them (dev32
        // proof: arcs alone read as faint sparks).
        Fx.beam(level, left, to, 1.1, 60, false, 8);
        Fx.beam(level, right, to, 1.1, 60, false, 8);
        jaggedArc(level, left, to, ex.rgb, 8);
        jaggedArc(level, right, to, ex.rgb, 8);
        // Branching arcs off each stream's mid-point so
        // it reads as living thunder, not two beams.
        if (age % 4 == 0) {
            Vec3 look = player.getLookAngle();
            Vec3 side = rightVec(player);
            double wob = ((age / 4) % 2 == 0) ? 1 : -1;
            jaggedArc(level, left.lerp(to, 0.55),
                    to.add(side.scale(0.9 * wob))
                            .add(0, 0.5, 0), ex.rgb, 8);
            jaggedArc(level, right.lerp(to, 0.55),
                    to.add(side.scale(-0.9 * wob))
                            .add(0, -0.3, 0), ex.rgb, 8);
            Fx.burst(level, net.minecraft.core.particles
                            .ParticleTypes.ELECTRIC_SPARK,
                    to, 10, 0.45, 0.10);
        }
        if (ThunderStream.damagePulse(age)) {
            SuitDesign design = SuitDesign.MODEL25;
            // dev58: reset invuln BEFORE pierce so the
            // pulse lands once; a second hurt() after
            // pierce double-damaged the crosshair target.
            LivingEntity preTarget = crosshairTarget(
                    player, ThunderStream.RANGE);
            if (preTarget != null) preTarget.invulnerableTime = 0;
            pierce(player, centre, to, 1.15,
                    ex.damage, design, mul);
            // Crosshair target takes the stream full-on
            // plus a brief stagger; pets/owner excluded
            // by crosshairTarget + isOwnPet check.
            LivingEntity target = crosshairTarget(
                    player, ThunderStream.RANGE);
            if (target != null
                    && !AbilityUtil.isOwnPet(player, target)) {
                // Continuous stream: vanilla 10t invuln
                // frames would eat most 4t pulses.
                effect(target, net.minecraft.world.effect
                                .MobEffects.MOVEMENT_SLOWDOWN,
                        16, 1);
                boolean wasGlowing =
                        target.isCurrentlyGlowing();
                target.setGlowingTag(true);
                LivingEntity struck = target;
                Fx.schedule(level, 10, () -> {
                    if (struck.isAlive() && !wasGlowing
                            && !ThunderStream
                                    .isActive(player)) {
                        struck.setGlowingTag(false);
                    }
                });
            }
            // Small impact crackle only - full
            // thunderSpread every 4t was a shard cloud.
            Fx.burst(level, net.minecraft.core.particles
                            .ParticleTypes.ELECTRIC_SPARK,
                    to, 8, 0.4, 0.10);
        }
        // Destruction: the stream carves the aimed blocks
        // (gated UltDestruction - no bedrock/protected/
        // block-entities, repair-tracked, no drops).
        var blockHit = player.pick(ThunderStream.RANGE,
                0f, false);
        if (ThunderStream.carvePulse(age)
                && blockHit.getType() == HitResult.Type.BLOCK) {
            // Carve the WALL the crosshair ray reaches,
            // even when an enemy stands in front of it
            // (dev32 proof: carving at the husk point
            // never reached the wall behind).
            Vec3 carveAt = blockHit.getLocation();
            com.omni.power.UltDestruction.destroyEllipsoid(
                    level, carveAt,
                    new com.omni.power.UltDestruction.Shape(
                            1.15, 0.95, 36, 0),
                    ex.rgb, false);
            Fx.burst(level, net.minecraft.core.particles
                            .ParticleTypes.ELECTRIC_SPARK,
                    carveAt, 14, 0.7, 0.14);
            level.playSound(null, carveAt.x, carveAt.y,
                    carveAt.z,
                    net.minecraft.sounds.SoundEvents
                            .GENERIC_EXPLODE,
                    net.minecraft.sounds.SoundSource.PLAYERS,
                    0.55f, 1.15f);
        }
        if (age % 10 == 0) {
            AbilityUtil.sound(player, ModSounds.SUIT_PULSE.get(),
                    0.5f, 1.45f + (age % 30) * 0.004f);
        }
    }

    /** Variant identity per kept suit material (dev25):
     *  diamond=cryo, netherite=void, gold=solar, chain=storm. */
    private static int variantRgb(SuitDesign d) {
        return switch (d.material) {
            case DIAMOND -> 0x7FE7FF;
            case NETHERITE -> 0xB26BFF;
            case GOLD -> 0xFFC84D;
            case CHAINMAIL -> 0x4DA6FF;
            default -> 0x2EA8FF;
        };
    }

    /** Slot 4 Shield Pulse: knockback + projectile deflect. */
    private static void shieldPulse(ServerPlayer player,
                                    SuitDesign design, float mul) {
        if (!(player.level() instanceof ServerLevel level)) return;
        double radius = switch (design.material) {
            case DIAMOND -> 5.5; case NETHERITE -> 4.5;
            case GOLD -> 5.0; default -> 6.0;
        };
        Vec3 c = player.position().add(0, 1, 0);
        Fx.expandingRing(level, Fx.dust(variantRgb(design), 1.6f),
                c, 0.4, radius, 8, 2);
        for (var e : level.getEntities(player,
                new net.minecraft.world.phys.AABB(c, c).inflate(radius))) {
            Vec3 away = e.position().subtract(player.position());
            double d = Math.max(0.5, away.length());
            Vec3 push = away.normalize().scale(1.4 / d + 0.5);
            if (e instanceof net.minecraft.world.entity.projectile.Projectile proj) {
                proj.setDeltaMovement(push.scale(1.5).add(0, 0.25, 0));
                proj.hurtMarked = true;
            } else if (e instanceof LivingEntity le
                    && !AbilityUtil.isOwnPet(player, le)) {
                le.push(push.x, 0.45, push.z);
                AbilityUtil.hurt(player, le, dmg(design, 4f, mul));
            }
        }
        AbilityUtil.sound(player, ModSounds.SUIT_TWIN_RELEASE.get(), 0.5f, 1.3f);
    }

    /** Slot 5 ULT Core Overdrive: chest-core huge beam. */
    private static void coreOverdrive(ServerPlayer player,
                                      SuitDesign design, float mul) {
        if (!(player.level() instanceof ServerLevel level)) return;
        LivingEntity target = AbilityUtil.targetEntity(player, 64);
        Vec3 from = player.position().add(0, 1.35, 0)
                .add(player.getLookAngle().scale(0.45));
        Vec3 to = aimPoint(player, 64, target);
        double thick = switch (design.material) {
            case NETHERITE -> 3.4; case DIAMOND -> 3.0;
            case GOLD -> 2.8; default -> 2.6;
        };
        Fx.beam(level, from, to, thick, 220, true, 40);
        pierce(player, from, to, 1.6, 28f, design, mul);
        Fx.thunderSpread(level, to, 1.6f);
        com.omni.power.UltDestruction.destroyEllipsoid(level, to,
                new com.omni.power.UltDestruction.Shape(
                        2.6, 2.2, 160, 0), variantRgb(design), false);
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class,
                new net.minecraft.world.phys.AABB(to, to).inflate(4.0))) {
            if (e == player || AbilityUtil.isOwnPet(player, e)) continue;
            AbilityUtil.hurt(player, e, dmg(design, 28f, mul));
            e.push(player.getLookAngle().x * 1.6, 0.6,
                    player.getLookAngle().z * 1.6);
        }
        Fx.shake(player, 0.6f, 0.4f, 8);
        AbilityUtil.sound(player, ModSounds.SUIT_TWIN_RELEASE.get(), 1.0f, 0.7f);
        level.playSound(null, to.x, to.y, to.z,
                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.4f, 0.5f);
    }
}
