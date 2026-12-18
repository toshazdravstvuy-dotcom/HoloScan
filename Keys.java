package com.holoscan.hud.client;

import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * All of these are free in vanilla Minecraft. (C and X are taken by the creative hotbar save and load keys,
 * so they are not used.) Every key can be changed in Options > Controls > HoloScan.
 */
final class Keys {
    private Keys() {}

    private static final String CATEGORY = "key.categories.holoscan";
    static final KeyMapping MENU = new KeyMapping("key.holoscan.menu", GLFW.GLFW_KEY_K, CATEGORY);
    static final KeyMapping SCAN = new KeyMapping("key.holoscan.scan", GLFW.GLFW_KEY_Z, CATEGORY);
    static final KeyMapping DASH = new KeyMapping("key.holoscan.dash", GLFW.GLFW_KEY_R, CATEGORY);
    static final KeyMapping LEAP = new KeyMapping("key.holoscan.leap", GLFW.GLFW_KEY_G, CATEGORY);
    static final KeyMapping AIRWALK = new KeyMapping("key.holoscan.airwalk", GLFW.GLFW_KEY_V, CATEGORY);

    static KeyMapping of(String action) {
        return switch (action) {
            case "scan" -> SCAN;
            case "dash" -> DASH;
            case "leap" -> LEAP;
            default -> AIRWALK;
        };
    }
}
