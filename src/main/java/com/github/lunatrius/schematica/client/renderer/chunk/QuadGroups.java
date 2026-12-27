package com.github.lunatrius.schematica.client.renderer.chunk;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

/**
 * The quads of a section, grouped by the direction they face.
 * <p>
 * Quads facing away from the camera are never visible, so whole groups can be left out without looking at each quad.
 */
public final class QuadGroups {
    /** Quads that are not aligned to an axis, which could be visible from anywhere. */
    private static final int OTHER = 6;
    private static final int GROUPS = 7;
    private static final int VERTICES = 4;
    private static final int HIDDEN = -1;
    /** The most ranges {@link #addVisible} can add, reached when every second group is visible. */
    public static final int MAX_RANGES = (GROUPS + 1) / 2;

    /** The position of the camera is only known roughly, as it's measured slightly in front of it. */
    private static final double CAMERA_MARGIN = 0.25;
    private static final float EPSILON = 1.0e-4f;

    public interface Occluder {
        boolean isOccluding(int x, int y, int z);
    }

    public interface RangeConsumer {
        void accept(int first, int count);
    }

    /** The first vertex of each group, followed by the total amount of vertices. */
    private final int[] offsets = new int[GROUPS + 1];
    /** The coordinate from which on each group is visible, on the axis it faces. */
    private final float[] planes = new float[OTHER];

    private QuadGroups() {
        for (int group = 0; group < OTHER; group++) {
            this.planes[group] = isPositive(group) ? Float.POSITIVE_INFINITY : Float.NEGATIVE_INFINITY;
        }
    }

    /**
     * Reorders the quads in the buffer by the direction they face, and removes those touching an occluding block.
     *
     * @param vertices the vertices of the quads, each starting with its position as 3 floats. The limit is lowered if
     *                 quads are removed
     * @param stride   the size of a vertex in bytes
     * @param occluder tests blocks in the same coordinates as the vertices, or null to keep all quads
     */
    public static QuadGroups group(final ByteBuffer vertices, final int stride, final Occluder occluder) {
        final QuadGroups groups = new QuadGroups();
        final IntBuffer data = vertices.duplicate().order(ByteOrder.nativeOrder()).asIntBuffer();
        final int vertexSize = stride / 4;
        final int quadSize = vertexSize * VERTICES;
        final int quads = data.remaining() / quadSize;
        final int[] source = new int[quads * quadSize];
        data.get(source);

        final int[] quadGroups = new int[quads];
        final int[] counts = new int[GROUPS];
        final Quad quad = new Quad();

        for (int i = 0; i < quads; i++) {
            quad.read(source, i * quadSize, vertexSize);

            int group = quad.getGroup();
            if (group != OTHER) {
                if (occluder != null && quad.isOccluded(group, occluder)) {
                    group = HIDDEN;
                } else {
                    groups.include(group, quad.min[getAxis(group)]);
                }
            }

            quadGroups[i] = group;
            if (group != HIDDEN) {
                counts[group]++;
            }
        }

        final int[] next = new int[GROUPS];
        int kept = 0;
        for (int group = 0; group < GROUPS; group++) {
            next[group] = kept;
            groups.offsets[group] = kept * VERTICES;
            kept += counts[group];
        }
        groups.offsets[GROUPS] = kept * VERTICES;

        for (int i = 0; i < quads; i++) {
            if (quadGroups[i] != HIDDEN) {
                data.position(next[quadGroups[i]]++ * quadSize);
                data.put(source, i * quadSize, quadSize);
            }
        }

        vertices.limit(vertices.position() + kept * quadSize * 4);
        return groups;
    }

    /** Passes on the ranges of vertices that could be visible from the camera, merging neighboring ones. */
    public void addVisible(final double cameraX, final double cameraY, final double cameraZ, final RangeConsumer consumer) {
        int first = 0;
        int end = 0;

        for (int group = 0; group < GROUPS; group++) {
            final int start = this.offsets[group];
            final int stop = this.offsets[group + 1];
            if (start == stop || !isVisible(group, cameraX, cameraY, cameraZ)) {
                continue;
            }

            if (start != end) {
                if (first != end) {
                    consumer.accept(first, end - first);
                }
                first = start;
            }
            end = stop;
        }

        if (first != end) {
            consumer.accept(first, end - first);
        }
    }

    private boolean isVisible(final int group, final double cameraX, final double cameraY, final double cameraZ) {
        if (group == OTHER) {
            return true;
        }

        final int axis = getAxis(group);
        final double camera = axis == 0 ? cameraX : axis == 1 ? cameraY : cameraZ;
        return isPositive(group)
                ? camera + CAMERA_MARGIN > this.planes[group]
                : camera - CAMERA_MARGIN < this.planes[group];
    }

    private void include(final int group, final float plane) {
        this.planes[group] = isPositive(group)
                ? Math.min(this.planes[group], plane)
                : Math.max(this.planes[group], plane);
    }

    private static int getAxis(final int group) {
        return group >> 1;
    }

    private static boolean isPositive(final int group) {
        return (group & 1) != 0;
    }

    private static final class Quad {
        private final float[] positions = new float[VERTICES * 3];
        private final float[] min = new float[3];
        private final float[] max = new float[3];

        private void read(final int[] source, final int offset, final int vertexSize) {
            for (int axis = 0; axis < 3; axis++) {
                this.min[axis] = Float.POSITIVE_INFINITY;
                this.max[axis] = Float.NEGATIVE_INFINITY;

                for (int vertex = 0; vertex < VERTICES; vertex++) {
                    final float value = Float.intBitsToFloat(source[offset + vertex * vertexSize + axis]);
                    this.positions[vertex * 3 + axis] = value;
                    this.min[axis] = Math.min(this.min[axis], value);
                    this.max[axis] = Math.max(this.max[axis], value);
                }
            }
        }

        private int getGroup() {
            for (int axis = 0; axis < 3; axis++) {
                if (this.min[axis] == this.max[axis]) {
                    // The order of the vertices decides which side is the front, just like it does for OpenGL
                    final float normal = getNormal((axis + 1) % 3, (axis + 2) % 3);
                    if (normal != 0.0f) {
                        return axis * 2 + (normal > 0.0f ? 1 : 0);
                    }
                }
            }

            return OTHER;
        }

        /** Returns the normal on the axis following the given ones, as the cross product of the diagonals. */
        private float getNormal(final int u, final int v) {
            return getDiagonal(0, u) * getDiagonal(1, v) - getDiagonal(0, v) * getDiagonal(1, u);
        }

        private float getDiagonal(final int vertex, final int axis) {
            return this.positions[(vertex + 2) * 3 + axis] - this.positions[vertex * 3 + axis];
        }

        private boolean isOccluded(final int group, final Occluder occluder) {
            final int facing = getAxis(group);
            final int[] block = new int[3];

            for (int axis = 0; axis < 3; axis++) {
                if (axis == facing) {
                    final int plane = Math.round(this.min[axis]);
                    if (Math.abs(this.min[axis] - plane) > EPSILON) {
                        return false;
                    }
                    block[axis] = isPositive(group) ? plane : plane - 1;
                } else {
                    block[axis] = (int) Math.floor((this.min[axis] + this.max[axis]) * 0.5f);
                    if (this.min[axis] < block[axis] - EPSILON || this.max[axis] > block[axis] + 1 + EPSILON) {
                        return false;
                    }
                }
            }

            return occluder.isOccluding(block[0], block[1], block[2]);
        }
    }
}
