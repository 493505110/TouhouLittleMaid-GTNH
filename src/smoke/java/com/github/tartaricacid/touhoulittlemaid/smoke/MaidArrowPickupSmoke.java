package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.sensor.MaidPickupEntitiesSensor;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.PickType;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBaubleHelper;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native arrow pickup and natural production bow AI, with pickup enabled throughout each shot. */
@Mod(
    modid = "tlm_arrow_pickup_smoke",
    name = "Maid arrow pickup regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidArrowPickupSmoke {

    private static final int X = 1056;
    private static final int Y = 100;
    private static final int Z = 1056;
    private static final int INITIAL_ARROWS = 8;

    private final List<Entity> created = new ArrayList<Entity>();
    private final List<EntityArrow> shots = new ArrayList<EntityArrow>();
    private WorldServer world;
    private EntityPlayerMP owner;
    private EntityMaid shooter;
    private EntitySkeleton victim;
    private ItemStack bow;
    private int ticks;
    private int checks;
    private int phase;
    private int trialStart;
    private int firstShotTick = -1;
    private int hitCount;
    private int shooterStartAge;
    private boolean infinite;
    private boolean done;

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
                if (this.world != null) loadChunks();
                return;
            }
            if (++this.ticks < 40) return;
            if (this.world == null) {
                prepare();
                verifyPickupEntries();
                beginNaturalShot(false);
                return;
            }
            observeNaturalShot();
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_ARROW_PICKUP_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void prepare() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.setWorldTime(18000L);
        this.world.difficultySetting = EnumDifficulty.NORMAL;
        loadChunks();
        for (int x = X - 8; x <= X + 20; x++) {
            for (int z = Z - 8; z <= Z + 12; z++) {
                this.world.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y <= Y + 4; y++) this.world.setBlockToAir(x, y, z);
            }
        }
        MinecraftServer server = MinecraftServer.getServer();
        this.owner = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "ArrowPickupOwner"),
            new ItemInWorldManager(this.world));
        this.owner.capabilities.disableDamage = true;
        this.owner.capabilities.isCreativeMode = true;
        this.owner.setPosition(X - 2.5D, Y, Z + 4.5D);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.owner.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        spawn(this.owner);
    }

    private void loadChunks() {
        for (int cx = (X - 48) >> 4; cx <= (X + 64) >> 4; cx++) {
            for (int cz = (Z - 48) >> 4; cz <= (Z + 48) >> 4; cz++) {
                this.world.theChunkProviderServer.loadChunk(cx, cz);
            }
        }
    }

    private EntityMaid maid(double z) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.func_152115_b(
            this.owner.getUniqueID()
                .toString());
        maid.setTamed(true);
        maid.setMaidBackpackId("small_backpack");
        maid.setPickupEnabled(true);
        maid.setPickupType(PickType.ALL);
        maid.setSchedule(MaidSchedule.ALL);
        maid.setLocationAndAngles(X + 0.5D, Y, z, -90.0F, 0.0F);
        maid.getRNG()
            .setSeed(0L);
        return spawn(maid);
    }

    private void verifyPickupEntries() {
        EntityMaid maid = maid(Z + 0.5D);
        maid.setNoAi(true);
        maid.getBaubleInventory()
            .setInventorySlotContents(0, new ItemStack(ModItems.ITEM_MAGNET_BAUBLE));
        EntityArrow flying = arrow(X + 4.0D, Z + 0.5D);
        flying.setThrowableHeading(1.0D, 0.0D, 0.0D, 1.6F, 0.0F);
        check(
            !embedded(flying) && flying.arrowShake == 0,
            "native flying arrow starts with zero shake and no embedding");
        check(!maid.canPickupArrow(flying), "flying arrow fails shared pickup eligibility");
        check(!maid.pickupArrow(flying) && !flying.isDead, "direct pickup preserves the flying arrow");
        check(!MaidPickupEntitiesSensor.canTarget(maid, flying), "pickup sensor ignores a flying arrow");
        maid.ticksExisted = 60;
        MaidBaubleHelper.tick(maid);
        check(!flying.isDead && arrowCount(maid) == 0, "magnet preserves flying arrows without adding ammunition");
        flying.setDead();

        EntityArrow direct = embeddedArrow();
        check(maid.canPickupArrow(direct), "settled native arrow is eligible for pickup");
        check(MaidPickupEntitiesSensor.canTarget(maid, direct), "pickup sensor accepts an embedded arrow");
        check(
            maid.pickupArrow(direct) && direct.isDead && arrowCount(maid) == 1,
            "direct embedded pickup transfers exactly one arrow");

        EntityArrow magnet = embeddedArrow();
        MaidBaubleHelper.tick(maid);
        check(magnet.isDead && arrowCount(maid) == 2, "magnet collects an embedded arrow through the shared entry");

        EntityArrow unavailable = embeddedArrow();
        unavailable.canBePickedUp = 0;
        check(
            !maid.canPickupArrow(unavailable) && !maid.pickupArrow(unavailable),
            "unavailable embedded arrow remains uncollectable");
        MaidBaubleHelper.tick(maid);
        check(!unavailable.isDead && arrowCount(maid) == 2, "magnet preserves an unavailable embedded arrow");
        unavailable.setDead();
        maid.setDead();
        this.world.setBlockToAir(X + 5, Y + 1, Z);
    }

    private EntityArrow arrow(double x, double z) {
        EntityArrow arrow = new EntityArrow(this.world);
        arrow.shootingEntity = this.owner;
        arrow.canBePickedUp = 1;
        arrow.setPosition(x, Y + 1.0D, z);
        return spawn(arrow);
    }

    private EntityArrow embeddedArrow() {
        this.world.setBlock(X + 5, Y + 1, Z, Blocks.stone);
        EntityArrow arrow = arrow(X + 4.0D, Z + 0.5D);
        arrow.setThrowableHeading(1.0D, 0.0D, 0.0D, 2.0F, 0.0F);
        arrow.onUpdate();
        check(embedded(arrow) && arrow.arrowShake > 0, "native wall collision embeds the test arrow");
        for (int i = 0; i < 8; i++) arrow.onUpdate();
        check(
            embedded(arrow) && arrow.arrowShake == 0 && !arrow.isDead,
            "native shake countdown finishes with arrow still embedded");
        return arrow;
    }

    private static boolean embedded(EntityArrow arrow) {
        NBTTagCompound data = new NBTTagCompound();
        arrow.writeToNBT(data);
        return data.getByte("inGround") == 1;
    }

    private void beginNaturalShot(boolean infinity) {
        this.infinite = infinity;
        this.trialStart = this.ticks;
        this.firstShotTick = -1;
        this.hitCount = 0;
        this.shots.clear();
        this.shooter = maid(Z + 5.5D);
        this.shooterStartAge = this.shooter.ticksExisted;
        this.bow = new ItemStack(Items.bow);
        if (infinity) this.bow.addEnchantment(Enchantment.infinity, 1);
        this.shooter.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, this.bow);
        this.shooter.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Items.arrow, INITIAL_ARROWS));
        check(this.shooter.setTask("touhou_little_maid:ranged_attack"), "select production ranged attack task");
        this.victim = new EntitySkeleton(this.world);
        this.victim.tasks.taskEntries.clear();
        this.victim.targetTasks.taskEntries.clear();
        this.victim.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(100.0D);
        this.victim.setHealth(100.0F);
        this.victim.setLocationAndAngles(X + 8.5D, Y, Z + 5.5D, 90.0F, 0.0F);
        spawn(this.victim);
        check(this.shooter.canAttackTarget(this.victim), "production attack selection accepts the native skeleton");
        check(
            this.shooter.isPickupEnabled() && arrowCount(this.shooter) == INITIAL_ARROWS,
            "natural bow trial begins with pickup enabled and eight arrows");
        this.phase++;
    }

    @SubscribeEvent
    public void spawned(EntityJoinWorldEvent event) {
        if (event.entity instanceof EntityArrow && this.shooter != null) {
            EntityArrow arrow = (EntityArrow) event.entity;
            if (arrow.shootingEntity == this.shooter) this.shots.add(arrow);
        }
    }

    @SubscribeEvent
    public void hurt(LivingHurtEvent event) {
        if (event.entityLiving == this.victim && event.source.getSourceOfDamage() instanceof EntityArrow
            && event.source.getEntity() == this.shooter) {
            this.hitCount++;
        }
    }

    private void observeNaturalShot() {
        int elapsed = this.ticks - this.trialStart;
        check(
            this.shooter.ticksExisted == this.shooterStartAge + elapsed,
            "production shooter receives natural world ticks");
        if (!this.shots.isEmpty() && this.firstShotTick < 0) {
            this.firstShotTick = this.ticks;
            check(this.shots.size() == 1, "one natural charged shot is emitted");
            EntityArrow arrow = this.shots.get(0);
            check(
                !arrow.isDead && !embedded(arrow),
                "fresh natural projectile survives the shooter's same-tick pickup scan");
            check(
                arrow.canBePickedUp == (this.infinite ? 0 : 1),
                "natural projectile retains its normal or infinity pickup permission");
            check(!this.shooter.canPickupArrow(arrow), "natural flying arrow cannot be picked up");
            check(this.bow.getItemDamage() == 1, "natural first shot consumes one bow durability");
            check(
                arrowCount(this.shooter) == INITIAL_ARROWS - (this.infinite ? 0 : 1),
                "natural first shot consumes only the appropriate ammunition");
        }
        if (this.hitCount > 0) {
            check(this.victim.getHealth() < 100.0F, "naturally fired arrow causes actual native target damage");
            check(this.hitCount == 1 && this.shots.size() == 1, "first natural projectile hits before another shot");
            check(this.bow.getItemDamage() == 1, "successful arrow hit retains exactly one bow durability charge");
            check(
                arrowCount(this.shooter) == INITIAL_ARROWS - (this.infinite ? 0 : 1),
                "successful hit preserves normal or infinity ammunition accounting");
            System.out.println(
                "MAID_ARROW_PICKUP_NATURAL_PASS infinity=" + this.infinite
                    + " elapsed="
                    + elapsed
                    + " health="
                    + this.victim.getHealth());
            this.shooter.setDead();
            this.victim.setDead();
            for (EntityArrow arrow : this.shots) arrow.setDead();
            if (this.phase == 1) {
                beginNaturalShot(true);
            } else {
                System.out.println(
                    "MAID_ARROW_PICKUP_PASS checks=" + this.checks
                        + " flyingRejected=true embeddedCollected=true sensor=true magnet=true normalNaturalHit=true infinityNaturalHit=true");
                complete("PASS");
            }
        }
        if (elapsed > 180) throw new AssertionError(
            "natural bow trial timed out; infinity=" + this.infinite
                + " shots="
                + this.shots.size()
                + " target="
                + this.shooter.getAttackTarget());
    }

    private static int arrowCount(EntityMaid maid) {
        int count = 0;
        for (int slot = MaidInventory.OFF_HAND; slot < maid.getAvailableBackpackIndex(); slot++) {
            if (slot > MaidInventory.OFF_HAND && slot < MaidInventory.EQUIPMENT_SLOTS) continue;
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == Items.arrow) count += stack.stackSize;
        }
        return count;
    }

    private <T extends Entity> T spawn(T entity) {
        check(
            this.world.spawnEntityInWorld(entity),
            "spawn native fixture " + entity.getClass()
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
            throw new IllegalStateException("write arrow pickup smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
