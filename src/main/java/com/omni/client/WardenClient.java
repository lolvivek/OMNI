package com.omni.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.omni.power.SculkSense;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client Warden form state + WARDEN VISION. CLIENT ONLY.
 * - Tracks which players render as Wardens (FormPacket).
 * - v2.3.0: the warden is BLIND - heavy black overlay, Blindness.
 * - v2.4.0 WARDEN VISION = ONLY vibration lighting (concept
 *   inspired by vibration-vision addons, original code):
 *   NO entity outlines, NO direction arrows. You see vibrations:
 *   your footsteps light the blocks around your path, moving
 *   mobs/players light the blocks around them (even behind a
 *   wall - that's how you locate them), and tapping sneak fires
 *   a Sonic Pulse wave that lights the whole area. Lit blocks
 *   are translucent teal surfaces + edges that fade. A subtle
 *   heartbeat pulse backs it up so a still player isn't stuck
 *   in total black. ALL client-only: throttled cached scan,
 *   capped counts, zero server cost.
 */
public final class WardenClient {
    private WardenClient() {}

    private static final Set<Integer> IN_FORM = new HashSet<>();

    /** One cached block: pos, floor-top flag, exposed-face mask. */
    private record SenseBlock(BlockPos pos, boolean floor, int faceMask) {}
    private static final List<SenseBlock> SENSE_BLOCKS = new ArrayList<>();
    private static BlockPos lastScanPos = null;
    private static int lastScanTick = -100;
    private static int pulseStartTick = 0;
    private static boolean wasInForm = false;

    /** One vibration event lighting blocks around a point. */
    private record Vibration(Vec3 pos, int startTick, double radius,
                             double strength) {}
    private static final List<Vibration> VIBRATIONS = new ArrayList<>();
    private static Vec3 lastPlayerPos = null;
    private static int lastWalkTick = -100;
    private static final Map<Integer, Vec3> lastEntityPos = new HashMap<>();
    private static final Map<Integer, Integer> lastEntityVibeTick =
            new HashMap<>();
    private static boolean sneakWasDown = false;
    private static int sonicReadyTick = 0;

    public static void update(int entityId, boolean form) {
        if (form) IN_FORM.add(entityId);
        else IN_FORM.remove(entityId);
    }

    public static boolean inForm(int entityId) {
        return IN_FORM.contains(entityId);
    }

    public static boolean localInForm() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && IN_FORM.contains(mc.player.getId());
    }

    private static void addVibration(Vec3 pos, int nowTick, double radius,
                                     double strength) {
        VIBRATIONS.add(new Vibration(pos, nowTick, radius, strength));
        while (VIBRATIONS.size() > SculkSense.MAX_VIBRATIONS)
            VIBRATIONS.remove(0);
    }

    /** Called every client tick from ClientSetup. */
    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            IN_FORM.clear();
            resetSense();
            return;
        }
        if (!localInForm()) {
            resetSense();
            wasInForm = false;
            return;
        }
        int nowTick = (int) mc.level.getGameTime();
        if (!wasInForm) { // just transformed: pulse immediately
            wasInForm = true;
            pulseStartTick = nowTick;
            lastScanTick = -100;
            lastPlayerPos = mc.player.position();
            addVibration(mc.player.position(), nowTick,
                    SculkSense.SONIC_RADIUS, 1.0);
        }
        // Subtle heartbeat backing pulse + sound.
        if (nowTick - pulseStartTick >= SculkSense.PULSE_PERIOD_TICKS) {
            pulseStartTick = nowTick;
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(),
                    mc.player.getZ(), SoundEvents.WARDEN_HEARTBEAT,
                    SoundSource.PLAYERS, 0.55f, 1.0f, false);
        }
        // SONIC PULSE: tap sneak in form (3s cooldown, free).
        boolean sneakDown = mc.options.keyShift.isDown();
        if (sneakDown && !sneakWasDown && nowTick >= sonicReadyTick
                && mc.screen == null) {
            sonicReadyTick = nowTick + SculkSense.SONIC_COOLDOWN_TICKS;
            addVibration(mc.player.position().add(0, 0.5, 0), nowTick,
                    SculkSense.SONIC_RADIUS, 1.0);
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(),
                    mc.player.getZ(), SoundEvents.WARDEN_SONIC_BOOM,
                    SoundSource.PLAYERS, 0.45f, 1.15f, false);
        }
        sneakWasDown = sneakDown;
        // YOUR footsteps light your path.
        Vec3 me = mc.player.position();
        if (lastPlayerPos != null && nowTick - lastWalkTick >= 3) {
            double moved = Math.hypot(me.x - lastPlayerPos.x,
                    me.z - lastPlayerPos.z);
            if (moved > 0.12 && mc.player.onGround()) {
                lastWalkTick = nowTick;
                addVibration(me, nowTick, SculkSense.WALK_RADIUS, 1.0);
            }
            lastPlayerPos = me;
        } else if (lastPlayerPos == null) {
            lastPlayerPos = me;
        }
        // MOVING mobs/players light blocks around THEM (checked
        // every 5 ticks, throttled per entity) - behind a wall
        // you see the lit patch move, not an outline.
        if (nowTick % 5 == 0) {
            for (LivingEntity e : mc.level.getEntitiesOfClass(
                    LivingEntity.class,
                    mc.player.getBoundingBox()
                            .inflate(SculkSense.ENTITY_RANGE),
                    e -> e != mc.player && e.isAlive())) {
                Vec3 prev = lastEntityPos.put(e.getId(), e.position());
                if (prev == null) continue;
                double moved = e.position().distanceTo(prev);
                int last = lastEntityVibeTick.getOrDefault(e.getId(), -100);
                if (moved > 0.06 && nowTick - last >= 8) {
                    lastEntityVibeTick.put(e.getId(), nowTick);
                    addVibration(e.position(), nowTick,
                            SculkSense.MOB_RADIUS, 1.0);
                }
            }
            // Forget far/gone entities so the maps stay tiny.
            if (lastEntityPos.size() > 128) {
                lastEntityPos.clear();
                lastEntityVibeTick.clear();
            }
        }
        // Prune dead vibrations (~2.5s life).
        VIBRATIONS.removeIf(v -> nowTick - v.startTick() > 50);
        // Throttled block scan: every 15 ticks, or after moving 2+.
        BlockPos here = mc.player.blockPosition();
        if (nowTick - lastScanTick >= 15 || lastScanPos == null
                || here.distSqr(lastScanPos) > 4) {
            lastScanTick = nowTick;
            lastScanPos = here;
            scanSenseBlocks(mc);
        }
    }

    private static void resetSense() {
        SENSE_BLOCKS.clear();
        VIBRATIONS.clear();
        lastEntityPos.clear();
        lastEntityVibeTick.clear();
        lastScanPos = null;
        lastPlayerPos = null;
        sneakWasDown = false;
    }

    /**
     * Cache nearby exposed solid blocks + which faces are exposed
     * (for lit-surface quads). Radius = Sonic Pulse reach.
     * Nearest-first cap. Client only, throttled - no server cost.
     */
    private static void scanSenseBlocks(Minecraft mc) {
        SENSE_BLOCKS.clear();
        BlockPos centre = mc.player.blockPosition();
        int r = (int) SculkSense.SONIC_RADIUS;
        List<SenseBlock> found = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++)
        for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dz * dz > r * r) continue;
            for (int dy = -5; dy <= 7; dy++) {
                pos.set(centre.getX() + dx, centre.getY() + dy,
                        centre.getZ() + dz);
                BlockState state = mc.level.getBlockState(pos);
                if (state.isAir()) continue;
                if (state.getCollisionShape(mc.level, pos).isEmpty())
                    continue;
                int mask = 0;
                boolean floorTop = false;
                for (Direction dir : Direction.values()) {
                    BlockPos n = pos.relative(dir);
                    BlockState ns = mc.level.getBlockState(n);
                    if (ns.isAir() || ns.getCollisionShape(
                            mc.level, n).isEmpty()) {
                        mask |= 1 << dir.ordinal();
                        if (dir == Direction.UP) floorTop = true;
                    }
                }
                if (mask != 0) found.add(new SenseBlock(pos.immutable(),
                        floorTop && pos.getY() <= centre.getY(), mask));
            }
        }
        Vec3 eye = mc.player.position();
        found.sort(Comparator.comparingDouble(b ->
                b.pos().distToCenterSqr(eye.x, eye.y, eye.z)));
        for (SenseBlock b : found) {
            if (SENSE_BLOCKS.size() >= SculkSense.MAX_BLOCKS) break;
            SENSE_BLOCKS.add(b);
        }
    }

    /** Lighting alpha for one block right now (0 = dark). */
    private static float litAlpha(BlockPos bp, Vec3 me, double nowTickD,
                                  double pulseAge) {
        double dist = Math.sqrt(bp.distToCenterSqr(me.x, me.y, me.z));
        // Subtle heartbeat backing so stillness isn't total black.
        float alpha = SculkSense.blockAlpha(dist, pulseAge) * 0.55f;
        Vec3 centre = Vec3.atCenterOf(bp);
        for (Vibration v : VIBRATIONS) {
            double d = centre.distanceTo(v.pos());
            float a = SculkSense.vibrationAlpha(d,
                    nowTickD - v.startTick(), v.radius(), v.strength());
            if (a > alpha) alpha = a;
            if (alpha >= 0.99f) break;
        }
        return alpha;
    }

    /**
     * Warden vision render: ONLY vibration-lit blocks (translucent
     * teal surfaces + edges) in the darkness. No entity outlines.
     * Depth test off + fog exempt so lit blocks read through the
     * blindness black, including a mob's lit patch behind a wall.
     */
    public static void renderSenses(
            net.minecraftforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.minecraftforge.client.event
                .RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !localInForm()) return;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        RenderSystem.disableDepthTest();
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1000f);
        RenderSystem.setShaderFogEnd(2000f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        double nowTickD = mc.level.getGameTime() + event.getPartialTick();
        double pulseAge = nowTickD - pulseStartTick;
        Vec3 me = mc.player.position();

        // Pass 1: lit SURFACES (translucent teal quads on exposed
        // faces) - this is the readable "blocks light up" look.
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_COLOR);
        Matrix4f mat = pose.last().pose();
        List<Object[]> lit = new ArrayList<>(); // {block, alpha}
        for (SenseBlock b : SENSE_BLOCKS) {
            float alpha = litAlpha(b.pos(), me, nowTickD, pulseAge);
            if (alpha < 0.04f) continue;
            lit.add(new Object[]{b, alpha});
            float r = b.floor() ? 0.04f : 0.07f;
            float g = b.floor() ? 0.50f : 0.85f;
            float bl = b.floor() ? 0.70f : 0.78f;
            float faceAlpha = Math.min(0.72f, alpha * 0.72f);
            for (Direction dir : Direction.values()) {
                if ((b.faceMask() & (1 << dir.ordinal())) == 0) continue;
                drawFace(buffer, mat, b.pos(), dir, r, g, bl, faceAlpha);
            }
        }
        tesselator.end();

        // Pass 2: brighter edges over the lit surfaces.
        RenderSystem.lineWidth(2.0f);
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        buffer.begin(VertexFormat.Mode.LINES,
                DefaultVertexFormat.POSITION_COLOR_NORMAL);
        for (Object[] entry : lit) {
            SenseBlock b = (SenseBlock) entry[0];
            float alpha = (Float) entry[1];
            float r = b.floor() ? 0.05f : 0.10f;
            float g = b.floor() ? 0.60f : 0.98f;
            float bl = b.floor() ? 0.80f : 0.88f;
            LevelRenderer.renderLineBox(pose, buffer,
                    new AABB(b.pos()).inflate(0.002), r, g, bl,
                    Math.min(1f, alpha));
        }
        // Sonic Pulse / heartbeat expanding rings at your feet.
        drawRing(buffer, mat, me, SculkSense.pulseRadius(pulseAge),
                (float) Math.max(0, 0.35 * (1 - pulseAge
                        / (SculkSense.PULSE_TRAVEL_TICKS + 6.0))));
        for (Vibration v : VIBRATIONS) {
            if (v.radius() < SculkSense.SONIC_RADIUS - 0.1) continue;
            double age = nowTickD - v.startTick();
            if (age > 16) continue;
            double ringR = v.radius() * Math.min(1, age / 10.0);
            drawRing(buffer, mat, v.pos(), ringR,
                    (float) (0.8 * (1 - age / 16.0)));
        }
        tesselator.end();

        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
        RenderSystem.lineWidth(1f);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static void drawRing(BufferBuilder buffer, Matrix4f mat,
                                 Vec3 centre, double ringR, float alpha) {
        if (ringR <= 0.3 || alpha <= 0.01f) return;
        double ry = centre.y + 0.12;
        int seg = 56;
        for (int i = 0; i < seg; i++) {
            double a1 = i * Math.PI * 2 / seg;
            double a2 = (i + 1) * Math.PI * 2 / seg;
            buffer.vertex(mat, (float) (centre.x + Math.cos(a1) * ringR),
                    (float) ry, (float) (centre.z + Math.sin(a1) * ringR))
                    .color(0.10f, 0.95f, 0.85f, alpha)
                    .normal(0, 1, 0).endVertex();
            buffer.vertex(mat, (float) (centre.x + Math.cos(a2) * ringR),
                    (float) ry, (float) (centre.z + Math.sin(a2) * ringR))
                    .color(0.10f, 0.95f, 0.85f, alpha)
                    .normal(0, 1, 0).endVertex();
        }
    }

    /** One exposed block face as a quad, nudged outward a hair. */
    private static void drawFace(BufferBuilder buffer, Matrix4f mat,
                                 BlockPos p, Direction dir,
                                 float r, float g, float b, float a) {
        float x0 = p.getX(), y0 = p.getY(), z0 = p.getZ();
        float x1 = x0 + 1, y1 = y0 + 1, z1 = z0 + 1;
        float e = 0.01f;
        float[][] c = switch (dir) {
            case UP -> new float[][]{{x0, y1 + e, z0}, {x1, y1 + e, z0},
                    {x1, y1 + e, z1}, {x0, y1 + e, z1}};
            case DOWN -> new float[][]{{x0, y0 - e, z1}, {x1, y0 - e, z1},
                    {x1, y0 - e, z0}, {x0, y0 - e, z0}};
            case NORTH -> new float[][]{{x1, y0, z0 - e}, {x0, y0, z0 - e},
                    {x0, y1, z0 - e}, {x1, y1, z0 - e}};
            case SOUTH -> new float[][]{{x0, y0, z1 + e}, {x1, y0, z1 + e},
                    {x1, y1, z1 + e}, {x0, y1, z1 + e}};
            case WEST -> new float[][]{{x0 - e, y0, z0}, {x0 - e, y0, z1},
                    {x0 - e, y1, z1}, {x0 - e, y1, z0}};
            case EAST -> new float[][]{{x1 + e, y0, z1}, {x1 + e, y0, z0},
                    {x1 + e, y1, z0}, {x1 + e, y1, z1}};
        };
        for (float[] v : c)
            buffer.vertex(mat, v[0], v[1], v[2]).color(r, g, b, a)
                    .endVertex();
    }
}
