package com.omni.client;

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

/**
 * Admin panel (v3.6.5 slim redesign, owner): ONLY the
 * 8 Main Powers with Enable/Disable toggles + a
 * Cooldowns True/False toggle. Short-text rule (dev12):
 * labels/hover are a few words; the detail is behind
 * the "?" icon. Force awakening is a command:
 * /omni awakening force <player> [power]. Every click
 * is re-validated server-side. CLIENT ONLY.
 */
public class AdminScreen extends Screen {
    private int disabledMask;
    private boolean cooldownsEnabled;

    private AdminScreen(OpenAdminPacket p) {
        super(Component.literal("Omni Admin"));
        apply(p);
    }

    private void apply(OpenAdminPacket p) {
        disabledMask = p.disabledMask;
        cooldownsEnabled = p.cooldownsEnabled;
    }

    /** Open fresh, or refresh state if already open. */
    public static void openOrUpdate(OpenAdminPacket p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AdminScreen screen) {
            screen.apply(p);
            screen.clearWidgets();
            screen.init();
        } else {
            mc.setScreen(new AdminScreen(p));
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private void send(int action, String text) {
        ModNetwork.CHANNEL.sendToServer(
                new AdminActionPacket(action, text));
    }

    private Button btn(int x, int y, int w, int h, String label,
                       Runnable onClick) {
        Button b = Button.builder(Component.literal(label),
                button -> onClick.run()).bounds(x, y, w, h).build();
        addRenderableWidget(b);
        return b;
    }

    private int px, py, pw, ph;

    @Override
    protected void init() {
        pw = Math.min(320, width - 12);
        ph = Math.min(252, height - 12);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int inner = px + 10;
        int innerW = pw - 20;

        btn(px + pw - 28, py + 5, 18, 16, "X", this::onClose);

        // 9 power rows (ARCHEART added): name + toggle.
        // 18px rows keep 9 powers + cooldowns inside panel.
        List<String> names = List.copyOf(Powers.COMMAND_NAMES.keySet());
        int rowY = py + 42;
        for (int i = 0; i < names.size(); i++) {
            String cmd = names.get(i);
            boolean disabled = (disabledMask & (1 << i)) != 0;
            btn(inner + innerW - 92, rowY + i * 18, 92, 15,
                    disabled ? "§cDISABLED" : "§aENABLED",
                    () -> send(AdminLogic.TOGGLE_POWER, cmd));
        }
        // Cooldowns True/False row.
        int cdY = rowY + names.size() * 18 + 6;
        btn(inner + innerW - 92, cdY, 92, 16,
                cooldownsEnabled ? "§aTRUE" : "§cFALSE",
                () -> send(AdminLogic.TOGGLE_COOLDOWNS, ""));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY,
                       float partialTick) {
        renderBackground(g);
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, 0xFF3A3A44);
        g.fill(px, py, px + pw, py + ph, 0xF014141B);
        int inner = px + 10;
        g.fill(px, py + 25, px + pw, py + 26, 0xFFFFC94D);
        g.drawString(font, "OMNI ADMIN", inner, py + 9,
                0xFFFFC94D, true);
        g.drawString(font, "Off = cannot awaken",
                inner, py + 29, 0xFFAAAAAA, true);

        List<String> names = List.copyOf(Powers.COMMAND_NAMES.keySet());
        int rowY = py + 42;
        for (int i = 0; i < names.size(); i++) {
            Power power = Powers.byCommandName(names.get(i));
            boolean disabled = (disabledMask & (1 << i)) != 0;
            int color = power != null
                    ? 0xFF000000 | power.color() : 0xFFFFFFFF;
            if (disabled) color = 0xFF666666;
            g.drawString(font,
                    power != null ? power.displayName()
                            : names.get(i).toUpperCase(),
                    inner + 2, rowY + i * 18 + 4, color, true);
        }
        int cdY = rowY + names.size() * 18 + 6;
        g.drawString(font, "Cooldowns", inner + 2, cdY + 4,
                0xFFFFFFFF, true);
        super.render(g, mouseX, mouseY, partialTick);
        // Short hover on toggles; detail behind "?".
        List<Component> tooltip = null;
        int toggleX = inner + pw - 20 - 92;
        for (int i = 0; i < names.size(); i++) {
            int y = rowY + i * 18;
            if (mouseX >= toggleX && mouseX < toggleX + 92
                    && mouseY >= y && mouseY < y + 15) {
                boolean disabled =
                        (disabledMask & (1 << i)) != 0;
                tooltip = HelpTip.lines(disabled
                        ? "Click: enable power"
                        : "Click: disable power");
            }
        }
        if (mouseX >= toggleX && mouseX < toggleX + 92
                && mouseY >= cdY && mouseY < cdY + 16) {
            tooltip = HelpTip.lines(cooldownsEnabled
                    ? "Click: cooldowns off"
                    : "Click: cooldowns on");
        }
        if (HelpTip.drawIcon(g, font, px + pw - 44,
                py + 5, mouseX, mouseY,
                0xFFFFC94D, 0xFF888888)) {
            tooltip = HelpTip.detail("Omni Admin",
                    "Disabled power: new players"
                            + " cannot awaken it.",
                    "Existing holders keep"
                            + " their power.",
                    "Admins can still equip it:"
                            + " /omni power set.",
                    "Force awakening:"
                            + " /omni awakening force"
                            + " <player> [power].",
                    "Cooldowns off: abilities"
                            + " have no cooldown.");
        }
        if (tooltip != null) {
            g.renderComponentTooltip(font, tooltip,
                    mouseX, mouseY);
        }
    }
}
