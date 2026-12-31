package com.github.qianwj.mindrobot.power;

import java.util.Arrays;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.github.qianwj.mindrobot.assembly.Parts;

public final class RobotPower {

    private final ItemStack buffer;
    private final PowerCells.Rating rating;
    private final ItemStack[] cells = new ItemStack[PowerCells.MAX_CELLS];
    private final long[] extracted = new long[PowerCells.MAX_CELLS];
    private long tick = Long.MIN_VALUE;
    private int nextCell;
    private long storedEu;
    private long capacityEu;

    public RobotPower(ItemStack buffer, ItemStack[] cells) {
        this.buffer = copy(buffer);
        for (int i = 0; i < this.cells.length; i++) {
            this.cells[i] = i < cells.length ? copy(cells[i]) : null;
        }
        this.rating = PowerCells.rating(this.buffer);
        refresh();
    }

    private static ItemStack copy(ItemStack value) {
        return value == null ? null : value.copy();
    }

    public ItemStack bufferStack() {
        return copy(buffer);
    }

    public ItemStack cell(int index) {
        return copy(cells[index]);
    }

    public int cellSlots() {
        return rating == null ? 0 : rating.slots;
    }

    public boolean acceptsCell(int index, ItemStack stack) {
        return stack != null && stack.stackSize == 1 && PowerCells.accepts(rating, index, stack);
    }

    public boolean canReplaceCell(int index, ItemStack stack) {
        if (index < 0 || index >= cellSlots() || stack != null && !acceptsCell(index, stack)) return false;
        if (cells[index] == null) return stack != null;
        if (PowerCells.stored(cells[index]) == 0) return true;
        for (int i = 0; i < cellSlots(); ++i) {
            if (i != index && acceptsCell(i, cells[i]) && PowerCells.stored(cells[i]) > 0) return true;
        }
        return false;
    }

    public boolean replaceCell(int index, ItemStack stack, long now) {
        if (!canReplaceCell(index, stack)) return false;
        beginTick(now);
        cells[index] = copy(stack);
        refresh();
        return true;
    }

    public long stored() {
        return storedEu;
    }

    public long capacity() {
        return capacityEu;
    }

    public long voltage() {
        if (rating == null || capacityEu == 0) return 0;
        if (rating.isBuffered()) return rating.voltage;
        long highest = 0;
        for (int i = 0; i < cellSlots(); ++i) {
            if (acceptsCell(i, cells[i])) highest = Math.max(highest, PowerCells.voltage(PowerCells.tier(cells[i])));
        }
        return highest;
    }

    private void refresh() {
        storedEu = 0;
        capacityEu = 0;
        if (rating == null) return;
        for (int i = 0; i < rating.slots; i++) {
            ItemStack cell = cells[i];
            if (!acceptsCell(i, cell)) continue;
            storedEu = PowerCells.saturatedAdd(storedEu, PowerCells.stored(cell));
            capacityEu = PowerCells.saturatedAdd(capacityEu, PowerCells.capacity(cell));
        }
    }

    public boolean extract(long amount, long now, boolean simulate) {
        if (amount <= 0 || storedEu < amount) return false;
        if (rating == null) return false;
        beginTick(now);
        long remaining = amount;
        long[] plan = new long[rating.slots];
        int last = nextCell;
        for (int offset = 0; offset < rating.slots && remaining > 0; offset++) {
            int i = (nextCell + offset) % rating.slots;
            if (!acceptsCell(i, cells[i])) continue;
            int tier = PowerCells.tier(cells[i]);
            long perTick = Math.min(PowerCells.voltage(tier), PowerCells.transferLimit(cells[i]));
            long requested = Math.min(remaining, perTick - extracted[i]);
            long accepted = PowerCells.discharge(cells[i], requested, tier, true);
            plan[i] = accepted;
            remaining -= accepted;
            if (accepted > 0) last = i;
        }
        if (remaining > 0) return false;
        if (!simulate) {
            for (int i = 0; i < plan.length; i++) {
                if (plan[i] > 0) {
                    extracted[i] += PowerCells.discharge(cells[i], plan[i], PowerCells.tier(cells[i]), false);
                }
            }
            nextCell = (last + 1) % rating.slots;
            refresh();
        }
        return true;
    }

    private void beginTick(long now) {
        if (tick != now) {
            tick = now;
            Arrays.fill(extracted, 0);
        }
    }

    public void save(NBTTagCompound tag) {
        if (buffer != null) tag.setTag("Buffer", buffer.writeToNBT(new NBTTagCompound()));
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] != null) tag.setTag("Cell" + i, cells[i].writeToNBT(new NBTTagCompound()));
        }
    }

    public static RobotPower load(NBTTagCompound tag) {
        ItemStack[] cells = new ItemStack[PowerCells.MAX_CELLS];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Cell" + i));
        }
        return new RobotPower(ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Buffer")), cells);
    }

    public static RobotPower migrate(int legacyCharge, int elapsed) {
        ItemStack[] cells = new ItemStack[PowerCells.MAX_CELLS];
        cells[0] = RobotBatteryItem
            .store(new ItemStack(Parts.BATTERY), RobotBatteryItem.migrate(legacyCharge, elapsed));
        return new RobotPower(null, cells);
    }
}
