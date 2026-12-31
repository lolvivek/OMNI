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
 *  - Meteor Fist: MOST destructive ult (v3.2.1, owner):
 *    deep wide impact crater + radial fissure cracks +
 *    delayed outer shockwave ring. Terrain only - its
 *    entity damage was NOT raised to one-shot levels.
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
 * Every destroyed block is recorded for TITANFIST ground
 * repair (GroundRepair.record before each removeBlock):
 * original type comes back, ores/valuables as safe
 * substitutes, containers/bedrock never.
 * Hardness-scaled: the centre breaks stone/deepslate/iron,
 * the edge only soft blocks (dirt, sand, leaves, wood...).
 * Respects the mobGriefing gamerule: off = no block damage.
 * Server-authoritative, capped block/particle counts.
 *
 * PER-MOVE AUDIT (dev12): this class is now also the shared
 * terrain helper for NON-ult moves, so every move's ground
 * effect follows the same gates/protections/repair rules
 * at a smaller scale (ults stay strongest; Meteor Fist's
 * 560 cap is the ceiling, multi-impact ults share ONE
 * total budget per cast - Void Grasp bodies, Tempest
 * strikes, spike/root burst points, beams). Non-ult shapes
 * are surface-only and material-logical: fire ignites +
 * scorches, ice freezes + pierces, lightning scorches its
 * strike/chain points, rock cracks in spokes, roots crack
 * soft ground where they erupt, void/soul wither fragile
 * surface in a cracked pattern. Full per-move table:
 * docs/DESTRUCTION.md. Owner exceptions (full destruction,
 * config+spawn gated but NOT mobGriefing): Thunder Weapon
 * tunnel and Spectral Hands punch/chunk - see those files.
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
    /** Meteor Fist is THE terrain ult: bigger cap, still bounded. */
    public static final int METEOR_MAX_BLOCKS = 560;

    /** Signature destruction shape per ult (v3.2.1). Pure. */
    public record Shape(double rx, double ry, int cap,
                        double hardnessBonus) {}
    public static final Shape INFERNO = new Shape(4.6, 1.7, 220, 1.0);
    public static final Shape TEMPEST_MAIN = new Shape(1.8, 0.9, 90, 0);
    public static final Shape TEMPEST_EXTRA = new Shape(1.0, 0.6, 45, 0);
    public static final Shape VOID_IMPACT = new Shape(3.4, 1.6, 260, 0);
    public static final Shape VOID_MASS = new Shape(4.2, 1.8, 340, 0);
    public static final Shape METEOR = new Shape(6.2, 2.8, 420, 2.5);
    public static final Shape METEOR_RING = new Shape(7.6, 1.1, 140, 0);
    public static final Shape SONIC = new Shape(1.45, 1.45, 220, 0);
    public static final Shape FROST_SPIKE = new Shape(1.0, 1.7, 60, 0);
    public static final Shape WOOD_BURST = new Shape(1.3, 1.4, 80, 0);
    /** Spectral Hammer: wide crater r5 depth2.5 + diamond
     *  sigil diagonal fissures. Total cap 360+~64 fissure
     *  blocks < Meteor Fist 420+140 (rock stays most
     *  destructive). Everything except bedrock/unbreakable
     *  breaks (obsidian too); container contents drop. */
    public static final Shape SPECTRAL = new Shape(5.0, 2.5, 360, 0);
    public static final int SPECTRAL_FISSURE_CAP = 72;
    /** ARCHEART ults (dev12 named shapes, were inline):
     *  Orbital = fire strike crater at aim point, Siege =
     *  slam crater under the suit, Core Beam = tunnel.
     *  All well under Meteor Fist's 560 ceiling. */
    public static final Shape ORBITAL = new Shape(4.2, 1.6, 180, 0.5);
    public static final Shape SIEGE = new Shape(4.6, 1.5, 200, 0.5);
    public static final double CORE_BEAM_RADIUS = 1.0;
    public static final int CORE_BEAM_CAP = 180;
    /** Non-ult Ice Spikes pierce: narrow, hardness-capped
     *  (centre ~3: dirt/wood/stone at the exact spike, not
     *  deepslate/iron), far weaker than the ult ring. */
    public static final Shape ICE_SPIKE_SMALL =
            new Shape(0.7, 1.0, 10, -3.5);
    /** ONE shared terrain budget per multi-impact cast
     *  (dev12: per-body/per-strike caps alone let a mass
     *  Void Grasp crater thousands of blocks). All < 560. */
    public static final int VOID_TOTAL_CAP = 420;
    public static final int TEMPEST_TOTAL_CAP = 320;
    public static final int FROST_BURST_TOTAL_CAP = 120;
    public static final int WOOD_BURST_TOTAL_CAP = 160;
    public static final int ICE_SPIKES_TOTAL_CAP = 70; // 7 x cap10

    /**
     * Radial fissure pattern for Meteor Fist (pure): a cell
     * (dx,dz) cracks if it lies near one of 8 spokes from the
     * centre, outside the crater core, within fissure reach.
     * Deterministic wobble so cracks read jagged, not rulered.
     */
    public static boolean fissureCell(int dx, int dz) {
        double dist = Math.hypot(dx, dz);
        if (dist < 4.5 || dist > 10.5) return false;
        double ang = Math.atan2(dz, dx);
        double spoke = Math.PI / 4.0;
        double off = Math.abs(((ang % spoke) + spoke) % spoke);
        off = Math.min(off, spoke - off); // radians to nearest spoke
        double wobble = 0.10 * Math.sin(dist * 1.7 + dx * 0.6);
        return off * dist < 0.85 + wobble;
    }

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
    /** All ult terrain changes pass this gate. */
    static boolean allowed(ServerLevel level, Vec3 center) {
        return terrainAllowed(level, center);
    }

    /**
     * THE terrain gate (dev12): mobGriefing ON +
     * protection.ultBlockDestruction config ON + centre
     * outside opt-in spawn protection. Every destructive
     * or converting terrain effect (ult or not) checks
     * this, plus allowedAt() per block so a shape centred
     * outside spawn protection cannot eat into it.
     */
    public static boolean terrainAllowed(ServerLevel level,
                                         Vec3 center) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return false;
        }
        if (!com.omni.OmniConfig.ultDestruction()) return false;
        return !inSpawnProtection(level, center.x, center.z);
    }

    /**
     * Owner full-destruction exception gate (Thunder
     * Weapon tunnel, Spectral Hands punch/chunk): config +
     * spawn protection apply, mobGriefing does NOT (owner
     * order, docs/DESTRUCTION.md). Everything else uses
     * terrainAllowed().
     */
    public static boolean fullDestructionAllowed(
            ServerLevel level, Vec3 center) {
        return com.omni.OmniConfig.ultDestruction()
                && !inSpawnProtection(level, center.x, center.z);
    }

    private static boolean inSpawnProtection(ServerLevel level,
                                             double x, double z) {
        var spawn = level.getSharedSpawnPos();
        return com.omni.OmniConfig.inSpawnProtection(x, z,
                spawn.getX(), spawn.getZ(),
                com.omni.OmniConfig.spawnProtection());
    }

    /** Per-block spawn-protection check (shape edges). */
    public static boolean allowedAt(ServerLevel level, BlockPos pos) {
        return !inSpawnProtection(level,
                pos.getX() + 0.5, pos.getZ() + 0.5);
    }

    public static int destroyEllipsoid(ServerLevel level, Vec3 center,
                                       double rx, double ry,
                                       int colorRgb, boolean boom) {
        return destroyEllipsoid(level, center, new Shape(rx, ry,
                MAX_BLOCKS, 0), colorRgb, boom);
    }

    public static int destroyEllipsoid(ServerLevel level, Vec3 center,
                                       Shape shape, int colorRgb,
                                       boolean boom) {
        double rx = shape.rx(), ry = shape.ry();
        if (!allowed(level, center)) return 0;
        int r = (int) Math.ceil(Math.max(rx, ry));
        BlockPos c = BlockPos.containing(center);
        int destroyed = 0;
        int debrisBudget = Math.min(420, shape.cap() * 2);
        for (int x = -r; x <= r && destroyed < shape.cap(); x++) {
            for (int y = -r; y <= r && destroyed < shape.cap(); y++) {
                for (int z = -r; z <= r && destroyed < shape.cap(); z++) {
                    double f = (x * x + z * z) / (rx * rx)
                            + (y * y) / (ry * ry);
                    if (f > 1.0) continue;
                    BlockPos pos = c.offset(x, y, z);
                    if (!allowedAt(level, pos)) continue;
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || !state.getFluidState().isEmpty()) {
                        continue;
                    }
                    float hardness = state.getDestroySpeed(level, pos);
                    if (isProtected(state.getBlock(), hardness,
                            level.getBlockEntity(pos) != null)) {
                        continue;
                    }
                    if (hardness > maxHardnessAt(Math.sqrt(f), 1.0)
                            + shape.hardnessBonus() * (1.0 - f)) continue;
                    if (debrisBudget > 0) {
                        int n = Math.min(3, debrisBudget);
                        debrisBudget -= n;
                        com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), n, 0.35, 0.12);
                    }
                    // TITANFIST repair: remember what was here.
                    GroundRepair.record(level, pos, state);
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
        return burstPoints(level, points,
                new Shape(rx, ry, MAX_BLOCKS, 0), colorRgb);
    }

    public static int burstPoints(ServerLevel level, List<Vec3> points,
                                  Shape shape, int colorRgb) {
        return burstPoints(level, points, shape, colorRgb, MAX_BLOCKS);
    }

    /** Burst points sharing ONE total budget for the cast. */
    public static int burstPoints(ServerLevel level, List<Vec3> points,
                                  Shape shape, int colorRgb,
                                  int totalCap) {
        int total = 0;
        for (Vec3 p : points) {
            int left = totalCap - total;
            if (left <= 0) break;
            total += destroyEllipsoid(level, p, new Shape(shape.rx(),
                    shape.ry(), Math.min(shape.cap(), left),
                    shape.hardnessBonus()), colorRgb, false);
        }
        return total;
    }

    /**
     * Inferno Nova: wide shallow blast BOWL + scorched rim.
     * Exposed NATURAL rim blocks blacken to blackstone /
     * magma in a sparse pattern (dev12: crafted blocks never
     * convert - conversion is unrecorded, so it must not eat
     * a player's build; protected blocks untouched).
     */
    public static int blastBowl(ServerLevel level, Vec3 center) {
        int n = destroyEllipsoid(level, center, INFERNO, 0xFF6A00, true);
        if (n == 0 || !allowed(level, center)) return n;
        int scorched = 0;
        for (int dx = -6; dx <= 6 && scorched < 70; dx++) {
            for (int dz = -6; dz <= 6 && scorched < 70; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < 3.4 || d > 6.2) continue;
                if (Math.floorMod(crackSeed((int) center.x + dx,
                        (int) center.z + dz), 3) != 0) continue;
                for (int y = (int) center.y + 2; y >= (int) center.y - 3; y--) {
                    BlockPos pos = new BlockPos(
                            (int) Math.floor(center.x) + dx, y,
                            (int) Math.floor(center.z) + dz);
                    if (!allowedAt(level, pos)) continue;
                    BlockState st = level.getBlockState(pos);
                    if (st.isAir() || !st.getFluidState().isEmpty()) continue;
                    float h = st.getDestroySpeed(level, pos);
                    if (!isProtected(st.getBlock(), h,
                            level.getBlockEntity(pos) != null) && h <= 3.0f
                            && isScorchableName(blockId(st))
                            && level.getBlockState(pos.above()).isAir()) {
                        level.setBlock(pos, (scorched % 4 == 0
                                ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE)
                                .defaultBlockState(), 3);
                        scorched++;
                    }
                    break;
                }
            }
        }
        return n;
    }

    /**
     * Meteor Fist (Stonefist ult) - the most destructive
     * terrain ult by design: deep crater now, then a delayed
     * outer shockwave ring + 8 radial fissure cracks tearing
     * through the surface. Bounded by METEOR_MAX_BLOCKS total.
     */
    public static int meteorImpact(ServerLevel level, Vec3 center) {
        int n = destroyEllipsoid(level, center, METEOR, 0xB08968, true);
        if (n == 0) return 0;
        Fx.schedule(level, 6, () -> {
            if (!allowed(level, center)) return;
            // Outer ring: only the annulus breaks (soft edge).
            int ring = 0;
            for (int pass = 0; pass < 2; pass++) {
            for (int dx = -11; dx <= 11 && ring < METEOR_RING.cap(); dx++) {
                for (int dz = -11; dz <= 11 && ring < METEOR_RING.cap(); dz++) {
                    double d = Math.hypot(dx, dz);
                    boolean fissure = fissureCell(dx, dz);
                    if (pass == 0 && !fissure) continue; // cracks first
                    if (!fissure && (d < 5.6 || d > 7.6)) continue;
                    int bx = (int) Math.floor(center.x) + dx;
                    int bz = (int) Math.floor(center.z) + dz;
                    for (int y = (int) center.y + 2;
                         y >= (int) center.y - 4 && ring < METEOR_RING.cap(); y--) {
                        BlockPos pos = new BlockPos(bx, y, bz);
                        if (!allowedAt(level, pos)) break;
                        BlockState st = level.getBlockState(pos);
                        if (st.isAir() || !st.getFluidState().isEmpty()) continue;
                        if (!level.getBlockState(pos.above()).isAir()) break;
                        float h = st.getDestroySpeed(level, pos);
                        // Fissures bite deeper/harder than the ring.
                        float limit = fissure ? 3.2f : 1.6f;
                        if (!isProtected(st.getBlock(), h,
                                level.getBlockEntity(pos) != null)
                                && h <= limit) {
                            com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(bx + 0.5, y + 0.6, bz + 0.5), 3, 0.35, 0.1);
                            GroundRepair.record(level, pos, st);
                            level.removeBlock(pos, false);
                            ring++;
                            if (fissure) { // crack goes 2 deep
                                BlockPos below = pos.below();
                                BlockState bs = level.getBlockState(below);
                                float bh = bs.getDestroySpeed(level, below);
                                if (!bs.isAir() && !isProtected(bs.getBlock(),
                                        bh, level.getBlockEntity(below) != null)
                                        && bh <= 3.2f) {
                                    GroundRepair.record(level, below, bs);
                                    level.removeBlock(below, false);
                                    ring++;
                                }
                            }
                        }
                        break;
                    }
                }
            }
            }
            if (ring > 0) {
                level.playSound(null, center.x, center.y, center.z,
                        SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS,
                        1.1f, 0.55f);
                Fx.shakeNearby(level, center, 20, 1.4f, 4f, 14);
            }
        });
        return n;
    }

    /**
     * Absolute Zero deep-freeze shattering: fragile surface
     * blocks in the blizzard disc crack apart in a pattern
     * (see freezeShatters). Stone/wood structures survive the
     * cold; only the spikes pierce them (burstPoints).
     */
    public static int freezeShatter(ServerLevel level, Vec3 center,
                                    double radius) {
        if (!allowed(level, center)) return 0;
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
                    if (!allowedAt(level, pos)) continue;
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()
                            || !level.getBlockState(pos.above()).isAir()) {
                        continue;
                    }
                    float hardness = state.getDestroySpeed(level, pos);
                    if (!isProtected(state.getBlock(), hardness,
                            level.getBlockEntity(pos) != null)
                            && freezeShatters(hardness, crackSeed(bx, bz))) {
                        com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(bx + 0.5, y + 0.6, bz + 0.5), 4, 0.35, 0.08);
                        GroundRepair.record(level, pos, state);
                        level.removeBlock(pos, false);
                        destroyed++;
                    }
                    break; // only the surface block of this column
                }
            }
        }
        return destroyed;
    }

    /** Spectral-only protection: bedrock/unbreakable/portals/
     *  command/spawner/ender chest survive; obsidian and
     *  containers break (contents drop, see spectralImpact). */
    private static boolean spectralProtected(Block block,
                                             float hardness) {
        return hardness < 0 || block == Blocks.BEDROCK
                || block == Blocks.BARRIER
                || block == Blocks.COMMAND_BLOCK
                || block == Blocks.CHAIN_COMMAND_BLOCK
                || block == Blocks.REPEATING_COMMAND_BLOCK
                || block == Blocks.STRUCTURE_BLOCK
                || block == Blocks.JIGSAW
                || block == Blocks.END_PORTAL_FRAME
                || block == Blocks.END_PORTAL
                || block == Blocks.NETHER_PORTAL
                || block == Blocks.END_GATEWAY
                || block == Blocks.SPAWNER
                || block == Blocks.ENDER_CHEST;
    }

    private static boolean spectralBreak(ServerLevel level,
                                         BlockPos pos) {
        if (!allowedAt(level, pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return false;
        }
        float hardness = state.getDestroySpeed(level, pos);
        if (spectralProtected(state.getBlock(), hardness)) return false;
        // Container contents drop (never deleted/duplicated).
        var be = level.getBlockEntity(pos);
        if (be instanceof net.minecraft.world.Container container) {
            net.minecraft.world.Containers.dropContents(
                    level, pos, container);
        }
        com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), 3, 0.35, 0.12);
        // Containers drop contents + are never recorded
        // (block-entity rule in GroundRepair.restoreKind).
        GroundRepair.record(level, pos, state);
        level.removeBlock(pos, false);
        return true;
    }

    /**
     * Spectral Hammer impact: wide crater radius 5, depth
     * 2.5 + diamond-sigil cracks: 4 diagonal fissures length
     * 8 tearing the surface 1-2 deep + shockwave ring/dust.
     * Total blocks < Meteor Fist (rock most destructive).
     */
    public static int spectralImpact(ServerLevel level, Vec3 center) {
        if (!allowed(level, center)) return 0;
        BlockPos c = BlockPos.containing(center);
        int destroyed = 0;
        for (int x = -5; x <= 5 && destroyed < SPECTRAL.cap(); x++) {
            for (int z = -5; z <= 5 && destroyed < SPECTRAL.cap(); z++) {
                double f = (x * x + z * z) / 25.0;
                if (f > 1.0) continue;
                int depth = (int) Math.round(
                        SPECTRAL.ry() * Math.sqrt(1.0 - f));
                for (int y = 1; y >= -depth
                        && destroyed < SPECTRAL.cap(); y--) {
                    if (spectralBreak(level, c.offset(x, y, z))) {
                        destroyed++;
                    }
                }
            }
        }
        // Diamond sigil fissures: 4 diagonals, length 8.
        int fissure = 0;
        int[][] diag = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] d : diag) {
            for (int i = 3; i <= 8 && fissure < SPECTRAL_FISSURE_CAP; i++) {
                int bx = c.getX() + d[0] * i;
                int bz = c.getZ() + d[1] * i;
                for (int y = c.getY() + 2; y >= c.getY() - 4; y--) {
                    BlockPos pos = new BlockPos(bx, y, bz);
                    BlockState st = level.getBlockState(pos);
                    if (st.isAir() || !st.getFluidState().isEmpty()) {
                        continue;
                    }
                    if (!level.getBlockState(pos.above()).isAir()) break;
                    if (spectralBreak(level, pos)) {
                        fissure++;
                        if (spectralBreak(level, pos.below())) fissure++;
                    }
                    break;
                }
            }
        }
        // Debris dust + shockwave.
        Fx.burst(level, Fx.dust(0xC9A7EB, 2.0f),
                center.add(0, 0.8, 0), 46, 3.0, 0.18);
        Fx.expandingRing(level, Fx.dust(0x8B5CF6, 1.8f),
                center.add(0, 0.3, 0), 0.8, 7.5, 16, 1);
        Fx.shakeNearby(level, center, 20, 2.0f, 5f, 16);
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS,
                1.3f, 0.8f);
        return destroyed + fissure;
    }

    /** Tear a beam-shaped tunnel (Sonic Boom). */
    public static int destroyBeam(ServerLevel level, Vec3 from, Vec3 dir,
                                  double range, double radius, int colorRgb) {
        return destroyBeam(level, from, dir, range, radius,
                colorRgb, MAX_BLOCKS);
    }

    /** Beam tunnel with an explicit total budget. */
    public static int destroyBeam(ServerLevel level, Vec3 from, Vec3 dir,
                                  double range, double radius,
                                  int colorRgb, int totalCap) {
        int total = 0;
        for (double d = 1.5; d <= range && total < totalCap; d += 1.4) {
            total += destroyEllipsoid(level, from.add(dir.scale(d)),
                    new Shape(radius, radius,
                            Math.min(60, totalCap - total), 0),
                    colorRgb, false);
        }
        return total;
    }

    // --------------------------------------------------
    // Non-ult surface effects (dev12). All surface-only
    // (top exposed block of each column near the centre
    // height), gated, protected-block safe, capped, and
    // every removed block is GroundRepair-recorded.
    // Conversions (scorch/freeze) are not recorded, same
    // rule as the Inferno scorch rim.
    // --------------------------------------------------

    /**
     * Pure: does surface column (dx,dz) crack?
     * spokes > 0: radial spoke pattern (rock slam / siege
     * fissures) - centre + cells near a spoke line.
     * spokes == 0: cracked-disc pattern (roots bursting,
     * void/soul wither, missile dent) - deterministic
     * seed pattern, denser near the centre, never a
     * solid deleted disc.
     */
    public static boolean surfaceCrackCell(int dx, int dz,
                                           double radius,
                                           int spokes) {
        double dist = Math.hypot(dx, dz);
        if (dist > radius) return false;
        if (dist < 0.5) return true;
        if (spokes > 0) {
            double ang = Math.atan2(dz, dx);
            double spoke = Math.PI * 2.0 / spokes;
            double off = Math.abs(((ang % spoke) + spoke) % spoke);
            off = Math.min(off, spoke - off);
            return off * dist < 0.75;
        }
        int seed = crackSeed(dx, dz);
        // Inner half cracks denser than the rim.
        return dist <= radius * 0.55
                ? Math.floorMod(seed, 2) == 0
                : Math.floorMod(seed, 3) == 0;
    }

    /** Exposed surface block of a column near centreY. */
    private static BlockPos surfacePos(ServerLevel level, int x,
                                       int z, double centerY) {
        for (int y = (int) Math.floor(centerY) + 2;
             y >= (int) Math.floor(centerY) - 3; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty()) {
                continue;
            }
            return level.getBlockState(pos.above()).isAir()
                    ? pos : null;
        }
        return null;
    }

    /**
     * Crack the surface in a logical pattern: only blocks
     * at/under {@code maxHardness} break (soft ground for
     * roots/withering, stone for a boulder/missile dent),
     * protected/BE/bedrock never, no drops, repair-tracked.
     */
    public static int crackSurface(ServerLevel level, Vec3 center,
                                   double radius, int cap,
                                   float maxHardness, int spokes,
                                   int colorRgb) {
        if (!terrainAllowed(level, center)) return 0;
        int r = (int) Math.ceil(radius);
        int cx = (int) Math.floor(center.x);
        int cz = (int) Math.floor(center.z);
        int destroyed = 0;
        for (int dx = -r; dx <= r && destroyed < cap; dx++) {
            for (int dz = -r; dz <= r && destroyed < cap; dz++) {
                if (!surfaceCrackCell(dx, dz, radius, spokes)) {
                    continue;
                }
                BlockPos pos = surfacePos(level, cx + dx, cz + dz,
                        center.y);
                if (pos == null || !allowedAt(level, pos)) continue;
                BlockState state = level.getBlockState(pos);
                float hardness = state.getDestroySpeed(level, pos);
                if (hardness < 0 || hardness > maxHardness
                        || isProtected(state.getBlock(), hardness,
                                level.getBlockEntity(pos) != null)) {
                    continue;
                }
                com.omni.power.Fx.burst(level, net.minecraft.core.particles.ParticleTypes.CLOUD, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5), 3, 0.35, 0.08);
                GroundRepair.record(level, pos, state);
                level.removeBlock(pos, false);
                destroyed++;
            }
        }
        if (destroyed > 0) {
            Fx.burst(level, Fx.dust(colorRgb, 1.4f),
                    center.add(0, 0.3, 0),
                    Math.min(24, destroyed * 2), radius * 0.4, 0.08);
        }
        return destroyed;
    }

    /** Pure: natural ground a scorch may convert. Crafted
     *  blocks (planks, bricks, wool...) never convert. */
    public static boolean isScorchableName(String id) {
        if (id == null) return false;
        return switch (id) {
            case "minecraft:grass_block", "minecraft:dirt",
                 "minecraft:coarse_dirt", "minecraft:podzol",
                 "minecraft:mycelium", "minecraft:sand",
                 "minecraft:red_sand", "minecraft:gravel",
                 "minecraft:stone", "minecraft:deepslate",
                 "minecraft:netherrack", "minecraft:end_stone",
                 "minecraft:snow_block", "minecraft:moss_block",
                 "minecraft:mud", "minecraft:clay",
                 "minecraft:soul_sand", "minecraft:soul_soil" ->
                    true;
            default -> false;
        };
    }

    private static String blockId(BlockState state) {
        var key = net.minecraftforge.registries.ForgeRegistries
                .BLOCKS.getKey(state.getBlock());
        return key == null ? null : key.toString();
    }

    /**
     * Scorch exposed natural surface in a cracked pattern
     * (lightning strike/chain points, orbital rim, soul
     * wither): sand/red sand vitrifies to glass, other
     * natural ground blackens to {@code scorchBlock}
     * (blackstone for fire/lightning, soul soil for soul).
     * Conversion only - nothing is deleted, crafted blocks
     * and protected blocks are untouched.
     */
    public static int scorchSurface(ServerLevel level, Vec3 center,
                                    double radius, int cap,
                                    Block scorchBlock) {
        if (!terrainAllowed(level, center)) return 0;
        int r = (int) Math.ceil(radius);
        int cx = (int) Math.floor(center.x);
        int cz = (int) Math.floor(center.z);
        int scorched = 0;
        for (int dx = -r; dx <= r && scorched < cap; dx++) {
            for (int dz = -r; dz <= r && scorched < cap; dz++) {
                if (!surfaceCrackCell(dx, dz, radius, 0)) continue;
                BlockPos pos = surfacePos(level, cx + dx, cz + dz,
                        center.y);
                if (pos == null || !allowedAt(level, pos)) continue;
                BlockState state = level.getBlockState(pos);
                String id = blockId(state);
                if (!isScorchableName(id)
                        || level.getBlockEntity(pos) != null) {
                    continue;
                }
                Block out = ("minecraft:sand".equals(id)
                        || "minecraft:red_sand".equals(id))
                        ? Blocks.GLASS : scorchBlock;
                if (state.is(out)) continue;
                level.setBlock(pos, out.defaultBlockState(), 3);
                scorched++;
            }
        }
        return scorched;
    }

    /** Lightning scorch at a strike/chain point (small). */
    public static int lightningScorch(ServerLevel level, Vec3 point,
                                      int cap) {
        return scorchSurface(level, point, 1.6, cap,
                Blocks.BLACKSTONE);
    }

    /**
     * Freeze exposed surface: still water surface -> ice,
     * solid ground -> snow layer on top. Gated (dev12:
     * Absolute Zero freezeGround bypassed every gate),
     * protected blocks untouched, capped. Ice/snow left
     * behind is harmless and meltable/minable.
     */
    public static int freezeSurface(ServerLevel level, Vec3 center,
                                    double radius, int cap) {
        if (!terrainAllowed(level, center)) return 0;
        int r = (int) Math.ceil(radius);
        int cx = (int) Math.floor(center.x);
        int cz = (int) Math.floor(center.z);
        int changed = 0;
        for (int dx = -r; dx <= r && changed < cap; dx++) {
            for (int dz = -r; dz <= r && changed < cap; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int x = cx + dx, z = cz + dz;
                // Water surface first (surfacePos skips fluids).
                BlockPos water = null;
                for (int y = (int) Math.floor(center.y) + 2;
                     y >= (int) Math.floor(center.y) - 3; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (level.getBlockState(pos).is(Blocks.WATER)
                            && level.getBlockState(pos.above())
                                    .isAir()) {
                        water = pos;
                        break;
                    }
                    if (!level.getBlockState(pos).isAir()) break;
                }
                if (water != null) {
                    if (!allowedAt(level, water)) continue;
                    level.setBlock(water,
                            Blocks.ICE.defaultBlockState(), 3);
                    changed++;
                    continue;
                }
                BlockPos top = surfacePos(level, x, z, center.y);
                if (top == null || !allowedAt(level, top)) continue;
                BlockState state = level.getBlockState(top);
                if (state.is(Blocks.ICE) || state.is(Blocks.SNOW)
                        || isProtected(state.getBlock(),
                                state.getDestroySpeed(level, top),
                                level.getBlockEntity(top) != null)) {
                    continue;
                }
                level.setBlock(top.above(),
                        Blocks.SNOW.defaultBlockState(), 3);
                changed++;
            }
        }
        return changed;
    }
}
