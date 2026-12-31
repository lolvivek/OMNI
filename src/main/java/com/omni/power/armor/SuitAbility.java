package com.omni.power.armor;

/**
 * The five ARCHEART suit abilities (dev25/26): every built
 * suit has exactly these, always, in slots 1-5, all
 * unlocked immediately (no mastery). No feature system -
 * nothing to install, assign, conflict or combo. Ids keep
 * the old universal ids so saved
 * slot mirrors and cooldown maps from older builds still
 * read as the same abilities. Pure data, unit-tested.
 */
public enum SuitAbility {
    REPULSOR("pulse_blast", "Repulsor", 0, 12f, 0, // dev25 drain only
            SuitAnimCategory.PALM_BLAST,
            "Hand beam: hitscan damage where you aim."),
    BACK_MISSILES("micro_missiles", "Back Missiles", 100, 45f,
            16, SuitAnimCategory.SHOULDER_LAUNCH,
            "Back-pod missiles arc to the target in your sights and break aimed blocks."),
    TWIN_REPULSOR("twin_repulsor", "Twin Repulsor", 160, 70f,
            20, SuitAnimCategory.BEAM_BRACE,
            "Hold to charge, release: both hands fire one huge beam."),
    SHIELD_PULSE("shield_pulse", "Shield Pulse", 200, 60f,
            14, SuitAnimCategory.BEAM_BRACE,
            "Pulse knocks back enemies and deflects projectiles."),
    CORE_OVERDRIVE("core_overdrive", "Core Overdrive", 1200, 300f,
            30, SuitAnimCategory.BEAM_BRACE,
            "ULTIMATE: chest-core beam, huge destruction.");

    public final String id;
    public final String displayName;
    /** Cooldown in ticks after a cast. */
    public final int cooldownTicks;
    /** Suit Power cost (1 redstone dust = 250 Power). */
    public final float powerCost;
    /** Hold/channel ticks the cast pose stays braced. */
    public final int holdTicks;
    public final SuitAnimCategory animCategory;
    public final String description;

    SuitAbility(String id, String displayName, int cooldownTicks,
                float powerCost, int holdTicks,
                SuitAnimCategory animCategory,
                String description) {
        this.id = id;
        this.displayName = displayName;
        this.cooldownTicks = cooldownTicks;
        this.powerCost = powerCost;
        this.holdTicks = holdTicks;
        this.animCategory = animCategory;
        this.description = description;
    }

    /** Ability fixed to a 0-based slot, or null out of range. */
    public static SuitAbility forSlot(int slot) {
        return switch (slot) {
            case 0 -> REPULSOR;
            case 1 -> BACK_MISSILES;
            case 2 -> TWIN_REPULSOR;
            case 3 -> SHIELD_PULSE;
            case 4 -> CORE_OVERDRIVE;
            default -> null;
        };
    }

    public static SuitAbility byId(String id) {
        if (id == null || id.isEmpty()) return null;
        for (SuitAbility ability : values()) {
            if (ability.id.equalsIgnoreCase(id)) return ability;
        }
        return null;
    }

    /** The 5-slot mirror every suit carries. */
    public static String[] defaultSlots() {
        return new String[]{REPULSOR.id, BACK_MISSILES.id,
                TWIN_REPULSOR.id, SHIELD_PULSE.id, CORE_OVERDRIVE.id};
    }

    /** Legacy 11 part boxes, always empty since dev22.
     *  Kept only so old NBT/packet shapes load and clear. */
    public static String[] emptyFeatures() {
        String[] features = new String[11];
        java.util.Arrays.fill(features, "");
        return features;
    }
}
