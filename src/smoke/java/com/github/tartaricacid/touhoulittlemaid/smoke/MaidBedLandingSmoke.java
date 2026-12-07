package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingFallEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Actual native movement applies the bed fall distance and rebound before each entity's tick damping. */
@Mod(
    modid = "tlm_maid_bed_landing_smoke",
    name = "Maid bed landing smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBedLandingSmoke {

    private static final int X = 32, Y = 80, Z = 32;
    private static final double BED_HEIGHT = 9.0D / 16.0D;
    private static final double BOUNCE = (double) 0.66F;
    private static final double LIVING_DAMPING = (double) 0.98F;
    private static final double ITEM_GRAVITY = 0.03999999910593033D;
    private static final double ITEM_DAMPING = 0.9800000190734863D;
    private int ticks;
    private int checks;
    private int cases;
    private boolean done;
    private WorldServer world;
    private EntityLivingBase watched;
    private float observedFallDistance;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onFall(LivingFallEvent event) {
        if (event.entityLiving == watched) observedFallDistance = event.distance;
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.theChunkProviderServer.loadChunk(2, 2);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            for (int part = 0; part < 2; part++) {
                for (int type = 0; type < 3; type++) {
                    living(type, part, false, true, 9.0D);
                    living(type, part, true, true, 9.0D);
                    living(type, part, false, true, 2.0D);
                }
                generic(part, false, true);
                generic(part, true, true);
                item(part, false, true);
                item(part, true, true);
            }
            for (int type = 0; type < 3; type++) living(type, 0, false, false, 9.0D);
            generic(0, false, false);
            item(0, false, false);
            directCollision(false, true, false);
            directCollision(true, true, false);
            directCollision(false, false, false);
            directCollision(false, true, true);
            System.out.println(
                "MAID_BED_LANDING_PASS cases=" + cases
                    + " checks="
                    + checks
                    + " nativeLivingPhysics=true nativePlayerPhysics=true nativeItemTicks=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void living(int type, int part, boolean sneaking, boolean bed, double drop) {
        reset(bed);
        EntityLivingBase entity = type == 0 ? new EntityCow(world) : type == 1 ? player() : new EntityMaid(world);
        double surface = Y + (bed ? BED_HEIGHT : 1.0D);
        entity.setPosition(X + 0.5D, surface + drop + entity.yOffset, Z + part + 0.5D);
        entity.setSneaking(sneaking);
        entity.motionX = entity.motionY = entity.motionZ = 0;
        entity.fallDistance = 0;
        float health = entity.getHealth();
        watched = entity;
        observedFallDistance = -1;
        int steps = 0;
        while (steps++ < 100) {
            double beforeY = entity.motionY;
            double beforePositionY = entity.posY;
            float distance = entity.fallDistance;
            entity.moveEntityWithHeading(0, 0);
            if (entity instanceof EntityPlayerMP) {
                // The native MP fall entry is separate from movement, as in NetHandlerPlayServer.
                ((EntityPlayerMP) entity).handleFalling(entity.posY - beforePositionY, entity.onGround);
            }
            if (!entity.onGround) continue;
            require(close(entity.boundingBox.minY, surface), "native living lands on actual block top");
            float expectedDistance = distance * (bed ? 0.5F : 1.0F);
            require(
                close(observedFallDistance, expectedDistance),
                "LivingFallEvent sees actual adjusted fall distance");
            int damage = Math.max(0, MathHelper.ceiling_float_int(expectedDistance - 3.0F));
            require(close(entity.getHealth(), health - damage), "native health uses adjusted distance minus threshold");
            double rebound = bed && !sneaking ? -beforeY * BOUNCE : 0;
            require(
                close(entity.motionY, (rebound - 0.08D) * LIVING_DAMPING),
                "native living rebound before gravity/damping");
            require(entity.fallDistance == 0, "landing clears accumulated fall distance");
            if (bed && !sneaking) {
                entity.moveEntityWithHeading(0, 0);
                require(
                    entity.boundingBox.minY > surface && !entity.onGround,
                    "next native living step actually rises");
            }
            System.out.println(
                "MAID_BED_LANDING living type=" + type
                    + " part="
                    + part
                    + " sneaking="
                    + sneaking
                    + " bed="
                    + bed
                    + " drop="
                    + drop
                    + " damage="
                    + damage
                    + " steps="
                    + steps);
            watched = null;
            cases++;
            return;
        }
        throw new AssertionError("native living fall never landed type=" + type);
    }

    private void generic(int part, boolean sneaking, boolean bed) {
        reset(bed);
        BareFallingEntity entity = new BareFallingEntity(world);
        double surface = Y + (bed ? BED_HEIGHT : 1.0D);
        entity.setPosition(X + 0.5D, surface + 4, Z + part + 0.5D);
        entity.setSneaking(sneaking);
        for (int step = 0; step < 100; step++) {
            double beforeY = entity.motionY;
            entity.onUpdate();
            if (!entity.onGround) continue;
            require(close(entity.boundingBox.minY, surface), "generic native mover lands on block");
            double expected = bed && !sneaking ? -(beforeY - ITEM_GRAVITY) * BOUNCE * 0.8D * ITEM_DAMPING : 0;
            require(close(entity.motionY, expected), "nonliving native movement uses 0.8 rebound modulus");
            if (bed && !sneaking) {
                entity.onUpdate();
                require(entity.boundingBox.minY > surface, "generic nonliving mover rises next step");
            }
            cases++;
            return;
        }
        throw new AssertionError("generic entity fall never landed");
    }

    private void item(int part, boolean sneaking, boolean bed) {
        reset(bed);
        EntityItem entity = new EntityItem(world, X + 0.5D, Y + 6, Z + part + 0.5D, new ItemStack(Items.redstone));
        double surface = Y + (bed ? BED_HEIGHT : 1.0D);
        entity.setPosition(X + 0.5D, surface + 4 + entity.yOffset, Z + part + 0.5D);
        entity.setSneaking(sneaking);
        entity.motionX = entity.motionY = entity.motionZ = 0;
        for (int step = 0; step < 100; step++) {
            double beforeY = entity.motionY;
            entity.onUpdate();
            if (!entity.onGround) continue;
            require(close(entity.boundingBox.minY, surface), "native EntityItem lands on block");
            double expected = bed && !sneaking ? -(beforeY - ITEM_GRAVITY) * BOUNCE * 0.8D * ITEM_DAMPING : 0;
            require(close(entity.motionY, expected), "EntityItem preserves upward bed rebound through entire onUpdate");
            if (bed && !sneaking) {
                entity.onUpdate();
                require(entity.boundingBox.minY > surface && !entity.onGround, "native EntityItem rises next tick");
            }
            require(entity.getEntityItem().stackSize == 1 && !entity.isDead, "native item survives with stack intact");
            cases++;
            return;
        }
        throw new AssertionError("native EntityItem fall never landed");
    }

    private void directCollision(boolean sneaking, boolean bed, boolean noClip) {
        reset(bed);
        BareFallingEntity entity = new BareFallingEntity(world);
        double surface = Y + (bed ? BED_HEIGHT : 1.0D);
        entity.setPosition(X + 0.5D, surface + 0.1D, Z + 0.5D);
        entity.setSneaking(sneaking);
        entity.noClip = noClip;
        entity.motionY = -1.25D;
        entity.moveEntity(0, entity.motionY, 0);
        double expected = noClip ? -1.25D : bed && !sneaking ? 1.25D * BOUNCE * 0.8D : 0;
        require(close(entity.motionY, expected), "direct native collision coefficient and non-bed/noclip guards");
        cases++;
    }

    private EntityPlayerMP player() {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "BedLanding"),
            new ItemInWorldManager(world));
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        return player;
    }

    private void reset(boolean bed) {
        for (int x = X - 1; x <= X + 1; x++) for (int z = Z - 1; z <= Z + 2; z++) {
            world.setBlock(x, Y - 1, z, Blocks.stone);
            for (int y = Y; y <= Y + 15; y++) world.setBlockToAir(x, y, z);
        }
        if (bed) {
            world.setBlock(X, Y, Z, ModBlocks.MAID_BED, 1, 2);
            world.setBlock(X, Y, Z + 1, ModBlocks.MAID_BED, 9, 2);
        } else {
            world.setBlock(X, Y, Z, Blocks.stone);
            world.setBlock(X, Y, Z + 1, Blocks.stone);
        }
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < 0.00001D;
    }

    private void finish(Throwable failure) {
        done = true;
        if (failure != null) failure.printStackTrace();
        try {
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable outputFailure) {
            throw new IllegalStateException("write bed landing result", outputFailure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class BareFallingEntity extends Entity {

        private BareFallingEntity(World world) {
            super(world);
            setSize(0.25F, 0.25F);
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            motionY -= ITEM_GRAVITY;
            moveEntity(motionX, motionY, motionZ);
            motionY *= ITEM_DAMPING;
        }

        @Override
        protected void entityInit() {}

        @Override
        protected void readEntityFromNBT(NBTTagCompound tag) {}

        @Override
        protected void writeEntityToNBT(NBTTagCompound tag) {}
    }
}
