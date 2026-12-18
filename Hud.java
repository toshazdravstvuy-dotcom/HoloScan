package com.holoscan.hud.client;

import com.holoscan.hud.Common;
import com.holoscan.hud.Data;
import com.holoscan.hud.HoloScan;
import com.holoscan.hud.Skills;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;

final class Hud {
    private Hud() {}

    private static final int LEFT_W = 132, RIGHT_W = 172, M = 8;
    private static Object target;
    private static long targetSince;
    private static GlobalPos reachedDeath;

    private static String tr(String key, Object... args) {
        return Component.translatable("holoscan." + key, args).getString();
    }

    static void render(GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.options.hideGui || mc.options.renderDebug) return;

        // shrink on small windows so both columns fit
        float scale = (float) (Math.min(1.0, Math.min(height / 360.0, width / 520.0)) * HoloScan.SCALE.get());
        int w = (int) (width / scale), h = (int) (height / scale);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1f);
        Font font = mc.font;

        boolean hasCompass = carries(p, Items.COMPASS, Data.enderCompass);
        int topY = M;
        if (hasCompass && Lv.has("compass")) {
            compass(g, font, p, partial, w);
            topY = M + 22;
        }
        if (hasCompass && Lv.has("coords")) coords(g, font, p, w, topY);
        int y = world(g, font, mc, p, M);
        if (Lv.has("gear")) y = equipment(g, font, p, y);
        if (Lv.has("held")) y = heldItem(g, font, p, y);
        if (Lv.has("effects")) effects(g, font, p, y);

        int ry = M;
        if (HoloScan.allowed(HoloScan.RADAR) && Lv.has("radar")) ry = radar(g, font, p, partial, w, ry);
        target(g, font, mc, w - RIGHT_W - M, ry);
        actions(g, font, w, h);

        g.pose().popPose();
        ItemStack weapon = ClientEvents.weapon(mc);
        Alerts.render(g, font, mc, partial, width, height);
        Fx.overlay(g, font, mc, width, height);
        if (!weapon.isEmpty()) sight(g, font, mc, p, weapon, partial, width, height);
    }

    // ---------------- top centre: compass tape ----------------
    private static void compass(GuiGraphics g, Font font, LocalPlayer p, float partial, int w) {
        int cw = Math.min(160, w - LEFT_W - RIGHT_W - 4 * M);
        if (cw < 60) return;
        int x = (w - cw) / 2;
        Holo.panel(g, font, x, M, cw, 16, Holo.GREEN, null, 1f);
        float heading = ((p.getViewYRot(partial) + 180f) % 360f + 360f) % 360f; // 0 = north
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        for (int deg = 0; deg < 360; deg += 15) {
            float diff = ((deg - heading + 540f) % 360f) - 180f;
            int px = x + cw / 2 + Math.round(diff * cw / 150f);
            if (px < x + 8 || px > x + cw - 8) continue;
            if (deg % 45 == 0) {
                String s = tr("dir." + names[deg / 45]);
                Holo.text(g, font, s, px - font.width(s) / 2, M + 4, deg == 0 ? Holo.WHITE : Holo.GREEN);
            } else {
                g.fill(px, M + 6, px + 1, M + 11, Holo.argb(0x99, Holo.GREEN));
            }
        }
        g.fill(x + cw / 2, M + 13, x + cw / 2 + 1, M + 18, 0xFF000000 | Holo.WHITE);
    }

    /** Coordinates, drawn under the compass tape (or at the top if the tape is locked). */
    private static void coords(GuiGraphics g, Font font, LocalPlayer p, int w, int y) {
        BlockPos at = p.blockPosition();
        String xyz = "XYZ " + at.getX() + " " + at.getY() + " " + at.getZ();
        int tw = font.width(xyz) + 12;
        Holo.panel(g, font, (w - tw) / 2, y, tw, 14, Holo.GREEN, null, 1f);
        Holo.text(g, font, xyz, (w - tw) / 2 + 6, y + 3, Holo.GREEN);
    }

    // ---------------- left column ----------------
    private static boolean carries(LocalPlayer p, Item item, boolean inEnder) {
        return inEnder || Common.contains(p.getInventory(), item, true);
    }

    private static int world(GuiGraphics g, Font font, Minecraft mc, LocalPlayer p, int y) {
        Level level = mc.level;
        BlockPos pos = p.blockPosition();
        List<String> lines = new java.util.ArrayList<>();
        if (Lv.has("biome")) level.getBiome(pos).unwrapKey().ifPresent(k -> lines.add(Component.translatable(
                "biome." + k.location().getNamespace() + "." + k.location().getPath()).getString()));
        long day = level.getDayTime() % 24000;
        if (Lv.has("time") && carries(p, Items.CLOCK, Data.enderClock))
            lines.add(tr("time", String.format("%02d:%02d", (day / 1000 + 6) % 24, (day % 1000) * 60 / 1000)));

        int block = level.getBrightness(LightLayer.BLOCK, pos);
        int sky = level.getBrightness(LightLayer.SKY, pos);
        boolean dark = sky <= 7 || level.isThundering() || (day > 13000 && day < 23000);
        boolean spawn = Lv.has("light") && block == 0 && dark;
        if (Lv.has("light")) lines.add(tr("light", block, sky));
        if (spawn) lines.add(tr("spawn"));

        GlobalPos death = p.getLastDeathLocation().orElse(null);
        if (Lv.has("death") && death != null && !death.equals(reachedDeath)) {
            if (death.dimension() != level.dimension()) {
                lines.add(tr("death.other", death.dimension().location().getPath()));
            } else {
                double dx = death.pos().getX() + 0.5 - p.getX(), dz = death.pos().getZ() + 0.5 - p.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist < 4 && Math.abs(death.pos().getY() - p.getY()) < 4) reachedDeath = death;
                double bearing = Math.toDegrees(Math.atan2(-dx, dz));
                double rel = ((bearing - p.getYRot()) % 360 + 540) % 360 - 180;
                String arrow = Math.abs(rel) < 25 ? "^" : Math.abs(rel) > 155 ? "v" : rel > 0 ? ">>" : "<<";
                lines.add(tr("death", arrow, (int) dist));
            }
        }

        if (lines.isEmpty()) return y;
        int h = 16 + lines.size() * 10 + 10;
        Holo.panel(g, font, M, y, LEFT_W, h, spawn ? Holo.AMBER : Holo.GREEN, "HOLOSCAN", 1f);
        int ly = y + 16;
        for (String s : lines) {
            Holo.text(g, font, font.plainSubstrByWidth(s, LEFT_W - 8), M + 4, ly, Holo.GREEN);
            ly += 10;
        }
        Holo.wave(g, M + 4, ly, LEFT_W - 8, spawn ? Holo.AMBER : Holo.GREEN);
        return y + h + 6;
    }

    private static float durability(ItemStack s) {
        return (s.getMaxDamage() - s.getDamageValue()) / (float) s.getMaxDamage();
    }

    private static int equipment(GuiGraphics g, Font font, LocalPlayer p, int y) {
        List<ItemStack> list = new java.util.ArrayList<>();
        for (int i = 3; i >= 0; i--) list.add(p.getInventory().armor.get(i));
        list.add(p.getMainHandItem());
        list.add(p.getOffhandItem());
        list.removeIf(ItemStack::isEmpty);
        if (list.isEmpty()) return y;

        int color = Holo.GREEN;
        for (ItemStack s : list)
            if (s.isDamageableItem() && durability(s) <= 0.15f) color = Holo.RED;
        int h = 16 + list.size() * 17;
        Holo.panel(g, font, M, y, LEFT_W, h, color, tr("gear"), 1f);
        int ly = y + 15;
        for (ItemStack s : list) {
            g.renderItem(s, M + 4, ly);
            if (s.isDamageableItem()) {
                float f = durability(s);
                int c = Holo.level(f);
                boolean blink = f <= 0.15f && System.currentTimeMillis() % 600 < 300;
                if (!blink) Holo.text(g, font, (int) Math.ceil(f * 100) + "%", M + 24, ly + 2, c);
                Holo.bar(g, M + 24, ly + 12, LEFT_W - 30, f, c);
            } else {
                Holo.text(g, font, "x" + s.getCount(), M + 24, ly + 4, Holo.GREEN);
            }
            ly += 17;
        }
        return y + h + 6;
    }

    /** Enchantment lines taken from the tooltip, so other mods' levels, rarity and colors are kept. */
    private static List<Component> enchantLines(ItemStack s) {
        Map<Enchantment, Integer> ench = EnchantmentHelper.getEnchantments(s);
        if (ench.isEmpty()) return List.of();
        List<String> names = ench.keySet().stream()
                .map(e -> Component.translatable(e.getDescriptionId()).getString()).toList();
        return s.getTooltipLines(Minecraft.getInstance().player, TooltipFlag.Default.NORMAL).stream()
                .skip(1)
                .filter(line -> names.stream().anyMatch(n -> line.getString().contains(n)))
                .toList();
    }

    private static List<FormattedCharSequence> wrap(Font font, List<Component> lines, int width) {
        List<FormattedCharSequence> out = new java.util.ArrayList<>();
        for (Component c : lines) out.addAll(font.split(c, width));
        return out;
    }

    /** Tool picked in the hotbar: enchantments and durability. */
    private static int heldItem(GuiGraphics g, Font font, LocalPlayer p, int y) {
        ItemStack s = p.getMainHandItem();
        if (s.isEmpty()) return y;
        List<FormattedCharSequence> ench = wrap(font, enchantLines(s), LEFT_W - 8);
        if (!s.isDamageableItem() && ench.isEmpty()) return y;
        int color = s.isDamageableItem() ? Holo.level(durability(s)) : Holo.GREEN;
        int rows = ench.size() + (s.isDamageableItem() ? 1 : 0);
        int h = 17 + rows * 10;
        Holo.panel(g, font, M, y, LEFT_W, h, color, s.getHoverName().getString(), 1f);
        int ly = y + 16;
        if (s.isDamageableItem()) {
            Holo.text(g, font, tr("durability", (int) Math.ceil(durability(s) * 100),
                    s.getMaxDamage() - s.getDamageValue(), s.getMaxDamage()), M + 4, ly, color);
            ly += 10;
        }
        for (FormattedCharSequence line : ench) {
            g.drawString(font, line, M + 4, ly, 0xFF000000 | Holo.WHITE, false);
            ly += 10;
        }
        return y + h + 6;
    }

    private static void effects(GuiGraphics g, Font font, LocalPlayer p, int y) {
        List<MobEffectInstance> list = new java.util.ArrayList<>(p.getActiveEffects());
        if (list.isEmpty()) return;
        int h = 17 + list.size() * 10;
        Holo.panel(g, font, M, y, LEFT_W, h, Holo.GREEN, tr("effects"), 1f);
        int ly = y + 16;
        for (MobEffectInstance e : list) {
            String time = e.isInfiniteDuration() ? "--:--" : MobEffectUtil.formatDuration(e, 1f).getString();
            String name = e.getEffect().getDisplayName().getString();
            if (e.getAmplifier() > 0) name += " " + (e.getAmplifier() + 1);
            int color = !e.getEffect().isBeneficial() ? Holo.RED
                    : !e.isInfiniteDuration() && e.getDuration() < 200 ? Holo.AMBER : Holo.GREEN;
            Holo.text(g, font, font.plainSubstrByWidth(name, LEFT_W - 44), M + 4, ly, color);
            Holo.text(g, font, time, M + LEFT_W - 4 - font.width(time), ly, color);
            ly += 10;
        }
    }

    // ---------------- right column ----------------
    private static int radar(GuiGraphics g, Font font, LocalPlayer p, float partial, int w, int y) {
        int size = 72, x = w - size - M, cx = x + size / 2, cy = y + size / 2;
        int range = Skills.radar(Lv.level("radar"));
        Holo.panel(g, font, x, y, size, size, Holo.GREEN, null, 1f);
        g.fill(cx, y + 3, cx + 1, y + size - 3, Holo.argb(0x44, Holo.GREEN));
        g.fill(x + 3, cy, x + size - 3, cy + 1, Holo.argb(0x44, Holo.GREEN));
        double sweep = (System.currentTimeMillis() % 3000) / 3000.0 * Math.PI * 2;
        for (int r = 2; r < size / 2 - 3; r += 2) {
            int sx = cx + (int) (Math.cos(sweep) * r), sy = cy + (int) (Math.sin(sweep) * r);
            g.fill(sx, sy, sx + 1, sy + 1, Holo.argb(0x99, Holo.GREEN));
        }
        double yaw = Math.toRadians(p.getViewYRot(partial));
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(range, 16, range), e -> e != p && !e.isInvisible() && !e.isSpectator())) {
            double dx = e.getX() - p.getX(), dz = e.getZ() - p.getZ();
            double right = -dx * Math.cos(yaw) - dz * Math.sin(yaw);
            double forward = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
            int px = cx + (int) (right * (size / 2 - 4) / range), py = cy - (int) (forward * (size / 2 - 4) / range);
            if (px < x + 2 || px > x + size - 3 || py < y + 2 || py > y + size - 3) continue;
            int color = e instanceof Player ? Holo.WHITE : e instanceof Enemy ? Holo.RED : Holo.GREEN;
            g.fill(px - 1, py - 1, px + 2, py + 2, 0xFF000000 | color);
        }
        g.fill(cx - 1, cy - 2, cx + 2, cy + 2, 0xFF000000 | Holo.AMBER);
        return y + size + 6;
    }

    private static float open(Object current) {
        if (!current.equals(target)) {
            target = current;
            targetSince = System.currentTimeMillis();
        }
        return (System.currentTimeMillis() - targetSince) / 160f;
    }

    private static void target(GuiGraphics g, Font font, Minecraft mc, int x, int y) {
        if (ClientEvents.lookedEntity != null) mob(g, font, mc.player, ClientEvents.lookedEntity, x, y);
        else if (ClientEvents.lookedBlock != null) block(g, font, mc, ClientEvents.lookedBlock, x, y);
        else target = null;
    }

    private static void mob(GuiGraphics g, Font font, LocalPlayer p, LivingEntity e, int x, int y) {
        float open = open(e.getId());
        boolean hostile = e instanceof Enemy;
        String type = tr(e instanceof Player ? "type.player" : hostile ? "type.hostile" : "type.passive");
        String breeding = null;
        if (e instanceof Animal && Lv.has("breeding")) {
            Data.AnimalReply a = Data.animal;
            if (e.isBaby()) breeding = tr("animal.baby");
            else if (a != null && a.id() == e.getId())
                breeding = a.inLove() ? tr("animal.love")
                        : a.age() == 0 ? tr("animal.ready") : tr("animal.wait", a.age() / 20);
        }
        int color = hostile ? Holo.RED : Holo.GREEN;
        Holo.panel(g, font, x, y, RIGHT_W, breeding == null ? 58 : 68, color, e.getDisplayName().getString(), open);
        if (open < 1f) return;
        Holo.text(g, font, tr("type", type), x + 4, y + 16, color);
        Holo.text(g, font, tr("distance", String.format("%.1f", p.distanceTo(e))), x + 4, y + 26, color);
        float f = e.getHealth() / e.getMaxHealth();
        Holo.text(g, font, tr("health", String.format("%.1f", e.getHealth()),
                String.format("%.0f", e.getMaxHealth())), x + 4, y + 36, Holo.level(f));
        Holo.bar(g, x + 4, y + 49, RIGHT_W - 8, f, Holo.level(f));
        if (breeding != null) Holo.text(g, font, breeding, x + 4, y + 56, Holo.WHITE);
    }

    private static String crop(BlockState s) {
        Block b = s.getBlock();
        if (!(b instanceof CropBlock || b instanceof StemBlock || b instanceof NetherWartBlock
                || b instanceof CocoaBlock || b instanceof SweetBerryBushBlock)) return null;
        for (Property<?> prop : s.getProperties()) {
            if (prop instanceof IntegerProperty age && age.getName().equals("age")) {
                int max = age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(1);
                int now = s.getValue(age);
                return now >= max ? tr("crop.ripe") : tr("crop.growing", now * 100 / max);
            }
        }
        return null;
    }

    private static int slots(GuiGraphics g, Font font, List<ItemStack> items, int columns, int x, int y) {
        for (int i = 0; i < items.size(); i++) {
            int sx = x + i % columns * 18, sy = y + i / columns * 18;
            g.fill(sx, sy, sx + 17, sy + 17, Holo.argb(0x2A, Holo.GREEN));
            ItemStack s = items.get(i);
            if (s.isEmpty()) continue;
            g.renderItem(s, sx, sy);
            g.renderItemDecorations(font, s, sx, sy);
        }
        return y + (items.size() + columns - 1) / columns * 18;
    }

    private static boolean isBook(ItemStack s) {
        return s.getItem() instanceof BookItem || s.getItem() instanceof EnchantedBookItem
                || s.getItem() instanceof WrittenBookItem || s.getItem() instanceof WritableBookItem
                || s.getItem() instanceof KnowledgeBookItem;
    }

    private static List<Component> describeBook(ItemStack s) {
        List<Component> out = new java.util.ArrayList<>();
        String name = s.getHoverName().getString();
        if (s.is(Items.WRITTEN_BOOK) && s.hasTag()) name += " - " + s.getTag().getString("author");
        out.add(Component.literal(name));
        out.addAll(enchantLines(s));
        return out;
    }

    private static List<FormattedCharSequence> bookLines(Font font, List<ItemStack> items) {
        List<Component> all = new java.util.ArrayList<>();
        for (ItemStack s : items) if (isBook(s)) all.addAll(describeBook(s));
        if (all.isEmpty()) all.add(Component.literal(tr("nobooks")));
        return wrap(font, all, RIGHT_W - 8);
    }

    /** Text of the page the lectern is open at. */
    private static List<Component> pageLines(ItemStack book, int page) {
        List<Component> out = new java.util.ArrayList<>();
        if (!book.hasTag()) return out;
        ListTag pages = book.getTag().getList("pages", Tag.TAG_STRING);
        if (page < 0 || page >= pages.size()) return out;
        out.add(Component.literal(tr("page", page + 1, pages.size())));
        String raw = pages.getString(page);
        Component text = null;
        if (book.is(Items.WRITTEN_BOOK)) { // signed books store pages as JSON
            try {
                text = Component.Serializer.fromJson(raw);
            } catch (RuntimeException e) {
                text = null;
            }
        }
        out.add(text != null ? text : Component.literal(raw));
        return out;
    }

    private static List<Component> brewLines(Data.BlockReply reply) {
        List<Component> out = new java.util.ArrayList<>();
        int left = reply.cook();
        out.add(Component.literal(left > 0 ? tr("brew.on", (400 - left) * 100 / 400, (left + 19) / 20) : tr("brew.off")));
        out.add(Component.literal(tr("brew.fuel", reply.burn())));
        List<ItemStack> items = reply.items();
        if (items.size() < 4) return out;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 3; i++) {
            ItemStack result = BrewingRecipeRegistry.getOutput(items.get(i), items.get(3));
            if (result.isEmpty()) continue;
            String name = result.getHoverName().getString();
            if (!seen.add(name)) continue;
            out.add(Component.literal("> " + name));
            for (MobEffectInstance e : PotionUtils.getMobEffects(result)) {
                String line = "  " + e.getEffect().getDisplayName().getString();
                if (e.getAmplifier() > 0) line += " " + (e.getAmplifier() + 1);
                if (e.getDuration() > 20) line += " " + MobEffectUtil.formatDuration(e, 1f).getString();
                out.add(Component.literal(line));
            }
        }
        return out;
    }

    /** Bookshelf count as the vanilla enchanting table sees it. */
    private static int shelves(Level level, BlockPos pos) {
        float power = 0;
        for (BlockPos offset : EnchantmentTableBlock.BOOKSHELF_OFFSETS) {
            if (EnchantmentTableBlock.isValidBookShelf(level, pos, offset)) {
                BlockPos at = pos.offset(offset);
                power += level.getBlockState(at).getEnchantPowerBonus(level, at);
            }
        }
        return Math.min(15, (int) power);
    }

    private static void block(GuiGraphics g, Font font, Minecraft mc, BlockPos pos, int x, int y) {
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return;
        float open = open(pos);
        Data.BlockReply reply = Data.block != null && Data.block.pos().equals(pos) ? Data.block : null;
        boolean server = ClientEvents.serverHasMod(mc);

        boolean infested = state.getBlock() instanceof InfestedBlock && HoloScan.allowed(HoloScan.INFESTED)
                && Lv.has("infested");
        int signal = reply != null ? reply.signal() : Common.signal(mc.level, pos, state);
        String crop = Lv.has("crop") ? crop(state) : null;
        String tool = BlockFacts.toolKey(state);
        String tier = BlockFacts.tierKey(state);
        boolean storage = reply != null && reply.status() != Data.NONE;

        List<String> lines = new java.util.ArrayList<>();
        if (Lv.has("blockinfo")) {
            lines.add(tr("tool", tr("tool." + tool)));
            if (tier != null) lines.add(tr("tier", tr("tier." + tier)));
        }
        if (infested) lines.add(tr("infested"));
        if (Lv.has("signal") && (signal > 0 || state.isSignalSource())) lines.add(tr("signal", signal));
        if (crop != null) lines.add(crop);
        if (Lv.has("anvil") && state.is(Blocks.ANVIL)) lines.add(tr("anvil", 0));
        if (Lv.has("anvil") && state.is(Blocks.CHIPPED_ANVIL)) lines.add(tr("anvil", 33));
        if (Lv.has("anvil") && state.is(Blocks.DAMAGED_ANVIL)) lines.add(tr("anvil", 66));
        if (Lv.has("table") && state.getBlock() instanceof EnchantmentTableBlock) {
            int n = shelves(mc.level, pos);
            lines.add(tr("table.shelves", n));
            lines.add(tr("table.level", 8 + n / 2 + n));
        }

        List<ItemStack> crafts = storage || !Lv.has("crafts") ? List.of() : BlockFacts.crafts(state.getBlock().asItem());
        List<Data.Drop> drops = reply == null || storage || !Lv.has("drops") ? List.of() : reply.drops();

        boolean showDrops = Lv.has("drops") && (reply != null || !server);
        if (lines.isEmpty() && !storage && crafts.isEmpty() && !showDrops) return;

        // height first, then draw
        int h = 16 + lines.size() * 10;
        int rows = 0;
        boolean books = false;
        List<FormattedCharSequence> extra = List.of();
        if (storage && reply.status() == Data.ITEMS) {
            books = state.getBlock() instanceof ChiseledBookShelfBlock || state.getBlock() instanceof LecternBlock;
            rows = (reply.items().size() + reply.columns() - 1) / reply.columns();
            h += rows * 18 + 4;
            boolean brewing = state.getBlock() instanceof BrewingStandBlock;
            if (books) extra = bookLines(font, reply.items());
            if (state.getBlock() instanceof LecternBlock && !reply.items().isEmpty()) {
                List<FormattedCharSequence> all = new java.util.ArrayList<>(extra);
                all.addAll(wrap(font, pageLines(reply.items().get(0), reply.cook()), RIGHT_W - 8));
                extra = all.subList(0, Math.min(all.size(), 20)); // keep the panel on screen
            }
            if (brewing) extra = wrap(font, brewLines(reply), RIGHT_W - 8);
            if (reply.cookTotal() > 0 && !brewing) h += 14;
            h += 10 * extra.size();
        } else if (storage) {
            h += 12;
        } else {
            if (!crafts.isEmpty()) h += 11 + Math.min(2, (crafts.size() + 8) / 9) * 18;
            if (showDrops) h += reply != null ? 11 + Math.max(1, drops.size()) * 18 : 11;
        }

        int color = infested ? Holo.RED : Holo.GREEN;
        Holo.panel(g, font, x, y, RIGHT_W, h + 3, color, state.getBlock().getName().getString(), open);
        if (open < 1f) return;
        int ly = y + 16;
        for (String s : lines) {
            Holo.text(g, font, font.plainSubstrByWidth(s, RIGHT_W - 8), x + 4, ly, color);
            ly += 10;
        }

        if (storage) {
            if (reply.status() != Data.ITEMS) {
                Holo.text(g, font, tr(reply.status() == Data.LOCKED ? "locked" : "unopened"), x + 4, ly, Holo.AMBER);
                return;
            }
            ly = slots(g, font, reply.items(), reply.columns(), x + 5, ly + 2) + 2;
            if (reply.cookTotal() > 0 && !(state.getBlock() instanceof BrewingStandBlock)) {
                Holo.text(g, font, tr(reply.burn() > 0 ? "furnace.on" : "furnace.off"), x + 4, ly, Holo.GREEN);
                Holo.bar(g, x + 4, ly + 10, RIGHT_W - 8, reply.cook() / (float) reply.cookTotal(), Holo.AMBER);
                ly += 14;
            }
            for (FormattedCharSequence line : extra) {
                g.drawString(font, line, x + 4, ly, 0xFF000000 | Holo.WHITE, false);
                ly += 10;
            }
            return;
        }

        if (!crafts.isEmpty()) {
            Holo.text(g, font, tr("crafts", crafts.size()), x + 4, ly, Holo.WHITE);
            // two pages of 18 at most are shown; long lists rotate
            int pages = (crafts.size() + 17) / 18;
            int from = (int) (System.currentTimeMillis() / 2000 % pages) * 18;
            slots(g, font, crafts.subList(from, Math.min(crafts.size(), from + 18)), 9, x + 5, ly + 10);
            ly += 11 + Math.min(2, (crafts.size() + 8) / 9) * 18;
        }
        if (showDrops && reply != null) {
            Holo.text(g, font, tr("drops"), x + 4, ly, Holo.WHITE);
            ly += 10;
            if (drops.isEmpty()) Holo.text(g, font, tr("nodrops"), x + 4, ly + 4, Holo.AMBER);
            for (Data.Drop d : drops) {
                g.renderItem(d.stack(), x + 5, ly);
                String count = d.min() == d.max() ? "x" + d.min() : "x" + d.min() + "-" + d.max();
                if (d.percent() < 100) count += "  ~" + d.percent() + "%";
                Holo.text(g, font, count, x + 26, ly + 4, Holo.GREEN);
                ly += 18;
            }
        } else if (showDrops) {
            Holo.text(g, font, tr("noserver"), x + 4, ly, Holo.AMBER);
        }
    }

    // ---------------- actions: Scan, Dash, Leap, Airwalk ----------------
    private static void actions(GuiGraphics g, Font font, int w, int h) {
        List<String> owned = new java.util.ArrayList<>();
        for (String id : Skills.ACTIONS) if (Lv.has(id)) owned.add(id);
        if (owned.isEmpty()) return;
        int pw = 138, ph = 17 + owned.size() * 14;
        int x = w - pw - M, y = h - ph - M;
        Holo.panel(g, font, x, y, pw, ph, Holo.GREEN, tr("actions"), 1f);
        long now = System.currentTimeMillis();
        int ly = y + 16;
        for (String id : owned) {
            int i = Skills.actionIndex(id);
            int level = Lv.level(id);
            int max = Skills.uses(id, level);
            long wait = Data.readyAt[i] - now, active = Data.activeUntil[i] - now;
            boolean running = Data.activeUntil[i] > 0 && active > 0;
            boolean cooling = Data.readyAt[i] > 0 && wait > 0;
            int charges = Data.readyAt[i] > 0 && wait <= 0 ? max : Math.min(Data.charges[i], max);
            long total = (id.equals("airwalk") ? HoloScan.airwalkCooldownSeconds() : HoloScan.cooldownSeconds()) * 1000L;
            String key = Keys.of(id).getTranslatedKeyMessage().getString();
            int color = running ? Holo.WHITE : cooling ? Holo.AMBER : charges > 0 ? Holo.GREEN : Holo.RED;
            Holo.text(g, font, "[" + key + "] " + tr("skill." + id), x + 4, ly, color);
            String right = running ? String.format("%d s", active / 1000 + 1)
                    : cooling ? String.format("%d:%02d", wait / 60000, wait / 1000 % 60) : charges + "/" + max;
            Holo.text(g, font, right, x + pw - 4 - font.width(right), ly, color);
            if (running) Holo.bar(g, x + 4, ly + 10, pw - 8, active / (Skills.airwalkSeconds(level) * 1000f), Holo.WHITE);
            else if (cooling) Holo.bar(g, x + 4, ly + 10, pw - 8, 1f - wait / (float) total, Holo.AMBER);
            ly += 14;
        }
    }

    // ---------------- bow sight ----------------
    private static double[] project(Minecraft mc, Vec3 point, int w, int h) {
        var camera = mc.gameRenderer.getMainCamera();
        Vec3 rel = point.subtract(camera.getPosition());
        Vector3f f = camera.getLookVector(), u = camera.getUpVector(), l = camera.getLeftVector();
        double z = rel.x * f.x() + rel.y * f.y() + rel.z * f.z();
        if (z < 0.1) return null;
        double sx = -(rel.x * l.x() + rel.y * l.y() + rel.z * l.z());
        double sy = rel.x * u.x() + rel.y * u.y() + rel.z * u.z();
        double k = h / 2.0 / Math.tan(Math.toRadians(ClientEvents.fov) / 2);
        return new double[] {w / 2.0 + sx / z * k, h / 2.0 - sy / z * k};
    }

    private static void sight(GuiGraphics g, Font font, Minecraft mc, LocalPlayer p, ItemStack weapon, float partial,
                              int w, int h) {
        int cx = w / 2, cy = h / 2, c = Holo.argb(0xDD, Holo.GREEN);
        int r = Math.min(w, h) / 5;
        if (Lv.has("sight")) {
            for (int i = 0; i < 72; i++) {
                double a = i * Math.PI / 36 + System.currentTimeMillis() / 4000.0;
                int px = cx + (int) (Math.cos(a) * r), py = cy + (int) (Math.sin(a) * r);
                g.fill(px, py, px + 1, py + 1, c);
            }
            g.fill(cx - r, cy, cx - 8, cy + 1, c);
            g.fill(cx + 8, cy, cx + r, cy + 1, c);
            g.fill(cx, cy + 8, cx + 1, cy + r, c);
        }

        boolean crossbow = weapon.getItem() instanceof CrossbowItem;
        boolean loaded = crossbow && CrossbowItem.isCharged(weapon);
        boolean firework = loaded && CrossbowItem.containsChargedProjectile(weapon, Items.FIREWORK_ROCKET);
        float power = !crossbow ? BowItem.getPowerForTime(p.getTicksUsingItem())
                : loaded ? 1f : Math.min(1f, p.getTicksUsingItem() / (float) CrossbowItem.getChargeDuration(weapon));
        double speed = crossbow ? 3.15 : power * 3.0;
        if (Lv.has("zoom"))
            Holo.text(g, font, "x" + (ClientEvents.zooming(mc) ? (int) ClientEvents.zoomNow() : 1), cx + r + 6, cy - 14, Holo.WHITE);
        boolean infinite = p.getAbilities().instabuild
                || (!crossbow && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.INFINITY_ARROWS, weapon) > 0);
        int arrows = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof ArrowItem) arrows += s.getCount();
        }
        if (Lv.has("arrows")) Holo.text(g, font, tr("arrows", infinite ? "\u221e" : arrows), cx + r + 6, cy - 2,
                !infinite && arrows <= 5 ? Holo.RED : Holo.GREEN);
        if (Lv.has("arrows")) Holo.bar(g, cx + r + 6, cy + 10, 40, power, power >= 1f ? Holo.WHITE : Holo.GREEN);

        // same physics as a vanilla arrow: move, drag 0.99, gravity 0.05
        Vec3 pos = p.getEyePosition(partial).add(0, -0.1, 0);
        Vec3 v = p.getViewVector(partial).scale(speed);
        Level level = p.level();
        for (int tick = 0; tick < 100 && power >= 0.1f && !firework && Lv.has("trajectory"); tick++) {
            Vec3 next = pos.add(v);
            HitResult wall = level.clip(new ClipContext(pos, next,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            Vec3 end = wall.getType() == HitResult.Type.MISS ? next : wall.getLocation();
            EntityHitResult mob = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
                    level, p, pos, end, new AABB(pos, end).inflate(1),
                    e -> e instanceof LivingEntity && !e.isSpectator() && !e.isInvisible());
            boolean done = mob != null || wall.getType() != HitResult.Type.MISS;
            Vec3 point = mob != null ? mob.getLocation() : end;
            double[] s = project(mc, point, w, h);
            if (s != null) {
                int sx = (int) s[0], sy = (int) s[1];
                if (done) {
                    int color = 0xFF000000 | (mob != null ? Holo.RED : Holo.WHITE);
                    g.fill(sx - 4, sy, sx + 5, sy + 1, color);
                    g.fill(sx, sy - 4, sx + 1, sy + 5, color);
                    Holo.text(g, font, tr("meters", (int) p.getEyePosition(partial).distanceTo(point)),
                            sx + 7, sy + 3, mob != null ? Holo.RED : Holo.GREEN);
                } else if (tick % 2 == 1) {
                    g.fill(sx, sy, sx + 2, sy + 2, c);
                }
            }
            if (done) break;
            pos = next;
            v = v.scale(0.99).add(0, -0.05, 0);
        }
    }
}
