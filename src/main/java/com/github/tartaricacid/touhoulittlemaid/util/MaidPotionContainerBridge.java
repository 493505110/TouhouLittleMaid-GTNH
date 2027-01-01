package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;

// MIT. PORT: upstream event/maid/ApplyPotionEffectEvent — retain merge-first insertion and native completion.
public final class MaidPotionContainerBridge {

    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<Deque<Scope>> COMPLETED = new ThreadLocal<>();
    private static final ThreadLocal<Deque<Scope>> DESTROYING = new ThreadLocal<>();

    private MaidPotionContainerBridge() {}

    public static Scope begin(EntityPlayer player) {
        Scope scope = new Scope(player, ACTIVE.get());
        ACTIVE.set(scope);
        return scope;
    }

    public static void end(Scope scope) {
        if (scope.parent == null) ACTIVE.remove();
        else ACTIVE.set(scope.parent);
    }

    public static void complete(Scope scope, boolean handled) {
        if (!handled || !scope.needsNativeCompletion()) return;
        Deque<Scope> scopes = COMPLETED.get();
        if (scopes == null) {
            scopes = new ArrayDeque<>();
            COMPLETED.set(scopes);
        }
        scopes.push(scope);
    }

    /** Called only at the verified successful-entity-branch held-stack comparison. */
    public static Scope beginNativeCompletion(EntityPlayer player) {
        Deque<Scope> scopes = COMPLETED.get();
        if (scopes == null || scopes.isEmpty()) return null;
        Scope pending = scopes.peek();
        if (pending.player != player) return null;
        Scope scope = scopes.pop();
        if (scopes.isEmpty()) COMPLETED.remove();
        if (!scope.needsNativeCompletion()) return null;

        Deque<Scope> destroying = DESTROYING.get();
        if (destroying == null) {
            destroying = new ArrayDeque<>();
            DESTROYING.set(destroying);
        }
        destroying.push(scope);
        return scope;
    }

    /** Called at the verified successful-entity-branch native destroy invocation. */
    public static Scope takeDestroying(EntityPlayer player) {
        Deque<Scope> scopes = DESTROYING.get();
        if (scopes == null || scopes.isEmpty()) return null;
        Scope scope = scopes.peek();
        if (scope.player != player) return null;
        scopes.pop();
        if (scopes.isEmpty()) DESTROYING.remove();
        return scope;
    }

    public static void giveContainer(EntityPlayer player, ItemStack source, ItemStack container) {
        Scope scope = ACTIVE.get();
        if (scope != null && scope.player == player && scope.source == source) {
            scope.returnedContainer = true;
        }

        int sourceSlot = -1;
        if (source.stackSize <= 0) {
            for (int i = 0; i < player.inventory.mainInventory.length; i++) {
                if (player.inventory.mainInventory[i] == source) {
                    sourceSlot = i;
                    break;
                }
            }
        }

        // InventoryPlayer#getFirstEmptyStack recognizes null only; expose this exhausted source to its
        // existing merge-first insertion routine, then restore the source unless that slot received the return.
        if (sourceSlot >= 0) player.inventory.mainInventory[sourceSlot] = null;
        try {
            if (!player.inventory.addItemStackToInventory(container)) {
                player.dropPlayerItemWithRandomChoice(container, false);
            }
        } finally {
            if (sourceSlot >= 0) {
                ItemStack now = player.inventory.mainInventory[sourceSlot];
                if (now == null) {
                    player.inventory.mainInventory[sourceSlot] = source;
                }
            }
        }
    }

    public static final class Scope {

        private final EntityPlayer player;
        private final ItemStack source;
        private final int sourceSlot;
        private final Scope parent;
        private boolean returnedContainer;

        private Scope(EntityPlayer player, Scope parent) {
            this.player = player;
            this.source = player.getCurrentEquippedItem();
            this.sourceSlot = player.inventory.currentItem;
            this.parent = parent;
        }

        private boolean needsNativeCompletion() {
            return this.returnedContainer && this.source != null
                && this.source.stackSize <= 0
                && !this.player.capabilities.isCreativeMode;
        }

        public ItemStack original() {
            return this.source;
        }

        public void destroyOriginal() {
            if (!needsNativeCompletion()) return;
            ItemStack current = this.player.getCurrentEquippedItem();
            if (current == this.source) {
                this.player.destroyCurrentEquippedItem();
            } else {
                // Modern Forge completes the exhausted original even if a listener changed the selected hand.
                // Preserve its replacement or returned container and normalize the original empty slot only.
                if (this.player.inventory.mainInventory[this.sourceSlot] == this.source) {
                    this.player.inventory.mainInventory[this.sourceSlot] = null;
                }
                MinecraftForge.EVENT_BUS.post(new PlayerDestroyItemEvent(this.player, this.source));
            }
        }
    }
}
