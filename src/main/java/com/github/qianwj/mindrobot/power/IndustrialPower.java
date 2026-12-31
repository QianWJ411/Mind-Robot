package com.github.qianwj.mindrobot.power;

import net.minecraft.item.ItemStack;

import ic2.api.item.ElectricItem;
import ic2.api.item.IElectricItem;

final class IndustrialPower {

    private IndustrialPower() {}

    static int tier(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof IElectricItem)) return -1;
        IElectricItem item = (IElectricItem) stack.getItem();
        if (PowerCells.hasGregTech() && !GregTechPower.isBattery(stack)) return -1;
        if (!item.canProvideEnergy(stack) || item.getMaxCharge(stack) < 1
            || !Double.isFinite(item.getMaxCharge(stack))
            || item.getTransferLimit(stack) < 1) return -1;
        // Keep only energy providers that have a rechargeable item form.
        if (item.getChargedItem(stack) == null || item.getEmptyItem(stack) == null) return -1;
        return item.getTier(stack);
    }

    static long capacity(ItemStack stack) {
        long exact = PowerCells.hasGregTech() ? GregTechPower.capacity(stack) : -1;
        if (exact >= 0) return exact;
        return (long) ((IElectricItem) stack.getItem()).getMaxCharge(stack);
    }

    static long transferLimit(ItemStack stack) {
        return (long) ((IElectricItem) stack.getItem()).getTransferLimit(stack);
    }

    static long stored(ItemStack stack) {
        long exact = PowerCells.hasGregTech() ? GregTechPower.stored(stack) : -1;
        if (exact >= 0) return exact;
        return ElectricItem.manager == null ? 0
            : Math.min(capacity(stack), Math.max(0, (long) ElectricItem.manager.getCharge(stack)));
    }

    static long charge(ItemStack stack, long eu, int tier, boolean simulate) {
        if (ElectricItem.manager == null) return 0;
        long accepted = wholeEu(ElectricItem.manager.charge(stack, eu, tier, false, true), eu);
        return simulate || accepted == 0 ? accepted
            : wholeEu(ElectricItem.manager.charge(stack, accepted, tier, false, false), accepted);
    }

    static long discharge(ItemStack stack, long eu, int tier, boolean simulate) {
        if (ElectricItem.manager == null) return 0;
        long accepted = wholeEu(ElectricItem.manager.discharge(stack, eu, tier, false, true, true), eu);
        return simulate || accepted == 0 ? accepted
            : wholeEu(ElectricItem.manager.discharge(stack, accepted, tier, false, true, false), accepted);
    }

    private static long wholeEu(double transferred, long requested) {
        // Indivisible EU accounting also tolerates tiny floating-point errors from IC2 items.
        return Math.min(requested, Math.max(0, (long) Math.floor(transferred + 1e-7)));
    }
}
