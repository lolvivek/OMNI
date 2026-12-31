package com.omni.client;

import com.omni.OmniConfig;
import com.omni.client.particle.OmniParticle;
import com.omni.particle.OmniParticleOptions;
import com.omni.power.armor.JetParticleMath;
import com.omni.power.armor.JetStreamMath;
import com.omni.power.armor.SuitDesign;
import com.omni.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Jet flame plume + suit-up snap sparks. Dev41 (owner:
 * jets looked like sparks): the jet is a flaring particle
 * FLAME pushing out of the soles/palms - dense overlapping
 * soft glow layers (white-hot core, coloured mid, faint
 * wide outer) that grow and spread as they leave the
 * nozzle, anchored to the posed sole/palm every tick.
 * No shaped cones, no geometry streams, no detached
 * pinprick sparks. Angular cap stops third-person camera
 * ballooning; hard global budget below.
 *
 * Suit-up: each plate lock fires a few small snap sparks
 * around that limb (boots -> legs -> body -> arms ->
 * helmet -> faceplate shut, helmet last); eyes, core and
 * palms light together at the end. Folding reverses.
 * CLIENT ONLY.
 */
public final class SuitFlames {
    private SuitFlames() {}

    private static final RandomSource RNG = RandomSource.create();
    /** Multi-flyer spark budget per tick, all flyers. */
    private static final int MAX_SPARK_PER_TICK = 180;
    private static int emittedThisTick;

    /** Last seen {assemblyAge, foldAge} per player, so a
     *  lock tick crossed between client ticks fires its
     *  snap sparks exactly once (and a late viewer never
     *  replays locks they did not see). Tiny; cleared if it
     *  ever grows past a busy server's suited count. */
    private static final java.util.Map<Integer, long[]> LAST_AGE =
            new java.util.HashMap<>();

    // {coreStart, coreEnd, midStart, midEnd, edgeStart,
    // edgeEnd} for the faceplate-shut ignition pulses.
    private static final int[] ORANGE =
            {0xFFF6D8, 0xFFCE54, 0xFF7A00, 0xE63E00,
             0xFF9A2E, 0xB82E00};
    private static final int[] BLUE =
            {0xFFFFFF, 0xBFF3FF, 0x37C8FF, 0x1E7BFF,
             0x2EA8FF, 0x0B3DCC};

    /** Client tick entry (ClientSetup). Cheap exit when no
     *  suited flyer exists. */
    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        // Global budget: sparks yield to ability effects.
        if (OmniParticle.activeCount
                > OmniConfig.particleCap() - 96) return;
        int quality = switch (mc.options.particles().get()) {
            case ALL -> JetParticleMath.QUALITY_ALL;
            case DECREASED -> JetParticleMath.QUALITY_DECREASED;
            case MINIMAL -> JetParticleMath.QUALITY_MINIMAL;
        }; // dev68: old scaling restored
        emittedThisTick = 0;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        long tick = level.getGameTime();
        for (AbstractClientPlayer player : level.players()) {
            emitPlayer(mc, level, player, cam, quality, tick);
        }
    }

    private static void emitPlayer(Minecraft mc, ClientLevel level,
            AbstractClientPlayer player, Vec3 cam,
            int quality, long tick) {
        SuitClientState.View view =
                SuitClientState.view(player.getId());
        SuitDesign design;
        boolean folding = false;
        if (view != null) {
            if (view.design == null) return;
            folding = !view.worn
                    && SuitClientState.isFolding(player.getId());
            if (!view.worn && !folding) {
                LAST_AGE.remove(player.getId());
                return;
            }
            design = view.design;
        } else if (player == mc.player
                && ClientData.DATA.canCastSuitFeature()) {
            design = SuitDesign.byId(ClientData.DATA.lockedSuit);
            if (design == null) return;
        } else {
            return;
        }
        Vec3 pos = player.position();
        double dist = cam.distanceTo(pos);
        // Suit-up / fold snap sparks first: they fire in
        // first person too, and the age tracker must
        // advance even when culled or over budget so locks
        // never replay late.
        snapSparks(level, player, design, folding, dist,
                quality);
        if (folding) return;
        if (emittedThisTick >= MAX_SPARK_PER_TICK) return;
        if (dist > JetParticleMath.CULL_DIST) return;
        // Dev41 flaring flame plume: layered soft fire
        // pushing out of soles/palms, growing + spreading
        // with distance from the nozzle (particle size
        // curve grows in, perpendicular flare velocity
        // widens the plume), never a cone/stream/sparks.
        int count = JetStreamRenderer.computeStreams(mc,
                player, pos, 0f, cam);
        for (int i = 0; i < count
                && emittedThisTick < MAX_SPARK_PER_TICK; i++) {
            var s = JetStreamRenderer.stream(i);
            // Thrust-scaled density: hover boot ~10/tick,
            // cruise ~11, afterburner ~14 (fuller+longer);
            // palms scaled by palm weight, never pop.
            int per = s.palm
                    ? Math.round((4f + 4f * s.thrust)
                            * s.intensity)
                    : 14 + Math.round(6f * s.thrust)
                            + (s.thrust > 0.9f ? 2 : 0);
            if (dist > JetParticleMath.FULL_DIST) {
                per = s.palm ? Math.min(per, 2)
                        : Math.min(per, 4);
            }
            if (dist > 36.0) per = s.palm ? 0 : 2;
            if (emittedThisTick > MAX_SPARK_PER_TICK / 2) {
                per = per == 0 ? 0 : Math.max(1, per / 2);
            }
            if (quality == JetParticleMath.QUALITY_DECREASED) {
                per = per == 0 ? 0 : Math.max(1, per / 2);
            } else if (quality
                    == JetParticleMath.QUALITY_MINIMAL) {
                per = Math.min(per, 2);
            }
            // Perpendicular basis for radial flare spread.
            double ux = Math.abs(s.ay) < 0.9 ? 0 : 1;
            double uy = Math.abs(s.ay) < 0.9 ? 1 : 0;
            double px = s.ay * 0 - s.az * uy;
            double py = s.az * ux - s.ax * 0;
            double pz = s.ax * uy - s.ay * ux;
            double pl = Math.sqrt(px * px + py * py + pz * pz);
            if (pl < 1e-6) { px = 1; py = 0; pz = 0; pl = 1; }
            px /= pl; py /= pl; pz /= pl;
            double qx = s.ay * pz - s.az * py;
            double qy = s.az * px - s.ax * pz;
            double qz = s.ax * py - s.ay * px;
            for (int k = 0; k < per
                    && emittedThisTick < MAX_SPARK_PER_TICK; k++) {
                emittedThisTick++;
                // 3 layers cycle: 0 white-hot core,
                // 1 coloured mid flame, 2 wide faint outer.
                int layer = k % 4 == 3 ? 2 : k % 2;
                // Plume fraction: particles are born along
                // the whole flame (nozzle -> tip) every tick,
                // so the plume is a continuous flaring volume
                // attached to the sole/palm, not spaced dots
                // trailing behind. Wider + fainter at tip.
                double f = per <= 1 ? 0
                        : (double) k / (per - 1);
                int life = 4 + (s.thrust > 0.9f ? 1 : 0);
                double speed = s.length / 9.0
                        * (1.0 - 0.5 * f);
                double disc = (layer == 0 ? 0.012
                        : layer == 1 ? 0.030 : 0.050)
                        * (0.5 + 1.6 * f);
                double ang = RNG.nextDouble() * Math.PI * 2;
                double rad = disc * Math.sqrt(RNG.nextDouble());
                double ox = (px * Math.cos(ang)
                        + qx * Math.sin(ang)) * rad;
                double oy = (py * Math.cos(ang)
                        + qy * Math.sin(ang)) * rad;
                double oz = (pz * Math.cos(ang)
                        + qz * Math.sin(ang)) * rad;
                // Flare: outer layers kick outward as they
                // push out, so the plume widens like fire.
                double flare = (layer == 0 ? 0.003
                        : layer == 1 ? 0.010 : 0.018)
                        * (0.4 + f);
                double fx = ox / Math.max(rad, 1e-6) * flare
                        * RNG.nextDouble();
                double fy = oy / Math.max(rad, 1e-6) * flare
                        * RNG.nextDouble();
                double fz = oz / Math.max(rad, 1e-6) * flare
                        * RNG.nextDouble();
                int c0 = layer == 0 ? 0xFFFFFF
                        : layer == 1
                                ? (s.blue ? 0x37C8FF : 0xFFC21F)
                                : (s.blue ? 0x1E9BFF : 0xFF5A00);
                int c1 = layer == 0
                        ? (s.blue ? 0xBFF3FF : 0xFFCE54)
                        : layer == 1
                                ? (s.blue ? 0x37C8FF : 0xFF7A00)
                                : (s.blue ? 0x1E7BFF : 0xE63E00);
                // Big soft overlapping layers = flame body,
                // not pinprick sparks. Palm plume smaller.
                float size = (layer == 0
                        ? 0.12f + RNG.nextFloat() * 0.03f
                        : layer == 1
                                ? 0.17f + RNG.nextFloat() * 0.04f
                                : 0.23f + RNG.nextFloat() * 0.05f)
                        * (s.palm ? 0.80f : 1f)
                        * (0.90f + 0.25f * s.thrust)
                        * (float) (0.55 + 0.45 * f);
                float alpha = (layer == 0 ? 0.90f
                        : layer == 1 ? 0.65f : 0.45f)
                        * (float) (1.0 - 0.75 * f)
                        * s.intensity;
                var particle = new OmniParticleOptions(
                        ModParticles.GLOW.get(), c0, c1, size,
                        life, OmniParticleOptions.G_NONE, 0f,
                        0.94f, 0f, alpha,
                        0, 0, 0, true);
                // Born along the plume axis, denser feel at
                // the nozzle via size/alpha falloff above.
                double along = 0.02 + f * s.length
                        * (0.85 - 0.25 * s.thrust);
                Minecraft.getInstance().level.addParticle(particle,
                        s.ox + s.ax * along + ox,
                        s.oy + s.ay * along + oy,
                        s.oz + s.az * along + oz,
                        s.ax * speed + s.velX * 0.92 + fx,
                        s.ay * speed + s.velY * 0.92 + fy,
                        s.az * speed + s.velZ * 0.92 + fz);
            }
        }
    }

    // ---- Suit-up snap sparks + ignition pulses (dev21) ----

    /** Fire snap sparks for lock/release ticks crossed
     *  since last client tick. Assembly order boots->legs->
     *  body->arms->helmet->faceplate (helmet last); fold
     *  reverses it. Fly-in travel suppresses early locks
     *  (plates are metres away) and fires one combined
     *  snap on arrival instead. Stale age jumps (>4 ticks,
     *  late viewer / clock skew) never replay. */
    private static void snapSparks(ClientLevel level,
            AbstractClientPlayer player, SuitDesign design,
            boolean folding, double dist, int quality) {
        int id = player.getId();
        long age = SuitClientState.assemblyAgeTicks(id);
        long foldAge = SuitClientState.foldAgeTicks(id);
        if (LAST_AGE.size() > 64) LAST_AGE.clear();
        long[] prev = LAST_AGE.get(id);
        if (prev == null) {
            LAST_AGE.put(id, new long[] {age, foldAge});
            return; // first sight: never replay locks
        }
        long prevAge = prev[0], prevFold = prev[1];
        prev[0] = age;
        prev[1] = foldAge;
        if (dist > JetParticleMath.CULL_DIST) return;
        int[] palette = design.blueFlames() ? BLUE : ORANGE;
        if (folding) {
            if (foldAge < 0 || foldAge > 30
                    || foldAge - Math.max(-1, prevFold) > 4) {
                return;
            }
            for (int tick : JetParticleMath.FOLD_SNAP_TICKS) {
                if (prevFold < tick && foldAge >= tick) {
                    snapAt(level, player, tick, true, dist,
                            quality, palette);
                }
            }
            return;
        }
        if (age > 38 || age - prevAge > 4 || age < prevAge) {
            return; // assembled / stale jump: no replay
        }
        boolean flyIn = SuitClientState.flyInInProgress(id);
        var view = SuitClientState.view(id);
        if (view != null && view.hasFlyIn
                && prevAge < com.omni.power.armor.SuitFlyInMath
                        .FLY_IN_TICKS
                && age >= com.omni.power.armor.SuitFlyInMath
                        .FLY_IN_TICKS) {
            // Arrival: the whole suit snaps on at once -
            // small orange sparks only; eyes/core/palms
            // still light at the faceplate shut (34t).
            ring(level, player, 0, 1.05, 0, 0.30, 8, false);
            return;
        }
        if (flyIn) return; // plates still travelling
        for (int tick : JetParticleMath.ASSEMBLY_SNAP_TICKS) {
            if (prevAge < tick && age >= tick) {
                snapAt(level, player, tick, false, dist,
                        quality, palette);
            }
        }
    }

    /** Spark ring + ignition pulse for one lock/release
     *  tick, anchored on that body part (local frame:
     *  x = side, y = up, z = forward, rotated by yaw). */
    private static void snapAt(ClientLevel level,
            AbstractClientPlayer player, int tick,
            boolean folding, double dist, int quality,
            int[] palette) {
        int n = JetParticleMath.snapSparkCount(tick, folding,
                dist, quality);
        if (n <= 0) return;
        if (folding) {
            switch (tick) {
                case 0, 11 -> ring(level, player, 0, 1.62, 0,
                        0.24, n, true);
                case 13 -> {
                    ring(level, player, -0.44, 1.15, 0, 0.18,
                            n / 2 + 1, true);
                    ring(level, player, 0.44, 1.15, 0, 0.18,
                            n / 2 + 1, true);
                }
                case 15 -> ring(level, player, 0, 1.25, 0,
                        0.30, n, true);
                case 17 -> {
                    ring(level, player, -0.14, 0.55, 0, 0.18,
                            n / 2 + 1, true);
                    ring(level, player, 0.14, 0.55, 0, 0.18,
                            n / 2 + 1, true);
                }
                default -> { }
            }
            return;
        }
        switch (tick) {
            case 9 -> ring(level, player, -0.14, 0.12, 0,
                    0.16, n, false);
            case 10 -> ring(level, player, 0.14, 0.12, 0,
                    0.16, n, false);
            case 12 -> ring(level, player, -0.14, 0.55, 0,
                    0.18, n, false);
            case 13 -> ring(level, player, 0.14, 0.55, 0,
                    0.18, n, false);
            case 16 -> ring(level, player, 0, 1.25, 0, 0.30,
                    n, false);
            case 20 -> ring(level, player, -0.44, 1.15, 0,
                    0.18, n, false);
            case 21 -> ring(level, player, 0.44, 1.15, 0,
                    0.18, n, false);
            case 25 -> ring(level, player, 0, 1.62, 0, 0.24,
                    n, false);
            case 34 -> {
                ring(level, player, 0, 1.62, 0.08, 0.22, n,
                        false);
                // Faceplate shut = the end: eyes, core and
                // palms light together (glow pass switches
                // on in SuitLayer at the same tick).
                pulse(level, player, 0, 1.66, 0.24, palette);
                pulse(level, player, 0, 1.32, 0.22, palette);
                pulse(level, player, -0.44, 0.72, 0.05,
                        palette);
                pulse(level, player, 0.44, 0.72, 0.05,
                        palette);
            }
            default -> { }
        }
    }

    /** Short orange spark line around a limb/part: streaks
     *  ring the part and kick outward, falling slightly.
     *  A mechanical snap read - small alpha/size, never an
     *  impact flash. Fold releases are dimmer/cooler. */
    private static void ring(ClientLevel level,
            AbstractClientPlayer player, double lx, double ly,
            double lz, double radius, int n, boolean folding) {
        float yaw = (float) Math.toRadians(player.yBodyRot);
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        var pos = player.position();
        for (int i = 0; i < n
                && emittedThisTick < MAX_SPARK_PER_TICK; i++) {
            emittedThisTick++;
            double ang = i * 2.0 * Math.PI / Math.max(1, n)
                    + (RNG.nextDouble() - 0.5) * 0.5;
            double ox = Math.cos(ang) * radius;
            double oz = Math.sin(ang) * radius;
            double oy = ((i % 3) - 1) * 0.09
                    + (RNG.nextDouble() - 0.5) * 0.05;
            double px = lx + ox, pz = lz + oz;
            var particle = new OmniParticleOptions(
                    ModParticles.SPARK.get(),
                    folding ? 0xFF9A3C : 0xFFC266,
                    folding ? 0xCC4400 : 0xFF6A00,
                    0.07f, folding ? 5 : 6,
                    OmniParticleOptions.G_DOWN, 0.012f, 0.86f,
                    0f, folding ? 0.65f : 0.88f, 0, 0, 0);
            Minecraft.getInstance().level.addParticle(particle,
                    pos.x + px * cos - pz * sin,
                    pos.y + ly + oy,
                    pos.z + px * sin + pz * cos,
                    (ox * cos - oz * sin) * 0.55,
                    0.015 + RNG.nextDouble() * 0.02,
                    (ox * sin + oz * cos) * 0.55);
        }
    }

    /** Small ignition glow at the faceplate shut only
     *  (eyes / core / palms): two soft motes, no flash. */
    private static void pulse(ClientLevel level,
            AbstractClientPlayer player, double lx, double ly,
            double lz, int[] palette) {
        float yaw = (float) Math.toRadians(player.yBodyRot);
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        var pos = player.position();
        for (int i = 0; i < 2
                && emittedThisTick < MAX_SPARK_PER_TICK; i++) {
            emittedThisTick++;
            double jx = (RNG.nextDouble() - 0.5) * 0.08;
            double jy = (RNG.nextDouble() - 0.5) * 0.08;
            var particle = new OmniParticleOptions(
                    ModParticles.SPARK.get(),
                    palette[0], palette[3],
                    0.16f + i * 0.04f, 8,
                    OmniParticleOptions.G_NONE, 0f, 0.88f,
                    0f, 0.72f, 0, 0, 0);
            Minecraft.getInstance().level.addParticle(particle,
                    pos.x + (lx + jx) * cos - lz * sin,
                    pos.y + ly + jy,
                    pos.z + (lx + jx) * sin + lz * cos,
                    -sin * 0.02, 0.01, cos * 0.02);
        }
    }

}
