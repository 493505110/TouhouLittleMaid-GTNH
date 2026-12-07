package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.EntityAITempt;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.goal.MaidTemptGoal;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native world goal injection, natural creeper avoidance and animal temptation regression. */
@Mod(
    modid = "tlm_vanilla_ai_smoke",
    name = "Maid vanilla mob AI regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidVanillaAiSmoke {

    private static final int X = 1696;
    private static final int Y = 100;
    private static final int Z = 1696;
    private final List<Entity> created = new ArrayList<Entity>();
    private WorldServer world;
    private EntityPlayerMP owner;
    private EntityMaid maid;
    private EntityCreature mob;
    private MaidTemptGoal goal;
    private int ticks;
    private int checks;
    private int phase;
    private int started;
    private int startAge;
    private double initialDistance;
    private boolean sawRunning;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done) return;
        try {
            if (event.phase == TickEvent.Phase.START) {
                if (this.world != null) loadChunks();
                return;
            }
            if (++this.ticks < 40) return;
            if (this.world == null) {
                prepare();
                checkRegistration();
                startCreeper();
                return;
            }
            observe();
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_VANILLA_AI_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void prepare() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.difficultySetting = EnumDifficulty.NORMAL;
        loadChunks();
        for (int x = X - 24; x <= X + 36; x++) {
            for (int z = Z - 24; z <= Z + 40; z++) {
                this.world.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y <= Y + 3; y++) this.world.setBlockToAir(x, y, z);
            }
        }
        MinecraftServer server = MinecraftServer.getServer();
        this.owner = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "VanillaAiOwner"),
            new ItemInWorldManager(this.world));
        this.owner.capabilities.disableDamage = true;
        this.owner.capabilities.isCreativeMode = true;
        this.owner.setPosition(X - 5.5D, Y, Z + 7.5D);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.owner.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        spawn(this.owner);
    }

    private void loadChunks() {
        for (int cx = (X - 64) >> 4; cx <= (X + 80) >> 4; cx++) {
            for (int cz = (Z - 64) >> 4; cz <= (Z + 80) >> 4; cz++) this.world.theChunkProviderServer.loadChunk(cx, cz);
        }
    }

    private void checkRegistration() throws Exception {
        EntityCreeper creeper = positioned(new EntityCreeper(this.world), X + 18.5D, Z + 18.5D);
        spawn(creeper);
        check(avoidCount(creeper) == 1, "server spawn injects one maid avoidance goal");
        MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(creeper, this.world));
        check(avoidCount(creeper) == 1, "repeated same-instance join keeps one avoidance goal");
        EntityCreeper restoredCreeper = reload(creeper);
        check(avoidCount(restoredCreeper) == 1, "NBT reconstruction plus native spawn restores avoidance");
        creeper.setDead();
        restoredCreeper.setDead();

        EntityCow cow = spawn(positioned(new EntityCow(this.world), X + 18.5D, Z + 18.5D));
        checkTemptPriority(cow);
        MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(cow, this.world));
        check(temptCount(cow) == 1, "repeated same-instance animal join adds no duplicate");
        EntityCow restoredCow = reload(cow);
        checkTemptPriority(restoredCow);
        EntitySheep sheep = spawn(positioned(new EntitySheep(this.world), X + 18.5D, Z + 18.5D));
        checkTemptPriority(sheep);
        EntityHorse horse = spawn(positioned(new EntityHorse(this.world), X + 18.5D, Z + 18.5D));
        check(temptCount(horse) == 0, "animal with no native temptation goal receives none");
        cow.setDead();
        restoredCow.setDead();
        sheep.setDead();
        horse.setDead();

        // A distinct first native task proves that item, priority, speed and scare settings are copied.
        EntityCow configured = positioned(new EntityCow(this.world), X + 6.5D, Z + 12.5D);
        configured.tasks.taskEntries.clear();
        configured.tasks.addTask(7, new EntityAITempt(configured, 1.7D, Items.carrot, true));
        configured.tasks.addTask(2, new EntityAITempt(configured, 0.4D, Items.wheat, false));
        spawn(configured);
        MaidTemptGoal copied = temptGoal(configured);
        for (EntityAITasks.EntityAITaskEntry entry : configured.tasks.taskEntries) {
            if (entry.action == copied)
                check(entry.priority == 7, "copies the first native temptation entry's priority");
        }
        EntityMaid tempter = maid(Z + 12.5D);
        tempter.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.wheat));
        check(!copied.shouldExecute(), "second native task's wheat is not substituted for the first task's carrot");
        tempter.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.carrot));
        check(copied.shouldExecute(), "copied native single-item food accepts carrot");
        copied.startExecuting();
        configured.onGround = true;
        copied.updateTask();
        check(
            !configured.getNavigator()
                .noPath(),
            "copied native task establishes a real navigation path");
        Field speed = PathNavigate.class.getDeclaredField("speed");
        speed.setAccessible(true);
        check(speed.getDouble(configured.getNavigator()) == 1.7D, "copied speed reaches native navigation");
        tempter.setPosition(X + 1.0D, Y, Z + 12.5D);
        check(!copied.continueExecuting(), "copied canScare flag ends temptation after nearby position movement");
        copied.resetTask();
        configured.setDead();
        tempter.setDead();
    }

    private static int avoidCount(EntityCreeper creeper) {
        int count = 0;
        for (EntityAITasks.EntityAITaskEntry entry : creeper.tasks.taskEntries) {
            if (entry.action.getClass()
                .getName()
                .endsWith("$MaidAvoidGoal")) count++;
        }
        return count;
    }

    private static int temptCount(EntityAnimal animal) {
        int count = 0;
        for (EntityAITasks.EntityAITaskEntry entry : animal.tasks.taskEntries)
            if (entry.action instanceof MaidTemptGoal) count++;
        return count;
    }

    private static MaidTemptGoal temptGoal(EntityAnimal animal) {
        for (EntityAITasks.EntityAITaskEntry entry : animal.tasks.taskEntries) {
            if (entry.action instanceof MaidTemptGoal) return (MaidTemptGoal) entry.action;
        }
        throw new AssertionError("native animal has no injected maid temptation goal");
    }

    private void checkTemptPriority(EntityAnimal animal) {
        int nativePriority = -1;
        int maidPriority = -2;
        for (EntityAITasks.EntityAITaskEntry entry : animal.tasks.taskEntries) {
            if (nativePriority < 0 && entry.action instanceof EntityAITempt) nativePriority = entry.priority;
            if (entry.action instanceof MaidTemptGoal) maidPriority = entry.priority;
        }
        check(
            temptCount(animal) == 1 && nativePriority == maidPriority,
            "native animal receives one same-priority maid temptation task");
    }

    @SuppressWarnings("unchecked")
    private <T extends Entity> T reload(T original) {
        NBTTagCompound data = new NBTTagCompound();
        check(original.writeToNBTOptional(data), "native entity writes a registry-tagged NBT snapshot");
        T restored = (T) EntityList.createEntityFromNBT(data, this.world);
        check(restored != null && restored != original, "native NBT creates a fresh entity instance");
        return spawn(restored);
    }

    private EntityMaid maid(double z) {
        EntityMaid maid = positioned(new EntityMaid(this.world), X + 0.5D, z);
        maid.func_152115_b(
            this.owner.getUniqueID()
                .toString());
        maid.setTamed(true);
        maid.setNoAi(true);
        return spawn(maid);
    }

    private void startCreeper() {
        this.maid = maid(Z + 0.5D);
        this.mob = spawn(positioned(new EntityCreeper(this.world), X + 4.5D, Z + 0.5D));
        this.mob.getRNG()
            .setSeed(0L);
        this.initialDistance = this.mob.getDistanceSqToEntity(this.maid);
        phase(1);
    }

    private void startCow(boolean offhand) {
        if (this.mob != null) this.mob.setDead();
        if (this.maid != null) this.maid.setDead();
        this.maid = maid(Z + 12.5D);
        this.maid.getMaidInventory()
            .setInventorySlotContents(
                offhand ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND,
                new ItemStack(Items.wheat));
        EntityCow cow = spawn(positioned(new EntityCow(this.world), X + 7.5D, Z + 12.5D));
        this.mob = cow;
        this.goal = temptGoal(cow);
        this.initialDistance = this.mob.getDistanceSqToEntity(this.maid);
        this.sawRunning = false;
        phase(offhand ? 3 : 2);
    }

    private void startScare() {
        this.mob.setDead();
        this.maid.setDead();
        this.owner.inventory.setInventorySlotContents(0, null);
        this.maid = maid(Z + 26.5D);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.fish));
        // Keep the ocelot within range while its idle goals run during the real 100-tick cooldown.
        for (int x = X + 3; x <= X + 6; x++) for (int z = Z + 25; z <= Z + 28; z++) {
            if (x == X + 3 || x == X + 6 || z == Z + 25 || z == Z + 28) {
                this.world.setBlock(x, Y, z, Blocks.stone);
                this.world.setBlock(x, Y + 1, z, Blocks.stone);
            }
        }
        EntityOcelot ocelot = spawn(positioned(new EntityOcelot(this.world), X + 4.5D, Z + 26.5D));
        this.mob = ocelot;
        this.goal = temptGoal(ocelot);
        phase(5);
    }

    private void phase(int phase) {
        this.phase = phase;
        this.started = this.ticks;
        this.startAge = this.mob.ticksExisted;
    }

    private void observe() {
        int elapsed = this.ticks - this.started;
        check(
            this.mob.ticksExisted == this.startAge + elapsed,
            "native mob receives each real world tick in phase " + this.phase);
        if (this.phase == 1) {
            if (elapsed >= 20 && this.mob.getDistanceSqToEntity(this.maid) > this.initialDistance + 9.0D) {
                check(
                    ((EntityCreeper) this.mob).getCreeperState() < 0,
                    "natural creeper flees without starting to ignite");
                System.out.println(
                    "MAID_VANILLA_AI_AVOID_PASS elapsed=" + elapsed
                        + " distanceSq="
                        + this.mob.getDistanceSqToEntity(this.maid));
                startCow(false);
            }
        } else if (this.phase == 2 || this.phase == 3) {
            this.sawRunning |= this.goal.isRunning();
            if (this.sawRunning && this.mob.getDistanceSqToEntity(this.maid) < 6.25D) {
                check(this.initialDistance >= 49.0D, "natural animal starts seven blocks from its tempter");
                System.out.println(
                    "MAID_VANILLA_AI_TEMPT_PASS hand=" + (this.phase == 2 ? "main" : "off") + " elapsed=" + elapsed);
                if (this.phase == 2) startCow(true);
                else {
                    this.maid.getMaidInventory()
                        .setInventorySlotContents(MaidInventory.OFF_HAND, null);
                    phase(4);
                }
            }
        } else if (this.phase == 4 && elapsed >= 3) {
            check(!this.goal.isRunning(), "removing matching food stops the animal's maid temptation task");
            startScare();
        } else if (this.phase == 5 && this.goal.isRunning()) {
            this.maid.rotationYaw += 90.0F;
            phase(6);
        } else if (this.phase == 6 && elapsed >= 3) {
            check(this.goal.isRunning(), "rotation alone does not scare the upstream maid temptation task");
            this.maid.setPosition(this.maid.posX + 0.25D, this.maid.posY, this.maid.posZ);
            phase(7);
        } else if (this.phase == 7 && !this.goal.isRunning()) {
            check(elapsed <= 3, "nearby maid movement scares the real animal goal promptly");
            phase(8);
        } else if (this.phase == 8) {
            if (elapsed <= 95) check(!this.goal.isRunning(), "scared goal respects its loaded-entity-tick cooldown");
            if (this.goal.isRunning()) {
                check(elapsed >= 97 && elapsed <= 105, "scared animal retries after approximately 100 world ticks");
                System.out.println(
                    "MAID_VANILLA_AI_PASS checks=" + this.checks
                        + " registration=true sameInstanceDuplicate=false nbtReconstruction=true copiedParameters=true creeperNaturalFlee=true mainHand=true offHand=true foodRemoval=true positionScare=true rotationAllowed=true cooldownTicks="
                        + elapsed);
                complete("PASS");
            }
        }
        if (elapsed > (this.phase == 8 ? 110 : 180))
            throw new AssertionError("vanilla AI phase timed out: " + this.phase);
    }

    private static <T extends Entity> T positioned(T entity, double x, double z) {
        entity.setLocationAndAngles(x, Y, z, 0.0F, 0.0F);
        return entity;
    }

    private <T extends Entity> T spawn(T entity) {
        check(
            this.world.spawnEntityInWorld(entity),
            "spawn native " + entity.getClass()
                .getSimpleName());
        this.created.add(entity);
        return entity;
    }

    private void check(boolean condition, String label) {
        this.checks++;
        if (!condition) throw new AssertionError(label);
    }

    private void complete(String result) {
        this.done = true;
        for (Entity entity : this.created) entity.setDead();
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write vanilla AI smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
