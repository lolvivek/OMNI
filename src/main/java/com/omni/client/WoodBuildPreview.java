package com.omni.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omni.power.WoodBuild;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ghost preview for Wood Build (v3.3.0): while Wood slot 4
 * is selected, outline where the piece will place - green
 * if every cell is free, red if blocked. Same cells()
 * maths as the server, so preview == placement. CLIENT ONLY.
 */
public final class WoodBuildPreview {
    private WoodBuildPreview() {}

    public static void render(
            net.minecraftforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.minecraftforge.client.event
                .RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var data = ClientData.DATA;
        if (!data.isAwakened() || !data.powerId.equals("wood")) return;
        if (data.selectedSlot != 3) return;
        if (data.masteryLevel("wood") < 60) return;
        Direction facing = Direction.fromYRot(mc.player.getYRot());
        BlockPos origin = mc.player.blockPosition();
        if (data.buildPiece == WoodBuild.SINGLE) {
            // Exact aim-adjacent ghost (matches server cast).
            if (mc.hitResult instanceof net.minecraft.world.phys
                    .BlockHitResult hit
                    && hit.getType() == net.minecraft.world.phys
                            .HitResult.Type.BLOCK) {
                origin = hit.getBlockPos().relative(hit.getDirection());
            } else {
                origin = origin.relative(facing, 2).above(1);
            }
        }
        var cells = WoodBuild.cells(data.buildPiece, origin, facing);
        boolean valid = true;
        for (BlockPos pos : cells) {
            var st = mc.level.getBlockState(pos);
            if (!st.isAir() && !st.canBeReplaced()) {
                valid = false;
                break;
            }
        }
        float r = valid ? 0.25f : 1.0f;
        float g = valid ? 1.0f : 0.25f;
        float b = 0.25f;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        var buffer = mc.renderBuffers().bufferSource();
        var lines = buffer.getBuffer(RenderType.lines());
        if (cells.size() <= 9) {
            for (BlockPos pos : cells) {
                LevelRenderer.renderLineBox(pose, lines,
                        new AABB(pos).inflate(0.002), r, g, b, 0.85f);
            }
        } else {
            // Big pieces (roof/bridge): ONE clean bounding
            // outline + footprint, not a wireframe swarm.
            AABB bounds = null;
            for (BlockPos pos : cells) {
                AABB cell = new AABB(pos);
                bounds = bounds == null ? cell : bounds.minmax(cell);
            }
            if (bounds != null) {
                LevelRenderer.renderLineBox(pose, lines,
                        bounds.inflate(0.01), r, g, b, 0.95f);
                LevelRenderer.renderLineBox(pose, lines,
                        new AABB(bounds.minX, bounds.minY, bounds.minZ,
                                bounds.maxX, bounds.minY + 0.05,
                                bounds.maxZ).inflate(0.01),
                        r, g, b, 0.6f);
            }
        }
        buffer.endBatch(RenderType.lines());
        pose.popPose();
    }
}
