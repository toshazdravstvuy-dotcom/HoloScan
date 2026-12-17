package com.holoscan.hud.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Best tool and recipes that use a block. */
final class BlockFacts {
    private BlockFacts() {}

    private static final Map<Item, List<ItemStack>> CRAFTS = new HashMap<>();
    private static RecipeManager source;

    static String toolKey(BlockState s) {
        if (s.getDestroySpeed(Minecraft.getInstance().level, net.minecraft.core.BlockPos.ZERO) < 0) return "unbreakable";
        if (s.is(Blocks.COBWEB)) return "sword";
        if (s.is(BlockTags.WOOL) || s.is(BlockTags.LEAVES)) return "shears";
        if (s.is(BlockTags.MINEABLE_WITH_PICKAXE)) return "pickaxe";
        if (s.is(BlockTags.MINEABLE_WITH_AXE)) return "axe";
        if (s.is(BlockTags.MINEABLE_WITH_SHOVEL)) return "shovel";
        if (s.is(BlockTags.MINEABLE_WITH_HOE)) return "hoe";
        return "hand";
    }

    static String tierKey(BlockState s) {
        if (s.is(BlockTags.NEEDS_DIAMOND_TOOL)) return "diamond";
        if (s.is(BlockTags.NEEDS_IRON_TOOL)) return "iron";
        if (s.is(BlockTags.NEEDS_STONE_TOOL)) return "stone";
        return null;
    }

    static List<ItemStack> crafts(Item item) {
        Minecraft mc = Minecraft.getInstance();
        RecipeManager manager = mc.level.getRecipeManager();
        if (manager != source) {
            CRAFTS.clear();
            source = manager;
        }
        return CRAFTS.computeIfAbsent(item, key -> {
            ItemStack input = new ItemStack(key);
            Map<Item, ItemStack> results = new LinkedHashMap<>();
            if (!input.isEmpty()) {
                for (Recipe<?> r : manager.getRecipes()) {
                    if (r.getType() != RecipeType.CRAFTING && r.getType() != RecipeType.STONECUTTING
                            && r.getType() != RecipeType.SMELTING) continue;
                    if (r.getIngredients().stream().noneMatch(i -> i.test(input))) continue;
                    ItemStack out = r.getResultItem(mc.level.registryAccess());
                    if (!out.isEmpty()) results.putIfAbsent(out.getItem(), out);
                }
            }
            return new ArrayList<>(results.values());
        });
    }
}
