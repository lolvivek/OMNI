package com.omni.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Omni Catalyst: crafting ingredient for Power Scrolls (v2.1.0).
 * It used to reroll your power; that function was removed when
 * powers became scroll-only - now it is the rare core you craft
 * into a scroll with paper + thematic items. See README recipes.
 */
public class CatalystItem extends Item {
    public CatalystItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Crafting ingredient for Power Scrolls")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Paper + Catalyst + rare items = a power.")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
