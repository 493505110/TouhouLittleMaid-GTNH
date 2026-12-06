package com.github.tartaricacid.touhoulittlemaid.client.renderer;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream TileEntityGarageKitRenderer/EntityCacheUtil -- static 1.7.10 entity previews, never spawned or ticked.
public final class GarageKitPreviewRenderer {

    private static final int CACHE_LIMIT = 64;
    private static final Map<NBTTagCompound, Entity> CACHE = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<String, EntityMaid> MAID_CACHE = new LinkedHashMap<>(16, 0.75F, true);
    private static World cachedWorld;

    private GarageKitPreviewRenderer() {}

    public static void render(NBTTagCompound data) {
        if (data.hasKey("MaidSkin", 8) || !data.hasKey("id", 8)) {
            renderMaid(data.getString("MaidSkin"));
            return;
        }
        World world = Minecraft.getMinecraft().theWorld;
        if (world == null) {
            return;
        }
        if (cachedWorld != world) {
            CACHE.clear();
            MAID_CACHE.clear();
            cachedWorld = world;
        }
        if (!CACHE.containsKey(data)) {
            Entity entity = EntityList.createEntityFromNBT((NBTTagCompound) data.copy(), world);
            if (entity != null) {
                entity.setPosition(0, 0, 0);
                entity.rotationYaw = entity.prevRotationYaw = 0;
                entity.rotationPitch = entity.prevRotationPitch = 0;
                entity.extinguish();
            }
            CACHE.put((NBTTagCompound) data.copy(), entity);
            if (CACHE.size() > CACHE_LIMIT) {
                CACHE.remove(
                    CACHE.keySet()
                        .iterator()
                        .next());
            }
        }
        Entity entity = CACHE.get(data);
        if (entity == null) {
            MaidPreviewRenderer.render("");
            return;
        }
        Render renderer = RenderManager.instance.getEntityRenderObject(entity);
        if (renderer == null) {
            return;
        }
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            // Keep large modded creatures inside the display; ordinary mobs retain the upstream half scale.
            float size = Math.max(entity.width, entity.height);
            float scale = size > 2.0F ? 2.0F / size : 1.0F;
            GL11.glScalef(scale, scale, scale);
            GL11.glColor4f(1, 1, 1, 1);
            // Bypass RenderManager's shadow/fire/debug-box pass for display-only entities.
            renderer.doRender(entity, 0, 0, 0, 0, 0);
        } catch (RuntimeException exception) {
            CACHE.put((NBTTagCompound) data.copy(), null);
            TouhouLittleMaid.LOGGER.warn("Unable to render garage kit entity: " + data.getString("id"), exception);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void renderMaid(String id) {
        World world = Minecraft.getMinecraft().theWorld;
        if (world == null) {
            MaidPreviewRenderer.render(id);
            return;
        }
        if (cachedWorld != world) {
            CACHE.clear();
            MAID_CACHE.clear();
            cachedWorld = world;
        }
        EntityMaid maid = MAID_CACHE.computeIfAbsent(id, key -> new EntityMaid(world));
        maid.setSkinId(id);
        maid.setPosition(0, 0, 0);
        maid.ticksExisted = 0;
        maid.rotationYaw = maid.prevRotationYaw = 0;
        maid.rotationYawHead = maid.prevRotationYawHead = 0;
        maid.rotationPitch = maid.prevRotationPitch = 0;

        RenderManager manager = RenderManager.instance;
        // The creative inventory can render its tab icons before RenderGlobal has
        // cached the active world render state for the first frame.
        if (manager.renderEngine == null) {
            manager.renderEngine = Minecraft.getMinecraft()
                .getTextureManager();
        }
        Render renderer = manager.getEntityRenderObject(maid);
        if (renderer == null) {
            MaidPreviewRenderer.render(id);
            return;
        }
        renderer.setRenderManager(manager);
        MaidModelEntry entry = MaidModelPacks.get(id);
        if (entry == null) {
            return;
        }
        float scale = entry.itemScale();
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glScalef(scale, scale, scale);
            // Direct rendering applies model-pack visibility animations without the entity fire/shadow pass.
            renderer.doRender(maid, 0, 0, 0, 0, 0);
        } catch (RuntimeException exception) {
            TouhouLittleMaid.LOGGER.warn("Unable to render garage kit maid: " + id, exception);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
        if (MAID_CACHE.size() > CACHE_LIMIT) {
            MAID_CACHE.remove(
                MAID_CACHE.keySet()
                    .iterator()
                    .next());
        }
    }
}
