package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omni.OmniMod;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmorStandArmorModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

/**
 * Armor-stand suit display (dev8): a suit_item placed in an
 * armor stand's chest slot draws the full geo suit standing
 * on the stand - straight idle pose (dev7 arms straight down
 * at the sides, whatever pose the stand itself is in),
 * faceplate closed, glow pass on, NO boot flames (flames are
 * SuitFlames, player-only). The design comes from the item's
 * builtSuit NBT designId; missing/invalid NBT or an unknown
 * design draws nothing and never crashes (a renamed/removed
 * design must not take down everyone looking at the stand).
 *
 * The suit item itself is not inventory armor, so vanilla's
 * armor layer draws nothing for it and there is no
 * duplication. If the item ever becomes an ArmorItem,
 * ClientSetup swaps the chest stack out for the stand render
 * (like suited-player armor hiding) and stashes the design
 * here so this layer can still draw it.
 *
 * Small stands scale with the vanilla PoseStack; marker
 * stands never reach layers (vanilla skips the render).
 * An invisible stand still shows its suit - that is the
 * display use case. CLIENT ONLY.
 */
public class SuitStandLayer extends RenderLayer<ArmorStand,
        ArmorStandArmorModel> {

    private final SuitArmorRenderer renderer = new SuitArmorRenderer();
    private ItemStack coreStack;

    // Chest-swap stash (ClientSetup standSuitRenderPre/Post):
    // only used while the chest stack is swapped out to stop
    // vanilla armor rendering duplicating the suit.
    private static int stashedStandId = -1;
    private static SuitDesign stashedDesign;

    static void stash(int standId, SuitDesign design) {
        stashedStandId = standId;
        stashedDesign = design;
    }

    static void clearStash(int standId) {
        if (stashedStandId == standId) {
            stashedStandId = -1;
            stashedDesign = null;
        }
    }

    /**
     * Design displayed by a chest stack, or null when the
     * stack is not a readable suit item. Reads ONLY the
     * builtSuit.designId contract field, so it works for the
     * display copy and a real suit item alike, and degrades
     * to "no suit" on any malformed tag.
     */
    static SuitDesign designOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CompoundTag tag = stack.getTag();
        if (tag == null
                || !tag.contains("builtSuit", Tag.TAG_COMPOUND)) {
            return null;
        }
        String designId = tag.getCompound("builtSuit")
                .getString("designId");
        return designId.isEmpty() ? null
                : SuitDesign.byId(designId);
    }

    public SuitStandLayer(RenderLayerParent<ArmorStand,
                          ArmorStandArmorModel> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight, ArmorStand stand,
                       float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        SuitDesign design = stand.getId() == stashedStandId
                ? stashedDesign
                : designOf(stand.getItemBySlot(EquipmentSlot.CHEST));
        if (design == null) return;
        if (coreStack == null) {
            coreStack = new ItemStack(OmniMod.SUIT_CORE.get());
        }
        // Assembled idle, faceplate closed and never touched
        // (no close animation on first sight), not moving /
        // flying / folding: the stand display contract.
        SuitRenderContext.design = design;
        SuitRenderContext.faceplateOpen = false;
        SuitRenderContext.faceplateTouched = false;
        SuitRenderContext.assemblyAgeTicks = Long.MAX_VALUE;
        SuitRenderContext.folding = false;
        SuitRenderContext.moving = false;
        SuitRenderContext.sprinting = false;
        SuitRenderContext.flying = false;
        Minecraft mc = Minecraft.getInstance();
        double camDistSqr = mc.gameRenderer.getMainCamera()
                .getPosition().distanceToSqr(stand.position());
        SuitRenderContext.glowVisible = camDistSqr < 48.0 * 48.0;

        // Straight idle pose: zero the parent model's part
        // rotations for this render only (stand poses angle
        // the arms/head; the displayed suit stands straight
        // like a suited player at idle), restore after so
        // the stand's own model + other layers are untouched.
        ArmorStandArmorModel model = getParentModel();
        ModelPart[] parts = {model.head, model.body,
                model.rightArm, model.leftArm,
                model.rightLeg, model.leftLeg};
        float[] saved = new float[parts.length * 3];
        for (int i = 0; i < parts.length; i++) {
            saved[i * 3] = parts[i].xRot;
            saved[i * 3 + 1] = parts[i].yRot;
            saved[i * 3 + 2] = parts[i].zRot;
            parts[i].xRot = 0f;
            parts[i].yRot = 0f;
            parts[i].zRot = 0f;
        }
        poseStack.pushPose();
        try {
            // Same sole-lift compensation as SuitLayer so
            // scaled designs plant their soles on the stand
            // base instead of sinking through it.
            poseStack.translate(0f,
                    -com.omni.power.armor.SuitPoseMath
                            .renderLiftY(design.scaleHeight),
                    0f);
            renderer.withScale(design.scaleWidth, design.scaleHeight);
            renderer.prepForRender(stand, coreStack,
                    EquipmentSlot.CHEST, model);
            renderer.renderToBuffer(poseStack,
                    buffer.getBuffer(RenderType.entityCutoutNoCull(
                            SuitLayer.textureOf(design))),
                    packedLight,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    1f, 1f, 1f, 1f);
            if (SuitRenderContext.glowVisible) {
                SuitRenderContext.glowPass = true;
                poseStack.pushPose();
                poseStack.scale(1.012f, 1.012f, 1.012f);
                renderer.renderToBuffer(poseStack,
                        buffer.getBuffer(RenderType.entityCutoutNoCull(
                                SuitLayer.textureOf(design))),
                        net.minecraft.client.renderer.LightTexture
                                .FULL_BRIGHT,
                        net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                        1f, 1f, 1f, 1f);
                poseStack.popPose();
                SuitRenderContext.glowPass = false;
            }
        } finally {
            poseStack.popPose();
            for (int i = 0; i < parts.length; i++) {
                parts[i].xRot = saved[i * 3];
                parts[i].yRot = saved[i * 3 + 1];
                parts[i].zRot = saved[i * 3 + 2];
            }
            SuitRenderContext.clear();
        }
    }
}
