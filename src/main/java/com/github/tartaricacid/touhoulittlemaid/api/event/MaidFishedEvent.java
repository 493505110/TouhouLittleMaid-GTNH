package com.github.tartaricacid.touhoulittlemaid.api.event;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;

import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.common.eventhandler.Event;

/** Fired on the server before a maid's catch is spawned. Cancellation keeps the requested rod wear. */
@Cancelable
public final class MaidFishedEvent extends Event {

    private final EntityMaid maid;
    private final List<ItemStack> drops;
    private final MaidFishingHook hook;
    private int rodDamage;

    public MaidFishedEvent(List<ItemStack> drops, int rodDamage, MaidFishingHook hook) {
        this.maid = hook.getMaidOwner();
        this.drops = new ArrayList<>(drops);
        this.hook = hook;
        damageRodBy(rodDamage);
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public List<ItemStack> getDrops() {
        return this.drops;
    }

    public MaidFishingHook getHook() {
        return this.hook;
    }

    public int getRodDamage() {
        return this.rodDamage;
    }

    public void damageRodBy(int rodDamage) {
        this.rodDamage = Math.max(0, rodDamage);
    }
}
