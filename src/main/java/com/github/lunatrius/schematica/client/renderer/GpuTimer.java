package com.github.lunatrius.schematica.client.renderer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

import java.util.Locale;

final class GpuTimer {

    /** Results arrive a few frames late, so several measurements have to be on their way at once. */
    private static final int QUERIES = 4;
    private static final double SMOOTHING = 0.02;

    private final int[][] queries = new int[Pass.values().length][];
    private final boolean[][] pending = new boolean[Pass.values().length][QUERIES];
    private final int[] next = new int[Pass.values().length];
    private final double[] millis = new double[Pass.values().length];
    private Boolean supported = null;
    private boolean measuring = false;

    /** Starts measuring if enabled. Passes can't be nested. */
    void begin(final Pass pass, final boolean enabled) {
        if (!enabled || !isSupported()) {
            return;
        }

        final int index = pass.ordinal();
        if (this.queries[index] == null) {
            this.queries[index] = new int[QUERIES];
            for (int i = 0; i < QUERIES; i++) {
                this.queries[index][i] = GL15.glGenQueries();
            }
        }

        final int slot = this.next[index];
        final int query = this.queries[index][slot];
        if (this.pending[index][slot]) {
            if (GL15.glGetQueryObjecti(query, GL15.GL_QUERY_RESULT_AVAILABLE) == 0) {
                return;
            }

            final double result = (GL15.glGetQueryObjecti(query, GL15.GL_QUERY_RESULT) & 0xFFFFFFFFL) / 1.0e6;
            this.millis[index] += (result - this.millis[index]) * (this.millis[index] == 0.0 ? 1.0 : SMOOTHING);
        }

        GL15.glBeginQuery(GL33.GL_TIME_ELAPSED, query);
        this.pending[index][slot] = true;
        this.next[index] = (slot + 1) % QUERIES;
        this.measuring = true;
    }

    void end() {
        if (this.measuring) {
            GL15.glEndQuery(GL33.GL_TIME_ELAPSED);
            this.measuring = false;
        }
    }

    String getDebugInfo() {
        if (!isSupported()) {
            return "GPU: unsupported";
        }

        double total = 0.0;
        final StringBuilder passes = new StringBuilder();
        for (final Pass pass : Pass.values()) {
            total += this.millis[pass.ordinal()];
            passes.append(String.format(Locale.ROOT, ", %s %.3f", pass.name().toLowerCase(Locale.ROOT), this.millis[pass.ordinal()]));
        }

        return String.format(Locale.ROOT, "GPU: %.3f ms%s", total, passes);
    }

    private boolean isSupported() {
        if (this.supported == null) {
            final String version = GL11.glGetString(GL11.GL_VERSION);
            // Starts with "<major>.<minor>", timer queries were added in 3.3
            this.supported = version != null && version.matches("(3\\.[3-9]|[4-9]\\.).*");
        }

        return this.supported;
    }

    enum Pass {
        SOLID, CUTOUT, TRANSLUCENT, OVERLAY
    }
}
