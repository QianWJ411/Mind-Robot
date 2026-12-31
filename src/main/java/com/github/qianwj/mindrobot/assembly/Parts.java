package com.github.qianwj.mindrobot.assembly;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import com.github.qianwj.mindrobot.MindRobot;
import com.github.qianwj.mindrobot.channel.BrainChip;
import com.github.qianwj.mindrobot.power.CreativeBatteryItem;
import com.github.qianwj.mindrobot.power.PowerCells;
import com.github.qianwj.mindrobot.power.RobotBatteryItem;

import cpw.mods.fml.common.registry.GameRegistry;

public final class Parts {

    public static final Block BENCH = new AssemblyBench();
    public static final Item HELMET = part("helmet", new ItemArmor(ItemArmor.ArmorMaterial.IRON, 2, 0));
    public static final Item FRAME = part("frame", new Item());
    public static final Item BATTERY = part("battery", new RobotBatteryItem());
    public static final Item CREATIVE_BATTERY = part("creative_battery", new CreativeBatteryItem());
    public static final Item THRUSTER = part("thruster", new Item());
    public static final Item CHAINSAW = part("chainsaw", new Item());
    public static final Item DRILL = part("drill", new Item());
    public static final Item PACKED_ROBOT = part("packed_robot", new Item()).setCreativeTab(null);
    public static final Item CHIP = part("brain_chip", new BrainChip());
    public static final Item SHELL = part("shell", new RobotShell());
    private static final String BINDING = "MindRobotBoundChannel";

    private Parts() {}

    private static Item part(String name, Item item) {
        item.setUnlocalizedName("mindrobot." + name)
            .setTextureName(MindRobot.MODID + ":" + name)
            .setCreativeTab(CreativeTabs.tabRedstone)
            .setMaxStackSize(1);
        GameRegistry.registerItem(item, name);
        return item;
    }

    public static void register() {
        GameRegistry.registerBlock(BENCH, "assembly_bench");
        GameRegistry.registerTileEntity(AssemblyPower.class, "mindrobot:assembly_power");
        GameRegistry.addRecipe(
            new ItemStack(BENCH),
            "III",
            "RCR",
            "IPI",
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone,
            'C',
            Blocks.crafting_table,
            'P',
            Blocks.piston);
        GameRegistry.addRecipe(
            new ItemStack(HELMET),
            "IRI",
            "IHI",
            " G ",
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone,
            'H',
            Items.iron_helmet,
            'G',
            Blocks.glass_pane);
        GameRegistry.addRecipe(
            new ItemStack(FRAME),
            "IHI",
            "PRP",
            "I I",
            'I',
            Items.iron_ingot,
            'P',
            Blocks.piston,
            'R',
            Blocks.redstone_block,
            'H',
            Blocks.hopper);
        GameRegistry.addRecipe(new ItemStack(SHELL), "I I", "IRI", "III", 'I', Items.iron_ingot, 'R', Items.redstone);
        GameRegistry.addRecipe(
            new ItemStack(CHIP),
            "GRG",
            "RQR",
            "GRG",
            'G',
            Items.gold_nugget,
            'R',
            Items.redstone,
            'Q',
            Items.quartz);
        ItemStack craftedBattery = new ItemStack(BATTERY);
        if (PowerCells.hasGregTech()) RobotBatteryItem.store(craftedBattery, 0);
        GameRegistry.addRecipe(
            craftedBattery,
            " G ",
            "IRI",
            "IRI",
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone,
            'G',
            Items.gold_ingot);
        if (!PowerCells.hasGregTech()) {
            GameRegistry.addShapelessRecipe(
                new ItemStack(BATTERY),
                new ItemStack(BATTERY, 1, OreDictionary.WILDCARD_VALUE),
                Items.redstone,
                Items.redstone);
        }
        GameRegistry.addRecipe(
            new ItemStack(THRUSTER),
            "IPI",
            "R R",
            "F F",
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone,
            'P',
            Blocks.piston,
            'F',
            Items.fire_charge);
        GameRegistry.addRecipe(
            new ItemStack(CHAINSAW),
            " A ",
            "ISI",
            " R ",
            'A',
            Items.iron_axe,
            'S',
            Items.iron_sword,
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone);
        GameRegistry.addRecipe(
            new ItemStack(DRILL),
            " D ",
            "IPI",
            " R ",
            'D',
            Items.diamond_pickaxe,
            'I',
            Items.iron_ingot,
            'R',
            Items.redstone,
            'P',
            Blocks.piston);
    }

    public static boolean isHand(Item item) {
        return item == CHAINSAW || item == DRILL;
    }

    public static ItemStack helmet(EntityPlayer player) {
        ItemStack stack = player.getCurrentArmor(3);
        return stack != null && stack.getItem() == HELMET ? stack : null;
    }

    public static String binding(EntityPlayer player) {
        ItemStack stack = helmet(player);
        return stack != null && stack.hasTagCompound() ? stack.getTagCompound()
            .getString(BINDING) : "";
    }

    public static String legacyBinding(EntityPlayer player) {
        ItemStack helmet = helmet(player);
        return helmet != null && helmet.hasTagCompound() ? helmet.getTagCompound()
            .getString("MindRobotBinding") : "";
    }

    /** The channel now owns the coordinates. Keep the old binding if a different player wears the helmet. */
    public static void clearLegacyLocation(EntityPlayer player) {
        ItemStack helmet = helmet(player);
        if (helmet == null || !helmet.hasTagCompound()) return;
        NBTTagCompound data = helmet.getTagCompound();
        if (data.hasKey("MindRobotLastDepletion")) {
            data.removeTag("MindRobotLastDepletion");
            player.inventory.markDirty();
        }
    }

    /** Bind to the chip's channel. Replacing the frame does not move a helmet to an unrelated robot. */
    public static void setBinding(EntityPlayer player, String channel) {
        ItemStack helmet = helmet(player);
        if (helmet == null) return;
        if (!helmet.hasTagCompound()) helmet.setTagCompound(new NBTTagCompound());
        NBTTagCompound data = helmet.getTagCompound();
        data.removeTag("MindRobotBinding");
        data.removeTag("MindRobotLastDepletion");
        if (channel.isEmpty()) {
            data.removeTag(BINDING);
        } else {
            data.setString(BINDING, channel);
        }
        player.inventory.markDirty();
    }
}
