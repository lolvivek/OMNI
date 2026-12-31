package com.omni.registry;

import com.omni.OmniMod;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Custom sound events (dev12 premium sound remake).
 * Every .ogg is built by tools/make_sounds.py: original
 * synthesis (servo whirs, inharmonic metal clanks,
 * filtered-noise jets, sub thumps, UI blips), with the
 * hero suit sounds additionally blending a few trimmed/
 * filtered Kenney Sci-fi Sounds layers (CC0, dev21 -
 * exact files in docs/SFX_SOURCES.md). No vanilla audio.
 * Mono so positional
 * attenuation works; attenuation distance + subtitle
 * live in assets/omni/sounds.json. Play them LOW with
 * pitch variation (see client/SuitSounds for the
 * client-side suit set + cooldowns).
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(
                    ForgeRegistries.SOUND_EVENTS, OmniMod.MODID);

    // --- ARCHEART suit body ---
    public static final RegistryObject<SoundEvent> SUIT_ASSEMBLY =
            reg("suit_assembly");
    public static final RegistryObject<SoundEvent> SUIT_FOLD =
            reg("suit_fold");
    public static final RegistryObject<SoundEvent> SUIT_FACEPLATE_OPEN =
            reg("suit_faceplate_open");
    public static final RegistryObject<SoundEvent> SUIT_FACEPLATE_CLOSE =
            reg("suit_faceplate_close");
    public static final RegistryObject<SoundEvent> SUIT_STEP =
            reg("suit_step"); // 2 file variants
    public static final RegistryObject<SoundEvent> SUIT_SERVO =
            reg("suit_servo"); // 2 file variants

    // --- flight ---
    public static final RegistryObject<SoundEvent> SUIT_FLIGHT_START =
            reg("suit_flight_start");
    public static final RegistryObject<SoundEvent> SUIT_FLIGHT_LOOP =
            reg("suit_flight_loop");
    public static final RegistryObject<SoundEvent> SUIT_AFTERBURNER_START =
            reg("suit_afterburner_start");
    public static final RegistryObject<SoundEvent> SUIT_AFTERBURNER_LOOP =
            reg("suit_afterburner_loop");
    public static final RegistryObject<SoundEvent> SUIT_LAND =
            reg("suit_land");

    // --- warnings / Power ---
    public static final RegistryObject<SoundEvent> SUIT_WARNING =
            reg("suit_warning");
    public static final RegistryObject<SoundEvent> SUIT_CRITICAL =
            reg("suit_critical");
    public static final RegistryObject<SoundEvent> SUIT_POWER_EMPTY =
            reg("suit_power_empty");
    public static final RegistryObject<SoundEvent> SUIT_POWER_UP =
            reg("suit_power_up");

    // --- feature casts / ults ---
    public static final RegistryObject<SoundEvent> SUIT_PULSE =
            reg("suit_pulse");
    public static final RegistryObject<SoundEvent> SUIT_TWIN_CHARGE =
            reg("suit_twin_charge");
    public static final RegistryObject<SoundEvent> SUIT_TWIN_RELEASE =
            reg("suit_twin_release");
    public static final RegistryObject<SoundEvent> SUIT_BLINK =
            reg("suit_blink");
    public static final RegistryObject<SoundEvent> SUIT_MISSILES =
            reg("suit_missiles");
    public static final RegistryObject<SoundEvent> SUIT_SHIELD =
            reg("suit_shield");
    public static final RegistryObject<SoundEvent> SUIT_FEATURE =
            reg("suit_feature");
    public static final RegistryObject<SoundEvent> SUIT_ULT_CHARGE =
            reg("suit_ult_charge");
    public static final RegistryObject<SoundEvent> SUIT_ULT_FIRE =
            reg("suit_ult_fire");
    public static final RegistryObject<SoundEvent> SUIT_EMERGENCY =
            reg("suit_emergency");
    public static final RegistryObject<SoundEvent> SUIT_DESTROYED =
            reg("suit_destroyed");

    // --- Workshop ---
    public static final RegistryObject<SoundEvent> SUIT_BUILD =
            reg("suit_build");
    public static final RegistryObject<SoundEvent> SUIT_REPAIR =
            reg("suit_repair");
    public static final RegistryObject<SoundEvent> SUIT_DISMANTLE =
            reg("suit_dismantle");

    // --- UI (play forUI, low) ---
    public static final RegistryObject<SoundEvent> SUIT_UI_CLICK =
            reg("suit_ui_click");
    public static final RegistryObject<SoundEvent> SUIT_UI_SELECT =
            reg("suit_ui_select");
    public static final RegistryObject<SoundEvent> SUIT_UI_ERROR =
            reg("suit_ui_error");

    // --- other powers (worst cheap vanilla spots) ---
    public static final RegistryObject<SoundEvent> POWER_DENY =
            reg("power_deny");
    public static final RegistryObject<SoundEvent> POWER_AWAKEN =
            reg("power_awaken");
    public static final RegistryObject<SoundEvent> POWER_LEVELUP =
            reg("power_levelup");
    public static final RegistryObject<SoundEvent> POWER_HEAL =
            reg("power_heal");
    /** Rising charge (shares the ult-charge file). */
    public static final RegistryObject<SoundEvent> POWER_CHARGE =
            reg("power_charge");

    // --- per-move identity signatures (dev12) ---
    // move_<power>_<slot>: element timbre x slot contour,
    // played low under the move's own effect sound so no
    // two casts ever sound the same. Suit abilities have
    // their own custom cast sounds (dev22).
    public static final java.util.Map<String,
            RegistryObject<SoundEvent>> MOVES = new java.util.HashMap<>();

    static {
        for (String power : new String[]{"emberheart", "stormborn",
                "voidwalker", "stonefist", "warden", "frost",
                "wood", "spectral"}) {
            for (int slot = 0; slot < 5; slot++) {
                String name = "move_" + power + "_" + slot;
                MOVES.put(name, reg(name));
            }
        }
    }

    /** Signature for a power move, or null (archeart). */
    public static SoundEvent move(String powerId, int slot) {
        var found = MOVES.get("move_" + powerId + "_" + slot);
        return found == null ? null : found.get();
    }

    private static RegistryObject<SoundEvent> reg(String name) {
        return SOUNDS.register(name, () -> SoundEvent
                .createVariableRangeEvent(
                        new net.minecraft.resources.ResourceLocation(
                                OmniMod.MODID, name)));
    }

    private ModSounds() {}
}
