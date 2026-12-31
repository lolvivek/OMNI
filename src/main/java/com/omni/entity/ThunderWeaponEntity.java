package com.omni.entity;

import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import com.omni.power.GroundRepair;
import com.omni.power.ThunderWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Thrown held weapon wrapped in thunder (v3.5.0, Storm
 * slot 2). Carries the EXACT main-hand stack (synced for
 * rendering); empty stack = summoned temporary thunder axe.
 * Flies head/tip-first (slight roll only, v3.6.2), FULL destruction in its path tunnel (radius by
 * weapon): everything breakable incl obsidian/containers/
 * crafted house blocks; only hardness<0 stays. Container
 * contents drop, blocks drop nothing. Only config
 * ultDestruction + spawn protection gate it (mobGriefing
 * does not). Damages mobs,
 * then returns to the hand. Out of render distance it
 * snaps closer and keeps flying in; death/unload is
 * handled by ThunderWeapon (owed stack flies back).
 */
public class ThunderWeaponEntity extends Entity {
    public static final int THROWN = 0;
    public static final int STUCK = 1;
    public static final int RETURNING = 2;
    public static final int FLOATING = 3;

    private static final EntityDataAccessor<Integer> MODE =
            SynchedEntityData.defineId(ThunderWeaponEntity.class,
                    EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> STACK =
            SynchedEntityData.defineId(ThunderWeaponEntity.class,
                    EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> SUMMONED =
            SynchedEntityData.defineId(ThunderWeaponEntity.class,
                    EntityDataSerializers.BOOLEAN);

    @Nullable public UUID ownerId;
    public float damage = 8f;
    /** Max outbound range (tier-scaled, set on throw). */
    public double maxRange = 40.0;
    /** Owner Strength multiplier for knockback scaling. */
    public float strengthMul = 1f;
    private int age;
    private int blocksBroken;
    private final Set<UUID> hitOnce = new HashSet<>();

    public ThunderWeaponEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setInvulnerable(true);
        this.setSilent(true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(MODE, THROWN);
        entityData.define(STACK, ItemStack.EMPTY);
        entityData.define(SUMMONED, false);
    }

    public int mode() { return entityData.get(MODE); }
    public ItemStack stack() { return entityData.get(STACK); }
    public boolean summoned() { return entityData.get(SUMMONED); }
    public int ageTicks() { return age; }

    public void setMode(int mode) {
        // dev58: recall spam while returning reset age +
        // hitOnce (re-hits). Same mode = no-op.
        if (mode() == mode) return;
        entityData.set(MODE, mode);
        age = 0;
        if (mode == RETURNING) hitOnce.clear();
    }

    public static ThunderWeaponEntity spawn(ServerLevel level,
            ServerPlayer owner, Vec3 pos, Vec3 vel, float damage,
            ItemStack stack, boolean summoned, int mode) {
        ThunderWeaponEntity e = new ThunderWeaponEntity(
                com.omni.OmniMod.THUNDER_WEAPON.get(), level);
        e.ownerId = owner.getUUID();
        e.damage = damage;
        // Empty-hand summon carries NO real stack, ever:
        // it cannot become an inventory item on catch.
        e.entityData.set(STACK,
                summoned ? ItemStack.EMPTY : stack.copy());
        e.entityData.set(SUMMONED, summoned);
        e.setMode(mode);
        e.setPos(pos.x, pos.y, pos.z);
        e.setDeltaMovement(vel);
        e.setYRot(owner.getYRot());
        // Spawn guard (v3.5.1): one thrown entity per owner.
        // A second spawn while one is live returns the live
        // one instead of creating a duplicate weapon.
        ThunderWeaponEntity live = ThunderWeapon.active(owner);
        if (live != null && !live.isRemoved()) return live;
        level.addFreshEntity(e);
        ThunderWeapon.register(owner.getUUID(), e);
        return e;
    }

    @Nullable
    private ServerPlayer owner() {
        if (ownerId == null || !(level() instanceof ServerLevel sl)) {
            return null;
        }
        return (ServerPlayer) sl.getPlayerByUUID(ownerId);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) { age++; return; }
        ServerPlayer owner = owner();
        if (owner == null || !owner.isAlive()
                || owner.level() != level()) {
            // ThunderWeapon.cleanup/tick owes the stack back.
            discard();
            return;
        }
        age++;
        switch (mode()) {
            case THROWN -> tickThrown(owner);
            case STUCK -> {
                if (age % 14 == 0) trail(1);
                if (age > 160) setMode(RETURNING);
            }
            case RETURNING -> tickReturning(owner);
            case FLOATING -> tickFloating(owner);
            default -> discard();
        }
    }

    private void trail(int n) {
        if (level() instanceof ServerLevel sl) {
            // v3.6.2: blue-primary streak line along the last
            // tick of flight + 1 spark; purple secondary only
            // every 6 ticks. Low amount, no huge crosses.
            Vec3 vel = getDeltaMovement();
            if (vel.lengthSqr() > 0.01) {
                Fx.line(sl, Fx.dust(0x2EA6FF, 0.32f),
                        position().subtract(vel), position(), 0.7);
            }
            com.omni.power.Fx.burst(sl, ParticleTypes.ELECTRIC_SPARK, new net.minecraft.world.phys.Vec3(getX(), getY(), getZ()), n, 0.10, 0.02);
            if (age % 6 == 0) {
                com.omni.power.Fx.burst(sl, Fx.dust(0xA855F7, 0.4f), new net.minecraft.world.phys.Vec3(getX(), getY(), getZ()), 1, 0.08, 0.0);
            }
        }
    }

    private void tickThrown(ServerPlayer owner) {
        if (age % 2 == 0) trail(1);
        // Gentle drop only: head-first flight reaches the
        // full tier range (32->40) before returning.
        Vec3 vel = getDeltaMovement().add(0, -0.006, 0);
        setDeltaMovement(vel);
        double dx = getX() - owner.getX();
        double dz = getZ() - owner.getZ();
        if (age > 44 || dx * dx + dz * dz > maxRange * maxRange
                || distanceToSqr(owner) > 110 * 110) {
            setMode(RETURNING);
            return;
        }
        step(owner, vel, damage, true, false);
    }

    private void tickReturning(ServerPlayer owner) {
        if (age % 2 == 0) trail(1);
        Vec3 hand = owner.position().add(0, 1.25, 0);
        Vec3 to = hand.subtract(position());
        double dist = to.length();
        if (dist < 1.3) {
            catchWeapon(owner);
            return;
        }
        if (dist > 70) { // out of render: snap closer, fly in
            Vec3 near = hand.add(to.normalize().scale(-16));
            setPos(near.x, near.y + 2.5, near.z);
            return;
        }
        double speed = Math.min(ThunderWeapon.RETURN_MAX_SPEED,
                1.6 + age * 0.12);
        // Return flight CURVE: perpendicular sine arc that
        // flattens as it nears the hand (catch approach).
        Vec3 dir = to.normalize();
        Vec3 perp = new Vec3(-dir.z, 0, dir.x);
        double arc = Math.sin(Math.min(1.0, age / 16.0) * Math.PI)
                * Math.min(0.70, dist * 0.06);
        Vec3 vel = dir.scale(speed).add(perp.scale(arc))
                .add(0, arc * 0.6, 0);
        setDeltaMovement(vel);
        step(owner, vel, damage * 0.65f, true, true);
    }

    private void tickFloating(ServerPlayer owner) {
        double a = age * 0.09;
        Vec3 target = owner.position().add(Math.cos(a) * 0.95,
                1.35 + Math.sin(age * 0.14) * 0.12, Math.sin(a) * 0.95);
        Vec3 next = position().lerp(target, 0.32);
        setPos(next.x, next.y, next.z);
        if (age % 6 == 0) trail(1);
        if (age % 10 == 0 && ThunderWeapon.canReturn(owner, stack())) {
            // Claim token + delete entity BEFORE restoring.
            if (ThunderWeapon.claimReturn(owner, this)) {
                ItemStack back = stack().copy();
                discard();
                ThunderWeapon.tryReturn(owner, back);
            } else {
                discard(); // orphan copy: never restore twice
            }
        }
    }

    private void step(ServerPlayer owner, Vec3 vel, float dmg,
                      boolean smash, boolean returning) {
        ServerLevel sl = (ServerLevel) level();
        // Swept hit detection (v3.6.2 fast flight): 6
        // substeps + AABB spanning prev->next, so 2.2-2.6
        // blocks/tick cannot tunnel through mobs/blocks.
        for (int sub = 1; sub <= 6; sub++) {
            Vec3 prev = position();
            Vec3 pos = prev.add(vel.scale(1.0 / 6));
            AABB box = new AABB(prev, pos).inflate(0.85);
            for (LivingEntity target : sl.getEntitiesOfClass(
                    LivingEntity.class, box,
                    e -> e.isAlive() && e != owner)) {
                if (!hitOnce.add(target.getUUID())) continue;
                // Suited Battle player: thunder weapon feeds
                // the core (+100 charge) instead of damage +
                // knockback. Sparks/sound below still play.
                boolean absorbed = com.omni.power.armor
                        .SuitCharge.absorbLightning(owner, target,
                                com.omni.power.armor.SuitPowerMath
                                        .THUNDER_WEAPON_CHARGE);
                if (!absorbed) {
                AbilityUtil.hurt(owner, target, dmg);
                // Weight-based knockback along throw (or
                // return-curve) direction + slight up.
                double res = target.getAttributeValue(
                        net.minecraft.world.entity.ai.attributes
                                .Attributes.KNOCKBACK_RESISTANCE);
                double[] kb = ThunderWeapon.knockbackFor(
                        target.getMaxHealth(), target.getBbWidth(),
                        target instanceof net.minecraft.world.entity.player.Player,
                        strengthMul, res, returning);
                Vec3 dir = new Vec3(vel.x, 0, vel.z);
                if (dir.lengthSqr() < 0.001) dir = vel;
                dir = dir.normalize();
                target.setDeltaMovement(target.getDeltaMovement()
                        .add(dir.scale(kb[0])).add(0, kb[1], 0));
                target.hurtMarked = true;
                }
                Fx.burst(sl, ParticleTypes.ELECTRIC_SPARK,
                        target.position().add(0, 1, 0), 7, 0.35, 0.1);
                Fx.burst(sl, Fx.dust(0xA855F7, 0.6f),
                        target.position().add(0, 1, 0), 2, 0.3, 0.08);
                sl.playSound(null, pos.x, pos.y, pos.z,
                        SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS,
                        0.8f, 1.5f);
            }
            if (smash && smashBlocks(sl, pos, vel)
                    && mode() == THROWN) {
                setPos(pos.x, pos.y, pos.z);
                setMode(STUCK);
                sl.playSound(null, pos.x, pos.y, pos.z,
                        SoundEvents.ANVIL_LAND, SoundSource.PLAYERS,
                        0.7f, 1.3f);
                Fx.burst(sl, ParticleTypes.ELECTRIC_SPARK, pos,
                        6, 0.3, 0.1);
                return;
            }
            setPos(pos.x, pos.y, pos.z);
        }
    }

    private boolean smashBlocks(ServerLevel sl, Vec3 pos, Vec3 vel) {
        if (!ThunderWeapon.destructionAllowed(sl, pos)) {
            BlockPos bp = BlockPos.containing(
                    pos.add(vel.normalize().scale(0.6)));
            BlockState st = sl.getBlockState(bp);
            return !st.isAir()
                    && !st.getCollisionShape(sl, bp).isEmpty();
        }
        boolean blocked = false;
        BlockPos c = BlockPos.containing(pos);
        double radius = ThunderWeapon.tunnelRadius(stack());
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x++)
        for (int y = -r; y <= r; y++)
        for (int z = -r; z <= r; z++) {
            BlockPos bp = c.offset(x, y, z);
            if (bp.distToCenterSqr(pos) > radius * radius) continue;
            // Per-block spawn protection (dev12): the tunnel
            // edge cannot eat into protected spawn even when
            // the weapon centre is outside it.
            if (!com.omni.power.UltDestruction.allowedAt(sl, bp)) {
                BlockState st0 = sl.getBlockState(bp);
                if (!st0.isAir()
                        && !st0.getCollisionShape(sl, bp).isEmpty()
                        && bp.distToCenterSqr(pos) < 1.1) {
                    blocked = true;
                }
                continue;
            }
            BlockState st = sl.getBlockState(bp);
            if (st.isAir() || !st.getFluidState().isEmpty()) continue;
            float hardness = st.getDestroySpeed(sl, bp);
            boolean hasEntity = sl.getBlockEntity(bp) != null;
            if (!ThunderWeapon.canSmash(st.getBlock(), hardness, hasEntity)) {
                if (!st.getCollisionShape(sl, bp).isEmpty()
                        && bp.distToCenterSqr(pos) < 1.1) {
                    blocked = true;
                }
                continue;
            }
            if (blocksBroken >= ThunderWeapon.MAX_SMASH_PER_THROW) {
                blocked = true;
                continue;
            }
            if (blocksBroken % 3 == 0) {
                com.omni.power.Fx.burst(sl, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5), 5, 0.35, 0.12);
            }
            // Container contents drop (chest etc), block
            // itself drops nothing - no duplication.
            if (sl.getBlockEntity(bp)
                    instanceof net.minecraft.world.Container cont) {
                net.minecraft.world.Containers.dropContents(
                        sl, bp, cont);
            }
            // TITANFIST repair record (containers excluded
            // by the block-entity rule).
            GroundRepair.record(sl, bp, st);
            sl.removeBlock(bp, false);
            blocksBroken++;
        }
        return blocked;
    }

    private void catchWeapon(ServerPlayer owner) {
        ServerLevel sl = (ServerLevel) level();
        // Catch pose: right arm extends, grab snap, pull to
        // chest (owner reference) + small spark at hand.
        com.omni.network.ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor
                        .TRACKING_ENTITY_AND_SELF.with(() -> owner),
                new com.omni.network.CastAnimPacket(owner.getId(),
                        com.omni.power.CastType.CATCH, "Thunder Catch"));
        Fx.burst(sl, ParticleTypes.ELECTRIC_SPARK,
                owner.position().add(0, 1.3, 0), 4, 0.18, 0.06);
        Fx.burst(sl, Fx.dust(0x2EA6FF, 0.32f),
                owner.position().add(0, 1.3, 0), 2, 0.15, 0.04);
        sl.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 0.9f, 1.2f);
        if (ThunderWeapon.canReturn(owner, stack())) {
            // Claim token + delete entity BEFORE restoring
            // the stack: exactly one copy can ever come back.
            if (ThunderWeapon.claimReturn(owner, this)) {
                ItemStack back = stack().copy();
                discard();
                ThunderWeapon.tryReturn(owner, back);
            } else {
                discard(); // orphan copy: never restore twice
            }
        } else {
            setMode(FLOATING); // inventory full: orbit until space
        }
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) {
        return false;
    }
    @Override public boolean shouldBeSaved() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(MODE, tag.getInt("Mode"));
        if (tag.hasUUID("Owner")) ownerId = tag.getUUID("Owner");
        damage = tag.getFloat("Damage");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Mode", mode());
        if (ownerId != null) tag.putUUID("Owner", ownerId);
        tag.putFloat("Damage", damage);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
