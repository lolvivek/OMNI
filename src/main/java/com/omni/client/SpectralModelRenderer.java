package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.omni.entity.SpectralModelEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.core.object.Color;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renders the Spectral weapons (v3.4.0): pale lilac/white
 * TRANSLUCENT emissive cuboids with violet diamond sigils -
 * wavy oversized soul sword, long spear, ring chakrams,
 * crossbow + bolts, gauntlet discs, giant ult hammer.
 * Original cuboid models (owner reference: SacriFire-style
 * spectral chart - lilac blades, violet diamond, sparkles).
 *
 * HAND variant (dev12 remake) is a GeckoLib geo model
 * instead: articulated fingers, tapered palm, translucent
 * spectral-blue texture, pose clips per move phase
 * (summon/idle/grab/hold/slam/release). This renderer is a
 * GeoEntityRenderer; non-hand variants keep the cuboid path.
 * CLIENT ONLY.
 */
public class SpectralModelRenderer
        extends GeoEntityRenderer<SpectralModelEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "omni", "textures/entity/spectral_model.png");
    // Palette: pale lilac blade, white core, violet sigil.
    private static final int[] LILAC = {216, 191, 246};
    private static final int[] PALE = {242, 236, 255};
    private static final int[] VIOLET = {139, 92, 246};
    private static final int[] DEEP = {88, 52, 168};
    // Studio styling v3.5.0: gradient lilac->violet, white
    // hot edges, GOLD accents on guards/sigils/knuckles.
    private static final int[] GOLD = {245, 197, 66};
    private static final int[] ROSE = {232, 160, 255};
    private static final int[] INDIGO = {76, 29, 149};
    private int cr, cg, cb, ca;

    public SpectralModelRenderer(EntityRendererProvider.Context context) {
        super(context, new SpectralHandGeoModel());
        shadowRadius = 0f;
    }

    /** Hands: translucent emissive (texture alpha carries the
     *  see-through soul look), fullbright so they glow at
     *  night like every other spectral model. */
    @Override
    public RenderType getRenderType(SpectralModelEntity e,
            ResourceLocation texture,
            MultiBufferSource buffers, float partial) {
        return RenderType.entityTranslucentEmissive(texture);
    }

    /** Fullbright: spectral constructs ignore world light
     *  (getPackedLightCoords is final, so swap it here). */
    @Override
    public void actuallyRender(PoseStack pose,
            SpectralModelEntity e,
            software.bernie.geckolib.cache.object.BakedGeoModel model,
            RenderType renderType, MultiBufferSource buffers,
            VertexConsumer vc, boolean isReRender, float partial,
            int packedLight, int packedOverlay,
            float red, float green, float blue, float alpha) {
        super.actuallyRender(pose, e, model, renderType, buffers,
                vc, isReRender, partial, LightTexture.FULL_BRIGHT,
                packedOverlay, red, green, blue, alpha);
    }

    /** Slow alpha breathing on top of the texture alpha -
     *  spectral, not solid. Capped subtle (0.86..0.96). */
    @Override
    public Color getRenderColor(SpectralModelEntity e,
            float partial, int packedLight) {
        float t = e.tickCount + partial;
        float a = 0.91f + 0.05f * (float) Math.sin(t * 0.11f);
        return Color.ofRGBA(1f, 1f, 1f, a);
    }

    /** GeckoLib applies yaw; add the hand pitch on top.
     *  Entity XRot for HAND = finger tilt, positive tilts
     *  the fingers forward/down toward the aim (model palm
     *  faces -Z, so that is a negative X rotation). Pitch is
     *  frame-interpolated - no 20Hz stepping. */
    @Override
    protected void applyRotations(SpectralModelEntity e,
            PoseStack pose, float ageInTicks, float yaw,
            float partial) {
        super.applyRotations(e, pose, ageInTicks, yaw, partial);
        float pitch = Mth.lerp(partial, e.xRotO, e.getXRot());
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
    }

    private static final ResourceLocation HAND_TEXTURE =
            new ResourceLocation("omni",
                    "textures/entity/spectral_hand.png");

    @Override
    public ResourceLocation getTextureLocation(SpectralModelEntity e) {
        // Must match SpectralHandGeoModel for the geo path.
        return e.variant() == SpectralModelEntity.HAND
                ? HAND_TEXTURE : TEXTURE;
    }

    @Override
    public void render(SpectralModelEntity e, float yaw, float partial,
                       PoseStack pose, MultiBufferSource buffers,
                       int light) {
        if (e.variant() == SpectralModelEntity.HAND) {
            // GeckoLib path: scale from spawn size magnitude,
            // pose clip from the synced phase. Position/yaw
            // arrive frame-interpolated from the dispatcher;
            // SpectralArsenal eases the server-side follow.
            float hs = Math.abs(e.size());
            this.scaleWidth = hs;
            this.scaleHeight = hs;
            super.render(e, yaw, partial, pose, buffers, light);
            return;
        }
        pose.pushPose();
        VertexConsumer vc = buffers.getBuffer(
                RenderType.entityTranslucentEmissive(TEXTURE));
        float t = e.tickCount + partial;
        float s = Math.abs(e.size());
        float pitch = Mth.lerp(partial, e.xRotO, e.getXRot());
        pose.scale(s, s, s);
        switch (e.variant()) {
            case SpectralModelEntity.SPEAR, SpectralModelEntity.BOLT -> {
                // Tip is +Z: YP(-yaw) then XP(+pitch) aligns
                // tip exactly with velocity direction.
                pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                pose.mulPose(Axis.XP.rotationDegrees(pitch));
                if (e.variant() == SpectralModelEntity.SPEAR) spear(pose, vc);
                else bolt(pose, vc);
            }
            case SpectralModelEntity.CHAKRAM -> {
                pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                pose.mulPose(Axis.ZP.rotationDegrees(t * 28f));
                chakram(pose, vc);
            }
            case SpectralModelEntity.GAUNTLET -> {
                pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                gauntlet(pose, vc, t);
            }
            case SpectralModelEntity.CROSSBOW -> {
                pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                pose.mulPose(Axis.XP.rotationDegrees(pitch));
                crossbow(pose, vc);
            }
            case SpectralModelEntity.HAMMER -> {
                pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                pose.mulPose(Axis.XP.rotationDegrees(pitch));
                hammer(pose, vc);
            }
            default -> { // SWORD passive: gentle sway + bob
                pose.mulPose(Axis.YP.rotationDegrees(-yaw));
                pose.translate(0, Math.sin(t * 0.12f) * 0.06f, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(
                        (float) Math.sin(t * 0.09f) * 5f));
                pose.mulPose(Axis.XP.rotationDegrees(pitch));
                sword(pose, vc);
            }
        }
        pose.popPose();
        // Do NOT call super.render here: GeoEntityRenderer
        // would draw the Spectral Hand geo model on every
        // variant, which made a giant detached hand float
        // over the spear/chakrams/crossbow/hammer/sword.
        // Non-hand variants are cuboid-only above.
    }

    /** Wavy oversized blade up +Y, ornate guard, diamond pommel. */
    private void sword(PoseStack pose, VertexConsumer vc) {
        for (int i = 0; i < 8; i++) {
            float f = i / 7f;
            float y = 0.18f + i * 0.24f;
            float x = (float) Math.sin(i * 0.95f) * 0.10f * (1f - f * 0.4f);
            float w = 0.34f * (1f - f * 0.72f);
            rotCube(pose, vc, x, y, 0, w, 0.30f, 0.07f,
                    (float) Math.cos(i * 0.95f) * 16f,
                    i < 2 ? ROSE : (i < 5 ? LILAC : PALE), 195);
            cube(pose, vc, x, y, 0, w * 0.38f, 0.30f, 0.09f, PALE, 215);
        }
        // Tip diamond.
        rotCube(pose, vc, 0.02f, 2.18f, 0, 0.20f, 0.20f, 0.08f, 45f,
                PALE, 230);
        // Ornate guard: wide bar + violet end diamonds + centre sigil.
        cube(pose, vc, 0, 0.02f, 0, 0.95f, 0.13f, 0.18f, VIOLET, 210);
        rotCube(pose, vc, -0.52f, 0.02f, 0, 0.20f, 0.20f, 0.14f, 45f,
                GOLD, 235);
        rotCube(pose, vc, 0.52f, 0.02f, 0, 0.20f, 0.20f, 0.14f, 45f,
                GOLD, 235);
        rotCube(pose, vc, 0, 0.02f, 0.11f, 0.24f, 0.24f, 0.05f, 45f,
                PALE, 240);
        // Grip + pommel diamond.
        cube(pose, vc, 0, -0.30f, 0, 0.15f, 0.52f, 0.15f, DEEP, 215);
        rotCube(pose, vc, 0, -0.68f, 0, 0.26f, 0.26f, 0.12f, 45f,
                VIOLET, 235);
    }

    /** Long spear along +Z: shaft, leaf head, side fins, sigil. */
    private void spear(PoseStack pose, VertexConsumer vc) {
        cube(pose, vc, 0, 0, -0.7f, 0.09f, 0.09f, 2.6f, DEEP, 205);
        for (int i = 0; i < 4; i++) {
            float z = 0.75f + i * 0.34f;
            float w = 0.34f * (1f - i * 0.20f);
            cube(pose, vc, 0, 0, z, w, 0.07f, 0.40f, LILAC, 190);
            cube(pose, vc, 0, 0, z, 0.07f, w, 0.40f, LILAC, 170);
        }
        rotCube(pose, vc, 0, 0, 2.25f, 0.22f, 0.22f, 0.10f, 45f,
                PALE, 235);
        cube(pose, vc, -0.30f, 0, 0.45f, 0.34f, 0.06f, 0.5f, VIOLET, 200);
        cube(pose, vc, 0.30f, 0, 0.45f, 0.34f, 0.06f, 0.5f, VIOLET, 200);
        rotCube(pose, vc, 0, 0.14f, 0.45f, 0.20f, 0.20f, 0.06f, 45f,
                PALE, 240);
    }

    /** Ring blade in XY plane: 12 arc segments + inner diamond. */
    private void chakram(PoseStack pose, VertexConsumer vc) {
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            float x = (float) Math.cos(a) * 0.58f;
            float y = (float) Math.sin(a) * 0.58f;
            rotCube(pose, vc, x, y, 0, 0.34f, 0.16f, 0.06f,
                    (float) Math.toDegrees(a) + 90f,
                    i % 3 == 0 ? PALE : LILAC, 195);
        }
        rotCube(pose, vc, 0, 0, 0, 0.34f, 0.34f, 0.08f, 45f, GOLD, 235);
        rotCube(pose, vc, 0, 0, 0.06f, 0.18f, 0.18f, 0.05f, 45f,
                PALE, 240);
    }

    /** Spectral bolt along +Z. */
    private void bolt(PoseStack pose, VertexConsumer vc) {
        cube(pose, vc, 0, 0, 0, 0.07f, 0.07f, 0.85f, LILAC, 200);
        rotCube(pose, vc, 0, 0, 0.55f, 0.18f, 0.18f, 0.08f, 45f,
                PALE, 240);
        cube(pose, vc, 0, 0.13f, -0.38f, 0.05f, 0.24f, 0.3f, VIOLET, 200);
        cube(pose, vc, 0, -0.13f, -0.38f, 0.05f, 0.24f, 0.3f, VIOLET, 200);
        cube(pose, vc, 0.13f, 0, -0.38f, 0.24f, 0.05f, 0.3f, ROSE, 200);
        cube(pose, vc, -0.13f, 0, -0.38f, 0.24f, 0.05f, 0.3f, ROSE, 200);
    }

    /** Crushing gauntlet: guard disc + fist block + knuckles. */
    private void gauntlet(PoseStack pose, VertexConsumer vc, float t) {
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10 + t * 0.05f;
            float x = (float) Math.cos(a) * 0.52f;
            float y = (float) Math.sin(a) * 0.52f;
            rotCube(pose, vc, x, y, -0.10f, 0.36f, 0.20f, 0.08f,
                    (float) Math.toDegrees(a) + 90f, LILAC, 175);
        }
        cube(pose, vc, 0, 0, 0.08f, 0.52f, 0.52f, 0.42f, VIOLET, 205);
        for (int i = 0; i < 4; i++) {
            cube(pose, vc, -0.20f + i * 0.135f, 0.10f, 0.34f,
                    0.12f, 0.30f, 0.16f, PALE, 225);
        }
        rotCube(pose, vc, 0, 0, 0.32f, 0.24f, 0.24f, 0.06f, 45f,
                PALE, 240);
    }

    /** Spectral crossbow along +Z: stock, curved limbs, string. */
    private void crossbow(PoseStack pose, VertexConsumer vc) {
        cube(pose, vc, 0, 0, -0.15f, 0.16f, 0.20f, 1.15f, DEEP, 215);
        cube(pose, vc, 0, 0.16f, 0.05f, 0.08f, 0.08f, 0.95f, LILAC, 200);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 3; i++) {
                float x = side * (0.28f + i * 0.30f);
                float z = 0.42f - i * 0.16f;
                rotCube(pose, vc, x, 0.05f, z, 0.36f, 0.11f, 0.13f,
                        side * (18f + i * 14f), LILAC, 200);
            }
            // String back to the stock.
            rotCube(pose, vc, side * 0.48f, 0.05f, -0.12f,
                    0.95f, 0.035f, 0.035f, side * -32f, PALE, 235);
        }
        rotCube(pose, vc, 0, 0.28f, 0.30f, 0.20f, 0.20f, 0.06f, 45f,
                VIOLET, 235);
        bolt(pose, vc);
    }

    /** Giant ult hammer: head + face sigil + long handle down. */
    private void hammer(PoseStack pose, VertexConsumer vc) {
        cube(pose, vc, 0, 0.9f, 0, 2.3f, 1.15f, 1.15f, LILAC, 185);
        cube(pose, vc, -1.28f, 0.9f, 0, 0.28f, 1.30f, 1.30f, VIOLET, 210);
        cube(pose, vc, 1.28f, 0.9f, 0, 0.28f, 1.30f, 1.30f, VIOLET, 210);
        cube(pose, vc, 0, 1.62f, 0, 1.7f, 0.30f, 0.9f, PALE, 200);
        rotCube(pose, vc, 0, 0.9f, 0.62f, 0.72f, 0.72f, 0.10f, 45f,
                VIOLET, 235);
        rotCube(pose, vc, 0, 0.9f, 0.70f, 0.40f, 0.40f, 0.08f, 45f,
                PALE, 245);
        rotCube(pose, vc, 0, 0.9f, -0.62f, 0.72f, 0.72f, 0.10f, 45f,
                VIOLET, 220);
        cube(pose, vc, 0, -0.85f, 0, 0.30f, 2.4f, 0.30f, DEEP, 215);
        cube(pose, vc, 0, 0.18f, 0, 0.52f, 0.34f, 0.52f, VIOLET, 220);
        rotCube(pose, vc, 0, -2.25f, 0, 0.44f, 0.44f, 0.20f, 45f,
                VIOLET, 235);
    }

    // ---- cuboid helpers (translucent, fullbright) ----

    private void rotCube(PoseStack pose, VertexConsumer vc,
                         float x, float y, float z,
                         float sx, float sy, float sz, float rotZ,
                         int[] rgb, int alpha) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.ZP.rotationDegrees(rotZ));
        cube(pose, vc, 0, 0, 0, sx, sy, sz, rgb, alpha);
        pose.popPose();
    }

    private void cube(PoseStack pose, VertexConsumer vc,
                      float x, float y, float z,
                      float sx, float sy, float sz,
                      int[] rgb, int alpha) {
        cr = rgb[0]; cg = rgb[1]; cb = rgb[2]; ca = alpha;
        float x0 = x - sx / 2, x1 = x + sx / 2;
        float y0 = y - sy / 2, y1 = y + sy / 2;
        float z0 = z - sz / 2, z1 = z + sz / 2;
        quad(pose, vc, v(x0, y1, z1), v(x1, y1, z1), v(x1, y1, z0), v(x0, y1, z0));
        quad(pose, vc, v(x0, y0, z0), v(x1, y0, z0), v(x1, y0, z1), v(x0, y0, z1));
        quad(pose, vc, v(x1, y0, z0), v(x0, y0, z0), v(x0, y1, z0), v(x1, y1, z0));
        quad(pose, vc, v(x0, y0, z1), v(x1, y0, z1), v(x1, y1, z1), v(x0, y1, z1));
        quad(pose, vc, v(x0, y0, z0), v(x0, y0, z1), v(x0, y1, z1), v(x0, y1, z0));
        quad(pose, vc, v(x1, y0, z1), v(x1, y0, z0), v(x1, y1, z0), v(x1, y1, z1));
    }

    private static Vector3f v(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    private void quad(PoseStack pose, VertexConsumer vc,
                      Vector3f a, Vector3f b, Vector3f c, Vector3f d) {
        Matrix4f mat = pose.last().pose();
        Matrix3f norm = pose.last().normal();
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() > 0.0001f) n.normalize();
        vertex(vc, mat, norm, a, 0f, 1f, n);
        vertex(vc, mat, norm, b, 1f, 1f, n);
        vertex(vc, mat, norm, c, 1f, 0f, n);
        vertex(vc, mat, norm, d, 0f, 0f, n);
    }

    private void vertex(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                        Vector3f p, float u, float v, Vector3f n) {
        Vector3f np = new Vector3f(n).mul(norm);
        vc.vertex(mat, p.x, p.y, p.z)
                .color(cr, cg, cb, ca)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(np.x, np.y, np.z)
                .endVertex();
    }
}
