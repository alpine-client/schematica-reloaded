package com.github.lunatrius.schematica.network.message;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.handler.DownloadHandler;
import com.github.lunatrius.schematica.reference.Names;
import com.github.lunatrius.schematica.world.schematic.SchematicFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ChatComponentTranslation;

import java.io.File;
import java.io.IOException;

public class MessageDownloadEnd implements ClientboundMessage {
    public String name;

    public MessageDownloadEnd() {
    }

    public MessageDownloadEnd(final String name) {
        this.name = name;
    }

    @Override
    public void read(final PacketBuffer buf) throws IOException {
        this.name = buf.readStringFromBuffer(Short.MAX_VALUE);
    }

    @Override
    public void write(final PacketBuffer buf) {
        buf.writeString(this.name);
    }

    @Override
    public ServerboundMessage handle() {
        final File directory = Schematica.proxy.getPlayerSchematicDirectory(null, true);
        final boolean success = SchematicFormat.writeToFile(directory, this.name, null, DownloadHandler.INSTANCE.schematic);

        if (success) {
            Minecraft.getMinecraft().thePlayer.addChatMessage(new ChatComponentTranslation(Names.Command.Download.Message.DOWNLOAD_SUCCEEDED, this.name));
        }

        DownloadHandler.INSTANCE.schematic = null;

        return null;
    }
}
