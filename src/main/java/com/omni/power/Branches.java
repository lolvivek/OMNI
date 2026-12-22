package com.omni.power;

import java.util.ArrayList;
import java.util.List;

/**
 * Branch rules (v2.0.0), shared by server logic, HUD and screens so
 * they can never disagree about which abilities a player has.
 *
 * A power's ability list contains COMMON basics plus Branch A and
 * Branch B abilities. What a player can actually use (their
 * "visible" slots) is: COMMON + their chosen branch. Before they
 * choose (mastery 35, in the K skill tree), only the basics show.
 * The unchosen branch is locked forever.
 */
public final class Branches {
    /** Mastery at which the tree forks and a branch must be chosen. */
    public static final int BRANCH_MASTERY = 35;

    private Branches() {}

    /** Abilities usable with the given saved choice ("A"/"B"/null). */
    public static List<Ability> visible(Power power, String chosen) {
        List<Ability> out = new ArrayList<>();
        for (Ability a : power.abilities()) {
            if (a.branch() == Branch.COMMON
                    || a.branch().name().equals(chosen)) {
                out.add(a);
            }
        }
        return out;
    }

    /** Index of an ability in the power's full list (for its icon). */
    public static int iconIndex(Power power, Ability ability) {
        return power.abilities().indexOf(ability);
    }

    /** Is this ability on the branch the player did NOT choose? */
    public static boolean lockedForever(Ability ability, String chosen) {
        return chosen != null
                && ability.branch() != Branch.COMMON
                && !ability.branch().name().equals(chosen);
    }
}
