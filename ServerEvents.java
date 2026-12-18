package com.holoscan.hud;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The client cannot see its ender chest, so the server reports clock and compass in it. */
@Mod.EventBusSubscriber(modid = HoloScan.ID)
public final class ServerEvents {
    private ServerEvents() {}

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        if (p.tickCount % 20 != 0 || !Network.CHANNEL.isRemotePresent(p.connection.connection)) return;
        Network.reply(p, new Network.Ender(
                Common.contains(p.getEnderChestInventory(), Items.CLOCK, false),
                Common.contains(p.getEnderChestInventory(), Items.COMPASS, false)));
    }
}
