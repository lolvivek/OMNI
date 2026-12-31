package com.omni.client;

/**
 * Pure radial-wheel maths (dev15 hidden abilities wheel):
 * no Minecraft imports, TestOmni-pinned like HudLayout.
 * Entry 0 is centred at the top of the wheel, entries run
 * clockwise (screen coords, y down), every entry owns an
 * equal sector. Selection is by mouse DIRECTION from the
 * centre only - distance past the deadzone does not
 * matter, so a fast flick and a careful aim agree.
 */
public final class WheelLayout {
    private WheelLayout() {}

    /** Centre deadzone radius (GUI px): inside it nothing
     *  is selected, so releasing the wheel key with the
     *  cursor still centred cancels instead of firing. */
    public static final double DEADZONE = 18.0;

    /** Mid-angle of entry {@code index} of {@code count}
     *  (radians, atan2 screen convention: -PI/2 = up). */
    public static double midAngle(int index, int count) {
        if (count <= 0) return -Math.PI / 2.0;
        return -Math.PI / 2.0
                + index * (2.0 * Math.PI / count);
    }

    /**
     * Selected entry for a mouse offset from the wheel
     * centre, or -1 for no entries / inside the deadzone.
     */
    public static int selectedIndex(double dx, double dy,
                                    int count, double deadzone) {
        if (count <= 0) return -1;
        if (dx * dx + dy * dy < deadzone * deadzone) return -1;
        double sector = 2.0 * Math.PI / count;
        // Angle clockwise from straight up, 0..2PI; entry
        // sectors are centred on their mid-angles, hence
        // the half-sector shift before flooring.
        double fromUp = Math.atan2(dy, dx) + Math.PI / 2.0;
        double wrapped = ((fromUp % (2.0 * Math.PI))
                + 2.0 * Math.PI) % (2.0 * Math.PI);
        int index = (int) Math.floor(
                (wrapped + sector / 2.0) / sector);
        return Math.floorMod(index, count);
    }
}
