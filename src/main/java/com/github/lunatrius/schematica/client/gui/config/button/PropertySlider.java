package com.github.lunatrius.schematica.client.gui.config.button;

import com.github.lunatrius.schematica.config.property.Property;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.MathHelper;

/**
 * @author Thomas Wearmouth
 * Created on 05/10/2024
 */
public abstract class PropertySlider<T extends Property<?>> extends PropertyButton<T> {
    private static final int KNOB_WIDTH = 8;

    private final double minimum;
    private final double maximum;
    /** The position of the knob, from 0 to 1. */
    private double position;
    private boolean dragging;

    protected PropertySlider(final T property, final int id, final int xPos, final int yPos, final int width, final int height, final double minimum, final double maximum, final double value) {
        super(property, id, xPos, yPos, width, height, "");
        this.minimum = minimum;
        this.maximum = maximum;
        this.position = (value - minimum) / (maximum - minimum);
    }

    protected double getSliderValue() {
        return this.position * (this.maximum - this.minimum) + this.minimum;
    }

    /** Stores the slider's value in the property. */
    protected abstract void writeProperty();

    /** The slider's value, as shown on the button. */
    protected abstract String formatValue();

    protected final void updateDisplayString() {
        this.displayString = formatValue();
    }

    private void setPosition(final int mouseX) {
        this.position = MathHelper.clamp_double((mouseX - (this.xPosition + KNOB_WIDTH / 2)) / (double) (this.width - KNOB_WIDTH), 0.0, 1.0);
        writeProperty();
        updateDisplayString();
    }

    @Override
    protected int getHoverState(final boolean mouseOver) {
        // Always draws the background as disabled, the knob stands out from it
        return 0;
    }

    @Override
    protected void mouseDragged(final Minecraft mc, final int mouseX, final int mouseY) {
        if (!this.visible) {
            return;
        }

        if (this.dragging) {
            setPosition(mouseX);
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        final int knobX = this.xPosition + (int) (this.position * (this.width - KNOB_WIDTH));
        drawTexturedModalRect(knobX, this.yPosition, 0, 66, KNOB_WIDTH / 2, this.height);
        drawTexturedModalRect(knobX + KNOB_WIDTH / 2, this.yPosition, 196, 66, KNOB_WIDTH / 2, this.height);
    }

    @Override
    public boolean mousePressed(final Minecraft mc, final int mouseX, final int mouseY) {
        if (!super.mousePressed(mc, mouseX, mouseY)) {
            return false;
        }

        setPosition(mouseX);
        this.dragging = true;
        return true;
    }

    @Override
    public void mouseReleased(final int mouseX, final int mouseY) {
        this.dragging = false;
    }
}
