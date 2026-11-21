package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * Shared implementation for the swing / use / hold conditional animations.
 *
 * <p>
 * PORT: upstream splits these into three near-identical classes keyed on
 * {@code InteractionHand}, {@code Item} registry names and 1.20 item tags.
 * 1.7.10 has no item tags and a hand is just a slot constant, so the common
 * parsing/matching lives here and the subclasses only choose the stack.
 * Item tags are approximated with {@code OreDictionary} names after
 * {@code #}.
 * </p>
 */
abstract class ConditionalItem {

    static final String EMPTY = "";

    private final String idPre;
    private final String tagPre;
    private final String extraPre;
    private final List<String> idTest = new ArrayList<>();
    private final List<String> tagTest = new ArrayList<>();
    private final List<String> actionTest = new ArrayList<>();
    private final List<String> innerTest = new ArrayList<>();

    ConditionalItem(String idPre, String tagPre, String extraPre) {
        this.idPre = idPre;
        this.tagPre = tagPre;
        this.extraPre = extraPre;
    }

    protected abstract ItemStack getItem(EntityMaid maid);

    protected abstract String emptyResult();

    public void addTest(String name) {
        if (name.startsWith(this.idPre)) {
            String id = name.substring(this.idPre.length());
            if (!id.isEmpty()) {
                this.idTest.add(id);
            }
            return;
        }
        if (name.startsWith(this.tagPre)) {
            String tag = name.substring(this.tagPre.length());
            if (!tag.isEmpty()) {
                this.tagTest.add(tag);
            }
            return;
        }
        if (name.startsWith(this.extraPre)) {
            String extra = name.substring(this.extraPre.length());
            String action = extra.toLowerCase(Locale.ROOT);
            if (isEnumAction(action)) {
                if (!"none".equals(action)) {
                    this.actionTest.add(action);
                }
            } else if (!extra.isEmpty()) {
                this.innerTest.add(name);
            }
        }
    }

    public String doTest(EntityMaid maid) {
        ItemStack stack = getItem(maid);
        if (stack == null) {
            return emptyResult();
        }
        String result = doIdTest(stack);
        if (!result.isEmpty()) {
            return result;
        }
        result = doTagTest(stack);
        if (!result.isEmpty()) {
            return result;
        }
        return doExtraTest(stack);
    }

    private String doIdTest(ItemStack stack) {
        if (this.idTest.isEmpty() || stack.getItem() == null) {
            return EMPTY;
        }
        String id = itemId(stack);
        if (id != null && this.idTest.contains(id)) {
            return this.idPre + id;
        }
        return EMPTY;
    }

    private String doTagTest(ItemStack stack) {
        if (this.tagTest.isEmpty()) {
            return EMPTY;
        }
        int[] ids = OreDictionary.getOreIDs(stack);
        for (int i = 0; i < ids.length; i++) {
            String oreName = OreDictionary.getOreName(ids[i]);
            if (this.tagTest.contains(oreName)) {
                return this.tagPre + oreName;
            }
        }
        return EMPTY;
    }

    private String doExtraTest(ItemStack stack) {
        if (this.extraTestEmpty()) {
            return EMPTY;
        }
        String innerName = InnerClassify.doClassifyTest(this.extraPre, stack);
        if (!innerName.isEmpty() && this.innerTest.contains(innerName)) {
            return innerName;
        }
        String action = stack.getItemUseAction() == null ? "none"
            : stack.getItemUseAction()
                .name()
                .toLowerCase(Locale.ROOT);
        if (this.actionTest.contains(action)) {
            return this.extraPre + action;
        }
        return EMPTY;
    }

    private boolean extraTestEmpty() {
        return this.actionTest.isEmpty() && this.innerTest.isEmpty();
    }

    static String itemId(ItemStack stack) {
        GameRegistry.UniqueIdentifier id = GameRegistry.findUniqueIdentifierFor(stack.getItem());
        if (id == null) {
            return null;
        }
        return id.modId + ":" + id.name;
    }

    private static boolean isEnumAction(String name) {
        return "none".equals(name) || "eat".equals(name)
            || "drink".equals(name)
            || "block".equals(name)
            || "bow".equals(name);
    }
}
