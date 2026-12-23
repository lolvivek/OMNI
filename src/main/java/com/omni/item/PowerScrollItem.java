package com.omni.item;

import com.omni.capability.OmniCapability;
import com.omni.event.OmniLogic;
import com.omni.network.CastAnimPacket;
import com.omni.network.ModNetwork;
import com.omni.power.AbilityUtil;
import com.omni.power.CastType;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Power Scroll: right-click to learn your MAIN power (the only
 * way to get a power since v2.1.0 - no near-death awakening).
 * ONE main power per player, permanent (v2.7.0): if you already
 * have a main power - same or different - the scroll is NOT
 * consumed and nothing changes. Only admin /omni commands can
 * override. All abilities are bare-hand castable.
 *
 * Obtain: structure chests (rare), thematic mob drops (Blaze /
 * Phantom / Enderman / Iron Golem), or craft with paper + an Omni
 * Catalyst + thematic rare items. See README for rates/recipes.
 */
public class PowerScrollItem extends Item {
    private final String powerId;

    public PowerScrollItem(Properties properties, String powerId) {
        super(properties);
        this.powerId = powerId;
    }

    public String powerId() { return powerId; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player,
                                                  InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            Power power = Powers.byId(powerId);
            if (power == null) return InteractionResultHolder.pass(stack);
            String[] mainId = {""};
            OmniCapability.get(serverPlayer).ifPresent(data ->
                    mainId[0] = data.powerId);
            if (mainId[0] != null && !mainId[0].isEmpty()) {
                Power main = Powers.byId(mainId[0]);
                String mainName = main != null ? main.displayName() : mainId[0];
                serverPlayer.displayClientMessage(Component.literal(
                        "Your Main Power is " + mainName
                                + " \u2014 it cannot be changed.")
                        .withStyle(ChatFormatting.YELLOW), true);
                AbilityUtil.sound(serverPlayer, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.7f);
                return InteractionResultHolder.fail(stack); // not consumed
            }
            // Learn + activate with fanfare, cast pose and particles.
            OmniLogic.grantPower(serverPlayer, power, true);
            ModNetwork.CHANNEL.send(
                    PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> serverPlayer),
                    new CastAnimPacket(serverPlayer.getId(), CastType.BUFF));
            AbilityUtil.particles(serverPlayer, power.auraParticle(),
                    serverPlayer.getX(), serverPlayer.getY() + 1,
                    serverPlayer.getZ(), 60, 0.7);
            AbilityUtil.sound(serverPlayer, SoundEvents.PLAYER_LEVELUP, 0.9f, 1.1f);
            if (!serverPlayer.isCreative()) stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level,
                                List<Component> tooltip, TooltipFlag flag) {
        Power power = Powers.byId(powerId);
        if (power != null) {
            tooltip.add(Component.literal(power.description())
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        tooltip.add(Component.literal("Right-click: learn as your Main Power")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("One Main Power per player - permanent. Bare-hand casting.")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
