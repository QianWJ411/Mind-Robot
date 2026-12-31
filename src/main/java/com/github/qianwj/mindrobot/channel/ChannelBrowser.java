package com.github.qianwj.mindrobot.channel;

import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.channel.ChannelDirectory.Channel;
import com.github.qianwj.mindrobot.channel.ChannelDirectory.Squad;
import com.github.qianwj.mindrobot.channel.ChannelNetwork.Action;
import com.github.qianwj.mindrobot.control.RobotControl;
import com.github.qianwj.mindrobot.entity.EntityRobot;

import cpw.mods.fml.common.FMLCommonHandler;

/** A server-created editor is tied to one held chip, one installed chip or the worn helmet. */
final class ChannelBrowser {

    private static int nextSession;
    final int session = ++nextSession;
    private final EntityRobot robot;
    private final boolean chip;
    private String chipId;
    private static final String KEY = "mindrobot.channel.";

    ChannelBrowser(ItemStack held, EntityRobot robot) {
        this.robot = robot;
        chip = held != null || robot != null;
        chipId = robot == null ? BrainChip.id(held) : robot.chipId();
    }

    boolean valid(EntityPlayerMP player) {
        if (!player.isEntityAlive() || player.openContainer != player.inventoryContainer
            || RobotControl.INSTANCE.isDriving(player)) return false;
        if (!chip) return Parts.helmet(player) != null;
        ChannelDirectory directory = ChannelDirectory.get(player.worldObj);
        if (robot != null) {
            Channel installed = directory.channel(chipId);
            return robot.canServiceBatteries(player) && robot.powered()
                && installed != null
                && installed.owner.equals(ChannelService.id(player))
                && chipId.equals(robot.chipId())
                && installed.robot.equals(
                    robot.getUniqueID()
                        .toString());
        }
        // Vanilla replaces the held ItemStack with a copy after right-click.
        ItemStack held = player.getHeldItem();
        return held != null && held.getItem() == Parts.CHIP
            && held.stackSize == 1
            && chipId.equals(BrainChip.id(held))
            && (chipId.isEmpty() || ChannelService.canDeploy(player, held));
    }

    void handle(EntityPlayerMP player, Action request) {
        ChannelDirectory directory = ChannelDirectory.get(player.worldObj);
        String self = ChannelService.id(player);
        ChannelService.refreshHelmet(player);
        String message = perform(player, directory, self, request);
        ChannelService.refreshHelmet(player);
        boolean squad = "list".equals(request.action) ? request.flag : request.squadTab;
        show(player, false, squad, request.page, message);
    }

    private String perform(EntityPlayerMP player, ChannelDirectory directory, String self, Action request) {
        String value = request.value;
        if ("list".equals(request.action)) return "";
        if ("answer".equals(request.action)) {
            if (!directory.answer(self, value, request.flag)) return "denied";
            return request.flag ? "joined" : "declined";
        }
        if (!chip) {
            if ("unbind".equals(request.action)) {
                Parts.setBinding(player, "");
                return "unbound";
            }
            if ("bind".equals(request.action) && Parts.binding(player)
                .isEmpty() && directory.mayUse(self, directory.channel(value))) {
                Parts.setBinding(player, value);
                return "bound";
            }
            return "denied";
        }

        switch (request.action) {
            case "save":
                if (robot == null) {
                    Channel channel = directory.configure(self, chipId, value, request.flag);
                    if (channel == null) return "invalid";
                    chipId = channel.id;
                    BrainChip.configure(player.getHeldItem(), channel.id, channel.name);
                    player.inventory.markDirty();
                } else {
                    if (!directory.editInstalled(
                        self,
                        chipId,
                        robot.getUniqueID()
                            .toString(),
                        value,
                        request.flag)) return "invalid";
                    robot.renameChip(directory.channel(chipId).name);
                }
                return "saved";
            case "create":
                return directory.create(self, value) ? "created" : "invalid";
            case "invite":
                EntityPlayerMP target = FMLCommonHandler.instance()
                    .getMinecraftServerInstance()
                    .getConfigurationManager()
                    .func_152612_a(value.trim());
                if (target == null) return "not_found";
                if (!directory.invite(self, ChannelService.id(target))) return "invite_failed";
                target.addChatMessage(
                    new ChatComponentTranslation(
                        KEY + "invitation",
                        player.getCommandSenderName(),
                        directory.squad(self).name));
                return "sent";
            case "kick":
                return directory.kick(self, value) ? "removed" : "denied";
            case "leave":
                return directory.leave(self) ? "left" : "denied";
            case "disband":
                return directory.disband(self) ? "disbanded" : "denied";
            default:
                return "denied";
        }
    }

    void show(EntityPlayerMP player, boolean opening, boolean squadTab, int page, String result) {
        ChannelDirectory directory = ChannelDirectory.get(player.worldObj);
        ChannelView view = new ChannelView();
        view.self = ChannelService.id(player);
        view.session = session;
        view.opening = opening;
        view.chip = chip;
        view.message = result.isEmpty() ? "" : KEY + result;
        Channel current = directory.channel(chipId);
        if (current != null) {
            view.chipId = current.id;
            view.chipName = current.name;
            view.shared = current.shared;
        }
        Channel bound = directory.channel(Parts.binding(player));
        if (!chip && directory.mayUse(view.self, bound)) {
            view.boundId = bound.id;
            view.boundName = bound.name;
            if (opening) squadTab = bound.shared;
        }
        view.squadTab = squadTab;
        Squad squad = directory.squad(view.self);
        if (squad == null) {
            for (Squad invite : directory.invitations(view.self)) {
                view.invitations.add(
                    new ChannelView.Person(
                        invite.id,
                        invite.name + " / " + directory.playerName(invite.leader),
                        false));
            }
        } else {
            view.squadName = squad.name;
            if (chip) {
                view.leader = squad.leader.equals(view.self);
                for (String member : squad.members) {
                    view.members
                        .add(new ChannelView.Person(member, directory.playerName(member), member.equals(squad.leader)));
                }
            }
        }
        List<Channel> rows = directory.visible(view.self);
        rows.removeIf(c -> c.shared != view.squadTab);
        view.pages = Math.max(1, (rows.size() + ChannelView.PAGE_SIZE - 1) / ChannelView.PAGE_SIZE);
        view.page = Math.max(0, Math.min(page, view.pages - 1));
        int first = view.page * ChannelView.PAGE_SIZE;
        for (int i = first; i < Math.min(rows.size(), first + ChannelView.PAGE_SIZE); i++) {
            Channel entry = rows.get(i);
            String status = entry.robot.isEmpty() ? "docked"
                : entry.depleted ? "depleted" : RobotControl.INSTANCE.isChannelBusy(entry.id) ? "busy" : "idle";
            view.rows.add(
                new ChannelView.Row(
                    entry.id,
                    entry.name,
                    directory.playerName(entry.owner),
                    KEY + status,
                    entry.number));
        }
        ChannelNetwork.send(player, view);
    }
}
