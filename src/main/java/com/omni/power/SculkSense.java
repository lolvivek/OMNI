package com.omni.power;

/**
 * Sculk Sense maths (v2.4.0) - pure, no Minecraft imports, so the
 * unit tests can check it. The Warden is BLIND in form; this is
 * the echolocation that makes it playable: vibrations light up
 * nearby blocks teal (your footsteps, moving mobs, and a manual
 * Sonic Pulse wave - concept inspired by vibration-vision
 * addons, original code), then they fade. A subtle heartbeat
 * pulse backs it up for navigation.
 * All rendering is client-only (WardenClient); zero server cost.
 */
public final class SculkSense {
    private SculkSense() {}

    /** Sonar reach in blocks. */
    public static final double RADIUS = 12.0;
    /** Ticks between heartbeat pulses (2 seconds). */
    public static final int PULSE_PERIOD_TICKS = 40;
    /** Ticks for the pulse wavefront to reach full radius. */
    public static final int PULSE_TRAVEL_TICKS = 24;
    /** Blocks closer than this always read strong (wall in face). */
    public static final double CLOSE_RANGE = 3.5;
    /** Hard cap on wireframe blocks drawn (nearest first). */
    public static final int MAX_BLOCKS = 1200;
    /** Hard cap on entity direction markers (nearest first). */
    public static final int MAX_MARKERS = 8;
    /** Entity sense range (matches the teal outlines). */
    public static final double ENTITY_RANGE = 24.0;

    /** Wavefront radius at a pulse age in ticks (0..RADIUS). */
    public static double pulseRadius(double ageTicks) {
        if (ageTicks <= 0) return 0;
        if (ageTicks >= PULSE_TRAVEL_TICKS) return RADIUS;
        return RADIUS * ageTicks / PULSE_TRAVEL_TICKS;
    }

    /**
     * Wireframe alpha for a block at {@code dist} blocks, given the
     * current pulse age. Invisible until the wavefront passes, then
     * bright and fading over ~1.5s. Very close blocks (the wall you
     * are about to walk into) are ALWAYS strong, pulse or not, and
     * a faint memory of the room lingers between pulses.
     */
    public static float blockAlpha(double dist, double pulseAgeTicks) {
        if (dist > RADIUS) return 0f;
        float alpha = 0f;
        double wave = pulseRadius(pulseAgeTicks);
        if (dist <= wave + 0.5) {
            // Ticks since the wavefront passed this block.
            double passedAgo = pulseAgeTicks
                    - dist / RADIUS * PULSE_TRAVEL_TICKS;
            if (passedAgo < 0) passedAgo = 0;
            // Bright on pass, exp fade, ~gone after 30 ticks.
            alpha = (float) (0.9 * Math.exp(-passedAgo / 11.0));
            // Faint room memory so navigation never goes fully dark
            // between heartbeat pulses.
            if (dist <= 10.0) alpha = Math.max(alpha, 0.13f);
        }
        if (dist <= CLOSE_RANGE) {
            // Wall-in-face / floor-under-feet: always readable,
            // strongest right against you.
            float close = (float) (0.95 - 0.35 * dist / CLOSE_RANGE);
            alpha = Math.max(alpha, close);
        }
        return Math.max(0f, Math.min(1f, alpha));
    }

    // --- Vibration lighting (v2.4.0 core look) ---
    /** Blocks lit around your feet while walking. */
    public static final double WALK_RADIUS = 7.0;
    /** Blocks lit around a moving mob/player. */
    public static final double MOB_RADIUS = 5.0;
    /** Manual Sonic Pulse (sneak tap in form) reach + cooldown. */
    public static final double SONIC_RADIUS = 14.0;
    public static final int SONIC_COOLDOWN_TICKS = 60; // 3s
    /** Hard cap on live vibration events (client). */
    public static final int MAX_VIBRATIONS = 64;

    /**
     * Alpha a vibration event gives a block: dark until the wave
     * reaches it, bright on pass, smooth fade after (~1.2s for
     * footsteps, longer for the big pulse via {@code strength}).
     * Wave speed scales so every event crosses its radius in
     * about half a second.
     */
    public static float vibrationAlpha(double dist, double ageTicks,
                                       double radius, double strength) {
        if (dist > radius || ageTicks < 0) return 0f;
        double travelTicks = 10.0;
        double wave = radius * Math.min(1.0, ageTicks / travelTicks);
        if (dist > wave + 0.5) return 0f;
        double passedAgo = ageTicks - dist / radius * travelTicks;
        if (passedAgo < 0) passedAgo = 0;
        double fade = 9.0 + 8.0 * strength; // ticks, e-folding
        double a = strength * Math.exp(-passedAgo / fade);
        // Near the source stays lit a bit longer (your path).
        if (dist <= 2.0) a = Math.max(a, strength * 0.55
                * Math.exp(-ageTicks / 26.0));
        return (float) Math.max(0, Math.min(1, a));
    }

    /** Wrap an angle to [-180, 180). */
    public static double wrapDegrees(double deg) {
        double d = deg % 360.0;
        if (d >= 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }

    /**
     * Is an entity off-screen (or behind) given yaw/pitch offsets
     * from where the player is looking? Those get edge markers;
     * on-screen ones already have teal outlines.
     */
    public static boolean isOffScreen(double relYawDeg, double relPitchDeg) {
        return Math.abs(wrapDegrees(relYawDeg)) > 55.0
                || Math.abs(relPitchDeg) > 42.0;
    }

    /** Distance pips for a marker: 3 = close, 1 = far. */
    public static int distancePips(double dist) {
        if (dist <= 6.0) return 3;
        if (dist <= 14.0) return 2;
        return 1;
    }

    /**
     * Screen position (unit ellipse coords, x right / y down) for a
     * direction marker: ahead = top centre, right = right edge,
     * behind = bottom centre. Multiply by screen radii.
     */
    public static double[] markerOffset(double relYawDeg, double relPitchDeg) {
        double yaw = Math.toRadians(wrapDegrees(relYawDeg));
        double x = Math.sin(yaw);
        double y = -Math.cos(yaw);
        // Pitch nudges the marker up/down a little, clamped so a
        // mob far below does not pin the marker to a corner.
        double pitchNudge = Math.max(-0.35, Math.min(0.35,
                relPitchDeg / 90.0));
        // Only nudge when roughly ahead; behind stays at bottom.
        if (Math.abs(wrapDegrees(relYawDeg)) < 90.0) y += pitchNudge;
        double len = Math.hypot(x, y);
        if (len < 0.001) return new double[]{0, -1};
        return new double[]{x / len, y / len};
    }
}
