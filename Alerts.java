package com.holoscan.hud.client;

import com.holoscan.hud.HoloScan;
import com.holoscan.hud.Skills;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/** Damage numbers and markers showing where sounds come from. */
@Mod.EventBusSubscriber(modid = HoloScan.ID, value = Dist.CLIENT)
public final class Alerts {
    private Alerts() {}

    private record Hit(Vec3 pos, float amount, long time) {}
    private record Noise(Vec3 pos, String name, long time) {}

    private static final List<Hit> HITS = new ArrayList<>();
    private static final List<Noise> NOISES = new ArrayList<>();
    private static Map<Integer, Float> health = new HashMap<>();
    private static float ownHealth = -1, ownDamage;
    private static long ownTime;

    static void clear() {
        HITS.clear();
        NOISES.clear();
        health.clear();
        ownHealth = -1;
        ownTime = 0;
    }

    /** Health is synced to the client, so damage is the drop between two ticks. */
    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        long now = System.currentTimeMillis();
        float mine = p.getHealth() + p.getAbsorptionAmount();
        if (ownHealth >= 0 && ownHealth - mine > 0.05f) {
            ownDamage = ownHealth - mine;
            ownTime = now;
        }
        ownHealth = mine;

        Map<Integer, Float> seen = new HashMap<>();
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(32), e -> e != p && !e.isInvisible())) {
            float current = e.getHealth();
            Float before = health.get(e.getId());
            if (before != null && before - current > 0.05f && p.hasLineOfSight(e))
                HITS.add(new Hit(e.position().add(0, e.getBbHeight() + 0.3, 0), before - current, now));
            seen.put(e.getId(), current);
        }
        health = seen;
        HITS.removeIf(h -> now - h.time() > 1200);
        NOISES.removeIf(n -> now - n.time() > 2000);
    }

    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        Minecraft mc = Minecraft.getInstance();
        if (sound == null || mc.player == null || sound.isRelative() || !Lv.has("sound")) return;
        SoundSource source = sound.getSource();
        if (source == SoundSource.MUSIC || source == SoundSource.MASTER || source == SoundSource.WEATHER) return;
        Vec3 pos = new Vec3(sound.getX(), sound.getY(), sound.getZ());
        double distance = pos.distanceTo(mc.player.position());
        if (distance < 2.5 || distance > Skills.soundRange(Lv.level("sound"))) return; // own steps, far noise
        WeighedSoundEvents events = mc.getSoundManager().getSoundEvent(sound.getLocation());
        Component subtitle = events == null ? null : events.getSubtitle();
        if (subtitle == null) return;
        String name = subtitle.getString();
        NOISES.removeIf(n -> n.name().equals(name) && n.pos().distanceTo(pos) < 6);
        NOISES.add(new Noise(pos, name, System.currentTimeMillis()));
        if (NOISES.size() > 6) NOISES.remove(0);
    }

    static void render(GuiGraphics g, Font font, Minecraft mc, float partial, int w, int h) {
        long now = System.currentTimeMillis();
        LocalPlayer p = mc.player;

        if (Lv.has("dmgself") && now - ownTime < 1500) {
            String s = "-" + String.format("%.1f", ownDamage) + " HP";
            Holo.text(g, font, s, w / 2 - font.width(s) - 14, h / 2 + 12, Holo.RED);
        }

        var camera = mc.gameRenderer.getMainCamera();
        double k = h / 2.0 / Math.tan(Math.toRadians(ClientEvents.fov) / 2);
        for (Hit hit : Lv.has("dmgmob") ? HITS : List.<Hit>of()) {
            Vec3 rel = hit.pos().subtract(camera.getPosition());
            Vector3f f = camera.getLookVector(), u = camera.getUpVector(), l = camera.getLeftVector();
            double z = rel.x * f.x() + rel.y * f.y() + rel.z * f.z();
            if (z < 0.1) continue;
            double x = -(rel.x * l.x() + rel.y * l.y() + rel.z * l.z());
            double y = rel.x * u.x() + rel.y * u.y() + rel.z * u.z();
            int rise = (int) ((now - hit.time()) / 80);
            String s = "-" + String.format("%.1f", hit.amount());
            Holo.text(g, font, s, (int) (w / 2.0 + x / z * k) - font.width(s) / 2,
                    (int) (h / 2.0 - y / z * k) - rise, Holo.AMBER);
        }

        for (Noise n : Lv.has("sound") ? NOISES : List.<Noise>of()) {
            double dx = n.pos().x - p.getX(), dz = n.pos().z - p.getZ();
            double yaw = Math.toRadians(p.getViewYRot(partial));
            double right = -dx * Math.cos(yaw) - dz * Math.sin(yaw);
            double forward = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
            double angle = Math.atan2(right, forward);
            int x = w / 2 + (int) (Math.sin(angle) * (w / 2 - 12));
            int y = h / 2 - (int) (Math.cos(angle) * (h / 2 - 12));
            y = Math.max(44, Math.min(h - 58, y));
            String s = n.name() + " " + (int) Math.sqrt(dx * dx + dz * dz);
            int tx = Math.max(4, Math.min(w - font.width(s) - 4, x - font.width(s) / 2));
            g.fill(x - 2, y - 2, x + 3, y + 3, 0xFF000000 | Holo.AMBER);
            Holo.text(g, font, s, tx, y + 6, Holo.AMBER);
        }
    }
}
