package com.github.tartaricacid.touhoulittlemaid.entity.backpack;

import net.minecraft.item.Item;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;

/**
 * PORT: upstream has one {@code IMaidBackpack} subclass per backpack
 * ({@code SmallBackpack}, {@code BigBackpack}, ...). On 1.7.10 they differ only
 * in registry name, item and capacity, so a single configurable implementation
 * is used instead.
 */
public final class SimpleBackpack implements IMaidBackpack {

    private final String id;
    private final Item item;
    private final int availableMaxContainerIndex;

    public SimpleBackpack(String id, Item item, int availableMaxContainerIndex) {
        this.id = id;
        this.item = item;
        this.availableMaxContainerIndex = availableMaxContainerIndex;
    }

    @Override
    public String getId() {
        return this.id;
    }

    @Override
    public Item getItem() {
        return this.item;
    }

    @Override
    public int getAvailableMaxContainerIndex() {
        return this.availableMaxContainerIndex;
    }
}
