package com.omni.power;

import java.util.HashMap;
import java.util.Map;

/**
 * Studio animation clips v3.2.0: every move has its OWN
 * full-body keyframed clip parameters (anticipation -> action
 * -> follow-through -> recover, eased in CastPose). Authored
 * alongside Blockbench files in docs/animations/ (generated
 * by tools/make_animations.py from this same table).
 * amp = pose amplitude, twist = torso twist (rad, sign =
 * direction), crouch = body drop, lean = torso pitch.
 * Ults are the biggest. Pure data, unit-tested: all 40 moves
 * distinct.
 */
public final class AnimClips {
    private AnimClips() {}

    public record Clip(String move, CastType type, float amp,
                       float twist, float crouch, float lean) {}

    private static final Map<String, Clip> CLIPS = new HashMap<>();
    private static void add(String move, CastType type, float amp,
                            float twist, float crouch, float lean) {
        CLIPS.put(move, new Clip(move, type, amp, twist, crouch, lean));
    }

    static {
        // Emberheart
        add("Fireball", CastType.PUSH, 1.12f, -0.42f, 0.10f, 0.30f);
        add("Ember Dash", CastType.SPIN, 1.05f, 0.30f, 0.10f, 0.45f);
        add("Meteor Call", CastType.SKY, 1.10f, -0.20f, 0.06f, -0.15f);
        add("Magma Eruption", CastType.SLAM, 1.12f, 0.25f, 0.22f, 0.35f);
        add("Inferno Nova", CastType.SPREAD, 1.30f, 0.0f, 0.18f, -0.20f);
        // Storm
        add("Lightning Strike", CastType.SKY, 1.05f, 0.25f, 0.05f, -0.12f);
        add("Thunder Weapon Throw", CastType.THROW, 1.0f, -0.22f, 0.02f, 0.12f);
        add("Thunder Catch", CastType.CATCH, 1.0f, 0.14f, 0.02f, -0.08f);
        add("Chain Lightning", CastType.POINT, 1.08f, 0.45f, 0.06f, 0.22f);
        add("Thunder Dash", CastType.SPIN, 1.12f, -0.35f, 0.12f, 0.55f);
        add("Tempest", CastType.CHARGE, 1.30f, 0.30f, 0.15f, -0.18f);
        // Voidwalker
        add("Blink", CastType.SPIN, 0.95f, 0.55f, 0.08f, 0.25f);
        add("Shadow Veil", CastType.BUFF, 1.00f, -0.40f, 0.14f, 0.20f);
        add("Phase Strike", CastType.PUNCH, 1.10f, -0.50f, 0.10f, 0.40f);
        add("Void Rift", CastType.PUSH, 1.12f, 0.20f, 0.12f, 0.30f);
        add("Void Grasp", CastType.PULL, 1.28f, -0.30f, 0.16f, 0.28f);
        // Stonefist
        add("Seismic Slam", CastType.SLAM, 1.15f, 0.0f, 0.28f, 0.45f);
        add("Stone Skin", CastType.BUFF, 1.05f, 0.0f, 0.20f, 0.25f);
        add("Earth Wall", CastType.PUSH, 1.10f, 0.15f, 0.24f, 0.38f);
        add("Boulder Throw", CastType.PULL, 1.15f, 0.55f, 0.18f, 0.30f);
        add("Meteor Fist", CastType.SLAM, 1.32f, -0.25f, 0.30f, 0.50f);
        // The Warden
        add("Super Punch", CastType.PUNCH, 1.15f, -0.60f, 0.12f, 0.45f);
        add("Carry", CastType.PULL, 1.10f, 0.30f, 0.20f, 0.35f);
        add("Sculk Dive", CastType.SLAM, 1.08f, 0.0f, 0.35f, 0.55f);
        add("Darkness Roar", CastType.ROAR, 1.18f, 0.0f, 0.10f, -0.30f);
        add("Sonic Boom", CastType.PUSH, 1.30f, 0.0f, 0.18f, 0.42f);
        // Frost
        add("Frost Shard", CastType.POINT, 1.00f, 0.38f, 0.04f, 0.16f);
        add("Ice Dash", CastType.SPIN, 1.05f, -0.28f, 0.14f, 0.48f);
        add("Glacial Prison", CastType.PUSH, 1.10f, -0.18f, 0.12f, 0.32f);
        add("Ice Spikes", CastType.SLAM, 1.12f, 0.22f, 0.26f, 0.42f);
        add("Absolute Zero", CastType.CHARGE, 1.30f, -0.25f, 0.16f, -0.15f);
        // Wood
        add("Wood Whip", CastType.PULL, 1.08f, 0.60f, 0.08f, 0.28f);
        add("Root Trap", CastType.SLAM, 1.05f, -0.20f, 0.30f, 0.48f);
        add("Poison Bloom", CastType.BUFF, 1.05f, 0.35f, 0.10f, 0.12f);
        add("Wood Build", CastType.POINT, 1.15f, 0.30f, 0.12f, 0.22f);
        add("Giant Tree", CastType.GROW, 1.32f, 0.0f, 0.28f, -0.22f);
        // Spectral (v3.4.0)
        add("Spectral Spear", CastType.PULL, 1.12f, -0.48f, 0.10f, 0.28f);
        add("Spectral Spear Throw", CastType.THROW, 1.0f, -0.20f, 0.02f, 0.12f);
        add("Chakram Throw", CastType.THROW, 0.95f, -0.18f, 0.02f, 0.10f);
        add("Chakram Catch", CastType.CATCH, 0.95f, 0.12f, 0.02f, -0.06f);
        add("Chakrams", CastType.SPIN, 1.18f, 0.62f, 0.12f, 0.20f);
        add("Spectral Hands", CastType.SPREAD, 1.20f, 0.0f, 0.14f, 0.20f);
        add("Spectral Crossbow", CastType.POINT, 1.05f, 0.18f, 0.06f, 0.14f);
                add("Spectral Hammer", CastType.SKY, 1.34f, 0.22f, 0.24f, -0.18f);
        // Shared
        // Heal has NO clip (v3.6.1 owner): arms stay normal/idle,
        // only white+gold rising particles. Do not re-add a pose.
        add("Transform", CastType.ROAR, 1.00f, 0.0f, 0.16f, -0.28f);
        add("TransformBack", CastType.BUFF, 0.88f, 0.0f, 0.08f, 0.10f);
        add("Awakening", CastType.SPREAD, 1.35f, 0.0f, 0.20f, -0.30f);
    }

    public static Clip forMove(String move, CastType fallback) {
        Clip clip = move == null ? null : CLIPS.get(move);
        if (clip != null) return clip;
        return new Clip(move == null ? "" : move, fallback,
                1.0f, 0.25f, 0.10f, 0.25f);
    }

    public static int count() { return CLIPS.size(); }
    public static java.util.Collection<Clip> all() {
        return CLIPS.values();
    }
}
