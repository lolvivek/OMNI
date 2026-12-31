package com.omni.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.omni.network.EmitterPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Geometry ribbon beams (dev21, Repulsor / Twin
 * Repulsor). Particle sprites read as bubbly separated
 * orbs however they were spaced, so the beam is real
 * geometry: two crossed camera-facing ribbons per
 * layer (deep-blue sheath + white core), vertex-alpha
 * gradient across the width (soft edge, bright centre)
 * and along the length (palm flare, impact taper),
 * additive blending, depth TEST on (walls occlude it)
 * but depth WRITE off (layers blend, no sorting
 * artifacts). One EmitterPacket.BEAM per beam; the
 * list is capped and beams live <=32 ticks, so cost is
 * a few hundred quads worst case. CLIENT ONLY.
 * Original implementation, no copied assets/code.
 */
public final class BeamRenderer {
    private BeamRenderer() {}

    /** Hard cap on simultaneous beams (oldest dropped). */
    public static final int MAX_BEAMS = 24;
    /** Segments along the beam for the length profile.
     *  Rows are spaced s=(r/SEGMENTS)^1.35 (dev21 QA
     *  loop3): denser near the palm, where the near-
     *  camera width/alpha clamp changes fastest. */
    private static final int SEGMENTS = 18;
    /** Across-width sample points, -1..1 of half-width. */
    private static final float[] COLUMNS =
            {-1f, -0.55f, 0f, 0.55f, 1f};

    private record Beam(Vec3 from, Vec3 to, float sheathHalf,
            float coreHalf, int sheathRgb, int coreRgb,
            float peakAlpha, long startTick, int lifetime,
            boolean spiral) {}

    private static final List<Beam> BEAMS = new ArrayList<>();
    private static Object lastLevel;

    /** Register a beam from its packet (Emitters routes
     *  EmitterPacket.BEAM here). Invalid packets ignored. */
    public static void add(EmitterPacket p, long nowTick) {
        Vec3 from = new Vec3(p.x, p.y, p.z);
        Vec3 to = from.add(p.dx, p.dy, p.dz);
        if (!Double.isFinite(to.x) || !Double.isFinite(to.y)
                || !Double.isFinite(to.z)) return;
        if (from.distanceToSqr(to) < 0.01) return;
        float sheath = clamp(p.radius, 0.03f, 0.45f);
        float core = clamp(p.size, 0.015f, sheath);
        int life = Math.max(4, Math.min(40, p.lifetime));
        BEAMS.add(new Beam(from, to, sheath, core,
                p.colorStart, p.colorEnd,
                clamp(p.alpha, 0.1f, 1f), nowTick, life,
                p.sprite == 1));
        while (BEAMS.size() > MAX_BEAMS) BEAMS.remove(0);
    }

    private static float clamp(float v, float lo, float hi) {
        return Float.isFinite(v)
                ? Math.max(lo, Math.min(hi, v)) : lo;
    }

    // ---- Pure envelope/profile maths (TestOmni-pinned) ----

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /** Alpha over life: unmistakable on the release
     *  frame itself (0.75 at age 0, dev21 QA loop2:
     *  side capture showed NO beam), full by 12.5%,
     *  hold to 65%, smooth fade to 0 at the end.
     *  Twin merged 32t: full ~tick 4-21. */
    public static float envelopeAlpha(double ageTicks,
                                      int lifetime) {
        if (lifetime <= 0 || ageTicks < 0
                || ageTicks >= lifetime) return 0f;
        double attack = lifetime * 0.125;
        double holdEnd = lifetime * 0.65;
        if (ageTicks < attack) {
            return 0.75f + 0.25f
                    * smooth((float) (ageTicks / attack));
        }
        if (ageTicks <= holdEnd) return 1f;
        return 1f - smooth((float) ((ageTicks - holdEnd)
                / (lifetime - holdEnd)));
    }

    /** Width over life: grows 0.65 -> 1 on attack, holds,
     *  thins to 0.5 as it fades (dies as a needle, not
     *  a transparent tube). */
    public static float envelopeWidth(double ageTicks,
                                      int lifetime) {
        if (lifetime <= 0) return 0f;
        double attack = lifetime * 0.125;
        double holdEnd = lifetime * 0.65;
        if (ageTicks < attack) {
            return 0.92f + 0.08f
                    * smooth((float) (ageTicks / attack));
        }
        if (ageTicks <= holdEnd) return 1f;
        return 1f - 0.5f * smooth((float) ((ageTicks - holdEnd)
                / (lifetime - holdEnd)));
    }

    /** Width along length s (0=palm, 1=impact): dev25
     *  owner - NO palm flare/ball. Beam leaves the hand
     *  straight and slightly narrower (0.82) at the palm,
     *  reaching full width by 8% of its length, then
     *  taper 0.72 at the impact point. */
    public static float widthProfile(float s) {
        if (s < 0.08f) {
            return 0.82f + 0.18f * smooth(s / 0.08f);
        }
        if (s > 0.85f) {
            return 1f - 0.28f * smooth((s - 0.85f) / 0.15f);
        }
        return 1f;
    }

    /** Alpha along length: full from the palm (connected
     *  look), easing to 0.45 at the impact point so the
     *  end reads as energy landing, not a cut tube. */
    public static float alphaProfile(float s) {
        if (s <= 0.9f) return 1f;
        return 1f - 0.55f * smooth((s - 0.9f) / 0.1f);
    }

    /** Alpha across the width, u in -1..1: gaussian-ish
     *  soft edge, 1 at centre, 0 at the rim. */
    public static float crossAlpha(float u) {
        float a = Math.max(0f, 1f - u * u);
        // 1.15 (was 1.5): fatter bright centre so the
        // beam reads solid from the side in daylight.
        return (float) Math.pow(a, 1.15);
    }

    /** Spiral strand orbit radius for a sheath half-
     *  width: strands ride clearly OUTSIDE the sheath
     *  (dev21: 1.3x read as inside the glow; loop2
     *  1.65x so strands clearly orbit OUTSIDE the
     *  sheath silhouette from side/back). */
    public static float helixRadius(float sheathHalf) {
        return sheathHalf * 1.65f;
    }

    /** Spiral strand half-width (geometry ribbon). */
    public static final float HELIX_HALF_WIDTH = 0.07f;

    // ---- Near-camera guard (dev21 QA loop3) ----
    // Full-size FP proof: Twin release = both palms
    // giant white orbs filling the screen; Repulsor FP
    // = beam + huge white bubbles. Cause: fixed world
    // width at a palm ~1.0 blocks from the eye - Twin
    // side sheath half 0.212 x palm flare 1.35 = 0.286
    // (0.57 diameter, ~31 degrees) plus white core
    // 0.126 half, crossed ribbons additive, start
    // buried 0.15 TOWARD the eye. Third person (palm
    // ~4.9 from the trailing camera, ~3.2 front) reads
    // correctly huge, so the guard is GATED on beam
    // ORIGIN distance to camera: own FP (origin ~1)
    // clamps/fades per row and recovers to full width
    // as the beam leaves; TP origin >=3.0 is untouched.

    /** Origin at/inside this = full near-camera guard. */
    public static final double NEAR_FULL_DIST = 1.8;
    /** Origin at/beyond this = no guard (third person). */
    public static final double NEAR_OFF_DIST = 3.0;

    /** Guard strength 0..1 by beam-origin camera
     *  distance: 1 in own first person, 0 in third
     *  person, smooth between (another player's beam
     *  fired close past the camera). NaN = guarded. */
    public static float nearGate(double originDist) {
        if (!Double.isFinite(originDist)) return 1f;
        return 1f - smooth((float) ((originDist
                - NEAR_FULL_DIST)
                / (NEAR_OFF_DIST - NEAR_FULL_DIST)));
    }

    /** Per-row half-width under the guard: angular cap
     *  grows with row distance (sheath 0.022+0.058d,
     *  white core tighter 0.010+0.026d), blended by
     *  gate. FP palm row d~1: sheath half <=0.080
     *  (was 0.286 flared), core <=0.036 (was 0.126);
     *  full width back by d~3.3. Gate 0 = unchanged. */
    public static float nearHalfWidth(float halfWidth,
            double rowDist, float gate, boolean core) {
        if (!(halfWidth > 0f) || gate <= 0f) {
            return Math.max(0f, halfWidth);
        }
        double d = Double.isFinite(rowDist)
                ? Math.max(0.0, rowDist) : 0.0;
        float cap = core ? (float) (0.010 + 0.026 * d)
                : (float) (0.022 + 0.058 * d);
        float clamped = Math.min(halfWidth, cap);
        float g = Math.min(1f, gate);
        return halfWidth + (clamped - halfWidth) * g;
    }

    /** Per-row alpha multiplier under the guard: blue
     *  sheath keeps ~half strength at the palm (beam
     *  still visibly leaves the gauntlet), white core
     *  fades harder (it was the orb), both recover to
     *  1 as the row leaves the camera. Gate 0 = 1. */
    public static float nearAlphaMul(double rowDist,
            float gate, boolean core) {
        if (gate <= 0f) return 1f;
        double d = Double.isFinite(rowDist)
                ? Math.max(0.0, rowDist) : 0.0;
        float near = core
                ? 0.22f + 0.78f * smooth(
                        (float) ((d - 0.5) / 2.4))
                : 0.42f + 0.58f * smooth(
                        (float) ((d - 0.5) / 2.0));
        return 1f + (near - 1f) * Math.min(1f, gate);
    }

    /** Helix orbit radius under the guard (cap
     *  0.035+0.085d): a merged beam whose origin is
     *  near the eye (close aim) cannot wrap a 0.57-
     *  radius white strand around the screen. */
    public static float nearHelixRadius(float radius,
            double rowDist, float gate) {
        if (!(radius > 0f) || gate <= 0f) {
            return Math.max(0f, radius);
        }
        double d = Double.isFinite(rowDist)
                ? Math.max(0.0, rowDist) : 0.0;
        float clamped = Math.min(radius,
                (float) (0.035 + 0.085 * d));
        return radius + (clamped - radius)
                * Math.min(1f, gate);
    }

    /** Helix strand half-width under the guard. */
    public static float nearHelixHalfWidth(
            double rowDist, float gate) {
        if (gate <= 0f) return HELIX_HALF_WIDTH;
        double d = Double.isFinite(rowDist)
                ? Math.max(0.0, rowDist) : 0.0;
        float clamped = Math.min(HELIX_HALF_WIDTH,
                (float) (0.014 + 0.020 * d));
        return HELIX_HALF_WIDTH + (clamped
                - HELIX_HALF_WIDTH) * Math.min(1f, gate);
    }

    // ---- Rendering ----

    public static void render(
            net.minecraftforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.minecraftforge.client.event
                .RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            BEAMS.clear();
            return;
        }
        if (lastLevel != mc.level) {
            lastLevel = mc.level;
            BEAMS.clear();
        }
        if (BEAMS.isEmpty()) return;
        double now = mc.level.getGameTime()
                + event.getPartialTick();
        Iterator<Beam> it = BEAMS.iterator();
        while (it.hasNext()) {
            Beam b = it.next();
            double age = now - b.startTick;
            if (age < -1 || age >= b.lifetime) it.remove();
        }
        if (BEAMS.isEmpty()) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        try {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false); // test, no write
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(770, 1); // SRC_ALPHA, ONE
            RenderSystem.disableCull();
            RenderSystem.setShaderFogStart(1000f);
            RenderSystem.setShaderFogEnd(2000f);
            RenderSystem.setShader(
                    GameRenderer::getPositionColorShader);
            Tesselator tesselator = Tesselator.getInstance();
            BufferBuilder buffer = tesselator.getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS,
                    DefaultVertexFormat.POSITION_COLOR);
            Matrix4f mat = pose.last().pose();
            for (Beam b : BEAMS) {
                drawBeam(buffer, mat, b, cam, now);
            }
            tesselator.end();
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            pose.popPose();
        }
    }

    private static void drawBeam(BufferBuilder buffer, Matrix4f mat,
                                 Beam b, Vec3 cam, double now) {
        double age = now - b.startTick;
        float envA = envelopeAlpha(age, b.lifetime);
        if (envA <= 0.01f) return;
        float envW = envelopeWidth(age, b.lifetime);
        Vec3 axis = b.to.subtract(b.from);
        double len = axis.length();
        Vec3 dir = axis.scale(1.0 / len);
        // Near-camera guard gate (loop3): own FP origin
        // ~1 block from the eye; TP origin >=3.2.
        float gate = nearGate(cam.distanceTo(b.from));
        // Start buried 0.15 into the gauntlet and end a
        // hair past the aim point: no gap at either end
        // from any viewing angle. Guarded (FP) beams
        // bury only 0.02 - burying toward the eye was
        // part of the orb.
        Vec3 start = b.from.subtract(dir.scale(
                0.15 - 0.13 * gate));
        Vec3 end = b.to.add(dir.scale(0.03));
        Vec3 mid = start.add(end).scale(0.5);
        // Ribbon 1 faces the camera; ribbon 2 is crossed
        // 90 degrees for volume / along-beam views.
        Vec3 side1 = dir.cross(cam.subtract(mid));
        if (side1.lengthSqr() < 1e-4) {
            side1 = dir.cross(new Vec3(0, 1, 0));
            if (side1.lengthSqr() < 1e-4) {
                side1 = dir.cross(new Vec3(1, 0, 0));
            }
        }
        side1 = side1.normalize();
        Vec3 side2 = dir.cross(side1).normalize();
        // Sheath first, then white core over it.
        drawLayer(buffer, mat, start, end, side1, side2,
                b.sheathHalf * envW, b.sheathRgb, b.coreRgb,
                0.95f * b.peakAlpha * envA, true,
                cam, gate, false);
        drawLayer(buffer, mat, start, end, side1, side2,
                b.coreHalf * envW, b.coreRgb, b.coreRgb,
                1.0f * b.peakAlpha * envA, false,
                cam, gate, true);
        if (b.spiral) {
            drawHelix(buffer, mat, start, end, dir, side1,
                    side2, cam, b.sheathHalf * envW,
                    b.peakAlpha * envA, age, len, gate);
        }
    }

    /** Spiral wrap (charged Twin): two helix strands
     *  around the sheath, phase advancing so the pattern
     *  travels palm -> target. Camera-facing quad strip
     *  per strand; geometry, not particles, so the wrap
     *  stays coherent (motes ride the same helix). */
    private static void drawHelix(BufferBuilder buffer,
            Matrix4f mat, Vec3 start, Vec3 end, Vec3 dir,
            Vec3 side1, Vec3 side2, Vec3 cam, float sheathHalf,
            float peakAlpha, double age, double len,
            float gate) {
        int steps = 56;
        double turns = Math.max(4, Math.min(9, len / 2.6));
        double radius = helixRadius(sheathHalf);
        Vec3 view = cam.subtract(start.add(end).scale(0.5))
                .normalize();
        for (int strand = 0; strand < 2; strand++) {
            Vec3 prev = null;
            Vec3 prevOff = null;
            float prevAlpha = 0f;
            for (int i = 0; i <= steps; i++) {
                float s = (float) i / steps;
                double angle = s * turns * Math.PI * 2
                        - age * 1.1 + strand * Math.PI;
                Vec3 radial = side1.scale(Math.cos(angle))
                        .add(side2.scale(Math.sin(angle)));
                Vec3 centre = start.lerp(end, s);
                double rowDist = centre.distanceTo(cam);
                Vec3 point = centre
                        .add(radial.scale(nearHelixRadius(
                                (float) (radius
                                        * widthProfile(s)),
                                rowDist, gate)));
                float alpha = peakAlpha * 0.95f
                        * alphaProfile(s)
                        * nearAlphaMul(rowDist, gate, true)
                        * (float) Math.sqrt(Math.sin(
                                Math.PI * Math.min(1f,
                                        0.08f + 0.92f * s)));
                Vec3 off = null;
                if (prev != null) {
                    Vec3 seg = point.subtract(prev);
                    off = seg.cross(view);
                    if (off.lengthSqr() < 1e-6) {
                        off = side1;
                    } else {
                        off = off.normalize();
                    }
                    off = off.scale(nearHelixHalfWidth(
                            rowDist, gate));
                    if (prevOff == null) prevOff = off;
                    helixVertex(buffer, mat, prev, prevOff,
                            prevAlpha);
                    helixVertex(buffer, mat, prev,
                            prevOff.scale(-1), prevAlpha);
                    helixVertex(buffer, mat, point,
                            off.scale(-1), alpha);
                    helixVertex(buffer, mat, point, off, alpha);
                }
                prev = point;
                prevOff = off;
                prevAlpha = alpha;
            }
        }
    }

    private static void helixVertex(BufferBuilder buffer,
            Matrix4f mat, Vec3 point, Vec3 off, float alpha) {
        buffer.vertex(mat, (float) (point.x + off.x),
                (float) (point.y + off.y),
                (float) (point.z + off.z))
                .color(0.85f, 0.96f, 1f, alpha)
                .endVertex();
    }

    private static void drawLayer(BufferBuilder buffer, Matrix4f mat,
            Vec3 start, Vec3 end, Vec3 side1, Vec3 side2,
            float halfWidth, int rgb, int brightRgb,
            float peakAlpha, boolean lengthGradient,
            Vec3 cam, float gate, boolean core) {
        drawRibbon(buffer, mat, start, end, side1, halfWidth,
                rgb, brightRgb, peakAlpha, lengthGradient,
                cam, gate, core);
        // Crossed ribbon at half strength: volume without
        // doubling the centre line from the side view.
        drawRibbon(buffer, mat, start, end, side2, halfWidth,
                rgb, brightRgb, peakAlpha * 0.5f,
                lengthGradient, cam, gate, core);
    }

    private static void drawRibbon(BufferBuilder buffer, Matrix4f mat,
            Vec3 start, Vec3 end, Vec3 side, float halfWidth,
            int rgb, int brightRgb, float peakAlpha,
            boolean lengthGradient, Vec3 cam, float gate,
            boolean core) {
        // Precompute grid rows: centre + colour + alpha.
        // Non-uniform s: denser rows near the palm.
        Vec3[] centres = new Vec3[SEGMENTS + 1];
        float[][] colours = new float[SEGMENTS + 1][4];
        float[] widths = new float[SEGMENTS + 1];
        for (int r = 0; r <= SEGMENTS; r++) {
            float s = (float) Math.pow(
                    (double) r / SEGMENTS, 1.35);
            centres[r] = start.lerp(end, s);
            double rowDist = centres[r].distanceTo(cam);
            widths[r] = nearHalfWidth(
                    halfWidth * widthProfile(s),
                    rowDist, gate, core);
            // Sheath brightens toward the core colour
            // mid-beam; core stays pure.
            float mix = lengthGradient
                    ? 0.30f * (float) Math.sin(Math.PI * s) : 0f;
            colours[r][0] = lerpChannel(rgb, brightRgb, 16, mix);
            colours[r][1] = lerpChannel(rgb, brightRgb, 8, mix);
            colours[r][2] = lerpChannel(rgb, brightRgb, 0, mix);
            colours[r][3] = peakAlpha * alphaProfile(s)
                    * nearAlphaMul(rowDist, gate, core);
        }
        for (int r = 0; r < SEGMENTS; r++) {
            float w0 = widths[r];
            float w1 = widths[r + 1];
            for (int c = 0; c < COLUMNS.length - 1; c++) {
                float u0 = COLUMNS[c], u1 = COLUMNS[c + 1];
                vertex(buffer, mat, centres[r], side,
                        u0 * w0, colours[r],
                        crossAlpha(u0));
                vertex(buffer, mat, centres[r], side,
                        u1 * w0, colours[r],
                        crossAlpha(u1));
                vertex(buffer, mat, centres[r + 1], side,
                        u1 * w1, colours[r + 1],
                        crossAlpha(u1));
                vertex(buffer, mat, centres[r + 1], side,
                        u0 * w1, colours[r + 1],
                        crossAlpha(u0));
            }
        }
    }

    private static float lerpChannel(int a, int b, int shift,
                                     float t) {
        float ca = ((a >> shift) & 255) / 255f;
        float cb = ((b >> shift) & 255) / 255f;
        return ca + (cb - ca) * t;
    }

    private static void vertex(BufferBuilder buffer, Matrix4f mat,
            Vec3 centre, Vec3 side, double offset,
            float[] colour, float crossA) {
        buffer.vertex(mat,
                (float) (centre.x + side.x * offset),
                (float) (centre.y + side.y * offset),
                (float) (centre.z + side.z * offset))
                .color(colour[0], colour[1], colour[2],
                        colour[3] * crossA)
                .endVertex();
    }
}
