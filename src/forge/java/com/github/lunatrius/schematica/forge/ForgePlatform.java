package com.github.lunatrius.schematica.forge;

import com.github.lunatrius.schematica.api.ISchematic;
import com.github.lunatrius.schematica.api.event.PostSchematicCaptureEvent;
import com.github.lunatrius.schematica.api.event.PreSchematicSaveEvent;
import com.github.lunatrius.schematica.network.message.ClientboundMessage;
import com.github.lunatrius.schematica.platform.Platform;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fluids.BlockFluidBase;

import java.util.Map;

public class ForgePlatform implements Platform {
    @Override
    public boolean isAir(final World world, final BlockPos pos, final Block block) {
        return block.isAir(world, pos);
    }

    @Override
    public boolean isReplaceable(final World world, final BlockPos pos, final Block block) {
        return block.isReplaceable(world, pos);
    }

    @Override
    public boolean isSideSolid(final World world, final BlockPos pos, final EnumFacing side) {
        return world.getBlockState(pos).getBlock().isSideSolid(world, pos, side);
    }

    @Override
    public boolean hasTileEntity(final IBlockState blockState) {
        return blockState.getBlock().hasTileEntity(blockState);
    }

    @Override
    public boolean isModdedFluid(final Block block) {
        return block instanceof BlockFluidBase;
    }

    @Override
    public ItemStack getPickBlock(final IBlockState blockState, final MovingObjectPosition target, final World world, final BlockPos pos, final EntityPlayer player) {
        return blockState.getBlock().getPickBlock(target, world, pos, player);
    }

    @Override
    public boolean pickBlock(final MovingObjectPosition target, final EntityPlayer player, final World world) {
        return ForgeHooks.onPickBlock(target, player, world);
    }

    @Override
    public boolean canRightClickBlock(final EntityPlayer player, final World world, final BlockPos pos, final EnumFacing side, final Vec3 hitVec) {
        return !ForgeEventFactory.onPlayerInteract(player, PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, world, pos, side, hitVec).isCanceled();
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox(final TileEntity tileEntity) {
        return tileEntity.getRenderBoundingBox();
    }

    @Override
    public boolean shouldRenderInPass(final TileEntity tileEntity, final int pass) {
        return tileEntity.shouldRenderInPass(pass);
    }

    @Override
    public void beginTileEntityBatch() {
        TileEntityRendererDispatcher.instance.preDrawBatch();
    }

    @Override
    public void endTileEntityBatch(final int pass) {
        TileEntityRendererDispatcher.instance.drawBatch(pass);
    }

    @Override
    public void postSchematicCapture(final ISchematic schematic) {
        MinecraftForge.EVENT_BUS.post(new PostSchematicCaptureEvent(schematic));
    }

    @Override
    public NBTTagCompound preSchematicSave(final ISchematic schematic, final Map<String, Short> mappings) {
        final PreSchematicSaveEvent event = new PreSchematicSaveEvent(schematic, mappings);
        MinecraftForge.EVENT_BUS.post(event);
        return event.extendedMetadata;
    }

    @Override
    public void sendTo(final ClientboundMessage message, final EntityPlayerMP player) {
        ForgeNetwork.sendTo(message, player);
    }
}
