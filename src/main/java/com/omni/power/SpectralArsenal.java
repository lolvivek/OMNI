package com.omni.power;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.entity.SpectralModelEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Spectral passive + orbiting weapons (v3.4.0, 8th power).
 *
 * SOUL SWORD passive: NOT permanent. It summons automatically
 * when you ENTER Battle mode, or a hostile comes near while
 * in Battle. Duration 20s -> 40s by tier, then it
 * dissipates into a violet diamond sigil and cools down
 * 30s -> 18s by tier. Only WHILE ACTIVE (and in Battle)
 * it auto-slashes the nearest hostile (2.5s cooldown) and
 * can deflect projectiles (chance by tier, 4s cooldown).
 * Leaving Battle / death / logout ends it early and starts
 * the cooldown (no toggle-refresh exploit). HUD + K screen
 * show the live timer/cooldown (synced via OmniData).
 *
 * Also owns the timed weapon models: orbiting chakrams,
 * gauntlet guard discs and the held crossbow. Everything is
 * server-authoritative, cleaned up on death/logout/dimension/
 * power change, and costs nothing while inactive.
 */
public final class SpectralArsenal {
    private SpectralArsenal() {}

    public static final int LILAC = 0xC9A7EB;
    public static final int VIOLET = 0x8B5CF6;
    public static final double SLASH_RANGE = 4.6;
    public static final long SLASH_COOLDOWN = 50;    // 2.5s
    public static final long DEFLECT_COOLDOWN = 80;  // 4s
    public static final int CHAKRAM_TICKS = 240;     // 12s orbit, shootable
    public static final int SPEAR_TICKS = 240;       // held spear 12s
    public static final int HANDS_TICKS = 280;       // spectral hands 14s
    // dev37 owner correction: Spectral Hands are BIG
    // floating constructs above both sides of the player,
    // not forearm attachments. Geo hand is ~2.0 blocks tall
    // incl. forearm wisp at scale 1, so 0.84 reads ~1.70
    // blocks; palm centres sit 1.08 blocks to each side,
    // 1.28 forward and 1.90 high (above the shoulders,
    // fingers over the head, wrist wisps clear of the arms,
    // whole hands visible in first person without covering
    // the crosshair). Index 0 is the owner's RIGHT side and
    // index 1 the LEFT (right vector = forward x up in
    // Minecraft yaw space); spawn size sign selects the
    // matching anatomical geo (positive right, negative
    // left) so thumbs stay medial in every view.
    public static final float HAND_SCALE = 0.84f;
    public static final double HAND_SIDE = 1.08;
    public static final double HAND_FORWARD = 1.28;
    public static final double HAND_HEIGHT = 1.90;
    public static final float SWORD_SCALE = 0.68f;
    public static final double SWORD_SIDE = -0.82;
    public static final float SPEAR_SCALE = 0.50f;
    public static final float CHAKRAM_SCALE = 0.82f;
    public static final double CHAKRAM_RADIUS = 1.28;
    public static final float GAUNTLET_SCALE = 0.62f;
    public static final float CROSSBOW_SCALE = 0.60f;
    public static final int HAND_PUNCH_TICKS = 9;    // slam clip 0.45s
    public static final int HAND_GRAB_TICKS = 10;    // grab clip 0.5s
    public static final int HAND_SUMMON_TICKS = 12;  // summon clip 0.6s
    public static final int HAND_RELEASE_TICKS = 8;  // release clip 0.4s
    // dev44 long-range throws (owner): carried entity /
    // block / chunk launch speeds, was 1.8 / 1.6 / 1.7.
    public static final double HAND_THROW_ENTITY = 2.7;
    public static final double HAND_THROW_BLOCK = 2.5;
    public static final double HAND_THROW_CHUNK = 2.6;
    public static final double SPEAR_RANGE = 56;
    public static final double CHAKRAM_RANGE = 56;

    /** Palm aim pitch (dev44): palms face exactly where
     *  the player looks, clamped off vertical. Pure. */
    public static float handAimPitch(float lookPitch) {
        return Math.max(-80f, Math.min(80f, lookPitch));
    }

    /** Eased follow step: move k of the remaining gap.
     *  k in (0,1) never overshoots. Pure, unit-tested. */
    public static double handEase(double cur, double target,
                                  double k) {
        return cur + (target - cur)
                * Math.max(0.0, Math.min(1.0, k));
    }

    /** Eased angle step across the +-180 wrap. Pure. */
    public static float handAngleEase(float cur, float target,
                                      float k) {
        float diff = (target - cur) % 360f;
        if (diff > 180f) diff -= 360f;
        if (diff < -180f) diff += 360f;
        return cur + diff * Math.max(0f, Math.min(1f, k));
    }

    /** Hand pose phase by move state. Priority: the acting
     *  fist/grab wins, then cupped hold, summon, idle. Pure. */
    public static int handPoseFor(boolean punching,
            boolean grabbing, boolean carrying,
            boolean summoning, boolean releasing) {
        if (punching) return SpectralModelEntity.POSE_SLAM;
        if (grabbing) return SpectralModelEntity.POSE_GRAB;
        if (carrying) return SpectralModelEntity.POSE_HOLD;
        if (releasing) return SpectralModelEntity.POSE_RELEASE;
        if (summoning) return SpectralModelEntity.POSE_SUMMON;
        return SpectralModelEntity.POSE_IDLE;
    }
    public static final int CROSSBOW_TICKS = 400;    // held crossbow 20s
    public static final int CROSSBOW_BOLTS = 5;      // shots per summon
    public static final int CROSSBOW_DRAW_TICKS = 20; // full charge 1s

    /** Charge 0..1 from draw time (pure, unit-tested). */
    public static float crossbowCharge(long drawTicks) {
        return Math.max(0.2f, Math.min(1f,
                drawTicks / (float) CROSSBOW_DRAW_TICKS));
    }
    public static float crossbowDamage(float charge, float scale) {
        return (4.0f + 7.0f * charge) * scale; // full draw 11 base (strong slot)
    }
    public static final int GUARD_TICKS = 70;        // 3.5s guard

    /** Deflect chance: 50% at M0 -> 80% at M100. Pure. */
    public static double deflectChance(int tier) {
        return 0.50 + Math.max(0, Math.min(100, tier)) * 0.003;
    }

    /** Soul sword slash damage before PvP scale. Pure. */
    public static float slashDamage(float scale) {
        return 5.0f * scale;
    }

    /** Soul Sword active duration: 20s M0 -> 40s M100. Pure. */
    public static int swordDurationTicks(int tier) {
        return (int) Math.round((20.0 + clampTier(tier) * 0.2) * 20);
    }

    /** Soul Sword cooldown after dissipate: 30s -> 18s. Pure. */
    public static int swordCooldownTicks(int tier) {
        return (int) Math.round((30.0 - clampTier(tier) * 0.12) * 20);
    }

    private static int clampTier(int tier) {
        return Math.max(0, Math.min(100, tier));
    }

    /** Chakram contact damage before PvP scale. Pure. */
    public static float chakramDamage(float scale) {
        return 6.0f * scale;
    }

    private static final class State {
        SpectralModelEntity sword;
        long swordUntil;
        long swordReadyAt;
        boolean readyInit;
        boolean wasBattle;
        boolean forceSummon;
        long slashReadyAt;
        long deflectReadyAt;
        long slashUntil;
        Vec3 slashTarget;
        final List<SpectralModelEntity> chakrams = new ArrayList<>();
        long chakramUntil;
        float chakramScale = 1f;
        final Map<UUID, Long> chakramHitAt = new HashMap<>();
        final List<SpectralModelEntity> gauntlets = new ArrayList<>();
        long guardUntil;
        SpectralModelEntity crossbow;
        long crossbowUntil;
        int crossbowAmmo;
        float crossbowScale = 1f;
        long drawStart = -1;
        long lastPunchTick = -1000; // dev58 punch floor
        // v3.5.0 held spear / spectral hands
        SpectralModelEntity spear;
        long spearUntil;
        float spearScale = 1f;
        final List<SpectralModelEntity> hands = new ArrayList<>();
        long handsUntil;
        float handsScale = 1f;
        int punchSide;
        long punchUntil;
        // dev12 hand phases + eased follow (server-side, so
        // every viewer sees the same smooth motion).
        long handsSummonUntil;
        long grabUntil;
        long releaseUntil;
        final Vec3[] handPos = new Vec3[2];
        final float[] handYaw = new float[2];
        final float[] handPitch = new float[2];
        LivingEntity carried;
        net.minecraft.world.entity.item.FallingBlockEntity carriedBlock;
        net.minecraft.world.level.block.state.BlockState carriedState;
        // Block CHUNK carry (3x3x3 cluster, types preserved):
        final List<net.minecraft.world.entity.item.FallingBlockEntity>
                chunkVisuals = new ArrayList<>();
        final List<net.minecraft.world.level.block.state.BlockState>
                chunkStates = new ArrayList<>();
        final List<net.minecraft.core.BlockPos> chunkOffsets =
                new ArrayList<>();
        int strength;
    }

    /** Punch tunnel half-size by Strength: 3x3, cap 5x5. Pure. */
    public static int punchHalf(int strength) {
        return strength >= 32 ? 2 : 1;
    }
    /** Chunk max blocks: 27 (3x3x3) + Strength, cap 40. Pure. */
    public static int chunkCap(int strength) {
        return Math.min(40, 27 + Math.max(0, strength) / 3);
    }
    public static boolean carryingChunk(State st) {
        return !st.chunkStates.isEmpty();
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private static State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), k -> new State());
    }

    public static void cleanup(ServerPlayer player) {
        State st = STATES.remove(player.getUUID());
        // Ending early (death/logout/dimension/power change)
        // still starts the cooldown - no bypass.
        OmniCapability.get(player).ifPresent(data -> {
            if (st != null && st.sword != null && !st.sword.isRemoved()
                    && player.level() instanceof ServerLevel level) {
                data.spectralSwordCooldownEnd = level.getGameTime()
                        + swordCooldownTicks(
                                OmniData.FULL_TIER);
            }
            data.spectralSwordSeconds = 0;
        });
        if (st == null) return;
        if (st.sword != null) st.sword.discard();
        st.chakrams.forEach(SpectralModelEntity::discard);
        st.gauntlets.forEach(SpectralModelEntity::discard);
        if (st.crossbow != null) st.crossbow.discard();
        if (st.spear != null) st.spear.discard();
        st.hands.forEach(SpectralModelEntity::discard);
        releaseCarried(player, st, false);
    }

    private static void releaseCarried(ServerPlayer player, State st,
                                       boolean throwIt) {
        Vec3 look = player.getLookAngle();
        if (st.carried != null && st.carried.isAlive()) {
            st.carried.setNoGravity(false);
            st.carried.fallDistance = 0;
            if (throwIt) {
                st.carried.setDeltaMovement(
                        look.x * HAND_THROW_ENTITY,
                        Math.max(0.55, look.y * HAND_THROW_ENTITY + 0.5),
                        look.z * HAND_THROW_ENTITY);
AbilityUtil.hurt(player, st.carried, 6f * st.handsScale);
            } else {
                st.carried.setDeltaMovement(0, -0.08, 0);
            }
            st.carried.hurtMarked = true;
        }
        st.carried = null;
        if (carryingChunk(st)) {
            if (throwIt) throwChunk(player, st);
            else putDownChunk(player, st);
        }
        if (st.carriedBlock != null && !st.carriedBlock.isRemoved()) {
            if (throwIt) {
                st.carriedBlock.setNoGravity(false);
                st.carriedBlock.dropItem = false;
                st.carriedBlock.setHurtsEntities(2.0f, 40);
                st.carriedBlock.setDeltaMovement(
                        look.x * HAND_THROW_BLOCK,
                        Math.max(0.5, look.y * HAND_THROW_BLOCK + 0.45),
                        look.z * HAND_THROW_BLOCK);
                st.carriedBlock.hurtMarked = true;
            } else {
                putDownBlock(player, st);
            }
        }
        st.carriedBlock = null;
        st.carriedState = null;
    }

    /** Throw the carried chunk: visuals become projectiles,
     *  impact = AoE damage + blocks scatter/destroy (no
     *  placement, no drops, no dupe). */
    private static void throwChunk(ServerPlayer player, State st) {
        if (!(player.level() instanceof ServerLevel level)) {
            clearChunk(st);
            return;
        }
        Vec3 look = player.getLookAngle();
        List<net.minecraft.world.entity.item.FallingBlockEntity>
                flying = new ArrayList<>(st.chunkVisuals);
        float scale = st.handsScale;
        clearChunk(st);
        for (var e : flying) {
            if (e.isRemoved()) continue;
            e.setNoGravity(false);
            e.dropItem = false;
            e.disableDrop();
            e.setHurtsEntities(2.0f, 40);
            e.setDeltaMovement(look.x * HAND_THROW_CHUNK,
                    Math.max(0.5, look.y * HAND_THROW_CHUNK + 0.45),
                    look.z * HAND_THROW_CHUNK);
            e.hurtMarked = true;
            e.time = 1;
        }
        // Impact watcher: first landing/removal = slam.
        boolean[] slammed = {false};
        Fx.repeat(level, 2, 60, step -> {
            if (slammed[0]) return;
            var alive = flying.stream()
                    .filter(e -> !e.isRemoved()).toList();
            boolean landed = alive.isEmpty()
                    || alive.stream().anyMatch(e -> e.onGround()
                            || e.getDeltaMovement().lengthSqr() < 0.002);
            if (!landed && step < 59) return;
            slammed[0] = true;
            Vec3 at = alive.isEmpty() ? player.position()
                    : alive.get(0).position();
            for (var e : flying) {
                if (!e.isRemoved()) {
                    Fx.burst(level, new net.minecraft.core.particles
                            .BlockParticleOption(
                            net.minecraft.core.particles.ParticleTypes.BLOCK,
                            e.getBlockState()), e.position(), 6,
                            0.5, 0.14);
                    e.discard();
                }
            }
            if (player.isAlive()) {
                for (LivingEntity e2 : AbilityUtil.nearby(
                        player, at, 3.6)) {
                    AbilityUtil.hurt(player, e2, 9f * scale);
                    Vec3 dir = e2.position().subtract(at);
                    if (dir.lengthSqr() > 0.01) {
                        dir = dir.normalize();
                        e2.push(dir.x * 0.8, 0.45, dir.z * 0.8);
                        e2.hurtMarked = true;
                    }
                }
            }
            // Thrown chunk dents soft/stone surface where it
            // lands (dev12, gated + repair-tracked).
            UltDestruction.crackSurface(level, at, 2.0, 16,
                    1.6f, 0, LILAC);
            Fx.burst(level, Fx.dust(LILAC, 1.8f), at.add(0, 0.6, 0),
                    26, 1.6, 0.16);
            Fx.shakeNearby(level, at, 14, 1.3f, 4f, 10);
            level.playSound(null, at.x, at.y, at.z,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS,
                    0.9f, 0.9f);
        });
    }

    /** Sneak put-down: place chunk blocks back where they fit
     *  (relative offsets at aim base), drop the rest as items. */
    private static void putDownChunk(ServerPlayer player, State st) {
        if (!(player.level() instanceof ServerLevel level)) {
            clearChunk(st);
            return;
        }
        Vec3 at = player.getEyePosition()
                .add(player.getLookAngle().scale(3.6)).add(0, -1, 0);
        net.minecraft.core.BlockPos base =
                net.minecraft.core.BlockPos.containing(at);
        int placed = 0, dropped = 0;
        for (int i = 0; i < st.chunkStates.size(); i++) {
            var pos = base.offset(st.chunkOffsets.get(i));
            var state = st.chunkStates.get(i);
            if (level.getBlockState(pos).canBeReplaced()) {
                level.setBlock(pos, state, 3);
                placed++;
            } else {
                player.drop(new net.minecraft.world.item.ItemStack(
                        state.getBlock()), false);
                dropped++;
            }
        }
        clearChunk(st);
        dust(level, at.add(0, 1, 0), 14);
        player.displayClientMessage(net.minecraft.network.chat
                .Component.literal("◆ Chunk placed: " + placed
                        + " blocks" + (dropped > 0
                                ? ", " + dropped + " dropped (blocked)"
                                : "")), true);
    }

    private static void clearChunk(State st) {
        st.chunkVisuals.forEach(e -> {
            if (!e.isRemoved()) e.discard();
        });
        st.chunkVisuals.clear();
        st.chunkStates.clear();
        st.chunkOffsets.clear();
    }

    private static boolean putDownBlock(ServerPlayer player, State st) {
        if (st.carriedState == null
                || !(player.level() instanceof ServerLevel level)) {
            if (st.carriedBlock != null) st.carriedBlock.discard();
            return false;
        }
        Vec3 at = player.getEyePosition()
                .add(player.getLookAngle().scale(3.0));
        net.minecraft.core.BlockPos base =
                net.minecraft.core.BlockPos.containing(at);
        for (int dy = 2; dy >= -3; dy--) {
            var pos = base.offset(0, dy, 0);
            if (level.getBlockState(pos).canBeReplaced()
                    && !level.getBlockState(pos.below()).canBeReplaced()) {
                level.setBlock(pos, st.carriedState, 3);
                if (st.carriedBlock != null) st.carriedBlock.discard();
                Fx.burst(level, Fx.dust(LILAC, 1.4f),
                        pos.getCenter(), 8, 0.6, 0.05);
                return true;
            }
        }
        // No spot: drop as item, never delete the block.
        player.drop(new net.minecraft.world.item.ItemStack(
                st.carriedState.getBlock()), false);
        if (st.carriedBlock != null) st.carriedBlock.discard();
        return true;
    }

    /** Slot 1: summon spear INTO HAND (throw/drop/timeout). */
    public static void summonSpear(ServerPlayer player, float scale) {
        if (!(player.level() instanceof ServerLevel level)) return;
        State st = state(player);
        if (st.spear != null) st.spear.discard();
        st.spearScale = scale;
        st.spearUntil = level.getGameTime() + SPEAR_TICKS;
        st.spear = SpectralModelEntity.spawn(level,
                SpectralModelEntity.SPEAR, player.getEyePosition(),
                SPEAR_SCALE, player.getYRot(), player.getXRot(), -1);
        sigil(level, player.position().add(0, 1.5, 0));
        dust(level, player.position().add(0, 1.3, 0), 14);
        level.playSound(null, player.blockPosition(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                0.9f, 1.5f);
        player.displayClientMessage(net.minecraft.network.chat
                .Component.literal("◆ Spectral Spear held - attack/right-click throw, drop key dismiss"),
                true);
    }

    /** Slot 3: summon two spectral hands (dev12 geo remake:
     *  articulated fingers, pose clips, eased follow). */
    public static void summonHands(ServerPlayer player, float scale) {
        if (!(player.level() instanceof ServerLevel level)) return;
        State st = state(player);
        // Strength = carry weight: hands punch/throw scale.
        float[] str = {1f};
        int[] strPts = {0};
        com.omni.capability.OmniCapability.get(player)
                .ifPresent(d -> {
                    str[0] = d.strengthMul();
                    strPts[0] = d.statStrength;
                });
        st.strength = strPts[0];
        st.handsScale = scale * str[0];
        long now = level.getGameTime();
        st.handsUntil = now + HANDS_TICKS;
        st.handsSummonUntil = now + HAND_SUMMON_TICKS;
        st.grabUntil = 0;
        st.releaseUntil = 0;
        Vec3 fwd = forward(player);
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        while (st.hands.size() < 2) {
            int i = st.hands.size();
            double side = i == 0 ? HAND_SIDE : -HAND_SIDE;
            // Spawn AT the idle anchor (no fly-in from feet);
            // eased follow state starts there too.
            Vec3 at = player.position().add(right.scale(side))
                    .add(fwd.scale(HAND_FORWARD)).add(0, HAND_HEIGHT, 0);
            // Negative size = left-hand geo in the model.
            SpectralModelEntity hand = SpectralModelEntity.spawn(
                    level, SpectralModelEntity.HAND, at,
                    i == 0 ? HAND_SCALE : -HAND_SCALE,
                    player.getYRot(), 0, -1);
            hand.setPose(SpectralModelEntity.POSE_SUMMON, true);
            st.hands.add(hand);
            st.handPos[i] = at;
            st.handYaw[i] = player.getYRot();
            st.handPitch[i] = 24f;
        }
        sigil(level, player.position().add(0, 1.6, 0));
        dust(level, player.position().add(0, 1.4, 0), 10);
        level.playSound(null, player.blockPosition(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                1.0f, 1.1f);
        player.displayClientMessage(net.minecraft.network.chat
                .Component.literal("◆ Spectral Hands - attack punch (breaks 3x3 blocks), hold right-click grab enemy/player or 3x3x3 block chunk, release throw, sneak+right-click put down"),
                true);
    }

    /** Lilac dust motes (small amounts, studio styling). */
    public static void dust(ServerLevel level, Vec3 at, int n) {
        Fx.burst(level, Fx.dust(LILAC, 1.5f), at, n, 0.85, 0.045);
        Fx.burst(level, Fx.dust(0xF5C542, 1.2f), at,
                Math.max(2, n / 4), 0.7, 0.035);
        Fx.burst(level, ParticleTypes.END_ROD, at,
                Math.max(2, n / 3), 0.8, 0.03);
    }

    /** Piercing slash line damage (spear / chakram Dismantle). */
    private static int slashLine(ServerPlayer player, Vec3 dir,
                                 double range, float dmg, double width) {
        if (!(player.level() instanceof ServerLevel level)) return 0;
        Vec3 eye = player.getEyePosition();
        int hits = 0;
        // Dev65 bug: nearby() caps radius at 12, so with
        // 56-block range the scan centred 28 ahead missed
        // everything close (villager in front took no
        // damage). Scan the whole segment AABB instead.
        net.minecraft.world.phys.AABB box = player
                .getBoundingBox().expandTowards(dir.scale(range))
                .inflate(width + 1.0);
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class, box,
                e -> e != player && e.isAlive()
                        && !e.isSpectator())) {
            Vec3 rel = e.getEyePosition().subtract(eye);
            double t = rel.dot(dir);
            if (t < 0.5 || t > range) continue;
            double halfW = e.getBbWidth() / 2.0;
            if (rel.subtract(dir.scale(t)).length()
                    > width + halfW) continue;
            AbilityUtil.hurt(player, e, dmg);
            e.push(dir.x * 0.4, 0.10, dir.z * 0.4);
            Fx.burst(level, Fx.dust(VIOLET, 1.3f),
                    e.position().add(0, 1.1, 0), 6, 0.45, 0.09);
            hits++;
        }
        // Thin bright slash line + lilac dust.
        Fx.line(level, Fx.dust(0xF2ECFF, 1.1f),
                eye.add(dir.scale(1.0)), eye.add(dir.scale(range)), 0.6);
        Fx.line(level, Fx.dust(VIOLET, 1.5f),
                eye.add(dir.scale(1.0)).add(0, -0.14, 0),
                eye.add(dir.scale(range * 0.92)).add(0, -0.14, 0), 0.5);
        return hits;
    }

    private static void throwSpear(ServerPlayer player, State st) {
        if (!(player.level() instanceof ServerLevel level)
                || st.spear == null) return;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        SpectralModelEntity flying = SpectralModelEntity.spawn(level,
                SpectralModelEntity.SPEAR, eye.add(look.scale(0.75)),
                0.58f, player.getYRot(), player.getXRot(), 34);
        flying.setDeltaMovement(look.scale(3.5 * AbilityUtil.speedProjectileMul(player)));
        slashLine(player, look, SPEAR_RANGE, 7.0f * st.spearScale, 1.35);
        dust(level, eye.add(look.scale(1.2)), 10);
        level.playSound(null, player.blockPosition(),
                SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.95f, 1.35f);
        st.spear.discard();
        st.spear = null;
        com.omni.network.ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor
                        .TRACKING_ENTITY_AND_SELF.with(() -> player),
                new com.omni.network.CastAnimPacket(player.getId(),
                        CastType.THROW, "Spectral Spear Throw"));
    }

    private static void shootChakram(ServerPlayer player, State st,
                                     double angleOffset) {
        if (!(player.level() instanceof ServerLevel level)
                || st.chakrams.isEmpty()) return;
        SpectralModelEntity c = st.chakrams.remove(0);
        Vec3 look = player.getLookAngle();
        double cos = Math.cos(angleOffset), sin = Math.sin(angleOffset);
        Vec3 dir = new Vec3(look.x * cos - look.z * sin, look.y,
                look.x * sin + look.z * cos).normalize();
        Vec3 launch = player.getEyePosition().add(dir.scale(0.8));
        c.setPos(launch.x, launch.y - 0.25, launch.z);
        c.setDeltaMovement(dir.scale(3.7 * AbilityUtil.speedProjectileMul(player)));
        c.setYRot(player.getYRot());
        // Dismantle-style instant slash along the flight line.
        slashLine(player, dir, CHAKRAM_RANGE, chakramDamage(st.chakramScale) * 1.15f,
                1.15);
        dust(level, player.getEyePosition().add(dir), 8);
        level.playSound(null, player.blockPosition(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                1.0f, 1.9f);
        com.omni.network.ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor
                        .TRACKING_ENTITY_AND_SELF.with(() -> player),
                new com.omni.network.CastAnimPacket(player.getId(),
                        CastType.THROW, "Chakram Throw"));
        // Chakram returns: curve back to hand, catch pose,
        // then dusts away (damage was once, on the slash).
        Fx.schedule(level, 17, () -> {
            if (c.isRemoved() || !player.isAlive()) return;
            Vec3 toHand = player.getEyePosition()
                    .add(0, -0.3, 0).subtract(c.position());
            c.setDeltaMovement(toHand.normalize().scale(3.0));
        });
        Fx.schedule(level, 34, () -> {
            if (c.isRemoved()) return;
            dust(level, c.position(), 6);
            c.discard();
            if (player.isAlive()) {
                com.omni.network.ModNetwork.CHANNEL.send(
                        net.minecraftforge.network.PacketDistributor
                                .TRACKING_ENTITY_AND_SELF.with(() -> player),
                        new com.omni.network.CastAnimPacket(player.getId(),
                                CastType.CATCH, "Chakram Catch"));
            }
        });
        if (st.chakrams.isEmpty()) st.chakramUntil = 0;
    }

    private static void punchHands(ServerPlayer player, State st) {
        if (!(player.level() instanceof ServerLevel level)
                || st.hands.isEmpty()) return;
        st.punchSide = 1 - st.punchSide;
        st.punchUntil = level.getGameTime() + HAND_PUNCH_TICKS;
        if (st.punchSide < st.hands.size()) {
            st.hands.get(st.punchSide).setPose(
                    SpectralModelEntity.POSE_SLAM, true);
        }
        // Fist breaks blocks: 3x3 tunnel face (5x5 at high
        // Strength), everything except bedrock/unbreakable,
        // container contents drop, debris. Stamina per punch
        // only if blocks actually broke.
        int half = punchHalf(st.strength);
        Vec3 eye = player.getEyePosition();
        var hit = level.clip(new net.minecraft.world.level.ClipContext(
                eye, eye.add(player.getLookAngle().scale(5.0)),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                player));
        if (hit.getType()
                == net.minecraft.world.phys.HitResult.Type.BLOCK
                // dev12 gate: owner full destruction (config +
                // spawn protection; mobGriefing exception like
                // Thunder Weapon - docs/DESTRUCTION.md).
                && UltDestruction.fullDestructionAllowed(level,
                        hit.getBlockPos().getCenter())) {
            float cost = half == 2 ? 10f : 6f;
            boolean[] paid = {false};
            OmniCapability.get(player).ifPresent(d -> {
                if (d.stamina >= cost) {
                    d.stamina -= cost;
                    paid[0] = true;
                }
            });
            if (!paid[0]) {
                player.displayClientMessage(net.minecraft.network.chat
                        .Component.literal("◆ Punch needs " + (int) cost
                                + " stamina to break blocks"), true);
            } else {
                var centrePos = hit.getBlockPos();
                var face = hit.getDirection();
                int broken = 0;
                for (int a = -half; a <= half; a++) {
                    for (int b = -half; b <= half; b++) {
                        var pos = switch (face.getAxis()) {
                            case X -> centrePos.offset(0, a, b);
                            case Y -> centrePos.offset(a, 0, b);
                            case Z -> centrePos.offset(a, b, 0);
                        };
                        var state = level.getBlockState(pos);
                        if (state.isAir()
                                || !UltDestruction.allowedAt(level, pos)
                                || state.getDestroySpeed(level, pos) < 0
                                || state.is(net.minecraft.world.level
                                        .block.Blocks.BEDROCK)
                                || state.is(net.minecraft.world.level
                                        .block.Blocks.BARRIER)) {
                            continue;
                        }
                        var be = level.getBlockEntity(pos);
                        if (be instanceof net.minecraft.world
                                .Container container) {
                            net.minecraft.world.Containers.dropContents(
                                    level, pos, container);
                        }
                        com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), 8, 0.4, 0.16);
                        // TITANFIST repair record (containers
                        // excluded by the block-entity rule).
                        GroundRepair.record(level, pos, state);
                        level.removeBlock(pos, false);
                        broken++;
                    }
                }
                if (broken == 0) {
                    OmniCapability.get(player).ifPresent(d ->
                            d.stamina = Math.min(d.maxStamina(),
                                    d.stamina + cost));
                } else {
                    Fx.shakeNearby(level, centrePos.getCenter(), 10,
                            0.9f, 3f, 8);
                }
            }
        }
        Vec3 centre = player.getEyePosition()
                .add(player.getLookAngle().scale(3.4));
        for (LivingEntity e : AbilityUtil.nearby(player, centre, 3.4)) {
            AbilityUtil.hurt(player, e, 7.5f * st.handsScale);
            Vec3 dir = e.position().subtract(player.position()).normalize();
            double kb = e.getMaxHealth() >= 150f ? 0.35 : 0.95; // boss partial CC
            e.push(dir.x * kb, 0.38 * kb, dir.z * kb);
            e.hurtMarked = true;
            Fx.burst(level, Fx.dust(LILAC, 1.6f),
                    e.position().add(0, 1.1, 0), 6, 0.55, 0.11);
        }
        dust(level, centre, 8);
        Fx.expandingRing(level, Fx.dust(VIOLET, 1.6f),
                centre.add(0, -0.6, 0), 0.5, 3.2, 8, 1);
        level.playSound(null, player.blockPosition(),
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.65f, 1.55f);
        player.swing(st.punchSide == 0
                ? net.minecraft.world.InteractionHand.MAIN_HAND
                : net.minecraft.world.InteractionHand.OFF_HAND, true);
    }

    private static void grabWithHands(ServerPlayer player, State st) {
        if (!(player.level() instanceof ServerLevel level)
                || st.hands.isEmpty()
                || st.carried != null || st.carriedBlock != null
                || carryingChunk(st)) return;
        // Reach-and-clench clip plays on the attempt; success
        // blends into the cupped hold, a miss back to idle.
        st.grabUntil = level.getGameTime() + HAND_GRAB_TICKS;
        st.hands.forEach(h -> h.setPose(
                SpectralModelEntity.POSE_GRAB, true));
        LivingEntity target = AbilityUtil.targetEntity(player, 22);
        if (target != null && target.isAlive()
                && target.getBbWidth() <= 2.2f
                && target.getMaxHealth() <= 150f) {
            st.carried = target;
            target.setNoGravity(true);
            dust(level, target.position().add(0, 1.2, 0), 8);
            player.displayClientMessage(net.minecraft.network.chat
                    .Component.literal("◆ Grabbed - release right-click to throw, sneak+right-click to put down"),
                    true);
            return;
        }
        var pos = AbilityUtil.targetBlock(player, 20);
        var centreState = level.getBlockState(pos);
        if (centreState.isAir()
                || centreState.getDestroySpeed(level, pos) < 0
                || !UltDestruction.fullDestructionAllowed(level,
                        pos.getCenter())) return;
        // Grab a 3x3x3 CHUNK (Strength raises block cap):
        // blocks removed (no dupe), floating visual chunk
        // preserving each block type. Block-entity blocks
        // (chests etc.) are left behind - contents safe.
        List<net.minecraft.core.BlockPos> spots = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++)
            for (int dy = -1; dy <= 1; dy++)
                for (int dz = -1; dz <= 1; dz++) {
                    spots.add(pos.offset(dx, dy, dz));
                }
        spots.sort(java.util.Comparator.comparingDouble(
                p -> p.distSqr(pos)));
        int cap = chunkCap(st.strength);
        for (var p : spots) {
            if (st.chunkStates.size() >= cap) break;
            var state = level.getBlockState(p);
            if (state.isAir()
                    || !UltDestruction.allowedAt(level, p)
                    || state.getDestroySpeed(level, p) < 0
                    || state.is(net.minecraft.world.level.block
                            .Blocks.BEDROCK)
                    || level.getBlockEntity(p) != null) continue;
            st.chunkStates.add(state);
            st.chunkOffsets.add(p.subtract(pos));
            // NOT recorded for TITANFIST ground repair: the
            // chunk is carried and can be placed back -
            // recording it too could duplicate it.
            level.removeBlock(p, false);
            var visual = net.minecraft.world.entity.item
                    .FallingBlockEntity.fall(level, p, state);
            visual.setNoGravity(true);
            visual.dropItem = false;
            visual.disableDrop();
            visual.setDeltaMovement(Vec3.ZERO);
            visual.time = 1;
            st.chunkVisuals.add(visual);
        }
        if (!st.chunkStates.isEmpty()) {
            dust(level, pos.getCenter(), 10);
            Fx.burst(level, Fx.dust(LILAC, 1.6f), pos.getCenter(),
                    8, 1.2, 0.1);
            level.playSound(null, pos, SoundEvents.STONE_BREAK,
                    SoundSource.PLAYERS, 1.0f, 0.8f);
            player.displayClientMessage(net.minecraft.network.chat
                    .Component.literal("◆ Carrying chunk ("
                            + st.chunkStates.size()
                            + " blocks) - release to throw, sneak+right-click to place back"),
                    true);
        }
    }

    /** Open-palm flick after a throw/put-down. */
    private static void markHandRelease(ServerPlayer player,
                                        State st) {
        if (!(player.level() instanceof ServerLevel level)) return;
        st.releaseUntil = level.getGameTime()
                + HAND_RELEASE_TICKS;
        st.hands.forEach(h -> h.setPose(
                SpectralModelEntity.POSE_RELEASE, true));
    }

    /** dev58: spear/hands/chakrams/crossbow out - vanilla
     *  attack/use must not double with the packet input. */
    public static boolean hasActiveWeapon(ServerPlayer player) {
        State st = STATES.get(player.getUUID());
        return st != null && (st.spear != null
                || !st.hands.isEmpty()
                || !st.chakrams.isEmpty()
                || st.crossbow != null);
    }

    /** Client input actions (SpectralInputPacket). */
    public static void input(ServerPlayer player, int action) {
        State st = STATES.get(player.getUUID());
        if (st == null) return;
        OmniData data = OmniCapability.get(player).orElse(null);
        if (data == null || !"spectral".equals(data.powerId)
                || !data.battleMode) return;
        switch (action) {
            case 0 -> { // attack
                if (st.spear != null) throwSpear(player, st);
                else if (!st.hands.isEmpty()) {
                    // dev58: packet spam = free DPS/tunnel.
                    long nowP = player.level().getGameTime();
                    if (nowP - st.lastPunchTick >= 7) {
                        st.lastPunchTick = nowP;
                        punchHands(player, st);
                    }
                }
            }
            case 1 -> { // use press
                if (st.spear != null) throwSpear(player, st);
                else if (st.crossbow != null) {
                    if (player.level() instanceof ServerLevel level
                            && st.drawStart < 0) {
                        st.drawStart = level.getGameTime();
                        level.playSound(null, player.blockPosition(),
                                SoundEvents.CROSSBOW_LOADING_START,
                                SoundSource.PLAYERS, 0.8f, 1.2f);
                    }
                }
                else if (!st.chakrams.isEmpty()) {
                    if (player.isShiftKeyDown()) {
                        shootChakram(player, st, -0.07);
                        shootChakram(player, st, 0.07);
                    } else {
                        shootChakram(player, st, 0);
                    }
                } else if (!st.hands.isEmpty()) {
                    if (player.isShiftKeyDown()
                            && (st.carried != null
                                    || st.carriedBlock != null
                                    || carryingChunk(st))) {
                        releaseCarried(player, st, false);
                        markHandRelease(player, st);
                    } else {
                        grabWithHands(player, st);
                    }
                }
            }
            case 2 -> { // use release: shoot / throw carried
                if (st.crossbow != null && st.drawStart >= 0) {
                    shootCrossbow(player, st);
                } else if (!st.hands.isEmpty()
                        && (st.carried != null || st.carriedBlock != null
                                || carryingChunk(st))
                        && !player.isShiftKeyDown()) {
                    releaseCarried(player, st, true);
                    markHandRelease(player, st);
                    if (player.level() instanceof ServerLevel level) {
                        dust(level, player.position().add(0, 1.5, 0), 6);
                    }
                }
            }
            case 3 -> { // drop: dismiss held spear / crossbow
                if (st.crossbow != null && st.spear == null) {
                    if (player.level() instanceof ServerLevel level) {
                        sigil(level, st.crossbow.position().add(0, 0.4, 0));
                    }
                    st.crossbow.discard();
                    st.crossbow = null;
                    st.drawStart = -1;
                } else if (st.spear != null) {
                    if (player.level() instanceof ServerLevel level) {
                        sigil(level, st.spear.position().add(0, 0.6, 0));
                    }
                    st.spear.discard();
                    st.spear = null;
                }
            }
            default -> { }
        }
    }

    /** Start/refresh the two orbiting chakrams (slot 2). */
    public static void startChakrams(ServerPlayer player, float scale) {
        if (!(player.level() instanceof ServerLevel level)) return;
        State st = state(player);
        st.chakramScale = scale;
        st.chakramUntil = level.getGameTime() + CHAKRAM_TICKS;
        st.chakramHitAt.clear();
        while (st.chakrams.size() < 2) {
            st.chakrams.add(SpectralModelEntity.spawn(level,
                    SpectralModelEntity.CHAKRAM, player.position(),
                    CHAKRAM_SCALE, player.getYRot(), 0, -1));
        }
    }

    /** Gauntlet guard discs beside both fists (slot 4). */
    public static void startGuard(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        State st = state(player);
        st.guardUntil = level.getGameTime() + GUARD_TICKS;
        while (st.gauntlets.size() < 2) {
            st.gauntlets.add(SpectralModelEntity.spawn(level,
                    SpectralModelEntity.GAUNTLET, player.position(),
                    GAUNTLET_SCALE, player.getYRot(), 0, -1));
        }
    }

    /** Held spectral crossbow while the bolt burst fires. */
    public static void showCrossbow(ServerPlayer player, int ticks) {
        if (!(player.level() instanceof ServerLevel level)) return;
        State st = state(player);
        st.crossbowUntil = level.getGameTime() + ticks;
        if (st.crossbow == null || st.crossbow.isRemoved()) {
            st.crossbow = SpectralModelEntity.spawn(level,
                    SpectralModelEntity.CROSSBOW, player.getEyePosition(),
                    CROSSBOW_SCALE, player.getYRot(), player.getXRot(), -1);
        }
    }

    /** Slot 4 (v3.5.0): crossbow INTO HAND. Hold right-click
     *  draw, release shoot; charge scales speed/damage/pierce.
     *  5 bolts or 20s, then it disappears. Drop dismisses. */
    public static void summonCrossbow(ServerPlayer player, float scale) {
        if (!(player.level() instanceof ServerLevel level)) return;
        State st = state(player);
        if (st.crossbow != null) st.crossbow.discard();
        st.crossbowScale = scale;
        st.crossbowAmmo = CROSSBOW_BOLTS;
        st.drawStart = -1;
        st.crossbowUntil = level.getGameTime() + CROSSBOW_TICKS;
        st.crossbow = SpectralModelEntity.spawn(level,
                SpectralModelEntity.CROSSBOW, player.getEyePosition(),
                CROSSBOW_SCALE, player.getYRot(), player.getXRot(), -1);
        sigil(level, player.position().add(0, 1.5, 0));
        dust(level, player.position().add(0, 1.3, 0), 14);
        level.playSound(null, player.blockPosition(),
                SoundEvents.CROSSBOW_LOADING_END, SoundSource.PLAYERS,
                0.9f, 1.3f);
        player.displayClientMessage(net.minecraft.network.chat
                .Component.literal("◆ Spectral Crossbow held (" + CROSSBOW_BOLTS
                        + " bolts) - hold right-click draw, release shoot, drop dismiss"),
                true);
    }

    private static void shootCrossbow(ServerPlayer player, State st) {
        if (!(player.level() instanceof ServerLevel level)
                || st.crossbow == null || st.drawStart < 0) return;
        long drawn = level.getGameTime() - st.drawStart;
        st.drawStart = -1;
        float charge = crossbowCharge(drawn);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        SpectralModelEntity bolt = SpectralModelEntity.spawn(level,
                SpectralModelEntity.BOLT, eye.add(look.scale(0.95)),
                0.75f + charge * 0.35f, player.getYRot(), player.getXRot(),
                400);
        bolt.setDeltaMovement(look.scale((2.7 + 2.3 * charge) * AbilityUtil.speedProjectileMul(player)));
        // Real projectile: tip aligned to velocity, damage
        // once on hit, full charge pierces 1 extra, then the
        // bolt sticks in block/mob 5.5s and dusts away.
        bolt.armBolt(player.getUUID(),
                crossbowDamage(charge, st.crossbowScale),
                charge > 0.95f ? 1 : 0);
        dust(level, eye.add(look.scale(1.2)), charge > 0.95f ? 14 : 8);
        level.playSound(null, player.blockPosition(),
                SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS,
                0.9f, 1.15f + charge * 0.55f);
        if (charge > 0.95f) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                    0.7f, 1.8f);
        }
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        com.omni.network.ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor
                        .TRACKING_ENTITY_AND_SELF.with(() -> player),
                new com.omni.network.CastAnimPacket(player.getId(),
                        CastType.POINT, "Spectral Crossbow"));
        st.crossbowAmmo--;
        if (st.crossbowAmmo <= 0) {
            sigil(level, st.crossbow.position().add(0, 0.4, 0));
            st.crossbow.discard();
            st.crossbow = null;
            player.displayClientMessage(net.minecraft.network.chat
                    .Component.literal("◆ Spectral Crossbow spent"), true);
        } else {
            player.displayClientMessage(net.minecraft.network.chat
                    .Component.literal("◆ Bolts left: " + st.crossbowAmmo),
                    true);
        }
    }

    /**
     * Toggle Soul Sword (Y key): OFF dismisses + pauses
     * auto-summon (cooldown still runs from dismiss, no
     * reset exploit); ON re-enables and summons immediately
     * if in Battle and cooldown ready. Preference persisted
     * in OmniData. Other powers: does nothing.
     */
    public static void toggleSword(ServerPlayer player) {
        OmniData data = OmniCapability.get(player).orElse(null);
        if (data == null || !"spectral".equals(data.powerId)) return;
        data.soulSwordEnabled = !data.soulSwordEnabled;
        State st = state(player);
        if (!data.soulSwordEnabled) {
            st.forceSummon = false;
            if (st.sword != null && !st.sword.isRemoved()
                    && player.level() instanceof ServerLevel level) {
                endSword(player, level, st, data, level.getGameTime(),
                        OmniData.FULL_TIER);
            }
            player.displayClientMessage(net.minecraft.network.chat
                    .Component.literal("◆ Soul Sword OFF (auto-summon paused)"),
                    true);
        } else {
            st.forceSummon = true;
            player.displayClientMessage(net.minecraft.network.chat
                    .Component.literal("◆ Soul Sword ON"
                            + (data.battleMode ? "" : " (summons in Battle)")),
                    true);
        }
        com.omni.event.OmniLogic.sync(player);
    }

    /** Per-tick driver, called from ModEvents.playerTick. */
    public static void tick(ServerPlayer player) {
        OmniData data = OmniCapability.get(player).orElse(null);
        if (data == null || !"spectral".equals(data.powerId)
                || !player.isAlive()
                || !(player.level() instanceof ServerLevel level)) {
            if (STATES.containsKey(player.getUUID())) cleanup(player);
            return;
        }
        State st = state(player);
        long now = level.getGameTime();
        int tier = OmniData.FULL_TIER;
        float scale = data.powerScale() * OmniData.abilityDamageScale();
        Vec3 fwd = forward(player);
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);

        // --- Soul sword: timed summon, not permanent ---
        if (!st.readyInit) {
            st.swordReadyAt = data.spectralSwordCooldownEnd;
            st.readyInit = true;
        }
        boolean enteredBattle = data.battleMode && !st.wasBattle;
        st.wasBattle = data.battleMode;
        boolean swordActive = st.sword != null && !st.sword.isRemoved()
                && st.sword.level() == level && now < st.swordUntil;
        if (swordActive && !data.battleMode) {
            endSword(player, level, st, data, now, tier);
            swordActive = false;
        } else if (st.sword != null && !swordActive) {
            // Duration ran out: dissipate into a diamond sigil.
            if (!st.sword.isRemoved()) {
                endSword(player, level, st, data, now, tier);
            } else {
                st.sword = null;
            }
        }
        if (!swordActive && data.battleMode && data.soulSwordEnabled
                && now >= st.swordReadyAt
                && (enteredBattle || hostileNearby(player, 12)
                        || st.forceSummon)) {
            st.forceSummon = false;
            st.sword = SpectralModelEntity.spawn(level,
                    SpectralModelEntity.SWORD, player.position(),
                    SWORD_SCALE, player.getYRot(), 0, -1);
            st.swordUntil = now + swordDurationTicks(tier);
            swordActive = true;
            Vec3 at = player.position().add(right.scale(SWORD_SIDE))
                    .add(fwd.scale(-0.42)).add(0, 1.35, 0);
            sigil(level, at);
            level.playSound(null, player.blockPosition(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                    0.9f, 1.4f);
            player.displayClientMessage(net.minecraft.network.chat
                    .Component.literal("\u25c6 Soul Sword summoned ("
                            + swordDurationTicks(tier) / 20 + "s)"),
                    true);
        }
        if (swordActive) {
            Vec3 home = player.position().add(right.scale(SWORD_SIDE))
                    .add(fwd.scale(-0.42)).add(0, 0.92, 0);
            Vec3 swordPos = home;
            float swordPitch = -14f;
            if (now < st.slashUntil && st.slashTarget != null) {
                double f = 1.0 - (st.slashUntil - now) / 6.0;
                double reach = Math.sin(Math.min(1.0, f) * Math.PI);
                swordPos = home.lerp(st.slashTarget, reach * 0.82);
                swordPitch = -55f * (float) reach;
            }
            st.sword.setPos(swordPos.x, swordPos.y, swordPos.z);
            st.sword.setYRot(player.getYRot());
            st.sword.setXRot(swordPitch);
            if (player.tickCount % 14 == 0) { // sparse sparkles
                Fx.burst(level, Fx.dust(LILAC, 1.1f),
                        swordPos.add(0, 1.1, 0), 2, 0.35, 0.03);
            }
            if (data.battleMode) {
                autoSlash(player, level, st, now, scale);
                deflect(player, level, st, now, tier);
            }
        }
        // Sync HUD/K timer once per second it changes.
        int secs = swordActive
                ? (int) Math.ceil((st.swordUntil - now) / 20.0) : 0;
        int cdSecs = !swordActive && st.swordReadyAt > now
                ? (int) Math.ceil((st.swordReadyAt - now) / 20.0) : 0;
        if (secs != data.spectralSwordSeconds
                || cdSecs != data.spectralSwordCooldownSeconds) {
            data.spectralSwordSeconds = secs;
            data.spectralSwordCooldownSeconds = cdSecs;
            com.omni.event.OmniLogic.sync(player);
        }

        // --- Orbiting chakrams ---
        if (now < st.chakramUntil && !st.chakrams.isEmpty()) {
            double base = now * 0.34;
            for (int i = 0; i < st.chakrams.size(); i++) {
                double a = base + i * Math.PI;
                Vec3 pos = player.position().add(
                        Math.cos(a) * CHAKRAM_RADIUS, 1.18,
                        Math.sin(a) * CHAKRAM_RADIUS);
                SpectralModelEntity c = st.chakrams.get(i);
                c.setPos(pos.x, pos.y, pos.z);
                c.setYRot(player.getYRot());
                if (player.tickCount % 12 == 0) {
                    Fx.burst(level, Fx.dust(LILAC, 1.2f), pos, 2, 0.3, 0.03);
                }
                for (LivingEntity e : AbilityUtil.nearby(player, pos, 1.15)) {
                    if (!isHostile(player, e)) continue;
                    long last = st.chakramHitAt.getOrDefault(
                            e.getUUID(), 0L);
                    if (now - last < 15) continue;
                    st.chakramHitAt.put(e.getUUID(), now);
                    AbilityUtil.hurt(player, e,
                            chakramDamage(st.chakramScale));
                    e.push(Math.cos(a) * 0.35, 0.12, Math.sin(a) * 0.35);
                    Fx.burst(level, Fx.dust(VIOLET, 1.2f),
                            e.position().add(0, 1, 0), 5, 0.4, 0.08);
                }
            }
        } else if (!st.chakrams.isEmpty()) {
            st.chakrams.forEach(SpectralModelEntity::discard);
            st.chakrams.clear();
        }

        // --- Gauntlet discs beside the fists ---
        if (now < st.guardUntil && !st.gauntlets.isEmpty()) {
            for (int i = 0; i < st.gauntlets.size(); i++) {
                double side = i == 0 ? 0.52 : -0.52;
                Vec3 pos = player.position().add(right.scale(side))
                        .add(fwd.scale(0.48)).add(0, 1.18, 0);
                SpectralModelEntity g = st.gauntlets.get(i);
                g.setPos(pos.x, pos.y, pos.z);
                g.setYRot(player.getYRot());
            }
        } else if (!st.gauntlets.isEmpty()) {
            st.gauntlets.forEach(SpectralModelEntity::discard);
            st.gauntlets.clear();
        }

        // --- Held spear follows the main hand (v3.5.0) ---
        if (st.spear != null) {
            if (now < st.spearUntil && !st.spear.isRemoved()) {
                Vec3 pos = player.getEyePosition()
                        .add(right.scale(0.44))
                        .add(player.getLookAngle().scale(0.52))
                        .add(0, -0.58, 0);
                st.spear.setPos(pos.x, pos.y, pos.z);
                st.spear.setYRot(player.getYRot());
                st.spear.setXRot(player.getXRot() - 8f);
            } else {
                sigil(level, st.spear.position().add(0, 0.6, 0));
                st.spear.discard();
                st.spear = null;
            }
        }

        // --- Spectral hands + carried thing (v3.5.0;
        // dev12: pose phases + eased follow, no snapping) ---
        if (!st.hands.isEmpty()) {
            if (now >= st.handsUntil) {
                releaseCarried(player, st, false);
                dust(level, player.position().add(0, 1.4, 0), 6);
                st.hands.forEach(SpectralModelEntity::discard);
                st.hands.clear();
            } else {
                boolean carrying = st.carried != null
                        || st.carriedBlock != null
                        || carryingChunk(st);
                // Velocity lead so hands do not trail behind
                // a sprinting/flying owner.
                Vec3 lead = player.getDeltaMovement()
                        .multiply(1.7, 0.4, 1.7);
                for (int i = 0; i < st.hands.size(); i++) {
                    boolean punching = now < st.punchUntil
                            && st.punchSide == i;
                    double side = i == 0 ? HAND_SIDE : -HAND_SIDE;
                    // Punch thrust eases in/out over the clip;
                    // the fist also crosses toward centre.
                    double punch = punching
                            ? Math.sin((st.punchUntil - now)
                                    / (double) HAND_PUNCH_TICKS
                                    * Math.PI) : 0;
                    double sideDist = carrying ? side * 0.76
                            : side * (1.0 - punch * 0.42);
                    double fwdDist = carrying ? 2.38
                            : HAND_FORWARD + punch * 1.82;
                    double bob = Math.sin(now * 0.14 + i * 2.1)
                            * 0.045;
                    Vec3 anchor = player.position().add(lead)
                            .add(right.scale(sideDist))
                            .add(fwd.scale(fwdDist))
                            .add(0, (carrying ? 1.30 : HAND_HEIGHT)
                                    + bob, 0);
                    // Eased follow: calm lag at idle/hold,
                    // near-rigid on the punching fist. Snap
                    // only on teleport-scale gaps.
                    double k = punching ? 0.74
                            : carrying ? 0.32 : 0.36;
                    Vec3 cur = st.handPos[i];
                    Vec3 pos = cur == null
                            || cur.distanceToSqr(anchor) > 10.2
                            ? anchor
                            : new Vec3(
                                    handEase(cur.x, anchor.x, k),
                                    handEase(cur.y, anchor.y, k),
                                    handEase(cur.z, anchor.z, k));
                    st.handPos[i] = pos;
                    // Palm direction per phase: fist forward,
                    // palms cupping inward while carrying,
                    // slight inward turn at idle. Yaw/pitch
                    // ease so look flicks do not whip hands.
                    // dev44 owner: palms face where the
                    // player is looking - exact look yaw in
                    // every phase (no inward idle turn; the
                    // cupped hold position still reads).
                    float targetYaw = player.getYRot();
                    // Idle/grab pitch stays shallow so the
                    // big floating hands read fingers-up with
                    // thumbs medial from back/front/first
                    // person; punch still drives fingers
                    // forward into the strike.
                    float targetPitch = handAimPitch(
                            player.getXRot());
                    float ky = punching ? 0.72f : 0.38f;
                    st.handYaw[i] = handAngleEase(
                            st.handYaw[i], targetYaw, ky);
                    st.handPitch[i] = (float) handEase(
                            st.handPitch[i], targetPitch, ky);
                    SpectralModelEntity h = st.hands.get(i);
                    h.setPos(pos.x, pos.y, pos.z);
                    h.setYRot(st.handYaw[i]);
                    h.setXRot(st.handPitch[i]);
                    h.setPose(handPoseFor(punching,
                            now < st.grabUntil, carrying,
                            now < st.handsSummonUntil,
                            now < st.releaseUntil), false);
                }
                // Ambient motes capped: 2 per hand, staggered.
                if (player.tickCount % 24 == 0
                        || player.tickCount % 24 == 12) {
                    int i = player.tickCount % 24 == 0 ? 0 : 1;
                    if (i < st.hands.size()) {
                        Fx.burst(level, Fx.dust(LILAC, 1.15f),
                                st.hands.get(i).position()
                                        .add(0, 0.35, 0),
                                2, 0.34, 0.025);
                    }
                }
                Vec3 carryAt = player.getEyePosition()
                        .add(player.getLookAngle().scale(3.6))
                        .add(0, -0.7, 0);
                if (st.carried != null) {
                    if (!st.carried.isAlive()
                            || st.carried.level() != level) {
                        st.carried = null;
                    } else {
                        Vec3 to = carryAt.subtract(st.carried.position());
                        st.carried.setDeltaMovement(
                                st.carried.getDeltaMovement().scale(0.35)
                                        .add(to.scale(0.36)));
                        st.carried.hurtMarked = true;
                        st.carried.fallDistance = 0;
                    }
                }
                if (st.carriedBlock != null
                        && !st.carriedBlock.isRemoved()) {
                    st.carriedBlock.setPos(carryAt.x, carryAt.y, carryAt.z);
                    st.carriedBlock.setDeltaMovement(Vec3.ZERO);
                    st.carriedBlock.time = 1; // never auto-place
                }
                // Floating chunk follows carry point, offsets kept.
                for (int i = 0; i < st.chunkVisuals.size(); i++) {
                    var visual = st.chunkVisuals.get(i);
                    if (visual.isRemoved()) continue;
                    var off = st.chunkOffsets.get(i);
                    visual.setPos(carryAt.x + off.getX(),
                            carryAt.y + off.getY(),
                            carryAt.z + off.getZ());
                    visual.setDeltaMovement(Vec3.ZERO);
                    visual.time = 1;
                }
            }
        }

        // --- Held crossbow follows aim; draw pulls it back ---
        if (st.crossbow != null) {
            if (now < st.crossbowUntil && !st.crossbow.isRemoved()) {
                float charge = st.drawStart >= 0
                        ? crossbowCharge(now - st.drawStart) : 0f;
                double fwdDist = 0.78 - charge * 0.24;
                Vec3 pos = player.getEyePosition()
                        .add(right.scale(0.30))
                        .add(player.getLookAngle().scale(fwdDist))
                        .add(0, -0.38 + charge * 0.10, 0);
                if (charge >= 1f && player.tickCount % 4 == 0) {
                    Fx.burst(level, Fx.dust(0xF5C542, 1.2f),
                            pos.add(0, 0.25, 0), 2, 0.3, 0.03);
                    Fx.burst(level, Fx.dust(LILAC, 1.3f),
                            pos.add(0, 0.25, 0), 2, 0.3, 0.03);
                }
                st.crossbow.setPos(pos.x, pos.y, pos.z);
                st.crossbow.setYRot(player.getYRot());
                st.crossbow.setXRot(player.getXRot() - charge * 4f);
            } else {
                sigil(level, st.crossbow.position().add(0, 0.4, 0));
                st.crossbow.discard();
                st.crossbow = null;
                st.drawStart = -1;
            }
        }
    }

    private static void autoSlash(ServerPlayer player, ServerLevel level,
                                  State st, long now, float scale) {
        if (now < st.slashReadyAt) return;
        LivingEntity best = null;
        double bestDist = SLASH_RANGE * SLASH_RANGE;
        for (LivingEntity e : AbilityUtil.nearby(player,
                player.position(), SLASH_RANGE)) {
            if (!isHostile(player, e)) continue;
            double d = e.distanceToSqr(player);
            if (d < bestDist) { bestDist = d; best = e; }
        }
        if (best == null) return;
        st.slashReadyAt = now + SLASH_COOLDOWN;
        st.slashUntil = now + 6;
        st.slashTarget = best.position().add(0, 0.9, 0);
        AbilityUtil.hurt(player, best, slashDamage(scale));
        Vec3 dir = best.position().subtract(player.position())
                .normalize();
        best.push(dir.x * 0.30, 0.10, dir.z * 0.30);
        Fx.burst(level, Fx.dust(LILAC, 1.3f),
                best.position().add(0, 1.1, 0), 7, 0.5, 0.10);
        Fx.burst(level, ParticleTypes.END_ROD,
                best.position().add(0, 1.2, 0), 3, 0.4, 0.04);
        level.playSound(null, best.blockPosition(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                0.8f, 1.5f);
    }

    private static void deflect(ServerPlayer player, ServerLevel level,
                                State st, long now, int tier) {
        if (now < st.deflectReadyAt) return;
        AABB box = player.getBoundingBox().inflate(3.6);
        for (Projectile p : level.getEntitiesOfClass(Projectile.class,
                box, p -> p.getOwner() != player && p.isAlive())) {
            Vec3 vel = p.getDeltaMovement();
            if (vel.lengthSqr() < 0.04) continue;
            Vec3 toPlayer = player.getEyePosition()
                    .subtract(p.position());
            if (vel.normalize().dot(toPlayer.normalize()) < 0.55) {
                continue; // not actually incoming
            }
            st.deflectReadyAt = now + DEFLECT_COOLDOWN;
            if (level.random.nextDouble() >= deflectChance(tier)) {
                return; // whiffed parry, cooldown still spent
            }
            Vec3 at = p.position();
            p.discard();
            Fx.burst(level, Fx.dust(VIOLET, 1.4f), at, 9, 0.45, 0.12);
            Fx.burst(level, ParticleTypes.END_ROD, at, 4, 0.35, 0.05);
            level.playSound(null, player.blockPosition(),
                    SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS,
                    0.9f, 1.6f);
            player.displayClientMessage(net.minecraft.network.chat
                    .Component.literal("◆ Soul Sword deflected it"),
                    true);
            return;
        }
    }

    /** Dissipate: diamond sigil burst + start cooldown. */
    private static void endSword(ServerPlayer player, ServerLevel level,
                                 State st, OmniData data, long now,
                                 int tier) {
        if (st.sword != null && !st.sword.isRemoved()) {
            sigil(level, st.sword.position().add(0, 1.0, 0));
            st.sword.discard();
        }
        st.sword = null;
        st.swordReadyAt = now + swordCooldownTicks(tier);
        data.spectralSwordCooldownEnd = st.swordReadyAt;
        level.playSound(null, player.blockPosition(),
                SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS,
                0.7f, 1.3f);
    }

    /** Violet diamond sigil outline + sparkles at a point. */
    private static void sigil(ServerLevel level, Vec3 centre) {
        double r = 0.85;
        Vec3[] c = {centre.add(0, r, 0), centre.add(r, 0, 0),
                centre.add(0, -r, 0), centre.add(-r, 0, 0)};
        for (int i = 0; i < 4; i++) {
            Fx.line(level, Fx.dust(VIOLET, 1.5f),
                    c[i], c[(i + 1) % 4], 0.22);
        }
        Fx.burst(level, ParticleTypes.END_ROD, centre, 8, 0.6, 0.05);
        Fx.burst(level, Fx.dust(LILAC, 1.3f), centre, 10, 0.7, 0.08);
    }

    private static boolean hostileNearby(ServerPlayer player,
                                         double radius) {
        for (LivingEntity e : AbilityUtil.nearby(player,
                player.position(), radius)) {
            if (isHostile(player, e)) return true;
        }
        return false;
    }

    static boolean isHostile(ServerPlayer player, LivingEntity e) {
        if (e instanceof Monster) return true;
        // Dev65: villagers are valid targets (owner test).
        if (e instanceof net.minecraft.world.entity.npc
                .AbstractVillager) return true;
        if (e instanceof Mob mob) return mob.getTarget() == player;
        return e instanceof ServerPlayer; // PvP: slash players too
    }

    private static Vec3 forward(ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }
}
