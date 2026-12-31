package com.github.qianwj.mindrobot.control;

import net.minecraft.entity.player.EntityPlayer;

import com.github.qianwj.mindrobot.MindRobot;
import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.channel.ChannelDirectory.Channel;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Coordinates are private to an authorized wearer. Never put them on broadcast armor NBT. */
public final class DepletionLocation implements IMessage {

    public int x, y, z, dimension;
    private String binding = "";

    public DepletionLocation() {}

    public DepletionLocation(Channel channel) {
        if (channel == null || !channel.depleted) return;
        binding = channel.id;
        x = channel.x;
        y = channel.y;
        z = channel.z;
        dimension = channel.dimension;
    }

    public static DepletionLocation read(EntityPlayer player) {
        DepletionLocation last = MindRobot.proxy.lastLocation(player);
        return last != null && !last.binding.isEmpty() && last.binding.equals(Parts.binding(player)) ? last : null;
    }

    public boolean matches(Channel channel) {
        if (channel == null || !channel.depleted) return binding.isEmpty();
        return binding.equals(channel.id) && x == channel.x
            && y == channel.y
            && z == channel.z
            && dimension == channel.dimension;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        binding = ByteBufUtils.readUTF8String(buffer);
        if (!binding.isEmpty()) {
            x = buffer.readInt();
            y = buffer.readInt();
            z = buffer.readInt();
            dimension = buffer.readInt();
        }
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, binding);
        if (!binding.isEmpty()) buffer.writeInt(x)
            .writeInt(y)
            .writeInt(z)
            .writeInt(dimension);
    }
}
