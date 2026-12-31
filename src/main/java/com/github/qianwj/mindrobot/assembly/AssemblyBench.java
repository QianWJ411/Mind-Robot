package com.github.qianwj.mindrobot.assembly;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import com.github.qianwj.mindrobot.MindRobot;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public final class AssemblyBench extends Block {

    @SideOnly(Side.CLIENT)
    private IIcon top;

    public AssemblyBench() {
        super(Material.iron);
        setBlockName("mindrobot.assembly_bench");
        setBlockTextureName("mindrobot:assembly_bench");
        setCreativeTab(CreativeTabs.tabRedstone);
        setHardness(3.5F);
        setStepSound(soundTypeMetal);
        setHarvestLevel("pickaxe", 1);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (!world.isRemote) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile instanceof AssemblyPower && ((AssemblyPower) tile).isOccupied()) {
                player.addChatMessage(new ChatComponentTranslation("mindrobot.bench.busy"));
            } else {
                player.openGui(MindRobot.instance, 0, world, x, y, z);
            }
        }
        return true;
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new AssemblyPower();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister icons) {
        super.registerBlockIcons(icons);
        top = icons.registerIcon("mindrobot:assembly_bench_top");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return side == 1 ? top : blockIcon;
    }
}
