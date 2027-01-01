package com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock.Cell;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock.Check;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock.DisplayBlock;
import com.google.gson.JsonObject;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

// MIT. PORT: Patchouli client/handler/MultiblockVisualizationHandler and PageMultiblock.
// Real 1.7.10 inventory meshes and read-only world inspection replace the modern render pipeline.
public final class MultiblockProjection {

    private static final String UI = "gui.touhou_little_maid.guide.projection.";
    private static final Map<ResourceLocation, BookMultiblock> REGISTRY = new HashMap<>();
    private static final RenderBlocks BLOCK_RENDERER = new RenderBlocks();
    private static final KeyBinding ROTATE = new KeyBinding(
        UI + "rotate",
        Keyboard.KEY_R,
        "key.categories.touhou_little_maid");
    private static final KeyBinding LAYER_UP = new KeyBinding(
        UI + "layer_up",
        Keyboard.KEY_PRIOR,
        "key.categories.touhou_little_maid");
    private static final KeyBinding LAYER_DOWN = new KeyBinding(
        UI + "layer_down",
        Keyboard.KEY_NEXT,
        "key.categories.touhou_little_maid");
    private static final KeyBinding CANCEL = new KeyBinding(
        UI + "cancel",
        Keyboard.KEY_DELETE,
        "key.categories.touhou_little_maid");
    private static boolean registered;
    private static BookMultiblock active;
    private static World world;
    private static String name = "";
    private static List<Cell> cells = List.of();
    private static int anchorX, anchorY, anchorZ, rotation, layer = -1, completeTicks;
    private static boolean anchored, hasTarget;
    private static Check check;

    private MultiblockProjection() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ClientRegistry.registerKeyBinding(ROTATE);
        ClientRegistry.registerKeyBinding(LAYER_UP);
        ClientRegistry.registerKeyBinding(LAYER_DOWN);
        ClientRegistry.registerKeyBinding(CANCEL);
        MultiblockProjection listener = new MultiblockProjection();
        MinecraftForge.EVENT_BUS.register(listener);
        FMLCommonHandler.instance()
            .bus()
            .register(listener);
    }

    public static void register(ResourceLocation id, BookMultiblock multiblock) {
        REGISTRY.put(Objects.requireNonNull(id), Objects.requireNonNull(multiblock));
    }

    public static BookMultiblock get(ResourceLocation id) {
        BookMultiblock model = REGISTRY.get(id);
        if (model != null) return model;
        return new ResourceLocation(TouhouLittleMaid.MOD_ID, "altar").equals(id) ? BookMultiblock.altar() : null;
    }

    public static BookMultiblock resolve(JsonObject page) {
        if (page.has("multiblock")) return BookMultiblock.fromJson(page.getAsJsonObject("multiblock"));
        if (!page.has("multiblock_id")) throw new IllegalArgumentException("Missing multiblock or multiblock_id");
        ResourceLocation id = new ResourceLocation(
            page.get("multiblock_id")
                .getAsString());
        BookMultiblock model = get(id);
        if (model != null) return model;
        throw new IllegalArgumentException("Unknown book multiblock: " + id);
    }

    public static void start(BookMultiblock multiblock, String title) {
        register();
        for (KeyBinding binding : List.of(ROTATE, LAYER_UP, LAYER_DOWN, CANCEL)) {
            while (binding.isPressed()) { /* Discard keys pressed before this projection began. */ }
        }
        Minecraft mc = Minecraft.getMinecraft();
        clear();
        if (mc.theWorld == null || mc.thePlayer == null) return;
        active = Objects.requireNonNull(multiblock);
        world = mc.theWorld;
        name = title == null ? "" : title;
        cells = active.cells(0);
        updateTarget(mc);
    }

    public static void clear() {
        active = null;
        world = null;
        name = "";
        cells = List.of();
        rotation = 0;
        layer = -1;
        anchored = false;
        hasTarget = false;
        check = null;
        completeTicks = 0;
    }

    public static boolean active() {
        return active != null;
    }

    public static boolean anchored() {
        return anchored;
    }

    public static int rotation() {
        return rotation;
    }

    public static int layer() {
        return layer;
    }

    public static Check status() {
        return check;
    }

    /** Anchor only changes the client overlay; it never places or replaces a block. */
    public static void anchorTo(int x, int y, int z, int quarterTurns) {
        if (active == null) return;
        anchorX = x;
        anchorY = y;
        anchorZ = z;
        rotation = active.symmetrical() ? 0 : Math.floorMod(quarterTurns, 4);
        cells = active.cells(rotation);
        anchored = true;
        hasTarget = true;
        completeTicks = 0;
        check = active.check(world, x, y, z, rotation);
    }

    public static boolean place() {
        Minecraft mc = Minecraft.getMinecraft();
        if (active == null || !validWorld(mc)) return false;
        updateTarget(mc);
        if (!hasTarget) return false;
        anchorTo(anchorX, anchorY, anchorZ, rotation);
        return true;
    }

    public static void rotate() {
        if (active != null && !active.symmetrical()) {
            rotation = (rotation + 1) % 4;
            cells = active.cells(rotation);
            completeTicks = 0;
        }
    }

    /** -1 shows all layers; otherwise the index is relative to the structure's lowest Y. */
    public static void setLayer(int value) {
        if (active != null) layer = Math.clamp(value, -1, active.sizeY() - 1);
    }

    @SubscribeEvent
    public void input(InputEvent.KeyInputEvent event) {
        if (active == null || Minecraft.getMinecraft().currentScreen != null) return;
        if (ROTATE.isPressed()) rotate();
        if (LAYER_UP.isPressed()) setLayer(layer + 1 >= active.sizeY() ? -1 : layer + 1);
        if (LAYER_DOWN.isPressed()) setLayer(layer < 0 ? active.sizeY() - 1 : layer - 1);
        if (CANCEL.isPressed()) clear();
    }

    @SubscribeEvent
    public void mouse(MouseEvent event) {
        if (active != null && !anchored
            && event.button == 1
            && event.buttonstate
            && Minecraft.getMinecraft().currentScreen == null
            && place()) {
            // Consume the initial confirmation before vanilla can place/use a held item or send a packet.
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || active == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (!validWorld(mc)) {
            clear();
            return;
        }
        if (!anchored) updateTarget(mc);
        if (!hasTarget) return;
        check = active.check(world, anchorX, anchorY, anchorZ, rotation);
        if (anchored && check.complete()) {
            if (++completeTicks == 14) mc.thePlayer.playSound("random.orb", 0.5F, 1.0F);
            if (completeTicks >= 60) clear();
        } else completeTicks = 0;
    }

    private static boolean validWorld(Minecraft mc) {
        return mc.theWorld != null && mc.theWorld == world && mc.thePlayer != null && mc.thePlayer.isEntityAlive();
    }

    private static void updateTarget(Minecraft mc) {
        MovingObjectPosition target = mc.objectMouseOver;
        hasTarget = target != null && target.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK;
        if (!hasTarget) return;
        ForgeDirection face = ForgeDirection.getOrientation(target.sideHit);
        boolean replaceable = world.getBlock(target.blockX, target.blockY, target.blockZ)
            .isReplaceable(world, target.blockX, target.blockY, target.blockZ);
        anchorX = target.blockX + (replaceable ? 0 : face.offsetX);
        anchorY = target.blockY + (replaceable ? 0 : face.offsetY);
        anchorZ = target.blockZ + (replaceable ? 0 : face.offsetZ);
    }

    @SubscribeEvent
    public void renderWorld(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (active == null) return;
        if (!validWorld(mc)) {
            clear();
            return;
        }
        if (!hasTarget || mc.thePlayer.getDistanceSq(anchorX, anchorY, anchorZ) > 64 * 64) return;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(
                anchorX - RenderManager.renderPosX,
                anchorY - RenderManager.renderPosY,
                anchorZ - RenderManager.renderPosZ);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glPolygonOffset(-1, -1);
            GL11.glLineWidth(1.5F);
            for (Cell cell : cells) {
                if (cell.matcher()
                    .isAny() || layer >= 0 && cell.y() - active.minY() != layer) continue;
                int wx = anchorX + cell.x(), wy = anchorY + cell.y(), wz = anchorZ + cell.z();
                if (!BookMultiblock.isLoaded(world, wx, wy, wz)) continue;
                boolean matches = cell.matcher()
                    .matches(world, wx, wy, wz, rotation);
                if (matches) continue;
                boolean obstructed = !world.isAirBlock(wx, wy, wz);
                if (!cell.matcher()
                    .isAir()) {
                    GL11.glEnable(GL11.GL_TEXTURE_2D);
                    GL14.glBlendColor(1, 1, 1, 0.36F);
                    GL11.glBlendFunc(GL11.GL_CONSTANT_ALPHA, GL11.GL_ONE_MINUS_CONSTANT_ALPHA);
                    drawBlock(cell, world.getTotalWorldTime(), rotation);
                }
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                if (obstructed) GL11.glColor4f(1, 0.18F, 0.12F, 0.85F);
                else GL11.glColor4f(0.2F, 0.7F, 1, 0.7F);
                outline(cell.x(), cell.y(), cell.z());
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    @SubscribeEvent
    public void renderHud(RenderGameOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (active == null || event.type != RenderGameOverlayEvent.ElementType.HOTBAR || mc.gameSettings.hideGUI)
            return;
        int width = event.resolution.getScaledWidth();
        int y = 12;
        String progress = check == null ? "" : check.matched() + "/" + check.required();
        if (completeTicks > 0) progress = text("complete");
        else if (check != null && check.airObstructed() > 0)
            progress += " " + StatCollector.translateToLocalFormatted(UI + "needs_air", check.airObstructed());
        else if (check != null && check.unloaded() > 0)
            progress += " " + StatCollector.translateToLocalFormatted(UI + "unloaded", check.unloaded());
        centered(mc, name + " " + progress, width, y, completeTicks > 0 ? 0x55FF55 : 0xFFFFFF);
        centered(mc, anchored ? text("anchored") : text("anchor"), width, y + 12, 0xFFFFFF);
        String layerText = layer < 0 ? text("all_layers")
            : StatCollector.translateToLocalFormatted(UI + "layer", layer + 1) + "/" + active.sizeY();
        centered(
            mc,
            key(ROTATE) + ": "
                + text("rotate")
                + "  "
                + key(LAYER_UP)
                + "/"
                + key(LAYER_DOWN)
                + ": "
                + layerText
                + "  "
                + key(CANCEL)
                + ": "
                + text("cancel"),
            width,
            y + 24,
            0xDDDDDD);
        if (check != null && check.required() > 0) {
            int left = width / 2 - 75;
            Gui.drawRect(left, y + 37, left + 150, y + 41, 0xAA222222);
            Gui.drawRect(left, y + 37, left + 150 * check.matched() / check.required(), y + 41, 0xCC55CC88);
        }
    }

    private static void centered(Minecraft mc, String message, int width, int y, int color) {
        mc.fontRenderer.drawStringWithShadow(message, (width - mc.fontRenderer.getStringWidth(message)) / 2, y, color);
    }

    private static String key(KeyBinding binding) {
        return Keyboard.getKeyName(binding.getKeyCode());
    }

    private static String text(String key) {
        return StatCollector.translateToLocal(UI + key);
    }

    public static void drawPreview(BookMultiblock model, int x, int y, int width, int height, int quarterTurns,
        int layer) {
        List<Cell> renderCells = model.cells(quarterTurns);
        double minX = renderCells.stream()
            .mapToInt(Cell::x)
            .min()
            .orElse(0);
        double maxX = renderCells.stream()
            .mapToInt(Cell::x)
            .max()
            .orElse(0) + 1;
        double minZ = renderCells.stream()
            .mapToInt(Cell::z)
            .min()
            .orElse(0);
        double maxZ = renderCells.stream()
            .mapToInt(Cell::z)
            .max()
            .orElse(0) + 1;
        double diagonal = Math.hypot(maxX - minX, maxZ - minZ);
        float scale = (float) Math.min(width / (diagonal * 1.15), height / (model.sizeY() + diagonal * 0.5));
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x + width / 2F, y + height / 2F, 200);
            GL11.glScalef(scale, -scale, scale);
            GL11.glRotatef(25, 1, 0, 0);
            GL11.glRotatef(-45, 0, 1, 0);
            GL11.glTranslated(-(minX + maxX) / 2, -model.minY() - model.sizeY() / 2D, -(minZ + maxZ) / 2);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_NORMALIZE);
            GL11.glDisable(GL11.GL_CULL_FACE);
            RenderHelper.enableGUIStandardItemLighting();
            long ticks = System.currentTimeMillis() / 50;
            for (Cell cell : renderCells) {
                if (cell.matcher()
                    .isAny()
                    || cell.matcher()
                        .isAir()
                    || layer >= 0 && cell.y() - model.minY() != layer) continue;
                drawBlock(cell, ticks, quarterTurns);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /** PORT: PageMultiblock's 106px frame, 90px model bounds and continuously rotating isometric view. */
    public static void drawPreview(BookMultiblock model, int pageX, int pageY, int quarterTurns, int layer,
        float angle) {
        List<Cell> renderCells = model.cells(quarterTurns);
        int minX = renderCells.stream()
            .mapToInt(Cell::x)
            .min()
            .orElse(0);
        int maxX = renderCells.stream()
            .mapToInt(Cell::x)
            .max()
            .orElse(0) + 1;
        int minZ = renderCells.stream()
            .mapToInt(Cell::z)
            .min()
            .orElse(0);
        int maxZ = renderCells.stream()
            .mapToInt(Cell::z)
            .max()
            .orElse(0) + 1;
        int sizeX = maxX - minX;
        int sizeZ = maxZ - minZ;
        float diagonal = (float) Math.hypot(sizeX, sizeZ);
        float scale = -Math.min(90F / diagonal, 90F / model.sizeY());
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(pageX + 58, pageY + 60, 100);
            GL11.glScalef(scale, scale, scale);
            GL11.glTranslatef(-sizeX / 2F, -model.sizeY() / 2F, 0);
            GL11.glRotatef(-30, 1, 0, 0);
            float offsetX = -sizeX / 2F;
            float offsetZ = -sizeZ / 2F + 1;
            GL11.glTranslatef(-offsetX, 0, -offsetZ);
            GL11.glRotatef(angle + 45, 0, 1, 0);
            GL11.glTranslatef(offsetX, 0, offsetZ);
            // Sparse models may use negative coordinates; normalize their actual bounds for the same frame.
            GL11.glTranslatef(-minX, -model.minY(), -minZ);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_NORMALIZE);
            GL11.glDisable(GL11.GL_CULL_FACE);
            RenderHelper.enableGUIStandardItemLighting();
            long ticks = System.currentTimeMillis() / 50;
            for (Cell cell : renderCells) {
                if (cell.matcher()
                    .isAny()
                    || cell.matcher()
                        .isAir()
                    || layer >= 0 && cell.y() - model.minY() != layer) continue;
                drawBlock(cell, ticks, quarterTurns);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void drawBlock(Cell cell, long ticks, int rotation) {
        DisplayBlock display = cell.matcher()
            .display(ticks, rotation);
        if (display.block() == net.minecraft.init.Blocks.air) return;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(cell.x() + 0.5F, cell.y() + 0.5F, cell.z() + 0.5F);
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(TextureMap.locationBlocksTexture);
            GL11.glColor4f(1, 1, 1, 1);
            BLOCK_RENDERER.renderBlockAsItem(display.block(), display.metadata(), 1);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void outline(double x, double y, double z) {
        double lo = 0.002, hi = 0.998;
        GL11.glBegin(GL11.GL_LINES);
        for (int axis = 0; axis < 3; axis++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
            double[] from = { x + lo, y + lo, z + lo };
            double[] to = { x + lo, y + lo, z + lo };
            from[(axis + 1) % 3] += a * (hi - lo);
            to[(axis + 1) % 3] += a * (hi - lo);
            from[(axis + 2) % 3] += b * (hi - lo);
            to[(axis + 2) % 3] += b * (hi - lo);
            to[axis] += hi - lo;
            GL11.glVertex3d(from[0], from[1], from[2]);
            GL11.glVertex3d(to[0], to[1], to[2]);
        }
        GL11.glEnd();
    }
}
