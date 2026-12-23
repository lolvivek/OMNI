package com.omni.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Invisible redstone power source (v3.0.0, owner idea:
 * "Storm player can power redstone dust/anything needing
 * electricity"). Owner controls: sneak+right-click a
 * component opens a connection powering its whole chunk;
 * double-sneak stops it. The StormCharge manager places
 * these invisibly next to each component in the chunk;
 * each emits signal 15 in every direction.
 *
 * No collision, invisible render, no loot, never placed by
 * hand (no item). TNT inside a powered chunk WILL ignite
 * (it needs electricity - fun/danger of the passive).
 */
public class StormChargeBlock extends Block {
    public StormChargeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level,
                         BlockPos pos, Direction direction) {
        return 15;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level,
                               BlockPos pos, Direction direction) {
        return 15;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }
}
