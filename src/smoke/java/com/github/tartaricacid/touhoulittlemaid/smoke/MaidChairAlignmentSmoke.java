// MIT. Native item naming and creative inventory search acceptance.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.resources.Language;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.google.gson.JsonParser;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_chair_alignment_smoke",
    name = "Chair alignment acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidChairAlignmentSmoke {

    private int ticks;
    private int readyTicks;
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
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "ChairAlignment-" + System.currentTimeMillis(),
                "Chair alignment",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null || ++this.readyTicks < 20) return;
            names(mc);
            System.out.println("MAID_CHAIR_ALIGNMENT_PASS checks=" + this.checks + " names=true creativeSearch=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_CHAIR_ALIGNMENT_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void names(Minecraft mc) throws Exception {
        require(
            new CommonProxy().chairModelName(ItemChair.DEFAULT_MODEL_ID)
                .isEmpty(),
            "common proxy keeps ordinary item name");
        mc.gameSettings.advancedItemTooltips = false;
        for (String language : List.of("en_US", "zh_CN")) {
            mc.gameSettings.language = language;
            mc.getLanguageManager()
                .setCurrentLanguage(new Language(language, "fixture", language, false));
            mc.refreshResources();
            require(
                ChairModelLoader.getAllInfos()
                    .containsKey("touhou_little_maid:class_desk"),
                "bundled chair metadata loaded " + language);
            for (String id : List
                .of("touhou_little_maid:cushion", "touhou_little_maid:class_desk", "touhou_little_maid:kotatsu")) {
                ItemStack stack = chair(id);
                String before = stack.getTagCompound()
                    .toString();
                String model = ChairModelLoader.getInfo(id)
                    .displayName();
                String expected = StatCollector
                    .translateToLocalFormatted("item.touhou_little_maid.chair.prefix", model);
                require(
                    stack.getDisplayName()
                        .equals(expected),
                    "prefix and localized model name " + language + " " + id);
                require(
                    stack.getTooltip(mc.thePlayer, false)
                        .get(0)
                        .contains(model),
                    "ordinary native tooltip has model name " + id);
                require(
                    stack.getTagCompound()
                        .toString()
                        .equals(before),
                    "name lookup leaves item NBT intact " + id);
                search(mc, model, id);
                ItemStack named = stack.copy()
                    .setStackDisplayName("AUD51 custom name");
                require(
                    named.getDisplayName()
                        .equals("AUD51 custom name"),
                    "anvil name overrides model name " + id);
            }
            ItemStack absent = chair("audit51:missing");
            require(
                absent.getDisplayName()
                    .equals(StatCollector.translateToLocal("item.touhou_little_maid.chair.name")),
                "missing model uses ordinary item name " + language);
            require(
                new ItemStack(ModItems.CHAIR).getDisplayName()
                    .contains(
                        ChairModelLoader.getInfo(ItemChair.DEFAULT_MODEL_ID)
                            .displayName()),
                "plain chair uses default metadata " + language);
            ChairModelLoader.loadPack(
                new JsonParser().parse(
                    "{\"model_list\":[{\"model_id\":\"audit51:literal\",\"name\":\"AUD51 literal chair\",\"model\":\"touhou_little_maid:models/entity/cushion.json\",\"texture\":\"touhou_little_maid:textures/entity/cushion.png\",\"animation\":[]}]}")
                    .getAsJsonObject(),
                "audit51",
                location -> {
                    try (var input = mc.getResourceManager()
                        .getResource(location)
                        .getInputStream()) {
                        return input.readAllBytes();
                    }
                });
            require(
                chair("audit51:literal").getDisplayName()
                    .endsWith("AUD51 literal chair"),
                "literal external metadata name " + language);
            search(mc, "AUD51 literal", "audit51:literal");
            System.out.println("MAID_CHAIR_NAME_LANGUAGE_PASS " + language);
        }
    }

    private void search(Minecraft mc, String term, String id) throws Exception {
        GuiContainerCreative screen = new GuiContainerCreative(mc.thePlayer);
        mc.displayGuiScreen(screen);
        Method select = GuiContainerCreative.class.getDeclaredMethod("setCurrentCreativeTab", CreativeTabs.class);
        select.setAccessible(true);
        select.invoke(screen, CreativeTabs.tabAllSearch);
        Field field = GuiContainerCreative.class.getDeclaredField("searchField");
        field.setAccessible(true);
        ((GuiTextField) field.get(screen)).setText(term);
        Method update = GuiContainerCreative.class.getDeclaredMethod("updateCreativeSearch");
        update.setAccessible(true);
        update.invoke(screen);
        Field items = screen.inventorySlots.getClass()
            .getDeclaredField("itemList");
        items.setAccessible(true);
        List<?> results = (List<?>) items.get(screen.inventorySlots);
        System.out.println(
            "MAID_CHAIR_SEARCH_DIAGNOSTIC term=" + term
                + " results="
                + results.size()
                + " creative="
                + mc.playerController.isInCreativeMode()
                + " tooltip="
                + chair(id).getTooltip(mc.thePlayer, false)
                + " chairs="
                + results.stream()
                    .filter(value -> value instanceof ItemStack stack && stack.getItem() == ModItems.CHAIR)
                    .toList());
        require(
            results.stream()
                .anyMatch(
                    value -> value instanceof ItemStack stack && stack.getItem() == ModItems.CHAIR
                        && ItemChair.getData(stack)
                            .getModelId()
                            .equals(id)),
            "native creative tooltip search finds " + id + " by " + term);
        mc.displayGuiScreen(null);
    }

    private static ItemStack chair(String id) {
        return ItemChair.setData(new ItemStack(ModItems.CHAIR), new ItemChair.Data(id, 0, true, false));
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++this.checks;
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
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
