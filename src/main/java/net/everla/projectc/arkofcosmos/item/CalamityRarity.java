package net.everla.projectc.arkofcosmos.item;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Rarity;

/** Calamity 2.2.2 rarity assignments; animated colors are drawn at render time. */
public enum CalamityRarity {
    ORANGE(0xFFC864),
    LIGHT_RED(0xFF9696),
    LIGHT_PURPLE(0xD2A0FF),
    YELLOW(0xFFFF0A),
    PURPLE(0xB464FF),
    LIME(0x96FF0A),
    CYAN(0x05C8FF),
    TURQUOISE(0x00FFC8),
    PURE_GREEN(0x00FF00),
    COSMIC_PURPLE(0xCE84FF, true),
    BURNISHED_AURIC(0xFFDC16, true),
    CALAMITY_RED(0xFF3636, true);

    public final int color;
    public final ResourceLocation font;
    public final Rarity rarity;

    CalamityRarity(int color) { this(color, false); }

    CalamityRarity(int color, boolean animated) {
        this.color = color;
        String id = name().toLowerCase(Locale.ROOT);
        font = animated ? ResourceLocation.fromNamespaceAndPath("arkofcosmos", "rarity_" + id) : Style.DEFAULT_FONT;
        rarity = Rarity.create("ARK_CALAMITY_" + name(), style -> style.withColor(color).withFont(font));
    }

    public MutableComponent name(String descriptionId) {
        return Component.translatable(descriptionId).withStyle(rarity.getStyleModifier());
    }

    public static CalamityRarity animated(Style style) {
        ResourceLocation font = style.getFont();
        if (font.equals(COSMIC_PURPLE.font)) return COSMIC_PURPLE;
        if (font.equals(BURNISHED_AURIC.font)) return BURNISHED_AURIC;
        if (font.equals(CALAMITY_RED.font)) return CALAMITY_RED;
        return null;
    }
}
