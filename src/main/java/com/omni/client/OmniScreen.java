package com.omni.client;

import com.omni.capability.OmniData;
import com.omni.network.ClearWoodBuildPacket;
import com.omni.network.ModNetwork;
import com.omni.network.RepairGroundPacket;
import com.omni.network.SpendStatPacket;
import com.omni.power.Ability;
import com.omni.power.OriginStories;
import com.omni.power.Passives;
import com.omni.power.Power;
import com.omni.power.Powers;
import com.omni.power.armor.SuitAbility;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * K screen (v3.3.0 clean redesign): one responsive dark
 * panel that fits any GUI scale - header (power, tier,
 * level, tabs), left column = stat points + 5 universal
 * stat rows (Strength/Speed/Stamina/Power/HP)
 * with [-][+] buttons + HP/heal summary, right column =
 * tier/level bars + 5 move rows (icon, name, cost).
 * Short-text rule (dev12): hover = 2 short lines max;
 * full detail behind "?" icons. No overlap: fixed row
 * heights, text clipped to columns.
 */
public class OmniScreen extends Screen {
    private static final int BG = 0xF214141C;
    private static final int HEADER = 0xFF1D1D2A;
    private static final int ROW = 0xFF1A1A26;
    private static final int ROW_HOVER = 0xFF26263A;
    private static final int BORDER = 0xFF3A3A4E;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int SOFT = 0xFFB8B8CC;
    private static final int FAINT = 0xFF9A9AB2;
    private static final int GOLD = AbilityOutline.ULTIMATE_GOLD;

    private int page = 0; // 0 stats, 1 origin
    private int originScroll = 0; // Origin page scroll px
    private final List<Button> plusButtons = new ArrayList<>();
    private final List<Button> minusButtons = new ArrayList<>();
    private Button statsTab, passivesTab, respecButton;
    private Button workshopButton;
    private Button clearBuildsButton;
    private Button repairButton;
    private boolean clearArmed = false;
    private long clearArmedAtMs = 0;
    private int nearbyCache = 0;
    private long nearbyCacheAtMs = 0;
    private Button undoButton, redoButton;
    private boolean respecArmed = false;
    // Session undo/redo history for stat +/- (survives
    // closing/reopening K, cleared by respec). Each entry
    // is {statId, delta} where delta +1 = added, -1 = refunded.
    private static final java.util.Deque<int[]> UNDO =
            new java.util.ArrayDeque<>();
    private static final java.util.Deque<int[]> REDO =
            new java.util.ArrayDeque<>();

    private static void sendStatChange(int stat, int delta,
                                       boolean record) {
        ModNetwork.CHANNEL.sendToServer(new SpendStatPacket(
                delta > 0 ? stat : stat + 10));
        if (record) {
            UNDO.push(new int[]{stat, delta});
            REDO.clear();
        }
    }

    public OmniScreen() {
        super(Component.literal("Omni"));
    }

    private int panelW() { return Math.min(420, width - 8); }
    private int panelH() { return Math.min(252, height - 8); }
    private int panelX() { return (width - panelW()) / 2; }
    private int panelY() { return (height - panelH()) / 2; }
    private int leftW() {
        return Math.max(132, Math.min(196, panelW() * 46 / 100));
    }
    // Responsive metrics: GUI scale 4 on 720p gives ~180px
    // gui height, so header/rows/footer all compact down.
    // Nothing overlaps at any scale 1-4.
    private boolean tiny() { return panelH() < 200; }
    private boolean compact() { return panelH() < 240; }
    private int headerH() { return tiny() ? 30 : compact() ? 34 : 36; }
    private int statRowH() { return tiny() ? 18 : compact() ? 22 : 24; }
    private int statsTop() {
        return panelY() + headerH() + (tiny() ? 16 : compact() ? 28 : 36);
    }
    /** 5 universal stats in display order = stat id order
     *  (0 Strength, 1 Speed, 2 Stamina, 3 Power, 4 HP). */
    private static final int STAT_COUNT = 5;
    private int statRowY(int i) { return statsTop() + i * statRowH(); }

    @Override
    protected void init() {
        plusButtons.clear();
        minusButtons.clear();
        int px = panelX(), py = panelY();
        int btn = tiny() ? 13 : 15;
        for (int i = 0; i < STAT_COUNT; i++) {
            final int stat = i;
            int y = statRowY(i) + (statRowH() - btn) / 2 - 1;
            Button minus = Button.builder(Component.literal("-"),
                            b -> sendStatChange(stat, -1, true))
                    .bounds(px + leftW() - 10 - btn * 2 - 2, y, btn, btn)
                    .build();
            Button plus = Button.builder(Component.literal("+"),
                            b -> sendStatChange(stat, 1, true))
                    .bounds(px + leftW() - 10 - btn, y, btn, btn)
                    .build();
            minusButtons.add(minus);
            plusButtons.add(plus);
            addRenderableWidget(minus);
            addRenderableWidget(plus);
        }
        // Undo / Redo arrows, top of the stats column.
        int arrowY = py + headerH() + 2;
        undoButton = Button.builder(Component.literal("\u2190"),
                        b -> {
                            if (UNDO.isEmpty()) return;
                            int[] a = UNDO.pop();
                            sendStatChange(a[0], -a[1], false);
                            REDO.push(a);
                        })
                .bounds(px + leftW() - 46, arrowY, 17, 13).build();
        redoButton = Button.builder(Component.literal("\u2192"),
                        b -> {
                            if (REDO.isEmpty()) return;
                            int[] a = REDO.pop();
                            sendStatChange(a[0], a[1], false);
                            UNDO.push(a);
                        })
                .bounds(px + leftW() - 27, arrowY, 17, 13).build();
        addRenderableWidget(undoButton);
        addRenderableWidget(redoButton);
        int tabW = panelW() < 340 ? 50 : 66;
        statsTab = Button.builder(Component.literal("Stats"),
                        btn2 -> page = 0)
                .bounds(px + panelW() - tabW * 2 - 14,
                        py + (headerH() - 18) / 2, tabW, 18).build();
        passivesTab = Button.builder(Component.literal("Origin"),
                        btn2 -> page = 1)
                .bounds(px + panelW() - tabW - 8,
                        py + (headerH() - 18) / 2, tabW, 18).build();
        addRenderableWidget(statsTab);
        addRenderableWidget(passivesTab);
        respecButton = Button.builder(Component.literal("Free Respec"),
                        btn2 -> {
                            if (!respecArmed) {
                                respecArmed = true;
                                btn2.setMessage(Component.literal("Sure? Click again"));
                            } else {
                                respecArmed = false;
                                btn2.setMessage(Component.literal("Free Respec"));
                                UNDO.clear();
                                REDO.clear();
                                ModNetwork.CHANNEL.sendToServer(
                                        new SpendStatPacket(9)); // respec
                            }
                        })
                .bounds(px + 8, py + panelH() - 20, 92, 16).build();
        addRenderableWidget(respecButton);
        // Workshop (dev8): ARCHEART opens the suit Workshop;
        // every other power sees it locked with the reason.
        workshopButton = Button.builder(
                        Component.literal("WORKSHOP"),
                        btn2 -> net.minecraft.client.Minecraft
                                .getInstance()
                                .setScreen(new WorkshopScreen()))
                .bounds(px + panelW() - 126, py + panelH() - 20,
                        118, 16).build();
        addRenderableWidget(workshopButton);
        // Clear my builds (dev9): HEARTWOOD only, takes the
        // Workshop slot (locked for them anyway) so layout
        // never overlaps at any GUI scale. Two-click confirm
        // like respec; label shows radius + nearby count.
        // The packet carries no values - server validates
        // power, radius and ownership (own pieces only).
        clearBuildsButton = Button.builder(
                        Component.literal("Clear my builds"),
                        btn2 -> {
                            if (!clearArmed) {
                                clearArmed = true;
                                clearArmedAtMs =
                                        System.currentTimeMillis();
                            } else {
                                clearArmed = false;
                                ModNetwork.CHANNEL.sendToServer(
                                        new ClearWoodBuildPacket());
                            }
                        })
                .bounds(px + panelW() - 126, py + panelH() - 20,
                        118, 16).build();
        addRenderableWidget(clearBuildsButton);
        // Repair ground (dev9): TITANFIST only, same slot
        // (Workshop is locked for them anyway). One click,
        // screen closes so they SEE the ground come back;
        // the packet carries no values - server validates
        // power, radius, stamina and cooldown.
        repairButton = Button.builder(
                        Component.literal("Repair ground"),
                        btn2 -> {
                            ModNetwork.CHANNEL.sendToServer(
                                    new RepairGroundPacket());
                            net.minecraft.client.Minecraft
                                    .getInstance().setScreen(null);
                        })
                .bounds(px + panelW() - 126, py + panelH() - 20,
                        118, 16).build();
        addRenderableWidget(repairButton);
    }

    /** Own Wood Build pieces within clear radius, from the
     *  synced ownership list + local player position (the
     *  server recounts authoritatively on confirm). */
    private int nearbyBuildCount(OmniData d) {
        long now = System.currentTimeMillis();
        if (now - nearbyCacheAtMs < 250) return nearbyCache;
        nearbyCacheAtMs = now;
        var player = net.minecraft.client.Minecraft
                .getInstance().player;
        if (player == null) {
            nearbyCache = 0;
            return 0;
        }
        nearbyCache = com.omni.power.WoodBuild.countNearby(
                d.buildPieces,
                player.level().dimension().location().toString(),
                player.position().add(0, 1.0, 0));
        return nearbyCache;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY,
                       float partialTick) {
        renderBackground(g);
        OmniData d = ClientData.DATA;
        int px = panelX(), py = panelY(), pw = panelW(), ph = panelH();
        Power power = d.isAwakened() ? Powers.byId(d.powerId) : null;
        int accent = power != null ? 0xFF000000 | power.color() : GOLD;

        // Panel + header
        g.fill(px, py, px + pw, py + ph, BG);
        g.fill(px, py, px + pw, py + headerH(), HEADER);
        g.fill(px, py + headerH(), px + pw, py + headerH() + 1, accent);
        border(g, px, py, pw, ph, BORDER);
        if (power != null) {
            int icon = headerH() - 8;
            g.blit(new ResourceLocation("omni",
                            "textures/gui/power/" + power.id() + ".png"),
                    px + 8, py + 4, icon, icon, 0f, 0f, 64, 64, 64, 64);
            int headTextW = pw - (icon + 20) - 150;
            g.drawString(font, clip(power.displayName(), headTextW),
                    px + icon + 14, py + 5, TEXT, true);
            g.drawString(font, clip("Lv "
                            + d.peakLevel
                            + (d.battleMode ? " · BATTLE" : " · Normal"),
                            headTextW),
                    px + icon + 14, py + headerH() - 13, SOFT, true);
        } else {
            g.drawString(font, "No Main Power yet", px + 12, py + 5,
                    TEXT, true);
            g.drawString(font, "Survive near death to awaken",
                    px + 12, py + headerH() - 13, SOFT, true);
        }

        List<Component> tooltip = page == 0
                ? renderStatsPage(g, d, power, accent, mouseX, mouseY)
                : renderOriginPage(g, d, power, accent, mouseX, mouseY);

        for (int i = 0; i < plusButtons.size(); i++) {
            int stat = i;
            Button b = plusButtons.get(i);
            b.visible = page == 0;
            b.active = d.statPoints > 0
                    && d.statValue(stat) < OmniData.STAT_CAPS[stat];
            Button m = minusButtons.get(i);
            m.visible = page == 0;
            m.active = d.statValue(stat) > 0;
        }
        if (undoButton != null) {
            undoButton.visible = page == 0;
            undoButton.active = !UNDO.isEmpty();
            redoButton.visible = page == 0;
            redoButton.active = !REDO.isEmpty();
        }
        if (respecButton != null) {
            respecButton.visible = page == 0;
            respecButton.active = d.spentStatPoints() > 0;
        }
        statsTab.active = page != 0;
        passivesTab.active = page != 1;
        boolean heartwood = "wood".equals(d.powerId);
        boolean titanfist = "stonefist".equals(d.powerId);
        if (clearBuildsButton != null) {
            // HEARTWOOD only: every other power never sees it.
            clearBuildsButton.visible = heartwood && page == 0;
            if (heartwood) {
                int nearby = nearbyBuildCount(d);
                if (clearArmed && (nearby == 0
                        || System.currentTimeMillis()
                                - clearArmedAtMs > 5000)) {
                    clearArmed = false; // confirm expires
                }
                clearBuildsButton.active = nearby > 0;
                clearBuildsButton.setMessage(Component.literal(
                        clearArmed
                                ? "Sure? Remove " + nearby + " pieces"
                                : "Clear my builds \u00b7 "
                                        + (int) com.omni.power
                                                .WoodBuild.CLEAR_RADIUS
                                        + "m (" + nearby + ")"));
                if (clearBuildsButton.isHovered()) {
                    tooltip = HelpTip.lines(clearArmed
                            ? "Click again: remove "
                                    + nearby + " pieces"
                            : "Remove your builds · "
                                    + (int) com.omni.power
                                            .WoodBuild
                                            .CLEAR_RADIUS
                                    + "m",
                            "Half stamina back each");
                }
            }
        }
        if (repairButton != null) {
            // TITANFIST only: every other power never sees it.
            repairButton.visible = titanfist && page == 0;
            if (titanfist) {
                var mc = net.minecraft.client.Minecraft
                        .getInstance();
                long now = mc.level != null
                        ? mc.level.getGameTime() : 0;
                long wait = d.groundRepairCooldownEnd - now;
                repairButton.active = wait <= 0;
                repairButton.setMessage(Component.literal(
                        wait > 0
                                ? "Repair ready in "
                                        + ((wait + 19) / 20) + "s"
                                : "Repair ground \u00b7 "
                                        + (int) com.omni.power
                                                .GroundRepair.RADIUS
                                        + "m"));
                if (repairButton.isHovered()) {
                    tooltip = HelpTip.lines(
                            "Fix destroyed ground · "
                                    + (int) com.omni.power
                                            .GroundRepair.RADIUS
                                    + "m",
                            "Cost "
                                    + (int) com.omni.power
                                            .GroundRepair
                                            .STAMINA_BASE
                                    + "+ stamina · "
                                    + (com.omni.power.GroundRepair
                                            .COOLDOWN_TICKS / 20)
                                    + "s cooldown");
                }
            }
        }
        if (workshopButton != null) {
            boolean archeart = "archeart".equals(d.powerId);
            // Dev22: Workshop button ONLY in ARCHEART menu.
            workshopButton.visible = archeart && page == 0;
            workshopButton.active = archeart;
            workshopButton.setMessage(
                    Component.literal("WORKSHOP"));
            if (page == 0 && archeart && workshopButton.isHovered()) {
                tooltip = HelpTip.lines(
                        "Build and lock in suits");
            }
        }
        if (respecButton != null && page == 0
                && respecButton.isHovered()) {
            tooltip = HelpTip.lines("Reset stat points",
                    "Free · click twice");
        }
        // "?" beside the bottom-right action: the detail
        // behind its short hover. Only where it fits clear
        // of the respec button.
        if (page == 0 && pw >= 300 && (heartwood || titanfist
                || "archeart".equals(d.powerId))) {
            boolean archeart = "archeart".equals(d.powerId);
            List<Component> detail = heartwood
                    ? HelpTip.detail("Clear my builds",
                            "Removes only Wood Build"
                                    + " pieces you built,"
                                    + " within "
                                    + (int) com.omni.power
                                            .WoodBuild
                                            .CLEAR_RADIUS
                                    + " blocks.",
                            "Natural blocks and other"
                                    + " players' builds are"
                                    + " never touched.",
                            "Half stamina back per"
                                    + " piece, like"
                                    + " dismantle.")
                    : titanfist
                            ? HelpTip.detail("Repair ground",
                                    "Restores ground"
                                            + " destroyed by"
                                            + " Omni abilities,"
                                            + " within "
                                            + (int) com.omni.power
                                                    .GroundRepair
                                                    .RADIUS
                                            + " blocks.",
                                    "Blocks return as"
                                            + " their original"
                                            + " type, any"
                                            + " material.",
                                    "Ores and valuables"
                                            + " return as plain"
                                            + " rock. Chests and"
                                            + " bedrock never"
                                            + " return.")
                            : HelpTip.detail("Workshop",
                                    archeart
                                            ? "Build suits from"
                                                    + " armor and"
                                                    + " items,"
                                                    + " lock one"
                                                    + " in."
                                            : "The Workshop"
                                                    + " belongs to"
                                                    + " ARCHEART,"
                                                    + " the armor"
                                                    + " power.");
            if (HelpTip.drawIcon(g, font, px + pw - 141,
                    py + ph - 18, mouseX, mouseY,
                    GOLD, FAINT)) {
                tooltip = detail;
            }
        }
        super.render(g, mouseX, mouseY, partialTick);
        if (tooltip != null && !tooltip.isEmpty()) {
            renderTooltipClamped(g, tooltip, mouseX, mouseY);
        }
    }

    /** Tooltip that never overlaps off-screen or under
     *  the cursor: wrapped to 220px, flipped left/up at
     *  screen edges, clamped inside the window (dev63). */
    private void renderTooltipClamped(GuiGraphics g,
            List<Component> lines, int mouseX, int mouseY) {
        java.util.List<String> wrapped = new java.util.ArrayList<>();
        for (Component c : lines)
            wrapped.addAll(wrap(c.getString(), 220));
        int w = 0;
        for (String ln : wrapped)
            w = Math.max(w, font.width(ln));
        int bw = w + 12, bh = wrapped.size() * 11 + 10;
        int x = mouseX + 14, y = mouseY - 6;
        if (x + bw > width - 4) x = mouseX - bw - 8;
        if (y + bh > height - 4) y = height - bh - 4;
        x = Math.max(4, Math.min(x, width - bw - 4));
        y = Math.max(4, y);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(x, y, x + bw, y + bh, 0xF0101018);
        border(g, x, y, bw, bh, 0xFF5A5A78);
        int ty = y + 5;
        for (String ln : wrapped) {
            g.drawString(font, ln, x + 6, ty, TEXT, true);
            ty += 11;
        }
        g.pose().popPose();
    }

    private List<Component> renderStatsPage(GuiGraphics g, OmniData d,
                                            Power power, int accent,
                                            int mouseX, int mouseY) {
        int px = panelX(), py = panelY(), pw = panelW(), ph = panelH();
        int lx = px + 12, lw = leftW() - 24;
        int titleY = py + headerH() + 4;
        // ---- left: stats ----
        g.drawString(font, "STATS", lx, titleY, TEXT, true);
        String pts = d.statPoints + " pts";
        g.drawString(font, pts,
                px + leftW() - 52 - font.width(pts), titleY,
                d.statPoints > 0 ? GOLD : FAINT, true);
        // Next stat points progress: short line, clipped to
        // the left column (never into the right panel).
        int need = OmniData.xpForCharLevel(d.charLevel);
        String lvLine = "Lv " + (d.charLevel + 1) + " +2pts ("
                + d.charXp + "/" + need + ")"
;
        List<Component> statTooltip = null;
        if (!tiny()) {
            g.drawString(font, clip(lvLine, leftW() - 20), lx,
                    titleY + 11, SOFT, true);
            int barY = statsTop() - 6;
            g.fill(lx, barY, lx + lw, barY + 3, 0xFF2A2A38);
            g.fill(lx, barY,
                    lx + (int) (lw * Math.min(1f,
                            d.charXp / (float) need)),
                    barY + 3, GOLD);
            if (mouseX >= lx && mouseX < px + leftW() - 8
                    && mouseY >= titleY + 10 && mouseY < titleY + 21) {
                statTooltip = HelpTip.lines(lvLine,
                        "How points work: see ?");
            }
        }
        // Undo/redo tooltips.
        if (undoButton != null && undoButton.isHovered()) {
            statTooltip = HelpTip.lines("Undo stat change");
        }
        if (redoButton != null && redoButton.isHovered()) {
            statTooltip = HelpTip.lines("Redo stat change");
        }
        // "?" beside STATS: points, caps, tiers, extras.
        if (HelpTip.drawIcon(g, font,
                lx + font.width("STATS") + 6, titleY - 1,
                mouseX, mouseY, GOLD, FAINT)) {
            statTooltip = HelpTip.detail("Stat points",
                    "110 points total.",
                    "Caps: 50 each. HP: 80.",
                    "Later points give less.",
                    "Strength: melee, thrown, knockback.",
                    "Speed: move, attack, cast faster.",
                    "Stamina: bigger pool, faster recovery.",
                    "Power: ability damage, stronger healing.",
                    "HP: max health, recovery, healing.");
        }
        // 5 universal stats, ONE short line per row:
        // name + points/cap + main bonus + [-] [+] buttons.
        String[] names = OmniData.STAT_NAMES;
        int[] nameColors = {0xFFE08A3C, 0xFF3CC8C8, 0xFF45C46A,
                0xFF9B5DE5, 0xFFD64545};
        String[] values = {
                "+" + (int) d.strengthBonusPct() + "% melee",
                "+" + (int) d.speedPct() + "% speed",
                (int) d.maxStamina() + " stamina",
                "+" + (int) d.powerStatBonusPct() + "% ability",
                "+" + (int) d.healthStatBonus() + " HP · "
                        + String.format("%.1f", d.hpRegenPerSecond())
                        + "/s"};
        int btn = tiny() ? 13 : 15;
        int textRight = px + leftW() - 14 - btn * 2;
        for (int i = 0; i < STAT_COUNT; i++) {
            int y = statRowY(i);
            boolean hover = mouseX >= px + 8 && mouseX < px + leftW() - 6
                    && mouseY >= y && mouseY < y + statRowH() - 2;
            g.fill(px + 8, y, px + leftW() - 6, y + statRowH() - 2,
                    hover ? ROW_HOVER : ROW);
            g.fill(lx, y + 3, lx + 3, y + statRowH() - 5,
                    nameColors[i]);
            int nameX = lx + 7;
            String label = names[i] + " "
                    + d.statValue(i) + "/" + OmniData.STAT_CAPS[i];
            g.drawString(font, label, nameX, y + 4, TEXT, true);
            int valX = nameX + font.width(label) + 5;
            if (valX < textRight - 18) {
                g.drawString(font, clip(values[i], textRight - valX),
                        valX, y + 4, SOFT, true);
            }
            if (hover) statTooltip = statTooltip(d, i);
        }
        // Footer above the respec button: HP + heal, one or
        // two short lines, never under the button.
        int footY = statRowY(STAT_COUNT - 1) + statRowH() + 3;
        String heal = d.healUnlocked
                ? "heal ~" + String.format("%.1f",
                        d.healRatePerSecond()) + " HP/s ["
                        + ClientSetup.keyName(ClientSetup.HEAL) + "]"
                : "witch " + d.witchKills + "/3, golem "
                        + d.golemKills + "/2";
        if (tiny()) {
            g.drawString(font, clip("N" + (int) d.maxHealth(false)
                            + "/B" + (int) d.maxHealth(true) + " HP · "
                            + heal, leftW() - 20),
                    lx, footY, SOFT, true);
        } else {
            g.drawString(font, clip("Normal " + (int) d.maxHealth(false)
                            + " HP · Battle " + (int) d.maxHealth(true)
                            + " HP", leftW() - 20),
                    lx, footY, SOFT, true);
            g.drawString(font, clip((d.healUnlocked
                            ? "Hold " : "Heal quest: ") + heal,
                            leftW() - 20),
                    lx, footY + 11,
                    d.healUnlocked ? 0xFF55FF88 : FAINT, true);
        }

        // divider
        g.fill(px + leftW(), py + headerH() + 6, px + leftW() + 1, py + ph - 8,
                BORDER);

        // ---- right: bars + moves ----
        int rx = px + leftW() + 14;
        int rw = pw - leftW() - 26;
        if (power == null) {
            g.drawCenteredString(font, "One power. Permanent.",
                    rx + rw / 2, py + ph / 2 - 16, SOFT);
            g.drawCenteredString(font, "What nearly kills you",
                    rx + rw / 2, py + ph / 2, FAINT);
            g.drawCenteredString(font, "decides what you become.",
                    rx + rw / 2, py + ph / 2 + 12, FAINT);
            return statTooltip;
        }
        g.drawString(font, clip("★ " + power.capstoneTitle() + " ★",
                rw - 92), rx, titleY, GOLD, true);
        // "?" beside MOVES: how move costs work.
        if (HelpTip.drawIcon(g, font,
                rx + rw - 84, titleY - 1,
                mouseX, mouseY, GOLD, FAINT)) {
            statTooltip = HelpTip.detail("Move costs",
                    "archeart".equals(power.id())
                            ? "Suit abilities cost suit"
                                    + " Power, not"
                                    + " stamina. Thunder"
                                    + " charge is spent"
                                    + " first."
                            : "Stamina is only spent"
                                    + " if the move"
                                    + " fires. Slot 1 has"
                                    + " no cooldown.",
                    "Slot 5 is the ultimate.");
        }
        bar(g, rx, titleY + 11, rw, 1f, accent);

        List<Component> tooltip = null;
        int moveY = statsTop();
        int rowH = Math.max(20, (py + ph - 24 - moveY) / 5);
        List<Ability> visible = power.abilities();
        for (int i = 0; i < visible.size(); i++) {
            Ability a = visible.get(i);
            boolean archeart = power.id().equals("archeart");
            boolean unlocked = true; // dev26: no mastery
            boolean hovered = mouseX >= rx - 4 && mouseX < rx + rw + 4
                    && mouseY >= moveY && mouseY < moveY + rowH - 3;
            g.fill(rx - 4, moveY, rx + rw + 4, moveY + rowH - 3,
                    hovered ? ROW_HOVER : ROW);
            if (i == d.selectedSlot) {
                // Selected-row bar: yellow/gold only on the
                // ultimate row (dev32); slots 1-4 accent.
                g.fill(rx - 4, moveY, rx - 2, moveY + rowH - 3,
                        AbilityOutline.selectionFrameColor(
                                i, accent));
            }
            g.blit(new ResourceLocation("omni",
                            archeart
                                    ? ClientSetup.suitAbilityIcon(d, i)
                                    : "textures/gui/ability/"
                                            + power.id()
                                            + "_" + i + ".png"),
                    rx + 2, moveY + 3, 18, 18, 0f, 0f, 64, 64, 64, 64);
            String cost = archeart
                    ? (ClientSetup.suitSlotPowerCost(d, i) >= 0
                            ? "\u26a1" + ClientSetup
                                    .suitSlotPowerCost(d, i)
                            : "empty")
                    : (int) OmniData.effectiveCost(a.staminaCost())
                            + " stam";
            int costW = font.width(cost);
            String moveName = archeart
                    ? ClientSetup.suitSlotDisplayName(d, i)
                    : a.name();
            g.drawString(font, clip(moveName, rw - 45 - costW),
                    rx + 26, moveY + 4, unlocked ? TEXT : FAINT, true);
            g.drawString(font, cost, rx + rw - 15 - costW,
                    moveY + 4,
                    unlocked ? SOFT : FAINT, true);
            g.drawString(font, archeart
                            ? (i < 3 ? "Suit slot " + (i + 1)
                                            + " · universal"
                                    : i == 3 ? "Suit slot 4 · exclusive"
                                    : "Suit slot 5 · ULTIMATE")
                            : (i == 4 ? "ULTIMATE"
                                : i == 0 ? "Slot 1 · no cooldown"
                                : "Slot " + (i + 1)),
                    rx + 26, moveY + 15,
                    AbilityOutline.nameColor(i, false,
                            FAINT, FAINT), true);
            SuitAbility suitAbility = archeart
                    ? SuitAbility.forSlot(i) : null;
            var exclusive = archeart
                    ? ClientSetup.suitExclusive(d, i) : null;
            String desc = archeart
                    ? exclusive != null
                            ? exclusive.description
                            : suitAbility != null
                            ? suitAbility.description
                            : "Empty slot."
                    : ClientSetup.fillKeys(
                            a.description());
            if (hovered) {
                tooltip = HelpTip.lines(moveName,
                        HelpTip.shortText(desc));
            }
            // "?" on the row: full description + cost.
            if (HelpTip.drawIcon(g, font, rx + rw - 13,
                    moveY + 3, mouseX, mouseY,
                    AbilityOutline.nameColor(i, false,
                            accent, accent), FAINT)) {
                tooltip = HelpTip.detail(moveName, desc,
                        archeart
                                ? "Suit Power: "
                                        + Math.max(0, ClientSetup
                                                .suitSlotPowerCost(
                                                        d, i))
                                        + ". Thunder charge"
                                        + " spent first."
                                : "Stamina: "
                                        + (int) OmniData
                                                .effectiveCost(a.staminaCost())
                                        + ". Only spent if"
                                        + " it fires.");
            }
            moveY += rowH;
        }
        return statTooltip != null ? statTooltip : tooltip;
    }

    /** Current + next-point values, 2 short lines max
     *  (HelpTip rule). Caps/tiers/extras behind STATS "?". */
    private List<Component> statTooltip(OmniData d, int stat) {
        int pts = d.statValue(stat);
        int cap = OmniData.STAT_CAPS[stat];
        boolean maxed = pts >= cap;
        String head = OmniData.STAT_NAMES[stat] + " " + pts + "/" + cap;
        String next = maxed ? "Maxed" : null;
        return switch (stat) {
            case OmniData.STAT_STRENGTH -> HelpTip.lines(
                    head + " · +" + String.format("%.1f",
                            d.strengthBonusPct()) + "% melee",
                    maxed ? next : "Next +" + String.format("%.2f",
                            OmniData.tierNextValue(pts, false,
                                    1.3f, 0.8f, 0.4f)) + "% damage");
            case OmniData.STAT_SPEED -> HelpTip.lines(
                    head + " · +" + String.format("%.1f",
                            d.speedPct()) + "% speed",
                    maxed ? next : "Next +" + String.format("%.2f",
                            OmniData.tierNextValue(pts, false,
                                    0.65f, 0.4f, 0.2f))
                            + "% · cooldown -" + String.format("%.1f",
                                    d.speedCooldownReductionPct()) + "%");
            case OmniData.STAT_STAMINA -> HelpTip.lines(
                    head + " · " + (int) d.maxStamina() + " stamina",
                    maxed ? next : "Next +" + String.format("%.2f",
                            OmniData.tierNextValue(pts, false,
                                    2.5f, 1.75f, 1.0f))
                            + " · recovery " + String.format("%.1f",
                                    d.staminaRegenPerSecond()) + "/s");
            case OmniData.STAT_POWER -> HelpTip.lines(
                    head + " · +" + String.format("%.1f",
                            d.powerStatBonusPct()) + "% ability",
                    maxed ? next : "Next +" + String.format("%.2f",
                            OmniData.tierNextValue(pts, false,
                                    1.3f, 0.8f, 0.4f))
                            + "% · heal +" + String.format("%.1f",
                                    d.powerStatBonusPct() / 2) + "%");
            default -> HelpTip.lines(
                    head + " · +" + String.format("%.1f",
                            d.healthStatBonus()) + " HP",
                    maxed ? next : "Next +" + String.format("%.2f",
                            OmniData.tierNextValue(pts, true,
                                    0.45f, 0.325f, 0.175f))
                            + " HP · " + String.format("%.2f",
                                    d.hpRegenPerSecond()) + " HP/s");
        };
    }

    /**
     * K Origin page: full dramatic origin story first,
     * then "Story ends.." and plain numbered passive
     * abilities (dev57, no old generic rows). One scrollable column,
     * word-wrapped, clipped to the panel - no overlap at
     * any GUI scale. Mouse wheel scrolls.
     */
    private List<Component> renderOriginPage(GuiGraphics g,
            OmniData d, Power power, int accent,
            int mouseX, int mouseY) {
        int px = panelX(), py = panelY(), pw = panelW(),
                ph = panelH();
        if (power == null) {
            g.drawCenteredString(font,
                    "Awaken a Main Power to see your origin",
                    px + pw / 2, py + ph / 2, SOFT);
            return null;
        }
        int x = px + 14, w = pw - 36;
        int top = py + headerH() + 6, bottom = py + ph - 22;
        // Build wrapped lines: {text, colour, gapBefore,
        // headChars} - headChars > 0 marks a passive
        // headtext ("1st Passive ability:") highlighted
        // with a per-power textured band (dev58).
        java.util.List<Object[]> lines = new java.util.ArrayList<>();
        lines.add(new Object[]{"ORIGIN \u00b7 "
                + power.capstoneTitle().toUpperCase(), accent, 0});
        for (String para : OriginStories.forPower(power)
                .split("\n\n")) {
            for (String ln : wrap(para, w))
                lines.add(new Object[]{ln, SOFT, 0});
            lines.add(new Object[]{"", SOFT, 2});
        }
        lines.add(new Object[]{"Story ends..", accent, 4});
        lines.add(new Object[]{"", SOFT, 2});
        int num = 0;
        for (Passives.Passive passive : Passives.forPower(power)) {
            num++;
            String desc = passive.description();
            if (power.id().equals("spectral")) {
                desc = (!d.soulSwordEnabled
                        ? "It is OFF right now. "
                        : d.spectralSwordSeconds > 0
                        ? "It is active now, "
                                + d.spectralSwordSeconds
                                + "s left. "
                        : d.spectralSwordCooldownSeconds > 0
                        ? "It is recharging, "
                                + d.spectralSwordCooldownSeconds
                                + "s left. "
                        : "It is ready. ") + desc;
            }
            String head = Passives.ordinal(num)
                    + " Passive ability: ";
            java.util.List<String> wrapped =
                    wrap(head + desc, w);
            for (int i = 0; i < wrapped.size(); i++)
                lines.add(new Object[]{wrapped.get(i),
                        i == 0 ? TEXT : SOFT, i == 0 ? 5 : 0,
                        i == 0 ? head.trim().length() : 0});
        }
        int lineH = 11;
        int contentH = 0;
        for (Object[] ln : lines)
            contentH += lineH + (Integer) ln[2];
        int viewH = bottom - top;
        int maxScroll = Math.max(0, contentH - viewH);
        originScroll = Math.max(0,
                Math.min(maxScroll, originScroll));
        g.enableScissor(px + 8, top, px + pw - 8, bottom);
        int y = top - originScroll;
        int lineIdx = 0;
        for (Object[] ln : lines) {
            y += (Integer) ln[2];
            if (y + lineH > top && y < bottom) {
                int headChars = ln.length > 3
                        ? (Integer) ln[3] : 0;
                if (headChars > 0)
                    drawPassiveHeadBand(g, power, accent, x, y,
                            font.width(((String) ln[0])
                                    .substring(0, headChars)),
                            lineIdx);
                g.drawString(font, (String) ln[0], x, y,
                        (Integer) ln[1], true);
            }
            y += lineH;
            lineIdx++;
        }
        g.disableScissor();
        if (maxScroll > 0) { // scrollbar
            int trackX = px + pw - 12;
            g.fill(trackX, top, trackX + 3, bottom, ROW_HOVER);
            int thumbH = Math.max(18, viewH * viewH
                    / Math.max(1, contentH));
            int thumbY = top + (viewH - thumbH)
                    * originScroll / maxScroll;
            g.fill(trackX, thumbY, trackX + 3,
                    thumbY + thumbH, accent);
            g.drawString(font, "scroll", px + 12, bottom + 4,
                    FAINT, true);
        }
        return null;
    }

    /**
     * Textured highlight behind a passive headtext
     * (dev58, owner): banded primary-to-secondary fill in
     * the power's own colours (same palette as its OK
     * button), darkened toward the power's deep tint so
     * the white headtext stays plainly readable, hard
     * pixel speckle, top highlight, bottom shade, accent
     * left edge. Only behind "Nth Passive ability:" -
     * the plain description text is untouched.
     */
    private void drawPassiveHeadBand(GuiGraphics g,
            Power power, int accent, int x, int y, int headW,
            int seed) {
        var spec = AwakeningNotifications.get(power.id());
        int primary = spec != null ? spec.primary() : accent;
        int secondary = spec != null ? spec.secondary()
                : accent;
        int deep = spec != null ? spec.deep() : 0x14141C;
        int bx = x - 4, bw = headW + 8;
        int by = y - 1, bh = 11;
        int bands = 5;
        for (int i = 0; i < bands; i++) {
            float f = i / (float) (bands - 1);
            int col = mixRgb(primary, secondary, f * 0.8f);
            col = mixRgb(col, deep, 0.62f); // readable
            int y0 = by + bh * i / bands;
            int y1 = by + bh * (i + 1) / bands;
            g.fill(bx, y0, bx + bw, y1, 0xFF000000 | col);
        }
        // Deterministic pixel speckle (static texture).
        for (int i = 0; i < 16; i++) {
            int sx = bx + 2 + (int) (hash01(seed * 131
                    + i * 31 + 7) * Math.max(1, bw - 6));
            int sy = by + 1 + (int) (hash01(seed * 57
                    + i * 47 + 3) * (bh - 3));
            g.fill(sx, sy, sx + 2, sy + 2,
                    i % 2 == 0 ? 0x22FFFFFF
                            : 0xFF000000 | deep);
        }
        g.fill(bx, by, bx + bw, by + 1, 0x66FFFFFF);
        g.fill(bx, by + bh - 1, bx + bw, by + bh,
                0xFF000000 | deep);
        g.fill(bx, by, bx + 2, by + bh,
                0xFF000000 | secondary);
    }

    private static int mixRgb(int a, int b, float f) {
        int r = (int) (((a >> 16) & 0xFF)
                + (((b >> 16) & 0xFF)
                        - ((a >> 16) & 0xFF)) * f);
        int gg = (int) (((a >> 8) & 0xFF)
                + (((b >> 8) & 0xFF)
                        - ((a >> 8) & 0xFF)) * f);
        int bb = (int) ((a & 0xFF)
                + ((b & 0xFF) - (a & 0xFF)) * f);
        return (r << 16) | (gg << 8) | bb;
    }

    private static float hash01(int n) {
        int h = n * 1103515245 + 12345;
        h ^= h >>> 13;
        return (h & 0xFFFF) / 65535f;
    }

    /** Word-wrap to pixel width using the screen font. */
    private java.util.List<String> wrap(String text, int maxW) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = cur.length() == 0 ? word
                    : cur + " " + word;
            if (font.width(next) > maxW && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder(word);
            } else cur = new StringBuilder(next);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double delta) {
        if (page == 1) {
            originScroll -= (int) (delta * 22);
            if (originScroll < 0) originScroll = 0;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private String clip(String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        while (s.length() > 1 && font.width(s + "…") > maxW) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    private void bar(GuiGraphics g, int x, int y, int w, float frac,
                     int color) {
        g.fill(x, y, x + w, y + 6, 0xFF26263A);
        int fill = (int) (w * Math.max(0f, Math.min(1f, frac)));
        if (fill > 0) g.fill(x, y, x + fill, y + 6, color);
    }

    private void border(GuiGraphics g, int x, int y, int w, int h,
                        int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
