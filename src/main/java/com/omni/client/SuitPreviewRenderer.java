package com.omni.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.omni.OmniMod;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitPoseMath;
import com.omni.power.armor.SuitRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Workshop suit preview (dev9 fix): draws the ACTUAL geo
 * suit design in the GUI - centre hero preview and the
 * blueprint / built-suit card thumbnails - with NO local
 * player, NO skin and NO vanilla armor anywhere in the
 * path. The old centre preview rendered the local player
 * entity through InventoryScreen and relied on a
 * SuitClientState override + RenderPlayerEvent hiding to
 * turn that doll into a suit; the gallery/card thumbnails
 * were vanilla chestplate item icons. Both read as
 * "Minecraft armor", not as the suit being built.
 *
 * How it works: the same SuitArmorRenderer + SuitGeoModel
 * the world uses (SuitLayer / SuitStandLayer), fed with
 *   - a cached dummy ArmorStand that is never added to the
 *     level (GeckoLib's prepForRender needs an Entity for
 *     bookkeeping; its reserved negative id also gives the
 *     preview its own animation instance, so preview idle
 *     can never fight the worn suit's controllers),
 *   - a cached baked PlayerModel whose cubes are NEVER
 *     drawn - only its part pivots/rotations feed the geo
 *     bones, exactly as the worn suit follows the player
 *     model in the world. Rotations are set absolute every
 *     call: straight idle (arms straight down at the
 *     sides, SuitPoseMath stance constants, symmetric, no
 *     vanilla sway/breathing list),
 *   - SuitRenderContext = assembled, faceplate closed and
 *     never touched (modelled closed pose, no close
 *     animation), not moving/flying/folding, glow on.
 * Base pass + emissive glowmask pass, same as SuitLayer.
 *
 * Transform: the vanilla inventory-entity chain replicated
 * by hand (translate to feet point, scale(s,s,-s), ZP180,
 * drag tilt/yaw, then LivingEntityRenderer's
 * scale(-1,-1,1) + translate(0,-1.501,0)), so the suit
 * lands feet-on-the-floor-line facing the viewer at
 * yaw 0, drag-rotatable in the centre. Flushes the GUI
 * buffer before returning (like InventoryScreen) so
 * later GUI draws (slot boxes, title pill, card text)
 * always paint over the suit, never under it.
 *
 * Cost: one base + one glow geo draw (~180 cubes each)
 * per call. Callers cull thumbnails to the visible list
 * viewport, so a frame pays for the centre suit plus the
 * handful of rows/cards actually on screen - never all
 * 18 blueprints. Workshop-open only; zero world cost.
 * CLIENT ONLY, render thread only (shared statics).
 */
public final class SuitPreviewRenderer {
    private SuitPreviewRenderer() {}

    private static final SuitArmorRenderer RENDERER =
            new SuitArmorRenderer();
    /** Reserved id: real entity ids are a positive counter,
     *  so this can never collide with a worn suit's
     *  GeckoLib animation instance or a SuitClientState
     *  view key. */
    private static final int DUMMY_ID = -0x41524348;
    private static ArmorStand dummy;
    private static PlayerModel<AbstractClientPlayer> baseModel;
    private static ItemStack coreStack;

    /**
     * Draw one suit standing with its soles at (cx, feetY),
     * {@code scale} GUI pixels per block, rotated by the
     * centre preview's drag yaw/pitch (0/0 = front, level;
     * thumbnails always pass 0/0). No-op without a level
     * (Workshop only opens in-world; never a fallback icon).
     */
    public static void render(GuiGraphics g, SuitDesign design,
                              int cx, int feetY, float scale,
                              float yawDeg, float pitchDeg) {
        Minecraft mc = Minecraft.getInstance();
        if (design == null || mc.level == null || scale <= 0f) {
            return;
        }
        if (dummy == null || dummy.level() != mc.level) {
            dummy = new ArmorStand(EntityType.ARMOR_STAND,
                    mc.level);
            dummy.setId(DUMMY_ID);
        }
        if (baseModel == null) {
            baseModel = new PlayerModel<>(mc.getEntityModels()
                    .bakeLayer(ModelLayers.PLAYER), false);
            baseModel.setAllVisible(false);
        }
        if (coreStack == null) {
            coreStack = new ItemStack(OmniMod.SUIT_CORE.get());
        }
        straightIdle(baseModel);

        SuitRenderContext.design = design;
        SuitRenderContext.faceplateOpen = false;
        SuitRenderContext.faceplateTouched = false;
        SuitRenderContext.assemblyAgeTicks = Long.MAX_VALUE;
        SuitRenderContext.folding = false;
        SuitRenderContext.moving = false;
        SuitRenderContext.sprinting = false;
        SuitRenderContext.flying = false;
        SuitRenderContext.glowVisible = true;
        SuitRenderContext.glowPass = false;

        PoseStack pose = g.pose();
        pose.pushPose();
        Lighting.setupForEntityInInventory();
        try {
            pose.translate(cx, feetY, 50.0);
            pose.mulPoseMatrix(new Matrix4f()
                    .scaling(scale, scale, -scale));
            pose.mulPose(Axis.ZP.rotationDegrees(180f));
            pose.mulPose(Axis.XP.rotationDegrees(
                    -pitchDeg * 0.6f));
            pose.mulPose(Axis.YP.rotationDegrees(-yawDeg));
            // LivingEntityRenderer's model flip + feet offset,
            // replicated so geo bones sit exactly where
            // SuitLayer draws them on a player.
            pose.scale(-1f, -1f, 1f);
            pose.translate(0f, -1.501f, 0f);
            // Sole lift, same compensation as SuitLayer /
            // SuitStandLayer: scaled designs plant their
            // soles on the floor line instead of sinking.
            pose.translate(0f, -SuitPoseMath
                    .renderLiftY(design.scaleHeight), 0f);
            RENDERER.withScale(design.scaleWidth,
                    design.scaleHeight);
            RENDERER.prepForRender(dummy, coreStack,
                    EquipmentSlot.CHEST, baseModel);
            RENDERER.renderToBuffer(pose,
                    g.bufferSource().getBuffer(
                            RenderType.entityCutoutNoCull(
                                    SuitLayer.textureOf(design))),
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    1f, 1f, 1f, 1f);
            // Emissive pass: glowmask through the same
            // renderer (visor/core/trim at full brightness),
            // 1.2% shell proud of the base - SuitLayer's
            // proven path, unchanged.
            SuitRenderContext.glowPass = true;
            pose.pushPose();
            pose.scale(1.012f, 1.012f, 1.012f);
            RENDERER.renderToBuffer(pose,
                    g.bufferSource().getBuffer(
                            RenderType.entityCutoutNoCull(
                                    SuitLayer.textureOf(design))),
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    1f, 1f, 1f, 1f);
            pose.popPose();
            SuitRenderContext.glowPass = false;
            // Draw now, under entity-inventory lighting and
            // inside any active scissor (list viewports), so
            // GUI queued after this call paints over the suit.
            g.flush();
        } finally {
            Lighting.setupFor3DItems();
            pose.popPose();
            SuitRenderContext.clear();
        }
    }

    /**
     * Absolute straight idle on the pivot model: arms
     * straight down at the sides (owner target, never
     * diagonal), legs planted apart, chest out, chin
     * level - the SuitPoseMath stance constants, symmetric
     * (no contrapposto list/stagger in a preview) and set
     * fresh every call so no previous pose can leak in.
     * Sign convention: right arm/leg zRot positive = out,
     * left negative (dev6 gate proof).
     */
    private static void straightIdle(
            PlayerModel<AbstractClientPlayer> model) {
        pose(model.head, SuitPoseMath.STANCE_HEAD_X, 0f, 0f);
        pose(model.body, SuitPoseMath.STANCE_CHEST_X, 0f, 0f);
        pose(model.rightArm, SuitPoseMath.STANCE_ARM_READY_X,
                0f, SuitPoseMath.STANCE_ARM_OUT_Z);
        pose(model.leftArm, SuitPoseMath.STANCE_ARM_READY_X,
                0f, -SuitPoseMath.STANCE_ARM_OUT_Z);
        pose(model.rightLeg, 0f, 0f,
                SuitPoseMath.STANCE_LEG_OUT_Z);
        pose(model.leftLeg, 0f, 0f,
                -SuitPoseMath.STANCE_LEG_OUT_Z);
    }

    private static void pose(ModelPart part, float x, float y,
                             float z) {
        part.xRot = x;
        part.yRot = y;
        part.zRot = z;
    }

    /**
     * Preview scale (GUI px per block) fitting a suit of
     * {@code design} into a box {@code boxW} x {@code boxH}
     * GUI pixels: height from the rendered helmet top plus
     * a crest/wing margin (accessories reach ~8% above the
     * helmet on the tallest designs), width from the
     * build's silhouette so heavy suits never spill into
     * the text/slot rails. Shared by centre + thumbnails
     * so every preview frames its suit the same way.
     */
    public static float fitScale(SuitDesign design, int boxW,
                                 int boxH) {
        float heightBlocks = design.renderedHeight() * 1.10f;
        // Design-driven width (dev14 anchors table):
        // adult-template designs frame at their wider
        // shoulder span, legacy designs by build class.
        float widthBlocks = com.omni.power.armor.SuitPoseMath
                .anchorsForDesign(design).previewWidth();
        return Math.min(boxH / heightBlocks,
                boxW / widthBlocks);
    }
}
