package com.github.qianwj.mindrobot.power;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityFurnace;

public final class FuelGeneratorPower extends GeneratorPower implements IInventory {

    public static final int EU_PER_TICK = 16;
    static final int FUEL = 0;
    static final int RETURN = 1;

    private final InventoryBasic contents = new InventoryBasic("tile.mindrobot.fuel_generator.name", false, 2) {

        @Override
        public void markDirty() {
            FuelGeneratorPower.this.markDirty();
        }
    };
    private int burnTicks;

    public int burnTicks() {
        return burnTicks;
    }

    @Override
    protected int generate(int room) {
        int perTick = EU_PER_TICK * PowerCells.QUANTA_PER_EU;
        if (room < perTick || (burnTicks == 0 && !igniteFuel())) return 0;
        burnTicks--;
        markDirty();
        return perTick;
    }

    private boolean igniteFuel() {
        ItemStack stack = contents.getStackInSlot(FUEL);
        int time = TileEntityFurnace.getItemBurnTime(stack);
        if (time <= 0) return false;
        ItemStack remainder = stack.getItem()
            .getContainerItem(stack);
        if (remainder != null) {
            ItemStack previous = contents.getStackInSlot(RETURN);
            int space = Math.min(remainder.getMaxStackSize(), getInventoryStackLimit());
            if (previous != null) {
                if (!previous.isItemEqual(remainder) || !ItemStack.areItemStackTagsEqual(previous, remainder))
                    return false;
                space -= previous.stackSize;
            }
            if (remainder.stackSize > space) return false;
            if (previous == null) contents.setInventorySlotContents(RETURN, remainder.copy());
            else previous.stackSize += remainder.stackSize;
        }
        contents.decrStackSize(FUEL, 1);
        burnTicks = time;
        return true;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        burnTicks = Math.max(0, tag.getInteger("BurnTicks"));
        for (int slot = 0; slot < getSizeInventory(); slot++) {
            ItemStack stack = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Slot" + slot));
            contents.setInventorySlotContents(slot, stack);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("BurnTicks", burnTicks);
        for (int slot = 0; slot < getSizeInventory(); slot++) {
            ItemStack stack = contents.getStackInSlot(slot);
            if (stack != null) tag.setTag("Slot" + slot, stack.writeToNBT(new NBTTagCompound()));
        }
    }

    @Override
    public int getSizeInventory() {
        return contents.getSizeInventory();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return contents.getStackInSlot(slot);
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        return contents.decrStackSize(slot, count);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return contents.getStackInSlotOnClosing(slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        contents.setInventorySlotContents(slot, stack);
    }

    @Override
    public String getInventoryName() {
        return contents.getInventoryName();
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return contents.getInventoryStackLimit();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return worldObj != null && player.worldObj == worldObj
            && worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
            && player.getDistanceSq(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5) <= 64;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == FUEL && TileEntityFurnace.isItemFuel(stack);
    }
}
