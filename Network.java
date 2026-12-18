package com.holoscan.hud;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Network {
    private Network() {}

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(HoloScan.ID, "main"), () -> "2",
            NetworkRegistry.acceptMissingOr("2"), NetworkRegistry.acceptMissingOr("2"));

    public record AskBlock(BlockPos pos) {}
    public record AskAnimal(int id) {}
    public record Ender(boolean clock, boolean compass) {}
    public record Sync(int points, int xp, int xpNeeded, int[] levels, int[] charges, int[] cooldown,
                       int[] active) {}
    public record Buy(String id) {}
    public record Use(String id) {}
    public record Platform(double x, double y, double z) {}
    public record ScanResult(double x, double y, double z, int radius, List<BlockPos> ores) {}

    static void register() {
        CHANNEL.registerMessage(0, AskBlock.class,
                (m, b) -> b.writeBlockPos(m.pos()), b -> new AskBlock(b.readBlockPos()), Network::onAskBlock);
        CHANNEL.registerMessage(1, AskAnimal.class,
                (m, b) -> b.writeVarInt(m.id()), b -> new AskAnimal(b.readVarInt()), Network::onAskAnimal);
        CHANNEL.registerMessage(2, Data.BlockReply.class, Network::writeBlock, Network::readBlock,
                (m, c) -> { c.get().enqueueWork(() -> Data.block = m); c.get().setPacketHandled(true); });
        CHANNEL.registerMessage(3, Data.AnimalReply.class,
                (m, b) -> { b.writeVarInt(m.id()); b.writeInt(m.age()); b.writeBoolean(m.inLove()); },
                b -> new Data.AnimalReply(b.readVarInt(), b.readInt(), b.readBoolean()),
                (m, c) -> { c.get().enqueueWork(() -> Data.animal = m); c.get().setPacketHandled(true); });
        CHANNEL.registerMessage(4, Ender.class,
                (m, b) -> { b.writeBoolean(m.clock()); b.writeBoolean(m.compass()); },
                b -> new Ender(b.readBoolean(), b.readBoolean()),
                (m, c) -> {
                    c.get().enqueueWork(() -> { Data.enderClock = m.clock(); Data.enderCompass = m.compass(); });
                    c.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(5, Sync.class, Network::writeSync, Network::readSync, Network::onSync);
        CHANNEL.registerMessage(6, Buy.class,
                (m, b) -> b.writeUtf(m.id(), 32), b -> new Buy(b.readUtf(32)),
                (m, c) -> {
                    c.get().enqueueWork(() -> {
                        ServerPlayer p = c.get().getSender();
                        if (p != null) SkillData.buy(p, m.id());
                    });
                    c.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(7, Use.class,
                (m, b) -> b.writeUtf(m.id(), 32), b -> new Use(b.readUtf(32)),
                (m, c) -> {
                    c.get().enqueueWork(() -> {
                        ServerPlayer p = c.get().getSender();
                        if (p != null) SkillData.use(p, m.id());
                    });
                    c.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(8, Platform.class,
                (m, b) -> { b.writeDouble(m.x()); b.writeDouble(m.y()); b.writeDouble(m.z()); },
                b -> new Platform(b.readDouble(), b.readDouble(), b.readDouble()),
                (m, c) -> {
                    c.get().enqueueWork(() -> {
                        Data.platforms.add(new Data.Platform(m.x(), m.y(), m.z(), System.currentTimeMillis()));
                        if (Data.platforms.size() > 16) Data.platforms.remove(0);
                    });
                    c.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(9, ScanResult.class,
                (m, b) -> {
                    b.writeDouble(m.x()); b.writeDouble(m.y()); b.writeDouble(m.z());
                    b.writeVarInt(m.radius());
                    b.writeCollection(m.ores(), FriendlyByteBuf::writeBlockPos);
                },
                b -> new ScanResult(b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt(),
                        b.readList(FriendlyByteBuf::readBlockPos)),
                (m, c) -> {
                    c.get().enqueueWork(() -> Data.scan =
                            new Data.Scan(m.x(), m.y(), m.z(), System.currentTimeMillis(), m.radius(), m.ores()));
                    c.get().setPacketHandled(true);
                });
    }

    static void reply(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    private static void onAskBlock(AskBlock m, Supplier<NetworkEvent.Context> c) {
        c.get().enqueueWork(() -> {
            ServerPlayer p = c.get().getSender();
            if (p == null || !p.serverLevel().isLoaded(m.pos())) return;
            // never trust the client: only blocks within the range the player has unlocked
            double reach = Skills.reach(SkillData.level(p, "blockinfo")) + 3;
            if (p.distanceToSqr(m.pos().getCenter()) > reach * reach) return;
            reply(p, Inspector.inspect(p, m.pos()));
        });
        c.get().setPacketHandled(true);
    }

    private static void onAskAnimal(AskAnimal m, Supplier<NetworkEvent.Context> c) {
        c.get().enqueueWork(() -> {
            ServerPlayer p = c.get().getSender();
            if (p == null || SkillData.level(p, "breeding") <= 0) return;
            Entity e = p.serverLevel().getEntity(m.id());
            if (e instanceof Animal a && p.distanceToSqr(a) <= 40 * 40)
                reply(p, new Data.AnimalReply(m.id(), a.getAge(), a.isInLove()));
        });
        c.get().setPacketHandled(true);
    }

    private static void writeSync(Sync m, FriendlyByteBuf b) {
        b.writeVarInt(m.points());
        b.writeVarInt(m.xp());
        b.writeVarInt(m.xpNeeded());
        for (int v : m.levels()) b.writeByte(v);
        for (int i = 0; i < Skills.ACTIONS.length; i++) {
            b.writeByte(m.charges()[i]);
            b.writeVarInt(m.cooldown()[i]);
            b.writeVarInt(m.active()[i]);
        }
    }

    private static Sync readSync(FriendlyByteBuf b) {
        int points = b.readVarInt(), xp = b.readVarInt(), needed = b.readVarInt();
        int[] levels = new int[Skills.ALL.size()];
        for (int i = 0; i < levels.length; i++) levels[i] = b.readByte();
        int n = Skills.ACTIONS.length;
        int[] charges = new int[n], cooldown = new int[n], active = new int[n];
        for (int i = 0; i < n; i++) {
            charges[i] = b.readByte();
            cooldown[i] = b.readVarInt();
            active[i] = b.readVarInt();
        }
        return new Sync(points, xp, needed, levels, charges, cooldown, active);
    }

    private static void onSync(Sync m, Supplier<NetworkEvent.Context> c) {
        c.get().enqueueWork(() -> {
            Data.points = m.points();
            Data.xp = m.xp();
            Data.xpNeeded = Math.max(1, m.xpNeeded());
            System.arraycopy(m.levels(), 0, Data.levels, 0, Data.levels.length);
            long now = System.currentTimeMillis();
            for (int i = 0; i < Skills.ACTIONS.length; i++) {
                Data.charges[i] = m.charges()[i];
                Data.readyAt[i] = m.cooldown()[i] > 0 ? now + m.cooldown()[i] * 50L : 0;
                Data.activeUntil[i] = m.active()[i] > 0 ? now + m.active()[i] * 50L : 0;
            }
        });
        c.get().setPacketHandled(true);
    }

    private static void writeBlock(Data.BlockReply m, FriendlyByteBuf b) {
        b.writeBlockPos(m.pos());
        b.writeVarInt(m.status());
        b.writeVarInt(m.columns());
        b.writeCollection(m.items(), (buf, s) -> buf.writeItem(s));
        b.writeVarInt(m.signal());
        b.writeVarInt(m.cook());
        b.writeVarInt(m.cookTotal());
        b.writeVarInt(m.burn());
        b.writeCollection(m.drops(), (buf, d) -> {
            buf.writeItem(d.stack());
            buf.writeVarInt(d.min());
            buf.writeVarInt(d.max());
            buf.writeVarInt(d.percent());
        });
    }

    private static Data.BlockReply readBlock(FriendlyByteBuf b) {
        BlockPos pos = b.readBlockPos();
        int status = b.readVarInt(), columns = b.readVarInt();
        java.util.List<ItemStack> items = b.readList(FriendlyByteBuf::readItem);
        int signal = b.readVarInt(), cook = b.readVarInt(), total = b.readVarInt(), burn = b.readVarInt();
        java.util.List<Data.Drop> drops = b.readList(buf ->
                new Data.Drop(buf.readItem(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
        return new Data.BlockReply(pos, status, columns, items, signal, cook, total, burn, drops);
    }
}
