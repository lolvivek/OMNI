package com.omni.power;

/**
 * Pure maths for casting-animation poses (dev12 remake).
 * No Minecraft imports: the client renderer applies these
 * rotations and unit tests verify the curves headless.
 *
 * Rotation convention (vanilla model parts, verified
 * against HumanoidModel.setupAnim + dev6 suit proof):
 * xRot 0 = arm hanging, -PI/2 = pointing forward,
 * -PI = straight up, positive = behind the body.
 * zRot: RIGHT arm outward is POSITIVE, LEFT arm outward
 * is NEGATIVE. (Pre-dev12 this file had z signs inverted:
 * SPREAD/ROAR/SPIN/BUFF arms crossed INWARD and hit the
 * render clamp - the "cheap/backwards" look. Tests now
 * pin the correct signs.)
 *
 * Timing language (gameplay is instant, visual catches
 * up - never the other way round):
 *   click moves: 2-3t anticipation (small opposite coil),
 *     2-3t action with easeOutExpo snap + overshoot past
 *     the peak, follow-through settle, eased recover.
 *     Peak lands tick 4-6, not 8-11 like the old curves.
 *   charge/ult moves (CHARGE/SPREAD/GROW): the server
 *     effect itself is scheduled ~8t out behind gather
 *     FX, so anticipation IS the charge: pose coils and
 *     shake/glow grow (capped, deterministic - partial
 *     tick age, no per-frame random jitter) until the
 *     release snap at tick 8-11.
 *   hold moves: holdFrame() is the locked tension frame
 *     the client freezes on (plus breathing/tremble)
 *     while the server hold lasts; see CastAnimations.
 */
public final class CastPose {

    /**
     * One frame of FULL-BODY pose: arms + torso lean/twist
     * + head + legs + crouch drop.
     * leftArmUsed=false means leave the left arm vanilla.
     */
    public record Pose(float rightX, float rightZ,
                       float leftX, float leftZ,
                       boolean leftArmUsed, float blend,
                       float bodyX, float bodyY,
                       float headX, float headY,
                       float rightLegX, float rightLegZ,
                       float leftLegX, float leftLegZ,
                       float crouch) {
        public Pose(float rightX, float rightZ, float leftX,
                    float leftZ, boolean leftArmUsed, float blend) {
            this(rightX, rightZ, leftX, leftZ, leftArmUsed, blend,
                    0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
    }

    private CastPose() {}

    // ---------- keyframe tracks ----------
    // Key: tick, rightX, rightZ, leftX, leftZ, ease-to-next.
    // Eases: 0 in-out (coil/recover), 1 out-expo (action
    // snap: most travel in the first tick, decelerating
    // into the overshoot peak), 2 out-cubic (settle),
    // 3 in-cubic (crash down / yank acceleration).
    private record Key(float t, float rX, float rZ,
                       float lX, float lZ, int ease) {}

    private static Key k(float t, float rX, float rZ,
                         float lX, float lZ, int ease) {
        return new Key(t, rX, rZ, lX, lZ, ease);
    }

    /** Symmetric two-arm key: left mirrors right z. */
    private static Key s(float t, float x, float z, int ease) {
        return new Key(t, x, z, x, -z, ease);
    }

    private static Pose track(Key[] keys, float age,
                              float duration, boolean leftUsed) {
        Key a = keys[0], b = keys[keys.length - 1];
        for (int i = 0; i < keys.length - 1; i++) {
            if (age <= keys[i + 1].t()) {
                a = keys[i];
                b = keys[i + 1];
                break;
            }
        }
        float span = Math.max(0.001f, b.t() - a.t());
        float u = clamp01((age - a.t()) / span);
        float e = switch (a.ease()) {
            case 1 -> easeOutExpo(u);
            case 2 -> easeOutCubic(u);
            case 3 -> easeInCubic(u);
            default -> easeInOutCubic(u);
        };
        return new Pose(lerp(a.rX(), b.rX(), e),
                lerp(a.rZ(), b.rZ(), e),
                lerp(a.lX(), b.lX(), e),
                lerp(a.lZ(), b.lZ(), e),
                leftUsed, envelope(age, duration, 1.5f, 3.5f));
    }

    /** Pose at {@code ageTicks} (fractional, partial ticks). */
    public static Pose at(CastType type, float ageTicks) {
        float age = Math.max(0f, ageTicks);
        return switch (type) {
            // RAISE: coil down/back 2t, snap up-forward.
            case RAISE -> track(new Key[]{
                    k(0, 0, 0, 0, 0, 0),
                    k(2, 0.35f, 0.30f, 0, 0, 1),
                    k(4, -2.78f, 0.20f, 0, 0, 2),
                    k(6, -2.55f, 0.26f, 0, 0, 0),
                    k(10, 0, 0.05f, 0, 0, 0)}, age, 10f, false);
            // BUFF: gather low+wide, explode both arms up.
            case BUFF -> track(new Key[]{
                    s(0, 0, 0, 0),
                    s(2.5f, -0.50f, 0.68f, 1),
                    s(5, -3.00f, 0.52f, 2),
                    s(8, -2.88f, 0.60f, 0),
                    s(12, 0, 0.05f, 0)}, age, 12f, true);
            // CHARGE (ult): raise+gather to tick 8 (server
            // effect lands there), thrust overshoot, settle.
            case CHARGE -> shake(track(new Key[]{
                    s(0, 0, 0, 0),
                    s(3, -1.25f, 0.52f, 0),
                    s(8, -3.02f, 0.36f, 1),
                    s(10.5f, -1.28f, 0.08f, 2),
                    s(13, -1.46f, 0.14f, 0),
                    s(20, 0, 0.05f, 0)}, age, 20f, true),
                    chargeAmount(type, age), age);
            // PUNCH: windup 3t, strike peak tick 5 with
            // overshoot, heavy hold, recover. Left guard
            // counter-pulls as the right extends.
            case PUNCH -> track(new Key[]{
                    k(0, 0, 0.05f, -0.20f, -0.20f, 0),
                    k(3, 0.55f, -0.12f, -0.68f, -0.28f, 1),
                    k(5, -1.74f, 0.06f, 0.42f, -0.34f, 2),
                    k(7, -1.58f, 0.10f, 0.34f, -0.30f, 0),
                    k(11, -1.58f, 0.10f, 0.30f, -0.28f, 0),
                    k(15, -0.65f, 0.12f, 0.10f, -0.15f, 0),
                    k(18, 0, 0.05f, 0, -0.05f, 0)}, age, 18f, true);
            // POINT: pull to ribs, snap point, hold aim.
            case POINT -> track(new Key[]{
                    k(0, 0, 0.05f, 0, -0.05f, 0),
                    k(2, 0.42f, 0.38f, -0.30f, -0.20f, 1),
                    k(4, -1.72f, 0.04f, 0.40f, -0.38f, 2),
                    k(6, -1.58f, 0.08f, 0.34f, -0.32f, 0),
                    k(8, -1.58f, 0.08f, 0.30f, -0.30f, 0),
                    k(12, 0, 0.05f, 0, -0.05f, 0)}, age, 12f, true);
            // PUSH: gather at chest, both palms thrust.
            case PUSH -> track(new Key[]{
                    s(0, 0, 0.05f, 0),
                    s(3, -0.78f, 0.48f, 1),
                    s(5.5f, -1.74f, 0.06f, 2),
                    s(8, -1.58f, 0.12f, 0),
                    s(11, -1.52f, 0.14f, 0),
                    s(16, 0, 0.05f, 0)}, age, 16f, true);
            // SLAM: crouch coil, arms overhead, CRASH down
            // (in-cubic acceleration), ground bounce settle.
            case SLAM -> track(new Key[]{
                    s(0, 0, 0.05f, 0),
                    s(2, 0.32f, 0.52f, 1),
                    s(5, -3.05f, 0.30f, 3),
                    s(7.5f, -0.42f, 0.58f, 2),
                    s(9, -0.64f, 0.50f, 0),
                    s(13, -0.58f, 0.48f, 0),
                    s(18, 0, 0.05f, 0)}, age, 18f, true);
            // SPREAD (ult): cross-in gather+shake to tick 8,
            // explode WIDE (right z +, left z -), hold.
            case SPREAD -> shake(track(new Key[]{
                    s(0, 0, 0.05f, 0),
                    s(3, -0.62f, -0.38f, 0),
                    s(8, -0.85f, -0.48f, 1),
                    s(10.5f, -1.58f, 1.04f, 2),
                    s(13, -1.42f, 0.92f, 0),
                    s(16, -1.45f, 0.94f, 0),
                    s(22, 0, 0.05f, 0)}, age, 22f, true),
                    chargeAmount(type, age), age);
            // PULL: reach snap, grip, yank back overshoot.
            case PULL -> track(new Key[]{
                    s(0, 0, 0.05f, 0),
                    s(3, -1.72f, 0.20f, 2),
                    s(5, -1.56f, 0.28f, 3),
                    s(8, 0.40f, 0.58f, 2),
                    s(10, 0.22f, 0.48f, 0),
                    s(14, 0.10f, 0.30f, 0),
                    s(18, 0, 0.05f, 0)}, age, 18f, true);
            // SPIN/dash: arms sweep back+out like wings.
            case SPIN -> track(new Key[]{
                    s(0, 0, 0.05f, 0),
                    s(2.5f, 0.54f, 0.90f, 2),
                    s(5, 0.48f, 0.84f, 0),
                    s(9, 0.48f, 0.82f, 0),
                    s(14, 0, 0.05f, 0)}, age, 14f, true);
            // SKY: dip, right arm shoots straight up, call
            // held with capped tremble, lower.
            case SKY -> shake(track(new Key[]{
                    k(0, 0, 0.05f, 0, -0.05f, 0),
                    k(2, -0.55f, 0.42f, 0.18f, -0.25f, 1),
                    k(4.5f, -3.08f, 0.12f, 0.44f, -0.48f, 2),
                    k(7, -3.00f, 0.16f, 0.38f, -0.42f, 0),
                    k(13, -3.00f, 0.16f, 0.36f, -0.40f, 0),
                    k(20, 0, 0.05f, 0, -0.05f, 0)}, age, 20f, true),
                    chargeAmount(type, age) * 0.6f, age);
            // ROAR: inhale cross-in, throw claws open wide.
            case ROAR -> track(new Key[]{
                    s(0, 0, 0.05f, 0),
                    s(3, -0.42f, -0.32f, 1),
                    s(6, -0.98f, 0.94f, 2),
                    s(9, -0.86f, 0.84f, 0),
                    s(14, -0.88f, 0.86f, 0),
                    s(20, 0, 0.05f, 0)}, age, 20f, true);
            // GROW (Wood ult): crouch palms-to-earth, rise
            // overhead, branches open + gentle sway.
            case GROW -> track(new Key[]{
                    s(0, 0, 0.05f, 0),
                    s(4, -0.42f, 0.62f, 0),
                    s(10, -2.98f, 0.60f, 2),
                    s(14, -3.05f, 0.74f, 0),
                    s(19, -3.02f, 0.70f, 0),
                    s(24, 0, 0.05f, 0)}, age, 24f, true);
            // THROW (owner reference): right arm only,
            // elbow-out windup, release tick 5, follow
            // through across the body.
            case THROW -> track(new Key[]{
                    k(0, -0.30f, 0.15f, 0, 0, 0),
                    k(3, 0.45f, 0.60f, 0, 0, 1),
                    k(5, -1.70f, -0.06f, 0, 0, 2),
                    k(8, -0.72f, -0.32f, 0, 0, 0),
                    k(12, -0.30f, -0.10f, 0, 0, 0),
                    k(16, 0, 0.05f, 0, 0, 0)}, age, 16f, false);
            // CATCH: extend palm-open, grab snap, pull in.
            case CATCH -> track(new Key[]{
                    k(0, -0.25f, 0.10f, 0, 0, 0),
                    k(3, -1.60f, 0.04f, 0, 0, 2),
                    k(5, -1.40f, 0.00f, 0, 0, 0),
                    k(8, -0.66f, -0.44f, 0, 0, 0),
                    k(11, -0.45f, -0.25f, 0, 0, 0),
                    k(14, 0, 0.05f, 0, 0, 0)}, age, 14f, false);
            // GRAPPLE: arms shoot to the vine and LOCK
            // under tension (client holds this frame for
            // the whole server hold - see holdFrame).
            case GRAPPLE -> track(new Key[]{
                    s(0, 0, 0.05f, 0),
                    s(3, -1.68f, 0.16f, 2),
                    s(5, -1.56f, 0.18f, 0),
                    s(27, -1.56f, 0.18f, 0),
                    s(32, 0, 0.05f, 0)}, age, 32f, true);
        };
    }

    /** Capped deterministic tremble while charging:
     *  amplitude grows with charge^2, hard cap 0.06 rad,
     *  smooth in partial-tick age (never jitter). */
    private static Pose shake(Pose p, float charge, float age) {
        if (charge <= 0.01f) return p;
        float amp = 0.06f * charge * charge;
        float sx = (float) Math.sin(age * 2.7f) * amp;
        float sz = (float) Math.cos(age * 3.3f) * amp * 0.7f;
        return new Pose(p.rightX() + sx, p.rightZ() + sz,
                p.leftX() + sx, p.leftZ() - sz,
                p.leftArmUsed(), p.blend());
    }

    /** Tick the action peak lands (visual sync point). */
    public static float peakTick(CastType type) {
        return switch (type) {
            case RAISE, POINT -> 4f;
            case BUFF, PUNCH, THROW, CATCH -> 5f;
            case PUSH -> 5.5f;
            case ROAR -> 6f;
            case SLAM -> 7.5f;
            case PULL -> 8f;
            case CHARGE, SPREAD -> 10.5f;
            case SKY -> 4.5f;
            case SPIN -> 2.5f;
            case GROW -> 10f;
            case GRAPPLE -> 3f;
        };
    }

    /** Locked tension frame for hold/channel moves: the
     *  client freezes age here (plus breathing) until the
     *  server hold ends, then resumes the recover tail. */
    public static float holdFrame(CastType type) {
        return switch (type) {
            case GRAPPLE -> 6f;
            case PULL -> 5f;      // grip, before the yank
            case POINT -> 6f;     // aim held
            case PUSH -> 8f;      // palms-out brace
            case CHARGE -> 13f;   // post-thrust brace
            case SPREAD, ROAR -> 14f;
            case SKY -> 9f;
            case GROW -> 16f;
            case BUFF -> 7f;
            case RAISE -> 5f;
            case SLAM -> 11f;
            case PUNCH -> 9f;
            case SPIN -> 7f;
            case THROW -> 6f;
            case CATCH -> 9f;
        };
    }

    /** Charge build-up 0..1 for glow/particles/shake.
     *  Only gather-style clips charge; click moves are 0
     *  (their effect already fired - no fake wind-up). */
    public static float chargeAmount(CastType type, float age) {
        return switch (type) {
            case CHARGE, SPREAD -> ramp(age, 2f, 8f)
                    * (age < 10.5f ? 1f
                            : Math.max(0f, 1f - (age - 10.5f) / 3f));
            case GROW -> ramp(age, 3f, 10f)
                    * (age < 14f ? 1f
                            : Math.max(0f, 1f - (age - 14f) / 5f));
            case SKY -> ramp(age, 2f, 7f)
                    * (age < 13f ? 1f
                            : Math.max(0f, 1f - (age - 13f) / 4f));
            case BUFF, ROAR -> ramp(age, 0f, 5f)
                    * Math.max(0f, 1f - Math.max(0f, age - 8f) / 4f);
            default -> 0f;
        };
    }

    private static float ramp(float age, float from, float to) {
        return smoothstep((age - from) / Math.max(0.001f, to - from));
    }

    /**
     * Full-body clip frame: arm keyframes from the pose
     * family; torso/head/legs coil opposite during
     * anticipation, whip through at the peak, settle into
     * the follow-through, then recover. All phase curves
     * keyed off peakTick so body and arms land together.
     */
    public static Pose fullBody(AnimClips.Clip clip, float age) {
        Pose arms = at(clip.type(), age);
        float dur = clip.type().durationTicks;
        float peak = peakTick(clip.type());
        // Anticipation coil: builds to peak*0.55, releases
        // as the action snaps through.
        float anticip = smoothstep(age / Math.max(1f, peak * 0.55f))
                * (1f - smoothstep((age - peak * 0.55f)
                        / Math.max(1f, peak * 0.45f)));
        // Action weight: snaps in at the peak, holds
        // through follow-through, eases out over recover.
        float action = smoothstep((age - peak * 0.45f)
                        / Math.max(1f, peak * 0.55f))
                * (1f - smoothstep((age - dur * 0.72f)
                        / Math.max(1f, dur * 0.28f)));
        boolean subtle = clip.type() == CastType.THROW
                || clip.type() == CastType.CATCH;
        float bodyScale = subtle ? 0.35f : 1f;
        // Twist: coil opposite, whip through past neutral
        // at the peak, settle at a third of the whip.
        float whip = action * (0.35f + 0.65f * (float) Math.exp(
                -Math.max(0f, age - peak) / 4f));
        float bodyY = clip.twist() * bodyScale * 1.18f
                * (-0.55f * anticip + whip);
        // Lean: slight back-coil, then lean INTO the move.
        float bodyX = clip.lean() * bodyScale * 1.12f
                * (action - 0.35f * anticip);
        float crouch = (subtle ? 0.02f : clip.crouch())
                * Math.max(anticip * 0.8f, action);
        // Staggered brace stance, planted as action lands.
        // Leg z: right outward +, left outward - (vanilla).
        float stance = (subtle ? 0.06f : 0.35f + clip.crouch())
                * Math.max(anticip * 0.6f, action);
        float legSpread = (subtle ? 0.03f
                : 0.05f + clip.crouch() * 0.35f)
                * Math.max(anticip * 0.6f, action);
        // Head counter-rotates the torso (eyes stay on
        // target), lifts on sky/roar/grow, drops on slam.
        float headY = -bodyY * 0.65f;
        float headX = switch (clip.type()) {
            case SKY, ROAR, GROW, SPREAD -> -0.35f * action;
            case SLAM -> 0.45f * action - 0.15f * anticip;
            default -> clip.lean() * 0.5f * action
                    - 0.08f * anticip;
        };
        float a = clip.amp();
        // Human joint limits: amp scaling must never bend
        // arms backwards or cross them through the torso.
        return new Pose(clampArmX(arms.rightX() * a),
                clampArmZ(arms.rightZ() * a, true),
                clampArmX(arms.leftX() * a),
                clampArmZ(arms.leftZ() * a, false),
                arms.leftArmUsed(), arms.blend(),
                bodyX, bodyY, headX, headY,
                -stance * 0.9f, legSpread,
                stance * 0.7f, -legSpread,
                crouch);
    }

    private static final float PI = (float) Math.PI;
    /** Arm pitch limits: -3.05 (just past straight up) ..
     *  +0.55 (31deg behind the body). */
    public static final float ARM_X_MIN = -3.05f;
    public static final float ARM_X_MAX = 0.55f;
    /** Arm roll: outward <=60deg, inward cross <=23deg. */
    public static final float ARM_Z_OUT = 1.05f;
    public static final float ARM_Z_IN = 0.40f;

    public static float clampArmX(float x) {
        return Math.max(ARM_X_MIN, Math.min(ARM_X_MAX, x));
    }

    /** Side-aware roll clamp (right outward +, left -). */
    public static float clampArmZ(float z, boolean right) {
        return right
                ? Math.max(-ARM_Z_IN, Math.min(ARM_Z_OUT, z))
                : Math.max(-ARM_Z_OUT, Math.min(ARM_Z_IN, z));
    }

    /** Legacy symmetric clamp, kept for old callers. */
    public static float clampArmZ(float z) {
        return Math.max(-ARM_Z_OUT, Math.min(ARM_Z_OUT, z));
    }

    /** 0 at both ends, 1 in the middle, smooth fades. */
    private static float envelope(float age, float duration,
                                  float fadeIn, float fadeOut) {
        if (age <= 0f || age >= duration) return 0f;
        float in = Math.min(1f, age / fadeIn);
        float out = Math.min(1f, (duration - age) / fadeOut);
        return smoothstep(Math.min(in, out));
    }

    /** Smootherstep: zero 1st+2nd derivative at ends. */
    private static float smoothstep(float t) {
        t = clamp01(t);
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    private static float easeOutExpo(float t) {
        t = clamp01(t);
        return t >= 1f ? 1f
                : 1f - (float) Math.pow(2f, -10f * t);
    }

    private static float easeOutCubic(float t) {
        t = clamp01(t);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private static float easeInCubic(float t) {
        t = clamp01(t);
        return t * t * t;
    }

    private static float easeInOutCubic(float t) {
        t = clamp01(t);
        return t < 0.5f ? 4f * t * t * t
                        : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    private static float clamp01(float t) {
        return Math.max(0f, Math.min(1f, t));
    }

    /** Straight-up reference for tests/docs. */
    public static float straightUp() {
        return -PI;
    }
}
