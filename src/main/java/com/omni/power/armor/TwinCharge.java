package com.omni.power.armor;

import com.omni.capability.OmniCapability;
import com.omni.network.ModNetwork;
import com.omni.network.SuitCastAnimPacket;
import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import com.omni.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Twin Repulsor hold-charge (dev21 direction): press
 * cast = start charging (both palms glow, small motes
 * tight at the hands, body braces/leans in via the
 * BEAM_BRACE pose), release = fire the huge beam.
 * Server-authoritative: the client only sends press
 * (UseAbilityPacket) and release (CastReleasePacket)
 * intent; charge age, stage, cost and cooldown are all
 * decided here / in SuitAbilities.fireTwin.
 *
 * Rules (documented design):
 * - Tap (<8t / 0.4s): fizzle, NO fire, NO cost, NO
 *   cooldown. Twin is a charged move now, not a click.
 * - Hold 8-40t: weak-to-full shot scaling with charge.
 * - Full at 40t (2s); can hold full until 100t, then
 *   auto-fires (lost release packet / screen safety).
 * - Cost + cooldown are charged ONCE, on release-fire
 *   only. Cancel (death, logout, power switch, Battle
 *   off, suit unworn/dead, slot switch, feature
 *   reassigned) is always free.
 * - Grounded charging braces: small slow from stage 1.
 * Repulsor (slot 1) stays instant; universal slot 3
 * is still Twin, it just charges now.
 */
public final class TwinCharge {
    private TwinCharge() {}

    public static final int MIN_FIRE_TICKS = 8;
    public static final int FULL_TICKS = 40;
    public static final int MAX_HOLD_TICKS = 100;
    /** Release beam lifetimes (dev21 QA loop2): side
     *  beams were 16t (plain plan) and merged 26t with
     *  full strength only to ~15t, so a side capture a
     *  few ticks after release could miss/fade the beam.
     *  All three beams now live 28t+, full to ~65%. */
    public static final int SIDE_BEAM_TICKS = 28;
    public static final int MERGED_BEAM_TICKS = 32;
    /** Merge point fraction palm->aim: earlier than the
     *  old 0.42 so the huge spiral beam starts closer
     *  to the body and dominates the side silhouette. */
    public static final double MERGE_FRACTION = 0.32;

    private static final class Charge {
        final long startTick;
        final int slot;
        int lastStage;
        Charge(long startTick, int slot) {
            this.startTick = startTick;
            this.slot = slot;
        }
    }

    private static final Map<UUID, Charge> CHARGING =
            new HashMap<>();

    /** Released beam following the crosshair (dev26). */
    private static final class Follow {
        final long startTick;
        final float fraction;
        final float mul;
        Follow(long startTick, float fraction, float mul) {
            this.startTick = startTick;
            this.fraction = fraction;
            this.mul = mul;
        }
    }
    private static final Map<UUID, Follow> FOLLOWING =
            new HashMap<>();

    public static void startFollow(ServerPlayer player,
                                   float fraction, float mul) {
        FOLLOWING.put(player.getUUID(), new Follow(
                player.level().getGameTime(), fraction, mul));
    }

    // ---- Pure charge maths (TestOmni-pinned) ----

    /** Charge fraction 0..1 (full at FULL_TICKS). */
    public static float fraction(long ageTicks) {
        if (ageTicks <= 0) return 0f;
        return Math.min(1f, ageTicks / (float) FULL_TICKS);
    }

    /** Stage 0..3 for hand glow / sound steps. */
    public static int stage(long ageTicks) {
        if (ageTicks >= FULL_TICKS) return 3;
        if (ageTicks >= 27) return 2;
        if (ageTicks >= 14) return 1;
        return 0;
    }

    public static boolean canFire(long ageTicks) {
        return ageTicks >= MIN_FIRE_TICKS;
    }

    public static boolean shouldAutoFire(long ageTicks) {
        return ageTicks >= MAX_HOLD_TICKS;
    }

    /** Damage multiplier by charge fraction: a minimum
     *  hold hits ~0.74x, full charge 1.3x the old Twin. */
    public static float damageScale(float fraction) {
        return 0.6f + 0.7f * fraction;
    }

    /** Merged-beam thickness multiplier by fraction. */
    public static float thicknessScale(float fraction) {
        return 0.75f + 0.45f * fraction;
    }

    /** Charge mote plan per palm (dev21 QA fix, pure +
     *  TestOmni-pinned): SMALL blue-white star motes
     *  tightly at the palm. The old glow-dust bursts
     *  (scale up to 1.75, spread 0.54, 28t life, every
     *  3t, white at full) stacked into huge bubbles
     *  around the head/torso. Caps: <=4/palm, size
     *  <=0.056, radius <=0.081, life <=10t, re-emit
     *  every 4t = <=16 tiny motes alive, both palms. */
    public record MotePlan(int countPerPalm, float size,
            float radius, int lifetimeTicks) {}

    public static MotePlan motePlan(int stage) {
        int st = Math.max(0, Math.min(3, stage));
        // Slightly larger than loop1 (proof: motes read
        // as tiny specks) but still hard-capped small:
        // size <=0.064, radius <=0.08, life <=10t.
        return new MotePlan(2 + (st == 3 ? 2 : st > 0 ? 1 : 0),
                0.046f + 0.006f * st,
                0.050f + 0.010f * st,
                7 + st);
    }

    // ---- State machine ----

    public static boolean isCharging(ServerPlayer player) {
        return CHARGING.containsKey(player.getUUID());
    }

    /** Press: begin charging. Caller (SuitAbilities.cast)
     *  already validated worn/cooldown/Power; nothing is
     *  spent or cooled down here. */
    public static void begin(ServerPlayer player, int slot) {
        if (isCharging(player)) return;
        CHARGING.put(player.getUUID(), new Charge(
                player.level().getGameTime(), slot));
        // Small body animation: both palms forward,
        // leaned-in brace held for the whole charge;
        // release/cancel replaces it.
        sendAnim(player, SuitAnimCategory.BEAM_BRACE,
                MAX_HOLD_TICKS);
        AbilityUtil.sound(player, ModSounds.SUIT_TWIN_CHARGE.get(),
                0.42f, 0.82f);
        handFx(player, 0);
    }

    /** Release intent. Returns true if a charge was
     *  resolved (fired or fizzled), false if the player
     *  was not charging (caller falls through to whip). */
    public static boolean release(ServerPlayer player) {
        Charge charge = CHARGING.remove(player.getUUID());
        if (charge == null) return false;
        long age = player.level().getGameTime()
                - charge.startTick;
        if (!canFire(age)
                || !SuitAbilities.fireTwin(player, charge.slot,
                        fraction(age))) {
            fizzle(player);
        }
        return true;
    }

    /** Free cancel with a small fizzle (death, switch...). */
    public static void cancel(ServerPlayer player) {
        if (CHARGING.remove(player.getUUID()) != null) {
            fizzle(player);
        }
    }

    /** Logout cleanup: no FX, just drop the state. */
    public static void cleanup(ServerPlayer player) {
        CHARGING.remove(player.getUUID());
        FOLLOWING.remove(player.getUUID());
    }

    /** Per-player server tick (ModEvents.playerTick). */
    public static void tick(ServerPlayer player) {
        Follow follow = FOLLOWING.get(player.getUUID());
        if (follow != null) {
            long age = player.level().getGameTime()
                    - follow.startTick;
            boolean[] valid = {false};
            OmniCapability.get(player).ifPresent(data ->
                    valid[0] = player.isAlive()
                            && "archeart".equals(data.powerId)
                            && data.battleMode
                            && data.canUseSuitAbilities()
                            && !data.isSuitDead());
            if (!valid[0] || age > MERGED_BEAM_TICKS) {
                FOLLOWING.remove(player.getUUID());
            } else if (age % 2 == 0 && age > 0) {
                SuitAbilities.twinFollowTick(player,
                        follow.fraction, follow.mul, age);
            }
        }
        Charge charge = CHARGING.get(player.getUUID());
        if (charge == null) return;
        long age = player.level().getGameTime()
                - charge.startTick;
        boolean[] valid = {false};
        OmniCapability.get(player).ifPresent(data ->
                valid[0] = player.isAlive()
                        && "archeart".equals(data.powerId)
                        && data.battleMode
                        && data.canUseSuitAbilities()
                        && !data.isSuitDead()
                        && Math.floorMod(data.selectedSlot, 5)
                                == charge.slot);
        if (!valid[0]) {
            cancel(player);
            return;
        }
        if (shouldAutoFire(age)) {
            release(player);
            return;
        }
        int stage = stage(age);
        if (stage > charge.lastStage) {
            charge.lastStage = stage;
            // Rising charge steps; full gets the power-up
            // ding layered over the charge hum (existing
            // original sounds, no new assets).
            AbilityUtil.sound(player,
                    ModSounds.SUIT_TWIN_CHARGE.get(), 0.34f,
                    0.82f + 0.13f * stage);
            handFx(player, stage);
        } else if (age % 4 == 0) {
            handFx(player, stage);
        }
        if (stage >= 1 && player.onGround()) {
            player.addEffect(new MobEffectInstance(
                    MobEffects.MOVEMENT_SLOWDOWN, 4, 0,
                    false, false));
        }
    }

    /** dev25 owner: no balls/particles on hands while
     *  charging - pose + rising sound carry the charge,
     *  beam fires straight out of the palms on release. */
    private static void handFx(ServerPlayer player, int stage) {
    }

    private static void fizzle(ServerPlayer player) {
        sendAnim(player, SuitAnimCategory.NONE, 0);
        AbilityUtil.sound(player,
                ModSounds.SUIT_TWIN_CHARGE.get(), 0.18f, 0.55f);
    }

    private static void sendAnim(ServerPlayer player,
            SuitAnimCategory category, int holdTicks) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF
                        .with(() -> player),
                new SuitCastAnimPacket(player.getId(),
                        category.ordinal(),
                        SuitAbility.TWIN_REPULSOR.ordinal(),
                        holdTicks));
    }
}
