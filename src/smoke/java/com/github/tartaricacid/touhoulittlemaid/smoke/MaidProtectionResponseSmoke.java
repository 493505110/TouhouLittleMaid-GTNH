package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.DamageSource;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import org.apache.commons.lang3.mutable.MutableFloat;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAttackEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidDamageEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidHurtEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Accepted native injury responses and natural fire, drowning and mixed-potion regression. */
@Mod(
    modid = "tlm_protection_response_smoke",
    name = "Maid protection response regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidProtectionResponseSmoke {

    private static final int X = 1888;
    private static final int Y = 100;
    private static final int Z = 1888;
    private final List<Entity> created = new ArrayList<Entity>();
    private final List<String> trace = new ArrayList<String>();
    private final List<String> particles = new ArrayList<String>();
    private WorldServer world;
    private EntityPlayerMP owner;
    private EntityMaid traceSubject;
    private String cancelStage = "";
    private boolean extensionCancels;
    private int extensionCalls;
    private EntityMaid fire;
    private EntityMaid drown;
    private EntityMaid magic;
    private EntityCow burningCow;
    private ItemStack fireBauble;
    private ItemStack drownBauble;
    private ItemStack magicBauble;
    private int ticks;
    private int naturalStart;
    private int checks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        BaubleManager.bind(Items.feather, new IMaidBauble() {

            @Override
            public boolean onInjured(EntityMaid maid, ItemStack stack, DamageSource source, MutableFloat damage) {
                if (maid == traceSubject) {
                    trace.add("extension");
                    extensionCalls++;
                    return extensionCancels;
                }
                return false;
            }
        });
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
                verifyAcceptedDamage();
                beginNaturalResponses();
                return;
            }
            observeNaturalResponses();
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_PROTECTION_RESPONSE_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void prepare() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.getGameRules()
            .setOrCreateGameRule("doFireTick", "false");
        this.world.difficultySetting = EnumDifficulty.NORMAL;
        loadChunks();
        for (int x = X - 8; x <= X + 40; x++) for (int z = Z - 8; z <= Z + 40; z++) {
            this.world.setBlock(x, Y - 1, z, Blocks.stone);
            for (int y = Y; y <= Y + 3; y++) this.world.setBlockToAir(x, y, z);
        }
        MinecraftServer server = MinecraftServer.getServer();
        this.owner = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "ProtectOwner"),
            new ItemInWorldManager(this.world));
        this.owner.capabilities.disableDamage = true;
        this.owner.capabilities.isCreativeMode = true;
        this.owner.setPosition(X + 28.5D, Y, Z + 28.5D);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.owner.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.owner) {

            @Override
            public void sendPacket(Packet packet) {
                if (packet instanceof S19PacketEntityStatus) {
                    PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
                    try {
                        packet.writePacketData(buffer);
                        buffer.readInt();
                        byte status = buffer.readByte();
                        if (status == EntityMaid.STATUS_BAUBLE_CLOUD) particles.add("cloud");
                        if (status == EntityMaid.STATUS_BAUBLE_BUBBLE) particles.add("bubble");
                    } catch (Exception failure) {
                        throw new IllegalStateException("read actual entity status packet", failure);
                    } finally {
                        buffer.release();
                    }
                }
            }
        };
        spawn(this.owner);
        this.world.getPlayerManager()
            .addPlayer(this.owner);
        this.owner.loadedChunks.clear();
    }

    private void loadChunks() {
        for (int cx = (X - 48) >> 4; cx <= (X + 80) >> 4; cx++) {
            for (int cz = (Z - 48) >> 4; cz <= (Z + 80) >> 4; cz++) this.world.theChunkProviderServer.loadChunk(cx, cz);
        }
    }

    private EntityMaid maid(Item item, double x, double z) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.func_152115_b(
            this.owner.getUniqueID()
                .toString());
        maid.setTamed(true);
        maid.setNoAi(true);
        maid.setLocationAndAngles(x, Y, z, 0.0F, 0.0F);
        if (item != null) maid.getBaubleInventory()
            .setInventorySlotContents(0, new ItemStack(item));
        spawn(maid);
        this.world.getEntityTracker()
            .func_85172_a(this.owner, this.world.getChunkFromChunkCoords(maid.chunkCoordX, maid.chunkCoordZ));
        check(
            this.world.getEntityTracker()
                .getTrackingPlayers(maid)
                .contains(this.owner),
            "owner tracks status source");
        return maid;
    }

    private EntityMaid direct(Item item) {
        EntityMaid maid = maid(item, X + 32.5D, Z + 32.5D);
        this.traceSubject = maid;
        this.trace.clear();
        this.particles.clear();
        this.cancelStage = "";
        this.extensionCancels = false;
        this.extensionCalls = 0;
        return maid;
    }

    private void verifyAcceptedDamage() {
        for (String stage : Arrays.asList("attack", "forge_attack", "hurt", "forge_hurt")) {
            EntityMaid maid = direct(ModItems.FIRE_PROTECT_BAUBLE);
            this.cancelStage = stage;
            maid.attackEntityFrom(DamageSource.inFire, 4.0F);
            check(maid.getHealth() == maid.getMaxHealth(), "cancellation at " + stage + " retains health");
            check(
                damage(maid, 0) == 0 && !maid.isPotionActive(Potion.fireResistance),
                "cancellation at " + stage + " consumes no bauble or response");
            check(agentCount() == 0, "cancellation at " + stage + " spawns no extinguisher");
            check(this.particles.isEmpty(), "cancelled injury emits no response particles");
            if ("hurt".equals(stage)) {
                check(this.trace.contains("forge_hurt"), "ordinary listener receives zeroed outer event");
                check(this.trace.contains("receive_zero"), "receiveCanceled listener receives uncanceled zero");
            }
            maid.setDead();
        }
        EntityMaid immune = direct(ModItems.FIRE_PROTECT_BAUBLE);
        immune.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 100));
        immune.attackEntityFrom(DamageSource.inFire, 4.0F);
        check(damage(immune, 0) == 0 && agentCount() == 0, "existing fire immunity prevents protection consumption");
        immune.setDead();

        EntityMaid absorbed = direct(ModItems.FIRE_PROTECT_BAUBLE);
        absorbed.setAbsorptionAmount(4.0F);
        absorbed.attackEntityFrom(DamageSource.inFire, 4.0F);
        check(
            absorbed.getAbsorptionAmount() == 0.0F && damage(absorbed, 0) == 0,
            "fully absorbed injury spends absorption without spending protection");
        check(
            !absorbed.isPotionActive(Potion.fireResistance),
            "fully absorbed injury does not grant the fire response");
        absorbed.setDead();

        EntityMaid cooldown = direct(ModItems.FIRE_PROTECT_BAUBLE);
        cooldown.attackEntityFrom(DamageSource.generic, 2.0F);
        check(
            cooldown.getHealth() == cooldown.getMaxHealth() - 2.0F,
            "control injury reaches native health and hurt cooldown");
        cooldown.attackEntityFrom(DamageSource.inFire, 2.0F);
        check(
            damage(cooldown, 0) == 0 && !cooldown.isPotionActive(Potion.fireResistance),
            "native hurt cooldown rejects a hit before protection");
        cooldown.attackEntityFrom(DamageSource.inFire, 3.0F);
        check(
            damage(cooldown, 0) == 1 && cooldown.isPotionActive(Potion.fireResistance),
            "larger accepted cooldown damage triggers one fire response");
        check(
            cooldown.getHealth() == cooldown.getMaxHealth() - 2.0F,
            "accepted fire protection retains the remaining health");
        cooldown.setDead();
        clearAgents();

        EntityMaid ordered = direct(null);
        ordered.getBaubleInventory()
            .setInventorySlotContents(0, new ItemStack(Items.feather));
        ordered.getBaubleInventory()
            .setInventorySlotContents(1, new ItemStack(ModItems.FIRE_PROTECT_BAUBLE));
        ordered.attackEntityFrom(DamageSource.inFire, 4.0F);
        check(
            this.trace.equals(Arrays.asList("attack", "forge_attack", "hurt", "forge_hurt", "extension")),
            "accepted callbacks precede protection in the native damage phase");
        check(
            this.extensionCalls == 1 && damage(ordered, 1) == 1,
            "earlier extension and builtin protection run once in slot order");
        check(!this.trace.contains("damage"), "protected injury stops before MaidDamageEvent");
        ordered.setDead();
        clearAgents();

        EntityMaid extensionFirst = direct(null);
        extensionFirst.getBaubleInventory()
            .setInventorySlotContents(0, new ItemStack(Items.feather));
        extensionFirst.getBaubleInventory()
            .setInventorySlotContents(1, new ItemStack(ModItems.FIRE_PROTECT_BAUBLE));
        this.extensionCancels = true;
        extensionFirst.attackEntityFrom(DamageSource.inFire, 4.0F);
        check(
            this.extensionCalls == 1 && damage(extensionFirst, 1) == 0 && agentCount() == 0,
            "earlier cancelling extension prevents builtin side effects");
        extensionFirst.setDead();

        EntityMaid builtinFirst = direct(ModItems.FIRE_PROTECT_BAUBLE);
        builtinFirst.getBaubleInventory()
            .setInventorySlotContents(1, new ItemStack(Items.feather));
        builtinFirst.attackEntityFrom(DamageSource.inFire, 4.0F);
        check(
            damage(builtinFirst, 0) == 1 && this.extensionCalls == 0,
            "earlier builtin cancellation skips later extensions");
        builtinFirst.setDead();
        clearAgents();

        EntityMaid lastCharge = direct(ModItems.FIRE_PROTECT_BAUBLE);
        ItemStack fragile = lastCharge.getBaubleInventory()
            .getStackInSlot(0);
        fragile.setItemDamage(fragile.getMaxDamage() - 1);
        lastCharge.attackEntityFrom(DamageSource.inFire, 4.0F);
        check(
            lastCharge.getBaubleInventory()
                .getStackInSlot(0) == null,
            "last durability point removes the protection item");
        check(
            lastCharge.isPotionActive(Potion.fireResistance) && agentCount() == 1,
            "last charge still applies the complete fire response");
        lastCharge.setDead();
        clearAgents();

        EntityMaid nimble = direct(ModItems.NIMBLE_FABRIC);
        nimble.getBaubleInventory()
            .setInventorySlotContents(1, new ItemStack(ModItems.PROJECTILE_PROTECT_BAUBLE));
        nimble.attackEntityFrom(new DamageSource("smoke_projectile").setProjectile(), 4.0F);
        check(
            damage(nimble, 0) == 1 && damage(nimble, 1) == 0,
            "nimble fabric retains its earlier projectile interception");
        check(!this.trace.contains("hurt"), "nimble interception remains before native hurt processing");
        nimble.setDead();

        for (boolean fireFirst : new boolean[] { true, false }) {
            EntityMaid mixed = direct(fireFirst ? ModItems.FIRE_PROTECT_BAUBLE : ModItems.EXPLOSION_PROTECT_BAUBLE);
            mixed.getBaubleInventory()
                .setInventorySlotContents(
                    1,
                    new ItemStack(fireFirst ? ModItems.EXPLOSION_PROTECT_BAUBLE : ModItems.FIRE_PROTECT_BAUBLE));
            mixed.attackEntityFrom(
                new DamageSource("smoke_fire_explosion").setFireDamage()
                    .setExplosion(),
                4.0F);
            check(
                damage(mixed, 0) == 1 && damage(mixed, 1) == 0,
                "mixed damage categories consume the first matching slot instead of a fixed category priority");
            check(
                mixed.isPotionActive(Potion.fireResistance) == fireFirst,
                "mixed damage only applies the selected first protection response");
            mixed.setDead();
            clearAgents();
        }

        Item[] simpleItems = { ModItems.FALL_PROTECT_BAUBLE, ModItems.EXPLOSION_PROTECT_BAUBLE,
            ModItems.PROJECTILE_PROTECT_BAUBLE };
        DamageSource[] simpleSources = { DamageSource.fall, new DamageSource("smoke_explosion").setExplosion(),
            new DamageSource("smoke_projectile").setProjectile() };
        for (int i = 0; i < simpleItems.length; i++) {
            EntityMaid simple = direct(simpleItems[i]);
            simple.attackEntityFrom(simpleSources[i], 4.0F);
            check(
                simple.getHealth() == simple.getMaxHealth() && damage(simple, 0) == 1,
                "existing protection family still cancels accepted damage " + i);
            check(
                i == 1 ? this.particles.isEmpty() : this.particles.equals(Arrays.asList("cloud")),
                "accepted protection sends the expected entity status packet " + i);
            simple.setDead();
        }
        this.traceSubject = null;
        this.cancelStage = "";
    }

    private void beginNaturalResponses() {
        this.owner.setPosition(X + 10.5D, Y, Z + 4.5D);
        this.particles.clear();
        this.fire = maid(ModItems.FIRE_PROTECT_BAUBLE, X + 0.5D, Z + 0.5D);
        this.fireBauble = this.fire.getBaubleInventory()
            .getStackInSlot(0);
        this.fire.setFire(8);
        this.burningCow = new EntityCow(this.world);
        this.burningCow.tasks.taskEntries.clear();
        this.burningCow.setLocationAndAngles(X + 1.5D, Y, Z + 1.5D, 0.0F, 0.0F);
        this.burningCow.setFire(40);
        spawn(this.burningCow);
        this.world.setBlock(X + 2, Y, Z, Blocks.fire);

        for (int x = X + 9; x <= X + 11; x++) for (int z = Z - 1; z <= Z + 1; z++) {
            for (int y = Y; y <= Y + 2; y++) this.world.setBlock(x, y, z, Blocks.stone);
        }
        for (int y = Y; y <= Y + 2; y++) this.world.setBlock(X + 10, y, Z, Blocks.water);
        this.drown = maid(ModItems.DROWN_PROTECT_BAUBLE, X + 10.5D, Z + 0.5D);
        this.drownBauble = this.drown.getBaubleInventory()
            .getStackInSlot(0);
        this.drown.setAir(-19);

        this.magic = maid(ModItems.MAGIC_PROTECT_BAUBLE, X + 20.5D, Z + 0.5D);
        this.magicBauble = this.magic.getBaubleInventory()
            .getStackInSlot(0);
        this.magic.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 100));
        this.magic.addPotionEffect(new PotionEffect(Potion.poison.id, 200));
        this.magic.addPotionEffect(new PotionEffect(Potion.regeneration.id, 220));
        this.naturalStart = this.ticks;
    }

    private void observeNaturalResponses() {
        int elapsed = this.ticks - this.naturalStart;
        check(
            this.fire.ticksExisted == elapsed && this.drown.ticksExisted == elapsed
                && this.magic.ticksExisted == elapsed,
            "response probes receive real world ticks");
        if (elapsed == 1) {
            check(
                this.fireBauble.getItemDamage() == 1 && this.fire.isPotionActive(Potion.fireResistance),
                "natural burning grants one fire response");
            int duration = this.fire.getActivePotionEffect(Potion.fireResistance)
                .getDuration();
            check(duration >= 298 && duration <= 300, "natural fire response lasts the upstream 300 ticks");
            check(
                this.drownBauble.getItemDamage() == 1 && this.drown.getAir() >= 299,
                "natural drowning restores the native maximum air");
            check(
                this.magicBauble.getItemDamage() == 1 && this.magic.getActivePotionEffects()
                    .isEmpty(),
                "natural poison clears harmful and beneficial effects without iterator failure");
            check(
                this.particles.contains("bubble") && this.particles.contains("cloud"),
                "natural drowning and magic responses send their entity status codes");
            check(
                this.fire.getHealth() == 20.0F && this.drown.getHealth() == 20.0F && this.magic.getHealth() == 20.0F,
                "all three natural protection responses retain health");
        }
        if (elapsed == 7) {
            check(
                !this.fire.isBurning() && !this.burningCow.isBurning(),
                "spawned native extinguisher clears the maid and a nearby burning animal");
            check(this.world.getBlock(X + 2, Y, Z) == Blocks.air, "native extinguisher also removes nearby block fire");
            check(
                this.fireBauble.getItemDamage() == 1 && agentCount() == 1,
                "one response creates exactly one extinguisher");
            this.fire.attackEntityFrom(DamageSource.inFire, 4.0F);
            check(
                this.fireBauble.getItemDamage() == 1 && agentCount() == 1,
                "granted fire immunity prevents repeated durability consumption");
        }
        if (elapsed == 45) {
            check(
                this.drown.isInsideOfMaterial(net.minecraft.block.material.Material.water),
                "drowning probe remains submerged");
            check(
                this.drownBauble.getItemDamage() == 1 && this.drown.getAir() >= 250,
                "restored air prevents the old every-twenty-tick durability loss");
            check(
                this.magicBauble.getItemDamage() == 1 && this.magic.getActivePotionEffects()
                    .isEmpty(),
                "cleared poison does not repeatedly consume protection");
            this.drown.getBaubleInventory()
                .setInventorySlotContents(0, null);
            this.drown.setAir(-19);
        }
        if (elapsed == 46) {
            check(this.drown.getHealth() < 20.0F, "unprotected natural drowning still causes native damage");
            System.out.println(
                "MAID_PROTECTION_RESPONSE_PASS checks=" + this.checks
                    + " acceptedDamagePhase=true cancellations=true cooldown=true absorption=true slotOrder=true lastCharge=true nimble=true naturalFire=true extinguisherArea=true naturalAirRestore=true naturalMixedPotionClear=true");
            complete("PASS");
        }
        if (elapsed > 65) throw new AssertionError("protection response smoke timed out");
    }

    @SubscribeEvent
    public void attack(MaidAttackEvent event) {
        if (event.getMaid() == this.traceSubject) {
            this.trace.add("attack");
            if ("attack".equals(this.cancelStage)) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void forgeAttack(LivingAttackEvent event) {
        if (event.entityLiving == this.traceSubject) {
            this.trace.add("forge_attack");
            if ("forge_attack".equals(this.cancelStage)) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void hurt(MaidHurtEvent event) {
        if (event.getMaid() == this.traceSubject) {
            this.trace.add("hurt");
            if ("hurt".equals(this.cancelStage)) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void forgeHurt(LivingHurtEvent event) {
        if (event.entityLiving == this.traceSubject) {
            if ("hurt".equals(this.cancelStage)) {
                check(event.ammount == 0.0F && !event.isCanceled(), "child cancellation leaves zero outer damage");
            }
            this.trace.add("forge_hurt");
            if ("forge_hurt".equals(this.cancelStage)) event.setCanceled(true);
        }
    }

    @SubscribeEvent(receiveCanceled = true)
    public void observeHurt(LivingHurtEvent event) {
        if (event.entityLiving == this.traceSubject && "hurt".equals(this.cancelStage)
            && event.ammount == 0.0F
            && !event.isCanceled()) this.trace.add("receive_zero");
    }

    @SubscribeEvent
    public void damage(MaidDamageEvent event) {
        if (event.getMaid() == this.traceSubject) this.trace.add("damage");
    }

    private static int damage(EntityMaid maid, int slot) {
        return maid.getBaubleInventory()
            .getStackInSlot(slot)
            .getItemDamage();
    }

    private int agentCount() {
        int count = 0;
        for (Object object : this.world.loadedEntityList) {
            if (object instanceof EntityExtinguishingAgent && !((Entity) object).isDead) count++;
        }
        return count;
    }

    private void clearAgents() {
        for (Object object : this.world.loadedEntityList)
            if (object instanceof EntityExtinguishingAgent) ((Entity) object).setDead();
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
        clearAgents();
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write protection response smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
