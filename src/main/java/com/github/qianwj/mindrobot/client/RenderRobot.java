package com.github.qianwj.mindrobot.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import com.github.qianwj.mindrobot.MindRobot;

public final class RenderRobot extends RenderLiving {

    private static final ResourceLocation TEXTURE = new ResourceLocation(MindRobot.MODID, "textures/entity/robot.png");

    public RenderRobot() {
        super(new ModelBiped(), 0.45F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
