package com.omni.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

import java.util.function.Supplier;

/**
 * Dev56: TITANFIST has NO stone man - just a huge rock
 * sliding/dropping onto the title + small rock parts on
 * the OK button; HEARTWOOD does not walk - it grows from
 * the title and spreads vines over the title letters.
 * Dev53 awakening screen: Codixel-method pixel character
 * (side-profile, bone-rigged limbs, hue-shift ramps, band
 * shading, selective outline - original sprites from
 * tools/make_pixel_sprites.py). Mob-inspired powers show
 * the Minecraft mob walking (Warden, Enderman, stray,
 * iron golem); other powers show a pixel player using the
 * power. Either way it traverses the tile left to right,
 * stops midway to use its signature move, continues to
 * the far side, then comes back the same way, in a loop.
 * Everything sits inside a themed box:
 * textured panel + border in the power colours, and the
 * OK button itself is coloured + textured per power.
 * Background theme follows the power name, no background
 * pixel animation. Screen stays until OK is clicked (Esc
 * does not close). Unlocking player only; chat clean;
 * game does not pause.
 */
public class PowerRevealHud extends Screen {
    private static final ResourceLocation FONT =
            new ResourceLocation("omni", "power_sans");
    /** Sprite sheet: 8 traverse + 8 signature frames. */
    static final int FRAME_PX = 64, FRAMES = 8;
    static final int SIG_FRAMES = 8;
    /** Stepped animation: one frame every 110ms (~9fps). */
    static final long FRAME_MS = 110;
    /** One leg: walk to centre, signature, walk to edge. */
    static final long WALK_MS = 1600;
    static final long SIG_MS = 1200;
    static final long LEG_MS = WALK_MS * 2 + SIG_MS;

    private final AwakeningNotifications.Spec spec;
    private final long startMs = System.currentTimeMillis();
    private boolean playedEnter, playedMotif;

    private PowerRevealHud(AwakeningNotifications.Spec spec) {
        super(Component.literal(spec.name()));
        this.spec = spec;
    }

    public static void show(String powerId) {
        var spec = AwakeningNotifications.get(powerId);
        if (spec == null) return;
        Minecraft.getInstance().setScreen(
                new PowerRevealHud(spec));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override protected void init() {
        float s = scale();
        int bw = (int) (92 * s), bh = (int) (24 * s);
        int bx = width / 2 - bw / 2;
        int by = (int) (height * 0.52f + 72 * s);
        addRenderableWidget(new OkButton(bx, by, bw, bh));
    }

    private void dismiss() {
        play(spec.exitSound(), 0.9f, 0.4f);
        Minecraft.getInstance().setScreen(null);
    }

    private float scale() {
        float s = Math.min(width / 760f, height / 430f);
        return Math.max(0.55f, Math.min(1.6f, s));
    }

    // ---- pure maths (unit-tested) ----
    public static float clamp01(float t) {
        return t < 0 ? 0 : Math.min(1, t);
    }

    public static float smooth(float t) {
        t = clamp01(t);
        return t * t * (3f - 2f * t);
    }

    public static float phase(float t, float from, float to) {
        return smooth((t - from) / (to - from));
    }

    /** Dev47 compat (tests): 3.4s fade curve. */
    public static float alphaFor(long elapsedMs) {
        if (elapsedMs < 0 || elapsedMs >= 3400) return 0f;
        if (elapsedMs < 450) return smooth(elapsedMs / 450f);
        if (elapsedMs > 2500)
            return 1f - smooth((elapsedMs - 2500) / 900f);
        return 1f;
    }

    /** Dev48 compat (tests): fade in/out over total. */
    public static float alphaFor(long elapsedMs, long totalMs) {
        if (elapsedMs < 0 || elapsedMs >= totalMs) return 0f;
        float t = elapsedMs / (float) totalMs;
        return Math.min(phase(t, 0f, 0.08f),
                1f - phase(t, 0.84f, 1f));
    }

    public static String spaced(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0) b.append(' ');
            b.append(s.charAt(i));
        }
        return b.toString();
    }

    /** True during the midway signature-move dwell. */
    public static boolean inSignature(long elapsedMs) {
        if (elapsedMs < 0) return false;
        long t = elapsedMs % LEG_MS;
        return t >= WALK_MS && t < WALK_MS + SIG_MS;
    }

    /** Stepped sprite frame: traverse frames 0-7 while
     *  walking, signature frames 8-15 midway. */
    public static int spriteFrame(long elapsedMs) {
        if (elapsedMs < 0) return 0;
        long t = elapsedMs % LEG_MS;
        if (t >= WALK_MS && t < WALK_MS + SIG_MS)
            return FRAMES + (int) Math.min(SIG_FRAMES - 1,
                    (t - WALK_MS) / (SIG_MS / SIG_FRAMES));
        return (int) ((elapsedMs / FRAME_MS) % FRAMES);
    }

    /** Traverse position -1..1: walk to centre, dwell for
     *  the signature move, walk to the far side, return. */
    public static float traverse(long elapsedMs) {
        if (elapsedMs < 0) return -1f;
        long leg = (elapsedMs / LEG_MS) % 2;
        long t = elapsedMs % LEG_MS;
        float p;
        if (t < WALK_MS) p = 0.5f * t / WALK_MS;
        else if (t < WALK_MS + SIG_MS) p = 0.5f;
        else p = 0.5f + 0.5f * (t - WALK_MS - SIG_MS)
                / WALK_MS;
        return leg == 0 ? -1f + p * 2f : 1f - p * 2f;
    }

    /** True while heading right (sprite unflipped). */
    public static boolean movingRight(long elapsedMs) {
        return ((elapsedMs / LEG_MS) % 2) == 0;
    }

    /** Dev56 owner: stonefist (just a huge rock) and wood
     *  (grows from the title) have NO traversing sprite
     *  and no tile - the title effect IS the animation. */
    public static boolean hasSprite(String powerId) {
        return !"stonefist".equals(powerId)
                && !"wood".equals(powerId);
    }

    private static int argb(float a, int rgb) {
        return ((int) (clamp01(a) * 255f) << 24)
                | (rgb & 0xFFFFFF);
    }

    private static int mix(int c1, int c2, float f) {
        int r = (int) (((c1 >> 16) & 255) * (1 - f)
                + ((c2 >> 16) & 255) * f);
        int g = (int) (((c1 >> 8) & 255) * (1 - f)
                + ((c2 >> 8) & 255) * f);
        int b = (int) ((c1 & 255) * (1 - f) + (c2 & 255) * f);
        return (r << 16) | (g << 8) | b;
    }

    private static float hash(int n) {
        n = (n ^ 61) ^ (n >>> 16);
        n = n + (n << 3);
        n = n ^ (n >>> 4);
        n = n * 0x27d4eb2d;
        n = n ^ (n >>> 15);
        return (n & 0xFFFF) / 65535f;
    }

    private static void play(Supplier<SoundEvent> s,
                             float pitch, float vol) {
        try {
            SoundEvent e = s == null ? null : s.get();
            if (e != null) Minecraft.getInstance()
                    .getSoundManager().play(
                            SimpleSoundInstance.forUI(
                                    e, pitch, vol));
        } catch (Exception ignored) {
            // A missing sound must never break the reveal.
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY,
                       float partialTick) {
        long elapsed = System.currentTimeMillis() - startMs;
        if (!playedEnter && elapsed > 120) {
            playedEnter = true;
            play(spec.enterSound(), spec.enterPitch(), 0.55f);
        }
        if (!playedMotif && elapsed > WALK_MS + 150) {
            playedMotif = true;
            play(spec.motifSound(), spec.motifPitch(), 0.5f);
        }
        float s = scale();
        float a = phase(elapsed / 900f, 0f, 1f); // fade in, stay
        float cx = width / 2f, cy = height * 0.52f;
        drawBackdrop(g, s, a);
        // Owner dev55: NO box outline ("eww") - themed
        // backdrop + tile + textured OK only.
        if (hasSprite(spec.powerId())) {
            drawTile(g, cx, cy, s, a);
            drawSprite(g, elapsed, cx, cy, s, a);
        }
        drawText(g, elapsed, cx, cy, s, a);
        super.render(g, mouseX, mouseY, partialTick);
    }

    /** Themed backdrop: deep tint of the power + accent
     *  glow + vignette + static grain. No pixel animation. */
    private void drawBackdrop(GuiGraphics g, float s, float a) {
        int base = mix(0x050B16, spec.deep(), 0.45f);
        g.fill(0, 0, width, height, argb(a * 0.95f, base));
        float gx = width / 2f, gy = height * 0.66f;
        float maxRx = width * 0.55f, maxRy = height * 0.42f;
        int col = mix(spec.primary(), 0xFFB35C, 0.35f);
        int cols = 56, rows = 30;
        for (int j = 0; j < rows; j++) {
            float fy = (j + 0.5f) / rows * 2 - 1;
            for (int i = 0; i < cols; i++) {
                float fx = (i + 0.5f) / cols * 2 - 1;
                float d2 = fx * fx + fy * fy;
                if (d2 >= 1) continue;
                float fall = 1 - d2;
                g.fill((int) (gx - maxRx + 2 * maxRx * i / cols),
                        (int) (gy - maxRy + 2 * maxRy * j / rows),
                        (int) (gx - maxRx + 2 * maxRx * (i + 1) / cols),
                        (int) (gy - maxRy + 2 * maxRy * (j + 1) / rows),
                        argb(a * 0.14f * fall * fall, col));
            }
        }
        int steps = 28;
        for (int i = 0; i < steps; i++) {
            float f = 1 - i / (float) steps;
            int vc = argb(a * 0.30f * f * f, 0x02040A);
            int ex = (int) (width * 0.20f * i / steps);
            int ey = (int) (height * 0.20f * i / steps);
            int ex2 = (int) (width * 0.20f * (i + 1) / steps);
            int ey2 = (int) (height * 0.20f * (i + 1) / steps);
            g.fill(ex, 0, ex2, height, vc);
            g.fill(width - ex2, 0, width - ex, height, vc);
            g.fill(0, ey, width, ey2, vc);
            g.fill(0, height - ey2, width, height - ey, vc);
        }
        for (int i = 0; i < 420; i++) { // static grain
            float x = hash(i * 37 + 11) * width;
            float y = hash(i * 53 + 7) * height;
            int sz = hash(i * 71) > 0.85f ? 2 : 1;
            g.fill((int) x, (int) y, (int) x + sz, (int) y + sz,
                    argb(a * 0.08f, 0xFFFFFF));
        }
    }

    /**
     * OK button coloured + textured per power (owner dev52):
     * primary-to-secondary banded fill, pixel speckle, top
     * highlight / bottom shade, accent border; hover lifts
     * the fill and brightens the border. Dark text for
     * contrast on every power colour.
     */
    private class OkButton extends Button {
        OkButton(int x, int y, int w, int h) {
            super(x, y, w, h, Component.literal("OK"),
                    b -> dismiss(), DEFAULT_NARRATION);
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX,
                                 int mouseY, float partial) {
            int x = getX(), y = getY(), w = width, h = height;
            boolean hover = isHoveredOrFocused();
            int bands = 6;
            for (int i = 0; i < bands; i++) {
                float f = i / (float) (bands - 1);
                int col = mix(spec.primary(), spec.secondary(),
                        f * 0.85f);
                if (hover) col = mix(col, 0xFFFFFF, 0.18f);
                int by0 = y + h * i / bands;
                int by1 = y + h * (i + 1) / bands;
                g.fill(x, by0, x + w, by1, argb(0.96f, col));
            }
            int px = Math.max(2, h / 9);
            for (int i = 0; i < 46; i++) {
                int sx = x + (int) (hash(i * 31 + 7) * (w - px));
                int sy = y + (int) (hash(i * 47 + 3) * (h - px));
                g.fill(sx, sy, sx + px, sy + px,
                        argb(0.16f, i % 2 == 0
                                ? 0xFFFFFF : spec.deep()));
            }
            g.fill(x, y, x + w, y + 2, argb(0.55f, 0xFFFFFF));
            g.fill(x, y + h - 3, x + w, y + h,
                    argb(0.45f, spec.deep()));
            int border = argb(1f, hover ? 0xFFFFFF
                    : spec.secondary());
            g.fill(x, y, x + w, y + 2, border);
            g.fill(x, y + h - 2, x + w, y + h, border);
            g.fill(x, y, x + 2, y + h, border);
            g.fill(x + w - 2, y, x + w, y + h, border);
            var mc = Minecraft.getInstance();
            Component label = Component.literal("OK")
                    .withStyle(Style.EMPTY.withFont(FONT));
            float ts = Math.max(1.1f, h / 15f);
            int tw = mc.font.width(label);
            var pose = g.pose();
            pose.pushPose();
            pose.translate(x + w / 2f, y + h / 2f, 0);
            pose.scale(ts, ts, 1);
            g.drawString(mc.font, label, -tw / 2, -4,
                    argb(1f, 0x0A1428), false);
            pose.popPose();
        }
    }

    /** Chunky pixel tile/platform the character walks on. */
    private void drawTile(GuiGraphics g, float cx, float cy,
                          float s, float a) {
        float hw = 150 * s, topY = cy - 44 * s;
        int topH = Math.max(4, (int) (8 * s));
        int faceH = Math.max(6, (int) (14 * s));
        int topCol = mix(spec.deep(), spec.primary(), 0.35f);
        int faceCol = mix(spec.deep(), 0x05080F, 0.45f);
        g.fill((int) (cx - hw), (int) topY, (int) (cx + hw),
                (int) topY + topH, argb(a, topCol));
        g.fill((int) (cx - hw), (int) topY + topH,
                (int) (cx + hw), (int) topY + topH + faceH,
                argb(a, faceCol));
        g.fill((int) (cx - hw), (int) topY, (int) (cx + hw),
                (int) topY + 2, argb(a, spec.primary()));
        // Hard pixel speckle on the tile face (static).
        int px = Math.max(2, (int) (3 * s));
        for (int i = 0; i < 38; i++) {
            float x = cx - hw + hash(i * 41 + 3) * hw * 2;
            float y = topY + 2 + hash(i * 67 + 9)
                    * (topH + faceH - 4);
            g.fill((int) x, (int) y, (int) x + px, (int) y + px,
                    argb(a * 0.30f, spec.secondary()));
        }
        // End caps so the traverse ends read as tile edges.
        g.fill((int) (cx - hw), (int) topY - 4, (int) (cx - hw) + 3,
                (int) topY + topH + faceH, argb(a, spec.primary()));
        g.fill((int) (cx + hw) - 3, (int) topY - 4, (int) (cx + hw),
                (int) topY + topH + faceH, argb(a, spec.primary()));
    }

    /** Pixel character traversing the tile, stepped frames,
     *  flipped when walking back. Nearest-neighbor scale. */
    private void drawSprite(GuiGraphics g, long elapsed,
                            float cx, float cy, float s, float a) {
        float in = phase(elapsed / 700f, 0.15f, 1f);
        if (in <= 0.01f) return;
        ResourceLocation tex = new ResourceLocation("omni",
                "textures/gui/awakening_pixel/"
                        + spec.powerId() + ".png");
        int size = Math.round(118f * s);
        float range = 150 * s - size * 0.42f;
        float x = cx + traverse(elapsed) * range;
        x = Math.round(x / 2f) * 2f; // stepped movement
        float feetY = cy - 44 * s;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, feetY - size
                + (1 - in) * 10 * s, 0);
        if (!movingRight(elapsed)) pose.scale(-1, 1, 1);
        RenderSystem.enableBlend();
        // Flipped walk-back quad reverses winding: no cull.
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1f, 1f, 1f, a * in);
        g.blit(tex, -size / 2, 0, size, size,
                spriteFrame(elapsed) * FRAME_PX, 0,
                FRAME_PX, FRAME_PX,
                FRAME_PX * (FRAMES + SIG_FRAMES), FRAME_PX);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableCull();
        pose.popPose();
    }

    private void drawText(GuiGraphics g, long elapsed,
                          float cx, float cy, float s, float a) {
        Minecraft mc = Minecraft.getInstance();
        float nameIn = phase(elapsed / 900f, 0.25f, 0.75f);
        float subIn = phase(elapsed / 900f, 0.5f, 1f);
        if (nameIn <= 0) return;
        float panelW = Math.min(width * 0.66f, 440f * s);
        Component name = Component.literal(spec.name())
                .withStyle(Style.EMPTY.withFont(FONT));
        float scale = 3.6f * s * (0.94f + 0.06f * nameIn);
        int tw = mc.font.width(name);
        if (tw * scale > panelW * 0.84f) scale = panelW * 0.84f / tw;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy + 2 * s + (1 - nameIn) * 5 * s, 0);
        pose.scale(scale, scale, 1);
        int glow = argb(a * nameIn * 0.12f, spec.primary());
        g.drawString(mc.font, name, -tw / 2 - 1, -4, glow, false);
        g.drawString(mc.font, name, -tw / 2 + 1, -4, glow, false);
        g.drawString(mc.font, name, -tw / 2, -5, glow, false);
        g.drawString(mc.font, name, -tw / 2, -3, glow, false);
        g.drawString(mc.font, name, -tw / 2, -4,
                argb(a * nameIn, 0xFFFFFF), false);
        pose.popPose();
        // HEARTWOOD (owner): vines grow and spread over the
        // title text itself, leaves + blooms, looping.
        if ("wood".equals(spec.powerId()))
            drawTitleVines(g, elapsed, cx, cy + 2 * s, s,
                    a * nameIn, tw * scale, scale);
        // WINTERFALL (owner): snow falls onto the title and
        // collects on top of the letters like a roof, loop.
        if ("frost".equals(spec.powerId()))
            drawTitleSnow(g, elapsed, cx, cy + 2 * s, s,
                    a * nameIn, tw * scale, scale);
        // TITANFIST (owner): rock slide from top, big rock
        // drops on title, small stones under it + on OK.
        if ("stonefist".equals(spec.powerId()))
            drawTitleRocks(g, elapsed, cx, cy + 2 * s, s,
                    a * nameIn, tw * scale, scale);
        if (subIn <= 0) return;
        String sub = spaced(spec.subtitle());
        Component subC = Component.literal(sub)
                .withStyle(Style.EMPTY.withFont(FONT));
        float ss = 0.95f * s;
        int sw = mc.font.width(subC);
        if (sw * ss > panelW * 0.78f) ss = panelW * 0.78f / sw;
        float pillW = sw * ss + 34 * s, pillH = 22 * s;
        float pillY = cy + 34 * s + (1 - subIn) * 4 * s;
        int strips = 24;
        for (int i = 0; i < strips; i++) {
            float f = i / (float) strips;
            int col = mix(spec.primary(), spec.secondary(), f);
            g.fill((int) (cx - pillW / 2 + pillW * f),
                    (int) (pillY - pillH / 2
                            + (f < 0.04f || f > 0.92f
                            ? pillH * 0.22f : 0)),
                    (int) (cx - pillW / 2 + pillW * (f + 1f / strips)) + 1,
                    (int) (pillY + pillH / 2
                            - (f < 0.04f || f > 0.92f
                            ? pillH * 0.22f : 0)),
                    argb(a * subIn * 0.92f, col));
        }
        pose.pushPose();
        pose.translate(cx, pillY, 0);
        pose.scale(ss, ss, 1);
        g.drawString(mc.font, subC, -sw / 2, -4,
                argb(a * subIn, 0x0A1428), false);
        pose.popPose();
    }

    /** HEARTWOOD title vines: tendrils grow in from both
     *  ends along the top and bottom of the title text,
     *  curling over the letters, sprouting leaves and pink
     *  blooms as they spread; full cover holds, then the
     *  loop regrows. Pure growth maths in vineGrowth(). */
    public static float vineGrowth(long elapsedMs) {
        long loop = LEG_MS * 2; // one full traverse round trip
        float t = (elapsedMs % loop) / (float) loop;
        if (t < 0.72f) return smooth(t / 0.72f);
        if (t < 0.9f) return 1f;
        return 1f - smooth((t - 0.9f) / 0.1f);
    }

    private void drawTitleVines(GuiGraphics g, long elapsed,
                                float cx, float ty, float s,
                                float a, float titleW,
                                float scale) {
        float grow = vineGrowth(elapsed);
        if (grow <= 0.01f) return;
        float half = titleW / 2f + 14 * s;
        float topY = ty - 3.4f * scale, botY = ty + 2.4f * scale;
        int vine = argb(a, 0x2E7D32), vineHi = argb(a, 0x57B84A);
        int leaf = argb(a, 0x74D95E), bloom = argb(a, 0xF28BB4);
        int bloomCore = argb(a, 0xFFF3B0);
        int thick = Math.max(3, (int) (3.4f * s));
        // Sprout crown where the vines burst from the
        // middle of the title, growing with the loop.
        float sproutH = grow * 20 * s;
        for (int i = -2; i <= 2; i++) {
            float sx = cx + i * 5 * s;
            float sh = sproutH * (1f - Math.abs(i) * 0.18f);
            g.fill((int) sx, (int) (topY - sh),
                   (int) sx + thick, (int) topY + 4,
                   i == 0 ? vineHi : vine);
            int ls = Math.max(3, (int) (5 * s));
            g.fill((int) sx - ls / 2, (int) (topY - sh) - ls,
                   (int) sx + ls / 2, (int) (topY - sh), leaf);
        }
        // Four tendrils: top-left, top-right, bottom-left,
        // bottom-right, each covering its half as grow rises.
        for (int side = 0; side < 2; side++) {
            float dir = side == 0 ? 1f : -1f;
            for (int row = 0; row < 2; row++) {
                float baseY = row == 0 ? topY : botY;
                float phase = side * 1.7f + row * 2.9f;
                int steps = 46;
                int shown = (int) (steps * grow);
                // Dev56: vines GROW FROM the title itself -
                // sprout at the centre of the letters and
                // spread outward over the title both ways.
                float prevX = cx, prevY = baseY;
                for (int i = 1; i <= shown; i++) {
                    float t = i / (float) steps;
                    float x = cx + dir * half * t;
                    float y = baseY + (float) Math.sin(
                            t * 9 + phase) * 4.5f * s
                            + (row == 0 ? 1 : -1)
                            * (float) Math.sin(t * Math.PI)
                            * 3f * s;
                    // segment as stepped squares (pixel vine)
                    int seg = 5;
                    for (int k = 0; k < seg; k++) {
                        float f = k / (float) seg;
                        int sx = (int) (prevX + (x - prevX) * f);
                        int sy = (int) (prevY + (y - prevY) * f);
                        g.fill(sx, sy, sx + thick, sy + thick,
                                k == 0 ? vineHi : vine);
                    }
                    // leaf every few steps once grown past
                    if (i % 5 == 2) {
                        int lx = (int) x, ly = (int) y
                                + (row == 0 ? -6 : 3);
                        int ls = Math.max(4, (int) (6.5f * s));
                        g.fill(lx, ly, lx + ls, ly + ls - 1, leaf);
                        g.fill(lx + 1, ly - 2, lx + ls - 1, ly,
                                vineHi);
                    }
                    // bloom near tendril tips / sparse along
                    if (i % 13 == 7 || i == shown) {
                        int bx = (int) x, by = (int) y - 3;
                        int bs = Math.max(3, (int) (4f * s));
                        g.fill(bx - bs, by, bx, by + bs, bloom);
                        g.fill(bx, by - bs, bx + bs, by, bloom);
                        g.fill(bx, by, bx + bs, by + bs, bloom);
                        g.fill(bx - 1, by - 1, bx + 2, by + 2,
                                bloomCore);
                    }
                    prevX = x;
                    prevY = y;
                }
            }
        }
    }

    /** Snow build-up 0..1 over the same loop: collects,
     *  holds thick, melts away, resets (owner loop). */
    public static float snowBuild(long elapsedMs) {
        return vineGrowth(elapsedMs);
    }

    private void drawTitleSnow(GuiGraphics g, long elapsed,
                               float cx, float ty, float s,
                               float a, float titleW,
                               float scale) {
        float build = snowBuild(elapsed);
        float half = titleW / 2f;
        float topY = ty - 3.6f * scale;
        int snow = argb(a, 0xFFFFFF);
        int shade = argb(a * 0.9f, 0xC9E6F5);
        // Falling flakes above/around the title.
        for (int i = 0; i < 90; i++) {
            float fx = cx - half - 26 * s
                    + hash(i * 43 + 7) * (titleW + 52 * s);
            float fall = (hash(i * 59 + 3)
                    + elapsed / 2600f * (0.6f + hash(i * 17)))
                    % 1f;
            float fy = topY - 64 * s + fall * 78 * s;
            float drift = (float) Math.sin(
                    elapsed / 700f + i) * 3 * s;
            int sz = hash(i * 71) > 0.8f ? 3 : 2;
            g.fill((int) (fx + drift), (int) fy,
                   (int) (fx + drift) + sz, (int) fy + sz,
                   argb(a * 0.85f, 0xFFFFFF));
        }
        if (build <= 0.01f) return;
        // Snow cap collecting on top of the letters: uneven
        // roof-like ridge, thicker in the middle of each
        // letter span, icicles hanging at the ends.
        int cols = 72;
        for (int i = 0; i < cols; i++) {
            float t = i / (float) cols;
            float x = cx - half + titleW * t;
            float ridge = 0.55f + 0.45f * (float) Math.sin(
                    t * 22f) * (float) Math.sin(t * 7f + 1.3f);
            float hgt = build * scale * (2.2f + 3.4f * ridge)
                    * (0.75f + 0.25f * hash(i * 31));
            int wdt = (int) (titleW / cols) + 1;
            g.fill((int) x, (int) (topY - hgt),
                   (int) x + wdt, (int) topY + 2, snow);
            g.fill((int) x, (int) (topY - hgt),
                   (int) x + wdt, (int) (topY - hgt) + 2,
                   argb(a, 0xFFFFFF));
            if (i % 6 == 3 && build > 0.45f) {
                // icicle drip under cap edge
                int il = (int) (build * 7 * s
                        * (0.5f + hash(i * 13)));
                g.fill((int) x + 1, (int) topY + 2,
                       (int) x + 3, (int) topY + 2 + il, shade);
            }
        }
        // Settled drifts at both ends of the title.
        for (int side = 0; side < 2; side++) {
            float ex = cx + (side == 0 ? -half : half);
            float r = build * 13 * s;
            for (int k = 0; k < 5; k++) {
                float f = k / 5f;
                g.fill((int) (ex - r * (1 - f)),
                       (int) (topY - r * 0.42f * (1 - f)),
                       (int) (ex + r * (1 - f)),
                       (int) topY + 2, k % 2 == 0 ? snow : shade);
            }
        }
    }

    /** Rock drop 0..1: slides in from top, falls, lands
     *  on the title with a small bounce, holds, loop. */
    public static float rockDrop(long elapsedMs) {
        long loop = LEG_MS * 2;
        float t = (elapsedMs % loop) / (float) loop;
        if (t < 0.30f) { // accelerating fall
            float f = t / 0.30f;
            return f * f;
        }
        if (t < 0.42f) { // bounce settle
            float f = (t - 0.30f) / 0.12f;
            return 1f - 0.10f * (float) Math.sin(f * Math.PI)
                    * (1f - f);
        }
        if (t < 0.9f) return 1f;
        return 1f - smooth((t - 0.9f) / 0.1f);
    }

    private void drawTitleRocks(GuiGraphics g, long elapsed,
                                float cx, float ty, float s,
                                float a, float titleW,
                                float scale) {
        float drop = rockDrop(elapsed);
        float topY = ty - 3.6f * scale;
        int rock = argb(a, 0x8A8F98), rockDark = argb(a, 0x565B63);
        int rockHi = argb(a, 0xC7CCD4), amber = argb(a, 0xFFB347);
        // Small stones scattered under the title / on letters.
        for (int i = 0; i < 14; i++) {
            float x = cx - titleW / 2
                    + hash(i * 37 + 5) * titleW;
            float y = ty + 4.5f * scale
                    + hash(i * 53) * 4 * s;
            int sz = Math.max(2, (int) ((2 + hash(i * 71) * 3) * s));
            g.fill((int) x, (int) y, (int) x + sz,
                   (int) y + sz - 1, i % 2 == 0 ? rock : rockDark);
            g.fill((int) x, (int) y, (int) x + sz, (int) y + 1,
                   rockHi);
        }
        // Small rock parts on top of the OK button,
        // appearing as the huge rock lands (its fragments).
        float okTop = height * 0.52f + 72 * s;
        int okStones = (int) Math.round(drop * 7);
        for (int i = 0; i < okStones; i++) {
            float x = cx - 38 * s + i * 14 * s
                    + hash(i * 29) * 6 * s;
            int sz = Math.max(5, (int) ((5 + hash(i * 43) * 4) * s));
            g.fill((int) x, (int) okTop - sz + 2,
                   (int) x + sz + 3, (int) okTop + 2,
                   i % 2 == 0 ? rockDark : rock);
            g.fill((int) x, (int) okTop - sz + 2,
                   (int) x + sz + 3, (int) okTop - sz + 5, rockHi);
        }
        if (drop <= 0.01f) return;
        // Slide streaks / falling pebbles above the rock.
        float rockW = 118 * s, rockH = 82 * s; // HUGE rock, no stone man
        float landY = topY - rockH + 8 * s;
        float startY = topY - 230 * s;
        float ry = startY + (landY - startY) * drop;
        float rx = cx + titleW * 0.18f
                + (1 - drop) * -30 * s; // slides in sideways
        for (int i = 0; i < 10; i++) {
            float px = rx - rockW / 2 + hash(i * 41) * rockW;
            float py = ry - 8 * s - hash(i * 61) * 34 * s
                    * (1 - drop * 0.6f);
            int sz = Math.max(2, (int) (3 * s));
            g.fill((int) px, (int) py, (int) px + sz,
                   (int) py + sz + 4, rockDark);
        }
        // Big rock: faceted boulder resting on the title.
        int x0 = (int) (rx - rockW / 2), y0 = (int) ry;
        int x1 = (int) (rx + rockW / 2), y1 = (int) (ry + rockH);
        // Faceted boulder: irregular stepped silhouette,
        // light top-left facet, mid face, dark right/bottom
        // facet - reads as a huge rock, not a box/man.
        float[] insetL = {0.34f, 0.18f, 0.06f, 0.0f, 0.02f,
                0.0f, 0.05f, 0.14f};
        float[] insetR = {0.22f, 0.08f, 0.02f, 0.06f, 0.0f,
                0.04f, 0.10f, 0.20f};
        for (int row = 0; row < 8; row++) {
            float f = row / 8f;
            int lx = x0 + (int) (insetL[row] * rockW);
            int rx2 = x1 - (int) (insetR[row] * rockW);
            int yy0 = y0 + (int) (rockH * f);
            int yy1 = y0 + (int) (rockH * (f + 0.125f)) + 1;
            int split = lx + (int) ((rx2 - lx)
                    * (0.58f - row * 0.03f));
            g.fill(lx, yy0, split, yy1,
                    row < 2 ? rockHi : rock);
            g.fill(split, yy0, rx2, yy1,
                    row < 2 ? rock : rockDark);
            // speckle texture per facet
            for (int k = 0; k < 4; k++) {
                int sx = lx + (int) (hash(row * 31 + k * 17)
                        * Math.max(1, rx2 - lx - 4));
                g.fill(sx, yy0 + 2, sx + 3, yy0 + 5,
                        k % 2 == 0 ? rockDark : rockHi);
            }
        }
        // cracks + amber core glint
        g.fill(x0 + (int) (rockW * 0.42f), y0 + (int) (rockH * 0.3f),
               x0 + (int) (rockW * 0.42f) + 3,
               y0 + (int) (rockH * 0.62f), rockDark);
        g.fill(x0 + (int) (rockW * 0.42f), y0 + (int) (rockH * 0.55f),
               x0 + (int) (rockW * 0.62f),
               y0 + (int) (rockH * 0.55f) + 3, rockDark);
        g.fill((int) rx - 3, (int) (ry + rockH * 0.42f),
               (int) rx + 3, (int) (ry + rockH * 0.42f) + 5,
               amber);
        // dust burst at landing
        if (drop > 0.86f) {
            for (int i = 0; i < 12; i++) {
                float dx = (hash(i * 47) - 0.5f) * rockW * 1.7f;
                float dy = hash(i * 67) * 8 * s;
                int sz = Math.max(2, (int) (3 * s));
                g.fill((int) (rx + dx), (int) (topY + 2 - dy),
                       (int) (rx + dx) + sz,
                       (int) (topY + 2 - dy) + sz,
                       argb(a * 0.55f, 0xB8BDC6));
            }
        }
    }
}
