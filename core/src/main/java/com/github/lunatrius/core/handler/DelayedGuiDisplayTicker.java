package com.github.lunatrius.core.handler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

public class DelayedGuiDisplayTicker {
    private static GuiScreen guiScreen;
    private static int ticks;

    private DelayedGuiDisplayTicker() {}

    /** Has to be called at the end of every client tick. */
    public static void tick() {
        if (guiScreen != null && --ticks < 0) {
            final GuiScreen screen = guiScreen;
            guiScreen = null;
            Minecraft.getMinecraft().displayGuiScreen(screen);
        }
    }

    public static void create(final GuiScreen guiScreen, final int delay) {
        DelayedGuiDisplayTicker.guiScreen = guiScreen;
        DelayedGuiDisplayTicker.ticks = delay;
    }
}
