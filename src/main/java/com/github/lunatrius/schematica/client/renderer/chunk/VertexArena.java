package com.github.lunatrius.schematica.client.renderer.chunk;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.WorldRenderer;
import org.lwjgl.opengl.GL15;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Vertex buffers shared by many sections, so that sections in the same buffer can be drawn with one call.
 * <p>
 * Space is added in pages instead of growing a single buffer, which would have to copy everything stored so far.
 * May only be used from the render thread.
 */
public final class VertexArena {
    /** The size of a page in vertices. Larger sections get a page of their own. */
    private static final int PAGE_CAPACITY = 1 << 18;
    /** Leaves some slack in each region, so that small changes to a section do not have to move it. */
    private static final int GRANULARITY = 32;

    private final int stride;
    private final List<Page> pages = new ArrayList<>();

    /** @param stride the size of a vertex in bytes */
    public VertexArena(final int stride) {
        this.stride = stride;
    }

    public int getStride() {
        return this.stride;
    }

    /** The vertices of a section, which may be replaced at any time. */
    public static final class Slot {
        private final VertexArena arena;
        private Region region = null;
        private boolean deleted = false;

        public Slot(final VertexArena arena) {
            this.arena = arena;
        }

        /** Returns where the vertices are stored, or null if there were none so far. */
        public Region getRegion() {
            return this.region;
        }

        /** @param groups how the vertices are grouped, or null if they aren't */
        public void upload(final WorldRenderer buffer, final QuadGroups groups) {
            upload(buffer.getByteBuffer(), groups);
        }

        void upload(final ByteBuffer vertices, final QuadGroups groups) {
            // Uploads that were already queued still run after the section is deleted
            if (!this.deleted) {
                this.region = this.arena.upload(this.region, vertices);
                this.region.groups = groups;
            }
        }

        public void delete() {
            this.deleted = true;

            if (this.region != null) {
                this.arena.free(this.region);
                this.region = null;
            }
        }
    }

    public static final class Region {
        private final Page page;
        private final int first;
        private final int capacity;
        private int count;
        private QuadGroups groups = null;

        private Region(final Page page, final int first, final int capacity) {
            this.page = page;
            this.first = first;
            this.capacity = capacity;
        }

        public int getBufferId() {
            return this.page.bufferId;
        }

        public int getFirst() {
            return this.first;
        }

        public int getCount() {
            return this.count;
        }

        /** Returns how the vertices are grouped, or null if they aren't. */
        public QuadGroups getGroups() {
            return this.groups;
        }
    }

    private Region upload(final Region previous, final ByteBuffer vertices) {
        final int count = vertices.remaining() / this.stride;

        Region region = previous;
        if (region == null || region.capacity < count) {
            if (region != null) {
                free(region);
            }

            region = allocate(count);
        }

        region.count = count;

        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, region.getBufferId());
        GL15.glBufferSubData(OpenGlHelper.GL_ARRAY_BUFFER, (long) region.first * this.stride, vertices);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);

        return region;
    }

    private Region allocate(final int count) {
        final int size = Math.max(1, (count + GRANULARITY - 1) / GRANULARITY) * GRANULARITY;

        for (final Page page : this.pages) {
            final Region region = page.allocate(size);
            if (region != null) {
                return region;
            }
        }

        final Page page = new Page(Math.max(PAGE_CAPACITY, size), this.stride);
        this.pages.add(page);
        return page.allocate(size);
    }

    private void free(final Region region) {
        final Page page = region.page;
        page.free(region);

        if (page.used == 0) {
            OpenGlHelper.glDeleteBuffers(page.bufferId);
            this.pages.remove(page);
        }
    }

    private static final class Page {
        /** Free regions, from their first vertex to their size in vertices. Neighboring regions are always merged. */
        private final TreeMap<Integer, Integer> free = new TreeMap<>();
        private final int bufferId;
        private int used = 0;

        private Page(final int capacity, final int stride) {
            this.bufferId = OpenGlHelper.glGenBuffers();
            this.free.put(0, capacity);

            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, this.bufferId);
            GL15.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, (long) capacity * stride, GL15.GL_DYNAMIC_DRAW);
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        }

        private Region allocate(final int size) {
            for (final Map.Entry<Integer, Integer> entry : this.free.entrySet()) {
                final int first = entry.getKey();
                final int available = entry.getValue();

                if (available >= size) {
                    this.free.remove(first);
                    if (available > size) {
                        this.free.put(first + size, available - size);
                    }

                    this.used += size;
                    return new Region(this, first, size);
                }
            }

            return null;
        }

        private void free(final Region region) {
            this.used -= region.capacity;

            int first = region.first;
            int size = region.capacity;

            final Integer after = this.free.remove(first + size);
            if (after != null) {
                size += after;
            }

            final Map.Entry<Integer, Integer> before = this.free.lowerEntry(first);
            if (before != null && before.getKey() + before.getValue() == first) {
                first = before.getKey();
                size += before.getValue();
            }

            this.free.put(first, size);
        }
    }
}
