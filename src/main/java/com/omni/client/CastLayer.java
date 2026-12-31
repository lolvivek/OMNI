package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.omni.power.CastPose;
import com.omni.power.armor.SuitAssemblyVisibility.Part;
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
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        // Suit flight/cast pose: applied HERE, after vanilla
        // setupAnim (RenderPlayerEvent.Pre is overwritten by
        // setupAnim - that was the invisible-cast-pose bug).
        // Skin is hidden while suited (ClientSetup), so the
        // posed model only drives suit/armor/held-item layers.
        boolean suited = SuitClientState.isWorn(player.getId());
        if (suited) {
            SuitPoseClient.applyPose(player, model, partialTick,
                    SuitClientState.isFlying(player.getId()));
        }
        CastPose.Pose pose = CastAnimations.poseFor(player, partialTick);
        boolean casting = pose != null && pose.blend() > 0.01f;
        // Storm Fly hover/bank pose (dev12): held flight
        // pose under any cast clip (cast blends over it,
        // then the hover resumes). Suited players never
        // storm-fly (server gate), suit pose owns them.
        StormFlyClient.Posed storm = suited ? null
                : StormFlyClient.poseFor(player, partialTick);
        // Wearable hero flight: redraw base body posed
        // under the suit underlayer (main pass hid it to
        // avoid unposed ghost limbs, dev39).
        // Dev40: posed redraw for the assembled wearable
        // suit in ALL movement (ground walk/run/sneak +
        // flight/cast), matching ClientSetup main-pass
        // hide. Torso stays underlayer-only below.
        boolean wearableFlight = suited
                && SuitClientState.wearableSuitActive(
                        player.getId())
                && !SuitClientState.isFolding(player.getId())
                && SuitClientState.assemblyAgeTicks(
                        player.getId())
                        >= com.omni.power.armor
                                .SuitRenderContext
                                .ASSEMBLY_TICKS;
        if (!casting && storm == null && !wearableFlight) return;

        VertexConsumer consumer = buffer.getBuffer(
                RenderType.entityCutoutNoCull(
                        player.getSkinTextureLocation()));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0f);
        float translateY = 0f;
        if (storm != null) {
            var sp = storm.pose();
            float sb = storm.blend();
            blendPart(model.body, sp.bodyX(), 0f, sp.bodyZ(), sb);
            blendPart(model.head, model.head.xRot + sp.headX(),
                    model.head.yRot, sp.headZ(), sb);
            blendPart(model.rightArm, sp.rightArmX(), 0f,
                    sp.rightArmZ(), sb);
            blendPart(model.leftArm, sp.leftArmX(), 0f,
                    sp.leftArmZ(), sb);
            blendPart(model.rightLeg, sp.rightLegX(), 0f,
                    sp.rightLegZ(), sb);
            blendPart(model.leftLeg, sp.leftLegX(), 0f,
                    sp.leftLegZ(), sb);
            translateY += sp.bob() * sb;
        }
        if (casting) {
            float b = pose.blend();
            blendPart(model.body, pose.bodyX(), pose.bodyY(),
                    model.body.zRot, b);
            blendPart(model.head, model.head.xRot + pose.headX(),
                    model.head.yRot + pose.headY(),
                    model.head.zRot, b);
            blendPart(model.rightArm, pose.rightX(), 0f,
                    pose.rightZ(), b);
            // Storm surge arms sweep past the grounded
            // clamp legitimately; relax like suit flight.
            clampArm(model.rightArm, true, suited,
                    storm != null, player.getId());
            if (pose.leftArmUsed()) {
                blendPart(model.leftArm, pose.leftX(), 0f,
                        pose.leftZ(), b);
            }
            clampArm(model.leftArm, false, suited,
                    storm != null, player.getId());
            float legBlend = b * (limbSwingAmount < 0.35f
                    ? 1f : 0.35f);
            blendPart(model.rightLeg, pose.rightLegX(), 0f,
                    pose.rightLegZ(), legBlend);
            blendPart(model.leftLeg, pose.leftLegX(), 0f,
                    pose.leftLegZ(), legBlend);
            translateY -= pose.crouch() * b;
        }
        model.jacket.copyFrom(model.body);
        model.hat.copyFrom(model.head);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);

        // Suited + assembled: never redraw skin over the
        // plates (proof defect: jacket/pants/arms through
        // suit gaps); only the head redraws, faceplate open.
        // Suited + assembling/folding (dev4 invisible fix):
        // redraw each part whose plate has not locked yet /
        // has already left, posed - the main pass hid
        // everything (CastAnimations.Pre + suitRenderPre), so
        // this is the only skin draw and there is no gap.
        // Unsuited: bodyPartVisible is all-true, as before.
        // The pose rotations above drive suit/armor/item
        // layers either way.
        int id = player.getId();
        boolean head = SuitClientState.bodyPartVisible(id, Part.HEAD);
        boolean body = SuitClientState.bodyPartVisible(id, Part.BODY);
        boolean rightArm = SuitClientState.bodyPartVisible(id, Part.RIGHT_ARM);
        boolean leftArm = SuitClientState.bodyPartVisible(id, Part.LEFT_ARM);
        boolean rightLeg = SuitClientState.bodyPartVisible(id, Part.RIGHT_LEG);
        boolean leftLeg = SuitClientState.bodyPartVisible(id, Part.LEFT_LEG);
        // Wearable hero: base body redraws posed under the
        // suit underlayer, skin overlays never (dev39 leak).
        boolean overlays = !SuitClientState
                .wearableSuitActive(id);
        poseStack.pushPose();
        poseStack.translate(0f, translateY, 0f);
        // SuitLayer redraws the flight head posed; avoid
        // drawing it twice here (z-fight).
        show(model.head, head && !(wearableFlight && !casting));
        show(model.hat, overlays && head
                && player.isModelPartShown(PlayerModelPart.HAT));
        // Torso pivot mismatch (vanilla neck vs geo hips)
        // exposes the shirt front when posed; the suit
        // underlayer is the torso then (dev39 flight proof).
        show(model.body, body && !wearableFlight);
        show(model.jacket, overlays && body
                && player.isModelPartShown(PlayerModelPart.JACKET));
        show(model.rightArm, rightArm);
        show(model.rightSleeve, overlays && rightArm
                && player.isModelPartShown(
                        PlayerModelPart.RIGHT_SLEEVE));
        show(model.leftArm, leftArm);
        show(model.leftSleeve, overlays && leftArm
                && player.isModelPartShown(
                        PlayerModelPart.LEFT_SLEEVE));
        show(model.rightLeg, rightLeg);
        show(model.rightPants, overlays && rightLeg
                && player.isModelPartShown(
                        PlayerModelPart.RIGHT_PANTS_LEG));
        show(model.leftLeg, leftLeg);
        show(model.leftPants, overlays && leftLeg
                && player.isModelPartShown(
                        PlayerModelPart.LEFT_PANTS_LEG));
        // ModelPart.render honours .visible, so overlays the
        // player disabled in skin settings stay off.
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
    private static void clampArm(ModelPart arm, boolean right,
                                 boolean suited, boolean storm,
                                 int entityId) {
        // Suited flight: arms swept along the pitched torso
        // legitimately exceed +0.55 in world space; relax by
        // the blended flight pitch only (SuitPoseMath), so
        // this layer never re-clamps the suit pose it just
        // applied. Grounded/unsuited keeps the hard limit.
        // Storm surge arms sweep back past the grounded
        // clamp legitimately (hover pose, not a cast).
        float allowance = suited
                ? SuitPoseClient.flightPitchAllowance(entityId)
                : storm ? 0.45f : 0f;
        arm.xRot = com.omni.power.armor.SuitPoseMath
                .clampArmX(arm.xRot, allowance);
        arm.yRot = Math.max(-0.6f, Math.min(0.6f, arm.yRot));
        arm.zRot = right
                ? Math.max(-0.40f, Math.min(1.05f, arm.zRot))
                : Math.max(-1.05f, Math.min(0.40f, arm.zRot));
    }
}
