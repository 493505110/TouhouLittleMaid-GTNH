package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityCloudFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Full-pack integrated-server to client verification for stored-maid release particles. */
public final class MaidReleaseParticleSmoke {

    private static final int X = 8;
    private static final int Y = 80;
    private static final int Z = 10;
    private static final int CAMERA_X = 0;
    private static final int CAMERA_Z = 5;
    private static final MaidReleaseParticleSmoke INSTANCE = new MaidReleaseParticleSmoke();
    private static RecordingRenderer recorder;
    private static RecordingAccess observer;
    private static World observedWorld;
    private static EffectRenderer original;
    private static int originalParticleSetting;
    private static WorldServer releaseWorld;
    private static EntityPlayer releasePlayer;
    private static boolean registered;
    private static boolean requested;
    private static boolean triggered;
    private static volatile boolean observerReady;
    private static volatile Throwable failure;
    private static boolean passed;
    private static boolean cameraPassed;

    private MaidReleaseParticleSmoke() {}

    static void register() {
        if (!registered) {
            FMLCommonHandler.instance()
                .bus()
                .register(INSTANCE);
            registered = true;
        }
    }

    static void install(Minecraft mc) {
        if (recorder != null || mc.theWorld == null
            || mc.thePlayer == null
            || mc.effectRenderer == null
            || mc.renderViewEntity == null
            || mc.theWorld.getChunkFromBlockCoords(CAMERA_X, CAMERA_Z)
                .isEmpty()
            || mc.thePlayer.getDistanceSq(0.5D, Y, 0.5D) > 4.0D) return;
        EntityMaid clientMaid = new EntityMaid(mc.theWorld);
        clientMaid.setMaidOwner(mc.thePlayer);
        clientMaid.setPosition(CAMERA_X, Y, CAMERA_Z);
        ItemStack photo = new ItemStack(ModItems.PHOTO);
        AbstractStoreMaidItem.storeMaidData(photo, clientMaid);
        require(
            ModItems.PHOTO.onItemUse(photo, mc.thePlayer, mc.theWorld, CAMERA_X, Y - 1, CAMERA_Z, 1, 0.5F, 1, 0.5F)
                && photo.stackSize == 0,
            "valid client photo predicts consumption");
        System.out.println("MAID_PHOTO_PREDICTION_PASS");
        original = mc.effectRenderer;
        originalParticleSetting = mc.gameSettings.particleSetting;
        mc.gameSettings.particleSetting = 0;
        observedWorld = mc.theWorld;
        observer = new RecordingAccess();
        observedWorld.addWorldAccess(observer);
        recorder = new RecordingRenderer(mc.theWorld, mc.getTextureManager());
        mc.effectRenderer = recorder;

        ItemStack camera = new ItemStack(ModItems.CAMERA);
        float yaw = mc.thePlayer.rotationYaw;
        float pitch = mc.thePlayer.rotationPitch;
        mc.theWorld.addEntityToWorld(-900012, clientMaid);
        try {
            require(clientMaid.addedToChunk, "camera target in loaded chunk");
            double dx = CAMERA_X - mc.thePlayer.posX;
            double dz = CAMERA_Z - mc.thePlayer.posZ;
            double dy = mc.thePlayer.posY + mc.thePlayer.getEyeHeight() - Y - clientMaid.getEyeHeight() * 2.0D / 3;
            mc.thePlayer.rotationYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            mc.thePlayer.rotationPitch = (float) Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            require(
                ModItems.CAMERA.itemInteractionForEntity(camera, mc.thePlayer, clientMaid),
                "camera accepts an owned client maid without a server capture");
            require(
                clientMaid.isEntityAlive() && camera.getItemDamage() == 0,
                "camera client prediction leaves the maid and camera unchanged");
        } finally {
            mc.thePlayer.rotationYaw = yaw;
            mc.thePlayer.rotationPitch = pitch;
            mc.theWorld.removeEntityFromWorld(-900012);
        }
        observer.verifyAt(CAMERA_X, Y, CAMERA_Z);
        recorder.verifyAt(CAMERA_X, Y, CAMERA_Z);
        cameraPassed = true;
        System.out.println("MAID_CAMERA_CLOUD_PASS clouds=20 clientPrediction=true");
        // Publish readiness only after both client observers are installed. The server request
        // may arrive before the client has received its world and initial player teleport.
        observerReady = true;
    }

    static void release(WorldServer world, EntityPlayer player) {
        if (requested) return;
        releaseWorld = world;
        releasePlayer = player;
        requested = true;
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !requested || triggered || !observerReady || failure != null) return;
        if (!(releasePlayer instanceof EntityPlayerMP player) || !releaseWorld.getPlayerManager()
            .isPlayerWatchingChunk(player, X >> 4, Z >> 4)) return;
        triggered = true;
        try {
            EntityMaid source = new EntityMaid(releaseWorld);
            ItemStack film = ItemFilm.maidToFilm(source);
            boolean accepted = ItemFilm.filmToMaid(film, releaseWorld, X, Y, Z, releasePlayer);
            require(accepted && film.stackSize == 0, "valid film consumed after server spawn attempt");
            boolean found = false;
            for (Object entry : releaseWorld.loadedEntityList) {
                if (entry instanceof EntityMaid maid && !maid.isDead
                    && maid.posX == X
                    && maid.posY == Y
                    && maid.posZ == Z) {
                    found = true;
                    break;
                }
            }
            require(found, "film maid joined integrated server at the integer message coordinates");
        } catch (Throwable error) {
            failure = error;
        }
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || recorder == null || passed || failure != null) return;
        try {
            int count = observer.countAt(X, Y, Z);
            if (count == 0) return;
            observer.verifyAt(X, Y, Z);
            recorder.verifyAt(X, Y, Z);
            passed = true;
            System.out.println(
                "MAID_RELEASE_PARTICLE_NETWORK_PASS clouds=20 coordinates=true motion=true integratedSocket=true");
        } catch (Throwable error) {
            failure = error;
        }
    }

    static boolean isPassed() {
        return (passed && cameraPassed) || failure != null;
    }

    static void requirePassed() {
        if (failure != null) throw new AssertionError("release particle acceptance failed", failure);
        require(
            passed && cameraPassed,
            "camera prediction and integrated server film release create 20 client clouds each");
        observer.verifyAt(X, Y, Z);
        observer.verifyAt(CAMERA_X, Y, CAMERA_Z);
        recorder.verifyAt(X, Y, Z);
        recorder.verifyAt(CAMERA_X, Y, CAMERA_Z);
    }

    static void restore(Minecraft mc) {
        observerReady = false;
        if (observedWorld != null && observer != null) observedWorld.removeWorldAccess(observer);
        if (original != null && mc.effectRenderer == recorder) mc.effectRenderer = original;
        if (original != null) mc.gameSettings.particleSetting = originalParticleSetting;
        observer = null;
        observedWorld = null;
        recorder = null;
        original = null;
    }

    private static boolean near(double value, double center) {
        return value >= center - 0.5D && value < center + 0.5D;
    }

    private static boolean at(double x, double y, double z, double centerX, double centerY, double centerZ) {
        return near(x, centerX) && near(y, centerY) && near(z, centerZ);
    }

    private static void require(boolean state, String message) {
        if (!state) throw new AssertionError(message);
    }

    private static final class RecordingRenderer extends EffectRenderer {

        private final List<ParticleSample> clouds = new ArrayList<>();

        private RecordingRenderer(World world, TextureManager textures) {
            super(world, textures);
        }

        @Override
        public synchronized void addEffect(EntityFX particle) {
            if (particle instanceof EntityCloudFX && (at(particle.posX, particle.posY, particle.posZ, X, Y, Z)
                || at(particle.posX, particle.posY, particle.posZ, CAMERA_X, Y, CAMERA_Z))) {
                clouds.add(new ParticleSample(particle.posX, particle.posY, particle.posZ, 0, 0, 0));
            }
            super.addEffect(particle);
        }

        private synchronized void verifyAt(double x, double y, double z) {
            int count = 0;
            for (ParticleSample particle : clouds) {
                if (at(particle.x, particle.y, particle.z, x, y, z)) count++;
            }
            require(
                count == 20,
                "native renderer creates exactly 20 EntityCloudFX particles at " + x
                    + ","
                    + y
                    + ","
                    + z
                    + "; found "
                    + count);
        }
    }

    private static final class RecordingAccess implements IWorldAccess {

        private final List<ParticleSample> clouds = new ArrayList<>();

        @Override
        public synchronized void spawnParticle(String name, double x, double y, double z, double motionX,
            double motionY, double motionZ) {
            if ("cloud".equals(name) && (at(x, y, z, X, Y, Z) || at(x, y, z, CAMERA_X, Y, CAMERA_Z))) {
                clouds.add(new ParticleSample(x, y, z, motionX, motionY, motionZ));
            }
        }

        private synchronized int countAt(double x, double y, double z) {
            int count = 0;
            for (ParticleSample particle : clouds) {
                if (at(particle.x, particle.y, particle.z, x, y, z)) count++;
            }
            return count;
        }

        private synchronized void verifyAt(double x, double y, double z) {
            require(countAt(x, y, z) == 20, "world dispatches 20 cloud inputs around the supplied coordinates");
            for (ParticleSample particle : clouds) {
                if (!at(particle.x, particle.y, particle.z, x, y, z)) continue;
                // EntityCloudFX adds its own randomized movement in its constructor; verify
                // the upstream input here, before RenderGlobal constructs the actual cloud.
                require(Math.abs(particle.motionX) <= 0.01000001D, "cloud input x velocity follows upstream range");
                require(Math.abs(particle.motionY) <= 0.01000001D, "cloud input y velocity follows upstream range");
                require(Math.abs(particle.motionZ) <= 0.01000001D, "cloud input z velocity follows upstream range");
            }
        }

        @Override
        public void markBlockForUpdate(int x, int y, int z) {}

        @Override
        public void markBlockForRenderUpdate(int x, int y, int z) {}

        @Override
        public void markBlockRangeForRenderUpdate(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {}

        @Override
        public void playSound(String sound, double x, double y, double z, float volume, float pitch) {}

        @Override
        public void playSoundToNearExcept(EntityPlayer player, String sound, double x, double y, double z, float volume,
            float pitch) {}

        @Override
        public void onEntityCreate(Entity entity) {}

        @Override
        public void onEntityDestroy(Entity entity) {}

        @Override
        public void playRecord(String record, int x, int y, int z) {}

        @Override
        public void broadcastSound(int sound, int x, int y, int z, int data) {}

        @Override
        public void playAuxSFX(EntityPlayer player, int effect, int x, int y, int z, int data) {}

        @Override
        public void destroyBlockPartially(int entityId, int x, int y, int z, int progress) {}

        @Override
        public void onStaticEntitiesChanged() {}
    }

    private record ParticleSample(double x, double y, double z, double motionX, double motionY, double motionZ) {}
}
