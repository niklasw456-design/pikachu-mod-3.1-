package de.texturemixer;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Kits: Das angewendete Kit wird als Hologramm (halbtransparentes Item) auf die leeren Inventarplätze gezeichnet,
 * in der Hotbar und im offenen Inventar. Ein Platz, in dem schon das richtige Item liegt, bekommt kein Hologramm.
 */
public final class Kits {
    private Kits() {}

    private static final Map<String, ItemStack> STACKS = new HashMap<>();

    public static MixerConfig.Kit active() {
        MixerConfig c = MixerConfig.get();
        if (c.activeKit < 0 || c.activeKit >= c.kits.size()) return null;
        return c.kits.get(c.activeKit);
    }

    /** Das Item (als Stack) für einen Eintrag, null bei leer oder unbekannt. */
    public static ItemStack stack(String id) {
        if (id == null || id.isEmpty()) return null;
        ItemStack s = STACKS.get(id);
        if (s == null) {
            try {
                Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
                s = new ItemStack(item);
                if (s.isEmpty()) s = ItemStack.EMPTY;
            } catch (RuntimeException e) {
                s = ItemStack.EMPTY;
            }
            STACKS.put(id, s);
        }
        return s.isEmpty() ? null : s;
    }

    /** Zeichnet das Hologramm: Item, mit einer durchscheinenden Schicht darüber und einem feinen Rahmen. */
    public static void ghost(GuiGraphicsExtractor ctx, ItemStack stack, int x, int y) {
        ctx.item(stack, x, y);
        ctx.fill(x, y, x + 16, y + 16, 0x9A8B8B8B);
        int c = 0xCC55D8FF;
        ctx.fill(x, y, x + 16, y + 1, c);
        ctx.fill(x, y + 15, x + 16, y + 16, c);
        ctx.fill(x, y + 1, x + 1, y + 15, c);
        ctx.fill(x + 15, y + 1, x + 16, y + 15, c);
    }

    /** Hologramm für einen Inventarplatz, falls dort das Kit-Item fehlt. */
    public static void slot(GuiGraphicsExtractor ctx, MixerConfig.Kit kit, int index, ItemStack present, int x, int y) {
        if (index < 0 || index >= kit.slots.length) return;
        ItemStack want = stack(kit.slots[index]);
        if (want == null) return;
        if (present != null && !present.isEmpty()) return; // belegt (ob richtig oder nicht): nichts verdecken
        ghost(ctx, want, x, y);
    }

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath(TextureMixerClient.MOD_ID, "kit_hologram"), Kits::renderHud);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        MixerConfig.Kit kit = active();
        if (kit == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return; // (HUD-Elemente werden bei F1 ohnehin nicht gezeichnet)
        Inventory inv = mc.player.getInventory();
        int left = ctx.guiWidth() / 2 - 90 + 3;
        int y = ctx.guiHeight() - 16 - 3;
        for (int i = 0; i < 9; i++) {
            slot(ctx, kit, i, inv.getItem(i), left + i * 20, y);
        }
        // Zweithand links neben der Hotbar
        slot(ctx, kit, 40, inv.getItem(40), ctx.guiWidth() / 2 - 91 - 26, y);
    }
}
