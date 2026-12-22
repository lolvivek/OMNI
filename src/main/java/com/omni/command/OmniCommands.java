package com.omni.command;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.OmniLogic;
import com.omni.power.Power;
import com.omni.power.Powers;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /omni set <powerId>   - give yourself a power (testing / custom powers)
 * /omni mastery <n>     - set current power mastery level (0..100)
 * /omni points <n>      - set available stat points (testing)
 * /omni reset           - wipe all Awakened data
 * All need permission level 2 (op / cheats on).
 */
public class OmniCommands {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("omni")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("set")
                        .then(Commands.argument("power", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    Powers.all().forEach(p -> builder.suggest(p.id()));
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    String id = StringArgumentType.getString(ctx, "power");
                                    Power power = Powers.byId(id);
                                    if (power == null) {
                                        ctx.getSource().sendFailure(Component.literal(
                                                "Unknown power: " + id));
                                        return 0;
                                    }
                                    OmniLogic.grantPower(player, power, true);
                                    return 1;
                                })))
                .then(Commands.literal("mastery")
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, OmniData.MAX_MASTERY))
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int level = IntegerArgumentType.getInteger(ctx, "level");
                                    OmniCapability.get(player).ifPresent(data -> {
                                        if (data.isAwakened()) {
                                            data.mastery.put(data.powerId, new int[]{level, 0});
                                            OmniLogic.sync(player);
                                        }
                                    });
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Mastery set to " + level), true);
                                    return 1;
                                })))
                .then(Commands.literal("points")
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0, 999))
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                    OmniCapability.get(player).ifPresent(data -> {
                                        data.statPoints = amount;
                                        OmniLogic.sync(player);
                                    });
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Stat points set to " + amount), true);
                                    return 1;
                                })))
                .then(Commands.literal("reset")
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            OmniCapability.get(player).ifPresent(data -> {
                                data.copyFrom(new OmniData());
                                OmniLogic.clearPassives(player);
                                OmniLogic.applyHealthBonus(player, data);
                                OmniLogic.sync(player);
                            });
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Omni data reset. Near-death can awaken you again."), true);
                            return 1;
                        })));
    }
}
