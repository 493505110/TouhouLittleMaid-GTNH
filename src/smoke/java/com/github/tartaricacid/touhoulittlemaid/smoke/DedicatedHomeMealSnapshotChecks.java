package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S2APacketParticles;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Public HOME rule starts and real bauble callbacks; delayed feedback observes native particle packets. */
public final class DedicatedHomeMealSnapshotChecks implements AutoCloseable {

    private static final int DURATION = 4;
    private static final ItemFood FOOD = new ItemFood(15, 0.0F, false) {

        @Override
        public int func_150905_g(ItemStack stack) {
            return stack.getItemDamage() == 1 ? 0 : stack.getItemDamage() == 2 ? 14 : 15;
        }

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return DURATION;
        }
    };
    private static final Item BAUBLE = new Item();
    private static DedicatedHomeMealSnapshotChecks active;

    private final List<Entity> fixtures = new ArrayList<>();
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private final List<String> particles = new ArrayList<>();
    private Set<String> oldHomeBlacklist;
    private List<Pattern> oldHomeRegex;
    private WorldServer world;
    private EntityMaid observed;
    private EntityPlayerMP observer;
    private String action;
    private int baubleCalls;
    private int cases;
    private int checks;
    private int ticks;
    private boolean started;
    private boolean closed;

    public static void register() {
        GameRegistry.registerItem(FOOD, "home_start_snapshot_food");
        GameRegistry.registerItem(BAUBLE, "home_start_snapshot_bauble");
        BaubleManager.bind(BAUBLE, new IMaidBauble() {

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack bauble, ItemStack meal, MaidMealType type) {
                if (active == null || active.observed != maid || type != MaidMealType.HOME_MEAL) return;
                ++active.baubleCalls;
                if ("dismount".equals(active.action)) maid.mountEntity(null);
                if ("snapshot".equals(active.action)) meal.setItemDamage(1);
                if ("cooldown".equals(active.action)) maid.recordPicnicMeal(0);
            }
        });
    }

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        if (this.started) throw new IllegalStateException("HOME snapshot checks run only once");
        this.started = true;
        this.world = world;
        this.oldHomeBlacklist = GeneralConfig.maidHomeMealsBlockList;
        this.oldHomeRegex = GeneralConfig.maidHomeMealsBlockListRegex;
        GeneralConfig.maidHomeMealsBlockList = Set.of();
        GeneralConfig.maidHomeMealsBlockListRegex = List.of();
        active = this;
        check(
            List.of("dismount", "snapshot", "rng", "capped-feedback", "cooldown-feedback", "all")
                .contains(mode),
            "known HOME snapshot mode");
        if (mode.equals("dismount") || mode.equals("all")) dismount();
        if (mode.equals("snapshot") || mode.equals("all")) snapshot();
        if (mode.equals("rng") || mode.equals("all")) rng();
        if (mode.equals("capped-feedback") || mode.equals("all")) cappedFeedback();
        if (mode.equals("cooldown-feedback") || mode.equals("all")) cooldownFeedback();
        System.out.println(
            "MAID_HOME_MEAL_SNAPSHOT_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " manualEntityTicks="
                + this.ticks
                + " realBaubleCallbacks=true nativeParticlePackets=true schedulerDriven=false actualSocket=false");
    }

    private void dismount() {
        EntityMaid maid = maid(0);
        ItemStack stack = maid.getItemInHand(0);
        this.action = "dismount";
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        check(
            this.baubleCalls == 1 && maid.ridingEntity == null && maid.isUsingItem(stack),
            "HOME callback really dismounts before native use starts");
        check(maid.getFavorability() == 1 && !maid.canTakePicnicMeal(), "AUD119 HOME reward survives bauble dismount");
        check(stack.stackSize == 3, "HOME starts without early consumption");
        passed("dismount");
    }

    private void snapshot() {
        EntityMaid maid = maid(0);
        ItemStack stack = maid.getItemInHand(0);
        this.action = "snapshot";
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        check(
            this.baubleCalls == 1 && stack.getItemDamage() == 1
                && FOOD.func_150905_g(stack) == 0
                && maid.isUsingItem(stack),
            "HOME callback really changes current nutrition from fifteen to zero");
        check(
            maid.getFavorability() == 1 && !maid.canTakePicnicMeal(),
            "AUD119 HOME uses nutrition captured before bauble mutation");
        check(
            maid.getItemInHand(0) == stack && stack.stackSize == 3,
            "HOME nutrition snapshot does not undo actual bauble mutation");
        passed("snapshot");
    }

    private void rng() {
        EntityMaid maid = maid(0);
        long seed = 119001L;
        Random actual = maid.getRNG();
        actual.setSeed(seed);
        int expectedNext = actual.nextInt();
        actual.setSeed(seed);
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        check(
            maid.getFavorability() == 1 && !maid.canTakePicnicMeal(),
            "HOME exact-multiple nutrition still grants its deterministic point");
        check(
            maid.getRNG()
                .nextInt() == expectedNext,
            "AUD119 HOME exact-multiple nutrition does not advance RNG");

        maid = maid(1);
        seed = 119002L;
        actual = maid.getRNG();
        actual.setSeed(seed);
        expectedNext = actual.nextInt();
        actual.setSeed(seed);
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        check(
            this.baubleCalls == 1 && maid.isUsingItem() && maid.getFavorability() == 0 && !maid.canTakePicnicMeal(),
            "HOME accepted zero-nutrition start still applies zero-point cooldown");
        check(
            maid.getRNG()
                .nextInt() == expectedNext,
            "HOME zero nutrition also skips nonpositive-tail RNG");

        maid = maid(2);
        seed = 119003L;
        actual = maid.getRNG();
        actual.setSeed(seed);
        int roll = actual.nextInt(15);
        expectedNext = actual.nextInt();
        actual.setSeed(seed);
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        check(
            maid.getFavorability() == (roll < 14 ? 1 : 0) && !maid.canTakePicnicMeal(),
            "HOME positive tail still applies one probability roll");
        check(
            maid.getRNG()
                .nextInt() == expectedNext,
            "HOME positive tail advances RNG exactly once");
        passed("rng");
    }

    private void cappedFeedback() {
        EntityMaid maid = maid(0);
        maid.setFavorability(EntityMaid.MAX_FAVORABILITY);
        observeParticles(maid);
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        check(
            maid.getFavorability() == EntityMaid.MAX_FAVORABILITY && !maid.canTakePicnicMeal(),
            "HOME capped start retains cap and applies cooldown");
        advance(maid, DURATION - 1);
        check(this.particles.isEmpty(), "HOME capped feedback waits for the captured use duration");
        advance(maid, 1);
        check(
            this.particles.equals(List.of("heart:8")),
            "AUD119 HOME positive-point feedback survives favorability cap");
        check(
            !maid.isUsingItem() && maid.getItemInHand(0).stackSize == 2,
            "HOME capped feedback completes one actual use");
        passed("capped-feedback");
    }

    private void cooldownFeedback() {
        EntityMaid maid = maid(0);
        check(maid.canTakePicnicMeal(), "HOME cooldown control is eligible before the bauble callback");
        this.action = "cooldown";
        observeParticles(maid);
        maid.startMeal(0, MaidMealType.HOME_MEAL);
        check(
            this.baubleCalls == 1 && maid.getFavorability() == 0 && !maid.canTakePicnicMeal(),
            "HOME bauble starts cooldown before default point application");
        advance(maid, DURATION - 1);
        check(this.particles.isEmpty(), "HOME cooldown feedback waits for the captured use duration");
        advance(maid, 1);
        check(
            this.particles.equals(List.of("heart:8")),
            "AUD119 HOME positive-point feedback survives callback cooldown");
        check(
            !maid.isUsingItem() && maid.getItemInHand(0).stackSize == 2,
            "HOME cooldown feedback completes one actual use");
        passed("cooldown-feedback");
    }

    private EntityMaid maid(int metadata) {
        int x = 1168 + this.fixtures.size() * 3;
        int z = 784;
        this.world.theChunkProviderServer.loadChunk(x >> 4, z >> 4);
        this.world.setBlock(x, 99, z, Blocks.stone, 0, 2);
        this.world.setBlockToAir(x, 100, z);
        this.world.setBlockToAir(x, 101, z);
        EntityMaid maid = new EntityMaid(this.world);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        maid.setPosition(x + 0.5D, 100, z + 0.5D);
        maid.setHealth(maid.getMaxHealth());
        check(this.world.spawnEntityInWorld(maid), "HOME snapshot maid enters native world");
        this.fixtures.add(maid);
        EntitySit seat = new EntitySit(this.world, maid.posX, maid.posY, maid.posZ, EntitySit.HOME_MEAL, x, 99, z);
        check(this.world.spawnEntityInWorld(seat), "HOME snapshot seat enters native world");
        this.fixtures.add(seat);
        maid.mountEntity(seat);
        check(maid.ridingEntity == seat && seat.riddenByEntity == maid, "HOME snapshot starts on actual HOME seat");
        this.observed = maid;
        this.action = null;
        this.baubleCalls = 0;
        this.particles.clear();
        maid.getBaubleInventory()
            .setInventorySlotContents(0, new ItemStack(BAUBLE));
        maid.getMaidInventory()
            .setInventorySlotContents(0, new ItemStack(FOOD, 3, metadata));
        check(
            MaidMealManager.findMeal(MaidMealType.HOME_MEAL, maid, maid.getItemInHand(0), 0) != null,
            "HOME snapshot finds the actual selected default rule");
        return maid;
    }

    private void observeParticles(EntityMaid maid) {
        if (this.observer == null) {
            MinecraftServer server = MinecraftServer.getServer();
            this.observer = new EntityPlayerMP(
                server,
                this.world,
                new GameProfile(UUID.randomUUID(), "HomeSnapshot"),
                new ItemInWorldManager(this.world));
            this.observer.capabilities.disableDamage = true;
            NetworkManager network = new NetworkManager(false);
            this.channels.add(new EmbeddedChannel(network));
            this.observer.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.observer) {

                @Override
                public void sendPacket(Packet packet) {
                    if (!(packet instanceof S2APacketParticles)) return;
                    PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
                    try {
                        packet.writePacketData(buffer);
                        String name = buffer.readStringFromBuffer(64);
                        for (int value = 0; value < 7; value++) buffer.readFloat();
                        particles.add(name + ":" + buffer.readInt());
                    } catch (Exception failure) {
                        throw new IllegalStateException("decode actual native HOME particle packet", failure);
                    } finally {
                        buffer.release();
                    }
                }
            };
            this.observer.setPosition(maid.posX + 1.0D, maid.posY, maid.posZ);
            check(this.world.spawnEntityInWorld(this.observer), "HOME packet observer enters native world");
            this.fixtures.add(this.observer);
        } else this.observer.setPosition(maid.posX + 1.0D, maid.posY, maid.posZ);
        this.particles.clear();
    }

    private void advance(EntityMaid maid, int count) {
        for (int tick = 0; tick < count; tick++) {
            maid.onUpdate();
            ++this.ticks;
        }
    }

    private void check(boolean condition, String label) {
        ++this.checks;
        if (!condition) throw new AssertionError(label);
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_HOME_MEAL_SNAPSHOT_CASE_PASS case=" + name);
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        if (active == this) active = null;
        if (this.started) {
            GeneralConfig.maidHomeMealsBlockList = this.oldHomeBlacklist;
            GeneralConfig.maidHomeMealsBlockListRegex = this.oldHomeRegex;
        }
        this.observed = null;
        if (this.world != null) for (Entity entity : this.fixtures) {
            this.world.removeEntity(entity);
            entity.setDead();
        }
        this.fixtures.clear();
        for (EmbeddedChannel channel : this.channels) channel.finish();
        this.channels.clear();
    }
}
