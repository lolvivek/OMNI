package com.omni.entity;

import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * A real ice-crystal MODEL entity (v2.9.0 Frost) - not particles.
 * Two variants share one entity type + renderer:
 *  - SHARD: elongated crystal projectile (Frost Shard). Flies
 *    straight, server checks entity/block impact, damage + slow +
 *    freeze ticks land on visual impact.
 *  - SPIKE: tapered ice spike that erupts from the ground
 *    (Ice Spikes / Absolute Zero ring), holds, then sinks and
 *    shatters. Damage is applied by the casting code at eruption;
 *    the entity itself is the visible model.
 * Server-authoritative, no gravity, no physics, never saved to
 * disk (builder noSave + short life), capped counts by callers.
 * Client interpolation comes from entity tracking (update
 * interval 1), so motion is smooth, no jitter.
 */
public class IceCrystalEntity extends Entity {
    public static final int SHARD = 0;
    public static final int SPIKE = 1;

    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(IceCrystalEntity.class,
                    EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE =
            SynchedEntityData.defineId(IceCrystalEntity.class,
                    EntityDataSerializers.FLOAT);

    // Server-only gameplay fields (never synced, never saved).
    @Nullable private UUID ownerId;
    private float damage;
    private int lifeTicks = 40;
    private int age;
    private double baseY;      // spike: ground level it erupts to
    private boolean impacted;

    public IceCrystalEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setInvulnerable(true);
        this.setSilent(true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(VARIANT, SHARD);
        entityData.define(SIZE, 1.0f);
    }

    public int variant() { return entityData.get(VARIANT); }
    public float size() { return entityData.get(SIZE); }

    public static final double SHARD_SPEED = 2.7;
    public static final int SHARD_LIFE = 26; // ~70 blocks

    /** Spawn a flying crystal shard (dev44 long range:
     *  the old call passed speed as SIZE and flew 1.6). */
    public static IceCrystalEntity shard(ServerLevel level, ServerPlayer owner,
                                         Vec3 from, Vec3 dir, float damage,
                                         float speedMul) {
        IceCrystalEntity e = new IceCrystalEntity(
                com.omni.OmniMod.ICE_CRYSTAL.get(), level);
        e.entityData.set(VARIANT, SHARD);
        e.entityData.set(SIZE, 1.0f);
        e.ownerId = owner.getUUID();
        e.damage = damage;
        e.lifeTicks = SHARD_LIFE;
        e.setPos(from.x, from.y, from.z);
        e.setDeltaMovement(dir.normalize().scale(SHARD_SPEED * speedMul));
        e.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        e.setXRot((float) Math.toDegrees(Math.asin(
                Math.max(-1, Math.min(1, dir.y)))));
        level.addFreshEntity(e);
        return e;
    }

    /**
     * Spawn an erupting spike at a ground position. It rises over
     * 6 ticks (eased by the tick maths below), holds, sinks in
     * the last 8 ticks and shatters. {@code tiltDeg} leans it
     * outward like the concept art; {@code yawDeg} picks the lean
     * direction.
     */
    public static IceCrystalEntity spike(ServerLevel level, Vec3 ground,
                                         float height, float tiltDeg,
                                         float yawDeg, int lifeTicks) {
        IceCrystalEntity e = new IceCrystalEntity(
                com.omni.OmniMod.ICE_CRYSTAL.get(), level);
        e.entityData.set(VARIANT, SPIKE);
        e.entityData.set(SIZE, height);
        e.lifeTicks = lifeTicks;
        e.baseY = ground.y;
        e.setPos(ground.x, ground.y - height, ground.z);
        e.setYRot(yawDeg);
        e.setXRot(tiltDeg);
        level.addFreshEntity(e);
        return e;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        age++;
        if (age > lifeTicks) {
            shatter();
            discard();
            return;
        }
        if (variant() == SHARD) tickShard();
        else tickSpike();
    }

    private void tickShard() {
        if (impacted) return;
        Vec3 vel = getDeltaMovement();
        // Substep so a fast shard cannot tunnel through a mob.
        for (int sub = 1; sub <= 3; sub++) {
            Vec3 pos = position().add(vel.scale(sub / 3.0));
            AABB box = new AABB(pos, pos).inflate(0.55);
            for (LivingEntity target : level().getEntitiesOfClass(
                    LivingEntity.class, box,
                    e -> e.isAlive() && !e.getUUID().equals(ownerId))) {
                setPos(pos.x, pos.y, pos.z);
                impact(target);
                return;
            }
            var bp = net.minecraft.core.BlockPos.containing(pos);
            var state = level().getBlockState(bp);
            if (!state.isAir()
                    && !state.getCollisionShape(level(), bp).isEmpty()) {
                setPos(pos.x, pos.y, pos.z);
                impact(null);
                return;
            }
        }
        Vec3 next = position().add(vel);
        setPos(next.x, next.y, next.z);
        // Small snow trail (capped: 3 particles/tick, ~0.5s life).
        if (level() instanceof ServerLevel sl) {
            com.omni.power.Fx.burst(sl, ParticleTypes.SNOWFLAKE, new net.minecraft.world.phys.Vec3(getX(), getY(), getZ()), 2, 0.12, 0.01);
            com.omni.power.Fx.burst(sl, Fx.dust(0x9BE7FF, 1.2f), new net.minecraft.world.phys.Vec3(getX(), getY(), getZ()), 1, 0.08, 0.0);
        }
    }

    private void impact(@Nullable LivingEntity target) {
        impacted = true;
        if (level() instanceof ServerLevel sl) {
            Vec3 pos = position();
            Fx.flash(sl, pos, 0x4FC3FF, 4);
            Fx.burst(sl, ParticleTypes.SNOWFLAKE, pos, 26, 0.45, 0.12);
            com.omni.power.Fx.burst(sl, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.x, pos.y, pos.z), 22, 0.35, 0.14);
            sl.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0f, 1.5f);
            // Shard shatters cold into the surface (dev12):
            // tiny freeze patch where it actually hit -
            // water skins over, ground gets snow. Gated.
            if (target == null) {
                com.omni.power.UltDestruction.freezeSurface(
                        sl, pos, 1.2, 5);
            }
            ServerPlayer owner = ownerId == null ? null
                    : (ServerPlayer) sl.getPlayerByUUID(ownerId);
            if (target != null && owner != null) {
                AbilityUtil.hurt(owner, target, damage);
                target.addEffect(new MobEffectInstance(
                        MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
                target.setTicksFrozen(Math.min(
                        target.getTicksRequiredToFreeze() + 40,
                        target.getTicksFrozen() + 100));
            }
        }
        discard();
    }

    private void tickSpike() {
        float height = size();
        double y;
        int riseTicks = 6;
        int sinkTicks = 8;
        if (age <= riseTicks) {
            // Ease-out rise: fast burst, soft settle (no snap).
            double t = age / (double) riseTicks;
            double eased = 1 - Math.pow(1 - t, 3);
            y = baseY - height * (1 - eased);
        } else if (age > lifeTicks - sinkTicks) {
            double t = (age - (lifeTicks - sinkTicks)) / (double) sinkTicks;
            y = baseY - height * t * t; // ease-in sink
        } else {
            y = baseY;
        }
        setPos(getX(), y, getZ());
    }

    /** Ice shatter puff when a spike's life ends. */
    private void shatter() {
        if (variant() != SPIKE) return;
        if (level() instanceof ServerLevel sl) {
            Vec3 pos = position().add(0, size() * 0.4, 0);
            com.omni.power.Fx.burst(sl, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.x, pos.y, pos.z), 14, 0.4, 0.1);
            com.omni.power.Fx.burst(sl, ParticleTypes.SNOWFLAKE, new net.minecraft.world.phys.Vec3(pos.x, pos.y, pos.z), 8, 0.4, 0.03);
        }
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) {
        return false; // models, not mobs - cannot be hit
    }
    @Override public boolean shouldBeSaved() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(VARIANT, tag.getInt("Variant"));
        entityData.set(SIZE, tag.getFloat("Size"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Variant", variant());
        tag.putFloat("Size", size());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
