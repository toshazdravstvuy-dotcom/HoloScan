package com.holoscan.hud.client;

import com.holoscan.hud.Data;
import com.holoscan.hud.HoloScan;
import com.holoscan.hud.ModBlocks;
import com.holoscan.hud.Skills;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The hologram platform under an air jump, the scan wave and the ore markers. */
@Mod.EventBusSubscriber(modid = HoloScan.ID, value = Dist.CLIENT)
public final class Fx {
    private Fx() {}

    private static final ResourceLocation PLATFORM = new ResourceLocation(HoloScan.ID, "textures/fx/platform.png");
    private static final ResourceLocation WAVE = new ResourceLocation(HoloScan.ID, "textures/fx/wave.png");
    private static final long PLATFORM_MS = 2200, WAVE_MS = 1500, MARKERS_MS = 12000;

    // ---------------- in the world ----------------
    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        long now = System.currentTimeMillis();
        Data.platforms.removeIf(p -> now - p.start() > PLATFORM_MS);
        Data.Scan scan = Data.scan;
        boolean wave = scan != null && now - scan.start() < WAVE_MS;
        // while Airwalk runs, the ring follows the player along the panes
        Minecraft mc = Minecraft.getInstance();
        double airTop = Double.NaN;
        if (mc.player != null && mc.level != null && Data.activeUntil[Skills.actionIndex("airwalk")] > now) {
            BlockPos feet = mc.player.blockPosition();
            for (int dy = 0; dy <= 3; dy++) {
                BlockPos below = feet.below(dy);
                if (mc.level.getBlockState(below).is(ModBlocks.PLATFORM.get())) {
                    airTop = below.getY() + 1;
                    break;
                }
            }
        }
        if (Data.platforms.isEmpty() && !wave && Double.isNaN(airTop)) return;

        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE); // glow
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);

        for (Data.Platform p : Data.platforms) {
            long age = now - p.start();
            float alpha = Math.min(1f, age / 150f) * Math.min(1f, (PLATFORM_MS - age) / 700f);
            disc(pose, cam, PLATFORM, p.x(), p.y(), p.z(), 1.7f, age * 0.07f, alpha);
        }
        if (!Double.isNaN(airTop)) {
            Vec3 at = mc.player.getPosition(event.getPartialTick());
            disc(pose, cam, PLATFORM, at.x, airTop + 0.02, at.z, 1.7f, now * 0.03f, 0.8f);
        }
        if (wave) {
            float t = (now - scan.start()) / (float) WAVE_MS;
            disc(pose, cam, WAVE, scan.x(), scan.y(), scan.z(), Math.max(0.5f, scan.radius() * t), 0f, 0.9f * (1f - t));
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** A flat square with the texture, lying in the air. Both sides are visible. */
    private static void disc(PoseStack pose, Vec3 cam, ResourceLocation tex, double x, double y, double z,
                             float radius, float degrees, float alpha) {
        if (alpha <= 0.01f) return;
        RenderSystem.setShaderTexture(0, tex);
        pose.pushPose();
        pose.translate(x - cam.x, y - cam.y, z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(degrees));
        Matrix4f m = pose.last().pose();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        b.vertex(m, -radius, 0, -radius).color(0.30f, 1f, 0.43f, alpha).uv(0, 0).endVertex();
        b.vertex(m, -radius, 0, radius).color(0.30f, 1f, 0.43f, alpha).uv(0, 1).endVertex();
        b.vertex(m, radius, 0, radius).color(0.30f, 1f, 0.43f, alpha).uv(1, 1).endVertex();
        b.vertex(m, radius, 0, -radius).color(0.30f, 1f, 0.43f, alpha).uv(1, 0).endVertex();
        Tesselator.getInstance().end();
        pose.popPose();
    }

    // ---------------- on the screen ----------------
    private static int oreColor(Minecraft mc, BlockPos pos) {
        var key = ForgeRegistries.BLOCKS.getKey(mc.level.getBlockState(pos).getBlock());
        String n = key == null ? "" : key.getPath();
        if (n.contains("diamond")) return 0x55FFFF;
        if (n.contains("emerald")) return 0x33FF77;
        if (n.contains("gold")) return 0xFFD54A;
        if (n.contains("iron")) return 0xE8B48A;
        if (n.contains("copper")) return 0xFF9A55;
        if (n.contains("coal")) return 0xDDDDDD;
        if (n.contains("redstone")) return 0xFF4545;
        if (n.contains("lapis")) return 0x5A8DFF;
        if (n.contains("quartz")) return 0xF0F0F0;
        if (n.contains("debris")) return 0xC77A3A;
        return Holo.GREEN;
    }

    /** Brackets over ores, visible through walls. An ore appears when the wave reaches it. */
    static void overlay(GuiGraphics g, Font font, Minecraft mc, int w, int h) {
        Data.Scan scan = Data.scan;
        if (scan == null || mc.level == null) return;
        long age = System.currentTimeMillis() - scan.start();
        if (age > MARKERS_MS) {
            Data.scan = null;
            return;
        }
        float fade = age > MARKERS_MS - 2000 ? (MARKERS_MS - age) / 2000f : 1f;
        var camera = mc.gameRenderer.getMainCamera();
        Vector3f f = camera.getLookVector(), u = camera.getUpVector(), l = camera.getLeftVector();
        double k = h / 2.0 / Math.tan(Math.toRadians(ClientEvents.fov) / 2);
        Vec3 origin = new Vec3(scan.x(), scan.y(), scan.z());

        int index = 0;
        for (BlockPos pos : scan.ores()) {
            index++;
            Vec3 c = Vec3.atCenterOf(pos);
            double reach = c.distanceTo(origin) / scan.radius() * WAVE_MS;
            if (age < reach) continue;
            Vec3 rel = c.subtract(camera.getPosition());
            double z = rel.x * f.x() + rel.y * f.y() + rel.z * f.z();
            if (z < 0.5) continue;
            double sx = -(rel.x * l.x() + rel.y * l.y() + rel.z * l.z());
            double sy = rel.x * u.x() + rel.y * u.y() + rel.z * u.z();
            int px = (int) (w / 2.0 + sx / z * k), py = (int) (h / 2.0 - sy / z * k);
            if (px < -20 || px > w + 20 || py < -20 || py > h + 20) continue;

            int rgb = oreColor(mc, pos);
            int a = (int) (255 * fade);
            long since = (long) (age - reach);
            int s = (int) Math.max(3, Math.min(9, 110 / z)) + (since < 250 ? (int) (6 - since / 45) : 0);
            int col = Holo.argb(a, rgb), dim = Holo.argb(a / 4, rgb);
            g.fill(px - s - 1, py - s - 1, px + s + 2, py + s + 2, dim);
            // corner brackets
            for (int sxn = -1; sxn <= 1; sxn += 2) {
                for (int syn = -1; syn <= 1; syn += 2) {
                    int cx = px + sxn * s, cy = py + syn * s;
                    g.fill(Math.min(cx, cx - sxn * 3), cy, Math.max(cx, cx - sxn * 3) + 1, cy + 1, col);
                    g.fill(cx, Math.min(cy, cy - syn * 3), cx + 1, Math.max(cy, cy - syn * 3) + 1, col);
                }
            }
            g.fill(px, py, px + 1, py + 1, col);
            if (index <= 10)
                Holo.text(g, font, (int) c.distanceTo(origin) + "m", px + s + 3, py - 4, rgb);
        }
    }
}
