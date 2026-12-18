package com.holoscan.hud.client;

import com.holoscan.hud.Data;
import com.holoscan.hud.HoloScan;
import com.holoscan.hud.Skills;
import net.minecraft.client.Minecraft;

/** What the player may use right now. */
final class Lv {
    private Lv() {}

    static int level(String id) {
        Skills.Skill s = Skills.get(id);
        if (s == null) return 0;
        // a server without the mod has no skills: HUD stays open, actions cannot work
        if (!ClientEvents.serverHasMod(Minecraft.getInstance())) return s.cat() == Skills.Cat.ACTIONS ? 0 : s.max();
        if (!HoloScan.skillsOn()) return s.max();
        return Data.level(id);
    }

    static boolean has(String id) {
        return level(id) > 0;
    }
}
