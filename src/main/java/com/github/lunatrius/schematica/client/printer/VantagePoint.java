package com.github.lunatrius.schematica.client.printer;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/** Finds positions from which dispensers and pistons are placed facing up or down. */
public final class VantagePoint {
    private static final double MAX_DISTANCE = 1.9;
    private static final double EYE_MARGIN = 0.1;

    /** Falling further than this hurts the player. */
    private static final double MAX_SAFE_FALL = 2.9;

    private VantagePoint() {}

    /**
     * The server moves the player there step by step and undoes it if anything is in the way.
     *
     * @return the positions to go through, which can also be used in reverse, or null if there is no clear path
     */
    public static List<Vec3> findPath(final World world, final Entity entity, final float eyeHeight, final BlockPos pos, final EnumFacing facing, final boolean canFall) {
        final double[] xs = {
                MathHelper.clamp_double(entity.posX, pos.getX() - MAX_DISTANCE, pos.getX() + MAX_DISTANCE),
                pos.getX() + 0.5
        };
        final double[] zs = {
                MathHelper.clamp_double(entity.posZ, pos.getZ() - MAX_DISTANCE, pos.getZ() + MAX_DISTANCE),
                pos.getZ() + 0.5
        };
        final AxisAlignedBB target = new AxisAlignedBB(pos, pos.add(1, 1, 1));

        for (int i = 0; i < 3; i++) {
            final double y = facing == EnumFacing.UP
                    ? Math.max(entity.posY, pos.getY() + 2 - eyeHeight + EYE_MARGIN + i)
                    : Math.min(entity.posY, pos.getY() - eyeHeight - EYE_MARGIN - i);
            final double dY = y - entity.posY;
            if (!canFall && Math.abs(dY) > MAX_SAFE_FALL) {
                break;
            }

            for (final double x : xs) {
                for (final double z : zs) {
                    final double dX = x - entity.posX;
                    final double dZ = z - entity.posZ;
                    final AxisAlignedBB start = entity.getEntityBoundingBox();
                    if (isClear(world, entity, target, start.addCoord(0, dY, 0)) && isClear(world, entity, target, start.offset(0, dY, 0).addCoord(dX, 0, dZ))) {
                        return createPath(entity, new Vec3(entity.posX, y, entity.posZ), new Vec3(x, y, z));
                    }

                    if (isClear(world, entity, target, start.addCoord(dX, 0, dZ)) && isClear(world, entity, target, start.offset(dX, 0, dZ).addCoord(0, dY, 0))) {
                        return createPath(entity, new Vec3(x, entity.posY, z), new Vec3(x, y, z));
                    }
                }
            }
        }

        return null;
    }

    /** The placed block must not be in the way either, as the player has to get back. */
    private static boolean isClear(final World world, final Entity entity, final AxisAlignedBB target, final AxisAlignedBB boundingBox) {
        return !boundingBox.intersectsWith(target) && world.getCollidingBoundingBoxes(entity, boundingBox).isEmpty();
    }

    private static List<Vec3> createPath(final Entity entity, final Vec3 corner, final Vec3 end) {
        final List<Vec3> path = new ArrayList<Vec3>();
        final Vec3 start = new Vec3(entity.posX, entity.posY, entity.posZ);
        if (corner.squareDistanceTo(start) > 0 && corner.squareDistanceTo(end) > 0) {
            path.add(corner);
        }
        path.add(end);
        return path;
    }
}
