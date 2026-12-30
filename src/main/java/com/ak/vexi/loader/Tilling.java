package com.ak.vexi.loader;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** What a hoe does. The game keeps it as code that wants a world, so its five blocks are written down here. */
final class Tilling {
    private Tilling() {}

    static @Nullable BlockState of(BlockState state) {
        Block b = state.getBlock();
        if (b == Blocks.GRASS_BLOCK || b == Blocks.DIRT_PATH || b == Blocks.DIRT) return Blocks.FARMLAND.defaultBlockState();
        return b == Blocks.COARSE_DIRT || b == Blocks.ROOTED_DIRT ? Blocks.DIRT.defaultBlockState() : null;
    }
}
