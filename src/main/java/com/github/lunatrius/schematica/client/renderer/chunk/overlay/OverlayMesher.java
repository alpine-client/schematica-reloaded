package com.github.lunatrius.schematica.client.renderer.chunk.overlay;

import com.github.lunatrius.core.client.renderer.GeometryMasks;

/**
 * Merges the visible faces of a 16x16x16 section into as few rectangles as possible.
 * <p>
 * The overlay is a flat color, so neighboring faces of the same type look the same drawn as a single quad.
 */
final class OverlayMesher {
    private static final int SIZE = 16;

    interface FaceConsumer<T> {
        /** Accepts a face of the cuboid spanning the given blocks, both ends inclusive and relative to the section. */
        void accept(T type, int side, int x0, int y0, int z0, int x1, int y1, int z1);
    }

    private OverlayMesher() {}

    /**
     * @param types the type of every block in the section, or null for nothing, with one block of padding on each side
     * @param occluders whether each block, including the padding, hides the faces touching it
     */
    static <T> void mesh(final T[][][] types, final boolean[][][] occluders, final FaceConsumer<T> consumer) {
        for (int axis = 0; axis < 3; axis++) {
            meshSide(types, occluders, axis, -1, consumer);
            meshSide(types, occluders, axis, 1, consumer);
        }
    }

    private static <T> void meshSide(
            final T[][][] types,
            final boolean[][][] occluders,
            final int axis,
            final int direction,
            final FaceConsumer<T> consumer
    ) {
        final int side = getSide(axis, direction);
        final Object[] mask = new Object[SIZE * SIZE];

        for (int depth = 0; depth < SIZE; depth++) {
            boolean empty = true;

            for (int v = 0; v < SIZE; v++) {
                for (int u = 0; u < SIZE; u++) {
                    final T type = get(types, axis, depth, u, v);
                    final boolean visible = type != null && get(types, axis, depth + direction, u, v) != type
                            && !isOccluder(occluders, axis, depth + direction, u, v);
                    mask[v * SIZE + u] = visible ? type : null;
                    empty &= !visible;
                }
            }

            if (!empty) {
                meshSlice(mask, axis, depth, side, consumer);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void meshSlice(
            final Object[] mask,
            final int axis,
            final int depth,
            final int side,
            final FaceConsumer<T> consumer
    ) {
        for (int v = 0; v < SIZE; v++) {
            for (int u = 0; u < SIZE; u++) {
                final Object type = mask[v * SIZE + u];
                if (type == null) {
                    continue;
                }

                int u1 = u + 1;
                while (u1 < SIZE && mask[v * SIZE + u1] == type) {
                    u1++;
                }

                int v1 = v + 1;
                while (v1 < SIZE && isRowOf(mask, type, v1, u, u1)) {
                    v1++;
                }

                for (int row = v; row < v1; row++) {
                    for (int column = u; column < u1; column++) {
                        mask[row * SIZE + column] = null;
                    }
                }

                emit(consumer, (T) type, side, axis, depth, u, v, u1 - 1, v1 - 1);
            }
        }
    }

    private static boolean isRowOf(final Object[] mask, final Object type, final int v, final int u0, final int u1) {
        for (int u = u0; u < u1; u++) {
            if (mask[v * SIZE + u] != type) {
                return false;
            }
        }

        return true;
    }

    private static <T> T get(final T[][][] types, final int axis, final int depth, final int u, final int v) {
        switch (axis) {
        case 0:
            return types[depth + 1][u + 1][v + 1];
        case 1:
            return types[u + 1][depth + 1][v + 1];
        default:
            return types[u + 1][v + 1][depth + 1];
        }
    }

    private static boolean isOccluder(final boolean[][][] occluders, final int axis, final int depth, final int u, final int v) {
        switch (axis) {
        case 0:
            return occluders[depth + 1][u + 1][v + 1];
        case 1:
            return occluders[u + 1][depth + 1][v + 1];
        default:
            return occluders[u + 1][v + 1][depth + 1];
        }
    }

    private static <T> void emit(
            final FaceConsumer<T> consumer,
            final T type,
            final int side,
            final int axis,
            final int depth,
            final int u0,
            final int v0,
            final int u1,
            final int v1
    ) {
        switch (axis) {
        case 0:
            consumer.accept(type, side, depth, u0, v0, depth, u1, v1);
            break;
        case 1:
            consumer.accept(type, side, u0, depth, v0, u1, depth, v1);
            break;
        default:
            consumer.accept(type, side, u0, v0, depth, u1, v1, depth);
            break;
        }
    }

    private static int getSide(final int axis, final int direction) {
        switch (axis) {
        case 0:
            return direction < 0 ? GeometryMasks.Quad.WEST : GeometryMasks.Quad.EAST;
        case 1:
            return direction < 0 ? GeometryMasks.Quad.DOWN : GeometryMasks.Quad.UP;
        default:
            return direction < 0 ? GeometryMasks.Quad.NORTH : GeometryMasks.Quad.SOUTH;
        }
    }
}
