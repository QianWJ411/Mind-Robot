package com.github.qianwj.mindrobot.client;

import java.util.Arrays;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.channel.ChannelNetwork;
import com.github.qianwj.mindrobot.channel.ChannelView;
import com.github.qianwj.mindrobot.channel.ChannelView.Person;
import com.github.qianwj.mindrobot.channel.ChannelView.Row;

public final class ChannelScreen extends GuiScreen {

    private static final int WIDTH = 304;
    private static final int HEIGHT = 222;
    private static final int TEXT = 0xd8e8ee;
    private static final int MUTED = 0x97b7c7;
    private static final int ACCENT = 0x83ede3;
    private static final int WARN = 0xffb389;
    private static final int CHANNEL_Y = 80;
    private static final int PEOPLE_Y = 108;
    private static final int PEOPLE_PER_PAGE = 4;

    private enum Tab {
        CHIP,
        PRIVATE,
        SQUAD,
        TEAM
    }

    private ChannelView view;
    private Tab tab;
    private int left, top;
    private GuiTextField channelName, teamInput;
    private boolean shared;
    private String selected = "";
    private String confirm = "";
    private int peoplePage;
    private int messageTicks;
    private List<String> tooltip;
    private GuiButton submit;

    private ChannelScreen(ChannelView view) {
        this.view = view;
        tab = view.chip ? Tab.CHIP : view.squadTab ? Tab.SQUAD : Tab.PRIVATE;
        shared = view.shared;
        selected = view.boundId;
    }

    public static void show(ChannelView view) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || !mc.thePlayer.isEntityAlive()) return;
        if (view.opening) {
            if (mc.currentScreen == null) mc.displayGuiScreen(new ChannelScreen(view));
        } else if (mc.currentScreen instanceof ChannelScreen) {
            ChannelScreen screen = (ChannelScreen) mc.currentScreen;
            if (screen.view.session == view.session && screen.view.chip == view.chip) screen.update(view);
        }
    }

    private void update(ChannelView next) {
        if (!view.squadName.equals(next.squadName)) {
            teamInput.setText("");
            selected = "";
            peoplePage = 0;
        }
        if (next.squadName.isEmpty()) shared = false;
        if (!view.chipName.equals(next.chipName)) channelName.setText(next.chipName);
        view = next;
        messageTicks = view.message.isEmpty() ? 0 : 90;
        if (tab == Tab.SQUAD || tab == Tab.PRIVATE) {
            tab = view.squadTab ? Tab.SQUAD : Tab.PRIVATE;
        }
        peoplePage = Math.min(peoplePage, peoplePages() - 1);
        confirm = "";
        configureButtons();
    }

    private static String tr(String key, Object... args) {
        return I18n.format("mindrobot.channels." + key, args);
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        channelName = field(282, channelName == null ? view.chipName : channelName.getText());
        teamInput = field(189, teamInput == null ? "" : teamInput.getText());
        if (tab == Tab.CHIP) channelName.setFocused(true);
        configureButtons();
    }

    private GuiTextField field(int width, String value) {
        GuiTextField field = new GuiTextField(fontRendererObj, left + 11, top + 71, width, 16);
        field.setMaxStringLength(20);
        field.setTextColor(TEXT);
        field.setText(value);
        return field;
    }

    private boolean inSquad() {
        return !view.squadName.isEmpty();
    }

    private boolean showPeople() {
        return tab == Tab.TEAM || tab == Tab.SQUAD && !view.chip && !inSquad() && !view.invitations.isEmpty();
    }

    private List<Person> people() {
        return inSquad() ? view.members : view.invitations;
    }

    private int peoplePages() {
        return Math.max(1, (people().size() + PEOPLE_PER_PAGE - 1) / PEOPLE_PER_PAGE);
    }

    private GuiTextField input() {
        if (tab == Tab.CHIP) return channelName;
        if (tab == Tab.TEAM && (!inSquad() || view.leader)) return teamInput;
        return null;
    }

    private void switchTab(Tab next) {
        if (tab == next) return;
        selected = "";
        confirm = "";
        messageTicks = 0;
        peoplePage = 0;
        tab = next;
        if (tab == Tab.PRIVATE || tab == Tab.SQUAD) {
            ChannelNetwork.request(view, "list", "", tab == Tab.SQUAD, 0);
        }
        if (input() != null) input().setFocused(true);
        configureButtons();
    }

    private void command(String action, String value, boolean flag) {
        ChannelNetwork.request(view, action, value, flag, view.page);
    }

    private void destructive(String action) {
        if (action.equals(confirm)) {
            command(action, action.equals("kick") ? selected : "", false);
            confirm = "";
        } else {
            confirm = action;
        }
        configureButtons();
    }

    private void configureButtons() {
        buttonList.clear();
        submit = null;
        button(0, 213, 4, 57, tr("refresh"), () -> command("list", "", view.squadTab));
        button(1, 274, 4, 20, "X", () -> mc.displayGuiScreen(null));
        int w = view.chip ? 68 : 140;
        int start = view.chip ? 82 : 10;
        if (view.chip) {
            tabButton(2, 10, w, "chip", Tab.CHIP);
            tabButton(5, 226, w, "team", Tab.TEAM);
        }
        tabButton(3, start, w, "private", Tab.PRIVATE);
        tabButton(4, start + w + 4, w, "squad", Tab.SQUAD);
        if (tab == Tab.CHIP) {
            button(6, 10, 114, 140, tr("private"), () -> setShared(false)).selected = !shared;
            ActionButton squad = button(7, 154, 114, 140, tr("squad"), () -> setShared(true));
            squad.selected = shared;
            squad.enabled = inSquad();
            submit = button(
                8,
                186,
                174,
                108,
                tr("save"),
                () -> command(
                    "save",
                    channelName.getText()
                        .trim(),
                    shared));
        } else if (showPeople()) {
            peopleButtons();
        } else {
            pager(view.page, view.pages);
            if (!view.chip) {
                button(9, 111, 174, 89, tr("bind"), () -> command("bind", selected, false)).enabled = view.boundId
                    .isEmpty() && selectedChannel() != null;
                button(10, 205, 174, 89, tr("unbind"), () -> command("unbind", "", false)).enabled = !view.boundId
                    .isEmpty();
            }
        }
        updateSubmit();
    }

    private void setShared(boolean value) {
        shared = value;
        configureButtons();
    }

    private void peopleButtons() {
        pager(peoplePage, peoplePages());
        if (tab == Tab.TEAM && (!inSquad() || view.leader)) {
            String action = inSquad() ? "invite" : "create";
            teamInput.setMaxStringLength(inSquad() ? 16 : 20);
            submit = button(
                11,
                207,
                70,
                87,
                tr(action),
                () -> command(
                    action,
                    teamInput.getText()
                        .trim(),
                    false));
        }
        Person person = selectedPerson();
        if (!inSquad()) {
            button(12, 111, 174, 89, tr("accept"), () -> command("answer", selected, true)).enabled = person != null;
            button(13, 205, 174, 89, tr("decline"), () -> command("answer", selected, false)).enabled = person != null;
        } else {
            if (view.leader) {
                destructiveButton(14, 111, "kick").enabled = person != null && !person.leader
                    && !view.self.equals(person.id);
            }
            destructiveButton(15, 205, view.leader ? "disband" : "leave");
        }
    }

    private ActionButton destructiveButton(int id, int x, String action) {
        ActionButton result = button(
            id,
            x,
            174,
            89,
            tr(action.equals(confirm) ? "confirm" : action),
            () -> destructive(action));
        result.warning = action.equals(confirm);
        return result;
    }

    private void updateSubmit() {
        if (submit != null) submit.enabled = !input().getText()
            .trim()
            .isEmpty();
    }

    private void pager(int page, int pages) {
        button(16, 10, 174, 20, "<", () -> changePage(-1)).enabled = page > 0;
        button(17, 80, 174, 20, ">", () -> changePage(1)).enabled = page + 1 < pages;
    }

    private void changePage(int delta) {
        int page = (showPeople() ? peoplePage : view.page) + delta;
        if (page < 0 || page >= (showPeople() ? peoplePages() : view.pages)) return;
        selected = "";
        confirm = "";
        if (showPeople()) {
            peoplePage = page;
        } else {
            ChannelNetwork.request(view, "list", "", view.squadTab, page);
        }
        configureButtons();
    }

    private void tabButton(int id, int x, int w, String key, Tab target) {
        ActionButton button = button(id, x, 27, w, tr(key), () -> switchTab(target));
        button.selected = tab == target;
    }

    private ActionButton button(int id, int x, int y, int w, String label, Runnable action) {
        ActionButton button = new ActionButton(id, left + x, top + y, w, label, action);
        buttonList.add(button);
        return button;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button instanceof ActionButton && button.enabled) ((ActionButton) button).action.run();
    }

    private Row selectedChannel() {
        if ((tab == Tab.SQUAD) != view.squadTab) return null;
        for (Row row : view.rows) if (selected.equals(row.id)) return row;
        return null;
    }

    private Person selectedPerson() {
        for (Person person : people()) if (selected.equals(person.id)) return person;
        return null;
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (key == Keyboard.KEY_ESCAPE && !confirm.isEmpty()) {
            confirm = "";
            configureButtons();
            return;
        }
        GuiTextField field = input();
        if (field != null && field.isFocused()) {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                actionPerformed(submit);
                return;
            }
            if (field.textboxKeyTyped(typed, key)) {
                updateSubmit();
                return;
            }
        }
        super.keyTyped(typed, key);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (input() != null) input().mouseClicked(mouseX, mouseY, button);
        if (button == 0 && mouseX >= left + 10 && mouseX < left + 294) {
            int y = mouseY - top;
            if (showPeople() && y >= PEOPLE_Y && y < PEOPLE_Y + PEOPLE_PER_PAGE * 15) {
                int index = peoplePage * PEOPLE_PER_PAGE + (y - PEOPLE_Y) / 15;
                if (index < people().size()) select(people().get(index).id);
            } else if (!showPeople() && tab != Tab.CHIP
                && (tab == Tab.SQUAD) == view.squadTab
                && y >= CHANNEL_Y
                && y < CHANNEL_Y + view.rows.size() * 17) {
                    select(view.rows.get((y - CHANNEL_Y) / 17).id);
                }
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    private void select(String id) {
        selected = id;
        confirm = "";
        messageTicks = 0;
        configureButtons();
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int scroll = Mouse.getEventDWheel();
        if (scroll != 0 && tab != Tab.CHIP) changePage(scroll > 0 ? -1 : 1);
    }

    @Override
    public void updateScreen() {
        if (mc.thePlayer == null || !mc.thePlayer.isEntityAlive() || !view.chip && Parts.helmet(mc.thePlayer) == null) {
            mc.displayGuiScreen(null);
            return;
        }
        if (messageTicks > 0) messageTicks--;
        if (input() != null) input().updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (mc.thePlayer != null && mc.theWorld != null) ChannelNetwork.request(view, "close", "", false, 0);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        tooltip = null;
        drawDefaultBackground();
        box(0, 0, WIDTH, HEIGHT, 0xff536878);
        box(1, 1, WIDTH - 2, HEIGHT - 2, 0xff132331);
        box(10, 48, 284, 1, 0xff348e98);
        box(10, 199, 284, 1, 0xff354c5a);
        label(tr(view.chip ? "chip_title" : "helmet_title"), 10, 9, 198, ACCENT);
        if (tab == Tab.CHIP) {
            drawChip();
        } else if (showPeople()) {
            drawPeople(mouseX, mouseY);
        } else {
            drawChannels(mouseX, mouseY);
        }
        if (tab != Tab.CHIP) {
            int page = showPeople() ? peoplePage : view.page;
            int pages = showPeople() ? peoplePages() : view.pages;
            drawCenteredString(fontRendererObj, (page + 1) + "/" + pages, left + 55, top + 179, MUTED);
        }
        if (input() != null) input().drawTextBox();
        label(footer(), 10, 206, 284, !confirm.isEmpty() ? WARN : messageTicks > 0 ? TEXT : MUTED);
        super.drawScreen(mouseX, mouseY, partial);
        if (tooltip != null) drawHoveringText(tooltip, mouseX, mouseY, fontRendererObj);
    }

    private void drawChip() {
        label(tr("channel_name"), 10, 56, 284, TEXT);
        label(tr("visibility"), 10, 100, 284, TEXT);
        label(tr(shared ? "shared_with" : "owner_only", view.squadName), 10, 143, 284, MUTED);
        label(view.chipName.isEmpty() ? tr("new_chip") : tr("current", view.chipName), 10, 179, 170, ACCENT);
    }

    private void drawChannels(int mouseX, int mouseY) {
        String name = view.chip ? view.chipName : view.boundName;
        String current = name.isEmpty() ? tr(view.chip ? "new_chip" : "not_bound")
            : tr(view.chip ? "current" : "bound", name);
        label(current, 10, 55, tab == Tab.SQUAD ? 175 : 284, ACCENT);
        if (tab == Tab.SQUAD) label(view.squadName, 190, 55, 104, MUTED);
        label("#", 15, 68, 26, MUTED);
        label(tr("channel"), 45, 68, 94, MUTED);
        label(tr("owner"), 144, 68, 78, MUTED);
        label(tr("state"), 228, 68, 63, MUTED);
        if ((tab == Tab.SQUAD) != view.squadTab) return;
        if (view.rows.isEmpty()) {
            String key = tab == Tab.SQUAD ? inSquad() ? "none_shared" : "no_squad" : "empty";
            drawCenteredString(fontRendererObj, tr(key), left + WIDTH / 2, top + 117, MUTED);
        }
        int y = CHANNEL_Y;
        for (Row row : view.rows) {
            boolean over = rowBackground(row.id, y, 16, mouseX, mouseY);
            boolean currentRow = row.id.equals(view.chip ? view.chipId : view.boundId);
            if (currentRow) box(10, y, 2, 16, 0xff83ede3);
            label(String.valueOf(row.number), 15, y + 4, 27, MUTED);
            label(row.name, 45, y + 4, 94, currentRow ? ACCENT : TEXT);
            label(row.owner, 144, y + 4, 78, MUTED);
            String status = I18n.format(row.status);
            int color = "mindrobot.channel.depleted".equals(row.status) ? WARN
                : "mindrobot.channel.idle".equals(row.status) ? ACCENT : TEXT;
            label(status, 228, y + 4, 63, color);
            if (over && (fontRendererObj.getStringWidth(row.name) > 94 || fontRendererObj.getStringWidth(row.owner) > 78
                || fontRendererObj.getStringWidth(status) > 63
                || fontRendererObj.getStringWidth(String.valueOf(row.number)) > 27)) {
                tooltip = Arrays.asList("#" + row.number + "  " + row.name, row.owner, status);
            }
            y += 17;
        }
        if (view.chip && selectedChannel() != null) label(selectedChannel().name, 111, 179, 183, ACCENT);
    }

    private void drawPeople(int mouseX, int mouseY) {
        if (tab == Tab.SQUAD) {
            label(view.boundName.isEmpty() ? tr("not_bound") : tr("bound", view.boundName), 10, 56, 284, ACCENT);
            label(tr("no_squad"), 10, 75, 284, MUTED);
        } else {
            label(inSquad() ? tr("members_of", view.squadName) : tr("squad_name"), 10, 56, 173, TEXT);
            if (inSquad() && !view.leader) label(tr("leader_hint"), 10, 75, 284, MUTED);
            else if (inSquad()) label(tr("player_name"), 189, 56, 105, MUTED);
        }
        label(tr(inSquad() ? "members" : "invitations", people().size()), 10, 96, 284, MUTED);
        int start = peoplePage * PEOPLE_PER_PAGE;
        if (people().isEmpty())
            drawCenteredString(fontRendererObj, tr("no_invites"), left + WIDTH / 2, top + 133, MUTED);
        for (int i = start; i < Math.min(start + PEOPLE_PER_PAGE, people().size()); i++) {
            Person person = people().get(i);
            int y = PEOPLE_Y + (i - start) * 15;
            boolean over = rowBackground(person.id, y, 14, mouseX, mouseY);
            label(person.name, 15, y + 3, 211, TEXT);
            if (over && fontRendererObj.getStringWidth(person.name) > 211)
                tooltip = fontRendererObj.listFormattedStringToWidth(person.name, 150);
            if (inSquad())
                label(tr(person.leader ? "leader" : "member"), 233, y + 3, 58, person.leader ? ACCENT : MUTED);
        }
    }

    private boolean rowBackground(String id, int y, int h, int mouseX, int mouseY) {
        boolean over = mouseX >= left + 10 && mouseX < left + 294 && mouseY >= top + y && mouseY < top + y + h;
        box(10, y, 284, h, selected.equals(id) ? 0xff24616c : over ? 0xff2c4c60 : 0xff1c3343);
        return over;
    }

    private String footer() {
        if (!confirm.isEmpty()) return tr("confirm_" + confirm);
        if (messageTicks > 0) return I18n.format(view.message);
        if (tab == Tab.CHIP) return tr(inSquad() ? "save_hint" : "create_hint");
        if (showPeople()) return tr(inSquad() ? "share_hint" : "accept_hint");
        if (view.chip) return tr("browse_hint");
        return tr(view.boundId.isEmpty() ? "bind_hint" : "unbind_hint");
    }

    private void box(int x, int y, int w, int h, int color) {
        drawRect(left + x, top + y, left + x + w, top + y + h, color);
    }

    private void label(String text, int x, int y, int max, int color) {
        String visible = fontRendererObj.getStringWidth(text) <= max ? text
            : fontRendererObj.trimStringToWidth(text, max - fontRendererObj.getStringWidth("...")) + "...";
        fontRendererObj.drawString(visible, left + x, top + y, color);
    }

    private static final class ActionButton extends GuiButton {

        private final Runnable action;
        private boolean selected;
        private boolean warning;

        ActionButton(int id, int x, int y, int width, String label, Runnable action) {
            super(id, x, y, width, 18, label);
            this.action = action;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) return;
            field_146123_n = mousePressed(mc, mouseX, mouseY);
            int edge = warning ? 0xfff69a63 : selected || field_146123_n ? 0xff64c9c9 : 0xff426479;
            int fill = !enabled ? 0xff192c3b
                : warning ? 0xff763d35 : field_146123_n ? 0xff336776 : selected ? 0xff205563 : 0xff233f51;
            drawRect(xPosition, yPosition, xPosition + width, yPosition + height, edge);
            drawRect(xPosition + 1, yPosition + 1, xPosition + width - 1, yPosition + height - 1, fill);
            drawCenteredString(
                mc.fontRenderer,
                displayString,
                xPosition + width / 2,
                yPosition + 5,
                !enabled ? 0x738b97 : selected ? ACCENT : TEXT);
        }
    }
}
