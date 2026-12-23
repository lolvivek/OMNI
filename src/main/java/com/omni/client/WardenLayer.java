package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.WardenModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renders a player in Warden form as the vanilla Warden model
 * (referenced by id, not copied). The human model is hidden in
 * RenderPlayerEvent.Pre (ClientSetup). Scaled 0.78x so height is
 * ~2.3 blocks (hitbox stays player-sized - documented limit).
 * CLIENT ONLY.
 */
public class WardenLayer extends RenderLayer<AbstractClientPlayer,
        PlayerModel<AbstractClientPlayer>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("textures/entity/warden/warden.png");
    private WardenModel<net.minecraft.world.entity.monster.warden.Warden> model;

    public WardenLayer(RenderLayerParent<AbstractClientPlayer,
            PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /** Manual walk/head/tendril animation (setupAnim needs a real Warden). */
    private void animate(AbstractClientPlayer player, float limbSwing,
                         float limbSwingAmount, float ageInTicks,
                         float netHeadYaw, float headPitch) {
        float swing = (float) Math.cos(limbSwing * 0.6662f) * 1.1f * limbSwingAmount;
        part("right_leg", p -> p.xRot = swing);
        part("left_leg", p -> p.xRot = -swing);
        part("right_arm", p -> p.xRot = -swing * 0.8f);
        part("left_arm", p -> p.xRot = swing * 0.8f);
        part("head", p -> {
            p.yRot = netHeadYaw * 0.017453292f;
            p.xRot = headPitch * 0.017453292f;
        });
        float tendril = (float) Math.sin(ageInTicks * 0.15f) * 0.25f;
        part("right_tendril", p -> p.zRot = tendril);
        part("left_tendril", p -> p.zRot = -tendril);
        float breathe = (float) Math.sin(ageInTicks * 0.08f) * 0.04f;
        part("right_ribcage", p -> p.zRot = breathe);
        part("left_ribcage", p -> p.zRot = -breathe);
    }

    private void part(String name,
                      java.util.function.Consumer<net.minecraft.client.model.geom.ModelPart> fn) {
        model.getAnyDescendantWithName(name).ifPresent(fn);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!WardenClient.inForm(player.getId())) return;
        if (model == null) {
            model = new WardenModel<>(Minecraft.getInstance().getEntityModels()
                    .bakeLayer(ModelLayers.WARDEN));
        }
        animate(player, limbSwing, limbSwingAmount, ageInTicks,
                netHeadYaw, headPitch);
        // Punch (v2.3.0): the WARDEN arm pulls back and slams
        // forward with the same eased pose as the human punch.
        if (CastAnimations.activeType(player, partialTick)
                == com.omni.power.CastType.PUNCH) {
            var pose = CastAnimations.poseFor(player, partialTick);
            if (pose != null && pose.blend() > 0.01f) {
                part("right_arm", p -> {
                    p.xRot = p.xRot + (pose.rightX() * 0.92f - p.xRot)
                            * pose.blend();
                    p.zRot = pose.rightZ() * pose.blend();
                });
                part("left_arm", p -> {
                    p.xRot = p.xRot + (pose.leftX() - p.xRot) * pose.blend();
                });
            }
        }
        VertexConsumer consumer = buffer.getBuffer(
                RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0f);
        poseStack.pushPose();
        // Layer space is already flipped/scaled by the player renderer;
        // warden model parts are authored in the same space.
        poseStack.scale(0.78f, 0.78f, 0.78f);
        model.root().render(poseStack, consumer, packedLight, overlay);
        poseStack.popPose();
    }
}
