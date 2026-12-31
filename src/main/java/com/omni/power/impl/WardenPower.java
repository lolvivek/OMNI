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
    @Override public String originStory() { return "The deep dark heard you first - and let you live. Passive Sculk Senses: vibration vision, sonic damage halved."; }
    @Override public String passiveName() { return "Sculk Senses"; }
    @Override public String passiveDescription() {
        return "Normal: sneak-tap VIBRATION SENSE reveals movers through walls. Battle: blind vibration vision. Sonic boom damage halved.";
    }
    @Override public String capstoneTitle() { return "Warden of the Deep Dark"; }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // M0 - allowed in Normal Mode (weak). Battle: heavy shockwave.
            new Ability("Super Punch", 12f, 0,
                    "Real melee punch like the mob: ~30 damage, disables shields 5s, huge knockback. Normal: weak, 3s cd.",
                    CastType.PUNCH, false,
                    (player, scale, powerTier) -> WardenForm.punch(player, scale, powerTier)),
            // M15 - battle only.
            new Ability("Sculk Shockwave", 18f, 15,
                    "Highlights all mobs/players within 10 blocks, then shockwave damage + knockback. Battle form only.",
                    CastType.SLAM,
                    (player, scale, powerTier) -> WardenForm.shockwave(player, scale, powerTier)),
            // M35 - battle only.
            new Ability("Sculk Dive", 20f, 35,
                    "Cast spreads sculk; sneak on any sculk (natural spread too) to dive, sneak+{cast} to emerge.",
                    CastType.SLAM,
                    (player, scale, powerTier) -> WardenForm.sculkDive(player, scale, powerTier)),
            // M60 - battle only.
            new Ability("Darkness Roar", 30f, 60,
                    "Roar: nearby players get Blindness + Darkness for 6s.",
                    CastType.ROAR,
                    (player, scale, powerTier) -> WardenForm.roar(player, scale, powerTier)),
            // M85 ult - allowed in Normal Mode (weak).
            new Ability("Sonic Boom", 40f, 85,
                    "Sonic beam ignores armor like the mob. Battle: strong, destroys blocks. Normal: weak.",
                    CastType.PUSH, false,
                    (player, scale, powerTier) -> WardenForm.sonicBoom(player, scale, powerTier))
        );
    }
}
