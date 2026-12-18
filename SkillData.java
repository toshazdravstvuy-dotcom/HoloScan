package com.holoscan.hud;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Server side: points, levels and recharge of every player. Saved in the player's own data. */
public final class SkillData {
    private SkillData() {}

    static final String KEY = "holoscan_skills";
    private static final Set<UUID> DIRTY = new HashSet<>();
    private static final Map<UUID, Long> PROTECT = new HashMap<>();
    private static final Map<UUID, Long> LAST_USE = new HashMap<>();

    static CompoundTag tag(Player p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(KEY, 10)) {
            CompoundTag fresh = new CompoundTag();
            fresh.putInt("pts", HoloScan.START_POINTS.get());
            data.put(KEY, fresh);
        }
        return data.getCompound(KEY);
    }

    public static int level(Player p, String id) {
        Skills.Skill s = Skills.get(id);
        if (s == null) return 0;
        if (!HoloScan.SKILLS.get()) return s.max();
        return tag(p).getCompound("lv").getByte(id);
    }

    static void buy(ServerPlayer p, String id) {
        Skills.Skill s = Skills.get(id);
        if (s == null || !HoloScan.SKILLS.get()) return;
        CompoundTag t = tag(p);
        CompoundTag lv = t.getCompound("lv");
        int now = lv.getByte(id);
        if (now >= s.max()) return;
        int cost = Skills.cost(s, now + 1);
        int pts = t.getInt("pts");
        if (pts < cost) {
            p.displayClientMessage(Component.translatable("holoscan.msg.nopoints", cost), true);
            return;
        }
        t.putInt("pts", pts - cost);
        lv.putByte(id, (byte) (now + 1));
        t.put("lv", lv);
        sync(p);
    }

    static void addPoints(ServerPlayer p, int amount) {
        CompoundTag t = tag(p);
        t.putInt("pts", t.getInt("pts") + amount);
        sync(p);
    }

    static void setPoints(ServerPlayer p, int amount) {
        tag(p).putInt("pts", amount);
        sync(p);
    }

    static void reset(ServerPlayer p) {
        Airwalk.stop(p);
        p.getPersistentData().remove(KEY);
        sync(p);
    }

    static void addXp(ServerPlayer p, int amount) {
        if (amount <= 0 || !HoloScan.SKILLS.get()) return;
        CompoundTag t = tag(p);
        int per = HoloScan.XP_PER_POINT.get();
        int xp = t.getInt("xp") + amount;
        int gained = 0;
        while (xp >= per) {
            xp -= per;
            gained++;
        }
        t.putInt("xp", xp);
        if (gained > 0) {
            t.putInt("pts", t.getInt("pts") + gained);
            p.displayClientMessage(Component.translatable("holoscan.msg.gain", gained), true);
        }
        DIRTY.add(p.getUUID());
    }

    /** Sends the latest numbers if something changed since the last time. */
    static void flush(ServerPlayer p) {
        if (DIRTY.remove(p.getUUID())) sync(p);
    }

    /** Charges left and game ticks until they come back. A finished recharge is applied here. */
    static int[] state(ServerPlayer p, String id) {
        int lvl = Skills.uses(id, level(p, id));
        CompoundTag t = tag(p);
        long now = p.serverLevel().getGameTime();
        long end = t.getLong("cd_" + id);
        int charges = t.contains("ch_" + id) ? Math.min(t.getInt("ch_" + id), lvl) : lvl;
        if (end > 0 && now >= end) {
            end = 0;
            charges = lvl;
            t.putLong("cd_" + id, 0);
            t.putInt("ch_" + id, charges);
        }
        return new int[] {charges, end > now ? (int) (end - now) : 0};
    }

    static void use(ServerPlayer p, String id) {
        Skills.Skill skill = Skills.get(id);
        if (skill == null || skill.cat() != Skills.Cat.ACTIONS || level(p, id) <= 0) return;
        long now = p.serverLevel().getGameTime();
        Long last = LAST_USE.get(p.getUUID());
        if (last != null && now - last < 6) return; // key bounce
        int[] st = state(p, id);
        if (st[1] > 0 || st[0] <= 0) {
            p.displayClientMessage(Component.translatable("holoscan.msg.cooldown", (st[1] + 19) / 20), true);
            return;
        }
        boolean done = switch (id) {
            case "dash" -> Actions.dash(p);
            case "leap" -> Actions.leap(p);
            case "airwalk" -> Actions.airwalk(p);
            default -> Actions.scan(p);
        };
        if (!done) return;
        LAST_USE.put(p.getUUID(), now);
        CompoundTag t = tag(p);
        int left = st[0] - 1;
        t.putInt("ch_" + id, left);
        if (id.equals("airwalk")) {
            // the recharge starts when the run is over
            long end = now + Skills.airwalkSeconds(level(p, id)) * 20L;
            t.putLong("act_" + id, end);
            t.putLong("cd_" + id, end + HoloScan.AIRWALK_COOLDOWN.get() * 20L);
        } else if (left <= 0) {
            t.putLong("cd_" + id, now + HoloScan.COOLDOWN.get() * 20L);
        }
        sync(p);
    }

    static void protect(ServerPlayer p) {
        PROTECT.put(p.getUUID(), p.serverLevel().getGameTime() + 600);
    }

    /** True once after a Leap: the next landing does no damage. */
    static boolean consumeProtection(ServerPlayer p) {
        Long until = PROTECT.remove(p.getUUID());
        return until != null && p.serverLevel().getGameTime() <= until;
    }

    static void forget(ServerPlayer p) {
        Airwalk.stop(p);
        DIRTY.remove(p.getUUID());
        PROTECT.remove(p.getUUID());
        LAST_USE.remove(p.getUUID());
    }

    static void sync(ServerPlayer p) {
        if (!Network.CHANNEL.isRemotePresent(p.connection.connection)) return;
        CompoundTag t = tag(p);
        int[] levels = new int[Skills.ALL.size()];
        for (Skills.Skill s : Skills.ALL) levels[s.index()] = level(p, s.id());
        int n = Skills.ACTIONS.length;
        int[] charges = new int[n], cooldown = new int[n], active = new int[n];
        long now = p.serverLevel().getGameTime();
        for (int i = 0; i < n; i++) {
            int[] st = state(p, Skills.ACTIONS[i]);
            charges[i] = st[0];
            cooldown[i] = st[1];
            active[i] = (int) Math.max(0, t.getLong("act_" + Skills.ACTIONS[i]) - now);
        }
        Network.reply(p, new Network.Sync(t.getInt("pts"), t.getInt("xp"), HoloScan.XP_PER_POINT.get(),
                levels, charges, cooldown, active));
    }
}
