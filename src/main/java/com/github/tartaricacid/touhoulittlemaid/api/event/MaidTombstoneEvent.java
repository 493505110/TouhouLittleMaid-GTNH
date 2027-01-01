package com.github.tartaricacid.touhoulittlemaid.api.event;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.common.eventhandler.Event;

/**
 * PORT: upstream api/event/MaidTombstoneEvent — inspect or change the collected inventory before spawning.
 * Cancellation transfers responsibility for that tombstone's contents to the listener; no fallback loot is spawned.
 */
@Cancelable
public final class MaidTombstoneEvent extends Event {

    private final EntityMaid maid;
    private final EntityTombstone tombstone;

    public MaidTombstoneEvent(EntityMaid maid, EntityTombstone tombstone) {
        this.maid = maid;
        this.tombstone = tombstone;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public EntityTombstone getTombstone() {
        return this.tombstone;
    }
}
