package com.github.qianwj.mindrobot.power;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import cofh.api.energy.IEnergyReceiver;
import gregtech.api.interfaces.tileentity.IEnergyConnected;

final class GeneratorOutput {

    private GeneratorOutput() {}

    // Keep the optional classes out of the tile's neighbor scan. In 1.7.10 they need not be installed together.
    static final class GregTech {

        static boolean connects(TileEntity neighbor) {
            return neighbor instanceof IEnergyConnected;
        }

        static boolean send(TileEntity neighbor, ForgeDirection side, long voltage) {
            return ((IEnergyConnected) neighbor).injectEnergyUnits(side, voltage, 1) == 1;
        }
    }

    static final class Flux {

        static int send(TileEntity neighbor, ForgeDirection side, int amount) {
            if (!(neighbor instanceof IEnergyReceiver)) return 0;
            IEnergyReceiver receiver = (IEnergyReceiver) neighbor;
            return receiver.canConnectEnergy(side) ? receiver.receiveEnergy(side, amount, false) : 0;
        }
    }
}
