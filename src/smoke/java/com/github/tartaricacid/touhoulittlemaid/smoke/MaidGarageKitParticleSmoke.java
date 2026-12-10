// MIT. Calls the real registered garage-kit hit/destroy particle hooks in an integrated client.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.init.Blocks;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.block.BlockGarageKit;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_garage_kit_particle_smoke",
    name = "Maid garage-kit particle smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidGarageKitParticleSmoke {

    private final List<EntityFX> captured = new ArrayList<>();
    private int ticks;
    private int checks;
    private int dispatcherClayCalls;
    private int dispatcherFragments;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (System.getProperty("tlm.client.mode") != null) return;
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            if (++this.ticks == 40) {
                mc.launchIntegratedServer(
                    "GarageKitParticles-" + System.currentTimeMillis(),
                    "Garage-kit particles",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            require(this.ticks < 12000, "integrated client bootstrap completes");
            if (mc.theWorld != null && mc.thePlayer != null && this.ticks > 80) {
                verify(mc);
                Files.write(
                    mc.mcDataDir.toPath()
                        .resolve("result.txt"),
                    "PASS\n".getBytes(StandardCharsets.UTF_8));
                System.out.println(
                    "MAID_GARAGE_KIT_PARTICLE_PASS checks=" + this.checks
                        + " hitSides=6 directFragments=64 dispatcherClayCalls="
                        + this.dispatcherClayCalls
                        + " dispatcherFragments="
                        + this.dispatcherFragments
                        + " clay=true");
                this.done = true;
                mc.shutdown();
            }
        } catch (Throwable failure) {
            this.done = true;
            failure.printStackTrace();
            try {
                Files.write(
                    mc.mcDataDir.toPath()
                        .resolve("result.txt"),
                    ("FAIL " + failure).getBytes(StandardCharsets.UTF_8));
            } catch (Exception outputFailure) {
                outputFailure.printStackTrace();
            }
            mc.shutdown();
        }
    }

    public static void runChecks(Minecraft mc) throws Exception {
        MaidGarageKitParticleSmoke probe = new MaidGarageKitParticleSmoke();
        probe.verify(mc);
        System.out.println(
            "MAID_GARAGE_KIT_RELEASE_PARTICLE_PASS checks=" + probe.checks
                + " hitSides=6 directFragments=64 dispatcherClayCalls="
                + probe.dispatcherClayCalls
                + " dispatcherFragments="
                + probe.dispatcherFragments
                + " clay=true");
    }

    private void verify(Minecraft mc) throws Exception {
        BlockGarageKit block = (BlockGarageKit) ModBlocks.GARAGE_KIT;
        int x = 3;
        int y = 80;
        int z = 3;
        if (!mc.theWorld.getChunkProvider()
            .chunkExists(0, 0)) mc.theWorld.doPreChunk(0, 0, true);
        require(mc.theWorld.setBlock(x, y, z, block), "registered garage-kit block enters client world");
        require(mc.theWorld.getBlock(x, y, z) == block, "native particle dispatcher sees registered garage-kit block");
        CaptureRenderer particles = new CaptureRenderer(mc.theWorld, mc.getTextureManager());
        Field iconField = ReflectionHelper.findField(EntityFX.class, "particleIcon", "field_70550_a");
        for (int side = 0; side < 6; side++) {
            this.captured.clear();
            MovingObjectPosition hit = new MovingObjectPosition(
                x,
                y,
                z,
                side,
                Vec3.createVectorHelper(x + .5, y + .5, z + .5));
            particles.addBlockHitEffects(x, y, z, hit);
            require(this.captured.size() == 1, "one clay hit particle side=" + side);
            EntityFX particle = this.captured.get(0);
            require(
                particle instanceof EntityDiggingFX && particle.getFXLayer() == 1,
                "native terrain particle type side=" + side);
            require(
                iconField.get(particle) == Blocks.clay.getIcon(side, 0),
                "particle uses clay face icon side=" + side);
            double plane = switch (side) {
                case 0 -> y - .1D;
                case 1 -> y + 1.1D;
                case 2 -> z - .1D;
                case 3 -> z + 1.1D;
                case 4 -> x - .1D;
                default -> x + 1.1D;
            };
            double actual = side < 2 ? particle.posY : side < 4 ? particle.posZ : particle.posX;
            System.out.println(
                "GARAGE_KIT_PARTICLE_POSITION side=" + side
                    + " expected="
                    + plane
                    + " actual="
                    + actual
                    + " xyz="
                    + particle.posX
                    + ","
                    + particle.posY
                    + ","
                    + particle.posZ
                    + " previous="
                    + particle.prevPosX
                    + ","
                    + particle.prevPosY
                    + ","
                    + particle.prevPosZ
                    + " offset="
                    + particle.yOffset);
            require(Math.abs(actual - plane) < 1e-6, "particle lies outside matching hit face side=" + side);
            if (side != 4 && side != 5) {
                require(
                    particle.posX >= x + .1D && particle.posX <= x + .9D,
                    "particle samples clay x extent side=" + side);
            }
            if (side != 2 && side != 3) {
                require(
                    particle.posZ >= z + .1D && particle.posZ <= z + .9D,
                    "particle samples clay z extent side=" + side);
            }
            if (side != 0 && side != 1) {
                require(
                    particle.posY >= y + .1D && particle.posY <= y + .9D,
                    "particle samples clay y extent side=" + side);
            }
        }

        this.captured.clear();
        require(
            block.addDestroyEffects(mc.theWorld, x, y, z, 0, particles),
            "garage-kit destroy hook handles particles");
        require(particles.clayDestroyCalls == 1, "one production destroy hook delegates to clay exactly once");
        require(
            particles.destroyBlock == Blocks.clay && particles.destroyMetadata == 0,
            "direct destroy delegates clay metadata");
        require(this.captured.size() == 64, "one clay delegation creates 4x4x4 terrain fragments");
        verifyDestroyParticles(iconField, "direct hook");

        this.captured.clear();
        particles.clayDestroyCalls = 0;
        particles.addBlockDestroyEffects(x, y, z, block, 0);
        this.dispatcherClayCalls = particles.clayDestroyCalls;
        this.dispatcherFragments = this.captured.size();
        System.out.println(
            "GARAGE_KIT_PARTICLE_DESTROY dispatcherClayCalls=" + this.dispatcherClayCalls
                + " dispatcherFragments="
                + this.dispatcherFragments);
        require(
            particles.destroyBlock == Blocks.clay && particles.destroyMetadata == 0,
            "native dispatcher destroy delegates clay metadata");
        // Et Futurum's bounded-particle injection and the original dispatcher can both
        // invoke a handled Forge hook. Keep the single-hook count strict above and
        // account for every real delegation in the installed dispatcher here.
        require(this.dispatcherClayCalls >= 1, "native dispatcher reaches the production clay delegation");
        require(
            this.dispatcherFragments == 64 * this.dispatcherClayCalls,
            "native dispatcher creates 4x4x4 terrain fragments per clay delegation");
        verifyDestroyParticles(iconField, "native dispatcher");
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "particle callbacks leave no OpenGL errors");
        mc.theWorld.setBlockToAir(x, y, z);
    }

    private void verifyDestroyParticles(Field iconField, String source) throws IllegalAccessException {
        for (EntityFX particle : this.captured) {
            require(
                particle instanceof EntityDiggingFX && particle.getFXLayer() == 1,
                source + " creates native terrain particles");
            require(iconField.get(particle) == Blocks.clay.getIcon(0, 0), source + " uses the clay texture");
        }
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++this.checks;
    }

    private final class CaptureRenderer extends EffectRenderer {

        private net.minecraft.block.Block destroyBlock;
        private int destroyMetadata = -1;
        private int clayDestroyCalls;

        private CaptureRenderer(net.minecraft.world.World world, TextureManager textures) {
            super(world, textures);
        }

        @Override
        public void addEffect(EntityFX particle) {
            captured.add(particle);
            super.addEffect(particle);
        }

        @Override
        public void addBlockDestroyEffects(int x, int y, int z, net.minecraft.block.Block block, int metadata) {
            this.destroyBlock = block;
            this.destroyMetadata = metadata;
            if (block == Blocks.clay) ++this.clayDestroyCalls;
            super.addBlockDestroyEffects(x, y, z, block, metadata);
        }
    }
}
