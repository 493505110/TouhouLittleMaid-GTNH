package com.github.tartaricacid.touhoulittlemaid.api.event;

import javax.annotation.Nullable;

import net.minecraft.util.IChatComponent;
import net.minecraftforge.event.entity.EntityEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** Allows extensions to supply the maid's default entity type name. */
public final class MaidTypeNameEvent extends EntityEvent {

    private final EntityMaid maid;
    @Nullable
    private IChatComponent typeName;

    public MaidTypeNameEvent(EntityMaid maid) {
        super(maid);
        this.maid = maid;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    @Nullable
    public IChatComponent getTypeName() {
        return this.typeName;
    }

    public void setTypeName(@Nullable IChatComponent typeName) {
        this.typeName = typeName;
    }
}
