package com.omni.power.armor;

/**
 * Which vanilla body parts stay visible while the suit
 * assembles / folds away (pure logic, no Minecraft imports,
 * headless-tested in TestOmni).
 *
 * The dev3 bug: ClientSetup hid the WHOLE vanilla player
 * model the tick Battle started, while the GeckoLib
 * assembly clip was still flying the plates in (scale 0.01,
 * offset from the body) - so the player was invisible until
 * the suit locked on, and again while it folded away.
 *
 * Fix: a body part hides only once its suit plate has
 * LOCKED over it, and reappears the tick its plate starts
 * leaving during folding. Thresholds are the keyframe times
 * in assets/omni/animations/suit/suit.animation.json
 * (20 ticks = 1s), position channel reaching [0,0,0] for
 * assembly / leaving [0,0,0] for folding:
 *
 *   part       assembly lock      folding reveal
 *   left leg   0.60s = 12t        0.85s = 17t
 *   right leg  0.65s = 13t        0.85s = 17t
 *   body       0.80s = 16t        0.75s = 15t
 *   left arm   1.00s = 20t        0.65s = 13t
 *   right arm  1.05s = 21t        0.65s = 13t
 *   head       1.70s = 34t *      0t **
 *
 * Boots lock earlier (left 0.45s/9t, right 0.50s/10t) but
 * the vanilla leg is ONE part covering thigh+shin+foot, so
 * it waits for the leg plate, not the boot - hiding at boot
 * lock would erase the bare thigh for 3 ticks.
 *
 * * Head: the helmet plate locks at 1.25s/25t, but the
 *   assembly clip holds the faceplate open (rot 100) until
 *   1.25s and swings it shut 1.25s -> 1.70s. Hiding the head
 *   at helmet lock would show an empty helmet through the
 *   open visor, so the head hides when the faceplate is
 *   fully shut (34t) - and never hides at all while the
 *   faceplate state is open (real face, assembled behaviour
 *   unchanged).
 * ** Folding head: the folding clip swings the faceplate
 *   open first (0 -> 0.35s) while the helmet still sits on
 *   the head (leaves at 0.55s), so the head must be visible
 *   from fold tick 0 or the visor opens onto nothing.
 *
 * If the model workstream retimes the assembly/folding
 * clips, update these tables and the TestOmni pins together.
 */
public final class SuitAssemblyVisibility {
    private SuitAssemblyVisibility() {}

    /** Vanilla player-model parts the suit covers. */
    public enum Part {
        HEAD, BODY, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG
    }

    /** Helmet plate lock (1.25s); head skin still shows
     *  through the closing faceplate until HEAD lock. */
    public static final int HELMET_LOCK_TICKS = 25;

    /** Assembly age (ticks) at/after which this body part
     *  is covered by its locked plate and may hide. */
    public static int lockTick(Part part) {
        return switch (part) {
            case LEFT_LEG -> 12;
            case RIGHT_LEG -> 13;
            case BODY -> 16;
            case LEFT_ARM -> 20;
            case RIGHT_ARM -> 21;
            case HEAD -> 34; // faceplate fully shut
        };
    }

    /** Folding age (ticks) at/after which this body part
     *  must be visible again (its plate starts leaving). */
    public static int foldRevealTick(Part part) {
        return switch (part) {
            case HEAD -> 0; // faceplate opens first
            case LEFT_ARM, RIGHT_ARM -> 13;
            case BODY -> 15;
            case LEFT_LEG, RIGHT_LEG -> 17;
        };
    }

    /**
     * Body part visible during assembly / assembled?
     * Age 0 (and any negative/clock-skew age) = everything
     * visible; each part hides at its lock tick; assembled
     * (age >= ASSEMBLY_TICKS, incl. Long.MAX_VALUE for
     * late viewers / self fallback) = dev3 behaviour: all
     * hidden except the head with the faceplate open.
     */
    public static boolean visibleAssembling(Part part,
                                            long assemblyAgeTicks,
                                            boolean faceplateOpen) {
        if (part == Part.HEAD && faceplateOpen) return true;
        return assemblyAgeTicks < lockTick(part);
    }

    /**
     * Body part visible while folding away? Hidden only
     * while its plate still fully covers it; visible from
     * the tick the plate starts leaving, so there is never
     * a frame with neither plate nor body. Unknown/negative
     * fold age fails visible (never invisible).
     */
    public static boolean visibleFolding(Part part,
                                         long foldAgeTicks,
                                         boolean faceplateOpen) {
        if (part == Part.HEAD && faceplateOpen) return true;
        if (foldAgeTicks < 0) return true;
        return foldAgeTicks >= foldRevealTick(part);
    }

    /** Single entry point for the render code. */
    public static boolean bodyVisible(Part part,
                                      long assemblyAgeTicks,
                                      boolean folding,
                                      long foldAgeTicks,
                                      boolean faceplateOpen) {
        return folding
                ? visibleFolding(part, foldAgeTicks, faceplateOpen)
                : visibleAssembling(part, assemblyAgeTicks,
                        faceplateOpen);
    }
}
