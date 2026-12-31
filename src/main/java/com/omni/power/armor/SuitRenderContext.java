package com.omni.power.armor;

/**
 * "Who is being rendered right now" for the suit renderer.
 *
 * Why this exists: GeckoLib armor rendering animates a shared
 * item singleton (SuitCoreItem), so the animation predicate
 * and the GeoModel cannot see WHICH player/design they are
 * drawing from the animatable alone. Rendering happens on one
 * thread, one player at a time, and animation processing runs
 * synchronously inside the render call - so SuitLayer fills
 * this in immediately before rendering and clears it after.
 * That is exact, not a race.
 *
 * Common code (no client imports) so SuitCoreItem's controller
 * predicates can read it without loading client classes on a
 * dedicated server. The same pattern is reusable for the
 * later GeckoLib migrations (Warden form, Soulforge weapons)
 * if they ever need per-entity context in a predicate.
 */
public final class SuitRenderContext {
    private SuitRenderContext() {}

    /** Design being drawn (null = none, model falls back). */
    public static SuitDesign design;
    public static boolean faceplateOpen;
    /** True once the faceplate state changed at least once
     *  since this viewer first saw the suit. Stops the
     *  "close" animation playing on first sight of a suit
     *  that was already closed. */
    public static boolean faceplateTouched;
    /** Ticks since assembly started; >= ASSEMBLY_TICKS (or
     *  negative) means fully assembled. */
    public static long assemblyAgeTicks = Long.MAX_VALUE;
    public static boolean folding;
    public static boolean moving;
    /** Sprinting on the ground: selects the GeckoLib "run"
     *  secondary clip over "walk" (dev12). Limb gait itself
     *  is procedural in SuitPoseClient, never in clips. */
    public static boolean sprinting;
    public static boolean flying;
    /** Emissive glow pass on/off for this render: distance
     *  culled by SuitLayer (>72 blocks the glow is invisible
     *  anyway) and strobed during thunder visor flicker. */
    public static boolean glowVisible = true;
    /** True during SuitLayer's second (emissive) render pass:
     *  SuitGeoModel then returns the _glowmask texture. The
     *  GeoRenderLayer route never drew in proof, so the glow
     *  reuses the proven main render path instead. */
    public static boolean glowPass;
    /** Cast clip state (dev12): AnimCategory ordinal of
     *  the cast being rendered, -1 = none; serial bumps
     *  per cast so the geo controller restarts the part
     *  clip even for repeat same-category casts; loop =
     *  hold/channel (pods/shield/core keep cycling while
     *  the Java pose holds its brace frame). */
    public static int castCategoryOrdinal = -1;
    public static long castSerial;
    public static boolean castLoop;

    public static final int ASSEMBLY_TICKS = 38; // 1.9s clip
    public static final int FOLDING_TICKS = 30; // 1.5s clip

    public static boolean assembling() {
        return assemblyAgeTicks >= 0
                && assemblyAgeTicks < ASSEMBLY_TICKS;
    }

    public static void clear() {
        design = null;
        faceplateOpen = false;
        faceplateTouched = false;
        assemblyAgeTicks = Long.MAX_VALUE;
        folding = false;
        moving = false;
        sprinting = false;
        flying = false;
        glowVisible = true;
        glowPass = false;
        castCategoryOrdinal = -1;
        castSerial = 0;
        castLoop = false;
    }
}
