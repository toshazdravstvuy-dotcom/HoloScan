package com.holoscan.hud;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Logic used on both sides. */
public final class Common {
    private Common() {}

    /** Direct items of a container, plus items inside its shulker boxes if asked. */
    public static boolean contains(Container box, Item wanted, boolean openShulkers) {
        for (int i = 0; i < box.getContainerSize(); i++) {
            ItemStack stack = box.getItem(i);
            if (stack.is(wanted)) return true;
            if (openShulkers && Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock) {
                CompoundTag tag = stack.getTagElement("BlockEntityTag");
                if (tag == null) continue;
                NonNullList<ItemStack> inside = NonNullList.withSize(27, ItemStack.EMPTY);
                ContainerHelper.loadAllItems(tag, inside);
                for (ItemStack s : inside) if (s.is(wanted)) return true;
            }
        }
        return false;
    }

    public static int signal(Level level, BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.POWER)) return state.getValue(BlockStateProperties.POWER);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ComparatorBlockEntity comparator) return comparator.getOutputSignal();
        if (state.isSignalSource()) {
            int best = 0;
            for (Direction d : Direction.values()) best = Math.max(best, state.getSignal(level, pos, d));
            return best;
        }
        return level.getBestNeighborSignal(pos);
    }
}
