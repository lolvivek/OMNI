package com.omni.power;

import com.omni.power.armor.SuitFlightMath;

/**
 * Pure STORM FLY maths (TEMPEST slot 4, dev12 - replaces
 * Thunder Dash). No Minecraft imports, headless-tested in
 * TestOmni. Server glue lives in StormFly; the client pose
 * application lives in client/StormFlyClient + CastLayer.
 *
 * Controls are the ARCHEART suit-flight controls (owner):
 * WASD + Jump steer the hover (vanilla flying abilities),
 * hold SPRINT = surge toward the AIM vector including
 * pitch (aim up + Sprint climbs high, aim down dives),
 * hold SNEAK = controlled descend/land (brake wins over
 * surge), sneak+jump cancels to hover. No jet flames:
 * low capped thunder arcs/sparks only (StormFly).
 *
 * Launch (owner clarifications 2026-12-26): cast rises to
 * a LOW hover ~8 blocks above the ground (6-10 band) and
 * holds there - it does NOT throw you high. Climbing
 * higher is the player's job: aim up + Sprint surge.
 * Cast while already higher (cliff/fall rescue) hovers in
 * place instead of being dragged down to the band.
 */
public final class StormFlyMath {
    private StormFlyMath() {}

    /** Flight length: 12s. */
    public static final int DURATION_TICKS = 240;
    /** Cooldown from cast: 18s (Ability exception). Full
     *  flight therefore leaves ~6s grounded before recast. */
    public static final int COOLDOWN_TICKS = 160;
    /** Upfront stamina (Ability cost; tier discount in
     *  OmniLogic applies on top, like every move). */
    public static final float UPFRONT_COST = 20f;
    /** Minimum stamina left AFTER the upfront cost to
     *  start (else the cast refunds - no 1-tick flight). */
    public static final float MIN_START_STAMINA = 5f;
    /** Stamina drain per second by state. Regen is paused
     *  while storm-flying (ModEvents), so these are exact:
     *  12s hover = 30 drain + 20 upfront; full surge the
     *  whole flight = 60 drain + 20 upfront. */
    public static final float DRAIN_HOVER_PER_SECOND = 2.5f;
    public static final float DRAIN_SURGE_PER_SECOND = 5.0f;
    public static final float DRAIN_BRAKE_PER_SECOND = 1.5f;

    /** Initial hover height above ground (owner: 6-10,
     *  target ~8). */
    public static final double HOVER_HEIGHT = 8.0;
    /** Launch assist window: rise eases into the hover
     *  band well inside this; a low ceiling just ends the
     *  assist early and the hover holds under it. */
    public static final int LAUNCH_TICKS = 40;
    /** Launch rise cap: 0.60 b/t = 12 b/s, eased near the
     *  target so arrival never overshoots into a bounce. */
    public static final double LAUNCH_RISE_CAP = 0.60;
    /** Within this of the hover target the launch is done. */
    public static final double LAUNCH_ARRIVE_EPS = 0.35;
    /** Ticks after a GROUNDED start where touching ground
     *  does not end flight (the rise has to leave first). */
    public static final long TAKEOFF_GRACE_TICKS = 10L;

    /** Sprint surge top speed: 1.25 b/t = 25 b/s (suit
     *  afterburner is 1.6 - storm flight is the lighter,
     *  shorter mobility tool). Hard cap every tick. */
    public static final double SURGE_CAP = 1.25;
    /** Surge spool toward aim*cap per tick (~90% in 15t):
     *  a gust taking you, not a teleport snap. */
    public static final double SURGE_LERP = 0.14;

    /** Fall-damage grace after flight ends airborne
     *  (timeout/stamina/recast): landing from the flight
     *  never hurts; cleared early on touchdown. */
    public static final int FALL_GRACE_TICKS = 160;
    /** Gentle-exit slow falling (timeout/stamina end). */
    public static final int SLOW_FALL_TICKS = 60;

    // Particle caps (owner: lightning LOW amount). These
    // are ceilings the server FX stays under, pinned by
    // tests so a later "make it prettier" cannot swarm.
    public static final int LAUNCH_SPARKS = 24;
    public static final int LAUNCH_PURPLE = 6;
    public static final int TRAIL_SPARKS = 2;
    public static final int TRAIL_INTERVAL_TICKS = 4;
    public static final int ARC_INTERVAL_TICKS = 12;
    public static final int LAND_SPARKS = 12;

    /** Why Storm Fly cannot start (NONE = it can). One
     *  pure gate for the server; the cast refunds + hints
     *  on anything else. Normal AND Battle both fly (the
     *  old dash was non-violent too); a worn suit owns
     *  flight instead (suit double-jump), so storm flight
     *  refuses under a suit rather than fighting its pose. */
    public enum StartBlock {
        NONE, ALREADY_FLYING, SUIT_WORN, SPECTATOR,
        IN_WATER, PASSENGER, FALL_FLYING, LOW_STAMINA
    }

    public static StartBlock startBlock(boolean alreadyFlying,
                                        boolean suitWorn,
                                        boolean spectator,
                                        boolean inWater,
                                        boolean passenger,
                                        boolean fallFlying,
                                        float staminaAfterCost) {
        if (alreadyFlying) return StartBlock.ALREADY_FLYING;
        if (spectator) return StartBlock.SPECTATOR;
        if (suitWorn) return StartBlock.SUIT_WORN;
        if (inWater) return StartBlock.IN_WATER;
        if (passenger) return StartBlock.PASSENGER;
        if (fallFlying) return StartBlock.FALL_FLYING;
        if (staminaAfterCost < MIN_START_STAMINA) {
            return StartBlock.LOW_STAMINA;
        }
        return StartBlock.NONE;
    }

    /**
     * Hover Y to rise to on cast. groundTopY is the top
     * face of the ground below (NaN = no ground found,
     * e.g. over the void: hover ~2 above cast height).
     * Already at/above the band = hover in place (rescue
     * cast while falling off a cliff never drags you down).
     */
    public static double hoverTargetY(double currentY,
                                      double groundTopY) {
        if (Double.isNaN(groundTopY)) return currentY + 2.0;
        double band = groundTopY + HOVER_HEIGHT;
        return Math.max(currentY, band);
    }

    /**
     * One launch-assist tick of vertical velocity: ease
     * toward the hover target, capped, never pushing down
     * (gravity/hover owns settling) and never overshooting
     * past the target in one tick.
     */
    public static double launchRiseVelocity(double currentY,
                                            double targetY,
                                            double currentVy) {
        double gap = targetY - currentY;
        if (gap <= LAUNCH_ARRIVE_EPS) {
            // Arrived: never carry rise speed past the band.
            return Math.min(currentVy, Math.max(gap, 0.0));
        }
        double want = Math.min(LAUNCH_RISE_CAP,
                Math.max(0.18, gap * 0.22));
        // Smooth spool from rest, hard cap always.
        double vy = currentVy + (want - currentVy) * 0.35;
        return Math.min(Math.min(vy, LAUNCH_RISE_CAP), gap);
    }

    /** Launch assist still running? Ends on arrival, on
     *  timeout (low ceiling), or the moment the player
     *  takes over with surge/brake (their input wins). */
    public static boolean launchActive(long ticksSinceStart,
                                       double currentY,
                                       double targetY,
                                       boolean surging,
                                       boolean braking) {
        return ticksSinceStart < LAUNCH_TICKS
                && targetY - currentY > LAUNCH_ARRIVE_EPS
                && !surging && !braking;
    }

    /**
     * One surge tick: lerp velocity toward aim*SURGE_CAP,
     * hard-clamped. Aim is the look vector including pitch
     * (SuitFlightMath.lookVector): aim up climbs, aim down
     * dives, level cruises - exactly the suit afterburner
     * contract at storm speed.
     */
    public static double[] surgeVelocity(double[] current,
                                         double[] look) {
        double[] next = new double[3];
        for (int i = 0; i < 3; i++) {
            double target = look[i] * SURGE_CAP;
            next[i] = current[i]
                    + (target - current[i]) * SURGE_LERP;
        }
        return SuitFlightMath.clampVelocity(next, SURGE_CAP);
    }

    /** Surge gate (Sprint-key intent; brake wins). */
    public static boolean canSurge(boolean sprintHeld,
                                   boolean stormFlying,
                                   boolean braking,
                                   boolean inWater,
                                   boolean passenger,
                                   boolean spectator) {
        return sprintHeld && stormFlying && !braking
                && !inWater && !passenger && !spectator;
    }

    /** Sneak-descend gate (sneak server-observed; jump
     *  held cancels to hover, same as suit flight). */
    public static boolean canBrake(boolean sneakDown,
                                   boolean jumpHeld,
                                   boolean stormFlying,
                                   boolean inWater,
                                   boolean passenger,
                                   boolean spectator) {
        return sneakDown && !jumpHeld && stormFlying
                && !inWater && !passenger && !spectator;
    }

    /** Drain for one tick in the given state. */
    public static float drainPerTick(boolean surging,
                                     boolean braking) {
        float perSecond = surging ? DRAIN_SURGE_PER_SECOND
                : braking ? DRAIN_BRAKE_PER_SECOND
                : DRAIN_HOVER_PER_SECOND;
        return perSecond / 20f;
    }

    /** Touchdown ends flight? Only past the takeoff grace
     *  of a grounded start (launch rise leaves first). */
    public static boolean touchdownEnds(boolean onGround,
                                        long ticksSinceStart,
                                        boolean startedGrounded) {
        if (!onGround) return false;
        return !startedGrounded
                || ticksSinceStart > TAKEOFF_GRACE_TICKS;
    }

    /** Fall damage cancelled? While flying, and through
     *  the landing grace after an airborne end. */
    public static boolean fallDamageCancelled(
            boolean stormFlying, long nowTick,
            long fallGraceEndTick) {
        return stormFlying || nowTick < fallGraceEndTick;
    }

    /**
     * Storm hover pose (radians, vanilla model-part
     * conventions: arm/leg xRot + = backward, zRot outward
     * right + / left -; body xRot + = lean forward; body
     * pitch does NOT carry limbs, so limb pitch is world
     * pitch). Upright storm-rider, not the suit plank:
     * hover = arms out-down as stabilisers, legs trailing
     * staggered; surge = lean in, arms swept back, legs
     * straight trail; brake = upright, arms wide palms-
     * down, one leg forward. Bank tilts the whole figure
     * with asymmetric arms (wing plane). bob = small
     * vertical hover sway applied as a render translate.
     */
    public record Pose(float bodyX, float bodyZ,
                       float headX, float headZ,
                       float rightArmX, float rightArmZ,
                       float leftArmX, float leftArmZ,
                       float rightLegX, float rightLegZ,
                       float leftLegX, float leftLegZ,
                       float bob) {}

    public static Pose pose(double horizSpeed, double vy,
                            boolean surging, boolean braking,
                            double bank, long ageTicks) {
        double sn = clamp(horizSpeed / SURGE_CAP, 0, 1);
        double bk = clamp(bank, -1, 1);
        double lean;
        double armX, armOut;
        double legR, legL;
        if (braking) {
            lean = -0.04;
            armX = -0.18;
            armOut = 0.88;
            legR = -0.28;
            legL = 0.12;
        } else if (surging) {
            lean = 0.52;
            armX = 0.88;
            armOut = 0.34;
            legR = 0.38;
            legL = 0.30;
        } else {
            lean = 0.10 + 0.30 * sn;
            armX = 0.22 + 0.40 * sn;
            armOut = 0.58 - 0.16 * sn;
            legR = 0.20 + 0.16 * sn;
            legL = 0.02 + 0.20 * sn;
        }
        // Rising = more upright (launch), sinking = lean in.
        lean -= clamp(vy, -0.5, 0.6) * 0.18;
        double bob = braking
                ? Math.sin(ageTicks * 0.22) * 0.020
                : surging
                ? Math.sin(ageTicks * 0.30) * 0.010
                : Math.sin(ageTicks * 0.18) * 0.030;
        return new Pose(
                (float) lean,
                (float) (bk * 0.42),
                (float) (-lean * 0.62),
                (float) (-bk * 0.25),
                (float) armX,
                (float) (armOut - bk * 0.25),
                (float) armX,
                (float) (-armOut - bk * 0.25),
                (float) legR,
                (float) (0.07 - bk * 0.15),
                (float) legL,
                (float) (-0.07 - bk * 0.15),
                (float) bob);
    }

    /** Bank target from lateral velocity (blocks/tick,
     *  + = moving toward the player's right) + yaw rate
     *  (deg/render-step, + = turning right). Client-side
     *  smoothing lives in StormFlyClient. */
    public static double bankTarget(double lateralVel,
                                    double yawRateDeg) {
        return clamp(lateralVel * 1.6 + yawRateDeg * 0.03,
                -1, 1);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
