package com.github.lunatrius.schematica.client.renderer.chunk;

import net.minecraft.util.EnumWorldBlockLayer;

/** A render chunk that keeps its vertices in a {@link VertexArena}, relative to the origin of the schematic. */
public interface ArenaRenderChunk {
    VertexArena.Slot getSlot(EnumWorldBlockLayer layer);
}
