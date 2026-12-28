package com.github.lunatrius.schematica.client.printer;

import com.github.lunatrius.schematica.client.world.SchematicWorld;
import net.minecraft.block.Block;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The blocks around the player, as seen by the {@link BridgePlanner}. */
final class BridgeGrid implements BridgePlanner.Grid {
    private static final EnumFacing[] SIDES = EnumFacing.values();

    final BlockPos min;
    final BlockPos max;

    private final World world;
    private final SchematicWorld schematic;
    private final Scaffolding scaffolding;
    private final boolean canBridge;

    private final double x;
    private final double y;
    private final double z;
    private final int range;
    private final double reachSq;
    private final BlockPos center;
    private final List<Entity> entities;

    private final Map<BlockPos, Set<EnumFacing>> targets = new HashMap<>();
    private final Set<BlockPos> blocked = new HashSet<>();

    BridgeGrid(
            final World world,
            final SchematicWorld schematic,
            final Scaffolding scaffolding,
            final Entity player,
            final int range,
            final double reachSq,
            final boolean canBridge
    ) {
        this.world = world;
        this.schematic = schematic;
        this.scaffolding = scaffolding;
        this.canBridge = canBridge;

        this.x = player.posX;
        this.y = player.posY;
        this.z = player.posZ;
        this.range = range;
        this.reachSq = reachSq;
        this.center = new BlockPos(player.posX, player.posY, player.posZ);

        // Blocks just out of reach can still be clicked
        this.min = this.center.add(-range - 1, -range - 1, -range - 1);
        this.max = this.center.add(range + 1, range + 1, range + 1);
        this.entities = world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(this.min, this.max.add(1, 1, 1)));
    }

    void addTarget(final BlockPos pos, final Set<EnumFacing> sides) {
        this.targets.put(pos, sides);
    }

    void block(final BlockPos pos) {
        this.blocked.add(pos);
    }

    @Override
    public BridgePlanner.Cell getCell(final BlockPos pos) {
        if (pos.getY() < 0 || pos.getY() > 255 || !this.world.isBlockLoaded(pos)) {
            return BridgePlanner.Cell.BLOCKED;
        }

        if (PlacementValidator.isSolid(this.world, pos)) {
            return this.scaffolding.contains(pos) ? BridgePlanner.Cell.SCAFFOLD : BridgePlanner.Cell.SOLID;
        }

        if (this.targets.containsKey(pos)) {
            return BridgePlanner.Cell.TARGET;
        }

        if (this.blocked.contains(pos) || !isInReach(pos)) {
            return BridgePlanner.Cell.BLOCKED;
        }

        final BlockPos schematicPos = pos.add(-this.schematic.position.x, -this.schematic.position.y, -this.schematic.position.z);
        if (this.schematic.isInside(schematicPos)) {
            if (!this.schematic.isAirBlock(schematicPos)) {
                return BridgePlanner.Cell.WAITING;
            }

            // On a hidden layer
            if (this.schematic.getSchematic().getBlockState(schematicPos).getBlock() != this.schematic.getBlockState(schematicPos).getBlock()) {
                return BridgePlanner.Cell.BLOCKED;
            }
        }

        return this.canBridge && this.world.isAirBlock(pos) && !isBelowTripWire(pos) && !isEntityInside(pos) ? BridgePlanner.Cell.AIR : BridgePlanner.Cell.BLOCKED;
    }

    @Override
    public boolean isPlaceableAgainst(final BlockPos target, final EnumFacing side) {
        return this.targets.get(target).contains(side);
    }

    @Override
    public boolean isNearRedstone(final BlockPos pos) {
        for (final EnumFacing side : SIDES) {
            final BlockPos neighbor = pos.offset(side);
            if (isRedstone(this.world.getBlockState(neighbor)) || isRedstone(getSchematicState(neighbor))) {
                return true;
            }
        }
        return false;
    }

    /** String breaks if the block below it is placed or removed. */
    private boolean isBelowTripWire(final BlockPos pos) {
        final BlockPos above = pos.up();
        return this.world.getBlockState(above).getBlock() == Blocks.tripwire || getSchematicState(above).getBlock() == Blocks.tripwire;
    }

    private IBlockState getSchematicState(final BlockPos pos) {
        final BlockPos schematicPos = pos.add(-this.schematic.position.x, -this.schematic.position.y, -this.schematic.position.z);
        return this.schematic.isInside(schematicPos) ? this.schematic.getBlockState(schematicPos) : Blocks.air.getDefaultState();
    }

    private static boolean isRedstone(final IBlockState blockState) {
        final Block block = blockState.getBlock();
        return block.canProvidePower() || block instanceof BlockPistonBase || block == Blocks.tnt;
    }

    private boolean isInReach(final BlockPos pos) {
        return Math.abs(pos.getX() - this.center.getX()) <= this.range
                && Math.abs(pos.getY() - this.center.getY()) <= this.range
                && Math.abs(pos.getZ() - this.center.getZ()) <= this.range
                && pos.distanceSqToCenter(this.x, this.y, this.z) <= this.reachSq;
    }

    private boolean isEntityInside(final BlockPos pos) {
        final AxisAlignedBB boundingBox = new AxisAlignedBB(pos, pos.add(1, 1, 1));
        for (final Entity entity : this.entities) {
            if (!entity.isDead && entity.preventEntitySpawning && entity.getEntityBoundingBox().intersectsWith(boundingBox)) {
                return true;
            }
        }
        return false;
    }
}
