package com.github.qianwj.mindrobot.channel;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.qianwj.mindrobot.assembly.Parts;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public final class BrainChip extends Item {

    private static final String ID = "MindRobotChip";
    private static final String NAME = "MindRobotChannel";

    public static String id(ItemStack chip) {
        return read(chip, ID);
    }

    public static String name(ItemStack chip) {
        return read(chip, NAME);
    }

    private static String read(ItemStack chip, String key) {
        return chip != null && chip.getItem() == Parts.CHIP && chip.hasTagCompound() ? chip.getTagCompound()
            .getString(key) : "";
    }

    public static ItemStack configure(ItemStack chip, String id, String name) {
        if (chip == null || chip.getItem() != Parts.CHIP) throw new IllegalArgumentException("Expected a brain chip");
        if (!chip.hasTagCompound()) chip.setTagCompound(new NBTTagCompound());
        NBTTagCompound tag = chip.getTagCompound();
        tag.setString(ID, id);
        tag.setString(NAME, name);
        return chip;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote && player instanceof EntityPlayerMP) ChannelService.openChip((EntityPlayerMP) player);
        return stack;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List<String> description, boolean advanced) {
        String channel = name(stack);
        if (!channel.isEmpty()) {
            description.add(StatCollector.translateToLocalFormatted("mindrobot.chip.channel", channel));
        }
        description.add(StatCollector.translateToLocal("mindrobot.chip.hint"));
    }
}
