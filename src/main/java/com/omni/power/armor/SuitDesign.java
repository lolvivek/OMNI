package com.omni.power.armor;

import java.util.HashMap;
import java.util.Map;

/**
 * The suit models: MODEL 01..MODEL 21 (dev15 catalog skins,
 * ids skin01..skin21), kept MODEL 22..MODEL 25 and hidden
 * legacy MODEL 27..MODEL 30 (dev17 pack skins). Pure data,
 * no Minecraft imports, unit-testable headless.
 *
 * Zero inheritance from the deleted pre-dev15 suits: no
 * per-design passive, no per-design stat bias. A model is
 * look + material; every stat/balance number below is
 * derived from the MATERIAL only, so two models of the
 * same material play identically. Render scale is
 * 1.00/1.00 for all. MODEL03 + pack models are HERO models
 * (vanilla player proportions, geo height 32.5u, suit-as-skin
 * exact texture, slim arms where the skin is slim); the
 * other 20 keep the dev15 sleek template (37.6u, CLASSIC).
 * Pose anchors: SuitPoseMath.anchorsForDesign.
 *
 * Dev69: kept MODEL22..25 textures (and hidden legacy
 * MODEL03) are original Omni designs drawn from scratch
 * by tools/make_original_suit_skins.py - colour identity
 * only, no supplied/NovaSkin texture in the jar.
 *
 * Assets contract (generator workstream): geo at
 * assets/omni/geo/suit/<id>.geo.json, texture at
 * assets/omni/textures/entity/suit/<id>.png (+ _glowmask).
 * Regenerate textures: tools/make_original_suit_skins.py;
 * geo seals: tools/make_hero_suit.py --wearable-all.
 */
public enum SuitDesign {
    MODEL01("skin01", "MODEL 01", Material.NETHERITE),
    MODEL02("skin02", "MODEL 02", Material.CHAINMAIL),
    MODEL03("skin03", "MODEL 03", Material.IRON,
            Build.CLASSIC, true),
    MODEL04("skin04", "MODEL 04", Material.DIAMOND),
    MODEL05("skin05", "MODEL 05", Material.IRON),
    MODEL06("skin06", "MODEL 06", Material.DIAMOND),
    MODEL07("skin07", "MODEL 07", Material.GOLD),
    MODEL08("skin08", "MODEL 08", Material.GOLD),
    MODEL09("skin09", "MODEL 09", Material.LEATHER),
    MODEL10("skin10", "MODEL 10", Material.LEATHER),
    MODEL11("skin11", "MODEL 11", Material.DIAMOND),
    MODEL12("skin12", "MODEL 12", Material.CHAINMAIL),
    MODEL13("skin13", "MODEL 13", Material.CHAINMAIL),
    MODEL14("skin14", "MODEL 14", Material.DIAMOND),
    MODEL15("skin15", "MODEL 15", Material.NETHERITE),
    MODEL16("skin16", "MODEL 16", Material.NETHERITE),
    MODEL17("skin17", "MODEL 17", Material.NETHERITE),
    MODEL18("skin18", "MODEL 18", Material.GOLD),
    MODEL19("skin19", "MODEL 19", Material.LEATHER),
    MODEL20("skin20", "MODEL 20", Material.IRON),
    MODEL21("skin21", "MODEL 21", Material.NETHERITE),
    // Kept suits (hero architecture, dev69 original
    // textures from tools/make_original_suit_skins.py).
    // Material = tier by look; stats stay material-only.
    MODEL22("skin22", "MODEL 22", Material.DIAMOND,
            Build.SLIM, true),
    MODEL23("skin23", "MODEL 23", Material.NETHERITE,
            Build.CLASSIC, true),
    MODEL24("skin24", "MODEL 24", Material.GOLD,
            Build.CLASSIC, true),
    MODEL25("skin25", "MODEL 25", Material.CHAINMAIL,
            Build.CLASSIC, true),
    MODEL27("skin27", "MODEL 27", Material.DIAMOND,
            Build.CLASSIC, true),
    MODEL28("skin28", "MODEL 28", Material.NETHERITE,
            Build.CLASSIC, true),
    MODEL29("skin29", "MODEL 29", Material.IRON,
            Build.CLASSIC, true),
    MODEL30("skin30", "MODEL 30", Material.LEATHER,
            Build.SLIM, true);

    /** Base armor material = stat family + blueprint grouping.
     *  punchBonus (dev42, owner: suited punch hits harder by
     *  material): flat damage added to an EMPTY-HAND punch
     *  while worn (SuitPassives.punch). Balanced, not
     *  super strong: ladder by material hardness -
     *  leather 1, chainmail 2, gold alloy 3, iron 4,
     *  diamond 5, netherite 6 (top punch = diamond-sword
     *  class per hit). Kept suits:
     *  MODEL25 chainmail, MODEL24 gold, MODEL22 diamond,
     *  MODEL23 netherite. */
    public enum Material {
        LEATHER(1), CHAINMAIL(2), IRON(4), GOLD(3),
        DIAMOND(5), NETHERITE(6);

        public final float punchBonus;

        Material(float punchBonus) {
            this.punchBonus = punchBonus;
        }
    }

    /**
     * Silhouette class. Dev15 catalog: every model CLASSIC.
     * Hero pack models use SLIM where the supplied skin has
     * slim (3u) arms, CLASSIC for 4u arms - geometry arm
     * width must match the skin. HEAVY is unused.
     */
    public enum Build {
        SLIM, CLASSIC, HEAVY
    }

    public final String id;
    public final String displayName;
    public final Material material;
    /** Workshop stat bars, 0..10, derived from material. */
    public final int armorBias;
    public final int speedBias;
    public final int flightBias;
    public final int firepowerBias;
    /** Silhouette archetype (arm width for hero models). */
    public final Build build;
    /** Hero architecture (MODEL03 + pack models):
     *  vanilla proportions, exact skin texture, geo 32.5u,
     *  hero anchors. False = dev15 sleek template. */
    public final boolean hero;
    /** Render scale: 1.00/1.00 for all (geo authored
     *  in final visual units; hitbox/eye height stay
     *  vanilla, visual only). */
    public final float scaleWidth;
    public final float scaleHeight;
    /** Authored helmet-top height in geo units:
     *  hero 32.5, sleek 37.6. */
    public final float geoHeightU;

    SuitDesign(String id, String displayName, Material material) {
        this(id, displayName, material, Build.CLASSIC, false);
    }

    SuitDesign(String id, String displayName, Material material,
               Build build, boolean hero) {
        this.id = id;
        this.displayName = displayName;
        this.material = material;
        // Material-only stat bars (dev15): roughly the old
        // per-material averages, one row per material.
        int[] bias = switch (material) {
            case LEATHER -> new int[]{3, 7, 4, 4};
            case CHAINMAIL -> new int[]{4, 7, 5, 5};
            case IRON -> new int[]{6, 6, 5, 6};
            case GOLD -> new int[]{5, 7, 8, 6};
            case DIAMOND -> new int[]{8, 5, 5, 7};
            case NETHERITE -> new int[]{8, 6, 6, 8};
        };
        this.armorBias = bias[0];
        this.speedBias = bias[1];
        this.flightBias = bias[2];
        this.firepowerBias = bias[3];
        this.build = build;
        this.hero = hero;
        this.scaleWidth = 1.00f;
        this.scaleHeight = 1.00f;
        this.geoHeightU = hero ? 32.50f : 37.60f;
    }

    private static final Map<String, SuitDesign> BY_ID = new HashMap<>();
    static {
        for (SuitDesign d : values()) BY_ID.put(d.id, d);
        // Save-compat ONLY (dev15): suits saved under a
        // deleted pre-dev15 design id load as the skin
        // model that design's look came from. These ids
        // never appear in any display surface; new saves
        // always write skinNN (BuiltSuit normalises on
        // load, WorkshopDraft/commands store design.id).
        BY_ID.put("scrapjack", MODEL10);
        BY_ID.put("ranger", MODEL19);
        BY_ID.put("ghost", MODEL09);
        BY_ID.put("prototype", MODEL12);
        BY_ID.put("lancer", MODEL13);
        BY_ID.put("rigger", MODEL02);
        BY_ID.put("vanguard", MODEL03);
        BY_ID.put("bulwark", MODEL20);
        BY_ID.put("viper", MODEL05);
        BY_ID.put("helios", MODEL07);
        BY_ID.put("stratos", MODEL18);
        BY_ID.put("centurion", MODEL08);
        BY_ID.put("aegis", MODEL06);
        BY_ID.put("heartcore", MODEL11);
        BY_ID.put("paladin", MODEL04);
        BY_ID.put("spectre", MODEL01);
        BY_ID.put("omega", MODEL15);
        BY_ID.put("siege", MODEL17);
    }

    /** @return design for a saved/command id (legacy ids
     *  migrate, see above), or null if unknown/none. */
    /** Dev22 owner: ONLY 4 suits - best quality top 4 of
     *  the best-9 (MODEL22 silver HD slim, MODEL23 white/
     *  red HD, MODEL24 red/gold, MODEL25 white/silver).
     *  Everything else is hidden from Workshop/commands
     *  and migrates safely to a kept suit by material,
     *  preserving the built suit's HP/power/name. */
    public static final java.util.List<SuitDesign> KEPT =
            java.util.List.of(MODEL22, MODEL23, MODEL24,
                    MODEL25);

    public boolean isKept() {
        return KEPT.contains(this);
    }

    /** Dev41 (owner approved dev40 hero): every kept suit
     *  MODEL22-25 is fitted wearable 3D armor over the
     *  visible player - exact-texture underlayer + seals +
     *  raised plates, no invisible player, faceplate open
     *  shows the real face. */
    public boolean wearableLayer() {
        return isKept();
    }

    public SuitDesign migrated() {
        if (isKept()) return this;
        return switch (material) {
            case DIAMOND, LEATHER -> MODEL22;
            case NETHERITE -> MODEL23;
            case GOLD -> MODEL24;
            case CHAINMAIL, IRON -> MODEL25;
        };
    }

    public static SuitDesign byId(String id) {
        if (id == null || id.isEmpty()) return null;
        String key = id.toLowerCase(java.util.Locale.ROOT);
        SuitDesign d = BY_ID.get(key);
        if (d != null) return d.migrated();
        // Save-compat for a removed pack design (dev45):
        // an unknown skin22..skin30 id in an old save loads
        // as MODEL23 (same netherite tier), preserving the
        // built suit's HP/power/name. It is never suggested
        // by commands or shown in the Workshop.
        if (key.matches("skin\\d\\d")) {
            int n = Integer.parseInt(key.substring(4));
            if (n >= 22 && n <= 30) return MODEL23;
        }
        return null;
    }

    /** Neutral Workshop subtitle: class + material only,
     *  e.g. "Classic \u00b7 iron". No epithet, ever. */
    public String neutralSubtitle() {
        String cls = switch (build) {
            case SLIM -> "Slim";
            case CLASSIC -> "Classic";
            case HEAVY -> "Heavy";
        };
        return cls + " \u00b7 "
                + material.name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Boot-jet cone size factor: hero vanilla boots 0.60,
     *  sleek template by build class. */
    public float flameScale() {
        if (hero) return 0.60f;
        return switch (build) {
            case SLIM -> 1.00f;
            case CLASSIC -> 0.92f;
            case HEAVY -> 1.24f;
        };
    }

    /** Rendered helmet-top height in blocks: authored geo
     *  height at scale 1.00 (sole planted at y=0). */
    public float renderedHeight() {
        return geoHeightU / 16f;
    }

    /**
     * Display for a saved suit name (dev15 rename compat):
     * a legacy auto-name (a deleted design id uppercased,
     * or that + " Suit", or the current id/display name)
     * reads as the MODEL name. A genuinely custom name is
     * untouched. Legacy ids resolve through byId's
     * save-compat map, so no old name is ever displayed.
     */
    public static String savedNameDisplay(String name,
                                          SuitDesign design) {
        if (design == null) return name == null ? "" : name;
        if (name == null || name.isBlank()) return design.displayName;
        String trimmed = name.trim();
        boolean suitSuffix = trimmed.toLowerCase(
                java.util.Locale.ROOT).endsWith(" suit");
        String base = suitSuffix
                ? trimmed.substring(0, trimmed.length() - 5).trim()
                : trimmed;
        SuitDesign auto = byId(base);
        if (auto != null) {
            return auto.displayName
                    + (suitSuffix ? " Suit" : "");
        }
        if (base.equalsIgnoreCase(design.displayName)) {
            return design.displayName
                    + (suitSuffix ? " Suit" : "");
        }
        return name;
    }

    // ---------- derived balance numbers (pure, unit-tested) ----------

    /**
     * Redstone Power model: chest slot 3 holds a redstone
     * dust stack, max 64 (a redstone block = 9 dust).
     * 1 dust = 250 Power (dev24 super-effective), pool 0..16000, dust count =
     * ceil(power/100). Power only drains (idle 0.15/s in
     * Battle, flight 4-12/s, abilities 12-70, Normal
     * zero) except thunder charge (separate buffer,
     * SuitPowerMath). No design passive refills or
     * discounts it (dev15).
     */
    public static final float POWER_PER_DUST = 250f;
    public static final int MAX_DUST = 64;
    public static final float MAX_POWER = MAX_DUST * POWER_PER_DUST;
    /** Starter dust granted by /omni suit set + awakening. */
    public static final int STARTER_DUST = 16;

    public float powerCapacity() { return MAX_POWER; }

    // ---------- suit condition (persistent HP) ----------

    /**
     * Max suit HP by material only (dev15): leather 120,
     * chainmail 160, iron 200, gold 170, diamond 280,
     * netherite 340. Every built suit stores its own
     * hp/maxHp (BuiltSuit); this is the max a fresh/legacy
     * suit of this model starts with.
     */
    public float suitMaxHp() {
        return switch (material) {
            case LEATHER -> 120f;
            case CHAINMAIL -> 160f;
            case IRON -> 200f;
            case GOLD -> 170f;
            case DIAMOND -> 280f;
            case NETHERITE -> 340f;
        };
    }

    /** Condition percent 0..100 for display: floor, but a
     *  suit with any HP left never reads 0%, and only a
     *  truly full suit reads 100%. max<=0 = unsynced = 100. */
    public static int conditionPercent(float hp, float maxHp) {
        if (maxHp <= 0f || !Float.isFinite(maxHp)) return 100;
        if (!Float.isFinite(hp) || hp >= maxHp) return 100;
        if (hp <= 0f) return 0;
        return Math.max(1, Math.min(99,
                (int) Math.floor(hp * 100f / maxHp)));
    }

    /** Condition fraction 0..1 (low-condition effects). */
    public static float conditionFraction(float hp, float maxHp) {
        if (maxHp <= 0f || !Float.isFinite(maxHp)
                || !Float.isFinite(hp)) return 1f;
        return Math.max(0f, Math.min(1f, hp / maxHp));
    }

    /** Repair rate: 1 iron ingot = 15% of max HP. */
    public static final float REPAIR_FRACTION_PER_INGOT = 0.15f;

    public static float repairPerIngot(float maxHp) {
        return Math.max(0f, maxHp) * REPAIR_FRACTION_PER_INGOT;
    }

    /** Ingots to repair to full: ceil(missing / per-ingot).
     *  0 when full (or max unknown). */
    public static int repairIngotsNeeded(float hp, float maxHp) {
        if (maxHp <= 0f || !Float.isFinite(maxHp)
                || !Float.isFinite(hp) || hp >= maxHp) return 0;
        float missing = maxHp - Math.max(0f, hp);
        return (int) Math.ceil(missing / repairPerIngot(maxHp)
                - 1e-4f);
    }

    public static int dustCount(float power) {
        return power <= 0f ? 0
                : (int) Math.ceil(power / POWER_PER_DUST);
    }

    /** Low Power indicator threshold (owner dev33): the
     *  warning appears ONLY when 10 or fewer redstone
     *  dust worth of Power is left - never earlier. */
    public static final int LOW_POWER_DUST = 10;
    /** Red/critical zone inside low power: 2 dust left. */
    public static final int CRITICAL_POWER_DUST = 2;

    /** True when the Low Power indicator should show:
     *  some Power left, but <= LOW_POWER_DUST dust worth.
     *  Dead suit (0) has its own hint, not this one. */
    public static boolean isLowPower(float totalPower) {
        return totalPower > 0f
                && dustCount(totalPower) <= LOW_POWER_DUST;
    }

    public static boolean isCriticalPower(float totalPower) {
        return totalPower > 0f
                && dustCount(totalPower) <= CRITICAL_POWER_DUST;
    }

    /** Flying speed for the suit GUI in km/h (owner
     *  dev34; dev33 showed m/s). Client velocity is
     *  blocks/tick: x20 = blocks (= metres)/second,
     *  x3.6 = km/h, so x72 overall. Total magnitude:
     *  climb/dive count too. */
    public static double flightSpeedKmh(double vx, double vy,
                                        double vz) {
        return Math.sqrt(vx * vx + vy * vy + vz * vz) * 72.0;
    }

    /** Empty-hand punch damage while worn (dev42): vanilla
     *  bare fist 1 + material punchBonus. MODEL25 = 3,
     *  MODEL24 = 4, MODEL22 = 6, MODEL23 = 7. Stat/crit
     *  multipliers still scale the vanilla part on top. */
    public float punchDamage() {
        return 1f + material.punchBonus;
    }

    /** Physical buffs in Battle, scaled by the material
     *  stat bias, capped. Attack damage delta
     *  (MULTIPLY_TOTAL): firepower x1.5%. */
    public double strengthDelta() {
        return 0.08 + Math.min(0.12, firepowerBias * 0.012); // dev24 default strength
    }

    /** Jump velocity bonus (LivingJumpEvent): speed bias
     *  around neutral 5, +-0.02 per point, capped. */
    public double jumpBonus() {
        return 0.05 + Math.max(0, Math.min(0.06,
                (speedBias - 5) * 0.012)); // small jump boost
    }

    /** Mining speed multiplier delta (BreakSpeed event). */
    public double miningDelta() {
        return Math.min(0.30, firepowerBias * 0.03);
    }

    /** Extra armor points while worn: bias 0..10 -> 0..8.
     *  Modest on purpose: worn vanilla armor still counts
     *  under the suit, so the suit must not double-stack. */
    public double armorBonus() {
        return armorBias * 0.8;
    }

    /** Extra armor toughness while worn (tough materials). */
    public double toughnessBonus() {
        return armorBias >= 8 ? 2.0 : armorBias >= 6 ? 1.0 : 0.0;
    }

    /**
     * Base move-speed multiplier delta (MULTIPLY_TOTAL
     * amount): material speed bias 5 = neutral, each
     * point +-1.5%. No per-design adjustment (dev15).
     */
    public double speedDelta() {
        return 0.06 + Math.max(0, (speedBias - 5) * 0.012); // default speed
    }

    /** Knockback resistance added while worn, by material
     *  (1.0 = immune; no model is immune in dev15). */
    public double knockbackResist() {
        return switch (material) {
            case DIAMOND -> 0.4;
            case NETHERITE -> 0.6;
            default -> 0.0;
        };
    }

    /**
     * Thruster flame colour family, by material (dev15):
     * blue/cyan jets for chainmail/diamond/netherite,
     * normal orange for leather/iron/gold. Rendering:
     * client/JetStreamRenderer geometry streams.
     */
    public boolean blueFlames() {
        return switch (material) {
            case CHAINMAIL, DIAMOND, NETHERITE -> true;
            case LEATHER, IRON, GOLD -> false;
        };
    }

    /** Step-height addition: tough materials (armor bias
     *  7+) step up 0.85 blocks total (vanilla 0.6 + 0.25). */
    public double stepHeightBonus() {
        return armorBias >= 7 ? 0.25 : 0.0;
    }
}
