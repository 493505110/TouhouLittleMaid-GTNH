// MIT. Real client asset-loading and user-facing item/animation regression; never part of the production JAR.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.Language;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionManager;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_client_parity_smoke",
    name = "Maid client parity smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidClientParitySmoke {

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
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            if (this.ticks == 40) {
                mc.launchIntegratedServer(
                    "ClientParity-" + System.currentTimeMillis(),
                    "Client parity",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            require(this.ticks < 12000, "native client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            verifyPotionConditions(mc);
            verifyModelScales();
            verifyGarageKitNames(mc);
            System.out.println(
                "MAID_CLIENT_PARITY_PASS checks=" + this.checks
                    + " potion=drink/splash/main/offhand scale=0.2..2 itemScale=10 names=en/zh/literal/unknown/entity/common");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_CLIENT_PARITY_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verifyPotionConditions(Minecraft mc) {
        EntityMaid maid = new EntityMaid(mc.theWorld);
        ResourceLocation animations = new ResourceLocation("client_parity", "potion_conditions");
        String[] names = { "hold_mainhand:throwable_potion", "hold_offhand:throwable_potion", "swing:throwable_potion",
            "swing_offhand:throwable_potion", "use_mainhand:drink", "use_offhand:drink" };
        try {
            for (String name : names) ConditionManager.addTest(animations, name);
            for (int metadata : new int[] { 0, 8193, 16384, 16385 }) {
                ItemStack potion = new ItemStack(Items.potionitem, 1, metadata);
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.MAIN_HAND, potion);
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.OFF_HAND, potion.copy());
                boolean splash = (metadata & 16384) != 0;
                require(
                    ConditionManager.getHoldMainhand(animations)
                        .doTest(maid)
                        .equals(splash ? "hold_mainhand:throwable_potion" : ""),
                    "mainhand hold metadata=" + metadata);
                require(
                    ConditionManager.getHoldOffhand(animations)
                        .doTest(maid)
                        .equals(splash ? "hold_offhand:throwable_potion" : ""),
                    "offhand hold metadata=" + metadata);
                require(
                    ConditionManager.getSwingMainhand(animations)
                        .doTest(maid)
                        .equals(splash ? "swing:throwable_potion" : ""),
                    "mainhand swing metadata=" + metadata);
                require(
                    ConditionManager.getSwingOffhand(animations)
                        .doTest(maid)
                        .equals(splash ? "swing_offhand:throwable_potion" : ""),
                    "offhand swing metadata=" + metadata);
                if (!splash) {
                    require(
                        ConditionManager.getUseMainhand(animations)
                            .doTest(maid)
                            .equals("use_mainhand:drink"),
                        "mainhand drinking retained metadata=" + metadata);
                    require(
                        ConditionManager.getUseOffhand(animations)
                            .doTest(maid)
                            .equals("use_offhand:drink"),
                        "offhand drinking retained metadata=" + metadata);
                }
            }
        } finally {
            ConditionManager.HOLD_MAINHAND.remove(animations);
            ConditionManager.HOLD_OFFHAND.remove(animations);
            ConditionManager.SWING_MAINHAND.remove(animations);
            ConditionManager.SWING_OFFHAND.remove(animations);
            ConditionManager.USE_MAINHAND.remove(animations);
            ConditionManager.USE_OFFHAND.remove(animations);
            ConditionManager.ARMOR.remove(animations);
            ConditionManager.VEHICLE.remove(animations);
            ConditionManager.PASSENGER.remove(animations);
            ConditionManager.CHAIR.remove(animations);
        }
    }

    private void verifyModelScales() {
        String[] ids = { "negative", "zero", "small", "large", "normal" };
        float[] expected = { 0.2F, 0.2F, 0.2F, 2.0F, 0.65F };
        for (int i = 0; i < ids.length; i++) {
            String id = "client_parity:" + ids[i];
            require(MaidModelPacks.exists(id), "actual model fixture loaded " + id);
            MaidModelEntry entry = MaidModelPacks.get(id);
            require(
                entry.id()
                    .equals(id),
                "model lookup did not fall back " + id);
            require(entry.entityScale() == expected[i], "loaded entity scale " + id + "=" + entry.entityScale());
            require(entry.itemScale() == 10.0F, "loaded item scale remains independent " + id);
        }
    }

    private void verifyGarageKitNames(Minecraft mc) {
        Language original = mc.getLanguageManager()
            .getCurrentLanguage();
        try {
            for (String locale : new String[] { "en_US", "zh_CN" }) {
                Language selected = mc.getLanguageManager()
                    .getLanguages()
                    .stream()
                    .filter(
                        language -> language.getLanguageCode()
                            .equals(locale))
                    .findFirst()
                    .orElseThrow();
                mc.getLanguageManager()
                    .setCurrentLanguage(selected);
                mc.getLanguageManager()
                    .onResourceManagerReload(mc.getResourceManager());
                String prefix = StatCollector.translateToLocal("block.touhou_little_maid.garage_kit.prefix");
                String expected = "zh_CN".equals(locale) ? "同步测试女仆" : "Parity localized maid";
                ItemStack localized = ItemGarageKit.createStack("client_parity:small");
                require(
                    localized.getDisplayName()
                        .equals(prefix + expected),
                    "garage kit resolves external model language " + locale);
                require(
                    localized.getTooltip(mc.thePlayer, false)
                        .get(0)
                        .toString()
                        .contains(expected),
                    "native item tooltip contains model name " + locale);
                require(
                    ItemGarageKit.createStack("client_parity:normal")
                        .getDisplayName()
                        .equals(prefix + "Parity literal"),
                    "literal external model name " + locale);
                require(
                    ItemGarageKit.createStack("client_parity:missing")
                        .getDisplayName()
                        .equals(prefix + "client_parity:missing"),
                    "unknown model retains identifier " + locale);
                String builtin = StatCollector.translateToLocal("skin.touhou_little_maid." + MaidSkins.DEFAULT);
                require(
                    ItemGarageKit.createStack(MaidSkins.DEFAULT)
                        .getDisplayName()
                        .equals(prefix + builtin),
                    "builtin model retains translated name " + locale);
                ItemStack entity = new ItemStack(ModBlocks.GARAGE_KIT);
                NBTTagCompound tag = new NBTTagCompound();
                NBTTagCompound data = new NBTTagCompound();
                data.setString("id", "Pig");
                tag.setTag("EntityInfo", data);
                entity.setTagCompound(tag);
                require(
                    entity.getDisplayName()
                        .equals(prefix + StatCollector.translateToLocal("entity.Pig.name")),
                    "ordinary entity garage kit name retained " + locale);
                data.setString("id", "ParityUnknownEntity");
                require(
                    entity.getDisplayName()
                        .equals(prefix + "ParityUnknownEntity"),
                    "unknown entity identifier retained " + locale);
            }
            CommonProxy common = new CommonProxy();
            require(
                common.garageKitModelName("client_parity:missing")
                    .equals("client_parity:missing"),
                "common proxy preserves unknown identifier");
            require(TouhouLittleMaid.PROXY != common, "test did not replace active client proxy");
        } finally {
            if (original != null) mc.getLanguageManager()
                .setCurrentLanguage(original);
            mc.getLanguageManager()
                .onResourceManagerReload(mc.getResourceManager());
        }
    }

    private void require(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
        this.checks++;
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            // Wait for the integrated server to save before the JVM's shutdown hook can race it.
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
