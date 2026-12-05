// MIT. Exercise production MoLang bindings against native client/player and synchronized maid use state.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.value.IValue;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExpressionEvaluator;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.binding.ValueConversions;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_molang_use_query_smoke",
    name = "Maid MoLang use-query smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidMolangUseQuerySmoke {

    private static final List<String> QUERIES = List.of(
        "is_using_item",
        "is_eating",
        "is_sleeping",
        "item_in_use_duration",
        "item_max_use_duration",
        "item_remaining_use_duration");
    private static final String COMBINED = "100 + query.is_using_item + 2 * q.is_eating + 4 * query.is_sleeping"
        + " + 8 * q.item_in_use_duration + 16 * query.item_max_use_duration + 32 * q.item_remaining_use_duration";

    private int ticks;
    private int clientChecks;
    private int serverChecks;
    private boolean done;
    private volatile boolean serverReady;
    private volatile boolean serverDone;
    private Throwable serverFailure;
    private List<Snapshot> snapshots;
    private Map<String, IValue> expressions;
    private IValue combined;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (!this.serverReady || this.serverDone || event.phase != TickEvent.Phase.END) return;
        try {
            readExpressions();
            EntityMaid maid = new EntityMaid(
                MinecraftServer.getServer()
                    .worldServerForDimension(0));
            List<Snapshot> states = new ArrayList<>();
            verify(maid, expected(0, 0, 0, 0, 0, 0), false, "server idle");
            states.add(snapshot(maid, "idle", 0, expected(0, 0, 0, 0, 0, 0)));

            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.apple));
            require(maid.startUsingItem(MaidInventory.MAIN_HAND, 0), false, "native maid starts food");
            verify(maid, expected(1, 1, 0, 0, 32, 32), false, "server food start");
            states.add(snapshot(maid, "food start", 0, expected(1, 1, 0, 0, 32, 32)));
            maid.getEntityAttribute(EntityMaid.MAID_USE_ITEM_SPEED)
                .setBaseValue(2);
            tickUseState(maid, 4);
            verify(maid, expected(1, 1, 0, 8, 32, 24), false, "server accelerated food");
            states.add(snapshot(maid, "accelerated food", 4, expected(1, 1, 0, 4, 32, 24)));

            maid.stopUsingItem();
            maid.getEntityAttribute(EntityMaid.MAID_USE_ITEM_SPEED)
                .setBaseValue(1);
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.bow));
            require(maid.startChargingItem(MaidInventory.OFF_HAND, 20), false, "native offhand bow starts");
            tickUseState(maid, 7);
            verify(maid, expected(1, 0, 0, 7, 72000, 71993), false, "server offhand bow");
            states.add(snapshot(maid, "offhand bow", 7, expected(1, 0, 0, 7, 72000, 71993)));
            maid.stopUsingItem();
            verify(maid, expected(0, 0, 0, 0, 0, 0), false, "server stopped");
            states.add(snapshot(maid, "stopped", 1, expected(0, 0, 0, 0, 0, 0)));

            EntitySit seat = new EntitySit(maid.worldObj);
            seat.setJoyType(EntitySit.MAID_BED);
            maid.mountEntity(seat);
            verify(maid, expected(0, 0, 1, 0, 0, 0), false, "server sleeping");
            states.add(snapshot(maid, "sleeping", 0, expected(0, 0, 1, 0, 0, 0)));
            maid.mountEntity(null);
            verify(maid, expected(0, 0, 0, 0, 0, 0), false, "server woke");
            this.snapshots = List.copyOf(states);
        } catch (Throwable failure) {
            this.serverFailure = failure;
        } finally {
            this.serverDone = true;
        }
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            this.ticks++;
            mc.gameSettings.pauseOnLostFocus = false;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "MolangUseQuery-" + System.currentTimeMillis(),
                "MoLang use queries",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, true, "native client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            this.serverReady = true;
            if (!this.serverDone) return;
            if (this.serverFailure != null) throw new AssertionError("server query checks", this.serverFailure);
            for (Snapshot snapshot : this.snapshots) {
                EntityMaid maid = new EntityMaid(mc.theWorld);
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.MAIN_HAND, copy(snapshot.mainHand()));
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.OFF_HAND, copy(snapshot.offhand()));
                maid.getDataWatcher()
                    .updateWatchedObjectsFromList(snapshot.watchers());
                if ("sleeping".equals(snapshot.name())) {
                    EntitySit seat = new EntitySit(mc.theWorld);
                    seat.setJoyType(EntitySit.MAID_BED);
                    maid.mountEntity(seat);
                }
                tickUseState(maid, snapshot.clientTicks());
                verify(maid, snapshot.values(), true, "client synchronized " + snapshot.name());
            }
            verifyPlayer(mc);
            verify(new EntityCow(mc.theWorld), expected(0, 0, 0, 0, 0, 0), true, "generic living fallback");
            // Reuse the same parsed expressions after switching entity types and back to a fresh maid.
            verify(new EntityMaid(mc.theWorld), expected(0, 0, 0, 0, 0, 0), true, "context switches back to maid");
            System.out.println(
                "MAID_MOLANG_USE_QUERY_PASS serverChecks=" + this.serverChecks
                    + " clientChecks="
                    + this.clientChecks
                    + " parser=production contexts=maid/player/cow food=main bow=offhand sleep=true seconds=true"
                    + " acceleratedRemaining=watcher expressionFallback=false");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_MOLANG_USE_QUERY_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void readExpressions() throws Exception {
        this.expressions = new LinkedHashMap<>();
        for (String name : QUERIES) {
            this.expressions.put(name, GeckoLibCache.getInstance().parser.parseExpressionUnsafe("query." + name));
        }
        // Exercise the normal model-loading parser too: a missing query must not silently zero this expression.
        this.combined = GeckoLibCache.getInstance().parser.parseExpression(COMBINED);
    }

    private void verifyPlayer(Minecraft mc) throws Exception {
        EntityPlayer player = mc.thePlayer;
        player.clearItemInUse();
        verify(player, expected(0, 0, 0, 0, 0, 0), true, "native player idle");
        player.setItemInUse(new ItemStack(Items.apple), 24);
        verify(player, expected(1, 1, 0, 8, 32, 24), true, "native player food");
        player.clearItemInUse();
        player.setItemInUse(new ItemStack(Items.bow), 71990);
        verify(player, expected(1, 0, 0, 10, 72000, 71990), true, "native player bow");
        player.clearItemInUse();
        player.setItemInUse(new ItemStack(Items.potionitem), 20);
        verify(player, expected(1, 0, 0, 12, 32, 20), true, "native player drink is not eating");
        player.clearItemInUse();
        require(
            player.sleepInBedAt(
                MathHelper.floor_double(player.posX),
                MathHelper.floor_double(player.posY),
                MathHelper.floor_double(player.posZ)) == EntityPlayer.EnumStatus.OK,
            true,
            "native client player enters sleep");
        verify(player, expected(0, 0, 1, 0, 0, 0), true, "native player sleeping");
        player.wakeUpPlayer(true, false, false);
        verify(player, expected(0, 0, 0, 0, 0, 0), true, "native player woke and stopped");
    }

    private void verify(EntityLivingBase entity, double[] values, boolean client, String stage) throws Exception {
        ExpressionEvaluator<AnimationContext<EntityLivingBase>> evaluator = ExpressionEvaluator
            .evaluator(new AnimationContext<>(entity, null, null, null));
        double weighted = 100;
        for (int index = 0; index < QUERIES.size(); index++) {
            String name = QUERIES.get(index);
            double actual = ValueConversions.asDouble(
                this.expressions.get(name)
                    .evalUnsafe(evaluator));
            require(
                Math.abs(actual - values[index]) < 1.0E-7,
                client,
                stage + " " + name + " actual=" + actual + " expected=" + values[index]);
            weighted += (1 << index) * values[index];
        }
        double actualCombined = ValueConversions.asDouble(this.combined.evalUnsafe(evaluator));
        // The vendored evaluator intentionally performs each binary arithmetic operation as float.
        // Queries themselves return double seconds; the composite expression accumulates float rounding.
        double tolerance = Math.max(1.0E-6D, 4.0D * Math.ulp((float) weighted));
        require(
            Math.abs(actualCombined - weighted) <= tolerance,
            client,
            stage + " combined expression retains branches actual="
                + actualCombined
                + " expected="
                + weighted
                + " tolerance="
                + tolerance);
    }

    private static double[] expected(int using, int eating, int sleeping, int elapsed, int maximum, int remaining) {
        return new double[] { using, eating, sleeping, elapsed / 20.0D, maximum / 20.0D, remaining / 20.0D };
    }

    private static Snapshot snapshot(EntityMaid maid, String name, int clientTicks, double[] values) {
        List<DataWatcher.WatchableObject> watchers = new ArrayList<>();
        for (DataWatcher.WatchableObject source : maid.getDataWatcher()
            .getAllWatched()) {
            Object value = source.getObject();
            if (value instanceof ItemStack stack) value = stack.copy();
            watchers.add(new DataWatcher.WatchableObject(source.getObjectType(), source.getDataValueId(), value));
        }
        return new Snapshot(
            name,
            watchers,
            copy(maid.getItemInHand(MaidInventory.MAIN_HAND)),
            copy(maid.getItemInHand(MaidInventory.OFF_HAND)),
            clientTicks,
            values);
    }

    private static ItemStack copy(ItemStack stack) {
        return stack == null ? null : stack.copy();
    }

    private static void tickUseState(EntityMaid maid, int ticks) throws Exception {
        Field field = EntityMaid.class.getDeclaredField("itemUseState");
        field.setAccessible(true);
        Object state = field.get(maid);
        Method tick = state.getClass()
            .getDeclaredMethod("tick");
        tick.setAccessible(true);
        for (int index = 0; index < ticks; index++) tick.invoke(state);
    }

    private void require(boolean condition, boolean client, String detail) {
        if (!condition) throw new AssertionError(detail);
        if (client) this.clientChecks++;
        else this.serverChecks++;
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result + "\n",
                StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            // shutdown only stops the outer loop. Its normal finally block unloads/saves the world
            // after the current tick, whose remaining vanilla code still needs thePlayer.
            mc.shutdown();
        }
    }

    private record Snapshot(String name, List<DataWatcher.WatchableObject> watchers, ItemStack mainHand,
        ItemStack offhand, int clientTicks, double[] values) {}
}
