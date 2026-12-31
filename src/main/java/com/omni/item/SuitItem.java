package com.omni.item;

import com.omni.power.armor.BuiltSuit;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitWorkshop;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Physical built suit (omni:suit_item, Workshop stage 2):
 * the BuiltSuit travels in NBT ("builtSuit" tag), so suits
 * can be dropped, given, traded and placed on armor stands
 * with vanilla item mechanics. No recipe, no creative tab:
 * suits come from the Workshop (TAKE_ITEM) only.
 *
 * Right-click = possession transfer + lock in (works for
 * non-ARCHEART shared wearers at reduced scaling, creator
 * retained). Anti-dupe (contract): a suit on an armor
 * stand is a DISPLAY COPY (displayCopy=true) while the
 * real suit stays in the owner's list, locked. A display
 * copy right-click never creates possession: already yours
 * = copy destroyed, not yours = refused/inert. A real item
 * whose id you already possess is refused and kept.
 * Logic lives in SuitWorkshop.possessFromItem /
 * handleStandInteract; this class is NBT + tooltip + use.
 */
public class SuitItem extends Item {
    public SuitItem() {
        super(new Item.Properties().stacksTo(1)
                .rarity(Rarity.EPIC).fireResistant());
    }

    /** Item stack carrying a built suit (copy, never alias). */
    public static ItemStack create(BuiltSuit suit,
                                   boolean displayCopy) {
        ItemStack stack = new ItemStack(
                com.omni.OmniMod.SUIT_ITEM.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.put("builtSuit", suit.copy().toTag());
        tag.putBoolean("displayCopy", displayCopy);
        return stack;
    }

    /** Built suit in this stack's NBT, or null if absent. */
    public static BuiltSuit readSuit(ItemStack stack) {
        if (stack == null || stack.isEmpty()
                || !(stack.getItem() instanceof SuitItem)
                || !stack.hasTag()
                || !stack.getTag().contains("builtSuit")) {
            return null;
        }
        return BuiltSuit.fromTag(
                stack.getTag().getCompound("builtSuit"));
    }

    public static boolean isDisplayCopy(ItemStack stack) {
        return stack != null && stack.hasTag()
                && stack.getTag().getBoolean("displayCopy");
    }

    /** Rewrite the carried suit (thunder charging a held /
     *  stand copy updates its charge buffer in NBT). */
    public static void writeSuit(ItemStack stack, BuiltSuit suit) {
        if (stack == null || suit == null) return;
        stack.getOrCreateTag().put("builtSuit",
                suit.copy().toTag());
    }

    @Override
    public Component getName(ItemStack stack) {
        BuiltSuit suit = readSuit(stack);
        if (suit == null) return super.getName(stack);
        return Component.literal(suit.displayName())
                .withStyle(ChatFormatting.AQUA,
                        ChatFormatting.BOLD);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level,
                                List<Component> tooltip,
                                TooltipFlag flag) {
        BuiltSuit suit = readSuit(stack);
        if (suit == null) {
            tooltip.add(Component.literal("Empty suit core")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        SuitDesign design = suit.design();
        tooltip.add(Component.literal(
                (design != null ? design.displayName + " · "
                        + design.material : "Unknown design")
                        + (suit.trim.isEmpty() ? ""
                                : " · trim " + suit.trim))
                .withStyle(ChatFormatting.GRAY));
        if (!suit.creatorName.isEmpty()) {
            tooltip.add(Component.literal(
                    "Built by " + suit.creatorName)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        suit.ensureCondition();
        int condition = suit.conditionPercent();
        tooltip.add(Component.literal("Condition: " + condition
                + "% (" + Math.round(suit.hp) + "/"
                + Math.round(suit.maxHp) + ")"
                + (condition < 100 && suit.hp > 0f
                        ? " - repair: "
                                + SuitDesign.repairIngotsNeeded(
                                        suit.hp, suit.maxHp)
                                + " iron ingot(s)"
                        : ""))
                .withStyle(condition >= 50
                        ? ChatFormatting.GREEN
                        : condition >= 30
                                ? ChatFormatting.YELLOW
                                : ChatFormatting.RED));
        tooltip.add(Component.literal("Power: " + suit.dustCount()
                + "/64 dust"
                + (suit.charge > 0
                        ? " · charge " + Math.round(suit.charge)
                        : ""))
                .withStyle(ChatFormatting.RED));
        tooltip.add(Component.literal(
                "Repulsor · Back Missiles · Twin Repulsor")
                .withStyle(ChatFormatting.DARK_AQUA));
        if (isDisplayCopy(stack)) {
            tooltip.add(Component.literal(
                    "Display copy - the real suit stays with"
                            + " its owner")
                    .withStyle(ChatFormatting.YELLOW));
        } else {
            tooltip.add(Component.literal(
                    "Right-click: possess + lock in")
                    .withStyle(ChatFormatting.GREEN));
            tooltip.add(Component.literal(
                    "Right-click an armor stand: display it")
                    .withStyle(ChatFormatting.DARK_GREEN));
            tooltip.add(Component.literal(
                    "Left standing: sneak+right-click to enter")
                    .withStyle(ChatFormatting.DARK_GREEN));
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            boolean consumed = SuitWorkshop.possessFromItem(
                    serverPlayer, readSuit(stack),
                    isDisplayCopy(stack));
            if (consumed && !player.isCreative()) {
                stack.shrink(1);
            }
        }
        return InteractionResultHolder.success(stack);
    }
}
