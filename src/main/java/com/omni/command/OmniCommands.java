package com.omni.command;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.OmniLogic;
import com.omni.power.Power;
import com.omni.power.Powers;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /omni set <powerId>   - change your power (emberheart / stormborn /
 *                         voidwalker / stonefist, tab-completes)
 * /omni mastery <n>     - set current power mastery level (0..100)
 * /omni points <n>      - set available stat points (testing)
 * /omni level <n>       - set Omni peak level (testing heal/HP)
 * /omni healunlock      - complete the heal quest (testing)
 * /omni reset           - wipe ALL Omni data (power, mastery,
 *                         branches, heal quest, level)
 *
 * PERMISSION (fixed v2.0.0): these used to need permission level 2
 * (op / cheats ON), so in a singleplayer world with cheats off the
 * command simply did not exist - "I can't change powers by command".
 * Now usable by: ops, anyone in singleplayer, and creative-mode
 * players. On a survival multiplayer server, regular players still
 * cannot cheat with them.
 */
public class OmniCommands {

    /** Who may use /omni commands (see class doc). */
    private static boolean canUse(CommandSourceStack src) {
        if (src.hasPermission(2)) return true;
        return src.getEntity() instanceof ServerPlayer player
                && (!player.server.isDedicatedServer() || player.isCreative());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("omni")
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "Omni commands: /omni set <power> | mastery <0-100> "
                            + "| points <n> | level <n> | healunlock | reset. "
                            + "Powers: " + powerList())
                            .withStyle(ChatFormatting.YELLOW), false);
                    return 1;
                })
                .then(Commands.literal("set").requires(OmniCommands::canUse)
                        .executes(ctx -> {
                            ctx.getSource().sendFailure(Component.literal(
                                    "Usage: /omni set <power>  Powers: " + powerList()));
                            return 0;
                        })
                        .then(Commands.argument("power", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    Powers.all().forEach(p -> builder.suggest(p.id()));
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    String id = StringArgumentType.getString(ctx, "power")
                                            .toLowerCase();
                                    Power power = Powers.byId(id);
                                    if (power == null) {
                                        ctx.getSource().sendFailure(Component.literal(
                                                "Unknown power: " + id
                                                + "  Powers: " + powerList()));
                                        return 0;
                                    }
                                    OmniLogic.grantPower(player, power, true);
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Power changed to " + power.displayName()
                                            + " (HUD updated, press V to switch ability, "
                                            + "K for stats/skill tree)")
                                            .withStyle(ChatFormatting.GREEN), false);
                                    return 1;
                                })))
                .then(Commands.literal("mastery").requires(OmniCommands::canUse)
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, OmniData.MAX_MASTERY))
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int level = IntegerArgumentType.getInteger(ctx, "level");
                                    boolean[] done = {false};
                                    OmniCapability.get(player).ifPresent(data -> {
                                        if (data.isAwakened()) {
                                            data.mastery.put(data.powerId, new int[]{level, 0});
                                            OmniLogic.sync(player);
                                            done[0] = true;
                                        }
                                    });
                                    if (!done[0]) {
                                        ctx.getSource().sendFailure(Component.literal(
                                                "No power yet - use /omni set <power> first. "
                                                + "Powers: " + powerList()));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Mastery set to " + level), false);
                                    return 1;
                                })))
                .then(Commands.literal("points").requires(OmniCommands::canUse)
                        .then(Commands.argument("amount", IntegerArgumentType.integer(0, 999))
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int amount = IntegerArgumentType.getInteger(ctx, "amount");
                                    OmniCapability.get(player).ifPresent(data -> {
                                        data.statPoints = amount;
                                        OmniLogic.sync(player);
                                    });
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Stat points set to " + amount), false);
                                    return 1;
                                })))
                .then(Commands.literal("level").requires(OmniCommands::canUse)
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, 999))
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    int level = IntegerArgumentType.getInteger(ctx, "level");
                                    OmniCapability.get(player).ifPresent(data -> {
                                        data.peakLevel = level;
                                        OmniLogic.applyHealthBonus(player, data);
                                        OmniLogic.sync(player);
                                    });
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Omni level set to " + level
                                            + " (max HP " + (int) player.getMaxHealth()
                                            + ", heal +" + (int) OmniData.healAmount(level)
                                            + " HP)"), false);
                                    return 1;
                                })))
                .then(Commands.literal("healunlock").requires(OmniCommands::canUse)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            OmniCapability.get(player).ifPresent(data -> {
                                data.witchKills = OmniData.HEAL_WITCHES_NEEDED;
                                data.golemKills = OmniData.HEAL_GOLEMS_NEEDED;
                                data.healUnlocked = true;
                                OmniLogic.sync(player);
                            });
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Healing unlocked (testing). Press H to heal."),
                                    false);
                            return 1;
                        }))
                .then(Commands.literal("reset").requires(OmniCommands::canUse)
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            OmniCapability.get(player).ifPresent(data -> {
                                data.copyFrom(new OmniData());
                                OmniLogic.clearPassives(player);
                                OmniLogic.applyHealthBonus(player, data);
                                OmniLogic.sync(player);
                            });
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Omni data reset (power, mastery, branches, "
                                    + "heal quest, level). Near-death can awaken you again."),
                                    false);
                            return 1;
                        })));
    }

    private static String powerList() {
        StringBuilder sb = new StringBuilder();
        Powers.all().forEach(p -> {
            if (sb.length() > 0) sb.append(", ");
            sb.append(p.id());
        });
        return sb.toString();
    }
}
