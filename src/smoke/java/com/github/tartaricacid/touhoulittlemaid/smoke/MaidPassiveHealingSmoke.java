package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHealEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTickEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.ObfuscationReflectionHelper;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native base-tick probability boundaries and real server-tick passive-healing regression. */
@Mod(
    modid = "tlm_maid_passive_healing_smoke",
    name = "Maid passive healing regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPassiveHealingSmoke {

    private final List<EntityMaid> created = new ArrayList<EntityMaid>();
    private int ticks;
    private int checks;
    private int cases;
    private int naturalStartTick;
    private boolean done;
    private WorldServer world;
    private EntityMaid cancelledHeal;
    private EntityMaid modifiedHeal;
    private EntityMaid cancelledTick;
    private EntityMaid naturalHit;
    private EntityMaid naturalMiss;
    private EntityMaid naturalNoAi;
    private EntityMaid naturalSitting;
    private EntityMaid naturalCancelled;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done) return;
        try {
            if (event.phase == TickEvent.Phase.START) {
                if (this.world != null) loadTickNeighborhood();
                return;
            }
            if (++this.ticks < 40) return;
            if (this.world == null) {
                prepare();
                verifyBaseTicks();
                prepareNaturalTicks();
                this.naturalStartTick = this.ticks;
                return;
            }
            int elapsed = this.ticks - this.naturalStartTick;
            verifyNaturalTicks(elapsed);
            if (elapsed < 5) return;
            System.out.println(
                "MAID_PASSIVE_HEALING_PASS checks=" + this.checks
                    + " cases="
                    + this.cases
                    + " nativeBaseTick=true naturalServerTicks="
                    + elapsed
                    + " chance=double-boundary heal=1 cap=true noAi/sitting/sleeping/wild=true forge=cancel/modify dead=no-revival tickCancellation=true particles=client-only-not-covered");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_PASSIVE_HEALING_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void prepare() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        loadTickNeighborhood();
        for (int x = 32; x < 48; x++) for (int z = 32; z < 48; z++) {
            this.world.setBlock(x, 79, z, Blocks.stone);
        }
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "PassiveHealViewer"),
            new ItemInWorldManager(this.world));
        player.setPosition(34.5D, 80.0D, 34.5D);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(this.world.spawnEntityInWorld(player), "register a real player to keep the native test chunk active");
    }

    private void loadTickNeighborhood() {
        // World.updateEntityWithOptionalForce requires all chunks within 32 blocks of each unforced entity.
        // Loading only (2,2) makes native ticking stop before it even increments ticksExisted.
        for (int x = -1; x <= 5; x++) for (int z = -1; z <= 5; z++) {
            this.world.theChunkProviderServer.loadChunk(x, z);
        }
    }

    private void verifyBaseTicks() {
        // 0.0025 is an upstream double literal. The closest float below it still succeeds.
        verifyRoll(0.0F, true, "zero");
        verifyRoll(Math.nextDown(0.0025F), true, "below-nearest-float");
        verifyRoll(0.0025F, true, "nearest-float-is-below-double");
        verifyRoll(Math.nextUp(0.0025F), false, "first-float-above-double");
        verifyRoll(0.5F, false, "ordinary-miss");

        ++this.cases;
        EntityMaid capped = maid(0.0F);
        capped.setHealth(capped.getMaxHealth() - 0.25F);
        capped.onEntityUpdate();
        check(capped.getHealth() == capped.getMaxHealth(), "one-point heal clamps at the native maximum");
        capped.onEntityUpdate();
        check(capped.getHealth() == capped.getMaxHealth(), "healthy maid never exceeds maximum health");

        ++this.cases;
        EntityMaid zero = maid(0.0F);
        zero.setHealth(0.0F);
        zero.onEntityUpdate();
        check(zero.getHealth() == 0.0F, "native heal cannot revive a zero-health maid");
        check(!zero.isEntityAlive(), "zero-health maid remains non-living");

        ++this.cases;
        EntityMaid dying = maid(0.0F);
        dying.setHealth(0.0F);
        dying.onDeath(DamageSource.generic);
        for (int i = 0; i < 19; i++) dying.onEntityUpdate();
        check(
            dying.getHealth() == 0.0F && !dying.isDead && dying.deathTime == 19,
            "dying maid does not recover before native removal");
        dying.onEntityUpdate();
        check(dying.isDead && dying.getHealth() == 0.0F, "same base tick that removes the dying maid cannot revive it");

        ++this.cases;
        EntityMaid cancelled = maid(0.0F);
        cancelled.setHealth(10.0F);
        this.cancelledHeal = cancelled;
        cancelled.onEntityUpdate();
        check(cancelled.getHealth() == 10.0F, "Forge LivingHealEvent may cancel passive recovery");
        this.cancelledHeal = null;

        ++this.cases;
        EntityMaid modified = maid(0.0F);
        modified.setHealth(10.0F);
        this.modifiedHeal = modified;
        modified.onEntityUpdate();
        check(modified.getHealth() == 10.25F, "Forge LivingHealEvent may modify the one-point recovery");
        this.modifiedHeal = null;

        ++this.cases;
        EntityMaid sleeping = maid(0.0F);
        EntitySit bed = new EntitySit(this.world, 38.5D, 80.82D, 38.5D, EntitySit.MAID_BED, 38, 80, 38);
        sleeping.mountEntity(bed);
        sleeping.setHealth(10.0F);
        check(sleeping.isSleeping(), "production sleep predicate sees the real maid-bed seat");
        sleeping.onEntityUpdate();
        check(sleeping.getHealth() == 11.0F && sleeping.isSleeping(), "passive healing has no sleeping restriction");
        sleeping.mountEntity(null);
        bed.setDead();

        ++this.cases;
        EntityMaid seated = maid(0.0F);
        seated.setSitting(true);
        seated.setHealth(10.0F);
        seated.onEntityUpdate();
        check(seated.getHealth() == 11.0F && seated.isSitting(), "command sitting does not suppress passive recovery");

        ++this.cases;
        EntityMaid paused = maid(0.0F);
        paused.setHealth(10.0F);
        this.cancelledTick = paused;
        int age = paused.ticksExisted;
        paused.onUpdate();
        check(
            paused.ticksExisted == age && paused.getHealth() == 10.0F,
            "MaidTickEvent cancellation suppresses base healing");
        this.cancelledTick = null;

        ++this.cases;
        for (MaidSchedule schedule : MaidSchedule.values()) {
            EntityMaid maid = maid(0.0F);
            maid.setSchedule(schedule);
            maid.setHealth(10.0F);
            maid.onEntityUpdate();
            check(maid.getHealth() == 11.0F, "passive recovery does not depend on the selected schedule: " + schedule);
        }
        for (EntityMaid maid : this.created) maid.setDead();
        this.created.clear();
    }

    private void verifyRoll(float value, boolean expected, String label) {
        ++this.cases;
        EntityMaid maid = maid(value);
        maid.setHealth(10.0F);
        maid.onEntityUpdate();
        check(maid.getHealth() == (expected ? 11.0F : 10.0F), "upstream probability boundary: " + label);
        check(!maid.isTamed(), "wild maids receive the same passive-healing rule");
    }

    private void prepareNaturalTicks() {
        this.naturalHit = natural(0.0F, false, false, 35.5D);
        this.naturalMiss = natural(0.5F, false, false, 37.5D);
        this.naturalNoAi = natural(0.0F, true, false, 39.5D);
        this.naturalSitting = natural(0.0F, true, true, 41.5D);
        this.naturalCancelled = natural(0.0F, true, false, 43.5D);
        this.cancelledTick = this.naturalCancelled;
        this.cases += 5;
    }

    private EntityMaid natural(float roll, boolean noAi, boolean sitting, double x) {
        EntityMaid maid = maid(roll);
        maid.setPosition(x, 80.0D, 42.5D);
        maid.setNoAi(noAi);
        maid.setSitting(sitting);
        maid.setHealth(5.0F);
        check(this.world.spawnEntityInWorld(maid), "spawn a production EntityMaid for real server ticking");
        return maid;
    }

    private void verifyNaturalTicks(int elapsed) {
        for (EntityMaid maid : this.created) {
            int x = MathHelper.floor_double(maid.posX);
            int z = MathHelper.floor_double(maid.posZ);
            check(
                this.world.checkChunksExist(x - 32, 0, z - 32, x + 32, 0, z + 32),
                "native 32-block chunk neighborhood stays loaded for each natural-tick probe");
            check(
                !maid.isDead && maid.addedToChunk && this.world.loadedEntityList.contains(maid),
                "natural-tick probe remains alive and admitted to the native world/chunk lists");
        }
        check(
            this.naturalHit.ticksExisted == elapsed,
            "ordinary production maid receives exactly one native tick per server tick: expected=" + elapsed
                + " actual="
                + this.naturalHit.ticksExisted);
        check(
            this.naturalHit.getHealth() == 5.0F + elapsed,
            "AI-enabled wild maid recovers one point per successful natural tick");
        check(this.naturalMiss.getHealth() == 5.0F, "missed rolls never recover health during natural ticking");
        check(this.naturalNoAi.getHealth() == 5.0F + elapsed, "NoAI does not disable passive recovery");
        check(
            this.naturalSitting.getHealth() == 5.0F + elapsed,
            "sitting does not disable recovery during natural ticking");
        check(
            this.naturalCancelled.ticksExisted == elapsed && this.naturalCancelled.getHealth() == 5.0F,
            "world advances age but cancelled production ticks never recover health");
    }

    private EntityMaid maid(float roll) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.setPosition(36.5D, 80.0D, 36.5D);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        ObfuscationReflectionHelper
            .setPrivateValue(Entity.class, maid, new FixedFloatRandom(roll), "rand", "field_70146_Z");
        this.created.add(maid);
        return maid;
    }

    @SubscribeEvent
    public void heal(LivingHealEvent event) {
        if (event.entityLiving == this.cancelledHeal) event.setCanceled(true);
        if (event.entityLiving == this.modifiedHeal) event.amount = 0.25F;
    }

    @SubscribeEvent
    public void cancelTick(MaidTickEvent event) {
        if (event.getMaid() == this.cancelledTick) event.setCanceled(true);
    }

    private void check(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write passive healing result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class FixedFloatRandom extends Random {

        private static final long serialVersionUID = 1L;
        private final float value;

        private FixedFloatRandom(float value) {
            super(0L);
            this.value = value;
        }

        @Override
        public float nextFloat() {
            return this.value;
        }
    }
}
