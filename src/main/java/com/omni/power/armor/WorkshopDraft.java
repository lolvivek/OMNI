package com.omni.power.armor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Arrays;

/**
 * One player's unsaved Workshop builder draft: blueprint +
 * name + trim + core dust, plus the built suit being
 * edited ("" = building new). Saved server-side in
 * OmniData capability NBT, so closing the Workshop,
 * logging out or restarting the server keeps the draft.
 *
 * A draft is NOT a suit: no items are consumed or held by
 * it. Building/editing still re-validates and recounts in
 * SuitWorkshop. Dev22: no features to place and no slots
 * to assign (slots 1-3 are universal), so the legacy
 * features/slots arrays always sanitise to empty /
 * universal whatever an old draft or packet held.
 */
public class WorkshopDraft {
    /** Blueprint design id (always a real design). */
    public final String designId;
    /** Suit name being typed ("" = not named yet). */
    public final String name;
    /** Trim id ("" = none). */
    public final String trim;
    /** Legacy part boxes (11): always empty since dev22. */
    public final String[] features;
    /** Ability slots (5): universal three + empty 4-5. */
    public final String[] slots;
    /** Core dust chosen for a new build (1..64). */
    public final int dust;
    /** Built suit being edited, "" = building a new one.
     *  Cleared by the server if that suit no longer
     *  exists, so a stale edit never resurrects. */
    public final String editSuitId;

    /** Fresh draft: MODEL 03, truly empty, starter dust. */
    public WorkshopDraft() {
        this(SuitDesign.MODEL22.id, "", "",
                SuitAbility.emptyFeatures(),
                SuitAbility.defaultSlots(),
                SuitDesign.STARTER_DUST, "");
    }

    public WorkshopDraft(String designId, String name,
                         String trim, String[] features,
                         String[] slots, int dust,
                         String editSuitId) {
        this.designId = SuitDesign.byId(designId) != null
                ? SuitDesign.byId(designId).id
                : SuitDesign.MODEL22.id;
        this.name = SuitWorkshop.sanitizeName(name, "");
        this.trim = SuitWorkshop.sanitizeTrim(trim);
        this.features = cleanFeatures(features);
        this.slots = cleanSlots(slots, this.features);
        this.dust = Math.max(1,
                Math.min(SuitDesign.MAX_DUST, dust));
        String edit = editSuitId == null
                ? "" : editSuitId.trim();
        this.editSuitId = edit.length() > 64 ? "" : edit;
    }

    /** Validated copy with a different edit target. */
    public WorkshopDraft withEditSuitId(String suitId) {
        return new WorkshopDraft(designId, name, trim,
                features, slots, dust, suitId);
    }

    public WorkshopDraft copy() {
        return new WorkshopDraft(designId, name, trim,
                features, slots, dust, editSuitId);
    }

    /** RESET: draft back to blueprint/name/trim/dust only
     *  (dev22: nothing fitted or assigned exists to clear,
     *  legacy arrays already sanitise empty/universal). */
    public WorkshopDraft clearedItems() {
        return new WorkshopDraft(designId, name, trim,
                SuitAbility.emptyFeatures(),
                SuitAbility.defaultSlots(), dust, editSuitId);
    }

    /** Anything RESET would change? Dev22: no fitted or
     *  assigned items exist, so never. */
    public boolean hasResettableItems() {
        return false;
    }

    /** Fitted item count: always 0 since dev22. */
    public int fittedItemCount() {
        return 0;
    }

    public boolean sameAs(WorkshopDraft other) {
        return other != null
                && designId.equals(other.designId)
                && name.equals(other.name)
                && trim.equals(other.trim)
                && Arrays.equals(features, other.features)
                && Arrays.equals(slots, other.slots)
                && dust == other.dust
                && editSuitId.equals(other.editSuitId);
    }

    // ---------- sanitising (restore validation) ----------

    /** Legacy installs are ignored: always empty. */
    private static String[] cleanFeatures(String[] in) {
        return SuitAbility.emptyFeatures();
    }

    /** Slots are fixed universal abilities, never assigned. */
    private static String[] cleanSlots(String[] in,
                                       String[] features) {
        return SuitAbility.defaultSlots();
    }

    // ---------- NBT ----------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("designId", designId);
        tag.putString("name", name);
        tag.putString("trim", trim);
        tag.put("features", stringList(features,
                11));
        tag.put("slots", stringList(slots, 5));
        tag.putInt("dust", dust);
        tag.putString("editSuitId", editSuitId);
        return tag;
    }

    /** Load + sanitise. Null/empty tag = no draft. */
    public static WorkshopDraft fromTag(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) return null;
        return new WorkshopDraft(
                tag.getString("designId"),
                tag.getString("name"),
                tag.getString("trim"),
                stringArray(tag, "features",
                        11),
                stringArray(tag, "slots", 5),
                tag.contains("dust")
                        ? tag.getInt("dust")
                        : SuitDesign.STARTER_DUST,
                tag.getString("editSuitId"));
    }

    private static ListTag stringList(String[] values,
                                      int size) {
        ListTag list = new ListTag();
        for (int i = 0; i < size; i++) {
            list.add(StringTag.valueOf(
                    values != null && i < values.length
                            && values[i] != null ? values[i] : ""));
        }
        return list;
    }

    private static String[] stringArray(CompoundTag tag,
                                        String key, int size) {
        String[] out = new String[size];
        Arrays.fill(out, "");
        ListTag list = tag.getList(key, Tag.TAG_STRING);
        for (int i = 0; i < Math.min(size, list.size()); i++) {
            out[i] = list.getString(i);
        }
        return out;
    }
}
