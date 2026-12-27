package com.github.lunatrius.schematica.client.renderer.chunk;

import com.github.lunatrius.schematica.client.renderer.chunk.overlay.RenderOverlay;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.util.EnumWorldBlockLayer;

import java.util.Arrays;

public class CompiledOverlay extends CompiledChunk {
    private static final RenderOverlay.BlockType[] TYPES = RenderOverlay.BlockType.values();
    private static final int[] NO_TRACERS = new int[0];

    /** Every highlighted block, as 4 bits for each of x, y and z in the section, followed by the type. */
    private int[] tracers = NO_TRACERS;

    private QuadGroups groups = null;

    /** Returns how the quads are grouped, or null if they are sorted by distance instead. */
    public QuadGroups getGroups() {
        return this.groups;
    }

    public void setGroups(final QuadGroups groups) {
        this.groups = groups;
    }

    /**
     * Collects the blocks to trace. They belong to the compiled section, so they are replaced or dropped along with it.
     *
     * @param types the type of every block in the section, or null for nothing, with one block of padding on each side
     */
    public void setTracers(final RenderOverlay.BlockType[][][] types) {
        final int[] found = new int[16 * 16 * 16];
        int count = 0;

        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    final RenderOverlay.BlockType type = types[x + 1][y + 1][z + 1];
                    if (type != null) {
                        found[count++] = x | y << 4 | z << 8 | type.ordinal() << 12;
                    }
                }
            }
        }

        this.tracers = count == 0 ? NO_TRACERS : Arrays.copyOf(found, count);
    }

    public int getTracerCount() {
        return this.tracers.length;
    }

    public int getTracerX(final int index) {
        return this.tracers[index] & 15;
    }

    public int getTracerY(final int index) {
        return this.tracers[index] >> 4 & 15;
    }

    public int getTracerZ(final int index) {
        return this.tracers[index] >> 8 & 15;
    }

    public RenderOverlay.BlockType getTracerType(final int index) {
        return TYPES[this.tracers[index] >> 12];
    }

    @Override
    public void setLayerStarted(final EnumWorldBlockLayer layer) {
        if (layer == EnumWorldBlockLayer.TRANSLUCENT) {
            super.setLayerStarted(layer);
        }
    }

    @Override
    public void setLayerUsed(final EnumWorldBlockLayer layer) {
        if (layer == EnumWorldBlockLayer.TRANSLUCENT) {
            super.setLayerUsed(layer);
        }
    }

    @Override
    public boolean isLayerStarted(final EnumWorldBlockLayer layer) {
        return layer == EnumWorldBlockLayer.TRANSLUCENT && super.isLayerStarted(layer);
    }

    @Override
    public boolean isLayerEmpty(final EnumWorldBlockLayer layer) {
        return layer == EnumWorldBlockLayer.TRANSLUCENT && super.isLayerEmpty(layer);
    }
}
