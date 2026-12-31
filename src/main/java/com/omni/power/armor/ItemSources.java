package com.omni.power.armor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where Workshop cost items may come from (dev12 item
 * sources, owner 15:01): server-authoritative counting +
 * consumption across, IN THIS ORDER,
 *   1. the player's 36 main inventory slots (worn armor
 *      and offhand are never consumed),
 *   2. the Ender Chest,
 *   3. Shulker Boxes carried in the inventory, then
 *      Shulker Boxes sitting in the Ender Chest.
 * Partial amounts from several sources combine. Creative
 * mode bypasses costs entirely: always allowed, nothing
 * is ever consumed.
 *
 * Anti-dupe shape (same as the old inventory-only code):
 * recount the WHOLE cost across all sources first, snapshot
 * inventory + Ender Chest (Shulker contents live inside
 * those stacks' NBT, so the copies cover them), consume in
 * source order (plain stacks before enchanted ones inside
 * each source), restore the snapshot on any shortfall.
 *
 * The pure helpers (plan / canAfford / label) take plain
 * numbers so TestOmni pins the order + creative bypass
 * headless; the live scan/consume below is what
 * SuitWorkshop actually calls.
 */
public final class ItemSources {
    private ItemSources() {}

    /** Source tiers in consumption order. */
    public enum Kind {
        INVENTORY("Inventory"),
        ENDER_CHEST("Ender Chest"),
        SHULKER("Shulker Box");

        public final String label;

        Kind(String label) {
            this.label = label;
        }
    }

    /**
     * Owned count of one item split by source.
     * {@code shulkerDetail} names each contributing box,
     * e.g. "Red Shulker Box (Inventory slot 12) 4 ·
     * 'Loot' (Ender Chest slot 3) 2" ("" = none in boxes).
     */
    public record Breakdown(int inventory, int enderChest,
                            int shulker, String shulkerDetail) {
        public Breakdown {
            if (shulkerDetail == null) shulkerDetail = "";
        }

        public int total() {
            return inventory + enderChest + shulker;
        }

        /** "Inventory 2 · Ender Chest 3 · <box detail>". */
        public String label() {
            return ItemSources.label(inventory, enderChest,
                    shulker, shulkerDetail);
        }
    }

    // ---------- pure logic (unit-tested) ----------

    /**
     * Consumption plan for {@code need} items: how many to
     * take from {inventory, enderChest, shulker}, draining
     * each source before touching the next. @return the
     * takes, or null when the sources together fall short
     * (nothing may be consumed then). need <= 0 = all zero.
     */
    public static int[] plan(int need, int inventory,
                             int enderChest, int shulker) {
        if (need <= 0) return new int[]{0, 0, 0};
        int[] have = {Math.max(0, inventory),
                Math.max(0, enderChest), Math.max(0, shulker)};
        if (have[0] + have[1] + have[2] < need) return null;
        int[] take = new int[3];
        int left = need;
        for (int i = 0; i < 3 && left > 0; i++) {
            take[i] = Math.min(left, have[i]);
            left -= take[i];
        }
        return take;
    }

    /** Cost gate: creative always passes, survival needs
     *  the full amount across all sources combined. */
    public static boolean canAfford(boolean creative, int need,
                                    int totalOwned) {
        return creative || need <= 0 || totalOwned >= need;
    }

    /**
     * How many cost items an action may use, capped at
     * {@code cap} (repair: ingots needed for full). Creative
     * counts as "enough for the cap" with an empty inventory;
     * survival is limited to what all sources hold.
     */
    public static int effectiveAvailable(boolean creative,
                                         int totalOwned,
                                         int cap) {
        if (cap <= 0) return 0;
        return creative ? cap
                : Math.max(0, Math.min(totalOwned, cap));
    }

    /**
     * Source/location label for one cost row, zero sources
     * omitted: "Inventory 2 · Ender Chest 3 · Red Shulker
     * Box (Inventory slot 12) 4". All zero = "not owned".
     * The client calls this with its live inventory count +
     * the synced Ender/Shulker breakdown.
     */
    public static String label(int inventory, int enderChest,
                               int shulker, String shulkerDetail) {
        List<String> parts = new ArrayList<>();
        if (inventory > 0) {
            parts.add(Kind.INVENTORY.label + " " + inventory);
        }
        if (enderChest > 0) {
            parts.add(Kind.ENDER_CHEST.label + " " + enderChest);
        }
        if (shulkerDetail != null && !shulkerDetail.isEmpty()) {
            parts.add(shulkerDetail);
        } else if (shulker > 0) {
            parts.add(Kind.SHULKER.label + " " + shulker);
        }
        return parts.isEmpty() ? "not owned"
                : String.join(" · ", parts);
    }

    /** Every item id the Workshop can charge for: all armor
     *  sets, redstone dust, repair iron (dev22: no feature
     *  items). The sync only ships source counts for these. */
    public static Set<String> relevantItemIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (SuitDesign.Material material
                : SuitDesign.Material.values()) {
            for (String id
                    : SuitWorkshop.armorSetItemIds(material)) {
                ids.add(id);
            }
        }
        ids.add("minecraft:redstone");
        ids.add("minecraft:iron_ingot");
        return ids;
    }

    // ---------- live server scan ----------

    private static final class Acc {
        int inventory;
        int enderChest;
        int shulker;
        final List<String> boxParts = new ArrayList<>();
    }

    /** Breakdown per requested item id (missing = zeros). */
    public static Map<String, Breakdown> breakdown(
            ServerPlayer player, Collection<String> itemIds) {
        Map<String, Acc> acc = new LinkedHashMap<>();
        for (String id : itemIds) acc.put(id, new Acc());
        for (ItemStack stack : player.getInventory().items) {
            Acc a = acc.get(idOf(stack));
            if (a != null) a.inventory += stack.getCount();
        }
        var ender = player.getEnderChestInventory();
        for (int i = 0; i < ender.getContainerSize(); i++) {
            ItemStack stack = ender.getItem(i);
            Acc a = acc.get(idOf(stack));
            if (a != null) a.enderChest += stack.getCount();
        }
        for (Box box : boxes(player)) {
            // Aggregate per box first so the label names
            // each box once with its total for the item.
            Map<String, Integer> inBox = new LinkedHashMap<>();
            for (ItemStack stack : boxContents(box.stack)) {
                if (acc.containsKey(idOf(stack))) {
                    inBox.merge(idOf(stack), stack.getCount(),
                            Integer::sum);
                }
            }
            for (Map.Entry<String, Integer> e
                    : inBox.entrySet()) {
                Acc a = acc.get(e.getKey());
                a.shulker += e.getValue();
                a.boxParts.add(box.label + " " + e.getValue());
            }
        }
        Map<String, Breakdown> out = new LinkedHashMap<>();
        for (Map.Entry<String, Acc> e : acc.entrySet()) {
            Acc a = e.getValue();
            out.put(e.getKey(), new Breakdown(a.inventory,
                    a.enderChest, a.shulker,
                    String.join(" · ", a.boxParts)));
        }
        return out;
    }

    /** Breakdown for one item (repair iron, reload dust). */
    public static Breakdown breakdown(ServerPlayer player,
                                      Item item) {
        ResourceLocation key =
                ForgeRegistries.ITEMS.getKey(item);
        if (key == null) return new Breakdown(0, 0, 0, "");
        return breakdown(player, List.of(key.toString()))
                .get(key.toString());
    }

    /** Total owned across inventory + Ender + Shulkers. */
    public static int count(ServerPlayer player, Item item) {
        return breakdown(player, item).total();
    }

    /**
     * WorkshopSyncPacket payload piece: one entry per
     * relevant item that sits in the Ender Chest and/or a
     * Shulker Box ({id, ender, shulker, detail}). Inventory
     * counts are NOT shipped - the client reads its own
     * inventory live and merges. Absent item = 0 remote.
     */
    public static ListTag syncTag(ServerPlayer player) {
        ListTag list = new ListTag();
        for (Map.Entry<String, Breakdown> e
                : breakdown(player, relevantItemIds())
                        .entrySet()) {
            Breakdown b = e.getValue();
            if (b.enderChest() <= 0 && b.shulker() <= 0) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            entry.putString("id", e.getKey());
            entry.putInt("ender", b.enderChest());
            entry.putInt("shulker", b.shulker());
            entry.putString("detail", b.shulkerDetail());
            list.add(entry);
        }
        return list;
    }

    // ---------- live server consume (anti-dupe) ----------

    /**
     * Recount-then-consume a whole cost map across all
     * sources in order. Creative: no-op, always allowed.
     * Nothing is consumed unless everything is present; on
     * any shortfall mid-consume the snapshot is restored.
     * @return plain-words missing-items error, or null.
     */
    public static String consume(ServerPlayer player,
                                 Map<String, Integer> cost) {
        if (player.isCreative()) return null; // free, no touch
        Map<String, Breakdown> owned =
                breakdown(player, cost.keySet());
        Map<String, int[]> plans = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : cost.entrySet()) {
            Breakdown b = owned.getOrDefault(e.getKey(),
                    new Breakdown(0, 0, 0, ""));
            int[] take = plan(e.getValue(), b.inventory(),
                    b.enderChest(), b.shulker());
            if (take == null) {
                return "Need " + e.getValue() + "x "
                        + itemName(e.getKey()) + " (have "
                        + b.total() + ": " + b.label()
                        + "). Nothing consumed.";
            }
            plans.put(e.getKey(), take);
        }
        // Snapshot both containers; Shulker contents ride
        // inside these stacks' NBT, so copies cover them.
        List<ItemStack> invSnapshot = copyAll(
                player.getInventory().items);
        var ender = player.getEnderChestInventory();
        List<ItemStack> enderSnapshot = new ArrayList<>();
        for (int i = 0; i < ender.getContainerSize(); i++) {
            enderSnapshot.add(ender.getItem(i).copy());
        }
        for (Map.Entry<String, Integer> e : cost.entrySet()) {
            Item item = itemOf(e.getKey());
            int[] take = plans.get(e.getKey());
            int left = take[0] > 0 ? consumeFromStacks(
                    player.getInventory().items, item, take[0])
                    : 0;
            if (left == 0 && take[1] > 0) {
                List<ItemStack> enderStacks = new ArrayList<>();
                for (int i = 0; i < ender.getContainerSize();
                        i++) {
                    enderStacks.add(ender.getItem(i));
                }
                left = consumeFromStacks(enderStacks, item,
                        take[1]);
            }
            if (left == 0 && take[2] > 0) {
                left = consumeFromBoxes(player, item, take[2]);
            }
            if (left > 0) { // cannot happen after recount
                restore(player, invSnapshot, enderSnapshot);
                return "Items changed - nothing consumed.";
            }
        }
        player.getInventory().setChanged();
        ender.setChanged();
        return null;
    }

    /** Take {@code take} of {@code item} from live stacks,
     *  plain stacks before enchanted ones (never eat an
     *  enchanted armor piece when a plain one can pay).
     *  @return amount still missing (0 = fully taken). */
    private static int consumeFromStacks(List<ItemStack> stacks,
                                         Item item, int take) {
        int left = take;
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (ItemStack stack : stacks) {
                if (left <= 0) break;
                if (stack.getItem() != item) continue;
                if (pass == 0 && stack.isEnchanted()) continue;
                int n = Math.min(left, stack.getCount());
                stack.shrink(n);
                left -= n;
            }
        }
        return left;
    }

    /** Take from Shulker Boxes (inventory boxes first, then
     *  Ender Chest boxes), plain before enchanted. */
    private static int consumeFromBoxes(ServerPlayer player,
                                        Item item, int take) {
        int left = take;
        List<Box> boxes = boxes(player);
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (Box box : boxes) {
                if (left <= 0) break;
                left = consumeFromBox(box.stack, item, left,
                        pass == 1);
            }
        }
        return left;
    }

    /**
     * Take up to {@code take} of {@code item} out of one
     * box's BlockEntityTag Items list, rewriting counts in
     * place (entry removed at zero). Enchanted stacks are
     * skipped unless {@code allowEnchanted}.
     * @return amount still missing.
     */
    private static int consumeFromBox(ItemStack box, Item item,
                                      int take,
                                      boolean allowEnchanted) {
        CompoundTag tag = box.getTag();
        if (tag == null) return take;
        CompoundTag blockTag = tag.getCompound("BlockEntityTag");
        ListTag items = blockTag.getList("Items",
                Tag.TAG_COMPOUND);
        int left = take;
        for (int i = items.size() - 1; i >= 0 && left > 0; i--) {
            CompoundTag entry = items.getCompound(i);
            ItemStack stack = ItemStack.of(entry);
            if (stack.getItem() != item) continue;
            if (!allowEnchanted && stack.isEnchanted()) continue;
            int n = Math.min(left, stack.getCount());
            int remaining = stack.getCount() - n;
            if (remaining <= 0) {
                items.remove(i);
            } else {
                entry.putByte("Count", (byte) remaining);
            }
            left -= n;
        }
        if (items.isEmpty()) {
            blockTag.remove("Items");
        }
        return left;
    }

    private static void restore(ServerPlayer player,
                                List<ItemStack> invSnapshot,
                                List<ItemStack> enderSnapshot) {
        for (int i = 0; i < invSnapshot.size(); i++) {
            player.getInventory().items.set(i,
                    invSnapshot.get(i));
        }
        var ender = player.getEnderChestInventory();
        for (int i = 0; i < enderSnapshot.size(); i++) {
            ender.setItem(i, enderSnapshot.get(i));
        }
        player.getInventory().setChanged();
        ender.setChanged();
    }

    private static List<ItemStack> copyAll(
            List<ItemStack> stacks) {
        List<ItemStack> copies = new ArrayList<>();
        for (ItemStack stack : stacks) copies.add(stack.copy());
        return copies;
    }

    // ---------- Shulker Box helpers ----------

    /** A carried/stored Shulker Box + its UI label, e.g.
     *  "Red Shulker Box (Inventory slot 12)" or the custom
     *  name "'Loot' (Ender Chest slot 3)". */
    private record Box(ItemStack stack, String label) {}

    /** All boxes in consumption order: inventory slots
     *  1-36 first, then Ender Chest slots 1-27. */
    private static List<Box> boxes(ServerPlayer player) {
        List<Box> boxes = new ArrayList<>();
        List<ItemStack> inv = player.getInventory().items;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.get(i);
            if (isShulkerBox(stack)) {
                String where = i < 9
                        ? "hotbar slot " + (i + 1)
                        : "Inventory slot " + (i + 1);
                boxes.add(new Box(stack,
                        boxName(stack) + " (" + where + ")"));
            }
        }
        var ender = player.getEnderChestInventory();
        for (int i = 0; i < ender.getContainerSize(); i++) {
            ItemStack stack = ender.getItem(i);
            if (isShulkerBox(stack)) {
                boxes.add(new Box(stack, boxName(stack)
                        + " (Ender Chest slot " + (i + 1)
                        + ")"));
            }
        }
        return boxes;
    }

    private static String boxName(ItemStack stack) {
        String name = stack.getHoverName().getString();
        return stack.hasCustomHoverName()
                ? "'" + name + "'" : name;
    }

    public static boolean isShulkerBox(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock()
                        instanceof ShulkerBoxBlock;
    }

    /** Contents of a box stack (empty list if none). */
    private static List<ItemStack> boxContents(ItemStack box) {
        List<ItemStack> contents = new ArrayList<>();
        CompoundTag tag = box.getTag();
        if (tag == null) return contents;
        ListTag items = tag.getCompound("BlockEntityTag")
                .getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack =
                    ItemStack.of(items.getCompound(i));
            if (!stack.isEmpty()) contents.add(stack);
        }
        return contents;
    }

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        ResourceLocation key =
                ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key == null ? "" : key.toString();
    }

    private static Item itemOf(String itemId) {
        return ForgeRegistries.ITEMS.getValue(
                new ResourceLocation(itemId));
    }

    private static String itemName(String itemId) {
        Item item = itemOf(itemId);
        return item == null ? itemId
                : item.getDescription().getString();
    }
}
