package com.omni.power.armor;

/**
 * Pure suit body-animation state classifier (dev17;
 * dev30: ground clips only - flight is procedural).
 * No Minecraft imports: unit-tested in TestOmni. The client
 * feeds it observable state (own + other players alike, so
 * multiplayer needs no extra packet) and plays the matching
 * playerAnimator clip; IDLE plays nothing, which is exactly
 * the pure Minecraft stance the owner asked for.
 */
public final class SuitAnimState {
    private SuitAnimState() {}

    public enum State {
        IDLE, WALK, RUN, HOVER, FAST_FLIGHT, BRAKE,
        TAKEOFF, LANDING, SLAM, SUITUP
    }

    /** Horizontal speed (blocks/tick) where hover becomes
     *  fast flight. Hysteresis is deliberate: entering at
     *  0.30 and leaving at 0.20 stops the hover/fast clip
     *  restarting every tick around one threshold (the
     *  arm-sweep snap/jitter seen in frame strips). */
    public static final double FAST_FLIGHT_SPEED = 0.30;
    public static final double FAST_FLIGHT_EXIT_SPEED = 0.20;
    /** Fall speed (blocks/tick, negative) at touchdown that
     *  reads as a superhero slam instead of a normal landing. */
    public static final double SLAM_FALL_SPEED = -0.85;
    public static final int TAKEOFF_TICKS = 12;
    public static final int LANDING_TICKS = 22;
    public static final int SLAM_TICKS = 24;
    public static final int SUITUP_TICKS = 38;

    /**
     * @param worn        suit worn in Battle
     * @param flying      suit flight active
     * @param onGround    touching ground
     * @param horizSpeed  horizontal speed, blocks/tick
     * @param sprinting   sprinting (ground run)
     * @param ticksSinceTakeoff  -1 if not just took off
     * @param ticksSinceLanding  -1 if not just landed
     * @param landingFallSpeed   fall speed at touchdown (<=0)
     */
    public static State classify(boolean worn, boolean flying,
            boolean onGround, double horizSpeed,
            boolean sprinting, int ticksSinceTakeoff,
            int ticksSinceLanding, double landingFallSpeed) {
        return classify(worn, flying, onGround, horizSpeed, sprinting,
                ticksSinceTakeoff, ticksSinceLanding, landingFallSpeed, -1);
    }

    /** dev24: assemblyAge 0..37 = suit-up body pose. */
    public static State classify(boolean worn, boolean flying,
            boolean onGround, double horizSpeed,
            boolean sprinting, int ticksSinceTakeoff,
            int ticksSinceLanding, double landingFallSpeed,
            long assemblyAge) {
        if (!worn) return State.IDLE;
        if (assemblyAge >= 0 && assemblyAge < SUITUP_TICKS
                && onGround && !flying) {
            return State.SUITUP;
        }
        if (ticksSinceLanding >= 0
                && ticksSinceLanding < SLAM_TICKS
                && onGround && !flying
                && landingFallSpeed <= SLAM_FALL_SPEED) {
            return State.SLAM;
        }
        if (ticksSinceLanding >= 0
                && ticksSinceLanding < LANDING_TICKS
                && onGround && !flying) {
            return State.LANDING;
        }
        // Dev30 ONE pose owner in flight: no playerAnimator
        // clip while flying (hover/cruise/afterburner/brake/
        // takeoff). The clips only posed joints upright
        // (fast-flight torso pitch 2deg) while the procedural
        // root transform owned the plank, and applyPose
        // skipped the procedural joints whenever a clip owned
        // them - two owners, and any root-transform hiccup
        // left the exact owner-video pose: upright body, arms
        // down, jets anchored to a flat pose that was not
        // rendered. SuitPoseClient (root + joints, continuous
        // weights) is now the ONLY flight pose; ground clips
        // (suitup/landing/slam) below are untouched.
        if (flying) return State.IDLE;
        // Dev22: grounded walk/run = vanilla Minecraft
        // run cycle base (no clip, no bounce/jumping).
        return State.IDLE;
    }

    /**
     * Full flight classifier with previous-state hysteresis
     * plus explicit afterburner/brake intent. Brake wins
     * over cruise/afterburner; afterburner always reads as
     * the arrow pose even when aiming steeply (horizontal
     * speed alone can read low). Takeoff is interruptible:
     * a fast/braking launch never waits in the hover-ending
     * takeoff clip and then snaps into cruise.
     */
    public static State classify(State previous, boolean worn,
            boolean flying, boolean onGround, double horizSpeed,
            boolean sprinting, boolean afterburning,
            boolean braking, int ticksSinceTakeoff,
            int ticksSinceLanding, double landingFallSpeed,
            long assemblyAge) {
        if (!worn) return State.IDLE;
        if (assemblyAge >= 0 && assemblyAge < SUITUP_TICKS
                && onGround && !flying) {
            return State.SUITUP;
        }
        if (ticksSinceLanding >= 0
                && ticksSinceLanding < SLAM_TICKS
                && onGround && !flying
                && landingFallSpeed <= SLAM_FALL_SPEED) {
            return State.SLAM;
        }
        if (ticksSinceLanding >= 0
                && ticksSinceLanding < LANDING_TICKS
                && onGround && !flying) {
            return State.LANDING;
        }
        // Dev30: flying = IDLE = no clip (see above).
        // Brake/afterburner/takeoff are procedural weights
        // in SuitPoseClient, never clip states any more.
        return State.IDLE;
    }

    /** Animation resource path suffix, null for IDLE. */
    public static String clipName(State state) {
        return switch (state) {
            // Dev30+: walk/run/flight poses are procedural/
            // vanilla-owned; their old clips are deleted, so
            // these states must never name a missing clip
            // (missing clip = stance blended to nothing).
            case IDLE, WALK, RUN, HOVER, FAST_FLIGHT, BRAKE,
                    TAKEOFF -> null;
            case LANDING -> "suit_landing";
            case SLAM -> "suit_slam";
            case SUITUP -> "suit_suitup";
        };
    }

    /** Blend ticks when entering a state. Flight blends
     *  are long enough for arms/legs/body to travel as one
     *  motion (hover arms ~38deg to cruise ~68deg cannot
     *  crossfade honestly in 5 ticks), short enough to
     *  still answer the keys. */
    public static int fadeTicks(State state) {
        return switch (state) {
            case IDLE -> 8;
            case LANDING, SLAM -> 6;
            case SUITUP -> 4;
            case TAKEOFF -> 6;
            case WALK, RUN -> 6;
            case HOVER, FAST_FLIGHT -> 10;
            case BRAKE -> 8;
        };
    }

    /** Minimum dwell before hover/cruise/brake may flip
     *  again. Landing/slam/takeoff/brake entry are exempt
     *  in the caller; this only damps threshold chatter. */
    public static boolean dwellSatisfied(State previous,
            State next, int ticksInPrevious) {
        if (previous == next) return true;
        boolean flightPair = (previous == State.HOVER
                || previous == State.FAST_FLIGHT
                || previous == State.BRAKE)
                && (next == State.HOVER
                || next == State.FAST_FLIGHT);
        return !flightPair || ticksInPrevious >= 8;
    }
}
