package com.github.lunatrius.schematica.client.printer;

import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/** Finds the fewest temporary blocks needed to reach blocks that have nothing to be placed against. */
final class BridgePlanner {
    static final int BLOCK_COST = 2;
    static final int REDSTONE_COST = 3;

    /** Leaves room for the tie-breakers, which never add up to a whole unit. */
    private static final int COST_SCALE = 1 << 14;

    private static final EnumFacing[] SIDES = EnumFacing.values();
    private static final int NONE = -1;

    private final Grid grid;
    private final BlockPos min;
    private final int width;
    private final int height;
    private final int length;

    private final Cell[] cells;
    private final long[] costs;
    private final long[] blockCosts;
    private final int[] previous;
    private final int[] origins;
    private final Set<BlockPos> needed = new HashSet<>();

    private BridgePlanner(final Grid grid, final BlockPos min, final BlockPos max) {
        this.grid = grid;
        this.min = min;
        this.width = max.getX() - min.getX() + 1;
        this.height = max.getY() - min.getY() + 1;
        this.length = max.getZ() - min.getZ() + 1;

        final int size = this.width * this.height * this.length;
        this.cells = new Cell[size];
        this.costs = new long[size];
        this.blockCosts = new long[size];
        this.previous = new int[size];
        this.origins = new int[size];
    }

    static Plan plan(final Grid grid, final BlockPos min, final BlockPos max) {
        final BridgePlanner planner = new BridgePlanner(grid, min, max);
        planner.readCells();
        planner.search();
        return planner.createPlan();
    }

    private void readCells() {
        for (int i = 0; i < this.cells.length; i++) {
            this.cells[i] = this.grid.getCell(getPos(i));
        }

        // These would have been placed already if it was possible, but might only need the player to turn around
        for (int i = 0; i < this.cells.length; i++) {
            if (this.cells[i] != Cell.TARGET && this.cells[i] != Cell.WAITING) {
                continue;
            }

            boolean hasSolid = false;
            int scaffold = NONE;
            for (final EnumFacing side : SIDES) {
                final int neighbor = getNeighbor(i, side);
                if (neighbor == NONE || this.cells[i] == Cell.TARGET && !this.grid.isPlaceableAgainst(getPos(i), side)) {
                    continue;
                }

                hasSolid |= this.cells[neighbor] == Cell.SOLID;
                if (this.cells[neighbor] == Cell.SCAFFOLD) {
                    scaffold = neighbor;
                }
            }

            if (hasSolid || scaffold != NONE) {
                this.cells[i] = Cell.WAITING;
                if (!hasSolid) {
                    this.needed.add(getPos(scaffold));
                }
            }
        }
    }

    private void search() {
        final PriorityQueue<Node> queue = new PriorityQueue<>();
        Arrays.fill(this.costs, Long.MAX_VALUE);
        Arrays.fill(this.previous, NONE);

        for (int i = 0; i < this.cells.length; i++) {
            if (this.cells[i] == Cell.SOLID || this.cells[i] == Cell.SCAFFOLD) {
                this.costs[i] = this.cells[i] == Cell.SCAFFOLD ? 1 : 0;
                this.origins[i] = i;
                queue.add(new Node(i, this.costs[i]));
            }
        }

        while (!queue.isEmpty()) {
            final Node node = queue.poll();
            if (node.cost != this.costs[node.index]) {
                continue;
            }

            for (final EnumFacing side : SIDES) {
                final int next = getNeighbor(node.index, side);
                if (next == NONE) {
                    continue;
                }

                final long cost;
                if (this.cells[next] == Cell.AIR) {
                    cost = node.cost + getBlockCost(next);
                } else if (this.cells[next] == Cell.TARGET && this.grid.isPlaceableAgainst(getPos(next), side.getOpposite())) {
                    cost = node.cost;
                } else {
                    continue;
                }

                if (cost < this.costs[next]) {
                    this.costs[next] = cost;
                    this.previous[next] = node.index;
                    this.origins[next] = this.origins[node.index];
                    queue.add(new Node(next, cost));
                }
            }
        }
    }

    /** Prefers positions that other targets can be placed against as well, if the number of blocks is the same. */
    private long getBlockCost(final int index) {
        if (this.blockCosts[index] != 0) {
            return this.blockCosts[index];
        }

        int targets = 0;
        for (final EnumFacing side : SIDES) {
            final int neighbor = getNeighbor(index, side);
            if (neighbor != NONE && this.cells[neighbor] == Cell.TARGET && this.grid.isPlaceableAgainst(getPos(neighbor), side.getOpposite())) {
                targets++;
            }
        }

        final int cost = this.grid.isNearRedstone(getPos(index)) ? REDSTONE_COST : BLOCK_COST;
        this.blockCosts[index] = (long) cost * COST_SCALE - targets * 2;
        return this.blockCosts[index];
    }

    private Plan createPlan() {
        int target = NONE;
        for (int i = 0; i < this.cells.length; i++) {
            if (this.cells[i] != Cell.TARGET || this.costs[i] == Long.MAX_VALUE) {
                continue;
            }

            if (this.cells[this.origins[i]] == Cell.SCAFFOLD) {
                this.needed.add(getPos(this.origins[i]));
            }

            if (target == NONE || this.costs[i] < this.costs[target]) {
                target = i;
            }
        }

        addConnectedScaffolding();
        if (target == NONE) {
            return new Plan(null, Collections.<BlockPos>emptyList(), this.needed);
        }

        // Targets on the way are placed on their own as soon as the bridge gets there
        final LinkedList<BlockPos> route = new LinkedList<>();
        for (int i = this.previous[target]; i != NONE; i = this.previous[i]) {
            if (this.cells[i] == Cell.TARGET) {
                target = i;
                route.clear();
            } else if (this.cells[i] == Cell.AIR) {
                route.addFirst(getPos(i));
            }
        }
        return new Plan(getPos(target), route, this.needed);
    }

    private void addConnectedScaffolding() {
        final Deque<BlockPos> queue = new ArrayDeque<>(this.needed);
        while (!queue.isEmpty()) {
            final int index = getIndex(queue.poll());
            for (final EnumFacing side : SIDES) {
                final int neighbor = getNeighbor(index, side);
                if (neighbor != NONE && this.cells[neighbor] == Cell.SCAFFOLD && this.needed.add(getPos(neighbor))) {
                    queue.add(getPos(neighbor));
                }
            }
        }
    }

    private int getNeighbor(final int index, final EnumFacing side) {
        final int x = index % this.width + side.getFrontOffsetX();
        final int z = index / this.width % this.length + side.getFrontOffsetZ();
        final int y = index / (this.width * this.length) + side.getFrontOffsetY();
        return x < 0 || y < 0 || z < 0 || x >= this.width || y >= this.height || z >= this.length ? NONE : (y * this.length + z) * this.width + x;
    }

    private int getIndex(final BlockPos pos) {
        return ((pos.getY() - this.min.getY()) * this.length + pos.getZ() - this.min.getZ()) * this.width + pos.getX() - this.min.getX();
    }

    private BlockPos getPos(final int index) {
        return this.min.add(index % this.width, index / (this.width * this.length), index / this.width % this.length);
    }

    enum Cell {
        /** Nothing can be placed there. */
        BLOCKED,
        SOLID,
        /** A temporary block that was placed earlier. */
        SCAFFOLD,
        /** Free for a temporary block. */
        AIR,
        /** A missing block that can be placed if there is something to place it against. */
        TARGET,
        /** A missing block that can't be placed at the moment. */
        WAITING
    }

    interface Grid {
        Cell getCell(BlockPos pos);

        /** Whether a target can be placed by clicking the neighbor on that side. */
        boolean isPlaceableAgainst(BlockPos target, EnumFacing side);

        boolean isNearRedstone(BlockPos pos);
    }

    static final class Plan {
        /** The block that the route leads to, null if there is nothing to bridge to. */
        final BlockPos target;
        /** The temporary blocks to place, in order. */
        final List<BlockPos> route;
        /** The existing temporary blocks that are still of use. */
        final Set<BlockPos> needed;

        private Plan(final BlockPos target, final List<BlockPos> route, final Set<BlockPos> needed) {
            this.target = target;
            this.route = route;
            this.needed = needed;
        }
    }

    private static final class Node implements Comparable<Node> {
        private final int index;
        private final long cost;

        private Node(final int index, final long cost) {
            this.index = index;
            this.cost = cost;
        }

        @Override
        public int compareTo(final Node other) {
            return Long.compare(this.cost, other.cost);
        }
    }
}
