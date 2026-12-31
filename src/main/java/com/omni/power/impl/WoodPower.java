package com.omni.power.impl;

import com.omni.registry.ModSounds;

import com.omni.entity.WoodModelEntity;
import com.omni.power.Ability;
import com.omni.power.AbilityUtil;
import com.omni.power.CastType;
import com.omni.power.Fx;
import com.omni.power.Power;
import com.omni.power.UltDestruction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Wood power (v3.0.0, ex-Thornweaver, renamed by owner).
 * Real models/blocks matching the concept
 * (docs/references/wood-concept.webp): giant tree, twisting
 * vine grabbing a zombie, roots, purple poison flower, dirt
 * debris - as close as Minecraft allows.
 *  - Wood Whip: HOLD grab/carry/throw + sneak grapple swing
 *  - Root Trap: root MODELS wrap and trap enemies
 *  - Poison Bloom: giant purple flower MODEL opens, poison
 *    cloud (small particle counts - owner: no swarms, lag)
 *  - Wood Build: PERMANENT structures, 10 pieces (block/wall/ramp/
 *    floor/roof/stairs/door/window/pillar/bridge), double-sneak cycles
 *    piece, cast places instantly, ghost preview, cap 256
 *  - Wood Wall: real oak-log wall grows block by block
 *  - Giant Tree (ult): aim ground range 16, 1s telegraph
 *    root circle, tree grows ~2s (reference shape), roots
 *    radius 14 grab max 12 enemies 3s + drain, then 20s
 *    domain: caster + own tamed pets heal/stamina under
 *    canopy, enemies poison spore + slow, branch strike
 *    every 2s (8 dmg, max 2 hits/target), climbable vine
 *    trunk, 3 golden fruit. Recast = collapse early (root
 *    slam + heal burst). Fire weakness: tree burns = domain
 *    ends early. NO party/ally system: every other player
 *    and mob is an enemy. LOGICAL destruction: holes only
 *    where trunk/roots burst through. Decays cleanly.
 * Passive: slow SILENT healing near a tree / in a forest -
 * absolutely no particle swarm (owner: "its leggi").
 * Awakens from poison near-death (witch / poison damage).
 * Own element: poison never hurts a Wood player.
 * Balance: whip base 5 = 3.5 dmg at M0, ult total base 7.6
 * = ~15.5 at M100, no one-shot (docs/BALANCE.md).
 */
public class WoodPower implements Power {
    @Override public String id() { return "wood"; }
    @Override public String displayName() { return "HEARTWOOD"; }
    @Override public String description() {
        return "The forest answers when you call.";
    }
    @Override public int color() { return 0x3FA33F; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.HAPPY_VILLAGER;
    }
    @Override public String originStory() { return "Poison nearly rooted you forever; the forest claimed you gently. Passive Forest Heart: heal near trees, drink rain and rivers, poison cannot hurt you."; }
    @Override public String passiveName() {
        return "Forest Heart + Root Drink";
    }
    @Override public String passiveDescription() {
        return "Slowly heal near trees/forests. Photosynthesis"
                + " (Root Drink): standing/swimming in water or"
                + " rain fills hunger +1 per 2s with slow"
                + " saturation (small green sparkle, stops when"
                + " full). Poison never hurts you.";
    }
    @Override public String capstoneTitle() { return "Heart of the Forest"; }

    // ---- pure balance helpers (unit-tested) ----
    /** Wood Whip base damage (x scale): 3.5 at M0. */
    public static float whipBaseDamage() { return 5f; }
    /** Giant Tree total base damage over pulses: ~15.5 at M100. */
    public static float ultBaseDamage() { return 12f; }
    /** Root Trap duration: players break out sooner. */
    public static int rootTicks(boolean isPlayer, int tier) {
        if (isPlayer) return 50;              // 2.5s
        return tier >= 60 ? 110 : 90;      // 4.5-5.5s mobs
    }
    /** Root Trap miss cooldown: 2s, stamina fully refunded. */
    public static final int ROOT_MISS_COOLDOWN_TICKS = 40;
    /** Lifesteal cap per Root Trap cast (total HP returned). */
    public static final float ROOT_LIFESTEAL_CAP = 8f;
    /** Drain per 0.5s pulse while rooted (x scale). Bosses
     *  drain at 35% (slow + reduced drain, never pinned). */
    public static float rootDrainPerPulse(float scale, boolean boss) {
        return 0.45f * scale * (boss ? 0.35f : 1f);
    }
    /** HP returned to caster per drain pulse: 50% of drain,
     *  PvP-scaled vs players (damage itself is scaled in
     *  ModEvents), capped per cast by ROOT_LIFESTEAL_CAP. */
    public static float rootLifestealPerPulse(float scale, boolean boss,
                                              boolean playerTarget,
                                              double pvpScale) {
        float heal = rootDrainPerPulse(scale, boss) * 0.5f;
        return playerTarget ? (float) (heal * pvpScale) : heal;
    }
    /** Stamina actually kept on a Root Trap cast: full cost
     *  only when at least one target was grabbed. */
    public static float rootStaminaKept(float paidCost, int grabbed) {
        return grabbed > 0 ? paidCost : 0f;
    }
    private static final java.util.Map<UUID, Long> ROOT_MISS_CD =
            new java.util.HashMap<>();
    /** Root Drink hunger per 2s in water/rain. */
    public static final int ROOT_DRINK_HUNGER = 1;
    public static final float ROOT_DRINK_SATURATION = 0.5f;

    /**
     * Photosynthesis / Root Drink passive (every 2s from
     * ModEvents): contact with water (standing/swimming) or
     * rain gradually fills hunger +1/2s and saturation
     * +0.5/2s, small low green sparkle, stops when full.
     * Returns true if it fed the player.
     */
    public static boolean rootDrinkTick(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        boolean inWater = player.isInWater()
                || level.getBlockState(player.blockPosition())
                        .is(Blocks.WATER);
        boolean inRain = !inWater
                && level.isRainingAt(player.blockPosition().above());
        if (!inWater && !inRain) return false;
        var food = player.getFoodData();
        if (food.getFoodLevel() >= 20
                && food.getSaturationLevel() >= 10f) return false;
        food.setFoodLevel(Math.min(20,
                food.getFoodLevel() + ROOT_DRINK_HUNGER));
        food.setSaturation(Math.min(food.getFoodLevel(),
                food.getSaturationLevel() + ROOT_DRINK_SATURATION));
        // Small low green sparkle (no swarm): roots drinking.
        Fx.burst(level, Fx.dust(0x7ED957, 1.1f),
                player.position().add(0, 0.25, 0), 3, 0.35, 0.06);
        Fx.burst(level, ParticleTypes.HAPPY_VILLAGER,
                player.position().add(0, 0.6, 0), 1, 0.3, 0.04);
        if (level.random.nextFloat() < 0.4f) {
            AbilityUtil.sound(player,
                    SoundEvents.WATER_AMBIENT, 0.35f, 1.4f);
        }
        return true;
    }

    /** Passive forest heal per 2s check (half heart-ish, slow). */
    public static float forestHealPerCheck(int tier) {
        return tier >= 70 ? 1.0f : 0.5f;
    }

    private static BlockParticleOption dirtBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.DIRT.defaultBlockState());
    }
    private static BlockParticleOption leafBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.OAK_LEAVES.defaultBlockState());
    }

    /** Refund Root Trap stamina on miss/cooldown. */
    private static void refundRoot(ServerPlayer player) {
        float paid = com.omni.event.OmniLogic.lastPaidCost;
        com.omni.capability.OmniCapability.get(player).ifPresent(d ->
                d.stamina = Math.min(d.maxStamina(),
                        d.stamina + paid
                                - rootStaminaKept(paid, 0)));
    }

    /** One drain pulse: prey loses HP, caster gains part of
     *  it as gradual heal (capped per cast). Small sap
     *  particles, no numbers/clutter. */
    private static void drainPulse(ServerLevel level, ServerPlayer player,
                                   LivingEntity target, float scale,
                                   boolean boss, float[] stolen) {
        AbilityUtil.hurt(player, target,
                rootDrainPerPulse(scale, boss));
        float heal = rootLifestealPerPulse(scale, boss,
                target instanceof Player,
                com.omni.OmniConfig.pvpScale());
        heal = Math.min(heal, (stolen.length > 1 ? stolen[1] : ROOT_LIFESTEAL_CAP) - stolen[0]);
        if (heal > 0 && player.getHealth() < player.getMaxHealth()) {
            player.heal(heal);
            stolen[0] += heal;
        }
        // Sap motes rise from prey; occasional heart at caster.
        Fx.burst(level, Fx.dust(0x7ED957, 1.2f),
                target.position().add(0, target.getBbHeight() * 0.6, 0),
                3, 0.35, 0.06);
        if (level.random.nextFloat() < 0.35f) {
            Fx.burst(level, ParticleTypes.HEART,
                    player.position().add(0, 1.7, 0), 1, 0.3, 0.02);
        }
    }

    /** Ground surface Y at x/z near startY. */
    private static double groundY(ServerLevel level, double x, double z,
                                  double startY) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int y = (int) Math.floor(startY) + 3;
             y >= (int) Math.floor(startY) - 10; y--) {
            BlockPos pos = new BlockPos(bx, y, bz);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir()
                    && !state.getCollisionShape(level, pos).isEmpty()
                    && level.getBlockState(pos.above()).isAir()) {
                return y + 1.0;
            }
        }
        return startY;
    }

    private static boolean isBoss(LivingEntity e) {
        return e.getType() == EntityType.WARDEN
                || e.getType() == EntityType.ENDER_DRAGON
                || e.getType() == EntityType.WITHER;
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - tier 0. HOLD controls (v3.3.0):
            // hold = grab+carry, release = throw; sneak+hold
            // = vine latches block/mob and PULLS you to it
            // with speed (dev9). Miss = no stamina.
            new Ability("Wood Whip", 12f, 0,
                    "HOLD cast: vine grabs target (range 24-32 by tier), release throws. Sneak+hold: vine latches a block or mob (range 32-48) and PULLS you to it fast - W boost, S brake, A/D steer, release/jump keeps momentum, arrival auto-detaches. No cooldown, drain 5/s (boost 8/s). Miss costs nothing.",
                    CastType.PULL, (player, scale, powerTier) ->
                    com.omni.power.WoodWhip.cast(player, scale, powerTier)),
            // Slot 1 - tier 15. Roots trap enemies around you.
            new Ability("Root Trap", 15f, 15,
                    "Roots trap the nearest enemy and drain HP into you. Sneak+cast: MASS roots - up to 12 enemies in radius 10 (+4 stamina per extra target). Stamina only spent if roots grab someone.",
                    CastType.SLAM, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Vec3 center = player.position();
                // Sneak = MASS roots (radius 10, cap 12);
                // normal cast = single nearest target.
                boolean mass = player.isShiftKeyDown();
                List<LivingEntity> targets = new ArrayList<>(
                        AbilityUtil.nearby(player, center,
                                mass ? 10.0 : 7.5));
                targets.removeIf(t -> AbilityUtil.isOwnPet(player, t));
                targets.sort(java.util.Comparator.comparingDouble(
                        t -> t.distanceToSqr(player)));
                if (!mass && targets.size() > 1) {
                    targets = new ArrayList<>(targets.subList(0, 1));
                }
                long nowTick = level.getGameTime();
                if (nowTick < ROOT_MISS_CD.getOrDefault(
                        player.getUUID(), 0L)) {
                    // Miss cooldown: refund, no stamina wasted.
                    refundRoot(player);
                    player.displayClientMessage(Component.literal(
                            "🌿 Roots regrowing... ("
                            + ((ROOT_MISS_CD.get(player.getUUID())
                                    - nowTick + 19) / 20) + "s)")
                            .withStyle(ChatFormatting.GREEN), true);
                    return;
                }
                if (targets.isEmpty()) {
                    // MISS: stamina fully refunded, small
                    // 2s cooldown only (owner rule).
                    refundRoot(player);
                    ROOT_MISS_CD.put(player.getUUID(),
                            nowTick + ROOT_MISS_COOLDOWN_TICKS);
                    player.displayClientMessage(Component.literal(
                            "🌿 Root Trap missed - no stamina spent")
                            .withStyle(ChatFormatting.GREEN), true);
                    AbilityUtil.sound(player,
                            ModSounds.POWER_DENY.get(), 0.6f, 0.6f);
                    return;
                }
                if (targets.size() > 12) {
                    targets = new ArrayList<>(targets.subList(0, 12));
                }
                // Stamina scales per target grabbed (mass):
                // base cost covers first, +4 per extra. Only
                // charged because >=1 grab is guaranteed here;
                // grab only as many as stamina affords.
                if (mass && targets.size() > 1) {
                    float[] afford = {0f};
                    com.omni.capability.OmniCapability.get(player)
                            .ifPresent(d -> afford[0] = d.stamina);
                    int maxTargets = 1 + (int) (afford[0] / 4f);
                    if (targets.size() > maxTargets) {
                        targets = new ArrayList<>(
                                targets.subList(0, Math.max(1, maxTargets)));
                    }
                    float extra = (targets.size() - 1) * 4f;
                    com.omni.capability.OmniCapability.get(player)
                            .ifPresent(d -> d.stamina =
                                    Math.max(0f, d.stamina - extra));
                    player.displayClientMessage(Component.literal(
                            "🌿 Mass roots grabbed " + targets.size()
                                    + " (+" + (int) extra + " stamina)"),
                            true);
                }
                AbilityUtil.sound(player, SoundEvents.ROOTED_DIRT_BREAK,
                        1.1f, 0.8f);
                Fx.shake(player, 0.5f, 3f, 9);
                float[] stolen = {0f, mass ? 12f : ROOT_LIFESTEAL_CAP}; // lifesteal cap total
                for (LivingEntity target : targets) {
                    Vec3 at = target.position();
                    double gy = groundY(level, at.x, at.z, at.y);
                    int ticks = rootTicks(target instanceof Player, powerTier);
                    if (mass) {
                        // Mass roots hold shorter (players 1.75s).
                        ticks = target instanceof Player ? 35
                                : Math.min(ticks, 80);
                    }
                    // Ground roots SPREAD from caster to target:
                    // dirt crack line + root eruption delayed by
                    // distance, so mass roots visibly race out.
                    int delay = mass ? (int) Math.min(12,
                            target.distanceTo(player) * 1.2) : 0;
                    if (mass) {
                        for (int step = 1; step <= 4; step++) {
                            Vec3 crack = center.lerp(
                                    new Vec3(at.x, gy + 0.15, at.z),
                                    step / 5.0);
                            Fx.schedule(level, step * 2, () ->
                                    Fx.burst(level, dirtBits(), crack,
                                            5, 0.3, 0.1));
                        }
                    }
                    float rootScale = 2.3f + tier * 0.08f;
                    int rootLife = ticks;
                    Fx.schedule(level, delay, () ->
                            WoodModelEntity.root(level,
                                    new Vec3(at.x, gy, at.z), rootScale,
                                    level.random.nextFloat() * 360f,
                                    rootLife));
                    // Dirt debris where roots burst through.
                    Fx.burst(level, dirtBits(), new Vec3(at.x, gy + 0.3, at.z),
                            Fx.n(22, tier), 0.55, 0.16);
                    // Roots crack soft ground at the eruption
                    // point only (dev12): dirt/grass/sand,
                    // never stone or crafted floors. Gated +
                    // repair-tracked inside UltDestruction.
                    UltDestruction.crackSurface(level,
                            new Vec3(at.x, gy, at.z),
                            1.3, 4, 0.65f, 0, 0x3FA33F);
                    Fx.burst(level, leafBits(), new Vec3(at.x, gy + 0.6, at.z),
                            8, 0.5, 0.08);
                    Fx.soundAt(level, at, SoundEvents.ROOTED_DIRT_BREAK,
                            1.0f, 0.9f);
                    if (isBoss(target)) {
                        // Boss: slow + reduced drain, never pinned.
                        target.addEffect(new MobEffectInstance(
                                MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                        AbilityUtil.hurt(player, target, 3.5f * scale);
                        Fx.repeat(level, 10, 8, step -> {
                            if (!target.isAlive() || !player.isAlive()) return;
                            drainPulse(level, player, target, scale,
                                    true, stolen);
                        });
                        continue;
                    }
                    AbilityUtil.hurt(player, target, 2.2f * scale);
                    Vec3 holdAt = target.position();
                    int pulses = Math.max(1, ticks / 10);
                    Fx.repeat(level, 10, pulses, step -> {
                        if (!target.isAlive() || !player.isAlive()) return;
                        // Rooted: pinned in place, small DoT.
                        target.setDeltaMovement(0,
                                Math.min(0, target.getDeltaMovement().y), 0);
                        target.teleportTo(holdAt.x,
                                Math.max(holdAt.y, target.getY()), holdAt.z);
                        target.hurtMarked = true;
                        target.addEffect(new MobEffectInstance(
                                MobEffects.MOVEMENT_SLOWDOWN, 25, 6));
                        // Roots drain HP -> caster lifesteal.
                        drainPulse(level, player, target, scale,
                                false, stolen);
                    });
                }
            }),
            // Slot 2 - tier 35. Hanging bell poison flower
            // (v3.3.0 reference redesign). Sneak+cast = 3
            // blooms around target (+25 stamina).
            new Ability("Poison Bloom", 20f, 35,
                    "A tall stem arches over, hanging bell flower drips poison gas. Sneak+cast = 3 blooms in a triangle (+25 stamina).",
                    CastType.BUFF, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                BlockPos aim = AbilityUtil.targetBlock(player, 20);
                double gy = groundY(level, aim.getX() + 0.5,
                        aim.getZ() + 0.5, aim.getY());
                Vec3 at = new Vec3(aim.getX() + 0.5, gy, aim.getZ() + 0.5);
                List<Vec3> spots = new ArrayList<>();
                if (!player.isShiftKeyDown()) spots.add(at);
                if (player.isShiftKeyDown()) {
                    boolean[] paid = {false};
                    com.omni.capability.OmniCapability.get(player)
                            .ifPresent(d -> {
                                if (d.stamina >= 25f) {
                                    d.stamina -= 25f;
                                    paid[0] = true;
                                }
                            });
                    if (paid[0]) {
                        // TRIANGLE: 3 blooms on 3 sides around
                        // the target every time (never a line).
                        double base = Math.toRadians(player.getYRot());
                        for (int i = 0; i < 3; i++) {
                            double a = base + Math.PI * 2 * i / 3.0;
                            Vec3 p = at.add(Math.cos(a) * 3.4, 0,
                                    Math.sin(a) * 3.4);
                            spots.add(new Vec3(p.x,
                                    groundY(level, p.x, p.z, at.y), p.z));
                        }
                    } else {
                        spots.add(at);
                        player.displayClientMessage(Component.literal(
                                "🌸 3 blooms need +25 stamina - growing 1")
                                .withStyle(ChatFormatting.YELLOW), true);
                    }
                }
                for (Vec3 spot : spots) {
                    // Stem bursts through soft ground (dev12).
                    UltDestruction.crackSurface(level, spot,
                            1.1, 3, 0.65f, 0, 0x3FA33F);
                    var bloom = WoodModelEntity.flower(level, spot,
                            1.15f + tier * 0.05f, 118);
                    bloom.setYRot(player.getYRot());
                    Fx.burst(level, dirtBits(), spot.add(0, 0.3, 0),
                            Fx.n(18, tier), 0.55, 0.15);
                }
                AbilityUtil.sound(player, SoundEvents.AZALEA_PLACE, 1.0f, 0.8f);
                Fx.schedule(level, 22, () -> Fx.soundAt(level,
                        at.add(0, 4, 0), SoundEvents.SPORE_BLOSSOM_PLACE,
                        1.0f, 0.9f));
                // Spore drip + poison cloud below each bell.
                // SMALL particle counts (owner: no swarms).
                Fx.repeat(level, 16, 6, step -> {
                    if (!player.isAlive()) return;
                    for (Vec3 spot : spots) {
                        Vec3 bell = spot.add(0, 4.6, 0);
                        // Falling spores from the stamen.
                        Fx.burst(level, Fx.dust(0x7AC74F, 1.5f),
                                bell.add(0, -0.8, 0), 6, 0.5, -0.06);
                        Fx.burst(level, Fx.dust(0xE88BC0, 1.3f),
                                bell, 3, 0.7, 0.02);
                        // Green poison GAS dust spreading low
                        // around the bloom (low amount, wide).
                        Fx.burst(level, Fx.dust(0x58CC02, 2.2f),
                                spot.add(0, 0.7, 0), 7, 2.6, 0.015);
                        Fx.burst(level, Fx.dust(0x2E7D32, 1.8f),
                                spot.add(0, 1.3, 0), 4, 2.0, 0.01);
                        for (LivingEntity e : AbilityUtil.nearby(
                                player, spot, 4.6)) {
                            e.addEffect(new MobEffectInstance(
                                    MobEffects.POISON, 70,
                                    1));
                            AbilityUtil.hurt(player, e, 1.25f * scale);
                        }
                    }
                });
            }),
            // Slot 3 - tier 60. Fortnite-style building
            // (v3.3.0, replaces Wood Wall; owner correction:
            // Poison Bloom slot 3 stays unchanged).
            new Ability("Wood Build", com.omni.power.WoodBuild.COST, 60,
                    "PERMANENT building: tap cast = place piece, DOUBLE-SNEAK = change piece, cast = place instantly (Block/Wall/Ramp/Floor/Roof/Stairs/Door/Window/Pillar/Bridge). Ghost preview shows placement. Sneak+attack own piece = dismantle (partial refund). K menu 'Clear my builds' removes your own pieces within 32 blocks. Cap 256 pieces.",
                    CastType.POINT, false, (player, scale, powerTier) ->
                    com.omni.power.WoodBuild.cast(player)),
            // Slot 4 - tier 85. ULT: giant tree grows.
            new Ability("Giant Tree", 40f, 85,
                    "Aim ground (range 16): 1s root-circle telegraph, giant tree erupts - roots radius 14 grab up to 12 enemies + drain, 20s domain heals you + your pets (stamina x2), poison spore + branch strikes on enemies, 3 golden fruit. Recast = collapse (root slam + heal burst). Fire burns it down early. Cooldown 120s.",
                    CastType.GROW, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                // Aim ground range 16, ground-snapped.
                BlockPos aim = AbilityUtil.targetBlock(player, 16);
                double gy = groundY(level, aim.getX() + 0.5,
                        aim.getZ() + 0.5, aim.getY());
                Vec3 base = new Vec3(aim.getX() + 0.5, gy,
                        aim.getZ() + 0.5);
                if (base.distanceTo(player.position()) > 17) {
                    Vec3 dir = base.subtract(player.position())
                            .multiply(1, 0, 1).normalize();
                    Vec3 clamped = player.position().add(dir.scale(14));
                    base = new Vec3(clamped.x,
                            groundY(level, clamped.x, clamped.z,
                                    player.position().y), clamped.z);
                }
                Vec3 treeBase = base;
                Fx.charge(player, ParticleTypes.HAPPY_VILLAGER,
                        Fx.dust(0x3FA33F, 1.8f), 10,
                        3.4 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.ROOTED_DIRT_BREAK,
                        1.1f, 0.6f);
                // 1s telegraph: root circle radius 14 races out.
                for (int step = 0; step < 4; step++) {
                    int st = step;
                    Fx.schedule(level, step * 5, () ->
                            Fx.expandingRing(level,
                                    Fx.dust(0x7ED957, 1.6f),
                                    treeBase.add(0, 0.25, 0),
                                    2.0 + st * 3.5, 5.5 + st * 3.5,
                                    6, 2));
                }
                player.displayClientMessage(Component.literal(
                        "Giant Tree awakening...").withStyle(
                        ChatFormatting.GREEN), true);
                Fx.schedule(level, 20, () -> {
                    if (!player.isAlive()) return;
                    growGiantTree(level, player, treeBase, scale,
                            tier, powerTier);
                });
            })
        );
    }

    /**
     * Giant Tree ult body: trunk + canopy grow block by block,
     * root models grab enemies, LOGICAL destruction only where
     * trunk/roots burst through ground, heal + poison pulses,
     * then the tree decays and removes itself cleanly (only
     * blocks it placed; destruction holes stay, like all ults).
     */
    private static void growGiantTree(ServerLevel level, ServerPlayer player,
                                      Vec3 base, float scale,
                                      int tier, int powerTier) {
        List<BlockPos> placed = new ArrayList<>();
        BlockPos trunkBase = BlockPos.containing(base.x, base.y, base.z);
        // Roots first: models + holes where they burst through.
        List<Vec3> burst = new ArrayList<>();
        burst.add(base.add(0, -0.3, 0)); // trunk base
        int roots = 7;
        for (int i = 0; i < roots; i++) {
            double a = Math.PI * 2 * i / roots + 0.4;
            double r = 3.6 + (i % 3) * 1.1;
            Vec3 at = base.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            double gy = groundY(level, at.x, at.z, base.y);
            Vec3 rootAt = new Vec3(at.x, gy, at.z);
            burst.add(rootAt.add(0, -0.3, 0));
            int idx = i;
            Fx.schedule(level, idx * 2, () -> {
                WoodModelEntity.root(level, rootAt, 2.8f,
                        (float) Math.toDegrees(-a), 200);
                Fx.burst(level, dirtBits(), rootAt.add(0, 0.3, 0),
                        Fx.n(24, tier), 0.6, 0.18);
                Fx.soundAt(level, rootAt, SoundEvents.ROOTED_DIRT_BREAK,
                        1.1f, 0.75f + idx * 0.04f);
            });
        }
        // LOGICAL destruction: only trunk/root burst points.
        UltDestruction.burstPoints(level, burst, UltDestruction.WOOD_BURST, 0x3FA33F,
                UltDestruction.WOOD_BURST_TOTAL_CAP);
        Fx.shakeNearby(level, base, 18, 1.7f, 5f, 16);
        // ---- Reference tree (v3.3.0, docs/references/
        // wood-ult-tree.jpg): ~20 blocks tall, golden-brown
        // tapered root flare, dark trunk splitting into
        // branches, 4 massive layered canopy clusters in
        // varied greens, hanging root strands. Staged grow
        // over ~2s: flare -> trunk -> branches -> canopy
        // -> vines. Cap 850 placed blocks (server perf).
        // dev12: growing 850 tree blocks is a terrain change
        // - same gate as destruction (mobGriefing + config +
        // spawn), and placeTreeBlock is air-only per block.
        boolean terrainOk = UltDestruction.terrainAllowed(
                level, base);
        if (terrainOk) {
            java.util.Map<Integer, List<Object[]>> stages =
                    new java.util.TreeMap<>();
            java.util.function.BiConsumer<Integer, Object[]> add =
                    (delay, entry) -> stages.computeIfAbsent(delay,
                            k -> new ArrayList<>()).add(entry);
            // Root flare: golden tapered cone (stripped
            // acacia/oak mix), radius 2.6 -> 1.0 over 5 layers.
            double[] flareR = {2.6, 2.2, 1.8, 1.4, 1.05};
            for (int y = 0; y < flareR.length; y++) {
                int r = (int) Math.ceil(flareR[y]);
                for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > flareR[y] + hash01(dx, y, dz) * 0.35) continue;
                    BlockState st = hash01(dx * 3, y, dz * 7) < 0.55
                            ? Blocks.STRIPPED_ACACIA_LOG.defaultBlockState()
                            : Blocks.STRIPPED_OAK_LOG.defaultBlockState();
                    add.accept(y * 2, new Object[]{
                            trunkBase.offset(dx, y, dz), st});
                }
            }
            // Dark trunk, slight lean, radius ~1, y3..11.
            for (int y = 3; y <= 11; y++) {
                int lean = y >= 8 ? 1 : 0;
                for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) == 2
                            && hash01(dx, y, dz) < 0.6) continue;
                    add.accept(6 + (y - 3) * 2, new Object[]{
                            trunkBase.offset(dx + lean, y, dz),
                            Blocks.DARK_OAK_LOG.defaultBlockState()});
                }
            }
            // Canopy clusters: {cx,cy,cz,rx,ry,rz} local.
            double[][] clusters = {
                    {-1, 17, 0, 5.0, 3.0, 4.4},   // massive top
                    {-6, 12.5, 1, 3.5, 2.2, 3.0}, // lower left
                    {6, 13.5, -1, 4.0, 2.4, 3.2}, // right
                    {1, 14.5, 4, 3.2, 2.0, 2.8}}; // front-mid
            // Branches: dark lines trunk top -> each cluster.
            for (double[] c : clusters) {
                Vec3 from = new Vec3(1, 10.5, 0);
                Vec3 to = new Vec3(c[0], c[1] - c[4] * 0.55, c[2]);
                int steps = (int) Math.ceil(from.distanceTo(to) * 1.6);
                for (int i = 0; i <= steps; i++) {
                    Vec3 p = from.lerp(to, (double) i / steps);
                    add.accept(22 + i / 2, new Object[]{
                            trunkBase.offset((int) Math.round(p.x),
                                    (int) Math.round(p.y),
                                    (int) Math.round(p.z)),
                            Blocks.DARK_OAK_LOG.defaultBlockState()});
                }
            }
            // Layered canopy: ellipsoid shells with noise,
            // varied greens (oak/birch/jungle/azalea).
            for (int ci = 0; ci < clusters.length; ci++) {
                double[] c = clusters[ci];
                for (int dx = -(int) c[3] - 1; dx <= c[3] + 1; dx++)
                for (int dy = -(int) c[4] - 1; dy <= c[4] + 1; dy++)
                for (int dz = -(int) c[5] - 1; dz <= c[5] + 1; dz++) {
                    double d = (dx * dx) / (c[3] * c[3])
                            + (dy * dy) / (c[4] * c[4])
                            + (dz * dz) / (c[5] * c[5]);
                    double h = hash01(dx + ci * 31, dy * 3, dz - ci * 17);
                    if (d > 1.0 + (h - 0.5) * 0.35) continue;
                    if (d < 0.35 && h < 0.45) continue; // airy core
                    if (dy < 0 && h < 0.18) continue;   // ragged underside
                    BlockState leaf;
                    double pick = hash01(dx * 5 + ci, dy, dz * 11);
                    if (pick < 0.45) leaf = Blocks.OAK_LEAVES.defaultBlockState();
                    else if (pick < 0.68) leaf = Blocks.BIRCH_LEAVES.defaultBlockState();
                    else if (pick < 0.9) leaf = Blocks.JUNGLE_LEAVES.defaultBlockState();
                    else leaf = Blocks.AZALEA_LEAVES.defaultBlockState();
                    leaf = leaf.setValue(
                            net.minecraft.world.level.block.LeavesBlock.PERSISTENT,
                            true);
                    int delay = 30 + ci * 3 + (dy + (int) c[4]) * 2;
                    add.accept(delay, new Object[]{trunkBase.offset(
                            (int) Math.round(c[0]) + dx,
                            (int) Math.round(c[1]) + dy,
                            (int) Math.round(c[2]) + dz), leaf});
                }
            }
            // Hanging root strands from canopy undersides.
            for (int ci = 0; ci < clusters.length; ci++) {
                double[] c = clusters[ci];
                for (int i = 0; i < 14; i++) {
                    double a = hash01(ci * 91 + i, 7, i * 13) * Math.PI * 2;
                    double rr = 0.55 + hash01(i, ci, 3) * 0.45;
                    int sx = (int) Math.round(c[0] + Math.cos(a) * c[3] * rr);
                    int sz = (int) Math.round(c[2] + Math.sin(a) * c[5] * rr);
                    int sy = (int) Math.round(c[1] - c[4] * 0.75);
                    int len = 2 + (int) (hash01(i * 7, ci * 3, 9) * 5);
                    for (int j = 0; j < len; j++) {
                        add.accept(48 + j * 2, new Object[]{
                                trunkBase.offset(sx, sy - j, sz),
                                Blocks.HANGING_ROOTS.defaultBlockState()});
                    }
                }
            }
            // Climbable vine trunk (cover + climb to canopy).
            for (int y = 1; y <= 10; y++) {
                add.accept(40 + y, new Object[]{
                        trunkBase.offset(2, y, 0),
                        Blocks.VINE.defaultBlockState().setValue(
                                net.minecraft.world.level.block.state
                                        .properties.BlockStateProperties.WEST,
                                true)});
                add.accept(40 + y, new Object[]{
                        trunkBase.offset(-2, y, 0),
                        Blocks.VINE.defaultBlockState().setValue(
                                net.minecraft.world.level.block.state
                                        .properties.BlockStateProperties.EAST,
                                true)});
                add.accept(40 + y, new Object[]{
                        trunkBase.offset(0, y, 2),
                        Blocks.VINE.defaultBlockState().setValue(
                                net.minecraft.world.level.block.state
                                        .properties.BlockStateProperties.NORTH,
                                true)});
                add.accept(40 + y, new Object[]{
                        trunkBase.offset(0, y, -2),
                        Blocks.VINE.defaultBlockState().setValue(
                                net.minecraft.world.level.block.state
                                        .properties.BlockStateProperties.SOUTH,
                                true)});
            }
            stages.forEach((delay, entries) ->
                    Fx.schedule(level, delay, () -> {
                        for (Object[] e : entries) {
                            placeTreeBlock(level, (BlockPos) e[0],
                                    (BlockState) e[1], placed);
                        }
                        if (delay == 30 || delay == 48) {
                            Fx.burst(level, leafBits(),
                                    base.add(0, 14, 0), Fx.n(26, tier),
                                    3.2, 0.08);
                            Fx.soundAt(level, base.add(0, 10, 0),
                                    SoundEvents.AZALEA_LEAVES_PLACE,
                                    1.1f, 0.85f);
                        }
                    }));
        }
        // ---- Phase 1: eruption roots radius 14, grab max 12
        // enemies 3s (players 1.75s, boss slow-only) + drain.
        // Own tamed pets are the only non-enemies.
        List<LivingEntity> grabbed = new ArrayList<>();
        for (LivingEntity e : AbilityUtil.nearbyRadius(player, base, 14)) {
            if (AbilityUtil.isOwnPet(player, e)) continue;
            grabbed.add(e);
        }
        grabbed.sort(java.util.Comparator.comparingDouble(
                e -> e.distanceToSqr(base)));
        if (grabbed.size() > 12) {
            grabbed = new ArrayList<>(grabbed.subList(0, 12));
        }
        float[] drainStolen = {0f, 10f}; // lifesteal cap total
        for (LivingEntity target : grabbed) {
            Vec3 at = target.position();
            double gy2 = groundY(level, at.x, at.z, at.y);
            WoodModelEntity.root(level, new Vec3(at.x, gy2, at.z),
                    2.6f, level.random.nextFloat() * 360f, 70);
            Fx.burst(level, dirtBits(), new Vec3(at.x, gy2 + 0.3, at.z),
                    14, 0.5, 0.14);
            boolean boss = isBoss(target);
            if (boss) {
                target.addEffect(new MobEffectInstance(
                        MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
            }
            Vec3 holdAt = target.position();
            int pinTicks = boss ? 0
                    : target instanceof Player ? 35 : 60;
            Fx.repeat(level, 10, 6, step -> {
                if (!target.isAlive() || !player.isAlive()) return;
                if (step * 10 < pinTicks) {
                    target.setDeltaMovement(0,
                            Math.min(0, target.getDeltaMovement().y), 0);
                    target.teleportTo(holdAt.x,
                            Math.max(holdAt.y, target.getY()), holdAt.z);
                    target.hurtMarked = true;
                    target.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 25, 6));
                }
                // Drain capped: ~0.45*scale/pulse, boss 35%.
                drainPulse(level, player, target, scale, boss,
                        drainStolen);
            });
        }
        // 3 golden fruit drop from canopy once grown.
        Fx.schedule(level, 55, () -> {
            for (int i = 0; i < 3; i++) {
                double a = i * Math.PI * 2 / 3;
                Vec3 drop = base.add(Math.cos(a) * 3, 13,
                        Math.sin(a) * 3);
                var fruit = new net.minecraft.world.entity.item
                        .ItemEntity(level, drop.x, drop.y, drop.z,
                        new net.minecraft.world.item.ItemStack(
                                net.minecraft.world.item.Items.GOLDEN_APPLE));
                fruit.setCustomName(Component.literal("Heartwood Fruit"));
                fruit.setGlowingTag(true);
                level.addFreshEntity(fruit);
            }
            Fx.soundAt(level, base.add(0, 12, 0),
                    SoundEvents.AZALEA_LEAVES_PLACE, 1.0f, 1.2f);
        });
        // ---- Phase 2: 20s domain.
        Domain domain = new Domain(level, base, placed, tier, scale);
        ACTIVE.put(player.getUUID(), domain);
        setTreeSeconds(player, 20);
        player.displayClientMessage(Component.literal(
                "Giant Tree domain 20s - recast ult to collapse")
                .withStyle(ChatFormatting.GREEN), true);
        java.util.Map<UUID, Float> sporeTotal = new java.util.HashMap<>();
        java.util.Map<UUID, Integer> branchHits = new java.util.HashMap<>();
        Fx.repeat(level, 20, 20, step -> {
            if (ACTIVE.get(player.getUUID()) != domain) return;
            int left = 20 - step;
            setTreeSeconds(player, Math.max(0, left));
            // Fire weakness: burning tree = domain ends early.
            if (isBurning(level, placed)) {
                player.displayClientMessage(Component.literal(
                        "Your Giant Tree is burning down!")
                        .withStyle(ChatFormatting.RED), true);
                collapseDomain(player, domain, false);
                return;
            }
            boolean casterIn = player.isAlive()
                    && player.position().distanceToSqr(base) <= 14 * 14
                    && player.getY() <= base.y + 17;
            if (casterIn) {
                // Forest Heart boosted inside: 1.5 HP/s +
                // stamina regen x2 (extra = base regen).
                player.heal(1.5f);
                com.omni.capability.OmniCapability.get(player)
                        .ifPresent(d -> d.stamina = Math.min(
                                d.maxStamina(), d.stamina
                                        + d.staminaRegenPerSecond()));
            }
            LivingEntity branchTarget = null;
            for (LivingEntity e
                    : AbilityUtil.nearbyRadius(player, base, 14)) {
                if (e.getY() > base.y + 17) continue;
                if (AbilityUtil.isOwnPet(player, e)) {
                    e.heal(1.0f); // pets heal under canopy
                    continue;
                }
                // Enemy: poison spore (capped total) + slow.
                float dealt = sporeTotal.getOrDefault(e.getUUID(), 0f);
                if (dealt < 7f) {
                    float dmg = Math.min(0.35f * scale, 7f - dealt);
                    AbilityUtil.hurt(player, e, dmg);
                    sporeTotal.put(e.getUUID(), dealt + dmg);
                }
                e.addEffect(new MobEffectInstance(
                        MobEffects.POISON, 45, 0));
                e.addEffect(new MobEffectInstance(
                        MobEffects.MOVEMENT_SLOWDOWN, 30, 1));
                if (branchHits.getOrDefault(e.getUUID(), 0) < 2
                        && (branchTarget == null
                                || e.getHealth()
                                        > branchTarget.getHealth())) {
                    branchTarget = e;
                }
            }
            // Branch strike every 2s: highest-HP enemy, 8 dmg
            // (PvP-scaled vs players in AbilityUtil.hurt),
            // max 2 branch hits per target (ult budget).
            if (step % 2 == 1 && branchTarget != null
                    && player.isAlive()) {
                LivingEntity bt = branchTarget;
                branchHits.merge(bt.getUUID(), 1, Integer::sum);
                Vec3 at = bt.position();
                Fx.expandingRing(level, Fx.dust(0xC8A165, 1.4f),
                        at.add(0, 0.2, 0), 0.4, 1.4, 5, 2);
                Fx.schedule(level, 10, () -> {
                    if (!bt.isAlive()) return;
                    // Falling branch: leaf/log debris column.
                    for (int i = 0; i < 6; i++) {
                        Fx.burst(level, leafBits(),
                                bt.position().add(0, 2 + i * 1.4, 0),
                                5, 0.4, 0.05);
                    }
                    Fx.burst(level, dirtBits(),
                            bt.position().add(0, 0.3, 0), 18, 0.6, 0.16);
                    Fx.soundAt(level, bt.position(),
                            SoundEvents.WOOD_BREAK, 1.1f, 0.7f);
                    AbilityUtil.hurt(player, bt, 8f);
                    bt.setDeltaMovement(bt.getDeltaMovement().x,
                            Math.min(bt.getDeltaMovement().y, -0.2),
                            bt.getDeltaMovement().z);
                    bt.hurtMarked = true;
                });
            }
            // Canopy spore rain visuals (small counts).
            Fx.burst(level, Fx.dust(0x7ED957, 1.1f),
                    base.add(0, 13, 0), 8, 4.5, 0.03);
            if (casterIn) {
                Fx.burst(level, ParticleTypes.HEART,
                        player.position().add(0, 1.8, 0), 1, 0.3, 0.02);
            }
            if (left <= 1) collapseDomain(player, domain, false);
        });
    }

    /** Active Giant Tree domain (recast collapse + HUD). */
    private record Domain(ServerLevel level, Vec3 base,
                          List<BlockPos> placed, int tier,
                          float scale) {}
    private static final java.util.Map<UUID, Domain> ACTIVE =
            new java.util.HashMap<>();

    public static boolean hasDomain(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    /** Recast ult: collapse early - roots slam enemies in
     *  radius 14, heal burst caster + pets, tree decays. */
    public static void collapse(ServerPlayer player) {
        Domain domain = ACTIVE.get(player.getUUID());
        if (domain != null) collapseDomain(player, domain, true);
    }

    /** Main Power switched away from HEARTWOOD (dev12):
     *  domain ends with NO root slam / heal burst - the
     *  tree simply decays and the HUD timer clears. */
    public static void endDomain(ServerPlayer player) {
        Domain domain = ACTIVE.get(player.getUUID());
        if (domain != null) collapseDomain(player, domain, false);
    }

    private static void collapseDomain(ServerPlayer player,
                                       Domain domain, boolean slam) {
        if (ACTIVE.remove(player.getUUID()) != domain) return;
        setTreeSeconds(player, 0);
        ServerLevel level = domain.level();
        if (slam && player.isAlive()) {
            for (LivingEntity e : AbilityUtil.nearbyRadius(
                    player, domain.base(), 14)) {
                if (AbilityUtil.isOwnPet(player, e)) {
                    e.heal(6f);
                    continue;
                }
                WoodModelEntity.root(level, e.position(), 2.4f,
                        level.random.nextFloat() * 360f, 30);
                AbilityUtil.hurt(player, e, 6f * domain.scale());
                e.addEffect(new MobEffectInstance(
                        MobEffects.MOVEMENT_SLOWDOWN, 40, 3));
            }
            player.heal(6f);
            Fx.shakeNearby(level, domain.base(), 18, 1.4f, 4f, 12);
            player.displayClientMessage(Component.literal(
                    "Giant Tree collapsed - root slam!")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        decayTree(level, domain.base(), domain.placed(),
                domain.tier());
    }

    private static void setTreeSeconds(ServerPlayer player, int sec) {
        com.omni.capability.OmniCapability.get(player)
                .ifPresent(d -> d.treeSeconds = sec);
        com.omni.event.OmniLogic.sync(player);
    }

    /** Fire weakness check: any placed tree block burning. */
    private static boolean isBurning(ServerLevel level,
                                     List<BlockPos> placed) {
        int checked = 0;
        for (BlockPos pos : placed) {
            if ((checked++ & 7) != 0) continue; // sample 1/8
            if (level.getBlockState(pos).is(Blocks.FIRE)
                    || level.getBlockState(pos.above()).is(Blocks.FIRE)) {
                return true;
            }
        }
        return false;
    }

    /** Decay: leaves/vines first (staged), then trunk. Only
     *  blocks we placed, only if unchanged, no drops. */
    private static void decayTree(ServerLevel level, Vec3 base,
                                  List<BlockPos> placed, int tier) {
        List<BlockPos> soft = new ArrayList<>();
        List<BlockPos> hard = new ArrayList<>();
        for (BlockPos pos : placed) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof
                    net.minecraft.world.level.block.LeavesBlock
                    || state.is(Blocks.HANGING_ROOTS)
                    || state.is(Blocks.VINE)) {
                soft.add(pos);
            } else if (state.is(Blocks.DARK_OAK_LOG)
                    || state.is(Blocks.STRIPPED_ACACIA_LOG)
                    || state.is(Blocks.STRIPPED_OAK_LOG)
                    || state.is(Blocks.OAK_LOG)) {
                hard.add(pos);
            }
        }
        int batch = Math.max(1, soft.size() / 4);
        for (int i = 0; i < soft.size(); i++) {
            BlockPos pos = soft.get(i);
            Fx.schedule(level, (i / batch) * 6, () -> {
                BlockState st = level.getBlockState(pos);
                if (st.getBlock() instanceof
                        net.minecraft.world.level.block.LeavesBlock
                        || st.is(Blocks.HANGING_ROOTS)
                        || st.is(Blocks.VINE)) {
                    level.setBlock(pos,
                            Blocks.AIR.defaultBlockState(), 3);
                }
            });
        }
        Fx.burst(level, leafBits(), base.add(0, 15, 0), 30, 3.4, 0.08);
        Fx.schedule(level, 30, () -> {
            for (BlockPos pos : hard) {
                BlockState st = level.getBlockState(pos);
                if (st.is(Blocks.DARK_OAK_LOG)
                        || st.is(Blocks.STRIPPED_ACACIA_LOG)
                        || st.is(Blocks.STRIPPED_OAK_LOG)
                        || st.is(Blocks.OAK_LOG)) {
                    level.setBlock(pos,
                            Blocks.AIR.defaultBlockState(), 3);
                }
            }
            Fx.burst(level, dirtBits(), base.add(0.5, 0.5, 0.5),
                    20, 1.4, 0.12);
            Fx.soundAt(level, base, SoundEvents.WOOD_BREAK, 1.0f, 0.7f);
        });
    }

    /** Deterministic 0..1 hash for organic tree variation. */
    private static double hash01(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >> 13)) * 1274126177;
        return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0;
    }

    private static void placeTreeBlock(ServerLevel level, BlockPos pos,
                                       BlockState block,
                                       List<BlockPos> placed) {
        if (placed.size() >= 850) return; // perf cap
        BlockState state = level.getBlockState(pos);
        // Air only (dev12): the tree never eats plants,
        // water or snow, and canopy cannot cross into
        // spawn protection.
        if (state.isAir()
                && UltDestruction.allowedAt(level, pos)) {
            level.setBlock(pos, block, 3);
            placed.add(pos);
        }
    }

    /**
     * Forest Heart passive check (called throttled, every 2s,
     * from ModEvents): near a log or inside a forest biome.
     * Cheap: biome tag + small 9x5x9 log scan every 2 seconds.
     * SILENT heal - no particles at all (owner: lag).
     */
    public static boolean nearNature(ServerPlayer player) {
        var level = player.level();
        if (level.getBiome(player.blockPosition()).is(BiomeTags.IS_FOREST)) {
            return true;
        }
        BlockPos center = player.blockPosition();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -2; dy <= 3; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (level.getBlockState(center.offset(dx, dy, dz))
                            .is(BlockTags.LOGS)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
