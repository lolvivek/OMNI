package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.omni.power.CastPose;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Draws the casting-pose arms (v1.6.0). CLIENT ONLY.
 *
 * Inserted as the FIRST render layer on the player renderer (see
 * ClientSetup): the main model has already been drawn with the
 * casting arms hidden (CastAnimations.onRenderPlayerPre), so this
 * layer draws just those arms + sleeves with the eased pose, and
 * writes the pose rotations back into the model so the armor and
 * held-item layers after it line up with the raised hands.
 */
public class CastLayer extends RenderLayer<AbstractClientPlayer,
        PlayerModel<AbstractClientPlayer>> {

    public CastLayer(RenderLayerParent<AbstractClientPlayer,
                     PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        // In Warden form the human model is hidden - never redraw
        // human arms; WardenLayer poses the warden arm instead.
        if (WardenClient.inForm(player.getId())) return;
        CastPose.Pose pose = CastAnimations.poseFor(player, partialTick);
        if (pose == null || pose.blend() <= 0.01f) return;

        PlayerModel<AbstractClientPlayer> model = getParentModel();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(
                player.getSkinTextureLocation()));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0f);

        // Right arm: blend vanilla rotation -> casting pose.
        poseArm(model.rightArm, pose.rightX(), pose.rightZ(), pose.blend());
        model.rightSleeve.copyFrom(model.rightArm);
        // Pre hid these from the main model pass; show them for ours.
        model.rightArm.visible = true;
        model.rightSleeve.visible = true;
        model.rightArm.render(poseStack, consumer, packedLight, overlay);
        if (player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE)) {
            model.rightSleeve.render(poseStack, consumer, packedLight, overlay);
        }

        if (pose.leftArmUsed()) {
            poseArm(model.leftArm, pose.leftX(), pose.leftZ(), pose.blend());
            model.leftSleeve.copyFrom(model.leftArm);
            model.leftArm.visible = true;
            model.leftSleeve.visible = true;
            model.leftArm.render(poseStack, consumer, packedLight, overlay);
            if (player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE)) {
                model.leftSleeve.render(poseStack, consumer, packedLight, overlay);
            }
        }
    }

    /** Lerp a model part from its current (vanilla) rotation to target. */
    private static void poseArm(ModelPart arm, float targetX, float targetZ,
                                float blend) {
        arm.xRot = arm.xRot + (targetX - arm.xRot) * blend;
        arm.zRot = arm.zRot + (targetZ - arm.zRot) * blend;
        arm.yRot = arm.yRot * (1f - blend);
    }
}
