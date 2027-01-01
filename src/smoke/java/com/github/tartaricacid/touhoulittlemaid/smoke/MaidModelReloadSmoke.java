// MIT. Real resource-manager reload regression; fixtures are generated from scratch in the isolated run directory.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.animation.ChairAnimatable;
import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionManager;
import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiChair;
import com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache.MaidThumbnailCache;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidSoundResourcePack;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidModelDetails;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_model_reload_smoke",
    name = "Maid model reload smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidModelReloadSmoke {

    private int ticks;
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
            if (this.ticks == 40) mc.launchIntegratedServer(
                "ModelReload-" + System.currentTimeMillis(),
                "Model reload",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.ticks > 12000) throw new AssertionError("client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            boolean originalCache = GeneralConfig.enableModelIconCache;
            try {
                GeneralConfig.enableModelIconCache = true;
                verify(mc);
            } finally {
                GeneralConfig.enableModelIconCache = originalCache;
            }
            System.out.println(
                "MAID_MODEL_RELOAD_PASS checks=" + this.checks
                    + " folder=true zip=true metadata=true geometry=true animation=true conditions=true textures=true"
                    + " existingEntities=true openBrowser=true chairDetails=true removal=true repeated=true soundReload=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_MODEL_RELOAD_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verify(Minecraft mc) throws Exception {
        Path directory = MaidModelPacks.packDirectory();
        Path folder = directory.resolve("reload-smoke-folder");
        Path zip = directory.resolve("reload-smoke.zip");
        int baseTextures = ((java.util.Set<?>) field(MaidModelPacks.class, null, "TEXTURES")).size();
        long revision = MaidModelPacks.revision();
        long soundRevision = MaidSoundResourcePack.revision();
        ResourceLocation external = new ResourceLocation("reload_smoke", "external");
        ConditionManager.addTest(external, "hold_mainhand$minecraft:iron_sword");
        Object externalCondition = ConditionManager.getHoldMainhand(external);
        writeFolder(folder, fixture("reload_folder", 1));
        writeZip(zip, fixture("reload_zip", 1));
        mc.refreshResources(); // The production path used by F3+T, including vanilla texture and sound listeners.
        require(MaidModelPacks.revision() == revision + 1, "one complete model reload per resource refresh");
        require(MaidSoundResourcePack.revision() > soundRevision, "existing voice-resource reload remains active");
        require(
            ConditionManager.getHoldMainhand(external) == externalCondition,
            "unowned extension condition preserved");
        for (String domain : List.of("reload_folder", "reload_zip")) {
            require(MaidModelPacks.exists(domain + ":maid"), "new maid pack appears " + domain);
            require(
                ChairModelLoader.getAllInfos()
                    .containsKey(domain + ":chair"),
                "new chair pack appears " + domain);
        }
        MaidModelEntry oldEntry = MaidModelPacks.get("reload_folder:maid");
        require(
            MaidModelPacks.getDisplayName(oldEntry.id())
                .equals("Reload name 1"),
            "pack language loaded");
        require(textureColor(oldEntry.textureGlId()) == 0xff0000, "initial folder texture pixels");
        require(
            textureColor(
                MaidModelPacks.get("reload_zip:maid")
                    .textureGlId())
                == 0xff0000,
            "initial ZIP texture pixels");

        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.setSkinId(oldEntry.id());
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        MaidAnimatable animation = maid.getAnimatable();
        animate(animation, maid);
        Object oldGeometry = animation.getCurrentModel();
        Object oldClip = animation.getAnimation("parallel0");
        require(
            ConditionManager.getHoldMainhand(oldEntry.animation())
                .doTest(maid)
                .equals("hold_mainhand$minecraft:iron_sword"),
            "initial conditional clip active");
        EntityChair chair = new EntityChair(mc.theWorld);
        ChairModelLoader.Info oldChair = ChairModelLoader.getInfo("reload_folder:chair");
        chair.applyModelData(oldChair.itemData());
        ChairAnimatable chairAnimation = chair.getAnimatable(oldChair.getTexture());
        chairAnimation.pose(0);
        Object oldChairGeometry = chairAnimation.getCurrentModel();
        Object oldChairClip = chairAnimation.getAnimation("parallel0");

        GuiMaidSkin browser = new GuiMaidSkin(mc.theWorld, maid::getSkinId, entry -> {}, () -> {});
        mc.displayGuiScreen(browser);
        MaidThumbnailCache.prepare(List.of(oldEntry), maid);
        require(
            !((Map<?, ?>) field(MaidThumbnailCache.class, null, "TEXTURES")).isEmpty(),
            "real GPU thumbnail exists before the reload");
        GuiMaidModelDetails details = new GuiMaidModelDetails(browser, mc.theWorld, oldEntry);
        mc.displayGuiScreen(details);
        GuiChair chairGui = new GuiChair(chair);
        mc.displayGuiScreen(chairGui);
        setField(chairGui, "detail", oldChair);

        writeFolder(folder, fixture("reload_folder", 2));
        writeZip(zip, fixture("reload_zip", 2));
        mc.refreshResources();
        MaidModelEntry changed = MaidModelPacks.get(oldEntry.id());
        require(changed != oldEntry && changed.entityScale() == 1.2F, "manifest replaced in memory");
        require(
            MaidModelPacks.getDisplayName(changed.id())
                .equals("Reload name 2"),
            "changed pack language visible");
        for (String domain : List.of("reload_folder", "reload_zip")) {
            MaidModelEntry entry = MaidModelPacks.get(domain + ":maid");
            require(textureColor(entry.textureGlId()) == 0x00ff00, "changed texture pixels " + domain);
            require(
                new AnimatedGeoModel(
                    GeckoLibCache.getInstance()
                        .getGeoModels()
                        .get(entry.model())).bones()
                            .containsKey("ReloadAdded"),
                "changed geometry " + domain);
            require(
                GeckoLibCache.getInstance()
                    .getAnimations()
                    .get(entry.animation())
                    .getAnimation("reload_new") != null,
                "changed animation file " + domain);
        }
        maid.ticksExisted += 4;
        animate(animation, maid);
        require(
            animation.getCurrentModel() != oldGeometry && animation.getCurrentModel()
                .bones()
                .containsKey("ReloadAdded"),
            "existing maid rebuilds its animated bones");
        require(animation.getAnimation("parallel0") != oldClip, "existing maid resolves new clips");
        require(
            !ConditionManager.getHoldMainhand(changed.animation())
                .doTest(maid)
                .equals("hold_mainhand$minecraft:iron_sword"),
            "deleted conditional clip is no longer matched");
        chair.ticksExisted += 4;
        chairAnimation.pose(0);
        require(chairAnimation.getCurrentModel() != oldChairGeometry, "existing chair rebuilds its animated bones");
        require(chairAnimation.getAnimation("parallel0") != oldChairClip, "existing chair resolves new clips");
        browser.updateScreen();
        @SuppressWarnings("unchecked")
        List<MaidModelPack> browserPacks = (List<MaidModelPack>) field(GuiMaidSkin.class, browser, "packs");
        require(
            browserPacks.stream()
                .flatMap(
                    pack -> pack.models()
                        .stream())
                .anyMatch(entry -> entry == changed),
            "already-open browser drops old entries");
        details.updateScreen();
        require(field(GuiMaidModelDetails.class, details, "entry") == changed, "maid detail replaces old metadata");
        chairGui.updateScreen();
        require(
            field(GuiChair.class, chairGui, "detail") == ChairModelLoader.getInfo("reload_folder:chair"),
            "already-open chair detail replaces old metadata");
        require(
            ((Map<?, ?>) field(MaidThumbnailCache.class, null, "TEXTURES")).isEmpty(),
            "thumbnail GPU cache invalidated");
        int loadedTextures = ((java.util.Set<?>) field(MaidModelPacks.class, null, "TEXTURES")).size();
        mc.refreshResources();
        require(
            ((java.util.Set<?>) field(MaidModelPacks.class, null, "TEXTURES")).size() == loadedTextures,
            "repeated reload does not accumulate owned GL textures");
        require(
            MaidModelPacks.packs()
                .stream()
                .filter(
                    pack -> pack.source()
                        .equals("reload-smoke-folder/reload_folder"))
                .count() == 1,
            "repeated reload does not duplicate pack rows");

        ResourceLocation removedChairTexture = ChairModelLoader.getInfo("reload_zip:chair")
            .getTexture();
        // Only delete fixtures beneath the isolated run directory's known model-pack directory.
        require(
            folder.toAbsolutePath()
                .normalize()
                .startsWith(
                    mc.mcDataDir.toPath()
                        .toAbsolutePath()
                        .normalize()),
            "fixture cleanup remains inside the run directory");
        try (var files = Files.walk(folder)) {
            for (Path path : files.sorted(Comparator.reverseOrder())
                .toList()) Files.delete(path);
        }
        Files.delete(zip);
        mc.displayGuiScreen(details);
        mc.refreshResources();
        for (String domain : List.of("reload_folder", "reload_zip")) {
            ResourceLocation id = new ResourceLocation(domain, "maid");
            require(!MaidModelPacks.exists(id.toString()), "deleted maid pack removed " + domain);
            require(
                !ChairModelLoader.getAllInfos()
                    .containsKey(domain + ":chair"),
                "deleted chair pack removed " + domain);
            require(
                !GeckoLibCache.getInstance()
                    .getGeoModels()
                    .containsKey(id),
                "deleted geometry released " + domain);
            require(
                !GeckoLibCache.getInstance()
                    .getAnimations()
                    .containsKey(id),
                "deleted animation released " + domain);
            require(ConditionManager.getHoldMainhand(id) == null, "deleted conditions released " + domain);
        }
        require(
            mc.getTextureManager()
                .getTexture(removedChairTexture) == null,
            "deleted chair texture object removed");
        require(
            ((java.util.Set<?>) field(MaidModelPacks.class, null, "TEXTURES")).size() == baseTextures,
            "fixture textures and icons released on removal");
        require(
            ConditionManager.getHoldMainhand(external) == externalCondition,
            "extension conditions survive repeated updates and removal");
        ConditionManager.remove(external);
        require(
            maid.getSkinId()
                .equals("reload_folder:maid")
                && animation.getRenderEntry()
                    .id()
                    .equals(MaidSkins.DEFAULT),
            "deleted model falls back without rewriting the saved selection");
        details.updateScreen();
        require(mc.currentScreen == browser, "deleted maid detail returns to the model browser");
        browser.updateScreen();
        chairGui.updateScreen();
        require(field(GuiChair.class, chairGui, "detail") == null, "removed chair detail returns to model list");
        mc.displayGuiScreen(null);
    }

    private static void animate(MaidAnimatable animation, EntityMaid maid) {
        AnimationEvent<MaidAnimatable> event = new AnimationEvent<>(animation, 0, 0, 0, false, List.of());
        animation.setCustomAnimations(new AnimationContext<>(maid, animation, event, new EntityModelData()), event);
    }

    private static int textureColor(int id) {
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
            ByteBuffer pixels = BufferUtils.createByteBuffer(16 * 16 * 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            return (pixels.get(0) & 255) << 16 | (pixels.get(1) & 255) << 8 | pixels.get(2) & 255;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        }
    }

    private static Map<String, byte[]> fixture(String domain, int generation) throws Exception {
        Map<String, byte[]> files = new LinkedHashMap<>();
        String root = "assets/" + domain + "/";
        String resource = domain + ":";
        String entry = "\"is_gecko\":true,\"model\":\"" + resource
            + "models/entity/shape.json\",\"texture\":\""
            + resource
            + "textures/entity/shape.png\",\"animation\":[\""
            + resource
            + "animations/shape.json\"],\"name\":\"{reload.name}\","
            + "\"render_entity_scale\":"
            + (generation == 1 ? "0.6" : "1.2");
        put(
            files,
            root + "maid_model.json",
            "{\"pack_name\":\"Reload fixture\",\"icon\":\"" + resource
                + "textures/entity/shape.png\",\"model_list\":[{\"model_id\":\""
                + resource
                + "maid\","
                + entry
                + "}]}");
        put(
            files,
            root + "maid_chair.json",
            "{\"pack_name\":\"Reload chair fixture\",\"model_list\":[{\"model_id\":\"" + resource
                + "chair\","
                + entry
                + "}]}");
        put(files, root + "lang/en_us.json", "{\"reload.name\":\"Reload name " + generation + "\"}");
        put(
            files,
            root + "models/entity/shape.json",
            "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":{"
                + "\"identifier\":\"geometry.reload\",\"texture_width\":16,\"texture_height\":16},\"bones\":[{\"name\":\"Head\","
                + "\"pivot\":[0,8,0],\"cubes\":[{\"origin\":[-2,8,-2],\"size\":[4,4,4],\"uv\":[0,0]}]}"
                + (generation == 1 ? "" : ",{\"name\":\"ReloadAdded\",\"parent\":\"Head\",\"pivot\":[0,8,0]}")
                + "]}]}");
        put(
            files,
            root + "animations/shape.json",
            "{\"format_version\":\"1.8.0\",\"animations\":{\"parallel0\":{\"loop\":true," + "\"animation_length\":"
                + generation
                + ",\"bones\":{\"Head\":{\"rotation\":[0,0,"
                + (generation * 15)
                + "]}}},\""
                + (generation == 1 ? "hold_mainhand$minecraft:iron_sword" : "reload_new")
                + "\":{\"loop\":true,\"bones\":{}}}}");
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 16; x++)
            for (int y = 0; y < 16; y++) image.setRGB(x, y, generation == 1 ? 0xffff0000 : 0xff00ff00);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        files.put(root + "textures/entity/shape.png", output.toByteArray());
        return files;
    }

    private static void put(Map<String, byte[]> files, String path, String text) {
        files.put(path, text.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeFolder(Path folder, Map<String, byte[]> files) throws Exception {
        for (var entry : files.entrySet()) {
            Path file = folder.resolve(entry.getKey());
            Files.createDirectories(file.getParent());
            Files.write(file, entry.getValue());
        }
    }

    private static void writeZip(Path path, Map<String, byte[]> files) throws Exception {
        Files.createDirectories(path.getParent());
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(path))) {
            for (var entry : files.entrySet()) {
                output.putNextEntry(new ZipEntry(entry.getKey()));
                output.write(entry.getValue());
                output.closeEntry();
            }
        }
    }

    private static Object field(Class<?> owner, Object value, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(value);
    }

    private static void setField(Object value, String name, Object content) throws Exception {
        Field field = value.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        field.set(value, content);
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
