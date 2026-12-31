package com.omni.power.armor;

/**
 * Fly-in travel maths for armor-stand / storage suit-up
 * (pure logic, no Minecraft imports, headless-testable).
 *
 * When Battle starts and the locked suit has a fly-in origin
 * (the armor stand it was displayed on, or above/behind the
 * player for storage), the whole geo suit renders offset from
 * the player, travelling origin -> player while the existing
 * assembly clip staggers the individual plates. Travel takes
 * FLY_IN_TICKS of the 38-tick assembly window: the suit
 * ARRIVES at 24t, then the faceplate swings shut (25-34t)
 * and the last plates lock onto a suit that is already home.
 * Arriving before the clip ends is deliberate - plates must
 * never lock onto empty air away from the body, and the
 * vanilla body stays visible for the whole travel
 * (SuitClientState.bodyPartVisible), so no frame has neither
 * body nor suit (the dev3 invisible suit-up bug class).
 */
public final class SuitFlyInMath {
    private SuitFlyInMath() {}

    /** Ticks the suit spends travelling to the player. */
    public static final int FLY_IN_TICKS = 24;

    /** Origins farther than this from the player are stale /
     *  corrupt sync data: render on the body instead of
     *  sending the suit across the map. Backend stand search
     *  radius is 64, so 96 leaves generous headroom. */
    public static final double MAX_FLY_IN_DISTANCE = 96.0;

    /** Raw travel fraction 0..1 for an assembly age in ticks
     *  (fractional age = tick age + partialTick, smooth). */
    public static double rawProgress(double ageTicks) {
        if (ageTicks <= 0) return 0;
        if (ageTicks >= FLY_IN_TICKS) return 1;
        return ageTicks / FLY_IN_TICKS;
    }

    /** Eased travel fraction: launch acceleration, gentle
     *  arrival (easeInOutCubic). Exactly 0 at age 0 and
     *  exactly 1 at/after FLY_IN_TICKS, so the suit locks
     *  onto the player position with no residual offset. */
    public static double progress(double ageTicks) {
        double t = rawProgress(ageTicks);
        return t < 0.5
                ? 4 * t * t * t
                : 1 - Math.pow(-2 * t + 2, 3) / 2;
    }

    /** Mid-flight arc height for a travel distance: a slight
     *  rise so the suit swoops instead of sliding in a
     *  straight line, capped so a 64-block stand fly-in does
     *  not loop over rooftops. */
    public static double arcHeight(double distance) {
        return Math.max(0, Math.min(3.0, distance * 0.08));
    }

    /**
     * Suit feet position at an assembly age: eased lerp from
     * origin to target plus the arc on Y (arc peaks mid-flight
     * and is 0 at both ends, so departure/arrival are exact).
     * Returns {x, y, z}.
     */
    public static double[] suitPosition(
            double originX, double originY, double originZ,
            double targetX, double targetY, double targetZ,
            double ageTicks) {
        double raw = rawProgress(ageTicks);
        double eased = progress(ageTicks);
        double dx = targetX - originX;
        double dy = targetY - originY;
        double dz = targetZ - originZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double arc = Math.sin(Math.PI * raw) * arcHeight(dist);
        return new double[]{
                originX + dx * eased,
                originY + dy * eased + arc,
                originZ + dz * eased};
    }

    /**
     * World-space offset -> SuitLayer PoseStack local offset.
     * At layer render time vanilla has applied, in order:
     * translate to the entity, rotate Y by (180 - bodyYaw),
     * scale(-1, -1, 1), translate(0, -1.501, 0). Translations
     * do not affect a direction, so the inverse for an offset
     * is: undo the yaw, then undo the mirror scale (its own
     * inverse). Local +Y is world DOWN here (same convention
     * as the renderLiftY translate in SuitLayer).
     * Returns {x, y, z} to pass to PoseStack.translate.
     */
    public static double[] worldToLayerLocal(
            double dx, double dy, double dz, double bodyYawDeg) {
        double theta = Math.toRadians(bodyYawDeg - 180.0);
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        // R_y(theta): x' = x*cos + z*sin, z' = -x*sin + z*cos
        double rx = dx * cos + dz * sin;
        double rz = -dx * sin + dz * cos;
        // Undo scale(-1, -1, 1).
        return new double[]{-rx, -dy, rz};
    }
}
