package com.github.lunatrius.schematica.network.message;

import com.github.lunatrius.schematica.handler.DownloadHandler;
import com.github.lunatrius.schematica.network.transfer.SchematicTransfer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;

import java.io.IOException;

public class MessageDownloadChunkAck implements ServerboundMessage {
    private int baseX;
    private int baseY;
    private int baseZ;

    public MessageDownloadChunkAck() {
    }

    public MessageDownloadChunkAck(final int baseX, final int baseY, final int baseZ) {
        this.baseX = baseX;
        this.baseY = baseY;
        this.baseZ = baseZ;
    }

    @Override
    public void read(final PacketBuffer buf) throws IOException {
        this.baseX = buf.readShort();
        this.baseY = buf.readShort();
        this.baseZ = buf.readShort();
    }

    @Override
    public void write(final PacketBuffer buf) {
        buf.writeShort(this.baseX);
        buf.writeShort(this.baseY);
        buf.writeShort(this.baseZ);
    }

    @Override
    public void handle(final EntityPlayerMP player) {
        final SchematicTransfer transfer = DownloadHandler.INSTANCE.transferMap.get(player);
        if (transfer != null) {
            transfer.confirmChunk(this.baseX, this.baseY, this.baseZ);
        }
    }
}
