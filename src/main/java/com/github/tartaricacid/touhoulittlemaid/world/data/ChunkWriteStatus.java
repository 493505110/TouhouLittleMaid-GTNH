package com.github.tartaricacid.touhoulittlemaid.world.data;

import net.minecraft.world.ChunkCoordIntPair;

// MIT. Per-loader state, scoped to the dimension containing the indexed entity.
public interface ChunkWriteStatus {

    enum State {
        QUEUED,
        WRITING,
        IDLE
    }

    State tlmWriteState(ChunkCoordIntPair position);
}
