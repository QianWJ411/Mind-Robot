package com.github.qianwj.mindrobot.client;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;

import com.github.qianwj.mindrobot.assembly.AssemblyContainer;
import com.github.qianwj.mindrobot.assembly.RobotShell;
import com.github.qianwj.mindrobot.power.PowerCells;

public final class AssemblyScreen extends GuiContainer {

    private static final String[] SLOT_NAMES = { "frame", null, "legs", "left", "right", "buffer" };
    private static final String[] ACTIONS = { "deploy", "dock" };
    private final AssemblyContainer assembly;

    public AssemblyScreen(AssemblyContainer container) {
        super(container);
        assembly = container;
        xSize = 214;
        ySize = 217;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        for (int i = 0; i < ACTIONS.length; ++i) {
            buttonList.add(new GuiButton(i, guiLeft + 10 + 99 * i, guiTop + 112, 95, 20, label(ACTIONS[i])));
        }
    }

    private static String label(String key) {
        return I18n.format("mindrobot.ui." + key);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        mc.playerController.sendEnchantPacket(inventorySlots.windowId, button.id);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        int x = guiLeft;
        int y = guiTop;
        drawRect(x, y, x + xSize, y + ySize, 0xff536878);
        drawRect(x + 1, y + 1, x + xSize - 1, y + ySize - 1, 0xff132331);
        drawRect(x + 9, y + 20, x + xSize - 9, y + 21, 0xff348e98);
        drawRect(x + 9, y + 135, x + xSize - 9, y + 136, 0xff354c5a);
        for (Object value : inventorySlots.inventorySlots) {
            Slot slot = (Slot) value;
            int sx = x + slot.xDisplayPosition;
            int sy = y + slot.yDisplayPosition;
            boolean available = slot.func_111238_b();
            drawRect(sx - 1, sy - 1, sx + 17, sy + 17, available ? 0xff48616e : 0xff2c3f4b);
            drawRect(sx, sy, sx + 16, sy + 16, available ? 0xff233847 : 0xff192a36);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRendererObj.drawString(I18n.format("tile.mindrobot.assembly_bench.name"), 10, 7, 0x83ede3);
        Slot shell = assembly.getSlot(AssemblyContainer.SHELL);
        if (shell.getHasStack()) {
            float points = RobotShell.remaining(shell.getStack());
            String value = RobotShell.display(points) + " / " + RobotShell.MAX;
            fontRendererObj.drawString(
                value,
                xSize - 10 - fontRendererObj.getStringWidth(value),
                7,
                points <= RobotShell.MAX / 4F ? 0xffa275 : 0x83ede3);
        }
        drawCenteredString(
            fontRendererObj,
            label("shell"),
            AssemblyContainer.slotX(AssemblyContainer.SHELL) + 8,
            23,
            0x83ede3);
        drawCenteredString(
            fontRendererObj,
            label("chip"),
            AssemblyContainer.slotX(AssemblyContainer.CHIP) + 8,
            23,
            0x83ede3);
        for (int i = 0; i < SLOT_NAMES.length; ++i) {
            if (SLOT_NAMES[i] == null) continue;
            int color = i == AssemblyContainer.BUFFER && !PowerCells.hasGregTech() ? 0x849baa : 0xd2dde3;
            drawCenteredString(fontRendererObj, label(SLOT_NAMES[i]), AssemblyContainer.slotX(i) + 8, 23, color);
        }
        PowerCells.Rating rating = assembly.rating();
        String power = rating == null ? label("invalid_power")
            : rating.isBuffered() ? I18n.format("mindrobot.ui.power_slots", rating.slots, rating.voltage)
                : I18n.format("mindrobot.ui.native_power_slots", rating.slots);
        drawCenteredString(fontRendererObj, power, xSize / 2, 98, 0x83ede3);
    }
}
