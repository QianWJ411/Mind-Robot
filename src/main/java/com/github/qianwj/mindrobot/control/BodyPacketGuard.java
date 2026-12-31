package com.github.qianwj.mindrobot.control;

import java.io.IOException;

import net.minecraft.network.INetHandler;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0CPacketInput;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C10PacketCreativeInventoryAction;
import net.minecraft.network.play.client.C11PacketEnchantItem;
import net.minecraft.network.play.client.C12PacketUpdateSign;
import net.minecraft.network.play.client.C13PacketPlayerAbilities;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.client.C17PacketCustomPayload;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

final class BodyPacketGuard extends ChannelInboundHandlerAdapter {

    static final String NAME = "mindrobot_body_guard";

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        context.fireChannelRead(
            message instanceof Packet && isBodyAction(message) ? new GuardedPacket((Packet) message) : message);
    }

    private static boolean isBodyAction(Object packet) {
        return packet instanceof C03PacketPlayer || packet instanceof C02PacketUseEntity
            || packet instanceof C07PacketPlayerDigging
            || packet instanceof C08PacketPlayerBlockPlacement
            || packet instanceof C09PacketHeldItemChange
            || packet instanceof C0APacketAnimation
            || packet instanceof C0BPacketEntityAction
            || packet instanceof C0CPacketInput
            || packet instanceof C0DPacketCloseWindow
            || packet instanceof C0EPacketClickWindow
            || packet instanceof C10PacketCreativeInventoryAction
            || packet instanceof C11PacketEnchantItem
            || packet instanceof C12PacketUpdateSign
            || packet instanceof C13PacketPlayerAbilities
            || packet instanceof C17PacketCustomPayload
                && !"MC|Brand".equals(((C17PacketCustomPayload) packet).func_149559_c())
            || packet instanceof C16PacketClientStatus && ((C16PacketClientStatus) packet).func_149435_c()
                == C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT
            || packet instanceof C01PacketChatMessage && ((C01PacketChatMessage) packet).func_149439_c()
                .startsWith("/");
    }

    /** Transport packets are queued before this runs, so control state is read only on the server thread. */
    private static final class GuardedPacket extends Packet {

        private final Packet original;

        private GuardedPacket(Packet original) {
            this.original = original;
        }

        @Override
        public void processPacket(INetHandler handler) {
            if (!(handler instanceof NetHandlerPlayServer)
                || !RobotControl.INSTANCE.isDriving(((NetHandlerPlayServer) handler).playerEntity)) {
                original.processPacket(handler);
            }
        }

        @Override
        public void readPacketData(PacketBuffer buffer) throws IOException {
            throw new IOException("Internal packet");
        }

        @Override
        public void writePacketData(PacketBuffer buffer) throws IOException {
            throw new IOException("Internal packet");
        }
    }
}
