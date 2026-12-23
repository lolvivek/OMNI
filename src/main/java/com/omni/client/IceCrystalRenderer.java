package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.omni.entity.IceCrystalEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renders the Frost ice-crystal MODEL (v2.9.0): an elongated
 * octahedron shard / tapered 6-sided spike, translucent ice
 * texture, fullbright so it glows like the concept art.
 * CLIENT ONLY.
 */
public class IceCrystalRenderer extends EntityRenderer<IceCrystalEntity> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("omni", "textures/entity/ice_crystal.png");

    public IceCrystalRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0f;
    }

    @Override
    public ResourceLocation getTextureLocation(IceCrystalEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(IceCrystalEntity entity, float yaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        VertexConsumer vc = buffers.getBuffer(
                RenderType.entityTranslucent(TEXTURE));
        float size = entity.size();
        if (entity.variant() == IceCrystalEntity.SHARD) {
            // Point the crystal along its flight direction.
            pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(-entity.getXRot()));
            // Slow spin around the flight axis for sparkle.
            pose.mulPose(Axis.ZP.rotationDegrees(
                    (entity.tickCount + partialTick) * 14f));
            shard(pose, vc, size);
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(entity.getXRot()));
            spike(pose, vc, size);
        }
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    /** Elongated octahedron along +Z: long front tip, short back. */
    private void shard(PoseStack pose, VertexConsumer vc, float s) {
        Vector3f front = new Vector3f(0, 0, 0.95f * s);
        Vector3f back = new Vector3f(0, 0, -0.55f * s);
        float r = 0.48f * s;
        Vector3f[] ring = {
                new Vector3f(r, 0, 0.05f * s), new Vector3f(0, r, 0.05f * s),
                new Vector3f(-r, 0, 0.05f * s), new Vector3f(0, -r, 0.05f * s)};
        for (int i = 0; i < 4; i++) {
            Vector3f a = ring[i];
            Vector3f b = ring[(i + 1) % 4];
            // Both windings: entityTranslucent culls back faces,
            // a crystal must read from every angle.
            tri(pose, vc, front, a, b, 0.5f, 0f, i * 0.25f, 0.55f,
                    (i + 1) * 0.25f, 0.55f);
            tri(pose, vc, front, b, a, 0.5f, 0f, (i + 1) * 0.25f, 0.55f,
                    i * 0.25f, 0.55f);
            tri(pose, vc, back, b, a, 0.5f, 1f, (i + 1) * 0.25f, 0.55f,
                    i * 0.25f, 0.55f);
            tri(pose, vc, back, a, b, 0.5f, 1f, i * 0.25f, 0.55f,
                    (i + 1) * 0.25f, 0.55f);
        }
    }

    /** Tapered 6-sided spike: wide base, mid ring, sharp tip. */
    private void spike(PoseStack pose, VertexConsumer vc, float h) {
        int sides = 6;
        Vector3f tip = new Vector3f(0, h, 0);
        for (int i = 0; i < sides; i++) {
            double a1 = Math.PI * 2 * i / sides;
            double a2 = Math.PI * 2 * (i + 1) / sides;
            float rb = 0.66f * Math.min(1.7f, h * 0.55f);
            float rm = rb * 0.55f;
            Vector3f b1 = new Vector3f((float) Math.cos(a1) * rb, 0,
                    (float) Math.sin(a1) * rb);
            Vector3f b2 = new Vector3f((float) Math.cos(a2) * rb, 0,
                    (float) Math.sin(a2) * rb);
            Vector3f m1 = new Vector3f((float) Math.cos(a1) * rm, h * 0.55f,
                    (float) Math.sin(a1) * rm);
            Vector3f m2 = new Vector3f((float) Math.cos(a2) * rm, h * 0.55f,
                    (float) Math.sin(a2) * rm);
            float u1 = i / (float) sides, u2 = (i + 1) / (float) sides;
            quad(pose, vc, b1, b2, m2, m1, u1, 1f, u2, 1f, u2, 0.45f, u1, 0.45f);
            tri(pose, vc, tip, m1, m2, (u1 + u2) / 2, 0f, u1, 0.45f, u2, 0.45f);
        }
    }

    private void tri(PoseStack pose, VertexConsumer vc,
                     Vector3f a, Vector3f b, Vector3f c,
                     float ua, float va, float ub, float vb,
                     float uc, float vcUv) {
        quad(pose, vc, a, b, c, c, ua, va, ub, vb, uc, vcUv, uc, vcUv);
    }

    private void quad(PoseStack pose, VertexConsumer vc,
                      Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                      float ua, float va, float ub, float vb,
                      float uc, float vcUv, float ud, float vd) {
        Matrix4f mat = pose.last().pose();
        Matrix3f norm = pose.last().normal();
        // Face normal from the first three corners.
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() > 0.0001f) n.normalize();
        vertex(vc, mat, norm, a, ua, va, n);
        vertex(vc, mat, norm, b, ub, vb, n);
        vertex(vc, mat, norm, c, uc, vcUv, n);
        vertex(vc, mat, norm, d, ud, vd, n);
    }

    private void vertex(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                        Vector3f p, float u, float v, Vector3f n) {
        Vector3f np = new Vector3f(n).mul(norm);
        vc.vertex(mat, p.x, p.y, p.z)
                .color(255, 255, 255, 228)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(np.x, np.y, np.z)
                .endVertex();
    }
}
