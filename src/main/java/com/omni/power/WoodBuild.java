package com.omni.power;

import com.omni.registry.ModSounds;

import com.omni.capability.OmniCapability;
import com.omni.event.OmniLogic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Wood Build (v3.6.0 permanent structures): DOUBLE-SNEAK
 * (tap-tap within 0.6s, v3.6.4 - the ONLY way to change
 * piece; double-tap cast was removed, owner) cycles 10
 * pieces - Block, Wall, Ramp, Floor, Roof (pyramid),
 * Stairs, Door wall (real opening oak door), Window wall,
 * Pillar, Bridge plank. Single cast places IMMEDIATELY,
 * no delay window. Sneak+cast also places (holding sneak
 * never cycles - only two short taps do). Ghost preview
 * (WoodBuildPreview) uses the same layout() maths.
 *
 * PERMANENT: no despawn timer, no restore-originals. Real
 * blocks with normal break HP. Placement only into
 * air/replaceable cells (never overwrites, bedrock safe).
 * Owner cap (config building.woodBuildCap, default 256
 * pieces): at cap, placement is refused with a message -
 * oldest is NEVER auto-removed. Sneak+attack your own piece
 * dismantles it for a partial stamina refund. Ownership is
 * stored per-player in OmniData.buildPieces (survives
 * restart/logout) - that list IS the ownership record: a
 * piece belongs to exactly the player whose data holds its
 * entry, so clearNearby() can only ever touch the caller's
 * own structures, never natural blocks or other players'.
 * K menu (HEARTWOOD only): "Clear my builds" button removes
 * own pieces within CLEAR_RADIUS, two-click confirm on the
 * client, everything re-validated server-side.
 * Stamina per piece by size (COSTS); ability base cost 4 is
 * adjusted up/down to the piece cost, refunded on cycle/
 * blocked/cap so only placed pieces cost.
 */
public final class WoodBuild {
    private WoodBuild() {}

    public static final int SINGLE = 0, WALL = 1, RAMP = 2,
            FLOOR = 3, ROOF = 4, STAIRS = 5, DOOR = 6,
            WINDOW = 7, PILLAR = 8, BRIDGE = 9;
    public static final String[] NAMES = {"Block", "Wall", "Ramp",
            "Floor", "Roof", "Stairs", "Door", "Window", "Pillar",
            "Bridge"};
    /** Stamina per piece by size (roof is 35 blocks). */
    public static final float[] COSTS =
            {1f, 4f, 5f, 4f, 12f, 3f, 5f, 5f, 2f, 5f};
    public static final float COST = 4f; // ability base cost
    public static final int COOLDOWN_TICKS = 7; // 0.35s repeat
    public static final int DEFAULT_CAP = 256;
    /** K-menu clear radius (blocks, 3D, player to nearest
     *  cell of the piece; a piece with any cell inside is
     *  removed whole). Fixed server-side, never client-sent. */
    public static final double CLEAR_RADIUS = 32.0;
    /** Min ticks between clear requests (packet spam guard). */
    public static final int CLEAR_COOLDOWN_TICKS = 20;

    private static final Map<UUID, Long> LAST_BUILD = new HashMap<>();
    private static final Map<UUID, Long> LAST_CLEAR = new HashMap<>();

    /** Cycle to the next piece (DOUBLE-SNEAK only, v3.6.4).
     *  Changing piece never places and costs no stamina.
     *  HUD name + ghost preview read the synced buildPiece,
     *  so both update on the same sync. */
    public static void cyclePiece(ServerPlayer player) {
        int[] next = {WALL};
        OmniCapability.get(player).ifPresent(d -> {
            d.buildPiece = cycle(d.buildPiece);
            next[0] = d.buildPiece;
        });
        player.displayClientMessage(Component.literal(
                "Wood Build: " + NAMES[next[0]] + " ("
                + (int) costOf(next[0]) + " stamina)"
                + "  tap = place, double-sneak = change piece")
                .withStyle(ChatFormatting.GREEN), true);
        AbilityUtil.sound(player, SoundEvents.WOOD_PLACE, 0.7f, 1.3f);
        OmniLogic.sync(player);
    }

    public static int cycle(int piece) {
        return Math.floorMod(piece + 1, NAMES.length);
    }

    public static float costOf(int piece) {
        return COSTS[Math.floorMod(piece, NAMES.length)];
    }

    /** One placed cell: position + exact block state. */
    public record Cell(BlockPos pos, BlockState state) {}

    /** Full layout of a piece (shared client preview + server). */
    public static List<Cell> layout(int piece, BlockPos feet,
                                    Direction facing) {
        Direction side = facing.getClockWise();
        List<Cell> out = new ArrayList<>();
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, facing);
        switch (piece) {
            case SINGLE -> {
                // Exact aim-adjacent cell: cast()/preview pass
                // the target position as "feet" for this piece.
                out.add(new Cell(feet, planks));
            }
            case WALL, DOOR, WINDOW -> {
                BlockPos o = feet.relative(facing, 3);
                for (int h = 0; h < 3; h++) {
                    for (int w = -1; w <= 1; w++) {
                        BlockPos pos = o.relative(side, w).above(h);
                        BlockState state = planks;
                        if (piece == DOOR && w == 0 && h < 2) {
                            state = Blocks.OAK_DOOR.defaultBlockState()
                                    .setValue(DoorBlock.FACING, facing)
                                    .setValue(DoorBlock.HALF, h == 0
                                            ? DoubleBlockHalf.LOWER
                                            : DoubleBlockHalf.UPPER);
                        } else if (piece == WINDOW && h == 1) {
                            if (w == 0) {
                                state = Blocks.GLASS.defaultBlockState();
                            } else {
                                state = Blocks.GLASS_PANE
                                        .defaultBlockState();
                                if (facing.getAxis()
                                        == Direction.Axis.Z) {
                                    state = state
                                            .setValue(BlockStateProperties.EAST, true)
                                            .setValue(BlockStateProperties.WEST, true);
                                } else {
                                    state = state
                                            .setValue(BlockStateProperties.NORTH, true)
                                            .setValue(BlockStateProperties.SOUTH, true);
                                }
                            }
                        }
                        out.add(new Cell(pos, state));
                    }
                }
            }
            case FLOOR -> {
                BlockPos o = feet.relative(facing, 2);
                for (int a = -1; a <= 1; a++)
                    for (int w = -1; w <= 1; w++)
                        out.add(new Cell(o.relative(facing, a)
                                .relative(side, w), planks));
            }
            case RAMP -> {
                BlockPos o = feet.relative(facing, 2);
                for (int i = 0; i < 4; i++)
                    for (int w = -1; w <= 1; w++)
                        out.add(new Cell(o.relative(facing, i)
                                .relative(side, w).above(i), stairs));
            }
            case STAIRS -> {
                BlockPos o = feet.relative(facing, 2);
                for (int i = 0; i < 4; i++)
                    out.add(new Cell(o.relative(facing, i).above(i),
                            stairs));
            }
            case ROOF -> {
                // Pyramid roof centred 3 ahead, base one block
                // above wall height: 5x5, 3x3, 1 (log cap).
                BlockPos o = feet.relative(facing, 3).above(3);
                for (int layer = 0; layer < 3; layer++) {
                    int r = 2 - layer;
                    for (int a = -r; a <= r; a++)
                        for (int w = -r; w <= r; w++) {
                            BlockState state = layer == 2
                                    ? Blocks.OAK_LOG.defaultBlockState()
                                    : planks;
                            out.add(new Cell(o.relative(facing, a)
                                    .relative(side, w).above(layer),
                                    state));
                        }
                }
            }
            case PILLAR -> {
                BlockPos o = feet.relative(facing, 2);
                for (int h = 0; h < 4; h++)
                    out.add(new Cell(o.above(h),
                            Blocks.OAK_LOG.defaultBlockState()));
            }
            case BRIDGE -> {
                BlockPos o = feet.relative(facing, 1);
                for (int i = 0; i < 6; i++)
                    for (int w = 0; w <= 1; w++)
                        out.add(new Cell(o.relative(facing, i)
                                .relative(side, w), planks));
            }
            default -> { }
        }
        return out;
    }

    /** Preview cells (positions only). */
    public static List<BlockPos> cells(int piece, BlockPos feet,
                                       Direction facing) {
        List<BlockPos> out = new ArrayList<>();
        for (Cell c : layout(piece, feet, facing)) out.add(c.pos());
        return out;
    }

    private static void refund(ServerPlayer player, float amount) {
        OmniCapability.get(player).ifPresent(d ->
                d.stamina = Math.min(d.maxStamina(),
                        d.stamina + amount));
    }

    private static String entry(ServerPlayer player, BlockPos feet,
                                int piece, Direction facing) {
        return player.level().dimension().location() + "|"
                + feet.getX() + "|" + feet.getY() + "|" + feet.getZ()
                + "|" + piece + "|" + facing.getName();
    }

    /** One ownership entry parsed from OmniData.buildPieces
     *  ("dim|x|y|z|piece|facing"). Null if malformed. Pure. */
    public record OwnedPiece(String dim, BlockPos feet,
                             int piece, Direction facing) {}

    public static OwnedPiece parseEntry(String entry) {
        if (entry == null) return null;
        String[] p = entry.split("\\|");
        if (p.length != 6) return null;
        try {
            Direction facing = Direction.byName(p[5]);
            int piece = Integer.parseInt(p[4]);
            if (facing == null || piece < 0
                    || piece >= NAMES.length) return null;
            return new OwnedPiece(p[0], new BlockPos(
                    Integer.parseInt(p[1]),
                    Integer.parseInt(p[2]),
                    Integer.parseInt(p[3])), piece, facing);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Cell positions of a piece, geometry ONLY (no block
     *  states): mirrors layout() exactly - keep the two in
     *  sync. Used for radius checks, including the K-menu
     *  count label every render frame, so it must stay
     *  allocation-light and registry-free. Pure, tested. */
    public static List<BlockPos> cellPositions(int piece,
            BlockPos feet, Direction facing) {
        Direction side = facing.getClockWise();
        List<BlockPos> out = new ArrayList<>();
        switch (piece) {
            case SINGLE -> out.add(feet);
            case WALL, DOOR, WINDOW -> {
                BlockPos o = feet.relative(facing, 3);
                for (int h = 0; h < 3; h++)
                    for (int w = -1; w <= 1; w++)
                        out.add(o.relative(side, w).above(h));
            }
            case FLOOR -> {
                BlockPos o = feet.relative(facing, 2);
                for (int a = -1; a <= 1; a++)
                    for (int w = -1; w <= 1; w++)
                        out.add(o.relative(facing, a)
                                .relative(side, w));
            }
            case RAMP -> {
                BlockPos o = feet.relative(facing, 2);
                for (int i = 0; i < 4; i++)
                    for (int w = -1; w <= 1; w++)
                        out.add(o.relative(facing, i)
                                .relative(side, w).above(i));
            }
            case STAIRS -> {
                BlockPos o = feet.relative(facing, 2);
                for (int i = 0; i < 4; i++)
                    out.add(o.relative(facing, i).above(i));
            }
            case ROOF -> {
                BlockPos o = feet.relative(facing, 3).above(3);
                for (int layer = 0; layer < 3; layer++) {
                    int r = 2 - layer;
                    for (int a = -r; a <= r; a++)
                        for (int w = -r; w <= r; w++)
                            out.add(o.relative(facing, a)
                                    .relative(side, w).above(layer));
                }
            }
            case PILLAR -> {
                BlockPos o = feet.relative(facing, 2);
                for (int h = 0; h < 4; h++) out.add(o.above(h));
            }
            case BRIDGE -> {
                BlockPos o = feet.relative(facing, 1);
                for (int i = 0; i < 6; i++)
                    for (int w = 0; w <= 1; w++)
                        out.add(o.relative(facing, i)
                                .relative(side, w));
            }
            default -> { }
        }
        return out;
    }

    /** Is any cell of this owned piece within radius of
     *  centre (same dimension only)? Pure, unit-tested;
     *  shared by the K-menu count label and the server. */
    public static boolean isNearby(OwnedPiece owned, String dim,
                                   Vec3 centre, double radius) {
        if (owned == null || !owned.dim().equals(dim)) return false;
        double r2 = radius * radius;
        for (BlockPos pos : cellPositions(owned.piece(),
                owned.feet(), owned.facing())) {
            if (pos.getCenter().distanceToSqr(centre) <= r2) {
                return true;
            }
        }
        return false;
    }

    /** Own pieces within CLEAR_RADIUS (K-menu label count). */
    public static int countNearby(java.util.List<String> entries,
                                  String dim, Vec3 centre) {
        int n = 0;
        for (String e : entries) {
            if (isNearby(parseEntry(e), dim, centre,
                    CLEAR_RADIUS)) n++;
        }
        return n;
    }

    /** Cast entry (base stamina already paid): places the
     *  current piece IMMEDIATELY (v3.6.4 - no double-tap
     *  delay window; double-sneak changes the piece). */
    public static void cast(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        float paid = OmniLogic.lastPaidCost;
        int[] pieceBox = {WALL};
        OmniCapability.get(player)
                .ifPresent(d -> pieceBox[0] = d.buildPiece);
        int piece = pieceBox[0];
        Direction facing = Direction.fromYRot(player.getYRot());
        BlockPos feet = player.blockPosition();
        if (piece == SINGLE) {
            // Exact aim: adjacent cell of the block you look
            // at (range 6); miss = block in front at eye level.
            Vec3 eye = player.getEyePosition();
            var hit = level.clip(new net.minecraft.world.level
                    .ClipContext(eye, eye.add(
                            player.getLookAngle().scale(6)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE,
                    player));
            feet = hit.getType()
                    == net.minecraft.world.phys.HitResult.Type.BLOCK
                    ? hit.getBlockPos().relative(hit.getDirection())
                    : feet.relative(facing, 2).above(1);
        }
        place(player, level, paid, piece, feet, facing);
    }

    /** Place the piece now (single cast, no delay). */
    private static void place(ServerPlayer player, ServerLevel level,
                              float paid, int piece, BlockPos feet,
                              Direction facing) {
        long now = level.getGameTime();
        if (now - LAST_BUILD.getOrDefault(player.getUUID(), -100L)
                < COOLDOWN_TICKS) {
            refund(player, paid);
            return;
        }
        // Owner cap: refuse, never auto-remove oldest.
        int[] owned = {0};
        OmniCapability.get(player)
                .ifPresent(d -> owned[0] = d.buildPieces.size());
        int cap = com.omni.OmniConfig.woodBuildCap();
        if (owned[0] >= cap) {
            refund(player, paid);
            player.displayClientMessage(Component.literal(
                    "Wood Build cap reached (" + owned[0] + "/" + cap
                    + " pieces) - sneak+attack your own piece to"
                    + " dismantle it first")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        // Piece-size stamina: top up or refund the difference.
        float cost = costOf(piece);
        if (cost > paid) {
            boolean[] ok = {false};
            OmniCapability.get(player).ifPresent(d -> {
                if (d.stamina >= cost - paid) {
                    d.stamina -= cost - paid;
                    ok[0] = true;
                }
            });
            if (!ok[0]) {
                refund(player, paid);
                player.displayClientMessage(Component.literal(
                        NAMES[piece] + " needs " + (int) cost
                        + " stamina").withStyle(ChatFormatting.YELLOW),
                        true);
                return;
            }
        }
        List<Cell> layout = layout(piece, feet, facing);
        // All-or-nothing: air/replaceable only (bedrock and
        // every real block are safe, permanent placement).
        for (Cell cell : layout) {
            BlockState st = level.getBlockState(cell.pos());
            if (!st.isAir() && !st.canBeReplaced()) {
                // Total deducted = max(paid, cost) after the
                // top-up above; refund all of it (dev34).
                refund(player, Math.max(paid, cost));
                player.displayClientMessage(Component.literal(
                        "Blocked - cannot place " + NAMES[piece]
                        + " there").withStyle(ChatFormatting.YELLOW),
                        true);
                AbilityUtil.sound(player,
                        ModSounds.POWER_DENY.get(), 0.6f, 0.6f);
                return;
            }
        }
        if (cost < paid) refund(player, paid - cost);
        LAST_BUILD.put(player.getUUID(), now);
        // Register ownership BEFORE staging cells, and each
        // staged cell re-checks the entry still exists, so
        // dismantle/clear inside the staging window cannot
        // leave orphan unowned blocks (dev34 audit).
        String entry = entry(player, feet, piece, facing);
        OmniCapability.get(player).ifPresent(d ->
                d.buildPieces.add(entry));
        for (int i = 0; i < layout.size(); i++) {
            Cell cell = layout.get(i);
            Fx.schedule(level, i / 6, () -> {
                boolean[] stillOwned = {false};
                OmniCapability.get(player).ifPresent(d ->
                        stillOwned[0] = d.buildPieces.contains(entry));
                if (!stillOwned[0]) return;
                BlockState cur = level.getBlockState(cell.pos());
                if (cur.isAir() || cur.canBeReplaced()) {
                    level.setBlock(cell.pos(), cell.state(), 3);
                    Fx.burst(level, Fx.dust(0xC8A165, 1.1f),
                            cell.pos().getCenter(), 2, 0.3, 0.04);
                }
            });
        }
        AbilityUtil.sound(player, SoundEvents.WOOD_PLACE, 1.0f, 0.95f);
        OmniLogic.sync(player);
    }

    /**
     * Sneak+attack own piece: remove it (only cells still
     * holding our block type), partial stamina refund.
     * Returns true if a piece was dismantled.
     */
    public static boolean dismantle(ServerPlayer player, BlockPos hit) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        String dim = level.dimension().location().toString();
        boolean[] done = {false};
        OmniCapability.get(player).ifPresent(d -> {
            for (int i = 0; i < d.buildPieces.size(); i++) {
                String[] p = d.buildPieces.get(i).split("\\|");
                if (p.length != 6 || !p[0].equals(dim)) continue;
                try {
                    BlockPos feet = new BlockPos(
                            Integer.parseInt(p[1]),
                            Integer.parseInt(p[2]),
                            Integer.parseInt(p[3]));
                    int piece = Integer.parseInt(p[4]);
                    Direction facing = Direction.byName(p[5]);
                    if (facing == null) continue;
                    List<Cell> layout = layout(piece, feet, facing);
                    boolean contains = false;
                    for (Cell c : layout) {
                        if (c.pos().equals(hit)) { contains = true; break; }
                    }
                    if (!contains) continue;
                    int removedCells = 0;
                    for (Cell c : layout) {
                        BlockState cur = level.getBlockState(c.pos());
                        if (cur.getBlock() == c.state().getBlock()) {
                            level.setBlock(c.pos(),
                                    Blocks.AIR.defaultBlockState(), 3);
                            removedCells++;
                        }
                    }
                    d.buildPieces.remove(i);
                    // Refund scales with cells actually still
                    // there: mining the piece first then
                    // dismantling pays ~nothing (dev34).
                    float back = layout.isEmpty() ? 0f
                            : costOf(piece) / 2f * removedCells
                                    / layout.size();
                    d.stamina = Math.min(d.maxStamina(),
                            d.stamina + back);
                    player.displayClientMessage(Component.literal(
                            "Dismantled " + NAMES[piece] + " (+"
                            + String.format("%.0f", back) + " stamina, "
                            + d.buildPieces.size() + "/"
                            + com.omni.OmniConfig.woodBuildCap()
                            + " pieces)").withStyle(ChatFormatting.GREEN),
                            true);
                    AbilityUtil.sound(player, SoundEvents.WOOD_BREAK,
                            1.0f, 0.9f);
                    done[0] = true;
                    break;
                } catch (NumberFormatException ignored) { }
            }
        });
        if (done[0]) OmniLogic.sync(player);
        return done[0];
    }

    /**
     * K-menu "Clear my builds" (HEARTWOOD only, owner
     * 2026-12-26): remove the CALLER'S OWN Wood Build
     * pieces with any cell within CLEAR_RADIUS, whole
     * piece at a time. Server-validated end to end: power
     * must be wood, radius is fixed here (the packet carries
     * no values), and only entries in the caller's own
     * OmniData.buildPieces are candidates - other players'
     * pieces live in their data and natural blocks have no
     * entry, so neither can ever be touched. Inside a piece
     * only cells still holding the placed block type are
     * removed (same rule as dismantle; a cell the owner
     * replaced with something else is left alone). Half
     * stamina refund per piece, same as dismantle. Low
     * particles: one small puff per piece, capped.
     * Returns pieces removed.
     */
    public static int clearNearby(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return 0;
        boolean[] heartwood = {false};
        OmniCapability.get(player).ifPresent(d ->
                heartwood[0] = "wood".equals(d.powerId));
        if (!heartwood[0] || !player.isAlive()) return 0;
        long now = level.getGameTime();
        if (now - LAST_CLEAR.getOrDefault(player.getUUID(), -100L)
                < CLEAR_COOLDOWN_TICKS) return 0;
        LAST_CLEAR.put(player.getUUID(), now);
        String dim = level.dimension().location().toString();
        Vec3 centre = player.position().add(0, 1.0, 0);
        int[] removed = {0};
        int[] blocks = {0};
        float[] refund = {0f};
        OmniCapability.get(player).ifPresent(d -> {
            var it = d.buildPieces.iterator();
            while (it.hasNext()) {
                OwnedPiece owned = parseEntry(it.next());
                if (!isNearby(owned, dim, centre,
                        CLEAR_RADIUS)) continue;
                var cells = layout(owned.piece(), owned.feet(),
                        owned.facing());
                int removedCells = 0;
                for (Cell c : cells) {
                    BlockState cur = level.getBlockState(c.pos());
                    if (cur.getBlock() == c.state().getBlock()) {
                        level.setBlock(c.pos(),
                                Blocks.AIR.defaultBlockState(), 3);
                        blocks[0]++;
                        removedCells++;
                    }
                }
                it.remove();
                removed[0]++;
                if (!cells.isEmpty()) {
                    refund[0] += costOf(owned.piece()) / 2f
                            * removedCells / cells.size();
                }
                if (removed[0] <= 12) {
                    Fx.burst(level, Fx.dust(0xC8A165, 1.0f),
                            owned.feet().getCenter(), 3, 0.4, 0.04);
                }
            }
            if (removed[0] > 0) {
                d.stamina = Math.min(d.maxStamina(),
                        d.stamina + refund[0]);
            }
        });
        if (removed[0] == 0) {
            player.displayClientMessage(Component.literal(
                    "No Wood Build pieces of yours within "
                    + (int) CLEAR_RADIUS + " blocks")
                    .withStyle(ChatFormatting.YELLOW), true);
        } else {
            AbilityUtil.sound(player, SoundEvents.WOOD_BREAK,
                    1.0f, 0.9f);
            player.displayClientMessage(Component.literal(
                    "Removed " + removed[0] + " of your Wood Build"
                    + " pieces (" + blocks[0] + " blocks) within "
                    + (int) CLEAR_RADIUS + " blocks, +"
                    + String.format("%.0f", refund[0]) + " stamina")
                    .withStyle(ChatFormatting.GREEN), true);
            OmniLogic.sync(player);
        }
        return removed[0];
    }

    /** Logout/death: clear repeat timers only (pieces permanent). */
    public static void forget(ServerPlayer player) {
        LAST_BUILD.remove(player.getUUID());
        LAST_CLEAR.remove(player.getUUID());
    }
}
