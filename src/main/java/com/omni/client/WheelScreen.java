package com.omni.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.omni.capability.OmniData;
import com.omni.network.ModNetwork;
import com.omni.network.WheelActionPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Hidden abilities radial wheel (dev15, default Y,
 * rebindable in Controls > Omni). FRAMEWORK: entriesFor()
 * is the one place powers contribute entries - today only
 * a worn ARCHEART suit contributes (Leave Suit top,
 * Faceplate bottom); every other power/state returns an
 * empty list and the key opens nothing. Future powers add
 * entries there plus a WheelActionPacket.Action value;
 * the wheel itself (sectors, selection, confirm) is
 * count-agnostic (WheelLayout).
 *
 * Interaction: hold Y, aim the mouse in a direction,
 * release Y to confirm; or tap Y (wheel stays open),
 * click to confirm. Cursor in the centre deadzone =
 * nothing selected, releasing/clicking there cancels.
 * Esc cancels. The game does not pause. The client only
 * sends the chosen action - the server re-validates
 * (WheelActionPacket). CLIENT ONLY.
 */
public class WheelScreen extends Screen {

    /** One wheel segment: label, accent colour, action. */
    public record Entry(String label, int accent,
                        WheelActionPacket.Action action) {}

    private static final int CYAN = 0xFF7FE7FF;
    private static final int AMBER = 0xFFFFB347;

    private final List<Entry> entries;
    private final long openedAtMs = System.currentTimeMillis();
    private int lastMouseX = -1;
    private int lastMouseY = -1;
    private boolean confirmed = false;
    /** Wheel key physically down (it is, at open). Guards
     *  keyPressed against GLFW key-REPEAT events while
     *  holding Y: only a fresh press after a tap-release
     *  confirms, repeats of the opening hold never do. */
    private boolean wheelKeyDown = true;

    private WheelScreen(List<Entry> entries) {
        super(Component.literal("Hidden Abilities"));
        this.entries = entries;
    }

    /**
     * Wheel entries for the local player's current state.
     * Empty = the wheel key does nothing. ARCHEART worn
     * (Battle + live locked suit, any Main Power - shared
     * suits included, same gate as the visor HUD) is the
     * only contributor today; other powers append their
     * entries here later.
     */
    public static List<Entry> entriesFor(OmniData data) {
        if (data == null || !data.canUseSuitAbilities()) {
            return List.of();
        }
        var mc = Minecraft.getInstance();
        boolean flying = mc.player != null
                && SuitClientState.isFlying(mc.player.getId());
        if (flying) {
            return List.of(
                    new Entry("Leave Suit", AMBER,
                            WheelActionPacket.Action.LEAVE_SUIT),
                    new Entry("Jets: Stop Flying", AMBER,
                            WheelActionPacket.Action.JETS_STOP),
                    new Entry(data.faceplateOpen
                                    ? "Faceplate Close"
                                    : "Faceplate Open",
                            CYAN,
                            WheelActionPacket.Action.FACEPLATE));
        }
        return List.of(
                new Entry("Leave Suit", AMBER,
                        WheelActionPacket.Action.LEAVE_SUIT),
                new Entry(data.faceplateOpen
                                ? "Faceplate Close"
                                : "Faceplate Open",
                        CYAN,
                        WheelActionPacket.Action.FACEPLATE));
    }

    /** Open the wheel if the current state has entries. */
    public static void openIfAny() {
        List<Entry> entries = entriesFor(ClientData.DATA);
        if (!entries.isEmpty()) {
            Minecraft.getInstance().setScreen(
                    new WheelScreen(entries));
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        // Suit left/destroyed/folded under an open wheel:
        // the entries are stale, close instead of offering
        // actions the server would refuse anyway.
        if (entriesFor(ClientData.DATA).isEmpty()) onClose();
    }

    private int selected() {
        if (lastMouseX < 0) return -1;
        return WheelLayout.selectedIndex(
                lastMouseX - width / 2.0,
                lastMouseY - height / 2.0,
                entries.size(), WheelLayout.DEADZONE);
    }

    /** Confirm the aimed entry (or cancel on deadzone). */
    private void confirmOrCancel() {
        int index = selected();
        if (index >= 0 && !confirmed) {
            confirmed = true;
            ModNetwork.CHANNEL.sendToServer(
                    new WheelActionPacket(
                            entries.get(index).action()));
        }
        onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY,
                                int button) {
        lastMouseX = (int) mouseX;
        lastMouseY = (int) mouseY;
        if (button == 0) {
            confirmOrCancel();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode,
                              int modifiers) {
        // Tap-Y flow: pressing the wheel key again while
        // open confirms the aimed entry (Esc is handled by
        // Screen itself -> onClose, no packet).
        if (ClientSetup.WHEEL.matches(keyCode, scanCode)) {
            if (!wheelKeyDown) {
                confirmOrCancel();
            }
            wheelKeyDown = true;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode,
                               int modifiers) {
        // Hold-Y flow: releasing the wheel key confirms.
        // A quick tap (<200ms, cursor still centred) keeps
        // the wheel open for the click flow instead of
        // opening and cancelling in the same gesture.
        if (ClientSetup.WHEEL.matches(keyCode, scanCode)) {
            wheelKeyDown = false;
            if (System.currentTimeMillis() - openedAtMs > 200) {
                confirmOrCancel();
            }
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY,
                       float partialTick) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        // Dim the world, never the vanilla dirt background:
        // the wheel floats over gameplay (no pause).
        g.fill(0, 0, width, height, 0x66000000);
        int cx = width / 2;
        int cy = height / 2;
        int outer = Math.max(44, Math.min(78,
                Math.min(width, height) / 2 - 28));
        int inner = 26;
        int selected = selected();
        drawSectors(g, cx, cy, inner, outer, selected);
        // Labels at each sector's mid-angle/radius.
        double labelR = (inner + outer) / 2.0;
        for (int i = 0; i < entries.size(); i++) {
            double angle = WheelLayout.midAngle(i, entries.size());
            int lx = cx + (int) Math.round(
                    Math.cos(angle) * labelR);
            int ly = cy + (int) Math.round(
                    Math.sin(angle) * labelR);
            boolean hot = i == selected;
            g.drawCenteredString(font, entries.get(i).label(),
                    lx, ly - 4,
                    hot ? 0xFFFFFFFF
                            : entries.get(i).accent());
        }
        // Centre: ONE clear mark only - the sector labels
        // already name the choices, so repeating the aimed
        // name here just duplicated it (dev15). Deadzone =
        // cancel cross, aimed = tick in the entry accent.
        g.fill(cx - inner + 4, cy - inner + 4,
                cx + inner - 4, cy + inner - 4, 0xCC0A141C);
        g.drawCenteredString(font,
                selected >= 0 ? "✓" : "✕", cx, cy - 4,
                selected >= 0
                        ? entries.get(selected).accent()
                        : 0xFF9FB6C4);
        // Tap/hold hint says which gesture is live right
        // now: still inside the 200ms tap window, holding
        // to aim, or tapped open waiting for a click.
        String key = ClientSetup.keyName(ClientSetup.WHEEL);
        long age = System.currentTimeMillis() - openedAtMs;
        String hint = !wheelKeyDown
                ? "Click = use · Esc cancel"
                : age <= 200
                        ? "Hold [" + key + "] + aim…"
                                + " tap = click mode"
                        : "Release [" + key + "] = use"
                                + " · centre = cancel";
        int hintW = font.width(hint);
        g.fill(cx - hintW / 2 - 6, cy + outer + 7,
                cx + hintW / 2 + 6, cy + outer + 22,
                0xCC0A141C);
        g.drawCenteredString(font, hint, cx, cy + outer + 10,
                0xFFD8F4FF);
        super.render(g, mouseX, mouseY, partialTick);
    }

    /** Filled ring sectors (triangle strips as quads),
     *  small angular gap between neighbours, aimed sector
     *  brighter + slightly larger. */
    private void drawSectors(GuiGraphics g, int cx, int cy,
                             int inner, int outer, int selected) {
        int count = entries.size();
        double sector = 2.0 * Math.PI / count;
        double gap = Math.min(0.05, sector * 0.06);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();
        Matrix4f mat = g.pose().last().pose();
        buffer.begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_COLOR);
        int steps = 28;
        for (int i = 0; i < count; i++) {
            boolean hot = i == selected;
            int accent = entries.get(i).accent();
            float r = ((accent >> 16) & 0xFF) / 255f;
            float gr = ((accent >> 8) & 0xFF) / 255f;
            float b = (accent & 0xFF) / 255f;
            // Idle sector: dark tint of its accent; aimed:
            // the accent itself, near-opaque.
            float cr = hot ? r : r * 0.25f + 0.03f;
            float cg = hot ? gr : gr * 0.25f + 0.05f;
            float cb = hot ? b : b * 0.25f + 0.07f;
            float alpha = hot ? 0.92f : 0.78f;
            double start = WheelLayout.midAngle(i, count)
                    - sector / 2.0 + gap;
            double end = WheelLayout.midAngle(i, count)
                    + sector / 2.0 - gap;
            double out = hot ? outer + 4 : outer;
            for (int s = 0; s < steps; s++) {
                double a0 = start + (end - start) * s / steps;
                double a1 = start + (end - start) * (s + 1) / steps;
                vertex(buffer, mat, cx, cy, inner, a0, cr, cg, cb, alpha);
                vertex(buffer, mat, cx, cy, out, a0, cr, cg, cb, alpha);
                vertex(buffer, mat, cx, cy, out, a1, cr, cg, cb, alpha);
                vertex(buffer, mat, cx, cy, inner, a1, cr, cg, cb, alpha);
            }
        }
        tesselator.end();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void vertex(BufferBuilder buffer, Matrix4f mat,
                               int cx, int cy, double radius,
                               double angle, float r, float g,
                               float b, float alpha) {
        buffer.vertex(mat,
                        (float) (cx + Math.cos(angle) * radius),
                        (float) (cy + Math.sin(angle) * radius),
                        0f)
                .color(r, g, b, alpha).endVertex();
    }
}
