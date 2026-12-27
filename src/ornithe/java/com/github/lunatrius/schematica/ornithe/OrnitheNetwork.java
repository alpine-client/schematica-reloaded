package com.github.lunatrius.schematica.ornithe;

import com.github.lunatrius.schematica.network.PacketHandler;
import com.github.lunatrius.schematica.network.message.ServerboundMessage;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.networking.api.ChannelIdentifiers;
import net.ornithemc.osl.networking.api.ChannelRegistry;
import net.ornithemc.osl.networking.api.PacketBuffers;
import net.ornithemc.osl.networking.api.client.ClientPlayNetworking;

/** Understands servers that run Schematica on Forge. */
final class OrnitheNetwork {
    private static final NamespacedIdentifier CHANNEL = ChannelIdentifiers.legacy(PacketHandler.CHANNEL);

    private OrnitheNetwork() {}

    static void init() {
        ChannelRegistry.register(CHANNEL, true, true);
        ClientPlayNetworking.registerListener(CHANNEL, (context, buffer) -> {
            context.ensureOnMainThread();

            final ServerboundMessage reply = PacketHandler.decodeClientbound(PacketBuffers.unwrapped(buffer)).handle();
            if (reply != null) {
                // Forge doesn't tell OSL which channels it listens on, so a checked send would do nothing
                ClientPlayNetworking.sendNoCheck(CHANNEL, PacketBuffers.wrapped(PacketHandler.encode(reply)));
            }
        });
    }
}
