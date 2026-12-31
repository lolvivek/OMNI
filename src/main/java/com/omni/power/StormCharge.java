package com.omni.power;

import com.omni.registry.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Storm redstone connection (v3.0.0, owner design - NOT the
 * old "stand next to it" version):
 *
 *   Sneak + right-click (empty hand) a redstone dust /
 *   component -> a powered CONNECTION opens over that whole
 *   1 chunk (16x16 around the clicked block's chunk, a few
 *   blocks above/below the clicked height). Every redstone
 *   component in the chunk is powered at strength 15.
 *   Double-sneak (sneak twice quickly) stops the connection.
 *   One connection per player; clicking again moves it.
 *
 * How it works honestly: invisible StormChargeBlocks (signal
 * 15, no collision, no item) are placed in an air cell next
 * to each component found by a throttled chunk scan (every
 * 20 ticks, only while connected). Removing them on
 * disconnect drops the power. TNT in the chunk WILL ignite -
 * that is the fun/danger of feeding it electricity.
 */
public final class StormCharge {
    private StormCharge() {}

    /** Pure: signal strength the connection emits. */
    public static int signalStrength() { return 15; }

    /** Pure: chunk-aligned min coordinate for a block coord. */
    public static int chunkMin(int coord) {
        return Math.floorDiv(coord, 16) * 16;
    }

    /** Scan height band around the clicked block. */
    public static final int SCAN_BELOW = 6;
    public static final int SCAN_ABOVE = 10;
    /** Hard cap on invisible charge blocks per connection. */
    public static final int MAX_CHARGE_BLOCKS = 160;

    private static final class Connection {
        final ServerLevel level;
        final BlockPos source;
        final Set<BlockPos> placed = new HashSet<>();
        Connection(ServerLevel level, BlockPos source) {
            this.level = level;
            this.source = source;
        }
    }

    private static final Map<UUID, Connection> CONNECTIONS =
            new HashMap<>();

    public static boolean isConnected(ServerPlayer player) {
        return CONNECTIONS.containsKey(player.getUUID());
    }

    /** Is any TEMPEST redstone connection powering this
     *  chunk? Suit thunder-charging checks this 1x/second
     *  per suited player; the connection map is tiny
     *  (one per connected TEMPEST player), so the scan is
     *  a handful of comparisons, never a world scan. */
    public static boolean hasConnectionInChunk(
            net.minecraft.server.level.ServerLevel level,
            int chunkX, int chunkZ) {
        for (Connection conn : CONNECTIONS.values()) {
            if (conn.level == level
                    && (conn.source.getX() >> 4) == chunkX
                    && (conn.source.getZ() >> 4) == chunkZ) {
                return true;
            }
        }
        return false;
    }

    /** Blocks the connection can power (and you can click). */
    public static boolean isPowerable(BlockState state) {
        Block b = state.getBlock();
        return b instanceof RedStoneWireBlock
                || b instanceof RedstoneLampBlock
                || b instanceof PistonBaseBlock
                || b instanceof DoorBlock
                || b instanceof TrapDoorBlock
                || b instanceof DispenserBlock   // + dropper
                || b instanceof HopperBlock
                || b instanceof NoteBlock
                || b instanceof BellBlock
                || b instanceof PoweredRailBlock // + activator
                || b instanceof TntBlock;
    }

    /** Sneak+right-click: open/move the connection here. */
    public static void connect(ServerPlayer player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level)) return;
        clear(player); // one connection at a time
        Connection conn = new Connection(level, pos.immutable());
        CONNECTIONS.put(player.getUUID(), conn);
        rescan(conn);
        spark(level, conn.source, true);
        player.displayClientMessage(Component.literal(
                "⚡ Redstone connection ON (1 chunk) - "
                        + "double-sneak to stop")
                .withStyle(net.minecraft.ChatFormatting.AQUA), true);
    }

    /** Double-sneak: stop the connection, power drops. */
    public static void disconnect(ServerPlayer player) {
        if (!isConnected(player)) return;
        clear(player);
        AbilityUtil.sound(player, ModSounds.POWER_DENY.get(),
                0.4f, 1.3f);
        player.displayClientMessage(Component.literal(
                "⚡ Redstone connection OFF")
                .withStyle(net.minecraft.ChatFormatting.GRAY), true);
    }

    /** Silent cleanup (logout/death/power change/move). */
    public static void clear(ServerPlayer player) {
        Connection conn = CONNECTIONS.remove(player.getUUID());
        if (conn == null) return;
        for (BlockPos pos : conn.placed) {
            if (conn.level.getBlockState(pos)
                    .is(com.omni.OmniMod.STORM_CHARGE.get())) {
                conn.level.setBlock(pos,
                        Blocks.AIR.defaultBlockState(), 3);
            }
        }
        conn.placed.clear();
    }

    /**
     * While connected: throttled rescan (new components in the
     * chunk get powered, removed ones lose their charge block)
     * + occasional small spark at the source. Called every
     * 20 ticks from ModEvents, staggered per player.
     */
    public static void tick(ServerPlayer player) {
        Connection conn = CONNECTIONS.get(player.getUUID());
        if (conn == null) return;
        rescan(conn);
        spark(conn.level, conn.source, false);
    }

    private static void rescan(Connection conn) {
        ServerLevel level = conn.level;
        int minX = chunkMin(conn.source.getX());
        int minZ = chunkMin(conn.source.getZ());
        int minY = conn.source.getY() - SCAN_BELOW;
        int maxY = conn.source.getY() + SCAN_ABOVE;
        Set<BlockPos> desired = new HashSet<>();
        BlockPos.MutableBlockPos cursor =
                new BlockPos.MutableBlockPos();
        for (int x = minX; x < minX + 16
                && desired.size() < MAX_CHARGE_BLOCKS; x++) {
            for (int z = minZ; z < minZ + 16
                    && desired.size() < MAX_CHARGE_BLOCKS; z++) {
                for (int y = minY; y <= maxY; y++) {
                    cursor.set(x, y, z);
                    if (!isPowerable(level.getBlockState(cursor))) {
                        continue;
                    }
                    BlockPos spot = chargeSpot(level, cursor);
                    if (spot != null) desired.add(spot);
                    if (desired.size() >= MAX_CHARGE_BLOCKS) break;
                }
            }
        }
        // Remove charge blocks no longer needed.
        for (BlockPos pos : new HashSet<>(conn.placed)) {
            if (!desired.contains(pos)) {
                if (level.getBlockState(pos)
                        .is(com.omni.OmniMod.STORM_CHARGE.get())) {
                    level.setBlock(pos,
                            Blocks.AIR.defaultBlockState(), 3);
                }
                conn.placed.remove(pos);
            }
        }
        // Place new ones (air only, never eat a real block).
        for (BlockPos pos : desired) {
            if (conn.placed.contains(pos)) continue;
            if (level.getBlockState(pos).isAir()) {
                level.setBlock(pos, com.omni.OmniMod.STORM_CHARGE
                        .get().defaultBlockState(), 3);
                conn.placed.add(pos);
            }
        }
    }

    /**
     * Air cell next to a component for its charge block.
     * Sides first (dust only reads horizontal neighbours),
     * then above/below. An existing charge block counts.
     */
    private static BlockPos chargeSpot(ServerLevel level,
                                       BlockPos pos) {
        Direction[] order = {Direction.NORTH, Direction.SOUTH,
                Direction.EAST, Direction.WEST,
                Direction.UP, Direction.DOWN};
        for (Direction dir : order) {
            BlockPos side = pos.relative(dir);
            BlockState state = level.getBlockState(side);
            if (state.isAir()
                    || state.is(com.omni.OmniMod.STORM_CHARGE.get())) {
                return side.immutable();
            }
        }
        return null;
    }

    /** Tiny occasional spark at the source: blue + rare purple. */
    private static void spark(ServerLevel level, BlockPos source,
                              boolean burst) {
        double x = source.getX() + 0.5;
        double y = source.getY() + 0.6;
        double z = source.getZ() + 0.5;
        com.omni.power.Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, new net.minecraft.world.phys.Vec3(x, y, z), burst ? 8 : 2, 0.35, 0.02);
        if (burst || level.random.nextInt(3) == 0) {
            com.omni.power.Fx.burst(level, Fx.dust(0xA855F7, 1.2f), new net.minecraft.world.phys.Vec3(x, y + 0.2, z), burst ? 3 : 1, 0.3, 0.0);
        }
    }
}
