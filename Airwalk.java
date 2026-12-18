package com.holoscan.hud;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Server side of Airwalk. While it is on, thin panes appear in the air around and ahead of the player,
 * at the height of the last ground they stood on. Real blocks keep movement checks happy.
 */
final class Airwalk {
    private Airwalk() {}

    private static final class State {
        ServerLevel level;
        double top, lastX, lastZ;
        boolean hasLast;
        final Set<BlockPos> cells = new HashSet<>();
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    static void tick(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        boolean on = p.isAlive() && !p.isSpectator() && SkillData.tag(p).getLong("act_airwalk") > now;
        State st = STATES.get(p.getUUID());
        if (!on) {
            if (st != null) stop(p);
            return;
        }
        if (st != null && st.level != level) { // changed dimension
            clear(st);
            STATES.remove(p.getUUID());
            st = null;
        }
        if (st == null) {
            st = new State();
            st.level = level;
            st.top = Math.floor(p.getY() + 0.01);
            STATES.put(p.getUUID(), st);
        }
        double vx = st.hasLast ? p.getX() - st.lastX : 0, vz = st.hasLast ? p.getZ() - st.lastZ : 0;
        st.lastX = p.getX();
        st.lastZ = p.getZ();
        st.hasLast = true;

        if (p.onGround()) st.top = Math.floor(p.getY() + 0.01);
        else if (p.getY() < st.top - 1.0) st.top = Math.floor(p.getY() + 0.01); // was already falling
        p.resetFallDistance();

        int y = (int) st.top - 1;
        int cx = Mth.floor(p.getX() + vx * 4), cz = Mth.floor(p.getZ() + vz * 4); // a little ahead
        Set<BlockPos> needed = new HashSet<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) + Math.abs(dz) <= 3) needed.add(new BlockPos(cx + dx, y, cz + dz));
            }
        }
        needed.add(new BlockPos(Mth.floor(p.getX()), y, Mth.floor(p.getZ())));

        Block plate = ModBlocks.PLATFORM.get();
        for (BlockPos pos : needed) {
            if (!level.hasChunkAt(pos)) continue;
            BlockState s = level.getBlockState(pos);
            if (s.isAir()) {
                level.setBlock(pos, plate.defaultBlockState(), 3);
                level.scheduleTick(pos, plate, 80); // safety net if the server stops mid-walk
                st.cells.add(pos);
            } else if (s.is(plate)) {
                st.cells.add(pos);
            }
        }
        Iterator<BlockPos> it = st.cells.iterator();
        while (it.hasNext()) {
            BlockPos pos = it.next();
            if (needed.contains(pos)) continue;
            if (level.getBlockState(pos).is(plate)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            it.remove();
        }
    }

    static void stop(ServerPlayer p) {
        State st = STATES.remove(p.getUUID());
        if (st != null) clear(st);
    }

    private static void clear(State st) {
        Block plate = ModBlocks.PLATFORM.get();
        for (BlockPos pos : st.cells) {
            if (st.level.getBlockState(pos).is(plate)) st.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
        st.cells.clear();
    }
}
