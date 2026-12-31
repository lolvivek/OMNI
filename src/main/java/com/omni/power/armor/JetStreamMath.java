package com.omni.power.armor;

/**
 * Pure shape/budget maths for GEOMETRY suit jet streams
 * (dev21 QA loop 2). Particle jets failed twice in proof:
 * cruise/boost cohorts trailed into the third-person
 * camera and perspective-ballooned into giant detached
 * cyan orbs, hover/palm sprites read as white blobs, not
 * streams. Sprites near a camera cannot be shaped, so the
 * jet itself is now tapered ribbon geometry (client/
 * JetStreamRenderer, BeamRenderer-style crossed ribbons:
 * white core inside a cyan/orange sheath), pinned to the
 * posed sole/palm anchor every frame. Particles survive
 * only as tiny short sparks (<=0.05 quad, see spark*
 * below). No Minecraft imports: unit-tested in TestOmni.
 */
public final class JetStreamMath {
    private JetStreamMath() {}

    /** Boot stream length in blocks by state (factor =
     *  spool/landing 0..1). Shorter than the particle
     *  lengths on purpose: geometry reads at full length
     *  from every angle, and a cruise/boost tip that
     *  reaches toward the trailing camera is exactly what
     *  ballooned before. Hover small-medium, cruise/boost
     *  stretch with speed, brake = short wide flare. */
    public static float jetLength(boolean boost, boolean cruise,
                                  boolean brake, float factor) {
        float base = boost ? 2.45f : cruise ? 1.90f
                : brake ? 1.05f : 1.25f;
        return base * Math.max(0f, Math.min(1f, factor));
    }

    /**
     * Continuous particle-jet length from the smoothed
     * flight weights (hover 1.35 -> cruise 1.95 ->
     * afterburner 2.60, brake flare short 1.15, descend
     * 1.55). The discrete jetLength() above popped the
     * stream length on the exact tick the classifier
     * crossed a threshold; this lerps with cruiseW/
     * burnW/brakeW so length grows/shrinks with the pose.
     */
    public static float jetLengthContinuous(float cruiseW,
            float burnW, float brakeW, float descendW,
            float factor) {
        float len = 1.35f + 0.60f * clamp01(cruiseW);
        len = lerp(len, 1.55f, clamp01(descendW) * 0.8f);
        len = lerp(len, 1.15f, clamp01(brakeW));
        len = lerp(len, 2.60f, clamp01(burnW));
        return len * clamp01(factor);
    }

    /**
     * Palm-jet weight 0..1, continuous: full in hover/
     * takeoff, fades out as cruise sweeps the arms back
     * (concept cruise = sole jets only), back FULL in
     * afterburner (concept panel 03 sole+palms, arms
     * tucked), partial in brake flare. No state gate, so
     * palms never pop on/off mid-transition.
     */
    public static float palmWeight(float cruiseW,
            float burnW, float brakeW) {
        float hover = (1f - clamp01(cruiseW))
                * (1f - clamp01(brakeW) * 0.45f);
        return clamp01(hover + clamp01(burnW)
                + clamp01(brakeW) * 0.35f);
    }

    /** Thrust 0..1 for particle count/life scaling:
     *  hover 0.50, cruise 0.80, afterburner 1.0 (denser,
     *  longer), brake 0.70 flare. */
    public static float thrustWeight(float cruiseW,
            float burnW, float brakeW) {
        return clamp01(0.50f + 0.30f * clamp01(cruiseW)
                + 0.35f * clamp01(burnW)
                + 0.20f * clamp01(brakeW)
                - 0.15f * clamp01(cruiseW)
                        * clamp01(brakeW));
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    /** Palm stabiliser stream = this fraction of the boot
     *  length (hover/takeoff only; boots carry thrust). */
    public static final float PALM_LENGTH_FRACTION = 0.55f;

    /** White core dies at this fraction of the sheath
     *  length, so the tip is pure cyan/orange taper. */
    public static final float CORE_LENGTH_FRACTION = 0.72f;

    /** White core half-width as a fraction of the sheath
     *  half-width at the same point. */
    public static final float CORE_WIDTH_FRACTION = 0.45f;

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /**
     * Width along the stream, s = 0 at the nozzle (sole/
     * palm centre), 1 at the tip, as a multiplier of the
     * peak half-width: narrow at the nozzle (0.62, matches
     * the nozzle opening, no skirt over the boot), bulge
     * to full width at s=0.18, then a long taper to a
     * point. Never negative, tip exactly 0.
     */
    public static float widthProfile(float s) {
        float c = Math.max(0f, Math.min(1f, s));
        if (c < 0.18f) {
            return 0.62f + 0.38f * smooth(c / 0.18f);
        }
        float t = (c - 0.18f) / 0.82f;
        return (float) Math.pow(1f - t, 0.75);
    }

    /**
     * Alpha along the stream: near-full at the nozzle so
     * the stream visibly leaves the sole/palm (no detached
     * gap), full through the bulge, smooth fade to 0 at
     * the tip (dies as a point, never a cut tube end
     * floating toward the camera).
     */
    public static float alphaProfile(float s) {
        float c = Math.max(0f, Math.min(1f, s));
        if (c < 0.08f) return 0.85f + 0.15f * smooth(c / 0.08f);
        if (c <= 0.55f) return 1f;
        return 1f - smooth((c - 0.55f) / 0.45f);
    }

    /** Alpha across the ribbon width, u in -1..1:
     *  gaussian-ish soft edge, 1 centre, 0 rim (same
     *  falloff as BeamRenderer.crossAlpha). */
    public static float crossAlpha(float u) {
        float a = Math.max(0f, 1f - u * u);
        return (float) Math.pow(a, 1.5);
    }

    /** Subtle thrust flicker (length/width multiplier):
     *  +-4% at ~7Hz, phase per stream. Alive, never the
     *  jitter/stutter the owner rejected. timeTicks is
     *  fractional (gameTime + partialTick). */
    public static float flicker(double timeTicks, double phase) {
        return 1f + 0.04f * (float) Math.sin(
                timeTicks * 2.2 + phase);
    }

    // ---- Third-person trailing-camera guard ----
    // In cruise/boost the boot axis points back at the
    // trailing camera. Fixed world-space width already
    // stops sprite ballooning, but a tip that ends close
    // to the camera still fills the frame. Two locks:
    // (1) length is clamped so the tip stays at least
    // MIN_TIP_CAM_DIST from the camera; (2) alpha fades
    // out as the nozzle itself gets very close (camera
    // squeezed against a wall).

    /** Closest the stream tip may come to the camera. */
    public static final double MIN_TIP_CAM_DIST = 1.5;

    /**
     * Clamp stream length so the tip stays >=
     * MIN_TIP_CAM_DIST from the camera. nozzleToCam =
     * camera - nozzle (blocks), axis = unit stream
     * direction. Pointing away / sideways = unclamped;
     * pointing at the camera = shortened, never negative.
     */
    public static float cameraClampedLength(float length,
            double axisX, double axisY, double axisZ,
            double toCamX, double toCamY, double toCamZ) {
        if (!(length > 0f)) return 0f;
        double distSqr = toCamX * toCamX + toCamY * toCamY
                + toCamZ * toCamZ;
        double minSqr = MIN_TIP_CAM_DIST * MIN_TIP_CAM_DIST;
        if (distSqr <= minSqr) return 0f; // nozzle at camera
        double along = axisX * toCamX + axisY * toCamY
                + axisZ * toCamZ; // axis . (cam - nozzle)
        if (along <= 0) return length; // away from camera
        // |toCam - L*axis|^2 = minSqr, smaller root.
        double disc = along * along - (distSqr - minSqr);
        if (disc <= 0) return length; // never gets that close
        double maxLen = along - Math.sqrt(disc);
        return (float) Math.max(0.0, Math.min(length, maxLen));
    }

    /** Alpha multiplier by nozzle-camera distance: 0 at
     *  the camera, full from 1.8 blocks out. Normal
     *  third-person (~4 blocks) is always 1. */
    public static float nearCameraFade(double nozzleDist) {
        if (!Double.isFinite(nozzleDist)) return 0f;
        return smooth((float) ((nozzleDist - 0.5) / 1.3));
    }

    // ---- Tiny spark particles (the only jet particles) ----

    /** Spark quad size: a pinprick, never a blob. */
    public static final float SPARK_SIZE = 0.05f;
    /** Spark lifetime ticks. */
    public static final int SPARK_LIFE = 4;
    /** Boot spark every N ticks per boot (staggered). */
    public static final int BOOT_SPARK_PERIOD = 3;
    /** Palm spark every N ticks per palm (staggered). */
    public static final int PALM_SPARK_PERIOD = 4;

    /** Emit a spark from this nozzle this tick? Stagger
     *  by stream index so both boots never pop together.
     *  Minimal particle setting = no sparks (geometry
     *  still draws; it is not a particle). */
    public static boolean sparkThisTick(boolean palm,
            int streamIndex, long tick, int quality) {
        if (quality == JetParticleMath.QUALITY_MINIMAL) {
            return false;
        }
        int period = palm ? PALM_SPARK_PERIOD
                : BOOT_SPARK_PERIOD;
        return Math.floorMod(tick + streamIndex, period) == 0;
    }

    /** Worst-case live jet sparks for one flyer:
     *  (2 boots/3t + 2 palms/4t) x 4t life, rounded up.
     *  Single digits - the stream is geometry now. */
    public static int worstCaseLiveSparks() {
        double perTick = 2.0 / BOOT_SPARK_PERIOD
                + 2.0 / PALM_SPARK_PERIOD;
        return (int) Math.ceil(perTick * SPARK_LIFE);
    }

    /** Quad budget per stream (both layers, both crossed
     *  ribbons): segments x column strips x 2 x 2. Pinned
     *  so a future segment bump is a deliberate choice. */
    public static int quadsPerStream(int segments,
                                     int columnStrips) {
        return segments * columnStrips * 4;
    }
}
