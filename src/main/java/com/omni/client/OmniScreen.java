package com.omni.client;

import com.omni.capability.OmniData;
import com.omni.network.ModNetwork;
import com.omni.network.SpendStatPacket;
import com.omni.power.Ability;
import com.omni.power.Passives;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * K screen (v3.3.0 clean redesign): one responsive dark
 * panel that fits any GUI scale - header (power, mastery,
 * level, tabs), left column = stat points + 6 Souls-like
 * stat rows (Vigor/Endurance/Strength/Dexterity/Power/Regen)
 * with [+] buttons + HP/heal summary, right column =
 * mastery/level bars + 5 move rows (icon, name, cost,
 * hover tooltip). Passives tab = clean unlock list.
 * No overlap: fixed row heights, text clipped to columns.
 */
public class OmniScreen extends Screen {
    private static final int BG = 0xF214141C;
    private static final int HEADER = 0xFF1D1D2A;
    private static final int ROW = 0xFF1A1A26;
    private static final int ROW_HOVER = 0xFF26263A;
    private static final int BORDER = 0xFF3A3A4E;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int SOFT = 0xFFB8B8CC;
    private static final int FAINT = 0xFF7A7A92;
    private static final int GOLD = 0xFFFFC94D;

    private int page = 0; // 0 stats, 1 passives
    private final List<Button> plusButtons = new ArrayList<>();
    private final List<Button> minusButtons = new ArrayList<>();
    private Button statsTab, passivesTab, respecButton;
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
    private int statRowH() { return tiny() ? 16 : compact() ? 19 : 21; }
    private int statsTop() {
        return panelY() + headerH() + (tiny() ? 16 : compact() ? 28 : 36);
    }
    /** Display order -> stat id (0 Vigor,1 Endurance,2 Regen,
     *  3 Power,4 Strength,5 Dexterity). */
    private static final int[] STAT_ORDER = {0, 1, 4, 5, 3, 2};
    private int statRowY(int i) { return statsTop() + i * statRowH(); }

    @Override
    protected void init() {
        plusButtons.clear();
        minusButtons.clear();
        int px = panelX(), py = panelY();
        int btn = tiny() ? 13 : 15;
        for (int i = 0; i < 6; i++) {
            final int stat = STAT_ORDER[i];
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
        passivesTab = Button.builder(Component.literal("Passives"),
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
            int mastery = d.masteryLevel(power.id());
            int headTextW = pw - (icon + 20) - 150;
            g.drawString(font, clip(power.displayName(), headTextW),
                    px + icon + 14, py + 5, TEXT, true);
            g.drawString(font, clip("Mastery " + mastery + "/100 · Lv "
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
                : renderPassivesPage(g, d, power, accent, mouseX, mouseY);

        for (int i = 0; i < plusButtons.size(); i++) {
            int stat = STAT_ORDER[i];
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
        super.render(g, mouseX, mouseY, partialTick);
        if (tooltip != null) {
            g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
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
        int nextMilestone = -1;
        if (power != null) {
            int mNow = d.masteryLevel(power.id());
            for (int mm : OmniData.MASTERY_POINT_MILESTONES) {
                if (mNow < mm) { nextMilestone = mm; break; }
            }
        }
        String lvLine = "Lv " + (d.charLevel + 1) + " +2pts ("
                + d.charXp + "/" + need + ")"
                + (nextMilestone > 0 ? " · M" + nextMilestone + " +2" : "")
                + " · gate M" + OmniData.statLevelCap(
                        power != null ? d.masteryLevel(power.id()) : 0);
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
                statTooltip = List.of(
                        Component.literal(lvLine),
                        Component.literal("Char level +2 pts, mastery "
                                + "milestones +2, boss kill +2. "
                                + "110 total, cap 40/stat, tiers 20/35."));
            }
        }
        // Undo/redo tooltips.
        if (undoButton != null && undoButton.isHovered()) {
            statTooltip = List.of(Component.literal("Undo last stat change"));
        }
        if (redoButton != null && redoButton.isHovered()) {
            statTooltip = List.of(Component.literal("Redo stat change"));
        }
        // Souls-like 6 stats, ONE line per row: chip + name +
        // points/bonus + [-] [+] buttons. No overlap.
        String[] names = {"Vigor", "Endurance", "Strength",
                "Dexterity", "Power", "Regen"};
        String[] chips = {"V", "E", "S", "D", "P", "R"};
        int[] chipColors = {0xFFD64545, 0xFF45C46A, 0xFFE08A3C,
                0xFF3CC8C8, 0xFF9B5DE5, 0xFFF15BB5};
        String[] values = {
                d.statHealth + "/40 +" + String.format("%.1f", d.healthStatBonus()) + " HP",
                d.statStamina + "/40 " + (int) d.maxStamina() + "st",
                d.statStrength + "/40 +" + (int) d.strengthBonusPct() + "% mel",
                d.statDexterity + "/40 +" + (int) d.dexSpeedPct() + "% spd",
                d.statPower + "/40 +" + (int) d.powerStatBonusPct() + "% abil",
                d.statRegen + "/40 +" + String.format("%.2f", d.regenHpPerSecond()) + " HP/s"};
        int btn = tiny() ? 13 : 15;
        int textRight = px + leftW() - 14 - btn * 2;
        for (int i = 0; i < 6; i++) {
            int y = statRowY(i);
            boolean hover = mouseX >= px + 8 && mouseX < px + leftW() - 6
                    && mouseY >= y && mouseY < y + statRowH() - 2;
            g.fill(px + 8, y, px + leftW() - 6, y + statRowH() - 2,
                    hover ? ROW_HOVER : ROW);
            int chip = Math.min(13, statRowH() - 4);
            g.fill(lx, y + 2, lx + chip, y + 2 + chip, chipColors[i]);
            g.drawCenteredString(font, chips[i], lx + chip / 2 + 1,
                    y + 3, 0xFFFFFFFF);
            int nameX = lx + chip + 4;
            int nameW = font.width(names[i]);
            g.drawString(font, names[i], nameX, y + 3, TEXT, true);
            int valX = nameX + nameW + 5;
            if (valX < textRight - 18) {
                g.drawString(font, clip(values[i], textRight - valX),
                        valX, y + 3, SOFT, true);
            }
            if (hover) statTooltip = statTooltip(d, STAT_ORDER[i]);
        }
        // Footer above the respec button: HP + heal, one or
        // two short lines, never under the button.
        int footY = statRowY(5) + statRowH() + 3;
        String heal = d.healUnlocked
                ? "heal ~" + String.format("%.1f",
                        d.healRatePerSecond()) + " HP/s ["
                        + ClientSetup.keyName(ClientSetup.HEAL) + "]"
                : "heal quest W" + d.witchKills + "/3 G"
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
            g.drawString(font, clip("Hold " + heal, leftW() - 20),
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
        int mastery = d.masteryLevel(power.id());
        if (mastery >= 100) {
            g.drawString(font, clip("★ " + power.capstoneTitle() + " ★",
                    rw - 44), rx, titleY, GOLD, true);
        } else {
            g.drawString(font, "MOVES", rx, titleY, TEXT, true);
        }
        String mxp = mastery >= 100 ? "MAX"
                : d.masteryXp(power.id()) + "/"
                        + OmniData.xpForMasteryLevel(mastery) + " XP";
        g.drawString(font, mxp, rx + rw - font.width(mxp), titleY,
                FAINT, true);
        bar(g, rx, titleY + 11, rw, mastery >= 100 ? 1f
                : (float) d.masteryXp(power.id())
                        / OmniData.xpForMasteryLevel(mastery), accent);

        List<Component> tooltip = null;
        int moveY = statsTop();
        int rowH = Math.max(20, (py + ph - 8 - moveY) / 5);
        List<Ability> visible = power.abilities();
        for (int i = 0; i < visible.size(); i++) {
            Ability a = visible.get(i);
            boolean unlocked = mastery >= a.unlockMastery();
            boolean hovered = mouseX >= rx - 4 && mouseX < rx + rw + 4
                    && mouseY >= moveY && mouseY < moveY + rowH - 3;
            g.fill(rx - 4, moveY, rx + rw + 4, moveY + rowH - 3,
                    hovered ? ROW_HOVER : ROW);
            if (i == d.selectedSlot) {
                g.fill(rx - 4, moveY, rx - 2, moveY + rowH - 3, accent);
            }
            g.blit(new ResourceLocation("omni",
                            "textures/gui/ability/" + power.id()
                                    + "_" + i + ".png"),
                    rx + 2, moveY + 3, 18, 18, 0f, 0f, 64, 64, 64, 64);
            if (!unlocked) {
                g.fill(rx + 2, moveY + 3, rx + 20, moveY + 21, 0x99000000);
            }
            String cost = unlocked
                    ? (int) OmniData.effectiveCost(a.staminaCost(), mastery)
                            + " stam"
                    : "M" + a.unlockMastery();
            int costW = font.width(cost);
            g.drawString(font, clip(a.name(), rw - 30 - costW),
                    rx + 26, moveY + 4, unlocked ? TEXT : FAINT, true);
            g.drawString(font, cost, rx + rw - costW, moveY + 4,
                    unlocked ? SOFT : FAINT, true);
            g.drawString(font, unlocked
                            ? (i == 4 ? "ULTIMATE"
                                : i == 0 ? "Slot 1 · no cooldown"
                                : "Slot " + (i + 1))
                            : "Locked",
                    rx + 26, moveY + 15, i == 4 ? GOLD : FAINT, true);
            if (hovered) {
                tooltip = new ArrayList<>();
                tooltip.add(Component.literal(a.name()));
                if (!a.description().isEmpty()) {
                    tooltip.add(Component.literal(
                            ClientSetup.fillKeys(a.description())));
                }
                tooltip.add(Component.literal("Stamina: "
                        + (int) OmniData.effectiveCost(
                                a.staminaCost(), mastery)
                        + " (only spent if it fires)"));
                if (!unlocked) {
                    tooltip.add(Component.literal("Needs Mastery "
                            + a.unlockMastery() + " (you: " + mastery + ")"));
                }
            }
            moveY += rowH;
        }
        return statTooltip != null ? statTooltip : tooltip;
    }

    /** Exact current + next-point values (soft tiers 20/35). */
    private List<Component> statTooltip(OmniData d, int stat) {
        int pts = d.statValue(stat);
        List<Component> lines = new ArrayList<>();
        String tier = pts >= 40 ? "MAX (cap 40)"
                : pts < 20 ? "full value tier"
                : pts < 35 ? "soft tier (reduced)" : "deep soft tier";
        switch (stat) {
            case 0 -> {
                lines.add(Component.literal("Vigor " + pts + "/40 - max HP"));
                lines.add(Component.literal("Now: +" + String.format("%.1f", d.healthStatBonus()) + " HP"));
                lines.add(Component.literal("Next point: +" + String.format("%.2f", OmniData.tierNextValue(pts, 0.90f, 0.65f, 0.35f)) + " HP (" + tier + ")"));
            }
            case 1 -> {
                lines.add(Component.literal("Endurance " + pts + "/40 - stamina"));
                lines.add(Component.literal("Now: max " + (int) d.maxStamina() + ", regen " + String.format("%.1f", d.staminaRegenPerSecond()) + "/s, knockback resist +" + String.format("%.3f", d.enduranceKbResist())));
                lines.add(Component.literal("Next point: +" + String.format("%.2f", OmniData.tierNextValue(pts, 2.5f, 1.75f, 1.0f)) + " max stamina (" + tier + ")"));
            }
            case 4 -> {
                lines.add(Component.literal("Strength " + pts + "/40 - melee/thrown"));
                lines.add(Component.literal("Now: +" + String.format("%.1f", d.strengthBonusPct()) + "% melee, thrown, boulder, hands; knockback +" + String.format("%.3f", d.strengthKnockback())));
                lines.add(Component.literal("Next point: +" + String.format("%.2f", OmniData.tierNextValue(pts, 1.3f, 0.8f, 0.4f)) + "% damage (" + tier + ", cap +40%)"));
            }
            case 5 -> {
                lines.add(Component.literal("Dexterity " + pts + "/40 - speed"));
                lines.add(Component.literal("Now: +" + String.format("%.1f", d.dexSpeedPct()) + "% move/attack/projectile speed, -" + String.format("%.1f", d.dexCooldownReductionPct()) + "% cooldowns"));
                lines.add(Component.literal("Next point: +" + String.format("%.2f", OmniData.tierNextValue(pts, 0.65f, 0.4f, 0.2f)) + "% speed (" + tier + ", cap +20%)"));
            }
            case 3 -> {
                lines.add(Component.literal("Power " + pts + "/40 - ability damage"));
                lines.add(Component.literal("Now: +" + String.format("%.1f", d.powerStatBonusPct()) + "% ability dmg, +" + String.format("%.1f", d.powerStatBonusPct() / 2) + "% heal"));
                lines.add(Component.literal("Next point: +" + String.format("%.2f", OmniData.tierNextValue(pts, 1.3f, 0.8f, 0.4f)) + "% ability dmg (" + tier + ", cap +40%)"));
            }
            default -> {
                lines.add(Component.literal("Regen " + pts + "/40 - HP regen"));
                lines.add(Component.literal("Now: +" + String.format("%.2f", d.regenHpPerSecond()) + " HP/s, heal channel x" + String.format("%.2f", d.healMul())));
                lines.add(Component.literal("Next point: +" + String.format("%.3f", OmniData.tierNextValue(pts, 0.050f, 0.035f, 0.020f)) + " HP/s (" + tier + ")"));
            }
        }
        lines.add(Component.literal("110 total points - cannot max all 6"));
        return lines;
    }

    private List<Component> renderPassivesPage(GuiGraphics g, OmniData d,
                                               Power power, int accent,
                                               int mouseX, int mouseY) {
        int px = panelX(), py = panelY(), pw = panelW(), ph = panelH();
        if (power == null) {
            g.drawCenteredString(font,
                    "Awaken a Main Power to see passives",
                    px + pw / 2, py + ph / 2, SOFT);
            return null;
        }
        int mastery = d.masteryLevel(power.id());
        List<Passives.Passive> list = Passives.forPower(power);
        int y = py + headerH() + 8;
        int rowH = Math.max(20, (ph - headerH() - 30) / Math.max(1, list.size()));
        List<Component> tooltip = null;
        for (Passives.Passive passive : list) {
            boolean unlocked = mastery >= passive.mastery();
            boolean hovered = mouseX >= px + 10
                    && mouseX < px + pw - 10
                    && mouseY >= y && mouseY < y + rowH - 3;
            g.fill(px + 10, y, px + pw - 10, y + rowH - 3,
                    hovered ? ROW_HOVER : ROW);
            if (unlocked) {
                g.fill(px + 10, y, px + 12, y + rowH - 3, accent);
            }
            g.blit(new ResourceLocation("omni",
                            "textures/gui/" + passive.iconPath()),
                    px + 16, y + 3, 18, 18, 0f, 0f, 32, 32, 32, 32);
            if (!unlocked) {
                g.fill(px + 16, y + 3, px + 34, y + 21, 0x99000000);
            }
            String req = "M" + passive.mastery();
            int reqW = font.width(req);
            g.drawString(font,
                    clip((unlocked ? "✔ " : "") + passive.name(),
                            pw - 70 - reqW),
                    px + 42, y + 3, unlocked ? TEXT : FAINT, true);
            String desc = passive.description();
            // Spectral Soul Sword row shows the LIVE timer.
            if (power.id().equals("spectral")
                    && passive.name().equals("Soul Sword")) {
                desc = !d.soulSwordEnabled
                        ? "OFF - auto-summon paused (double-sneak to toggle)"
                        : d.spectralSwordSeconds > 0
                        ? "\u25c6 ACTIVE - " + d.spectralSwordSeconds
                                + "s left (auto-slash + deflect)"
                        : d.spectralSwordCooldownSeconds > 0
                        ? "\u25c6 Cooldown - "
                                + d.spectralSwordCooldownSeconds
                                + "s (then enter Battle / hostile near)"
                        : "\u25c6 Ready - enter Battle mode to summon";
            }
            g.drawString(font, clip(desc, pw - 70 - reqW),
                    px + 42, y + 14,
                    passive.name().equals("Soul Sword")
                            && d.spectralSwordSeconds > 0
                            ? 0xFFD8BFF6
                            : unlocked ? SOFT : FAINT, true);
            g.drawString(font, req, px + pw - 16 - reqW, y + 8,
                    unlocked ? accent : FAINT, true);
            if (hovered) {
                tooltip = new ArrayList<>();
                tooltip.add(Component.literal(passive.name()));
                tooltip.add(Component.literal(passive.description()));
                tooltip.add(Component.literal(unlocked
                        ? "Unlocked at Mastery " + passive.mastery()
                        : "Needs Mastery " + passive.mastery()
                                + " (you: " + mastery + ")"));
            }
            y += rowH;
        }
        g.drawCenteredString(font,
                "Passives unlock automatically with mastery",
                px + pw / 2, py + ph - 14, FAINT);
        return tooltip;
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
