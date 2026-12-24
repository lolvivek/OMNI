package com.omni.client;

import com.omni.capability.OmniData;
import com.omni.event.AdminLogic;
import com.omni.network.AdminActionPacket;
import com.omni.network.ModNetwork;
import com.omni.network.OpenAdminPacket;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.UUID;

/**
 * Admin GUI (v3.6.4): /omni admin [player]. Everything
 * that used to be messy subcommands lives here - power,
 * mastery, level, stat points/respec, heal, awakening,
 * battle mode, stamina, cooldowns, cleanup, reset.
 * Shows a server snapshot of the TARGET; every click is
 * re-validated server-side (AdminLogic). CLIENT ONLY.
 */
public class AdminScreen extends Screen {
    private UUID targetId;
    private String targetName;
    private final OmniData data = new OmniData();
    private List<String> onlineNames;
    private boolean resetArmed = false;

    private AdminScreen(OpenAdminPacket p) {
        super(Component.literal("Omni Admin"));
        apply(p);
    }

    private void apply(OpenAdminPacket p) {
        targetId = p.targetId;
        targetName = p.targetName;
        data.deserializeNBT(p.tag);
        onlineNames = p.onlineNames.isEmpty()
                ? List.of(targetName)
                : List.of(p.onlineNames.split("\n"));
    }

    /** Open fresh, or refresh the snapshot if already open. */
    public static void openOrUpdate(OpenAdminPacket p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AdminScreen screen) {
            screen.apply(p);
            screen.resetArmed = false;
            screen.rebuild();
        } else {
            mc.setScreen(new AdminScreen(p));
        }
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private void send(int action, int value, String text) {
        ModNetwork.CHANNEL.sendToServer(
                new AdminActionPacket(targetId, action, value, text));
    }

    private Button btn(int x, int y, int w, int h, String label,
                       Runnable onClick) {
        Button b = Button.builder(Component.literal(label),
                button -> onClick.run()).bounds(x, y, w, h).build();
        addRenderableWidget(b);
        return b;
    }

    // Layout (recomputed in init, shared with render labels)
    private int px, py, pw, ph;

    @Override
    protected void init() {
        pw = Math.min(396, width - 12);
        ph = Math.min(262, height - 12);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int inner = px + 8;
        int innerW = pw - 16;

        // Header: target selector [<] name [>] + close.
        int selW = 118;
        int selX = px + pw - 8 - selW - 22;
        Button prev = btn(selX, py + 5, 18, 16, "<",
                () -> cycleTarget(-1));
        Button next = btn(selX + selW - 18, py + 5, 18, 16, ">",
                () -> cycleTarget(1));
        prev.active = next.active = onlineNames.size() > 1;
        btn(px + pw - 26, py + 5, 18, 16, "X", this::onClose);

        // Power grid: 4 x 2, new names only, star = current.
        int gridY = py + 38;
        int colW = (innerW - 6) / 4;
        List<String> names = List.copyOf(Powers.COMMAND_NAMES.keySet());
        for (int i = 0; i < names.size(); i++) {
            String cmd = names.get(i);
            Power power = Powers.byCommandName(cmd);
            boolean current = power != null
                    && power.id().equals(data.powerId);
            int x = inner + (i % 4) * (colW + 2);
            int y = gridY + (i / 4) * 18;
            btn(x, y, colW, 16,
                    (current ? "\u2605 " : "")
                            + cmd.toUpperCase(),
                    () -> send(AdminLogic.SET_POWER, 0, cmd));
        }
        int noneY = gridY + 38;
        btn(inner, noneY, colW, 16,
                (data.powerId.isEmpty() ? "\u2605 " : "") + "NONE",
                () -> send(AdminLogic.SET_POWER, 0, "none"));

        // Adjust rows: Mastery / Level / Stat points.
        int mastery = data.isAwakened()
                ? data.masteryLevel(data.powerId) : 0;
        int rowY = noneY + 22;
        adjustRow(inner, rowY, innerW,
                new int[][]{{-10, mastery - 10}, {-1, mastery - 1},
                        {1, mastery + 1}, {10, mastery + 10}},
                v -> send(AdminLogic.MASTERY_SET, v, ""));
        btn(inner + innerW - 44, rowY, 44, 16, "MAX",
                () -> send(AdminLogic.MASTERY_SET, 100, ""));
        adjustRow(inner, rowY + 20, innerW,
                new int[][]{{-5, data.peakLevel - 5},
                        {-1, data.peakLevel - 1},
                        {1, data.peakLevel + 1},
                        {5, data.peakLevel + 5}},
                v -> send(AdminLogic.LEVEL_SET, v, ""));
        btn(inner + innerW - 44, rowY + 20, 44, 16, "50",
                () -> send(AdminLogic.LEVEL_SET, 50, ""));
        adjustRow(inner, rowY + 40, innerW,
                new int[][]{{-5, -5}, {1, 1}, {5, 5}, {10, 10}},
                v -> send(AdminLogic.POINTS_DELTA, v, ""));
        btn(inner + innerW - 44, rowY + 40, 44, 16, "Respec",
                () -> send(AdminLogic.RESPEC, 0, ""));

        // Action grid: 4 x 2.
        int actY = rowY + 64;
        String[][] actions = {
                {"Heal: " + (data.healUnlocked ? "ON" : "OFF"),
                        "Mode: " + (data.battleMode ? "BATTLE" : "NORMAL"),
                        "Force Awaken", "Refill Stamina"},
                {"Clear Cooldowns", "Cleanup Dupes",
                        resetArmed ? "SURE? RESET" : "Reset Player",
                        "Close"}};
        int[] codes = {AdminLogic.HEAL_TOGGLE,
                AdminLogic.BATTLE_TOGGLE, AdminLogic.AWAKEN_FORCE,
                AdminLogic.STAMINA_REFILL, AdminLogic.COOLDOWN_CLEAR,
                AdminLogic.CLEANUP, -1, -2};
        for (int i = 0; i < 8; i++) {
            int x = inner + (i % 4) * (colW + 2);
            int y = actY + (i / 4) * 18;
            int code = codes[i];
            btn(x, y, colW, 16, actions[i / 4][i % 4], () -> {
                if (code == -2) {
                    onClose();
                } else if (code == -1) {
                    if (resetArmed) {
                        resetArmed = false;
                        send(AdminLogic.RESET, 0, "");
                    } else {
                        resetArmed = true;
                        rebuild();
                    }
                } else {
                    send(code, 0, "");
                }
            });
        }
    }

    /** [-10][-1][+1][+10] style row; label drawn in render. */
    private void adjustRow(int x, int y, int innerW, int[][] steps,
                           java.util.function.IntConsumer sendValue) {
        int bx = x + 118;
        for (int[] step : steps) {
            int delta = step[0];
            int value = step[1];
            btn(bx, y, 34, 16, (delta > 0 ? "+" : "") + delta,
                    () -> sendValue.accept(value));
            bx += 36;
        }
    }

    private void cycleTarget(int dir) {
        int idx = onlineNames.indexOf(targetName);
        if (idx < 0) idx = 0;
        String next = onlineNames.get(Math.floorMod(
                idx + dir, onlineNames.size()));
        if (!next.equals(targetName)) {
            send(AdminLogic.SWITCH_TARGET, 0, next);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY,
                       float partialTick) {
        renderBackground(g);
        // Panel
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, 0xFF3A3A44);
        g.fill(px, py, px + pw, py + ph, 0xF014141B);
        int inner = px + 8;
        Power power = Powers.byId(data.powerId);
        int accent = power != null
                ? 0xFF000000 | power.color() : 0xFFFFC94D;
        g.fill(px, py + 25, px + pw, py + 26, accent);

        g.drawString(font, "OMNI ADMIN", inner, py + 9,
                0xFFFFC94D, true);
        // Target name centred in the selector.
        int selW = 118;
        int selX = px + pw - 8 - selW - 22;
        String label = targetName;
        g.drawString(font, label,
                selX + (selW - font.width(label)) / 2, py + 9,
                0xFFFFFFFF, true);

        g.drawString(font, "Main Power", inner, py + 29,
                0xFFAAAAAA, true);
        int gridY = py + 38;
        int noneY = gridY + 38;
        String info = power != null
                ? power.displayName() + "  Mastery "
                        + data.masteryLevel(power.id()) + "/100"
                : "No Main Power - survive near death to awaken";
        g.drawString(font, info, inner + (pw - 16 - 6) / 4 + 8,
                noneY + 4, accent, true);

        int rowY = noneY + 22;
        int mastery = data.isAwakened()
                ? data.masteryLevel(data.powerId) : 0;
        g.drawString(font, "Mastery: " + mastery, inner, rowY + 4,
                0xFFFFFFFF, true);
        g.drawString(font, "Level: " + data.peakLevel, inner,
                rowY + 24, 0xFFFFFFFF, true);
        g.drawString(font, "Points: " + data.statPoints
                        + " (spent " + data.spentStatPoints() + ")",
                inner, rowY + 44, 0xFFFFFFFF, true);

        // Footer: awakening / heal quest state.
        int footY = py + ph - 14;
        String foot = "Awakening attempts " + data.awakeningAttempts
                + (data.awakeningForceNext ? " - FORCED next" : "")
                + "  ·  Heal " + (data.healUnlocked ? "unlocked"
                        : data.witchKills + "/"
                                + OmniData.HEAL_WITCHES_NEEDED + " witches, "
                                + data.golemKills + "/"
                                + OmniData.HEAL_GOLEMS_NEEDED + " golems")
                + "  ·  Stamina " + Math.round(data.stamina)
                + "/" + (int) data.maxStamina();
        g.drawString(font, foot, inner, footY, 0xFF888888, true);

        super.render(g, mouseX, mouseY, partialTick);
    }
}
