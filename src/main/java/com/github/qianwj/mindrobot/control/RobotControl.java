package com.github.qianwj.mindrobot.control;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;

import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.channel.ChannelService;
import com.github.qianwj.mindrobot.entity.EntityRobot;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import io.netty.channel.ChannelPipeline;

public final class RobotControl {

    public static final RobotControl INSTANCE = new RobotControl();
    private static final int INPUT_TIMEOUT_TICKS = 10;

    private final Map<EntityPlayerMP, Session> sessions = new IdentityHashMap<>();
    private final Map<EntityRobot, Session> drivers = new IdentityHashMap<>();
    private int nextSession;
    private int tick;

    private RobotControl() {}

    public boolean isDriving(EntityPlayer player) {
        return sessions.containsKey(player);
    }

    public boolean inUse(EntityRobot robot) {
        return drivers.containsKey(robot);
    }

    public void onPowerDepleted(EntityRobot robot) {
        if (robot.worldObj.isRemote || robot.charge() != 0) return;
        ChannelService.depleted(robot);
        disconnect(robot);
    }

    public void disconnect(EntityRobot robot) {
        Session session = drivers.get(robot);
        if (session != null) stop(session, true);
    }

    public boolean isChannelBusy(String channel) {
        for (Session session : sessions.values()) {
            if (session.binding.equals(channel)) return true;
        }
        return false;
    }

    void connect(EntityPlayerMP driver) {
        if (!driver.isEntityAlive() || isDriving(driver) || driver.openContainer != driver.inventoryContainer) {
            return;
        }
        ChannelService.refreshHelmet(driver);
        String binding = Parts.binding(driver);
        if (binding.isEmpty()) {
            driver.addChatMessage(new ChatComponentTranslation("mindrobot.control.unbound"));
            return;
        }
        EntityRobot robot = null;
        for (Object entity : driver.worldObj.loadedEntityList) {
            if (entity instanceof EntityRobot && binding.equals(((EntityRobot) entity).chipId())) {
                robot = (EntityRobot) entity;
                break;
            }
        }
        if (robot == null || !ChannelService.mayDrive(driver, robot)
            || !robot.isEntityAlive()
            || !robot.powered()
            || !visible(driver, robot)) {
            driver.addChatMessage(new ChatComponentTranslation("mindrobot.control.offline"));
            return;
        }
        if (driver.worldObj.getCollidingBoundingBoxes(driver, driver.boundingBox.getOffsetBoundingBox(0, -0.05, 0))
            .isEmpty() || driver.ridingEntity != null || driver.riddenByEntity != null || driver.isPlayerSleeping()) {
            driver.addChatMessage(new ChatComponentTranslation("mindrobot.control.stand"));
            return;
        }
        if (drivers.containsKey(robot)) {
            driver.addChatMessage(new ChatComponentTranslation("mindrobot.control.in_use"));
            return;
        }

        installPacketGuard(driver);
        driver.closeScreen();
        driver.clearItemInUse();
        driver.setSneaking(false);
        driver.setSprinting(false);
        driver.theItemInWorldManager.cancelDestroyingBlock(0, 0, 0);

        Session session = new Session(++nextSession, driver, robot);
        sessions.put(driver, session);
        drivers.put(robot, session);
        session.anchor.holdWithoutInterpolation(driver);
        syncBody(driver);
        ControlNetwork.sendState(driver, session.id, robot.getEntityId());
    }

    void input(EntityPlayerMP driver, int id, int keys, float yaw, float pitch) {
        Session session = sessions.get(driver);
        if (session == null || session.id != id
            || session.lastInput == tick
            || !canControl(session)
            || !Float.isFinite(yaw)
            || !Float.isFinite(pitch)) {
            return;
        }
        session.lastInput = tick;
        session.keys = keys;
        driver.func_143004_u();

        float strafe = direction(keys, ControlNetwork.LEFT, ControlNetwork.RIGHT);
        float forward = direction(keys, ControlNetwork.FORWARD, ControlNetwork.BACK);
        boolean jump = (keys & ControlNetwork.JUMP) != 0;
        session.robot
            .drive(strafe, forward, jump, MathHelper.wrapAngleTo180_float(yaw), MathHelper.clamp_float(pitch, -90, 90));
    }

    void requestExit(EntityPlayerMP driver, int id) {
        Session session = sessions.get(driver);
        if (session != null && session.id == id) {
            stop(session, true);
        }
    }

    private static int direction(int keys, int positive, int negative) {
        return ((keys & positive) != 0 ? 1 : 0) - ((keys & negative) != 0 ? 1 : 0);
    }

    private static boolean visible(EntityPlayerMP driver, EntityRobot robot) {
        return driver.worldObj == robot.worldObj && driver.getServerForPlayer()
            .getPlayerManager()
            .isPlayerWatchingChunk(driver, robot.chunkCoordX, robot.chunkCoordZ);
    }

    private static boolean canControl(Session session) {
        EntityPlayerMP driver = session.driver;
        EntityRobot robot = session.robot;
        return driver.isEntityAlive() && robot.isEntityAlive()
            && robot.powered()
            && visible(driver, robot)
            && driver.worldObj == session.bodyWorld
            && session.binding.equals(Parts.binding(driver))
            && ChannelService.mayDrive(driver, robot);
    }

    private static void installPacketGuard(EntityPlayerMP player) {
        ChannelPipeline pipeline = player.playerNetServerHandler.netManager.channel()
            .pipeline();
        if (pipeline.get(BodyPacketGuard.NAME) == null) {
            pipeline.addBefore("packet_handler", BodyPacketGuard.NAME, new BodyPacketGuard());
        }
    }

    private static void syncBody(EntityPlayerMP player) {
        player.playerNetServerHandler
            .setPlayerLocation(player.posX, player.posY, player.posZ, player.rotationYaw, player.rotationPitch);
    }

    private void stop(Session session, boolean notify) {
        EntityPlayerMP driver = session.driver;
        if (!sessions.remove(driver, session)) return;
        drivers.remove(session.robot, session);
        session.tools.cancel();
        session.robot.stopDriving();
        if (notify && driver.playerNetServerHandler.netManager.isChannelOpen()) {
            ControlNetwork.sendState(driver, session.id, -1);
            if (driver.isEntityAlive() && driver.worldObj == session.bodyWorld) {
                session.anchor.holdWithoutInterpolation(driver);
                syncBody(driver);
            }
        }
    }

    public void clear() {
        ChannelService.clear();
        for (Session session : new ArrayList<>(sessions.values())) {
            stop(session, false);
        }
    }

    private void stopInvalidSession(Session session) {
        EntityPlayerMP driver = session.driver;
        if (!driver.isEntityAlive() && driver.worldObj == session.bodyWorld
            && driver.playerNetServerHandler.netManager.isChannelOpen()) {
            // The usual health update is driven by movement packets, which were blocked during control.
            driver.playerNetServerHandler.sendPacket(
                new S06PacketUpdateHealth(
                    driver.getHealth(),
                    driver.getFoodStats()
                        .getFoodLevel(),
                    driver.getFoodStats()
                        .getSaturationLevel()));
        }
        stop(session, true);
    }

    @SubscribeEvent
    public void tickServer(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            tick++;
            for (Session session : new ArrayList<>(sessions.values())) {
                if (!canControl(session)) {
                    stopInvalidSession(session);
                } else {
                    session.anchor.holdWithoutInterpolation(session.driver);
                    if (tick - session.lastInput > INPUT_TIMEOUT_TICKS) {
                        session.robot.stopDriving();
                        session.keys = 0;
                    }
                    session.tools.tick(session.driver, session.keys);
                }
            }
            return;
        }

        for (Session session : new ArrayList<>(sessions.values())) {
            if (!canControl(session)) {
                stopInvalidSession(session);
                continue;
            }
            EntityPlayerMP driver = session.driver;
            if (session.startedAt != tick) {
                // Normally called from the player's movement packet. Keep hunger, effects and damage ticking.
                driver.onUpdateEntity();
            }
            if (sessions.get(driver) != session) continue;
            if (!canControl(session)) {
                stopInvalidSession(session);
            } else {
                session.anchor.holdWithoutInterpolation(driver);
            }
        }
    }

    @SubscribeEvent
    public void tickPlayer(TickEvent.PlayerTickEvent event) {
        if (event.side == Side.SERVER) {
            Session session = sessions.get(event.player);
            if (session != null && event.player.isEntityAlive() && event.player.worldObj == session.bodyWorld) {
                session.anchor.holdWithoutInterpolation(event.player);
            }
            if (event.phase == TickEvent.Phase.END && event.player instanceof EntityPlayerMP) {
                ChannelService.refreshHelmet((EntityPlayerMP) event.player);
            }
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            installPacketGuard((EntityPlayerMP) event.player);
            ChannelService.login((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ChannelService.logout(event.player);
        Session session = sessions.get(event.player);
        if (session != null) {
            stop(session, false);
        }
    }

    @SubscribeEvent
    public void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        ChannelService.logout(event.player);
        Session session = sessions.get(event.player);
        if (session != null) {
            stop(session, true);
        }
    }

    @SubscribeEvent
    public void onRespawn(net.minecraftforge.event.entity.player.PlayerEvent.Clone event) {
        ChannelService.logout(event.original);
        Session session = sessions.get(event.original);
        if (session != null) {
            stop(session, true);
        }
    }

    @SubscribeEvent
    public void onInteract(PlayerInteractEvent event) {
        if (!event.entityPlayer.worldObj.isRemote && isDriving(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onEntityInteract(EntityInteractEvent event) {
        if (!event.entityPlayer.worldObj.isRemote && isDriving(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (!event.entityPlayer.worldObj.isRemote && isDriving(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onPickup(EntityItemPickupEvent event) {
        if (!event.entityPlayer.worldObj.isRemote && isDriving(event.entityPlayer)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!event.world.isRemote && isDriving(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    private final class Session {

        private final int id;
        private final EntityPlayerMP driver;
        private final EntityRobot robot;
        private final String binding;
        private final RobotTools tools;
        private int keys;
        private final World bodyWorld;
        private final BodyAnchor anchor;
        private final int startedAt = tick;
        private int lastInput = tick - 1;

        private Session(int id, EntityPlayerMP driver, EntityRobot robot) {
            this.id = id;
            this.driver = driver;
            this.robot = robot;
            binding = robot.chipId();
            tools = new RobotTools(robot);
            bodyWorld = driver.worldObj;
            anchor = new BodyAnchor(driver);
        }
    }
}
