package com.github.qianwj.mindrobot.channel;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;

import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.channel.ChannelDirectory.Channel;
import com.github.qianwj.mindrobot.control.DepletionLocation;
import com.github.qianwj.mindrobot.control.RobotControl;
import com.github.qianwj.mindrobot.entity.EntityRobot;

import cpw.mods.fml.common.FMLCommonHandler;

/** Server-side bridge between the per-save directory, live robots and equipped helmets. */
public final class ChannelService {

    private static final Map<EntityPlayerMP, ChannelBrowser> BROWSERS = new IdentityHashMap<>();
    private static final Map<EntityPlayerMP, DepletionLocation> SENT = new IdentityHashMap<>();

    private ChannelService() {}

    static String id(EntityPlayer player) {
        return player.getUniqueID()
            .toString();
    }

    private static String robotId(EntityRobot robot) {
        return robot.getUniqueID()
            .toString();
    }

    public static void login(EntityPlayerMP player) {
        ChannelDirectory.get(player.worldObj)
            .seen(id(player), player.getCommandSenderName());
    }

    public static void logout(EntityPlayer player) {
        BROWSERS.remove(player);
        SENT.remove(player);
    }

    public static void clear() {
        BROWSERS.clear();
        SENT.clear();
    }

    public static boolean canDeploy(EntityPlayer player, ItemStack chip) {
        return chip != null && chip.stackSize == 1
            && ChannelDirectory.get(player.worldObj)
                .canDeploy(id(player), BrainChip.id(chip));
    }

    public static boolean canUseFrame(EntityRobot robot) {
        return ChannelDirectory.get(robot.worldObj)
            .robot(robotId(robot)) == null;
    }

    public static boolean deployed(EntityPlayer player, EntityRobot robot) {
        return robot.belongsTo(player) && ChannelDirectory.get(robot.worldObj)
            .deploy(id(player), robot.chipId(), robotId(robot));
    }

    public static void removed(EntityRobot robot) {
        ChannelDirectory.get(robot.worldObj)
            .remove(robot.chipId(), robotId(robot));
    }

    /** Old deployed robots acquire their own private chip, including a previously unpowered robot. */
    public static void loaded(EntityRobot robot) {
        if (robot.ownerId()
            .isEmpty()) return;
        ChannelDirectory directory = ChannelDirectory.get(robot.worldObj);
        String uuid = robotId(robot);
        Channel channel = directory.robot(uuid);
        if (robot.chipId()
            .isEmpty() && robot.chip() == null) {
            if (channel == null) {
                String label = "Robot-" + uuid.substring(0, 8);
                int suffix = 0;
                do {
                    String name = suffix == 0 ? label : label + "-" + suffix;
                    channel = directory.configure(robot.ownerId(), "", name, false);
                    suffix++;
                } while (channel == null && suffix < 10000);
                if (channel == null) return;
            }
            if (channel.owner.equals(robot.ownerId())) {
                robot.installLegacyChip(BrainChip.configure(new ItemStack(Parts.CHIP), channel.id, channel.name));
            }
        }
        if (directory.robot(uuid) == null) directory.deploy(robot.ownerId(), robot.chipId(), uuid);
        if (robot.charge() == 0) depleted(robot);
        else powered(robot);
    }

    public static void depleted(EntityRobot robot) {
        ChannelDirectory.get(robot.worldObj)
            .deplete(
                robot.chipId(),
                robotId(robot),
                MathHelper.floor_double(robot.posX),
                MathHelper.floor_double(robot.posY),
                MathHelper.floor_double(robot.posZ),
                robot.worldObj.provider.dimensionId);
        // Send the location before returning the driver's camera. Other authorized helmets get it as well.
        for (Object online : FMLCommonHandler.instance()
            .getMinecraftServerInstance()
            .getConfigurationManager().playerEntityList) {
            if (online instanceof EntityPlayerMP && robot.chipId()
                .equals(Parts.binding((EntityPlayerMP) online))) {
                refreshHelmet((EntityPlayerMP) online);
            }
        }
    }

    public static void powered(EntityRobot robot) {
        ChannelDirectory.get(robot.worldObj)
            .powered(robot.chipId(), robotId(robot));
    }

    public static boolean mayDrive(EntityPlayer player, EntityRobot robot) {
        ChannelDirectory directory = ChannelDirectory.get(robot.worldObj);
        Channel channel = directory.robot(robotId(robot));
        return channel != null && channel.id.equals(robot.chipId())
            && channel.owner.equals(robot.ownerId())
            && channel.id.equals(Parts.binding(player))
            && directory.mayUse(id(player), channel);
    }

    /** Recheck membership on the server even if the helmet was equipped before permissions changed. */
    public static void refreshHelmet(EntityPlayerMP player) {
        String binding = Parts.binding(player);
        String legacy = Parts.legacyBinding(player);
        Channel channel = null;
        if (!binding.isEmpty() || !legacy.isEmpty()) {
            ChannelDirectory directory = ChannelDirectory.get(player.worldObj);
            if (binding.isEmpty()) {
                Channel old = directory.robot(legacy);
                if (old != null) {
                    if (old.owner.equals(id(player))) {
                        Parts.setBinding(player, old.id);
                        binding = old.id;
                    } else {
                        Parts.clearLegacyLocation(player);
                    }
                }
            }
            channel = directory.channel(binding);
            if (!binding.isEmpty() && !directory.mayUse(id(player), channel)) {
                Parts.setBinding(player, "");
                channel = null;
            }
        }
        DepletionLocation sent = SENT.get(player);
        if (sent == null && (channel == null || !channel.depleted) || sent != null && sent.matches(channel)) return;
        DepletionLocation next = new DepletionLocation(channel);
        if (channel != null && channel.depleted) SENT.put(player, next);
        else SENT.remove(player);
        ChannelNetwork.send(player, next);
    }

    public static void openChip(EntityPlayerMP player) {
        ItemStack held = player.getHeldItem();
        if (held != null && held.getItem() == Parts.CHIP && held.stackSize == 1) {
            open(player, new ChannelBrowser(held, null));
        }
    }

    public static void openInstalled(EntityPlayerMP player, EntityRobot robot) {
        if (robot.canServiceBatteries(player)) open(player, new ChannelBrowser(null, robot));
    }

    private static void open(EntityPlayerMP player, ChannelBrowser browser) {
        if (!browser.valid(player)) {
            player.addChatMessage(new ChatComponentTranslation("mindrobot.channel.closed"));
            return;
        }
        BROWSERS.put(player, browser);
        refreshHelmet(player);
        browser.show(player, true, false, 0, "");
    }

    static void handle(EntityPlayerMP player, ChannelNetwork.Action action) {
        if (RobotControl.INSTANCE.isDriving(player)) return;
        if ("helmet".equals(action.action)) {
            open(player, new ChannelBrowser(null, null));
            return;
        }
        ChannelBrowser browser = BROWSERS.get(player);
        if (browser == null || browser.session != action.session) return;
        if ("close".equals(action.action)) {
            BROWSERS.remove(player);
            return;
        }
        if (!browser.valid(player)) {
            BROWSERS.remove(player);
            player.addChatMessage(new ChatComponentTranslation("mindrobot.channel.closed"));
            return;
        }
        browser.handle(player, action);
    }
}
