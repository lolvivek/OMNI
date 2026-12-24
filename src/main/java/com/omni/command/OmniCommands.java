package com.omni.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.AdminLogic;
import com.omni.event.OmniLogic;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Essential /omni commands only (v3.6.4 cleanup, v3.6.5
 * admin panel slimmed to power enable/disable + cooldowns
 * toggle; force awakening moved here as a command).
 * Scrolls are deleted entirely.
 *
 *   /omni help                            (everyone)
 *   /omni info [player]                   (everyone)
 *   /omni power set <player> <power>      (admin)
 *   /omni mastery set <player> <0-100>    (admin)
 *   /omni level set <player> <level>      (admin)
 *   /omni heal unlock <player>            (admin)
 *   /omni awakening force <player> [power] (admin)
 *   /omni admin                           (admin, opens panel:
 *                                          power enable/disable
 *                                          + cooldowns true/false)
 *
 * <power> accepts ONLY the new names: pyreheart, tempest,
 * umbra, titanfist, warden, winterfall, heartwood,
 * soulforge. Old names/internal ids are rejected here
 * (saved data still uses internal ids). [player] may be
 * omitted to target yourself. Admin = op 2, singleplayer,
 * or creative (same rule as the admin GUI).
 */
public class OmniCommands {

    private static boolean canUse(CommandSourceStack src) {
        if (src.hasPermission(2)) return true;
        return src.getEntity() instanceof ServerPlayer player
                && AdminLogic.canAdmin(player);
    }

    // ---------- message helpers ----------
    private static MutableComponent tag() {
        return Component.literal("[Omni] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
    }
    private static int ok(CommandContext<CommandSourceStack> ctx, String msg) {
        ctx.getSource().sendSuccess(() -> tag().append(
                Component.literal(msg).withStyle(ChatFormatting.GREEN)), false);
        return 1;
    }
    private static int err(CommandContext<CommandSourceStack> ctx, String msg) {
        ctx.getSource().sendFailure(tag().append(
                Component.literal(msg).withStyle(ChatFormatting.RED)));
        return 0;
    }
    private static Component helpLine(String cmd, String desc) {
        return Component.literal("  " + cmd)
                .withStyle(s -> s.withColor(ChatFormatting.YELLOW)
                        .withClickEvent(new ClickEvent(
                                ClickEvent.Action.SUGGEST_COMMAND, cmd))
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT,
                                Component.literal("Click to type: " + cmd))))
                .append(Component.literal("  " + desc)
                        .withStyle(ChatFormatting.GRAY));
    }

    /**
     * The [player] argument (name or selector like @p, tab-
     * completes online names) if given, else yourself. From
     * the server console with no name: a clear error.
     */
    private static ServerPlayer target(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        try {
            return EntityArgument.getPlayer(ctx, "player");
        } catch (IllegalArgumentException e) {
            if (ctx.getSource().getEntity() instanceof ServerPlayer self) {
                return self;
            }
            throw new com.mojang.brigadier.exceptions
                    .SimpleCommandExceptionType(Component.literal(
                            "[Omni] Add a player name, e.g. "
                            + "/omni mastery set Steve 50"))
                    .create();
        }
    }

    /** New power names ONLY in tab-complete (v3.6.4). */
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<
            CommandSourceStack, String> powerArgNode() {
        return Commands.argument("power", StringArgumentType.word())
                .suggests((ctx, b) -> {
                    Powers.COMMAND_NAMES.keySet().forEach(b::suggest);
                    return b.buildFuture();
                });
    }

    private static String powerNames() {
        return String.join(", ", Powers.COMMAND_NAMES.keySet());
    }

    // ---------- actions ----------
    private static int help(CommandContext<CommandSourceStack> ctx) {
        var src = ctx.getSource();
        src.sendSuccess(() -> tag().append(Component.literal(
                "Omni commands (click a line to type it)")
                .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)), false);
        String[][] lines = {
            {"/omni info [player]", "power, mastery, level, heal quest"},
            {"/omni power set Steve heartwood", "set Steve's Main Power (admin)"},
            {"/omni mastery set Steve 50", "set Steve's mastery 0-100 (admin)"},
            {"/omni level set Steve 30", "set Steve's level (admin)"},
            {"/omni heal unlock Steve", "unlock healing for Steve (admin)"},
            {"/omni awakening force Steve", "force Steve's awakening, random enabled power (admin)"},
            {"/omni awakening force Steve heartwood", "force a specific power, bypasses disabled (admin)"},
            {"/omni admin", "admin panel: power enable/disable + cooldowns true/false (admin)"},
        };
        for (String[] l : lines) {
            src.sendSuccess(() -> helpLine(l[0], l[1]), false);
        }
        src.sendSuccess(() -> Component.literal(
                "  Powers: " + powerNames())
                .withStyle(ChatFormatting.DARK_GRAY), false);
        src.sendSuccess(() -> Component.literal(
                "  Keys (defaults, rebindable in Controls): R cast (bare hand) · Z/X/V move · K stats · H hold heal · B battle. Wood Build: double-sneak = change piece.")
                .withStyle(ChatFormatting.DARK_GRAY), false);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        OmniCapability.get(p).ifPresent(data -> {
            Power power = Powers.byId(data.powerId);
            var src = ctx.getSource();
            // Mode on the FIRST line too (RCON/scripts read it).
            src.sendSuccess(() -> tag().append(Component.literal(
                    p.getGameProfile().getName() + " \u00b7 "
                            + (data.battleMode ? "BATTLE" : "NORMAL"))
                    .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)), false);
            src.sendSuccess(() -> Component.literal("  Main Power: "
                    + (power != null ? power.displayName() + " M"
                            + data.masteryLevel(power.id()) : "none - survive near death to awaken"))
                    .withStyle(ChatFormatting.GRAY), false);
            src.sendSuccess(() -> Component.literal("  Level " + data.peakLevel
                    + "  ·  " + (data.battleMode ? "BATTLE" : "NORMAL"))
                    .withStyle(ChatFormatting.GRAY), false);
            src.sendSuccess(() -> Component.literal("  Heal: "
                    + (data.healUnlocked ? "unlocked (hold heal key)"
                            : "locked (" + data.witchKills + "/"
                                    + OmniData.HEAL_WITCHES_NEEDED + " witches, "
                                    + data.golemKills + "/"
                                    + OmniData.HEAL_GOLEMS_NEEDED + " golems)")
                    + "  ·  Stat points " + data.statPoints)
                    .withStyle(ChatFormatting.GRAY), false);
        });
        return 1;
    }

    private static int powerSet(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        String name = StringArgumentType.getString(ctx, "power");
        Power power = Powers.byCommandName(name);
        if (power == null) {
            return err(ctx, "Unknown power '" + name
                    + "'. Powers: " + powerNames());
        }
        OmniLogic.grantPower(p, power, true);
        return ok(ctx, p.getGameProfile().getName()
                + "'s Main Power is now " + power.displayName() + ".");
    }

    private static int masterySet(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        int n = IntegerArgumentType.getInteger(ctx, "amount");
        boolean[] done = {false};
        OmniCapability.get(p).ifPresent(d -> {
            if (d.isAwakened()) {
                d.mastery.put(d.powerId, new int[]{n, 0});
                OmniLogic.applyPassives(p, d);
                OmniLogic.sync(p);
                done[0] = true;
            }
        });
        return done[0]
                ? ok(ctx, "Mastery of " + p.getGameProfile().getName()
                        + " set to " + n + ".")
                : err(ctx, p.getGameProfile().getName()
                        + " has no Main Power. Use /omni power set "
                        + p.getGameProfile().getName()
                        + " <power> first.");
    }

    private static int levelSet(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        int n = IntegerArgumentType.getInteger(ctx, "amount");
        OmniCapability.get(p).ifPresent(d -> {
            d.peakLevel = n;
            d.charLevel = Math.max(1, n);
            OmniLogic.applyHealthBonus(p, d);
            OmniLogic.sync(p);
        });
        return ok(ctx, "Level of " + p.getGameProfile().getName()
                + " set to " + n + " (max HP "
                + (int) p.getMaxHealth() + ").");
    }

    private static int healUnlock(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        OmniCapability.get(p).ifPresent(d -> {
            d.witchKills = OmniData.HEAL_WITCHES_NEEDED;
            d.golemKills = OmniData.HEAL_GOLEMS_NEEDED;
            d.healUnlocked = true;
            OmniLogic.sync(p);
        });
        return ok(ctx, "Healing unlocked for "
                + p.getGameProfile().getName() + " (hold heal key).");
    }

    /** /omni admin: panel opens on YOUR screen (v3.6.5:
     *  8 power enable/disable toggles + cooldowns toggle). */
    private static int adminGui(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getEntity()
                instanceof ServerPlayer admin)) {
            return err(ctx, "Admin panel needs a player screen - "
                    + "run /omni admin in game.");
        }
        AdminLogic.open(admin);
        return 1;
    }

    /**
     * /omni awakening force <player> [power] (v3.6.5, moved
     * out of the admin panel). No power = random ENABLED
     * starter (admin-disabled powers excluded; if all are
     * disabled it errors). A named power bypasses the
     * disabled toggle, same as /omni power set. Only for
     * players with no Main Power yet - use power set to
     * change an existing one.
     */
    private static int awakeningForce(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        String name = null;
        try {
            name = StringArgumentType.getString(ctx, "power");
        } catch (IllegalArgumentException ignored) {
            // Optional [power] omitted.
        }
        boolean[] awakened = {false};
        OmniCapability.get(p).ifPresent(d ->
                awakened[0] = d.isAwakened());
        if (awakened[0]) {
            return err(ctx, p.getGameProfile().getName()
                    + " already has a Main Power. Use /omni power set "
                    + p.getGameProfile().getName()
                    + " <power> to change it.");
        }
        Power power;
        if (name != null) {
            power = Powers.byCommandName(name);
            if (power == null) {
                return err(ctx, "Unknown power '" + name
                        + "'. Powers: " + powerNames());
            }
        } else {
            String id = com.omni.power.Awakening.powerForCauseEnabled(
                    com.omni.power.Awakening.Cause.GENERIC,
                    p.level().random.nextDouble(),
                    com.omni.event.AdminSettings.get(p).disabledPowers());
            power = id == null ? null : Powers.byId(id);
            if (power == null) {
                return err(ctx, "All starter powers are disabled in "
                        + "/omni admin - enable one or name a power: "
                        + "/omni awakening force "
                        + p.getGameProfile().getName() + " <power>");
            }
        }
        OmniLogic.awaken(p, power);
        return ok(ctx, p.getGameProfile().getName()
                + " awakened " + power.displayName() + " (forced).");
    }

    // ---------- tree: essentials only ----------
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("omni")
                .executes(OmniCommands::help)
                .then(Commands.literal("help")
                        .executes(OmniCommands::help))
                .then(Commands.literal("info")
                        .executes(OmniCommands::info)
                        .then(Commands.argument("player",
                                EntityArgument.player())
                                .executes(OmniCommands::info)))
                .then(Commands.literal("power")
                        .requires(OmniCommands::canUse)
                        .then(Commands.literal("set")
                                .then(Commands.argument("player",
                                        EntityArgument.player())
                                        .then(powerArgNode()
                                                .executes(OmniCommands::powerSet)))
                                .then(powerArgNode()
                                        .executes(OmniCommands::powerSet))))
                .then(Commands.literal("mastery")
                        .requires(OmniCommands::canUse)
                        .then(Commands.literal("set")
                                .then(Commands.argument("player",
                                        EntityArgument.player())
                                        .then(Commands.argument("amount",
                                                IntegerArgumentType.integer(
                                                        0, OmniData.MAX_MASTERY))
                                                .executes(OmniCommands::masterySet)))
                                .then(Commands.argument("amount",
                                        IntegerArgumentType.integer(
                                                0, OmniData.MAX_MASTERY))
                                        .executes(OmniCommands::masterySet))))
                .then(Commands.literal("level")
                        .requires(OmniCommands::canUse)
                        .then(Commands.literal("set")
                                .then(Commands.argument("player",
                                        EntityArgument.player())
                                        .then(Commands.argument("amount",
                                                IntegerArgumentType.integer(0, 999))
                                                .executes(OmniCommands::levelSet)))
                                .then(Commands.argument("amount",
                                        IntegerArgumentType.integer(0, 999))
                                        .executes(OmniCommands::levelSet))))
                .then(Commands.literal("heal")
                        .requires(OmniCommands::canUse)
                        .then(Commands.literal("unlock")
                                .then(Commands.argument("player",
                                        EntityArgument.player())
                                        .executes(OmniCommands::healUnlock))
                                .executes(OmniCommands::healUnlock)))
                .then(Commands.literal("awakening")
                        .requires(OmniCommands::canUse)
                        .then(Commands.literal("force")
                                .then(Commands.argument("player",
                                        EntityArgument.player())
                                        .executes(OmniCommands::awakeningForce)
                                        .then(powerArgNode()
                                                .executes(OmniCommands::awakeningForce)))
                                .executes(OmniCommands::awakeningForce)
                                .then(powerArgNode()
                                        .executes(OmniCommands::awakeningForce))))
                .then(Commands.literal("admin")
                        .requires(OmniCommands::canUse)
                        .executes(OmniCommands::adminGui)));
    }
}
