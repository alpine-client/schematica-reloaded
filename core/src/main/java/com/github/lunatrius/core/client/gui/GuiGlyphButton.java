package com.github.lunatrius.core.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;

/** A button with an enlarged symbol in front of its text. */
public class GuiGlyphButton extends GuiButton {
    private static final int COLOR_NORMAL = 0xE0E0E0;
    private static final int COLOR_DISABLED = 0xA0A0A0;
    private static final int COLOR_HOVERED = 0xFFFFA0;

    public String glyph;
    /** Overrides the color of the glyph and the text, unless it is 0. */
    public int textColor;
    private final float glyphScale;

    public GuiGlyphButton(final int id, final int x, final int y, final int width, final int height, final String text, final String glyph, final float glyphScale) {
        super(id, x, y, width, height, text);
        this.glyph = glyph;
        this.glyphScale = glyphScale;
    }

    @Override
    public void drawButton(final Minecraft minecraft, final int mouseX, final int mouseY) {
        if (!this.visible) {
            return;
        }

        // Let vanilla draw the background only
        final String text = this.displayString;
        this.displayString = "";
        super.drawButton(minecraft, mouseX, mouseY);
        this.displayString = text;

        final FontRenderer fontRenderer = minecraft.fontRendererObj;
        final int color = this.textColor != 0 ? this.textColor : !this.enabled ? COLOR_DISABLED : this.hovered ? COLOR_HOVERED : COLOR_NORMAL;
        final int glyphWidth = (int) (fontRenderer.getStringWidth(this.glyph) * this.glyphScale);
        final int x = this.xPosition + (this.width - glyphWidth - fontRenderer.getStringWidth(text)) / 2;

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, this.yPosition + (this.height - fontRenderer.FONT_HEIGHT * this.glyphScale) / 2.0F, 0.0F);
        GlStateManager.scale(this.glyphScale, this.glyphScale, 1.0F);
        fontRenderer.drawStringWithShadow(this.glyph, 0, 0, color);
        GlStateManager.popMatrix();

        fontRenderer.drawStringWithShadow(text, x + glyphWidth, this.yPosition + (this.height - 8) / 2, color);
    }
}
