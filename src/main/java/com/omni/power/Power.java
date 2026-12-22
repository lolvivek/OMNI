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
 * That's it - awakening, reroll, HUD, K screen, skill tree and
 * commands pick it up. The skill tree (passives at M10/25/40/55/70/
 * 90, capstone at M100) is generated around your abilities; override
 * the default methods below to flavour the M40 passive / capstone.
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

    /**
     * Abilities in slot order. Convention: 5 abilities unlocking at
     * mastery 0 / 15 / 35 / 60 / 85 (slot 4 = ult).
     */
    List<Ability> abilities();

    /** Particle used for the M90 aura + M100 capstone aura. */
    default ParticleOptions auraParticle() { return ParticleTypes.END_ROD; }

    /** Name of the M40 passive node in the skill tree. */
    default String passiveName() { return "Inner Power"; }

    /** Description of the M40 passive node. */
    default String passiveDescription() { return "Your power protects you."; }

    /** Title granted at M100 (shown on the K screen). */
    default String capstoneTitle() { return "Awakened One"; }
}
