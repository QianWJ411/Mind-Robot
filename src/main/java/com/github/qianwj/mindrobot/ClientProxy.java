package com.github.qianwj.mindrobot;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

import com.github.qianwj.mindrobot.assembly.AssemblyContainer;
import com.github.qianwj.mindrobot.channel.ChannelView;
import com.github.qianwj.mindrobot.client.AssemblyScreen;
import com.github.qianwj.mindrobot.client.CableRenderer;
import com.github.qianwj.mindrobot.client.ChannelScreen;
import com.github.qianwj.mindrobot.client.GeneratorScreen;
import com.github.qianwj.mindrobot.client.RenderRobot;
import com.github.qianwj.mindrobot.client.RobotBatteryScreen;
import com.github.qianwj.mindrobot.client.RobotControlClient;
import com.github.qianwj.mindrobot.control.DepletionLocation;
import com.github.qianwj.mindrobot.entity.EntityRobot;
import com.github.qianwj.mindrobot.power.FuelGeneratorPower;
import com.github.qianwj.mindrobot.power.GeneratorContainer;
import com.github.qianwj.mindrobot.power.PowerBlocks;
import com.github.qianwj.mindrobot.power.PowerCells;
import com.github.qianwj.mindrobot.power.RobotBatteryContainer;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;

public class ClientProxy extends CommonProxy {

    private RobotControlClient control;
    private DepletionLocation location;
    private java.lang.ref.WeakReference<EntityPlayer> wearer = new java.lang.ref.WeakReference<>(null);

    @Override
    public void showChannels(ChannelView view) {
        ChannelScreen.show(view);
    }

    @Override
    public void updateLocation(DepletionLocation location) {
        this.location = location;
        wearer = new java.lang.ref.WeakReference<>(Minecraft.getMinecraft().thePlayer);
    }

    @Override
    public DepletionLocation lastLocation(EntityPlayer player) {
        return player == wearer.get() ? location : null;
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        int cableRenderId = RenderingRegistry.getNextAvailableRenderId();
        PowerBlocks.CABLE.setRenderId(cableRenderId);
        RenderingRegistry.registerBlockHandler(new CableRenderer(cableRenderId));
        control = new RobotControlClient();
        ClientRegistry.registerKeyBinding(control.getWheelKey());
        RenderingRegistry.registerEntityRenderingHandler(EntityRobot.class, new RenderRobot());
        FMLCommonHandler.instance()
            .bus()
            .register(control);
        MinecraftForge.EVENT_BUS.register(control);
    }

    @Override
    public void updateControlView(int session, int robotId) {
        control.updateControlView(session, robotId);
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == RobotBatteryContainer.GUI_ID && y >= PowerCells.DUAL.slots && y <= PowerCells.MAX_CELLS) {
            return new RobotBatteryScreen(new RobotBatteryContainer(player, null, y));
        }
        if (id == GeneratorContainer.GUI_ID) {
            // The placement update can arrive after the GUI packet. Slots and progress are synced by the container.
            return new GeneratorScreen(new GeneratorContainer(player, new FuelGeneratorPower()));
        }
        return id == 0 ? new AssemblyScreen(new AssemblyContainer(player, world, x, y, z)) : null;
    }
}
