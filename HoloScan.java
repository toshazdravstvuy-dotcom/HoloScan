package com.holoscan.hud;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(HoloScan.ID)
public class HoloScan {
    public static final String ID = "holoscan";

    /** Server rules. Forge sends them to clients automatically. */
    public static final ForgeConfigSpec SERVER;
    public static final ForgeConfigSpec.BooleanValue PEEK, RADAR, INFESTED, DROPS, SKILLS;
    public static final ForgeConfigSpec.IntValue START_POINTS, XP_PER_POINT, COOLDOWN, AIRWALK_COOLDOWN, SCAN_RADIUS;
    public static final ForgeConfigSpec CLIENT;
    public static final ForgeConfigSpec.DoubleValue SCALE;

    static {
        ForgeConfigSpec.Builder s = new ForgeConfigSpec.Builder();
        PEEK = s.comment("Allow seeing container contents by looking at them").define("containerPeek", true);
        RADAR = s.comment("Allow the mob/player radar").define("radar", true);
        INFESTED = s.comment("Allow silverfish block detection").define("infestedDetector", true);
        DROPS = s.comment("Allow drop preview").define("dropPreview", true);
        SKILLS = s.comment("Features must be unlocked with skill points. false = everything is open")
                .define("skillsEnabled", true);
        START_POINTS = s.comment("Skill points a new player starts with")
                .defineInRange("startingPoints", 6, 0, 100);
        XP_PER_POINT = s.comment("HoloScan experience needed for one skill point")
                .defineInRange("xpPerPoint", 100, 10, 10000);
        COOLDOWN = s.comment("Recharge of Scan, Dash and Leap after the last use in a row, in seconds")
                .defineInRange("actionCooldownSeconds", 300, 1, 36000);
        AIRWALK_COOLDOWN = s.comment("Recharge of Airwalk after a run ends, in seconds")
                .defineInRange("airwalkCooldownSeconds", 180, 1, 36000);
        SCAN_RADIUS = s.comment("Scan radius in blocks").defineInRange("scanRadius", 24, 4, 64);
        SERVER = s.build();
        ForgeConfigSpec.Builder c = new ForgeConfigSpec.Builder();
        SCALE = c.comment("HUD size multiplier").defineInRange("hudScale", 1.0, 0.5, 2.0);
        CLIENT = c.build();
    }

    /** True if the rule is on, or if the server does not have the mod. */
    public static boolean allowed(ForgeConfigSpec.BooleanValue rule) {
        return !SERVER.isLoaded() || rule.get();
    }

    public static boolean skillsOn() {
        return !SERVER.isLoaded() || SKILLS.get();
    }

    public static int cooldownSeconds() {
        return SERVER.isLoaded() ? COOLDOWN.get() : 300;
    }

    public static int airwalkCooldownSeconds() {
        return SERVER.isLoaded() ? AIRWALK_COOLDOWN.get() : 180;
    }

    public HoloScan() {
        ModBlocks.BLOCKS.register(FMLJavaModLoadingContext.get().getModEventBus());
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SERVER);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CLIENT);
        Network.register();
    }
}
