package com.omni.power;

/**
 * Hold-heal usage limit (dev12 remake). Pure maths, no MC
 * imports, unit-tested in TestOmni.
 *
 * The bar is NOT your HP (hearts own that). It is how much
 * healing you have used: starts at 0, fills while you hold
 * the heal key, healing stops at full, and it drains back
 * to 0 over ~20s while you are not healing. Releasing and
 * re-pressing never refills it - only waiting drains it -
 * so the old press/release budget-reset exploit is gone.
 *
 * Balance kept from the old channel: one full bar = the
 * old 6s burst budget (OmniData.healBudget = rate x 6s of
 * HP), same heal rate, same stamina per HP. Sustained
 * healing is now capped by the drain (a full bar back over
 * 20s), instead of the old 3s cooldown after a full burst
 * (or near-continuous healing via early release).
 */
public final class HealUse {
    private HealUse() {}

    /** Seconds of full-rate healing to fill the bar. */
    public static final float BURST_SECONDS = 6f;
    /** Ticks of not healing to drain a full bar to 0. */
    public static final int DRAIN_TICKS = 400; // 20s
    /** Bar starts glowing/pulsing from here. */
    public static final float NEAR_FULL = 0.8f;
    /** Full within float dust counts as full. */
    public static final float FULL_EPS = 0.0001f;

    public static float clamp01(float use) {
        if (Float.isNaN(use)) return 0f;
        return Math.max(0f, Math.min(1f, use));
    }

    public static boolean isFull(float use) {
        return clamp01(use) >= 1f - FULL_EPS;
    }

    public static boolean canHeal(float use) {
        return !isFull(use);
    }

    /**
     * What the HUD bar must SHOW for a server value and
     * the client's smoothed/extrapolated value (DEFECT3).
     * Server-full wins outright: the shown value lags the
     * fill and the extrapolation starts draining the
     * moment the channel stops at full, so trusting the
     * shown value alone could render the full state as a
     * black/empty track with no Full text. A shown value
     * at/above 99.5% also snaps to exactly full (no 1px
     * gap, no 99% label at the limit). NaN shown reads 0
     * unless the server says full.
     */
    public static float displayUse(float serverUse,
                                   float shownUse) {
        if (isFull(serverUse)) return 1f;
        float shown = clamp01(shownUse);
        return shown >= 0.995f ? 1f : shown;
    }

    /** True when the bar must render its full state:
     *  full fill + "Full" label. */
    public static boolean displayFull(float serverUse,
                                      float shownUse) {
        return displayUse(serverUse, shownUse) >= 1f;
    }

    /**
     * Bar state text: "Full" at the limit, else the
     * percent - including "0%", so a visible bar never
     * shows an empty track with no label (DEFECT3).
     */
    public static String stateLabel(float serverUse,
                                    float shownUse) {
        if (displayFull(serverUse, shownUse)) return "Full";
        return Math.round(
                displayUse(serverUse, shownUse) * 100f) + "%";
    }

    /** HP of healing left before the bar is full. */
    public static float capacityLeftHp(float use, float budgetHp) {
        return (1f - clamp01(use)) * Math.max(0f, budgetHp);
    }

    /**
     * Usage after healing {@code healedHp} of a
     * {@code budgetHp} full bar. Fills by HP actually
     * healed, so the hurt-halved rate fills it half as
     * fast - you never pay bar for healing you did not get.
     */
    public static float afterHealing(float use, float healedHp,
                                     float budgetHp) {
        if (budgetHp <= 0f) return 1f;
        return clamp01(clamp01(use)
                + Math.max(0f, healedHp) / budgetHp);
    }

    /** Usage after {@code ticks} of not healing (drain). */
    public static float drained(float use, int ticks) {
        return clamp01(clamp01(use)
                - Math.max(0, ticks) / (float) DRAIN_TICKS);
    }

    /**
     * Where the server value will be {@code seconds} after
     * a sync, if the channel state stays as synced. The
     * client extrapolates with this between the 2/sec
     * syncs, so the bar glides every frame instead of
     * jumping on each sync tick.
     */
    public static float extrapolated(float syncedUse,
                                     boolean channeling,
                                     boolean hurt,
                                     float seconds) {
        float dt = Math.max(0f, seconds);
        if (channeling) {
            float rate = (hurt ? 0.5f : 1f) / BURST_SECONDS;
            return clamp01(clamp01(syncedUse) + rate * dt);
        }
        return clamp01(clamp01(syncedUse)
                - dt * 20f / DRAIN_TICKS);
    }

    /**
     * One frame of display smoothing: exponential lerp of
     * the shown value toward the (extrapolated) target.
     * Frame-rate independent, never overshoots, and a big
     * gap (respawn/login/reset) snaps instead of sweeping
     * across the bar.
     */
    public static float smoothStep(float shown, float target,
                                   float dtSeconds) {
        float t = clamp01(target);
        if (shown < 0f || Float.isNaN(shown)
                || Math.abs(t - shown) > 0.3f) {
            return t;
        }
        float dt = Math.max(0f, Math.min(0.1f, dtSeconds));
        float k = 1f - (float) Math.exp(-dt * 12f);
        float next = shown + (t - shown) * k;
        return Math.abs(t - next) < 0.0005f ? t : clamp01(next);
    }

    /** Idle seconds before the bar auto-hides. */
    public static final float IDLE_HIDE_SECONDS = 2.5f;

    /**
     * Should the bar be on screen? Temporary-HUD rules:
     * always while healing or holding the heal key, for
     * IDLE_HIDE_SECONDS after the last heal activity
     * (so you see where the bar settled / how fast it
     * drains), and while FULL - that is a warning ("you
     * cannot heal yet"), warnings do not auto-hide.
     * A partly-drained bar with no activity hides: the
     * drain keeps running server-side, pressing heal
     * fades it back in at the current value.
     */
    public static boolean barVisible(boolean channeling,
                                     boolean healHeld,
                                     float use,
                                     float secondsSinceActivity) {
        if (channeling || healHeld || isFull(use)) return true;
        return secondsSinceActivity < IDLE_HIDE_SECONDS
                && clamp01(use) > 0.003f;
    }

    /**
     * One frame of bar fade: smooth ease in (~0.35s),
     * gentler fade out (~0.7s), frame-rate independent,
     * never overshoots. Re-pressing mid-fade-out simply
     * reverses from the current alpha - no pop.
     */
    public static float fadeStep(float alpha, boolean visible,
                                 float dtSeconds) {
        float want = visible ? 1f : 0f;
        float dt = Math.max(0f, Math.min(0.1f, dtSeconds));
        float rate = visible ? 8f : 4f;
        float next = alpha + (want - alpha)
                * (1f - (float) Math.exp(-dt * rate));
        return Math.abs(want - next) < 0.01f ? want
                : Math.max(0f, Math.min(1f, next));
    }

    /**
     * Near-full glow pulse 0..1 (0 below NEAR_FULL, then a
     * smooth breathing pulse that quickens as it fills).
     */
    public static float pulse(float use, long timeMs) {
        float u = clamp01(use);
        if (u < NEAR_FULL) return 0f;
        float strength = (u - NEAR_FULL) / (1f - NEAR_FULL);
        double speed = 2.2 + 2.6 * strength; // rad/s-ish
        double wave = 0.5 + 0.5 * Math.sin(timeMs / 1000.0 * speed * Math.PI);
        return (float) (strength * (0.45 + 0.55 * wave));
    }
}
