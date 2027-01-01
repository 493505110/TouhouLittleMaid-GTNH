package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real MP player entity interaction verifies fairy offspring and both Forge cancellation layers. */
@Mod(
    modid = "tlm_fairy_spawn_egg_smoke",
    name = "Fairy spawn egg smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class FairySpawnEggSmoke {

    private final List<EntityLivingBase> created = new ArrayList<EntityLivingBase>();
    private WorldServer world;
    private EntityPlayerMP player;
    private EntityLivingBase currentTarget;
    private EntityFairy joinedCandidate;
    private String joinedName;
    private final List<String> observedJoinNames = new ArrayList<String>();
    private ItemStack source;
    private int ticks, checks, scenarios, interactEvents, joinEvents;
    private boolean cancelInteraction, cancelJoin, interacting, done;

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
            prepare();
            offspring(false, false, 3, "Adult parent egg");
            offspring(true, false, 1, "Baby parent last egg");
            offspring(false, true, 3, "Creative adult egg");
            offspring(true, true, 1, "Creative baby egg");
            offspring(false, false, 1, null);
            offspring(false, true, 1, null);
            invalidTarget(false);
            invalidTarget(true);
            for (boolean atJoin : new boolean[] { false, true }) {
                for (boolean creative : new boolean[] { false, true }) {
                    for (int count : new int[] { 2, 1 }) canceled(atJoin, creative, count);
                }
            }
            for (String name : this.observedJoinNames) {
                require(!name.endsWith(" egg"), "native join precedes application of explicit egg names");
            }
            require(this.scenarios == 16, "complete sixteen native player scenarios");
            System.out.println(
                "FAIRY_SPAWN_EGG_PASS scenarios=" + this.scenarios
                    + " checks="
                    + this.checks
                    + " entry=EntityPlayerMP.interactWith parents=adult/baby modes=survival/creative forge=interact/join last=true joinBeforeName=true clientPrediction=not-run");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("FAIRY_SPAWN_EGG_FAIL " + failure);
            complete("FAIL");
        }
    }

    @SubscribeEvent
    public void onInteract(EntityInteractEvent event) {
        if (event.entityPlayer != this.player || event.target != this.currentTarget) return;
        ++this.interactEvents;
        if (this.cancelInteraction) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        if (!this.interacting || event.world != this.world || !(event.entity instanceof EntityFairy)) return;
        ++this.joinEvents;
        this.joinedCandidate = (EntityFairy) event.entity;
        this.joinedName = this.joinedCandidate.getCustomNameTag();
        this.observedJoinNames.add(this.joinedName);
        System.out.println("FAIRY_OFFSPRING_JOIN_NAME name=" + this.joinedName + " canceled=" + this.cancelJoin);
        this.created.add(this.joinedCandidate);
        if (this.cancelJoin) event.setCanceled(true);
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        this.world = server.worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.theChunkProviderServer.loadChunk(2, 2);
        this.player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "FairyEggPlayer"),
            new ItemInWorldManager(this.world));
        this.player.setPosition(38.5, 80, 40.5);
        this.player.inventory.currentItem = 0;
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
    }

    private void offspring(boolean babyParent, boolean creative, int count, String name) {
        reset(creative, count, name);
        EntityFairy parent = parent(babyParent);
        int before = liveFairies().size();
        ItemStack original = this.source.copy();
        require(interact(), "native player interaction creates offspring");
        require(this.interactEvents == 1 && this.joinEvents == 1, "one interaction event and one child join event");
        List<EntityFairy> after = liveFairies();
        require(after.size() == before + 1, "exactly one live fairy was added");
        EntityFairy child = this.joinedCandidate;
        require(child != null && child != parent && after.contains(child), "event candidate is the actual new child");
        require(
            child.getClass() == EntityFairy.class && !child.getUniqueID()
                .equals(parent.getUniqueID()),
            "offspring uses the registered production class and a fresh UUID");
        require(child.isBabyFairy(), "adult and baby parents both produce a baby");
        require(
            close(child.width, 0.45) && close(child.height, 1.125) && close(child.getEyeHeight(), 0.85625),
            "baby dimensions and eye height are initialized before joining");
        require(
            close(child.posX, parent.posX) && close(child.posY, parent.posY) && close(child.posZ, parent.posZ),
            "offspring appears at the parent's exact fractional position");
        require(
            child.boundingBox.intersectsWith(parent.boundingBox),
            "same-position offspring intentionally overlaps the parent");
        require(
            close(child.rotationYaw, 0) && close(child.rotationPitch, 0),
            "offspring starts with upstream zero rotation");
        require(
            name == null ? !child.getCustomNameTag()
                .endsWith(" egg") : name.equals(child.getCustomNameTag()),
            "explicit egg name overrides initialization only after native join");
        require(child.getFairyType() >= 0 && child.getFairyType() < 18, "normal fairy type initialization is retained");
        int spawnBonuses = 0;
        for (AttributeModifier modifier : child.getEntityAttribute(SharedMonsterAttributes.followRange)
            .func_111122_c()) {
            if ("Random spawn bonus".equals(modifier.getName())) ++spawnBonuses;
        }
        require(spawnBonuses == 1, "native spawn initialization executes once");
        require(
            parent.isBabyFairy() == babyParent && "Parent fairy".equals(parent.getCustomNameTag())
                && close(parent.getHealth(), 20),
            "offspring creation preserves the parent");
        int expectedCount = creative ? count : count - 1;
        require(this.source.stackSize == expectedCount, "only successful survival interaction consumes one egg");
        require(
            expectedCount == 0 ? this.player.getHeldItem() == null : this.player.getHeldItem() == this.source,
            "native player code clears the last egg and retains the other source stacks");
        require(ItemStack.areItemStackTagsEqual(original, this.source), "source egg name and NBT are preserved");
        scenario("offspring parentBaby=" + babyParent + " creative=" + creative + " count=" + count);
    }

    private void invalidTarget(boolean deadFairy) {
        reset(false, 2, "Invalid target egg");
        if (deadFairy) {
            EntityFairy parent = parent(false);
            parent.setHealth(0);
        } else {
            EntityPig pig = new EntityPig(this.world);
            pig.setPosition(40.375, 80.125, 40.625);
            this.created.add(pig);
            require(this.world.spawnEntityInWorld(pig), "spawn actual non-fairy interaction target");
            this.currentTarget = pig;
        }
        int before = liveFairies().size();
        ItemStack original = this.source.copy();
        require(!interact(), "wrong or dead target rejects native interaction");
        require(
            this.interactEvents == 1 && this.joinEvents == 0,
            "invalid target reaches interaction without child joining");
        require(liveFairies().size() == before, "invalid target creates no live fairy");
        require(
            this.player.getHeldItem() == this.source && ItemStack.areItemStacksEqual(original, this.source),
            "invalid target preserves the actual source stack and NBT");
        scenario("invalid deadFairy=" + deadFairy);
    }

    private void canceled(boolean atJoin, boolean creative, int count) {
        reset(creative, count, "Canceled egg");
        parent(false);
        this.cancelInteraction = !atJoin;
        this.cancelJoin = atJoin;
        int before = liveFairies().size();
        ItemStack original = this.source.copy();
        require(interact() == atJoin, "only outer interaction cancellation rejects the native player action");
        require(
            this.interactEvents == 1 && this.joinEvents == (atJoin ? 1 : 0),
            "cancellation reaches only the expected hooks");
        require(liveFairies().size() == before, "Forge cancellation leaves no new live entity");
        int expectedCount = creative || !atJoin ? count : count - 1;
        require(
            this.source.stackSize == expectedCount,
            "join cancellation consumes survival egg while outer cancellation preserves it");
        require(
            this.player.getHeldItem() == (expectedCount == 0 ? null : this.source),
            "native player clears only the spent final survival egg");
        require(ItemStack.areItemStackTagsEqual(original, this.source), "canceled action preserves source egg NBT");
        if (atJoin) {
            require(
                this.joinedCandidate != null && !this.world.loadedEntityList.contains(this.joinedCandidate)
                    && this.world.getEntityByID(this.joinedCandidate.getEntityId()) == null,
                "canceled join candidate is absent from both native world indexes");
            require(
                !"Canceled egg".equals(this.joinedName),
                "join listener sees initialized name before explicit egg name");
            require(
                "Canceled egg".equals(this.joinedCandidate.getCustomNameTag()),
                "even canceled candidate receives explicit egg name after joining");
            require(this.joinedCandidate.isBabyFairy(), "canceled candidate is initialized as a baby");
            NBTTagCompound saved = new NBTTagCompound();
            this.joinedCandidate.writeToNBT(saved);
            EntityFairy loaded = new EntityFairy(this.world);
            loaded.readFromNBT(saved);
            require(
                loaded.isBabyFairy() && "Canceled egg".equals(loaded.getCustomNameTag()),
                "canceled candidate name and baby state survive entity NBT");
        }
        scenario(
            "canceled layer=" + (atJoin ? "EntityJoinWorldEvent" : "EntityInteractEvent")
                + " creative="
                + creative
                + " count="
                + count);
    }

    private EntityFairy parent(boolean baby) {
        EntityFairy parent = new EntityFairy(this.world);
        parent.setBabyFairy(baby);
        parent.setLocationAndAngles(40.375, 80.125, 40.625, 71, 19);
        parent.setCustomNameTag("Parent fairy");
        this.created.add(parent);
        require(this.world.spawnEntityInWorld(parent), "spawn actual production parent fairy");
        this.currentTarget = parent;
        return parent;
    }

    private boolean interact() {
        this.interacting = true;
        try {
            return this.player.interactWith(this.currentTarget);
        } finally {
            this.interacting = false;
        }
    }

    private void reset(boolean creative, int count, String name) {
        for (EntityLivingBase entity : this.created) entity.setDead();
        this.created.clear();
        this.currentTarget = null;
        this.joinedCandidate = null;
        this.joinedName = null;
        this.cancelInteraction = this.cancelJoin = this.interacting = false;
        this.interactEvents = this.joinEvents = 0;
        this.player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        this.source = new ItemStack(ModItems.FAIRY_SPAWN_EGG, count);
        this.source.setTagCompound(new NBTTagCompound());
        this.source.getTagCompound()
            .setString("Unrelated", "fairy-offspring-75");
        if (name != null) this.source.setStackDisplayName(name);
        this.player.inventory.setInventorySlotContents(0, this.source);
    }

    private List<EntityFairy> liveFairies() {
        List<EntityFairy> result = new ArrayList<EntityFairy>();
        for (Object value : this.world.loadedEntityList) {
            if (value instanceof EntityFairy && ((EntityFairy) value).isEntityAlive()) result.add((EntityFairy) value);
        }
        return result;
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < 0.000001;
    }

    private void require(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void scenario(String message) {
        ++this.scenarios;
        System.out.println("FAIRY_SPAWN_EGG_CASE " + message + " PASS");
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write fairy spawn egg smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
