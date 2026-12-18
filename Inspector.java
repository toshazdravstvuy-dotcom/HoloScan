package com.holoscan.hud;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Server side: what is inside a block and what it drops. */
final class Inspector {
    private Inspector() {}

    private static final int SAMPLES = 64;

    static Data.BlockReply inspect(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        int status = Data.NONE, columns = 9, cook = 0, total = 0, burn = 0;
        List<ItemStack> items = new ArrayList<>();

        String need = need(state, be);
        if (HoloScan.allowed(HoloScan.PEEK) && need != null && SkillData.level(player, need) > 0) {
            Container box = null;
            if (state.getBlock() instanceof EnderChestBlock) {
                box = player.getEnderChestInventory();
            } else if (be instanceof LecternBlockEntity lectern) {
                status = Data.ITEMS;
                columns = 1;
                items.add(lectern.getBook().copy());
                cook = lectern.getPage(); // for a lectern this field carries the open page
            } else if (be instanceof ChiseledBookShelfBlockEntity shelf) {
                box = shelf;
                columns = 3;
            } else if (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity
                    || be instanceof ShulkerBoxBlockEntity || be instanceof AbstractFurnaceBlockEntity
                    || be instanceof HopperBlockEntity || be instanceof DispenserBlockEntity
                    || be instanceof BrewingStandBlockEntity) {
                BlockEntity other = null;
                if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE)
                    other = level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state)));
                CompoundTag a = be.saveWithoutMetadata();
                CompoundTag b = other == null ? new CompoundTag() : other.saveWithoutMetadata();
                if (a.contains("Lock") || b.contains("Lock")) {
                    status = Data.LOCKED;
                } else if (a.contains("LootTable") || b.contains("LootTable")) {
                    status = Data.UNOPENED; // reading it would generate the loot early
                } else {
                    box = state.getBlock() instanceof ChestBlock chest
                            ? ChestBlock.getContainer(chest, state, level, pos, true)
                            : (Container) be;
                    if (be instanceof HopperBlockEntity || be instanceof BrewingStandBlockEntity) columns = 5;
                    else if (be instanceof DispenserBlockEntity || be instanceof AbstractFurnaceBlockEntity) columns = 3;
                    if (be instanceof BrewingStandBlockEntity) {
                        cook = Math.max(0, a.getShort("BrewTime"));
                        total = 400;
                        burn = Math.max(0, a.getByte("Fuel"));
                    }
                    if (be instanceof AbstractFurnaceBlockEntity) {
                        cook = Math.max(0, a.getShort("CookTime"));
                        total = Math.max(0, a.getShort("CookTimeTotal"));
                        burn = Math.max(0, a.getShort("BurnTime"));
                    }
                }
            }
            if (box != null) {
                status = Data.ITEMS;
                for (int i = 0; i < box.getContainerSize(); i++) items.add(box.getItem(i).copy());
            }
        }
        return new Data.BlockReply(pos, status, columns, items, Common.signal(level, pos, state),
                cook, total, burn, drops(player, level, pos, state));
    }

    /** Which skill opens this kind of block. */
    private static String need(BlockState state, BlockEntity be) {
        if (state.getBlock() instanceof EnderChestBlock) return "storage";
        if (be instanceof LecternBlockEntity) return "lectern";
        if (be instanceof ChiseledBookShelfBlockEntity) return "books";
        if (be instanceof HopperBlockEntity || be instanceof DispenserBlockEntity) return "hopper";
        if (be instanceof AbstractFurnaceBlockEntity) return "furnace";
        if (be instanceof BrewingStandBlockEntity) return "brewing";
        if (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity)
            return "storage";
        return null;
    }

    /** Rolls the loot table several times with the held tool. Nothing is actually dropped. */
    private static List<Data.Drop> drops(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        List<Data.Drop> out = new ArrayList<>();
        if (!HoloScan.allowed(HoloScan.DROPS) || SkillData.level(player, "drops") <= 0 || state.isAir()) return out;
        if (state.requiresCorrectToolForDrops() && !player.hasCorrectToolForDrops(state)) return out;
        ItemStack tool = player.getMainHandItem();
        Map<Item, int[]> seen = new LinkedHashMap<>(); // min, max, times
        for (int i = 0; i < SAMPLES; i++) {
            Map<Item, Integer> roll = new LinkedHashMap<>();
            // no block entity on purpose: avoids touching container loot
            for (ItemStack s : Block.getDrops(state, level, pos, null, player, tool))
                roll.merge(s.getItem(), s.getCount(), Integer::sum);
            roll.forEach((item, n) -> {
                int[] v = seen.computeIfAbsent(item, k -> new int[] {n, n, 0});
                v[0] = Math.min(v[0], n);
                v[1] = Math.max(v[1], n);
                v[2]++;
            });
        }
        seen.forEach((item, v) -> {
            if (out.size() < 6)
                out.add(new Data.Drop(new ItemStack(item), v[0], v[1], Math.max(1, v[2] * 100 / SAMPLES)));
        });
        return out;
    }
}
