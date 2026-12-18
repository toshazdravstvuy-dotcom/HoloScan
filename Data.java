package com.holoscan.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** Last answers received from the server. Client thread only. */
public final class Data {
    private Data() {}

    public static final int NONE = 0, ITEMS = 1, UNOPENED = 2, LOCKED = 3;

    public record Drop(ItemStack stack, int min, int max, int percent) {}
    public record BlockReply(BlockPos pos, int status, int columns, List<ItemStack> items, int signal,
                             int cook, int cookTotal, int burn, List<Drop> drops) {}
    public record AnimalReply(int id, int age, boolean inLove) {}
    public record Platform(double x, double y, double z, long start) {}
    public record Scan(double x, double y, double z, long start, int radius, List<BlockPos> ores) {}

    public static BlockReply block;
    public static AnimalReply animal;
    public static boolean enderClock, enderCompass;

    // skills
    public static int points, xp, xpNeeded = 100;
    public static final int[] levels = new int[Skills.ALL.size()];
    public static final int[] charges = new int[Skills.ACTIONS.length];
    /** Wall clock time (ms) when each action is ready again, 0 when not recharging. */
    public static final long[] readyAt = new long[Skills.ACTIONS.length];
    /** Wall clock time (ms) when a timed action (Airwalk) stops, 0 when it is not running. */
    public static final long[] activeUntil = new long[Skills.ACTIONS.length];

    // effects
    public static final List<Platform> platforms = new ArrayList<>();
    public static Scan scan;

    public static int level(String id) {
        Skills.Skill s = Skills.get(id);
        return s == null ? 0 : levels[s.index()];
    }

    public static void clear() {
        block = null;
        animal = null;
        enderClock = false;
        enderCompass = false;
        points = 0;
        xp = 0;
        java.util.Arrays.fill(levels, 0);
        java.util.Arrays.fill(charges, 0);
        java.util.Arrays.fill(readyAt, 0);
        java.util.Arrays.fill(activeUntil, 0);
        platforms.clear();
        scan = null;
    }
}
