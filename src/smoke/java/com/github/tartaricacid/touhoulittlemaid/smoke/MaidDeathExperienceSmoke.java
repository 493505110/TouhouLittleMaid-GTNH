package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.UUID;

import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDeathEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.ObfuscationReflectionHelper;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native death timing and stored-experience payout regression. */
@Mod(
    modid = "tlm_maid_death_experience_smoke",
    name = "Maid death experience regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidDeathExperienceSmoke {

    private int ticks;
    private int assertions;
    private boolean done;
    private EntityMaid cancelMaid;
    private EntityMaid cancelForge;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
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
            EntityPlayerMP owner = player(world);
            verify(world, owner, 1234, false, true);
            verify(world, owner, 1234, true, true);
            verify(world, owner, 0, false, true);
            verify(world, owner, 91, false, false);
            world.getGameRules()
                .setOrCreateGameRule("doMobLoot", "true");
            verifyCancelled(world, owner, false);
            verifyCancelled(world, owner, true);
            verifyReload(world, owner, 10);
            verifyReload(world, owner, 19);
            EntityMaid alive = maid(world, owner, 73);
            for (int i = 0; i < 25; i++) alive.onUpdate();
            check(experience(world) == 0, "living maids never pay out stored experience");
            System.out.println(
                "MAID_DEATH_EXPERIENCE_PASS assertions=" + this.assertions
                    + " death=environment/player zero=no-animal-xp gamerule=off cancellation=maid/forge timing=20 once=true");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_DEATH_EXPERIENCE_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void verify(WorldServer world, EntityPlayerMP owner, int stored, boolean playerHit, boolean loot) {
        clearOrbs(world);
        world.getGameRules()
            .setOrCreateGameRule("doMobLoot", String.valueOf(loot));
        EntityMaid maid = maid(world, owner, stored);
        if (playerHit) maid.attackEntityFrom(DamageSource.causePlayerDamage(owner), 1.0F);
        maid.setHealth(0.0F);
        maid.onDeath(playerHit ? DamageSource.causePlayerDamage(owner) : DamageSource.generic);
        check(experience(world) == 0, "accepted death does not pay XP before the native death timer");
        for (int i = 0; i < 19; i++) maid.onUpdate();
        check(experience(world) == 0 && !maid.isDead, "no XP before death tick 20");
        maid.onUpdate();
        check(maid.isDead && experience(world) == (loot ? stored : 0), "native death payout equals all stored XP");
        int hits = ObfuscationReflectionHelper
            .getPrivateValue(net.minecraft.entity.EntityLivingBase.class, maid, "recentlyHit", "field_70718_bc");
        check(playerHit ? hits > 0 : hits == 0, "payout does not invent persistent player hit attribution");
        maid.onDeath(DamageSource.generic);
        maid.onUpdate();
        check(experience(world) == (loot ? stored : 0), "repeated death callbacks do not duplicate XP");
        NBTTagCompound film = ItemFilm.getRebornData(ItemFilm.maidToFilm(maid));
        check(!film.hasKey("MaidExperience"), "revival film cannot duplicate the paid out experience");
        clearOrbs(world);
    }

    private void verifyCancelled(WorldServer world, EntityPlayerMP owner, boolean forge) {
        EntityMaid maid = maid(world, owner, 89);
        if (forge) this.cancelForge = maid;
        else this.cancelMaid = maid;
        maid.setHealth(0.0F);
        maid.onDeath(DamageSource.generic);
        for (int i = 0; i < 25; i++) maid.onUpdate();
        check(!maid.isDead && maid.getHealth() > 0.0F, "cancelled death restores a living maid");
        check(maid.getExperience() == 89 && experience(world) == 0, "cancelled death retains stored XP without orbs");
        this.cancelForge = this.cancelMaid = null;
        maid.setDead();
    }

    private void verifyReload(WorldServer world, EntityPlayerMP owner, int elapsed) {
        EntityMaid original = maid(world, owner, 357);
        original.setHealth(0.0F);
        original.onDeath(DamageSource.generic);
        for (int i = 0; i < elapsed; i++) original.onUpdate();
        NBTTagCompound saved = new NBTTagCompound();
        original.writeToNBT(saved);
        world.removeEntity(original);
        EntityMaid loaded = new EntityMaid(world);
        loaded.readFromNBT(saved);
        check(
            loaded.deathTime == elapsed && loaded.getExperience() == 357,
            "native NBT reload retains death timer and all unpaid experience");
        for (int i = elapsed; i < 20; i++) loaded.onUpdate();
        check(loaded.isDead && experience(world) == 357, "reloaded dying maid pays all experience at tick 20");
        loaded.onUpdate();
        check(experience(world) == 357, "reloaded death cannot pay experience twice");
        clearOrbs(world);
    }

    @SubscribeEvent
    public void cancel(MaidDeathEvent event) {
        if (event.getMaid() == this.cancelMaid) event.setCanceled(true);
    }

    @SubscribeEvent
    public void cancel(LivingDeathEvent event) {
        if (event.entityLiving == this.cancelForge) event.setCanceled(true);
    }

    private EntityMaid maid(WorldServer world, EntityPlayerMP owner, int experience) {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(36.5D, 80.0D, 36.5D);
        maid.setMaidOwner(owner);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        maid.setExperience(experience);
        check(world.spawnEntityInWorld(maid), "spawn a native maid");
        return maid;
    }

    private EntityPlayerMP player(WorldServer world) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "DeathXpOwner"),
            new ItemInWorldManager(world));
        player.setPosition(32.5D, 80.0D, 32.5D);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        player.playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(world.spawnEntityInWorld(player), "register the owner in the native world");
        return player;
    }

    private static int experience(WorldServer world) {
        int result = 0;
        for (Object entry : world.loadedEntityList) {
            if (entry instanceof EntityXPOrb && !((EntityXPOrb) entry).isDead)
                result += ((EntityXPOrb) entry).getXpValue();
        }
        return result;
    }

    private static void clearOrbs(WorldServer world) {
        for (Object entry : new ArrayList<Object>(world.loadedEntityList)) {
            if (entry instanceof EntityXPOrb) ((EntityXPOrb) entry).setDead();
        }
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
            throw new IllegalStateException("write death experience result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
