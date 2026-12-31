package com.github.qianwj.mindrobot.power;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.qianwj.mindrobot.assembly.Parts;

public final class CableBlock extends BlockContainer {

    private static final double LO = 6D / 16;
    private static final double HI = 10D / 16;
    private static final AxisAlignedBB[] SHAPES = { AxisAlignedBB.getBoundingBox(LO, 0, LO, HI, LO, HI),
        AxisAlignedBB.getBoundingBox(LO, HI, LO, HI, 1, HI), AxisAlignedBB.getBoundingBox(LO, LO, 0, HI, HI, LO),
        AxisAlignedBB.getBoundingBox(LO, LO, HI, HI, HI, 1), AxisAlignedBB.getBoundingBox(0, LO, LO, LO, HI, HI),
        AxisAlignedBB.getBoundingBox(HI, LO, LO, 1, HI, HI), AxisAlignedBB.getBoundingBox(LO, LO, LO, HI, HI, HI) };
    public static final int CORE = SHAPES.length - 1;

    private int renderId = -1;

    CableBlock() {
        super(Material.circuits);
        setBlockName("mindrobot.power_cable");
        setBlockTextureName("mindrobot:power_cable");
        setCreativeTab(CreativeTabs.tabRedstone);
        setHardness(0.4F);
        setResistance(2F);
        setStepSound(soundTypeMetal);
        setLightOpacity(0);
    }

    public void setRenderId(int id) {
        renderId = id;
    }

    @Override
    public int getRenderType() {
        return renderId;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new CablePower();
    }

    static boolean connectsTo(Block block) {
        return block == PowerBlocks.CABLE || block == PowerBlocks.SOLAR_GENERATOR
            || block == PowerBlocks.FUEL_GENERATOR
            || block == PowerBlocks.CREATIVE_SOURCE
            || block == Parts.BENCH;
    }

    public int connections(IBlockAccess world, int x, int y, int z) {
        int mask = 0;
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            int nx = x + side.offsetX;
            int ny = y + side.offsetY;
            int nz = z + side.offsetZ;
            if (world instanceof World && !((World) world).blockExists(nx, ny, nz)) continue;
            if (connectsTo(world.getBlock(nx, ny, nz))) mask |= side.flag;
        }
        return mask;
    }

    public static AxisAlignedBB partBounds(int part) {
        return SHAPES[part].getOffsetBoundingBox(0, 0, 0);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int mask = connections(world, x, y, z);
        setBlockBounds(
            (mask & ForgeDirection.WEST.flag) == 0 ? (float) LO : 0,
            (mask & ForgeDirection.DOWN.flag) == 0 ? (float) LO : 0,
            (mask & ForgeDirection.NORTH.flag) == 0 ? (float) LO : 0,
            (mask & ForgeDirection.EAST.flag) == 0 ? (float) HI : 1,
            (mask & ForgeDirection.UP.flag) == 0 ? (float) HI : 1,
            (mask & ForgeDirection.SOUTH.flag) == 0 ? (float) HI : 1);
    }

    @Override
    public void setBlockBoundsForItemRender() {
        setBlockBounds(0, (float) LO, (float) LO, 1, (float) HI, (float) HI);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        setBlockBoundsBasedOnState(world, x, y, z);
        return super.getCollisionBoundingBoxFromPool(world, x, y, z);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB area, List<AxisAlignedBB> boxes,
        Entity entity) {
        int mask = connections(world, x, y, z) | (1 << CORE);
        for (int part = 0; part < SHAPES.length; part++) {
            if ((mask & (1 << part)) == 0) continue;
            AxisAlignedBB box = SHAPES[part].getOffsetBoundingBox(x, y, z);
            if (area.intersectsWith(box)) boxes.add(box);
        }
    }

    @Override
    public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 origin, Vec3 end) {
        int mask = connections(world, x, y, z) | (1 << CORE);
        MovingObjectPosition nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int part = 0; part < SHAPES.length; part++) {
            if ((mask & (1 << part)) == 0) continue;
            MovingObjectPosition hit = SHAPES[part].getOffsetBoundingBox(x, y, z)
                .calculateIntercept(origin, end);
            if (hit == null) continue;
            double candidate = origin.squareDistanceTo(hit.hitVec);
            if (candidate >= distance) continue;
            distance = candidate;
            nearest = new MovingObjectPosition(x, y, z, hit.sideHit, hit.hitVec);
        }
        return nearest;
    }
}
