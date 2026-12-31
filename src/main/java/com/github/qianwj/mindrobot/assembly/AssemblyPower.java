package com.github.qianwj.mindrobot.assembly;

import static com.github.qianwj.mindrobot.power.PowerCells.QUANTA_PER_EU;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.qianwj.mindrobot.power.PowerCells;

import cofh.api.energy.IEnergyHandler;
import cpw.mods.fml.common.Optional;
import gregtech.api.interfaces.tileentity.IEnergyConnected;

@Optional.InterfaceList({
    @Optional.Interface(iface = "gregtech.api.interfaces.tileentity.IEnergyConnected", modid = "gregtech"),
    @Optional.Interface(iface = "cofh.api.energy.IEnergyHandler", modid = "CoFHAPI|energy") })
public final class AssemblyPower extends TileEntity implements IEnergyConnected, IEnergyHandler {

    private static final long INPUT_PER_TICK = PowerCells.LV_VOLTAGE * QUANTA_PER_EU;
    private static final long STANDARD_STORAGE = 4 * INPUT_PER_TICK;
    private static final long MAX_STORAGE = 4L * 8_589_934_592L * QUANTA_PER_EU;

    private long quanta;
    private long inputTick = Long.MIN_VALUE;
    private long inputUsed;
    private AssemblyContainer session;

    boolean isOccupied() {
        AssemblyContainer current = session;
        return current != null && current.isOpen();
    }

    void open(AssemblyContainer container) {
        session = container;
    }

    void close(AssemblyContainer container) {
        if (session == container) session = null;
    }

    private long remainingInput() {
        return Math.min(Math.max(0, STANDARD_STORAGE - quanta), Math.max(0, INPUT_PER_TICK - inputUsed));
    }

    private long gtStorageTarget() {
        long chargeRate = session == null || !session.isOpen() ? 0 : session.chargeRate();
        return Math.max(STANDARD_STORAGE, Math.min(MAX_STORAGE, 4 * chargeRate * QUANTA_PER_EU));
    }

    private void beginInputTick() {
        long current = worldObj.getTotalWorldTime();
        if (inputTick != current) {
            inputTick = current;
            inputUsed = 0;
        }
    }

    private boolean serverAvailable() {
        return worldObj != null && !worldObj.isRemote && !isInvalid();
    }

    @Override
    public boolean inputEnergyFrom(ForgeDirection side) {
        return side != null && side != ForgeDirection.UNKNOWN;
    }

    @Override
    public boolean outputsEnergyTo(ForgeDirection side) {
        return false;
    }

    @Override
    public long injectEnergyUnits(ForgeDirection side, long voltage, long amperage) {
        return receiveEuPacket(side, voltage, amperage);
    }

    public long receiveEuPacket(ForgeDirection side, long voltage, long amperage) {
        if (!serverAvailable() || !inputEnergyFrom(side) || voltage <= 0 || amperage <= 0) return 0;
        long room = MAX_STORAGE - quanta;
        if (voltage > room / QUANTA_PER_EU) return 0;
        long packet = voltage * QUANTA_PER_EU;
        long targetRoom = gtStorageTarget() - quanta;
        if (targetRoom <= 0) return 0;
        // Keep a small reservoir without splitting a packet or comparing it to the cells' voltage.
        long count = Math.min(amperage, Math.min(room / packet, 1 + (targetRoom - 1) / packet));
        beginInputTick();
        receiveQuanta(packet * count);
        return count;
    }

    public int receiveNativeEu(ForgeDirection side, int offered) {
        if (!serverAvailable() || side == null || side == ForgeDirection.UNKNOWN || offered <= 0) return 0;
        beginInputTick();
        int accepted = Math.min(offered, (int) (remainingInput() / QUANTA_PER_EU));
        if (accepted > 0) receiveQuanta((long) accepted * QUANTA_PER_EU);
        return accepted;
    }

    @Override
    public byte getColorization() {
        return -1;
    }

    @Override
    public byte setColorization(byte color) {
        return -1;
    }

    @Override
    public int receiveEnergy(ForgeDirection from, int maxReceive, boolean simulate) {
        return canConnectEnergy(from) ? receiveFlux(maxReceive, simulate) : 0;
    }

    @Override
    public int extractEnergy(ForgeDirection from, int maxExtract, boolean simulate) {
        return 0;
    }

    private int receiveFlux(int amount, boolean simulate) {
        if (!serverAvailable() || amount <= 0) return 0;
        int rate = PowerCells.euPerHundredRf();
        if (rate <= 0) return 0;
        beginInputTick();
        int accepted = (int) Math.min(amount, remainingInput() / rate);
        if (!simulate && accepted > 0) receiveQuanta((long) accepted * rate);
        return accepted;
    }

    private void receiveQuanta(long accepted) {
        quanta += accepted;
        inputUsed += accepted;
        markDirty();
    }

    @Override
    public boolean canConnectEnergy(ForgeDirection from) {
        return inputEnergyFrom(from) && PowerCells.euPerHundredRf() > 0;
    }

    @Override
    public int getEnergyStored(ForgeDirection from) {
        return asFlux(quanta);
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection from) {
        return asFlux(Math.max(STANDARD_STORAGE, quanta));
    }

    private static int asFlux(long stored) {
        int rate = PowerCells.euPerHundredRf();
        return rate <= 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, stored / rate);
    }

    @Override
    public void updateEntity() {
        if (!serverAvailable() || session == null) return;
        if (!session.isOpen()) {
            session = null;
            return;
        }
        long available = Math.min(session.chargeRate(), quanta / QUANTA_PER_EU);
        if (available <= 0) return;
        long spent = session.chargeCells(available);
        if (spent > 0) {
            quanta -= spent * QUANTA_PER_EU;
            markDirty();
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        quanta = Math.max(0, Math.min(tag.getLong("EnergyQuanta"), MAX_STORAGE));
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setLong("EnergyQuanta", quanta);
    }
}
