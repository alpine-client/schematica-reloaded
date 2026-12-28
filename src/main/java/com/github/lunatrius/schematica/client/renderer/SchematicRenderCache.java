package com.github.lunatrius.schematica.client.renderer;

import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.config.Configuration;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RegionRenderCache;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;

public class SchematicRenderCache extends RegionRenderCache {
    private static final int SIZE = 20;

    private final World realWorld = Minecraft.getMinecraft().theWorld;
    private final BlockPos offset;
    private final BlockPos origin;

    /** Blocks can be placed while a section is compiled on another thread, but it must not see them change. */
    private final IBlockState[] blockStates = new IBlockState[SIZE * SIZE * SIZE];

    public SchematicRenderCache(final World world, final BlockPos from, final BlockPos to, final int subtract) {
        super(world, from, to, subtract);
        this.offset = new BlockPos(((SchematicWorld) world).position);
        this.origin = from.add(-subtract, -subtract, -subtract);
    }

    @Override
    public IBlockState getBlockState(final BlockPos pos) {
        final int x = pos.getX() - this.origin.getX();
        final int y = pos.getY() - this.origin.getY();
        final int z = pos.getZ() - this.origin.getZ();
        if (x < 0 || y < 0 || z < 0 || x >= SIZE || y >= SIZE || z >= SIZE) {
            return Blocks.air.getDefaultState();
        }

        final int index = (x * SIZE + z) * SIZE + y;
        IBlockState blockState = this.blockStates[index];
        if (blockState == null) {
            blockState = isHidden(pos) ? Blocks.air.getDefaultState() : super.getBlockState(pos);
            this.blockStates[index] = blockState;
        }
        return blockState;
    }

    private boolean isHidden(final BlockPos pos) {
        if (this.realWorld == null) {
            return true;
        }

        final BlockPos realPos = pos.add(this.offset);
        return !this.realWorld.isAirBlock(realPos) && !Configuration.general.isExtraAirBlock(this.realWorld.getBlockState(realPos).getBlock());
    }
}
