package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native dropped-maid damage, void, persistence and ordinary expiry regression. */
@Mod(
    modid = "tlm_stored_item_protection_smoke",
    name = "Stored maid item protection regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidStoredItemProtectionSmoke {

    private int ticks;
    private int assertions;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.theChunkProviderServer.loadChunk(2, 2);
            for (int x = 32; x <= 39; x++) {
                for (int z = 32; z <= 39; z++) {
                    for (int y = 0; y < 5; y++) world.setBlockToAir(x, y, z);
                }
            }
            for (Item type : new Item[] { ModItems.PHOTO, ModItems.FILM, ModItems.SMART_SLAB_HAS_MAID }) {
                verify(world, type);
            }
            EntityItem ordinary = new EntityItem(world, 35.5D, 80.0D, 35.5D, new ItemStack(Items.diamond));
            ordinary.onUpdate();
            ordinary.attackEntityFrom(DamageSource.inFire, 100.0F);
            check(ordinary.isDead, "ordinary drops remain vulnerable");
            System.out.println(
                "MAID_STORED_ITEM_PROTECTION_PASS assertions=" + this.assertions
                    + " types=photo/film/slab damage=fire/lava/explosion void=suspended nbt=roundtrip expiry=unchanged");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_STORED_ITEM_PROTECTION_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void verify(WorldServer world, Item type) {
        ItemStack stack = new ItemStack(type);
        NBTTagCompound maid = new NBTTagCompound();
        maid.setString("OwnerUUID", "regression-owner");
        maid.setInteger("MaidExperience", 1234);
        AbstractStoreMaidItem.setMaidData(stack, maid);
        EntityItem item = new EntityItem(world, 35.5D, 80.0D, 35.5D, stack);
        item.delayBeforeCanPickup = 30;
        item.onUpdate();
        check(item.isEntityInvulnerable(), "stored maid drop becomes invulnerable through native item update");
        for (DamageSource source : new DamageSource[] { DamageSource.inFire, DamageSource.lava,
            new DamageSource("storedItemExplosion").setExplosion() }) {
            item.attackEntityFrom(source, 100.0F);
            check(!item.isDead, "stored maid survives " + source.damageType);
        }
        check(
            AbstractStoreMaidItem.getMaidData(stack)
                .equals(maid),
            "damage preserves complete maid payload");

        item.setPosition(35.5D, -70.0D, 35.5D);
        item.motionX = 0.2D;
        item.motionY = -2.0D;
        item.motionZ = -0.2D;
        int age = item.age;
        for (int i = 0; i < 10; i++) item.onUpdate();
        check(!item.isDead && Math.abs(item.posY) < 1.0E-9D, "void drop remains at world minimum height");
        check(item.motionX == 0.0D && item.motionY == 0.0D && item.motionZ == 0.0D, "void arrest clears motion");
        check(item.age == age + 10 && item.delayBeforeCanPickup == 19, "suspension keeps expiry and pickup clocks");
        NBTTagCompound saved = new NBTTagCompound();
        item.writeToNBT(saved);
        EntityItem loaded = new EntityItem(world);
        loaded.readFromNBT(saved);
        loaded.onUpdate();
        check(
            !loaded.isDead && loaded.isEntityInvulnerable() && Math.abs(loaded.posY) < 1.0E-9D,
            "native NBT roundtrip keeps damage and void protection");
        check(
            AbstractStoreMaidItem.getMaidData(loaded.getEntityItem())
                .equals(maid),
            "reload preserves maid payload");
        loaded.setPosition(35.5D, 80.0D, 35.5D);
        loaded.motionX = loaded.motionY = loaded.motionZ = 0.0D;
        loaded.onUpdate();
        check(loaded.posY == 80.0D, "suspended drop retains no-gravity state after being moved upward");

        world.setBlock(36, 80, 36, Blocks.lava);
        EntityItem lava = new EntityItem(world, 36.5D, 80.1D, 36.5D, stack.copy());
        for (int i = 0; i < 30; i++) lava.onUpdate();
        check(!lava.isDead && lava.getEntityItem().stackSize == 1, "native lava updates preserve the stored item");
        world.setBlockToAir(36, 80, 36);
        loaded.age = loaded.lifespan - 1;
        loaded.onUpdate();
        check(loaded.isDead, "ordinary item expiry remains enabled");
    }

    private void check(boolean condition, String message) {
        ++this.assertions;
        if (!condition) throw new AssertionError(message);
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write stored item protection result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
