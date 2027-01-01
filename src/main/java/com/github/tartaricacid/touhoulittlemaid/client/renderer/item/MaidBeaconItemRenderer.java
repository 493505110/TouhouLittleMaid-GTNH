package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;

import com.gtnewhorizon.gtnhlib.client.model.ModelISBRH;

// PORT: upstream models/item/maid_beacon.json — use the vanilla item icon in GUI and frames.
public class MaidBeaconItemRenderer extends ModelISBRH {

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return switch (type) {
            case EQUIPPED, EQUIPPED_FIRST_PERSON -> true;
            case ENTITY -> !RenderItem.renderInFrame;
            default -> false;
        };
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
        super.renderItem(type, item, data);
    }
}
