package com.github.lunatrius.schematica.client.gui.config.button;

import com.github.lunatrius.schematica.config.property.DoubleProperty;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * @author Thomas Wearmouth
 * Created on 05/10/2024
 */
public final class DoubleSlider extends PropertySlider<DoubleProperty> {
    public DoubleSlider(final DoubleProperty property, final int id, final int xPos, final int yPos, final int width, final int height) {
        super(property, id, xPos, yPos, width, height, property.getMinimumValue(), property.getMaximumValue(), property.getValue());
        updateDisplayString();
    }

    private BigDecimal getValue() {
        // The position isn't exact, for example 0.3 can turn into 0.29999999999999993
        return BigDecimal.valueOf(getSliderValue())
                .setScale(8, RoundingMode.HALF_UP)
                .setScale(this.property.getPrecision(), RoundingMode.DOWN);
    }

    @Override
    protected void writeProperty() {
        this.property.setValue(getValue().doubleValue());
    }

    @Override
    protected String formatValue() {
        return getValue().toPlainString();
    }
}
