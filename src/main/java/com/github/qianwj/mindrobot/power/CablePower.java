package com.github.qianwj.mindrobot.power;

import net.minecraft.tileentity.TileEntity;

public final class CablePower extends TileEntity {

    private long transferTick = Long.MIN_VALUE;
    private int transferred;

    @Override
    public boolean canUpdate() {
        return false;
    }

    int available(long tick) {
        return PowerCells.LV_VOLTAGE - (transferTick == tick ? transferred : 0);
    }

    void transfer(long tick, int amount) {
        if (transferTick != tick) {
            transferTick = tick;
            transferred = 0;
        }
        transferred += amount;
    }
}
