package com.omni.power;

import java.util.List;

/**
 * Mastery passives (v2.1.0: no skill tree, just a simple list).
 * Passives unlock automatically by mastery level - nothing to
 * click or choose: M10 +10% damage, M25 -10% stamina cost,
 * M40 power passive, M55 +15% damage, M70 +50% stamina regen,
 * M90 Master's Focus +10% damage, M100 capstone +20% damage +
 * upgraded ult + title. No constant aura (removed v2.0.0, laggy).
 *
 * This class only describes the list for the K screen; effects
 * live in OmniData (maths) and OmniLogic/ModEvents (M40 passive).
 */
public final class Passives {
    private Passives() {}

    /**
     * @param mastery     unlock level
     * @param name        passive title
     * @param description one-line effect
     * @param iconPath    texture path under assets/omni/textures/gui/
     */
    public record Passive(int mastery, String name, String description,
                          String iconPath) {}

    public static List<Passive> forPower(Power power) {
        // Spectral's Soul Sword is a from-awakening passive
        // with its own duration/cooldown (v3.4.0), listed first;
        // the K screen shows its live timer on this row.
        if (power.id().equals("spectral")) {
            java.util.List<Passive> list = new java.util.ArrayList<>();
            list.add(new Passive(0, "Soul Sword",
                    "Summoned entering Battle / hostile near: "
                            + "20-40s, auto-slash + deflect, then "
                            + "30-18s cooldown.",
                    "node/passive.png"));
            list.addAll(baseList(power));
            return list;
        }
        return baseList(power);
    }

    private static List<Passive> baseList(Power power) {
        return List.of(
                new Passive(10, "Growing Power",
                        "+5% ability damage.", "node/damage.png"),
                new Passive(25, "Efficient Flow",
                        "Abilities cost 10% less stamina.", "node/stamina.png"),
                new Passive(40, power.passiveName(),
                        power.passiveDescription(), "node/passive.png"),
                new Passive(55, "Master's Edge",
                        "+7% ability damage.", "node/damage.png"),
                new Passive(70, "Deep Reserves",
                        "+50% stamina regeneration.", "node/regen.png"),
                new Passive(90, "Master's Focus",
                        "+5% ability damage. No constant aura.",
                        "node/aura.png"),
                new Passive(100, "CAPSTONE: " + power.capstoneTitle(),
                        "+8% damage, upgraded ult, title.",
                        "node/capstone.png"));
    }
}
