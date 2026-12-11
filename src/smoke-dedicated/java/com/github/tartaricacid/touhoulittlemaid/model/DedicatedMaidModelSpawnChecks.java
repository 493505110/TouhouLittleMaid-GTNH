package com.github.tartaricacid.touhoulittlemaid.model;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;
import java.util.UUID;

import net.minecraft.command.ICommandManager;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.rcon.RConConsoleSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.command.CommandTLM;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** Checks model selection against the metadata that the production dedicated server loaded. */
public final class DedicatedMaidModelSpawnChecks {

    private DedicatedMaidModelSpawnChecks() {}

    public static int check(WorldServer world) {
        var available = MaidModelSpawnCatalog.modelIds();
        EntityMaid existing = new EntityMaid(world);
        existing.setSkinId(available.isEmpty() ? MaidSkins.DEFAULT : available.get(0));
        String existingSkin = existing.getSkinId();
        NBTTagCompound existingSnapshot = new NBTTagCompound();
        existing.writeToNBT(existingSnapshot);

        EntityMaid smartSlabProbe = new EntityMaid(world);
        int followRangeModifiers = smartSlabProbe.getEntityAttribute(SharedMonsterAttributes.followRange)
            .func_111122_c()
            .size();
        smartSlabProbe.initializeSpawnModel();
        require(
            smartSlabProbe.getEntityAttribute(SharedMonsterAttributes.followRange)
                .func_111122_c()
                .size() == followRangeModifiers,
            "Smart Slab model selection does not run extra EntityLiving spawn modifiers");
        if (available.isEmpty()) {
            require(MaidSkins.DEFAULT.equals(smartSlabProbe.getSkinId()), "empty catalog retains the default skin");
        } else {
            require(
                available.contains(smartSlabProbe.getSkinId()),
                "selected skin exists in the loaded server model catalog");
        }
        smartSlabProbe.setDead();

        EntityMaid spawnEggProbe = new EntityMaid(world);
        spawnEggProbe.onSpawnWithEgg(null);
        if (!available.isEmpty()) {
            require(
                available.contains(spawnEggProbe.getSkinId()),
                "native spawn egg initialization selects a catalog model");
        }
        String selected = spawnEggProbe.getSkinId();
        NBTTagCompound snapshot = new NBTTagCompound();
        spawnEggProbe.writeToNBT(snapshot);
        EntityMaid restored = new EntityMaid(world);
        restored.readFromNBT(snapshot);
        require(selected.equals(restored.getSkinId()), "DATA_SKIN persists without rerolling on NBT load");
        spawnEggProbe.setDead();
        restored.setDead();

        try {
            String suffix = UUID.randomUUID()
                .toString()
                .replace("-", "");
            String domain = "reloadprobe_" + suffix;
            String modelId = domain + ":maid";
            Path pack = Paths.get("tlm_custom_pack", "codex_reload_" + suffix);
            Path manifest = Files.createDirectories(
                pack.resolve("assets")
                    .resolve(domain))
                .resolve("maid_model.json");
            try {
                Files.writeString(
                    manifest,
                    "{\"pack_name\":\"reload probe\",\"model_list\":[{\"model_id\":\"" + modelId + "\"}]}",
                    StandardCharsets.UTF_8);
                require(
                    !MaidModelSpawnCatalog.modelIds()
                        .contains(modelId),
                    "runtime-added ID starts outside catalog");
                ICommandManager commands = MinecraftServer.getServer()
                    .getCommandManager();
                require(new CommandTLM().getRequiredPermissionLevel() == 2, "catalog reload remains op-only");
                require(
                    commands.executeCommand(RConConsoleSource.instance, "tlm pack reload") == 1,
                    "native server command dispatch executes catalog reload");
                require(
                    MaidModelSpawnCatalog.modelIds()
                        .contains(modelId),
                    "reload adds runtime model ID");
                var reloadedIds = MaidModelSpawnCatalog.modelIds();
                int selectedIndex = reloadedIds.indexOf(modelId);
                require(selectedIndex >= 0, "newly loaded ID participates in random spawn selection");
                String randomlySelected = MaidModelSpawnCatalog.randomModelId(new Random() {

                    @Override
                    public int nextInt(int bound) {
                        require(bound == reloadedIds.size(), "random selection uses the refreshed catalog size");
                        return selectedIndex;
                    }
                });
                require(modelId.equals(randomlySelected), "newly loaded ID can be selected deterministically");

                EntityMaid existingAfterReload = new EntityMaid(world);
                existingAfterReload.readFromNBT(existingSnapshot);
                require(
                    existingSkin.equals(existingAfterReload.getSkinId()),
                    "reload does not reroll an already-saved maid model ID");
                existingAfterReload.setDead();
                return 11;
            } finally {
                try (var paths = Files.walk(pack)) {
                    for (Path path : paths.sorted((left, right) -> right.compareTo(left))
                        .toList()) {
                        Files.deleteIfExists(path);
                    }
                }
                MaidModelSpawnCatalog.reload();
                require(
                    !MaidModelSpawnCatalog.modelIds()
                        .contains(modelId),
                    "cleanup removes the temporary model ID");
                System.out.println(
                    "DEDICATED_MODEL_SPAWN_RELOAD_PASS command=/tlm pack reload added=true selectable=true "
                        + "existingStable=true removed=true");
            }
        } catch (Exception failure) {
            throw new AssertionError("dedicated maid model catalog reload", failure);
        } finally {
            existing.setDead();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError("dedicated maid model spawn: " + message);
    }
}
