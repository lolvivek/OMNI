package com.omni.client;

import com.omni.capability.OmniData;
import com.omni.network.ModNetwork;
import com.omni.network.ChooseBranchPacket;
import com.omni.network.SpendStatPacket;
import com.omni.power.Ability;
import com.omni.power.Power;
import com.omni.power.Powers;
import com.omni.power.SkillTree;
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
 * character EXP bars, moves list with ability icons. Hovering a move
 * shows its description + stamina cost.
 *
 * Page 1 "Skill Tree" (dark): a REAL branching tree (v2.0.0).
 * Basics run along the middle, at mastery 35 it forks into Branch A
 * (top) and Branch B (bottom). Click a branch node at M35+ to
 * choose it FOREVER - the other branch shows a red X, locked.
 * Hover any node for name/description/state.
 */
public class OmniScreen extends Screen {
    private static final ResourceLocation PARCHMENT =
            new ResourceLocation("omni", "textures/gui/parchment.png");
    private static final int PANEL_W = 360, PANEL_H = 226;
    private static final int INK = 0xFF3B2A1A;      // dark brown ink
    private static final int INK_SOFT = 0xFF6B5138;
    private static final int INK_FAINT = 0xFF9A7F5E;

    private int page = 0; // 0 stats, 1 skill tree
    /** Clickable branch node rects from last tree render: [x,y,size,branch0A1B]. */
    private final List<int[]> branchClickRects = new ArrayList<>();
    private final List<Button> plusButtons = new ArrayList<>();
    private Button statsTab, treeTab;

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
        treeTab = Button.builder(Component.literal("Skill Tree"),
                        btn -> page = 1)
                .bounds(panelX() + PANEL_W - 76, panelY() - 24, 76, 20).build();
        addRenderableWidget(statsTab);
        addRenderableWidget(treeTab);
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
            tooltip = renderTree(g, d, px, py, mouseX, mouseY);
        }

        for (Button b : plusButtons) {
            b.visible = page == 0;
            b.active = d.statPoints > 0;
        }
        statsTab.active = page != 0;
        treeTab.active = page != 1;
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
                        ? "+" + (int) OmniData.healAmount(d.peakLevel) + " HP [H]"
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
            g.drawCenteredString(font, "Not awakened yet", cx, py + 70, INK);
            g.drawCenteredString(font, "Survive a hit that drops", cx, py + 86, INK_SOFT);
            g.drawCenteredString(font, "you to 3 hearts or less.", cx, py + 98, INK_SOFT);
            return null;
        }

        Power power = Powers.byId(d.powerId);
        int mastery = d.masteryLevel(power.id());

        // power logo (32x32 glowing icon), centred at the top
        ResourceLocation logo = new ResourceLocation("omni",
                "textures/gui/power/" + power.id() + ".png");
        g.blit(logo, cx - 20, py + 14, 40, 40, 0f, 0f, 32, 32, 32, 32);
        g.drawCenteredString(font, power.displayName(), cx, py + 58,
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
        String branch = d.branchFor(power.id());
        g.drawString(font, "Lv " + d.peakLevel + (branch == null
                        ? (mastery >= 35 ? "  CHOOSE BRANCH!" : "")
                        : "  " + (branch.equals("A")
                                ? power.branchAName() : power.branchBName())),
                x, charY, INK, false);
        String cxp = d.charXp + "/" + OmniData.xpForCharLevel(d.charLevel);
        g.drawString(font, cxp, x + colW - font.width(cxp), charY, INK_SOFT, false);
        expBar(g, x, charY + 11, colW,
                (float) d.charXp / OmniData.xpForCharLevel(d.charLevel), 0xFF7A9A3B);

        // moves list with ability icons + hover tooltips
        int moveY = charY + 26;
        g.drawString(font, "MOVES", x, moveY, INK, false);
        moveY += 13;
        List<Component> tooltip = null;
        java.util.List<Ability> visible =
                com.omni.power.Branches.visible(power, d.branchFor(power.id()));
        for (int i = 0; i < visible.size(); i++) {
            Ability a = visible.get(i);
            int iconIdx = com.omni.power.Branches.iconIndex(power, a);
            boolean unlocked = mastery >= a.unlockMastery();
            boolean hovered = mouseX >= x - 4 && mouseX < x + colW + 4
                    && mouseY >= moveY - 2 && mouseY < moveY + 14;
            if (hovered) g.fill(x - 4, moveY - 2, x + colW + 4, moveY + 14, 0x223B2A1A);
            // ability icon
            g.blit(new ResourceLocation("omni",
                            "textures/gui/ability/" + power.id() + "_" + iconIdx + ".png"),
                    x, moveY - 1, 14, 14, 0f, 0f, 32, 32, 32, 32);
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
                    tooltip.add(Component.literal(a.description()));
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
    // Skill tree page: REAL branching tree (v2.0.0)
    // Basics along the middle -> fork at M35 -> Branch A top,
    // Branch B bottom -> capstone. Click a branch to choose forever.
    // ------------------------------------------------------------------
    private List<Component> renderTree(GuiGraphics g, OmniData d, int px, int py,
                                       int mouseX, int mouseY) {
        g.fill(px, py, px + PANEL_W, py + PANEL_H, 0xFF14101F);
        g.fill(px, py, px + PANEL_W, py + 40, 0xFF1D1530);
        g.fill(px, py + PANEL_H - 34, px + PANEL_W, py + PANEL_H, 0xFF1D1530);
        g.fill(px, py, px + PANEL_W, py + 2, 0xFF8E86B8);
        g.fill(px, py + PANEL_H - 2, px + PANEL_W, py + PANEL_H, 0xFF8E86B8);
        g.fill(px, py, px + 2, py + PANEL_H, 0xFF8E86B8);
        g.fill(px + PANEL_W - 2, py, px + PANEL_W, py + PANEL_H, 0xFF8E86B8);
        for (int i = 0; i < 60; i++) {
            int sx = px + 8 + (i * 67) % (PANEL_W - 16);
            int sy = py + 8 + (i * 41) % (PANEL_H - 16);
            g.fill(sx, sy, sx + 1, sy + 1, 0xFF4A3F75);
        }
        branchClickRects.clear();

        if (!d.isAwakened() || Powers.byId(d.powerId) == null) {
            g.drawCenteredString(font, "Not awakened yet", px + PANEL_W / 2,
                    py + 100, 0xFFE8E4FF);
            return null;
        }
        Power power = Powers.byId(d.powerId);
        int mastery = d.masteryLevel(power.id());
        String chosen = d.branchFor(power.id());
        List<SkillTree.Node> nodes = SkillTree.nodesFor(power);
        int accent = 0xFF000000 | power.color();

        g.drawString(font, power.displayName() + " — Skill Tree",
                px + 16, py + 12, 0xFFFFFFFF, true);
        String mText = "Mastery " + mastery + "/100";
        g.drawString(font, mText, px + PANEL_W - 16 - font.width(mText),
                py + 12, accent, true);
        g.fill(px + 16, py + 26, px + PANEL_W - 16, py + 28, 0xFF332A52);
        g.fill(px + 16, py + 26,
                px + 16 + (PANEL_W - 32) * Math.min(100, mastery) / 100,
                py + 28, accent);

        // layout: column by mastery tier, row by branch
        int nodeSize = 20;
        java.util.Map<Integer, Integer> colOf = java.util.Map.ofEntries(
                java.util.Map.entry(0, 0), java.util.Map.entry(10, 1),
                java.util.Map.entry(15, 2), java.util.Map.entry(25, 3),
                java.util.Map.entry(35, 4), java.util.Map.entry(40, 5),
                java.util.Map.entry(55, 6), java.util.Map.entry(60, 7),
                java.util.Map.entry(70, 8), java.util.Map.entry(85, 9),
                java.util.Map.entry(90, 10), java.util.Map.entry(100, 11));
        int startX = px + 18, stepX = 27;
        int rowA = py + 56, rowC = py + 100, rowB = py + 144;
        java.util.Map<SkillTree.Node, int[]> pos = new java.util.HashMap<>();
        for (SkillTree.Node node : nodes) {
            int col = colOf.getOrDefault(node.mastery(), 0);
            int y = switch (node.branch()) {
                case A -> rowA;
                case B -> rowB;
                case COMMON -> rowC;
            };
            pos.put(node, new int[]{startX + col * stepX, y});
        }
        // branch labels
        g.drawString(font, "▲ " + power.branchAName(), px + 18, py + 42,
                chosen != null && chosen.equals("B") ? 0xFF665577 : accent, true);
        g.drawString(font, "▼ " + power.branchBName(), px + 18, py + 172,
                chosen != null && chosen.equals("A") ? 0xFF665577 : accent, true);

        // connecting lines: basics chain, fork, branch chains, capstone
        java.util.function.BiConsumer<SkillTree.Node, SkillTree.Node> line =
                (n1, n2) -> {
                    if (n1 == null || n2 == null) return;
                    boolean dead = com.omni.power.Branches.lockedForever(
                            new Ability("", 0, 0, "", com.omni.power.CastType.RAISE,
                                    n2.branch(), (pl, sc, ma) -> {}), chosen)
                            || com.omni.power.Branches.lockedForever(
                            new Ability("", 0, 0, "", com.omni.power.CastType.RAISE,
                                    n1.branch(), (pl, sc, ma) -> {}), chosen);
                    boolean lit = !dead && mastery >= n2.mastery()
                            && (n2.branch() == com.omni.power.Branch.COMMON
                                || chosen != null);
                    int color = dead ? 0xFF552233 : lit ? accent : 0xFF4A3F75;
                    int[] a = pos.get(n1), b = pos.get(n2);
                    int x1 = a[0] + nodeSize / 2, y1 = a[1] + nodeSize / 2;
                    int x2 = b[0] + nodeSize / 2, y2 = b[1] + nodeSize / 2;
                    // elbow line: horizontal then vertical then horizontal
                    int midX = (x1 + x2) / 2;
                    g.fill(Math.min(x1, midX), y1 - 1, Math.max(x1, midX), y1 + 2, color);
                    g.fill(midX - 1, Math.min(y1, y2), midX + 2, Math.max(y1, y2), color);
                    g.fill(Math.min(midX, x2), y2 - 1, Math.max(midX, x2), y2 + 2, color);
                };
        java.util.function.Function<Integer, SkillTree.Node> commonAt = m ->
                nodes.stream().filter(n -> n.mastery() == m
                        && n.branch() == com.omni.power.Branch.COMMON)
                        .findFirst().orElse(null);
        java.util.function.BiFunction<Integer, com.omni.power.Branch, SkillTree.Node> at =
                (m, br) -> nodes.stream().filter(n -> n.mastery() == m
                        && n.branch() == br).findFirst().orElse(null);
        int[] commonChain = {0, 10, 15, 25, 40, 55, 70, 90, 100};
        for (int i = 0; i + 1 < commonChain.length; i++) {
            line.accept(commonAt.apply(commonChain[i]),
                    commonAt.apply(commonChain[i + 1]));
        }
        for (com.omni.power.Branch br : new com.omni.power.Branch[]{
                com.omni.power.Branch.A, com.omni.power.Branch.B}) {
            line.accept(commonAt.apply(25), at.apply(35, br));
            line.accept(at.apply(35, br), at.apply(60, br));
            line.accept(at.apply(60, br), at.apply(85, br));
            line.accept(at.apply(85, br), commonAt.apply(100));
        }

        // nodes
        List<Component> tooltip = null;
        for (SkillTree.Node node : nodes) {
            int[] xy = pos.get(node);
            int nx = xy[0], ny = xy[1];
            boolean branchNode = node.branch() != com.omni.power.Branch.COMMON;
            boolean dead = branchNode && chosen != null
                    && !chosen.equals(node.branch().name());
            boolean chosenBranch = branchNode && chosen != null
                    && chosen.equals(node.branch().name());
            boolean unlocked = !dead && mastery >= node.mastery()
                    && (!branchNode || chosenBranch);
            boolean canChoose = branchNode && chosen == null
                    && mastery >= com.omni.power.Branches.BRANCH_MASTERY;
            if (canChoose) {
                branchClickRects.add(new int[]{nx, ny, nodeSize,
                        node.branch() == com.omni.power.Branch.A ? 0 : 1});
                int pulse = (int) (110 + 80 * Math.sin(System.currentTimeMillis() / 250.0));
                g.fill(nx - 3, ny - 3, nx + nodeSize + 3, ny + nodeSize + 3,
                        (pulse << 24) | 0xFFFFFF);
            } else if (unlocked) {
                g.fill(nx - 2, ny - 2, nx + nodeSize + 2, ny + nodeSize + 2,
                        0x66000000 | power.color());
            }
            g.blit(new ResourceLocation("omni", "textures/gui/" + node.iconPath()),
                    nx, ny, nodeSize, nodeSize, 0f, 0f, 32, 32, 32, 32);
            if (dead) {
                g.fill(nx, ny, nx + nodeSize, ny + nodeSize, 0xAA1A0A12);
                // red X: locked forever
                for (int i = 0; i < nodeSize; i++) {
                    g.fill(nx + i, ny + i, nx + i + 2, ny + i + 2, 0xFFFF3344);
                    g.fill(nx + nodeSize - i - 2, ny + i,
                            nx + nodeSize - i, ny + i + 2, 0xFFFF3344);
                }
            } else if (!unlocked) {
                g.fill(nx, ny, nx + nodeSize, ny + nodeSize, 0x990A0814);
            }
            g.drawCenteredString(font, "M" + node.mastery(),
                    nx + nodeSize / 2, ny + nodeSize + 2,
                    unlocked ? 0xFFFFFFFF : 0xFF8E86B8);
            if (mouseX >= nx && mouseX < nx + nodeSize
                    && mouseY >= ny && mouseY < ny + nodeSize) {
                tooltip = new ArrayList<>();
                tooltip.add(Component.literal(node.name()));
                tooltip.add(Component.literal(node.description()));
                if (dead) {
                    tooltip.add(Component.literal(
                            "✖ Locked forever - you chose the other branch"));
                } else if (canChoose) {
                    tooltip.add(Component.literal("CLICK to choose "
                            + (node.branch() == com.omni.power.Branch.A
                                    ? power.branchAName() : power.branchBName())
                            + " FOREVER (other branch locks)"));
                } else if (branchNode && chosen == null) {
                    tooltip.add(Component.literal(
                            "Choose this branch at Mastery 35 (click)"));
                } else {
                    tooltip.add(Component.literal(unlocked
                            ? "Unlocked (Mastery " + node.mastery() + ")"
                            : "Locked - needs Mastery " + node.mastery()
                                    + " (you: " + mastery + ")"));
                }
            }
        }
        String footer;
        if (chosen == null && mastery >= com.omni.power.Branches.BRANCH_MASTERY) {
            footer = "⚠ Click Branch A or B to choose FOREVER ⚠";
        } else if (chosen == null) {
            footer = "Basics first - tree forks at Mastery 35";
        } else {
            footer = (chosen.equals("A") ? power.branchAName() : power.branchBName())
                    + " chosen — other branch locked forever";
        }
        g.drawCenteredString(font, footer, px + PANEL_W / 2,
                py + PANEL_H - 22, 0xFFE8E4FF);
        return tooltip;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (page == 1 && button == 0) {
            for (int[] r : branchClickRects) {
                if (mouseX >= r[0] && mouseX < r[0] + r[2]
                        && mouseY >= r[1] && mouseY < r[1] + r[2]) {
                    ModNetwork.CHANNEL.sendToServer(new ChooseBranchPacket(r[3]));
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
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
