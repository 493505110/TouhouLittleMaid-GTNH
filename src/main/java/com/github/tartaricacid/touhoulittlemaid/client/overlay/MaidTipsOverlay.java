package com.github.tartaricacid.touhoulittlemaid.client.overlay;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.config.MaidTipConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.VehicleManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemOwnerConversionTool;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream client/overlay/MaidTipsOverlay — draw after the 1.7.10 crosshair overlay.
@SideOnly(Side.CLIENT)
public final class MaidTipsOverlay {

    private static final String LANG = "overlay.touhou_little_maid.";
    private static final ResourceLocation ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_tips_icon.png");
    private static final Map<Item, Tip> TIPS = new LinkedHashMap<>();
    private static final List<SpecialTip> SPECIAL_TIPS = new ArrayList<>();

    static {
        addConfiguredTips(LANG + "compass.tips", MaidTipConfig.COMPASS, Items.compass);
        addConfiguredTips(LANG + "golden_apple.tips", MaidTipConfig.GOLDEN_APPLE, Items.golden_apple);
        addConfiguredTips(LANG + "potion.tips", MaidTipConfig.POTION, Items.potionitem);
        addConfiguredTips(LANG + "milk_bucket.tips", MaidTipConfig.MILK_BUCKET, Items.milk_bucket);
        addConfiguredTips(LANG + "glass_bottle.tips", MaidTipConfig.GLASS_BOTTLE, Items.glass_bottle);
        addConfiguredTips(LANG + "name_tag.tips", MaidTipConfig.NAME_TAG, Items.name_tag);
        addConfiguredTips(LANG + "lead.tips", MaidTipConfig.LEAD, Items.lead);
        addConfiguredTips(LANG + "saddle.tips", MaidTipConfig.SADDLE, Items.saddle);
    }

    private final RenderItem itemRenderer = new RenderItem();

    @SubscribeEvent
    public void render(RenderGameOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS || mc.gameSettings.thirdPersonView != 0
            || mc.thePlayer == null
            || mc.currentScreen != null
            || mc.objectMouseOver == null
            || !(mc.objectMouseOver.entityHit instanceof EntityMaid maid)) {
            return;
        }
        ItemStack held = mc.thePlayer.getHeldItem();
        String key = getTip(held, maid, mc.thePlayer);
        if (key == null) {
            return;
        }
        int x = event.resolution.getScaledWidth() / 2 + 32;
        int width = Math.min(120, Math.max(1, event.resolution.getScaledWidth() - x - 4));
        List<String> lines = mc.fontRenderer.listFormattedStringToWidth(I18n.format(key), width);
        int y = event.resolution.getScaledHeight() / 2 - 5 - lines.size() * 10;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT);
        try {
            RenderHelper.enableGUIStandardItemLighting();
            itemRenderer.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), held, x, y);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1, 1, 1, 1);
            mc.getTextureManager()
                .bindTexture(ICON);
            Gui.func_146110_a(x + 10, y - 4, 0, 0, 16, 16, 16, 16);
            y += 18;
            for (String line : lines) {
                mc.fontRenderer.drawStringWithShadow(line, x, y, 0xFFFFFF);
                y += 10;
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    public static void addTips(String translationKey, Item... items) {
        for (Item item : items) {
            TIPS.put(item, new Tip(translationKey, null));
        }
    }

    public static void addSpecialTips(String translationKey, TipCondition condition) {
        SPECIAL_TIPS.add(new SpecialTip(translationKey, condition));
    }

    private static void addConfiguredTips(String translationKey, MaidTipConfig config, Item... items) {
        for (Item item : items) {
            TIPS.put(item, new Tip(translationKey, config));
        }
    }

    private static String getTip(ItemStack held, EntityMaid maid, EntityPlayer player) {
        if (held == null || held.stackSize <= 0 || !maid.isEntityAlive() || sharesVehicle(maid, player)) {
            return null;
        }
        Item item = held.getItem();
        if (!maid.isOwnedBy(player)) {
            if (item instanceof ItemOwnerConversionTool) {
                return LANG + "ntr_item.tips";
            }
            return findSpecialTip(held, maid, player);
        }
        if (item instanceof ItemShears && MaidTipConfig.SHEARS.isEnabled()
            && !maid.getMaidBackpackId()
                .isEmpty()) {
            return LANG + "remove_backpack.tips";
        }
        Tip tip = TIPS.get(item);
        if (tip != null && (tip.config == null || tip.config.isEnabled())
            && !(item == Items.potionitem && ItemPotion.isSplash(held.getItemDamage()))) {
            return tip.translationKey;
        }
        return findSpecialTip(held, maid, player);
    }

    private static String findSpecialTip(ItemStack held, EntityMaid maid, EntityPlayer player) {
        for (SpecialTip tip : SPECIAL_TIPS) {
            if (tip.condition.test(held, maid, player)) {
                return tip.translationKey;
            }
        }
        return null;
    }

    private static boolean sharesVehicle(EntityMaid maid, EntityPlayer player) {
        Entity vehicle = player.ridingEntity;
        Entity maidVehicle = maid.ridingEntity;
        if (vehicle == null || maidVehicle == null) {
            return false;
        }
        if (maidVehicle == vehicle || maidVehicle instanceof EntityBroomSeat seat && seat.getBroom() == vehicle) {
            return true;
        }
        Entity boat = VehicleManager.INSTANCE.getVehicle(vehicle);
        return boat != null && boat == VehicleManager.INSTANCE.getVehicle(maidVehicle);
    }

    public interface TipCondition {

        boolean test(ItemStack held, EntityMaid maid, EntityPlayer player);
    }

    private record Tip(String translationKey, MaidTipConfig config) {}

    private record SpecialTip(String translationKey, TipCondition condition) {}
}
