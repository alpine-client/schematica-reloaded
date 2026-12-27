package com.github.lunatrius.schematica.forge;

import net.minecraft.server.MinecraftServer;

public interface ForgeSide {
    default void preInit() {}

    default void init() {}

    default void serverStarting(final MinecraftServer server) {}
}
