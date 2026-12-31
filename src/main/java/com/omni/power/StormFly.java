package com.omni.power;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.OmniLogic;
import com.omni.network.ModNetwork;
import com.omni.network.StormFlySyncPacket;
import com.omni.power.armor.SuitFlightMath;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/**
 * STORM FLY server manager (TEMPEST slot 4, dev12 -
 * replaces Thunder Dash). Cast = thunder launch to a low
 * hover ~8 blocks above the ground, then 12s of flight
 * with the ARCHEART suit-flight controls: WASD/Jump hover
 * steering (vanilla flying abilities), hold Sprint =
 * surge toward the aim vector (aim up climbs high, aim
 * down dives), hold Sneak = controlled descend/land,
 * sneak+jump = hover cancel, brake wins over surge.
 * Recast ends early (free, OmniLogic toggle branch).
 * 18s cooldown from cast, 20 stamina upfront + drain
 * (regen paused while flying, ModEvents).
 *
 * Server-authoritative like suit flight: the client only
 * claims Sprint/Jump held (SuitFlightInputPacket, shared
 * with suit flight); direction is recomputed from server
 * look angles, speed hard-capped in StormFlyMath, drain
 * and duration charged here. Pose state syncs to viewers
 * via StormFlySyncPacket (start / surge-brake transitions
 * / end / StartTracking - never per tick). No jet flames,
 * no damage, no block destruction: low capped thunder
 * arcs/sparks only (StormFlyMath particle ceilings).
 * Fall damage never lands during flight or the landing
 * grace after an airborne end (ModEvents + fallDistance
 * pinned to 0 here).
 */
public final class StormFly {
    private StormFly() {}

    private enum End { LANDED, TOGGLED, EXPIRED, STAMINA, FORCED }

    public static boolean isFlying(ServerPlayer player) {
        boolean[] flying = {false};
        OmniCapability.get(player).ifPresent(
                d -> flying[0] = d.stormFlying);
        return flying[0];
    }

    /**
     * Cast entry (stamina already paid by OmniLogic).
     * @return false = blocked, caller refunds the cost.
     */
    public static boolean start(ServerPlayer player, int tier) {
        boolean[] started = {false};
        OmniCapability.get(player).ifPresent(data -> {
            var block = StormFlyMath.startBlock(data.stormFlying,
                    data.canUseSuitAbilities(), player.isSpectator(),
                    player.isInWater(), player.isPassenger(),
                    player.isFallFlying(), data.stamina);
            if (block != StormFlyMath.StartBlock.NONE) {
                hint(player, block);
                return;
            }
            long now = player.level().getGameTime();
            data.stormFlying = true;
            data.stormStartTick = now;
            data.stormEndTick = now + StormFlyMath.DURATION_TICKS;
            data.stormStartedGrounded = player.onGround();
            data.stormLaunchTargetY = StormFlyMath.hoverTargetY(
                    player.getY(), groundTopY(player));
            data.stormSurgeHeld = false;
            data.stormJumpHeld = false;
            data.stormSurging = false;
            data.stormBraking = false;
            data.stormFallGraceEnd = -1;
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.fallDistance = 0;
            // Launch kick: a real jump off the ground, then
            // the assist eases into the ~8-block hover band.
            // Already airborne above the band = catch the
            // fall into a hover instead (rescue cast).
            var vel = player.getDeltaMovement();
            double kick = data.stormLaunchTargetY > player.getY()
                    + StormFlyMath.LAUNCH_ARRIVE_EPS ? 0.55 : 0.12;
            if (vel.y < kick) {
                player.setDeltaMovement(vel.x, kick, vel.z);
                player.hurtMarked = true;
            }
            launchFx(player, tier);
            sync(player, data);
            started[0] = true;
        });
        return started[0];
    }

    /** Recast toggle: end early, gently (landing grace). */
    public static void toggleOff(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (data.stormFlying) end(player, data, End.TOGGLED);
        });
    }

    /** Power switch / suit folds over it / forced stops. */
    public static void cleanup(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (data.stormFlying) end(player, data, End.FORCED);
            else clearState(data);
        });
    }

    /** Login/respawn/dimension/death: never carry flight
     *  across; fields only (viewers get a fresh entity /
     *  StartTracking state, client views expire by timer). */
    public static void clearState(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(StormFly::clearState);
    }

    private static void clearState(OmniData data) {
        data.stormFlying = false;
        data.stormStartTick = -1;
        data.stormEndTick = -1;
        data.stormStartedGrounded = false;
        data.stormSurgeHeld = false;
        data.stormJumpHeld = false;
        data.stormSurging = false;
        data.stormBraking = false;
        data.stormFallGraceEnd = -1;
    }

    /**
     * Held-key intent (SuitFlightInputPacket, change-only,
     * shared with suit flight): Sprint = surge, Jump =
     * sneak+jump hover cancel. A true is accepted only
     * while actually storm-flying, so stale intent can
     * never arm the next flight; false always lands.
     */
    public static void setInput(ServerPlayer player,
                                boolean surgeHeld,
                                boolean jumpHeld) {
        OmniCapability.get(player).ifPresent(data -> {
            data.stormSurgeHeld = surgeHeld && data.stormFlying;
            data.stormJumpHeld = jumpHeld && data.stormFlying;
        });
    }

    /** Flight tick (ModEvents.playerTick). */
    public static void tick(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.stormFlying) {
                // Landing grace ends at touchdown (the fall
                // event already resolved that tick), so it
                // cannot be carried into a later cliff jump.
                if (player.onGround()) data.stormFallGraceEnd = -1;
                return;
            }
            long now = player.level().getGameTime();
            if (!"stormborn".equals(data.powerId)
                    || data.canUseSuitAbilities()
                    || player.isSpectator() || player.isPassenger()
                    || player.isInWater() || player.isFallFlying()
                    || !player.isAlive()) {
                end(player, data, End.FORCED);
                return;
            }
            // Dev22: unlimited flight duration - no expiry,
            // no stamina end. Land/recast ends it.
            // Authoritative abilities (vanilla client
            // double-tap toggles flying off on its own;
            // suit flight re-asserts the same way).
            if (!player.getAbilities().mayfly
                    || !player.getAbilities().flying) {
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            }
            player.fallDistance = 0; // no fall damage flying
            long age = now - data.stormStartTick;
            if (StormFlyMath.touchdownEnds(player.onGround(), age,
                    data.stormStartedGrounded)) {
                var vel = player.getDeltaMovement();
                if (vel.y < 0) {
                    player.setDeltaMovement(vel.x, 0, vel.z);
                }
                end(player, data, End.LANDED);
                return;
            }
            boolean braking = StormFlyMath.canBrake(
                    player.isShiftKeyDown(), data.stormJumpHeld,
                    data.stormFlying, player.isInWater(),
                    player.isPassenger(), player.isSpectator());
            boolean surging = StormFlyMath.canSurge(
                    data.stormSurgeHeld, data.stormFlying, braking,
                    player.isInWater(), player.isPassenger(),
                    player.isSpectator());
            if (surging) {
                double[] look = SuitFlightMath.lookVector(
                        player.getYRot(), player.getXRot());
                var vel = player.getDeltaMovement();
                double[] next = StormFlyMath.surgeVelocity(
                        new double[]{vel.x, vel.y, vel.z}, look);
                player.setDeltaMovement(next[0], next[1], next[2]);
                player.hurtMarked = true;
                if (!data.stormSurging) {
                    // Surge ignition: one low thunder crack,
                    // transition only (never a loop).
                    AbilityUtil.sound(player,
                            SoundEvents.TRIDENT_THUNDER, 0.35f, 1.8f);
                }
            } else if (braking) {
                boolean nearGround = !player.level().noCollision(
                        player.getBoundingBox().move(0, -1.0, 0));
                var vel = player.getDeltaMovement();
                double[] next = SuitFlightMath.descendVelocity(
                        new double[]{vel.x, vel.y, vel.z}, nearGround);
                player.setDeltaMovement(next[0], next[1], next[2]);
                player.hurtMarked = true;
            } else if (data.stormJumpHeld
                    && !player.isShiftKeyDown()) {
                // Jump = up, Sneak = down (brake above).
                var vel = player.getDeltaMovement();
                player.setDeltaMovement(vel.x,
                        Math.max(vel.y, 0.38), vel.z);
                player.hurtMarked = true;
                data.stormLaunchTargetY = player.getY() + 1.0;
            } else if (!data.stormJumpHeld) {
                // Dev22 float fix: hover assist EVERY tick
                // (was launch-window only, so it stopped
                // floating and sank). Rise to band, then
                // hold height - gravity cancelled.
                // Launch assist: rise into the hover band.
                // Jump held = player ascends manually, assist
                // stands down; a ceiling stall ends it early
                // and the hover holds under the ceiling.
                var vel = player.getDeltaMovement();
                if (age > 6 && player.verticalCollision
                        && vel.y <= 0.01) {
                    data.stormLaunchTargetY = player.getY();
                } else {
                    double vy = player.getY()
                            < data.stormLaunchTargetY - 0.25
                            ? StormFlyMath.launchRiseVelocity(
                                    player.getY(),
                                    data.stormLaunchTargetY, vel.y)
                            : Math.max(vel.y, 0.0);
                    player.setDeltaMovement(vel.x, vy, vel.z);
                    player.hurtMarked = true;
                }
            }
            if (surging != data.stormSurging
                    || braking != data.stormBraking) {
                data.stormSurging = surging;
                data.stormBraking = braking;
                sync(player, data); // viewers: pose change
            }
            trailFx(player, data, surging);
        });
    }

    private static void end(ServerPlayer player, OmniData data,
                            End reason) {
        boolean wasFlying = data.stormFlying;
        long now = player.level().getGameTime();
        clearState(data);
        if (!wasFlying) return;
        // Small 3s cooldown AFTER land/end only.
        if (data.abilityCooldownEnd.length > 3) {
            data.abilityCooldownEnd[3] = now + 60;
        }
        OmniLogic.sync(player);
        if (!player.isSpectator()) {
            player.getAbilities().flying = false;
            player.getAbilities().mayfly = player.isCreative();
            player.onUpdateAbilities();
        }
        player.fallDistance = 0;
        if (reason == End.LANDED) {
            data.stormFallGraceEnd = now + 20;
            landFx(player);
        } else if (!player.onGround() && !player.isCreative()
                && player.isAlive()) {
            // Airborne end (timeout/stamina/recast): drift
            // down, landing from this flight never hurts.
            data.stormFallGraceEnd = now
                    + StormFlyMath.FALL_GRACE_TICKS;
            player.addEffect(new MobEffectInstance(
                    MobEffects.SLOW_FALLING,
                    StormFlyMath.SLOW_FALL_TICKS, 0, false, false));
            if (reason != End.FORCED
                    && player.level() instanceof ServerLevel level) {
                Fx.burst(level, ParticleTypes.ELECTRIC_SPARK,
                        player.position().add(0, 1, 0), 8, 0.5, 0.06);
            }
        }
        sync(player, data);
    }

    /** Top face of the ground below, NaN if none within
     *  80 blocks (void / high sky cast). */
    private static double groundTopY(ServerPlayer player) {
        var level = player.level();
        int x = player.getBlockX();
        int z = player.getBlockZ();
        int startY = player.getBlockY() - 1;
        for (int y = startY; y >= startY - 80; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            var state = level.getBlockState(pos);
            if (!state.isAir()
                    && !state.getCollisionShape(level, pos)
                            .isEmpty()) {
                return y + 1.0;
            }
        }
        return Double.NaN;
    }

    private static void launchFx(ServerPlayer player, int powerTier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        int tier = Fx.tier(powerTier);
        Vec3 feet = player.position();
        // LOW amount (owner): one tight spark burst, small
        // purple minority, one ring, ground tendrils only
        // when launching off the floor. No flash, no swarm.
        Fx.burst(level, ParticleTypes.ELECTRIC_SPARK,
                feet.add(0, 0.9, 0),
                Math.min(StormFlyMath.LAUNCH_SPARKS,
                        Fx.n(16, tier)), 0.55, 0.14);
        Fx.burst(level, Fx.dust(0xA855F7, 1.3f),
                feet.add(0, 0.9, 0), StormFlyMath.LAUNCH_PURPLE,
                0.5, 0.10);
        Fx.expandingRing(level, ParticleTypes.ELECTRIC_SPARK,
                feet.add(0, 0.25, 0), 0.4, 2.2, 6, 1);
        if (player.onGround()) {
            Fx.branches(level, ParticleTypes.ELECTRIC_SPARK,
                    feet.add(0, 0.08, 0), 2.4, 4);
        }
        Fx.shake(player, 0.25f, 4f, 8);
        // Premium set: the move signature (OmniLogic) under
        // one real thunder crack; trident echo a beat later.
        AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER,
                0.8f, 1.35f);
        Fx.schedule(level, 5, () -> {
            if (player.isAlive()) {
                AbilityUtil.sound(player, SoundEvents.TRIDENT_THUNDER,
                        0.45f, 1.6f);
            }
        });
    }

    /** In-flight thunder, capped low: 2 sparks every 4t,
     *  one short arc every 12t. No flames, no afterimage. */
    private static void trailFx(ServerPlayer player, OmniData data,
                                boolean surging) {
        if (!(player.level() instanceof ServerLevel level)) return;
        long now = player.level().getGameTime();
        if ((now + player.getId())
                % StormFlyMath.TRAIL_INTERVAL_TICKS == 0) {
            Vec3 feet = player.position().add(0, 0.15, 0);
            com.omni.power.Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, new net.minecraft.world.phys.Vec3(feet.x, feet.y, feet.z), StormFlyMath.TRAIL_SPARKS + (surging ? 1 : 0), 0.35, 0.02);
        }
        if ((now + player.getId())
                % StormFlyMath.ARC_INTERVAL_TICKS == 0) {
            Vec3 from = player.position().add(0, 1.1, 0);
            double a = player.getRandom().nextDouble()
                    * Math.PI * 2;
            Vec3 to = from.add(Math.cos(a) * 1.1,
                    (player.getRandom().nextDouble() - 0.5) * 1.2,
                    Math.sin(a) * 1.1);
            Fx.line(level, ParticleTypes.ELECTRIC_SPARK, from, to,
                    0.45);
        }
    }

    private static void landFx(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 feet = player.position();
        Fx.expandingRing(level, ParticleTypes.ELECTRIC_SPARK,
                feet.add(0, 0.2, 0), 0.35, 1.7, 5, 1);
        Fx.burst(level, ParticleTypes.ELECTRIC_SPARK,
                feet.add(0, 0.5, 0), StormFlyMath.LAND_SPARKS,
                0.5, 0.09);
        AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER,
                0.30f, 1.55f);
    }

    private static void hint(ServerPlayer player,
                             StormFlyMath.StartBlock block) {
        String text = switch (block) {
            case SUIT_WORN -> "⚡ Suit flight owns the sky - "
                    + "double-jump to fly";
            case IN_WATER -> "⚡ Storm Fly cannot launch in water";
            case PASSENGER -> "⚡ Storm Fly cannot launch while riding";
            case FALL_FLYING -> "⚡ Land the elytra first";
            case LOW_STAMINA -> "⚡ Not enough stamina to keep flying";
            default -> "";
        };
        if (!text.isEmpty()) {
            player.displayClientMessage(Component.literal(text)
                    .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    private static StormFlySyncPacket packet(ServerPlayer player,
                                             OmniData data) {
        int remaining = data.stormFlying
                ? (int) Math.max(0, data.stormEndTick
                        - player.level().getGameTime())
                : 0;
        return new StormFlySyncPacket(player.getId(),
                data.stormFlying,
                data.stormSurging && data.stormFlying,
                data.stormBraking && data.stormFlying,
                remaining);
    }

    /** Pose state to everyone tracking + self. */
    public static void sync(ServerPlayer player, OmniData data) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF
                        .with(() -> player),
                packet(player, data));
    }

    /** One player's storm state to one new viewer. */
    public static void sendTo(ServerPlayer owner,
                              ServerPlayer viewer) {
        OmniCapability.get(owner).ifPresent(data ->
                ModNetwork.CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> viewer),
                        packet(owner, data)));
    }
}
