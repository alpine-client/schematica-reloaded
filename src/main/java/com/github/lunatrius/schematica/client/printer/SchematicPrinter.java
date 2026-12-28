package com.github.lunatrius.schematica.client.printer;

import com.github.lunatrius.core.util.math.MBlockPos;
import com.github.lunatrius.schematica.block.state.BlockStateHelper;
import com.github.lunatrius.schematica.client.printer.nbtsync.NBTSync;
import com.github.lunatrius.schematica.client.printer.nbtsync.SyncRegistry;
import com.github.lunatrius.schematica.client.util.BlockStateToItemStack;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.config.Configuration;
import com.github.lunatrius.schematica.platform.Platform;
import com.github.lunatrius.schematica.reference.Constants;
import com.github.lunatrius.schematica.reference.Reference;
import com.google.common.collect.ImmutableMap;
import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import java.util.*;

public class SchematicPrinter {
    public static final SchematicPrinter INSTANCE = new SchematicPrinter();

    private static final Map<Class<? extends Block>, IProperty<?>> INTERACT_STATE_MAP = ImmutableMap.<Class<? extends Block>, IProperty<?>>builder()
            .put(BlockRedstoneRepeater.class, BlockRedstoneRepeater.DELAY)
            .put(BlockRedstoneComparator.class, BlockRedstoneComparator.MODE)
            .put(BlockTrapDoor.class, BlockTrapDoor.OPEN)
            .put(BlockLever.class, BlockLever.POWERED)
            .put(BlockDoor.class, BlockDoor.OPEN)
            .put(BlockFenceGate.class, BlockFenceGate.OPEN)
            .build();

    private static final int MAX_TIMEOUT_DOUBLINGS = 4;

    private final Minecraft minecraft = Minecraft.getMinecraft();

    private boolean isEnabled = true;
    private boolean isPrinting = false;

    private SchematicWorld schematic = null;
    private int tick = 0;
    private final Map<BlockPos, Attempt> attempts = new HashMap<BlockPos, Attempt>();
    private final Map<BlockPos, Integer> syncBlacklist = new HashMap<BlockPos, Integer>();

    private boolean isServerSneaking = false;
    private boolean isRotated = false;
    private boolean isRepositioned = false;

    public boolean isEnabled() {
        return this.isEnabled;
    }

    public void setEnabled(final boolean isEnabled) {
        this.isEnabled = isEnabled;
    }

    public boolean togglePrinting() {
        this.isPrinting = !this.isPrinting && this.schematic != null;
        return this.isPrinting;
    }

    public boolean isPrinting() {
        return this.isPrinting;
    }

    public void setPrinting(final boolean isPrinting) {
        this.isPrinting = isPrinting;
    }

    public SchematicWorld getSchematic() {
        return this.schematic;
    }

    public void setSchematic(final SchematicWorld schematic) {
        this.isPrinting = false;
        this.schematic = schematic;
        refresh();
    }

    public void refresh() {
        this.attempts.clear();
        this.syncBlacklist.clear();
    }

    public void tick() {
        this.tick++;
    }

    public boolean print(final WorldClient world, final EntityPlayerSP player) {
        if (player.movementInput == null) {
            return false;
        }

        final List<Task> tasks = findTasks(world, player);
        if (tasks.isEmpty()) {
            return true;
        }

        PlacementPlanner.sort(tasks);

        final int slot = player.inventory.currentItem;
        final float yaw = player.rotationYaw;
        final boolean isSneaking = player.movementInput.sneak;

        this.isServerSneaking = player.isSneaking();
        this.isRotated = false;
        this.isRepositioned = false;
        final boolean wasServerSneaking = this.isServerSneaking;

        // The client only checks this for its own player, and has to agree with what the server is told
        player.movementInput.sneak = true;

        try {
            return runTasks(world, player, tasks);
        } finally {
            player.inventory.currentItem = slot;
            player.rotationYaw = yaw;
            player.movementInput.sneak = isSneaking;

            if (this.isRotated) {
                sendLook(player);
            }
            syncSneaking(player, wasServerSneaking);
        }
    }

    private List<Task> findTasks(final WorldClient world, final EntityPlayerSP player) {
        final List<Task> tasks = new ArrayList<Task>();

        final double dX = player.posX - this.schematic.position.x;
        final double dY = player.posY - this.schematic.position.y;
        final double dZ = player.posZ - this.schematic.position.z;
        final int x = (int) Math.floor(dX);
        final int y = (int) Math.floor(dY);
        final int z = (int) Math.floor(dZ);
        final int range = Configuration.printer.placeDistance.getValue();

        final double reach = this.minecraft.playerController.getBlockReachDistance() - 0.1;
        final double reachSq = reach * reach;

        final double centerX = dX - 0.5;
        final double centerY = dY - 0.5;
        final double centerZ = dZ - 0.5;

        final double motionX = player.posX - player.lastTickPosX;
        final double motionY = player.posY - player.lastTickPosY;
        final double motionZ = player.posZ - player.lastTickPosZ;

        forgetAttempts(world, centerX, centerY, centerZ, reachSq);

        final int minX = Math.max(0, x - range);
        final int maxX = Math.min(this.schematic.getWidth() - 1, x + range);
        int minY = Math.max(Math.max(0, y - range), (int) Math.ceil(centerY - reach));
        int maxY = Math.min(Math.min(this.schematic.getHeight() - 1, y + range), (int) Math.floor(centerY + reach));
        final int minZ = Math.max(0, z - range);
        final int maxZ = Math.min(this.schematic.getLength() - 1, z + range);

        switch (this.schematic.layerMode) {
        case ALL: break;
        case SINGLE_LAYER:
            minY = Math.max(minY, this.schematic.renderingLayer);
            // fall through
        case ALL_BELOW:
            maxY = Math.min(maxY, this.schematic.renderingLayer);
            break;
        }

        if (minX > maxX || minY > maxY || minZ > maxZ) {
            return tasks;
        }

        final EnumFacing facing = player.getHorizontalFacing();
        final boolean isFacingX = facing.getAxis() == EnumFacing.Axis.X;
        final int depthStep = -facing.getAxisDirection().getOffset();
        final int sideStep = facing.rotateY().getAxisDirection().getOffset();

        final int minDepth = isFacingX ? minX : minZ;
        final int maxDepth = isFacingX ? maxX : maxZ;
        final double centerDepth = isFacingX ? centerX : centerZ;
        final int minSide = isFacingX ? minZ : minX;
        final int maxSide = isFacingX ? maxZ : maxX;
        final double centerSide = isFacingX ? centerZ : centerX;

        final MBlockPos pos = new MBlockPos();
        final MBlockPos realPos = new MBlockPos();
        for (int posY = minY; posY <= maxY; posY++) {
            final double layerReachSq = reachSq - (posY - centerY) * (posY - centerY);

            for (int depth = depthStep > 0 ? minDepth : maxDepth; depth >= minDepth && depth <= maxDepth; depth += depthStep) {
                final double rowReachSq = layerReachSq - (depth - centerDepth) * (depth - centerDepth);
                if (rowReachSq < 0) {
                    continue;
                }

                final double rowReach = Math.sqrt(rowReachSq);
                final int rowMin = Math.max(minSide, (int) Math.ceil(centerSide - rowReach));
                final int rowMax = Math.min(maxSide, (int) Math.floor(centerSide + rowReach));

                for (int side = sideStep > 0 ? rowMin : rowMax; side >= rowMin && side <= rowMax; side += sideStep) {
                    pos.set(isFacingX ? depth : side, posY, isFacingX ? side : depth);
                    realPos.set(this.schematic.position.x + pos.x, this.schematic.position.y + pos.y, this.schematic.position.z + pos.z);

                    final Action action = getAction(world, pos, realPos);
                    if (action == Action.NONE || isTimedOut(pos)) {
                        continue;
                    }

                    final int urgency = PlacementPlanner.getUrgency(pos.x - centerX, pos.y - centerY, pos.z - centerZ, motionX, motionY, motionZ, reachSq);
                    tasks.add(createTask(new BlockPos(pos), new BlockPos(realPos), action, urgency));
                }
            }
        }

        return tasks;
    }

    private Task createTask(final BlockPos pos, final BlockPos realPos, final Action action, final int urgency) {
        final IBlockState blockState = this.schematic.getBlockState(pos);

        final BuildPhase phase;
        if (action == Action.BREAK) {
            phase = BuildPhase.STRUCTURE;
        } else if (action == Action.INTERACT || action == Action.SYNC) {
            phase = BuildPhase.INTERACTION;
        } else {
            phase = BuildPhase.of(blockState);
        }

        final Task task = new Task(pos, realPos, action, phase, urgency);
        final EnumFacing supportSide = action == Action.PLACE ? PlacementValidator.getSupportSide(blockState) : null;
        if (supportSide != null) {
            final BlockPos support = pos.offset(supportSide);
            task.setSupport(support.getX(), support.getY(), support.getZ());
        }
        return task;
    }

    private boolean runTasks(final WorldClient world, final EntityPlayerSP player, final List<Task> tasks) {
        int remaining = Configuration.printer.maxBlocksPerPass.getValue();
        boolean madeProgress = true;

        // Placed blocks can support others, so go through the remaining ones again
        while (madeProgress) {
            madeProgress = false;

            for (final Iterator<Task> iterator = tasks.iterator(); iterator.hasNext(); ) {
                final Task task = iterator.next();
                if (getAction(world, task.pos, task.realPos) != task.action) {
                    continue;
                }

                final boolean hasActed;
                try {
                    hasActed = runTask(world, player, task);
                } catch (final Exception e) {
                    Reference.logger.error("Could not place block!", e);
                    addAttempt(task);
                    return false;
                }

                if (!hasActed) {
                    continue;
                }

                iterator.remove();
                madeProgress = true;

                if (!isUnlimited(task.action) && --remaining <= 0) {
                    return true;
                }
            }
        }

        return true;
    }

    private boolean isUnlimited(final Action action) {
        switch (action) {
        case SYNC: return false;
        case BREAK: return Configuration.printer.destroyInstantly.getValue();
        default: return Configuration.printer.placeInstantly.getValue();
        }
    }

    /** @return whether something was sent to the server */
    private boolean runTask(final WorldClient world, final EntityPlayerSP player, final Task task) {
        final IBlockState blockState = this.schematic.getBlockState(task.pos);
        final boolean hasActed;

        switch (task.action) {
        case SYNC:
            hasActed = syncTileEntity(world, player, task);
            break;
        case INTERACT:
            hasActed = interact(world, player, task.realPos);
            break;
        case STACK_SNOW:
            hasActed = stackSnowLayers(world, player, task.pos, task.realPos, blockState);
            break;
        case BREAK:
            this.minecraft.playerController.clickBlock(task.realPos, EnumFacing.DOWN);
            hasActed = true;
            break;
        case PLACE:
            hasActed = placeBlock(world, player, task, blockState);
            break;
        default:
            return false;
        }

        if (hasActed) {
            addAttempt(task);
        }
        return hasActed;
    }

    private Action getAction(final WorldClient world, final BlockPos pos, final BlockPos realPos) {
        final IBlockState blockState = this.schematic.getBlockState(pos);
        final IBlockState realBlockState = world.getBlockState(realPos);
        final Block realBlock = realBlockState.getBlock();

        if (BlockStateHelper.isSamePlacement(blockState, realBlockState)) {
            if (Configuration.printer.changeState.getValue() && isInteractRequired(blockState, realBlockState)) {
                return Action.INTERACT;
            }

            return SyncRegistry.INSTANCE.getHandler(realBlock) != null ? Action.SYNC : Action.NONE;
        }

        if (needsMoreSnowLayers(blockState, realBlockState)) {
            return Action.STACK_SNOW;
        }

        final boolean isAir = this.schematic.isAirBlock(pos);
        if (canBreak(world, realPos, blockState, realBlockState) && (!isAir || Configuration.printer.destroyExtraBlocks.getValue())) {
            return Action.BREAK;
        }

        return !isAir && Platform.get().isReplaceable(world, realPos, realBlock) ? Action.PLACE : Action.NONE;
    }

    private boolean canBreak(final WorldClient world, final BlockPos realPos, final IBlockState blockState, final IBlockState realBlockState) {
        return Configuration.printer.destroyBlocks.getValue() && this.minecraft.playerController.isInCreativeMode()
                && !world.isAirBlock(realPos) && !realBlockState.getBlock().getMaterial().isLiquid() && !Platform.get().isModdedFluid(realBlockState.getBlock())
                && !(blockState.getBlock() instanceof BlockFarmland && realBlockState.getBlock() == Blocks.dirt)
                && !isPistonHead(blockState) && !isPistonHead(realBlockState);
    }

    private boolean isPistonHead(final IBlockState blockState) {
        return blockState.getBlock() instanceof BlockPistonExtension || blockState.getBlock() instanceof BlockPistonMoving;
    }

    private boolean isInteractRequired(final IBlockState blockState, final IBlockState realBlockState) {
        final Block realBlock = realBlockState.getBlock();
        if (PlacementValidator.isUpperHalf(realBlockState) || realBlock.getMaterial() == Material.iron) {
            return false;
        }

        for (final Map.Entry<Class<? extends Block>, IProperty<?>> entry : INTERACT_STATE_MAP.entrySet()) {
            if (stateRequiresInteract(entry.getKey(), entry.getValue(), blockState, realBlockState)) {
                return true;
            }
        }

        return false;
    }

    private boolean interact(final WorldClient world, final EntityPlayerSP player, final BlockPos realPos) {
        player.movementInput.sneak = false;
        try {
            syncSneaking(player, false);
            final Vec3 hitVec = new Vec3(realPos.getX() + 0.5, realPos.getY() + 0.5, realPos.getZ() + 0.5);
            this.minecraft.playerController.onPlayerRightClick(player, world, player.getHeldItem(), realPos, EnumFacing.UP, hitVec);
        } finally {
            player.movementInput.sneak = true;
        }
        return true;
    }

    private boolean syncTileEntity(final WorldClient world, final EntityPlayerSP player, final Task task) {
        final NBTSync handler = SyncRegistry.INSTANCE.getHandler(world.getBlockState(task.realPos).getBlock());
        final Integer previousTries = this.syncBlacklist.get(task.realPos);
        final int tries = previousTries != null ? previousTries : 0;
        if (handler == null || tries >= 10) {
            return false;
        }

        Reference.logger.trace("Trying to sync block at {} {}", task.realPos, tries);
        if (!handler.execute(player, this.schematic, task.pos, world, task.realPos)) {
            return false;
        }

        this.syncBlacklist.put(task.realPos, tries + 1);
        return true;
    }

    private boolean placeBlock(final WorldClient world, final EntityPlayerSP player, final Task task, final IBlockState blockState) {
        final ItemStack itemStack = BlockStateToItemStack.getItemStack(blockState, new MovingObjectPosition(player), this.schematic, task.pos, player);
        if (itemStack == null || itemStack.getItem() == null) {
            Reference.logger.debug("{} is missing a mapping!", blockState);
            return false;
        }

        if (!this.minecraft.playerController.isInCreativeMode() && getInventorySlotWithItem(player.inventory, itemStack) < 0) {
            return false;
        }

        if (blockState.getBlock() instanceof BlockFalling && isWaitingForBlockBelow(world, task)) {
            return false;
        }

        final float yaw = player.rotationYaw;
        PlacementValidator.Click click = PlacementValidator.findClick(world, player, task.realPos, blockState, itemStack);

        // Only look in one other direction per pass, to not flood the server
        if (click == null && Configuration.printer.autoRotate.getValue() && !this.isRotated) {
            final int directions = blockState.getBlock() instanceof BlockStandingSign ? 16 : 4;
            for (int i = 0; i < directions && click == null; i++) {
                player.rotationYaw = MathHelper.wrapAngleTo180_float(i * 360.0f / directions);
                click = PlacementValidator.findClick(world, player, task.realPos, blockState, itemStack);
            }
        }

        if (click == null) {
            player.rotationYaw = yaw;
            return placeVerticalBlock(world, player, task, blockState, itemStack);
        }

        final ItemStack heldStack = holdItem(player, itemStack, click.extraClicks);
        if (heldStack == null) {
            player.rotationYaw = yaw;
            return false;
        }

        if (player.rotationYaw != yaw) {
            this.isRotated = true;
            sendLook(player);
        }

        clickBlock(world, player, heldStack, click);
        return true;
    }

    /** Places blocks that face up or down by telling the server that the player is above or below them. */
    private boolean placeVerticalBlock(final WorldClient world, final EntityPlayerSP player, final Task task, final IBlockState blockState, final ItemStack itemStack) {
        if (!Configuration.printer.autoPosition.getValue() || this.isRepositioned || player.ridingEntity != null) {
            return false;
        }

        final Block block = blockState.getBlock();
        if (!(block instanceof BlockDispenser) && !(block instanceof BlockPistonBase)) {
            return false;
        }

        final EnumFacing facing = BlockStateHelper.<EnumFacing>getPropertyValue(blockState, "facing");
        if (facing.getAxis() != EnumFacing.Axis.Y) {
            return false;
        }

        final boolean canFall = player.capabilities.disableDamage;
        if (!canFall && player.fallDistance > 0) {
            return false;
        }

        final List<Vec3> path = VantagePoint.findPath(world, player, player.getEyeHeight(), task.realPos, facing, canFall);
        if (path == null) {
            return false;
        }

        final Vec3 start = new Vec3(player.posX, player.posY, player.posZ);
        final AxisAlignedBB boundingBox = player.getEntityBoundingBox();
        final Vec3 end = path.get(path.size() - 1);

        try {
            player.setPosition(end.xCoord, end.yCoord, end.zCoord);

            final PlacementValidator.Click click = PlacementValidator.findClick(world, player, task.realPos, blockState, itemStack);
            final ItemStack heldStack = click != null ? holdItem(player, itemStack, click.extraClicks) : null;
            if (heldStack == null) {
                return false;
            }

            this.isRepositioned = true;

            // The server doesn't let sneaking players move over edges
            syncSneaking(player, false);
            for (final Vec3 position : path) {
                sendPosition(player, position, false);
            }

            try {
                clickBlock(world, player, heldStack, click);
            } finally {
                syncSneaking(player, false);
                for (int i = path.size() - 2; i >= 0; i--) {
                    sendPosition(player, path.get(i), false);
                }
                sendPosition(player, start, player.onGround);
            }
            return true;
        } finally {
            player.posX = start.xCoord;
            player.posY = start.yCoord;
            player.posZ = start.zCoord;
            player.setEntityBoundingBox(boundingBox);
        }
    }

    private ItemStack holdItem(final EntityPlayerSP player, final ItemStack itemStack, final int extraClicks) {
        if (!swapToItem(player.inventory, itemStack)) {
            return null;
        }

        final ItemStack heldStack = player.getCurrentEquippedItem();
        if (heldStack == null || !heldStack.isItemEqual(itemStack) || heldStack.stackSize <= 0) {
            return null;
        }

        return this.minecraft.playerController.isInCreativeMode() || heldStack.stackSize > extraClicks ? heldStack : null;
    }

    private boolean isWaitingForBlockBelow(final WorldClient world, final Task task) {
        final BlockPos below = task.pos.down();
        return below.getY() >= 0 && !this.schematic.isAirBlock(below)
                && !BlockStateHelper.isSamePlacement(this.schematic.getBlockState(below), world.getBlockState(task.realPos.down()));
    }

    private void clickBlock(final WorldClient world, final EntityPlayerSP player, final ItemStack heldStack, final PlacementValidator.Click click) {
        final Vec3 hitVec = click.getHitVec();
        syncSneaking(player, true);

        for (int i = 0; i <= click.extraClicks; i++) {
            if (!Platform.get().canRightClickBlock(player, world, click.pos, click.side, hitVec)
                    || !this.minecraft.playerController.onPlayerRightClick(player, world, heldStack, click.pos, click.side, hitVec)) {
                break;
            }
            player.swingItem();
        }

        if (heldStack.stackSize == 0) {
            player.inventory.mainInventory[player.inventory.currentItem] = null;
        }
    }

    private boolean isTimedOut(final BlockPos pos) {
        final Attempt attempt = this.attempts.get(pos);
        return attempt != null && this.tick < attempt.nextTick;
    }

    private void addAttempt(final Task task) {
        Attempt attempt = this.attempts.get(task.pos);
        if (attempt == null) {
            attempt = new Attempt();
            this.attempts.put(task.pos, attempt);
        }

        // Repeaters can need multiple clicks, so only slow down after them
        final boolean isInteraction = task.action == Action.INTERACT;
        final int timeout = (isInteraction ? Configuration.printer.changeStateTimeout : Configuration.printer.timeout).getValue();
        final int failures = Math.max(0, attempt.count - (isInteraction ? 3 : 0));
        attempt.nextTick = this.tick + (Math.max(1, timeout) << Math.min(failures, MAX_TIMEOUT_DOUBLINGS));
        attempt.count++;
    }

    /** Only once the timeout is over, as the server might still undo what the client already shows. */
    private void forgetAttempts(final WorldClient world, final double centerX, final double centerY, final double centerZ, final double reachSq) {
        for (final Iterator<Map.Entry<BlockPos, Attempt>> iterator = this.attempts.entrySet().iterator(); iterator.hasNext(); ) {
            final Map.Entry<BlockPos, Attempt> entry = iterator.next();
            if (this.tick < entry.getValue().nextTick) {
                continue;
            }

            final BlockPos pos = entry.getKey();
            final double x = pos.getX() - centerX;
            final double y = pos.getY() - centerY;
            final double z = pos.getZ() - centerZ;
            final Action action = getAction(world, pos, pos.add(this.schematic.position.x, this.schematic.position.y, this.schematic.position.z));
            if (x * x + y * y + z * z > reachSq || action == Action.NONE || action == Action.SYNC) {
                iterator.remove();
            }
        }
    }

    private boolean needsMoreSnowLayers(final IBlockState blockState, final IBlockState realBlockState) {
        return blockState.getBlock() instanceof BlockSnow && blockState.getBlock() == realBlockState.getBlock()
                && realBlockState.getValue(BlockSnow.LAYERS) < blockState.getValue(BlockSnow.LAYERS);
    }

    private boolean stackSnowLayers(final WorldClient world, final EntityPlayerSP player, final BlockPos pos, final BlockPos realPos, final IBlockState blockState) {
        final ItemStack itemStack = BlockStateToItemStack.getItemStack(blockState, new MovingObjectPosition(player), this.schematic, pos, player);
        if (itemStack == null || !swapToItem(player.inventory, itemStack)) {
            return false;
        }

        final ItemStack heldStack = player.getCurrentEquippedItem();
        boolean stacked = false;
        syncSneaking(player, true);

        IBlockState realBlockState = world.getBlockState(realPos);
        while (heldStack != null && heldStack.stackSize > 0 && needsMoreSnowLayers(blockState, realBlockState)) {
            final int layers = realBlockState.getValue(BlockSnow.LAYERS);

            // The click would be sent to the server even if an entity is in the way
            final IBlockState nextBlockState = realBlockState.withProperty(BlockSnow.LAYERS, layers + 1);
            if (!world.checkNoEntityCollision(nextBlockState.getBlock().getCollisionBoundingBox(world, realPos, nextBlockState))) {
                break;
            }

            final Vec3 hitVec = new Vec3(realPos.getX() + 0.5, realPos.getY() + layers / 8.0, realPos.getZ() + 0.5);
            if (!Platform.get().canRightClickBlock(player, world, realPos, EnumFacing.UP, hitVec)
                    || !this.minecraft.playerController.onPlayerRightClick(player, world, heldStack, realPos, EnumFacing.UP, hitVec)) {
                break;
            }

            player.swingItem();
            stacked = true;

            realBlockState = world.getBlockState(realPos);
            if (realBlockState.getBlock() != blockState.getBlock() || realBlockState.getValue(BlockSnow.LAYERS) <= layers) {
                break;
            }
        }

        if (heldStack != null && heldStack.stackSize == 0) {
            player.inventory.mainInventory[player.inventory.currentItem] = null;
        }

        return stacked;
    }

    private void syncSneaking(final EntityPlayerSP player, final boolean isSneaking) {
        if (this.isServerSneaking == isSneaking) {
            return;
        }

        this.isServerSneaking = isSneaking;
        player.sendQueue.addToSendQueue(new C0BPacketEntityAction(player, isSneaking ? C0BPacketEntityAction.Action.START_SNEAKING : C0BPacketEntityAction.Action.STOP_SNEAKING));
    }

    private void sendLook(final EntityPlayerSP player) {
        player.sendQueue.addToSendQueue(new C03PacketPlayer.C05PacketPlayerLook(player.rotationYaw, player.rotationPitch, player.onGround));
    }

    private void sendPosition(final EntityPlayerSP player, final Vec3 position, final boolean isOnGround) {
        player.sendQueue.addToSendQueue(new C03PacketPlayer.C04PacketPlayerPosition(position.xCoord, position.yCoord, position.zCoord, isOnGround));
    }

    private boolean swapToItem(final InventoryPlayer inventory, final ItemStack itemStack) {
        return swapToItem(inventory, itemStack, true);
    }

    private boolean swapToItem(final InventoryPlayer inventory, final ItemStack itemStack, final boolean swapSlots) {
        final int slot = getInventorySlotWithItem(inventory, itemStack);

        if (this.minecraft.playerController.isInCreativeMode() && (slot < Constants.Inventory.InventoryOffset.HOTBAR || slot >= Constants.Inventory.InventoryOffset.HOTBAR + Constants.Inventory.Size.HOTBAR) && !Configuration.printer.swapSlots.queue.isEmpty()) {
            inventory.currentItem = getNextSlot();
            inventory.setInventorySlotContents(inventory.currentItem, itemStack.copy());
            this.minecraft.playerController.sendSlotPacket(inventory.getStackInSlot(inventory.currentItem), Constants.Inventory.SlotOffset.HOTBAR + inventory.currentItem);
            return true;
        }

        if (slot >= Constants.Inventory.InventoryOffset.HOTBAR && slot < Constants.Inventory.InventoryOffset.HOTBAR + Constants.Inventory.Size.HOTBAR) {
            inventory.currentItem = slot;
            return true;
        } else if (swapSlots && slot >= Constants.Inventory.InventoryOffset.INVENTORY && slot < Constants.Inventory.InventoryOffset.INVENTORY + Constants.Inventory.Size.INVENTORY) {
            if (swapSlots(inventory, slot)) {
                return swapToItem(inventory, itemStack, false);
            }
        }

        return false;
    }

    private int getInventorySlotWithItem(final InventoryPlayer inventory, final ItemStack itemStack) {
        for (int i = 0; i < inventory.mainInventory.length; i++) {
            ItemStack other = inventory.mainInventory[i];
            if (other != null && other.isItemEqual(itemStack)) {
                return i;
            }
        }
        return -1;
    }

    private boolean swapSlots(final InventoryPlayer inventory, final int from) {
        if (!Configuration.printer.swapSlots.queue.isEmpty()) {
            final int slot = getNextSlot();

            swapSlots(from, slot);
            return true;
        }

        return false;
    }

    private int getNextSlot() {
        final int slot = Configuration.printer.swapSlots.queue.poll() % Constants.Inventory.Size.HOTBAR;
        Configuration.printer.swapSlots.queue.offer(slot);
        return slot;
    }

    private boolean swapSlots(final int from, final int to) {
        return this.minecraft.playerController.windowClick(this.minecraft.thePlayer.inventoryContainer.windowId, from, to, 2, this.minecraft.thePlayer) == null;
    }

    private boolean stateRequiresInteract(final Class<? extends Block> clazz, final IProperty<?> property, final IBlockState target, final IBlockState real) {
        if (clazz.isAssignableFrom(real.getBlock().getClass()) && clazz.isAssignableFrom(target.getBlock().getClass())) {
            return this.arePropertiesNotEqual(property, target, real);
        }
        return false;
    }

    private <T extends Comparable<T>> boolean arePropertiesNotEqual(final IProperty<T> property, final IBlockState main, final IBlockState state) {
        final T mainVal = this.getValue(property, main), stateVal = this.getValue(property, state);
        return mainVal != null && mainVal != stateVal;
    }

    private <T extends Comparable<T>> T getValue(final IProperty<T> property, final IBlockState state) {
        T val = null;
        if (state.getProperties().containsKey(property)) {
            val = state.getValue(property);
        }
        return val;
    }

    private enum Action {
        NONE,
        SYNC,
        INTERACT,
        STACK_SNOW,
        BREAK,
        PLACE
    }

    private static final class Task extends PlacementPlanner.Candidate {
        private final BlockPos pos;
        private final BlockPos realPos;
        private final Action action;

        private Task(final BlockPos pos, final BlockPos realPos, final Action action, final BuildPhase phase, final int urgency) {
            super(pos.getX(), pos.getY(), pos.getZ(), phase.ordinal(), urgency);
            this.pos = pos;
            this.realPos = realPos;
            this.action = action;
        }
    }

    private static final class Attempt {
        private int nextTick;
        private int count;
    }
}
