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

    public static void spawn(EmitterPacket p) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        double ddx = p.x - mc.player.getX(), ddy = p.y - mc.player.getY(),
               ddz = p.z - mc.player.getZ();
        double distSq = ddx * ddx + ddy * ddy + ddz * ddz;
        if (distSq > CULL_DIST_SQ) return;
        // Behind-camera skip for distant emitters (not your own cast).
        if (distSq > 64) {
            var cam = mc.gameRenderer.getMainCamera();
            var look = cam.getLookVector();
            double inv = 1.0 / Math.sqrt(distSq);
            double dot = (ddx * look.x() + ddy * look.y() + ddz * look.z()) * inv;
            if (dot < -0.15) return;
        }
        // Baked-in low counts (Fx.n) + vanilla particle option bonus.
        float quality = switch (mc.options.particles().get()) {
            case ALL -> 1.0f;
            case DECREASED -> 0.6f;
            case MINIMAL -> 0.3f;
        };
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
            OmniParticleOptions o = new OmniParticleOptions(type,
                    p.colorStart, p.colorEnd,
                    p.size * (0.7f + r.nextFloat() * 0.6f),
                    Math.max(2, (int) (p.lifetime * lifeScale)),
                    p.gravityMode, p.gravity, p.drag,
                    p.roll * (r.nextFloat() - 0.5f) * 2f, p.alpha,
                    p.x, p.y, p.z);
            level.addParticle(o, px, py, pz, vx, vy, vz);
        }
    }
}
