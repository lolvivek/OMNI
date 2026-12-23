package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.omni.entity.WoodModelEntity;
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
 * Renders the Wood MODELS (v3.0.0): twisting vine arm, gnarled
 * root column, giant purple poison flower - matching the
 * owner's concept (docs/references/wood-concept.webp).
 * Texture quadrants: bark / leaves / purple petal / yellow
 * centre. CLIENT ONLY.
 */
public class WoodModelRenderer extends EntityRenderer<WoodModelEntity> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("omni", "textures/entity/wood_model.png");
    // UV quadrants
    private static final float[] BARK = {0f, 0f, 0.5f, 0.5f};
    private static final float[] LEAF = {0.5f, 0f, 1f, 0.5f};
    private static final float[] PETAL = {0f, 0.5f, 0.5f, 1f};
    private static final float[] CENTRE = {0.5f, 0.5f, 1f, 1f};

    public WoodModelRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0f;
    }

    @Override
    public ResourceLocation getTextureLocation(WoodModelEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(WoodModelEntity entity, float yaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        VertexConsumer vc = buffers.getBuffer(
                RenderType.entityCutoutNoCull(TEXTURE));
        float t = entity.tickCount + partialTick;
        switch (entity.variant()) {
            case WoodModelEntity.VINE -> {
                pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                pose.mulPose(Axis.XP.rotationDegrees(-entity.getXRot()));
                vine(pose, vc, entity.size(), t);
            }
            case WoodModelEntity.ROOT -> {
                pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                root(pose, vc, entity.size(), t);
            }
            default -> flower(pose, vc, entity.size(), t);
        }
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    /** Twisting vine along +Z: helix of bark cubes + leaf cubes. */
    private void vine(PoseStack pose, VertexConsumer vc, float length, float t) {
        int segments = Math.max(3, (int) (length * 3));
        for (int i = 0; i < segments; i++) {
            float f = i / (float) segments;
            float z = f * length;
            float twist = f * 9f + t * 0.35f;
            float r = 0.16f * (1f - f * 0.55f);
            float x = (float) Math.cos(twist) * r;
            float y = (float) Math.sin(twist) * r;
            float s = 0.34f * (1f - f * 0.5f);
            cube(pose, vc, x, y, z, s, s, s * 1.5f, BARK);
            if (i % 3 == 1) { // leaf sprouting off the vine
                cube(pose, vc, x + 0.22f, y + 0.18f, z,
                        0.3f, 0.12f, 0.3f, LEAF);
            }
        }
        // Grabbing claw of roots at the tip.
        for (int i = 0; i < 4; i++) {
            double a = Math.PI * 2 * i / 4 + t * 0.2f;
            cube(pose, vc, (float) Math.cos(a) * 0.3f,
                    (float) Math.sin(a) * 0.3f, length + 0.18f,
                    0.16f, 0.16f, 0.5f, BARK);
        }
    }

    /** Gnarled root column: twisted stack + angled side roots. */
    private void root(PoseStack pose, VertexConsumer vc, float height, float t) {
        float grow = Math.min(1f, t / 7f);
        float h = height * (1f - (1f - grow) * (1f - grow));
        int segments = Math.max(3, (int) (h * 2.4f));
        for (int i = 0; i < segments; i++) {
            float f = i / (float) segments;
            float twist = f * 7f;
            float r = 0.3f * (1f - f * 0.6f);
            float x = (float) Math.cos(twist) * r * 0.6f;
            float z = (float) Math.sin(twist) * r * 0.6f;
            float s = 0.62f * (1f - f * 0.55f);
            cube(pose, vc, x, f * h + 0.25f, z, s, 0.55f, s, BARK);
            if (i % 3 == 2) {
                cube(pose, vc, x + 0.35f, f * h + 0.5f, z,
                        0.34f, 0.14f, 0.34f, LEAF);
            }
        }
        // Side roots gripping the ground.
        for (int i = 0; i < 4; i++) {
            double a = Math.PI * 2 * i / 4 + 0.6;
            for (int j = 1; j <= 3; j++) {
                float d = j * 0.42f * grow;
                cube(pose, vc, (float) Math.cos(a) * d,
                        0.32f - j * 0.07f, (float) Math.sin(a) * d,
                        0.34f, 0.3f, 0.34f, BARK);
            }
        }
    }

    /** Giant purple flower: stem, opening petals, yellow centre. */
    private void flower(PoseStack pose, VertexConsumer vc, float size, float t) {
        float open = Math.min(1f, t / 12f);
        float sway = (float) Math.sin(t * 0.12f) * 0.06f;
        // Stem
        for (int i = 0; i < 4; i++) {
            cube(pose, vc, sway * i * 0.4f, 0.3f + i * 0.55f * size, 0,
                    0.34f, 0.6f * size, 0.34f, LEAF);
        }
        float topY = 0.3f + 4 * 0.55f * size;
        // Leaves on the stem
        cube(pose, vc, 0.55f, 0.9f * size, 0, 0.9f, 0.14f, 0.45f, LEAF);
        cube(pose, vc, -0.55f, 1.5f * size, 0, 0.9f, 0.14f, 0.45f, LEAF);
        // Petals opening outward
        int petals = 6;
        for (int i = 0; i < petals; i++) {
            double a = Math.PI * 2 * i / petals;
            float dist = (0.35f + open * 0.95f) * size;
            float py = topY + (1f - open) * 0.8f * size;
            pose.pushPose();
            pose.translate(sway * 1.6f, py, 0);
            pose.mulPose(Axis.YP.rotationDegrees((float) Math.toDegrees(-a)));
            pose.mulPose(Axis.XP.rotationDegrees(-18f - open * 38f));
            cube(pose, vc, 0, 0, dist, 0.95f * size, 0.16f,
                    1.35f * size, PETAL);
            pose.popPose();
        }
        // Yellow centre
        cube(pose, vc, sway * 1.6f, topY + 0.12f, 0,
                0.85f * size, 0.4f, 0.85f * size, CENTRE);
    }

    /** Axis-aligned box centred at x/y/z with UV quadrant. */
    private void cube(PoseStack pose, VertexConsumer vc,
                      float x, float y, float z,
                      float sx, float sy, float sz, float[] uv) {
        float x0 = x - sx / 2, x1 = x + sx / 2;
        float y0 = y - sy / 2, y1 = y + sy / 2;
        float z0 = z - sz / 2, z1 = z + sz / 2;
        // top, bottom, north, south, west, east
        quad(pose, vc, v(x0, y1, z1), v(x1, y1, z1), v(x1, y1, z0), v(x0, y1, z0), uv);
        quad(pose, vc, v(x0, y0, z0), v(x1, y0, z0), v(x1, y0, z1), v(x0, y0, z1), uv);
        quad(pose, vc, v(x1, y0, z0), v(x0, y0, z0), v(x0, y1, z0), v(x1, y1, z0), uv);
        quad(pose, vc, v(x0, y0, z1), v(x1, y0, z1), v(x1, y1, z1), v(x0, y1, z1), uv);
        quad(pose, vc, v(x0, y0, z0), v(x0, y0, z1), v(x0, y1, z1), v(x0, y1, z0), uv);
        quad(pose, vc, v(x1, y0, z1), v(x1, y0, z0), v(x1, y1, z0), v(x1, y1, z1), uv);
    }

    private static Vector3f v(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    private void quad(PoseStack pose, VertexConsumer vc,
                      Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                      float[] uv) {
        Matrix4f mat = pose.last().pose();
        Matrix3f norm = pose.last().normal();
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() > 0.0001f) n.normalize();
        vertex(vc, mat, norm, a, uv[0], uv[3], n);
        vertex(vc, mat, norm, b, uv[2], uv[3], n);
        vertex(vc, mat, norm, c, uv[2], uv[1], n);
        vertex(vc, mat, norm, d, uv[0], uv[1], n);
    }

    private void vertex(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                        Vector3f p, float u, float v, Vector3f n) {
        Vector3f np = new Vector3f(n).mul(norm);
        vc.vertex(mat, p.x, p.y, p.z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(np.x, np.y, np.z)
                .endVertex();
    }
}
