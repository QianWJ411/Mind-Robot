package com.github.qianwj.mindrobot.power;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.util.ChatComponentTranslation;

import com.github.qianwj.mindrobot.entity.EntityRobot;

public final class RobotBatteryContainer extends Container {

    public static final int GUI_ID = 2;
    private final EntityPlayer owner;
    private final EntityRobot robot;
    private final InventoryBasic bays;

    public RobotBatteryContainer(EntityPlayer owner, EntityRobot robot, int slots) {
        this.owner = owner;
        this.robot = robot;
        bays = new InventoryBasic("mindrobot.battery_bays", false, slots);
        for (int i = 0; i < slots; i++) {
            addSlotToContainer(new Slot(bays, i, 17 + (i % 8) * 20, 28 + (i / 8) * 20) {

                @Override
                public boolean isItemValid(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean canTakeStack(EntityPlayer player) {
                    return false;
                }
            });
        }
        for (int i = 0; i < 36; ++i) {
            int row = i / 9;
            addSlotToContainer(
                new Slot(owner.inventory, (i + 9) % 36, 18 + (i % 9) * 18, 83 + 18 * row + (row == 3 ? 4 : 0)));
        }
        refresh();
    }

    private void refresh() {
        if (robot == null) return;
        for (int index = 0; index < bays.getSizeInventory(); index++) {
            ItemStack current = robot.battery(index);
            if (!ItemStack.areItemStacksEqual(bays.getStackInSlot(index), current)) {
                bays.setInventorySlotContents(index, current);
            }
        }
    }

    @Override
    public void detectAndSendChanges() {
        refresh();
        super.detectAndSendChanges();
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return player == owner && (robot == null ? player.worldObj.isRemote : robot.canServiceBatteries(player));
    }

    @Override
    public ItemStack slotClick(int index, int button, int mode, EntityPlayer player) {
        if (index < 0 || index >= bays.getSizeInventory()) return super.slotClick(index, button, mode, player);
        // A battery bay is changed only by an atomic cursor swap at the server. The synced slot is display only.
        if (mode != 0 || (button != 0 && button != 1) || robot == null || !canInteractWith(player)) return null;
        ItemStack held = player.inventory.getItemStack();
        ItemStack previous = robot.battery(index);
        if (held == null && previous == null) return null;
        if (held != null && (held.stackSize != 1 || PowerCells.tier(held) < 0)) {
            player.addChatMessage(new ChatComponentTranslation("mindrobot.batteries.invalid"));
            return null;
        }
        if (held != null && !robot.acceptsBattery(index, held)) {
            player.addChatMessage(new ChatComponentTranslation("mindrobot.batteries.invalid"));
            return null;
        }
        if (!robot.replaceBattery(player, index, held)) {
            player.addChatMessage(new ChatComponentTranslation("mindrobot.batteries.keep_power"));
            return null;
        }
        player.inventory.setItemStack(previous);
        if (player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) player).playerNetServerHandler.sendPacket(new S2FPacketSetSlot(-1, -1, previous));
        }
        detectAndSendChanges();
        return null;
    }

    @Override
    public boolean canDragIntoSlot(Slot slot) {
        return slot.inventory != bays && super.canDragIntoSlot(slot);
    }

    @Override
    public boolean func_94530_a(ItemStack stack, Slot slot) {
        return slot.inventory != bays && super.func_94530_a(stack, slot);
    }
}
