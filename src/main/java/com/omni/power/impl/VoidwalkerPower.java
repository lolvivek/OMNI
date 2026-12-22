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

/** Shadow / teleport power. */
public class VoidwalkerPower implements Power {
    @Override public String id() { return "voidwalker"; }
    @Override public String displayName() { return "Voidwalker"; }
    @Override public String description() { return "You step between shadows."; }
    @Override public int color() { return 0x9B5DE5; }

    @Override
    public List<Ability> abilities() {
        return List.of(
            new Ability("Blink", 15f, 0, (player, scale) -> {
                Vec3 look = player.getLookAngle();
                Vec3 from = player.position();
                // Step forward until just before a wall so we don't suffocate.
                Vec3 dest = from;
                for (double d = 1; d <= 10; d += 0.5) {
                    Vec3 candidate = from.add(look.x * d, 0, look.z * d);
                    if (!player.level().noCollision(player,
                            player.getBoundingBox().move(candidate.subtract(from)))) {
                        break;
                    }
                    dest = candidate;
                }
                AbilityUtil.particles(player, ParticleTypes.PORTAL,
                        from.x, from.y + 1, from.z, 40, 0.4);
                player.teleportTo(dest.x, dest.y, dest.z);
                AbilityUtil.particles(player, ParticleTypes.PORTAL,
                        dest.x, dest.y + 1, dest.z, 40, 0.4);
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_TELEPORT, 0.9f, 1.2f);
            }),
            new Ability("Shadow Veil", 25f, 5, (player, scale) -> {
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 240, 0, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 240, 0));
                AbilityUtil.particles(player, ParticleTypes.SMOKE,
                        player.getX(), player.getY() + 1, player.getZ(), 40, 0.5);
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_AMBIENT, 0.7f, 0.6f);
            }),
            new Ability("Void Grasp", 40f, 10, (player, scale) -> {
                for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 10)) {
                    Vec3 pull = player.position().subtract(e.position()).normalize().scale(1.4);
                    e.setDeltaMovement(pull.x, 0.55, pull.z);
                    e.hurtMarked = true;
                    AbilityUtil.hurt(player, e, 8f * scale);
                    AbilityUtil.particles(player, ParticleTypes.PORTAL,
                            e.getX(), e.getY() + 1, e.getZ(), 15, 0.3);
                }
                AbilityUtil.sound(player, SoundEvents.ENDER_DRAGON_FLAP, 1.0f, 0.7f);
            })
        );
    }
}
