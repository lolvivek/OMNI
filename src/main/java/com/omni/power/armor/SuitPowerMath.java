package com.omni.power.armor;

/**
 * Pure suit Power maths: redstone dust pool + thunder charge
 * buffer (user spec 2026-12-25). No Minecraft imports, so
 * headless tests pin every number.
 *
 * Two separate stores, each capped at 64 dust worth (6400):
 *  - dust Power: fuel loaded in chest slot 3 (Workshop).
 *  - charge: thunder energy absorbed by the core. It is
 *    spent FIRST (free energy before fuel), so a TEMPEST
 *    rescue charge is used before eating loaded dust.
 * A strike on a suit with BOTH stores full overloads instead
 * of charging (stun/knockback/sparks, no block damage).
 */
public final class SuitPowerMath {
    private SuitPowerMath() {}

    /** Charge buffer cap: 64 dust worth, same as dust pool. */
    public static final float MAX_CHARGE = SuitDesign.MAX_POWER;
    /** TEMPEST Lightning/Chain strike charge. */
    public static final float LIGHTNING_CHARGE = 750f;
    /** Thunder Weapon Throw hit charge. */
    public static final float THUNDER_WEAPON_CHARGE = 250f;
    /** Slow charge per second inside a TEMPEST redstone chunk. */
    public static final float REDSTONE_CHUNK_CHARGE_PER_SECOND = 10f;

    public static float clampCharge(float charge) {
        return Math.max(0f, Math.min(MAX_CHARGE, charge));
    }

    public static float total(float dustPower, float charge) {
        return Math.max(0f, dustPower) + clampCharge(charge);
    }

    /** Both stores full = next strike overloads. */
    public static boolean isFull(float dustPower, float charge) {
        return dustPower >= SuitDesign.MAX_POWER - 0.001f
                && charge >= MAX_CHARGE - 0.001f;
    }

    /**
     * Spend cost, charge first then dust. Returns
     * {newCharge, newDustPower}; never below zero (callers
     * check affordability first for abilities; drains may
     * spend partial and hit exactly zero = dead suit).
     */
    public static float[] spend(float charge, float dustPower,
                                float cost) {
        float left = Math.max(0f, cost);
        float newCharge = clampCharge(charge);
        float fromCharge = Math.min(newCharge, left);
        newCharge -= fromCharge;
        left -= fromCharge;
        float newDust = Math.max(0f, dustPower - left);
        return new float[]{newCharge, newDust};
    }

    /** Add thunder charge, capped. Returns the new buffer. */
    public static float addCharge(float charge, float amount) {
        return clampCharge(clampCharge(charge)
                + Math.max(0f, amount));
    }

    /** How much of an incoming strike actually fit. */
    public static float absorbed(float charge, float amount) {
        return addCharge(charge, amount) - clampCharge(charge);
    }

    /**
     * Sharing rule (dev26, no mastery): the builder gets
     * full suit output (1.15x, former max); a non-builder
     * wearing a shared suit gets a flat 0.70x - they can
     * use the suit, but never as well as its maker.
     */
    public static float sharingFactor(boolean isBuilder) {
        return isBuilder ? 1.15f : 0.70f;
    }
}
