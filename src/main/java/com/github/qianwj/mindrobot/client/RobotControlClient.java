package com.github.qianwj.mindrobot.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MouseHelper;
import net.minecraft.util.MovementInput;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;

import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.assembly.RobotShell;
import com.github.qianwj.mindrobot.channel.ChannelNetwork;
import com.github.qianwj.mindrobot.control.BodyAnchor;
import com.github.qianwj.mindrobot.control.ControlNetwork;
import com.github.qianwj.mindrobot.control.DepletionLocation;
import com.github.qianwj.mindrobot.entity.EntityRobot;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public final class RobotControlClient {

    private final Minecraft mc = Minecraft.getMinecraft();
    private final KeyBinding wheelKey = new KeyBinding(
        "key.mindrobot.wheel",
        Keyboard.KEY_R,
        "key.categories.mindrobot");
    private Session active;
    private int heldTicks;
    private boolean nightVision;
    private EntityLivingBase helmetWearer;
    private EntityLivingBase litBody;
    private EntityLivingBase litRobot;

    public KeyBinding getWheelKey() {
        return wheelKey;
    }

    boolean wheelHeld() {
        return Display.isActive() && GameSettings.isKeyDown(wheelKey);
    }

    boolean isDriving() {
        return active != null;
    }

    boolean nightVision() {
        return nightVision;
    }

    DepletionLocation lastDepletion() {
        return mc.thePlayer == null || Parts.binding(mc.thePlayer)
            .isEmpty() ? null : DepletionLocation.read(mc.thePlayer);
    }

    void choose(HelmetWheel.Action action) {
        if (mc.thePlayer == null || Parts.helmet(mc.thePlayer) == null) return;
        switch (action) {
            case CONNECT:
                if (active == null) ControlNetwork.connect();
                break;
            case SETTINGS:
                if (active == null) ChannelNetwork.openHelmet();
                break;
            case EXIT:
                if (active != null) requestExit(active);
                break;
            case NIGHT_VISION:
                nightVision = !nightVision;
                break;
            case STATUS:
                if (active != null && active.robot != null) {
                    EntityRobot robot = active.robot;
                    mc.thePlayer.addChatMessage(
                        new ChatComponentTranslation(
                            robot.charge() == Long.MAX_VALUE ? "mindrobot.ui.status_unlimited"
                                : "mindrobot.ui.status_readout",
                            robot.charge(),
                            robot.capacity(),
                            RobotShell.display(robot.getHealth()),
                            RobotShell.MAX));
                }
                break;
            default:
                break;
        }
    }

    public void updateControlView(int id, int robotId) {
        if (robotId < 0) {
            if (active != null && active.id == id) {
                stop();
            }
            return;
        }
        stop();
        if (mc.thePlayer == null || mc.theWorld == null || !mc.thePlayer.isEntityAlive()) {
            return;
        }
        active = new Session(id, robotId);
        active.body.movementInput = active.bodyInput;
        mc.mouseHelper = active.mouse;
        mc.gameSettings.thirdPersonView = 0;
        mc.gameSettings.smoothCamera = false;
        active.anchor.holdWithoutInterpolation(active.body);
        clearBodyKeys();
        updateCamera(active);
    }

    @SubscribeEvent
    public void tickClient(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            if (mc.thePlayer != helmetWearer || mc.thePlayer == null
                || !mc.thePlayer.isEntityAlive()
                || Parts.helmet(mc.thePlayer) == null) {
                nightVision = false;
                heldTicks = 0;
                helmetWearer = mc.thePlayer;
            } else if (!wheelHeld()) {
                heldTicks = 0;
            } else if (mc.currentScreen == null && mc.inGameHasFocus && ++heldTicks == 4) {
                mc.displayGuiScreen(new HelmetWheel(this));
            }
        }
        Session session = active;
        if (session == null) {
            return;
        }
        if (!sameLivingBody(session)) {
            stop();
            return;
        }
        session.anchor.holdWithoutInterpolation(session.body);
        clearBodyKeys();

        if (event.phase == TickEvent.Phase.END) {
            updateCamera(session);
            boolean hasFocus = mc.inGameHasFocus && mc.currentScreen == null;
            GameSettings settings = mc.gameSettings;
            int keys = 0;
            if (hasFocus && !session.exitRequested && session.robot != null) {
                keys |= readDirection(settings.keyBindForward, ControlNetwork.FORWARD);
                keys |= readDirection(settings.keyBindBack, ControlNetwork.BACK);
                keys |= readDirection(settings.keyBindLeft, ControlNetwork.LEFT);
                keys |= readDirection(settings.keyBindRight, ControlNetwork.RIGHT);
                keys |= readDirection(settings.keyBindJump, ControlNetwork.JUMP);
                if (GameSettings.isKeyDown(settings.keyBindAttack)) keys |= ControlNetwork.LEFT_HAND;
                if (GameSettings.isKeyDown(settings.keyBindUseItem)) keys |= ControlNetwork.RIGHT_HAND;
            }
            if (!session.exitRequested && session.robot != null) {
                ControlNetwork.sendInput(session.id, keys, session.yaw, session.pitch);
            }
        }
    }

    @SubscribeEvent
    public void tickRender(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            removeVision(litBody);
            removeVision(litRobot);
            litBody = litRobot = null;
            return;
        }
        Session session = active;
        if (session != null && event.phase == TickEvent.Phase.START) {
            if (!sameLivingBody(session)) {
                stop();
                return;
            }
            session.anchor.holdWithoutInterpolation(session.body);
            mc.gameSettings.thirdPersonView = 0;
            mc.gameSettings.smoothCamera = false;
            updateCamera(session);
        }
        if (nightVision && mc.thePlayer != null && Parts.helmet(mc.thePlayer) != null) {
            // The vanilla lightmap reads the player, while fog checks the camera entity.
            litBody = addVision(mc.thePlayer);
            if (mc.renderViewEntity instanceof EntityRobot) litRobot = addVision(mc.renderViewEntity);
        }
    }

    private static EntityLivingBase addVision(EntityLivingBase entity) {
        if (entity.isPotionActive(Potion.nightVision)) return null;
        entity.addPotionEffect(new PotionEffect(Potion.nightVision.id, 240, 0, true));
        return entity;
    }

    private static void removeVision(EntityLivingBase entity) {
        if (entity != null) entity.removePotionEffectClient(Potion.nightVision.id);
    }

    @SubscribeEvent
    public void drawStatus(RenderGameOverlayEvent.Post event) {
        if (active == null || active.robot == null || event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        int x = 8;
        int y = 8;
        EntityRobot robot = active.robot;
        long charge = robot.charge();
        mc.fontRenderer.drawStringWithShadow(
            I18n.format(
                charge == Long.MAX_VALUE ? "mindrobot.ui.charge_unlimited" : "mindrobot.ui.charge",
                charge,
                robot.capacity(),
                robot.voltage()),
            x,
            y,
            charge < robot.capacity() / 10 ? 0xffa275 : 0x83ede3);
        String left = robot.hand(true) == null ? "—"
            : I18n.format(
                robot.hand(true)
                    .getUnlocalizedName() + ".name");
        String right = robot.hand(false) == null ? "—"
            : I18n.format(
                robot.hand(false)
                    .getUnlocalizedName() + ".name");
        mc.fontRenderer.drawStringWithShadow(I18n.format("mindrobot.ui.hands", left, right), x, y + 11, 0xd0e2ec);
        mc.fontRenderer.drawStringWithShadow(
            I18n.format("mindrobot.shell.durability", RobotShell.display(robot.getHealth()), RobotShell.MAX),
            x,
            y + 22,
            robot.getHealth() <= RobotShell.MAX / 4F ? 0xffa275 : 0xd0e2ec);
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        Session session = active;
        if (session != null) {
            clearBodyKeys();
        }
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        Session session = active;
        if (session != null && mc.inGameHasFocus && mc.currentScreen == null) {
            if (event.button >= 0) {
                int code = event.button - 100;
                GameSettings settings = mc.gameSettings;
                if (code == settings.keyBindForward.getKeyCode() || code == settings.keyBindBack.getKeyCode()
                    || code == settings.keyBindLeft.getKeyCode()
                    || code == settings.keyBindRight.getKeyCode()
                    || code == settings.keyBindJump.getKeyCode()) {
                    KeyBinding.setKeyBindState(code, event.buttonstate);
                }
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onGui(GuiOpenEvent event) {
        if (active != null && sameLivingBody(active) && event.gui instanceof GuiContainer) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onRenderHand(RenderHandEvent event) {
        if (active != null && active.robot != null && mc.renderViewEntity == active.robot) {
            event.setCanceled(true);
        }
    }

    private boolean sameLivingBody(Session session) {
        return mc.thePlayer == session.body && mc.theWorld == session.world && session.body.isEntityAlive();
    }

    private void requestExit(Session session) {
        if (!session.exitRequested) {
            session.exitRequested = true;
            ControlNetwork.requestExit(session.id);
        }
    }

    private void updateCamera(Session session) {
        Entity entity = session.world.getEntityByID(session.robotId);
        if (!(entity instanceof EntityRobot) || !entity.isEntityAlive()) {
            if (session.robot != null && mc.renderViewEntity == session.robot) {
                mc.renderViewEntity = session.body;
                requestExit(session);
            }
            session.robot = null;
            return;
        }
        EntityRobot robot = (EntityRobot) entity;
        if (session.robot != robot) {
            session.robot = robot;
            session.yaw = robot.rotationYaw;
            session.pitch = robot.rotationPitch;
        }
        session.applyLook();
        mc.renderViewEntity = robot;
    }

    private void stop() {
        Session session = active;
        if (session == null) {
            return;
        }
        active = null;
        if (mc.thePlayer == session.body && session.body.movementInput == session.bodyInput) {
            session.body.movementInput = session.previousInput;
        }
        if (mc.mouseHelper == session.mouse) {
            mc.mouseHelper = session.mouse.delegate;
        }
        if (mc.renderViewEntity == session.robot || mc.renderViewEntity == session.body) {
            mc.renderViewEntity = mc.thePlayer == session.body ? session.previousView : mc.thePlayer;
        }
        mc.gameSettings.thirdPersonView = session.previousPerspective;
        mc.gameSettings.smoothCamera = session.previousSmoothCamera;
        clearBodyKeys();
    }

    private void clearBodyKeys() {
        GameSettings settings = mc.gameSettings;
        drain(settings.keyBindAttack);
        drain(settings.keyBindUseItem);
        drain(settings.keyBindPickBlock);
        drain(settings.keyBindDrop);
        drain(settings.keyBindInventory);
        drain(settings.keyBindSneak);
        drain(settings.keyBindSprint);
        for (KeyBinding binding : settings.keyBindsHotbar) {
            drain(binding);
        }
    }

    private static void drain(KeyBinding binding) {
        KeyBinding.setKeyBindState(binding.getKeyCode(), false);
        while (binding.isPressed()) {
            // Consume presses which vanilla would otherwise run later in the tick.
        }
    }

    private static int readDirection(KeyBinding binding, int bit) {
        return binding.getIsKeyPressed() ? bit : 0;
    }

    private final class Session {

        private final int id;
        private final int robotId;
        private final EntityClientPlayerMP body = mc.thePlayer;
        private final WorldClient world = mc.theWorld;
        private final BodyAnchor anchor = new BodyAnchor(body);
        private final MovementInput previousInput = body.movementInput;
        private final MovementInput bodyInput = new MovementInput();
        private final EntityLivingBase previousView = mc.renderViewEntity;
        private final int previousPerspective = mc.gameSettings.thirdPersonView;
        private final boolean previousSmoothCamera = mc.gameSettings.smoothCamera;
        private final RobotMouse mouse = new RobotMouse(this, mc.mouseHelper);
        private EntityRobot robot;
        private boolean exitRequested;
        private float yaw;
        private float pitch;

        private Session(int id, int robotId) {
            this.id = id;
            this.robotId = robotId;
        }

        private void applyLook() {
            if (robot != null) {
                robot.rotationYaw = robot.prevRotationYaw = yaw;
                robot.rotationPitch = robot.prevRotationPitch = pitch;
                robot.rotationYawHead = robot.prevRotationYawHead = yaw;
            }
        }
    }

    private final class RobotMouse extends MouseHelper {

        private final Session session;
        private final MouseHelper delegate;

        private RobotMouse(Session session, MouseHelper delegate) {
            this.session = session;
            this.delegate = delegate;
        }

        @Override
        public void grabMouseCursor() {
            delegate.grabMouseCursor();
        }

        @Override
        public void ungrabMouseCursor() {
            delegate.ungrabMouseCursor();
        }

        @Override
        public void mouseXYChange() {
            delegate.mouseXYChange();
            deltaX = deltaY = 0;
            if (session.robot == null || session.exitRequested) {
                return;
            }
            // Match vanilla's sensitivity curve and pitch clamp.
            float sensitivity = mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
            float scale = sensitivity * sensitivity * sensitivity * 8 * 0.15F;
            session.yaw = MathHelper.wrapAngleTo180_float(session.yaw + delegate.deltaX * scale);
            session.pitch = MathHelper
                .clamp_float(session.pitch + delegate.deltaY * scale * (mc.gameSettings.invertMouse ? 1 : -1), -90, 90);
            session.applyLook();
        }
    }
}
