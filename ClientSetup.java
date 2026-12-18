package com.holoscan.hud.client;

import com.holoscan.hud.HoloScan;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = HoloScan.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("hud", (gui, graphics, partialTick, width, height) ->
                Hud.render(graphics, partialTick, width, height));
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(Keys.MENU);
        event.register(Keys.SCAN);
        event.register(Keys.DASH);
        event.register(Keys.LEAP);
        event.register(Keys.AIRWALK);
    }
}
