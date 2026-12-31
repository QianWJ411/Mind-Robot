package com.github.qianwj.mindrobot;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;

import com.github.qianwj.mindrobot.assembly.AssemblyContainer;
import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.channel.ChannelNetwork;
import com.github.qianwj.mindrobot.channel.ChannelView;
import com.github.qianwj.mindrobot.control.ControlNetwork;
import com.github.qianwj.mindrobot.control.DepletionLocation;
import com.github.qianwj.mindrobot.control.RobotControl;
import com.github.qianwj.mindrobot.entity.EntityRobot;
import com.github.qianwj.mindrobot.power.FuelGeneratorPower;
import com.github.qianwj.mindrobot.power.GeneratorContainer;
import com.github.qianwj.mindrobot.power.PowerBlocks;
import com.github.qianwj.mindrobot.power.RobotBatteryContainer;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.registry.EntityRegistry;

public class CommonProxy implements IGuiHandler {

    public void preInit(FMLPreInitializationEvent event) {
        Config.synchronizeConfiguration(event.getSuggestedConfigurationFile());
        MindRobot.LOG.info("Mind-Robot version " + Tags.VERSION);
        Parts.register();
        PowerBlocks.register();
        EntityRegistry.registerModEntity(EntityRobot.class, "robot", 0, MindRobot.instance, 512, 1, false);
        ForgeChunkManager.setForcedChunkLoadingCallback(MindRobot.instance, EntityRobot::restoreTickets);
        NetworkRegistry.INSTANCE.registerGuiHandler(MindRobot.instance, this);
        ControlNetwork.register();
        ChannelNetwork.register();
        FMLCommonHandler.instance()
            .bus()
            .register(RobotControl.INSTANCE);
        MinecraftForge.EVENT_BUS.register(RobotControl.INSTANCE);
    }

    public void init(FMLInitializationEvent event) {}

    public void postInit(FMLPostInitializationEvent event) {}

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == RobotBatteryContainer.GUI_ID) {
            Entity entity = world.getEntityByID(x);
            if (!(entity instanceof EntityRobot)) return null;
            EntityRobot robot = (EntityRobot) entity;
            return robot.canServiceBatteries(player) && robot.batterySlots() == y && y > 0
                ? new RobotBatteryContainer(player, robot, y)
                : null;
        }
        if (id == GeneratorContainer.GUI_ID && world.getBlock(x, y, z) == PowerBlocks.FUEL_GENERATOR) {
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof FuelGeneratorPower ? new GeneratorContainer(player, (FuelGeneratorPower) tile)
                : null;
        }
        return id == 0 && world.getBlock(x, y, z) == Parts.BENCH ? new AssemblyContainer(player, world, x, y, z) : null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    public void showChannels(ChannelView view) {}

    public void updateLocation(DepletionLocation location) {}

    public DepletionLocation lastLocation(EntityPlayer player) {
        return null;
    }

    public void updateControlView(int session, int robotId) {}
}
