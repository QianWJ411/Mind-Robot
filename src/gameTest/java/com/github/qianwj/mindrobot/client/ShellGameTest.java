package com.github.qianwj.mindrobot.client;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerRepair;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.apache.commons.io.FileUtils;

import com.github.qianwj.mindrobot.MindRobot;
import com.github.qianwj.mindrobot.assembly.AssemblyContainer;
import com.github.qianwj.mindrobot.assembly.Parts;
import com.github.qianwj.mindrobot.assembly.RobotShell;
import com.github.qianwj.mindrobot.channel.BrainChip;
import com.github.qianwj.mindrobot.channel.ChannelDirectory;
import com.github.qianwj.mindrobot.channel.ChannelService;
import com.github.qianwj.mindrobot.control.ControlNetwork;
import com.github.qianwj.mindrobot.control.DepletionLocation;
import com.github.qianwj.mindrobot.control.RobotControl;
import com.github.qianwj.mindrobot.entity.EntityRobot;
import com.github.qianwj.mindrobot.power.RobotBatteryItem;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Opt-in client and integrated server regression test. Only opens a copy of the legacy fixture. */
@Mod(modid = "mindrobotshelltest", name = "Robot shell test", version = "1", dependencies = "required-after:mindrobot")
public final class ShellGameTest {

    private enum Step {
        MENU,
        START,
        SHIFT_CLICK,
        INSERTED,
        BENCH,
        HIT,
        WAIT_FOR_SYNC,
        RELOAD,
        VERIFY,
        LEGACY_CLIENT,
        DOCKED,
        REDEPLOY,
        REPLACE,
        CONNECT,
        DRIVING,
        DESTROY,
        BODY,
        DONE
    }

    private static final String OWNER = "31c4910d-9b69-4725-8969-9ed53ac8a7dc";
    private static final String OTHER = "b201e706-9611-3be4-9b19-fb1d2e05d559";
    private final boolean other = "other".equals(System.getProperty("mindrobot.mode"));
    private final UUID expectedPlayer = UUID.fromString(other ? OTHER : OWNER);
    private final String legacy = System.getProperty("mindrobot.legacy");
    private final Minecraft mc = Minecraft.getMinecraft();
    private final String folder = "shell-" + System.currentTimeMillis();
    private final long started = System.nanoTime();
    private volatile Step step = Step.MENU;
    private volatile Throwable failure;
    private String channel;
    private UUID robotId;
    private float remaining;
    private int x, y, z, dimension;
    private volatile int wait;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    private void next(Step target) {
        System.out.println("SHELL " + target);
        wait = 0;
        step = target;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static EntityRobot find(EntityPlayerMP player) {
        for (Object entity : player.worldObj.loadedEntityList) {
            if (entity instanceof EntityRobot && ((EntityRobot) entity).isEntityAlive()) return (EntityRobot) entity;
        }
        return null;
    }

    private AssemblyContainer open(EntityPlayerMP player) {
        player.openGui(MindRobot.instance, 0, player.worldObj, x, y, z);
        return (AssemblyContainer) player.openContainer;
    }

    private void setup(EntityPlayerMP player) {
        x = MathHelper.floor_double(player.posX) + 2;
        y = MathHelper.floor_double(player.posY);
        z = MathHelper.floor_double(player.posZ);
        player.worldObj.setBlock(x, y, z, Parts.BENCH);
        player.inventory.armorInventory[3] = new ItemStack(Parts.HELMET);
        channel = ChannelDirectory.get(player.worldObj)
            .configure(
                player.getUniqueID()
                    .toString(),
                "",
                "Shell",
                false).id;
        Parts.setBinding(player, channel);
        AssemblyContainer bench = open(player);
        checkLegacyParts(bench, player);
        checkLegacyEntity(player);
        bench.getSlot(AssemblyContainer.SIZE)
            .putStack(oldFrame());
        bench.detectAndSendChanges();
        next(Step.SHIFT_CLICK);
    }

    private static ItemStack oldFrame() {
        ItemStack frame = new ItemStack(Parts.FRAME);
        frame.setTagCompound(new NBTTagCompound());
        frame.getTagCompound()
            .setFloat("Integrity", 0.375F);
        return frame;
    }

    private void prepareDeployment(EntityPlayerMP player, AssemblyContainer bench) {
        check(
            RobotShell.remaining(
                bench.getSlot(AssemblyContainer.SHELL)
                    .getStack())
                == 0.375F,
            "shift-click server");
        bench.getSlot(AssemblyContainer.SHELL)
            .putStack(null);
        bench.getSlot(AssemblyContainer.CHIP)
            .putStack(BrainChip.configure(new ItemStack(Parts.CHIP), channel, "Shell"));
        bench.getSlot(AssemblyContainer.BATTERY)
            .putStack(RobotBatteryItem.store(new ItemStack(Parts.BATTERY), 2000));
        bench.getSlot(AssemblyContainer.RIGHT)
            .putStack(new ItemStack(Parts.DRILL));
        bench.enchantItem(player, AssemblyContainer.DEPLOY);
        check(
            find(player) == null && bench.getSlot(AssemblyContainer.CHIP)
                .getHasStack(),
            "accepted missing shell");
        bench.getSlot(AssemblyContainer.SHELL)
            .putStack(new ItemStack(Parts.SHELL, 1, RobotShell.MAX));
        bench.enchantItem(player, AssemblyContainer.DEPLOY);
        check(
            find(player) == null && bench.getSlot(AssemblyContainer.BATTERY)
                .getHasStack(),
            "accepted broken shell");
        InventoryCrafting grid = new InventoryCrafting(bench, 3, 3);
        for (int i = 0; i < 9; i++) {
            if (i != 1) grid.setInventorySlotContents(i, new ItemStack(i == 4 ? Items.redstone : Items.iron_ingot));
        }
        ItemStack crafted = CraftingManager.getInstance()
            .findMatchingRecipe(grid, player.worldObj);
        check(RobotShell.remaining(crafted) == 20, "shell recipe");
        bench.getSlot(AssemblyContainer.SHELL)
            .putStack(crafted.setStackDisplayName("Mk I"));
        bench.getSlot(AssemblyContainer.FRAME)
            .putStack(oldFrame());
        bench.detectAndSendChanges();
        next(Step.BENCH);
    }

    private static void checkLegacyParts(AssemblyContainer bench, EntityPlayerMP player) {
        ItemStack box = new ItemStack(Parts.PACKED_ROBOT);
        NBTTagCompound parts = new NBTTagCompound();
        box.setTagCompound(parts);
        parts.setTag("Part0", oldFrame().writeToNBT(new NBTTagCompound()));
        parts.setTag("Part1", new ItemStack(Parts.DRILL).writeToNBT(new NBTTagCompound()));
        bench.getSlot(AssemblyContainer.FRAME)
            .putStack(box);
        ItemStack before = box.copy();
        bench.enchantItem(player, AssemblyContainer.DOCK);
        check(
            ItemStack.areItemStacksEqual(
                before,
                bench.getSlot(AssemblyContainer.FRAME)
                    .getStack()),
            "failed unpack modified box");
        parts.removeTag("Part1");
        bench.enchantItem(player, AssemblyContainer.DOCK);
        check(
            RobotShell.remaining(
                bench.getSlot(AssemblyContainer.SHELL)
                    .getStack())
                == 0.375F,
            "old frame healed");
        check(
            !bench.getSlot(AssemblyContainer.FRAME)
                .getStack()
                .getTagCompound()
                .hasKey("Integrity"),
            "migration repeated");
        bench.getSlot(AssemblyContainer.FRAME)
            .putStack(null);
        bench.getSlot(AssemblyContainer.SHELL)
            .putStack(null);
        ContainerRepair anvil = new ContainerRepair(player.inventory, player.worldObj, 0, 0, 0, player);
        anvil.getSlot(0)
            .putStack(RobotShell.legacy(13.25F));
        anvil.getSlot(1)
            .putStack(RobotShell.legacy(10));
        check(
            RobotShell.remaining(
                anvil.getSlot(2)
                    .getStack())
                == 20,
            "stale durability after anvil repair");
    }

    private static void checkLegacyEntity(EntityPlayerMP player) {
        EntityRobot old = new EntityRobot(player.worldObj);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setShort("Health", (short) 9);
        tag.setFloat("HealF", 8.25F);
        old.readEntityFromNBT(tag);
        check(old.getHealth() == 8.25F, "legacy HealF lost");
        tag.removeTag("HealF");
        old.readEntityFromNBT(tag);
        check(old.getHealth() == 9, "legacy Health lost");
        NBTTagList effects = new NBTTagList();
        for (Potion potion : new Potion[] { Potion.heal, Potion.regeneration, Potion.field_76434_w,
            Potion.resistance }) {
            effects.appendTag(new PotionEffect(potion.id, 200).writeCustomPotionEffectToNBT(new NBTTagCompound()));
        }
        tag.setTag("ActiveEffects", effects);
        old.readEntityFromNBT(tag);
        check(
            !old.isPotionActive(Potion.heal) && !old.isPotionActive(Potion.regeneration)
                && !old.isPotionActive(Potion.field_76434_w)
                && old.isPotionActive(Potion.resistance),
            "legacy healing effects bypassed the filter or resistance was lost");
        check(old.attackEntityFrom(DamageSource.generic, 5) && old.getHealth() == 5, "damage after resistance");
        NBTTagCompound reduced = new NBTTagCompound();
        old.writeEntityToNBT(reduced);
        check(RobotShell.remaining(RobotShell.fromEntityNBT(reduced)) == 5, "shell ignored resistance");
        tag.removeTag("ActiveEffects");
        tag.setInteger("Health", 3);
        old.readEntityFromNBT(tag);
        check(old.getHealth() == 3, "legacy numeric health lost");
        tag.setFloat("HealF", 0);
        old.readEntityFromNBT(tag);
        old.heal(10);
        old.setHealth(20);
        check(!old.isEntityAlive(), "dead legacy robot revived");
    }

    private void hit(EntityPlayerMP player, EntityRobot robot) {
        check(
            RobotShell.remaining(
                player.openContainer.getSlot(AssemblyContainer.SHELL)
                    .getStack())
                == 0.375F,
            "preinstalled replacement consumed old shell");
        robotId = robot.getUniqueID();
        check(robot.getHealth() == 20 && robot.powered(), "deployment");
        check(robot.attackEntityFrom(DamageSource.generic, 6.75F), "damage");
        check(!robot.attackEntityFrom(DamageSource.generic, 1), "hurt cooldown");
        remaining = 13.25F;
        robot.heal(10);
        robot.setHealth(20);
        Potion.heal.performEffect(robot, 2);
        Potion.heal.affectEntity(player, robot, 2, 1);
        robot.addPotionEffect(new PotionEffect(Potion.regeneration.id, 200, 5));
        robot.addPotionEffect(new PotionEffect(Potion.field_76434_w.id, 200));
        check(!robot.isPotionActive(Potion.regeneration) && robot.getMaxHealth() == 20, "health effects");
        check(robot.getHealth() == remaining, "healed or charged damage twice");
        NBTTagCompound saved = new NBTTagCompound();
        robot.writeEntityToNBT(saved);
        saved.setFloat("HealF", 20);
        EntityRobot copy = new EntityRobot(player.worldObj);
        copy.readEntityFromNBT(saved);
        check(copy.getHealth() == remaining, "vanilla health overrode shell");
        copy.setHealth(8);
        copy.readEntityFromNBT(saved);
        check(copy.getHealth() == remaining, "damage mutated saved shell NBT");
        copy.setHealth(1.125F);
        copy.setHealth(Float.NaN);
        copy.heal(10);
        copy.setHealth(20);
        check(copy.getHealth() == 1.125F, "direct damage or low durability healing");
        NBTTagCompound low = new NBTTagCompound();
        copy.writeEntityToNBT(low);
        copy.setHealth(0);
        check(RobotShell.remaining(RobotShell.fromEntityNBT(low)) == 1.125F, "saved damage changed after death");
        player.setHealth(12);
        Potion.heal.performEffect(player, 0);
        check(player.getHealth() == 16 && robot.getHealth() == remaining, "player healing affected robot");
        System.out.println("SHELL damage and healing checks passed, remaining " + remaining);
        player.closeScreen();
        next(Step.WAIT_FOR_SYNC);
    }

    private void checkLegacy(EntityPlayerMP player, EntityRobot robot) {
        check(robot != null, "no live robot in legacy world");
        check(
            robot.ownerId()
                .equals(OWNER) && robot.belongsTo(player) != other,
            "owner");
        check(
            !robot.chipId()
                .isEmpty() && robot.charge() == 0,
            "old chip or depletion");
        check(Parts.helmet(player) != null, "old helmet missing");
        ChannelDirectory.Channel migrated = ChannelDirectory.get(player.worldObj)
            .channel(robot.chipId());
        check(
            migrated != null && OWNER.equals(migrated.owner) && !migrated.shared && migrated.depleted,
            "wrong migrated channel owner, visibility or charge state");
        check(
            !Parts.helmet(player)
                .getTagCompound()
                .hasKey("MindRobotLastDepletion"),
            "legacy coordinates still on helmet");
        if (other) {
            check(
                Parts.binding(player)
                    .isEmpty() && !ChannelService.mayDrive(player, robot)
                    && robot.getUniqueID()
                        .toString()
                        .equals(Parts.legacyBinding(player))
                    && !robot.canServiceBatteries(player),
                "same name acquired ownership");
        } else {
            check(
                Parts.binding(player)
                    .equals(robot.chipId())
                    && Parts.legacyBinding(player)
                        .isEmpty()
                    && ChannelService.mayDrive(player, robot),
                "old helmet migration");
        }
        if (step == Step.START) {
            channel = robot.chipId();
            x = MathHelper.floor_double(robot.posX);
            y = MathHelper.floor_double(robot.posY);
            z = MathHelper.floor_double(robot.posZ);
            dimension = robot.dimension;
            robotId = robot.getUniqueID();
            remaining = robot.getHealth() - 2.5F;
            robot.attackEntityFrom(DamageSource.generic, 2.5F);
            check(robot.getHealth() == remaining, "legacy damage");
            next(Step.WAIT_FOR_SYNC);
        } else {
            check(
                robotId.equals(robot.getUniqueID()) && robot.chipId()
                    .equals(channel) && robot.getHealth() == remaining,
                "legacy state lost on reload");
            next(Step.LEGACY_CLIENT);
        }
    }

    private void verifyIdentity(EntityPlayerMP player, EntityRobot robot, float points) {
        check(
            robotId.equals(robot.getUniqueID()) && robot.belongsTo(player)
                && channel.equals(robot.chipId())
                && channel.equals(Parts.binding(player))
                && robot.hand(false) == Parts.DRILL,
            "identity or equipment");
        check(robot.getHealth() == points && robot.powered(), "expected " + points + ", got " + robot.getHealth());
    }

    private void pack(EntityPlayerMP player, AssemblyContainer bench) {
        bench.enchantItem(player, AssemblyContainer.DEPLOY);
        EntityRobot robot = find(player);
        verifyIdentity(player, robot, remaining);
        check(robot.replaceBattery(player, 1, RobotBatteryItem.store(new ItemStack(Parts.BATTERY), 4)), "second cell");
        check(robot.replaceBattery(player, 0, null) && robot.consume(4), "depletion");
        player.setSneaking(true);
        check(robot.interactFirst(player) && robot.isDead, "pack");
        player.setSneaking(false);
        int slot = -1;
        for (int i = 0; i < player.inventory.mainInventory.length; i++) {
            ItemStack item = player.inventory.mainInventory[i];
            if (item != null && item.getItem() == Parts.PACKED_ROBOT) slot = i;
        }
        check(slot >= 0, "no packed robot");
        bench.getSlot(AssemblyContainer.FRAME)
            .putStack(player.inventory.getStackInSlotOnClosing(slot));
        bench.enchantItem(player, AssemblyContainer.DOCK);
        check(
            RobotShell.remaining(
                bench.getSlot(AssemblyContainer.SHELL)
                    .getStack())
                == remaining,
            "pack healed");
        bench.getSlot(AssemblyContainer.SHELL)
            .putStack(new ItemStack(Parts.SHELL));
        bench.getSlot(AssemblyContainer.BATTERY)
            .putStack(new ItemStack(Parts.CREATIVE_BATTERY));
        next(Step.REPLACE);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || failure != null) return;
        try {
            EntityPlayerMP player = FMLCommonHandler.instance()
                .getMinecraftServerInstance()
                .getConfigurationManager()
                .func_152612_a("MindRobotTester");
            if (player == null) return;
            EntityRobot robot = find(player);
            switch (step) {
                case START:
                case VERIFY:
                    if (!player.onGround || player.ticksExisted < 15) return;
                    System.out.println("SHELL server player " + player.getUniqueID());
                    check(expectedPlayer.equals(player.getUniqueID()), "wrong server UUID");
                    if (legacy != null) {
                        checkLegacy(player, robot);
                    } else if (step == Step.START) {
                        setup(player);
                    } else {
                        verifyIdentity(player, robot, remaining);
                        AssemblyContainer bench = open(player);
                        bench.enchantItem(player, AssemblyContainer.DOCK);
                        ItemStack shell = bench.getSlot(AssemblyContainer.SHELL)
                            .getStack();
                        check(
                            RobotShell.remaining(shell) == remaining && shell.getItemDamage() == 6
                                && "Mk I".equals(shell.getDisplayName()),
                            "lost shell damage or name");
                        check(
                            !bench.getSlot(AssemblyContainer.FRAME)
                                .getStack()
                                .getTagCompound()
                                .hasKey("Integrity"),
                            "frame health");
                        next(Step.DOCKED);
                    }
                    break;
                case INSERTED:
                    if (player.openContainer.getSlot(AssemblyContainer.FRAME)
                        .getHasStack()) prepareDeployment(player, (AssemblyContainer) player.openContainer);
                    break;
                case HIT:
                    if (robot != null) hit(player, robot);
                    break;
                case REDEPLOY:
                    pack(player, (AssemblyContainer) player.openContainer);
                    break;
                case REPLACE:
                    ((AssemblyContainer) player.openContainer).enchantItem(player, AssemblyContainer.DEPLOY);
                    verifyIdentity(player, find(player), 20);
                    player.closeScreen();
                    next(Step.CONNECT);
                    break;
                case DESTROY:
                    check(RobotControl.INSTANCE.isDriving(player), "not driving");
                    player.setHealth(12);
                    player.heal(2);
                    check(player.getHealth() == 14, "driver cannot heal");
                    robot.attackEntityFrom(DamageSource.generic, 100);
                    robot.heal(20);
                    robot.setHealth(20);
                    check(
                        !robot.isEntityAlive() && !robot.powered()
                            && !RobotControl.INSTANCE.isDriving(player)
                            && ChannelService.canDeploy(player, robot.chip())
                            && player.getHealth() == 14,
                        "destruction cleanup");
                    next(Step.BODY);
                    break;
                default:
                    break;
            }
        } catch (Throwable problem) {
            failure = problem;
        }
    }

    private void shot(String file) {
        ScreenShotHelper
            .saveScreenshot(new File("."), file + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private void finish(String message) throws Exception {
        System.out.println(message);
        Files.write(new File("result.txt").toPath(), message.getBytes(StandardCharsets.UTF_8));
        next(Step.DONE);
        mc.shutdown();
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) throws Exception {
        if (event.phase != TickEvent.Phase.END || step == Step.DONE) return;
        try {
            if (failure != null) throw failure;
            if (System.nanoTime() - started > 120_000_000_000L) throw new IllegalStateException("test timed out");
            if (++wait < 10) return;
            switch (step) {
                case MENU:
                    if (!(mc.currentScreen instanceof GuiMainMenu)) return;
                    check(
                        "MindRobotTester".equals(
                            mc.getSession()
                                .getUsername()),
                        "wrong test player name");
                    check(
                        expectedPlayer.equals(
                            mc.getSession()
                                .func_148256_e()
                                .getId()),
                        "wrong client UUID");
                    mc.gameSettings.pauseOnLostFocus = false;
                    mc.gameSettings.difficulty = EnumDifficulty.PEACEFUL;
                    if (legacy != null) {
                        check(new File(legacy, "level.dat").isFile(), "no legacy level.dat");
                        FileUtils.copyDirectory(new File(legacy), new File("saves", folder));
                    }
                    next(Step.START);
                    mc.launchIntegratedServer(
                        folder,
                        folder,
                        legacy == null
                            ? new WorldSettings(39L, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT)
                            : null);
                    break;
                case SHIFT_CLICK:
                    if (!(mc.currentScreen instanceof AssemblyScreen)) return;
                    mc.playerController
                        .windowClick(mc.thePlayer.openContainer.windowId, AssemblyContainer.SIZE, 0, 1, mc.thePlayer);
                    check(
                        RobotShell.remaining(
                            mc.thePlayer.openContainer.getSlot(AssemblyContainer.SHELL)
                                .getStack())
                            == 0.375F,
                        "shift-click client");
                    next(Step.INSERTED);
                    break;
                case BENCH:
                    if (!(mc.currentScreen instanceof AssemblyScreen)) return;
                    shot("bench");
                    mc.playerController
                        .sendEnchantPacket(mc.thePlayer.openContainer.windowId, AssemblyContainer.DEPLOY);
                    next(Step.HIT);
                    break;
                case WAIT_FOR_SYNC:
                    if (wait < 35 || mc.theWorld == null) return;
                    EntityRobot robot = null;
                    for (Object entity : mc.theWorld.loadedEntityList) {
                        if (entity instanceof EntityRobot) robot = (EntityRobot) entity;
                    }
                    check(robot != null && robot.getHealth() == remaining, "client health not synchronized");
                    next(Step.RELOAD);
                    mc.loadWorld(null);
                    mc.displayGuiScreen(new GuiMainMenu());
                    break;
                case RELOAD:
                    if (mc.getIntegratedServer() != null || wait < 20) return;
                    next(Step.VERIFY);
                    mc.launchIntegratedServer(folder, folder, null);
                    break;
                case LEGACY_CLIENT:
                    if (mc.thePlayer == null || wait < 25) return;
                    check(
                        Parts.helmet(mc.thePlayer) != null && !Parts.helmet(mc.thePlayer)
                            .getTagCompound()
                            .hasKey("MindRobotLastDepletion"),
                        "legacy coordinates synced on helmet");
                    DepletionLocation location = DepletionLocation.read(mc.thePlayer);
                    if (other) {
                        check(
                            Parts.binding(mc.thePlayer)
                                .isEmpty() && MindRobot.proxy.lastLocation(mc.thePlayer) == null,
                            "private location");
                    } else {
                        check(
                            channel.equals(Parts.binding(mc.thePlayer)) && location != null
                                && location.x == x
                                && location.y == y
                                && location.z == z
                                && location.dimension == dimension,
                            "owner coordinates");
                    }
                    finish(
                        "PASS legacy reload, player " + expectedPlayer
                            + ", shell "
                            + remaining
                            + ", channel "
                            + channel
                            + ", owner access "
                            + !other);
                    break;
                case DOCKED:
                    if (!(mc.currentScreen instanceof AssemblyScreen)) return;
                    check(
                        RobotShell.remaining(
                            mc.thePlayer.openContainer.getSlot(AssemblyContainer.SHELL)
                                .getStack())
                            == remaining,
                        "client shell");
                    shot("damaged");
                    next(Step.REDEPLOY);
                    break;
                case CONNECT:
                    if (mc.currentScreen != null || mc.thePlayer == null) return;
                    ControlNetwork.connect();
                    next(Step.DRIVING);
                    break;
                case DRIVING:
                    if (mc.renderViewEntity instanceof EntityRobot && wait > 15) {
                        shot("driver");
                        next(Step.DESTROY);
                    }
                    break;
                case BODY:
                    if (mc.renderViewEntity != mc.thePlayer || wait < 26) return;
                    finish(
                        "PASS player " + expectedPlayer
                            + ", shell slots, damage, healing, migration, reload, packing, replacement, driving and destruction");
                    break;
                default:
                    break;
            }
        } catch (Throwable problem) {
            problem.printStackTrace();
            finish("FAIL at " + step + " " + problem);
        }
    }
}
