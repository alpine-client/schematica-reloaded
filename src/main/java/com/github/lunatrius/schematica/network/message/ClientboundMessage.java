package com.github.lunatrius.schematica.network.message;

import javax.annotation.Nullable;

public interface ClientboundMessage extends Message {
    /** @return the reply to send to the server, if any */
    @Nullable
    ServerboundMessage handle();
}
