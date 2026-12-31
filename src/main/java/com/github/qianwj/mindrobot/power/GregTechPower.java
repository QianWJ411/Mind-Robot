package com.github.qianwj.mindrobot.power;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import gregtech.api.GregTechAPI;
import gregtech.api.enums.GTValues;
import gregtech.api.items.MetaBaseItem;

final class GregTechPower {

    private static final String BUFFER_CLASS = "gregtech.api.metatileentity.implementations.MTEBasicBatteryBuffer";
    private static final String OLD_BUFFER_CLASS = "gregtech.api.metatileentity.implementations.GT_MetaTileEntity_BasicBatteryBuffer";

    private GregTechPower() {}

    static PowerCells.Rating buffer(ItemStack stack) {
        if (stack == null || GregTechAPI.sBlockMachines == null
            || stack.getItem() != Item.getItemFromBlock(GregTechAPI.sBlockMachines)) return null;

        int id = stack.getItemDamage();
        Object[] registry = GregTechAPI.METATILEENTITIES;
        if (id < 0 || id >= registry.length || !(registry[id] instanceof IInventory)) return null;
        IInventory machine = (IInventory) registry[id];
        // The upstream class was renamed. Recognize both generations without linking their UI dependencies.
        for (Class<?> type = machine.getClass(); type != null; type = type.getSuperclass()) {
            if (!BUFFER_CLASS.equals(type.getName()) && !OLD_BUFFER_CLASS.equals(type.getName())) continue;
            try {
                int tier = type.getField("mTier")
                    .getByte(machine);
                int slots = machine.getSizeInventory();
                if (tier >= 0 && tier < GTValues.V.length && slots > 0 && slots <= PowerCells.MAX_CELLS) {
                    return new PowerCells.Rating(tier, GTValues.V[tier], slots);
                }
            } catch (ReflectiveOperationException ignored) {
                // This build of GT cannot provide the buffer's rating. Leave it unrecognized.
            }
            return null;
        }
        return null;
    }

    static long voltage(int tier) {
        return tier >= 0 && tier < GTValues.V.length ? GTValues.V[tier] : 0;
    }

    static int euPerHundredRf() {
        return Math.max(0, GregTechAPI.mRFtoEU);
    }

    static boolean isBattery(ItemStack stack) {
        if (!(stack.getItem() instanceof MetaBaseItem)) return true;
        Long[] stats = ((MetaBaseItem) stack.getItem()).getElectricStats(stack);
        // GT mode -3 denotes a rechargeable energy provider. Mode -2 is discharge-only.
        return stats != null && stats[0] > 0 && stats[3] == -3;
    }

    static long capacity(ItemStack stack) {
        if (!(stack.getItem() instanceof MetaBaseItem)) return -1;
        Long[] stats = ((MetaBaseItem) stack.getItem()).getElectricStats(stack);
        return stats == null ? 0 : stats[0];
    }

    static long stored(ItemStack stack) {
        if (!(stack.getItem() instanceof MetaBaseItem)) return -1;
        return Math.max(0, Math.min(capacity(stack), ((MetaBaseItem) stack.getItem()).getRealCharge(stack)));
    }
}
