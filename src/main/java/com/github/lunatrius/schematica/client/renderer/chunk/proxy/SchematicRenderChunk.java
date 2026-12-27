package com.github.lunatrius.schematica.client.renderer.chunk.proxy;

import net.minecraft.client.renderer.RegionRenderCache;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;

/**
 * A render chunk that hides schematic blocks where the world already has a block.
 * <p>
 * Forge adds this method to {@link net.minecraft.client.renderer.chunk.RenderChunk}, other loaders need a mixin to call it.
 */
public interface SchematicRenderChunk {
    RegionRenderCache createRegionRenderCache(World world, BlockPos from, BlockPos to, int subtract);
}
