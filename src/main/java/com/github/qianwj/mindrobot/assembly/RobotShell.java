package com.github.qianwj.mindrobot.assembly;

import java.text.DecimalFormat;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public final class RobotShell extends Item {

    public static final int MAX = 20;
    private static final String EXACT = "ShellDurability";
    private static final String LEGACY = "Integrity";

    public RobotShell() {
        setMaxDamage(MAX);
        setNoRepair();
    }

    private static float clamp(float value) {
        return Float.isFinite(value) ? MathHelper.clamp_float(value, 0, MAX) : 0;
    }

    public static float remaining(ItemStack stack) {
        if (stack == null || stack.getItem() != Parts.SHELL || stack.stackSize != 1) return 0;
        float points = clamp(MAX - stack.getItemDamage());
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasKey(EXACT, 99) ? Math.min(points, clamp(tag.getFloat(EXACT))) : points;
    }

    // Vanilla item damage is integral. Keep the exact health for fractional hits and old saves.
    public static void setRemaining(ItemStack stack, float value) {
        float points = clamp(value);
        int displayed = MathHelper.ceiling_float_int(points);
        stack.setItemDamage(MAX - displayed);
        if (points != displayed) {
            if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
            stack.getTagCompound()
                .setFloat(EXACT, points);
        } else if (stack.hasTagCompound()) {
            stack.getTagCompound()
                .removeTag(EXACT);
        }
    }

    public static ItemStack legacy(float health) {
        ItemStack shell = new ItemStack(Parts.SHELL);
        setRemaining(shell, health);
        return shell;
    }

    public static ItemStack fromEntityNBT(NBTTagCompound tag) {
        if (tag.hasKey("Shell", 10)) {
            ItemStack saved = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Shell"));
            // Forge 1.7.10 shares the nested item tag with the input compound.
            if (saved != null && saved.getItem() == Parts.SHELL && saved.stackSize == 1) return saved.copy();
        }
        // HealF retains fractional damage. Older Health fields may use different numeric types.
        if (tag.hasKey("HealF", 99)) return legacy(tag.getFloat("HealF"));
        return legacy(tag.hasKey("Health", 99) ? tag.getFloat("Health") : MAX);
    }

    @Override
    public void setDamage(ItemStack stack, int damage) {
        // A detached shell can be combined on an anvil. Its old fractional value is then obsolete.
        if (damage != stack.getItemDamage() && stack.hasTagCompound()) stack.getTagCompound()
            .removeTag(EXACT);
        super.setDamage(stack, damage);
    }

    static ItemStack extractLegacy(ItemStack frame) {
        if (frame == null || frame.getItem() != Parts.FRAME || !frame.hasTagCompound()) return null;
        NBTTagCompound tag = frame.getTagCompound();
        if (!tag.hasKey(LEGACY, 99)) return null;
        ItemStack shell = legacy(tag.getFloat(LEGACY));
        tag.removeTag(LEGACY);
        return shell;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) {
        return remaining(stack) < MAX;
    }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) {
        return 1.0 - remaining(stack) / MAX;
    }

    public static String display(float points) {
        if (points == (int) points) return Integer.toString((int) points);
        if (points > 0 && points < 0.01F) return "<0.01";
        return new DecimalFormat("0.##").format(points);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> description, boolean advanced) {
        description
            .add(StatCollector.translateToLocalFormatted("mindrobot.shell.durability", display(remaining(stack)), MAX));
        description.add(StatCollector.translateToLocal("mindrobot.shell.hint"));
    }
}
