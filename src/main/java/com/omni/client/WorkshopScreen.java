package com.omni.client;

import com.omni.network.ModNetwork;
import com.omni.network.WorkshopActionPacket;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitWorkshop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * ARCHEART Workshop, clean old style (dev22):
 * blueprint list (left, grouped by material, each row
 * thumbnailed with its actual geo suit) -> big rotatable
 * centre preview (SuitPreviewRenderer, the real geo suit,
 * no player doll / vanilla armor) -> armor set + core
 * dust + suit name -> BUILD. Built suits stack on the
 * right; click one for its preview, then Lock / Repair /
 * Take / Dismantle, and rename it in the centre name row.
 * That is the whole screen: no other panels or pickers.
 *
 * A new suit costs the full armor set of the blueprint
 * material + the chosen redstone dust (1 dust = 250
 * Power, 1..64), paid server-side from inventory, Ender
 * Chest and Shulker Boxes, or free in creative. The
 * builder draft (blueprint, name, dust) auto-saves to
 * the server and restores on reopen; RESET clears the
 * draft name/dust only, built suits are never touched.
 *
 * All mutations are intent packets (WorkshopActionPacket);
 * the server re-validates everything and answers with
 * WorkshopSyncPacket -> WorkshopClientState. Rename rides
 * the EDIT action with the suit's existing data echoed
 * unchanged, so renaming never alters anything else.
 * Hover text is at most two short lines. Layout is
 * computed from the actual GUI size every frame and fits
 * GUI scale 2 and 3 with no overlap. CLIENT ONLY.
 */
public class WorkshopScreen extends Screen {

    private static final int ACT_BUILD = WorkshopActionPacket.BUILD;
    private static final int ACT_EDIT = WorkshopActionPacket.EDIT;
    private static final int ACT_DISMANTLE =
            WorkshopActionPacket.DISMANTLE;
    private static final int ACT_LOCK = WorkshopActionPacket.LOCK;
    private static final int ACT_UNLOCK =
            WorkshopActionPacket.UNLOCK;
    private static final int ACT_TAKE_ITEM =
            WorkshopActionPacket.TAKE_ITEM;
    private static final int ACT_REPAIR =
            WorkshopActionPacket.REPAIR;
    private static final int ACT_RELOAD =
            WorkshopActionPacket.RELOAD;
    private static final int ACT_SAVE_DRAFT =
            WorkshopActionPacket.SAVE_DRAFT;

    // Palette: matches OmniScreen dark panel + visor cyan.
    private static final int BG = 0xF214141C;
    private static final int HEADER = 0xFF1D1D2A;
    private static final int PANEL = 0xFF171724;
    private static final int ROW = 0xFF1E1E2C;
    private static final int ROW_HOVER = 0xFF2A2A40;
    private static final int SELECT_BG = 0xFF1C2E3E;
    private static final int BORDER = 0xFF3A3A4E;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int SOFT = 0xFFC6C6DA;
    private static final int FAINT = 0xFF8A8AA6;
    private static final int GOLD = 0xFFFFC94D;
    private static final int CYAN = 0xFF7FE7FF;
    private static final int GREEN = 0xFF55FF88;
    private static final int RED = 0xFFFF5555;
    private static final int AMBER = 0xFFFFAA22;

    /** Short screens (GUI scale 3, 426x240) get tighter
     *  rows so preview, lists and actions all fit; GUI
     *  scale 2 (640x360) keeps the roomy layout. */
    private boolean compact() {
        return height < 300;
    }

    /** Centre controls panel under the preview. */
    private int panelH() {
        return compact() ? 70 : 80;
    }

    private int nameRowY() {
        return summaryY + (compact() ? 28 : 34);
    }

    private int nameRowH() {
        return compact() ? 15 : 16;
    }

    private int actionRowY() {
        return summaryY + (compact() ? 47 : 56);
    }

    private int actionRowH() {
        return compact() ? 18 : 20;
    }

    /** Right suit-actions block: label + 4 stacked buttons. */
    private int rightActionsH() {
        return compact() ? 112 : 132; // +dust insert row dev24
    }

    // ---- builder draft state (blueprint + name + dust) ----
    private SuitDesign design = SuitDesign.MODEL22;
    private int dust = SuitDesign.STARTER_DUST;
    /** Name being typed for the next build (mirrors the
     *  name box in builder mode; kept apart so viewing a
     *  built suit never overwrites the draft). */
    private String draftName = "";
    private boolean draftDirty = false;
    private int appliedDraftVersion = -1;
    private long draftSaveAt = 0L;
    private boolean applyingName = false;

    // ---- selection / view state ----
    /** Built suit shown in the centre ("" = builder). */
    private String selectedSuitId = "";
    private float previewYaw = 0f;
    private float previewPitch = 0f;
    private int leftScroll = 0;
    private int rightScroll = 0;
    private String message = "";
    private long messageUntil = 0L;
    private String armedAction = ""; // two-click confirms
    private long armedUntil = 0L;
    /** Local mirror of the server 2s repair cooldown. */
    private long repairCooldownUntilMs = 0L;
    private boolean refreshSent = false;

    // ---- server round-trip / build animation ----
    private static final int PENDING_NONE = 0;
    private static final int PENDING_BUILD = 1;
    private static final int PENDING_RENAME = 2;
    private int pendingKind = PENDING_NONE;
    private int pendingVersion = -1;
    private long pendingSince = 0L;
    private int pendingSuitCount = 0;
    private String pendingRenameId = "";
    private String pendingRenameName = "";
    private long buildAnimStart = -1L;
    private String builtSuitName = "";

    // ---- widgets / layout ----
    private EditBox nameBox;
    private int px, py, pw, ph;
    private int leftX, leftW, centreX, centreW, rightX, rightW;
    private int leftCX, leftCW, rightCX, rightCW;
    private int bodyY, bodyH, previewY, previewH, summaryY;
    private List<Component> tooltip;
    /** Click regions rebuilt during render. */
    private final List<Object[]> leftRows = new ArrayList<>();
    private final List<Object[]> rightCards = new ArrayList<>();
    private int leftContentH = 0;
    private int rightContentH = 0;
    /** Owned counts across all item sources, refreshed
     *  once per frame and shared by every panel. */
    private Map<Item, Integer> owned = Map.of();

    // ---- preview drag ----
    private boolean pressInPreview = false;
    private boolean draggedPreview = false;
    private double pressX, pressY;

    public WorkshopScreen() {
        super(Component.literal("ARCHEART Workshop"));
        // Restore the saved draft (blueprint, name, dust).
        // If the login sync has not landed yet, the REFRESH
        // answer applies it in render().
        appliedDraftVersion = WorkshopClientState.draftVersion;
        if (WorkshopClientState.draft() != null) {
            applyDraft(WorkshopClientState.draft());
        }
    }

    @Override
    protected void init() {
        nameBox = new EditBox(font, 0, 0, 100, 16,
                Component.literal("Suit name"));
        nameBox.setHint(Component.literal("Suit name"));
        nameBox.setMaxLength(24);
        nameBox.setResponder(value -> {
            if (applyingName || suitMode()) return;
            draftName = value;
            scheduleDraftSave();
        });
        addRenderableWidget(nameBox);
        WorkshopClientState.SuitEntry s = selectedSuit();
        setNameBox(s != null ? s.name : draftName);
        // Fresh suits + Ender Chest / Shulker counts on
        // open (init also runs on resize: send once).
        if (!refreshSent) {
            refreshSent = true;
            ModNetwork.CHANNEL.sendToServer(
                    new WorkshopActionPacket(
                            WorkshopActionPacket.REFRESH,
                            "", "", "", "",
                            new String[0], new String[0],
                            0, -1));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Closing saves the draft if it changed locally, so
     *  opening/closing before the sync lands can never
     *  overwrite a saved draft with defaults. */
    @Override
    public void removed() {
        if (draftDirty) saveDraftNow();
        super.removed();
    }

    // ---------- draft persistence ----------

    /** Restore a server draft: blueprint, name, dust. */
    private void applyDraft(
            com.omni.power.armor.WorkshopDraft draft) {
        if (draft == null) {
            design = SuitDesign.MODEL22;
            draftName = "";
            dust = SuitDesign.STARTER_DUST;
        } else {
            SuitDesign d = SuitDesign.byId(draft.designId);
            if (d != null) design = d;
            draftName = draft.name;
            dust = draft.dust;
            if (!draftName.isEmpty()) say("Draft restored");
        }
        if (nameBox != null && !suitMode()) {
            setNameBox(draftName);
        }
    }

    /** A fresher server draft landed: apply it only if
     *  the player has not touched the draft this session. */
    private void maybeApplySyncedDraft() {
        if (WorkshopClientState.draftVersion
                == appliedDraftVersion) {
            return;
        }
        appliedDraftVersion = WorkshopClientState.draftVersion;
        if (!draftDirty) {
            applyDraft(WorkshopClientState.draft());
        }
    }

    private void markDraftDirty() {
        draftDirty = true;
        saveDraftNow();
    }

    /** Typing / dust scroll: save after a quiet moment;
     *  removed() flushes immediately on close. */
    private void scheduleDraftSave() {
        draftDirty = true;
        draftSaveAt = System.currentTimeMillis() + 500;
    }

    private void flushDraftSaveIfDue() {
        if (draftSaveAt > 0
                && System.currentTimeMillis() >= draftSaveAt) {
            saveDraftNow();
        }
    }

    /** SAVE_DRAFT: no items move, server stores it. */
    private void saveDraftNow() {
        draftSaveAt = 0L;
        ModNetwork.CHANNEL.sendToServer(
                new WorkshopActionPacket(
                        ACT_SAVE_DRAFT, "", design.id,
                        draftName, "",
                        emptyStrings(11), emptyStrings(5),
                        dust, -1));
    }

    private static String[] emptyStrings(int n) {
        String[] out = new String[n];
        java.util.Arrays.fill(out, "");
        return out;
    }

    private void setNameBox(String value) {
        if (nameBox == null) return;
        applyingName = true;
        nameBox.setValue(value == null ? "" : value);
        applyingName = false;
    }

    // ---------- layout ----------

    private void layout() {
        px = 4;
        py = 4;
        pw = width - 8;
        ph = height - 8;
        int innerX = px + 8;
        int innerW = pw - 16;
        // Centre preview gets the space the lists do not
        // need; minimums shrink on very narrow windows so
        // the three columns can never overlap.
        if (innerW < 360) {
            // Very narrow window: plain proportions, so
            // the centre (and its Build button) survives.
            leftW = innerW * 28 / 100;
            rightW = innerW * 22 / 100;
        } else {
            leftW = Mth.clamp(innerW * 26 / 100, 140, 190);
            rightW = Mth.clamp(innerW * 20 / 100, 104, 150);
        }
        centreW = innerW - leftW - rightW - 12;
        leftX = innerX;
        centreX = leftX + leftW + 6;
        rightX = centreX + centreW + 6;
        leftCX = leftX + 6;
        leftCW = leftW - 12;
        rightCX = rightX + 6;
        rightCW = rightW - 12;
        bodyY = py + (compact() ? 27 : 30);
        bodyH = ph - (compact() ? 31 : 36);
        // Centre: preview hero, one toast strip, controls.
        previewY = bodyY;
        previewH = Math.max(72, bodyH - panelH() - 21);
        summaryY = bodyY + bodyH - panelH();
    }

    private WorkshopClientState.SuitEntry selectedSuit() {
        return selectedSuitId.isEmpty() ? null
                : WorkshopClientState.byId(selectedSuitId);
    }

    private boolean suitMode() {
        return selectedSuit() != null;
    }

    private SuitDesign previewDesign() {
        WorkshopClientState.SuitEntry s = selectedSuit();
        if (s != null) {
            SuitDesign d = SuitDesign.byId(s.designId);
            if (d != null) return d;
        }
        return design;
    }

    private void say(String msg) {
        message = msg;
        messageUntil = System.currentTimeMillis() + 4500;
    }

    private boolean armed(String action) {
        return armedAction.equals(action)
                && System.currentTimeMillis() < armedUntil;
    }

    // ================= render =================

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY,
                       float partialTick) {
        layout();
        maybeApplySyncedDraft();
        flushDraftSaveIfDue();
        checkPending();
        owned = ownedCounts();
        tooltip = null;
        renderBackground(g);
        g.fill(px, py, px + pw, py + ph, BG);
        g.fill(px, py, px + pw, py + 24, HEADER);
        g.fill(px, py + 24, px + pw, py + 25, CYAN);
        border(g, px, py, pw, ph, BORDER);
        float titleScale = compact() ? 1.05f : 1.25f;
        drawScaled(g, "§lARCHEART WORKSHOP", px + 10, py + 6,
                titleScale, TEXT);
        int titleW = scaledWidth("§lARCHEART WORKSHOP",
                titleScale);
        String mode = suitMode() ? "Built suit" : "Building";
        int modeColor = suitMode() ? CYAN : GOLD;
        int pillW = font.width(mode) + 12;
        int pillX = px + 16 + titleW;
        if (pillX + pillW < px + pw - 130) {
            g.fill(pillX, py + 5, pillX + pillW, py + 19,
                    0xFF14141C);
            border(g, pillX, py + 5, pillW, 14, modeColor);
            g.drawCenteredString(font, mode,
                    pillX + pillW / 2, py + 8, modeColor);
        }
        String hint = "Drag rotate · ["
                + ClientSetup.keyName(ClientSetup.OPEN_SCREEN)
                + "] menu · Esc close";
        int hintRoom = px + pw - 10 - (pillX + pillW + 12);
        if (font.width(hint) > hintRoom) {
            hint = "Drag rotate · Esc close";
        }
        if (font.width(hint) <= hintRoom) {
            g.drawString(font, hint,
                    px + pw - 10 - font.width(hint), py + 8,
                    FAINT, true);
        }
        renderLeft(g, mouseX, mouseY);
        renderCentre(g, mouseX, mouseY);
        renderRight(g, mouseX, mouseY);
        positionWidgets();
        super.render(g, mouseX, mouseY, partialTick);
        renderBuildAnimation(g);
        if (tooltip != null) {
            g.renderComponentTooltip(font, tooltip,
                    mouseX, mouseY);
        }
    }

    private void positionWidgets() {
        if (nameBox == null) return;
        nameBox.setX(centreX + 8);
        nameBox.setY(nameRowY());
        nameBox.setHeight(nameRowH());
        nameBox.setWidth(suitMode()
                ? centreW - 16 - renameRect()[2] - 4
                : centreW - 16);
    }

    /** Server answered a BUILD / rename: celebrate only
     *  when the change really landed (it re-syncs on
     *  failure too). */
    private void checkPending() {
        if (pendingKind == PENDING_NONE) return;
        if (WorkshopClientState.version != pendingVersion) {
            int kind = pendingKind;
            pendingKind = PENDING_NONE;
            if (kind == PENDING_BUILD) {
                if (WorkshopClientState.suits().size()
                        <= pendingSuitCount) {
                    SuitSounds.uiError();
                    say("Server refused · see chat");
                    return;
                }
                buildAnimStart = System.currentTimeMillis();
                List<WorkshopClientState.SuitEntry> suits =
                        WorkshopClientState.suits();
                WorkshopClientState.SuitEntry built =
                        suits.get(suits.size() - 1);
                selectedSuitId = built.id;
                setNameBox(built.name);
                // Draft consumed: name cleared, blueprint
                // and dust kept for the next suit.
                draftName = "";
                markDraftDirty();
                say("Built! Lock in, then ["
                        + ClientSetup.keyName(
                                ClientSetup.TOGGLE_MODE)
                        + "] Battle");
            } else {
                WorkshopClientState.SuitEntry s =
                        WorkshopClientState.byId(
                                pendingRenameId);
                if (s == null
                        || !s.name.equals(pendingRenameName)) {
                    SuitSounds.uiError();
                    say("Rename refused · see chat");
                    if (s != null
                            && s.id.equals(selectedSuitId)) {
                        setNameBox(s.name);
                    }
                    return;
                }
                if (s.id.equals(selectedSuitId)) {
                    setNameBox(s.name);
                }
                // EDIT clears the server draft; re-save the
                // local builder draft so it survives.
                markDraftDirty();
                say("Renamed to " + s.name);
            }
        } else if (System.currentTimeMillis() - pendingSince
                > 6000) {
            pendingKind = PENDING_NONE;
            say("No server answer yet · items safe");
        }
    }

    // ---------- left column: blueprints ----------

    private int leftListTop() {
        return bodyY + 24;
    }

    private int leftListH() {
        return bodyH - 28;
    }

    private void renderLeft(GuiGraphics g, int mouseX,
                            int mouseY) {
        panel(g, leftX, bodyY, leftW, bodyH);
        g.drawString(font, "§lBlueprints", leftCX + 2,
                bodyY + 7, TEXT, true);
        pillRight(g, leftCX + leftCW, bodyY + 5,
                String.valueOf(SuitDesign.KEPT.size()),
                SOFT);
        divider(g, leftCX, bodyY + 20, leftCW);
        int listY = leftListTop();
        int listH = leftListH();
        leftRows.clear();
        g.enableScissor(leftCX, listY, leftCX + leftCW,
                listY + listH);
        int y = listY - leftScroll;
        int startY = y;
        int rowW = leftCW - 6;
        for (SuitDesign.Material material
                : SuitDesign.Material.values()) {
            // Only materials with a kept suit get a section
            // (Leather/Iron rendered empty 0/4 headers).
            boolean anyKept = false;
            for (SuitDesign d : SuitDesign.KEPT) {
                if (d.material == material) anyKept = true;
            }
            if (!anyKept) continue;
            int piecesOwned = armorPiecesOwned(material);
            boolean setOwned = creative() || piecesOwned == 4;
            String mat = materialLabel(material);
            g.drawString(font, "§l" + mat, leftCX + 2, y + 3,
                    GOLD, true);
            String status = creative() ? "Creative"
                    : piecesOwned + "/4 armor";
            drawFitRight(g, status, leftCX + rowW, y + 3,
                    rowW - font.width("§l" + mat) - 8,
                    setOwned ? GREEN : RED);
            y += 16;
            for (SuitDesign d : SuitDesign.KEPT) {
                if (d.material != material) continue;
                int rowH = 30;
                boolean hov = mouseX >= leftCX
                        && mouseX < leftCX + rowW
                        && mouseY >= y && mouseY < y + rowH - 2
                        && mouseY >= listY
                        && mouseY < listY + listH;
                boolean sel = !suitMode() && design == d;
                g.fill(leftCX, y, leftCX + rowW, y + rowH - 2,
                        sel ? SELECT_BG
                                : hov ? ROW_HOVER : ROW);
                if (sel) {
                    g.fill(leftCX, y, leftCX + 3,
                            y + rowH - 2, CYAN);
                }
                if (y + rowH > listY && y < listY + listH) {
                    SuitPreviewRenderer.render(g, d,
                            leftCX + 14, y + rowH - 3,
                            SuitPreviewRenderer.fitScale(d,
                                    22, rowH - 4),
                            0f, 0f);
                }
                int tx = leftCX + 28;
                int tw = rowW - 32;
                drawFit(g, d.displayName, tx, y + 3, tw,
                        sel ? CYAN : TEXT);
                drawFit(g, d.neutralSubtitle(), tx, y + 15,
                        tw, SOFT);
                if (hov) {
                    tooltip = HelpTip.lines(
                            d.displayName + " · " + mat,
                            creative()
                                    ? "Creative · click pick"
                                    : setOwned
                                            ? "Armor ready"
                                                    + " · click pick"
                                            : "Armor "
                                                    + piecesOwned
                                                    + "/4 · click pick");
                }
                leftRows.add(new Object[]{d, y, rowH});
                y += rowH;
            }
            y += 4;
        }
        g.disableScissor();
        leftContentH = y - startY;
        leftScroll = Mth.clamp(leftScroll, 0,
                Math.max(0, leftContentH - listH));
        scrollbar(g, leftCX + leftCW - 3, listY, listH,
                leftContentH, leftScroll);
    }

    // ---------- centre: big preview + controls ----------

    private void renderCentre(GuiGraphics g, int mouseX,
                              int mouseY) {
        g.fill(centreX, previewY, centreX + centreW,
                previewY + previewH, 0xFF0D0D15);
        border(g, centreX, previewY, centreW, previewH,
                BORDER);
        int accent = suitMode()
                ? trimColorOf(selectedSuit().trim) : CYAN;
        g.fill(centreX, previewY + previewH - 2,
                centreX + centreW, previewY + previewH,
                accent);
        int cx = centreX + centreW / 2;
        int floorW = Mth.clamp(centreW / 4, 40, 90);
        g.fill(cx - floorW, previewY + previewH - 8,
                cx + floorW, previewY + previewH - 6,
                0xFF26263A);
        g.fill(cx - floorW * 2 / 3, previewY + previewH - 6,
                cx + floorW * 2 / 3, previewY + previewH - 4,
                0xFF32324A);
        renderSuitPreview(g);

        // Title pill over the preview top.
        SuitDesign d = previewDesign();
        String title = suitMode()
                ? suitTitle(selectedSuit()) : d.displayName;
        String sub = d.neutralSubtitle()
                + (suitMode() ? "" : " set");
        int pillMaxW = centreW - 16;
        float titleScale = Math.min(compact() ? 1.0f : 1.2f,
                (pillMaxW - 16) / (float) Math.max(1,
                        font.width("§l" + title)));
        titleScale = Math.max(0.62f, titleScale);
        float subScale = Math.min(compact() ? 0.85f : 1f,
                (pillMaxW - 16) / (float) Math.max(1,
                        font.width(sub)));
        String shownTitle = clip(title,
                (int) ((pillMaxW - 16) / titleScale));
        int pillW = Math.min(pillMaxW, Math.max(
                scaledWidth("§l" + shownTitle, titleScale),
                scaledWidth(sub, subScale)) + 18);
        int pillX = cx - pillW / 2;
        int pillY = previewY + (compact() ? 3 : 5);
        int pillH = compact() ? 25 : 30;
        g.fill(pillX, pillY, pillX + pillW, pillY + pillH,
                0xC8101018);
        border(g, pillX, pillY, pillW, pillH, BORDER);
        g.fill(pillX, pillY, pillX + pillW, pillY + 2, accent);
        drawCentredScaled(g, "§l" + shownTitle, cx,
                pillY + (compact() ? 3 : 4), titleScale, TEXT);
        drawCentredScaled(g, sub, cx,
                pillY + (compact() ? 14 : 18), subScale, SOFT);

        renderToast(g);
        if (suitMode()) {
            renderSuitControls(g, mouseX, mouseY);
        } else {
            renderBuilderControls(g, mouseX, mouseY);
        }
    }

    /** The real geo suit, big: no rails around it now, so
     *  it fills the preview between title pill and floor. */
    private void renderSuitPreview(GuiGraphics g) {
        SuitDesign d = previewDesign();
        int cx = centreX + centreW / 2;
        int feetY = previewY + previewH - 6;
        // Proof-measured: the geo draw lands at roughly
        // half the fitScale height in GUI space, so the
        // hero scales up to fill the panel (thumbnails
        // keep plain fitScale).
        float scale = Math.max(14f,
                SuitPreviewRenderer.fitScale(d,
                        Math.max(48, centreW - 24),
                        Math.max(48, previewH
                                - (compact() ? 36 : 44)))
                        * (compact() ? 1.45f : 1.85f));
        SuitPreviewRenderer.render(g, d, cx, feetY, scale,
                previewYaw, previewPitch);
    }

    /** One short feedback line in its own strip between
     *  preview and controls; never over the suit. */
    private void renderToast(GuiGraphics g) {
        if (System.currentTimeMillis() >= messageUntil
                || message.isEmpty()) {
            return;
        }
        int boxW = centreW - 12;
        int boxX = centreX + 6;
        int boxY = previewY + previewH + 2;
        g.fill(boxX, boxY, boxX + boxW, boxY + 17,
                0xE614141C);
        border(g, boxX, boxY, boxW, 17, AMBER);
        g.fill(boxX, boxY, boxX + 3, boxY + 17, AMBER);
        drawFitCentred(g, message, boxX + boxW / 2,
                boxY + 4, boxW - 14, TEXT);
    }

    private String suitTitle(WorkshopClientState.SuitEntry s) {
        SuitDesign d = SuitDesign.byId(s.designId);
        String name = d != null
                ? SuitDesign.savedNameDisplay(s.name, d)
                : (s.name.isEmpty() ? "Suit" : s.name);
        return name + (s.id.equals(
                WorkshopClientState.lockedSuitId)
                ? " · Locked in" : "");
    }

    private static final String[][] TRIM_COLORS = {
            {"", "8A8A9A"}, {"amethyst", "B388FF"},
            {"emerald", "3DDC84"}, {"copper", "FF9E57"},
            {"redstone", "FF4444"}, {"lapis", "4D7CFF"},
            {"glow_ink", "7FE7FF"}, {"echo", "2EC4B6"}};

    private static int trimColorOf(String trimId) {
        for (String[] trim : TRIM_COLORS) {
            if (trim[0].equals(trimId)) {
                return 0xFF000000
                        | Integer.parseInt(trim[1], 16);
            }
        }
        return 0xFF8A8A9A;
    }

    // ---------- centre controls: builder ----------

    private boolean wideCentre() {
        return centreW >= 210;
    }

    private boolean narrowCentre() {
        return centreW < 150;
    }

    private int[] dustMinusRect() {
        int x = centreX + 8 + (wideCentre() ? 46 : 0);
        return new int[]{x, actionRowY(),
                wideCentre() ? 18
                        : narrowCentre() ? 11 : 13,
                actionRowH()};
    }

    private int[] dustPlusRect() {
        int[] minus = dustMinusRect();
        int countW = wideCentre() ? 34
                : narrowCentre() ? 24 : 26;
        return new int[]{minus[0] + minus[2] + countW,
                actionRowY(), minus[2], actionRowH()};
    }

    private int[] buildRect() {
        int[] plus = dustPlusRect();
        int resetW = wideCentre() ? 54
                : narrowCentre() ? 32 : 36;
        int gap = wideCentre() ? 6 : narrowCentre() ? 3 : 4;
        int x = plus[0] + plus[2] + gap + resetW + gap;
        return new int[]{x, actionRowY(),
                centreX + centreW - 8 - x, actionRowH()};
    }

    private int[] resetRect() {
        int[] build = buildRect();
        int w = wideCentre() ? 54
                : narrowCentre() ? 32 : 36;
        int gap = wideCentre() ? 6 : narrowCentre() ? 3 : 4;
        return new int[]{build[0] - gap - w, actionRowY(),
                w, actionRowH()};
    }

    private int[] renameRect() {
        int w = wideCentre() ? 64
                : narrowCentre() ? 44 : 52;
        return new int[]{centreX + centreW - 8 - w,
                nameRowY(), w, nameRowH()};
    }

    private boolean draftResettable() {
        return !draftName.isEmpty()
                || dust != SuitDesign.STARTER_DUST;
    }

    private void renderBuilderControls(GuiGraphics g,
                                       int mouseX, int mouseY) {
        panel(g, centreX, summaryY, centreW, panelH());
        // Armor set row: 4 piece icons, green = owned.
        int iconBox = narrowCentre() ? 16
                : compact() ? 18 : 20;
        int ix = centreX + 8;
        int iy = summaryY + (compact() ? 5 : 6);
        List<String> missing = new ArrayList<>();
        for (Item piece : armorSet(design.material)) {
            boolean have = creative()
                    || owned.getOrDefault(piece, 0) >= 1;
            if (!have) {
                missing.add(new ItemStack(piece)
                        .getHoverName().getString());
            }
            g.fill(ix, iy, ix + iconBox, iy + iconBox,
                    0xFF101018);
            border(g, ix, iy, iconBox, iconBox,
                    have ? GREEN : RED);
            renderItemSized(g, new ItemStack(piece),
                    ix + 2, iy + 2, iconBox - 4);
            ix += iconBox + 3;
        }
        int textX = ix + 3;
        int textW = centreX + centreW - 8 - textX;
        String mat = materialLabel(design.material);
        int piecesOwned = 4 - missing.size();
        boolean dustOk = creative()
                || owned.getOrDefault(Items.REDSTONE, 0)
                        >= dust;
        String line1 = creative() ? "Creative · free"
                : missing.isEmpty() ? mat + " set ready"
                : mat + " set " + piecesOwned + "/4";
        drawFit(g, line1, textX, iy + 1, textW,
                missing.isEmpty() ? GREEN : RED);
        String line2 = creative() ? "Armor + dust included"
                : !missing.isEmpty()
                        ? "Missing: " + String.join(", ",
                                missing)
                : dustOk ? "Ready to build"
                : "Need " + dust + " dust · own "
                        + owned.getOrDefault(
                                Items.REDSTONE, 0);
        drawFit(g, line2, textX, iy + 12, textW,
                missing.isEmpty() && dustOk ? SOFT : AMBER);

        // Dust stepper + Reset + Build.
        int rowY = actionRowY();
        if (wideCentre()) {
            g.drawString(font, "Dust", centreX + 8,
                    rowY + 6, SOFT, true);
            renderItemSized(g, new ItemStack(Items.REDSTONE),
                    centreX + 32, rowY + 1,
                    Math.min(18, actionRowH() - 2));
        }
        int[] minus = dustMinusRect();
        int[] plus = dustPlusRect();
        button(g, minus, "−", dust > 1,
                hover(minus, mouseX, mouseY), BORDER);
        drawFitCentred(g, dust + "/64",
                (minus[0] + minus[2] + plus[0]) / 2,
                rowY + (compact() ? 5 : 6),
                plus[0] - minus[0] - minus[2] - 2,
                dustOk ? GREEN : RED);
        button(g, plus, "+", dust < SuitDesign.MAX_DUST,
                hover(plus, mouseX, mouseY), BORDER);
        int[] reset = resetRect();
        boolean resetArmed = armed("RESET_DRAFT");
        buttonDanger(g, reset, resetArmed ? "Sure?" : "Reset",
                draftResettable() && pendingKind == PENDING_NONE,
                hover(reset, mouseX, mouseY), resetArmed);
        int[] build = buildRect();
        boolean can = canBuild();
        buttonPrimary(g, build,
                pendingKind != PENDING_NONE ? "Wait" : "Build",
                can && pendingKind == PENDING_NONE,
                hover(build, mouseX, mouseY));
        if (hover(build, mouseX, mouseY)) {
            tooltip = HelpTip.lines(
                    can ? creative() ? "Creative · free"
                            : "Ready · click build"
                            : "Missing items",
                    can ? mat + " set + " + dust + " dust"
                            : missingShort());
        } else if (hover(reset, mouseX, mouseY)) {
            tooltip = HelpTip.lines(
                    resetArmed ? "Click again: reset draft"
                            : draftResettable()
                                    ? "Clear name + dust"
                                    : "Draft already clean",
                    "Blueprint stays");
        } else if (mouseX >= centreX + 4
                && mouseX < plus[0] + plus[2]
                && mouseY >= rowY
                && mouseY < rowY + actionRowH()) {
            tooltip = HelpTip.lines("1 dust = 250 Power",
                    creative() ? "Creative: free"
                            : "Own " + owned.getOrDefault(
                                    Items.REDSTONE, 0)
                                    + " · Shift = ±8");
        }
    }

    // ---------- centre controls: built suit ----------

    private void renderSuitControls(GuiGraphics g,
                                    int mouseX, int mouseY) {
        panel(g, centreX, summaryY, centreW, panelH());
        WorkshopClientState.SuitEntry s = selectedSuit();
        SuitDesign d = previewDesign();
        int cond = s.conditionPercent();
        int condColor = cond > 60 ? SOFT
                : cond >= 30 ? AMBER : RED;
        int iy = summaryY + (compact() ? 5 : 6);
        drawFit(g, "Condition " + cond + "% · "
                        + s.dustCount() + " dust",
                centreX + 8, iy + 1, centreW - 16, condColor);
        drawFit(g, d.displayName + " · by "
                        + (s.creatorName.isEmpty() ? "you"
                                : s.creatorName),
                centreX + 8, iy + 12, centreW - 16, SOFT);
        int[] rename = renameRect();
        boolean changed = nameBox != null
                && !nameBox.getValue().trim().isEmpty()
                && !SuitWorkshop.sanitizeName(
                        nameBox.getValue(), d.displayName)
                        .equals(s.name);
        button(g, rename, "Rename",
                changed && pendingKind == PENDING_NONE,
                hover(rename, mouseX, mouseY), CYAN);
        if (hover(rename, mouseX, mouseY)) {
            tooltip = HelpTip.lines(changed
                    ? "Save new name" : "Type a new name");
        }
        boolean locked = s.id.equals(
                WorkshopClientState.lockedSuitId);
        drawFitCentred(g, locked
                        ? "Locked in · [" + ClientSetup.keyName(
                                ClientSetup.TOGGLE_MODE)
                                + "] Battle"
                        : "Not locked in · Lock on right",
                centreX + centreW / 2,
                actionRowY() + (compact() ? 5 : 6),
                centreW - 16, locked ? GREEN : FAINT);
    }

    // ---------- right column: built suits ----------

    private int rightActionsY() {
        return bodyY + bodyH - rightActionsH();
    }

    private int rightListTop() {
        return bodyY + 44;
    }

    private int[] newSuitRect() {
        return new int[]{rightCX, bodyY + 22, rightCW, 18};
    }

    /** Dust insert buttons: 0 = +1, 1 = +8, 2 = Fill. */
    private int[] dustInsertRect(int i) {
        int labelH = compact() ? 12 : 14;
        int btnH = compact() ? 15 : 18;
        int gap = 3;
        int w = (rightCW - gap * 2) / 3;
        return new int[]{rightCX + i * (w + gap),
                rightActionsY() + labelH + 11, w, btnH};
    }

    /** 0 Lock/Unlock, 1 Repair, 2 Take, 3 Dismantle. */
    private int[] rightActionRect(int i) {
        int labelH = compact() ? 12 : 14;
        int btnH = compact() ? 15 : 18;
        int gap = compact() ? 3 : 4;
        return new int[]{rightCX,
                rightActionsY() + labelH + 11 + btnH + gap
                        + i * (btnH + gap),
                rightCW, btnH};
    }

    private void renderRight(GuiGraphics g, int mouseX,
                             int mouseY) {
        panel(g, rightX, bodyY, rightW, bodyH);
        g.drawString(font, "§lBuilt suits", rightCX + 2,
                bodyY + 7, TEXT, true);
        pillRight(g, rightCX + rightCW, bodyY + 5,
                String.valueOf(
                        WorkshopClientState.suits().size()),
                SOFT);
        int[] newSuit = newSuitRect();
        button(g, newSuit, "+ New suit", true,
                hover(newSuit, mouseX, mouseY), CYAN);
        if (hover(newSuit, mouseX, mouseY)) {
            tooltip = HelpTip.lines("Pick a blueprint");
        }
        int listY = rightListTop();
        int listH = rightActionsY() - listY - 4;
        rightCards.clear();
        g.enableScissor(rightCX, listY, rightCX + rightCW,
                listY + listH);
        int y = listY - rightScroll;
        int startY = y;
        int cardW = rightCW - 6;
        int cardH = compact() ? 48 : 54;
        if (WorkshopClientState.suits().isEmpty()) {
            drawFitCentred(g, "No suits yet.",
                    rightCX + cardW / 2, y + 8, cardW - 8,
                    SOFT);
            drawFitCentred(g, "Pick blueprint,",
                    rightCX + cardW / 2, y + 21, cardW - 8,
                    FAINT);
            drawFitCentred(g, "then Build.",
                    rightCX + cardW / 2, y + 33, cardW - 8,
                    FAINT);
            y += 48;
        }
        for (WorkshopClientState.SuitEntry s
                : WorkshopClientState.suits()) {
            boolean hov = mouseX >= rightCX
                    && mouseX < rightCX + cardW
                    && mouseY >= y && mouseY < y + cardH - 4
                    && mouseY >= listY
                    && mouseY < listY + listH;
            boolean sel = s.id.equals(selectedSuitId);
            boolean locked = s.id.equals(
                    WorkshopClientState.lockedSuitId);
            g.fill(rightCX, y, rightCX + cardW,
                    y + cardH - 4,
                    sel ? SELECT_BG : hov ? ROW_HOVER : ROW);
            if (sel) {
                border(g, rightCX, y, cardW, cardH - 4, CYAN);
            }
            if (locked) {
                g.fill(rightCX, y, rightCX + 3,
                        y + cardH - 4, GREEN);
            }
            SuitDesign d = SuitDesign.byId(s.designId);
            if (d != null && y + cardH > listY
                    && y < listY + listH) {
                SuitPreviewRenderer.render(g, d,
                        rightCX + 13, y + cardH - 8,
                        SuitPreviewRenderer.fitScale(d,
                                22, cardH - 12),
                        0f, 0f);
            }
            g.fill(rightCX + 3, y + cardH - 7,
                    rightCX + cardW - 3, y + cardH - 5,
                    trimColorOf(s.trim));
            int tx = rightCX + 25;
            int tw = cardW - 30;
            String name = d != null
                    ? SuitDesign.savedNameDisplay(s.name, d)
                    : (s.name.isEmpty() ? "Suit" : s.name);
            int lineGap = compact() ? 10 : 11;
            int ty = y + (compact() ? 3 : 4);
            drawFit(g, name, tx, ty, tw, sel ? CYAN : TEXT);
            drawFitExact(g, "by " + (s.creatorName.isEmpty()
                            ? "you" : s.creatorName),
                    tx, ty + lineGap, tw, SOFT);
            int cond = s.conditionPercent();
            int condColor = cond > 60 ? SOFT
                    : cond >= 30 ? AMBER : RED;
            if (cond < 15) {
                float pulse = 0.55f + 0.45f * (float) Math.abs(
                        Math.sin(System.currentTimeMillis()
                                / 160.0));
                condColor = ((int) (255 * pulse) << 24)
                        | (condColor & 0xFFFFFF);
            }
            drawFit(g, (cond < 15 ? "⚠ " : "")
                            + s.dustCount() + " dust · "
                            + cond + "%",
                    tx, ty + lineGap * 2, tw, condColor);
            if (locked) {
                drawFit(g, "Locked in", tx, ty + lineGap * 3,
                        tw, GREEN);
            }
            if (hov) {
                tooltip = HelpTip.lines(name,
                        "Condition " + cond + "% · Power "
                                + (int) s.power);
            }
            rightCards.add(new Object[]{s, y, cardH});
            y += cardH;
        }
        g.disableScissor();
        rightContentH = y - startY;
        rightScroll = Mth.clamp(rightScroll, 0,
                Math.max(0, rightContentH - listH));
        scrollbar(g, rightCX + rightCW - 3, listY, listH,
                rightContentH, rightScroll);

        // Actions for the selected built suit.
        divider(g, rightCX, rightActionsY(), rightCW);
        g.drawString(font, "Suit actions", rightCX + 2,
                rightActionsY() + 3, FAINT, true);
        // dev24 clear dust insert/load row: +1 / +8 / Fill,
        // owned + sources shown, server rollback-safe.
        {
            WorkshopClientState.SuitEntry ds = selectedSuit();
            int dustOwned = owned.getOrDefault(Items.REDSTONE, 0);
            var src = WorkshopClientState.sources()
                    .get("minecraft:redstone");
            String srcLabel = creative() ? "free"
                    : "own " + dustOwned
                    + (src != null && src.remoteTotal() > 0
                            ? " (incl Ender/Shulker)" : "");
            drawFit(g, ds == null ? "Insert dust"
                            : "Insert dust " + ds.dustCount()
                                    + "/64 · " + srcLabel,
                    rightCX + 2, rightActionsY()
                            + (compact() ? 12 : 14),
                    rightCW - 4, SOFT);
            String[] dl = {"+1 dust", "+8 dust", "Fill"};
            boolean canDust = ds != null && ds.dustCount() < 64
                    && (creative() || dustOwned > 0);
            for (int i = 0; i < 3; i++) {
                int[] r = dustInsertRect(i);
                button(g, r, dl[i], canDust, hover(r, mouseX, mouseY),
                        canDust ? GREEN : BORDER);
                if (hover(r, mouseX, mouseY)) {
                    tooltip = HelpTip.lines(
                            ds == null ? "Pick a suit first"
                                    : ds.dustCount() >= 64
                                            ? "Suit full · 64 dust"
                                            : "Load redstone dust",
                            "1 dust = 250 Power · " + srcLabel);
                }
            }
        }
        WorkshopClientState.SuitEntry s = selectedSuit();
        boolean locked = s != null && s.id.equals(
                WorkshopClientState.lockedSuitId);
        int ironOwned = owned.getOrDefault(
                Items.IRON_INGOT, 0);
        int repairNeeded = s != null
                ? s.repairIngotsNeeded() : 0;
        boolean repairCooling = System.currentTimeMillis()
                < repairCooldownUntilMs;
        String repairLabel = s == null ? "Repair"
                : s.hp <= 0f ? "Destroyed"
                : repairNeeded <= 0 ? "Repair · full"
                : creative() ? "Repair · free"
                : ironOwned < repairNeeded
                        ? "Repair · " + ironOwned + "/"
                                + repairNeeded + " iron"
                        : "Repair · " + repairNeeded + " iron";
        String[] labels = {
                locked ? "Unlock" : "Lock in",
                repairCooling ? "Repair · wait" : repairLabel,
                armed("TAKE_ITEM") ? "Take? Sure?"
                        : "Take as item",
                armed("DISMANTLE") ? "Dismantle? Sure?"
                        : "Dismantle"};
        boolean[] enabled = {
                s != null,
                s != null && s.hp > 0f && repairNeeded > 0
                        && (creative() || ironOwned > 0)
                        && !repairCooling,
                s != null && !locked,
                s != null && !locked};
        for (int i = 0; i < 4; i++) {
            int[] r = rightActionRect(i);
            boolean hov = hover(r, mouseX, mouseY);
            if (i == 0 && !locked) {
                buttonPrimary(g, r, labels[i], enabled[i], hov);
            } else if (i == 3) {
                buttonDanger(g, r, labels[i], enabled[i], hov,
                        armed("DISMANTLE"));
            } else {
                boolean missingIron = i == 1 && !creative()
                        && s != null && repairNeeded > 0
                        && s.hp > 0f && ironOwned <= 0;
                button(g, r, labels[i], enabled[i], hov,
                        missingIron ? RED
                                : i == 1 && enabled[i] ? GREEN
                                : i == 2 && armed("TAKE_ITEM")
                                        ? RED : BORDER);
            }
            if (hov) {
                tooltip = switch (i) {
                    case 0 -> HelpTip.lines(
                            s == null ? "Pick a suit first"
                                    : locked
                                            ? "Unlock this suit"
                                            : "Lock in this suit",
                            s == null ? ""
                                    : "[" + ClientSetup.keyName(
                                            ClientSetup
                                                    .TOGGLE_MODE)
                                            + "] wears it");
                    case 1 -> HelpTip.lines(
                            s == null ? "Pick a suit first"
                                    : s.hp <= 0f
                                            ? "Destroyed"
                                            : repairNeeded <= 0
                                                    ? "Condition 100%"
                                                    : "Repair · "
                                                            + repairNeeded
                                                            + " iron",
                            s == null || repairNeeded <= 0
                                    ? ""
                                    : creative()
                                            ? "Free · 1 iron = 15%"
                                            : "Own " + ironOwned
                                                    + " · 1 = 15%");
                    case 2 -> HelpTip.lines(
                            s == null ? "Pick a suit first"
                                    : locked
                                            ? "Unlock suit first"
                                            : "Suit becomes item",
                            s == null || locked ? ""
                                    : "Right-click: wear again");
                    default -> HelpTip.lines(
                            s == null ? "Pick a suit first"
                                    : locked
                                            ? "Unlock suit first"
                                            : "Take suit apart",
                            s == null || locked ? ""
                                    : "Items back · click twice");
                };
            }
        }
    }

    // ---------- build animation overlay ----------

    /** Cosmetic assembly show after the server confirms
     *  a build; the suit already exists. */
    private void renderBuildAnimation(GuiGraphics g) {
        if (buildAnimStart < 0) return;
        long elapsed = System.currentTimeMillis()
                - buildAnimStart;
        long total = 2400;
        if (elapsed > total) {
            buildAnimStart = -1;
            return;
        }
        float p = elapsed / (float) total;
        int cx = centreX + centreW / 2;
        String[] stages = {"Legs lock in", "Chest seals",
                "Arms attach", "Helmet closes",
                "Core lights up"};
        int stage = Math.min(stages.length - 1,
                (int) (p * stages.length));
        g.fill(centreX, previewY, centreX + centreW,
                previewY + previewH, 0x66000000);
        float[] stageY = {0.82f, 0.44f, 0.58f, 0.27f, 0.50f};
        int sy = previewY + (int) (previewH * stageY[stage]);
        Random random = new Random(elapsed / 90);
        for (int i = 0; i < 26; i++) {
            int sx = cx + random.nextInt(77) - 38;
            int syy = sy + random.nextInt(25) - 12;
            int color = random.nextBoolean() ? GOLD : AMBER;
            g.fill(sx, syy, sx + 2, syy + 1, color);
            if (random.nextBoolean()) {
                line(g, sx, syy, sx + random.nextInt(13) - 6,
                        syy + random.nextInt(9) - 4, color);
            }
        }
        if (stage == stages.length - 1) {
            int coreY = previewY + (int) (previewH * 0.50f);
            int r = 4 + (int) (6 * (p * stages.length - stage));
            g.fill(cx - r, coreY - r, cx + r, coreY + r,
                    0x88FF4444);
            g.fill(cx - 2, coreY - 2, cx + 2, coreY + 2,
                    0xFFFFFFFF);
        }
        if (p > 0.92f) {
            int alpha = (int) (120 * (1f - (p - 0.92f) / 0.08f));
            g.fill(centreX, previewY, centreX + centreW,
                    previewY + previewH,
                    (alpha << 24) | 0xBFEFFF);
        }
        String label = (builtSuitName.isEmpty() ? ""
                : builtSuitName + " · ") + stages[stage] + "...";
        int ly = previewY + previewH - 16;
        int w = Math.min(centreW - 16, font.width(label));
        g.fill(cx - w / 2 - 5, ly - 3, cx + w / 2 + 5,
                ly + 12, 0xD0101018);
        drawFitCentred(g, label, cx, ly, centreW - 16, GOLD);
        g.fill(centreX + 6, previewY + previewH - 4,
                centreX + centreW - 6, previewY + previewH - 2,
                0xFF26263A);
        g.fill(centreX + 6, previewY + previewH - 4,
                centreX + 6 + (int) ((centreW - 12) * p),
                previewY + previewH - 2, GOLD);
    }

    // ---------- cost / ownership ----------

    static Item[] armorSet(SuitDesign.Material material) {
        String prefix = switch (material) {
            case LEATHER -> "leather";
            case CHAINMAIL -> "chainmail";
            case IRON -> "iron";
            case GOLD -> "golden";
            case DIAMOND -> "diamond";
            case NETHERITE -> "netherite";
        };
        return new Item[]{
                item(prefix + "_helmet"),
                item(prefix + "_chestplate"),
                item(prefix + "_leggings"),
                item(prefix + "_boots")};
    }

    private static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.get(
                new ResourceLocation("minecraft", id));
        return item == null ? Items.AIR : item;
    }

    private static String materialLabel(
            SuitDesign.Material material) {
        String name = material.name();
        return name.charAt(0)
                + name.substring(1).toLowerCase();
    }

    /** Creative: Workshop costs are free. Local gamemode
     *  is vanilla-synced; synced flag is the fallback. */
    private boolean creative() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null ? mc.player.isCreative()
                : WorkshopClientState.creative;
    }

    /** Owned counts across ALL item sources: live main
     *  inventory (worn armor/offhand never pay, matching
     *  the server) + synced Ender Chest / Shulker counts. */
    private Map<Item, Integer> ownedCounts() {
        Map<Item, Integer> counts = new LinkedHashMap<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            for (ItemStack stack
                    : mc.player.getInventory().items) {
                if (stack != null && !stack.isEmpty()) {
                    counts.merge(stack.getItem(),
                            stack.getCount(), Integer::sum);
                }
            }
        }
        for (Map.Entry<String,
                WorkshopClientState.SourceEntry> e
                : WorkshopClientState.sources().entrySet()) {
            Item item = BuiltInRegistries.ITEM.get(
                    new ResourceLocation(e.getKey()));
            if (item != null && item != Items.AIR) {
                counts.merge(item, e.getValue().remoteTotal(),
                        Integer::sum);
            }
        }
        return counts;
    }

    private int armorPiecesOwned(
            SuitDesign.Material material) {
        int pieces = 0;
        for (Item piece : armorSet(material)) {
            if (owned.getOrDefault(piece, 0) >= 1) pieces++;
        }
        return pieces;
    }

    /** Build needs only the armor set + chosen dust. */
    private boolean canBuild() {
        if (creative()) return true;
        return armorPiecesOwned(design.material) == 4
                && owned.getOrDefault(Items.REDSTONE, 0)
                        >= dust;
    }

    /** First missing items, few words, for hover/toast. */
    private String missingShort() {
        if (creative()) return "nothing (Creative)";
        List<String> missing = new ArrayList<>();
        for (Item piece : armorSet(design.material)) {
            if (owned.getOrDefault(piece, 0) < 1) {
                missing.add(new ItemStack(piece)
                        .getHoverName().getString());
            }
        }
        int dustOwned = owned.getOrDefault(
                Items.REDSTONE, 0);
        if (dustOwned < dust) {
            missing.add("Dust " + dustOwned + "/" + dust);
        }
        if (missing.isEmpty()) return "nothing";
        if (missing.size() <= 2) {
            return String.join(", ", missing);
        }
        return missing.get(0) + ", " + missing.get(1)
                + " +" + (missing.size() - 2) + " more";
    }

    // ---------- input ----------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY,
                                int button) {
        boolean handled = mouseClickedInner(mouseX, mouseY,
                button);
        if (handled && button == 0) SuitSounds.uiClick();
        return handled;
    }

    private boolean mouseClickedInner(double mouseX,
                                      double mouseY,
                                      int button) {
        layout();
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true; // name box focus etc.
        }
        if (button != 0) return false;
        int mx = (int) mouseX, my = (int) mouseY;
        setFocused(null);
        if (!armed("DISMANTLE") && !armed("TAKE_ITEM")
                && !armed("RESET_DRAFT")) {
            armedAction = "";
        }
        // Blueprint rows.
        if (mx >= leftCX && mx < leftCX + leftCW
                && my >= leftListTop()
                && my < leftListTop() + leftListH()) {
            for (Object[] row : leftRows) {
                int y = (Integer) row[1];
                int h = (Integer) row[2];
                if (my >= y && my < y + h - 2) {
                    pickBlueprint((SuitDesign) row[0]);
                    return true;
                }
            }
        }
        // Centre controls.
        if (suitMode()) {
            if (hover(renameRect(), mx, my)) {
                clickRename();
                return true;
            }
        } else {
            if (hover(dustMinusRect(), mx, my)) {
                dust = Math.max(1,
                        dust - (hasShiftDown() ? 8 : 1));
                markDraftDirty();
                return true;
            }
            if (hover(dustPlusRect(), mx, my)) {
                dust = Math.min(SuitDesign.MAX_DUST,
                        dust + (hasShiftDown() ? 8 : 1));
                markDraftDirty();
                return true;
            }
            if (hover(resetRect(), mx, my)) {
                clickResetDraft();
                return true;
            }
            if (hover(buildRect(), mx, my)) {
                clickBuild();
                return true;
            }
        }
        // Built suit cards + actions.
        if (hover(newSuitRect(), mx, my)) {
            selectedSuitId = "";
            armedAction = "";
            setNameBox(draftName);
            say("Pick a blueprint");
            return true;
        }
        int listTop = rightListTop();
        int listBottom = rightActionsY() - 4;
        if (mx >= rightCX && mx < rightCX + rightCW
                && my >= listTop && my < listBottom) {
            for (Object[] card : rightCards) {
                int y = (Integer) card[1];
                int h = (Integer) card[2];
                if (my >= y && my < y + h - 4) {
                    WorkshopClientState.SuitEntry s =
                            (WorkshopClientState.SuitEntry)
                                    card[0];
                    selectedSuitId = s.id;
                    armedAction = "";
                    setNameBox(s.name);
                    say(suitTitle(s));
                    return true;
                }
            }
        }
        for (int i = 0; i < 3; i++) {
            if (hover(dustInsertRect(i), mx, my)) {
                WorkshopClientState.SuitEntry ds = selectedSuit();
                if (ds == null) { say("Pick a suit first"); return true; }
                int amt = i == 0 ? 1 : i == 1 ? 8 : 64;
                send(ACT_RELOAD, ds, amt);
                say("Loading dust · 1 = 250 Power");
                return true;
            }
        }
        for (int i = 0; i < 4; i++) {
            if (hover(rightActionRect(i), mx, my)) {
                clickRightAction(i);
                return true;
            }
        }
        // Preview drag-rotate.
        if (mx >= centreX && mx < centreX + centreW
                && my >= previewY
                && my < previewY + previewH) {
            pressInPreview = true;
            draggedPreview = false;
            pressX = mouseX;
            pressY = mouseY;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY,
                                int button, double dragX,
                                double dragY) {
        if (pressInPreview && button == 0) {
            if (Math.abs(mouseX - pressX)
                    + Math.abs(mouseY - pressY) > 4) {
                draggedPreview = true;
            }
            if (draggedPreview) {
                previewYaw = Mth.wrapDegrees(
                        previewYaw + (float) dragX * 0.7f);
                previewPitch = Mth.clamp(
                        previewPitch + (float) dragY * 0.4f,
                        -35f, 35f);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button,
                dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY,
                                 int button) {
        if (pressInPreview && button == 0) {
            pressInPreview = false;
            draggedPreview = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double delta) {
        layout();
        int amount = (int) (delta * 18);
        if (mouseX >= leftX && mouseX < leftX + leftW
                && mouseY >= bodyY
                && mouseY < bodyY + bodyH) {
            leftScroll = Math.max(0, leftScroll - amount);
            return true;
        }
        if (mouseX >= rightX && mouseX < rightX + rightW
                && mouseY >= bodyY
                && mouseY < rightActionsY()) {
            rightScroll = Math.max(0, rightScroll - amount);
            return true;
        }
        if (mouseX >= centreX && mouseX < centreX + centreW
                && mouseY >= previewY
                && mouseY < previewY + previewH
                && !suitMode()) {
            dust = Mth.clamp(dust + (delta > 0 ? 1 : -1), 1,
                    SuitDesign.MAX_DUST);
            scheduleDraftSave();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode,
                              int modifiers) {
        // Enter in the name box = Build / Rename.
        if ((keyCode == 257 || keyCode == 335)
                && nameBox != null && nameBox.isFocused()) {
            if (suitMode()) {
                clickRename();
            } else {
                clickBuild();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---------- actions ----------

    private void pickBlueprint(SuitDesign d) {
        design = d;
        selectedSuitId = "";
        armedAction = "";
        setNameBox(draftName);
        markDraftDirty();
        say(d.displayName + " · "
                + materialLabel(d.material)
                + " set + dust");
    }

    /** RESET: clear draft name + dust, keep blueprint.
     *  Draft only; built suits are never touched. */
    private void clickResetDraft() {
        if (pendingKind != PENDING_NONE) return;
        if (!draftResettable()) {
            say("Draft already clean");
            return;
        }
        if (!armed("RESET_DRAFT")) {
            armedAction = "RESET_DRAFT";
            armedUntil = System.currentTimeMillis() + 4000;
            say("Reset draft? Click again");
            return;
        }
        armedAction = "";
        draftName = "";
        dust = SuitDesign.STARTER_DUST;
        setNameBox("");
        markDraftDirty();
        say("Draft reset");
    }

    private void clickBuild() {
        if (pendingKind != PENDING_NONE) return;
        owned = ownedCounts();
        if (!canBuild()) {
            say("Missing: " + missingShort());
            return;
        }
        String name = SuitWorkshop.sanitizeName(
                nameBox == null ? "" : nameBox.getValue(),
                design.displayName + " Suit");
        pendingKind = PENDING_BUILD;
        pendingVersion = WorkshopClientState.version;
        pendingSince = System.currentTimeMillis();
        pendingSuitCount = WorkshopClientState.suits().size();
        builtSuitName = name;
        ModNetwork.CHANNEL.sendToServer(
                new WorkshopActionPacket(
                        ACT_BUILD, "", design.id, name, "",
                        emptyStrings(11), emptyStrings(5),
                        dust, -1));
        say("Building " + name + "...");
    }

    /** Rename via EDIT, echoing the suit's existing data
     *  unchanged so only the name moves. */
    private void clickRename() {
        if (pendingKind != PENDING_NONE) return;
        WorkshopClientState.SuitEntry s = selectedSuit();
        if (s == null || nameBox == null) return;
        SuitDesign d = previewDesign();
        String name = SuitWorkshop.sanitizeName(
                nameBox.getValue(), d.displayName);
        if (nameBox.getValue().trim().isEmpty()) {
            say("Type a name first");
            return;
        }
        if (name.equals(s.name)) {
            say("Name unchanged");
            return;
        }
        pendingKind = PENDING_RENAME;
        pendingVersion = WorkshopClientState.version;
        pendingSince = System.currentTimeMillis();
        pendingRenameId = s.id;
        pendingRenameName = name;
        ModNetwork.CHANNEL.sendToServer(
                new WorkshopActionPacket(
                        ACT_EDIT, s.id, s.designId, name,
                        s.trim, s.features.clone(),
                        s.slots.clone(),
                        Mth.clamp(s.dustCount(), 1,
                                SuitDesign.MAX_DUST),
                        -1));
        say("Renaming...");
    }

    private void clickRightAction(int i) {
        WorkshopClientState.SuitEntry s = selectedSuit();
        if (s == null) {
            say("Pick a suit first");
            return;
        }
        boolean locked = s.id.equals(
                WorkshopClientState.lockedSuitId);
        switch (i) {
            case 0 -> {
                send(locked ? ACT_UNLOCK : ACT_LOCK, s, 0);
                say(locked ? "Suit unlocked"
                        : "Locked in · [" + ClientSetup.keyName(
                                ClientSetup.TOGGLE_MODE)
                                + "] Battle");
            }
            case 1 -> {
                int needed = s.repairIngotsNeeded();
                int iron = ownedCounts().getOrDefault(
                        Items.IRON_INGOT, 0);
                if (s.hp <= 0f) {
                    say("Destroyed · no repair");
                } else if (needed <= 0) {
                    say("Already 100%");
                } else if (!creative() && iron <= 0) {
                    say("Need " + needed + " iron · 1 = 15%");
                } else if (System.currentTimeMillis()
                        < repairCooldownUntilMs) {
                    say("Repair wait · 2s");
                } else {
                    repairCooldownUntilMs =
                            System.currentTimeMillis() + 2000;
                    send(ACT_REPAIR, s, needed);
                    say(creative() ? "Repairing · free"
                            : "Repairing · "
                                    + Math.min(iron, needed)
                                    + " iron");
                }
            }
            case 2 -> {
                if (locked) {
                    say("Unlock suit first");
                } else if (!armed("TAKE_ITEM")) {
                    armedAction = "TAKE_ITEM";
                    armedUntil =
                            System.currentTimeMillis() + 4000;
                    say("Take as item? Click again");
                } else {
                    armedAction = "";
                    send(ACT_TAKE_ITEM, s, 0);
                    selectedSuitId = "";
                    setNameBox(draftName);
                    say("Right-click item to wear");
                }
            }
            case 3 -> {
                if (locked) {
                    say("Unlock suit first");
                } else if (!armed("DISMANTLE")) {
                    armedAction = "DISMANTLE";
                    armedUntil =
                            System.currentTimeMillis() + 4000;
                    say("Dismantle? Click again");
                } else {
                    armedAction = "";
                    send(ACT_DISMANTLE, s, 0);
                    selectedSuitId = "";
                    setNameBox(draftName);
                    say("Dismantling · items back");
                }
            }
            default -> { }
        }
    }

    /** Suit-targeted action, suit data echoed (server
     *  re-validates everything). */
    private void send(int action,
                      WorkshopClientState.SuitEntry s,
                      int dustAmount) {
        ModNetwork.CHANNEL.sendToServer(
                new WorkshopActionPacket(
                        action, s.id, s.designId, s.name,
                        s.trim, s.features.clone(),
                        s.slots.clone(), dustAmount, -1));
    }

    // ---------- small draw helpers ----------

    private boolean hover(int[] r, int mx, int my) {
        return mx >= r[0] && mx < r[0] + r[2]
                && my >= r[1] && my < r[1] + r[3];
    }

    private void panel(GuiGraphics g, int x, int y, int w,
                       int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        border(g, x, y, w, h, BORDER);
    }

    private void divider(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, BORDER);
    }

    /** Item icon at an explicit GUI size (vanilla
     *  renderItem is fixed 16px). */
    private void renderItemSized(GuiGraphics g,
                                 ItemStack stack,
                                 float x, float y, int size) {
        if (stack == null || stack.isEmpty() || size <= 0) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size / 16f, size / 16f, 1f);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    /** Status pill, right-aligned at rightX. */
    private void pillRight(GuiGraphics g, int rightX, int y,
                           String text, int color) {
        int w = font.width(text) + 10;
        int x = rightX - w;
        g.fill(x, y, x + w, y + 13, 0xFF22222E);
        border(g, x, y, w, 13, color);
        g.drawCenteredString(font, text, x + w / 2, y + 3,
                color);
    }

    private int scaledWidth(String text, float scale) {
        return Math.round(font.width(text) * scale);
    }

    private void drawScaled(GuiGraphics g, String text,
                            int x, int y, float scale,
                            int color) {
        drawScaled(g, text, x, y, scale, color, true);
    }

    private void drawScaled(GuiGraphics g, String text,
                            int x, int y, float scale,
                            int color, boolean shadow) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, color, shadow);
        g.pose().popPose();
    }

    private void drawCentredScaled(GuiGraphics g, String text,
                                   int cx, int y, float scale,
                                   int color) {
        drawScaled(g, text,
                cx - scaledWidth(text, scale) / 2, y, scale,
                color);
    }

    /** Scale-to-fit: shrink a little instead of clipping.
     *  Only text still too wide at the 0.62 floor is
     *  ellipsised; callers keep labels few-word. */
    private float fitScale(String text, int maxW) {
        int w = font.width(text);
        if (w <= maxW || w <= 0) return 1f;
        return Math.max(0.62f, maxW / (float) w);
    }

    private void drawFit(GuiGraphics g, String text, int x,
                         int y, int maxW, int color) {
        float scale = fitScale(text, maxW);
        String shown = scale >= 1f ? text
                : clip(text, (int) (maxW / scale));
        drawScaled(g, shown, x, y, scale, color);
    }

    /** Exact scale-to-fit: never clip (card creator). */
    private void drawFitExact(GuiGraphics g, String text,
                              int x, int y, int maxW,
                              int color) {
        int w = font.width(text);
        float scale = w <= maxW || w <= 0 ? 1f
                : maxW / (float) w;
        drawScaled(g, text, x, y, scale, color);
    }

    private void drawFitRight(GuiGraphics g, String text,
                              int rightX, int y, int maxW,
                              int color) {
        float scale = fitScale(text, maxW);
        String shown = scale >= 1f ? text
                : clip(text, (int) (maxW / scale));
        drawScaled(g, shown,
                rightX - scaledWidth(shown, scale), y,
                scale, color);
    }

    private void drawFitCentred(GuiGraphics g, String text,
                                int cx, int y, int maxW,
                                int color) {
        float scale = fitScale(text, maxW);
        String shown = scale >= 1f ? text
                : clip(text, (int) (maxW / scale));
        drawCentredScaled(g, shown, cx, y, scale, color);
    }

    private void button(GuiGraphics g, int[] r, String label,
                        boolean enabled, boolean hov,
                        int accent) {
        buttonStyle(g, r, label, enabled, hov, accent, 0);
    }

    /** The one big action (Build / Lock in): gold fill. */
    private void buttonPrimary(GuiGraphics g, int[] r,
                               String label, boolean enabled,
                               boolean hov) {
        buttonStyle(g, r, label, enabled, hov, GOLD, 1);
    }

    /** Destructive: red outline, fills when armed. */
    private void buttonDanger(GuiGraphics g, int[] r,
                              String label, boolean enabled,
                              boolean hov, boolean armedNow) {
        buttonStyle(g, r, label, enabled, hov, RED,
                armedNow ? 3 : 2);
    }

    private void buttonStyle(GuiGraphics g, int[] r,
                             String label, boolean enabled,
                             boolean hov, int accent, int style) {
        int bg;
        int fg;
        if (!enabled) {
            bg = 0xFF14141C;
            fg = FAINT;
        } else if (style == 1) {
            bg = hov ? 0xFFFFD873 : GOLD;
            fg = 0xFF1A1405;
        } else if (style == 3) {
            bg = 0xFF5A161C;
            fg = 0xFFFFAAAA;
        } else {
            bg = hov ? ROW_HOVER : ROW;
            fg = style == 2 ? 0xFFFF8888 : TEXT;
        }
        g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], bg);
        border(g, r[0], r[1], r[2], r[3],
                enabled ? accent : 0xFF2A2A38);
        float scale = 1f;
        int maxW = r[2] - 6;
        if (font.width(label) > maxW) {
            scale = Math.max(0.60f,
                    maxW / (float) font.width(label));
        }
        String text = clip(label, (int) (maxW / scale));
        int textH = Math.round(8 * scale);
        drawScaled(g, text,
                r[0] + (r[2] - scaledWidth(text, scale)) / 2,
                r[1] + (r[3] - textH) / 2, scale, fg,
                style != 1);
    }

    private void border(GuiGraphics g, int x, int y, int w,
                        int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    /** 1px line via stepped fills. */
    private void line(GuiGraphics g, int x0, int y0, int x1,
                      int y1, int color) {
        int steps = Math.max(Math.abs(x1 - x0),
                Math.abs(y1 - y0));
        if (steps == 0) {
            g.fill(x0, y0, x0 + 1, y0 + 1, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int x = x0 + (x1 - x0) * i / steps;
            int y = y0 + (y1 - y0) * i / steps;
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private void scrollbar(GuiGraphics g, int x, int y, int h,
                           int contentH, int scroll) {
        if (contentH <= h || h <= 0) return;
        g.fill(x, y, x + 3, y + h, 0xFF26263A);
        int thumbH = Math.max(12, h * h / contentH);
        int thumbY = y + (h - thumbH) * scroll
                / Math.max(1, contentH - h);
        g.fill(x, thumbY, x + 3, thumbY + thumbH, CYAN);
    }

    private String clip(String s, int maxW) {
        if (maxW <= 4) return "";
        if (font.width(s) <= maxW) return s;
        while (s.length() > 1
                && font.width(s + "…") > maxW) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }
}
