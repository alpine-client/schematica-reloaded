package com.github.lunatrius.schematica.network.message;

import net.minecraft.network.PacketBuffer;

import java.io.IOException;

public interface Message {
    void read(PacketBuffer buf) throws IOException;

    void write(PacketBuffer buf);
}
