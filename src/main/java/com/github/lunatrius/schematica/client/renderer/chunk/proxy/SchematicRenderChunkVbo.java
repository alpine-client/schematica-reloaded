package com.github.lunatrius.schematica.client.renderer.chunk.proxy;

import com.github.lunatrius.core.util.math.MBlockPos;
import com.github.lunatrius.schematica.client.renderer.SchematicRenderCache;
import com.github.lunatrius.schematica.client.renderer.chunk.ArenaRenderChunk;
import com.github.lunatrius.schematica.client.renderer.chunk.QuadGroups;
import com.github.lunatrius.schematica.client.renderer.chunk.VertexArena;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RegionRenderCache;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.client.renderer.chunk.SetVisibility;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumWorldBlockLayer;
import net.minecraft.world.World;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
public class SchematicRenderChunkVbo extends RenderChunk implements SchematicRenderChunk, ArenaRenderChunk {
    private static final EnumWorldBlockLayer[] LAYERS = EnumWorldBlockLayer.values();

    private final VertexArena.Slot[] slots = new VertexArena.Slot[LAYERS.length];
    private volatile Groups groups = null;

    public SchematicRenderChunkVbo(
            final World world,
            final RenderGlobal renderGlobal,
            final BlockPos pos,
            final int index,
            final VertexArena arena
    ) {
        super(world, renderGlobal, pos, index);

        for (int i = 0; i < this.slots.length; i++) {
            this.slots[i] = new VertexArena.Slot(arena);
        }
    }

    @Override
    public VertexArena.Slot getSlot(final EnumWorldBlockLayer layer) {
        return this.slots[layer.ordinal()];
    }

    @Override
    public QuadGroups getGroups(final EnumWorldBlockLayer layer, final CompiledChunk compiledChunk) {
        final Groups groups = this.groups;
        return groups != null && groups.compiledChunk == compiledChunk ? groups.layers[layer.ordinal()] : null;
    }

    @Override
    public void deleteGlResources() {
        super.deleteGlResources();

        for (final VertexArena.Slot slot : this.slots) {
            slot.delete();
        }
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
            groupQuads(schematic, generator);
        }
    }

    private void groupQuads(final SchematicWorld schematic, final ChunkCompileTaskGenerator generator) {
        final CompiledChunk compiledChunk = generator.getCompiledChunk();
        final World world = Minecraft.getMinecraft().theWorld;
        if (compiledChunk == null || world == null) {
            return;
        }

        // The world can't be seen through opaque blocks, so faces of the schematic that touch them are hidden.
        // Those between two blocks of the schematic were already left out
        final MBlockPos offset = schematic.position;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        final QuadGroups.Occluder occluder = (x, y, z) ->
                world.getBlockState(pos.set(x + offset.x, y + offset.y, z + offset.z)).getBlock().isOpaqueCube();

        final Groups groups = new Groups(compiledChunk);
        for (final EnumWorldBlockLayer layer : LAYERS) {
            // Translucent quads have to stay sorted by distance
            if (layer != EnumWorldBlockLayer.TRANSLUCENT && compiledChunk.isLayerStarted(layer)) {
                final WorldRenderer buffer = generator.getRegionRenderCacheBuilder().getWorldRendererByLayer(layer);
                groups.layers[layer.ordinal()] = QuadGroups.group(buffer.getByteBuffer(), buffer.getVertexFormat().getNextOffset(), occluder);
            }
        }
        this.groups = groups;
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

    /** Belongs to the compiled chunk, as a section can be compiled again before its vertices are uploaded. */
    private static final class Groups {
        private final CompiledChunk compiledChunk;
        private final QuadGroups[] layers = new QuadGroups[LAYERS.length];

        private Groups(final CompiledChunk compiledChunk) {
            this.compiledChunk = compiledChunk;
        }
    }
}
