package com.holoscan.hud;

import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    private ModBlocks() {}

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, HoloScan.ID);
    /** The thin pane that carries a player during Airwalk. Not obtainable as an item. */
    public static final RegistryObject<Block> PLATFORM = BLOCKS.register("platform", PlatformBlock::new);
}
