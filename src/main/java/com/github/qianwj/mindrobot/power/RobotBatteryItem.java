package com.github.qianwj.mindrobot.power;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public final class RobotBatteryItem extends Item {

    public static final int LEGACY_CAPACITY = 3600;
    public static final long CAPACITY_EU = LEGACY_CAPACITY * 20L;
    private static final String ENERGY_KEY = "StoredEU";

    public RobotBatteryItem() {
        setMaxDamage(LEGACY_CAPACITY);
        setNoRepair();
    }

    public static long migrate(int oldCharge, int elapsed) {
        long remaining = Math.max(0, Math.min(LEGACY_CAPACITY, oldCharge)) * 20L;
        return Math.max(0, remaining - Math.max(0, Math.min(19, elapsed)));
    }

    public static long stored(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null && tag.hasKey(ENERGY_KEY, 99)) {
            return Math.max(0, Math.min(CAPACITY_EU, tag.getLong(ENERGY_KEY)));
        }
        return migrate(LEGACY_CAPACITY - stack.getItemDamage(), tag == null ? 0 : tag.getInteger("Elapsed"));
    }

    public static ItemStack store(ItemStack stack, long energy) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setLong(ENERGY_KEY, Math.max(0, Math.min(CAPACITY_EU, energy)));
        tag.removeTag("Elapsed");
        stack.setItemDamage(0);
        return stack;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return stored(stack) < CAPACITY_EU;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return 1.0 - (double) stored(stack) / CAPACITY_EU;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public void addInformation(ItemStack stack, EntityPlayer player, List description, boolean advanced) {
        description.add(StatCollector.translateToLocalFormatted("mindrobot.power.cell", stored(stack), CAPACITY_EU));
    }
}
