package com.github.lunatrius.schematica.client.renderer.chunk.overlay;

import com.github.lunatrius.core.client.renderer.GeometryTessellator;
import com.github.lunatrius.core.util.math.MBlockPos;
import com.github.lunatrius.schematica.block.state.BlockStateHelper;
import com.github.lunatrius.schematica.client.renderer.chunk.CompiledOverlay;
import com.github.lunatrius.schematica.client.renderer.chunk.QuadGroups;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.config.Configuration;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.client.renderer.chunk.VisGraph;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumWorldBlockLayer;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;

import java.util.EnumSet;
import java.util.Set;

public abstract class RenderOverlay extends RenderChunk {
    public enum BlockType {
        /** Purple - a block that is present in the world but not the schematic */
        EXTRA_BLOCK(0xBF00BF),
        /** Red - a mismatch between the block in the world and the schematic */
        WRONG_BLOCK(0xFF0000),
        /** Orange - a mismatch between the metadata for the block in the world and the schematic */
        WRONG_META(0xBF5F00),
        /** Blue - a block that is present in the schematic but not in the world */
        MISSING_BLOCK(0x00BFFF);

        public final int color;

        BlockType(int color) {
            this.color = color;
        }
    }

    public RenderOverlay(final World world, final RenderGlobal renderGlobal, final BlockPos pos, final int index) {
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
        final CompiledOverlay compiledOverlay = new CompiledOverlay();
        final BlockPos from = getPosition();
        final BlockPos to = from.add(15, 15, 15);
        final BlockPos fromEx = from.add(-1, -1, -1);
        final BlockPos toEx = to.add(1, 1, 1);
        generator.getLock().lock();
        ChunkCache chunkCache;
        final SchematicWorld schematic = (SchematicWorld) this.world;

        try {
            if (generator.getStatus() != ChunkCompileTaskGenerator.Status.COMPILING) {
                return;
            }

            if (from.getX() < 0 || from.getZ() < 0 || from.getX() >= schematic.getWidth() || from.getZ() >= schematic.getLength()) {
                generator.setCompiledChunk(CompiledChunk.DUMMY);
                return;
            }

            chunkCache = new ChunkCache(this.world, fromEx, toEx, 1);
            generator.setCompiledChunk(compiledOverlay);
        } finally {
            generator.getLock().unlock();
        }

        final VisGraph visgraph = new VisGraph();

        if (!chunkCache.extendedLevelsInChunkCache()) {
            ++renderChunksUpdated;

            final World mcWorld = Minecraft.getMinecraft().theWorld;

            final EnumWorldBlockLayer layer = EnumWorldBlockLayer.TRANSLUCENT;
            final WorldRenderer buffer = generator.getRegionRenderCacheBuilder().getWorldRendererByLayer(layer);

            // Elements in this array may be null, indicating that nothing should be rendered (or out of bounds)
            // 18 elements to provide padding on both sides (this padding is not rendered).
            final BlockType[][][] types = new BlockType[18][18][18];
            // Blocks that hide the faces touching them, no matter if they are in the world or the schematic
            final boolean[][][] occluders = new boolean[18][18][18];

            // Build the type array (including the padding)
            BlockPos.MutableBlockPos mcPos = new BlockPos.MutableBlockPos();
            for (final BlockPos.MutableBlockPos pos : BlockPos.getAllInBoxMutable(fromEx, toEx)) {
                // Indices in types
                int secX = pos.getX() - fromEx.getX();
                int secY = pos.getY() - fromEx.getY();
                int secZ = pos.getZ() - fromEx.getZ();

                mcPos.set(pos.getX() + schematic.position.getX(), pos.getY() + schematic.position.getY(), pos.getZ() + schematic.position.getZ());
                final IBlockState mcBlockState = mcWorld.getBlockState(mcPos);
                final Block mcBlock = mcBlockState.getBlock();
                occluders[secX][secY][secZ] = mcBlock.isOpaqueCube();

                if (!schematic.isInside(pos) || !schematic.layerMode.shouldUseLayer(schematic, pos.getY())) {
                    continue;
                }

                final IBlockState schBlockState = schematic.getBlockState(pos);
                final Block schBlock = schBlockState.getBlock();

                if (schBlock.isOpaqueCube()) {
                    visgraph.func_178606_a(pos);
                }

                final boolean isSchAirBlock = schematic.isAirBlock(pos);
                final boolean isMcAirBlock = mcWorld.isAirBlock(mcPos) || Configuration.general.isExtraAirBlock(mcBlock);

                // The schematic only shows blocks where the world has none
                occluders[secX][secY][secZ] |= isMcAirBlock && schBlock.isOpaqueCube();

                if (Configuration.rendering.highlightAir.getValue() && !isMcAirBlock && isSchAirBlock) {
                    types[secX][secY][secZ] = BlockType.EXTRA_BLOCK;
                } else if (Configuration.rendering.highlight.getValue()) {
                    if (!isMcAirBlock) {
                        if (schBlock != mcBlock) {
                            types[secX][secY][secZ] = BlockType.WRONG_BLOCK;
                        } else if (!BlockStateHelper.areBlockStatesEqual(schBlockState, mcBlockState)) {
                            types[secX][secY][secZ] = BlockType.WRONG_META;
                        }
                    } else if (!isSchAirBlock) {
                        types[secX][secY][secZ] = BlockType.MISSING_BLOCK;
                    }
                }
            }

            compiledOverlay.setTracers(types);

            // Draw the type array (but not the padding)
            final double delta = Configuration.rendering.blockDelta.getValue();
            final Set<BlockType> drawnTypes = EnumSet.noneOf(BlockType.class);
            OverlayMesher.mesh(types, occluders, (type, side, x0, y0, z0, x1, y1, z1) -> {
                if (!compiledOverlay.isLayerStarted(layer)) {
                    compiledOverlay.setLayerStarted(layer);
                    preRenderBlocks(buffer, from);
                }

                GeometryTessellator.drawQuads(buffer,
                        from.getX() + x0 - delta, from.getY() + y0 - delta, from.getZ() + z0 - delta,
                        from.getX() + x1 + 1 + delta, from.getY() + y1 + 1 + delta, from.getZ() + z1 + 1 + delta,
                        side, 0x3F000000 | type.color);
                compiledOverlay.setLayerUsed(layer);
                drawnTypes.add(type);
            });

            if (drawnTypes.size() == 1) {
                // Blending the same color gives the same result in any order, so there is no need to sort by distance
                buffer.finishDrawing();
                compiledOverlay.setGroups(QuadGroups.group(buffer.getByteBuffer(), buffer.getVertexFormat().getNextOffset(), null));
            } else if (compiledOverlay.isLayerStarted(layer)) {
                postRenderBlocks(layer, x - schematic.position.x, y - schematic.position.y,
                        z - schematic.position.z, buffer, compiledOverlay);
            }
        }

        compiledOverlay.setVisibility(visgraph.computeVisibility());
    }

    @Override
    public void preRenderBlocks(final WorldRenderer buffer, final BlockPos pos) {
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        // Relative to the schematic instead of the section, so that all sections can be drawn with the same matrix
        buffer.setTranslation(0.0, 0.0, 0.0);
    }

    @Override
    public void multModelviewMatrix() {
        // Would scale around the origin of the section, which the vertices are not relative to
    }
}
