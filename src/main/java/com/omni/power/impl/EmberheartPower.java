package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.AbilityUtil;
import com.omni.power.Power;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Fire power. Use this file as the template for your own custom powers. */
public class EmberheartPower implements Power {
    @Override public String id() { return "emberheart"; }
    @Override public String displayName() { return "Emberheart"; }
    @Override public String description() { return "A living flame beats in your chest."; }
    @Override public int color() { return 0xFF6A00; }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - unlocked immediately
            new Ability("Flame Bolt", 15f, 0, (player, scale) -> {
                Vec3 eye = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                // Draw a line of fire particles so it looks like a bolt.
                for (double d = 1; d < 24; d += 0.8) {
                    Vec3 p = eye.add(look.scale(d));
                    AbilityUtil.particles(player, ParticleTypes.FLAME, p.x, p.y, p.z, 2, 0.05);
                }
                LivingEntity target = AbilityUtil.targetEntity(player, 24);
                if (target != null) {
                    AbilityUtil.hurt(player, target, 7f * scale);
                    target.setSecondsOnFire(4);
                }
                AbilityUtil.sound(player, SoundEvents.BLAZE_SHOOT, 0.8f, 1.1f);
            }),
            // Slot 1 - mastery 5
            new Ability("Ember Dash", 20f, 5, (player, scale) -> {
                Vec3 look = player.getLookAngle();
                player.setDeltaMovement(look.x * 1.6, Math.max(0.35, look.y * 1.2), look.z * 1.6);
                player.hurtMarked = true; // force velocity sync to client
                AbilityUtil.particles(player, ParticleTypes.FLAME,
                        player.getX(), player.getY() + 1, player.getZ(), 30, 0.4);
                AbilityUtil.sound(player, SoundEvents.FIRECHARGE_USE, 0.9f, 1.3f);
            }),
            // Slot 2 - mastery 10
            new Ability("Inferno Nova", 45f, 10, (player, scale) -> {
                for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 6)) {
                    AbilityUtil.hurt(player, e, 12f * scale);
                    e.setSecondsOnFire(6);
                    Vec3 push = e.position().subtract(player.position()).normalize().scale(1.2);
                    e.setDeltaMovement(push.x, 0.6, push.z);
                    e.hurtMarked = true;
                }
                AbilityUtil.particles(player, ParticleTypes.EXPLOSION,
                        player.getX(), player.getY() + 1, player.getZ(), 4, 1.5);
                AbilityUtil.particles(player, ParticleTypes.FLAME,
                        player.getX(), player.getY() + 1, player.getZ(), 80, 2.0);
                AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE, 1.0f, 1.2f);
            })
        );
    }
}
