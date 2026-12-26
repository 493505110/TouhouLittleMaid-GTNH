package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Set;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidMendingEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPickupEvent;
import com.github.tartaricacid.touhoulittlemaid.compat.etfuturum.EtFuturumMendingCompat;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.PickType;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBaubleHelper;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Isolated Forge 1.7.10 regression for optional Mending XP repair. */
@Mod(
    modid = "tlm_maid_mending_smoke",
    name = "Maid Mending smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidMendingSmoke {

    private boolean cancelNextExperience;
    private boolean cancelNextPowerPoint;
    private boolean done;
    private int ticks;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) {
            return;
        }
        try {
            testPickupRepair();
            complete("PASS");
            System.out.println(
                "MAID_MENDING_PASS etf=" + Loader.isModLoaded("etfuturum")
                    + " orb=1 powerPoint=1 bauble="
                    + (Loader.isModLoaded("etfuturum") ? "1" : "0")
                    + " lockedBauble="
                    + (Loader.isModLoaded("etfuturum") ? "1" : "0")
                    + " storageScope="
                    + (Loader.isModLoaded("etfuturum") ? "1" : "0")
                    + " blocklist=1 configurableBlocklist="
                    + (Loader.isModLoaded("etfuturum") ? "2" : "0")
                    + " cancellation=1 fallback=1");
        } catch (Throwable failure) {
            failure.printStackTrace();
            complete("FAIL");
            System.err.println("MAID_MENDING_FAIL " + failure);
        }
    }

    @SubscribeEvent
    public void cancelPickup(MaidPickupEvent.ExperienceResult event) {
        if (this.cancelNextExperience) {
            this.cancelNextExperience = false;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void cancelPickup(MaidPickupEvent.PowerPointResult event) {
        if (this.cancelNextPowerPoint) {
            this.cancelNextPowerPoint = false;
            event.setCanceled(true);
        }
    }

    private ItemStack ratioTarget;
    private float ratio;

    @SubscribeEvent
    public void ratio(MaidMendingEvent event) {
        if (event.getStack() == ratioTarget) event.setRatio(ratio);
    }

    private void testRatios(EntityMaid maid, Enchantment mending) {
        clearMaidItems(maid);
        ratioTarget = enchanted(Items.iron_sword, mending, 50);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, ratioTarget);
        maid.setExperience(0);
        ratio = 1.5F;
        require(maid.pickupExperience(spawnOrb(maid, 5)), "fractional orb");
        require(ratioTarget.getItemDamage() == 43 && maid.getExperience() == 2, "truncate repair and XP independently");
        ratio = 3;
        maid.pickupPowerPoint(spawnPowerPoint(maid, 20));
        require(ratioTarget.getItemDamage() == 28 && maid.getExperience() == 2, "high ratio never debits stored XP");
        ratio = 0;
        maid.pickupExperience(spawnOrb(maid, 5));
        require(ratioTarget.getItemDamage() == 28 && maid.getExperience() == 7, "zero ratio");
        for (float invalid : new float[] { -1, Float.NaN, Float.POSITIVE_INFINITY }) {
            ratio = invalid;
            maid.pickupExperience(spawnOrb(maid, 1));
        }
        require(ratioTarget.getItemDamage() == 22 && maid.getExperience() == 7, "invalid ratios retain default");
        ratioTarget = null;
        System.out.println("MAID_RATIO_PASS");
    }

    private void testDeathProtection(WorldServer world) {
        Item totem = cpw.mods.fml.common.registry.GameRegistry.findItem("etfuturum", "totem_of_undying");
        require(totem != null, "Et Futurum totem registered");
        for (Item item : new Item[] { totem, ModItems.ULTRAMARINE_ORB_ELIXIR }) {
            EntityMaid probe = new EntityMaid(world);
            probe.setTamed(true);
            probe.setHealth(2);
            ItemStack stack = new ItemStack(item);
            probe.getBaubleInventory()
                .setInventorySlotContents(0, stack);
            DamageSource bypass = new DamageSource("mod.bypass").setDamageAllowedInCreativeMode();
            DamageSource absolute = new DamageSource("mod.absolute").setDamageBypassesArmor()
                .setDamageIsAbsolute();
            for (DamageSource source : new DamageSource[] { null, DamageSource.outOfWorld, bypass }) {
                require(
                    !MaidBaubleHelper.canPreventDeath(probe, source) && !MaidBaubleHelper.onDeath(probe, source),
                    "bypass rejected");
                require(
                    probe.getBaubleInventory()
                        .getStackInSlot(0) == stack && stack.stackSize == 1
                        && stack.getItemDamage() == 0
                        && probe.getHealth() == 2,
                    "bypass preserves bauble and health");
            }
            require(
                MaidBaubleHelper.canPreventDeath(probe, absolute) && MaidBaubleHelper.onDeath(probe, absolute),
                "absolute damage alone does not bypass");
            require(probe.getHealth() == (item == totem ? 1 : probe.getMaxHealth()), "revival health");
            if (item == totem) require(
                probe.getBaubleInventory()
                    .getStackInSlot(0) == null,
                "consume totem");
        }
        System.out.println("MAID_DEATH_SOURCE_PASS");
    }

    private void testPickupRepair() {
        WorldServer world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.theChunkProviderServer.loadChunk(2, 2);
        for (int x = 32; x <= 37; x++) {
            for (int z = 32; z <= 36; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
            }
        }

        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(33.5D, 80.0D, 33.5D);
        maid.setTamed(true);
        maid.setPickupEnabled(true);
        maid.setPickupType(PickType.ONLY_XP);
        require(world.spawnEntityInWorld(maid), "spawn pickup maid");

        Enchantment mending = EtFuturumMendingCompat.getMendingEnchantment();
        boolean hasEtFuturum = Loader.isModLoaded("etfuturum");
        boolean expectedEtFuturum = Boolean.parseBoolean(System.getProperty("tlm.mending.expectedEtF", "false"));
        require(hasEtFuturum == expectedEtFuturum, "Et Futurum runtime matches the smoke expectation");
        require(
            GeneralConfig.maidMendingBlocklist.contains("touhou_little_maid:ultramarine_orb_elixir"),
            "default Mending blocklist contains the upstream elixir item");
        if (hasEtFuturum) {
            require(mending != null, "Et Futurum Mending is enabled and registered");
            testExperienceOrbRepair(maid, mending);
            testRatios(maid, mending);
            testDeathProtection(world);
            testPowerPointBackpackRepair(maid, mending);
            testExperienceOrbDoesNotRepairStorage(maid, mending);
            testBaubleRepair(maid, mending);
            testLockedBaubleRepair(maid, mending);
            testMendingBlocklist(maid, mending);
            testConfiguredMendingBlocklist(maid, mending);
            testCanceledExperienceOrb(maid, mending);
            testCanceledPowerPoint(maid);
        } else {
            require(mending == null, "missing Et Futurum has no Mending lookup result");
            testVanillaFallback(maid);
            testCanceledExperienceOrb(maid, null);
            testCanceledPowerPoint(maid);
        }
    }

    private void testExperienceOrbRepair(EntityMaid maid, Enchantment mending) {
        clearMaidItems(maid);
        ItemStack sword = enchanted(Items.iron_sword, mending, 6);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, sword);
        maid.setExperience(0);
        EntityXPOrb orb = spawnOrb(maid, 5);

        require(maid.pickupExperience(orb), "Mending XP orb is accepted");
        require(sword.getItemDamage() == 0, "XP orb repairs one equipped Mending item");
        require(maid.getExperience() == 2, "only XP left after repair is stored on the maid");
        require(orb.isDead, "repaired XP orb is consumed");
    }

    private void testPowerPointBackpackRepair(EntityMaid maid, Enchantment mending) {
        clearMaidItems(maid);
        maid.setMaidBackpackId("small_backpack");
        ItemStack pickaxe = enchanted(Items.iron_pickaxe, mending, 6);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, pickaxe);
        maid.setExperience(0);
        EntityPowerPoint point = spawnPowerPoint(maid, 20);

        maid.pickupPowerPoint(point);
        require(pickaxe.getItemDamage() == 0, "P point repairs a Mending item in available storage");
        require(maid.getExperience() == 2, "P point stores XP left after repair");
        require(point.isDead, "repaired P point is consumed");
        maid.setMaidBackpackId("");
    }

    private void testExperienceOrbDoesNotRepairStorage(EntityMaid maid, Enchantment mending) {
        clearMaidItems(maid);
        maid.setMaidBackpackId("small_backpack");
        ItemStack pickaxe = enchanted(Items.iron_pickaxe, mending, 6);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, pickaxe);
        maid.setExperience(0);
        EntityXPOrb orb = spawnOrb(maid, 5);

        require(maid.pickupExperience(orb), "storage-only Mending XP orb is accepted");
        require(pickaxe.getItemDamage() == 6, "XP orb does not repair a backpack item");
        require(maid.getExperience() == 5, "XP orb value is preserved when only storage has Mending");
        maid.setMaidBackpackId("");
    }

    private void testBaubleRepair(EntityMaid maid, Enchantment mending) {
        clearMaidItems(maid);
        ItemStack bauble = enchanted(ModItems.EXPLOSION_PROTECT_BAUBLE, mending, 6);
        maid.getBaubleInventory()
            .setInventorySlotContents(0, bauble);
        maid.setExperience(0);
        EntityXPOrb orb = spawnOrb(maid, 5);

        require(maid.pickupExperience(orb), "Mending XP orb is accepted for bauble repair");
        require(bauble.getItemDamage() == 0, "equipped Mending bauble is repaired");
        require(maid.getExperience() == 2, "bauble repair consumes the corresponding XP");
    }

    private void testMendingBlocklist(EntityMaid maid, Enchantment mending) {
        clearMaidItems(maid);
        ItemStack elixir = enchanted(ModItems.ULTRAMARINE_ORB_ELIXIR, mending, 3);
        maid.getBaubleInventory()
            .setInventorySlotContents(0, elixir);
        maid.setExperience(0);
        EntityXPOrb orb = spawnOrb(maid, 2);

        require(maid.pickupExperience(orb), "blocklisted item XP orb is accepted");
        require(elixir.getItemDamage() == 3, "upstream blocklisted elixir is not repaired");
        require(maid.getExperience() == 2, "blocklisted item's XP goes to maid experience");
    }

    private void testConfiguredMendingBlocklist(EntityMaid maid, Enchantment mending) {
        Set<String> previousBlocklist = GeneralConfig.maidMendingBlocklist;
        try {
            GeneralConfig.maidMendingBlocklist = Collections.singleton("minecraft:iron_sword");
            clearMaidItems(maid);
            ItemStack sword = enchanted(Items.iron_sword, mending, 3);
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, sword);
            maid.setExperience(0);
            EntityXPOrb orb = spawnOrb(maid, 2);

            require(maid.pickupExperience(orb), "config-blocklisted Mending XP orb is accepted");
            require(sword.getItemDamage() == 3, "configured Mending blocklist excludes arbitrary registry items");
            require(maid.getExperience() == 2, "configured blocklisted item's XP goes to maid experience");

            clearMaidItems(maid);
            ItemStack powerPointSword = enchanted(Items.iron_sword, mending, 3);
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, powerPointSword);
            maid.setExperience(0);
            EntityPowerPoint point = spawnPowerPoint(maid, 20);

            maid.pickupPowerPoint(point);
            require(powerPointSword.getItemDamage() == 3, "configured Mending blocklist also applies to P points");
            require(maid.getExperience() == 5, "configured P point blocklist preserves all converted XP");
        } finally {
            GeneralConfig.maidMendingBlocklist = previousBlocklist;
        }
    }

    private void testLockedBaubleRepair(EntityMaid maid, Enchantment mending) {
        clearMaidItems(maid);
        ItemStack bauble = enchanted(ModItems.EXPLOSION_PROTECT_BAUBLE, mending, 6);
        maid.getBaubleInventory()
            .setInventorySlotContents(29, bauble);
        maid.setExperience(0);
        EntityXPOrb orb = spawnOrb(maid, 5);

        require(maid.pickupExperience(orb), "locked-slot Mending XP orb is accepted");
        require(bauble.getItemDamage() == 0, "Mending scans every upstream bauble handler slot");
        require(maid.getExperience() == 2, "locked bauble repair consumes the corresponding XP");
    }

    private void testVanillaFallback(EntityMaid maid) {
        clearMaidItems(maid);
        ItemStack sword = new ItemStack(Items.iron_sword);
        sword.setItemDamage(8);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, sword);
        maid.setExperience(0);
        EntityXPOrb orb = spawnOrb(maid, 5);

        require(maid.pickupExperience(orb), "XP pickup works without Et Futurum");
        require(sword.getItemDamage() == 8, "absence of Et Futurum does not repair vanilla items");
        require(maid.getExperience() == 5, "without Et Futurum all XP is stored by the maid");

        maid.setExperience(0);
        EntityPowerPoint point = spawnPowerPoint(maid, 20);
        maid.pickupPowerPoint(point);
        require(maid.getExperience() == 5, "without Et Futurum all P point XP is stored by the maid");
        require(point.isDead, "P point is still consumed without Et Futurum");
    }

    private void testCanceledExperienceOrb(EntityMaid maid, Enchantment mending) {
        clearMaidItems(maid);
        ItemStack sword = mending == null ? new ItemStack(Items.iron_sword) : enchanted(Items.iron_sword, mending, 6);
        sword.setItemDamage(6);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, sword);
        maid.setExperience(0);
        EntityXPOrb orb = spawnOrb(maid, 5);
        this.cancelNextExperience = true;

        require(!maid.pickupExperience(orb), "canceled XP event prevents pickup");
        require(sword.getItemDamage() == 6, "canceled XP event cannot repair equipment");
        require(maid.getExperience() == 0 && !orb.isDead, "canceled XP remains untouched");
        orb.setDead();
    }

    private void testCanceledPowerPoint(EntityMaid maid) {
        clearMaidItems(maid);
        maid.setExperience(0);
        EntityPowerPoint point = spawnPowerPoint(maid, 20);
        this.cancelNextPowerPoint = true;

        maid.pickupPowerPoint(point);
        require(maid.getExperience() == 0 && !point.isDead, "canceled P point remains untouched");
        point.setDead();
    }

    private EntityXPOrb spawnOrb(EntityMaid maid, int value) {
        EntityXPOrb orb = new EntityXPOrb(maid.worldObj, maid.posX, maid.posY + 0.5D, maid.posZ, value);
        orb.ticksExisted = 3;
        require(maid.worldObj.spawnEntityInWorld(orb), "spawn XP orb");
        return orb;
    }

    private EntityPowerPoint spawnPowerPoint(EntityMaid maid, int value) {
        EntityPowerPoint point = new EntityPowerPoint(maid.worldObj, maid.posX, maid.posY + 0.5D, maid.posZ, value);
        require(maid.worldObj.spawnEntityInWorld(point), "spawn P point");
        return point;
    }

    private static ItemStack enchanted(Item item, Enchantment enchantment, int damage) {
        ItemStack stack = new ItemStack(item);
        stack.setItemDamage(damage);
        stack.addEnchantment(enchantment, 1);
        return stack;
    }

    private static void clearMaidItems(EntityMaid maid) {
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
            maid.getMaidInventory()
                .setInventorySlotContents(slot, null);
        }
        for (int slot = 0; slot < maid.getBaubleInventory()
            .getSizeInventory(); slot++) {
            maid.getBaubleInventory()
                .setInventorySlotContents(slot, null);
        }
        maid.setMaidBackpackId("");
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("write maid mending smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
