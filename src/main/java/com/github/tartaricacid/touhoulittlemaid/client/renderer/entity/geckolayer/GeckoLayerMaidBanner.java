package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer;

import java.lang.reflect.Method;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

import cpw.mods.fml.common.Loader;

/** PORT: upstream GeckoLayerMaidBanner — use Et Futurum's composed 1.7.10 banner texture. */
public final class GeckoLayerMaidBanner {

    private static final ResourceLocation MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/bedrock/entity/maid_banner.json");
    private static final ResourceLocation POLE_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/bedrock/entity/maid_banner.png");
    private static final Set<String> CLOTH_BONE = Set.of("banner");

    private GeckoLayerMaidBanner() {}

    public static boolean isBanner(ItemStack stack) {
        Access access = EtFuturum.ACCESS;
        return access != null && access.itemType.isInstance(stack.getItem());
    }

    public static boolean render(ItemStack stack) {
        GeoModel model = StaticGeoModelLoader.get(MODEL);
        ResourceLocation canvas = EtFuturum.ACCESS.getCanvas(stack);
        if (model == null || canvas == null) {
            return false;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.0F, 0.75F, 0.3F);
            GL11.glScalef(0.65F, -0.65F, -0.65F);
            GL11.glRotatef(180.0F, 0.0F, -1.0F, 0.0F);
            GL11.glRotatef(5.0F, -1.0F, 0.0F, 0.0F);
            // Convert the static Gecko mesh to the upstream ModelPart coordinate system.
            GL11.glTranslatef(0.0F, 1.5F, 0.0F);
            GL11.glScalef(-1.0F, -1.0F, 1.0F);
            StaticGeoModelRenderer.render(model, POLE_TEXTURE, CLOTH_BONE);
            StaticGeoModelRenderer.renderBone(model, "banner", canvas);
        } finally {
            GL11.glPopMatrix();
        }
        return true;
    }

    private static final class EtFuturum {

        private static final Access ACCESS = resolve();

        private static Access resolve() {
            if (!Loader.isModLoaded("etfuturum")) {
                return null;
            }
            try {
                Class<?> item = Class.forName("ganymedes01.etfuturum.blocks.itemblocks.ItemBlockBanner");
                Class<?> tile = Class.forName("ganymedes01.etfuturum.tileentities.TileEntityBanner");
                Class<?> renderer = Class
                    .forName("ganymedes01.etfuturum.client.renderer.tileentity.TileEntityBannerRenderer");
                // Share Et Futurum's pattern compositing, texture cache, and reload handling.
                Method getTexture = renderer.getDeclaredMethod("getTexture", tile);
                getTexture.setAccessible(true);
                return new Access(
                    item,
                    tile.getConstructor()
                        .newInstance(),
                    renderer.getConstructor()
                        .newInstance(),
                    tile.getMethod("setItemValues", ItemStack.class),
                    getTexture);
            } catch (ReflectiveOperationException | LinkageError exception) {
                TouhouLittleMaid.LOGGER.debug("Et Futurum banner textures are unavailable", exception);
                return null;
            }
        }
    }

    private record Access(Class<?> itemType, Object tile, Object renderer, Method setItemValues, Method getTexture) {

        private ResourceLocation getCanvas(ItemStack stack) {
            try {
                this.setItemValues.invoke(this.tile, stack);
                return (ResourceLocation) this.getTexture.invoke(this.renderer, this.tile);
            } catch (ReflectiveOperationException exception) {
                TouhouLittleMaid.LOGGER.debug("Failed to compose maid banner texture", exception);
                return null;
            }
        }
    }
}
