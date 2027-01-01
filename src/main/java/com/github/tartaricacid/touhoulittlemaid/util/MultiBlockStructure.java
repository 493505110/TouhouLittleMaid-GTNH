package com.github.tartaricacid.touhoulittlemaid.util;

/**
 * PORT: upstream defines multiblocks as {@code StructureTemplate} NBT in
 * {@code data/touhou_little_maid/structures/}. 1.7.10 has no
 * {@code StructureTemplate}, and the altar footprint is only 8x6x8, so the
 * parsed template ships as a dense cell grid instead.
 */
public final class MultiBlockStructure {

    public static final int EMPTY = 0;
    /** A log column; matches upstream's {@code #minecraft:logs} tag. */
    public static final int PILLAR = 1;
    /** The torii frame; matches upstream's {@code altar_torii} tag. */
    public static final int TORII = 2;

    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final byte[] cells;

    public MultiBlockStructure(int sizeX, int sizeY, int sizeZ) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.cells = new byte[sizeX * sizeY * sizeZ];
    }

    public int getSizeX() {
        return this.sizeX;
    }

    public int getSizeY() {
        return this.sizeY;
    }

    public int getSizeZ() {
        return this.sizeZ;
    }

    public int get(int x, int y, int z) {
        return this.cells[index(x, y, z)];
    }

    public void set(int x, int y, int z, int value) {
        this.cells[index(x, y, z)] = (byte) value;
    }

    /**
     * Rotates the grid clockwise around the Y axis. The X/Z dimensions swap on
     * every quarter turn.
     */
    public MultiBlockStructure rotateY(int quarterTurns) {
        int turns = ((quarterTurns % 4) + 4) % 4;
        MultiBlockStructure current = this;
        for (int i = 0; i < turns; i++) {
            MultiBlockStructure next = new MultiBlockStructure(current.sizeZ, current.sizeY, current.sizeX);
            for (int x = 0; x < current.sizeX; x++) {
                for (int y = 0; y < current.sizeY; y++) {
                    for (int z = 0; z < current.sizeZ; z++) {
                        int value = current.get(x, y, z);
                        if (value != EMPTY) {
                            next.set(current.sizeZ - 1 - z, y, x, value);
                        }
                    }
                }
            }
            current = next;
        }
        return current;
    }

    private int index(int x, int y, int z) {
        if (x < 0 || x >= this.sizeX || y < 0 || y >= this.sizeY || z < 0 || z >= this.sizeZ) {
            throw new IndexOutOfBoundsException("MultiBlockStructure cell " + x + "," + y + "," + z);
        }
        return (y * this.sizeX + x) * this.sizeZ + z;
    }
}
