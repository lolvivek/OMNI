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
     * dev44 owner rule: the AIMED target/block must burn.
     * Entity: 8s fire (unless fire-immune). Block: real
     * fire placed on the aimed block - flammable neighbour
     * first, else on top of / against the solid aimed
     * block itself, so a direct hit on wood, leaves, wool
     * or plain stone all visibly burn. Same server gates
     * as igniteAround (mobGriefing + config + spawn
     * protection); containers never ignited.
     * @return true when something is burning.
     */
    public static boolean igniteAimed(ServerLevel level,
            ServerPlayer player, Vec3 pos,
            net.minecraft.world.entity.Entity hit) {
        if (hit instanceof net.minecraft.world.entity.LivingEntity le
                && le.isAlive() && !le.fireImmune()) {
            le.setSecondsOnFire(8);
            return true;
        }
        if (!gatesPass(level, pos)) return false;
        var spawn = level.getSharedSpawnPos();
        BlockPos c = BlockPos.containing(pos);
        // Search the impact cell + neighbours, nearest first.
        java.util.List<BlockPos> cells = new java.util.ArrayList<>();
        for (int x = -1; x <= 1; x++)
            for (int y = -1; y <= 1; y++)
                for (int z = -1; z <= 1; z++)
                    cells.add(c.offset(x, y, z));
        cells.sort(java.util.Comparator.comparingDouble(
                p -> p.getCenter().distanceToSqr(pos)));
        for (BlockPos cell : cells) {
            if (com.omni.OmniConfig.inSpawnProtection(
                    cell.getX(), cell.getZ(), spawn.getX(),
                    spawn.getZ(),
                    com.omni.OmniConfig.spawnProtection())) {
                continue;
            }
            if (level.getBlockEntity(cell) != null) continue;
            BlockState state = level.getBlockState(cell);
            if (state.isAir()) continue;
            boolean flammable = state.ignitedByLava()
                    || state.isFlammable(level, cell, Direction.UP)
                    || state.isFlammable(level, cell, Direction.NORTH);
            // Fire cells to try: top, then the face toward
            // the caster, then sides. Flammable blocks get
            // every face; a solid non-flammable aimed block
            // still gets top fire (vanilla-supported).
            java.util.List<Direction> dirs = new java.util.ArrayList<>(
                    java.util.List.of(Direction.UP, Direction.NORTH,
                            Direction.SOUTH, Direction.EAST,
                            Direction.WEST));
            if (!flammable && !state.isSolidRender(level, cell)) {
                continue;
            }
            for (Direction dir : dirs) {
                BlockPos fireCell = cell.relative(dir);
                BlockState cellState = level.getBlockState(fireCell);
                if (!cellState.canBeReplaced()
                        || level.getBlockEntity(fireCell) != null) {
                    continue;
                }
                BlockState fire = BaseFireBlock.getState(level, fireCell);
                if (fire.canSurvive(level, fireCell)) {
                    level.setBlock(fireCell, fire, 11);
                    return true;
                }
            }
            if (flammable) {
                // Aimed flammable with every face blocked:
                // keep searching neighbours for a fire cell.
                continue;
            }
        }
        return false;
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
