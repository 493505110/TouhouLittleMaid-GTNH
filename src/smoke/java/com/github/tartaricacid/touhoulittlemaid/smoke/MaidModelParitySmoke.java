// MIT. Real client catalogue, old-save migration, animation and GPU-thumbnail checks.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache.MaidThumbnailCache;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_model_parity_smoke",
    name = "Maid upstream model parity smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidModelParitySmoke {

    private static final List<String> OLD_IDS = List
        .of("winefox", "winefox_blue", "winefox_matured", "winefox_jk", "winefox_hanfu");
    private int ticks;
    private int worldFrames;
    private int checks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            this.ticks++;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "ModelParity-" + System.currentTimeMillis(),
                "Model parity",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.ticks > 12000) throw new AssertionError("client bootstrap timeout");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_MODEL_PARITY_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            this.worldFrames = 0;
            return;
        }
        // ClientTick END can run on the first join tick, before RenderManager has seen the world.
        // Exercise the real GPU path after native world rendering has initialized the active view.
        if (++this.worldFrames < 20 || mc.thePlayer.ticksExisted < 10) return;
        try {
            System.out.println(
                "MAID_MODEL_PARITY_RENDER_READY worldFrames=" + this.worldFrames
                    + " playerTicks="
                    + mc.thePlayer.ticksExisted);
            verify(mc);
            System.out.println(
                "MAID_MODEL_PARITY_PASS checks=" + this.checks
                    + " models=254 packs=6 chairModels=63 chairPacks=3 legacyIds=5 gpuThumbnails=7 default=hakurei_reimu");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_MODEL_PARITY_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verify(Minecraft mc) throws Exception {
        require(MaidSkins.DEFAULT.equals("touhou_little_maid:hakurei_reimu"), "upstream default ID");
        require(
            MaidSkins.resolve(null)
                .equals(MaidSkins.DEFAULT),
            "null ID defaults safely");
        require(
            MaidSkins.resolve("")
                .equals(MaidSkins.DEFAULT),
            "empty ID defaults safely");
        require(
            MaidSkins.resolve("external:maid")
                .equals("external:maid"),
            "unrelated custom ID preserved");
        require(
            MaidModelPacks.ids()
                .size() == 254,
            "234 upstream base models plus 20 texture variants");
        require(
            MaidModelPacks.ids()
                .stream()
                .allMatch(id -> id.contains(":")),
            "no short IDs in catalogue");
        require(
            MaidModelPacks.packs()
                .size() == 6,
            "exactly the six upstream model packs");
        require(
            MaidModelPacks.packs()
                .stream()
                .noneMatch(
                    pack -> pack.name()
                        .contains("built_in")),
            "no synthetic built-in model category");
        require(
            MaidModelPacks.packs()
                .stream()
                .map(
                    pack -> pack.models()
                        .get(0)
                        .id()
                        .split(":")[0])
                .toList()
                .equals(
                    List.of(
                        "touhou_little_maid",
                        "touhou_little_maid_old",
                        "touhou_little_maid_seihou",
                        "geckolib",
                        "authors_and_credits",
                        "minecraft_15th")),
            "upstream maid pack sort order");
        require(
            ChairModelLoader.getAllInfos()
                .size() == 63,
            "all 63 upstream chair models loaded once");
        require(
            ChairModelLoader.packs()
                .size() == 3,
            "three upstream chair packs");
        require(
            ChairModelLoader.packs()
                .stream()
                .noneMatch(
                    pack -> pack.name()
                        .contains("built_in")),
            "no synthetic built-in chair category");
        ChairModelLoader.Info cushion = ChairModelLoader.getInfo(ChairModelLoader.DEFAULT_MODEL_ID);
        require(
            cushion != null && cushion.getModelId()
                .equals("touhou_little_maid:cushion"),
            "default cushion loaded");
        require(ChairModelLoader.getInfo("missing:chair") == cushion, "missing chair uses the pack cushion");
        Field geometry = cushion.getClass()
            .getDeclaredField("packGeometry");
        geometry.setAccessible(true);
        require(geometry.get(cushion) != null, "default cushion geometry comes from upstream model pack");
        MaidModelEntry fallback = MaidModelPacks.defaultEntry();
        require(
            fallback != null && fallback.id()
                .equals(MaidSkins.DEFAULT),
            "loaded Reimu fallback");
        require(MaidModelPacks.get("missing:maid") == fallback, "missing model falls back to upstream default");
        EntityMaid maid = new EntityMaid(mc.theWorld);
        require(
            maid.getSkinId()
                .equals(MaidSkins.DEFAULT),
            "new maid uses Reimu");
        require(
            ItemGarageKit.getMaidData(null)
                .getString("MaidSkin")
                .equals(MaidSkins.DEFAULT),
            "empty garage kit uses Reimu");
        for (String id : OLD_IDS) {
            String canonical = "geckolib:" + id;
            require(
                MaidSkins.resolve(id)
                    .equals(canonical),
                "legacy ID resolves " + id);
            require(
                !MaidModelPacks.ids()
                    .contains(id),
                "legacy ID is not selectable " + id);
            require(MaidModelPacks.exists(id) && MaidModelPacks.exists(canonical), "legacy model available " + id);
            require(MaidModelPacks.get(id) == MaidModelPacks.get(canonical), "one model entry for alias " + id);
            require(
                MaidModelPacks.get(id)
                    .id()
                    .equals(canonical),
                "alias uses real pack model " + id);
            maid.setSkinId(id);
            require(
                maid.getSkinId()
                    .equals(canonical),
                "setter migrates old ID " + id);
            NBTTagCompound oldData = new NBTTagCompound();
            maid.writeEntityToNBT(oldData);
            oldData.setString("MaidSkin", id);
            EntityMaid restored = new EntityMaid(mc.theWorld);
            restored.readEntityFromNBT(oldData);
            require(
                restored.getSkinId()
                    .equals(canonical),
                "old entity NBT migrates " + id);
            NBTTagCompound saved = new NBTTagCompound();
            restored.writeEntityToNBT(saved);
            require(
                saved.getString("MaidSkin")
                    .equals(canonical),
                "resaved NBT uses canonical ID " + id);
            require(
                TouhouLittleMaid.PROXY.garageKitModelName(id)
                    .equals(MaidModelPacks.getDisplayName(canonical)),
                "legacy garage kit resolves pack name " + id);
        }
        maid.setSkinId("external:maid");
        require(
            maid.getSkinId()
                .equals("external:maid"),
            "missing external ID retained for later installation");
        TileEntityModelSwitcher switcher = new TileEntityModelSwitcher() {

            @Override
            public EntityMaid findMaid() {
                return maid;
            }
        };
        switcher.applyPreset(false);
        switcher.applyPreset(true);
        require(
            maid.getSkinId()
                .equals("external:maid"),
            "empty switcher does not cycle built-in models");

        boolean originalCache = GeneralConfig.enableModelIconCache;
        try {
            GeneralConfig.enableModelIconCache = true;
            mc.displayGuiScreen(new GuiMaidSkin(mc.theWorld, maid::getSkinId, entry -> {}, () -> {}));
            MaidThumbnailCache.clear();
            renderModel(mc, maid, MaidSkins.DEFAULT);
            for (String id : OLD_IDS) renderModel(mc, maid, "geckolib:" + id);
            EntityChair chair = new EntityChair(mc.theWorld);
            chair.applyModelData(cushion.itemData());
            MaidThumbnailCache.prepareChairs(List.of(cushion), chair);
            saveThumbnail(mc, "chair:" + cushion.getModelId(), "chair_cushion");
        } finally {
            MaidThumbnailCache.clear();
            GeneralConfig.enableModelIconCache = originalCache;
            mc.displayGuiScreen(null);
        }
        long revision = MaidModelPacks.revision();
        mc.refreshResources();
        require(MaidModelPacks.revision() == revision + 1, "normal resource refresh reloads model catalogue");
        require(
            MaidModelPacks.ids()
                .size() == 254,
            "reload keeps upstream catalogue without duplicate built-ins");
        require(
            ChairModelLoader.getAllInfos()
                .size() == 63
                && ChairModelLoader.packs()
                    .size() == 3,
            "reload keeps upstream chair catalogue without duplicate built-ins");
        require(
            MaidModelPacks.get("missing:maid")
                .id()
                .equals(MaidSkins.DEFAULT),
            "Reimu fallback survives reload");
    }

    private void renderModel(Minecraft mc, EntityMaid maid, String id) throws Exception {
        MaidModelEntry entry = MaidModelPacks.get(id);
        require(
            entry != null && entry.id()
                .equals(id),
            "selected model resolves " + id);
        require(
            GeckoLibCache.getInstance()
                .getGeoModels()
                .containsKey(entry.model()),
            "geometry loaded " + id);
        require(entry.hasCustomTexture(), "selected model uses pack texture " + id);
        maid.setSkinId(id);
        MaidAnimatable animation = maid.getAnimatable();
        AnimationEvent<MaidAnimatable> event = new AnimationEvent<>(animation, 0, 0, 0, false, List.of());
        animation.setCustomAnimations(new AnimationContext<>(maid, animation, event, new EntityModelData()), event);
        require(animation.getCurrentModel() != null, "real animation model instantiated " + id);
        MaidThumbnailCache.prepare(List.of(entry), maid);
        saveThumbnail(mc, "maid:" + id, id.replace(':', '_'));
    }

    private void saveThumbnail(Minecraft mc, String key, String filename) throws Exception {
        Field cache = MaidThumbnailCache.class.getDeclaredField("TEXTURES");
        cache.setAccessible(true);
        Object icon = ((Map<?, ?>) cache.get(null)).get(key);
        require(icon != null, "GPU thumbnail rendered " + key);
        Method texture = icon.getClass()
            .getDeclaredMethod("texture");
        texture.setAccessible(true);
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, (Integer) texture.invoke(icon));
            int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            int visible = 0;
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int index = (y * width + x) * 4;
                int a = pixels.get(index + 3) & 255;
                if (a > 0) visible++;
                int rgb = a << 24 | (pixels.get(index) & 255) << 16
                    | (pixels.get(index + 1) & 255) << 8
                    | pixels.get(index + 2) & 255;
                image.setRGB(x, height - 1 - y, rgb);
            }
            Path path = mc.mcDataDir.toPath()
                .resolve("model-thumbnails")
                .resolve(filename + ".png");
            Files.createDirectories(path.getParent());
            ImageIO.write(image, "png", path.toFile());
            System.out.println(
                "MAID_MODEL_PARITY_THUMBNAIL key=" + key
                    + " visiblePixels="
                    + visible
                    + " dimensions="
                    + width
                    + "x"
                    + height);
            require(visible > 10, "thumbnail has visible model pixels " + key);
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        }
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        this.checks++;
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            mc.loadWorld(null);
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result + "\n",
                StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            mc.shutdown();
        }
    }
}
