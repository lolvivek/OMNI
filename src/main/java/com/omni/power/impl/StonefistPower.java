package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.CastType;
import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import com.omni.power.Power;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Earth / tank power. */
public class StonefistPower implements Power {
    @Override public String id() { return "stonefist"; }
    @Override public String displayName() { return "TITANFIST"; }
    @Override public String description() { return "The ground itself fights for you."; }
    @Override public int color() { return 0xB08968; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.CRIT;
    }
    @Override public String originStory() { return "Explosion and crushing weight buried you; the mountain pushed back. Passive Mountain Body: huge knockback resistance, earth travel, ground repair, double-sneak earth path."; }
    @Override public String passiveName() { return "Mountain Body"; }
    @Override public String passiveDescription() {
        return "Huge knockback resistance. Sneak+jump earth travel: aim down = pit in, aim forward = tunnel, aim up-forward = stairs out (natural earth only). K menu: Repair ground - destroyed ground within 16 blocks comes back as its original type, any material.";
    }
    @Override public String capstoneTitle() { return "World Breaker"; }

    /** Chunks of dirt/stone, used for cracks and debris. Built on demand
     *  (not static fields) so class loading never touches the particle
     *  registry before Minecraft has bootstrapped it. */
    private static BlockParticleOption dirtBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState());
    }
    private static BlockParticleOption stoneBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
    }
    private static BlockParticleOption cobbleBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState());
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - tier 0. Massive slam: flash, wide crack spokes,
            // debris fountain, triple dust shockwaves, lingering dust
            // ring, big screen shake.
            new Ability("Seismic Slam", 12f, 0, "Slam the ground, damaging everything nearby.", CastType.SLAM, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Vec3 center = player.position();
                double radius = 5.5 * Fx.sizeMul(tier);
                for (LivingEntity e : AbilityUtil.nearby(player, center, radius)) {
                    AbilityUtil.hurt(player, e, 5.5f * scale);
                    Vec3 push = e.position().subtract(center).normalize().scale(1.7);
                    e.setDeltaMovement(push.x, 0.85, push.z);
                    e.hurtMarked = true;
                }
                // Ground cracks in spokes where the slam
                // lands (dev12): soft surface only, 1 deep,
                // gated + repair-tracked, far weaker than
                // Meteor Fist. Stone/crafted floors survive.
                com.omni.power.UltDestruction.crackSurface(level,
                        center, 4.5, 18, 0.65f, 8, 0xB08968);
                Fx.flash(level, center.add(0, 0.6, 0), 0xB08968, tier);
                // Wide crack lines radiating out, layered.
                Fx.spokes(level, dirtBits(), center.add(0, 0.15, 0), radius * 1.15, 12);
                Fx.spokes(level, stoneBits(), center.add(0, 0.3, 0), radius * 0.9, 9);
                Fx.spokes(level, Fx.dust(0x8A5A3B, 1.8f),
                        center.add(0, 0.45, 0), radius * 0.7, 7);
                // Debris fountain.
                Fx.burst(level, dirtBits(), center.add(0, 0.4, 0),
                        Fx.n(110, tier), 1.5, 0.24);
                Fx.burst(level, stoneBits(), center.add(0, 0.4, 0),
                        Fx.n(70, tier), 1.3, 0.2);
                Fx.burst(level, cobbleBits(), center.add(0, 0.5, 0),
                        Fx.n(40, tier), 1.1, 0.17);
                Fx.burst(level, ParticleTypes.CLOUD, center.add(0, 0.5, 0),
                        Fx.n(70, tier), 2.0, 0.12);
                // Triple dust shockwaves at rising heights.
                Fx.expandingRing(level, ParticleTypes.CLOUD,
                        center.add(0, 0.35, 0), 0.7, radius * 1.15, 10, 1);
                Fx.schedule(level, 3, () -> Fx.expandingRing(level,
                        ParticleTypes.CLOUD, center.add(0, 0.9, 0),
                        0.7, radius * 0.95, 9, 1));
                Fx.schedule(level, 6, () -> Fx.expandingRing(level,
                        Fx.dust(0xB08968, 2.0f), center.add(0, 1.5, 0),
                        0.7, radius * 0.75, 8, 1));
                // Lingering dust ring + settling debris afterglow.
                Fx.lingerRing(level, ParticleTypes.CLOUD,
                        center.add(0, 0.25, 0), radius * 0.95, 65);
                Fx.afterglow(level, dirtBits(), center, radius * 0.8, 55, Fx.n(4, tier));
                Fx.shakeNearby(level, center, 15, 1.7f, 4f, 15);
                AbilityUtil.sound(player, SoundEvents.ANVIL_LAND, 1.2f, 0.55f);
                Fx.schedule(level, 2, () -> AbilityUtil.sound(player,
                        SoundEvents.STONE_BREAK, 1.2f, 0.55f));
                Fx.schedule(level, 5, () -> AbilityUtil.sound(player,
                        SoundEvents.GRAVEL_BREAK, 1.0f, 0.6f));
            }),
            // Slot 1 - tier 15. Rock shell eruption: vortex of stone,
            // rings, flecks shedding + occasional ring pulse while active.
            new Ability("Stone Skin", 15f, 15, "Harden your skin: resistance and absorption.", CastType.BUFF, false, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 300, 1));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 300, 1));
                Vec3 center = player.position();
                Fx.flash(level, center.add(0, 1.2, 0), 0xB08968, tier);
                Fx.burst(level, stoneBits(), center.add(0, 1, 0),
                        Fx.n(95, tier), 0.65, 0.14);
                Fx.burst(level, cobbleBits(), center.add(0, 1, 0),
                        Fx.n(45, tier), 0.6, 0.11);
                Fx.burst(level, ParticleTypes.CRIT, center.add(0, 1, 0),
                        Fx.n(40, tier), 0.6, 0.1);
                Fx.burst(level, Fx.dust(0xB08968, 2.0f), center.add(0, 1, 0),
                        Fx.n(30, tier), 0.6, 0.08);
                Fx.expandingRing(level, stoneBits(), center.add(0, 0.25, 0),
                        0.3, 2.2, 6, 1);
                Fx.expandingRing(level, ParticleTypes.CLOUD, center.add(0, 0.6, 0),
                        0.3, 1.8, 6, 1);
                Fx.vortex(level, stoneBits(), Fx.dust(0x8A5A3B, 1.8f),
                        center, 1.0, 2.6, 3, 14);
                Fx.spokes(level, dirtBits(), center.add(0, 0.12, 0), 2.2, 8);
                // Stone flecks shedding off the shell + ring pulses.
                Fx.aura(player, stoneBits(), 300, 8, Fx.n(5, tier));
                Fx.aura(player, Fx.dust(0xB08968, 1.5f), 300, 12, Fx.n(3, tier));
                Fx.repeat(level, 40, 7, step -> {
                    if (player.isAlive()) Fx.expandingRing(level, stoneBits(),
                            player.position().add(0, 0.2, 0), 0.4, 1.6, 5, 1);
                });
                Fx.shake(player, 0.35f, 2f, 8);
                AbilityUtil.sound(player, SoundEvents.STONE_PLACE, 1.2f, 0.65f);
                Fx.schedule(level, 4, () -> AbilityUtil.sound(player,
                        SoundEvents.GRAVEL_BREAK, 1.0f, 0.75f));
                Fx.schedule(level, 8, () -> AbilityUtil.sound(player,
                        SoundEvents.ANVIL_LAND, 0.6f, 0.9f));
            }),
            // Slot 2 - tier 35. Raise a temporary stone wall that
            // crumbles away after a few seconds. Only fills air, and
            // only removes blocks it placed (no griefing). QA dev12:
            // a solid combat wall is a terrain change, so it takes
            // the full gate (mobGriefing + ultBlockDestruction
            // config + spawn, like Giant Tree placement) plus the
            // per-block spawn check; gated = placed stays empty and
            // the blocked/refund path below fires.
            new Ability("Earth Wall", 20f, 35, "Raise a temporary stone wall in front of you.", CastType.PUSH, false, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                // Horizontal forward from yaw only (dev34
                // audit: look x up = zero vector at pitch
                // +-90, wall collapsed inside the player).
                double yawRad = Math.toRadians(player.getYRot());
                Vec3 fwd = new Vec3(-Math.sin(yawRad), 0,
                        Math.cos(yawRad));
                Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
                Vec3 base = player.position().add(fwd.scale(3.2));
                java.util.List<net.minecraft.core.BlockPos> placed = new java.util.ArrayList<>();
                int width = 2 + tier / 4; // 5 wide, 7 at high tier
                boolean terrainOk = com.omni.power.UltDestruction
                        .terrainAllowed(level, base);
                for (int w = -width; terrainOk && w <= width; w++) {
                    for (int h = 0; h < 3; h++) {
                        net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(
                                base.add(side.scale(w)).add(0, h, 0));
                        if (level.getBlockState(pos).isAir()
                                && com.omni.power.UltDestruction
                                        .allowedAt(level, pos)) {
                            com.omni.power.TempBlocks.register(
                                    level, pos,
                                    level.getBlockState(pos));
                            level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 3);
                            placed.add(pos);
                            Fx.burst(level, stoneBits(), pos.getCenter(),
                                    Fx.n(14, tier), 0.4, 0.12);
                            Fx.burst(level, dirtBits(), pos.getCenter(),
                                    Fx.n(10, tier), 0.4, 0.1);
                        }
                    }
                }
                if (placed.isEmpty()) {
                    // Wall fully blocked: ability never fired.
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.literal(
                                    "🪨 Earth Wall blocked - no stamina spent")
                                    .withStyle(net.minecraft.ChatFormatting.YELLOW), true);
                    com.omni.event.OmniLogic.refundLastCost(player);
                    return;
                }
                Fx.expandingRing(level, ParticleTypes.CLOUD,
                        base.add(0, 0.25, 0), 0.5, 3.4, 6, 1);
                Fx.spokes(level, dirtBits(), base.add(0, 0.12, 0), 3.2, 8);
                Fx.shakeNearby(level, base, 10, 0.8f, 2f, 10);
                AbilityUtil.sound(player, SoundEvents.STONE_PLACE, 1.2f, 0.6f);
                Fx.schedule(level, 3, () -> AbilityUtil.sound(player,
                        SoundEvents.GRAVEL_BREAK, 1.0f, 0.7f));
                // Crumble after 6 seconds.
                Fx.schedule(level, 120, () -> {
                    for (net.minecraft.core.BlockPos pos : placed) {
                        if (level.getBlockState(pos).is(Blocks.COBBLESTONE)) {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                            Fx.burst(level, stoneBits(), pos.getCenter(), 10, 0.35, 0.1);
                        }
                        com.omni.power.TempBlocks
                                .unregister(level, pos);
                    }
                    Fx.soundAt(level, base, SoundEvents.STONE_BREAK, 0.9f, 0.8f);
                });
            }),
            // Slot 3 - tier 60. Charge-up (rock gathers), then a
            // huge boulder with dust spiral; impact = debris explosion,
            // crack spokes, dust rings, shake for everyone nearby.
            new Ability("Boulder Throw", 30f, 60, "Aim at a block: rip it out, it floats by your hand - LEFT CLICK throws it at your crosshair. {cast} again = drop (half stamina back). Sneak+{cast} = 2x2 chunk!", CastType.PULL,
                    (player, scale, powerTier) -> com.omni.power.BoulderThrow.cast(
                            player, scale, powerTier)),
            // Slot 4 - tier 85. ULT: leap skyward, then crash down
            // like a meteor. Huge AoE, debris fountain, massive shake.
            new Ability("Meteor Fist", 40f, 85, "Leap up and crash down like a meteor. Ult: destroys blocks.", CastType.SLAM, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Vec3 look = player.getLookAngle();
                Fx.charge(player, stoneBits(), Fx.dust(0xB08968, 1.9f),
                        7, 3.0 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.GRAVEL_BREAK, 1.0f, 0.6f);
                Fx.schedule(level, 7, () -> {
                    if (!player.isAlive()) return;
                    Vec3 from = player.position();
                    Fx.flash(level, from.add(0, 1, 0), 0xB08968, tier);
                    Fx.burst(level, stoneBits(), from.add(0, 0.5, 0),
                            Fx.n(80, tier), 0.9, 0.18);
                    Fx.expandingRing(level, ParticleTypes.CLOUD,
                            from.add(0, 0.25, 0), 0.5, 3.2, 6, 1);
                    player.setDeltaMovement(look.x * 1.5, 1.55, look.z * 1.5);
                    player.hurtMarked = true;
                    player.fallDistance = 0;
                    Fx.shake(player, 0.3f, 8f, 11);
                    Fx.afterimage(player, Fx.dust(0xB08968, 1.9f), 20);
                    Fx.aura(player, stoneBits(), 26, 1, Fx.n(8, tier));
                    Fx.aura(player, ParticleTypes.CLOUD, 26, 2, Fx.n(5, tier));
                    AbilityUtil.sound(player, SoundEvents.STONE_BREAK, 1.1f, 0.8f);
                    // Crash down ON LANDING (v3.2.1 fix: the old
                    // fixed 26-tick timer slammed mid-air, so the
                    // crater formed in the sky). Dive after apex,
                    // then poll for ground contact.
                    Fx.schedule(level, 15, () -> {
                        if (!player.isAlive()) return;
                        Vec3 v = player.getDeltaMovement();
                        player.setDeltaMovement(v.x * 0.6, -1.35, v.z * 0.6);
                        player.hurtMarked = true;
                    });
                    boolean[] slammed = {false};
                    Fx.repeat(level, 2, 45, step -> {
                        if (slammed[0] || !player.isAlive()) return;
                        if (step < 8) return; // still rising
                        if (!player.onGround() && step < 44) return;
                        slammed[0] = true;
                        player.fallDistance = 0;
                        Vec3 center = player.position();
                        double radius = 7.5 * Fx.sizeMul(tier)
                                * 1.25;
                        for (LivingEntity e : AbilityUtil.nearby(player, center, radius)) {
                            AbilityUtil.hurt(player, e, 14f * scale); // ult AoE budget
                            Vec3 push = e.position().subtract(center).normalize().scale(2.0);
                            e.setDeltaMovement(push.x, 1.0, push.z);
                            e.hurtMarked = true;
                        }
                        // LOGICAL destruction: you crash INTO the
                        // ground here, so a wide shallow impact
                        // crater at the landing point is correct.
                        // v3.2.1: MOST destructive terrain ult -
                        // deep crater + fissures + shockwave ring.
                        com.omni.power.UltDestruction.meteorImpact(level,
                                center.add(0, 0.2, 0));
                        Fx.flash(level, center.add(0, 0.8, 0), 0xB08968, tier);
                                                Fx.burst(level, stoneBits(), center.add(0, 0.5, 0),
                                Fx.n(50, tier), 1.9, 0.3);
                        Fx.burst(level, dirtBits(), center.add(0, 0.5, 0),
                                Fx.n(60, tier), 1.7, 0.26);
                        Fx.burst(level, cobbleBits(), center.add(0, 0.6, 0),
                                Fx.n(60, tier), 1.5, 0.22);
                        Fx.burst(level, ParticleTypes.CLOUD, center.add(0, 0.6, 0),
                                Fx.n(50, tier), 2.4, 0.15);
                        Fx.spokes(level, dirtBits(), center.add(0, 0.15, 0), radius * 1.2, 14);
                        Fx.spokes(level, stoneBits(), center.add(0, 0.3, 0), radius, 11);
                        Fx.expandingRing(level, ParticleTypes.CLOUD,
                                center.add(0, 0.35, 0), 0.8, radius * 1.2, 11, 1);
                        Fx.schedule(level, 3, () -> Fx.expandingRing(level,
                                ParticleTypes.CLOUD, center.add(0, 1.0, 0),
                                0.8, radius, 10, 1));
                        Fx.schedule(level, 6, () -> Fx.expandingRing(level,
                                Fx.dust(0xB08968, 2.1f), center.add(0, 1.7, 0),
                                0.8, radius * 0.8, 9, 1));
                        Fx.vortex(level, stoneBits(), Fx.dust(0x8A5A3B, 1.9f),
                                center, 2.0, 4.5, 3, 15);
                        Fx.lingerRing(level, ParticleTypes.CLOUD,
                                center.add(0, 0.25, 0), radius, 75);
                        Fx.afterglow(level, dirtBits(), center, radius * 0.85, 65, Fx.n(5, tier));
                        Fx.shakeNearby(level, center, 17, 2.2f, 5f, 17);
                        AbilityUtil.sound(player, SoundEvents.ANVIL_LAND, 1.3f, 0.5f);
                        AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE, 1.1f, 1.0f);
                        Fx.schedule(level, 4, () -> AbilityUtil.sound(player,
                                SoundEvents.STONE_BREAK, 1.2f, 0.55f));
                    });
                });
            })
        );
    }
}
