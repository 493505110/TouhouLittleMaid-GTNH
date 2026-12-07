package com.github.tartaricacid.touhoulittlemaid.mixin.accessor;

import net.minecraft.entity.projectile.EntityArrow;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// MIT. PORT: upstream mixin/accessor/ArrowAccessor — 1.7.10 also keeps the embedded state private.
@Mixin(EntityArrow.class)
public interface ArrowAccessor {

    @Accessor("inGround")
    boolean tlmInGround();
}
