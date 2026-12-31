package com.github.qianwj.mindrobot.client;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import com.github.qianwj.mindrobot.Config;
import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.control.DepletionLocation;

final class HelmetWheel extends GuiScreen {

    enum Action {
        CONNECT,
        SETTINGS,
        EXIT,
        NIGHT_VISION,
        STATUS
    }

    private final RobotControlClient control;
    private boolean driving;
    private Action[] actions;
    private int selection = -1;

    HelmetWheel(RobotControlClient control) {
        this.control = control;
        refreshActions();
    }

    private void refreshActions() {
        driving = control.isDriving();
        Action connection = driving ? Action.EXIT : Action.CONNECT;
        Set<Action> ordered = new LinkedHashSet<>();
        for (String id : Config.helmetWheel()) {
            switch (id.trim()) {
                case "connection":
                    ordered.add(connection);
                    break;
                case "night_vision":
                    ordered.add(Action.NIGHT_VISION);
                    break;
                case "settings":
                    if (!driving) ordered.add(Action.SETTINGS);
                    break;
                case "status":
                    if (driving) ordered.add(Action.STATUS);
                    break;
                default:
                    break;
            }
        }
        ordered.add(connection);
        // Existing configs predate the channel browser. Keep binding reachable on every client.
        if (!driving) ordered.add(Action.SETTINGS);
        actions = ordered.toArray(new Action[0]);
        selection = -1;
    }

    @Override
    public void initGui() {
        Mouse.setCursorPosition(mc.displayWidth / 2, mc.displayHeight / 2);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        if (!Display.isActive() || mc.thePlayer == null
            || !mc.thePlayer.isEntityAlive()
            || Parts.helmet(mc.thePlayer) == null) {
            mc.displayGuiScreen(null);
            return;
        }
        if (control.isDriving() != driving) {
            refreshActions();
            initGui();
        }
        if (!control.wheelHeld()) {
            int chosen = selection;
            mc.displayGuiScreen(null);
            if (chosen >= 0) control.choose(actions[chosen]);
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (key == 1) mc.displayGuiScreen(null);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        int cx = width / 2;
        int cy = height / 2;
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        DepletionLocation last = driving ? null : control.lastDepletion();
        String title = last == null ? "" : I18n.format("mindrobot.ui.power_depleted");
        String coordinates = last == null ? "" : I18n.format("mindrobot.ui.last_coordinates", last.x, last.y, last.z);
        String dimension = last == null ? "" : I18n.format("mindrobot.ui.last_dimension", last.dimension);
        int badgeHalfWidth = last == null ? 0
            : 6 + Math.max(
                fontRendererObj.getStringWidth(title),
                Math.max(fontRendererObj.getStringWidth(coordinates), fontRendererObj.getStringWidth(dimension))) / 2;
        double step = 2 * Math.PI / actions.length;
        double angle = Math.atan2(dy, dx) + Math.PI / 2 + step / 2;
        boolean inCenter = dx * dx + dy * dy < 19 * 19
            || last != null && Math.abs(dx) <= badgeHalfWidth && Math.abs(dy) <= 21;
        selection = inCenter ? -1 : (int) ((angle + 2 * Math.PI) % (2 * Math.PI) / step);
        drawRect(0, 0, width, height, 0x45030c13);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        for (int i = 0; i < actions.length; ++i) {
            double start = i * step - Math.PI / 2 - step / 2 + 0.025;
            double end = start + step - 0.05;
            arc(cx, cy, last == null ? 25 : 29, 84, start, end, selection == i ? 0xe5297882 : 0xe619303f);
            arc(cx, cy, 84, 86, start, end, selection == i ? 0xff82fff0 : 0xff557580);
        }
        GL11.glPopAttrib();
        for (int i = 0; i < actions.length; ++i) {
            double center = i * step - Math.PI / 2;
            int x = cx + (int) (Math.cos(center) * 48);
            int y = cy + (int) (Math.sin(center) * 54);
            if (actions.length == 3 && i > 0) y = cy + 35;
            List<String> lines = fontRendererObj.listFormattedStringToWidth(label(actions[i]), 62);
            y -= lines.size() * 5 - 1;
            for (String line : lines) {
                drawCenteredString(fontRendererObj, line, x, y, selection == i ? 0xffffff : 0xbbd5df);
                y += 10;
            }
        }
        if (last == null) {
            drawCenteredString(fontRendererObj, I18n.format("mindrobot.ui.cancel"), cx, cy - 4, 0xeeeeee);
        } else {
            drawRect(cx - badgeHalfWidth, cy - 21, cx + badgeHalfWidth + 1, cy + 21, 0xff4d7884);
            drawRect(cx - badgeHalfWidth + 1, cy - 20, cx + badgeHalfWidth, cy + 20, 0xea112530);
            drawCenteredString(fontRendererObj, title, cx, cy - 16, 0xffa274);
            drawCenteredString(fontRendererObj, coordinates, cx, cy - 4, 0xf0fbff);
            drawCenteredString(fontRendererObj, dimension, cx, cy + 8, 0xbbd5df);
        }
        drawCenteredString(fontRendererObj, I18n.format("mindrobot.ui.release"), cx, cy - 102, 0xccffff);
    }

    private String label(Action action) {
        switch (action) {
            case SETTINGS:
                return I18n.format("mindrobot.ui.settings");
            case NIGHT_VISION:
                return I18n.format(control.nightVision() ? "mindrobot.ui.night_off" : "mindrobot.ui.night_on");
            case STATUS:
                return I18n.format("mindrobot.ui.status");
            case CONNECT:
                return I18n.format("mindrobot.ui.connect");
            default:
                return I18n.format("mindrobot.ui.exit");
        }
    }

    private static void arc(int cx, int cy, int inner, int outer, double start, double end, int color) {
        Tessellator t = Tessellator.instance;
        t.startDrawing(GL11.GL_TRIANGLE_STRIP);
        t.setColorRGBA_I(color & 0xffffff, color >>> 24);
        for (int i = 0; i <= 64; ++i) {
            double a = start + (end - start) * i / 64;
            t.addVertex(cx + Math.cos(a) * inner, cy + Math.sin(a) * inner, 0);
            t.addVertex(cx + Math.cos(a) * outer, cy + Math.sin(a) * outer, 0);
        }
        t.draw();
    }
}
