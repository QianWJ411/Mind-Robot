package com.github.qianwj.mindrobot.entity;

import java.util.List;
import java.util.UUID;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;

import com.github.qianwj.mindrobot.MindRobot;
import com.github.qianwj.mindrobot.assembly.AssemblyContainer;
import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.assembly.RobotShell;
import com.github.qianwj.mindrobot.channel.BrainChip;
import com.github.qianwj.mindrobot.channel.ChannelService;
import com.github.qianwj.mindrobot.control.RobotControl;
import com.github.qianwj.mindrobot.power.PowerCells;
import com.github.qianwj.mindrobot.power.RobotBatteryContainer;
import com.github.qianwj.mindrobot.power.RobotPower;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public final class EntityRobot extends EntityLiving {

    private static final int CHARGE = 20;
    private static final int MODULES = 21;
    private static final int POWERED = 22;
    private static final int BOOST = 1;
    private static final int SAW = 1;
    private static final int DRILL = 2;
    // field_76434_w is Health Boost in these mappings.
    private static final Potion[] BLOCKED_EFFECTS = { Potion.heal, Potion.regeneration, Potion.field_76434_w };
    private String owner = "";
    private ItemStack shell = new ItemStack(Parts.SHELL);
    private ItemStack chip;
    private Ticket ticket;
    private ChunkCoordIntPair loadedChunk;
    private RobotPower power;
    private float strafe;
    private float forward;
    private boolean jumping;

    public EntityRobot(World world) {
        super(world);
        setSize(0.65F, 1.8F);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(RobotShell.MAX);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(CHARGE, "0/0/0");
        dataWatcher.addObject(MODULES, 0);
        dataWatcher.addObject(POWERED, (byte) 0);
    }

    public void assemble(EntityPlayer player, ItemStack frame, ItemStack shell, RobotPower power, ItemStack legs,
        ItemStack left, ItemStack right, ItemStack chip) {
        if (RobotShell.remaining(shell) <= 0) throw new IllegalArgumentException("Missing or broken robot shell");
        if (BrainChip.id(chip)
            .isEmpty() || chip.stackSize != 1) throw new IllegalArgumentException("Missing brain chip");
        this.shell = shell.copy();
        super.setHealth(RobotShell.remaining(shell));
        this.chip = chip.copy();
        owner = player.getUniqueID()
            .toString();
        if (frame.hasTagCompound()) {
            NBTTagCompound stored = frame.getTagCompound();
            if (owner.equals(stored.getString("RobotOwner")) && stored.hasKey("RobotMost", 4)
                && stored.hasKey("RobotLeast", 4)) {
                entityUniqueID = new UUID(stored.getLong("RobotMost"), stored.getLong("RobotLeast"));
            }
        }
        this.power = power;
        syncPower();
        dataWatcher.updateObject(MODULES, (legs == null ? 0 : BOOST) | module(left) << 1 | module(right) << 3);
    }

    public ItemStack[] disassemble() {
        ItemStack[] parts = snapshotParts();
        setDead();
        return parts;
    }

    private ItemStack[] snapshotParts() {
        ItemStack frame = new ItemStack(Parts.FRAME);
        frame.setTagCompound(new NBTTagCompound());
        frame.getTagCompound()
            .setString("RobotOwner", owner);
        frame.getTagCompound()
            .setLong("RobotMost", getUniqueID().getMostSignificantBits());
        frame.getTagCompound()
            .setLong("RobotLeast", getUniqueID().getLeastSignificantBits());
        ItemStack[] result = new ItemStack[AssemblyContainer.SIZE];
        result[AssemblyContainer.FRAME] = frame;
        result[AssemblyContainer.SHELL] = shell.copy();
        result[AssemblyContainer.CHIP] = chip();
        result[AssemblyContainer.LEGS] = hasThruster() ? new ItemStack(Parts.THRUSTER) : null;
        result[AssemblyContainer.LEFT] = handStack(true);
        result[AssemblyContainer.RIGHT] = handStack(false);
        if (power != null) {
            result[AssemblyContainer.BUFFER] = power.bufferStack();
            for (int i = 0; i < PowerCells.MAX_CELLS; i++) {
                result[AssemblyContainer.cellSlot(i)] = power.cell(i);
            }
        }
        return result;
    }

    private static int module(ItemStack stack) {
        if (stack == null) return 0;
        return stack.getItem() == Parts.CHAINSAW ? SAW : stack.getItem() == Parts.DRILL ? DRILL : 0;
    }

    private ItemStack handStack(boolean left) {
        Item tool = hand(left);
        return tool == null ? null : new ItemStack(tool);
    }

    public Item hand(boolean left) {
        int id = (dataWatcher.getWatchableObjectInt(MODULES) >> (left ? 1 : 3)) & 3;
        return id == SAW ? Parts.CHAINSAW : id == DRILL ? Parts.DRILL : null;
    }

    public boolean hasThruster() {
        return (dataWatcher.getWatchableObjectInt(MODULES) & BOOST) != 0;
    }

    public boolean belongsTo(EntityPlayer player) {
        return owner.equals(
            player.getUniqueID()
                .toString());
    }

    public String ownerId() {
        return owner;
    }

    public String chipId() {
        return BrainChip.id(chip);
    }

    public ItemStack chip() {
        return chip == null ? null : chip.copy();
    }

    public void installLegacyChip(ItemStack replacement) {
        if (!worldObj.isRemote && chip == null
            && !BrainChip.id(replacement)
                .isEmpty()
            && replacement.stackSize == 1) {
            chip = replacement.copy();
        }
    }

    public void renameChip(String name) {
        if (!worldObj.isRemote && !chipId().isEmpty()) BrainChip.configure(chip, chipId(), name);
    }

    public long charge() {
        return worldObj.isRemote ? clientEnergy()[0] : power == null ? 0 : power.stored();
    }

    public long capacity() {
        return worldObj.isRemote ? clientEnergy()[1] : power == null ? 0 : power.capacity();
    }

    public long voltage() {
        return worldObj.isRemote ? clientEnergy()[2] : power == null ? 0 : power.voltage();
    }

    private String lastClientPower = "";
    private long[] clientPower = new long[3];

    private long[] clientEnergy() {
        String current = dataWatcher.getWatchableObjectString(CHARGE);
        if (!lastClientPower.equals(current)) {
            String[] fields = current.split("/", 3);
            for (int i = 0; i < clientPower.length; i++) {
                clientPower[i] = Long.parseLong(fields[i]);
            }
            lastClientPower = current;
        }
        return clientPower;
    }

    private void syncPower() {
        dataWatcher.updateObject(CHARGE, charge() + "/" + capacity() + "/" + voltage());
        dataWatcher.updateObject(POWERED, (byte) (powered() ? 1 : 0));
    }

    public boolean powered() {
        return worldObj.isRemote ? dataWatcher.getWatchableObjectByte(POWERED) != 0 : charge() > 0 && ticket != null;
    }

    public boolean canConsume(long amount) {
        return !worldObj.isRemote && powered() && power.extract(amount, worldObj.getTotalWorldTime(), true);
    }

    public boolean consume(long amount) {
        if (worldObj.isRemote || !powered() || !power.extract(amount, worldObj.getTotalWorldTime(), false))
            return false;
        if (charge() == 0) {
            RobotControl.INSTANCE.onPowerDepleted(this);
            stopDriving();
            releaseChunk();
        }
        syncPower();
        return true;
    }

    public static void restoreTickets(List<Ticket> tickets, World world) {
        for (Ticket saved : tickets) {
            if (saved.getEntity() instanceof EntityRobot) {
                EntityRobot robot = (EntityRobot) saved.getEntity();
                if (robot.worldObj == world && robot.isEntityAlive() && robot.charge() > 0 && robot.ticket == null) {
                    robot.ticket = saved;
                    robot.reserveChunk();
                    continue;
                }
            }
            ForgeChunkManager.releaseTicket(saved);
        }
    }

    public boolean reserveChunk() {
        if (worldObj.isRemote || charge() == 0 || !isEntityAlive()) return false;
        if (ticket == null) {
            ticket = ForgeChunkManager.requestTicket(MindRobot.instance, worldObj, ForgeChunkManager.Type.ENTITY);
            if (ticket == null) return false;
            ticket.bindEntity(this);
        }
        int x = MathHelper.floor_double(posX) >> 4;
        int z = MathHelper.floor_double(posZ) >> 4;
        if (loadedChunk == null || loadedChunk.chunkXPos != x || loadedChunk.chunkZPos != z) {
            ChunkCoordIntPair next = new ChunkCoordIntPair(x, z);
            ForgeChunkManager.forceChunk(ticket, next);
            if (loadedChunk != null) ForgeChunkManager.unforceChunk(ticket, loadedChunk);
            loadedChunk = next;
        }
        dataWatcher.updateObject(POWERED, (byte) 1);
        return true;
    }

    private void releaseChunk() {
        if (ticket != null) {
            ForgeChunkManager.releaseTicket(ticket);
            ticket = null;
            loadedChunk = null;
        }
        if (!worldObj.isRemote) dataWatcher.updateObject(POWERED, (byte) 0);
    }

    private void disconnect() {
        // A cancelled spawn also releases its chunk ticket, but never owned a live channel.
        if (!worldObj.isRemote && !isDead && addedToChunk && chip != null) {
            RobotControl.INSTANCE.disconnect(this);
            ChannelService.removed(this);
        }
        releaseChunk();
    }

    @Override
    public void setDead() {
        disconnect();
        super.setDead();
    }

    @Override
    public void heal(float amount) {
        // Healing, including instant splash effects, cannot repair hardware.
    }

    @Override
    public boolean isPotionApplicable(PotionEffect effect) {
        for (Potion potion : BLOCKED_EFFECTS) {
            if (effect.getPotionID() == potion.id) return false;
        }
        return super.isPotionApplicable(effect);
    }

    @Override
    public void setHealth(float health) {
        // Vanilla calls this during construction and NBT loading, before the shell is installed.
        // Once installed, let vanilla/Forge calculate the final damage and mirror it exactly once.
        if (shell == null) {
            super.setHealth(health);
            return;
        }
        if (Float.isNaN(health) || health >= getHealth()) return;
        super.setHealth(health);
        RobotShell.setRemaining(shell, getHealth());
        if (getHealth() == 0) disconnect();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (worldObj.isRemote) return;
        if (ticksExisted == 1 && isEntityAlive()) ChannelService.loaded(this);
        if (!isEntityAlive() || charge() == 0) {
            releaseChunk();
            return;
        }
        if ((ticket != null || ticksExisted == 1 || ticksExisted % 100 == 0) && reserveChunk()) {
            consume(1);
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setString("Owner", owner);
        tag.setTag(
            "Shell",
            shell.copy()
                .writeToNBT(new NBTTagCompound()));
        if (chip != null) tag.setTag("BrainChip", chip.writeToNBT(new NBTTagCompound()));
        if (power != null) {
            NBTTagCompound stored = new NBTTagCompound();
            power.save(stored);
            tag.setTag("Power", stored);
        }
        tag.setInteger("Modules", dataWatcher.getWatchableObjectInt(MODULES));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        shell = null;
        super.readEntityFromNBT(tag);
        // Vanilla restores ActiveEffects directly, bypassing isPotionApplicable.
        for (Potion potion : BLOCKED_EFFECTS) removePotionEffect(potion.id);
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(RobotShell.MAX);
        shell = RobotShell.fromEntityNBT(tag);
        super.setHealth(RobotShell.remaining(shell));
        owner = tag.getString("Owner");
        chip = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("BrainChip"));
        power = tag.hasKey("Power", 10) ? RobotPower.load(tag.getCompoundTag("Power"))
            : RobotPower.migrate(tag.getInteger("Battery"), tag.getInteger("Elapsed"));
        syncPower();
        dataWatcher.updateObject(MODULES, tag.getInteger("Modules"));
    }

    @Override
    public float getEyeHeight() {
        return 1.62F;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Vec3 getPosition(float partialTicks) {
        Vec3 feet = super.getPosition(partialTicks);
        return feet.addVector(0, getEyeHeight(), 0);
    }

    @Override
    protected boolean canDespawn() {
        return false;
    }

    @Override
    public boolean allowLeashing() {
        return false;
    }

    public boolean canServiceBatteries(EntityPlayer player) {
        return power != null && isEntityAlive()
            && player.isEntityAlive()
            && player.worldObj == worldObj
            && belongsTo(player)
            && player.getDistanceSqToEntity(this) <= 36
            && !RobotControl.INSTANCE.isDriving(player)
            && !RobotControl.INSTANCE.inUse(this);
    }

    public int batterySlots() {
        return power == null ? 0 : power.cellSlots();
    }

    public ItemStack battery(int index) {
        return power == null || index < 0 || index >= power.cellSlots() ? null : power.cell(index);
    }

    public boolean acceptsBattery(int index, ItemStack replacement) {
        return power != null && power.acceptsCell(index, replacement);
    }

    public boolean replaceBattery(EntityPlayer player, int index, ItemStack replacement) {
        if (worldObj.isRemote || !canServiceBatteries(player)) return false;
        boolean depleted = charge() == 0;
        if (!power.replaceCell(index, replacement, worldObj.getTotalWorldTime())) return false;
        if (charge() > 0 && ticket == null) reserveChunk();
        if (depleted && charge() > 0) ChannelService.powered(this);
        syncPower();
        return true;
    }

    @Override
    protected boolean interact(EntityPlayer player) {
        if (!player.isSneaking()) {
            if (!worldObj.isRemote && canServiceBatteries(player)) {
                player.openGui(
                    MindRobot.instance,
                    RobotBatteryContainer.GUI_ID,
                    worldObj,
                    getEntityId(),
                    batterySlots(),
                    0);
            }
            return true;
        }
        if (worldObj.isRemote) return true;
        if (!isEntityAlive() || !belongsTo(player)
            || RobotControl.INSTANCE.isDriving(player)
            || RobotControl.INSTANCE.inUse(this)) return false;
        if (powered()) {
            if (player instanceof EntityPlayerMP) ChannelService.openInstalled((EntityPlayerMP) player, this);
            return true;
        }
        ItemStack packed = new ItemStack(Parts.PACKED_ROBOT);
        NBTTagCompound data = new NBTTagCompound();
        ItemStack[] parts = snapshotParts();
        for (int i = 0; i < parts.length; ++i) {
            if (parts[i] != null) data.setTag("Part" + i, parts[i].writeToNBT(new NBTTagCompound()));
        }
        packed.setTagCompound(data);
        if (!player.inventory.addItemStackToInventory(packed)) {
            player.addChatMessage(new ChatComponentTranslation("mindrobot.packed.full"));
            return true;
        }
        setDead();
        player.addChatMessage(new ChatComponentTranslation("mindrobot.packed.notice"));
        return true;
    }

    @Override
    public float getAIMoveSpeed() {
        return hasThruster() && powered() ? 0.16F : 0.1F;
    }

    @Override
    protected void jump() {
        super.jump();
        if (hasThruster() && powered() && (worldObj.isRemote ? charge() >= 4 : consume(4))) {
            motionY += 0.23;
        }
    }

    public void drive(float strafe, float forward, boolean jump, float yaw, float pitch) {
        this.strafe = strafe;
        this.forward = forward;
        this.jumping = jump;
        setRotation(yaw, pitch);
        rotationYawHead = rotationYaw;
    }

    public void stopDriving() {
        strafe = forward = moveStrafing = moveForward = 0;
        jumping = isJumping = false;
    }

    @Override
    protected void updateEntityActionState() {
        moveStrafing = strafe;
        moveForward = forward;
        isJumping = jumping;
    }
}
