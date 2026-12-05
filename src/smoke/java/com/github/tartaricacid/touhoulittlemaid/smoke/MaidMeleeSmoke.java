package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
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

    private void checkEnchantmentBehavior() {
        ItemStack sharpness = new ItemStack(Items.iron_sword);
        sharpness.addEnchantment(Enchantment.sharpness, 2);
        equip(sharpness);
        EntityCow cow = healthyCow();
        require(maid.attackEntityAsMob(cow), "sharpness hit");
        close(10.5D, 100.0D - cow.getHealth(), "sharpness II adds native 2.5 damage");
        require(sharpness.getItemDamage() == 1, "enchanted sword retains hit durability");

        ItemStack smite = new ItemStack(Items.iron_sword);
        smite.addEnchantment(Enchantment.smite, 2);
        equip(smite);
        EntityZombie undead = new EntityZombie(world);
        undead.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(100.0D);
        undead.setHealth(100.0F);
        undead.setPosition(34.5D, 80.0D, 32.5D);
        require(maid.attackEntityAsMob(undead), "smite undead hit");
        close(13.0D * (25 - undead.getTotalArmorValue()) / 25.0D, 100.0D - undead.getHealth(), "smite II undead bonus");
        cow = healthyCow();
        require(maid.attackEntityAsMob(cow), "smite ordinary hit");
        close(8.0D, 100.0D - cow.getHealth(), "smite does not add ordinary damage");

        ItemStack knockback = new ItemStack(Items.iron_sword);
        knockback.addEnchantment(Enchantment.knockback, 2);
        equip(knockback);
        cow = healthyCow();
        maid.rotationYaw = 0.0F;
        maid.motionX = 0.25D;
        maid.motionZ = 0.5D;
        require(maid.attackEntityAsMob(cow), "knockback hit");
        require(cow.motionZ > 0.9D, "knockback II changes target velocity");
        close(0.15D, maid.motionX, "knockback damps attacker X velocity");
        close(0.3D, maid.motionZ, "knockback damps attacker Z velocity");
        maid.motionX = 0.0D;
        maid.motionZ = 0.0D;

        ItemStack fireAspect = new ItemStack(Items.iron_sword);
        fireAspect.addEnchantment(Enchantment.fireAspect, 2);
        equip(fireAspect);
        cow = healthyCow();
        require(maid.attackEntityAsMob(cow), "fire aspect hit");
        require(cow.isBurning(), "fire aspect ignites target");

        CombatProbeEnchantment probe = new CombatProbeEnchantment(freeEnchantmentId());
        ItemStack attackerHelmet = new ItemStack(Items.leather_helmet);
        attackerHelmet.addEnchantment(probe, 1);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, attackerHelmet);
        ItemStack targetHelmet = new ItemStack(Items.leather_helmet);
        targetHelmet.addEnchantment(probe, 1);
        cow = healthyCow();
        cow.setCurrentItemOrArmor(4, targetHelmet);
        probe.attacker = maid;
        probe.victim = cow;
        require(maid.attackEntityAsMob(cow), "enchantment callbacks hit");
        require(probe.attackCalls == 1 && probe.hurtCalls == 1, "native enchantment callbacks reach both participants");

        ItemStack rejectedWeapon = new ItemStack(Items.iron_sword);
        rejectedWeapon.addEnchantment(Enchantment.fireAspect, 2);
        rejectedWeapon.addEnchantment(Enchantment.knockback, 2);
        equip(rejectedWeapon);
        EntityCow rejected = new EntityCow(world) {

            @Override
            public boolean attackEntityFrom(DamageSource source, float amount) {
                return false;
            }
        };
        rejected.setCurrentItemOrArmor(4, targetHelmet.copy());
        rejected.setPosition(34.5D, 80.0D, 32.5D);
        probe.victim = rejected;
        require(!maid.attackEntityAsMob(rejected), "rejected hit result");
        require(
            !rejected.isBurning() && rejected.motionX == 0.0D && rejected.motionZ == 0.0D,
            "rejected hit has no fire or knockback");
        require(rejectedWeapon.getItemDamage() == 0, "rejected hit does not consume weapon durability");
        require(probe.attackCalls == 1 && probe.hurtCalls == 1, "rejected hit does not invoke enchantment callbacks");
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, null);
        equip(null);
        System.out.println(
            "MAID_MELEE_ENCHANTMENT_PASS sharpness=true smite=true knockback=true fire=true callbacks=true rejected=true");
    }

    private EntityCow healthyCow() {
        EntityCow cow = new EntityCow(world);
        cow.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(100.0D);
        cow.setHealth(100.0F);
        cow.setPosition(34.5D, 80.0D, 32.5D);
        return cow;
    }

    private int freeEnchantmentId() {
        for (int id = Math.min(255, Enchantment.enchantmentsList.length - 1); id >= 0; id--) {
            if (Enchantment.enchantmentsList[id] == null) return id;
        }
        throw new AssertionError("no free isolated smoke enchantment ID");
    }

    private void checkFairyFlightSpeed() {
        EntityCow destination = new EntityCow(world);
        EntityFairy fairy = new EntityFairy(world);
        destination.setPosition(48.5D, 90.0D + fairy.height * 0.5D - destination.getEyeHeight(), 32.5D);
        double adult = flightDistance(fairy, destination);
        fairy.setBabyFairy(true);
        double baby = flightDistance(fairy, destination);
        close(1.2D, baby / adult, "baby fairy flight boost");
        fairy.setBabyFairy(true);
        close(baby, flightDistance(fairy, destination), "repeated baby setter does not stack speed");
        NBTTagCompound saved = new NBTTagCompound();
        fairy.writeToNBT(saved);
        EntityFairy restored = new EntityFairy(world);
        restored.readFromNBT(saved);
        require(restored.isBabyFairy(), "baby flag survives fairy NBT");
        close(baby, flightDistance(restored, destination), "reloaded baby retains flight boost");
        restored.setBabyFairy(false);
        close(adult, flightDistance(restored, destination), "adult setter restores flight speed");
        System.out.println(
            "MAID_FAIRY_FLIGHT_PASS adult=" + adult
                + " baby="
                + baby
                + " ratio="
                + baby / adult
                + " nbt=true toggle=true");
    }

    private double flightDistance(EntityFairy fairy, EntityLivingBase destination) {
        fairy.setPosition(32.5D, 90.0D, 32.5D);
        fairy.motionX = 0.0D;
        fairy.motionY = 0.0D;
        fairy.motionZ = 0.0D;
        fairy.setAttackTarget(destination);
        for (int step = 0; step < 10; step++) {
            fairy.moveEntityWithHeading(0.0F, 0.0F);
        }
        return fairy.posX - 32.5D;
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
                    checkEnchantmentBehavior();
                    checkFairyFlightSpeed();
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

    private static final class CombatProbeEnchantment extends Enchantment {

        private EntityLivingBase attacker;
        private EntityLivingBase victim;
        private int attackCalls;
        private int hurtCalls;

        private CombatProbeEnchantment(int id) {
            super(id, 1, EnumEnchantmentType.all);
        }

        @Override
        public void func_151368_a(EntityLivingBase user, Entity target, int level) {
            if (user == this.attacker && target == this.victim) this.attackCalls++;
        }

        @Override
        public void func_151367_b(EntityLivingBase user, Entity attacker, int level) {
            if (user == this.victim && attacker == this.attacker) this.hurtCalls++;
        }
    }
}
