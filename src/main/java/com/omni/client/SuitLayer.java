package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omni.OmniMod;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitFlyInMath;
import com.omni.power.armor.SuitRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the locked suit on a player in Battle mode. The suit
 * is NOT inventory armor: this layer reads the synced suit
 * state (SuitSyncPacket -> SuitClientState) and renders the
 * shared GeckoLib armor model over the vanilla player model,
 * whose pose it follows bone-by-bone (walk, sneak, cast
 * poses, swim). Vanilla armor items are hidden while suited
 * (ClientSetup render pre/post) so nothing z-fights or clips
 * through the plates; their stats still count server-side.
 * One renderer instance per skin renderer; render calls are
 * sequential on the render thread. CLIENT ONLY.
 */
public class SuitLayer extends RenderLayer<AbstractClientPlayer,
        PlayerModel<AbstractClientPlayer>> {

    private final SuitArmorRenderer renderer = new SuitArmorRenderer();
    private ItemStack coreStack;
    /** Cached suit textures: no ResourceLocation churn per
     *  frame per suited player (30 models, built once). */
    private static final java.util.Map<String, ResourceLocation>
            TEXTURES = new java.util.HashMap<>();

    /** Shared with SuitStandLayer (same texture cache). */
    static ResourceLocation textureOf(SuitDesign design) {
        return TEXTURES.computeIfAbsent(design.id, id ->
                new ResourceLocation(OmniMod.MODID,
                        "textures/entity/suit/" + id + ".png"));
    }

    public SuitLayer(RenderLayerParent<AbstractClientPlayer,
                     PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        // Warden form replaces the whole body; never both.
        if (WardenClient.inForm(player.getId())) return;
        // Invisibility must hide the suit too (other
        // players only - you still see your own suit).
        Minecraft mc = Minecraft.getInstance();
        if (player.isInvisible() && player != mc.player) return;

        SuitClientState.View view = SuitClientState.view(player.getId());
        SuitDesign design;
        boolean faceplateOpen;
        boolean faceplateTouched;
        boolean folding = false;
        long assemblyAge;
        if (view != null) {
            if (view.design == null) return;
            if (!view.worn) {
                // Folding away after leaving Battle: keep
                // drawing until the folding clip ends. Age
                // from SuitClientState - the same computation
                // the per-part body reveal uses (dev4).
                if (!SuitClientState.isFolding(player.getId())) {
                    return;
                }
                folding = true;
            }
            design = view.design;
            faceplateOpen = view.faceplateOpen;
            faceplateTouched = view.faceplateTouched;
            assemblyAge = SuitClientState.assemblyAgeTicks(
                    player.getId());
        } else {
            // No SuitSyncPacket view yet (incl. own suit in
            // the frame between SyncData and SuitSync at B):
            // draw NO suit and bodyPartVisible keeps the skin
            // shown - the old assembled fallback flashed the
            // full suit, then the assembly clip restarted
            // from tiny plates (dev4 proof defect).
            return;
        }

        if (coreStack == null) {
            coreStack = new ItemStack(OmniMod.SUIT_CORE.get());
        }
        SuitRenderContext.design = design;
        SuitRenderContext.faceplateOpen = faceplateOpen;
        SuitRenderContext.faceplateTouched = faceplateTouched;
        SuitRenderContext.assemblyAgeTicks = assemblyAge;
        SuitRenderContext.folding = folding;
        SuitRenderContext.moving = limbSwingAmount > 0.12f;
        SuitRenderContext.sprinting = SuitRenderContext.moving
                && player.isSprinting() && player.onGround();
        boolean flying = SuitClientState.isFlying(player.getId())
                || player.isFallFlying();
        SuitRenderContext.flying = flying;
        // Geo part clips (pods/palm/shield/visor/thrusters)
        // for the cast in progress on THIS player.
        long[] castGeo = SuitPoseClient.castGeoState(
                player.getId(), partialTick);
        SuitRenderContext.castCategoryOrdinal = (int) castGeo[0];
        SuitRenderContext.castSerial = castGeo[1];
        SuitRenderContext.castLoop = castGeo[2] != 0;
        // Glow cull: past 48 blocks (dev19, was 72) the emissive pass is a
        // few pixels - skip the whole second model draw.
        // Thunder flicker strobes it off in dark phases.
        // Dev21 light timing: the glowmask is one whole-
        // model pass (eyes+core+palms), so it stays DARK
        // through assembly - no lit eyes on a still-flying
        // helmet - and switches on when the faceplate shuts
        // (eyes light last; staged core/palm ignition pulses
        // are particles in SuitFlames). Folding kills it the
        // first tick (faceplate opens first, light out
        // first). Assembled suits glow as before.
        double camDistSqr = mc.gameRenderer.getMainCamera()
                .getPosition().distanceToSqr(player.position());
        SuitRenderContext.glowVisible = camDistSqr < 48.0 * 48.0
                && !SuitClientState.flickerDark(player.getId())
                && com.omni.power.armor.JetParticleMath.glowOn(
                        assemblyAge, folding);
        // Fly-in (dev8): while travelling from the armor
        // stand / storage origin, offset the WHOLE suit
        // (base + glow, same push) along origin -> player
        // with easing + slight arc; the assembly clip still
        // staggers the plates inside that travel, and the
        // body stays visible until arrival
        // (SuitClientState.bodyPartVisible). No fly-in data
        // (or arrival reached, or folding) = offset null =
        // existing in-place assembly, unchanged. Other
        // players see the same travel via SuitSyncPacket.
        double[] flyOffset = null;
        if (!folding && view.hasFlyIn
                && view.flyInStartTick >= 0
                && mc.level != null) {
            double age = (mc.level.getGameTime()
                    - view.flyInStartTick) + partialTick;
            if (age < SuitFlyInMath.FLY_IN_TICKS) {
                var target = player.getPosition(partialTick);
                double dx = target.x - view.flyInX;
                double dy = target.y - view.flyInY;
                double dz = target.z - view.flyInZ;
                double distSqr = dx * dx + dy * dy + dz * dz;
                double max = SuitFlyInMath.MAX_FLY_IN_DISTANCE;
                if (distSqr <= max * max) {
                    double[] suitPos = SuitFlyInMath.suitPosition(
                            view.flyInX, view.flyInY, view.flyInZ,
                            target.x, target.y, target.z, age);
                    float bodyYaw = net.minecraft.util.Mth.rotLerp(
                            partialTick, player.yBodyRotO,
                            player.yBodyRot);
                    flyOffset = SuitFlyInMath.worldToLayerLocal(
                            suitPos[0] - target.x,
                            suitPos[1] - target.y,
                            suitPos[2] - target.z, bodyYaw);
                }
                // else: stale/corrupt origin, suit assembles
                // on the body; body visibility still waits
                // for the travel window to end, never a gap.
            }
        }
        poseStack.pushPose();
        try {
            // Dev6: NO suit-only bob translate here. Hover
            // bob/sway, plank lift and the whole-body root
            // pitch/roll live in SuitPoseClient's shared
            // FlightPose and are applied once at
            // RenderPlayerEvent.Pre, so suit, skin, held
            // item and SuitFlames boot anchors all move
            // together. The old translate here moved the
            // suit up to 0.075 blocks away from its flames.
            // Jets: geometry streams in JetStreamRenderer
            // (dev21 QA loop2); SuitFlames = tiny sparks.
            // Dev7 sole lift: GeckoLib scale origin is the
            // neck, so scaleHeight > 1 would sink the boots
            // 1.5*(h-1) into the floor.
            // Lift the whole suit (base + glow + faceplate-
            // open head redraw below) back up by exactly
            // that, planting soles at the feet at any scale.
            // Layer PoseStack already has vanilla
            // scale(-1,-1,1): +Y here is world DOWN, hence
            // the negative translate. Popped in finally.
            // Flame anchors use the same compensation in
            // SuitPoseMath.bootSoleLocal - keep in lockstep.
            if (flyOffset != null) {
                poseStack.translate((float) flyOffset[0],
                        (float) flyOffset[1],
                        (float) flyOffset[2]);
            }
            poseStack.translate(0f,
                    -com.omni.power.armor.SuitPoseMath
                            .renderLiftY(design.scaleHeight),
                    0f);
            renderer.withScale(design.scaleWidth, design.scaleHeight);
            renderer.prepForRender(player, coreStack,
                    EquipmentSlot.CHEST, getParentModel());
            // GeoArmorRenderer replaces the consumer with its
            // own render type/texture; packedLight is honoured,
            // overlay (hurt flash) is not tinted on the suit.
            renderer.renderToBuffer(poseStack,
                    buffer.getBuffer(RenderType.entityCutoutNoCull(
                            textureOf(design))),
                    packedLight,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    1f, 1f, 1f, 1f);
            // Emissive pass: same proven path, glowmask texture
            // (SuitGeoModel + SuitArmorRenderer.getTextureLocation
            // switch on glowPass; GeoArmorRenderer.renderToBuffer
            // re-fetches texture/render type itself and honours
            // the packedLight argument - verified in GeckoLib
            // 4.8.6 bytecode), 1.2% shell so glow faces sit proud
            // of the coplanar base. Brightness comes from
            // SuitArmorRenderer.GlowType (eyes shader, no
            // lightmap/diffuse); FULL_BRIGHT is belt-and-braces.
            // The old literal 15728640 was FULL_SKY (block 0),
            // dark at night - the dim-grey visor/core bug.
            if (SuitRenderContext.glowVisible) {
                SuitRenderContext.glowPass = true;
                poseStack.pushPose();
                poseStack.scale(1.012f, 1.012f, 1.012f);
                renderer.renderToBuffer(poseStack,
                        buffer.getBuffer(RenderType.entityCutoutNoCull(
                                textureOf(design))),
                        net.minecraft.client.renderer.LightTexture
                                .FULL_BRIGHT,
                        net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                        1f, 1f, 1f, 1f);
                poseStack.popPose();
                SuitRenderContext.glowPass = false;
            }
            // Faceplate open in flight: the main pass head
            // was hidden (ClientSetup) because it draws with
            // vanilla look rotation under the root pitch -
            // face pointing at the ground inside a
            // counter-pitched helmet. Redraw head/hat here
            // with the CastLayer-posed rotations (head
            // counter-pitch/roll), same PoseStack, so face
            // and helmet stay locked. Cast pose active:
            // CastLayer already redraws it posed, skip.
            if ((faceplateOpen || design.wearableLayer())
                    && flyOffset == null
                    && SuitPoseClient.isTransformActive(
                            player.getId())
                    && !CastAnimations.isPosing(player, partialTick)
                    && SuitClientState.bodyPartVisible(
                            player.getId(),
                            com.omni.power.armor
                                    .SuitAssemblyVisibility
                                    .Part.HEAD)) {
                var model = getParentModel();
                var skin = buffer.getBuffer(
                        RenderType.entityCutoutNoCull(
                                player.getSkinTextureLocation()));
                int overlay = net.minecraft.client.renderer
                        .entity.LivingEntityRenderer
                        .getOverlayCoords(player, 0f);
                boolean headVis = model.head.visible;
                boolean hatVis = model.hat.visible;
                model.head.visible = true;
                // Real face in flight, but no hat overlay
                // leaking through the helmet (dev39).
                model.hat.visible = !design.wearableLayer()
                        && player.isModelPartShown(
                        net.minecraft.world.entity.player
                                .PlayerModelPart.HAT);
                model.head.render(poseStack, skin,
                        packedLight, overlay);
                model.hat.render(poseStack, skin,
                        packedLight, overlay);
                model.head.visible = headVis;
                model.hat.visible = hatVis;
            }
        } finally {
            poseStack.popPose();
            SuitRenderContext.clear();
        }
    }
}
