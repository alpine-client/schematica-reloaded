package com.github.lunatrius.schematica.ornithe;

import com.github.lunatrius.schematica.api.ISchematic;
import com.github.lunatrius.schematica.network.message.ClientboundMessage;
import com.github.lunatrius.schematica.ornithe.mixin.MinecraftInvoker;
import com.github.lunatrius.schematica.platform.Platform;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.Map;

public class OrnithePlatform implements Platform {
    // Vanilla only culls tile entities together with their chunk
    private static final AxisAlignedBB ALWAYS_VISIBLE = new AxisAlignedBB(-3.0E7, -3.0E7, -3.0E7, 3.0E7, 3.0E7, 3.0E7);

    @Override
    public boolean isAir(final World world, final BlockPos pos, final Block block) {
        return block.getMaterial() == Material.air;
    }

    @Override
    public boolean isReplaceable(final World world, final BlockPos pos, final Block block) {
        // These can be too thick or too tall to be replaced, the rest only depends on the material
        if (block instanceof BlockSnow || block instanceof BlockDoublePlant) {
            return block.isReplaceable(world, pos);
        }
        return block.getMaterial().isReplaceable();
    }

    @Override
    public boolean isSideSolid(final World world, final BlockPos pos, final EnumFacing side) {
        return side == EnumFacing.UP ? World.doesBlockHaveSolidTopSurface(world, pos) : world.getBlockState(pos).getBlock().isNormalCube();
    }

    @Override
    public boolean hasTileEntity(final IBlockState blockState) {
        return blockState.getBlock().hasTileEntity();
    }

    @Override
    public boolean isModdedFluid(final Block block) {
        return false;
    }

    @Override
    public ItemStack getPickBlock(final IBlockState blockState, final MovingObjectPosition target, final World world, final BlockPos pos, final EntityPlayer player) {
        final Block block = blockState.getBlock();
        final Item item = block.getItem(world, pos);
        if (item == null) {
            return null;
        }

        final Block itemBlock = item instanceof ItemBlock && !block.isFlowerPot() ? Block.getBlockFromItem(item) : block;
        return new ItemStack(item, 1, itemBlock.getDamageValue(world, pos));
    }

    @Override
    public boolean pickBlock(final MovingObjectPosition target, final EntityPlayer player, final World world) {
        if (target.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return false;
        }

        final BlockPos pos = target.getBlockPos();
        final IBlockState blockState = world.getBlockState(pos);
        if (isAir(world, pos, blockState.getBlock())) {
            return false;
        }

        ItemStack itemStack = getPickBlock(blockState, target, world, pos, player);
        if (itemStack == null) {
            return false;
        }

        final boolean isCreative = player.capabilities.isCreativeMode;
        if (isCreative && GuiScreen.isCtrlKeyDown()) {
            final TileEntity tileEntity = world.getTileEntity(pos);
            if (tileEntity != null) {
                itemStack = ((MinecraftInvoker) Minecraft.getMinecraft()).schematica$pickBlockWithNBT(itemStack.getItem(), itemStack.getMetadata(), tileEntity);
            }
        }

        final InventoryPlayer inventory = player.inventory;
        for (int slot = 0; slot < InventoryPlayer.getHotbarSize(); slot++) {
            final ItemStack other = inventory.getStackInSlot(slot);
            if (other != null && other.isItemEqual(itemStack) && ItemStack.areItemStackTagsEqual(other, itemStack)) {
                inventory.currentItem = slot;
                return true;
            }
        }

        if (!isCreative) {
            return false;
        }

        final int emptySlot = inventory.getFirstEmptyStack();
        if (emptySlot >= 0 && emptySlot < InventoryPlayer.getHotbarSize()) {
            inventory.currentItem = emptySlot;
        }
        inventory.setInventorySlotContents(inventory.currentItem, itemStack);
        return true;
    }

    @Override
    public boolean canRightClickBlock(final EntityPlayer player, final World world, final BlockPos pos, final EnumFacing side, final Vec3 hitVec) {
        return true;
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox(final TileEntity tileEntity) {
        return ALWAYS_VISIBLE;
    }

    @Override
    public boolean shouldRenderInPass(final TileEntity tileEntity, final int pass) {
        return pass == 0;
    }

    @Override
    public void beginTileEntityBatch() {}

    @Override
    public void endTileEntityBatch(final int pass) {}

    @Override
    public void postSchematicCapture(final ISchematic schematic) {}

    @Override
    public NBTTagCompound preSchematicSave(final ISchematic schematic, final Map<String, Short> mappings) {
        return new NBTTagCompound();
    }

    @Override
    public void sendTo(final ClientboundMessage message, final EntityPlayerMP player) {
        // Only dedicated servers send messages, and those need Forge
        throw new UnsupportedOperationException();
    }
}
