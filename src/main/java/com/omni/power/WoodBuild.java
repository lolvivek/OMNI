package com.omni.power;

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
 * Wood Build (v3.6.0 permanent structures): DOUBLE-TAP cast
 * (within 0.35s) cycles 9 pieces - Wall, Ramp,
 * Floor, Roof (pyramid), Stairs, Door wall (real opening oak
 * door), Window wall, Pillar, Bridge plank. Single tap
 * places after the 0.35s window (second tap = cycle only,
 * nothing placed, stamina refunded). Sneak+cast places too
 * (sneak is free for variants, no longer cycles). Ghost preview
 * (WoodBuildPreview) uses the same layout() maths.
 *
 * PERMANENT: no despawn timer, no restore-originals. Real
 * blocks with normal break HP. Placement only into
 * air/replaceable cells (never overwrites, bedrock safe).
 * Owner cap (config building.woodBuildCap, default 256
 * pieces): at cap, placement is refused with a message -
 * oldest is NEVER auto-removed. Sneak+attack your own piece
 * dismantles it for a partial stamina refund. Ownership is
 * stored in OmniData.buildPieces (survives restart/logout).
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

    private static final Map<UUID, Long> LAST_BUILD = new HashMap<>();
    /** Double-tap window: 7 ticks = 0.35s. */
    public static final int DOUBLE_TAP_TICKS = 7;
    private record Pending(long deadline, float paid, int piece,
                           BlockPos feet, Direction facing) {}
    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    /** Second tap inside the window? (OmniLogic intercepts
     *  before cast lockout/cooldown so it costs nothing.) */
    public static boolean hasPending(ServerPlayer player) {
        Pending pend = PENDING.get(player.getUUID());
        return pend != null
                && player.level().getGameTime() <= pend.deadline();
    }

    /** Second tap: cycle piece ONLY - cancel the pending
     *  placement, refund its stamina, place nothing. */
    public static void cycleOnly(ServerPlayer player) {
        Pending pend = PENDING.remove(player.getUUID());
        if (pend == null) return;
        refund(player, pend.paid());
        int[] next = {WALL};
        OmniCapability.get(player).ifPresent(d -> {
            d.buildPiece = cycle(d.buildPiece);
            next[0] = d.buildPiece;
        });
        player.displayClientMessage(Component.literal(
                "Wood Build: " + NAMES[next[0]] + " ("
                + (int) costOf(next[0]) + " stamina)"
                + "  tap = place, double-tap = change piece")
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

    /** Cast entry (base stamina already paid). First tap
     *  starts the double-tap window: placement happens after
     *  0.35s unless a second tap cycles instead (cycleOnly).
     *  Sneak+cast places normally (no cycle). */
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
        BlockPos placeAt = feet;
        Pending pend = new Pending(
                level.getGameTime() + DOUBLE_TAP_TICKS,
                paid, piece, placeAt, facing);
        PENDING.put(player.getUUID(), pend);
        Fx.schedule(level, DOUBLE_TAP_TICKS, () -> {
            // Only place if this exact pending tap survived
            // (a second tap removes/replaces it = cycle only).
            if (PENDING.get(player.getUUID()) != pend) return;
            PENDING.remove(player.getUUID());
            if (!player.isAlive()) { refund(player, paid); return; }
            place(player, level, paid, piece, placeAt, facing);
        });
    }

    /** Place the piece (window expired, single tap). */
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
                refund(player, cost);
                player.displayClientMessage(Component.literal(
                        "Blocked - cannot place " + NAMES[piece]
                        + " there").withStyle(ChatFormatting.YELLOW),
                        true);
                AbilityUtil.sound(player,
                        SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.6f);
                return;
            }
        }
        if (cost < paid) refund(player, paid - cost);
        LAST_BUILD.put(player.getUUID(), now);
        // Instant build with a fast grow sweep (staged cells).
        for (int i = 0; i < layout.size(); i++) {
            Cell cell = layout.get(i);
            Fx.schedule(level, i / 6, () -> {
                BlockState cur = level.getBlockState(cell.pos());
                if (cur.isAir() || cur.canBeReplaced()) {
                    level.setBlock(cell.pos(), cell.state(), 3);
                    Fx.burst(level, Fx.dust(0xC8A165, 1.1f),
                            cell.pos().getCenter(), 2, 0.3, 0.04);
                }
            });
        }
        AbilityUtil.sound(player, SoundEvents.WOOD_PLACE, 1.0f, 0.95f);
        OmniCapability.get(player).ifPresent(d ->
                d.buildPieces.add(entry(player, feet, piece, facing)));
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
                    for (Cell c : layout) {
                        BlockState cur = level.getBlockState(c.pos());
                        if (cur.getBlock() == c.state().getBlock()) {
                            level.setBlock(c.pos(),
                                    Blocks.AIR.defaultBlockState(), 3);
                        }
                    }
                    d.buildPieces.remove(i);
                    float back = costOf(piece) / 2f;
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

    /** Logout/death: clear repeat timer only (pieces permanent). */
    public static void forget(ServerPlayer player) {
        LAST_BUILD.remove(player.getUUID());
        Pending pend = PENDING.remove(player.getUUID());
        if (pend != null) refund(player, pend.paid());
    }
}
