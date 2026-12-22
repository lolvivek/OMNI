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

    /** One frame of pose. leftArmUsed=false means leave left arm vanilla. */
    public record Pose(float rightX, float rightZ,
                       float leftX, float leftZ,
                       boolean leftArmUsed, float blend) {}

    private static final float PI = (float) Math.PI;

    private CastPose() {}

    /** Pose at {@code ageTicks} (can be fractional, for partial ticks). */
    public static Pose at(CastType type, float ageTicks) {
        return switch (type) {
            case RAISE -> raise(ageTicks);
            case BUFF -> buff(ageTicks);
            case CHARGE -> charge(ageTicks);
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
            float shake = (float) Math.sin(age * 2.4f) * 0.07f * intensity;
            x = -3.0f + shake;
            z = 0.35f + (float) Math.cos(age * 2.9f) * 0.05f * intensity;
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

    /** 0 at both ends, 1 in the middle, smooth fades. */
    private static float envelope(float age, float duration,
                                  float fadeIn, float fadeOut) {
        if (age <= 0f || age >= duration) return 0f;
        float in = Math.min(1f, age / fadeIn);
        float out = Math.min(1f, (duration - age) / fadeOut);
        return smoothstep(Math.min(in, out));
    }

    private static float smoothstep(float t) {
        t = clamp01(t);
        return t * t * (3f - 2f * t);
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
