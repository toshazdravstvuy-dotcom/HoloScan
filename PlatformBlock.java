package com.holoscan.hud;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A faint 2/16 thick pane. Airwalk places and removes it; the scheduled tick is a safety net. */
public class PlatformBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(0, 14, 0, 16, 16, 16);

    public PlatformBlock() {
        super(BlockBehaviour.Properties.of()
                .noOcclusion()
                .strength(-1.0f, 3600000.0f)
                .noLootTable()
                .sound(SoundType.AMETHYST)
                .lightLevel(state -> 6)
                .isViewBlocking((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }
}
