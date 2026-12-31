package com.github.qianwj.mindrobot.assembly;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import com.github.qianwj.mindrobot.channel.BrainChip;
import com.github.qianwj.mindrobot.channel.ChannelService;
import com.github.qianwj.mindrobot.control.RobotControl;
import com.github.qianwj.mindrobot.entity.EntityRobot;
import com.github.qianwj.mindrobot.power.PowerCells;
import com.github.qianwj.mindrobot.power.RobotPower;

public final class AssemblyContainer extends Container {

    public static final int DEPLOY = 0;
    public static final int DOCK = 1;
    public static final int FRAME = 0;
    public static final int BATTERY = 1;
    public static final int LEGS = 2;
    public static final int LEFT = 3;
    public static final int RIGHT = 4;
    public static final int BUFFER = 5;
    // Packed robots store their parts by slot number. Keep the original battery indices.
    public static final int CHIP = BUFFER + PowerCells.MAX_CELLS;
    public static final int SHELL = CHIP + 1;
    public static final int SIZE = SHELL + 1;
    private final InventoryBasic parts = new InventoryBasic("mindrobot.assembly", false, SIZE);
    private final EntityPlayer operator;
    private final AssemblyPower charger;
    private final World world;
    private final int x, y, z;
    private int nextCharge;

    public AssemblyContainer(EntityPlayer player, World world, int x, int y, int z) {
        this.operator = player;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        TileEntity tile = world.getTileEntity(x, y, z);
        charger = !world.isRemote && tile instanceof AssemblyPower ? (AssemblyPower) tile : null;
        if (charger != null && !charger.isOccupied()) charger.open(this);
        for (int i = 0; i < SIZE; ++i) {
            addSlotToContainer(new PartSlot(i));
        }
        for (int i = 0; i < 36; ++i) {
            int row = i / 9;
            addSlotToContainer(
                new Slot(player.inventory, (i + 9) % 36, 26 + (i % 9) * 18, 140 + 18 * row + (row == 3 ? 4 : 0)));
        }
    }

    public static int cellSlot(int index) {
        return index == 0 ? BATTERY : BUFFER + index;
    }

    private static int cellIndex(int slot) {
        return slot == BATTERY ? 0 : slot > BUFFER && slot < CHIP ? slot - BUFFER : -1;
    }

    public static int slotX(int slot) {
        int i = cellIndex(slot);
        if (i >= 0) return 26 + (i % 8) * 20;
        if (slot == FRAME) return 15;
        if (slot == SHELL) return 43;
        if (slot == CHIP) return 71;
        if (slot == BUFFER) return 99;
        return 127 + 28 * (slot - LEGS);
    }

    private static int slotY(int slot) {
        int i = cellIndex(slot);
        return i < 0 ? 33 : 54 + 19 * (i / 8);
    }

    public PowerCells.Rating rating() {
        return PowerCells.rating(parts.getStackInSlot(BUFFER));
    }

    boolean isOpen() {
        return operator.openContainer == this && canInteractWith(operator);
    }

    long chargeRate() {
        if (!PowerCells.hasGregTech()) return PowerCells.LV_VOLTAGE;
        PowerCells.Rating rating = rating();
        if (rating == null) return 0;
        long rate = 0;
        for (int i = 0; i < rating.slots; ++i) {
            ItemStack cell = parts.getStackInSlot(cellSlot(i));
            if (PowerCells.accepts(rating, i, cell) && cell.stackSize == 1) rate += PowerCells.chargeLimit(cell);
        }
        return rate;
    }

    long chargeCells(long available) {
        if (!isOpen() || RobotControl.INSTANCE.isDriving(operator)) return 0;
        PowerCells.Rating rating = rating();
        if (rating == null) return 0;
        long remaining = available;
        int last = nextCharge;
        for (int offset = 0; offset < rating.slots && remaining > 0; ++offset) {
            int i = (nextCharge + offset) % rating.slots;
            ItemStack cell = parts.getStackInSlot(cellSlot(i));
            if (PowerCells.accepts(rating, i, cell) && cell.stackSize == 1) {
                long accepted = PowerCells.chargeFromBench(cell, remaining);
                if (accepted > 0) last = i + 1;
                remaining -= accepted;
            }
        }
        nextCharge = last;
        return available - remaining;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return player == operator && player.worldObj == world
            && player.isEntityAlive()
            && world.getBlock(x, y, z) == Parts.BENCH
            && player.getDistanceSq(x + 0.5, y + 0.5, z + 0.5) <= 64;
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int action) {
        if (world.isRemote || !canInteractWith(player) || RobotControl.INSTANCE.isDriving(player)) {
            return false;
        }
        if (action == DEPLOY) {
            deploy(player);
        } else if (action == DOCK && isPacked(parts.getStackInSlot(FRAME))) {
            unpack(player);
        } else if (action == DOCK) {
            EntityRobot robot = nearest(player);
            if (robot == null) {
                message(player, "nearby");
            } else {
                dock(player, robot);
            }
        } else {
            return false;
        }
        detectAndSendChanges();
        return true;
    }

    private void deploy(EntityPlayer player) {
        ItemStack frame = parts.getStackInSlot(FRAME);
        if (frame == null || frame.getItem() != Parts.FRAME || frame.stackSize != 1) {
            message(player, "required");
            return;
        }
        ItemStack shell = parts.getStackInSlot(SHELL);
        if (RobotShell.remaining(shell) <= 0) {
            message(player, "shell");
            return;
        }
        ItemStack chip = parts.getStackInSlot(CHIP);
        if (BrainChip.id(chip)
            .isEmpty()) {
            message(player, "chip");
            return;
        }
        if (!ChannelService.canDeploy(player, chip)) {
            message(player, "unavailable");
            return;
        }
        ItemStack[] input = new ItemStack[SIZE];
        for (int i = 0; i < SIZE; ++i) input[i] = parts.getStackInSlot(i);
        if (!validConfiguration(input)) {
            message(player, "voltage");
            return;
        }
        ItemStack[] cells = new ItemStack[PowerCells.MAX_CELLS];
        for (int i = 0; i < cells.length; ++i) cells[i] = input[cellSlot(i)];
        RobotPower power = new RobotPower(input[BUFFER], cells);
        if (power.stored() < 1) {
            message(player, "no_power");
            return;
        }
        EntityRobot robot = new EntityRobot(world);
        robot.setPositionAndRotation(x + 0.5, y + 1, z + 0.5, player.rotationYaw, 0);
        if (!world.checkNoEntityCollision(robot.boundingBox)
            || !world.getCollidingBoundingBoxes(robot, robot.boundingBox)
                .isEmpty()
            || world.isAnyLiquid(robot.boundingBox)) {
            message(player, "space");
            return;
        }
        robot.assemble(player, frame, shell, power, input[LEGS], input[LEFT], input[RIGHT], chip);
        if (!ChannelService.canUseFrame(robot)) {
            message(player, "unavailable");
            return;
        }
        if (!robot.reserveChunk()) {
            message(player, "ticket");
            return;
        }
        if (!world.spawnEntityInWorld(robot)) {
            robot.setDead();
            message(player, "space");
            return;
        }
        if (!ChannelService.deployed(player, robot)) {
            robot.setDead();
            message(player, "unavailable");
            return;
        }
        for (int i = 0; i < SIZE; i++) {
            parts.setInventorySlotContents(i, null);
        }
        // A replacement shell may already have occupied the slot when a legacy frame was inserted.
        parts.setInventorySlotContents(SHELL, RobotShell.extractLegacy(frame));
        message(player, "deployed");
    }

    private EntityRobot nearest(EntityPlayer player) {
        EntityRobot result = null;
        double distance = Double.MAX_VALUE;
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1)
            .expand(3, 3, 3);
        for (Object entity : world.getEntitiesWithinAABB(EntityRobot.class, area)) {
            EntityRobot robot = (EntityRobot) entity;
            double d = robot.getDistanceSq(x + 0.5, y + 1, z + 0.5);
            if (d <= 9 && d < distance
                && robot.isEntityAlive()
                && robot.belongsTo(player)
                && !RobotControl.INSTANCE.inUse(robot)) {
                result = robot;
                distance = d;
            }
        }
        return result;
    }

    private void dock(EntityPlayer player, EntityRobot robot) {
        for (int i = 0; i < SIZE; ++i) {
            if (parts.getStackInSlot(i) != null) {
                message(player, "empty");
                return;
            }
        }
        ItemStack[] removed = robot.disassemble();
        for (int i = 0; i < SIZE; ++i) {
            parts.setInventorySlotContents(i, removed[i]);
        }
        message(player, "docked");
    }

    private static boolean isPacked(ItemStack stack) {
        return stack != null && stack.getItem() == Parts.PACKED_ROBOT;
    }

    private void unpack(EntityPlayer player) {
        ItemStack packed = parts.getStackInSlot(FRAME);
        for (int i = 1; i < SIZE; ++i) {
            if (parts.getStackInSlot(i) != null) {
                message(player, "empty");
                return;
            }
        }
        if (!packed.hasTagCompound()) return;
        ItemStack[] restored = new ItemStack[SIZE];
        for (int i = 0; i < SIZE; ++i) {
            restored[i] = ItemStack.loadItemStackFromNBT(
                packed.getTagCompound()
                    .getCompoundTag("Part" + i));
        }
        ItemStack oldBuffer = PowerCells.isLegacySingleBuffer(restored[BUFFER]) ? restored[BUFFER] : null;
        if (oldBuffer != null) restored[BUFFER] = null;
        if (restored[FRAME] == null || isPacked(restored[FRAME]) || !validConfiguration(restored)) {
            message(player, "voltage");
            return;
        }
        // ItemStack.loadItemStackFromNBT shares the packed item's nested tag until unpack succeeds.
        if (restored[SHELL] == null) restored[SHELL] = RobotShell.extractLegacy(restored[FRAME]);
        for (int i = 0; i < SIZE; ++i) parts.setInventorySlotContents(i, restored[i]);
        if (oldBuffer != null && !player.inventory.addItemStackToInventory(oldBuffer)) {
            player.dropPlayerItemWithRandomChoice(oldBuffer, false);
        }
        message(player, "docked");
    }

    private static boolean validConfiguration(ItemStack[] stacks) {
        PowerCells.Rating rating = PowerCells.rating(stacks[BUFFER]);
        if (rating == null) return false;
        for (int i = 0; i < SIZE; ++i) {
            ItemStack stack = stacks[i];
            if (stack != null && (stack.stackSize != 1 || !matchesSlot(i, stack, rating))) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesSlot(int index, ItemStack stack, PowerCells.Rating rating) {
        Item item = stack.getItem();
        switch (index) {
            case FRAME:
                return item == Parts.FRAME || item == Parts.PACKED_ROBOT;
            case CHIP:
                return item == Parts.CHIP;
            case SHELL:
                return item == Parts.SHELL;
            case BUFFER:
                return PowerCells.buffer(stack) != null;
            case LEGS:
                return item == Parts.THRUSTER;
            case LEFT:
            case RIGHT:
                return Parts.isHand(item);
            default:
                return PowerCells.accepts(rating, cellIndex(index), stack);
        }
    }

    private static void message(EntityPlayer player, String key) {
        player.addChatMessage(new ChatComponentTranslation("mindrobot.bench." + key));
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (!world.isRemote) {
            if (charger != null) charger.close(this);
            for (int i = 0; i < SIZE; ++i) {
                ItemStack stack = parts.getStackInSlotOnClosing(i);
                if (stack != null && !player.inventory.addItemStackToInventory(stack)) {
                    player.dropPlayerItemWithRandomChoice(stack, false);
                }
            }
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = getSlot(index);
        if (!slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        if (index < SIZE ? !mergeItemStack(stack, SIZE, inventorySlots.size(), true) : !insertPart(stack)) {
            return null;
        }
        if (stack.stackSize == 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        slot.onPickupFromSlot(player, stack);
        return copy;
    }

    private boolean insertPart(ItemStack stack) {
        // 1.7.10's mergeItemStack does not check slot filters.
        for (int i = 0; i < SIZE; ++i) {
            Slot slot = getSlot(i);
            if (!slot.getHasStack() && slot.isItemValid(stack)) {
                slot.putStack(stack.splitStack(1));
                return true;
            }
        }
        return false;
    }

    private final class PartSlot extends Slot {

        private final int index;

        PartSlot(int index) {
            super(parts, index, slotX(index), slotY(index));
            this.index = index;
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }

        @Override
        public void putStack(ItemStack stack) {
            // Predict both slots on the client, just like an ordinary shift-click.
            if (index == FRAME && parts.getStackInSlot(SHELL) == null) {
                ItemStack legacy = RobotShell.extractLegacy(stack);
                if (legacy != null) parts.setInventorySlotContents(SHELL, legacy);
            }
            super.putStack(stack);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return matchesSlot(index, stack, rating());
        }

        @Override
        public boolean func_111238_b() {
            PowerCells.Rating rating = rating();
            int cell = cellIndex(index);
            return getHasStack()
                || (index != BUFFER || PowerCells.hasGregTech()) && (cell < 1 || rating != null && cell < rating.slots);
        }
    }
}
