package com.github.lunatrius.schematica.platform;

import com.github.lunatrius.schematica.api.ISchematic;
import com.github.lunatrius.schematica.network.message.ClientboundMessage;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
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

import java.util.Map;

/** Behaviour that differs between mod loaders, mostly because Forge patches it into vanilla classes. */
public interface Platform {
    static Platform get() {
        return Holder.instance;
    }

    static void set(final Platform platform) {
        Holder.instance = platform;
    }

    boolean isAir(World world, BlockPos pos, Block block);

    /** Not the same as {@link Block#isReplaceable}, which is false for most replaceable blocks without Forge. */
    boolean isReplaceable(World world, BlockPos pos, Block block);

    boolean isSideSolid(World world, BlockPos pos, EnumFacing side);

    boolean hasTileEntity(IBlockState blockState);

    /** Whether the block is a fluid that isn't based on vanilla's {@link net.minecraft.block.BlockLiquid}. */
    boolean isModdedFluid(Block block);

    ItemStack getPickBlock(IBlockState blockState, MovingObjectPosition target, World world, BlockPos pos, EntityPlayer player);

    /**
     * Selects the targeted block in the player's hotbar, adding it to the inventory in creative mode.
     *
     * @return whether the player now holds the block
     */
    boolean pickBlock(MovingObjectPosition target, EntityPlayer player, World world);

    /** Asks other mods whether the player may right click the block. */
    boolean canRightClickBlock(EntityPlayer player, World world, BlockPos pos, EnumFacing side, Vec3 hitVec);

    AxisAlignedBB getRenderBoundingBox(TileEntity tileEntity);

    boolean shouldRenderInPass(TileEntity tileEntity, int pass);

    void beginTileEntityBatch();

    void endTileEntityBatch(int pass);

    void postSchematicCapture(ISchematic schematic);

    /**
     * Lets other mods change a schematic that is about to be saved.
     *
     * @param mappings the block names and ids, can be modified
     * @return the extended metadata to save
     */
    NBTTagCompound preSchematicSave(ISchematic schematic, Map<String, Short> mappings);

    void sendTo(ClientboundMessage message, EntityPlayerMP player);

    final class Holder {
        private static Platform instance;

        private Holder() {}
    }
}
