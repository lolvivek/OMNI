package com.omni.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Ember fire interactions (v3.3.0): fire attacks ignite
 * flammable blocks they hit (wood, leaves, wool...), then
 * VANILLA fire spread takes over. Gates, all must pass:
 * mobGriefing gamerule ON, ultDestruction config ON (same
 * server switch as ult terrain damage), outside spawn
 * protection. Blocks with block entities (chests and
 * other containers) are never ignited by us. Fire count
 * per cast is capped - one spark cluster, not a wildfire
 * script. Extinguish lives in EmberHeat.toggle.
 */
public final class EmberFire {
    private EmberFire() {}

    /** Fire cap grows mildly with blast radius. Pure. */
    public static int maxFires(double radius) {
        return Math.max(3, Math.min(16, (int) Math.round(radius * 2.2)));
    }

    /** Server gates for ignition. Pure for tests. */
    public static boolean canIgniteGate(boolean mobGriefing,
                                        boolean configOn,
                                        boolean inSpawnProtection) {
        return mobGriefing && configOn && !inSpawnProtection;
    }

    private static boolean gatesPass(ServerLevel level, Vec3 center) {
        var spawn = level.getSharedSpawnPos();
        return canIgniteGate(
                level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING),
                com.omni.OmniConfig.ultDestruction(),
                com.omni.OmniConfig.inSpawnProtection(center.x, center.z,
                        spawn.getX(), spawn.getZ(),
                        com.omni.OmniConfig.spawnProtection()));
    }

    /**
     * Ignite flammable blocks around a fire-attack impact.
     * Places real fire blocks on faces of flammable blocks
     * (preferring the top face); vanilla spread does the
     * rest. Returns fires placed.
     */
    public static int igniteAround(ServerLevel level, ServerPlayer player,
                                   Vec3 center, double radius) {
        if (!gatesPass(level, center)) return 0;
        int cap = maxFires(radius);
        int placed = 0;
        int r = (int) Math.ceil(radius);
        BlockPos c = BlockPos.containing(center);
        var spawn = level.getSharedSpawnPos();
        for (int x = -r; x <= r && placed < cap; x++) {
            for (int y = -r; y <= r && placed < cap; y++) {
                for (int z = -r; z <= r && placed < cap; z++) {
                    if (x * x + y * y + z * z > radius * radius) continue;
                    BlockPos pos = c.offset(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()
                            || level.getBlockEntity(pos) != null) {
                        continue; // never containers/protected
                    }
                    boolean flammable = state.ignitedByLava()
                            || state.isFlammable(level, pos, Direction.UP)
                            || state.isFlammable(level, pos, Direction.NORTH);
                    if (!flammable) continue;
                    if (com.omni.OmniConfig.inSpawnProtection(
                            pos.getX(), pos.getZ(), spawn.getX(),
                            spawn.getZ(),
                            com.omni.OmniConfig.spawnProtection())) {
                        continue;
                    }
                    // Fire on top face first, then sides.
                    for (Direction dir : new Direction[]{
                            Direction.UP, Direction.NORTH, Direction.SOUTH,
                            Direction.EAST, Direction.WEST}) {
                        BlockPos cell = pos.relative(dir);
                        BlockState cellState = level.getBlockState(cell);
                        if (!cellState.canBeReplaced()
                                || level.getBlockEntity(cell) != null) {
                            continue;
                        }
                        BlockState fire = BaseFireBlock.getState(level, cell);
                        if (fire.canSurvive(level, cell)) {
                            level.setBlock(cell, fire, 11);
                            placed++;
                            break;
                        }
                    }
                }
            }
        }
        return placed;
    }
}
