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
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidArrow;
import com.mojang.authlib.GameProfile;

/** MIT. Real Forge server regression for arrow collision, including fire and rejected-hit side effects. */
public final class MaidArrowProtectionChecks {

    private final List<Entity> entities = new ArrayList<>();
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
        for (int cx = 0; cx <= 4; cx++) for (int cz = 0; cz <= 4; cz++) {
            this.world.theChunkProviderServer.loadChunk(cx, cz);
        }
        for (int x = 24; x <= 42; x++) for (int z = 28; z <= 36; z++) {
            this.world.setBlock(x, 79, z, Blocks.stone);
        }
        Set<String> originalIgnore = GeneralConfig.maidRangedAttackIgnore;
        ScorePlayerTeam team = null;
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
            check(owner, cow, false, false, "ordinary player's arrow retains native damage despite ignore entry");
            EntitySkeleton skeleton = spawn(new EntitySkeleton(this.world));
            check(skeleton, cow, false, false, "ordinary skeleton arrow retains native damage despite ignore entry");
            check(null, cow, false, false, "ownerless arrow retains native damage despite ignore entry");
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
            GeneralConfig.maidRangedAttackIgnore = originalIgnore;
            if (team != null) this.world.getScoreboard()
                .removeTeam(team);
            for (Entity entity : this.entities) this.world.removeEntity(entity);
        }
    }

    private void check(Entity shooter, EntityLivingBase target, boolean protectedHit, boolean maidArrow, String label) {
        prepare(target, 35.5D);
        EntityArrow arrow = arrow(shooter, maidArrow, 4.0D, 80.5D);
        updateArrow(arrow);
        if (protectedHit) {
            require(target.getHealth() == 100.0F, label + ": health retained");
            require(!target.isBurning(), label + ": target never ignited");
            require(target.getArrowCountInEntity() == 0, label + ": no embedded arrow");
            require(target.motionX == 0.0D && target.motionZ == 0.0D, label + ": no impact knockback");
            require(
                !arrow.isDead && arrow.motionX > 0.0D && arrow.posX > 37.0D,
                label + ": arrow passes without bounce");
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
        prepare(pet, 35.0D);
        EntityCow enemy = spawn(new EntityCow(this.world));
        prepare(enemy, 37.5D);
        EntityArrow arrow = arrow(shooter, true, 6.0D, 80.5D);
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
        this.world.setBlock(35, 80, 32, Blocks.stone);
        try {
            EntityArrow arrow = arrow(shooter, true, 4.0D, 80.5D);
            updateArrow(arrow);
            require(!arrow.isDead && arrow.posX < 35.1D && arrow.arrowShake > 0, "block embeds maid arrow normally");
            double x = arrow.posX;
            updateArrow(arrow);
            require(arrow.posX == x, "embedded arrow stays in block on next native update");
            arrow.setDead();
        } finally {
            this.world.setBlockToAir(35, 80, 32);
        }
        this.cases++;
        System.out.println("MAID_ARROW_CASE_PASS native block collision");
    }

    private void checkFlight(EntityMaid shooter) {
        EntityArrow vanilla = arrow(null, false, 4.0D, 80.5D);
        updateArrow(vanilla);
        require(!vanilla.isDead && Math.abs(vanilla.motionY + 0.05F) < 0.000001D, "ordinary arrow gravity unchanged");
        vanilla.setDead();
        EntityArrow maid = arrow(shooter, true, 4.0D, 80.5D);
        updateArrow(maid);
        require(!maid.isDead && Math.abs(maid.motionY) < 0.000001D, "maid early-flight gravity compensation retained");
        maid.setDead();
        this.cases++;
        System.out.println("MAID_ARROW_CASE_PASS native and maid flight");
    }

    private EntityArrow arrow(Entity shooter, boolean maidArrow, double speed, double y) {
        EntityArrow arrow = maidArrow ? new EntityMaidArrow(this.world) : new EntityArrow(this.world);
        arrow.shootingEntity = shooter;
        arrow.setPosition(33.5D, y, 32.5D);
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

    private void prepare(EntityLivingBase target, double x) {
        target.getEntityAttribute(SharedMonsterAttributes.maxHealth)
            .setBaseValue(100.0D);
        target.setHealth(100.0F);
        target.hurtResistantTime = 0;
        target.extinguish();
        target.setArrowCountInEntity(0);
        target.motionX = target.motionY = target.motionZ = 0.0D;
        target.setPosition(x, 80.0D + target.yOffset, 32.5D);
        // Keep chunk-based collision queries in sync after moving an already spawned target.
        this.world.updateEntityWithOptionalForce(target, false);
    }

    private void park(EntityLivingBase entity) {
        entity.setPosition(28.5D, 80.0D + entity.yOffset, 34.5D);
        this.world.updateEntityWithOptionalForce(entity, false);
    }

    private <T extends EntityLivingBase> T spawn(T entity) {
        entity.setPosition(28.5D, 80.0D + entity.yOffset, 34.5D);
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
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        // Let the native player login damage grace period expire; do not replace attackEntityFrom in this fixture.
        for (int i = 0; i < 61; i++) player.onUpdate();
        return spawn(player);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
