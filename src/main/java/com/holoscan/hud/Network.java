package com.holoscan.hud;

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
            new ResourceLocation(HoloScan.ID, "main"), () -> "1",
            NetworkRegistry.acceptMissingOr("1"), NetworkRegistry.acceptMissingOr("1"));

    public record AskBlock(BlockPos pos) {}
    public record AskAnimal(int id) {}
    public record Ender(boolean clock, boolean compass) {}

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
    }

    static void reply(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    private static void onAskBlock(AskBlock m, Supplier<NetworkEvent.Context> c) {
        c.get().enqueueWork(() -> {
            ServerPlayer p = c.get().getSender();
            // never trust the client: only nearby, loaded blocks
            if (p == null || !p.serverLevel().isLoaded(m.pos())
                    || p.distanceToSqr(m.pos().getCenter()) > 64) return;
            reply(p, Inspector.inspect(p, m.pos()));
        });
        c.get().setPacketHandled(true);
    }

    private static void onAskAnimal(AskAnimal m, Supplier<NetworkEvent.Context> c) {
        c.get().enqueueWork(() -> {
            ServerPlayer p = c.get().getSender();
            if (p == null) return;
            Entity e = p.serverLevel().getEntity(m.id());
            if (e instanceof Animal a && p.distanceToSqr(a) <= 40 * 40)
                reply(p, new Data.AnimalReply(m.id(), a.getAge(), a.isInLove()));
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
