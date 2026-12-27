package com.github.lunatrius.schematica.client.renderer.chunk.container;

import com.github.lunatrius.schematica.client.renderer.chunk.ArenaRenderChunk;
import com.github.lunatrius.schematica.client.renderer.chunk.QuadGroups;
import com.github.lunatrius.schematica.client.renderer.chunk.VertexArena;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.util.EnumWorldBlockLayer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.nio.IntBuffer;
import java.util.List;

public class SchematicChunkRenderContainerVbo extends SchematicChunkRenderContainer {
    private final VertexArena blockArena;
    private final VertexArena overlayArena;
    private IntBuffer firsts = BufferUtils.createIntBuffer(256);
    private IntBuffer counts = BufferUtils.createIntBuffer(256);
    private final QuadGroups.RangeConsumer addRange = this::addRange;
    private int regionFirst;

    public SchematicChunkRenderContainerVbo(final VertexArena blockArena, final VertexArena overlayArena) {
        this.blockArena = blockArena;
        this.overlayArena = overlayArena;
    }

    @Override
    public void renderChunkLayer(final EnumWorldBlockLayer layer) {
        if (this.initialized && !this.renderChunks.isEmpty()) {
            preRenderBlocks();
            render(this.renderChunks, layer, this::setupArrayPointersBlocks);
            postRenderBlocks();
            this.renderChunks.clear();
        }
    }

    @Override
    public void renderOverlay() {
        if (this.initialized && !this.renderOverlays.isEmpty()) {
            preRenderOverlay();
            render(this.renderOverlays, EnumWorldBlockLayer.TRANSLUCENT, this::setupArrayPointersOverlay);
            postRenderOverlay();
            this.renderOverlays.clear();
        }
    }

    /** Draws the visible parts of sections in the given order, with a single call for as long as they are in the same buffer. */
    private void render(
            final List<? extends RenderChunk> sections,
            final EnumWorldBlockLayer layer,
            final Runnable setupArrayPointers
    ) {
        this.firsts = prepareBuffer(this.firsts, sections.size() * QuadGroups.MAX_RANGES);
        this.counts = prepareBuffer(this.counts, sections.size() * QuadGroups.MAX_RANGES);

        GlStateManager.pushMatrix();
        translateToSchematic();

        int bufferId = -1;
        for (final RenderChunk section : sections) {
            final VertexArena.Region region = ((ArenaRenderChunk) section).getSlot(layer).getRegion();
            if (region == null || region.getCount() == 0) {
                continue;
            }

            if (region.getBufferId() != bufferId) {
                draw();
                bufferId = region.getBufferId();
                OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, bufferId);
                setupArrayPointers.run();
            }

            this.totalVertices += region.getCount();
            this.regionFirst = region.getFirst();
            final QuadGroups groups = region.getGroups();
            if (groups == null) {
                addRange(0, region.getCount());
            } else {
                groups.addVisible(this.cameraX, this.cameraY, this.cameraZ, this.addRange);
            }
        }

        draw();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        GlStateManager.popMatrix();
        GlStateManager.resetColor();
    }

    private void addRange(final int first, final int count) {
        this.firsts.put(this.regionFirst + first);
        this.counts.put(count);
        this.drawnVertices += count;
    }

    private void draw() {
        if (this.firsts.position() > 0) {
            this.firsts.flip();
            this.counts.flip();
            GL14.glMultiDrawArrays(GL11.GL_QUADS, this.firsts, this.counts);
            this.firsts.clear();
            this.counts.clear();
        }
    }

    private void preRenderBlocks() {
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
    }

    private void postRenderBlocks() {
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
    }

    private void setupArrayPointersBlocks() {
        final int stride = this.blockArena.getStride();
        GL11.glVertexPointer(3, GL11.GL_FLOAT, stride, 0L);
        GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, stride, 12L);
        GL11.glTexCoordPointer(2, GL11.GL_FLOAT, stride, 16L);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glTexCoordPointer(2, GL11.GL_SHORT, stride, 24L);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    private void preRenderOverlay() {
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
    }

    private void postRenderOverlay() {
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
    }

    private void setupArrayPointersOverlay() {
        final int stride = this.overlayArena.getStride();
        GL11.glVertexPointer(3, GL11.GL_FLOAT, stride, 0L);
        GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, stride, 12L);
    }
}
