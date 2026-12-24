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
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * Full-body casting animation layer (v3.2.0 studio overhaul).
 * CLIENT ONLY. Inserted FIRST in the player renderer: vanilla
 * model was hidden in RenderPlayerEvent.Pre, this layer poses
 * EVERY part (torso lean/twist, head counter-rotation, arms,
 * staggered legs, crouch drop) from the move's keyframed clip
 * and redraws the whole model, writing rotations back so
 * armor + held-item layers after it follow the pose.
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
        if (WardenClient.inForm(player.getId())) return;
        CastPose.Pose pose = CastAnimations.poseFor(player, partialTick);
        if (pose == null || pose.blend() <= 0.01f) return;

        PlayerModel<AbstractClientPlayer> model = getParentModel();
        VertexConsumer consumer = buffer.getBuffer(
                RenderType.entityCutoutNoCull(
                        player.getSkinTextureLocation()));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0f);
        float b = pose.blend();

        blendPart(model.body, pose.bodyX(), pose.bodyY(), 0f, b);
        model.jacket.copyFrom(model.body);
        blendPart(model.head, model.head.xRot + pose.headX(),
                model.head.yRot + pose.headY(), 0f, b);
        model.hat.copyFrom(model.head);
        blendPart(model.rightArm, pose.rightX(), 0f, pose.rightZ(), b);
        clampArm(model.rightArm, true);
        model.rightSleeve.copyFrom(model.rightArm);
        if (pose.leftArmUsed()) {
            blendPart(model.leftArm, pose.leftX(), 0f, pose.leftZ(), b);
        }
        clampArm(model.leftArm, false);
        model.leftSleeve.copyFrom(model.leftArm);
        float legBlend = b * (limbSwingAmount < 0.35f ? 1f : 0.35f);
        blendPart(model.rightLeg, pose.rightLegX(), 0f,
                pose.rightLegZ(), legBlend);
        blendPart(model.leftLeg, pose.leftLegX(), 0f,
                pose.leftLegZ(), legBlend);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);

        poseStack.pushPose();
        poseStack.translate(0f, -pose.crouch() * b, 0f);
        show(model.head, true);
        show(model.hat, player.isModelPartShown(PlayerModelPart.HAT));
        show(model.body, true);
        show(model.jacket, player.isModelPartShown(PlayerModelPart.JACKET));
        show(model.rightArm, true);
        show(model.rightSleeve, player.isModelPartShown(
                PlayerModelPart.RIGHT_SLEEVE));
        show(model.leftArm, true);
        show(model.leftSleeve, player.isModelPartShown(
                PlayerModelPart.LEFT_SLEEVE));
        show(model.rightLeg, true);
        show(model.rightPants, player.isModelPartShown(
                PlayerModelPart.RIGHT_PANTS_LEG));
        show(model.leftLeg, true);
        show(model.leftPants, player.isModelPartShown(
                PlayerModelPart.LEFT_PANTS_LEG));
        model.head.render(poseStack, consumer, packedLight, overlay);
        model.hat.render(poseStack, consumer, packedLight, overlay);
        model.body.render(poseStack, consumer, packedLight, overlay);
        model.jacket.render(poseStack, consumer, packedLight, overlay);
        model.rightArm.render(poseStack, consumer, packedLight, overlay);
        model.rightSleeve.render(poseStack, consumer, packedLight, overlay);
        model.leftArm.render(poseStack, consumer, packedLight, overlay);
        model.leftSleeve.render(poseStack, consumer, packedLight, overlay);
        model.rightLeg.render(poseStack, consumer, packedLight, overlay);
        model.rightPants.render(poseStack, consumer, packedLight, overlay);
        model.leftLeg.render(poseStack, consumer, packedLight, overlay);
        model.leftPants.render(poseStack, consumer, packedLight, overlay);
        poseStack.popPose();
    }

    private static void show(ModelPart part, boolean visible) {
        part.visible = visible;
    }

    private static void blendPart(ModelPart part, float targetX,
                                  float targetY, float targetZ,
                                  float blend) {
        // Wrap-safe shortest-path blend: never swing the long
        // way around through backwards-hand territory.
        part.xRot += wrapDelta(targetX - part.xRot) * blend;
        part.yRot += wrapDelta(targetY - part.yRot) * blend;
        part.zRot += wrapDelta(targetZ - part.zRot) * blend;
    }

    private static float wrapDelta(float d) {
        while (d > Math.PI) d -= (float) (Math.PI * 2);
        while (d < -Math.PI) d += (float) (Math.PI * 2);
        return d;
    }

    /**
     * HARD human joint clamp safety net (v3.5.0): whatever
     * the clip or vanilla pose did, arms can never render
     * backwards. Shoulder pitch -175..+31deg, yaw +-34deg,
     * roll outward <=60deg, inward cross <=23deg. (Minecraft
     * arms have no elbow joint; shoulder clamp is the elbow
     * equivalent - the whole arm is one rigid segment.)
     */
    private static void clampArm(ModelPart arm, boolean right) {
        arm.xRot = Math.max(-3.05f, Math.min(0.55f, arm.xRot));
        arm.yRot = Math.max(-0.6f, Math.min(0.6f, arm.yRot));
        arm.zRot = right
                ? Math.max(-1.05f, Math.min(0.40f, arm.zRot))
                : Math.max(-0.40f, Math.min(1.05f, arm.zRot));
    }
}
