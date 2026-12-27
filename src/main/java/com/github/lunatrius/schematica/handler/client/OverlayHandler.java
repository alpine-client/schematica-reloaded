package com.github.lunatrius.schematica.handler.client;

import com.github.lunatrius.schematica.block.state.BlockStateHelper;
import com.github.lunatrius.schematica.client.renderer.RenderSchematic;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.config.Configuration;
import com.github.lunatrius.schematica.proxy.ClientProxy;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.ResourceLocation;

import java.util.List;

public class OverlayHandler {
    private static final RegistryNamespaced<ResourceLocation, Block> BLOCK_REGISTRY = Block.blockRegistry;
    private final Minecraft minecraft = Minecraft.getMinecraft();

    private static final String SCHEMATICA_PREFIX = "[" + EnumChatFormatting.GOLD + "Schematica" + EnumChatFormatting.RESET + "] ";
    private static final String SCHEMATICA_SUFFIX = " [" + EnumChatFormatting.GOLD + "S" + EnumChatFormatting.RESET + "]";

    public void onDebugText(final List<String> left, final List<String> right) {
        if (this.minecraft.gameSettings.showDebugInfo && Configuration.debug.showDebugInfo.getValue()) {
            final SchematicWorld schematic = ClientProxy.schematic;
            if (schematic != null && schematic.isRendering) {
                left.add("");
                left.add(SCHEMATICA_PREFIX + schematic.getDebugDimensions());
                left.add(SCHEMATICA_PREFIX + RenderSchematic.INSTANCE.getDebugInfoTileEntities());
                left.add(SCHEMATICA_PREFIX + RenderSchematic.INSTANCE.getDebugInfoRenders());
                left.add(SCHEMATICA_PREFIX + RenderSchematic.INSTANCE.getDebugInfoGpu());

                final MovingObjectPosition rtr = ClientProxy.objectMouseOver;
                if (rtr != null && rtr.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                    final BlockPos pos = rtr.getBlockPos();
                    final IBlockState blockState = schematic.getBlockState(pos);

                    right.add("");
                    right.add(String.valueOf(BLOCK_REGISTRY.getNameForObject(blockState.getBlock())) + SCHEMATICA_SUFFIX);

                    for (final String formattedProperty : BlockStateHelper.getFormattedProperties(blockState)) {
                        right.add(formattedProperty + SCHEMATICA_SUFFIX);
                    }

                    final BlockPos offsetPos = pos.add(schematic.position);
                    String lookMessage = String.format("Looking at: %d %d %d (%d %d %d)", pos.getX(), pos.getY(), pos.getZ(), offsetPos.getX(), offsetPos.getY(), offsetPos.getZ());
                    if (this.minecraft.objectMouseOver != null && this.minecraft.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
                        final BlockPos origPos = this.minecraft.objectMouseOver.getBlockPos();
                        if (offsetPos.equals(origPos)) {
                            lookMessage += " (matches)";
                        }
                    }

                    left.add(SCHEMATICA_PREFIX + lookMessage);
                }
            }
        }
    }
}
