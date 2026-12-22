package com.omni.client;

import com.omni.capability.OmniData;
import com.omni.network.ModNetwork;
import com.omni.network.SpendStatPacket;
import com.omni.power.Ability;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** K screen: power, mastery, stamina, character level, spend stat points. */
public class OmniScreen extends Screen {
    public OmniScreen() {
        super(Component.literal("Omni"));
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int y = height / 2; // buttons sit below the stats lines (see render)
        // Four "+1" buttons, one per stat. Server validates points.
        String[] labels = {"+ Health", "+ Stamina", "+ Regen", "+ Power"};
        for (int i = 0; i < 4; i++) {
            final int stat = i;
            addRenderableWidget(Button.builder(Component.literal(labels[i]),
                            b -> ModNetwork.CHANNEL.sendToServer(new SpendStatPacket(stat)))
                    .bounds(cx - 150 + i * 78, y + 62, 72, 20)
                    .build());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        OmniData d = ClientData.DATA;
        int cx = width / 2;
        int y = height / 2 - 95;

        g.drawCenteredString(font, "⚡ OMNI ⚡", cx, y, 0xFFD93B);
        y += 22;

        if (!d.isAwakened()) {
            g.drawCenteredString(font, "You have not awakened yet.", cx, y, 0xFFFFFF);
            g.drawCenteredString(font, "Survive a hit that drops you to 3 hearts or less.",
                    cx, y + 14, 0xAAAAAA);
        } else {
            Power power = Powers.byId(d.powerId);
            if (power != null) {
                int mastery = d.masteryLevel(power.id());
                g.drawCenteredString(font, power.displayName(), cx, y,
                        0xFF000000 | power.color());
                y += 14;
                g.drawCenteredString(font, power.description(), cx, y, 0xAAAAAA);
                y += 18;
                g.drawCenteredString(font, "Mastery " + mastery + "  ("
                        + d.masteryXp(power.id()) + "/"
                        + OmniData.xpForMasteryLevel(mastery) + " XP)", cx, y, 0xFFFFFF);
                y += 16;
                for (int i = 0; i < power.abilities().size(); i++) {
                    Ability a = power.abilities().get(i);
                    boolean unlocked = mastery >= a.unlockMastery();
                    String line = (i == d.selectedSlot ? "> " : "  ")
                            + a.name() + "  [" + (int) a.staminaCost() + " stamina]"
                            + (unlocked ? "" : "  LOCKED (mastery " + a.unlockMastery() + ")");
                    g.drawCenteredString(font, line, cx, y, unlocked ? 0xFFFFFF : 0x777777);
                    y += 12;
                }
            }
        }

        y = height / 2 + 18;
        g.drawCenteredString(font, "Character level " + d.charLevel + "  ("
                + d.charXp + "/" + OmniData.xpForCharLevel(d.charLevel) + " XP)"
                + "     Stat points: " + d.statPoints, cx, y, 0xFFD93B);
        y += 14;
        g.drawCenteredString(font, "Stamina " + (int) d.stamina + "/" + (int) d.maxStamina()
                + "   Regen " + String.format("%.1f", d.staminaRegenPerSecond()) + "/s"
                + "   Ability damage x" + String.format("%.2f", d.powerScale()), cx, y, 0xFFFFFF);
        y += 14;
        g.drawCenteredString(font, "Health +" + d.statHealth + "   Stamina +" + d.statStamina
                + "   Regen +" + d.statRegen + "   Power +" + d.statPower, cx, y, 0xAAAAAA);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
