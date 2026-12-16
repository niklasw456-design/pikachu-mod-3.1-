package de.texturemixer.gui;

import de.texturemixer.Kits;
import de.texturemixer.MixerConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reiter "Kits": bis zu 15 Kits anlegen (Name + Inventar mit Rüstung und Zweithand), bearbeiten und anwenden.
 * Angewendet heißt: In der Hotbar und im offenen Inventar erscheinen Hologramme der Kit-Items auf den leeren Plätzen.
 */
public class KitsScreen extends Screen {
    private static final int SLOT = 18;
    private static final int COLS = 3;

    private final Screen parent;
    private int sel = -1;
    private int editing = -1;
    private boolean confirmDelete = false;
    private String held = null;

    private EditBox nameBox;
    private EditBox search;

    private int pxL, pxR, pyT, pyB;
    private int listX, listW;
    private int cardW, cardsY;
    private int btnY;

    // Editor
    private int invX, invY;
    private int itemX, itemY, itemW, itemH, itemCols;
    private final List<Item> allItems = new ArrayList<>();
    private final List<Item> shown = new ArrayList<>();
    private final Map<Item, ItemStack> stacks = new HashMap<>();
    private float scroll, scrollTarget;
    private boolean dragBar;
    private String query = "";

    private boolean wasLeft, wasRight, mouseInit;
    private long last = System.nanoTime();
    private String notice = "";
    private long noticeAt;

    public KitsScreen(Screen parent) {
        super(Component.literal("Kits"));
        this.parent = parent;
    }

    private MixerConfig cfg() {
        return MixerConfig.get();
    }

    @Override
    protected void init() {
        if (allItems.isEmpty()) {
            List<Item> l = new ArrayList<>();
            for (Item item : BuiltInRegistries.ITEM) {
                Identifier id = BuiltInRegistries.ITEM.getKey(item);
                if (id == null || id.getPath().equals("air")) continue;
                l.add(item);
            }
            l.sort((a, b) -> BuiltInRegistries.ITEM.getKey(a).getPath().compareTo(BuiltInRegistries.ITEM.getKey(b).getPath()));
            allItems.addAll(l);
        }
        int w = Math.min(this.width - 16, 410);
        int h = Math.min(this.height - 16, 330);
        pxL = (this.width - w) / 2;
        pxR = pxL + w;
        pyT = (this.height - h) / 2;
        pyB = pyT + h;
        listX = pxL + 14;
        listW = w - 28;
        cardW = (listW - (COLS - 1) * 6) / COLS;
        cardsY = pyT + 40;
        btnY = pyB - 28;

        invX = pxL + 14;
        invY = pyT + 78;
        itemX = invX + 24 + 9 * SLOT + 14;
        itemW = pxR - 14 - itemX;
        itemCols = Math.max(3, (itemW - 8) / SLOT);
        itemY = pyT + 78;
        itemH = pyB - 30 - itemY;

        if (nameBox == null) {
            nameBox = new EditBox(this.font, 0, 0, 10, 10, Component.literal("Kit name"));
            nameBox.setBordered(false);
            nameBox.setMaxLength(20);
            nameBox.setResponder(v -> {
                MixerConfig.Kit k = editKit();
                if (k != null) k.name = v.isBlank() ? "Kit" : v;
            });
            search = new EditBox(this.font, 0, 0, 10, 10, Component.literal("Search"));
            search.setBordered(false);
            search.setMaxLength(40);
            search.setHint(Component.literal("Search items...").setStyle(Style.EMPTY.withColor(0x9A9684)));
            search.setResponder(v -> {
                query = v.toLowerCase(Locale.ROOT).trim();
                refilter();
            });
        }
        nameBox.setTextColor(Theme.text() | 0xFF000000);
        search.setTextColor(Theme.text() | 0xFF000000);
        nameBox.setX(listX + 10);
        nameBox.setY(pyT + 41);
        nameBox.setWidth(Math.min(200, listW / 2) - 16);
        nameBox.setHeight(10);
        search.setX(itemX + 8);
        search.setY(pyT + 41);
        search.setWidth(itemW - 16);
        search.setHeight(10);
        if (editing >= 0) {
            this.addWidget(nameBox);
            this.addWidget(search);
        }
        refilter();
    }

    private MixerConfig.Kit editKit() {
        return editing >= 0 && editing < cfg().kits.size() ? cfg().kits.get(editing) : null;
    }

    private void refilter() {
        shown.clear();
        for (Item item : allItems) {
            String path = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (!query.isEmpty() && !path.contains(query.replace(' ', '_'))) continue;
            shown.add(item);
        }
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll()));
    }

    private int rows() {
        return (shown.size() + itemCols - 1) / itemCols;
    }

    private float maxScroll() {
        return Math.max(0, rows() * SLOT - itemH);
    }

    private ItemStack stackOf(Item item) {
        return stacks.computeIfAbsent(item, ItemStack::new);
    }

    private static String pretty(String id) {
        if (id == null || id.isEmpty()) return "";
        String p = id.startsWith("minecraft:") ? id.substring(10) : id;
        StringBuilder sb = new StringBuilder();
        for (String part : p.split("_")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    private void txt(GuiGraphicsExtractor ctx, String s, int x, int y, int color) {
        ctx.text(this.font, MonoFont.text(s), x, y, color, false);
    }

    private int tw(String s) {
        return this.font.width(MonoFont.text(s));
    }

    private String fit(String s, int maxW) {
        if (tw(s) <= maxW) return s;
        while (s.length() > 1 && tw(s + "...") > maxW) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void say(String s) {
        notice = s;
        noticeAt = System.currentTimeMillis();
    }

    // ---------- Editor-Plätze ----------

    /** Bildschirmposition eines Inventarplatzes im Editor: Rüstung links (Helm oben), Zweithand darunter, dann Inventar und Hotbar. */
    private int[] slotPos(int index) {
        if (index >= 36 && index <= 39) return new int[]{invX, invY + (39 - index) * SLOT};
        if (index == 40) return new int[]{invX, invY + 4 * SLOT + 6};
        int gx = invX + 24;
        if (index >= 9) {
            int i = index - 9;
            return new int[]{gx + (i % 9) * SLOT, invY + (i / 9) * SLOT};
        }
        return new int[]{gx + index * SLOT, invY + 3 * SLOT + 6};
    }

    private int slotAt(int mx, int my) {
        for (int i = 0; i < 41; i++) {
            int[] p = slotPos(i);
            if (in(mx, my, p[0], p[1], SLOT, SLOT)) return i;
        }
        return -1;
    }

    // ---------- Klicks ----------

    private void clickList(int mx, int my) {
        List<MixerConfig.Kit> kits = cfg().kits;
        int n = kits.size();
        int count = Math.min(MixerConfig.MAX_KITS, n + (n < MixerConfig.MAX_KITS ? 1 : 0));
        for (int i = 0; i < count; i++) {
            int x = listX + (i % COLS) * (cardW + 6);
            int y = cardsY + (i / COLS) * 26;
            if (!in(mx, my, x, y, cardW, 22)) continue;
            confirmDelete = false;
            if (i == n) {
                MixerConfig.Kit k = new MixerConfig.Kit();
                k.name = "Kit " + (n + 1);
                kits.add(k);
                sel = n;
                startEdit(n);
            } else {
                sel = i;
            }
            return;
        }
        if (sel < 0 || sel >= n) return;
        int bw = (listW - 12) / 3;
        if (my >= btnY && my < btnY + 20) {
            if (in(mx, my, listX, btnY, bw, 20)) {
                startEdit(sel);
            } else if (in(mx, my, listX + bw + 6, btnY, bw, 20)) {
                cfg().activeKit = cfg().activeKit == sel ? -1 : sel;
                cfg().save();
                say(cfg().activeKit == sel ? "Applied: holograms show on empty slots" : "Hologram removed");
            } else if (in(mx, my, listX + 2 * (bw + 6), btnY, bw, 20)) {
                if (!confirmDelete) {
                    confirmDelete = true;
                } else {
                    kits.remove(sel);
                    if (cfg().activeKit == sel) cfg().activeKit = -1;
                    else if (cfg().activeKit > sel) cfg().activeKit--;
                    sel = -1;
                    confirmDelete = false;
                    cfg().save();
                }
            }
        }
    }

    private void startEdit(int i) {
        editing = i;
        sel = i;
        held = null;
        query = "";
        scroll = scrollTarget = 0;
        nameBox.setValue(cfg().kits.get(i).name);
        search.setValue("");
        this.rebuildWidgets();
    }

    private void stopEdit() {
        editing = -1;
        held = null;
        cfg().save();
        this.rebuildWidgets();
    }

    private boolean shiftDown() {
        long h = this.minecraft.getWindow().handle();
        return GLFW.glfwGetKey(h, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(h, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }

    private void clickEdit(int mx, int my, boolean right) {
        MixerConfig.Kit kit = editKit();
        if (kit == null) return;
        // Fertig
        if (in(mx, my, pxR - 14 - 60, pyB - 28, 60, 20) && !right) {
            stopEdit();
            return;
        }
        int s = slotAt(mx, my);
        if (s >= 0) {
            if (right) kit.slots[s] = null;
            else if (held != null) kit.slots[s] = held;
            else if (kit.slots[s] != null) held = kit.slots[s]; // aufnehmen = kopieren
            return;
        }
        if (in(mx, my, itemX, itemY, itemW, itemH)) {
            if (mx >= itemX + itemW - 6) {
                dragBar = true;
                return;
            }
            int col = (mx - itemX - 2) / SLOT;
            int row = (int) ((my - itemY + scroll) / SLOT);
            int idx = row * itemCols + col;
            if (col < 0 || col >= itemCols || idx < 0 || idx >= shown.size()) return;
            String id = BuiltInRegistries.ITEM.getKey(shown.get(idx)).toString();
            if (right) {
                held = null;
            } else if (shiftDown()) {
                for (int i = 0; i < 41; i++) {
                    if (kit.slots[i] == null || kit.slots[i].isEmpty()) {
                        kit.slots[i] = id;
                        break;
                    }
                }
            } else {
                held = id;
            }
        }
    }

    private void handleMouse(int mx, int my) {
        if (this.minecraft == null) return;
        long h = this.minecraft.getWindow().handle();
        boolean left = GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = GLFW.glfwGetMouseButton(h, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if (!mouseInit) {
            mouseInit = true;
            wasLeft = left;
            wasRight = right;
            return;
        }
        boolean pressL = left && !wasLeft;
        boolean pressR = right && !wasRight;
        wasLeft = left;
        wasRight = right;
        if (editing >= 0) {
            if (pressL) clickEdit(mx, my, false);
            if (pressR) clickEdit(mx, my, true);
            if (!left) dragBar = false;
            if (left && dragBar && maxScroll() > 0) {
                float t = Math.max(0f, Math.min(1f, (my - itemY) / (float) itemH));
                scrollTarget = t * maxScroll();
            }
        } else if (pressL) {
            clickList(mx, my);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (editing >= 0) {
            scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - (float) scrollY * SLOT * 2));
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && editing >= 0) {
            stopEdit();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        cfg().save();
        this.minecraft.gui.setScreen(parent);
        de.texturemixer.PackApplier.flush(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
    }

    // ---------- Zeichnen ----------

    private void slotBox(GuiGraphicsExtractor ctx, int x, int y, boolean hov, boolean filled) {
        Fx.panel(ctx, x, y, SLOT, SLOT, hov ? Theme.field() : Theme.button(),
                hov ? Theme.hoverBorder() : (filled ? Theme.accent() : Theme.border()), 3);
    }

    private void drawSlotItem(GuiGraphicsExtractor ctx, String id, int x, int y) {
        ItemStack st = Kits.stack(id);
        if (st != null) ctx.item(st, x + 1, y + 1);
    }

    private void button(GuiGraphicsExtractor ctx, int x, int y, int w, int h, String label, boolean on, boolean hov, boolean danger) {
        int fill = danger ? (hov ? Theme.dangerFillHover() : Theme.dangerFill()) : (on ? Theme.accentFill() : (hov ? Theme.field() : Theme.button()));
        Fx.panel(ctx, x, y, w, h, fill, hov ? Theme.hoverBorder() : Theme.border(), 4);
        int tc = danger ? Theme.danger() : (on ? Theme.accentText() : Theme.text());
        txt(ctx, label, x + (w - tw(label)) / 2, y + (h - 8) / 2 + 1, tc);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        handleMouse(mx, my);
        scroll += (scrollTarget - scroll) * Math.min(1f, dt * 14f);
        if (Math.abs(scrollTarget - scroll) < 0.2f) scroll = scrollTarget;
        Theme.update();

        ctx.fill(0, 0, this.width, this.height, Theme.scrim());
        Fx.window(ctx, pxL, pyT, pxR - pxL, pyB - pyT, 10, 1f);
        Fx.roundRect(ctx, pxL + 1, pyT + 1, pxR - pxL - 2, 27, 9, Theme.header(), true, false);
        Fx.rectF(ctx, pxL + 8, pyT + 28f, pxR - pxL - 16, 0.6f, Theme.border());
        Fx.rectF(ctx, pxL + 8, pyT + 27.7f, 60, 1f, Theme.accent());
        if (editing >= 0) {
            txt(ctx, "EDIT KIT", pxL + 14, pyT + 10, Theme.text());
            renderEditor(ctx, mx, my, delta);
        } else {
            txt(ctx, "KITS  -  " + cfg().kits.size() + " of " + MixerConfig.MAX_KITS, pxL + 14, pyT + 10, Theme.text());
            renderList(ctx, mx, my);
        }
        if (!notice.isEmpty() && System.currentTimeMillis() - noticeAt < 3500) {
            txt(ctx, notice, pxL + 14, pyB - 40, Theme.accentText());
        }
    }

    private void renderList(GuiGraphicsExtractor ctx, int mx, int my) {
        List<MixerConfig.Kit> kits = cfg().kits;
        int n = kits.size();
        int count = Math.min(MixerConfig.MAX_KITS, n + (n < MixerConfig.MAX_KITS ? 1 : 0));
        txt(ctx, "Pick a kit, then Edit or Apply. Apply shows hologram items on empty slots.", listX, pyT + 31, Theme.muted());
        for (int i = 0; i < count; i++) {
            int x = listX + (i % COLS) * (cardW + 6);
            int y = cardsY + (i / COLS) * 26;
            boolean hov = in(mx, my, x, y, cardW, 22);
            if (i == n) {
                Fx.panel(ctx, x, y, cardW, 22, hov ? Theme.field() : Theme.button(), hov ? Theme.hoverBorder() : Theme.border(), 5);
                String l = "+ Create kit";
                txt(ctx, l, x + (cardW - tw(l)) / 2, y + 7, Theme.accentText());
                continue;
            }
            boolean selected = i == sel;
            boolean active = i == cfg().activeKit;
            if (selected) Fx.glow(ctx, x, y, cardW, 22, 5, Theme.accent(), 0.6f);
            Fx.panel(ctx, x, y, cardW, 22, selected ? Theme.accentFill() : (hov ? Theme.field() : Theme.button()),
                    selected ? Theme.accent() : (hov ? Theme.hoverBorder() : Theme.border()), 5);
            String name = fit(kits.get(i).name, cardW - (active ? 50 : 14));
            txt(ctx, name, x + 8, y + 7, selected ? Theme.accentText() : Theme.text());
            if (active) {
                String a = "ACTIVE";
                txt(ctx, a, x + cardW - tw(a) - 7, y + 7, Theme.accent());
            }
        }
        if (n == 0) {
            txt(ctx, "No kits yet. Create one to start.", listX, cardsY + 34, Theme.muted());
        }
        if (sel >= 0 && sel < n) {
            MixerConfig.Kit k = kits.get(sel);
            // Vorschau des gewählten Kits
            int rowsTop = cardsY + 5 * 26 + 6;
            int pvX = listX + (listW - (24 + 9 * SLOT)) / 2;
            txt(ctx, k.name, listX, rowsTop - 2, Theme.text());
            int gy = rowsTop + 10;
            for (int i = 0; i < 41; i++) {
                if (i >= 36) continue; // Rüstung und Zweithand stehen links neben dem Gitter
                int[] p;
                if (i >= 9) {
                    int j = i - 9;
                    p = new int[]{pvX + 24 + (j % 9) * 12, gy + (j / 9) * 12};
                } else {
                    p = new int[]{pvX + 24 + i * 12, gy + 3 * 12 + 4};
                }
                // verkleinert: Item in 10 px
                ItemStack st = Kits.stack(k.slots[i]);
                Fx.panel(ctx, p[0], p[1], 11, 11, Theme.button(), st != null ? Theme.accent() : Theme.border(), 2);
                if (st != null) {
                    var m = ctx.pose();
                    m.pushMatrix();
                    m.translate(p[0] + 0.5f, p[1] + 0.5f);
                    m.scale(10f / 16f, 10f / 16f);
                    ctx.item(st, 0, 0);
                    m.popMatrix();
                }
            }
            // Rüstung + Zweithand: links neben dem Gitter, übereinander
            for (int i = 36; i <= 40; i++) {
                int idx = i == 40 ? 4 : 39 - i;
                int ax = pvX + (idx % 2) * 12;
                int ay = gy + (idx / 2) * 12;
                ItemStack st = Kits.stack(k.slots[i]);
                Fx.panel(ctx, ax, ay, 11, 11, Theme.button(), st != null ? Theme.accent() : Theme.border(), 2);
                if (st != null) {
                    var m = ctx.pose();
                    m.pushMatrix();
                    m.translate(ax + 0.5f, ay + 0.5f);
                    m.scale(10f / 16f, 10f / 16f);
                    ctx.item(st, 0, 0);
                    m.popMatrix();
                }
            }
            int bw = (listW - 12) / 3;
            boolean active = cfg().activeKit == sel;
            button(ctx, listX, btnY, bw, 20, "Edit", false, in(mx, my, listX, btnY, bw, 20), false);
            button(ctx, listX + bw + 6, btnY, bw, 20, active ? "Remove hologram" : "Apply", active,
                    in(mx, my, listX + bw + 6, btnY, bw, 20), false);
            button(ctx, listX + 2 * (bw + 6), btnY, bw, 20, confirmDelete ? "Really delete?" : "Delete", false,
                    in(mx, my, listX + 2 * (bw + 6), btnY, bw, 20), true);
        }
    }

    private void renderEditor(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        MixerConfig.Kit kit = editKit();
        if (kit == null) return;
        // Name und Suche
        int nw = Math.min(200, listW / 2);
        Fx.panel(ctx, listX, pyT + 36, nw, 20, nameBox.isFocused() ? Theme.fieldFocus() : Theme.field(), Theme.border(), 4);
        nameBox.extractRenderState(ctx, mx, my, delta);
        Fx.panel(ctx, itemX, pyT + 36, itemW, 20, search.isFocused() ? Theme.fieldFocus() : Theme.field(), Theme.border(), 4);
        search.extractRenderState(ctx, mx, my, delta);
        txt(ctx, "ARMOR / OFFHAND", invX, invY - 12, Theme.muted());
        txt(ctx, "INVENTORY", invX + 24, invY - 12, Theme.muted());

        String hoverName = null;
        for (int i = 0; i < 41; i++) {
            int[] p = slotPos(i);
            boolean hov = in(mx, my, p[0], p[1], SLOT, SLOT);
            boolean filled = kit.slots[i] != null && !kit.slots[i].isEmpty();
            slotBox(ctx, p[0], p[1], hov, filled);
            if (filled) drawSlotItem(ctx, kit.slots[i], p[0], p[1]);
            if (hov && filled) hoverName = pretty(kit.slots[i]);
        }
        int[] hb = slotPos(0);
        txt(ctx, "HOTBAR", hb[0], hb[1] + SLOT + 3, Theme.muted());

        // Item-Liste
        ctx.enableScissor(itemX, itemY, itemX + itemW, itemY + itemH);
        int firstRow = Math.max(0, (int) (scroll / SLOT));
        int lastRow = Math.min(rows() - 1, (int) ((scroll + itemH) / SLOT));
        for (int r = firstRow; r <= lastRow; r++) {
            for (int c = 0; c < itemCols; c++) {
                int idx = r * itemCols + c;
                if (idx >= shown.size()) break;
                Item item = shown.get(idx);
                int x = itemX + 2 + c * SLOT;
                int y = itemY + r * SLOT - Math.round(scroll);
                boolean hov = in(mx, my, x, y, SLOT, SLOT) && in(mx, my, itemX, itemY, itemW, itemH);
                String id = BuiltInRegistries.ITEM.getKey(item).toString();
                boolean isHeld = id.equals(held);
                if (isHeld) Fx.panel(ctx, x, y, SLOT, SLOT, Theme.accentFill(), Theme.accent(), 3);
                else if (hov) Fx.panel(ctx, x, y, SLOT, SLOT, Theme.field(), Theme.hoverBorder(), 3);
                ctx.item(stackOf(item), x + 1, y + 1);
                if (hov) hoverName = pretty(id);
            }
        }
        ctx.disableScissor();
        if (maxScroll() > 0) {
            Fx.roundRect(ctx, itemX + itemW - 4, itemY, 3, itemH, 1, Theme.border());
            float frac = itemH / (float) (rows() * SLOT);
            int th = Math.max(16, Math.round(itemH * frac));
            int ty = itemY + Math.round((itemH - th) * (scroll / maxScroll()));
            Fx.roundRect(ctx, itemX + itemW - 4, ty, 3, th, 1, Theme.accent());
        }
        if (shown.isEmpty()) txt(ctx, "No items found.", itemX + 4, itemY + 6, Theme.muted());

        // Fußzeile
        String info = held != null ? "Selected: " + pretty(held) + "  -  click a slot to place it"
                : "Click an item, then click slots. Right-click a slot to clear.";
        if (hoverName != null && held == null) info = hoverName;
        txt(ctx, fit(info, pxR - 14 - 70 - invX), invX, pyB - 22, held != null ? Theme.accentText() : Theme.muted());
        txt(ctx, "Shift-click an item = first free slot", invX, pyB - 12, Theme.faint());
        button(ctx, pxR - 14 - 60, pyB - 28, 60, 20, "Done", true, in(mx, my, pxR - 14 - 60, pyB - 28, 60, 20), false);
    }
}
