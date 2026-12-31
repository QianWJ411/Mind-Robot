package com.github.qianwj.mindrobot.client;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;

import com.github.qianwj.mindrobot.power.GeneratorContainer;
import com.github.qianwj.mindrobot.power.GeneratorPower;

public final class GeneratorScreen extends GuiContainer {

    private final GeneratorContainer generator;

    public GeneratorScreen(GeneratorContainer generator) {
        super(generator);
        this.generator = generator;
        xSize = 176;
        ySize = 188;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        int x = guiLeft;
        int y = guiTop;
        drawRect(x, y, x + xSize, y + ySize, 0xff536878);
        drawRect(x + 1, y + 1, x + xSize - 1, y + ySize - 1, 0xff132331);
        drawRect(x + 8, y + 21, x + 168, y + 22, 0xffa8673d);
        drawRect(x + 8, y + 88, x + 168, y + 89, 0xff354c5a);
        for (Object value : inventorySlots.inventorySlots) {
            Slot slot = (Slot) value;
            int sx = x + slot.xDisplayPosition;
            int sy = y + slot.yDisplayPosition;
            drawRect(sx - 1, sy - 1, sx + 17, sy + 17, 0xff48616e);
            drawRect(sx, sy, sx + 16, sy + 16, 0xff233847);
        }
        int width = 88 * generator.energy() / GeneratorPower.CAPACITY_EU;
        drawRect(x + 78, y + 64, x + 168, y + 70, 0xff48616e);
        drawRect(x + 79, y + 65, x + 167, y + 69, 0xff233847);
        if (width > 0) drawRect(x + 79, y + 65, x + 79 + width, y + 69, 0xff58cdb9);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRendererObj.drawString(I18n.format("tile.mindrobot.fuel_generator.name"), 8, 8, 0xffd093);
        drawSlotLabel("mindrobot.generator.fuel", 24);
        drawSlotLabel("mindrobot.generator.return", 55);
        int eu = generator.production();
        String mode = eu > 0 ? I18n.format("mindrobot.generator.burning", eu) : I18n.format("mindrobot.generator.idle");
        fontRendererObj.drawString(mode, 78, 31, eu > 0 ? 0xffd093 : 0xd2dde3);
        fontRendererObj.drawString(
            I18n.format("mindrobot.generator.stored", generator.energy(), GeneratorPower.CAPACITY_EU),
            78,
            52,
            0xd2dde3);
        fontRendererObj
            .drawString(I18n.format("mindrobot.generator.seconds", generator.fuelSeconds()), 8, 76, 0x9bb5c1);
        fontRendererObj.drawString(I18n.format("container.inventory"), 8, 93, 0xd2dde3);
    }

    private void drawSlotLabel(String translation, int center) {
        String label = I18n.format(translation);
        fontRendererObj.drawString(label, center - fontRendererObj.getStringWidth(label) / 2, 39, 0xd2dde3);
    }
}
