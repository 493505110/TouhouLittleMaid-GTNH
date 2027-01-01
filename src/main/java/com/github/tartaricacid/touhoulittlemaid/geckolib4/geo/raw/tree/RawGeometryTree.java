package com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.tree;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.Bone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.MinecraftGeometry;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.ModelProperties;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.RawGeoModel;
import com.google.common.collect.Maps;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RawGeometryTree {
    public Map<String, RawBoneGroup> topLevelBones = new Object2ObjectOpenHashMap<>();
    public ModelProperties properties;

    public static RawGeometryTree parseHierarchy(RawGeoModel model) {
        RawGeometryTree hierarchy = new RawGeometryTree();
        MinecraftGeometry geometry = model.getMinecraftGeometry()[0];
        hierarchy.properties = geometry.getProperties();
        List<Bone> bones = new ObjectArrayList<>(geometry.getBones());
        while (!bones.isEmpty()) {
            int remaining = bones.size();
            for (int index = remaining - 1; index >= 0; index--) {
                Bone bone = bones.get(index);
                if (!hasParent(bone)) {
                    hierarchy.topLevelBones.put(bone.getName(), new RawBoneGroup(bone));
                    bones.remove(index);
                } else {
                    RawBoneGroup parent = getGroupFromHierarchy(hierarchy, bone.getParent());
                    if (parent != null) {
                        parent.children.put(bone.getName(), new RawBoneGroup(bone));
                        bones.remove(index);
                    }
                }
            }
            if (bones.size() == remaining) {
                Bone bone = bones.get(0);
                throw new IllegalArgumentException("Unresolved parent " + bone.getParent() + " for bone " + bone.getName());
            }
        }
        return hierarchy;
    }

    public static boolean hasParent(Bone bone) {
        return bone.getParent() != null;
    }

    public static RawBoneGroup getGroupFromHierarchy(RawGeometryTree hierarchy, String bone) {
        HashMap<String, RawBoneGroup> flatList = Maps.newHashMap();
        for (RawBoneGroup group : hierarchy.topLevelBones.values()) {
            flatList.put(group.selfBone.getName(), group);
            traverse(flatList, group);
        }
        return flatList.get(bone);
    }

    public static void traverse(HashMap<String, RawBoneGroup> flatList, RawBoneGroup group) {
        for (RawBoneGroup child : group.children.values()) {
            flatList.put(child.selfBone.getName(), child);
            traverse(flatList, child);
        }
    }
}
