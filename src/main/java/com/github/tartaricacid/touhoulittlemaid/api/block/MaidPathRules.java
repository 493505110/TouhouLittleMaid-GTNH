package com.github.tartaricacid.touhoulittlemaid.api.block;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

/** MIT. Register during mod initialization only. Rules can restrict travel, never grant collision clearance. */
public final class MaidPathRules {

    public enum Risk {
        AVOID,
        HOT,
        SLOW,
        STICKY
    }

    private static final Map<Block, Risk[]> RULES = new IdentityHashMap<>();

    private MaidPathRules() {}

    /** Metadata -1 covers all states. Later registrations replace the specified states. */
    public static void register(Block block, int metadata, Risk risk) {
        if (block == null || block == Blocks.air || metadata < -1 || metadata > 15) {
            throw new IllegalArgumentException("Expected a non-air block and metadata -1..15");
        }
        Objects.requireNonNull(risk);
        Risk[] states = RULES.computeIfAbsent(block, ignored -> new Risk[16]);
        if (metadata == -1) {
            Arrays.fill(states, risk);
        } else {
            states[metadata] = risk;
        }
    }

    /** Caller checks that the cell is loaded. Only registered blocks need a metadata read. */
    public static Risk at(World world, Block block, int x, int y, int z) {
        Risk[] states = RULES.get(block);
        return states == null ? null : states[world.getBlockMetadata(x, y, z)];
    }

    public static boolean isEmpty() {
        return RULES.isEmpty();
    }
}
