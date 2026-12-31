package com.omni.power.armor;

/**
 * Shared suit cast-animation clip category. Ordinal order is
 * the SuitCastAnimPacket wire order - do not reorder. Only
 * PALM_BLAST (Repulsor), SHOULDER_LAUNCH (Back Missiles),
 * BEAM_BRACE (Twin Repulsor) and NONE are sent since dev22
 * removed the feature system; the rest stay so pose maths
 * and packet ordinals keep their old meanings.
 */
public enum SuitAnimCategory {
    PALM_BLAST, SHOULDER_LAUNCH, BEAM_BRACE, SHIELD_RAISE,
    GRAPPLE, SLAM, SCAN, INJECTOR, BLINK, OVERDRIVE, NONE
}
