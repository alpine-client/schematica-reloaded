package com.github.lunatrius.schematica.network;

import com.github.lunatrius.schematica.network.message.ClientboundMessage;
import com.github.lunatrius.schematica.network.message.Message;
import com.github.lunatrius.schematica.network.message.MessageCapabilities;
import com.github.lunatrius.schematica.network.message.MessageDownloadBegin;
import com.github.lunatrius.schematica.network.message.MessageDownloadBeginAck;
import com.github.lunatrius.schematica.network.message.MessageDownloadChunk;
import com.github.lunatrius.schematica.network.message.MessageDownloadChunkAck;
import com.github.lunatrius.schematica.network.message.MessageDownloadEnd;
import com.github.lunatrius.schematica.network.message.ServerboundMessage;
import com.github.lunatrius.schematica.reference.Reference;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketBuffer;

import java.io.IOException;
import java.util.function.Supplier;

/**
 * Encodes messages the same way on every loader: the message's id as a byte, followed by its fields.
 * This is the format of Forge's SimpleNetworkWrapper, which older versions of the mod use.
 */
public final class PacketHandler {
    public static final String CHANNEL = Reference.MOD_ID;

    private PacketHandler() {}

    private enum Type {
        CAPABILITIES(MessageCapabilities.class, MessageCapabilities::new),
        DOWNLOAD_BEGIN(MessageDownloadBegin.class, MessageDownloadBegin::new),
        DOWNLOAD_BEGIN_ACK(MessageDownloadBeginAck.class, MessageDownloadBeginAck::new),
        DOWNLOAD_CHUNK(MessageDownloadChunk.class, MessageDownloadChunk::new),
        DOWNLOAD_CHUNK_ACK(MessageDownloadChunkAck.class, MessageDownloadChunkAck::new),
        DOWNLOAD_END(MessageDownloadEnd.class, MessageDownloadEnd::new);

        private static final Type[] VALUES = values();

        private final Class<? extends Message> type;
        private final Supplier<? extends Message> factory;

        <T extends Message> Type(final Class<T> type, final Supplier<T> factory) {
            this.type = type;
            this.factory = factory;
        }
    }

    public static PacketBuffer encode(final Message message) {
        for (final Type type : Type.VALUES) {
            if (type.type == message.getClass()) {
                final PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
                buf.writeByte(type.ordinal());
                message.write(buf);
                return buf;
            }
        }

        throw new IllegalArgumentException("Unknown message: " + message.getClass().getName());
    }

    public static ClientboundMessage decodeClientbound(final ByteBuf buf) throws IOException {
        return decode(buf, ClientboundMessage.class);
    }

    public static ServerboundMessage decodeServerbound(final ByteBuf buf) throws IOException {
        return decode(buf, ServerboundMessage.class);
    }

    private static <T extends Message> T decode(final ByteBuf buf, final Class<T> direction) throws IOException {
        if (!buf.isReadable()) {
            throw new IOException("Empty message");
        }

        final int id = buf.readUnsignedByte();
        if (id >= Type.VALUES.length || !direction.isAssignableFrom(Type.VALUES[id].type)) {
            throw new IOException("Unexpected message id: " + id);
        }

        final T message = direction.cast(Type.VALUES[id].factory.get());
        message.read(new PacketBuffer(buf));
        return message;
    }
}
