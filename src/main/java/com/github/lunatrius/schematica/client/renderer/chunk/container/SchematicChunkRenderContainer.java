package com.github.lunatrius.schematica.client.renderer.chunk.container;

import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlay;
import com.google.common.collect.Lists;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.ChunkRenderContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.Vec3;
import org.lwjgl.BufferUtils;

import java.nio.IntBuffer;
import java.util.List;

public abstract class SchematicChunkRenderContainer extends ChunkRenderContainer {
    protected List<RenderOverlay> renderOverlays = Lists.newArrayListWithCapacity(16 * 33 * 33);

    private double viewX;
    private double viewY;
    private double viewZ;

    /** The camera relative to the schematic. Differs from the view, which is at the feet of the player. */
    protected double cameraX;
    protected double cameraY;
    protected double cameraZ;

    /** How many vertices were drawn this frame, and how many there are in all sections that were drawn. */
    protected int drawnVertices;
    protected int totalVertices;

    @Override
    public void initialize(final double viewEntityX, final double viewEntityY, final double viewEntityZ) {
        super.initialize(viewEntityX, viewEntityY, viewEntityZ);
        this.viewX = viewEntityX;
        this.viewY = viewEntityY;
        this.viewZ = viewEntityZ;
        this.renderOverlays.clear();

        final Vec3 camera = ActiveRenderInfo.getPosition();
        this.cameraX = viewEntityX + camera.xCoord;
        this.cameraY = viewEntityY + camera.yCoord;
        this.cameraZ = viewEntityZ + camera.zCoord;
        this.drawnVertices = 0;
        this.totalVertices = 0;
    }

    public String getDebugInfo() {
        return String.format("Q: %d/%d", this.drawnVertices / 4, this.totalVertices / 4);
    }

    public void addRenderOverlay(final RenderOverlay renderOverlay) {
        this.renderOverlays.add(renderOverlay);
    }

    public abstract void renderOverlay();

    /** Moves to the origin of the schematic, which the vertices of all sections are relative to. */
    protected void translateToSchematic() {
        GlStateManager.translate(-this.viewX, -this.viewY, -this.viewZ);
    }

    /** Returns an empty buffer with space for the given amount of elements, reusing the old one if possible. */
    protected static IntBuffer prepareBuffer(final IntBuffer buffer, final int size) {
        if (buffer.capacity() < size) {
            return BufferUtils.createIntBuffer(Math.max(size, buffer.capacity() * 2));
        }

        buffer.clear();
        return buffer;
    }
}
