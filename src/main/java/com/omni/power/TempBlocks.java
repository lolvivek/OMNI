package com.omni.power;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/**
 * Temporary-block restore across restart (v3.1.0).
 * Earth sink / Frostwalker / ice / wood temp blocks register
 * their ORIGINAL state here (SavedData, per dimension). Normal
 * in-game restore unregisters. If the server stops/restarts
 * mid-effect, on level load every stored original is restored
 * (only where the current block is air or a temp block, so a
 * block a player placed after a crash is never overwritten).
 *
 * dev12 destruction audit: EVERY temporary conversion now
 * registers here (Meteor scorch, Ice Dash trail, Glacial
 * Prison, Earth Wall, Warden sculk patch, suit ice/lava
 * trail + suit light, Grapple Web cobweb) so a restart
 * mid-effect can never permanently eat/convert a block.
 * restoreAll therefore recognises all temp block types.
 */
public class TempBlocks extends SavedData {
    private final Map<BlockPos, BlockState> originals = new HashMap<>();

    public static TempBlocks get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                TempBlocks::load, TempBlocks::new, "omni_temp_blocks");
    }

    public static void register(ServerLevel level, BlockPos pos,
                                BlockState original) {
        TempBlocks data = get(level);
        data.originals.putIfAbsent(pos.immutable(), original);
        data.setDirty();
    }

    public static void unregister(ServerLevel level, BlockPos pos) {
        TempBlocks data = get(level);
        if (data.originals.remove(pos) != null) data.setDirty();
    }

    /** Restore everything left over from before a restart. */
    public static int restoreAll(ServerLevel level) {
        TempBlocks data = get(level);
        int restored = 0;
        for (var e : data.originals.entrySet()) {
            BlockState current = level.getBlockState(e.getKey());
            if (current.isAir() || isTempBlock(current)) {
                level.setBlock(e.getKey(), e.getValue(), 3);
                restored++;
            }
        }
        data.originals.clear();
        data.setDirty();
        return restored;
    }

    /** Pure-ish count for tests/diagnostics. */
    public int size() { return originals.size(); }

    /** Block types Omni places temporarily (dev12 list). */
    private static boolean isTempBlock(BlockState state) {
        return state.is(net.minecraft.world.level.block
                        .Blocks.FROSTED_ICE)
                || state.is(net.minecraft.world.level.block.Blocks.ICE)
                || state.is(net.minecraft.world.level.block
                        .Blocks.MAGMA_BLOCK)
                || state.is(net.minecraft.world.level.block
                        .Blocks.BLACKSTONE)
                || state.is(net.minecraft.world.level.block.Blocks.SCULK)
                || state.is(net.minecraft.world.level.block
                        .Blocks.SCULK_CATALYST)
                || state.is(net.minecraft.world.level.block
                        .Blocks.COBBLESTONE)
                || state.is(net.minecraft.world.level.block.Blocks.BASALT)
                || state.is(net.minecraft.world.level.block.Blocks.COBWEB)
                || state.is(net.minecraft.world.level.block.Blocks.LIGHT);
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (var e : originals.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", e.getKey().asLong());
            entry.put("state", NbtUtils.writeBlockState(e.getValue()));
            list.add(entry);
        }
        tag.put("blocks", list);
        return tag;
    }

    public static TempBlocks load(CompoundTag tag) {
        TempBlocks data = new TempBlocks();
        ListTag list = tag.getList("blocks", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            BlockPos pos = BlockPos.of(entry.getLong("pos"));
            BlockState state = NbtUtils.readBlockState(
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK
                            .asLookup(),
                    entry.getCompound("state"));
            data.originals.put(pos, state);
        }
        return data;
    }
}
