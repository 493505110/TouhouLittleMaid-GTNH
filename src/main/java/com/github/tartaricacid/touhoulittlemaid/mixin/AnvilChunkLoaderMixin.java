package com.github.tartaricacid.touhoulittlemaid.mixin;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.tartaricacid.touhoulittlemaid.world.data.ChunkWriteStatus;

// MIT. PORT: world/data/MaidWorldData — Anvil drops the pending marker before writing the region file.
@Mixin(AnvilChunkLoader.class)
public abstract class AnvilChunkLoaderMixin implements ChunkWriteStatus {

    @Shadow
    private Object syncLockObject;

    @Shadow
    private Set<?> pendingAnvilChunksCoordinates;

    @Unique
    private final Map<Thread, ChunkCoordIntPair> tlm$writing = new ConcurrentHashMap<>();

    // Still under Anvil's queue lock. A synchronous flush can run alongside the IO worker.
    @ModifyArg(
        method = "writeNextIO",
        at = @At(value = "INVOKE", target = "Ljava/util/Set;remove(Ljava/lang/Object;)Z", remap = false),
        index = 0)
    private Object tlm$beginWrite(Object position) {
        tlm$writing.put(Thread.currentThread(), (ChunkCoordIntPair) position);
        return position;
    }

    @Inject(method = "writeNextIO", at = @At("RETURN"))
    private void tlm$endWrite(CallbackInfoReturnable<Boolean> callback) {
        tlm$writing.remove(Thread.currentThread());
    }

    @Override
    public State tlmWriteState(ChunkCoordIntPair position) {
        synchronized (syncLockObject) {
            if (pendingAnvilChunksCoordinates.contains(position)) return State.QUEUED;
            return tlm$writing.containsValue(position) ? State.WRITING : State.IDLE;
        }
    }
}
