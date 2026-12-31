package com.omni.power.armor;

/**
 * Dev28/31: slot 4 + slot 5 ult are TRULY different on each
 * kept suit - different mechanic, name, icon, damage,
 * Power cost and cooldown. Slots 1-3 stay universal.
 * Pure data (no Minecraft imports), unit-tested.
 *
 * MODEL22 diamond cryo / MODEL23 netherite void /
 * MODEL24 gold solar / MODEL25 chainmail storm.
 */
public enum SuitExclusive {
    CRYO_SNARE(SuitDesign.MODEL22, 3, "cryo_snare",
            "Cryo Snare", "Cryo", 240, 70f, 6f, 0x7FE7FF,
            "Enemies frozen solid inside real ice."),
    GLACIAL_CATACLYSM(SuitDesign.MODEL22, 4,
            "glacial_cataclysm", "Glacial Cataclysm",
            "Glacial ULT", 1500, 340f, 22f, 0xBFF3FF,
            "ULTIMATE: ice-spike waves encase all in ice."),
    GRAVITY_WELL(SuitDesign.MODEL23, 3, "gravity_well",
            "Gravity Well", "Gravity", 280, 80f, 5f, 0xB26BFF,
            "Debris and enemies orbit into the well."),
    EVENT_HORIZON(SuitDesign.MODEL23, 4, "event_horizon",
            "Event Horizon", "Horizon ULT", 1800, 380f, 30f,
            0xD9A6FF,
            "ULTIMATE: black core drags all in, crush blast."),
    SOLAR_FLARE(SuitDesign.MODEL24, 3, "solar_flare",
            "Solar Flare", "Flare", 200, 65f, 8f, 0xFFC84D,
            "Fire pillar: burn, blind and knock back."),
    SUNFALL_BARRAGE(SuitDesign.MODEL24, 4, "sunfall_barrage",
            "Sunfall Barrage", "Sunfall ULT", 1400, 320f, 14f,
            0xFFE27A,
            "ULTIMATE: gold solar bolts rain fire."),
    ARC_CHAIN(SuitDesign.MODEL25, 3, "arc_chain",
            "Arc Chain", "Arc", 160, 55f, 7f, 0x4DA6FF,
            "Jagged lightning arcs enemy to enemy."),
    // Dev32: renamed + remade - continuous both-hands
    // thunder stream at the crosshair, distinct from the
    // TEMPEST power (sky strikes/chain/Storm Fly).
    // damage = per 4t pulse over the 110t channel.
    TEMPEST_OVERCHARGE(SuitDesign.MODEL25, 4,
            "twin_thunder_stream", "Twin Thunder Stream",
            "Thunder ULT", 1300, 300f, 1.8f, 0x9AD6FF,
            "ULTIMATE: both hands pour continuous thunder "
                    + "at your crosshair.");

    public final SuitDesign design;
    /** 0-based slot: 3 = slot 4, 4 = slot 5 ult. */
    public final int slot;
    public final String id;
    public final String displayName;
    public final String shortName;
    public final int cooldownTicks;
    public final float powerCost;
    /** Base damage before sharing/PvP scaling. */
    public final float damage;
    public final int rgb;
    public final String description;

    SuitExclusive(SuitDesign design, int slot, String id,
                  String displayName, String shortName,
                  int cooldownTicks, float powerCost,
                  float damage, int rgb, String description) {
        this.design = design;
        this.slot = slot;
        this.id = id;
        this.displayName = displayName;
        this.shortName = shortName;
        this.cooldownTicks = cooldownTicks;
        this.powerCost = powerCost;
        this.damage = damage;
        this.rgb = rgb;
        this.description = description;
    }

    /** Exclusive for a design + slot, or null for universal
     *  slots 1-3. Non-kept designs migrate first, so every
     *  worn suit resolves to one of the 4 kept suits. */
    public static SuitExclusive forDesign(SuitDesign design,
                                          int slot) {
        if (design == null || slot < 3 || slot > 4) return null;
        SuitDesign kept = design.migrated();
        for (SuitExclusive e : values()) {
            if (e.design == kept && e.slot == slot) return e;
        }
        return null;
    }

    public static SuitExclusive byId(String id) {
        if (id == null || id.isEmpty()) return null;
        for (SuitExclusive e : values()) {
            if (e.id.equalsIgnoreCase(id)) return e;
        }
        return null;
    }

    /** Icon texture path under assets/omni/. */
    public String iconPath() {
        return "textures/gui/ability/suit"
                + design.id.substring(4) + "_" + id + ".png";
    }
}
