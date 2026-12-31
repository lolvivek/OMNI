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
 *   /omni level set <player> <level>      (admin)
 *   /omni heal unlock [player]            (admin)
 *   /omni awakening force <player> [power] (admin)
 *   /omni suit set <player> <design|none> (admin test equip:
 *                                          creates/updates a
 *                                          built suit + locks it;
 *                                          none removes locked)
 *   /omni suit info [player]              (admin, built +
 *                                          locked suits)
 *   /omni suit faceplate <player> <open|closed> (admin)
 *   /omni suit cast <slot 1-5>            (admin, yourself)
 *   /omni suit reload <player> <dust 0-64> (admin)
 *   /omni admin                           (admin, opens panel:
 *                                          power enable/disable
 *                                          + cooldowns true/false)
 *
 * <power> accepts ONLY the new names: pyreheart, tempest,
 * umbra, titanfist, warden, winterfall, heartwood,
 * soulforge, archeart. Old names/internal ids are
 * rejected here (saved data still uses internal ids).
 * <player> is an online username, tab-completed first,
 * then the value once: /omni power set Steve heartwood.
 *
 * ONE path per command, player FIRST (dev9 tab-complete
 * fix). There is deliberately NO bare-value self shortcut
 * (no "/omni power set soulforge"): Brigadier would read
 * that word as the <player> name too, so tab-complete
 * offered the power names a second time
 * ("... set soulforge soulforge") and the command could
 * never be finished by tabbing. Same for level/
 * awakening/suit set/faceplate/reload. Only
 * trailing [player] stays optional (info, heal unlock,
 * suit info) - nothing follows it, so it cannot clash.
 * Admin = op 2, singleplayer, or creative (same rule as
 * the admin GUI).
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
     * The <player> argument (online username, tab-completed
     * by vanilla EntityArgument) if given, else yourself
     * (only the trailing-[player] commands reach that).
     * A name that is not an online player - e.g. a power
     * name typed in the player slot - gets a clear error
     * showing the old player-first form instead of
     * vanilla's bare "No player was found".
     */
    private static ServerPlayer target(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        try {
            return EntityArgument.getPlayer(ctx, "player");
        } catch (IllegalArgumentException e) {
            // No [player] typed: yourself, or a clear error
            // from the server console.
            if (ctx.getSource().getEntity() instanceof ServerPlayer self) {
                return self;
            }
            throw new com.mojang.brigadier.exceptions
                    .SimpleCommandExceptionType(Component.literal(
                            "[Omni] Add a player name, e.g. "
                            + "/omni power set Steve heartwood"))
                    .create();
        } catch (CommandSyntaxException e) {
            throw new com.mojang.brigadier.exceptions
                    .SimpleCommandExceptionType(Component.literal(
                            "[Omni] That is not an online player. "
                            + "Player name first, then the value, "
                            + "e.g. /omni power set Steve heartwood"))
                    .create();
        }
    }

    /**
     * New power names ONLY in tab-complete (v3.6.4), each
     * once, filtered by what was typed. SharedSuggestion-
     * Provider.suggest does the prefix filtering - calling
     * builder.suggest(name) for every name (the old code)
     * offered the full list again whatever was typed.
     */
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<
            CommandSourceStack, String> powerArgNode() {
        return Commands.argument("power", StringArgumentType.word())
                .suggests((ctx, b) -> net.minecraft.commands
                        .SharedSuggestionProvider.suggest(
                                Powers.COMMAND_NAMES.keySet(), b));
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
            {"/omni info [player]", "power, level, heal quest"},
            {"/omni power set Steve heartwood", "set Steve's Main Power (admin)"},
            {"/omni level set Steve 30", "set Steve's level (admin)"},
            {"/omni heal unlock Steve", "unlock healing for Steve (admin)"},
            {"/omni awakening force Steve", "force Steve's awakening, random enabled power (admin)"},
            {"/omni awakening force Steve heartwood", "force a specific power, bypasses disabled (admin)"},
            {"/omni suit set Steve skin03", "create/update a built suit + lock it in, worn in Battle (admin test)"},
            {"/omni suit set Steve none", "remove Steve's locked built suit (admin)"},
            {"/omni suit info Steve", "Steve's built suits, locked suit, Power, faceplate (admin)"},
            {"/omni suit faceplate Steve open", "open/close suit faceplate (admin)"},
            {"/omni suit cast 1", "cast your suit slot 1-5 ability (admin test)"},
            {"/omni suit reload Steve 16", "reload redstone dust (0 empties, max 64) (admin, stage 1 test)"},
            {"/omni admin", "admin panel: power enable/disable + cooldowns true/false (admin)"},
        };
        for (String[] l : lines) {
            src.sendSuccess(() -> helpLine(l[0], l[1]), false);
        }
        src.sendSuccess(() -> Component.literal(
                "  Powers: " + powerNames())
                .withStyle(ChatFormatting.DARK_GRAY), false);
        src.sendSuccess(() -> Component.literal(
                "  Stats (K): Strength · Speed · Stamina · Power · HP")
                .withStyle(ChatFormatting.DARK_GRAY), false);
        src.sendSuccess(() -> Component.literal(
                "  Keys (defaults, rebindable in Controls): R cast (bare hand) · Z/X/V move · K stats · H hold heal · B battle · Y hidden wheel (worn suit: leave suit / faceplate). Wood Build: double-sneak = change piece. Suit flight: double-jump fly/land · hold Sprint key = boost toward aim · hold Sneak key = descend/land (your bindings show on the flight HUD).")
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
                    + (power != null ? power.displayName()
                            + " (all moves unlocked)"
                            : "none - survive near death to awaken"))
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
            src.sendSuccess(() -> Component.literal(
                    "  Strength " + data.statStrength
                            + " · Speed " + data.statSpeed
                            + " · Stamina " + data.statStamina
                            + " · Power " + data.statPower
                            + " · HP " + data.statHp)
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
        // Dev47: self-grant = screen name only, clean chat.
        if (ctx.getSource().getEntity() == p) return 1;
        return ok(ctx, p.getGameProfile().getName()
                + "'s Main Power is now " + power.displayName() + ".");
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
        if (ctx.getSource().getEntity() == p) return 1;
        return ok(ctx, p.getGameProfile().getName()
                + " awakened " + power.displayName() + " (forced).");
    }

    /** Suit design ids + none in tab-complete, once each,
     *  prefix-filtered (armor stage 1). */
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<
            CommandSourceStack, String> suitArgNode() {
        return Commands.argument("design", StringArgumentType.word())
                .suggests((ctx, b) -> {
                    var names = new java.util.ArrayList<String>();
                    for (var d : com.omni.power.armor.SuitDesign.KEPT) {
                        names.add(d.id);
                    }
                    names.add("none");
                    return net.minecraft.commands
                            .SharedSuggestionProvider.suggest(names, b);
                });
    }

    private static String suitNames() {
        var names = new java.util.ArrayList<String>();
        for (var d : com.omni.power.armor.SuitDesign.KEPT) {
            names.add(d.id);
        }
        return String.join(", ", names);
    }

    /**
     * /omni suit set <player> <design|none> (admin test
     * equip, dev8): creates/updates a built suit of that
     * design (universal slots, 16 dust) and locks it in;
     * none removes the locked built suit. Real suits come
     * from the Workshop. Worn in Battle (B), folds in Normal.
     * Admin = op2/SP/creative like the rest.
     */
    private static int suitSet(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        String name = StringArgumentType.getString(ctx, "design");
        if (name.equalsIgnoreCase("none")) {
            com.omni.power.armor.SuitLogic.setSuit(p, null);
            return ok(ctx, p.getGameProfile().getName()
                    + "'s locked suit removed.");
        }
        var design = com.omni.power.armor.SuitDesign.byId(name);
        if (design == null) {
            return err(ctx, "Unknown suit '" + name
                    + "'. Suits: " + suitNames() + ", none");
        }
        com.omni.power.armor.SuitLogic.setSuit(p, design);
        return ok(ctx, p.getGameProfile().getName() + " locked in "
                + design.displayName + " ("
                + design.neutralSubtitle()
                + "). Press B for Battle mode to wear it.");
    }

    private static int suitInfo(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        OmniCapability.get(p).ifPresent(data -> {
            com.omni.power.armor.SuitWorkshop.storeWorn(data);
            var design = com.omni.power.armor.SuitDesign.byId(
                    data.lockedSuit);
            var src = ctx.getSource();
            // Built suits list (Workshop stage 2).
            src.sendSuccess(() -> tag().append(Component.literal(
                    p.getGameProfile().getName() + " · built suits: "
                            + data.builtSuits.size()
                            + (data.lockedSuitId.isEmpty()
                                    ? " · none locked"
                                    : " · locked "
                                            + data.lockedSuitId))
                    .withStyle(ChatFormatting.WHITE,
                            ChatFormatting.BOLD)), false);
            for (var suit : data.builtSuits) {
                src.sendSuccess(() -> Component.literal(
                        "  " + (suit.id.equals(data.lockedSuitId)
                                ? "[LOCKED] " : "")
                                + suit.displayName() + " ("
                                + suit.designId + ") · "
                                + suit.dustCount() + "/64 dust"
                                + " · condition "
                                + suit.conditionPercent() + "% ("
                                + Math.round(suit.hp) + "/"
                                + Math.round(suit.maxHp) + ")"
                                + (suit.charge > 0
                                        ? " · charge "
                                                + Math.round(suit.charge)
                                        : "")
                                + (suit.creatorName.isEmpty() ? ""
                                        : " · built by "
                                                + suit.creatorName))
                        .withStyle(ChatFormatting.GRAY), false);
            }
            if (design == null) {
                src.sendSuccess(() -> Component.literal(
                        "  No locked suit. /omni suit set "
                                + p.getGameProfile().getName()
                                + " <design> or build one in the Workshop.")
                        .withStyle(ChatFormatting.GRAY), false);
                return;
            }
            src.sendSuccess(() -> tag().append(Component.literal(
                    p.getGameProfile().getName() + " \u00b7 "
                            + design.displayName + " ("
                            + design.material + ") \u00b7 "
                            + (data.isSuitWorn() ? "WORN (Battle)"
                                    : data.suitStowed
                                            ? "stowed (power switch)"
                                            : "locked, not worn")
                            + " \u00b7 faceplate "
                            + (data.faceplateOpen ? "open" : "closed")
                            + " \u00b7 Power "
                            + Math.round(data.suitPower)
                            + " (" + com.omni.power.armor.SuitDesign
                                    .dustCount(data.suitPower)
                            + " dust) \u00b7 charge "
                            + Math.round(data.suitCharge)
                            + (data.suitCreatorName == null
                                    || data.suitCreatorName.isEmpty()
                                    ? ""
                                    : " \u00b7 built by "
                                            + data.suitCreatorName)
                            + (data.isSuitDead() ? " DEAD" : ""))
                    .withStyle(ChatFormatting.WHITE,
                            ChatFormatting.BOLD)), false);
            src.sendSuccess(() -> Component.literal(
                    "  No design passive (material stats only)"
                            + "  Stats A/S/F/Fp: " + design.armorBias
                            + "/" + design.speedBias + "/"
                            + design.flightBias + "/"
                            + design.firepowerBias)
                    .withStyle(ChatFormatting.GRAY), false);
            var slotLine = new StringBuilder("  Slots:");
            for (int i = 0; i < 5; i++) {
                var f = com.omni.power.armor.SuitAbility
                        .forSlot(i);
                slotLine.append(" [").append(i + 1).append("] ")
                        .append(f == null ? "empty" : f.displayName);
            }
            src.sendSuccess(() -> Component.literal(slotLine.toString())
                    .withStyle(ChatFormatting.GRAY), false);
        });
        return 1;
    }

    private static int suitFaceplate(
            CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        String state = StringArgumentType.getString(ctx, "state");
        if (!state.equalsIgnoreCase("open")
                && !state.equalsIgnoreCase("closed")) {
            return err(ctx, "Faceplate state is open or closed.");
        }
        boolean open = state.equalsIgnoreCase("open");
        if (!com.omni.power.armor.SuitLogic.setFaceplate(p, open)) {
            return err(ctx, p.getGameProfile().getName()
                    + " has no locked suit.");
        }
        return ok(ctx, p.getGameProfile().getName()
                + "'s faceplate is now " + (open ? "open" : "closed")
                + ".");
    }

    /** Faceplate open/closed in tab-complete, prefix-filtered. */
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<
            CommandSourceStack, String> faceplateArgNode() {
        return Commands.argument("state", StringArgumentType.word())
                .suggests((ctx, b) -> net.minecraft.commands
                        .SharedSuggestionProvider.suggest(
                                java.util.List.of("open", "closed"), b));
    }

    /**
     * /omni suit cast <slot 1-5> - cast YOUR universal suit
     * ability (slots 1-3; 4-5 are empty no-ops).
     */
    private static int suitCast(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getEntity()
                instanceof ServerPlayer player)) {
            return err(ctx, "Suit cast needs a player - run it in game.");
        }
        int slot = IntegerArgumentType.getInteger(ctx, "slot") - 1;
        var result = com.omni.power.armor.SuitAbilities.cast(player, slot);
        return switch (result) {
            case CAST -> ok(ctx, "Suit slot " + (slot + 1) + " cast.");
            case CHARGING -> ok(ctx, "Twin Repulsor charging - "
                    + "release cast to fire (auto-fires at "
                    + "full hold).");
            case EMPTY_SLOT -> ok(ctx, "Slot " + (slot + 1)
                    + " is empty - nothing happens, no Power spent.");
            case NOT_WORN -> err(ctx,
                    "No suit worn. Lock one with /omni suit set, "
                            + "then press B for Battle mode.");
            case ON_COOLDOWN -> err(ctx, "Ability on cooldown.");
            case NOT_ENOUGH_POWER -> err(ctx, "Not enough suit Power.");
            case BAD_SLOT -> err(ctx, "Slot must be 1-5.");
        };
    }

    /**
     * /omni suit reload <player> <dust 0-64> - stage-1
     * Workshop stand-in for reloading the chest slot-3
     * redstone stack (1 dust = 100 Power, block = 9 dust,
     * adds capped at 64; 0 empties for dead-suit testing).
     */
    private static int suitReload(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        ServerPlayer p = target(ctx);
        int dust = IntegerArgumentType.getInteger(ctx, "dust");
        int total = com.omni.power.armor.SuitLogic.reloadDust(p, dust);
        if (total < 0) {
            return err(ctx, p.getGameProfile().getName()
                    + " has no locked suit.");
        }
        return ok(ctx, p.getGameProfile().getName() + " suit Power: "
                + total + " dust"
                + (total == 0 ? " (DEAD suit - press B to exit)" : "")
                + ".");
    }

    // ---------- tree: essentials only, ONE path each ----------
    // Old style, player first: /omni power set Steve heartwood
    // Tab-complete walks username -> value, each offered once.
    // No bare-value self shortcut beside the <player> branch:
    // that ambiguity is what repeated the suggestions (the
    // value word also parsed as a player name, so the value
    // list was offered again after it). Group literals run
    // help so an unfinished command shows the forms instead
    // of a red syntax error; that adds no suggestions.
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<
            CommandSourceStack, net.minecraft.commands.arguments
                    .selector.EntitySelector> playerArgNode() {
        return Commands.argument("player", EntityArgument.player());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("omni")
                .executes(OmniCommands::help)
                .then(Commands.literal("help")
                        .executes(OmniCommands::help))
                .then(Commands.literal("info")
                        .executes(OmniCommands::info)
                        .then(playerArgNode()
                                .executes(OmniCommands::info)))
                .then(Commands.literal("power")
                        .requires(OmniCommands::canUse)
                        .executes(OmniCommands::help)
                        .then(Commands.literal("set")
                                .executes(OmniCommands::help)
                                .then(playerArgNode()
                                        .executes(OmniCommands::help)
                                        .then(powerArgNode()
                                                .executes(OmniCommands::powerSet)))))
                .then(Commands.literal("level")
                        .requires(OmniCommands::canUse)
                        .executes(OmniCommands::help)
                        .then(Commands.literal("set")
                                .executes(OmniCommands::help)
                                .then(playerArgNode()
                                        .executes(OmniCommands::help)
                                        .then(Commands.argument("amount",
                                                IntegerArgumentType.integer(0, 999))
                                                .executes(OmniCommands::levelSet)))))
                .then(Commands.literal("heal")
                        .requires(OmniCommands::canUse)
                        .executes(OmniCommands::help)
                        .then(Commands.literal("unlock")
                                .executes(OmniCommands::healUnlock)
                                .then(playerArgNode()
                                        .executes(OmniCommands::healUnlock))))
                .then(Commands.literal("awakening")
                        .requires(OmniCommands::canUse)
                        .executes(OmniCommands::help)
                        .then(Commands.literal("force")
                                .executes(OmniCommands::help)
                                .then(playerArgNode()
                                        .executes(OmniCommands::awakeningForce)
                                        .then(powerArgNode()
                                                .executes(OmniCommands::awakeningForce)))))
                .then(Commands.literal("suit")
                        .requires(OmniCommands::canUse)
                        .executes(OmniCommands::help)
                        .then(Commands.literal("set")
                                .executes(OmniCommands::help)
                                .then(playerArgNode()
                                        .executes(OmniCommands::help)
                                        .then(suitArgNode()
                                                .executes(OmniCommands::suitSet))))
                        .then(Commands.literal("info")
                                .executes(OmniCommands::suitInfo)
                                .then(playerArgNode()
                                        .executes(OmniCommands::suitInfo)))
                        .then(Commands.literal("faceplate")
                                .executes(OmniCommands::help)
                                .then(playerArgNode()
                                        .executes(OmniCommands::help)
                                        .then(faceplateArgNode()
                                                .executes(OmniCommands::suitFaceplate))))
                        .then(Commands.literal("cast")
                                .executes(OmniCommands::help)
                                .then(Commands.argument("slot",
                                        IntegerArgumentType.integer(1, 5))
                                        .executes(OmniCommands::suitCast)))
                        .then(Commands.literal("reload")
                                .executes(OmniCommands::help)
                                .then(playerArgNode()
                                        .executes(OmniCommands::help)
                                        .then(Commands.argument("dust",
                                                IntegerArgumentType.integer(0, 64))
                                                .executes(OmniCommands::suitReload)))))
                .then(Commands.literal("admin")
                        .requires(OmniCommands::canUse)
                        .executes(OmniCommands::adminGui)));
    }
}
