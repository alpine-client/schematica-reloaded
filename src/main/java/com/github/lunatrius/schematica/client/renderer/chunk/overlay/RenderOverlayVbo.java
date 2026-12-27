package com.github.lunatrius.schematica.client.renderer.chunk.overlay;

import com.github.lunatrius.schematica.client.renderer.chunk.ArenaRenderChunk;
import com.github.lunatrius.schematica.client.renderer.chunk.CompiledOverlay;
import com.github.lunatrius.schematica.client.renderer.chunk.QuadGroups;
import com.github.lunatrius.schematica.client.renderer.chunk.VertexArena;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumWorldBlockLayer;
import net.minecraft.world.World;

public class RenderOverlayVbo extends RenderOverlay implements ArenaRenderChunk {
    private final VertexArena.Slot slot;

    public RenderOverlayVbo(
            final World world,
            final RenderGlobal renderGlobal,
            final BlockPos pos,
            final int index,
            final VertexArena arena
    ) {
        super(world, renderGlobal, pos, index);
        this.slot = new VertexArena.Slot(arena);
    }

    @Override
    public VertexArena.Slot getSlot(final EnumWorldBlockLayer layer) {
        return this.slot;
    }

    @Override
    public QuadGroups getGroups(final EnumWorldBlockLayer layer, final CompiledChunk compiledChunk) {
        return compiledChunk instanceof CompiledOverlay ? ((CompiledOverlay) compiledChunk).getGroups() : null;
    }

    @Override
    public void deleteGlResources() {
        super.deleteGlResources();
        this.slot.delete();
    }
}
