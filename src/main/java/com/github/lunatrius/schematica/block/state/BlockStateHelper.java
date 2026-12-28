package com.github.lunatrius.schematica.block.state;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumChatFormatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BlockStateHelper {
    /** Properties that change on their own, by interacting with the block, or that can't be chosen when placing it. */
    private static final Set<String> NON_PLACEMENT_PROPERTIES = new HashSet<String>(Arrays.asList(
            "power", "powered", "triggered", "extended", "enabled", "attached", "suspended", "disarmed",
            "delay", "mode", "open", "in_wall", "hinge", "occupied", "eye", "has_record", "bites", "level",
            "age", "stage", "moisture", "decayable", "check_decay", "explode", "nodrop", "seamless", "legacy_data", "shape",
            "has_bottle_0", "has_bottle_1", "has_bottle_2"
    ));

    private static final Set<Block> UNCHECKED_BLOCKS = new HashSet<>(Arrays.asList(Blocks.tripwire, Blocks.cactus, Blocks.reeds));

    private static final Map<Block, Block> INACTIVE_BLOCKS = new HashMap<>();

    static {
        INACTIVE_BLOCKS.put(Blocks.powered_repeater, Blocks.unpowered_repeater);
        INACTIVE_BLOCKS.put(Blocks.powered_comparator, Blocks.unpowered_comparator);
        INACTIVE_BLOCKS.put(Blocks.unlit_redstone_torch, Blocks.redstone_torch);
        INACTIVE_BLOCKS.put(Blocks.lit_redstone_lamp, Blocks.redstone_lamp);
        INACTIVE_BLOCKS.put(Blocks.lit_redstone_ore, Blocks.redstone_ore);
        INACTIVE_BLOCKS.put(Blocks.lit_furnace, Blocks.furnace);
        INACTIVE_BLOCKS.put(Blocks.daylight_detector_inverted, Blocks.daylight_detector);
        INACTIVE_BLOCKS.put(Blocks.flowing_water, Blocks.water);
        INACTIVE_BLOCKS.put(Blocks.flowing_lava, Blocks.lava);
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    public static <T extends Comparable<T>> IProperty<T> getProperty(final IBlockState blockState, final String name) {
        for (final IProperty prop : blockState.getPropertyNames()) {
            if (prop.getName().equals(name)) {
                return prop;
            }
        }

        return null;
    }

    public static <T extends Comparable<T>> T getPropertyValue(final IBlockState blockState, final String name) {
        final IProperty<T> property = getProperty(blockState, name);
        if (property == null) {
            throw new IllegalArgumentException(name + " does not exist in " + blockState);
        }

        return blockState.getValue(property);
    }

    @SuppressWarnings({ "rawtypes" })
    public static List<String> getFormattedProperties(final IBlockState blockState) {
        final List<String> list = new ArrayList<>();

        for (final Map.Entry<IProperty, Comparable> entry : blockState.getProperties().entrySet()) {
            final IProperty key = entry.getKey();
            final Comparable value = entry.getValue();

            String formattedValue = value.toString();
            if (Boolean.TRUE.equals(value)) {
                formattedValue = EnumChatFormatting.GREEN + formattedValue + EnumChatFormatting.RESET;
            } else if (Boolean.FALSE.equals(value)) {
                formattedValue = EnumChatFormatting.RED + formattedValue + EnumChatFormatting.RESET;
            }

            list.add(key.getName() + ": " + formattedValue);
        }

        return list;
    }

    public static boolean areBlockStatesEqual(final IBlockState blockStateA, final IBlockState blockStateB) {
        if (blockStateA == blockStateB) {
            return true;
        }

        final Block blockA = blockStateA.getBlock();
        final Block blockB = blockStateB.getBlock();

        if (blockA != blockB) {
            return false;
        }

        // Being triggered only depends on the redstone around it
        if (blockA instanceof BlockDispenser) {
            return blockStateA.getValue(BlockDispenser.FACING) == blockStateB.getValue(BlockDispenser.FACING);
        }

        return UNCHECKED_BLOCKS.contains(blockA) || blockA.getMetaFromState(blockStateA) == blockB.getMetaFromState(blockStateB);
    }

    /** The block that is placed for blocks that turn into another one while they are active, like repeaters. */
    public static Block getInactiveBlock(final Block block) {
        final Block inactive = INACTIVE_BLOCKS.get(block);
        return inactive != null ? inactive : block;
    }

    /** Whether the blocks were placed the same way, even if they are in a different state now, like being powered. */
    @SuppressWarnings({ "rawtypes" })
    public static boolean isSamePlacement(final IBlockState target, final IBlockState real) {
        if (areBlockStatesEqual(target, real)) {
            return true;
        }

        if (getInactiveBlock(target.getBlock()) != getInactiveBlock(real.getBlock())) {
            return false;
        }

        for (final Map.Entry<IProperty, Comparable> entry : target.getProperties().entrySet()) {
            final Comparable value = real.getProperties().get(entry.getKey());
            if (value != null && !value.equals(entry.getValue()) && !NON_PLACEMENT_PROPERTIES.contains(entry.getKey().getName())) {
                return false;
            }
        }

        return true;
    }
}
