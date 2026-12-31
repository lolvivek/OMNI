package com.omni.power.armor;

/**
 * Pure shared maths for suit jets + suit-up snap sparks.
 * Dev21 QA loop 2: the jet STREAM is geometry now
 * (JetStreamMath + client/JetStreamRenderer) after
 * particle streams ballooned into detached orbs near
 * the third-person camera; this class keeps only what
 * both paths share - quality tiers, cull distances,
 * stream-axis alignment, the spark angular cap - plus
 * the suit-up snap/ignition timing. The old teardrop
 * particle-stream budget/shape methods are deleted.
 * No Minecraft imports: unit-tested in TestOmni.
 */
public final class JetParticleMath {
    private JetParticleMath() {}

    /** Vanilla particle setting tiers (ALL/DECREASED/MINIMAL). */
    public static final int QUALITY_ALL = 0;
    public static final int QUALITY_DECREASED = 1;
    public static final int QUALITY_MINIMAL = 2;

    public static final double FULL_DIST = 24.0;
    public static final double CULL_DIST = 48.0;

    /**
     * Hard angular-size cap for jet spark sprites:
     * rendered quad size may not exceed ~0.105 x camera
     * distance, so a spark trailing toward the
     * third-person camera keeps its screen size instead
     * of growing. Pure, unit-tested; applied via
     * OmniParticleOptions.angularCap.
     */
    public static float angularCap(float size, double dist) {
        if (!Float.isFinite(size) || size <= 0f) return 0f;
        double d = Double.isFinite(dist)
                ? Math.max(0.0, dist) : 0.0;
        return Math.min(size, (float) (0.015 + 0.055 * d));
    }

    /**
     * Tighter angular cap for beam / charge motes
     * (dev21 QA loop3): white star motes at a palm ~1
     * block from the eye (charge, release, spiral wrap)
     * read as huge white bubbles in FP - quad diameter
     * is 2x size, so a 0.114 spiral mote was a 0.23-
     * block white disc at arm's length. Cap 0.012 +
     * 0.038d: d=1 -> 0.050 quad, d=2 -> 0.088, full
     * size back by d~2.7; third-person motes (d>=3.2)
     * are never bound. Applied via
     * OmniParticleOptions.moteCap (client-local only).
     */
    public static float moteAngularCap(float size,
                                       double dist) {
        if (!Float.isFinite(size) || size <= 0f) return 0f;
        double d = Double.isFinite(dist)
                ? Math.max(0.0, dist) : 0.0;
        return Math.min(size, (float) (0.012 + 0.038 * d));
    }

    // ---- Jet stream alignment (dev21) ----

    /**
     * Blend a jet axis toward a target direction (both
     * unit-ish, target normalised here), writing the unit
     * result into out[3]. Cruise/boost boot jets align
     * opposite the velocity vector so the teardrop streams
     * trail exactly along the flight path instead of
     * drooping at the leg angle; brake jets swing
     * forward-down against travel; hover keeps the sole
     * axis (weight ~0). Degenerate target or weight 0
     * leaves the axis untouched. Pure, unit-tested.
     */
    public static void blendAxisToward(double[] axis,
            double tx, double ty, double tz, double weight,
            double[] out) {
        double w = Math.max(0.0, Math.min(1.0, weight));
        double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (w <= 0.0 || len < 1e-6) {
            out[0] = axis[0]; out[1] = axis[1];
            out[2] = axis[2];
            return;
        }
        double bx = axis[0] + (tx / len - axis[0]) * w;
        double by = axis[1] + (ty / len - axis[1]) * w;
        double bz = axis[2] + (tz / len - axis[2]) * w;
        double bl = Math.sqrt(bx * bx + by * by + bz * bz);
        if (bl < 1e-6) {
            out[0] = axis[0]; out[1] = axis[1];
            out[2] = axis[2];
            return;
        }
        out[0] = bx / bl; out[1] = by / bl; out[2] = bz / bl;
    }

    /** How strongly boot jets align to the flight path:
     *  hover 0 (sole-down stabilisers), cruise 0.65,
     *  afterburner 0.85 (full arrow trail). Brake uses its
     *  own forward-down target in SuitFlames. */
    public static double jetAlignWeight(float cruiseW,
                                        float burnW) {
        // Dev30: afterburner jets trail opposite travel
        // (concept panel 03 long parallel streams), cruise
        // mostly, hover keeps sole-down (speed gate caller).
        double w = 0.65 * Math.max(0f, Math.min(1f, cruiseW))
                + 0.35 * Math.max(0f, Math.min(1f, burnW));
        return Math.min(0.92, w);
    }

    // ---- Suit-up snap sparks + light timing (dev21) ----
    // Lock ticks mirror SuitAssemblyVisibility / the
    // assembly clip keyframes (20t = 1s): boots 9/10, legs
    // 12/13, body 16, arms 20/21, helmet 25 (LAST plate),
    // faceplate fully shut 34. Each lock gets a few small
    // orange snap sparks around that limb and nothing else
    // (QA fix: the Battle-toggle gold burst blob is
    // suppressed while a suit assembles/folds - see
    // OmniLogic.toggleMode). Eyes, core and palms all light
    // together AT THE END, when the faceplate shuts. The
    // glowmask is one whole-model pass, so it
    // stays dark through assembly and switches on at the
    // shut (never lit eyes on a still-flying helmet), and
    // dies the tick folding starts (faceplate opens first,
    // light out first - the exact reverse).

    /** Assembly ages (ticks) where a plate locks and snap
     *  sparks fire, in order. Helmet/faceplate are last. */
    public static final int[] ASSEMBLY_SNAP_TICKS = {
            9, 10, 12, 13, 16, 20, 21, 25, 34};

    /** Folding ages where a plate starts leaving and a
     *  smaller release spark fires: faceplate/helmet first,
     *  then arms, body, legs - assembly in reverse. */
    public static final int[] FOLD_SNAP_TICKS = {
            0, 11, 13, 15, 17};

    /** Faceplate fully shut: eyes + core + palms light,
     *  glowmask on. Nothing lights before this tick. */
    public static final int FACEPLATE_SHUT_TICK = 34;

    /** Ignition stage by assembly age: 0 dark through the
     *  whole assembly, 3 (eyes+core+palms lit) only once
     *  the faceplate has shut. Assembled age (incl.
     *  Long.MAX_VALUE late viewers) = 3. */
    public static int ignitionStage(long assemblyAgeTicks) {
        return assemblyAgeTicks >= FACEPLATE_SHUT_TICK ? 3 : 0;
    }

    /** Whole-model glow pass on? Only once the faceplate
     *  has shut (eyes light last); folding kills it at
     *  once. Assembled suits are unaffected. */
    public static boolean glowOn(long assemblyAgeTicks,
                                 boolean folding) {
        return !folding
                && assemblyAgeTicks >= FACEPLATE_SHUT_TICK;
    }

    /**
     * Snap sparks for one lock/release tick. Small, short
     * orange streaks - a mechanical snap read, never an
     * impact flash (owner rule). Biggest at the faceplate
     * shut and body lock, smallest at boots/fold releases.
     * Far LOD and the minimal particle setting halve it;
     * past the jet cull distance it is zero. Hard cap 8,
     * one tick only, so assembly can never spike the
     * particle budget the way a constant emitter could.
     */
    public static int snapSparkCount(int snapTick, boolean folding,
                                     double dist, int quality) {
        if (dist > CULL_DIST) return 0;
        int n;
        if (folding) {
            n = snapTick == 0 ? 3 : 4;
        } else {
            n = switch (snapTick) {
                case 9, 10 -> 4;          // boots
                case 12, 13 -> 5;         // legs
                case 16 -> 8;            // body/core
                case 20, 21 -> 5;         // arms/gauntlets
                case 25 -> 6;             // helmet
                case 34 -> 8;            // faceplate shut
                default -> 0;
            };
        }
        if (dist > FULL_DIST) n = Math.max(2, n / 2);
        if (quality == QUALITY_MINIMAL) n = Math.max(2, n / 2);
        return Math.min(8, n);
    }
}

