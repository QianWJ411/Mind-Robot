package com.github.qianwj.mindrobot.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

import com.github.qianwj.mindrobot.power.CableBlock;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;

public final class CableRenderer implements ISimpleBlockRenderingHandler {

    private static final float[] SHADE = { 0.5F, 1F, 0.8F, 0.8F, 0.6F, 0.6F };
    private final int id;

    public CableRenderer(int id) {
        this.id = id;
    }

    @Override
    public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId,
        RenderBlocks renderer) {
        int mask = ((CableBlock) block).connections(world, x, y, z);
        Tessellator tessellator = Tessellator.instance;
        tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
        for (int part = 0; part <= CableBlock.CORE; part++) {
            if (part != CableBlock.CORE && (mask & (1 << part)) == 0) continue;
            AxisAlignedBB box = CableBlock.partBounds(part);
            renderer.setRenderBounds(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                if (part == CableBlock.CORE ? (mask & side.flag) != 0 : isEndFace(part, side)) continue;
                float shade = SHADE[side.ordinal()];
                tessellator.setColorOpaque_F(shade, shade, shade);
                face(renderer, block, x, y, z, side, block.getIcon(side.ordinal(), 0));
            }
        }
        return true;
    }

    private static boolean isEndFace(int part, ForgeDirection side) {
        return side.ordinal() == part || side.getOpposite()
            .ordinal() == part;
    }

    @Override
    public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        block.setBlockBoundsForItemRender();
        renderer.setRenderBoundsFromBlock(block);
        Tessellator tessellator = Tessellator.instance;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
                tessellator.startDrawingQuads();
                tessellator.setNormal(side.offsetX, side.offsetY, side.offsetZ);
                face(renderer, block, 0, 0, 0, side, block.getIcon(side.ordinal(), metadata));
                tessellator.draw();
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void face(RenderBlocks renderer, Block block, int x, int y, int z, ForgeDirection direction,
        IIcon icon) {
        switch (direction) {
            case DOWN:
                renderer.renderFaceYNeg(block, x, y, z, icon);
                break;
            case UP:
                renderer.renderFaceYPos(block, x, y, z, icon);
                break;
            case NORTH:
                renderer.renderFaceZNeg(block, x, y, z, icon);
                break;
            case SOUTH:
                renderer.renderFaceZPos(block, x, y, z, icon);
                break;
            case WEST:
                renderer.renderFaceXNeg(block, x, y, z, icon);
                break;
            case EAST:
                renderer.renderFaceXPos(block, x, y, z, icon);
                break;
            default:
                break;
        }
    }

    @Override
    public boolean shouldRender3DInInventory(int modelId) {
        return true;
    }

    @Override
    public int getRenderId() {
        return id;
    }
}
