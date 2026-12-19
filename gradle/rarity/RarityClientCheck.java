package net.everla.projectc.arkofcosmos.check;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.everla.projectc.arkofcosmos.client.CalamityRarityRenderer;
import net.everla.projectc.arkofcosmos.item.CalamityRarity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Exercises real ItemStack styles and Font rendering, including the optional rendering mods. */
@Mod.EventBusSubscriber(modid = "arkofcosmos", value = Dist.CLIENT)
public final class RarityClientCheck {
    private static boolean started;
    private static final Map<ItemStack, CalamityRarity> ITEMS = new LinkedHashMap<>();
    private static final Path OUTPUT = Path.of("rarity-check-passed.txt");

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        if (!Boolean.getBoolean("ark.rarityCheck") || started || event.phase != TickEvent.Phase.END
                || !(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
        started = true;
        Files.deleteIfExists(OUTPUT);
        check("ark_of_cosmos", CalamityRarity.BURNISHED_AURIC);
        check("ark_of_the_old_one", CalamityRarity.BURNISHED_AURIC);
        check("zenith", CalamityRarity.BURNISHED_AURIC);
        check("auric_bar", CalamityRarity.BURNISHED_AURIC);
        check("murasama", CalamityRarity.COSMIC_PURPLE);
        check("violence", CalamityRarity.CALAMITY_RED);
        check("rancor", CalamityRarity.CALAMITY_RED);
        check("gruesome_eminence", CalamityRarity.CALAMITY_RED);
        check("annihilation_ember", CalamityRarity.CALAMITY_RED);
        check("brimstone_locus", CalamityRarity.CALAMITY_RED);
        check("galaxia", CalamityRarity.TURQUOISE);
        check("sirius", CalamityRarity.PURE_GREEN);
        check("ark_of_the_elements", CalamityRarity.PURPLE);
        check("biome_blade", CalamityRarity.LIGHT_PURPLE);
        check("true_biome_blade", CalamityRarity.CYAN);
        check("broken_biome_blade", CalamityRarity.ORANGE);
        check("fractured_ark", CalamityRarity.LIGHT_RED);
        check("ark_of_the_ancients", CalamityRarity.YELLOW);
        check("ashes_of_calamity", CalamityRarity.LIME);
        for (CalamityRarity rarity : CalamityRarity.values()) {
            if (!rarity.font.equals(Style.DEFAULT_FONT)
                    && mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath("arkofcosmos", "font/" + rarity.font.getPath() + ".json")).isEmpty())
                throw new AssertionError("Missing font: " + rarity.font);
        }
        mc.setScreen(new Preview());
    }

    private static void check(String id, CalamityRarity expected) {
        var key = ResourceLocation.fromNamespaceAndPath("arkofcosmos", id);
        if (!ForgeRegistries.ITEMS.containsKey(key)) throw new AssertionError("Missing item: " + key);
        ItemStack stack = new ItemStack(ForgeRegistries.ITEMS.getValue(key));
        if (stack.getRarity() != expected.rarity) throw new AssertionError("Wrong rarity: " + key);
        Component name = stack.getTooltipLines(null, TooltipFlag.NORMAL).get(0);
        boolean[] marked = {false};
        name.getVisualOrderText().accept((index, style, cp) -> {
            if (style.getColor() == null || style.getColor().getValue() != expected.color || !style.getFont().equals(expected.font))
                throw new AssertionError("Wrong tooltip glyph style: " + key);
            marked[0] = true;
            return true;
        });
        if (!marked[0]) throw new AssertionError("Empty item name: " + key);
        stack.enchant(Enchantments.SHARPNESS, 1);
        if (stack.getRarity() != expected.rarity) throw new AssertionError("Enchantment changed rarity: " + key);
        stack.setHoverName(Component.literal("重命名 Astral 𝄞"));
        if (!stack.getHoverName().getString().equals("重命名 Astral 𝄞")) throw new AssertionError("Lost custom name");
        boolean animated = !expected.font.equals(Style.DEFAULT_FONT);
        if (CalamityRarityRenderer.marked(stack.getTooltipLines(null, TooltipFlag.NORMAL).get(0).getVisualOrderText()) != animated)
            throw new AssertionError("Custom name lost animated rarity: " + key);
        if (CalamityRarityRenderer.marked(stack.getDisplayName().getVisualOrderText()) != animated)
            throw new AssertionError("Chat item name lost animated rarity: " + key);
        ITEMS.put(new ItemStack(stack.getItem()), expected);
    }

    private static final class Preview extends Screen {
        private int ticks;
        Preview() { super(Component.literal("Calamity 2.2.2 rarity check")); }
        @Override public void tick() {
            ticks++;
            if (ticks == 40 || ticks == 80 || ticks == 120) {
                Screenshot.grab(minecraft.gameDirectory, "rarity-" + ticks + ".png", minecraft.getMainRenderTarget(), message -> {});
            }
            if (ticks == 130) {
                try { Files.writeString(OUTPUT, "PASS: 19 items, enchanted/custom names, font resources, 3 render captures\n"); }
                catch (Exception failure) { throw new RuntimeException(failure); }
                minecraft.stop();
            }
        }
        @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            g.fill(0, 0, width, height, 0xFF16131E);
            g.drawString(font, title, 18, 12, 0xFFFFFF);
            int i = 0;
            for (var entry : ITEMS.entrySet()) {
                int x = 24 + (i / 10) * (width / 2), y = 42 + (i % 10) * 26;
                g.renderItem(entry.getKey(), x, y);
                Component name = entry.getKey().getHoverName().copy().withStyle(entry.getValue().rarity.getStyleModifier());
                g.drawString(font, name, x + 24, y + 4, 0xFFFFFF);
                g.drawString(font, entry.getValue().name(), x + 24, y + 15, 0x888888);
                i++;
            }
            int y = height - 90;
            int tooltipX = 26;
            for (String id : new String[]{"ark_of_cosmos", "murasama", "rancor"}) {
                ItemStack stack = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("arkofcosmos", id)));
                g.renderComponentTooltip(font, java.util.List.of(stack.getTooltipLines(null, TooltipFlag.NORMAL).get(0)), tooltipX, height - 130);
                tooltipX += width / 3;
            }
            for (CalamityRarity rarity : new CalamityRarity[]{CalamityRarity.COSMIC_PURPLE, CalamityRarity.BURNISHED_AURIC, CalamityRarity.CALAMITY_RED}) {
                Component sample = Component.literal("重命名 Astral 𝄞").withStyle(rarity.rarity.getStyleModifier());
                g.drawString(font, sample, 26, y, 0xFFFFFFFF);
                g.drawString(font, sample, width / 3, y, 0x60FFFFFF);
                g.drawString(font, sample, width * 2 / 3, y, 0x04FFFFFF);
                y += 22;
            }
            Component mixed = Component.literal("Vanilla → ").append(Component.literal("动态名称").withStyle(CalamityRarity.COSMIC_PURPLE.rarity.getStyleModifier())).append(" ← Vanilla");
            g.drawString(font, mixed, 26, height - 18, 0xFFFFFF);
            g.flush();
        }
    }
}
