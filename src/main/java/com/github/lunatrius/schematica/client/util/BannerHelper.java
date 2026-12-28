package com.github.lunatrius.schematica.client.util;

import net.minecraft.init.Items;
import net.minecraft.item.ItemBanner;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntityBanner;

public final class BannerHelper {
    private static final int TAG_COMPOUND = 10;

    private BannerHelper() {}

    public static ItemStack createItemStack(final TileEntityBanner banner) {
        final int baseColor = banner.getBaseColor();
        final NBTTagList patterns = banner.getPatterns();
        final boolean hasPatterns = patterns != null && patterns.tagCount() > 0;

        final NBTTagCompound tag = new NBTTagCompound();
        TileEntityBanner.setBaseColorAndPatterns(tag, baseColor, hasPatterns ? (NBTTagList) patterns.copy() : null);

        final ItemStack itemStack = new ItemStack(Items.banner, 1, baseColor);
        itemStack.setTagInfo("BlockEntityTag", tag);
        return itemStack;
    }

    public static boolean isSameItem(final ItemStack a, final ItemStack b) {
        if (!(a.getItem() instanceof ItemBanner) || a.getItem() != b.getItem()) {
            return a.isItemEqual(b);
        }

        // Crafted banners don't have a tag until they get a pattern, so the tags can't be compared directly
        return TileEntityBanner.getBaseColor(a) == TileEntityBanner.getBaseColor(b) && hasSamePatterns(getPatterns(a), getPatterns(b));
    }

    private static NBTTagList getPatterns(final ItemStack itemStack) {
        final NBTTagCompound tag = itemStack.getSubCompound("BlockEntityTag", false);
        return tag != null ? tag.getTagList("Patterns", TAG_COMPOUND) : new NBTTagList();
    }

    private static boolean hasSamePatterns(final NBTTagList a, final NBTTagList b) {
        if (a.tagCount() != b.tagCount()) {
            return false;
        }

        for (int i = 0; i < a.tagCount(); i++) {
            final NBTTagCompound patternA = a.getCompoundTagAt(i);
            final NBTTagCompound patternB = b.getCompoundTagAt(i);
            if (!patternA.getString("Pattern").equals(patternB.getString("Pattern")) || patternA.getInteger("Color") != patternB.getInteger("Color")) {
                return false;
            }
        }
        return true;
    }
}
