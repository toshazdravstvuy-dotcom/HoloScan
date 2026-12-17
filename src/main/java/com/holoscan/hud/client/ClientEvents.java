package com.holoscan.hud.client;

import com.holoscan.hud.Data;
import com.holoscan.hud.HoloScan;
import com.holoscan.hud.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Targeting, server requests and bow zoom. */
@Mod.EventBusSubscriber(modid = HoloScan.ID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    static double zoom = 1;
    static double fov = 70;
    static BlockPos lookedBlock;
    static LivingEntity lookedEntity;
    private static Double savedSensitivity;
    private static int ticks;

    /** The bow being drawn, or the crossbow being loaded or held loaded. Empty otherwise. */
    static ItemStack weapon(Minecraft mc) {
        if (mc.player == null) return ItemStack.EMPTY;
        if (mc.player.isUsingItem()) {
            ItemStack used = mc.player.getUseItem();
            return used.getItem() instanceof BowItem || used.getItem() instanceof CrossbowItem ? used : ItemStack.EMPTY;
        }
        for (ItemStack s : new ItemStack[] {mc.player.getMainHandItem(), mc.player.getOffhandItem()})
            if (s.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(s)) return s;
        return ItemStack.EMPTY;
    }

    /** A loaded crossbow zooms only while sneaking, so the wheel still switches slots. */
    static boolean zooming(Minecraft mc) {
        return !weapon(mc).isEmpty() && (mc.player.isUsingItem() || mc.player.isShiftKeyDown());
    }

    static boolean serverHasMod(Minecraft mc) {
        return mc.getConnection() != null && Network.CHANNEL.isRemotePresent(mc.getConnection().getConnection());
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null || mc.level == null) return;
        ticks++;
        Alerts.tick(mc);
        adjustSensitivity(mc);

        BlockPos previous = lookedBlock;
        lookedBlock = null;
        lookedEntity = null;
        Entity camera = mc.getCameraEntity();
        if (camera == null) return;

        Vec3 eye = camera.getEyePosition();
        Vec3 look = camera.getViewVector(1f);
        HitResult wall = camera.pick(32, 1f, false);
        double limit = wall.getType() == HitResult.Type.MISS ? 32 : wall.getLocation().distanceTo(eye);
        Vec3 end = eye.add(look.scale(limit));
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.level, camera, eye, end,
                camera.getBoundingBox().expandTowards(look.scale(limit)).inflate(1),
                e -> e instanceof LivingEntity && !e.isSpectator() && !e.isInvisible());
        if (hit != null) lookedEntity = (LivingEntity) hit.getEntity();
        else if (mc.hitResult instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK)
            lookedBlock = b.getBlockPos();

        if (!serverHasMod(mc)) return;
        boolean changed = lookedBlock != null && !lookedBlock.equals(previous);
        if (lookedBlock != null && (changed || ticks % 10 == 0))
            Network.CHANNEL.sendToServer(new Network.AskBlock(lookedBlock));
        if (lookedEntity instanceof Animal && ticks % 10 == 0)
            Network.CHANNEL.sendToServer(new Network.AskAnimal(lookedEntity.getId()));
    }

    /** Slower mouse while zoomed; the player's own value is put back afterwards. */
    private static void adjustSensitivity(Minecraft mc) {
        if (zooming(mc) && zoom > 1 && mc.screen == null) {
            if (savedSensitivity == null) savedSensitivity = mc.options.sensitivity().get();
            double curve = (savedSensitivity * 0.6 + 0.2) / Math.cbrt(zoom);
            mc.options.sensitivity().set(Math.max(0, (curve - 0.2) / 0.6));
        } else {
            restoreSensitivity(mc);
        }
    }

    private static void restoreSensitivity(Minecraft mc) {
        if (savedSensitivity != null) {
            mc.options.sensitivity().set(savedSensitivity);
            savedSensitivity = null;
        }
    }

    @SubscribeEvent
    public static void onScreen(ScreenEvent.Opening event) {
        restoreSensitivity(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        restoreSensitivity(Minecraft.getInstance());
        Data.clear();
        Alerts.clear();
        zoom = 1;
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (!zooming(Minecraft.getInstance())) return;
        zoom = Math.max(1, Math.min(10, zoom + Math.signum(event.getScrollDelta())));
        event.setCanceled(true); // keep the bow selected
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return; // leave the hand alone
        if (zooming(Minecraft.getInstance())) event.setFOV(event.getFOV() / zoom);
        fov = event.getFOV();
    }

    @SubscribeEvent
    public static void onVanillaOverlay(RenderGuiOverlayEvent.Pre event) {
        // effects are listed in our own panel
        if (event.getOverlay().id().equals(VanillaGuiOverlay.POTION_ICONS.id())) event.setCanceled(true);
    }
}
