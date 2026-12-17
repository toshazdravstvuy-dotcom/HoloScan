package com.holoscan.hud;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** Last answers received from the server. */
public final class Data {
    private Data() {}

    public static final int NONE = 0, ITEMS = 1, UNOPENED = 2, LOCKED = 3;

    public record Drop(ItemStack stack, int min, int max, int percent) {}
    public record BlockReply(BlockPos pos, int status, int columns, List<ItemStack> items, int signal,
                             int cook, int cookTotal, int burn, List<Drop> drops) {}
    public record AnimalReply(int id, int age, boolean inLove) {}

    public static BlockReply block;
    public static AnimalReply animal;
    public static boolean enderClock, enderCompass;

    public static void clear() {
        block = null;
        animal = null;
        enderClock = false;
        enderCompass = false;
    }
}
