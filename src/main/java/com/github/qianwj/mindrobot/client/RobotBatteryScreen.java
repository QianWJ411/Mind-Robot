package com.github.qianwj.mindrobot.client;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;

import com.github.qianwj.mindrobot.power.RobotBatteryContainer;

public final class RobotBatteryScreen extends GuiContainer {

    public RobotBatteryScreen(RobotBatteryContainer container) {
        super(container);
        xSize = 196;
        ySize = 164;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xff536878);
        drawRect(guiLeft + 1, guiTop + 1, guiLeft + xSize - 1, guiTop + ySize - 1, 0xff132331);
        drawRect(guiLeft + 9, guiTop + 20, guiLeft + xSize - 9, guiTop + 21, 0xff348e98);
        drawRect(guiLeft + 9, guiTop + 77, guiLeft + xSize - 9, guiTop + 78, 0xff354c5a);
        for (Object value : inventorySlots.inventorySlots) {
            Slot slot = (Slot) value;
            int x = guiLeft + slot.xDisplayPosition;
            int y = guiTop + slot.yDisplayPosition;
            drawRect(x - 1, y - 1, x + 17, y + 17, 0xff48616e);
            drawRect(x, y, x + 16, y + 16, 0xff233847);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRendererObj.drawString(I18n.format("mindrobot.batteries.title"), 10, 7, 0x83ede3);
        fontRendererObj.drawString(I18n.format("mindrobot.batteries.hint"), 10, 65, 0xd2dde3);
    }
}
