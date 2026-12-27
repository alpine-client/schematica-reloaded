package com.github.lunatrius.schematica.client.renderer.chunk.container;

import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlay;
import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlayList;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.chunk.ListedRenderChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.EnumWorldBlockLayer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.IntBuffer;

public class SchematicChunkRenderContainerList extends SchematicChunkRenderContainer {
    private IntBuffer displayLists = BufferUtils.createIntBuffer(256);

    @Override
    public void renderChunkLayer(final EnumWorldBlockLayer layer) {
        if (this.initialized && !this.renderChunks.isEmpty()) {
            this.displayLists = prepareBuffer(this.displayLists, this.renderChunks.size());

            for (final RenderChunk renderChunk : this.renderChunks) {
                addDisplayList(((ListedRenderChunk) renderChunk)
                        .getDisplayList(layer, renderChunk.getCompiledChunk()));
            }

            render();
            this.renderChunks.clear();
        }
    }

    @Override
    public void renderOverlay() {
        if (this.initialized && !this.renderOverlays.isEmpty()) {
            this.displayLists = prepareBuffer(this.displayLists, this.renderOverlays.size());

            for (final RenderOverlay renderOverlay : this.renderOverlays) {
                addDisplayList(((RenderOverlayList) renderOverlay)
                        .getDisplayList(EnumWorldBlockLayer.TRANSLUCENT, renderOverlay.getCompiledChunk()));
            }

            render();
            this.renderOverlays.clear();
        }
    }

    private void addDisplayList(final int displayList) {
        if (displayList != -1) {
            this.displayLists.put(displayList);
        }
    }

    private void render() {
        this.displayLists.flip();

        GlStateManager.pushMatrix();
        translateToSchematic();
        GL11.glCallLists(this.displayLists);
        GlStateManager.popMatrix();
        GlStateManager.resetColor();
    }
}
