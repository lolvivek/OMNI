package com.omni.power;

/**
 * Pure maths for casting-animation arm poses (v1.6.0). No Minecraft
 * imports on purpose: the client renderer applies these rotations,
 * and the unit tests can verify the curves without a game.
 *
 * Rotation convention (Minecraft model parts): xRot 0 = arm hanging
 * down, xRot -PI/2 = arm pointing forward, xRot -PI = arm straight
 * up. zRot tilts the arm sideways (negative = right arm outward,
 * positive = left arm outward).
 *
 * {@code blend} is how strongly the pose overrides the vanilla arm
 * animation (0 = fully vanilla walk/idle swing, 1 = fully casting
 * pose). It fades in/out at the ends so the arm never snaps.
 */
public final class CastPose {

    /**
     * One frame of FULL-BODY pose (v3.2.0 studio overhaul):
     * arms + torso lean/twist + head + legs + crouch drop.
     * leftArmUsed=false means leave left arm vanilla.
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

    /**
     * Full-body clip frame: arm keyframes from the pose family,
     * body/head/legs driven by anticipation (wind opposite) ->
     * action (twist/lean through) -> follow-through -> recover.
     * Eased curves only; partial-tick age = no jitter.
     */
    public static Pose fullBody(AnimClips.Clip clip, float age) {
        Pose arms = at(clip.type(), age);
        float dur = clip.type().durationTicks;
        float t = clamp01(age / dur);
        // Anticipation-action-recover envelope (smootherstep in/out)
        float env = smoothstep(Math.min(1f, t / 0.25f))
                * (1f - smoothstep(Math.max(0f, (t - 0.75f) / 0.25f)));
        // Twist: wind up opposite, whip through, settle.
        float twistCurve = (float) Math.sin(t * Math.PI * 2f - Math.PI / 2f);
        float bodyY = clip.twist() * twistCurve * env;
        float bodyX = clip.lean() * env
                - clip.lean() * 0.4f * smoothstep(
                        Math.min(1f, t / 0.2f))
                        * (1f - smoothstep(Math.max(0f,
                                (t - 0.2f) / 0.2f)));
        float crouch = (clip.type() == CastType.THROW
                || clip.type() == CastType.CATCH)
                ? 0.02f * env : clip.crouch() * env;
        // Legs: staggered stance, front leg bends into action,
        // back leg braces; spread grows with crouch.
        boolean subtle = clip.type() == CastType.THROW
                || clip.type() == CastType.CATCH;
        float stance = subtle ? env * 0.06f
                : env * (0.35f + clip.crouch());
        float rightLegX = -stance * 0.9f;
        float leftLegX = stance * 0.7f;
        float legSpread = subtle ? 0.03f
                : 0.06f + clip.crouch() * 0.35f * env;
        // Head counter-rotates torso (eyes stay on target),
        // dips with crouch, lifts on sky/roar/grow.
        float headY = -bodyY * 0.65f;
        float headX = switch (clip.type()) {
            case SKY, ROAR, GROW, SPREAD -> -0.35f * env;
            case SLAM -> 0.45f * env;
            default -> clip.lean() * 0.5f * env;
        };
        float a = clip.amp();
        // Human joint limits (v3.3.0 mode-switch bug fix):
        // amp scaling must never bend arms backwards - pitch
        // capped just past straight-up / 49deg behind body,
        // roll capped at 66deg outward.
        return new Pose(clampArmX(arms.rightX() * a),
                clampArmZ(arms.rightZ() * a),
                clampArmX(arms.leftX() * a),
                clampArmZ(arms.leftZ() * a),
                arms.leftArmUsed(), arms.blend(),
                bodyX, bodyY, headX, headY,
                rightLegX, -legSpread, leftLegX, legSpread,
                crouch);
    }

    private static final float PI = (float) Math.PI;
    /** Arm pitch limits: -3.05 (just past straight up) ..
     *  +0.85 (49deg behind the body). */
    public static final float ARM_X_MIN = -3.05f;
    public static final float ARM_X_MAX = 0.55f; // 31deg behind body max
    /** Arm roll limit: 66deg outward either side. */
    public static final float ARM_Z_MAX = 1.05f;

    public static float clampArmX(float x) {
        return Math.max(ARM_X_MIN, Math.min(ARM_X_MAX, x));
    }

    public static float clampArmZ(float z) {
        return Math.max(-ARM_Z_MAX, Math.min(ARM_Z_MAX, z));
    }

    private CastPose() {}

    /** Pose at {@code ageTicks} (can be fractional, for partial ticks). */
    public static Pose at(CastType type, float ageTicks) {
        return switch (type) {
            case RAISE -> raise(ageTicks);
            case BUFF -> buff(ageTicks);
            case CHARGE -> charge(ageTicks);
            case PUNCH -> punch(ageTicks);
            case POINT -> point(ageTicks);
            case PUSH -> push(ageTicks);
            case SLAM -> slam(ageTicks);
            case SPREAD -> spread(ageTicks);
            case PULL -> pull(ageTicks);
            case SPIN -> spin(ageTicks);
            case SKY -> sky(ageTicks);
            case ROAR -> roar(ageTicks);
            case GROW -> grow(ageTicks);
            case THROW -> throwPose(ageTicks);
            case CATCH -> catchPose(ageTicks);
        };
    }

    /** Small attack: one hand raised up-forward, cast, lowered. */
    private static Pose raise(float age) {
        // 0-3 raise (ease out), 3-6 hold with a tiny bob, 6-10 lower.
        float up;
        if (age < 3f) up = easeOutCubic(age / 3f);
        else if (age < 6f) up = 1f + 0.03f * (float) Math.sin((age - 3f) * 2.1f);
        else up = 1f - easeInOutCubic((age - 6f) / 4f);
        float blend = envelope(age, 10f, 2f, 3f);
        return new Pose(-2.6f * up, -0.25f * up, 0f, 0f, false, blend);
    }

    /** Self-buff: both hands raised out to the sides, then lowered. */
    private static Pose buff(float age) {
        // 0-4 raise, 4-8 hold, 8-12 lower.
        float up;
        if (age < 4f) up = easeOutCubic(age / 4f);
        else if (age < 8f) up = 1f + 0.02f * (float) Math.sin((age - 4f) * 1.8f);
        else up = 1f - easeInOutCubic((age - 8f) / 4f);
        float blend = envelope(age, 12f, 2f, 3f);
        return new Pose(-2.9f * up, -0.55f * up,
                        -2.9f * up,  0.55f * up, true, blend);
    }

    /**
     * Big attack: both arms raised and held while power gathers
     * (shake grows as the charge builds), then thrust forward on
     * release, then recover. Release starts at tick 9, matching the
     * 7-8 tick gather particle FX + a beat.
     */
    private static Pose charge(float age) {
        float x, z;
        if (age < 5f) {
            // Raise both arms overhead.
            float up = easeOutCubic(age / 5f);
            x = -3.0f * up;
            z = 0.35f * up;
        } else if (age < 9f) {
            // Hold + shaking intensity ramp.
            float intensity = (age - 5f) / 4f; // 0..1
            float shake = (float) Math.sin(age * 2.4f) * 0.07f * intensity * intensity;
            x = -3.0f + shake;
            z = 0.35f + (float) Math.cos(age * 2.9f) * 0.05f * intensity * intensity;
        } else if (age < 13f) {
            // Release thrust: arms slam forward/down to pointing ahead.
            float t = easeInCubic((age - 9f) / 4f);
            x = lerp(-3.0f, -1.35f, t);
            z = lerp(0.35f, 0.12f, t);
        } else {
            // Recover to sides.
            float t = easeInOutCubic((age - 13f) / 7f);
            x = lerp(-1.35f, 0f, t);
            z = lerp(0.12f, 0f, t);
        }
        float blend = envelope(age, 20f, 2f, 4f);
        return new Pose(x, -z, x, z, true, blend);
    }

    /**
     * Real punch (v2.3.0): right arm pulls BACK behind the body
     * (xRot positive = behind), then slams straight FORWARD
     * (xRot -PI/2 = pointing ahead), holds extended, recovers.
     * Hit lands at tick ~5, at full extension. Left arm
     * counter-pulls back while the right extends, like a boxer.
     */
    private static Pose punch(float age) {
        float rightX, leftX;
        if (age < 4f) {
            // Windup: pull the fist back + up slightly.
            float t = easeOutCubic(age / 4f);
            rightX = lerp(0f, 0.60f, t);
            leftX = lerp(0f, -0.55f, t); // guard hand forward
        } else if (age < 6f) {
            // Extension: fist slams forward, fast.
            float t = easeInCubic((age - 4f) / 2f);
            rightX = lerp(0.60f, -1.62f, t);
            leftX = lerp(-0.55f, 0.30f, t); // counter-pull
        } else if (age < 11f) {
            // Hold extended with a tiny settle (heavy fist).
            rightX = -1.62f + 0.04f * (float) Math.sin((age - 6f) * 2.2f);
            leftX = 0.30f;
        } else {
            // Recover to sides.
            float t = easeInOutCubic((age - 11f) / 7f);
            rightX = lerp(-1.62f, 0f, t);
            leftX = lerp(0.30f, 0f, t);
        }
        float blend = envelope(age, 18f, 1.5f, 3f);
        // Right arm tucked in toward centre as it extends.
        float rightZ = rightX < -1f ? 0.12f : -0.18f;
        return new Pose(rightX, rightZ, leftX, 0.22f, true, blend);
    }


    // ---- v2.8.0 per-move poses. All eased, blend envelope
    // fades in/out so nothing snaps or jitters. ----

    /** POINT: right arm snaps forward pointing, left back. */
    private static Pose point(float age) {
        float t;
        if (age < 3f) t = easeOutCubic(age / 3f);
        else if (age < 8f) t = 1f;
        else t = 1f - easeInOutCubic((age - 8f) / 4f);
        return new Pose(-1.62f * t, 0.10f * t,
                0.35f * t, 0.30f * t, true,
                envelope(age, 12f, 1.5f, 3f));
    }

    /** PUSH: both hands pull to chest, thrust forward together. */
    private static Pose push(float age) {
        float x, z;
        if (age < 5f) { // gather at chest
            float t = easeOutCubic(age / 5f);
            x = lerp(0f, -0.85f, t); z = lerp(0f, 0.38f, t);
        } else if (age < 8f) { // thrust
            float t = easeInCubic((age - 5f) / 3f);
            x = lerp(-0.85f, -1.62f, t); z = lerp(0.38f, 0.10f, t);
        } else if (age < 11f) { x = -1.62f; z = 0.10f; }
        else {
            float t = easeInOutCubic((age - 11f) / 5f);
            x = lerp(-1.62f, 0f, t); z = lerp(0.10f, 0f, t);
        }
        return new Pose(x, -z, x, z, true,
                envelope(age, 16f, 2f, 3f));
    }

    /** SLAM: arms overhead, crash down to the ground. */
    private static Pose slam(float age) {
        float x, z;
        if (age < 6f) {
            float t = easeOutCubic(age / 6f);
            x = lerp(0f, -3.05f, t); z = lerp(0f, 0.30f, t);
        } else if (age < 9f) { // slam down fast
            float t = easeInCubic((age - 6f) / 3f);
            x = lerp(-3.05f, -0.55f, t); z = lerp(0.30f, 0.45f, t);
        } else if (age < 13f) { // crouched hold, tiny settle
            x = -0.55f + 0.03f * (float) Math.sin((age - 9f) * 2f);
            z = 0.45f;
        } else {
            float t = easeInOutCubic((age - 13f) / 5f);
            x = lerp(-0.55f, 0f, t); z = lerp(0.45f, 0f, t);
        }
        return new Pose(x, -z, x, z, true,
                envelope(age, 18f, 2f, 3f));
    }

    /** SPREAD (ult): arms cross in, explode wide open. */
    private static Pose spread(float age) {
        float x, z;
        if (age < 7f) { // gather: arms crossed low, shaking ramp
            float t = easeOutCubic(age / 7f);
            float shake = (float) Math.sin(age * 2.6f) * 0.05f * t * t;
            x = lerp(0f, -0.7f, t) + shake;
            z = lerp(0f, -0.55f, t); // inward cross
        } else if (age < 11f) { // EXPLODE wide
            float t = easeOutCubic((age - 7f) / 4f);
            x = lerp(-0.7f, -1.45f, t);
            z = lerp(-0.55f, 1.05f, t); // far outward
        } else if (age < 16f) { // hold wide, power pouring out
            x = -1.45f + 0.04f * (float) Math.sin((age - 11f) * 1.9f);
            z = 1.05f;
        } else {
            float t = easeInOutCubic((age - 16f) / 6f);
            x = lerp(-1.45f, 0f, t); z = lerp(1.05f, 0f, t);
        }
        return new Pose(x, -z, x, z, true,
                envelope(age, 22f, 2f, 4f));
    }

    /** PULL: reach forward, yank back toward chest. */
    private static Pose pull(float age) {
        float x, z;
        if (age < 5f) { // reach out
            float t = easeOutCubic(age / 5f);
            x = lerp(0f, -1.62f, t); z = lerp(0f, 0.28f, t);
        } else if (age < 8f) { // hold, grip
            x = -1.62f + 0.03f * (float) Math.sin(age * 3f); z = 0.28f;
        } else if (age < 11f) { // YANK back
            float t = easeInCubic((age - 8f) / 3f);
            x = lerp(-1.62f, 0.28f, t); z = lerp(0.28f, 0.5f, t);
        } else {
            float t = easeInOutCubic((age - 11f) / 7f);
            x = lerp(0.28f, 0f, t); z = lerp(0.5f, 0f, t);
        }
        return new Pose(x, -z, x, z, true,
                envelope(age, 18f, 2f, 3f));
    }

    /** SPIN/dash: arms swept back like wings, slight roll. */
    private static Pose spin(float age) {
        float t;
        if (age < 3f) t = easeOutCubic(age / 3f);
        else if (age < 9f) t = 1f;
        else t = 1f - easeInOutCubic((age - 9f) / 5f);
        float roll = 0.18f * t * (float) Math.sin(age * 0.9f);
        return new Pose(0.50f * t, -(0.85f * t + roll),
                0.50f * t, 0.85f * t - roll, true,
                envelope(age, 14f, 1.5f, 3f));
    }

    /** SKY: right arm straight up calling down, left down-back. */
    private static Pose sky(float age) {
        float t;
        if (age < 6f) t = easeOutCubic(age / 6f);
        else if (age < 13f) t = 1f;
        else t = 1f - easeInOutCubic((age - 13f) / 7f);
        float tremble = age >= 6f && age < 13f
                ? 0.04f * (float) Math.sin(age * 3.1f) : 0f;
        return new Pose((-3.1f + tremble) * t, -0.12f * t,
                0.38f * t, 0.45f * t, true,
                envelope(age, 20f, 2f, 4f));
    }

    /** GROW (Wood ult): arms sweep low then rise overhead
     *  and open like branches as the tree grows. */
    private static Pose grow(float age) {
        float x, z;
        if (age < 6f) { // crouch: arms low, palms to earth
            float t = easeOutCubic(age / 6f);
            x = lerp(0f, -0.5f, t); z = lerp(0f, 0.55f, t);
        } else if (age < 14f) { // RISE like a growing trunk
            float t = easeInOutCubic((age - 6f) / 8f);
            x = lerp(-0.5f, -3.05f, t); z = lerp(0.55f, 0.65f, t);
        } else if (age < 19f) { // branches open, gentle sway
            x = -3.05f + 0.05f * (float) Math.sin((age - 14f) * 1.6f);
            z = 0.65f + 0.08f * (float) Math.sin((age - 14f) * 1.3f);
        } else {
            float t = easeInOutCubic((age - 19f) / 5f);
            x = lerp(-3.05f, 0f, t); z = lerp(0.65f, 0f, t);
        }
        return new Pose(x, -z, x, z, true,
                envelope(age, 24f, 2f, 4f));
    }

    /** ROAR/Transform: chest out, arms FORWARD-down-out like
     *  claws (v3.5.0 fix: was thrown back = backwards hands). */
    private static Pose roar(float age) {
        float t;
        if (age < 5f) t = easeOutCubic(age / 5f);
        else if (age < 14f) t = 1f + 0.03f * (float) Math.sin((age - 5f) * 1.7f);
        else t = 1f - easeInOutCubic((age - 14f) / 6f);
        return new Pose(-0.85f * t, -0.85f * t,
                -0.85f * t, 0.85f * t, true,
                envelope(age, 20f, 2f, 4f));
    }

    /**
     * THROW (owner pen-throw reference): ONLY right arm +
     * slight upper body. Windup: hand back at shoulder
     * height, elbow bent (arm out to side). Quick forward
     * release, follow-through down across body. Left arm,
     * legs, head stay still (fullBody subtle mode).
     */
    private static Pose throwPose(float age) {
        float x, z;
        if (age < 5f) { // windup back, shoulder height
            float t = easeOutCubic(age / 5f);
            x = lerp(-0.4f, 0.42f, t);
            z = lerp(-0.15f, -0.55f, t);
        } else if (age < 8f) { // quick forward throw release
            float t = easeInCubic((age - 5f) / 3f);
            x = lerp(0.42f, -1.55f, t);
            z = lerp(-0.55f, 0.08f, t);
        } else if (age < 12f) { // follow-through down
            float t = easeOutCubic((age - 8f) / 4f);
            x = lerp(-1.55f, -0.65f, t);
            z = lerp(0.08f, 0.22f, t);
        } else {
            float t = easeInOutCubic((age - 12f) / 4f);
            x = lerp(-0.65f, 0f, t);
            z = lerp(0.22f, 0f, t);
        }
        return new Pose(x, z, 0f, 0f, false,
                envelope(age, 16f, 1.5f, 3f));
    }

    /**
     * CATCH (owner reference): right arm extends forward
     * palm open, grab snap, pull back to chest with slight
     * torso recoil (clip lean/twist small). Left arm still.
     */
    private static Pose catchPose(float age) {
        float x, z;
        if (age < 4f) { // extend forward, palm open
            float t = easeOutCubic(age / 4f);
            x = lerp(-0.3f, -1.45f, t);
            z = lerp(-0.1f, 0.05f, t);
        } else if (age < 6f) { // grab snap
            x = -1.38f; z = 0.02f;
        } else if (age < 10f) { // pull back to chest
            float t = easeInOutCubic((age - 6f) / 4f);
            x = lerp(-1.38f, -0.72f, t);
            z = lerp(0.02f, -0.38f, t);
        } else {
            float t = easeInOutCubic((age - 10f) / 4f);
            x = lerp(-0.72f, 0f, t);
            z = lerp(-0.38f, 0f, t);
        }
        return new Pose(x, z, 0f, 0f, false,
                envelope(age, 14f, 1.5f, 3f));
    }

    /** 0 at both ends, 1 in the middle, smooth fades. */
    private static float envelope(float age, float duration,
                                  float fadeIn, float fadeOut) {
        if (age <= 0f || age >= duration) return 0f;
        float in = Math.min(1f, age / fadeIn);
        float out = Math.min(1f, (duration - age) / fadeOut);
        return smoothstep(Math.min(in, out));
    }

    /** Smootherstep: zero 1st+2nd derivative at ends, no snapping. */
    private static float smoothstep(float t) {
        t = clamp01(t);
        return t * t * t * (t * (t * 6f - 15f) + 10f);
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
