package com.github.qianwj.mindrobot.control;

import net.minecraft.entity.player.EntityPlayer;

/** Records the body's position in the coordinate system of the current side. */
public final class BodyAnchor {

    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;

    public BodyAnchor(EntityPlayer player) {
        x = player.posX;
        y = player.posY;
        z = player.posZ;
        yaw = player.rotationYaw;
        pitch = player.rotationPitch;
    }

    public void hold(EntityPlayer player) {
        player.ySize = 0;
        player.setPosition(x, y, z);
        player.rotationYaw = player.prevRotationYaw = yaw;
        player.rotationPitch = player.prevRotationPitch = pitch;
        player.renderYawOffset = player.prevRenderYawOffset = yaw;
        player.rotationYawHead = player.prevRotationYawHead = yaw;
        player.motionX = player.motionY = player.motionZ = 0;
    }

    public void holdWithoutInterpolation(EntityPlayer player) {
        hold(player);
        player.lastTickPosX = player.prevPosX = x;
        player.lastTickPosY = player.prevPosY = y;
        player.lastTickPosZ = player.prevPosZ = z;
    }

}
