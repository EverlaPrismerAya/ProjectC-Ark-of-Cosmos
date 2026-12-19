package net.everla.projectc.arkofcosmos.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.everla.projectc.arkofcosmos.item.CalamityRarity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

/** Calamity 2.2.2 Rarities/{CosmicPurple,BurnishedAuric,CalamityRed}; see third-party notices. */
public final class CalamityRarityRenderer {
    // Terraria's mouse font is about twice Minecraft's GUI font size.
    private static final float SOURCE_SCALE = .5f;
    private static final ResourceLocation GLOW = texture("rarity_glow");
    private static final ResourceLocation SPARKLE = texture("rarity_sparkle");
    private static final Random FLASH_RANDOM = new Random();
    private static long lastTick = -1, flashUntil;

    private CalamityRarityRenderer() {}

    public static boolean marked(FormattedCharSequence text) {
        boolean[] found = {false};
        text.accept((index, style, codePoint) -> {
            found[0] = CalamityRarity.animated(style) != null;
            return !found[0];
        });
        return found[0];
    }

    private record Glyph(int index, Style style, int codePoint, float offset) {}

    private static final class Run {
        final List<Glyph> glyphs = new ArrayList<>();
        final CalamityRarity rarity;
        final float offset;
        float width;
        Run(CalamityRarity rarity, float offset) { this.rarity = rarity; this.offset = offset; }
        FormattedCharSequence text(Integer color) {
            return sink -> {
                for (Glyph g : glyphs) {
                    if (!sink.accept(g.index, color == null ? g.style : g.style.withColor(color), g.codePoint)) return false;
                }
                return true;
            };
        }
    }

    public static int draw(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow,
            Matrix4f matrix, MultiBufferSource buffers, Font.DisplayMode mode, int background, int light) {
        List<Run> runs = new ArrayList<>();
        float[] width = {0};
        text.accept((index, style, codePoint) -> {
            CalamityRarity rarity = CalamityRarity.animated(style);
            Run run = runs.isEmpty() ? null : runs.get(runs.size() - 1);
            if (run == null || run.rarity != rarity) {
                run = new Run(rarity, width[0]);
                runs.add(run);
            }
            Style plain = rarity == null ? style : style.withFont(Style.DEFAULT_FONT);
            run.glyphs.add(new Glyph(index, plain, codePoint, run.width));
            float advance = font.getSplitter().stringWidth(FormattedCharSequence.codepoint(codePoint, plain));
            run.width += advance;
            width[0] += advance;
            return true;
        });
        int alpha = (color & 0xFC000000) == 0 ? 255 : color >>> 24;
        double time = (System.nanoTime() / 1_000_000_000d) % 3600;
        long tick = System.nanoTime() / 16_666_667L;
        if (tick != lastTick) {
            lastTick = tick;
            if (tick >= flashUntil && FLASH_RANDOM.nextFloat() < .005f) flashUntil = tick + 12;
        }
        boolean flashing = tick < flashUntil;
        MultiBufferSource additive = type -> buffers.getBuffer(GlowType.of(type));
        // GUI panels already write depth at z=0; every text layer must sit in front of them.
        Matrix4f back = new Matrix4f(matrix).translate(0, 0, .01f);
        Matrix4f front = new Matrix4f(matrix).translate(0, 0, .03f);
        // Submit all halos before solid text so neighboring letters cannot erase the foreground.
        for (Run run : runs) {
            float rx = x + run.offset;
            if (run.rarity == CalamityRarity.COSMIC_PURPLE || run.rarity == CalamityRarity.CALAMITY_RED) {
                boolean cosmic = run.rarity == CalamityRarity.COSMIC_PURPLE;
                sprite(GLOW, rx + run.width / 2, y + font.lineHeight / 3f, 12 * 1.6f * SOURCE_SCALE,
                        run.width * 1.2f, Math.PI / 2,
                        cosmic ? 0x412657 : 0xB4144B, alpha / 255f, back, additive, mode, light);
                for (int i = 0; i < 8; i++) {
                    double f = i * .79, angle = f + time * 2;
                    float dx, dy, scale = 1;
                    if (cosmic) {
                        float pulse = (float)(2.5 + Math.sin(time * 5)) * SOURCE_SCALE;
                        dx = (float)Math.cos(angle) * pulse;
                        dy = (float)Math.sin(angle) * pulse;
                    } else {
                        float pulse = (float)(10 + Math.sin(time * 20));
                        dx = (float)(Math.cos(angle) * pulse * .4 + Math.sin((y / SOURCE_SCALE + f * 100 + time * 20) * .05) * 2) * SOURCE_SCALE;
                        dy = (float)-Math.abs(Math.sin(angle)) * 5 * SOURCE_SCALE;
                        scale = (float)(1.03 * (.95 + .05 * Math.sin(time * 15 + f * 2)));
                    }
                    Matrix4f halo = new Matrix4f(back).translate(rx + dx, y + dy, 0).scale(scale).translate(-rx, -y, 0);
                    drawText(font, run.text(cosmic ? 0x67428A : 0xF21B1B), rx, y, alpha / 2, halo, additive, mode, 0, light);
                }
            }
        }
        for (Run run : runs) {
            float rx = x + run.offset;
            if (run.rarity == null) {
                font.drawInBatch(run.text(null), rx, y, color, shadow, new Matrix4f(front), buffers, mode, background, light);
                continue;
            }
            if (run.rarity == CalamityRarity.BURNISHED_AURIC) {
                // One flash state for every gold name, updated at 60 Hz rather than once per glyph/render pass.
                float dx = flashing ? (float)Math.sin(tick * 2.3) * 8 * SOURCE_SCALE : 0;
                float dy = flashing ? (float)Math.cos(tick * 1.7) * 4.8f * SOURCE_SCALE : 0;
                rx += dx;
                float ry = y + dy;
                outline(font, run, rx, ry, flashing ? 0x00FFFF : 0xFFDC16, 8, alpha, back, buffers, mode, light);
                drawText(font, run.text(0x4D0021), rx, ry, alpha, front, buffers, mode, background, light);
                for (Glyph g : run.glyphs) {
                    float shine = (float)Math.pow((Math.sin((rx + g.offset) / SOURCE_SCALE * .02 - time * 1.5) + 1) * .5, 120);
                    FormattedCharSequence glyph = FormattedCharSequence.codepoint(g.codePoint,
                            g.style.withColor(flashing ? 0x5ACFFF : 0xFEE775));
                    drawText(font, glyph, rx + g.offset, ry, Math.round(alpha * shine),
                            new Matrix4f(front).translate(0, 0, .01f), buffers, mode, 0, light);
                }
            } else {
                boolean cosmic = run.rarity == CalamityRarity.COSMIC_PURPLE;
                outline(font, run, rx, y, cosmic ? 0xCE84FF : 0xFAB3B3, 4, alpha, back, buffers, mode, light);
                drawText(font, run.text(0), rx, y, alpha, front, buffers, mode, background, light);
                if (cosmic) sparkles(run, rx, y, time, alpha / 255f, front, additive, mode, light);
            }
        }
        return (int)(x + width[0]) + (shadow ? 1 : 0);
    }

    private static void outline(Font font, Run run, float x, float y, int color, int directions, int alpha,
            Matrix4f matrix, MultiBufferSource buffers, Font.DisplayMode mode, int light) {
        for (int i = 0; i < directions; i++) {
            double angle = i * Math.PI * 2 / directions;
            drawText(font, run.text(color), x + (float)Math.cos(angle), y + (float)Math.sin(angle),
                    alpha, matrix, buffers, mode, 0, light);
        }
    }

    private static void drawText(Font font, FormattedCharSequence text, float x, float y, int alpha,
            Matrix4f matrix, MultiBufferSource buffers, Font.DisplayMode mode, int background, int light) {
        // Font.adjustColor makes alpha < 4 opaque; discard only these invisible tail samples.
        if (alpha < 4) return;
        font.drawInBatch(text, x, y, alpha << 24 | 0xFFFFFF, false, new Matrix4f(matrix), buffers, mode, background, light);
    }

    private static void sparkles(Run run, float x, float y, double time, float alpha, Matrix4f matrix,
            MultiBufferSource buffers, Font.DisplayMode mode, int light) {
        Random random = new Random(1);
        int sourceWidth = (int)(run.width / SOURCE_SCALE);
        int count = random.nextInt(Math.max(1, sourceWidth / 5 - sourceWidth / 7)) + sourceWidth / 7 + 1;
        for (int i = 0; i < count; i++) {
            float px = random.nextFloat() * run.width;
            float py = random.nextFloat() * 9 * .6f + SOURCE_SCALE;
            double life = (time * 4 + random.nextFloat() * Math.PI * 2) % (Math.PI * 2);
            float strength = Math.max(0, (float)Math.sin(life));
            float size = (float)(30 * SOURCE_SCALE * life / (Math.PI * 2));
            float sy = y + py + (float)(-life * 4.5 + 2) * SOURCE_SCALE;
            sprite(SPARKLE, x + px, sy, size * .3f, size * .3f, time, 0xCBC9CC,
                    alpha * strength, matrix, buffers, mode, light);
            sprite(SPARKLE, x + px, sy, size, size, time, 0xCBC9CC,
                    alpha * strength * .5f, matrix, buffers, mode, light);
            float wide = (float)(30 * SOURCE_SCALE * (Math.sin(life / (Math.PI / 2)) + 1) * .2);
            sprite(SPARKLE, x + px, sy, wide, size * .15f, time, 0x412657,
                    alpha * strength, matrix, buffers, mode, light);
            sprite(SPARKLE, x + px, sy, size * .15f, wide, time, 0x412657,
                    alpha * strength, matrix, buffers, mode, light);
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("arkofcosmos", "textures/fx/" + name + ".png");
    }

    private static void sprite(ResourceLocation texture, float x, float y, float width, float height, double angle,
            int color, float alpha, Matrix4f matrix, MultiBufferSource buffers, Font.DisplayMode mode, int light) {
        if (alpha <= 0) return;
        VertexConsumer out = buffers.getBuffer(mode == Font.DisplayMode.SEE_THROUGH ? RenderType.textSeeThrough(texture) : RenderType.text(texture));
        Matrix4f pose = new Matrix4f(matrix).translate(x, y, 0).rotateZ((float)angle);
        for (int i = 0; i < 4; i++) {
            float u = i == 0 || i == 1 ? 0 : 1, v = i == 0 || i == 3 ? 0 : 1;
            out.vertex(pose, (u - .5f) * width, (v - .5f) * height, 0)
                    .color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha)
                    .uv(u, v).uv2(light).endVertex();
        }
    }

    private static final class GlowType extends RenderType {
        private static final Map<RenderType, RenderType> TYPES = new HashMap<>();
        private GlowType(RenderType original) {
            super("calamity_rarity_glow", original.format(), original.mode(), original.bufferSize(), false, false,
                    () -> {
                        original.setupRenderState();
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    }, original::clearRenderState);
        }
        static RenderType of(RenderType type) { return TYPES.computeIfAbsent(type, GlowType::new); }
    }
}
