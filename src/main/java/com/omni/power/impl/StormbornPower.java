package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.CastType;
import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import com.omni.power.Power;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Lightning power. Colours (v2.9.0, owner): electric BLUE
 *  with white core + SMALL purple accent particles mixed in
 *  (minority, never a swarm). */
public class StormbornPower implements Power {
    @Override public String id() { return "stormborn"; }
    @Override public String displayName() { return "TEMPEST"; }
    @Override public String description() { return "The sky answers when you call."; }
    @Override public int color() { return 0x2EA6FF; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.ELECTRIC_SPARK;
    }
    @Override public String originStory() { return "Lightning chose you and missed the kill. Passive Storm Step: permanent Speed I, redstone answers your touch."; }
    @Override public String passiveName() { return "Storm Step"; }
    @Override public String passiveDescription() {
        return "Permanent Speed I. Double-sneak: electric charge ON/OFF - powers nearby redstone, held dust + suit charge. Sneak+right-click redstone: power the chunk.";
    }
    @Override public String capstoneTitle() { return "Living Tempest"; }

    /**
     * Real lightning bolt + flash, dense spark burst, branching ground
     * tendrils, double rings, sparks crackling up the column.
     */
    /** Ground surface block at x/z near y (for strike points). */
    private static BlockPos groundSurface(ServerLevel level,
                                          int x, int z, int nearY) {
        for (int y = nearY + 12; y >= nearY - 16; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            var state = level.getBlockState(pos);
            if (!state.isAir()
                    && !state.getCollisionShape(level, pos).isEmpty()
                    && level.getBlockState(pos.above()).isAir()) {
                return pos;
            }
        }
        return new BlockPos(x, nearY, z);
    }

    private static void strike(ServerPlayer player, BlockPos pos, int tier) {
        Vec3 hit = new Vec3(pos.getX() + 0.5, pos.getY() + 0.4,
                pos.getZ() + 0.5);
        // dev12: a real bolt ignites/damages through vanilla,
        // so it only spawns where terrain damage is allowed
        // (mobGriefing + config + spawn protection). Else the
        // bolt is visual-only and our own damage still lands.
        boolean terrain = player.level() instanceof ServerLevel sl
                && com.omni.power.UltDestruction
                        .terrainAllowed(sl, hit);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(player.level());
        if (bolt != null) {
            bolt.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            bolt.setCause(player); // so kills credit you
            bolt.setVisualOnly(!terrain);
            player.level().addFreshEntity(bolt);
        }
        if (player.level() instanceof ServerLevel level) {
            // Lightning scorches its strike point (sand ->
            // glass, natural ground blackens) + may ignite
            // flammables there. Gated inside both helpers.
            com.omni.power.UltDestruction.lightningScorch(
                    level, hit, 6);
            com.omni.power.EmberFire.igniteAround(
                    level, player, hit, 1.8);
            Fx.flash(level, hit.add(0, 0.6, 0), 0x2EA6FF, tier);
            Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, hit,
                    Fx.n(80, tier), 0.9, 0.2);
            Fx.burst(level, ParticleTypes.END_ROD, hit, Fx.n(26, tier), 0.5, 0.1);
            Fx.burst(level, Fx.dust(0x9BE7FF, 1.9f), hit, Fx.n(30, tier), 0.7, 0.12);
            // Small purple accent (minority of the sparks).
            Fx.burst(level, Fx.dust(0xA855F7, 1.5f), hit, Fx.n(9, tier), 0.8, 0.11);
            double r = 3.6 * Fx.sizeMul(tier);
            Fx.expandingRing(level, ParticleTypes.ELECTRIC_SPARK,
                    hit.add(0, -0.2, 0), 0.5, r, 7, 1);
            Fx.schedule(level, 2, () -> Fx.expandingRing(level,
                    Fx.dust(0x2EA6FF, 1.7f), hit.add(0, 0.5, 0),
                    0.4, r * 0.75, 6, 1));
            // Electricity crawling outward along the ground.
            Fx.branches(level, ParticleTypes.ELECTRIC_SPARK,
                    hit.add(0, -0.15, 0), r * 1.25, 7);
            Fx.branches(level, Fx.dust(0x9BE7FF, 1.5f),
                    hit.add(0, 0.05, 0), r * 0.9, 5);
            Fx.branches(level, Fx.dust(0xA855F7, 1.3f),
                    hit.add(0, 0.08, 0), r * 0.65, 2);
            // Sparks crackling up the bolt column.
            Fx.repeat(level, 2, 7, step -> Fx.burst(level,
                    ParticleTypes.ELECTRIC_SPARK,
                    hit.add(0, 1 + step * 1.3, 0), Fx.n(14, tier), 0.6, 0.07));
            Fx.afterglow(level, ParticleTypes.ELECTRIC_SPARK,
                    hit.add(0, -0.3, 0), 2.2, 45, Fx.n(3, tier));
        }
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - tier 0. Sky flash + shake for the caster.
            new Ability("Lightning Strike", 12f, 0, "Call lightning down where you are looking.", CastType.SKY, (player, scale, powerTier) -> {
                int tier = Fx.tier(powerTier);
                strike(player, AbilityUtil.strikePoint(player, 32), tier);
                Fx.shake(player, 0.55f, 3f, 8);
                // Bonus ability damage on top of the bolt itself.
                LivingEntity target = AbilityUtil.targetEntity(player, 32);
                // Suited Battle player absorbs the strike as
                // charge instead of damage (deduped with the
                // bolt entity hit in ModEvents).
                if (target != null && !com.omni.power.armor
                        .SuitCharge.absorbLightning(player, target,
                                com.omni.power.armor.SuitPowerMath
                                        .LIGHTNING_CHARGE)) {
                    AbilityUtil.hurt(player, target, 2.5f * scale);
                }
            }),
            // Slot 1 - tier 15. THUNDER WEAPON THROW
            // (v3.5.0): throws the item in your main hand
            // wrapped in thunder (empty hand = summoned
            // thunder axe). Cast again = free recall.
            new Ability("Thunder Weapon Throw", 15f, 15, "Throw your held weapon in thunder: smashes blocks and enemies, then returns to your hand. Empty hand summons a thunder axe. Cast again to recall.", CastType.THROW, (player, scale, powerTier) -> {
                if (!com.omni.power.ThunderWeapon.throwHeld(player, scale, powerTier)) {
                    com.omni.event.OmniLogic.refundLastCost(player);
                }
            }),
            // Slot 2 - tier 35. Lightning that jumps enemy to enemy.
            new Ability("Chain Lightning", 20f, 35, "Lightning arcs from enemy to enemy.", CastType.PUSH, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                LivingEntity first = AbilityUtil.targetEntity(player, 28);
                if (first == null) {
                    strike(player, AbilityUtil.groundSnap(player, AbilityUtil.targetBlock(player, 28), 24), tier);
                    return;
                }
                java.util.Set<LivingEntity> hit = new java.util.HashSet<>();
                LivingEntity current = first;
                Vec3 from = player.position().add(0, 1.4, 0);
                int jumps = 4 + tier / 3;
                for (int jump = 0; jump < jumps && current != null; jump++) {
                    LivingEntity target = current;
                    Vec3 to = target.position().add(0, 1.0, 0);
                    Vec3 start = from;
                    int delay = jump * 3;
                    float dmg = (float) (7.5f * scale * Math.pow(0.8, jump));
                    Fx.schedule(level, delay, () -> {
                        // Jagged arc: 3 segments with random offsets.
                        Vec3 prev = start;
                        for (int seg = 1; seg <= 3; seg++) {
                            Vec3 point = start.lerp(to, seg / 3.0).add(
                                    seg == 3 ? Vec3.ZERO : new Vec3(
                                            (Math.random() - 0.5) * 0.9,
                                            (Math.random() - 0.5) * 0.9,
                                            (Math.random() - 0.5) * 0.9));
                            Fx.thickLine(level, ParticleTypes.ELECTRIC_SPARK,
                                    Fx.dust(0x9BE7FF, 1.7f), prev, point);
                            prev = point;
                        }
                        Fx.flash(level, to, 0x2EA6FF, tier);
                        Fx.burst(level, Fx.dust(0xA855F7, 1.4f), to,
                                Fx.n(8, tier), 0.5, 0.1);
                        Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, to,
                                Fx.n(45, tier), 0.55, 0.15);
                        Fx.expandingRing(level, ParticleTypes.ELECTRIC_SPARK,
                                target.position().add(0, 0.2, 0), 0.3, 1.7, 5, 1);
                        Fx.soundAt(level, to, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7f, 1.7f);
                        if (target.isAlive() && !com.omni.power
                                .armor.SuitCharge.absorbLightning(
                                        player, target,
                                        com.omni.power.armor
                                                .SuitPowerMath
                                                .LIGHTNING_CHARGE)) {
                            AbilityUtil.hurt(player, target, dmg);
                        }
                        // Scorch chain (dev12): each jump
                        // scorches the ground under its target
                        // (small, gated, natural surface only).
                        com.omni.power.UltDestruction
                                .lightningScorch(level,
                                        target.position()
                                                .add(0, 0.2, 0), 3);
                    });
                    hit.add(current);
                    from = to;
                    LivingEntity next = null;
                    double best = 64;
                    for (LivingEntity e : AbilityUtil.nearby(player, current.position(), 8)) {
                        if (hit.contains(e)) continue;
                        double d = e.distanceToSqr(current);
                        if (d < best) { best = d; next = e; }
                    }
                    current = next;
                }
                Fx.shake(player, 0.4f, 3f, 8);
            }),
            // Slot 3 - tier 60. STORM FLY (dev12,
            // replaces Thunder Dash): thunder launch to a
            // low hover ~8 blocks above the ground, 12s
            // flight, ARCHEART controls (WASD/Jump hover,
            // Sprint surge toward aim - aim up climbs,
            // Sneak descend/land). Recast ends early free
            // (OmniLogic toggle). violent=false: mobility,
            // usable in Normal mode like the old dash.
            // 18s cooldown (Ability exception), 20 stamina
            // upfront + drain (power/StormFly).
            new Ability("Storm Fly", 20f, 60, "Launch to a storm hover ~8 blocks up for 12s. Sprint = surge toward aim, Sneak = descend. Recast ends it.", CastType.SPIN, false, (player, scale, powerTier) -> {
                if (!com.omni.power.StormFly.start(player, powerTier)) {
                    com.omni.event.OmniLogic.refundLastCost(player);
                }
            }),
            // Slot 4 - tier 85. ULT: charge-up (sparks gather, sky
            // crackles), then a storm of staggered strikes + spark rain
            // + branching ground electricity + repeated shake.
            new Ability("Tempest", 40f, 85, "Summon a storm of lightning strikes around a point. Ult: destroys blocks.", CastType.SKY, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                BlockPos center = AbilityUtil.groundSnap(player, AbilityUtil.targetBlock(player, 32), 28);
                Fx.charge(player, ParticleTypes.ELECTRIC_SPARK,
                        Fx.dust(0x2EA6FF, 1.8f), 8, 3.4 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.5f, 1.9f);
                Fx.schedule(level, 8, () -> {
                    if (!player.isAlive()) return;
                    strike(player, center, tier);
                    // LOGICAL destruction: lightning only breaks
                    // ground where a bolt actually strikes - a
                    // shallow crater at each strike point on the
                    // surface, nothing between strikes. ONE
                    // shared budget for the whole storm (dev12).
                    int[] budget = {com.omni.power.UltDestruction
                            .TEMPEST_TOTAL_CAP};
                    var main = com.omni.power.UltDestruction
                            .TEMPEST_MAIN;
                    budget[0] -= com.omni.power.UltDestruction
                            .destroyEllipsoid(level,
                                    center.getCenter(),
                                    new com.omni.power.UltDestruction
                                            .Shape(main.rx(), main.ry(),
                                                    Math.min(main.cap(),
                                                            budget[0]),
                                                    main.hardnessBonus()),
                                    0x2EA6FF, true);
                    Fx.shake(player, 1.3f, 5f, 14);
                    int extra = 14 + tier; // capstone: bigger storm
                    for (int i = 0; i < extra; i++) {
                        int dx = ThreadLocalRandom.current().nextInt(-7, 8);
                        int dz = ThreadLocalRandom.current().nextInt(-7, 8);
                        // Bolt lands on the actual ground surface
                        // there (not floating at centre height).
                        BlockPos at = groundSurface(level,
                                center.getX() + dx, center.getZ() + dz,
                                center.getY());
                        Fx.schedule(level, 3 + i * 3, () -> {
                            strike(player, at, tier);
                            var extraShape = com.omni.power
                                    .UltDestruction.TEMPEST_EXTRA;
                            if (budget[0] > 0) {
                                budget[0] -= com.omni.power
                                        .UltDestruction
                                        .destroyEllipsoid(level,
                                                at.getCenter(),
                                                new com.omni.power
                                                        .UltDestruction
                                                        .Shape(
                                                        extraShape.rx(),
                                                        extraShape.ry(),
                                                        Math.min(
                                                                extraShape.cap(),
                                                                budget[0]),
                                                        extraShape
                                                                .hardnessBonus()),
                                                0x2EA6FF, true);
                            }
                            Fx.shake(player, 0.45f, 2f, 7);
                        });
                    }
                    // Dense rain of sparks over the whole storm area.
                    Fx.repeat(level, 2, 18, step -> {
                        for (int i = 0; i < Fx.n(10, tier); i++) {
                            double x = center.getX() + ThreadLocalRandom.current().nextDouble(-8, 8);
                            double z = center.getZ() + ThreadLocalRandom.current().nextDouble(-8, 8);
                            com.omni.power.Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, new net.minecraft.world.phys.Vec3(x, center.getY() + 6, z), 2, 0.2, 0.03);
                        }
                    });
                    // Ground electricity web across the storm area.
                    Fx.schedule(level, 10, () -> Fx.branches(level,
                            ParticleTypes.ELECTRIC_SPARK,
                            center.getCenter().add(0, 0.2, 0), 8.5, 10));
                    Fx.afterglow(level, ParticleTypes.ELECTRIC_SPARK,
                            center.getCenter(), 7.0, 70, Fx.n(6, tier));
                    // Small purple accent embers in the storm.
                    Fx.afterglow(level, Fx.dust(0xA855F7, 1.4f),
                            center.getCenter(), 5.0, 60, Fx.n(2, tier));
                    for (LivingEntity e : AbilityUtil.nearby(player, center.getCenter(), 9)) {
                        // Suited players absorb +300 instead
                        // (dedupe stops multi-bolt farm).
                        if (!com.omni.power.armor.SuitCharge
                                .absorbLightning(player, e,
                                        com.omni.power.armor
                                                .SuitPowerMath
                                                .LIGHTNING_CHARGE)) {
                            AbilityUtil.hurt(player, e, 7f * scale);
                        }
                    }
                });
            })
        );
    }
}
