package com.omni.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Spectral weapon MODEL entity (v3.4.0, 8th power): pale
 * lilac translucent weapons - floating soul sword (passive),
 * thrown spear, orbiting chakrams, crossbow + bolts, gauntlet
 * guard discs and the giant ult hammer. One entity type,
 * variant-synced, server-authoritative, no physics, never
 * saved. Movement is manager-driven (SpectralArsenal) or a
 * straight velocity for spear/bolts.
 *
 * HAND variant (dev12 remake): GeckoLib geo model with
 * articulated fingers (tools/make_spectral_hand.py), driven
 * by the synced POSE below - summon/idle/grab/hold/slam/
 * release clips, server picks the phase, client blends.
 * Other variants keep the code-drawn renderer and never
 * play these clips. GeckoLib is a required dependency on
 * both sides, so the common entity may implement GeoEntity.
 */
public class SpectralModelEntity extends Entity
        implements GeoEntity {
    public static final int SWORD = 0;
    public static final int SPEAR = 1;
    public static final int CHAKRAM = 2;
    public static final int BOLT = 3;
    public static final int GAUNTLET = 4;
    public static final int HAMMER = 5;
    public static final int CROSSBOW = 6;
    public static final int HAND = 7; // spectral hand (slot 3)

    // Hand pose phases (dev12), synced server -> client.
    public static final int POSE_IDLE = 0;
    public static final int POSE_SUMMON = 1;
    public static final int POSE_GRAB = 2;
    public static final int POSE_HOLD = 3;
    public static final int POSE_SLAM = 4;   // punch fist
    public static final int POSE_RELEASE = 5;

    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(SpectralModelEntity.class,
                    EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE =
            SynchedEntityData.defineId(SpectralModelEntity.class,
                    EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> POSE =
            SynchedEntityData.defineId(SpectralModelEntity.class,
                    EntityDataSerializers.INT);
    // Bumped on every pose change so a repeated grab/slam
    // restarts its clip instead of continuing the old one.
    private static final EntityDataAccessor<Integer> POSE_SERIAL =
            SynchedEntityData.defineId(SpectralModelEntity.class,
                    EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache =
            GeckoLibUtil.createInstanceCache(this);

    private int lifeTicks = -1; // -1 = manager-controlled
    private int age;
    // Crossbow bolt state (v3.5.0): damage once per target,
    // pierce on full charge, sticks in block/mob 5-6s.
    public static final int BOLT_STICK_TICKS = 110; // 5.5s
    private java.util.UUID boltOwner;
    private float boltDamage;
    private int pierceLeft;
    private final java.util.Set<java.util.UUID> boltHit =
            new java.util.HashSet<>();
    private java.util.UUID stuckTarget;
    private Vec3 stuckOffset;
    private int stuckAge = -1;

    public void armBolt(java.util.UUID owner, float damage, int pierce) {
        boltOwner = owner;
        boltDamage = damage;
        pierceLeft = pierce;
        lifeTicks = 400;
    }
    public boolean isStuck() { return stuckAge >= 0; }

    /** Yaw/pitch aligning +Z tip with velocity. Pure. */
    public static float yawFromVelocity(Vec3 v) {
        return (float) Math.toDegrees(Math.atan2(-v.x, v.z));
    }
    public static float pitchFromVelocity(Vec3 v) {
        double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
        return (float) Math.toDegrees(Math.atan2(-v.y, horiz));
    }

    public SpectralModelEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setInvulnerable(true);
        this.setSilent(true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(VARIANT, SWORD);
        entityData.define(SIZE, 1.0f);
        entityData.define(POSE, POSE_IDLE);
        entityData.define(POSE_SERIAL, 0);
    }

    public int variant() { return entityData.get(VARIANT); }
    public float size() { return entityData.get(SIZE); }
    public int pose() { return entityData.get(POSE); }
    public int poseSerial() { return entityData.get(POSE_SERIAL); }

    /** Server: switch hand phase. No-op if already there,
     *  unless restart (repeat punch/grab replays the clip). */
    public void setPose(int pose, boolean restart) {
        if (pose() == pose && !restart) return;
        entityData.set(POSE, pose);
        entityData.set(POSE_SERIAL, poseSerial() + 1);
    }

    // ---- GeckoLib (HAND variant only) ----
    private static final RawAnimation[] POSE_CLIPS = {
            RawAnimation.begin().thenLoop("idle"),
            RawAnimation.begin().thenPlay("summon")
                    .thenLoop("idle"),
            RawAnimation.begin().thenPlayAndHold("grab"),
            RawAnimation.begin().thenLoop("hold"),
            RawAnimation.begin().thenPlay("slam")
                    .thenLoop("idle"),
            RawAnimation.begin().thenPlay("release")
                    .thenLoop("idle")};
    // Blend ticks per pose: action clips snap in fast (their
    // own coil keyframes carry the anticipation), calm poses
    // cross-fade so fingers never pop between phases.
    private static final int[] POSE_BLEND = {5, 0, 1, 5, 1, 2};

    @Override
    public void registerControllers(
            AnimatableManager.ControllerRegistrar controllers) {
        int[] lastSerial = {-1};
        controllers.add(new AnimationController<>(this,
                "spectral_hand", 5, state -> {
            if (variant() != HAND) return PlayState.STOP;
            int pose = Math.max(0, Math.min(
                    POSE_CLIPS.length - 1, pose()));
            state.getController().setTransitionLength(
                    POSE_BLEND[pose]);
            if (poseSerial() != lastSerial[0]) {
                lastSerial[0] = poseSerial();
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(POSE_CLIPS[pose]);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
    public int ageTicks() { return age; }

    public static SpectralModelEntity spawn(ServerLevel level, int variant,
                                            Vec3 pos, float size,
                                            float yaw, float pitch,
                                            int lifeTicks) {
        SpectralModelEntity e = new SpectralModelEntity(
                com.omni.OmniMod.SPECTRAL_MODEL.get(), level);
        e.entityData.set(VARIANT, variant);
        e.entityData.set(SIZE, size);
        e.lifeTicks = lifeTicks;
        e.setPos(pos.x, pos.y, pos.z);
        e.setYRot(yaw);
        e.setXRot(pitch);
        level.addFreshEntity(e);
        return e;
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        Vec3 v = getDeltaMovement();
        // Align tip with flight direction on BOTH sides.
        if (v.lengthSqr() > 0.0001 && stuckAge < 0) {
            setYRot(yawFromVelocity(v));
            setXRot(pitchFromVelocity(v));
        }
        if (level().isClientSide) return;
        if (variant() == BOLT && boltDamage > 0) {
            tickBolt();
            return;
        }
        if (v.lengthSqr() > 0.0001) {
            setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        }
        if (lifeTicks > 0 && age > lifeTicks) discard();
    }

    private void dustExpire() {
        if (level() instanceof ServerLevel sl) {
            com.omni.power.Fx.burst(sl,
                    com.omni.power.Fx.dust(0xC9A7EB, 1.4f),
                    position(), 8, 0.35, 0.04);
            com.omni.power.Fx.burst(sl,
                    com.omni.power.Fx.dust(0xF5C542, 1.1f),
                    position(), 3, 0.3, 0.03);
        }
        discard();
    }

    private void tickBolt() {
        ServerLevel sl = (ServerLevel) level();
        if (stuckAge >= 0) {
            stuckAge++;
            if (stuckTarget != null) {
                var target = sl.getEntity(stuckTarget);
                if (target == null || !target.isAlive()) {
                    dustExpire();
                    return;
                }
                Vec3 at = target.position().add(stuckOffset);
                setPos(at.x, at.y, at.z);
            }
            if (stuckAge >= BOLT_STICK_TICKS) dustExpire();
            return;
        }
        if (age > 60) { dustExpire(); return; } // missed: fade
        Vec3 vel = getDeltaMovement();
        var owner = boltOwner == null ? null
                : (net.minecraft.server.level.ServerPlayer)
                        sl.getPlayerByUUID(boltOwner);
        for (int sub = 0; sub < 4; sub++) {
            Vec3 next = position().add(vel.scale(0.25));
            // Mob hit (damage once per target).
            var box = new net.minecraft.world.phys.AABB(next, next)
                    .inflate(0.55);
            for (var e : sl.getEntitiesOfClass(
                    net.minecraft.world.entity.LivingEntity.class, box,
                    e -> e.isAlive() && !e.getUUID().equals(boltOwner))) {
                if (!boltHit.add(e.getUUID())) continue;
                if (owner != null) {
                    com.omni.power.AbilityUtil.hurt(owner, e, boltDamage);
                }
                com.omni.power.Fx.burst(sl,
                        com.omni.power.Fx.dust(0x8B5CF6, 1.3f),
                        e.position().add(0, 1.1, 0), 6, 0.4, 0.08);
                if (pierceLeft > 0) {
                    pierceLeft--;
                } else {
                    stuckTarget = e.getUUID();
                    stuckOffset = next.subtract(e.position());
                    stuckAge = 0;
                    setDeltaMovement(Vec3.ZERO);
                    setPos(next.x, next.y, next.z);
                    return;
                }
            }
            // Block hit: stick in the block face.
            var bp = net.minecraft.core.BlockPos.containing(
                    next.add(vel.normalize().scale(0.35)));
            var state = sl.getBlockState(bp);
            if (!state.isAir()
                    && !state.getCollisionShape(sl, bp).isEmpty()
                    && state.getFluidState().isEmpty()) {
                stuckAge = 0;
                stuckTarget = null;
                setDeltaMovement(Vec3.ZERO);
                setPos(next.x, next.y, next.z);
                sl.playSound(null, next.x, next.y, next.z,
                        net.minecraft.sounds.SoundEvents.ARROW_HIT,
                        net.minecraft.sounds.SoundSource.PLAYERS,
                        0.8f, 1.3f);
                return;
            }
            setPos(next.x, next.y, next.z);
        }
        // Lilac trail dust, small amount.
        if (age % 2 == 0) {
            com.omni.power.Fx.burst(sl, com.omni.power.Fx.dust(0xC9A7EB, 1.2f), new net.minecraft.world.phys.Vec3(getX(), getY(), getZ()), 1, 0.05, 0.0);
        }
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) {
        return false; // spectral models, not mobs
    }
    @Override public boolean shouldBeSaved() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(VARIANT, tag.getInt("Variant"));
        entityData.set(SIZE, tag.getFloat("Size"));
        entityData.set(POSE, tag.getInt("Pose"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Variant", variant());
        tag.putFloat("Size", size());
        tag.putInt("Pose", pose());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
