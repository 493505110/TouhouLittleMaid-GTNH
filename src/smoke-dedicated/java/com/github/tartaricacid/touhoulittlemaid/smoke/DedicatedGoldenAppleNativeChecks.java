package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.StatList;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. One native golden apple suite shared by standalone and formal dedicated controllers. */
public final class DedicatedGoldenAppleNativeChecks implements AutoCloseable {

    private WorldServer world;
    private TrackingPlayer player;
    private EmbeddedChannel channel;
    private int checks;
    private int cases;
    private boolean observingDestroy;
    private int destroyEvents;
    private boolean destroyedAppleOnly;
    private int foodCases;
    private int controls;
    private EntityMaid observedMaid;
    private ItemStack expectedStack;
    private ItemStack eventStack;
    private int eventCount;
    private int eventRemaining;
    private int destroyAtEatEvent;
    private boolean eventEffectsApplied;
    private boolean mutateRemainder;

    private final String mode;
    private boolean started;

    public DedicatedGoldenAppleNativeChecks(String mode) {
        this.mode = mode;
    }

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world) {
        if (this.started) throw new IllegalStateException("native golden apple checks run only once");
        this.started = true;
        this.world = world;
        MinecraftForge.EVENT_BUS.register(this);
        check("all".equals(mode) || "count".equals(mode) || "payload".equals(mode), "known golden apple mode");
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.theChunkProviderServer.loadChunk(2, 2);
        for (int x = 40; x <= 46; x++) {
            for (int z = 40; z <= 46; z++) world.setBlock(x, 79, z, Blocks.stone, 0, 2);
        }
        boolean[] creativeOrder = "count".equals(mode) ? new boolean[] { true, false } : new boolean[] { false, true };
        for (boolean creative : creativeOrder) {
            for (boolean enchanted : new boolean[] { false, true }) {
                for (int count : new int[] { 1, 3 }) verify(creative, enchanted, count, false);
            }
        }
        for (boolean creative : new boolean[] { false, true }) {
            for (boolean enchanted : new boolean[] { false, true }) verify(creative, enchanted, 3, true);
        }
        verifyControl(false);
        verifyControl(true);
        check(cases == 14 && foodCases == 12 && controls == 2, "all native golden apple scenarios completed");
        System.out.println(
            "MAID_GOLDEN_APPLE_NATIVE_PASS mode=" + mode
                + " cases="
                + cases
                + " foodCases="
                + foodCases
                + " controls="
                + controls
                + " checks="
                + checks
                + " nativePlayerInteraction=true creativeRestore=true realRemainder=true listenerMutation=true itemDestroyEvents=true ownerStable=true actualSocket=false");
    }

    @Override
    public void close() {
        this.observingDestroy = false;
        this.observedMaid = null;
        this.expectedStack = null;
        MinecraftForge.EVENT_BUS.unregister(this);
        cleanupPlayer();
    }

    private void verify(boolean creative, boolean enchanted, int count, boolean mutate) {
        String label = "creative=" + creative + " enchanted=" + enchanted + " count=" + count + " mutate=" + mutate;
        player = createPlayer();
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        player.setSneaking(true);
        ItemStack apples = new ItemStack(Items.golden_apple, count, enchanted ? 1 : 0);
        apples.setStackDisplayName("Native golden apple");
        apples.getTagCompound()
            .setInteger("NativeAppleMarker", 107);
        player.inventory.setInventorySlotContents(0, apples);
        EntityMaid maid = sourceMaid();
        String ownerId = maid.func_152113_b();
        observedMaid = maid;
        expectedStack = apples;
        eventStack = null;
        eventCount = 0;
        eventRemaining = -1;
        destroyAtEatEvent = -1;
        eventEffectsApplied = false;
        mutateRemainder = mutate;
        destroyEvents = 0;
        destroyedAppleOnly = true;
        try {
            check(world.spawnEntityInWorld(maid), label + " source joins native world");
            observingDestroy = true;
            try {
                check(player.interactWith(maid), label + " native player interaction succeeds");
            } finally {
                observingDestroy = false;
            }
            check(eventCount == 1, label + " exactly one post-eat event");
            if (!"count".equals(mode)) {
                check(eventStack == apples, label + " post-eat event retains actual remainder object");
                check(eventRemaining == count - 1, label + " post-eat event sees shrunk count");
            }
            ItemStack held = player.getHeldItem();
            if (creative) {
                check(held == apples, label + " native creative retains original apple stack");
                check(held.stackSize == count, label + " native creative restores original count");
            } else if (count == 1) {
                check(held == null, label + " survival clears exhausted apple slot");
            } else {
                check(
                    held == apples && held.stackSize == count - 1 + (mutate ? 1 : 0),
                    label + " survival keeps exact actual remainder");
            }
            if (held != null) {
                check(
                    held.getDisplayName()
                        .equals("Native golden apple")
                        && held.getTagCompound()
                            .getInteger("NativeAppleMarker") == 107,
                    label + " remaining stack retains original name and NBT");
                if (mutate) {
                    check(
                        held.getTagCompound()
                            .getBoolean("NativeAfterEatMutation"),
                        label + " event listener NBT mutation reaches actual hand");
                    check(
                        held.getItemDamage() == (enchanted ? 0 : 1),
                        label + " event listener metadata mutation reaches actual hand");
                }
            }
            int expectedDestroyed = !creative && count == 1 ? 1 : 0;
            check(
                destroyEvents == expectedDestroyed && destroyedAppleOnly,
                label + " native item-destroy event count expected=" + expectedDestroyed + " actual=" + destroyEvents);
            check(destroyAtEatEvent == 0, label + " post-eat event precedes native player destruction");
            check(eventEffectsApplied, label + " post-eat event observes applied food effects");
            effect(maid, Potion.regeneration, enchanted ? 400 : 100, 1, label);
            effect(maid, Potion.field_76444_x, 2400, enchanted ? 3 : 0, label);
            check(maid.getAbsorptionAmount() == (enchanted ? 16.0F : 4.0F), label + " expected absorption amount");
            if (enchanted) {
                effect(maid, Potion.resistance, 6000, 0, label);
                effect(maid, Potion.fireResistance, 6000, 0, label);
            } else {
                check(
                    !maid.isPotionActive(Potion.resistance) && !maid.isPotionActive(Potion.fireResistance),
                    label + " ordinary apple does not apply enchanted effects");
            }
            Achievement achievement = (Achievement) StatList
                .func_151177_a("achievement.touhou_little_maid.eat_enchanted_golden_apple");
            check(
                achievement != null && player.func_147099_x()
                    .hasAchievementUnlocked(achievement) == enchanted,
                label + " achievement uses original food type before post-eat metadata mutation");
            check(
                maid.isTamed() && ownerId.equals(maid.func_152113_b()) && maid.isOwnedBy(player),
                label + " owner stable");
            check(
                maid.isSitting() && maid.ridingEntity == null && maid.riddenByEntity == null && player.guiOpens == 0,
                label + " no sitting riding or GUI fallback");
            foodCases++;
            cases++;
            System.out.println("MAID_GOLDEN_APPLE_NATIVE_CASE_PASS kind=food " + label);
        } finally {
            observedMaid = null;
            expectedStack = null;
            world.removeEntity(maid);
            maid.setDead();
            cleanupPlayer();
        }
    }

    private void verifyControl(boolean owner) {
        player = createPlayer();
        player.setSneaking(!owner);
        ItemStack apples = new ItemStack(Items.golden_apple, 3);
        player.inventory.setInventorySlotContents(0, apples);
        EntityMaid maid = sourceMaid();
        if (!owner) maid.func_152115_b(
            UUID.randomUUID()
                .toString());
        String ownerId = maid.func_152113_b();
        observedMaid = maid;
        eventCount = 0;
        try {
            check(world.spawnEntityInWorld(maid), "control source joins native world");
            boolean handled = player.interactWith(maid);
            check(handled == owner, "control owner normal opens GUI and visitor sneak declines");
            check(
                eventCount == 0 && maid.getActivePotionEffects()
                    .isEmpty(),
                "control does not feed apple or post eat event");
            check(player.getHeldItem() == apples && apples.stackSize == 3, "control preserves held stack");
            check(maid.isSitting() && ownerId.equals(maid.func_152113_b()), "control keeps owner and sitting state");
            check(player.guiOpens == (owner ? 1 : 0), "control owner normal GUI routing");
            controls++;
            cases++;
            System.out
                .println("MAID_GOLDEN_APPLE_NATIVE_CASE_PASS kind=control owner=" + owner + " sneaking=" + !owner);
        } finally {
            observedMaid = null;
            world.removeEntity(maid);
            maid.setDead();
            cleanupPlayer();
        }
    }

    @SubscribeEvent
    public void afterEat(MaidAfterEatEvent event) {
        if (event.getMaid() != observedMaid) return;
        eventCount++;
        eventStack = event.getFoodAfterEat();
        eventRemaining = eventStack == null ? -1 : eventStack.stackSize;
        destroyAtEatEvent = destroyEvents;
        eventEffectsApplied = observedMaid.isPotionActive(Potion.regeneration)
            && observedMaid.isPotionActive(Potion.field_76444_x);
        if (mutateRemainder && eventStack != null) {
            eventStack.stackSize++;
            eventStack.getTagCompound()
                .setBoolean("NativeAfterEatMutation", true);
            eventStack.setItemDamage(eventStack.getItemDamage() > 0 ? 0 : 1);
        }
    }

    @SubscribeEvent
    public void onItemDestroyed(PlayerDestroyItemEvent event) {
        if (observingDestroy && event.entityPlayer == player) {
            destroyEvents++;
            destroyedAppleOnly &= event.original == expectedStack && event.original != null
                && event.original.getItem() == Items.golden_apple;
        }
    }

    private EntityMaid sourceMaid() {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(43.5D, 80, 43.5D);
        maid.setMaidOwner(player);
        maid.setNoAi(true);
        maid.setSitting(true);
        return maid;
    }

    private void effect(EntityMaid maid, Potion potion, int duration, int amplifier, String label) {
        PotionEffect active = maid.getActivePotionEffect(potion);
        check(
            active != null && active.getDuration() == duration && active.getAmplifier() == amplifier,
            label + " food effect id=" + potion.id + " duration=" + duration + " amplifier=" + amplifier);
    }

    private TrackingPlayer createPlayer() {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer owner = new TrackingPlayer(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "GoldenAppleOwner"),
            new ItemInWorldManager(world));
        owner.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        owner.inventory.currentItem = 0;
        owner.setPosition(42.5D, 80, 41.5D);
        owner.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        channel = new EmbeddedChannel(owner.playerNetServerHandler.netManager);
        check(world.spawnEntityInWorld(owner), "real registered owner joins native world");
        return owner;
    }

    private void cleanupPlayer() {
        if (player != null) {
            world.removeEntity(player);
            player.setDead();
            player = null;
        }
        if (channel != null) {
            channel.finish();
            channel = null;
        }
    }

    private void check(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError(label);
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int guiOpens;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void openGui(Object mod, int guiId, World world, int x, int y, int z) {
            guiOpens++;
        }
    }
}
