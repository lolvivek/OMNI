package com.omni.power.armor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.UUID;

/**
 * One built suit: a blueprint design + its redstone Power
 * pool, thunder charge buffer and persistent condition HP
 * (max by material - SuitDesign.suitMaxHp; legacy suits
 * migrate at full HP). This is the physical thing that can
 * be locked in, taken as an item, traded, placed on an
 * armor stand and destroyed - the worn runtime state in
 * OmniData is only a mirror of the locked BuiltSuit
 * (SuitWorkshop.applyLocked / storeWorn).
 *
 * Dev22: no feature system. Every suit has the same three
 * universal abilities in slots 1-3 (SuitAbility); slots
 * 4-5 are empty. The features/slots arrays stay only as
 * legacy NBT/packet shape: features always load cleared,
 * slots always load as the universal three, whatever an
 * old save held. Design, name, trim, creator, dust,
 * charge and HP load exactly as before.
 *
 * NBT only, no server logic: toTag/fromTag/copy are pure
 * and unit-tested; fromTag sanitises legacy tags instead
 * of crashing.
 */
public class BuiltSuit {
    /** Unique suit id (UUID string). Forever: lock-in,
     *  suit item NBT and armor-stand copies key off it. */
    public String id = UUID.randomUUID().toString();
    /** SuitDesign id (blueprint). */
    public String designId = "";
    /** Player-chosen name (sanitised, SuitWorkshop). */
    public String name = "";
    /** Trim/accent id ("" = none). Cosmetic. */
    public String trim = "";
    /** Who built it = the ONLY owner (dev63: suit sharing
     *  removed - nobody else can enter/use/recall it). */
    public String creatorName = "";
    public String creatorUuid = "";
    /** Legacy part boxes (11): always empty since dev22. */
    public String[] features = SuitAbility.emptyFeatures();
    /** Ability slots (5): universal three + empty 4-5. */
    public String[] slots = SuitAbility.defaultSlots();
    /** Redstone dust Power pool 0..6400 (1 dust = 100). */
    public float power = 0f;
    /** Thunder charge buffer 0..6400, spent first. */
    public float charge = 0f;
    /** Persistent condition HP (dev12). Damage in Battle
     *  splits into this pool; it survives wear-off, Battle
     *  toggle, logout, armor-stand display and trading
     *  (item NBT). 0 = destroyed (the suit is removed, so a
     *  stored 0 only comes from a hand-edited tag). */
    public float hp = 0f;
    /** Max condition HP for this suit's design. Stored per
     *  suit so a future balance change never silently
     *  rescales existing suits. */
    public float maxHp = 0f;

    public BuiltSuit() {}

    public BuiltSuit(String designId, String name,
                     String creatorName, String creatorUuid) {
        // Normalise: a legacy pre-dev15 design id becomes
        // its skinNN model id, so new saves never write
        // a deleted id back out.
        SuitDesign resolved = SuitDesign.byId(designId);
        this.designId = resolved != null ? resolved.id
                : designId == null ? "" : designId;
        this.name = name == null ? "" : name;
        this.creatorName = creatorName == null ? "" : creatorName;
        this.creatorUuid = creatorUuid == null ? "" : creatorUuid;
        // Fresh suit = full condition.
        SuitDesign design = design();
        this.maxHp = design != null ? design.suitMaxHp() : 0f;
        this.hp = this.maxHp;
    }

    /**
     * Make hp/maxHp sane in place. A missing/invalid max
     * is recomputed from the design (legacy migration:
     * full HP); a present hp clamps into 0..max. Unknown
     * design + no stored max = 0/0 (condition reads 100%,
     * damage/repair refuse until the design resolves).
     */
    public void ensureCondition() {
        if (!Float.isFinite(maxHp) || maxHp <= 0f) {
            SuitDesign design = design();
            maxHp = design != null ? design.suitMaxHp() : 0f;
            hp = maxHp; // legacy: migrate at full HP
            return;
        }
        if (!Float.isFinite(hp)) hp = maxHp;
        hp = Math.max(0f, Math.min(maxHp, hp));
    }

    /** Condition percent 0..100 (SuitDesign rules). */
    public int conditionPercent() {
        return SuitDesign.conditionPercent(hp, maxHp);
    }

    /** Condition fraction 0..1 (low-condition effects). */
    public float conditionFraction() {
        return SuitDesign.conditionFraction(hp, maxHp);
    }

    /** Owner-only rule (dev63): only the creator may
     *  enter, possess, place, load or recall this suit.
     *  Empty creator = legacy unowned suit, claimable once
     *  (possess/enter stamps the claimer as creator). */
    public boolean isOwner(String playerUuid) {
        return creatorUuid == null || creatorUuid.isEmpty()
                || creatorUuid.equals(playerUuid);
    }

    public SuitDesign design() {
        return SuitDesign.byId(designId);
    }

    /** Name to show: chosen name (legacy auto-names read
     *  as the MODEL name, dev15), else the design name. */
    public String displayName() {
        SuitDesign design = design();
        if (design == null) {
            return name != null && !name.isBlank() ? name : "Suit";
        }
        return SuitDesign.savedNameDisplay(name, design);
    }

    /** Loaded redstone dust count (ceil of the pool). */
    public int dustCount() {
        return SuitDesign.dustCount(power);
    }

    public float totalPower() {
        return SuitPowerMath.total(power, charge);
    }

    /** Deep copy (item NBT / possession transfer must never
     *  alias the owner's list entry). */
    public BuiltSuit copy() {
        BuiltSuit copy = new BuiltSuit();
        copy.id = id;
        copy.designId = designId;
        copy.name = name;
        copy.trim = trim;
        copy.creatorName = creatorName;
        copy.creatorUuid = creatorUuid;
        // Legacy arrays never carry live data (dev22).
        copy.features = SuitAbility.emptyFeatures();
        copy.slots = SuitAbility.defaultSlots();
        copy.power = power;
        copy.charge = charge;
        copy.hp = hp;
        copy.maxHp = maxHp;
        return copy;
    }

    // ---------- NBT ----------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id == null ? "" : id);
        tag.putString("designId", designId == null ? "" : designId);
        tag.putString("name", name == null ? "" : name);
        tag.putString("trim", trim == null ? "" : trim);
        tag.putString("creatorName",
                creatorName == null ? "" : creatorName);
        tag.putString("creatorUuid",
                creatorUuid == null ? "" : creatorUuid);
        tag.put("features", stringList(
                SuitAbility.emptyFeatures(), 11));
        tag.put("slots", stringList(
                SuitAbility.defaultSlots(), 5));
        tag.putFloat("power", power);
        tag.putFloat("charge", charge);
        ensureCondition();
        tag.putFloat("hp", hp);
        tag.putFloat("maxHp", maxHp);
        return tag;
    }

    private static ListTag stringList(String[] values, int size) {
        ListTag list = new ListTag();
        for (int i = 0; i < size; i++) {
            list.add(StringTag.valueOf(
                    values != null && i < values.length
                            && values[i] != null ? values[i] : ""));
        }
        return list;
    }

    /**
     * Load + sanitise. Unknown designs are kept as-is (the
     * Workshop validates before use; rendering already
     * null-checks), pools clamp to 0..6400, a missing id
     * gets a fresh UUID. Legacy feature installs are
     * cleared and legacy slot assignments replaced by the
     * universal three (dev22) - the suit itself, its dust,
     * charge and condition survive untouched.
     */
    public static BuiltSuit fromTag(CompoundTag tag) {
        BuiltSuit suit = new BuiltSuit();
        if (tag == null) return suit;
        String loadedId = tag.getString("id");
        suit.id = loadedId.isEmpty()
                ? UUID.randomUUID().toString() : loadedId;
        // Legacy design ids migrate to skinNN on load.
        SuitDesign loadedDesign = SuitDesign.byId(
                tag.getString("designId"));
        suit.designId = loadedDesign != null ? loadedDesign.id
                : tag.getString("designId");
        suit.name = tag.getString("name");
        suit.trim = tag.getString("trim");
        suit.creatorName = tag.getString("creatorName");
        suit.creatorUuid = tag.getString("creatorUuid");
        suit.features = SuitAbility.emptyFeatures();
        suit.slots = SuitAbility.defaultSlots();
        suit.power = Math.max(0f, Math.min(SuitDesign.MAX_POWER,
                tag.getFloat("power")));
        suit.charge = SuitPowerMath.clampCharge(
                tag.getFloat("charge"));
        // Condition (dev12): legacy tags have no hp/maxHp
        // keys and migrate at FULL HP for their design.
        // Present values clamp; a stored 0 hp stays 0
        // (destroyed/hand-edited - repair refuses it).
        if (tag.contains("maxHp") || tag.contains("hp")) {
            suit.maxHp = tag.getFloat("maxHp");
            suit.hp = tag.contains("hp")
                    ? tag.getFloat("hp") : Float.NaN;
            if (!Float.isFinite(suit.maxHp) || suit.maxHp <= 0f) {
                SuitDesign design = suit.design();
                suit.maxHp = design != null
                        ? design.suitMaxHp() : 0f;
            }
            if (!Float.isFinite(suit.hp)) suit.hp = suit.maxHp;
            suit.hp = Math.max(0f,
                    Math.min(suit.maxHp, suit.hp));
        } else {
            SuitDesign design = suit.design();
            suit.maxHp = design != null
                    ? design.suitMaxHp() : 0f;
            suit.hp = suit.maxHp;
        }
        return suit;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof BuiltSuit suit)) return false;
        return id.equals(suit.id)
                && designId.equals(suit.designId)
                && name.equals(suit.name)
                && trim.equals(suit.trim)
                && creatorName.equals(suit.creatorName)
                && creatorUuid.equals(suit.creatorUuid)
                && power == suit.power && charge == suit.charge
                && hp == suit.hp && maxHp == suit.maxHp;
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
