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
 * Abilities receive {@code powerTier} (always FULL_TIER):
 * scale particle counts with {@code Fx.tier(powerTier)}.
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
        if (QUEUE.size() > 4000) return; // hard cap, large-server safe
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
        // dev24 audit: one bad scheduled effect must never
        // crash the server tick for everyone.
        for (Runnable r : due) {
            try { r.run(); } catch (Throwable ignored) { }
        }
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
                    (float) Math.max(0.02, speed), 0.075f * d.getScale() + 0.055f,
                    28, OmniParticleOptions.G_NONE, 0f, 0.90f, 0f, 0.95f,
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
        // dev68: old vanilla path restored (respects the
        // client's particle setting); only fire is custom.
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
                    0.10f + 0.055f * d.getScale(), 24, OmniParticleOptions.G_NONE, 0f, 0.94f, 0f, 0.9f, 0.01f);
            return;
        }
        if (isFire(type)) {
            flameEmit(level, EmitterPacket.RING, center, Vec3.ZERO,
                    Math.max(6, (int) (points * 0.7f)), (float) radius,
                    0.02f, 0.23f, 26, 0.03f);
            return;
        }
        for (int i = 0; i < points; i++) {
            double a = i * Math.PI * 2 / Math.max(1, points);
            level.sendParticles(type,
                    center.x + Math.cos(a) * radius, center.y,
                    center.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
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
                    (float) fromRadius, expand,
                    0.11f + 0.05f * d.getScale(), life,
                    OmniParticleOptions.G_NONE, 0f, 0.985f, 0f, 0.95f, 0.015f);
            emit(level, EmitterPacket.RING, ModParticles.S_SPARK,
                    center.add(0, 0.18, 0), Vec3.ZERO, 0xFFFFFF, rgb,
                    Math.max(16, (int) (toRadius * 6)), (float) fromRadius,
                    expand * 1.04f, 0.10f + 0.04f * d.getScale(), life,
                    OmniParticleOptions.G_NONE,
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
                    (float) height, 0.11f + 0.05f * d.getScale(), 36,
                    OmniParticleOptions.G_RISE,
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
            burst(level, type, new Vec3(base.x + Math.cos(a) * radius,
                    base.y + height * t, base.z + Math.sin(a) * radius), 2, 0.05, 0.01);
            burst(level, type, new Vec3(base.x - Math.cos(a) * radius,
                    base.y + height * t, base.z - Math.sin(a) * radius), 2, 0.05, 0.01);
        });
    }

    /** Straight line of particles from A to B (tendrils, beams, trails). */
    public static void line(ServerLevel level, ParticleOptions type, Vec3 from, Vec3 to,
                            double spacing) {
        line(level, type, from, to, spacing, 30);
    }

    /** Line with explicit lifetime: continuous channels
     *  redraw every few ticks, so the default 30t life
     *  stacks into a shard cloud (dev32 thunder proof). */
    public static void line(ServerLevel level, ParticleOptions type, Vec3 from, Vec3 to,
                            double spacing, int lifetimeTicks) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            Vec3 delta = to.subtract(from);
            // Dev14 QA: beams faded to near-black by mid-life
            // (dark() 62% mix, 22t) and read as sparse white
            // streaks in daylight. Lines keep more of their
            // colour, live a little longer, slightly larger
            // sparks - same capped counts.
            emit(level, EmitterPacket.LINE, ModParticles.S_SPARK, from, delta,
                    hot(rgb), mix(rgb, 0x0A0612, 0.32f),
                    Math.max(3, (int) (delta.length() / spacing)),
                    0.06f, 0.008f, 0.14f + 0.07f * d.getScale(),
                    Math.max(2, Math.min(30, lifetimeTicks)),
                    OmniParticleOptions.G_NONE, 0f,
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
        Vec3 delta = to.subtract(from);
        int steps = Math.max(3, (int) (delta.length() / spacing));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            level.sendParticles(type, from.x + delta.x * t,
                    from.y + delta.y * t, from.z + delta.z * t,
                    1, 0.02, 0.02, 0.02, 0.01);
        }
    }

    /**
     * Small blue-white star motes tightly around a point
     * (dev21 Twin QA fix): the old Fx.burst glow dust
     * (scale 1.0-1.75, 28t life, re-emitted every 3t)
     * accumulated into huge white bubbles around the
     * head/torso. This helper hard-caps size/life/count
     * so charge/release/impact motes can never bubble:
     * size <=0.07, life <=14t, count <=16, no upward
     * bias, gentle attract so motes hug the palm.
     */
    public static void smallMotes(ServerLevel level, Vec3 pos,
            int count, float radius, float size, int lifetime,
            int rgbStart, int rgbEnd) {
        emit(level, EmitterPacket.BURST, ModParticles.S_STAR, pos,
                Vec3.ZERO, rgbStart, rgbEnd,
                Math.max(1, Math.min(16, count)),
                Math.max(0.01f, Math.min(0.45f, radius)),
                0.012f,
                Math.max(0.02f, Math.min(0.07f, size)),
                Math.max(3, Math.min(14, lifetime)),
                OmniParticleOptions.G_ATTRACT, 0.0015f, 0.92f,
                0.3f, 0.9f, 0f);
    }

    /**
     * One beam's geometry plan: ribbon half-widths, life,
     * and the sparse white mote count. Pure maths (no
     * world access) so TestOmni can pin the invariants.
     */
    public record BeamPlan(int moteCount, float sheathHalfWidth,
            float coreHalfWidth, float moteSize, int lifetimeTicks) {
        /** Particles spawned per beam (geometry is free). */
        public int total() { return moteCount; }
    }

    /**
     * Beam geometry maths (dev21 ribbon pass). Particle
     * sprites could not make a coherent tube: the glow
     * sprite's bright diameter is ~0.56x its size, so any
     * affordable spacing read as bubbly separated orbs,
     * and the first sprites were culled near the eye,
     * disconnecting the beam from the palm. The beam is
     * now ONE geometry packet (EmitterPacket.BEAM) drawn
     * client-side as crossed camera-facing ribbons
     * (client/BeamRenderer): deep-blue sheath + white
     * core, gradient alpha across the width and along
     * the length, palm flare so it visibly leaves the
     * gauntlet. Only sparse white motes remain particles.
     * Widths scale sqrt(thickness): Repulsor sheath
     * diameter 0.34, Twin merged 0.49 - huge without a
     * fat blob. Life 16t, full strength ~tick 2-9
     * (capture window 0.2-0.7s), gone by 0.8s.
     * Particle budget collapses: <=18 motes per beam
     * (Repulsor was 270, Twin 500).
     */
    public static BeamPlan beamPlan(double len,
                                    double thickness, int budget) {
        return beamPlan(len, thickness, budget, false);
    }

    /** Spiral (charged Twin merged) plan: fatter sheath
     *  and longer life than Repulsor - dev21 proof from
     *  directly behind showed the old 0.54-diameter,
     *  16t beam fully hidden behind the torso and gone
     *  before the capture frame. Full-charge merged
     *  sheath diameter ~0.69, life 32t (full strength
     *  to ~tick 21), spiral motes slightly larger stars.
     *  Repulsor plan unchanged. */
    public static BeamPlan beamPlan(double len,
                                    double thickness, int budget,
                                    boolean spiral) {
        double safeLen = Double.isFinite(len)
                ? Math.max(0.5, len) : 0.5;
        double safeThick = Double.isFinite(thickness)
                ? Math.max(0.5, Math.min(2.6, thickness)) : 1.0;
        float t = (float) Math.sqrt(safeThick);
        int motes = Math.min(clampCount(safeLen / 1.6, 4, 18),
                Math.max(0, budget));
        if (!spiral) {
            return new BeamPlan(motes, 0.17f * t, 0.075f * t,
                    0.052f * t, 16);
        }
        // Mote size cut loop3 (0.072 -> 0.058 x t: full
        // charge 0.092 quad, was 0.114) + client mote
        // angular cap; sheath/core widths unchanged so
        // the TP beam stays huge.
        return new BeamPlan(motes, 0.218f * t, 0.088f * t,
                0.058f * t, 32);
    }

    /** Beam plan with explicit lifetime (Twin side
     *  beams: plain look, merged-beam duration). */
    public static BeamPlan beamPlan(double len,
                                    double thickness, int budget,
                                    boolean spiral,
                                    int lifetimeTicks) {
        BeamPlan base = beamPlan(len, thickness, budget,
                spiral);
        int life = Math.max(4, Math.min(40, lifetimeTicks));
        return new BeamPlan(base.moteCount(),
                base.sheathHalfWidth(), base.coreHalfWidth(),
                base.moteSize(), life);
    }

    /**
     * Coherent repulsor beam (dev21 ribbon): one BEAM
     * geometry packet, palm to aim. Field mapping is
     * documented on EmitterPacket.BEAM. No impact flash:
     * callers add a small spread only.
     */
    public static void beam(ServerLevel level, Vec3 from, Vec3 to,
                            double thickness, int budget) {
        beam(level, from, to, thickness, budget, false);
    }

    /** Beam with optional spiral wrap (charged Twin
     *  merged beam): client draws helix strands around
     *  the sheath moving toward the target and arranges
     *  the white motes on the helix with axial flow.
     *  Repulsor stays plain/instant. */
    public static void beam(ServerLevel level, Vec3 from, Vec3 to,
                            double thickness, int budget,
                            boolean spiral) {
        beam(level, from, to, thickness, budget, spiral, -1);
    }

    /** Beam with explicit lifetime ticks (-1 = plan
     *  default: Repulsor 16t, spiral Twin 32t). */
    public static void beam(ServerLevel level, Vec3 from, Vec3 to,
                            double thickness, int budget,
                            boolean spiral, int lifetimeTicks) {
        Vec3 delta = to.subtract(from);
        BeamPlan plan = lifetimeTicks > 0
                ? beamPlan(delta.length(), thickness, budget,
                        spiral, lifetimeTicks)
                : beamPlan(delta.length(), thickness, budget,
                        spiral);
        int motes = spiral
                ? Math.min(32, plan.moteCount() * 2)
                : plan.moteCount();
        emit(level, EmitterPacket.BEAM, spiral ? 1 : 0, from, delta,
                0x0A7DFF, 0xFFFFFF, motes,
                plan.sheathHalfWidth(), 0f, plan.coreHalfWidth(),
                plan.lifetimeTicks(),
                OmniParticleOptions.G_NONE, 0f, 0f, 0f,
                spiral ? 0.98f : 0.9f, plan.moteSize());
    }

    private static int clampCount(double raw, int min, int max) {
        return Math.max(min, Math.min(max, (int) Math.round(raw)));
    }

    /** Allocate desired counts within budget: each layer
     *  gets its share of the budget (capped at desired),
     *  leftover goes to earlier layers first. Total never
     *  exceeds budget (unless desired already fits). */
    private static int[] budgetAlloc(int[] desired,
                                     double[] shares, int budget) {
        int total = 0;
        for (int d : desired) total += d;
        if (total <= budget) return desired;
        int[] out = new int[desired.length];
        int used = 0;
        for (int i = 0; i < desired.length; i++) {
            out[i] = Math.min(desired[i],
                    Math.max(1, (int) (budget * shares[i])));
            used += out[i];
        }
        for (int i = 0; i < desired.length && used < budget; i++) {
            int add = Math.min(desired[i] - out[i], budget - used);
            out[i] += add;
            used += add;
        }
        return out;
    }

    /** Per-step share of a total count (exact distribution
     *  over steps, no rounding loss). */
    private static int stepShare(int total, int steps, int step) {
        return (int) ((long) (step + 1) * total / steps)
                - (int) ((long) step * total / steps);
    }

    /**
     * Visible arcing missile trail (dev16, retuned after
     * proof): quadratic Bezier from -> control -> to
     * revealed segment by segment over flightTicks, bright
     * head + orange glow + dark smoke (daylight contrast).
     * Sizes small (glow 0.10, smoke 0.16, head 0.14 -
     * first proof 0.23/0.36/0.30 read as clustered orbs),
     * desired spacing glow 0.14 / smoke 0.30, counts
     * allocated from budget by share (glow 58% / smoke
     * 32% / head rest). Impact is the caller's job at
     * delayTicks + flightTicks.
     */
    public static void trailArc(ServerLevel level, Vec3 from,
                                Vec3 control, Vec3 to,
                                int delayTicks, int flightTicks,
                                int rgb, int budget) {
        int steps = Math.max(6, Math.min(16, flightTicks));
        // Sampled arc length for density/budget maths.
        double arcLen = 0;
        Vec3 prev = from;
        for (int i = 1; i <= 16; i++) {
            Vec3 p = bezier(from, control, to, i / 16.0);
            arcLen += p.distanceTo(prev);
            prev = p;
        }
        int[] counts = budgetAlloc(new int[] {
                clampCount(arcLen / 0.14, 12, 220),  // glow
                clampCount(arcLen / 0.30, 8, 120),   // smoke
                steps * 2},                          // head
                new double[] {0.58, 0.32, 0.10}, budget);
        for (int step = 0; step < steps; step++) {
            Vec3 a = bezier(from, control, to,
                    (double) step / steps);
            Vec3 b = bezier(from, control, to,
                    (double) (step + 1) / steps);
            int glowCount = stepShare(counts[0], steps, step);
            int smokeCount = stepShare(counts[1], steps, step);
            int headCount = stepShare(counts[2], steps, step);
            schedule(level, delayTicks + step, () -> {
                if (smokeCount > 0) {
                    emit(level, EmitterPacket.LINE,
                            ModParticles.S_SMOKE, a, b.subtract(a),
                            0x4A4A52, 0x1A1A1E, smokeCount,
                            0.05f, 0.004f, 0.16f, 30,
                            OmniParticleOptions.G_RISE, 0.004f,
                            0.94f, 0.2f, 0.45f, 0f);
                }
                if (glowCount > 0) {
                    emit(level, EmitterPacket.LINE,
                            ModParticles.S_GLOW, a, b.subtract(a),
                            rgb, mix(rgb, 0x0A0612, 0.25f), glowCount,
                            0.025f, 0.003f, 0.10f, 20,
                            OmniParticleOptions.G_NONE, 0f, 0.90f,
                            0f, 0.95f, 0f);
                }
                // Bright missile head at the segment end.
                if (headCount > 0) {
                    emit(level, EmitterPacket.BURST,
                            ModParticles.S_GLOW, b, Vec3.ZERO,
                            0xFFF3C4, rgb, headCount,
                            0.03f, 0.006f, 0.14f, 8,
                            OmniParticleOptions.G_NONE, 0f, 0.90f,
                            0f, 1.0f, 0f);
                }
            });
        }
    }

    private static Vec3 bezier(Vec3 a, Vec3 c, Vec3 b, double t) {
        double u = 1.0 - t;
        return a.scale(u * u).add(c.scale(2 * u * t))
                .add(b.scale(t * t));
    }

    /** Radial lines bursting outward along the ground (cracks, shockwave spokes). */
    public static void spokes(ServerLevel level, ParticleOptions type, Vec3 center,
                              double length, int count) {
        if (type instanceof DustParticleOptions d) {
            int rgb = rgbOf(d);
            emit(level, EmitterPacket.SPOKES, ModParticles.S_SPARK, center,
                    Vec3.ZERO, hot(rgb), dark(rgb), count * 14, (float) length,
                    0.05f, 0.11f + 0.05f * d.getScale(), 28,
                    OmniParticleOptions.G_NONE, 0f, 0.90f,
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
    // Tier tiers + coloured dust
    // ------------------------------------------------------------------

    /** Visual tier 0..10 from power tier (full = 10). */
    public static int tier(int powerTier) { return OmniData.fxTier(powerTier); }

    /**
     * Particle-count multiplier for a tier (v2.0.0 low-end pass):
     * 0.55x at tier 0, 1.75x at tier 10. Was 1.0x..4.5x - counts
     * cut ~45% early game and ~60% at M100; big sprites/rings keep
     * ults looking strong without particle spam.
     */
    public static float mul(int tier) {
        // Dev14: floor raised 0.55 -> 0.80 so slot-1 moves
        // at M0 read clearly in daylight; top end ~same
        // (1.80 vs 1.75 at tier 10), budget unchanged.
        return 0.80f + tier * 0.10f;
    }

    /** Radius multiplier for a tier: 1.0x at tier 0, 1.6x at tier 10. */
    public static float sizeMul(int tier) { return 1f + tier * 0.06f; }

    /** Scale a particle count by tier. */
    public static int n(int base, int tier) {
        return Math.max(1, Math.round(base * mul(tier)));
    }

    /** Coloured dust particle (redstone-style). Size is clamped:
     *  big dust near the camera renders as giant squares. */
    public static DustParticleOptions dust(int rgb, float size) {
        // Dev14 visibility fix: callers author dust sizes
        // 0.7-2.4 (big = ult/impact), but this cap silently
        // shrank EVERYTHING to 1.0 and the emitter size
        // formulas below then rendered ~0.12-block motes -
        // the "effects not visible" QA. Honour authored
        // size up to 2.2; counts/budget unchanged.
        size = Math.max(0.4f, Math.min(size, 2.2f));
        return new DustParticleOptions(new Vector3f(
                ((rgb >> 16) & 0xFF) / 255f,
                ((rgb >> 8) & 0xFF) / 255f,
                (rgb & 0xFF) / 255f), size);
    }

    /** Bright impact flash: big coloured dust + white sparkles. */
    /**
     * Impact spread (v3.2.0 owner: NO impact flash - just a
     * little particle spread on impact). Small coloured motes
     * drifting outward, no white flash/star burst.
     */
    public static void flash(ServerLevel level, Vec3 pos, int rgb, int tier) {
        emit(level, EmitterPacket.BURST, ModParticles.S_GLOW, pos, Vec3.ZERO,
                rgb, dark(rgb), n(14, tier), 0.5f, 0.06f, 0.15f, 18,
                OmniParticleOptions.G_NONE, 0f, 0.90f, 0f, 1f, 0.02f);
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
                    rgb, 0xFFFFFF, 90, (float) radius, 0.10f, 0.17f,
                    ticks + 8, OmniParticleOptions.G_SWIRL, 0.055f, 0.94f,
                    0f, 0.95f, 2.4f);
            emit(level, EmitterPacket.SPHERE, ModParticles.S_STAR, chest, Vec3.ZERO,
                    0xFFFFFF, rgb, 14, 0.35f, 0.01f, 0.20f, ticks + 4,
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
                    burst(level, i % 2 == 0 ? type : dustType, from, 1, 0.03, 0.03);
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
                    steps * arms * 3, (float) radius, 0.16f, 0.17f, 42,
                    OmniParticleOptions.G_SWIRL, 0.028f, 0.96f, 0f, 0.95f,
                    (float) height);
            return; // dev58: was double-emitting vortex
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
                    burst(level, arm % 2 == 0 ? type : dustType, vp, 2, 0.04, 0.01);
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
                    burst(level, type, new Vec3(feet.x, feet.y + y, feet.z), 2, 0.16, 0.01);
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
                burst(level, type, new Vec3(center.x + Math.cos(a) * r,
                        center.y + 0.2, center.z + Math.sin(a) * r), 1, 0.03, 0.02);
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

    /** Thunder-strike ground spread (owner dev22: the
     *  beautiful TEMPEST strike read, reused for Twin):
     *  electric-spark burst + end-rod core, expanding
     *  rings, jagged branches crawling outward, short
     *  afterglow. NO flash (owner rule), counts capped. */
    public static void thunderSpread(ServerLevel level, Vec3 pos,
                                     float scale) {
        float sc = Math.max(0.35f, Math.min(1.35f, scale));
        double r = 3.4 * sc;
        burst(level, ParticleTypes.ELECTRIC_SPARK, pos,
                Math.round(54 * sc), 0.8, 0.18);
        burst(level, ParticleTypes.END_ROD, pos,
                Math.round(16 * sc), 0.45, 0.08);
        burst(level, dust(0x9BE7FF, 1.5f), pos,
                Math.round(20 * sc), 0.65, 0.10);
        expandingRing(level, ParticleTypes.ELECTRIC_SPARK,
                pos.add(0, -0.12, 0), 0.45, r, 7, 1);
        schedule(level, 2, () -> expandingRing(level,
                dust(0x2EA6FF, 1.5f), pos.add(0, 0.28, 0),
                0.35, r * 0.72, 6, 1));
        branches(level, ParticleTypes.ELECTRIC_SPARK,
                pos.add(0, -0.08, 0), r * 1.2, 7);
        branches(level, dust(0x9BE7FF, 1.35f),
                pos.add(0, 0.04, 0), r * 0.88, 5);
        afterglow(level, ParticleTypes.ELECTRIC_SPARK,
                pos.add(0, -0.18, 0), 1.8 * sc, 34, 2);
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
