package com.github.qianwj.mindrobot.power;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.github.qianwj.mindrobot.MindRobot;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

final class GeneratorBlock extends Block {

    @SideOnly(Side.CLIENT)
    private IIcon top;

    GeneratorBlock(String name) {
        super(Material.iron);
        setBlockName("mindrobot." + name);
        setBlockTextureName("mindrobot:" + name);
        setCreativeTab(CreativeTabs.tabRedstone);
        setHardness(3.5F);
        setStepSound(soundTypeMetal);
        setHarvestLevel("pickaxe", 1);
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return this == PowerBlocks.FUEL_GENERATOR ? new FuelGeneratorPower() : new GeneratorPower();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player.isSneaking()) return false;
        if (!world.isRemote) {
            if (this == PowerBlocks.CREATIVE_SOURCE) {
                player.addChatMessage(new ChatComponentTranslation("mindrobot.power.creative_source"));
            } else if (this == PowerBlocks.FUEL_GENERATOR) {
                player.openGui(MindRobot.instance, GeneratorContainer.GUI_ID, world, x, y, z);
            } else if (world.getTileEntity(x, y, z) instanceof GeneratorPower) {
                GeneratorPower solar = (GeneratorPower) world.getTileEntity(x, y, z);
                player.addChatMessage(
                    new ChatComponentTranslation(
                        "mindrobot.generator.solar_status",
                        solar.storedEU(),
                        GeneratorPower.CAPACITY_EU,
                        solar.production()));
            }
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block old, int metadata) {
        if (!world.isRemote && world.getTileEntity(x, y, z) instanceof FuelGeneratorPower) {
            FuelGeneratorPower generator = (FuelGeneratorPower) world.getTileEntity(x, y, z);
            for (int slot = 0; slot < generator.getSizeInventory(); slot++) {
                ItemStack stack = generator.getStackInSlotOnClosing(slot);
                if (stack != null) dropBlockAsItem(world, x, y, z, stack);
            }
            world.func_147453_f(x, y, z, old);
        }
        super.breakBlock(world, x, y, z, old, metadata);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister icons) {
        super.registerBlockIcons(icons);
        top = icons.registerIcon(getTextureName() + "_top");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return side == 1 ? top : blockIcon;
    }
}
