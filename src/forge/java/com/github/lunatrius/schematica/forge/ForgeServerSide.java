package com.github.lunatrius.schematica.forge;

import com.github.lunatrius.schematica.handler.PlayerHandler;
import com.github.lunatrius.schematica.proxy.ServerProxy;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;

public class ForgeServerSide implements ForgeSide {
    @Override
    public void init() {
        MinecraftForge.EVENT_BUS.register(PlayerHandler.INSTANCE);
    }

    @Override
    public void serverStarting(final MinecraftServer server) {
        ((ServerProxy) SchematicaForge.proxy).setServer(server);
    }
}
