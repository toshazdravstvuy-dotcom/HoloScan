package com.holoscan.hud;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Where experience comes from, and housekeeping for the skill data. */
@Mod.EventBusSubscriber(modid = HoloScan.ID)
public final class SkillEvents {
    private SkillEvents() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) SkillData.sync(p);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) SkillData.forget(p);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) SkillData.sync(p);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) SkillData.sync(p);
    }

    /** The new body after death or leaving the End gets the old data. */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        if (old.contains(SkillData.KEY, 10))
            event.getEntity().getPersistentData().put(SkillData.KEY, old.getCompound(SkillData.KEY).copy());
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        Airwalk.tick(p);
        if (p.tickCount % 20 == 0) SkillData.flush(p);
        if (p.tickCount % 1200 == 600) SkillData.addXp(p, 6); // time spent playing
    }

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (event.getAdvancement().getDisplay() != null) SkillData.addXp(p, 60); // recipes are not counted
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() == p) return;
        if (!(event.getEntity() instanceof Enemy)) return;
        SkillData.addXp(p, event.getEntity().getMaxHealth() >= 100 ? 200 : 8);
    }

    @SubscribeEvent
    public static void onMine(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer p) || p.isCreative()) return;
        if (event.getState().is(Tags.Blocks.ORES)) SkillData.addXp(p, 5);
    }

    @SubscribeEvent
    public static void onXp(PlayerXpEvent.XpChange event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getAmount() <= 0) return;
        SkillData.addXp(p, Math.max(1, event.getAmount() / 2));
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && SkillData.consumeProtection(p)) event.setCanceled(true);
    }

    /** /holoscan points add|set <players> <amount>, /holoscan reset <players> */
    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("holoscan")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("points")
                        .then(Commands.literal("add").then(Commands.argument("players", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 10000))
                                        .executes(ctx -> givePoints(ctx, false)))))
                        .then(Commands.literal("set").then(Commands.argument("players", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0, 10000))
                                        .executes(ctx -> givePoints(ctx, true))))))
                .then(Commands.literal("reset").then(Commands.argument("players", EntityArgument.players())
                        .executes(ctx -> {
                            Collection<ServerPlayer> list = EntityArgument.getPlayers(ctx, "players");
                            for (ServerPlayer p : list) SkillData.reset(p);
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable("holoscan.cmd.reset", list.size()), true);
                            return list.size();
                        }))));
    }

    private static int givePoints(CommandContext<CommandSourceStack> ctx, boolean set) throws CommandSyntaxException {
        int amount = IntegerArgumentType.getInteger(ctx, "amount");
        Collection<ServerPlayer> list = EntityArgument.getPlayers(ctx, "players");
        for (ServerPlayer p : list) {
            if (set) SkillData.setPoints(p, amount);
            else SkillData.addPoints(p, amount);
        }
        ctx.getSource().sendSuccess(
                () -> Component.translatable(set ? "holoscan.cmd.set" : "holoscan.cmd.add", amount, list.size()), true);
        return list.size();
    }
}
