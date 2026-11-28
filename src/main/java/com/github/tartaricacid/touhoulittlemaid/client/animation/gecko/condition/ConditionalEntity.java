package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;

import cpw.mods.fml.common.registry.EntityRegistry;

// PORT: upstream ConditionalVehicle and ConditionalPassenger — exact IDs take precedence over tags.
class ConditionalEntity {

    private final String idPrefix;
    private final String tagPrefix;
    private final List<String> ids = new ArrayList<>();
    private final List<TagTest> tags = new ArrayList<>();

    ConditionalEntity(String role) {
        this.idPrefix = role + "$";
        this.tagPrefix = role + "#";
    }

    public void addTest(String animation) {
        if (animation.startsWith(this.idPrefix) && animation.length() > this.idPrefix.length()) {
            this.ids.add(animation.substring(this.idPrefix.length()));
        } else if (animation.startsWith(this.tagPrefix)) {
            ResourceLocation tag = EntityAnimationTags.tagId(animation.substring(this.tagPrefix.length()));
            if (tag != null) {
                this.tags.add(new TagTest(tag, animation));
            }
        }
    }

    String test(Entity entity) {
        if (entity == null || !entity.isEntityAlive() || this.ids.isEmpty() && this.tags.isEmpty()) {
            return "";
        }
        String legacy = EntityList.getEntityString(entity);
        String normalized = vanillaId(legacy);
        String canonical = entityId(entity, normalized);
        for (String id : this.ids) {
            if (id.equals(canonical) || id.equals(normalized) || id.equals(legacy)) {
                return this.idPrefix + id;
            }
        }
        for (TagTest tag : this.tags) {
            Set<String> members = EntityAnimationTags.members(tag.id);
            if (contains(members, canonical) || contains(members, normalized) || contains(members, legacy)) {
                return tag.animation;
            }
        }
        return "";
    }

    private static boolean contains(Set<String> members, String id) {
        return id != null && members.contains(id);
    }

    private static String entityId(Entity entity, String legacy) {
        if (entity instanceof EntityBroomSeat) {
            return TouhouLittleMaid.MOD_ID + ":broom";
        }
        if (entity instanceof EntityPlayer) {
            return "minecraft:player";
        }
        var registration = EntityRegistry.instance()
            .lookupModSpawn(entity.getClass(), false);
        if (registration != null) {
            return registration.getContainer()
                .getModId()
                .toLowerCase(Locale.ROOT) + ":"
                + registration.getEntityName()
                    .toLowerCase(Locale.ROOT);
        }
        return legacy;
    }

    private static String vanillaId(String name) {
        if (name == null || name.indexOf(':') >= 0) {
            return name;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith("minecart")) {
            return "minecraft:minecart";
        }
        if ("entityhorse".equals(lower)) {
            return "minecraft:horse";
        }
        return "minecraft:" + lower;
    }

    private record TagTest(ResourceLocation id, String animation) {}
}
