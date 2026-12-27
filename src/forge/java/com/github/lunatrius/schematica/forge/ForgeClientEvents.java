package com.github.lunatrius.schematica.forge;

import com.github.lunatrius.schematica.handler.client.ClientEvents;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

public class ForgeClientEvents {
    @SubscribeEvent
    public void onClientTick(final TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ClientEvents.onClientTick();
        }
    }

    @SubscribeEvent
    public void onRenderTick(final TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            ClientEvents.onRenderTick();
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(final RenderWorldLastEvent event) {
        ClientEvents.onRenderWorldLast(event.partialTicks);
    }

    @SubscribeEvent
    public void onInput(final InputEvent event) {
        ClientEvents.onInput();
    }

    @SubscribeEvent
    public void onGuiOpen(final GuiOpenEvent event) {
        if (ClientEvents.onScreenOpen(event.gui)) {
            event.gui = null;
        }
    }

    @SubscribeEvent
    public void onWorldLoad(final WorldEvent.Load event) {
        ClientEvents.onWorldLoad(event.world);
    }

    @SubscribeEvent
    public void onWorldUnload(final WorldEvent.Unload event) {
        ClientEvents.onWorldUnload(event.world);
    }

    @SubscribeEvent
    public void onDisconnect(final FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        ClientEvents.onDisconnect();
    }

    @SubscribeEvent
    public void onDebugText(final RenderGameOverlayEvent.Text event) {
        ClientEvents.onDebugText(event.left, event.right);
    }
}
