package com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.registry.GameRegistry;

// MIT. PORT: Patchouli common/multiblock/{Serialized,Dense,Sparse}Multiblock.
// Match real 1.7.10 blocks/metadata and ore dictionary entries instead of modern block states/tags.
public final class BookMultiblock {

    private static final int MAX_CELLS = 16384;
    private final List<Cell> cells;
    private final boolean symmetrical;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;

    public BookMultiblock(List<Cell> cells, boolean symmetrical) {
        if (cells.isEmpty() || cells.size() > MAX_CELLS) {
            throw new IllegalArgumentException("Multiblocks require 1.." + MAX_CELLS + " cells");
        }
        Set<String> occupied = new HashSet<>();
        for (Cell cell : cells) {
            Objects.requireNonNull(cell.matcher());
            if (!occupied.add(cell.x() + ":" + cell.y() + ":" + cell.z())) {
                throw new IllegalArgumentException("Overlapping multiblock cells");
            }
            if (Math.abs((long) cell.x()) > 256 || Math.abs((long) cell.y()) > 256 || Math.abs((long) cell.z()) > 256) {
                throw new IllegalArgumentException("Multiblock offsets must be within 256 blocks");
            }
        }
        this.cells = List.copyOf(cells);
        this.symmetrical = symmetrical;
        minX = cells.stream()
            .mapToInt(Cell::x)
            .min()
            .orElse(0);
        minY = cells.stream()
            .mapToInt(Cell::y)
            .min()
            .orElse(0);
        minZ = cells.stream()
            .mapToInt(Cell::z)
            .min()
            .orElse(0);
        maxX = cells.stream()
            .mapToInt(Cell::x)
            .max()
            .orElse(0);
        maxY = cells.stream()
            .mapToInt(Cell::y)
            .max()
            .orElse(0);
        maxZ = cells.stream()
            .mapToInt(Cell::z)
            .max()
            .orElse(0);
    }

    /** Coordinates are relative to the JSON's unique '0' anchor, with Y increasing upwards. */
    public List<Cell> cells(int rotation) {
        int turns = symmetrical ? 0 : Math.floorMod(rotation, 4);
        if (turns == 0) return cells;
        List<Cell> result = new ArrayList<>(cells.size());
        for (Cell cell : cells) {
            int x = cell.x();
            int z = cell.z();
            for (int i = 0; i < turns; i++) {
                int previous = x;
                x = -z;
                z = previous;
            }
            result.add(new Cell(x, cell.y(), z, cell.matcher()));
        }
        return List.copyOf(result);
    }

    public boolean symmetrical() {
        return symmetrical;
    }

    public int minX() {
        return minX;
    }

    public int minY() {
        return minY;
    }

    public int minZ() {
        return minZ;
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    public Check check(World world, int x, int y, int z, int rotation) {
        int required = 0, matched = 0, missing = 0, wrong = 0, air = 0, unloaded = 0;
        for (Cell cell : cells(rotation)) {
            Matcher matcher = cell.matcher();
            if (matcher.isAny()) continue;
            int wx = x + cell.x(), wy = y + cell.y(), wz = z + cell.z();
            if (!matcher.isAir()) required++;
            if (!isLoaded(world, wx, wy, wz)) {
                unloaded++;
            } else if (matcher.matches(world, wx, wy, wz, symmetrical ? 0 : rotation)) {
                if (!matcher.isAir()) matched++;
            } else if (matcher.isAir()) {
                air++;
            } else if (world.isAirBlock(wx, wy, wz)) {
                missing++;
            } else {
                wrong++;
            }
        }
        return new Check(required, matched, missing, wrong, air, unloaded);
    }

    /** Client chunkExists always returns true in 1.7.10; reject its unloaded EmptyChunk placeholder. */
    public static boolean isLoaded(World world, int x, int y, int z) {
        if (y < 0 || y >= world.getActualHeight()
            || x < -30_000_000
            || x >= 30_000_000
            || z < -30_000_000
            || z >= 30_000_000
            || !world.blockExists(x, y, z)) return false;
        // On a server blockExists has already checked the loaded map. On the client this lookup
        // returns an existing chunk or its shared EmptyChunk and never requests a chunk load.
        Chunk chunk = world.getChunkFromChunkCoords(x >> 4, z >> 4);
        return chunk != null && !(chunk instanceof EmptyChunk);
    }

    public static BookMultiblock fromJson(JsonObject json) {
        boolean dense = json.has("pattern");
        if (dense == json.has("sparse_pattern")) {
            throw new IllegalArgumentException("Specify exactly one of pattern and sparse_pattern");
        }
        Map<Character, Matcher> mapping = new HashMap<>();
        mapping.put('_', ANY);
        mapping.put(' ', AIR);
        mapping.put('0', AIR);
        if (json.has("mapping")) {
            for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("mapping")
                .entrySet()) {
                mapping.put(
                    key(entry.getKey()),
                    matcher(
                        entry.getValue()
                            .getAsString()));
            }
        }
        List<Cell> cells = new ArrayList<>();
        int centerX = 0, centerY = 0, centerZ = 0, centers = 0;
        if (dense) {
            JsonArray pattern = json.getAsJsonArray("pattern");
            int sizeX = -1, sizeZ = -1;
            for (int y = 0; y < pattern.size(); y++) {
                JsonArray rows = pattern.get(y)
                    .getAsJsonArray();
                if (sizeX < 0) sizeX = rows.size();
                if (rows.size() != sizeX) throw new IllegalArgumentException("Inconsistent pattern row count");
                for (int x = 0; x < rows.size(); x++) {
                    String row = rows.get(x)
                        .getAsString();
                    if (sizeZ < 0) sizeZ = row.length();
                    if (row.length() != sizeZ) throw new IllegalArgumentException("Inconsistent pattern row width");
                    for (int z = 0; z < row.length(); z++) {
                        char symbol = row.charAt(z);
                        cells.add(new Cell(x, pattern.size() - y - 1, z, requireMatcher(mapping, symbol)));
                        if (symbol == '0') {
                            centers++;
                            centerX = x;
                            centerY = pattern.size() - y - 1;
                            centerZ = z;
                        }
                        if (cells.size() > MAX_CELLS) throw new IllegalArgumentException("Multiblock is too large");
                    }
                }
            }
            if (centers != 1) throw new IllegalArgumentException("Dense patterns require exactly one '0' anchor");
        } else {
            for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("sparse_pattern")
                .entrySet()) {
                Matcher matcher = requireMatcher(mapping, key(entry.getKey()));
                for (JsonElement position : entry.getValue()
                    .getAsJsonArray()) {
                    JsonArray pos = position.getAsJsonArray();
                    if (pos.size() != 3) throw new IllegalArgumentException("Sparse cells require exactly XYZ");
                    cells.add(
                        new Cell(
                            pos.get(0)
                                .getAsInt(),
                            pos.get(1)
                                .getAsInt(),
                            pos.get(2)
                                .getAsInt(),
                            matcher));
                    if (cells.size() > MAX_CELLS) throw new IllegalArgumentException("Multiblock is too large");
                }
            }
        }
        if (json.has("offset")) {
            JsonArray offset = json.getAsJsonArray("offset");
            if (offset.size() != 3) throw new IllegalArgumentException("Multiblock offset requires exactly XYZ");
            centerX += offset.get(0)
                .getAsInt();
            centerY += offset.get(1)
                .getAsInt();
            centerZ += offset.get(2)
                .getAsInt();
        }
        List<Cell> anchored = new ArrayList<>(cells.size());
        for (Cell cell : cells)
            anchored.add(new Cell(cell.x() - centerX, cell.y() - centerY, cell.z() - centerZ, cell.matcher()));
        return new BookMultiblock(
            anchored,
            json.has("symmetrical") && json.get("symmetrical")
                .getAsBoolean());
    }

    private static char key(String key) {
        if (key.length() != 1) throw new IllegalArgumentException("Multiblock mapping keys must have one character");
        return key.charAt(0);
    }

    private static Matcher requireMatcher(Map<Character, Matcher> mapping, char key) {
        Matcher matcher = mapping.get(key);
        if (matcher == null) throw new IllegalArgumentException("Unmapped multiblock symbol: " + key);
        return matcher;
    }

    public static Matcher matcher(String specification) {
        String id = specification.trim();
        if (id.equals("ANY") || id.equals("*")) return ANY;
        if (id.equals("AIR") || id.equals("minecraft:air")) return AIR;
        if (id.equals("#minecraft:logs") || id.equals("#minecraft:logs_that_burn")) return LOG;
        if (id.equals("minecraft:red_wool")) return exact(Blocks.wool, 14);
        if (id.startsWith("ore:") || id.startsWith("#")) {
            String name = id.startsWith("ore:") ? id.substring(4) : id.substring(id.indexOf(':') + 1);
            return ore(name);
        }
        int metadata = OreDictionary.WILDCARD_VALUE;
        if (id.contains("[")) {
            if (!id.endsWith("]")) throw new IllegalArgumentException("Unclosed metadata selector: " + id);
            String properties = id.substring(id.indexOf('[') + 1, id.length() - 1);
            if (!properties.matches("(?:meta|metadata)=\\d{1,2}")) {
                throw new IllegalArgumentException("1.7.10 block selectors use [meta=0..15]: " + id);
            }
            metadata = Integer.parseInt(properties.substring(properties.indexOf('=') + 1));
            id = id.substring(0, id.indexOf('['));
        } else if (id.contains("@")) {
            metadata = Integer.parseInt(id.substring(id.lastIndexOf('@') + 1));
            id = id.substring(0, id.lastIndexOf('@'));
        }
        if (metadata != OreDictionary.WILDCARD_VALUE && (metadata < 0 || metadata > 15)) {
            throw new IllegalArgumentException("Block metadata must be 0..15");
        }
        int colon = id.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : id.substring(0, colon);
        String path = colon < 0 ? id : id.substring(colon + 1);
        Block block = GameRegistry.findBlock(namespace, path);
        if (block == null || block == Blocks.air) throw new IllegalArgumentException("Unknown multiblock block: " + id);
        return exact(block, metadata);
    }

    public static Matcher exact(Block block, int metadata) {
        Objects.requireNonNull(block);
        return new Matcher() {

            @Override
            public DisplayBlock display(long ticks, int rotation) {
                return new DisplayBlock(
                    block,
                    metadata == OreDictionary.WILDCARD_VALUE ? 0 : rotateMetadata(block, metadata, rotation));
            }

            @Override
            public boolean matches(World world, int x, int y, int z, int rotation) {
                if (storedBlock(world, x, y, z) != block) return false;
                return metadata == OreDictionary.WILDCARD_VALUE
                    || storedMetadata(world, x, y, z) == rotateMetadata(block, metadata, rotation);
            }

            @Override
            public boolean isAir() {
                return block == Blocks.air;
            }
        };
    }

    public static Matcher ore(String name) {
        if (!OreDictionary.doesOreNameExist(name))
            throw new IllegalArgumentException("Unknown ore dictionary name: " + name);
        List<DisplayBlock> choices = new ArrayList<>();
        for (ItemStack stack : OreDictionary.getOres(name)) {
            Block block = Block.getBlockFromItem(stack.getItem());
            if (block != null && block != Blocks.air) choices.add(new DisplayBlock(block, stack.getItemDamage()));
        }
        if (choices.isEmpty()) throw new IllegalArgumentException("Ore dictionary entry contains no blocks: " + name);
        return new Matcher() {

            @Override
            public DisplayBlock display(long ticks, int rotation) {
                DisplayBlock selected = choices.get((int) Math.floorMod(ticks / 20, choices.size()));
                return new DisplayBlock(
                    selected.block(),
                    selected.metadata() == OreDictionary.WILDCARD_VALUE ? 0
                        : rotateMetadata(selected.block(), selected.metadata(), rotation));
            }

            @Override
            public boolean matches(World world, int x, int y, int z, int rotation) {
                Block block = storedBlock(world, x, y, z);
                int metadata = storedMetadata(world, x, y, z);
                for (DisplayBlock choice : choices) {
                    if (choice.block() == block && (choice.metadata() == OreDictionary.WILDCARD_VALUE
                        || rotateMetadata(block, choice.metadata(), rotation) == metadata)) return true;
                }
                return false;
            }
        };
    }

    private static Block storedBlock(World world, int x, int y, int z) {
        if (world.getTileEntity(x, y, z) instanceof TileEntityAltar altar) return altar.getStorageBlock();
        return world.getBlock(x, y, z);
    }

    private static int storedMetadata(World world, int x, int y, int z) {
        if (world.getTileEntity(x, y, z) instanceof TileEntityAltar altar) return altar.getStorageMeta();
        return world.getBlockMetadata(x, y, z);
    }

    // Standard metadata layouts only. Mod-specific layouts can implement Matcher directly.
    public static int rotateMetadata(Block block, int metadata, int rotation) {
        int turns = Math.floorMod(rotation, 4);
        if (block instanceof net.minecraft.block.BlockRotatedPillar) {
            if ((turns & 1) != 0 && (metadata & 12) != 0 && (metadata & 12) != 12) metadata ^= 12;
        } else if (block instanceof net.minecraft.block.BlockStairs) {
            int[] clockwise = { 2, 3, 1, 0 };
            for (int i = 0; i < turns; i++) metadata = (metadata & ~3) | clockwise[metadata & 3];
        } else if (block instanceof net.minecraft.block.BlockDirectional
            || block instanceof net.minecraft.block.BlockDoor && (metadata & 8) == 0) {
                metadata = (metadata & ~3) | ((metadata + turns) & 3);
            } else
            if (block instanceof net.minecraft.block.BlockFurnace || block instanceof net.minecraft.block.BlockChest
                || block instanceof net.minecraft.block.BlockDispenser
                || block instanceof net.minecraft.block.BlockLadder
                || block == Blocks.wall_sign
                || block instanceof net.minecraft.block.BlockHopper) {
                    int[] clockwise = { 0, 1, 5, 4, 2, 3 };
                    for (int i = 0; i < turns; i++) {
                        int facing = metadata & 7;
                        if (facing < clockwise.length) metadata = (metadata & ~7) | clockwise[facing];
                    }
                }
        return metadata;
    }

    public static BookMultiblock altar() {
        MultiBlockAltar altar = new MultiBlockAltar();
        MultiBlockStructure structure = altar.getStructure(ForgeDirection.NORTH);
        int[] center = altar.getCenterOffset(ForgeDirection.NORTH);
        List<Cell> cells = new ArrayList<>();
        for (int x = 0; x < structure.getSizeX(); x++)
            for (int y = 0; y < structure.getSizeY(); y++) for (int z = 0; z < structure.getSizeZ(); z++) {
                int kind = structure.get(x, y, z);
                if (kind != MultiBlockStructure.EMPTY) cells.add(
                    new Cell(
                        x + center[0],
                        y,
                        z + center[2],
                        kind == MultiBlockStructure.TORII ? exact(Blocks.wool, 14) : LOG));
            }
        return new BookMultiblock(cells, false);
    }

    public static final Matcher ANY = new Matcher() {

        @Override
        public DisplayBlock display(long ticks, int rotation) {
            return new DisplayBlock(Blocks.air, 0);
        }

        @Override
        public boolean matches(World world, int x, int y, int z, int rotation) {
            return true;
        }

        @Override
        public boolean isAny() {
            return true;
        }
    };
    public static final Matcher AIR = new Matcher() {

        @Override
        public DisplayBlock display(long ticks, int rotation) {
            return new DisplayBlock(Blocks.air, 0);
        }

        @Override
        public boolean matches(World world, int x, int y, int z, int rotation) {
            return world.isAirBlock(x, y, z);
        }

        @Override
        public boolean isAir() {
            return true;
        }
    };
    public static final Matcher LOG = new Matcher() {

        @Override
        public DisplayBlock display(long ticks, int rotation) {
            return new DisplayBlock(Blocks.log, 0);
        }

        @Override
        public boolean matches(World world, int x, int y, int z, int rotation) {
            Block block = storedBlock(world, x, y, z);
            return block.isWood(world, x, y, z);
        }
    };

    public interface Matcher {

        DisplayBlock display(long ticks, int rotation);

        boolean matches(World world, int x, int y, int z, int rotation);

        default boolean isAir() {
            return false;
        }

        default boolean isAny() {
            return false;
        }
    }

    public record Cell(int x, int y, int z, Matcher matcher) {}

    public record DisplayBlock(Block block, int metadata) {

        public ItemStack stack() {
            Item item = Item.getItemFromBlock(block);
            return item == null ? null : new ItemStack(item, 1, metadata);
        }
    }

    public record Check(int required, int matched, int missing, int wrong, int airObstructed, int unloaded) {

        public boolean complete() {
            return required == matched && airObstructed == 0 && unloaded == 0;
        }
    }
}
