package com.omni.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.omni.OmniMod;
import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Professional /omni command tree (v2.1.0).
 *
 *   /omni help                          (everyone)
 *   /omni info [player]                 (everyone)
 *   /omni power give|remove|set [player] <power>   (admin)
 *   /omni power list [player]           (admin)
 *   /omni mastery set|add [player] <n>  (admin)
 *   /omni level [player] <n>            (admin)
 *   /omni points [player] <n>           (admin)
 *   /omni scroll give [player] <power> [count]     (admin, legacy)
 *   /omni awakening info|force [player]            (admin)
 *   /omni heal unlock [player]          (admin)
 *   /omni reset [player]                (admin, asks to confirm)
 *   /omni reload                        (admin; no config yet)
 * Old aliases still work: set / mastery <n> / healunlock.
 *
 * Admin = op level 2, OR singleplayer, OR creative (so a cheats-off
 * singleplayer world can still test; survival server players cannot).
 * [player] is optional everywhere and defaults to yourself.
 */
public class OmniCommands {

    private static boolean canUse(CommandSourceStack src) {
        if (src.hasPermission(2)) return true;
        return src.getEntity() instanceof ServerPlayer player
                && (!player.server.isDedicatedServer() || player.isCreative());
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
     * the server console with no name: a clear error telling
     * you to add one, e.g. /omni mastery set Steve 50.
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
    private static Power powerArg(CommandContext<CommandSourceStack> ctx) {
        return Powers.byId(StringArgumentType.getString(ctx, "power")
                .toLowerCase());
    }
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<
            CommandSourceStack, String> powerArgNode() {
        return Commands.argument("power", StringArgumentType.word())
                .suggests((ctx, b) -> {
                    Powers.all().forEach(p -> {
                        b.suggest(p.id());
                        b.suggest(p.displayName().toLowerCase()
                                .replace(" ", ""));
                    });
                    return b.buildFuture();
                });
    }
    private static Item scrollItem(String powerId) {
        return switch (powerId) {
            case "emberheart" -> OmniMod.EMBERHEART_SCROLL.get();
            case "stormborn" -> OmniMod.STORMBORN_SCROLL.get();
            case "voidwalker" -> OmniMod.VOIDWALKER_SCROLL.get();
            case "stonefist" -> OmniMod.STONEFIST_SCROLL.get();
            case "warden" -> OmniMod.WARDEN_SCROLL.get();
            case "frost" -> OmniMod.FROST_SCROLL.get();
            case "wood" -> OmniMod.WOOD_SCROLL.get();
            default -> null;
        };
    }

    // ---------- actions ----------
    private static int help(CommandContext<CommandSourceStack> ctx) {
        var src = ctx.getSource();
        src.sendSuccess(() -> tag().append(Component.literal(
                "Omni commands (click a line to type it)")
                .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)), false);
        // Every admin action takes an optional [player] name
        // (or @p selector, tab-completes). No name = yourself.
        String[][] lines = {
            {"/omni info [player]", "power, mastery, level, heal quest"},
            {"/omni power set Steve frost", "set Steve's Main Power (admin)"},
            {"/omni power give [player] <power>", "set main power (admin)"},
            {"/omni power remove [player] <power>", "remove main power (admin)"},
            {"/omni power list [player]", "show main power (admin)"},
            {"/omni mastery set Steve 50", "set Steve's mastery (admin)"},
            {"/omni mastery add [player] <n>", "add mastery (admin)"},
            {"/omni level Steve 30", "set Steve's Omni level (admin)"},
            {"/omni points [player] <n>", "set stat points (admin)"},
            {"/omni scroll give [player] <power>", "legacy Power Scroll (admin)"},
            {"/omni awakening info [player]", "attempts/chance (admin)"},
            {"/omni awakening force [player]", "next roll succeeds (admin)"},
            {"/omni heal unlock [player]", "complete heal quest (admin)"},
            {"/omni meteor reset [player]", "clear Meteor cooldown (admin)"},
            {"/omni cleanup [player]", "merge duplicate thrown weapons (admin)"},
            {"/omni reset [player]", "wipe Omni data, confirm (admin)"},
        };
        for (String[] l : lines) {
            src.sendSuccess(() -> helpLine(l[0], l[1]), false);
        }
        src.sendSuccess(() -> Component.literal(
                "  Keys (defaults, rebindable in Controls): cast use (bare hand) · Z/X/V move · stats · heal · battle (Main Power is permanent)")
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
                    + (data.healUnlocked ? "unlocked (heal key)"
                            : "locked (" + data.witchKills + "/"
                                    + OmniData.HEAL_WITCHES_NEEDED + " witches, "
                                    + data.golemKills + "/"
                                    + OmniData.HEAL_GOLEMS_NEEDED + " golems)")
                    + "  ·  Stat points " + data.statPoints)
                    .withStyle(ChatFormatting.GRAY), false);
        });
        return 1;
    }

    private static int powerGive(CommandContext<CommandSourceStack> ctx,
                                 boolean activate) throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        Power power = powerArg(ctx);
        if (power == null) return err(ctx, "Unknown power. Powers: " + powerList());
        if (activate) {
            OmniLogic.grantPower(p, power, true);
            return ok(ctx, p.getGameProfile().getName() + "'s Main Power is now "
                    + power.displayName() + ".");
        }
        // Admin override: give/set both replace the Main Power.
        OmniCapability.get(p).ifPresent(d -> {
            d.adminSetPower(power.id());
            d.selectedSlot = 0;
            OmniLogic.clearPassives(p);
            OmniLogic.applyPassives(p, d);
            OmniLogic.sync(p);
        });
        return ok(ctx, p.getGameProfile().getName() + "'s Main Power is now "
                + power.displayName() + " (admin override).");
    }

    private static int powerRemove(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        Power power = powerArg(ctx);
        if (power == null) return err(ctx, "Unknown power. Powers: " + powerList());
        boolean[] removed = {false};
        OmniCapability.get(p).ifPresent(d -> {
            removed[0] = power.id().equals(d.powerId);
            if (removed[0]) {
                OmniLogic.clearPassives(p);
                d.powerId = "";
                d.learnedPowers.clear();
                d.selectedSlot = 0;
            }
            OmniLogic.sync(p);
        });
        return removed[0]
                ? ok(ctx, "Removed Main Power " + power.displayName() + " from "
                        + p.getGameProfile().getName() + ".")
                : err(ctx, p.getGameProfile().getName() + "'s Main Power is not "
                        + power.displayName() + ".");
    }

    private static int powerListCmd(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        OmniCapability.get(p).ifPresent(d -> ctx.getSource().sendSuccess(
                () -> tag().append(Component.literal(
                        p.getGameProfile().getName() + " Main Power: "
                        + (d.powerId.isEmpty() ? "none" : d.powerId))
                        .withStyle(ChatFormatting.GREEN)), false));
        return 1;
    }

    /** Admin: /omni slot [player] <1-5> select move slot. */
    private static int slotCmd(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        int n = IntegerArgumentType.getInteger(ctx, "amount");
        OmniCapability.get(p).ifPresent(d -> {
            d.selectedSlot = Math.max(0, Math.min(4, n - 1));
            OmniLogic.sync(p);
        });
        return ok(ctx, p.getGameProfile().getName()
                + " move slot " + n + " selected.");
    }

    private static int mastery(CommandContext<CommandSourceStack> ctx,
                               boolean add) throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        int n = IntegerArgumentType.getInteger(ctx, "amount");
        boolean[] done = {false};
        int[] result = {0};
        OmniCapability.get(p).ifPresent(d -> {
            if (d.isAwakened()) {
                int cur = d.masteryLevel(d.powerId);
                result[0] = Math.max(0, Math.min(OmniData.MAX_MASTERY,
                        add ? cur + n : n));
                d.mastery.put(d.powerId, new int[]{result[0], 0});
                OmniLogic.applyPassives(p, d);
                OmniLogic.sync(p);
                done[0] = true;
            }
        });
        return done[0]
                ? ok(ctx, "Mastery of " + p.getGameProfile().getName()
                        + " set to " + result[0] + ".")
                : err(ctx, p.getGameProfile().getName() + " has no Main Power. Use /omni power set " + p.getGameProfile().getName() + " <power> first.");
    }

    private static int levelCmd(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        int n = IntegerArgumentType.getInteger(ctx, "amount");
        OmniCapability.get(p).ifPresent(d -> {
            d.peakLevel = n;
            OmniLogic.applyHealthBonus(p, d);
            OmniLogic.sync(p);
        });
        return ok(ctx, "Omni level of " + p.getGameProfile().getName()
                + " set to " + n + " (max HP " + (int) p.getMaxHealth() + ").");
    }

    private static int pointsCmd(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        int n = IntegerArgumentType.getInteger(ctx, "amount");
        OmniCapability.get(p).ifPresent(d -> {
            d.statPoints = n;
            OmniLogic.sync(p);
        });
        return ok(ctx, "Stat points of " + p.getGameProfile().getName()
                + " set to " + n + ".");
    }

    private static int scrollGive(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        Power power = powerArg(ctx);
        if (power == null) return err(ctx, "Unknown power. Powers: " + powerList());
        int count = 1;
        try { count = IntegerArgumentType.getInteger(ctx, "count"); }
        catch (IllegalArgumentException ignored) { }
        ItemStack stack = new ItemStack(scrollItem(power.id()), count);
        if (!p.getInventory().add(stack)) p.drop(stack, false);
        return ok(ctx, "Gave " + count + "x " + power.displayName()
                + " Scroll to " + p.getGameProfile().getName() + ".");
    }


    private static int awakeningInfo(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        OmniCapability.get(p).ifPresent(d -> {
            long now = p.level().getGameTime();
            long cd = Math.max(0, d.awakeningCooldownEnd - now);
            ctx.getSource().sendSuccess(() -> tag().append(Component.literal(
                    p.getGameProfile().getName() + " awakening: attempts "
                    + d.awakeningAttempts + ", next chance "
                    + Math.round(com.omni.power.Awakening
                            .chanceForAttempt(d.awakeningAttempts) * 100)
                    + "%, armed " + d.awakeningArmed
                    + ", cooldown " + OmniData.formatCooldown(cd)
                    + (d.awakeningForceNext ? ", FORCED next" : ""))
                    .withStyle(ChatFormatting.GREEN)), false);
        });
        return 1;
    }

    private static int awakeningForce(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        OmniCapability.get(p).ifPresent(d -> {
            d.awakeningForceNext = true;
            d.awakeningArmed = true;
            d.awakeningCooldownEnd = 0;
        });
        return ok(ctx, "Next awakening roll of "
                + p.getGameProfile().getName() + " will succeed "
                + "(cause still decides the power).");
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
                + p.getGameProfile().getName() + " (heal key).");
    }

    private static int meteorReset(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        OmniCapability.get(p).ifPresent(d -> {
            d.meteorCooldownEnd = 0;
            OmniLogic.sync(p);
        });
        return ok(ctx, "Meteor Call cooldown cleared for "
                + p.getGameProfile().getName() + ".");
    }

    /** /omni cleanup [player]: merge duplicate thrown-weapon
     *  copies (extra thunder entities / owed stacks) into one.
     *  Does not delete normal inventory or dropped items. */
    private static int cleanupCmd(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        int removed = com.omni.power.ThunderWeapon.dedupe(p);
        return ok(ctx, "Cleanup for " + p.getGameProfile().getName()
                + ": removed " + removed
                + " duplicate thrown-weapon cop"
                + (removed == 1 ? "y." : "ies."));
    }

    private static int resetAsk(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        String name = p.getGameProfile().getName();
        boolean self = p == ctx.getSource().getEntity();
        String confirm = self ? "/omni reset confirm"
                : "/omni reset " + name + " confirm";
        ctx.getSource().sendSuccess(() -> tag().append(Component.literal(
                "This wipes ALL Omni data of " + name
                + " (powers, mastery, level, heal quest). ")
                .withStyle(ChatFormatting.RED))
                .append(Component.literal("[Click to CONFIRM]")
                        .withStyle(s -> s.withColor(ChatFormatting.RED)
                                .withBold(true)
                                .withClickEvent(new ClickEvent(
                                        ClickEvent.Action.RUN_COMMAND, confirm))
                                .withHoverEvent(new HoverEvent(
                                        HoverEvent.Action.SHOW_TEXT,
                                        Component.literal(confirm))))), false);
        return 1;
    }

    private static int resetDo(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        OmniCapability.get(p).ifPresent(d -> {
            d.copyFrom(new OmniData());
            OmniLogic.clearPassives(p);
            OmniLogic.applyHealthBonus(p, d);
            OmniLogic.sync(p);
        });
        return ok(ctx, "Omni data of " + p.getGameProfile().getName()
                + " reset. Survive near death to awaken a Main Power.");
    }

    private static String powerList() {
        StringBuilder sb = new StringBuilder();
        Powers.all().forEach(p -> {
            if (sb.length() > 0) sb.append(", ");
            sb.append(p.id());
        });
        return sb.toString();
    }

    // ---------- tree ----------
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var admin = Commands.literal("omni");
        dispatcher.register(Commands.literal("omni")
                .executes(OmniCommands::help)
                .then(Commands.literal("help").executes(OmniCommands::help))
                .then(Commands.literal("respec")
                        .executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> tag().append(
                                    Component.literal("Free respec refunds ALL spent stat points. Type ")
                                            .withStyle(ChatFormatting.YELLOW)
                                            .append(Component.literal("/omni respec confirm")
                                                    .withStyle(st -> st.withColor(ChatFormatting.GOLD)
                                                            .withClickEvent(new ClickEvent(
                                                                    ClickEvent.Action.RUN_COMMAND,
                                                                    "/omni respec confirm"))))), false);
                            return 1;
                        })
                        .then(Commands.literal("confirm")
                                .executes(ctx -> {
                                    ServerPlayer self = target(ctx);
                                    OmniLogic.respec(self);
                                    return 1;
                                })))
                .then(Commands.literal("info")
                        .executes(OmniCommands::info)
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(OmniCommands::info)))
                // ----- admin: power -----
                .then(Commands.literal("power").requires(OmniCommands::canUse)
                        .then(Commands.literal("list")
                                .executes(OmniCommands::powerListCmd)
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(OmniCommands::powerListCmd)))
                        .then(Commands.literal("give")
                                .then(powerArgNode().executes(c -> powerGive(c, false)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(powerArgNode()
                                                .executes(c -> powerGive(c, false)))))
                        .then(Commands.literal("set")
                                .then(powerArgNode().executes(c -> powerGive(c, true)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(powerArgNode()
                                                .executes(c -> powerGive(c, true)))))
                        .then(Commands.literal("remove")
                                .then(powerArgNode().executes(OmniCommands::powerRemove))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(powerArgNode()
                                                .executes(OmniCommands::powerRemove)))))
                .then(Commands.literal("slot").requires(OmniCommands::canUse)
                        .then(Commands.argument("amount",
                                IntegerArgumentType.integer(1, 5))
                                .executes(OmniCommands::slotCmd))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount",
                                        IntegerArgumentType.integer(1, 5))
                                        .executes(OmniCommands::slotCmd))))
                // ----- admin: mastery -----
                .then(Commands.literal("mastery").requires(OmniCommands::canUse)
                        .then(Commands.literal("set")
                                .then(Commands.argument("amount",
                                        IntegerArgumentType.integer(0, OmniData.MAX_MASTERY))
                                        .executes(c -> mastery(c, false)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("amount",
                                                IntegerArgumentType.integer(0, OmniData.MAX_MASTERY))
                                                .executes(c -> mastery(c, false)))))
                        .then(Commands.literal("add")
                                .then(Commands.argument("amount",
                                        IntegerArgumentType.integer(-100, 100))
                                        .executes(c -> mastery(c, true)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("amount",
                                                IntegerArgumentType.integer(-100, 100))
                                                .executes(c -> mastery(c, true)))))
                        // old alias: /omni mastery <n>
                        .then(Commands.argument("amount",
                                IntegerArgumentType.integer(0, OmniData.MAX_MASTERY))
                                .executes(c -> mastery(c, false))))
                // ----- admin: level / points -----
                .then(Commands.literal("level").requires(OmniCommands::canUse)
                        .then(Commands.argument("amount",
                                IntegerArgumentType.integer(0, 999))
                                .executes(OmniCommands::levelCmd))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount",
                                        IntegerArgumentType.integer(0, 999))
                                        .executes(OmniCommands::levelCmd))))
                .then(Commands.literal("points").requires(OmniCommands::canUse)
                        .then(Commands.argument("amount",
                                IntegerArgumentType.integer(0, 999))
                                .executes(OmniCommands::pointsCmd))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount",
                                        IntegerArgumentType.integer(0, 999))
                                        .executes(OmniCommands::pointsCmd))))
                // ----- admin: scroll / heal -----
                .then(Commands.literal("scroll").requires(OmniCommands::canUse)
                        .then(Commands.literal("give")
                                .then(powerArgNode().executes(OmniCommands::scrollGive)
                                        .then(Commands.argument("count",
                                                IntegerArgumentType.integer(1, 64))
                                                .executes(OmniCommands::scrollGive)))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(powerArgNode()
                                                .executes(OmniCommands::scrollGive)
                                                .then(Commands.argument("count",
                                                        IntegerArgumentType.integer(1, 64))
                                                        .executes(OmniCommands::scrollGive))))))

                .then(Commands.literal("awakening").requires(OmniCommands::canUse)
                        .then(Commands.literal("info")
                                .executes(OmniCommands::awakeningInfo)
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(OmniCommands::awakeningInfo)))
                        .then(Commands.literal("force")
                                .executes(OmniCommands::awakeningForce)
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(OmniCommands::awakeningForce))))
                .then(Commands.literal("heal").requires(OmniCommands::canUse)
                        .then(Commands.literal("unlock")
                                .executes(OmniCommands::healUnlock)
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(OmniCommands::healUnlock))))
                .then(Commands.literal("meteor").requires(OmniCommands::canUse)
                        .then(Commands.literal("reset")
                                .executes(OmniCommands::meteorReset)
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(OmniCommands::meteorReset))))
                // ----- admin: reset with confirm -----
                .then(Commands.literal("reset").requires(OmniCommands::canUse)
                        .executes(OmniCommands::resetAsk)
                        .then(Commands.literal("confirm")
                                .executes(OmniCommands::resetDo))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(OmniCommands::resetAsk)
                                .then(Commands.literal("confirm")
                                        .executes(OmniCommands::resetDo))))
                .then(Commands.literal("cleanup").requires(OmniCommands::canUse)
                        .executes(OmniCommands::cleanupCmd)
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(OmniCommands::cleanupCmd)))
                .then(Commands.literal("reload").requires(OmniCommands::canUse)
                        .executes(c -> ok(c,
                                "Omni has no config file yet - nothing to reload.")))
                // ----- old aliases (hidden) -----
                .then(Commands.literal("set").requires(OmniCommands::canUse)
                        .then(powerArgNode().executes(c -> powerGive(c, true)))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(powerArgNode()
                                        .executes(c -> powerGive(c, true)))))
                .then(Commands.literal("healunlock").requires(OmniCommands::canUse)
                        .executes(OmniCommands::healUnlock)
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(OmniCommands::healUnlock))));
    }
}
