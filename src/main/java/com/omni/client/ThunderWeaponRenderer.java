package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.omni.entity.ThunderWeaponEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Thrown held weapon (v3.5.0): renders the EXACT held item
 * flying HEAD/TIP-FIRST along its velocity with slight roll
 * only (v3.6.2 owner video: no end-over-end tumble, no
 * screen-covering weapon in first person); empty-hand casts
 * render an original summoned thunder axe (cyan blade,
 * violet runes, gold accents). CLIENT ONLY.
 */
public class ThunderWeaponRenderer
        extends EntityRenderer<ThunderWeaponEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "omni", "textures/entity/spectral_model.png");
    private int cr, cg, cb, ca;

    public ThunderWeaponRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0f;
    }

    @Override
    public ResourceLocation getTextureLocation(ThunderWeaponEntity e) {
        return TEXTURE;
    }

    @Override
    public void render(ThunderWeaponEntity e, float yaw, float partial,
                       PoseStack pose, MultiBufferSource buffers,
                       int light) {
        float t = e.tickCount + partial;
        pose.pushPose();
        pose.translate(0, 0.35, 0);
        boolean stuck = e.mode() == ThunderWeaponEntity.STUCK;
        boolean floating = e.mode() == ThunderWeaponEntity.FLOATING;
        boolean thrown = e.mode() == ThunderWeaponEntity.THROWN;
        if (floating) {
            pose.mulPose(Axis.YP.rotationDegrees(t * 6f));
            pose.mulPose(Axis.ZP.rotationDegrees(18f));
        } else if (thrown || stuck) {
            // OUTGOING (v3.6.3 owner video): CONSTANT
            // orientation from the spawn crosshair yaw/pitch
            // (synced entity rotation), head/tip (+Y) exactly
            // along the look vector. No velocity-delta jitter,
            // no upward arc, no tumble, no teleport look.
            // Stuck keeps the same head-into-wall pose.
            pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(90f + e.getXRot()));
            // Profile roll: sprite plane vertical/sideways,
            // slight sway only.
            pose.mulPose(Axis.YP.rotationDegrees(
                    90f + (float) Math.sin(t * 0.30f) * 12f));
            if (!e.summoned() && !e.stack().isEmpty()) {
                pose.mulPose(Axis.ZP.rotationDegrees(42f));
            }
        } else {
            // RETURNING: existing good curve - velocity-aligned
            // head/tip toward the hand, slight roll only.
            net.minecraft.world.phys.Vec3 vel =
                    e.position().subtract(e.xo, e.yo, e.zo);
            if (vel.lengthSqr() < 0.0004) vel = e.getDeltaMovement();
            if (vel.lengthSqr() < 0.0004) {
                pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
                pose.mulPose(Axis.XP.rotationDegrees(90f));
            } else {
                org.joml.Vector3f dir = new org.joml.Vector3f(
                        (float) vel.x, (float) vel.y, (float) vel.z)
                        .normalize();
                pose.mulPose(new org.joml.Quaternionf().rotationTo(
                        new org.joml.Vector3f(0, 1, 0), dir));
                pose.mulPose(Axis.YP.rotationDegrees(
                        90f + (float) Math.sin(t * 0.30f) * 16f));
                if (!e.summoned() && !e.stack().isEmpty()) {
                    pose.mulPose(Axis.ZP.rotationDegrees(42f));
                }
            }
        }
        // Summoned (empty-hand) ALWAYS renders the original
        // thunder axe, even if a stale stack somehow synced:
        // never the last held item (v3.5.1 empty-hand bug).
        // First-person safe scale (v3.6.2): never giant /
        // screen-covering on throw or catch.
        float nearScale = 1f;
        var local = Minecraft.getInstance().player;
        if (local != null && e.distanceToSqr(local) < 6.25) {
            nearScale = 0.72f;
        }
        if (!e.summoned() && !e.stack().isEmpty()) {
            // Normal visible scale for ANY held item (v3.6.3):
            // modded weapons (e.g. huge Mjolnir models) are
            // bounds-normalized to ~1.05 blocks longest side,
            // and NONE display context skips their giant
            // FIXED/hand display transforms.
            float sc = 0.95f * nearScale * normScale(e);
            pose.translate(-0.5f * sc, -0.5f * sc, -0.5f * sc);
            pose.scale(sc, sc, sc);
            Minecraft.getInstance().getItemRenderer().renderStatic(
                    e.stack(), ItemDisplayContext.NONE,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    pose, buffers, e.level(), e.getId());
        } else {
            float sc = 0.80f * nearScale;
            pose.scale(sc, sc, sc);
            thunderAxe(pose, buffers.getBuffer(
                    RenderType.entityTranslucentEmissive(TEXTURE)));
        }
        // Aura ring around the weapon (electric blue, purple fleck).
        VertexConsumer vc = buffers.getBuffer(
                RenderType.entityTranslucentEmissive(TEXTURE));
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8 + t * 0.55;
            cube(pose, vc, (float) Math.cos(a) * 0.45f,
                    (float) Math.sin(a) * 0.45f, 0,
                    0.07f, 0.07f, 0.04f,
                    i % 4 == 3 ? new int[]{168, 85, 247}
                            : new int[]{46, 166, 255}, 150);
        }
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    private static final java.util.Map<net.minecraft.world.item.Item, Float>
            NORM = new java.util.HashMap<>();

    /** Scale so the item model's longest side is ~1.05
     *  blocks (vanilla sprite = 1.0, huge modded model
     *  shrinks to normal). Cached per item. */
    private float normScale(ThunderWeaponEntity e) {
        var item = e.stack().getItem();
        Float cached = NORM.get(item);
        if (cached != null) return cached;
        float longest = 1f;
        try {
            var model = Minecraft.getInstance().getItemRenderer()
                    .getModel(e.stack(), e.level(), null, e.getId());
            float[] mn = {99, 99, 99}, mx = {-99, -99, -99};
            var rand = net.minecraft.util.RandomSource.create(42);
            java.util.List<net.minecraft.client.renderer.block.model.BakedQuad>
                    quads = new java.util.ArrayList<>(
                    model.getQuads(null, null, rand));
            for (var dir : net.minecraft.core.Direction.values()) {
                quads.addAll(model.getQuads(null, dir, rand));
            }
            for (var q : quads) {
                int[] v = q.getVertices();
                for (int i = 0; i + 2 < v.length; i += 8) {
                    for (int a = 0; a < 3; a++) {
                        float f = Float.intBitsToFloat(v[i + a]);
                        mn[a] = Math.min(mn[a], f);
                        mx[a] = Math.max(mx[a], f);
                    }
                }
            }
            if (mx[0] > mn[0]) {
                longest = Math.max(mx[0] - mn[0],
                        Math.max(mx[1] - mn[1], mx[2] - mn[2]));
            }
        } catch (Exception ignored) {
            longest = 1f;
        }
        float scale = longest > 0.05f
                ? Math.min(1.4f, 1.05f / longest) : 1f;
        NORM.put(item, scale);
        return scale;
    }

    /** Original summoned thunder axe along +Y. */
    private void thunderAxe(PoseStack pose, VertexConsumer vc) {
        int[] cyan = {64, 196, 255};
        int[] pale = {190, 240, 255};
        int[] violet = {139, 92, 246};
        int[] gold = {245, 197, 66};
        int[] deep = {18, 52, 110};
        // Handle + gold bands + pommel diamond.
        cube(pose, vc, 0, -0.15f, 0, 0.13f, 1.55f, 0.13f, deep, 230);
        cube(pose, vc, 0, 0.42f, 0, 0.20f, 0.12f, 0.20f, gold, 235);
        cube(pose, vc, 0, -0.62f, 0, 0.20f, 0.12f, 0.20f, gold, 235);
        rotCube(pose, vc, 0, -1.02f, 0, 0.24f, 0.24f, 0.12f, 45f,
                violet, 240);
        // Axe head: layered fan blade to +X, counter spike -X.
        for (int i = 0; i < 4; i++) {
            float f = i / 3f;
            cube(pose, vc, 0.28f + i * 0.20f, 0.62f - f * 0.10f, 0,
                    0.30f, 0.95f - f * 0.28f, 0.09f,
                    i == 3 ? pale : cyan, 205);
            cube(pose, vc, 0.28f + i * 0.20f, 0.62f - f * 0.10f, 0.06f,
                    0.10f, 0.55f - f * 0.18f, 0.04f, pale, 235);
        }
        rotCube(pose, vc, 0.55f, 0.62f, 0.09f, 0.26f, 0.26f, 0.05f,
                45f, violet, 245);
        cube(pose, vc, -0.34f, 0.62f, 0, 0.55f, 0.16f, 0.09f, cyan, 215);
        rotCube(pose, vc, -0.68f, 0.62f, 0, 0.20f, 0.20f, 0.08f, 45f,
                pale, 240);
        cube(pose, vc, 0, 0.62f, 0, 0.30f, 0.42f, 0.24f, gold, 230);
    }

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
