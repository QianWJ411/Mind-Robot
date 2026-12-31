package com.github.qianwj.mindrobot.power;

import static com.github.qianwj.mindrobot.power.PowerCells.QUANTA_PER_EU;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.qianwj.mindrobot.assembly.AssemblyPower;

import cofh.api.energy.IEnergyProvider;
import cpw.mods.fml.common.ModAPIManager;
import cpw.mods.fml.common.Optional;
import gregtech.api.interfaces.tileentity.IEnergyConnected;

@Optional.InterfaceList({
    @Optional.Interface(iface = "gregtech.api.interfaces.tileentity.IEnergyConnected", modid = "gregtech"),
    @Optional.Interface(iface = "cofh.api.energy.IEnergyProvider", modid = "CoFHAPI|energy") })
public class GeneratorPower extends TileEntity implements IEnergyConnected, IEnergyProvider {

    public static final int CAPACITY_EU = 16_000;
    public static final int SOLAR_EU_PER_TICK = 4;
    public static final int OUTPUT_VOLTAGE = PowerCells.LV_VOLTAGE;
    private static final int CAPACITY = CAPACITY_EU * QUANTA_PER_EU;
    private static final int TICK_LIMIT = OUTPUT_VOLTAGE * QUANTA_PER_EU;

    private int energy;
    private int production;
    private int nextSide;
    private final int[] nextCableReceiver = new int[ForgeDirection.VALID_DIRECTIONS.length];
    private int sent;
    private long outputTick = Long.MIN_VALUE;

    public int storedEU() {
        return energy / QUANTA_PER_EU;
    }

    public int production() {
        return production;
    }

    private boolean creative() {
        return worldObj != null && worldObj.getBlock(xCoord, yCoord, zCoord) == PowerBlocks.CREATIVE_SOURCE;
    }

    private boolean solarAvailable() {
        return !worldObj.provider.hasNoSky && Math.floorMod(worldObj.getWorldTime(), 24_000L) < 12_000L
            && !worldObj.isRaining()
            && !worldObj.isThundering()
            && worldObj.canBlockSeeTheSky(xCoord, yCoord + 1, zCoord);
    }

    protected int generate(int room) {
        return worldObj.getBlock(xCoord, yCoord, zCoord) == PowerBlocks.SOLAR_GENERATOR && solarAvailable()
            ? Math.min(room, SOLAR_EU_PER_TICK * QUANTA_PER_EU)
            : 0;
    }

    @Override
    public void updateEntity() {
        if (!serverAvailable()) return;
        boolean unlimited = creative();
        int before = energy;
        int generated = unlimited ? 0 : generate(CAPACITY - energy);
        energy += generated;
        production = (generated + QUANTA_PER_EU - 1) / QUANTA_PER_EU;
        supplyNeighbors(unlimited);
        if (energy != before) markDirty();
    }

    private boolean serverAvailable() {
        return worldObj != null && !worldObj.isRemote && !isInvalid();
    }

    private int available(boolean unlimited) {
        long now = worldObj.getTotalWorldTime();
        if (outputTick != now) {
            outputTick = now;
            sent = 0;
        }
        return Math.min(TICK_LIMIT - sent, unlimited ? TICK_LIMIT : energy);
    }

    private void spend(int used, boolean unlimited) {
        sent += used;
        if (!unlimited) {
            energy -= used;
            markDirty();
        }
    }

    private void supplyNeighbors(boolean unlimited) {
        boolean gt = PowerCells.hasGregTech();
        boolean rf = ModAPIManager.INSTANCE.hasAPI("CoFHAPI|energy");
        ForgeDirection[] sides = ForgeDirection.VALID_DIRECTIONS;
        int start = nextSide;
        for (int offset = 0; offset < sides.length; offset++) {
            int index = (start + offset) % sides.length;
            int available = available(unlimited);
            if (available <= 0) break;
            ForgeDirection side = sides[index];
            int x = xCoord + side.offsetX;
            int y = yCoord + side.offsetY;
            int z = zCoord + side.offsetZ;
            if (!worldObj.blockExists(x, y, z)) continue;
            TileEntity neighbor = worldObj.getTileEntity(x, y, z);
            if (neighbor == null || neighbor.isInvalid() || neighbor instanceof GeneratorPower) continue;
            ForgeDirection incoming = side.getOpposite();
            int used = 0;
            if (neighbor instanceof AssemblyPower) {
                used = ((AssemblyPower) neighbor).receiveNativeEu(incoming, available / QUANTA_PER_EU) * QUANTA_PER_EU;
            } else if (neighbor instanceof CablePower) {
                used = CableNetwork
                    .supply(worldObj, (CablePower) neighbor, available / QUANTA_PER_EU, nextCableReceiver, index)
                    * QUANTA_PER_EU;
            } else if (gt && GeneratorOutput.GregTech.connects(neighbor)) {
                if (available == TICK_LIMIT && GeneratorOutput.GregTech.send(neighbor, incoming, OUTPUT_VOLTAGE)) {
                    used = TICK_LIMIT;
                }
            } else if (rf) {
                int rate = PowerCells.euPerHundredRf();
                if (rate > 0 && available >= rate) {
                    int offered = available / rate;
                    int accepted = GeneratorOutput.Flux.send(neighbor, incoming, offered);
                    used = Math.max(0, Math.min(offered, accepted)) * rate;
                }
            }
            if (used > 0) {
                spend(used, unlimited);
                nextSide = (index + 1) % sides.length;
            }
        }
    }

    @Override
    public boolean inputEnergyFrom(ForgeDirection side) {
        return false;
    }

    @Override
    public boolean outputsEnergyTo(ForgeDirection side) {
        return side != null && side != ForgeDirection.UNKNOWN;
    }

    @Override
    public long injectEnergyUnits(ForgeDirection side, long voltage, long amperage) {
        return 0;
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
    public boolean canConnectEnergy(ForgeDirection side) {
        return outputsEnergyTo(side) && PowerCells.euPerHundredRf() > 0;
    }

    @Override
    public int extractEnergy(ForgeDirection side, int maxExtract, boolean simulate) {
        if (!serverAvailable() || !canConnectEnergy(side) || maxExtract <= 0) return 0;
        boolean unlimited = creative();
        int rate = PowerCells.euPerHundredRf();
        int extracted = Math.min(maxExtract, available(unlimited) / rate);
        if (!simulate && extracted > 0) spend(extracted * rate, unlimited);
        return extracted;
    }

    @Override
    public int getEnergyStored(ForgeDirection side) {
        int rate = PowerCells.euPerHundredRf();
        return rate <= 0 ? 0 : (creative() ? CAPACITY : energy) / rate;
    }

    @Override
    public int getMaxEnergyStored(ForgeDirection side) {
        int rate = PowerCells.euPerHundredRf();
        return rate <= 0 ? 0 : CAPACITY / rate;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        energy = Math.max(0, Math.min(CAPACITY, tag.getInteger("EnergyQuanta")));
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("EnergyQuanta", energy);
    }
}
