package com.github.qianwj.mindrobot.control;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.world.BlockEvent;

import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.entity.EntityRobot;
import com.mojang.authlib.GameProfile;

final class RobotTools {

    private static final int TOOL_EU = 6;
    private final EntityRobot robot;
    private FakePlayer worker;
    private int cooldown;
    private int x, y, z;
    private Item mining;
    private float progress;

    RobotTools(EntityRobot robot) {
        this.robot = robot;
    }

    void cancel() {
        if (mining != null) {
            robot.worldObj.destroyBlockInWorldPartially(robot.getEntityId(), x, y, z, -1);
            mining = null;
            progress = 0;
        }
    }

    void tick(EntityPlayerMP driver, int keys) {
        if (cooldown > 0) --cooldown;
        Item tool = (keys & ControlNetwork.LEFT_HAND) == 0 ? null : robot.hand(true);
        if (tool == null && (keys & ControlNetwork.RIGHT_HAND) != 0) tool = robot.hand(false);
        if (tool == null || cooldown > 0 || !robot.canConsume(TOOL_EU)) {
            cancel();
            return;
        }
        Vec3 eye = Vec3.createVectorHelper(robot.posX, robot.posY + robot.getEyeHeight(), robot.posZ);
        Vec3 look = robot.getLookVec();
        Vec3 end = eye.addVector(look.xCoord * 4.5, look.yCoord * 4.5, look.zCoord * 4.5);
        // The 1.7.10 block ray trace advances its origin in place.
        Vec3 blockOrigin = Vec3.createVectorHelper(eye.xCoord, eye.yCoord, eye.zCoord);
        MovingObjectPosition block = robot.worldObj.func_147447_a(blockOrigin, end, false, true, false);
        EntityLivingBase victim = target(eye, block == null ? end : block.hitVec);
        if (victim != null) {
            cancel();
            if (victim == driver || victim instanceof EntityPlayer && !driver.canAttackPlayer((EntityPlayer) victim))
                return;
            if (victim instanceof EntityPlayer && !driver.mcServer.isPVPEnabled()) return;
            if (victim.attackEntityFrom(DamageSource.causeMobDamage(robot), tool == Parts.CHAINSAW ? 8 : 4)) {
                robot.consume(TOOL_EU);
                robot.swingItem();
            }
            cooldown = 10;
        } else if (block != null) {
            mine(driver, tool, block);
        } else {
            cancel();
        }
    }

    private EntityLivingBase target(Vec3 eye, Vec3 end) {
        EntityLivingBase best = null;
        double limit = Math.min(3.5, eye.distanceTo(end));
        AxisAlignedBB box = robot.boundingBox.expand(5, 5, 5);
        for (Object e : robot.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            EntityLivingBase living = (EntityLivingBase) e;
            if (living == robot || !living.isEntityAlive() || !living.canBeCollidedWith()) continue;
            AxisAlignedBB bounds = living.boundingBox.expand(0.1, 0.1, 0.1);
            MovingObjectPosition hit = bounds.calculateIntercept(eye, end);
            double distance = bounds.isVecInside(eye) ? 0 : hit == null ? Double.MAX_VALUE : eye.distanceTo(hit.hitVec);
            if (distance < limit) {
                limit = distance;
                best = living;
            }
        }
        return best;
    }

    private void mine(EntityPlayerMP driver, Item tool, MovingObjectPosition hit) {
        if (mining != tool || x != hit.blockX || y != hit.blockY || z != hit.blockZ) {
            cancel();
            x = hit.blockX;
            y = hit.blockY;
            z = hit.blockZ;
        }
        WorldServer world = (WorldServer) robot.worldObj;
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        Material material = block.getMaterial();
        boolean wood = material == Material.wood || block.isWood(world, x, y, z);
        boolean rock = material == Material.rock || material == Material.iron
            || material == Material.anvil
            || "pickaxe".equals(block.getHarvestTool(meta));
        if (!(tool == Parts.CHAINSAW ? wood : rock) || block.getBlockHardness(world, x, y, z) < 0
            || driver.theItemInWorldManager.getGameType()
                .isAdventure()
            || driver.mcServer.isBlockProtected(world, x, y, z, driver)
            || !world.canMineBlock(driver, x, y, z)) {
            cancel();
            return;
        }
        if (worker == null) worker = new FakePlayer(world, new GameProfile(robot.getUniqueID(), "[MindRobot]"));
        worker.setPositionAndRotation(robot.posX, robot.posY, robot.posZ, robot.rotationYaw, robot.rotationPitch);
        worker.onGround = true;
        worker.inventory.mainInventory[0] = new ItemStack(
            tool == Parts.CHAINSAW ? Items.diamond_axe : Items.diamond_pickaxe);
        if (!block.canHarvestBlock(worker, meta)) {
            cancel();
            return;
        }
        mining = tool;
        progress += block.getPlayerRelativeBlockHardness(worker, world, x, y, z) * 1.5F;
        if (progress < 1) {
            world.destroyBlockInWorldPartially(robot.getEntityId(), x, y, z, (int) (progress * 10));
            return;
        }
        cancel();
        cooldown = 4;
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(x, y, z, world, block, meta, worker);
        if (MinecraftForge.EVENT_BUS.post(event) || world.getBlock(x, y, z) != block) return;
        block.onBlockHarvested(world, x, y, z, meta, worker);
        if (block.removedByPlayer(world, worker, x, y, z, true)) {
            block.onBlockDestroyedByPlayer(world, x, y, z, meta);
            block.harvestBlock(world, worker, x, y, z, meta);
            block.dropXpOnBlockBreak(world, x, y, z, event.getExpToDrop());
            world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) | meta << 12);
            robot.consume(TOOL_EU);
            robot.swingItem();
        }
    }
}
