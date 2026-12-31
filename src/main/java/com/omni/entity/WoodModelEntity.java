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

/**
 * Real Wood MODEL entity (v3.0.0) - not particles. Owner
 * concept (docs/references/wood-concept.webp): twisting vine
 * grabbing a zombie, roots wrapping legs, giant purple poison
 * flower, dirt debris flying. Variants share one entity type:
 *  - VINE: twisting vine arm that extends from the caster's
 *    hand toward the target (Wood Whip). Length is synced so
 *    it visibly grows, then retracts.
 *  - ROOT: gnarled root column erupting around a trapped
 *    enemy (Root Trap / Giant Tree roots).
 *  - FLOWER: giant purple bloom that opens (Poison Bloom).
 * Server-authoritative, no physics, never saved, short life.
 */
public class WoodModelEntity extends Entity {
    public static final int VINE = 0;
    public static final int ROOT = 1;
    public static final int FLOWER = 2;
    /** Vine under pull tension (dev9): rendered straight
     *  and taut instead of twisting loose. Same synced
     *  variant field - no new packet/entity-data. */
    public static final int VINE_TAUT = 3;

    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(WoodModelEntity.class,
                    EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE =
            SynchedEntityData.defineId(WoodModelEntity.class,
                    EntityDataSerializers.FLOAT);

    private int lifeTicks = 60;
    private int age;

    public WoodModelEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setInvulnerable(true);
        this.setSilent(true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(VARIANT, VINE);
        entityData.define(SIZE, 1.0f);
    }

    public int variant() { return entityData.get(VARIANT); }
    public float size() { return entityData.get(SIZE); }
    public void setSize(float size) { entityData.set(SIZE, size); }
    public int ageTicks() { return age; }

    private static WoodModelEntity spawn(ServerLevel level, int variant,
                                         Vec3 pos, float size,
                                         float yaw, float pitch,
                                         int lifeTicks) {
        WoodModelEntity e = new WoodModelEntity(
                com.omni.OmniMod.WOOD_MODEL.get(), level);
        e.entityData.set(VARIANT, variant);
        e.entityData.set(SIZE, size);
        e.lifeTicks = lifeTicks;
        e.setPos(pos.x, pos.y, pos.z);
        e.setYRot(yaw);
        e.setXRot(pitch);
        level.addFreshEntity(e);
        return e;
    }

    /** Vine arm from the caster's hand, pointing at the target. */
    public static WoodModelEntity vine(ServerLevel level, Vec3 from,
                                       Vec3 dir, int lifeTicks) {
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float pitch = (float) Math.toDegrees(Math.asin(
                Math.max(-1, Math.min(1, dir.y))));
        return spawn(level, VINE, from, 0.4f, yaw, pitch, lifeTicks);
    }

    /** Taut vine from hand to pull anchor (Sneak+cast). */
    public static WoodModelEntity vineTaut(ServerLevel level, Vec3 from,
                                       Vec3 dir, int lifeTicks) {
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float pitch = (float) Math.toDegrees(Math.asin(
                Math.max(-1, Math.min(1, dir.y))));
        return spawn(level, VINE_TAUT, from, 0.4f, yaw, pitch, lifeTicks);
    }

    /** Root column erupting at a ground position. */
    public static WoodModelEntity root(ServerLevel level, Vec3 ground,
                                       float height, float yaw,
                                       int lifeTicks) {
        return spawn(level, ROOT, ground, height, yaw, 0f, lifeTicks);
    }

    /** Giant poison flower at a ground position. */
    public static WoodModelEntity flower(ServerLevel level, Vec3 ground,
                                         float size, int lifeTicks) {
        return spawn(level, FLOWER, ground, size, 0f, 0f, lifeTicks);
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        if (!level().isClientSide && age > lifeTicks) discard();
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) {
        return false; // models, not mobs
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
