package com.omni.power;

import com.omni.registry.ModSounds;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Void Grasp grab-and-throw (v2.2.0, server-side manager).
 *
 * Cast 1: void tendrils GRAB targets and hold them suspended in
 * front of you, following your look. Cast again (R) to THROW them
 * where you aim. If the hold timer ends they auto-throw.
 * Sneak + cast = MASS GRAB: a whole cluster around you (cap by
 * tier, perf-capped for large servers).
 *
 * Players can be grabbed (PvP) but break free after 3 seconds.
 * Bosses / huge mobs are immune. All server-authoritative; the
 * only per-tick work is steering entities someone is holding.
 */
public final class VoidGrab {
    private VoidGrab() {}

    private static final class Grab {
        final ServerPlayer caster;
        final List<LivingEntity> held = new ArrayList<>();
        final Map<UUID, Long> grabbedAt = new HashMap<>();
        final boolean mass;
        final float scale;
        final long expiryTick;
        Grab(ServerPlayer caster, boolean mass, float scale, long now) {
            this.caster = caster;
            this.mass = mass;
            this.scale = scale;
            this.expiryTick = now + 120; // 6s hold
        }
    }

    private static final Map<UUID, Grab> GRABS = new HashMap<>();

    /** Thrown entities watched for ult impact (v2.8.0):
     *  entity id -> [expiryTick, mass?1:0]. On landing/wall hit
     *  the impact destroys blocks (UltDestruction). */
    private static final Map<UUID, long[]> IMPACT_WATCH = new HashMap<>();
    private static final Map<UUID, LivingEntity> IMPACT_ENTITIES = new HashMap<>();
    /** Shared terrain budget per throw (dev12): every body
     *  from one cast draws from the same VOID_TOTAL_CAP, so
     *  a 24-body mass grab cannot crater 24 full craters. */
    private static final Map<UUID, int[]> IMPACT_BUDGET =
            new HashMap<>();
    private static final Set<UUID> HELD_IDS = new HashSet<>();

    public static boolean isHolding(ServerPlayer player) {
        return GRABS.containsKey(player.getUUID());
    }

    private static boolean grabbable(ServerPlayer caster, LivingEntity e) {
        if (e == caster || !e.isAlive() || HELD_IDS.contains(e.getUUID())) return false;
        if (e.level() != caster.level()) return false;
        EntityType<?> t = e.getType();
        // Bosses / huge mobs shrug it off.
        if (t == EntityType.ENDER_DRAGON || t == EntityType.WITHER
                || t == EntityType.WARDEN || t == EntityType.ELDER_GUARDIAN
                || t == EntityType.ARMOR_STAND) return false;
        if (e.getBbWidth() > 2.2f || e.getMaxHealth() > 150f) return false;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        return true;
    }

    /** Boss/huge target that gets the partial rift effect. */
    private static boolean bossPartial(ServerPlayer caster, LivingEntity e) {
        if (e == caster || !e.isAlive() || e.level() != caster.level()) return false;
        if (e instanceof Player) return false;
        EntityType<?> t = e.getType();
        return t == EntityType.ENDER_DRAGON || t == EntityType.WITHER
                || t == EntityType.WARDEN || t == EntityType.ELDER_GUARDIAN
                || e.getBbWidth() > 2.2f || e.getMaxHealth() > 150f;
    }

    /** Cast entry (stamina already paid by OmniLogic; refunded on whiff). */
    public static void cast(ServerPlayer player, float scale, int powerTier,
                            float paidCost) {
        if (!(player.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        boolean mass = player.isShiftKeyDown();
        List<LivingEntity> targets = new ArrayList<>();
        java.util.List<LivingEntity> bosses = new ArrayList<>();
        if (mass) {
            double radius = 16;
            for (LivingEntity e : AbilityUtil.nearby(player, player.position(), radius)) {
                if (grabbable(player, e)) targets.add(e);
                else if (bossPartial(player, e)) bosses.add(e);
            }
            targets.sort((a, b) -> Double.compare(
                    a.distanceToSqr(player), b.distanceToSqr(player)));
            int cap = OmniData.massGrabCap();
            if (targets.size() > cap) targets = new ArrayList<>(targets.subList(0, cap));
        } else {
            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getLookAngle();
            for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 18)) {
                Vec3 to = e.getEyePosition().subtract(eye).normalize();
                if (to.dot(look) <= 0.65) continue;
                if (grabbable(player, e)) targets.add(e);
                else if (bossPartial(player, e)) bosses.add(e);
            }
            targets.sort((a, b) -> Double.compare(
                    a.distanceToSqr(player), b.distanceToSqr(player)));
            int cap = OmniData.grabCap();
            if (targets.size() > cap) targets = new ArrayList<>(targets.subList(0, cap));
        }
        // Bosses/huge mobs: cannot be held, but the rift still
        // drags + slows + crushes them (partial effect, v3.3).
        for (LivingEntity boss : bosses) {
            Vec3 pull = player.position().add(0, 1, 0)
                    .subtract(boss.position()).normalize().scale(0.38);
            boss.setDeltaMovement(boss.getDeltaMovement()
                    .add(pull.x, 0.18, pull.z));
            boss.hurtMarked = true;
            boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,
                    70, 2));
            AbilityUtil.hurt(player, boss, 13f * scale);
            if (player.level() instanceof ServerLevel bl) {
                Fx.burst(bl, ParticleTypes.PORTAL,
                        boss.position().add(0, boss.getBbHeight() * 0.6, 0),
                        40, 1.0, 0.18);
            }
        }
        if (targets.isEmpty()) {
            if (!bosses.isEmpty()) {
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_AMBIENT, 1.0f, 0.5f);
                player.displayClientMessage(Component.literal(
                        "\uD83C\uDF00 The boss resists the grasp - dragged + slowed!")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                OmniCapability.get(player).ifPresent(d ->
                        d.grabCooldownEnd = player.level().getGameTime()
                                + OmniData.GRAB_COOLDOWN_TICKS);
                return;
            }
            // Whiff: refund stamina, no cooldown.
            OmniCapability.get(player).ifPresent(d -> d.stamina =
                    Math.min(d.maxStamina(), d.stamina + paidCost));
            player.displayClientMessage(Component.literal(mass
                    ? "Void Grasp: nothing to grab nearby!"
                    : "Void Grasp: aim at a target to grab it!")
                    .withStyle(ChatFormatting.RED), true);
            AbilityUtil.sound(player, ModSounds.POWER_DENY.get(), 0.6f, 0.6f);
            return;
        }
        Grab grab = new Grab(player, mass, scale, now);
        for (LivingEntity e : targets) {
            grab.held.add(e);
            grab.grabbedAt.put(e.getUUID(), now);
            HELD_IDS.add(e.getUUID());
            e.setNoGravity(true);
            e.fallDistance = 0;
            if (e instanceof Player victim) {
                victim.displayClientMessage(Component.literal(
                        "🌀 Caught by Void Grasp! You break free in 3s...")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
        }
        GRABS.put(player.getUUID(), grab);
        // Hold pose: tendril grip frame frozen until the
        // throw cast replaces it.
        com.omni.network.ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor
                        .TRACKING_ENTITY_AND_SELF.with(() -> player),
                new com.omni.network.CastAnimPacket(player.getId(),
                        com.omni.power.CastType.PULL,
                        "Void Grasp", -1));
        int tier = Fx.tier(powerTier);
        Fx.charge(player, ParticleTypes.PORTAL, Fx.dust(0x9B5DE5, 1.9f),
                6, 3.0 * Fx.sizeMul(tier));
        Fx.flash(level, player.position().add(0, 1.2, 0), 0x9B5DE5, tier);
        // Ground rift: dark crack ring pulling inward.
        Fx.expandingRing(level, Fx.dust(0x14041F, 2.0f),
                player.position().add(0, 0.15, 0), 3.4, 0.6, 10, 1);
        Fx.expandingRing(level, Fx.dust(0x9B5DE5, 1.8f),
                player.position().add(0, 0.3, 0), 0.6, 3.2, 10, 1);
        Fx.shake(player, 0.5f, 5f, 12);
        AbilityUtil.sound(player, SoundEvents.ENDERMAN_AMBIENT, 1.0f, 0.5f);
        AbilityUtil.sound(player, SoundEvents.EVOKER_CAST_SPELL, 0.9f, 0.7f);
        player.displayClientMessage(Component.literal(
                "🌀 Grabbed " + targets.size() + "! Cast again to THROW"
                        + (mass ? "" : "  (sneak+cast = mass grab)"))
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
    }

    /** R again while holding: throw everything where you look. Free. */
    public static void throwHeld(ServerPlayer player) {
        Grab grab = GRABS.remove(player.getUUID());
        if (grab == null) return;
        doThrow(grab, false);
    }

    private static void doThrow(Grab grab, boolean auto) {
        ServerPlayer player = grab.caster;
        Vec3 look = player.getLookAngle();
        double speed = grab.mass ? 2.6 : 3.0; // dev44 long range
        int[] budget = {UltDestruction.VOID_TOTAL_CAP};
        for (LivingEntity e : grab.held) {
            HELD_IDS.remove(e.getUUID());
            if (!e.isAlive()) continue;
            e.setNoGravity(false);
            e.fallDistance = 0;
            e.setDeltaMovement(look.x * speed,
                    Math.max(0.35, look.y * speed + 0.45), look.z * speed);
            e.hurtMarked = true;
            // Void crush on release; fall/impact adds the rest.
            // Balanced: no one-shot (see docs/BALANCE.md).
            AbilityUtil.hurt(player, e, (grab.mass ? 5f : 7f) * grab.scale);
            // ULT impact (v2.8.0): watch for landing, crater then.
            IMPACT_WATCH.put(e.getUUID(), new long[]{
                    player.level().getGameTime() + 70, grab.mass ? 1 : 0});
            IMPACT_ENTITIES.put(e.getUUID(), e);
            IMPACT_BUDGET.put(e.getUUID(), budget);
            if (player.level() instanceof ServerLevel level) {
                Fx.burst(level, ParticleTypes.PORTAL,
                        e.position().add(0, 1, 0), 18, 0.45, 0.12);
            }
        }
        grab.held.clear();
        OmniCapability.get(player).ifPresent(d ->
                d.grabCooldownEnd = player.level().getGameTime()
                        + OmniData.GRAB_COOLDOWN_TICKS);
        AbilityUtil.sound(player, SoundEvents.ENDER_DRAGON_FLAP, 1.1f, 0.8f);
        AbilityUtil.sound(player, SoundEvents.ENDERMAN_TELEPORT, 0.9f, 0.7f);
        if (player.level() instanceof ServerLevel level) {
            Fx.shake(player, 0.35f, 5f, 9);
            Fx.expandingRing(level, Fx.dust(0x9B5DE5, 1.8f),
                    player.position().add(0, 1.1, 0), 0.3, 2.6, 6, 1);
        }
        player.displayClientMessage(Component.literal(auto
                ? "🌀 Void Grasp auto-threw them!"
                : "🌀 THROWN!").withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    /** Drop everything gently (death/logout/dimension/power switch). */
    public static void release(ServerPlayer player) {
        Grab grab = GRABS.remove(player.getUUID());
        if (grab == null) return;
        for (LivingEntity e : grab.held) {
            HELD_IDS.remove(e.getUUID());
            if (e.isAlive()) {
                e.setNoGravity(false);
                e.fallDistance = 0;
                e.setDeltaMovement(0, -0.1, 0);
                e.hurtMarked = true;
            }
        }
        grab.held.clear();
    }

    /** Called once per server tick. Only active grabbers cost anything. */
    public static void tick() {
        // Ult throw impacts: crater where thrown targets land.
        if (!IMPACT_WATCH.isEmpty()) {
            List<UUID> done = new ArrayList<>();
            IMPACT_WATCH.forEach((id, watch) -> {
                LivingEntity e = IMPACT_ENTITIES.get(id);
                if (e == null || !e.isAlive()
                        || !(e.level() instanceof ServerLevel level)) {
                    done.add(id);
                    IMPACT_BUDGET.remove(id);
                    return;
                }
                long now = level.getGameTime();
                boolean landed = now > watch[0] - 62
                        && (e.onGround() || e.horizontalCollision);
                if (landed || now >= watch[0]) {
                    if (landed) {
                        // LOGICAL: crater only where the thrown
                        // body actually impacts, shallow like a
                        // body slam - not where it was grabbed.
                        // Draws from the cast's shared budget.
                        var shape = watch[1] == 1
                                ? UltDestruction.VOID_MASS
                                : UltDestruction.VOID_IMPACT;
                        int[] budget = IMPACT_BUDGET.get(id);
                        int left = budget == null
                                ? shape.cap() : budget[0];
                        if (left > 0) {
                            int broke = UltDestruction
                                    .destroyEllipsoid(level,
                                            e.position()
                                                    .add(0, 0.3, 0),
                                            new UltDestruction.Shape(
                                                    shape.rx(),
                                                    shape.ry(),
                                                    Math.min(shape.cap(),
                                                            left),
                                                    shape
                                                            .hardnessBonus()),
                                            0x9B5DE5, true);
                            if (budget != null) budget[0] -= broke;
                        }
                        Fx.burst(level, ParticleTypes.PORTAL,
                                e.position().add(0, 0.8, 0), 36, 0.8, 0.14);
                    }
                    done.add(id);
                    IMPACT_BUDGET.remove(id);
                }
            });
            done.forEach(id -> {
                IMPACT_WATCH.remove(id);
                IMPACT_ENTITIES.remove(id);
            });
        }
        if (GRABS.isEmpty()) return;
        long now = -1;
        List<UUID> finished = new ArrayList<>();
        for (Grab grab : GRABS.values()) {
            ServerPlayer player = grab.caster;
            if (!player.isAlive() || player.hasDisconnected()) {
                finished.add(player.getUUID());
                continue;
            }
            if (now < 0) now = player.level().getGameTime();
            final long tickNow = now;
            // Players struggle free after 3s.
            grab.held.removeIf(e -> {
                boolean drop = !e.isAlive() || e.level() != player.level()
                        || (e instanceof Player
                            && tickNow - grab.grabbedAt.getOrDefault(e.getUUID(), tickNow) >= 60);
                if (drop) {
                    HELD_IDS.remove(e.getUUID());
                    if (e.isAlive()) {
                        e.setNoGravity(false);
                        e.fallDistance = 0;
                        e.hurtMarked = true;
                        if (e instanceof Player victim) {
                            victim.displayClientMessage(Component.literal(
                                    "You broke free!").withStyle(ChatFormatting.GREEN), true);
                        }
                    }
                }
                return drop;
            });
            if (grab.held.isEmpty() || now >= grab.expiryTick) {
                finished.add(player.getUUID());
                if (!grab.held.isEmpty()) doThrow(grab, true);
                continue;
            }
            // Void crush: held targets take ticking damage.
            if (now % 20 == 0) {
                for (LivingEntity e : grab.held) {
                    AbilityUtil.hurt(player, e, 2.2f * grab.scale);
                    // Lifesteal: recover HP per grabbed enemy, capped.
                    player.heal(Math.min(0.35f, Math.max(0f, player.getMaxHealth() - player.getHealth())));
                }
            }
            // Hold cluster in front, following the caster's look.
            Vec3 look = player.getLookAngle();
            Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
            double dist = grab.mass ? 7.0 : 5.0;
            Vec3 base = player.getEyePosition().add(look.scale(dist)).add(0, 0.7, 0);
            int n = grab.held.size();
            for (int i = 0; i < n; i++) {
                LivingEntity e = grab.held.get(i);
                // Grid/arc offsets so a mass cluster doesn't stack.
                int cols = (int) Math.ceil(Math.sqrt(n));
                int row = i / cols, col = i % cols;
                Vec3 slot = base.add(side.scale((col - (cols - 1) / 2.0) * 1.5))
                        .add(0, row * 1.4 + Math.sin((now + i * 7) * 0.25) * 0.12, 0)
                        .add(look.scale((row % 2) * 0.8));
                Vec3 to = slot.subtract(e.position());
                // Velocity steering (works for players too, no teleport jitter).
                e.setDeltaMovement(e.getDeltaMovement().scale(0.45)
                        .add(to.scale(0.32)).add(0, 0.02, 0)); // damped spring, no jitter
                e.hurtMarked = true;
                e.fallDistance = 0;
                // Purple + black ROPE: strand from caster hand to the
                // target + rotating helix COILS wrapping its body,
                // tightening as the hold runs out. Staggered/light:
                // each target draws every 3 ticks (~12 particles).
                if ((now + i) % 3 == 0
                        && player.level() instanceof ServerLevel level) {
                    Vec3 hand = player.getEyePosition()
                            .add(look.scale(0.6)).add(0, -0.35, 0);
                    Vec3 chest = e.position().add(0, e.getBbHeight() * 0.6, 0);
                    // Rope strand: alternating purple / near-black beads.
                    double ropeLen = hand.distanceTo(chest);
                    int beads = Math.max(2, (int) (ropeLen / 0.55));
                    for (int b = 0; b <= beads; b++) {
                        Vec3 p = hand.lerp(chest, (double) b / beads);
                        com.omni.power.Fx.burst(level, b % 2 == 0
                                        ? Fx.dust(0x9B5DE5, 1.15f)
                                        : Fx.dust(0x14041F, 1.15f), new net.minecraft.world.phys.Vec3(p.x, p.y, p.z), 1, 0, 0);
                    }
                    // Helix coils: 2 turns around the body, rotating,
                    // radius tightens 0.85 -> 0.55 over the hold.
                    double holdFrac = 1.0 - Math.max(0,
                            grab.expiryTick - now) / 120.0;
                    double radius = (e.getBbWidth() * 0.5 + 0.38)
                            * (1.0 - 0.35 * holdFrac);
                    double height = Math.max(0.9, e.getBbHeight() * 0.85);
                    double phase = now * 0.55 + i * 1.7;
                    int points = 14;
                    for (int k = 0; k < points; k++) {
                        double t = (double) k / (points - 1);
                        double ang = phase + t * Math.PI * 4; // 2 turns
                        double cx = e.getX() + Math.cos(ang) * radius;
                        double cz = e.getZ() + Math.sin(ang) * radius;
                        double cy = e.getY() + 0.15 + t * height;
                        com.omni.power.Fx.burst(level, k % 2 == 0
                                        ? Fx.dust(0xC77DFF, 1.45f)
                                        : Fx.dust(0x14041F, 1.45f), new net.minecraft.world.phys.Vec3(cx, cy, cz), 1, 0, 0);
                    }
                }
            }
        }
        for (UUID id : finished) {
            Grab g = GRABS.remove(id);
            if (g != null && !g.held.isEmpty()) {
                // Caster vanished: drop gently.
                for (LivingEntity e : g.held) {
                    HELD_IDS.remove(e.getUUID());
                    if (e.isAlive()) { e.setNoGravity(false); e.fallDistance = 0; }
                }
            }
        }
    }
}
