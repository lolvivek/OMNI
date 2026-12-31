package com.omni.power.armor;

/**
 * Pure suit-flight / afterburner maths.
 * No Minecraft imports, so every number here is
 * headless-unit-tested in TestOmni. Server glue lives in
 * SuitLogic.tickFlight; boot/palm jet streams (geometry
 * ribbons) live in client/JetStreamRenderer - the old
 * particle-era flameSpawnInterval/flameThrust helpers were
 * deleted with the back/trap jets, nothing called them.
 *
 * Controls contract (owner correction 2026-12-25 18:29,
 * supersedes the same-day pure-Shift afterburner):
 * double-jump starts/stops suit flight; HOLDING the SPRINT
 * key (Ctrl default, whatever it is rebound to) while
 * suit-flying is the afterburner - it pushes the player
 * toward the AIM/look vector including pitch (aim down =
 * dive, aim up = climb). HOLDING the SNEAK key (Shift
 * default) while suit-flying is jet-controlled descend/
 * land: capped gentle sink, horizontal brake, flame flare,
 * touchdown exits flight. Sneak held + Jump PRESS =
 * faceplate toggle (FaceplateCombo, press consumed for
 * flight); holding both keys = descend+ascend cancel
 * (hover, no land toggle); if both
 * Sprint and Sneak are held the brake wins and the
 * afterburner (and its extra drain) cuts out.
 */
public final class SuitFlightMath {
    private SuitFlightMath() {}

    /** Double-tap Jump window (dev12 flight fix): the
     *  second press must land within 400ms of the first.
     *  Generous on purpose - client press sampling is
     *  tick-granular (50ms), so a tighter window ate real
     *  double-jumps. Used for the grounded early second
     *  tap (takeoff before the first jump leaves the
     *  ground) and for double-tap-to-land while flying. */
    public static final long DOUBLE_TAP_WINDOW_MS = 400L;
    /** Minimum total suit Power to START flight (and to
     *  afterburn). At/below it the HUD says why instead
     *  of silently doing nothing. */
    public static final float MIN_FLIGHT_POWER = 5f;
    /** Ticks after a GROUNDED start during which touching
     *  the ground does not exit flight (takeoff grace):
     *  an early second tap starts flight while the feet
     *  are still on the floor, and the touchdown exit
     *  used to kill it on the very next tick. */
    public static final long TAKEOFF_GRACE_TICKS = 10L;

    /** Why flight cannot start right now (NONE = it can).
     *  One pure gate shared by the server (authoritative)
     *  and the client HUD hint, so the reason the player
     *  reads is the reason the server would give.
     *  Creative is NOT a block: suit flight works in
     *  survival and creative; only spectator is out. */
    public enum FlightBlock {
        NONE, NO_SUIT, NORMAL_MODE, LOW_POWER,
        SPECTATOR, IN_WATER, PASSENGER
    }

    public static FlightBlock flightBlock(boolean battleMode,
                                          boolean hasSuit,
                                          float totalSuitPower,
                                          boolean spectator,
                                          boolean inWater,
                                          boolean passenger) {
        if (spectator) return FlightBlock.SPECTATOR;
        if (!hasSuit) return FlightBlock.NO_SUIT;
        if (!battleMode) return FlightBlock.NORMAL_MODE;
        if (totalSuitPower <= MIN_FLIGHT_POWER) {
            return FlightBlock.LOW_POWER;
        }
        if (inWater) return FlightBlock.IN_WATER;
        if (passenger) return FlightBlock.PASSENGER;
        return FlightBlock.NONE;
    }

    /** Two Jump presses = a double-tap? prevMs < 0 = no
     *  previous press. Same-millisecond presses (two
     *  clicks queued inside one client tick) count. */
    public static boolean isDoubleTap(long prevPressMs,
                                      long nowMs) {
        return prevPressMs >= 0 && nowMs >= prevPressMs
                && nowMs - prevPressMs <= DOUBLE_TAP_WINDOW_MS;
    }

    /** Should this Jump press START flight (not flying)?
     *  Yes on a double-tap (even if the second tap lands
     *  while still grounded - the early-tap case), and
     *  yes on any airborne press (jump, then Jump again
     *  in the air at any point of the arc, or a rescue
     *  press while falling). A single grounded press is
     *  just a normal jump. */
    public static boolean shouldStartFlight(long prevPressMs,
                                            long nowMs,
                                            boolean airborne) {
        return airborne || isDoubleTap(prevPressMs, nowMs);
    }

    /** Touchdown exit? Only once actually on the ground
     *  AND past the takeoff grace of a grounded start.
     *  Airborne starts get no grace: descending onto the
     *  floor lands, which is the intended way down. */
    public static boolean touchdownExitsFlight(
            boolean onGround, long ticksSinceStart,
            boolean startedGrounded) {
        if (!onGround) return false;
        return !startedGrounded
                || ticksSinceStart > TAKEOFF_GRACE_TICKS;
    }

    /** dev24 sneak-only land: ground contact while
     *  afterburning / sprint-held / plain flying is a
     *  skim, never a false land. Only sneak-descend
     *  touchdown exits flight. */
    public static boolean sneakLandExitsFlight(
            boolean onGround, long ticksSinceStart,
            boolean startedGrounded, boolean sneakHeld,
            boolean boostHeld) {
        return sneakHeld && !boostHeld
                && touchdownExitsFlight(onGround,
                        ticksSinceStart, startedGrounded);
    }

    /** Afterburner top speed: 1.6 blocks/tick = 32 b/s.
     *  Hard cap - boost velocity is clamped to this length
     *  every tick, whatever the client was doing. */
    public static final double BOOST_CAP = 2.1; // dev24 faster: 42 b/s
    /** Velocity smoothing toward look*cap, per tick.
     *  0.12 reaches ~90% of cap in ~18 ticks (0.9s):
     *  a jet spool-up, not a teleport snap. */
    public static final double BOOST_LERP = 0.16;
    /** Extra Power drain while afterburning, per second,
     *  on top of the speed-scaled flight drain (fast flight
     *  25 + 30 = ~55/s before multipliers). */
    public static final float BOOST_DRAIN_PER_SECOND = 12f;
    /** Afterburner needs strictly more than this much total
     *  suit Power (same threshold as starting flight).
     *  At/below it the boost cuts out; plain flight keeps
     *  going until Power hits 0 (dead suit, gentle exit). */
    public static final float BOOST_MIN_POWER = 5f;

    /**
     * Server gate for one afterburner tick. sprintHeld is
     * the client's Sprint-key intent (SuitFlightInputPacket,
     * change-only): vanilla isSprinting() cannot be the
     * trigger - sprint only starts with forward impulse and
     * cancels without it, so a pure Sprint-key hold in a
     * hover / aiming straight up or down would never boost.
     * The intent is only a held-key claim, like sneak: every
     * other input is server-observed, direction is
     * recomputed from server look angles, speed is capped
     * here, drain is charged server-side. braking (Sneak
     * descend) wins over boost when both keys are held.
     */
    public static boolean canAfterburn(boolean sprintHeld,
                                       boolean suitFlying,
                                       boolean suitWorn,
                                       float totalSuitPower,
                                       boolean inWater,
                                       boolean passenger,
                                       boolean spectator,
                                       boolean braking) {
        return sprintHeld && suitFlying && suitWorn
                && totalSuitPower > BOOST_MIN_POWER
                && !inWater && !passenger
                && !spectator && !braking;
    }

    /** Sneak-descend sink cap: -0.35 blocks/tick = -7 b/s.
     *  Hard floor - a dive braked with Sneak stops sinking
     *  faster than this the same tick (jet brake flare). */
    public static final double DESCEND_SPEED = -0.35;
    /** Touchdown flare sink within ~1 block of the ground:
     *  -0.12 b/t = -2.4 b/s, a soft set-down, no bounce. */
    public static final double TOUCHDOWN_SPEED = -0.12;
    /** Vertical spool toward the descend target per tick
     *  (from hover: -0.11, -0.18, -0.23... eases in). */
    public static final double DESCEND_LERP = 0.30;
    /** Horizontal velocity kept per braking tick: 0.80
     *  halves sideways drift in ~3 ticks, ~gone in 10. */
    public static final double BRAKE_DAMPING = 0.80;

    /**
     * Server gate for one sneak-descend/brake tick. Sneak
     * state is server-observed (vanilla input packet);
     * jumpHeld is client intent (SuitFlightInputPacket) so
     * sneak+jump cancels to hover instead of descending.
     * No Power gate: descending must stay available on a
     * nearly-dead suit as the safe way down (flight itself
     * exits gently at Power 0 either way).
     */
    public static boolean canDescend(boolean sneakDown,
                                     boolean jumpHeld,
                                     boolean suitFlying,
                                     boolean suitWorn,
                                     boolean inWater,
                                     boolean passenger,
                                     boolean spectator) {
        return sneakDown && !jumpHeld && suitFlying && suitWorn
                && !inWater && !passenger
                && !spectator;
    }

    /**
     * One sneak-descend tick of velocity: horizontal brake
     * damping, vertical eased toward the sink target and
     * hard-floored at it (never sinks faster, even braking
     * out of a full afterburner dive). nearGround swaps in
     * the touchdown flare target. Rising velocity (jump
     * released into sneak) is pulled down through the same
     * lerp, so there is no upward pop.
     * @param current current velocity {x,y,z} blocks/tick
     */
    public static double[] descendVelocity(double[] current,
                                           boolean nearGround) {
        double target = nearGround ? TOUCHDOWN_SPEED
                : DESCEND_SPEED;
        double y = current[1]
                + (target - current[1]) * DESCEND_LERP;
        return new double[]{current[0] * BRAKE_DAMPING,
                Math.max(target, y),
                current[2] * BRAKE_DAMPING};
    }

    /**
     * Minecraft look vector from yaw/pitch degrees.
     * Pitch positive = looking DOWN, so pitch +90 gives
     * y = -1 (straight down: Sprint-boost dive) and
     * pitch -90 gives y = +1 (straight up: climb).
     * @return unit vector {x, y, z}
     */
    public static double[] lookVector(double yawDeg, double pitchDeg) {
        double yaw = Math.toRadians(yawDeg);
        double pitch = Math.toRadians(pitchDeg);
        double cosPitch = Math.cos(pitch);
        return new double[]{
                -Math.sin(yaw) * cosPitch,
                -Math.sin(pitch),
                Math.cos(yaw) * cosPitch};
    }

    /** Clamp a velocity vector to a maximum length. */
    public static double[] clampVelocity(double[] v, double cap) {
        double len = Math.sqrt(v[0] * v[0] + v[1] * v[1]
                + v[2] * v[2]);
        if (len <= cap || len == 0.0) return v.clone();
        double s = cap / len;
        return new double[]{v[0] * s, v[1] * s, v[2] * s};
    }

    /**
     * One afterburner tick of velocity: lerp the current
     * velocity toward look*BOOST_CAP by BOOST_LERP, then
     * hard-clamp the result to BOOST_CAP. Turning the aim
     * therefore curves the flight path smoothly; aiming
     * down dives, aiming up climbs, level aim cruises.
     * @param current current velocity {x,y,z} blocks/tick
     * @param look unit look vector (see lookVector)
     */
    public static double[] boostVelocity(double[] current,
                                         double[] look) {
        double[] next = new double[3];
        for (int i = 0; i < 3; i++) {
            double target = look[i] * BOOST_CAP;
            next[i] = current[i]
                    + (target - current[i]) * BOOST_LERP;
        }
        return clampVelocity(next, BOOST_CAP);
    }

    /**
     * Flight Power drain per second: hover ~4/s rising to
     * ~12/s at speed, +12/s while afterburning (dev24), all scaled
     * by flightCostMul (thruster-feature multiplier;
     *  1.0 = no discount - dev15 has no design discount).
     * Starter 1600 Power = ~29s of full afterburn, full
     * 6400 = ~116s; hover unchanged (~2.5 / ~10 min).
     */
    public static float drainPerSecond(double speedBlocksPerSecond,
                                       boolean afterburning,
                                       float flightCostMul) {
        float base = (float) (4.0 + Math.min(8.0,
                Math.max(0.0, speedBlocksPerSecond) * 0.45));
        if (afterburning) base += BOOST_DRAIN_PER_SECOND;
        return base * flightCostMul;
    }

}
