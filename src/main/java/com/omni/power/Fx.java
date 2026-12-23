package com.omni.power;

import com.omni.capability.OmniData;
import com.omni.network.EmitterPacket;
import com.omni.network.ModNetwork;
import com.omni.network.ShakePacket;
import com.omni.particle.OmniParticleOptions;
import com.omni.registry.ModParticles;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Reusable visual effects for abilities. Everything here is server-side:
 * particles are spawned with {@link ServerLevel#sendParticles} so every
 * nearby player sees them, and timed effects (expanding rings, trails,
 * auras, travelling projectiles) run on the server tick via
 * {@link #tick()} (called from ModEvents).
 *
 * Coloured-dust calls (Fx.dust(...)) are automatically upgraded to the
 * custom client particle engine: additive glow sprites with a
 * white-hot -> power-colour -> dark gradient, simulated client-side
 * from one emitter packet (see docs/PARTICLES.md). Vanilla particle
 * types still spawn the vanilla way, for debris/flame texture.
 *
 * CUSTOM POWERS: use these helpers in your ability actions, e.g.
 *   Fx.ring(level, ParticleTypes.FLAME, player.position(), 3, 40);
 *   Fx.aura(player, ParticleTypes.ELECTRIC_SPARK, 100, 4, 6);
 * Abilities receive {@code mastery} (0..100): scale your particle
 * counts with {@code Fx.mul(Fx.tier(mastery))} so high mastery looks
 * visibly stronger (visual tier up every 10 mastery).
 * Keep particle counts moderate (hundreds max per ability).
 */
public final class Fx {
    private Fx() {}

    // ------------------------------------------------------------------
    // Scheduling: run a piece of effect code after N server ticks.
    // ------------------------------------------------------------------
    private record Scheduled(ServerLevel level, long runAt, Runnable action) {}

    private static final List<Scheduled> QUEUE = new ArrayList<>();

    /** Run {@code action} after {@code delayTicks} server ticks (20 = 1s). */
    public static void schedule(ServerLevel level, int delayTicks, Runnable action) {
        QUEUE.add(new Scheduled(level, level.getGameTime() + delayTicks, action));
    }

    /** Run {@code action} every {@code intervalTicks}, {@code times} times.
     *  The int passed is the step number, starting at 0. */
    public static void repeat(ServerLevel level, int intervalTicks, int times,
                              IntConsumer action) {
        for (int i = 0; i < times; i++) {
            int step = i;
            schedule(level, i * intervalTicks, () -> action.accept(step));
        }
    }

    /** Called every server tick from ModEvents. */
    public static void tick() {
        if (QUEUE.isEmpty()) return;
        Iterator<Scheduled> it = QUEUE.iterator();
        List<Runnable> due = new ArrayList<>();
        while (it.hasNext()) {
            Scheduled s = it.next();
            if (s.level.getGameTime() >= s.runAt) {
                due.add(s.action);
                it.remove();
            }
        }
        // Run after iterating: actions may schedule more effects.
        for (Runnable r : due) r.run();
    }

    // ------------------------------------------------------------------
    // Custom particle engine (client-simulated emitters)
    // ------------------------------------------------------------------

    /** Send an emitter to every player close enough to see it. */
    public static void emit(ServerLevel level, EmitterPacket packet) {
        for (ServerPlayer p : level.players()) {
            if (p.position().distanceToSqr(packet.x, packet.y, packet.z) < 48 * 48) {
                ModNetwork.CHANNEL.send(
                        PacketDistributor.PLAYER.with(() -> p), packet);
            }
        }
    }

    /** Full-control emitter. See docs/PARTICLES.md for every parameter. */
    public static void emit(ServerLevel level, int kind, int sprite, Vec3 pos,
            Vec3 dir, int colorStart, int colorEnd, int count, float radius,
            float speed, float size, int lifetime, int gravityMode,
            float gravity, float drag, float roll, float alpha, float aux) {
        emit(level, new EmitterPacket(kind, sprite, pos.x, pos.y, pos.z,
                dir.x, dir.y, dir.z, colorStart, colorEnd, count, radius,
                speed, size, lifetime, gravityMode, gravity, drag, roll,
                alpha, aux));
    }

    // Colour helpers: coherent language = white-hot core -> colour -> dark.
    static int rgbOf(DustParticleOptions d) {
        Vector3f c = d.getColor();
        return ((int) (c.x * 255) << 16) | ((int) (c.y * 255) << 8)
                | (int) (c.z * 255);
    }
    static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }
    static int hot(int rgb) { return mix(rgb, 0xFFFFFF, 0.38f); }
    static int dark(int rgb) { return mix(rgb, 0x0A0612, 0.62f); }

    /**
     * v2.5.0 pixel flames: vanilla FLAME / SMALL_FLAME / LAVA calls
     * are upgraded to the hand-made pixel-art flame sprite (swirling
     * teardrop, layered glow, white-cyan core, pink streaks, 4
     * flicker frames). Bigger + fewer than vanilla flames so each
     * one reads as a little pixel flame, same particle budget.
     */
    static boolean isFire(ParticleOptions type) {
        return type == ParticleTypes.FLAME
                || type == ParticleTypes.SMALL_FLAME
                || type == ParticleTypes.LAVA;
    }

    private static void flameEmit(ServerLevel level, int kind, Vec3 pos,
            Vec3 dir, int count, float radius, float speed, float size,
            int lifetime, float aux) {
        emit(level, kind, ModParticles.S_FLAME, pos, dir,
                0xFFFFFF, 0xFF9A5C, Math.max(1, count), radius, speed,
                size, lifetime, OmniParticleOptions.G_RISE, 0.0035f,
                0.92f, 0f, 0.97f, aux);
    }

    // ------------------------------------------------------------------
    // One-shot shapes
    // ------------------------------------------------------------------

    /** A puff of particles at a point. */
    public static void burst(ServerLevel level, ParticleOptions type, Vec3 pos,
                             int count, double spread, double speed) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.BURST, ModParticles.S_GLOW, pos, Vec3.ZERO,
                    hot(rgb), dark(rgb), count, (float) spread,
                    (float) Math.max(0.02, speed), 0.085f * d.getScale() + 0.035f,
                    26, OmniParticleOptions.G_NONE, 0f, 0.90f, 0f, 0.95f,
                    (float) (speed * 0.6));
            return;
        }
        if (type == ParticleTypes.LARGE_SMOKE) {
            emit(level, EmitterPacket.BURST, ModParticles.S_SMOKE, pos,
                    Vec3.ZERO, 0x3A3A42, 0x141418,
                    Math.max(1, count / 2), (float) spread,
                    (float) Math.max(0.01, speed * 0.6), 0.30f, 34,
                    OmniParticleOptions.G_RISE, 0.004f, 0.94f, 0.1f,
                    0.38f, 0.03f);
            return;
        }
        if (isFire(type)) {
            float size = type == ParticleTypes.LAVA ? 0.15f : 0.21f;
            flameEmit(level, EmitterPacket.BURST, pos, Vec3.ZERO,
                    Math.max(1, (int) (count * 0.65f)), (float) spread,
                    (float) Math.max(0.02, speed), size, 24,
                    (float) (speed * 0.7));
            return;
        }
        level.sendParticles(type, pos.x, pos.y, pos.z, count,
                spread, spread, spread, speed);
    }

    /** Flat ring of particles around a point (in the XZ plane). */
    public static void ring(ServerLevel level, ParticleOptions type, Vec3 center,
                            double radius, int points) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.RING, ModParticles.S_GLOW, center, Vec3.ZERO,
                    hot(rgb), dark(rgb), points, (float) radius, 0.03f,
                    0.13f, 22, OmniParticleOptions.G_NONE, 0f, 0.94f, 0f, 0.9f, 0.01f);
            return;
        }
        if (isFire(type)) {
            flameEmit(level, EmitterPacket.RING, center, Vec3.ZERO,
                    Math.max(6, (int) (points * 0.7f)), (float) radius,
                    0.02f, 0.23f, 26, 0.03f);
            return;
        }
        for (int i = 0; i < points; i++) {
            double a = (Math.PI * 2 * i) / points;
            level.sendParticles(type,
                    center.x + Math.cos(a) * radius, center.y,
                    center.z + Math.sin(a) * radius, 1, 0, 0, 0, 0.0);
        }
    }

    /** Ring that grows from {@code fromRadius} to {@code toRadius} over time. */
    public static void expandingRing(ServerLevel level, ParticleOptions type,
                                     Vec3 center, double fromRadius, double toRadius,
                                     int steps, int intervalTicks) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            int life = Math.max(8, steps * intervalTicks + 6);
            float expand = (float) ((toRadius - fromRadius) / Math.max(1, life));
            // two glow wavefronts (a billboard ring sprite reads as a
            // giant disc, so the ring is drawn with points instead)
            emit(level, EmitterPacket.RING, ModParticles.S_GLOW, center, Vec3.ZERO,
                    hot(rgb), dark(rgb), Math.max(28, (int) (toRadius * 11)),
                    (float) fromRadius, expand, 0.14f, life,
                    OmniParticleOptions.G_NONE, 0f, 0.985f, 0f, 0.95f, 0.015f);
            emit(level, EmitterPacket.RING, ModParticles.S_SPARK,
                    center.add(0, 0.18, 0), Vec3.ZERO, 0xFFFFFF, rgb,
                    Math.max(16, (int) (toRadius * 6)), (float) fromRadius,
                    expand * 1.04f, 0.12f, life, OmniParticleOptions.G_NONE,
                    0f, 0.985f, 0.3f, 0.9f, 0.03f);
            return;
        }
        if (isFire(type)) {
            int life = Math.max(10, steps * intervalTicks + 8);
            float expand = (float) ((toRadius - fromRadius) / Math.max(1, life));
            flameEmit(level, EmitterPacket.RING, center, Vec3.ZERO,
                    Math.max(20, (int) (toRadius * 9)), (float) fromRadius,
                    expand, 0.26f, life, 0.04f);
            return;
        }
        repeat(level, intervalTicks, steps, step -> {
            double r = fromRadius + (toRadius - fromRadius) * step / Math.max(1, steps - 1);
            ring(level, type, center, r, Math.max(12, (int) (r * 10)));
        });
    }

    /** Vertical spiral of particles rising around a point. */
    public static void spiral(ServerLevel level, ParticleOptions type, Vec3 base,
                              double radius, double height, int steps, int intervalTicks) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.SPIRAL, ModParticles.S_GLOW, base, Vec3.ZERO,
                    hot(rgb), dark(rgb), steps * 4, (float) radius,
                    (float) height, 0.13f, 34, OmniParticleOptions.G_RISE,
                    0.004f, 0.96f, 0f, 0.95f, 2f);
            return;
        }
        if (isFire(type)) {
            flameEmit(level, EmitterPacket.SPIRAL, base, Vec3.ZERO,
                    steps * 3, (float) radius, (float) height, 0.22f,
                    34, 2f);
            return;
        }
        repeat(level, intervalTicks, steps, step -> {
            double t = (double) step / Math.max(1, steps - 1);
            double a = t * Math.PI * 4; // two full turns
            level.sendParticles(type,
                    base.x + Math.cos(a) * radius, base.y + height * t,
                    base.z + Math.sin(a) * radius, 2, 0.05, 0.05, 0.05, 0.01);
            level.sendParticles(type,
                    base.x - Math.cos(a) * radius, base.y + height * t,
                    base.z - Math.sin(a) * radius, 2, 0.05, 0.05, 0.05, 0.01);
        });
    }

    /** Straight line of particles from A to B (tendrils, beams, trails). */
    public static void line(ServerLevel level, ParticleOptions type, Vec3 from, Vec3 to,
                            double spacing) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            Vec3 delta = to.subtract(from);
            emit(level, EmitterPacket.LINE, ModParticles.S_SPARK, from, delta,
                    hot(rgb), dark(rgb),
                    Math.max(3, (int) (delta.length() / spacing)),
                    0.06f, 0.008f, 0.14f, 18, OmniParticleOptions.G_NONE, 0f,
                    0.92f, 0.25f, 0.95f, 0f);
            return;
        }
        if (isFire(type)) {
            Vec3 delta = to.subtract(from);
            flameEmit(level, EmitterPacket.LINE, from, delta,
                    Math.max(3, (int) (delta.length() / spacing)),
                    0.08f, 0.01f, 0.22f, 20, 0f);
            return;
        }
        double dist = from.distanceTo(to);
        int points = Math.max(2, (int) (dist / spacing));
        for (int i = 0; i <= points; i++) {
            Vec3 p = from.lerp(to, (double) i / points);
            level.sendParticles(type, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.0);
        }
    }

    /** Radial lines bursting outward along the ground (cracks, shockwave spokes). */
    public static void spokes(ServerLevel level, ParticleOptions type, Vec3 center,
                              double length, int count) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.SPOKES, ModParticles.S_SPARK, center,
                    Vec3.ZERO, hot(rgb), dark(rgb), count * 14, (float) length,
                    0.05f, 0.14f, 26, OmniParticleOptions.G_NONE, 0f, 0.90f,
                    0.2f, 0.95f, count);
            return;
        }
        for (int i = 0; i < count; i++) {
            double a = (Math.PI * 2 * i) / count + 0.3;
            Vec3 end = center.add(Math.cos(a) * length, 0, Math.sin(a) * length);
            line(level, type, center, end, 0.45);
        }
    }

    /** Particles following an entity for a while (dash trails, buff auras). */
    public static void aura(ServerPlayer player, ParticleOptions type,
                            int durationTicks, int intervalTicks, int countPerPulse) {
        if (!(player.level() instanceof ServerLevel level)) return;
        repeat(level, intervalTicks, durationTicks / intervalTicks, step -> {
            if (!player.isAlive() || player.level() != level) return;
            burst(level, type, player.position().add(0, 1.0, 0),
                    countPerPulse, 0.45, 0.02);
        });
    }

    /** Sound at a position, heard by everyone nearby. */
    public static void soundAt(ServerLevel level, Vec3 pos, SoundEvent sound,
                               float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS,
                volume, pitch);
    }


    // ------------------------------------------------------------------
    // Mastery tiers + coloured dust
    // ------------------------------------------------------------------

    /** Visual tier 0..10 from mastery (tier up every 10 levels). */
    public static int tier(int mastery) { return OmniData.fxTier(mastery); }

    /**
     * Particle-count multiplier for a tier (v2.0.0 low-end pass):
     * 0.55x at tier 0, 1.75x at tier 10. Was 1.0x..4.5x - counts
     * cut ~45% early game and ~60% at M100; big sprites/rings keep
     * ults looking strong without particle spam.
     */
    public static float mul(int tier) { return 0.55f + tier * 0.12f; }

    /** Radius multiplier for a tier: 1.0x at tier 0, 1.6x at tier 10. */
    public static float sizeMul(int tier) { return 1f + tier * 0.06f; }

    /** Scale a particle count by tier. */
    public static int n(int base, int tier) {
        return Math.max(1, Math.round(base * mul(tier)));
    }

    /** Coloured dust particle (redstone-style). Size is clamped:
     *  big dust near the camera renders as giant squares. */
    public static DustParticleOptions dust(int rgb, float size) {
        size = Math.min(size, 1.0f);
        return new DustParticleOptions(new Vector3f(
                ((rgb >> 16) & 0xFF) / 255f,
                ((rgb >> 8) & 0xFF) / 255f,
                (rgb & 0xFF) / 255f), size);
    }

    /** Bright impact flash: big coloured dust + white sparkles. */
    public static void flash(ServerLevel level, Vec3 pos, int rgb, int tier) {
        emit(level, EmitterPacket.BURST, ModParticles.S_GLOW, pos, Vec3.ZERO,
                0xFFFFFF, dark(rgb), n(22, tier), 0.35f, 0.10f, 0.19f, 20,
                OmniParticleOptions.G_NONE, 0f, 0.88f, 0f, 1f, 0.03f);
        emit(level, EmitterPacket.BURST, ModParticles.S_STAR, pos, Vec3.ZERO,
                0xFFFFFF, rgb, n(6, tier), 0.3f, 0.16f, 0.13f, 24,
                OmniParticleOptions.G_NONE, 0f, 0.90f, 0.5f, 1f, 0.02f);
        burst(level, ParticleTypes.END_ROD, pos, n(8, tier), 0.5, 0.09);
    }

    /**
     * Charge-up: particles stream INWARD from a sphere around the
     * player and gather at their chest over {@code ticks} ticks.
     * Pair with a rising-pitch sound, then release the ability.
     */
    public static void charge(ServerPlayer player, ParticleOptions type,
                              ParticleOptions dustType, int ticks, double radius) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (dustType instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            Vec3 chest = player.position().add(0, 1.2, 0);
            // anticipation: motes spiral in and get swallowed by the core
            emit(level, EmitterPacket.GATHER, ModParticles.S_GLOW, chest, Vec3.ZERO,
                    rgb, 0xFFFFFF, 90, (float) radius, 0.10f, 0.13f,
                    ticks + 8, OmniParticleOptions.G_SWIRL, 0.055f, 0.94f,
                    0f, 0.95f, 2.4f);
            emit(level, EmitterPacket.SPHERE, ModParticles.S_STAR, chest, Vec3.ZERO,
                    0xFFFFFF, rgb, 14, 0.35f, 0.01f, 0.16f, ticks + 4,
                    OmniParticleOptions.G_ATTRACT, 0.02f, 0.90f, 0.6f, 1f, 0f);
        }
        repeat(level, 1, ticks, step -> {
            if (!player.isAlive()) return;
            Vec3 chest = player.position().add(0, 1.2, 0);
            double shrink = 1.0 - 0.75 * step / Math.max(1, ticks - 1);
            for (int i = 0; i < 10; i++) {
                double a = Math.random() * Math.PI * 2;
                double y = (Math.random() - 0.5) * 2.2;
                Vec3 from = chest.add(Math.cos(a) * radius * shrink, y,
                        Math.sin(a) * radius * shrink);
                // velocity points inward so particles visibly get sucked in
                Vec3 vel = chest.subtract(from).normalize().scale(0.22);
                if (i % 2 == 0 && isFire(type)) {
                    burst(level, type, from, 1, 0.05, 0.01);
                } else {
                    level.sendParticles(i % 2 == 0 ? type : dustType,
                            from.x, from.y, from.z, 0, vel.x, vel.y, vel.z, 1.0);
                }
            }
            burst(level, dustType, chest, 3, 0.15, 0.01);
        });
    }

    /** Multi-arm swirling vortex rising around a point (void/fire/storm). */
    public static void vortex(ServerLevel level, ParticleOptions type,
                              ParticleOptions dustType, Vec3 base,
                              double radius, double height, int arms, int steps) {
        if (dustType instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.VORTEX, ModParticles.S_GLOW,
                    base.add(0, height * 0.4, 0), Vec3.ZERO, hot(rgb), dark(rgb),
                    steps * arms * 3, (float) radius, 0.16f, 0.13f, 40,
                    OmniParticleOptions.G_SWIRL, 0.028f, 0.96f, 0f, 0.95f,
                    (float) height);
        }
        repeat(level, 1, steps, step -> {
            double t = (double) step / Math.max(1, steps - 1);
            double spin = t * Math.PI * 6; // three full turns
            for (int arm = 0; arm < arms; arm++) {
                double a = spin + arm * (Math.PI * 2 / arms);
                double r = radius * (1.0 - 0.45 * t);
                Vec3 vp = new Vec3(base.x + Math.cos(a) * r,
                        base.y + height * t, base.z + Math.sin(a) * r);
                if (arm % 2 == 0 && isFire(type)) {
                    burst(level, type, vp, 2, 0.06, 0.01);
                } else {
                    level.sendParticles(arm % 2 == 0 ? type : dustType,
                            vp.x, vp.y, vp.z, 2, 0.04, 0.04, 0.04, 0.01);
                }
            }
        });
    }

    /**
     * Afterimage trail: leaves a fading particle silhouette of the
     * player at each position along a dash/blink for ~0.6s.
     */
    public static void afterimage(ServerPlayer player, ParticleOptions type,
                                  int durationTicks) {
        if (!(player.level() instanceof ServerLevel level)) return;
        repeat(level, 2, Math.max(1, durationTicks / 2), step -> {
            if (!player.isAlive()) return;
            Vec3 feet = player.position();
            if (type instanceof DustParticleOptions d) {
                int rgb = rgbOf(d);
                // ghost silhouette: soft column that fades where you were
                emit(level, EmitterPacket.COLUMN, ModParticles.S_GLOW,
                        feet.add(0, 0.1, 0), Vec3.ZERO, rgb, dark(rgb), 16,
                        0.30f, 0.008f, 0.22f, 16, OmniParticleOptions.G_NONE,
                        0f, 0.95f, 0f, 0.55f, 1.8f);
            } else {
                for (double y = 0.2; y <= 1.7; y += 0.35) {
                    level.sendParticles(type, feet.x, feet.y + y, feet.z,
                            2, 0.16, 0.05, 0.16, 0.0);
                }
            }
        });
    }

    /** Lingering ground ring (scorch / dust) that slowly fades out. */
    public static void lingerRing(ServerLevel level, ParticleOptions type,
                                  Vec3 center, double radius, int durationTicks) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.RING, ModParticles.S_SMOKE,
                    center.add(0, 0.3, 0), Vec3.ZERO, dark(rgb), 0x0A0612,
                    (int) (radius * 7), (float) radius, 0.012f, 0.32f,
                    durationTicks, OmniParticleOptions.G_RISE, 0.003f, 0.97f,
                    0.15f, 0.34f, 0.02f);
            emit(level, EmitterPacket.RING, ModParticles.S_GLOW, center, Vec3.ZERO,
                    rgb, dark(rgb), (int) (radius * 8), (float) radius, 0.008f,
                    0.12f, durationTicks, OmniParticleOptions.G_RISE, 0.004f,
                    0.97f, 0f, 0.8f, 0.03f);
            return;
        }
        if (isFire(type)) {
            flameEmit(level, EmitterPacket.RING, center, Vec3.ZERO,
                    Math.max(16, (int) (radius * 8)), (float) radius,
                    0.01f, 0.24f, durationTicks, 0.035f);
            return;
        }
        repeat(level, 4, durationTicks / 4, step -> {
            double fade = 1.0 - (double) step / Math.max(1, durationTicks / 4 - 1);
            ring(level, type, center, radius,
                    Math.max(8, (int) (radius * 9 * fade)));
        });
    }

    /** Rising afterglow embers/sparks over an area for a few seconds. */
    public static void afterglow(ServerLevel level, ParticleOptions type,
                                 Vec3 center, double radius, int durationTicks,
                                 int perPulse) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.BURST, ModParticles.S_GLOW,
                    center.add(0, 0.25, 0), Vec3.ZERO, hot(rgb), dark(rgb),
                    perPulse * durationTicks / 3, (float) radius, 0.015f,
                    0.11f, durationTicks, OmniParticleOptions.G_RISE, 0.006f,
                    0.97f, 0f, 0.9f, 0.05f);
            return;
        }
        if (isFire(type)) {
            flameEmit(level, EmitterPacket.BURST, center.add(0, 0.25, 0),
                    Vec3.ZERO, Math.max(4, perPulse * durationTicks / 4),
                    (float) radius, 0.015f, 0.21f, durationTicks, 0.06f);
            return;
        }
        repeat(level, 3, durationTicks / 3, step -> {
            for (int i = 0; i < perPulse; i++) {
                double a = Math.random() * Math.PI * 2;
                double r = Math.sqrt(Math.random()) * radius;
                level.sendParticles(type,
                        center.x + Math.cos(a) * r, center.y + 0.2,
                        center.z + Math.sin(a) * r,
                        1, 0.02, 0.06, 0.02, 0.02);
            }
        });
    }

    /** Jagged branching tendrils crawling along the ground (lightning). */
    public static void branches(ServerLevel level, ParticleOptions type,
                                Vec3 center, double length, int count) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.SPOKES, ModParticles.S_SPARK,
                    center.add(0, 0.08, 0), Vec3.ZERO, 0xFFFFFF, rgb,
                    count * 18, (float) length, 0.09f, 0.16f, 16,
                    OmniParticleOptions.G_NONE, 0f, 0.86f, 0.4f, 1f, count);
            return;
        }
        for (int i = 0; i < count; i++) {
            double a = (Math.PI * 2 * i) / count + Math.random() * 0.6;
            Vec3 pos = center;
            double stepLen = length / 6;
            for (int seg = 0; seg < 6; seg++) {
                a += (Math.random() - 0.5) * 0.9; // jagged turns
                Vec3 next = pos.add(Math.cos(a) * stepLen, 0, Math.sin(a) * stepLen);
                line(level, type, pos, next, 0.3);
                pos = next;
            }
        }
    }

    /** Thick tendril: three parallel lines (void grasp etc). */
    public static void thickLine(ServerLevel level, ParticleOptions type,
                                 ParticleOptions dustType, Vec3 from, Vec3 to) {
        line(level, type, from, to, 0.35);
        Vec3 side = to.subtract(from).cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() > 0.001) {
            side = side.normalize().scale(0.18);
            line(level, dustType, from.add(side), to.add(side), 0.4);
            line(level, dustType, from.subtract(side), to.subtract(side), 0.4);
        }
    }

    // ------------------------------------------------------------------
    // Screen shake / FOV kick (server decides, client renders)
    // ------------------------------------------------------------------

    /** Shake one player's camera. Intensity ~0.6 small, 2.0 huge. */
    public static void shake(ServerPlayer player, float intensityIn,
                             float fovKick, int durationTicks) {
        // Lighter shake (low-end / comfort pass): 60% strength.
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new ShakePacket(intensityIn * 0.6f, fovKick * 0.6f, durationTicks));
    }

    /** Shake every player near a point, weaker with distance. */
    public static void shakeNearby(ServerLevel level, Vec3 pos, double radius,
                                   float intensity, float fovKick, int durationTicks) {
        for (ServerPlayer p : level.players()) {
            double d = p.position().distanceTo(pos);
            if (d <= radius) {
                float fall = (float) (1.0 - 0.7 * d / radius);
                shake(p, intensity * fall, fovKick * fall, durationTicks);
            }
        }
    }

    // ------------------------------------------------------------------
    // Travelling projectile: a visible point of particles flying from the
    // player's eyes along their look direction. Calls onImpact with the
    // hit position (entity, block, or max range) so damage lands when
    // the visual does.
    // ------------------------------------------------------------------
    @FunctionalInterface
    public interface Impact {
        void hit(Vec3 pos, Entity entity); // entity may be null
    }

    public static void projectile(ServerPlayer player, ParticleOptions main,
                                  ParticleOptions trail, double speedPerTick,
                                  double maxDistance, int particlesPerStep,
                                  Impact onImpact) {
        projectile(player, main, trail, null, speedPerTick, maxDistance,
                particlesPerStep, onImpact);
    }

    /** Projectile with a spiral of coloured dust winding around its path. */
    public static void projectile(ServerPlayer player, ParticleOptions main,
                                  ParticleOptions trail, ParticleOptions spiralDust,
                                  double speedPerTick, double maxDistance,
                                  int particlesPerStep, Impact onImpact) {
        if (!(player.level() instanceof ServerLevel level)) return;
        Vec3 start = player.getEyePosition();
        Vec3 dir = player.getLookAngle().normalize();
        int steps = (int) Math.ceil(maxDistance / speedPerTick);
        boolean[] done = {false};
        repeat(level, 1, steps, step -> {
            if (done[0]) return;
            Vec3 pos = start.add(dir.scale((step + 1) * speedPerTick));
            // Continuous trail (v2.5.0): substep interpolation so fast
            // projectiles don't leave burst-then-gap dotted trails.
            Vec3 prev = start.add(dir.scale(step * speedPerTick));
            for (int sub = 1; sub <= 3; sub++) {
                Vec3 p = prev.lerp(pos, sub / 3.0);
                burst(level, main, p, Math.max(1, particlesPerStep / 2),
                        0.13, 0.01);
                if (trail != null && sub == 3) {
                    burst(level, trail, p, particlesPerStep / 2, 0.24, 0.01);
                }
            }
            if (spiralDust != null) {
                // two dust motes orbiting the flight path
                Vec3 side = dir.cross(new Vec3(0, 1, 0));
                if (side.lengthSqr() < 0.001) side = new Vec3(1, 0, 0);
                side = side.normalize();
                Vec3 up = side.cross(dir).normalize();
                double a = step * 1.4;
                Vec3 off = side.scale(Math.cos(a) * 0.42)
                        .add(up.scale(Math.sin(a) * 0.42));
                burst(level, spiralDust, pos.add(off), 2, 0.03, 0.0);
                burst(level, spiralDust, pos.subtract(off), 2, 0.03, 0.0);
            }

            // Hit an entity?
            for (Entity e : level.getEntities(player,
                    new net.minecraft.world.phys.AABB(pos, pos).inflate(0.9),
                    e -> e.isAlive() && e != player)) {
                done[0] = true;
                onImpact.hit(pos, e);
                return;
            }
            // Hit a block?
            net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(pos);
            if (!level.getBlockState(bp).isAir()
                    && level.getBlockState(bp).isSolidRender(level, bp)) {
                done[0] = true;
                onImpact.hit(pos, null);
                return;
            }
            // Reached max range.
            if (step == steps - 1) {
                done[0] = true;
                onImpact.hit(pos, null);
            }
        });
    }
}
