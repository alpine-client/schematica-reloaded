package com.github.lunatrius.schematica.client.printer;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockCompressedPowered;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.state.IBlockState;

import java.util.IdentityHashMap;
import java.util.Map;

public enum BuildPhase {
    STRUCTURE,
    FALLING,
    CONTAINER,
    PISTON,
    COMPONENT,
    POWER_SOURCE,
    INTERACTION;

    private static final Map<IBlockState, BuildPhase> CACHE = new IdentityHashMap<>();

    public static BuildPhase of(final IBlockState blockState) {
        return CACHE.computeIfAbsent(blockState, BuildPhase::find);
    }

    private static BuildPhase find(final IBlockState blockState) {
        final Block block = blockState.getBlock();

        if (block instanceof BlockLever || block instanceof BlockButton || block instanceof BlockBasePressurePlate || block instanceof BlockCompressedPowered) {
            return POWER_SOURCE;
        }

        if (block instanceof BlockPistonBase) {
            return PISTON;
        }

        if (block instanceof BlockFalling) {
            return FALLING;
        }

        if (PlacementValidator.getSupportSide(blockState) != null) {
            return COMPONENT;
        }

        return block instanceof BlockContainer ? CONTAINER : STRUCTURE;
    }
}
