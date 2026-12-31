package com.omni.client;

import com.omni.capability.OmniData;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitAbility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.List;

/**
 * ARCHEART visor HUD (dev8, layout fixed dev9): drawn ONLY
 * while a suit is worn in Battle mode with the faceplate
 * CLOSED. Faceplate OPEN hides the whole suit HUD (owner
 * spec) except the dead-suit exit hint, because a dead suit
 * you cannot move in must always tell you how to get out.
 * Normal mode never reaches here (suit worn = Battle), and
 * ClientSetup's generic ability bar steps aside whenever a
 * suit is worn - any Main Power or none - so slot icons are
 * never double-drawn.
 *
 * Layout (dev9, owner playtest: dev8 icons sat bottom-centre
 * ON the hearts/armor/hunger rows): the 5 slot icons use
 * the SAME bottom-right vertical column as every other
 * power's ability bar - slot 1 top, empty slot 5 bottom,
 * column bottom at height-18, right edge at width-6. The
 * vertical Power bar sits immediately left of the column
 * (where the stamina bar sits for other powers) with the
 * dust count pill left of its foot. The header panel sits
 * LEFT of the column (right edge width-40, clear of the
 * Power bar and the icons), width-capped so it never
 * reaches mid-screen: suit name, selected ability + cast
 * key + Power cost, and the keys wrapped to at most two
 * short lines (flight hint while flying), every line
 * scale-to-fit exact, never truncated. Vanilla
 * hearts/armor/hunger/hotbar/XP all live centre-screen
 * (x within width/2 +- 91, y below height-77 even with 5
 * high-HP heart rows), so at GUI scale 2 (640x360) and 3
 * (426x240) nothing here can touch them: column x starts
 * at width-26, Power bar at width-36, dust pill ends at
 * width-40, header bottom is height-133 and its left edge
 * stays right of width/2 (GUI 3: x217..386, top y58 with
 * two key lines, below the warning/target pills).
 * Warnings stay top-centre. Dev22: no compass/scanner
 * feature passives - coords/target/condition are core.
 *
 * Richer visor (dev12), same worn+closed gate:
 *  - coordinates pill top-left (6,6): XYZ + dimension /
 *    biome below, strings rebuilt only when the block
 *    position changes (checked 7x/sec);
 *  - looking-at pill top-right (right edge width-6, y6,
 *    two lines: name / detail), own 32-block raycast
 *    cached at 4x/sec, nothing when looking at air; it
 *    drops below vanilla effect icons when any are active.
 *    Blocks: hardness + tool hint. Mobs: HP + distance.
 *    Players: name + distance ONLY (no HP/power leak);
 *  - suit-condition panel left-middle (x6, w132, top at
 *    height/2-24 clamped above the vanilla rows): label +
 *    % + bar (green >60, amber 30-60, red <30, pulsing
 *    with warning icon <15, SUIT CRITICAL <5), then the
 *    situation feed - current action always shown (Dead
 *    suit/Casting/Afterburner/Descending/Hover/Flying/
 *    Grounded), a low-condition sputter/efficiency line
 *    under 30, and the last damage source expiring 6s
 *    after the hit. Condition data comes from
 *    SuitClientState.suitHp/suitMaxHp/lastDamageLabel/
 *    lastDamageAtMs (unsynced max<=0 reads 100%).
 * The warning pill drops from y24 to y38 when the
 * two-line target pill would reach it. Hearts/hotbar
 * (centre, y>=height-77), the right ability column and
 * the header are untouched by all of it.
 *
 * Cooldown data: OmniData.suitAbilityCooldownEnd is the
 * ability-keyed map, serialised into the SyncDataPacket
 * tag (SuitAbilities.cast syncs right after setting
 * it), so the sweep below is live. abilityCooldownEnd[slot]
 * stays as a fallback. Logout/death reset semantics are
 * kept server-side (ModEvents clears on login/respawn/
 * logout).
 * CLIENT ONLY.
 */
public final class VisorHud {
    private VisorHud() {}

    private static final int CYAN = 0xFF7FE7FF;
    private static final int CYAN_DIM = 0xFF6FB6CC;
    private static final int PANEL = 0x8C0A141C;
    private static final int RED = 0xFFFF5555;
    private static final int AMBER = 0xFFFFAA22;
    private static final int GOLD = AbilityOutline.ULTIMATE_GOLD;
    private static final int GREEN = 0xFF55E07A;
    private static final int WHITE = 0xFFFFFFFF;

    /** Side pills (coords/target) need this much GUI width;
     *  below it they step aside
     *  rather than overlap (tiny window / huge GUI scale). */
    private static final int SIDE_PILLS_MIN_W = 360;
    /** Condition panel geometry (left-middle). */
    private static final int COND_X = 6;
    private static final int COND_W = 152; // dev25 SUIT% + Afterburner no overlap
    /** Panel height: base (label/bar/action) + 12 per
     *  extra feed line (low-condition, last hit). */
    private static final int COND_H = 26;
    private static final int COND_H_MAX = 74; // +temp +speed rows
    /** Last-hit feed line lifetime. */
    private static final long HIT_FEED_MS = 6000L;

    /** Ability icon column geometry (shared with the header
     *  and Power bar so the three never drift apart). */
    private static final int SLOT = 20;
    private static final int GAP = 3;
    private static final int COLUMN_H = 5 * SLOT + 4 * GAP;

    /** Smoothed Power display (lerps every frame, like the
     *  generic bar's stamina). */
    private static float shownPower = -1f;
    private static final net.minecraft.world.item.ItemStack
            REDSTONE_ICON = new net.minecraft.world.item.ItemStack(
                    net.minecraft.world.item.Items.REDSTONE);

    // --- dev12 caches (no per-frame string/raycast work) ---
    private static String coordsText = "";
    private static String coordsSubText = "";
    private static long coordsCheckedAtMs = 0L;
    private static int coordsX, coordsY, coordsZ;
    /** Cache key also carries dimension + biome (QA dev12):
     *  a portal can land on the exact same XYZ in another
     *  dimension, and XYZ alone would keep the stale
     *  dimension/biome sub-line. */
    private static String coordsDimKey = "";
    private static String coordsBiomeKey = "";
    private static boolean coordsInit = false;
    /** Looking-at cache, refreshed 4x/sec; empty = air. */
    private static String targetName = "";
    private static int targetNameColor = WHITE;
    private static String targetDetail = "";
    private static int targetDetailColor = 0xFFC6C6DA;
    private static ItemStack targetIcon = ItemStack.EMPTY;
    private static long targetCheckedAtMs = 0L;
    /** Smoothed condition fraction for the bar (like Power). */
    private static float shownCondition = -1f;
    /** Controls-hint auto-hide (dev14): signature of the
     *  hint currently shown + when it (re)appeared. A new
     *  signature (fly/land/select/state change) re-shows
     *  it; warnings are sticky and never fade. */
    private static String controlsSignature = "";
    private static long controlsShownAtMs = 0L;

    public static final IGuiOverlay OVERLAY =
            (gui, graphics, partialTick, width, height) ->
                    render(graphics, partialTick, width, height);

    /** Suit worn in Battle (the visor exists at all). */
    public static boolean suitWorn() {
        return ClientData.DATA.canUseSuitAbilities();
    }

    private static void render(GuiGraphics g, float partialTick,
                               int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        OmniData data = ClientData.DATA;
        if (mc.player == null || mc.level == null
                || mc.options.hideGui || !data.canUseSuitAbilities()) {
            // No stale target/coords flash on the next suit-up.
            targetName = "";
            targetCheckedAtMs = 0L;
            coordsInit = false;
            shownCondition = -1f;
            return;
        }
        // Faceplate open: NO suit HUD (no icons, no Power
        // bar, no compass) - the visor is off, that is the
        // behaviour. Only the dead-suit exit hint survives,
        // top-centre where the closed-faceplate warnings
        // live (dev9: it used to sit at height-68, on the
        // high-HP heart rows).
        if (data.faceplateOpen) {
            targetName = "";
            targetCheckedAtMs = 0L;
            int hintY = HudLayout.stackTop(
                    !mc.player.getActiveEffects().isEmpty());
            if (data.isSuitDead()) {
                // Warning: stays until the suit is exited.
                drawTopRightPill(g, mc, width, hintY,
                        deadHint(), RED);
            } else if (ClientSetup.flightHint() != null) {
                // Blocked double-jump reason survives the
                // open faceplate too (flight fix); timed
                // auto-hide in ClientSetup.
                drawTopRightPill(g, mc, width, hintY,
                        ClientSetup.flightHint(), AMBER);
            } else if (ClientSetup.faceplateHint() != null) {
                // Just toggled open: brief actual-keys
                // confirmation (also the close hint - the
                // open plate has no other suit HUD); timed
                // auto-hide in ClientSetup.
                drawTopRightPill(g, mc, width, hintY,
                        ClientSetup.faceplateHint(), CYAN);
            }
            return;
        }

        boolean sidePills = width >= SIDE_PILLS_MIN_W;
        if (sidePills) refreshTarget(mc, partialTick);
        // Layout negotiation (dev12): the two-line target
        // pill (y6..32, lower with effect icons) can reach
        // the centred warning pill at narrow widths, so the
        // warning drops to y38. Wide screens keep dev9.
        int targetY = targetY(mc);
        boolean targetShown = sidePills && !targetName.isEmpty();
        // Controls/buttons hint (dev14): TOP-RIGHT stack,
        // directly under the look-at pill (or at the stack
        // top when looking at air), actual bindings,
        // auto-hiding after a few seconds unless it is a
        // warning. Layout maths in HudLayout (tested).
        ControlsHint controls = controlsHint(mc, data);
        int controlsY = HudLayout.controlsY(targetY,
                targetShown);
        int controlsCapW = HudLayout.panelWidthCap(width);
        List<String> controlLines = wrapKeySegments(mc,
                controls.segments(), controlsCapW - 10);
        float controlsAlpha = controlsAlpha(controls, data);
        int controlsH = HudLayout.controlsHeight(
                controlLines.size());
        int controlsBottom = controlsAlpha > 0.03f
                ? controlsY + controlsH : 0;
        int controlsLeft = HudLayout.panelLeft(width,
                controlsCapW);
        // Warning pill negotiates with the whole stack so
        // it never slides under look-at/controls (GUI 3);
        // warnings stay visible, only their Y moves.
        int warnY = Math.max(40, HudLayout.warnY(width,
                sidePills, targetShown, targetY,
                controlsBottom, controlsLeft));
        drawWarnings(g, mc, data, width, warnY);
        if (sidePills) {
            drawCoords(g, mc, width);
            if (targetShown) drawTarget(g, mc, width, targetY);
        }
        if (controlsAlpha > 0.03f) {
            drawControls(g, mc, width, controlsY,
                    controlLines, controls.color(),
                    controlsAlpha);
        }
        drawCondition(g, mc, data, partialTick, width, height);
        // Column + header last.
        drawAbilityColumn(g, mc, data, width, height);
    }

    /** Target pill top: below vanilla effect icons (which
     *  own the top-right corner) when any are active. */
    private static int targetY(Minecraft mc) {
        return HudLayout.stackTop(
                !mc.player.getActiveEffects().isEmpty());
    }

    /** Right-anchored single-line pill (faceplate-open
     *  hints, dev14 top-right). Scale-to-fit exact. */
    private static void drawTopRightPill(GuiGraphics g,
                                         Minecraft mc,
                                         int width, int y,
                                         String text, int color) {
        int capW = HudLayout.panelWidthCap(width);
        int w = Math.min(capW, mc.font.width(text) + 14);
        int x = HudLayout.panelLeft(width, w);
        g.fill(x, y, x + w, y + 15, PANEL);
        g.fill(x + w - 2, y, x + w, y + 15, color);
        drawFitRight(g, mc, text, x + w - 7, y + 3,
                w - 14, color);
    }

    private static String deadHint() {
        return "⚠ Suit dead · ["
                + ClientSetup.keyName(ClientSetup.TOGGLE_MODE)
                + "] exit";
    }

    /** Centred warning pill (warnings/dead hint).
     *  y is 24 normally, 38 when the target pill needs the
     *  room at narrow widths (see render). */
    private static void drawTopPill(GuiGraphics g, Minecraft mc,
                                    int width, int y, String text,
                                    int color) {
        int w = Math.min(width - 22, mc.font.width(text));
        int x = width / 2 - w / 2;
        g.fill(x - 5, y - 3, x + w + 5, y + 12, PANEL);
        drawFitCentred(g, mc, text, width / 2, y, width - 22,
                color);
    }

    // ---------- warnings (top centre) ----------

    private static void drawWarnings(GuiGraphics g, Minecraft mc,
                                     OmniData data, int width,
                                     int warnY) {
        float total = data.totalSuitPower();
        String warn = null;
        int color = AMBER;
        if (data.isSuitDead()) {
            warn = deadHint();
            color = RED;
        } else if (SuitDesign.isLowPower(total)) {
            // Owner dev33: indicator ONLY at <=10 dust
            // left, never earlier. Amber, red at <=2.
            warn = "⚠ Low Power · " + SuitDesign.dustCount(
                    total) + " dust left · reload ["
                    + ClientSetup.keyName(ClientSetup.OPEN_SCREEN)
                    + "]";
            color = SuitDesign.isCriticalPower(total)
                    ? RED : AMBER;
        }
        if (warn == null) return;
        // Steady, never blinking away (dev9): a warning the
        // player must act on stays readable every frame.
        drawTopPill(g, mc, width, warnY, warn, color);
    }

    // ---------- coordinates pill (top-left, dev12) ----------

    /** XYZ + dimension/biome below it. Strings rebuild only
     *  when the block position / biome / dimension changes
     *  (checked ~7x/sec), never per frame. */
    private static void drawCoords(GuiGraphics g, Minecraft mc,
                                   int width) {
        long nowMs = System.currentTimeMillis();
        if (!coordsInit || nowMs - coordsCheckedAtMs >= 150L) {
            coordsCheckedAtMs = nowMs;
            int bx = Mth.floor(mc.player.getX());
            int by = Mth.floor(mc.player.getY());
            int bz = Mth.floor(mc.player.getZ());
            String dimKey = mc.level.dimension().location()
                    .toString();
            String biomeKey = mc.level.getBiome(
                            mc.player.blockPosition())
                    .unwrapKey()
                    .map(k -> k.location().toString())
                    .orElse("");
            if (!coordsInit || bx != coordsX || by != coordsY
                    || bz != coordsZ
                    || !dimKey.equals(coordsDimKey)
                    || !biomeKey.equals(coordsBiomeKey)) {
                coordsX = bx;
                coordsY = by;
                coordsZ = bz;
                coordsDimKey = dimKey;
                coordsBiomeKey = biomeKey;
                coordsText = "§lX " + bx + "  Y " + by
                        + "  Z " + bz;
                String dim = prettyName(mc.level.dimension()
                        .location().getPath());
                if (dim.equals("The Nether")) dim = "Nether";
                String biome = biomeKey.isEmpty() ? "Unknown"
                        : prettyName(biomeKey.substring(
                                biomeKey.indexOf(':') + 1));
                coordsSubText = dim + " · " + biome;
                coordsInit = true;
            }
        }
        int maxW = width >= 488 ? 172 : 122;
        int w = Math.min(maxW, Math.max(
                mc.font.width(coordsText),
                mc.font.width(coordsSubText)) + 14);
        // dev24: coordinates top-MIDDLE, centred, clear of
        // left condition/temperature and right look-at at
        // GUI 2 and 3 (warning pill sits below, see warnY).
        int x = (width - w) / 2;
        int y = 6;
        g.fill(x, y, x + w, y + 27, PANEL);
        g.fill(x, y, x + 2, y + 27, CYAN);
        g.fill(x + w - 2, y, x + w, y + 27, CYAN);
        // Scale-to-fit, never truncate: at GUI 3 the pill
        // is 122 wide and big coordinates overflow it -
        // a truncated Z is useless, slightly smaller full
        // XYZ stays readable. Sub-line brightened from
        // CYAN_DIM (too faint at that size).
        drawFit(g, mc, coordsText, x + 7, y + 4, w - 14,
                WHITE);
        drawFit(g, mc, coordsSubText, x + 7, y + 15, w - 14,
                0xFFC6C6DA);
    }

    /** Draw text at x,y scaled down just enough to fit
     *  maxWidth (never scaled up, never truncated). */
    private static void drawFit(GuiGraphics g, Minecraft mc,
                                String text, int x, int y,
                                int maxWidth, int color) {
        int textW = mc.font.width(text);
        if (textW <= maxWidth) {
            g.drawString(mc.font, text, x, y, color, true);
            return;
        }
        float scale = maxWidth / (float) textW;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        // No shadow on scaled text: the shadow pass reads
        // as a ghost duplicate at <1 scale (dev14 proof);
        // the panel behind already gives contrast.
        g.drawString(mc.font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    private static void drawFitCentred(GuiGraphics g,
                                       Minecraft mc, String text,
                                       int cx, int y, int maxWidth,
                                       int color) {
        int textW = mc.font.width(text);
        float scale = textW <= maxWidth ? 1f
                : Math.max(0.62f, maxWidth / (float) textW);
        String shown = scale >= 1f ? text
                : truncate(mc, text,
                        (int) (maxWidth / scale));
        drawFit(g, mc, shown,
                cx - Math.round(mc.font.width(shown) * scale) / 2,
                y, maxWidth, color);
    }

    /** Right-aligned exact scale-to-fit (header panel):
     *  shrinks as far as needed, NEVER truncates - a
     *  clipped key name teaches the wrong key. Callers
     *  wrap/shorten first so the scale stays readable. */
    private static void drawFitRight(GuiGraphics g, Minecraft mc,
                                     String text, int rightX, int y,
                                     int maxWidth, int color) {
        int textW = mc.font.width(text);
        float scale = textW <= maxWidth || textW <= 0 ? 1f
                : maxWidth / (float) textW;
        drawFit(g, mc, text,
                rightX - Math.round(textW * scale),
                y, maxWidth, color);
    }

    /** Wrap key-hint segments to at most two short lines:
     *  one line when it fits near full size, else the
     *  balanced split at a segment boundary (never
     *  mid-key or mid-word) minimising the widest line.
     *  Each line then scale-to-fits exact in the panel. */
    private static List<String> wrapKeySegments(Minecraft mc,
                                                List<String> segments,
                                                int maxWidth) {
        String joined = String.join(" · ", segments);
        if (segments.size() < 2
                || mc.font.width(joined) <= maxWidth / 0.82f) {
            return List.of(joined);
        }
        List<String> best = List.of(joined);
        int bestWidest = Integer.MAX_VALUE;
        for (int split = 1; split < segments.size(); split++) {
            String left = String.join(" · ",
                    segments.subList(0, split));
            String right = String.join(" · ",
                    segments.subList(split, segments.size()));
            int widest = Math.max(mc.font.width(left),
                    mc.font.width(right));
            if (widest < bestWidest) {
                bestWidest = widest;
                best = List.of(left, right);
            }
        }
        return best;
    }

    /** "the_nether" -> "The Nether", "plains" -> "Plains". */
    private static String prettyName(String path) {
        StringBuilder out = new StringBuilder();
        for (String part : path.split("_")) {
            if (part.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) out.append(part.substring(1));
        }
        return out.length() == 0 ? path : out.toString();
    }

    // ---------- looking-at pill (top-right, dev12) ----------

    /** 32-block raycast, cached at 4x/sec. Blocks: name +
     *  hardness + tool hint. Mobs: name + HP + distance.
     *  PLAYERS: name + distance ONLY - never HP/power/
     *  tier (privacy). Air clears the pill. */
    private static void refreshTarget(Minecraft mc,
                                      float partialTick) {
        long nowMs = System.currentTimeMillis();
        if (nowMs - targetCheckedAtMs < 250L) return;
        targetCheckedAtMs = nowMs;
        targetName = "";
        targetNameColor = WHITE;
        targetDetail = "";
        targetIcon = ItemStack.EMPTY;
        Vec3 eye = mc.player.getEyePosition(partialTick);
        Vec3 look = mc.player.getViewVector(partialTick);
        Vec3 end = eye.add(look.scale(32.0));
        BlockHitResult block = mc.level.clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.SOURCE_ONLY, mc.player));
        double blockDistSq = block.getType() == HitResult.Type.MISS
                ? Double.MAX_VALUE
                : eye.distanceToSqr(block.getLocation());
        AABB search = mc.player.getBoundingBox()
                .expandTowards(look.scale(32.0)).inflate(1.0);
        EntityHitResult entity = ProjectileUtil
                .getEntityHitResult(mc.player, eye, end, search,
                        e -> e instanceof LivingEntity living
                                && living.isAlive()
                                && e != mc.player
                                && !e.isSpectator(),
                        32.0 * 32.0);
        if (entity != null
                && eye.distanceToSqr(entity.getLocation())
                        <= blockDistSq) {
            LivingEntity living = (LivingEntity) entity.getEntity();
            double dist = Math.sqrt(
                    eye.distanceToSqr(entity.getLocation()));
            targetName = living.getDisplayName().getString();
            // Name itself carries the threat read, not
            // just the detail line: hostile red, player
            // cyan, everything else white.
            targetNameColor = living instanceof Monster ? RED
                    : living instanceof Player ? CYAN : WHITE;
            if (living instanceof Player) {
                targetDetail = "Player · " + oneDecimal(dist)
                        + "m";
                targetDetailColor = CYAN;
            } else {
                targetDetail = "HP "
                        + (int) Math.ceil(living.getHealth())
                        + "/" + (int) Math.ceil(
                                living.getMaxHealth())
                        + " · " + oneDecimal(dist) + "m";
                targetDetailColor = living instanceof Monster
                        ? RED : CYAN_DIM;
            }
            return;
        }
        if (block.getType() == HitResult.Type.MISS) return;
        BlockPos pos = block.getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return;
        targetName = state.getBlock().getName().getString();
        float hardness = state.getDestroySpeed(mc.level, pos);
        String tool = toolHint(state);
        // Few words + scale-to-fit in drawTarget: the old
        // "Hardness 50.0 · Pickaxe (Diamond+)" truncated
        // at GUI 2 and worse at GUI 3.
        targetDetail = hardness < 0f ? "Unbreakable"
                : "Hard " + oneDecimal(hardness)
                        + " · " + tool;
        targetDetailColor = 0xFFC6C6DA;
        var item = state.getBlock().asItem();
        if (item != net.minecraft.world.item.Items.AIR) {
            targetIcon = new ItemStack(item);
        }
    }

    private static String toolHint(BlockState state) {
        String tool;
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            tool = "Pickaxe";
        } else if (state.is(BlockTags.MINEABLE_WITH_AXE)) {
            tool = "Axe";
        } else if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            tool = "Shovel";
        } else if (state.is(BlockTags.MINEABLE_WITH_HOE)) {
            tool = "Hoe";
        } else {
            return "By hand";
        }
        if (state.requiresCorrectToolForDrops()) {
            if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) {
                return "Diamond " + tool.toLowerCase();
            } else if (state.is(BlockTags.NEEDS_IRON_TOOL)) {
                return "Iron " + tool.toLowerCase();
            } else if (state.is(BlockTags.NEEDS_STONE_TOOL)) {
                return "Stone " + tool.toLowerCase();
            }
        }
        return tool;
    }

    private static void drawTarget(GuiGraphics g, Minecraft mc,
                                   int width, int y) {
        int textOff = targetIcon.isEmpty() ? 7 : 24;
        int maxW = width >= 488 ? 172 : 122;
        int w = Math.min(maxW, Math.max(
                mc.font.width("§l" + targetName),
                mc.font.width(targetDetail)) + textOff + 7);
        int x = width - 6 - w;
        g.fill(x, y, x + w, y + 27, PANEL);
        // Accent edge matches the name colour so a
        // hostile reads red at a glance, edge included.
        g.fill(x + w - 2, y, x + w, y + 27,
                targetNameColor == WHITE ? CYAN
                        : targetNameColor);
        if (!targetIcon.isEmpty()) {
            g.renderItem(targetIcon, x + 4, y + 5);
        }
        drawFit(g, mc, "§l" + targetName, x + textOff, y + 4,
                w - textOff - 7, targetNameColor);
        drawFit(g, mc, targetDetail, x + textOff, y + 15,
                w - textOff - 7, targetDetailColor);
    }

    // ---------- condition + situation feed (left-middle) ----------

    /** Panel top: left-middle, clamped so even the tallest
     *  feed stays above the vanilla heart/armor rows. */
    private static int conditionPanelY(int height) {
        int y = height / 2 - 13;
        y = Math.min(y, height - 86 - COND_H_MAX);
        return Math.max(40, y);
    }

    private static void drawCondition(GuiGraphics g, Minecraft mc,
                                      OmniData data,
                                      float partialTick,
                                      int width, int height) {
        float maxHp = SuitClientState.suitMaxHp();
        float pct = maxHp > 0f
                ? Mth.clamp(SuitClientState.suitHp() / maxHp,
                        0f, 1f)
                : 1f;
        if (shownCondition < 0f) shownCondition = pct;
        shownCondition += (pct - shownCondition) * 0.18f;
        if (Math.abs(pct - shownCondition) < 0.005f) {
            shownCondition = pct;
        }
        int pctInt = Math.round(pct * 100f);
        boolean critical = pctInt < 5;
        boolean pulsing = pctInt < 15;
        int color = pctInt > 60 ? GREEN
                : pctInt >= 30 ? AMBER : RED;
        // Pulse <15 (faster when critical <5): alpha swings
        // so the bar/%/icon breathe instead of blinking off.
        float pulse = 1f;
        if (pulsing) {
            double speed = critical ? 90.0 : 160.0;
            pulse = 0.55f + 0.45f * (float) Math.abs(Math.sin(
                    System.currentTimeMillis() / speed));
        }
        int shownColor = withAlpha(color, pulse);

        // Feed lines below the action line.
        // Compact pill (dev16): % + bar colour already say
        // "low"; only critical gets its own feed line.
        String lowLine = critical ? "⚠ Suit failing!" : null;
        String hitLine = null;
        float hitAlpha = 1f;
        // New-hit flash: 1 at the moment of the hit,
        // decaying over 600ms. The feed line used to
        // only fade OUT at expiry, so a fresh hit looked
        // identical to a 5-second-old one.
        float hitFlash = 0f;
        String label = SuitClientState.lastDamageLabel();
        long hitAt = SuitClientState.lastDamageAtMs();
        if (!label.isEmpty()) {
            long age = hitAt > 0
                    ? System.currentTimeMillis() - hitAt : 0L;
            if (age < 0) age = 0;
            if (age < HIT_FEED_MS) {
                hitLine = label.regionMatches(true, 0,
                        "hit", 0, 3) ? label : "Hit: " + label;
                hitAlpha = age > HIT_FEED_MS - 1500L
                        ? (HIT_FEED_MS - age) / 1500f : 1f;
                hitFlash = age < 600L
                        ? 1f - age / 600f : 0f;
            }
        }
        boolean flying = SuitClientState.isFlying(
                mc.player.getId());
        int extra = 1 + (flying ? 1 : 0)
                + (lowLine != null ? 1 : 0)
                + (hitLine != null ? 1 : 0); // +temp +speed
        int panelH = COND_H + extra * 12;
        int x = COND_X;
        int y = conditionPanelY(height);
        int solidH = panelH - (hitLine != null ? 12 : 0);
        g.fill(x, y, x + COND_W, y + solidH, PANEL);
        if (hitLine != null) {
            g.fill(x, y + solidH, x + COND_W, y + panelH,
                    withAlpha(PANEL, hitAlpha));
        }
        g.fill(x, y, x + 2, y + panelH, shownColor);

        // One line: "SUIT 100%" left, action right; thin
        // bar under. No separate title/action rows.
        String title = critical ? "⚠ CRITICAL"
                : "SUIT " + pctInt + "%";
        g.drawString(mc.font, title, x + 7, y + 4,
                critical ? shownColor
                        : pctInt < 30 ? shownColor : CYAN,
                true);
        String action = currentAction(mc, data, partialTick);
        int actionColor = switch (action) {
            case "Dead suit" -> RED;
            case "Afterburner" -> AMBER;
            case "Descending" -> 0xFF7FD4FF;
            case "Casting" -> CYAN; // gold = ult only (dev32)
            case "Flying", "Hover" -> CYAN;
            default -> 0xFFBFEFFF;
        };
        drawRight(g, mc, "▸ " + action, x + COND_W - 6,
                y + 4, actionColor);

        // Bar with 30/60 threshold ticks.
        int barX = x + 7;
        int barY = y + 16;
        int barW = COND_W - 14;
        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + 5,
                0xFF000000);
        g.fill(barX, barY, barX + barW, barY + 4, 0xB01A1A22);
        int fillW = Math.round(barW * shownCondition);
        if (pct > 0f) fillW = Math.max(2, fillW);
        g.fill(barX, barY, barX + fillW, barY + 4, shownColor);
        g.fill(barX + Math.round(barW * 0.30f), barY,
                barX + Math.round(barW * 0.30f) + 1, barY + 4,
                0xFF000000);
        g.fill(barX + Math.round(barW * 0.60f), barY,
                barX + Math.round(barW * 0.60f) + 1, barY + 4,
                0xFF000000);

        int lineY = y + 26;
        // Suit temperature (left, under condition bar,
        // above situation feed lines): biome base + flight
        // / afterburner heat + fire/lava, smoothed display.
        double tempC = suitTemperature(mc, data);
        int tempColor = tempC >= 80 ? RED
                : tempC >= 55 ? AMBER
                : tempC <= 0 ? 0xFF7FD4FF : 0xFFBFEFFF;
        drawFit(g, mc, "TEMP " + Math.round(tempC) + "°C",
                x + 7, lineY, COND_W - 14, tempColor);
        lineY += 12;
        if (flying) {
            // Flying speed (owner dev33, km/h dev34):
            // live km/h from client velocity, smoothed so
            // digits do not jitter frame to frame.
            // Hover reads ~0.
            Vec3 vel = mc.player.getDeltaMovement();
            double kmh = SuitDesign.flightSpeedKmh(
                    vel.x, vel.y, vel.z);
            if (shownSpeedKmh < 0) shownSpeedKmh = kmh;
            shownSpeedKmh += (kmh - shownSpeedKmh) * 0.25;
            if (Math.abs(kmh - shownSpeedKmh) < 0.2) {
                shownSpeedKmh = kmh;
            }
            boolean burning = SuitClientState
                    .isAfterburning(mc.player.getId());
            drawFit(g, mc, "SPEED "
                            + oneDecimal(shownSpeedKmh)
                            + " km/h",
                    x + 7, lineY, COND_W - 14,
                    burning ? AMBER : CYAN);
            lineY += 12;
        } else {
            shownSpeedKmh = -1;
        }
        if (lowLine != null) {
            drawFit(g, mc, lowLine, x + 7, lineY,
                    COND_W - 14,
                    critical ? shownColor : AMBER);
            lineY += 12;
        }
        if (hitLine != null) {
            if (hitFlash > 0f) {
                // Red wash behind the fresh hit line,
                // inside the existing panel row - no new
                // geometry, decays with the flash.
                g.fill(x + 2, lineY - 2, x + COND_W,
                        lineY + 10,
                        withAlpha(RED, hitFlash * 0.45f));
            }
            drawFit(g, mc, "⚠ " + hitLine, x + 7, lineY,
                    COND_W - 14,
                    hitFlash > 0.5f ? WHITE
                            : withAlpha(RED, hitAlpha));
        }
    }

    private static double shownTempC = 36.0;
    /** Smoothed flying-speed display; -1 = not flying. */
    private static double shownSpeedKmh = -1;

    /** Suit temperature °C, client-derived: biome ambient
     *  + suit systems/flight heat. Display only. */
    private static double suitTemperature(Minecraft mc,
                                          OmniData data) {
        float biome = mc.level.getBiome(
                mc.player.blockPosition()).value()
                .getBaseTemperature();
        double target = 18 + biome * 14; // ~32C temperate
        int id = mc.player.getId();
        if (SuitClientState.isFlying(id)) target += 9;
        if (SuitClientState.isAfterburning(id)) target += 26;
        if (mc.player.isOnFire()) target += 45;
        if (mc.player.isInLava()) target += 120;
        if (data.isSuitDead()) target -= 6;
        shownTempC += (target - shownTempC) * 0.04;
        return shownTempC;
    }

    /** Situation feed action, derived client-side.
     *  Priority: Dead suit > Casting > Afterburner >
     *  Descending > Hover > Flying > Grounded. */
    private static String currentAction(Minecraft mc,
                                        OmniData data,
                                        float partialTick) {
        float maxHp = SuitClientState.suitMaxHp();
        if (data.isSuitDead()
                || (maxHp > 0f
                        && SuitClientState.suitHp() <= 0f)) {
            return "Dead suit";
        }
        if (CastAnimations.isPosing(mc.player, partialTick)) {
            return "Casting";
        }
        // Authoritative suit flight (creative vanilla
        // flight is not Hover/Flying here).
        boolean flying = SuitClientState.isFlying(
                mc.player.getId());
        int id = mc.player.getId();
        if (flying && SuitClientState.isAfterburning(id)) {
            return "Afterburner";
        }
        Vec3 vel = mc.player.getDeltaMovement();
        if ((flying && SuitClientState.isBraking(id))
                || (flying && vel.y < -0.18)
                || (!flying && !mc.player.onGround()
                        && vel.y < -0.55)) {
            return "Descending";
        }
        if (flying) {
            double horiz = Math.sqrt(vel.x * vel.x
                    + vel.z * vel.z);
            return horiz < 0.06 && Math.abs(vel.y) < 0.06
                    ? "Hover" : "Flying";
        }
        return "Grounded";
    }

    private static String truncate(Minecraft mc, String text,
                                   int maxWidth) {
        if (maxWidth <= 0) return "";
        if (mc.font.width(text) <= maxWidth) return text;
        return mc.font.plainSubstrByWidth(text,
                Math.max(0, maxWidth - 6)) + "…";
    }

    private static int withAlpha(int argb, float alpha) {
        int a = (int) (((argb >>> 24) & 0xFF)
                * Mth.clamp(alpha, 0f, 1f));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private static String oneDecimal(double value) {
        return String.valueOf(Math.round(value * 10.0) / 10.0);
    }

    // ---------- ability column + Power bar + header ----------

    private static void drawAbilityColumn(GuiGraphics g,
                                          Minecraft mc,
                                          OmniData data,
                                          int width, int height) {
        int right = width - 6;
        int slotX = right - SLOT;
        int bottom = height - 18;
        int top = bottom - COLUMN_H;
        long now = mc.level.getGameTime();
        int selected = Math.floorMod(data.selectedSlot, 5);

        drawHeader(g, mc, data, width, top, selected);
        // Ult (slot 5) label width: the dust pill shares
        // its row at the bar foot and must sit LEFT of it,
        // never under it (owner video: "Glacial ULT" and
        // the redstone count drawn on top of each other).
        int ultLabelW = mc.font.width(
                ClientSetup.suitSlotShortName(data, 4)) + 6;
        drawPowerBar(g, mc, data, slotX, top, bottom,
                ultLabelW);

        for (int i = 0; i < 5; i++) {
            int y = top + i * (SLOT + GAP);
            SuitAbility ability = SuitAbility.forSlot(i);
            boolean isSelected = i == selected;
            // Border: yellow/gold is ULTIMATE ONLY (dev32,
            // owner) - permanent on slot 5, never on slots
            // 1-4. Selected non-ult = bright cyan, rest dim.
            g.fill(slotX - 1, y - 1, slotX + SLOT + 1, y + SLOT + 1,
                    AbilityOutline.borderColor(i, isSelected,
                            CYAN_DIM, CYAN));
            g.fill(slotX, y, slotX + SLOT, y + SLOT,
                    isSelected ? 0xE6122A38 : 0xD60A141C);
            if (ability == null) {
                g.drawCenteredString(mc.font, "-",
                        slotX + SLOT / 2, y + 6, CYAN_DIM);
            } else {
                // Custom detailed icon per ability per
                // suit variant (dev26): all 5 slots.
                g.blit(new net.minecraft.resources
                                .ResourceLocation("omni",
                                ClientSetup.suitAbilityIcon(
                                        data, i)),
                        slotX + 1, y + 1, SLOT - 2, SLOT - 2,
                        0f, 0f, 64, 64, 64, 64);
                // Short name pill left of the Power bar
                // (right edge width-40: clear of bar, column
                // and, at GUI 3, the hunger row).
                String slotName = ClientSetup
                        .suitSlotShortName(data, i);
                int nameW = mc.font.width(slotName);
                int nameRight = slotX - GAP - 7 - 4;
                g.fill(nameRight - nameW - 6, y + 3,
                        nameRight, y + 16, PANEL);
                g.drawString(mc.font, slotName,
                        nameRight - nameW - 3, y + 5,
                        AbilityOutline.nameColor(i, isSelected,
                                0xFFBFEFFF, CYAN), true);
                // Dim when the suit cannot pay for it.
                if (data.isSuitDead()
                        || data.totalSuitPower()
                                < ClientSetup.suitSlotPowerCost(
                                        data, i)) {
                    g.fill(slotX, y, slotX + SLOT, y + SLOT,
                            0x99331111);
                }
                drawCooldown(g, mc, data, ability, i, slotX, y,
                        now);
            }
            // Selected frame drawn last, 2px, over the border
            // so the current slot reads at a glance (same
            // idea as the generic bar's sliding frame).
            // YELLOW/GOLD = ULTIMATE ONLY (dev32, owner):
            // slots 1-4 get a cyan selection frame, never
            // the ultimate outline.
            if (isSelected) {
                int frame = AbilityOutline
                        .selectionFrameColor(i, CYAN);
                int fx = slotX - 2, fy = y - 2;
                int fw = SLOT + 4;
                g.fill(fx, fy, fx + fw, fy + 2, frame);
                g.fill(fx, fy + fw - 2, fx + fw, fy + fw, frame);
                g.fill(fx, fy, fx + 2, fy + fw, frame);
                g.fill(fx + fw - 2, fy, fx + fw, fy + fw, frame);
            }
        }
    }

    /** Cooldown sweep over a slot: dark veil shrinking
     *  from the bottom + seconds when >= 2s remain. */
    private static void drawCooldown(GuiGraphics g,
                                     Minecraft mc,
                                     OmniData data,
                                     SuitAbility ability,
                                     int slot, int slotX,
                                     int y, long now) {
        long cdEnd = cooldownEnd(data, ability, slot);
        int cdTicks = ClientSetup.suitSlotCooldownTicks(
                data, slot);
        if (cdEnd > now && cdTicks > 0) {
            float frac = Math.min(1f, (cdEnd - now)
                    / (float) cdTicks);
            int veilH = Math.round(SLOT * frac);
            g.fill(slotX, y + SLOT - veilH,
                    slotX + SLOT, y + SLOT, 0xB0000000);
            long sec = (cdEnd - now + 19) / 20;
            if (sec >= 2) {
                String txt = sec + "s";
                g.drawString(mc.font, txt,
                        slotX + SLOT / 2
                                - mc.font.width(txt) / 2,
                        y + 6, 0xFFFFFFFF, true);
            }
        }
    }

    /** Header panel LEFT of the ability column: suit name,
     *  selected ability + cast key + cost, keys wrapped to
     *  at most two short lines (flight hint while flying).
     *  Right edge at width-40 - clear of the Power bar
     *  (width-36..-29) and the icon column (width-26..-6),
     *  so no text ever sits under the icons - and width
     *  capped so the left edge stays right of mid-screen
     *  at GUI 2/3 (the old right-aligned panel stretched
     *  to x146 at GUI 3 with one long truncated key line).
     *  Bottom stays columnTop-3 (height-133): above the
     *  vanilla rows, below the warning/target pills even
     *  with two key lines. */
    private static void drawHeader(GuiGraphics g, Minecraft mc,
                                   OmniData data, int width,
                                   int columnTop, int selected) {
        SuitDesign design = SuitDesign.byId(data.lockedSuit);
        String suitLine = design != null
                ? design.displayName
                        + (data.suitCreatorName != null
                                && !data.suitCreatorName.isEmpty()
                                ? " · by " + data.suitCreatorName
                                : "")
                : "ARCHEART";
        SuitAbility ability = SuitAbility.forSlot(selected);
        String selectedLine = ability != null
                ? ClientSetup.suitSlotDisplayName(data, selected)
                        + " [" + ClientSetup.keyName(
                                ClientSetup.USE_ABILITY)
                        + "] · ⚡" + ClientSetup
                                .suitSlotPowerCost(data, selected)
                : "Empty slot";
        // Controls/buttons hint moved TOP-RIGHT (dev14,
        // see controlsHint/drawControls); the header keeps
        // only suit name + selected ability, so the
        // bottom-right stays clean over the column.
        int panelRight = width - 40;
        int capW = Math.max(120, Math.min(224,
                panelRight - width / 2 - 4));
        int widest = Math.max(mc.font.width(suitLine),
                mc.font.width(selectedLine));
        int panelW = Math.min(capW, Math.max(112, widest + 10));
        int panelX = panelRight - panelW;
        int panelH = 2 * 11 + 5;
        int panelY = columnTop - 3 - panelH;
        int textRight = panelRight - 5;
        int textW = panelW - 10;
        g.fill(panelX, panelY, panelRight, columnTop - 3,
                PANEL);
        drawFitRight(g, mc, suitLine, textRight, panelY + 3,
                textW, CYAN_DIM);
        // Selected ability: gold ONLY for the ultimate
        // (dev32); cyan for slots 1-4. Amber when the suit
        // cannot pay its Power cost, red when dead -
        // affordability reads before cast.
        drawFitRight(g, mc, selectedLine, textRight,
                panelY + 14, textW,
                data.isSuitDead() ? RED
                        : ability != null
                                && data.totalSuitPower()
                                        < ClientSetup
                                                .suitSlotPowerCost(
                                                        data, selected)
                                ? AMBER
                                : AbilityOutline
                                        .selectionFrameColor(
                                                selected, CYAN));
    }

    /** Controls hint content: segments (actual bindings,
     *  never hardcoded), colour, sticky=warning. */
    private record ControlsHint(List<String> segments,
                                int color, boolean sticky) {}

    private static ControlsHint controlsHint(Minecraft mc,
                                             OmniData data) {
        if (SuitClientState.isFlying(mc.player.getId())) {
            boolean braking = mc.options.keyShift.isDown()
                    && !mc.options.keyJump.isDown();
            boolean burning = !braking
                    && ((mc.options.keySprint.isDown()
                                    && data.totalSuitPower() > 5f)
                            || SuitClientState.isAfterburning(
                                    mc.player.getId()));
            if (burning) {
                return new ControlsHint(List.of("AFTERBURNER",
                        "[" + ClientSetup.keyName(
                                mc.options.keyShift)
                                + "] descend/land"),
                        AMBER, false);
            }
            if (braking) {
                return new ControlsHint(List.of(
                        "Descending · land on ground"),
                        0xFF7FD4FF, false);
            }
            return new ControlsHint(List.of(
                    "[" + ClientSetup.keyName(
                            mc.options.keySprint) + "] afterburner on/off",
                    "[" + ClientSetup.keyName(
                            mc.options.keyShift) + "] land",
                    "2x[" + ClientSetup.keyName(
                            mc.options.keyJump) + "] stop",
                    "[" + ClientSetup.keyName(
                            mc.options.keyShift) + "]+["
                            + ClientSetup.keyName(
                                    mc.options.keyJump)
                            + "] face",
                    "[" + ClientSetup.keyName(
                            ClientSetup.WHEEL) + "] wheel"),
                    CYAN_DIM, false);
        }
        if (ClientSetup.flightHint() != null) {
            // Why the last double-jump did not take off;
            // ClientSetup times its auto-hide.
            return new ControlsHint(List.of(
                    ClientSetup.flightHint().split(" · ")),
                    AMBER, true);
        }
        if (data.totalSuitPower()
                <= com.omni.power.armor.SuitFlightMath
                        .MIN_FLIGHT_POWER) {
            // Warning: stays while Power is too low.
            return new ControlsHint(List.of(
                    "⚠ Power too low to fly",
                    "reload dust ["
                            + ClientSetup.keyName(
                                    ClientSetup.OPEN_SCREEN)
                            + "]"),
                    AMBER, true);
        }
        return new ControlsHint(List.of(
                "2x[" + ClientSetup.keyName(
                        mc.options.keyJump) + "] fly",
                "[" + ClientSetup.keyName(
                        ClientSetup.PREV_SLOT)
                        + "/" + ClientSetup.keyName(
                                ClientSetup.NEXT_SLOT)
                        + "] select",
                "[" + ClientSetup.keyName(
                        mc.options.keyShift) + "]+["
                        + ClientSetup.keyName(
                                mc.options.keyJump)
                        + "] face",
                "[" + ClientSetup.keyName(
                        ClientSetup.WHEEL) + "] wheel",
                "[" + ClientSetup.keyName(
                        ClientSetup.TOGGLE_MODE) + "] exit"),
                CYAN_DIM, false);
    }

    /** Auto-hide opacity: re-show on signature change
     *  (state/select change), fade after the hold;
     *  sticky warnings never fade. */
    private static float controlsAlpha(ControlsHint hint,
                                       OmniData data) {
        String signature = String.join("·", hint.segments())
                + "|" + Math.floorMod(data.selectedSlot, 5);
        long nowMs = System.currentTimeMillis();
        if (!signature.equals(controlsSignature)) {
            controlsSignature = signature;
            controlsShownAtMs = nowMs;
        }
        return HudLayout.hintAlpha(
                nowMs - controlsShownAtMs, hint.sticky());
    }

    /** Top-right controls panel: right edge width-6,
     *  accent edge, wrapped actual-binding lines,
     *  scale-to-fit exact, alpha for auto-hide fade. */
    private static void drawControls(GuiGraphics g,
                                     Minecraft mc, int width,
                                     int y,
                                     List<String> lines,
                                     int color, float alpha) {
        int capW = HudLayout.panelWidthCap(width);
        int widest = 0;
        for (String line : lines) {
            widest = Math.max(widest, mc.font.width(line));
        }
        int panelW = Math.min(capW, Math.max(96, widest + 14));
        int x = HudLayout.panelLeft(width, panelW);
        int panelH = HudLayout.controlsHeight(lines.size());
        g.fill(x, y, x + panelW, y + panelH,
                withAlpha(PANEL, alpha));
        g.fill(x + panelW - 2, y, x + panelW, y + panelH,
                withAlpha(color == CYAN_DIM ? CYAN : color,
                        alpha));
        for (int i = 0; i < lines.size(); i++) {
            drawFitRight(g, mc, lines.get(i),
                    x + panelW - 7, y + 3 + i * 11,
                    panelW - 14, withAlpha(color, alpha));
        }
    }

    private static void drawRight(GuiGraphics g, Minecraft mc,
                                  String text, int rightX, int y,
                                  int color) {
        g.drawString(mc.font, text,
                rightX - mc.font.width(text), y, color, true);
    }

    /** Vertical Power bar left of the column (stamina-bar
     *  position for other powers) + dust count pill left of
     *  its foot. Fill = total (dust+charge) on the 6400
     *  scale; thunder charge is the light segment on top of
     *  the dust segment. Low Power (owner dev33): amber
     *  only at <=10 dust left, red at <=2 dust. */
    private static void drawPowerBar(GuiGraphics g, Minecraft mc,
                                     OmniData data, int slotX,
                                     int top, int bottom,
                                     int ultLabelW) {
        int barW = 7;
        int barX = slotX - GAP - barW;
        float total = data.totalSuitPower();
        if (shownPower < 0f) shownPower = total;
        shownPower += (total - shownPower) * 0.18f;
        if (Math.abs(total - shownPower) < 0.5f) {
            shownPower = total;
        }
        g.fill(barX - 1, top - 1, barX + barW + 1, bottom + 1,
                0xFF000000);
        g.fill(barX, top, barX + barW, bottom, 0xB01A1A22);
        float frac = Mth.clamp(shownPower / SuitDesign.MAX_POWER,
                0f, 1f);
        int barH = bottom - top;
        int fillH = Math.round(barH * frac);
        if (total > 0f) fillH = Math.max(2, fillH);
        int color = total <= 0f ? 0xFF661111
                : SuitDesign.isCriticalPower(total)
                        ? 0xFFFF3333
                : SuitDesign.isLowPower(total)
                        ? AMBER : 0xFFE63A2E;
        // Low Power pulses (amber <=10 dust, faster red
        // <=2): alpha breathing like the condition
        // bar, never blinking fully off. The warning
        // pill text stays steady/readable (dev9 rule);
        // the bar + dust count carry the pulse.
        if (SuitDesign.isLowPower(total)) {
            double speed = SuitDesign
                    .isCriticalPower(total) ? 110.0 : 200.0;
            float pulse = 0.55f + 0.45f * (float) Math.abs(
                    Math.sin(System.currentTimeMillis()
                            / speed));
            color = withAlpha(color, pulse);
        }
        int chargeH = total > 0f
                ? Math.round(fillH * Math.min(1f,
                        data.suitCharge / total)) : 0;
        g.fill(barX, bottom - fillH, barX + barW,
                bottom - chargeH, color);
        if (chargeH > 0) {
            g.fill(barX, bottom - fillH, barX + barW,
                    bottom - fillH + chargeH, 0xFF9BE7FF);
        }
        // Dust icon + count (+ charge) pill left of the bar
        // foot, ending 4px before the bar so it can never
        // sit on the bar, the column, or (GUI 3) hunger:
        // pill right edge is width-40, hunger ends width/2+91.
        int dust = SuitDesign.dustCount(data.suitPower);
        String row = dust + (data.suitCharge > 0f
                ? " ⚡" + Math.round(data.suitCharge) : "");
        int rowW = 16 + 2 + mc.font.width(row);
        // Right edge clear of the ult label pill (same row):
        // label right edge is barX-4, so the dust pill ends
        // ultLabelW+4 further left. Still right of hunger
        // (width/2+91) at GUI 2/3 for every suit ult name.
        int rowX = barX - 4 - ultLabelW - 4 - rowW;
        int rowY = bottom - 16;
        g.fill(rowX - 2, rowY - 1, rowX + rowW + 2,
                rowY + 17, 0xB0000000);
        g.renderItem(REDSTONE_ICON, rowX, rowY);
        // Dust count follows the same thresholds as the
        // bar (was red-only: amber zone read as fine).
        g.drawString(mc.font, row, rowX + 18, rowY + 4,
                SuitDesign.isCriticalPower(total) ? RED
                        : SuitDesign.isLowPower(total)
                                ? AMBER : WHITE,
                true);
    }

    /** Cooldown end tick for a slot's ability: ability-keyed
     *  map first, generic slot
     *  array as fallback. 0 = ready / not synced. */
    private static long cooldownEnd(OmniData data,
                                    SuitAbility ability, int slot) {
        long end = 0;
        if (data.suitAbilityCooldownEnd != null) {
            end = data.suitAbilityCooldownEnd
                    .getOrDefault(ClientSetup
                            .suitSlotCooldownId(data, slot), 0L);
        }
        if (end <= 0 && data.abilityCooldownEnd != null
                && slot < data.abilityCooldownEnd.length) {
            end = data.abilityCooldownEnd[slot];
        }
        return end;
    }
}
