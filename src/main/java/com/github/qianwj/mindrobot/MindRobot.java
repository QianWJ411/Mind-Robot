package com.github.qianwj.mindrobot;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.qianwj.mindrobot.control.RobotControl;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;

@Mod(
    modid = MindRobot.MODID,
    version = Tags.VERSION,
    name = "Mind-Robot",
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "after:IC2;after:gregtech;after:CoFHCore")
public class MindRobot {

    public static final String MODID = "mindrobot";
    public static final Logger LOG = LogManager.getLogger(MODID);

    @Mod.Instance(MODID)
    public static MindRobot instance;

    @SidedProxy(
        clientSide = "com.github.qianwj.mindrobot.ClientProxy",
        serverSide = "com.github.qianwj.mindrobot.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        proxy.postInit(event);
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        RobotControl.INSTANCE.clear();
    }
}
