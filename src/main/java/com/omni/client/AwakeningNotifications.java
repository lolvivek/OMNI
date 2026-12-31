package com.omni.client;

import com.omni.registry.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Dev48 cinematic awakening notification framework.
 *
 * Reusable + extensible: register one Spec per power with
 * its own timeline length, entrance, frame palette,
 * particle behaviour, motif/creature, origin subtitle
 * and sounds. Rendering lives in PowerRevealHud; this
 * registry is the per-power animation definition, so a
 * new power adds ONE register(...) line here and no
 * renderer edits. Client-side only; the server sends
 * just the power id to the unlocking player alone.
 *
 * Frame/motif art is original code-drawn vector shapes
 * (reference image was style inspiration only - ornate
 * fantasy RPG frame, glowing border - nothing copied).
 */
public final class AwakeningNotifications {
    private AwakeningNotifications() {}

    /** How the frame enters (unique per power). */
    public enum Entrance {
        RISE_FLAME, SPLIT_STORM, TELEPORT, DROP_STONE,
        SONAR, FROST_GROW, VINE_GROW, WISP_DRIFT,
        ASSEMBLE
    }

    /** Creature / emblem drawn above+overlapping frame. */
    public enum Motif {
        PHOENIX, LIGHTNING, ENDERMAN, MOUNTAIN, WARDEN,
        ICE_CROWN, TREE, SOUL_SWORD, ARMOR_CORE
    }

    /** Particle behaviour around the frame. */
    public enum Particles {
        EMBERS_RISE, SPARKS_FALL, VOID_STARS, DUST_SETTLE,
        SONAR_MOTES, SNOW_DRIFT, POLLEN, SOUL_WISPS,
        CORE_SPARKS
    }

    public record Spec(String powerId, String name,
                       String subtitle, int primary,
                       int secondary, int deep,
                       Entrance entrance, Motif motif,
                       Particles particles, long totalMs,
                       Supplier<SoundEvent> enterSound,
                       Supplier<SoundEvent> motifSound,
                       Supplier<SoundEvent> exitSound,
                       float enterPitch, float motifPitch) {}

    private static final Map<String, Spec> SPECS =
            new LinkedHashMap<>();

    public static void register(Spec spec) {
        SPECS.put(spec.powerId(), spec);
    }

    public static Spec get(String powerId) {
        return SPECS.get(powerId);
    }

    public static Map<String, Spec> all() {
        return Map.copyOf(SPECS);
    }

    private static Supplier<SoundEvent> move(String id) {
        return () -> ModSounds.move(id, 4);
    }

    static {
        // Origin subtitle = the power's origin title.
        register(new Spec("emberheart", "PYREHEART",
                "PHOENIX SOVEREIGN", 0xFF7A1A, 0xFFC23D,
                0x2A0E04, Entrance.RISE_FLAME, Motif.PHOENIX,
                Particles.EMBERS_RISE, 4600,
                move("emberheart"), move("emberheart"),
                () -> SoundEvents.FIRE_EXTINGUISH,
                0.8f, 1.25f));
        register(new Spec("stormborn", "TEMPEST",
                "LIVING TEMPEST", 0x35B6FF, 0xBFE9FF,
                0x04182E, Entrance.SPLIT_STORM,
                Motif.LIGHTNING, Particles.SPARKS_FALL,
                4300, () -> SoundEvents.LIGHTNING_BOLT_THUNDER,
                move("stormborn"),
                () -> SoundEvents.LIGHTNING_BOLT_IMPACT,
                1.3f, 1.1f));
        register(new Spec("voidwalker", "UMBRA",
                "THE VOID WALKER", 0xB06CFF, 0xE3B8FF,
                0x16042E, Entrance.TELEPORT, Motif.ENDERMAN,
                Particles.VOID_STARS, 5200,
                () -> SoundEvents.ENDERMAN_TELEPORT,
                () -> SoundEvents.ENDERMAN_STARE,
                () -> SoundEvents.ENDERMAN_TELEPORT,
                0.7f, 0.85f));
        register(new Spec("stonefist", "TITANFIST",
                "WORLD BREAKER", 0xD9A05B, 0xF2D8A7,
                0x211407, Entrance.DROP_STONE,
                Motif.MOUNTAIN, Particles.DUST_SETTLE,
                4700, move("stonefist"), move("stonefist"),
                () -> SoundEvents.STONE_BREAK, 0.65f, 0.8f));
        register(new Spec("warden", "THE WARDEN",
                "WARDEN OF THE DEEP DARK", 0x1FE0C4,
                0x9FF5E4, 0x03211D, Entrance.SONAR,
                Motif.WARDEN, Particles.SONAR_MOTES, 5000,
                () -> SoundEvents.WARDEN_SONIC_BOOM,
                () -> SoundEvents.WARDEN_HEARTBEAT,
                () -> SoundEvents.SCULK_SHRIEKER_SHRIEK,
                0.75f, 0.9f));
        register(new Spec("frost", "WINTERFALL",
                "WINTER SOVEREIGN", 0x6FD2FF, 0xE6F7FF,
                0x06263E, Entrance.FROST_GROW,
                Motif.ICE_CROWN, Particles.SNOW_DRIFT,
                4800, move("frost"),
                () -> SoundEvents.GLASS_BREAK,
                () -> SoundEvents.POWDER_SNOW_PLACE,
                1.15f, 1.35f));
        register(new Spec("wood", "HEARTWOOD",
                "HEART OF THE FOREST", 0x57D95E, 0xD8F7A8,
                0x0A2608, Entrance.VINE_GROW, Motif.TREE,
                Particles.POLLEN, 4900, move("wood"),
                () -> SoundEvents.BONE_MEAL_USE,
                () -> SoundEvents.AZALEA_LEAVES_BREAK,
                0.95f, 1.2f));
        register(new Spec("spectral", "SOULFORGE",
                "SOULFORGE SOVEREIGN", 0xC99CFF, 0xF0E2FF,
                0x1D0B33, Entrance.WISP_DRIFT,
                Motif.SOUL_SWORD, Particles.SOUL_WISPS,
                5000, move("spectral"), move("spectral"),
                () -> SoundEvents.SOUL_ESCAPE, 0.85f, 1.15f));
        register(new Spec("archeart", "ARCHEART",
                "HEART OF THE STORM", 0x35C8FF, 0xFFD873,
                0x071A2A, Entrance.ASSEMBLE,
                Motif.ARMOR_CORE, Particles.CORE_SPARKS,
                4900, () -> ModSounds.SUIT_ASSEMBLY.get(),
                () -> ModSounds.SUIT_POWER_UP.get(),
                () -> ModSounds.SUIT_FACEPLATE_CLOSE.get(),
                1.0f, 1.05f));
    }
}
