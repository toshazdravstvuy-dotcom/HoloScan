package com.holoscan.hud;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(HoloScan.ID)
public class HoloScan {
    public static final String ID = "holoscan";

    /** Server rules. Forge sends them to clients automatically. */
    public static final ForgeConfigSpec SERVER;
    public static final ForgeConfigSpec.BooleanValue PEEK, RADAR, INFESTED, DROPS;
    public static final ForgeConfigSpec CLIENT;
    public static final ForgeConfigSpec.DoubleValue SCALE;

    static {
        ForgeConfigSpec.Builder s = new ForgeConfigSpec.Builder();
        PEEK = s.comment("Allow seeing container contents by looking at them").define("containerPeek", true);
        RADAR = s.comment("Allow the mob/player radar").define("radar", true);
        INFESTED = s.comment("Allow silverfish block detection").define("infestedDetector", true);
        DROPS = s.comment("Allow drop preview").define("dropPreview", true);
        SERVER = s.build();
        ForgeConfigSpec.Builder c = new ForgeConfigSpec.Builder();
        SCALE = c.comment("HUD size multiplier").defineInRange("hudScale", 1.0, 0.5, 2.0);
        CLIENT = c.build();
    }

    /** True if the rule is on, or if the server does not have the mod. */
    public static boolean allowed(ForgeConfigSpec.BooleanValue rule) {
        return !SERVER.isLoaded() || rule.get();
    }

    public HoloScan() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SERVER);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CLIENT);
        Network.register();
    }
}
