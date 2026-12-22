package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.AbilityUtil;
import com.omni.power.Power;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Earth / tank power. */
public class StonefistPower implements Power {
    @Override public String id() { return "stonefist"; }
    @Override public String displayName() { return "Stonefist"; }
    @Override public String description() { return "The ground itself fights for you."; }
    @Override public int color() { return 0xB08968; }

    @Override
    public List<Ability> abilities() {
        return List.of(
            new Ability("Seismic Slam", 20f, 0, (player, scale) -> {
                for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 5)) {
                    AbilityUtil.hurt(player, e, 8f * scale);
                    Vec3 push = e.position().subtract(player.position()).normalize().scale(1.5);
                    e.setDeltaMovement(push.x, 0.7, push.z);
                    e.hurtMarked = true;
                }
                AbilityUtil.particles(player, ParticleTypes.CLOUD,
                        player.getX(), player.getY() + 0.2, player.getZ(), 60, 1.8);
                AbilityUtil.sound(player, SoundEvents.ANVIL_LAND, 1.0f, 0.6f);
            }),
            new Ability("Stone Skin", 25f, 5, (player, scale) -> {
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 300, 1));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 300, 1));
                AbilityUtil.particles(player, ParticleTypes.CRIT,
                        player.getX(), player.getY() + 1, player.getZ(), 30, 0.5);
                AbilityUtil.sound(player, SoundEvents.STONE_PLACE, 1.0f, 0.7f);
            }),
            new Ability("Boulder Throw", 35f, 10, (player, scale) -> {
                LivingEntity target = AbilityUtil.targetEntity(player, 28);
                Vec3 eye = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                for (double d = 1; d < 28; d += 1.0) {
                    Vec3 p = eye.add(look.scale(d));
                    AbilityUtil.particles(player, ParticleTypes.CLOUD, p.x, p.y, p.z, 3, 0.15);
                }
                if (target != null) {
                    AbilityUtil.hurt(player, target, 14f * scale);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2));
                }
                AbilityUtil.sound(player, SoundEvents.ANVIL_LAND, 0.8f, 0.9f);
            })
        );
    }
}
