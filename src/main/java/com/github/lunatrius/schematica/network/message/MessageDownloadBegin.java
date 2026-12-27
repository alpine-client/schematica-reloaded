package com.github.lunatrius.schematica.network.message;

import com.github.lunatrius.schematica.api.ISchematic;
import com.github.lunatrius.schematica.handler.DownloadHandler;
import com.github.lunatrius.schematica.world.storage.Schematic;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

import java.io.IOException;

public class MessageDownloadBegin implements ClientboundMessage {
    public ItemStack icon;
    public int width;
    public int height;
    public int length;

    public MessageDownloadBegin() {
    }

    public MessageDownloadBegin(final ISchematic schematic) {
        this.icon = schematic.getIcon();
        this.width = schematic.getWidth();
        this.height = schematic.getHeight();
        this.length = schematic.getLength();
    }

    @Override
    public void read(final PacketBuffer buf) throws IOException {
        this.icon = buf.readItemStackFromBuffer();
        this.width = buf.readShort();
        this.height = buf.readShort();
        this.length = buf.readShort();
    }

    @Override
    public void write(final PacketBuffer buf) {
        buf.writeItemStackToBuffer(this.icon);
        buf.writeShort(this.width);
        buf.writeShort(this.height);
        buf.writeShort(this.length);
    }

    @Override
    public ServerboundMessage handle() {
        DownloadHandler.INSTANCE.schematic = new Schematic(this.icon, this.width, this.height, this.length);

        return new MessageDownloadBeginAck();
    }
}
