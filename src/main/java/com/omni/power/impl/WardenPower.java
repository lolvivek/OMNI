package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.CastType;
import com.omni.power.Power;
import com.omni.power.WardenForm;
import net.minecraft.core.particles.ParticleTypes;

import java.util.List;

/**
 * THE WARDEN (v2.2.0) - tank power.
 * Battle Mode [B] transforms you into Warden form (slow, armored,
 * BLIND - only teal outlines visible, charge drains). Normal Mode is
 * human with only weak Punch + weak Sonic Boom.
 * Balance tradeoffs: docs/BALANCE.md.
 */
public class WardenPower implements Power {
    @Override public String id() { return "warden"; }
    @Override public String displayName() { return "THE WARDEN"; }
    @Override public String description() {
        return "Darkness is your armor. Press B to become the Warden.";
    }
    @Override public int color() { return 0x14B8A6; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.SCULK_SOUL;
    }
    @Override public String passiveName() { return "Sculk Senses"; }
    @Override public String passiveDescription() {
        return "Normal: sneak-tap VIBRATION SENSE reveals movers through walls. Battle: blind vibration vision.";
    }
    @Override public String capstoneTitle() { return "Warden of the Deep Dark"; }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // M0 - allowed in Normal Mode (weak). Battle: heavy shockwave.
            new Ability("Super Punch", 12f, 0,
                    "Real melee punch: arm pulls back, slams forward, huge knockback. Normal: weak, 3s cd.",
                    CastType.PUNCH, false,
                    (player, scale, mastery) -> WardenForm.punch(player, scale, mastery)),
            // M15 - battle only.
            new Ability("Carry", 15f, 15,
                    "Pick up a target overhead, {cast} again to throw them. Battle form only.",
                    CastType.PULL,
                    (player, scale, mastery) -> WardenForm.carry(player, scale, mastery)),
            // M35 - battle only.
            new Ability("Sculk Dive", 20f, 35,
                    "Place sculk patch; sneak+{cast} on it to burrow underground, sneak+{cast} to emerge.",
                    CastType.SLAM,
                    (player, scale, mastery) -> WardenForm.sculkDive(player, scale, mastery)),
            // M60 - battle only.
            new Ability("Darkness Roar", 30f, 60,
                    "Roar: nearby players get Blindness + Darkness for 6s.",
                    CastType.ROAR,
                    (player, scale, mastery) -> WardenForm.roar(player, scale, mastery)),
            // M85 ult - allowed in Normal Mode (weak).
            new Ability("Sonic Boom", 40f, 85,
                    "Piercing sonic beam. Battle: strong, destroys blocks. Normal: weak.",
                    CastType.PUSH, false,
                    (player, scale, mastery) -> WardenForm.sonicBoom(player, scale, mastery))
        );
    }
}
