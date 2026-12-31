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
 * root column, hanging bell poison flower - matching the
 * owner's reference (docs/references/poison-bloom.jpg).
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
    private int tintR = 255, tintG = 255, tintB = 255;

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
            case WoodModelEntity.VINE, WoodModelEntity.VINE_TAUT -> {
                pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                pose.mulPose(Axis.XP.rotationDegrees(-entity.getXRot()));
                vine(pose, vc, entity.size(), t,
                        entity.variant() == WoodModelEntity.VINE_TAUT);
            }
            case WoodModelEntity.ROOT -> {
                pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                root(pose, vc, entity.size(), t);
            }
            default -> {
                pose.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                flower(pose, vc, entity.size(), t);
            }
        }
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    /**
     * THIN vine strand along +Z (v3.5.0: small, never
     * screen-covering). TAUT (dev9 pull): dead straight
     * under tension - no loose twist, a hair thicker, a
     * faint tension shiver, leaves swept back flat - so in
     * third person it reads as a loaded cable hauling the
     * player, not a dangling rope.
     */
    private void vine(PoseStack pose, VertexConsumer vc,
                      float length, float t, boolean taut) {
        int segments = Math.min(160,
                Math.max(3, (int) (length * 4)));
        for (int i = 0; i < segments; i++) {
            float f = i / (float) segments;
            float z = f * length;
            float x, y, s;
            if (taut) {
                float shiver = (float) Math.sin(t * 2.2f + f * 22f)
                        * 0.012f * f;
                x = shiver;
                y = (float) Math.cos(t * 1.9f + f * 18f)
                        * 0.010f * f;
                s = 0.15f * (1f - f * 0.30f);
            } else {
                float twist = f * 9f + t * 0.35f;
                float r = 0.045f * (1f - f * 0.4f);
                x = (float) Math.cos(twist) * r;
                y = (float) Math.sin(twist) * r;
                s = 0.13f * (1f - f * 0.45f);
            }
            cube(pose, vc, x, y, z, s, s, s * 1.5f, BARK);
            if (taut ? i % 4 == 2 : i % 3 == 1) {
                // Leaf: sprouting loose, swept back when taut.
                cube(pose, vc, x + 0.10f, y + 0.08f,
                        taut ? z - 0.09f : z,
                        0.16f, 0.05f, 0.16f, LEAF);
            }
        }
        // Grabbing claw of roots at the tip (tighter grip
        // and no spin while it is hauling you).
        for (int i = 0; i < 4; i++) {
            double a = Math.PI * 2 * i / 4 + (taut ? 0.4 : t * 0.2f);
            float grip = taut ? 0.12f : 0.16f;
            cube(pose, vc, (float) Math.cos(a) * grip,
                    (float) Math.sin(a) * grip, length + 0.12f,
                    0.09f, 0.09f, 0.34f, BARK);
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

    /**
     * Poison Bloom (v3.3.0, docs/references/poison-bloom.jpg):
     * tall dark-green stem grows up, arches over, hanging
     * bell flower - purple top, pink petal skirt, yellow
     * stamen hanging in the centre. Grow staged: stem ->
     * arch -> flower opens; wilts (shrinks/leans) at end.
     */
    private void flower(PoseStack pose, VertexConsumer vc, float size, float t) {
        float grow = Math.min(1f, t / 26f);          // stem+arch ~1.3s
        float open = Math.max(0f, Math.min(1f, (t - 20f) / 14f));
        float wilt = Math.max(0f, Math.min(1f, (t - 92f) / 20f));
        float sway = (float) Math.sin(t * 0.1f) * 0.05f;
        float s = size * (1f - wilt * 0.35f);
        // Stem path: up, arch over (+X), hook down.
        float[][] path = {
                {0f, 0.2f}, {0.05f, 1.1f}, {-0.08f, 2.0f},
                {0.02f, 2.9f}, {0.10f, 3.7f}, {0.38f, 4.35f},
                {0.85f, 4.75f}, {1.35f, 4.85f}, {1.75f, 4.65f},
                {1.95f, 4.25f}};
        int shown = Math.max(1, (int) Math.ceil(path.length * grow));
        for (int i = 0; i < shown; i++) {
            float x = path[i][0] * s + sway * path[i][1] * 0.3f;
            float y = path[i][1] * s;
            float thick = (0.34f - i * 0.012f) * s;
            // Dark green stem (tinted leaf texture).
            cube(pose, vc, x, y, 0, thick, 0.95f * s, thick,
                    LEAF, 70, 110, 45);
            if (i == 2 || i == 4) { // small leaves on stem
                cube(pose, vc, x + 0.4f * s, y, 0, 0.7f * s,
                        0.12f, 0.4f * s, LEAF, 90, 160, 60);
            }
        }
        if (open <= 0f) return;
        // Hanging bell at hook end.
        float hx = 1.95f * s + sway * 1.3f;
        float hy = 4.05f * s;
        float bell = s * (0.35f + open * 0.65f);
        // Purple top cone (stacked rings shrinking upward).
        for (int layer = 0; layer < 3; layer++) {
            float r = (0.62f - layer * 0.17f) * bell;
            float y = hy + (0.55f + layer * 0.34f) * bell;
            int n = 8;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n + layer * 0.4;
                cube(pose, vc, hx + (float) Math.cos(a) * r, y,
                        (float) Math.sin(a) * r,
                        0.42f * bell, 0.4f * bell, 0.42f * bell,
                        PETAL, 190, 60, 220);
            }
            cube(pose, vc, hx, y, 0, r * 1.5f, 0.38f * bell,
                    r * 1.5f, PETAL, 170, 50, 205);
        }
        // Pink petal skirt: two hanging rings, flaring open.
        for (int ring = 0; ring < 2; ring++) {
            float r = (0.72f + ring * 0.34f * open) * bell;
            float y = hy + (0.28f - ring * 0.34f) * bell;
            int n = 10;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n + ring * 0.31;
                float droop = (float) Math.sin(t * 0.15f + i) * 0.04f;
                cube(pose, vc, hx + (float) Math.cos(a) * r,
                        y + droop, (float) Math.sin(a) * r,
                        0.46f * bell, 0.42f * bell, 0.46f * bell,
                        PETAL, 255, 150, 190);
            }
        }
        // Yellow stamen hanging from centre + orange tip.
        cube(pose, vc, hx, hy - 0.55f * bell, 0, 0.34f * bell,
                1.0f * bell, 0.34f * bell, CENTRE, 255, 215, 70);
        cube(pose, vc, hx, hy - 1.18f * bell, 0, 0.13f * bell,
                0.3f * bell, 0.13f * bell, CENTRE, 240, 130, 40);
    }

    /** Axis-aligned box centred at x/y/z with UV quadrant. */
    private void cube(PoseStack pose, VertexConsumer vc,
                      float x, float y, float z,
                      float sx, float sy, float sz, float[] uv) {
        cube(pose, vc, x, y, z, sx, sy, sz, uv, 255, 255, 255);
    }

    private void cube(PoseStack pose, VertexConsumer vc,
                      float x, float y, float z,
                      float sx, float sy, float sz, float[] uv,
                      int r, int g, int b) {
        tintR = r; tintG = g; tintB = b;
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
                .color(tintR, tintG, tintB, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(np.x, np.y, np.z)
                .endVertex();
    }
}
