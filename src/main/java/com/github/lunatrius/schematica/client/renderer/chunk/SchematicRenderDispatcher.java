package com.github.lunatrius.schematica.client.renderer.chunk;

import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlayList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.ListedRenderChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.EnumWorldBlockLayer;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
public class SchematicRenderDispatcher extends ChunkRenderDispatcher {
    @Override
    public ListenableFuture<Object> uploadChunk(
            final EnumWorldBlockLayer layer,
            final WorldRenderer buffer,
            final RenderChunk renderChunk,
            final CompiledChunk compiledChunk
    ) {
        if (!Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            return super.uploadChunk(layer, buffer, renderChunk, compiledChunk);
        }

        if (renderChunk instanceof ArenaRenderChunk) {
            final ArenaRenderChunk section = (ArenaRenderChunk) renderChunk;
            section.getSlot(layer).upload(buffer, section.getGroups(layer, compiledChunk));
        } else if (renderChunk instanceof RenderOverlayList) {
            uploadDisplayList(buffer, ((RenderOverlayList) renderChunk).getDisplayList(layer, compiledChunk), renderChunk);
        } else {
            uploadDisplayList(buffer, ((ListedRenderChunk) renderChunk).getDisplayList(layer, compiledChunk), renderChunk);
        }

        buffer.setTranslation(0.0, 0.0, 0.0);
        return Futures.immediateFuture(null);
    }
}
