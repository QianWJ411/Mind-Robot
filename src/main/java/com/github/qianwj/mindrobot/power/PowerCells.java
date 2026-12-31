package com.github.qianwj.mindrobot.power;

import net.minecraft.item.ItemStack;

import com.github.qianwj.mindrobot.assembly.Parts;

import cpw.mods.fml.common.Loader;

public final class PowerCells {

    public static final int MAX_CELLS = 16;
    public static final int LV = 1;
    public static final int LV_VOLTAGE = 32;
    public static final int DEFAULT_RF_RATIO = 20;
    public static final int QUANTA_PER_EU = 100;
    public static final long UNLIMITED = Long.MAX_VALUE;
    public static final Rating DUAL = new Rating(-1, LV_VOLTAGE, 2);

    private PowerCells() {}

    public static final class Rating {

        public final int tier;
        public final long voltage;
        public final int slots;

        Rating(int tier, long voltage, int slots) {
            this.tier = tier;
            this.voltage = voltage;
            this.slots = slots;
        }

        public boolean isBuffered() {
            return tier >= 0;
        }
    }

    public static boolean hasGregTech() {
        return Loader.isModLoaded("gregtech");
    }

    public static Rating buffer(ItemStack stack) {
        Rating candidate = recognizedBuffer(stack);
        return candidate != null && candidate.slots > 1 ? candidate : null;
    }

    public static boolean isLegacySingleBuffer(ItemStack stack) {
        Rating candidate = recognizedBuffer(stack);
        return candidate != null && candidate.slots == 1;
    }

    private static Rating recognizedBuffer(ItemStack stack) {
        return stack != null && hasGregTech() ? GregTechPower.buffer(stack) : null;
    }

    public static Rating rating(ItemStack buffer) {
        if (buffer == null) return DUAL;
        Rating candidate = recognizedBuffer(buffer);
        return candidate != null && candidate.slots == 1 ? DUAL : candidate;
    }

    public static boolean accepts(Rating rating, int index, ItemStack stack) {
        if (rating == null || index < 0 || index >= rating.slots) return false;
        int tier = tier(stack);
        return voltage(tier) > 0 && (!rating.isBuffered() || tier == rating.tier);
    }

    public static long voltage(int tier) {
        if (hasGregTech()) return GregTechPower.voltage(tier);
        // IC2 uses the same voltage steps through its supported tiers.
        return tier >= 0 && tier <= 14 ? 8L << (2 * tier) : 0;
    }

    public static int tier(ItemStack stack) {
        if (stack == null) return -1;
        if (stack.getItem() == Parts.BATTERY || stack.getItem() == Parts.CREATIVE_BATTERY) return LV;
        return Loader.isModLoaded("IC2") ? IndustrialPower.tier(stack) : -1;
    }

    public static long capacity(ItemStack stack) {
        if (tier(stack) < 0) return 0;
        if (stack.getItem() == Parts.CREATIVE_BATTERY) return UNLIMITED;
        return stack.getItem() == Parts.BATTERY ? RobotBatteryItem.CAPACITY_EU : IndustrialPower.capacity(stack);
    }

    public static long stored(ItemStack stack) {
        if (tier(stack) < 0) return 0;
        if (stack.getItem() == Parts.CREATIVE_BATTERY) return UNLIMITED;
        return stack.getItem() == Parts.BATTERY ? RobotBatteryItem.stored(stack) : IndustrialPower.stored(stack);
    }

    static long transferLimit(ItemStack stack) {
        return stack.getItem() == Parts.BATTERY || stack.getItem() == Parts.CREATIVE_BATTERY ? LV_VOLTAGE
            : IndustrialPower.transferLimit(stack);
    }

    public static long chargeFromBench(ItemStack stack, long eu) {
        int tier = tier(stack);
        if (hasGregTech()) eu = Math.min(eu, chargeLimit(stack));
        return charge(stack, eu, tier, false);
    }

    public static long chargeLimit(ItemStack stack) {
        int tier = tier(stack);
        if (tier < 0 || stack.getItem() == Parts.CREATIVE_BATTERY) return 0;
        return Math.min(voltage(tier), transferLimit(stack));
    }

    public static long charge(ItemStack stack, long eu, int tier, boolean simulate) {
        if (eu <= 0 || tier < 0 || tier(stack) != tier) return 0;
        if (stack.getItem() == Parts.CREATIVE_BATTERY) return 0;
        if (stack.getItem() != Parts.BATTERY) return IndustrialPower.charge(stack, eu, tier, simulate);
        long before = RobotBatteryItem.stored(stack);
        long accepted = Math.min(Math.min(eu, LV_VOLTAGE), RobotBatteryItem.CAPACITY_EU - before);
        if (!simulate && accepted > 0) RobotBatteryItem.store(stack, before + accepted);
        return accepted;
    }

    static long discharge(ItemStack stack, long eu, int tier, boolean simulate) {
        if (eu <= 0 || tier < 0 || tier(stack) != tier) return 0;
        if (stack.getItem() == Parts.CREATIVE_BATTERY) return Math.min(eu, LV_VOLTAGE);
        if (stack.getItem() != Parts.BATTERY) return IndustrialPower.discharge(stack, eu, tier, simulate);
        long before = RobotBatteryItem.stored(stack);
        long accepted = Math.min(Math.min(eu, LV_VOLTAGE), before);
        if (!simulate && accepted > 0) RobotBatteryItem.store(stack, before - accepted);
        return accepted;
    }

    public static int euPerHundredRf() {
        return hasGregTech() ? GregTechPower.euPerHundredRf() : DEFAULT_RF_RATIO;
    }

    static long saturatedAdd(long a, long b) {
        return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }
}
