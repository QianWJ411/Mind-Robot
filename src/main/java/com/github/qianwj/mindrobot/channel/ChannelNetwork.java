package com.github.qianwj.mindrobot.channel;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.qianwj.mindrobot.MindRobot;
import com.github.qianwj.mindrobot.control.DepletionLocation;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

public final class ChannelNetwork {

    private static final SimpleNetworkWrapper NET = NetworkRegistry.INSTANCE.newSimpleChannel("mindrobot_channel");

    private ChannelNetwork() {}

    public static void register() {
        NET.registerMessage(ActionHandler.class, Action.class, 0, Side.SERVER);
        NET.registerMessage(ViewHandler.class, ChannelView.class, 1, Side.CLIENT);
        NET.registerMessage(LocationHandler.class, DepletionLocation.class, 2, Side.CLIENT);
    }

    public static void openHelmet() {
        NET.sendToServer(new Action(0, "helmet", "", false, false, 0));
    }

    public static void request(ChannelView view, String action, String value, boolean flag, int page) {
        NET.sendToServer(new Action(view.session, action, value, flag, view.squadTab, page));
    }

    static void send(EntityPlayerMP player, IMessage view) {
        NET.sendTo(view, player);
    }

    public static final class Action implements IMessage {

        int session, page;
        boolean flag, squadTab;
        String action, value;

        public Action() {}

        Action(int session, String action, String value, boolean flag, boolean squadTab, int page) {
            this.session = session;
            this.action = action;
            this.value = value;
            this.flag = flag;
            this.squadTab = squadTab;
            this.page = page;
        }

        @Override
        public void fromBytes(ByteBuf in) {
            session = in.readInt();
            page = in.readInt();
            flag = in.readBoolean();
            squadTab = in.readBoolean();
            action = ByteBufUtils.readUTF8String(in);
            value = ByteBufUtils.readUTF8String(in);
        }

        @Override
        public void toBytes(ByteBuf out) {
            out.writeInt(session)
                .writeInt(page)
                .writeBoolean(flag)
                .writeBoolean(squadTab);
            ByteBufUtils.writeUTF8String(out, action);
            ByteBufUtils.writeUTF8String(out, value);
        }
    }

    public static final class ActionHandler implements IMessageHandler<Action, IMessage> {

        @Override
        public IMessage onMessage(Action message, MessageContext context) {
            if (message.action.length() <= 12 && message.value.length() <= 64) {
                ChannelService.handle(context.getServerHandler().playerEntity, message);
            }
            return null;
        }
    }

    public static final class ViewHandler implements IMessageHandler<ChannelView, IMessage> {

        @Override
        public IMessage onMessage(ChannelView view, MessageContext context) {
            MindRobot.proxy.showChannels(view);
            return null;
        }
    }

    public static final class LocationHandler implements IMessageHandler<DepletionLocation, IMessage> {

        @Override
        public IMessage onMessage(DepletionLocation location, MessageContext context) {
            MindRobot.proxy.updateLocation(location);
            return null;
        }
    }
}
