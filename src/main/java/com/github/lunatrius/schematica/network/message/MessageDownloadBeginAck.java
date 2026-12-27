package com.github.lunatrius.schematica.network.message;

import com.github.lunatrius.schematica.handler.DownloadHandler;
import com.github.lunatrius.schematica.network.transfer.SchematicTransfer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;

import java.io.IOException;

public class MessageDownloadBeginAck implements ServerboundMessage {
    @Override
    public void read(final PacketBuffer buf) throws IOException {
        // NOOP
    }

    @Override
    public void write(final PacketBuffer buf) {
        // NOOP
    }

    @Override
    public void handle(final EntityPlayerMP player) {
        final SchematicTransfer transfer = DownloadHandler.INSTANCE.transferMap.get(player);
        if (transfer != null) {
            transfer.setState(SchematicTransfer.State.CHUNK_WAIT);
        }
    }
}
