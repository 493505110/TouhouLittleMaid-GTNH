package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.ObfuscationReflectionHelper;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native target selectors, projectile production and natural-world fairy combat regression. */
@Mod(
    modid = "tlm_fairy_combat_smoke",
    name = "Fairy combat regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class FairyCombatSmoke {

    private WorldServer world;
    private EntityPlayerMP player;
    private EntityFairy natural;
    private EntityIronGolem golem;
    private EntityPig naturalVictim;
    private Set<String> originalTargets;
    private final List<Entity> created = new ArrayList<Entity>();
    private int ticks;
    private int naturalStart;
    private int naturalAge;
    private int checks;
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
                verifySelectors();
                verifyCombat();
                GeneralConfig.fairyAttackTargets = this.originalTargets;
                this.golem = golem(43.5D);
                this.natural = fairy(true);
                this.naturalAge = this.natural.ticksExisted;
                this.naturalStart = this.ticks;
                return;
            }
            int elapsed = this.ticks - this.naturalStart;
            check(this.natural.ticksExisted == this.naturalAge + elapsed, "natural fairy receives every world tick");
            if (elapsed == 6) {
                check(this.natural.getAttackTarget() == this.golem, "natural world selects the native iron golem");
                this.player.capabilities.disableDamage = false;
                this.player.capabilities.isCreativeMode = false;
                this.player.setPosition(45.5D, 80.0D, 40.5D);
            } else if (elapsed == 12) {
                check(this.natural.getAttackTarget() == this.player, "higher-priority player interrupts golem target");
                this.player.capabilities.disableDamage = true;
                this.player.capabilities.isCreativeMode = true;
            } else if (elapsed == 18) {
                check(this.natural.getAttackTarget() == this.golem, "creative player releases target to native golem");
                this.natural.setDead();
                this.golem.setDead();
                this.natural = fairy(true);
                this.natural.targetTasks.taskEntries.clear();
                this.naturalVictim = pig(43.5D);
                this.natural.setAttackTarget(this.naturalVictim);
                this.naturalAge = this.natural.ticksExisted - elapsed;
            } else if (elapsed > 18 && elapsed <= 39) {
                int charged = elapsed - 18;
                if (charged <= 20)
                    check(shots(this.natural).isEmpty(), "natural charge has no premature projectile at " + charged);
                if (charged == 21) {
                    check(shots(this.natural).size() == 1, "natural world emits first projectile on charged tick 21");
                    this.natural.setDead();
                    this.naturalVictim.setDead();
                    this.natural = fairy(true);
                    this.natural.targetTasks.taskEntries.clear();
                    this.naturalVictim = pig(50.5D);
                    this.natural.setAttackTarget(this.naturalVictim);
                    this.naturalAge = this.natural.ticksExisted - elapsed;
                    this.player.setPosition(34.5D, 80.0D, 40.5D);
                    check(
                        this.natural.getDistanceSqToEntity(this.naturalVictim) == 100.0D,
                        "natural steering probe begins ten blocks from the target");
                }
            } else if (elapsed > 39) {
                if (!shots(this.natural).isEmpty()) {
                    check(
                        this.natural.getDistanceSqToEntity(this.naturalVictim) < 36.0D,
                        "production steering enters the new six-block charge range and actually fires");
                    System.out.println(
                        "FAIRY_COMBAT_PASS checks=" + this.checks
                            + " defaultGolem=true configurableRegistryTargets=true playerPriority=true range=6 charge=21"
                            + " closeOcclusion=true projectileParameters=true naturalApproach=true naturalWorldTicks="
                            + elapsed);
                    complete("PASS");
                }
            }
            if (elapsed > 160) throw new AssertionError("fairy combat timed out");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("FAIRY_COMBAT_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void prepare() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.originalTargets = GeneralConfig.fairyAttackTargets;
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.difficultySetting = EnumDifficulty.NORMAL;
        loadChunks();
        for (int x = 32; x < 72; x++) for (int z = 32; z < 49; z++) this.world.setBlock(x, 79, z, Blocks.stone);
        MinecraftServer server = MinecraftServer.getServer();
        this.player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "FairyCombatViewer"),
            new ItemInWorldManager(this.world));
        this.player.capabilities.disableDamage = true;
        this.player.capabilities.isCreativeMode = true;
        this.player.setPosition(34.5D, 80.0D, 40.5D);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        this.player.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(this.world.spawnEntityInWorld(this.player), "spawn a real MP player to activate the world");
    }

    private void loadChunks() {
        for (int x = -1; x <= 7; x++) for (int z = -1; z <= 5; z++) this.world.theChunkProviderServer.loadChunk(x, z);
    }

    private void verifySelectors() {
        check(this.originalTargets.contains("VillagerGolem"), "default target list includes the 1.7.10 iron golem ID");
        check(this.originalTargets.size() == 7, "default list retains all six optional upstream entity IDs");
        EntityIronGolem candidate = golem(43.5D);
        EntityPig ignored = pig(42.5D);
        check("VillagerGolem".equals(EntityList.getEntityString(candidate)), "native registry ID is VillagerGolem");
        EntityFairy fairy = fairy(false);
        check(
            findPriority(fairy, 1) && findPriority(fairy, 3),
            "production selector retains player priority 1 and tag priority 3");
        for (int i = 0; i < 6; i++) fairy.targetTasks.onUpdateTasks();
        check(
            fairy.getAttackTarget() == candidate,
            "actual selector chooses default golem instead of nearer unlisted pig");
        GeneralConfig.fairyAttackTargets = new HashSet<String>();
        fairy = fairy(false);
        for (int i = 0; i < 6; i++) fairy.targetTasks.onUpdateTasks();
        check(fairy.getAttackTarget() == null, "empty configured target list disables non-player targeting");
        GeneralConfig.fairyAttackTargets = new HashSet<String>(Arrays.asList(" piG ", "missing:optional_entity"));
        fairy = fairy(false);
        for (int i = 0; i < 6; i++) fairy.targetTasks.onUpdateTasks();
        check(
            fairy.getAttackTarget() == ignored,
            "configured native IDs use the existing whitespace/case normalization");
        check(!GeneralConfig.isFairyAttackTarget(candidate), "replacement list removes the default golem");
        GeneralConfig.fairyAttackTargets = this.originalTargets;
        this.world.setBlock(42, 80, 40, Blocks.stone);
        this.world.setBlock(42, 81, 40, Blocks.stone);
        fairy = fairy(false);
        for (int i = 0; i < 6; i++) fairy.targetTasks.onUpdateTasks();
        check(fairy.getAttackTarget() == null, "new targets require native line of sight");
        this.world.setBlockToAir(42, 80, 40);
        this.world.setBlockToAir(42, 81, 40);
        candidate.setPosition(74.5D, 80.0D, 74.5D);
        fairy = fairy(false);
        for (int i = 0; i < 6; i++) fairy.targetTasks.onUpdateTasks();
        check(
            fairy.getAttackTarget() == null,
            "target inside the search box but outside follow-range sphere is rejected");
        candidate.setDead();
        ignored.setDead();
    }

    private boolean findPriority(EntityFairy fairy, int priority) {
        for (Object value : fairy.targetTasks.taskEntries) {
            EntityAITasks.EntityAITaskEntry entry = (EntityAITasks.EntityAITaskEntry) value;
            if (entry.priority == priority) return true;
        }
        return false;
    }

    private void verifyCombat() {
        double[] distances = { 3.0D, 5.999D, 6.0D, 8.0D };
        for (double distance : distances) {
            EntityFairy shooter = fairy(false);
            shooter.targetTasks.taskEntries.clear();
            EntityPig victim = pig(40.5D + distance);
            shooter.setAttackTarget(victim);
            for (int i = 1; i <= 20; i++) {
                combatTick(shooter, victim, distance);
                check(
                    shots(shooter).isEmpty(),
                    "no bullet before charge threshold: distance=" + distance + " tick=" + i);
            }
            combatTick(shooter, victim, distance);
            List<EntityDanmaku> bullets = shots(shooter);
            check(bullets.size() == (distance < 6.0D ? 1 : 0), "strict six-block charge boundary: " + distance);
            if (!bullets.isEmpty()) {
                EntityDanmaku bullet = bullets.get(0);
                NBTTagCompound tag = new NBTTagCompound();
                bullet.writeEntityToNBT(tag);
                float factor = 1.0F - (float) distance / 6.0F;
                check(
                    Math.abs(tag.getFloat("DanmakuDamage") - (1.5F + factor)) < 0.0001F,
                    "production projectile damage uses six-block distance factor");
                double speed = Math.sqrt(
                    bullet.motionX * bullet.motionX + bullet.motionY * bullet.motionY
                        + bullet.motionZ * bullet.motionZ);
                check(
                    Math.abs(speed - 0.2F * (1.0F + factor)) < 0.01D,
                    "production projectile speed uses six-block distance factor");
                for (int i = 0; i < 20; i++) combatTick(shooter, victim, distance);
                check(shots(shooter).size() == 1, "second volley does not arrive before another 21 charge ticks");
                combatTick(shooter, victim, distance);
                check(shots(shooter).size() == 2, "second volley arrives after another 21 charge ticks");
            }
            for (EntityDanmaku bullet : shots(shooter)) bullet.setDead();
            shooter.setDead();
            victim.setDead();
        }
        EntityFairy shooter = fairy(false);
        shooter.targetTasks.taskEntries.clear();
        EntityPig victim = pig(43.5D);
        shooter.setAttackTarget(victim);
        for (int i = 0; i < 15; i++) combatTick(shooter, victim, 3.0D);
        combatTick(shooter, victim, 6.0D);
        for (int i = 0; i < 20; i++) combatTick(shooter, victim, 3.0D);
        check(shots(shooter).isEmpty(), "leaving charge range resets accumulated attack ticks");
        combatTick(shooter, victim, 3.0D);
        check(shots(shooter).size() == 1, "re-entering range requires a fresh full charge");
        for (EntityDanmaku bullet : shots(shooter)) bullet.setDead();
        shooter.setDead();
        victim.setDead();
        shooter = fairy(false);
        shooter.targetTasks.taskEntries.clear();
        victim = pig(43.5D);
        shooter.setAttackTarget(victim);
        this.world.setBlock(42, 80, 40, Blocks.stone);
        this.world.setBlock(42, 81, 40, Blocks.stone);
        check(!shooter.canEntityBeSeen(victim), "close-range occlusion fixture has an actual blocking wall");
        for (int i = 0; i < 21; i++) combatTick(shooter, victim, 3.0D);
        check(shots(shooter).size() == 1, "upstream close-range branch continues charging behind an obstruction");
        this.world.setBlockToAir(42, 80, 40);
        this.world.setBlockToAir(42, 81, 40);
        for (EntityDanmaku bullet : shots(shooter)) bullet.setDead();
        shooter.setDead();
        victim.setDead();
    }

    private void combatTick(EntityFairy fairy, EntityPig victim, double distance) {
        fairy.setPosition(40.5D, 80.0D, 40.5D);
        victim.setPosition(40.5D + distance, 80.0D, 40.5D);
        fairy.motionX = fairy.motionY = fairy.motionZ = 0;
        fairy.onLivingUpdate();
    }

    private EntityFairy fairy(boolean spawn) {
        // Exact range probes freeze only physical motion; natural-world probes use the unmodified entity class.
        EntityFairy fairy = spawn ? new EntityFairy(this.world) : new StationaryFairy(this.world);
        fairy.setPosition(40.5D, 80.0D, 40.5D);
        fairy.tasks.taskEntries.clear();
        ObfuscationReflectionHelper.setPrivateValue(Entity.class, fairy, new FixedRandom(), "rand", "field_70146_Z");
        this.created.add(fairy);
        if (spawn) check(this.world.spawnEntityInWorld(fairy), "spawn production fairy for natural world ticking");
        return fairy;
    }

    private EntityIronGolem golem(double x) {
        EntityIronGolem golem = new EntityIronGolem(this.world);
        freeze(golem, x);
        return golem;
    }

    private EntityPig pig(double x) {
        EntityPig pig = new EntityPig(this.world);
        freeze(pig, x);
        return pig;
    }

    private void freeze(EntityLiving target, double x) {
        target.setPosition(x, 80.0D, 40.5D);
        target.tasks.taskEntries.clear();
        target.targetTasks.taskEntries.clear();
        this.created.add(target);
        check(
            this.world.spawnEntityInWorld(target),
            "spawn actual native target " + EntityList.getEntityString(target));
    }

    private List<EntityDanmaku> shots(EntityFairy shooter) {
        List<EntityDanmaku> shots = new ArrayList<EntityDanmaku>();
        for (Object value : this.world.loadedEntityList) {
            if (value instanceof EntityDanmaku) {
                EntityDanmaku bullet = (EntityDanmaku) value;
                if (!bullet.isDead && bullet.getThrower() == shooter) shots.add(bullet);
            }
        }
        return shots;
    }

    private void check(boolean value, String message) {
        ++this.checks;
        if (!value) throw new AssertionError(message);
    }

    private void complete(String result) {
        this.done = true;
        if (this.originalTargets != null) GeneralConfig.fairyAttackTargets = this.originalTargets;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write fairy combat result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class FixedRandom extends Random {

        private static final long serialVersionUID = 1L;

        @Override
        public int nextInt(int bound) {
            return 0;
        }

        @Override
        public float nextFloat() {
            return 0.0F;
        }
    }

    private static final class StationaryFairy extends EntityFairy {

        private StationaryFairy(WorldServer world) {
            super(world);
        }

        @Override
        public void moveEntityWithHeading(float strafe, float forward) {}
    }
}
