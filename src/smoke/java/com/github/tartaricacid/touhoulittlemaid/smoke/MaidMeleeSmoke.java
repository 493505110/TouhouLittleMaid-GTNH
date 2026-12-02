package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import net.minecraft.entity.EntityList;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/** MIT. Isolated Forge 1.7.10 regression for equipment attributes and the actual melee AI. */
@Mod(
    modid = "tlm_melee_smoke",
    name = "Maid melee smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public class MaidMeleeSmoke {

    private WorldServer world;
    private EntityMaid maid;
    private EntityZombie target;
    private EntityPlayer owner;
    private ForgeChunkManager.Ticket chunkTicket;
    private int aiHits;
    private int tick;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        EntityRegistry.registerModEntity(StationaryZombie.class, "melee_target", 0, this, 64, 1, false);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(this, (tickets, loadedWorld) -> {
            for (ForgeChunkManager.Ticket ticket : tickets) {
                ForgeChunkManager.releaseTicket(ticket);
            }
        });
    }

    private void setup() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000);
        if (Boolean.getBoolean("tlm.melee.ignoreFixture")) {
            require(
                GeneralConfig.maidAttackIgnore.contains("tlm_melee_smoke:melee_target"),
                "explicit namespaced entity ignore entry loaded");
            require(
                !GeneralConfig.maidAttackIgnore.contains("mekanism:robit"),
                "explicit ignore list overrides upstream defaults");
        } else {
            require(GeneralConfig.maidAttackIgnore.contains("mekanism:robit"), "upstream Robit ignore default loaded");
        }
        chunkTicket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
        require(chunkTicket != null, "chunk loading ticket");
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                ForgeChunkManager.forceChunk(chunkTicket, new ChunkCoordIntPair(x, z));
            }
        }
        for (int x = -1; x <= 5; x++) {
            for (int z = -1; z <= 5; z++) {
                world.theChunkProviderServer.loadChunk(x, z);
            }
        }
        for (int x = 16; x <= 48; x++) {
            for (int z = 16; z <= 48; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
            }
        }
        maid = new EntityMaid(world);
        maid.setPosition(32.5, 80, 32.5);
        maid.setSitting(true);
        require(world.spawnEntityInWorld(maid), "spawn maid");
        checkDamage(2, "empty hand");
        equip(new ItemStack(Items.iron_sword));
        checkDamage(8, "iron sword immediate");
    }

    private void equip(ItemStack item) {
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, item);
    }

    private void checkDamage(double expected, String label) {
        double attribute = maid.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getAttributeValue();
        close(expected, attribute, label + " attribute");
        EntityCow cow = new EntityCow(world);
        cow.setPosition(34.5, 80, 32.5);
        require(maid.attackEntityAsMob(cow), label + " hit");
        double damage = cow.getMaxHealth() - cow.getHealth();
        close(expected, damage, label + " damage");
        System.out.println("MAID_MELEE_PASS " + label + " attribute=" + attribute + " damage=" + damage);
    }

    private void close(double expected, double actual, String label) {
        require(Math.abs(expected - actual) < 0.0001, label + " expected=" + expected + " actual=" + actual);
    }

    private void require(boolean result, String label) {
        if (!result) throw new AssertionError(label);
    }

    @SubscribeEvent
    public void hurt(LivingHurtEvent event) {
        if (event.entityLiving == target && event.source.getEntity() == maid) {
            close(8, event.ammount, "AI raw damage at tick " + tick);
            aiHits++;
        }
    }

    private void startAiScenario() {
        maid.setDead();
        owner = FakePlayerFactory.getMinecraft(world);
        owner.setPosition(32.5, 80, 35.5);
        maid = new EntityMaid(world) {

            @Override
            public EntityPlayer getOwner() {
                return owner;
            }
        };
        maid.getRNG()
            .setSeed(Long.getLong("tlm.smoke.seed", 0));
        maid.setMaidOwner(owner);
        maid.setPosition(32.5, 80, 32.5);
        maid.setSchedule(MaidSchedule.ALL);
        equip(new ItemStack(Items.iron_sword));
        require(maid.setTask(TaskAttack.ID), "set melee task");
        require(world.spawnEntityInWorld(maid), "spawn melee maid");
        target = new StationaryZombie(world);
        target.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(1000);
        target.setHealth(1000);
        target.setPosition(34, 80, 32.5);
        require(world.spawnEntityInWorld(target), "spawn AI target");
        require(EntityList.getEntityString(target) != null, "AI target must have a registry name");
        if (Boolean.getBoolean("tlm.melee.ignoreFixture")) {
            require(!maid.canAttackTarget(target), "configured namespaced ID matches legacy dot entity ID");
            System.out.println(
                "MAID_MELEE_IGNORE_PASS configured=tlm_melee_smoke:melee_target actual="
                    + EntityList.getEntityString(target)
                    + " normalized=1");
            try {
                Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
            } catch (java.io.IOException failure) {
                throw new IllegalStateException("write ignore fixture result", failure);
            }
            ForgeChunkManager.releaseTicket(chunkTicket);
            done = true;
            MinecraftServer.getServer()
                .initiateShutdown();
            return;
        }
        require(maid.canAttackTarget(target), "registered AI target must pass the real attack list");
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            switch (++tick) {
                case 40:
                    setup();
                    break;
                case 65:
                    require(!maid.isDead, "server must retain the animal-based maid");
                    require(maid.ticksExisted >= 25, "maid must receive world ticks count=" + maid.ticksExisted);
                    checkDamage(8, "iron sword after 25 ticks");
                    equip(new ItemStack(Items.diamond_sword));
                    checkDamage(9, "diamond sword replacement");
                    equip(new ItemStack(Items.stone_sword));
                    checkDamage(7, "stone sword replacement");
                    maid.getMaidInventory()
                        .decrStackSize(MaidInventory.MAIN_HAND, 1);
                    checkDamage(2, "remove sword");
                    equip(new ItemStack(Items.iron_sword));
                    maid.getMaidInventory()
                        .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.diamond_sword));
                    checkDamage(8, "offhand does not add attack");
                    break;
                case 90:
                    checkDamage(8, "replacements survive vanilla tick");
                    NBTTagCompound tag = new NBTTagCompound();
                    maid.writeToNBT(tag);
                    checkDamage(8, "save preserves live attribute");
                    maid.setDead();
                    maid = new EntityMaid(world);
                    maid.readFromNBT(tag);
                    require(world.spawnEntityInWorld(maid), "spawn restored maid");
                    checkDamage(8, "restored sword immediate");
                    break;
                case 115:
                    require(!maid.isDead, "server must retain the restored maid");
                    require(
                        maid.ticksExisted >= 25,
                        "restored maid must receive world ticks count=" + maid.ticksExisted);
                    checkDamage(8, "restored sword after tick");
                    EntityZombie zombie = new EntityZombie(world);
                    zombie.setPosition(34.5, 80, 32.5);
                    require(maid.attackEntityAsMob(zombie), "zombie hit");
                    close(
                        8 * (25 - zombie.getTotalArmorValue()) / 25.0,
                        zombie.getMaxHealth() - zombie.getHealth(),
                        "zombie armor reduction");
                    maid.getMaidInventory()
                        .getStackInSlotOnClosing(MaidInventory.MAIN_HAND);
                    checkDamage(2, "closing removes weapon attribute");
                    startAiScenario();
                    break;
                case 650:
                    require(!maid.isDead, "server must retain the AI maid");
                    require(maid.ticksExisted >= 535, "AI maid must receive world ticks count=" + maid.ticksExisted);
                    close(
                        8,
                        maid.getEntityAttribute(SharedMonsterAttributes.attackDamage)
                            .getAttributeValue(),
                        "AI iron sword attribute");
                    require(
                        aiHits > 0,
                        "AI must attack by tick 650 target=" + maid.getAttackTarget()
                            + " activity="
                            + maid.getBrain()
                                .getActivity()
                            + " distance="
                            + maid.getDistanceToEntity(target));
                    require(target.getHealth() < 1000, "AI must damage target");
                    System.out.println("MAID_MELEE_AI_650_PASS hits=" + aiHits + " health=" + target.getHealth());
                    System.out.println(
                        "MAID_MELEE_COMPLETE_PASS java=" + System.getProperty("java.version")
                            + " seed="
                            + Long.getLong("tlm.smoke.seed", 0));
                    Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                    ForgeChunkManager.releaseTicket(chunkTicket);
                    done = true;
                    MinecraftServer.getServer()
                        .initiateShutdown();
                    break;
                default:
                    break;
            }
            if (target != null) {
                target.setPosition(34, 80, 32.5);
                target.motionX = 0;
                target.motionY = 0;
                target.motionZ = 0;
            }
        } catch (Throwable failure) {
            System.out.println("MAID_MELEE_FAIL tick=" + tick);
            failure.printStackTrace();
            if (chunkTicket != null) ForgeChunkManager.releaseTicket(chunkTicket);
            done = true;
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    public static class StationaryZombie extends EntityZombie {

        public StationaryZombie(World world) {
            super(world);
        }

        @Override
        protected boolean isAIEnabled() {
            return false;
        }

        @Override
        protected void updateEntityActionState() {}

        @Override
        protected boolean canDespawn() {
            return false;
        }

        @Override
        public void setFire(int seconds) {}
    }
}
