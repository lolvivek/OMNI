package com.omni.power.armor;

import com.omni.registry.ModSounds;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.OmniLogic;
import com.omni.network.ModNetwork;
import com.omni.network.WorkshopActionPacket;
import com.omni.network.WorkshopSyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Workshop server logic: build / edit / dismantle / lock /
 * unlock / reload / repair (iron ingots) / take-item, plus
 * the worn-mirror helpers, suit damage split + destruction
 * and armor-stand fly-in. Server-authoritative: the client
 * sends intent (WorkshopActionPacket), everything is
 * re-validated and re-counted here. ARCHEART is required
 * to build/edit/dismantle/reload; locking, unlocking and
 * taking an item only need possession, so a shared suit's
 * wearer can use it (reduced scaling is in
 * SuitPowerMath.sharingFactor).
 *
 * Dev22: no feature system - nothing to install, assign,
 * conflict or combo. Every suit has the same three
 * universal abilities in slots 1-3 (SuitAbility); build
 * cost is the armor set + loaded redstone dust, edit only
 * renames/re-trims. Legacy features/slots in packets and
 * saves are ignored/cleared, never charged or refunded.
 *
 * Item sources (ItemSources): survival costs are paid
 * inventory first, then Ender Chest, then Shulker Boxes,
 * partial amounts combined; creative mode pays nothing.
 * Anti-dupe shape: recount the whole cost across all
 * sources first, snapshot, consume, restore on shortfall.
 *
 * Pure helpers (validate/cost/refund/sanitise/lock/dust)
 * take plain data so TestOmni pins them headless.
 */
public final class SuitWorkshop {
    private SuitWorkshop() {}

    /** Sanity cap on owned built suits (plan: no small cap,
     *  the right column scrolls; this only stops NBT abuse). */
    public static final int MAX_BUILT_SUITS = 64;
    private static final java.util.Map<java.util.UUID, Long>
            LAST_BUILD = new java.util.HashMap<>();
    /** Armor-stand fly-in search radius (contract). */
    public static final double STAND_SEARCH_RADIUS = 64.0;
    /** Repair cooldown (dev12 anti-spam): 2 seconds. */
    public static final int REPAIR_COOLDOWN_TICKS = 40;

    // ---------- worn mirror ----------

    /** The built suit locked in, or null. */
    public static BuiltSuit lockedSuit(OmniData data) {
        return find(data, data.lockedSuitId);
    }

    public static BuiltSuit find(OmniData data, String suitId) {
        if (data == null || suitId == null || suitId.isEmpty()) {
            return null;
        }
        for (BuiltSuit suit : data.builtSuits) {
            if (suitId.equals(suit.id)) return suit;
        }
        return null;
    }

    /**
     * Mirror the locked built suit into the worn runtime
     * fields (lockedSuit design, suitPower, suitCharge,
     * suitSlots, creator) that flight/cast/passives read.
     * No locked suit = mirror cleared. Call after any lock
     * change or edit of the locked suit.
     */
    public static void applyLocked(OmniData data) {
        BuiltSuit suit = lockedSuit(data);
        if (suit == null) {
            data.lockedSuitId = "";
            data.lockedSuit = "";
            // dev44: keep the power-switch stow latch -
            // clearing the mirror must not re-arm recall
            // of a left-standing suit into Battle.
            data.suitPower = 0f;
            data.suitCharge = 0f;
            data.suitHp = 0f;
            data.suitMaxHp = 0f;
            data.suitCreatorName = "";
            data.suitCreatorUuid = "";
            data.suitSlots = SuitAbility.defaultSlots();
            // No locked suit = no ability cooldowns left
            // to show: the suit HUD
            // reads empty until another suit locks. (The
            // selected slot is NOT reset here - it is also
            // a non-ARCHEART wearer's move selection;
            // destruction resets it in destroySuit.)
            if (data.suitAbilityCooldownEnd != null) {
                data.suitAbilityCooldownEnd.clear();
            }
            return;
        }
        suit.ensureCondition();
        // Legacy installs never survive a lock (dev22).
        suit.features = SuitAbility.emptyFeatures();
        suit.slots = SuitAbility.defaultSlots();
        data.lockedSuit = suit.designId;
        data.suitPower = suit.power;
        data.suitCharge = suit.charge;
        data.suitHp = suit.hp;
        data.suitMaxHp = suit.maxHp;
        data.suitCreatorName = suit.creatorName;
        data.suitCreatorUuid = suit.creatorUuid;
        data.suitSlots = SuitAbility.defaultSlots();
    }

    /**
     * Write the worn runtime fields back into the locked
     * built suit (Power spent, charge gained, slots
     * assigned). Cheap (a few field copies); call before
     * lock changes, destruction, workshop syncs and on the
     * existing 1x/second Power sync points, so the built
     * suit in the Workshop/item NBT is never stale.
     */
    public static void storeWorn(OmniData data) {
        BuiltSuit suit = lockedSuit(data);
        if (suit == null) return;
        suit.power = Math.max(0f, Math.min(SuitDesign.MAX_POWER,
                data.suitPower));
        suit.charge = SuitPowerMath.clampCharge(data.suitCharge);
        // Condition mirror writes back too - but only when
        // the mirror knows a max, so a legacy 0/0 mirror can
        // never wipe a suit's stored HP. A broken entry
        // (stored 0 HP) wins over a stale mirror: writing
        // the mirror back here would resurrect a destroyed
        // suit on every sync/serialize (dev12 DEFECT2).
        if (suit.maxHp > 0f && suit.hp <= 0f) {
            data.suitHp = 0f;
            data.suitMaxHp = suit.maxHp;
        } else if (data.suitMaxHp > 0f) {
            suit.maxHp = data.suitMaxHp;
            suit.hp = Math.max(0f,
                    Math.min(suit.maxHp, data.suitHp));
        } else {
            suit.ensureCondition();
            data.suitHp = suit.hp;
            data.suitMaxHp = suit.maxHp;
        }
        suit.features = SuitAbility.emptyFeatures();
        suit.slots = SuitAbility.defaultSlots();
        data.suitSlots = SuitAbility.defaultSlots();
    }

    /**
     * Lock a built suit in (only ONE locked at a time:
     * locking replaces the previous lock). Pure data move;
     * the caller syncs. @return false if not possessed.
     */
    public static boolean lockSuit(OmniData data, String suitId) {
        BuiltSuit suit = find(data, suitId);
        if (suit == null) return false;
        // A destroyed suit (stored 0 HP) can never lock
        // back in - destruction is permanent, repair
        // refuses it too. Legacy 0/0 migrates at full HP.
        suit.ensureCondition();
        if (suit.hp <= 0f) return false;
        storeWorn(data); // previous suit keeps its spent Power
        data.lockedSuitId = suit.id;
        // Locking is explicit: it un-stows a suit folded
        // away by a Main Power switch (dev12).
        data.suitStowed = false;
        applyLocked(data);
        return true;
    }

    /** Clear the lock (suit stays owned). */
    public static void unlockSuit(OmniData data) {
        storeWorn(data);
        data.lockedSuitId = "";
        // dev44: unlock is not wear - keep any power-
        // switch stow latch so Battle cannot recall a
        // left-standing suit. Explicit lock/enter clears.
        applyLocked(data);
    }

    public static boolean isArcheart(OmniData data) {
        return "archeart".equals(data.powerId);
    }

    // ---------- pure validation / costs ----------

    /** Sanitise a suit name: letters/digits/space/_/-/',
     *  collapsed spaces, max 24 chars, fallback if empty. */
    public static String sanitizeName(String raw, String fallback) {
        StringBuilder out = new StringBuilder();
        if (raw != null) {
            for (char c : raw.trim().toCharArray()) {
                if (Character.isLetterOrDigit(c) || c == ' '
                        || c == '_' || c == '-' || c == '\'') {
                    out.append(c);
                }
            }
        }
        String name = out.toString().replaceAll(" +", " ").trim();
        if (name.length() > 24) name = name.substring(0, 24).trim();
        return name.isEmpty()
                ? (fallback == null ? "Suit" : fallback) : name;
    }

    /** Sanitise a trim id: lowercase word, max 16 chars. */
    public static String sanitizeTrim(String raw) {
        if (raw == null) return "";
        String trim = raw.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9_]", "");
        return trim.length() > 16 ? trim.substring(0, 16) : trim;
    }

    /**
     * Validate a build/edit request. @return plain-words
     * error, or null if valid. Rules (dev22): design
     * exists, dust 1..64 loaded into the innate core.
     * Legacy features/slots payloads are ignored entirely
     * (any shape, including null) - there is nothing to
     * install or assign any more.
     */
    public static String validateBuild(String designId,
                                       String[] features,
                                       String[] slots, int dust) {
        if (SuitDesign.byId(designId) == null) {
            return "Unknown suit design.";
        }
        if (dust < 1 || dust > SuitDesign.MAX_DUST) {
            return "Core dust needs 1-" + SuitDesign.MAX_DUST
                    + " dust loaded.";
        }
        return null;
    }

    /** Full armor set item ids for a design material. */
    public static String[] armorSetItemIds(
            SuitDesign.Material material) {
        String prefix = switch (material) {
            case LEATHER -> "leather";
            case CHAINMAIL -> "chainmail";
            case IRON -> "iron";
            case GOLD -> "golden";
            case DIAMOND -> "diamond";
            case NETHERITE -> "netherite";
        };
        return new String[]{
                "minecraft:" + prefix + "_helmet",
                "minecraft:" + prefix + "_chestplate",
                "minecraft:" + prefix + "_leggings",
                "minecraft:" + prefix + "_boots"};
    }

    /**
     * Build cost as itemId -> count: full armor set of the
     * design material + the loaded redstone dust (dev22:
     * no feature items exist). The legacy features payload
     * is ignored. Cheap by design: tier is the gate.
     */
    public static Map<String, Integer> buildCost(
            SuitDesign design, String[] features, int dust) {
        Map<String, Integer> cost = new LinkedHashMap<>();
        for (String itemId : armorSetItemIds(design.material)) {
            cost.merge(itemId, 1, Integer::sum);
        }
        cost.merge("minecraft:redstone",
                Math.max(0, Math.min(SuitDesign.MAX_DUST, dust)),
                Integer::sum);
        return cost;
    }

    /**
     * Edit diff: dev22 edits only rename/re-trim, so no
     * items are owed or refunded whatever legacy feature
     * arrays are passed. @return {cost, refund}, both empty.
     */
    public static Map<String, Integer>[] editDiff(
            String[] oldFeatures, String[] newFeatures) {
        @SuppressWarnings("unchecked")
        Map<String, Integer>[] result = new Map[]{
                new LinkedHashMap<>(), new LinkedHashMap<>()};
        return result;
    }

    /**
     * Dismantle refund: armor set back (damaged, applied by
     * the server give step) + loaded dust back as redstone.
     * Thunder charge dissipates - it was never an item.
     */
    public static Map<String, Integer> dismantleRefund(
            BuiltSuit suit) {
        Map<String, Integer> refund = new LinkedHashMap<>();
        SuitDesign design = suit.design();
        if (design != null) {
            for (String itemId : armorSetItemIds(design.material)) {
                refund.merge(itemId, 1, Integer::sum);
            }
        }
        if (suit.dustCount() > 0) {
            refund.merge("minecraft:redstone", suit.dustCount(),
                    Integer::sum);
        }
        return refund;
    }

    /**
     * Reload maths: how much of {@code addDust} actually
     * fits under the 64-dust cap. @return {acceptedDust,
     * newPower}. A partly-spent top dust still counts, so
     * 6350 Power accepts 1 more dust (to exactly 6400).
     */
    public static float[] reloadCalc(float power, int addDust) {
        float clamped = Math.max(0f,
                Math.min(SuitDesign.MAX_POWER, power));
        int room = (int) Math.ceil(
                (SuitDesign.MAX_POWER - clamped)
                        / SuitDesign.POWER_PER_DUST);
        int accepted = Math.max(0, Math.min(addDust, room));
        float newPower = Math.min(SuitDesign.MAX_POWER,
                clamped + accepted * SuitDesign.POWER_PER_DUST);
        return new float[]{accepted, newPower};
    }

    // ---------- condition / repair maths (dev12, pure) ----------

    /**
     * Damage split: the suit absorbs 70% of incoming
     * damage into its HP and the player takes 30%
     * (armor/PvP scaling already applied upstream in
     * LivingDamageEvent). Fall/fire/void split 50/50.
     */
    public static float suitShareFraction(boolean halfShare) {
        return halfShare ? 0.50f : 0.70f;
    }

    /** {suitDamage, playerDamage} for one hit. */
    public static float[] damageSplit(float amount,
                                      boolean halfShare) {
        float safe = Math.max(0f, amount);
        float suit = safe * suitShareFraction(halfShare);
        return new float[]{suit, safe - suit};
    }

    /**
     * Repair maths: 1 iron ingot = 15% of max HP, partial
     * repair with the ingots available, capped at full.
     * @param budget ingots the client offered (<=0 = no cap
     *               beyond needed/available)
     * @return {ingotsUsed, newHp, ingotsNeededForFull}
     */
    public static float[] repairCalc(float hp, float maxHp,
                                     int available, int budget) {
        int needed = SuitDesign.repairIngotsNeeded(hp, maxHp);
        int cap = budget > 0 ? Math.min(needed, budget) : needed;
        int used = Math.max(0, Math.min(cap, available));
        float newHp = Math.min(maxHp, Math.max(0f, hp)
                + used * SuitDesign.repairPerIngot(maxHp));
        return new float[]{used, newHp, needed};
    }

    /** Low condition (<15%): flight speed -20%. */
    public static float flightSpeedMul(float conditionFraction) {
        return conditionFraction < 0.15f ? 0.80f : 1.0f;
    }

    /** ARCHEART Core Link passive (dev44): idle/flight
     *  drain -15% for the armor power itself (shared
     *  wearers pay full). Pure. */
    public static float coreLinkDrainMul(String powerId) {
        return "archeart".equals(powerId) ? 0.85f : 1.0f;
    }

    /** Low condition (<15%): Power drain +25%. */
    public static float powerDrainMul(float conditionFraction) {
        return conditionFraction < 0.15f ? 1.25f : 1.0f;
    }

    /** Critical condition (<5%): ability Power cost +50%. */
    public static float abilityCostMul(float conditionFraction) {
        return conditionFraction < 0.05f ? 1.50f : 1.0f;
    }

    /** Warning band for beeps/alarms: 0 none, 1 <30%,
     *  2 <15%, 3 <5% critical. */
    public static int conditionBand(float conditionFraction) {
        if (conditionFraction < 0.05f) return 3;
        if (conditionFraction < 0.15f) return 2;
        if (conditionFraction < 0.30f) return 1;
        return 0;
    }

    /** Lethal-hit outcome for a worn suit. */
    public enum Destruction { NONE, DESTROY }

    /** Dev22: no totem feature - a broken suit destroys. */
    public static Destruction destructionOutcome(BuiltSuit suit) {
        return suit == null ? Destruction.NONE
                : Destruction.DESTROY;
    }

    /** Broken = condition HP at 0 with a real max. A
     *  legacy 0/0 entry migrates to full HP in
     *  ensureCondition, so it is never broken. */
    public static boolean isBroken(BuiltSuit suit) {
        if (suit == null) return false;
        suit.ensureCondition();
        return suit.maxHp > 0f && suit.hp <= 0f;
    }

    /**
     * A locked suit is on the body, WHATEVER its condition.
     * This is the destruction gate, and it must NOT require
     * hp > 0: destruction is triggered BY hp reaching 0, so
     * gating it on canUseSuitAbilities (live suit, hp > 0)
     * refused exactly then - the 0% suit stayed locked and
     * listed, the client kept rendering it worn at the last
     * synced condition, and only pressing B dropped it
     * (dev12 DEFECT2 root cause).
     */
    public static boolean hasWornLockedSuit(OmniData data) {
        return data != null && data.battleMode
                && !data.suitStowed && lockedSuit(data) != null;
    }

    /** Locked suit at 0% condition, by entry HP or by the
     *  worn mirror (either hitting 0 means broken; the
     *  other is a stale copy). */
    public static boolean lockedSuitBroken(OmniData data) {
        BuiltSuit suit = lockedSuit(data);
        return suit != null && (isBroken(suit)
                || (data.suitMaxHp > 0f && data.suitHp <= 0f
                        && suit.maxHp > 0f));
    }

    /** Remove broken UNLOCKED entries (0% corpses must
     *  never list in the Workshop). The locked entry is
     *  kept for destroyBrokenSuit, which runs the full
     *  destruction rule. @return entries removed. */
    public static int purgeBrokenUnlocked(OmniData data) {
        int before = data.builtSuits.size();
        data.builtSuits.removeIf(suit ->
                !suit.id.equals(data.lockedSuitId)
                        && isBroken(suit));
        return before - data.builtSuits.size();
    }

    /** HP the destruction rule leaves the player at:
     *  half of Normal-mode max HP (10 of the base 20). */
    public static float destructionHealth(OmniData data) {
        return data.maxHealth(false) * 0.5f;
    }

    // ---------- sync ----------

    /** WorkshopSyncPacket payload: builtSuits NBT list +
     *  the saved builder draft (dev12, "draft" compound,
     *  empty = none) so reopening the Workshop restores
     *  blueprint/name/trim/dust. */
    public static CompoundTag suitsTag(OmniData data) {
        // 0% unlocked corpses never list (DEFECT2); the
        // locked broken suit is destroyBrokenSuit's job
        // (full rule + syncs), run every player tick.
        purgeBrokenUnlocked(data);
        storeWorn(data);
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (BuiltSuit suit : data.builtSuits) {
            list.add(suit.toTag());
        }
        tag.put("builtSuits", list);
        // A draft editing a suit that is gone (dismantled
        // / taken / destroyed) reopens as a new-suit
        // builder, never as a phantom edit.
        if (data.workshopDraft != null
                && !data.workshopDraft.editSuitId.isEmpty()
                && find(data, data.workshopDraft.editSuitId)
                        == null) {
            data.workshopDraft =
                    data.workshopDraft.withEditSuitId("");
        }
        tag.put("draft", data.workshopDraft == null
                ? new CompoundTag()
                : data.workshopDraft.toTag());
        return tag;
    }

    /** Send the owner's built suits + lock to their client.
     *  Login, every workshop mutation, destruction, and on
     *  Workshop open (REFRESH). The tag also carries the
     *  dev12 item-source breakdown (Ender Chest / Shulker
     *  counts + box labels for cost items; the client adds
     *  its live inventory count) and the creative flag, so
     *  UI owned counts match what the server will accept.
     *  The saved builder draft rides along (suitsTag). */
    public static void sendSync(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            CompoundTag tag = suitsTag(data);
            tag.put("itemSources", ItemSources.syncTag(player));
            tag.putBoolean("creative", player.isCreative());
            ModNetwork.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new WorkshopSyncPacket(tag,
                            data.lockedSuitId));
        });
    }

    /** Full refresh after a suit mutation: self data,
     *  other players' suit view, workshop list. */
    public static void syncAll(ServerPlayer player) {
        OmniLogic.sync(player);
        SuitLogic.syncSuit(player);
        sendSync(player);
    }

    private static void message(ServerPlayer player, String text,
                                ChatFormatting colour) {
        player.displayClientMessage(Component.literal(text)
                .withStyle(colour), true);
    }

    // ---------- inventory (server, anti-dupe) ----------

    private static Item itemOf(String itemId) {
        return ForgeRegistries.ITEMS.getValue(
                new ResourceLocation(itemId));
    }

    /**
     * Pay a whole cost map from the item sources (dev12):
     * inventory -> Ender Chest -> Shulker Boxes, partial
     * amounts combined, creative pays nothing. Recount +
     * snapshot/rollback live in ItemSources.consume.
     * @return plain-words missing-items error, or null.
     */
    private static String consumeCost(ServerPlayer player,
                                      Map<String, Integer> cost) {
        return ItemSources.consume(player, cost);
    }

    /** Give items, dropping overflow at the player's feet.
     *  Armor pieces from a dismantle come back damaged. */
    private static void giveItems(ServerPlayer player,
                                  Map<String, Integer> items,
                                  boolean damageArmor) {
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            Item item = itemOf(e.getKey());
            if (item == null) continue;
            int left = e.getValue();
            while (left > 0) {
                int give = Math.min(left, item.getMaxStackSize());
                ItemStack stack = new ItemStack(item, give);
                boolean armorPiece = e.getKey().contains("_helmet")
                        || e.getKey().contains("_chestplate")
                        || e.getKey().contains("_leggings")
                        || e.getKey().contains("_boots");
                if (damageArmor && armorPiece
                        && stack.isDamageableItem()) {
                    // Base armor returns worn: 40% durability
                    // used (plan: dismantle returns it damaged).
                    stack.setDamageValue(
                            stack.getMaxDamage() * 2 / 5);
                }
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
                left -= give;
            }
        }
        player.getInventory().setChanged();
    }

    // ---------- packet actions ----------

    /** WorkshopActionPacket entry: validate + dispatch.
     *  Every failure messages plainly and re-syncs the
     *  Workshop so the client never shows a phantom suit. */
    public static void handle(ServerPlayer player,
                              WorkshopActionPacket packet) {
        if (!player.isAlive() || player.isSpectator()) return;
        OmniCapability.get(player).ifPresent(data -> {
            // Draft saves bypass the mutation rate limit
            // and never reply: they move no items, the
            // fields are bounded, and a save sent while
            // closing the menu must not be dropped just
            // because a click landed a tick earlier.
            if (packet.action
                    == WorkshopActionPacket.SAVE_DRAFT) {
                saveDraft(data, packet);
                return;
            }
            long now = player.level().getGameTime();
            if (now - data.lastWorkshopTick < 2) return;
            // dev58 ECC hunt: BUILD double-charge after
            // client pending timeout/reopen. 20t server floor.
            if (packet.action == WorkshopActionPacket.BUILD
                    && now - LAST_BUILD.getOrDefault(
                            player.getUUID(), -9999L) < 20) return;
            if (packet.action == WorkshopActionPacket.BUILD)
                LAST_BUILD.put(player.getUUID(), now);
            data.lastWorkshopTick = now;
            String error = switch (packet.action) {
                case WorkshopActionPacket.BUILD ->
                        build(player, data, packet);
                case WorkshopActionPacket.EDIT ->
                        edit(player, data, packet);
                case WorkshopActionPacket.DISMANTLE ->
                        dismantle(player, data, packet);
                case WorkshopActionPacket.LOCK ->
                        lock(player, data, packet);
                case WorkshopActionPacket.UNLOCK ->
                        unlock(player, data, packet);
                case WorkshopActionPacket.RELOAD ->
                        reload(player, data, packet);
                case WorkshopActionPacket.REPAIR ->
                        repair(player, data, packet);
                case WorkshopActionPacket.TAKE_ITEM ->
                        takeItem(player, data, packet);
                case WorkshopActionPacket.ASSIGN_SLOT ->
                        assignSlot(player, data, packet);
                case WorkshopActionPacket.REFRESH -> {
                    // Workshop opened: re-sync suits + item
                    // source counts (Ender/Shulker may have
                    // changed since the last mutation sync).
                    sendSync(player);
                    yield null;
                }
                default -> "Unknown workshop action.";
            };
            if (error != null) {
                player.playNotifySound(
                        ModSounds.SUIT_UI_ERROR.get(),
                        SoundSource.PLAYERS, 0.45f, 1.0f);
                message(player, error, ChatFormatting.RED);
                sendSync(player); // resync UI to server truth
            }
        });
    }

    private static String requireArcheart(OmniData data,
                                          String verb) {
        return isArcheart(data) ? null
                : "Only ARCHEART can " + verb
                        + " suits in the Workshop.";
    }

    /**
     * Store the builder draft (SAVE_DRAFT). The
     * WorkshopDraft constructor sanitises everything
     * (legacy features cleared, universal slots, dust
     * 1-64, name/trim); an edit
     * target the player does not own is cleared, not
     * rejected, so the placement itself still saves.
     * No items move and nothing is echoed back - the
     * client already shows this exact draft, and an echo
     * could overwrite newer typing. The draft rides the
     * next WorkshopSyncPacket (login / REFRESH on open /
     * any mutation) and capability NBT across logout
     * and server restart.
     */
    private static void saveDraft(OmniData data,
                                  WorkshopActionPacket packet) {
        if (!isArcheart(data)) return; // builder is theirs
        String editSuitId = packet.suitId != null
                && find(data, packet.suitId) != null
                ? packet.suitId : "";
        data.workshopDraft = new WorkshopDraft(
                packet.designId, packet.name, packet.trim,
                packet.features, packet.slots, packet.dust,
                editSuitId);
    }

    /** After a successful BUILD/EDIT the draft is done:
     *  items cleared, name cleared, blueprint/trim/dust
     *  kept for the next suit. Server-side so reopening
     *  never restores a consumed draft even if the
     *  client closed mid-build. */
    private static void clearDraftAfterBuild(
            OmniData data, WorkshopActionPacket packet) {
        data.workshopDraft = new WorkshopDraft(
                packet.designId, "", packet.trim,
                SuitAbility.emptyFeatures(),
                SuitAbility.defaultSlots(), packet.dust, "");
    }

    private static String build(ServerPlayer player, OmniData data,
                                WorkshopActionPacket packet) {
        String error = requireArcheart(data, "build");
        if (error != null) return error;
        if (data.builtSuits.size() >= MAX_BUILT_SUITS) {
            return "Suit storage full (" + MAX_BUILT_SUITS
                    + ") - dismantle one first.";
        }
        error = validateBuild(packet.designId, packet.features,
                packet.slots, packet.dust);
        if (error != null) return error;
        SuitDesign design = SuitDesign.byId(packet.designId);
        error = consumeCost(player,
                buildCost(design, packet.features, packet.dust));
        if (error != null) return error;
        BuiltSuit suit = new BuiltSuit(design.id,
                sanitizeName(packet.name, design.displayName),
                player.getGameProfile().getName(),
                player.getUUID().toString());
        suit.trim = sanitizeTrim(packet.trim);
        suit.features = SuitAbility.emptyFeatures();
        suit.slots = SuitAbility.defaultSlots();
        suit.power = packet.dust * SuitDesign.POWER_PER_DUST;
        suit.charge = 0f;
        suit.maxHp = design.suitMaxHp(); // fresh = full
        suit.hp = suit.maxHp;
        data.builtSuits.add(suit);
        data.workshopUnlocked = true;
        clearDraftAfterBuild(data, packet);
        com.omni.power.AbilityUtil.sound(player,
                ModSounds.SUIT_BUILD.get(), 0.55f, 1.00f);
        message(player, "Built " + suit.displayName() + " ("
                + packet.dust + " dust loaded). Lock it in to wear it.",
                ChatFormatting.GREEN);
        syncAll(player);
        return null;
    }

    private static String edit(ServerPlayer player, OmniData data,
                               WorkshopActionPacket packet) {
        String error = requireArcheart(data, "edit");
        if (error != null) return error;
        BuiltSuit suit = find(data, packet.suitId);
        if (suit == null) return "That suit is not yours.";
        SuitDesign packetDesign = SuitDesign.byId(
                packet.designId);
        if (packetDesign == null
                || !suit.designId.equals(packetDesign.id)) {
            return "Edit cannot change the design - dismantle"
                    + " and build the other blueprint.";
        }
        error = validateBuild(packet.designId, packet.features,
                packet.slots, packet.dust);
        if (error != null) return error;
        storeWorn(data);
        // Dev22 edit = rename/re-trim only: no items move,
        // legacy feature payloads are ignored/cleared.
        suit.features = SuitAbility.emptyFeatures();
        suit.slots = SuitAbility.defaultSlots();
        suit.name = sanitizeName(packet.name, suit.displayName());
        suit.trim = sanitizeTrim(packet.trim);
        // Dust pool untouched by edit: RELOAD adds dust.
        if (suit.id.equals(data.lockedSuitId)) {
            applyLocked(data);
            SuitPassives.refreshAttributes(player, data);
        }
        clearDraftAfterBuild(data, packet);
        com.omni.power.AbilityUtil.sound(player,
                ModSounds.SUIT_REPAIR.get(), 0.45f, 1.15f);
        message(player, "Edited " + suit.displayName() + ".",
                ChatFormatting.GREEN);
        syncAll(player);
        return null;
    }

    private static String dismantle(ServerPlayer player,
                                    OmniData data,
                                    WorkshopActionPacket packet) {
        String error = requireArcheart(data, "dismantle");
        if (error != null) return error;
        BuiltSuit suit = find(data, packet.suitId);
        if (suit == null) return "That suit is not yours.";
        if (suit.id.equals(data.lockedSuitId)) {
            return "Unlock " + suit.displayName()
                    + " before dismantling it.";
        }
        Map<String, Integer> refund = dismantleRefund(suit);
        data.builtSuits.remove(suit);
        giveItems(player, refund, true);
        com.omni.power.AbilityUtil.sound(player,
                ModSounds.SUIT_DISMANTLE.get(), 0.50f, 1.00f);
        message(player, "Dismantled " + suit.displayName()
                + " - dust back, armor back damaged.",
                ChatFormatting.GREEN);
        syncAll(player);
        return null;
    }

    private static String lock(ServerPlayer player, OmniData data,
                               WorkshopActionPacket packet) {
        // Possession is enough (shared wearer may lock).
        BuiltSuit suit = find(data, packet.suitId);
        if (suit == null) return "That suit is not yours.";
        suit.ensureCondition();
        if (suit.hp <= 0f) {
            return suit.displayName()
                    + " is destroyed - lock another suit.";
        }
        if (!suit.isOwner(player.getUUID().toString())) {
            return notOwnerText(suit);
        }
        if (suit.id.equals(data.lockedSuitId) && !data.suitStowed) {
            return suit.displayName() + " is already locked in.";
        }
        // dev58 ECC hunt: switching suits in Battle
        // rotated per-suit slot4/ult cooldowns (4 ults
        // back-to-back). Leave Battle to switch.
        if (data.battleMode
                && !suit.id.equals(data.lockedSuitId)) {
            return "Leave Battle to switch suits.";
        }
        // Already locked but stowed by a power switch:
        // locking again is the explicit un-stow.
        lockSuit(data, suit.id);
        if (data.battleMode) {
            data.faceplateOpen = false;
            data.suitAssemblyStartTick =
                    player.level().getGameTime();
            SuitPassives.refreshAttributes(player, data);
        }
        message(player, suit.displayName()
                + " locked in. Press B to wear it.",
                ChatFormatting.GREEN);
        syncAll(player);
        return null;
    }

    private static String unlock(ServerPlayer player, OmniData data,
                                 WorkshopActionPacket packet) {
        if (data.lockedSuitId.isEmpty()) {
            return "No suit is locked in.";
        }
        if (!packet.suitId.isEmpty()
                && !packet.suitId.equals(data.lockedSuitId)) {
            return "That suit is not the locked one.";
        }
        String name = lockedSuit(data) != null
                ? lockedSuit(data).displayName() : "Suit";
        SuitLogic.stopFlight(player, data, true);
        unlockSuit(data);
        data.suitAssemblyStartTick = -1;
        SuitPassives.refreshAttributes(player, data);
        message(player, name + " unlocked.", ChatFormatting.GREEN);
        syncAll(player);
        return null;
    }

    private static String reload(ServerPlayer player, OmniData data,
                                 WorkshopActionPacket packet) {
        String error = requireArcheart(data, "reload");
        if (error != null) return error;
        BuiltSuit suit = packet.suitId.isEmpty()
                ? lockedSuit(data) : find(data, packet.suitId);
        if (suit == null) return "Pick a suit to reload.";
        if (packet.dust < 1 || packet.dust > SuitDesign.MAX_DUST) {
            return "Reload 1-" + SuitDesign.MAX_DUST + " dust.";
        }
        storeWorn(data);
        float[] calc = reloadCalc(suit.power, packet.dust);
        int accepted = (int) calc[0];
        if (accepted <= 0) {
            return suit.displayName() + " is already full (64 dust).";
        }
        error = consumeCost(player,
                Map.of("minecraft:redstone", accepted));
        if (error != null) return error;
        suit.power = calc[1];
        if (suit.id.equals(data.lockedSuitId)) {
            applyLocked(data);
            SuitPassives.refreshAttributes(player, data);
        }
        com.omni.power.AbilityUtil.sound(player,
                ModSounds.SUIT_POWER_UP.get(), 0.50f, 1.00f);
        message(player, suit.displayName() + " reloaded +"
                + accepted + " dust (" + suit.dustCount()
                + "/64).", ChatFormatting.GREEN);
        syncAll(player);
        return null;
    }

    /**
     * Repair a possessed suit with iron ingots (dev12):
     * 1 ingot = 15% of max HP, ceil cost to full, partial
     * repair with the ingots actually available. Possession
     * is enough - a non-creator (even non-ARCHEART) wearer
     * can repair their own suit; building stays ARCHEART.
     * packet.dust carries the ingot budget the client
     * offered (0 = as many as needed/available). Server
     * recounts + consumeCost snapshot/rollback = no dupe.
     * Destroyed (gone, or stored hp 0) and full suits
     * refuse; 2s cooldown after a successful repair.
     */
    private static String repair(ServerPlayer player, OmniData data,
                                 WorkshopActionPacket packet) {
        BuiltSuit suit = packet.suitId.isEmpty()
                ? lockedSuit(data) : find(data, packet.suitId);
        if (suit == null) {
            return "That suit is not yours (destroyed suits "
                    + "cannot be repaired).";
        }
        storeWorn(data); // worn mirror -> suit before maths
        suit.ensureCondition();
        if (suit.maxHp <= 0f) {
            return suit.displayName() + " has no condition "
                    + "to repair.";
        }
        if (suit.hp <= 0f) {
            return suit.displayName() + " is destroyed - "
                    + "it cannot be repaired.";
        }
        if (suit.hp >= suit.maxHp) {
            return suit.displayName()
                    + " is already at full condition (100%).";
        }
        long now = player.level().getGameTime();
        long wait = REPAIR_COOLDOWN_TICKS
                - (now - data.lastSuitRepairTick);
        if (wait > 0) {
            return "Repair cooling down - wait "
                    + ((wait + 19) / 20) + "s.";
        }
        int budget = Math.max(0, Math.min(64, packet.dust));
        // Iron from every source (inventory / Ender Chest /
        // Shulker Boxes); creative needs none at all.
        int needed = SuitDesign.repairIngotsNeeded(
                suit.hp, suit.maxHp);
        int available = ItemSources.effectiveAvailable(
                player.isCreative(),
                ItemSources.count(player, Items.IRON_INGOT),
                Math.max(needed, budget));
        if (available <= 0) {
            return "Need iron ingots to repair (1 ingot = "
                    + "15% condition, have 0 in inventory, "
                    + "Ender Chest or Shulker Boxes).";
        }
        float[] calc = repairCalc(suit.hp, suit.maxHp,
                available, budget);
        int used = (int) calc[0];
        if (used <= 0) return "Nothing to repair.";
        String error = consumeCost(player,
                Map.of("minecraft:iron_ingot", used));
        if (error != null) return error; // nothing consumed
        int beforePct = suit.conditionPercent();
        suit.hp = calc[1];
        data.lastSuitRepairTick = now;
        if (suit.id.equals(data.lockedSuitId)) {
            applyLocked(data);
            SuitPassives.refreshAttributes(player, data);
        }
        syncStandCopies(player, suit);
        com.omni.power.AbilityUtil.sound(player,
                ModSounds.SUIT_REPAIR.get(), 0.55f, 1.0f);
        message(player, "Repaired " + suit.displayName()
                + " " + beforePct + "% -> "
                + suit.conditionPercent() + "% ("
                + (player.isCreative()
                        ? "Creative Inventory"
                        : used + " iron ingot"
                                + (used == 1 ? "" : "s"))
                + ").",
                ChatFormatting.GREEN);
        syncAll(player);
        return null;
    }

    /**
     * Keep armor-stand display copies of this suit honest
     * after a repair (dev12): rewrite the copy's NBT from
     * the real suit so its tooltip condition never goes
     * stale. Bounded search (same 64-block radius as
     * fly-in), repair is rare, copies never create
     * possession - this only refreshes the snapshot.
     */
    private static void syncStandCopies(ServerPlayer player,
                                        BuiltSuit suit) {
        AABB box = player.getBoundingBox()
                .inflate(STAND_SEARCH_RADIUS);
        for (ArmorStand stand : player.level().getEntitiesOfClass(
                ArmorStand.class, box)) {
            ItemStack chest = stand.getItemBySlot(
                    EquipmentSlot.CHEST);
            if (!(chest.getItem()
                    instanceof com.omni.item.SuitItem)) {
                continue;
            }
            BuiltSuit copy = com.omni.item.SuitItem
                    .readSuit(chest);
            if (copy != null && suit.id.equals(copy.id)) {
                com.omni.item.SuitItem.writeSuit(chest, suit);
            }
        }
    }

    private static String takeItem(ServerPlayer player, OmniData data,
                                   WorkshopActionPacket packet) {
        BuiltSuit suit = find(data, packet.suitId);
        if (suit == null) return "That suit is not yours.";
        if (suit.id.equals(data.lockedSuitId)) {
            return "Unlock " + suit.displayName()
                    + " before taking it as an item.";
        }
        data.builtSuits.remove(suit);
        ItemStack stack = com.omni.item.SuitItem.create(suit, false);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        message(player, suit.displayName()
                + " taken as an item - right-click to possess"
                + " + lock it, or place it on an armor stand.",
                ChatFormatting.GREEN);
        syncAll(player);
        return null;
    }

    /** Legacy ASSIGN_SLOT action: slots 1-3 are fixed
     *  universal abilities since dev22, nothing to assign.
     *  Refused plainly so an old client resyncs to truth. */
    private static String assignSlot(ServerPlayer player,
                                     OmniData data,
                                     WorkshopActionPacket packet) {
        return "Suit slots 1-3 are fixed: Repulsor, "
                + "Back Missiles, Twin Repulsor.";
    }

    // ---------- possession (suit item right-click) ----------

    /**
     * Right-click suit item: possession transfer + lock.
     * OWNER ONLY (dev63, sharing removed). Display
     * copies NEVER create possession (anti-dupe): if the
     * suit is already yours the copy is destroyed, else it
     * is inert. Duplicate id already possessed = refuse,
     * item kept. @return true if the item is consumed.
     */
    public static boolean possessFromItem(ServerPlayer player,
                                          BuiltSuit suit,
                                          boolean displayCopy) {
        boolean[] consumed = {false};
        OmniCapability.get(player).ifPresent(data -> {
            if (suit == null || suit.design() == null) {
                message(player, "This suit item is broken.",
                        ChatFormatting.RED);
                return;
            }
            if (!suit.isOwner(player.getUUID().toString())) {
                message(player, notOwnerText(suit),
                        ChatFormatting.RED);
                return;
            }
            boolean possessed = find(data, suit.id) != null;
            if (displayCopy) {
                if (possessed) {
                    message(player, "Display copy removed - "
                            + suit.displayName()
                            + " is already yours.",
                            ChatFormatting.YELLOW);
                    consumed[0] = true;
                } else {
                    message(player, "Display copy only - it"
                            + " cannot become a second suit.",
                            ChatFormatting.RED);
                }
                return;
            }
            if (possessed) {
                // Already yours: item kept. If it is the
                // locked suit stowed by a power switch,
                // using the item is the explicit un-stow.
                if (suit.id.equals(data.lockedSuitId)
                        && data.suitStowed) {
                    data.suitStowed = false;
                    if (data.battleMode) {
                        data.faceplateOpen = false;
                        data.suitAssemblyStartTick = player
                                .level().getGameTime();
                        SuitPassives.refreshAttributes(
                                player, data);
                    }
                    message(player, suit.displayName()
                            + " locked in. Press B to wear it.",
                            ChatFormatting.GREEN);
                    syncAll(player);
                    return;
                }
                message(player, "You already possess "
                        + suit.displayName() + ".",
                        ChatFormatting.RED);
                return;
            }
            if (data.builtSuits.size() >= MAX_BUILT_SUITS) {
                message(player, "Suit storage full ("
                        + MAX_BUILT_SUITS + ").",
                        ChatFormatting.RED);
                return;
            }
            BuiltSuit owned = suit.copy();
            if (owned.creatorUuid == null
                    || owned.creatorUuid.isEmpty()) {
                owned.creatorUuid = player.getUUID().toString();
                owned.creatorName = player.getGameProfile()
                        .getName();
            }
            data.builtSuits.add(owned);
            lockSuit(data, owned.id);
            if (data.battleMode) {
                data.faceplateOpen = false;
                data.suitAssemblyStartTick =
                        player.level().getGameTime();
                SuitPassives.refreshAttributes(player, data);
            }
            message(player, owned.displayName()
                    + " possessed + locked in"
                    + (owned.creatorName.isEmpty() ? ""
                            : " (built by " + owned.creatorName
                                    + ")")
                    + ". Press B to wear it.",
                    ChatFormatting.GREEN);
            syncAll(player);
            consumed[0] = true;
        });
        return consumed[0];
    }

    // ---------- armor stand display + fly-in ----------

    /** What a right-click on an armor stand may do. Pure
     *  decision (TestOmni-pinned) so the anti-dupe rule is
     *  one place: a stand already carrying a suit (real
     *  left suit OR display copy) is NEVER handed to
     *  vanilla interact - vanilla empty-hand click takes
     *  the chest item off and held-item click swaps with
     *  it, which bypassed sneak+empty-hand enter, left an
     *  empty stand behind, and could put a second copy of
     *  an already-possessed suit into a hand (dev21 root
     *  cause of "re-enter does nothing / suit just comes
     *  off"). Only sneak + EMPTY main hand acts on a suit
     *  stand; every other click is BLOCKed with a hint. */
    public enum StandAction {
        ENTER, TAKE_COPY, PLACE, BLOCK, IGNORE, LOAD_DUST
    }

    public static StandAction standAction(boolean chestIsSuit,
                                          boolean chestDisplayCopy,
                                          boolean heldEmpty,
                                          boolean heldIsSuit,
                                          boolean heldRedstone,
                                          boolean sneaking) {
        if (chestIsSuit) {
            // Dev29: right-click redstone dust stores Power
            // in the standing suit. Sneak + EMPTY hand still
            // enters / takes the copy exactly as before.
            if (heldRedstone) return StandAction.LOAD_DUST;
            if (sneaking && heldEmpty) {
                return chestDisplayCopy
                        ? StandAction.TAKE_COPY
                        : StandAction.ENTER;
            }
            return StandAction.BLOCK;
        }
        return heldIsSuit ? StandAction.PLACE
                : StandAction.IGNORE;
    }

    /** Dev63 owner-only: refusal text for a non-owner. */
    static String notOwnerText(BuiltSuit suit) {
        return suit.displayName() + " belongs to "
                + (suit.creatorName == null
                        || suit.creatorName.isEmpty()
                        ? "its owner" : suit.creatorName)
                + ". Only the owner can use it.";
    }

    /** Why entering a left suit is refused (NONE = enter).
     *  Pure: every refusal leaves the stand + suit exactly
     *  as they were - possession only moves on NONE. */
    public enum EnterRefusal {
        NONE, BROKEN, DESTROYED, SPECTATOR, PASSENGER,
        ALREADY_POSSESSED, ALREADY_WEARING, STORAGE_FULL,
        WEAKNESS
    }

    public static EnterRefusal enterRefusal(
            boolean broken, float hp, boolean spectator,
            boolean passenger, boolean alreadyPossessed,
            boolean alreadyWearing, int ownedCount,
            boolean weaknessLocked) {
        if (spectator) return EnterRefusal.SPECTATOR;
        if (broken) return EnterRefusal.BROKEN;
        if (hp <= 0f) return EnterRefusal.DESTROYED;
        if (passenger) return EnterRefusal.PASSENGER;
        if (alreadyPossessed) {
            return EnterRefusal.ALREADY_POSSESSED;
        }
        if (alreadyWearing) {
            return EnterRefusal.ALREADY_WEARING;
        }
        if (ownedCount >= MAX_BUILT_SUITS) {
            return EnterRefusal.STORAGE_FULL;
        }
        if (weaknessLocked) return EnterRefusal.WEAKNESS;
        return EnterRefusal.NONE;
    }

    /**
     * Right-click an armor stand with a suit item, or
     * sneak + empty hand on a suit stand. Two stand kinds:
     * a DISPLAY COPY (placed from a suit item: possess +
     * lock, real suit stays in the owner's list, Battle
     * fly-in consumes the copy; sneak + empty hand takes
     * the copy off) and a LEFT SUIT (dev15 wheel Leave
     * Suit: the stand carries the REAL suit, possession
     * moved to the stand; sneak + empty hand ENTERS it -
     * owner only, see enterStandSuit). Any other click on
     * a suit stand is blocked (standAction) so vanilla
     * equip/swap can never steal or duplicate the suit.
     * @return true if handled (vanilla must not run).
     */
    public static boolean handleStandInteract(ServerPlayer player,
                                              ArmorStand stand,
                                              ItemStack held) {
        ItemStack chest = stand.getItemBySlot(EquipmentSlot.CHEST);
        boolean chestIsSuit = chest.getItem()
                instanceof com.omni.item.SuitItem;
        boolean chestCopy = chestIsSuit
                && com.omni.item.SuitItem.isDisplayCopy(chest);
        StandAction action = standAction(chestIsSuit, chestCopy,
                held.isEmpty(),
                held.getItem()
                        instanceof com.omni.item.SuitItem,
                held.is(Items.REDSTONE),
                player.isShiftKeyDown());
        switch (action) {
            case LOAD_DUST -> {
                return loadDustStand(player, stand, chest, held);
            }
            case ENTER -> {
                return enterStandSuit(player, stand, chest);
            }
            case TAKE_COPY -> {
                if (player.isSpectator()) return true;
                BuiltSuit copySuit = com.omni.item.SuitItem
                        .readSuit(chest);
                if (copySuit != null && !copySuit.isOwner(
                        player.getUUID().toString())) {
                    message(player, notOwnerText(copySuit),
                            ChatFormatting.RED);
                    return true;
                }
                // Take the display copy off by hand.
                stand.setItemSlot(EquipmentSlot.CHEST,
                        ItemStack.EMPTY);
                if (!player.getInventory().add(chest)) {
                    player.drop(chest, false);
                }
                return true;
            }
            case BLOCK -> {
                if (!player.isSpectator()) {
                    message(player, chestCopy
                            ? "Display suit \u00b7 sneak + empty"
                                    + " hand to take the copy"
                            : "Sneak + empty hand to enter"
                                    + " · redstone dust = load Power",
                            ChatFormatting.YELLOW);
                }
                return true;
            }
            case IGNORE -> {
                return false;
            }
            case PLACE -> {
                // fall through to placement below
            }
        }
        BuiltSuit suit = com.omni.item.SuitItem.readSuit(held);
        boolean displayCopy =
                com.omni.item.SuitItem.isDisplayCopy(held);
        if (suit == null || suit.design() == null) {
            message(player, "This suit item is broken.",
                    ChatFormatting.RED);
            return true;
        }
        if (!suit.isOwner(player.getUUID().toString())) {
            message(player, notOwnerText(suit),
                    ChatFormatting.RED);
            return true;
        }
        if (!chest.isEmpty()) {
            message(player, "Armor stand chest is occupied.",
                    ChatFormatting.RED);
            return true;
        }
        boolean[] placed = {false};
        OmniCapability.get(player).ifPresent(data -> {
            if (!displayCopy) {
                // Real item: possess + lock, stand gets copy.
                if (find(data, suit.id) == null) {
                    if (data.builtSuits.size()
                            >= MAX_BUILT_SUITS) {
                        message(player, "Suit storage full.",
                                ChatFormatting.RED);
                        return;
                    }
                    data.builtSuits.add(suit.copy());
                }
                lockSuit(data, suit.id);
                // Display copy snapshots the OWNED suit, so
                // its condition matches the real suit even
                // if the item snapshot was stale.
                BuiltSuit owned = lockedSuit(data);
                stand.setItemSlot(EquipmentSlot.CHEST,
                        com.omni.item.SuitItem.create(
                                owned != null ? owned : suit,
                                true));
                held.shrink(1);
                message(player, suit.displayName()
                        + " on display + locked in. Press B and"
                        + " it flies to you.",
                        ChatFormatting.GREEN);
                syncAll(player);
                placed[0] = true;
            } else {
                // Display copy back on a stand: display only,
                // possession/lock unchanged.
                stand.setItemSlot(EquipmentSlot.CHEST,
                        held.copy());
                held.shrink(1);
                placed[0] = true;
            }
        });
        return placed[0];
    }

    /** Dust that fits in a standing suit right now. */
    public static int dustLoadAmount(int heldCount, float power) {
        int room = (int) Math.floor(
                (SuitDesign.MAX_POWER - Math.max(0f, power))
                        / SuitDesign.POWER_PER_DUST);
        return Math.max(0, Math.min(heldCount, room));
    }

    /** Dev29: right-click a standing suit with redstone
     *  dust = store dust Power in that suit (1 dust = 250
     *  Power, cap 64 dust). Consumes only what fits;
     *  creative loads without consuming. A display copy
     *  loads its owner's real suit; a stranger's display
     *  copy refuses so dust is never lost into a snapshot.
     *  Sneak + empty hand enter is untouched. */
    private static boolean loadDustStand(ServerPlayer player,
                                         ArmorStand stand,
                                         ItemStack chest,
                                         ItemStack held) {
        BuiltSuit suit = com.omni.item.SuitItem.readSuit(chest);
        if (suit == null || suit.design() == null) {
            message(player, "This suit is broken.",
                    ChatFormatting.RED);
            return true;
        }
        boolean displayCopy =
                com.omni.item.SuitItem.isDisplayCopy(chest);
        if (!suit.isOwner(player.getUUID().toString())) {
            message(player, notOwnerText(suit),
                    ChatFormatting.RED);
            return true;
        }
        int[] loaded = {0};
        OmniCapability.get(player).ifPresent(data -> {
            BuiltSuit owned = displayCopy
                    ? find(data, suit.id) : null;
            if (displayCopy && owned == null) {
                message(player, "Display suit · load the real"
                        + " standing suit with redstone dust",
                        ChatFormatting.YELLOW);
                return;
            }
            float basePower = owned != null
                    ? owned.power : suit.power;
            int amount = dustLoadAmount(held.getCount(),
                    basePower);
            if (amount <= 0) {
                message(player, "Suit Power full · "
                        + SuitDesign.dustCount(basePower)
                        + "/64 dust", ChatFormatting.YELLOW);
                return;
            }
            float add = amount * SuitDesign.POWER_PER_DUST;
            if (owned != null) {
                owned.power = Math.min(SuitDesign.MAX_POWER,
                        owned.power + add);
                suit.power = owned.power;
                if (owned.id.equals(data.lockedSuitId)) {
                    data.suitPower = Math.min(
                            SuitDesign.MAX_POWER,
                            data.suitPower + add);
                    storeWorn(data);
                }
            } else {
                suit.power = Math.min(SuitDesign.MAX_POWER,
                        suit.power + add);
            }
            com.omni.item.SuitItem.writeSuit(chest, suit);
            if (!player.isCreative()) held.shrink(amount);
            loaded[0] = amount;
            message(player, "Stored " + amount
                    + " redstone dust · Suit Power "
                    + suit.dustCount() + "/64 dust",
                    ChatFormatting.GREEN);
            com.omni.power.AbilityUtil.sound(player,
                    ModSounds.SUIT_SERVO.get(), 0.55f, 1.15f);
            if (owned != null) syncAll(player);
        });
        return true;
    }

    // ---------- Dev29 left-suit recall (Battle = call suit) ----------

    /** Recall search radius: far, but loaded chunks only. */
    public static final double RECALL_SEARCH_RADIUS = 256.0;

    public static boolean recallHasEnergy(float power,
                                          float charge) {
        return power + charge > 0f;
    }

    /** Recall flight speed blocks/tick by distance. */
    public static double recallSpeed(double distance) {
        return Math.max(0.35, Math.min(1.35,
                distance * 0.08));
    }

    private static ArmorStand findLeftSuitStand(
            ServerPlayer player, OmniData data) {
        ArmorStand nearest = null;
        double best = Double.MAX_VALUE;
        AABB box = player.getBoundingBox()
                .inflate(RECALL_SEARCH_RADIUS);
        for (ArmorStand stand : player.level()
                .getEntitiesOfClass(ArmorStand.class, box)) {
            ItemStack chest = stand.getItemBySlot(
                    EquipmentSlot.CHEST);
            if (!(chest.getItem()
                    instanceof com.omni.item.SuitItem)
                    || com.omni.item.SuitItem
                            .isDisplayCopy(chest)) {
                continue;
            }
            BuiltSuit suit =
                    com.omni.item.SuitItem.readSuit(chest);
            if (suit == null || suit.design() == null) continue;
            suit.ensureCondition();
            if (suit.hp <= 0f) continue;
            // Dev63 owner-only recall: creator must match
            // (legacy empty creator = claimable own suit).
            boolean mine = suit.isOwner(
                    player.getUUID().toString())
                    && (suit.id.equals(data.leftSuitId)
                    || stand.getUUID().toString()
                            .equals(data.leftSuitStandUuid)
                    || player.getUUID().toString()
                            .equals(suit.creatorUuid));
            if (!mine) continue;
            double dist = stand.distanceToSqr(player);
            if (dist < best) {
                best = dist;
                nearest = stand;
            }
        }
        return nearest;
    }

    /**
     * Battle press with a suit left standing far away:
     * the suit flies to the player and attaches on arrival
     * (tickRecall), but only if it has energy. No energy =
     * "No Power" and Battle cancels (stays Normal).
     * @return true when Battle must cancel / recall handled.
     */
    public static boolean tryRecallLeftSuit(ServerPlayer player,
                                            OmniData data) {
        if (data.battleMode || data.suitStowed
                || data.hasLiveLockedSuit()) {
            return false;
        }
        if (!data.recallStandUuid.isEmpty()) {
            cancelRecall(player, data, true);
            return true;
        }
        ArmorStand stand = findLeftSuitStand(player, data);
        if (stand == null) return false;
        BuiltSuit suit = com.omni.item.SuitItem.readSuit(
                stand.getItemBySlot(EquipmentSlot.CHEST));
        if (suit == null) return false;
        if (!recallHasEnergy(suit.power, suit.charge)) {
            message(player, "No Power", ChatFormatting.RED);
            return true;
        }
        if (data.builtSuits.size() >= MAX_BUILT_SUITS) {
            message(player, "Suit storage full.",
                    ChatFormatting.RED);
            return true;
        }
        data.leftSuitId = suit.id;
        data.leftSuitStandUuid = stand.getUUID().toString();
        data.recallStandUuid = stand.getUUID().toString();
        data.recallSuitId = suit.id;
        data.recallStartTick = player.level().getGameTime();
        stand.setNoGravity(true);
        message(player, suit.displayName() + " incoming",
                ChatFormatting.AQUA);
        com.omni.power.AbilityUtil.sound(player,
                ModSounds.SUIT_SERVO.get(), 0.7f, 0.9f);
        return true;
    }

    /** Power switch: cancel any recall flight silently,
     *  stand keeps gravity + left-suit identity (dev44). */
    public static void cancelRecallForPowerSwitch(
            ServerPlayer player, OmniData data) {
        if (!data.recallStandUuid.isEmpty()) {
            cancelRecall(player, data, false);
        }
    }

    private static void cancelRecall(ServerPlayer player,
                                     OmniData data,
                                     boolean tell) {
        ArmorStand stand = recallStand(player, data);
        if (stand != null) stand.setNoGravity(false);
        data.recallStandUuid = "";
        data.recallSuitId = "";
        data.recallStartTick = -1;
        if (tell) {
            message(player, "Suit recall cancelled",
                    ChatFormatting.YELLOW);
        }
    }

    private static ArmorStand recallStand(ServerPlayer player,
                                          OmniData data) {
        if (data.recallStandUuid.isEmpty()) return null;
        AABB box = player.getBoundingBox()
                .inflate(RECALL_SEARCH_RADIUS + 64.0);
        for (ArmorStand stand : player.level()
                .getEntitiesOfClass(ArmorStand.class, box)) {
            if (stand.getUUID().toString()
                    .equals(data.recallStandUuid)) {
                return stand;
            }
        }
        return null;
    }

    /** Recall flight tick: standing suit flies to the
     *  player (arc + jet sparks), attaches on arrival via
     *  the same possession path as sneak-enter. */
    public static void tickRecall(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (data.recallStandUuid.isEmpty()) return;
            if (!player.isAlive() || player.isSpectator()
                    || data.suitStowed
                    || data.hasLiveLockedSuit()) {
                cancelRecall(player, data, false);
                return;
            }
            ArmorStand stand = recallStand(player, data);
            if (stand == null) {
                cancelRecall(player, data, false);
                return;
            }
            ItemStack chest = stand.getItemBySlot(
                    EquipmentSlot.CHEST);
            BuiltSuit suit =
                    com.omni.item.SuitItem.readSuit(chest);
            if (suit == null
                    || !suit.id.equals(data.recallSuitId)
                    || !recallHasEnergy(suit.power,
                            suit.charge)) {
                if (suit != null && !recallHasEnergy(
                        suit.power, suit.charge)) {
                    message(player, "No Power",
                            ChatFormatting.RED);
                }
                cancelRecall(player, data, false);
                return;
            }
            double dx = player.getX() - stand.getX();
            double dy = player.getY() - stand.getY();
            double dz = player.getZ() - stand.getZ();
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist <= 1.25) {
                data.recallStandUuid = "";
                data.recallSuitId = "";
                data.recallStartTick = -1;
                data.leftSuitId = "";
                data.leftSuitStandUuid = "";
                enterStandSuit(player, stand, chest);
                return;
            }
            double speed = recallSpeed(dist);
            double step = Math.min(speed, dist);
            double lift = dist > 4.0
                    ? Math.min(0.16, dist * 0.004) : 0.0;
            double nx = stand.getX() + dx / dist * step;
            double ny = stand.getY() + dy / dist * step + lift;
            double nz = stand.getZ() + dz / dist * step;
            // Cap cruise height so a far suit swoops, not
            // rockets into the sky.
            ny = Math.min(ny, Math.max(player.getY(),
                    stand.getY()) + 6.0);
            stand.setPos(nx, ny, nz);
            stand.setDeltaMovement(dx / dist * step,
                    dy / dist * step, dz / dist * step);
            float yaw = (float) Math.toDegrees(
                    Math.atan2(-dx, dz));
            stand.setYRot(yaw);
            stand.setYHeadRot(yaw);
            stand.yBodyRot = yaw;
            if (player.level() instanceof ServerLevel level
                    && (player.tickCount & 1) == 0) {
                var particle = suit.design() != null
                        && suit.design().blueFlames()
                        ? ParticleTypes.ELECTRIC_SPARK
                        : ParticleTypes.FLAME;
                com.omni.power.Fx.burst(level, particle, new net.minecraft.world.phys.Vec3(nx, ny + 0.15, nz), 5, 0.18, 0.02);
            }
        });
    }

    /**
     * Enter a suit left standing in the world (dev15):
     * sneak + empty-hand right-click on a stand carrying
     * the REAL suit item. OWNER ONLY (dev63, sharing
     * removed) - possession returns to the owner with
     * dust/condition/
     * creator exactly as left, the suit
     * locks in and Battle starts at once (assembly in
     * place, HP rescaled like the B toggle). The stand is
     * consumed with the suit (it was spawned by Leave
     * Suit, so no armor-stand item drops - no farming).
     * Refused, suit left standing: already yours, already
     * wearing a suit (leave it first), storage full,
     * spectator/passenger, Warden weakness Battle lock,
     * broken/unknown/destroyed suit. @return true
     * (handled) in every case - vanilla stand equip must
     * never grab the suit item.
     */
    private static boolean enterStandSuit(ServerPlayer player,
                                          ArmorStand stand,
                                          ItemStack chest) {
        BuiltSuit suit = com.omni.item.SuitItem.readSuit(chest);
        boolean broken = suit == null || suit.design() == null;
        if (!broken) suit.ensureCondition();
        OmniCapability.get(player).ifPresent(data -> {
            if (!broken && !suit.isOwner(
                    player.getUUID().toString())) {
                message(player, notOwnerText(suit),
                        ChatFormatting.RED);
                return;
            }
            // One pure refusal decision; every refusal
            // leaves stand + suit standing untouched and
            // possession unmoved (no dupe, no loss).
            EnterRefusal refusal = enterRefusal(broken,
                    broken ? 0f : suit.hp,
                    player.isSpectator() || !player.isAlive(),
                    player.isPassenger(),
                    !broken && find(data, suit.id) != null,
                    data.canUseSuitAbilities(),
                    data.builtSuits.size(),
                    !data.battleMode && player.level()
                            .getGameTime()
                            < data.wardenWeaknessEnd);
            if (refusal != EnterRefusal.NONE) {
                String text = switch (refusal) {
                    case BROKEN -> "This suit is broken.";
                    case DESTROYED -> suit.displayName()
                            + " is destroyed and cannot"
                            + " be entered.";
                    case PASSENGER -> "Dismount first, then"
                            + " enter the suit.";
                    case ALREADY_POSSESSED ->
                            "You already possess "
                                    + suit.displayName() + ".";
                    case ALREADY_WEARING ->
                            "Leave your current suit first"
                                    + " (wheel).";
                    case STORAGE_FULL -> "Suit storage full ("
                            + MAX_BUILT_SUITS + ").";
                    case WEAKNESS -> "Weakness! Battle locked"
                            + " for now.";
                    default -> null; // spectator/dead: silent
                };
                if (text != null) {
                    message(player, text, ChatFormatting.RED);
                }
                return;
            }
            // Possession moves stand -> enterer atomically:
            // add + lock FIRST, and only consume the stand
            // once the lock is proven. If locking somehow
            // fails, roll the add back - the suit stays
            // standing, never possessed-and-standing (dupe)
            // and never deleted (loss).
            BuiltSuit owned = suit.copy();
            if (owned.creatorUuid == null
                    || owned.creatorUuid.isEmpty()) {
                owned.creatorUuid = player.getUUID().toString();
                owned.creatorName = player.getGameProfile()
                        .getName();
            }
            data.builtSuits.add(owned);
            if (!lockSuit(data, owned.id)) {
                data.builtSuits.remove(owned);
                message(player, "This suit cannot be entered.",
                        ChatFormatting.RED);
                return;
            }
            // Foreign gear someone put on the stand (other
            // slots/hands) is not part of the suit: drop it
            // where the stand stood instead of deleting it
            // with the stand. The suit + stand themselves
            // drop NOTHING (stand was spawned by Leave Suit).
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (slot == EquipmentSlot.CHEST) continue;
                ItemStack extra = stand.getItemBySlot(slot);
                if (!extra.isEmpty()) {
                    stand.setItemSlot(slot, ItemStack.EMPTY);
                    stand.spawnAtLocation(extra);
                }
            }
            stand.setItemSlot(EquipmentSlot.CHEST,
                    ItemStack.EMPTY);
            stand.discard();
            if (owned.id.equals(data.leftSuitId)) {
                data.leftSuitId = "";
                data.leftSuitStandUuid = "";
            }
            float pct = player.getMaxHealth() > 0
                    ? player.getHealth() / player.getMaxHealth()
                    : 1f;
            boolean wasBattle = data.battleMode;
            data.battleMode = true;
            data.modeCooldownEnd = player.level().getGameTime()
                    + OmniData.MODE_COOLDOWN_TICKS;
            if (!wasBattle) {
                com.omni.power.WardenForm.onModeToggle(
                        player, data, true);
            }
            // Assembly in place (no fly-in: the suit was
            // right here), faceplate closed, attributes on.
            data.hasFlyIn = false;
            SuitLogic.onBattleToggle(player, data);
            OmniLogic.applyHealthBonus(player, data);
            player.setHealth(Math.max(1f,
                    player.getMaxHealth() * pct));
            message(player, "Entered " + owned.displayName()
                    + (owned.creatorName.isEmpty() ? ""
                            : " (built by " + owned.creatorName
                                    + ")") + ".",
                    ChatFormatting.GREEN);
            syncAll(player);
        });
        return true;
    }

    /**
     * Battle entry: find the locked suit's display copy on
     * an armor stand within 64 blocks. Found: consume the
     * copy, break the stand (armor stand item drops, no
     * loss), fly-in origin = stand (the suit visibly flies
     * from where it stood). Not found: NO fly-in - the
     * plates assemble in place, converging onto the body
     * (dev21 QA fix: the old storage origin 6 behind / 8
     * above left the torso/arms floating above the player's
     * head mid-assembly in proof). Sets the transient
     * flyIn fields SuitSyncPacket carries.
     */
    public static void prepareFlyIn(ServerPlayer player,
                                    OmniData data) {
        data.hasFlyIn = false;
        // Stowed by a power switch: Battle entry must not
        // consume the armor-stand display copy either.
        // No live locked suit (destroyed/unlocked): no
        // fly-in, no stand copy consumed.
        if (data.suitStowed || !data.hasLiveLockedSuit()) return;
        long now = player.level().getGameTime();
        ArmorStand nearest = null;
        BuiltSuit copySuit = null;
        double best = Double.MAX_VALUE;
        AABB box = player.getBoundingBox()
                .inflate(STAND_SEARCH_RADIUS);
        for (ArmorStand stand : player.level().getEntitiesOfClass(
                ArmorStand.class, box)) {
            ItemStack chest = stand.getItemBySlot(
                    EquipmentSlot.CHEST);
            if (!(chest.getItem()
                    instanceof com.omni.item.SuitItem)) {
                continue;
            }
            BuiltSuit suit = com.omni.item.SuitItem.readSuit(chest);
            if (suit == null
                    || !data.lockedSuitId.equals(suit.id)
                    // dev34 audit: fly-in consumes DISPLAY
                    // copies only, never a real left suit.
                    || !com.omni.item.SuitItem
                            .isDisplayCopy(chest)) {
                continue;
            }
            double dist = stand.distanceToSqr(player);
            if (dist < best) {
                best = dist;
                nearest = stand;
                copySuit = suit;
            }
        }
        if (nearest != null) {
            // Thunder charge gathered on the stand copy joins
            // the real suit (copy power snapshot is stale,
            // owner dust pool wins; charge only ever grows).
            // Condition HP: the OWNED suit wins outright -
            // a stale copy must never heal or damage it.
            BuiltSuit owned = lockedSuit(data);
            if (owned != null && copySuit != null) {
                owned.charge = Math.max(owned.charge,
                        copySuit.charge);
                applyLocked(data);
            }
            data.flyInX = nearest.getX();
            data.flyInY = nearest.getY() + 1.0;
            data.flyInZ = nearest.getZ();
            nearest.setItemSlot(EquipmentSlot.CHEST,
                    ItemStack.EMPTY);
            nearest.spawnAtLocation(Items.ARMOR_STAND);
            nearest.discard();
            com.omni.power.AbilityUtil.sound(player,
                    ModSounds.SUIT_SERVO.get(), 0.6f, 0.9f);
        } else {
            // Assemble in place: assembly clip plates
            // converge onto the body, body visible per part
            // until each plate locks.
            return;
        }
        data.flyInStartTick = now;
        data.hasFlyIn = true;
    }

    // ---------- suit damage split + destruction (dev12) ----------

    /** Short HUD label for a damage source, e.g.
     *  "Zombie hit", "Fall", "Explosion". Max 32 chars
     *  (SuitSyncPacket writeUtf limit). */
    public static String damageLabel(ServerPlayer player,
                                     DamageSource source) {
        String label;
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            label = "Explosion";
        } else if (source.is(DamageTypeTags.IS_FALL)) {
            label = "Fall";
        } else if (source.is(DamageTypes.LAVA)) {
            label = "Lava";
        } else if (source.is(DamageTypeTags.IS_FIRE)) {
            label = "Fire";
        } else if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            label = "Void";
        } else if (source.is(DamageTypes.LIGHTNING_BOLT)) {
            label = "Lightning";
        } else if (source.is(DamageTypes.SONIC_BOOM)) {
            label = "Sonic boom";
        } else if (source.is(DamageTypes.FREEZE)) {
            label = "Freeze";
        } else if (source.is(DamageTypes.CACTUS)) {
            label = "Cactus";
        } else if (source.getEntity() != null
                && source.getEntity() != player) {
            String who = source.getEntity().getName().getString();
            boolean shot = source.getDirectEntity() != null
                    && source.getDirectEntity()
                            != source.getEntity();
            label = who + (shot ? " shot" : " hit");
        } else if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            label = "Projectile";
        } else if (source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC)) {
            label = "Magic";
        } else if (source.is(DamageTypes.WITHER)) {
            label = "Wither";
        } else {
            String id = source.getMsgId();
            label = id.isEmpty() ? "Damage"
                    : Character.toUpperCase(id.charAt(0))
                            + id.substring(1).replace('_', ' ');
        }
        return label.length() > 32
                ? label.substring(0, 32) : label;
    }

    /**
     * One hit on a worn suit (ModEvents LivingDamageEvent,
     * BEFORE the awakening roll): split the final damage -
     * suit absorbs 70% into its HP, player takes 30%;
     * fall/fire/void split 50/50. Suit HP reaching 0 OR
     * the player share being lethal triggers the existing
     * destruction rule exactly once (never double-counted):
     * the suit is destroyed and the player is left at half
     * Normal HP in Normal mode.
     *
     * Void is the one bypass: the split still applies, but
     * the death-save does not - a suit broken by the void
     * is destroyed without saving the player.
     *
     * @return damage the player should actually take
     *         (0 when destruction absorbed it)
     */
    public static float applyDamageSplit(ServerPlayer player,
                                         OmniData data,
                                         DamageSource source,
                                         float amount) {
        if (amount <= 0f || !hasWornLockedSuit(data)) {
            return amount;
        }
        boolean voidBypass = source.is(
                DamageTypes.FELL_OUT_OF_WORLD);
        // Already at 0% before this hit (any path that got
        // condition to 0 without destroying: stale save,
        // same-tick race): run destruction NOW instead of
        // refusing the split and leaving a 0% LOCKED suit
        // rendered worn (DEFECT2). Void still bypasses the
        // save; the player takes their 50% share.
        if (lockedSuitBroken(data)) {
            BuiltSuit broken = lockedSuit(data);
            broken.hp = 0f;
            data.suitHp = 0f;
            if (voidBypass) {
                destroySuit(player, data, broken, false, true);
                return damageSplit(amount, true)[1];
            }
            return trySuitDeathSave(player, data)
                    ? 0f : amount;
        }
        if (!data.canUseSuitAbilities()) return amount;
        storeWorn(data);
        BuiltSuit suit = lockedSuit(data);
        if (suit == null) return amount;
        suit.ensureCondition();
        if (suit.maxHp <= 0f) return amount;
        boolean half = source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypeTags.IS_FIRE)
                || voidBypass;
        float[] split = damageSplit(amount, half);
        float suitDamage = split[0];
        float playerDamage = split[1];
        boolean suitBreaks = suit.hp - suitDamage <= 0f;
        boolean lethal = player.getHealth() - playerDamage <= 0f;
        data.lastDamageLabel = damageLabel(player, source);
        data.lastDamageTick = player.level().getGameTime();
        if ((suitBreaks || lethal) && !voidBypass) {
            // hp lands on exactly 0 here when the suit
            // breaks; trySuitDeathSave's gate must accept
            // that (hasWornLockedSuit, not the hp>0 cast
            // gate) or destruction silently never runs.
            suit.hp = Math.max(0f, suit.hp - suitDamage);
            applyLocked(data);
            return trySuitDeathSave(player, data)
                    ? 0f : playerDamage;
        }
        int bandBefore = conditionBand(suit.conditionFraction());
        suit.hp = Math.max(0f, suit.hp - suitDamage);
        applyLocked(data);
        if (voidBypass && suit.hp <= 0f) {
            // Broken by the void: destroyed, no save.
            // Player still takes their share.
            destroySuit(player, data, suit, false, true);
            return playerDamage;
        }
        int bandAfter = conditionBand(suit.conditionFraction());
        if (bandAfter > bandBefore) {
            warnCondition(player, suit, bandAfter);
            sendSync(player); // Workshop cards stay true
        }
        // HUD feed + condition now; full self/workshop sync
        // rides the existing 1x/second worn tick.
        SuitLogic.syncSuit(player);
        return playerDamage;
    }

    /** Crossing into a warning band: beep to the wearer
     *  only (<30% warning, <15% lower, <5% critical alarm)
     *  + a plain-words action-bar line. */
    private static void warnCondition(ServerPlayer player,
                                      BuiltSuit suit, int band) {
        int pct = suit.conditionPercent();
        if (band >= 3) {
            player.playNotifySound(
                    ModSounds.SUIT_CRITICAL.get(),
                    SoundSource.PLAYERS, 0.5f, 1.0f);
            message(player, "⚠ " + suit.displayName()
                    + " CRITICAL " + pct
                    + "% - repair with iron ingots!",
                    ChatFormatting.RED);
        } else if (band == 2) {
            player.playNotifySound(
                    ModSounds.SUIT_WARNING.get(),
                    SoundSource.PLAYERS, 0.45f, 0.9f);
            message(player, "⚠ " + suit.displayName() + " "
                    + pct + "% - flight weaker, Power drain up.",
                    ChatFormatting.GOLD);
        } else {
            player.playNotifySound(
                    ModSounds.SUIT_WARNING.get(),
                    SoundSource.PLAYERS, 0.35f, 1.1f);
            message(player, suit.displayName()
                    + " condition " + pct + "%",
                    ChatFormatting.YELLOW);
        }
    }

    /**
     * Destruction rule: lethal player share or suit HP at
     * 0 while worn destroys the built suit: removed, lock
     * empty, forced Normal, half
     * Normal HP, flight cleared, all syncs immediately
     * (worn=false, condition cleared - no B press needed).
     * Other built suits remain; no immortality chaining.
     * @return true if absorbed (caller zeroes the damage).
     */
    public static boolean trySuitDeathSave(ServerPlayer player,
                                           OmniData data) {
        // NOT canUseSuitAbilities: that gate requires hp > 0,
        // and this runs exactly when hp hit 0 (DEFECT2).
        if (!hasWornLockedSuit(data)) return false;
        BuiltSuit suit = lockedSuit(data);
        if (suit == null) return false;
        boolean broken = lockedSuitBroken(data);
        storeWorn(data); // broken entry wins over stale mirror
        suit.ensureCondition();
        if (broken) {
            suit.hp = 0f;
            data.suitHp = 0f;
        }
        destroySuit(player, data, suit, true, true);
        return true;
    }

    /**
     * Broken-suit sweep (DEFECT2, every player tick): ANY
     * path that leaves condition at 0% - damage split,
     * stale save from before the fix, hand-edited NBT,
     * another system writing hp - destroys the suit on
     * the next tick instead of leaving a 0% LOCKED entry
     * rendered worn until B. Worn = full destruction rule
     * (removed + Normal + half HP + syncs). Not worn
     * (Normal/stowed) = entry removed + lock/mirror
     * cleared + syncs, HP and mode untouched (a stowed
     * suit must not kick the other power out of Battle).
     * Broken unlocked entries are purged too.
     * @return true if anything was destroyed/purged.
     */
    public static boolean destroyBrokenSuit(ServerPlayer player) {
        boolean[] changed = {false};
        OmniCapability.get(player).ifPresent(data -> {
            int purged = purgeBrokenUnlocked(data);
            if (!lockedSuitBroken(data)) {
                if (purged > 0) {
                    syncAll(player);
                    changed[0] = true;
                }
                return;
            }
            BuiltSuit suit = lockedSuit(data);
            suit.hp = 0f; // stale mirror cannot resurrect it
            data.suitHp = 0f;
            changed[0] = true;
            if (hasWornLockedSuit(data)) {
                trySuitDeathSave(player, data);
            } else {
                destroySuit(player, data, suit, false, false);
            }
        });
        return changed[0];
    }

    /** Remove the suit for good. savePlayer=true is the
     *  destruction rule (Normal mode, half Normal HP);
     *  wornDestruction=false is the not-worn cleanup sweep
     *  (entry + lock + mirror cleared, HP/mode untouched);
     *  worn + !savePlayer is the void bypass (forced
     *  Normal, player not saved).
     *
     *  Cleanup is total: the entry is removed BY ID, the
     *  lock + worn mirror clear, the selected slot resets,
     *  ability cooldowns + damage feed clear, flight ends
     *  gently, faceplate/visor state closes, suit
     *  attributes strip NOW (not next tick), Warden form
     *  reverts, and syncAll pushes the empty state to self
     *  + viewers + Workshop in the same tick, so model,
     *  visor and HUD drop immediately with no B press.
     *  Ability casts then fail canUseSuitAbilities until
     *  the player locks another suit. */
    private static void destroySuit(ServerPlayer player,
                                    OmniData data,
                                    BuiltSuit suit,
                                    boolean savePlayer,
                                    boolean wornDestruction) {
        String name = suit.displayName();
        // By id, not equals(): a NaN/stale field on the
        // entry must never make the removal silently miss.
        data.builtSuits.removeIf(
                owned -> suit.id.equals(owned.id));
        data.lockedSuitId = "";
        applyLocked(data); // clears the worn mirror
        if (wornDestruction) data.selectedSlot = 0;
        data.castLockoutEnd = 0;
        data.lastDamageLabel = "";
        data.lastDamageTick = -1;
        if (wornDestruction) {
            data.battleMode = false;
            // Forced Normal also reverts Warden form.
            com.omni.power.WardenForm.onModeToggle(
                    player, data, false);
            data.modeCooldownEnd = player.level().getGameTime()
                    + OmniData.MODE_COOLDOWN_TICKS;
        }
        data.faceplateOpen = false;
        data.suitAssemblyStartTick = -1;
        data.hasFlyIn = false;
        SuitLogic.stopFlight(player, data, true);
        // Core suit attributes off now.
        SuitPassives.cleanup(player);
        OmniLogic.applyHealthBonus(player, data);
        if (savePlayer) {
            player.setHealth(destructionHealth(data));
            player.clearFire();
        }
        if (wornDestruction) {
            player.addEffect(new MobEffectInstance(
                    MobEffects.DAMAGE_RESISTANCE, 60, 1,
                    false, false));
        }
        SuitPassives.refreshAttributes(player, data);
        com.omni.power.AbilityUtil.sound(player,
                ModSounds.SUIT_DESTROYED.get(), 0.9f, 1.0f);
        burst(player, ParticleTypes.SMOKE, 30);
        burst(player, ParticleTypes.ELECTRIC_SPARK, 24);
        player.sendSystemMessage(Component.literal(
                "\uD83D\uDCA5 " + name + " was DESTROYED"
                        + (savePlayer
                                ? " saving your life."
                                : wornDestruction
                                        ? " by the void."
                                        : " (0% condition).")
                        + " Lock another suit in the Workshop.")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        syncAll(player);
    }

    private static void burst(ServerPlayer player,
                              net.minecraft.core.particles
                                      .ParticleOptions particle,
                              int count) {
        if (player.level() instanceof ServerLevel level) {
            com.omni.power.Fx.burst(level, particle,
                    player.position().add(0, 1.0, 0),
                    count, 0.6, 0.12);
        }
    }

    /** Fresh UUID for a new built suit. */
    public static String newSuitId() {
        return UUID.randomUUID().toString();
    }
}
