package com.github.qianwj.mindrobot.power;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.registry.GameRegistry;

public final class PowerBlocks {

    public static final Block SOLAR_GENERATOR = new GeneratorBlock("solar_generator");
    public static final Block FUEL_GENERATOR = new GeneratorBlock("fuel_generator");
    public static final Block CREATIVE_SOURCE = new GeneratorBlock("creative_battery_block");
    public static final CableBlock CABLE = new CableBlock();

    private PowerBlocks() {}

    public static void register() {
        GameRegistry.registerBlock(SOLAR_GENERATOR, "solar_generator");
        GameRegistry.registerBlock(FUEL_GENERATOR, "fuel_generator");
        GameRegistry.registerBlock(CREATIVE_SOURCE, "creative_battery_block");
        GameRegistry.registerBlock(CABLE, "power_cable");
        GameRegistry.registerTileEntity(GeneratorPower.class, "mindrobot:generator_power");
        GameRegistry.registerTileEntity(FuelGeneratorPower.class, "mindrobot:fuel_generator_power");
        GameRegistry.registerTileEntity(CablePower.class, "mindrobot:cable_power");
        GameRegistry.addRecipe(
            new ItemStack(CABLE, 8),
            " L ",
            "GRG",
            " L ",
            'L',
            Items.leather,
            'G',
            Items.gold_ingot,
            'R',
            Items.redstone);
        GameRegistry.addRecipe(
            new ItemStack(SOLAR_GENERATOR),
            "GRG",
            "RGR",
            "III",
            'G',
            Blocks.glass,
            'R',
            Items.redstone,
            'I',
            Items.iron_ingot);
        GameRegistry.addRecipe(
            new ItemStack(FUEL_GENERATOR),
            "IRI",
            "IFI",
            "ICI",
            'R',
            Items.redstone,
            'I',
            Items.iron_ingot,
            'F',
            Blocks.furnace,
            'C',
            Items.coal);
    }
}
