package com.github.qianwj.mindrobot.control;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.qianwj.mindrobot.MindRobot;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

public final class ControlNetwork {

    public static final int FORWARD = 1;
    public static final int BACK = 2;
    public static final int LEFT = 4;
    public static final int RIGHT = 8;
    public static final int JUMP = 16;
    public static final int LEFT_HAND = 32;
    public static final int RIGHT_HAND = 64;
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(MindRobot.MODID);

    private ControlNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(InputHandler.class, Input.class, 0, Side.SERVER);
        CHANNEL.registerMessage(ExitHandler.class, Exit.class, 1, Side.SERVER);
        CHANNEL.registerMessage(StateHandler.class, State.class, 2, Side.CLIENT);
        CHANNEL.registerMessage(ConnectHandler.class, Connect.class, 3, Side.SERVER);
    }

    public static void connect() {
        CHANNEL.sendToServer(new Connect());
    }

    public static class Connect implements IMessage {

        @Override
        public void fromBytes(ByteBuf buffer) {}

        @Override
        public void toBytes(ByteBuf buffer) {}
    }

    public static class ConnectHandler implements IMessageHandler<Connect, IMessage> {

        @Override
        public IMessage onMessage(Connect message, MessageContext context) {
            RobotControl.INSTANCE.connect(context.getServerHandler().playerEntity);
            return null;
        }
    }

    public static void sendInput(int session, int keys, float yaw, float pitch) {
        CHANNEL.sendToServer(new Input(session, keys, yaw, pitch));
    }

    public static void requestExit(int session) {
        CHANNEL.sendToServer(new Exit(session));
    }

    static void sendState(EntityPlayerMP player, int session, int robotId) {
        CHANNEL.sendTo(new State(session, robotId), player);
    }

    public static class Input implements IMessage {

        private int session;
        private int keys;
        private float yaw;
        private float pitch;

        public Input() {}

        Input(int session, int keys, float yaw, float pitch) {
            this.session = session;
            this.keys = keys;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        @Override
        public void fromBytes(ByteBuf buffer) {
            session = buffer.readInt();
            keys = buffer.readUnsignedByte();
            yaw = buffer.readFloat();
            pitch = buffer.readFloat();
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            buffer.writeInt(session)
                .writeByte(keys)
                .writeFloat(yaw)
                .writeFloat(pitch);
        }
    }

    public static class Exit implements IMessage {

        private int session;

        public Exit() {}

        Exit(int session) {
            this.session = session;
        }

        @Override
        public void fromBytes(ByteBuf buffer) {
            session = buffer.readInt();
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            buffer.writeInt(session);
        }
    }

    public static class State implements IMessage {

        private int session;
        private int robotId;

        public State() {}

        State(int session, int robotId) {
            this.session = session;
            this.robotId = robotId;
        }

        @Override
        public void fromBytes(ByteBuf buffer) {
            session = buffer.readInt();
            robotId = buffer.readInt();
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            buffer.writeInt(session)
                .writeInt(robotId);
        }
    }

    public static class InputHandler implements IMessageHandler<Input, IMessage> {

        @Override
        public IMessage onMessage(Input message, MessageContext context) {
            RobotControl.INSTANCE.input(
                context.getServerHandler().playerEntity,
                message.session,
                message.keys,
                message.yaw,
                message.pitch);
            return null;
        }
    }

    public static class ExitHandler implements IMessageHandler<Exit, IMessage> {

        @Override
        public IMessage onMessage(Exit message, MessageContext context) {
            RobotControl.INSTANCE.requestExit(context.getServerHandler().playerEntity, message.session);
            return null;
        }
    }

    public static class StateHandler implements IMessageHandler<State, IMessage> {

        @Override
        public IMessage onMessage(State message, MessageContext context) {
            MindRobot.proxy.updateControlView(message.session, message.robotId);
            return null;
        }
    }
}
