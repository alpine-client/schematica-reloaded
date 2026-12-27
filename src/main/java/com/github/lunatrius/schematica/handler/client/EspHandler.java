package com.github.lunatrius.schematica.handler.client;

import com.github.lunatrius.core.util.math.MBlockPos;
import com.github.lunatrius.schematica.client.renderer.RenderSchematic;
import com.github.lunatrius.schematica.client.renderer.chunk.CompiledOverlay;
import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlay;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.config.Configuration;
import com.github.lunatrius.schematica.proxy.ClientProxy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.BlockPos;
import net.minecraft.util.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Draws lines from the player to every highlighted block.
 * <p>
 * All lines share the same start, so the buffers only have to be filled again when the blocks change. Each frame just
 * moves the start, which is stored once for each color.
 *
 * @author Thomas Wearmouth
 * Created on 28/10/2024
 */
public final class EspHandler {
    private static final RenderOverlay.BlockType[] TYPES = RenderOverlay.BlockType.values();
    /** 65% opacity */
    private static final int ALPHA = 166;
    /** Three floats for the position, followed by four bytes for the color. */
    private static final int STRIDE = 16;

    // Has to come after the constants, which the constructor uses
    public static final EspHandler INSTANCE = new EspHandler();

    private final Minecraft mc = Minecraft.getMinecraft();
    private final ByteBuffer startVertices = BufferUtils.createByteBuffer(TYPES.length * STRIDE);
    /** The sections in the buffers, which are replaced by new objects whenever a block in them changes. */
    private final List<Section> sections = new ArrayList<>();
    private int limit = -1;
    /** Whether there are more blocks than the limit allows, so that the closest ones have to be chosen. */
    private boolean limited = false;
    private BlockPos limitedFrom = BlockPos.ORIGIN;
    private int vertexBuffer = -1;
    private int indexBuffer = -1;
    private int indexCount = 0;

    private static final class Section {
        private final BlockPos pos;
        private final CompiledOverlay overlay;

        private Section(final BlockPos pos, final CompiledOverlay overlay) {
            this.pos = pos;
            this.overlay = overlay;
        }
    }

    public void onRenderWorld(final float partialTicks) {
        final SchematicWorld schematic = ClientProxy.schematic;
        if (!Configuration.rendering.esp.getValue() || this.mc.thePlayer == null || schematic == null || !schematic.isRendering) {
            return;
        }

        final MBlockPos offset = schematic.position;
        final Vec3 start = this.mc.thePlayer.getPositionEyes(partialTicks).subtract(offset.x, offset.y, offset.z);
        update(start);

        if (this.indexCount > 0) {
            final boolean wasBlend = GL11.glGetBoolean(GL11.GL_BLEND);
            final boolean wasLineSmooth = GL11.glGetBoolean(GL11.GL_LINE_SMOOTH);
            final boolean wasTexture2D = GL11.glGetBoolean(GL11.GL_TEXTURE_2D);

            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glEnable(GL11.GL_LINE_SMOOTH);
            GL11.glDisable(GL11.GL_TEXTURE_2D);

            draw(offset, start);

            if (!wasBlend) GL11.glDisable(GL11.GL_BLEND);
            if (!wasLineSmooth) GL11.glDisable(GL11.GL_LINE_SMOOTH);
            if (wasTexture2D) GL11.glEnable(GL11.GL_TEXTURE_2D);
        }
    }

    private void update(final Vec3 start) {
        final int limit = Configuration.rendering.espLimit.getValue();
        final BlockPos startSection = new BlockPos(start.xCoord / 16.0D, start.yCoord / 16.0D, start.zCoord / 16.0D);

        if (limit == this.limit && !(this.limited && !startSection.equals(this.limitedFrom)) && !haveSectionsChanged()) {
            return;
        }

        int total = 0;
        this.sections.clear();
        for (final RenderOverlay renderOverlay : RenderSchematic.INSTANCE.getSchematicOverlays()) {
            final CompiledOverlay overlay = getTraced(renderOverlay);
            if (overlay != null) {
                this.sections.add(new Section(renderOverlay.getPosition(), overlay));
                total += overlay.getTracerCount();
            }
        }

        this.limit = limit;
        this.limited = total > limit;
        this.limitedFrom = startSection;

        List<Section> ordered = this.sections;
        if (this.limited) {
            ordered = new ArrayList<>(this.sections);
            ordered.sort(Comparator.comparingDouble(section -> section.pos.distanceSq(start.xCoord - 8.0D, start.yCoord - 8.0D, start.zCoord - 8.0D)));
        }

        upload(ordered, Math.min(total, limit));
    }

    private boolean haveSectionsChanged() {
        int count = 0;
        for (final RenderOverlay renderOverlay : RenderSchematic.INSTANCE.getSchematicOverlays()) {
            final CompiledOverlay overlay = getTraced(renderOverlay);
            if (overlay != null && (count >= this.sections.size() || this.sections.get(count++).overlay != overlay)) {
                return true;
            }
        }

        return count != this.sections.size();
    }

    private static CompiledOverlay getTraced(final RenderOverlay renderOverlay) {
        final CompiledChunk compiled = renderOverlay.getCompiledChunk();
        return compiled instanceof CompiledOverlay && ((CompiledOverlay) compiled).getTracerCount() > 0 ? (CompiledOverlay) compiled : null;
    }

    private void upload(final List<Section> ordered, final int amount) {
        this.indexCount = amount * 2;
        if (amount == 0) {
            return;
        }

        // The start vertices come first, they are filled in every frame
        final ByteBuffer vertices = BufferUtils.createByteBuffer((TYPES.length + amount) * STRIDE);
        final IntBuffer indices = BufferUtils.createIntBuffer(amount * 2);
        vertices.position(TYPES.length * STRIDE);

        int added = 0;
        for (final Section section : ordered) {
            final CompiledOverlay overlay = section.overlay;
            final int count = Math.min(overlay.getTracerCount(), amount - added);

            for (int i = 0; i < count; i++) {
                final RenderOverlay.BlockType type = overlay.getTracerType(i);
                putVertex(vertices,
                        section.pos.getX() + overlay.getTracerX(i) + 0.5F,
                        section.pos.getY() + overlay.getTracerY(i) + 0.5F,
                        section.pos.getZ() + overlay.getTracerZ(i) + 0.5F,
                        type.color);
                indices.put(TYPES.length + added++);
                indices.put(type.ordinal());
            }
        }

        vertices.flip();
        indices.flip();

        if (this.vertexBuffer == -1) {
            this.vertexBuffer = OpenGlHelper.glGenBuffers();
            this.indexBuffer = OpenGlHelper.glGenBuffers();
        }

        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.vertexBuffer);
        GL15.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, vertices, GL15.GL_DYNAMIC_DRAW);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        OpenGlHelper.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.indexBuffer);
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_DYNAMIC_DRAW);
        OpenGlHelper.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    private void draw(final MBlockPos offset, final Vec3 start) {
        this.startVertices.clear();
        for (final RenderOverlay.BlockType type : TYPES) {
            putVertex(this.startVertices, (float) start.xCoord, (float) start.yCoord, (float) start.zCoord, type.color);
        }
        this.startVertices.flip();

        final RenderManager manager = this.mc.getRenderManager();
        GlStateManager.pushMatrix();
        GlStateManager.translate(offset.x - manager.viewerPosX, offset.y - manager.viewerPosY, offset.z - manager.viewerPosZ);

        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.vertexBuffer);
        GL15.glBufferSubData(OpenGlHelper.GL_ARRAY_BUFFER, 0L, this.startVertices);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glVertexPointer(3, GL11.GL_FLOAT, STRIDE, 0L);
        GL11.glColorPointer(4, GL11.GL_UNSIGNED_BYTE, STRIDE, 12L);

        OpenGlHelper.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.indexBuffer);
        GL11.glDrawElements(GL11.GL_LINES, this.indexCount, GL11.GL_UNSIGNED_INT, 0L);
        OpenGlHelper.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, 0);

        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        GlStateManager.popMatrix();
        GlStateManager.resetColor();
    }

    private static void putVertex(final ByteBuffer buffer, final float x, final float y, final float z, final int color) {
        buffer.putFloat(x).putFloat(y).putFloat(z);
        buffer.put((byte) (color >> 16)).put((byte) (color >> 8)).put((byte) color).put((byte) ALPHA);
    }
}
