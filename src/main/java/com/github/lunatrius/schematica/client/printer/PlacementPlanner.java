package com.github.lunatrius.schematica.client.printer;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PlacementPlanner {
    /** Blocks that stay within reach for longer than this are placed in the regular build order. */
    static final int NOT_URGENT = 5;

    private static final double MIN_SPEED_SQ = 1.0E-4;
    private static final int MAX_SUPPORT_DEPTH = 4;

    private PlacementPlanner() {}

    /**
     * @param dX the position of the block relative to the player
     * @param motionX the distance the player travels per tick
     * @return the full ticks until the block leaves the player's reach, at most {@link #NOT_URGENT}
     */
    static int getUrgency(
            final double dX,
            final double dY,
            final double dZ,
            final double motionX,
            final double motionY,
            final double motionZ,
            final double reachSq
    ) {
        final double speedSq = motionX * motionX + motionY * motionY + motionZ * motionZ;
        if (speedSq < MIN_SPEED_SQ) {
            return NOT_URGENT;
        }

        final double dot = dX * motionX + dY * motionY + dZ * motionZ;
        final double remainingSq = Math.max(0, reachSq - (dX * dX + dY * dY + dZ * dZ));
        final double ticks = (dot + Math.sqrt(dot * dot + speedSq * remainingSq)) / speedSq;
        return (int) Math.min(NOT_URGENT, Math.max(0, ticks));
    }

    /** Sorts the candidates by urgency and build phase, keeping the order they were found in otherwise. */
    static <T extends Candidate> void sort(final List<T> candidates) {
        final Map<Long, Candidate> byPosition = new HashMap<Long, Candidate>();
        for (final Candidate candidate : candidates) {
            byPosition.put(key(candidate.x, candidate.y, candidate.z), candidate);
        }

        boolean changed = true;
        for (int i = 0; changed && i < MAX_SUPPORT_DEPTH; i++) {
            changed = false;

            for (final Candidate candidate : candidates) {
                if (!candidate.hasSupport) {
                    continue;
                }

                final Candidate support = byPosition.get(key(candidate.supportX, candidate.supportY, candidate.supportZ));
                if (support != null && support.urgency > candidate.urgency) {
                    support.urgency = candidate.urgency;
                    changed = true;
                }
            }
        }

        Collections.sort(candidates);
    }

    private static long key(final int x, final int y, final int z) {
        return (x & 0x1FFFFFL) << 42 | (y & 0x1FFFFFL) << 21 | z & 0x1FFFFFL;
    }

    static class Candidate implements Comparable<Candidate> {
        final int x;
        final int y;
        final int z;
        final int phase;
        int urgency;

        private boolean hasSupport;
        private int supportX;
        private int supportY;
        private int supportZ;

        Candidate(final int x, final int y, final int z, final int phase, final int urgency) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.phase = phase;
            this.urgency = urgency;
        }

        void setSupport(final int x, final int y, final int z) {
            this.hasSupport = true;
            this.supportX = x;
            this.supportY = y;
            this.supportZ = z;
        }

        @Override
        public int compareTo(final Candidate other) {
            return this.urgency != other.urgency
                    ? Integer.compare(this.urgency, other.urgency)
                    : Integer.compare(this.phase, other.phase);
        }
    }
}
