package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.AbilityUtil;
import com.omni.power.Power;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Lightning power. */
public class StormbornPower implements Power {
    @Override public String id() { return "stormborn"; }
    @Override public String displayName() { return "Stormborn"; }
    @Override public String description() { return "The sky answers when you call."; }
    @Override public int color() { return 0xFFD93B; }

    private static void strike(ServerPlayer player, BlockPos pos) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(player.level());
        if (bolt != null) {
            bolt.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            bolt.setCause(player); // so kills credit you
            player.level().addFreshEntity(bolt);
        }
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            new Ability("Lightning Strike", 20f, 0, (player, scale) -> {
                strike(player, AbilityUtil.targetBlock(player, 32));
                // Bonus ability damage on top of the bolt itself.
                LivingEntity target = AbilityUtil.targetEntity(player, 32);
                if (target != null) AbilityUtil.hurt(player, target, 4f * scale);
            }),
            new Ability("Static Surge", 15f, 5, (player, scale) -> {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 2));
                player.addEffect(new MobEffectInstance(MobEffects.JUMP, 160, 1));
                AbilityUtil.particles(player, ParticleTypes.ELECTRIC_SPARK,
                        player.getX(), player.getY() + 1, player.getZ(), 40, 0.5);
                AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.5f, 1.8f);
            }),
            new Ability("Tempest", 55f, 10, (player, scale) -> {
                BlockPos center = AbilityUtil.targetBlock(player, 32);
                strike(player, center);
                for (int i = 0; i < 6; i++) {
                    int dx = ThreadLocalRandom.current().nextInt(-6, 7);
                    int dz = ThreadLocalRandom.current().nextInt(-6, 7);
                    strike(player, center.offset(dx, 0, dz));
                }
                for (LivingEntity e : AbilityUtil.nearby(player,
                        center.getCenter(), 8)) {
                    AbilityUtil.hurt(player, e, 6f * scale);
                }
            })
        );
    }
}
