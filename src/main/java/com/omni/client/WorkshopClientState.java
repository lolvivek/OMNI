package com.omni.client;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Client copy of the player's built suits, fed by
 * WorkshopSyncPacket (dev8 contract: builtSuits NBT list +
 * lockedSuitId, sent on login / after every workshop
 * mutation / on destruction / on Workshop open; dev12
 * also carries item sources, creative flag and the
 * saved builder draft). The packet handler (backend
 * workstream) calls {@link #apply(CompoundTag, String)} on
 * the client thread; WorkshopScreen and VisorHud read here.
 *
 * Parsing is deliberately tolerant about key spellings: the
 * contract fixes the BuiltSuit FIELD names (id, designId,
 * name, trim, creatorName, creatorUuid, power, charge)
 * but not the exact NBT keys, so
 * the obvious spellings are all accepted. Unknown/missing
 * values degrade to empty/zero, never a crash - a malformed
 * sync must not take the Workshop screen down with it.
 *
 * No client-only imports beyond NBT, so common network code
 * can reference this safely (same pattern as ClientData).
 */
public final class WorkshopClientState {
    private WorkshopClientState() {}

    /** One built suit as the client knows it. Immutable. */
    public static final class SuitEntry {
        public final String id;
        public final String designId;
        public final String name;
        public final String trim;
        public final String creatorName;
        public final String creatorUuid;
        /** Legacy part boxes (11): always empty since dev22. */
        public final String[] features;
        /** Ability slots (5): universal three + empty 4-5. */
        public final String[] slots;
        /** Redstone dust pool as Power (1 dust = 100). */
        public final float power;
        /** Thunder charge buffer (spent before dust). */
        public final float charge;
        /** Persistent condition HP (dev12). Legacy syncs
         *  without the keys read full for the design. */
        public final float hp;
        public final float maxHp;

        SuitEntry(String id, String designId, String name,
                  String trim, String creatorName,
                  String creatorUuid, String[] features,
                  String[] slots, float power, float charge,
                  float hp, float maxHp) {
            this.id = id == null ? "" : id;
            this.designId = designId == null ? "" : designId;
            this.name = name == null ? "" : name;
            this.trim = trim == null ? "" : trim;
            this.creatorName = creatorName == null ? "" : creatorName;
            this.creatorUuid = creatorUuid == null ? "" : creatorUuid;
            // Legacy installs/assignments never display:
            // features cleared, slots universal (dev22).
            this.features = com.omni.power.armor.SuitAbility
                    .emptyFeatures();
            this.slots = com.omni.power.armor.SuitAbility
                    .defaultSlots();
            this.power = power;
            this.charge = charge;
            this.maxHp = maxHp;
            this.hp = hp;
        }

        /** Dust count shown in UI: ceil(power / 100). */
        public int dustCount() {
            return power <= 0f ? 0
                    : (int) Math.ceil(power / 100f);
        }

        /** Condition percent 0..100 (dev12 display). */
        public int conditionPercent() {
            return com.omni.power.armor.SuitDesign
                    .conditionPercent(hp, maxHp);
        }

        /** Iron ingots to repair to full (15% each). */
        public int repairIngotsNeeded() {
            return com.omni.power.armor.SuitDesign
                    .repairIngotsNeeded(hp, maxHp);
        }

    }

    /**
     * Remote item sources for one cost item (dev12): what
     * sits in the Ender Chest / Shulker Boxes, synced by
     * the server. Inventory is read live on the client and
     * merged in WorkshopScreen. {@code detail} names each
     * box, e.g. "Red Shulker Box (Inventory slot 12) 4".
     */
    public record SourceEntry(int enderChest, int shulker,
                              String detail) {
        public SourceEntry {
            if (detail == null) detail = "";
        }

        public int remoteTotal() {
            return enderChest + shulker;
        }
    }

    private static List<SuitEntry> suits = List.of();
    private static java.util.Map<String, SourceEntry> sources =
            java.util.Map.of();
    /** Server creative flag from the last sync: Workshop
     *  costs are free (UI also checks the local player). */
    public static boolean creative = false;
    /** Id of the locked-in suit, "" = none. */
    public static String lockedSuitId = "";
    /** Bumped on every apply(); WorkshopScreen polls this to
     *  notice server-confirmed mutations (build animation,
     *  card refresh) without a callback registry. */
    public static int version = 0;
    /** Wall-clock of the last apply(), for animation timing. */
    public static long lastApplyMillis = 0L;
    /** True once any sync has landed (distinguishes "no
     *  suits yet" from "legacy suit, sync not arrived"). */
    public static boolean synced = false;
    /** Saved builder draft from the last sync (dev12),
     *  null = none saved. WorkshopScreen restores it on
     *  open; draftVersion bumps only when the draft
     *  actually changes, so an open screen can tell a
     *  fresh server draft from its own local edits. */
    private static com.omni.power.armor.WorkshopDraft draft;
    public static int draftVersion = 0;

    public static com.omni.power.armor.WorkshopDraft draft() {
        return draft;
    }

    public static List<SuitEntry> suits() {
        return Collections.unmodifiableList(suits);
    }

    public static SuitEntry byId(String id) {
        if (id == null || id.isEmpty()) return null;
        for (SuitEntry s : suits) {
            if (s.id.equals(id)) return s;
        }
        return null;
    }

    public static SuitEntry lockedSuit() {
        return byId(lockedSuitId);
    }

    /** All synced Ender/Shulker sources by item id. */
    public static java.util.Map<String, SourceEntry> sources() {
        return Collections.unmodifiableMap(sources);
    }

    /** Synced Ender/Shulker source for an item id, or null
     *  when none of it sits outside the inventory. */
    public static SourceEntry sourceFor(String itemId) {
        return itemId == null ? null : sources.get(itemId);
    }

    /** Ender + Shulker count for an item id (0 if absent). */
    public static int remoteCount(String itemId) {
        SourceEntry entry = sourceFor(itemId);
        return entry == null ? 0 : entry.remoteTotal();
    }

    /**
     * Full source/location label for a cost row: live
     * inventory count merged with the synced breakdown,
     * e.g. "Inventory 2 · Ender Chest 3 · Red Shulker Box
     * (Inventory slot 12) 4" ("not owned" when zero).
     */
    public static String sourceLabel(String itemId,
                                     int inventoryCount) {
        SourceEntry entry = sourceFor(itemId);
        return com.omni.power.armor.ItemSources.label(
                inventoryCount,
                entry == null ? 0 : entry.enderChest(),
                entry == null ? 0 : entry.shulker(),
                entry == null ? "" : entry.detail());
    }

    /**
     * Replace the whole client state from a sync payload.
     * @param tag root tag holding the built-suits list under
     *            "builtSuits" (aliases accepted); may also be
     *            a single suit tag or null (clears).
     * @param locked id of the locked-in suit ("" = none).
     */
    public static void apply(CompoundTag tag, String locked) {
        List<SuitEntry> parsed = new ArrayList<>();
        if (tag != null) {
            ListTag list = null;
            for (String key : new String[]{"builtSuits", "suits",
                    "built_suits", "list"}) {
                if (tag.contains(key, Tag.TAG_LIST)) {
                    list = tag.getList(key, Tag.TAG_COMPOUND);
                    break;
                }
            }
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    parsed.add(parseSuit(list.getCompound(i)));
                }
            } else if (tag.contains("designId")
                    || tag.contains("design")) {
                // Single-suit tag (defensive; contract sends
                // a list, but never drop a suit on the floor).
                parsed.add(parseSuit(tag));
            }
        }
        // Dev12 item sources + creative flag (absent in
        // older syncs = no remote items, survival costs).
        java.util.Map<String, SourceEntry> parsedSources =
                new java.util.LinkedHashMap<>();
        boolean parsedCreative = false;
        if (tag != null) {
            parsedCreative = tag.getBoolean("creative");
            if (tag.contains("itemSources", Tag.TAG_LIST)) {
                ListTag list = tag.getList("itemSources",
                        Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag entry = list.getCompound(i);
                    String id = entry.getString("id");
                    if (!id.isEmpty()) {
                        parsedSources.put(id, new SourceEntry(
                                entry.getInt("ender"),
                                entry.getInt("shulker"),
                                entry.getString("detail")));
                    }
                }
            }
        }
        sources = parsedSources;
        creative = parsedCreative;
        // Dev12 builder draft: present (even empty) in
        // every current sync; absent = older sync, keep
        // whatever draft we already know.
        if (tag != null && tag.contains("draft",
                Tag.TAG_COMPOUND)) {
            var parsedDraft = com.omni.power.armor
                    .WorkshopDraft.fromTag(
                            tag.getCompound("draft"));
            boolean changed = parsedDraft == null
                    ? draft != null
                    : !parsedDraft.sameAs(draft);
            if (changed) {
                draft = parsedDraft;
                draftVersion++;
            }
        }
        // Broken suits (0% condition) never list, locked
        // or not (DEFECT2): destruction removes the entry
        // server-side, and a stale sync must not resurrect
        // a 0% LOCKED card here either.
        parsed.removeIf(entry -> entry.maxHp > 0f
                && entry.hp <= 0f);
        suits = parsed;
        lockedSuitId = locked == null ? "" : locked;
        // A locked id that is not in the list (destroyed /
        // taken as item, incl. the only suit) reads as no
        // lock in the UI.
        if (!lockedSuitId.isEmpty()
                && byId(lockedSuitId) == null) {
            lockedSuitId = "";
        }
        synced = true;
        version++;
        lastApplyMillis = System.currentTimeMillis();
    }

    /** Item stack for an item id icon (armor set, dust,
     *  repair iron). Empty if the id does not resolve -
     *  icon area stays blank, never a crash. */
    public static net.minecraft.world.item.ItemStack itemStack(
            String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        var item = net.minecraft.core.registries.BuiltInRegistries
                .ITEM.get(new net.minecraft.resources
                        .ResourceLocation(itemId));
        return item == null
                || item == net.minecraft.world.item.Items.AIR
                ? net.minecraft.world.item.ItemStack.EMPTY
                : new net.minecraft.world.item.ItemStack(item);
    }

    private static SuitEntry parseSuit(CompoundTag t) {
        String designId = str(t, "designId", "design",
                "suitDesign");
        var design = com.omni.power.armor.SuitDesign
                .byId(designId);
        float maxHp = num(t, "maxHp", "suitMaxHp");
        if (maxHp <= 0f && design != null) {
            maxHp = design.suitMaxHp(); // legacy = full
        }
        float hp = t.contains("hp") || t.contains("suitHp")
                ? num(t, "hp", "suitHp") : maxHp;
        hp = Math.max(0f, Math.min(maxHp, hp));
        return new SuitEntry(
                str(t, "id", "uuid", "suitId"),
                design != null ? design.id : designId,
                str(t, "name", "suitName"),
                str(t, "trim", "trimId"),
                str(t, "creatorName", "creator"),
                str(t, "creatorUuid", "creatorUUID"),
                com.omni.power.armor.SuitAbility.emptyFeatures(),
                com.omni.power.armor.SuitAbility.defaultSlots(),
                num(t, "power", "suitPower"),
                num(t, "charge", "suitCharge"),
                hp, maxHp);
    }

    private static String str(CompoundTag t, String... keys) {
        for (String k : keys) {
            if (t.contains(k, Tag.TAG_STRING)) {
                return t.getString(k);
            }
        }
        return "";
    }

    private static float num(CompoundTag t, String... keys) {
        for (String k : keys) {
            if (t.contains(k, Tag.TAG_FLOAT)) return t.getFloat(k);
            if (t.contains(k, Tag.TAG_DOUBLE)) {
                return (float) t.getDouble(k);
            }
            if (t.contains(k, Tag.TAG_INT)) return t.getInt(k);
        }
        return 0f;
    }

}
