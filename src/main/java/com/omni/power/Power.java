package com.omni.power;

import java.util.List;

/**
 * A superpower = an id + a display name + a list of abilities.
 *
 * TO ADD YOUR OWN POWER:
 *   1. Make a new class in power/impl/ that implements Power
 *      (copy EmberheartPower.java as a template).
 *   2. Add ONE line in Powers.java:  register(new MyPower());
 * That's it - awakening, reroll, HUD, screen and commands pick it up.
 */
public interface Power {
    /** Unique lowercase id, e.g. "emberheart". Saved in player data - don't rename later. */
    String id();

    /** Name shown to the player, e.g. "Emberheart". */
    String displayName();

    /** One-line flavour text shown on awakening. */
    String description();

    /** Chat/HUD colour as 0xRRGGBB. */
    int color();

    /** Abilities in slot order (slot 0, 1, 2...). */
    List<Ability> abilities();
}
