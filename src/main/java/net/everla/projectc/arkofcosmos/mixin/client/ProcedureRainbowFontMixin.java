package net.everla.projectc.arkofcosmos.mixin.client;

import net.everla.projectc.arkofcosmos.item.ProcedureRarity;
import net.everla.projectc.arkofcosmos.client.CalamityRarityRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Font.class)
public abstract class ProcedureRainbowFontMixin {
    @Invoker("renderText")
    public abstract float ark$procedurerenderText(FormattedCharSequence text, float x, float y,
        int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
        Font.DisplayMode mode, int background, int light);

    @Unique
    private static boolean ark$procedureisAnimated(Style style) {
        return ProcedureRarity.FONT.equals(style.getFont());
    }

    @Inject(method = "drawInternal(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I",
        at = @At("HEAD"), cancellable = true)
    private void ark$procedurerenderSuperearth(FormattedCharSequence text, float x, float y,
            int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            Font.DisplayMode mode, int background, int light, CallbackInfoReturnable<Integer> callback) {
        if (CalamityRarityRenderer.marked(text)) {
            callback.setReturnValue(CalamityRarityRenderer.draw((Font)(Object)this, text, x, y, color, shadow,
                    matrix, buffers, mode, background, light));
            return;
        }
        boolean[] marked = {false};
        text.accept((index, style, codePoint) -> {
            marked[0] = ark$procedureisAnimated(style);
            return !marked[0];
        });
        if (!marked[0]) return;

        Font font = (Font)(Object)this;
        double phase = (System.currentTimeMillis() % 3000L) * Math.PI * 2 / 3000.0;
        int alpha = (color & 0xFC000000) == 0 ? 255 : color >>> 24;
        int outlineAlpha = Math.round(alpha * 0.28f);
        float[] cursor = {x};
        // Draw every outline first, then every foreground: neighboring outlines cannot cover letters.
        for (int pass = 0; pass < 2; pass++) {
            boolean outlinePass = pass == 0;
            cursor[0] = x;
            int[] character = {0};
            text.accept((index, style, codePoint) -> {
                boolean animated = ark$procedureisAnimated(style);
                Style glyphStyle = animated ? style.withFont(Style.DEFAULT_FONT) : style;
                if (ProcedureRarity.FONT.equals(style.getFont())) {
                    glyphStyle = glyphStyle.withColor(ProcedureRarity.currentColor(character[0] * 120L));
                }
                FormattedCharSequence glyph = FormattedCharSequence.codepoint(codePoint, glyphStyle);
                float floatingY = animated ? y + (float)Math.sin(phase + character[0] * 0.35) * 0.8f : y;
                if (outlinePass && animated && outlineAlpha > 0) {
                    int rgb = glyphStyle.getColor() == null ? color : glyphStyle.getColor().getValue();
                    // Match the glyph's grayscale brightness instead of washing dark colors out with white.
                    int brightness = Math.round(0.2126f * (rgb >> 16 & 255)
                        + 0.7152f * (rgb >> 8 & 255) + 0.0722f * (rgb & 255));
                    int edgeColor = brightness << 16 | (brightness * 253 / 255) << 8
                        | brightness * 242 / 255;
                    FormattedCharSequence edge = FormattedCharSequence.codepoint(codePoint,
                        glyphStyle.withColor(edgeColor));
                    for (int direction = 0; direction < 4; direction++) {
                        float dx = direction == 0 ? -1f : direction == 1 ? 1f : 0;
                        float dy = direction == 2 ? -1f : direction == 3 ? 1f : 0;
                        // Bypass adjustColor: it turns alpha values below 4 back into full opacity.
                        ark$procedurerenderText(edge, cursor[0] + dx, floatingY + dy,
                            outlineAlpha << 24 | 0xFFFFFF, false, new Matrix4f(matrix),
                            buffers, mode, 0, light);
                    }
                } else if (!outlinePass) {
                    font.drawInBatch(glyph, cursor[0], floatingY, color, shadow && !animated,
                        new Matrix4f(matrix).translate(0, 0, 0.03f), buffers, mode, background, light);
                }
                cursor[0] += font.getSplitter().stringWidth(glyph);
                character[0]++;
                return true;
            });
        }
        callback.setReturnValue((int)cursor[0] + (shadow ? 1 : 0));
    }
}
