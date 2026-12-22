package com.omni.power;

/**
 * Skill-tree branch of an ability (v2.0.0).
 *
 * COMMON abilities are the shared basics everyone gets. At mastery
 * 35 the tree forks: the player picks Branch A or Branch B for that
 * power, that branch continues (M35 / M60 / M85 ult), and the other
 * branch is locked FOREVER for that power (only /omni reset, the
 * full data wipe, undoes it). Choice is per power and saved in
 * player data, so it survives death and logout.
 */
public enum Branch {
    COMMON, A, B;

    /** Parse a saved choice ("A"/"B"), null if not chosen yet. */
    public static Branch fromSaved(String saved) {
        if ("A".equals(saved)) return A;
        if ("B".equals(saved)) return B;
        return null;
    }
}
