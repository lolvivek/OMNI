package com.omni.power;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import java.util.List;

/**
 * A superpower = an id + a display name + a list of abilities.
 *
 * TO ADD YOUR OWN POWER:
 *   1. Make a new class in power/impl/ that implements Power
 *      (copy EmberheartPower.java as a template).
 *   2. Add ONE line in Powers.java:  register(new MyPower());
 *   3. Add icons: textures/gui/power/<id>.png (logo) and
 *      textures/gui/ability/<id>_<slot>.png per ability
 *      (32x32, dark bg + glowing silhouette + light frame).
 * That's it - scrolls, HUD, K screen and
 * commands pick it up. Passives unlock automatically by mastery
 * (M10/25/40/55/70/90, capstone at M100 - see Passives.java);
 * override the default methods below to flavour the M40 passive /
 * capstone.
 */
public interface Power {
    /** Unique lowercase id, e.g. "emberheart". Saved in player data - don't rename later. */
    String id();

    /** Name shown to the player, e.g. "Emberheart". */
    String displayName();

    /** One-line flavour text shown when learned from a scroll. */
    String description();

    /** Chat/HUD colour as 0xRRGGBB. */
    int color();

    /**
     * Abilities in list order (icon index = position). Convention:
     * 5 abilities unlocking at mastery 0 / 15 / 35 / 60 / 85 (ult).
     * No branching - every move unlocks by mastery (v2.1.0).
     */
    List<Ability> abilities();

    /**
     * Particle flavour for this power (used by some ability FX).
     * NOTE: v2.0.0 removed the constant M90/M100 body aura - it was
     * laggy. No constant particles around the player anymore.
     */
    default ParticleOptions auraParticle() { return ParticleTypes.END_ROD; }

    /** Name of the M40 passive. */
    default String passiveName() { return "Inner Power"; }

    /** Description of the M40 passive. */
    default String passiveDescription() { return "Your power protects you."; }

    /** Title granted at M100 (shown on the K screen). */
    default String capstoneTitle() { return "Master of Omni"; }
}
