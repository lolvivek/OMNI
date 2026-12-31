package com.omni.power.impl;

import com.omni.registry.ModSounds;

import com.omni.entity.SpectralModelEntity;
import com.omni.power.Ability;
import com.omni.power.AbilityUtil;
import com.omni.power.CastType;
import com.omni.power.Fx;
import com.omni.power.Power;
import com.omni.power.SpectralArsenal;
import com.omni.power.UltDestruction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Spectral (v3.4.0, 8th Main Power): pale lilac translucent
 * spectral weapons with violet diamond sigils. A soul sword
 * floats beside you for a limited time (passive: summoned
 * entering Battle / hostile near, 20-40s by tier, then
 * dissipates into a diamond sigil, 30-18s cooldown;
 * auto-slash + projectile deflect only while active). Moves summon the rest
 * of the arsenal: piercing spear, orbiting chakrams, crossbow
 * bolt burst, crushing gauntlet fists, and the giant spectral
 * hammer ult. Awakens from wither / soul fire / soul sand
 * valley / darkness near-death (see Awakening.Cause.SOUL).
 * Every move FIRES when cast (no whiff stamina loss beyond
 * the cast itself); locked/Battle gates are central.
 */
public class SpectralPower implements Power {
    @Override public String id() { return "spectral"; }
    @Override public String displayName() { return "SOULFORGE"; }
    @Override public String description() {
        return "A soul sword floats at your side. Lilac spectral "
                + "weapons answer your call.";
    }
    @Override public int color() { return SpectralArsenal.LILAC; }
    @Override public String originStory() { return "Wither and soul fire nearly unmade you; your soul forged itself a blade. Passive Soul Sword + Soulforge Guard: timed guarding sword that slashes and deflects."; }
    @Override public String passiveName() { return "Soulforge Guard"; }
    @Override public String passiveDescription() {
        return "Soul Sword deflect 50% -> 80%, duration 20s -> 40s, "
                + "cooldown 30s -> 18s. Spear: attack/right-click throw, "
                + "drop dismiss. Chakrams: right-click shoot one by one, "
                + "sneak+right-click both. Hands: attack punch, hold "
                + "right-click grab, release throw, sneak+right-click "
                + "put down. Crossbow: hold right-click draw, "
                + "release shoot (5 bolts).";
    }
    @Override public String capstoneTitle() {
        return "Soulforge Sovereign";
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            new Ability("Spectral Spear", 12f, 0,
                "Summon a spear into your hand (12s). Attack or "
                        + "right-click throws it (pierces, vanishes); "
                        + "drop key dismisses it.",
                CastType.PULL, (player, scale, powerTier) ->
                        SpectralArsenal.summonSpear(player, scale)),
            new Ability("Chakrams", 15f, 15,
                "Two blades orbit you 12s. Right-click shoots one "
                        + "Dismantle slash, again the second; "
                        + "sneak+right-click shoots both.",
                CastType.SPREAD, (player, scale, powerTier) ->
                        SpectralPower.chakrams(player, scale, powerTier)),
            new Ability("Spectral Hands", 20f, 35,
                "Two big spectral hands 14s: attack punch breaks "
                        + "3x3 blocks (5x5 high Strength, stamina per "
                        + "punch), hold right-click grab enemy/player "
                        + "or 3x3x3 block chunk, release throw chunk "
                        + "(impact AoE), sneak+right-click place back.",
                CastType.SPREAD, (player, scale, powerTier) ->
                        SpectralArsenal.summonHands(player, scale)),
            new Ability("Spectral Crossbow", 30f, 60,
                "Summon a crossbow into your hand (5 bolts, 20s): "
                        + "hold right-click to draw, release to shoot "
                        + "- charge = speed/damage/pierce. Drop dismisses.",
                CastType.PULL, (player, scale, powerTier) ->
                        SpectralArsenal.summonCrossbow(player, scale)),
            new Ability("Spectral Hammer", 40f, 85,
                "ULT: giant spectral hammer crushes the aim point "
                        + "- wide crater radius 5, diamond sigil "
                        + "diagonal fissures (still less total than "
                        + "Meteor Fist). Bedrock survives, container "
                        + "contents drop.",
                CastType.SKY, SpectralPower::spectralHammer));
    }

    // ---- Slot 2: Chakrams (orbit, shootable v3.5.0) ----
    private static void chakrams(ServerPlayer player, float scale,
                                 int tier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        SpectralArsenal.startChakrams(player, scale);
        Fx.ring(level, Fx.dust(SpectralArsenal.LILAC, 1.3f),
                player.position().add(0, 1.18, 0),
                SpectralArsenal.CHAKRAM_RADIUS, 26);
        SpectralArsenal.dust(level,
                player.position().add(0, 1.4, 0), 12);
        player.displayClientMessage(net.minecraft.network.chat
                .Component.literal("◆ Chakrams orbiting - right-click shoot one, sneak+right-click both"), true);
        level.playSound(null, player.blockPosition(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                0.9f, 1.8f);
    }

    // ---- Slot 5 ULT: Spectral Hammer ----
    private static void spectralHammer(ServerPlayer player, float scale,
                                       int tier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        // dev46 owner MP: aim at the ENEMY, not the block
        // behind them. targetBlock passed through entities
        // and landed the hammer 14-18 blocks past a level
        // aim, so only cast effects showed on the caster.
        // strikePoint = aimed entity feet / block surface /
        // ground under the ray, never air.
        BlockPos aim = AbilityUtil.strikePoint(player, 24);
        Vec3 centre = new Vec3(aim.getX() + 0.5, aim.getY() + 1.0,
                aim.getZ() + 0.5);
        // Diamond sigil telegraph on the ground (violet outline).
        double r = 5.6;
        Vec3[] corners = {
                centre.add(r, 0.15, 0), centre.add(0, 0.15, r),
                centre.add(-r, 0.15, 0), centre.add(0, 0.15, -r)};
        for (int i = 0; i < 4; i++) {
            Fx.line(level, Fx.dust(SpectralArsenal.VIOLET, 1.7f),
                    corners[i], corners[(i + 1) % 4], 0.4);
        }
        Fx.burst(level, ParticleTypes.END_ROD,
                centre.add(0, 0.6, 0), 10, 2.2, 0.05);
        SpectralModelEntity hammer = SpectralModelEntity.spawn(level,
                SpectralModelEntity.HAMMER, centre.add(0, 5.6, 0),
                1.15f, player.getYRot(), 0, 70); // never vanishes mid-slam
        level.playSound(null, player.blockPosition(),
                ModSounds.POWER_CHARGE.get(), SoundSource.PLAYERS,
                0.7f, 1.2f);
        // Hover, then slam down and crush.
        Fx.schedule(level, 10, () -> {
            if (!hammer.isRemoved()) {
                hammer.setDeltaMovement(0, -0.85, 0);
                hammer.setXRot(18f);
            }
        });
        Fx.schedule(level, 18, () -> {
            if (!hammer.isRemoved()) hammer.setDeltaMovement(0, 0, 0);
            for (LivingEntity e : AbilityUtil.nearby(player, centre, 6.5)) {
                double dist = e.distanceToSqr(centre);
                float falloff = (float) Math.max(0.30,
                        1.0 - Math.sqrt(dist) / 8.0);
                AbilityUtil.hurt(player, e, 13.5f * scale * falloff); // ult AoE budget, PvP capped
                // Soul wither: the hammer's crush rots.
                e.addEffect(new MobEffectInstance(
                        MobEffects.WITHER, 80, 0));
                Vec3 dir = e.position().subtract(centre).normalize();
                e.push(dir.x * 0.9, 0.55, dir.z * 0.9);
            }
            // Wide crater r5/depth2.5 + diamond sigil diagonal
            // fissures length 8 (total < Meteor Fist). Obsidian
            // breaks, bedrock survives, container contents drop.
            UltDestruction.spectralImpact(level,
                    centre.add(0, -0.4, 0));
            // Withered rim: natural surface around the crater
            // rots to soul soil (sand vitrifies), crafted
            // blocks untouched (dev12, gated).
            UltDestruction.scorchSurface(level,
                    centre.add(0, -0.4, 0), 6.5, 28,
                    net.minecraft.world.level.block.Blocks
                            .SOUL_SOIL);
            Fx.burst(level, Fx.dust(SpectralArsenal.LILAC, 2.0f),
                    centre.add(0, 0.8, 0), 42, 2.6, 0.18);
            Fx.burst(level, ParticleTypes.END_ROD,
                    centre.add(0, 1.4, 0), 16, 2.4, 0.07);
            Fx.expandingRing(level, Fx.dust(SpectralArsenal.VIOLET, 1.8f),
                    centre.add(0, 0.3, 0), 0.8, 6.4, 14, 1);
            Fx.shakeNearby(level, centre, 20, 2.0f, 5f, 16);
            level.playSound(null, centre.x, centre.y, centre.z,
                    SoundEvents.ANVIL_LAND, SoundSource.PLAYERS,
                    1.4f, 0.7f);
            level.playSound(null, centre.x, centre.y, centre.z,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS,
                    1.1f, 0.85f);
        });
    }
}
