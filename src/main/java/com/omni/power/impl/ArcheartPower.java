package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.CastType;
import com.omni.power.Power;
import com.omni.power.armor.SuitAbilities;
import net.minecraft.core.particles.ParticleTypes;

import java.util.List;

/**
 * ARCHEART (9th Main Power, user-named 2026-12-25): the
 * powered-armor power. Internal id "archeart" forever.
 *
 * Dev22 old style: slots 1-3 are the fixed universal suit
 * abilities (Repulsor / Back Missiles / Twin Repulsor) on
 * every suit; slot 4 + slot 5 ult are per-suit
 * exclusives (dev28). No features to install
 * or assign, no passives, no combos. The Ability entries
 * below exist so HUD/K screen/commands have a real power
 * to show; OmniLogic routes the cast key straight into
 * SuitAbilities.cast - no stamina cost (suit Power pays),
 * no tier gate, no generic CastAnimPacket (the suit
 * cast pose is its own clip). Battle mode + locked suit
 * IS the form; there is no separate transform. Awakening:
 * Broken Armor only, never the generic pool.
 */
public class ArcheartPower implements Power {
    @Override public String id() { return "archeart"; }
    @Override public String displayName() { return "ARCHEART"; }
    @Override public String description() {
        return "Build your suit. Redstone heart, thunder in the core - "
                + "your armor is the power.";
    }
    /** Arc-reactor cyan-white. */
    @Override public int color() { return 0x35C8FF; }
    @Override public net.minecraft.core.particles.ParticleOptions
            auraParticle() {
        return ParticleTypes.ELECTRIC_SPARK;
    }
    @Override public String originStory() { return "Your armor broke saving your life - then it reforged itself around a redstone heart. Passive Workshop + Core Link: build flying suits, suit drain -15%."; }
    @Override public String passiveName() { return "Workshop + Core Link"; }
    @Override public String passiveDescription() {
        return "Build suits from armor + items in the Workshop (K). "
                + "Every suit flies: double-jump to fly, press "
                + "your Sprint key to toggle afterburner, hold "
                + "your Sneak key to descend and land. Thunder "
                + "charges a dead suit. Core Link: your suit "
                + "idle/flight Power drain -15%.";
    }
    @Override public String capstoneTitle() { return "Heart of the Storm"; }

    @Override
    public List<Ability> abilities() {
        // All 5 suit abilities (dev25/26).
        // unlock 0 and stamina 0 are honest - suit Power +
        // ability cooldown are the limiters.
        return List.of(
            slot(0, "Repulsor", CastType.POINT),
            slot(1, "Back Missiles", CastType.POINT),
            slot(2, "Twin Repulsor", CastType.CHARGE),
            slot(3, "Suit Exclusive", CastType.PUSH),
            slot(4, "Suit Ultimate", CastType.CHARGE));
    }

    private static Ability slot(int index, String name,
                                CastType castType) {
        return new Ability(name, 0f, 0,
                index < 3
                        ? "Universal suit ability. Costs suit "
                                + "Power, not stamina."
                        : index == 3
                        ? "Different on every suit. Costs suit Power."
                        : "ULTIMATE, different on every suit.",
                castType,
                // Fallback if ever called through the generic
                // path: OmniLogic intercepts archeart first.
                (player, scale, powerTier) ->
                        SuitAbilities.cast(player, index));
    }
}
