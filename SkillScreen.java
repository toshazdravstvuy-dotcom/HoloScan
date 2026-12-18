package com.holoscan.hud.client;

import com.holoscan.hud.Data;
import com.holoscan.hud.HoloScan;
import com.holoscan.hud.Network;
import com.holoscan.hud.Skills;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The upgrade window: a glowing tree. Root at the bottom, seven branches, skills open on click. */
final class SkillScreen extends Screen {
    private static final Map<String, Item> ICON = new HashMap<>();
    private static final Map<Skills.Cat, Item> CAT_ICON = new EnumMap<>(Skills.Cat.class);

    static {
        String[] ids = {"compass", "coords", "time", "biome", "light", "death", "radar", "gear", "held", "effects",
                "sight", "zoom", "trajectory", "arrows", "dmgself", "dmgmob", "sound", "mobinfo", "breeding",
                "blockinfo", "crafts", "drops", "signal", "infested", "crop", "anvil", "table", "storage", "hopper",
                "furnace", "brewing", "books", "lectern", "scan", "dash", "leap", "airwalk"};
        Item[] items = {Items.COMPASS, Items.FILLED_MAP, Items.CLOCK, Items.GRASS_BLOCK, Items.TORCH,
                Items.SKELETON_SKULL, Items.ENDER_EYE, Items.IRON_CHESTPLATE, Items.DIAMOND_PICKAXE, Items.POTION,
                Items.TARGET, Items.SPYGLASS, Items.ARROW, Items.SPECTRAL_ARROW, Items.SHIELD, Items.IRON_SWORD,
                Items.NOTE_BLOCK, Items.ZOMBIE_HEAD, Items.WHEAT, Items.STONE, Items.CRAFTING_TABLE,
                Items.IRON_INGOT, Items.REDSTONE, Items.INFESTED_STONE, Items.WHEAT_SEEDS, Items.ANVIL,
                Items.ENCHANTING_TABLE, Items.CHEST, Items.HOPPER, Items.FURNACE, Items.BREWING_STAND,
                Items.CHISELED_BOOKSHELF, Items.LECTERN, Items.SCULK_SENSOR, Items.FEATHER, Items.FIREWORK_ROCKET, Items.IRON_BOOTS};
        for (int i = 0; i < ids.length; i++) ICON.put(ids[i], items[i]);
        CAT_ICON.put(Skills.Cat.NAV, Items.COMPASS);
        CAT_ICON.put(Skills.Cat.GEAR, Items.IRON_CHESTPLATE);
        CAT_ICON.put(Skills.Cat.COMBAT, Items.BOW);
        CAT_ICON.put(Skills.Cat.MOBS, Items.LEAD);
        CAT_ICON.put(Skills.Cat.BLOCKS, Items.GRASS_BLOCK);
        CAT_ICON.put(Skills.Cat.STORAGE, Items.ENDER_CHEST);
        CAT_ICON.put(Skills.Cat.ACTIONS, Items.ENDER_PEARL);
    }

    private Skills.Cat open;
    private float sc = 1f;
    private int vw, vh;

    SkillScreen() {
        super(Component.translatable("holoscan.ui.title"));
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("holoscan." + key, args).getString();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Keys.MENU.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // ---------------- layout ----------------
    private void layout() {
        sc = Math.min(Math.min(width / 400f, height / 235f), 1.6f);
        vw = (int) (width / sc);
        vh = (int) (height / sc);
    }

    private int rootX() { return vw / 2; }
    private int rootY() { return vh - 26; }

    private int[] hubPos(int i) {
        double r = Math.max(60, Math.min(vh - 142, vw * 0.27));
        double a = Math.toRadians(-72 + 24 * i);
        return new int[] {(int) (rootX() + Math.sin(a) * r), (int) (rootY() - Math.cos(a) * r)};
    }

    /** Skills of the open branch sit in up to two rows near the top, branches curve up to them. */
    private int[] leafPos(int i, int n) {
        int rows = (n + 3) / 4, row = i / 4, inRow = Math.min(4, n - row * 4), col = i % 4;
        double x = vw / 2.0 + (col - (inRow - 1) / 2.0) * 42;
        return new int[] {(int) x, 86 - (rows - 1 - row) * 34};
    }

    private static boolean hit(int mx, int my, int cx, int cy, int r) {
        return Math.hypot(mx - cx, my - cy) <= r + 2;
    }

    private int owned(Skills.Cat cat) {
        int n = 0;
        for (Skills.Skill s : Skills.in(cat)) if (Lv.has(s.id())) n++;
        return n;
    }

    // ---------------- drawing ----------------
    private static double[] bezier(double x0, double y0, double x1, double y1, double t) {
        double u = 1 - t, my = (y0 + y1) / 2;
        return new double[] {u * u * u * x0 + 3 * u * u * t * x0 + 3 * u * t * t * x1 + t * t * t * x1,
                u * u * u * y0 + 3 * u * u * t * my + 3 * u * t * t * my + t * t * t * y1};
    }

    private void curve(GuiGraphics g, double x0, double y0, double x1, double y1, boolean lit, float phase, long now) {
        for (int i = 0; i <= 48; i++) {
            double[] p = bezier(x0, y0, x1, y1, i / 48.0);
            int px = (int) p[0], py = (int) p[1];
            if (lit) g.fill(px - 2, py - 2, px + 3, py + 3, Holo.argb(0x22, Holo.GREEN));
            g.fill(px - 1, py - 1, px + 2, py + 2, Holo.argb(lit ? 0x66 : 0x28, Holo.GREEN));
            g.fill(px, py, px + 1, py + 1, Holo.argb(lit ? 0xFF : 0x55, Holo.GREEN));
        }
        if (lit) { // a spark running up the branch
            double[] p = bezier(x0, y0, x1, y1, ((now / 1600.0) + phase) % 1.0);
            g.fill((int) p[0] - 1, (int) p[1] - 1, (int) p[0] + 2, (int) p[1] + 2, 0xFF000000 | Holo.WHITE);
        }
    }

    private void node(GuiGraphics g, int cx, int cy, int r, boolean lit, boolean hot, ItemStack icon) {
        for (int dy = -r; dy <= r; dy++) {
            int hw = (int) Math.sqrt(r * r - dy * dy);
            g.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, lit ? 0xE0062A12 : 0xE0030C06);
        }
        int n = Math.max(24, (int) (r * 6.5));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int px = cx + (int) Math.round(Math.cos(a) * r), py = cy + (int) Math.round(Math.sin(a) * r);
            if (lit || hot) g.fill(px - 1, py - 1, px + 2, py + 2, Holo.argb(hot ? 0x60 : 0x30, Holo.GREEN));
            g.fill(px, py, px + 1, py + 1, Holo.argb(lit || hot ? 0xFF : 0x70, Holo.GREEN));
        }
        g.renderItem(icon, cx - 8, cy - 8);
        if (!lit) { // dim the icon of a locked skill
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(cx - 8, cy - 8, cx + 8, cy + 8, 0xB0020A04);
            g.pose().popPose();
        }
    }

    private void centered(GuiGraphics g, String s, int cx, int y, int rgb) {
        Holo.text(g, font, s, cx - font.width(s) / 2, y, rgb);
    }

    private void frame(GuiGraphics g) {
        int thin = Holo.argb(0x40, Holo.GREEN), bold = Holo.argb(0xDD, Holo.GREEN), white = 0xFF000000 | Holo.WHITE;
        g.fill(6, 6, vw - 6, 7, thin);
        g.fill(6, vh - 7, vw - 6, vh - 6, thin);
        g.fill(6, 6, 7, vh - 6, thin);
        g.fill(vw - 7, 6, vw - 6, vh - 6, thin);
        for (int sx = 0; sx < 2; sx++) {
            for (int sy = 0; sy < 2; sy++) {
                int x = sx == 0 ? 6 : vw - 6, y = sy == 0 ? 6 : vh - 6;
                int dx = sx == 0 ? 1 : -1, dy = sy == 0 ? 1 : -1;
                g.fill(Math.min(x, x + dx * 28), y - 1, Math.max(x, x + dx * 28), y + 1, bold);
                g.fill(x - 1, Math.min(y, y + dy * 28), x + 1, Math.max(y, y + dy * 28), bold);
                g.fill(x - 3, y - 3, x + 3, y + 3, white);
            }
        }
    }

    private void rain(GuiGraphics g, long now) {
        for (int i = 0; i < 36; i++) {
            int x = (i * 53 + 11) % Math.max(1, vw);
            int y = (int) ((now / 40 + i * 71L) % (vh + 40)) - 20;
            String s = (i * 7 + now / 400) % 2 == 0 ? "1" : "0";
            g.drawString(font, s, x, y, Holo.argb(0x30 + (i % 4) * 8, Holo.GREEN), false);
        }
    }

    private static List<String> wrapText(net.minecraft.client.gui.Font font, String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && font.width(line + " " + word) > width) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private void tooltip(GuiGraphics g, int mx, int my, String title, List<String> lines, List<Integer> colors) {
        int w = 168;
        List<String> wrapped = new ArrayList<>();
        List<Integer> cols = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            for (String part : wrapText(font, lines.get(i), w - 10)) {
                wrapped.add(part);
                cols.add(colors.get(i));
            }
        }
        int h = 19 + wrapped.size() * 10;
        int x = mx + 14 + w > vw ? mx - w - 14 : mx + 14;
        int y = Math.max(4, Math.min(vh - h - 4, my + 8));
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        Holo.panel(g, font, x, y, w, h, Holo.GREEN, title, 1f);
        int ly = y + 16;
        for (int i = 0; i < wrapped.size(); i++) {
            Holo.text(g, font, wrapped.get(i), x + 5, ly, cols.get(i));
            ly += 10;
        }
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        layout();
        Holo.backdrop(g, width, height);
        g.pose().pushPose();
        g.pose().scale(sc, sc, 1f);
        int mx = (int) (mouseX / sc), my = (int) (mouseY / sc);
        long now = System.currentTimeMillis();
        frame(g);
        rain(g, now);

        Skills.Cat[] cats = Skills.Cat.values();
        List<Skills.Skill> leaves = open == null ? List.of() : Skills.in(open);

        // branches first, nodes on top
        for (int i = 0; i < cats.length; i++) {
            int[] hub = hubPos(i);
            curve(g, rootX(), rootY() - 15, hub[0], hub[1] + 13, owned(cats[i]) > 0, i * 0.13f, now);
        }
        if (open != null) {
            int[] hub = hubPos(open.ordinal());
            for (int i = 0; i < leaves.size(); i++) {
                int[] p = leafPos(i, leaves.size());
                curve(g, hub[0], hub[1] - 13, p[0], p[1] + 11, Lv.has(leaves.get(i).id()), i * 0.11f, now);
            }
        }

        Skills.Cat hoverCat = null;
        Skills.Skill hoverSkill = null;
        int hoverX = 0, hoverY = 0;

        node(g, rootX(), rootY(), 15, true, false, new ItemStack(Items.NETHER_STAR));
        Holo.text(g, font, "HOLOSCAN", rootX() + 21, rootY() - 4, Holo.GREEN);

        for (int i = 0; i < cats.length; i++) {
            int[] hub = hubPos(i);
            boolean hot = hit(mx, my, hub[0], hub[1], 13);
            if (hot) hoverCat = cats[i];
            node(g, hub[0], hub[1], 13, owned(cats[i]) > 0, hot || cats[i] == open,
                    new ItemStack(CAT_ICON.get(cats[i])));
            centered(g, tr("cat." + cats[i].name().toLowerCase(Locale.ROOT)) + " " + owned(cats[i]) + "/"
                    + Skills.in(cats[i]).size(), hub[0], hub[1] + 17, cats[i] == open ? Holo.WHITE : Holo.GREEN);
        }

        for (int i = 0; i < leaves.size(); i++) {
            Skills.Skill s = leaves.get(i);
            int[] p = leafPos(i, leaves.size());
            int lv = Lv.level(s.id());
            boolean hot = hit(mx, my, p[0], p[1], 11);
            if (hot) {
                hoverSkill = s;
                hoverX = mx;
                hoverY = my;
            }
            boolean canBuy = lv < s.max() && Data.points >= Skills.cost(s, lv + 1) && HoloScan.skillsOn();
            node(g, p[0], p[1], 11, lv > 0, hot || canBuy && now / 500 % 2 == 0,
                    new ItemStack(ICON.getOrDefault(s.id(), Items.BARRIER)));
            centered(g, tr("skill." + s.id()), p[0], p[1] + 15, lv >= s.max() ? Holo.WHITE : lv > 0 ? Holo.GREEN : 0x2F9A45);
            if (s.max() > 1) {
                int x0 = p[0] - (s.max() * 7 - 2) / 2;
                for (int k = 0; k < s.max(); k++) {
                    g.fill(x0 + k * 7, p[1] + 26, x0 + k * 7 + 5, p[1] + 28,
                            k < lv ? 0xFF000000 | Holo.GREEN : Holo.argb(0x50, Holo.GREEN));
                }
            }
        }

        // top: overall progress
        int done = 0, total = 0;
        for (Skills.Skill s : Skills.ALL) {
            done += Lv.level(s.id());
            total += s.max();
        }
        int pw = 250, px = (vw - pw) / 2;
        Holo.panel(g, font, px, 8, pw, 24, Holo.GREEN, null, 1f);
        centered(g, tr("ui.title") + ": " + done * 100 / Math.max(1, total) + "%", vw / 2, 12, Holo.GREEN);
        Holo.bar(g, px + 8, 24, pw - 16, done / (float) Math.max(1, total), Holo.GREEN);

        // top right: points and experience
        int rw = 118;
        Holo.panel(g, font, vw - rw - 14, 8, rw, 44, Holo.GREEN, null, 1f);
        Holo.text(g, font, tr("ui.points", Data.points), vw - rw - 8, 13, Data.points > 0 ? Holo.AMBER : Holo.GREEN);
        Holo.text(g, font, tr("ui.xp", Data.xp, Data.xpNeeded), vw - rw - 8, 25, Holo.GREEN);
        Holo.bar(g, vw - rw - 8, 37, rw - 12, Data.xp / (float) Math.max(1, Data.xpNeeded), Holo.GREEN);

        if (!HoloScan.skillsOn()) centered(g, tr("ui.disabled"), vw / 2, 36, Holo.AMBER);
        Holo.text(g, font, tr("ui.hint"), 14, vh - 14, 0x2F9A45);

        // tooltips last, above everything
        if (hoverSkill != null) skillTip(g, hoverX, hoverY, hoverSkill);
        else if (hoverCat != null) {
            tooltip(g, mx, my, tr("cat." + hoverCat.name().toLowerCase(Locale.ROOT)),
                    List.of(tr("ui.catdesc", owned(hoverCat), Skills.in(hoverCat).size())), List.of(Holo.GREEN));
        }
        g.pose().popPose();
    }

    private void skillTip(GuiGraphics g, int mx, int my, Skills.Skill s) {
        int lv = Lv.level(s.id());
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        lines.add(tr("skill." + s.id() + ".desc"));
        colors.add(Holo.WHITE);
        lines.add(s.max() > 1 ? tr("ui.level", lv, s.max()) : tr(lv > 0 ? "ui.unlocked" : "ui.locked"));
        colors.add(lv > 0 ? Holo.GREEN : Holo.AMBER);
        if (s.cat() == Skills.Cat.ACTIONS) {
            lines.add(s.id().equals("airwalk")
                    ? tr("ui.duration", Skills.airwalkSeconds(Math.max(1, lv))) + "; "
                            + tr("ui.cooldown", HoloScan.airwalkCooldownSeconds() / 60)
                    : tr("ui.uses", Math.max(1, lv)) + "; " + tr("ui.cooldown", HoloScan.cooldownSeconds() / 60));
            colors.add(Holo.GREEN);
            lines.add(tr("ui.key", Keys.of(s.id()).getTranslatedKeyMessage().getString()));
            colors.add(Holo.GREEN);
        }
        if (lv >= s.max()) {
            lines.add(tr("ui.max"));
            colors.add(Holo.WHITE);
        } else if (HoloScan.skillsOn()) {
            int cost = Skills.cost(s, lv + 1);
            lines.add(tr("ui.cost", cost));
            colors.add(Holo.GREEN);
            lines.add(Data.points >= cost ? tr(lv == 0 ? "ui.buy" : "ui.upgrade") : tr("ui.need", cost));
            colors.add(Data.points >= cost ? Holo.AMBER : Holo.RED);
        }
        tooltip(g, mx, my, tr("skill." + s.id()), lines, colors);
    }

    // ---------------- input ----------------
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        layout();
        int mx = (int) (mouseX / sc), my = (int) (mouseY / sc);
        Minecraft mc = Minecraft.getInstance();
        if (open != null) {
            List<Skills.Skill> leaves = Skills.in(open);
            for (int i = 0; i < leaves.size(); i++) {
                int[] p = leafPos(i, leaves.size());
                if (!hit(mx, my, p[0], p[1], 11)) continue;
                if (button == 0 && HoloScan.skillsOn() && ClientEvents.serverHasMod(mc)) {
                    Network.CHANNEL.sendToServer(new Network.Buy(leaves.get(i).id()));
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                }
                return true;
            }
        }
        Skills.Cat[] cats = Skills.Cat.values();
        for (int i = 0; i < cats.length; i++) {
            int[] hub = hubPos(i);
            if (!hit(mx, my, hub[0], hub[1], 13)) continue;
            open = open == cats[i] ? null : cats[i];
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
