package com.omni.client;

import com.omni.capability.OmniData;
import com.omni.network.ModNetwork;
import com.omni.network.SpendStatPacket;
import com.omni.power.Ability;
import com.omni.power.Power;
import com.omni.power.Powers;
import com.omni.power.Passives;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * K screen, two pages (tab buttons on top):
 *
 * Page 0 "Stats" (parchment): left = stat points + Health/Stamina/
 * Regen/Power rows with [+] buttons; right = power logo, mastery/
 * character EXP bars, moves list (5 moves, unlock by mastery -
 * v2.1.0 removed the branching skill tree) with ability icons.
 * Hovering a move shows its description + stamina cost.
 *
 * Page 1 "Passives" (dark): simple list of mastery passives
 * (M10..M100 capstone), unlocked ones lit, locked dimmed.
 * Nothing to click or choose - they unlock automatically.
 */
public class OmniScreen extends Screen {
    private static final ResourceLocation PARCHMENT =
            new ResourceLocation("omni", "textures/gui/parchment.png");
    private static final int PANEL_W = 360, PANEL_H = 226;
    private static final int INK = 0xFF3B2A1A;      // dark brown ink
    private static final int INK_SOFT = 0xFF6B5138;
    private static final int INK_FAINT = 0xFF9A7F5E;

    private int page = 0; // 0 stats, 1 passives
    private final List<Button> plusButtons = new ArrayList<>();
    private Button statsTab, passivesTab;

    public OmniScreen() {
        super(Component.literal("Omni"));
    }

    private int panelX() { return (width - PANEL_W) / 2; }
    private int panelY() { return (height - PANEL_H) / 2; }
    /** Y of stat row i (0=Health,1=Stamina,2=Regen,3=Power). */
    private int statRowY(int i) { return panelY() + 66 + i * 36; }

    @Override
    protected void init() {
        plusButtons.clear();
        for (int i = 0; i < 4; i++) {
            final int stat = i;
            Button b = Button.builder(Component.literal("+"),
                            btn -> ModNetwork.CHANNEL.sendToServer(new SpendStatPacket(stat)))
                    .bounds(panelX() + 148, statRowY(i) - 2, 16, 16)
                    .build();
            plusButtons.add(b);
            addRenderableWidget(b);
        }
        statsTab = Button.builder(Component.literal("Stats"),
                        btn -> page = 0)
                .bounds(panelX() + PANEL_W - 152, panelY() - 24, 72, 20).build();
        passivesTab = Button.builder(Component.literal("Passives"),
                        btn -> page = 1)
                .bounds(panelX() + PANEL_W - 76, panelY() - 24, 76, 20).build();
        addRenderableWidget(statsTab);
        addRenderableWidget(passivesTab);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        OmniData d = ClientData.DATA;
        int px = panelX(), py = panelY();
        List<Component> tooltip;

        if (page == 0) {
            // parchment background (texture 668x421, torn edges transparent)
            g.blit(PARCHMENT, px, py, PANEL_W, PANEL_H, 0f, 0f, 668, 421, 668, 421);
            g.fill(px + 172, py + 26, px + 173, py + PANEL_H - 26, 0x553B2A1A);
            renderStats(g, d, px, py);
            tooltip = renderPower(g, d, px, py, mouseX, mouseY);
        } else {
            tooltip = renderPassives(g, d, px, py, mouseX, mouseY);
        }

        for (Button b : plusButtons) {
            b.visible = page == 0;
            b.active = d.statPoints > 0;
        }
        statsTab.active = page != 0;
        passivesTab.active = page != 1;
        super.render(g, mouseX, mouseY, partialTick);

        if (tooltip != null) g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
    }

    private void renderStats(GuiGraphics g, OmniData d, int px, int py) {
        int x = px + 30;
        g.drawString(font, "STATS", x, py + 24, INK, false);
        g.drawString(font, "Stat Points: " + d.statPoints, x, py + 38,
                d.statPoints > 0 ? 0xFF8A5A00 : INK_SOFT, false);

        String[] names = {"Health", "Stamina", "Regen", "Power"};
        String[] values = {
                "+" + d.statHealth + " (" + (20 + d.statHealth * 2
                        + (int) OmniData.levelHealthBonus(d.peakLevel)) + " HP)",
                "+" + d.statStamina + " (" + (int) d.maxStamina() + ")",
                "+" + d.statRegen + " (" + String.format("%.1f", d.staminaRegenPerSecond()) + "/s)",
                "+" + d.statPower + " (x" + String.format("%.2f", d.powerScale()) + ")"};
        String[] effects = {"+2 max health / point", "+15 max stamina / point",
                "+0.6 stamina/s / point", "+6% ability damage / point"};
        for (int i = 0; i < 4; i++) {
            int y = statRowY(i);
            g.drawString(font, names[i], x, y, INK, false);
            g.drawString(font, values[i], x + 50, y, INK_SOFT, false);
            g.drawString(font, effects[i], x, y + 12, INK_FAINT, false);
        }
        g.drawString(font, "Level " + d.peakLevel + " (XP level, never drops)", x, py + PANEL_H - 42, INK, false);
        g.drawString(font, "Max HP bonus: +" + (int) OmniData.levelHealthBonus(d.peakLevel)
                + "  Heal: " + (d.healUnlocked
                        ? "+" + (int) OmniData.healAmount(d.peakLevel) + " HP [" + ClientSetup.keyName(ClientSetup.HEAL) + "]"
                        : "locked"), x, py + PANEL_H - 30, INK_SOFT, false);
        g.drawString(font, d.healUnlocked
                        ? "Healing unlocked forever 💚"
                        : "Heal quest: Witches " + d.witchKills + "/3, Golems "
                                + d.golemKills + "/2",
                x, py + PANEL_H - 18, d.healUnlocked ? 0xFF2E7D32 : INK_SOFT, false);
    }

    /** @return tooltip lines if the mouse hovers a move, else null. */
    private List<Component> renderPower(GuiGraphics g, OmniData d, int px, int py,
                                        int mouseX, int mouseY) {
        int x = px + 188;              // right column left edge
        int colW = PANEL_W - 188 - 26; // usable width
        int cx = x + colW / 2;

        if (!d.isAwakened() || Powers.byId(d.powerId) == null) {
            g.drawCenteredString(font, "No Main Power yet", cx, py + 56, INK);
            g.drawCenteredString(font, "Survive near death...", cx, py + 70, 0xFF8A5A00);
            g.drawCenteredString(font, "Almost die...", cx, py + 86, INK_SOFT);
            g.drawCenteredString(font, "sometimes awaken.", cx, py + 98, INK_SOFT);
            g.drawCenteredString(font, "What nearly kills", cx, py + 110, INK_SOFT);
            g.drawCenteredString(font, "you decides it.", cx, py + 124, INK_SOFT);
            g.drawCenteredString(font, "One power. Permanent.", cx, py + 144, INK);
            return null;
        }

        Power power = Powers.byId(d.powerId);
        int mastery = d.masteryLevel(power.id());

        // power logo (64x64 detailed icon, v2.8.1), centred at the top
        ResourceLocation logo = new ResourceLocation("omni",
                "textures/gui/power/" + power.id() + ".png");
        g.blit(logo, cx - 20, py + 14, 40, 40, 0f, 0f, 64, 64, 64, 64);
        g.drawCenteredString(font, "Main Power: " + power.displayName(), cx, py + 58,
                0xFF000000 | darken(power.color()));
        if (mastery >= 100) {
            g.drawCenteredString(font, "★ " + power.capstoneTitle() + " ★",
                    cx, py + 68, 0xFF8A5A00);
        }

        // EXP: mastery bar, then character bar
        int barY = py + 80;
        g.drawString(font, "Mastery " + mastery + "/" + OmniData.MAX_MASTERY,
                x, barY, INK, false);
        boolean maxed = mastery >= OmniData.MAX_MASTERY;
        String mxp = maxed ? "MAX"
                : d.masteryXp(power.id()) + "/" + OmniData.xpForMasteryLevel(mastery);
        g.drawString(font, mxp, x + colW - font.width(mxp), barY, INK_SOFT, false);
        expBar(g, x, barY + 11, colW,
                maxed ? 1f : (float) d.masteryXp(power.id())
                        / OmniData.xpForMasteryLevel(mastery),
                0xFF000000 | power.color());

        int charY = barY + 22;
        g.drawString(font, "Lv " + d.peakLevel, x, charY, INK, false);
        String cxp = d.charXp + "/" + OmniData.xpForCharLevel(d.charLevel);
        g.drawString(font, cxp, x + colW - font.width(cxp), charY, INK_SOFT, false);
        expBar(g, x, charY + 11, colW,
                (float) d.charXp / OmniData.xpForCharLevel(d.charLevel), 0xFF7A9A3B);

        // moves list with ability icons + hover tooltips
        int moveY = charY + 26;
        g.drawString(font, "MOVES", x, moveY, INK, false);
        moveY += 13;
        List<Component> tooltip = null;
        java.util.List<Ability> visible = power.abilities(); // 5 moves
        for (int i = 0; i < visible.size(); i++) {
            Ability a = visible.get(i);
            int iconIdx = i;
            boolean unlocked = mastery >= a.unlockMastery();
            boolean hovered = mouseX >= x - 4 && mouseX < x + colW + 4
                    && mouseY >= moveY - 2 && mouseY < moveY + 14;
            if (hovered) g.fill(x - 4, moveY - 2, x + colW + 4, moveY + 14, 0x223B2A1A);
            // ability icon
            g.blit(new ResourceLocation("omni",
                            "textures/gui/ability/" + power.id() + "_" + iconIdx + ".png"),
                    x, moveY - 1, 14, 14, 0f, 0f, 64, 64, 64, 64);
            if (!unlocked) g.fill(x, moveY - 1, x + 14, moveY + 13, 0x88000000);
            String line = (i == d.selectedSlot ? "> " : "  ") + a.name();
            g.drawString(font, line, x + 17, moveY + 2,
                    unlocked ? INK : INK_FAINT, false);
            String cost = unlocked
                    ? (int) OmniData.effectiveCost(a.staminaCost(), mastery) + " stam"
                    : "M" + a.unlockMastery();
            g.drawString(font, cost, x + colW - font.width(cost), moveY + 2,
                    unlocked ? INK_SOFT : INK_FAINT, false);
            if (hovered) {
                tooltip = new ArrayList<>();
                tooltip.add(Component.literal(a.name()));
                if (!a.description().isEmpty())
                    tooltip.add(Component.literal(ClientSetup.fillKeys(a.description())));
                tooltip.add(Component.literal("Stamina cost: "
                        + (int) OmniData.effectiveCost(a.staminaCost(), mastery)));
                if (!unlocked)
                    tooltip.add(Component.literal("Locked - needs Mastery "
                            + a.unlockMastery()));
            }
            moveY += 16;
        }
        return tooltip;
    }

    // ------------------------------------------------------------------
    // Passives page: simple list (v2.1.0, replaces the skill tree).
    // Passives unlock automatically by mastery - nothing to choose.
    // ------------------------------------------------------------------
    private List<Component> renderPassives(GuiGraphics g, OmniData d, int px, int py,
                                           int mouseX, int mouseY) {
        g.fill(px, py, px + PANEL_W, py + PANEL_H, 0xFF14101F);
        g.fill(px, py, px + PANEL_W, py + 40, 0xFF1D1530);
        g.fill(px, py, px + PANEL_W, py + 2, 0xFF8E86B8);
        g.fill(px, py + PANEL_H - 2, px + PANEL_W, py + PANEL_H, 0xFF8E86B8);
        g.fill(px, py, px + 2, py + PANEL_H, 0xFF8E86B8);
        g.fill(px + PANEL_W - 2, py, px + PANEL_W, py + PANEL_H, 0xFF8E86B8);

        if (!d.isAwakened() || Powers.byId(d.powerId) == null) {
            g.drawCenteredString(font, "No power yet - survive near death to awaken", px + PANEL_W / 2,
                    py + 100, 0xFFE8E4FF);
            return null;
        }
        Power power = Powers.byId(d.powerId);
        int mastery = d.masteryLevel(power.id());
        int accent = 0xFF000000 | power.color();

        g.drawString(font, power.displayName() + " — Passives",
                px + 16, py + 12, 0xFFFFFFFF, true);
        String mText = "Mastery " + mastery + "/100";
        g.drawString(font, mText, px + PANEL_W - 16 - font.width(mText),
                py + 12, accent, true);
        g.fill(px + 16, py + 26, px + PANEL_W - 16, py + 28, 0xFF332A52);
        g.fill(px + 16, py + 26,
                px + 16 + (PANEL_W - 32) * Math.min(100, mastery) / 100,
                py + 28, accent);

        List<Component> tooltip = null;
        int y = py + 40;
        for (Passives.Passive passive : Passives.forPower(power)) {
            boolean unlocked = mastery >= passive.mastery();
            boolean hovered = mouseX >= px + 12 && mouseX < px + PANEL_W - 12
                    && mouseY >= y - 2 && mouseY < y + 20;
            if (hovered) g.fill(px + 12, y - 2, px + PANEL_W - 12, y + 20, 0xFF1D1530);
            if (unlocked) {
                g.fill(px + 14, y - 1, px + 36, y + 21, 0x66000000 | power.color());
            }
            g.blit(new ResourceLocation("omni", "textures/gui/" + passive.iconPath()),
                    px + 16, y, 18, 18, 0f, 0f, 32, 32, 32, 32);
            if (!unlocked) g.fill(px + 16, y, px + 34, y + 18, 0x990A0814);
            g.drawString(font, (unlocked ? "✔ " : "") + passive.name(),
                    px + 42, y + 1, unlocked ? 0xFFFFFFFF : 0xFF8E86B8, true);
            g.drawString(font, passive.description(),
                    px + 42, y + 11, unlocked ? 0xFFCFC8E8 : 0xFF665F85, true);
            String req = "M" + passive.mastery();
            g.drawString(font, req, px + PANEL_W - 16 - font.width(req),
                    y + 5, unlocked ? accent : 0xFF8E86B8, true);
            if (hovered) {
                tooltip = new ArrayList<>();
                tooltip.add(Component.literal(passive.name()));
                tooltip.add(Component.literal(passive.description()));
                tooltip.add(Component.literal(unlocked
                        ? "Unlocked (Mastery " + passive.mastery() + ")"
                        : "Locked - needs Mastery " + passive.mastery()
                                + " (you: " + mastery + ")"));
            }
            y += 24;
        }
        g.drawCenteredString(font, "Passives unlock automatically as mastery grows",
                px + PANEL_W / 2, py + PANEL_H - 14, 0xFF8E86B8);
        return tooltip;
    }

    private void expBar(GuiGraphics g, int x, int y, int w, float frac, int color) {
        g.fill(x - 1, y - 1, x + w + 1, y + 6, 0xFF3B2A1A);
        g.fill(x, y, x + w, y + 5, 0xFFC9B18C);
        int fill = (int) (w * Math.max(0f, Math.min(1f, frac)));
        if (fill > 0) g.fill(x, y, x + fill, y + 5, color);
    }

    /** Darken a power colour so it reads as ink on parchment. */
    private static int darken(int rgb) {
        int r = (int) (((rgb >> 16) & 0xFF) * 0.55f);
        int gg = (int) (((rgb >> 8) & 0xFF) * 0.55f);
        int b = (int) ((rgb & 0xFF) * 0.55f);
        return (r << 16) | (gg << 8) | b;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
