package com.github.lunatrius.schematica.handler.client;

import com.github.lunatrius.schematica.client.printer.SchematicPrinter;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiEditSign;

public class GuiHandler {
    public static final GuiHandler INSTANCE = new GuiHandler();

    /** Whether the screen should be kept from opening, because the printer has just placed the sign it is for. */
    public boolean shouldSuppress(final GuiScreen screen) {
        return SchematicPrinter.INSTANCE.isPrinting() && screen instanceof GuiEditSign;
    }
}
