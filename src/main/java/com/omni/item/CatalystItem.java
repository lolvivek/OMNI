package com.omni.item;

import com.omni.capability.OmniCapability;
import com.omni.event.OmniLogic;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Catalyst: right-click to reroll your power into a different random one.
 * Mastery for every power is stored separately, so rerolling back later
 * keeps your old mastery. Consumed on use (not in creative).
 */
public class CatalystItem extends Item {
    public CatalystItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            OmniCapability.get(serverPlayer).ifPresent(data -> {
                if (!data.isAwakened()) {
                    serverPlayer.displayClientMessage(Component.literal(
                            "You have not awakened yet. Survive a near-death hit first.")
                            .withStyle(ChatFormatting.RED), true);
                    return;
                }
                Power next = Powers.randomOther(data.powerId);
                OmniLogic.grantPower(serverPlayer, next, true);
                if (!serverPlayer.isCreative()) stack.shrink(1);
            });
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Right-click: reroll your awakened power")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Mastery per power is kept.")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
