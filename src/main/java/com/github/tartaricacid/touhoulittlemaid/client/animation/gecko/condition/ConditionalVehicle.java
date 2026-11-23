package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code ConditionalVehicle}. 1.20 entity ids come from
 * {@code ForgeRegistries.ENTITY_TYPES}; 1.7.10 exposes the legacy class name
 * through {@code EntityList#getEntityString}, which is normalised to the
 * modern {@code minecraft:boat} shape. Entity tags are not implemented.
 */
public class ConditionalVehicle {

    static final String EMPTY = "";
    private static final String ID_PRE = "vehicle$";

    private final List<String> idTest = new ArrayList<>();

    public void addTest(String name) {
        if (!name.startsWith(ID_PRE)) {
            return;
        }
        String id = name.substring(ID_PRE.length());
        if (!id.isEmpty()) {
            this.idTest.add(id);
        }
    }

    public String doTest(EntityMaid maid) {
        Entity vehicle = maid.ridingEntity;
        if (vehicle == null || !vehicle.isEntityAlive()) {
            return EMPTY;
        }
        String id = entityId(vehicle);
        if (id != null && this.idTest.contains(id)) {
            return ID_PRE + id;
        }
        return EMPTY;
    }

    static String entityId(Entity entity) {
        if (entity instanceof EntityBroomSeat) {
            return TouhouLittleMaid.MOD_ID + ":broom";
        }
        String name = EntityList.getEntityString(entity);
        if (name == null) {
            return null;
        }
        if (name.indexOf(':') >= 0) {
            return name;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        // PORT: normalise the 1.7.10 legacy names that differ from 1.20.
        if (lower.startsWith("minecart")) {
            return "minecraft:minecart";
        }
        if ("entityhorse".equals(lower)) {
            return "minecraft:horse";
        }
        return "minecraft:" + lower;
    }
}
