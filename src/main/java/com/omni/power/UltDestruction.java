package com.omni.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/**
 * Ultimate block destruction (v2.8.0). Owner: "The ultimate
 * should destroy blocks btw like it should feel like yeahh
 * that's a ult".
 *
 * LOGICAL DESTRUCTION (v3.0.0, owner: "Check ALL the ult and
 * make destruction logical by the attack not a hole in
 * middle"). The shape must match the attack's physics - no
 * generic centre crater unless the attack truly explodes or
 * impacts there:
 *  - Inferno Nova: radial blast ellipsoid centred on caster
 *    (it IS an explosion), wider than deep, scorched rim.
 *  - Tempest: small shallow crater at EACH lightning strike
 *    point on the ground surface, nowhere else.
 *  - Void Grasp: shallow impact crater where the thrown
 *    target actually lands/hits.
 *  - Meteor Fist: wide shallow landing crater at impact.
 *  - Sonic Boom: tunnel along the beam path only.
 *  - Absolute Zero: NO centre crater. Holes only where each
 *    ice spike pierces the ground + deep-freeze shattering
 *    of fragile blocks (glass/leaves/plants/dirt/sand) in a
 *    cracked pattern; stone only near spikes. Rest freezes.
 *  - Giant Tree: holes only where trunk/roots burst through
 *    the ground, dirt debris, no explosion.
 * Full table: docs/BALANCE.md.
 *
 * Protections (never destroyed):
 *  - bedrock/barrier/command/structure/jigsaw blocks
 *  - obsidian + crying obsidian, reinforced deepslate
 *  - portals + end portal frames, spawners, ender chests
 *  - anything with a block entity (chests, furnaces, ...)
 *  - unbreakable blocks (hardness < 0), ancient debris,
 *    netherite blocks, beacons and other valuables (deny list)
 * No item drops from destroyed blocks (anti-farm + anti-lag).
 * Hardness-scaled: the centre breaks stone/deepslate/iron,
 * the edge only soft blocks (dirt, sand, leaves, wood...).
 * Respects the mobGriefing gamerule: off = no block damage.
 * Server-authoritative, capped block/particle counts.
 */
public final class UltDestruction {
    private UltDestruction() {}

    // Lazy: keeps maxHardnessAt() pure/unit-testable without
    // bootstrapping Minecraft registries.
    private static Set<Block> deny;
    private static Set<Block> deny() {
        if (deny == null) {
            deny = Set.of(
            Blocks.BEDROCK, Blocks.BARRIER, Blocks.COMMAND_BLOCK,
            Blocks.CHAIN_COMMAND_BLOCK, Blocks.REPEATING_COMMAND_BLOCK,
            Blocks.STRUCTURE_BLOCK, Blocks.JIGSAW, Blocks.END_PORTAL_FRAME,
            Blocks.END_PORTAL, Blocks.NETHER_PORTAL, Blocks.SPAWNER,
            Blocks.REINFORCED_DEEPSLATE, Blocks.OBSIDIAN,
            Blocks.CRYING_OBSIDIAN, Blocks.ANCIENT_DEBRIS,
            Blocks.NETHERITE_BLOCK, Blocks.BEACON, Blocks.CONDUIT,
            Blocks.ENCHANTING_TABLE, Blocks.ENDER_CHEST,
            Blocks.RESPAWN_ANCHOR, Blocks.LODESTONE, Blocks.END_GATEWAY);
        }
        return deny;
    }

    /** Hard cap on blocks broken per ult impact (server safety). */
    public static final int MAX_BLOCKS = 220;

    /**
     * Hardest block breakable at {@code dist} from the centre of
     * an impact of {@code radius}. Centre ~6.5 (iron block 5,
     * deepslate 3, stone 1.5 all break), edge ~0.5 (dirt/sand/
     * leaves only). Pure - unit-tested.
     */
    public static double maxHardnessAt(double dist, double radius) {
        if (radius <= 0) return 0;
        double f = Math.max(0.0, Math.min(1.0, dist / radius));
        return 0.5 + 6.0 * (1.0 - f * f);
    }

    /**
     * Deep-freeze shattering (Absolute Zero): only fragile
     * blocks crack apart from cold alone - glass/leaves/plants
     * (hardness <=0.3) always in pattern, dirt/sand/grass
     * (<=0.65) only in the cracked pattern (seed % 3 == 0) so
     * the ground reads cracked, not deleted. Stone (1.5) never
     * shatters from cold - only spikes pierce it. Pure.
     */
    public static boolean freezeShatters(float hardness, int patternSeed) {
        if (hardness < 0) return false;
        if (hardness <= 0.3f) return Math.floorMod(patternSeed, 2) == 0;
        if (hardness <= 0.65f) return Math.floorMod(patternSeed, 3) == 0;
        return false;
    }

    /** Cracked-pattern seed for a block column. Pure. */
    public static int crackSeed(int x, int z) {
        return x * 31 + z * 17 + x * z;
    }

    /** Is this block protected from ult destruction? Pure-ish. */
    public static boolean isProtected(Block block, float hardness,
                                      boolean hasBlockEntity) {
        return hasBlockEntity || hardness < 0 || deny().contains(block);
    }

    /**
     * Tear a sphere of blocks apart. Returns blocks destroyed.
     * Debris particles use the actual block textures.
     */
    public static int destroySphere(ServerLevel level, Vec3 center,
                                    double radius, int colorRgb) {
        return destroyEllipsoid(level, center, radius, radius,
                colorRgb, true);
    }

    /**
     * Ellipsoid destruction: blast/impact craters are wider
     * than deep (rx > ry), spike/root piercings are narrow.
     * {@code boom=false} = no explosion sound/shake (ice
     * piercing, roots bursting - those are not explosions).
     */
    public static int destroyEllipsoid(ServerLevel level, Vec3 center,
                                       double rx, double ry,
                                       int colorRgb, boolean boom) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return 0;
        }
        int r = (int) Math.ceil(Math.max(rx, ry));
        BlockPos c = BlockPos.containing(center);
        int destroyed = 0;
        int debrisBudget = 260;
        for (int x = -r; x <= r && destroyed < MAX_BLOCKS; x++) {
            for (int y = -r; y <= r && destroyed < MAX_BLOCKS; y++) {
                for (int z = -r; z <= r && destroyed < MAX_BLOCKS; z++) {
                    double f = (x * x + z * z) / (rx * rx)
                            + (y * y) / (ry * ry);
                    if (f > 1.0) continue;
                    BlockPos pos = c.offset(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || !state.getFluidState().isEmpty()) {
                        continue;
                    }
                    float hardness = state.getDestroySpeed(level, pos);
                    if (isProtected(state.getBlock(), hardness,
                            level.getBlockEntity(pos) != null)) {
                        continue;
                    }
                    if (hardness > maxHardnessAt(Math.sqrt(f), 1.0)) continue;
                    if (debrisBudget > 0) {
                        int n = Math.min(3, debrisBudget);
                        debrisBudget -= n;
                        level.sendParticles(
                                new BlockParticleOption(
                                        ParticleTypes.BLOCK, state),
                                pos.getX() + 0.5, pos.getY() + 0.5,
                                pos.getZ() + 0.5, n, 0.35, 0.35, 0.35, 0.12);
                    }
                    level.removeBlock(pos, false);
                    destroyed++;
                }
            }
        }
        if (destroyed > 0 && boom) {
            level.playSound(null, center.x, center.y, center.z,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS,
                    1.4f, 0.75f);
            Fx.burst(level, Fx.dust(colorRgb, 2.0f),
                    center.add(0, 0.6, 0), 40, rx * 0.45, 0.16);
            Fx.shakeNearby(level, center, 18, 1.9f, 5f, 16);
        }
        return destroyed;
    }

    /**
     * Piercing/bursting destruction at discrete points only:
     * ice-spike bases, tree roots/trunk. Each point tears a
     * narrow hole where the thing physically bursts through;
     * between points the ground is untouched. No explosion.
     */
    public static int burstPoints(ServerLevel level, List<Vec3> points,
                                  double rx, double ry, int colorRgb) {
        int total = 0;
        for (Vec3 p : points) {
            total += destroyEllipsoid(level, p, rx, ry, colorRgb, false);
            if (total >= MAX_BLOCKS) break;
        }
        return total;
    }

    /**
     * Absolute Zero deep-freeze shattering: fragile surface
     * blocks in the blizzard disc crack apart in a pattern
     * (see freezeShatters). Stone/wood structures survive the
     * cold; only the spikes pierce them (burstPoints).
     */
    public static int freezeShatter(ServerLevel level, Vec3 center,
                                    double radius) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return 0;
        }
        int r = (int) Math.ceil(radius);
        int destroyed = 0;
        for (int dx = -r; dx <= r && destroyed < 140; dx++) {
            for (int dz = -r; dz <= r && destroyed < 140; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int bx = (int) Math.floor(center.x) + dx;
                int bz = (int) Math.floor(center.z) + dz;
                // Surface block near caster height only.
                for (int y = (int) Math.floor(center.y) + 2;
                     y >= (int) Math.floor(center.y) - 3; y--) {
                    BlockPos pos = new BlockPos(bx, y, bz);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()
                            || !level.getBlockState(pos.above()).isAir()) {
                        continue;
                    }
                    float hardness = state.getDestroySpeed(level, pos);
                    if (!isProtected(state.getBlock(), hardness,
                            level.getBlockEntity(pos) != null)
                            && freezeShatters(hardness, crackSeed(bx, bz))) {
                        level.sendParticles(new BlockParticleOption(
                                        ParticleTypes.BLOCK, state),
                                bx + 0.5, y + 0.6, bz + 0.5, 4,
                                0.35, 0.2, 0.35, 0.08);
                        level.removeBlock(pos, false);
                        destroyed++;
                    }
                    break; // only the surface block of this column
                }
            }
        }
        return destroyed;
    }

    /** Tear a beam-shaped tunnel (Sonic Boom). */
    public static int destroyBeam(ServerLevel level, Vec3 from, Vec3 dir,
                                  double range, double radius, int colorRgb) {
        int total = 0;
        for (double d = 1.5; d <= range && total < MAX_BLOCKS; d += 2.0) {
            total += destroySphere(level, from.add(dir.scale(d)),
                    radius, colorRgb);
        }
        return total;
    }
}
