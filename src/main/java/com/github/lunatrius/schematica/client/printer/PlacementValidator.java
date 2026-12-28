package com.github.lunatrius.schematica.client.printer;

import com.github.lunatrius.schematica.block.state.BlockStateHelper;
import com.github.lunatrius.schematica.client.printer.registry.PlacementData;
import com.github.lunatrius.schematica.client.printer.registry.PlacementRegistry;
import com.github.lunatrius.schematica.config.Configuration;
import com.github.lunatrius.schematica.platform.Platform;
import net.minecraft.block.*;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBanner;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBucket;
import net.minecraft.item.ItemRedstone;
import net.minecraft.item.ItemReed;
import net.minecraft.item.ItemSlab;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds clicks that result in exactly the block of the schematic. */
public final class PlacementValidator {
    /** Movements below 0.03 blocks aren't sent to the server. */
    private static final double POSITION_MARGIN = 0.05;

    private static final List<EnumFacing> ALL_SIDES = Collections.unmodifiableList(Arrays.asList(EnumFacing.values()));
    private static final List<EnumFacing> FLOOR_SIDE = Collections.singletonList(EnumFacing.DOWN);

    private static final Map<IBlockState, EnumFacing> SUPPORT_SIDES = new IdentityHashMap<>();

    private PlacementValidator() {}

    /** Whether the block is placed or removed along with another one. */
    public static boolean isGeneratedPart(final IBlockState blockState) {
        final Block block = blockState.getBlock();
        return block instanceof BlockPistonExtension || block instanceof BlockPistonMoving || isUpperHalf(blockState);
    }

    public static boolean isUpperHalf(final IBlockState blockState) {
        final Block block = blockState.getBlock();
        return block instanceof BlockDoor && blockState.getValue(BlockDoor.HALF) == BlockDoor.EnumDoorHalf.UPPER
                || block instanceof BlockDoublePlant && blockState.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.UPPER;
    }

    /** Whether the block can be placed on the floor in 16 directions. */
    private static boolean isRotatable(final Block block) {
        return block instanceof BlockStandingSign || block instanceof BlockBanner.BlockBannerStanding;
    }

    /** The number of evenly spaced directions the player might have to look in to place the block. */
    public static int getDirectionCount(final IBlockState blockState) {
        return isRotatable(blockState.getBlock()) ? 16 : 4;
    }

    /** The side of the neighbor that the block can't exist without, null if there is none. */
    public static EnumFacing getSupportSide(final IBlockState blockState) {
        final EnumFacing cached = SUPPORT_SIDES.get(blockState);
        if (cached != null || SUPPORT_SIDES.containsKey(blockState)) {
            return cached;
        }

        final EnumFacing side = findSupportSide(blockState);
        SUPPORT_SIDES.put(blockState, side);
        return side;
    }

    private static EnumFacing findSupportSide(final IBlockState blockState) {
        final Block block = blockState.getBlock();

        if (block instanceof BlockLever) {
            return blockState.getValue(BlockLever.FACING).getFacing().getOpposite();
        }

        if (block instanceof BlockTorch || block instanceof BlockButton || block instanceof BlockLadder || block instanceof BlockTrapDoor
                || block instanceof BlockTripWireHook || block instanceof BlockWallSign || block instanceof BlockBanner.BlockBannerHanging || block instanceof BlockCocoa) {
            final IProperty<?> property = BlockStateHelper.getProperty(blockState, "facing");
            final Object facing = property != null ? blockState.getValue(property) : null;
            if (!(facing instanceof EnumFacing)) {
                return null;
            }

            return block instanceof BlockCocoa ? (EnumFacing) facing : ((EnumFacing) facing).getOpposite();
        }

        if (block instanceof BlockRedstoneWire || block instanceof BlockRedstoneDiode || block instanceof BlockBasePressurePlate
                || block instanceof BlockRailBase || block instanceof BlockDoor || block instanceof BlockFenceGate || block instanceof BlockPumpkin
                || isRotatable(block) || block instanceof BlockFalling || block instanceof BlockBush || block instanceof BlockCarpet
                || block instanceof BlockSnow || block instanceof BlockCactus || block instanceof BlockReed || block instanceof BlockCake) {
            return EnumFacing.DOWN;
        }

        return null;
    }

    /**
     * Finds a click for the direction the player is currently facing in. Expects the player to be sneaking.
     *
     * @return null if the block can't be placed correctly from here
     */
    public static Click findClick(
            final World world,
            final EntityPlayerSP player,
            final BlockPos pos,
            final IBlockState target,
            final ItemStack itemStack
    ) {
        if (!hasItem(target, itemStack)) {
            return null;
        }

        final List<EnumFacing> sides = getClickableSides(world, pos, target);
        if (sides.isEmpty()) {
            return null;
        }

        final PlacementData data = PlacementRegistry.INSTANCE.getPlacementData(target, itemStack);
        if (!isPlaceableFromHere(world, player, pos, target, data)) {
            return null;
        }

        for (final EnumFacing direction : data != null ? data.getValidBlockFacings(sides, target) : sides) {
            final Click click = createClick(pos, direction, target, data);
            if (!mergesSlab(world, click, itemStack) && isExpectedResult(world, player, pos, target, itemStack, click)) {
                return click;
            }
        }

        return null;
    }

    /** Finds the sides that the block could be placed against from here, if there were blocks to click. */
    public static Set<EnumFacing> getPlaceableSides(
            final World world,
            final EntityPlayerSP player,
            final BlockPos pos,
            final IBlockState target,
            final ItemStack itemStack
    ) {
        final Set<EnumFacing> sides = EnumSet.noneOf(EnumFacing.class);
        final PlacementData data = PlacementRegistry.INSTANCE.getPlacementData(target, itemStack);
        if (!hasItem(target, itemStack) || !isPlaceableFromHere(world, player, pos, target, data)) {
            return sides;
        }

        final List<EnumFacing> allowedSides = needsFloor(target) ? FLOOR_SIDE : ALL_SIDES;
        for (final EnumFacing direction : data != null ? data.getValidBlockFacings(allowedSides, target) : allowedSides) {
            if (isExpectedResult(world, player, pos, target, itemStack, createClick(pos, direction, target, data))) {
                sides.add(direction);
            }
        }
        return sides;
    }

    /** Finds a click for a temporary block, which can be placed in any orientation. */
    public static Click findBridgeClick(final World world, final BlockPos pos, final ItemStack itemStack) {
        final IBlockState blockState = ((ItemBlock) itemStack.getItem()).getBlock().getDefaultState();
        for (final EnumFacing direction : getClickableSides(world, pos, blockState)) {
            final Click click = createClick(pos, direction, blockState, null);
            if (world.canBlockBePlaced(blockState.getBlock(), pos, false, click.side, null, itemStack)) {
                return click;
            }
        }
        return null;
    }

    /** Whether it can be placed anywhere and doesn't affect the surrounding blocks. */
    public static boolean isBridgeMaterial(final ItemStack itemStack) {
        if (itemStack == null || !(itemStack.getItem() instanceof ItemBlock)) {
            return false;
        }

        final Block block = ((ItemBlock) itemStack.getItem()).getBlock();
        return block.isFullCube() && block.getMaterial().isSolid() && !block.canProvidePower() && !Platform.get().hasTileEntity(block.getDefaultState())
                && !(block instanceof BlockFalling || block instanceof BlockTNT || block instanceof BlockPistonBase || block instanceof BlockPumpkin
                || block instanceof BlockSponge);
    }

    /** Whether the item places the block, rather than something that belongs to it. */
    public static boolean hasItem(final IBlockState target, final ItemStack itemStack) {
        // Picking a flower pot returns the plant inside of it
        return !(itemStack.getItem() instanceof ItemBucket) && !isGeneratedPart(target)
                && (!(target.getBlock() instanceof BlockFlowerPot) || itemStack.getItem() == Items.flower_pot);
    }

    private static boolean isPlaceableFromHere(
            final World world,
            final EntityPlayerSP player,
            final BlockPos pos,
            final IBlockState target,
            final PlacementData data
    ) {
        if (target.getBlock() instanceof BlockFalling && BlockFalling.canFallInto(world, pos.down())) {
            return false;
        }

        if (data != null && !data.isValidPlayerFacing(target, player, pos, world)) {
            return false;
        }

        return !(target.getBlock() instanceof BlockDispenser || target.getBlock() instanceof BlockPistonBase) || isFacingStable(player, pos);
    }

    private static boolean needsFloor(final IBlockState target) {
        return target.getBlock() instanceof BlockDoor || isRotatable(target.getBlock())
                || target.getBlock() instanceof BlockCrops || target.getBlock() instanceof BlockStem || target.getBlock() instanceof BlockNetherWart;
    }

    private static List<EnumFacing> getClickableSides(final World world, final BlockPos pos, final IBlockState target) {
        final boolean placeAdjacent = Configuration.printer.placeAdjacent.getValue();
        final List<EnumFacing> sides = new ArrayList<>();
        final List<EnumFacing> interactableSides = new ArrayList<>();

        for (final EnumFacing side : needsFloor(target) ? FLOOR_SIDE : ALL_SIDES) {
            if (!placeAdjacent) {
                sides.add(side);
            } else if (isSolid(world, pos.offset(side))) {
                (isInteractable(world.getBlockState(pos.offset(side)).getBlock()) ? interactableSides : sides).add(side);
            }
        }

        sides.addAll(interactableSides);
        return sides;
    }

    public static boolean isSolid(final World world, final BlockPos pos) {
        final Block block = world.getBlockState(pos).getBlock();
        return !Platform.get().isAir(world, pos, block) && !Platform.get().isModdedFluid(block) && !Platform.get().isReplaceable(world, pos, block);
    }

    private static boolean isInteractable(final Block block) {
        return block instanceof BlockContainer || block instanceof BlockRedstoneDiode || block instanceof BlockWorkbench || block instanceof BlockAnvil
                || block instanceof BlockDoor || block instanceof BlockTrapDoor || block instanceof BlockFenceGate || block instanceof BlockLever
                || block instanceof BlockButton || block instanceof BlockBed || block instanceof BlockCake || block instanceof BlockDragonEgg
                || block instanceof BlockFence;
    }

    private static Click createClick(final BlockPos pos, final EnumFacing direction, final IBlockState target, final PlacementData data) {
        final EnumFacing side = direction.getOpposite();
        final float hitX = getHit(side.getFrontOffsetX(), data != null ? data.getOffsetX(target) : 0.5f);
        final float hitY = getHit(side.getFrontOffsetY(), data != null ? data.getOffsetY(target) : 0.5f);
        final float hitZ = getHit(side.getFrontOffsetZ(), data != null ? data.getOffsetZ(target) : 0.5f);
        final BlockPos clicked = Configuration.printer.placeAdjacent.getValue() ? pos.offset(direction) : pos;
        return new Click(clicked, side, hitX, hitY, hitZ, data != null ? data.getExtraClicks(target) : 0);
    }

    private static float getHit(final int sideOffset, final float offset) {
        return sideOffset == 0 ? offset : sideOffset > 0 ? 1 : 0;
    }

    private static boolean mergesSlab(final World world, final Click click, final ItemStack itemStack) {
        if (!(itemStack.getItem() instanceof ItemSlab)) {
            return false;
        }

        final IBlockState clicked = world.getBlockState(click.pos);
        final Block block = clicked.getBlock();
        if (block != ((ItemBlock) itemStack.getItem()).getBlock() || !(block instanceof BlockSlab) || ((BlockSlab) block).isDouble()) {
            return false;
        }

        final BlockSlab slab = (BlockSlab) block;
        if (!clicked.getValue(slab.getVariantProperty()).equals(slab.getVariant(itemStack))) {
            return false;
        }

        final BlockSlab.EnumBlockHalf half = clicked.getValue(BlockSlab.HALF);
        return click.side == EnumFacing.UP && half == BlockSlab.EnumBlockHalf.BOTTOM || click.side == EnumFacing.DOWN && half == BlockSlab.EnumBlockHalf.TOP;
    }

    private static boolean isExpectedResult(final World world, final EntityPlayerSP player, final BlockPos pos, final IBlockState target, final ItemStack itemStack, final Click click) {
        final boolean isItemBlock = itemStack.getItem() instanceof ItemBlock;
        final Block block = isItemBlock ? ((ItemBlock) itemStack.getItem()).getBlock() : BlockStateHelper.getInactiveBlock(target.getBlock());

        // Its bounding box can't be determined before it's placed
        if (block instanceof BlockCocoa) {
            final IBlockState clicked = world.getBlockState(click.pos);
            return clicked.getBlock() == Blocks.log && clicked.getValue(BlockOldLog.VARIANT) == BlockPlanks.EnumType.JUNGLE;
        }

        if (!world.canBlockBePlaced(block, pos, false, click.side, null, itemStack)) {
            return false;
        }

        // The item chooses between the standing and wall banner by itself, and only accepts solid materials.
        // There's no block to click yet when bridging
        if (itemStack.getItem() instanceof ItemBanner) {
            return !isSolid(world, click.pos) || world.getBlockState(click.pos).getBlock().getMaterial().isSolid();
        }

        // The facing of chests is only set after placing them, and snow gets its layers from more clicks
        if (block instanceof BlockChest || block instanceof BlockSnow || !isItemBlock && !(itemStack.getItem() instanceof ItemReed || itemStack.getItem() instanceof ItemRedstone)) {
            return true;
        }

        final int meta = isItemBlock ? itemStack.getItem().getMetadata(itemStack.getMetadata()) : 0;
        final IBlockState result = block.onBlockPlaced(world, pos, click.side, click.hitX, click.hitY, click.hitZ, meta, player);

        return isMadeFrom(target, result) || BlockStateHelper.isSamePlacement(target, result);
    }

    /** Whether the block can only be made by changing another one after placing it. */
    public static boolean isMadeFrom(final IBlockState target, final IBlockState placed) {
        if (target.getBlock() instanceof BlockSlab && ((BlockSlab) target.getBlock()).isDouble()) {
            return placed.getBlock() instanceof BlockSlab;
        }

        return target.getBlock() == Blocks.farmland && placed.getBlock() == Blocks.dirt;
    }

    /** Dispensers and pistons face up or down depending on the player's position, which the server might see slightly differently. */
    private static boolean isFacingStable(final EntityPlayerSP player, final BlockPos pos) {
        final double distance = Math.max(Math.abs(player.posX - pos.getX()), Math.abs(player.posZ - pos.getZ()));
        if (distance >= 2 + POSITION_MARGIN) {
            return true;
        }

        final double eyeY = player.posY + player.getEyeHeight() - pos.getY();
        if (Math.abs(eyeY) <= POSITION_MARGIN || Math.abs(eyeY - 2) <= POSITION_MARGIN) {
            return false;
        }

        final boolean isVertical = eyeY < 0 || eyeY > 2;
        return !isVertical || distance <= 2 - POSITION_MARGIN;
    }

    public static final class Click {
        public final BlockPos pos;
        public final EnumFacing side;
        public final int extraClicks;
        private final float hitX;
        private final float hitY;
        private final float hitZ;

        private Click(final BlockPos pos, final EnumFacing side, final float hitX, final float hitY, final float hitZ, final int extraClicks) {
            this.pos = pos;
            this.side = side;
            this.hitX = hitX;
            this.hitY = hitY;
            this.hitZ = hitZ;
            this.extraClicks = extraClicks;
        }

        public Vec3 getHitVec() {
            return new Vec3(this.pos.getX() + this.hitX, this.pos.getY() + this.hitY, this.pos.getZ() + this.hitZ);
        }
    }
}
