package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityThrowPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native item use verifies consumption and statistics despite Forge projectile join cancellation. */
@Mod(
    modid = "tlm_power_point_use_smoke",
    name = "Power point use smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class PowerPointUseSmoke {

    private WorldServer world;
    private EntityPlayerMP player;
    private StatBase useStat;
    private EntityThrowPowerPoint projectile;
    private boolean cancel, done;
    private int ticks, joins, checks, scenarios;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (event.world == world && event.entity instanceof EntityThrowPowerPoint) {
            projectile = (EntityThrowPowerPoint) event.entity;
            ++joins;
            if (cancel) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            MinecraftServer server = MinecraftServer.getServer();
            world = server.worldServerForDimension(0);
            world.theChunkProviderServer.loadChunk(4, 4);
            player = new EntityPlayerMP(
                server,
                world,
                new GameProfile(UUID.randomUUID(), "PowerPointUse"),
                new ItemInWorldManager(world));
            player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

                @Override
                public void sendPacket(Packet packet) {}
            };
            player.setPosition(70.5D, 90, 70.5D);
            useStat = StatList.func_151177_a("stat.touhou_little_maid.usePowerPoint");
            require(useStat != null, "production power point use statistic is registered");
            for (boolean canceled : new boolean[] { false, true }) {
                for (boolean creative : new boolean[] { false, true }) {
                    for (int count : new int[] { 3, 1 }) use(canceled, creative, count);
                }
            }
            require(scenarios == 8, "all native use scenarios ran");
            System.out.println(
                "POWER_POINT_USE_PASS scenarios=" + scenarios
                    + " checks="
                    + checks
                    + " nativeItemUse=true joinCancellation=true survival/creative/last/stat/nbt=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("POWER_POINT_USE_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void use(boolean canceled, boolean creative, int count) {
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        ItemStack stack = new ItemStack(ModItems.POWER_POINT, count);
        stack.setStackDisplayName("Named power point");
        stack.getTagCompound()
            .setString("Unrelated", "preserved-use-73");
        NBTTagCompound source = (NBTTagCompound) stack.getTagCompound()
            .copy();
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, stack);
        int beforeStat = player.func_147099_x()
            .writeStat(useStat);
        cancel = canceled;
        joins = 0;
        projectile = null;
        player.theItemInWorldManager.tryUseItem(player, world, stack);
        require(joins == 1 && projectile != null, "native item use dispatches one actual projectile join");
        require(
            stack.stackSize == (creative ? count : count - 1),
            "upstream consumes used item even when projectile joining is canceled");
        require(
            player.getHeldItem() == (!creative && count == 1 ? null : stack),
            "native item manager clears only spent final survival item");
        require(source.equals(stack.getTagCompound()), "native use preserves remaining item NBT");
        require(
            player.func_147099_x()
                .writeStat(useStat) == beforeStat + 1,
            "production use statistic advances once despite join cancellation");
        require(
            world.loadedEntityList.contains(projectile) != canceled,
            "Forge cancellation controls actual world membership");
        require(
            world.getEntityByID(projectile.getEntityId()) == (canceled ? null : projectile),
            "canceled projectile is absent from native entity lookup");
        require(projectile.getThrower() == player, "uncopied projectile retains actual native thrower");
        if (!canceled) world.removeEntity(projectile);
        ++scenarios;
        System.out
            .println("POWER_POINT_USE_CASE cancel=" + canceled + " creative=" + creative + " count=" + count + " PASS");
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++checks;
    }

    private void finish(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), (result + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            failure.printStackTrace();
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
