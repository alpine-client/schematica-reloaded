package com.github.lunatrius.schematica.forge;

import com.github.lunatrius.schematica.network.PacketHandler;
import com.github.lunatrius.schematica.network.message.Message;
import com.github.lunatrius.schematica.network.message.ServerboundMessage;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLEventChannel;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;

import java.io.IOException;

public final class ForgeNetwork {
    private static FMLEventChannel channel;

    private ForgeNetwork() {}

    public static void init() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(PacketHandler.CHANNEL);
        channel.register(new ForgeNetwork());
    }

    public static void sendTo(final Message message, final EntityPlayerMP player) {
        channel.sendTo(createPacket(message), player);
    }

    private static FMLProxyPacket createPacket(final Message message) {
        return new FMLProxyPacket(PacketHandler.encode(message), PacketHandler.CHANNEL);
    }

    @SubscribeEvent
    public void onClientPacket(final FMLNetworkEvent.ClientCustomPacketEvent event) throws IOException {
        final ServerboundMessage reply = PacketHandler.decodeClientbound(event.packet.payload()).handle();
        if (reply != null) {
            event.reply = createPacket(reply);
        }
    }

    @SubscribeEvent
    public void onServerPacket(final FMLNetworkEvent.ServerCustomPacketEvent event) throws IOException {
        PacketHandler.decodeServerbound(event.packet.payload()).handle(((NetHandlerPlayServer) event.handler).playerEntity);
    }
}
