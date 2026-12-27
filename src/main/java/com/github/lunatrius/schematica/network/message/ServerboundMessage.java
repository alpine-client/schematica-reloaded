package com.github.lunatrius.schematica.network.message;

import net.minecraft.entity.player.EntityPlayerMP;

public interface ServerboundMessage extends Message {
    void handle(EntityPlayerMP player);
}
