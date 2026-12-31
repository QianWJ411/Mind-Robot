package com.github.qianwj.mindrobot.power;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

public final class GeneratorContainer extends Container {

    public static final int GUI_ID = 1;
    private static final int FIRST_PLAYER_SLOT = 2;
    private static final int FIRST_HOTBAR_SLOT = FIRST_PLAYER_SLOT + 27;
    private static final int SLOT_COUNT = FIRST_HOTBAR_SLOT + 9;

    private final FuelGeneratorPower generator;
    private int energy;
    private int output;
    private int fuelSeconds;

    public GeneratorContainer(EntityPlayer player, FuelGeneratorPower generator) {
        this.generator = generator;
        addSlotToContainer(new Slot(generator, FuelGeneratorPower.FUEL, 16, 53));
        addSlotToContainer(new Slot(generator, FuelGeneratorPower.RETURN, 47, 53) {

            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(player.inventory, 9 + row * 9 + col, 8 + col * 18, 106 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(player.inventory, col, 8 + col * 18, 164));
        }
    }

    public int energy() {
        return energy;
    }

    public int production() {
        return output;
    }

    public int fuelSeconds() {
        return fuelSeconds;
    }

    @Override
    public void addCraftingToCrafters(ICrafting listener) {
        super.addCraftingToCrafters(listener);
        listener.sendProgressBarUpdate(this, 0, generator.storedEU());
        listener.sendProgressBarUpdate(this, 1, generator.production());
        listener.sendProgressBarUpdate(this, 2, currentFuelSeconds());
    }

    private int currentFuelSeconds() {
        return (int) Math.min(Short.MAX_VALUE, (generator.burnTicks() + 19L) / 20);
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        int stored = generator.storedEU();
        int generated = generator.production();
        int seconds = currentFuelSeconds();
        for (Object value : crafters) {
            ICrafting listener = (ICrafting) value;
            if (stored != energy) listener.sendProgressBarUpdate(this, 0, stored);
            if (generated != output) listener.sendProgressBarUpdate(this, 1, generated);
            if (seconds != fuelSeconds) listener.sendProgressBarUpdate(this, 2, seconds);
        }
        energy = stored;
        output = generated;
        fuelSeconds = seconds;
    }

    @Override
    public void updateProgressBar(int id, int value) {
        if (id == 0) energy = value;
        else if (id == 1) output = value;
        else if (id == 2) fuelSeconds = value;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return generator.isUseableByPlayer(player);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 0 || index >= SLOT_COUNT) return null;
        Slot slot = getSlot(index);
        if (!slot.getHasStack()) return null;
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        if (index < FIRST_PLAYER_SLOT) {
            if (!mergeItemStack(stack, FIRST_PLAYER_SLOT, SLOT_COUNT, true)) return null;
        } else if (generator.isItemValidForSlot(FuelGeneratorPower.FUEL, stack)) {
            if (!mergeItemStack(stack, FuelGeneratorPower.FUEL, FuelGeneratorPower.FUEL + 1, false)) return null;
        } else if (index < FIRST_HOTBAR_SLOT) {
            if (!mergeItemStack(stack, FIRST_HOTBAR_SLOT, SLOT_COUNT, false)) return null;
        } else if (!mergeItemStack(stack, FIRST_PLAYER_SLOT, FIRST_HOTBAR_SLOT, false)) return null;
        if (stack.stackSize == 0) slot.putStack(null);
        else slot.onSlotChanged();
        if (stack.stackSize == original.stackSize) return null;
        slot.onPickupFromSlot(player, stack);
        return original;
    }
}
