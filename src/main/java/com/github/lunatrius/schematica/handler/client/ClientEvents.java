package com.github.lunatrius.schematica.handler.client;

import com.github.lunatrius.core.handler.DelayedGuiDisplayTicker;
import com.github.lunatrius.schematica.client.renderer.RenderSchematic;
import com.github.lunatrius.schematica.handler.QueueTickHandler;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.world.World;

import java.util.List;

public final class ClientEvents {
    private static final OverlayHandler OVERLAY_HANDLER = new OverlayHandler();
    private static final WorldHandler WORLD_HANDLER = new WorldHandler();

    private ClientEvents() {}

    public static void onClientTick() {
        TickHandler.INSTANCE.onClientTick();
        QueueTickHandler.INSTANCE.onClientTick();
        DelayedGuiDisplayTicker.tick();
    }

    public static void onRenderTick() {
        RenderTickHandler.INSTANCE.onRenderTick();
    }

    public static void onRenderWorldLast(final float partialTicks) {
        RenderSchematic.INSTANCE.onRenderWorldLast(partialTicks);
        EspHandler.INSTANCE.onRenderWorld(partialTicks);
    }

    public static void onInput() {
        InputHandler.INSTANCE.onInput();
    }

    public static boolean onScreenOpen(final GuiScreen screen) {
        return GuiHandler.INSTANCE.shouldSuppress(screen);
    }

    public static void onWorldLoad(final World world) {
        WORLD_HANDLER.onLoad(world);
    }

    public static void onWorldUnload(final World world) {
        WORLD_HANDLER.onUnload(world);
    }

    public static void onDisconnect() {
        TickHandler.INSTANCE.onClientDisconnect();
    }

    public static void onDebugText(final List<String> left, final List<String> right) {
        OVERLAY_HANDLER.onDebugText(left, right);
    }
}
