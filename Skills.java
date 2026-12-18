package com.holoscan.hud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every unlockable HUD feature and action. Same list on server and client. */
public final class Skills {
    private Skills() {}

    public enum Cat { NAV, GEAR, COMBAT, MOBS, BLOCKS, STORAGE, ACTIONS }

    public record Skill(String id, Cat cat, int max, int index) {}

    public static final String[] ACTIONS = {"scan", "dash", "leap", "airwalk"};
    public static final List<Skill> ALL = new ArrayList<>();
    private static final Map<String, Skill> BY_ID = new HashMap<>();

    private static void add(Cat cat, int max, String... ids) {
        for (String id : ids) {
            Skill s = new Skill(id, cat, max, ALL.size());
            ALL.add(s);
            BY_ID.put(id, s);
        }
    }

    static {
        add(Cat.NAV, 1, "compass", "coords", "time", "biome", "light", "death");
        add(Cat.NAV, 3, "radar");
        add(Cat.GEAR, 1, "gear", "held", "effects");
        add(Cat.COMBAT, 1, "sight");
        add(Cat.COMBAT, 3, "zoom");
        add(Cat.COMBAT, 1, "trajectory", "arrows", "dmgself", "dmgmob");
        add(Cat.COMBAT, 3, "sound");
        add(Cat.MOBS, 3, "mobinfo");
        add(Cat.MOBS, 1, "breeding");
        add(Cat.BLOCKS, 3, "blockinfo");
        add(Cat.BLOCKS, 1, "crafts", "drops", "signal", "infested", "crop", "anvil", "table");
        add(Cat.STORAGE, 1, "storage", "hopper", "furnace", "brewing", "books", "lectern");
        add(Cat.ACTIONS, 3, ACTIONS);
    }

    public static Skill get(String id) {
        return BY_ID.get(id);
    }

    public static List<Skill> in(Cat cat) {
        List<Skill> out = new ArrayList<>();
        for (Skill s : ALL) if (s.cat() == cat) out.add(s);
        return out;
    }

    public static int actionIndex(String id) {
        for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i].equals(id)) return i;
        return -1;
    }

    /** Points needed to go to the given level. Actions cost one more. */
    public static int cost(Skill s, int toLevel) {
        return s.cat() == Cat.ACTIONS ? toLevel + 1 : toLevel;
    }

    /** Charges an action holds. Airwalk is one run per recharge; its level sets how long the run lasts. */
    public static int uses(String id, int level) {
        return id.equals("airwalk") ? Math.min(1, level) : level;
    }

    public static int airwalkSeconds(int level) { return pick(level, 15, 25, 35); }

    // what the levels of ranged skills mean
    public static int radar(int level) { return pick(level, 20, 32, 48); }
    public static int mobRange(int level) { return pick(level, 16, 24, 32); }
    public static int reach(int level) { return pick(level, 6, 12, 24); }
    public static int zoomMax(int level) { return pick(level, 3, 6, 10); }
    public static int soundRange(int level) { return pick(level, 20, 30, 40); }

    private static int pick(int level, int a, int b, int c) {
        return level <= 1 ? a : level == 2 ? b : c;
    }
}
