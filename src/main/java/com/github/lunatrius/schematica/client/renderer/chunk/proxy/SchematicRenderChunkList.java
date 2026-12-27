package com.github.lunatrius.schematica.client.renderer.chunk.proxy;

import com.github.lunatrius.core.util.math.MBlockPos;
import com.github.lunatrius.schematica.client.renderer.SchematicRenderCache;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import net.minecraft.client.renderer.RegionRenderCache;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.ListedRenderChunk;
import net.minecraft.client.renderer.chunk.SetVisibility;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
public class SchematicRenderChunkList extends ListedRenderChunk implements SchematicRenderChunk {
    public SchematicRenderChunkList(
            final World world,
            final RenderGlobal renderGlobal,
            final BlockPos pos,
            final int index
    ) {
        super(world, renderGlobal, pos, index);
    }

    @Override
    public void setPosition(final BlockPos pos) {
        super.setPosition(pos);

        // Nothing else marks sections that moved along with the player
        setNeedsUpdate(true);
    }

    @Override
    public void resortTransparency(
            final float x,
            final float y,
            final float z,
            final ChunkCompileTaskGenerator generator
    ) {
        final SchematicWorld schematic = (SchematicWorld) this.world;
        if (schematic != null) {
            final MBlockPos offset = schematic.position;
            super.resortTransparency(x - offset.x, y - offset.y, z - offset.z, generator);
        }
    }

    @Override
    public void rebuildChunk(final float x, final float y, final float z, final ChunkCompileTaskGenerator generator) {
        generator.getLock().lock();

        try {
            if (generator.getStatus() == ChunkCompileTaskGenerator.Status.COMPILING) {
                final BlockPos from = getPosition();
                final SchematicWorld schematic = (SchematicWorld) this.world;

                if (from.getX() < 0 || from.getZ() < 0 || from.getX() >= schematic.getWidth() || from.getZ() >= schematic.getLength()) {
                    final SetVisibility visibility = new SetVisibility();
                    visibility.setAllVisible(true);

                    final CompiledChunk dummy = new CompiledChunk();
                    dummy.setVisibility(visibility);

                    generator.setCompiledChunk(dummy);
                    return;
                }
            }
        } finally {
            generator.getLock().unlock();
        }

        // The world is removed when this is deleted, which also cancels the task
        final SchematicWorld schematic = (SchematicWorld) this.world;
        if (schematic != null) {
            // Translucent blocks are sorted by the distance to the player, who is not relative to the schematic yet
            final MBlockPos offset = schematic.position;
            super.rebuildChunk(x - offset.x, y - offset.y, z - offset.z, generator);
        }
    }

    @Override
    public void preRenderBlocks(final WorldRenderer buffer, final BlockPos pos) {
        super.preRenderBlocks(buffer, pos);

        // Relative to the schematic instead of the section, so that all sections can be drawn with the same matrix
        buffer.setTranslation(0.0, 0.0, 0.0);
    }

    @Override
    public void multModelviewMatrix() {
        // Would scale around the origin of the section, which the vertices are not relative to
    }

    @Override
    public RegionRenderCache createRegionRenderCache(
            final World world,
            final BlockPos from,
            final BlockPos to,
            final int subtract
    ) {
        return new SchematicRenderCache(world, from, to, subtract);
    }
}
