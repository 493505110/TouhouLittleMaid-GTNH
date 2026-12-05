package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidArrow;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

/** MIT. Real Forge server regression for arrow collision, including fire and rejected-hit side effects. */
public final class MaidArrowProtectionChecks {

    // Keep this lane separate from the dedicated addon/backup fixtures around (32,80,32).
    private static final int X = 736;
    private static final int Y = 120;
    private static final int Z = 736;
    private final List<Entity> entities = new ArrayList<>();
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private final ImpactTrace impactTrace = new ImpactTrace();
    private WorldServer world;
    private int cases;

    /** Reusable real-runtime entry point; does not write results or stop the server. */
    public static int run(WorldServer world) {
        MaidArrowProtectionChecks smoke = new MaidArrowProtectionChecks();
        smoke.world = world;
        smoke.verifyArrows();
        System.out.println(
            "MAID_ARROW_PROTECTION_PASS owner=true sameOwnerPets=true team=true ignoreList=true"
                + " strangerDamage=true nativePlayerArrow=true skeletonArrow=true unownedPets=true"
                + " noFire=true noBounce=true behindAlly=true blockCollision=true cases="
                + smoke.cases);
        return smoke.cases;
    }

    private void verifyArrows() {
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        // World.updateEntityWithOptionalForce requires a loaded 32-block halo before it ticks an arrow.
        for (int cx = (X - 40) >> 4; cx <= (X + 40) >> 4; cx++)
            for (int cz = (Z - 40) >> 4; cz <= (Z + 40) >> 4; cz++) {
                this.world.theChunkProviderServer.loadChunk(cx, cz);
            }
        require(
            this.world
                .getEntitiesWithinAABB(
                    Entity.class,
                    AxisAlignedBB.getBoundingBox(X - 9, Y - 1, Z - 5, X + 11, Y + 5, Z + 7))
                .isEmpty(),
            "isolated arrow arena has no unrelated entities before creating fixtures");
        for (int x = X - 9; x <= X + 10; x++) for (int z = Z - 5; z <= Z + 6; z++) {
            this.world.setBlock(x, Y - 1, z, Blocks.stone);
            for (int y = Y; y <= Y + 4; y++) this.world.setBlockToAir(x, y, z);
        }
        Set<String> originalIgnore = GeneralConfig.maidRangedAttackIgnore;
        ScorePlayerTeam team = null;
        MinecraftForge.EVENT_BUS.register(this.impactTrace);
        try {
            GeneralConfig.maidRangedAttackIgnore = Collections.emptySet();
            EntityPlayerMP owner = player("ArrowOwner");
            EntityPlayerMP stranger = player("ArrowStranger");
            EntityPlayerMP teammate = player("ArrowTeammate");
            EntityMaid shooter = maid(owner);

            check(shooter, owner, true, true, "maid arrow protects owner");
            EntityWolf pet = wolf(owner);
            check(shooter, pet, true, false, "native arrow protects same-owner wolf");
            EntityMaid otherMaid = maid(owner);
            check(shooter, otherMaid, true, true, "maid arrow protects same-owner maid");

            team = this.world.getScoreboard()
                .createTeam("arrow_smoke");
            require(
                this.world.getScoreboard()
                    .func_151392_a(owner.getCommandSenderName(), team.getRegisteredName()),
                "owner joins native scoreboard team");
            require(
                this.world.getScoreboard()
                    .func_151392_a(teammate.getCommandSenderName(), team.getRegisteredName()),
                "teammate joins native scoreboard team");
            require(shooter.isOnSameTeam(teammate), "native tameable alliance follows owner's team");
            check(shooter, teammate, true, true, "maid arrow protects owner's teammate");
            this.world.getScoreboard()
                .removeTeam(team);
            team = null;

            EntityCow cow = spawn(new EntityCow(this.world));
            GeneralConfig.maidRangedAttackIgnore = Collections.singleton("Cow");
            require(GeneralConfig.ignoresMaidRangedHit(cow), "native Cow ID matches configured impact ignore entry");
            check(shooter, cow, true, true, "maid arrow protects global impact ignore entry");
            check(
                owner,
                spawn(new EntityCow(this.world)),
                false,
                false,
                "ordinary player's arrow retains native damage despite ignore entry");
            EntitySkeleton skeleton = spawn(new EntitySkeleton(this.world));
            check(
                skeleton,
                spawn(new EntityCow(this.world)),
                false,
                false,
                "ordinary skeleton arrow retains native damage despite ignore entry");
            check(
                null,
                spawn(new EntityCow(this.world)),
                false,
                false,
                "ownerless arrow retains native damage despite ignore entry");
            GeneralConfig.maidRangedAttackIgnore = Collections.emptySet();

            check(shooter, stranger, false, true, "maid arrow does not protect unrelated survival player");
            EntityWolf foreignPet = wolf(stranger);
            check(shooter, foreignPet, false, true, "maid arrow does not protect another owner's pet");
            EntityWolf unownedShooter = spawn(new EntityWolf(this.world));
            EntityWolf unownedPet = spawn(new EntityWolf(this.world));
            check(unownedShooter, unownedPet, false, false, "empty owner IDs do not ally two untamed wolves");
            EntityWolf petShooter = wolf(owner);
            check(petShooter, pet, true, false, "upstream protection also applies to other tameable shooters");
            checkBehindAlly(shooter, pet);
            checkBlock(shooter);
            checkFlight(shooter);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(this.impactTrace);
            GeneralConfig.maidRangedAttackIgnore = originalIgnore;
            if (team != null) this.world.getScoreboard()
                .removeTeam(team);
            for (Entity entity : this.entities) this.world.removePlayerEntityDangerously(entity);
            for (EmbeddedChannel channel : this.channels) {
                channel.finish();
                Object packet;
                while ((packet = channel.readOutbound()) != null) ReferenceCountUtil.release(packet);
                while ((packet = channel.readInbound()) != null) ReferenceCountUtil.release(packet);
            }
        }
    }

    private void check(Entity shooter, EntityLivingBase target, boolean protectedHit, boolean maidArrow, String label) {
        prepare(target, X + 2.5D);
        EntityArrow arrow = arrow(shooter, maidArrow, 4.0D, Y + 0.5D);
        requireCollisionCandidate(arrow, target, label);
        this.impactTrace.reset(target);
        System.out.println("MAID_ARROW_TRACE_BEFORE " + label + " " + state(arrow, target));
        updateArrow(arrow);
        System.out.println("MAID_ARROW_TRACE_AFTER " + label + " " + state(arrow, target) + " " + this.impactTrace);
        if (protectedHit) {
            require(target.getHealth() == 100.0F, label + ": health retained");
            require(!target.isBurning(), label + ": target never ignited");
            require(target.getArrowCountInEntity() == 0, label + ": no embedded arrow");
            require(target.motionX == 0.0D && target.motionZ == 0.0D, label + ": no impact knockback");
            require(
                !arrow.isDead && arrow.motionX > 0.0D && arrow.posX > X + 4.0D,
                label + ": arrow passes without bounce dead="
                    + arrow.isDead
                    + " pos=("
                    + arrow.posX
                    + ","
                    + arrow.posY
                    + ","
                    + arrow.posZ
                    + ") motion=("
                    + arrow.motionX
                    + ","
                    + arrow.motionY
                    + ","
                    + arrow.motionZ
                    + ")");
        } else {
            require(target.getHealth() < 100.0F, label + ": native damage accepted");
            require(target.isBurning(), label + ": native fire retained");
            require(target.getArrowCountInEntity() == 1, label + ": native embedded arrow retained");
            require(arrow.isDead, label + ": native successful hit consumes arrow");
        }
        arrow.setDead();
        park(target);
        this.cases++;
        System.out.println("MAID_ARROW_CASE_PASS " + label);
    }

    private void checkBehindAlly(EntityMaid shooter, EntityWolf pet) {
        prepare(pet, X + 2.0D);
        EntityCow enemy = spawn(new EntityCow(this.world));
        prepare(enemy, X + 4.5D);
        EntityArrow arrow = arrow(shooter, true, 6.0D, Y + 0.5D);
        requireCollisionCandidate(arrow, pet, "protected ally in front");
        requireCollisionCandidate(arrow, enemy, "enemy behind ally");
        updateArrow(arrow);
        require(pet.getHealth() == 100.0F && !pet.isBurning(), "ally in front remains protected");
        require(enemy.getHealth() < 100.0F && enemy.isBurning(), "enemy behind ally receives actual native impact");
        require(arrow.isDead, "enemy behind ally consumes arrow");
        park(pet);
        park(enemy);
        this.cases++;
        System.out.println("MAID_ARROW_CASE_PASS enemy behind protected ally");
    }

    private void checkBlock(EntityMaid shooter) {
        this.world.setBlock(X + 2, Y, Z, Blocks.stone);
        try {
            EntityArrow arrow = arrow(shooter, true, 4.0D, Y + 0.5D);
            updateArrow(arrow);
            require(!arrow.isDead && arrow.posX < X + 2.1D && arrow.arrowShake > 0, "block embeds maid arrow normally");
            double x = arrow.posX;
            updateArrow(arrow);
            require(arrow.posX == x, "embedded arrow stays in block on next native update");
            arrow.setDead();
        } finally {
            this.world.setBlockToAir(X + 2, Y, Z);
        }
        this.cases++;
        System.out.println("MAID_ARROW_CASE_PASS native block collision");
    }

    private void checkFlight(EntityMaid shooter) {
        EntityArrow vanilla = arrow(null, false, 4.0D, Y + 0.5D);
        updateArrow(vanilla);
        require(!vanilla.isDead && Math.abs(vanilla.motionY + 0.05F) < 0.000001D, "ordinary arrow gravity unchanged");
        vanilla.setDead();
        EntityArrow maid = arrow(shooter, true, 4.0D, Y + 0.5D);
        updateArrow(maid);
        require(!maid.isDead && Math.abs(maid.motionY) < 0.000001D, "maid early-flight gravity compensation retained");
        maid.setDead();
        this.cases++;
        System.out.println("MAID_ARROW_CASE_PASS native and maid flight");
    }

    private EntityArrow arrow(Entity shooter, boolean maidArrow, double speed, double y) {
        EntityArrow arrow = maidArrow ? new EntityMaidArrow(this.world) : new EntityArrow(this.world);
        arrow.shootingEntity = shooter;
        arrow.setPosition(X + 0.5D, y, Z + 0.5D);
        arrow.setThrowableHeading(1.0D, 0.0D, 0.0D, (float) speed, 0.0F);
        arrow.setDamage(2.0D);
        arrow.setKnockbackStrength(2);
        arrow.setFire(100);
        require(this.world.spawnEntityInWorld(arrow), "spawn native collision arrow");
        this.entities.add(arrow);
        return arrow;
    }

    private void updateArrow(EntityArrow arrow) {
        int ticksBefore = arrow.ticksExisted;
        this.world.updateEntityWithOptionalForce(arrow, true);
        require(arrow.ticksExisted > ticksBefore, "WorldServer actually dispatched arrow update");
    }

    private void requireCollisionCandidate(EntityArrow arrow, EntityLivingBase target, String label) {
        require(
            this.world
                .getEntitiesWithinAABBExcludingEntity(
                    arrow,
                    arrow.boundingBox.addCoord(arrow.motionX, arrow.motionY, arrow.motionZ)
                        .expand(1.0D, 1.0D, 1.0D))
                .contains(target),
            label + ": target participates in native collision query " + state(arrow, target));
        Vec3 start = Vec3.createVectorHelper(arrow.posX, arrow.posY, arrow.posZ);
        Vec3 end = Vec3
            .createVectorHelper(arrow.posX + arrow.motionX, arrow.posY + arrow.motionY, arrow.posZ + arrow.motionZ);
        require(
            target.canBeCollidedWith() && target.boundingBox.expand(0.3D, 0.3D, 0.3D)
                .calculateIntercept(start, end) != null,
            label + ": native arrow ray intersects collidable target");
        if (target instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) target;
            require(
                !player.capabilities.disableDamage && !player.capabilities.isCreativeMode,
                label + ": target remains a damageable survival player");
        }
    }

    private void prepare(EntityLivingBase target, double x) {
        target.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(100.0D);
        target.setHealth(100.0F);
        target.hurtResistantTime = 0;
        target.extinguish();
        target.setArrowCountInEntity(0);
        target.motionX = target.motionY = target.motionZ = 0.0D;
        target.setPosition(x, Y + target.yOffset, Z + 0.5D);
        // Keep chunk-based collision queries in sync after moving an already spawned target.
        this.world.updateEntityWithOptionalForce(target, false);
        if (target instanceof EntityPlayerMP) {
            EntityPlayerMP player = (EntityPlayerMP) target;
            require(
                !player.capabilities.disableDamage && !player.capabilities.isCreativeMode,
                "target is still a survival player after native position update " + player.getCommandSenderName());
        }
    }

    private void park(EntityLivingBase entity) {
        entity.setPosition(X + 0.5D, Y + entity.yOffset, Z + 5.5D);
        this.world.updateEntityWithOptionalForce(entity, false);
    }

    private <T extends EntityLivingBase> T spawn(T entity) {
        entity.setPosition(X + 0.5D, Y + entity.yOffset, Z + 5.5D);
        require(
            this.world.spawnEntityInWorld(entity),
            "spawn fixture " + entity.getClass()
                .getSimpleName());
        this.entities.add(entity);
        return entity;
    }

    private EntityMaid maid(EntityPlayerMP owner) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.func_152115_b(
            owner.getUniqueID()
                .toString());
        maid.setTamed(true);
        maid.setNoAi(true);
        return spawn(maid);
    }

    private EntityWolf wolf(EntityPlayerMP owner) {
        EntityWolf wolf = new EntityWolf(this.world);
        wolf.func_152115_b(
            owner.getUniqueID()
                .toString());
        wolf.setTamed(true);
        return spawn(wolf);
    }

    private EntityPlayerMP player(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(this.world));
        NetworkManager network = new NetworkManager(false);
        // GTNH join listeners send through FML directly, bypassing NetHandler#sendPacket.
        // An active in-memory channel supplies attributes; no dispatcher means no remote client.
        EmbeddedChannel channel = new EmbeddedChannel(network);
        this.channels.add(channel);
        require(network.channel() != null, "synthetic player has an active native network channel");
        player.playerNetServerHandler = new NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        require(
            !player.capabilities.disableDamage && !player.capabilities.isCreativeMode,
            "native survival game type configures player capabilities");
        // Let the native player login damage grace period expire; do not replace attackEntityFrom in this fixture.
        for (int i = 0; i < 61; i++) {
            player.onUpdate();
            if (player.capabilities.disableDamage || player.capabilities.isCreativeMode) {
                throw new AssertionError("synthetic player's native update changed survival capabilities at tick " + i);
            }
        }
        EntityPlayerMP spawned = spawn(player);
        // A synthetic fixture does not traverse the server's real player-login lifecycle.
        // Reapply its intended mode after world spawn callbacks before using it as a hit target.
        spawned.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        require(
            !spawned.capabilities.disableDamage && !spawned.capabilities.isCreativeMode,
            "world listeners retain survival damage after spawn");
        return spawned;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static String state(EntityArrow arrow, EntityLivingBase target) {
        return "arrowClass=" + arrow.getClass()
            .getName()
            + " arrowDead="
            + arrow.isDead
            + " arrowPos=("
            + arrow.posX
            + ","
            + arrow.posY
            + ","
            + arrow.posZ
            + ")"
            + " arrowMotion=("
            + arrow.motionX
            + ","
            + arrow.motionY
            + ","
            + arrow.motionZ
            + ")"
            + " damage="
            + arrow.getDamage()
            + " arrowBurning="
            + arrow.isBurning()
            + " targetClass="
            + target.getClass()
                .getName()
            + " health="
            + target.getHealth()
            + " hurtResistant="
            + target.hurtResistantTime
            + "/"
            + target.maxHurtResistantTime
            + " targetDead="
            + target.isDead
            + " targetBurning="
            + target.isBurning()
            + " embedded="
            + target.getArrowCountInEntity()
            + " invulnerable="
            + target.isEntityInvulnerable()
            + " collide="
            + target.canBeCollidedWith()
            + " addedToChunk="
            + target.addedToChunk
            + " chunk=("
            + target.chunkCoordX
            + ","
            + target.chunkCoordY
            + ","
            + target.chunkCoordZ
            + ") playerDisableDamage="
            + (target instanceof EntityPlayerMP && ((EntityPlayerMP) target).capabilities.disableDamage)
            + " playerCreative="
            + (target instanceof EntityPlayerMP && ((EntityPlayerMP) target).capabilities.isCreativeMode)
            + " shooterSameTeam="
            + (arrow.shootingEntity instanceof EntityLivingBase
                && ((EntityLivingBase) arrow.shootingEntity).isOnSameTeam(target))
            + " targetBox="
            + target.boundingBox;
    }

    /** Observe actual production hurt dispatch; never changes event cancellation or damage. */
    public static final class ImpactTrace {

        private EntityLivingBase target;
        private int attackCalls;
        private int hurtCalls;
        private boolean attackCanceled;
        private boolean hurtCanceled;
        private float hurtAmount;

        private void reset(EntityLivingBase target) {
            this.target = target;
            this.attackCalls = 0;
            this.hurtCalls = 0;
            this.attackCanceled = false;
            this.hurtCanceled = false;
            this.hurtAmount = 0.0F;
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public void attack(LivingAttackEvent event) {
            if (event.entityLiving == this.target) {
                this.attackCalls++;
                this.attackCanceled = event.isCanceled();
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public void hurt(LivingHurtEvent event) {
            if (event.entityLiving == this.target) {
                this.hurtCalls++;
                this.hurtCanceled = event.isCanceled();
                this.hurtAmount = event.ammount;
            }
        }

        @Override
        public String toString() {
            return "attackCalls=" + this.attackCalls
                + " attackCanceled="
                + this.attackCanceled
                + " hurtCalls="
                + this.hurtCalls
                + " hurtCanceled="
                + this.hurtCanceled
                + " hurtAmount="
                + this.hurtAmount;
        }
    }
}
