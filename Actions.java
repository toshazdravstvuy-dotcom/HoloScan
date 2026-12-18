package com.holoscan.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.network.PacketDistributor;

/** Server side effects of Scan, Dash and Leap. Each returns false if nothing happened. */
final class Actions {
    private Actions() {}

    private static boolean blocked(ServerPlayer p) {
        return p.isSpectator() || p.isPassenger() || p.isFallFlying();
    }

    static boolean dash(ServerPlayer p) {
        if (blocked(p)) return false;
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.scale(2.1).add(0, p.onGround() ? 0.2 : 0, 0));
        p.hurtMarked = true; // tells the client about the new speed
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.7f, 1.6f);
        return true;
    }

    /** The panes themselves are placed every tick by Airwalk; here it only starts. */
    static boolean airwalk(ServerPlayer p) {
        if (p.isSpectator()) return false;
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.2f);
        return true;
    }

    /** 0.70 up per tick under vanilla gravity and drag peaks at about 3.1 blocks. */
    static boolean leap(ServerPlayer p) {
        if (blocked(p)) return false;
        boolean air = !p.onGround() && !p.isInWater();
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x * 0.6, 0.70, v.z * 0.6);
        p.hurtMarked = true;
        p.resetFallDistance();
        SkillData.protect(p);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.8f, 1.2f);
        if (air) {
            Network.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                    new Network.Platform(p.getX(), p.getY() - 0.02, p.getZ()));
        }
        return true;
    }

    /** Finds ores that touch air, water or another see-through block. Ores deeper in rock stay hidden. */
    static boolean scan(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int r = HoloScan.SCAN_RADIUS.get();
        BlockPos c = p.blockPosition();
        List<BlockPos> found = new ArrayList<>();
        int minY = Math.max(level.getMinBuildHeight(), c.getY() - r);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, c.getY() + r);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();

        for (int cx = (c.getX() - r) >> 4; cx <= (c.getX() + r) >> 4; cx++) {
            for (int cz = (c.getZ() - r) >> 4; cz <= (c.getZ() + r) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz); // never loads new chunks
                if (chunk == null) continue;
                int x0 = Math.max(cx << 4, c.getX() - r), x1 = Math.min((cx << 4) + 15, c.getX() + r);
                int z0 = Math.max(cz << 4, c.getZ() - r), z1 = Math.min((cz << 4) + 15, c.getZ() + r);
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        for (int y = minY; y <= maxY; y++) {
                            at.set(x, y, z);
                            BlockState state = chunk.getBlockState(at);
                            if (state.isAir() || !state.is(Tags.Blocks.ORES)) continue;
                            if (at.distSqr(c) > (double) r * r) continue;
                            if (exposed(level, at, near)) found.add(at.immutable());
                        }
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(b -> b.distSqr(c)));
        List<BlockPos> sent = found.size() > 300 ? new ArrayList<>(found.subList(0, 300)) : found;

        level.playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.8f);
        p.displayClientMessage(Component.translatable(
                found.isEmpty() ? "holoscan.msg.noores" : "holoscan.msg.scan", found.size()), true);
        Network.reply(p, new Network.ScanResult(p.getX(), p.getY() + 0.05, p.getZ(), r, sent));
        return true;
    }

    private static boolean exposed(ServerLevel level, BlockPos pos, BlockPos.MutableBlockPos n) {
        for (Direction d : Direction.values()) {
            n.setWithOffset(pos, d);
            if (!level.hasChunkAt(n)) continue;
            if (!level.getBlockState(n).isSolidRender(level, n)) return true;
        }
        return false;
    }
}
