package com.github.lunatrius.schematica.network.message;

import com.github.lunatrius.core.util.math.MBlockPos;
import com.github.lunatrius.schematica.api.ISchematic;
import com.github.lunatrius.schematica.handler.DownloadHandler;
import com.github.lunatrius.schematica.nbt.NBTHelper;
import com.github.lunatrius.schematica.reference.Constants;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.RegistryNamespaced;
import net.minecraft.util.ResourceLocation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class MessageDownloadChunk implements ClientboundMessage {
    private static final RegistryNamespaced<ResourceLocation, Block> BLOCK_REGISTRY = Block.blockRegistry;

    public int baseX;
    public int baseY;
    public int baseZ;

    public short blocks[][][];
    public byte metadata[][][];
    public List<TileEntity> tileEntities;
    public List<Entity> entities;

    public MessageDownloadChunk() {
    }

    public MessageDownloadChunk(final ISchematic schematic, final int baseX, final int baseY, final int baseZ) {
        this.baseX = baseX;
        this.baseY = baseY;
        this.baseZ = baseZ;

        this.blocks = new short[Constants.SchematicChunk.WIDTH][Constants.SchematicChunk.HEIGHT][Constants.SchematicChunk.LENGTH];
        this.metadata = new byte[Constants.SchematicChunk.WIDTH][Constants.SchematicChunk.HEIGHT][Constants.SchematicChunk.LENGTH];
        this.tileEntities = new ArrayList<TileEntity>();
        this.entities = new ArrayList<Entity>();

        final MBlockPos pos = new MBlockPos();
        for (int x = 0; x < Constants.SchematicChunk.WIDTH; x++) {
            for (int y = 0; y < Constants.SchematicChunk.HEIGHT; y++) {
                for (int z = 0; z < Constants.SchematicChunk.LENGTH; z++) {
                    pos.set(baseX + x, baseY + y, baseZ + z);
                    final IBlockState blockState = schematic.getBlockState(pos);
                    final Block block = blockState.getBlock();
                    final int id = BLOCK_REGISTRY.getIDForObject(block);
                    this.blocks[x][y][z] = (short) id;
                    this.metadata[x][y][z] = (byte) block.getMetaFromState(blockState);
                    final TileEntity tileEntity = schematic.getTileEntity(pos);
                    if (tileEntity != null) {
                        this.tileEntities.add(tileEntity);
                    }
                }
            }
        }
    }

    private void copyToSchematic(final ISchematic schematic) {
        final MBlockPos pos = new MBlockPos();
        for (int x = 0; x < Constants.SchematicChunk.WIDTH; x++) {
            for (int y = 0; y < Constants.SchematicChunk.HEIGHT; y++) {
                for (int z = 0; z < Constants.SchematicChunk.LENGTH; z++) {
                    final short id = this.blocks[x][y][z];
                    final byte meta = this.metadata[x][y][z];
                    final Block block = BLOCK_REGISTRY.getObjectById(id);

                    pos.set(this.baseX + x, this.baseY + y, this.baseZ + z);

                    schematic.setBlockState(pos, block.getStateFromMeta(meta));
                }
            }
        }

        for (final TileEntity tileEntity : this.tileEntities) {
            schematic.setTileEntity(tileEntity.getPos(), tileEntity);
        }
    }

    @Override
    public void read(final PacketBuffer buf) throws IOException {
        this.baseX = buf.readShort();
        this.baseY = buf.readShort();
        this.baseZ = buf.readShort();

        this.blocks = new short[Constants.SchematicChunk.WIDTH][Constants.SchematicChunk.HEIGHT][Constants.SchematicChunk.LENGTH];
        this.metadata = new byte[Constants.SchematicChunk.WIDTH][Constants.SchematicChunk.HEIGHT][Constants.SchematicChunk.LENGTH];
        this.tileEntities = new ArrayList<TileEntity>();
        this.entities = new ArrayList<Entity>();

        for (int x = 0; x < Constants.SchematicChunk.WIDTH; x++) {
            for (int y = 0; y < Constants.SchematicChunk.HEIGHT; y++) {
                for (int z = 0; z < Constants.SchematicChunk.LENGTH; z++) {
                    this.blocks[x][y][z] = buf.readShort();
                    this.metadata[x][y][z] = buf.readByte();
                }
            }
        }

        final NBTTagCompound compound = buf.readNBTTagCompoundFromBuffer();
        this.tileEntities = NBTHelper.readTileEntitiesFromCompound(compound, this.tileEntities);

        final NBTTagCompound compound2 = buf.readNBTTagCompoundFromBuffer();
        this.entities = NBTHelper.readEntitiesFromCompound(compound2, this.entities);
    }

    @Override
    public void write(final PacketBuffer buf) {
        buf.writeShort(this.baseX);
        buf.writeShort(this.baseY);
        buf.writeShort(this.baseZ);

        for (int x = 0; x < Constants.SchematicChunk.WIDTH; x++) {
            for (int y = 0; y < Constants.SchematicChunk.HEIGHT; y++) {
                for (int z = 0; z < Constants.SchematicChunk.LENGTH; z++) {
                    buf.writeShort(this.blocks[x][y][z]);
                    buf.writeByte(this.metadata[x][y][z]);
                }
            }
        }

        final NBTTagCompound compound = NBTHelper.writeTileEntitiesToCompound(this.tileEntities);
        buf.writeNBTTagCompoundToBuffer(compound);

        final NBTTagCompound compound1 = NBTHelper.writeEntitiesToCompound(this.entities);
        buf.writeNBTTagCompoundToBuffer(compound1);
    }

    @Override
    public ServerboundMessage handle() {
        this.copyToSchematic(DownloadHandler.INSTANCE.schematic);

        return new MessageDownloadChunkAck(this.baseX, this.baseY, this.baseZ);
    }
}
