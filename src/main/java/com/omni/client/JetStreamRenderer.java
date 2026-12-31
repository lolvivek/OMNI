package com.omni.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.omni.power.armor.JetParticleMath;
import com.omni.power.armor.JetStreamMath;
import com.omni.power.armor.SuitDesign;
import com.omni.power.armor.SuitPoseMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Geometry suit jet streams (dev21 QA loop 2). Particle
 * jets failed in proof twice - giant detached cyan orbs
 * trailing into the third-person camera in cruise/boost,
 * white blobs instead of streams in hover - because
 * camera-facing sprites cannot hold a shape near the
 * camera. The jet is now real tapered geometry, drawn
 * like BeamRenderer: two crossed ribbons per layer
 * (cyan/orange sheath + white core), vertex-alpha
 * gradients across the width and along the length
 * (JetStreamMath profiles), additive blending, depth
 * TEST on / WRITE off. Anchors are recomputed from the
 * posed sole/palm maths every frame, so the stream is
 * pinned to the nozzle in hover/cruise/boost/brake and
 * can never detach or segment. Fixed world-space width
 * + JetStreamMath camera clamp/fade stop the trailing
 * camera ballooning. Only tiny sparks remain particles
 * (SuitFlames, JetStreamMath.sparkThisTick).
 *
 * Cost: <=4 streams/flyer (2 boots + 2 palms hover),
 * 9 segments x 4 strips x 2 ribbons x 2 layers = 144
 * quads/stream near, single-ribbon 6-segment past 24
 * blocks, culled past 48, max 12 flyers drawn. No
 * packets, no server cost. CLIENT ONLY. Original
 * implementation, no copied assets/code.
 */
public final class JetStreamRenderer {
    private JetStreamRenderer() {}

    private static final int SEGMENTS = 9;
    private static final int SEGMENTS_FAR = 6;
    private static final float[] COLUMNS =
            {-1f, -0.55f, 0f, 0.55f, 1f};
    private static final int MAX_FLYERS = 12;

    // Sheath / core colours (white core, cyan edge for
    // blue-flame suits; white-hot core, orange sheath
    // otherwise - same identity as the old palettes).
    private static final int BLUE_SHEATH = 0x1E9BFF;
    private static final int BLUE_EDGE = 0x37C8FF;
    private static final int ORANGE_SHEATH = 0xFF7A00;
    private static final int ORANGE_EDGE = 0xFF9A2E;
    private static final int CORE = 0xFFFFFF;

    /** One nozzle stream, filled by computeStreams into a
     *  reused array (no per-frame allocation). */
    public static final class Stream {
        public double ox, oy, oz;       // nozzle centre
        public double ax, ay, az;       // unit axis
        public double velX, velY, velZ; // flyer velocity
        public float length;            // blocks
        public float halfWidth;         // peak, blocks
        public float intensity;         // alpha scale
        public float thrust;            // 0..1 count/life scale
        public boolean blue;
        public boolean palm;
        public double phase;            // flicker phase
    }

    private static final Stream[] STREAMS = new Stream[4];
    static {
        for (int i = 0; i < STREAMS.length; i++) {
            STREAMS[i] = new Stream();
        }
    }
    // Reused anchor scratch (client thread only).
    private static final double[] SOLE = new double[3];
    private static final double[] REL = new double[3];
    private static final double[] WORLD_OFF = new double[3];
    private static final double[] AXIS_LOCAL = new double[3];
    private static final double[] AXIS = new double[3];

    /**
     * Fill STREAMS with this player's jet streams for the
     * given interpolated position; returns the count
     * (0 = no jets: not suited/flying, folding, first
     * person own suit, culled, flame factor ~0). Shared
     * by the renderer (partialTick position) and the
     * SuitFlames spark tick (tick position) so sparks and
     * geometry always leave the same nozzle.
     */
    public static int computeStreams(Minecraft mc,
            AbstractClientPlayer player, Vec3 pos,
            float partialTick, Vec3 cam) {
        SuitClientState.View view =
                SuitClientState.view(player.getId());
        SuitDesign design;
        boolean flying;
        if (view != null) {
            if (view.design == null || !view.worn) return 0;
            design = view.design;
            flying = view.flying;
        } else if (player == mc.player
                && ClientData.DATA.canUseSuitAbilities()) {
            design = SuitDesign.byId(ClientData.DATA.lockedSuit);
            if (design == null) return 0;
            flying = mc.player.getAbilities().flying;
        } else {
            return 0;
        }
        // First person: own jets are below/behind the eye.
        if (player == mc.player
                && mc.options.getCameraType().isFirstPerson()) {
            return 0;
        }
        double distSqr = cam.distanceToSqr(pos);
        if (distSqr > JetParticleMath.CULL_DIST
                * JetParticleMath.CULL_DIST) return 0;

        SuitPoseClient.FlightPose pose =
                SuitPoseClient.update(player, partialTick);
        if (pose.flameFactor <= 0.01f) return 0;
        if (!flying && pose.state
                == SuitPoseMath.FlightState.GROUNDED) return 0;

        // Continuous weights only: the old discrete
        // boost/cruise/brake state booleans popped jet
        // length, width and palm on/off on the tick the
        // classifier crossed a threshold.
        float thrust = JetStreamMath.thrustWeight(
                pose.cruiseW, pose.burnW, pose.brakeW);

        // Low-power sputter (own suit): shorter stream.
        float powerMul = 1f;
        if (player == mc.player
                && ClientData.DATA.canUseSuitAbilities()
                && ClientData.DATA.totalSuitPower() <= 400f) {
            powerMul = 0.65f;
        }
        float flameScale = SuitPoseMath
                .anchorsForDesign(design).flameScale();
        float length = JetStreamMath.jetLengthContinuous(
                pose.cruiseW, pose.burnW, pose.brakeW,
                pose.descendW, pose.flameFactor)
                * powerMul * flameScale;
        if (length < 0.08f) return 0;
        float halfWidth = pose.flameRad * flameScale
                * (1f + 0.5f * pose.brakeW);
        boolean blue = design.blueFlames();

        // Flight velocity (self: delta movement; remote:
        // position delta, their deltaMovement is stale).
        double velX, velY, velZ;
        if (player == mc.player) {
            var dm = player.getDeltaMovement();
            velX = dm.x; velY = dm.y; velZ = dm.z;
        } else {
            velX = player.getX() - player.xo;
            velY = player.getY() - player.yo;
            velZ = player.getZ() - player.zo;
        }
        double horizVel = Math.sqrt(velX * velX + velZ * velZ);
        int n = 0;

        // --- boot streams: posed sole anchor + sole axis ---
        for (int side = -1; side <= 1; side += 2) {
            float blendB = Math.max(pose.flyBlend,
                    Math.min(1f, pose.landW));
            float legX = (side < 0 ? pose.legRelXR
                    : pose.legRelXL) * blendB;
            float legOut = SuitPoseMath.lerp(
                    SuitPoseMath.STANCE_LEG_OUT_Z,
                    side < 0 ? pose.legOutZR : pose.legOutZL,
                    blendB);
            // Dev30: anchor angles are the procedural pose
            // verbatim - the only flight pose owner. The old
            // blend toward playerAnimator clip angles glued
            // jets to a clip pose the body no longer renders.
            SuitPoseMath.bootSoleLocal(side, legX, legOut,
                    SuitPoseMath.bootSoleXForDesign(design.id),
                    SuitPoseMath.bootSoleZForDesign(design.id),
                    SuitPoseMath.hipXForDesign(design.id),
                    SuitPoseMath.hipYForDesign(design.id),
                    design.scaleWidth, design.scaleHeight, SOLE);
            REL[0] = SOLE[0];
            REL[1] = SOLE[1] - SuitPoseMath.PELVIS_Y;
            REL[2] = SOLE[2];
            SuitPoseMath.rotateWhole(pose.pitch, pose.roll,
                    pose.yawOff, pose.bodyYawRad,
                    REL[0], REL[1], REL[2], WORLD_OFF);
            double ox = pos.x + pose.offsetX + WORLD_OFF[0];
            double oy = pos.y + pose.offsetY
                    + SuitPoseMath.PELVIS_Y + WORLD_OFF[1];
            double oz = pos.z + pose.offsetZ + WORLD_OFF[2];
            SuitPoseMath.bootAxisLocal(side, legX, legOut,
                    design.scaleWidth, design.scaleHeight,
                    AXIS_LOCAL);
            SuitPoseMath.rotateWhole(pose.pitch, pose.roll,
                    pose.yawOff, pose.bodyYawRad,
                    AXIS_LOCAL[0], AXIS_LOCAL[1], AXIS_LOCAL[2],
                    AXIS);
            normalize(AXIS);
            // Align to travel: cruise/boost trail opposite
            // velocity (arrow wake), brake flares forward-
            // down against travel, descend tilts into the
            // drift, hover keeps sole-down. Origin stays
            // the exact sole centre either way.
            if (pose.brakeW > 0.05f && horizVel > 0.08) {
                JetParticleMath.blendAxisToward(AXIS,
                        velX / horizVel * 0.75, -0.65,
                        velZ / horizVel * 0.75,
                        pose.brakeW * 0.55 * Math.min(1.0, horizVel / 0.20), AXIS);
            } else if (horizVel > 0.08) {
                double alignGate = Math.min(1.0,
                        (horizVel - 0.08) / 0.25);
                JetParticleMath.blendAxisToward(AXIS,
                        -velX, -velY, -velZ,
                        JetParticleMath.jetAlignWeight(
                                pose.cruiseW, pose.burnW)
                                * alignGate,
                        AXIS);
            } else if (pose.descendW > 0.05f
                    && horizVel > 0.04) {
                JetParticleMath.blendAxisToward(AXIS,
                        velX / horizVel * 0.35, -1.0,
                        velZ / horizVel * 0.35,
                        pose.descendW * 0.25 * Math.min(1.0, horizVel / 0.16), AXIS);
            }
            Stream s = STREAMS[n++];
            s.ox = ox; s.oy = oy; s.oz = oz;
            s.ax = AXIS[0]; s.ay = AXIS[1]; s.az = AXIS[2];
            s.velX = velX; s.velY = velY; s.velZ = velZ;
            s.length = length;
            s.halfWidth = halfWidth;
            s.intensity = 1f;
            s.thrust = thrust;
            s.blue = blue;
            s.palm = false;
            s.phase = player.getId() * 1.7 + (side < 0 ? 0 : 2.4);
        }

        // --- palm streams: weight is continuous
        // (JetStreamMath.palmWeight): full hover/takeoff,
        // out in cruise, full again in afterburner,
        // partial brake. Anchor + axis come from the
        // posed arm (procedural angles blended toward
        // the owning clip, root pitch/roll applied), so
        // palm jets stay on the gauntlets in EVERY pose
        // instead of the old hardcoded hover spot that
        // detached as soon as the arms swept.
        float palmW = JetStreamMath.palmWeight(pose.cruiseW,
                pose.burnW, pose.brakeW)
                * Math.min(1f, pose.flyBlend * 1.4f);
        double dist = Math.sqrt(distSqr);
        // Distance fade instead of the old 24-block pop.
        palmW *= (float) Math.max(0.0, Math.min(1.0,
                (JetParticleMath.CULL_DIST - dist) / 16.0));
        if (palmW < 0.04f) return n;
        // Procedural arm angles verbatim (dev30, see boots).
        float armX = pose.armRelX;
        float armOut = pose.armOutZ;
        for (int side = -1; side <= 1; side += 2) {
            float sideOut = armOut
                    + (side < 0 ? -pose.roll : pose.roll)
                            * 0.22f;
            SuitPoseMath.palmLocal(side, armX, sideOut,
                    design.scaleWidth, design.scaleHeight,
                    SOLE);
            REL[0] = SOLE[0];
            REL[1] = SOLE[1] - SuitPoseMath.PELVIS_Y;
            REL[2] = SOLE[2];
            SuitPoseMath.rotateWhole(pose.pitch, pose.roll,
                    pose.yawOff, pose.bodyYawRad,
                    REL[0], REL[1], REL[2], WORLD_OFF);
            SuitPoseMath.palmAxisLocal(side, armX, sideOut,
                    design.scaleWidth, design.scaleHeight,
                    AXIS_LOCAL);
            SuitPoseMath.rotateWhole(pose.pitch, pose.roll,
                    pose.yawOff, pose.bodyYawRad,
                    AXIS_LOCAL[0], AXIS_LOCAL[1], AXIS_LOCAL[2],
                    AXIS);
            normalize(AXIS);
            // Same travel alignment as boots: burn palm
            // jets trail opposite velocity along the
            // arrow, brake palms flare forward-down,
            // hover palms push straight down.
            if (pose.brakeW > 0.05f && horizVel > 0.08) {
                JetParticleMath.blendAxisToward(AXIS,
                        velX / horizVel * 0.75, -0.65,
                        velZ / horizVel * 0.75,
                        pose.brakeW * 0.45
                                * Math.min(1.0, horizVel / 0.20),
                        AXIS);
            } else if (horizVel > 0.08) {
                double alignGate = Math.min(1.0,
                        (horizVel - 0.08) / 0.25);
                JetParticleMath.blendAxisToward(AXIS,
                        -velX, -velY, -velZ,
                        JetParticleMath.jetAlignWeight(
                                pose.cruiseW, pose.burnW)
                                * alignGate,
                        AXIS);
            }
            Stream s = STREAMS[n++];
            s.ox = pos.x + pose.offsetX + WORLD_OFF[0];
            s.oy = pos.y + pose.offsetY
                    + SuitPoseMath.PELVIS_Y + WORLD_OFF[1];
            s.oz = pos.z + pose.offsetZ + WORLD_OFF[2];
            s.ax = AXIS[0]; s.ay = AXIS[1]; s.az = AXIS[2];
            s.velX = velX; s.velY = velY; s.velZ = velZ;
            s.length = length * (0.55f + 0.35f * pose.burnW);
            s.halfWidth = halfWidth * 0.72f;
            s.intensity = palmW;
            s.thrust = thrust;
            s.blue = blue;
            s.palm = true;
            s.phase = player.getId() * 1.7
                    + (side < 0 ? 1.2 : 3.6);
        }
        return n;
    }

    public static Stream stream(int i) {
        return STREAMS[i];
    }

    // ---- Rendering (BeamRenderer pattern) ----

    public static void render(
            net.minecraftforge.client.event.RenderLevelStageEvent event) {
        // PARTICLE jets only (owner concept): the jet is
        // SuitFlames particles leaving these anchors.
        // Geometry ribbons/cones are NOT drawn - this
        // class now only computes nozzle streams. The
        // ribbon code below stays unreachable so wiring
        // render() by mistake cannot bring cones back.
        if (true) return;
        if (event.getStage() != net.minecraftforge.client.event
                .RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        double now = level.getGameTime() + partial;

        // Cheap pre-check: any suited flyer at all?
        boolean any = false;
        for (AbstractClientPlayer p : level.players()) {
            var v = SuitClientState.view(p.getId());
            if ((v != null && v.worn && v.flying)
                    || (p == mc.player
                            && ClientData.DATA
                                    .canUseSuitAbilities()
                            && mc.player.getAbilities().flying)) {
                any = true;
                break;
            }
        }
        if (!any) return;

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        try {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false); // test, no write
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(770, 1); // SRC_ALPHA, ONE
            RenderSystem.disableCull();
            RenderSystem.setShaderFogStart(1000f);
            RenderSystem.setShaderFogEnd(2000f);
            RenderSystem.setShader(
                    GameRenderer::getPositionColorShader);
            Tesselator tesselator = Tesselator.getInstance();
            BufferBuilder buffer = tesselator.getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS,
                    DefaultVertexFormat.POSITION_COLOR);
            Matrix4f mat = pose.last().pose();
            int flyers = 0;
            for (AbstractClientPlayer player : level.players()) {
                if (flyers >= MAX_FLYERS) break;
                Vec3 pos = player.getPosition(partial);
                int count = computeStreams(mc, player, pos,
                        partial, cam);
                if (count == 0) continue;
                flyers++;
                boolean far = cam.distanceToSqr(pos)
                        > JetParticleMath.FULL_DIST
                                * JetParticleMath.FULL_DIST;
                for (int i = 0; i < count; i++) {
                    drawStream(buffer, mat, STREAMS[i], cam,
                            now, far);
                }
            }
            tesselator.end();
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            pose.popPose();
        }
    }

    private static void drawStream(BufferBuilder buffer,
            Matrix4f mat, Stream s, Vec3 cam, double now,
            boolean far) {
        // Trailing-camera guard: shorten + fade before the
        // tip can reach the camera and fill the frame.
        double toCamX = cam.x - s.ox;
        double toCamY = cam.y - s.oy;
        double toCamZ = cam.z - s.oz;
        double nozzleDist = Math.sqrt(toCamX * toCamX
                + toCamY * toCamY + toCamZ * toCamZ);
        float fade = JetStreamMath.nearCameraFade(nozzleDist);
        if (fade <= 0.01f) return;
        float flick = JetStreamMath.flicker(now, s.phase);
        float length = JetStreamMath.cameraClampedLength(
                s.length * flick, s.ax, s.ay, s.az,
                toCamX, toCamY, toCamZ);
        if (length < 0.05f) return;
        float halfWidth = s.halfWidth
                * (2f - flick); // inverse: longer = thinner

        // Start buried 0.06 into the nozzle so no gap can
        // open at the sole/palm from any angle.
        double sx = s.ox - s.ax * 0.06;
        double sy = s.oy - s.ay * 0.06;
        double sz = s.oz - s.az * 0.06;
        double ex = s.ox + s.ax * length;
        double ey = s.oy + s.ay * length;
        double ez = s.oz + s.az * length;
        double mx = (sx + ex) * 0.5 - cam.x;
        double my = (sy + ey) * 0.5 - cam.y;
        double mz = (sz + ez) * 0.5 - cam.z;
        // Ribbon 1 faces the camera; ribbon 2 crossed 90
        // degrees for volume / along-stream views.
        double[] side1 = cross(s.ax, s.ay, s.az, mx, my, mz);
        if (lenSqr(side1) < 1e-6) {
            side1 = cross(s.ax, s.ay, s.az, 0, 1, 0);
            if (lenSqr(side1) < 1e-6) {
                side1 = cross(s.ax, s.ay, s.az, 1, 0, 0);
            }
        }
        normalize(side1);
        double[] side2 = cross(s.ax, s.ay, s.az,
                side1[0], side1[1], side1[2]);
        normalize(side2);

        int sheath = s.blue ? BLUE_SHEATH : ORANGE_SHEATH;
        int edge = s.blue ? BLUE_EDGE : ORANGE_EDGE;
        int segments = far ? SEGMENTS_FAR : SEGMENTS;
        float alpha = s.intensity * fade;
        // Sheath first (cyan/orange edge), white core over.
        drawLayer(buffer, mat, sx, sy, sz, ex, ey, ez,
                side1, side2, halfWidth, sheath, edge,
                0.62f * alpha, segments, far);
        double coreLen = length
                * JetStreamMath.CORE_LENGTH_FRACTION;
        drawLayer(buffer, mat, sx, sy, sz,
                s.ox + s.ax * coreLen,
                s.oy + s.ay * coreLen,
                s.oz + s.az * coreLen,
                side1, side2,
                halfWidth * JetStreamMath.CORE_WIDTH_FRACTION,
                CORE, CORE, 0.95f * alpha, segments, far);
    }

    private static void drawLayer(BufferBuilder buffer,
            Matrix4f mat, double sx, double sy, double sz,
            double ex, double ey, double ez,
            double[] side1, double[] side2, float halfWidth,
            int rgb, int edgeRgb, float peakAlpha,
            int segments, boolean far) {
        drawRibbon(buffer, mat, sx, sy, sz, ex, ey, ez,
                side1, halfWidth, rgb, edgeRgb, peakAlpha,
                segments);
        if (!far) {
            // Crossed ribbon at half strength: volume
            // without doubling the centre line side-on.
            drawRibbon(buffer, mat, sx, sy, sz, ex, ey, ez,
                    side2, halfWidth, rgb, edgeRgb,
                    peakAlpha * 0.5f, segments);
        }
    }

    private static void drawRibbon(BufferBuilder buffer,
            Matrix4f mat, double sx, double sy, double sz,
            double ex, double ey, double ez, double[] side,
            float halfWidth, int rgb, int edgeRgb,
            float peakAlpha, int segments) {
        for (int r = 0; r < segments; r++) {
            float s0 = (float) r / segments;
            float s1 = (float) (r + 1) / segments;
            double cx0 = sx + (ex - sx) * s0;
            double cy0 = sy + (ey - sy) * s0;
            double cz0 = sz + (ez - sz) * s0;
            double cx1 = sx + (ex - sx) * s1;
            double cy1 = sy + (ey - sy) * s1;
            double cz1 = sz + (ez - sz) * s1;
            float w0 = halfWidth
                    * JetStreamMath.widthProfile(s0);
            float w1 = halfWidth
                    * JetStreamMath.widthProfile(s1);
            float a0 = peakAlpha
                    * JetStreamMath.alphaProfile(s0);
            float a1 = peakAlpha
                    * JetStreamMath.alphaProfile(s1);
            for (int c = 0; c < COLUMNS.length - 1; c++) {
                float u0 = COLUMNS[c], u1 = COLUMNS[c + 1];
                vertex(buffer, mat, cx0, cy0, cz0, side,
                        u0 * w0, rgb, edgeRgb, u0,
                        a0 * JetStreamMath.crossAlpha(u0));
                vertex(buffer, mat, cx0, cy0, cz0, side,
                        u1 * w0, rgb, edgeRgb, u1,
                        a0 * JetStreamMath.crossAlpha(u1));
                vertex(buffer, mat, cx1, cy1, cz1, side,
                        u1 * w1, rgb, edgeRgb, u1,
                        a1 * JetStreamMath.crossAlpha(u1));
                vertex(buffer, mat, cx1, cy1, cz1, side,
                        u0 * w1, rgb, edgeRgb, u0,
                        a1 * JetStreamMath.crossAlpha(u0));
            }
        }
    }

    /** Colour shifts centre->edge across the width:
     *  sheath rgb at the axis, brighter edge rgb at the
     *  rim, so the cyan edge reads as a rim, not a wash. */
    private static void vertex(BufferBuilder buffer,
            Matrix4f mat, double cx, double cy, double cz,
            double[] side, double offset, int rgb, int edgeRgb,
            float u, float alpha) {
        float mix = Math.abs(u);
        buffer.vertex(mat,
                (float) (cx + side[0] * offset),
                (float) (cy + side[1] * offset),
                (float) (cz + side[2] * offset))
                .color(channel(rgb, edgeRgb, 16, mix),
                        channel(rgb, edgeRgb, 8, mix),
                        channel(rgb, edgeRgb, 0, mix),
                        alpha)
                .endVertex();
    }

    private static float channel(int a, int b, int shift,
                                 float t) {
        float ca = ((a >> shift) & 255) / 255f;
        float cb = ((b >> shift) & 255) / 255f;
        return ca + (cb - ca) * t;
    }

    private static double[] cross(double ax, double ay,
            double az, double bx, double by, double bz) {
        return new double[] {
                ay * bz - az * by,
                az * bx - ax * bz,
                ax * by - ay * bx};
    }

    private static double lenSqr(double[] a) {
        return a[0] * a[0] + a[1] * a[1] + a[2] * a[2];
    }

    private static void normalize(double[] a) {
        double len = Math.sqrt(lenSqr(a));
        if (len < 1e-9) {
            a[0] = 0; a[1] = -1; a[2] = 0;
            return;
        }
        a[0] /= len; a[1] /= len; a[2] /= len;
    }
}
