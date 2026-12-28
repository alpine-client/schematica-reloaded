package com.github.lunatrius.schematica.client.printer;

import com.github.lunatrius.schematica.block.state.BlockStateHelper;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockPumpkin;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Keeps track of the temporary blocks placed by the printer. */
final class Scaffolding {
    private static final EnumFacing[] SIDES = EnumFacing.values();

    private final Map<BlockPos, IBlockState> blocks = new HashMap<>();
    private World world = null;

    void setWorld(final World world) {
        if (this.world != world) {
            this.world = world;
            this.blocks.clear();
        }
    }

    void clear() {
        this.blocks.clear();
    }

    void add(final BlockPos pos, final IBlockState blockState) {
        this.blocks.put(pos, blockState);
    }

    void remove(final BlockPos pos) {
        this.blocks.remove(pos);
    }

    boolean isEmpty() {
        return this.blocks.isEmpty();
    }

    /** Whether the temporary block is still there, and wasn't replaced by another one. */
    boolean contains(final BlockPos pos) {
        final IBlockState blockState = this.blocks.get(pos);
        return blockState != null && BlockStateHelper.isSamePlacement(blockState, this.world.getBlockState(pos));
    }

    List<BlockPos> getPositions(final double x, final double y, final double z, final double reachSq) {
        final List<BlockPos> positions = new ArrayList<>();
        for (final BlockPos pos : this.blocks.keySet()) {
            if (pos.distanceSqToCenter(x, y, z) <= reachSq) {
                positions.add(pos);
            }
        }
        return positions;
    }

    /** Whether other blocks would fall or drop without it. */
    boolean isSupporting(final BlockPos pos) {
        for (final EnumFacing side : SIDES) {
            final IBlockState neighbor = this.world.getBlockState(pos.offset(side));
            final Block block = neighbor.getBlock();

            // They only need a floor while being placed
            if (block instanceof BlockPumpkin || block instanceof BlockFenceGate) {
                continue;
            }

            if (PlacementValidator.getSupportSide(neighbor) == side.getOpposite()) {
                return true;
            }
        }
        return false;
    }
}
