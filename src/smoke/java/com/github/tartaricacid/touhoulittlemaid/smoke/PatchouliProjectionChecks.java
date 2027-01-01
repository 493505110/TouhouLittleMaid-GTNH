// MIT. Native client acceptance helper; never included in the distributed mod.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.network.OpenPatchouliBookMessage;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock.Cell;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock.DisplayBlock;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.MultiblockProjection;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public final class PatchouliProjectionChecks {

    private final Minecraft mc;
    private final WorldClient world;
    private final int x, y, z;
    private final Map<String, SavedCell> saved = new LinkedHashMap<>();
    private int checks;

    private PatchouliProjectionChecks(Minecraft mc) {
        this.mc = mc;
        this.world = mc.theWorld;
        this.x = (((int) Math.floor(mc.thePlayer.posX)) >> 4 << 4) + 8;
        this.z = (((int) Math.floor(mc.thePlayer.posZ)) >> 4 << 4) + 8;
        this.y = Math.min(world.getActualHeight() - 16, (int) Math.floor(mc.thePlayer.posY) + 8);
    }

    /** Call on the real client render thread after a fresh isolated integrated world has loaded. */
    public static int run(Minecraft mc) throws Exception {
        if (mc.theWorld == null || mc.thePlayer == null)
            throw new AssertionError("Projection smoke needs a real world");
        PatchouliProjectionChecks test = new PatchouliProjectionChecks(mc);
        GuiScreen screen = mc.currentScreen;
        MovingObjectPosition target = mc.objectMouseOver;
        try {
            mc.displayGuiScreen(null);
            test.verify();
            return test.checks;
        } finally {
            MultiblockProjection.clear();
            mc.theWorld = test.world;
            mc.objectMouseOver = target;
            test.restore();
            if (screen != null) mc.displayGuiScreen(screen);
        }
    }

    private void verify() throws Exception {
        BookMultiblock dense = parse(
            "{\"pattern\":[[\"A0\"],[\"BB\"]],\"mapping\":{\"A\":\"minecraft:stone\",\"B\":\"minecraft:wool[meta=14]\"}}");
        require(dense.sizeX() == 1 && dense.sizeY() == 2 && dense.sizeZ() == 2, "dense dimensions");
        require(
            dense.minY() == -1 && dense.cells(0)
                .get(0)
                .y() == 0,
            "dense top-down JSON Y and anchor");
        require(
            dense.cells(0)
                .get(0)
                .z() == -1,
            "dense anchor Z");
        for (int rotation = 0; rotation < 4; rotation++) {
            List<Cell> cells = dense.cells(rotation);
            require(cells.size() == 4, "rotation preserves all cells " + rotation);
            Cell marker = cells.get(0);
            require(
                marker.x() * marker.x() + marker.z() * marker.z() == 1,
                "rotation preserves anchor distance " + rotation);
        }
        require(
            dense.cells(4)
                .equals(dense.cells(0)),
            "four rotations return original cells");
        BookMultiblock sparse = parse(
            "{\"sparse_pattern\":{\"A\":[[-1,0,2]]},\"mapping\":{\"A\":\"minecraft:stone\"},\"offset\":[1,2,3]}");
        Cell sparseCell = sparse.cells(0)
            .get(0);
        require(
            sparseCell.x() == -2 && sparseCell.y() == -2 && sparseCell.z() == -1,
            "sparse negative coordinates and XYZ offset");
        BookMultiblock symmetrical = parse(
            "{\"sparse_pattern\":{\"A\":[[-1,0,2]]},\"mapping\":{\"A\":\"minecraft:stone\"},\"symmetrical\":true}");
        require(
            symmetrical.cells(0)
                .equals(symmetrical.cells(3)),
            "symmetrical structures suppress rotation");
        rejects("{\"pattern\":[[\"AA\"]],\"mapping\":{\"A\":\"minecraft:stone\"}}", "missing anchor");
        rejects("{\"pattern\":[[\"00\"]]}", "duplicate anchor");
        rejects("{\"pattern\":[[\"A0\",\"A\"]],\"mapping\":{\"A\":\"minecraft:stone\"}}", "nonrectangular pattern");
        rejects("{\"pattern\":[[\"A0\"]]}", "unmapped symbol");
        rejects("{\"pattern\":[[\"0\"]],\"sparse_pattern\":{}}", "two competing patterns");
        rejects(
            "{\"sparse_pattern\":{\"A\":[[0,0,0],[0,0,0]]},\"mapping\":{\"A\":\"minecraft:stone\"}}",
            "overlapping sparse positions");
        rejects(
            "{\"pattern\":[[\"A0\"]],\"mapping\":{\"A\":\"minecraft:stone[facing=north]\"}}",
            "unsupported modern state fails explicitly");
        for (Cell cell : dense.cells(0)) put(x + cell.x(), y + cell.y(), z + cell.z(), Blocks.air, 0);
        BookMultiblock.Check empty = dense.check(world, x, y, z, 0);
        require(
            empty.required() == 3 && empty.missing() == 3 && !empty.complete(),
            "empty real world reports missing blocks");
        for (Cell cell : dense.cells(0)) {
            if (cell.matcher()
                .isAir()) continue;
            DisplayBlock display = cell.matcher()
                .display(0, 0);
            put(x + cell.x(), y + cell.y(), z + cell.z(), display.block(), display.metadata());
        }
        require(
            dense.check(world, x, y, z, 0)
                .complete(),
            "real blocks satisfy dense model");
        put(x, y - 1, z, Blocks.wool, 0);
        require(
            dense.check(world, x, y, z, 0)
                .wrong() == 1,
            "wrong metadata is not accepted");
        put(x, y - 1, z, Blocks.wool, 14);
        put(x, y, z, Blocks.stone, 0);
        require(
            dense.check(world, x, y, z, 0)
                .airObstructed() == 1,
            "required air reports obstruction");
        put(x, y, z, Blocks.air, 0);
        require(
            dense.check(world, x, -10, z, 0)
                .unloaded() == 4,
            "out-of-height cells never force-load chunks");
        int loadedBefore = world.getChunkProvider()
            .getLoadedChunkCount();
        boolean nativeExists = world.blockExists(1_000_008, y, 1_000_008);
        String nativeChunk = world.getChunkFromChunkCoords(1_000_008 >> 4, 1_000_008 >> 4)
            .getClass()
            .getName();
        BookMultiblock.Check unloaded = dense.check(world, 1_000_008, y, 1_000_008, 0);
        int loadedAfter = world.getChunkProvider()
            .getLoadedChunkCount();
        System.out.println(
            "PATCHOULI_PROJECTION_UNLOADED nativeBlockExists=" + nativeExists
                + " chunk="
                + nativeChunk
                + " loadedBefore="
                + loadedBefore
                + " loadedAfter="
                + loadedAfter
                + " result="
                + unloaded);
        require(
            unloaded.unloaded() == 4 && !unloaded.complete(),
            "unloaded chunks are not read or accepted: " + unloaded);
        require(loadedBefore == loadedAfter, "projection validation does not load client chunks");
        require(
            !BookMultiblock.isLoaded(world, 1_000_008, y, 1_000_008),
            "client EmptyChunk placeholder is not loaded");
        require(
            dense.check(world, 30_000_000, y, 30_000_000, 0)
                .unloaded() == 4,
            "world-border positions are rejected before block lookup");
        require(BookMultiblock.rotateMetadata(Blocks.oak_stairs, 0, 1) == 2, "stairs clockwise metadata");
        require(BookMultiblock.rotateMetadata(Blocks.furnace, 2, 1) == 5, "furnace clockwise metadata");
        require(BookMultiblock.rotateMetadata(Blocks.log, 4, 1) == 8, "log axis metadata");
        BookMultiblock.Matcher ore = BookMultiblock.ore("logWood");
        put(x + 2, y, z, Blocks.log, 0);
        require(ore.matches(world, x + 2, y, z, 0), "ore dictionary matcher accepts registered log");
        put(x + 2, y, z, Blocks.stone, 0);
        require(!ore.matches(world, x + 2, y, z, 0), "ore dictionary matcher rejects stone");

        BookMultiblock altar = BookMultiblock.altar();
        require(
            altar.cells(0)
                .size() == 38 && altar.sizeX() == 8
                && altar.sizeY() == 6
                && altar.sizeZ() == 8,
            "altar uses actual 38-block template");
        for (Cell cell : altar.cells(0)) {
            DisplayBlock display = cell.matcher()
                .display(0, 0);
            put(x + cell.x(), y + cell.y(), z + cell.z(), display.block(), display.metadata());
        }
        require(
            altar.check(world, x, y, z, 0)
                .complete(),
            "actual altar footprint validates in real client world");
        Cell transformed = altar.cells(0)
            .get(0);
        int ax = x + transformed.x(), ay = y + transformed.y(), az = z + transformed.z();
        Block original = world.getBlock(ax, ay, az);
        int originalMeta = world.getBlockMetadata(ax, ay, az);
        put(ax, ay, az, ModBlocks.ALTAR, 0);
        TileEntity tile = world.getTileEntity(ax, ay, az);
        require(tile instanceof TileEntityAltar, "real altar tile is created");
        ((TileEntityAltar) tile).setForgeData(original, originalMeta, false, false, 2, new int[0], new int[0]);
        require(
            altar.check(world, x, y, z, 0)
                .complete(),
            "converted altar cells validate their stored original blocks");
        JsonObject altarPage = json("{\"multiblock_id\":\"touhou_little_maid:altar\"}");
        require(
            MultiblockProjection.resolve(altarPage)
                .cells(0)
                .size() == 38,
            "built-in altar page resolution");
        ResourceLocation extensionId = new ResourceLocation("tlm_projection_smoke", "extension");
        MultiblockProjection.register(extensionId, dense);
        require(
            MultiblockProjection.resolve(json("{\"multiblock_id\":\"tlm_projection_smoke:extension\"}")) == dense,
            "third-party multiblock registry");
        require(
            MultiblockProjection.resolve(json("{\"multiblock\":{\"pattern\":[[\"0\"]]}}")) != null,
            "inline multiblock page resolution");

        Constructor<MultiblockProjection> constructor = MultiblockProjection.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        MultiblockProjection listener = constructor.newInstance();
        MultiblockProjection.register();
        for (String fieldName : List.of("ROTATE", "LAYER_UP", "LAYER_DOWN", "CANCEL")) {
            Field bindingField = MultiblockProjection.class.getDeclaredField(fieldName);
            bindingField.setAccessible(true);
            KeyBinding binding = (KeyBinding) bindingField.get(null);
            KeyBinding.onTick(binding.getKeyCode());
            KeyBinding.onTick(binding.getKeyCode());
        }
        MultiblockProjection.start(dense, "Projection native smoke");
        for (String fieldName : List.of("ROTATE", "LAYER_UP", "LAYER_DOWN", "CANCEL")) {
            Field bindingField = MultiblockProjection.class.getDeclaredField(fieldName);
            bindingField.setAccessible(true);
            require(
                !((KeyBinding) bindingField.get(null)).isPressed(),
                "start drains stale native key queue " + fieldName);
        }
        require(MultiblockProjection.active() && !MultiblockProjection.anchored(), "start enters following mode");
        put(x + 3, y - 1, z, Blocks.stone, 0);
        put(x + 3, y, z, Blocks.air, 0);
        mc.objectMouseOver = new MovingObjectPosition(x + 3, y - 1, z, 1, Vec3.createVectorHelper(x + 3.5, y, z + 0.5));
        MouseEvent confirm = new MouseEvent();
        set(confirm, "button", 1);
        set(confirm, "buttonstate", true);
        listener.mouse(confirm);
        require(
            confirm.isCanceled() && MultiblockProjection.anchored(),
            "native right-click event anchors and consumes confirmation");
        require(world.getBlock(x + 3, y, z) == Blocks.air, "confirmation never writes a block");
        MultiblockProjection.rotate();
        require(MultiblockProjection.rotation() == 1, "active projection rotates");
        MultiblockProjection.setLayer(100);
        require(MultiblockProjection.layer() == dense.sizeY() - 1, "upper layer clamps");
        MultiblockProjection.setLayer(-100);
        require(MultiblockProjection.layer() == -1, "all layers sentinel clamps");
        MultiblockProjection.anchorTo(x, y, z, 0);
        require(MultiblockProjection.status() != null, "anchor computes real world status");

        for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) { /* clear preceding renderer errors */ }
        for (int rotation = 0; rotation < 4; rotation++) {
            MultiblockProjection.drawPreview(altar, 25 + rotation * 120, 65, 110, 95, rotation, -1);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "real GL preview rotation " + rotation);
        }
        MultiblockProjection.drawPreview(altar, 25, 65, 110, 95, 0, 2);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "real GL layer preview");
        MultiblockProjection.start(dense, "Projection native smoke");
        MultiblockProjection.anchorTo(x + 3, y, z, 0);
        listener.renderWorld(new RenderWorldLastEvent(mc.renderGlobal, 0));
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "real GL ghost world mesh and wireframe path");
        mc.theWorld = null;
        try {
            listener.tick(new TickEvent.ClientTickEvent(TickEvent.Phase.END));
            require(!MultiblockProjection.active(), "world unload clears active projection");
        } finally {
            mc.theWorld = world;
        }
        MultiblockProjection.start(dense, "Projection native smoke");
        MultiblockProjection.clear();
        require(
            !MultiblockProjection.active() && MultiblockProjection.status() == null,
            "explicit clear removes model and status");
        packets();
    }

    private void packets() {
        ResourceLocation book = new ResourceLocation("touhou_little_maid", "memorizable_gensokyo");
        for (String entry : new String[] { null, "", "touhou_little_maid:maid/maid_task#test" }) {
            ByteBuf buffer = Unpooled.buffer();
            try {
                new OpenPatchouliBookMessage(book, entry, 7).toBytes(buffer);
                OpenPatchouliBookMessage decoded = new OpenPatchouliBookMessage();
                decoded.fromBytes(buffer);
                require(
                    decoded.book.equals(book) && java.util.Objects.equals(decoded.entry, entry)
                        && decoded.page == 7
                        && !buffer.isReadable(),
                    "book-opening packet round trip " + entry);
            } finally {
                buffer.release();
            }
        }
        ByteBuf oversized = Unpooled.buffer();
        try {
            ByteBufUtils.writeVarInt(oversized, 513, 2);
            oversized.writeZero(513);
            try {
                new OpenPatchouliBookMessage().fromBytes(oversized);
                throw new AssertionError("Oversized book packet was accepted");
            } catch (IllegalArgumentException expected) {
                require(oversized.readerIndex() <= 2, "packet rejects excessive UTF8 length before reading text");
            }
        } finally {
            oversized.release();
        }
        try {
            new OpenPatchouliBookMessage(book, "maid/maid_task", 1_000_001);
            throw new AssertionError("Excessive book page accepted");
        } catch (IllegalArgumentException expected) {
            require(true, "packet bounds page indices");
        }
        require(
            new OpenPatchouliBookMessage(book, null, -5).page == 0,
            "API packet constructor normalizes negative pages");
    }

    private void rejects(String json, String message) {
        try {
            parse(json);
        } catch (IllegalArgumentException expected) {
            require(true, message);
            return;
        }
        throw new AssertionError("Accepted malformed multiblock: " + message);
    }

    private void put(int x, int y, int z, Block block, int meta) {
        if (!BookMultiblock.isLoaded(world, x, y, z))
            throw new AssertionError("Projection fixture must remain in a loaded chunk");
        String key = x + ":" + y + ":" + z;
        if (!saved.containsKey(key)) {
            NBTTagCompound nbt = null;
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile != null) {
                nbt = new NBTTagCompound();
                tile.writeToNBT(nbt);
            }
            saved.put(key, new SavedCell(x, y, z, world.getBlock(x, y, z), world.getBlockMetadata(x, y, z), nbt));
        }
        world.setBlock(x, y, z, block, meta, 2);
    }

    private void restore() {
        List<SavedCell> reversed = new ArrayList<>(saved.values());
        for (int i = reversed.size() - 1; i >= 0; i--) {
            SavedCell cell = reversed.get(i);
            world.setBlock(cell.x(), cell.y(), cell.z(), cell.block(), cell.meta(), 2);
            if (cell.nbt() != null) {
                TileEntity tile = world.getTileEntity(cell.x(), cell.y(), cell.z());
                if (tile != null) tile.readFromNBT(cell.nbt());
            }
        }
    }

    private static void set(Object object, String name, Object value) throws Exception {
        Field field = object.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    private static BookMultiblock parse(String data) {
        return BookMultiblock.fromJson(json(data));
    }

    private static JsonObject json(String data) {
        return new JsonParser().parse(data)
            .getAsJsonObject();
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private record SavedCell(int x, int y, int z, Block block, int meta, NBTTagCompound nbt) {}
}
