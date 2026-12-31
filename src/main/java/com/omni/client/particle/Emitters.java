package com.omni.client.particle;

import com.omni.network.EmitterPacket;
import com.omni.particle.OmniParticleOptions;
import com.omni.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.util.RandomSource;

import static com.omni.particle.OmniParticleOptions.*;

/**
 * Client-side emitter shapes: turns one EmitterPacket into particles.
 * Concepts adapted (not copied) from parametric shape tutorials:
 * circle/ring points via sin/cos, lines by interpolation, spirals by
 * angle+height steps, vortex/gather via attract+swirl gravity modes.
 *
 * Optimization (v2.0.0 low-end pass): global budget 1800, distance
 * culling at 48 blocks, per-packet clamp 260, behind-camera skip.
 * Counts are baked low in Fx.n - no settings needed, it just runs
 * smooth. Vanilla particle option still scales as a bonus.
 */
public final class Emitters {
    private static final double CULL_DIST_SQ = 48.0 * 48.0;
    private static final int MAX_PER_PACKET = 260;

    private Emitters() {}

    /** Vanilla particle option scaling, as before dev67. */
    static float quality(Minecraft mc) {
        return switch (mc.options.particles().get()) {
            case ALL -> 1.0f;
            case DECREASED -> 0.5f;
            case MINIMAL -> 0.2f;
        };
    }

    public static void spawn(EmitterPacket p) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        double ddx = p.x - mc.player.getX(), ddy = p.y - mc.player.getY(),
               ddz = p.z - mc.player.getZ();
        double distSq = ddx * ddx + ddy * ddy + ddz * ddz;
        if (p.kind == EmitterPacket.BEAM) {
            spawnBeam(p, mc, level);
            return;
        }
        if (distSq > CULL_DIST_SQ) return;
        // Behind-camera skip for distant emitters (not your own cast).
        if (distSq > 64) {
            var cam = mc.gameRenderer.getMainCamera();
            var look = cam.getLookVector();
            double inv = 1.0 / Math.sqrt(distSq);
            double dot = (ddx * look.x() + ddy * look.y() + ddz * look.z()) * inv;
            if (dot < -0.15) return;
        }
        // Baked-in low counts (Fx.n) + vanilla particle option
        // scaling (old peak behaviour, dev68). Only PYREHEART
        // fire (flame sprite) ignores the particle setting so
        // slot1 stays visible with particles off (owner).
        boolean fire = p.sprite == ModParticles.S_FLAME;
        float quality = fire ? 1.0f : quality(mc);
        int count = Math.min(Math.round(p.count * quality), MAX_PER_PACKET);
        count = Math.min(count, com.omni.OmniConfig.particleCap()
                - OmniParticle.activeCount);
        if (count <= 0) return;

        RandomSource r = level.random;
        ParticleType<OmniParticleOptions> type = ModParticles.byId(p.sprite);
        for (int i = 0; i < count; i++) {
            double px = p.x, py = p.y, pz = p.z, vx = 0, vy = 0, vz = 0;
            float lifeScale = 0.75f + r.nextFloat() * 0.5f;
            switch (p.kind) {
                case EmitterPacket.BURST, EmitterPacket.SPHERE -> {
                    double th = r.nextDouble() * Math.PI * 2;
                    double ph = Math.acos(2 * r.nextDouble() - 1);
                    double sp = Math.sin(ph);
                    double rr = p.kind == EmitterPacket.SPHERE
                            ? p.radius : p.radius * r.nextDouble();
                    px += Math.cos(th) * sp * rr;
                    py += Math.cos(ph) * rr * 0.8;
                    pz += Math.sin(th) * sp * rr;
                    double s = p.speed * (0.4 + r.nextDouble() * 0.9);
                    vx = Math.cos(th) * sp * s;
                    vy = Math.cos(ph) * s + p.aux;
                    vz = Math.sin(th) * sp * s;
                }
                case EmitterPacket.RING -> {
                    double a = (double) i / count * Math.PI * 2
                            + (r.nextDouble() - 0.5) * 0.08;
                    px += Math.cos(a) * p.radius;
                    pz += Math.sin(a) * p.radius;
                    py += (r.nextDouble() - 0.5) * 0.15;
                    vx = Math.cos(a) * p.speed; vz = Math.sin(a) * p.speed;
                    vy = p.aux;
                }
                case EmitterPacket.SPIRAL -> {
                    double t = (double) i / count;
                    double a = t * Math.PI * 2 * Math.max(1f, p.aux)
                            + r.nextDouble() * 0.3;
                    double rr = p.radius * (1.0 - t * 0.55);
                    px += Math.cos(a) * rr; pz += Math.sin(a) * rr;
                    py += t * p.speed; // speed field = total height here
                    vx = -Math.sin(a) * 0.03; vz = Math.cos(a) * 0.03;
                    vy = 0.02;
                }
                case EmitterPacket.VORTEX, EmitterPacket.GATHER -> {
                    double a = r.nextDouble() * Math.PI * 2;
                    double rr = p.radius * (0.55 + r.nextDouble() * 0.6);
                    px += Math.cos(a) * rr; pz += Math.sin(a) * rr;
                    py += (r.nextDouble() - 0.35) * p.aux;
                    // tangential start velocity; gravity mode does the rest
                    vx = -Math.sin(a) * p.speed; vz = Math.cos(a) * p.speed;
                }
                case EmitterPacket.LINE -> {
                    double t = count == 1 ? 0 : (double) i / (count - 1);
                    px += p.dx * t + (r.nextDouble() - 0.5) * p.radius;
                    py += p.dy * t + (r.nextDouble() - 0.5) * p.radius;
                    pz += p.dz * t + (r.nextDouble() - 0.5) * p.radius;
                    vx = (r.nextDouble() - 0.5) * p.speed;
                    vy = (r.nextDouble() - 0.5) * p.speed;
                    vz = (r.nextDouble() - 0.5) * p.speed;
                }
                case EmitterPacket.SPOKES -> {
                    int spokes = Math.max(3, (int) p.aux);
                    double a = (i % spokes) * Math.PI * 2 / spokes
                            + (r.nextDouble() - 0.5) * 0.22;
                    double rr = p.radius * Math.pow(r.nextDouble(), 0.7);
                    px += Math.cos(a) * rr; pz += Math.sin(a) * rr;
                    py += 0.06 + r.nextDouble() * 0.12;
                    vx = Math.cos(a) * p.speed; vz = Math.sin(a) * p.speed;
                    vy = 0.01 + r.nextDouble() * 0.03;
                }
                case EmitterPacket.COLUMN -> {
                    double a = r.nextDouble() * Math.PI * 2;
                    double rr = p.radius * r.nextDouble();
                    px += Math.cos(a) * rr; pz += Math.sin(a) * rr;
                    py += r.nextDouble() * p.aux; // aux = column height
                    vy = p.speed * (0.5 + r.nextDouble());
                }
                case EmitterPacket.CONE -> {
                    px += (r.nextDouble() - 0.5) * p.radius;
                    py += (r.nextDouble() - 0.5) * p.radius;
                    pz += (r.nextDouble() - 0.5) * p.radius;
                    double s = p.speed * (0.5 + r.nextDouble());
                    vx = p.dx * s + (r.nextDouble() - 0.5) * p.aux;
                    vy = p.dy * s + (r.nextDouble() - 0.5) * p.aux;
                    vz = p.dz * s + (r.nextDouble() - 0.5) * p.aux;
                }
                default -> { }
            }
            // never spawn inside the camera: giant screen-filling quads
            double ex = px - mc.player.getX(), ey = py - (mc.player.getY() + 1.62),
                   ez = pz - mc.player.getZ();
            if (ex * ex + ey * ey + ez * ez < 0.64) continue;
            // Fx.smallMotes signature (BURST star, size
            // <=0.07: Twin charge/release/impact, Repulsor
            // palm/impact) gets the tight mote angular
            // cap so palm motes cannot bubble in FP
            // (loop3). Other star uses keep old behaviour.
            boolean mote = p.kind == EmitterPacket.BURST
                    && p.sprite == ModParticles.S_STAR
                    && p.size <= 0.075f;
            OmniParticleOptions o = new OmniParticleOptions(type,
                    p.colorStart, p.colorEnd,
                    p.size * (0.7f + r.nextFloat() * 0.6f),
                    Math.max(2, (int) (p.lifetime * lifeScale)),
                    p.gravityMode, p.gravity, p.drag,
                    p.roll * (r.nextFloat() - 0.5f) * 2f, p.alpha,
                    p.x, p.y, p.z, false, mote);
            if (fire) OmniParticle.spawn(mc, o, px, py, pz, vx, vy, vz);
            else level.addParticle(o, px, py, pz, vx, vy, vz);
        }
    }

    /**
     * Geometry beam (dev21): register the ribbon with
     * BeamRenderer and spawn only the sparse white motes
     * as particles. Culled by distance to the beam
     * SEGMENT (a beam fired past you still shows), never
     * by behind-camera or the particle cap - geometry is
     * cheap and must not vanish; motes respect the
     * vanilla particle setting + global cap as usual.
     */
    private static void spawnBeam(EmitterPacket p, Minecraft mc,
                                  ClientLevel level) {
        double px = mc.player.getX(), py = mc.player.getY() + 1.62,
               pz = mc.player.getZ();
        double lenSq = p.dx * p.dx + p.dy * p.dy + p.dz * p.dz;
        double t = lenSq < 1e-6 ? 0 : ((px - p.x) * p.dx
                + (py - p.y) * p.dy + (pz - p.z) * p.dz) / lenSq;
        t = Math.max(0, Math.min(1, t));
        double cx = p.x + p.dx * t - px, cy = p.y + p.dy * t - py,
               cz = p.z + p.dz * t - pz;
        if (cx * cx + cy * cy + cz * cz > CULL_DIST_SQ) return;
        com.omni.client.BeamRenderer.add(p, level.getGameTime());
        float quality = quality(mc); // dev68: old scaling restored
        int motes = Math.min(Math.round(p.count * quality),
                com.omni.OmniConfig.particleCap()
                        - OmniParticle.activeCount);
        RandomSource r = level.random;
        // Dev22: spiral wrap = electric spark sprite
        // (thunder style), plain beam keeps star motes.
        var type = ModParticles.byId(p.sprite == 1
                ? ModParticles.S_SPARK : ModParticles.S_STAR);
        double jitter = p.radius * 1.5;
        // Spiral wrap (charged Twin, sprite=1): motes sit
        // ON the helix around the beam and flow toward
        // the target with a tangential push, matching
        // BeamRenderer's moving strands.
        boolean spiral = p.sprite == 1;
        double beamLen = Math.sqrt(lenSq);
        double ax = beamLen < 1e-6 ? 0 : p.dx / beamLen;
        double ay = beamLen < 1e-6 ? 0 : p.dy / beamLen;
        double az = beamLen < 1e-6 ? 1 : p.dz / beamLen;
        // Arbitrary perpendicular basis for the helix.
        double bx = Math.abs(ay) < 0.9 ? 0 : 1;
        double by = Math.abs(ay) < 0.9 ? 1 : 0;
        double s1x = ay * 0 - az * by, s1y = az * bx - ax * 0,
               s1z = ax * by - ay * bx;
        double s1Len = Math.max(1e-6, Math.sqrt(
                s1x * s1x + s1y * s1y + s1z * s1z));
        s1x /= s1Len; s1y /= s1Len; s1z /= s1Len;
        double s2x = ay * s1z - az * s1y;
        double s2y = az * s1x - ax * s1z;
        double s2z = ax * s1y - ay * s1x;
        double turns = Math.max(4, Math.min(9, beamLen / 2.6));
        for (int i = 0; i < motes; i++) {
            // dev25: motes start 6% along beam, none on hand.
            double mt = motes == 1 ? 0.5
                    : 0.06 + 0.94 * i / (motes - 1);
            double mx, my, mz, vx, vy, vz;
            if (spiral) {
                double angle = mt * turns * Math.PI * 2
                        + (i % 2) * Math.PI;
                double rad = com.omni.client.BeamRenderer
                        .helixRadius(p.radius); // synced helix
                double cos = Math.cos(angle), sin = Math.sin(angle);
                double rx = s1x * cos + s2x * sin;
                double ry = s1y * cos + s2y * sin;
                double rz = s1z * cos + s2z * sin;
                mx = p.x + p.dx * mt + rx * rad;
                my = p.y + p.dy * mt + ry * rad;
                mz = p.z + p.dz * mt + rz * rad;
                // Flow toward target + tangential wrap.
                double tx = -s1x * sin + s2x * cos;
                double ty = -s1y * sin + s2y * cos;
                double tz = -s1z * sin + s2z * cos;
                vx = ax * 0.08 + tx * 0.03;
                vy = ay * 0.08 + ty * 0.03;
                vz = az * 0.08 + tz * 0.03;
            } else {
                mx = p.x + p.dx * mt
                        + (r.nextDouble() - 0.5) * jitter;
                my = p.y + p.dy * mt
                        + (r.nextDouble() - 0.5) * jitter;
                mz = p.z + p.dz * mt
                        + (r.nextDouble() - 0.5) * jitter;
                vx = (r.nextDouble() - 0.5) * 0.012;
                vy = (r.nextDouble() - 0.5) * 0.012;
                vz = (r.nextDouble() - 0.5) * 0.012;
            }
            double ex = mx - px, ey = my - py, ez = mz - pz;
            if (ex * ex + ey * ey + ez * ez < 0.64) continue;
            OmniParticleOptions o = new OmniParticleOptions(type,
                    0xFFFFFF, 0x9BE7FF,
                    // loop3: max 1.1x plan size (was 1.3x)
                    // + mote angular cap below - spiral
                    // motes were white bubbles near the eye.
                    p.aux * (0.75f + r.nextFloat() * 0.35f),
                    Math.max(2, (int) ((spiral
                            ? Math.max(18, p.lifetime - 6)
                            : 14)
                            * (0.75f + r.nextFloat() * 0.5f))),
                    G_NONE, 0f, 0.92f,
                    0.4f * (r.nextFloat() - 0.5f) * 2f, 0.75f,
                    p.x, p.y, p.z, false, true);
            level.addParticle(o, mx, my, mz, vx, vy, vz);
        }
    }
}
