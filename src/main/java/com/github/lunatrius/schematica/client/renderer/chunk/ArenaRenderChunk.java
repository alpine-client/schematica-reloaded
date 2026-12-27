package com.github.lunatrius.schematica.client.renderer.chunk;

import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.util.EnumWorldBlockLayer;

/** A render chunk that keeps its vertices in a {@link VertexArena}, relative to the origin of the schematic. */
public interface ArenaRenderChunk {
    VertexArena.Slot getSlot(EnumWorldBlockLayer layer);

    /** Returns how the vertices compiled for this chunk are grouped, or null if they aren't. */
    QuadGroups getGroups(EnumWorldBlockLayer layer, CompiledChunk compiledChunk);
}
